/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 testing.KotlinSourceScanner；读取 ui/components/AppIconButton.kt、AppFocusIconButton.kt、ui/theme/ComponentTokens.kt 与非 player 页面图标按钮调用点
[OUTPUT]: 导出 IconButtonOpticalGridGateTest（图标按钮 24dp 光学网格源码门禁：48dp 触达 / 40dp 视觉容器 / 8dp 统一留白 / 24dp 图标，非播放器页面不得覆写 iconSize 或使用 20dp 图标，2 个用例）
[POS]: test/ui/components 的图标按钮光学对齐门禁。锁定全部非播放器图标按钮经 AppIconButton 或 AppFocusIconButton 共享同一组 token，避免各页面再次出现 16/20/24dp 图标混用。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class IconButtonOpticalGridGateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun codeOf(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .let { KotlinSourceScanner.maskNonCode(it.readText(Charsets.UTF_8)) }

    @Test
    fun icon_button_components_share_tokens_for_24dp_optical_grid() {
        val tokens = codeOf("ui/theme/ComponentTokens.kt")
        assertTrue(
            "图标按钮 token 必须声明 48dp 触达、40dp 视觉容器与 8dp 统一留白",
            tokens.contains("val IconButtonSize: Dp = TouchTarget") &&
                tokens.contains("val IconButtonVisualSize: Dp = 40.dp") &&
                tokens.contains("val IconButtonIconInset: Dp = 8.dp"),
        )
        val newButton = codeOf("ui/components/AppIconButton.kt")
        assertTrue(
            "AppIconButton 必须使用 40dp 视觉容器、8dp 留白与 24dp 图标",
            newButton.contains(".size(AppComponentTokens.IconButtonVisualSize)") &&
                newButton.contains(".padding(AppComponentTokens.IconButtonIconInset)") &&
                newButton.contains(".size(AppIconSize.nav)"),
        )
        val oldButton = codeOf("ui/components/AppFocusIconButton.kt")
        assertTrue(
            "AppFocusIconButton 必须使用同一 40dp 视觉容器与 8dp 留白",
            oldButton.contains(".size(AppComponentTokens.IconButtonVisualSize)") &&
                oldButton.contains(".padding(AppComponentTokens.IconButtonIconInset)"),
        )
    }

    @Test
    fun non_player_pages_do_not_override_icon_button_icon_size() {
        val uiRoot = File(mainJavaDir, "com/liyifan/oneframe/ui")
        val offenders = mutableListOf<String>()
        KotlinSourceScanner.kotlinSources(uiRoot).forEach { file ->
            val relative = file.relativeTo(uiRoot).invariantSeparatorsPath
            if (relative.startsWith("player/") || relative.startsWith("player\\")) return@forEach
            if (relative == "components/AppIconButton.kt") return@forEach
            val raw = file.readText(Charsets.UTF_8)
            val overlayBlocks = KotlinSourceScanner.callBlocks(raw, "AppIconButtonOptions") +
                KotlinSourceScanner.callBlocks(raw, "AppIconButton")
            val overrides = overlayBlocks.count { block ->
                Regex("""iconSize\s*=\s*AppIconSize\.\w+""").containsMatchIn(block.text)
            }
            if (overrides > 0) offenders += "$relative（$overrides 处 iconSize 覆写）"
            val legacyBlocks = KotlinSourceScanner.callBlocks(raw, "AppFocusIconButton")
            val smallLegacyClose = legacyBlocks.any { block ->
                Regex("""Modifier\.size\(AppIconSize\.(?!nav)\w+\)""").containsMatchIn(block.text)
            }
            if (smallLegacyClose) offenders += "$relative（AppFocusIconButton 内非 24dp 图标）"
        }
        assertTrue(
            "非播放器页面图标按钮必须统一 24dp 光学网格，禁止覆写 iconSize：\n${offenders.joinToString("\n")}",
            offenders.isEmpty(),
        )
        assertFalse(
            "AppIconButtonOptions 的 iconSize 仅为播放器兼容保留，不得在其他页面出现覆写",
            offenders.any { it.contains("iconSize") },
        )
    }
}
