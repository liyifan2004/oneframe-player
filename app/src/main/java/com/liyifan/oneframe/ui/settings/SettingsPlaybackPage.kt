/*
[INPUT]: 依赖 Compose foundation 布局（Arrangement、Box、BoxWithConstraints、Column、ExperimentalLayoutApi、FlowRow、PaddingValues、Row、Spacer、fillMaxWidth、height）、foundation.lazy.LazyListScope、foundation.selection.selectableGroup、Material3（HorizontalDivider、MaterialTheme、Text）、ui.Modifier、ui.platform.LocalDensity、ui.res.stringResource、ui.semantics（LiveRegionMode、contentDescription、liveRegion、semantics）与 R.string 的 settings_speed_scope_*、settings_option_content_description_format、settings_auto_play_next_*、settings_persistent_chrome_*、settings_keep_screen_on_*、settings_background_playback_*、settings_auto_pip_*、settings_notification_* 资源；依赖 domain.SpeedApplyScope、ui.components（AppButton、AppButtonVariant、ChoiceChip）、ui.player.shouldStackSpeedScopeChips、ui.theme（AppSpacing、AppTextStyles、Spacing、appDesignPalette）与同包 SettingsScreenState、SettingsActions、SettingsPageFocus、settingsPageFocusTarget、SettingsPage、SettingsCard、SettingLabel、SwitchRow、PlayerOrientationSection
[OUTPUT]: 导出 LazyListScope.settingsPlaybackItems 播放页 Lazy 列表渲染函数
[POS]: ui/settings 的播放（并入原屏幕与后台）页渲染层。按屏幕方向（仅 orientationApplicable 时）、倍速生效范围、自动下一集/常驻标题、亮屏/后台播放/自动画中画开关卡与通知权限状态卡顺序声明 Lazy item；方向项与倍速卡按显示条件承接二级页焦点目标，通知状态正文用 AppTextStyles.body textSecondary 经 FlowRow 换行并在未授权时提供打开系统通知设置按钮，开关卡以 appDesignPalette.borderHairline 发丝分割线分层，回调经 SettingsActions 写回设置仓库。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.SpeedApplyScope
import com.liyifan.oneframe.ui.components.AppButton
import com.liyifan.oneframe.ui.components.AppButtonVariant
import com.liyifan.oneframe.ui.components.ChoiceChip
import com.liyifan.oneframe.ui.player.shouldStackSpeedScopeChips
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

@OptIn(ExperimentalLayoutApi::class)
internal fun LazyListScope.settingsPlaybackItems(
    state: SettingsScreenState,
    actions: SettingsActions,
    focus: SettingsPageFocus,
    orientationApplicable: Boolean,
) {
    val settings = state.settings
    if (orientationApplicable) {
        item(key = "player-orientation", contentType = "settings-options-card") {
            Box(
                modifier = Modifier.settingsPageFocusTarget(SettingsPage.PLAYBACK, focus),
            ) {
                SettingsCard {
                    PlayerOrientationSection(
                        selectedOption = settings.playerOrientation,
                        onOrientationSelect = actions.onPlayerOrientationSelect,
                    )
                }
            }
        }
    }
    item(key = "speed-scope-card", contentType = "settings-options-card") {
        Box(
            modifier = if (orientationApplicable) {
                Modifier.fillMaxWidth()
            } else {
                Modifier.settingsPageFocusTarget(SettingsPage.PLAYBACK, focus)
            },
        ) {
            SettingsCard {
                val speedScopeTitle = stringResource(R.string.settings_speed_scope_title)
                val speedScopeOptionSubtitle = stringResource(
                    if (settings.speedScope == SpeedApplyScope.CURRENT_MEDIA) {
                        R.string.settings_speed_scope_current_subtitle
                    } else {
                        R.string.settings_speed_scope_global_subtitle
                    },
                )
                SettingLabel(
                    title = speedScopeTitle,
                    subtitle = speedScopeOptionSubtitle,
                )
                Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectableGroup()
                        .semantics { contentDescription = speedScopeTitle },
                ) {
                    val stackScopeChips = shouldStackSpeedScopeChips(
                        availableWidthDp = maxWidth.value,
                        fontScale = LocalDensity.current.fontScale,
                    )
                    val options = listOf(
                        SpeedApplyScope.CURRENT_MEDIA to R.string.settings_speed_scope_current,
                        SpeedApplyScope.REMEMBER_GLOBALLY to R.string.settings_speed_scope_global,
                    )
                    if (stackScopeChips) {
                        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap)) {
                            options.forEach { (scope, labelRes) ->
                                val optionLabel = stringResource(labelRes)
                                val optionDescription = stringResource(
                                    R.string.settings_option_content_description_format,
                                    speedScopeTitle,
                                    optionLabel,
                                )
                                ChoiceChip(
                                    text = optionLabel,
                                    selected = settings.speedScope == scope,
                                    onClick = { actions.onSpeedScopeSelect(scope) },
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .semantics { contentDescription = optionDescription },
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
                        ) {
                            options.forEach { (scope, labelRes) ->
                                val optionLabel = stringResource(labelRes)
                                val optionDescription = stringResource(
                                    R.string.settings_option_content_description_format,
                                    speedScopeTitle,
                                    optionLabel,
                                )
                                ChoiceChip(
                                    text = optionLabel,
                                    selected = settings.speedScope == scope,
                                    onClick = { actions.onSpeedScopeSelect(scope) },
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .weight(1f)
                                        .semantics { contentDescription = optionDescription },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    item(key = "playback-switches-card", contentType = "settings-switch-card") {
        SettingsCard(contentPadding = PaddingValues(horizontal = Spacing.s16, vertical = Spacing.s4)) {
            SwitchRow(
                title = stringResource(R.string.settings_auto_play_next_title),
                subtitle = stringResource(R.string.settings_auto_play_next_subtitle),
                checked = settings.autoPlayNext,
                onCheckedChange = actions.onAutoPlayNextChange,
            )
            HorizontalDivider(color = appDesignPalette.borderHairline)
            SwitchRow(
                title = stringResource(R.string.settings_persistent_chrome_title),
                subtitle = stringResource(R.string.settings_persistent_chrome_subtitle),
                checked = settings.persistentPlayerChrome,
                onCheckedChange = actions.onPersistentPlayerChromeChange,
            )
        }
    }
    item(key = "screen-card", contentType = "settings-group-card") {
        SettingsCard(contentPadding = PaddingValues(horizontal = Spacing.s16, vertical = Spacing.s4)) {
            SwitchRow(
                title = stringResource(R.string.settings_keep_screen_on_title),
                subtitle = stringResource(R.string.settings_keep_screen_on_subtitle),
                checked = settings.keepScreenOnVideo,
                onCheckedChange = actions.onKeepScreenOnChange,
            )
            HorizontalDivider(color = appDesignPalette.borderHairline)
            SwitchRow(
                title = stringResource(R.string.settings_background_playback_title),
                subtitle = stringResource(R.string.settings_background_playback_subtitle),
                checked = settings.backgroundPlayback,
                onCheckedChange = actions.onBackgroundPlaybackChange,
            )
            HorizontalDivider(color = appDesignPalette.borderHairline)
            SwitchRow(
                title = stringResource(R.string.settings_auto_pip_title),
                subtitle = stringResource(R.string.settings_auto_pip_subtitle),
                checked = settings.autoPipEnabled,
                onCheckedChange = actions.onAutoPipEnabledChange,
            )
        }
    }
    item(key = "notification-permission-card", contentType = "settings-notification-card") {
        SettingsCard {
            SettingLabel(
                title = stringResource(R.string.settings_notification_title),
                subtitle = stringResource(R.string.settings_notification_subtitle),
            )
            Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
            ) {
                Text(
                    text = stringResource(
                        if (state.notificationsEnabled) {
                            R.string.settings_notification_enabled
                        } else {
                            R.string.settings_notification_disabled
                        },
                    ),
                    style = AppTextStyles.body,
                    color = appDesignPalette.textSecondary,
                    modifier = Modifier.semantics {
                        liveRegion = LiveRegionMode.Polite
                    },
                )
                if (!state.notificationsEnabled) {
                    AppButton(
                        text = stringResource(R.string.settings_notification_open),
                        onClick = actions.onOpenNotificationSettings,
                        variant = AppButtonVariant.Secondary,
                    )
                }
            }
        }
    }
}
