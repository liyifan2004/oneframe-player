/*
[INPUT]: 依赖 Compose foundation（Arrangement、Box/Row/layout/LocalIndication/toggleable）、Material3（Icon、MaterialTheme、Text、LocalContentColor）、runtime（Composable、CompositionLocalProvider、getValue、mutableStateOf、remember、setValue）、ui.focus.FocusRequester/focusRequester、semantics（Role、stateDescription、semantics）、ui.res.stringResource/pluralStringResource、domain.TagSummary、ui.theme（AppIcons、AppIconSize、AppTextStyles、Spacing、appDesignPalette、rememberAppFocusIndication、tabular）、同包 AppDropdownMenu 与 ChoiceChip（appChipColors/appChipContainer/ChipContentRow/shouldShowChipSelectedMark/AppChipHeight/AppChipMinWidth）、TouchTargetLayout、LocalAppHaptics、HapticTier
[OUTPUT]: 导出共享 FilterToggleChip（开关型筛选芯片，enabled 参数与禁用态、toggleable Role.Switch、经 appChipColors/appChipContainer/ChipContentRow 与 ChoiceChip 共用选中态、勾选线索、36dp 高与 44dp 最小宽、触觉 SELECT）与 TagFilterChip（标签下拉筛选芯片，Role.Button，stateDescription 操作提示、全部标签与媒体数复数且计数使用 tabular() 等宽数字、FocusRequester 归还）
[POS]: ui/components 的跨页面筛选芯片共享组件。搜索/历史/收藏/目录页/队列弹层复用；FilterToggleChip 外层 TouchTargetLayout 承载 toggleable 语义与 48dp 触控热区，内层视觉完全委托 ChoiceChip 共享绘制与 ChipContentRow 保持 36dp 高（accentSoft 选中底、onAccentSoft 文字、accent 描边、16dp Check 勾选非颜色线索），焦点环只画焦点，按压覆盖层经 rememberAppPressIndication 只铺在芯片视觉盒内；TagFilterChip 以 Role.Button 调用 ChoiceChip，只暴露点击动作与 stateDescription 提示；菜单项文字 AppTextStyles.body、选中 Check 20dp accent、计数 AppTextStyles.caption 等宽数字；文案取自 strings_components 的 components_filter_* 资源。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.TagSummary
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndication
import com.liyifan.oneframe.ui.theme.rememberAppPressIndication
import com.liyifan.oneframe.ui.theme.tabular

/** 开关型筛选芯片：容器与配色委托 ChoiceChip 的 appChipColors/appChipContainer/ChipContentRow，语义为 Role.Switch，支持 enabled 禁用态。 */
@Composable
fun FilterToggleChip(
    text: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = AppShapeSmall,
    expand: Boolean = false,
    role: Role = Role.Switch,
    enabled: Boolean = true,
) {
    val cornerRadius = appFocusCornerRadiusFor(shape)
    val focusIndication = rememberAppFocusIndication(cornerRadius = cornerRadius, drawPressOverlay = false)
    val pressIndication = rememberAppPressIndication(cornerRadius = cornerRadius)
    val contentColor = appChipColors(selected = checked, enabled = enabled).content
    val showSelectedMark = shouldShowChipSelectedMark(selected = checked, enabled = enabled)
    val interactionSource = remember { MutableInteractionSource() }
    val haptics = LocalAppHaptics.current
    CompositionLocalProvider(
        LocalIndication provides focusIndication,
        LocalContentColor provides contentColor,
    ) {
        TouchTargetLayout(
            modifier = modifier
                .then(if (expand) Modifier.fillMaxWidth() else Modifier)
                .toggleable(
                    value = checked,
                    enabled = enabled,
                    role = role,
                    interactionSource = interactionSource,
                    indication = focusIndication,
                    onValueChange = { newValue ->
                        haptics.perform(HapticTier.SELECT)
                        onCheckedChange(newValue)
                    },
                ),
        ) {
            Box(
                modifier = Modifier
                    .appChipContainer(selected = checked, enabled = enabled, shape = shape)
                    .indication(
                        interactionSource = interactionSource,
                        indication = pressIndication,
                    )
                    .widthIn(min = AppChipMinWidth)
                    .heightIn(min = AppChipHeight)
                    .padding(horizontal = Spacing.s12, vertical = Spacing.s8),
                contentAlignment = Alignment.Center,
            ) {
                ChipContentRow(
                    showSelectedMark = showSelectedMark,
                    contentColor = contentColor,
                ) {
                    Text(
                        text = text,
                        style = AppTextStyles.label,
                        color = contentColor,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** 标签下拉筛选芯片：选中态显示「标签：名称」，菜单含全部标签与各标签媒体数，关闭后归还焦点。 */
@Composable
fun TagFilterChip(
    tags: List<TagSummary>,
    selectedTagId: Long?,
    onTagFilterChange: (Long?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectedTag = tags.firstOrNull { tag -> tag.id == selectedTagId }
    val chipText = if (selectedTag != null) {
        stringResource(R.string.components_filter_tag_label_selected, selectedTag.name)
    } else {
        stringResource(R.string.components_filter_tag_label)
    }
    val stateDescriptionText = stringResource(R.string.components_filter_tag_state_hint)
    val selectedDescription = stringResource(R.string.components_filter_selected)
    var menuExpanded by remember { mutableStateOf(false) }
    val triggerFocusRequester = remember { FocusRequester() }
    Box(modifier = modifier) {
        ChoiceChip(
            text = chipText,
            selected = selectedTag != null,
            onClick = { menuExpanded = true },
            role = Role.Button,
            modifier = Modifier
                .focusRequester(triggerFocusRequester)
                .semantics {
                    stateDescription = stateDescriptionText
                },
            shape = AppShapeSmall,
        )
        AppDropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            returnFocusRequester = triggerFocusRequester,
        ) {
            TagFilterMenuOption(
                text = stringResource(R.string.components_filter_all_tags),
                trailingText = null,
                selected = selectedTagId == null,
                selectedDescription = selectedDescription,
                onClick = {
                    menuExpanded = false
                    onTagFilterChange(null)
                },
            )
            tags.forEach { tag ->
                TagFilterMenuOption(
                    text = tag.name,
                    trailingText = pluralStringResource(
                        R.plurals.components_filter_tag_media_count,
                        tag.mediaCount,
                        tag.mediaCount,
                    ),
                    selected = tag.id == selectedTagId,
                    selectedDescription = selectedDescription,
                    onClick = {
                        menuExpanded = false
                        onTagFilterChange(tag.id)
                    },
                )
            }
        }
    }
}

@Composable
private fun TagFilterMenuOption(
    text: String,
    trailingText: String?,
    selected: Boolean,
    selectedDescription: String,
    onClick: () -> Unit,
) {
    val palette = appDesignPalette
    AppDropdownMenuItem(
        text = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = text,
                    style = AppTextStyles.body,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (trailingText != null) {
                    Spacer(Modifier.width(Spacing.s8))
                    Text(
                        text = trailingText,
                        style = AppTextStyles.caption.tabular(),
                        color = palette.textTertiary,
                    )
                }
            }
        },
        leadingIcon = {
            Box(
                modifier = Modifier.size(AppIconSize.control),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        imageVector = AppIcons.Check,
                        contentDescription = selectedDescription,
                        tint = palette.accent,
                        modifier = Modifier.size(AppIconSize.control),
                    )
                }
            }
        },
        onClick = onClick,
    )
}
