/*
[INPUT]: 依赖 JUnit 4；依赖主源码 domain.NumeralOrder 与 domain.parseChineseNumeral
[OUTPUT]: 导出 NumeralOrderTest（阿拉伯数字与中文数字统一数值排序、中文数字解析、同值原文字兜底、无法解析回退与量词排除测试）
[POS]: domain 层 F-33 中文数字自然排序的单元测试。锁定第1集/第一集/第十集/第100集、一百零五、一〇二、混合写法、同值不同写法、解析失败回退与量词排除。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NumeralOrderTest {
    private fun sorted(names: List<String>): List<String> = names.sortedWith(NumeralOrder)

    @Test
    fun sorts_mixed_chinese_and_arabic_episodes_by_number() {
        val names = listOf("第100集", "第十集", "第一集", "第1集")
        assertEquals(listOf("第1集", "第一集", "第十集", "第100集"), sorted(names))
    }

    @Test
    fun sorts_hundreds_with_zero_placeholder() {
        assertEquals(105L, parseChineseNumeral("一百零五"))
        assertEquals(
            listOf("第一百集", "第一百零五集", "第一百零六集"),
            sorted(listOf("第一百零六集", "第一百零五集", "第一百集")),
        )
    }

    @Test
    fun sorts_positional_digit_sequence() {
        assertEquals(102L, parseChineseNumeral("一〇二"))
        assertEquals(
            listOf("第一〇集", "第一〇二集", "第一〇三集"),
            sorted(listOf("第一〇三集", "第一〇二集", "第一〇集")),
        )
    }

    @Test
    fun sorts_arabic_and_chinese_numerals_together() {
        val names = listOf("第十集", "第2集", "第一百零五集", "第100集", "第一集")
        assertEquals(
            listOf("第一集", "第2集", "第十集", "第100集", "第一百零五集"),
            sorted(names),
        )
    }

    @Test
    fun equal_numeric_values_tie_break_by_raw_text() {
        assertTrue(NumeralOrder.compare("ep01.mp4", "ep1.mp4") < 0)
        assertTrue(NumeralOrder.compare("第10集", "第十集") < 0)
        assertTrue(NumeralOrder.compare("第105集", "第一百零五集") < 0)
        assertEquals(
            listOf("第10集", "第十集"),
            sorted(listOf("第十集", "第10集")),
        )
        assertEquals(0, NumeralOrder.compare("第一百零五集", "第一百零五集"))
    }

    @Test
    fun unparseable_chinese_segment_falls_back_to_text_compare() {
        assertNull(parseChineseNumeral("十十"))
        assertNull(parseChineseNumeral("百"))
        assertNull(parseChineseNumeral("百百"))
        assertNull(parseChineseNumeral("十百"))
        assertEquals(0, NumeralOrder.compare("a十十", "a十十"))
        assertEquals(listOf("a九", "a十十"), sorted(listOf("a十十", "a九")))
    }

    @Test
    fun single_chinese_digit_followed_by_quantifier_is_not_a_number() {
        // 「一起」「一个」中的「一」不视为数字，回退文字比较；「九集」仍解析为 9，数字优先于文字。
        assertTrue(NumeralOrder.compare("一起.mp4", "九集.mp4") > 0)
        assertTrue(NumeralOrder.compare("一个.mp4", "1.mp4") > 0)
        // 「一路」的「一」后面不是量词，仍按数字 1 比较，排在文字「一起」之前。
        assertTrue(NumeralOrder.compare("一路.mp4", "一起.mp4") < 0)
        // 「第一集」后面是「集」不是量词，仍按数字 1 比较。
        assertTrue(NumeralOrder.compare("第一集", "第十集") < 0)
    }

    @Test
    fun parses_chinese_numerals_with_units() {
        assertEquals(12L, parseChineseNumeral("十二"))
        assertEquals(2L, parseChineseNumeral("两"))
        assertEquals(10L, parseChineseNumeral("十"))
        assertEquals(100L, parseChineseNumeral("一百零"))
        assertEquals(2_020L, parseChineseNumeral("两千零二十"))
        assertEquals(100_000L, parseChineseNumeral("十万"))
        assertEquals(100_020_000L, parseChineseNumeral("一亿两万"))
        assertEquals(120_000_000L, parseChineseNumeral("一亿两千万"))
        assertEquals(0L, parseChineseNumeral("零"))
        assertEquals(123L, parseChineseNumeral("一二三"))
        assertNull(parseChineseNumeral(""))
        assertNull(parseChineseNumeral("一百零零五"))
    }

    @Test
    fun large_arabic_numbers_compare_by_value() {
        assertTrue(
            NumeralOrder.compare(
                "ep99999999999999999999.mp4",
                "ep100000000000000000000.mp4",
            ) < 0,
        )
        assertTrue(NumeralOrder.compare("第一百集", "第99集") > 0)
    }
}
