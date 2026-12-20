/*
[INPUT]: 依赖 KotlinSourceScanner、java.io.File、javax.xml.parsers.DocumentBuilderFactory 与 org.w3c.dom；读取 app/src/main/java 全部 Kotlin 源码与 app/src/main/res/values* 字符串资源
[OUTPUT]: 导出 HintGateAnalyzer（namedHintUses、appTooltipUses、classifyHintValue、scanClickableIconEntries 与 HintUse/EntryViolation/ClickableScanResult/HintValueState）的图标说明源代码与字符串资源分析器
[POS]: test/testing 的长按说明门禁分析器。供 IconButtonHintGateTest 扫描具名图标组件的 hint/tooltip/clearHint 与 clickable 承载的无文字图标入口，解析说明表达式引用的 R.string 在 values 与已定义语言目录非空白，并沿局部 val 与函数参数追踪到调用方。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.testing

import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class HintGateAnalyzer(workingDir: File) {
    enum class HintValueState { VALID, MISSING, NULL_LITERAL, BLANK_LITERAL }

    data class HintUse(
        val path: String,
        val line: Int,
        val component: String,
        val argument: String,
        val rawValue: String?,
        val expressionProblems: List<String>,
    )

    data class EntryViolation(
        val path: String,
        val line: Int,
        val component: String,
        val reason: String,
    )

    data class ClickableScanResult(val entryCount: Int, val violations: List<EntryViolation>)

    private data class LocalizedString(val locale: String, val fileName: String, val value: String)

    private data class SourceFile(val file: File, val path: String, val source: String, val mask: String)

    private data class ParameterInfo(val name: String, val typeText: String, val defaultText: String?)

    private data class FunctionBlock(
        val name: String,
        val file: SourceFile,
        val bodyStart: Int,
        val bodyEnd: Int,
        val parameters: List<ParameterInfo>,
    ) {
        val bodyMask: String get() = file.mask.substring(bodyStart, bodyEnd)
    }

    private data class CallSite(val file: SourceFile, val block: CallBlock)

    private data class ParsedArguments(
        val named: Map<String, String>,
        val namedOffsets: Map<String, Int>,
        val positional: List<String>,
        val positionalOffsets: List<Int>,
    )

    private data class ResolvedValue(val text: String, val offset: Int)

    private data class HintContext(
        val file: SourceFile,
        val offset: Int,
        val depth: Int = 0,
        val visited: MutableSet<String> = HashSet(),
        val strictNull: Boolean = true,
    )

    private val mainJavaDir: File = KotlinSourceScanner.resolveMainJavaDir(workingDir)
    private val stringResources: Map<String, List<LocalizedString>> = loadStringResources(resolveResDir(workingDir))
    private val sourceFiles: List<SourceFile> = loadSourceFiles()
    private val functionsByFile: Map<String, List<FunctionBlock>> = sourceFiles.associate { file ->
        file.path to extractFunctions(file)
    }
    private val allFunctions: List<FunctionBlock> = sourceFiles.flatMap { functionsByFile.getValue(it.path) }
    private val callSiteCache: MutableMap<String, List<CallSite>> = HashMap()

    fun namedHintUses(specs: Map<String, String>): List<HintUse> {
        val uses = ArrayList<HintUse>()
        for (file in sourceFiles) {
            for ((component, argument) in specs) collectNamedHintUses(file, component, argument, uses)
        }
        return uses
    }

    fun appTooltipUses(): List<HintUse> {
        val uses = ArrayList<HintUse>()
        for (file in sourceFiles) {
            for (block in KotlinSourceScanner.callBlocks(file.source, "AppTooltip")) {
                val args = parseCallArguments(block.text)
                val raw = args.named["label"]
                val problems = if (raw == null) {
                    listOf("缺少 label 参数")
                } else {
                    validateExpression(HintContext(file, block.start + (args.namedOffsets["label"] ?: 0)), raw)
                }
                uses += HintUse(
                    path = file.path,
                    line = KotlinSourceScanner.lineOf(file.source, block.start),
                    component = "AppTooltip",
                    argument = "label",
                    rawValue = raw,
                    expressionProblems = problems,
                )
            }
        }
        return uses
    }

    fun classifyHintValue(rawValue: String?): HintValueState = when (rawValue) {
        null -> HintValueState.MISSING
        else -> classifyNonNullHintValue(KotlinSourceScanner.stripComments(rawValue).trim())
    }

    fun scanClickableIconEntries(): ClickableScanResult {
        val wrappers = collectClickableWrappers()
        val violations = ArrayList<EntryViolation>()
        var entryCount = 0
        for (fn in allFunctions) {
            if (fn.name in NAMED_ICON_COMPONENTS || fn.name in wrappers) continue
            val violation = directEntryViolation(fn)
            if (violation != null) violations += violation
            if (hasDirectIconEntry(fn)) entryCount++
        }
        for (wrapper in wrappers.values) {
            for (site in callSitesOf(wrapper.name)) entryCount += scanWrapperSite(site, wrapper, violations)
        }
        return ClickableScanResult(entryCount, violations)
    }

    private fun classifyNonNullHintValue(stripped: String): HintValueState = when {
        stripped.isEmpty() -> HintValueState.MISSING
        stripped == "null" -> HintValueState.NULL_LITERAL
        isBlankStringLiteral(stripped) -> HintValueState.BLANK_LITERAL
        else -> HintValueState.VALID
    }

    private fun collectNamedHintUses(file: SourceFile, component: String, argument: String, uses: MutableList<HintUse>) {
        for (block in KotlinSourceScanner.callBlocks(file.source, component)) {
            val args = parseCallArguments(block.text)
            val raw = args.named[argument]
            val offset = block.start + (args.namedOffsets[argument] ?: 0)
            val problems = if (raw == null) emptyList() else validateExpression(HintContext(file, offset), raw)
            uses += HintUse(
                path = file.path,
                line = KotlinSourceScanner.lineOf(file.source, block.start),
                component = component,
                argument = argument,
                rawValue = raw,
                expressionProblems = problems,
            )
        }
    }

    private fun isBlankStringLiteral(stripped: String): Boolean {
        val body = when {
            stripped.length >= 6 && stripped.startsWith("\"\"\"") && stripped.endsWith("\"\"\"") ->
                stripped.substring(3, stripped.length - 3)
            SINGLE_LINE_STRING_LITERAL.matches(stripped) -> stripped.substring(1, stripped.length - 1)
            else -> return false
        }
        return isBlankLiteralBody(body)
    }

    private fun isBlankLiteralBody(body: String): Boolean = body
        .replace("\\n", " ")
        .replace("\\r", " ")
        .replace("\\t", " ")
        .replace("\\\"", "\"")
        .replace("\\\\", "\\")
        .isBlank()

    private fun validateExpression(context: HintContext, rawValue: String?): List<String> {
        if (rawValue == null) return if (context.strictNull) listOf("缺少说明") else emptyList()
        val stripped = KotlinSourceScanner.stripComments(rawValue).trim()
        if (stripped.isEmpty() || stripped == "null") return emptyValueReasons(stripped, context.strictNull)
        val problems = LinkedHashSet<String>()
        problems += blankLiteralProblems(stripped)
        val masked = KotlinSourceScanner.maskNonCode(stripped)
        problems += resourceProblems(masked)
        if (context.depth < MAX_RESOLVE_DEPTH) collectIdentifierProblems(context, masked, stripped, problems)
        return problems.toList()
    }

    private fun emptyValueReasons(stripped: String, strictNull: Boolean): List<String> {
        if (!strictNull) return emptyList()
        return listOf(if (stripped.isEmpty()) "说明为空" else "说明为 null")
    }

    private fun collectIdentifierProblems(
        context: HintContext,
        masked: String,
        stripped: String,
        problems: MutableSet<String>,
    ) {
        val strict = context.strictNull && IDENTIFIER_ONLY.matches(stripped)
        for (identifier in resolvableIdentifiers(masked)) {
            val key = "${context.file.path}:${context.offset}:$identifier"
            if (!context.visited.add(key)) continue
            problems += resolveIdentifier(context, identifier, strict)
        }
    }

    private fun blankLiteralProblems(expression: String): List<String> {
        val problems = LinkedHashSet<String>()
        var index = 0
        while (index < expression.length) {
            index = when {
                expression.startsWith("\"\"\"", index) -> consumeRawLiteral(expression, index, problems)
                expression[index] == '"' -> consumeStringLiteral(expression, index, problems)
                else -> index + 1
            }
        }
        return problems.toList()
    }

    private fun consumeRawLiteral(text: String, start: Int, problems: MutableSet<String>): Int {
        val found = text.indexOf("\"\"\"", start + 3)
        val end = if (found < 0) text.length else found
        if (isBlankLiteralBody(text.substring(start + 3, end))) problems += "含空白字符串字面量"
        return if (end == text.length) end else end + 3
    }

    private fun consumeStringLiteral(text: String, start: Int, problems: MutableSet<String>): Int {
        var end = start + 1
        while (end < text.length && text[end] != '"') {
            end += if (text[end] == '\\' && end + 1 < text.length) 2 else 1
        }
        val body = text.substring(start + 1, end.coerceAtMost(text.length))
        if (isBlankLiteralBody(body)) problems += "含空白字符串字面量"
        return end + 1
    }

    private fun resourceProblems(maskedExpression: String): List<String> {
        val problems = LinkedHashSet<String>()
        for (match in R_STRING_REFERENCE.findAll(maskedExpression)) {
            problems += resourceKeyProblems(match.groupValues[1])
        }
        return problems.toList()
    }

    private fun resourceKeyProblems(key: String): List<String> {
        val entries = stringResources[key]
        if (entries == null || entries.none { it.locale == "values" }) {
            return listOf("资源 R.string.$key 在 values 中不存在")
        }
        return entries.filter { it.value.isBlank() }.map { "资源 R.string.$key 在 ${it.locale}（${it.fileName}）中为空" }
    }

    private fun resolvableIdentifiers(maskedExpression: String): List<String> {
        val result = LinkedHashSet<String>()
        for (match in IDENTIFIER_TOKEN.findAll(maskedExpression)) {
            if (isResolvableIdentifier(maskedExpression, match)) result += match.value
        }
        return result.toList()
    }

    private fun isResolvableIdentifier(masked: String, match: MatchResult): Boolean {
        if (match.value in IGNORED_IDENTIFIERS) return false
        if (previousNonSpaceChar(masked, match.range.first) == '.') return false
        val after = nextNonSpaceChar(masked, match.range.last + 1)
        return after != '(' && after != '.'
    }

    private fun resolveIdentifier(context: HintContext, name: String, strict: Boolean): List<String> {
        val enclosing = findEnclosingFunction(context.file, context.offset) ?: return emptyList()
        val local = findLocalValRhs(context.file, enclosing, name, context.offset)
        if (local != null) {
            val next = context.copy(offset = local.offset, depth = context.depth + 1, strictNull = strict)
            return validateExpression(next, local.text)
        }
        return validateParameterForIdentifier(context, enclosing, name, strict)
    }

    private fun validateParameterForIdentifier(
        context: HintContext,
        enclosing: FunctionBlock,
        name: String,
        strict: Boolean,
    ): List<String> {
        val paramIndex = enclosing.parameters.indexOfFirst { it.name == name }
        val param = enclosing.parameters.getOrNull(paramIndex)
        if (paramIndex < 0 || param == null || !param.typeText.contains("String")) return emptyList()
        val key = "param:${context.file.path}:${enclosing.name}:$paramIndex"
        if (!context.visited.add(key) || context.depth > MAX_RESOLVE_DEPTH) return emptyList()
        val next = context.copy(depth = context.depth + 1, strictNull = strict)
        val problems = LinkedHashSet<String>()
        for (site in callSitesOf(enclosing.name)) problems += callSiteProblems(next, site, paramIndex, param)
        return problems.toList()
    }

    private fun callSiteProblems(context: HintContext, site: CallSite, paramIndex: Int, param: ParameterInfo): List<String> {
        val args = parseCallArguments(site.block.text)
        val namedRaw = args.named[param.name]
        val raw: String?
        val offset: Int
        if (namedRaw != null) {
            raw = namedRaw
            offset = site.block.start + (args.namedOffsets[param.name] ?: 0)
        } else if (paramIndex < args.positional.size) {
            raw = args.positional[paramIndex]
            offset = site.block.start + args.positionalOffsets[paramIndex]
        } else {
            raw = param.defaultText
            offset = site.block.start
        }
        return validateExpression(context.copy(file = site.file, offset = offset, depth = context.depth + 1), raw)
    }

    private fun findLocalValRhs(file: SourceFile, enclosing: FunctionBlock, name: String, beforeOffset: Int): ResolvedValue? {
        val mask = file.mask
        val regionEnd = beforeOffset.coerceAtMost(enclosing.bodyEnd)
        if (regionEnd <= enclosing.bodyStart) return null
        val declaration = lastValDeclaration(mask, name, enclosing.bodyStart, regionEnd) ?: return null
        val eqIndex = findAssignmentIndex(mask, declaration.range.last + 1, regionEnd) ?: return null
        val start = skipWhitespace(file.source, eqIndex + 1, regionEnd)
        val end = findExpressionEnd(mask, start, enclosing.bodyEnd)
        return if (end > start) ResolvedValue(file.source.substring(start, end).trim(), start) else null
    }

    private fun lastValDeclaration(mask: String, name: String, from: Int, to: Int): MatchResult? = Regex(
        "\\bval\\s+${Regex.escape(name)}\\b",
    ).findAll(mask, from).takeWhile { it.range.first < to }.lastOrNull()

    private fun skipWhitespace(source: String, from: Int, limit: Int): Int {
        var index = from
        while (index < limit && source[index].isWhitespace()) index++
        return index
    }

    private fun findAssignmentIndex(mask: String, from: Int, limit: Int): Int? {
        for (index in from until limit) {
            if (mask[index] == '\n') return null
            if (isAssignmentChar(mask, index)) return index
        }
        return null
    }

    private fun isAssignmentChar(mask: String, index: Int): Boolean {
        if (mask[index] != '=') return false
        if (mask.getOrNull(index + 1) == '=') return false
        val previous = mask.getOrNull(index - 1) ?: return true
        return previous !in "!<>="
    }

    private fun findExpressionEnd(mask: String, start: Int, limit: Int): Int {
        var paren = 0
        var bracket = 0
        var brace = 0
        for (index in start until limit) {
            when (mask[index]) {
                '(' -> paren++
                ')' -> paren--
                '[' -> bracket++
                ']' -> bracket--
                '{' -> brace++
                '}' -> brace--
                '\n', ';' -> if (paren == 0 && bracket == 0 && brace == 0) return index
            }
        }
        return limit
    }

    private fun findEnclosingFunction(file: SourceFile, offset: Int): FunctionBlock? = functionsByFile[file.path]
        ?.filter { offset in it.bodyStart..it.bodyEnd }
        ?.minByOrNull { it.bodyEnd - it.bodyStart }

    private fun callSitesOf(name: String): List<CallSite> = callSiteCache.getOrPut(name) {
        sourceFiles.flatMap { file -> KotlinSourceScanner.callBlocks(file.source, name).map { CallSite(file, it) } }
    }

    private inner class ArgumentCollector {
        val named = LinkedHashMap<String, String>()
        val namedOffsets = LinkedHashMap<String, Int>()
        val positional = ArrayList<String>()
        val positionalOffsets = ArrayList<Int>()

        fun addArgument(callText: String, mask: String, start: Int, end: Int) {
            val rawSegment = callText.substring(start, end)
            val maskedSegment = mask.substring(start, end)
            val namedMatch = NAMED_ARGUMENT_PREFIX.find(maskedSegment)
            if (namedMatch != null) {
                val valueStart = namedMatch.range.last + 1
                val rawValue = rawSegment.substring(valueStart)
                named[namedMatch.groupValues[1]] = rawValue.trim()
                namedOffsets[namedMatch.groupValues[1]] = start + valueStart + leadingWhitespace(rawValue)
            } else if (rawSegment.isNotBlank()) {
                positional += rawSegment.trim()
                positionalOffsets += start + leadingWhitespace(rawSegment)
            }
        }

        fun build(): ParsedArguments = ParsedArguments(named, namedOffsets, positional, positionalOffsets)
    }

    private fun parseCallArguments(callText: String): ParsedArguments {
        val mask = KotlinSourceScanner.maskNonCode(callText)
        val open = mask.indexOf('(')
        val close = if (open < 0) null else findMatching(mask, open, '(', ')')
        if (open < 0 || close == null) return ParsedArguments(emptyMap(), emptyMap(), emptyList(), emptyList())
        val collector = ArgumentCollector()
        for ((start, end) in topLevelRanges(mask, open + 1, close)) collector.addArgument(callText, mask, start, end)
        return collector.build()
    }

    private fun leadingWhitespace(text: String): Int = text.indexOfFirst { !it.isWhitespace() }.let { if (it < 0) text.length else it }

    private inner class Nesting {
        private var parens = 0
        private var brackets = 0
        private var braces = 0
        private var angles = 0

        fun update(mask: String, index: Int, char: Char) {
            when (char) {
                '(' -> parens++
                ')' -> parens--
                '[' -> brackets++
                ']' -> brackets--
                '{' -> braces++
                '}' -> braces--
                '<' -> if (isTopLevel() && isGenericOpen(mask, index)) angles++
                '>' -> if (angles > 0 && mask.getOrNull(index - 1) != '-') angles--
            }
        }

        fun isTopLevel(): Boolean = parens == 0 && brackets == 0 && braces == 0 && angles == 0
    }

    private fun topLevelRanges(mask: String, from: Int, to: Int): List<Pair<Int, Int>> {
        val ranges = ArrayList<Pair<Int, Int>>()
        val nesting = Nesting()
        var start = from
        for (index in from until to) {
            nesting.update(mask, index, mask[index])
            if (mask[index] == ',' && nesting.isTopLevel()) {
                ranges += start to index
                start = index + 1
            }
        }
        ranges += start to to
        return ranges
    }

    private fun isGenericOpen(mask: String, index: Int): Boolean {
        val before = previousNonSpaceChar(mask, index) ?: return false
        val after = mask.getOrNull(index + 1) ?: return false
        val validBefore = before.isLetterOrDigit() || before in ":.,"
        return validBefore && (after.isLetter() || after in "_*")
    }

    private fun findMatching(mask: String, open: Int, openChar: Char, closeChar: Char): Int? {
        var depth = 0
        for (index in open until mask.length) {
            if (mask[index] == openChar) depth++
            if (mask[index] == closeChar) {
                depth--
                if (depth == 0) return index
            }
        }
        return null
    }

    private fun previousNonSpaceChar(text: String, index: Int): Char? {
        var cursor = index - 1
        while (cursor >= 0) {
            if (!text[cursor].isWhitespace()) return text[cursor]
            cursor--
        }
        return null
    }

    private fun nextNonSpaceChar(text: String, from: Int): Char? {
        var cursor = from
        while (cursor < text.length) {
            if (!text[cursor].isWhitespace()) return text[cursor]
            cursor++
        }
        return null
    }

    private fun collectClickableWrappers(): Map<String, FunctionBlock> {
        val wrappers = LinkedHashMap<String, FunctionBlock>()
        for (fn in allFunctions) {
            if (hasContentParameter(fn) && hasClickableModifier(fn)) wrappers[fn.name] = fn
        }
        var changed = true
        while (changed) {
            changed = false
            for (fn in allFunctions) {
                if (fn.name in wrappers || !hasContentParameter(fn)) continue
                if (callsAnyWrapper(fn.bodyMask, wrappers.keys)) {
                    wrappers[fn.name] = fn
                    changed = true
                }
            }
        }
        return wrappers
    }

    private fun callsAnyWrapper(mask: String, names: Set<String>): Boolean = names.any { name ->
        Regex("\\b${Regex.escape(name)}\\s*\\(").containsMatchIn(mask)
    }

    private fun hasContentParameter(fn: FunctionBlock): Boolean = fn.parameters.any { it.name == "content" }

    private fun hasClickableModifier(fn: FunctionBlock): Boolean = CLICKABLE_MODIFIER.containsMatchIn(fn.bodyMask)

    private fun hasHintInfrastructure(fn: FunctionBlock): Boolean {
        val mask = fn.bodyMask
        return mask.contains("rememberHintVisibilityState(") &&
            mask.contains("ProvideHintLongPressTimeout") &&
            mask.contains("hoverable(") &&
            mask.contains("onLongClick") &&
            mask.contains("HintBubblePopup(") &&
            COMBINED_CLICKABLE.containsMatchIn(mask)
    }

    private fun hasDirectIconEntry(fn: FunctionBlock): Boolean {
        if (fn.name in NAMED_ICON_COMPONENTS) return false
        val mask = fn.bodyMask
        return CLICKABLE_MODIFIER.containsMatchIn(mask) &&
            ICON_RENDERER.containsMatchIn(mask) &&
            !VISIBLE_TEXT.containsMatchIn(mask)
    }

    private fun directEntryViolation(fn: FunctionBlock): EntryViolation? {
        if (!hasDirectIconEntry(fn)) return null
        val mask = fn.bodyMask
        val clickableMatches = CLICKABLE_MODIFIER.findAll(mask).toList()
        if (directEntryExplainedByTooltip(fn, clickableMatches)) return null
        val reasons = directInfrastructureReasons(fn)
        if (reasons.isEmpty()) return null
        val line = KotlinSourceScanner.lineOf(fn.file.source, fn.bodyStart + clickableMatches.first().range.first)
        return EntryViolation(fn.file.path, line, fn.name, reasons.joinToString("；"))
    }

    private fun directEntryExplainedByTooltip(fn: FunctionBlock, clickableMatches: List<MatchResult>): Boolean {
        val tooltips = KotlinSourceScanner.callBlocks(fn.file.source, "AppTooltip")
            .filter { it.start in fn.bodyStart until fn.bodyEnd }
        return clickableMatches.all { match -> tooltipCoversClickable(fn, match.range.first, tooltips) }
    }

    private fun tooltipCoversClickable(fn: FunctionBlock, matchOffset: Int, tooltips: List<CallBlock>): Boolean {
        val absolute = fn.bodyStart + matchOffset
        val block = tooltips.firstOrNull { absolute in it.start until it.start + it.text.length } ?: return false
        val args = parseCallArguments(block.text)
        val label = args.named["label"] ?: return false
        return validateExpression(HintContext(fn.file, block.start + (args.namedOffsets["label"] ?: 0)), label).isEmpty()
    }

    private fun directInfrastructureReasons(fn: FunctionBlock): List<String> {
        if (!hasHintInfrastructure(fn)) {
            return listOf("无可见文字的 clickable 图标入口缺少长按说明（未包 AppTooltip，也未接入 rememberHintVisibilityState + HintBubblePopup 基础设施）")
        }
        if (fn.parameters.none { it.name == "hint" && it.typeText.trim() == "String" }) {
            return listOf("已接入长按说明基础设施但缺少非空 String 类型的 hint 参数")
        }
        val hintOffset = fn.bodyStart + fn.bodyMask.indexOf("HintBubblePopup(").coerceAtLeast(0)
        return validateExpression(HintContext(fn.file, hintOffset), "hint")
    }

    private fun scanWrapperSite(site: CallSite, wrapper: FunctionBlock, violations: MutableList<EntryViolation>): Int {
        if (!isWrapperIconOnlyCall(site, wrapper)) return 0
        val reasons = wrapperEntryReasons(site, wrapper)
        if (reasons.isNotEmpty()) {
            val line = KotlinSourceScanner.lineOf(site.file.source, site.block.start)
            violations += EntryViolation(site.file.path, line, wrapper.name, reasons.joinToString("；"))
        }
        return 1
    }

    private fun isWrapperIconOnlyCall(site: CallSite, wrapper: FunctionBlock): Boolean {
        val args = parseCallArguments(site.block.text)
        if (wrapper.name == "AppCard" && !args.named.containsKey("onClick")) return false
        val mask = KotlinSourceScanner.maskNonCode(site.block.text)
        val hasIcon = ICON_RENDERER.containsMatchIn(mask) || NAMED_ICON_CALL.containsMatchIn(mask)
        return hasIcon && !VISIBLE_TEXT.containsMatchIn(mask)
    }

    private fun wrapperEntryReasons(site: CallSite, wrapper: FunctionBlock): List<String> = if (wrapper.name in NAMED_ICON_COMPONENTS) namedWrapperReasons(site, wrapper) else customWrapperReasons(site, wrapper)

    private fun namedWrapperReasons(site: CallSite, wrapper: FunctionBlock): List<String> {
        val args = parseCallArguments(site.block.text)
        val argName = if (wrapper.name == "AppFocusIconButton") "tooltip" else "hint"
        val raw = args.named[argName] ?: return listOf("缺少 $argName 参数")
        if (classifyHintValue(raw) != HintValueState.VALID) return listOf("$argName 为空或 null")
        val offset = site.block.start + (args.namedOffsets[argName] ?: 0)
        val problems = validateExpression(HintContext(site.file, offset), raw)
        if (problems.isNotEmpty()) return problems
        val providesHint = if (wrapper.name == "AppFocusIconButton") {
            wrapper.bodyMask.contains("AppTooltip(")
        } else {
            hasHintInfrastructure(wrapper)
        }
        return if (providesHint) emptyList() else listOf("组件 ${wrapper.name} 未接入长按说明气泡")
    }

    private fun customWrapperReasons(site: CallSite, wrapper: FunctionBlock): List<String> {
        if (isExplainedByEnclosingTooltip(site)) return emptyList()
        val infrastructure = wrapperInfrastructureReasons(wrapper)
        if (infrastructure.isNotEmpty()) return infrastructure
        return callSiteHintReasons(site)
    }

    private fun isExplainedByEnclosingTooltip(site: CallSite): Boolean {
        val block = KotlinSourceScanner.callBlocks(site.file.source, "AppTooltip")
            .firstOrNull { site.block.start in it.start until it.start + it.text.length } ?: return false
        val args = parseCallArguments(block.text)
        val label = args.named["label"] ?: return false
        return validateExpression(HintContext(site.file, block.start + (args.namedOffsets["label"] ?: 0)), label).isEmpty()
    }

    private fun wrapperInfrastructureReasons(wrapper: FunctionBlock): List<String> {
        if (!hasHintInfrastructure(wrapper)) {
            return listOf("承载组件 ${wrapper.name} 未接入长按说明基础设施（rememberHintVisibilityState + ProvideHintLongPressTimeout + hoverable + combinedClickable onLongClick + HintBubblePopup）")
        }
        if (wrapper.parameters.none { it.name == "hint" && it.typeText.contains("String") }) {
            return listOf("承载组件 ${wrapper.name} 缺少 hint: String 参数")
        }
        return emptyList()
    }

    private fun callSiteHintReasons(site: CallSite): List<String> {
        val args = parseCallArguments(site.block.text)
        val raw = args.named["hint"] ?: return listOf("缺少 hint 参数")
        if (classifyHintValue(raw) != HintValueState.VALID) return listOf("hint 为空或 null")
        return validateExpression(HintContext(site.file, site.block.start + (args.namedOffsets["hint"] ?: 0)), raw)
    }

    private fun extractFunctions(file: SourceFile): List<FunctionBlock> {
        val result = ArrayList<FunctionBlock>()
        for (match in FUNCTION_DECLARATION.findAll(file.mask)) {
            buildFunctionBlock(file, match)?.let { result += it }
        }
        return result
    }

    private fun buildFunctionBlock(file: SourceFile, match: MatchResult): FunctionBlock? {
        val openParen = match.range.last
        val closeParen = findMatching(file.mask, openParen, '(', ')') ?: return null
        val bodyOpen = findBodyOpen(file.mask, closeParen + 1) ?: return null
        val bodyClose = findMatching(file.mask, bodyOpen, '{', '}') ?: return null
        val params = parseParameters(file.source.substring(openParen + 1, closeParen))
        return FunctionBlock(match.groupValues[1], file, bodyOpen, bodyClose + 1, params)
    }

    private fun findBodyOpen(mask: String, from: Int): Int? {
        for (index in from until mask.length) {
            when (mask[index]) {
                '{' -> return index
                '=', ';', '}' -> return null
            }
        }
        return null
    }

    private fun parseParameters(paramsText: String): List<ParameterInfo> {
        val mask = KotlinSourceScanner.maskNonCode(paramsText)
        return topLevelRanges(mask, 0, mask.length).mapNotNull { (start, end) ->
            parseParameter(paramsText.substring(start, end), mask.substring(start, end))
        }
    }

    private fun parseParameter(rawSegment: String, maskedSegment: String): ParameterInfo? {
        val leading = maskedSegment.indexOfFirst { !it.isWhitespace() }
        if (leading < 0) return null
        val raw = rawSegment.substring(leading)
        val masked = maskedSegment.substring(leading)
        val eqIndex = findTopLevelAssignment(masked)
        val headMasked = if (eqIndex >= 0) masked.substring(0, eqIndex) else masked
        val defaultText = if (eqIndex >= 0) raw.substring(eqIndex + 1).trim() else null
        val nameMatch = PARAMETER_PREFIX.find(headMasked) ?: return null
        return ParameterInfo(nameMatch.groupValues[1], headMasked.substring(nameMatch.range.last + 1).trim(), defaultText)
    }

    private fun findTopLevelAssignment(masked: String): Int {
        val nesting = Nesting()
        for (index in masked.indices) {
            if (masked[index] == '=' && nesting.isTopLevel()) return index
            nesting.update(masked, index, masked[index])
        }
        return -1
    }

    private fun loadSourceFiles(): List<SourceFile> = KotlinSourceScanner.kotlinSources(mainJavaDir).map { file ->
        val source = file.readText(Charsets.UTF_8)
        SourceFile(file, KotlinSourceScanner.relativePath(file, mainJavaDir), source, KotlinSourceScanner.maskNonCode(source))
    }

    private fun loadStringResources(rootResDir: File): Map<String, List<LocalizedString>> {
        val result = LinkedHashMap<String, MutableList<LocalizedString>>()
        val valueDirs = rootResDir.listFiles { file -> file.isDirectory && file.name.startsWith("values") }
            ?.sortedBy { it.name }
            .orEmpty()
        for (dir in valueDirs) collectDirStrings(dir, result)
        if (result.isEmpty()) throw AssertionError("未解析到任何字符串资源：${rootResDir.absolutePath}")
        return result
    }

    private fun collectDirStrings(dir: File, result: MutableMap<String, MutableList<LocalizedString>>) {
        val xmlFiles = dir.listFiles { file -> file.isFile && file.name.endsWith(".xml") }?.sortedBy { it.name }.orEmpty()
        for (xmlFile in xmlFiles) collectRootStrings(parseXml(xmlFile), dir.name, xmlFile.name, result)
    }

    private fun collectRootStrings(root: Element, locale: String, fileName: String, result: MutableMap<String, MutableList<LocalizedString>>) {
        for (index in 0 until root.childNodes.length) {
            val element = root.childNodes.item(index) as? Element ?: continue
            val name = element.getAttribute("name")
            if (element.tagName == "string" && name.isNotBlank()) {
                result.getOrPut(name) { ArrayList() } += LocalizedString(locale, fileName, element.textContent ?: "")
            }
        }
    }

    private fun parseXml(file: File): Element = try {
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
        check(root != null && root.tagName == "resources") { "XML 根节点不是 <resources>：${file.absolutePath}" }
        root
    } catch (error: AssertionError) {
        throw error
    } catch (error: Exception) {
        throw AssertionError("XML 解析失败：${file.absolutePath}：${error.message}", error)
    }

    private fun resolveResDir(workingDir: File): File {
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
        return candidates.firstOrNull { File(it, "values").isDirectory }
            ?: throw AssertionError("找不到 values 资源目录（工作目录 ${workingDir.absolutePath}）")
    }

    private companion object {
        const val MAX_RESOLVE_DEPTH = 5
        val NAMED_ICON_COMPONENTS = setOf("AppIconButton", "AppHudPill", "AppFocusIconButton", "SelectionActionBarButton", "AppSearchField")
        val SINGLE_LINE_STRING_LITERAL = Regex("^\"(?:\\\\.|[^\"\\\\])*\"$")
        val NAMED_ARGUMENT_PREFIX = Regex("^\\s*([A-Za-z_][A-Za-z0-9_]*)\\s*=")
        val FUNCTION_DECLARATION = Regex("\\bfun\\s+(?:<[^>\\n]*>\\s*)?(?:[A-Za-z_][A-Za-z0-9_.]*\\.)?([A-Za-z_][A-Za-z0-9_]*)\\s*\\(")
        val PARAMETER_PREFIX = Regex("^(?:@[A-Za-z_][A-Za-z0-9_.]*(?:\\([^)]*\\))?\\s*)*(?:(?:noinline|crossinline|vararg)\\s+)*([A-Za-z_][A-Za-z0-9_]*)\\s*:")
        val R_STRING_REFERENCE = Regex("\\bR\\.string\\.([A-Za-z_][A-Za-z0-9_]*)")
        val IDENTIFIER_ONLY = Regex("^[A-Za-z_][A-Za-z0-9_]*$")
        val IDENTIFIER_TOKEN = Regex("\\b[A-Za-z_][A-Za-z0-9_]*\\b")
        val CLICKABLE_MODIFIER = Regex("\\.(?:clickable|combinedClickable|selectable|toggleable|triStateToggleable|seekPressRepeat)\\s*\\(")
        val COMBINED_CLICKABLE = Regex("\\bcombinedClickable\\s*\\(")
        val ICON_RENDERER = Regex("\\b(?:Icon|Image)\\s*\\(|\\bpainterResource\\s*\\(")
        val NAMED_ICON_CALL = Regex("\\b(?:AppIconButton|AppFocusIconButton|AppHudPill|SelectionActionBarButton)\\s*\\(")
        val VISIBLE_TEXT = Regex("\\b(?:Text|BasicText)\\s*\\(")
        val IGNORED_IDENTIFIERS = setOf(
            "if", "else", "when", "true", "false", "null", "is", "as", "in", "R",
            "stringResource", "pluralStringResource", "this", "it", "by", "return",
        )
    }
}
