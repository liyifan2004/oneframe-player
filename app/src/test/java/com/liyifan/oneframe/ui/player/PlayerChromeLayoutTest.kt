/*
[INPUT]: 依赖 JUnit 4、android.content.pm.ActivityInfo、ui.graphics.Color?（无）、testing.KotlinSourceScanner、ui.player 纯规则（PlayerChromeOrientation、playerChromeMetrics、resolvePlayerChromeOrientation、shouldUseLandscapeControlStrip、resolvePlayerCalloutHeights、resolveFullscreenOrientationRequest、PLAYER_UTILITY_ICON_SIZE、PLAYER_LOCK_ICON_SIZE、resolveSeekBarCornerTreatment、resolveSeekBarCollapsedEndInset、resolvePlayerTitleTypography、resolveAnimatedPlayerTitleTypography 等）与 ui.theme（AppComponentTokens、AppIconSize、MediaOverlayTokens）
[OUTPUT]: 导出 PlayerChromeLayoutTest（横竖屏独立度量、呼出控件高度占比上限、全屏可回竖屏、常驻进度条两端内缩屏幕圆角安全区与兜底、标题字号与不透明度、极弱渐变与无整屏压暗、锁定图标 16dp 光学修正、横屏中线居中与底栏贴底、单行工具行等比缩放，9 个用例）
[POS]: test/ui/player 的 G1 布局批次回归门禁，覆盖 F-01/F-08/F-10/F-12/F-13/F-14/F-15/F-16/F-17/F-18/F-22。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.content.pm.ActivityInfo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlayerChromeLayoutTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun source(relativePath: String): String {
        val file = File(mainJavaDir, "com/liyifan/oneframe/$relativePath")
        assertTrue("找不到源码：$relativePath", file.isFile)
        return KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
    }

    private fun resolveResDir(): File {
        val candidates = listOf(
            File(workingDir, "src/main/res"),
            File(workingDir, "app/src/main/res"),
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: throw AssertionError("找不到 res 目录：${workingDir.absolutePath}")
    }

    @Test
    fun portraitAndLandscapeUseIndependentMetrics() {
        val portrait = playerChromeMetrics(PlayerChromeOrientation.Portrait)
        val landscape = playerChromeMetrics(PlayerChromeOrientation.Landscape)
        assertEquals(PlayerChromeOrientation.Portrait, resolvePlayerChromeOrientation(isLandscape = false))
        assertEquals(PlayerChromeOrientation.Landscape, resolvePlayerChromeOrientation(isLandscape = true))
        assertNotEquals("横竖屏底栏工具间距必须独立设定", portrait.utilityButtonSpacing, landscape.utilityButtonSpacing)
        assertNotEquals("横竖屏中线控制组间距必须独立设定", portrait.centerControlGap, landscape.centerControlGap)
        assertNotEquals("横竖屏顶部内边距必须独立设定", portrait.topBarVerticalPadding, landscape.topBarVerticalPadding)
        assertNotEquals("横竖屏底栏上下内边距必须独立设定", portrait.bottomBarBottomPadding, landscape.bottomBarBottomPadding)
        assertFalse(portrait.inlineControlStrip)
        assertTrue(landscape.inlineControlStrip)
        assertTrue(landscape.utilityButtonSpacing.value > portrait.utilityButtonSpacing.value)
        assertTrue(landscape.centerControlGap.value > portrait.centerControlGap.value)
        assertTrue(shouldUseLandscapeControlStrip(availableWidthDp = 768f, fontScale = 1f))
        assertFalse("大字号回落两行", shouldUseLandscapeControlStrip(availableWidthDp = 768f, fontScale = 1.3f))
        assertFalse("过窄横屏回落两行", shouldUseLandscapeControlStrip(availableWidthDp = 480f, fontScale = 1f))
    }

    @Test
    fun calloutHeightsStayWithinFortyPercentAndLandscapeIsLowerThanPortrait() {
        val portrait = resolvePlayerCalloutHeights(PlayerChromeOrientation.Portrait, layoutWidthDp = 400f)
        val landscape = resolvePlayerCalloutHeights(PlayerChromeOrientation.Landscape, layoutWidthDp = 800f)
        val portraitRatio = portrait.total.value / 800f
        val landscapeRatio = landscape.total.value / 400f
        assertTrue("竖屏呼出控件上下合计 $portraitRatio 必须 ≤ 40%", portraitRatio <= 0.40f + 0.0001f)
        assertTrue("横屏呼出控件上下合计 $landscapeRatio 必须 ≤ 40%", landscapeRatio <= 0.40f + 0.0001f)
        assertTrue("横屏占比 $landscapeRatio 必须低于竖屏 $portraitRatio", landscapeRatio < portraitRatio)
        val portraitWithTimer = resolvePlayerCalloutHeights(
            PlayerChromeOrientation.Portrait,
            withTimerLabel = true,
            layoutWidthDp = 400f,
        )
        val landscapeWithTimer = resolvePlayerCalloutHeights(
            PlayerChromeOrientation.Landscape,
            withTimerLabel = true,
            layoutWidthDp = 800f,
        )
        assertTrue(portraitWithTimer.total.value / 800f <= 0.40f + 0.0001f)
        assertTrue(landscapeWithTimer.total.value / 400f <= 0.40f + 0.0001f)
        assertTrue(
            "带定时行时横屏占比 ${landscapeWithTimer.total.value / 400f} 仍低于竖屏 ${portraitWithTimer.total.value / 800f}",
            landscapeWithTimer.total.value / 400f < portraitWithTimer.total.value / 800f,
        )
        val layout = source("ui/player/PlayerScreenLayout.kt")
        val controls = source("ui/player/PlayerControls.kt")
        assertTrue(
            "底栏实际按横屏单行控制条与方向度量排版",
            controls.contains("resolvePlayerBottomBarLayout(") &&
                controls.contains("PlayerBottomBarLayout.InlineStrip") &&
                controls.contains("playerChromeMetrics(orientation)"),
        )
    }

    @Test
    fun fullscreenButtonReturnsToPortraitFromLandscape() {
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
            resolveFullscreenOrientationRequest(isLandscape = true),
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
            resolveFullscreenOrientationRequest(isLandscape = false),
        )
        val topBar = source("ui/player/PlayerTopBarControls.kt")
        val actions = topBar.substringAfter("private fun TopBarActionButtons(").substringBefore("private fun TopBarBackButton(")
        assertTrue(
            "横屏全屏按钮图标切换为退出全屏四角图标并可回到竖屏",
            actions.contains("AppIcons.ExitFullscreen") &&
                actions.contains("AppIcons.Fullscreen") &&
                actions.contains("R.string.player_exit_fullscreen"),
        )
        val overlays = source("ui/player/PlayerOverlays.kt")
        assertTrue(
            "点击全屏按钮按当前方向切换并回到竖屏",
            overlays.contains("actions.toggleFullscreenOrientation(isLandscape)"),
        )
        val screenActions = source("ui/player/PlayerScreenActions.kt")
        assertTrue(
            "方向切换请求统一经 resolveFullscreenOrientationRequest 生成",
            screenActions.contains("resolveFullscreenOrientationRequest(isLandscape)") &&
                !screenActions.contains("SCREEN_ORIENTATION_SENSOR_PORTRAIT") &&
                !screenActions.contains("SCREEN_ORIENTATION_SENSOR_LANDSCAPE"),
        )
        val zh = File(resolveResDir(), "values/strings_player.xml").readText(Charsets.UTF_8)
        val en = File(resolveResDir(), "values-en/strings_player.xml").readText(Charsets.UTF_8)
        assertTrue(zh.contains("name=\"player_exit_fullscreen\">退出全屏"))
        assertTrue(en.contains("name=\"player_exit_fullscreen\">Exit fullscreen"))
    }

    @Test
    fun persistentSeekBarEndsStayInsideScreenCornerSafeAreaInBothOrientations() {
        val layers = source("ui/player/PlayerScreenControlLayers.kt")
        assertTrue(
            "底部控制层常驻态保留导航栏与横向开孔安全区，不再把细条贴到屏幕边缘裁切",
            layers.contains("playerBottomChromeInsets(AlwaysExpandedChromeExpansion)") &&
                layers.contains("navigationBars.getBottom(density) * fraction") &&
                layers.contains("horizontalCutout.getLeft(density, layoutDirection)") &&
                layers.contains("BottomBarScrimStops") &&
                !layers.contains("SeekBarCornerTreatment.ScreenCornerClip"),
        )
        // 竖屏与横屏共用同一两端内缩规则：内缩量大于圆角半径，两种方向下端点都在屏幕可见范围内。
        listOf(PlayerChromeOrientation.Portrait, PlayerChromeOrientation.Landscape).forEach { orientation ->
            assertTrue("${orientation.name} 必须共用底部控制层装配", playerChromeMetrics(orientation).horizontalPadding.value > 0f)
        }
        val corner = source("ui/player/PlayerSeekBarCornerTreatment.kt")
        assertTrue(
            "常驻细条始终内缩到屏幕圆角安全区并绘制圆头收尾，不再使用屏幕边缘裁切形状",
            corner.contains("resolveSeekBarCornerTreatment(") &&
                corner.contains("resolveSeekBarCollapsedEndInset(") &&
                corner.contains("resolveSeekBarEndpointMarkerAlpha(") &&
                corner.contains("rememberScreenBottomCornerRadiusDp()") &&
                !corner.contains("BottomCornerClipShape") &&
                !corner.contains("shape = clipShape"),
        )
        val styled = resolveSeekBarCornerTreatment(36.dp)
        assertEquals(40.dp, styled.collapsedEndInset)
        assertEquals(40.dp, resolveSeekBarCollapsedEndInset(styled, expansionFraction = 0f))
        assertEquals(0.dp, resolveSeekBarCollapsedEndInset(styled, expansionFraction = 1f))
        val floatDensityBarWidthDp = 400f
        assertTrue(
            "400dp 竖屏下两端内缩后轨道仍有可见长度",
            floatDensityBarWidthDp - 2 * styled.collapsedEndInset.value > 0f,
        )
        val landscapeWidthDp = 800f
        assertTrue(
            "800dp 横屏下两端内缩后轨道仍有可见长度",
            landscapeWidthDp - 2 * styled.collapsedEndInset.value > 0f,
        )
        val fallback = resolveSeekBarCornerTreatment(null)
        assertEquals(16.dp, fallback.collapsedEndInset)
        assertEquals(16.dp, resolveSeekBarCollapsedEndInset(fallback, expansionFraction = 0f))
        assertEquals(1f, resolveSeekBarEndpointMarkerAlpha(expansionFraction = 0f), 0f)
        val chrome = source("ui/player/PlayerBottomChrome.kt")
        assertTrue(
            "唯一进度条继续接线圆角安全区内缩与端点样式",
            chrome.contains("seekBarScreenCornerClip") == false &&
                chrome.contains("LocalSeekBarCollapsedEndStyle provides collapsedEndStyle"),
        )
    }

    @Test
    fun titleFontSizeStaysWithinSixteenToEighteenSpWithAnimatedStateTransition() {
        val persistent = resolvePlayerTitleTypography(controlsVisible = false)
        val expanded = resolvePlayerTitleTypography(controlsVisible = true)
        assertEquals(15.sp, persistent.titleStyle.fontSize)
        assertEquals(17.sp, expanded.titleStyle.fontSize)
        assertTrue(expanded.titleStyle.fontSize.value in 16f..18f)
        assertEquals(1f, expanded.titleAlpha, 0.0001f)
        assertEquals(0.60f, persistent.titleAlpha, 0.0001f)
        assertEquals(0.45f, persistent.pathAlpha, 0.0001f)
        assertEquals(MediaOverlayTokens.overlayText.alpha, expanded.pathAlpha, 0.0001f)
        val frame = resolveAnimatedPlayerTitleTypography(0.5f)
        assertTrue(frame.titleStyle.fontSize.value in 15f..17f)
        assertTrue(frame.titleAlpha in 0.60f..1f)
        val overlays = source("ui/player/PlayerOverlays.kt")
        assertTrue(
            "标题作为同一元素由呼出进度驱动字号、不透明度与操作区显隐",
            overlays.contains("PlayerTopBarTransitionState(") &&
                overlays.contains("animateFloatAsState(") &&
                overlays.contains("actionsAlpha = actionsAlpha") &&
                overlays.contains("scrimAlpha = scrimAlpha") &&
                source("ui/player/PlayerTopBarControls.kt").contains("LocalPlayerTopBarTransition.current"),
        )
    }

    @Test
    fun chromeUsesWeakEdgeGradientsWithoutFullScreenDimOrPersistentTitleShadow() {
        assertTrue(MediaOverlayTokens.scrimEdge.alpha <= 0.32f)
        listOf(
            MediaOverlayTokens.TopBarScrimStops,
            MediaOverlayTokens.BottomBarScrimStops,
        ).forEach { stops ->
            assertTrue(stops.any { it.second == 0f })
            assertTrue(stops.all { it.second <= MediaOverlayTokens.scrimEdge.alpha + 0.002f })
        }
        val surface = source("ui/player/PlayerVideoSurfaceLayer.kt")
        assertFalse(
            "视频表面不得叠加整屏压暗遮罩",
            surface.contains("VideoControlsScrim") || surface.contains("MediaOverlayTokens.scrimSoft"),
        )
        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertFalse("播放页不得再挂整屏压暗遮罩", layout.contains("MediaOverlayTokens.scrimSoft"))
        val persistent = source("ui/player/PlayerPersistentChrome.kt")
        assertFalse(
            "常驻标题不得带整宽阴影",
            persistent.contains("overlayScrimBrush") || persistent.contains("ScrimStops"),
        )
        val topBar = source("ui/player/PlayerTopBarControls.kt")
        assertTrue(
            "顶栏/底栏弱渐变随呼出态渐显并在常驻收起时消失",
            topBar.contains("TopBarScrimLayer(") &&
                source("ui/player/PlayerChromeLayout.kt").let { chromeLayout ->
                    chromeLayout.contains("overlayScrimBrush(MediaOverlayTokens.TopBarScrimStops)") &&
                        chromeLayout.contains("graphicsLayer { alpha = scrimAlpha.coerceIn(0f, 1f) }")
                } &&
                source("ui/player/PlayerScreenControlLayers.kt").contains("graphicsLayer { alpha = expansion.value }"),
        )
    }

    @Test
    fun lockIconUsesOpticalCorrectionToMatchUtilityIconWeight() {
        assertEquals(AppIconSize.s18, PLAYER_UTILITY_ICON_SIZE)
        assertEquals(AppIconSize.s16, PLAYER_LOCK_ICON_SIZE)
        assertTrue("锁定图标光学修正必须小于常规工具图标", PLAYER_LOCK_ICON_SIZE < PLAYER_UTILITY_ICON_SIZE)
        val controls = source("ui/player/PlayerControls.kt")
        assertTrue(
            "底栏纯图标与带文字工具按钮统一引用 PLAYER_UTILITY_ICON_SIZE",
            controls.contains("modifier = Modifier.size(PLAYER_UTILITY_ICON_SIZE),") &&
                Regex("""PLAYER_UTILITY_ICON_SIZE""").findAll(controls).count() >= 2,
        )
        val lock = source("ui/player/PlayerLockOverlay.kt")
        val entry = lock.substringAfter("internal fun PlayerLockEntryButton")
            .substringBefore("internal fun BoxScope.PlayerLockOverlay")
        assertTrue(
            "锁定入口经 PLAYER_LOCK_ICON_SIZE 光学修正，不再与 18dp 工具图标同尺寸",
            entry.contains("Modifier.size(PLAYER_LOCK_ICON_SIZE)") &&
                !entry.contains("PLAYER_UTILITY_ICON_SIZE"),
        )
        val portrait = playerChromeMetrics(PlayerChromeOrientation.Portrait)
        val landscape = playerChromeMetrics(PlayerChromeOrientation.Landscape)
        assertEquals(portrait.horizontalPadding, landscape.horizontalPadding)
    }

    @Test
    fun landscapeCenterControlsStayVerticallyCenteredAndBottomChromeAnchorsToBottom() {
        val layers = source("ui/player/PlayerScreenControlLayers.kt")
        val centerLayer = layers.substringAfter("internal fun BoxScope.PlayerVideoCenterControlsLayer(")
            .substringBefore("internal fun BoxScope.PlayerVideoBottomControlsLayer(")
        assertTrue(
            "横屏中线控件在完整画面垂直居中，不与顶部标题区重合",
            centerLayer.contains("Modifier.align(Alignment.Center)") &&
                centerLayer.contains("navigationBarsPadding()") &&
                centerLayer.contains("portraitCenterControlsBottomPaddingDp("),
        )
        val bottomLayer = layers.substringAfter("internal fun BoxScope.PlayerVideoBottomControlsLayer(")
        assertTrue(
            "底栏锚定屏幕底部",
            bottomLayer.contains("Modifier.align(Alignment.BottomCenter)"),
        )
        val controls = source("ui/player/PlayerControls.kt")
        assertTrue(
            "横屏单行控制条把时间、进度条与工具按钮并排贴底",
            controls.contains("if (inlineControlStrip)") &&
                controls.contains("Arrangement.spacedBy(metrics.utilityButtonSpacing)") &&
                controls.contains("Arrangement.spacedBy(metrics.bottomRowGap)"),
        )
        val center = source("ui/player/PlayerCenterControls.kt")
        assertTrue(
            "中线控制组间距按方向取 metrics.centerControlGap",
            center.contains("playerChromeMetrics(orientation).centerControlGap.value"),
        )
        assertTrue(AppComponentTokens.TouchTarget.value >= 48f)
    }

    @Test
    fun volumeButtonStaysInFixedFirstScreenRowAfterLockAndPanelExposesEqualizer() {
        val controls = source("ui/player/PlayerControls.kt")
        val utilityButtons = controls.substringAfter("val utilityButtons")
            .substringBefore("val windowSize")
        val order = listOf(
            "AppIcons.PlaylistPlay",
            "PlayerSpeedUtilityButton(",
            "AppIcons.Timer",
            "PlayerLockEntryButton(",
            "PlayerVolumeUtilityButton(",
        ).map { token ->
            utilityButtons.indexOf(token).also { index ->
                assertTrue("固定首屏工具行缺少 $token", index >= 0)
            }
        }
        assertTrue("固定首屏工具行必须按 队列→倍速→定时→锁定→音量 排序：$order", order == order.sorted())
        assertFalse("底栏不再保留字幕/音轨图标", utilityButtons.contains("AppIcons.Subtitles"))
        assertFalse("底栏不再保留音轨点击回调", controls.contains("onTracksClick"))
        assertFalse("音量不得再放进需左滑才可见的横向滚动区", controls.contains("scrollableUtilityButtons"))
        assertFalse("横屏单行控制条不得重复渲染音量按钮", controls.contains("PlayerVolumeUtilityButton(\n                            volumeLevel"))
        val bottomChrome = source("ui/player/PlayerBottomChrome.kt")
        assertFalse(
            "底栏工具行取消横向滚动区，绝不隐藏任何按钮",
            bottomChrome.contains("horizontalScroll(") || bottomChrome.contains("scrollableContent"),
        )
        assertTrue(
            "底栏工具行改为单行布局，放不下时等比缩小绝不换行",
            !bottomChrome.contains("FlowRow(") &&
                bottomChrome.contains("Layout(") &&
                bottomChrome.contains("scaleX = scale") &&
                bottomChrome.contains("scaleY = scale"),
        )
        assertTrue(
            "底栏根节点挂手势屏障消费指针事件，阻止横向滑动触发视频进度/亮度/音量手势",
            controls.contains("playerBottomControlsGestureShield()") &&
                controls.contains("PointerEventPass.Main") &&
                controls.contains("change.consume()"),
        )
        val volumeSheet = source("ui/player/VolumeSheets.kt")
        assertTrue(
            "音量面板顶部即展示均衡器开关与软件增益，启用后展开预设与频段",
            volumeSheet.contains("EqualizerHeader(") &&
                volumeSheet.contains("EqualizerDetails(") &&
                volumeSheet.contains("R.string.player_volume_software_gain") &&
                volumeSheet.indexOf("EqualizerHeader(") < volumeSheet.indexOf("Slider(") &&
                volumeSheet.contains("R.string.player_equalizer_title"),
        )
    }
}
