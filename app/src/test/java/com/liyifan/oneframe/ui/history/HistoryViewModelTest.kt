/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config）、android.app.Application、androidx.lifecycle.SavedStateHandle、kotlinx.coroutines（ExperimentalCoroutinesApi）、kotlinx-coroutines-test（UnconfinedTestDispatcher、runTest）、同包 HistoryViewModel/HistoryUiState/HistoryEntry/HistoryFilter、ui.notice（AppNoticeText、AppNoticeTone）、data.undo.UndoResult 与同包 HistoryViewModelTestSupport（withFixture/awaitReady/awaitOffer/awaitNotice/items/entryIds/testString 等共享夹具）
[OUTPUT]: 导出 HistoryViewModelTest（筛选持久化与就绪状态、收藏切换提示、注入 computationDispatcher、类型/收藏/未看完/标签筛选与删除回落、标记已播完/重置进度/收藏失败的撤销事务与提示、清空历史重置筛选并可整体撤销恢复，7 个用例）
[POS]: test/ui/history 的 HistoryViewModel 成功路径与撤销测试。测试体经 runTest(mainDispatcherRule.testDispatcher) 驱动 StandardTestDispatcher 主调度器；覆盖筛选与分组观察、收藏提示与真实 Room 撤销恢复；夹具与受控 DAO 位于 HistoryViewModelTestSupport.kt，失败回滚与流异常用例位于 HistoryViewModelFailureTest.kt。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.history

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.undo.UndoResult
import com.liyifan.oneframe.domain.HistoryFilter
import com.liyifan.oneframe.ui.notice.AppNoticeText
import com.liyifan.oneframe.ui.notice.AppNoticeTone
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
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
class HistoryViewModelTest : HistoryViewModelTestSupport() {

    @Test
    fun saved_state_restores_and_persists_filter_and_tag_selection() = runTest(mainDispatcherRule.testDispatcher) {
        val handle = SavedStateHandle(
            mapOf(
                "history_filter" to HistoryFilter.VIDEO.name,
                "history_tag_id" to 5L,
            ),
        )
        withFixture(FixtureConfig(savedStateHandle = handle)) { fixture ->
            val viewModel = fixture.viewModel
            val restored = viewModel.awaitReady { state ->
                state.filter == HistoryFilter.VIDEO &&
                    state.selectedTagId == 5L &&
                    state.entryIds() == listOf(1L)
            }
            assertEquals(HistoryFilter.VIDEO, restored.filter)

            viewModel.setFilter(HistoryFilter.AUDIO)
            assertEquals(HistoryFilter.AUDIO.name, handle.get<String>("history_filter"))
            viewModel.setTagFilter(null)
            assertNull(handle.get<Long>("history_tag_id"))

            viewModel.setFilter(HistoryFilter.FAVORITE)
            viewModel.setTagFilter(5L)
            assertEquals(HistoryFilter.FAVORITE.name, handle.get<String>("history_filter"))
            assertEquals(5L, handle.get<Long>("history_tag_id"))

            viewModel.clearFilters()
            viewModel.awaitReady { it.filter == HistoryFilter.ALL && it.selectedTagId == null }
            assertEquals(HistoryFilter.ALL.name, handle.get<String>("history_filter"))
            assertNull(handle.get<Long>("history_tag_id"))
        }
    }

    @Test
    fun favorite_toggle_reports_success_for_add_and_remove() = runTest(mainDispatcherRule.testDispatcher) {
        withFixture { fixture ->
            val viewModel = fixture.viewModel
            val ready = viewModel.awaitReady()
            val gamma = ready.entries.first { entry -> entry.item.id == 3L }

            fixture.notices.clear()
            viewModel.toggleFavorite(gamma.item)
            val favorited = viewModel.awaitReady { state ->
                state.entries.first { entry -> entry.item.id == 3L }.item.isFavorite
            }
            val addNotice = fixture.awaitNotice {
                it.text == AppNoticeText.Plain(testString(R.string.history_message_favorited_format, "Gamma"))
            }
            assertEquals(AppNoticeTone.NEUTRAL, addNotice.tone)
            assertTrue("收藏切换不写撤销日志", fixture.offers.isEmpty())

            fixture.notices.clear()
            val updatedGamma = favorited.entries.first { entry -> entry.item.id == 3L }
            viewModel.toggleFavorite(updatedGamma.item)
            viewModel.awaitReady { state ->
                state.entries.first { entry -> entry.item.id == 3L }.item.isFavorite.not()
            }
            fixture.awaitNotice {
                it.text == AppNoticeText.Plain(testString(R.string.history_message_unfavorited_format, "Gamma"))
            }
        }
    }

    @Test
    fun derived_state_uses_injected_computation_dispatcher() = runTest(mainDispatcherRule.testDispatcher) {
        val recording = RecordingDispatcher(UnconfinedTestDispatcher(testScheduler))
        withFixture(FixtureConfig(computationDispatcher = recording)) { fixture ->
            fixture.viewModel.awaitReady()
            assertTrue("history 派生链必须经注入的 computationDispatcher 调度", recording.dispatchCount > 0)
        }
    }

    @Test
    fun starts_loading_then_builds_ordered_entries_stats_and_applies_filters() = runTest(mainDispatcherRule.testDispatcher) {
        withFixture { fixture ->
            val viewModel = fixture.viewModel
            assertTrue(fixture.states.first() is HistoryUiState.Loading)

            val ready = viewModel.awaitReady { state -> state.tags.map { tag -> tag.id } == listOf(5L) }
            assertEquals(listOf(1L, 2L, 6L, 3L), ready.entryIds())
            assertEquals(4, ready.allEntryCount)
            assertEquals("Movies", ready.entries.first().folderName)
            assertEquals(4, ready.stats.totalCount)
            assertEquals(2, ready.stats.finishedCount)
            assertEquals(2, ready.stats.inProgressCount)
            assertEquals(1, ready.stats.favoriteCount)
            assertEquals(155_000L, ready.stats.watchedDurationMs)
            assertEquals(listOf(5L), ready.tags.map { tag -> tag.id })

            viewModel.setFilter(HistoryFilter.VIDEO)
            viewModel.awaitReady { it.filter == HistoryFilter.VIDEO && it.entryIds() == listOf(1L, 3L) }

            viewModel.setFilter(HistoryFilter.AUDIO)
            viewModel.awaitReady { it.filter == HistoryFilter.AUDIO && it.entryIds() == listOf(2L, 6L) }

            viewModel.setFilter(HistoryFilter.FAVORITE)
            viewModel.awaitReady { it.filter == HistoryFilter.FAVORITE && it.entryIds() == listOf(1L) }

            viewModel.setFilter(HistoryFilter.UNFINISHED)
            viewModel.awaitReady { it.filter == HistoryFilter.UNFINISHED && it.entryIds() == listOf(1L, 6L) }

            viewModel.clearFilters()
            viewModel.awaitReady {
                it.filter == HistoryFilter.ALL &&
                    it.selectedTagId == null &&
                    it.entryIds() == listOf(1L, 2L, 6L, 3L) &&
                    it.stats.totalCount == 4
            }
        }
    }

    @Test
    fun tag_filter_combines_with_type_filter_and_falls_back_when_tag_deleted() = runTest(mainDispatcherRule.testDispatcher) {
        withFixture { fixture ->
            val viewModel = fixture.viewModel
            viewModel.awaitReady { state -> state.tags.map { tag -> tag.id } == listOf(5L) }

            viewModel.setFilter(HistoryFilter.VIDEO)
            viewModel.setTagFilter(5L)
            viewModel.awaitReady {
                it.filter == HistoryFilter.VIDEO &&
                    it.selectedTagId == 5L &&
                    it.entryIds() == listOf(1L)
            }

            viewModel.clearTagFilter()
            viewModel.awaitReady {
                it.selectedTagId == null &&
                    it.filter == HistoryFilter.VIDEO &&
                    it.entryIds() == listOf(1L, 3L)
            }

            viewModel.setTagFilter(999L)
            viewModel.awaitReady { it.selectedTagId == null }

            viewModel.clearFilters()
            viewModel.setTagFilter(5L)
            viewModel.awaitReady { it.selectedTagId == 5L && it.entryIds() == listOf(1L) }

            fixture.tagDao.deleteTag(5L)
            viewModel.awaitReady {
                it.selectedTagId == null &&
                    it.tags.isEmpty() &&
                    it.entryIds() == listOf(1L, 2L, 6L, 3L)
            }
        }
    }

    @Test
    fun mark_watched_reset_progress_and_favorite_failures_use_undo_and_notices() = runTest(mainDispatcherRule.testDispatcher) {
        withFixture { fixture ->
            val viewModel = fixture.viewModel
            val ready = viewModel.awaitReady()
            val alpha = ready.entries.first { entry -> entry.item.id == 1L }
            val beta = ready.entries.first { entry -> entry.item.id == 2L }
            val gamma = ready.entries.first { entry -> entry.item.id == 3L }
            val unknown = ready.entries.first { entry -> entry.item.id == 6L }
            assertMarkWatchedUndoAndUnknownDurationNotice(fixture, alpha, unknown)
            assertResetProgressAndFailureNotices(fixture, alpha, beta, gamma)
        }
    }

    private suspend fun assertMarkWatchedUndoAndUnknownDurationNotice(
        fixture: Fixture,
        alpha: HistoryEntry,
        unknown: HistoryEntry,
    ) {
        val viewModel = fixture.viewModel
        viewModel.markWatched(alpha)
        val watchedOffer = fixture.awaitOffer()
        assertEquals(
            testString(R.string.history_undo_summary_mark_watched_format, "Alpha"),
            watchedOffer.summary,
        )
        viewModel.awaitReady { state ->
            state.entries.first { entry -> entry.item.id == 1L }.item.positionMs == 60_000L
        }
        assertEquals(UndoResult.Restored, fixture.undoRepository.undo(watchedOffer.id))
        viewModel.awaitReady { state ->
            state.entries.first { entry -> entry.item.id == 1L }.item.positionMs == 30_000L
        }

        viewModel.markWatched(unknown)
        fixture.awaitNotice {
            it.text == AppNoticeText.Plain(testString(R.string.history_message_duration_unknown)) &&
                it.tone == AppNoticeTone.NEUTRAL
        }
        assertEquals("时长未知不写撤销日志", 1, fixture.offers.size)
    }

    private suspend fun assertResetProgressAndFailureNotices(
        fixture: Fixture,
        alpha: HistoryEntry,
        beta: HistoryEntry,
        gamma: HistoryEntry,
    ) {
        val viewModel = fixture.viewModel
        fixture.mediaDao.updatePositionFailure = IllegalStateException("db locked")
        fixture.notices.clear()
        viewModel.markWatched(beta)
        fixture.awaitNotice {
            it.text == AppNoticeText.Plain(testString(R.string.history_message_action_failed)) &&
                it.tone == AppNoticeTone.DANGER
        }
        assertEquals("失败回滚不写撤销日志", 1, fixture.offers.size)
        fixture.mediaDao.updatePositionFailure = null

        viewModel.resetProgress(alpha)
        val resetOffer = fixture.awaitOffer(count = 2)
        assertEquals(
            testString(R.string.history_undo_summary_reset_progress_format, "Alpha"),
            resetOffer.summary,
        )
        viewModel.awaitReady { state ->
            state.entries.none { entry -> entry.item.id == 1L } && state.stats.totalCount == 3
        }
        val resetItem = fixture.items().first { entity -> entity.id == 1L }
        assertEquals(0L, resetItem.positionMs)
        assertNull(resetItem.lastPlayedAt)
        assertTrue(resetItem.isFavorite)
        assertEquals(UndoResult.Restored, fixture.undoRepository.undo(resetOffer.id))
        viewModel.awaitReady { state -> state.entryIds() == listOf(1L, 2L, 6L, 3L) }
        val restoredItem = fixture.items().first { entity -> entity.id == 1L }
        assertEquals(30_000L, restoredItem.positionMs)
        assertEquals(300L, restoredItem.lastPlayedAt)

        fixture.mediaDao.favoriteFailure = IllegalStateException("write failed")
        fixture.notices.clear()
        viewModel.toggleFavorite(gamma.item)
        fixture.awaitNotice {
            it.text == AppNoticeText.Plain(testString(R.string.history_message_favorite_failed)) &&
                it.tone == AppNoticeTone.DANGER
        }
        assertFalse(fixture.items().first { entity -> entity.id == 3L }.isFavorite)
        fixture.mediaDao.favoriteFailure = null
    }

    @Test
    fun clear_history_resets_filters_and_undo_restores_rows_and_tags() = runTest(mainDispatcherRule.testDispatcher) {
        withFixture { fixture ->
            val viewModel = fixture.viewModel
            viewModel.awaitReady { state -> state.tags.map { tag -> tag.id } == listOf(5L) }
            viewModel.setFilter(HistoryFilter.VIDEO)
            viewModel.setTagFilter(5L)
            viewModel.awaitReady {
                it.filter == HistoryFilter.VIDEO && it.selectedTagId == 5L && it.entryIds() == listOf(1L)
            }

            viewModel.clearHistory()
            val offer = fixture.awaitOffer()
            assertEquals(testString(R.string.history_undo_summary_clear), offer.summary)
            val cleared = viewModel.awaitReady {
                it.entries.isEmpty() &&
                    it.allEntryCount == 0 &&
                    it.stats.totalCount == 0 &&
                    it.filter == HistoryFilter.ALL &&
                    it.selectedTagId == null
            }
            assertTrue(cleared.entries.isEmpty())
            assertTrue(fixture.items().all { item -> item.lastPlayedAt == null })
            assertEquals(30_000L, fixture.items().first { item -> item.id == 1L }.positionMs)
            assertEquals(60_000L, fixture.items().first { item -> item.id == 2L }.positionMs)

            assertEquals(UndoResult.Restored, fixture.undoRepository.undo(offer.id))
            viewModel.awaitReady { it.entryIds() == listOf(1L, 2L, 6L, 3L) }
            val restored = fixture.items().associateBy { it.id }
            assertEquals(300L, restored.getValue(1L).lastPlayedAt)
            assertEquals(200L, restored.getValue(2L).lastPlayedAt)
            assertEquals(400L, restored.getValue(5L).lastPlayedAt)
            assertEquals(
                "撤销更新前像走 UPDATE 不触发标签关联级联删除",
                setOf(1L to 5L, 5L to 5L),
                fixture.database.tagDao().getCrossRefsForMedia(listOf(1L, 5L))
                    .map { pair -> pair.mediaId to pair.tagId }
                    .toSet(),
            )
            assertFalse(viewModel.uiState.value is HistoryUiState.Loading)
        }
    }
}
