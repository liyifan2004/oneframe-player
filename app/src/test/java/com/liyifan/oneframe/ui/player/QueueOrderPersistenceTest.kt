/*
[INPUT]: 依赖 JUnit 4、kotlinx.coroutines（CoroutineScope/SupervisorJob/flow.first）、kotlinx.coroutines.test（UnconfinedTestDispatcher/runTest）、主源码 PlayerViewModel/PlaybackQueueHandoff/QueueOrderStorage/QueueOrderIdentity/ExternalMediaHandoff/PlayerExternalMediaProvenance/PlaybackSessionHolder、data（MediaRepository/ImportedFolderEntity/MediaItemEntity）、testing（FakeImportedFolderDao/FakeMediaItemDao/FakeTagDao/MainDispatcherRule/cancelAndJoinScope/cancelViewModelScopeAndJoin/makeMediaItem）
[OUTPUT]: 导出 QueueOrderPersistenceTest（手动拖动立即持久化并跨 ViewModel/进程重启保留、来源保存顺序应用且新条目追加末尾缺失条目丢弃、显式恢复自动排序才重置并清除保存顺序、默认顺序队列未保存顺序时不受其他队列影响、回退兄弟队列按文件夹与媒体类型标识持久化顺序、继续播放入口沿用目录排序偏好且与目录入口双向共享手动顺序、清空队列仅保留当前条目并清除保存顺序与随机播放 9 个用例）
[POS]: test/ui/player 的 F-35 队列手动顺序持久化集成单测；以真实 MediaRepository 与 PlayerViewModel 驱动队列交接、拖动、重置与重新进入流程，注入内存队列顺序存储模拟 SharedPreferences 跨进程重启。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.domain.MediaSortField
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.SortDirection
import com.liyifan.oneframe.testing.FakeImportedFolderDao
import com.liyifan.oneframe.testing.FakeMediaItemDao
import com.liyifan.oneframe.testing.FakeTagDao
import com.liyifan.oneframe.testing.MainDispatcherRule
import com.liyifan.oneframe.testing.cancelAndJoinScope
import com.liyifan.oneframe.testing.cancelViewModelScopeAndJoin
import com.liyifan.oneframe.testing.makeMediaItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class QueueOrderPersistenceTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class InMemoryQueueOrderStorage : QueueOrderStorage {
        val orders: MutableMap<String, List<Long>> = mutableMapOf()

        override fun load(queueKey: String): List<Long>? = orders[queueKey]

        override fun save(queueKey: String, ids: List<Long>) {
            if (ids.isEmpty()) {
                orders.remove(queueKey)
            } else {
                orders[queueKey] = ids.toList()
            }
        }

        override fun clear(queueKey: String) {
            orders.remove(queueKey)
        }
    }

    @Before
    fun clearBefore() {
        PlaybackQueueHandoff.clear()
        ExternalMediaHandoff.clear()
        PlayerExternalMediaProvenance.clearForTest()
    }

    @After
    fun clearAfter() {
        PlaybackQueueHandoff.clear()
        ExternalMediaHandoff.clear()
        PlayerExternalMediaProvenance.clearForTest()
        PlaybackSessionHolder.resetForTest()
    }

    private fun items(): List<MediaItemEntity> = listOf(
        makeMediaItem(id = 1L, folderId = 1L, title = "Ep1", fileName = "ep1.mp4", mediaType = MediaType.VIDEO, relativePath = "ep1.mp4", parentPath = "", durationMs = 60_000L),
        makeMediaItem(id = 2L, folderId = 1L, title = "Ep2", fileName = "ep2.mp4", mediaType = MediaType.VIDEO, relativePath = "ep2.mp4", parentPath = "", durationMs = 60_000L),
        makeMediaItem(id = 3L, folderId = 1L, title = "Ep3", fileName = "ep3.mp4", mediaType = MediaType.VIDEO, relativePath = "ep3.mp4", parentPath = "", durationMs = 60_000L),
        makeMediaItem(id = 4L, folderId = 1L, title = "Ep4", fileName = "ep4.mp4", mediaType = MediaType.VIDEO, relativePath = "ep4.mp4", parentPath = "", durationMs = 60_000L),
    )

    private class Fixture(
        val repository: MediaRepository,
        val externalScope: CoroutineScope,
    )

    private fun chineseItems(): List<MediaItemEntity> = listOf(
        makeMediaItem(id = 1L, folderId = 1L, title = "第一集", fileName = "第一集.mp4", mediaType = MediaType.VIDEO, relativePath = "第一集.mp4", parentPath = "", durationMs = 60_000L),
        makeMediaItem(id = 2L, folderId = 1L, title = "第三集", fileName = "第三集.mp4", mediaType = MediaType.VIDEO, relativePath = "第三集.mp4", parentPath = "", durationMs = 60_000L),
        makeMediaItem(id = 3L, folderId = 1L, title = "第二集", fileName = "第二集.mp4", mediaType = MediaType.VIDEO, relativePath = "第二集.mp4", parentPath = "", durationMs = 60_000L),
        makeMediaItem(id = 4L, folderId = 1L, title = "第十集", fileName = "第十集.mp4", mediaType = MediaType.VIDEO, relativePath = "第十集.mp4", parentPath = "", durationMs = 60_000L),
    )

    private fun fixture(
        testScheduler: kotlinx.coroutines.test.TestCoroutineScheduler,
        initialItems: List<MediaItemEntity> = items(),
    ): Fixture {
        val mediaDao = FakeMediaItemDao(initial = initialItems)
        val folderDao = FakeImportedFolderDao(
            initial = listOf(
                ImportedFolderEntity(id = 1L, name = "Movies", sourcePath = "Movies", importedAt = 1L),
            ),
            mediaDao = mediaDao,
        )
        val externalScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))
        val repository = MediaRepository(
            folderDao = folderDao,
            mediaItemDao = mediaDao,
            externalScope = externalScope,
            tagDao = FakeTagDao(),
            associationDispatcher = UnconfinedTestDispatcher(testScheduler),
        )
        return Fixture(repository = repository, externalScope = externalScope)
    }

    private suspend fun PlayerViewModel.awaitLoaded(): PlayerUiState = uiState.first { !it.isLoading }

    private suspend fun TestScope.withFixture(
        queueOrderStorage: QueueOrderStorage,
        initialItems: List<MediaItemEntity> = items(),
        block: suspend TestScope.(Fixture, QueueOrderStorage) -> Unit,
    ) {
        val created = fixture(testScheduler, initialItems)
        try {
            block(created, queueOrderStorage)
        } finally {
            created.externalScope.cancelAndJoinScope()
        }
    }

    @Test
    fun manual_drag_persists_immediately_and_survives_reentry() = runTest(mainDispatcherRule.testDispatcher) {
        val storage = InMemoryQueueOrderStorage()
        val queueKey = "folder:manual"
        withFixture(storage) { fixture, orderStorage ->
            PlaybackQueueHandoff.set(listOf(1L, 2L, 3L), initialMediaId = 1L, queueKey = queueKey)
            val first = PlayerViewModel(
                repository = fixture.repository,
                mediaId = 1L,
                queueOrderStorage = orderStorage,
            )
            try {
                val loaded = first.awaitLoaded()
                assertEquals(listOf(1L, 2L, 3L), loaded.siblings.map { it.id })
                assertFalse(loaded.queueOrderIsManual)

                first.moveQueueIndex(fromIndex = 0, toIndex = 2)
                val moved = first.uiState.value
                assertEquals(listOf(2L, 3L, 1L), moved.siblings.map { it.id })
                assertEquals(2, moved.currentIndex)
                assertTrue("手动拖动后立即可见手动排序标记", moved.queueOrderIsManual)
                assertEquals(
                    "手动拖动后立即写入队列顺序存储",
                    listOf(2L, 3L, 1L),
                    orderStorage.load(queueKey),
                )
            } finally {
                first.cancelViewModelScopeAndJoin()
            }

            PlaybackQueueHandoff.set(listOf(1L, 2L, 3L), initialMediaId = 1L, queueKey = queueKey)
            val second = PlayerViewModel(
                repository = fixture.repository,
                mediaId = 1L,
                queueOrderStorage = orderStorage,
            )
            try {
                val restored = second.awaitLoaded()
                assertEquals("再次进入同一队列保持手动顺序", listOf(2L, 3L, 1L), restored.siblings.map { it.id })
                assertEquals("当前媒体位于手动顺序中的新下标", 2, restored.currentIndex)
                assertEquals(1L, restored.item?.id)
                assertTrue(restored.queueOrderIsManual)
            } finally {
                second.cancelViewModelScopeAndJoin()
            }
        }
    }

    @Test
    fun saved_order_applies_keeps_new_items_at_end_and_drops_missing() = runTest(mainDispatcherRule.testDispatcher) {
        val storage = InMemoryQueueOrderStorage()
        val queueKey = "folder:filtered"
        storage.save(queueKey, listOf(3L, 1L, 99L))
        withFixture(storage) { fixture, orderStorage ->
            PlaybackQueueHandoff.set(listOf(1L, 2L, 3L, 4L), initialMediaId = 2L, queueKey = queueKey)
            val viewModel = PlayerViewModel(
                repository = fixture.repository,
                mediaId = 2L,
                queueOrderStorage = orderStorage,
            )
            try {
                val state = viewModel.awaitLoaded()
                assertEquals(
                    "缺失的 99 丢弃，新条目 2/4 按来源顺序稳定追加在末尾",
                    listOf(3L, 1L, 2L, 4L),
                    state.siblings.map { it.id },
                )
                assertEquals(2, state.currentIndex)
                assertEquals(2L, state.item?.id)
                assertTrue(state.queueOrderIsManual)
            } finally {
                viewModel.cancelViewModelScopeAndJoin()
            }
        }
    }

    @Test
    fun explicit_reset_restores_auto_order_clears_storage_and_disables_shuffle() = runTest(mainDispatcherRule.testDispatcher) {
        val storage = InMemoryQueueOrderStorage()
        val queueKey = "folder:reset"
        withFixture(storage) { fixture, orderStorage ->
            PlaybackQueueHandoff.set(listOf(1L, 2L, 3L), initialMediaId = 2L, queueKey = queueKey)
            val viewModel = PlayerViewModel(
                repository = fixture.repository,
                mediaId = 2L,
                queueOrderStorage = orderStorage,
            )
            try {
                viewModel.awaitLoaded()
                viewModel.moveQueueIndex(fromIndex = 0, toIndex = 2)
                assertEquals(listOf(2L, 3L, 1L), viewModel.uiState.value.siblings.map { it.id })
                assertEquals(listOf(2L, 3L, 1L), orderStorage.load(queueKey))

                viewModel.resetQueueOrder()
                val reset = viewModel.uiState.value
                assertEquals("显式恢复自动排序回到来源默认顺序", listOf(1L, 2L, 3L), reset.siblings.map { it.id })
                assertEquals("当前媒体仍保持为 2 并定位到自动顺序下标", 1, reset.currentIndex)
                assertEquals(2L, reset.item?.id)
                assertFalse(reset.shuffleEnabled)
                assertFalse("恢复后不再处于手动排序", reset.queueOrderIsManual)
                assertNull("恢复自动排序清除已保存顺序", orderStorage.load(queueKey))
            } finally {
                viewModel.cancelViewModelScopeAndJoin()
            }

            PlaybackQueueHandoff.set(listOf(1L, 2L, 3L), initialMediaId = 2L, queueKey = queueKey)
            val reentered = PlayerViewModel(
                repository = fixture.repository,
                mediaId = 2L,
                queueOrderStorage = orderStorage,
            )
            try {
                val state = reentered.awaitLoaded()
                assertEquals("重置后再次进入自动排序", listOf(1L, 2L, 3L), state.siblings.map { it.id })
                assertEquals(1, state.currentIndex)
                assertFalse(state.queueOrderIsManual)
            } finally {
                reentered.cancelViewModelScopeAndJoin()
            }
        }
    }

    @Test
    fun order_store_is_scoped_by_queue_identity() = runTest(mainDispatcherRule.testDispatcher) {
        val storage = InMemoryQueueOrderStorage()
        withFixture(storage) { fixture, orderStorage ->
            PlaybackQueueHandoff.set(listOf(1L, 2L, 3L), initialMediaId = 1L, queueKey = "folder:A")
            val saved = PlayerViewModel(
                repository = fixture.repository,
                mediaId = 1L,
                queueOrderStorage = orderStorage,
            )
            try {
                saved.awaitLoaded()
                saved.moveQueueIndex(fromIndex = 0, toIndex = 1)
                assertEquals(listOf(2L, 1L, 3L), orderStorage.load("folder:A"))
            } finally {
                saved.cancelViewModelScopeAndJoin()
            }

            PlaybackQueueHandoff.set(listOf(1L, 2L, 3L), initialMediaId = 1L, queueKey = "folder:B")
            val other = PlayerViewModel(
                repository = fixture.repository,
                mediaId = 1L,
                queueOrderStorage = orderStorage,
            )
            try {
                val state = other.awaitLoaded()
                assertEquals("其他队列标识不应用已保存顺序", listOf(1L, 2L, 3L), state.siblings.map { it.id })
                assertFalse(state.queueOrderIsManual)
            } finally {
                other.cancelViewModelScopeAndJoin()
            }
        }
    }

    @Test
    fun sibling_fallback_queue_persists_by_folder_and_media_type() = runTest(mainDispatcherRule.testDispatcher) {
        val storage = InMemoryQueueOrderStorage()
        val siblingKey = QueueOrderIdentity.sibling(folderId = 1L, parentPath = "", mediaType = MediaType.VIDEO.name)
        withFixture(storage) { fixture, orderStorage ->
            val viewModel = PlayerViewModel(
                repository = fixture.repository,
                mediaId = 2L,
                queueOrderStorage = orderStorage,
            )
            try {
                val loaded = viewModel.awaitLoaded()
                assertEquals("兄弟队列自然序", listOf(1L, 2L, 3L, 4L), loaded.siblings.map { it.id })
                viewModel.moveQueueIndex(fromIndex = 3, toIndex = 0)
                assertEquals(listOf(4L, 1L, 2L, 3L), orderStorage.load(siblingKey))
            } finally {
                viewModel.cancelViewModelScopeAndJoin()
            }

            val reentered = PlayerViewModel(
                repository = fixture.repository,
                mediaId = 2L,
                queueOrderStorage = orderStorage,
            )
            try {
                val state = reentered.awaitLoaded()
                assertEquals("兄弟队列再次进入保持手动顺序", listOf(4L, 1L, 2L, 3L), state.siblings.map { it.id })
                assertEquals(2, state.currentIndex)
                assertTrue(state.queueOrderIsManual)
            } finally {
                reentered.cancelViewModelScopeAndJoin()
            }
        }
    }

    @Test
    fun continue_playing_entry_uses_persisted_folder_sort_preference() = runTest(mainDispatcherRule.testDispatcher) {
        val storage = InMemoryQueueOrderStorage()
        val preference = QueueSortPreference(MediaSortField.NATURAL_DIGITS, SortDirection.ASC)
        withFixture(storage, initialItems = chineseItems()) { fixture, orderStorage ->
            val viewModel = PlayerViewModel(
                repository = fixture.repository,
                mediaId = 1L,
                queueOrderStorage = orderStorage,
                queueSortPreferenceProvider = { preference },
            )
            try {
                val loaded = viewModel.awaitLoaded()
                assertEquals(
                    "继续播放入口按持久化自然排序（数字）排列，不回落名称排序",
                    listOf(1L, 3L, 2L, 4L),
                    loaded.siblings.map { it.id },
                )
            } finally {
                viewModel.cancelViewModelScopeAndJoin()
            }
        }
    }

    @Test
    fun manual_order_from_folder_entry_loads_in_continue_playing() = runTest(mainDispatcherRule.testDispatcher) {
        val storage = InMemoryQueueOrderStorage()
        val preference = QueueSortPreference(MediaSortField.NATURAL_DIGITS, SortDirection.ASC)
        val folderKey = QueueOrderIdentity.siblingFolderQueueKey(chineseItems().first(), preference)
        val naturalOrderIds = listOf(1L, 3L, 2L, 4L)
        withFixture(storage, initialItems = chineseItems()) { fixture, orderStorage ->
            PlaybackQueueHandoff.set(naturalOrderIds, initialMediaId = 1L, queueKey = folderKey)
            val folderEntry = PlayerViewModel(
                repository = fixture.repository,
                mediaId = 1L,
                queueOrderStorage = orderStorage,
                queueSortPreferenceProvider = { preference },
            )
            try {
                folderEntry.awaitLoaded()
                folderEntry.moveQueueIndex(fromIndex = 2, toIndex = 0)
                assertEquals("目录入口手动排序写入目录队列标识", listOf(2L, 1L, 3L, 4L), orderStorage.load(folderKey))
            } finally {
                folderEntry.cancelViewModelScopeAndJoin()
            }

            val continueEntry = PlayerViewModel(
                repository = fixture.repository,
                mediaId = 1L,
                queueOrderStorage = orderStorage,
                queueSortPreferenceProvider = { preference },
            )
            try {
                val loaded = continueEntry.awaitLoaded()
                assertEquals("继续播放入口读取目录入口保存的手动顺序", listOf(2L, 1L, 3L, 4L), loaded.siblings.map { it.id })
                assertTrue("继续播放入口识别为手动排序", loaded.queueOrderIsManual)
            } finally {
                continueEntry.cancelViewModelScopeAndJoin()
            }
        }
    }

    @Test
    fun manual_order_from_continue_playing_loads_in_folder_entry() = runTest(mainDispatcherRule.testDispatcher) {
        val storage = InMemoryQueueOrderStorage()
        val preference = QueueSortPreference(MediaSortField.NATURAL_DIGITS, SortDirection.ASC)
        val folderKey = QueueOrderIdentity.siblingFolderQueueKey(chineseItems().first(), preference)
        val siblingKey = QueueOrderIdentity.sibling(folderId = 1L, parentPath = "", mediaType = MediaType.VIDEO.name)
        val naturalOrderIds = listOf(1L, 3L, 2L, 4L)
        withFixture(storage, initialItems = chineseItems()) { fixture, orderStorage ->
            val continueEntry = PlayerViewModel(
                repository = fixture.repository,
                mediaId = 1L,
                queueOrderStorage = orderStorage,
                queueSortPreferenceProvider = { preference },
            )
            try {
                continueEntry.awaitLoaded()
                continueEntry.moveQueueIndex(fromIndex = 0, toIndex = 3)
                assertEquals("继续播放入口手动排序同步写入目录队列标识", listOf(3L, 2L, 4L, 1L), orderStorage.load(folderKey))
                assertEquals("继续播放入口手动排序同步写入兄弟队列标识", listOf(3L, 2L, 4L, 1L), orderStorage.load(siblingKey))
            } finally {
                continueEntry.cancelViewModelScopeAndJoin()
            }

            PlaybackQueueHandoff.set(naturalOrderIds, initialMediaId = 1L, queueKey = folderKey)
            val folderReentry = PlayerViewModel(
                repository = fixture.repository,
                mediaId = 1L,
                queueOrderStorage = orderStorage,
                queueSortPreferenceProvider = { preference },
            )
            try {
                val loaded = folderReentry.awaitLoaded()
                assertEquals("目录再次进入读取继续播放入口保存的手动顺序", listOf(3L, 2L, 4L, 1L), loaded.siblings.map { it.id })
            } finally {
                folderReentry.cancelViewModelScopeAndJoin()
            }
        }
    }

    @Test
    fun clear_queue_keeps_current_item_clears_saved_order_and_disables_shuffle() = runTest(mainDispatcherRule.testDispatcher) {
        val storage = InMemoryQueueOrderStorage()
        val queueKey = "folder:clear"
        withFixture(storage) { fixture, orderStorage ->
            PlaybackQueueHandoff.set(listOf(1L, 2L, 3L, 4L), initialMediaId = 2L, queueKey = queueKey)
            val viewModel = PlayerViewModel(
                repository = fixture.repository,
                mediaId = 2L,
                queueOrderStorage = orderStorage,
            )
            try {
                viewModel.awaitLoaded()
                viewModel.moveQueueIndex(fromIndex = 0, toIndex = 2)
                assertEquals(listOf(2L, 3L, 1L, 4L), viewModel.uiState.value.siblings.map { it.id })
                viewModel.setShuffle(true)
                viewModel.removeQueueIndex(index = viewModel.uiState.value.siblings.indexOfFirst { it.id != 2L })
                viewModel.clearQueue()
                val state = viewModel.uiState.value
                assertEquals("清空后仅保留当前播放条目", listOf(2L), state.siblings.map { it.id })
                assertEquals(0, state.currentIndex)
                assertEquals(2L, state.item?.id)
                assertFalse("清空后关闭随机播放", state.shuffleEnabled)
                assertFalse("清空后不再标记手动排序", state.queueOrderIsManual)
                assertNull("清空后清除撤销移除记录", state.undoQueueRemoval)
                assertNull("清空后清除已保存手动顺序", orderStorage.load(queueKey))
            } finally {
                viewModel.cancelViewModelScopeAndJoin()
            }
        }
    }
}
