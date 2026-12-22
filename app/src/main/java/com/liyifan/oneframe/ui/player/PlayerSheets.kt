/*
[INPUT]: 依赖 Compose Material3 BottomSheetDefaults/ModalBottomSheet/SheetState、foundation（focusGroup、layout.Box/fillMaxWidth/imePadding）、runtime（Composable、LaunchedEffect、getValue、mutableStateOf、remember、setValue、withFrameNanos）、ui.focus（FocusDirection、LocalFocusManager）、ui.theme（appColors 与 controlBorder）、ui.components.appSheetWindowInsets、ui.notice.AppNoticeHost、domain（EqualizerPreset、InteractionTiming、RepeatMode、SleepTimerOption、TrackChoice）、data.MediaItemEntity、util.AppLog、同包各弹层内容组件与 kotlinx.coroutines.delay
[OUTPUT]: 导出 internal PlayerBottomSheetHost 与六个按弹层拆分的独立宿主（PlayerVolumeSheetHost、PlayerTimerSheetHost、PlayerTracksSheetHost、PlayerQueueSheetHost、PlayerSettingsSheetHost、PlayerSpeedSheetHost）；音轨弹层宿主在内容组合时订阅授权目录状态流
[POS]: ui/player 弹层层级的宿主集合。PlayerBottomSheetHost 统一 surface 底、extraLarge 圆角、controlBorder 拖拽条（与首页网络媒体及标签弹层一致）与 appSheetWindowInsets，内容包裹 focusGroup 与 imePadding，并在同一弹层内容 Box 内以 matchParentSize 叠放默认参数的 AppNoticeHost()（controller 取 LocalAppNoticeController.current、undoOfferSource 取 UndoOfferSource.None，撤销来源只由根部唯一宿主消费；根宿主投出的 AppNotice 含撤销动作经控制器同时出现在两个窗口，弹层窗口那份可见可点且 TV/键盘可聚焦），显式关闭先以 sheetState.hide() 播放动画再移出组合，仅在 TV/键盘输入下打开后聚焦首个可操作控件（触屏不请求焦点，失败按 InteractionTiming.SheetInitialFocusRetryDelayMs 重试一次并记录日志）；五个独立宿主只接收本弹层数据 provider 与回调；音轨弹层宿主额外透传外挂字幕编码/偏移、切换失败回调与目录授权自动匹配回调，provider 仅在渲染期间读取；倍速拥有只负责调速的 PlayerSpeedSheetHost 独立弹层；亮度内联在 PlayerSettingsSheetHost 的播放设置面板中。
||||||| f3a63b7d
[OUTPUT]: 导出 internal PlayerBottomSheetHost 与五个按弹层拆分的独立宿主（PlayerVolumeSheetHost、PlayerTimerSheetHost、PlayerTracksSheetHost、PlayerQueueSheetHost、PlayerSettingsSheetHost）；音轨弹层宿主在内容组合时订阅授权目录状态流
[POS]: ui/player 弹层层级的宿主集合。PlayerBottomSheetHost 统一 surface 底、extraLarge 圆角、controlBorder 拖拽条（与首页网络媒体及标签弹层一致）与 appSheetWindowInsets，内容包裹 focusGroup 与 imePadding，并在同一弹层内容 Box 内以 matchParentSize 叠放默认参数的 AppNoticeHost()（controller 取 LocalAppNoticeController.current、undoOfferSource 取 UndoOfferSource.None，撤销来源只由根部唯一宿主消费；根宿主投出的 AppNotice 含撤销动作经控制器同时出现在两个窗口，弹层窗口那份可见可点且 TV/键盘可聚焦），显式关闭先以 sheetState.hide() 播放动画再移出组合，仅在 TV/键盘输入下打开后聚焦首个可操作控件（触屏不请求焦点，失败按 InteractionTiming.SheetInitialFocusRetryDelayMs 重试一次并记录日志）；五个独立宿主只接收本弹层数据 provider 与回调；音轨弹层宿主额外透传外挂字幕编码/偏移、切换失败回调与目录授权自动匹配回调，provider 仅在渲染期间读取；倍速与亮度不再拥有独立弹层，播放速度与亮度内联在 PlayerSettingsSheetHost 的播放设置面板中。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.EqualizerPreset
import com.liyifan.oneframe.domain.InteractionTiming
import com.liyifan.oneframe.domain.RepeatMode
import com.liyifan.oneframe.domain.SleepTimerOption
import com.liyifan.oneframe.domain.TrackChoice
import com.liyifan.oneframe.ui.components.appSheetWindowInsets
import com.liyifan.oneframe.ui.components.rememberTelevisionOrKeyboardInput
import com.liyifan.oneframe.ui.notice.AppNoticeHost
import com.liyifan.oneframe.ui.theme.appColors
import com.liyifan.oneframe.ui.theme.controlBorder
import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private const val TAG = "PlayerSheets"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerBottomSheetHost(
    visible: Boolean,
    sheetState: SheetState,
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit,
) {
    var rendered by remember { mutableStateOf(false) }
    LaunchedEffect(visible) {
        if (visible) {
            rendered = true
        } else if (rendered) {
            runCatching { sheetState.hide() }
            rendered = false
        }
    }
    if (!rendered) return
    val sheetShape = MaterialTheme.shapes.extraLarge
    val dragHandle: @Composable () -> Unit = {
        BottomSheetDefaults.DragHandle(color = appColors.controlBorder)
    }
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = appColors.surface,
        shape = sheetShape,
        dragHandle = dragHandle,
        contentWindowInsets = { appSheetWindowInsets() },
    ) {
        val focusManager = LocalFocusManager.current
        val keyboardOrTelevisionInput = rememberTelevisionOrKeyboardInput()
        LaunchedEffect(visible, rendered, keyboardOrTelevisionInput) {
            if (!visible || !keyboardOrTelevisionInput) return@LaunchedEffect
            withFrameNanos { }
            var focused = runCatching {
                focusManager.moveFocus(FocusDirection.Next)
            }.getOrDefault(false)
            if (!focused) {
                delay(InteractionTiming.SheetInitialFocusRetryDelayMs)
                focused = runCatching {
                    focusManager.moveFocus(FocusDirection.Next)
                }.getOrDefault(false)
            }
            if (!focused) {
                AppLog.w(TAG, "弹层初始焦点定位失败，未找到可聚焦节点")
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .focusGroup()
                .imePadding(),
        ) {
            content()
            // 弹层窗口同样挂载全局提示宿主：默认 UndoOfferSource.None，撤销来源只由根部唯一宿主消费。
            Box(modifier = Modifier.matchParentSize()) {
                AppNoticeHost()
            }
        }
    }
}

@Composable
internal fun PlayerVolumeSheetHost(
    visible: Boolean,
    sheetState: SheetState,
    volumeLevel: () -> Float,
    equalizerSupported: () -> Boolean,
    equalizerEnabled: () -> Boolean,
    equalizerPreset: () -> EqualizerPreset,
    equalizerBandValues: () -> List<Int>?,
    onVolumeLevelChange: (Float) -> Unit,
    onVolumeCommit: (Float) -> Unit,
    onEqualizerEnabledChange: (Boolean) -> Unit,
    onEqualizerPresetSelect: (EqualizerPreset) -> Unit,
    onEqualizerBandPreview: (Int, Int) -> Unit,
    onEqualizerBandCommit: (Int, Int) -> Unit,
    onVolumeClose: () -> Unit,
) {
    PlayerBottomSheetHost(visible, sheetState, onVolumeClose) {
        VolumeSheetContent(
            level = volumeLevel(),
            onLevelChange = onVolumeLevelChange,
            onCommit = onVolumeCommit,
            onDismiss = onVolumeClose,
            equalizerSupported = equalizerSupported(),
            equalizerEnabled = equalizerEnabled(),
            onEqualizerEnabledChange = onEqualizerEnabledChange,
            selectedPreset = equalizerPreset(),
            onPresetSelect = onEqualizerPresetSelect,
            bandValues = equalizerBandValues(),
            onBandChange = onEqualizerBandPreview,
            onBandChangeFinished = onEqualizerBandCommit,
        )
    }
}

@Composable
internal fun PlayerTimerSheetHost(
    visible: Boolean,
    sheetState: SheetState,
    activeTimerOption: () -> SleepTimerOption?,
    activeCustomMinutes: () -> Int?,
    onTimerSelect: (SleepTimerOption?) -> Unit,
    onSelectCustom: (Int) -> Unit,
    onTimerDismiss: () -> Unit,
) {
    PlayerBottomSheetHost(visible, sheetState, onTimerDismiss) {
        SleepTimerSheetContent(
            activeOption = activeTimerOption(),
            onSelect = onTimerSelect,
            activeCustomMinutes = activeCustomMinutes(),
            onSelectCustom = onSelectCustom,
        )
    }
}

@Composable
internal fun PlayerTracksSheetHost(
    visible: Boolean,
    sheetState: SheetState,
    audioChoices: () -> List<TrackChoice>,
    subtitleChoices: () -> List<TrackChoice>,
    externalSubtitleLabel: () -> String?,
    lyricsLabel: () -> String?,
    onAudioSelect: (String) -> Unit,
    onSubtitleSelect: (String?) -> Unit,
    onPickSubtitleFile: () -> Unit,
    onRemoveExternalSubtitle: () -> Unit,
    onPickLyricsFile: () -> Unit,
    onRemoveLyrics: () -> Unit,
    onTracksDismiss: () -> Unit,
    subtitleEncoding: () -> SubtitleEncodingOption = { SubtitleEncodingOption.AUTO },
    subtitleOffsetMs: () -> Long = { 0L },
    onSubtitleEncodingChange: (SubtitleEncodingOption) -> Unit = {},
    onSubtitleOffsetChange: (Long) -> Unit = {},
    onTrackSelectionFailed: ((Boolean) -> Unit)? = null,
    onAuthorizeSubtitleDirectory: (() -> Unit)? = null,
    onAuthorizeLyricsDirectory: (() -> Unit)? = null,
    subtitleAutoMatchDirectory: StateFlow<AutoMatchDirectoryState> = MutableStateFlow(AutoMatchDirectoryState()),
    lyricsAutoMatchDirectory: StateFlow<AutoMatchDirectoryState> = MutableStateFlow(AutoMatchDirectoryState()),
    onRemoveAuthorizedTree: (String) -> Unit = {},
) {
    PlayerBottomSheetHost(visible, sheetState, onTracksDismiss) {
        // 授权目录状态只在弹层内容组合时订阅，隐藏时不产生重组。
        val subtitleAutoMatch by subtitleAutoMatchDirectory.collectAsStateWithLifecycle()
        val lyricsAutoMatch by lyricsAutoMatchDirectory.collectAsStateWithLifecycle()
        TrackSelectionSheetContent(
            audioChoices = audioChoices(),
            subtitleChoices = subtitleChoices(),
            onAudioSelect = onAudioSelect,
            onSubtitleSelect = onSubtitleSelect,
            onClose = onTracksDismiss,
            externalSubtitleLabel = externalSubtitleLabel(),
            onPickSubtitleFile = onPickSubtitleFile,
            onRemoveExternalSubtitle = onRemoveExternalSubtitle,
            lyricsLabel = lyricsLabel(),
            onPickLyricsFile = onPickLyricsFile,
            onRemoveLyrics = onRemoveLyrics,
            subtitleEncoding = subtitleEncoding(),
            subtitleOffsetMs = subtitleOffsetMs(),
            onSubtitleEncodingChange = onSubtitleEncodingChange,
            onSubtitleOffsetChange = onSubtitleOffsetChange,
            onTrackSelectionFailed = onTrackSelectionFailed,
            onAuthorizeSubtitleDirectory = onAuthorizeSubtitleDirectory,
            onAuthorizeLyricsDirectory = onAuthorizeLyricsDirectory,
            subtitleAutoMatchDirectory = subtitleAutoMatch,
            lyricsAutoMatchDirectory = lyricsAutoMatch,
            onRemoveAuthorizedTree = onRemoveAuthorizedTree,
        )
    }
}

@Composable
internal fun PlayerQueueSheetHost(
    visible: Boolean,
    sheetState: SheetState,
    queueItems: () -> List<MediaItemEntity>,
    currentMediaId: Long,
    repeatMode: () -> RepeatMode,
    shuffleEnabled: () -> Boolean,
    canUndoRemove: () -> Boolean,
    undoRemoveTitle: () -> String?,
    onRepeatModeChange: (RepeatMode) -> Unit,
    onShuffleToggle: () -> Unit,
    onQueueDismiss: () -> Unit,
    onSelectQueueIndex: (Int) -> Unit,
    onRemoveQueueIndex: (Int) -> Unit,
    onMoveQueueIndex: (Int, Int) -> Unit = { _, _ -> },
    onUndoRemove: () -> Unit,
) {
    PlayerBottomSheetHost(visible, sheetState, onQueueDismiss) {
        QueueSheetContent(
            items = queueItems(),
            currentMediaId = currentMediaId,
            repeatMode = repeatMode(),
            onRepeatModeChange = onRepeatModeChange,
            shuffleEnabled = shuffleEnabled(),
            onShuffleToggle = onShuffleToggle,
            onSelectIndex = { index ->
                onQueueDismiss()
                onSelectQueueIndex(index)
            },
            onRemoveIndex = onRemoveQueueIndex,
            onMoveIndex = onMoveQueueIndex,
            canUndoRemove = canUndoRemove(),
            undoRemoveTitle = undoRemoveTitle(),
            onUndoRemove = onUndoRemove,
            onClose = onQueueDismiss,
        )
    }
}

@Composable
internal fun PlayerSettingsSheetHost(
    visible: Boolean,
    sheetState: SheetState,
    onSettingsDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    PlayerBottomSheetHost(visible, sheetState, onSettingsDismiss, content)
}

@Composable
internal fun PlayerSpeedSheetHost(
    visible: Boolean,
    sheetState: SheetState,
    state: PlayerSpeedSheetState,
) {
    PlayerBottomSheetHost(visible, sheetState, state.onSpeedDismiss) {
        PlayerSpeedSheetContent(
            currentSpeed = state.currentSpeed(),
            onSpeedPreview = state.onSpeedPreview,
            onSpeedCommit = state.onSpeedCommit,
        )
    }
}
