/*
[INPUT]: 依赖 Compose foundation（gestures.detectDragGesturesAfterLongPress、gestures.scrollBy、layout.Box/size、lazy.LazyListState）、Material3.Icon、runtime（Composable、mutableFloatStateOf/mutableStateOf/getValue/setValue、snapshotFlow、withFrameNanos）、ui（Alignment、Modifier、input.pointer.pointerInput、res.stringResource、semantics（contentDescription、customActions、CustomAccessibilityAction、semantics））、ui.components.HapticTier 与 ui.theme（AppComponentTokens、AppIconSize、AppIcons.GripVertical、appColors）与 R.string.player_queue_* 资源、kotlinx.coroutines（coroutineScope/launch/currentCoroutineContext/isActive）与 flow（collectLatest/distinctUntilChanged/filter/first）
[OUTPUT]: 导出 internal QueueDragState、resolveQueueDropTargetIndex、QueueAutoScrollWindow、resolveQueueAutoScrollIntent、QUEUE_DRAG_LIFT_SCALE、QueueDragHapticEvent、queueDragHapticTier、QueueDragHapticTracker、QueueDragCallbacks、QueueSheetDragEffects、Modifier.queueDragReorder（接收 QueueDragCallbacks）与 QueueDragHandle
[POS]: ui/player 播放队列弹层的拖动与动效交互层。QueueSheetContent 为每个队列条目创建 QueueDragState 与 queueDragReorder 手势并传入 QueueDragHandle；长按拿起后条目跟手 1:1 并实时回调 onMoveIndex 让被越过条目经 animateItem 弹簧让位，QueueDragSession 在靠近上下边缘时按边缘距离自动滚动并更新落点，手势过程按拿起（PRIMARY）、越过条目（TAP）、落下（SELECT）三档触觉经 onHaptic 回调触发；QueueSheetDragEffects 监听拖动条目槽位变化补偿位移并在松手后以 Motion.medium 弹簧把偏移收敛回 0，同时驱动条目拿起/回落的抬升缩放动画；QueueDragState 记录起点槽位、累计手指位移与当前槽位并暴露 isDraggingDown 供插入指示线选择槽位上/下沿，同时提供 TalkBack 上移/下移自定义动作；不持有播放状态、不改队列数据。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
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
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.appColors
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

/** 拿起时条目放大比例（1.02–1.05 区间内的轻微抬升）。 */
internal const val QUEUE_DRAG_LIFT_SCALE: Float = 1.04f

/** 自动滚动最大速度相对边缘区宽度的每秒倍率。 */
private const val QUEUE_DRAG_AUTO_SCROLL_SPEED_FACTOR: Float = 14f

/** 单帧时间步长上限，避免卡顿后一次性滚过多个条目。 */
private const val QUEUE_DRAG_MAX_FRAME_SECONDS: Float = 0.05f

private const val NANOS_PER_SECOND: Float = 1_000_000_000f

/**
 * 队列拖动排序的瞬时状态：被拖动条目 id、相对当前槽位的纵向位移与 settling 标记。
 * 拖动中按「起点槽位 + 累计手指位移 - 当前布局槽位」计算位移，
 * 使重排与自动滚动改变槽位时条目仍保持视觉位置跟手。
 */
internal class QueueDragState {
    var draggingItemId by mutableStateOf<Long?>(null)
        private set
    var dragOffsetY by mutableFloatStateOf(0f)
        private set

    /** 松手后的回弹阶段：保持条目 id 与当前位移，由外部弹簧动画把位移收回 0。 */
    var isSettling by mutableStateOf(false)
        private set

    private var startSlotOffsetY: Float = 0f
    private var currentSlotOffsetY: Float = 0f
    private var totalDragY by mutableFloatStateOf(0f)
    private var draggedItemHeight: Float = 0f

    /** 是否处于手势拖动中（不包含松手回弹）。 */
    val isDraggingActive: Boolean
        get() = draggingItemId != null && !isSettling

    /** 被拖动条目的视觉中心纵坐标（与 LazyList 条目 offset 同坐标系）。 */
    val draggedCenterY: Float
        get() = startSlotOffsetY + totalDragY + draggedItemHeight / 2f

    /** 当前拖动方向是否向下（累计手指位移为正），供插入指示线选择槽位上沿或下沿。 */
    val isDraggingDown: Boolean
        get() = totalDragY > 0f

    fun start(itemId: Long, slotOffsetY: Float, itemHeight: Float) {
        isSettling = false
        startSlotOffsetY = slotOffsetY
        currentSlotOffsetY = slotOffsetY
        totalDragY = 0f
        draggedItemHeight = itemHeight
        dragOffsetY = 0f
        draggingItemId = itemId
    }

    fun moveBy(deltaY: Float) {
        if (draggingItemId == null || isSettling) return
        totalDragY += deltaY
        updateDragOffset()
    }

    /** 布局槽位变化（列表重排或自动滚动）时重算位移，保持条目视觉位置不变。 */
    fun onSlotOffsetChanged(slotOffsetY: Float) {
        if (draggingItemId == null || isSettling) return
        currentSlotOffsetY = slotOffsetY
        updateDragOffset()
    }

    fun beginSettle() {
        if (draggingItemId == null || isSettling) return
        isSettling = true
    }

    fun setSettledOffset(offsetY: Float) {
        if (draggingItemId == null || !isSettling) return
        dragOffsetY = offsetY
    }

    fun finishSettle() {
        if (draggingItemId == null) return
        reset()
    }

    fun reset() {
        draggingItemId = null
        isSettling = false
        dragOffsetY = 0f
        startSlotOffsetY = 0f
        currentSlotOffsetY = 0f
        totalDragY = 0f
        draggedItemHeight = 0f
    }

    private fun updateDragOffset() {
        dragOffsetY = startSlotOffsetY + totalDragY - currentSlotOffsetY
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

/** 自动滚动判定输入：列表视口范围、边缘区宽度与可滚动方向。 */
internal data class QueueAutoScrollWindow(
    val viewportStartOffset: Float,
    val viewportEndOffset: Float,
    val edgePx: Float,
    val canScrollBackward: Boolean,
    val canScrollForward: Boolean,
)

/**
 * 计算拖动中靠近列表上下边缘时的自动滚动倾向（-1..1，负值向上、正值向下、0 不滚动）。
 * 边缘触发区宽度取 window.edgePx，越靠近边缘倾向越强；列表已到边界时对应方向不滚动。
 */
internal fun resolveQueueAutoScrollIntent(
    draggedCenterY: Float,
    window: QueueAutoScrollWindow,
): Float {
    if (window.edgePx <= 0f) return 0f
    val topEdge = window.viewportStartOffset + window.edgePx
    val bottomEdge = window.viewportEndOffset - window.edgePx
    if (bottomEdge <= topEdge) return 0f
    return when {
        draggedCenterY < topEdge && window.canScrollBackward ->
            -((topEdge - draggedCenterY) / window.edgePx).coerceIn(0f, 1f)
        draggedCenterY > bottomEdge && window.canScrollForward ->
            ((draggedCenterY - bottomEdge) / window.edgePx).coerceIn(0f, 1f)
        else -> 0f
    }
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

/** 单条目拖动手势会话：把落点解析、重排回调、触觉与边缘自动滚动收敛在一个对象内。 */
private class QueueDragSession(
    private val itemId: Long,
    private val dragState: QueueDragState,
    private val lazyListState: LazyListState,
    private val itemIds: () -> List<Long>,
    private val callbacks: QueueDragCallbacks,
) {
    private val hapticTracker = QueueDragHapticTracker()

    fun onDragStart() {
        val info = lazyListState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == itemId }
        dragState.start(
            itemId = itemId,
            slotOffsetY = info?.offset?.toFloat() ?: 0f,
            itemHeight = info?.size?.toFloat() ?: 0f,
        )
        hapticTracker.onDragStart(itemIds().indexOf(itemId))?.let(callbacks.onHaptic)
    }

    fun onDrag(amountY: Float) {
        dragState.moveBy(amountY)
        updateTarget()
    }

    fun onDragEnd() {
        val ids = itemIds()
        val fromIndex = ids.indexOf(itemId)
        val targetIndex = resolveTarget(ids)
        if (fromIndex >= 0 && targetIndex != fromIndex) callbacks.onMoveIndex(fromIndex, targetIndex)
        hapticTracker.onDragEnd()?.let(callbacks.onHaptic)
        dragState.beginSettle()
    }

    fun onDragCancel() {
        hapticTracker.onDragCancel()
        dragState.reset()
    }

    /** 依据当前视觉位置解析目标下标，变化时回调重排并触发越过触觉。 */
    private fun updateTarget() {
        val ids = itemIds()
        val fromIndex = ids.indexOf(itemId)
        if (fromIndex < 0) return
        val targetIndex = resolveTarget(ids)
        if (targetIndex != fromIndex) callbacks.onMoveIndex(fromIndex, targetIndex)
        hapticTracker.onHover(targetIndex)?.let(callbacks.onHaptic)
    }

    private fun resolveTarget(ids: List<Long>): Int {
        val fromIndex = ids.indexOf(itemId)
        if (fromIndex < 0) return fromIndex
        val visible = lazyListState.layoutInfo.visibleItemsInfo
        if (visible.none { it.key == itemId }) return fromIndex
        val draggedCenterY = dragState.draggedCenterY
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

    private fun autoScrollIntent(edgePx: Float): Float {
        val info = lazyListState.layoutInfo
        return resolveQueueAutoScrollIntent(
            draggedCenterY = dragState.draggedCenterY,
            window = QueueAutoScrollWindow(
                viewportStartOffset = info.viewportStartOffset.toFloat(),
                viewportEndOffset = info.viewportEndOffset.toFloat(),
                edgePx = edgePx,
                canScrollBackward = lazyListState.canScrollBackward,
                canScrollForward = lazyListState.canScrollForward,
            ),
        )
    }

    /** 拖动中靠近上下边缘时按帧自动滚动列表，并随条目越过更新落点与触觉。 */
    suspend fun autoScroll(edgePx: Float) {
        val maxSpeedPxPerSecond = edgePx * QUEUE_DRAG_AUTO_SCROLL_SPEED_FACTOR
        while (currentCoroutineContext().isActive) {
            snapshotFlow { autoScrollIntent(edgePx) }.filter { it != 0f }.first()
            var lastFrameNanos = withFrameNanos { it }
            while (currentCoroutineContext().isActive) {
                val frameNanos = withFrameNanos { it }
                val deltaSeconds = ((frameNanos - lastFrameNanos) / NANOS_PER_SECOND)
                    .coerceIn(0f, QUEUE_DRAG_MAX_FRAME_SECONDS)
                lastFrameNanos = frameNanos
                val intent = autoScrollIntent(edgePx)
                val stillActive = dragState.isDraggingActive && dragState.draggingItemId == itemId
                if (!stillActive || intent == 0f) break
                lazyListState.scrollBy(intent * maxSpeedPxPerSecond * deltaSeconds)
                updateTarget()
            }
        }
    }
}

internal fun Modifier.queueDragReorder(
    itemId: Long,
    dragState: QueueDragState,
    lazyListState: LazyListState,
    itemIds: () -> List<Long>,
    callbacks: QueueDragCallbacks,
): Modifier = pointerInput(itemId) {
    val session = QueueDragSession(
        itemId = itemId,
        dragState = dragState,
        lazyListState = lazyListState,
        itemIds = itemIds,
        callbacks = callbacks,
    )
    val edgePx = AppComponentTokens.TouchTarget.toPx()
    coroutineScope {
        launch {
            snapshotFlow { dragState.isDraggingActive && dragState.draggingItemId == itemId }
                .distinctUntilChanged()
                .collectLatest { active ->
                    if (active) session.autoScroll(edgePx)
                }
        }
        detectDragGesturesAfterLongPress(
            onDragStart = { session.onDragStart() },
            onDrag = { change, dragAmount ->
                change.consume()
                session.onDrag(dragAmount.y)
            },
            onDragEnd = session::onDragEnd,
            onDragCancel = session::onDragCancel,
        )
    }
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

/** 拖动中的槽位补偿与松手回弹动画：把队列条目位移状态与 LazyColumn 布局槽位、弹簧收敛绑定。 */
@Composable
internal fun QueueSheetDragEffects(
    dragState: QueueDragState,
    lazyListState: LazyListState,
    draggingItemId: Long?,
) {
    LaunchedEffect(draggingItemId) {
        if (draggingItemId == null) return@LaunchedEffect
        snapshotFlow {
            lazyListState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.key == draggingItemId }
                ?.offset
        }.filterNotNull().collect { offset ->
            dragState.onSlotOffsetChanged(offset.toFloat())
        }
    }
    LaunchedEffect(draggingItemId, dragState.isSettling) {
        if (draggingItemId == null || !dragState.isSettling) return@LaunchedEffect
        animate(
            initialValue = dragState.dragOffsetY,
            targetValue = 0f,
            animationSpec = Motion.medium,
        ) { value, _ ->
            dragState.setSettledOffset(value)
        }
        dragState.finishSettle()
    }
}
