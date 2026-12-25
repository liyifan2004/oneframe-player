/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、ApplicationProvider）、android.app.Application、androidx.lifecycle（SavedStateHandle、ViewModelProvider、MutableCreationExtras）、kotlinx.coroutines（Dispatchers、ExperimentalCoroutinesApi、delay、withContext）、kotlinx-coroutines-test.runTest、同包 HistoryViewModel/HistoryUiState/HistoryEntry/HistoryFilter/HistoryViewModelTestSupport 共享夹具、data.ImportedFolderEntity、data.undo.UndoResult、domain.HistoryFilter、testing.makeMediaItem 与 ui.notice（AppNoticeText、AppNoticeTone）
[OUTPUT]: 导出 HistoryViewModelFailureTest（移出历史与隐藏条目撤销及失败回滚、隐藏条目计数统计与归零、历史/文件夹流失败转 Error 与 retryLoad 重订阅、标签摘要与关联流重启、Ready 默认构造统计、重置进度与清空历史写库失败回滚、隐藏流观察失败回退 0、根目录位置判定、未知筛选名回落 ALL、工厂缺少 OneFrameApplication 报错，12 个用例）
[POS]: test/ui/history 的 HistoryViewModel 失败回滚、观察流异常与边界测试。测试体经 runTest(mainDispatcherRule.testDispatcher) 驱动 StandardTestDispatcher 主调度器，真实时间等待显式切到 Dispatchers.Default；与 HistoryViewModelTest 共享 HistoryViewModelTestSupport.kt 夹具，所有用例保留在独立类中以满足单类体积门禁。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.history

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.MutableCreationExtras
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.undo.UndoResult
import com.liyifan.oneframe.domain.HistoryFilter
import com.liyifan.oneframe.testing.makeMediaItem
import com.liyifan.oneframe.ui.notice.AppNoticeText
import com.liyifan.oneframe.ui.notice.AppNoticeTone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class HistoryViewModelFailureTest : HistoryViewModelTestSupport() {
    @Test
    fun remove_entry_is_undoable_and_reports_missing_entry_failure() = runTest(mainDispatcherRule.testDispatcher) {
        withFixture { fixture ->
            val viewModel = fixture.viewModel
            val ready = viewModel.awaitReady()
            val alpha = ready.entries.first { entry -> entry.item.id == 1L }
            val neverPlayed = HistoryEntry(
                item = fixture.items().first { entity -> entity.id == 4L },
                folderName = "Movies",
            )

            viewModel.removeEntry(alpha)
            val offer = fixture.awaitOffer()
            assertEquals(
                testString(R.string.history_undo_summary_removed_format, "Alpha"),
                offer.summary,
            )
            viewModel.awaitReady { it.entryIds() == listOf(2L, 6L, 3L) }
            val removedItem = fixture.items().first { entity -> entity.id == 1L }
            assertNull(removedItem.lastPlayedAt)
            assertEquals("移出历史保留观看进度", 30_000L, removedItem.positionMs)

            assertEquals(UndoResult.Restored, fixture.undoRepository.undo(offer.id))
            val restored = viewModel.awaitReady { it.entryIds() == listOf(1L, 2L, 6L, 3L) }
            assertEquals(300L, restored.entries.first { entry -> entry.item.id == 1L }.item.lastPlayedAt)
            assertEquals(UndoResult.AlreadyRestored, fixture.undoRepository.undo(offer.id))

            fixture.notices.clear()
            viewModel.removeEntry(neverPlayed)
            fixture.awaitNotice {
                it.text == AppNoticeText.Plain(testString(R.string.history_message_remove_failed)) &&
                    it.tone == AppNoticeTone.DANGER
            }
            assertEquals("缺失记录失败不写撤销日志", 1, fixture.offers.size)

            fixture.notices.clear()
            fixture.mediaDao.clearLastPlayedFailure = IllegalStateException("db busy")
            viewModel.removeEntry(alpha)
            fixture.awaitNotice {
                it.text == AppNoticeText.Plain(testString(R.string.history_message_remove_failed)) &&
                    it.tone == AppNoticeTone.DANGER
            }
            assertEquals("写库失败不写撤销日志", 1, fixture.offers.size)
            fixture.mediaDao.clearLastPlayedFailure = null
            assertEquals(300L, fixture.items().first { entity -> entity.id == 1L }.lastPlayedAt)
        }
    }

    @Test
    fun hide_entry_is_undoable_isolated_per_offer_and_reports_failure() = runTest(mainDispatcherRule.testDispatcher) {
        withFixture { fixture ->
            val viewModel = fixture.viewModel
            val ready = viewModel.awaitReady()
            val beta = ready.entries.first { entry -> entry.item.id == 2L }
            val gamma = ready.entries.first { entry -> entry.item.id == 3L }

            viewModel.hideEntry(beta)
            val betaOffer = fixture.awaitOffer(count = 1)
            assertEquals(
                testString(R.string.history_undo_summary_hidden_format, "Beta"),
                betaOffer.summary,
            )
            viewModel.awaitReady { it.entryIds() == listOf(1L, 6L, 3L) }
            assertTrue(fixture.items().first { entity -> entity.id == 2L }.isHidden)

            viewModel.hideEntry(gamma)
            val gammaOffer = fixture.awaitOffer(count = 2)
            assertEquals(
                testString(R.string.history_undo_summary_hidden_format, "Gamma"),
                gammaOffer.summary,
            )
            viewModel.awaitReady { it.entryIds() == listOf(1L, 6L) }

            assertEquals(UndoResult.Restored, fixture.undoRepository.undo(betaOffer.id))
            viewModel.awaitReady { it.entryIds() == listOf(1L, 2L, 6L) }
            assertFalse(fixture.items().first { entity -> entity.id == 2L }.isHidden)
            assertTrue("各自独立撤销：Gamma 仍保持隐藏", fixture.items().first { entity -> entity.id == 3L }.isHidden)

            assertEquals(UndoResult.Restored, fixture.undoRepository.undo(gammaOffer.id))
            viewModel.awaitReady { it.entryIds() == listOf(1L, 2L, 6L, 3L) }

            fixture.notices.clear()
            fixture.mediaDao.hiddenFailure = IllegalStateException("write failed")
            viewModel.hideEntry(beta)
            fixture.awaitNotice {
                it.text == AppNoticeText.Plain(testString(R.string.history_message_hide_failed)) &&
                    it.tone == AppNoticeTone.DANGER
            }
            assertEquals("隐藏失败不写撤销日志", 2, fixture.offers.size)
            assertFalse(fixture.items().first { entity -> entity.id == 2L }.isHidden)
            fixture.mediaDao.hiddenFailure = null
        }
    }

    @Test
    fun ready_state_exposes_hidden_count_and_tracks_hide_entry() = runTest(mainDispatcherRule.testDispatcher) {
        withFixture { fixture ->
            val viewModel = fixture.viewModel
            val ready = viewModel.awaitReady { state -> state.hiddenCount == 1 }
            assertEquals(
                "隐藏且已播放条目数进入 Ready 供全隐藏空态区分",
                1,
                ready.hiddenCount,
            )
            viewModel.hideEntry(ready.entries.first())
            viewModel.awaitReady { state -> state.hiddenCount == 2 }
        }
    }

    @Test
    fun hidden_count_ignores_unplayed_hidden_items_and_clears_with_history() = runTest(mainDispatcherRule.testDispatcher) {
        withFixture { fixture ->
            val viewModel = fixture.viewModel
            viewModel.awaitReady { state -> state.hiddenCount == 1 }
            fixture.database.mediaItemDao().setHidden(4L, true)
            val firstEntry = viewModel.awaitReady().entries.first()
            viewModel.hideEntry(firstEntry)
            val afterHide = viewModel.awaitReady { state -> state.hiddenCount == 2 }
            assertEquals("未播放过的隐藏条目不计入隐藏历史数", 2, afterHide.hiddenCount)
            viewModel.clearHistory()
            val cleared = viewModel.awaitReady { state ->
                state.allEntryCount == 0 && state.hiddenCount == 0
            }
            assertEquals("清空历史后隐藏且已播放条目数归零", 0, cleared.hiddenCount)
        }
    }

    @Test
    fun folder_stream_failure_maps_to_error_and_retry_resubscribes() = runTest(mainDispatcherRule.testDispatcher) {
        val toggle = FailureToggle(fail = true)
        withFixture(FixtureConfig(folderFailure = toggle)) { fixture ->
            val viewModel = fixture.viewModel
            viewModel.awaitError()
            assertEquals(HistoryUiState.Error, viewModel.uiState.value)
            toggle.fail = false
            viewModel.retryLoad()
            val ready = viewModel.awaitReady()
            assertEquals(listOf(1L, 2L, 6L, 3L), ready.entryIds())
        }
    }

    @Test
    fun retry_load_resubscribes_tag_summaries_and_tag_pairs() = runTest(mainDispatcherRule.testDispatcher) {
        val toggle = FailureToggle(fail = true)
        withFixture(FixtureConfig(tagFailure = toggle)) { fixture ->
            val viewModel = fixture.viewModel
            val before = viewModel.awaitReady()
            assertTrue("标签流失败时标签摘要应为空", before.tags.isEmpty())

            toggle.fail = false
            viewModel.retryLoad()
            viewModel.awaitReady { state -> state.tags.map { tag -> tag.id } == listOf(5L) }
            viewModel.setTagFilter(5L)
            viewModel.awaitReady { state ->
                state.selectedTagId == 5L && state.entryIds() == listOf(1L)
            }
        }
    }

    @Test
    fun ready_state_defaults_derive_counts_from_entries() {
        val favorite = HistoryEntry(
            item = makeMediaItem(id = 1L, title = "Alpha", isFavorite = true),
            folderName = "Movies",
        )
        val ready = HistoryUiState.Ready(entries = listOf(favorite))
        assertEquals(1, ready.allEntryCount)
        assertEquals(1, ready.stats.totalCount)
        assertEquals(0, ready.stats.finishedCount)
        assertEquals(0, ready.stats.inProgressCount)
        assertEquals(1, ready.stats.favoriteCount)
        assertEquals(0L, ready.stats.watchedDurationMs)
        assertEquals(HistoryFilter.ALL, ready.filter)
        assertNull(ready.selectedTagId)
        assertTrue(ready.tags.isEmpty())
        assertEquals(0, ready.hiddenCount)
    }

    @Test
    fun reset_progress_and_clear_history_failures_rollback_with_notice() = runTest(mainDispatcherRule.testDispatcher) {
        withFixture { fixture ->
            val viewModel = fixture.viewModel
            val ready = viewModel.awaitReady()
            val alpha = ready.entries.first { entry -> entry.item.id == 1L }

            fixture.notices.clear()
            fixture.mediaDao.resetPlaybackFailure = IllegalStateException("reset failed")
            viewModel.resetProgress(alpha)
            fixture.awaitNotice {
                it.text == AppNoticeText.Plain(testString(R.string.history_message_action_failed)) &&
                    it.tone == AppNoticeTone.DANGER
            }
            assertTrue("重置进度失败不写撤销日志", fixture.offers.isEmpty())
            val unchanged = fixture.items().first { entity -> entity.id == 1L }
            assertEquals("失败回滚保留观看进度", 30_000L, unchanged.positionMs)
            assertEquals("失败回滚保留播放时间", 300L, unchanged.lastPlayedAt)
            fixture.mediaDao.resetPlaybackFailure = null

            fixture.notices.clear()
            val playedBeforeClear = fixture.items().count { item -> (item.lastPlayedAt ?: 0L) > 0L }
            fixture.mediaDao.clearRecentPlayedFailure = IllegalStateException("clear failed")
            viewModel.clearHistory()
            fixture.awaitNotice {
                it.text == AppNoticeText.Plain(testString(R.string.history_message_clear_failed)) &&
                    it.tone == AppNoticeTone.DANGER
            }
            assertTrue("清空历史失败不写撤销日志", fixture.offers.isEmpty())
            val afterClearFailure = fixture.items().filter { item -> (item.lastPlayedAt ?: 0L) > 0L }
            assertEquals("失败回滚保留全部历史记录（含隐藏条目）", playedBeforeClear, afterClearFailure.size)
            fixture.mediaDao.clearRecentPlayedFailure = null
        }
    }

    @Test
    fun hidden_observation_failure_keeps_history_ready_with_zero_hidden_count() = runTest(mainDispatcherRule.testDispatcher) {
        withFixture(FixtureConfig(hiddenFailure = true)) { fixture ->
            val ready = fixture.viewModel.awaitReady { state -> state.entryIds() == listOf(1L, 2L, 6L, 3L) }
            withContext(Dispatchers.Default) { delay(50) }
            assertEquals("隐藏流观察失败回退 0", 0, ready.hiddenCount)
            val current = fixture.viewModel.uiState.value as HistoryUiState.Ready
            assertEquals(0, current.hiddenCount)
            assertEquals(listOf(1L, 2L, 6L, 3L), current.entryIds())
        }
    }

    @Test
    fun build_entries_marks_root_location_using_folder_source_path_and_parent_path() = runTest(mainDispatcherRule.testDispatcher) {
        withFixture { fixture ->
            fixture.database.importedFolderDao().insert(
                ImportedFolderEntity(id = 2L, name = "Library", sourcePath = "", importedAt = 2L),
            )
            fixture.database.mediaItemDao().insertAll(
                listOf(
                    makeMediaItem(
                        id = 7L,
                        folderId = 2L,
                        title = "RootItem",
                        parentPath = "",
                        lastPlayedAt = 500L,
                    ),
                    makeMediaItem(
                        id = 8L,
                        folderId = 2L,
                        title = "NestedItem",
                        parentPath = "Sub",
                        lastPlayedAt = 450L,
                    ),
                ),
            )
            // 历史条目流与文件夹流由 Room 分别推送，等待两条流均反映新插入目录后再断言根目录归属。
            val ready = fixture.viewModel.awaitReady { state ->
                val entry7 = state.entries.firstOrNull { entry -> entry.item.id == 7L }
                val entry8 = state.entries.firstOrNull { entry -> entry.item.id == 8L }
                val entry1 = state.entries.firstOrNull { entry -> entry.item.id == 1L }
                entry7?.isRootLocation == true &&
                    entry8?.isRootLocation == false &&
                    entry1?.isRootLocation == false
            }
            val entriesById = ready.entries.associateBy { entry -> entry.item.id }
            assertTrue("空 sourcePath 且空 parentPath 判定为根目录", entriesById.getValue(7L).isRootLocation)
            assertFalse("非空 parentPath 不判定为根目录", entriesById.getValue(8L).isRootLocation)
            assertFalse("非空 sourcePath 不判定为根目录", entriesById.getValue(1L).isRootLocation)
        }
    }

    @Test
    fun saved_state_with_unknown_filter_name_falls_back_to_all() = runTest(mainDispatcherRule.testDispatcher) {
        val handle = SavedStateHandle(
            mapOf(
                "history_filter" to "NOT_A_FILTER",
                "history_tag_id" to 999L,
            ),
        )
        withFixture(FixtureConfig(savedStateHandle = handle)) { fixture ->
            val ready = fixture.viewModel.awaitReady { state -> state.entryIds() == listOf(1L, 2L, 6L, 3L) }
            assertEquals(HistoryFilter.ALL, ready.filter)
            assertNull(ready.selectedTagId)
        }
    }

    @Test
    fun factory_requires_oneframe_application() = runTest(mainDispatcherRule.testDispatcher) {
        withFixture { fixture ->
            val factory = HistoryViewModel.factory(fixture.repository)
            val extras = MutableCreationExtras().apply {
                set(
                    ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY,
                    ApplicationProvider.getApplicationContext<Application>(),
                )
            }
            val error = runCatching { factory.create(HistoryViewModel::class.java, extras) }.exceptionOrNull()
            assertTrue(
                "工厂需要 OneFrameApplication 提供撤销仓库与资源文案",
                error is IllegalStateException && error.message.orEmpty().contains("OneFrameApplication"),
            )
        }
    }
}
