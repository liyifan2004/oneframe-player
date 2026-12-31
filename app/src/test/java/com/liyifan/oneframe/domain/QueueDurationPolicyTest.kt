/*
[INPUT]: 依赖 JUnit 4 与同包 domain.QueueDurationPolicy、domain.QueueDurationSummary
[OUTPUT]: 导出 QueueDurationPolicyTest（空队列无条目、单项等于该项时长、多项求和覆盖全部条目、30 条长队列覆盖全部条目、超过 1 小时取小时与分钟、59 分 59 秒与 1 小时边界、未知时长条目按已知项求和并计数、全部未知时总时长为零且未知计数正确、毫秒不足一秒向下截断，共 9 个用例）
[POS]: domain 层的队列总时长纯规则单元测试。锁定 QueueDurationPolicy.summarize 的求和、小时/分钟/秒拆分与未知时长计数，供 QueueSheetContent 顶部总时长显示直接消费。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueDurationPolicyTest {
    @Test
    fun empty_queue_has_no_items() {
        val summary = QueueDurationPolicy.summarize(emptyList())
        assertEquals(0L, summary.totalKnownMs)
        assertEquals(0, summary.knownCount)
        assertEquals(0, summary.unknownCount)
        assertEquals(0, summary.itemCount)
        assertFalse(summary.hasItems)
    }

    @Test
    fun single_item_total_equals_item_duration() {
        val summary = QueueDurationPolicy.summarize(listOf(2_535_000L))
        assertEquals(2_535_000L, summary.totalKnownMs)
        assertEquals(1, summary.knownCount)
        assertEquals(0, summary.unknownCount)
        assertTrue(summary.hasItems)
        assertFalse(summary.showsHours)
        assertEquals(42, summary.minutes)
        assertEquals(15, summary.seconds)
    }

    @Test
    fun multiple_items_sum_all_durations() {
        val summary = QueueDurationPolicy.summarize(listOf(60_000L, 90_000L, 120_000L))
        assertEquals(270_000L, summary.totalKnownMs)
        assertEquals(3, summary.knownCount)
        assertFalse(summary.showsHours)
        assertEquals(4, summary.minutes)
        assertEquals(30, summary.seconds)
    }

    @Test
    fun long_queue_sums_every_item_beyond_visible_rows() {
        val durations = List(30) { 60_000L }
        val summary = QueueDurationPolicy.summarize(durations)
        assertEquals(1_800_000L, summary.totalKnownMs)
        assertEquals(30, summary.knownCount)
        assertFalse(summary.showsHours)
        assertEquals(30, summary.minutes)
        assertEquals(0, summary.seconds)
    }

    @Test
    fun over_one_hour_formats_hours_and_minutes() {
        val summary = QueueDurationPolicy.summarize(
            listOf(5_400_000L, 4_320_000L, 3_600_000L),
        )
        assertEquals(13_320_000L, summary.totalKnownMs)
        assertTrue(summary.showsHours)
        assertEquals(3, summary.hours)
        assertEquals(42, summary.minutes)
        assertEquals(0, summary.seconds)
    }

    @Test
    fun boundary_below_and_at_one_hour() {
        val below = QueueDurationPolicy.summarize(listOf(3_599_000L))
        assertFalse(below.showsHours)
        assertEquals(59, below.minutes)
        assertEquals(59, below.seconds)

        val atHour = QueueDurationPolicy.summarize(listOf(3_600_000L))
        assertTrue(atHour.showsHours)
        assertEquals(1, atHour.hours)
        assertEquals(0, atHour.minutes)
    }

    @Test
    fun unknown_durations_sum_known_items_and_count_unknown() {
        val summary = QueueDurationPolicy.summarize(listOf(60_000L, 0L, 90_000L, -1L))
        assertEquals(150_000L, summary.totalKnownMs)
        assertEquals(2, summary.knownCount)
        assertEquals(2, summary.unknownCount)
        assertEquals(4, summary.itemCount)
        assertFalse(summary.showsHours)
        assertEquals(2, summary.minutes)
        assertEquals(30, summary.seconds)
    }

    @Test
    fun all_unknown_items_still_have_items_with_zero_known_total() {
        val summary = QueueDurationPolicy.summarize(listOf(0L, 0L))
        assertTrue(summary.hasItems)
        assertEquals(0L, summary.totalKnownMs)
        assertEquals(0, summary.knownCount)
        assertEquals(2, summary.unknownCount)
        assertFalse(summary.showsHours)
        assertEquals(0, summary.minutes)
        assertEquals(0, summary.seconds)
    }

    @Test
    fun sub_second_remainders_are_truncated() {
        val summary = QueueDurationPolicy.summarize(listOf(61_900L, 58_100L))
        assertEquals(120_000L, summary.totalKnownMs)
        assertEquals(2, summary.minutes)
        assertEquals(0, summary.seconds)
    }
}
