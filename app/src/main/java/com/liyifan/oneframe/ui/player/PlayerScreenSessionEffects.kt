/*
[INPUT]: 依赖 android.app.Activity、android.content.Context、android.content.pm.ActivityInfo、android.view.accessibility.AccessibilityManager；依赖 Compose（Composable、DisposableEffect、LaunchedEffect、SideEffect、remember）、Media3（Player、VideoSize）、domain（AppSettings、PipAspectPolicy、PlaybackSpeedPolicy、PlayerLockPolicy、PlayerOrientationOption）、playback.PlaybackEngine 与 ui.components（AppWindowSize、isTelevisionUi、rememberAppWindowSize）；依赖同包 canApplyPlayerOrientation、PipModeState、PlayerScreenState、PlayerItemState
[OUTPUT]: 导出 internal 可组合 PlayerOrientationEffects（含会话方向覆盖、还原方向与退出回转参数）、PlayerVideoPipEffects、AccessibilityTouchExplorationEffect、PlayerPipTransitionEffect 与 PlayerEngineEffects
[POS]: ui/player 的播放页会话副作用集合。PlayerOrientationEffects 接收调用方计算的 PlayerOrientationRestore（disposeTarget 离场还原、exitTarget 非空表示退出回转进行中），经 DisposableEffect 在组合应用阶段同步写入方向偏好并以 rememberAppWindowSize 的宽高为 key，使声明 configChanges 后分屏/折叠屏尺寸变化重新判定：exitRestoring 为真（横屏退出前回转）时只写入 restoreOrientation 并跳过设置方向重写，否则经 canApplyPlayerOrientation 统一判定紧凑手机、非 TV、非多窗口且非 PiP 才应用设置方向，显式会话覆盖（进入全屏或退出全屏）优先于窗口判定并不再被重置为 UNSPECIFIED，无会话覆盖且不可应用设置方向时才显式恢复 UNSPECIFIED，会话覆盖随 ViewModel 配置重建保持；PlayerVideoPipEffects 监听 VideoSize 仅更新 PipModeState 宽高比（完整 PiP 参数与动作统一由 MainActivity 刷新），非视频分支清理；AccessibilityTouchExplorationEffect 监听触摸探索；PiP 进出经状态意图方法收起弹层/隐藏控制层/解锁；均衡器恢复与播放中绑定经 PlaybackEngine 挂起接口在 IO 线程执行后经 setter 写入 UI 状态，不阻塞主线程。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import com.liyifan.oneframe.domain.AppSettings
import com.liyifan.oneframe.domain.PipAspectPolicy
import com.liyifan.oneframe.domain.PlaybackSpeedPolicy
import com.liyifan.oneframe.domain.PlayerLockPolicy
import com.liyifan.oneframe.domain.PlayerOrientationOption
import com.liyifan.oneframe.playback.PlaybackEngine
import com.liyifan.oneframe.ui.components.AppWindowSize
import com.liyifan.oneframe.ui.components.isTelevisionUi
import com.liyifan.oneframe.ui.components.rememberAppWindowSize

@Composable
internal fun PlayerOrientationEffects(
    activity: Activity?,
    orientation: PlayerOrientationOption,
    isInPip: Boolean,
    sessionOverride: Int? = null,
    orientationRestore: PlayerOrientationRestore = PlayerOrientationRestore(),
) {
    val windowSize = rememberAppWindowSize()
    val exitRestoring = orientationRestore.exitTarget != null
    DisposableEffect(activity) {
        val disposeTarget = orientationRestore.disposeTarget
        onDispose { restoreOrientationIfPossible(activity, disposeTarget) }
    }
    // 方向偏好、PiP 状态、会话覆盖或窗口尺寸变化时在组合应用阶段重新写入，保证首帧前按偏好排布；退出回转期间跳过设置方向重写。
    DisposableEffect(activity, orientation, isInPip, sessionOverride, windowSize) {
        if (!exitRestoring) {
            applyRequestedOrientation(activity, orientation, isInPip, sessionOverride, windowSize)
        }
        onDispose { }
    }
    // 退出回转期间只写入还原方向，避免窗口尺寸变化时被设置方向再次锁定。
    val exitTarget = orientationRestore.exitTarget
    DisposableEffect(activity, exitTarget) {
        if (exitTarget != null) {
            applyRestoreOrientation(activity, exitTarget)
        }
        onDispose { }
    }
}

private fun applyRestoreOrientation(activity: Activity?, restoreOrientation: Int?) {
    val targetActivity = activity ?: return
    val target = restoreOrientation ?: return
    if (targetActivity.requestedOrientation != target) {
        targetActivity.requestedOrientation = target
    }
}

private fun restoreOrientationIfPossible(activity: Activity?, restoreOrientation: Int?) {
    val targetActivity = activity ?: return
    val target = restoreOrientation ?: return
    if (targetActivity.isFinishing || targetActivity.isDestroyed) return
    targetActivity.requestedOrientation = target
}

private fun applyRequestedOrientation(
    activity: Activity?,
    orientation: PlayerOrientationOption,
    isInPip: Boolean,
    sessionOverride: Int?,
    windowSize: AppWindowSize,
) {
    val targetActivity = activity ?: return
    // 大屏/平板/折叠屏、多窗口、画中画与 TV 交由系统自由排布，仅紧凑手机应用横竖屏偏好。
    val orientationAllowed = canApplyPlayerOrientation(
        widthDp = windowSize.widthDp,
        heightDp = windowSize.heightDp,
        isTv = isTelevisionUi(targetActivity),
        isInMultiWindow = targetActivity.isInMultiWindowMode,
        isInPip = isInPip,
    )
    // 显式会话覆盖（进入全屏或退出全屏）优先于窗口判定：退出全屏能力不得被 UNSPECIFIED 重置吞掉。
    if (sessionOverride != null) {
        if (targetActivity.requestedOrientation != sessionOverride) {
            targetActivity.requestedOrientation = sessionOverride
        }
        return
    }
    if (!orientationAllowed) {
        // 无会话覆盖时切入折叠屏展开/分屏/画中画交还系统自由排布，清除设置方向残留。
        if (targetActivity.requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) {
            targetActivity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        return
    }
    val requested = orientation.toRequestedOrientation()
    if (targetActivity.requestedOrientation != requested) {
        targetActivity.requestedOrientation = requested
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun PlayerVideoPipEffects(
    player: Player,
    itemId: Long,
    isVideo: Boolean,
) {
    if (!isVideo) {
        SideEffect { PipModeState.clearVideoPlayback() }
        return
    }
    DisposableEffect(player, itemId, isVideo) {
        val initialSize = player.videoSize
        PipModeState.setVideoPlayback(
            active = true,
            videoWidth = initialSize.width,
            videoHeight = initialSize.height,
        )
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                val ratio = PipAspectPolicy.computeAspectRatio(videoSize.width, videoSize.height)
                // 仅更新全局状态；MainActivity 订阅 videoAspectRatio 后统一刷新完整 PiP 参数与动作。
                PipModeState.setVideoAspectRatio(ratio)
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            PipModeState.clearVideoPlayback()
        }
    }
}

@Composable
internal fun AccessibilityTouchExplorationEffect(
    context: Context,
    ui: PlayerScreenState,
) {
    val accessibilityManager = remember(context) {
        context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
    } ?: return
    DisposableEffect(accessibilityManager) {
        ui.applyTouchExplorationEnabled(accessibilityManager.isTouchExplorationEnabled)
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { enabled ->
            ui.applyTouchExplorationEnabled(enabled)
        }
        accessibilityManager.addTouchExplorationStateChangeListener(listener)
        onDispose {
            accessibilityManager.removeTouchExplorationStateChangeListener(listener)
        }
    }
}

@Composable
internal fun PlayerPipTransitionEffect(
    isInPip: Boolean,
    player: Player,
    itemUi: PlayerItemState,
    ui: PlayerScreenState,
    speedPreservePitch: Boolean = true,
) {
    LaunchedEffect(isInPip) {
        if (isInPip) {
            ui.applyPipWasActive(true)
            if (PlayerLockPolicy.shouldUnlockOnPipEnter(isInPip)) {
                ui.unlockControls()
            }
            if (ui.longPressHolding) {
                ui.applyLongPressHolding(false)
                player.playbackParameters = PlaybackSpeedPolicy.playbackParameters(
                    speed = itemUi.speed,
                    preservePitch = speedPreservePitch,
                )
            }
            ui.hideControls()
            ui.hideHud()
            ui.closeAllSheets()
            ui.finishVerticalAdjust()
            ui.stopSeekDrag()
        } else if (ui.pipWasActive) {
            ui.applyPipWasActive(false)
            ui.showControls()
            ui.noteInteraction()
        }
    }
}

@Composable
internal fun PlayerEngineEffects(
    engine: PlaybackEngine,
    settings: AppSettings,
    ui: PlayerScreenState,
) {
    LaunchedEffect(engine) {
        engine.applyVolumeLevel(ui.volumeLevel)
    }

    val initialEqualizerEnabled = remember { settings.equalizerEnabled }
    val initialEqualizerPreset = remember { settings.equalizerPreset }
    val initialEqualizerValues = remember { settings.equalizerBandValues }
    LaunchedEffect(engine) {
        val restored = runCatching {
            engine.restoreEqualizerStateAwaiting(
                enabled = initialEqualizerEnabled,
                preset = initialEqualizerPreset,
                bandValues = initialEqualizerValues,
            )
        }.getOrDefault(false)
        ui.applyEqualizerSupported(
            restored || runCatching { engine.isEqualizerAvailable() }.getOrDefault(false),
        )
        ui.applyEqualizerEnabled(engine.isEqualizerEnabled())
        ui.applyEqualizerPreset(engine.currentEqualizerPreset())
        ui.applyEqualizerValues(engine.currentEqualizerBandValues())
    }

    LaunchedEffect(ui.isPlaying) {
        if (ui.isPlaying) {
            val supported = runCatching { engine.ensureEqualizerAwaiting() }.getOrDefault(false)
            if (supported) ui.applyEqualizerSupported(true)
            if (engine.isEqualizerEnabled()) ui.applyEqualizerEnabled(true)
        }
    }
}

private fun PlayerOrientationOption.toRequestedOrientation(): Int = when (this) {
    PlayerOrientationOption.AUTO -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    PlayerOrientationOption.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    PlayerOrientationOption.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
}
