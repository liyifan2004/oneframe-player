/*
[INPUT]: 依赖 Compose runtime（Composable/getValue/remember/mutableFloatStateOf/rememberUpdatedState/setValue）、ui.input.key（Key/KeyEventType/isAltPressed/isCtrlPressed/isMetaPressed/isShiftPressed/key/onPreviewKeyEvent/type）、ui.platform.LocalResources、ui.res.stringResource、ui.unit.LayoutDirection、Media3 Player、R.string.player_hud_muted、domain.VolumeGainPolicy 与同包 PlayerKeyboardShortcut/resolvePlayerKeyboardShortcut/shouldPreemptControlReveal/shouldHandlePlayerKeyboardShortcut/isControlRevealKey/hiddenControlsSeekDeltaMs/performPlayerKeyboardShortcut/PlayerUiState/PlayerScreenState/PlayerScreenActions
[OUTPUT]: 导出 internal rememberPlayerScreenKeyEventModifier 组合函数
[POS]: ui/player 的播放页键盘与媒体键事件层：构造根节点 onPreviewKeyEvent modifier，路由远程媒体键、隐藏控制层方向键快进快退、硬件键盘快捷键抢占与唤出分支及确认键播放暂停，并持有非零音量记忆供静音切换复用，由 PlayerScreenLayout 组合到根布局。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.media3.common.Player
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.VolumeGainPolicy

@Composable
internal fun rememberPlayerScreenKeyEventModifier(
    canRevealControlsByKey: Boolean,
    keyboardOrTelevisionInput: Boolean,
    isInPip: Boolean,
    modalVisible: Boolean,
    televisionUi: Boolean,
    ui: PlayerScreenState,
    state: PlayerUiState,
    actions: PlayerScreenActions,
    player: Player,
    rewindStepMs: Long,
    forwardStepMs: Long,
    isLandscape: Boolean,
    isVideo: Boolean,
    layoutDirection: LayoutDirection,
    isRootFocused: () -> Boolean,
    onShowControlsByKey: () -> Unit,
): Modifier {
    val canHandlePlayerKeyboardShortcuts = keyboardOrTelevisionInput && canRevealControlsByKey
    val canHandleRemoteMediaKeys = !ui.isControlsLocked &&
        ui.playbackErrorCategory == null &&
        !isInPip
    val resources = LocalResources.current
    val mutedHudLabel = stringResource(R.string.player_hud_muted)
    val lastNonZeroVolume = remember { mutableFloatStateOf(VolumeGainPolicy.DEFAULT_LEVEL) }
    val currentOnShowControlsByKey by rememberUpdatedState(onShowControlsByKey)
    val revealControlsWithFocus: () -> Unit = {
        currentOnShowControlsByKey()
    }
    val handlePlayerKeyboardShortcut: (PlayerKeyboardShortcut) -> Unit = { shortcut ->
        performPlayerKeyboardShortcut(
            shortcut = shortcut,
            ui = ui,
            actions = actions,
            player = player,
            resources = resources,
            rewindStepMs = rewindStepMs,
            forwardStepMs = forwardStepMs,
            isLandscape = isLandscape,
            mutedHudLabel = mutedHudLabel,
            lastNonZeroVolume = lastNonZeroVolume,
        )
    }
    return Modifier.onPreviewKeyEvent { event ->
        val rootHasFocus = isRootFocused()
        val keyboardShortcut = if (
            event.type == KeyEventType.KeyDown &&
            canHandlePlayerKeyboardShortcuts &&
            !modalVisible
        ) {
            resolvePlayerKeyboardShortcut(
                key = event.key,
                isShiftPressed = event.isShiftPressed,
                isCtrlPressed = event.isCtrlPressed,
                isAltPressed = event.isAltPressed,
                isMetaPressed = event.isMetaPressed,
            )
        } else {
            null
        }
        when {
            canHandleRemoteMediaKeys &&
                event.type == KeyEventType.KeyDown &&
                event.key.isRemoteMediaKey() -> {
                when (event.key) {
                    Key.MediaPlayPause -> {
                        actions.togglePlayPause()
                        onShowControlsByKey()
                    }
                    Key.MediaPlay -> {
                        if (ui.isEnded ||
                            player.playbackState == Player.STATE_ENDED ||
                            !player.playWhenReady
                        ) {
                            actions.togglePlayPause()
                        }
                        onShowControlsByKey()
                    }
                    Key.MediaPause -> {
                        if (player.playWhenReady) actions.togglePlayPause()
                        onShowControlsByKey()
                    }
                    Key.MediaNext -> {
                        if (state.hasNext) actions.goNext()
                        onShowControlsByKey()
                    }
                    Key.MediaPrevious -> {
                        if (state.hasPrevious) actions.goPrevious()
                        onShowControlsByKey()
                    }
                    Key.MediaFastForward -> {
                        actions.seekTo(player.currentPosition + forwardStepMs, forwardStepMs)
                        onShowControlsByKey()
                    }
                    Key.MediaRewind -> {
                        actions.seekTo(player.currentPosition - rewindStepMs, -rewindStepMs)
                        onShowControlsByKey()
                    }
                    Key.Info, Key.Menu -> {
                        if (ui.controlsVisible) {
                            actions.openSettingsSheet()
                        } else {
                            onShowControlsByKey()
                        }
                    }
                    else -> Unit
                }
                true
            }
            canHandleRemoteMediaKeys &&
                event.type == KeyEventType.KeyUp &&
                event.key.isRemoteMediaKey() -> true
            event.type == KeyEventType.KeyDown &&
                canRevealControlsByKey &&
                !ui.controlsVisible &&
                (event.key == Key.DirectionLeft || event.key == Key.DirectionRight) -> {
                val delta = hiddenControlsSeekDeltaMs(
                    isDirectionLeft = event.key == Key.DirectionLeft,
                    isRtl = layoutDirection == LayoutDirection.Rtl,
                    rewindStepMs = rewindStepMs,
                    forwardStepMs = forwardStepMs,
                ) ?: 0L
                actions.seekTo(player.currentPosition + delta, delta)
                revealControlsWithFocus()
                true
            }
            event.type == KeyEventType.KeyDown &&
                canHandlePlayerKeyboardShortcuts &&
                !modalVisible &&
                !televisionUi &&
                !ui.controlsVisible &&
                keyboardShortcut != null &&
                shouldPreemptControlReveal(
                    shortcut = keyboardShortcut,
                    key = event.key,
                    controlsVisible = ui.controlsVisible,
                    isTelevision = televisionUi,
                ) &&
                shouldHandlePlayerKeyboardShortcut(
                    shortcut = keyboardShortcut,
                    rootHasFocus = rootHasFocus,
                    controlsVisible = ui.controlsVisible,
                    isVideo = isVideo,
                ) -> {
                handlePlayerKeyboardShortcut(keyboardShortcut)
                true
            }
            event.type == KeyEventType.KeyDown &&
                canRevealControlsByKey &&
                !ui.controlsVisible &&
                isControlRevealKey(event.key) -> {
                revealControlsWithFocus()
                true
            }
            event.type == KeyEventType.KeyDown &&
                canRevealControlsByKey &&
                ui.controlsVisible &&
                rootHasFocus &&
                event.key.isConfirmKey() -> {
                actions.togglePlayPause()
                actions.touchControls()
                true
            }
            event.type == KeyEventType.KeyDown &&
                canHandlePlayerKeyboardShortcuts &&
                !modalVisible &&
                keyboardShortcut != null &&
                shouldHandlePlayerKeyboardShortcut(
                    shortcut = keyboardShortcut,
                    rootHasFocus = rootHasFocus,
                    controlsVisible = ui.controlsVisible,
                    isVideo = isVideo,
                ) -> {
                handlePlayerKeyboardShortcut(keyboardShortcut)
                true
            }
            else -> false
        }
    }
}

private fun Key.isRemoteMediaKey(): Boolean = when (this) {
    Key.MediaPlayPause,
    Key.MediaPlay,
    Key.MediaPause,
    Key.MediaNext,
    Key.MediaPrevious,
    Key.MediaFastForward,
    Key.MediaRewind,
    Key.Info,
    Key.Menu,
    -> true

    else -> false
}

private fun Key.isConfirmKey(): Boolean = when (this) {
    Key.DirectionCenter,
    Key.Enter,
    Key.NumPadEnter,
    Key.Spacebar,
    -> true

    else -> false
}
