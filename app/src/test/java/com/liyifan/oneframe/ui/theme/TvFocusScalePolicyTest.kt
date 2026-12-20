/*
[INPUT]: 依赖 JUnit 4、java.io.File、test/testing.KotlinSourceScanner 与主源码 ui.theme.AppFocusDefaults、ui/theme、ui/components、ui/folder、ui/navigation、ui/home 源码
[OUTPUT]: 导出 TvFocusScalePolicyTest（TV/键盘焦点不缩放源码门禁：全仓主源码不得出现 tvFocusScale / TvFocusScale / shouldScaleFocusedItem / rememberShouldScaleFocusedItem、FocusScale.kt 已删除、AppFocusIndication 无 1.05× 缩放常量且 ui/theme 不再引入焦点缩放动画、AppFocusDefaults 只保留 3dp 外圈 / 2dp 内圈 / 16% 底色焦点环、共享媒体行与按钮/目录卡/首页轨道/页签骨架均不接入焦点缩放且保留共享焦点环与 AppClickableSurface，3 个用例）
[POS]: test/ui/theme 的 TV 与键盘焦点视觉门禁。锁定 TV 与键盘只用 3dp focusRing 不缩放，防止旧 1.05× 焦点放大及其缩放准入辅助回流；共享 MediaListRow 与各页面卡片保留共享焦点环与按压覆盖层。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TvFocusScalePolicyTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun sourceOf(relativePath: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == relativePath }
        .readText(Charsets.UTF_8)

    private fun codeOf(relativePath: String): String = KotlinSourceScanner.maskNonCode(sourceOf(relativePath))

    @Test
    fun focus_scale_symbols_are_removed_from_main_sources() {
        val forbidden = Regex("""\b(?:tvFocusScale|TvFocusScale|shouldScaleFocusedItem|rememberShouldScaleFocusedItem)\b""")
        val violations = KotlinSourceScanner.kotlinSources(mainJavaDir).flatMap { file ->
            val path = KotlinSourceScanner.relativePath(file, mainJavaDir)
            KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
                .lineSequence()
                .mapIndexedNotNull { index, line ->
                    if (forbidden.containsMatchIn(line)) "$path:${index + 1}: ${line.trim()}" else null
                }
                .toList()
        }
        assertTrue(
            "全仓主源码不得出现 tvFocusScale / TvFocusScale / 焦点缩放准入辅助：\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
        assertFalse(
            "FocusScale.kt 焦点缩放实现必须已删除",
            File(mainJavaDir, "com/liyifan/oneframe/ui/theme/FocusScale.kt").isFile,
        )
        val indication = codeOf("ui/theme/AppFocusIndication.kt")
        assertTrue(
            "AppFocusIndication 不得保留焦点缩放倍率常量（1.05f）或绘制期缩放",
            !indication.contains("TvFocusScale") &&
                !indication.contains("1.05f") &&
                !indication.contains("scaleX") &&
                !indication.contains("scaleY"),
        )
    }

    @Test
    fun tv_focus_keeps_only_three_dp_focus_ring_without_scale() {
        val indication = codeOf("ui/theme/AppFocusIndication.kt")
        assertTrue(
            "TV/键盘焦点只保留 3dp accent 外圈 + 2dp onAccent 内圈 + 16% accent 焦点底色",
            indication.contains("val TvStrokeWidth: Dp = 3.dp") &&
                indication.contains("val TvInnerStrokeWidth: Dp = 2.dp") &&
                indication.contains("const val TvFocusWashAlpha: Float = 0.16f") &&
                indication.contains("fun ContentDrawScope.drawFocusRing(") &&
                indication.contains("if (enhanced) {"),
        )
        assertTrue(
            "ui/theme 不得再引入焦点缩放动画（animateFloatAsState / graphicsLayer 缩放）",
            KotlinSourceScanner.kotlinSources(mainJavaDir)
                .filter { KotlinSourceScanner.relativePath(it, mainJavaDir).startsWith("ui/theme/") }
                .none { file ->
                    val code = KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
                    val hasGraphicsLayerScale = code.contains("graphicsLayer {") &&
                        (code.contains("scaleX =") || code.contains("scaleY ="))
                    code.contains("animateFloatAsState(") || hasGraphicsLayerScale
                },
        )
        assertEquals("TV 焦点描边宽度 3dp", 3f, AppFocusDefaults.TvStrokeWidth.value, 0.0001f)
        assertEquals("TV 焦点内圈 2dp", 2f, AppFocusDefaults.TvInnerStrokeWidth.value, 0.0001f)
        assertEquals("TV 焦点底色 16%", 0.16f, AppFocusDefaults.TvFocusWashAlpha, 0.0001f)
    }

    @Test
    fun main_focusable_cards_buttons_rows_and_navigation_do_not_scale_focus() {
        val noScalePaths = listOf(
            "ui/components/AppClickableSurface.kt" to "文件夹卡/设置入口行共享表面",
            "ui/components/AppFocusIconButton.kt" to "图标按钮与播放控制主按钮",
            "ui/components/AppButtons.kt" to "主次按钮",
            "ui/components/AppTextButton.kt" to "文本按钮",
            "ui/components/MediaListRow.kt" to "六页共享媒体列表行",
            "ui/folder/FolderMediaItems.kt" to "目录子文件夹行与媒体列表行",
            "ui/folder/FolderMediaGridTile.kt" to "媒体网格卡",
            "ui/navigation/RootTabShell.kt" to "页签底栏与侧栏导航项",
            "ui/home/HomeRails.kt" to "首页最近与收藏卡片",
        )
        noScalePaths.forEach { (path, role) ->
            val code = codeOf(path)
            assertTrue(
                "$path（$role）按设计规范取消 TV/键盘焦点放大，不得接入焦点缩放",
                !code.contains("tvFocusScale") && !code.contains("TvFocusScale"),
            )
        }
        val sharedMediaRow = codeOf("ui/components/MediaListRow.kt")
        assertTrue(
            "共享媒体列表行保留共享形状焦点环与 Role.Button 语义",
            sharedMediaRow.contains("rememberAppFocusIndicationForShape(") &&
                sharedMediaRow.contains("Role.Button"),
        )
        val homeComponents = codeOf("ui/home/HomeComponents.kt")
        assertTrue(
            "首页文件夹卡继续经 AppClickableSurface 复用按压反馈与焦点环",
            homeComponents.contains("AppClickableSurface("),
        )
    }
}
