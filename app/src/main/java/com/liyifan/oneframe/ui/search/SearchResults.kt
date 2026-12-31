/*
[INPUT]: 依赖 Compose foundation（BoxWithConstraints/LazyColumn/layout）、foundation Box、Material3（Icon/Text）、图标 AppIcons（Star/StarBorder/MoreVert/VisibilityOff）、ui.res.stringResource 与 R.string 搜索结果资源、runtime（remember/mutableStateOf）、focus（FocusRequester/focusRequester/focusRestorer）、LocalDensity；同包 SearchResultItem；data（MediaItemEntity、progressFraction）、domain（MediaType、MediaSearchPolicy）、ui.components（AppDropdownMenu、AppDropdownMenuItem、AppIconButton、AppIconButtonOptions、HighlightedText、MediaListRow、MediaRowStackPolicy、MediaTagChips、WatchStatusBadge）、ui.theme（appDesignPalette/AppSpacing/Spacing/AppTextStyles/tabular/AppIconSize/AppComponentTokens）
[OUTPUT]: 导出内部 SearchResultList 搜索结果列表；文件内私有 SearchResultRow（经共享 MediaListRow 渲染，已收藏标题旁显示星标，尾部更多菜单收纳收藏与隐藏）
[POS]: ui/search 的搜索结果列表渲染层。SearchResultRow 进度比例经 MediaWatchStatusPolicy.currentPlaybackPositionMs 与 HistoryPolicy.progressFraction 计算当前播放进度，状态徽标改用 PlaybackProgressBadge「播放到 时间」而不展示已播完标签；SearchResultList 接收当前查询词与 bottomInset，经共享 MediaRowStackPolicy 计算紧凑标志并传给 SearchResultRow；SearchResultRow 经共享 MediaListRow 渲染无描边平铺行，用共享 HighlightedText 高亮标题、文件名提示与位置标签中命中的查询词且不改字重，按结构化 isRootLocation 渲染根目录标签，仅文件名命中且与标题不同时在标题下展示文件名，标题旁显示 Star 收藏星标与「已收藏」描述，元信息仅显示类型，当前播放进度与标签芯片经共享行 FlowRow 换行；主体行点击 Role.Button，尾部单一 48dp 更多操作菜单收纳收藏与隐藏，不持有业务状态；文案取自字符串资源。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.progressFraction
import com.liyifan.oneframe.domain.MediaSearchPolicy
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.MediaWatchStatusPolicy
import com.liyifan.oneframe.ui.components.AppDropdownMenu
import com.liyifan.oneframe.ui.components.AppDropdownMenuItem
import com.liyifan.oneframe.ui.components.AppIconButton
import com.liyifan.oneframe.ui.components.AppIconButtonOptions
import com.liyifan.oneframe.ui.components.HighlightedText
import com.liyifan.oneframe.ui.components.MediaListRow
import com.liyifan.oneframe.ui.components.MediaRowStackPolicy
import com.liyifan.oneframe.ui.components.MediaTagChips
import com.liyifan.oneframe.ui.components.PlaybackProgressBadge
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.tabular

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun SearchResultList(
    items: List<SearchResultItem>,
    query: String,
    onPlayItem: (Long) -> Unit,
    onToggleFavorite: (MediaItemEntity) -> Unit,
    onHideItem: (MediaItemEntity) -> Unit,
    bottomInset: Dp = Spacing.none,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val availableWidthDp = (
            maxWidth.value - AppSpacing.screenHorizontal.value * 2f
            ).coerceAtLeast(0f)
        val stackActions = MediaRowStackPolicy.shouldStackActions(
            availableWidthDp = availableWidthDp,
            fontScale = LocalDensity.current.fontScale,
        )
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .focusRestorer(),
            contentPadding = PaddingValues(
                start = AppSpacing.screenHorizontal,
                end = AppSpacing.screenHorizontal,
                top = Spacing.s4,
                bottom = AppSpacing.screenBottom + bottomInset,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.s4),
        ) {
            items(
                items = items,
                key = { it.item.id },
                contentType = { "search-result" },
            ) { result ->
                SearchResultRow(
                    result = result,
                    query = query,
                    onClick = { onPlayItem(result.item.id) },
                    onToggleFavorite = { onToggleFavorite(result.item) },
                    onHide = { onHideItem(result.item) },
                    stackActions = stackActions,
                )
            }
        }
    }
}

@Composable
private fun SearchResultRow(
    result: SearchResultItem,
    query: String,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onHide: () -> Unit,
    stackActions: Boolean,
) {
    val palette = appDesignPalette
    val item = result.item
    var menuExpanded by remember { mutableStateOf(false) }
    val menuTriggerRequester = remember { FocusRequester() }
    val actionsLabel = stringResource(R.string.search_row_actions_format, item.title)
    val favoriteLabel = stringResource(
        if (item.isFavorite) {
            R.string.search_favorite_remove
        } else {
            R.string.search_favorite_add
        },
    )
    val hideLabel = stringResource(R.string.search_hide_media)
    val actionsMenu: @Composable () -> Unit = {
        Box {
            AppIconButton(
                icon = AppIcons.MoreVert,
                hint = actionsLabel,
                onClick = { menuExpanded = true },
                modifier = Modifier.focusRequester(menuTriggerRequester),
                options = AppIconButtonOptions(
                    tint = palette.textTertiary,
                ),
            )
            AppDropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                returnFocusRequester = menuTriggerRequester,
            ) {
                AppDropdownMenuItem(
                    modifier = Modifier.heightIn(min = AppComponentTokens.TouchTarget),
                    text = {
                        Text(
                            text = favoriteLabel,
                            style = AppTextStyles.body,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (item.isFavorite) AppIcons.Star else AppIcons.StarBorder,
                            contentDescription = null,
                            tint = if (item.isFavorite) palette.accent else palette.textSecondary,
                            modifier = Modifier.size(AppIconSize.control),
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onToggleFavorite()
                    },
                )
                AppDropdownMenuItem(
                    modifier = Modifier.heightIn(min = AppComponentTokens.TouchTarget),
                    text = {
                        Text(
                            text = hideLabel,
                            style = AppTextStyles.body,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = AppIcons.VisibilityOff,
                            contentDescription = null,
                            tint = palette.textSecondary,
                            modifier = Modifier.size(AppIconSize.control),
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onHide()
                    },
                )
            }
        }
    }
    val durationMs = item.durationMs
    val progressPositionMs = MediaWatchStatusPolicy.currentPlaybackPositionMs(
        positionMs = item.positionMs,
        durationMs = durationMs,
        lastPlayedAt = item.lastPlayedAt,
    )
    val hasProgress = progressPositionMs > 0L && durationMs > 0L
    val progress = item.progressFraction()
    val typeLabel = if (item.mediaType == MediaType.VIDEO) {
        stringResource(R.string.search_filter_video)
    } else {
        stringResource(R.string.search_filter_audio)
    }
    val metaText = stringResource(R.string.search_result_meta_type, typeLabel)
    val locationText = if (result.isRootLocation) {
        stringResource(R.string.search_location_root)
    } else {
        result.locationLabel
    }
    val showFileNameHint = remember(item.title, item.fileName, query) {
        item.fileName.isNotBlank() &&
            item.fileName != item.title &&
            MediaSearchPolicy.matchRanges(item.title, query).isEmpty() &&
            MediaSearchPolicy.matchRanges(item.fileName, query).isNotEmpty()
    }
    MediaListRow(
        title = item.title,
        uri = item.uri,
        mediaType = item.mediaType,
        onClick = onClick,
        durationMs = durationMs,
        progressFraction = progress,
        stackActions = stackActions,
        onClickLabel = stringResource(R.string.search_play_action),
        highlightQuery = query,
        titleAdornment = if (item.isFavorite) {
            {
                Spacer(Modifier.width(Spacing.s4))
                Icon(
                    imageVector = AppIcons.Star,
                    contentDescription = stringResource(R.string.search_favorite_indicator),
                    tint = palette.accent,
                    modifier = Modifier.size(AppIconSize.inline),
                )
            }
        } else {
            null
        },
        subtitle = {
            Column {
                if (showFileNameHint) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.search_result_filename_label),
                            style = AppTextStyles.caption,
                            color = palette.textTertiary,
                        )
                        Spacer(Modifier.width(Spacing.s4))
                        HighlightedText(
                            text = item.fileName,
                            query = query,
                            style = AppTextStyles.caption,
                            color = palette.textSecondary,
                            highlightColor = palette.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(Spacing.s4))
                }
                HighlightedText(
                    text = locationText,
                    query = query,
                    style = AppTextStyles.caption,
                    color = palette.textTertiary,
                    highlightColor = palette.accent,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        metadata = {
            Text(
                text = metaText,
                style = AppTextStyles.caption.tabular(),
                color = if (hasProgress) palette.textSecondary else palette.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        status = {
            PlaybackProgressBadge(
                positionMs = item.positionMs,
                durationMs = durationMs,
                lastPlayedAt = item.lastPlayedAt,
            )
        },
        tags = {
            MediaTagChips(tags = result.tags, onEditTags = null)
        },
        trailing = actionsMenu,
    )
}
