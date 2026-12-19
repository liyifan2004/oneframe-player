/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 app/src/main/java 下全部 Kotlin 源码
[OUTPUT]: 导出 AccessibilityGateTest（每个 Icon 调用必须声明 contentDescription，每个 IconButton/AppFocusIconButton 必须有可见文本、非空 contentDescription 或非空 semantics 描述（空串/空白/字符串内括号/注释不再放行），界面不再引用 Material 图标库，统一使用 Lucide AppIcons，页面禁止裸 Material3 IconButton/TextButton/Surface(onClick) 绕过焦点环，对话框必须使用 AppAlertDialog，ui/components 的 polite/assertive liveRegion 语义块必须合并子节点、位于 Text 节点或自带描述/状态，EmptyState 标题说明合并为单一 polite liveRegion，AppOutlinedTextField 隐藏标签槽清空语义并保留空值可访问名称）
[POS]: test/ui/a11y 的无障碍源码门禁。经 KotlinSourceScanner 词法解析调用块，守护 TalkBack 语义：图标必须显式声明装饰(null)或语义描述，纯图标按钮必须有可访问名称，组件播报节点必须有可朗读内容。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.a11y

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AccessibilityGateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun kotlinSources(): List<File> = KotlinSourceScanner.kotlinSources(mainJavaDir)

    private fun relativePath(file: File): String = KotlinSourceScanner.relativePath(file, mainJavaDir)

    @Test
    fun every_icon_call_declares_content_description() {
        val violations = kotlinSources().flatMap { file ->
            val content = file.readText(Charsets.UTF_8)
            KotlinSourceScanner.callBlocks(content, "Icon").mapNotNull { block ->
                val maskedBlock = KotlinSourceScanner.maskNonCode(block.text)
                if (Regex("\\bcontentDescription\\b").containsMatchIn(maskedBlock)) {
                    null
                } else {
                    "${relativePath(file)}:${KotlinSourceScanner.lineOf(content, block.start)}: Icon 缺少 contentDescription"
                }
            }
        }
        assertTrue(
            "发现未声明 contentDescription 的 Icon 调用：\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun icon_buttons_expose_accessible_names() {
        val violations = kotlinSources().flatMap { file ->
            val path = relativePath(file)
            val content = file.readText(Charsets.UTF_8)
            val buttonBlocks = (
                KotlinSourceScanner.callBlocks(content, "IconButton").map { "IconButton" to it } +
                    KotlinSourceScanner.callBlocks(content, "AppFocusIconButton").map { "AppFocusIconButton" to it }
                )
            buttonBlocks.mapNotNull { (kind, block) ->
                val masked = KotlinSourceScanner.maskNonCode(block.text)
                val wrapperInternal = path == "ui/components/AppFocusIconButton.kt" &&
                    kind == "IconButton" &&
                    "appFocusRing" in masked
                val hasNonEmptyDescription =
                    KotlinSourceScanner.hasNonEmptyContentDescription(block.text)
                val hasSemanticsLabel = KotlinSourceScanner.hasSemanticsContentDescription(block.text)
                val hasVisibleText = Regex("\\bText\\s*\\(").containsMatchIn(masked)
                if (wrapperInternal || hasNonEmptyDescription || hasSemanticsLabel || hasVisibleText) {
                    null
                } else {
                    "$path:${KotlinSourceScanner.lineOf(content, block.start)}: 图标按钮缺少可访问名称"
                }
            }
        }
        assertTrue(
            "发现缺少可访问名称的图标按钮：\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun ui_uses_app_icons_instead_of_material_icon_library() {
        val materialImport = Regex("""import\s+androidx\.compose\.material\.icons\.([A-Za-z0-9_.]+)""")
        val violations = kotlinSources().flatMap { file ->
            val content = KotlinSourceScanner.stripComments(file.readText(Charsets.UTF_8))
            materialImport.findAll(content).mapNotNull { match ->
                "${relativePath(file)}: 仍引用 Material 图标库 ${match.groupValues[1]}，请改用 AppIcons"
            }.toList()
        }
        assertTrue(
            "图标必须统一使用 AppIcons（Lucide）：\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun page_icon_buttons_use_app_focus_icon_button() {
        val rawIconButton = Regex("""(?<!App)\bIconButton\s*\(""")
        val violations = kotlinSources().flatMap { file ->
            val path = relativePath(file)
            if (path == "ui/components/AppFocusIconButton.kt" ||
                path.startsWith("ui/player/") ||
                path.startsWith("ui/importflow/")
            ) {
                return@flatMap emptyList()
            }
            val content = KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
            rawIconButton.findAll(content).map {
                "$path:${KotlinSourceScanner.lineOf(content, it.range.first)}: 裸 IconButton，请改用 AppFocusIconButton"
            }.toList()
        }
        assertTrue(
            "页面图标按钮必须复用 AppFocusIconButton 以获得统一焦点环：\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun page_text_buttons_use_app_text_button() {
        val rawTextButton = Regex("""(?<!App)\bTextButton\s*\(""")
        val violations = kotlinSources().flatMap { file ->
            val path = relativePath(file)
            if (path == "ui/components/AppTextButton.kt" ||
                path.startsWith("ui/player/") ||
                path.startsWith("ui/importflow/")
            ) {
                return@flatMap emptyList()
            }
            val content = KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
            rawTextButton.findAll(content).map {
                "$path:${KotlinSourceScanner.lineOf(content, it.range.first)}: 裸 TextButton，请改用 AppTextButton"
            }.toList()
        }
        assertTrue(
            "页面文本按钮必须复用 AppTextButton 以获得统一焦点环：\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun page_clickable_surfaces_use_app_clickable_surface() {
        val violations = kotlinSources().flatMap { file ->
            val path = relativePath(file)
            if (path == "ui/components/AppClickableSurface.kt" ||
                path == "ui/components/AppButtons.kt" ||
                path.startsWith("ui/player/") ||
                path.startsWith("ui/importflow/")
            ) {
                return@flatMap emptyList()
            }
            val content = file.readText(Charsets.UTF_8)
            KotlinSourceScanner.callBlocks(content, "Surface").mapNotNull { block ->
                if (KotlinSourceScanner.hasTopLevelNamedArgument(block.text, "onClick")) {
                    "$path:${KotlinSourceScanner.lineOf(content, block.start)}: 可点击 Surface 未叠加焦点环，请改用 AppClickableSurface"
                } else {
                    null
                }
            }
        }
        assertTrue(
            "可点击 Surface 必须复用 AppClickableSurface 以获得统一焦点环：\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun ui_alert_dialogs_use_app_alert_dialog() {
        val rawAlertDialog = Regex("""(?<!App)\bAlertDialog\s*\(""")
        val violations = kotlinSources().flatMap { file ->
            val path = relativePath(file)
            if (path == "ui/components/AppAlertDialog.kt") return@flatMap emptyList()
            val content = KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
            rawAlertDialog.findAll(content).map {
                "$path:${KotlinSourceScanner.lineOf(content, it.range.first)}: 裸 AlertDialog，请改用 AppAlertDialog（统一初始焦点与关闭归还）"
            }.toList()
        }
        assertTrue(
            "对话框必须复用 AppAlertDialog：\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun component_live_region_nodes_expose_text_or_merge_descendants() {
        val liveRegionPattern = Regex("""\bliveRegion\s*=\s*LiveRegionMode\.(?:Polite|Assertive)\b""")
        val textOrMergePattern = Regex(
            """\bmergeDescendants\s*=\s*true\b|\bcontentDescription\s*=|\bstateDescription\s*=|\btext\s*=""",
        )
        val semanticCallNames = listOf("semantics", "clearAndSetSemantics")
        val violations = kotlinSources().flatMap { file ->
            val path = relativePath(file)
            if (!path.startsWith("ui/components/")) return@flatMap emptyList()
            val content = file.readText(Charsets.UTF_8)
            val textCalls = KotlinSourceScanner.callBlocks(content, "Text")
            semanticCallNames.flatMap { callName ->
                val blocks = KotlinSourceScanner.callBlocks(content, callName) +
                    KotlinSourceScanner.trailingLambdaBlocks(content, callName)
                blocks.mapNotNull { block ->
                    val masked = KotlinSourceScanner.maskNonCode(block.text)
                    if (!liveRegionPattern.containsMatchIn(masked)) return@mapNotNull null
                    val insideTextCall = textCalls.any { call ->
                        block.start >= call.start && block.start < call.start + call.text.length
                    }
                    if (textOrMergePattern.containsMatchIn(masked) || insideTextCall) {
                        null
                    } else {
                        "$path:${KotlinSourceScanner.lineOf(content, block.start)}: liveRegion 语义节点缺少文本、描述/状态或 mergeDescendants（或未挂在 Text 节点上）"
                    }
                }
            }
        }
        assertTrue(
            "组件 liveRegion 节点必须能朗读到文本（合并子节点、Text 节点或自带描述/状态）：\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun empty_state_merges_title_and_description_into_polite_live_region() {
        val file = kotlinSources().first { relativePath(it) == "ui/components/EmptyState.kt" }
        val code = KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
        assertTrue(
            "EmptyState 标题与说明必须合并为单一 mergeDescendants 语义节点",
            code.contains("mergeDescendants = true"),
        )
        assertTrue(
            "EmptyState 标题与说明语义节点必须声明 polite liveRegion",
            code.contains("liveRegion = LiveRegionMode.Polite"),
        )
    }

    @Test
    fun text_field_hidden_label_slot_is_cleared_from_semantics() {
        val code = KotlinSourceScanner.maskNonCode(
            kotlinSources().first { relativePath(it) == "ui/components/AppOutlinedTextField.kt" }
                .readText(Charsets.UTF_8),
        )
        assertTrue(
            "隐藏标签槽必须清空语义，避免与空值 contentDescription 重复播报",
            code.contains("Modifier.clearAndSetSemantics { }") &&
                code.contains("AppTransparent") &&
                code.contains("errorModifier.semantics { contentDescription = accessibleLabel }"),
        )
    }

    @Test
    fun main_source_directory_contains_audited_icons() {
        val count = kotlinSources().sumOf {
            KotlinSourceScanner.callBlocks(it.readText(Charsets.UTF_8), "Icon").size
        }
        assertTrue("应扫描到 Icon 调用", count > 0)
    }
}
