/*
[INPUT]: 依赖 JUnit 4、kotlinx.coroutines.test（UnconfinedTestDispatcher/runTest）、domain（AppSettings、SleepTimerOption、SleepTimerState）、playback（PlaybackSessionLifecycle、PlaybackQueueCommands、PlaybackQueueCommandHandler）、主源码同包 PlaybackSessionHolder/PlayerBackgroundPlaybackController/StoredSleepTimer/SleepTimerStorage 与 testing（MainDispatcherRule、FakePlayerBackend）
[OUTPUT]: 导出 PlaybackSessionHolderTest（保留队列处理器至显式释放或会话结束广播清理、处理器替换与过滤释放、多 owner 共享唯一协调器实例与状态、最后一个释放清理持久化与任务、keepSession 保留会话供系统回收后台页面后复用、有活跃 owner 时服务会话结束广播保留定时并注销保留处理器、无活跃 owner 时才清理、背景控制器替换释放与过期释放幂等、用户退出显式清理、新会话不恢复旧记录，9 个用例）
[POS]: test/ui/player 共享睡眠定时会话持有器单元测试。确认多播放页 ViewModel 共用同一 StateFlow 与唯一任务，服务销毁仅在无活跃持有者时清理，退出路径显式清理持久化。测试体在 MainDispatcherRule 默认 StandardTestDispatcher 上与注入的 UnconfinedTestDispatcher(testScheduler) 恢复调度器共享同一 testScheduler。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import com.liyifan.oneframe.domain.AppSettings
import com.liyifan.oneframe.domain.SleepTimerOption
import com.liyifan.oneframe.domain.SleepTimerState
import com.liyifan.oneframe.playback.PlaybackQueueCommandHandler
import com.liyifan.oneframe.playback.PlaybackQueueCommands
import com.liyifan.oneframe.playback.PlaybackSessionLifecycle
import com.liyifan.oneframe.testing.FakePlayerBackend
import com.liyifan.oneframe.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlaybackSessionHolderTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class FakeStorage(var stored: StoredSleepTimer? = null) : SleepTimerStorage {
        var clearCount = 0
        var loadCount = 0

        override fun load(): StoredSleepTimer? {
            loadCount++
            return stored
        }

        override fun save(optionKey: String?, wallDeadlineMs: Long?, customMinutes: Int?) {
            stored = StoredSleepTimer(optionKey, wallDeadlineMs, customMinutes)
        }

        override fun clear() {
            clearCount++
            stored = null
        }
    }

    private class FakeQueueHandler : PlaybackQueueCommandHandler {
        override fun canGoNext(): Boolean = true

        override fun canGoPrevious(): Boolean = false

        override fun goNext(): Boolean = true

        override fun goPrevious(): Boolean = false
    }

    private fun backgroundController(backend: FakePlayerBackend): PlayerBackgroundPlaybackController = PlayerBackgroundPlaybackController(
        player = backend.player,
        currentSettings = { AppSettings() },
        prepareNextItem = { _, _, _ -> true },
        currentState = { PlayerUiState() },
        persistEndedProgress = { _, _ -> },
        playIndex = {},
        replayCurrent = {},
        markPlayRequestHandled = {},
    )

    @Before
    fun resetBefore() {
        PlaybackSessionHolder.resetForTest()
        PlaybackQueueCommands.clearForTest()
    }

    @After
    fun resetAfter() {
        PlaybackSessionHolder.resetForTest()
        PlaybackQueueCommands.clearForTest()
    }

    @Test
    fun retained_queue_handler_stays_registered_until_release_or_session_started_cleanup() = runTest(mainDispatcherRule.testDispatcher) {
        val handler = FakeQueueHandler()
        PlaybackQueueCommands.register(handler)
        PlaybackSessionHolder.retainQueueHandler(handler)
        assertTrue(PlaybackQueueCommands.canGoNext())

        PlaybackSessionHolder.releaseRetainedQueueHandler(handler)
        assertFalse(
            "前台恢复时注销保留的旧处理器，避免与新 ViewModel 重复注册",
            PlaybackQueueCommands.canGoNext(),
        )

        val second = FakeQueueHandler()
        PlaybackQueueCommands.register(second)
        PlaybackSessionHolder.retainQueueHandler(second)
        PlaybackSessionLifecycle.notifySessionStopped()
        assertFalse(
            "会话结束广播后清理保留的队列处理器",
            PlaybackQueueCommands.canGoNext(),
        )
    }

    @Test
    fun multiple_owners_share_single_coordinator_and_last_release_clears_storage() = runTest(mainDispatcherRule.testDispatcher) {
        val storage = FakeStorage()
        val firstOwner = Any()
        val secondOwner = Any()
        val first = PlaybackSessionHolder.acquireSleepTimer(
            owner = firstOwner,
            storage = storage,
            restoreDispatcher = UnconfinedTestDispatcher(testScheduler),
        )
        val second = PlaybackSessionHolder.acquireSleepTimer(
            owner = secondOwner,
            storage = storage,
            restoreDispatcher = UnconfinedTestDispatcher(testScheduler),
        )
        assertSame(first, second)
        assertEquals(1, storage.loadCount)

        first.applyTimerState(SleepTimerState(option = SleepTimerOption.END_OF_CURRENT), remainingLabel = null)
        assertTrue(second.isEndOfCurrent())
        assertEquals(SleepTimerOption.END_OF_CURRENT.name, storage.stored?.optionKey)

        PlaybackSessionHolder.releaseSleepTimer(firstOwner)
        assertTrue(second.isEndOfCurrent())
        assertEquals(SleepTimerOption.END_OF_CURRENT.name, storage.stored?.optionKey)

        PlaybackSessionHolder.releaseSleepTimer(secondOwner)
        assertFalse(second.isEndOfCurrent())
        assertNull(storage.stored)
        assertTrue(storage.clearCount >= 1)

        val third = PlaybackSessionHolder.acquireSleepTimer(
            owner = Any(),
            storage = storage,
            restoreDispatcher = UnconfinedTestDispatcher(testScheduler),
        )
        assertNotSame(first, third)
        assertFalse(third.isEndOfCurrent())
    }

    @Test
    fun keep_session_release_preserves_coordinator_and_storage_for_next_owner() = runTest(mainDispatcherRule.testDispatcher) {
        val storage = FakeStorage()
        val firstOwner = Any()
        val coordinator = PlaybackSessionHolder.acquireSleepTimer(
            owner = firstOwner,
            storage = storage,
            restoreDispatcher = UnconfinedTestDispatcher(testScheduler),
        )
        coordinator.applyTimerState(SleepTimerState(option = SleepTimerOption.END_OF_CURRENT), null)
        assertTrue(storage.stored != null)

        PlaybackSessionHolder.releaseSleepTimer(firstOwner, keepSession = true)

        assertTrue(coordinator.isEndOfCurrent())
        assertEquals(SleepTimerOption.END_OF_CURRENT.name, storage.stored?.optionKey)

        val secondOwner = Any()
        val reused = PlaybackSessionHolder.acquireSleepTimer(
            owner = secondOwner,
            storage = storage,
            restoreDispatcher = UnconfinedTestDispatcher(testScheduler),
        )
        assertSame(coordinator, reused)
        assertEquals(1, storage.loadCount)

        PlaybackSessionHolder.releaseSleepTimer(secondOwner)
        assertFalse(reused.isEndOfCurrent())
        assertNull(storage.stored)
    }

    @Test
    fun playback_session_stopped_preserves_timer_while_player_viewmodel_owner_is_active() = runTest(mainDispatcherRule.testDispatcher) {
        val storage = FakeStorage()
        val owner = Any()
        val coordinator = PlaybackSessionHolder.acquireSleepTimer(
            owner = owner,
            storage = storage,
            restoreDispatcher = UnconfinedTestDispatcher(testScheduler),
        )
        coordinator.applyTimerState(SleepTimerState(option = SleepTimerOption.END_OF_CURRENT), null)
        assertTrue(storage.stored != null)

        PlaybackSessionLifecycle.notifySessionStopped()

        assertTrue(
            "仍有活跃 PlayerViewModel 时服务销毁不得清空共享睡眠定时与持久化",
            coordinator.isEndOfCurrent() && storage.stored != null,
        )
        PlaybackSessionHolder.releaseSleepTimer(owner)
        assertNull(storage.stored)
    }

    @Test
    fun playback_session_stopped_clears_timer_when_no_active_owners_remain() = runTest(mainDispatcherRule.testDispatcher) {
        val storage = FakeStorage()
        val owner = Any()
        val coordinator = PlaybackSessionHolder.acquireSleepTimer(
            owner = owner,
            storage = storage,
            restoreDispatcher = UnconfinedTestDispatcher(testScheduler),
        )
        coordinator.applyTimerState(SleepTimerState(option = SleepTimerOption.END_OF_CURRENT), null)
        PlaybackSessionHolder.releaseSleepTimer(owner, keepSession = true)
        assertTrue(storage.stored != null)

        PlaybackSessionLifecycle.notifySessionStopped()

        assertNull(storage.stored)
        assertFalse(coordinator.isEndOfCurrent())
    }

    @Test
    fun explicit_user_exit_clear_releases_timer_even_with_active_owner() = runTest(mainDispatcherRule.testDispatcher) {
        val storage = FakeStorage()
        val owner = Any()
        val coordinator = PlaybackSessionHolder.acquireSleepTimer(
            owner = owner,
            storage = storage,
            restoreDispatcher = UnconfinedTestDispatcher(testScheduler),
        )
        coordinator.applyTimerState(SleepTimerState(option = SleepTimerOption.END_OF_CURRENT), null)

        PlaybackSessionHolder.clearSleepTimerSession()

        assertNull(storage.stored)
        assertFalse(coordinator.isEndOfCurrent())
    }

    @Test
    fun retained_queue_handler_replacement_and_filtered_release_manage_registration() = runTest(mainDispatcherRule.testDispatcher) {
        val first = FakeQueueHandler()
        val second = FakeQueueHandler()
        PlaybackQueueCommands.register(first)
        PlaybackSessionHolder.retainQueueHandler(first)
        assertTrue(PlaybackQueueCommands.canGoNext())

        PlaybackQueueCommands.register(second)
        PlaybackSessionHolder.retainQueueHandler(second)
        PlaybackQueueCommands.unregister(second)
        assertFalse("替换保留处理器后旧处理器必须已注销", PlaybackQueueCommands.canGoNext())

        PlaybackQueueCommands.register(second)
        PlaybackSessionHolder.retainQueueHandler(second)
        PlaybackSessionHolder.releaseRetainedQueueHandler(first)
        assertTrue("传入非当前保留处理器时不得注销当前注册", PlaybackQueueCommands.canGoNext())

        PlaybackSessionHolder.releaseRetainedQueueHandler()
        assertFalse("传空释放当前保留的队列处理器", PlaybackQueueCommands.canGoNext())
    }

    @Test
    fun playback_session_stopped_with_active_owner_releases_retained_handler_but_keeps_timer_and_controller() = runTest(mainDispatcherRule.testDispatcher) {
        val storage = FakeStorage()
        val owner = Any()
        val coordinator = PlaybackSessionHolder.acquireSleepTimer(
            owner = owner,
            storage = storage,
            restoreDispatcher = UnconfinedTestDispatcher(testScheduler),
        )
        coordinator.applyTimerState(SleepTimerState(option = SleepTimerOption.END_OF_CURRENT), null)
        val backend = FakePlayerBackend()
        val controller = backgroundController(backend)
        PlaybackSessionHolder.attachBackgroundController(controller)
        val handler = FakeQueueHandler()
        PlaybackQueueCommands.register(handler)
        PlaybackSessionHolder.retainQueueHandler(handler)
        assertTrue(PlaybackQueueCommands.canGoNext())

        PlaybackSessionLifecycle.notifySessionStopped()

        assertFalse("会话结束后保留的旧队列处理器无意义，必须注销", PlaybackQueueCommands.canGoNext())
        assertTrue("仍有活跃 owner 时保留共享睡眠定时", coordinator.isEndOfCurrent())
        assertEquals("仍有活跃 owner 时保留后台播放协调器", 1, backend.listeners.size)

        PlaybackSessionHolder.releaseSleepTimer(owner)
        assertNull(storage.stored)
        assertTrue("最后一个 owner 释放后释放后台播放协调器", backend.listeners.isEmpty())
    }

    @Test
    fun background_controller_replace_releases_previous_and_stale_release_is_noop() = runTest(mainDispatcherRule.testDispatcher) {
        val firstBackend = FakePlayerBackend()
        val first = backgroundController(firstBackend)
        PlaybackSessionHolder.attachBackgroundController(first)
        assertEquals(1, firstBackend.listeners.size)

        val secondBackend = FakePlayerBackend()
        val second = backgroundController(secondBackend)
        PlaybackSessionHolder.attachBackgroundController(second)
        assertTrue("替换背景协调器时先释放旧监听器", firstBackend.listeners.isEmpty())
        assertEquals(1, secondBackend.listeners.size)

        PlaybackSessionHolder.releaseBackgroundController(first)
        assertEquals("释放已被替换的旧协调器不得影响当前协调器", 1, secondBackend.listeners.size)

        PlaybackSessionHolder.releaseBackgroundController(second)
        assertTrue(secondBackend.listeners.isEmpty())
        PlaybackSessionHolder.releaseBackgroundController(null)
    }
}
