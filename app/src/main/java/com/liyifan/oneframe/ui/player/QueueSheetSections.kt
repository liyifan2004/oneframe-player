/*
[INPUT]: 依赖 Compose foundation（background、box.BoxScope、layout Box/Column/Row/Spacer/fillMaxWidth/height/offset/padding、lazy LazyItemScope/LazyListState）、animation.core.animateFloatAsState、Material3（Text）、runtime（Composable、getValue）、ui（Alignment、Modifier、draw.clip、graphics.graphicsLayer、semantics stateDescription、unit.IntOffset、zIndex）、ui.components（AppButton、AppButtonVariant、EmptyState）、ui.theme（AppComponentTokens、AppRadii、AppSpacing、AppTextStyles、Motion、Spacing、appDesignPalette）与 R.string.player_queue_* 资源、data.MediaItemEntity、domain.RepeatMode 与同包 QueueDragState、QueueDragCallbacks、queueDragReorder、QueueDragHandle、QUEUE_DRAG_LIFT_SCALE 与 QueueItemRow
[OUTPUT]: 导出 internal 数据类 QueueSheetDragRenderState、QueueSheetItemPresentation、QueueSheetItemQueueActions，internal 组合函数 QueueSheetDraggableItem（队列条目行：抬升缩放、动画落位、拖动把手与插入指示线）、QueueSheetUndoBlock（撤销移除行）与 QueueSheetEmptyBlock（空队列引导与去媒体库按钮）
[POS]: ui/player 播放队列弹层的条目与辅助区块渲染层。QueueSheet.kt 负责弹层骨架、模式区、列表头与状态编排，把可拖动条目行、撤销块与空态收敛在此；条目行经三个数据类分组传递手势、展示与动作，拖动偏移非零时在目标槽位沿拖动方向绘制 2dp accent 插入指示线。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.ui.components.AppButton
import com.liyifan.oneframe.ui.components.AppButtonVariant
import com.liyifan.oneframe.ui.components.EmptyState
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

/** 拖动排序渲染状态：手势、列表状态、重排回调与当前条目 id 列表。 */
internal class QueueSheetDragRenderState(
    val dragState: QueueDragState,
    val lazyListState: LazyListState,
    val callbacks: QueueDragCallbacks,
    val itemIds: () -> List<Long>,
)

/** 条目行展示与点击选择信息。 */
internal class QueueSheetItemPresentation(
    val currentMediaId: Long,
    val itemCount: Int,
    val upNextIndex: Int,
    val onSelectIndex: (Int) -> Unit,
)

/** 条目行移除与拖动排序动作。 */
internal class QueueSheetItemQueueActions(
    val onRemoveIndex: (Int) -> Unit,
    val onMoveIndex: (Int, Int) -> Unit,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LazyItemScope.QueueSheetDraggableItem(
    index: Int,
    item: MediaItemEntity,
    drag: QueueSheetDragRenderState,
    presentation: QueueSheetItemPresentation,
    queueActions: QueueSheetItemQueueActions,
) {
    val dragState = drag.dragState
    val isCurrent = item.id == presentation.currentMediaId
    val isDraggingOrSettling = dragState.draggingItemId == item.id
    val isActiveDrag = isDraggingOrSettling && !dragState.isSettling
    val liftFraction = animateFloatAsState(
        targetValue = if (isActiveDrag) 1f else 0f,
        animationSpec = Motion.short,
        label = "queueDragLift",
    )
    val dragModifiers = queueItemDragModifiers(item = item, drag = drag, isDraggingOrSettling = isDraggingOrSettling)
    val dragGestureModifier = dragModifiers.gesture
    val placementModifier = dragModifiers.placement
    Box(
        modifier = Modifier
            .zIndex(if (isDraggingOrSettling) 1f else 0f)
            .then(placementModifier),
    ) {
        Box(modifier = Modifier.padding(bottom = Spacing.s4)) {
            Box(
                modifier = queueItemLiftModifier(
                    dragState = dragState,
                    isDraggingOrSettling = isDraggingOrSettling,
                    liftFraction = { liftFraction.value },
                ),
            ) {
                QueueItemRow(
                    title = item.title,
                    durationMs = item.durationMs,
                    isCurrent = isCurrent,
                    isUpNext = index == presentation.upNextIndex,
                    onClick = { presentation.onSelectIndex(index) },
                    canRemove = presentation.itemCount > 1,
                    removeEnabled = !isCurrent,
                    onRemove = { queueActions.onRemoveIndex(index) },
                    isDragging = isActiveDrag,
                    dragHandle = if (presentation.itemCount > 1) {
                        {
                            QueueSheetDragHandle(
                                item = item,
                                index = index,
                                itemCount = presentation.itemCount,
                                onMoveIndex = queueActions.onMoveIndex,
                                dragGestureModifier = dragGestureModifier,
                            )
                        }
                    } else {
                        null
                    },
                )
            }
        }
        QueueDragInsertionLine(
            visible = isActiveDrag && dragState.dragOffsetY != 0f,
            draggingDown = dragState.isDraggingDown,
            liftFraction = { liftFraction.value },
        )
    }
}

private data class QueueItemDragModifiers(
    val gesture: Modifier,
    val placement: Modifier,
)

@OptIn(ExperimentalFoundationApi::class)
private fun LazyItemScope.queueItemDragModifiers(
    item: MediaItemEntity,
    drag: QueueSheetDragRenderState,
    isDraggingOrSettling: Boolean,
): QueueItemDragModifiers = QueueItemDragModifiers(
    gesture = Modifier.queueDragReorder(
        itemId = item.id,
        dragState = drag.dragState,
        lazyListState = drag.lazyListState,
        itemIds = drag.itemIds,
        callbacks = drag.callbacks,
    ),
    placement = if (isDraggingOrSettling) {
        Modifier
    } else {
        Modifier.animateItem(
            fadeInSpec = Motion.Enter.spec,
            fadeOutSpec = Motion.Exit.spec,
            placementSpec = Motion.shortSpring<IntOffset>(),
        )
    },
)

private fun queueItemLiftModifier(
    dragState: QueueDragState,
    isDraggingOrSettling: Boolean,
    liftFraction: () -> Float,
): Modifier = Modifier
    .fillMaxWidth()
    .graphicsLayer {
        translationY = if (isDraggingOrSettling) dragState.dragOffsetY else 0f
        val scale = 1f + (QUEUE_DRAG_LIFT_SCALE - 1f) * liftFraction()
        scaleX = scale
        scaleY = scale
    }

@Composable
private fun QueueSheetDragHandle(
    item: MediaItemEntity,
    index: Int,
    itemCount: Int,
    onMoveIndex: (Int, Int) -> Unit,
    dragGestureModifier: Modifier,
) {
    QueueDragHandle(
        title = item.title,
        index = index,
        itemCount = itemCount,
        onMoveIndex = onMoveIndex,
        gestureModifier = dragGestureModifier,
    )
}

@Composable
private fun BoxScope.QueueDragInsertionLine(
    visible: Boolean,
    draggingDown: Boolean,
    liftFraction: () -> Float,
) {
    if (!visible) return
    Box(
        modifier = Modifier
            .align(if (draggingDown) Alignment.BottomCenter else Alignment.TopCenter)
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = 1f + (QUEUE_DRAG_LIFT_SCALE - 1f) * liftFraction()
            }
            .height(AppComponentTokens.SelectionBorderWidth)
            .clip(AppRadii.pill)
            .background(appDesignPalette.accent),
    )
}

@Composable
internal fun QueueSheetUndoBlock(
    undoRemoveTitle: String?,
    onUndoRemove: () -> Unit,
) {
    val undoLabel = if (undoRemoveTitle.isNullOrBlank()) {
        stringResource(R.string.player_queue_undo_remove)
    } else {
        stringResource(R.string.player_queue_undo_remove_format, undoRemoveTitle)
    }
    val undoStateLabel = stringResource(R.string.player_queue_undo_remove_state)
    Column {
        Spacer(Modifier.height(Spacing.s8))
        SheetTextAction(
            text = undoLabel,
            enabled = true,
            onClick = onUndoRemove,
            modifier = Modifier.semantics { stateDescription = undoStateLabel },
            leadingIcon = AppIcons.Undo,
        )
    }
}

@Composable
internal fun QueueSheetEmptyBlock(onGoToLibrary: () -> Unit) {
    EmptyState(
        icon = AppIcons.QueueMusic,
        title = stringResource(R.string.player_queue_empty),
        description = stringResource(R.string.player_queue_empty_description),
        modifier = Modifier.padding(vertical = Spacing.s8),
        action = {
            AppButton(
                text = stringResource(R.string.player_queue_empty_go_library),
                onClick = onGoToLibrary,
                variant = AppButtonVariant.Primary,
            )
        },
    )
}
