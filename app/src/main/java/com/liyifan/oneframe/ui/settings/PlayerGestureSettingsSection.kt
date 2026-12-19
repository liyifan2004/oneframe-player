/*
[INPUT]: 依赖 Compose runtime、foundation.layout（Column、Spacer、height）、Material3.HorizontalDivider、ui.res.stringResource 与 R.string 的 settings_* 字符串资源；依赖同包 SettingLabel、SwitchRow 与 ui.theme（Spacing、appDesignPalette）
[OUTPUT]: 导出 PlayerGestureSettingsSection（横向滑动调进度、双击快进/快退、长按临时倍速三个独立开关与触觉反馈开关区块）
[POS]: ui/settings 的播放手势与触觉开关控件。SettingsGesturesPage 在播放与手势分组中调用；四个 SwitchRow 的标题与说明经 stringResource 读取设置资源并实时经回调写回设置仓库，不持有状态；分隔线取 appDesignPalette.borderHairline；长按倍速档位选项保留在原设置卡中。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

@Composable
internal fun PlayerGestureSettingsSection(
    horizontalSeekEnabled: Boolean,
    doubleTapSeekEnabled: Boolean,
    longPressSpeedEnabled: Boolean,
    hapticsEnabled: Boolean,
    onHorizontalSeekChange: (Boolean) -> Unit,
    onDoubleTapSeekChange: (Boolean) -> Unit,
    onLongPressSpeedChange: (Boolean) -> Unit,
    onHapticsChange: (Boolean) -> Unit,
) {
    Column {
        SettingLabel(
            title = stringResource(R.string.settings_gestures_title),
            subtitle = stringResource(R.string.settings_gestures_subtitle),
        )
        Spacer(Modifier.height(Spacing.s4))
        SwitchRow(
            title = stringResource(R.string.settings_gesture_horizontal_title),
            subtitle = stringResource(R.string.settings_gesture_horizontal_subtitle),
            checked = horizontalSeekEnabled,
            onCheckedChange = onHorizontalSeekChange,
        )
        HorizontalDivider(color = appDesignPalette.borderHairline)
        SwitchRow(
            title = stringResource(R.string.settings_gesture_double_tap_title),
            subtitle = stringResource(R.string.settings_gesture_double_tap_subtitle),
            checked = doubleTapSeekEnabled,
            onCheckedChange = onDoubleTapSeekChange,
        )
        HorizontalDivider(color = appDesignPalette.borderHairline)
        SwitchRow(
            title = stringResource(R.string.settings_gesture_long_press_title),
            subtitle = stringResource(R.string.settings_gesture_long_press_subtitle),
            checked = longPressSpeedEnabled,
            onCheckedChange = onLongPressSpeedChange,
        )
        HorizontalDivider(color = appDesignPalette.borderHairline)
        SwitchRow(
            title = stringResource(R.string.settings_gesture_haptics_title),
            subtitle = stringResource(R.string.settings_gesture_haptics_subtitle),
            checked = hapticsEnabled,
            onCheckedChange = onHapticsChange,
        )
    }
}
