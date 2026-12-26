/*
[INPUT]: 依赖 JUnit 4、java.io.File、test/testing.KotlinSourceScanner、主源码 ui.player 纯规则 SubtitleSafeAreaPolicy、resolveTabletopCenterControlsPlacement、resolveTabletopAudioContentBudget、tabletopLyricsMinViewportHeightDp；读取 ui/player/PlayerScreenLayout.kt、PlayerAudioLayout.kt 与中英 strings_player.xml
[OUTPUT]: 导出 PlayerRound25StructureTest（tabletop 字幕安全区排除下区底栏、tabletop 中心控制组按实测底栏高度夹取、紧凑主播放键仅在底栏与净距上方可容纳时显示否则隐藏、tabletop 音频上区按字体倍率预算并仅歌词块以 weight(1f) 实测剩余高度滚动及整块上区滚动兜底、AppIcons.VolumeX 静音图标与 HUD 静音文案接线，以及中英静音 HUD 文案资源门禁）
[POS]: test/ui/player 的第二十五轮验收结构门禁与纯规则。锁定折叠屏分区字幕/控制组布局、下区过矮隐藏紧凑控制组、大字号音频上区仅歌词滚动不遮挡手势层与静音图标/文案一致性。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlayerRound25StructureTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun source(relativePath: String): String {
        if (relativePath == "ui/player/PlayerScreenLayout.kt") {
            return KotlinSourceScanner.playerScreenLayoutSource(mainJavaDir)
        }
        val file = File(mainJavaDir, "com/liyifan/oneframe/$relativePath")
        assertTrue("找不到源码：$relativePath", file.isFile)
        return KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
    }

    private fun sourceWithStrings(relativePath: String): String {
        val file = File(mainJavaDir, "com/liyifan/oneframe/$relativePath")
        assertTrue("找不到源码：$relativePath", file.isFile)
        return KotlinSourceScanner.stripComments(file.readText(Charsets.UTF_8))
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
    fun tabletopSubtitleSafeAreaExcludesBottomControlsInLowerPane() {
        val hiddenBase = SubtitleSafeAreaPolicy.bottomPaddingFraction(
            positionFraction = 0.08f,
            controlsVisible = false,
            sheetVisible = false,
            controlsHeightFraction = 0f,
            resizeMode = 0,
            videoAspectRatio = 16f / 9f,
            viewAspectRatio = 16f / 9f,
        )
        assertEquals(0.08f, hiddenBase, 0.0001f)
        val tabletopWithControls = SubtitleSafeAreaPolicy.bottomPaddingFraction(
            positionFraction = 0.08f,
            controlsVisible = true,
            sheetVisible = false,
            controlsHeightFraction = 0.5f,
            resizeMode = 0,
            videoAspectRatio = 16f / 9f,
            viewAspectRatio = 16f / 9f,
            controlsOverlapVideo = false,
        )
        assertEquals(
            "tabletop 控制层显示与隐藏时字幕底部安全区一致，不因下方分区底栏放大",
            hiddenBase,
            tabletopWithControls,
            0.0001f,
        )
        val overlapping = SubtitleSafeAreaPolicy.bottomPaddingFraction(
            positionFraction = 0.08f,
            controlsVisible = true,
            sheetVisible = false,
            controlsHeightFraction = 0.5f,
            resizeMode = 0,
            videoAspectRatio = 16f / 9f,
            viewAspectRatio = 16f / 9f,
        )
        assertTrue("非 tabletop 仍按实测底栏高度抬高字幕安全区", overlapping > tabletopWithControls)
        val tabletopSheet = SubtitleSafeAreaPolicy.bottomPaddingFraction(
            positionFraction = 0.08f,
            controlsVisible = true,
            sheetVisible = true,
            controlsHeightFraction = 0.5f,
            resizeMode = 0,
            videoAspectRatio = 16f / 9f,
            viewAspectRatio = 16f / 9f,
            controlsOverlapVideo = false,
        )
        assertEquals(
            "tabletop 弹层可见时不得使用下方分区底栏高度，只保留默认弹层避让",
            0.08f + 0.16f,
            tabletopSheet,
            0.0001f,
        )

        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "tabletop 视频表面必须向字幕安全区传递控制栏不遮挡顶区",
            layout.contains("controlsOverlapVideo = topPaneHeight == null") &&
                layout.contains("controlsOverlapVideo: Boolean = true") &&
                layout.contains("this.controlsOverlapVideo = controlsOverlapVideo") &&
                layout.contains("controlsOverlapVideo = controlsOverlapVideo,"),
        )
    }

    @Test
    fun tabletopCenterControlsPlacementReservesMeasuredBarHeightAndFallsBackToCompactPrimary() {
        val tall = resolveTabletopCenterControlsPlacement(
            bottomPaneHeightDp = 500f,
            measuredBottomBarHeightDp = 240f,
            fallbackBottomBarHeightDp = 148f,
            controlsHeightDp = 72f,
            minGapDp = 8f,
        )
        assertTrue("高下区中心控制组可见", tall.visible)
        assertEquals("实测底栏 + 净距优先于固定预留", 248f, tall.bottomPaddingDp, 0.0001f)
        assertTrue(tall.bottomPaddingDp >= 240f + 8f)
        assertTrue(tall.bottomPaddingDp + 72f + 8f <= 500f)

        val fallback = resolveTabletopCenterControlsPlacement(
            bottomPaneHeightDp = 500f,
            measuredBottomBarHeightDp = 80f,
            fallbackBottomBarHeightDp = 148f,
            controlsHeightDp = 72f,
            minGapDp = 8f,
        )
        assertTrue(fallback.visible)
        assertEquals(148f, fallback.bottomPaddingDp, 0.0001f)
        val unmeasured = resolveTabletopCenterControlsPlacement(
            bottomPaneHeightDp = 500f,
            measuredBottomBarHeightDp = null,
            fallbackBottomBarHeightDp = 148f,
            controlsHeightDp = 72f,
            minGapDp = 8f,
        )
        assertTrue(unmeasured.visible)
        assertEquals(148f, unmeasured.bottomPaddingDp, 0.0001f)

        val clamped = resolveTabletopCenterControlsPlacement(
            bottomPaneHeightDp = 200f,
            measuredBottomBarHeightDp = 100f,
            fallbackBottomBarHeightDp = 148f,
            controlsHeightDp = 72f,
            minGapDp = 8f,
        )
        assertTrue("尚可容纳时保留上下净距", clamped.visible)
        assertEquals(120f, clamped.bottomPaddingDp, 0.0001f)
        assertTrue(clamped.bottomPaddingDp >= 100f + 8f)
        assertEquals(200f, clamped.bottomPaddingDp + 72f + 8f, 0.0001f)

        val hiddenByTallBar = resolveTabletopCenterControlsPlacement(
            bottomPaneHeightDp = 300f,
            measuredBottomBarHeightDp = 240f,
            fallbackBottomBarHeightDp = 148f,
            controlsHeightDp = 72f,
            minGapDp = 8f,
        )
        assertTrue("底栏增高后下区过矮仍保留紧凑主播放键，不整组隐藏", hiddenByTallBar.visible)
        assertTrue("空间不足时切换紧凑主播放键模式", hiddenByTallBar.compact)
        assertEquals("紧凑主播放键仍放在底栏与净距之上", 248f, hiddenByTallBar.bottomPaddingDp, 0.0001f)
        assertTrue(hiddenByTallBar.bottomPaddingDp >= 240f + 8f)
        assertTrue(hiddenByTallBar.bottomPaddingDp + 48f <= 300f)

        val compactShortPane = resolveTabletopCenterControlsPlacement(
            bottomPaneHeightDp = 120f,
            measuredBottomBarHeightDp = 80f,
            fallbackBottomBarHeightDp = 148f,
            controlsHeightDp = 72f,
            minGapDp = 8f,
            compactControlsHeightDp = 48f,
        )
        assertFalse("下区高度不足底栏 + 净距 + 48dp 时隐藏中心控制组避免与底栏重叠", compactShortPane.visible)
        assertFalse(compactShortPane.compact)
        assertEquals(0f, compactShortPane.bottomPaddingDp, 0.0001f)

        val compactExactFit = resolveTabletopCenterControlsPlacement(
            bottomPaneHeightDp = 136f,
            measuredBottomBarHeightDp = 80f,
            fallbackBottomBarHeightDp = 148f,
            controlsHeightDp = 72f,
            minGapDp = 8f,
            compactControlsHeightDp = 48f,
        )
        assertTrue("下区高度恰为底栏 + 净距 + 48dp 时保留紧凑主播放键", compactExactFit.visible && compactExactFit.compact)
        assertEquals(88f, compactExactFit.bottomPaddingDp, 0.0001f)
        assertTrue(compactExactFit.bottomPaddingDp >= 80f + 8f)
        assertTrue(compactExactFit.bottomPaddingDp + 48f <= 136f)

        val compactShortPaneDefault = resolveTabletopCenterControlsPlacement(
            bottomPaneHeightDp = 120f,
            measuredBottomBarHeightDp = 80f,
            fallbackBottomBarHeightDp = 148f,
            controlsHeightDp = 72f,
            minGapDp = 8f,
        )
        assertFalse(compactShortPaneDefault.visible)
        assertEquals(0f, compactShortPaneDefault.bottomPaddingDp, 0.0001f)

        val noLowerPane = resolveTabletopCenterControlsPlacement(
            bottomPaneHeightDp = 0f,
            measuredBottomBarHeightDp = 80f,
            fallbackBottomBarHeightDp = 148f,
            controlsHeightDp = 72f,
            minGapDp = 8f,
        )
        assertFalse("下区高度非法为 0 时无可放置区域", noLowerPane.visible)

        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "布局必须经纯规则将实测底栏高度与紧凑主播放键高度纳入 tabletop 中心控制组夹取",
            layout.contains("val tabletopControlsPlacement: (Float) -> TabletopCenterControlsPlacement") &&
                layout.contains("resolveTabletopCenterControlsPlacement(") &&
                layout.contains("bottomPaneHeightDp = foldPosture.bottomPaneHeight.value") &&
                layout.contains("measuredBottomBarHeightDp = measuredBottomBarHeightDp") &&
                layout.contains("AppPlayerLayout.primaryButtonSize.value") &&
                layout.contains("compactControlsHeightDp = AppPlayerLayout.compactCenterPrimaryButtonSize.value") &&
                layout.contains("visible = centerControlsVisible && tabletopCenterControlsFit") &&
                layout.contains("tabletopCenterControlsFit =") &&
                layout.contains("var tabletopCenterControlsCompact by remember") &&
                layout.contains("tabletopCenterControlsCompact =") &&
                layout.contains("primaryOnly = foldPosture.isTabletop && tabletopCenterControlsCompact"),
        )
        val offsetIndex = layout.indexOf(".offset {")
        val placementIndex = layout.indexOf("tabletopControlsPlacement(measuredBottomBarHeightDp).bottomPaddingDp")
        assertTrue(
            "下区偏移必须仍在 offset lambda 布局期读取实测高度",
            offsetIndex >= 0 && placementIndex > offsetIndex,
        )
    }

    @Test
    fun tabletopAudioBudgetUsesActualTitleDirectoryAndLyricsHeights() {
        val tall = resolveTabletopAudioContentBudget(
            artworkSizeDp = 196,
            fontScale = 1f,
            availableHeightDp = 600f,
            hasLyrics = true,
            hasDirectory = true,
        )
        assertEquals(196, tall.artworkSizeDp)
        assertEquals(2, tall.lyricsMaxLines)
        assertFalse(tall.needsScroll)

        val largeFontSmallPane = resolveTabletopAudioContentBudget(
            artworkSizeDp = 196,
            fontScale = 1.4f,
            availableHeightDp = 350f,
            hasLyrics = true,
            hasDirectory = true,
        )
        assertEquals("大字号下优先把歌词从两行降为一行", 1, largeFontSmallPane.lyricsMaxLines)
        assertTrue(largeFontSmallPane.artworkSizeDp in 72..140)
        assertFalse("1.4× 字号在常规上区不触发滚动", largeFontSmallPane.needsScroll)

        val doubleFont = resolveTabletopAudioContentBudget(
            artworkSizeDp = 196,
            fontScale = 2.0f,
            availableHeightDp = 400f,
            hasLyrics = true,
            hasDirectory = true,
        )
        assertEquals(1, doubleFont.lyricsMaxLines)
        assertTrue(doubleFont.artworkSizeDp in 72..98)
        assertFalse(doubleFont.needsScroll)

        val overflow = resolveTabletopAudioContentBudget(
            artworkSizeDp = 196,
            fontScale = 2.0f,
            availableHeightDp = 280f,
            hasLyrics = true,
            hasDirectory = true,
        )
        assertEquals("仍保留当前歌词一行", 1, overflow.lyricsMaxLines)
        assertEquals(72, overflow.artworkSizeDp)
        assertEquals("放不下时先把标题从两行收缩为一行", 1, overflow.titleMaxLines)
        assertTrue("预算仍不足时交由歌词块按实测剩余高度滚动兜底", overflow.needsScroll)
        assertFalse("歌词块仍能容纳一行当前歌词时不退回整块上区滚动", overflow.scrollWholeContent)
        assertEquals(
            "预算不足时把扣除固定封面/单行标题/目录/间距后的剩余高度留给歌词视口",
            72f,
            overflow.lyricsViewportHeightDp,
            0.001f,
        )
        assertTrue(
            "歌词滚动视口至少容纳一行当前歌词",
            overflow.lyricsViewportHeightDp >= tabletopLyricsMinViewportHeightDp(2.0f),
        )
        assertTrue("空间充足时不启用歌词滚动视口", tall.lyricsViewportHeightDp == 0f)

        val noLyrics = resolveTabletopAudioContentBudget(
            artworkSizeDp = 196,
            fontScale = 1.4f,
            availableHeightDp = 350f,
            hasLyrics = false,
            hasDirectory = true,
        )
        assertEquals(0, noLyrics.lyricsMaxLines)
        assertFalse(noLyrics.needsScroll)
        assertTrue("无歌词时不启用歌词滚动视口", noLyrics.lyricsViewportHeightDp == 0f)

        val noDirectory = resolveTabletopAudioContentBudget(
            artworkSizeDp = 196,
            fontScale = 1.4f,
            availableHeightDp = 350f,
            hasLyrics = true,
            hasDirectory = false,
        )
        assertTrue("无目录行时预算释放给封面与歌词", noDirectory.artworkSizeDp >= largeFontSmallPane.artworkSizeDp)

        val invalidHeight = resolveTabletopAudioContentBudget(
            artworkSizeDp = 196,
            fontScale = 1f,
            availableHeightDp = 0f,
            hasLyrics = true,
            hasDirectory = true,
        )
        assertEquals(196, invalidHeight.artworkSizeDp)
        assertEquals(2, invalidHeight.lyricsMaxLines)
        assertFalse(invalidHeight.needsScroll)

        val layout = source("ui/player/PlayerAudioLayout.kt")
        val tabletop = layout.substringAfter("private fun TabletopAudioLayout")
            .substringBefore("private fun PortraitAudioLayout")
        assertTrue(
            "tabletop 音频上区必须按两行标题、目录行与两段歌词实际高度预算",
            tabletop.contains("resolveTabletopAudioContentBudget(") &&
                tabletop.contains("hasDirectory = playerPathText(item, folderName).isNotEmpty()") &&
                !tabletop.contains("resolvePortraitAudioContentBudget("),
        )
        assertTrue(
            "预算不足时仅歌词块以实测剩余高度（weight）垂直滚动、封面与标题保持固定不拦截播放手势，仍不足时整块上区滚动",
            tabletop.contains("verticalScroll(lyricsScrollState)") &&
                tabletop.contains(".weight(1f)") &&
                tabletop.contains("contentBudget.needsScroll") &&
                tabletop.contains("contentBudget.scrollWholeContent") &&
                tabletop.contains("verticalScroll(wholeScrollState)") &&
                tabletop.contains("titleMaxLines = contentBudget.titleMaxLines") &&
                tabletop.contains("contentBudget.lyricsMaxLines > 0") &&
                tabletop.contains("maxLines = contentBudget.lyricsMaxLines") &&
                !tabletop.contains("heightIn(max = contentBudget.lyricsViewportHeightDp.dp)") &&
                !tabletop.contains("verticalScroll(scrollState)") &&
                !tabletop.contains("heightIn(min = maxHeight)") &&
                Regex("""Column\(\s*modifier = Modifier\.fillMaxSize\(\)""").containsMatchIn(tabletop),
        )
        val portrait = layout.substringAfter("private fun PortraitAudioLayout")
            .substringBefore("private fun AudioArtwork")
        assertTrue(
            "非折叠与非半折音频路径保持原样",
            portrait.contains("resolvePortraitAudioContentBudget(") &&
                !portrait.contains("verticalScroll") &&
                !portrait.contains("resolveTabletopAudioContentBudget("),
        )
        val audioAdapter = layout.substringAfter("fun AudioPlayerLayout")
            .substringBefore("private fun TabletopAudioLayout")
        assertTrue(
            "横屏音频路径继续使用既有横屏预算",
            audioAdapter.contains("resolveLandscapeAudioContentBudget("),
        )
    }

    @Test
    fun volumeX_mute_icon_uses_lucide_style_and_muted_huds_switch_to_it() {
        val icons = sourceWithStrings("ui/theme/AppIcons.kt")
        assertTrue(
            "AppIcons 必须提供 Lucide VolumeX 描边静音图标（与 VolumeUp 同扬声器轮廓 + 叉号）",
            icons.contains("val VolumeX: ImageVector by lazy { lucide(\"VolumeX\"") &&
                icons.contains("M22 9l-6 6") &&
                icons.contains("M16 9l6 6") &&
                icons.contains("M11 4.702a.705.705 0 0 0-1.203-.498L6.413 7.587"),
        )
        assertVolumeXLucideStrokeBuilder(icons)
        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "键盘静音与音量归零 HUD 使用 VolumeX，未静音仍用 VolumeUp",
            layout.contains("val muted = target <= 0f") &&
                layout.contains("if (muted) AppIcons.VolumeX else AppIcons.VolumeUp"),
        )
        val gesture = source("ui/player/PlayerGestureHost.kt")
        assertTrue(
            "音量手势 HUD 音量归零时同样切换 VolumeX 与静音文案",
            gesture.contains("val muted = ui.volumeLevel <= 0f") &&
                gesture.contains("val muted = newLevel <= 0f") &&
                gesture.contains("if (muted) AppIcons.VolumeX else AppIcons.VolumeUp") &&
                gesture.contains("R.string.player_hud_muted"),
        )
        val actions = source("ui/player/PlayerScreenActions.kt")
        assertTrue(
            "音量变更 HUD 归零时显示静音图标与静音文案",
            actions.contains("val muted = level <= 0f") &&
                actions.contains("if (muted) AppIcons.VolumeX else AppIcons.VolumeUp") &&
                actions.contains("R.string.player_hud_muted"),
        )
    }

    @Test
    fun mutedHudLabelExistsInBothLocales() {
        val resDir = resolveResDir()
        val zh = File(resDir, "values/strings_player.xml").readText(Charsets.UTF_8)
        val en = File(resDir, "values-en/strings_player.xml").readText(Charsets.UTF_8)
        assertTrue("中文静音 HUD 文案资源缺失", zh.contains("name=\"player_hud_muted\""))
        assertTrue("英文静音 HUD 文案资源缺失", en.contains("name=\"player_hud_muted\""))
    }

    private fun assertVolumeXLucideStrokeBuilder(icons: String) {
        assertTrue(
            "VolumeX 复用统一 24dp/1.5dp 圆角描边构造器",
            icons.contains("defaultWidth = 24.dp") &&
                icons.contains("defaultHeight = 24.dp") &&
                icons.contains("internal const val APP_ICON_STROKE_WIDTH: Float = 1.5f") &&
                icons.contains("strokeLineWidth = APP_ICON_STROKE_WIDTH") &&
                icons.contains("StrokeCap.Round") &&
                icons.contains("StrokeJoin.Round"),
        )
    }
}
