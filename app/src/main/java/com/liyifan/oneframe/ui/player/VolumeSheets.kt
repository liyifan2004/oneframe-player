/*
[INPUT]: 依赖 Compose Material3 Slider/Switch/SwitchDefaults/HorizontalDivider/MaterialTheme、foundation FlowRow/selectableGroup/verticalScroll、foundation.interaction.MutableInteractionSource、runtime（Composable、getValue、mutableIntStateOf、remember、setValue）、ui.components.ChoiceChip、ui.components.appFocusRing、ui.theme（AppSpacing、Spacing、appColors、appSliderColors、tabular）、ui.res.stringResource、semantics（contentDescription、heading、stateDescription、semantics）、domain（VolumeGainPolicy、AudioEqualizerPolicy、EqualizerPreset）、R.string.player_* 资源与同包 PlayerSheetHeader/SheetTextAction
[OUTPUT]: 导出 VolumeSheetContent（音量弹层内容，固定 PlayerSheetHeader 标题 + 说明 + 软件增益行尾徽标 + 关闭 ×，含 onBandChange 预览与 onBandChangeFinished 提交回调）与文件内私有 EqualizerHeader/EqualizerDetails/EqualizerBandRow
[POS]: ui/player 弹层集合的音量调节层。顶部固定共享 PlayerSheetHeader（标题「播放音量」+ 说明副标题 + 软件增益徽标行尾槽 + 关闭 ×，onClose 与底部「完成」按钮共用 onDismiss）；音量滑杆覆盖 0–300%，使用 appSliderColors() 经 VolumeGainPolicy.snapToKeyLevel 磁吸并带本地化 contentDescription 与百分比 stateDescription，预设芯片为 0/50/100/150/200/250/300%；均衡器标题/说明/开关固定紧邻顶部标题区（打开面板即可见），启用后在分隔线下方展开预设与 5 段滑杆，预设与频段使用 appSliderColors()，频段频率与增益标签以 widthIn 最小宽度自适应大字号换行，拖动时仅调用 onBandChange 预览、松手调用 onBandChangeFinished 统一提交持久化（本地 pendingLevel 记录最终值），带频段语义；预设与均衡器芯片组均经 selectableGroup 分组，标题带 heading 语义；音量滑杆、频段滑杆与 Switch 均共享 InteractionSource 经 appFocusRing 绘制焦点环并保留 M3 ripple。底部安全区由宿主 appSheetWindowInsets 提供，内容不叠加 navigationBarsPadding。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AudioEqualizerPolicy
import com.liyifan.oneframe.domain.EqualizerPreset
import com.liyifan.oneframe.domain.VolumeGainPolicy
import com.liyifan.oneframe.ui.components.ChoiceChip
import com.liyifan.oneframe.ui.components.appFocusRing
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppSize
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appColors
import com.liyifan.oneframe.ui.theme.appSliderColors
import com.liyifan.oneframe.ui.theme.appSwitchColors
import com.liyifan.oneframe.ui.theme.tabular
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VolumeSheetContent(
    level: Float,
    onLevelChange: (Float) -> Unit,
    onCommit: (Float) -> Unit,
    onDismiss: () -> Unit,
    equalizerSupported: Boolean = false,
    equalizerEnabled: Boolean = false,
    onEqualizerEnabledChange: (Boolean) -> Unit = {},
    selectedPreset: EqualizerPreset = EqualizerPreset.FLAT,
    onPresetSelect: (EqualizerPreset) -> Unit = {},
    bandValues: List<Int>? = null,
    onBandChange: (Int, Int) -> Unit = { _, _ -> },
    onBandChangeFinished: (Int, Int) -> Unit = onBandChange,
) {
    val boosted = level > 1f
    val volumeSliderInteraction = remember { MutableInteractionSource() }
    val volumeSliderDescription = stringResource(R.string.player_volume_slider_description)
    val volumeStateDescription = stringResource(
        R.string.player_hud_volume,
        VolumeGainPolicy.percentLabel(level),
    )
    Column(modifier = Modifier.fillMaxWidth()) {
        PlayerSheetHeader(
            title = stringResource(R.string.player_playback_volume),
            subtitle = stringResource(R.string.player_volume_description),
            onClose = onDismiss,
            slots = PlayerSheetHeaderSlots(
                trailing = if (boosted) {
                    {
                        Surface(
                            shape = CircleShape,
                            color = appColors.surfaceHigh,
                        ) {
                            Text(
                                text = stringResource(R.string.player_volume_software_gain),
                                style = MaterialTheme.typography.labelSmall,
                                color = appColors.textSecondary,
                                modifier = Modifier.padding(horizontal = Spacing.s8, vertical = Spacing.s4),
                            )
                        }
                    }
                } else {
                    null
                },
            ),
        )
        Spacer(Modifier.height(AppSpacing.blockGap))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = AppSpacing.sheetHorizontal,
                    end = AppSpacing.sheetHorizontal,
                    bottom = AppSpacing.sheetBottom,
                ),
        ) {
            // 均衡器开关固定紧邻标题区，保证打开音量面板即可看到均衡器/增益入口；预设与频段滑杆在其下方按需展开。
            EqualizerHeader(
                supported = equalizerSupported,
                enabled = equalizerEnabled,
                onEnabledChange = onEqualizerEnabledChange,
            )
            Spacer(Modifier.height(AppSpacing.sectionGap))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    text = VolumeGainPolicy.percentLabel(level),
                    style = MaterialTheme.typography.displaySmall.tabular(),
                    color = appColors.textPrimary,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = if (boosted) {
                        stringResource(
                            R.string.player_volume_gain_format,
                            String.format(java.util.Locale.US, "%.2f", level),
                        )
                    } else {
                        stringResource(R.string.player_volume_standard_range)
                    },
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = if (boosted) appColors.textPrimary else appColors.textSecondary,
                    modifier = Modifier.padding(bottom = Spacing.s4),
                )
            }
            Slider(
                value = level,
                onValueChange = { onLevelChange(VolumeGainPolicy.snapToKeyLevel(it)) },
                onValueChangeFinished = { onCommit(level) },
                valueRange = VolumeGainPolicy.MIN_LEVEL..VolumeGainPolicy.MAX_LEVEL,
                colors = appSliderColors(),
                interactionSource = volumeSliderInteraction,
                modifier = Modifier
                    .fillMaxWidth()
                    .appFocusRing(interactionSource = volumeSliderInteraction)
                    .semantics {
                        contentDescription = volumeSliderDescription
                        stateDescription = volumeStateDescription
                    },
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.s4),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = VolumeGainPolicy.percentLabel(VolumeGainPolicy.MIN_LEVEL),
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = appColors.textTertiary,
                )
                Text(
                    text = VolumeGainPolicy.percentLabel(VolumeGainPolicy.MAX_LEVEL),
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = appColors.textTertiary,
                )
            }
            Spacer(Modifier.height(AppSpacing.blockGap))
            FlowRow(
                modifier = Modifier.selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
            ) {
                listOf(0f, 0.5f, 1f, 1.5f, 2f, 2.5f, 3f).forEach { option ->
                    ChoiceChip(
                        text = VolumeGainPolicy.percentLabel(option),
                        selected = abs(option - level) < 0.005f,
                        onClick = {
                            onLevelChange(option)
                            onCommit(option)
                        },
                    )
                }
            }
            if (equalizerSupported && equalizerEnabled) {
                Spacer(Modifier.height(AppSpacing.blockGap))
                HorizontalDivider(color = appColors.borderSubtle)
                Spacer(Modifier.height(AppSpacing.blockGap))
                EqualizerDetails(
                    selectedPreset = selectedPreset,
                    onPresetSelect = onPresetSelect,
                    bandValues = bandValues,
                    onBandChange = onBandChange,
                    onBandChangeFinished = onBandChangeFinished,
                )
            }
            Spacer(Modifier.height(AppSpacing.blockGap))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.player_volume_system_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = appColors.textTertiary,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(Spacing.s8))
                SheetTextAction(
                    text = stringResource(R.string.player_action_done),
                    enabled = true,
                    onClick = onDismiss,
                )
            }
        }
    }
}

@Composable
private fun EqualizerHeader(
    supported: Boolean,
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
) {
    val equalizerSwitchDescription = stringResource(R.string.player_equalizer_switch_description)
    val switchInteractionSource = remember { MutableInteractionSource() }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.player_equalizer_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = appColors.textPrimary,
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(Modifier.height(AppSpacing.tightGap))
                Text(
                    text = stringResource(R.string.player_equalizer_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = appColors.textTertiary,
                )
            }
            Spacer(Modifier.width(Spacing.s8))
            Switch(
                checked = enabled && supported,
                onCheckedChange = onEnabledChange,
                enabled = supported,
                colors = appSwitchColors(),
                interactionSource = switchInteractionSource,
                modifier = Modifier
                    .appFocusRing(
                        interactionSource = switchInteractionSource,
                        cornerRadius = AppComponentTokens.SwitchFocusCornerRadius,
                    )
                    .semantics {
                        contentDescription = equalizerSwitchDescription
                    },
            )
        }
        if (!supported) {
            Spacer(Modifier.height(Spacing.s8))
            Text(
                text = stringResource(R.string.player_equalizer_unsupported),
                style = MaterialTheme.typography.bodySmall,
                color = appColors.textTertiary,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EqualizerDetails(
    selectedPreset: EqualizerPreset,
    onPresetSelect: (EqualizerPreset) -> Unit,
    bandValues: List<Int>?,
    onBandChange: (Int, Int) -> Unit,
    onBandChangeFinished: (Int, Int) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        FlowRow(
            modifier = Modifier.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
        ) {
            (AudioEqualizerPolicy.SELECTABLE_PRESETS + EqualizerPreset.CUSTOM).forEach { preset ->
                ChoiceChip(
                    text = stringResource(equalizerPresetLabelRes(preset)),
                    selected = preset == selectedPreset,
                    onClick = { onPresetSelect(preset) },
                )
            }
        }
        Spacer(Modifier.height(Spacing.s12))
        val resolvedValues = bandValues
            ?.takeIf { it.size == AudioEqualizerPolicy.BAND_COUNT }
            ?.map { level ->
                level.coerceIn(
                    AudioEqualizerPolicy.MIN_GAIN_DB.toInt(),
                    AudioEqualizerPolicy.MAX_GAIN_DB.toInt(),
                )
            }
            ?: AudioEqualizerPolicy.valuesFor(selectedPreset).map { it.toInt() }
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s4)) {
            AudioEqualizerPolicy.BAND_CENTER_FREQUENCIES_HZ.forEachIndexed { index, _ ->
                EqualizerBandRow(
                    index = index,
                    level = resolvedValues.getOrElse(index) { 0 },
                    onBandChange = onBandChange,
                    onBandChangeFinished = onBandChangeFinished,
                )
            }
        }
    }
}

@Composable
private fun EqualizerBandRow(
    index: Int,
    level: Int,
    onBandChange: (Int, Int) -> Unit,
    onBandChangeFinished: (Int, Int) -> Unit,
) {
    val frequencyLabel = AudioEqualizerPolicy.customLabel(index)
    val gainLabel = AudioEqualizerPolicy.formatGain(level.toShort())
    val bandDescription = stringResource(
        R.string.player_equalizer_band_description,
        frequencyLabel,
    )
    val bandInteractionSource = remember { MutableInteractionSource() }
    var pendingLevel by remember(index) { mutableIntStateOf(level) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AppComponentTokens.TouchTarget),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = frequencyLabel,
            style = MaterialTheme.typography.labelSmall.tabular(),
            color = appColors.textTertiary,
            modifier = Modifier.widthIn(min = AppSize.EqualizerFrequencyLabelMinWidth),
        )
        Slider(
            value = level.toFloat(),
            onValueChange = { raw ->
                val rounded = raw.roundToInt()
                pendingLevel = rounded
                onBandChange(index, rounded)
            },
            onValueChangeFinished = {
                onBandChangeFinished(index, pendingLevel)
            },
            valueRange = AudioEqualizerPolicy.MIN_GAIN_DB.toFloat()..AudioEqualizerPolicy.MAX_GAIN_DB.toFloat(),
            enabled = true,
            colors = appSliderColors(),
            interactionSource = bandInteractionSource,
            modifier = Modifier
                .weight(1f)
                .appFocusRing(interactionSource = bandInteractionSource)
                .semantics {
                    contentDescription = bandDescription
                    stateDescription = "$frequencyLabel $gainLabel"
                },
        )
        Spacer(Modifier.width(Spacing.s8))
        Text(
            text = gainLabel,
            style = MaterialTheme.typography.labelMedium.tabular(),
            color = appColors.textSecondary,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(min = AppSize.EqualizerGainLabelMinWidth),
        )
    }
}

private fun equalizerPresetLabelRes(preset: EqualizerPreset): Int = when (preset) {
    EqualizerPreset.FLAT -> R.string.player_eq_preset_flat
    EqualizerPreset.ROCK -> R.string.player_eq_preset_rock
    EqualizerPreset.POP -> R.string.player_eq_preset_pop
    EqualizerPreset.CLASSICAL -> R.string.player_eq_preset_classical
    EqualizerPreset.BASS_BOOST -> R.string.player_eq_preset_bass_boost
    EqualizerPreset.CUSTOM -> R.string.player_eq_preset_custom
}
