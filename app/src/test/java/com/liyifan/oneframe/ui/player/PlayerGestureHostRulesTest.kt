/*
[INPUT]: 依赖 JUnit 4；依赖主源码 ui.player.resolveSpeedGuideVisibility 与 resolveGestureSeekTarget
[OUTPUT]: 导出 PlayerGestureHostRulesTest（前 5 次临时倍速引导可见与首用判定、相对位移夹取到时长或非负下限 2 个用例）
[POS]: test/ui/player 的手势宿主纯规则单元测试。不依赖 Android 与 Compose，验证引导计数阈值与双击/逐秒位移目标位置夹取。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerGestureHostRulesTest {
    @Test
    fun speed_guide_visibility_shows_first_five_entries_and_marks_first_time() {
        assertEquals(true to true, resolveSpeedGuideVisibility(0))
        assertEquals(true to false, resolveSpeedGuideVisibility(1))
        assertEquals(true to false, resolveSpeedGuideVisibility(4))
        assertEquals(false to false, resolveSpeedGuideVisibility(5))
        assertEquals(false to false, resolveSpeedGuideVisibility(9))
    }

    @Test
    fun gesture_seek_target_clamps_to_duration_or_non_negative_when_unknown() {
        assertEquals(15_000L, resolveGestureSeekTarget(10_000L, 60_000L, 5_000L))
        assertEquals(0L, resolveGestureSeekTarget(2_000L, 60_000L, -5_000L))
        assertEquals(60_000L, resolveGestureSeekTarget(58_000L, 60_000L, 10_000L))
        assertEquals(12_000L, resolveGestureSeekTarget(2_000L, 0L, 10_000L))
        assertEquals(0L, resolveGestureSeekTarget(2_000L, 0L, -5_000L))
    }
}
