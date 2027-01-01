/*
[INPUT]: 依赖 Compose foundation（background、interaction.MutableInteractionSource、layout（Arrangement/Box/Column/ExperimentalLayoutApi/FlowRow/Row/Spacer/fillMaxWidth/height/heightIn/padding/width/widthIn）、rememberScrollState、selection.toggleable、shape.CircleShape、verticalScroll）、Material3（HorizontalDivider/Surface/Text）、runtime（Composable/LaunchedEffect/getValue/mutableFloatStateOf/mutableIntStateOf/remember/setValue）、ui（Alignment/Modifier/draw.alpha/focus.focusProperties/graphics.Brush/platform.LocalResources/platform.testTag/res.stringResource/semantics（clearAndSetSemantics/contentDescription/heading/semantics/stateDescription）/text.style.TextAlign/text.style.TextOverflow）、domain（VolumeGainPolicy/AudioEqualizerPolicy/EqualizerPreset）、ui.components（AppRuler/AppRulerMajorTick/AppRulerOptions/AppSlider/AppSliderOptions/AppSwitch/HapticTier/LocalAppHaptics）、ui.theme（AppComponentTokens/AppRadii/AppSize/AppSpacing/AppTextStyles/Spacing/appDesignPalette/rememberAppFocusIndication/tabular/withOverlayAlpha）、java.util.Locale、kotlin.math.roundToInt、R.string.player_* 资源与同包 PlayerSheetHeader/PlayerSheetHeaderSlots/PlayerSheetRowTrailing/SheetTextAction
[OUTPUT]: 导出 VOLUME_SHEET_CONTENT_TEST_TAG、VOLUME_SHEET_SCROLL_HINT_TEST_TAG 与 VolumeSheetContent（音量弹层内容：固定 PlayerSheetHeader 标题 + 说明副标题 + 标题行行尾同排定宽当前百分比槽与定宽软件增益徽标槽（>100% 显现，隐藏态保留占位并清空语义，二者同处标题行垂直居中）+ 关闭 ×，头部不绘制 1dp 分隔线；固定头部下方为可滚动内容区（weight(1f, fill=false) + 底部 32dp surface 渐隐滚动提示仅在 canScrollForward 时显示）：整行可点 AppSwitch 均衡器开关行（单一 Role.Switch 语义节点、SELECT 触觉）+ AppRuler 音量刻度尺 0–300% 步长 5%、次刻度 25%、圆形主刻度标签 0–300 每 50%、每 5% 轻震与 50% 倍数强震、100% 阈值边界标记（boundaryValue，2dp×28dp textSecondary）+ 左对齐定宽增益/范围说明 + 开启均衡器后的预设芯片与 5 段 AppSlider 频段滑杆（-15..+15 dB 每 1 dB 离散、0 dB 磁吸 ±1 dB 与 0 dB 强震/其余轻震、0 dB 中心刻度线绘制在轨道下并外伸滑块上下、双击归零；拖动预览松手提交）+ 系统音量说明与完成按钮）与文件内私有组件
[POS]: ui/player 弹层集合的音量调节层。顶部共享 PlayerSheetHeader 与倍速/定时面板同款头部（标题行行尾依次为当前百分比与软件增益徽标，百分比槽宽按最宽「300%」预留、可见文本填满槽宽、徽标始终占位仅切透明度，二者同排且拖动/跨 100% 零重排）。音量刻度尺与均衡器频段滑杆统一走自建设计组件（AppRuler/AppSlider/AppSwitch），音量值、软件增益与持久化回调不变；100% 刻度以更长 textSecondary 阈值线标记软件增益边界，增益说明左对齐到内容左缘避开 300% 刻度端；均衡器开关整行 toggleable 与软件设置 SwitchRow 一致，AppSwitch 清空语义并禁止焦点停靠；频段滑杆多段同屏对照并保留预设归属、预览与提交逻辑。底部安全区由宿主 appSheetWindowInsets 提供，内容不叠加 navigationBarsPadding。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AudioEqualizerPolicy
import com.liyifan.oneframe.domain.EqualizerPreset
import com.liyifan.oneframe.domain.VolumeGainPolicy
import com.liyifan.oneframe.ui.components.AppRuler
import com.liyifan.oneframe.ui.components.AppRulerMajorTick
import com.liyifan.oneframe.ui.components.AppRulerOptions
import com.liyifan.oneframe.ui.components.AppSlider
import com.liyifan.oneframe.ui.components.AppSliderOptions
import com.liyifan.oneframe.ui.components.AppSwitch
import com.liyifan.oneframe.ui.components.ChoiceChip
import com.liyifan.oneframe.ui.components.HapticTier
import com.liyifan.oneframe.ui.components.LocalAppHaptics
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppDesignPalette
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSize
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndication
import com.liyifan.oneframe.ui.theme.tabular
import com.liyifan.oneframe.ui.theme.withOverlayAlpha
import java.util.Locale
import kotlin.math.roundToInt

internal const val VOLUME_SHEET_CONTENT_TEST_TAG: String = "volume_sheet_content"
internal const val VOLUME_SHEET_SCROLL_HINT_TEST_TAG: String = "volume_sheet_scroll_hint"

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
    val palette = appDesignPalette
    val resources = LocalResources.current
    var draftLevel by remember { mutableFloatStateOf(VolumeGainPolicy.clampLevel(level)) }
    LaunchedEffect(level) {
        draftLevel = VolumeGainPolicy.clampLevel(level)
    }
    val boosted = draftLevel > VolumeGainPolicy.DEFAULT_LEVEL

    fun selectLevel(nextLevel: Float, commit: Boolean) {
        val snapped = VolumeGainPolicy.snapToKeyLevel(nextLevel)
        if (snapped != draftLevel) {
            draftLevel = snapped
            onLevelChange(snapped)
        }
        if (commit) {
            onCommit(snapped)
        }
    }

    val rulerDescription = stringResource(R.string.player_volume_slider_description)
    val rulerOptions = AppRulerOptions(
        valueRange = VolumeGainPolicy.MIN_LEVEL..VolumeGainPolicy.MAX_LEVEL,
        step = VolumeGainPolicy.RULER_STEP,
        minorTickStep = VolumeGainPolicy.RULER_MINOR_TICK_STEP,
        majorTicks = VolumeGainPolicy.RULER_MAJOR_LEVELS.map { tickLevel ->
            AppRulerMajorTick(
                value = tickLevel,
                label = VolumeGainPolicy.percentLabel(tickLevel).removeSuffix("%"),
                contentDescription = VolumeGainPolicy.percentLabel(tickLevel),
            )
        },
        strongHapticValues = VolumeGainPolicy.RULER_STRONG_LEVELS,
        circularLabels = true,
        contentDescription = rulerDescription,
        valueDescription = { value ->
            resources.getString(R.string.player_hud_volume, VolumeGainPolicy.percentLabel(value))
        },
        onValueChangeFinished = { selectLevel(draftLevel, commit = true) },
        boundaryValue = VolumeGainPolicy.DEFAULT_LEVEL,
    )
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(VOLUME_SHEET_CONTENT_TEST_TAG),
    ) {
        PlayerSheetHeader(
            title = stringResource(R.string.player_playback_volume),
            subtitle = stringResource(R.string.player_volume_description),
            onClose = onDismiss,
            slots = PlayerSheetHeaderSlots(
                row = PlayerSheetRowTrailing(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            VolumeCurrentValueLabel(level = draftLevel)
                            Spacer(Modifier.width(Spacing.s8))
                            VolumeGainBadge(boosted = boosted)
                        }
                    },
                ),
                showDivider = false,
            ),
        )
        Spacer(Modifier.height(AppSpacing.blockGap))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(
                        start = AppSpacing.sheetHorizontal,
                        end = AppSpacing.sheetHorizontal,
                        bottom = AppSpacing.sheetBottom,
                    ),
            ) {
                // 均衡器开关固定紧邻标题区，保证打开音量面板即可看到均衡器入口；预设与频段滑杆在其下方按需展开。
                EqualizerHeader(
                    supported = equalizerSupported,
                    enabled = equalizerEnabled,
                    onEnabledChange = onEqualizerEnabledChange,
                )
                Spacer(Modifier.height(AppSpacing.sectionGap))
                AppRuler(
                    value = draftLevel,
                    onValueChange = { value -> selectLevel(value, commit = false) },
                    modifier = Modifier.fillMaxWidth(),
                    options = rulerOptions,
                )
                Spacer(Modifier.height(Spacing.s8))
                VolumeGainInfo(boosted = boosted, level = draftLevel)
                if (equalizerSupported && equalizerEnabled) {
                    Spacer(Modifier.height(AppSpacing.blockGap))
                    HorizontalDivider(color = palette.borderHairline)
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
                        style = AppTextStyles.micro,
                        color = palette.textTertiary,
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
            if (scrollState.canScrollForward) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(AppSize.ScrollHintFadeHeight)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    palette.surface.withOverlayAlpha(0f),
                                    palette.surface,
                                ),
                            ),
                        )
                        .testTag(VOLUME_SHEET_SCROLL_HINT_TEST_TAG),
                )
            }
        }
    }
}

/** 标题行右侧当前百分比：槽宽恒按最宽「300%」预留，可见文本填满槽宽并右对齐，数值变化不改变任何边界。 */
@Composable
private fun VolumeCurrentValueLabel(level: Float) {
    val palette = appDesignPalette
    val style = AppTextStyles.heading.tabular()
    Box {
        Text(
            text = VolumeGainPolicy.percentLabel(VolumeGainPolicy.MAX_LEVEL),
            style = style,
            color = palette.accent,
            maxLines = 1,
            modifier = Modifier
                .alpha(0f)
                .clearAndSetSemantics { },
        )
        Text(
            text = VolumeGainPolicy.percentLabel(level),
            style = style,
            color = palette.accent,
            maxLines = 1,
            textAlign = TextAlign.End,
            modifier = Modifier.matchParentSize(),
        )
    }
}

/** 软件增益徽标：>100% 显现，≤100% 仅切透明度并清空语义，保留布局占位避免头部重排。 */
@Composable
private fun VolumeGainBadge(boosted: Boolean) {
    val palette = appDesignPalette
    Surface(
        shape = CircleShape,
        color = palette.surfaceSunken,
        modifier = Modifier
            .alpha(if (boosted) 1f else 0f)
            .then(if (boosted) Modifier else Modifier.clearAndSetSemantics { }),
    ) {
        Text(
            text = stringResource(R.string.player_volume_software_gain),
            style = AppTextStyles.micro,
            color = palette.textSecondary,
            modifier = Modifier.padding(horizontal = Spacing.s8, vertical = Spacing.s4),
        )
    }
}

/** 增益／范围说明：左对齐到内容左缘（避开 300% 刻度端），槽宽恒为最宽文案宽度，切换内容不改变边界。 */
@Composable
private fun VolumeGainInfo(boosted: Boolean, level: Float) {
    val palette = appDesignPalette
    val style = AppTextStyles.label.tabular()
    val gainText = if (boosted) {
        stringResource(
            R.string.player_volume_gain_format,
            String.format(Locale.US, "%.2f", level),
        )
    } else {
        stringResource(R.string.player_volume_standard_range)
    }
    val widestGainText = stringResource(
        R.string.player_volume_gain_format,
        String.format(Locale.US, "%.2f", VolumeGainPolicy.MAX_LEVEL),
    )
    val standardRangeText = stringResource(R.string.player_volume_standard_range)
    Box {
        Text(
            text = widestGainText,
            style = style,
            color = palette.textSecondary,
            maxLines = 1,
            modifier = Modifier
                .alpha(0f)
                .clearAndSetSemantics { },
        )
        Text(
            text = standardRangeText,
            style = style,
            color = palette.textSecondary,
            maxLines = 1,
            modifier = Modifier
                .alpha(0f)
                .clearAndSetSemantics { },
        )
        Text(
            text = gainText,
            style = style,
            color = if (boosted) palette.textPrimary else palette.textSecondary,
            maxLines = 1,
            textAlign = TextAlign.Start,
            modifier = Modifier.matchParentSize(),
        )
    }
}

@Composable
private fun EqualizerHeader(
    supported: Boolean,
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
) {
    val palette = appDesignPalette
    val haptics = LocalAppHaptics.current
    val equalizerSwitchDescription = stringResource(R.string.player_equalizer_switch_description)
    val interactionSource = remember { MutableInteractionSource() }
    val focusIndication = rememberAppFocusIndication(
        cornerRadius = AppRadii.card,
        drawPressOverlay = true,
    )
    val checked = enabled && supported
    val handleToggle: (Boolean) -> Unit = { next ->
        haptics.perform(HapticTier.SELECT)
        onEnabledChange(next)
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AppComponentTokens.TouchTarget)
                .toggleable(
                    value = checked,
                    enabled = supported,
                    interactionSource = interactionSource,
                    indication = focusIndication,
                    role = Role.Switch,
                    onValueChange = handleToggle,
                )
                .semantics { contentDescription = equalizerSwitchDescription },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EqualizerHeaderTexts(
                palette = palette,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(Spacing.s4))
            // AppSwitch 仍接收指针点击，但清空语义并禁止焦点停靠；整行 toggleable 是唯一开关语义与焦点节点。
            AppSwitch(
                checked = checked,
                onCheckedChange = onEnabledChange,
                enabled = supported,
                modifier = Modifier
                    .clearAndSetSemantics { }
                    .focusProperties { canFocus = false },
            )
        }
        if (!supported) {
            Spacer(Modifier.height(Spacing.s8))
            Text(
                text = stringResource(R.string.player_equalizer_unsupported),
                style = AppTextStyles.caption,
                color = palette.textTertiary,
            )
        }
    }
}

@Composable
private fun EqualizerHeaderTexts(
    palette: AppDesignPalette,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = stringResource(R.string.player_equalizer_title),
            style = AppTextStyles.item,
            color = palette.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(AppSpacing.tightGap))
        Text(
            text = stringResource(R.string.player_equalizer_description),
            style = AppTextStyles.caption,
            color = palette.textSecondary,
        )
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
    val palette = appDesignPalette
    val frequencyLabel = AudioEqualizerPolicy.customLabel(index)
    val gainLabel = AudioEqualizerPolicy.formatGain(level.toShort())
    val bandDescription = stringResource(
        R.string.player_equalizer_band_description,
        frequencyLabel,
    )
    var pendingLevel by remember(index) { mutableIntStateOf(level) }
    LaunchedEffect(level) {
        pendingLevel = level
    }
    val centerLevel = AudioEqualizerPolicy.BAND_CENTER_GAIN_DB.toInt()
    val sliderOptions = equalizerBandSliderOptions(
        bandDescription = bandDescription,
        onValueChangeFinished = { onBandChangeFinished(index, pendingLevel) },
        onDoubleTap = {
            pendingLevel = centerLevel
            onBandChange(index, centerLevel)
            onBandChangeFinished(index, centerLevel)
        },
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AppComponentTokens.TouchTarget),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = frequencyLabel,
            style = AppTextStyles.caption.tabular(),
            color = palette.textTertiary,
            modifier = Modifier.widthIn(min = AppSize.EqualizerFrequencyLabelMinWidth),
        )
        AppSlider(
            value = level.toFloat(),
            onValueChange = { raw ->
                val rounded = raw.roundToInt()
                pendingLevel = rounded
                onBandChange(index, rounded)
            },
            modifier = Modifier
                .weight(1f)
                .semantics {
                    stateDescription = "$frequencyLabel $gainLabel"
                },
            options = sliderOptions,
        )
        Spacer(Modifier.width(Spacing.s8))
        Text(
            text = gainLabel,
            style = AppTextStyles.label.tabular(),
            color = palette.textSecondary,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(min = AppSize.EqualizerGainLabelMinWidth),
        )
    }
}

private fun equalizerBandSliderOptions(
    bandDescription: String,
    onValueChangeFinished: () -> Unit,
    onDoubleTap: () -> Unit,
): AppSliderOptions = AppSliderOptions(
    valueRange = AudioEqualizerPolicy.MIN_GAIN_DB.toFloat()..AudioEqualizerPolicy.MAX_GAIN_DB.toFloat(),
    steps = AudioEqualizerPolicy.BAND_SLIDER_STEPS,
    onValueChangeFinished = onValueChangeFinished,
    contentDescription = bandDescription,
    centerTickValue = AudioEqualizerPolicy.BAND_CENTER_GAIN_DB,
    magneticAnchors = listOf(AudioEqualizerPolicy.BAND_CENTER_GAIN_DB),
    magneticRange = AudioEqualizerPolicy.BAND_MAGNETIC_RANGE_DB,
    strongHapticValues = listOf(AudioEqualizerPolicy.BAND_CENTER_GAIN_DB),
    onDoubleTap = onDoubleTap,
)

private fun equalizerPresetLabelRes(preset: EqualizerPreset): Int = when (preset) {
    EqualizerPreset.FLAT -> R.string.player_eq_preset_flat
    EqualizerPreset.ROCK -> R.string.player_eq_preset_rock
    EqualizerPreset.POP -> R.string.player_eq_preset_pop
    EqualizerPreset.CLASSICAL -> R.string.player_eq_preset_classical
    EqualizerPreset.BASS_BOOST -> R.string.player_eq_preset_bass_boost
    EqualizerPreset.CUSTOM -> R.string.player_eq_preset_custom
}
