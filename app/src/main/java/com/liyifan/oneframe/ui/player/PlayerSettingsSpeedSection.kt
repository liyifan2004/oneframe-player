/*
[INPUT]: 依赖 Compose runtime（Composable、getValue、mutableFloatStateOf、remember、setValue）、ui.res.stringResource、domain（AppSettings、PlaybackSpeedPolicy、SpeedApplyScope）、ui.components.AppSliderOptions、同包 PlayerSettingsSection、PlayerSettingsDivider、PlayerSettingsSliderRow、PlayerSettingsSegmentedRow、PlayerSettingsSwitchRow 与 R.string 的 player_playback_speed、player_settings_speed_*、player_speed_slider_description、settings_speed_scope_* 资源
[OUTPUT]: 导出 internal 可组合 PlayerSpeedSection（播放设置面板的播放速度分区：当前倍速滑杆、倍速生效范围分段与保持音高开关）
[POS]: ui/player 播放设置面板的首个分区 PlayerSettingsSpeedSection，由 PlayerSettingsSheetContent 调用。倍速生效范围只在播放设置面板出现；滑杆沿用 PlaybackSpeedPolicy 范围与预设吸附，松手提交回调。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppSettings
import com.liyifan.oneframe.domain.PlaybackSpeedPolicy
import com.liyifan.oneframe.domain.SpeedApplyScope
import com.liyifan.oneframe.ui.components.AppSliderOptions

@Composable
internal fun PlayerSpeedSection(
    currentSpeed: Float,
    settings: AppSettings,
    callbacks: PlayerSettingsCallbacks,
) {
    var draftSpeed by remember(currentSpeed) { mutableFloatStateOf(currentSpeed) }
    val sliderDescription = stringResource(R.string.player_speed_slider_description)
    val scopeDescription = stringResource(
        if (settings.speedScope == SpeedApplyScope.CURRENT_MEDIA) {
            R.string.settings_speed_scope_current_subtitle
        } else {
            R.string.settings_speed_scope_global_subtitle
        },
    )
    PlayerSettingsSection(title = stringResource(R.string.player_playback_speed)) {
        PlayerSettingsSliderRow(
            spec = PlayerSettingsSliderSpec(
                title = stringResource(R.string.player_settings_speed_current),
                description = stringResource(R.string.player_settings_speed_current_desc),
                valueLabel = PlaybackSpeedPolicy.format(draftSpeed),
                value = draftSpeed,
                options = AppSliderOptions(
                    valueRange = PlaybackSpeedPolicy.MIN_SPEED..PlaybackSpeedPolicy.MAX_SPEED,
                    contentDescription = sliderDescription,
                    onValueChangeFinished = { callbacks.onSpeedCommit(draftSpeed) },
                ),
            ),
            onValueChange = { raw ->
                val snapped = PlaybackSpeedPolicy.snapToPreset(raw)
                draftSpeed = snapped
                callbacks.onSpeedPreview(snapped)
            },
        )
        PlayerSettingsDivider()
        PlayerSettingsSegmentedRow(
            title = stringResource(R.string.settings_speed_scope_title),
            description = scopeDescription,
            options = listOf(
                PlayerSettingsSegment(
                    value = SpeedApplyScope.CURRENT_MEDIA,
                    label = stringResource(R.string.settings_speed_scope_current),
                ),
                PlayerSettingsSegment(
                    value = SpeedApplyScope.REMEMBER_GLOBALLY,
                    label = stringResource(R.string.settings_speed_scope_global),
                ),
            ),
            selected = settings.speedScope,
            onSelect = callbacks.onSpeedScopeChange,
        )
        PlayerSettingsDivider()
        PlayerSettingsSwitchRow(
            title = stringResource(R.string.player_settings_speed_preserve_pitch),
            description = stringResource(R.string.player_settings_speed_preserve_pitch_desc),
            checked = settings.speedPreservePitch,
            onCheckedChange = callbacks.onPreservePitchChange,
        )
    }
}
