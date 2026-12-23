/*
[INPUT]: 依赖 Compose foundation（background、border、gestures.awaitEachGesture/awaitFirstDown、hoverable、interaction.MutableInteractionSource、collectIsHoveredAsState、PressInteraction）、layout.Box、Material3.Text、runtime（Composable、CompositionLocalProvider、LaunchedEffect、Stable、getValue、mutableStateOf、remember、setValue）、ui（Modifier、pointerInput、input.pointer.PointerEventPass、platform.LocalDensity、platform.LocalViewConfiguration、ViewConfiguration、unit.Dp/IntOffset/IntRect/IntSize/LayoutDirection）、window（Popup、PopupPositionProvider、PopupProperties）、kotlinx.coroutines.delay 与 ui.theme（AppIconSize、AppComponentTokens、AppRadii、AppTextStyles、appDesignPalette）
[OUTPUT]: 导出 AppHintBubble 提示气泡组件（surface 底 + 1dp borderHairline + radiusSmall，caption 文字）与 internal 共享提示基础设施 HintVisibilityState（showFromLongPress 内置轻触觉）、rememberHintVisibilityState、ProvideHintLongPressTimeout、HintBubblePopup、Modifier.hideHintOnPointerMove 及长按/悬停延迟常量
[POS]: ui/components 的提示气泡唯一实现。供 AppIconButton 与 AppHudPill 等图标/胶囊控件在长按 400ms 或悬停 500ms 后以无投影、非聚焦 Popup 展示说明；气泡视觉引用新语义 token，定位居中于锚点上方或下方并夹取在窗口内；长按显示触发一次轻触觉并由 hideHintOnPointerMove 在手指移动超过触摸容差时立即隐藏。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.appDesignPalette
import kotlinx.coroutines.delay

internal const val HINT_LONG_PRESS_TIMEOUT_MILLIS: Long = 400L
internal const val HINT_HOVER_DELAY_MILLIS: Long = 500L

private val HintPaddingHorizontal: Dp = AppIconSize.s12 - AppComponentTokens.BadgeContentGap
private val HintPaddingVertical: Dp = AppComponentTokens.StatusDotSize

private val HintShape: Shape = RoundedCornerShape(AppRadii.small)

@Composable
fun AppHintBubble(
    text: String,
    modifier: Modifier = Modifier,
) {
    val palette = appDesignPalette
    Box(
        modifier = modifier
            .clip(HintShape)
            .background(palette.surface)
            .border(AppComponentTokens.HairlineWidth, palette.borderHairline, HintShape)
            .padding(horizontal = HintPaddingHorizontal, vertical = HintPaddingVertical),
    ) {
        Text(
            text = text,
            style = AppTextStyles.caption,
            color = palette.textPrimary,
        )
    }
}

@Stable
internal class HintVisibilityState {
    var visible: Boolean by mutableStateOf(false)
        private set

    fun show() {
        visible = true
    }

    fun showFromLongPress(haptics: AppHapticsController) {
        haptics.perform(HapticTier.TAP)
        visible = true
    }

    fun hide() {
        visible = false
    }
}

internal fun Modifier.hideHintOnPointerMove(hintState: HintVisibilityState): Modifier = pointerInput(hintState) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (awaitPointerMovedBeyondSlop(down)) {
            hintState.hide()
        }
    }
}

private suspend fun AwaitPointerEventScope.awaitPointerMovedBeyondSlop(down: PointerInputChange): Boolean {
    val slop = viewConfiguration.touchSlop
    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        val change = event.changes.firstOrNull { it.id == down.id } ?: return false
        if (!change.pressed) return false
        if ((change.position - down.position).getDistance() > slop) return true
    }
}

@Composable
internal fun rememberHintVisibilityState(
    interactionSource: MutableInteractionSource,
    enabled: Boolean,
): HintVisibilityState {
    val state = remember { HintVisibilityState() }
    val hovered by interactionSource.collectIsHoveredAsState()
    LaunchedEffect(hovered, enabled) {
        if (hovered && enabled) {
            delay(HINT_HOVER_DELAY_MILLIS)
            state.show()
        } else if (!hovered) {
            state.hide()
        }
    }
    LaunchedEffect(interactionSource, enabled) {
        if (!enabled) {
            state.hide()
        }
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Release, is PressInteraction.Cancel -> state.hide()
                else -> Unit
            }
        }
    }
    return state
}

@Composable
internal fun ProvideHintLongPressTimeout(content: @Composable () -> Unit) {
    val base = LocalViewConfiguration.current
    val overridden = remember(base) {
        object : ViewConfiguration by base {
            override val longPressTimeoutMillis: Long = HINT_LONG_PRESS_TIMEOUT_MILLIS
        }
    }
    CompositionLocalProvider(LocalViewConfiguration provides overridden, content = content)
}

@Composable
internal fun HintBubblePopup(text: String) {
    val density = LocalDensity.current
    val gapPx = with(density) { AppSpacing.tightGap.roundToPx() }
    val positionProvider = remember(gapPx) { HintPopupPositionProvider(gapPx) }
    Popup(
        popupPositionProvider = positionProvider,
        properties = PopupProperties(
            focusable = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
    ) {
        AppHintBubble(text = text)
    }
}

private class HintPopupPositionProvider(private val gapPx: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val maxX = (windowSize.width - popupContentSize.width).coerceAtLeast(0)
        val desiredX = anchorBounds.left + (anchorBounds.width - popupContentSize.width) / 2
        val x = desiredX.coerceIn(0, maxX)
        val belowY = anchorBounds.bottom + gapPx
        val aboveY = anchorBounds.top - popupContentSize.height - gapPx
        val y = if (belowY + popupContentSize.height <= windowSize.height) {
            belowY
        } else {
            aboveY.coerceAtLeast(0)
        }
        return IntOffset(x, y)
    }
}
