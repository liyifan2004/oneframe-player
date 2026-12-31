/*
[INPUT]: 依赖 Compose foundation（background、border、heightIn、布局）、Material3（HorizontalDivider、Icon、Text）、runtime.Composable、ui.focus（FocusRequester/focusRequester）、ui.graphics.Color、ui.res.stringResource 与 R.string.folder_*、playback_history_* 资源、ui.semantics.selected、图标 AppIcons（Check/DeleteOutline/MoreVert/Star/StarBorder/VisibilityOff/History）、domain.PlaybackHistoryPolicy、ui.components（AppDropdownMenu、AppDropdownMenuItem、AppIconButton、AppIconButtonOptions）、ui.theme（AppIconSize、AppComponentTokens、AppTextStyles、Spacing、appDesignPalette）、data.MediaItemEntity
[OUTPUT]: 导出 internal FolderMediaActionsMenu（含可选 onHide/onRequestRemove 直出隐藏与移除菜单项、可选 onPlaybackHistory 仅对正 mediaId 展示播放记录入口，onEditTags 与 onRequestRemove 均接收菜单关闭归还的触发 FocusRequester）、SelectionMarker（未选底色取 surfaceSunken）、MediaMoreActionsButton（可选 tint 覆盖默认 textTertiary）与 FavoriteToggleButton（均经 W0 AppIconButton 携带说明 hint，长按 400ms 出说明气泡并兼作无障碍描述）
[POS]: ui/folder 的媒体条目操作原子层。FolderMediaGridTile 与 FolderMediaItems 的 MediaListRow 共用 FolderMediaActionsMenu 呈现重命名标题/编辑标签/播放记录（仅正 mediaId）/收藏切换/隐藏/进入多选/移除菜单（统一 AppDropdownMenuItem、48dp 触达与关闭后归还触发节点，编辑标签与移除动作把归还 requester 透传给标签弹层与确认弹窗），文本统一 AppTextStyles.body，危险项移除置菜单末尾并以 borderHairline 发丝分隔线与上方分区隔离；并复用选中标记、更多操作按钮（默认 textTertiary，调用方可经可选 tint 指定覆盖色，与收藏星标未选态同深浅）与收藏星标按钮（已收藏 accent、未收藏 textTertiary），图标按钮统一 48dp 热区 / 40dp 视觉 / 20dp 图标；不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.PlaybackHistoryPolicy
import com.liyifan.oneframe.ui.components.AppDropdownMenu
import com.liyifan.oneframe.ui.components.AppDropdownMenuItem
import com.liyifan.oneframe.ui.components.AppIconButton
import com.liyifan.oneframe.ui.components.AppIconButtonOptions
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

@Composable
internal fun FolderMediaActionsMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    item: MediaItemEntity,
    returnFocusRequester: FocusRequester,
    onRename: (() -> Unit)?,
    onEditTags: ((FocusRequester) -> Unit)?,
    onToggleFavorite: () -> Unit,
    onEnterSelection: () -> Unit,
    onHide: (() -> Unit)? = null,
    onRequestRemove: ((FocusRequester) -> Unit)? = null,
    onPlaybackHistory: (() -> Unit)? = null,
) {
    AppDropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        returnFocusRequester = returnFocusRequester,
    ) {
        if (onRename != null) {
            AppDropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.folder_rename_title_content_description),
                        style = AppTextStyles.body,
                        color = appDesignPalette.textPrimary,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = AppIcons.Edit,
                        contentDescription = null,
                        tint = appDesignPalette.textSecondary,
                        modifier = Modifier.size(AppIconSize.control),
                    )
                },
                onClick = {
                    onDismissRequest()
                    onRename()
                },
            )
        }
        if (onEditTags != null) {
            AppDropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.folder_tags_content_description),
                        style = AppTextStyles.body,
                        color = appDesignPalette.textPrimary,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = AppIcons.Sell,
                        contentDescription = null,
                        tint = appDesignPalette.textSecondary,
                        modifier = Modifier.size(AppIconSize.control),
                    )
                },
                onClick = {
                    onDismissRequest()
                    onEditTags(returnFocusRequester)
                },
            )
        }
        if (onPlaybackHistory != null && PlaybackHistoryPolicy.isEntryAvailableForMedia(item.id)) {
            AppDropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.playback_history_entry),
                        style = AppTextStyles.body,
                        color = appDesignPalette.textPrimary,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = AppIcons.History,
                        contentDescription = null,
                        tint = appDesignPalette.textSecondary,
                        modifier = Modifier.size(AppIconSize.control),
                    )
                },
                modifier = Modifier.heightIn(min = AppComponentTokens.TouchTarget),
                onClick = {
                    onDismissRequest()
                    onPlaybackHistory()
                },
            )
        }
        AppDropdownMenuItem(
            text = {
                Text(
                    text = stringResource(
                        if (item.isFavorite) R.string.folder_favorite_remove else R.string.folder_favorite_add,
                    ),
                    style = AppTextStyles.body,
                    color = appDesignPalette.textPrimary,
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = if (item.isFavorite) AppIcons.Star else AppIcons.StarBorder,
                    contentDescription = null,
                    tint = if (item.isFavorite) appDesignPalette.accent else appDesignPalette.textSecondary,
                    modifier = Modifier.size(AppIconSize.control),
                )
            },
            onClick = {
                onDismissRequest()
                onToggleFavorite()
            },
        )
        if (onHide != null) {
            AppDropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.folder_hide_content_description),
                        style = AppTextStyles.body,
                        color = appDesignPalette.textPrimary,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = AppIcons.VisibilityOff,
                        contentDescription = null,
                        tint = appDesignPalette.textSecondary,
                        modifier = Modifier.size(AppIconSize.control),
                    )
                },
                modifier = Modifier.heightIn(min = AppComponentTokens.TouchTarget),
                onClick = {
                    onDismissRequest()
                    onHide()
                },
            )
        }
        AppDropdownMenuItem(
            text = {
                Text(
                    text = stringResource(R.string.folder_action_enter_selection),
                    style = AppTextStyles.body,
                    color = appDesignPalette.textPrimary,
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = AppIcons.CheckBox,
                    contentDescription = null,
                    tint = appDesignPalette.textSecondary,
                    modifier = Modifier.size(AppIconSize.control),
                )
            },
            onClick = {
                onDismissRequest()
                onEnterSelection()
            },
        )
        if (onRequestRemove != null) {
            HorizontalDivider(
                modifier = Modifier.padding(vertical = Spacing.s4),
                color = appDesignPalette.borderHairline,
            )
            AppDropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.folder_remove_content_description),
                        style = AppTextStyles.body,
                        color = appDesignPalette.danger,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = AppIcons.DeleteOutline,
                        contentDescription = null,
                        tint = appDesignPalette.danger,
                        modifier = Modifier.size(AppIconSize.control),
                    )
                },
                modifier = Modifier.heightIn(min = AppComponentTokens.TouchTarget),
                destructive = true,
                onClick = {
                    onDismissRequest()
                    onRequestRemove(returnFocusRequester)
                },
            )
        }
    }
}

@Composable
internal fun SelectionMarker(
    isSelected: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(AppComponentTokens.CheckboxSize)
            .clip(CircleShape)
            .background(
                if (isSelected) appDesignPalette.accent else appDesignPalette.surfaceSunken,
            )
            .border(
                width = AppComponentTokens.CheckboxBorderWidth,
                color = if (isSelected) appDesignPalette.accent else appDesignPalette.textSecondary,
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (isSelected) {
            Icon(
                imageVector = AppIcons.Check,
                contentDescription = null,
                tint = appDesignPalette.onAccent,
                modifier = Modifier.size(AppIconSize.inline),
            )
        }
    }
}

@Composable
internal fun MediaMoreActionsButton(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    options: AppIconButtonOptions = AppIconButtonOptions(),
) {
    val description = stringResource(R.string.folder_more_actions_title_format, title)
    val resolvedOptions = if (options.tint == null) {
        options.copy(tint = appDesignPalette.textTertiary)
    } else {
        options
    }
    AppIconButton(
        icon = AppIcons.MoreVert,
        hint = description,
        onClick = onClick,
        modifier = if (focusRequester != null) {
            modifier.focusRequester(focusRequester)
        } else {
            modifier
        },
        options = resolvedOptions,
    )
}

@Composable
internal fun FavoriteToggleButton(
    title: String,
    isFavorite: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val favoriteDescription = stringResource(
        if (isFavorite) {
            R.string.folder_favorite_remove_title_format
        } else {
            R.string.folder_favorite_add_title_format
        },
        title,
    )
    AppIconButton(
        icon = if (isFavorite) AppIcons.Star else AppIcons.StarBorder,
        hint = favoriteDescription,
        onClick = onClick,
        modifier = modifier,
        options = AppIconButtonOptions(
            selected = isFavorite,
            tint = if (isFavorite) appDesignPalette.accent else appDesignPalette.textTertiary,
        ),
    )
}
