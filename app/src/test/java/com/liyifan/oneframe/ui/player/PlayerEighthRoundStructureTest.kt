/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取主源码 ui/player 的 PlayerScreen.kt、PlayerScreenLayout.kt、PlayerControls.kt、PlayerStateViews.kt 与中英 strings_player.xml；依赖同包纯规则 resolvePlayerMediaTitle、playerUtilityButtonDescription
[OUTPUT]: 导出 PlayerEighthRoundStructureTest（播放页根 paneTitle 与切集正在播放播报、顶栏与常驻标题共用 PlayerTitleHeader 的媒体标题 heading、错误加载页单一 EmptyState liveRegion、底栏工具按钮可访问名称含标签与数值、PiP 隐藏终态/错误遮罩且播放页不自建 Snackbar 宿主的结构门禁与纯规则断言）
[POS]: test/ui/player 的第八轮复验结构门禁。经词法遮蔽验证播放页无障碍语义与 PiP 守卫接线，防止读屏无上下文、重复播报与 PiP 大号遮罩回归。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlayerEighthRoundStructureTest {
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
        val candidates = buildList {
            add(File(workingDir, "src/main/res"))
            add(File(workingDir, "app/src/main/res"))
            var cursor: File? = workingDir
            while (cursor != null) {
                add(File(cursor, "src/main/res"))
                add(File(cursor, "app/src/main/res"))
                cursor = cursor.parentFile
            }
        }.distinct()
        return candidates.firstOrNull { candidate ->
            File(candidate, "values/strings_player.xml").isFile &&
                File(candidate, "values-en/strings_player.xml").isFile
        } ?: throw AssertionError("找不到中英 strings_player.xml，当前目录：${workingDir.absolutePath}")
    }

    private fun strings(localeDir: String): String = File(resolveResDir(), "$localeDir/strings_player.xml").readText(Charsets.UTF_8)

    @Test
    fun playerRootPaneTitleAndItemChangesAnnounceNowPlayingTitle() {
        val screen = source("ui/player/PlayerScreen.kt")
        assertTrue(
            "播放页必须按当前媒体标题生成「正在播放」播报文本",
            screen.contains("resolvePlayerMediaTitle(") &&
                screen.contains("R.string.player_now_playing_format") &&
                screen.contains("val nowPlayingAnnouncement = stringResource("),
        )
        assertTrue(
            "state.item.id 变化须经现有 announce 节点播报新媒体标题",
            Regex("""LaunchedEffect\(item\.id\)\s*\{\s*announce\(nowPlayingAnnouncement\)\s*\}""")
                .containsMatchIn(screen),
        )
        assertEquals(
            "新媒体标题播报只允许由单一效果触发，避免重复朗读",
            1,
            Regex("""announce\(nowPlayingAnnouncement\)""").findAll(screen).count(),
        )
        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "播放页根布局必须按当前媒体标题声明 paneTitle",
            layout.contains("paneTitle = paneTitleText") &&
                layout.contains("testTagsAsResourceId = true") &&
                layout.contains("R.string.player_now_playing_format") &&
                layout.contains("resolvePlayerMediaTitle(item.title, item.fileName, untitledMediaLabel)"),
        )
        val zh = strings("values")
        val en = strings("values-en")
        assertTrue(zh.contains("""<string name="player_now_playing_format">正在播放：%1${'$'}s</string>"""))
        assertTrue(en.contains("""<string name="player_now_playing_format">Now playing: %1${'$'}s</string>"""))
    }

    @Test
    fun playerMediaTitleIsHeadingInControls() {
        val controls = source("ui/player/PlayerTopBarControls.kt")
        val titleHeader = controls.substringAfter("internal fun PlayerTitleHeader(")
        assertTrue(
            "顶栏与常驻标题共用的媒体标题组件必须声明 heading 语义",
            titleHeader.contains("Modifier.semantics { heading() }") &&
                controls.contains("TopBarTitleBlock(") &&
                controls.contains("PlayerTitleHeader("),
        )
    }

    @Test
    fun playerErrorContentKeepsSingleEmptyStateLiveRegion() {
        val stateViews = source("ui/player/PlayerStateViews.kt")
        val errorContent = stateViews.substringAfter("fun PlayerErrorContent")
        assertTrue(
            "加载失败页必须复用 EmptyState 播报标题与原因",
            errorContent.contains("EmptyState("),
        )
        assertFalse(
            "PlayerErrorContent 不得在 EmptyState 内置 liveRegion 之外再挂额外 liveRegion 节点",
            errorContent.contains("liveRegion"),
        )
        assertFalse(
            "PlayerErrorContent 不得保留重复的语义锚点 Box",
            errorContent.contains("SemanticsAnchorSize"),
        )
    }

    @Test
    fun utilityButtonsExposeLabelAndValueAsAccessibleName() {
        assertEquals("播放音量 100%", playerUtilityButtonDescription("播放音量", "100%"))
        assertEquals("Playback speed 1.0x", playerUtilityButtonDescription("Playback speed", "1.0x"))
        assertEquals("A", resolvePlayerMediaTitle("A", "a.mp4", "未命名媒体"))
        assertEquals("a.mp4", resolvePlayerMediaTitle("  ", "a.mp4", "未命名媒体"))
        assertEquals("未命名媒体", resolvePlayerMediaTitle("", "", "未命名媒体"))

        val controls = source("ui/player/PlayerControls.kt")
        val utility = controls
            .substringAfter("private fun PlayerUtilityButton")
            .substringBefore("internal fun formatBrightnessPercent")
        assertTrue(
            "工具按钮可访问名称必须合并功能标签与当前数值",
            utility.contains("val accessibleName = playerUtilityButtonDescription(params.contentDescription, params.label)") &&
                utility.contains(".semantics { this.contentDescription = accessibleName }"),
        )
        assertTrue(
            "工具按钮必须保留 onClickLabel、tooltip 与可见数值文本",
            utility.contains("onClickLabel = params.contentDescription") &&
                utility.contains("AppTooltip(label = params.contentDescription, description = params.tooltipDescription)") &&
                utility.contains("text = params.label"),
        )
    }

    @Test
    fun pipHidesTerminalOverlayErrorOverlayAndPlayerDoesNotHostOwnSnackbar() {
        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "PiP 下不得渲染 EndedOverlay",
            layout.contains("visible = !isInPip && !ui.isControlsLocked && ui.isEnded && ui.playbackErrorCategory == null"),
        )
        assertTrue(
            "PiP 下不得渲染 ErrorOverlay",
            layout.contains("visible = !isInPip && !ui.isControlsLocked"),
        )
        assertFalse(
            "播放页不得自建 Snackbar 宿主，提示由根部全局 AppNoticeHost 统一呈现且不随 PiP 隐藏",
            layout.contains("AppSnackbarHost") ||
                layout.contains("SnackbarHostState") ||
                layout.contains("if (!isInPip && !modalVisible)"),
        )
    }
}
