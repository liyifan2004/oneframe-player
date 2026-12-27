/*
[INPUT]: 依赖 Compose Material3 MaterialTheme、foundation（selectable/selectableGroup/clickable/background/verticalScroll/rememberScrollState）、foundation.interaction.MutableInteractionSource、图标 AppIcons.Check/Remove/Add、ui.components.AppFocusIconButton、ui.theme（AppSpacing、Spacing、appColors、tabular）、ui.res（pluralStringResource、stringResource）、ui.semantics（heading、semantics、stateDescription）、R.string 与 plural 的 player_timer_* 资源、domain（SleepTimerOption、SleepTimerPolicy）与同包 PlayerSheetHeader/SheetTextAction
[OUTPUT]: 导出 SleepTimerSheetContent（固定 PlayerSheetHeader 标题 + 说明 + 关闭 ×，含可选 onDismiss）与文件内私有 SleepTimerOptionList/TimerOptionRow、CustomDurationSection、CustomStepButton
[POS]: ui/player 弹层集合的定时层（亮度改为播放设置面板内联滑杆后，亮度独立弹层与 stepBrightness 已删除）。顶部固定共享 PlayerSheetHeader（标题 + 说明副标题 + 关闭 ×，onDismiss 默认空操作）；定时弹层渲染 selectableGroup 内的可选中定时行与自定义时长标题行（经 rememberAppFocusIndicationForShape(extraSmall) 对齐形状焦点环，选中勾选图标仅装饰，不重复 contentDescription；自定义时长的选中 stateDescription 挂在可选 radio 标题行上并并入同一单选组；定时时长与自定义激活分钟数文案使用 tabular() 等宽数字）、自定义时长 −5/+5 步进（带当前分钟数 stateDescription）与开始按钮、强调色选中态与关闭定时操作；标题带 heading 语义，分钟数与自定义时长文案经 plurals 资源，全部文案取自字符串资源；关闭定时行作为非破坏性操作使用 textPrimary 而非 error。底部安全区由宿主 appSheetWindowInsets 提供，内容不叠加 navigationBarsPadding。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.SleepTimerOption
import com.liyifan.oneframe.domain.SleepTimerPolicy
import com.liyifan.oneframe.ui.components.AppFocusIconButton
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppList
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appColors
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndicationForShape
import com.liyifan.oneframe.ui.theme.tabular

@Composable
fun SleepTimerSheetContent(
    activeOption: SleepTimerOption?,
    onSelect: (SleepTimerOption?) -> Unit,
    activeCustomMinutes: Int? = null,
    onSelectCustom: (Int) -> Unit = {},
    onDismiss: () -> Unit = {},
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        PlayerSheetHeader(
            title = stringResource(R.string.player_sleep_timer_title),
            subtitle = stringResource(R.string.player_sleep_timer_description),
            onClose = onDismiss,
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
            SleepTimerOptionList(
                activeOption = activeOption,
                onSelect = onSelect,
                activeCustomMinutes = activeCustomMinutes,
                onSelectCustom = onSelectCustom,
            )
        }
    }
}

@Composable
private fun SleepTimerOptionList(
    activeOption: SleepTimerOption?,
    onSelect: (SleepTimerOption?) -> Unit,
    activeCustomMinutes: Int?,
    onSelectCustom: (Int) -> Unit,
) {
    val choices = listOf(
        SleepTimerOption.FIFTEEN to pluralStringResource(
            R.plurals.player_timer_minutes_format,
            15,
            15,
        ),
        SleepTimerOption.THIRTY to pluralStringResource(
            R.plurals.player_timer_minutes_format,
            30,
            30,
        ),
        SleepTimerOption.FORTY_FIVE to pluralStringResource(
            R.plurals.player_timer_minutes_format,
            45,
            45,
        ),
        SleepTimerOption.SIXTY to pluralStringResource(
            R.plurals.player_timer_minutes_format,
            60,
            60,
        ),
        SleepTimerOption.END_OF_CURRENT to stringResource(R.string.player_timer_end_of_current),
    )
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s4)) {
        Column(
            modifier = Modifier.selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(Spacing.s4),
        ) {
            choices.forEach { (option, title) ->
                TimerOptionRow(
                    title = title,
                    selected = activeOption == option,
                    onClick = { onSelect(option) },
                )
            }
            Spacer(Modifier.height(Spacing.s8))
            CustomDurationSection(
                active = activeOption == SleepTimerOption.CUSTOM,
                activeCustomMinutes = activeCustomMinutes,
                onSelectCustom = onSelectCustom,
            )
        }
        if (activeOption != null) {
            Spacer(Modifier.height(Spacing.s8))
            TimerOptionRow(
                title = stringResource(R.string.player_timer_off),
                selected = false,
                isDismiss = true,
                onClick = { onSelect(null) },
            )
        }
    }
}

private const val CUSTOM_STEP_MINUTES = 5

@Composable
private fun CustomDurationSection(
    active: Boolean,
    activeCustomMinutes: Int?,
    onSelectCustom: (Int) -> Unit,
) {
    var draftMinutes by remember(activeCustomMinutes) {
        mutableIntStateOf(activeCustomMinutes ?: SleepTimerPolicy.CUSTOM_DEFAULT_MINUTES)
    }
    val clampedDraft = SleepTimerPolicy.clampCustomMinutes(draftMinutes)
    val activeLabel = if (activeCustomMinutes != null) {
        pluralStringResource(
            R.plurals.player_timer_custom_active,
            activeCustomMinutes,
            activeCustomMinutes,
        )
    } else {
        null
    }
    val activeStateDescription = if (active && activeLabel != null) activeLabel else null
    val titleShape = MaterialTheme.shapes.extraSmall
    val titleInteractionSource = remember { MutableInteractionSource() }
    val titleFocusIndication = rememberAppFocusIndicationForShape(titleShape)
    val customMinutesLabel = stringResource(R.string.player_timer_custom_minutes, clampedDraft)
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(titleShape)
                .selectable(
                    selected = active,
                    interactionSource = titleInteractionSource,
                    indication = titleFocusIndication,
                    role = Role.RadioButton,
                    onClick = { onSelectCustom(clampedDraft) },
                )
                .heightIn(min = AppList.rowMinHeight)
                .semantics {
                    if (activeStateDescription != null) {
                        stateDescription = activeStateDescription
                    }
                }
                .padding(vertical = Spacing.s8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.player_timer_custom_title),
                style = MaterialTheme.typography.titleSmall,
                color = if (active) appColors.accent else appColors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            if (active && activeLabel != null) {
                Icon(
                    imageVector = AppIcons.Check,
                    contentDescription = null,
                    tint = appColors.accent,
                    modifier = Modifier.size(AppIconSize.s16),
                )
                Spacer(Modifier.size(Spacing.s4))
                Text(
                    text = activeLabel,
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = appColors.accent,
                )
            }
        }
        Spacer(Modifier.height(Spacing.s8))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CustomStepButton(
                icon = AppIcons.Remove,
                contentDescription = pluralStringResource(
                    R.plurals.player_timer_custom_decrease,
                    CUSTOM_STEP_MINUTES,
                    CUSTOM_STEP_MINUTES,
                ),
                stateDescription = customMinutesLabel,
                enabled = clampedDraft > SleepTimerPolicy.CUSTOM_MIN_MINUTES,
                onClick = {
                    draftMinutes = SleepTimerPolicy.clampCustomMinutes(clampedDraft - CUSTOM_STEP_MINUTES)
                },
            )
            Text(
                text = customMinutesLabel,
                style = MaterialTheme.typography.titleLarge.tabular(),
                color = if (active) appColors.accent else appColors.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            CustomStepButton(
                icon = AppIcons.Add,
                contentDescription = pluralStringResource(
                    R.plurals.player_timer_custom_increase,
                    CUSTOM_STEP_MINUTES,
                    CUSTOM_STEP_MINUTES,
                ),
                stateDescription = customMinutesLabel,
                enabled = clampedDraft < SleepTimerPolicy.CUSTOM_MAX_MINUTES,
                onClick = {
                    draftMinutes = SleepTimerPolicy.clampCustomMinutes(clampedDraft + CUSTOM_STEP_MINUTES)
                },
            )
        }
        Spacer(Modifier.height(Spacing.s8))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.player_timer_custom_hint),
                style = MaterialTheme.typography.bodySmall.tabular(),
                color = appColors.textTertiary,
                modifier = Modifier.weight(1f),
            )
            SheetTextAction(
                text = stringResource(R.string.player_timer_start),
                enabled = true,
                onClick = { onSelectCustom(clampedDraft) },
            )
        }
    }
}

@Composable
private fun CustomStepButton(
    icon: ImageVector,
    contentDescription: String,
    stateDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    AppFocusIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(AppComponentTokens.IconButtonSize)
            .clip(CircleShape)
            .background(if (enabled) appColors.surfaceElevated else appColors.surfaceHigh)
            .semantics { this.stateDescription = stateDescription },
        focusCornerRadius = AppComponentTokens.IconButtonCornerRadius,
        tooltip = contentDescription,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) appColors.textPrimary else appColors.textTertiary,
            modifier = Modifier.size(AppIconSize.s24),
        )
    }
}

@Composable
private fun TimerOptionRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    isDismiss: Boolean = false,
) {
    val shape = MaterialTheme.shapes.extraSmall
    val interactionSource = remember { MutableInteractionSource() }
    val focusIndication = rememberAppFocusIndicationForShape(shape)
    val interactionModifier = if (isDismiss) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = focusIndication,
            role = Role.Button,
            onClick = onClick,
        )
    } else {
        Modifier.selectable(
            selected = selected,
            interactionSource = interactionSource,
            indication = focusIndication,
            role = Role.RadioButton,
            onClick = onClick,
        )
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .then(interactionModifier)
            .heightIn(min = AppList.rowMinHeight)
            .padding(vertical = Spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.tabular(),
            color = when {
                isDismiss -> appColors.textPrimary
                selected -> appColors.accent
                else -> appColors.textPrimary
            },
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                imageVector = AppIcons.Check,
                contentDescription = null,
                tint = appColors.accent,
                modifier = Modifier.size(AppIconSize.s20),
            )
        }
    }
}
