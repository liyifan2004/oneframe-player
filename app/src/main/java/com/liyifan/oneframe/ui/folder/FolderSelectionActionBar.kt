/*
[INPUT]: 依赖 Compose foundation（layout.Box/Modifier/size/semantics）、Compose runtime（Immutable）、Material3（Icon/Text）、ui.components（SelectionActionBar、SelectionActionBarButton、AppIconButton、AppIconButtonOptions、AppDropdownMenu、AppDropdownMenuItem）、semantics（stateDescription）、pluralStringResource/stringResource、ui.graphics.vector（ImageVector）、ui.theme（AppIconSize、AppIcons、AppTextStyles、appDesignPalette）与 R.string/R.plurals 的 folder_* 资源；依赖 domain.MediaSelectionSummary
[OUTPUT]: 导出 internal 可组合 FolderSelectionActionBar（基于 W0 SelectionActionBar 的目录多选底栏）
[POS]: ui/folder 的多选批量操作底栏。经 W0 SelectionActionBar 固定底部（高 56dp + 导航栏安全区，surface 底 + 顶部发丝线，数量 label 等宽数字 polite liveRegion 播报），主操作直出：收藏（SelectionActionBarButton）、标签（Sell 图标 AppIconButton 带说明与 stateDescription）、更多（MoreVert 触发器 + AppDropdownMenu）与移除（DeleteOutline danger 图标 AppIconButton）；低频操作收进更多菜单：单条重命名、全选/取消全选、标记为已播完（CheckCircle）、标记为未播放（RotateCcw）与隐藏（VisibilityOff），菜单关闭经 returnFocusRequester 归还焦点。所有图标按钮均经 W0 AppIconButton 携带必填 hint 与内建 TAP 触觉，栏高固定不随选择状态换行抖动。内部按职责拆为 SelectionFavoriteButton、SelectionTagsButton、SelectionMoreActionsMenu（持有菜单展开状态，经 SelectionMenuItems、SelectionOverflowActions 与各操作菜单项组合）、SelectionRemoveButton 与共享 SelectionMenuItem，FolderSelectionActionBar 只编排直出顺序。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.MediaSelectionSummary
import com.liyifan.oneframe.ui.components.AppDropdownMenu
import com.liyifan.oneframe.ui.components.AppDropdownMenuItem
import com.liyifan.oneframe.ui.components.AppIconButton
import com.liyifan.oneframe.ui.components.AppIconButtonOptions
import com.liyifan.oneframe.ui.components.SelectionActionBar
import com.liyifan.oneframe.ui.components.SelectionActionBarButton
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.appDesignPalette

@Composable
internal fun FolderSelectionActionBar(
    summary: MediaSelectionSummary,
    desiredFavorite: Boolean?,
    onToggleSelectAll: () -> Unit,
    onSetFavorite: (Boolean) -> Unit,
    onRequestRename: () -> Unit,
    onRequestTags: () -> Unit,
    onRequestMarkWatched: () -> Unit,
    onRequestMarkUnwatched: () -> Unit,
    onRequestHide: () -> Unit,
    onRequestRemove: () -> Unit,
    tagsFocusRequester: FocusRequester? = null,
    moreActionsFocusRequester: FocusRequester? = null,
) {
    val hasSelection = summary.selectedCount > 0
    val selectionCountTitle = pluralStringResource(
        R.plurals.folder_selected_count_title,
        summary.selectedCount,
        summary.selectedCount,
    )
    val moreMenuTriggerRequester = moreActionsFocusRequester ?: remember { FocusRequester() }
    SelectionActionBar(countText = selectionCountTitle) {
        SelectionFavoriteButton(
            desiredFavorite = desiredFavorite,
            enabled = hasSelection,
            onSetFavorite = onSetFavorite,
        )
        SelectionTagsButton(
            selectedCount = summary.selectedCount,
            enabled = hasSelection,
            onClick = onRequestTags,
            focusRequester = tagsFocusRequester,
        )
        SelectionMoreActionsMenu(
            summary = summary,
            moreMenuTriggerRequester = moreMenuTriggerRequester,
            actions = SelectionOverflowActions(
                onRequestRename = onRequestRename,
                onToggleSelectAll = onToggleSelectAll,
                onRequestMarkWatched = onRequestMarkWatched,
                onRequestMarkUnwatched = onRequestMarkUnwatched,
                onRequestHide = onRequestHide,
            ),
        )
        SelectionRemoveButton(
            selectedCount = summary.selectedCount,
            enabled = hasSelection,
            onClick = onRequestRemove,
        )
    }
}

@Composable
private fun SelectionFavoriteButton(
    desiredFavorite: Boolean?,
    enabled: Boolean,
    onSetFavorite: (Boolean) -> Unit,
) {
    if (desiredFavorite != null) {
        SelectionActionBarButton(
            icon = if (desiredFavorite) AppIcons.StarBorder else AppIcons.Star,
            hint = if (desiredFavorite) {
                stringResource(R.string.folder_favorite_selected)
            } else {
                stringResource(R.string.folder_unfavorite_selected)
            },
            onClick = { onSetFavorite(desiredFavorite) },
            enabled = enabled,
        )
    }
}

@Composable
private fun SelectionTagsButton(
    selectedCount: Int,
    enabled: Boolean,
    onClick: () -> Unit,
    focusRequester: FocusRequester?,
) {
    val tagsContentDescription = stringResource(R.string.folder_tags_content_description)
    val tagsStateDescription = pluralStringResource(
        R.plurals.folder_tags_selected_state_description,
        selectedCount,
        selectedCount,
    )
    AppIconButton(
        icon = AppIcons.Sell,
        hint = tagsContentDescription,
        onClick = onClick,
        modifier = Modifier
            .semantics { stateDescription = tagsStateDescription }
            .then(
                if (focusRequester != null) {
                    Modifier.focusRequester(focusRequester)
                } else {
                    Modifier
                },
            ),
        options = AppIconButtonOptions(
            enabled = enabled,
            iconSize = AppIconSize.control,
        ),
    )
}

@Immutable
private data class SelectionOverflowActions(
    val onRequestRename: () -> Unit,
    val onToggleSelectAll: () -> Unit,
    val onRequestMarkWatched: () -> Unit,
    val onRequestMarkUnwatched: () -> Unit,
    val onRequestHide: () -> Unit,
)

@Composable
private fun SelectionMoreActionsMenu(
    summary: MediaSelectionSummary,
    moreMenuTriggerRequester: FocusRequester,
    actions: SelectionOverflowActions,
) {
    var moreExpanded by remember { mutableStateOf(false) }
    Box {
        AppIconButton(
            icon = AppIcons.MoreVert,
            hint = stringResource(R.string.folder_more_actions),
            onClick = { moreExpanded = true },
            modifier = Modifier.focusRequester(moreMenuTriggerRequester),
            options = AppIconButtonOptions(iconSize = AppIconSize.control),
        )
        AppDropdownMenu(
            expanded = moreExpanded,
            onDismissRequest = { moreExpanded = false },
            returnFocusRequester = moreMenuTriggerRequester,
        ) {
            SelectionMenuItems(
                summary = summary,
                onDismiss = { moreExpanded = false },
                actions = actions,
            )
        }
    }
}

/** 更多菜单项的展示规格：菜单项由它统一渲染，不再为每项单独写一个组合函数。 */
private data class SelectionMenuItemSpec(
    val text: String,
    val icon: ImageVector,
    val stateDescriptionText: String?,
    val enabled: Boolean,
    val onClick: () -> Unit,
)

@Composable
private fun SelectionMenuItems(
    summary: MediaSelectionSummary,
    onDismiss: () -> Unit,
    actions: SelectionOverflowActions,
) {
    val hasSelection = summary.selectedCount > 0
    val selectAllLabel = stringResource(
        if (summary.allSelected) R.string.folder_deselect_all else R.string.folder_select_all,
    )
    val renameItem = if (hasSelection && summary.selectedCount == 1) {
        SelectionMenuItemSpec(
            text = stringResource(R.string.folder_rename_title_content_description),
            icon = AppIcons.Edit,
            stateDescriptionText = null,
            enabled = true,
            onClick = {
                onDismiss()
                actions.onRequestRename()
            },
        )
    } else {
        null
    }
    val items = listOfNotNull(
        renameItem,
        SelectionMenuItemSpec(
            text = selectAllLabel,
            icon = if (summary.allSelected) AppIcons.CheckBoxOutlineBlank else AppIcons.CheckBox,
            stateDescriptionText = selectAllLabel,
            enabled = summary.selectableCount > 0,
            onClick = {
                onDismiss()
                actions.onToggleSelectAll()
            },
        ),
    ) + selectionStateMenuItemSpecs(summary.selectedCount, hasSelection, onDismiss, actions)
    items.forEach { spec -> SelectionMenuItem(spec) }
}

/** 标记已播完、标记未播放与隐藏三项菜单规格：共用「文案 + 数量状态描述 + 动作」结构。 */
@Composable
private fun selectionStateMenuItemSpecs(
    selectedCount: Int,
    enabled: Boolean,
    onDismiss: () -> Unit,
    actions: SelectionOverflowActions,
): List<SelectionMenuItemSpec> {
    val watchedStateDescription = pluralStringResource(
        R.plurals.folder_mark_watched_selected_state_description,
        selectedCount,
        selectedCount,
    )
    val unwatchedStateDescription = pluralStringResource(
        R.plurals.folder_mark_unwatched_selected_state_description,
        selectedCount,
        selectedCount,
    )
    val hideStateDescription = pluralStringResource(
        R.plurals.folder_hide_selected_state_description,
        selectedCount,
        selectedCount,
    )
    return listOf(
        SelectionMenuItemSpec(
            text = stringResource(R.string.folder_mark_watched_content_description),
            icon = AppIcons.CheckCircle,
            stateDescriptionText = watchedStateDescription,
            enabled = enabled,
            onClick = {
                onDismiss()
                actions.onRequestMarkWatched()
            },
        ),
        SelectionMenuItemSpec(
            text = stringResource(R.string.folder_mark_unwatched_content_description),
            icon = AppIcons.RotateCcw,
            stateDescriptionText = unwatchedStateDescription,
            enabled = enabled,
            onClick = {
                onDismiss()
                actions.onRequestMarkUnwatched()
            },
        ),
        SelectionMenuItemSpec(
            text = stringResource(R.string.folder_hide_content_description),
            icon = AppIcons.VisibilityOff,
            stateDescriptionText = hideStateDescription,
            enabled = enabled,
            onClick = {
                onDismiss()
                actions.onRequestHide()
            },
        ),
    )
}

@Composable
private fun SelectionMenuItem(spec: SelectionMenuItemSpec) {
    val stateDescriptionText = spec.stateDescriptionText
    AppDropdownMenuItem(
        enabled = spec.enabled,
        modifier = if (stateDescriptionText != null) {
            Modifier.semantics { stateDescription = stateDescriptionText }
        } else {
            Modifier
        },
        text = {
            Text(
                text = spec.text,
                style = AppTextStyles.body,
            )
        },
        leadingIcon = {
            Icon(
                imageVector = spec.icon,
                contentDescription = null,
                modifier = Modifier.size(AppIconSize.control),
            )
        },
        onClick = spec.onClick,
    )
}

@Composable
private fun SelectionRemoveButton(
    selectedCount: Int,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val palette = appDesignPalette
    val removeStateDescription = pluralStringResource(
        R.plurals.folder_remove_selected_state_description,
        selectedCount,
        selectedCount,
    )
    AppIconButton(
        icon = AppIcons.DeleteOutline,
        hint = stringResource(R.string.folder_remove_content_description),
        onClick = onClick,
        modifier = Modifier.semantics { stateDescription = removeStateDescription },
        options = AppIconButtonOptions(
            enabled = enabled,
            iconSize = AppIconSize.control,
            tint = palette.danger,
        ),
    )
}
