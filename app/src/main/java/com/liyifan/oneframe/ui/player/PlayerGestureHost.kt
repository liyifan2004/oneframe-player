/*
[INPUT]: 依赖 android.content.res.Resources；依赖 Compose runtime（Composable、LaunchedEffect、SideEffect、getValue、remember、rememberUpdatedState、snapshotFlow）；依赖 Compose ui（Modifier、hapticfeedback.HapticFeedback、input.pointer（PointerEventPass、PointerEventType、pointerInput）、platform.LocalLayoutDirection、platform.LocalResources、unit.LayoutDirection）；依赖 lifecycle.compose.collectAsStateWithLifecycle；依赖 Media3 Player；依赖 data.AppSettingsRepository，domain（PlaybackSpeedPolicy、PlayerControlMath、PlayerGesturePolicy、PlayerLockPolicy、VolumeGainPolicy），ui.components（HapticTier、PlayerGestureLayer、PlayerGestureLayerState、rememberAppHaptics、rememberPlayerGestureLayerState）与 ui.player.gesture（PlayerGestureConfig、PlayerGestureEffect、PlayerGestureTuning、PlayerGestureUiState、VerticalAdjustTarget）；依赖 ui.formatPlaybackTime、R.string.player_hud_* 资源、同包 PlayerControls.formatBrightnessPercent、PlayerScreenState（含 VerticalMode）、PlayerItemState、PlayerScreenActions、PlayerHud、StepSeekPlaybackController
[OUTPUT]: 导出 PlayerGestureHost 可组合函数（保持既有参数与语义，追加 gestureStepSeekEnabled、onGestureState、onSeekUndoOffer、onGuideVisibility、onLockedSpeedReleaseReady 五个带默认值参数）、internal 纯规则 resolveGestureSeekTarget 与 resolveSpeedGuideVisibility
[POS]: ui/player 的手势层宿主。以 PlayerGestureEngine 效果流驱动播放器动作：控件显隐与播放暂停、双击/逐秒位移（双击快进与快退步长分别取 forwardStepMs 与 rewindStepMs，与呼出控件快进/快退按钮同源，经 seekByGesture 跳转不触发旧快退/快进 HUD，StepSeekEnter 时记录播放态并暂停，StepSeekExit 时仅恢复进入前正在播放的播放）、临时与锁定倍速（经 PlaybackSpeedPolicy.playbackParameters 实时读取 speedPreservePitch，进入/调速/锁定/恢复统一走同一函数，不写持久状态，退出恢复锁定倍速或 itemUi.speed）、横向进度拖动（按容器宽度换算比例并只更新拖动位置，由进度条气泡呈现目标进度，不再弹居中 HUD）、单击显隐选区（未呼出任意位置呼出；已呼出仅进度条顶边以上空白收起，按 PointerEventPass.Initial 记录的按下纵坐标与 ui.seekBarTopYPx 经 shouldToggleControlsOnTap 判定）、左亮度/右音量纵向调节、W0 AppHaptics 触觉（HapticPress 映射最轻 TAP 档作为按下已收到反馈）与引导计数；经 SeekUndoRecorder 记录逐秒位移/双击累加/拖动前的进度并在手势结束时回调 onSeekUndoOffer 提供撤销起点；向布局暴露手势状态与引导可见性回调，并提供锁定倍速胶囊释放入口；itemUi 随 itemId+uri 媒体键重建，其引用变化时经 layerState.resetSession() 重置引擎解除锁定倍速并清空瞬时状态；锁定与外部禁用条件经 PlayerLockPolicy 关闭手势层，锁定控件时保留锁定倍速供胶囊解除，其他禁用条件重置引擎。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.AppSettingsRepository
import com.liyifan.oneframe.domain.PlaybackSpeedPolicy
import com.liyifan.oneframe.domain.PlayerControlMath
import com.liyifan.oneframe.domain.PlayerGesturePolicy
import com.liyifan.oneframe.domain.PlayerLockPolicy
import com.liyifan.oneframe.domain.VolumeGainPolicy
import com.liyifan.oneframe.ui.components.HapticTier
import com.liyifan.oneframe.ui.components.PlayerGestureLayer
import com.liyifan.oneframe.ui.components.PlayerGestureLayerState
import com.liyifan.oneframe.ui.components.rememberAppHaptics
import com.liyifan.oneframe.ui.components.rememberPlayerGestureLayerState
import com.liyifan.oneframe.ui.player.gesture.PlayerGestureConfig
import com.liyifan.oneframe.ui.player.gesture.PlayerGestureEffect
import com.liyifan.oneframe.ui.player.gesture.PlayerGestureUiState
import com.liyifan.oneframe.ui.player.gesture.VerticalAdjustTarget
import com.liyifan.oneframe.ui.theme.AppIcons

private const val SPEED_GUIDE_VISIBLE_TIMES: Int = 5

/** 最近一次单击按下的容器纵坐标（像素），供单击显隐选区判定；不参与重组。 */
private class PlayerTapPosition {
    var yPx: Float = Float.NaN
}

/** 临时倍速引导展示状态：visible 控制是否显示完整引导，firstTime 决定 3 秒或 2 秒停留。 */
private class SpeedGuideState {
    private var visible: Boolean = false
    private var firstTime: Boolean = false
    var onVisibility: (Boolean, Boolean) -> Unit = { _, _ -> }

    fun onSpeedEnter(settingsRepository: AppSettingsRepository) {
        val previousCount = settingsRepository.settings.value.speedGestureGuideCount
        settingsRepository.setSpeedGestureGuideCount(previousCount + 1)
        val (show, first) = resolveSpeedGuideVisibility(previousCount)
        visible = show
        firstTime = first
        onVisibility(show, first)
    }

    fun hide() {
        if (!visible) return
        visible = false
        onVisibility(false, firstTime)
    }
}

/** 前 5 次进入临时倍速显示完整引导，第 1 次为首用。 */
internal fun resolveSpeedGuideVisibility(previousCount: Int): Pair<Boolean, Boolean> = (previousCount < SPEED_GUIDE_VISIBLE_TIMES) to (previousCount == 0)

/** 相对位移夹取到媒体可播放区间；时长未知时仅保证不早于 0。 */
internal fun resolveGestureSeekTarget(currentPositionMs: Long, durationMs: Long, deltaMs: Long): Long {
    val rawTarget = currentPositionMs + deltaMs
    return if (durationMs > 0L) rawTarget.coerceIn(0L, durationMs) else rawTarget.coerceAtLeast(0L)
}

@Composable
internal fun PlayerGestureHost(
    player: Player,
    ui: PlayerScreenState,
    itemUi: PlayerItemState,
    actions: PlayerScreenActions,
    settingsRepository: AppSettingsRepository,
    haptic: HapticFeedback,
    rewindStepMs: Long,
    forwardStepMs: Long,
    isVideo: Boolean,
    enabled: Boolean,
    gestureHorizontalSeekEnabled: Boolean = true,
    gestureDoubleTapSeekEnabled: Boolean = true,
    gestureLongPressSpeedEnabled: Boolean = true,
    hapticsEnabled: Boolean = true,
    longPressSpeed: Float = PlaybackSpeedPolicy.LONG_PRESS_SPEED,
    modifier: Modifier = Modifier,
    gestureStepSeekEnabled: Boolean? = null,
    onGestureState: (PlayerGestureUiState) -> Unit = {},
    onSeekUndoOffer: (previousPositionMs: Long) -> Unit = {},
    onGuideVisibility: (visible: Boolean, firstTime: Boolean) -> Unit = { _, _ -> },
    onLockedSpeedReleaseReady: (release: () -> Unit) -> Unit = {},
) {
    val resources = LocalResources.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val settings by settingsRepository.settings.collectAsStateWithLifecycle()
    val stepSeekEnabled = gestureStepSeekEnabled ?: settings.gestureStepSeekEnabled
    val layerState = rememberPlayerGestureLayerState()
    val guideState = remember { SpeedGuideState() }
    val stepSeekPlayback = remember(player) { StepSeekPlaybackController(player) }
    val appHaptics = rememberAppHaptics()
    val currentHapticsEnabled by rememberUpdatedState(hapticsEnabled)
    val performGestureHaptic: (HapticTier) -> Unit = remember(haptic, appHaptics) {
        { tier -> if (currentHapticsEnabled) appHaptics.perform(tier) }
    }
    val latestOnGestureState by rememberUpdatedState(onGestureState)
    val latestOnSeekUndoOffer by rememberUpdatedState(onSeekUndoOffer)
    val releaseLockedSpeed = remember(layerState) { { layerState.releaseLockedSpeed() } }
    val tapPosition = remember { PlayerTapPosition() }
    val undoRecorder = remember { SeekUndoRecorder() }

    SideEffect {
        guideState.onVisibility = onGuideVisibility
        onLockedSpeedReleaseReady(releaseLockedSpeed)
    }
    LaunchedEffect(layerState) {
        var previousPhase: PlayerGestureUiState.Phase? = null
        snapshotFlow { layerState.state.value }.collect { state ->
            val leftAccumulation = previousPhase == PlayerGestureUiState.Phase.ACCUMULATING &&
                state.phase != PlayerGestureUiState.Phase.ACCUMULATING
            previousPhase = state.phase
            if (leftAccumulation) {
                undoRecorder.onAccumulationEnd(player.currentPosition)?.let(latestOnSeekUndoOffer)
            }
            latestOnGestureState(state)
        }
    }
    // itemUi 经 rememberPlayerItemState 按 itemId+uri 媒体键重建：换条目时解除锁定倍速并清空手势瞬时状态。
    LaunchedEffect(layerState, itemUi) {
        layerState.resetSession()
        undoRecorder.reset()
    }

    layerState.resetWhenDisabled = !ui.isControlsLocked
    PlayerGestureLayer(
        config = PlayerGestureConfig(
            horizontalSeekEnabled = gestureHorizontalSeekEnabled,
            doubleTapSeekEnabled = gestureDoubleTapSeekEnabled,
            stepSeekEnabled = stepSeekEnabled,
            longPressSpeedEnabled = gestureLongPressSpeedEnabled,
            doubleTapForwardStepMs = forwardStepMs,
            doubleTapBackwardStepMs = rewindStepMs,
            longPressSpeed = longPressSpeed,
            currentSpeed = itemUi.speed,
        ),
        state = layerState,
        enabled = enabled && PlayerLockPolicy.canHandleGesture(ui.isControlsLocked),
        modifier = modifier.then(
            Modifier.pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type == PointerEventType.Press) {
                            tapPosition.yPx = event.changes.firstOrNull()?.position?.y ?: Float.NaN
                        }
                    }
                }
            },
        ),
        onEffect = { effect ->
            when (effect) {
                PlayerGestureEffect.ToggleControls -> {
                    if (isVideo) {
                        if (shouldToggleControlsOnTap(
                                controlsVisible = ui.controlsVisible,
                                tapYPx = tapPosition.yPx,
                                seekBarTopYPx = ui.seekBarTopYPx,
                            )
                        ) {
                            ui.toggleControlsVisibility()
                        }
                    }
                    actions.touchControls()
                }

                PlayerGestureEffect.TogglePlayPause -> actions.togglePlayPause()

                is PlayerGestureEffect.SeekBy -> {
                    val durationMs = player.duration.takeIf { it > 0L } ?: ui.durationMs
                    val currentPositionMs = player.currentPosition
                    when (layerState.state.value.phase) {
                        PlayerGestureUiState.Phase.STEP_SEEK ->
                            undoRecorder.onStepSeekTick(currentPositionMs, effect.deltaMs)

                        PlayerGestureUiState.Phase.ACCUMULATING ->
                            undoRecorder.onAccumulationSeek(currentPositionMs)

                        else -> Unit
                    }
                    actions.seekByGesture(
                        resolveGestureSeekTarget(currentPositionMs, durationMs, effect.deltaMs),
                        effect.deltaMs,
                    )
                }

                PlayerGestureEffect.StepSeekEnter -> {
                    undoRecorder.onStepSeekEnter(player.currentPosition)
                    stepSeekPlayback.onStepSeekEnter()
                    if (stepSeekPlayback.isResumePending) ui.pauseOptimistic()
                }

                PlayerGestureEffect.StepSeekExit -> {
                    undoRecorder.onStepSeekExit(player.currentPosition)?.let(latestOnSeekUndoOffer)
                    val resumePlayback = stepSeekPlayback.isResumePending
                    stepSeekPlayback.onStepSeekExit()
                    if (resumePlayback) ui.playOptimistic()
                }

                is PlayerGestureEffect.TemporarySpeedEnter -> {
                    guideState.onSpeedEnter(settingsRepository)
                    ui.applyLongPressHolding(true)
                    ui.noteInteraction()
                    applyGestureSpeed(player, effect.speed, settingsRepository)
                }

                is PlayerGestureEffect.TemporarySpeedChange ->
                    applyGestureSpeed(player, effect.speed, settingsRepository)

                PlayerGestureEffect.TemporarySpeedExit,
                PlayerGestureEffect.TemporarySpeedCancel,
                PlayerGestureEffect.LockedSpeedReleased,
                -> {
                    restoreGestureSpeed(player, ui, itemUi, layerState, settingsRepository)
                    guideState.hide()
                }

                is PlayerGestureEffect.TemporarySpeedLocked -> {
                    applyGestureSpeed(player, effect.speed, settingsRepository)
                    ui.applyLongPressHolding(false)
                    guideState.hide()
                }

                PlayerGestureEffect.DragSeekStart -> {
                    val startPositionMs = player.currentPosition.coerceAtLeast(0L)
                    undoRecorder.onDragSeekStart(startPositionMs)
                    ui.beginHorizontalSeek(startPositionMs)
                    actions.touchControls()
                }

                is PlayerGestureEffect.DragSeekMove -> {
                    val widthPx = layerState.viewportWidthPx
                    if (widthPx > 0f) {
                        val dxFraction = effect.totalDxPx / widthPx
                        handleDragSeekMove(
                            logicalDxFraction = if (isRtl) -dxFraction else dxFraction,
                            ui = ui,
                        )
                    }
                }

                PlayerGestureEffect.DragSeekCommit -> {
                    val target = if (ui.durationMs > 0L) {
                        ui.dragSeekPositionMs.coerceIn(0L, ui.durationMs).also(player::seekTo)
                    } else {
                        null
                    }
                    undoRecorder.onDragSeekCommit(target)?.let(latestOnSeekUndoOffer)
                    ui.endHorizontalSeek(target)
                    actions.touchControls()
                }

                PlayerGestureEffect.DragSeekCancel -> {
                    undoRecorder.onDragSeekCancel()
                    ui.cancelSeekDrag()
                    actions.touchControls()
                }

                is PlayerGestureEffect.VerticalAdjustStart -> handleVerticalAdjustStart(
                    target = effect.target,
                    ui = ui,
                    actions = actions,
                    resources = resources,
                )

                is PlayerGestureEffect.VerticalAdjustMove -> handleVerticalAdjustMove(
                    totalDyPx = effect.totalDyPx,
                    ui = ui,
                    actions = actions,
                    resources = resources,
                    layerState = layerState,
                )

                PlayerGestureEffect.VerticalAdjustEnd -> handleVerticalAdjustFinish(
                    cancel = false,
                    ui = ui,
                    actions = actions,
                    settingsRepository = settingsRepository,
                )

                PlayerGestureEffect.VerticalAdjustCancel -> handleVerticalAdjustFinish(
                    cancel = true,
                    ui = ui,
                    actions = actions,
                    settingsRepository = settingsRepository,
                )

                PlayerGestureEffect.HapticTick -> performGestureHaptic(HapticTier.TAP)

                PlayerGestureEffect.HapticPress -> performGestureHaptic(HapticTier.TAP)

                PlayerGestureEffect.HapticSelect -> performGestureHaptic(HapticTier.SELECT)
            }
        },
    )
}

private fun applyGestureSpeed(
    player: Player,
    speed: Float,
    settingsRepository: AppSettingsRepository,
) {
    player.playbackParameters = PlaybackSpeedPolicy.playbackParameters(
        speed = speed,
        preservePitch = settingsRepository.settings.value.speedPreservePitch,
    )
}

private fun restoreGestureSpeed(
    player: Player,
    ui: PlayerScreenState,
    itemUi: PlayerItemState,
    layerState: PlayerGestureLayerState,
    settingsRepository: AppSettingsRepository,
) {
    ui.applyLongPressHolding(false)
    ui.noteInteraction()
    val restoreSpeed = layerState.state.value.lockedSpeed ?: itemUi.speed
    applyGestureSpeed(player, restoreSpeed, settingsRepository)
}

private fun handleDragSeekMove(
    logicalDxFraction: Float,
    ui: PlayerScreenState,
) {
    if (!PlayerGesturePolicy.shouldSeekHorizontally(enabled = true, deltaX = logicalDxFraction)) return
    val target = PlayerControlMath.seekTargetMs(
        startPositionMs = ui.horizontalDragStartPositionMs,
        durationMs = ui.durationMs,
        dxFraction = logicalDxFraction,
    )
    ui.updateDragSeekPosition(target)
}

private fun handleVerticalAdjustStart(
    target: VerticalAdjustTarget,
    ui: PlayerScreenState,
    actions: PlayerScreenActions,
    resources: Resources,
) {
    when (target) {
        VerticalAdjustTarget.BRIGHTNESS -> {
            ui.beginBrightnessAdjust()
            actions.showHud(
                PlayerHud(
                    icon = AppIcons.WbSunny,
                    text = formatBrightnessPercent(ui.brightnessValue),
                    levelFraction = ui.brightnessValue,
                ),
            )
        }

        VerticalAdjustTarget.VOLUME -> {
            ui.beginVolumeAdjust()
            val muted = ui.volumeLevel <= 0f
            actions.showHud(
                PlayerHud(
                    icon = if (muted) AppIcons.VolumeX else AppIcons.VolumeUp,
                    text = if (muted) {
                        resources.getString(R.string.player_hud_muted)
                    } else {
                        resources.getString(
                            R.string.player_hud_volume,
                            VolumeGainPolicy.percentLabel(ui.volumeLevel),
                        )
                    },
                    levelFraction = ui.volumeLevel / VolumeGainPolicy.MAX_LEVEL,
                ),
            )
        }
    }
    actions.touchControls()
}

private fun handleVerticalAdjustMove(
    totalDyPx: Float,
    ui: PlayerScreenState,
    actions: PlayerScreenActions,
    resources: Resources,
    layerState: PlayerGestureLayerState,
) {
    val heightPx = layerState.viewportHeightPx
    if (heightPx <= 0f) return
    val dyFraction = totalDyPx / heightPx
    when (ui.verticalMode) {
        VerticalMode.BRIGHTNESS -> {
            val newValue = PlayerControlMath.adjustBrightness(ui.verticalStartBrightness, dyFraction)
            ui.applyBrightnessValue(newValue)
            actions.applyBrightness(newValue)
            actions.showHud(
                PlayerHud(
                    icon = AppIcons.WbSunny,
                    text = formatBrightnessPercent(newValue),
                    levelFraction = newValue,
                ),
            )
        }

        VerticalMode.VOLUME -> {
            val newLevel = VolumeGainPolicy.adjustByDrag(ui.verticalStartVolumeLevel, dyFraction)
            actions.applyVolumeLevel(newLevel)
            val muted = newLevel <= 0f
            actions.showHud(
                PlayerHud(
                    icon = if (muted) AppIcons.VolumeX else AppIcons.VolumeUp,
                    text = if (muted) {
                        resources.getString(R.string.player_hud_muted)
                    } else {
                        resources.getString(
                            R.string.player_hud_volume,
                            VolumeGainPolicy.percentLabel(newLevel),
                        )
                    },
                    levelFraction = newLevel / VolumeGainPolicy.MAX_LEVEL,
                ),
            )
        }

        VerticalMode.NONE -> Unit
    }
}

private fun handleVerticalAdjustFinish(
    cancel: Boolean,
    ui: PlayerScreenState,
    actions: PlayerScreenActions,
    settingsRepository: AppSettingsRepository,
) {
    val mode = ui.finishVerticalAdjust()
    if (cancel) {
        when (mode) {
            VerticalMode.BRIGHTNESS -> {
                val startBrightness = ui.verticalStartBrightness
                ui.applyBrightnessValue(startBrightness)
                actions.applyBrightness(startBrightness)
            }

            VerticalMode.VOLUME -> actions.applyVolumeLevel(ui.verticalStartVolumeLevel)
            VerticalMode.NONE -> Unit
        }
    } else {
        if (mode == VerticalMode.VOLUME) {
            settingsRepository.setAppVolumeLevel(ui.volumeLevel)
        }
        if (mode == VerticalMode.BRIGHTNESS) {
            actions.onBrightnessCommit(ui.brightnessValue)
        }
    }
    actions.touchControls()
}
