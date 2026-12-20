/*
[INPUT]: 依赖 JUnit 4；依赖主源码 PlayerGestureZone
[OUTPUT]: 导出 PlayerGestureZoneTest（三等分区域判定、边界、异常宽度与 NaN 测试）
[POS]: ui/player/gesture 的屏幕三区边界单元测试。锁定左区 [0, 1/3)、中区 [1/3, 2/3)、右区 [2/3, width] 的归属。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player.gesture

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerGestureZoneTest {
    @Test
    fun fromX_splitsWidthIntoThreeEqualZones() {
        assertEquals(PlayerGestureZone.LEFT, PlayerGestureZone.fromX(0f, 300f))
        assertEquals(PlayerGestureZone.LEFT, PlayerGestureZone.fromX(99.9f, 300f))
        assertEquals(PlayerGestureZone.CENTER, PlayerGestureZone.fromX(100f, 300f))
        assertEquals(PlayerGestureZone.CENTER, PlayerGestureZone.fromX(150f, 300f))
        assertEquals(PlayerGestureZone.CENTER, PlayerGestureZone.fromX(199.9f, 300f))
        assertEquals(PlayerGestureZone.RIGHT, PlayerGestureZone.fromX(200f, 300f))
        assertEquals(PlayerGestureZone.RIGHT, PlayerGestureZone.fromX(300f, 300f))
    }

    @Test
    fun fromX_scalesWithActualWidthInAnyOrientation() {
        assertEquals(PlayerGestureZone.LEFT, PlayerGestureZone.fromX(399f, 1200f))
        assertEquals(PlayerGestureZone.CENTER, PlayerGestureZone.fromX(400f, 1200f))
        assertEquals(PlayerGestureZone.CENTER, PlayerGestureZone.fromX(799f, 1200f))
        assertEquals(PlayerGestureZone.RIGHT, PlayerGestureZone.fromX(800f, 1200f))
        assertEquals(PlayerGestureZone.LEFT, PlayerGestureZone.fromX(10f, 100f))
        assertEquals(PlayerGestureZone.CENTER, PlayerGestureZone.fromX(50f, 100f))
        assertEquals(PlayerGestureZone.RIGHT, PlayerGestureZone.fromX(90f, 100f))
    }

    @Test
    fun fromX_clampsOutOfBoundsCoordinatesToOuterZones() {
        assertEquals(PlayerGestureZone.LEFT, PlayerGestureZone.fromX(-20f, 300f))
        assertEquals(PlayerGestureZone.RIGHT, PlayerGestureZone.fromX(500f, 300f))
    }

    @Test
    fun fromX_fallsBackToCenterForInvalidInput() {
        assertEquals(PlayerGestureZone.CENTER, PlayerGestureZone.fromX(10f, 0f))
        assertEquals(PlayerGestureZone.CENTER, PlayerGestureZone.fromX(10f, -5f))
        assertEquals(PlayerGestureZone.CENTER, PlayerGestureZone.fromX(Float.NaN, 300f))
        assertEquals(PlayerGestureZone.CENTER, PlayerGestureZone.fromX(10f, Float.NaN))
    }
}
