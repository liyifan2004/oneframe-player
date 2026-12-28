/*
[INPUT]: 依赖 Compose animation.core.animateFloatAsState、foundation（background、border、clickable、focusable、gestures.detectTapGestures、interaction.MutableInteractionSource、layout（Arrangement、Box、Column、Row、Spacer、height、heightIn、padding、size、width、WindowInsets/safeDrawing/windowInsetsPadding）、shape.CircleShape）、Material3（Icon、Text）、runtime（Composable、LaunchedEffect、getValue、remember、rememberUpdatedState）、ui（Alignment、Modifier、draw.clip、focus.FocusRequester/focusProperties、graphics.Color/graphicsLayer、platform.LocalFocusManager、input.key Key/KeyEventType/key/onPreviewKeyEvent/type、input.pointer.pointerInput、res.stringResource、semantics（Role/contentDescription/onClick/role/semantics/stateDescription））、ui.components（AppFocusIconButton、rememberTelevisionOrKeyboardInput）、ui.theme（AppComponentTokens、AppIconSize、AppIcons、AppSpacing、AppTextStyles、MediaOverlayTokens、Motion）、R.string.player_* 资源、domain.InteractionTiming、kotlinx.coroutines.delay
[OUTPUT]: 导出 PlayerLockOverlay（BoxScope 透明锁定点击捕获、角落 48dp 低调闭锁图标与展开态「屏幕已锁定 + 解锁」小控件、3 秒自动收起）与 PlayerLockEntryButton（控制层 48dp 槽位锁定入口按钮，视觉框 40dp，图标取光学修正后的 PLAYER_LOCK_ICON_SIZE 16dp 与底栏 18dp 工具图标视觉等重，激活态只由调用方把图标 tint 切为 accent、不画底色块或描边，按下使用遮罩专用按压底色 MediaOverlayTokens.OverlayControlPressed，支持 focusUpRequester 与外部 modifier），以及 internal 纯规则 shouldAutoHideLockOverlay(keyboardOrTelevisionInput, touchExplorationEnabled)
[POS]: ui/player 的防误触锁定视觉层。PlayerScreenLayout 在根 Box 最上层装配 PlayerLockOverlay 并对底层内容做语义与指针模态隔离；锁定后画面完全可见、无全屏遮罩与居中大锁徽标：角落固定 48dp 热区内的闭锁图标默认 40% 不透明度，单击图标或锁定画面任一位置展开小控件（提示「屏幕已锁定」与「解锁」按钮，图标同步变亮），单击其他区域或小控件外部收起回低调态，仅点击「解锁」按钮解除锁定；全屏捕获层与解锁按钮经 FocusRequestTarget 记录实际焦点，焦点请求统一交 requestFocusWithRetry（等一帧、失败 80ms 重试、仍失败记录 AppLog 并经 moveFocus(Next)/clearFocus 兜底）；解锁按钮可见时聚焦解锁按钮，收起时聚焦全屏捕获层；捕获层声明 Role.Button、「显示解锁控件」contentDescription 与 onClick 动作；小控件使用 MediaOverlayTokens.scrimStrong 圆底、overlayText 描边与 OverlayTextPrimary 图标/文字确保亮/暗画面可见；全部提示与无障碍文案取自 R.string.player_* 资源。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.InteractionTiming
import com.liyifan.oneframe.ui.components.AppFocusIconButton
import com.liyifan.oneframe.ui.components.rememberTelevisionOrKeyboardInput
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.Spacing
import kotlinx.coroutines.delay

internal const val LOCK_OVERLAY_AUTO_HIDE_MS: Long = InteractionTiming.LockAutoHideMs

/** 收起态角落闭锁图标不透明度：低调可见、不打扰观看；展开态升到 1。 */
internal const val LOCK_ICON_IDLE_ALPHA: Float = 0.4f

/**
 * 解锁浮层是否启用定时自动隐藏：仅触屏（且未开启 TalkBack 触摸探索）保留 3 秒自动隐藏；
 * TV/非触控/键盘输入不自动隐藏，避免遥控器用户未读完提示或焦点被计时抢走。
 */
internal fun shouldAutoHideLockOverlay(
    keyboardOrTelevisionInput: Boolean,
    touchExplorationEnabled: Boolean,
): Boolean = !keyboardOrTelevisionInput && !touchExplorationEnabled

@Composable
internal fun PlayerLockEntryButton(
    tint: Color,
    focusUpRequester: FocusRequester? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lockLabel = stringResource(R.string.player_lock_controls)
    val unlockedState = stringResource(R.string.player_lock_state_unlocked)
    val lockHint = stringResource(R.string.player_lock_hint)
    val upRequester = focusUpRequester
    AppFocusIconButton(
        onClick = onClick,
        modifier = modifier
            .size(AppComponentTokens.IconButtonSize)
            .then(
                if (upRequester != null) {
                    Modifier.focusProperties { up = upRequester }
                } else {
                    Modifier
                },
            )
            .semantics { stateDescription = unlockedState },
        focusCornerRadius = AppComponentTokens.IconButtonCornerRadius,
        tooltip = lockLabel,
        tooltipDescription = lockHint,
        pressedContainerColor = MediaOverlayTokens.OverlayControlPressed,
    ) {
        Icon(
            imageVector = AppIcons.Lock,
            contentDescription = lockLabel,
            tint = tint,
            modifier = Modifier.size(PLAYER_LOCK_ICON_SIZE),
        )
    }
}

@Composable
internal fun BoxScope.PlayerLockOverlay(
    locked: Boolean,
    unlockOverlayVisible: Boolean,
    touchExplorationEnabled: Boolean,
    lockOverlayRevision: Int,
    onTapLockedScreen: () -> Unit,
    onHideUnlockOverlay: () -> Unit,
    onUnlock: () -> Unit,
) {
    if (!locked) return
    val showUnlockButton = unlockOverlayVisible || touchExplorationEnabled
    val keyboardOrTelevisionInput = rememberTelevisionOrKeyboardInput()
    val currentOnHideUnlockOverlay by rememberUpdatedState(onHideUnlockOverlay)
    val unlockFocusTarget = remember { FocusRequestTarget() }
    val overlayFocusTarget = remember { FocusRequestTarget() }
    val focusManager = LocalFocusManager.current
    val showUnlockLabel = stringResource(R.string.player_show_unlock_button)
    val lockedHintLabel = stringResource(R.string.player_lock_screen_hint)
    val unlockActionLabel = stringResource(R.string.player_unlock_action)
    val lockedTapUnlockState = stringResource(R.string.player_lock_state_locked_tap_unlock)
    val overlayFocusable = !showUnlockButton
    val overlayInteractionSource = remember { MutableInteractionSource() }
    val overlayFocusModifier = if (overlayFocusable) {
        Modifier
            .focusable(interactionSource = overlayInteractionSource)
            .semantics {
                role = Role.Button
                contentDescription = showUnlockLabel
                onClick(label = showUnlockLabel) {
                    onTapLockedScreen()
                    true
                }
            }
    } else {
        Modifier
    }
    LaunchedEffect(
        unlockOverlayVisible,
        lockOverlayRevision,
        touchExplorationEnabled,
        keyboardOrTelevisionInput,
    ) {
        if (unlockOverlayVisible &&
            shouldAutoHideLockOverlay(keyboardOrTelevisionInput, touchExplorationEnabled)
        ) {
            delay(LOCK_OVERLAY_AUTO_HIDE_MS)
            currentOnHideUnlockOverlay()
        }
    }
    // 每次展开解锁小控件或锁定态变化都重新确认焦点落点：小控件可见时聚焦「解锁」，收起时聚焦全屏捕获层。
    LaunchedEffect(showUnlockButton, lockOverlayRevision, keyboardOrTelevisionInput) {
        val target = if (showUnlockButton) unlockFocusTarget else overlayFocusTarget
        requestFocusWithRetry(target, "PlayerLockOverlay", focusManager)
    }
    Box(
        modifier = Modifier
            .matchParentSize()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown &&
                    event.key.isLockOverlayRevealKey() &&
                    !showUnlockButton
                ) {
                    onTapLockedScreen()
                    true
                } else {
                    false
                }
            }
            .then(overlayFocusTarget.modifier())
            .then(overlayFocusModifier)
            .pointerInput(locked) {
                detectTapGestures(onTap = { onTapLockedScreen() })
            },
    )
    Column(
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(AppSpacing.screenHorizontal),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.Bottom,
    ) {
        val iconAlpha by animateFloatAsState(
            targetValue = if (showUnlockButton) 1f else LOCK_ICON_IDLE_ALPHA,
            animationSpec = Motion.short,
            label = "playerLockIconAlpha",
        )
        if (showUnlockButton) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MediaOverlayTokens.scrimStrong, CircleShape)
                    .border(
                        AppComponentTokens.CardBorderWidth,
                        MediaOverlayTokens.overlayText,
                        CircleShape,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = lockedHintLabel,
                    style = AppTextStyles.label,
                    color = MediaOverlayTokens.overlayText,
                    modifier = Modifier.padding(
                        start = AppSpacing.blockGap,
                        end = AppSpacing.inlineGap,
                    ),
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = unlockActionLabel,
                            onClick = onUnlock,
                        )
                        .then(unlockFocusTarget.modifier())
                        .semantics { stateDescription = lockedTapUnlockState }
                        .heightIn(min = AppComponentTokens.TouchTarget)
                        .padding(horizontal = AppSpacing.blockGap),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = AppIcons.LockOpen,
                            contentDescription = null,
                            tint = MediaOverlayTokens.OverlayTextPrimary,
                            modifier = Modifier.size(AppIconSize.s18),
                        )
                        Spacer(Modifier.width(Spacing.s4))
                        Text(
                            text = unlockActionLabel,
                            style = AppTextStyles.label,
                            color = MediaOverlayTokens.OverlayTextPrimary,
                        )
                    }
                }
            }
            Spacer(Modifier.height(AppSpacing.controlGap))
        }
        Box(
            modifier = Modifier
                .size(AppComponentTokens.TouchTarget)
                .clip(CircleShape)
                .clickable(
                    role = Role.Button,
                    onClickLabel = showUnlockLabel,
                    onClick = onTapLockedScreen,
                )
                .semantics {
                    contentDescription = lockedTapUnlockState
                    stateDescription = lockedTapUnlockState
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = AppIcons.Lock,
                contentDescription = null,
                tint = MediaOverlayTokens.OverlayTextPrimary,
                modifier = Modifier
                    .size(AppIconSize.s24)
                    .graphicsLayer { alpha = iconAlpha },
            )
        }
    }
}

private fun Key.isLockOverlayRevealKey(): Boolean = when (this) {
    Key.DirectionUp,
    Key.DirectionDown,
    Key.DirectionLeft,
    Key.DirectionRight,
    Key.DirectionCenter,
    Key.Enter,
    Key.NumPadEnter,
    Key.Spacebar,
    -> true

    else -> false
}
