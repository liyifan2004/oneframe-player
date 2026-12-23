/*
[INPUT]: 依赖 Compose animation（AnimatedVisibility、EnterTransition.None、MutableTransitionState、fadeOut）、foundation（border、hoverable、gestures.awaitEachGesture/awaitFirstDown/detectTapGestures、interaction.MutableInteractionSource、collectIsHoveredAsState、layout（Arrangement、Box、Column、padding、widthIn）、background、clip）、Material3（MaterialTheme、Text）、runtime（Composable、LaunchedEffect、getValue、mutableStateOf、remember、setValue）、ui（Modifier、focus.onFocusChanged、graphics.Shape? 无、input.pointer.PointerEventPass/PointerId/PointerInputChange、platform.LocalDensity、unit.IntOffset）、window（Popup、PopupPositionProvider、PopupProperties）、ui.geometry.IntRect/IntSize、ui.unit.LayoutDirection、kotlinx.coroutines（delay、withTimeoutOrNull）；依赖 ui.theme（AppComponentTokens、AppLayout、AppSpacing、AppTextStyles、Motion、Spacing、appDesignPalette）与同包 ProvideHintLongPressTimeout、LocalAppHaptics、HapticTier
[OUTPUT]: 导出 internal AppTooltip(label, description, content)、internal 常量 APP_TOOLTIP_LONG_PRESS_MS（400ms）、APP_TOOLTIP_LONG_PRESS_HOLD_MS（1500ms）与 APP_TOOLTIP_HOVER_MS（500ms），内部组合 TooltipPopup 与 TooltipBubble 及手势辅助 detectTooltipLongPress/awaitReleaseOrMove
[POS]: ui/components 的统一提示气泡。自建气泡取代 Material3 PlainTooltip：surface 底 + 1dp borderHairline + radiusSmall 8dp、caption 字、无投影；长按 400ms 显示并触发一次轻触觉，手指移动超过触摸容差立即取消且不显示，松手或取消后继续显示 1500ms 再经 Motion.micro 淡出，气泡显示期间触摸屏幕任意位置经 Popup 外部点击立即隐藏；鼠标悬停 500ms 或焦点进入时在锚点下方居中显示名称与可选说明；内容提供 400ms 长按超时，包裹的按钮须经 combinedClickable（非空 onLongClick）承载点击，使长按后松手不触发点击；退出淡出遵循系统移除动画设置。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppDesignPalette
import com.liyifan.oneframe.ui.theme.AppLayout
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

internal const val APP_TOOLTIP_LONG_PRESS_MS: Long = 400L
internal const val APP_TOOLTIP_LONG_PRESS_HOLD_MS: Long = 1_500L
internal const val APP_TOOLTIP_HOVER_MS: Long = 500L

@Composable
internal fun AppTooltip(
    label: String,
    description: String? = null,
    content: @Composable () -> Unit,
) {
    if (label.isBlank()) {
        content()
        return
    }
    val palette = appDesignPalette
    val haptics = LocalAppHaptics.current
    val hoverInteractionSource = remember { MutableInteractionSource() }
    val hovered by hoverInteractionSource.collectIsHoveredAsState()
    var focused by remember { mutableStateOf(false) }
    var longPressVisible by remember { mutableStateOf(false) }
    var longPressReleased by remember { mutableStateOf(false) }
    var hoverVisible by remember { mutableStateOf(false) }
    val bubbleTransition = remember { MutableTransitionState(false) }
    LaunchedEffect(hovered) {
        if (hovered) {
            delay(APP_TOOLTIP_HOVER_MS)
            hoverVisible = true
        } else {
            hoverVisible = false
        }
    }
    LaunchedEffect(longPressVisible, longPressReleased) {
        if (longPressVisible && longPressReleased) {
            delay(APP_TOOLTIP_LONG_PRESS_HOLD_MS)
            longPressVisible = false
        }
    }
    val visible = hoverVisible || focused || longPressVisible
    bubbleTransition.targetState = visible
    val dismissBubble = {
        longPressVisible = false
        longPressReleased = false
        hoverVisible = false
    }
    val longPressInput = Modifier.pointerInput(label) {
        detectTooltipLongPress(
            onPressStart = dismissBubble,
            onLongPressShown = {
                haptics.perform(HapticTier.TAP)
                longPressVisible = true
            },
            onLongPressEnded = { longPressReleased = true },
            onLongPressCancelled = dismissBubble,
        )
    }
    Box(
        modifier = Modifier
            .hoverable(hoverInteractionSource)
            .onFocusChanged { focused = it.hasFocus }
            .then(longPressInput),
    ) {
        ProvideHintLongPressTimeout { content() }
        TooltipBubbleHost(label, description, palette, bubbleTransition, dismissBubble)
    }
}

@Composable
private fun TooltipBubbleHost(
    label: String,
    description: String?,
    palette: AppDesignPalette,
    transitionState: MutableTransitionState<Boolean>,
    onDismiss: () -> Unit,
) {
    if (transitionState.currentState || transitionState.targetState) {
        TooltipPopup(
            label = label,
            description = description,
            palette = palette,
            transitionState = transitionState,
            onDismiss = onDismiss,
        )
    }
}

private enum class TooltipGestureOutcome { Released, Cancelled }

private suspend fun PointerInputScope.detectTooltipLongPress(
    onPressStart: () -> Unit,
    onLongPressShown: () -> Unit,
    onLongPressEnded: () -> Unit,
    onLongPressCancelled: () -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(
            requireUnconsumed = false,
            pass = PointerEventPass.Initial,
        )
        onPressStart()
        val beforeTimeout = withTimeoutOrNull(APP_TOOLTIP_LONG_PRESS_MS) {
            awaitReleaseOrMove(down.id, down)
        }
        if (beforeTimeout != null) return@awaitEachGesture
        onLongPressShown()
        var settled = false
        try {
            val outcome = awaitReleaseOrMove(down.id, down)
            settled = true
            if (outcome == TooltipGestureOutcome.Cancelled) {
                onLongPressCancelled()
            } else {
                onLongPressEnded()
            }
        } finally {
            if (!settled) onLongPressCancelled()
        }
    }
}

private suspend fun AwaitPointerEventScope.awaitReleaseOrMove(
    downId: PointerId,
    down: PointerInputChange,
): TooltipGestureOutcome {
    val slop = viewConfiguration.touchSlop
    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        val change = event.changes.firstOrNull { it.id == downId } ?: return TooltipGestureOutcome.Cancelled
        if (!change.pressed) return TooltipGestureOutcome.Released
        if ((change.position - down.position).getDistance() > slop) return TooltipGestureOutcome.Cancelled
    }
}

@Composable
private fun TooltipPopup(
    label: String,
    description: String?,
    palette: AppDesignPalette,
    transitionState: MutableTransitionState<Boolean>,
    onDismiss: () -> Unit,
) {
    val gapPx = with(LocalDensity.current) { AppSpacing.inlineGap.roundToPx() }
    Popup(
        popupPositionProvider = remember(gapPx) { TooltipPositionProvider(gapPx) },
        onDismissRequest = onDismiss,
        properties = PopupProperties(
            focusable = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = true,
        ),
    ) {
        AnimatedVisibility(
            visibleState = transitionState,
            enter = EnterTransition.None,
            exit = fadeOut(animationSpec = Motion.micro),
        ) {
            TooltipBubble(
                label = label,
                description = description,
                palette = palette,
                modifier = Modifier.pointerInput(Unit) {
                    detectTapGestures(onPress = { onDismiss() })
                },
            )
        }
    }
}

@Composable
private fun TooltipBubble(
    label: String,
    description: String?,
    palette: AppDesignPalette,
    modifier: Modifier = Modifier,
) {
    val shape = AppShapeSmall
    Column(
        modifier = modifier
            .widthIn(max = AppLayout.singleColumnMaxWidth)
            .clip(shape)
            .background(palette.surface)
            .border(AppComponentTokens.HairlineWidth, palette.borderHairline, shape)
            .padding(horizontal = Spacing.s12, vertical = Spacing.s8),
        verticalArrangement = Arrangement.spacedBy(Spacing.s4),
    ) {
        Text(
            text = label,
            style = AppTextStyles.caption,
            color = palette.textPrimary,
        )
        if (!description.isNullOrBlank()) {
            Text(
                text = description,
                style = AppTextStyles.caption,
                color = palette.textSecondary,
            )
        }
    }
}

private class TooltipPositionProvider(private val gapPx: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val centeredX = anchorBounds.left + (anchorBounds.width - popupContentSize.width) / 2
        val maxX = (windowSize.width - popupContentSize.width).coerceAtLeast(0)
        val x = centeredX.coerceIn(0, maxX)
        val below = anchorBounds.bottom + gapPx
        val above = anchorBounds.top - popupContentSize.height - gapPx
        val y = if (below + popupContentSize.height <= windowSize.height) {
            below
        } else {
            above.coerceAtLeast(0)
        }
        return IntOffset(x, y)
    }
}
