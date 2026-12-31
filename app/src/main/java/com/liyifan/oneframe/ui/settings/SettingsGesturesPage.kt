/*
[INPUT]: 依赖 foundation.lazy.LazyListScope、ui.Modifier、同包 SettingsScreenState、SettingsActions、SettingsPageFocus、settingsPageFocusTarget、SettingsPage、SettingsCard 与 PlayerGestureSettingsSection
[OUTPUT]: 导出 LazyListScope.settingsGesturesItems 手势与触控页 Lazy 列表渲染函数
[POS]: ui/settings 的手势与触控页渲染层。播放手势开关、快退/快进步长、长按倍速与旋转过渡已迁移到播放设置面板，本页仅保留全局触觉反馈开关，经 SettingsActions 写回设置仓库。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.Modifier
import com.liyifan.oneframe.ui.theme.Spacing

internal fun LazyListScope.settingsGesturesItems(
    state: SettingsScreenState,
    actions: SettingsActions,
    focus: SettingsPageFocus,
) {
    val settings = state.settings
    item(key = "gestures-card", contentType = "settings-options-card") {
        Box(
            modifier = Modifier.settingsPageFocusTarget(SettingsPage.GESTURES, focus),
        ) {
            SettingsCard(contentPadding = PaddingValues(Spacing.none)) {
                PlayerGestureSettingsSection(
                    hapticsEnabled = settings.hapticsEnabled,
                    onHapticsChange = actions.onHapticsEnabledChange,
                )
            }
        }
    }
}
