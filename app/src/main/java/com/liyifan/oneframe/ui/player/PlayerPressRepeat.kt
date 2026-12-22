/*
[INPUT]: 依赖 Compose foundation（focusable、interaction.MutableInteractionSource/PressInteraction、gestures.awaitEachGesture/awaitFirstDown）、runtime（Composable、State、remember、rememberUpdatedState）、ui（Modifier、pointerInput、semantics role/onClick/semantics、Role）、ui.input.key（Key、KeyEventType、key、onKeyEvent、type）、ui.input.pointer.PointerInputScope、ui.unit.Dp、kotlinx.coroutines（coroutineScope、launch、delay）；依赖 domain.PlayerControlMath 的长按重复时序常量与 ui.components.appFocusRing
[OUTPUT]: 导出 PlayerPressRepeat.Options（可选 onPressEnd 松手回调、delayMs 延迟与 intervalMs 间隔策略）与 Modifier.seekPressRepeat(enabled, onClickLabel, focusCornerRadius, onClick, options) 修饰符（默认固定间隔长按重复，可注入倍速微调键的加速间隔）
[POS]: ui/player 步长键与倍速微调键的按下/长按交互层。PlayerControls.SeekStepButton、QueueMediaInfoSection.FrameStepAction 与 PlayerSpeedSheet 微调按钮用它替换 clickable：按下立即执行一次，按住达到阈值后按注入的间隔策略重复执行，松手或指针取消立即停止并回调可选的 onPressEnd；D-pad 确认键（方向中键/回车/空格）与语义 onClick 在单次激活后同样回调 onPressEnd，不参与指针手势，避免双触发。focusable 与 appFocusRing 共享同一 InteractionSource，聚焦时绘制 AppFocusIndication 焦点描边，按压事件绘制按压覆盖层。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.domain.PlayerControlMath
import com.liyifan.oneframe.ui.components.appFocusRing
import com.liyifan.oneframe.ui.theme.AppFocusDefaults
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object PlayerPressRepeat {
    data class Options(
        val onPressEnd: (() -> Unit)? = null,
        val delayMs: Long = PlayerControlMath.PRESS_REPEAT_DELAY_MS,
        val intervalMs: (Int) -> Long = { PlayerControlMath.PRESS_REPEAT_INTERVAL_MS },
    )
}

@Composable
fun Modifier.seekPressRepeat(
    enabled: Boolean = true,
    onClickLabel: String? = null,
    focusCornerRadius: Dp = AppFocusDefaults.CornerRadius,
    onClick: () -> Unit,
    options: PlayerPressRepeat.Options = PlayerPressRepeat.Options(),
): Modifier {
    val currentOnClick = rememberUpdatedState(onClick)
    val currentOnClickLabel = rememberUpdatedState(onClickLabel)
    val currentOnPressEnd = rememberUpdatedState(options.onPressEnd)
    val currentRepeatIntervalMs = rememberUpdatedState(options.intervalMs)
    val interactionSource = remember { MutableInteractionSource() }
    return this
        .appFocusRing(
            interactionSource = interactionSource,
            cornerRadius = focusCornerRadius,
            drawPressOverlay = true,
        )
        .pointerInput(enabled, options.delayMs) {
            if (!enabled) return@pointerInput
            pressRepeatPointerInput(
                interactionSource = interactionSource,
                currentOnClick = currentOnClick,
                currentOnPressEnd = currentOnPressEnd,
                delayMs = options.delayMs,
                currentRepeatIntervalMs = currentRepeatIntervalMs,
            )
        }
        .semantics(mergeDescendants = true) {
            if (enabled) {
                role = Role.Button
                onClick(label = currentOnClickLabel.value) {
                    currentOnClick.value()
                    currentOnPressEnd.value?.invoke()
                    true
                }
            }
        }
        .onKeyEvent { event ->
            if (!enabled || !event.key.isActivateKey()) return@onKeyEvent false
            if (event.type == KeyEventType.KeyDown) {
                currentOnClick.value()
                currentOnPressEnd.value?.invoke()
            }
            true
        }
        .focusable(interactionSource = interactionSource)
}

private suspend fun PointerInputScope.pressRepeatPointerInput(
    interactionSource: MutableInteractionSource,
    currentOnClick: State<() -> Unit>,
    currentOnPressEnd: State<(() -> Unit)?>,
    delayMs: Long,
    currentRepeatIntervalMs: State<(Int) -> Long>,
) {
    coroutineScope {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val press = PressInteraction.Press(down.position)
            interactionSource.tryEmit(press)
            down.consume()
            currentOnClick.value()
            var repeating = true
            val repeatJob = launch {
                delay(delayMs)
                var repeatIndex = 0
                while (repeating) {
                    currentOnClick.value()
                    delay(currentRepeatIntervalMs.value(repeatIndex).coerceAtLeast(1L))
                    repeatIndex++
                }
            }
            var completed = false
            try {
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (change == null || !change.pressed) {
                        change?.consume()
                        break
                    }
                    change.consume()
                }
                completed = true
            } finally {
                repeating = false
                repeatJob.cancel()
                interactionSource.tryEmit(
                    if (completed) {
                        PressInteraction.Release(press)
                    } else {
                        PressInteraction.Cancel(press)
                    },
                )
                currentOnPressEnd.value?.invoke()
            }
        }
    }
}

private fun Key.isActivateKey(): Boolean = this == Key.DirectionCenter ||
    this == Key.Enter ||
    this == Key.NumPadEnter ||
    this == Key.Spacebar
