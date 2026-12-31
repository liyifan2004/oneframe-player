/*
[INPUT]: 依赖 Compose foundation（background、border、layout（含 padding）、rememberScrollState、selectableGroup、verticalScroll）、foundation.shape、Material3.Text、runtime（Composable、getValue、mutableFloatStateOf、remember、setValue）、ui（Alignment、Modifier、clip、res.stringResource、semantics.contentDescription/heading/semantics、text.style.TextAlign）、domain（PlaybackSpeedPolicy、PlayerControlMath）、ui.components（AppButton、AppButtonVariant、AppSlider、AppSliderOptions、ChoiceChip、AppShapeControl）、ui.theme（AppComponentTokens、AppRadii、AppSpacing、AppTextStyles、Spacing、appDesignPalette、tabular）、同包 PlayerPressRepeat.Options、Modifier.seekPressRepeat 与 R.string.player_* 资源
[OUTPUT]: 导出 internal 数据类 PlayerSpeedSheetState（当前倍速读取、预览、提交与关闭回调）与 internal 可组合 PlayerSpeedSheetContent（倍速专属面板：固定 PlayerSheetHeader 标题 + 恢复 1.0× 行尾按钮 + 关闭 ×、大号当前倍速、0.25×–4.0× 步进 0.05 滑杆、−/+ 微调按钮（长按加速连续）、4×2 均分网格的 48dp 常用档位芯片（选中只换描边不改宽度，去掉勾选图标））
[POS]: ui/player 的倍速专属底部面板内容，由 PlayerSheets.kt 的 PlayerSpeedSheetHost 调用。只负责倍速选择：标题与关闭 × 固定在滚动区之外，滑杆与微调实时预览播放器倍速并在松手/单次选择时提交持久化；「倍速生效范围」与「保持音高」仍留在播放设置面板。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.PlaybackSpeedPolicy
import com.liyifan.oneframe.domain.PlayerControlMath
import com.liyifan.oneframe.ui.components.AppButton
import com.liyifan.oneframe.ui.components.AppButtonVariant
import com.liyifan.oneframe.ui.components.AppShapeControl
import com.liyifan.oneframe.ui.components.AppSlider
import com.liyifan.oneframe.ui.components.AppSliderOptions
import com.liyifan.oneframe.ui.components.ChoiceChip
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.tabular
import kotlin.math.abs

private const val SPEED_SLIDER_STEPS: Int = 74
private const val SPEED_EPSILON: Float = 0.005f
private const val SPEED_PRESET_GRID_COLUMNS: Int = 4

internal data class PlayerSpeedSheetState(
    val currentSpeed: () -> Float,
    val onSpeedPreview: (Float) -> Unit,
    val onSpeedCommit: (Float) -> Unit,
    val onSpeedDismiss: () -> Unit,
)

@Composable
internal fun PlayerSpeedSheetContent(
    currentSpeed: Float,
    onSpeedPreview: (Float) -> Unit,
    onSpeedCommit: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onClose: () -> Unit = {},
) {
    var draftSpeed by remember {
        mutableFloatStateOf(PlaybackSpeedPolicy.snapToFineStep(currentSpeed))
    }

    fun selectSpeed(nextSpeed: Float, commit: Boolean) {
        val snapped = PlaybackSpeedPolicy.snapToFineStep(nextSpeed)
        if (snapped != draftSpeed) {
            draftSpeed = snapped
            onSpeedPreview(snapped)
        }
        if (commit) {
            onSpeedCommit(snapped)
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        PlayerSheetHeader(
            title = stringResource(R.string.player_playback_speed),
            onClose = onClose,
            slots = PlayerSheetHeaderSlots(
                trailing = if (abs(draftSpeed - 1f) > SPEED_EPSILON) {
                    {
                        AppButton(
                            text = stringResource(R.string.player_speed_reset_one),
                            onClick = { selectSpeed(1f, commit = true) },
                            variant = AppButtonVariant.Ghost,
                        )
                    }
                } else {
                    null
                },
            ),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.sheetHorizontal)
                .padding(bottom = AppSpacing.sheetBottom),
        ) {
            SpeedValueText(draftSpeed)
            SpeedSlider(
                draftSpeed = draftSpeed,
                onValueChange = { raw -> selectSpeed(raw, commit = false) },
                onValueChangeFinished = { onSpeedCommit(draftSpeed) },
            )
            SpeedRangeLabels()
            Spacer(Modifier.height(Spacing.s12))
            SpeedStepButtons(
                onDecrease = { selectSpeed(draftSpeed - PlaybackSpeedPolicy.FINE_STEP, commit = false) },
                onIncrease = { selectSpeed(draftSpeed + PlaybackSpeedPolicy.FINE_STEP, commit = false) },
                onPressEnd = { selectSpeed(draftSpeed, commit = true) },
            )
            Spacer(Modifier.height(Spacing.s16))
            SpeedPresetChips(
                draftSpeed = draftSpeed,
                onSelect = { preset -> selectSpeed(preset, commit = true) },
            )
        }
    }
}

@Composable
private fun SpeedValueText(draftSpeed: Float) {
    Spacer(Modifier.height(Spacing.s4))
    Text(
        text = PlaybackSpeedPolicy.formatDisplay(draftSpeed),
        style = AppTextStyles.display.tabular(),
        color = appDesignPalette.textPrimary,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(Spacing.s4))
}

@Composable
private fun SpeedSlider(
    draftSpeed: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    val sliderDescription = stringResource(R.string.player_speed_slider_description)
    AppSlider(
        value = draftSpeed,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        options = AppSliderOptions(
            valueRange = PlaybackSpeedPolicy.MIN_SPEED..PlaybackSpeedPolicy.MAX_SPEED,
            steps = SPEED_SLIDER_STEPS,
            contentDescription = sliderDescription,
            onValueChangeFinished = onValueChangeFinished,
        ),
    )
}

@Composable
private fun SpeedRangeLabels() {
    val palette = appDesignPalette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.s4),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = PlaybackSpeedPolicy.formatDisplay(PlaybackSpeedPolicy.MIN_SPEED),
            style = AppTextStyles.caption.tabular(),
            color = palette.textTertiary,
        )
        Text(
            text = PlaybackSpeedPolicy.formatDisplay(PlaybackSpeedPolicy.MAX_SPEED),
            style = AppTextStyles.caption.tabular(),
            color = palette.textTertiary,
        )
    }
}

@Composable
private fun SpeedStepButtons(
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    onPressEnd: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
    ) {
        SpeedStepButton(
            symbol = "\u2212",
            label = stringResource(R.string.player_speed_step_decrease),
            modifier = Modifier.weight(1f),
            onClick = onDecrease,
            onPressEnd = onPressEnd,
        )
        SpeedStepButton(
            symbol = "+",
            label = stringResource(R.string.player_speed_step_increase),
            modifier = Modifier.weight(1f),
            onClick = onIncrease,
            onPressEnd = onPressEnd,
        )
    }
}

@Composable
private fun SpeedPresetChips(
    draftSpeed: Float,
    onSelect: (Float) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
    ) {
        PlaybackSpeedPolicy.QUICK_PRESETS.chunked(SPEED_PRESET_GRID_COLUMNS).forEach { rowPresets ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
            ) {
                rowPresets.forEach { preset ->
                    ChoiceChip(
                        text = PlaybackSpeedPolicy.formatDisplay(preset),
                        selected = abs(preset - draftSpeed) < SPEED_EPSILON,
                        onClick = { onSelect(preset) },
                        selectedMark = false,
                        minHeight = AppComponentTokens.TouchTarget,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
                repeat(SPEED_PRESET_GRID_COLUMNS - rowPresets.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SpeedStepButton(
    symbol: String,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onPressEnd: () -> Unit,
) {
    val palette = appDesignPalette
    Box(
        modifier = modifier
            .height(AppComponentTokens.TouchTarget)
            .clip(AppShapeControl)
            .background(palette.surfaceSunken)
            .border(
                width = AppComponentTokens.HairlineWidth,
                color = palette.borderControl,
                shape = AppShapeControl,
            )
            .seekPressRepeat(
                enabled = true,
                onClickLabel = label,
                focusCornerRadius = AppRadii.control,
                onClick = onClick,
                options = PlayerPressRepeat.Options(
                    onPressEnd = onPressEnd,
                    delayMs = PlayerControlMath.SPEED_STEP_REPEAT_DELAY_MS,
                    intervalMs = { repeatIndex ->
                        PlayerControlMath.speedStepRepeatIntervalMs(repeatIndex)
                    },
                ),
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = symbol,
            style = AppTextStyles.title.tabular(),
            color = palette.textPrimary,
        )
    }
}
