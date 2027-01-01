/*
[INPUT]: 依赖 JUnit 4 与主源码 ui.theme（Motion、MotionOptions、MotionPolicy、MotionTransitionSpec）
[OUTPUT]: 导出 MotionOptionsTest（默认关闭与既有 Enter/Exit 预设和 short/micro 弹簧逐字段一致、增强动效取明显档 medium/short 与 16dp/8dp、长动效取 motionLong 档 long/medium、两档叠加叠加时长与位移、四档临界阻尼 spring 95% 收敛时长 137/179/231/294ms 数值锁定，5 个用例）
[POS]: test/ui/theme 的 Q18 动效可选项契约测试。锁定默认关闭态与 v0.11.55 行为一致与开启后时长位移按 Q7 动效规范取值，防止开关解析漂移或默认态悄然改值。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import androidx.compose.animation.core.SpringSpec
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import kotlin.math.exp
import kotlin.math.roundToLong
import kotlin.math.sqrt

class MotionOptionsTest {
    @Test
    fun default_options_match_current_enter_exit_presets_exactly() {
        assertFalse(MotionOptions().enhancedMotionEnabled)
        assertFalse(MotionOptions().longMotionEnabled)
        val resolved = MotionPolicy.resolve(MotionOptions())

        assertSameSpring(Motion.Enter.spec, resolved.enterSpec)
        assertSameSpring(Motion.Exit.spec, resolved.exitSpec)
        assertSameSpring(Motion.shortSpring<IntOffset>(), resolved.enterSlideSpec)
        assertSameSpring(Motion.microSpring<IntOffset>(), resolved.exitSlideSpec)
        assertEquals(Motion.Enter.offsetY, resolved.enterOffsetY)
        assertEquals(Motion.Exit.offsetY, resolved.exitOffsetY)
        assertEquals(8.dp, resolved.enterOffsetY)
        assertEquals(4.dp, resolved.exitOffsetY)
        assertEquals(700f, resolved.enterSpec.stiffness, 0.0001f)
        assertEquals(1200f, resolved.exitSpec.stiffness, 0.0001f)
    }

    @Test
    fun enhanced_motion_uses_obvious_tier_duration_and_displacement() {
        val resolved = MotionPolicy.resolve(MotionOptions(enhancedMotionEnabled = true))

        assertSameSpring(Motion.medium, resolved.enterSpec)
        assertSameSpring(Motion.short, resolved.exitSpec)
        assertSameSpring(Motion.mediumSpring<IntOffset>(), resolved.enterSlideSpec)
        assertSameSpring(Motion.shortSpring<IntOffset>(), resolved.exitSlideSpec)
        assertEquals(420f, resolved.enterSpec.stiffness, 0.0001f)
        assertEquals(700f, resolved.exitSpec.stiffness, 0.0001f)
        assertEquals(16.dp, resolved.enterOffsetY)
        assertEquals(8.dp, resolved.exitOffsetY)
    }

    @Test
    fun long_motion_uses_motion_long_tier_and_keeps_default_displacement() {
        val resolved = MotionPolicy.resolve(MotionOptions(longMotionEnabled = true))

        assertSameSpring(Motion.long, resolved.enterSpec)
        assertSameSpring(Motion.medium, resolved.exitSpec)
        assertSameSpring(Motion.longSpring<IntOffset>(), resolved.enterSlideSpec)
        assertSameSpring(Motion.mediumSpring<IntOffset>(), resolved.exitSlideSpec)
        assertEquals(260f, resolved.enterSpec.stiffness, 0.0001f)
        assertEquals(420f, resolved.exitSpec.stiffness, 0.0001f)
        assertEquals(1f, resolved.enterSpec.dampingRatio, 0.0001f)
        assertEquals(8.dp, resolved.enterOffsetY)
        assertEquals(4.dp, resolved.exitOffsetY)
    }

    @Test
    fun enhanced_and_long_motion_options_stack() {
        val resolved = MotionPolicy.resolve(
            MotionOptions(enhancedMotionEnabled = true, longMotionEnabled = true),
        )

        assertSameSpring(Motion.long, resolved.enterSpec)
        assertSameSpring(Motion.medium, resolved.exitSpec)
        assertSameSpring(Motion.longSpring<IntOffset>(), resolved.enterSlideSpec)
        assertSameSpring(Motion.mediumSpring<IntOffset>(), resolved.exitSlideSpec)
        assertEquals(16.dp, resolved.enterOffsetY)
        assertEquals(8.dp, resolved.exitOffsetY)
        assertFalse("长动效退场不得慢于进场", resolved.exitSpec.stiffness < resolved.enterSpec.stiffness)
    }

    @Test
    fun motion_tiers_converge_to_95_percent_at_spec_durations() {
        assertEquals(137L, convergenceMs(Motion.micro))
        assertEquals(179L, convergenceMs(Motion.short))
        assertEquals(231L, convergenceMs(Motion.medium))
        assertEquals(294L, convergenceMs(Motion.long))
        assertEquals(1f, Motion.long.dampingRatio, 0.0001f)
    }

    private fun assertSameSpring(expected: SpringSpec<*>, actual: SpringSpec<*>) {
        assertEquals(expected.dampingRatio, actual.dampingRatio, 0.0001f)
        assertEquals(expected.stiffness, actual.stiffness, 0.0001f)
    }

    /** 临界阻尼阶跃响应 s(t) = 1 - (1 + ωt)e^(-ωt)，二分求 s(t) = 0.95 的毫秒时长。 */
    private fun convergenceMs(spec: SpringSpec<Float>): Long {
        val omega = sqrt(spec.stiffness.toDouble())
        var low = 0.0
        var high = 2.0
        repeat(80) {
            val mid = (low + high) / 2.0
            val progress = 1.0 - (1.0 + omega * mid) * exp(-omega * mid)
            if (progress < 0.95) low = mid else high = mid
        }
        return ((low + high) / 2.0 * 1000.0).roundToLong()
    }
}
