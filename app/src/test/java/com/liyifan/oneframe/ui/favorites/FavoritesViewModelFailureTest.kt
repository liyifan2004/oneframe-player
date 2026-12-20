/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、ApplicationProvider）、android.app.Application、androidx.lifecycle（ViewModelProvider、MutableCreationExtras）、kotlinx.coroutines（ExperimentalCoroutinesApi）、kotlinx-coroutines-test.runTest、同包 FavoritesViewModel/FavoritesUiState/RecordingDispatcher/FixtureConfig/awaitReady/awaitNotice/testFavoritesString 等共享夹具、data.undo.UndoResult、R 资源、ui.notice（AppNoticeText、AppNoticeTone）与 testing.FailureToggle
[OUTPUT]: 导出 FavoritesViewModelFailureTest（取消收藏与隐藏成功/失败回滚提示、收藏数据流失败转 Error 与 retryLoad 重订阅、retryLoad 重启标签摘要与关联流、批量取消收藏失败回滚与重试、工厂缺少 OneFrameApplication 报错，6 个用例）
[POS]: test/ui/favorites 的 FavoritesViewModel 失败回滚、数据流异常与工厂测试。与 FavoritesViewModelTest 共享 FavoritesViewModelTestSupport.kt 夹具，所有用例保留在独立类中以满足单类体积门禁。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.favorites

import android.app.Application
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.MutableCreationExtras
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.undo.UndoResult
import com.liyifan.oneframe.ui.notice.AppNoticeText
import com.liyifan.oneframe.ui.notice.AppNoticeTone
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class FavoritesViewModelFailureTest : FavoritesViewModelTestSupport() {
    @Test
    fun remove_favorite_is_undoable_and_reports_failure_notice() = runTest(mainDispatcherRule.testDispatcher) {
        withFixture { fixture ->
            val viewModel = fixture.viewModel
            viewModel.awaitReady()
            val alpha = fixture.items().first { it.id == 1L }

            viewModel.removeFavorite(alpha)
            val offer = fixture.awaitOffer()
            assertEquals(
                testFavoritesString(R.string.favorites_undo_summary_removed_format, "Alpha"),
                offer.summary,
            )
            viewModel.awaitReady { it.entryIds() == listOf(2L) }
            assertFalse(fixture.items().first { it.id == 1L }.isFavorite)

            assertEquals(UndoResult.Restored, fixture.undoRepository.undo(offer.id))
            viewModel.awaitReady { it.entryIds() == listOf(1L, 2L) }
            assertTrue(fixture.items().first { it.id == 1L }.isFavorite)

            val beta = fixture.items().first { it.id == 2L }
            fixture.notices.clear()
            fixture.mediaDao.favoriteFailure = IllegalStateException("write failed")
            viewModel.removeFavorite(beta)
            fixture.awaitNotice {
                it.text == AppNoticeText.Plain(testFavoritesString(R.string.favorites_message_remove_failed)) &&
                    it.tone == AppNoticeTone.DANGER
            }
            assertEquals("失败回滚不写撤销日志", 1, fixture.offers.size)
            assertTrue(fixture.items().first { it.id == 2L }.isFavorite)
            viewModel.awaitReady { it.entryIds() == listOf(1L, 2L) }
            fixture.mediaDao.favoriteFailure = null
        }
    }

    @Test
    fun hide_favorite_is_undoable_and_reports_failure_notice() = runTest(mainDispatcherRule.testDispatcher) {
        withFixture { fixture ->
            val viewModel = fixture.viewModel
            viewModel.awaitReady()
            val alpha = fixture.items().first { it.id == 1L }

            fixture.mediaDao.hiddenFailure = IllegalStateException("write failed")
            viewModel.hideFavorite(alpha)
            fixture.awaitNotice {
                it.text == AppNoticeText.Plain(testFavoritesString(R.string.favorites_message_hide_failed)) &&
                    it.tone == AppNoticeTone.DANGER
            }
            assertEquals(listOf(1L, 2L), (viewModel.uiState.value as FavoritesUiState.Ready).entryIds())
            assertFalse(fixture.items().first { it.id == 1L }.isHidden)
            assertTrue(fixture.offers.isEmpty())
            fixture.mediaDao.hiddenFailure = null

            fixture.notices.clear()
            viewModel.hideFavorite(alpha)
            val offer = fixture.awaitOffer()
            assertEquals(
                testFavoritesString(R.string.favorites_undo_summary_hidden_format, "Alpha"),
                offer.summary,
            )
            viewModel.awaitReady { it.entryIds() == listOf(2L) }
            assertTrue(fixture.items().first { it.id == 1L }.isHidden)

            assertEquals(UndoResult.Restored, fixture.undoRepository.undo(offer.id))
            viewModel.awaitReady { it.entryIds() == listOf(1L, 2L) }
            assertFalse(fixture.items().first { it.id == 1L }.isHidden)
        }
    }

    @Test
    fun folder_stream_failure_maps_to_error_and_retry_resubscribes() = runTest(mainDispatcherRule.testDispatcher) {
        val toggle = FailureToggle(fail = true)
        withFixture(FixtureConfig(folderFailure = toggle)) { fixture ->
            val viewModel = fixture.viewModel
            viewModel.awaitError()
            assertEquals(FavoritesUiState.Error, viewModel.uiState.value)

            toggle.fail = false
            viewModel.retryLoad()
            viewModel.awaitReady { it.entryIds() == listOf(1L, 2L) }
        }
    }

    @Test
    fun retry_load_resubscribes_tag_summaries_and_tag_pairs() = runTest(mainDispatcherRule.testDispatcher) {
        val toggle = FailureToggle(fail = true)
        withFixture(FixtureConfig(tagFailure = toggle)) { fixture ->
            val viewModel = fixture.viewModel
            val before = viewModel.awaitReady()
            assertEquals(listOf(1L, 2L), before.entryIds())
            assertTrue("标签流失败时标签摘要应为空", before.tags.isEmpty())
            assertTrue(before.groups.single().entries.all { entry -> entry.tags.isEmpty() })

            toggle.fail = false
            viewModel.retryLoad()
            viewModel.awaitReady { state ->
                state.tags.map { tag -> tag.id } == listOf(5L) &&
                    state.groups.single().entries.first { entry -> entry.item.id == 1L }.tags.map { it.id } == listOf(5L)
            }
            viewModel.setTagFilter(5L)
            viewModel.awaitReady { it.selectedTagId == 5L && it.entryIds() == listOf(1L, 2L) }
        }
    }

    @Test
    fun batch_remove_favorites_reports_failure_and_keeps_items() = runTest(mainDispatcherRule.testDispatcher) {
        withFixture { fixture ->
            val viewModel = fixture.viewModel
            viewModel.awaitReady()
            val alpha = fixture.items().first { it.id == 1L }
            val beta = fixture.items().first { it.id == 2L }
            fixture.mediaDao.favoriteBatchFailure = IllegalStateException("write failed")

            viewModel.removeFavorites(listOf(alpha, beta))
            fixture.awaitNotice {
                it.text == AppNoticeText.Plain(testFavoritesString(R.string.favorites_message_remove_failed)) &&
                    it.tone == AppNoticeTone.DANGER
            }
            assertEquals(listOf(1L, 2L), (viewModel.uiState.value as FavoritesUiState.Ready).entryIds())
            assertTrue("失败回滚不写撤销日志", fixture.offers.isEmpty())

            fixture.mediaDao.favoriteBatchFailure = null
            fixture.notices.clear()
            viewModel.removeFavorites(listOf(alpha, beta))
            fixture.awaitOffer()
            viewModel.awaitReady { it.entryIds().isEmpty() }
        }
    }

    @Test
    fun factory_requires_oneframe_application() = runTest(mainDispatcherRule.testDispatcher) {
        withFixture { fixture ->
            val factory = FavoritesViewModel.factory(fixture.repository)
            val extras = MutableCreationExtras().apply {
                set(
                    ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY,
                    ApplicationProvider.getApplicationContext<Application>(),
                )
            }
            val error = runCatching { factory.create(FavoritesViewModel::class.java, extras) }.exceptionOrNull()
            assertTrue(
                "工厂需要 OneFrameApplication 提供撤销仓库与资源文案",
                error is IllegalStateException && error.message.orEmpty().contains("OneFrameApplication"),
            )
        }
    }
}
