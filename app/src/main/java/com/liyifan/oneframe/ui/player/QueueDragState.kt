/*
[INPUT]: 依赖 Compose foundation（gestures.detectDragGesturesAfterLongPress、layout.Box/size、lazy.LazyListState）、Material3.Icon、runtime（Composable、mutableStateOf/mutableFloatStateOf/getValue/setValue）、ui（Alignment、Modifier、input.pointer.pointerInput、res.stringResource、semantics（contentDescription、customActions、CustomAccessibilityAction、semantics））、ui.components.HapticTier 与 ui.theme（AppComponentTokens、AppIconSize、AppIcons.GripVertical、appColors）与 R.string.player_queue_* 资源
[OUTPUT]: 导出 internal QueueDragState、resolveQueueDropTargetIndex、QueueDragHapticEvent、queueDragHapticTier、QueueDragHapticTracker、QueueDragCallbacks、Modifier.queueDragReorder（接收 QueueDragCallbacks）与 QueueDragHandle
[POS]: ui/player 播放队列弹层的拖动排序交互层。QueueSheetContent 为每个队列条目创建 QueueDragState 与 queueDragReorder 手势并传入 QueueDragHandle；手柄在 48dp 触控区内以长按拖动更新条目位移，手势过程按拿起（PRIMARY）、越过条目（TAP）、落下（SELECT）三档触觉经 onHaptic 回调触发，松手时按 LazyListState 可见项中心距离解析落点下标并回调 onMoveIndex，同时提供 TalkBack 上移/下移自定义动作；不持有播放状态、不改队列数据。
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
import com.liyifan.oneframe.ui.components.HapticTier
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

/** 拖动排序的三类触觉事件：拿起、越过条目边界、落下。 */
internal enum class QueueDragHapticEvent {
    PICKED_UP,
    CROSSED,
    DROPPED,
}

/** 拖动排序触觉语义分档：拿起用主操作档，越过用普通点按档（最轻刻度），落下用选择档。 */
internal fun queueDragHapticTier(event: QueueDragHapticEvent): HapticTier = when (event) {
    QueueDragHapticEvent.PICKED_UP -> HapticTier.PRIMARY
    QueueDragHapticEvent.CROSSED -> HapticTier.TAP
    QueueDragHapticEvent.DROPPED -> HapticTier.SELECT
}

/** 队列拖动排序回调集合：排序提交回调与三档触觉事件回调。 */
internal class QueueDragCallbacks(
    val onMoveIndex: (Int, Int) -> Unit,
    val onHaptic: (QueueDragHapticEvent) -> Unit,
)

/** 单次拖动手势的触觉事件去重器：拿起与落下各一次，每个新的悬停目标下标触发一次越过。 */
internal class QueueDragHapticTracker {
    private var active = false
    private var lastTargetIndex = -1

    fun onDragStart(fromIndex: Int): QueueDragHapticEvent? {
        if (active) return null
        active = true
        lastTargetIndex = fromIndex
        return QueueDragHapticEvent.PICKED_UP
    }

    fun onHover(targetIndex: Int): QueueDragHapticEvent? {
        if (!active || targetIndex == lastTargetIndex) return null
        lastTargetIndex = targetIndex
        return QueueDragHapticEvent.CROSSED
    }

    fun onDragEnd(): QueueDragHapticEvent? {
        if (!active) return null
        active = false
        return QueueDragHapticEvent.DROPPED
    }

    fun onDragCancel() {
        active = false
    }
}

private fun resolveQueueDragTargetIndex(
    itemId: Long,
    dragState: QueueDragState,
    lazyListState: LazyListState,
    ids: List<Long>,
): Int {
    val fromIndex = ids.indexOf(itemId)
    if (fromIndex < 0) return fromIndex
    val visible = lazyListState.layoutInfo.visibleItemsInfo
    val draggedInfo = visible.firstOrNull { it.key == itemId } ?: return fromIndex
    val draggedCenterY = draggedInfo.offset + draggedInfo.size / 2f + dragState.dragOffsetY
    val itemCenters = visible.mapNotNull { info ->
        val key = info.key as? Long ?: return@mapNotNull null
        val index = ids.indexOf(key)
        if (index < 0) null else index to (info.offset + info.size / 2f)
    }
    return resolveQueueDropTargetIndex(
        draggedIndex = fromIndex,
        draggedCenterY = draggedCenterY,
        itemCenters = itemCenters,
    )
}

internal fun Modifier.queueDragReorder(
    itemId: Long,
    dragState: QueueDragState,
    lazyListState: LazyListState,
    itemIds: () -> List<Long>,
    callbacks: QueueDragCallbacks,
): Modifier = pointerInput(itemId) {
    val hapticTracker = QueueDragHapticTracker()
    detectDragGesturesAfterLongPress(
        onDragStart = {
            dragState.start(itemId)
            hapticTracker.onDragStart(itemIds().indexOf(itemId))?.let(callbacks.onHaptic)
        },
        onDrag = { change, dragAmount ->
            change.consume()
            dragState.moveBy(dragAmount.y)
            val targetIndex = resolveQueueDragTargetIndex(
                itemId = itemId,
                dragState = dragState,
                lazyListState = lazyListState,
                ids = itemIds(),
            )
            hapticTracker.onHover(targetIndex)?.let(callbacks.onHaptic)
        },
        onDragEnd = {
            val ids = itemIds()
            val fromIndex = ids.indexOf(itemId)
            val targetIndex = resolveQueueDragTargetIndex(
                itemId = itemId,
                dragState = dragState,
                lazyListState = lazyListState,
                ids = ids,
            )
            if (fromIndex >= 0 && targetIndex != fromIndex) callbacks.onMoveIndex(fromIndex, targetIndex)
            hapticTracker.onDragEnd()?.let(callbacks.onHaptic)
            dragState.reset()
        },
        onDragCancel = {
            hapticTracker.onDragCancel()
            dragState.reset()
        },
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
