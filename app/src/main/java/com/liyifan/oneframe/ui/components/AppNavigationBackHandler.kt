/*
[INPUT]: 依赖 androidx.navigationevent（NavigationEventInfo、NavigationEventTransitionState）与 androidx.navigationevent.compose（NavigationBackHandler、NavigationEventState、rememberNavigationEventState）
[OUTPUT]: 导出 AppNavigationBackHandler（按 enabled 注册返回处理器，手势完成才执行 onBack、取消执行 onBackCancelled）、rememberAppBackState（返回带过渡进度的状态）与 NavigationEventState.backGestureProgress（当前返回手势进度 0..1，无手势为 0）
[POS]: ui/components 的统一返回处理入口。目录、设置、收藏、导入与播放五页经它接管系统返回；搜索页不拦截系统返回，由 NavHost 预测式返回按进度驱动转场并在出栈后经 ViewModel.onCleared 清理会话，替代 androidx.activity.compose.PredictiveBackHandler；要求宿主经 LocalNavigationEventDispatcherOwner 提供分发器；不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.runtime.Composable
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.NavigationEventState
import androidx.navigationevent.compose.rememberNavigationEventState

@Composable
fun rememberAppBackState(): NavigationEventState<NavigationEventInfo.None> = rememberNavigationEventState(NavigationEventInfo.None)

@Composable
fun AppNavigationBackHandler(
    enabled: Boolean,
    state: NavigationEventState<NavigationEventInfo.None> = rememberAppBackState(),
    onBackCancelled: () -> Unit = {},
    onBack: () -> Unit,
) {
    NavigationBackHandler(
        state = state,
        isBackEnabled = enabled,
        onBackCompleted = onBack,
        onBackCancelled = onBackCancelled,
    )
}

/** 当前返回手势进度（0..1）；无进行中手势时为 0。 */
val NavigationEventState<*>.backGestureProgress: Float
    get() = (transitionState as? NavigationEventTransitionState.InProgress)?.latestEvent?.progress ?: 0f
