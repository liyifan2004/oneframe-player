/*
[INPUT]: 依赖 android.content.Context、androidx.compose.runtime（Composable、LaunchedEffect）、androidx.navigation.NavHostController、应用根包 AppDependencies、domain（DynamicShortcutEntry、DynamicShortcutPolicy）、util.AppLog、同包 AppShortcut/PendingExternalMedia/openContinueWatchingShortcut/openIncomingExternalMedia/DynamicShortcutUpdater 与 kotlinx.coroutines（Dispatchers、FlowPreview、collectLatest、debounce、distinctUntilChanged、flowOn、map、withContext）
[OUTPUT]: 导出 internal PendingShortcutEffect、PendingExternalMediaEffect 与 DynamicShortcutSyncEffect 可组合副作用
[POS]: ui/navigation 的快捷方式/外部媒体消费与动态快捷方式同步副作用层。AppNavHost 组合调用本层：按 pendingShortcut/pendingExternalMedia 导航并经回调确认消费；动态快捷方式经有界 observeRecentHistory(HISTORY_FETCH_LIMIT) 在 IO 映射、300ms 防抖后在 IO 刷新并记录失败日志。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.navigation

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavHostController
import com.liyifan.oneframe.AppDependencies
import com.liyifan.oneframe.domain.DynamicShortcutEntry
import com.liyifan.oneframe.domain.DynamicShortcutPolicy
import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private const val DYNAMIC_SHORTCUT_DEBOUNCE_MS = 300L

@Composable
internal fun PendingShortcutEffect(
    context: Context,
    dependencies: AppDependencies,
    navController: NavHostController,
    pendingShortcut: AppShortcut?,
    onShortcutHandled: () -> Unit,
) {
    LaunchedEffect(pendingShortcut) {
        val shortcut = pendingShortcut ?: return@LaunchedEffect
        if (shortcut == AppShortcut.CONTINUE_WATCHING) {
            openContinueWatchingShortcut(
                dependencies = dependencies,
                navController = navController,
                context = context,
            )
        } else {
            shortcut.route?.let { route ->
                navController.navigate(route) {
                    launchSingleTop = true
                }
            }
        }
        onShortcutHandled()
    }
}

@Composable
internal fun PendingExternalMediaEffect(
    context: Context,
    navController: NavHostController,
    pendingExternalMedia: PendingExternalMedia?,
    onExternalMediaHandled: () -> Unit,
) {
    LaunchedEffect(pendingExternalMedia) {
        val pending = pendingExternalMedia ?: return@LaunchedEffect
        openIncomingExternalMedia(
            pending = pending,
            context = context,
            navController = navController,
        )
        onExternalMediaHandled()
    }
}

@OptIn(FlowPreview::class)
@Composable
internal fun DynamicShortcutSyncEffect(
    dependencies: AppDependencies,
    context: Context,
) {
    LaunchedEffect(dependencies.repository, context) {
        dependencies.repository
            .observeRecentHistory(DynamicShortcutPolicy.HISTORY_FETCH_LIMIT)
            .map { history ->
                history.map { item ->
                    DynamicShortcutEntry(
                        mediaId = item.id,
                        title = item.title,
                        fileName = item.fileName,
                        lastPlayedAtMs = item.lastPlayedAt,
                        positionMs = item.positionMs,
                        durationMs = item.durationMs,
                    )
                }
            }
            .distinctUntilChanged()
            .flowOn(Dispatchers.IO)
            .debounce(DYNAMIC_SHORTCUT_DEBOUNCE_MS)
            .collectLatest { entries ->
                withContext(Dispatchers.IO) {
                    val updated = DynamicShortcutUpdater.update(context, entries)
                    if (!updated) {
                        AppLog.w("Nav", "dynamicShortcutUpdateFailed")
                    }
                }
            }
    }
}
