/*
[INPUT]: 依赖 Compose foundation 布局（Arrangement、Box、ExperimentalLayoutApi、FlowRow、PaddingValues、Spacer、fillMaxWidth、height）、foundation.lazy.LazyListScope、Material3（HorizontalDivider、Text）、ui.Modifier、ui.res.stringResource、ui.semantics（LiveRegionMode、liveRegion、semantics）与 R.string 的 settings_auto_play_next_*、settings_enhanced_motion_*、settings_long_motion_*、settings_keep_screen_on_*、settings_background_playback_*、settings_auto_pip_*、settings_notification_* 资源；依赖 ui.components（AppButton、AppButtonVariant）、ui.theme（AppSpacing、AppTextStyles、Spacing、appDesignPalette）与同包 SettingsScreenState、SettingsActions、SettingsPageFocus、settingsPageFocusTarget、SettingsPage、SettingsCard、SettingLabel、SwitchRow、PlayerOrientationSection
[OUTPUT]: 导出 LazyListScope.settingsPlaybackItems 播放页 Lazy 列表渲染函数
[POS]: ui/settings 的播放（并入原屏幕与后台）页渲染层。倍速生效范围已迁移到播放设置面板；本页按屏幕方向（仅 orientationApplicable 时）、自动下一集、动效可选项（「增强动效」「长动效（motionLong）」默认关闭，独立卡片）、亮屏/后台播放/自动画中画开关卡与通知权限状态卡顺序声明 Lazy item（常驻进度条开关已迁入播放页的播放设置面板，常驻标题开关已移除，本页不再重复）；方向项与开关卡按显示条件承接二级页焦点目标，通知状态正文用 AppTextStyles.body textSecondary 经 FlowRow 换行并在未授权时提供打开系统通知设置按钮，开关卡以 appDesignPalette.borderHairline 发丝分割线分层，回调经 SettingsActions 写回设置仓库。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.components.AppButton
import com.liyifan.oneframe.ui.components.AppButtonVariant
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
    item(key = "playback-switches-card", contentType = "settings-switch-card") {
        Box(
            modifier = if (orientationApplicable) {
                Modifier.fillMaxWidth()
            } else {
                Modifier.settingsPageFocusTarget(SettingsPage.PLAYBACK, focus)
            },
        ) {
            SettingsCard(contentPadding = PaddingValues(Spacing.none)) {
                SwitchRow(
                    title = stringResource(R.string.settings_auto_play_next_title),
                    subtitle = stringResource(R.string.settings_auto_play_next_subtitle),
                    checked = settings.autoPlayNext,
                    onCheckedChange = actions.onAutoPlayNextChange,
                )
            }
        }
    }
    item(key = "motion-options-card", contentType = "settings-switch-card") {
        SettingsCard(contentPadding = PaddingValues(Spacing.none)) {
            SwitchRow(
                title = stringResource(R.string.settings_enhanced_motion_title),
                subtitle = stringResource(R.string.settings_enhanced_motion_subtitle),
                checked = settings.enhancedMotionEnabled,
                onCheckedChange = actions.onEnhancedMotionEnabledChange,
                contentPadding = switchRowPadding(top = Spacing.s8, bottom = Spacing.s4),
            )
            HorizontalDivider(
                color = appDesignPalette.borderHairline,
                modifier = Modifier.padding(horizontal = Spacing.s16),
            )
            SwitchRow(
                title = stringResource(R.string.settings_long_motion_title),
                subtitle = stringResource(R.string.settings_long_motion_subtitle),
                checked = settings.longMotionEnabled,
                onCheckedChange = actions.onLongMotionEnabledChange,
                contentPadding = switchRowPadding(top = Spacing.s4, bottom = Spacing.s8),
            )
        }
    }
    item(key = "screen-card", contentType = "settings-group-card") {
        SettingsCard(contentPadding = PaddingValues(Spacing.none)) {
            SwitchRow(
                title = stringResource(R.string.settings_keep_screen_on_title),
                subtitle = stringResource(R.string.settings_keep_screen_on_subtitle),
                checked = settings.keepScreenOnVideo,
                onCheckedChange = actions.onKeepScreenOnChange,
                contentPadding = switchRowPadding(top = Spacing.s8, bottom = Spacing.s4),
            )
            HorizontalDivider(
                color = appDesignPalette.borderHairline,
                modifier = Modifier.padding(horizontal = Spacing.s16),
            )
            SwitchRow(
                title = stringResource(R.string.settings_background_playback_title),
                subtitle = stringResource(R.string.settings_background_playback_subtitle),
                checked = settings.backgroundPlayback,
                onCheckedChange = actions.onBackgroundPlaybackChange,
            )
            HorizontalDivider(
                color = appDesignPalette.borderHairline,
                modifier = Modifier.padding(horizontal = Spacing.s16),
            )
            SwitchRow(
                title = stringResource(R.string.settings_auto_pip_title),
                subtitle = stringResource(R.string.settings_auto_pip_subtitle),
                checked = settings.autoPipEnabled,
                onCheckedChange = actions.onAutoPipEnabledChange,
                contentPadding = switchRowPadding(top = Spacing.s4, bottom = Spacing.s8),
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
