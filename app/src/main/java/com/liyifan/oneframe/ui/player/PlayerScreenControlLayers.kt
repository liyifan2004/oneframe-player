/*
[INPUT]: 依赖 Compose animation（AnimatedVisibility/fadeIn/fadeOut）、foundation（background/layout/onSizeChanged）、foundation.layout（WindowInsets/WindowInsetsSides/displayCutout/navigationBars）、runtime（Composable/State）、ui（Alignment/Modifier/Color/ImageBitmap/Density/LayoutDirection/IntOffset/dp/graphicsLayer）、Media3 Player、domain（SleepTimerPolicy/SleepTimerState）、ui.theme（AppPlayerLayout/MediaOverlayTokens/Motion/Spacing）与同包 PlayerCenterControls、PlayerBottomControlsLive、PlayerSheet、LocalPlayerBottomChromeState、AlwaysExpandedChromeExpansion、portraitCenterControlsBottomPaddingDp、overlayScrimBrush、PlayerFoldPosture、TabletopCenterControlsPlacement、SubtitleSafeAreaController
[OUTPUT]: 导出 internal BottomControlsHeightHolder、playerCenterControlsContent、playerBottomControlsContent、PlayerVideoCenterControlsLayer、PlayerVideoBottomControlsLayer
[POS]: ui/player 的控制层装配：音频与视频共用的中心控制组和底栏内容建造器（音量与倍速经 provider lambda 下沉读取，底栏透传定时音量倍速锁定与播放队列入口（音轨字幕入口已迁入播放设置面板））、视频中心控制组（横屏垂直居中、竖屏贴底偏移；进 Motion.short 淡入、出 Motion.micro 淡出，无缩放无 tween）与底部控制栏显隐动画、底栏极弱渐变遮罩按 LocalPlayerBottomChromeState 展开分数联动透明度（常驻收起时无背景遮罩且不带导航/开孔内边距，细条贴住屏幕底边横贯全宽）与实测高度回写。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.liyifan.oneframe.domain.SleepTimerPolicy
import com.liyifan.oneframe.domain.SleepTimerState
import com.liyifan.oneframe.ui.theme.AppPlayerLayout
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.Spacing
import kotlin.math.roundToInt

/** 底栏实测高度的非快照持有器：布局回调写入、offset lambda 布局期读取，避免快照回写触发额外布局。 */
internal class BottomControlsHeightHolder {
    var heightPx: Int = 0
}

internal fun playerCenterControlsContent(
    ui: PlayerScreenState,
    state: PlayerUiState,
    actions: PlayerScreenActions,
    player: Player,
    rewindStepMs: Long,
    forwardStepMs: Long,
    focusModifier: Modifier,
    primaryButtonModifier: Modifier,
): @Composable (Color, Color, Boolean) -> Unit = { controlBackground, foreground, primaryOnly ->
    PlayerCenterControls(
        isPlaying = ui.playWhenReady,
        hasPrevious = state.hasPrevious,
        hasNext = state.hasNext,
        rewindStepMs = rewindStepMs,
        forwardStepMs = forwardStepMs,
        onPrevious = actions.goPrevious,
        onRewind = { actions.seekTo(player.currentPosition - rewindStepMs, -rewindStepMs) },
        onTogglePlayPause = actions.togglePlayPause,
        onForward = { actions.seekTo(player.currentPosition + forwardStepMs, forwardStepMs) },
        onNext = actions.goNext,
        controlBackground = controlBackground,
        foreground = foreground,
        modifier = focusModifier,
        primaryButtonModifier = primaryButtonModifier,
        primaryOnly = primaryOnly,
    )
}

internal fun playerBottomControlsContent(
    ui: PlayerScreenState,
    actions: PlayerScreenActions,
    player: Player,
    itemUi: PlayerItemState,
    sleepTimerState: SleepTimerState,
    sleepTimerRemainingTextState: State<String?>,
    timerEndOfCurrentLabel: String,
    seekPreview: ImageBitmap?,
    hapticsEnabled: Boolean,
    abRepeatEnabled: Boolean,
    forwardStepMs: Long,
    centerPlayFocusTarget: FocusRequestTarget,
    speedTriggerFocusTarget: FocusRequestTarget,
    volumeTriggerFocusTarget: FocusRequestTarget,
    timerTriggerFocusTarget: FocusRequestTarget,
    abTriggerFocusTarget: FocusRequestTarget,
): @Composable (Modifier, Boolean) -> Unit = { controlModifier, darkOverlay ->
    PlayerBottomControlsLive(
        positionMs = { ui.displayedPositionMs() },
        bufferedPositionMs = { ui.bufferedPositionMs },
        durationMs = { ui.durationMs },
        timerLabel = {
            sleepTimerRemainingTextState.value ?: if (SleepTimerPolicy.isEndOfCurrent(sleepTimerState)) {
                timerEndOfCurrentLabel
            } else {
                null
            }
        },
        speed = { itemUi.speed },
        volumeLevel = { ui.volumeLevel },
        isScrubbing = ui.isDraggingSeek,
        onScrubStart = { fraction ->
            ui.beginScrubSeek((fraction * ui.durationMs.coerceAtLeast(0L)).toLong())
            actions.touchControls()
        },
        onScrub = { fraction ->
            ui.updateDragSeekPosition((fraction * ui.durationMs.coerceAtLeast(0L)).toLong())
        },
        onScrubEnd = {
            if (ui.durationMs > 0L) {
                val target = ui.dragSeekPositionMs.coerceIn(0L, ui.durationMs)
                player.seekTo(target)
                ui.setCurrentPosition(target)
            }
            ui.stopSeekDrag()
            actions.touchControls()
        },
        onScrubCancel = {
            ui.cancelSeekDrag()
            actions.touchControls()
        },
        onSpeedClick = {
            ui.recordSheetTriggerFocus(PlayerSheet.SPEED, speedTriggerFocusTarget)
            actions.openSpeedSheet()
        },
        onVolumeClick = {
            ui.recordSheetTriggerFocus(PlayerSheet.VOLUME, volumeTriggerFocusTarget)
            actions.openVolumeSheet()
        },
        onTimerClick = {
            ui.recordSheetTriggerFocus(PlayerSheet.TIMER, timerTriggerFocusTarget)
            actions.openTimerSheet()
        },
        onQueueClick = { actions.openQueueSheet() },
        onLockClick = actions.toggleControlsLock,
        modifier = controlModifier,
        darkOverlay = darkOverlay,
        hapticsEnabled = hapticsEnabled,
        onAccessibilitySeek = { fraction ->
            if (ui.durationMs > 0L) {
                val target = (fraction * ui.durationMs).toLong().coerceIn(0L, ui.durationMs)
                player.seekTo(target)
                ui.setCurrentPosition(target)
                actions.touchControls()
            }
        },
        scrubPreview = seekPreview,
        upFocusRequester = centerPlayFocusTarget.requester,
        keyboardSeekStepMs = forwardStepMs,
        abRepeatState = itemUi.abRepeatState,
        abRepeatEnabled = abRepeatEnabled,
        onAbClick = {
            ui.recordSheetTriggerFocus(PlayerSheet.SETTINGS, abTriggerFocusTarget)
            actions.openSettingsSheet()
        },
        speedTriggerModifier = speedTriggerFocusTarget.modifier(),
        volumeTriggerModifier = volumeTriggerFocusTarget.modifier(),
        timerTriggerModifier = timerTriggerFocusTarget.modifier(),
        abTriggerModifier = abTriggerFocusTarget.modifier(),
    )
}

@Composable
internal fun BoxScope.PlayerVideoCenterControlsLayer(
    visible: Boolean,
    isLandscape: Boolean,
    foldPosture: PlayerFoldPosture,
    screenDensity: Density,
    bottomControlsHeight: BottomControlsHeightHolder,
    tabletopControlsPlacement: (Float) -> TabletopCenterControlsPlacement,
    controlsGestureModifier: Modifier,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = if (isLandscape && !foldPosture.isTabletop) {
            Modifier.align(Alignment.Center).then(controlsGestureModifier)
        } else {
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .offset {
                    val measuredBottomBarHeightDp = with(screenDensity) {
                        bottomControlsHeight.heightPx.toDp().value
                    }
                    val baseBottomPaddingDp = portraitCenterControlsBottomPaddingDp(
                        measuredBottomBarHeightDp = measuredBottomBarHeightDp,
                        fallbackDp = AppPlayerLayout.bottomReserved.value,
                        minGapDp = Spacing.s16.value,
                    )
                    val bottomPaddingDp = if (foldPosture.isTabletop) {
                        tabletopControlsPlacement(measuredBottomBarHeightDp).bottomPaddingDp
                    } else {
                        baseBottomPaddingDp
                    }
                    IntOffset(
                        x = 0,
                        y = -with(screenDensity) { bottomPaddingDp.dp.roundToPx() },
                    )
                }
                .then(controlsGestureModifier)
        },
        enter = fadeIn(animationSpec = Motion.short),
        exit = fadeOut(animationSpec = Motion.micro),
    ) {
        content()
    }
}

@Composable
internal fun BoxScope.PlayerVideoBottomControlsLayer(
    visible: Boolean,
    controlsGestureModifier: Modifier,
    foldPosture: PlayerFoldPosture,
    screenDensity: Density,
    subtitleSafeArea: SubtitleSafeAreaController,
    bottomControlsHeight: BottomControlsHeightHolder,
    tabletopControlsPlacement: (Float) -> TabletopCenterControlsPlacement,
    onTabletopPlacement: (TabletopCenterControlsPlacement) -> Unit,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = Modifier.align(Alignment.BottomCenter).then(controlsGestureModifier),
        enter = fadeIn(Motion.short),
        exit = fadeOut(Motion.micro),
    ) {
        val chromeState = LocalPlayerBottomChromeState.current
        val expansion = chromeState?.expansion ?: AlwaysExpandedChromeExpansion
        // 仅圆角裁切模式让收起细条贴住屏幕底边与真实圆角重合；旧系统兜底保持系统内边距，细条仍在导航栏上方可见。
        val cornerAdaptation = rememberSeekBarCornerAdaptation()
        val insetExpansion = if (cornerAdaptation.treatment is SeekBarCornerTreatment.ScreenCornerClip) {
            expansion
        } else {
            AlwaysExpandedChromeExpansion
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .playerBottomChromeInsets(insetExpansion)
                .onSizeChanged { size ->
                    subtitleSafeArea.updateControlsHeight(size.height)
                    bottomControlsHeight.heightPx = size.height
                    if (foldPosture.isTabletop) {
                        val density = screenDensity.density
                        val measuredHeightDp = if (density > 0f) {
                            size.height / density
                        } else {
                            0f
                        }
                        onTabletopPlacement(tabletopControlsPlacement(measuredHeightDp))
                    }
                },
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = expansion.value }
                    .background(overlayScrimBrush(MediaOverlayTokens.BottomBarScrimStops)),
            )
            content()
        }
    }
}

/**
 * 底部控制层系统内边距按展开分数缩放：完全收起时常驻细条贴住屏幕底边并横贯全宽，
 * 让真实屏幕底部圆角裁切与屏幕圆角完全重合；展开后逐步恢复开孔横向与导航栏边距。
 */
@Composable
private fun Modifier.playerBottomChromeInsets(expansion: State<Float>): Modifier {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val horizontalCutout = WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
    val navigationBars = WindowInsets.navigationBars
    return layout { measurable, constraints ->
        val fraction = expansion.value.coerceIn(0f, 1f)
        val left = maxOf(
            horizontalCutout.getLeft(density, layoutDirection),
            navigationBars.getLeft(density, layoutDirection),
        ) * fraction
        val right = maxOf(
            horizontalCutout.getRight(density, layoutDirection),
            navigationBars.getRight(density, layoutDirection),
        ) * fraction
        val bottom = navigationBars.getBottom(density) * fraction
        val leftPx = left.roundToInt()
        val rightPx = right.roundToInt()
        val bottomPx = bottom.roundToInt()
        val width = constraints.maxWidth
        val childWidth = (width - leftPx - rightPx).coerceAtLeast(0)
        val childMaxHeight = if (constraints.hasBoundedHeight) {
            (constraints.maxHeight - bottomPx).coerceAtLeast(0)
        } else {
            constraints.maxHeight
        }
        val placeable = measurable.measure(
            constraints.copy(
                minWidth = constraints.minWidth.coerceAtMost(childWidth),
                maxWidth = childWidth,
                minHeight = 0,
                maxHeight = childMaxHeight,
            ),
        )
        layout(width, placeable.height + bottomPx) {
            placeable.placeRelative(leftPx, 0)
        }
    }
}
