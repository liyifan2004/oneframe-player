/*
[INPUT]: 不依赖任何模块，仅使用 Kotlin 标准库
[OUTPUT]: 导出 NumeralOrder（阿拉伯数字与中文数字统一按数值比较的自然排序比较器）及纯函数 parseChineseNumeral（中文数字串解析为 Long，无法解析返回 null）
[POS]: domain 层的数字自然排序规则，供 MediaBrowsePolicy 的「自然排序（数字）」与 HomeLibraryPolicy 收藏分组使用。连续阿拉伯数字与连续中文数字（零〇一二两三四五六七八九十百千万亿）均按解析数值比较，同值按原文字比较，单个中文数字后紧跟量词/虚词时不视为数字，无法解析的片段回退为文字比较。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

private const val DIGIT_ZERO = 0
private const val DIGIT_ONE = 1
private const val DIGIT_TWO = 2
private const val DIGIT_THREE = 3
private const val DIGIT_FOUR = 4
private const val DIGIT_FIVE = 5
private const val DIGIT_SIX = 6
private const val DIGIT_SEVEN = 7
private const val DIGIT_EIGHT = 8
private const val DIGIT_NINE = 9

private const val DECIMAL_BASE = 10L
private const val ZERO_VALUE = 0L
private const val ONE_VALUE = 1L
private const val TEN_VALUE = 10L
private const val HUNDRED_VALUE = 100L
private const val THOUSAND_VALUE = 1_000L
private const val TEN_THOUSAND_VALUE = 10_000L
private const val HUNDRED_MILLION_VALUE = 100_000_000L

private const val ASCII_ZERO = '0'
private const val ASCII_NINE = '9'
private const val ZERO_CHAR = '零'
private const val ZERO_ALT_CHAR = '〇'

private val CHINESE_NUMERAL_CHARS: Set<Char> =
    setOf('零', '〇', '一', '二', '两', '三', '四', '五', '六', '七', '八', '九', '十', '百', '千', '万', '亿')

private val QUANTIFIER_FOLLOWERS: Set<Char> = setOf('起', '个', '次', '样', '些', '点', '般')

private val DIGIT_VALUES: Map<Char, Long> = mapOf(
    '零' to DIGIT_ZERO.toLong(),
    '〇' to DIGIT_ZERO.toLong(),
    '一' to DIGIT_ONE.toLong(),
    '二' to DIGIT_TWO.toLong(),
    '两' to DIGIT_TWO.toLong(),
    '三' to DIGIT_THREE.toLong(),
    '四' to DIGIT_FOUR.toLong(),
    '五' to DIGIT_FIVE.toLong(),
    '六' to DIGIT_SIX.toLong(),
    '七' to DIGIT_SEVEN.toLong(),
    '八' to DIGIT_EIGHT.toLong(),
    '九' to DIGIT_NINE.toLong(),
)

private val SMALL_UNITS: Map<Char, Long> = mapOf(
    '十' to TEN_VALUE,
    '百' to HUNDRED_VALUE,
    '千' to THOUSAND_VALUE,
)

private val LARGE_UNITS: Map<Char, Long> = mapOf(
    '万' to TEN_THOUSAND_VALUE,
    '亿' to HUNDRED_MILLION_VALUE,
)

private sealed interface Token {
    data class Number(val value: String, val raw: String) : Token
    data class Text(val char: Char) : Token
}

/**
 * 纯函数：解析连续中文数字串，无法解析返回 null。
 * 支持逐位写法（一〇二 = 102）、带单位写法（十二 = 12、一百零五 = 105、两千零二十 = 2020）、
 * 万/亿层叠；非法组合（连续单位越级、孤立高级单位、溢出错位）返回 null。
 */
fun parseChineseNumeral(raw: String): Long? {
    if (raw.isEmpty()) return null
    val hasUnit = raw.any { it in SMALL_UNITS || it in LARGE_UNITS }
    if (!hasUnit) return parsePositional(raw)
    return UnitNumeralParser().parse(raw)
}

private fun parsePositional(raw: String): Long? {
    var value = ZERO_VALUE
    for (char in raw) {
        val digit = DIGIT_VALUES[char] ?: return null
        value = safeMultiply(value, DECIMAL_BASE) ?: return null
        value = safeAdd(value, digit) ?: return null
    }
    return value
}

private class UnitNumeralParser {
    private var total = ZERO_VALUE
    private var section = ZERO_VALUE
    private var pendingDigit: Long? = null
    private var lastSmallUnit = Long.MAX_VALUE
    private var zeroSeen = false

    fun parse(raw: String): Long? {
        for (char in raw) {
            if (!consume(char)) return null
        }
        val tail = pendingDigit ?: ZERO_VALUE
        section = safeAdd(section, tail) ?: return null
        return safeAdd(total, section)
    }

    private fun consume(char: Char): Boolean {
        if (char == ZERO_CHAR || char == ZERO_ALT_CHAR) return consumeZero()
        val digit = DIGIT_VALUES[char]
        if (digit != null) return consumeDigit(digit)
        val smallUnit = SMALL_UNITS[char]
        if (smallUnit != null) return consumeSmallUnit(smallUnit)
        val largeUnit = LARGE_UNITS[char] ?: return false
        return consumeLargeUnit(largeUnit)
    }

    private fun consumeZero(): Boolean {
        if (pendingDigit != null || zeroSeen) return false
        if (total == ZERO_VALUE && section == ZERO_VALUE) return false
        zeroSeen = true
        return true
    }

    private fun consumeDigit(digit: Long): Boolean {
        if (pendingDigit != null) return false
        pendingDigit = digit
        zeroSeen = false
        return true
    }

    private fun consumeSmallUnit(multiplier: Long): Boolean {
        if (multiplier >= lastSmallUnit) return false
        val digitValue = pendingDigit ?: if (multiplier == TEN_VALUE) ONE_VALUE else return false
        val placed = safeMultiply(digitValue, multiplier) ?: return false
        section = safeAdd(section, placed) ?: return false
        pendingDigit = null
        lastSmallUnit = multiplier
        zeroSeen = false
        return true
    }

    private fun consumeLargeUnit(multiplier: Long): Boolean {
        val currentSection = safeAdd(section, pendingDigit ?: ZERO_VALUE) ?: return false
        if (currentSection == ZERO_VALUE) return false
        val nextTotal = if (multiplier == TEN_THOUSAND_VALUE) {
            val grouped = safeMultiply(currentSection, multiplier) ?: return false
            safeAdd(total, grouped) ?: return false
        } else {
            val combined = safeAdd(total, currentSection) ?: return false
            safeMultiply(combined, multiplier) ?: return false
        }
        total = nextTotal
        section = ZERO_VALUE
        pendingDigit = null
        lastSmallUnit = Long.MAX_VALUE
        zeroSeen = false
        return true
    }
}

private fun safeAdd(first: Long, second: Long): Long? = try {
    Math.addExact(first, second)
} catch (_: ArithmeticException) {
    null
}

private fun safeMultiply(first: Long, second: Long): Long? = try {
    Math.multiplyExact(first, second)
} catch (_: ArithmeticException) {
    null
}

private fun tokenize(text: String): List<Token> {
    val tokens = ArrayList<Token>()
    var index = 0
    while (index < text.length) {
        index = appendTokens(text, index, tokens)
    }
    return tokens
}

private fun appendTokens(text: String, start: Int, tokens: MutableList<Token>): Int {
    val char = text[start]
    return when {
        char in ASCII_ZERO..ASCII_NINE -> appendArabicTokens(text, start, tokens)
        char in CHINESE_NUMERAL_CHARS -> appendChineseTokens(text, start, tokens)
        else -> {
            tokens.add(Token.Text(char))
            start + 1
        }
    }
}

private fun appendArabicTokens(text: String, start: Int, tokens: MutableList<Token>): Int {
    var end = start
    while (end < text.length && text[end] in ASCII_ZERO..ASCII_NINE) end++
    val raw = text.substring(start, end)
    val normalized = raw.trimStart('0').ifEmpty { "0" }
    tokens.add(Token.Number(value = normalized, raw = raw))
    return end
}

private fun appendChineseTokens(text: String, start: Int, tokens: MutableList<Token>): Int {
    var end = start
    while (end < text.length && text[end] in CHINESE_NUMERAL_CHARS) end++
    val raw = text.substring(start, end)
    val nextChar = text.getOrNull(end)
    val excluded = raw.length == 1 && nextChar != null && nextChar in QUANTIFIER_FOLLOWERS
    val parsed = if (excluded) null else parseChineseNumeral(raw)
    if (parsed != null) {
        tokens.add(Token.Number(value = parsed.toString(), raw = raw))
    } else {
        for (cursor in start until end) tokens.add(Token.Text(text[cursor]))
    }
    return end
}

private fun compareToken(first: Token, second: Token): Int = when {
    first is Token.Number && second is Token.Number -> compareNumberTokens(first, second)
    first is Token.Number -> -1
    second is Token.Number -> 1
    else -> {
        val firstChar = (first as Token.Text).char.lowercaseChar()
        val secondChar = (second as Token.Text).char.lowercaseChar()
        firstChar.compareTo(secondChar)
    }
}

private fun compareNumberTokens(first: Token.Number, second: Token.Number): Int {
    if (first.value.length != second.value.length) return first.value.length - second.value.length
    val valueComparison = first.value.compareTo(second.value)
    return if (valueComparison != 0) valueComparison else first.raw.compareTo(second.raw)
}

object NumeralOrder : Comparator<String> {
    override fun compare(first: String, second: String): Int {
        val firstTokens = tokenize(first)
        val secondTokens = tokenize(second)
        val common = minOf(firstTokens.size, secondTokens.size)
        for (index in 0 until common) {
            val result = compareToken(firstTokens[index], secondTokens[index])
            if (result != 0) return result
        }
        return firstTokens.size - secondTokens.size
    }
}
