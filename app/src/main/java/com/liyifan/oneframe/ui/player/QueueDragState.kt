/*
[INPUT]: 依赖 Compose foundation（gestures.detectDragGesturesAfterLongPress、layout.Box/size、lazy.LazyListState）、Material3.Icon、runtime（Composable、mutableStateOf/mutableFloatStateOf/getValue/setValue）、ui（Alignment、Modifier、input.pointer.pointerInput、res.stringResource、semantics（contentDescription、customActions、CustomAccessibilityAction、semantics））、ui.theme（AppComponentTokens、AppIconSize、AppIcons.GripVertical、appColors）与 R.string.player_queue_* 资源
[OUTPUT]: 导出 internal QueueDragState、resolveQueueDropTargetIndex、Modifier.queueDragReorder 与 QueueDragHandle
[POS]: ui/player 播放队列弹层的拖动排序交互层。QueueSheetContent 为每个队列条目创建 QueueDragState 与 queueDragReorder 手势并传入 QueueDragHandle；手柄在 48dp 触控区内以长按拖动更新条目位移，松手时按 LazyListState 可见项中心距离解析落点下标并回调 onMoveIndex，同时提供 TalkBack 上移/下移自定义动作；不持有播放状态、不改队列数据。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.appColors
import kotlin.math.abs

/** 队列拖动排序的瞬时状态：被拖动条目 id 与其相对自身槽位的纵向位移。 */
internal class QueueDragState {
    var draggingItemId by mutableStateOf<Long?>(null)
    var dragOffsetY by mutableFloatStateOf(0f)

    fun start(itemId: Long) {
        draggingItemId = itemId
        dragOffsetY = 0f
    }

    fun moveBy(deltaY: Float) {
        dragOffsetY += deltaY
    }

    fun reset() {
        draggingItemId = null
        dragOffsetY = 0f
    }
}

/**
 * 根据被拖动条目中心纵坐标与各可见条目中心纵坐标，选距离最近的条目下标作为落点；
 * 可见列表为空时保持原下标。
 */
internal fun resolveQueueDropTargetIndex(
    draggedIndex: Int,
    draggedCenterY: Float,
    itemCenters: List<Pair<Int, Float>>,
): Int {
    if (itemCenters.isEmpty()) return draggedIndex
    return itemCenters.minByOrNull { (_, center) -> abs(center - draggedCenterY) }?.first ?: draggedIndex
}

internal fun Modifier.queueDragReorder(
    itemId: Long,
    dragState: QueueDragState,
    lazyListState: LazyListState,
    itemIds: () -> List<Long>,
    onMoveIndex: (Int, Int) -> Unit,
): Modifier = pointerInput(itemId) {
    detectDragGesturesAfterLongPress(
        onDragStart = { dragState.start(itemId) },
        onDrag = { change, dragAmount ->
            change.consume()
            dragState.moveBy(dragAmount.y)
        },
        onDragEnd = {
            val ids = itemIds()
            val fromIndex = ids.indexOf(itemId)
            val visible = lazyListState.layoutInfo.visibleItemsInfo
            val draggedInfo = visible.firstOrNull { it.key == itemId }
            if (fromIndex >= 0 && draggedInfo != null) {
                val draggedCenterY = draggedInfo.offset + draggedInfo.size / 2f + dragState.dragOffsetY
                val itemCenters = visible.mapNotNull { info ->
                    val key = info.key as? Long ?: return@mapNotNull null
                    val index = ids.indexOf(key)
                    if (index < 0) null else index to (info.offset + info.size / 2f)
                }
                val targetIndex = resolveQueueDropTargetIndex(
                    draggedIndex = fromIndex,
                    draggedCenterY = draggedCenterY,
                    itemCenters = itemCenters,
                )
                if (targetIndex != fromIndex) onMoveIndex(fromIndex, targetIndex)
            }
            dragState.reset()
        },
        onDragCancel = { dragState.reset() },
    )
}

@Composable
internal fun QueueDragHandle(
    title: String,
    index: Int,
    itemCount: Int,
    onMoveIndex: (Int, Int) -> Unit,
    gestureModifier: Modifier,
) {
    val dragLabel = stringResource(R.string.player_queue_drag_named_format, title)
    val moveUpLabel = stringResource(R.string.player_queue_move_up)
    val moveDownLabel = stringResource(R.string.player_queue_move_down)
    Box(
        modifier = Modifier
            .size(AppComponentTokens.IconButtonSize)
            .then(gestureModifier)
            .semantics(mergeDescendants = true) {
                contentDescription = dragLabel
                customActions = buildList {
                    if (index > 0) {
                        add(
                            CustomAccessibilityAction(moveUpLabel) {
                                onMoveIndex(index, index - 1)
                                true
                            },
                        )
                    }
                    if (index < itemCount - 1) {
                        add(
                            CustomAccessibilityAction(moveDownLabel) {
                                onMoveIndex(index, index + 1)
                                true
                            },
                        )
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = AppIcons.GripVertical,
            contentDescription = null,
            tint = appColors.textTertiary,
            modifier = Modifier.size(AppIconSize.s20),
        )
    }
}
