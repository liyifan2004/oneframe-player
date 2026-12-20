/*
[INPUT]: 依赖 JUnit 4、Media3 Player 与主源码 playback（PlaybackQueueCommands/PlaybackQueueCommandHandler、buildQueueAwarePlayerCommands、PlaybackSessionLifecycle）
[OUTPUT]: 导出 PlaybackQueueCommandsTest（注册转发、未注册安全返回 false、只解除自身注册、多处理器后进先出与注销回退、监听增删与 notifyChanged 广播、会话结束广播隔离监听异常）
[POS]: test/playback 的 MediaSession 队列命令桥纯规则单元测试；锁定 PL-19 上一首/下一首命令有效转发到当前队列处理器。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.playback

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PlaybackQueueCommandsTest {
    private class FakeHandler(
        var nextAvailable: Boolean = true,
        var previousAvailable: Boolean = true,
    ) : PlaybackQueueCommandHandler {
        var nextCalls = 0
        var previousCalls = 0

        override fun canGoNext(): Boolean = nextAvailable

        override fun canGoPrevious(): Boolean = previousAvailable

        override fun goNext(): Boolean {
            nextCalls++
            return nextAvailable
        }

        override fun goPrevious(): Boolean {
            previousCalls++
            return previousAvailable
        }
    }

    @Before
    fun setUp() {
        PlaybackQueueCommands.clearForTest()
    }

    @After
    fun tearDown() {
        PlaybackQueueCommands.clearForTest()
    }

    @Test
    fun calls_are_safe_false_without_registered_handler() {
        assertFalse(PlaybackQueueCommands.canGoNext())
        assertFalse(PlaybackQueueCommands.canGoPrevious())
        assertFalse(PlaybackQueueCommands.goNext())
        assertFalse(PlaybackQueueCommands.goPrevious())
    }

    @Test
    fun forwards_next_and_previous_to_registered_handler() {
        val handler = FakeHandler()
        PlaybackQueueCommands.register(handler)
        assertTrue(PlaybackQueueCommands.canGoNext())
        assertTrue(PlaybackQueueCommands.canGoPrevious())
        assertTrue(PlaybackQueueCommands.goNext())
        assertTrue(PlaybackQueueCommands.goPrevious())
        assertEquals(1, handler.nextCalls)
        assertEquals(1, handler.previousCalls)

        handler.nextAvailable = false
        assertFalse(PlaybackQueueCommands.goNext())
        assertEquals(2, handler.nextCalls)
    }

    @Test
    fun unregister_only_clears_matching_handler() {
        val first = FakeHandler()
        val second = FakeHandler()
        PlaybackQueueCommands.register(first)
        PlaybackQueueCommands.register(second)
        PlaybackQueueCommands.unregister(first)
        assertTrue(PlaybackQueueCommands.canGoNext())
        PlaybackQueueCommands.unregister(second)
        assertFalse(PlaybackQueueCommands.canGoNext())
    }

    @Test
    fun unregister_latest_handler_falls_back_to_previous_registered_handler() {
        val previous = FakeHandler(nextAvailable = true)
        val latest = FakeHandler(nextAvailable = false, previousAvailable = false)
        PlaybackQueueCommands.register(previous)
        PlaybackQueueCommands.register(latest)
        assertFalse(PlaybackQueueCommands.canGoNext())
        assertFalse(PlaybackQueueCommands.goNext())
        assertEquals(0, previous.nextCalls)

        PlaybackQueueCommands.unregister(latest)
        assertTrue(PlaybackQueueCommands.canGoNext())
        assertTrue(PlaybackQueueCommands.goNext())
        assertEquals(1, previous.nextCalls)
    }

    @Test
    fun session_lifecycle_notifies_listeners_and_keeps_failing_listener_isolated() {
        var goodCalls = 0
        val failing: () -> Unit = { throw IllegalStateException("boom") }
        val good: () -> Unit = { goodCalls++ }
        PlaybackSessionLifecycle.addListener(failing)
        PlaybackSessionLifecycle.addListener(good)
        try {
            PlaybackSessionLifecycle.notifySessionStopped()
            assertEquals(1, goodCalls)
            PlaybackSessionLifecycle.notifySessionStopped()
            assertEquals(2, goodCalls)
        } finally {
            PlaybackSessionLifecycle.removeListener(failing)
            PlaybackSessionLifecycle.removeListener(good)
        }
        PlaybackSessionLifecycle.notifySessionStopped()
        assertEquals(2, goodCalls)
    }

    @Test
    fun remove_listener_and_notify_changed_forward_to_remaining_listeners() {
        var firstCalls = 0
        var secondCalls = 0
        val first: () -> Unit = { firstCalls++ }
        val second: () -> Unit = { secondCalls++ }
        PlaybackQueueCommands.addListener(first)
        PlaybackQueueCommands.addListener(second)
        PlaybackQueueCommands.notifyChanged()
        assertEquals(1, firstCalls)
        assertEquals(1, secondCalls)

        PlaybackQueueCommands.removeListener(first)
        PlaybackQueueCommands.notifyChanged()
        assertEquals(1, firstCalls)
        assertEquals(2, secondCalls)
    }
}
