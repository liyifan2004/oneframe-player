/*
[INPUT]: 依赖 Compose animation.core.animateFloatAsState、foundation（ExperimentalFoundationApi、background、combinedClickable、hoverable、interaction.MutableInteractionSource/collectIsPressedAsState、layout、shape.CircleShape）、Material3（Icon、MaterialTheme、Text）、runtime（Composable、getValue、remember）、ui（Alignment、Modifier、draw.clip、graphics.Color/graphicsLayer/vector.ImageVector、platform.LocalLayoutDirection、res.stringResource、semantics.Role/contentDescription/semantics、unit.Dp/LayoutDirection/dp）、ui.theme（AppComponentTokens、AppIconSize、AppIcons、AppPlayerLayout、AppSpacing、MediaOverlayTokens、Motion、appColors、mediaPrimaryButtonColors、rememberAppFocusIndication、tabular、seekIconScaleX）、ui.components（AppTooltip、HapticTier、HintBubblePopup、LocalAppHaptics、ProvideHintLongPressTimeout、interactivePointerIcon、rememberHintVisibilityState、hideHintOnPointerMove）、PlayerPressRepeat.seekPressRepeat 与同包 resolvePlayerCenterControlsLayout、R.string.player_* 资源
[OUTPUT]: 导出 PlayerCenterControls；文件内私有可组合 PlayerCircleButton（整体按压缩放 0.98 + 整体透明度 0.72，Motion.micro，无 ripple 无内层方形压感底，保留 contentDescription、长按 400ms 或悬停 500ms 的 HintBubblePopup 说明气泡、TV/键盘焦点环、interactivePointerIcon 与可注入触觉档位）、PlayerIconButton 与 SeekStepButton
[POS]: ui/player 的中心播放控制组。PlayerCenterControls 经 BoxWithConstraints 与 resolvePlayerCenterControlsLayout 在可用宽度不足 304dp 时切换紧凑按钮与 4dp 间距，常规间距按 playerChromeMetrics 区分竖屏 8dp 与横屏 16dp，支持 primaryOnly 仅渲染紧凑主播放键；整个圆（72dp，紧凑 48dp）即主播放/暂停可点击节点，视频覆盖层主键为 scrimStrong 半透明深色圆盘 + OverlayTextPrimary 32dp 线性图标（不描边、不投影、无 88% 白圆），音频主题表面主键沿用 accent/onAccent；次级图标按钮共用 PlayerCircleButton 整体按压，步进按钮为 widthIn(min)/heightIn(min) 自适应胶囊并在 RTL 镜像图标，快退按钮取 rewindStepMs、快进按钮取 forwardStepMs 保证显示秒数与实际步长一致。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.components.AppTooltip
import com.liyifan.oneframe.ui.components.HapticTier
import com.liyifan.oneframe.ui.components.HintBubblePopup
import com.liyifan.oneframe.ui.components.LocalAppHaptics
import com.liyifan.oneframe.ui.components.ProvideHintLongPressTimeout
import com.liyifan.oneframe.ui.components.hideHintOnPointerMove
import com.liyifan.oneframe.ui.components.interactivePointerIcon
import com.liyifan.oneframe.ui.components.rememberAppWindowSize
import com.liyifan.oneframe.ui.components.rememberHintVisibilityState
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppPlayerLayout
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appColors
import com.liyifan.oneframe.ui.theme.mediaPrimaryButtonColors
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndication
import com.liyifan.oneframe.ui.theme.tabular

private const val PLAYER_BUTTON_PRESS_SCALE: Float = 0.98f
private const val PLAYER_BUTTON_PRESS_ALPHA: Float = 0.72f

/** 圆形播放器按钮的无障碍与触觉规格：说明文案同时作为长按气泡标题与 contentDescription。 */
private data class PlayerButtonSpec(
    val contentDescription: String,
    val focusCornerRadius: Dp,
    val hapticTier: HapticTier,
    val enabled: Boolean = true,
)

/**
 * 播放器中心控制组专用圆形按钮：整个圆即唯一可点击与可聚焦节点。
 * 按下时整体缩放 0.98 并整体降到 72% 透明度（Motion.micro），不叠加 ripple 与内层方形压感底；
 * 焦点环、桌面手型指针与触觉档位由入参保留，长按 400ms 或悬停 500ms 由 hint 入参显示说明气泡。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlayerCircleButton(
    onClick: () -> Unit,
    spec: PlayerButtonSpec,
    hint: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressActive = pressed && spec.enabled
    val pressScale by animateFloatAsState(
        targetValue = if (pressActive) PLAYER_BUTTON_PRESS_SCALE else 1f,
        animationSpec = Motion.micro,
        label = "playerCircleButtonPressScale",
    )
    val pressAlpha by animateFloatAsState(
        targetValue = if (pressActive) PLAYER_BUTTON_PRESS_ALPHA else 1f,
        animationSpec = Motion.micro,
        label = "playerCircleButtonPressAlpha",
    )
    val focusIndication = rememberAppFocusIndication(
        cornerRadius = spec.focusCornerRadius,
        drawPressOverlay = true,
    )
    val haptics = LocalAppHaptics.current
    val hintState = rememberHintVisibilityState(interactionSource, hint.isNotBlank())
    ProvideHintLongPressTimeout {
        Box(
            modifier = Modifier
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                    alpha = pressAlpha
                }
                .then(modifier)
                .interactivePointerIcon()
                .semantics { this.contentDescription = spec.contentDescription }
                .hoverable(interactionSource)
                .hideHintOnPointerMove(hintState)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = focusIndication,
                    enabled = spec.enabled,
                    role = Role.Button,
                    onLongClick = { hintState.showFromLongPress(haptics) },
                    onClick = {
                        haptics.perform(spec.hapticTier)
                        onClick()
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            content()
            if (hintState.visible) {
                HintBubblePopup(text = hint)
            }
        }
    }
}

/**
 * 主播放键配色：视频覆盖层取 scrimStrong 半透明深色圆盘 + 纯白图标（最坏白帧合成底上对比约 11.6:1），
 * 音频主题表面沿用主题 accent/onAccent，保证浅深主题下都保持唯一主焦点。
 */
@Composable
private fun playerPrimaryButtonColors(transparentBackground: Boolean): Pair<Color, Color> = if (transparentBackground) {
    MediaOverlayTokens.scrimStrong to MediaOverlayTokens.OverlayTextPrimary
} else {
    val primaryColors = appColors.mediaPrimaryButtonColors(onMediaOverlay = false)
    primaryColors.background to primaryColors.foreground
}

@Composable
private fun PlayerIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = AppComponentTokens.TouchTarget,
    iconSize: Dp = AppIconSize.s24,
    tint: Color = MediaOverlayTokens.OverlayTextPrimary,
    background: Color,
    tooltipDescription: String? = null,
) {
    PlayerCircleButton(
        onClick = onClick,
        spec = PlayerButtonSpec(
            contentDescription = contentDescription,
            focusCornerRadius = size / 2,
            hapticTier = HapticTier.TAP,
            enabled = enabled,
        ),
        hint = tooltipDescription ?: contentDescription,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(background),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) tint else MediaOverlayTokens.disabledOverlayTint(tint),
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
private fun SeekStepButton(
    icon: ImageVector,
    seconds: Long,
    contentDescription: String,
    background: Color,
    foreground: Color,
    onClick: () -> Unit,
    tooltipDescription: String? = null,
    size: Dp = AppPlayerLayout.stepButtonSize,
    minWidth: Dp = AppPlayerLayout.stepButtonSize,
    focusCornerRadius: Dp = AppPlayerLayout.stepButtonCornerRadius,
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    AppTooltip(label = contentDescription, description = tooltipDescription) {
        Box(
            modifier = Modifier
                .widthIn(min = minWidth)
                .heightIn(min = size)
                .clip(CircleShape)
                .background(background)
                .semantics { this.contentDescription = contentDescription }
                .seekPressRepeat(
                    enabled = true,
                    onClickLabel = contentDescription,
                    focusCornerRadius = focusCornerRadius,
                    onClick = onClick,
                )
                .padding(horizontal = Spacing.s4),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = foreground,
                    modifier = Modifier
                        .size(AppIconSize.s20)
                        .graphicsLayer { scaleX = seekIconScaleX(isRtl) },
                )
                Text(
                    text = stringResource(R.string.player_seek_step_seconds, seconds.toInt()),
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MediaOverlayTokens.emphasizedOverlayText(foreground),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
fun PlayerCenterControls(
    isPlaying: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    rewindStepMs: Long,
    forwardStepMs: Long,
    onPrevious: () -> Unit,
    onRewind: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onForward: () -> Unit,
    onNext: () -> Unit,
    controlBackground: Color,
    foreground: Color = MediaOverlayTokens.OverlayTextPrimary,
    transparentBackground: Boolean = false,
    modifier: Modifier = Modifier,
    primaryButtonModifier: Modifier = Modifier,
    primaryOnly: Boolean = false,
) {
    val orientation = resolvePlayerChromeOrientation(rememberAppWindowSize().isLandscape)
    val rewindSeconds = rewindStepMs / 1000L
    val forwardSeconds = forwardStepMs / 1000L
    // 视频透明控制组为次级控制按钮加圆形深色底，亮画面上白图标与步长文字保持 WCAG AA 对比。
    val buttonBackground = if (transparentBackground) {
        MediaOverlayTokens.scrim
    } else {
        controlBackground
    }
    val (primaryBackground, primaryForeground) = playerPrimaryButtonColors(transparentBackground)
    BoxWithConstraints(modifier = modifier) {
        val layout = resolvePlayerCenterControlsLayout(
            availableWidthDp = maxWidth.value,
            normalSecondaryButtonDp = AppComponentTokens.IconButtonSize.value,
            normalStepButtonDp = AppPlayerLayout.stepButtonSize.value,
            normalPrimaryButtonDp = AppPlayerLayout.primaryButtonSize.value,
            normalGapDp = playerChromeMetrics(orientation).centerControlGap.value,
            compactSecondaryButtonDp = AppPlayerLayout.compactCenterSecondaryButtonSize.value,
            compactStepButtonDp = AppPlayerLayout.compactCenterStepButtonSize.value,
            compactPrimaryButtonDp = AppPlayerLayout.compactCenterPrimaryButtonSize.value,
            compactGapDp = AppSpacing.compactControlGap.value,
        )
        val secondaryButtonSize = if (layout.compact) {
            AppPlayerLayout.compactCenterSecondaryButtonSize
        } else {
            AppComponentTokens.IconButtonSize
        }
        val stepButtonSize = if (layout.compact) {
            AppPlayerLayout.compactCenterStepButtonSize
        } else {
            AppPlayerLayout.stepButtonSize
        }
        val stepButtonMinWidth = layout.stepButtonMinWidthDp.dp
        val stepFocusCornerRadius = if (layout.compact) {
            stepButtonSize / 2
        } else {
            AppPlayerLayout.stepButtonCornerRadius
        }
        val primaryButtonSize = if (primaryOnly || layout.compact) {
            AppPlayerLayout.compactCenterPrimaryButtonSize
        } else {
            AppPlayerLayout.primaryButtonSize
        }
        val primaryFocusCornerRadius = if (primaryOnly || layout.compact) {
            AppPlayerLayout.compactCenterPrimaryButtonCornerRadius
        } else {
            AppPlayerLayout.primaryButtonCornerRadius
        }
        val controlGap = layout.gapDp.dp
        val playPauseButton: @Composable () -> Unit = {
            PlayerCircleButton(
                onClick = onTogglePlayPause,
                spec = PlayerButtonSpec(
                    contentDescription = if (isPlaying) stringResource(R.string.player_pause) else stringResource(R.string.player_play),
                    focusCornerRadius = primaryFocusCornerRadius,
                    hapticTier = HapticTier.PRIMARY,
                ),
                hint = stringResource(R.string.player_play_pause_hint),
                modifier = Modifier
                    .size(primaryButtonSize)
                    .clip(CircleShape)
                    .background(primaryBackground)
                    .then(primaryButtonModifier),
            ) {
                Icon(
                    imageVector = if (isPlaying) AppIcons.Pause else AppIcons.PlayArrow,
                    contentDescription = null,
                    tint = primaryForeground,
                    modifier = Modifier.size(AppIconSize.s32),
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(controlGap),
        ) {
            if (!primaryOnly) {
                PlayerIconButton(
                    icon = AppIcons.SkipPrevious,
                    contentDescription = stringResource(R.string.player_previous),
                    onClick = onPrevious,
                    enabled = hasPrevious,
                    size = secondaryButtonSize,
                    background = buttonBackground,
                    tint = foreground,
                    tooltipDescription = stringResource(R.string.player_previous_hint),
                )
                SeekStepButton(
                    icon = AppIcons.FastRewind,
                    seconds = rewindSeconds,
                    contentDescription = stringResource(R.string.player_rewind_seconds, rewindSeconds.toInt()),
                    background = buttonBackground,
                    foreground = foreground,
                    onClick = onRewind,
                    tooltipDescription = stringResource(R.string.player_rewind_hint),
                    size = stepButtonSize,
                    minWidth = stepButtonMinWidth,
                    focusCornerRadius = stepFocusCornerRadius,
                )
            }
            playPauseButton()
            if (!primaryOnly) {
                SeekStepButton(
                    icon = AppIcons.FastForward,
                    seconds = forwardSeconds,
                    contentDescription = stringResource(R.string.player_forward_seconds, forwardSeconds.toInt()),
                    background = buttonBackground,
                    foreground = foreground,
                    onClick = onForward,
                    tooltipDescription = stringResource(R.string.player_forward_hint),
                    size = stepButtonSize,
                    minWidth = stepButtonMinWidth,
                    focusCornerRadius = stepFocusCornerRadius,
                )
                PlayerIconButton(
                    icon = AppIcons.SkipNext,
                    contentDescription = stringResource(R.string.player_next),
                    onClick = onNext,
                    enabled = hasNext,
                    size = secondaryButtonSize,
                    background = buttonBackground,
                    tint = foreground,
                    tooltipDescription = stringResource(R.string.player_next_hint),
                )
            }
        }
    }
}
