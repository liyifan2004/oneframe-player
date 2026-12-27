/*
[INPUT]: 依赖 JUnit 4、java.io.File、test/testing.KotlinSourceScanner、ui.player 纯规则（resolveBottomCornerRadiusDp、resolveSeekBarCornerTreatment、resolveSeekBarEndInset、resolveSeekBarExtraEndInset、resolveSeekBarEndpointMarkerAlpha、SeekBarCornerTreatment、FallbackCornerSafeInset、resolvePlayerTitleTypography、PERSISTENT_TITLE_ALPHA、PERSISTENT_PATH_ALPHA）、ui.components（SeekBarEndpointMarkerRadius、seekBarTrackCenterY）与 ui.theme（AppTextStyles、AppComponentTokens、MediaOverlayTokens）
[OUTPUT]: 导出 PlayerPersistentChromeAdaptationTest（底部圆角像素换算与非法输入、圆角可用与不可用两条路径的统一安全区内缩（展开与常驻相同）与端点标记量、常驻与呼出两态标题字号与不透明度、常驻进度条与标题接线源码门禁、常驻细条 38%/72% 白轨道与缓冲段源码与 token 门禁、ProgressCollapsedBacking 不透明深色衬底与 ProgressCollapsedOutlineWidth 描边门禁、轨道色端点圆点与 6dp 槽位及细条底边距门禁，9 个用例）
[POS]: test/ui/player 的常驻进度条圆角适配与常驻标题弱化纯规则与结构门禁测试，覆盖系统圆角安全区内缩与兜底内缩两条路径，并锁定常驻细条深色衬底与槽位几何。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.components.SeekBarEndpointMarkerRadius
import com.liyifan.oneframe.ui.components.seekBarTrackCenterY
import com.liyifan.oneframe.ui.theme.AppComponentTokens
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
    fun cornerTreatmentAlwaysInsesBothEndsOutsideScreenCornerSafeArea() {
        val cases = listOf(
            ScreenCornerRadiusCase(radius = 36.dp, expectedInset = 40.dp),
            ScreenCornerRadiusCase(radius = 24.dp, expectedInset = 28.dp),
            ScreenCornerRadiusCase(radius = null, expectedInset = FallbackCornerSafeInset),
            ScreenCornerRadiusCase(radius = 0.dp, expectedInset = FallbackCornerSafeInset),
        )
        cases.forEach { case ->
            val treatment = resolveSeekBarCornerTreatment(case.radius)
            assertEquals("圆角安全内缩量必须落在屏幕圆角安全区内：${case.radius}", case.expectedInset, treatment.cornerSafeInset)
            val unified = resolveSeekBarEndInset(horizontalInset = 16.dp, treatment = treatment)
            assertEquals("统一内缩取 O1 基础内缩与圆角安全区较大值：${case.radius}", maxOf(16.dp, case.expectedInset), unified)
            assertEquals(unified, resolveSeekBarEndInset(horizontalInset = 16.dp, treatment = treatment))
            assertEquals(
                "相对外层容器追加的内缩 = 统一内缩 - 基础内缩",
                (unified - 16.dp).coerceAtLeast(0.dp),
                resolveSeekBarExtraEndInset(horizontalInset = 16.dp, treatment = treatment),
            )
            val radius = case.radius ?: 0.dp
            assertTrue(
                "内缩后的端点必须落在圆角内侧：radius=$radius inset=${treatment.cornerSafeInset}",
                treatment.cornerSafeInset > radius,
            )
        }
    }

    @Test
    fun fallbackShortensBothEndsWithVisibleEndpointMarkers() {
        val treatment = resolveSeekBarCornerTreatment(screenCornerRadius = null)
        assertEquals(16.dp, FallbackCornerSafeInset)
        assertEquals(16.dp, resolveSeekBarEndInset(horizontalInset = 16.dp, treatment = treatment))
        assertEquals(0.dp, resolveSeekBarExtraEndInset(horizontalInset = 16.dp, treatment = treatment))
        assertEquals(16.dp, resolveSeekBarEndInset(horizontalInset = 0.dp, treatment = treatment))
        assertEquals(16.dp, resolveSeekBarExtraEndInset(horizontalInset = 0.dp, treatment = treatment))
        assertEquals(1f, resolveSeekBarEndpointMarkerAlpha(expansionFraction = 0f), 0f)
        assertEquals(0.5f, resolveSeekBarEndpointMarkerAlpha(expansionFraction = 0.5f), 0f)
        assertEquals(0f, resolveSeekBarEndpointMarkerAlpha(expansionFraction = 1f), 0f)
        assertEquals(2.dp, SeekBarEndpointMarkerRadius)
    }

    @Test
    fun persistentTitleUsesSmallerDimmedTypographyWhileExpandedUses17spAndContinuousInterpolation() {
        val persistent = resolvePlayerTitleTypography(controlsVisible = false)
        assertEquals(13.sp, persistent.titleStyle.fontSize)
        assertEquals(11.sp, persistent.pathStyle.fontSize)
        assertEquals(PERSISTENT_TITLE_SIZE_SP, persistent.titleStyle.fontSize.value, 0.0001f)
        assertEquals(PERSISTENT_PATH_SIZE_SP, persistent.pathStyle.fontSize.value, 0.0001f)
        assertEquals(PERSISTENT_TITLE_ALPHA, persistent.titleAlpha, 0.0001f)
        assertEquals(PERSISTENT_PATH_ALPHA, persistent.pathAlpha, 0.0001f)
        assertEquals(0.72f, persistent.titleAlpha, 0.0001f)
        assertEquals(0.55f, persistent.pathAlpha, 0.0001f)

        val expanded = resolvePlayerTitleTypography(controlsVisible = true)
        assertEquals(AppTextStyles.heading.fontSize, expanded.titleStyle.fontSize)
        assertEquals(17.sp, expanded.titleStyle.fontSize)
        assertTrue("呼出态标题字号必须落在 16–18sp", expanded.titleStyle.fontSize.value in 16f..18f)
        assertTrue("呼出态标题不得回到 28sp display", expanded.titleStyle.fontSize.value < 28f)
        assertEquals(AppTextStyles.caption.fontSize, expanded.pathStyle.fontSize)
        assertEquals(1f, expanded.titleAlpha, 0f)
        assertEquals(MediaOverlayTokens.overlayText.alpha, expanded.pathAlpha, 0.0001f)
        assertTrue(expanded.pathAlpha in 0.87f..0.89f)

        val start = resolveAnimatedPlayerTitleTypography(0f)
        val middle = resolveAnimatedPlayerTitleTypography(0.5f)
        val end = resolveAnimatedPlayerTitleTypography(1f)
        assertEquals(persistent.titleStyle.fontSize, start.titleStyle.fontSize)
        assertEquals(expanded.titleStyle.fontSize, end.titleStyle.fontSize)
        assertEquals(persistent.pathStyle.fontSize, start.pathStyle.fontSize)
        assertEquals(expanded.pathStyle.fontSize, end.pathStyle.fontSize)
        assertEquals(persistent.titleAlpha, start.titleAlpha, 0.0001f)
        assertEquals(expanded.titleAlpha, end.titleAlpha, 0.0001f)
        assertEquals(persistent.pathAlpha, start.pathAlpha, 0.0001f)
        assertEquals(expanded.pathAlpha, end.pathAlpha, 0.0001f)
        assertTrue("中间态字号连续插值在 13–17sp 之间", middle.titleStyle.fontSize.value in 13f..17f)
        assertTrue(middle.titleStyle.fontSize.value > 13f && middle.titleStyle.fontSize.value < 17f)
        assertTrue(middle.pathStyle.fontSize.value in 11f..13f)
        assertTrue(middle.titleAlpha > PERSISTENT_TITLE_ALPHA && middle.titleAlpha < 1f)
        assertTrue(middle.pathAlpha > PERSISTENT_PATH_ALPHA && middle.pathAlpha < MediaOverlayTokens.overlayText.alpha)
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
            "常驻细条不再按屏幕边缘裁切，而是统一按圆角半径加安全间距内缩两端",
            corner.contains("resolveSeekBarCornerTreatment(") &&
                corner.contains("ScreenCornerSafeGap") &&
                corner.contains("cornerSafeInset") &&
                corner.contains("resolveSeekBarEndInset(") &&
                corner.contains("resolveSeekBarExtraEndInset(") &&
                !corner.contains("BottomCornerClipShape") &&
                !corner.contains("seekBarScreenCornerClip"),
        )
    }

    @Test
    fun seekBarDrawsVisibleEndInsetAndRoundedEndpointMarkers() {
        val seekBar = source("ui/components/PlayerSeekBar.kt")
        assertTrue(
            "常驻细条两端按 LocalSeekBarEndStyle 统一内缩并绘制轨道色端点圆点（非纯白进度点）",
            seekBar.contains("LocalSeekBarEndStyle.current") &&
                seekBar.contains("val edgeInsetPx = with(density) { trackEndInset.toPx() }") &&
                !seekBar.contains("collapsedEndInset.toPx()") &&
                seekBar.contains("collapsedEndpointMarkers && expansion < 1f") &&
                seekBar.contains("SeekBarEndpointMarkerRadius") &&
                seekBar.contains("Offset(trackLeft, centerY)") &&
                seekBar.contains("Offset(trackLeft + trackWidth, centerY)") &&
                seekBar.contains("val markerColor = collapsedTrackColor.withOverlayAlpha(collapsedTrackColor.alpha * markerAlpha)") &&
                !seekBar.contains("activeColor.withOverlayAlpha"),
        )
    }

    @Test
    fun persistentTitleHostUsesCompactTypographyAndUnifiedElementTransition() {
        val persistent = source("ui/player/PlayerPersistentChrome.kt")
        val persistentTokens = listOf(
            "resolvePlayerTitleTypography(controlsVisible = false)",
            "withOverlayAlpha(typography.titleAlpha)",
            "withOverlayAlpha(typography.pathAlpha)",
            "LocalPlayerTitleTypography provides typography",
            "titleStyle = AppTextStyles.heading",
            "resolveAnimatedPlayerTitleTypography(",
            "pathStyle = AppTextStyles.caption",
            "titleAlpha = 1f",
        )
        assertTrue(
            "常驻标题按常驻态排版设置小字号与低不透明度，呼出态为 heading 17sp 且无整宽阴影：缺少 ${persistentTokens.filterNot(persistent::contains)}",
            persistentTokens.all(persistent::contains) &&
                !persistent.contains("PersistentTitleScrimStops") &&
                !persistent.contains("TopBarScrimStops"),
        )
        val titleHeader = source("ui/player/PlayerTopBarControls.kt")
        assertTrue(
            "顶栏消费注入排版并支持按呼出分数连续过渡同一标题元素",
            titleHeader.contains("LocalPlayerTitleTypography.current") &&
                titleHeader.contains("style = typography.titleStyle") &&
                titleHeader.contains("style = typography.pathStyle") &&
                titleHeader.contains("titleExpansionFraction") &&
                titleHeader.contains("resolveAnimatedPlayerTitleTypography"),
        )
        val overlays = source("ui/player/PlayerOverlays.kt")
        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "常驻与呼出标题由 PlayerTopBarOverlay 同一元素经动画分数驱动，不再分裂为两套标题层",
            overlays.contains("LocalPlayerPersistentTitle.current") &&
                overlays.contains("titleExpansionFraction") &&
                overlays.contains("PlayerTopBarTransitionState(") &&
                !layout.contains("PersistentChromeHost(") &&
                persistent.contains("ExpandedPlayerTitleTypography"),
        )
    }

    @Test
    fun unifiedSeekBarWiresCornerTreatmentIntoClipShapeAndSeekBar() {
        val chrome = source("ui/player/PlayerBottomChrome.kt")
        val corner = source("ui/player/PlayerSeekBarCornerTreatment.kt")
        assertTrue(
            "唯一进度条按系统圆角计算统一内缩并把端点样式传给 PlayerSeekBar",
            chrome.contains("rememberSeekBarCornerAdaptation(horizontalInset)") &&
                chrome.contains("LocalSeekBarEndStyle provides endStyle") &&
                chrome.contains("horizontalInset: Dp = Spacing.none") &&
                !chrome.contains("seekBarScreenCornerClip") &&
                corner.contains("resolveSeekBarCornerTreatment(radius)") &&
                corner.contains("resolveSeekBarExtraEndInset(horizontalInset, treatment)") &&
                corner.contains("LocalScreenCornerRadiusOverride"),
        )
    }

    @Test
    fun collapsedPersistentProgressTrackAndBufferUseVisibleWhiteTokensForDarkSurfaces() {
        val track = MediaOverlayTokens.ProgressCollapsedTrack
        val buffered = MediaOverlayTokens.ProgressCollapsedBuffered
        assertTrue(
            "常驻进度条轨道必须为约 38% 白",
            track.red == 1f &&
                track.green == 1f &&
                track.blue == 1f &&
                track.alpha in 0.35f..0.42f,
        )
        assertTrue(
            "常驻进度条缓冲段必须为约 72% 白且高于未播轨道",
            buffered.red == 1f &&
                buffered.green == 1f &&
                buffered.blue == 1f &&
                buffered.alpha in 0.65f..0.85f &&
                buffered.alpha > track.alpha,
        )
        val seekBar = source("ui/components/PlayerSeekBar.kt")
        assertTrue(
            "常驻细条深色背景轨道与缓冲段取独立白色 token 而非 60% 黑 scrim",
            seekBar.contains("val collapsedTrackColor = if (darkBackground) MediaOverlayTokens.ProgressCollapsedTrack else trackColor") &&
                seekBar.contains("val collapsedBufferedColor = if (darkBackground) MediaOverlayTokens.ProgressCollapsedBuffered else bufferedColor") &&
                !seekBar.contains("val collapsedTrackColor = if (darkBackground) MediaOverlayTokens.scrim"),
        )
        assertCollapsedBackingAndSlotGeometry(seekBar)
    }

    private fun assertCollapsedBackingAndSlotGeometry(seekBar: String) {
        val backing = MediaOverlayTokens.ProgressCollapsedBacking
        assertTrue(
            "常驻进度条深色衬底必须为不透明深色：alpha=${backing.alpha}",
            backing.red < 0.2f &&
                backing.green < 0.2f &&
                backing.blue < 0.2f &&
                backing.alpha == 1f,
        )
        assertTrue(
            "常驻细条绘制 ProgressCollapsedBacking 深色衬底与 ProgressCollapsedOutlineWidth 描边",
            seekBar.contains("MediaOverlayTokens.ProgressCollapsedBacking") &&
                seekBar.contains("AppComponentTokens.ProgressCollapsedOutlineWidth"),
        )
        assertEquals(
            (AppComponentTokens.ProgressThinHeight + AppComponentTokens.ProgressCollapsedOutlineWidth) * 2,
            AppComponentTokens.ProgressCollapsedSlotHeight,
        )
        assertEquals(6.dp, AppComponentTokens.ProgressCollapsedSlotHeight)
        assertEquals(AppComponentTokens.ProgressCollapsedSlotHeight / 2f, seekBarTrackCenterY(0f))
        assertTrue(
            "常驻细条底边距槽位底边不得超过 2dp：${seekBarTrackCenterY(0f) - AppComponentTokens.ProgressThinHeight / 2f}",
            seekBarTrackCenterY(0f) - AppComponentTokens.ProgressThinHeight / 2f <= 2.dp,
        )
    }

    private data class ScreenCornerRadiusCase(
        val radius: androidx.compose.ui.unit.Dp?,
        val expectedInset: androidx.compose.ui.unit.Dp,
    )
}
