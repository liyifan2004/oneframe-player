/*
[INPUT]: 依赖 Compose foundation（layout）、Material3（Box/HorizontalDivider/Icon/Text/MaterialTheme）、runtime（mutableStateOf/remember/getValue/setValue）、semantics（stateDescription）、ui.focus（FocusRequester/focusRequester）、ui.res.stringResource 与 R.string.components_sort_* 共享排序资源、domain（MediaSortField、SortDirection）、ui.theme（AppIconSize、AppComponentTokens、AppIcons、AppTextStyles、Spacing、appDesignPalette）；菜单容器与菜单项复用同包 AppDropdownMenu/AppDropdownMenuItem，触发按钮复用同包 AppFocusIconButton
[OUTPUT]: 导出 AppSortMenu（排序图标按钮与六字段加升降序菜单，可选 footer 附加槽）及同包可组合标签映射 appSortFieldLabel、appSortDirectionLabel、appSortStateDescription
[POS]: ui/components 的共享排序菜单。搜索、收藏与目录三页唯一排序入口：48dp 排序图标按钮（24dp 图标、长按说明 tooltip）以 stateDescription 播报当前字段与方向，菜单经 AppDropdownMenu（surface + 1dp borderHairline + radiusControl、无投影）列出全部 MediaSortField 与 SortDirection（48dp 项、Check 20dp accent 高亮当前项、选中文案取 components_filter_selected、文字 body、右侧内边距与左侧前置图标列同宽对称），关闭后经 returnFocusRequester 把焦点归还触发按钮；全部可见文案取共享 components_sort_* 资源，只接受状态与回调，不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.MediaSortField
import com.liyifan.oneframe.domain.SortDirection
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

@Composable
internal fun appSortFieldLabel(field: MediaSortField): String = stringResource(
    when (field) {
        MediaSortField.NAME -> R.string.components_sort_field_name
        MediaSortField.NATURAL_DIGITS -> R.string.components_sort_field_natural_digits
        MediaSortField.ADDED_AT -> R.string.components_sort_field_added_at
        MediaSortField.DURATION -> R.string.components_sort_field_duration
        MediaSortField.SIZE -> R.string.components_sort_field_size
        MediaSortField.PROGRESS -> R.string.components_sort_field_progress
    },
)

@Composable
internal fun appSortDirectionLabel(direction: SortDirection): String = stringResource(
    when (direction) {
        SortDirection.ASC -> R.string.components_sort_direction_asc
        SortDirection.DESC -> R.string.components_sort_direction_desc
    },
)

@Composable
internal fun appSortStateDescription(
    field: MediaSortField,
    direction: SortDirection,
): String = stringResource(
    R.string.components_sort_state_description,
    appSortFieldLabel(field),
    appSortDirectionLabel(direction),
)

@Composable
internal fun AppSortMenu(
    sortField: MediaSortField,
    sortDirection: SortDirection,
    onSortFieldChange: (MediaSortField) -> Unit,
    onSortDirectionChange: (SortDirection) -> Unit,
    modifier: Modifier = Modifier,
    footer: (@Composable () -> Unit)? = null,
) {
    val palette = appDesignPalette
    var menuExpanded by remember { mutableStateOf(false) }
    val triggerFocusRequester = remember { FocusRequester() }
    val description = appSortStateDescription(sortField, sortDirection)
    val contentDescription = stringResource(R.string.components_sort_content_description)
    Box(modifier = modifier) {
        AppFocusIconButton(
            onClick = { menuExpanded = true },
            modifier = Modifier
                .size(AppComponentTokens.IconButtonSize)
                .heightIn(min = AppComponentTokens.TouchTarget)
                .focusRequester(triggerFocusRequester)
                .semantics { stateDescription = description },
            tooltip = contentDescription,
        ) {
            Icon(
                imageVector = AppIcons.Sort,
                contentDescription = contentDescription,
                tint = palette.textSecondary,
                modifier = Modifier.size(AppIconSize.nav),
            )
        }
        AppDropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            returnFocusRequester = triggerFocusRequester,
        ) {
            MediaSortField.entries.forEach { field ->
                AppSortMenuOption(
                    text = appSortFieldLabel(field),
                    selected = sortField == field,
                    onClick = {
                        menuExpanded = false
                        onSortFieldChange(field)
                    },
                )
            }
            HorizontalDivider(
                modifier = Modifier.padding(vertical = Spacing.s4),
                color = palette.borderHairline,
            )
            SortDirection.entries.forEach { direction ->
                AppSortMenuOption(
                    text = appSortDirectionLabel(direction),
                    selected = sortDirection == direction,
                    onClick = {
                        menuExpanded = false
                        onSortDirectionChange(direction)
                    },
                )
            }
            footer?.invoke()
        }
    }
}

@Composable
private fun AppSortMenuOption(
    text: String,
    selected: Boolean,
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
                )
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
                        contentDescription = stringResource(R.string.components_filter_selected),
                        tint = palette.accent,
                        modifier = Modifier.size(AppIconSize.control),
                    )
                }
            }
        },
        onClick = onClick,
        contentPadding = PaddingValues(
            start = Spacing.s12,
            end = AppComponentTokens.MenuItemLeadingSlotEndPadding,
            top = Spacing.s8,
            bottom = Spacing.s8,
        ),
    )
}
