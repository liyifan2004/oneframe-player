/*
[INPUT]: 依赖 Compose runtime（Composable、Stable）、android.os.Build；依赖 data（MediaItemEntity、AppSettingsRepository）、domain（AppSettings、MediaType、SleepTimerState、SubtitleAutoMatchPolicy.isAuthorizedTreeScanSupported）、ui.settings.LocalAppSettingsRepository；依赖同包 PlayerUiState、PlayerScreenState、PlayerItemState、PlayerSheetStates、PlayerTrackUiState、PlayerExternalSubtitleController、PlayerLyricsController、PlayerScreenActions、PlayerSettingsState、PlayerSettingsCallbacks 与六个独立弹层宿主（含倍速专属面板宿主）
[OUTPUT]: 导出 PlayerSheetsBinding 可组合函数、PlayerSheetsBindingState 与 PlayerSheetsBindingContext 状态组，以及 PlayerSheetsCallbacks 回调对象（合并队列、清空队列、队列空态去媒体库、录制/截图/分享、导航、播放记录入口与偏好回调参数）
[POS]: ui/player 的弹层绑定层。PlayerScreen 将状态与上下文分组传入 PlayerSheetsBinding；只装配音量/均衡器、定时停止、音轨字幕、播放队列、播放设置与倍速专属面板六个宿主，隐藏时零状态订阅；弹层提示宿主由 PlayerSheets.kt 的 PlayerBottomSheetHost 在各自弹层窗口内直接挂载默认参数 AppNoticeHost()，绑定层不再持有或经 CompositionLocal 提供 SnackbarHostState；播放设置宿主把 AppSettings 与设置仓库回调映射为单个播放设置面板（倍速、音轨与字幕入口、画面比例、亮度、常驻进度条开关、手势开关/快退与快进步长/档位、旋转过渡、重置引导、标签/目录/全局设置、A-B 与媒体工具，当前倍速取播放器实际倍速以在锁定倍速期间显示一致），底部倍速按钮与播放设置里的当前倍速入口打开只负责倍速的专属面板，队列宿主透传 onMoveQueueIndex 供拖动排序、onResetQueueOrder 供显式恢复自动排序、onClearQueue 供清空队列确认后仅保留当前条目、onGoToLibrary 供空队列「去媒体库」退出到媒体库，并按 queueOrderIsManual && !shuffleEnabled 显示重置入口；亮度不再有独立弹层。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.liyifan.oneframe.ui.player

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import com.liyifan.oneframe.data.AppSettingsRepository
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.AppSettings
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.SleepTimerState
import com.liyifan.oneframe.domain.SpeedApplyScope
import com.liyifan.oneframe.domain.SubtitleAutoMatchPolicy
import com.liyifan.oneframe.ui.settings.LocalAppSettingsRepository

@Stable
internal class PlayerSheetsCallbacks(
    val shuffleEnabled: Boolean = false,
    val onShuffleToggle: () -> Unit = {},
    val onRemoveQueueIndex: (Int) -> Unit = {},
    val onMoveQueueIndex: (Int, Int) -> Unit = { _, _ -> },
    val onResetQueueOrder: () -> Unit = {},
    val onClearQueue: () -> Unit = {},
    val onUndoQueueRemove: () -> Unit = {},
    val onGoToLibrary: () -> Unit = {},
    val isRecording: Boolean = false,
    val onToggleScreenRecording: (() -> Unit)? = null,
    val isCapturing: Boolean = false,
    val onCaptureFrame: (() -> Unit)? = null,
    val onStepFrame: ((Int) -> Unit)? = null,
    val onSharePlaybackPosition: (() -> Unit)? = null,
    val onShareMediaFile: (() -> Unit)? = null,
    val onOpenMediaExternally: (() -> Unit)? = null,
    val onSpeedScopeChange: (SpeedApplyScope) -> Unit = {},
    val onOpenTags: (() -> Unit)? = null,
    val onOpenDirectory: (() -> Unit)? = null,
    val onOpenGlobalSettings: (() -> Unit)? = null,
    val onOpenPlaybackHistory: (() -> Unit)? = null,
)

@Stable
internal class PlayerSheetsBindingState(
    val item: MediaItemEntity,
    val state: PlayerUiState,
    val ui: PlayerScreenState,
    val itemUi: PlayerItemState,
    val sheetStates: PlayerSheetStates,
)

@Stable
internal class PlayerSleepTimerBinding(
    val state: SleepTimerState,
    val remainingText: State<String?>,
)

@Stable
internal class PlayerSheetsBindingContext(
    val sleepTimer: PlayerSleepTimerBinding,
    val trackUiState: PlayerTrackUiState,
    val subtitleState: PlayerExternalSubtitleController,
    val lyricsState: PlayerLyricsController,
    val settings: AppSettings,
    val actions: PlayerScreenActions,
)

@Composable
internal fun PlayerSheetsBinding(
    binding: PlayerSheetsBindingState,
    context: PlayerSheetsBindingContext,
    callbacks: PlayerSheetsCallbacks = PlayerSheetsCallbacks(),
) {
    PlayerVolumeSheetBinding(binding = binding, context = context)
    PlayerTimerSheetBinding(binding = binding, context = context)
    PlayerTracksSheetBinding(binding = binding, context = context)
    PlayerQueueSheetBinding(binding = binding, context = context, callbacks = callbacks)
    PlayerSettingsSheetBinding(
        binding = binding,
        context = context,
        callbacks = callbacks,
    )
    PlayerSpeedSheetBinding(binding = binding, context = context)
}

@Composable
private fun PlayerVolumeSheetBinding(
    binding: PlayerSheetsBindingState,
    context: PlayerSheetsBindingContext,
) {
    val ui = binding.ui
    val actions = context.actions
    PlayerVolumeSheetHost(
        visible = ui.volumeSheetVisible,
        sheetState = binding.sheetStates.volume,
        volumeLevel = { ui.volumeLevel },
        equalizerSupported = { ui.equalizerSupported },
        equalizerEnabled = { ui.equalizerEnabled },
        equalizerPreset = { ui.equalizerPreset },
        equalizerBandValues = { ui.equalizerValues },
        onVolumeLevelChange = actions.onVolumeLevelChange,
        onVolumeCommit = actions.onVolumeCommit,
        onEqualizerEnabledChange = actions.onEqualizerEnabledChange,
        onEqualizerPresetSelect = actions.onEqualizerPresetSelect,
        onEqualizerBandPreview = actions.onEqualizerBandPreview,
        onEqualizerBandCommit = actions.onEqualizerBandChange,
        onVolumeClose = actions.closeVolumeSheet,
    )
}

@Composable
private fun PlayerTimerSheetBinding(
    binding: PlayerSheetsBindingState,
    context: PlayerSheetsBindingContext,
) {
    val sleepTimer = context.sleepTimer
    val actions = context.actions
    PlayerTimerSheetHost(
        visible = binding.ui.timerSheetVisible,
        sheetState = binding.sheetStates.timer,
        state = {
            SleepTimerSheetState(
                activeOption = sleepTimer.state.option,
                activeCustomMinutes = sleepTimer.state.customMinutes,
                remainingText = sleepTimer.remainingText.value,
            )
        },
        callbacks = PlayerTimerSheetCallbacks(
            onSelectMinutes = actions.selectSleepTimerMinutes,
            onEndOfCurrentChange = actions.setSleepTimerEndOfCurrent,
            onDismiss = actions.closeTimerSheet,
        ),
    )
}

@Composable
private fun PlayerTracksSheetBinding(
    binding: PlayerSheetsBindingState,
    context: PlayerSheetsBindingContext,
) {
    val trackUiState = context.trackUiState
    val subtitleState = context.subtitleState
    val lyricsState = context.lyricsState
    val actions = context.actions
    PlayerTracksSheetHost(
        visible = binding.ui.tracksSheetVisible,
        sheetState = binding.sheetStates.tracks,
        audioChoices = { trackUiState.audioChoices },
        subtitleChoices = { trackUiState.subtitleChoices },
        externalSubtitleLabel = { subtitleState.label },
        lyricsLabel = { lyricsState.label },
        onAudioSelect = actions.onAudioSelect,
        onSubtitleSelect = actions.onSubtitleSelect,
        onPickSubtitleFile = { subtitleState.pickFile() },
        onRemoveExternalSubtitle = actions.onRemoveExternalSubtitle,
        onPickLyricsFile = { lyricsState.pickFile() },
        onRemoveLyrics = actions.onRemoveLyrics,
        onTracksDismiss = actions.closeTracksSheet,
        subtitleEncoding = { subtitleState.encodingOption },
        subtitleOffsetMs = { subtitleState.offsetMs },
        onSubtitleEncodingChange = subtitleState::setEncoding,
        onSubtitleOffsetChange = subtitleState::setOffsetMs,
        onTrackSelectionFailed = actions.onTrackSelectionFailed,
        onAuthorizeSubtitleDirectory = if (
            SubtitleAutoMatchPolicy.isAuthorizedTreeScanSupported(Build.VERSION.SDK_INT)
        ) {
            { subtitleState.authorizeDirectoryForAutoMatch() }
        } else {
            null
        },
        onAuthorizeLyricsDirectory = if (
            SubtitleAutoMatchPolicy.isAuthorizedTreeScanSupported(Build.VERSION.SDK_INT)
        ) {
            { lyricsState.authorizeDirectoryForAutoMatch() }
        } else {
            null
        },
        subtitleAutoMatchDirectory = subtitleState.autoMatchDirectoryState,
        lyricsAutoMatchDirectory = lyricsState.autoMatchDirectoryState,
        onRemoveAuthorizedTree = subtitleState::removeAuthorizedTree,
    )
}

@Composable
private fun PlayerQueueSheetBinding(
    binding: PlayerSheetsBindingState,
    context: PlayerSheetsBindingContext,
    callbacks: PlayerSheetsCallbacks,
) {
    val state = binding.state
    val actions = context.actions
    PlayerQueueSheetHost(
        visible = binding.ui.queueSheetVisible,
        sheetState = binding.sheetStates.queue,
        queueItems = { state.siblings },
        currentMediaId = binding.item.id,
        repeatMode = { state.repeatMode },
        shuffleEnabled = { callbacks.shuffleEnabled },
        canResetQueueOrder = { state.queueOrderIsManual && !state.shuffleEnabled },
        canUndoRemove = { state.undoQueueRemoval != null },
        undoRemoveTitle = { state.undoQueueRemoval?.item?.title },
        onRepeatModeChange = actions.onRepeatModeChange,
        onShuffleToggle = callbacks.onShuffleToggle,
        onQueueDismiss = actions.closeQueueSheet,
        onSelectQueueIndex = actions.onSelectQueueIndex,
        onRemoveQueueIndex = callbacks.onRemoveQueueIndex,
        onMoveQueueIndex = callbacks.onMoveQueueIndex,
        onResetQueueOrder = callbacks.onResetQueueOrder,
        onClearQueue = callbacks.onClearQueue,
        onUndoRemove = callbacks.onUndoQueueRemove,
        onGoToLibrary = callbacks.onGoToLibrary,
    )
}

@Composable
private fun PlayerSpeedSheetBinding(
    binding: PlayerSheetsBindingState,
    context: PlayerSheetsBindingContext,
) {
    val actions = context.actions
    PlayerSpeedSheetHost(
        visible = binding.ui.speedSheetVisible,
        sheetState = binding.sheetStates.speed,
        state = PlayerSpeedSheetState(
            currentSpeed = { actions.currentPlaybackSpeed() },
            onSpeedPreview = actions.onSpeedPreview,
            onSpeedCommit = actions.onSpeedCommit,
            onSpeedDismiss = actions.closeSpeedSheet,
        ),
    )
}

@Composable
private fun PlayerSettingsSheetBinding(
    binding: PlayerSheetsBindingState,
    context: PlayerSheetsBindingContext,
    callbacks: PlayerSheetsCallbacks,
) {
    val item = binding.item
    val ui = binding.ui
    val settingsRepository = LocalAppSettingsRepository.current
    val settingsCallbacks = buildPlayerSettingsCallbacks(
        item = item,
        callbacks = callbacks,
        settingsRepository = settingsRepository,
        actions = context.actions,
    )
    PlayerSettingsSheetHost(
        visible = ui.settingsSheetVisible,
        sheetState = binding.sheetStates.settings,
        onSettingsDismiss = context.actions.closeSettingsSheet,
    ) {
        PlayerSettingsSheetContent(
            state = PlayerSettingsState(
                item = item,
                isVideo = item.mediaType == MediaType.VIDEO,
                currentSpeed = context.actions.currentPlaybackSpeed(),
                brightnessValue = ui.brightnessValue,
                resizeIndex = ui.resizeIndex,
                abRepeatState = binding.itemUi.abRepeatState,
                techInfo = context.trackUiState.techInfo,
                settings = context.settings,
                positionMs = { ui.currentPositionMs },
                durationMs = { ui.durationMs },
            ),
            callbacks = settingsCallbacks,
            onClose = context.actions.closeSettingsSheet,
        )
    }
}

private fun buildPlayerSettingsCallbacks(
    item: MediaItemEntity,
    callbacks: PlayerSheetsCallbacks,
    settingsRepository: AppSettingsRepository,
    actions: PlayerScreenActions,
): PlayerSettingsCallbacks = PlayerSettingsCallbacks(
    onSpeedPreview = actions.onSpeedPreview,
    onSpeedCommit = actions.onSpeedCommit,
    onOpenSpeedSheet = actions.openSpeedSheet,
    onSpeedScopeChange = callbacks.onSpeedScopeChange,
    onPreservePitchChange = actions.onSpeedPreservePitchChange,
    onSelectResize = actions.selectResize,
    onBrightnessChange = actions.onBrightnessChange,
    onFollowSystemBrightness = actions.onFollowSystemBrightness,
    onHorizontalSeekChange = settingsRepository::setGestureHorizontalSeekEnabled,
    onDoubleTapSeekChange = settingsRepository::setGestureDoubleTapSeekEnabled,
    onStepSeekChange = settingsRepository::setGestureStepSeekEnabled,
    onLongPressSpeedEnabledChange = settingsRepository::setGestureLongPressSpeedEnabled,
    onLongPressSpeedChange = settingsRepository::setLongPressSpeed,
    onSeekBackwardStepSelect = settingsRepository::setSeekBackwardStepMs,
    onSeekForwardStepSelect = settingsRepository::setSeekForwardStepMs,
    onPersistentProgressChange = settingsRepository::setPersistentPlayerProgress,
    onTracksClick = actions.openTracksSheet,
    onRotationTransitionSelect = settingsRepository::setRotationTransition,
    onResetGestureGuide = { settingsRepository.resetSpeedGestureGuide() },
    onTagsClick = callbacks.onOpenTags,
    onOpenDirectory = if (!isExternalMediaId(item.id)) callbacks.onOpenDirectory else null,
    onOpenGlobalSettings = callbacks.onOpenGlobalSettings,
    onSetAbA = actions.setAbPointA,
    onSetAbB = actions.setAbPointB,
    onClearAb = actions.clearAbRepeat,
    isRecording = callbacks.isRecording,
    onToggleScreenRecording = callbacks.onToggleScreenRecording,
    isCapturing = callbacks.isCapturing,
    onCaptureFrame = callbacks.onCaptureFrame,
    onStepFrame = callbacks.onStepFrame,
    onSharePlaybackPosition = callbacks.onSharePlaybackPosition,
    onShareMediaFile = callbacks.onShareMediaFile,
    onOpenMediaExternally = callbacks.onOpenMediaExternally,
    onPlaybackHistoryClick = callbacks.onOpenPlaybackHistory,
)
