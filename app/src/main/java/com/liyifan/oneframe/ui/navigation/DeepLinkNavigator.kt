/*
[INPUT]: 依赖 android.content.Context、androidx.navigation.NavHostController、R.string 的 home_deep_link_invalid_* 资源；依赖 ui.notice（AppNotice、AppNoticeBus、AppNoticeTone）、domain（DeepLinkPolicy、DeepLinkTarget）、ui.player（EXTERNAL_MEDIA_ID、PlayerLeaveReason、shouldStopPlaybackWhenLeavingPlayer）与同包 Routes
[OUTPUT]: 导出 internal openDeepLink(pending, context, navController, currentEngineMediaId, stopPlaybackBeforeFolder)、internal resolveShouldStopPlaybackForFolderDeepLink(backStackRoutes, target)、internal resolveBackStackRoutes(navController)、internal shouldIgnorePlayerDeepLink(currentRoute, currentRouteMediaId, currentEngineMediaId, targetMediaId)、internal PlayerTargetNavigationAction 与 resolvePlayerTargetNavigation、internal resolvePlayerNavigationPopUpTo(backStackRoutes)、internal navigateToPlayerPreservingFolder(navController, targetMediaId)、internal navigateToPlayerTarget(navController, targetMediaId, currentEngineMediaId)、PLAYER_ROUTE_PATTERN 与 internal deepLinkErrorMessageRes(raw)
[POS]: ui/navigation 的应用内深链导航适配层。AppNavHost 在消费 PendingDeepLink 与 CONTINUE_WATCHING 快捷方式时传入安全读取的引擎当前媒体 id 与停止播放回调；解析 domain.DeepLinkPolicy 结果并导航至播放器、会话播放页或目录路由，Player 目标统一经 resolvePlayerTargetNavigation/navigateToPlayerTarget 决策：若当前已在播放页且目标媒体与当前路由参数或引擎媒体一致则忽略导航避免 pop 重建丢失队列/随机/循环状态；当前不在播放页且引擎正在播放目标时 popBackStack(Routes.PLAYER, false) 回退复用播放页；当前在播放页但目标不同则 popBackStack 替换当前播放页再导航，否则导航新播放页；替换播放页与新导航均经 resolvePlayerNavigationPopUpTo 检查完整返回栈（navController.visibleEntries.value 的 route 列表）是否含 FOLDER：含目录时 popUpTo(FOLDER){inclusive=false} 保留目录下层栈，否则 popUpTo(HOME){inclusive=false}；Folder 深链在完整返回栈任意位置存在 PLAYER 时先按 resolveShouldStopPlaybackForFolderDeepLink 调用 stopPlaybackBeforeFolder 落盘并停止引擎与前台服务，再以 popUpTo(HOME) 离开播放页进入目录，避免孤儿播放；PlayerSession（外部媒体通知）已在播放页时忽略，返回栈存在播放页时 popBackStack 回栈顶保留状态，否则创建外部队列播放页并同样保留目录下层栈；无效格式与失效目标分别映射到不同 danger 全局提示（经 AppNoticeBus 投递，id 取资源条目名去重）；Route 常量由同包 AppNavHost 提供。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.navigation

import android.content.Context
import androidx.navigation.NavHostController
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.DeepLinkPolicy
import com.liyifan.oneframe.domain.DeepLinkTarget
import com.liyifan.oneframe.ui.notice.AppNotice
import com.liyifan.oneframe.ui.notice.AppNoticeBus
import com.liyifan.oneframe.ui.notice.AppNoticeTone
import com.liyifan.oneframe.ui.player.EXTERNAL_MEDIA_ID
import com.liyifan.oneframe.ui.player.PlayerLeaveReason
import com.liyifan.oneframe.ui.player.shouldStopPlaybackWhenLeavingPlayer

internal const val PLAYER_ROUTE_PATTERN = "player/{mediaId}"

/** 播放器目标导航动作：忽略、回到栈内已有播放页、替换当前播放页或新建播放页。 */
internal enum class PlayerTargetNavigationAction {
    IGNORE,
    POP_TO_EXISTING_PLAYER,
    REPLACE_CURRENT_PLAYER,
    NAVIGATE_NEW,
}

/**
 * 当前位于播放页且目标 mediaId 与播放页路由参数或引擎当前媒体一致时忽略导航：
 * 避免通知/锁屏/同目标深链 pop 重建播放页导致队列、随机与循环状态丢失。
 */
internal fun shouldIgnorePlayerDeepLink(
    currentRoute: String?,
    currentRouteMediaId: Long?,
    currentEngineMediaId: Long?,
    targetMediaId: Long,
): Boolean {
    if (currentRoute != PLAYER_ROUTE_PATTERN) return false
    return currentRouteMediaId == targetMediaId || currentEngineMediaId == targetMediaId
}

/** 播放器目标导航纯规则：同目标保留、栈内已有目标播放页回退复用、当前播放页换目标替换或新建。 */
internal fun resolvePlayerTargetNavigation(
    currentRoute: String?,
    currentRouteMediaId: Long?,
    currentEngineMediaId: Long?,
    targetMediaId: Long,
): PlayerTargetNavigationAction {
    if (shouldIgnorePlayerDeepLink(currentRoute, currentRouteMediaId, currentEngineMediaId, targetMediaId)) {
        return PlayerTargetNavigationAction.IGNORE
    }
    if (currentRoute != Routes.PLAYER && currentEngineMediaId == targetMediaId) {
        return PlayerTargetNavigationAction.POP_TO_EXISTING_PLAYER
    }
    if (currentRoute == Routes.PLAYER) {
        return PlayerTargetNavigationAction.REPLACE_CURRENT_PLAYER
    }
    return PlayerTargetNavigationAction.NAVIGATE_NEW
}

/** 播放器导航 popUpTo 目标：返回栈含目录时保留目录条目，否则回到首页。 */
internal fun resolvePlayerNavigationPopUpTo(backStackRoutes: List<String>): String = if (backStackRoutes.any { it == Routes.FOLDER }) Routes.FOLDER else Routes.HOME

internal fun resolveBackStackRoutes(navController: NavHostController): List<String> = navController.visibleEntries.value.mapNotNull { entry -> entry.destination.route }

internal fun navigateToPlayerPreservingFolder(
    navController: NavHostController,
    targetMediaId: Long,
) {
    val backStackRoutes = resolveBackStackRoutes(navController)
    navController.navigate(Routes.player(targetMediaId)) {
        popUpTo(resolvePlayerNavigationPopUpTo(backStackRoutes)) { inclusive = false }
    }
}

/** 统一播放器目标导航：深链与继续观看快捷方式共用，避免同目标重建丢失队列/随机/循环状态并保留目录下层栈。 */
internal fun navigateToPlayerTarget(
    navController: NavHostController,
    targetMediaId: Long,
    currentEngineMediaId: Long? = null,
) {
    val currentRoute = navController.currentDestination?.route
    val currentRouteMediaId = if (currentRoute == Routes.PLAYER) {
        navController.currentBackStackEntry?.arguments?.getLong(Routes.ARG_MEDIA_ID)
    } else {
        null
    }
    when (
        resolvePlayerTargetNavigation(
            currentRoute = currentRoute,
            currentRouteMediaId = currentRouteMediaId,
            currentEngineMediaId = currentEngineMediaId,
            targetMediaId = targetMediaId,
        )
    ) {
        PlayerTargetNavigationAction.IGNORE -> return
        PlayerTargetNavigationAction.POP_TO_EXISTING_PLAYER -> {
            // 返回栈已有播放页且引擎正在播放目标媒体时只回退到该页，保留队列/随机/循环状态。
            if (navController.popBackStack(Routes.PLAYER, inclusive = false)) return
        }
        PlayerTargetNavigationAction.REPLACE_CURRENT_PLAYER -> navController.popBackStack()
        PlayerTargetNavigationAction.NAVIGATE_NEW -> Unit
    }
    navigateToPlayerPreservingFolder(navController, targetMediaId)
}

/** Folder 深链离开播放页前的停播准入：目标为目录且完整返回栈任意位置存在播放页，并符合打开目录离开语义。 */
internal fun resolveShouldStopPlaybackForFolderDeepLink(
    backStackRoutes: List<String>,
    target: DeepLinkTarget,
): Boolean = target is DeepLinkTarget.Folder &&
    backStackRoutes.any { route -> route == Routes.PLAYER } &&
    shouldStopPlaybackWhenLeavingPlayer(PlayerLeaveReason.OPEN_DIRECTORY)

/** 解析应用内深链并导航：Player 直达播放器（同目标忽略），Folder 带可选相对路径直达目录页；无效链接投递 danger 全局提示。 */
internal fun openDeepLink(
    pending: PendingDeepLink,
    context: Context,
    navController: NavHostController,
    currentEngineMediaId: Long? = null,
    stopPlaybackBeforeFolder: (() -> Unit)? = null,
) {
    val target = DeepLinkPolicy.parseDeepLink(pending.raw)
    if (target == null) {
        val errorResId = deepLinkErrorMessageRes(pending.raw)
        AppNoticeBus.post(
            AppNotice.resource(
                id = context.resources.getResourceEntryName(errorResId),
                resId = errorResId,
                tone = AppNoticeTone.DANGER,
            ),
        )
        return
    }
    val backStackRoutes = resolveBackStackRoutes(navController)
    val currentRoute = navController.currentDestination?.route
    when (target) {
        is DeepLinkTarget.Player -> navigateToPlayerTarget(
            navController = navController,
            targetMediaId = target.mediaId,
            currentEngineMediaId = currentEngineMediaId,
        )
        is DeepLinkTarget.Folder -> {
            if (resolveShouldStopPlaybackForFolderDeepLink(backStackRoutes, target)) {
                stopPlaybackBeforeFolder?.invoke()
            }
            if (currentRoute == Routes.FOLDER) navController.popBackStack()
            navController.navigate(Routes.folder(target.folderId, target.path)) {
                popUpTo(Routes.HOME) { inclusive = false }
            }
        }
        DeepLinkTarget.PlayerSession -> {
            if (currentRoute == Routes.PLAYER) return
            if (navController.popBackStack(Routes.PLAYER, inclusive = false)) return
            navigateToPlayerPreservingFolder(navController, EXTERNAL_MEDIA_ID)
        }
    }
}

/** 无效深链的原因文案：已知目标前缀判定为目标失效，其余判定为格式错误。 */
internal fun deepLinkErrorMessageRes(raw: String): Int = if (
    raw.startsWith("oneframe://player/") ||
    raw.startsWith("oneframe://folder/")
) {
    R.string.home_deep_link_invalid_target
} else {
    R.string.home_deep_link_invalid_format
}
