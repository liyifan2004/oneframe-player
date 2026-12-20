/*
[INPUT]: 依赖 Compose UI Test（createComposeRule、onNodeWithText/onNodeWithContentDescription/assertIsDisplayed）、Material3 SnackbarHostState、CompositionLocalProvider；依赖 data（ThumbnailStore、MediaItemEntity）、domain.MediaType、ui.components.LocalThumbnailStore、ui.theme.OneFrameTheme 与 ui.hidden.HiddenMediaScreen；依赖 R.string.hidden_search_placeholder 与 hidden_search_label
[OUTPUT]: 导出 HiddenMediaFontScaleTest（1.5× 与 2.0× 字号下隐藏管理页标题、搜索框占位与可访问名称、条目与取消隐藏按钮仍可见）
[POS]: androidTest 的隐藏管理页大字号回归测试。使用本地缩略图存储与示例条目挂载真实 HiddenMediaScreen，验证动态字号下搜索框与关键操作可见。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.hidden

import android.content.Context
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.platform.app.InstrumentationRegistry
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.ThumbnailStore
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.ui.components.LocalThumbnailStore
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Rule
import org.junit.Test

class HiddenMediaFontScaleTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun large_font_scale_keeps_hidden_media_screen_actions_visible() {
        val thumbnailStore = ThumbnailStore(context)
        val item = MediaItemEntity(
            id = 1L,
            folderId = 1L,
            uri = "content://test/hidden-font",
            title = "隐藏条目",
            fileName = "hidden.mp4",
            mediaType = MediaType.VIDEO,
            durationMs = 60_000L,
            sizeBytes = 1024L,
            relativePath = "hidden.mp4",
            parentPath = "",
            addedAt = 1L,
            isHidden = true,
        )
        val scale = mutableStateOf(1.5f)
        composeRule.setContent {
            CompositionLocalProvider(LocalThumbnailStore provides thumbnailStore) {
                OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.BERRY), fontScale = scale.value) {
                    HiddenMediaScreen(
                        items = listOf(item),
                        snackbarHostState = remember { SnackbarHostState() },
                        onBack = {},
                        onUnhide = {},
                    )
                }
            }
        }
        val title = context.getString(R.string.hidden_title)
        val searchLabel = context.getString(R.string.hidden_search_label)
        val searchPlaceholder = context.getString(R.string.hidden_search_placeholder)
        val unhide = context.getString(R.string.hidden_unhide)
        composeRule.onNodeWithText(title).assertIsDisplayed()
        composeRule.onNodeWithText(searchPlaceholder).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(searchLabel).assertIsDisplayed()
        composeRule.onNodeWithText("隐藏条目").assertIsDisplayed()
        composeRule.onNodeWithText(unhide).assertIsDisplayed()

        composeRule.runOnUiThread { scale.value = 2.0f }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(title).assertIsDisplayed()
        composeRule.onNodeWithText(searchPlaceholder).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(searchLabel).assertIsDisplayed()
        composeRule.onNodeWithText(unhide).assertIsDisplayed()
    }
}
