/*
[INPUT]: 依赖 Compose animation.core（Animatable、animate）、runtime（Composable、Stable、getValue、mutableFloatStateOf、mutableStateOf、remember、rememberCoroutineScope、rememberUpdatedState、setValue）、ui（MotionDurationScale、unit.Dp）、ui.theme（AppComponentTokens、AppIconSize、Motion）与 kotlinx.coroutines（CoroutineScope、Job、currentCoroutineContext、launch）
[OUTPUT]: 导出 internal 常量 QueueSheetDismissThreshold、QUEUE_SHEET_CONTENT_TEST_TAG、QUEUE_SHEET_DRAG_HANDLE_TEST_TAG；纯规则 shouldAllowQueueSheetDismissGesture、shouldConsumeQueueSheetDismissDrag、resolveQueueSheetDragOffset、shouldDismissQueueSheet；内部状态类 QueueSheetDismissState、LocalQueueSheetDismissState 与可组合 rememberQueueSheetDismissState、rememberQueueSheetNestedScrollConnection
[POS]: ui/player 播放队列弹层的下滑关闭状态机。列表仅在手势起点位于顶部（canScrollBackward=false）时允许把继续下滑交给弹层关闭；列表已滚动时锁存禁止关闭直到下次手势。下拉位移经递减阻力阻尼跟手，松手达到阈值触发退出动画并回调，未达阈值经 Motion.micro 回弹。rememberQueueSheetNestedScrollConnection 在列表拖动排序期间屏蔽下拉关闭；由 QueueSheetContent、PlayerQueueSheetHost 与单测共用。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.animation.core.animate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.Motion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal val QueueSheetDismissThreshold: Dp = AppComponentTokens.TouchTarget + AppIconSize.s16

internal const val QUEUE_SHEET_CONTENT_TEST_TAG: String = "queueSheetContent"
internal const val QUEUE_SHEET_DRAG_HANDLE_TEST_TAG: String = "queueSheetDragHandle"

private const val DRAG_RESISTANCE_START: Float = 0.55f
private const val DRAG_RESISTANCE_MIN: Float = 0.25f

/** 只有手势开始时列表已经位于顶部，才允许把列表下滑转为弹层关闭。 */
internal fun shouldAllowQueueSheetDismissGesture(listCanScrollBackward: Boolean): Boolean = !listCanScrollBackward

/** 列表已滚动的可见剩余下拉量只在手势锁存允许关且 delta 向下时被弹层消费。 */
internal fun shouldConsumeQueueSheetDismissDrag(
    gestureAllowsDismiss: Boolean,
    availableDeltaY: Float,
): Boolean = gestureAllowsDismiss && availableDeltaY > 0f

/**
 * 下拉阻尼位移：向下拖动按当前位移递减阻力（起点 0.55 渐变到 0.25），越拉越沉；
 * 向上拖动 1:1 收回已有位移，位移恒不小于 0。
 */
internal fun resolveQueueSheetDragOffset(
    currentOffsetPx: Float,
    deltaPx: Float,
    thresholdPx: Float,
): Float {
    if (deltaPx <= 0f) return (currentOffsetPx + deltaPx).coerceAtLeast(0f)
    val resistanceSpan = (thresholdPx * 2f).coerceAtLeast(1f)
    val progress = (currentOffsetPx / resistanceSpan).coerceIn(0f, 1f)
    val resistance = DRAG_RESISTANCE_START - (DRAG_RESISTANCE_START - DRAG_RESISTANCE_MIN) * progress
    return (currentOffsetPx + deltaPx * resistance).coerceAtLeast(0f)
}

internal fun shouldDismissQueueSheet(offsetPx: Float, thresholdPx: Float): Boolean = thresholdPx > 0f && offsetPx >= thresholdPx

/** 队列弹层下滑关闭状态：跟手位移、手势锁存、回弹与退出回调。 */
@Stable
internal class QueueSheetDismissState(
    private val scope: CoroutineScope,
    private val thresholdPx: () -> Float,
    private val onDismissRequest: () -> Unit,
) {
    var dragOffsetPx by mutableFloatStateOf(0f)
        private set
    var exitProgress by mutableFloatStateOf(0f)
        private set
    var dismissing by mutableStateOf(false)
        private set

    private var gestureAllowsDismiss = true
    private var animationJob: Job? = null

    fun beginListGesture(listCanScrollBackward: Boolean) {
        gestureAllowsDismiss = shouldAllowQueueSheetDismissGesture(listCanScrollBackward)
    }

    fun beginHandleGesture() {
        gestureAllowsDismiss = true
    }

    fun canConsumeListDrag(availableDeltaY: Float): Boolean = shouldConsumeQueueSheetDismissDrag(gestureAllowsDismiss, availableDeltaY)

    /** 累加阻尼后的向下位移，返回本次实际消耗的位移。 */
    fun onDrag(deltaY: Float): Float {
        if (dismissing) return 0f
        cancelAnimation()
        val previous = dragOffsetPx
        val next = resolveQueueSheetDragOffset(previous, deltaY, thresholdPx())
        dragOffsetPx = next
        return next - previous
    }

    /** 松手结算：有位移时达到阈值走退出动画，未达阈值回弹；无位移返回 false 交还列表惯性。 */
    fun settleAfterDrag(): Boolean {
        if (dismissing) return true
        val offset = dragOffsetPx
        if (offset <= 0f) return false
        if (shouldDismissQueueSheet(offset, thresholdPx())) {
            requestDismiss()
        } else {
            animateBackToRest(offset)
        }
        return true
    }

    fun cancelDrag() {
        if (dismissing) return
        val offset = dragOffsetPx
        if (offset <= 0f) return
        animateBackToRest(offset)
    }

    fun requestDismiss(afterDismiss: (() -> Unit)? = null) {
        if (dismissing) return
        dismissing = true
        cancelAnimation()
        val finish = { (afterDismiss ?: onDismissRequest)() }
        if (animationsDisabled()) {
            dragOffsetPx = 0f
            exitProgress = 1f
            finish()
            return
        }
        animationJob = scope.launch {
            animate(
                initialValue = exitProgress,
                targetValue = 1f,
                animationSpec = Motion.medium,
            ) { value, _ ->
                exitProgress = value
            }
            dragOffsetPx = 0f
            finish()
        }
    }

    private fun animateBackToRest(initial: Float) {
        if (animationsDisabled()) {
            dragOffsetPx = 0f
            return
        }
        cancelAnimation()
        animationJob = scope.launch {
            animate(
                initialValue = initial,
                targetValue = 0f,
                animationSpec = Motion.micro,
            ) { value, _ ->
                dragOffsetPx = value
            }
        }
    }

    private fun animationsDisabled(): Boolean = (scope.coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f) <= 0f

    private fun cancelAnimation() {
        animationJob?.cancel()
        animationJob = null
    }
}

/** 队列弹层宿主经此向 QueueSheetContent 注入唯一关闭状态；独立渲染时内容自建默认状态。 */
internal val LocalQueueSheetDismissState = staticCompositionLocalOf<QueueSheetDismissState?> { null }

@Composable
internal fun rememberQueueSheetDismissState(
    onDismissRequest: () -> Unit,
    thresholdPx: Float? = null,
): QueueSheetDismissState {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val resolvedThresholdPx = thresholdPx ?: with(density) { QueueSheetDismissThreshold.toPx() }
    val latestOnDismissRequest = rememberUpdatedState(onDismissRequest)
    return remember(scope, resolvedThresholdPx) {
        QueueSheetDismissState(
            scope = scope,
            thresholdPx = { resolvedThresholdPx },
            onDismissRequest = { latestOnDismissRequest.value() },
        )
    }
}

/** 队列面板嵌套滚动连接：拖动排序期间忽略下拉关闭，其余路径沿用原有下拉阻尼关闭。 */
@Composable
internal fun rememberQueueSheetNestedScrollConnection(
    dismissState: QueueSheetDismissState,
    thresholdPx: Float,
    dragState: QueueDragState,
): NestedScrollConnection = remember(dismissState, thresholdPx, dragState) {
    object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (dragState.draggingItemId != null ||
                source != NestedScrollSource.UserInput ||
                available.y >= 0f
            ) {
                return Offset.Zero
            }
            return Offset(0f, dismissState.onDrag(available.y))
        }

        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource,
        ): Offset {
            if (dragState.draggingItemId != null ||
                source != NestedScrollSource.UserInput ||
                !dismissState.canConsumeListDrag(available.y)
            ) {
                return Offset.Zero
            }
            return Offset(0f, dismissState.onDrag(available.y))
        }

        override suspend fun onPreFling(available: Velocity): Velocity = when {
            dragState.draggingItemId != null -> Velocity.Zero
            dismissState.settleAfterDrag() -> available
            else -> Velocity.Zero
        }
    }
}
