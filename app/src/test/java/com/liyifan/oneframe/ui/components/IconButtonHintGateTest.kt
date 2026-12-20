/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.HintGateAnalyzer；读取 app/src/main/java 全部 Kotlin 源码、app/src/main/res/values* 字符串资源与 test/resources/quality/icon-button-hint-baseline.json
[OUTPUT]: 导出 IconButtonHintGateTest（W0 新图标组件 AppIconButton/AppHudPill/SelectionActionBarButton/AppSearchField 的 hint/clearHint 非空零容忍门禁；旧 AppFocusIconButton tooltip 缺失数严格棘轮；clickable 承载的图标入口零容忍门禁；说明引用 R.string 或字面量的非空校验；旧组件覆盖率报告，5 个用例）
[POS]: test/ui/components 的图标按钮与 clickable 图标入口长按说明覆盖率门禁。覆盖具名图标组件、Modifier.clickable/combinedClickable/selectable/toggleable/seekPressRepeat 承载的无文字图标入口及其包装组件调用，校验说明表达式引用的字符串资源在 values 与已定义语言目录均非空白；新范围零容忍，既有旧组件基线只许收紧。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import com.liyifan.oneframe.testing.HintGateAnalyzer
import com.liyifan.oneframe.testing.HintGateAnalyzer.HintValueState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

class IconButtonHintGateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val baselineFile: File by lazy { resolveBaselineFile() }
    private val analyzer: HintGateAnalyzer by lazy { HintGateAnalyzer(workingDir) }

    @Test
    fun new_components_require_non_blank_hint_argument() {
        val requiredArguments = linkedMapOf(
            "AppIconButton" to "hint",
            "AppHudPill" to "hint",
            "SelectionActionBarButton" to "hint",
            "AppSearchField" to "clearHint",
        )
        val uses = analyzer.namedHintUses(requiredArguments)
        val violations = uses.mapNotNull { use ->
            val reasons = hintReasons(use.argument, use.rawValue, use.expressionProblems)
            if (reasons.isEmpty()) {
                null
            } else {
                "${use.path}:${use.line} ${use.component} ${reasons.joinToString("；")}"
            }
        }
        assertTrue("源码扫描未找到任何 W0 新图标组件调用，请检查扫描目录与组件名单", uses.isNotEmpty())
        if (violations.isNotEmpty()) {
            throw AssertionError(
                "W0 新图标组件长按说明零容忍门禁失败：共 ${violations.size} 处违规（扫描调用 ${uses.size} 处）。\n" +
                    violations.joinToString("\n") { "  - $it" } +
                    "\n怎么改：AppIconButton / AppHudPill / SelectionActionBarButton 必须传非空 hint，" +
                    "AppSearchField 必须传非空 clearHint；改为用户可读且资源非空的说明文案或 stringResource，禁止传 \"\"、空白字符串、null 或空资源。",
            )
        }
    }

    @Test
    fun legacy_icon_button_missing_tooltip_count_matches_strict_ratchet() {
        val calls = collectLegacyCalls()
        val totalCalls = calls.size
        val missingCalls = calls.filter { it.missingTooltip }
        val current = missingCalls.size
        val covered = totalCalls - current
        val coveragePercent = if (totalCalls == 0) 100.0 else covered * 100.0 / totalCalls
        val coverageText = String.format(Locale.ROOT, "%.1f%%", coveragePercent)
        val baseline = readBaselineMissingTooltipCount()
        val baselinePath = "app/src/test/resources/quality/icon-button-hint-baseline.json"
        val coverageReport = "当前 AppFocusIconButton 总调用 $totalCalls 处，缺 tooltip $current 处，带非空 tooltip $covered 处，覆盖率 $coverageText"
        if (current > baseline) {
            val examples = missingCalls.take(MAX_EXAMPLE_COUNT).joinToString("\n") { "  - ${it.path}:${it.line}" }
            throw AssertionError(
                "AppFocusIconButton 缺 tooltip 门禁失败：当前 $current 处 > 基线 $baseline 处。\n$coverageReport\n" +
                    "新增或超过基线的前 $MAX_EXAMPLE_COUNT 处：\n$examples\n" +
                    "怎么改：给这些 AppFocusIconButton 调用补上 tooltip = 非空的用户可读说明；不要提高 $baselinePath 中的 legacy_missing_tooltip_baseline。",
            )
        }
        if (current < baseline) {
            throw AssertionError(
                "AppFocusIconButton 缺 tooltip 覆盖率上升了，请把基线收紧到当前值：当前 $current 处 < 基线 $baseline 处。\n" +
                    "$coverageReport\n怎么改：把 $baselinePath 中的 legacy_missing_tooltip_baseline 改为 $current，并同步调用统计字段。",
            )
        }
        assertEquals("AppFocusIconButton 缺 tooltip 基线与当前值不一致：$coverageReport", baseline, current)
    }

    @Test
    fun legacy_icon_button_hint_coverage_is_reported() {
        val calls = collectLegacyCalls()
        val totalCalls = calls.size
        val missing = calls.count { it.missingTooltip }
        val covered = totalCalls - missing
        val coveragePercent = if (totalCalls == 0) 100.0 else covered * 100.0 / totalCalls
        println(
            "IconButtonHintGateTest 报告：AppFocusIconButton 总调用 $totalCalls 处，缺 tooltip $missing 处，" +
                "覆盖率 ${String.format(Locale.ROOT, "%.1f%%", coveragePercent)}（只报告，不门禁）",
        )
        assertTrue("必须存在 AppFocusIconButton 调用，否则扫描范围有误", totalCalls > 0)
        assertEquals("带 tooltip 与缺 tooltip 之和必须等于总调用数", totalCalls, covered + missing)
    }

    @Test
    fun clickable_icon_entries_require_long_press_hint() {
        val result = analyzer.scanClickableIconEntries()
        assertTrue("clickable 图标入口扫描结果为空，请检查扫描判据与主源码目录", result.entryCount > 0)
        val violations = result.violations
        if (violations.isNotEmpty()) {
            val details = violations.joinToString("\n") { "  - ${it.path}:${it.line} ${it.component} ${it.reason}" }
            throw AssertionError(
                "clickable 承载的图标入口长按说明零容忍门禁失败：共 ${violations.size} 处违规（扫描入口 ${result.entryCount} 个）。\n$details\n" +
                    "怎么改：无可见文字的 clickable 图标入口必须走既有说明机制：改用 AppIconButton(hint = …) / AppFocusIconButton(tooltip = …)，" +
                    "或在承载组件内接入 rememberHintVisibilityState + ProvideHintLongPressTimeout + hoverable + combinedClickable(onLongClick) + HintBubblePopup，" +
                    "并传入 values 与 values-en 均非空白的说明文案；不得用 baseline、白名单、ignore 或 @Suppress 跳过。",
            )
        }
    }

    @Test
    fun hint_string_resources_are_non_blank() {
        val seen = HashSet<String>()
        val violations = ArrayList<String>()
        collectNamedResourceViolations(seen, violations)
        collectTooltipResourceViolations(seen, violations)
        if (violations.isNotEmpty()) {
            throw AssertionError(
                "说明字符串资源校验失败：共 ${violations.size} 处。\n${violations.joinToString("\n") { "  - $it" }}\n" +
                    "怎么改：在 values/strings*.xml 补齐非空默认文案，并在 values-en/strings*.xml 等已定义同名键的语言目录保持非空；不得传空字面量或空资源。",
            )
        }
    }

    private fun collectNamedResourceViolations(seen: MutableSet<String>, violations: MutableList<String>) {
        val named = linkedMapOf(
            "AppIconButton" to "hint",
            "AppHudPill" to "hint",
            "SelectionActionBarButton" to "hint",
            "AppSearchField" to "clearHint",
            "AppFocusIconButton" to "tooltip",
        )
        for (use in analyzer.namedHintUses(named)) {
            val valid = use.rawValue != null &&
                analyzer.classifyHintValue(use.rawValue) == HintValueState.VALID &&
                use.expressionProblems.isNotEmpty()
            val key = "${use.path}:${use.line}:${use.argument}:${use.expressionProblems.joinToString()}"
            if (valid && seen.add(key)) {
                violations += "${use.path}:${use.line} ${use.component} ${use.argument}：${use.expressionProblems.joinToString("；")}"
            }
        }
    }

    private fun collectTooltipResourceViolations(seen: MutableSet<String>, violations: MutableList<String>) {
        for (use in analyzer.appTooltipUses()) {
            val key = "${use.path}:${use.line}:AppTooltip:${use.expressionProblems.joinToString()}"
            if (use.expressionProblems.isNotEmpty() && seen.add(key)) {
                violations += "${use.path}:${use.line} AppTooltip label：${use.expressionProblems.joinToString("；")}"
            }
        }
    }

    private fun hintReasons(argument: String, rawValue: String?, expressionProblems: List<String>): List<String> = when (analyzer.classifyHintValue(rawValue)) {
        HintValueState.VALID -> expressionProblems
        HintValueState.MISSING -> listOf("缺少 $argument 参数")
        HintValueState.NULL_LITERAL -> listOf("$argument = null")
        HintValueState.BLANK_LITERAL -> listOf("$argument 为空字符串或空白字符串")
    }

    private fun collectLegacyCalls(): List<LegacyCall> = analyzer.namedHintUses(mapOf("AppFocusIconButton" to "tooltip")).map { use ->
        LegacyCall(
            path = use.path,
            line = use.line,
            missingTooltip = analyzer.classifyHintValue(use.rawValue) != HintValueState.VALID,
        )
    }

    private data class LegacyCall(val path: String, val line: Int, val missingTooltip: Boolean)

    private fun readBaselineMissingTooltipCount(): Int {
        val raw = baselineFile.readText(Charsets.UTF_8)
        val schema = readIntField(raw, "schema")
        if (schema != BASELINE_SCHEMA) failBaseline("基线文件 schema=$schema，期望 $BASELINE_SCHEMA：${baselineFile.absolutePath}")
        return readIntField(raw, "legacy_missing_tooltip_baseline")
    }

    private fun readIntField(raw: String, field: String): Int {
        val match = Regex("\"$field\"\\s*:\\s*(\\d+)").find(raw) ?: failBaseline("基线文件缺少 $field 字段：${baselineFile.absolutePath}")
        return match.groupValues[1].toInt()
    }

    private fun failBaseline(message: String): Nothing = throw AssertionError(message)

    private fun resolveBaselineFile(): File {
        val relative = "src/test/resources/quality/icon-button-hint-baseline.json"
        val candidates = buildList {
            add(File(workingDir, relative))
            add(File(workingDir, "app/$relative"))
            var cursor: File? = workingDir
            while (cursor != null) {
                add(File(cursor, relative))
                add(File(cursor, "app/$relative"))
                cursor = cursor.parentFile
            }
        }.distinct()
        return candidates.firstOrNull { it.isFile }
            ?: throw AssertionError("找不到图标按钮说明覆盖率基线文件 $relative（工作目录 ${workingDir.absolutePath}）")
    }

    private companion object {
        const val BASELINE_SCHEMA = 1
        const val MAX_EXAMPLE_COUNT = 20
    }
}
