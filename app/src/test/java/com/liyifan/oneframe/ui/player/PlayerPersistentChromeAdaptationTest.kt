/*
[INPUT]: 依赖 JUnit 4、java.io.File、test/testing.KotlinSourceScanner、ui.player 纯规则（resolveBottomCornerRadiusDp、resolveSeekBarCornerTreatment、resolveSeekBarCornerClipRadius、resolveSeekBarCollapsedEndInset、resolveSeekBarEndpointMarkerAlpha、SeekBarCornerTreatment、FallbackCornerSafeInset、resolvePlayerTitleTypography、PERSISTENT_TITLE_ALPHA、PERSISTENT_PATH_ALPHA）、ui.components.SeekBarEndpointMarkerRadius 与 ui.theme.AppTextStyles
[OUTPUT]: 导出 PlayerPersistentChromeAdaptationTest（底部圆角像素换算与非法输入、圆角可用与不可用两条路径的参数化策略与裁切/缩短/端点标记量、常驻与呼出两态标题字号与不透明度、常驻进度条与标题接线源码门禁，8 个用例）
[POS]: test/ui/player 的常驻进度条圆角适配与常驻标题弱化纯规则与结构门禁测试，覆盖圆角裁切与兜底缩短两条路径。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.components.SeekBarEndpointMarkerRadius
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlayerPersistentChromeAdaptationTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun source(relativePath: String): String {
        val file = File(mainJavaDir, "com/liyifan/oneframe/$relativePath")
        assertTrue("找不到源码：$relativePath", file.isFile)
        return KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
    }

    @Test
    fun bottomCornerRadiusReadsLargestBottomCornerAndRejectsMissingValues() {
        assertNull(resolveBottomCornerRadiusDp(bottomLeftRadiusPx = 0, bottomRightRadiusPx = 0, density = 3f))
        assertNull(resolveBottomCornerRadiusDp(bottomLeftRadiusPx = 72, bottomRightRadiusPx = 72, density = 0f))
        assertNull(resolveBottomCornerRadiusDp(bottomLeftRadiusPx = -1, bottomRightRadiusPx = 0, density = 3f))
        assertEquals(
            36.dp,
            resolveBottomCornerRadiusDp(bottomLeftRadiusPx = 60, bottomRightRadiusPx = 72, density = 2f),
        )
        assertEquals(
            24.dp,
            resolveBottomCornerRadiusDp(bottomLeftRadiusPx = 72, bottomRightRadiusPx = 0, density = 3f),
        )
    }

    @Test
    fun cornerTreatmentSelectsClipPathWhenCornerRadiusIsAvailable() {
        val treatments = listOf(
            ScreenCornerRadiusCase(radius = 36.dp, expectedClip = true),
            ScreenCornerRadiusCase(radius = 24.dp, expectedClip = true),
            ScreenCornerRadiusCase(radius = null, expectedClip = false),
            ScreenCornerRadiusCase(radius = 0.dp, expectedClip = false),
        )
        treatments.forEach { case ->
            val treatment = resolveSeekBarCornerTreatment(case.radius)
            if (case.expectedClip) {
                assertTrue("有正圆角必须走圆角裁切：${case.radius}", treatment is SeekBarCornerTreatment.ScreenCornerClip)
                assertEquals(case.radius, (treatment as SeekBarCornerTreatment.ScreenCornerClip).cornerRadius)
                assertEquals(case.radius, resolveSeekBarCornerClipRadius(treatment, expansionFraction = 0f))
                assertEquals(case.radius!! / 2f, resolveSeekBarCornerClipRadius(treatment, expansionFraction = 0.5f))
                assertEquals(0.dp, resolveSeekBarCornerClipRadius(treatment, expansionFraction = 1f))
                assertEquals(0.dp, resolveSeekBarCollapsedEndInset(treatment, expansionFraction = 0f))
                assertEquals(0f, resolveSeekBarEndpointMarkerAlpha(treatment, expansionFraction = 0f), 0f)
            } else {
                assertTrue("无圆角必须走端点缩短兜底：${case.radius}", treatment is SeekBarCornerTreatment.ShortenedEnds)
                assertEquals(FallbackCornerSafeInset, (treatment as SeekBarCornerTreatment.ShortenedEnds).inset)
                assertNull(resolveSeekBarCornerClipRadius(treatment, expansionFraction = 0f))
            }
        }
    }

    @Test
    fun fallbackShortensBothEndsWithVisibleEndpointMarkers() {
        val treatment = resolveSeekBarCornerTreatment(screenCornerRadius = null)
        assertEquals(16.dp, FallbackCornerSafeInset)
        assertEquals(16.dp, resolveSeekBarCollapsedEndInset(treatment, expansionFraction = 0f))
        assertEquals(8.dp, resolveSeekBarCollapsedEndInset(treatment, expansionFraction = 0.5f))
        assertEquals(0.dp, resolveSeekBarCollapsedEndInset(treatment, expansionFraction = 1f))
        assertEquals(1f, resolveSeekBarEndpointMarkerAlpha(treatment, expansionFraction = 0f), 0f)
        assertEquals(0.5f, resolveSeekBarEndpointMarkerAlpha(treatment, expansionFraction = 0.5f), 0f)
        assertEquals(0f, resolveSeekBarEndpointMarkerAlpha(treatment, expansionFraction = 1f), 0f)
        assertEquals(2.dp, SeekBarEndpointMarkerRadius)
    }

    @Test
    fun persistentTitleUsesSmallerDimmedTypographyWhileExpandedRestoresDisplayStyle() {
        val persistent = resolvePlayerTitleTypography(controlsVisible = false)
        assertEquals(AppTextStyles.item.fontSize, persistent.titleStyle.fontSize)
        assertEquals(15.sp, persistent.titleStyle.fontSize)
        assertEquals(AppTextStyles.caption.fontSize, persistent.pathStyle.fontSize)
        assertEquals(PERSISTENT_TITLE_ALPHA, persistent.titleAlpha, 0.0001f)
        assertEquals(PERSISTENT_PATH_ALPHA, persistent.pathAlpha, 0.0001f)
        assertEquals(0.60f, persistent.titleAlpha, 0.0001f)
        assertEquals(0.45f, persistent.pathAlpha, 0.0001f)

        val expanded = resolvePlayerTitleTypography(controlsVisible = true)
        assertEquals(AppTextStyles.display.fontSize, expanded.titleStyle.fontSize)
        assertEquals(28.sp, expanded.titleStyle.fontSize)
        assertEquals(AppTextStyles.caption.fontSize, expanded.pathStyle.fontSize)
        assertEquals(1f, expanded.titleAlpha, 0f)
        assertEquals(MediaOverlayTokens.overlayText.alpha, expanded.pathAlpha, 0.0001f)
        assertTrue(expanded.pathAlpha in 0.87f..0.89f)
    }

    @Test
    fun cornerReaderUsesWindowInsetsRoundedCornersOnApi31AndFallsBackBelow() {
        val corner = source("ui/player/PlayerSeekBarCornerTreatment.kt")
        assertTrue(
            "API 31+ 读取底部两角圆角半径，API 26–30 返回空走兜底",
            corner.contains("Build.VERSION_CODES.S") &&
                corner.contains("getRoundedCorner(RoundedCorner.POSITION_BOTTOM_LEFT)") &&
                corner.contains("getRoundedCorner(RoundedCorner.POSITION_BOTTOM_RIGHT)") &&
                corner.contains("rememberScreenBottomCornerRadiusDp("),
        )
        assertTrue(
            "圆角裁切形状按底部两角绘制圆弧且不把半径夹取到高度一半",
            corner.contains("class BottomCornerClipShape") &&
                corner.contains("arcTo(") &&
                corner.contains("size.height - 2f * radius") &&
                !corner.contains("coerceAtMost(size.height"),
        )
    }

    @Test
    fun seekBarDrawsEndInsetAndEndpointMarkersOnlyForFallback() {
        val seekBar = source("ui/components/PlayerSeekBar.kt")
        assertTrue(
            "常驻细条两端按 LocalSeekBarCollapsedEndStyle 内缩并在兜底模式绘制端点圆点",
            seekBar.contains("LocalSeekBarCollapsedEndStyle.current") &&
                seekBar.contains("collapsedEndpointMarkers && expansion < 1f") &&
                seekBar.contains("SeekBarEndpointMarkerRadius") &&
                seekBar.contains("Offset(trackLeft, centerY)") &&
                seekBar.contains("Offset(trackLeft + trackWidth, centerY)"),
        )
    }

    @Test
    fun persistentTitleHostUsesCompactTypographyAndTopBarKeepsExpandedDefaults() {
        val persistent = source("ui/player/PlayerPersistentChrome.kt")
        assertTrue(
            "常驻标题按常驻态排版设置小字号与低不透明度",
            persistent.contains("resolvePlayerTitleTypography(controlsVisible = false)") &&
                persistent.contains("withOverlayAlpha(typography.titleAlpha)") &&
                persistent.contains("withOverlayAlpha(typography.pathAlpha)") &&
                persistent.contains("LocalPlayerTitleTypography provides typography") &&
                persistent.contains("titleStyle = AppTextStyles.display") &&
                persistent.contains("pathStyle = AppTextStyles.caption") &&
                persistent.contains("titleAlpha = 1f"),
        )
        val titleHeader = source("ui/player/PlayerTopBarControls.kt")
        assertTrue(
            "呼出控件态顶栏默认使用 ExpandedPlayerTitleTypography 并消费注入排版",
            titleHeader.contains("LocalPlayerTitleTypography.current") &&
                titleHeader.contains("style = typography.titleStyle") &&
                titleHeader.contains("style = typography.pathStyle") &&
                persistent.contains("ExpandedPlayerTitleTypography"),
        )
    }

    @Test
    fun unifiedSeekBarWiresCornerTreatmentIntoClipShapeAndSeekBar() {
        val chrome = source("ui/player/PlayerBottomChrome.kt")
        val corner = source("ui/player/PlayerSeekBarCornerTreatment.kt")
        assertTrue(
            "唯一进度条按系统圆角选择裁切或缩短策略并把样式传给 PlayerSeekBar",
            chrome.contains("rememberSeekBarCornerAdaptation()") &&
                chrome.contains("seekBarScreenCornerClip(cornerAdaptation, expansion)") &&
                chrome.contains("LocalSeekBarCollapsedEndStyle provides collapsedEndStyle") &&
                corner.contains("resolveSeekBarCornerTreatment(radius)") &&
                corner.contains("resolveSeekBarCornerClipRadius(") &&
                corner.contains("LocalScreenCornerRadiusOverride"),
        )
    }

    private data class ScreenCornerRadiusCase(
        val radius: androidx.compose.ui.unit.Dp?,
        val expectedClip: Boolean,
    )
}
