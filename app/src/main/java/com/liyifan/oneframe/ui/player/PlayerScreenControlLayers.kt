/*
[INPUT]: 依赖 Compose animation（AnimatedVisibility/fadeIn/fadeOut）、foundation（background/layout.height/onSizeChanged）、runtime（Composable/State）、ui（Alignment/Modifier/Color/ImageBitmap/Density/IntOffset/graphicsLayer）、Media3 Player、domain（SleepTimerPolicy/SleepTimerState）、ui.theme（AppPlayerLayout/MediaOverlayTokens/Motion/Spacing）、ui.components.rememberAppWindowSize、同包 PlayerCenterControls、PlayerBottomControlsLive、PlayerSheet、LocalPlayerBottomChromeState、AlwaysExpandedChromeExpansion、rememberPlayerChromeInsets、resolvePlayerChromeOrientation、overlayScrimBrush、PlayerFoldPosture、TabletopCenterControlsPlacement、SubtitleSafeAreaController
[OUTPUT]: 导出 internal BottomControlsHeightHolder、playerCenterControlsContent、playerBottomControlsContent、PlayerVideoCenterControlsLayer、PlayerVideoBottomControlsLayer
[POS]: ui/player 的控制层装配：音频与视频共用的 B1 传输组与 C 底部层内容建造器（音量与倍速经 provider lambda 下沉读取，底栏透传定时音量倍速锁定与播放队列入口以及手势进度气泡 gestureBubble）；横屏 B1 传输组对齐画面层绝对中心（±0dp 偏移，容差 ±4dp）且不依赖底栏高度，折叠屏 tabletop 保留下区夹取；C 底部层按三段式安全区贴底，底部导航栏 inset 随展开分数收放（常驻收起态为 0dp 使细进度条贴屏幕底边，展开态保留 inset），底部呼出态 96–120dp 线性渐变遮罩随展开分数淡入，常驻收起无遮罩，并回写实测高度。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.liyifan.oneframe.domain.SleepTimerPolicy
import com.liyifan.oneframe.domain.SleepTimerState
import com.liyifan.oneframe.ui.components.rememberAppWindowSize
import com.liyifan.oneframe.ui.components.rememberTelevisionOverscanVertical
import com.liyifan.oneframe.ui.theme.AppPlayerLayout
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.Spacing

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
    gestureBubble: PlayerGestureProgressBubble? = null,
): @Composable (Modifier, Boolean, (@Composable () -> Unit)?, Boolean) -> Unit = {
        controlModifier,
        darkOverlay,
        portraitTransport,
        transportVisible,
    ->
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
        portraitTransport = portraitTransport,
        transportVisible = transportVisible,
        controlsLocked = ui.isControlsLocked,
        gestureBubble = gestureBubble,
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
            // 横屏 B1：画面可见区域绝对正中（水平、垂直均为 0dp 偏移）。
            Modifier.align(Alignment.Center).then(controlsGestureModifier)
        } else {
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .offset {
                    val measuredBottomBarHeightDp = with(screenDensity) {
                        bottomControlsHeight.heightPx.toDp().value
                    }
                    val bottomPaddingDp = if (foldPosture.isTabletop) {
                        tabletopControlsPlacement(measuredBottomBarHeightDp).bottomPaddingDp
                    } else {
                        AppPlayerLayout.bottomReserved.value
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
    portraitTransport: (@Composable () -> Unit)? = null,
    transportVisible: Boolean = true,
    content: @Composable (portraitTransport: (@Composable () -> Unit)?, transportVisible: Boolean) -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = Modifier.align(Alignment.BottomCenter).then(controlsGestureModifier),
        enter = fadeIn(Motion.short),
        exit = fadeOut(Motion.micro),
    ) {
        val chromeState = LocalPlayerBottomChromeState.current
        val expansion = chromeState?.expansion ?: AlwaysExpandedChromeExpansion
        val orientation = resolvePlayerChromeOrientation(rememberAppWindowSize().isLandscape)
        val tvOverscanVertical = rememberTelevisionOverscanVertical()
        val insets = rememberPlayerChromeInsets(
            orientation = orientation,
            extraTop = tvOverscanVertical,
        )
        // C 底部层贴安全区底边：底部导航栏 inset 决定内容底边，呼出态底部线性渐变遮罩固定 96–120dp 高。
        Box(
            modifier = Modifier
                .fillMaxWidth()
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
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(AppPlayerLayout.chromeScrimHeight)
                    .graphicsLayer { alpha = expansion.value.coerceIn(0f, 1f) }
                    .background(overlayScrimBrush(MediaOverlayTokens.BottomBarScrimStops)),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .playerChromeExpansionPaddings(
                        expansion = expansion,
                        horizontal = Spacing.none,
                        top = Spacing.none,
                        bottom = insets.bottom,
                    ),
            ) {
                content(portraitTransport, transportVisible)
            }
        }
    }
}
