/*
[INPUT]: 依赖 android.content.res.Resources、Compose runtime.MutableFloatState、Media3 Player、domain.VolumeGainPolicy、ui.theme.AppIcons、R.string.player_* 与同包 PlayerKeyboardShortcut、adjustKeyboardVolume、adjustKeyboardBrightness、formatBrightnessPercent、resolveMuteToggleVolume、PlayerHud、PlayerScreenState、PlayerScreenActions
[OUTPUT]: 导出 internal performPlayerKeyboardShortcut 函数
[POS]: ui/player 的键盘快捷键动作执行层：把解析好的 PlayerKeyboardShortcut 映射为播放控制、音量/亮度调整与 HUD 反馈（含静音 VolumeX 与触控反馈），由 PlayerScreenLayout 组合。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.content.res.Resources
import androidx.compose.runtime.MutableFloatState
import androidx.media3.common.Player
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.VolumeGainPolicy
import com.liyifan.oneframe.ui.theme.AppIcons

internal fun performPlayerKeyboardShortcut(
    shortcut: PlayerKeyboardShortcut,
    ui: PlayerScreenState,
    actions: PlayerScreenActions,
    player: Player,
    resources: Resources,
    rewindStepMs: Long,
    forwardStepMs: Long,
    isLandscape: Boolean,
    mutedHudLabel: String,
    lastNonZeroVolume: MutableFloatState,
) {
    when (shortcut) {
        PlayerKeyboardShortcut.TOGGLE_PLAY_PAUSE -> {
            actions.togglePlayPause()
            val isPlayingNow = ui.playWhenReady
            actions.showHud(
                PlayerHud(
                    icon = if (isPlayingNow) AppIcons.PlayArrow else AppIcons.Pause,
                    text = resources.getString(
                        if (isPlayingNow) {
                            R.string.player_hud_playing
                        } else {
                            R.string.player_hud_paused
                        },
                    ),
                ),
            )
            actions.touchControls()
        }
        PlayerKeyboardShortcut.SEEK_BACKWARD -> {
            actions.seekTo(player.currentPosition - rewindStepMs, -rewindStepMs)
            actions.touchControls()
        }
        PlayerKeyboardShortcut.SEEK_FORWARD -> {
            actions.seekTo(player.currentPosition + forwardStepMs, forwardStepMs)
            actions.touchControls()
        }
        PlayerKeyboardShortcut.VOLUME_UP,
        PlayerKeyboardShortcut.VOLUME_DOWN,
        -> {
            val current = ui.volumeLevel
            if (current > 0f) lastNonZeroVolume.floatValue = current
            val target = adjustKeyboardVolume(
                currentLevel = current,
                increase = shortcut == PlayerKeyboardShortcut.VOLUME_UP,
            )
            actions.onVolumeLevelChange(target)
            actions.onVolumeCommit(target)
            val muted = target <= 0f
            actions.showHud(
                PlayerHud(
                    icon = if (muted) AppIcons.VolumeX else AppIcons.VolumeUp,
                    text = if (muted) {
                        mutedHudLabel
                    } else {
                        resources.getString(
                            R.string.player_hud_volume,
                            VolumeGainPolicy.percentLabel(target),
                        )
                    },
                    levelFraction = target / VolumeGainPolicy.MAX_LEVEL,
                ),
            )
            actions.touchControls()
        }
        PlayerKeyboardShortcut.BRIGHTNESS_UP,
        PlayerKeyboardShortcut.BRIGHTNESS_DOWN,
        -> {
            val target = adjustKeyboardBrightness(
                currentBrightness = ui.brightnessValue,
                increase = shortcut == PlayerKeyboardShortcut.BRIGHTNESS_UP,
            )
            actions.onBrightnessChange(target)
            actions.showHud(
                PlayerHud(
                    icon = AppIcons.WbSunny,
                    text = formatBrightnessPercent(target),
                    levelFraction = target,
                ),
            )
            actions.touchControls()
        }
        PlayerKeyboardShortcut.TOGGLE_FULLSCREEN -> {
            actions.toggleFullscreenOrientation(isLandscape)
        }
        PlayerKeyboardShortcut.TOGGLE_MUTE -> {
            val current = ui.volumeLevel
            if (current > 0f) lastNonZeroVolume.floatValue = current
            val target = resolveMuteToggleVolume(
                currentLevel = current,
                lastNonZeroLevel = lastNonZeroVolume.floatValue,
            )
            actions.onVolumeLevelChange(target)
            actions.onVolumeCommit(target)
            val muted = target <= 0f
            actions.showHud(
                PlayerHud(
                    icon = if (muted) AppIcons.VolumeX else AppIcons.VolumeUp,
                    text = if (muted) {
                        mutedHudLabel
                    } else {
                        resources.getString(
                            R.string.player_hud_volume,
                            VolumeGainPolicy.percentLabel(target),
                        )
                    },
                    levelFraction = target / VolumeGainPolicy.MAX_LEVEL,
                ),
            )
            actions.touchControls()
        }
    }
}
