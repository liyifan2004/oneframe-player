/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 app/src/main/java 下全部 Kotlin 源码（重点 ui/components、ui/theme、ui/navigation 与根文件）
[OUTPUT]: 导出 ComponentRound15GateTest（ui 源码仅允许 collectAsStateWithLifecycle 生命周期感知收集、AppTopBar 操作区经 8dp 间距 Row 包裹且垂直居中不叠加尾部内边距、所属 ui 包与根文件禁止 tween( 与 legacy 动效符号（MotionDuration / MotionEasing / MotionSpring / SpringSpec( 构造 / CubicBezierEasing(，legacy 符号扫描豁免 ui/theme/Motion.kt）、Color.kt 顶层导出 AppColors.errorContainerColor 与不透明 thumbnailPlaceholderIcon，4 个用例）
[POS]: test/ui/components 的第十五轮组件与主题源码门禁。防止导出状态脱离生命周期收集、顶栏多图标按钮紧贴、tween 与 legacy 动效 token 回流，以及错误容器与缩略图占位图标回退低对比派生色。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ComponentRound15GateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun relativePath(file: File): String = KotlinSourceScanner.relativePath(file, mainJavaDir)

    private fun codeOf(path: String): String {
        val file = KotlinSourceScanner.kotlinSources(mainJavaDir).first { relativePath(it) == path }
        return KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
    }

    @Test
    fun ui_sources_use_lifecycle_aware_state_collection() {
        val forbiddenCall = Regex("""\.collectAsState\s*\(""")
        val forbiddenImport = Regex("""import\s+androidx\.compose\.runtime\.collectAsState\b""")
        val violations = KotlinSourceScanner.kotlinSources(mainJavaDir).flatMap { file ->
            val path = relativePath(file)
            if (!path.startsWith("ui/") && path != "MainActivity.kt") return@flatMap emptyList()
            KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
                .lineSequence()
                .mapIndexedNotNull { index, line ->
                    if (forbiddenCall.containsMatchIn(line) || forbiddenImport.containsMatchIn(line)) {
                        "$path:${index + 1}: ${line.trim()}"
                    } else {
                        null
                    }
                }
                .toList()
        }
        assertTrue(
            "ui 源码禁止非生命周期感知的 collectAsState/collectAsState()，请改用 collectAsStateWithLifecycle()：\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
        val m3u = codeOf("ui/components/M3uPlaylistExportController.kt")
        assertTrue(
            "M3uPlaylistExportController 必须经 collectAsStateWithLifecycle 收集进程级导出状态",
            m3u.contains("SharedM3uPlaylistExportExecutor.state.collectAsStateWithLifecycle()") &&
                m3u.contains("import androidx.lifecycle.compose.collectAsStateWithLifecycle"),
        )
    }

    @Test
    fun app_top_bar_actions_use_eight_dp_spacing_row() {
        val topBar = codeOf("ui/components/AppTopBar.kt")
        assertTrue(
            "AppTopBar 必须去除 Material3 TopAppBar 外观改为自绘",
            !topBar.contains("TopAppBar(") &&
                !topBar.contains("TopAppBarDefaults") &&
                !topBar.contains("HorizontalDivider("),
        )
        val actionsStart = topBar.indexOf("actions()")
        assertTrue("AppTopBar 必须直接调用 actions 槽", actionsStart >= 0)
        val actionsWrapper = topBar.substring(topBar.lastIndexOf("Row(", actionsStart), actionsStart)
        assertTrue(
            "AppTopBar actions 必须用 Row 包裹并以 Spacing.s8 设 8dp 间距且垂直居中",
            actionsWrapper.contains("horizontalArrangement = Arrangement.spacedBy(Spacing.s8)") &&
                actionsWrapper.contains("verticalAlignment = Alignment.CenterVertically"),
        )
        assertFalse(
            "actions 容器不得额外叠加尾部内边距，避免与顶栏右侧内边距错位",
            actionsWrapper.contains("horizontal = Spacing.s8") || actionsWrapper.contains("Padding"),
        )
        assertTrue(
            "AppTopBar 必须导入 Spacing 间距 token",
            topBar.contains("import com.liyifan.oneframe.ui.theme.Spacing"),
        )
    }

    private val ownedMotionScopePrefixes = listOf(
        "ui/theme/",
        "ui/components/",
        "ui/navigation/",
    )

    private val tweenPattern = Regex("""\btween\s*\(""")
    private val springSpecConstructorPattern = Regex("""\bSpringSpec\s*\(""")
    private val legacyMotionSymbolPatterns = listOf(
        "MotionDuration" to Regex("""\bMotionDuration\b"""),
        "MotionEasing" to Regex("""\bMotionEasing\b"""),
        "MotionSpring" to Regex("""\bMotionSpring\b"""),
        "CubicBezierEasing(" to Regex("""\bCubicBezierEasing\s*\("""),
    )

    // ui/theme/Motion.kt 是动效 token 定义文件，legacy 对象（MotionDuration / MotionEasing / MotionSpring）
    // 与 CubicBezierEasing 保留到集成步统一删除，故只豁免此文件的 legacy 符号扫描；
    // tween( 与 SpringSpec( 构造仍全范围扫描。集成步删除 legacy 对象后即可移除该豁免。
    private val legacySymbolExemptPaths = setOf("ui/theme/Motion.kt")

    private fun ownedMotionScanFiles(): List<File> = KotlinSourceScanner.kotlinSources(mainJavaDir).filter { file ->
        val path = relativePath(file)
        path == "MainActivity.kt" ||
            path == "AppContainer.kt" ||
            ownedMotionScopePrefixes.any { prefix -> path.startsWith(prefix) }
    }

    private fun legacyMotionViolations(file: File): List<String> {
        val path = relativePath(file)
        val patterns = buildList {
            add("tween(" to tweenPattern)
            add("SpringSpec(" to springSpecConstructorPattern)
            if (path !in legacySymbolExemptPaths) addAll(legacyMotionSymbolPatterns)
        }
        return KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
            .lineSequence()
            .mapIndexedNotNull { index, line ->
                val matched = patterns.firstOrNull { (_, pattern) -> pattern.containsMatchIn(line) }?.first
                if (matched == null) null else "$path:${index + 1} [$matched] ${line.trim()}"
            }
            .toList()
    }

    @Test
    fun owned_ui_sources_forbid_tween_and_legacy_motion_symbols() {
        val ownedFiles = ownedMotionScanFiles()
        val scannedPaths = ownedFiles.map(::relativePath).toSet()
        listOf(
            "MainActivity.kt",
            "AppContainer.kt",
            "ui/theme/Motion.kt",
            "ui/theme/Theme.kt",
            "ui/components/AppBottomSheet.kt",
            "ui/navigation/PageTransitions.kt",
        ).forEach { expected ->
            assertTrue("门禁扫描范围缺少 $expected", expected in scannedPaths)
        }
        assertFalse(
            "MotionDuration 标识符边界不得误伤 Compose 的 MotionDurationScale",
            Regex("""\bMotionDuration\b""").containsMatchIn("MotionDurationScale"),
        )
        val violations = ownedFiles.flatMap(::legacyMotionViolations)
        assertTrue(
            "所属 ui 与根文件禁止 tween( 与 legacy 动效符号（MotionDuration / MotionEasing / MotionSpring / " +
                "SpringSpec( 构造 / CubicBezierEasing(，Motion.kt 仅豁免 legacy 符号）：\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun theme_exports_error_container_extension_and_opaque_placeholder() {
        val color = codeOf("ui/theme/Color.kt")
        assertTrue(
            "Color.kt 必须顶层导出 AppColors.errorContainerColor 扩展属性",
            color.contains("val AppColors.errorContainerColor: Color"),
        )
        assertTrue(
            "Color.kt 必须顶层导出 AppColors.thumbnailPlaceholderIcon 扩展属性",
            color.contains("val AppColors.thumbnailPlaceholderIcon: Color"),
        )
        val placeholderGetter = Regex(
            """val AppColors\.thumbnailPlaceholderIcon: Color\s+get\(\)\s*=\s*([^\n]+)""",
        ).find(color)?.groupValues?.get(1)?.trim()
        assertTrue(
            "thumbnailPlaceholderIcon 必须直接返回不透明 textTertiary，不再叠加透明度：$placeholderGetter",
            placeholderGetter == "textTertiary",
        )
        val errorContainerStart = color.indexOf("val AppColors.errorContainerColor: Color")
        val errorContainerEnd = color.indexOf("fun AppColors.overlayAccent", errorContainerStart)
        assertTrue("errorContainerColor 扩展属性后必须保留 overlayAccent 声明", errorContainerEnd > errorContainerStart)
        val errorContainerBody = color.substring(errorContainerStart, errorContainerEnd)
        assertTrue(
            "errorContainerColor 必须重指向 dangerSoft：error(danger) 按浅色 12% / 深色与纯黑 16% 叠 surface",
            errorContainerBody.contains("error.copy(alpha = if (isLight) LEGACY_DANGER_SOFT_LIGHT_ALPHA else LEGACY_DANGER_SOFT_DARK_ALPHA).compositeOver(surface)"),
        )
        val schemeStart = color.indexOf("fun AppColors.toColorScheme()")
        assertTrue("Color.kt 必须声明 AppColors.toColorScheme", schemeStart >= 0)
        assertTrue(
            "toColorScheme 的 errorContainer 必须复用 errorContainerColor 扩展属性",
            color.substring(schemeStart).contains("errorContainer = errorContainerColor"),
        )
    }
}
