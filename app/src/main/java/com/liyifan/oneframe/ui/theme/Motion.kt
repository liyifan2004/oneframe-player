/*
[INPUT]: 依赖 androidx.compose.animation.core（CubicBezierEasing、Easing、SpringSpec、spring）、androidx.compose.ui.unit（Dp、IntSize 与 dp）
[OUTPUT]: 导出 MotionDuration（Micro/Fast/Standard/Comfortable/Entrance/Slow/BreadcrumbScroll 毫秒 token）、MotionEasing（Standard、Emphasized、EmphasizedDecelerate、EmphasizedAccelerate）、MotionSpring（Smooth 弹簧保留）、Motion（micro/short/medium 三档阻尼比 1.0 spring、microSpring<T>/shortSpring<T>/mediumSpring<T> 泛型弹簧工厂、旋转专用 rotation：阻尼比 1.0 / 刚度 250 / 1px 收敛阈值、具名延迟常量 Delay.LoadingIndicatorMs 180ms 与 Delay.BreadcrumbScrollMs 60ms，与 Enter/Exit 进出预设：淡入 + Y 8dp→0、淡出 + Y 0→4dp 用 micro）
[POS]: ui/theme 的动效唯一真相源。新组件使用 Motion.micro(1200)/short(700)/medium(420) 与旋转过渡专用 rotation(250) 无回弹 spring 及进/出预设（进用 short、出用 micro，位移 Y 8→0 与 0→4dp）；类型化动画规格经 Motion.microSpring<T>/shortSpring<T>/mediumSpring<T> 复用同一阻尼比与刚度常量，供 Color、Dp、IntOffset 等非 Float 值使用；延迟阈值经 Motion.Delay 具名常量复用；全部动画经 Compose 动画 API 运行，系统动画时长缩放为 0 时由 MotionDurationScale 直接抵达目标状态；旧 MotionDuration/MotionEasing/MotionSpring.Smooth 保留供 W1–W4 迁移；界面代码不写动画魔法数字、tween 与自定义曲线。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/** 全局动效时长阶梯（毫秒）。legacy 保留，W1–W4 迁移后删除。 */
object MotionDuration {
    /** 120ms：微反馈、加载淡出与 HUD 淡入。 */
    const val Micro: Int = 120

    /** 140ms：退出淡出、选中变色与快捷缩放。 */
    const val Fast: Int = 140

    /** 160ms：标准淡入淡出与悬浮层退出。 */
    const val Standard: Int = 160

    /** 180ms：常规进入、页面淡入与延迟加载指示器出现前的等待阈值。 */
    const val Comfortable: Int = 180

    /** 220ms：页面切换进入与滑入。 */
    const val Entrance: Int = 220

    /** 320ms：缩略图大图淡入。 */
    const val Slow: Int = 320

    /** 60ms：面包屑路径切换后等待布局完成再滚动到末尾。 */
    const val BreadcrumbScroll: Int = 60
}

/** 全局动效缓动 token。legacy 保留，W1–W4 迁移后删除。 */
object MotionEasing {
    /** M3 标准曲线 (0.2, 0, 0, 1)，用于位置与尺寸变化。 */
    val Standard: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** 强减速曲线 (0.23, 1, 0.32, 1)，用于页面转场与进入动画。 */
    val Emphasized: Easing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

    /** M3 Emphasized decelerate (0.05, 0.7, 0.1, 1)，用于进入与展开。 */
    val EmphasizedDecelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

    /** M3 Emphasized accelerate (0.3, 0, 0.8, 0.15)，用于退出与收起。 */
    val EmphasizedAccelerate: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
}

/** 全局弹簧动效 token（可中断的物理过渡）。legacy Smooth 保留，W1–W4 迁移后删除。 */
object MotionSpring {
    /** 柔和落位：卡片与浮层位置过渡。 */
    val Smooth: SpringSpec<Float> = spring(dampingRatio = 0.9f, stiffness = 260f)
}

/** 新三档 spring：阻尼比固定 1.0（无回弹/过冲），stiffness 1200 / 700 / 420。 */
object Motion {
    private const val DAMPING_RATIO: Float = 1f
    private const val STIFFNESS_MICRO: Float = 1200f
    private const val STIFFNESS_SHORT: Float = 700f
    private const val STIFFNESS_MEDIUM: Float = 420f

    /** 约 120ms：按压、开关、选中态、退出、快速状态切换。 */
    val micro: SpringSpec<Float> = microSpring()

    /** 约 180ms：提示进出、底栏显隐、列表项入场、页面转场。 */
    val short: SpringSpec<Float> = shortSpring()

    /** 约 220ms：底部弹层、展开与收回（同一元素）。 */
    val medium: SpringSpec<Float> = mediumSpring()

    /** micro 档泛型弹簧（阻尼比 1.0、stiffness 1200），供 Color、Dp、IntOffset 等非 Float 值复用。 */
    fun <T> microSpring(): SpringSpec<T> = spring(dampingRatio = DAMPING_RATIO, stiffness = STIFFNESS_MICRO)

    /** short 档泛型弹簧（阻尼比 1.0、stiffness 700），供 Color、Dp、IntOffset 等非 Float 值复用。 */
    fun <T> shortSpring(): SpringSpec<T> = spring(dampingRatio = DAMPING_RATIO, stiffness = STIFFNESS_SHORT)

    /** medium 档泛型弹簧（阻尼比 1.0、stiffness 420），供 Color、Dp、IntOffset 等非 Float 值复用。 */
    fun <T> mediumSpring(): SpringSpec<T> = spring(dampingRatio = DAMPING_RATIO, stiffness = STIFFNESS_MEDIUM)

    /**
     * 竖横屏旋转过渡专用 spring：阻尼比 1.0（无回弹/过冲）、刚度 250、1px 收敛阈值，
     * 实测能在 400–600ms 区间连续收敛（常规位移约 456ms）。
     */
    val rotation: SpringSpec<IntSize> = spring(
        dampingRatio = 1f,
        stiffness = 250f,
        visibilityThreshold = IntSize(1, 1),
    )

    /** 具名延迟常量（毫秒）：状态持续超过阈值才显形或滚动，避免瞬时状态闪烁。 */
    object Delay {
        /** 延迟加载指示器出现前的等待阈值。 */
        const val LoadingIndicatorMs: Long = 180L

        /** 面包屑路径切换后等待布局完成再滚动到末尾的延迟。 */
        const val BreadcrumbScrollMs: Long = 60L
    }

    /** 进入预设：淡入 + 位移 Y 8dp→0，用 short。 */
    object Enter {
        val offsetY: Dp = 8.dp
        val spec: SpringSpec<Float> = short
        const val alphaFrom: Float = 0f
        const val alphaTo: Float = 1f
    }

    /** 退出预设：淡出 + 位移 Y 0→4dp，用 micro。 */
    object Exit {
        val offsetY: Dp = 4.dp
        val spec: SpringSpec<Float> = micro
        const val alphaFrom: Float = 1f
        const val alphaTo: Float = 0f
    }
}
