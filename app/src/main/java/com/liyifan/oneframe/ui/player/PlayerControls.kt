/*
[INPUT]: 依赖 Compose BoxWithConstraints/布局/语义/焦点/图形、runtime（derivedStateOf/getValue）、domain.AbRepeatPolicy/AbRepeatState/VolumeGainPolicy、ui.components（AppFocusIconButton、AppTooltip、rememberAppWindowSize、rememberTelevisionDevice/Overscan）、ui.theme（AppComponentTokens、AppIconSize、AppIcons、AppSpacing、Spacing、MediaOverlayTokens、appColors、appDesignPalette、playerAudioSeekBarColors、rememberAppFocusIndicationForShape、tabular）、同包 PlayerBottomChromeState/LocalPlayerBottomChromeState/AlwaysExpandedChromeExpansion/PlayerUnifiedSeekBar/PlayerUtilityButtonRow/playerChromeSectionCollapse/PlayerChromeCollapsibleSection/playerChromeProgressHorizontalInset/PlayerLockEntryButton、rememberPlayerChromeInsets/playerChromeMetrics/resolvePlayerChromeOrientation/PLAYER_PORTRAIT_TRANSPORT_EDGE/PlayerChromeEdge/rememberPlayerScreenCornerRadiusDp/resolveCollapsedPlayerProgressHorizontalInset、PlayerHaptics、formatPlaybackTime、formatPlaybackSpeed、bottomBarUsableWidthDp、shouldStackBottomControls、formatPlaybackDurationLabel、playerUtilityButtonDescription、shouldStackTimeAndTools 与 R.string.player_* 资源
[OUTPUT]: 导出 PlayerBottomControls、internal PlayerBottomControlsLive；文件内私有可组合 PlayerIconUtilityButton、PlayerVolumeUtilityButton、PlayerSpeedUtilityButton、BottomTimerLabelRow、LivePlaybackTimeTexts 与 PlayerUtilityButton（参数对象 PlayerUtilityButtonParams/PlayerIconUtilityParams）；C 层竖屏传输组与时间/工具行子区段由 PlayerBottomChrome 的 BottomPortraitTransportSection/BottomTimeAndToolsSection 承接
[POS]: ui/player 的 C 底部层唯一实现（横竖屏同构）：C1 进度条展开态左右缘与内容盒完全重合（竖屏 16dp、横屏 max(cutout,nav)+16dp），常驻收起态左右内缩取 max(内容盒内缩, 屏幕底部圆角半径 + 2dp；API < 31 回退 32dp) 并经 playerChromeProgressHorizontalInset 随 spring 展开分数连续过渡、C2 时间靠左、C3 工具按钮行固定 48dp 等宽槽位（竖屏默认字号且可用宽度足够时经 shouldStackTimeAndTools 与时间合回同一行，4dp 行内间距）（含倍速文字三态等宽）+ 4dp 簇间距 + 靠右 + 顺序 队列→倍速→定时→音量→锁定；竖屏额外在 C 层最上方渲染 B1 传输组（PLAYER_PORTRAIT_TRANSPORT_EDGE 居中，4dp 簇间距）；作品根节点挂手势屏障消费指针事件；经 LocalPlayerBottomChromeState 读取展开分数驱动唯一进度条与可折叠区段同步收放；手势气泡经 gestureBubble 透传到唯一进度条当前进度位置显示（倍速/位移累计，常驻开关不影响气泡宿主，仅决定收起态进度条是否临时出现）；激活态（倍速 ≠ 1.0、定时已设、锁定已开、音量 >100%）只把图标或文字染成 appDesignPalette.accent，不画任何实心底块或描边，非激活态中性色；五个工具按钮统一 48dp 槽位内居中 40dp 视觉按压框（PlayerToolSlotVisual，12dp 圆角），视频遮罩按压底色使用 MediaOverlayTokens.OverlayControlPressed（78% 深色半透明，禁止复用页面 surfaceSunken），音频页使用 surfaceSunken，按压框距屏幕底边保留槽位内边距；视频深色遮罩进度条使用 accent 填充与中性灰轨道（展开与常驻同色），音频页使用 playerAudioSeekBarColors。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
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
import com.liyifan.oneframe.ui.components.AppShapeControl
import com.liyifan.oneframe.ui.components.AppTooltip
import com.liyifan.oneframe.ui.components.rememberAppWindowSize
import com.liyifan.oneframe.ui.components.rememberTelevisionDevice
import com.liyifan.oneframe.ui.components.rememberTelevisionOverscanHorizontal
import com.liyifan.oneframe.ui.components.rememberTelevisionOverscanVertical
import com.liyifan.oneframe.ui.formatPlaybackSpeed
import com.liyifan.oneframe.ui.formatPlaybackTime
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.LocalAppColors
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appColors
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.playerAudioSeekBarColors
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndicationForShape
import com.liyifan.oneframe.ui.theme.tabular
import kotlin.math.abs

private const val PLAYER_SPEED_NEUTRAL_EPSILON: Float = 0.005f
private const val PLAYER_TOOL_PRESS_SCALE: Float = 0.98f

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
    portraitTransport: (@Composable () -> Unit)? = null,
    transportVisible: Boolean = true,
    gestureBubble: PlayerGestureProgressBubble? = null,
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
        portraitTransport = portraitTransport,
        transportVisible = transportVisible,
        gestureBubble = gestureBubble,
    )
}

/**
 * 播放器底部 C 层延迟读取版本：位置/缓冲/时长/定时文案在各自叶子组件重组域内读取，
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
    portraitTransport: (@Composable () -> Unit)? = null,
    transportVisible: Boolean = true,
    controlsLocked: Boolean = false,
    gestureBubble: PlayerGestureProgressBubble? = null,
) {
    val primaryText = if (darkOverlay) MediaOverlayTokens.OverlayTextPrimary else appColors.textPrimary
    val secondaryText = if (darkOverlay) MediaOverlayTokens.overlayText else appColors.textTertiary
    val accentToken = appDesignPalette.accent
    val baseColors = appColors
    val seekBarColors = if (darkOverlay) {
        // 视频深色遮罩进度条：轨道与缓冲取 MediaOverlayTokens 中性灰，填充取当前主题 accent（PlayerSeekBar 内部读取）。
        baseColors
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
    val windowSize = rememberAppWindowSize()
    val fallbackWindowWidthDp = windowSize.widthDp
    val orientation = resolvePlayerChromeOrientation(windowSize.isLandscape)
    val metrics = playerChromeMetrics(orientation)
    val insets = rememberPlayerChromeInsets(
        orientation = orientation,
        extraTop = tvOverscanVertical,
        extraHorizontal = tvOverscanHorizontal,
    )
    val horizontalPadding = insets.horizontal
    val screenCornerRadiusDp = rememberPlayerScreenCornerRadiusDp()
    val collapsedProgressInset = resolveCollapsedPlayerProgressHorizontalInset(
        contentInset = horizontalPadding,
        screenCornerRadius = screenCornerRadiusDp,
    )
    val iconPressedContainerColor = MediaOverlayTokens.OverlayControlPressed.takeIf { darkOverlay }
    val utilityButtons: @Composable () -> Unit = {
        val iconTint = if (darkOverlay) MediaOverlayTokens.overlayText else appColors.textSecondary
        val timerActive = timerLabel() != null
        PlayerIconUtilityButton(
            PlayerIconUtilityParams(
                icon = AppIcons.PlaylistPlay,
                tooltip = PlayerIconTooltip(
                    label = stringResource(R.string.player_playback_queue),
                    description = stringResource(R.string.player_queue_hint),
                ),
                tint = iconTint,
                active = false,
                testTag = PLAYER_CHROME_TOOL_QUEUE_TAG,
                upFocusRequester = upFocusRequester,
                pressedContainerColor = iconPressedContainerColor,
                onClick = onQueueClick,
            ),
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
            PlayerIconUtilityParams(
                icon = AppIcons.Timer,
                tooltip = PlayerIconTooltip(
                    label = stringResource(R.string.player_sleep_timer_title),
                ),
                tint = iconTint,
                active = timerActive,
                testTag = PLAYER_CHROME_TOOL_TIMER_TAG,
                upFocusRequester = upFocusRequester,
                pressedContainerColor = iconPressedContainerColor,
                onClick = onTimerClick,
            ),
        )
        PlayerVolumeUtilityButton(
            volumeLevel = volumeLevel,
            darkOverlay = darkOverlay,
            primaryText = primaryText,
            upFocusRequester = upFocusRequester,
            triggerModifier = volumeTriggerModifier,
            onClick = onVolumeClick,
        )
        if (!televisionUi && darkOverlay) {
            PlayerLockEntryButton(
                tint = if (controlsLocked) accentToken else MediaOverlayTokens.overlayText,
                focusUpRequester = upFocusRequester,
                onClick = onLockClick,
                modifier = Modifier.testTag(PLAYER_CHROME_TOOL_LOCK_TAG),
            )
        }
    }
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val layoutWidthDp = maxWidth.value.takeIf { it.isFinite() }
            ?: fallbackWindowWidthDp
        val usableWidthDp = bottomBarUsableWidthDp(layoutWidthDp, horizontalPadding.value)
        val stackControls = shouldStackBottomControls(
            fontScale = fontScale,
            availableWidthDp = usableWidthDp,
        )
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
                    markerColor = accentToken,
                    expandedTrackCenterY = resolveExpandedSeekBarCenterY(orientation),
                    gestureBubble = gestureBubble,
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .playerChromeExpansionPaddings(
                    expansion = expansion,
                    horizontal = Spacing.none,
                    top = metrics.bottomBarTopPadding,
                    bottom = metrics.bottomBarBottomPadding,
                ),
        ) {
            BottomPortraitTransportSection(
                visible = showChromeControls && transportVisible,
                expansion = expansion,
                horizontalPadding = horizontalPadding,
                rowGap = metrics.rowGap,
                content = portraitTransport,
            )
            // 进度条与以下区域挂手势屏障，避免横向/纵向滑动透传到视频手势层。
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .playerBottomControlsGestureShield(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    PlayerChromeCollapsibleSection(
                        visible = showChromeControls,
                        expansion = expansion,
                        modifier = Modifier.padding(horizontal = horizontalPadding),
                    ) {
                        BottomTimerLabelRow(
                            timerLabel = timerLabel,
                            onTimerClick = onTimerClick,
                            overlayAccent = accentToken,
                            primaryText = primaryText,
                            abLoopActive = abLoopActive,
                            onAbClick = onAbClick,
                            timerTriggerModifier = timerTriggerModifier,
                            abTriggerModifier = abTriggerModifier,
                            stackControls = stackControls,
                        )
                    }
                    // C1 进度条：展开态铺满内容盒；常驻收起态按屏幕底部圆角安全内缩，并随 spring 展开分数过渡。
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .playerChromeProgressHorizontalInset(
                                expansion = expansion,
                                contentInset = horizontalPadding,
                                collapsedInset = collapsedProgressInset,
                            )
                            .testTag(PLAYER_CHROME_PROGRESS_TAG),
                    ) {
                        seekBarContent()
                    }
                    PlayerChromeCollapsibleSection(
                        visible = showChromeControls,
                        expansion = expansion,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalPadding),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Spacer(Modifier.height(metrics.rowGap))
                            BottomTimeAndToolsSection(
                                stackControls = shouldStackTimeAndTools(
                                    fontScale = fontScale,
                                    availableWidthDp = usableWidthDp,
                                ),
                                style = BottomTimeAndToolsStyle(
                                    rowGap = metrics.bottomRowGap,
                                    toolSpacing = metrics.utilityButtonSpacing,
                                    inlineGap = metrics.utilityButtonSpacing,
                                ),
                                timeContent = {
                                    LivePlaybackTimeTexts(
                                        positionMs = positionMs,
                                        durationMs = durationMs,
                                        primaryText = primaryText,
                                        secondaryText = secondaryText,
                                    )
                                },
                                utilityButtons = utilityButtons,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 底栏手势屏障：底栏区域自行消费指针事件，阻止事件继续透传到下层全屏手势层，
 * 因此在底栏任意位置横向/纵向滑动都不会触发视频进度拖动、亮度或音量手势。
 * 子按钮与进度条先于父级处理 Main 事件，点击与拖动进度条不受影响。
 */
private fun Modifier.playerBottomControlsGestureShield(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Main)
            event.changes.forEach { change -> change.consume() }
        }
    }
}

/** 底栏纯图标工具按钮的说明文案：label 作可访问名称与气泡标题，description 作长按说明。 */
private data class PlayerIconTooltip(
    val label: String,
    val description: String? = null,
)

private data class PlayerIconUtilityParams(
    val icon: ImageVector,
    val tooltip: PlayerIconTooltip,
    val tint: Color,
    val active: Boolean,
    val testTag: String,
    val upFocusRequester: FocusRequester?,
    val pressedContainerColor: Color?,
    val onClick: () -> Unit,
)

/** 底栏纯图标工具按钮：播放队列、定时。 */
@Composable
private fun PlayerIconUtilityButton(params: PlayerIconUtilityParams) {
    val upRequester = params.upFocusRequester
    val resolvedTint = if (params.active) appDesignPalette.accent else params.tint
    AppFocusIconButton(
        onClick = params.onClick,
        modifier = Modifier
            .testTag(params.testTag)
            .size(AppComponentTokens.IconButtonSize)
            .then(
                if (upRequester != null) {
                    Modifier.focusProperties { up = upRequester }
                } else {
                    Modifier
                },
            ),
        focusCornerRadius = AppComponentTokens.IconButtonCornerRadius,
        tooltip = params.tooltip.label,
        tooltipDescription = params.tooltip.description,
        pressedContainerColor = params.pressedContainerColor,
    ) {
        Icon(
            imageVector = params.icon,
            contentDescription = params.tooltip.label,
            tint = resolvedTint,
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
        PlayerUtilityButtonParams(
            icon = if (level <= 0f) AppIcons.VolumeX else AppIcons.VolumeUp,
            label = VolumeGainPolicy.percentLabel(level),
            contentDescription = stringResource(R.string.player_playback_volume),
            active = level > 1f,
            activeTint = appDesignPalette.accent,
            normalTint = if (darkOverlay) MediaOverlayTokens.overlayText else appColors.textSecondary,
            normalText = primaryText,
            tooltipDescription = stringResource(R.string.player_volume_hint),
            upFocusRequester = upFocusRequester,
            triggerModifier = triggerModifier,
            testTag = PLAYER_CHROME_TOOL_VOLUME_TAG,
            pressedContainerColor = if (darkOverlay) MediaOverlayTokens.OverlayControlPressed else appDesignPalette.surfaceSunken,
            showIcon = true,
            showLabel = false,
            onClick = onClick,
        ),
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
    val active = abs(currentSpeed - 1f) > PLAYER_SPEED_NEUTRAL_EPSILON
    PlayerUtilityButton(
        PlayerUtilityButtonParams(
            icon = AppIcons.Speed,
            label = formatPlaybackSpeed(currentSpeed),
            contentDescription = stringResource(R.string.player_playback_speed),
            active = active,
            activeTint = appDesignPalette.accent,
            normalTint = if (darkOverlay) MediaOverlayTokens.overlayText else appColors.textSecondary,
            normalText = primaryText,
            tooltipDescription = stringResource(R.string.player_speed_hint),
            upFocusRequester = upFocusRequester,
            triggerModifier = triggerModifier,
            testTag = PLAYER_CHROME_TOOL_SPEED_TAG,
            pressedContainerColor = if (darkOverlay) MediaOverlayTokens.OverlayControlPressed else appDesignPalette.surfaceSunken,
            showIcon = !active,
            showLabel = active,
            onClick = onClick,
        ),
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
                    modifier = Modifier.size(PLAYER_UTILITY_ICON_SIZE),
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
                    modifier = Modifier.size(PLAYER_UTILITY_ICON_SIZE),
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

private data class PlayerUtilityButtonParams(
    val icon: ImageVector,
    val label: String,
    val contentDescription: String,
    val active: Boolean,
    val activeTint: Color,
    val normalTint: Color,
    val normalText: Color,
    val pressedContainerColor: Color,
    val tooltipDescription: String? = null,
    val upFocusRequester: FocusRequester? = null,
    val triggerModifier: Modifier = Modifier,
    val testTag: String = "",
    val showIcon: Boolean = true,
    val showLabel: Boolean = true,
    val onClick: () -> Unit,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlayerUtilityButton(params: PlayerUtilityButtonParams) {
    val upRequester = params.upFocusRequester
    val upFocusModifier = if (upRequester != null) {
        Modifier.focusProperties { up = upRequester }
    } else {
        Modifier
    }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) PLAYER_TOOL_PRESS_SCALE else 1f,
        animationSpec = Motion.micro,
        label = "playerUtilityPressScale",
    )
    val focusIndication = rememberAppFocusIndicationForShape(
        shape = AppShapeControl,
        drawPressOverlay = false,
    )
    val accessibleName = playerUtilityButtonDescription(params.contentDescription, params.label)
    AppTooltip(label = params.contentDescription, description = params.tooltipDescription) {
        Box(
            modifier = Modifier
                .then(params.triggerModifier)
                .then(if (params.testTag.isNotEmpty()) Modifier.testTag(params.testTag) else Modifier)
                .size(AppComponentTokens.TouchTarget)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .then(upFocusModifier)
                .semantics { this.contentDescription = accessibleName }
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = focusIndication,
                    role = Role.Button,
                    onClickLabel = params.contentDescription,
                    onLongClick = {
                        // 长按说明由外层 AppTooltip 统一展示；非空 onLongClick 使长按后松手不触发 onClick。
                    },
                    onClick = params.onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            PlayerToolSlotVisual(
                pressed = pressed,
                pressedBackground = params.pressedContainerColor,
            ) {
                PlayerUtilityButtonContent(params = params, pressed = pressed)
            }
        }
    }
}

@Composable
private fun PlayerUtilityButtonContent(
    params: PlayerUtilityButtonParams,
    pressed: Boolean,
) {
    val pressedOnOverlay = pressed && params.pressedContainerColor == MediaOverlayTokens.OverlayControlPressed
    val tint = when {
        pressedOnOverlay -> MediaOverlayTokens.OverlayTextPrimary
        params.active -> params.activeTint
        else -> params.normalTint
    }
    val labelColor = when {
        pressedOnOverlay -> MediaOverlayTokens.OverlayTextPrimary
        params.active -> params.activeTint
        else -> params.normalText
    }
    Row(
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (params.showIcon) {
            Icon(
                imageVector = params.icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(PLAYER_UTILITY_ICON_SIZE),
            )
        }
        if (params.showLabel) {
            if (params.showIcon) {
                Spacer(Modifier.width(Spacing.s4))
            }
            Text(
                text = params.label,
                style = MaterialTheme.typography.labelMedium.tabular(),
                color = labelColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
            )
        }
    }
}
