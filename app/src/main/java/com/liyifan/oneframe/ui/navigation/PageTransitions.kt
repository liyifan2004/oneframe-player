/*
[INPUT]: 依赖 androidx.compose.animation（AnimatedContentScope、EnterTransition、ExitTransition、fadeIn、fadeOut、slideInVertically、slideOutVertically）、androidx.compose.animation.core.SpringSpec、androidx.compose.runtime.Composable、androidx.compose.ui.unit.IntOffset、androidx.navigation（NavBackStackEntry、NavGraphBuilder、compose.composable）、ui.theme.Motion 与同包 Routes
[OUTPUT]: 导出 internal PageTransitions（enterPageTransition/exitPageTransition 位移转场、enterRootTabTransition/exitRootTabTransition 纯淡入淡出转场、isPlayerRoutePair 起止路由是否涉及播放页判断、enterRouteTransition/exitRouteTransition 按路由对选择淡入淡出或传入页面转场与位移弹簧规格）与 internal NavGraphBuilder.rootTabComposable（内容槽接收 AnimatedContentScope）
[POS]: ui/navigation 的页面转场规格层。AppNavHost 绑定 Motion.Enter/Motion.Exit 弹簧预设与 8dp/4dp 位移并经 PageTransitions 组合淡入淡出与 Y 轴位移，位移规格经 Motion.shortSpring<IntOffset>() 与 Motion.microSpring<IntOffset>() 生成；下钻页面使用位移转场；播放页与任意页面之间由共享容器承载位移，isPlayerRoutePair 为真时 AppNavHost 只做淡入淡出、不做纵向位移；四个页签根路由经 enterRootTabTransition/exitRootTabTransition 只做淡入淡出、不做纵向位移，无缩放无 tween。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.navigation

import androidx.compose.animation.AnimatedContentScope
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
import com.liyifan.oneframe.ui.theme.Motion

internal class PageTransitions(
    private val enterOffsetPx: Int,
    private val exitOffsetPx: Int,
    private val enterSpec: SpringSpec<Float>,
    private val exitSpec: SpringSpec<Float>,
) {
    /** 页面进入转场：淡入 + 位移 Y 8dp→0（Motion.Enter，short spring）。 */
    fun enterPageTransition(): EnterTransition = fadeIn(animationSpec = enterSpec) +
        slideInVertically(animationSpec = Motion.shortSpring<IntOffset>()) { enterOffsetPx }

    /** 页面退出转场：淡出 + 位移 Y 0→4dp（Motion.Exit，micro spring）。 */
    fun exitPageTransition(): ExitTransition = fadeOut(animationSpec = exitSpec) +
        slideOutVertically(animationSpec = Motion.microSpring<IntOffset>()) { exitOffsetPx }

    /** 页签根页面进入转场：仅淡入（Motion.Enter，无位移），底栏与侧栏保持原位。 */
    fun enterRootTabTransition(): EnterTransition = fadeIn(animationSpec = enterSpec)

    /** 页签根页面退出转场：仅淡出（Motion.Exit，无位移），底栏与侧栏保持原位。 */
    fun exitRootTabTransition(): ExitTransition = fadeOut(animationSpec = exitSpec)

    /** 起止路由任一为播放页时返回真：路由层只淡入淡出，位移由播放页共享容器承载。 */
    fun isPlayerRoutePair(initialRoute: String?, targetRoute: String?): Boolean = initialRoute == Routes.PLAYER || targetRoute == Routes.PLAYER

    /** 路由进入转场：播放页路由对只淡入，其余使用传入的普通页面进入转场。 */
    fun enterRouteTransition(
        initialRoute: String?,
        targetRoute: String?,
        pageTransition: EnterTransition,
    ): EnterTransition = if (isPlayerRoutePair(initialRoute, targetRoute)) enterRootTabTransition() else pageTransition

    /** 路由退出转场：播放页路由对只淡出，其余使用传入的普通页面退出转场。 */
    fun exitRouteTransition(
        initialRoute: String?,
        targetRoute: String?,
        pageTransition: ExitTransition,
    ): ExitTransition = if (isPlayerRoutePair(initialRoute, targetRoute)) exitRootTabTransition() else pageTransition
}

/** 页签根页面转场：只淡入淡出、不做纵向位移，避免切换页签时底栏/侧栏整栏抽动；下钻页面沿用 NavHost 位移转场。 */
internal fun NavGraphBuilder.rootTabComposable(
    route: String,
    transitions: PageTransitions,
    content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit,
) {
    composable(
        route = route,
        enterTransition = { transitions.enterRootTabTransition() },
        exitTransition = { transitions.exitRootTabTransition() },
        popEnterTransition = { transitions.enterRootTabTransition() },
        popExitTransition = { transitions.exitRootTabTransition() },
    ) { entry -> content(entry) }
}
