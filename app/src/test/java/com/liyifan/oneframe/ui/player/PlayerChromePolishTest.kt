/*
[INPUT]: 依赖 JUnit 4、androidx.compose.ui.unit.dp、androidx.compose.ui.unit.lerp、testing.KotlinSourceScanner、ui.components.seekBarTrackCenterY、ui.player（playerChromeMetrics、PlayerChromeOrientation）与 ui.theme（AppComponentTokens、AppPlayerLayout、MediaOverlayTokens）
[OUTPUT]: 导出 PlayerChromePolishTest（播放器 chrome 修正收尾门禁：进度条轨道铺满内容盒无额外内缩、常驻细条无衬底无描边无端帽且 2dp 贴底、底部控制层视频导航栏 inset 随展开分数收放且保留渐变遮罩、工具按钮激活态只用 accent 颜色无底色块与描边、底栏五按钮使用遮罩专用按压 token 与统一 40dp 视觉框、展开态槽位恒为 48dp 不受常驻 2dp 槽位影响，7 个用例）
[POS]: test/ui/player 的播放器 chrome 修正结构门禁与纯规则测试，防止进度条内缩分叉、常驻细条重新加衬底/描边/端帽、折叠槽位推挤展开态工具行与激活态重新出现实心底块。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.ui.unit.dp
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.components.seekBarTrackCenterY
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppPlayerLayout
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import androidx.compose.ui.unit.lerp as lerpDp

class PlayerChromePolishTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun source(relativePath: String): String {
        val file = File(mainJavaDir, "com/liyifan/oneframe/$relativePath")
        assertTrue("找不到源码：$relativePath", file.isFile)
        return KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
    }

    @Test
    fun progressBarTrackSpansFullContentBoxInBothStates() {
        val controls = source("ui/player/PlayerControls.kt")
        val progressBox = controls.substringAfter("// C1 进度条").substringBefore("seekBarContent()")
        assertTrue(
            "C1 进度条展开态内缩取内容盒 horizontalPadding，常驻态取圆角安全内缩并随展开分数插值",
            progressBox.contains(".playerChromeProgressHorizontalInset(") &&
                progressBox.contains("contentInset = horizontalPadding") &&
                progressBox.contains("collapsedInset = collapsedProgressInset") &&
                progressBox.contains("PLAYER_CHROME_PROGRESS_TAG") &&
                controls.contains("horizontalPadding = horizontalPadding") &&
                controls.contains("resolveCollapsedPlayerProgressHorizontalInset("),
        )
        assertFalse("底部层不再向唯一进度条传额外端点内缩", controls.contains("horizontalInset = horizontalPadding"))
        val bottomChrome = source("ui/player/PlayerBottomChrome.kt")
        assertFalse(
            "唯一进度条不再使用旧圆角适配器",
            bottomChrome.contains("rememberSeekBarCornerAdaptation") ||
                bottomChrome.contains("LocalSeekBarEndStyle"),
        )
        assertTrue(
            "常驻进度条圆角内缩经独立 modifier 按展开分数连续过渡",
            bottomChrome.contains("internal fun Modifier.playerChromeProgressHorizontalInset(") &&
                bottomChrome.contains("lerpDp(collapsedInset, contentInset, fraction)"),
        )
        val seekBar = source("ui/components/PlayerSeekBar.kt")
        assertTrue(
            "PlayerSeekBar 轨道从 0 铺到 width，展开与常驻一致",
            seekBar.contains("val trackLeft") == false &&
                seekBar.contains("topLeft = Offset(0f, trackTop)") &&
                seekBar.contains("size = Size(width, trackHeight)"),
        )
        assertFalse(
            "PlayerSeekBar 不得保留按展开分数或圆角叠加的内缩",
            seekBar.contains("collapsedEndInset") || seekBar.contains("trackEndInset"),
        )
    }

    @Test
    fun persistentProgressBarHasNoBackingOutlineOrEndpoints() {
        val seekBar = source("ui/components/PlayerSeekBar.kt")
        assertFalse(
            "常驻细条不再绘制衬底、描边或端帽圆点",
            seekBar.contains("ProgressCollapsedBacking") ||
                seekBar.contains("ProgressCollapsedOutlineWidth") ||
                seekBar.contains("collapsedEndpointMarkers") ||
                seekBar.contains("SeekBarEndpointMarkerRadius") ||
                seekBar.contains("markerColor"),
        )
        assertTrue(
            "常驻细条槽位 2dp 等于细条高度且中心 1dp，底边贴槽位底边",
            AppComponentTokens.ProgressCollapsedSlotHeight == AppComponentTokens.ProgressThinHeight,
        )
        assertEquals(2.dp, AppComponentTokens.ProgressCollapsedSlotHeight)
        assertEquals(1.dp, seekBarTrackCenterY(0f))
        assertEquals(
            AppComponentTokens.ProgressCollapsedSlotHeight,
            seekBarTrackCenterY(0f) + AppComponentTokens.ProgressThinHeight / 2f,
        )
        val track = MediaOverlayTokens.ProgressTrack
        assertEquals(0.60f, track.alpha, 0.0005f)
        assertEquals(0x80 / 255f, track.red, 0.0005f)
        assertTrue(MediaOverlayTokens.ProgressBufferedTrack.alpha > track.alpha)
    }

    @Test
    fun bottomControlLayersKeepSymmetricalSafeAreaWiring() {
        val layers = source("ui/player/PlayerScreenControlLayers.kt")
        assertTrue(
            "底部控制层按三段式安全区贴底并保留底部渐变遮罩",
            layers.contains("rememberPlayerChromeInsets(") && layers.contains("BottomBarScrimStops"),
        )
        assertTrue(
            "视频底部导航栏 inset 随展开分数收放，常驻收起态为 0dp 贴底",
            layers.contains("playerChromeExpansionPaddings(") &&
                layers.contains("bottom = insets.bottom") &&
                !layers.contains("padding(bottom = insets.bottom)"),
        )
        assertFalse(
            "底部控制层不得使用旧的屏幕圆角裁切策略",
            layers.contains("SeekBarCornerTreatment"),
        )
        listOf(PlayerChromeOrientation.Portrait, PlayerChromeOrientation.Landscape).forEach { orientation ->
            assertTrue("${orientation.name} 必须共用底部控制层装配", playerChromeMetrics(orientation).horizontalPadding.value > 0f)
        }
    }

    @Test
    fun activeTintsUseDesignPaletteAccentAndInactiveUseNeutralOverlayTokens() {
        val controls = source("ui/player/PlayerControls.kt")
        assertTrue(
            "激活态使用 appDesignPalette.accent（倍速 ≠ 1.0、定时已设、锁定已开、音量 >100%）",
            controls.contains("val accentToken = appDesignPalette.accent") &&
                controls.contains("activeTint = appDesignPalette.accent") &&
                controls.contains("overlayAccent = accentToken") &&
                controls.contains("tint = if (controlsLocked) accentToken else MediaOverlayTokens.overlayText"),
        )
        assertTrue(
            "非激活态使用中性 overlayText / OverlayTextPrimary",
            controls.contains("val iconTint = if (darkOverlay) MediaOverlayTokens.overlayText else appColors.textSecondary") &&
                controls.contains("normalTint = if (darkOverlay) MediaOverlayTokens.overlayText else appColors.textSecondary"),
        )
        assertFalse("不得硬编码颜色值", controls.contains("Color(0x") || controls.contains("Color.White"))
        val layers = source("ui/player/PlayerScreenControlLayers.kt")
        assertTrue(
            "播放底部层同时写入 controlsLocked 激活态",
            layers.contains("controlsLocked = ui.isControlsLocked"),
        )
    }

    @Test
    fun activeStatesUseColorOnlyWithoutSolidBlocksOrBorders() {
        val controls = source("ui/player/PlayerControls.kt")
        assertFalse(
            "工具按钮激活态不再画 accentSoft 底色块或 1dp 描边",
            controls.contains("playerUtilityActiveFrame") ||
                controls.contains("accentSoft") ||
                controls.contains(".border(") ||
                controls.contains("background("),
        )
        assertTrue(
            "定时与锁定图标按钮仅按 active 切换图标 tint，倍速激活显示文字而非图标",
            controls.contains("val resolvedTint = if (params.active) appDesignPalette.accent else params.tint") &&
                controls.contains("showIcon = !active") &&
                controls.contains("showLabel = active") &&
                !controls.contains("active = params.active"),
        )
        val lock = source("ui/player/PlayerLockOverlay.kt")
        assertFalse(
            "锁定入口不传 active 底色态",
            lock.contains("active: Boolean = false") || lock.contains("active = active"),
        )
    }

    @Test
    fun expandedChromeGeometryIsIndependentOfCollapsedSlotHeight() {
        assertEquals(
            "展开态进度条槽位恒为 48dp TouchTarget，与常驻 2dp 槽位无关",
            AppComponentTokens.TouchTarget,
            lerpDp(AppComponentTokens.ProgressCollapsedSlotHeight, AppComponentTokens.TouchTarget, 1f),
        )
        assertEquals(
            "即便常驻槽位是旧 6dp，展开态槽位仍为 48dp，工具行相对位置不变",
            AppComponentTokens.TouchTarget,
            lerpDp(AppComponentTokens.ProgressThinHeight, AppComponentTokens.TouchTarget, 1f),
        )
        assertEquals(AppPlayerLayout.seekBarCenterY, seekBarTrackCenterY(1f))
        val chrome = source("ui/player/PlayerBottomChrome.kt")
        val overlay = source("ui/player/PlayerSeekBarOverlay.kt")
        assertTrue(
            "PlayerUnifiedSeekBar 经 playerSeekBarSlotLayout 以常驻槽位到 TouchTarget 的插值驱动槽位高度，展开态只取 TouchTarget",
            chrome.contains(".playerSeekBarSlotLayout(expansion)") &&
                overlay.contains("lerpDp(") &&
                overlay.contains("AppComponentTokens.ProgressCollapsedSlotHeight") &&
                overlay.contains("AppComponentTokens.TouchTarget") &&
                overlay.contains("expansion.value.coerceIn(0f, 1f)"),
        )
    }

    @Test
    fun bottom_tools_use_shared_press_layer_and_unified_visual_frame() {
        val controls = source("ui/player/PlayerControls.kt")
        assertTrue(
            "底栏工具按压走共享 AppPressIndication，不得整块变黑或切页面 surfaceSunken",
            controls.contains("rememberAppPressIndication(cornerRadius = AppComponentTokens.ButtonCornerRadius)") &&
                controls.contains("PlayerToolSlotVisual(") &&
                !controls.contains("OverlayControlPressed") &&
                !controls.contains("pressedContainerColor"),
        )
        val lock = source("ui/player/PlayerLockOverlay.kt")
        val entry = lock.substringAfter("internal fun PlayerLockEntryButton")
            .substringBefore("internal fun BoxScope.PlayerLockOverlay")
        assertTrue(
            "锁定入口按钮走共享按压覆盖层且不加圆形裁切，保持 40dp 视觉框",
            !entry.contains("pressedContainerColor") &&
                !entry.contains("OverlayControlPressed") &&
                !entry.contains(".clip(CircleShape)"),
        )
        val chrome = source("ui/player/PlayerBottomChrome.kt")
        assertTrue(
            "五按钮共享 PlayerToolSlotVisual：40dp 视觉框（AppShapeControl 12dp 圆角）居中于 48dp 槽位，按压覆盖层与视觉框同界",
            chrome.contains("internal fun PlayerToolSlotVisual(") &&
                chrome.contains(".size(AppComponentTokens.IconButtonVisualSize)") &&
                chrome.contains(".clip(AppShapeControl)") &&
                chrome.contains(".indication(") &&
                !chrome.contains(".background(pressedBackground"),
        )
    }
}
