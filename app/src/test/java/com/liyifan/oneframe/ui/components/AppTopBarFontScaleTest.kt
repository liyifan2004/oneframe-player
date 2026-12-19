/*
[INPUT]: 依赖 JUnit 4；依赖 Compose ui.unit.dp；依赖主源码 domain.FontScaleOption、ui.components（shouldWrapAppTopBarText、computeAppTopBarExpandedHeight、APP_TOP_BAR_VERTICAL_TEXT_PADDING）与 test/testing.KotlinSourceScanner 读取 AppTopBar/AppWindowInsets/AppTopBarMetrics 源码
[OUTPUT]: 导出 AppTopBarFontScaleTest（顶栏换行阈值在 1.3× XLARGE 边界触发与 1.29×/1.15× 不触发的 4 个用例，普通字号恒取最小高度、大字号无副标题只预留两行标题、大字号有副标题增加两行副标题、结果不低于最小高度的 4 个高度计算用例，以及 AppTopBar 与 appTopBarHeight 同源共用 computeAppTopBarExpandedHeight 的源码门禁用例）
[POS]: test/ui/components 的顶栏换行阈值与高度纯规则单测。锁定应用最大档字体倍率 1.3× 必须触发两行换行，并锁定 appTopBarHeight 与 AppTopBar 共用的 expandedHeight 在有无副标题时的差异与同源实现。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.ui.unit.dp
import com.liyifan.oneframe.domain.FontScaleOption
import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AppTopBarFontScaleTest {
    @Test
    fun xlarge_font_scale_boundary_wraps_top_bar_text() {
        assertTrue(shouldWrapAppTopBarText(FontScaleOption.XLARGE.scale))
        assertTrue(shouldWrapAppTopBarText(1.3f))
    }

    @Test
    fun just_below_xlarge_threshold_keeps_single_line() {
        assertFalse(shouldWrapAppTopBarText(1.299f))
        assertFalse(shouldWrapAppTopBarText(1.25f))
    }

    @Test
    fun large_font_scale_option_does_not_wrap() {
        assertFalse(shouldWrapAppTopBarText(FontScaleOption.LARGE.scale))
    }

    @Test
    fun larger_font_scales_keep_wrapping() {
        assertTrue(shouldWrapAppTopBarText(1.31f))
        assertTrue(shouldWrapAppTopBarText(1.4f))
        assertTrue(shouldWrapAppTopBarText(2.0f))
    }

    @Test
    fun normal_font_scale_always_uses_minimum_top_bar_height() {
        val minHeight = 64.dp
        assertEquals(
            minHeight,
            computeAppTopBarExpandedHeight(
                fontScale = 1.0f,
                hasSubtitle = false,
                titleLineHeight = 26.dp,
                subtitleLineHeight = 17.dp,
                minHeight = minHeight,
            ),
        )
        assertEquals(
            minHeight,
            computeAppTopBarExpandedHeight(
                fontScale = 1.299f,
                hasSubtitle = true,
                titleLineHeight = 26.dp,
                subtitleLineHeight = 17.dp,
                minHeight = minHeight,
            ),
        )
    }

    @Test
    fun wrapped_top_bar_without_subtitle_reserves_only_two_title_lines() {
        val height = computeAppTopBarExpandedHeight(
            fontScale = 1.3f,
            hasSubtitle = false,
            titleLineHeight = 26.dp,
            subtitleLineHeight = 17.dp,
            minHeight = 64.dp,
        )
        assertEquals(26.dp * 2 + APP_TOP_BAR_VERTICAL_TEXT_PADDING, height)
    }

    @Test
    fun wrapped_top_bar_with_subtitle_adds_two_subtitle_lines() {
        val withoutSubtitle = computeAppTopBarExpandedHeight(
            fontScale = 1.3f,
            hasSubtitle = false,
            titleLineHeight = 26.dp,
            subtitleLineHeight = 17.dp,
            minHeight = 64.dp,
        )
        val withSubtitle = computeAppTopBarExpandedHeight(
            fontScale = 1.3f,
            hasSubtitle = true,
            titleLineHeight = 26.dp,
            subtitleLineHeight = 17.dp,
            minHeight = 64.dp,
        )
        assertEquals(26.dp * 2 + 17.dp * 2 + APP_TOP_BAR_VERTICAL_TEXT_PADDING, withSubtitle)
        assertEquals(17.dp * 2, withSubtitle - withoutSubtitle)
    }

    @Test
    fun wrapped_top_bar_height_never_below_minimum_height() {
        val minHeight = 120.dp
        assertEquals(
            minHeight,
            computeAppTopBarExpandedHeight(
                fontScale = 1.3f,
                hasSubtitle = false,
                titleLineHeight = 10.dp,
                subtitleLineHeight = 10.dp,
                minHeight = minHeight,
            ),
        )
        assertEquals(
            minHeight,
            computeAppTopBarExpandedHeight(
                fontScale = 1.3f,
                hasSubtitle = true,
                titleLineHeight = 10.dp,
                subtitleLineHeight = 10.dp,
                minHeight = minHeight,
            ),
        )
    }

    @Test
    fun app_top_bar_and_banner_offset_share_metrics_source() {
        val workingDir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        val mainJavaDir = KotlinSourceScanner.resolveMainJavaDir(workingDir)
        fun codeOf(path: String): String {
            val file = KotlinSourceScanner.kotlinSources(mainJavaDir)
                .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
            return KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
        }
        val metrics = codeOf("ui/components/AppTopBarMetrics.kt")
        assertTrue(
            "AppTopBarMetrics 必须是顶栏高度纯规则唯一来源",
            metrics.contains("internal fun computeAppTopBarExpandedHeight("),
        )
        val topBar = codeOf("ui/components/AppTopBar.kt")
        assertTrue(
            "AppTopBar 必须经 computeAppTopBarExpandedHeight 按 subtitle != null 计算 expandedHeight",
            topBar.contains("computeAppTopBarExpandedHeight(") &&
                topBar.contains("hasSubtitle = subtitle != null"),
        )
        assertTrue(
            "AppTopBar 副标题统一启用 AppTextStyles.caption 与 tabular() 等宽数字避免目录/标签计数跳动",
            topBar.contains("AppTextStyles.caption.tabular()") &&
                topBar.contains("import com.liyifan.oneframe.ui.theme.tabular") &&
                topBar.contains("AppTextStyles.title"),
        )
        assertTrue(
            "AppTopBar 使用单 Text 节点 + animateContentSize 同元素过渡并去除 M3 TopAppBar",
            topBar.contains("animateContentSize()") &&
                !topBar.contains("AnimatedContent(") &&
                !topBar.contains("TopAppBar(") &&
                !topBar.contains("HorizontalDivider("),
        )
        val insets = codeOf("ui/components/AppWindowInsets.kt")
        assertTrue(
            "appTopBarHeight 必须与 AppTopBar 同源经 computeAppTopBarExpandedHeight 计算并透传 hasSubtitle",
            insets.contains("internal fun appTopBarHeight(hasSubtitle: Boolean = false): Dp") &&
                insets.contains("computeAppTopBarExpandedHeight(") &&
                insets.contains("hasSubtitle = hasSubtitle"),
        )
    }
}
