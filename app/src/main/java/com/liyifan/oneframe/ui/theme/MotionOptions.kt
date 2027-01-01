/*
[INPUT]: 依赖 androidx.compose.animation.core.SpringSpec、androidx.compose.runtime.compositionLocalOf、androidx.compose.ui.unit（Dp、IntOffset）与同包 Motion 四档 spring 及进出预设
[OUTPUT]: 导出 MotionOptions（enhancedMotionEnabled 与 longMotionEnabled 两个默认关闭的动效开关值）、MotionTransitionSpec（关键转场进出淡入淡出规格、位移幅度与横向滑动泛型弹簧规格）、MotionPolicy.resolve（按开关组合解析转场规格）与 LocalMotionOptions CompositionLocal（默认 MotionOptions()）
[POS]: ui/theme 的关键转场可选动效决策层，唯一消费方为设置页二级页转场。默认关闭时与 Motion.Enter/Motion.Exit 及 short/micro 泛型弹簧逐字段一致；开启「增强动效」取 Q7 动效规范明显档（进 medium 420 / 出 short 700，位移 16dp / 8dp）；开启「长动效」取 motionLong 档（进 long 260 / 出 medium 420）；两档叠加时长取 long/medium 且位移取增强档 16dp / 8dp。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import androidx.compose.animation.core.SpringSpec
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset

/** 两个默认关闭的动效选项：增强动效（明显档时长与位移）与长动效（motionLong 档），可同时开启。 */
data class MotionOptions(
    val enhancedMotionEnabled: Boolean = false,
    val longMotionEnabled: Boolean = false,
)

/** 关键转场解析结果：淡入淡出规格、进位移出位移与横向滑动泛型弹簧规格。 */
data class MotionTransitionSpec(
    val enterSpec: SpringSpec<Float>,
    val exitSpec: SpringSpec<Float>,
    val enterOffsetY: Dp,
    val exitOffsetY: Dp,
    val enterSlideSpec: SpringSpec<IntOffset>,
    val exitSlideSpec: SpringSpec<IntOffset>,
)

/** 按动效选项解析关键转场规格；默认关闭返回与既有 Enter/Exit 预设完全相同的值。 */
object MotionPolicy {
    fun resolve(options: MotionOptions): MotionTransitionSpec {
        val enhanced = options.enhancedMotionEnabled
        val enterOffsetY = if (enhanced) Motion.Enhanced.enterOffsetY else Motion.Enter.offsetY
        val exitOffsetY = if (enhanced) Motion.Enhanced.exitOffsetY else Motion.Exit.offsetY
        return when {
            options.longMotionEnabled -> MotionTransitionSpec(
                enterSpec = Motion.long,
                exitSpec = Motion.medium,
                enterOffsetY = enterOffsetY,
                exitOffsetY = exitOffsetY,
                enterSlideSpec = Motion.longSpring(),
                exitSlideSpec = Motion.mediumSpring(),
            )
            enhanced -> MotionTransitionSpec(
                enterSpec = Motion.medium,
                exitSpec = Motion.short,
                enterOffsetY = enterOffsetY,
                exitOffsetY = exitOffsetY,
                enterSlideSpec = Motion.mediumSpring(),
                exitSlideSpec = Motion.shortSpring(),
            )
            else -> MotionTransitionSpec(
                enterSpec = Motion.Enter.spec,
                exitSpec = Motion.Exit.spec,
                enterOffsetY = Motion.Enter.offsetY,
                exitOffsetY = Motion.Exit.offsetY,
                enterSlideSpec = Motion.shortSpring(),
                exitSlideSpec = Motion.microSpring(),
            )
        }
    }
}

/** 动效选项 CompositionLocal：默认两开关关闭，由应用根组合按设置值注入。 */
val LocalMotionOptions = compositionLocalOf { MotionOptions() }
