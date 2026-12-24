/*
[INPUT]: 依赖 Compose（Composable、LaunchedEffect、getValue、mutableStateOf、remember、setValue；foundation.layout.Column/fillMaxWidth/padding；Material3.Text）、ui.res.stringResource、ui.semantics（mergeDescendants/liveRegion）、domain（AppSettings、InteractionTiming、PlaybackSpeedPolicy、RotationTransition、SettingsCodec）、ui.components（AppButton、AppButtonVariant）、ui.theme（AppTextStyles、Spacing、appDesignPalette）、与同包 PlayerSettingsSection、PlayerSettingsDivider、PlayerSettingsRowFrame、PlayerSettingsRowSlots、PlayerSettingsSwitchRow、PlayerSettingsSegmentedGridRow、PlayerSettingsSegment、PlayerSettingsCallbacks 及 R.string 的 player_settings_gesture_*、player_settings_long_press_*、player_settings_rotation_*、player_settings_rewind_step_*、player_settings_forward_step_*、settings_gesture_*、settings_long_press_*、settings_seconds_format 资源
[OUTPUT]: 导出 internal 可组合 PlayerGestureSection（播放设置面板的手势分区）与文件内私有 PlayerGestureTuningRows、PlayerSeekStepRow、PlayerGestureGuideResetRow
[POS]: ui/player 播放设置面板的手势分区，由 PlayerSettingsSheetContent 调用：四个手势开关、长按倍速档位、快退步长与快进步长两个分段行（双击与呼出控件快退/快进按钮共用同一步长）、旋转过渡分段与重置手势引导按钮，全部内联展开；重置结果在按钮行下方以面板内联文字反馈约 2 秒并声明 polite liveRegion，避免被播放设置弹层窗口遮挡。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppSettings
import com.liyifan.oneframe.domain.InteractionTiming
import com.liyifan.oneframe.domain.PlaybackSpeedPolicy
import com.liyifan.oneframe.domain.RotationTransition
import com.liyifan.oneframe.domain.SettingsCodec
import com.liyifan.oneframe.ui.components.AppButton
import com.liyifan.oneframe.ui.components.AppButtonVariant
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import kotlinx.coroutines.delay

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
    PlayerSeekStepRow(
        title = stringResource(R.string.player_settings_rewind_step_title),
        description = stringResource(R.string.player_settings_rewind_step_desc),
        selected = settings.seekBackwardStepMs,
        onSelect = callbacks.onSeekBackwardStepSelect,
    )
    PlayerSettingsDivider()
    PlayerSeekStepRow(
        title = stringResource(R.string.player_settings_forward_step_title),
        description = stringResource(R.string.player_settings_forward_step_desc),
        selected = settings.seekForwardStepMs,
        onSelect = callbacks.onSeekForwardStepSelect,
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
private fun PlayerSeekStepRow(
    title: String,
    description: String,
    selected: Long,
    onSelect: (Long) -> Unit,
) {
    PlayerSettingsSegmentedGridRow(
        title = title,
        description = description,
        options = SettingsCodec.SEEK_STEPS_MS.map { stepMs ->
            PlayerSettingsSegment(
                value = stepMs,
                label = stringResource(R.string.settings_seconds_format, (stepMs / MILLIS_PER_SECOND).toInt()),
            )
        },
        selected = selected,
        onSelect = onSelect,
    )
}

@Composable
private fun PlayerGestureGuideResetRow(onReset: () -> Unit) {
    val resetNotice = stringResource(R.string.player_settings_gesture_guide_reset_notice)
    var noticeVisible by remember { mutableStateOf(false) }
    var noticeRevision by remember { mutableStateOf(0) }
    LaunchedEffect(noticeRevision) {
        if (noticeRevision == 0) return@LaunchedEffect
        noticeVisible = true
        delay(InteractionTiming.GestureGuideResetNoticeMs)
        noticeVisible = false
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        PlayerSettingsRowFrame(
            title = stringResource(R.string.player_settings_gesture_guide_reset_title),
            description = stringResource(R.string.player_settings_gesture_guide_reset_desc),
            slots = PlayerSettingsRowSlots(
                trailing = {
                    AppButton(
                        text = stringResource(R.string.player_settings_gesture_guide_reset_action),
                        onClick = {
                            onReset()
                            noticeRevision++
                        },
                        variant = AppButtonVariant.Ghost,
                    )
                },
            ),
        )
        if (noticeVisible) {
            Text(
                text = resetNotice,
                style = AppTextStyles.caption,
                color = appDesignPalette.textSecondary,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = Spacing.s16, end = Spacing.s16, bottom = Spacing.s12)
                    .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}
