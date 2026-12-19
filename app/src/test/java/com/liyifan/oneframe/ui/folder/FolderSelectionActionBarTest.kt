/*
[INPUT]: 依赖 JUnit 4、Robolectric（RobolectricTestRunner、Config、GraphicsMode）、androidx.test.core.app.ApplicationProvider、Compose UI Test（createComposeRule、onNodeWithText、onNodeWithContentDescription、assertIsEnabled、assertIsNotEnabled、assertDoesNotExist、performClick、waitForIdle）、OneFrameTheme、AppDesignSelection、AppThemeMode、AppAccentId、domain.MediaSelectionSummary、主源码 FolderSelectionActionBar 与 R.string/R.plurals 的 folder_* 资源、testing.DebugVariantComposeUiRule 与 JUnit RuleChain
[OUTPUT]: 导出 FolderSelectionActionBarTest（空选时条目操作禁用且更多菜单只提供全选、单选时提供重命名并回调、全部选中时提供取消全选、移除与标签按钮回调、收藏所选按钮回调，4 个用例）
[POS]: test/ui/folder 的多选底栏行为测试。以真实组合渲染验证主操作直出、低频操作收进更多菜单、零选中进入多选时条目操作禁用、菜单项按选中数量出现与回调，不依赖源码字符串。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.MediaSelectionSummary
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.theme.AppAccentId
import com.liyifan.oneframe.ui.theme.AppDesignSelection
import com.liyifan.oneframe.ui.theme.AppThemeMode
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class FolderSelectionActionBarTest {
    private val composeRule = createComposeRule()
    private val context: Context = ApplicationProvider.getApplicationContext()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private val moreLabel = context.getString(R.string.folder_more_actions)
    private val removeLabel = context.getString(R.string.folder_remove_content_description)
    private val tagsLabel = context.getString(R.string.folder_tags_content_description)
    private val renameLabel = context.getString(R.string.folder_rename_title_content_description)
    private val selectAllLabel = context.getString(R.string.folder_select_all)
    private val deselectAllLabel = context.getString(R.string.folder_deselect_all)
    private val markWatchedLabel = context.getString(R.string.folder_mark_watched_content_description)
    private val markUnwatchedLabel = context.getString(R.string.folder_mark_unwatched_content_description)
    private val hideLabel = context.getString(R.string.folder_hide_content_description)
    private val favoriteSelectedLabel = context.getString(R.string.folder_favorite_selected)

    private class Callbacks {
        var selectAll = 0
        var favorite: Boolean? = null
        var rename = 0
        var tags = 0
        var markWatched = 0
        var markUnwatched = 0
        var hide = 0
        var remove = 0
    }

    private fun summary(selectedCount: Int, selectableCount: Int = 3): MediaSelectionSummary = MediaSelectionSummary(
        selectedCount = selectedCount,
        selectableCount = selectableCount,
        allSelected = selectableCount > 0 && selectedCount == selectableCount,
        partiallySelected = selectedCount in 1 until selectableCount,
        selectionMode = true,
        totalDurationMs = 0L,
    )

    private fun setBar(
        summary: MediaSelectionSummary,
        desiredFavorite: Boolean? = null,
        callbacks: Callbacks = Callbacks(),
    ) {
        composeRule.setContent {
            OneFrameTheme(selection = AppDesignSelection(AppThemeMode.LIGHT, AppAccentId.AMBER)) {
                FolderSelectionActionBar(
                    summary = summary,
                    desiredFavorite = desiredFavorite,
                    onToggleSelectAll = { callbacks.selectAll++ },
                    onSetFavorite = { callbacks.favorite = it },
                    onRequestRename = { callbacks.rename++ },
                    onRequestTags = { callbacks.tags++ },
                    onRequestMarkWatched = { callbacks.markWatched++ },
                    onRequestMarkUnwatched = { callbacks.markUnwatched++ },
                    onRequestHide = { callbacks.hide++ },
                    onRequestRemove = { callbacks.remove++ },
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun openMoreMenu() {
        composeRule.onNodeWithContentDescription(moreLabel).performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun empty_selection_disables_item_actions_and_offers_select_all() {
        setBar(summary(selectedCount = 0))

        composeRule.onNodeWithContentDescription(removeLabel).assertIsNotEnabled()
        composeRule.onNodeWithContentDescription(tagsLabel).assertIsNotEnabled()
        openMoreMenu()
        composeRule.onNodeWithText(selectAllLabel).assertIsEnabled()
        composeRule.onNodeWithText(markWatchedLabel).assertIsNotEnabled()
        composeRule.onNodeWithText(markUnwatchedLabel).assertIsNotEnabled()
        composeRule.onNodeWithText(hideLabel).assertIsNotEnabled()
        composeRule.onNodeWithText(renameLabel).assertDoesNotExist()
    }

    @Test
    fun single_selection_offers_rename_and_more_menu_items_invoke_callbacks() {
        val callbacks = Callbacks()
        setBar(summary(selectedCount = 1), callbacks = callbacks)

        openMoreMenu()
        composeRule.onNodeWithText(renameLabel).performClick()
        composeRule.waitForIdle()
        assertEquals("重命名只对单选出现", 1, callbacks.rename)

        openMoreMenu()
        composeRule.onNodeWithText(hideLabel).performClick()
        composeRule.waitForIdle()
        assertEquals(1, callbacks.hide)

        openMoreMenu()
        composeRule.onNodeWithText(markWatchedLabel).performClick()
        composeRule.waitForIdle()
        assertEquals(1, callbacks.markWatched)

        openMoreMenu()
        composeRule.onNodeWithText(markUnwatchedLabel).performClick()
        composeRule.waitForIdle()
        assertEquals(1, callbacks.markUnwatched)
    }

    @Test
    fun all_selected_offers_deselect_all_and_primary_actions_invoke_callbacks() {
        val callbacks = Callbacks()
        setBar(summary(selectedCount = 3), callbacks = callbacks)

        openMoreMenu()
        composeRule.onNodeWithText(deselectAllLabel).performClick()
        composeRule.waitForIdle()
        assertEquals(1, callbacks.selectAll)

        composeRule.onNodeWithContentDescription(tagsLabel).performClick()
        composeRule.waitForIdle()
        assertEquals(1, callbacks.tags)

        composeRule.onNodeWithContentDescription(removeLabel).performClick()
        composeRule.waitForIdle()
        assertEquals(1, callbacks.remove)
    }

    @Test
    fun favorite_button_follows_desired_state_and_reports_target_value() {
        val callbacks = Callbacks()
        setBar(summary(selectedCount = 2), desiredFavorite = true, callbacks = callbacks)

        composeRule.onNodeWithContentDescription(favoriteSelectedLabel).performClick()
        composeRule.waitForIdle()

        assertTrue("未收藏的选中项应提供「收藏所选」", callbacks.favorite == true)
    }
}
