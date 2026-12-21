/*
[INPUT]: 依赖 Compose foundation.layout（Row、Spacer、size、width）、Material3.Icon/Text、runtime.Composable、ui（Alignment、Modifier、res.stringResource、semantics.heading/semantics）、domain（AppSettings、PlaybackSpeedPolicy、SpeedApplyScope）、ui.components.AppIcons、ui.theme（AppIconSize、AppSpacing、AppTextStyles、appDesignPalette、tabular）、同包 PlayerSettingsSection、PlayerSettingsDivider、PlayerSettingsRowFrame、PlayerSettingsRowSlots、PlayerSettingsRowClick、PlayerSettingsSegmentedRow、PlayerSettingsSwitchRow 与 R.string 的 player_playback_speed、player_settings_speed_current、player_settings_speed_current_desc、player_settings_speed_preserve_pitch、settings_speed_scope_* 资源
[OUTPUT]: 导出 internal 可组合 PlayerSpeedSection（播放设置面板的播放速度分区：当前倍速入口行、倍速生效范围分段与保持音高开关）
[POS]: ui/player 播放设置面板的首个分区 PlayerSettingsSpeedSection，由 PlayerSettingsSheetContent 调用。当前倍速行点击经 onOpenSpeedSheet 打开倍速专属面板，滑杆与精细微调只在面板内；倍速生效范围与保持音高仍留在本分区。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppSettings
import com.liyifan.oneframe.domain.PlaybackSpeedPolicy
import com.liyifan.oneframe.domain.SpeedApplyScope
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.tabular

@Composable
internal fun PlayerSpeedSection(
    currentSpeed: Float,
    settings: AppSettings,
    callbacks: PlayerSettingsCallbacks,
) {
    val scopeDescription = stringResource(
        if (settings.speedScope == SpeedApplyScope.CURRENT_MEDIA) {
            R.string.settings_speed_scope_current_subtitle
        } else {
            R.string.settings_speed_scope_global_subtitle
        },
    )
    PlayerSettingsSection(title = stringResource(R.string.player_playback_speed)) {
        SpeedEntryRow(
            speedLabel = PlaybackSpeedPolicy.formatDisplay(currentSpeed),
            onOpenSpeedSheet = callbacks.onOpenSpeedSheet,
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

@Composable
private fun SpeedEntryRow(
    speedLabel: String,
    onOpenSpeedSheet: () -> Unit,
) {
    val palette = appDesignPalette
    val entryTitle = stringResource(R.string.player_settings_speed_current)
    PlayerSettingsRowFrame(
        title = entryTitle,
        description = stringResource(R.string.player_settings_speed_current_desc),
        click = PlayerSettingsRowClick(
            onClick = onOpenSpeedSheet,
            onClickLabel = entryTitle,
            stateDescription = speedLabel,
        ),
        slots = PlayerSettingsRowSlots(
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = speedLabel,
                        style = AppTextStyles.item.tabular(),
                        color = palette.textPrimary,
                    )
                    Spacer(Modifier.width(AppSpacing.controlGap))
                    Icon(
                        imageVector = AppIcons.ChevronRight,
                        contentDescription = null,
                        tint = palette.textTertiary,
                        modifier = Modifier.size(AppIconSize.control),
                    )
                }
            },
        ),
    )
}
