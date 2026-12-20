/*
[INPUT]: 依赖 androidx.compose.animation（EnterTransition、ExitTransition、fadeIn、fadeOut、slideInVertically、slideOutVertically）、androidx.compose.animation.core.SpringSpec、androidx.compose.runtime.Composable、androidx.compose.ui.unit.IntOffset、androidx.navigation（NavBackStackEntry、NavGraphBuilder、compose.composable）
[OUTPUT]: 导出 internal PageTransitions（enterPageTransition/exitPageTransition 进出转场组合与位移弹簧规格）与 internal NavGraphBuilder.rootTabComposable
[POS]: ui/navigation 的页面转场规格层。AppNavHost 绑定 Motion.Enter/Motion.Exit 弹簧预设与 8dp/4dp 位移并经 PageTransitions 组合淡入淡出与 Y 轴位移，NavHost 与四个页签根路由共用同一套转场，无缩放无 tween。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable

internal class PageTransitions(
    private val enterOffsetPx: Int,
    private val exitOffsetPx: Int,
    private val enterSpec: SpringSpec<Float>,
    private val exitSpec: SpringSpec<Float>,
) {
    private val enterSlideSpec: SpringSpec<IntOffset> = SpringSpec(
        dampingRatio = enterSpec.dampingRatio,
        stiffness = enterSpec.stiffness,
    )
    private val exitSlideSpec: SpringSpec<IntOffset> = SpringSpec(
        dampingRatio = exitSpec.dampingRatio,
        stiffness = exitSpec.stiffness,
    )

    /** 页面进入转场：淡入 + 位移 Y 8dp→0（Motion.Enter，short spring）。 */
    fun enterPageTransition(): EnterTransition = fadeIn(animationSpec = enterSpec) +
        slideInVertically(animationSpec = enterSlideSpec) { enterOffsetPx }

    /** 页面退出转场：淡出 + 位移 Y 0→4dp（Motion.Exit，micro spring）。 */
    fun exitPageTransition(): ExitTransition = fadeOut(animationSpec = exitSpec) +
        slideOutVertically(animationSpec = exitSlideSpec) { exitOffsetPx }
}

/** 页签根页面转场：同一进出预设，不下滑，下钻页面沿用 NavHost 转场。 */
internal fun NavGraphBuilder.rootTabComposable(
    route: String,
    transitions: PageTransitions,
    content: @Composable (NavBackStackEntry) -> Unit,
) {
    composable(
        route = route,
        enterTransition = { transitions.enterPageTransition() },
        exitTransition = { transitions.exitPageTransition() },
        popEnterTransition = { transitions.enterPageTransition() },
        popExitTransition = { transitions.exitPageTransition() },
    ) { entry -> content(entry) }
}
