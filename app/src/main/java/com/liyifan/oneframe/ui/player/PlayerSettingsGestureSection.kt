/*
[INPUT]: 依赖 Compose runtime.Composable、ui.res.stringResource、domain（AppSettings、PlaybackSpeedPolicy、RotationTransition、SettingsCodec）、ui.components（AppButton、AppButtonVariant）、ui.notice（AppNotice、LocalAppNoticeController）、与同包 PlayerSettingsSection、PlayerSettingsDivider、PlayerSettingsRowFrame、PlayerSettingsSwitchRow、PlayerSettingsSegmentedRow、PlayerSettingsSegment、PlayerSettingsCallbacks 及 R.string 的 player_settings_gesture_*、player_settings_long_press_*、player_settings_rotation_*、settings_gesture_*、settings_long_press_*、settings_double_tap_*、settings_seconds_format 资源
[OUTPUT]: 导出 internal 可组合 PlayerGestureSection（播放设置面板的手势分区）与文件内私有 PlayerGestureTuningRows、PlayerGestureGuideResetRow
[POS]: ui/player 播放设置面板的手势分区，由 PlayerSettingsSheetContent 调用：四个手势开关、长按倍速档位、双击快进步长、旋转过渡分段与重置手势引导按钮，全部内联展开并经统一提示通道反馈重置结果。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppSettings
import com.liyifan.oneframe.domain.PlaybackSpeedPolicy
import com.liyifan.oneframe.domain.RotationTransition
import com.liyifan.oneframe.domain.SettingsCodec
import com.liyifan.oneframe.ui.components.AppButton
import com.liyifan.oneframe.ui.components.AppButtonVariant
import com.liyifan.oneframe.ui.notice.AppNotice
import com.liyifan.oneframe.ui.notice.LocalAppNoticeController

private const val GUIDE_RESET_NOTICE_ID = "player_settings_gesture_guide_reset"
private const val MILLIS_PER_SECOND: Long = 1000L

@Composable
internal fun PlayerGestureSection(
    state: PlayerSettingsState,
    callbacks: PlayerSettingsCallbacks,
) {
    val settings = state.settings
    PlayerSettingsSection(title = stringResource(R.string.player_settings_section_gesture)) {
        PlayerSettingsSwitchRow(
            title = stringResource(R.string.settings_gesture_horizontal_title),
            description = stringResource(R.string.settings_gesture_horizontal_subtitle),
            checked = settings.gestureHorizontalSeekEnabled,
            onCheckedChange = callbacks.onHorizontalSeekChange,
        )
        PlayerSettingsDivider()
        PlayerSettingsSwitchRow(
            title = stringResource(R.string.settings_gesture_double_tap_title),
            description = stringResource(R.string.settings_gesture_double_tap_subtitle),
            checked = settings.gestureDoubleTapSeekEnabled,
            onCheckedChange = callbacks.onDoubleTapSeekChange,
        )
        PlayerSettingsDivider()
        PlayerSettingsSwitchRow(
            title = stringResource(R.string.player_settings_gesture_step_seek_title),
            description = stringResource(R.string.player_settings_gesture_step_seek_subtitle),
            checked = settings.gestureStepSeekEnabled,
            onCheckedChange = callbacks.onStepSeekChange,
        )
        PlayerSettingsDivider()
        PlayerSettingsSwitchRow(
            title = stringResource(R.string.settings_gesture_long_press_title),
            description = stringResource(R.string.settings_gesture_long_press_subtitle),
            checked = settings.gestureLongPressSpeedEnabled,
            onCheckedChange = callbacks.onLongPressSpeedEnabledChange,
        )
        PlayerSettingsDivider()
        PlayerGestureTuningRows(settings = settings, callbacks = callbacks)
        PlayerSettingsDivider()
        PlayerGestureGuideResetRow(onReset = callbacks.onResetGestureGuide)
    }
}

@Composable
private fun PlayerGestureTuningRows(
    settings: AppSettings,
    callbacks: PlayerSettingsCallbacks,
) {
    PlayerSettingsSegmentedRow(
        title = stringResource(R.string.player_settings_long_press_speed_level),
        description = stringResource(
            R.string.settings_long_press_speed_subtitle_format,
            PlaybackSpeedPolicy.format(settings.longPressSpeed),
        ),
        options = SettingsCodec.LONG_PRESS_SPEED_OPTIONS.map { speed ->
            PlayerSettingsSegment(value = speed, label = PlaybackSpeedPolicy.format(speed))
        },
        selected = settings.longPressSpeed,
        onSelect = callbacks.onLongPressSpeedChange,
    )
    PlayerSettingsDivider()
    PlayerSettingsSegmentedRow(
        title = stringResource(R.string.settings_double_tap_title),
        description = stringResource(R.string.settings_double_tap_subtitle),
        options = SettingsCodec.DOUBLE_TAP_STEPS_MS.map { stepMs ->
            PlayerSettingsSegment(
                value = stepMs,
                label = stringResource(R.string.settings_seconds_format, (stepMs / MILLIS_PER_SECOND).toInt()),
            )
        },
        selected = settings.doubleTapSeekStepMs,
        onSelect = callbacks.onDoubleTapStepSelect,
    )
    PlayerSettingsDivider()
    PlayerSettingsSegmentedRow(
        title = stringResource(R.string.player_settings_rotation_transition_title),
        description = stringResource(R.string.player_settings_rotation_transition_desc),
        options = listOf(
            PlayerSettingsSegment(
                value = RotationTransition.INSTANT,
                label = stringResource(R.string.player_settings_rotation_instant),
            ),
            PlayerSettingsSegment(
                value = RotationTransition.SMOOTH,
                label = stringResource(R.string.player_settings_rotation_smooth),
            ),
        ),
        selected = settings.rotationTransition,
        onSelect = callbacks.onRotationTransitionSelect,
    )
}

@Composable
private fun PlayerGestureGuideResetRow(onReset: () -> Unit) {
    val noticeController = LocalAppNoticeController.current
    val resetNotice = stringResource(R.string.player_settings_gesture_guide_reset_notice)
    PlayerSettingsRowFrame(
        title = stringResource(R.string.player_settings_gesture_guide_reset_title),
        description = stringResource(R.string.player_settings_gesture_guide_reset_desc),
    ) {
        AppButton(
            text = stringResource(R.string.player_settings_gesture_guide_reset_action),
            onClick = {
                onReset()
                noticeController.post(
                    AppNotice.plain(
                        id = GUIDE_RESET_NOTICE_ID,
                        text = resetNotice,
                    ),
                )
            },
            variant = AppButtonVariant.Ghost,
        )
    }
}
