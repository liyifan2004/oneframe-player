/*
[INPUT]: 依赖 Compose foundation 布局（Arrangement、Box、BoxWithConstraints、Column、Row、Spacer、fillMaxWidth、height）、foundation.lazy.LazyListScope、foundation.selection.selectableGroup、Material3（HorizontalDivider、MaterialTheme）、ui.Modifier、ui.platform.LocalDensity、ui.res.stringResource、ui.semantics（contentDescription、semantics）与 R.string 的 settings_double_tap_*、settings_seconds_format、settings_option_content_description_format 资源；依赖 domain.SettingsCodec、ui.components.ChoiceChip、ui.theme（AppSpacing、Spacing、appDesignPalette）与同包 SettingsScreenState、SettingsActions、SettingsPageFocus、settingsPageFocusTarget、SettingsPage、SettingsCard、SettingLabel、PlayerGestureSettingsSection、doubleTapStepColumns
[OUTPUT]: 导出 LazyListScope.settingsGesturesItems 手势页 Lazy 列表渲染函数
[POS]: ui/settings 的手势页渲染层。渲染双击快进步长等宽分段 ChoiceChip 与横向滑动/双击快进/长按倍速/触觉反馈开关组；窄宽或大字号按 doubleTapStepColumns 降列，分区以 appDesignPalette.borderHairline 发丝分割线分隔，回调经 SettingsActions 写回设置仓库。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.SettingsCodec
import com.liyifan.oneframe.ui.components.ChoiceChip
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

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
            SettingsCard {
                Column {
                    val doubleTapTitle = stringResource(R.string.settings_double_tap_title)
                    SettingLabel(
                        title = doubleTapTitle,
                        subtitle = stringResource(R.string.settings_double_tap_subtitle),
                    )
                    Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectableGroup()
                            .semantics { contentDescription = doubleTapTitle },
                    ) {
                        val columns = doubleTapStepColumns(
                            availableWidthDp = maxWidth.value,
                            fontScale = LocalDensity.current.fontScale,
                        )
                        val steps = SettingsCodec.DOUBLE_TAP_STEPS_MS
                        if (columns >= steps.size) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
                            ) {
                                steps.forEach { stepMs ->
                                    ChoiceChip(
                                        text = stringResource(R.string.settings_seconds_format, (stepMs / 1000).toInt()),
                                        selected = settings.doubleTapSeekStepMs == stepMs,
                                        onClick = { actions.onDoubleTapStepSelect(stepMs) },
                                        shape = MaterialTheme.shapes.small,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap)) {
                                steps.chunked(columns).forEach { rowSteps ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
                                    ) {
                                        rowSteps.forEach { stepMs ->
                                            ChoiceChip(
                                                text = stringResource(R.string.settings_seconds_format, (stepMs / 1000).toInt()),
                                                selected = settings.doubleTapSeekStepMs == stepMs,
                                                onClick = { actions.onDoubleTapStepSelect(stepMs) },
                                                shape = MaterialTheme.shapes.small,
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(Spacing.s12))
                    HorizontalDivider(color = appDesignPalette.borderHairline)
                    Spacer(Modifier.height(Spacing.s12))
                    PlayerGestureSettingsSection(
                        horizontalSeekEnabled = settings.gestureHorizontalSeekEnabled,
                        doubleTapSeekEnabled = settings.gestureDoubleTapSeekEnabled,
                        longPressSpeedEnabled = settings.gestureLongPressSpeedEnabled,
                        hapticsEnabled = settings.hapticsEnabled,
                        onHorizontalSeekChange = actions.onGestureHorizontalSeekChange,
                        onDoubleTapSeekChange = actions.onGestureDoubleTapSeekChange,
                        onLongPressSpeedChange = actions.onGestureLongPressSpeedChange,
                        onHapticsChange = actions.onHapticsEnabledChange,
                    )
                }
            }
        }
    }
}
