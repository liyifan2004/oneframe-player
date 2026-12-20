/*
[INPUT]: 依赖 JUnit 4、Robolectric（RobolectricTestRunner、@Config、@GraphicsMode）、Application、Compose UI Test（createComposeRule、onNodeWithText、performClick、assertHasClickAction、fetchSemanticsNode）、Material3 Text、CompositionLocalProvider、OneFrameTheme、AppTextStyles、AppHapticsController、HapticTier、LocalAppHaptics、ThumbnailStore、LocalThumbnailStore、MediaType 与 ui.components.MediaListRow、testing.DebugVariantComposeUiRule 与 JUnit RuleChain
[OUTPUT]: 导出 MediaListRowTest（标题使用 AppTextStyles.item 15/500、副信息槽默认承接 AppTextStyles.caption 13/400、整行点击触发 tap 档触觉并回调 onClick，3 个用例）
[POS]: test/ui/components 的 MediaListRow Robolectric + Compose UI 语义、字阶与触觉测试。锁定条目标题与副信息层级差异，并验证整行可点击时经 LocalAppHaptics 发出 tap 档触觉。经 RuleChain 以 DebugVariantComposeUiRule 在 release 变体跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.test.core.app.ApplicationProvider
import com.liyifan.oneframe.data.ThumbnailStore
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
class MediaListRowTest {
    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private val hapticTiers = mutableListOf<HapticTier>()
    private var clicks = 0

    private fun setRowContent() {
        val store = ThumbnailStore(ApplicationProvider.getApplicationContext())
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)) {
                CompositionLocalProvider(
                    LocalAppHaptics provides AppHapticsController { tier -> hapticTiers += tier },
                    LocalThumbnailStore provides store,
                ) {
                    MediaListRow(
                        title = "媒体标题",
                        uri = "content://test/media",
                        mediaType = MediaType.VIDEO,
                        onClick = { clicks++ },
                        subtitle = { Text("副信息") },
                    )
                }
            }
        }
    }

    @Test
    fun media_row_title_uses_item_text_style() {
        setRowContent()
        assertStyleEquals(AppTextStyles.item, textStyleOf("媒体标题"))
        assertEquals("条目标题字号必须为 15sp", 15f, textStyleOf("媒体标题").fontSize.value, 0f)
        assertEquals("条目标题字重必须为 Medium", AppTextStyles.item.fontWeight, textStyleOf("媒体标题").fontWeight)
    }

    @Test
    fun media_row_subtitle_slot_defaults_to_caption_text_style() {
        setRowContent()
        assertStyleEquals(AppTextStyles.caption, textStyleOf("副信息"))
        assertEquals("副信息字号必须为 13sp", 13f, textStyleOf("副信息").fontSize.value, 0f)
        assertEquals("副信息字重必须为 Normal", AppTextStyles.caption.fontWeight, textStyleOf("副信息").fontWeight)
        assertEquals(
            "标题与副信息字号层级必须区分",
            AppTextStyles.item.fontSize,
            textStyleOf("媒体标题").fontSize,
        )
        assertEquals(
            "副信息字号小于标题",
            true,
            textStyleOf("副信息").fontSize.value < textStyleOf("媒体标题").fontSize.value,
        )
    }

    @Test
    fun media_row_click_triggers_tap_haptic_and_invokes_on_click() {
        setRowContent()
        composeRule.onNodeWithText("媒体标题").assertHasClickAction().performClick()
        composeRule.runOnIdle {
            assertEquals("整行点击必须触发一次 tap 档触觉", listOf(HapticTier.TAP), hapticTiers)
            assertEquals("整行点击必须回调 onClick", 1, clicks)
        }
    }

    private fun textStyleOf(text: String): TextStyle {
        val node = composeRule.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        val action = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
        assertNotNull("文本节点缺少 GetTextLayoutResult 语义：$text", action)
        action!!.invoke(results)
        return results.first().layoutInput.style
    }

    private fun assertStyleEquals(expected: TextStyle, actual: TextStyle) {
        assertEquals("字号", expected.fontSize, actual.fontSize)
        assertEquals("行高", expected.lineHeight, actual.lineHeight)
        assertEquals("字重", expected.fontWeight, actual.fontWeight)
        assertEquals("字距", expected.letterSpacing, actual.letterSpacing)
    }
}
