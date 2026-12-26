/*
[INPUT]: 依赖 Compose foundation（BorderStroke/布局）、Material3（Icon/Text）、ui.components（AppClickableSurface、AppShapeSmall、AppTextButton、ChoiceChip、FilterToggleChip、TagFilterChip）、semantics（stateDescription/contentDescription）、TextOverflow、stringResource 与 R.string/R.plurals 的 folder_* 字符串资源；依赖 domain（PlaybackFilter、MediaTypeFilter、TagSummary）、ui.theme（AppComponentTokens、AppIconSize、AppIcons、AppTextStyles、Spacing、appDesignPalette）
[OUTPUT]: 导出可组合 FolderFilterToggle、FilterChipsRow、ActiveFiltersSummaryRow 与 internal activeFolderFilterCount 纯规则；文件内私有可组合 playbackFilterLabel 与 mediaTypeFilterLabel
[POS]: ui/folder 的筛选控件层。FolderFilterToggle 是单行紧凑筛选入口（FilterList 20dp 图标 + 「筛选」或「筛选 · 激活数」，AppClickableSurface 提供 Button 角色、焦点环、48dp 触达、TAP 触觉与展开/收起 stateDescription，有激活筛选时取 accentSoft 底与 accent 描边、无筛选时取 surface 底与 borderControl 描边，标签文字用 AppTextStyles.label）；FilterChipsRow 可经 expanded/onExpandedChange 受控或内部 rememberSaveable 折叠，showToggle=false 时不渲染入口只渲染展开面板，展开后以 Column 分组：标签筛选与收藏开关各自独立全宽 FlowRow，播放状态与媒体类型各为「组标题独占一行 + 全宽 FlowRow 芯片」，FlowRow 间距 8dp 并带 selectableGroup 与分组标题 contentDescription；ActiveFiltersSummaryRow 展示当前筛选摘要（caption textSecondary）与一键清除（清除文字取 textSecondary），摘要行显隐时机由 FolderScreen 持有筛选面板展开状态决定。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.MediaTypeFilter
import com.liyifan.oneframe.domain.PlaybackFilter
import com.liyifan.oneframe.domain.TagSummary
import com.liyifan.oneframe.ui.components.AppClickableSurface
import com.liyifan.oneframe.ui.components.AppShapeSmall
import com.liyifan.oneframe.ui.components.AppTextButton
import com.liyifan.oneframe.ui.components.ChoiceChip
import com.liyifan.oneframe.ui.components.FilterToggleChip
import com.liyifan.oneframe.ui.components.TagFilterChip
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

@Composable
private fun playbackFilterLabel(filter: PlaybackFilter): String = stringResource(
    when (filter) {
        PlaybackFilter.ALL -> R.string.folder_filter_all_playback
        PlaybackFilter.UNWATCHED -> R.string.folder_filter_unwatched
        PlaybackFilter.IN_PROGRESS -> R.string.folder_filter_in_progress
        PlaybackFilter.WATCHED -> R.string.folder_filter_watched
    },
)

@Composable
private fun mediaTypeFilterLabel(filter: MediaTypeFilter): String = stringResource(
    when (filter) {
        MediaTypeFilter.ALL -> R.string.folder_filter_all_type
        MediaTypeFilter.VIDEO -> R.string.folder_filter_video
        MediaTypeFilter.AUDIO -> R.string.folder_filter_audio
    },
)

internal fun activeFolderFilterCount(
    playbackFilter: PlaybackFilter,
    mediaTypeFilter: MediaTypeFilter,
    onlyFavorites: Boolean,
    selectedTagId: Long?,
): Int {
    var count = 0
    if (playbackFilter != PlaybackFilter.ALL) count++
    if (mediaTypeFilter != MediaTypeFilter.ALL) count++
    if (onlyFavorites) count++
    if (selectedTagId != null) count++
    return count
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FolderFilterToggle(
    activeFilterCount: Int,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    val palette = appDesignPalette
    val filterToggleLabel = if (activeFilterCount > 0) {
        stringResource(R.string.folder_filter_expand_with_count, activeFilterCount)
    } else {
        stringResource(R.string.folder_filter_expand)
    }
    val filterToggleState = stringResource(
        if (expanded) R.string.folder_filter_expanded else R.string.folder_filter_collapsed,
    )
    val filterToggleContentColor = if (activeFilterCount > 0) {
        palette.onAccentSoft
    } else {
        palette.textSecondary
    }
    AppClickableSurface(
        onClick = onClick,
        shape = AppShapeSmall,
        color = if (activeFilterCount > 0) palette.accentSoft else palette.surface,
        contentColor = filterToggleContentColor,
        border = BorderStroke(
            AppComponentTokens.CardBorderWidth,
            if (activeFilterCount > 0) palette.accent else palette.borderControl,
        ),
        modifier = Modifier
            .heightIn(min = AppComponentTokens.TouchTarget)
            .semantics { stateDescription = filterToggleState },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.s12, vertical = Spacing.s8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = AppIcons.FilterList,
                contentDescription = null,
                tint = filterToggleContentColor,
                modifier = Modifier.size(AppIconSize.control),
            )
            Spacer(Modifier.width(Spacing.s8))
            Text(
                text = filterToggleLabel,
                style = AppTextStyles.label,
                color = filterToggleContentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun FilterChipsRow(
    playbackFilter: PlaybackFilter,
    mediaTypeFilter: MediaTypeFilter,
    onlyFavorites: Boolean,
    tags: List<TagSummary>,
    selectedTagId: Long?,
    onPlaybackFilterChange: (PlaybackFilter) -> Unit,
    onMediaTypeFilterChange: (MediaTypeFilter) -> Unit,
    onOnlyFavoritesChange: (Boolean) -> Unit,
    onTagFilterChange: (Long?) -> Unit,
    expanded: Boolean? = null,
    onExpandedChange: ((Boolean) -> Unit)? = null,
    showToggle: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val palette = appDesignPalette
    val playbackGroupLabel = stringResource(R.string.folder_filter_group_playback)
    val mediaTypeGroupLabel = stringResource(R.string.folder_filter_group_type)
    var internalExpanded by rememberSaveable { mutableStateOf(false) }
    val filtersExpanded = expanded ?: internalExpanded
    val setExpanded: (Boolean) -> Unit = { value ->
        if (onExpandedChange != null) onExpandedChange(value) else internalExpanded = value
    }
    val activeFilterCount = activeFolderFilterCount(
        playbackFilter = playbackFilter,
        mediaTypeFilter = mediaTypeFilter,
        onlyFavorites = onlyFavorites,
        selectedTagId = selectedTagId,
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = Spacing.s8),
    ) {
        if (showToggle) {
            FolderFilterToggle(
                activeFilterCount = activeFilterCount,
                expanded = filtersExpanded,
                onClick = { setExpanded(!filtersExpanded) },
            )
        }
        if (filtersExpanded) {
            Spacer(Modifier.height(Spacing.s8))
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Spacing.s8),
            ) {
                if (tags.isNotEmpty() || selectedTagId != null) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
                        verticalArrangement = Arrangement.spacedBy(Spacing.s8),
                    ) {
                        TagFilterChip(
                            tags = tags,
                            selectedTagId = selectedTagId,
                            onTagFilterChange = onTagFilterChange,
                        )
                    }
                }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(Spacing.s8),
                ) {
                    Text(
                        text = playbackGroupLabel,
                        style = AppTextStyles.caption,
                        color = palette.textSecondary,
                    )
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectableGroup()
                            .semantics { contentDescription = playbackGroupLabel },
                        horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
                        verticalArrangement = Arrangement.spacedBy(Spacing.s8),
                    ) {
                        PlaybackFilter.entries.forEach { filter ->
                            ChoiceChip(
                                text = playbackFilterLabel(filter),
                                selected = playbackFilter == filter,
                                onClick = { onPlaybackFilterChange(filter) },
                            )
                        }
                    }
                }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(Spacing.s8),
                ) {
                    Text(
                        text = mediaTypeGroupLabel,
                        style = AppTextStyles.caption,
                        color = palette.textSecondary,
                    )
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectableGroup()
                            .semantics { contentDescription = mediaTypeGroupLabel },
                        horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
                        verticalArrangement = Arrangement.spacedBy(Spacing.s8),
                    ) {
                        MediaTypeFilter.entries.forEach { filter ->
                            ChoiceChip(
                                text = mediaTypeFilterLabel(filter),
                                selected = mediaTypeFilter == filter,
                                onClick = { onMediaTypeFilterChange(filter) },
                            )
                        }
                    }
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
                    verticalArrangement = Arrangement.spacedBy(Spacing.s8),
                ) {
                    FilterToggleChip(
                        text = stringResource(R.string.folder_filter_favorites),
                        checked = onlyFavorites,
                        onCheckedChange = onOnlyFavoritesChange,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ActiveFiltersSummaryRow(
    playbackFilter: PlaybackFilter,
    mediaTypeFilter: MediaTypeFilter,
    onlyFavorites: Boolean,
    tags: List<TagSummary>,
    selectedTagId: Long?,
    onClearFilters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = appDesignPalette
    val selectedTagName = tags.firstOrNull { tag -> tag.id == selectedTagId }?.name
    val parts = mutableListOf<String>()
    if (playbackFilter != PlaybackFilter.ALL) parts += playbackFilterLabel(playbackFilter)
    if (mediaTypeFilter != MediaTypeFilter.ALL) parts += mediaTypeFilterLabel(mediaTypeFilter)
    if (onlyFavorites) parts += stringResource(R.string.folder_filter_favorites)
    if (selectedTagName != null) {
        parts += stringResource(R.string.folder_filter_summary_tag_format, selectedTagName)
    }
    if (parts.isEmpty()) return
    val separator = stringResource(R.string.folder_filter_summary_separator)
    val summary = stringResource(
        R.string.folder_filter_summary_format,
        parts.joinToString(separator),
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = Spacing.s4),
    ) {
        Text(
            text = summary,
            style = AppTextStyles.caption,
            color = palette.textSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        AppTextButton(
            onClick = onClearFilters,
            modifier = Modifier.heightIn(min = AppComponentTokens.TouchTarget),
        ) {
            Text(
                text = stringResource(R.string.folder_clear_filters),
                color = palette.textSecondary,
            )
        }
    }
}
