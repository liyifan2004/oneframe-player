/*
[INPUT]: 依赖 JUnit 4、Robolectric（RobolectricTestRunner、@Config、@GraphicsMode）、Android Application 与 ApplicationProvider、Compose foundation Column、Material3 Text、Compose runtime Composable、Compose UI Test（createComposeRule、onNodeWithContentDescription、onNodeWithText、onAllNodesWithText、performClick、performTouchInput、down/up/center、assertExists、assertDoesNotExist、assertHasClickAction、SemanticsNodeInteraction）、FocusRequester、OneFrameTheme、AppThemeId、TagPolicy、TagSummary、R.string 标签字符串资源、testing.DebugVariantComposeUiRule 与 JUnit RuleChain、ui/tags 主源码的 TagsSearchField/TagRow/TagsSearchEmptyState 与 TagsFeedback 文案映射
[OUTPUT]: 导出 TagsComponentsTest（TagsSearchField 清除按钮说明与 tooltip 等于 tags_clear_search 并回调清除、TagRow 编辑与删除按钮说明与 tooltip 等于带标签名格式化资源并回调携带 requester、标签名与复数媒体数渲染、禁用态不触发回调、TagsSearchEmptyState 渲染说明并回调清除、TagsError/TagsMessage 文案本地化映射，8 个用例）
[POS]: test/ui/tags 的 TagsComponents 展示组件与反馈文案 Robolectric + Compose UI 行为测试。验证搜索框清除按钮与标签行编辑/删除按钮的无障碍说明、长按 tooltip 文案与点击回调、无匹配搜索空态清除动作与 TagsFeedback 本地化文案映射。经 RuleChain 以 DebugVariantComposeUiRule 在 release 变体跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.tags

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.center
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.test.core.app.ApplicationProvider
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.TagPolicy
import com.liyifan.oneframe.domain.TagSummary
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
class TagsComponentsTest {
    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private fun setThemedContent(content: @Composable () -> Unit) {
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)) {
                content()
            }
        }
    }

    private fun assertLongPressShowsTooltip(node: SemanticsNodeInteraction, tooltip: String) {
        composeRule.onNodeWithText(tooltip).assertDoesNotExist()
        composeRule.mainClock.autoAdvance = false
        try {
            node.performTouchInput { down(center) }
            composeRule.mainClock.advanceTimeBy(450L)
            composeRule.onNodeWithText(tooltip).assertExists()
            node.performTouchInput { up() }
            composeRule.mainClock.advanceTimeByFrame()
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()
    }

    @Test
    fun search_field_clear_button_uses_clear_search_description_and_tooltip() {
        val clearLabel = context.getString(R.string.tags_clear_search)
        setThemedContent {
            TagsSearchField(
                query = "旅行",
                onQueryChange = {},
                onClearQuery = {},
            )
        }
        val clearNode = composeRule.onNodeWithContentDescription(clearLabel)
        clearNode.assertExists()
        clearNode.assertHasClickAction()
        assertLongPressShowsTooltip(clearNode, clearLabel)
    }

    @Test
    fun search_field_clear_button_click_invokes_clear_callback() {
        val clearLabel = context.getString(R.string.tags_clear_search)
        var clearCount = 0
        setThemedContent {
            TagsSearchField(
                query = "旅行",
                onQueryChange = {},
                onClearQuery = { clearCount++ },
            )
        }
        composeRule.onNodeWithContentDescription(clearLabel).performClick()
        composeRule.waitForIdle()
        assertEquals("点击清除按钮必须回调 onClearQuery 一次", 1, clearCount)
    }

    @Test
    fun tag_row_edit_button_uses_tag_named_description_and_tooltip() {
        val editLabel = context.getString(R.string.tags_edit_content_description_format, TAG_NAME)
        setThemedContent {
            TagRow(tag = TAG, enabled = true, onEdit = {}, onDelete = {})
        }
        val editNode = composeRule.onNodeWithContentDescription(editLabel)
        editNode.assertExists()
        editNode.assertHasClickAction()
        assertLongPressShowsTooltip(editNode, editLabel)
    }

    @Test
    fun tag_row_delete_button_uses_tag_named_description_and_tooltip() {
        val deleteLabel = context.getString(R.string.tags_delete_content_description_format, TAG_NAME)
        setThemedContent {
            TagRow(tag = TAG, enabled = true, onEdit = {}, onDelete = {})
        }
        val deleteNode = composeRule.onNodeWithContentDescription(deleteLabel)
        deleteNode.assertExists()
        deleteNode.assertHasClickAction()
        assertLongPressShowsTooltip(deleteNode, deleteLabel)
    }

    @Test
    fun tag_row_renders_name_and_media_count_and_click_invokes_callbacks() {
        val editLabel = context.getString(R.string.tags_edit_content_description_format, TAG_NAME)
        val deleteLabel = context.getString(R.string.tags_delete_content_description_format, TAG_NAME)
        val mediaCountText = context.resources.getQuantityString(
            R.plurals.tags_media_count_format,
            TAG.mediaCount,
            TAG.mediaCount,
        )
        var editCount = 0
        var deleteCount = 0
        var editRequester: FocusRequester? = null
        var deleteRequester: FocusRequester? = null
        setThemedContent {
            TagRow(
                tag = TAG,
                enabled = true,
                onEdit = { requester ->
                    editCount++
                    editRequester = requester
                },
                onDelete = { requester ->
                    deleteCount++
                    deleteRequester = requester
                },
            )
        }
        composeRule.onNodeWithText(TAG_NAME).assertExists()
        composeRule.onNodeWithText(mediaCountText).assertExists()
        composeRule.onNodeWithContentDescription(editLabel).performClick()
        composeRule.onNodeWithContentDescription(deleteLabel).performClick()
        composeRule.waitForIdle()
        assertEquals("点击编辑按钮必须回调 onEdit 一次", 1, editCount)
        assertEquals("点击删除按钮必须回调 onDelete 一次", 1, deleteCount)
        assertNotNull("编辑回调必须携带编辑按钮的 FocusRequester", editRequester)
        assertNotNull("删除回调必须携带删除按钮的 FocusRequester", deleteRequester)
    }

    @Test
    fun tag_row_disabled_buttons_do_not_invoke_callbacks() {
        val editLabel = context.getString(R.string.tags_edit_content_description_format, TAG_NAME)
        val deleteLabel = context.getString(R.string.tags_delete_content_description_format, TAG_NAME)
        var editCount = 0
        var deleteCount = 0
        setThemedContent {
            TagRow(
                tag = TAG,
                enabled = false,
                onEdit = { editCount++ },
                onDelete = { deleteCount++ },
            )
        }
        composeRule.onNodeWithContentDescription(editLabel).performClick()
        composeRule.onNodeWithContentDescription(deleteLabel).performClick()
        composeRule.waitForIdle()
        assertEquals("禁用态标签行点击编辑不得回调", 0, editCount)
        assertEquals("禁用态标签行点击删除不得回调", 0, deleteCount)
    }

    @Test
    fun search_empty_state_shows_query_and_clear_button_invokes_callback() {
        val clearLabel = context.getString(R.string.tags_clear_search)
        var clearCount = 0
        setThemedContent {
            TagsSearchEmptyState(
                query = "旅行",
                onClearSearch = { clearCount++ },
            )
        }
        composeRule.onNodeWithText(context.getString(R.string.tags_search_empty_title)).assertExists()
        composeRule.onNodeWithText(clearLabel).performClick()
        composeRule.waitForIdle()
        assertEquals("点击清除搜索必须回调 onClearSearch 一次", 1, clearCount)
    }

    @Test
    fun feedback_error_and_message_texts_render_localized_copy() {
        val expected = listOf(
            context.getString(R.string.tags_error_name_empty),
            context.getString(R.string.tags_error_name_too_long, TagPolicy.MAX_NAME_CODE_POINTS),
            context.getString(R.string.tags_error_name_invalid),
            context.getString(R.string.tags_error_duplicate),
            context.getString(R.string.tags_error_not_found),
            context.getString(R.string.tags_error_create_failed),
            context.getString(R.string.tags_error_rename_failed),
            context.getString(R.string.tags_error_delete_failed),
            context.getString(R.string.tags_error_merge_failed),
            context.getString(R.string.tags_error_merge_same),
            context.getString(R.string.tags_error_merge_source_missing),
            context.getString(R.string.tags_error_merge_target_missing),
        )
        setThemedContent {
            Column {
                TagsError.entries.forEach { error -> Text(tagsErrorMessage(error)) }
                listOf(TagsMessage.NotFound, TagsMessage.DeleteFailed).forEach { message ->
                    Text(tagsMessageText(message))
                }
            }
        }
        composeRule.waitForIdle()
        expected.forEach { text ->
            assertTrue(
                "应渲染错误文案：$text",
                composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty(),
            )
        }
    }

    private companion object {
        const val TAG_NAME = "旅行"
        val TAG = TagSummary(id = 1L, name = TAG_NAME, mediaCount = 3)
    }
}
