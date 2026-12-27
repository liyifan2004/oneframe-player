/*
[INPUT]: 依赖 JUnit 4、androidx.compose.ui.unit.dp、androidx.compose.ui.unit.lerp、testing.KotlinSourceScanner、ui.components.seekBarTrackCenterY、ui.player（resolveSeekBarCornerTreatment、resolveSeekBarEndInset、resolveSeekBarExtraEndInset、resolveSeekBarEndpointMarkerAlpha、playerChromeMetrics）与 ui.theme（AppComponentTokens、AppPlayerLayout）
[OUTPUT]: 导出 PlayerChromePolishTest（P5b 播放器 chrome 收尾门禁：呼出与常驻进度条统一绘制内缩、端点圆点取轨道色而非纯白、展开态槽位恒为 48dp 不受常驻槽位高度影响、激活态倍速/定时/锁定带 accentSoft 底色块与 1dp accent 描边非颜色信号，6 个用例）
[POS]: test/ui/player 的 P5b chrome 观察收尾结构门禁与纯规则测试，防止进度条内缩分叉、端点被误读为已播进度、折叠槽位变更推挤展开态工具行与激活态只剩颜色线索。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.ui.unit.dp
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.components.seekBarTrackCenterY
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppPlayerLayout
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
    fun progressBarInsetIsUnifiedAcrossExpandedAndCollapsedStates() {
        val styled = resolveSeekBarCornerTreatment(36.dp)
        assertEquals(40.dp, styled.cornerSafeInset)
        assertEquals("圆角大于基础内缩时展开与常驻共用 40dp 绘制内缩", 40.dp, resolveSeekBarEndInset(16.dp, styled))
        assertEquals(24.dp, resolveSeekBarExtraEndInset(16.dp, styled))
        val smallCorner = resolveSeekBarCornerTreatment(10.dp)
        assertEquals("圆角安全区小于基础内缩时两侧均为 16dp，不再叠加收起内缩", 16.dp, resolveSeekBarEndInset(16.dp, smallCorner))
        assertEquals(0.dp, resolveSeekBarExtraEndInset(16.dp, smallCorner))
        val fallback = resolveSeekBarCornerTreatment(null)
        assertEquals(16.dp, fallback.cornerSafeInset)
        assertEquals(16.dp, resolveSeekBarEndInset(16.dp, fallback))
        assertEquals(0.dp, resolveSeekBarExtraEndInset(16.dp, fallback))
        assertTrue(
            "400dp 竖屏下两端内缩后轨道仍有可见长度",
            400f - 2 * resolveSeekBarEndInset(16.dp, styled).value > 0f,
        )
        assertTrue(
            "800dp 横屏下两端内缩后轨道仍有可见长度",
            800f - 2 * resolveSeekBarEndInset(16.dp, styled).value > 0f,
        )
        val controls = source("ui/player/PlayerControls.kt")
        assertTrue(
            "底部层把 O1 基础内缩传给唯一进度条参与统一计算",
            controls.contains("horizontalInset = horizontalPadding"),
        )
        val seekBar = source("ui/components/PlayerSeekBar.kt")
        assertTrue(
            "PlayerSeekBar 绘制内缩不再随展开分数变化",
            seekBar.contains("val edgeInsetPx = with(density) { trackEndInset.toPx() }"),
        )
        assertFalse("PlayerSeekBar 不得保留按展开分数叠加的常驻内缩", seekBar.contains("collapsedEndInset.toPx()"))
    }

    @Test
    fun progressBarEndpointMarkersUseTrackColorAsNeutralCaps() {
        val corner = source("ui/player/PlayerSeekBarCornerTreatment.kt")
        assertTrue(
            "进度条圆角安全区以统一内缩规则接入",
            corner.contains("resolveSeekBarCornerTreatment(") &&
                corner.contains("resolveSeekBarEndInset(") &&
                corner.contains("resolveSeekBarExtraEndInset(") &&
                corner.contains("resolveSeekBarEndpointMarkerAlpha(") &&
                corner.contains("rememberScreenBottomCornerRadiusDp()"),
        )
        assertFalse("不得回到屏幕边缘裁切形状", corner.contains("BottomCornerClipShape") || corner.contains("shape = clipShape"))
        val chrome = source("ui/player/PlayerBottomChrome.kt")
        assertTrue(
            "唯一进度条继续接线统一内缩与端点样式",
            chrome.contains("LocalSeekBarEndStyle provides endStyle") &&
                chrome.contains("rememberSeekBarCornerAdaptation(horizontalInset)"),
        )
        assertFalse("唯一进度条不得再使用边缘裁切", chrome.contains("seekBarScreenCornerClip"))
        val seekBar = source("ui/components/PlayerSeekBar.kt")
        assertTrue(
            "端点圆点填充取轨道色并先于缓冲与已播段绘制",
            seekBar.contains("val markerColor = collapsedTrackColor.withOverlayAlpha(collapsedTrackColor.alpha * markerAlpha)") &&
                seekBar.contains("collapsedEndpointMarkers && expansion < 1f"),
        )
        assertFalse("端点圆点不得再使用已播纯白色", seekBar.contains("val markerColor = activeColor.withOverlayAlpha"))
        assertEquals(1f, resolveSeekBarEndpointMarkerAlpha(expansionFraction = 0f), 0f)
    }

    @Test
    fun bottomControlLayersKeepSymmetricalSafeAreaWiring() {
        val layers = source("ui/player/PlayerScreenControlLayers.kt")
        assertTrue(
            "底部控制层按三段式安全区贴底并保留底部渐变遮罩",
            layers.contains("rememberPlayerChromeInsets(") && layers.contains("BottomBarScrimStops"),
        )
        assertFalse(
            "底部控制层不得使用旧的屏幕圆角裁切策略",
            layers.contains("SeekBarCornerTreatment.ScreenCornerClip"),
        )
        listOf(PlayerChromeOrientation.Portrait, PlayerChromeOrientation.Landscape).forEach { orientation ->
            assertTrue("${orientation.name} 必须共用底部控制层装配", playerChromeMetrics(orientation).horizontalPadding.value > 0f)
        }
    }

    @Test
    fun activeTintsUseDesignPaletteAccentAndInactiveUseNeutralOverlayTokens() {
        val controls = source("ui/player/PlayerControls.kt")
        assertTrue(
            "激活态使用 appDesignPalette.accent（倍速 ≠ 1.0、定时已设、锁定已开）",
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
    fun activeStatesCarryNonColorBlocksAndBorderBeyondAccentTint() {
        val controls = source("ui/player/PlayerControls.kt")
        assertTrue(
            "工具按钮激活态带 accentSoft 底色块与 1dp accent 描边",
            controls.contains("private fun Modifier.playerUtilityActiveFrame") &&
                controls.contains(".background(if (active) appDesignPalette.accentSoft else AppTransparent, shape)") &&
                controls.contains("width = AppComponentTokens.HairlineWidth") &&
                controls.contains("color = if (active) appDesignPalette.accent else AppTransparent"),
        )
        assertTrue(
            "定时与锁定图标按钮传入 active 激活态，倍速激活显示文字而非图标",
            controls.contains("active = params.active,") &&
                controls.contains("active = controlsLocked,") &&
                controls.contains("showIcon = !active") &&
                controls.contains("showLabel = active"),
        )
        val iconButton = source("ui/components/AppFocusIconButton.kt")
        assertTrue(
            "图标按钮激活态以 accentSoft 视觉底色块 + 1dp accent 描边提供非颜色线索",
            iconButton.contains("active: Boolean = false") &&
                iconButton.contains("active -> palette.accentSoft") &&
                iconButton.contains("Modifier.border(AppComponentTokens.HairlineWidth, palette.accent, AppShapeControl)"),
        )
    }

    @Test
    fun expandedChromeGeometryIsIndependentOfCollapsedSlotHeight() {
        assertEquals(
            "展开态进度条槽位恒为 48dp TouchTarget，与常驻槽位 6dp 无关",
            AppComponentTokens.TouchTarget,
            lerpDp(AppComponentTokens.ProgressCollapsedSlotHeight, AppComponentTokens.TouchTarget, 1f),
        )
        assertEquals(
            "即便常驻槽位是旧 2dp，展开态槽位仍为 48dp，工具行相对位置不变",
            AppComponentTokens.TouchTarget,
            lerpDp(AppComponentTokens.ProgressThinHeight, AppComponentTokens.TouchTarget, 1f),
        )
        assertEquals(AppPlayerLayout.seekBarCenterY, seekBarTrackCenterY(1f))
        val chrome = source("ui/player/PlayerBottomChrome.kt")
        assertTrue(
            "PlayerUnifiedSeekBar 以常驻槽位到 TouchTarget 的插值驱动槽位高度，展开态只取 TouchTarget",
            chrome.contains("lerpDp(") &&
                chrome.contains("AppComponentTokens.ProgressCollapsedSlotHeight") &&
                chrome.contains("AppComponentTokens.TouchTarget") &&
                chrome.contains("expansion.value.coerceIn(0f, 1f)"),
        )
    }
}
