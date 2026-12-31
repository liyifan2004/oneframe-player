/*
[INPUT]: 依赖 Compose runtime.Composable、ui.res.stringResource 与 R.string 的 settings_gesture_haptics_* 资源；依赖同包 SwitchRow
[OUTPUT]: 导出 PlayerGestureSettingsSection（全局触觉反馈开关区块）
[POS]: ui/settings 的手势与触控页控件。播放手势开关与倍速档位已迁移到播放设置面板，本组件只渲染全局触觉反馈 SwitchRow，不持有状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.theme.Spacing

@Composable
internal fun PlayerGestureSettingsSection(
    hapticsEnabled: Boolean,
    onHapticsChange: (Boolean) -> Unit,
) {
    SwitchRow(
        title = stringResource(R.string.settings_gesture_haptics_title),
        subtitle = stringResource(R.string.settings_gesture_haptics_subtitle),
        checked = hapticsEnabled,
        onCheckedChange = onHapticsChange,
        contentPadding = switchRowPadding(top = Spacing.s16, bottom = Spacing.s16),
    )
}
