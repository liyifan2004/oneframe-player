/*
[INPUT]: 依赖 JUnit 4、Compose animation.core.SpringSpec、ui.graphics.Color、ui.unit（Dp、IntOffset、dp）与主源码 ui.theme.Motion
[OUTPUT]: 导出 MotionSpringFactoryTest（microSpring/shortSpring/mediumSpring 三档泛型弹簧共享阻尼比 1.0 与 1200/700/420 刚度并支持 Color、Dp、IntOffset 等非 Float 值，且与对应的 Motion.micro/short/medium 常量一致；追加 longSpring<T> 共享阻尼比 1.0 与 260 刚度且与 Motion.long 一致，3 个用例）
[POS]: test/ui/theme 的 Motion 泛型弹簧工厂契约测试。锁定界面转场（IntOffset）、选中描边（Color/Dp）等类型化动画复用同一三档 spring 参数，避免各页面另写弹性曲线。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class MotionSpringFactoryTest {
    @Test
    fun typed_spring_factories_share_the_three_motion_tiers() {
        val colorSpec = Motion.microSpring<Color>()
        assertEquals(1f, colorSpec.dampingRatio, 0.0001f)
        assertEquals(1200f, colorSpec.stiffness, 0.0001f)
        val dpSpec = Motion.shortSpring<androidx.compose.ui.unit.Dp>()
        assertEquals(1f, dpSpec.dampingRatio, 0.0001f)
        assertEquals(700f, dpSpec.stiffness, 0.0001f)
        val offsetSpec = Motion.mediumSpring<IntOffset>()
        assertEquals(1f, offsetSpec.dampingRatio, 0.0001f)
        assertEquals(420f, offsetSpec.stiffness, 0.0001f)
    }

    @Test
    fun float_tiers_and_typed_factories_share_the_same_parameters() {
        assertEquals(Motion.micro.dampingRatio, Motion.microSpring<Float>().dampingRatio, 0.0001f)
        assertEquals(Motion.micro.stiffness, Motion.microSpring<Float>().stiffness, 0.0001f)
        assertEquals(Motion.short.dampingRatio, Motion.shortSpring<Float>().dampingRatio, 0.0001f)
        assertEquals(Motion.short.stiffness, Motion.shortSpring<Float>().stiffness, 0.0001f)
        assertEquals(Motion.medium.dampingRatio, Motion.mediumSpring<Float>().dampingRatio, 0.0001f)
        assertEquals(Motion.medium.stiffness, Motion.mediumSpring<Float>().stiffness, 0.0001f)
        assertEquals(8.dp, Motion.Enter.offsetY)
        assertEquals(4.dp, Motion.Exit.offsetY)
    }

    @Test
    fun long_motion_tier_shares_damping_ratio_and_stiffness_across_factories() {
        val offsetSpec = Motion.longSpring<IntOffset>()
        assertEquals(1f, offsetSpec.dampingRatio, 0.0001f)
        assertEquals(260f, offsetSpec.stiffness, 0.0001f)
        assertEquals(Motion.long.dampingRatio, Motion.longSpring<Float>().dampingRatio, 0.0001f)
        assertEquals(Motion.long.stiffness, Motion.longSpring<Float>().stiffness, 0.0001f)
        assertEquals(Motion.long.stiffness, offsetSpec.stiffness, 0.0001f)
    }
}
