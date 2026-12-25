/*
[INPUT]: 依赖 Compose Material3（ModalBottomSheet、SheetState、MaterialTheme）、animation.core.Animatable、foundation（focusGroup、gestures.detectVerticalDragGestures、layout（Box、BoxWithConstraints、Column、WindowInsets、fillMaxWidth、heightIn、imePadding、size、windowInsetsPadding）、platform.testTag）、runtime（Composable、CompositionLocalProvider、LaunchedEffect、getValue、mutableStateOf、remember、setValue、withFrameNanos）、ui（Alignment、Modifier、MotionDurationScale、draw.clip、focus.FocusDirection、graphics.graphicsLayer、input.pointer.pointerInput、platform.LocalDensity/LocalFocusManager、unit.Dp）、ui.components（appSheetWindowInsets、rememberTelevisionOrKeyboardInput）、ui.notice.AppNoticeHost、ui.theme（AppComponentTokens、AppIconSize、AppRadii、AppTransparent、Motion、appDesignPalette）、domain（InteractionTiming、RepeatMode）、data.MediaItemEntity、util.AppLog、kotlinx.coroutines（currentCoroutineContext、delay）与同包 QueueSheetContent、QueueSheetDismissState、LocalQueueSheetDismissState、rememberQueueSheetDismissState、QueueSheetDismissThreshold、QUEUE_SHEET_DRAG_HANDLE_TEST_TAG
[OUTPUT]: 导出 internal PlayerQueueSheetHost（播放队列弹层专用宿主）与私有 QueueSheetHostData、QueueSheetHostActions、QueueSheetHostContent、QueueSheetModal、QueueSheetSurface、QueueSheetInitialFocusEffect、QueueSheetHandle
[POS]: ui/player 播放队列弹层的专用宿主。只服务队列面板：透明底 M3 ModalBottomSheet 关闭自带拖拽手势与默认拖柄，由 QueueSheetDismissState 驱动自绘 surface 的进场、阻尼跟手位移与退场淡出，最大高度为可用高度的 90%，拖柄与内容经 appSheetWindowInsets 避让底部系统栏与 TV 过扫描；内容经 LocalQueueSheetDismissState 注入同一关闭状态，列表头部状态 QueueSheetHostListState 透传恢复自动排序入口与撤销移除入口，选中条目先播退场动画再回调 onQueueDismiss 与 onSelectQueueIndex；其余弹层仍走 PlayerSheets.kt 的 PlayerBottomSheetHost。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.liyifan.oneframe.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.InteractionTiming
import com.liyifan.oneframe.domain.RepeatMode
import com.liyifan.oneframe.ui.components.appSheetWindowInsets
import com.liyifan.oneframe.ui.components.rememberTelevisionOrKeyboardInput
import com.liyifan.oneframe.ui.notice.AppNoticeHost
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTransparent
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay

private const val TAG = "QueueSheetHost"
private const val QUEUE_SHEET_MAX_HEIGHT_FRACTION: Float = 0.9f

/** 队列弹层列表头部的可选操作状态：手动排序重置入口与撤销移除入口。 */
private class QueueSheetHostListState(
    val canResetQueueOrder: () -> Boolean,
    val canUndoRemove: () -> Boolean,
    val undoRemoveTitle: () -> String?,
)

/** 队列弹层只读数据快照。 */
private class QueueSheetHostData(
    val queueItems: () -> List<MediaItemEntity>,
    val currentMediaId: Long,
    val repeatMode: () -> RepeatMode,
    val shuffleEnabled: () -> Boolean,
    val listState: QueueSheetHostListState,
)

/** 队列弹层用户动作回调集合。 */
private class QueueSheetHostActions(
    val onRepeatModeChange: (RepeatMode) -> Unit,
    val onShuffleToggle: () -> Unit,
    val onRemoveQueueIndex: (Int) -> Unit,
    val onMoveQueueIndex: (Int, Int) -> Unit,
    val onResetQueueOrder: () -> Unit,
    val onUndoRemove: () -> Unit,
)

/** 队列弹层内容的数据与回调快照，减少宿主组合函数参数与职责。 */
private class QueueSheetHostContent(
    val data: QueueSheetHostData,
    val actions: QueueSheetHostActions,
)

@Composable
internal fun PlayerQueueSheetHost(
    visible: Boolean,
    sheetState: SheetState,
    queueItems: () -> List<MediaItemEntity>,
    currentMediaId: Long,
    repeatMode: () -> RepeatMode,
    shuffleEnabled: () -> Boolean,
    canUndoRemove: () -> Boolean,
    undoRemoveTitle: () -> String?,
    onRepeatModeChange: (RepeatMode) -> Unit,
    onShuffleToggle: () -> Unit,
    onQueueDismiss: () -> Unit,
    onSelectQueueIndex: (Int) -> Unit,
    onRemoveQueueIndex: (Int) -> Unit,
    onMoveQueueIndex: (Int, Int) -> Unit = { _, _ -> },
    onUndoRemove: () -> Unit,
    canResetQueueOrder: () -> Boolean = { false },
    onResetQueueOrder: () -> Unit = {},
) {
    var rendered by remember { mutableStateOf(false) }
    LaunchedEffect(visible) {
        if (visible) {
            rendered = true
        } else if (rendered) {
            rendered = false
        }
    }
    if (!rendered) return
    val dismissState = rememberQueueSheetDismissState(onDismissRequest = onQueueDismiss)
    val content = QueueSheetHostContent(
        data = QueueSheetHostData(
            queueItems = queueItems,
            currentMediaId = currentMediaId,
            repeatMode = repeatMode,
            shuffleEnabled = shuffleEnabled,
            listState = QueueSheetHostListState(
                canResetQueueOrder = canResetQueueOrder,
                canUndoRemove = canUndoRemove,
                undoRemoveTitle = undoRemoveTitle,
            ),
        ),
        actions = QueueSheetHostActions(
            onRepeatModeChange = onRepeatModeChange,
            onShuffleToggle = onShuffleToggle,
            onRemoveQueueIndex = onRemoveQueueIndex,
            onMoveQueueIndex = onMoveQueueIndex,
            onResetQueueOrder = onResetQueueOrder,
            onUndoRemove = onUndoRemove,
        ),
    )
    QueueSheetModal(
        visible = visible,
        sheetState = sheetState,
        dismissState = dismissState,
        content = content,
        onSelectIndex = { index ->
            dismissState.requestDismiss {
                onQueueDismiss()
                onSelectQueueIndex(index)
            }
        },
    )
}

@Composable
private fun QueueSheetModal(
    visible: Boolean,
    sheetState: SheetState,
    dismissState: QueueSheetDismissState,
    content: QueueSheetHostContent,
    onSelectIndex: (Int) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = { dismissState.requestDismiss() },
        sheetState = sheetState,
        containerColor = AppTransparent,
        shape = MaterialTheme.shapes.extraLarge,
        dragHandle = null,
        sheetGesturesEnabled = false,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        QueueSheetInitialFocusEffect(visible = visible)
        val density = LocalDensity.current
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .focusGroup()
                .imePadding(),
        ) {
            QueueSheetSurface(
                dismissState = dismissState,
                thresholdPx = with(density) { QueueSheetDismissThreshold.toPx() },
                exitOffsetPx = with(density) { Motion.Exit.offsetY.toPx() },
                content = content,
                onSelectIndex = onSelectIndex,
            )
            Box(modifier = Modifier.matchParentSize()) {
                AppNoticeHost()
            }
        }
    }
}

@Composable
private fun QueueSheetInitialFocusEffect(visible: Boolean) {
    val focusManager = LocalFocusManager.current
    val keyboardOrTelevisionInput = rememberTelevisionOrKeyboardInput()
    LaunchedEffect(visible, keyboardOrTelevisionInput) {
        if (!visible || !keyboardOrTelevisionInput) return@LaunchedEffect
        withFrameNanos { }
        var focused = runCatching {
            focusManager.moveFocus(FocusDirection.Next)
        }.getOrDefault(false)
        if (!focused) {
            delay(InteractionTiming.SheetInitialFocusRetryDelayMs)
            focused = runCatching {
                focusManager.moveFocus(FocusDirection.Next)
            }.getOrDefault(false)
        }
        if (!focused) {
            AppLog.w(TAG, "队列弹层初始焦点定位失败，未找到可聚焦节点")
        }
    }
}

@Composable
private fun QueueSheetSurface(
    dismissState: QueueSheetDismissState,
    thresholdPx: Float,
    exitOffsetPx: Float,
    content: QueueSheetHostContent,
    onSelectIndex: (Int) -> Unit,
) {
    val density = LocalDensity.current
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val appear = remember { Animatable(0f) }
        LaunchedEffect(Unit) {
            val animationsDisabled =
                (currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f) <= 0f
            if (animationsDisabled) {
                appear.snapTo(1f)
            } else {
                appear.animateTo(1f, Motion.medium)
            }
        }
        val sheetShape = MaterialTheme.shapes.extraLarge
        val maxSheetHeight = maxHeight * QUEUE_SHEET_MAX_HEIGHT_FRACTION
        val enterOffsetPx = with(density) { maxSheetHeight.toPx() }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxSheetHeight)
                .graphicsLayer {
                    val appearValue = appear.value
                    alpha = appearValue * (1f - dismissState.exitProgress)
                    translationY = (1f - appearValue) * enterOffsetPx +
                        dismissState.dragOffsetPx +
                        dismissState.exitProgress * exitOffsetPx
                }
                .clip(sheetShape)
                .background(appDesignPalette.surface, sheetShape)
                .windowInsetsPadding(appSheetWindowInsets()),
        ) {
            QueueSheetHandle(dismissState = dismissState, thresholdPx = thresholdPx)
            CompositionLocalProvider(LocalQueueSheetDismissState provides dismissState) {
                val data = content.data
                val actions = content.actions
                QueueSheetContent(
                    items = data.queueItems(),
                    currentMediaId = data.currentMediaId,
                    repeatMode = data.repeatMode(),
                    onRepeatModeChange = actions.onRepeatModeChange,
                    shuffleEnabled = data.shuffleEnabled(),
                    onShuffleToggle = actions.onShuffleToggle,
                    onSelectIndex = onSelectIndex,
                    onRemoveIndex = actions.onRemoveQueueIndex,
                    onMoveIndex = actions.onMoveQueueIndex,
                    canResetQueueOrder = data.listState.canResetQueueOrder(),
                    onResetQueueOrder = actions.onResetQueueOrder,
                    canUndoRemove = data.listState.canUndoRemove(),
                    undoRemoveTitle = data.listState.undoRemoveTitle(),
                    onUndoRemove = actions.onUndoRemove,
                    onClose = { dismissState.requestDismiss() },
                )
            }
        }
    }
}

@Composable
private fun QueueSheetHandle(
    dismissState: QueueSheetDismissState,
    thresholdPx: Float,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AppComponentTokens.TouchTarget)
            .testTag(QUEUE_SHEET_DRAG_HANDLE_TEST_TAG)
            .pointerInput(dismissState, thresholdPx) {
                detectVerticalDragGestures(
                    onDragStart = { dismissState.beginHandleGesture() },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        dismissState.onDrag(dragAmount)
                    },
                    onDragEnd = { dismissState.settleAfterDrag() },
                    onDragCancel = { dismissState.cancelDrag() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = AppIconSize.s32, height = AppComponentTokens.ProgressHeight)
                .clip(AppRadii.pill)
                .background(appDesignPalette.borderControl),
        )
    }
}

/** 队列列表分区标题行：手动排序生效时在右侧显示显式「恢复自动排序」文字按钮。 */
@Composable
internal fun QueueSheetListHeader(
    compactLayout: Boolean,
    canResetQueueOrder: Boolean,
    onResetQueueOrder: () -> Unit,
) {
    Column {
        Spacer(Modifier.height(if (compactLayout) Spacing.s8 else AppSpacing.blockGap))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlayerSheetSectionTitle(
                text = stringResource(R.string.player_queue_section_list),
                modifier = Modifier.weight(1f),
            )
            if (canResetQueueOrder) {
                val restoreStateLabel = stringResource(R.string.player_queue_restore_auto_order_state)
                SheetTextAction(
                    text = stringResource(R.string.player_queue_restore_auto_order),
                    enabled = true,
                    onClick = onResetQueueOrder,
                    modifier = Modifier.semantics { stateDescription = restoreStateLabel },
                )
            }
        }
        Spacer(Modifier.height(Spacing.s8))
    }
}
