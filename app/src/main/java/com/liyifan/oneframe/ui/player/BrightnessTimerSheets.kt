/*
[INPUT]: 依赖 Compose foundation（layout.Column/Row/Spacer/fillMaxWidth/height/heightIn/padding/width、rememberScrollState、verticalScroll）、Material3.Text、runtime（Composable、getValue、mutableIntStateOf、remember、setValue）、ui（Alignment、Modifier、platform.LocalResources、res.stringResource、text.style.TextOverflow）、R.string 的 player_sleep_timer_*、player_timer_* 资源、domain（SleepTimerOption、SleepTimerPolicy）、ui.components（AppRuler、AppRulerMajorTick、AppRulerOptions、AppSwitch）、ui.theme（AppComponentTokens、AppSpacing、AppTextStyles、Spacing、appDesignPalette、tabular）与同包 PlayerSheetHeader、PlayerSheetHeaderSlots、PlayerSheetRowTrailing
[OUTPUT]: 导出 SleepTimerSheetState（activeOption/activeCustomMinutes/remainingText）与 SleepTimerSheetContent（睡眠定时面板：固定 PlayerSheetHeader 标题「睡眠定时」+ 标题行右侧状态「关」/实时倒计时/播完停止 + 关闭 ×，头部不绘制 1dp 分隔线；内容区 0–120 分钟步长 1 的 AppRuler 刻度尺，主刻度标签 0/15/30/45/60/90/120 为 32dp 圆形可点按钮（1dp textTertiary 圆环），左侧已选区间高亮与刻度同一内缩原点，运行态游标按剩余时间显示（24:39 落在 24.65 分钟，不在整数吸附网格上），5 的倍数强震；拖到 0 取消、拖到大于 0 开始，开始与关闭只有刻度尺一个控制；独立「定时到本集结束」开关行）
[POS]: ui/player 弹层集合的定时层（亮度改为播放设置面板内联滑杆后已无亮度弹层）。倒计时文案由调用方经 SleepTimerSheetState.remainingText 从 PlayerSleepTimerCoordinator.remainingText 同一数据源传入，面板内随状态流每秒刷新；刻度尺拖动只更新本地草稿并标记编辑中，松手或点击标签时才提交 onSelectMinutes；未编辑且定时运行中时游标按 remainingText 解析的剩余分钟绘制（非整数吸附网格），编辑态恢复整数草稿；播完当前与定时分钟互斥，开关切换经 onEndOfCurrentChange 提交。底部安全区由宿主 appSheetWindowInsets 提供，内容不叠加 navigationBarsPadding。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.SleepTimerOption
import com.liyifan.oneframe.domain.SleepTimerPolicy
import com.liyifan.oneframe.ui.components.AppRuler
import com.liyifan.oneframe.ui.components.AppRulerMajorTick
import com.liyifan.oneframe.ui.components.AppRulerOptions
import com.liyifan.oneframe.ui.components.AppSwitch
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.tabular
import kotlin.math.roundToInt

private const val MILLIS_PER_MINUTE: Long = 60_000L
private const val TIMER_TEXT_PARTS_MIN: Int = 2
private const val TIMER_TEXT_PARTS_MAX: Int = 3
private const val SECONDS_PER_MINUTE: Int = 60
private const val MAX_CLOCK_FIELD: Int = 59
private const val MINUTES_PER_HOUR: Int = 60

/** 解析倒计时 mm:ss / h:mm:ss 为分钟浮点值（24:39 → 24.65）；非法返回 null。 */
internal fun parseSleepTimerRemainingMinutes(remainingText: String?): Float? {
    val parts = remainingText?.trim()?.split(':')
        ?.takeIf { it.size in TIMER_TEXT_PARTS_MIN..TIMER_TEXT_PARTS_MAX }
        ?: return null
    val numbers = parts.map { part -> part.toIntOrNull() ?: return null }
    val (hours, minutes, seconds) = if (numbers.size == TIMER_TEXT_PARTS_MIN) {
        Triple(0, numbers[0], numbers[1])
    } else {
        Triple(numbers[0], numbers[1], numbers[2])
    }
    if (hours < 0 || minutes !in 0..MAX_CLOCK_FIELD || seconds !in 0..MAX_CLOCK_FIELD) return null
    val totalMinutes = hours * MINUTES_PER_HOUR + minutes + seconds / SECONDS_PER_MINUTE.toFloat()
    return totalMinutes.coerceIn(0f, SleepTimerPolicy.RULER_MAX_MINUTES.toFloat())
}

/** 睡眠定时面板展示状态：activeOption 与 activeCustomMinutes 来自协调器状态，remainingText 来自同一倒计时状态流。 */
data class SleepTimerSheetState(
    val activeOption: SleepTimerOption? = null,
    val activeCustomMinutes: Int? = null,
    val remainingText: String? = null,
)

@Composable
fun SleepTimerSheetContent(
    state: SleepTimerSheetState,
    onSelectMinutes: (Int) -> Unit,
    onEndOfCurrentChange: (Boolean) -> Unit,
    onDismiss: () -> Unit = {},
) {
    val selectedMinutes = SleepTimerPolicy.rulerMinutesFor(state.activeOption, state.activeCustomMinutes)
    var draftMinutes by remember(selectedMinutes) { mutableIntStateOf(selectedMinutes) }
    var isEditing by remember(selectedMinutes) { mutableStateOf(false) }
    val endOfCurrentActive = state.activeOption == SleepTimerOption.END_OF_CURRENT
    val remainingMinutes = if (!isEditing && state.activeOption != null && !endOfCurrentActive) {
        parseSleepTimerRemainingMinutes(state.remainingText)
    } else {
        null
    }
    val displayMinutes = remainingMinutes ?: draftMinutes.toFloat()
    val runtimeRemainingText = if (remainingMinutes != null) state.remainingText else null
    fun commitDraft(minutes: Int) {
        val target = minutes.coerceIn(0, SleepTimerPolicy.RULER_MAX_MINUTES)
        val shouldApply = target != selectedMinutes || (endOfCurrentActive && target == 0)
        if (shouldApply) {
            onSelectMinutes(target)
        }
        isEditing = false
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        SleepTimerSheetHeader(
            state = state,
            draftMinutes = draftMinutes,
            isEditing = isEditing,
            onDismiss = onDismiss,
        )
        Spacer(Modifier.height(AppSpacing.sectionGap))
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
            SleepTimerRuler(
                value = displayMinutes,
                remainingText = runtimeRemainingText,
                onValueChange = { value ->
                    draftMinutes = value.roundToInt().coerceIn(0, SleepTimerPolicy.RULER_MAX_MINUTES)
                    isEditing = true
                },
                onValueChangeFinished = { commitDraft(draftMinutes) },
            )
            Spacer(Modifier.height(Spacing.s24))
            SleepTimerEndOfCurrentRow(
                checked = endOfCurrentActive,
                onCheckedChange = onEndOfCurrentChange,
            )
        }
    }
}

private data class SleepTimerStatus(
    val text: String,
    val active: Boolean,
)

private fun resolveSleepTimerStatus(
    state: SleepTimerSheetState,
    draftMinutes: Int,
    isEditing: Boolean,
    statusOff: String,
    endOfCurrentShort: String,
): SleepTimerStatus {
    val endOfCurrentActive = state.activeOption == SleepTimerOption.END_OF_CURRENT
    val editing = isEditing
    val selectedMinutes = SleepTimerPolicy.rulerMinutesFor(state.activeOption, state.activeCustomMinutes)
    val activeDurationFallback = if (state.activeOption != null && !endOfCurrentActive) {
        SleepTimerPolicy.formatRemaining(selectedMinutes * MILLIS_PER_MINUTE)
    } else {
        null
    }
    val text = when {
        editing -> if (draftMinutes == 0) {
            statusOff
        } else {
            SleepTimerPolicy.formatRemaining(draftMinutes * MILLIS_PER_MINUTE)
        }
        endOfCurrentActive -> endOfCurrentShort
        state.remainingText != null -> state.remainingText
        activeDurationFallback != null -> activeDurationFallback
        else -> statusOff
    }
    val active = when {
        editing -> draftMinutes > 0
        endOfCurrentActive -> true
        state.remainingText != null -> true
        activeDurationFallback != null -> true
        else -> false
    }
    return SleepTimerStatus(text = text, active = active)
}

@Composable
private fun SleepTimerSheetHeader(
    state: SleepTimerSheetState,
    draftMinutes: Int,
    isEditing: Boolean,
    onDismiss: () -> Unit,
) {
    val palette = appDesignPalette
    val status = resolveSleepTimerStatus(
        state = state,
        draftMinutes = draftMinutes,
        isEditing = isEditing,
        statusOff = stringResource(R.string.player_timer_status_off),
        endOfCurrentShort = stringResource(R.string.player_timer_end_of_current_short),
    )
    PlayerSheetHeader(
        title = stringResource(R.string.player_sleep_timer_title),
        subtitle = stringResource(R.string.player_sleep_timer_description),
        onClose = onDismiss,
        slots = PlayerSheetHeaderSlots(
            showDivider = false,
            row = PlayerSheetRowTrailing(
                title = {
                    Text(
                        text = status.text,
                        style = AppTextStyles.heading.tabular(),
                        color = if (status.active) palette.accent else palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            ),
        ),
    )
}

@Composable
private fun SleepTimerRuler(
    value: Float,
    remainingText: String?,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    val resources = LocalResources.current
    val rulerDescription = stringResource(R.string.player_timer_ruler_description)
    val valueOffLabel = stringResource(R.string.player_timer_ruler_value_off)
    val rulerOptions = AppRulerOptions(
        valueRange = 0f..SleepTimerPolicy.RULER_MAX_MINUTES.toFloat(),
        step = 1f,
        minorTickStep = SleepTimerPolicy.RULER_STRONG_STEP_MINUTES.toFloat(),
        majorTicks = SleepTimerPolicy.RULER_MAJOR_MINUTES.map { tickMinutes ->
            AppRulerMajorTick(
                value = tickMinutes.toFloat(),
                label = tickMinutes.toString(),
                contentDescription = if (tickMinutes == 0) {
                    valueOffLabel
                } else {
                    resources.getString(R.string.player_timer_ruler_value_minutes, tickMinutes)
                },
            )
        },
        strongHapticValues = SleepTimerPolicy.RULER_STRONG_MINUTES.map { it.toFloat() },
        circularLabels = true,
        contentDescription = rulerDescription,
        valueDescription = { descriptionValue ->
            if (remainingText != null) {
                resources.getString(R.string.player_timer_ruler_remaining, remainingText)
            } else if (descriptionValue.roundToInt() == 0) {
                valueOffLabel
            } else {
                resources.getString(R.string.player_timer_ruler_value_minutes, descriptionValue.roundToInt())
            }
        },
        onValueChangeFinished = onValueChangeFinished,
    )
    AppRuler(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        options = rulerOptions,
    )
}

@Composable
private fun SleepTimerEndOfCurrentRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val palette = appDesignPalette
    val title = stringResource(R.string.player_timer_end_of_current_row_title)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AppComponentTokens.TouchTarget)
            .padding(vertical = Spacing.s8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = AppTextStyles.item,
                color = palette.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(Spacing.s4))
            Text(
                text = stringResource(R.string.player_timer_end_of_current_row_desc),
                style = AppTextStyles.caption,
                color = palette.textSecondary,
            )
        }
        Spacer(Modifier.width(Spacing.s12))
        AppSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            contentDescription = title,
        )
    }
}
