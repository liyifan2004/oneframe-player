/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/settings 全部主源码
[OUTPUT]: 导出 SettingsRowContainerGateTest（设置行容器统一门禁：行容器只在 SettingsComponents.kt 声明；页面文件不自建可点击或可切换的行，2 个用例）
[POS]: test/ui/settings 的设置行对齐门禁。导航行必须经 SettingsEntryRow、布尔行必须经 SwitchRow；页面文件若自建行容器或直接写 clickable/toggleable/AppClickableSurface，本门禁失败。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SettingsRowContainerGateTest {
    private val mainJavaDir: File by lazy {
        KotlinSourceScanner.resolveMainJavaDir(File(System.getProperty("user.dir") ?: ".").absoluteFile)
    }

    private fun settingsSources(): List<Pair<String, String>> = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .map { file -> KotlinSourceScanner.relativePath(file, mainJavaDir) to file }
        .filter { (path, _) -> path.startsWith("ui/settings/") }
        .map { (path, file) -> path to KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8)) }

    @Test
    fun row_containers_are_declared_only_in_settings_components() {
        val containerFile = "ui/settings/SettingsComponents.kt"
        val declaration = Regex("""\bfun\s+([A-Za-z0-9_]*Row)\s*\(""")
        val nonSettingRows = setOf("FolderStatsRow")
        val offenders = settingsSources()
            .filter { (path, _) -> path != containerFile }
            .flatMap { (path, code) ->
                declaration.findAll(code)
                    .map { it.groupValues[1] }
                    .filter { name -> name !in nonSettingRows }
                    .map { name -> "$path 声明了 $name" }
            }
            .sorted()
        assertTrue(
            "设置行容器只能在 $containerFile 声明（导航行 SettingsEntryRow、布尔行 SwitchRow 及其薄封装）；" +
                "以下声明请改为复用容器：$offenders",
            offenders.isEmpty(),
        )
    }

    @Test
    fun settings_pages_do_not_build_their_own_clickable_rows() {
        val containerFile = "ui/settings/SettingsComponents.kt"
        val forbidden = listOf("AppClickableSurface(", "toggleable(", "clickable(")
        val offenders = settingsSources()
            .filter { (path, _) -> path != containerFile }
            .flatMap { (path, code) ->
                forbidden.filter { token -> code.contains(token) }.map { token -> "$path 含 $token" }
            }
            .sorted()
        assertTrue(
            "设置页不得自建可点击或可切换的行；导航行必须经 SettingsEntryRow，布尔行必须经 SwitchRow：$offenders",
            offenders.isEmpty(),
        )
    }
}
