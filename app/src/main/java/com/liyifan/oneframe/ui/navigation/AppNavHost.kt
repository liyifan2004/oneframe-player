/*
[INPUT]: 依赖 android.app.Application、android.content.Context、androidx.navigation（compose、NavHostController）、androidx.lifecycle.viewmodel.compose、androidx.compose.runtime（CompositionLocalProvider、LaunchedEffect、SideEffect、remember）、ui.platform.LocalContext/LocalDensity、ui.components.LocalAppOverscanInsetsConsumed、ui.theme.Motion、kotlinx.coroutines（Dispatchers、FlowPreview、withContext 与 Flow 的 distinctUntilChanged/map）；依赖应用根包 AppContainer 与 AppDependencies 接口；依赖 ui.home、ui.search、ui.importflow（formatImportSummary）、ui.folder（FOLDER_STATE_CURRENT_PATH、SharedPreferencesFolderPreferencesStore）、ui.playbackhistory（PlaybackHistoryRoute/PlaybackHistoryViewModel）、ui.player（EXTERNAL_MEDIA_ID、PlaybackSessionHolder、QueueSortPreference）、ui.about、ui.history、ui.favorites、ui.tags 九个界面；依赖 domain（PlaybackResumePolicy、RelativeFolderTree）；同包 PageTransitions（PageTransitions/rootTabComposable）、MediaSharedTransition（MediaSharedTransitionRoot/MediaSharedRouteHost）、AppNavEffects（PendingShortcutEffect/PendingExternalMediaEffect/DynamicShortcutSyncEffect）、DeepLinkNavigator/ExternalMediaResolver/ShortcutNavigator/RootTab/RootTabShell
[OUTPUT]: 导出 AppNavHost 可组合函数、PendingExternalMedia 外部媒体意图载荷（含单次上限截断计数 droppedCount，默认 0）、PendingDeepLink 深链载荷、Routes 路由常量（含 KEY_IMPORT_RESULT/KEY_IMPORT_SOURCES 与 PLAYBACK_HISTORY/playbackHistory）、ShortcutActions 快捷 action 常量、AppShortcut 快捷方式枚举、PlayerOpenDirectoryAction/resolvePlayerOpenDirectoryAction 播放打开目录栈策略、ImportCompletionBackAction/resolveImportCompletionBackAction 导入完成返回首页策略、internal resolveObservedEngineMediaId 与 internal stopPlaybackForFolderDeepLink；经 SideEffect 把当前路由写入同包 CurrentAppRoute
[POS]: ui/navigation 的导航唯一入口。装配各页面与转场（全部页面与页签转场绑定 Motion.Enter/Motion.Exit 弹簧预设到同包 PageTransitions：下钻页面淡入 + 位移 Y 8dp→0 用 Motion.Enter short spring、淡出 + 位移 Y 0→4dp 用 Motion.Exit micro spring，起止路由任一侧为播放页时只淡入淡出、位移由 MediaSharedTransition 共享容器承载，四个页签根路由只淡入淡出不做纵向位移，无缩放无 tween）；NavHost 外层经 MediaSharedTransitionRoot 提供 SharedTransitionLayout，首页、目录与播放页路由经 MediaSharedRouteHost 注入共享转场作用域，播放页路由暴露转场进行中标记；媒体库、历史、收藏、设置四个页签根路由分别经 RootTabShell 包裹（设置仅在上一页不是播放页时作为页签挂导航条），历史与收藏根页面传 showBack=false 隐藏返回键，selectTab 在页签间以 popUpTo(HOME){saveState=true}+launchSingleTop+restoreState 切换并保留各页签状态；首页 ViewModel 经依赖安全转换为 AppContainer 取得 undoRepository 注入；在组合应用阶段经 SideEffect 把 currentBackStackEntry?.destination?.route 同步到同包 CurrentAppRoute；NavHost 经 CompositionLocalProvider 提供 LocalAppOverscanInsetsConsumed = true，标记页面已由 NavHost 过扫描内边距或播放器内部处理过扫描；消费快捷方式、外部媒体与深链载荷（解析逻辑委托同包 DeepLinkNavigator/ExternalMediaResolver/ShortcutNavigator；PendingExternalMedia 携带 droppedCount 供 ExternalMediaResolver 合并截断提示；播放器深链在已处于同媒体播放页/引擎时传入当前引擎媒体 id 以忽略导航保留队列；目录深链传入 stopPlaybackForFolderDeepLink 回调，在离开播放页前按 shouldPersistImmediately 落盘进度、清理睡眠定时会话、停止引擎并 PlaybackService.stop，避免孤儿播放）；导入完成经 deliverImportResultAndReturnHome 统一把格式化汇总与来源路径（共用 importflow.formatImportSummary）写入首页条目 savedStateHandle 并回到首页（来自首页复用上一首页条目后 popBackStack；来自快捷方式等非首页路径 popBackStack 到 HOME，缺首页条目时导航首页），供首页结果提示提供「打开」动作；目录与导入路由把 backStackEntry.savedStateHandle 传入 ViewModel 支持进程重建恢复；一次性快捷方式/外部媒体/深链消费与有界历史流刷新动态快捷方式委托同包 AppNavEffects；播放器 ViewModel 注入 PlaybackEngine、设置仓库、睡眠定时存储与队列顺序存储支持后台连播、睡眠定时与自动暂停，并注入经 SharedPreferencesFolderPreferencesStore 在 Dispatchers.IO 读取持久化目录排序偏好的 provider，使无显式交接的继续播放入口沿用目录排序与同一手动顺序标识；播放器路由只收集 resumeRewindSeconds 避免其他设置变更重组；搜索页空库主按钮经 onImportClick 直达导入路由；目录、搜索、历史路由经 onOpenHidden 注入隐藏媒体页跳转供全部媒体被隐藏空态主按钮使用；目录、历史与播放页经 onOpenPlaybackHistory 导航到 playback-history/{mediaId} 详情路由；播放页打开所在目录时读取上一目录条目 savedStateHandle 的 folder_current_path，folderId 与路径都匹配才回退复用，路径不同或不同文件夹时连同旧目录与播放页一起替换（popUpTo FOLDER inclusive），上一页不是目录时用目录替换当前播放页（popUpTo PLAYER inclusive），目录进入播放页时保留目录条目并清掉其上方旧目标（popUpTo FOLDER exclusive），保证「播放 A → 目录 → 播放 B → 退出」返回 B → 目录 → 上一页且不复活旧播放页、不重复目录条目。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
*/

package com.liyifan.oneframe.ui.navigation

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.liyifan.oneframe.AppContainer
import com.liyifan.oneframe.AppDependencies
import com.liyifan.oneframe.data.PlaybackStateSnapshotStore
import com.liyifan.oneframe.domain.DeepLinkPolicy
import com.liyifan.oneframe.domain.PlaybackResumePolicy
import com.liyifan.oneframe.domain.RelativeFolderTree
import com.liyifan.oneframe.playback.PlaybackService
import com.liyifan.oneframe.ui.about.AboutRoute
import com.liyifan.oneframe.ui.components.LocalAppOverscanInsetsConsumed
import com.liyifan.oneframe.ui.components.rememberTelevisionOverscanHorizontal
import com.liyifan.oneframe.ui.components.rememberTelevisionOverscanVertical
import com.liyifan.oneframe.ui.favorites.FavoritesRoute
import com.liyifan.oneframe.ui.favorites.FavoritesViewModel
import com.liyifan.oneframe.ui.folder.FOLDER_STATE_CURRENT_PATH
import com.liyifan.oneframe.ui.folder.FolderRoute
import com.liyifan.oneframe.ui.folder.FolderViewModel
import com.liyifan.oneframe.ui.folder.SharedPreferencesFolderPreferencesStore
import com.liyifan.oneframe.ui.hidden.HiddenMediaRoute
import com.liyifan.oneframe.ui.history.HistoryRoute
import com.liyifan.oneframe.ui.history.HistoryViewModel
import com.liyifan.oneframe.ui.home.HomeRoute
import com.liyifan.oneframe.ui.home.HomeViewModel
import com.liyifan.oneframe.ui.importflow.ImportRoute
import com.liyifan.oneframe.ui.importflow.ImportViewModel
import com.liyifan.oneframe.ui.importflow.formatImportSummary
import com.liyifan.oneframe.ui.playbackhistory.PlaybackHistoryRoute
import com.liyifan.oneframe.ui.playbackhistory.PlaybackHistoryViewModel
import com.liyifan.oneframe.ui.player.EXTERNAL_MEDIA_ID
import com.liyifan.oneframe.ui.player.PlaybackSessionHolder
import com.liyifan.oneframe.ui.player.PlayerRoute
import com.liyifan.oneframe.ui.player.PlayerViewModel
import com.liyifan.oneframe.ui.player.QueueSortPreference
import com.liyifan.oneframe.ui.player.SharedPreferencesQueueOrderStorage
import com.liyifan.oneframe.ui.player.SharedPreferencesSleepTimerStorage
import com.liyifan.oneframe.ui.search.SearchRoute
import com.liyifan.oneframe.ui.search.SearchViewModel
import com.liyifan.oneframe.ui.settings.SettingsRoute
import com.liyifan.oneframe.ui.tags.TagsRoute
import com.liyifan.oneframe.ui.tags.TagsViewModel
import com.liyifan.oneframe.ui.theme.Motion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** 静态 App Shortcuts 使用的自定义 action 常量，与 shortcuts.xml 及 AndroidManifest.xml 保持一致。 */
object ShortcutActions {
    const val SEARCH = "com.liyifan.oneframe.action.SEARCH"
    const val IMPORT = "com.liyifan.oneframe.action.IMPORT"
    const val CONTINUE_WATCHING = "com.liyifan.oneframe.action.CONTINUE_WATCHING"
}

/** 静态快捷方式到应用内路由的映射；continue_watching 的目标由播放历史动态决定，route 为 null。 */
enum class AppShortcut(val action: String, val route: String?) {
    SEARCH(ShortcutActions.SEARCH, Routes.SEARCH),
    IMPORT(ShortcutActions.IMPORT, Routes.IMPORT),
    CONTINUE_WATCHING(ShortcutActions.CONTINUE_WATCHING, null),
    ;

    companion object {
        fun fromAction(action: String?): AppShortcut? = entries.firstOrNull { it.action == action }
    }
}

object Routes {
    const val HOME = "home"
    const val SEARCH = "search"
    const val IMPORT = "import"
    const val HISTORY = "history"
    const val FAVORITES = "favorites"
    const val SETTINGS = "settings"
    const val TAGS = "tags"
    const val HIDDEN = "hidden"
    const val ABOUT = "about"
    const val FOLDER = "folder/{folderId}?path={path}"
    const val PLAYER = "player/{mediaId}"
    const val PLAYBACK_HISTORY = "playback-history/{mediaId}"
    const val KEY_IMPORT_RESULT = "import_result"
    const val KEY_IMPORT_SOURCES = "import_sources"
    const val ARG_FOLDER_ID = "folderId"
    const val ARG_PATH = "path"
    const val ARG_MEDIA_ID = "mediaId"

    fun folder(folderId: Long, path: String): String = "folder/$folderId?path=${DeepLinkPolicy.encodeFolderPath(path)}"

    fun player(mediaId: Long): String = "player/$mediaId"

    fun playbackHistory(mediaId: Long): String = "playback-history/$mediaId"
}

/** 从播放页打开所在目录时的返回栈策略：folderId 与当前路径都匹配才复用已有目录，否则用目录替换。 */
internal enum class PlayerOpenDirectoryAction {
    POP_TO_EXISTING_FOLDER,
    REPLACE_PLAYER_WITH_FOLDER,
}

internal fun resolvePlayerOpenDirectoryAction(
    existingFolderId: Long?,
    targetFolderId: Long,
    existingPath: String = "",
    targetPath: String = "",
): PlayerOpenDirectoryAction {
    if (existingFolderId == null || existingFolderId != targetFolderId) {
        return PlayerOpenDirectoryAction.REPLACE_PLAYER_WITH_FOLDER
    }
    val samePath = RelativeFolderTree.normalizePath(existingPath) ==
        RelativeFolderTree.normalizePath(targetPath)
    return if (samePath) {
        PlayerOpenDirectoryAction.POP_TO_EXISTING_FOLDER
    } else {
        PlayerOpenDirectoryAction.REPLACE_PLAYER_WITH_FOLDER
    }
}

/** 导入完成返回首页路径：上一页已是首页时复用它并 popBackStack，否则统一 pop 到首页。 */
internal enum class ImportCompletionBackAction {
    REUSE_PREVIOUS_HOME,
    RETURN_TO_HOME,
}

internal fun resolveImportCompletionBackAction(previousRoute: String?): ImportCompletionBackAction = if (previousRoute == Routes.HOME) {
    ImportCompletionBackAction.REUSE_PREVIOUS_HOME
} else {
    ImportCompletionBackAction.RETURN_TO_HOME
}

private fun openFolderFromPlayer(
    navController: NavHostController,
    folderId: Long,
    path: String,
) {
    val previous = navController.previousBackStackEntry
    if (previous?.destination?.route == Routes.FOLDER) {
        val existingFolderId = previous.arguments?.getLong(Routes.ARG_FOLDER_ID)
        val existingPath = previous.savedStateHandle.get<String>(FOLDER_STATE_CURRENT_PATH)
        if (existingPath != null &&
            resolvePlayerOpenDirectoryAction(
                existingFolderId = existingFolderId,
                targetFolderId = folderId,
                existingPath = existingPath,
                targetPath = path,
            ) == PlayerOpenDirectoryAction.POP_TO_EXISTING_FOLDER &&
            navController.popBackStack(Routes.FOLDER, inclusive = false)
        ) {
            return
        }
        // 同 folderId 不同子目录或不同文件夹：连同旧目录与播放页一起替换，避免重复目录条目。
        navController.navigate(Routes.folder(folderId, path)) {
            popUpTo(Routes.FOLDER) { inclusive = true }
        }
        return
    }
    navController.navigate(Routes.folder(folderId, path)) {
        popUpTo(Routes.PLAYER) { inclusive = true }
    }
}

private fun openPlayerFromFolder(
    navController: NavHostController,
    mediaId: Long,
) {
    navController.navigate(Routes.player(mediaId)) {
        popUpTo(Routes.FOLDER) { inclusive = false }
    }
}

/**
 * MainActivity 从 ACTION_VIEW / ACTION_SEND / ACTION_SEND_MULTIPLE 解析出的一次性外部媒体请求。
 * uris 按 Intent 原顺序保存全部受支持 URI；requestId 让重复分享同一 URI 也触发新的消费。
 */
data class PendingExternalMedia(
    val uris: List<String>,
    val mimeType: String?,
    val requestId: Long,
    /** 超过单次打开上限而被截断的文件数，供外部媒体解析层提示用户。 */
    val droppedCount: Int = 0,
)

/** MainActivity 从 ACTION_VIEW 的 oneframe:// URI 提取的一次性深链请求；requestId 让重复链接也重新消费。 */
data class PendingDeepLink(
    val raw: String,
    val requestId: Long,
)

/** 仅在播放页已打开、播放服务运行或引擎已观测时安全读取当前媒体 id，冷启动不构造 ExoPlayer。 */
internal fun resolveObservedEngineMediaId(
    navController: NavHostController,
    dependencies: AppDependencies,
): Long? {
    val onPlayerRoute = navController.currentDestination?.route == Routes.PLAYER
    if (!onPlayerRoute &&
        !PlaybackService.isRunning() &&
        !PlaybackStateSnapshotStore.isEngineObserved()
    ) {
        return null
    }
    return runCatching {
        dependencies.playbackEngine.player.currentMediaItem?.mediaId?.toLongOrNull()
    }.getOrNull()
}

/** 目录深链离开播放页前的收尾：按非无痕/已知时长规则落盘进度，清理睡眠定时会话并停止引擎与前台服务。 */
internal fun stopPlaybackForFolderDeepLink(
    context: Context,
    dependencies: AppDependencies,
) {
    val engine = dependencies.playbackEngine
    val player = engine.player
    val sourceMediaId = player.currentMediaItem?.mediaId?.toLongOrNull() ?: 0L
    val durationMs = player.duration
    val isIncognito = dependencies.settingsRepository.settings.value.incognitoPlayback
    if (PlaybackResumePolicy.shouldPersistImmediately(
            mediaId = sourceMediaId.takeIf { it > 0L },
            durationMs = durationMs,
            isIncognito = isIncognito,
        )
    ) {
        val persistable = PlaybackResumePolicy.persistablePositionMs(
            positionMs = player.currentPosition,
            durationMs = durationMs,
        )
        dependencies.repository.saveProgressInBackground(sourceMediaId, persistable)
    }
    PlaybackSessionHolder.clearSleepTimerSession()
    engine.stopAndClear()
    PlaybackService.stop(context)
}

/** 导入完成统一回到首页，把结果写入首页条目 savedStateHandle 供首页 Snackbar 展示汇总与「打开」。 */
private fun deliverImportResultAndReturnHome(
    navController: NavHostController,
    resultMessage: String,
    sourcePaths: List<String>,
) {
    val previous = navController.previousBackStackEntry
    val backAction = resolveImportCompletionBackAction(previous?.destination?.route)
    if (backAction == ImportCompletionBackAction.REUSE_PREVIOUS_HOME) {
        previous?.savedStateHandle?.let { handle ->
            handle[Routes.KEY_IMPORT_RESULT] = resultMessage
            handle[Routes.KEY_IMPORT_SOURCES] = ArrayList(sourcePaths)
        }
        navController.popBackStack()
        return
    }
    if (!navController.popBackStack(Routes.HOME, inclusive = false)) {
        navController.navigate(Routes.HOME) {
            launchSingleTop = true
        }
    }
    navController.currentBackStackEntry
        ?.takeIf { it.destination.route == Routes.HOME }
        ?.savedStateHandle
        ?.let { handle ->
            handle[Routes.KEY_IMPORT_RESULT] = resultMessage
            handle[Routes.KEY_IMPORT_SOURCES] = ArrayList(sourcePaths)
        }
}

@OptIn(FlowPreview::class)
@Composable
fun AppNavHost(
    dependencies: AppDependencies,
    pendingShortcut: AppShortcut? = null,
    onShortcutHandled: () -> Unit = {},
    pendingExternalMedia: PendingExternalMedia? = null,
    onExternalMediaHandled: () -> Unit = {},
    pendingDeepLink: PendingDeepLink? = null,
    onDeepLinkHandled: () -> Unit = {},
) {
    MediaSharedTransitionRoot {
        AppNavHostContent(
            dependencies = dependencies,
            pendingShortcut = pendingShortcut,
            onShortcutHandled = onShortcutHandled,
            pendingExternalMedia = pendingExternalMedia,
            onExternalMediaHandled = onExternalMediaHandled,
            pendingDeepLink = pendingDeepLink,
            onDeepLinkHandled = onDeepLinkHandled,
        )
    }
}

@OptIn(FlowPreview::class)
@Composable
private fun AppNavHostContent(
    dependencies: AppDependencies,
    pendingShortcut: AppShortcut? = null,
    onShortcutHandled: () -> Unit = {},
    pendingExternalMedia: PendingExternalMedia? = null,
    onExternalMediaHandled: () -> Unit = {},
    pendingDeepLink: PendingDeepLink? = null,
    onDeepLinkHandled: () -> Unit = {},
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val application = context.applicationContext as Application
    val undoRepository = (dependencies as? AppContainer)?.undoRepository
    val density = LocalDensity.current
    val enterOffsetPx = with(density) { Motion.Enter.offsetY.roundToPx() }
    val exitOffsetPx = with(density) { Motion.Exit.offsetY.roundToPx() }
    val pageTransitions = remember(enterOffsetPx, exitOffsetPx) {
        PageTransitions(
            enterOffsetPx = enterOffsetPx,
            exitOffsetPx = exitOffsetPx,
            enterSpec = Motion.Enter.spec,
            exitSpec = Motion.Exit.spec,
        )
    }
    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    SideEffect { CurrentAppRoute.route = currentBackStackEntry?.destination?.route }
    val isPlayerRoute = currentBackStackEntry?.destination?.route == Routes.PLAYER
    val selectTab: (RootTab) -> Unit = { tab ->
        if (navController.currentDestination?.route != tab.route) {
            navController.navigate(tab.route) {
                popUpTo(Routes.HOME) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }
    val tvOverscanHorizontal = rememberTelevisionOverscanHorizontal()
    val tvOverscanVertical = rememberTelevisionOverscanVertical()

    CompositionLocalProvider(LocalAppOverscanInsetsConsumed provides true) {
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (isPlayerRoute) {
                        Modifier
                    } else {
                        Modifier.padding(horizontal = tvOverscanHorizontal, vertical = tvOverscanVertical)
                    },
                ),
            enterTransition = {
                pageTransitions.enterRouteTransition(
                    initialState.destination.route,
                    targetState.destination.route,
                    pageTransitions.enterPageTransition(),
                )
            },
            exitTransition = {
                pageTransitions.exitRouteTransition(
                    initialState.destination.route,
                    targetState.destination.route,
                    pageTransitions.exitPageTransition(),
                )
            },
            popEnterTransition = {
                pageTransitions.enterRouteTransition(
                    initialState.destination.route,
                    targetState.destination.route,
                    pageTransitions.enterPageTransition(),
                )
            },
            popExitTransition = {
                pageTransitions.exitRouteTransition(
                    initialState.destination.route,
                    targetState.destination.route,
                    pageTransitions.exitPageTransition(),
                )
            },
        ) {
            rootTabComposable(Routes.HOME, pageTransitions) { backStackEntry ->
                val importResultMessage by backStackEntry.savedStateHandle
                    .getStateFlow<String?>(Routes.KEY_IMPORT_RESULT, null)
                    .collectAsStateWithLifecycle()
                val importResultSources by backStackEntry.savedStateHandle
                    .getStateFlow<ArrayList<String>?>(Routes.KEY_IMPORT_SOURCES, null)
                    .collectAsStateWithLifecycle()
                RootTabShell(currentTab = RootTab.LIBRARY, onTabSelected = selectTab) {
                    MediaSharedRouteHost(animatedVisibilityScope = this) {
                        HomeRoute(
                            viewModel = viewModel(
                                factory = HomeViewModel.factory(dependencies.repository, undoRepository),
                            ),
                            importResultMessage = importResultMessage,
                            importResultSourcePaths = importResultSources.orEmpty(),
                            onImportResultMessageShown = {
                                backStackEntry.savedStateHandle[Routes.KEY_IMPORT_RESULT] = null
                                backStackEntry.savedStateHandle[Routes.KEY_IMPORT_SOURCES] = null
                            },
                            onImportClick = { navController.navigate(Routes.IMPORT) },
                            onSearchClick = { navController.navigate(Routes.SEARCH) },
                            onOpenTab = selectTab,
                            onFolderClick = { folderId, path ->
                                navController.navigate(Routes.folder(folderId, path))
                            },
                            onPlayItem = { mediaId ->
                                navController.navigate(Routes.player(mediaId))
                            },
                            onOpenNetworkMedia = {
                                navController.navigate(Routes.player(EXTERNAL_MEDIA_ID))
                            },
                        )
                    }
                }
            }

            composable(Routes.SEARCH) {
                SearchRoute(
                    viewModel = viewModel(
                        factory = SearchViewModel.factory(dependencies.repository, application),
                    ),
                    onBack = { navController.popBackStack() },
                    onPlayItem = { mediaId ->
                        navController.navigate(Routes.player(mediaId))
                    },
                    onImportClick = { navController.navigate(Routes.IMPORT) },
                    onOpenHidden = { navController.navigate(Routes.HIDDEN) },
                )
            }

            rootTabComposable(Routes.HISTORY, pageTransitions) {
                RootTabShell(currentTab = RootTab.HISTORY, onTabSelected = selectTab) {
                    HistoryRoute(
                        viewModel = viewModel(
                            factory = HistoryViewModel.factory(dependencies.repository),
                        ),
                        onBack = { navController.popBackStack() },
                        showBack = false,
                        onPlayItem = { mediaId ->
                            navController.navigate(Routes.player(mediaId))
                        },
                        onBrowseLibrary = { selectTab(RootTab.LIBRARY) },
                        onOpenHidden = { navController.navigate(Routes.HIDDEN) },
                        onOpenPlaybackHistory = { mediaId ->
                            navController.navigate(Routes.playbackHistory(mediaId))
                        },
                    )
                }
            }

            rootTabComposable(Routes.FAVORITES, pageTransitions) {
                RootTabShell(currentTab = RootTab.FAVORITES, onTabSelected = selectTab) {
                    FavoritesRoute(
                        viewModel = viewModel(
                            factory = FavoritesViewModel.factory(dependencies.repository),
                        ),
                        onBack = { navController.popBackStack() },
                        showBack = false,
                        onPlayItem = { mediaId ->
                            navController.navigate(Routes.player(mediaId))
                        },
                        onBrowseLibrary = {
                            if (!navController.popBackStack(Routes.HOME, inclusive = false)) {
                                navController.navigate(Routes.HOME) {
                                    launchSingleTop = true
                                }
                            }
                        },
                        onHiddenClick = { navController.navigate(Routes.HIDDEN) },
                    )
                }
            }

            rootTabComposable(Routes.SETTINGS, pageTransitions) {
                val settingsAsTab = navController.previousBackStackEntry?.destination?.route != Routes.PLAYER
                val settingsContent: @Composable () -> Unit = {
                    SettingsRoute(
                        onBack = { navController.popBackStack() },
                        showBack = !settingsAsTab,
                        onAboutClick = { navController.navigate(Routes.ABOUT) },
                        onTagsClick = { navController.navigate(Routes.TAGS) },
                        onHiddenClick = { navController.navigate(Routes.HIDDEN) },
                    )
                }
                if (settingsAsTab) {
                    RootTabShell(currentTab = RootTab.SETTINGS, onTabSelected = selectTab) {
                        settingsContent()
                    }
                } else {
                    settingsContent()
                }
            }

            composable(Routes.HIDDEN) {
                HiddenMediaRoute(onBack = { navController.popBackStack() })
            }

            composable(Routes.TAGS) {
                TagsRoute(
                    viewModel = viewModel(
                        factory = TagsViewModel.factory(dependencies.repository),
                    ),
                    onBack = { navController.popBackStack() },
                )
            }

            composable(Routes.ABOUT) {
                AboutRoute(onBack = { navController.popBackStack() })
            }

            composable(Routes.IMPORT) { backStackEntry ->
                ImportRoute(
                    viewModel = viewModel(
                        factory = ImportViewModel.factory(
                            application = application,
                            repository = dependencies.repository,
                            savedStateHandle = backStackEntry.savedStateHandle,
                        ),
                    ),
                    onBack = { navController.popBackStack() },
                    onImported = { summary, sourcePaths ->
                        deliverImportResultAndReturnHome(
                            navController = navController,
                            resultMessage = formatImportSummary(context, summary),
                            sourcePaths = sourcePaths,
                        )
                    },
                )
            }

            composable(
                route = Routes.FOLDER,
                arguments = listOf(
                    navArgument(Routes.ARG_FOLDER_ID) { type = NavType.LongType },
                    navArgument(Routes.ARG_PATH) {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) { backStackEntry ->
                val folderId = backStackEntry.arguments?.getLong(Routes.ARG_FOLDER_ID) ?: 0L
                val initialPath = backStackEntry.arguments?.getString(Routes.ARG_PATH).orEmpty()
                MediaSharedRouteHost(animatedVisibilityScope = this) {
                    FolderRoute(
                        viewModel = viewModel(
                            factory = FolderViewModel.factory(
                                repository = dependencies.repository,
                                folderId = folderId,
                                initialPath = initialPath,
                                savedStateHandle = backStackEntry.savedStateHandle,
                            ),
                        ),
                        onBack = { navController.popBackStack() },
                        onItemClick = { mediaId ->
                            openPlayerFromFolder(navController, mediaId)
                        },
                        onOpenHidden = { navController.navigate(Routes.HIDDEN) },
                        onOpenPlaybackHistory = { mediaId ->
                            navController.navigate(Routes.playbackHistory(mediaId))
                        },
                    )
                }
            }

            composable(
                route = Routes.PLAYER,
                arguments = listOf(navArgument(Routes.ARG_MEDIA_ID) { type = NavType.LongType }),
            ) { backStackEntry ->
                val mediaId = backStackEntry.arguments?.getLong(Routes.ARG_MEDIA_ID) ?: 0L
                val settingsRepository = dependencies.settingsRepository
                val sleepTimerStorage = remember(context) {
                    SharedPreferencesSleepTimerStorage(context.applicationContext)
                }
                val queueOrderStorage = remember(context) {
                    SharedPreferencesQueueOrderStorage(context.applicationContext)
                }
                val folderPreferencesStore = remember(context) {
                    SharedPreferencesFolderPreferencesStore(context.applicationContext)
                }
                val initialResumeRewindSeconds = remember(settingsRepository) {
                    settingsRepository.snapshot().resumeRewindSeconds
                }
                val resumeRewindSeconds by remember(settingsRepository) {
                    settingsRepository.settings
                        .map { it.resumeRewindSeconds }
                        .distinctUntilChanged()
                }.collectAsStateWithLifecycle(initialValue = initialResumeRewindSeconds)
                MediaSharedRouteHost(
                    animatedVisibilityScope = this,
                    isPlayerRoute = true,
                ) {
                    PlayerRoute(
                        viewModel = viewModel(
                            key = "player-$mediaId",
                            factory = PlayerViewModel.factory(
                                repository = dependencies.repository,
                                mediaId = mediaId,
                                resumeRewindMs = resumeRewindSeconds * 1000L,
                                playbackEngine = dependencies.playbackEngine,
                                settingsRepository = settingsRepository,
                                sleepTimerStorage = sleepTimerStorage,
                                queueOrderStorage = queueOrderStorage,
                                queueSortPreferenceProvider = {
                                    withContext(Dispatchers.IO) {
                                        val preferences = folderPreferencesStore.load()
                                        QueueSortPreference(
                                            sortField = preferences.sortField,
                                            sortDirection = preferences.sortDirection,
                                        )
                                    }
                                },
                            ),
                        ),
                        onBack = { navController.popBackStack() },
                        onOpenDirectory = { folderId, path ->
                            openFolderFromPlayer(navController, folderId, path)
                        },
                        onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                        onOpenPlaybackHistory = { mediaId ->
                            navController.navigate(Routes.playbackHistory(mediaId))
                        },
                    )
                }
            }

            composable(
                route = Routes.PLAYBACK_HISTORY,
                arguments = listOf(navArgument(Routes.ARG_MEDIA_ID) { type = NavType.LongType }),
            ) { backStackEntry ->
                val mediaId = backStackEntry.arguments?.getLong(Routes.ARG_MEDIA_ID) ?: 0L
                PlaybackHistoryRoute(
                    viewModel = viewModel(
                        key = "playback-history-$mediaId",
                        factory = PlaybackHistoryViewModel.factory(
                            repository = dependencies.repository,
                            mediaId = mediaId,
                        ),
                    ),
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }

    PendingShortcutEffect(
        context = context,
        dependencies = dependencies,
        navController = navController,
        pendingShortcut = pendingShortcut,
        onShortcutHandled = onShortcutHandled,
    )
    PendingExternalMediaEffect(
        context = context,
        navController = navController,
        pendingExternalMedia = pendingExternalMedia,
        onExternalMediaHandled = onExternalMediaHandled,
    )
    LaunchedEffect(pendingDeepLink) {
        val pending = pendingDeepLink ?: return@LaunchedEffect
        openDeepLink(
            pending = pending,
            context = context,
            navController = navController,
            currentEngineMediaId = resolveObservedEngineMediaId(
                navController = navController,
                dependencies = dependencies,
            ),
            stopPlaybackBeforeFolder = {
                stopPlaybackForFolderDeepLink(
                    context = context,
                    dependencies = dependencies,
                )
            },
        )
        onDeepLinkHandled()
    }

    DynamicShortcutSyncEffect(
        dependencies = dependencies,
        context = context,
    )
}
