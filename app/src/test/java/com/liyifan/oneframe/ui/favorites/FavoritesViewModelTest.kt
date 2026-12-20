/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config）、android.app.Application、androidx.lifecycle.SavedStateHandle、kotlinx.coroutines（ExperimentalCoroutinesApi）、kotlinx-coroutines-test.runTest、同包 FavoritesViewModel/FavoritesUiState/RecordingDispatcher/FixtureConfig/awaitReady/awaitNotice/testFavoritesString 等共享夹具、data（TagEntity、undo.UndoResult）、domain（FavoritesFilter、MediaSortField、MediaType、SortDirection）、testing.makeMediaItem 与 ui.notice（AppNoticeText、AppNoticeTone）
[OUTPUT]: 导出 FavoritesViewModelTest（注入 computationDispatcher 断言派生链调度、收藏聚合统计与类型/标签筛选排序切换、多条目逐条独立撤销、空命中标签保留未筛选收藏总数与结构化根目录判定、SavedStateHandle 筛选标签与排序持久化恢复、清除全部收藏含隐藏收藏可整体撤销、批量取消收藏可撤销、同值选项不写持久化且 tagFilterActive 随选择切换，8 个用例）
[POS]: test/ui/favorites 的 FavoritesViewModel 成功路径、筛选排序与撤销恢复测试。测试体经 runTest(mainDispatcherRule.testDispatcher) 驱动 StandardTestDispatcher 主调度器；夹具与受控 DAO 位于 FavoritesViewModelTestSupport.kt，失败回滚、数据流异常与工厂用例位于 FavoritesViewModelFailureTest.kt。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.favorites

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.TagEntity
import com.liyifan.oneframe.data.undo.UndoResult
import com.liyifan.oneframe.domain.FavoritesFilter
import com.liyifan.oneframe.domain.MediaSortField
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.SortDirection
import com.liyifan.oneframe.testing.makeMediaItem
import com.liyifan.oneframe.ui.notice.AppNoticeText
import com.liyifan.oneframe.ui.notice.AppNoticeTone
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class FavoritesViewModelTest : FavoritesViewModelTestSupport() {
    @Test
    fun derived_state_uses_injected_computation_dispatcher() = runTest(mainDispatcherRule.testDispatcher) {
        val recording = RecordingDispatcher()
        withFixture(FixtureConfig(computationDispatcher = recording)) { fixture ->
            fixture.viewModel.awaitReady()
            assertTrue("收藏派生链必须经注入的 computationDispatcher 调度", recording.dispatchCount > 0)
        }
    }

    @Test
    fun aggregates_favorites_stats_and_supports_type_tag_and_sort_changes() = runTest(mainDispatcherRule.testDispatcher) {
        withFixture { fixture ->
            val viewModel = fixture.viewModel
            val ready = viewModel.awaitReady { state -> state.tags.map { tag -> tag.id } == listOf(5L) }
            assertEquals(2, ready.stats.totalCount)
            assertEquals(1, ready.stats.videoCount)
            assertEquals(1, ready.stats.audioCount)
            assertEquals(listOf(1L, 2L), ready.entryIds())
            assertEquals("Movies", ready.groups.single().locationLabel)
            assertEquals(listOf(5L), ready.tags.map { it.id })

            viewModel.setFilter(FavoritesFilter.VIDEO)
            viewModel.awaitReady { it.entryIds() == listOf(1L) }
            viewModel.setFilter(FavoritesFilter.AUDIO)
            viewModel.awaitReady { it.entryIds() == listOf(2L) }
            viewModel.setFilter(FavoritesFilter.ALL)
            viewModel.awaitReady { it.entryIds() == listOf(1L, 2L) }

            viewModel.setTagFilter(5L)
            viewModel.awaitReady { it.entryIds() == listOf(1L, 2L) && it.selectedTagId == 5L }

            fixture.tagDao.deleteTag(5L)
            viewModel.awaitReady { it.selectedTagId == null }

            viewModel.setSortField(MediaSortField.SIZE)
            viewModel.awaitReady {
                it.entryIds() == listOf(1L, 2L) && it.sortField == MediaSortField.SIZE
            }
            viewModel.toggleSortDirection()
            viewModel.awaitReady {
                it.entryIds() == listOf(2L, 1L) && it.sortDirection == SortDirection.DESC
            }
            viewModel.clearFilters()
            viewModel.awaitReady { it.filter == FavoritesFilter.ALL && it.selectedTagId == null }
        }
    }

    @Test
    fun undo_targets_specific_offers_restoring_each_media_independently() = runTest(mainDispatcherRule.testDispatcher) {
        withFixture { fixture ->
            val viewModel = fixture.viewModel
            viewModel.awaitReady()
            val alpha = fixture.items().first { it.id == 1L }
            val beta = fixture.items().first { it.id == 2L }

            viewModel.hideFavorite(alpha)
            val hideAlpha = fixture.awaitOffer(count = 1)
            viewModel.awaitReady { it.entryIds() == listOf(2L) }
            viewModel.hideFavorite(beta)
            val hideBeta = fixture.awaitOffer(count = 2)
            viewModel.awaitReady { it.entryIds().isEmpty() }

            assertEquals(UndoResult.Restored, fixture.undoRepository.undo(hideAlpha.id))
            viewModel.awaitReady { it.entryIds() == listOf(1L) }
            assertFalse(fixture.items().first { it.id == 1L }.isHidden)
            assertTrue("各自独立撤销：Beta 仍保持隐藏", fixture.items().first { it.id == 2L }.isHidden)

            assertEquals(UndoResult.Restored, fixture.undoRepository.undo(hideBeta.id))
            viewModel.awaitReady { it.entryIds() == listOf(1L, 2L) }

            viewModel.removeFavorite(alpha)
            val removeAlpha = fixture.awaitOffer(count = 3)
            viewModel.awaitReady { it.entryIds() == listOf(2L) }
            viewModel.removeFavorite(beta)
            val removeBeta = fixture.awaitOffer(count = 4)
            viewModel.awaitReady { it.entryIds().isEmpty() }

            assertEquals(UndoResult.Restored, fixture.undoRepository.undo(removeAlpha.id))
            viewModel.awaitReady { it.entryIds() == listOf(1L) }
            assertTrue(fixture.items().first { it.id == 1L }.isFavorite)
            assertFalse(fixture.items().first { it.id == 2L }.isFavorite)

            assertEquals(UndoResult.Restored, fixture.undoRepository.undo(removeBeta.id))
            viewModel.awaitReady { it.entryIds() == listOf(1L, 2L) }
        }
    }

    @Test
    fun empty_tag_filter_keeps_unfiltered_total_and_root_uses_source_path() = runTest(mainDispatcherRule.testDispatcher) {
        withFixture(
            FixtureConfig(folderSourcePath = ""),
        ) { fixture ->
            val emptyTagId = fixture.database.tagDao().insertTag(TagEntity(name = "Empty", createdAt = 2L))
            val viewModel = fixture.viewModel
            val ready = viewModel.awaitReady { state -> state.tags.any { tag -> tag.id == emptyTagId } }
            assertEquals(2, ready.allFavoritesCount)
            assertTrue(ready.groups.isNotEmpty())
            assertTrue(ready.groups.all { group -> group.isLibraryRoot })
            assertTrue(ready.groups.flatMap { group -> group.entries }.all { entry -> entry.isLibraryRoot })

            viewModel.setTagFilter(emptyTagId)
            val filtered = viewModel.awaitReady { it.selectedTagId == emptyTagId }
            assertEquals(2, filtered.allFavoritesCount)
            assertEquals(0, filtered.stats.totalCount)
            assertTrue(filtered.groups.isEmpty())
        }
    }

    @Test
    fun saved_state_restores_and_persists_filter_tag_and_sort_options() = runTest(mainDispatcherRule.testDispatcher) {
        val handle = SavedStateHandle(
            mapOf(
                "favorites_filter" to FavoritesFilter.AUDIO.name,
                "favorites_tag_id" to 5L,
                "favorites_sort_field" to MediaSortField.ADDED_AT.name,
                "favorites_sort_direction" to SortDirection.DESC.name,
            ),
        )
        withFixture(FixtureConfig(savedStateHandle = handle)) { fixture ->
            val viewModel = fixture.viewModel
            val restored = viewModel.awaitReady { it.entryIds() == listOf(2L) && it.selectedTagId == 5L }
            assertEquals(FavoritesFilter.AUDIO, restored.filter)
            assertEquals(5L, restored.selectedTagId)
            assertEquals(MediaSortField.ADDED_AT, restored.sortField)
            assertEquals(SortDirection.DESC, restored.sortDirection)

            viewModel.setFilter(FavoritesFilter.VIDEO)
            viewModel.setSortField(MediaSortField.DURATION)
            viewModel.setSortDirection(SortDirection.ASC)
            viewModel.setTagFilter(null)
            viewModel.awaitReady {
                it.filter == FavoritesFilter.VIDEO && it.sortDirection == SortDirection.ASC
            }
            assertEquals(FavoritesFilter.VIDEO.name, handle.get<String>("favorites_filter"))
            assertEquals(MediaSortField.DURATION.name, handle.get<String>("favorites_sort_field"))
            assertEquals(SortDirection.ASC.name, handle.get<String>("favorites_sort_direction"))
            assertNull(handle.get<Long>("favorites_tag_id"))

            viewModel.toggleSortDirection()
            viewModel.awaitReady { it.sortDirection == SortDirection.DESC }
            assertEquals(SortDirection.DESC.name, handle.get<String>("favorites_sort_direction"))

            viewModel.setTagFilter(5L)
            viewModel.awaitReady { it.selectedTagId == 5L }
            assertEquals(5L, handle.get<Long>("favorites_tag_id"))
            viewModel.clearFilters()
            viewModel.awaitReady { it.filter == FavoritesFilter.ALL && it.selectedTagId == null }
            assertEquals(FavoritesFilter.ALL.name, handle.get<String>("favorites_filter"))
            assertNull(handle.get<Long>("favorites_tag_id"))
        }
    }

    @Test
    fun clear_all_favorites_includes_hidden_favorites_is_undoable_and_reports_failure() = runTest(mainDispatcherRule.testDispatcher) {
        withFixture(
            FixtureConfig(
                extraItems = listOf(
                    makeMediaItem(
                        id = 4L,
                        folderId = 1L,
                        title = "Hidden Favorite",
                        fileName = "hidden.mp4",
                        mediaType = MediaType.VIDEO,
                        addedAt = 400L,
                        isFavorite = true,
                        isHidden = true,
                    ),
                ),
            ),
        ) { fixture ->
            val viewModel = fixture.viewModel
            val ready = viewModel.awaitReady { it.hiddenFavoritesCount == 1 && it.allFavoritesCount == 2 }
            assertEquals(3, ready.totalFavoritesCount)
            assertEquals(listOf(1L, 2L), ready.entryIds())

            fixture.mediaDao.favoriteBatchFailure = IllegalStateException("write failed")
            viewModel.clearAllFavorites()
            fixture.awaitNotice {
                it.text == AppNoticeText.Plain(testFavoritesString(R.string.favorites_message_clear_all_failed)) &&
                    it.tone == AppNoticeTone.DANGER
            }
            assertTrue("失败回滚不写撤销日志", fixture.offers.isEmpty())
            assertTrue(fixture.items().filter { it.id in setOf(1L, 2L, 4L) }.all { it.isFavorite })
            fixture.mediaDao.favoriteBatchFailure = null

            fixture.notices.clear()
            viewModel.clearAllFavorites()
            val offer = fixture.awaitOffer()
            assertEquals(
                testFavoritesQuantity(R.plurals.favorites_undo_summary_cleared_all, 3, 3),
                offer.summary,
            )
            val cleared = viewModel.awaitReady { it.entryIds().isEmpty() && it.hiddenFavoritesCount == 0 }
            assertEquals(0, cleared.allFavoritesCount)
            assertTrue(
                "清除全部收藏必须同时取消隐藏中的收藏",
                fixture.items().none { item -> item.isFavorite },
            )
            assertTrue(
                "清除全部收藏不得改动隐藏状态",
                fixture.items().first { item -> item.id == 4L }.isHidden,
            )

            assertEquals(UndoResult.Restored, fixture.undoRepository.undo(offer.id))
            val restored = viewModel.awaitReady { it.entryIds() == listOf(1L, 2L) && it.hiddenFavoritesCount == 1 }
            assertEquals(3, restored.totalFavoritesCount)
            assertTrue(fixture.items().filter { it.id in setOf(1L, 2L, 4L) }.all { it.isFavorite })
            assertTrue(fixture.items().first { item -> item.id == 4L }.isHidden)
        }
    }

    @Test
    fun batch_remove_favorites_is_undoable_and_restores_selected() = runTest(mainDispatcherRule.testDispatcher) {
        withFixture { fixture ->
            val viewModel = fixture.viewModel
            viewModel.awaitReady()
            val alpha = fixture.items().first { it.id == 1L }
            val beta = fixture.items().first { it.id == 2L }

            viewModel.removeFavorites(listOf(alpha, beta, alpha))
            val offer = fixture.awaitOffer()
            assertEquals(
                testFavoritesQuantity(R.plurals.favorites_undo_summary_removed_batch, 2, 2),
                offer.summary,
            )
            viewModel.awaitReady { it.entryIds().isEmpty() }
            assertTrue(
                "批量取消收藏必须写入全部所选媒体",
                fixture.items().none { item -> item.isFavorite },
            )

            assertEquals(UndoResult.Restored, fixture.undoRepository.undo(offer.id))
            viewModel.awaitReady { it.entryIds() == listOf(1L, 2L) }
            assertTrue(
                "批量撤销必须恢复全部已取消收藏的所选媒体",
                fixture.items().filter { it.id in setOf(1L, 2L) }.all { it.isFavorite },
            )
        }
    }

    @Test
    fun no_op_option_updates_keep_state_and_tag_filter_flag_tracks_selection() = runTest(mainDispatcherRule.testDispatcher) {
        val handle = SavedStateHandle()
        withFixture(FixtureConfig(savedStateHandle = handle)) { fixture ->
            val viewModel = fixture.viewModel
            val initial = viewModel.awaitReady()
            assertFalse(initial.tagFilterActive)
            assertEquals(2, initial.totalFavoritesCount)

            viewModel.setFilter(FavoritesFilter.ALL)
            viewModel.setTagFilter(null)
            viewModel.setSortField(MediaSortField.NAME)
            viewModel.setSortDirection(SortDirection.ASC)
            assertNull("同值筛选不写持久化", handle.get<String>("favorites_filter"))
            assertNull("空标签筛选不写持久化", handle.get<Long>("favorites_tag_id"))
            assertNull("同值排序字段不写持久化", handle.get<String>("favorites_sort_field"))
            assertNull("同值排序方向不写持久化", handle.get<String>("favorites_sort_direction"))
            assertEquals(listOf(1L, 2L), (viewModel.uiState.value as FavoritesUiState.Ready).entryIds())

            viewModel.awaitReady { state -> state.tags.any { tag -> tag.id == 5L } }
            viewModel.setTagFilter(5L)
            val tagged = viewModel.awaitReady { it.selectedTagId == 5L }
            assertTrue("选中有效标签后启用标签筛选", tagged.tagFilterActive)
            assertEquals(5L, handle.get<Long>("favorites_tag_id"))

            viewModel.setSortDirection(SortDirection.DESC)
            viewModel.awaitReady { it.sortDirection == SortDirection.DESC }
            viewModel.toggleSortDirection()
            viewModel.awaitReady { it.sortDirection == SortDirection.ASC }
            assertEquals(SortDirection.ASC.name, handle.get<String>("favorites_sort_direction"))
        }
    }
}
