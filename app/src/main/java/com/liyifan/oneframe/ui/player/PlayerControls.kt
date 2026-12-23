/*
[INPUT]: 依赖 Compose BoxWithConstraints/布局（含 FlowRowScope）/语义/焦点/图形、runtime（derivedStateOf/getValue）、domain.AbRepeatPolicy/AbRepeatState/VolumeGainPolicy、ui.components（AppFocusIconButton、AppTooltip、rememberAppWindowSize、rememberTelevisionDevice/Overscan）、ui.theme（AppComponentTokens、AppIconSize、AppIcons、AppSpacing、Spacing、MediaOverlayTokens、appColors、playerAudioSeekBarColors、overlayAccent、rememberAppFocusIndicationForShape、tabular）、同包 PlayerBottomChromeState/LocalPlayerBottomChromeState/AlwaysExpandedChromeExpansion/PlayerUnifiedSeekBar/PlayerUtilityButtonRow/playerChromeSectionCollapse/playerChromeExpansionPaddings、PlayerLockEntryButton、PlayerHaptics、formatPlaybackTime、formatPlaybackSpeed、bottomBarUsableWidthDp、shouldStackBottomControls、formatPlaybackDurationLabel、playerUtilityButtonDescription 与 R.string.player_* 资源
[OUTPUT]: 导出 PlayerBottomControls、internal PlayerBottomControlsLive；文件内私有可组合 PlayerIconUtilityButton、PlayerVolumeUtilityButton、PlayerSpeedUtilityButton、BottomTimerLabelRow、LivePlaybackTimeTexts 与 PlayerUtilityButton
[POS]: ui/player 的底栏控制层组件。PlayerBottomControlsLive 以 provider lambda 延迟读取位置/缓冲/时长/定时/音量/倍速并在叶子组件重组，经 BoxWithConstraints 实测宽度并由 shouldStackBottomControls 在大字号或窄宽时拆行；经 LocalPlayerBottomChromeState 读取展开分数，唯一进度条 PlayerUnifiedSeekBar 承载常驻细条与完整进度条的同一元素展开收回，仅进度条外框随展开分数收放水平内边距，定时状态行与时间/工具行固定展开态水平内边距并用 playerChromeSectionCollapse 同步收放高度与透明度（避免展开动画中工具行宽度变化重排裁切）；工具行经 PlayerUtilityButtonRow 分为固定首屏区与横向滚动区：固定区顺序为播放队列（播放列表图标、长按说明）、音轨与字幕、倍速、定时、锁定（仅视频深色遮罩且非电视），滚动区仅放音量等低频按钮，任何宽度不压缩 48dp 热区；视频深色遮罩进度条使用固定白填充，音频页使用 playerAudioSeekBarColors；时间文本时长未知时经资源分隔符显示「当前时间 · 时长未知」。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AbRepeatPolicy
import com.liyifan.oneframe.domain.AbRepeatState
import com.liyifan.oneframe.domain.VolumeGainPolicy
import com.liyifan.oneframe.ui.components.AppFocusIconButton
import com.liyifan.oneframe.ui.components.AppTooltip
import com.liyifan.oneframe.ui.components.rememberAppWindowSize
import com.liyifan.oneframe.ui.components.rememberTelevisionDevice
import com.liyifan.oneframe.ui.components.rememberTelevisionOverscanHorizontal
import com.liyifan.oneframe.ui.components.rememberTelevisionOverscanVertical
import com.liyifan.oneframe.ui.formatPlaybackSpeed
import com.liyifan.oneframe.ui.formatPlaybackTime
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.LocalAppColors
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appColors
import com.liyifan.oneframe.ui.theme.overlayAccent
import com.liyifan.oneframe.ui.theme.playerAudioSeekBarColors
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndicationForShape
import com.liyifan.oneframe.ui.theme.tabular
import kotlin.math.abs

@Composable
fun PlayerBottomControls(
    displayedPositionMs: Long,
    bufferedPositionMs: Long,
    durationMs: Long,
    speed: Float,
    volumeLevel: Float,
    timerLabel: String?,
    isScrubbing: Boolean,
    onScrubStart: (Float) -> Unit,
    onScrub: (Float) -> Unit,
    onScrubEnd: () -> Unit,
    onSpeedClick: () -> Unit,
    onVolumeClick: () -> Unit,
    onTimerClick: () -> Unit,
    modifier: Modifier = Modifier,
    onScrubCancel: () -> Unit = {},
    onLockClick: () -> Unit = {},
    darkOverlay: Boolean = true,
    onAccessibilitySeek: ((fraction: Float) -> Unit)? = null,
    hapticsEnabled: Boolean = true,
    scrubPreview: ImageBitmap? = null,
    upFocusRequester: FocusRequester? = null,
) {
    PlayerBottomControlsLive(
        positionMs = { displayedPositionMs },
        bufferedPositionMs = { bufferedPositionMs },
        durationMs = { durationMs },
        timerLabel = { timerLabel },
        speed = { speed },
        volumeLevel = { volumeLevel },
        isScrubbing = isScrubbing,
        onScrubStart = onScrubStart,
        onScrub = onScrub,
        onScrubEnd = onScrubEnd,
        onScrubCancel = onScrubCancel,
        onSpeedClick = onSpeedClick,
        onVolumeClick = onVolumeClick,
        onTimerClick = onTimerClick,
        onLockClick = onLockClick,
        modifier = modifier,
        darkOverlay = darkOverlay,
        onAccessibilitySeek = onAccessibilitySeek,
        hapticsEnabled = hapticsEnabled,
        scrubPreview = scrubPreview,
        upFocusRequester = upFocusRequester,
    )
}

/**
 * 播放器底部控制栏的延迟读取版本：位置/缓冲/时长/定时文案在各自叶子组件重组域内读取，
 * 播放进度 200ms 更新只驱动进度条与时间文本，不重组整页与静态工具行。
 */
@Composable
internal fun PlayerBottomControlsLive(
    positionMs: () -> Long,
    bufferedPositionMs: () -> Long,
    durationMs: () -> Long,
    timerLabel: () -> String?,
    speed: () -> Float,
    volumeLevel: () -> Float,
    isScrubbing: Boolean,
    onScrubStart: (Float) -> Unit,
    onScrub: (Float) -> Unit,
    onScrubEnd: () -> Unit,
    onSpeedClick: () -> Unit,
    onVolumeClick: () -> Unit,
    onTimerClick: () -> Unit,
    onTracksClick: () -> Unit = {},
    onQueueClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    onScrubCancel: () -> Unit = {},
    onLockClick: () -> Unit = {},
    darkOverlay: Boolean = true,
    onAccessibilitySeek: ((fraction: Float) -> Unit)? = null,
    hapticsEnabled: Boolean = true,
    scrubPreview: ImageBitmap? = null,
    upFocusRequester: FocusRequester? = null,
    keyboardSeekStepMs: Long = 10_000L,
    abRepeatState: AbRepeatState = AbRepeatPolicy.start(),
    abRepeatEnabled: Boolean = false,
    onAbClick: (() -> Unit)? = null,
    speedTriggerModifier: Modifier = Modifier,
    volumeTriggerModifier: Modifier = Modifier,
    timerTriggerModifier: Modifier = Modifier,
    abTriggerModifier: Modifier = Modifier,
) {
    val primaryText = if (darkOverlay) MediaOverlayTokens.OverlayTextPrimary else appColors.textPrimary
    val secondaryText = if (darkOverlay) MediaOverlayTokens.overlayTextSoft else appColors.textTertiary
    val overlayAccent = appColors.overlayAccent(darkOverlay)
    val baseColors = appColors
    val seekBarColors = if (darkOverlay) {
        // 视频深色遮罩进度条：填充与滑块固定白，对最坏白帧+底栏遮罩上的 ScrubTrack 与缓冲轨 ≥3:1。
        baseColors.copy(accent = MediaOverlayTokens.OverlayTextPrimary)
    } else {
        // 音频页非暗遮罩进度条：底轨/缓冲/已播由 playerAudioSeekBarColors 推导并满足 ≥3:1 层级对比。
        baseColors.playerAudioSeekBarColors
    }
    val tvOverscanHorizontal = rememberTelevisionOverscanHorizontal()
    val tvOverscanVertical = rememberTelevisionOverscanVertical()
    val televisionUi = rememberTelevisionDevice()
    val platformHaptic = LocalHapticFeedback.current
    val currentHapticsEnabled = rememberUpdatedState(hapticsEnabled)
    val seekBarHaptic = remember(platformHaptic) {
        gatedPlayerHapticFeedback(platformHaptic) { currentHapticsEnabled.value }
    }
    val abLoopActive = abRepeatEnabled && AbRepeatPolicy.isActive(abRepeatState)
    val fontScale = LocalDensity.current.fontScale
    val horizontalPadding = AppSpacing.screenHorizontal + tvOverscanHorizontal
    val utilityButtons: @Composable () -> Unit = {
        val iconTint = if (darkOverlay) MediaOverlayTokens.overlayText else appColors.textSecondary
        PlayerIconUtilityButton(
            icon = AppIcons.PlaylistPlay,
            tooltip = PlayerIconTooltip(
                label = stringResource(R.string.player_playback_queue),
                description = stringResource(R.string.player_queue_hint),
            ),
            tint = iconTint,
            upFocusRequester = upFocusRequester,
            onClick = onQueueClick,
        )
        PlayerIconUtilityButton(
            icon = AppIcons.Subtitles,
            tooltip = PlayerIconTooltip(
                label = stringResource(R.string.player_tracks_and_subtitles),
            ),
            tint = iconTint,
            upFocusRequester = upFocusRequester,
            onClick = onTracksClick,
        )
        PlayerSpeedUtilityButton(
            speed = speed,
            darkOverlay = darkOverlay,
            primaryText = primaryText,
            upFocusRequester = upFocusRequester,
            triggerModifier = speedTriggerModifier,
            onClick = onSpeedClick,
        )
        PlayerIconUtilityButton(
            icon = AppIcons.Timer,
            tooltip = PlayerIconTooltip(
                label = stringResource(R.string.player_sleep_timer_title),
            ),
            tint = iconTint,
            upFocusRequester = upFocusRequester,
            onClick = onTimerClick,
        )
        if (!televisionUi && darkOverlay) {
            PlayerLockEntryButton(
                tint = MediaOverlayTokens.overlayText,
                focusUpRequester = upFocusRequester,
                onClick = onLockClick,
            )
        }
    }
    val scrollableUtilityButtons: @Composable RowScope.() -> Unit = {
        PlayerVolumeUtilityButton(
            volumeLevel = volumeLevel,
            darkOverlay = darkOverlay,
            primaryText = primaryText,
            upFocusRequester = upFocusRequester,
            triggerModifier = volumeTriggerModifier,
            onClick = onVolumeClick,
        )
    }
    val windowSize = rememberAppWindowSize()
    val fallbackWindowWidthDp = windowSize.widthDp
    val orientation = resolvePlayerChromeOrientation(windowSize.isLandscape)
    val metrics = playerChromeMetrics(orientation)
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val layoutWidthDp = maxWidth.value.takeIf { it.isFinite() }
            ?: fallbackWindowWidthDp
        val usableWidthDp = bottomBarUsableWidthDp(layoutWidthDp, horizontalPadding.value)
        val bottomBarLayout = resolvePlayerBottomBarLayout(
            orientation = orientation,
            availableWidthDp = usableWidthDp,
            fontScale = fontScale,
        )
        val stackControls = bottomBarLayout == PlayerBottomBarLayout.Stacked
        val inlineControlStrip = bottomBarLayout == PlayerBottomBarLayout.InlineStrip
        val chromeState = LocalPlayerBottomChromeState.current
        val expansion = chromeState?.expansion ?: AlwaysExpandedChromeExpansion
        val expanded = chromeState?.expanded ?: true
        val expansionVisible by remember(expansion) { derivedStateOf { expansion.value > 0f } }
        val showChromeControls = expanded || expansionVisible
        val seekBarContent: @Composable () -> Unit = {
            CompositionLocalProvider(
                LocalHapticFeedback provides seekBarHaptic,
                LocalAppColors provides seekBarColors,
            ) {
                PlayerUnifiedSeekBar(
                    expanded = expanded,
                    expansion = expansion,
                    positionMs = positionMs,
                    bufferedPositionMs = bufferedPositionMs,
                    durationMs = durationMs,
                    isScrubbing = isScrubbing,
                    onScrubStart = onScrubStart,
                    onScrub = onScrub,
                    onScrubEnd = onScrubEnd,
                    darkOverlay = darkOverlay,
                    onScrubCancel = onScrubCancel,
                    onAccessibilitySeek = onAccessibilitySeek,
                    scrubPreview = scrubPreview,
                    keyboardSeekStepMs = keyboardSeekStepMs,
                    abRepeatState = abRepeatState,
                    abRepeatEnabled = abRepeatEnabled,
                    markerColor = overlayAccent,
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = tvOverscanHorizontal)
                .playerChromeExpansionPaddings(
                    expansion = expansion,
                    horizontal = Spacing.none,
                    top = metrics.bottomBarTopPadding,
                    bottom = metrics.bottomBarBottomPadding,
                )
                .padding(bottom = tvOverscanVertical),
        ) {
            // 非进度条行固定使用展开态水平内边距：展开动画只收放进度条两侧边距，避免工具行在动画中重排裁切。
            PlayerChromeCollapsibleSection(
                visible = showChromeControls,
                expansion = expansion,
                modifier = Modifier.padding(horizontal = metrics.horizontalPadding),
            ) {
                BottomTimerLabelRow(
                    timerLabel = timerLabel,
                    onTimerClick = onTimerClick,
                    overlayAccent = overlayAccent,
                    primaryText = primaryText,
                    abLoopActive = abLoopActive,
                    onAbClick = onAbClick,
                    timerTriggerModifier = timerTriggerModifier,
                    abTriggerModifier = abTriggerModifier,
                    stackControls = stackControls,
                )
            }
            if (inlineControlStrip) {
                // 横屏独立单行控制条：时间、进度条与工具按钮并排贴底，纵向占用更低。
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = metrics.horizontalPadding),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(metrics.bottomRowGap),
                ) {
                    LivePlaybackTimeTexts(
                        positionMs = positionMs,
                        durationMs = durationMs,
                        primaryText = primaryText,
                        secondaryText = secondaryText,
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        seekBarContent()
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(metrics.utilityButtonSpacing),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        utilityButtons()
                        PlayerVolumeUtilityButton(
                            volumeLevel = volumeLevel,
                            darkOverlay = darkOverlay,
                            primaryText = primaryText,
                            upFocusRequester = upFocusRequester,
                            triggerModifier = volumeTriggerModifier,
                            onClick = onVolumeClick,
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .playerChromeExpansionPaddings(
                            expansion = expansion,
                            horizontal = AppSpacing.screenHorizontal,
                            top = Spacing.none,
                            bottom = Spacing.none,
                        ),
                ) {
                    seekBarContent()
                }
                PlayerChromeCollapsibleSection(
                    visible = showChromeControls,
                    expansion = expansion,
                    modifier = Modifier.padding(horizontal = metrics.horizontalPadding),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (stackControls) {
                            LivePlaybackTimeTexts(
                                positionMs = positionMs,
                                durationMs = durationMs,
                                primaryText = primaryText,
                                secondaryText = secondaryText,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(metrics.bottomRowGap))
                            PlayerUtilityButtonRow(
                                modifier = Modifier.fillMaxWidth(),
                                spacing = metrics.utilityButtonSpacing,
                                pinnedContent = utilityButtons,
                                scrollableContent = scrollableUtilityButtons,
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(metrics.bottomRowGap),
                            ) {
                                LivePlaybackTimeTexts(
                                    positionMs = positionMs,
                                    durationMs = durationMs,
                                    primaryText = primaryText,
                                    secondaryText = secondaryText,
                                )
                                PlayerUtilityButtonRow(
                                    modifier = Modifier.weight(1f, fill = false),
                                    spacing = metrics.utilityButtonSpacing,
                                    pinnedContent = utilityButtons,
                                    scrollableContent = scrollableUtilityButtons,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 底栏纯图标工具按钮的说明文案：label 作可访问名称与气泡标题，description 作长按说明。 */
private data class PlayerIconTooltip(
    val label: String,
    val description: String? = null,
)

/** 底栏纯图标工具按钮：播放队列、音轨与字幕、定时。 */
@Composable
private fun PlayerIconUtilityButton(
    icon: ImageVector,
    tooltip: PlayerIconTooltip,
    tint: Color,
    upFocusRequester: FocusRequester?,
    onClick: () -> Unit,
) {
    val upRequester = upFocusRequester
    AppFocusIconButton(
        onClick = onClick,
        modifier = Modifier
            .size(AppComponentTokens.IconButtonSize)
            .then(
                if (upRequester != null) {
                    Modifier.focusProperties { up = upRequester }
                } else {
                    Modifier
                },
            ),
        focusCornerRadius = AppComponentTokens.IconButtonCornerRadius,
        tooltip = tooltip.label,
        tooltipDescription = tooltip.description,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = tooltip.label,
            tint = tint,
            modifier = Modifier.size(PLAYER_UTILITY_ICON_SIZE),
        )
    }
}

@Composable
private fun PlayerVolumeUtilityButton(
    volumeLevel: () -> Float,
    darkOverlay: Boolean,
    primaryText: Color,
    upFocusRequester: FocusRequester?,
    triggerModifier: Modifier,
    onClick: () -> Unit,
) {
    val level = volumeLevel()
    PlayerUtilityButton(
        icon = if (level <= 0f) AppIcons.VolumeX else AppIcons.VolumeUp,
        label = VolumeGainPolicy.percentLabel(level),
        contentDescription = stringResource(R.string.player_playback_volume),
        active = level > 1f,
        activeTint = primaryText,
        normalTint = if (darkOverlay) MediaOverlayTokens.overlayText else appColors.textSecondary,
        normalText = primaryText,
        tooltipDescription = stringResource(R.string.player_volume_hint),
        upFocusRequester = upFocusRequester,
        triggerModifier = triggerModifier,
        onClick = onClick,
    )
}

@Composable
private fun PlayerSpeedUtilityButton(
    speed: () -> Float,
    darkOverlay: Boolean,
    primaryText: Color,
    upFocusRequester: FocusRequester?,
    triggerModifier: Modifier,
    onClick: () -> Unit,
) {
    val currentSpeed = speed()
    PlayerUtilityButton(
        icon = AppIcons.Speed,
        label = formatPlaybackSpeed(currentSpeed),
        contentDescription = stringResource(R.string.player_playback_speed),
        active = abs(currentSpeed - 1f) > 0.005f,
        activeTint = appColors.overlayAccent(darkOverlay),
        normalTint = if (darkOverlay) MediaOverlayTokens.overlayText else appColors.textSecondary,
        normalText = primaryText,
        tooltipDescription = stringResource(R.string.player_speed_hint),
        upFocusRequester = upFocusRequester,
        triggerModifier = triggerModifier,
        onClick = onClick,
    )
}

@Composable
private fun BottomTimerLabelRow(
    timerLabel: () -> String?,
    onTimerClick: () -> Unit,
    overlayAccent: Color,
    primaryText: Color,
    abLoopActive: Boolean,
    onAbClick: (() -> Unit)?,
    timerTriggerModifier: Modifier = Modifier,
    abTriggerModifier: Modifier = Modifier,
    stackControls: Boolean = false,
) {
    val label = timerLabel()
    if (label == null && !abLoopActive) return
    val shape = MaterialTheme.shapes.extraSmall
    val timerInteractionSource = remember { MutableInteractionSource() }
    val timerFocusIndication = rememberAppFocusIndicationForShape(shape)
    val abInteractionSource = remember { MutableInteractionSource() }
    val abFocusIndication = rememberAppFocusIndicationForShape(shape)
    val timerLabelText = stringResource(R.string.player_timer_label_format, label.orEmpty())
    val timerBadge: @Composable (Modifier) -> Unit = { modifier ->
        if (label != null) {
            Row(
                modifier = modifier
                    .then(timerTriggerModifier)
                    .clip(shape)
                    .clickable(
                        interactionSource = timerInteractionSource,
                        indication = timerFocusIndication,
                        role = Role.Button,
                        onClickLabel = stringResource(R.string.player_adjust_timer),
                        onClick = onTimerClick,
                    )
                    .heightIn(min = AppComponentTokens.TouchTarget),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = AppIcons.Timer,
                    contentDescription = null,
                    tint = overlayAccent,
                    modifier = Modifier.size(AppIconSize.s16),
                )
                Spacer(Modifier.width(Spacing.s8))
                Text(
                    text = timerLabelText,
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = primaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
    val abBadge: @Composable (Modifier) -> Unit = { modifier ->
        if (abLoopActive && onAbClick != null) {
            Row(
                modifier = modifier
                    .then(abTriggerModifier)
                    .clip(shape)
                    .clickable(
                        interactionSource = abInteractionSource,
                        indication = abFocusIndication,
                        role = Role.Button,
                        onClickLabel = stringResource(R.string.player_ab_repeat_title),
                        onClick = onAbClick,
                    )
                    .heightIn(min = AppComponentTokens.TouchTarget)
                    .padding(horizontal = Spacing.s4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = AppIcons.Repeat,
                    contentDescription = null,
                    tint = overlayAccent,
                    modifier = Modifier.size(AppIconSize.s16),
                )
                Spacer(Modifier.width(Spacing.s4))
                Text(
                    text = stringResource(R.string.player_ab_badge),
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = primaryText,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
    if (stackControls) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AppComponentTokens.TouchTarget),
            verticalArrangement = Arrangement.Center,
        ) {
            timerBadge(Modifier.fillMaxWidth())
            if (label != null && abLoopActive && onAbClick != null) {
                Spacer(Modifier.height(Spacing.s4))
            }
            abBadge(Modifier)
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AppComponentTokens.TouchTarget),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            timerBadge(Modifier.weight(1f, fill = false))
            if (label != null && abLoopActive && onAbClick != null) {
                Spacer(Modifier.width(Spacing.s8))
            }
            abBadge(Modifier)
        }
    }
}

@Composable
private fun LivePlaybackTimeTexts(
    positionMs: () -> Long,
    durationMs: () -> Long,
    primaryText: Color,
    secondaryText: Color,
    modifier: Modifier = Modifier,
) {
    val currentPositionMs = positionMs()
    val totalDurationMs = durationMs()
    val unknownDurationLabel = stringResource(R.string.player_time_unknown)
    val unknownDurationSeparator = stringResource(R.string.player_time_unknown_separator)
    val durationLabel = formatPlaybackDurationLabel(
        durationMs = totalDurationMs,
        unknownDurationLabel = unknownDurationLabel,
        unknownSeparator = unknownDurationSeparator,
    )
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = formatPlaybackTime(currentPositionMs),
            style = MaterialTheme.typography.labelMedium.tabular(),
            color = primaryText,
            maxLines = 1,
            softWrap = false,
        )
        Spacer(Modifier.width(Spacing.s4))
        Text(
            text = durationLabel,
            style = MaterialTheme.typography.labelMedium.tabular(),
            color = secondaryText,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlayerUtilityButton(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    active: Boolean,
    activeTint: Color,
    normalTint: Color,
    normalText: Color,
    tooltipDescription: String? = null,
    upFocusRequester: FocusRequester? = null,
    triggerModifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val tint = if (active) activeTint else normalTint
    val upRequester = upFocusRequester
    val upFocusModifier = if (upRequester != null) {
        Modifier.focusProperties { up = upRequester }
    } else {
        Modifier
    }
    val shape = MaterialTheme.shapes.extraSmall
    val interactionSource = remember { MutableInteractionSource() }
    val focusIndication = rememberAppFocusIndicationForShape(shape)
    val accessibleName = playerUtilityButtonDescription(contentDescription, label)
    AppTooltip(label = contentDescription, description = tooltipDescription) {
        Row(
            modifier = Modifier
                .then(triggerModifier)
                .clip(shape)
                .then(upFocusModifier)
                .semantics { this.contentDescription = accessibleName }
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = focusIndication,
                    role = Role.Button,
                    onClickLabel = contentDescription,
                    onLongClick = {
                        // 长按说明由外层 AppTooltip 统一展示；非空 onLongClick 使长按后松手不触发 onClick。
                    },
                    onClick = onClick,
                )
                .defaultMinSize(minWidth = AppComponentTokens.TouchTarget, minHeight = AppComponentTokens.TouchTarget)
                .heightIn(min = AppComponentTokens.TouchTarget)
                .padding(horizontal = Spacing.s4),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(PLAYER_UTILITY_ICON_SIZE),
            )
            Spacer(Modifier.width(Spacing.s4))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.tabular(),
                color = if (active) activeTint else normalText,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
