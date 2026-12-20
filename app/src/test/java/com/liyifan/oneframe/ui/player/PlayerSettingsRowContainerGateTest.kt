/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/player 全部主源码
[OUTPUT]: 导出 PlayerSettingsRowContainerGateTest（播放设置行容器门禁：播放设置行只在面板文件声明；未走 PlayerSettingsRowFrame 的行必须恰好等于已知缺口清单，2 个用例）
[POS]: test/ui/player 的播放设置行对齐门禁。统一行容器是 PlayerSettingsRowFrame；滑杆行、分段行、动作行与媒体信息开关行尚未走该容器，以严格棘轮锁定已知缺口清单，新增或减少都需同步清单。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlayerSettingsRowContainerGateTest {
    private val mainJavaDir: File by lazy {
        KotlinSourceScanner.resolveMainJavaDir(File(System.getProperty("user.dir") ?: ".").absoluteFile)
    }

    private val panelFiles = setOf(
        "ui/player/PlayerSettingsSheet.kt",
        "ui/player/PlayerSettingsGestureSection.kt",
    )

    private val rowsWithoutSharedFrame = setOf(
        "PlayerSettingsSliderRow",
        "PlayerSettingsSegmentedRow",
        "PlayerSettingsActionRow",
        "PlayerMediaInfoToggleRow",
    )

    private val rowDeclaration = Regex(
        """\bfun\s+(?:<[^>]+>\s+)?(PlayerSettings[A-Za-z0-9_]*Row|PlayerMediaInfoToggleRow|PlayerGestureGuideResetRow)\s*\(""",
    )

    private fun playerSources(): List<Pair<String, String>> = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .map { file -> KotlinSourceScanner.relativePath(file, mainJavaDir) to file }
        .filter { (path, _) -> path.startsWith("ui/player/") }
        .map { (path, file) -> path to KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8)) }

    private fun functionBody(code: String, start: Int): String {
        val end = code.indexOf("\n}\n", start)
        return if (end < 0) code.substring(start) else code.substring(start, end)
    }

    @Test
    fun player_settings_rows_are_declared_only_in_panel_files() {
        val offenders = playerSources()
            .filter { (path, _) -> path !in panelFiles }
            .flatMap { (path, code) ->
                rowDeclaration.findAll(code).map { match -> "$path 声明了 ${match.groupValues[1]}" }
            }
            .sorted()
        assertTrue(
            "播放设置行只能在面板文件 ${panelFiles.sorted()} 声明，其他文件请复用面板行：$offenders",
            offenders.isEmpty(),
        )
    }

    @Test
    fun player_settings_rows_without_shared_frame_match_known_gap() {
        val actual = playerSources()
            .filter { (path, _) -> path in panelFiles }
            .flatMap { (_, code) ->
                rowDeclaration.findAll(code)
                    .filter { match -> !functionBody(code, match.range.first).contains("PlayerSettingsRowFrame(") }
                    .map { match -> match.groupValues[1] }
            }
            .toSet()
        assertEquals(
            "未走统一行容器 PlayerSettingsRowFrame 的播放设置行必须恰好是已知缺口清单；" +
                "新增未统一的行即失败，某一行改走容器后请同步从清单移除",
            rowsWithoutSharedFrame,
            actual,
        )
    }
}
