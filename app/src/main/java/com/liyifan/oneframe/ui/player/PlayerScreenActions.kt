/*
[INPUT]: 依赖 android.app.Activity/PictureInPictureParams、android.content.Context、android.content.pm.PackageManager、android.os.SystemClock、android.util.Rational；依赖 Compose HapticFeedback/HapticFeedbackType 与图标；依赖 Media3 Player；依赖 data.AppSettingsRepository、domain（AbRepeatError、FrameStepPolicy、IncognitoPolicy、PipAspectPolicy、PlaybackEndAction、PlaybackQueuePolicy、PlaybackSpeedPolicy、RepeatMode、SleepTimerOption、SpeedScopePolicy、VolumeGainPolicy）、playback.PlaybackEngine、ui.formatPlaybackTime、ui.components（appWindowSize、isTelevisionUi）、R.string.player_* 资源、kotlinx.coroutines（CoroutineScope、Dispatchers、launch、withContext）与同包 PlayerViewModel、PlayerScreenState、PlayerItemState、PlayerSleepTimerCoordinator、PlayerExternalSubtitleController、PlayerLyricsController、PlayerHud、PlayerResizeModes、PlayerEqualizerActions、PlayerAbLoopActions、PlayerSleepTimerActions、PlayerAutoAdvanceController、PlayerBrightnessStorage、PlayerTrackPreferenceStorage、TrackFingerprint、PlayerTrackUiState、abRepeatEndLoopTargetMs、canApplyPlayerOrientation
[OUTPUT]: 导出 PlayerScreenActions（含 onEqualizerBandPreview、onEqualizerBandChange、persistBrightness/onBrightnessCommit、disableIncognito、onTrackSelectionFailed、currentPlaybackSpeed 等）、AB_LOOP_SEEK_THROTTLE_MS（250ms）、abRepeatErrorMessage(context, error) 与 internal resolveActualPlaybackSpeed(actualSpeed, fallbackSpeed)
[POS]: ui/player 的播放页动作集合。PlayerScreen 以稳定键 remember 构造并注入 scope、亮度/轨道偏好存储与轨道状态 provider；seekTo 展示的快退/快进 HUD 标记 mirrorInRtl 供 RTL 镜像图标方向（与步进按钮及横滑 HUD 一致），seekByGesture 为手势位移专用入口只跳转不触发旧 HUD，undoGestureSeek 为手势进度撤销入口回到手势前进度且不弹旧 HUD；全屏方向切换中仅进入全屏经 canApplyPlayerOrientation 判定紧凑手机、TV、多窗口与 PiP 并弹不可用 HUD，退出全屏（回到竖屏）不依赖允许进入判定恒可执行；后台自动连播准备媒体后记录已处理 playRequestId，同一媒体重播/单曲循环经 shouldClearPlaybackForNextItem 判定跳过清理外挂字幕与轨道覆盖，切换到不同媒体仍清理；会话方向覆盖经 onSessionOrientationChange 写回 ViewModel 且 TV 不切换方向；中心播放对 UI 结束态或播放器 STATE_ENDED 统一经 replayCurrent 重新准备从 0 播放；replayCurrent 与 retryCurrent 请求新 playRequestId 前先 applyEnded(false) 并清除 endedBySleepTimer，结束遮罩不残留；睡眠定时改用 PlayerSleepTimerCoordinator；倍速写入统一经 PlaybackSpeedPolicy.playbackParameters 并按设置仓库 speedPreservePitch 决定是否保持音高，onSpeedPreservePitchChange 切换后以经 resolveActualPlaybackSpeed 解析的播放器实际倍速重放参数（锁定与临时倍速期间不改实际倍速），currentPlaybackSpeed 供设置面板当前倍速显示与实际一致；applySpeed 手动改速前经 bindLockedSpeedRelease 登记的入口解除手势锁定倍速，改速统一经 SpeedScopePolicy.resolveManualSpeedUpdate 裁决并在全局记住档立即持久化 rememberedSpeed（预览与提交均生效；临时与锁定倍速不经本策略）；无痕/触觉实时读取设置仓库；切歌写入轨道指纹、切字幕写入指纹或关闭标志；失败切换经 onTrackSelectionFailed 提示；播放结束先由 abRepeatEndLoopTargetMs 判定 A-B 回环回 A（定时播完除外），否则委托 PlayerAutoAdvanceController，showEndedState 在定时播完停止时保留定时停止 HUD；画面比例经 selectResize 按模式下标直接选择并拒绝音频/越界请求（cycleResize 保留循环切换）；togglePlayPause 单次触觉并同步 isPlaying/playWhenReady；亮度变更/手势提交经 PlayerBrightnessWriteCoordinator 以持久化代际合并串行写入并丢弃过期在途写入，跟随系统以代际清除并异步读系统亮度防旧值覆盖；音量变更 HUD 归零时显示静音文案与 AppIcons.VolumeX；disableIncognito 关闭无痕并提示；弹层单源 activeSheet，底部倍速按钮与播放设置里的当前倍速入口只打开倍速专属面板，播放设置里的音轨与字幕入口只打开音轨字幕弹层（从设置面板进入时先关旧再开新），顶部设置按钮打开播放设置面板；锁定浮层经 lockControls 默认收起为角落闭锁图标，toggleLockUnlockOverlay 切换展开/收起，仅 unlockControls 真正解除锁定。 后台自动连播经 engine.prepareAndPlay 准备下一条媒体并标记播放会话来源为队列连播。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import android.util.Rational
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.media3.common.Player
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.AppSettingsRepository
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.AbRepeatError
import com.liyifan.oneframe.domain.AppSettings
import com.liyifan.oneframe.domain.EqualizerPreset
import com.liyifan.oneframe.domain.FrameStepPolicy
import com.liyifan.oneframe.domain.IncognitoPolicy
import com.liyifan.oneframe.domain.PipAspectPolicy
import com.liyifan.oneframe.domain.PlaybackSessionSource
import com.liyifan.oneframe.domain.PlaybackSpeedPolicy
import com.liyifan.oneframe.domain.RepeatMode
import com.liyifan.oneframe.domain.SleepTimerOption
import com.liyifan.oneframe.domain.SpeedScopePolicy
import com.liyifan.oneframe.domain.VolumeGainPolicy
import com.liyifan.oneframe.playback.PlaybackEngine
import com.liyifan.oneframe.ui.components.appWindowSize
import com.liyifan.oneframe.ui.components.isTelevisionUi
import com.liyifan.oneframe.ui.formatPlaybackTime
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

internal const val AB_LOOP_SEEK_THROTTLE_MS: Long = 250L
private const val TAG = "PlayerScreenActions"

internal fun abRepeatErrorMessage(context: Context, error: AbRepeatError?): String = when (error) {
    AbRepeatError.NO_A_POINT -> context.getString(R.string.player_ab_error_no_a)
    AbRepeatError.INVALID_POSITION -> context.getString(R.string.player_ab_error_invalid_position)
    AbRepeatError.EXCEEDS_DURATION ->
        context.getString(R.string.player_ab_error_position_exceeds_duration)
    AbRepeatError.TOO_CLOSE_TO_A -> context.getString(R.string.player_ab_error_too_close_to_a)
    null -> context.getString(R.string.player_ab_error_unknown)
}

/** 以播放器实际倍速为准（含手势锁定与临时倍速），实际值非法时回退条目倍速。 */
internal fun resolveActualPlaybackSpeed(actualSpeed: Float, fallbackSpeed: Float): Float = actualSpeed.takeIf { it.isFinite() && it > 0f } ?: fallbackSpeed

internal class PlayerScreenActions(
    private val context: Context,
    private val activity: Activity?,
    private val engine: PlaybackEngine,
    private val player: Player,
    private val viewModel: PlayerViewModel,
    private val settingsRepository: AppSettingsRepository,
    private val haptic: HapticFeedback,
    private val itemUri: String,
    private val ui: PlayerScreenState,
    private val itemUi: PlayerItemState,
    private val sleepTimer: PlayerSleepTimerCoordinator,
    private val subtitleState: PlayerExternalSubtitleController,
    private val lyricsState: PlayerLyricsController,
    private val persistProgress: (Long, Long) -> Unit,
    private val isVideo: Boolean,
    private val isInPip: Boolean,
    private val scope: CoroutineScope,
    private val brightnessStorage: PlayerBrightnessStorage? = null,
    private val trackPreferenceStore: PlayerTrackPreferenceStorage? = null,
    private val trackUiStateProvider: () -> PlayerTrackUiState = { PlayerTrackUiState() },
    val onBack: () -> Unit,
    val onOpenDirectory: (folderId: Long, path: String) -> Unit,
    private val onSessionOrientationChange: (Int) -> Unit = {},
) {
    private var brightnessRequestGeneration = 0
    private val brightnessWriter = PlayerBrightnessWriteCoordinator(
        storage = brightnessStorage,
        onFailure = { error -> AppLog.w(TAG, "保存播放亮度失败", error) },
    )
    private var lockedSpeedRelease: (() -> Unit)? = null
    val touchControls: () -> Unit = { ui.noteInteraction() }

    /** 手势层登记锁定倍速释放入口：用户在播放设置里手动改速前先解除锁定，避免胶囊倍率与实际播放不一致。 */
    fun bindLockedSpeedRelease(release: () -> Unit) {
        lockedSpeedRelease = release
    }

    private fun closeAllSheets() {
        ui.closeAllSheets()
    }

    /**
     * 关闭弹层后恢复控制层可见并重置自动隐藏计时：防止子面板关闭瞬间控制层已隐藏，
     * 返回后只剩视频画面（甚至 SurfaceView 失帧时呈全黑）而无任何可操作入口。
     */
    private fun finishSheetDismiss() {
        if (!ui.isControlsLocked) ui.showControls()
        touchControls()
    }

    private fun restoreLongPressSpeedIfNeeded() {
        if (ui.longPressHolding) {
            ui.applyLongPressHolding(false)
            player.playbackParameters = PlaybackSpeedPolicy.playbackParameters(
                speed = itemUi.speed,
                preservePitch = settingsRepository.settings.value.speedPreservePitch,
            )
        }
    }

    /**
     * 横竖屏放大切换：竖屏时锁定横屏，横屏时切回竖屏，不受系统自动旋转设置影响，离开播放页恢复原方向；TV 无操作。
     * 退出全屏（回到竖屏）不依赖「是否允许进入全屏」的窗口判定，任何窗口状态下都可执行。
     */
    fun toggleFullscreenOrientation(isLandscape: Boolean) {
        val television = isTelevisionUi(context)
        if (television) return
        if (!isLandscape) {
            val windowSize = activity?.appWindowSize() ?: context.appWindowSize()
            val orientationAllowed = canApplyPlayerOrientation(
                widthDp = windowSize.widthDp,
                heightDp = windowSize.heightDp,
                isTv = television,
                isInMultiWindow = activity?.isInMultiWindowMode == true,
                isInPip = isInPip,
            )
            if (!orientationAllowed) {
                showHud(
                    PlayerHud(
                        icon = AppIcons.Fullscreen,
                        text = context.getString(R.string.player_hud_fullscreen_unavailable),
                    ),
                )
                touchControls()
                return
            }
        }
        val requestedOrientation = resolveFullscreenOrientationRequest(isLandscape)
        onSessionOrientationChange(requestedOrientation)
        activity?.requestedOrientation = requestedOrientation
        showHud(
            PlayerHud(
                icon = if (isLandscape) AppIcons.ExitFullscreen else AppIcons.Fullscreen,
                text = context.getString(
                    if (isLandscape) R.string.player_hud_portrait else R.string.player_hud_landscape,
                ),
            ),
        )
        touchControls()
        closeSettingsSheet()
    }

    fun lockControls() {
        if (ui.isControlsLocked) return
        ui.lockControls()
        restoreLongPressSpeedIfNeeded()
        closeAllSheets()
        when (ui.finishVerticalAdjust()) {
            VerticalMode.BRIGHTNESS -> {
                val startBrightness = ui.verticalStartBrightness
                ui.applyBrightnessValue(startBrightness)
                applyBrightness(startBrightness)
            }

            VerticalMode.VOLUME -> applyVolumeLevel(ui.verticalStartVolumeLevel)
            VerticalMode.NONE -> Unit
        }
        ui.stopSeekDrag()
        ui.hideControls()
        ui.showHud(PlayerHud(AppIcons.Lock, context.getString(R.string.player_hud_locked)))
    }

    fun unlockControls() {
        if (!ui.isControlsLocked) return
        ui.unlockControls()
        ui.clearHud()
        ui.showControls()
        ui.noteInteraction()
    }

    val toggleControlsLock: () -> Unit = {
        if (ui.isControlsLocked) unlockControls() else lockControls()
    }

    val showLockUnlockOverlay: () -> Unit = {
        if (ui.isControlsLocked) {
            ui.showLockOverlay()
        }
    }

    val hideLockUnlockOverlay: () -> Unit = {
        ui.hideLockOverlay()
    }

    val toggleLockUnlockOverlay: () -> Unit = {
        if (ui.isControlsLocked) {
            if (ui.lockOverlayVisible) ui.hideLockOverlay() else ui.showLockOverlay()
        }
    }

    val showHud: (PlayerHud) -> Unit = showHud@{ newHud ->
        if (ui.isControlsLocked) return@showHud
        ui.showHud(newHud)
    }

    val applyBrightness: (Float) -> Unit = { value ->
        applyWindowBrightness(activity, value)
    }

    val applyVolumeLevel: (Float) -> Unit = { level ->
        val clamped = VolumeGainPolicy.clampLevel(level)
        ui.applyVolumeLevel(clamped)
        engine.applyVolumeLevel(clamped)
    }

    val applySpeed: (Float) -> Unit = { newSpeed ->
        lockedSpeedRelease?.invoke()
        val liveSettings = settingsRepository.settings.value
        val update = SpeedScopePolicy.resolveManualSpeedUpdate(
            scope = liveSettings.speedScope,
            requestedSpeed = newSpeed,
        )
        itemUi.applySpeed(update.appliedSpeed)
        if (!ui.longPressHolding) {
            player.playbackParameters = PlaybackSpeedPolicy.playbackParameters(
                speed = update.appliedSpeed,
                preservePitch = liveSettings.speedPreservePitch,
            )
        }
        update.rememberedSpeed?.let(settingsRepository::setRememberedSpeed)
    }

    val onSpeedPreservePitchChange: (Boolean) -> Unit = { enabled ->
        settingsRepository.setSpeedPreservePitch(enabled)
        if (!ui.longPressHolding) {
            val currentSpeed = resolveActualPlaybackSpeed(
                actualSpeed = player.playbackParameters.speed,
                fallbackSpeed = itemUi.speed,
            )
            player.playbackParameters = PlaybackSpeedPolicy.playbackParameters(
                speed = currentSpeed,
                preservePitch = settingsRepository.settings.value.speedPreservePitch,
            )
        }
    }

    /** 设置面板当前倍速读取播放器实际倍速，锁定倍速期间显示值与实际转速一致。 */
    fun currentPlaybackSpeed(): Float = resolveActualPlaybackSpeed(
        actualSpeed = player.playbackParameters.speed,
        fallbackSpeed = itemUi.speed,
    )

    private fun supportsPictureInPicture(): Boolean = context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    val enterPip: () -> Unit = enterPip@{
        if (isVideo && !isInPip) {
            if (isTelevisionUi(context) || !supportsPictureInPicture()) return@enterPip
            val entered = runCatching {
                val videoWidth = player.videoSize.width
                val videoHeight = player.videoSize.height
                val ratio = PipAspectPolicy.computeAspectRatio(videoWidth, videoHeight)
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(ratio.width, ratio.height))
                    .build()
                activity?.enterPictureInPictureMode(params) ?: false
            }.getOrDefault(false)
            if (!entered) {
                showHud(
                    PlayerHud(
                        AppIcons.PictureInPictureAlt,
                        context.getString(R.string.player_hud_pip_failed),
                    ),
                )
            }
        }
    }

    private fun applySeekTarget(targetMs: Long): Long? {
        val safeDuration = ui.durationMs.coerceAtLeast(0L)
        if (safeDuration <= 0L) return null
        val target = targetMs.coerceIn(0L, safeDuration)
        player.seekTo(target)
        ui.setCurrentPosition(target)
        return target
    }

    val seekTo: (Long, Long) -> Unit = { targetMs, deltaForHud ->
        val target = applySeekTarget(targetMs)
        if (target != null) {
            val label = when {
                deltaForHud > 0L ->
                    context.getString(R.string.player_forward_seconds, (deltaForHud / 1000).toInt())
                deltaForHud < 0L ->
                    context.getString(R.string.player_rewind_seconds, (-deltaForHud / 1000).toInt())
                else -> formatPlaybackTime(target)
            }
            showHud(
                PlayerHud(
                    icon = if (deltaForHud < 0L) AppIcons.FastRewind else AppIcons.FastForward,
                    text = label,
                    mirrorInRtl = true,
                ),
            )
        }
        touchControls()
    }

    /** 手势位移专用入口：执行跳转但不触发旧快退/快进 HUD，反馈由手势累计位移 HUD 承担。 */
    val seekByGesture: (Long, Long) -> Unit = { targetMs, _ ->
        applySeekTarget(targetMs)
        touchControls()
    }

    /** 手势进度撤销入口：回到手势前进度，不弹旧快退/快进 HUD；时长未知时只保证不早于 0。 */
    val undoGestureSeek: (Long) -> Unit = { targetMs ->
        val durationMs = player.duration.takeIf { it > 0L } ?: ui.durationMs
        val target = if (durationMs > 0L) {
            targetMs.coerceIn(0L, durationMs)
        } else {
            targetMs.coerceAtLeast(0L)
        }
        player.seekTo(target)
        ui.setCurrentPosition(target)
        touchControls()
    }

    val stepFrame: (Int) -> Unit = stepFrame@{ direction ->
        if (!isVideo || direction == 0) return@stepFrame
        if (player.playWhenReady || player.isPlaying) {
            player.pause()
            ui.pauseOptimistic()
        }
        val durationMs = player.duration.takeIf { it > 0L } ?: ui.durationMs
        ui.setDurationIfKnown(durationMs)
        val target = FrameStepPolicy.stepTargetMs(
            currentPositionMs = player.currentPosition,
            durationMs = durationMs,
            direction = direction,
            frameRate = resolveVideoFrameRate(player),
        )
        player.seekTo(target)
        ui.setCurrentPosition(target)
        val isForward = direction > 0
        showHud(
            PlayerHud(
                icon = if (isForward) {
                    AppIcons.ArrowForward
                } else {
                    AppIcons.ArrowBack
                },
                text = context.getString(
                    if (isForward) {
                        R.string.player_hud_frame_next_format
                    } else {
                        R.string.player_hud_frame_previous_format
                    },
                    formatPlaybackTime(target),
                ),
            ),
        )
        touchControls()
    }

    val replayCurrent: () -> Unit = {
        ui.applyEnded(false)
        ui.applyEndedBySleepTimer(false)
        viewModel.replayCurrent(
            IncognitoPolicy.shouldPersistProgress(settingsRepository.settings.value.incognitoPlayback),
        )
    }

    val retryCurrent: () -> Unit = {
        ui.applyEnded(false)
        ui.applyEndedBySleepTimer(false)
        viewModel.retryCurrent()
    }

    val togglePlayPause: () -> Unit = {
        performPlayerHaptic(
            haptic,
            settingsRepository.settings.value.hapticsEnabled,
            HapticFeedbackType.TextHandleMove,
        )
        if (ui.isEnded || player.playbackState == Player.STATE_ENDED) {
            replayCurrent()
            ui.playOptimistic()
        } else {
            if (player.playWhenReady) {
                player.pause()
                ui.pauseOptimistic()
            } else {
                player.play()
                ui.playOptimistic()
            }
        }
        touchControls()
    }

    private fun unlockForUserMediaChange() {
        if (ui.isControlsLocked) unlockControls()
    }

    val goPrevious: () -> Unit = {
        unlockForUserMediaChange()
        persistProgress(player.currentPosition, player.duration)
        viewModel.playPrevious()
    }

    val goNext: () -> Unit = {
        unlockForUserMediaChange()
        persistProgress(player.currentPosition, player.duration)
        viewModel.playNext()
    }

    private val sleepTimerActions = PlayerSleepTimerActions(
        context = context,
        sleepTimer = sleepTimer,
        ui = ui,
        showHud = showHud,
        touchControls = touchControls,
    )

    val selectSleepTimer: (SleepTimerOption?) -> Unit = sleepTimerActions.selectSleepTimer

    val selectCustomSleepTimer: (Int) -> Unit = sleepTimerActions.selectCustomSleepTimer

    private val abLoopActions = PlayerAbLoopActions(
        context = context,
        ui = ui,
        itemUi = itemUi,
        showHud = showHud,
        touchControls = touchControls,
    )

    val setAbPointA: () -> Unit = abLoopActions.setAbPointA

    val setAbPointB: () -> Unit = abLoopActions.setAbPointB

    val clearAbRepeat: () -> Unit = abLoopActions.clearAbRepeat

    private fun showEndedState() {
        ui.applyEnded(true)
        ui.markBackgroundPreparedEnded()
        ui.showControls()
        if (shouldHideHudOnPlaybackEnded(ui.endedBySleepTimer)) {
            ui.hideHud()
        }
        ui.noteInteraction()
    }

    private val autoAdvanceController = PlayerAutoAdvanceController(
        currentState = { viewModel.uiState.value },
        currentSettings = { settingsRepository.settings.value },
        persistEndedProgress = { persistProgress(player.duration, player.duration) },
        playIndex = viewModel::playIndex,
        replayCurrent = { persist -> viewModel.replayCurrent(persist) },
        prepareItem = ::prepareItemForBackgroundAutoAdvance,
        showEnded = ::showEndedState,
    )

    /**
     * 立即把下一条媒体交给引擎准备播放，不依赖界面重组：
     * 息屏或退到后台时界面收集与 LaunchedEffect 暂停，仍可无缝自动连播。
     */
    private fun prepareItemForBackgroundAutoAdvance(
        item: MediaItemEntity,
        startPositionMs: Long,
        playRequestId: Int,
        liveSettings: AppSettings,
    ) {
        val nextSpeed = SpeedScopePolicy.speedForNewMedia(
            liveSettings.speedScope,
            liveSettings.rememberedSpeed,
        )
        val currentMedia = player.currentMediaItem
        if (shouldClearPlaybackForNextItem(
                itemId = item.id,
                itemUri = item.uri,
                engineMediaId = currentMedia?.mediaId,
                engineMediaUri = currentMedia?.localConfiguration?.uri?.toString(),
            )
        ) {
            engine.clearExternalSubtitleForNextItem()
            resetTrackSelection(player)
        }
        applyTrackLanguagePreferences(
            player = player,
            preferredAudioLanguage = liveSettings.preferredAudioLanguage,
            preferredSubtitleLanguage = liveSettings.preferredSubtitleLanguage,
        )
        engine.prepareAndPlay(
            uri = item.uri,
            startPositionMs = startPositionMs.coerceAtLeast(0L),
            speed = PlaybackSpeedPolicy.effectiveSpeed(nextSpeed, false),
            title = item.title,
            displayTitle = item.title,
            mediaId = item.id,
            sessionSource = PlaybackSessionSource.QUEUE_NEXT,
        )
        viewModel.markPlayRequestHandled(playRequestId)
        ui.markBackgroundPrepared(item.id, playRequestId)
    }

    fun handlePlaybackEnded() {
        val liveSettings = settingsRepository.settings.value
        val abState = itemUi.abRepeatState
        val loopTarget = abRepeatEndLoopTargetMs(
            abRepeatEnabled = liveSettings.abRepeatEnabled,
            aMs = abState.aMs,
            bMs = abState.bMs,
            endedBySleepTimer = ui.endedBySleepTimer,
        )
        if (loopTarget != null) {
            player.seekTo(loopTarget)
            player.play()
            ui.setCurrentPosition(loopTarget)
            ui.applyEnded(false)
            ui.playOptimistic()
            itemUi.recordAbLoopSeek(SystemClock.elapsedRealtime())
            if (!itemUi.abLoopHintShown) {
                itemUi.markAbLoopHintShown()
                showHud(
                    PlayerHud(
                        AppIcons.Repeat,
                        context.getString(R.string.player_hud_ab_loop),
                    ),
                )
            }
            touchControls()
            return
        }
        autoAdvanceController.onPlaybackEnded(ui.endedBySleepTimer)
    }

    /** 底部倍速按钮与播放设置里的当前倍速入口只打开倍速专属面板；从设置面板进入时先关旧再开新。 */
    val openSpeedSheet: () -> Unit = openSpeed@{
        if (ui.isControlsLocked) return@openSpeed
        if (ui.activeSheet == PlayerSheet.SETTINGS) {
            ui.switchSheetAfterCurrentCloses(PlayerSheet.SPEED)
        } else {
            ui.openSheet(PlayerSheet.SPEED)
        }
        touchControls()
    }

    val openVolumeSheet: () -> Unit = openVolume@{
        if (ui.isControlsLocked) return@openVolume
        ui.applyEqualizerSupported(runCatching { engine.ensureEqualizer() }.getOrDefault(false))
        ui.applyEqualizerEnabled(engine.isEqualizerEnabled())
        ui.applyEqualizerPreset(engine.currentEqualizerPreset())
        ui.applyEqualizerValues(engine.currentEqualizerBandValues())
        ui.openSheet(PlayerSheet.VOLUME)
        touchControls()
    }

    val openTimerSheet: () -> Unit = openTimer@{
        if (ui.isControlsLocked) return@openTimer
        ui.openSheet(PlayerSheet.TIMER)
        touchControls()
    }

    /** 播放设置面板内的音轨与字幕入口：先关旧设置弹层再打开音轨字幕弹层。 */
    val openTracksSheet: () -> Unit = openTracks@{
        if (ui.isControlsLocked) return@openTracks
        if (ui.activeSheet == PlayerSheet.SETTINGS) {
            ui.switchSheetAfterCurrentCloses(PlayerSheet.TRACKS)
        } else {
            ui.openSheet(PlayerSheet.TRACKS)
        }
        touchControls()
    }

    val openQueueSheet: () -> Unit = openQueue@{
        if (ui.isControlsLocked) return@openQueue
        ui.openSheet(PlayerSheet.QUEUE)
        touchControls()
    }

    val selectResize: (Int) -> Unit = selectResize@{ index ->
        if (!shouldShowPlayerResizeSetting(isVideo)) return@selectResize
        if (index !in PlayerResizeModes.indices) return@selectResize
        val newIndex = ui.selectResizeIndex(index, PlayerResizeModes.size)
        showHud(
            PlayerHud(
                icon = AppIcons.AspectRatio,
                text = context.getString(
                    R.string.player_hud_resize,
                    context.getString(PlayerResizeModes[newIndex].second),
                ),
            ),
        )
        touchControls()
    }

    val cycleResize: () -> Unit = cycleResize@{
        if (!shouldShowPlayerResizeSetting(isVideo)) return@cycleResize
        val newIndex = ui.advanceResizeIndex(PlayerResizeModes.size)
        showHud(
            PlayerHud(
                icon = AppIcons.AspectRatio,
                text = context.getString(
                    R.string.player_hud_resize,
                    context.getString(PlayerResizeModes[newIndex].second),
                ),
            ),
        )
        touchControls()
    }

    val closeVolumeSheet: () -> Unit = {
        settingsRepository.setAppVolumeLevel(ui.volumeLevel)
        ui.closeSheet(PlayerSheet.VOLUME)
        finishSheetDismiss()
    }

    val closeTracksSheet: () -> Unit = {
        ui.closeSheet(PlayerSheet.TRACKS)
        finishSheetDismiss()
    }

    val closeTimerSheet: () -> Unit = {
        ui.closeSheet(PlayerSheet.TIMER)
        finishSheetDismiss()
    }

    val closeQueueSheet: () -> Unit = {
        ui.closeSheet(PlayerSheet.QUEUE)
        finishSheetDismiss()
    }

    val openSettingsSheet: () -> Unit = openSettings@{
        if (ui.isControlsLocked) return@openSettings
        ui.openSheet(PlayerSheet.SETTINGS)
        touchControls()
    }

    val closeSettingsSheet: () -> Unit = {
        ui.closeSheet(PlayerSheet.SETTINGS)
        finishSheetDismiss()
    }

    val closeSpeedSheet: () -> Unit = {
        ui.closeSheet(PlayerSheet.SPEED)
        finishSheetDismiss()
    }

    val onSpeedPreview: (Float) -> Unit = { option -> applySpeed(option) }

    val onSpeedCommit: (Float) -> Unit = { option ->
        applySpeed(option)
        showHud(
            PlayerHud(
                icon = AppIcons.Speed,
                text = context.getString(
                    R.string.player_hud_speed,
                    PlaybackSpeedPolicy.format(option),
                ),
            ),
        )
        touchControls()
    }

    val onVolumeLevelChange: (Float) -> Unit = { level ->
        applyVolumeLevel(level)
        val muted = level <= 0f
        showHud(
            PlayerHud(
                icon = if (muted) AppIcons.VolumeX else AppIcons.VolumeUp,
                text = if (muted) {
                    context.getString(R.string.player_hud_muted)
                } else {
                    context.getString(
                        R.string.player_hud_volume,
                        VolumeGainPolicy.percentLabel(level),
                    )
                },
                levelFraction = level / VolumeGainPolicy.MAX_LEVEL,
            ),
        )
    }

    val onVolumeCommit: (Float) -> Unit = { level ->
        settingsRepository.setAppVolumeLevel(level)
    }

    private val equalizerActions = PlayerEqualizerActions(
        context = context,
        engine = engine,
        settingsRepository = settingsRepository,
        ui = ui,
        showHud = showHud,
        touchControls = touchControls,
    )

    val onEqualizerEnabledChange: (Boolean) -> Unit = equalizerActions.onEqualizerEnabledChange

    val onEqualizerPresetSelect: (EqualizerPreset) -> Unit = equalizerActions.onEqualizerPresetSelect

    val onEqualizerBandPreview: (Int, Int) -> Unit = equalizerActions.onEqualizerBandPreview

    val onEqualizerBandChange: (Int, Int) -> Unit = equalizerActions.onEqualizerBandChange

    val onAudioSelect: (String) -> Unit = { id ->
        val fingerprint = trackUiStateProvider().audioDescriptors
            .firstOrNull { it.id == id }
            ?.let { descriptor -> TrackFingerprint.from(descriptor) }
        itemUi.applyManualTrackOverride(true)
        selectAudioChoice(player, id)
        if (fingerprint != null) {
            scope.launch(Dispatchers.IO) {
                runCatching {
                    trackPreferenceStore?.update(itemUri) { current ->
                        current.copy(audio = fingerprint)
                    }
                }
            }
        }
    }

    val onSubtitleSelect: (String?) -> Unit = { id ->
        val isSubtitlesOff = id == null
        val fingerprint = id?.let { trackId ->
            trackUiStateProvider().subtitleDescriptors
                .firstOrNull { it.id == trackId }
                ?.let { descriptor -> TrackFingerprint.from(descriptor) }
        }
        itemUi.applyManualTrackOverride(true)
        selectSubtitleChoice(player, id)
        if (isSubtitlesOff || fingerprint != null) {
            scope.launch(Dispatchers.IO) {
                runCatching {
                    trackPreferenceStore?.update(itemUri) { current ->
                        if (isSubtitlesOff) {
                            current.copy(subtitlesOff = true, subtitle = null)
                        } else {
                            current.copy(subtitlesOff = false, subtitle = fingerprint)
                        }
                    }
                }
            }
        }
    }

    val onTrackSelectionFailed: (Boolean) -> Unit = { isSubtitle ->
        showHud(
            PlayerHud(
                icon = if (isSubtitle) AppIcons.Subtitles else AppIcons.MusicNote,
                text = context.getString(
                    if (isSubtitle) {
                        R.string.player_track_subtitle_switch_failed
                    } else {
                        R.string.player_track_audio_switch_failed
                    },
                ),
            ),
        )
    }

    val disableIncognito: () -> Unit = {
        settingsRepository.setIncognitoPlayback(false)
        showHud(
            PlayerHud(
                AppIcons.VisibilityOff,
                context.getString(R.string.player_hud_incognito_off),
            ),
        )
        touchControls()
    }

    val onRemoveExternalSubtitle: () -> Unit = {
        subtitleState.remove(itemUri)
        touchControls()
    }

    val onRemoveLyrics: () -> Unit = {
        lyricsState.remove(itemUri)
        touchControls()
    }

    val onBrightnessChange: (Float) -> Unit = { value ->
        brightnessRequestGeneration++
        val stepped = ((value.coerceIn(0.01f, 1f) * 100f).roundToInt() / 100f)
            .coerceIn(0.01f, 1f)
        ui.applyBrightnessValue(stepped)
        applyBrightness(stepped)
        val task = brightnessWriter.enqueueSave(stepped)
        scope.launch(Dispatchers.IO) {
            brightnessWriter.execute(task)
        }
    }

    val onBrightnessCommit: (Float) -> Unit = { value ->
        brightnessRequestGeneration++
        val task = brightnessWriter.enqueueSave(value)
        scope.launch(Dispatchers.IO) {
            brightnessWriter.execute(task)
        }
    }

    val onFollowSystemBrightness: () -> Unit = {
        val requestGeneration = ++brightnessRequestGeneration
        applyWindowBrightness(activity, -1f)
        val clearTask = brightnessWriter.enqueueClear()
        scope.launch {
            withContext(Dispatchers.IO) {
                brightnessWriter.execute(clearTask)
            }
            val resolved = withContext(Dispatchers.IO) { resolveSystemBrightness(context) }
            if (requestGeneration == brightnessRequestGeneration) {
                ui.applyBrightnessValue(resolved)
            }
        }
    }

    val onSelectQueueIndex: (Int) -> Unit = { index ->
        if (index != viewModel.uiState.value.currentIndex) {
            unlockForUserMediaChange()
            persistProgress(player.currentPosition, player.duration)
            viewModel.playIndex(index)
        }
    }

    val onRepeatModeChange: (RepeatMode) -> Unit = { mode ->
        viewModel.setRepeatMode(mode)
        touchControls()
    }
}
