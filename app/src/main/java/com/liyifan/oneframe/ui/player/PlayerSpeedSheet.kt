/*
[INPUT]: 依赖 Compose foundation（layout.Column/Spacer/fillMaxWidth/height/padding、rememberScrollState、verticalScroll）、Material3.Text、runtime（Composable、getValue、mutableFloatStateOf、remember、setValue）、ui（Modifier、res.stringResource）、domain.PlaybackSpeedPolicy、ui.components（AppRuler、AppRulerMajorTick、AppRulerOptions）、ui.theme（AppSpacing、AppTextStyles、appDesignPalette、tabular）、同包 PlayerSheetHeader、PlayerSheetHeaderSlots、PlayerSheetRowTrailing 与 R.string.player_* 资源
[OUTPUT]: 导出 internal 数据类 PlayerSpeedSheetState（当前倍速读取、预览、提交与关闭回调）与 internal 可组合 PlayerSpeedSheetContent（倍速专属面板：固定 PlayerSheetHeader 标题「播放速度」+ 标题行右侧当前倍速（强调色）+ 说明副标题 + 关闭 ×；0.25×–4.0× 步进 0.05× 的 AppRuler 刻度尺，主刻度标签 0.5/1.0/1.5/2.0/2.5/3.0/3.5/4.0 为 32dp 圆形可点按钮（1dp textTertiary 圆环，与睡眠定时同组件外观）可点击跳值，0.5 的倍数强震；头部不绘制 1dp 分隔线，拖动实时预览并在松手提交，无档位胶囊堆与加减按钮）
[POS]: ui/player 的倍速专属底部面板内容，由 PlayerSheets.kt 的 PlayerSpeedSheetHost 调用。只负责倍速选择：标题与关闭 × 固定在滚动区之外，刻度尺拖动与标签点击实时预览播放器倍速并在松手/点击时提交持久化；「倍速生效范围」与「保持音高」仍留在播放设置面板。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.PlaybackSpeedPolicy
import com.liyifan.oneframe.ui.components.AppRuler
import com.liyifan.oneframe.ui.components.AppRulerMajorTick
import com.liyifan.oneframe.ui.components.AppRulerOptions
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.tabular

private const val SPEED_RULER_MINOR_TICK_STEP: Float = PlaybackSpeedPolicy.FINE_STEP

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
    val palette = appDesignPalette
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

    val rulerDescription = stringResource(R.string.player_speed_slider_description)
    val majorTicks = PlaybackSpeedPolicy.RULER_MAJOR_SPEEDS.map { speed ->
        val label = PlaybackSpeedPolicy.formatDisplay(speed)
        AppRulerMajorTick(value = speed, label = label, contentDescription = label)
    }
    val rulerOptions = AppRulerOptions(
        valueRange = PlaybackSpeedPolicy.MIN_SPEED..PlaybackSpeedPolicy.MAX_SPEED,
        step = PlaybackSpeedPolicy.FINE_STEP,
        minorTickStep = SPEED_RULER_MINOR_TICK_STEP,
        majorTicks = majorTicks,
        strongHapticValues = PlaybackSpeedPolicy.RULER_MAJOR_SPEEDS,
        circularLabels = true,
        contentDescription = rulerDescription,
        valueDescription = { value -> PlaybackSpeedPolicy.formatDisplay(value) },
        onValueChangeFinished = { selectSpeed(draftSpeed, commit = true) },
    )

    Column(modifier = modifier.fillMaxWidth()) {
        PlayerSheetHeader(
            title = stringResource(R.string.player_playback_speed),
            subtitle = stringResource(R.string.player_speed_sheet_description),
            onClose = onClose,
            slots = PlayerSheetHeaderSlots(
                showDivider = false,
                row = PlayerSheetRowTrailing(
                    title = {
                        Text(
                            text = PlaybackSpeedPolicy.formatDisplay(draftSpeed),
                            style = AppTextStyles.heading.tabular(),
                            color = palette.accent,
                        )
                    },
                ),
            ),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.sheetHorizontal)
                .padding(bottom = AppSpacing.sheetBottom),
        ) {
            Spacer(Modifier.height(AppSpacing.blockGap))
            AppRuler(
                value = draftSpeed,
                onValueChange = { value -> selectSpeed(value, commit = false) },
                modifier = Modifier.fillMaxWidth(),
                options = rulerOptions,
            )
        }
    }
}
