/*
[INPUT]: 依赖 android.os.SystemClock、android.view.MotionEvent；依赖 Compose foundation（awaitEachGesture、awaitFirstDown、layout.Box）、runtime（Composable、DisposableEffect、LaunchedEffect、SideEffect、Stable、State、getValue、mutableStateOf、remember、rememberUpdatedState、setValue、snapshotFlow）、ui（Modifier、geometry.Offset、input.pointer.pointerInput/PointerEvent/PointerInputChange/positionChanged、layout.onSizeChanged、platform.LocalDensity/LocalViewConfiguration、unit.IntSize）；依赖 kotlinx.coroutines（CancellationException、channels.Channel/ReceiveChannel、currentCoroutineContext、flow.collectLatest/distinctUntilChanged、isActive、launch、withTimeoutOrNull）与 kotlin.math.hypot；依赖 ui.player.gesture（PlayerGestureConfig、PlayerGestureEffect、PlayerGestureEngine、PlayerGestureEvent、PlayerGestureGeometry、PlayerGestureUiState）
[OUTPUT]: 导出 PlayerGestureLayerState（state: State<PlayerGestureUiState>、releaseLockedSpeed()、resetSession()、resetWhenDisabled 开关）、rememberPlayerGestureLayerState() 与 PlayerGestureLayer(config, state, onEffect, modifier, enabled)
[POS]: ui/components 的 Compose 手势翻译层与影片播放页宿主之间的桥接器。把单指原始触摸与定时唤醒翻译为 PlayerGestureEngine 事件：指针事件时间戳取事件自带的 PointerInputChange.uptimeMillis 并以 GestureEventClock 锚定事件时钟，定时唤醒与每帧 Advance 经同一时钟以 SystemClock.uptimeMillis 增量外推，使真机与测试中的事件、定时器和帧推进共享同一时基；第二指按下或系统取消转发 Cancel；按 engine.nextDeadlineMs() 用协程延迟精准唤醒 Advance（无 deadline 时空闲等待信号），仅在锁定圆环填充期间（SPEED_ADJUST 且 lockDownActive）以 withFrameMillis 每帧触发一次 Advance 刷新圆环进度，非填充期不持有帧回调；容器尺寸、密度与 touchSlop 变化时消费 engine.update 返回效果；状态持有器暴露 resetSession() 由宿主在媒体条目变化时调用 engine.reset 解除锁定倍速并清空手势瞬时状态；enabled 变 false 且 resetWhenDisabled 为真（默认）或离开组合时 engine.reset 并下发恢复效果，resetWhenDisabled 为假（锁定控件关闭输入）时仅关闭输入并保留锁定倍速供胶囊解除；PointerGestureSession 负责单指事件转发与第二指/系统取消失，状态持有器同时记录容器像素尺寸供宿主换算拖动比例。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import android.os.SystemClock
import android.view.MotionEvent
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.IntSize
import com.liyifan.oneframe.ui.player.gesture.PlayerGestureConfig
import com.liyifan.oneframe.ui.player.gesture.PlayerGestureEffect
import com.liyifan.oneframe.ui.player.gesture.PlayerGestureEngine
import com.liyifan.oneframe.ui.player.gesture.PlayerGestureEvent
import com.liyifan.oneframe.ui.player.gesture.PlayerGestureGeometry
import com.liyifan.oneframe.ui.player.gesture.PlayerGestureUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.hypot

private const val INITIAL_VIEWPORT_SIZE_PX: Float = 1f
private const val FALLBACK_DENSITY: Float = 1f
private const val ZERO_TOUCH_SLOP_PX: Float = 0f

/** 手势层向上暴露的只读状态与锁定倍速释放入口；由宿主 remember 持有并在组合间保留。 */
@Stable
class PlayerGestureLayerState internal constructor(initialState: PlayerGestureUiState) {
    private val mutableState = mutableStateOf(initialState)

    val state: State<PlayerGestureUiState>
        get() = mutableState

    /** 手势容器当前宽度（像素），供宿主把像素位移换算为画面比例。 */
    var viewportWidthPx: Float = 0f
        internal set

    /** 手势容器当前高度（像素），供宿主把纵向像素位移换算为画面比例。 */
    var viewportHeightPx: Float = 0f
        internal set

    /** 禁用输入时是否重置引擎；锁定控件关闭手势层时置 false 以保留锁定倍速供胶囊解除。 */
    var resetWhenDisabled: Boolean = true

    private var releaseLockedSpeedHandler: (() -> Unit)? = null
    private var resetSessionHandler: (() -> Unit)? = null

    internal fun publish(next: PlayerGestureUiState) {
        if (mutableState.value != next) {
            mutableState.value = next
        }
    }

    internal fun bindReleaseLockedSpeedHandler(handler: () -> Unit) {
        releaseLockedSpeedHandler = handler
    }

    internal fun bindResetSessionHandler(handler: () -> Unit) {
        resetSessionHandler = handler
    }

    /** 常驻倍速胶囊点击入口：释放锁定倍速并恢复进入前倍速。 */
    fun releaseLockedSpeed() {
        releaseLockedSpeedHandler?.invoke()
    }

    /** 媒体条目切换等会话级重置入口：解除锁定倍速并清空手势瞬时状态。 */
    fun resetSession() {
        resetSessionHandler?.invoke()
    }
}

@Composable
fun rememberPlayerGestureLayerState(): PlayerGestureLayerState = remember {
    PlayerGestureLayerState(PlayerGestureUiState(PlayerGestureUiState.Phase.IDLE))
}

/**
 * 把 Compose 指针事件与单调时钟翻译给 PlayerGestureEngine。
 * 引擎以空 key remember 跨重组保留；状态经 [state] 向上暴露，效果逐个回调 [onEffect]。
 */
@Composable
fun PlayerGestureLayer(
    config: PlayerGestureConfig,
    state: PlayerGestureLayerState,
    onEffect: (PlayerGestureEffect) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val engine = remember {
        PlayerGestureEngine(
            config = config,
            geometry = PlayerGestureGeometry(
                widthPx = INITIAL_VIEWPORT_SIZE_PX,
                density = FALLBACK_DENSITY,
                touchSlopPx = ZERO_TOUCH_SLOP_PX,
            ),
        )
    }
    val latestOnEffect by rememberUpdatedState(onEffect)
    val clock = remember { GestureEventClock() }
    val timerSignal = remember { Channel<Unit>(Channel.CONFLATED) }
    val density = LocalDensity.current.density
    val touchSlop = LocalViewConfiguration.current.touchSlop
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val geometry = PlayerGestureGeometry(
        widthPx = viewport.width.toFloat().coerceAtLeast(INITIAL_VIEWPORT_SIZE_PX),
        density = density,
        touchSlopPx = touchSlop,
    )

    fun publish(effects: List<PlayerGestureEffect>) {
        val nextState = engine.state
        val stateChanged = state.state.value != nextState
        state.publish(nextState)
        effects.forEach { effect -> latestOnEffect(effect) }
        if (stateChanged || effects.isNotEmpty()) {
            timerSignal.trySend(Unit)
        }
    }

    SideEffect {
        state.viewportWidthPx = geometry.widthPx
        state.viewportHeightPx = viewport.height.toFloat()
        publish(engine.update(config, geometry))
    }

    SideEffect {
        state.bindReleaseLockedSpeedHandler {
            publish(engine.releaseLockedSpeed())
        }
        state.bindResetSessionHandler {
            publish(engine.reset())
        }
    }

    if (enabled) {
        LaunchedEffect(engine, state) {
            launch { runDeadlineTimer(engine, clock, timerSignal) { effects -> publish(effects) } }
            launch { runSpeedAdjustFrameAdvance(engine, state, clock) { effects -> publish(effects) } }
        }
    }

    val resetWhenDisabled = state.resetWhenDisabled
    LaunchedEffect(engine, enabled, resetWhenDisabled) {
        if (!enabled && resetWhenDisabled) {
            publish(engine.reset())
        }
    }

    DisposableEffect(engine) {
        onDispose {
            val effects = engine.reset()
            state.publish(engine.state)
            effects.forEach { effect -> latestOnEffect(effect) }
        }
    }

    val gestureModifier = modifier
        .onSizeChanged { size -> viewport = size }
        .then(
            if (enabled) {
                Modifier.pointerInput(state) {
                    try {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val session = PointerGestureSession(engine, clock, touchSlop, down) { effects -> publish(effects) }
                            session.publishDown()
                            while (!session.isFinished) {
                                session.handleEvent(awaitPointerEvent())
                            }
                        }
                    } catch (cancelled: CancellationException) {
                        publish(engine.dispatch(PlayerGestureEvent.Cancel))
                        throw cancelled
                    }
                }
            } else {
                Modifier
            },
        )
    Box(modifier = gestureModifier)
}

private class PointerGestureSession(
    private val engine: PlayerGestureEngine,
    private val clock: GestureEventClock,
    private val touchSlopPx: Float,
    private val down: PointerInputChange,
    private val publish: (List<PlayerGestureEffect>) -> Unit,
) {
    private val downPosition: Offset = down.position
    private var consuming: Boolean = false
    private var ignoringPointer: Boolean = false
    private var finished: Boolean = false

    val isFinished: Boolean
        get() = finished

    fun publishDown() {
        val eventTimeMs = down.uptimeMillis
        clock.anchor(eventTimeMs)
        publish(
            engine.dispatch(
                PlayerGestureEvent.Down(down.position.x, down.position.y, eventTimeMs),
            ),
        )
    }

    fun handleEvent(event: PointerEvent) {
        if (ignoringPointer || isCancelEvent(event) || hasForeignPressed(event)) {
            handleAbort(event)
            return
        }
        val change = event.changes.firstOrNull { candidate -> candidate.id == down.id }
        if (change == null) {
            publishCancel()
            finished = true
            return
        }
        val eventTimeMs = change.uptimeMillis
        clock.anchor(eventTimeMs)
        if (!change.pressed) {
            publish(engine.dispatch(PlayerGestureEvent.Up(eventTimeMs)))
            if (consuming) change.consume()
            finished = true
            return
        }
        if (change.positionChanged()) {
            publish(
                engine.dispatch(
                    PlayerGestureEvent.Move(
                        x = change.position.x,
                        y = change.position.y,
                        timeMs = eventTimeMs,
                    ),
                ),
            )
            val delta = change.position - downPosition
            if (hypot(delta.x, delta.y) > touchSlopPx) {
                consuming = true
            }
        }
        if (consuming) change.consume()
    }

    private fun handleAbort(event: PointerEvent) {
        val systemCancel = isCancelEvent(event)
        if (!ignoringPointer) {
            publishCancel()
        }
        ignoringPointer = !systemCancel
        event.changes.forEach { change -> change.consume() }
        if (systemCancel || event.changes.none { change -> change.pressed }) {
            finished = true
        }
    }

    private fun publishCancel() {
        publish(engine.dispatch(PlayerGestureEvent.Cancel))
    }

    private fun isCancelEvent(event: PointerEvent): Boolean = event.motionEvent?.actionMasked == MotionEvent.ACTION_CANCEL

    private fun hasForeignPressed(event: PointerEvent): Boolean = event.changes.any { change -> change.id != down.id && change.pressed }
}

/**
 * 手势事件时钟：以指针事件自带的 uptimeMillis 为锚点，事件间隔用 SystemClock.uptimeMillis 增量外推。
 * 真机上两者同为 uptime 时基；测试中合成事件时间被锚定后，定时唤醒与帧推进仍与事件时间保持同一递增节拍。
 */
private class GestureEventClock {
    private var anchorEventMs: Long = 0L
    private var anchorSystemMs: Long = 0L
    private var anchored: Boolean = false

    fun anchor(eventTimeMs: Long) {
        anchorEventMs = eventTimeMs
        anchorSystemMs = SystemClock.uptimeMillis()
        anchored = true
    }

    fun nowMs(): Long = if (anchored) {
        anchorEventMs + (SystemClock.uptimeMillis() - anchorSystemMs).coerceAtLeast(0L)
    } else {
        SystemClock.uptimeMillis()
    }
}

private suspend fun runDeadlineTimer(
    engine: PlayerGestureEngine,
    clock: GestureEventClock,
    signal: ReceiveChannel<Unit>,
    publish: (List<PlayerGestureEffect>) -> Unit,
) {
    while (currentCoroutineContext().isActive) {
        val deadline = engine.nextDeadlineMs()
        if (deadline == null) {
            signal.receive()
        } else {
            val waitMs = deadline - clock.nowMs()
            if (waitMs > 0L) {
                withTimeoutOrNull(waitMs) { signal.receive() }
            }
            val nowMs = clock.nowMs()
            val pendingDeadline = engine.nextDeadlineMs()
            if (pendingDeadline != null && nowMs >= pendingDeadline) {
                publish(engine.dispatch(PlayerGestureEvent.Advance(nowMs)))
            }
        }
    }
}

private suspend fun runSpeedAdjustFrameAdvance(
    engine: PlayerGestureEngine,
    state: PlayerGestureLayerState,
    clock: GestureEventClock,
    publish: (List<PlayerGestureEffect>) -> Unit,
) {
    snapshotFlow {
        val current = state.state.value
        current.phase == PlayerGestureUiState.Phase.SPEED_ADJUST && current.lockDownActive
    }
        .distinctUntilChanged()
        .collectLatest { fillingLock ->
            if (!fillingLock) return@collectLatest
            while (currentCoroutineContext().isActive) {
                withFrameMillis {
                    publish(
                        engine.dispatch(PlayerGestureEvent.Advance(clock.nowMs())),
                    )
                }
                val current = state.state.value
                if (current.phase != PlayerGestureUiState.Phase.SPEED_ADJUST || !current.lockDownActive) break
            }
        }
}
