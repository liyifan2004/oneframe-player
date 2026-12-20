/*
[INPUT]: 依赖 Compose foundation（background、border、focusable、gestures.detectTapGestures、interaction.MutableInteractionSource、layout、shape.CircleShape、WindowInsets/safeDrawing/windowInsetsPadding/padding）、runtime（Composable、LaunchedEffect、getValue、remember、rememberUpdatedState）、ui（Alignment、Modifier、draw.clip、focus.FocusRequester/focusProperties、graphics.Color、platform.LocalFocusManager、input.key Key/KeyEventType/key/onPreviewKeyEvent/type、input.pointer.pointerInput、res.stringResource、semantics Role/contentDescription/onClick/role/semantics/stateDescription）、ui.components（AppFocusIconButton、AppIconButton、AppIconButtonOptions、rememberTelevisionOrKeyboardInput）、ui.theme（AppComponentTokens、AppIconSize、AppIcons、AppSpacing、MediaOverlayTokens）、R.string.player_* 资源、domain.InteractionTiming、kotlinx.coroutines.delay
[OUTPUT]: 导出 PlayerLockOverlay（BoxScope 透明锁定点击捕获、屏幕边缘 48dp 圆形解锁入口与 3 秒自动隐藏）与 PlayerLockEntryButton（控制层 48dp 锁定入口按钮，图标 18dp 与底栏工具行一致，支持 focusUpRequester），以及 internal 纯规则 shouldAutoHideLockOverlay(keyboardOrTelevisionInput, touchExplorationEnabled)
[POS]: ui/player 的防误触锁定视觉层。PlayerScreenLayout 在根 Box 最上层装配 PlayerLockOverlay 并对底层内容做语义与指针模态隔离；锁定后画面完全可见、无全屏半透明遮罩与居中大锁徽标，仅在全屏透明捕获层上接收单击或 D-pad 确认/方向键唤出屏幕右下安全区内的 AppIconButton 圆形解锁入口，触屏手机按 InteractionTiming.LockAutoHideMs 自动隐藏，TV/非触控/键盘与触摸探索不自动隐藏；解锁按钮与全屏捕获层经 FocusRequestTarget 记录实际焦点，焦点请求统一交 requestFocusWithRetry（等一帧、失败 80ms 重试、仍失败记录 AppLog 并经 moveFocus(Next)/clearFocus 兜底）；解锁入口可见时聚焦解锁入口，隐藏时聚焦全屏捕获层；捕获层声明 Role.Button、「显示解锁按钮」contentDescription 与 onClick 点击动作；解锁入口使用 MediaOverlayTokens.scrimStrong 圆底、overlayText 描边与 OverlayTextPrimary 图标确保亮/暗画面可见；全部提示与无障碍文案取自 R.string.player_* 资源。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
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
import com.liyifan.oneframe.ui.components.AppIconButton
import com.liyifan.oneframe.ui.components.AppIconButtonOptions
import com.liyifan.oneframe.ui.components.rememberTelevisionOrKeyboardInput
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import kotlinx.coroutines.delay

internal const val LOCK_OVERLAY_AUTO_HIDE_MS: Long = InteractionTiming.LockAutoHideMs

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
) {
    val lockLabel = stringResource(R.string.player_lock_controls)
    val unlockedState = stringResource(R.string.player_lock_state_unlocked)
    val lockHint = stringResource(R.string.player_lock_hint)
    val upRequester = focusUpRequester
    AppFocusIconButton(
        onClick = onClick,
        modifier = Modifier
            .size(AppComponentTokens.IconButtonSize)
            .clip(CircleShape)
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
    ) {
        Icon(
            imageVector = AppIcons.Lock,
            contentDescription = lockLabel,
            tint = tint,
            modifier = Modifier.size(AppIconSize.s18),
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
    // 每次唤出解锁入口或锁定态变化都重新确认焦点落点：入口可见时聚焦解锁入口，隐藏时聚焦全屏捕获层。
    LaunchedEffect(showUnlockButton, lockOverlayRevision, keyboardOrTelevisionInput) {
        val target = if (showUnlockButton) unlockFocusTarget else overlayFocusTarget
        requestFocusWithRetry(target, "PlayerLockOverlay", focusManager)
    }
    Box(
        modifier = Modifier
            .matchParentSize()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key.isLockOverlayRevealKey()) {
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
    if (showUnlockButton) {
        val unlockLabel = stringResource(R.string.player_unlock_controls)
        val lockedTapUnlockState = stringResource(R.string.player_lock_state_locked_tap_unlock)
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(AppSpacing.screenHorizontal),
        ) {
            AppIconButton(
                icon = AppIcons.LockOpen,
                hint = unlockLabel,
                onClick = onUnlock,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MediaOverlayTokens.scrimStrong, CircleShape)
                    .border(
                        AppComponentTokens.CardBorderWidth,
                        MediaOverlayTokens.overlayText,
                        CircleShape,
                    )
                    .then(unlockFocusTarget.modifier())
                    .semantics { stateDescription = lockedTapUnlockState },
                options = AppIconButtonOptions(
                    circular = true,
                    iconSize = AppIconSize.s24,
                    tint = MediaOverlayTokens.OverlayTextPrimary,
                ),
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
