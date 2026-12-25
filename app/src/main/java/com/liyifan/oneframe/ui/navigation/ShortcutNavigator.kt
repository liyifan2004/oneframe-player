/*
[INPUT]: 依赖 android.content.Context、androidx.navigation.NavHostController、R.string.shortcut_continue_empty、AppDependencies、ui.notice（AppNotice、AppNoticeBus）、domain（ContinueWatchingPolicy、DynamicShortcutPolicy、ResumeHistoryEntry）、kotlinx.coroutines（CancellationException、Dispatchers、flow.first、withContext）
[OUTPUT]: 导出 internal suspend openContinueWatchingShortcut(dependencies, navController, context)
[POS]: ui/navigation 的快捷方式导航适配层。AppNavHost 消费 CONTINUE_WATCHING 静态快捷方式时调用；在 Dispatchers.IO 经 getRecentHistory(HISTORY_FETCH_LIMIT) 有界读取最近历史并挑选最近未看完目标，再以 Dispatchers.Main.immediate 切回主线程经 navigateToPlayerTarget 复用同目标深链逻辑（传入 resolveObservedEngineMediaId 读取的引擎当前媒体 id，同目标保留当前播放页/队列/随机/循环状态）；无记录时在 IO 判断媒体库是否为空，再在主线程为空导航导入页，否则回到首页，并经 AppNoticeBus 投递资源提示（id 取资源条目名去重），确保 NavController 与提示投递始终在主线程调用。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.navigation

import android.content.Context
import androidx.navigation.NavHostController
import com.liyifan.oneframe.AppDependencies
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.ContinueWatchingPolicy
import com.liyifan.oneframe.domain.DynamicShortcutPolicy
import com.liyifan.oneframe.domain.ResumeHistoryEntry
import com.liyifan.oneframe.ui.notice.AppNotice
import com.liyifan.oneframe.ui.notice.AppNoticeBus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** 读取播放历史并打开最近未看完媒体；无记录时回到首页（媒体库为空则前往导入页）并提示，读取失败按无记录处理。 */
internal suspend fun openContinueWatchingShortcut(
    dependencies: AppDependencies,
    navController: NavHostController,
    context: Context,
) {
    val targetId = loadContinueWatchingTargetId(dependencies)
    if (targetId != null) {
        withContext(Dispatchers.Main.immediate) {
            navigateToPlayerTarget(
                navController = navController,
                targetMediaId = targetId,
                currentEngineMediaId = resolveObservedEngineMediaId(navController, dependencies),
            )
        }
        return
    }
    val libraryEmpty = isLibraryEmpty(dependencies)
    withContext(Dispatchers.Main.immediate) {
        navigateWhenNoContinueTarget(navController, libraryEmpty)
        postNoContinueTargetNotice(context)
    }
}

private suspend fun loadContinueWatchingTargetId(dependencies: AppDependencies): Long? = try {
    withContext(Dispatchers.IO) {
        val history = dependencies.repository.getRecentHistory(
            DynamicShortcutPolicy.HISTORY_FETCH_LIMIT,
        )
        ContinueWatchingPolicy.latestResumable(
            history.map { item ->
                ResumeHistoryEntry(
                    id = item.id,
                    lastPlayedAtMs = item.lastPlayedAt,
                    positionMs = item.positionMs,
                    durationMs = item.durationMs,
                    isWatchedCompleted = item.isWatchedCompleted,
                )
            },
        )
    }
} catch (cancellation: CancellationException) {
    throw cancellation
} catch (_: Exception) {
    null
}

private suspend fun isLibraryEmpty(dependencies: AppDependencies): Boolean = try {
    withContext(Dispatchers.IO) {
        dependencies.repository.observeFolders().first().isEmpty()
    }
} catch (cancellation: CancellationException) {
    throw cancellation
} catch (_: Exception) {
    false
}

private fun navigateWhenNoContinueTarget(
    navController: NavHostController,
    libraryEmpty: Boolean,
) {
    if (libraryEmpty) {
        navController.navigate(Routes.IMPORT) {
            launchSingleTop = true
        }
    } else if (!navController.popBackStack(Routes.HOME, inclusive = false)) {
        navController.navigate(Routes.HOME) {
            launchSingleTop = true
        }
    }
}

private fun postNoContinueTargetNotice(context: Context) {
    val emptyResId = R.string.shortcut_continue_empty
    AppNoticeBus.post(
        AppNotice.resource(
            id = context.resources.getResourceEntryName(emptyResId),
            resId = emptyResId,
        ),
    )
}
