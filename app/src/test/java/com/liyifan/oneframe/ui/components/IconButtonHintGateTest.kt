/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 app/src/main/java 全部 Kotlin 源码与 test/resources/quality/icon-button-hint-baseline.json
[OUTPUT]: 导出 IconButtonHintGateTest（W0 新图标组件 AppIconButton/AppHudPill/SelectionActionBarButton/AppSearchField 的 hint/clearHint 非空零容忍门禁；旧 AppFocusIconButton tooltip 缺失数严格棘轮：上升或下降均失败并提示收紧基线；旧组件总调用与覆盖率报告，3 个用例）
[POS]: test/ui/components 的图标按钮长按说明覆盖率门禁。锁定新组件不得传空字符串或 null 说明，防止旧组件 tooltip 覆盖率倒退或基线虚高，同时输出旧组件覆盖率现状供 W1–W4 迁移跟踪。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

class IconButtonHintGateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }
    private val baselineFile: File by lazy { resolveBaselineFile() }

    private data class HintViolation(
        val path: String,
        val line: Int,
        val component: String,
        val argument: String,
        val reason: String,
    )

    private data class LegacyCall(
        val path: String,
        val line: Int,
        val missingTooltip: Boolean,
    )

    private enum class HintValueState {
        VALID,
        MISSING,
        NULL_LITERAL,
        BLANK_LITERAL,
    }

    @Test
    fun new_components_require_non_blank_hint_argument() {
        val requiredArguments = linkedMapOf(
            "AppIconButton" to "hint",
            "AppHudPill" to "hint",
            "SelectionActionBarButton" to "hint",
            "AppSearchField" to "clearHint",
        )
        val violations = ArrayList<HintViolation>()
        var totalCalls = 0
        for (sourceFile in KotlinSourceScanner.kotlinSources(mainJavaDir)) {
            totalCalls += scanNewComponentViolations(sourceFile, requiredArguments, violations)
        }
        assertTrue(
            "源码扫描未找到任何 W0 新图标组件调用，请检查扫描目录与组件名单",
            totalCalls > 0,
        )
        if (violations.isNotEmpty()) {
            val details = violations.joinToString("\n") { violation ->
                "  - ${violation.path}:${violation.line} ${violation.component} ${violation.reason}"
            }
            throw AssertionError(
                "W0 新图标组件长按说明零容忍门禁失败：共 ${violations.size} 处违规（扫描调用 $totalCalls 处）。\n" +
                    "$details\n" +
                    "怎么改：AppIconButton / AppHudPill / SelectionActionBarButton 必须传非空 hint，" +
                    "AppSearchField 必须传非空 clearHint；改为用户可读的说明文案或 stringResource，禁止传 \"\"、空白字符串或 null。",
            )
        }
    }

    private fun scanNewComponentViolations(
        sourceFile: File,
        requiredArguments: Map<String, String>,
        violations: MutableList<HintViolation>,
    ): Int {
        val source = sourceFile.readText(Charsets.UTF_8)
        val path = KotlinSourceScanner.relativePath(sourceFile, mainJavaDir)
        var callCount = 0
        for ((component, argument) in requiredArguments) {
            val blocks = KotlinSourceScanner.callBlocks(source, component)
            callCount += blocks.size
            for (block in blocks) {
                val violation = buildHintViolation(
                    path = path,
                    line = KotlinSourceScanner.lineOf(source, block.start),
                    component = component,
                    argument = argument,
                    rawValue = topLevelNamedArguments(block.text)[argument],
                )
                if (violation != null) violations += violation
            }
        }
        return callCount
    }

    private fun buildHintViolation(
        path: String,
        line: Int,
        component: String,
        argument: String,
        rawValue: String?,
    ): HintViolation? {
        val reason = when (classifyHintValue(rawValue)) {
            HintValueState.VALID -> return null
            HintValueState.MISSING -> "缺少 $argument 参数"
            HintValueState.NULL_LITERAL -> "$argument = null"
            HintValueState.BLANK_LITERAL -> "$argument 为空字符串或空白字符串"
        }
        return HintViolation(path = path, line = line, component = component, argument = argument, reason = reason)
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

        val coverageReport = "当前 AppFocusIconButton 总调用 $totalCalls 处，" +
            "缺 tooltip $current 处，带非空 tooltip $covered 处，覆盖率 $coverageText"

        if (current > baseline) {
            val examples = missingCalls.take(20).joinToString("\n") { "  - ${it.path}:${it.line}" }
            throw AssertionError(
                "AppFocusIconButton 缺 tooltip 门禁失败：当前 $current 处 > 基线 $baseline 处。\n" +
                    "$coverageReport\n" +
                    "新增或超过基线的前 20 处：\n$examples\n" +
                    "怎么改：给这些 AppFocusIconButton 调用补上 tooltip = 非空的用户可读说明；" +
                    "不要提高 $baselinePath 中的 legacy_missing_tooltip_baseline。",
            )
        }
        if (current < baseline) {
            throw AssertionError(
                "AppFocusIconButton 缺 tooltip 覆盖率上升了，请把基线收紧到当前值：" +
                    "当前 $current 处 < 基线 $baseline 处。\n" +
                    "$coverageReport\n" +
                    "怎么改：把 $baselinePath 中的 legacy_missing_tooltip_baseline 改为 $current，" +
                    "并同步 legacy_total_calls_at_baseline=$totalCalls、legacy_covered_calls_at_baseline=$covered、" +
                    "coverage_percent_at_baseline=$coverageText。",
            )
        }
        assertEquals(
            "AppFocusIconButton 缺 tooltip 基线与当前值不一致：$coverageReport",
            baseline,
            current,
        )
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
        assertEquals(
            "带 tooltip 与缺 tooltip 之和必须等于总调用数",
            totalCalls,
            covered + missing,
        )
    }

    private fun collectLegacyCalls(): List<LegacyCall> {
        val calls = ArrayList<LegacyCall>()
        for (sourceFile in KotlinSourceScanner.kotlinSources(mainJavaDir)) {
            val source = sourceFile.readText(Charsets.UTF_8)
            val path = KotlinSourceScanner.relativePath(sourceFile, mainJavaDir)
            for (block in KotlinSourceScanner.callBlocks(source, "AppFocusIconButton")) {
                val tooltip = topLevelNamedArguments(block.text)["tooltip"]
                calls += LegacyCall(
                    path = path,
                    line = KotlinSourceScanner.lineOf(source, block.start),
                    missingTooltip = classifyHintValue(tooltip) != HintValueState.VALID,
                )
            }
        }
        return calls
    }

    private fun classifyHintValue(rawValue: String?): HintValueState = when (rawValue) {
        null -> HintValueState.MISSING
        else -> {
            val stripped = KotlinSourceScanner.stripComments(rawValue).trim()
            when {
                stripped.isEmpty() -> HintValueState.MISSING
                stripped == "null" -> HintValueState.NULL_LITERAL
                isBlankStringLiteral(stripped) -> HintValueState.BLANK_LITERAL
                else -> HintValueState.VALID
            }
        }
    }

    private fun isBlankStringLiteral(stripped: String): Boolean {
        val body = when {
            stripped.length >= 6 && stripped.startsWith("\"\"\"") && stripped.endsWith("\"\"\"") ->
                stripped.substring(3, stripped.length - 3)
            SINGLE_LINE_STRING_LITERAL.matches(stripped) ->
                stripped.substring(1, stripped.length - 1)
            else -> return false
        }
        return isBlankLiteralBody(body)
    }

    private fun isBlankLiteralBody(body: String): Boolean {
        val normalized = body
            .replace("\\n", " ")
            .replace("\\r", " ")
            .replace("\\t", " ")
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
        return normalized.isBlank()
    }

    /** 提取调用顶层括号内的命名实参：返回参数名到原始值文本的映射，跳过嵌套括号与字符串中的逗号。 */
    private fun topLevelNamedArguments(callText: String): Map<String, String> {
        val masked = KotlinSourceScanner.maskNonCode(callText)
        val open = masked.indexOf('(')
        if (open < 0) return emptyMap()
        val close = findMatchingParen(masked, open) ?: return emptyMap()
        val result = LinkedHashMap<String, String>()
        for ((start, end) in topLevelArgumentRanges(masked, open + 1, close)) {
            val match = NAMED_ARGUMENT_PREFIX.find(masked.substring(start, end)) ?: continue
            val rawSegment = callText.substring(start, end)
            result[match.groupValues[1]] = rawSegment.substring(match.range.last + 1).trim()
        }
        return result
    }

    private fun findMatchingParen(masked: String, open: Int): Int? {
        var depth = 0
        for (index in open until masked.length) {
            if (masked[index] == '(') depth++
            if (masked[index] == ')') {
                depth--
                if (depth == 0) return index
            }
        }
        return null
    }

    private fun topLevelArgumentRanges(masked: String, from: Int, to: Int): List<Pair<Int, Int>> {
        val ranges = ArrayList<Pair<Int, Int>>()
        var segmentStart = from
        var nested = 0
        for (index in from until to) {
            when (masked[index]) {
                '(', '[', '{' -> nested++
                ')', ']', '}' -> nested--
                ',' -> if (nested == 0) {
                    ranges += segmentStart to index
                    segmentStart = index + 1
                }
            }
        }
        ranges += segmentStart to to
        return ranges
    }

    private fun readBaselineMissingTooltipCount(): Int {
        val raw = baselineFile.readText(Charsets.UTF_8)
        val schema = readIntField(raw, "schema")
        if (schema != BASELINE_SCHEMA) {
            failBaseline("基线文件 schema=$schema，期望 $BASELINE_SCHEMA：${baselineFile.absolutePath}")
        }
        return readIntField(raw, "legacy_missing_tooltip_baseline")
    }

    private fun readIntField(raw: String, field: String): Int {
        val match = Regex("\"$field\"\\s*:\\s*(\\d+)").find(raw)
        if (match == null) {
            failBaseline("基线文件缺少 $field 字段：${baselineFile.absolutePath}")
        }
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
            ?: throw AssertionError(
                "找不到图标按钮说明覆盖率基线文件 $relative（工作目录 ${workingDir.absolutePath}）",
            )
    }

    private companion object {
        const val BASELINE_SCHEMA = 1
        val SINGLE_LINE_STRING_LITERAL = Regex("^\"(?:\\\\.|[^\"\\\\])*\"$")
        val NAMED_ARGUMENT_PREFIX = Regex("^\\s*([A-Za-z_][A-Za-z0-9_]*)\\s*=")
    }
}
