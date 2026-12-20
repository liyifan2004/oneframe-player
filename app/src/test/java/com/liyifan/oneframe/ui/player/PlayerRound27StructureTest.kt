/*
[INPUT]: 依赖 JUnit 4、java.io.File、test/testing.KotlinSourceScanner、主源码 ui.player 纯规则 resolveTabletopCenterControlsPlacement、resolveTabletopAudioContentBudget、tabletopLyricsMinViewportHeightDp；读取 ui/player/PlayerAudioLayout.kt、PlayerScreenLayout.kt、PlayerGestureHost.kt、PlayerScreenActions.kt、docs/design-system.md 与中英 strings_player.xml
[OUTPUT]: 导出 PlayerRound27StructureTest（tabletop 紧凑主播放键不与底栏重叠且过矮隐藏、音频 tabletop 复用同一 placement/compact 判定并传 primaryOnly、tabletop 音频歌词视口下限与 weight 实测剩余高度滚动及整块上区滚动兜底、静音 HUD 文案与 VolumeX 一致性、键盘播停 HUD 与设计规范 v3.1 音量 HUD 图标/HUD 通道/触觉/手势语法条款同步，共 4 个用例）
[POS]: test/ui/player 的第二十七轮验收结构门禁与纯规则。锁定半折态歌词视口、紧凑主播放键、静音 HUD 文案与文档同构，防止大字号裁切、底栏重叠与静音文案不一致回归。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlayerRound27StructureTest {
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

    private fun resolveResDir(): File {
        val candidates = listOf(
            File(workingDir, "src/main/res"),
            File(workingDir, "app/src/main/res"),
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: throw AssertionError("找不到 res 目录：${workingDir.absolutePath}")
    }

    private fun versionKey(version: String): Int {
        val parts = version.split(".")
        return parts[0].toInt() * 1000 + parts[1].toInt()
    }

    private fun designSystemDoc(): String {
        val candidates = buildList {
            add(File(workingDir, "docs/design-system.md"))
            var cursor: File? = workingDir
            while (cursor != null) {
                add(File(cursor, "docs/design-system.md"))
                cursor = cursor.parentFile
            }
        }
        return candidates.first { it.isFile }.readText(Charsets.UTF_8)
    }

    @Test
    fun compactPlacementHidesInsteadOfOverlappingBottomBarAndAudioTabletopReusesIt() {
        val compactExact = resolveTabletopCenterControlsPlacement(
            bottomPaneHeightDp = 136f,
            measuredBottomBarHeightDp = 80f,
            fallbackBottomBarHeightDp = 148f,
            controlsHeightDp = 72f,
            minGapDp = 8f,
            compactControlsHeightDp = 48f,
        )
        assertTrue(compactExact.visible && compactExact.compact)
        assertEquals(88f, compactExact.bottomPaddingDp, 0.0001f)
        assertTrue("紧凑主播放键必须位于底栏与净距上方", compactExact.bottomPaddingDp >= 80f + 8f)
        assertTrue("紧凑主播放键不得越出下区", compactExact.bottomPaddingDp + 48f <= 136f)

        val tooShort = resolveTabletopCenterControlsPlacement(
            bottomPaneHeightDp = 135f,
            measuredBottomBarHeightDp = 80f,
            fallbackBottomBarHeightDp = 148f,
            controlsHeightDp = 72f,
            minGapDp = 8f,
            compactControlsHeightDp = 48f,
        )
        assertFalse("下区高度低于底栏 + 净距 + 48dp 时隐藏中心控制组", tooShort.visible)
        assertFalse(tooShort.compact)
        assertEquals(0f, tooShort.bottomPaddingDp, 0.0001f)

        val noOverlapShortPane = resolveTabletopCenterControlsPlacement(
            bottomPaneHeightDp = 120f,
            measuredBottomBarHeightDp = 80f,
            fallbackBottomBarHeightDp = 148f,
            controlsHeightDp = 72f,
            minGapDp = 8f,
        )
        assertFalse("120dp 下区、80dp 底栏时不得返回与底栏重叠的紧凑按钮", noOverlapShortPane.visible)

        val unmeasuredCompact = resolveTabletopCenterControlsPlacement(
            bottomPaneHeightDp = 204f,
            measuredBottomBarHeightDp = null,
            fallbackBottomBarHeightDp = 148f,
            controlsHeightDp = 72f,
            minGapDp = 8f,
            compactControlsHeightDp = 48f,
        )
        assertTrue(unmeasuredCompact.visible && unmeasuredCompact.compact)
        assertEquals(156f, unmeasuredCompact.bottomPaddingDp, 0.0001f)
        assertTrue(unmeasuredCompact.bottomPaddingDp + 48f <= 204f)

        val audio = source("ui/player/PlayerAudioLayout.kt")
        val tabletop = audio.substringAfter("private fun TabletopAudioLayout")
            .substringBefore("private fun PortraitAudioLayout")
        assertTrue(
            "音频 tabletop 必须接收与视频页共享的 placement lambda 并测量底栏高度",
            audio.contains("tabletopControlsPlacement: (Float) -> TabletopCenterControlsPlacement") &&
                tabletop.contains("var bottomBarHeightPx by remember { mutableIntStateOf(0) }") &&
                tabletop.contains("tabletopControlsPlacement(measuredBottomBarHeightDp)") &&
                tabletop.contains("onSizeChanged { size -> bottomBarHeightPx = size.height }") &&
                tabletop.contains("bottomControls()"),
        )
        assertTrue(
            "音频 tabletop 按 placement.visible 与 compact 传入 primaryOnly 紧凑主播放键",
            tabletop.contains("if (controlsPlacement.visible)") &&
                tabletop.contains("centerControls(controlsPlacement.compact)") &&
                tabletop.contains("centerControls: @Composable (primaryOnly: Boolean) -> Unit"),
        )
        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "PlayerScreenLayout 必须把同一 placement 与 primaryOnly 传给音频页",
            layout.contains("val centerControlsContent: @Composable (Color, Color, Boolean) -> Unit") &&
                layout.contains("primaryOnly = primaryOnly") &&
                layout.contains("tabletopControlsPlacement = tabletopControlsPlacement") &&
                layout.contains("centerControls = { primaryOnly ->") &&
                layout.contains("centerControlsContent(appColors.surfaceElevated, appColors.textPrimary, primaryOnly)"),
        )
    }

    @Test
    fun tabletopAudioBudgetMeasuresRemainingViewportAndFallsBackToWholeUpperScroll() {
        assertEquals(44f, tabletopLyricsMinViewportHeightDp(2f), 0.0001f)
        assertEquals(22f, tabletopLyricsMinViewportHeightDp(0f), 0.0001f)
        assertEquals(22f, tabletopLyricsMinViewportHeightDp(Float.NaN), 0.0001f)

        val lyricsScrollable = resolveTabletopAudioContentBudget(
            artworkSizeDp = 196,
            fontScale = 1.4f,
            availableHeightDp = 230f,
            hasLyrics = true,
            hasDirectory = true,
        )
        assertEquals("先收缩封面与标题行数后再把剩余高度交给歌词滚动", 1, lyricsScrollable.titleMaxLines)
        assertEquals(1, lyricsScrollable.lyricsMaxLines)
        assertEquals(72, lyricsScrollable.artworkSizeDp)
        assertTrue(lyricsScrollable.needsScroll)
        assertFalse(lyricsScrollable.scrollWholeContent)
        assertTrue(
            "歌词滚动视口必须至少容纳一行当前歌词",
            lyricsScrollable.lyricsViewportHeightDp >= tabletopLyricsMinViewportHeightDp(1.4f),
        )
        assertEquals(38.8f, lyricsScrollable.lyricsViewportHeightDp, 0.001f)

        val tinyPane = resolveTabletopAudioContentBudget(
            artworkSizeDp = 196,
            fontScale = 2.0f,
            availableHeightDp = 100f,
            hasLyrics = true,
            hasDirectory = true,
        )
        assertEquals("连最小封面与一行歌词都放不下时退回整块上区滚动", 72, tinyPane.artworkSizeDp)
        assertEquals(1, tinyPane.titleMaxLines)
        assertEquals(1, tinyPane.lyricsMaxLines)
        assertTrue(tinyPane.scrollWholeContent)
        assertFalse(tinyPane.needsScroll)
        assertEquals(0f, tinyPane.lyricsViewportHeightDp, 0.0001f)

        val tinyNoLyrics = resolveTabletopAudioContentBudget(
            artworkSizeDp = 196,
            fontScale = 2.0f,
            availableHeightDp = 100f,
            hasLyrics = false,
            hasDirectory = true,
        )
        assertTrue(tinyNoLyrics.scrollWholeContent)
        assertEquals(0, tinyNoLyrics.lyricsMaxLines)
        assertEquals(1, tinyNoLyrics.titleMaxLines)

        val audio = source("ui/player/PlayerAudioLayout.kt")
        val tabletop = audio.substringAfter("private fun TabletopAudioLayout")
            .substringBefore("private fun PortraitAudioLayout")
        val lyricsWeightIndex = tabletop.indexOf(".weight(1f)")
        val lyricsScrollIndex = tabletop.indexOf("verticalScroll(lyricsScrollState)")
        assertTrue(
            "歌词区必须按实测剩余高度（weight）布局并仅对歌词块启用滚动",
            lyricsWeightIndex > 0 &&
                lyricsScrollIndex > lyricsWeightIndex &&
                tabletop.contains("contentBudget.needsScroll") &&
                tabletop.contains("contentBudget.scrollWholeContent") &&
                tabletop.contains("verticalScroll(wholeScrollState)"),
        )
        assertTrue(
            "绝不向 verticalScroll 传入 0dp 高度上限或使用 heightIn(max = 视口高度)",
            !tabletop.contains("heightIn(max = contentBudget.lyricsViewportHeightDp") &&
                !tabletop.contains("heightIn(max = 0.dp") &&
                !tabletop.contains("heightIn(min = maxHeight)"),
        )
        assertTrue(
            "放不下时先收缩标题行数并传给 AudioArtwork",
            tabletop.contains("titleMaxLines = contentBudget.titleMaxLines") &&
                audio.contains("titleMaxLines: Int = 2") &&
                audio.contains("maxLines = titleMaxLines"),
        )
        val budget = audio.substringAfter("internal fun resolveTabletopAudioContentBudget(")
            .substringBefore("private const val PORTRAIT_AUDIO_PLACEHOLDER_LARGE_ICON_MIN_DP")
        assertTrue(
            "预算不足时先尝试把标题从两行收缩为一行",
            budget.contains("titleLines = TABLETOP_AUDIO_TITLE_MIN_LINES") &&
                budget.contains("roomFor(titleLines, lyricsLines)"),
        )
    }

    @Test
    fun mutedHudUsesMutedLabelAndVolumeXAcrossKeyboardGestureAndSheet() {
        val gesture = source("ui/player/PlayerGestureHost.kt")
        assertTrue(
            "音量手势起始与拖动均使用静音文案分支与 VolumeX",
            gesture.contains("val muted = ui.volumeLevel <= 0f") &&
                gesture.contains("val muted = newLevel <= 0f") &&
                gesture.contains("if (muted) AppIcons.VolumeX else AppIcons.VolumeUp") &&
                Regex("R\\.string\\.player_hud_muted").findAll(gesture).count() >= 2,
        )
        assertFalse(
            "音量手势静音时不得仍显示 player_hud_volume 百分比",
            Regex("""if \(muted\)\s*\{\s*context\.getString\(\s*R\.string\.player_hud_volume""")
                .containsMatchIn(gesture),
        )
        val actions = source("ui/player/PlayerScreenActions.kt")
        assertTrue(
            "音量弹层/底栏音量变更归零时使用静音文案与 VolumeX",
            actions.contains("val muted = level <= 0f") &&
                actions.contains("if (muted) AppIcons.VolumeX else AppIcons.VolumeUp") &&
                actions.contains("context.getString(R.string.player_hud_muted)"),
        )
        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "键盘音量与静音 HUD 使用 mutedHudLabel 与 VolumeX",
            layout.contains("val mutedHudLabel = stringResource(R.string.player_hud_muted)") &&
                layout.contains("val muted = target <= 0f") &&
                layout.contains("if (muted) AppIcons.VolumeX else AppIcons.VolumeUp") &&
                layout.contains("mutedHudLabel"),
        )
        val resDir = resolveResDir()
        val zh = File(resDir, "values/strings_player.xml").readText(Charsets.UTF_8)
        val en = File(resDir, "values-en/strings_player.xml").readText(Charsets.UTF_8)
        assertTrue(zh.contains("<string name=\"player_hud_muted\">已静音</string>"))
        assertTrue(en.contains("<string name=\"player_hud_muted\">Muted</string>"))
    }

    @Test
    fun keyboardPlayPauseHudAndDesignSystemDocTrackRound27Truth() {
        val layout = source("ui/player/PlayerScreenLayout.kt")
        val toggleBlock = layout.substringAfter("PlayerKeyboardShortcut.TOGGLE_PLAY_PAUSE ->")
            .substringBefore("PlayerKeyboardShortcut.SEEK_BACKWARD ->")
        assertTrue(
            "键盘播停必须复用 player_hud_playing/paused 与 PlayArrow/Pause 图标",
            toggleBlock.contains("R.string.player_hud_playing") &&
                toggleBlock.contains("R.string.player_hud_paused") &&
                toggleBlock.contains("AppIcons.PlayArrow") &&
                toggleBlock.contains("AppIcons.Pause"),
        )

        val doc = designSystemDoc()
        val frontmatterVersion = Regex("""  version: (\S+)\n""").find(doc)?.groupValues?.get(1)
        assertTrue("设计规范 frontmatter 必须有版本号", frontmatterVersion != null)
        val changelog = doc.substringAfter("## 18. 变更记录")
        val versionRows = Regex("""^\| (\d+\.\d+) \| active \|""", RegexOption.MULTILINE)
            .findAll(changelog)
            .map { it.groupValues[1] }
            .toList()
        assertEquals(
            "变更记录首行必须与 frontmatter 版本一致：$frontmatterVersion",
            frontmatterVersion,
            versionRows.firstOrNull(),
        )
        assertTrue(
            "变更记录必须按版本倒序排列：$versionRows",
            versionRows.zipWithNext().all { (a, b) -> versionKey(a) > versionKey(b) },
        )
        val iconsSection = doc.substringAfter("### 6.2 图标语义表")
            .substringBefore("**图标表统计**")
        assertTrue(
            "§6.2 必须登记 VolumeX 静音 / 音量 0 HUD 与 VolumeUp 音量 HUD",
            iconsSection.contains("| `VolumeX` | 静音 | 静音按钮、音量 0 HUD |") &&
                iconsSection.contains("| `VolumeUp` | 音量 | 音量按钮、音量 HUD、音量设置 |"),
        )
        val noticeSection = doc.substringAfter("### 11.2 其他反馈通道").substringBefore("## 12.")
        assertTrue(
            "§11.2 必须登记 HUD 仅播放器覆盖层使用、1.1s 自动消失、锁定倍速胶囊常驻且不承载可撤销操作",
            noticeSection.contains(
                "| HUD | 播放器瞬时状态（音量、位移、倍速、定时） | 仅播放器覆盖层使用；无操作 1.1s 自动消失；锁定倍速胶囊常驻到取消；不承载可撤销操作。 |",
            ),
        )
        val hapticsSection = doc.substringAfter("## 8. 触觉反馈")
            .substringBefore("## 9.")
        val hapticsText = "进度条拖动只在起步与停止各触发一次 `tap`；逐秒位移每移动 1 秒触发一次 `tap`；" +
            "临时倍速横向滑动每跨一档触发一次 `tap`；禁止每帧触发。"
        assertTrue(
            "§8 必须登记进度条起步/停止各一次 tap、逐秒位移与临时倍速跨档节拍且禁用不触发",
            hapticsSection.contains(hapticsText) &&
                hapticsSection.contains("禁用、加载中与不可用控件不触发触觉。"),
        )
        val gesturesSection = doc.substringAfter("## 9. 手势语法（播放器）").substringBefore("## 11.")
        assertTrue(
            "§9 必须登记区域手势表中的长按临时倍速与下划锁定倍速并显示累计位移 HUD",
            gesturesSection.contains("| 全区域 | 长按 | 临时倍速 | 见 §9.3。 |") &&
                gesturesSection.contains("| 全区域 | 临时倍速态 + 下划 | 锁定倍速 | 见 §9.3。 |") &&
                gesturesSection.contains("HUD 显示累计位移"),
        )
    }
}
