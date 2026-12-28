/*
[INPUT]: 依赖 JUnit 4、java.io.File、androidx.compose.ui.unit.dp、testing.KotlinSourceScanner、ui.player（PLAYER_PORTRAIT_TRANSPORT_EDGE、PLAYER_PORTRAIT_TIME_EDGE、PLAYER_PORTRAIT_TOOL_EDGE、PlayerChromeEdge、resolveCollapsedPlayerProgressHorizontalInset、playerChromeMetrics、PlayerChromeOrientation、resolvePlayerChromeInsets、PlayerChromeSystemInsets）、ui.components.seekBarTrackCenterY 与 ui.theme（AppComponentTokens、AppPlayerLayout、MediaOverlayTokens）
[OUTPUT]: 导出 PlayerPersistentChromeAdaptationTest（播放器 chrome 修正门禁 R1–R9：单一对齐网格、展开态进度条与内容盒同缘、常驻进度条按圆角安全内缩含 API < 31 回退、常驻细条 2dp 贴底无衬底无描边无端帽、两态同色中性灰轨道与 accent 填充、常驻标题层与设置项一键移除并只随控件淡出、工具按钮激活态只用颜色、竖屏传输组居中且时间靠左工具靠右、横屏居中，10 个用例）
[POS]: test/ui/player 的播放器 chrome 修正结构门禁，锁定 2026-12-28 规格 R1–R9 的源码与 token 契约，防止对齐网格再次分叉、常驻进度条被屏幕圆角裁切、常驻标题复活、进度条再加衬底/描边/端帽或工具按钮再加激活底块。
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

class PlayerPersistentChromeAdaptationTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun source(relativePath: String): String {
        val file = File(mainJavaDir, "com/liyifan/oneframe/$relativePath")
        assertTrue("找不到源码：$relativePath", file.isFile)
        return KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
    }

    @Test
    fun r1ProgressTrackSpansFullContentBoxWithoutExtraInset() {
        val seekBar = source("ui/components/PlayerSeekBar.kt")
        assertTrue(
            "进度条轨道必须从可用宽度 0 铺到 width，不在 PlayerSeekBar 内追加任何端点内缩",
            seekBar.contains("topLeft = Offset(0f, trackTop)") &&
                seekBar.contains("size = Size(width, trackHeight)") &&
                !seekBar.contains("trackEndInset") &&
                !seekBar.contains("LocalSeekBarEndStyle") &&
                !seekBar.contains("edgeInsetPx"),
        )
        val bottomChrome = source("ui/player/PlayerBottomChrome.kt")
        assertTrue(
            "展开态内容盒内缩由 playerChromeProgressHorizontalInset 以展开分数连续插值",
            bottomChrome.contains("internal fun Modifier.playerChromeProgressHorizontalInset(") &&
                bottomChrome.contains("lerpDp(collapsedInset, contentInset, fraction)") &&
                bottomChrome.contains("placeable.placeRelative(insetPx, 0)"),
        )
        assertFalse(
            "统一进度条不再使用旧圆角适配器",
            bottomChrome.contains("rememberSeekBarCornerAdaptation") ||
                bottomChrome.contains("LocalSeekBarEndStyle"),
        )
        val controls = source("ui/player/PlayerControls.kt")
        assertTrue(
            "展开态进度条内缩仍取内容盒 horizontalPadding，常驻态取圆角安全内缩",
            controls.contains(".playerChromeProgressHorizontalInset(") &&
                controls.contains("contentInset = horizontalPadding") &&
                controls.contains("collapsedInset = collapsedProgressInset") &&
                controls.contains("resolveCollapsedPlayerProgressHorizontalInset(") &&
                Regex("""padding\(horizontal = horizontalPadding\)""").findAll(controls).count() >= 2 &&
                controls.contains("horizontalPadding = horizontalPadding"),
        )
        val cornerFile = File(mainJavaDir, "com/liyifan/oneframe/ui/player/PlayerSeekBarCornerTreatment.kt")
        assertFalse("旧的圆角安全区内缩文件必须删除", cornerFile.exists())
    }

    @Test
    fun r9CollapsedProgressInsetRespectsScreenCornerRadiusWithApiFallback() {
        assertEquals(
            "内容盒 16dp + 圆角 24dp + 2dp 安全间隙 = 26dp",
            26.dp,
            resolveCollapsedPlayerProgressHorizontalInset(contentInset = 16.dp, screenCornerRadius = 24.dp),
        )
        assertEquals(
            "圆角 8dp + 2dp 小于内容盒 16dp 时保持内容盒内缩",
            16.dp,
            resolveCollapsedPlayerProgressHorizontalInset(contentInset = 16.dp, screenCornerRadius = 8.dp),
        )
        assertEquals(
            "API < 31 读不到圆角时回退固定 32dp 安全内缩",
            32.dp,
            resolveCollapsedPlayerProgressHorizontalInset(contentInset = 16.dp, screenCornerRadius = null),
        )
        assertEquals(
            "横屏内容盒 57dp 大于圆角安全值时不收缩",
            57.dp,
            resolveCollapsedPlayerProgressHorizontalInset(contentInset = 57.dp, screenCornerRadius = 24.dp),
        )
        assertEquals("圆角安全间隙 2dp", 2.dp, AppPlayerLayout.collapsedProgressCornerGap)
        assertEquals("API < 31 回退安全内缩 32dp", 32.dp, AppPlayerLayout.collapsedProgressFallbackInset)
        val chrome = source("ui/player/PlayerChromeCornerInsets.kt")
        assertTrue(
            "圆角读数走 API 31+ WindowInsets 左右下角取较大值，低版本回退 32dp token",
            chrome.contains("getRoundedCorner(RoundedCorner.POSITION_BOTTOM_LEFT)") &&
                chrome.contains("getRoundedCorner(RoundedCorner.POSITION_BOTTOM_RIGHT)") &&
                chrome.contains("maxOf(bottomLeft, bottomRight)") &&
                chrome.contains("PLAYER_COLLAPSED_PROGRESS_FALLBACK_INSET: Dp = AppPlayerLayout.collapsedProgressFallbackInset") &&
                chrome.contains("Build.VERSION_CODES.S"),
        )
        val controls = source("ui/player/PlayerControls.kt")
        assertTrue(
            "常驻与展开的内缩差经现有 spring 展开分数驱动，不硬切",
            controls.contains("playerChromeProgressHorizontalInset(") &&
                controls.contains("expansion = expansion") &&
                controls.contains("rememberPlayerScreenCornerRadiusDp()"),
        )
    }

    @Test
    fun r1ContentBoxInsetsAreSymmetricAndMatchRules() {
        val portrait = resolvePlayerChromeInsets(
            orientation = PlayerChromeOrientation.Portrait,
            system = PlayerChromeSystemInsets(
                statusBarTop = 24.dp,
                displayCutoutTop = 0.dp,
                displayCutoutLeft = 0.dp,
                displayCutoutRight = 0.dp,
                navigationBarBottom = 24.dp,
            ),
        )
        assertEquals("竖屏左右边距 16dp", 16.dp, portrait.left)
        assertEquals(16.dp, portrait.right)
        val landscape = resolvePlayerChromeInsets(
            orientation = PlayerChromeOrientation.Landscape,
            system = PlayerChromeSystemInsets(
                statusBarTop = 24.dp,
                displayCutoutTop = 0.dp,
                displayCutoutLeft = 41.dp,
                displayCutoutRight = 0.dp,
                navigationBarBottom = 24.dp,
                navigationBarLeft = 20.dp,
                navigationBarRight = 20.dp,
            ),
        )
        assertEquals("横屏左右 = max(cutout 左右, 导航栏水平) + 16dp", 57.dp, landscape.left)
        assertEquals(landscape.left, landscape.right)
        val portraitMetrics = playerChromeMetrics(PlayerChromeOrientation.Portrait)
        assertEquals(16.dp, portraitMetrics.horizontalPadding)
    }

    @Test
    fun r3CollapsedSlotIsTwoDpAndFlushWithScreenBottom() {
        assertEquals(2.dp, AppComponentTokens.ProgressThinHeight)
        assertEquals(2.dp, AppComponentTokens.ProgressCollapsedSlotHeight)
        assertEquals(1.dp, seekBarTrackCenterY(0f))
        assertEquals(
            "常驻细条底边 = 槽位底边（贴屏底）",
            AppComponentTokens.ProgressCollapsedSlotHeight,
            seekBarTrackCenterY(0f) + AppComponentTokens.ProgressThinHeight / 2f,
        )
        assertEquals(AppPlayerLayout.seekBarCenterY, seekBarTrackCenterY(1f))
        val layers = source("ui/player/PlayerScreenControlLayers.kt")
        assertTrue(
            "底部导航栏 inset 随展开分数收放：收起态 0dp、展开态完整 inset",
            layers.contains("playerChromeExpansionPaddings(") &&
                layers.contains("bottom = insets.bottom") &&
                !layers.contains("padding(bottom = insets.bottom)"),
        )
        val bottomChrome = source("ui/player/PlayerBottomChrome.kt")
        assertTrue(
            "底部内边距按展开分数缩放，常驻收起态归零",
            bottomChrome.contains("val bottomPx = (bottom * fraction).roundToPx()"),
        )
    }

    @Test
    fun r3r4VideoProgressTokensAreNeutralGrayTrackWithAccentFillInBothStates() {
        val track = MediaOverlayTokens.ProgressTrack
        val buffered = MediaOverlayTokens.ProgressBufferedTrack
        val gray = 0x80 / 255f
        assertEquals("轨道必须为中性灰 #808080", gray, track.red, 0.0005f)
        assertEquals(gray, track.green, 0.0005f)
        assertEquals(gray, track.blue, 0.0005f)
        assertEquals("轨道必须为 60% 不透明度", 0.60f, track.alpha, 0.0005f)
        assertEquals(gray, buffered.red, 0.0005f)
        assertEquals(gray, buffered.green, 0.0005f)
        assertEquals(gray, buffered.blue, 0.0005f)
        assertTrue("缓冲段透明度高于未播轨道", buffered.alpha > track.alpha)
        val seekBar = source("ui/components/PlayerSeekBar.kt")
        assertTrue(
            "视频进度条展开与常驻共用同一轨道、缓冲与 accent 填充（无分态颜色分支）",
            seekBar.contains("val trackColor = if (darkBackground) MediaOverlayTokens.ProgressTrack else palette.surfaceSunken") &&
                seekBar.contains("val bufferedColor = if (darkBackground) MediaOverlayTokens.ProgressBufferedTrack else palette.borderControl") &&
                seekBar.contains("val activeColor = palette.accent") &&
                !seekBar.contains("collapsedTrackColor") &&
                !seekBar.contains("collapsedBufferedColor") &&
                !seekBar.contains("ProgressCollapsedTrack") &&
                !seekBar.contains("ScrubFill"),
        )
    }

    @Test
    fun r3r4PersistentBarHasNoBackingOutlineOrEndpointMarkers() {
        val seekBar = source("ui/components/PlayerSeekBar.kt")
        assertFalse(
            "常驻进度条不得再绘制深色衬底、描边或端帽圆点",
            seekBar.contains("ProgressCollapsedBacking") ||
                seekBar.contains("ProgressCollapsedOutlineWidth") ||
                seekBar.contains("collapsedEndpointMarkers") ||
                seekBar.contains("SeekBarEndpointMarkerRadius") ||
                seekBar.contains("backingColor") ||
                seekBar.contains("outlineColor") ||
                seekBar.contains("markerColor"),
        )
        val color = source("ui/theme/Color.kt")
        assertFalse(
            "旧衬底与旧白色进度 token 不得保留",
            color.contains("ProgressCollapsedBacking") ||
                color.contains("ProgressCollapsedTrack") ||
                color.contains("ProgressCollapsedBuffered") ||
                color.contains("ScrubTrack") ||
                color.contains("ScrubBufferedTrack") ||
                color.contains("ScrubFill"),
        )
        val tokens = source("ui/theme/ComponentTokens.kt")
        assertFalse("常驻描边宽度 token 必须删除", tokens.contains("ProgressCollapsedOutlineWidth"))
    }

    @Test
    fun r2PersistentTitleLayerIsRemovedAndTitleFadesWithControls() {
        assertFalse(
            "常驻标题排版文件必须随行为一并删除",
            File(mainJavaDir, "com/liyifan/oneframe/ui/player/PlayerPersistentChrome.kt").exists(),
        )
        val overlays = source("ui/player/PlayerOverlays.kt")
        assertTrue(
            "顶栏仅在 controlsVisible 时显示，收起后不保留标题或路径",
            overlays.contains("val topBarVisible = listOf(isInPip, isLocked, hasPlaybackError, isEnded).none { it } &&") &&
                overlays.contains("controlsVisible") &&
                !overlays.contains("LocalPlayerPersistentTitle") &&
                !overlays.contains("persistentTitle") &&
                !overlays.contains("titleExpansionFraction"),
        )
        val topBar = source("ui/player/PlayerTopBarControls.kt")
        assertTrue(
            "标题块固定在 A1 下方 8dp，不做上移或缩小动画",
            !topBar.contains(".offset {") &&
                !topBar.contains("collapseDistancePx") &&
                !topBar.contains("LocalPlayerTitleTypography") &&
                !topBar.contains("resolveAnimatedPlayerTitleTypography") &&
                topBar.contains(".padding(top = metrics.rowGap)") &&
                topBar.contains("style = AppTextStyles.heading") &&
                topBar.contains("style = AppTextStyles.caption"),
        )
        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertFalse("播放页不再下发常驻标题开关", layout.contains("persistentTitle") || layout.contains("LocalPlayerPersistentTitle"))
        val chromeLayout = source("ui/player/PlayerChromeLayout.kt")
        assertFalse(
            "三段式布局不再导出常驻标题状态",
            chromeLayout.contains("LocalPlayerPersistentTitle") || chromeLayout.contains("titleExpansionFraction"),
        )
    }

    @Test
    fun r2PersistentTitleSettingAndStringsAreRemoved() {
        val sheet = source("ui/player/PlayerSettingsSheet.kt")
        assertFalse(
            "播放设置不再提供常驻显示标题与路径开关",
            sheet.contains("onPersistentTitleChange") ||
                sheet.contains("persistentPlayerTitle") ||
                sheet.contains("player_settings_persistent_title_title"),
        )
        val settingsModel = source("domain/AppSettings.kt")
        assertFalse(
            "设置模型与旧持久化键不再包含常驻标题",
            settingsModel.contains("persistentPlayerTitle") ||
                settingsModel.contains("persistent_player_title") ||
                settingsModel.contains("PersistentPlayerTitle"),
        )
        val zh = File(mainJavaDir, "../res/values/strings_player.xml").readText(Charsets.UTF_8)
        val en = File(mainJavaDir, "../res/values-en/strings_player.xml").readText(Charsets.UTF_8)
        assertFalse("中文字符串移除常驻标题文案", zh.contains("player_settings_persistent_title_"))
        assertFalse("英文字符串移除常驻标题文案", en.contains("player_settings_persistent_title_"))
        assertTrue("常驻进度条开关保留", zh.contains("name=\"player_settings_persistent_progress_title\""))
    }

    @Test
    fun r5UtilityButtonsActiveStateIsColorOnlyWithoutBlocksOrBorders() {
        val controls = source("ui/player/PlayerControls.kt")
        assertFalse(
            "工具按钮激活态不得再画实心底块或描边",
            controls.contains("playerUtilityActiveFrame") ||
                controls.contains("accentSoft") ||
                controls.contains(".border(") ||
                controls.contains("background("),
        )
        assertTrue(
            "倍速、定时、音量、锁定的激活态只把图标或文字染成 accent",
            controls.contains("val resolvedTint = if (params.active) appDesignPalette.accent else params.tint") &&
                controls.contains("activeTint = appDesignPalette.accent") &&
                controls.contains("tint = if (controlsLocked) accentToken else MediaOverlayTokens.overlayText") &&
                controls.contains("showIcon = !active") &&
                controls.contains("showLabel = active") &&
                !controls.contains("active = params.active"),
        )
        val lock = source("ui/player/PlayerLockOverlay.kt")
        assertFalse(
            "锁定入口不再向图标按钮传 active 底色态",
            lock.contains("active: Boolean = false") || lock.contains("active = active"),
        )
        val bottomChrome = source("ui/player/PlayerBottomChrome.kt")
        assertTrue(
            "工具行固定 48dp 等宽槽位（倍速文字宽度不随数值跳宽）",
            bottomChrome.contains("val slotPx = PLAYER_TOOL_SLOT_WIDTH.roundToPx()") &&
                bottomChrome.contains("Constraints.fixed(slotPx, slotPx)"),
        )
        assertEquals(48.dp, PLAYER_TOOL_SLOT_WIDTH)
    }

    @Test
    fun r6r8PortraitTransportAlignmentIsCenteredAndTimeToolsStayPinned() {
        assertEquals(PlayerChromeEdge.Center, PLAYER_PORTRAIT_TRANSPORT_EDGE)
        assertEquals(PlayerChromeEdge.Start, PLAYER_PORTRAIT_TIME_EDGE)
        assertEquals(PlayerChromeEdge.End, PLAYER_PORTRAIT_TOOL_EDGE)
        val bottomChrome = source("ui/player/PlayerBottomChrome.kt")
        assertTrue(
            "竖屏传输组按可翻转常量在 Start/Center/End 间切换，当前 Center 居中",
            bottomChrome.contains("PLAYER_PORTRAIT_TRANSPORT_EDGE") &&
                bottomChrome.contains("PlayerChromeEdge.Center -> Alignment.Center") &&
                bottomChrome.contains("PlayerChromeEdge.Start -> Alignment.CenterStart") &&
                bottomChrome.contains("PlayerChromeEdge.End -> Alignment.CenterEnd") &&
                bottomChrome.contains("padding(horizontal = horizontalPadding)"),
        )
        assertTrue(
            "竖屏时间恒靠左对齐内容盒，不随传输组居中漂移",
            bottomChrome.contains("PLAYER_PORTRAIT_TIME_EDGE") &&
                bottomChrome.contains("PlayerChromeEdge.Start -> Alignment.Start") &&
                !bottomChrome.contains("PLAYER_PORTRAIT_TRANSPORT_EDGE == PlayerChromeEdge.Start"),
        )
        val layers = source("ui/player/PlayerScreenControlLayers.kt")
        assertTrue(
            "横屏传输组仍居中于画面层",
            layers.contains("Modifier.align(Alignment.Center).then(controlsGestureModifier)"),
        )
    }
}
