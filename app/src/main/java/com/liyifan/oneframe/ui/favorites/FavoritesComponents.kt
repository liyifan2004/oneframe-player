/*
[INPUT]: 依赖 Compose foundation（FlowRow、LazyColumn、布局、background、border、clip）、ui.focus（FocusRequester、focusRequester、focusRestorer）、Material3（Icon、Text）、图标 AppIcons（Star/StarBorder/VisibilityOff/Check/MoreVert/PlayArrow）、ui.res.stringResource/pluralStringResource 与 R.string/plurals 的 favorites_* 字符串资源、semantics（selected/contentDescription/liveRegion/stateDescription）、ui.components（AppButton、AppButtonOptions、AppButtonVariant、AppCheckbox、AppCheckboxOptions、AppDropdownMenu、AppDropdownMenuItem、AppIconButton、AppIconButtonOptions、ChoiceChip、HapticTier、LocalAppHaptics、MediaListRow、MediaRowStackPolicy、MediaTagChips、PlaybackProgressBadge、SectionHeader、TagFilterChip）、ui.theme（AppComponentTokens、AppIconSize、AppIcons、AppSpacing、AppTextStyles、Spacing、appDesignPalette）、domain（FavoritesFilter、FavoritesStats、HistoryPolicy、QueuePlaybackPolicy、TagSummary）、kotlin.random.Random；标签筛选复用 ui.components 共享 TagFilterChip
[OUTPUT]: 导出 internal 可组合 FavoritesFilterRow、FavoritesGroupList、FavoritesSelectionActionBar、资源化筛选标签 favoritesFilterLabel，以及纯函数 flattenVisibleFavoriteIds、toggleFavoriteSelection、buildSelectedFavoritePlayOrder、buildFavoritePlayOrder；文件内私有可组合 FavoriteRow 与 SelectionMarker
[POS]: ui/favorites 的筛选芯片行、分组列表层、多选操作栏与播放顺序纯规则。FavoritesScreen 装配列表并展示全部/视频/音频计数筛选、标签下拉筛选入口（无标签时隐藏）与按位置分组的收藏条目行；Compose 文案全部取自字符串资源 favorites_*，位置标签按结构化 isLibraryRoot 把「媒体库」映射为资源并保留目录路径；筛选行以 Column 分组（间距 8dp）让标签下拉入口独占首行、类型计数芯片位于 FlowRow selectableGroup（与历史页一致）；FavoritesGroupList 的 LazyColumn 挂 focusRestorer 记忆行焦点，contentPadding 底部叠加 bottomInset 使列表可滚到系统栏后，紧凑标志由 MediaRowStackPolicy 计算传入；FavoriteRow 经共享 MediaListRow 内置点击与长按路径（TAP 触觉、长按补 SELECT 触觉）渲染无描边缩略图、时长角标、续播进度条（经 MediaWatchStatusPolicy.currentPlaybackPositionMs 计算当前播放进度）、caption 副标题、当前播放进度徽标 PlaybackProgressBadge「播放到 时间」与标签芯片（不展示已播完标签），多选态声明 selected 语义并使用行内选中底色与 SelectionMarker，尾部 AppIconButton 更多菜单（danger 取消收藏/隐藏/进入多选，进入多选无图标），多选态隐藏尾部菜单；FavoritesSelectionActionBar 以 FlowRow 换行（不横向滚动）、48dp 最小触达、独立已选数量 contentDescription + polite liveRegion 播报，提供 AppCheckbox 全选/取消全选（三态 SELECT 触觉）、danger AppButton 取消收藏所选（带读屏状态描述）与 AppIconButton 播放所选（带 hint 与 stateDescription，零选中禁用）；FavoritesRoute 用 buildFavoritePlayOrder 把当前分组展平的可见收藏 id 交给 QueuePlaybackPolicy 生成顺序或洗牌播放队列，用 buildSelectedFavoritePlayOrder 把已选媒体按当前可见顺序组成播放队列。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.favorites

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.FavoritesFilter
import com.liyifan.oneframe.domain.FavoritesStats
import com.liyifan.oneframe.domain.HistoryPolicy
import com.liyifan.oneframe.domain.MediaWatchStatusPolicy
import com.liyifan.oneframe.domain.QueuePlaybackPolicy
import com.liyifan.oneframe.domain.TagSummary
import com.liyifan.oneframe.ui.components.AppButton
import com.liyifan.oneframe.ui.components.AppButtonOptions
import com.liyifan.oneframe.ui.components.AppButtonVariant
import com.liyifan.oneframe.ui.components.AppCheckbox
import com.liyifan.oneframe.ui.components.AppCheckboxOptions
import com.liyifan.oneframe.ui.components.AppDropdownMenu
import com.liyifan.oneframe.ui.components.AppDropdownMenuItem
import com.liyifan.oneframe.ui.components.AppIconButton
import com.liyifan.oneframe.ui.components.AppIconButtonOptions
import com.liyifan.oneframe.ui.components.ChoiceChip
import com.liyifan.oneframe.ui.components.HapticTier
import com.liyifan.oneframe.ui.components.LocalAppHaptics
import com.liyifan.oneframe.ui.components.MediaListRow
import com.liyifan.oneframe.ui.components.MediaRowStackPolicy
import com.liyifan.oneframe.ui.components.MediaTagChips
import com.liyifan.oneframe.ui.components.PlaybackProgressBadge
import com.liyifan.oneframe.ui.components.SectionHeader
import com.liyifan.oneframe.ui.components.TagFilterChip
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import kotlin.random.Random

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FavoritesFilterRow(
    selected: FavoritesFilter,
    stats: FavoritesStats,
    onSelect: (FavoritesFilter) -> Unit,
    tags: List<TagSummary> = emptyList(),
    selectedTagId: Long? = null,
    onTagFilterChange: (Long?) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.s8),
    ) {
        if (tags.isNotEmpty() || selectedTagId != null) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
                verticalArrangement = Arrangement.spacedBy(Spacing.s8),
            ) {
                TagFilterChip(
                    tags = tags,
                    selectedTagId = selectedTagId,
                    onTagFilterChange = onTagFilterChange,
                )
            }
        }
        FlowRow(
            modifier = Modifier.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
            verticalArrangement = Arrangement.spacedBy(Spacing.s8),
        ) {
            FavoritesFilter.entries.forEach { filter ->
                FavoritesCountChip(
                    filter = filter,
                    stats = stats,
                    selected = filter == selected,
                    onClick = { onSelect(filter) },
                )
            }
        }
    }
}

@Composable
private fun FavoritesCountChip(
    filter: FavoritesFilter,
    stats: FavoritesStats,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val count = when (filter) {
        FavoritesFilter.ALL -> stats.totalCount
        FavoritesFilter.VIDEO -> stats.videoCount
        FavoritesFilter.AUDIO -> stats.audioCount
    }
    val label = favoritesFilterLabel(filter)
    ChoiceChip(
        text = stringResource(
            R.string.favorites_filter_chip_label_with_count,
            label,
            count,
        ),
        selected = selected,
        onClick = onClick,
    )
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun FavoritesGroupList(
    groups: List<FavoriteGroup>,
    onPlayItem: (Long) -> Unit,
    onRemoveFavorite: (MediaItemEntity) -> Unit,
    onHideItem: (MediaItemEntity) -> Unit,
    selectionMode: Boolean = false,
    selectedIds: Set<Long> = emptySet(),
    onToggleSelection: (FavoriteEntry) -> Unit = {},
    onEnterSelection: (FavoriteEntry) -> Unit = {},
    bottomInset: Dp = Spacing.none,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val availableWidthDp = (
            maxWidth.value - AppSpacing.screenHorizontal.value * 2f
            ).coerceAtLeast(0f)
        val stackActions = MediaRowStackPolicy.shouldStackActions(
            availableWidthDp = availableWidthDp,
            fontScale = LocalDensity.current.fontScale,
        )
        LazyColumn(
            modifier = modifier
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
            groups.forEach { group ->
                item(
                    key = "header-${group.key}",
                    contentType = "favorite-group-header",
                ) {
                    SectionHeader(
                        title = favoriteLocationText(group.locationLabel, group.isLibraryRoot),
                        meta = pluralStringResource(
                            R.plurals.favorites_group_item_count,
                            group.entries.size,
                            group.entries.size,
                        ),
                        modifier = Modifier.padding(top = Spacing.s8),
                    )
                }
                items(
                    items = group.entries,
                    key = { entry -> entry.item.id },
                    contentType = { "favorite-row" },
                ) { entry ->
                    val isSelected = entry.item.id in selectedIds
                    FavoriteRow(
                        entry = entry,
                        isSelectionMode = selectionMode,
                        isSelected = isSelected,
                        onClick = {
                            if (selectionMode) onToggleSelection(entry) else onPlayItem(entry.item.id)
                        },
                        onLongClick = {
                            if (selectionMode) onToggleSelection(entry) else onEnterSelection(entry)
                        },
                        onEnterSelection = { onEnterSelection(entry) },
                        onRemoveFavorite = { onRemoveFavorite(entry.item) },
                        onHide = { onHideItem(entry.item) },
                        stackActions = stackActions,
                    )
                }
            }
        }
    }
}

@Composable
private fun FavoriteRow(
    entry: FavoriteEntry,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onEnterSelection: () -> Unit,
    onRemoveFavorite: () -> Unit,
    onHide: () -> Unit,
    stackActions: Boolean,
) {
    val haptics = LocalAppHaptics.current
    val item = entry.item
    var menuExpanded by remember { mutableStateOf(false) }
    val menuTriggerRequester = remember { FocusRequester() }
    val actionsLabel = stringResource(R.string.favorites_row_actions_format, item.title)
    val removeFavoriteLabel = stringResource(R.string.favorites_remove_favorite)
    val hideLabel = stringResource(R.string.favorites_hide_media)
    val enterSelectionLabel = stringResource(R.string.favorites_action_enter_selection)
    val actionsMenu: @Composable () -> Unit = {
        Box {
            AppIconButton(
                icon = AppIcons.MoreVert,
                hint = actionsLabel,
                onClick = { menuExpanded = true },
                modifier = Modifier.focusRequester(menuTriggerRequester),
                options = AppIconButtonOptions(),
            )
            AppDropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                returnFocusRequester = menuTriggerRequester,
            ) {
                AppDropdownMenuItem(
                    text = {
                        Text(
                            text = removeFavoriteLabel,
                            style = AppTextStyles.body,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = AppIcons.Star,
                            contentDescription = null,
                            modifier = Modifier.size(AppIconSize.control),
                        )
                    },
                    destructive = true,
                    onClick = {
                        menuExpanded = false
                        onRemoveFavorite()
                    },
                )
                AppDropdownMenuItem(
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
                            modifier = Modifier.size(AppIconSize.control),
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onHide()
                    },
                )
                AppDropdownMenuItem(
                    text = {
                        Text(
                            text = enterSelectionLabel,
                            style = AppTextStyles.body,
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onEnterSelection()
                    },
                )
            }
        }
    }
    val selectionActionLabel = stringResource(
        if (isSelected) R.string.favorites_action_deselect else R.string.favorites_action_select,
    )
    val clickLabel = stringResource(
        if (isSelectionMode) {
            if (isSelected) R.string.favorites_action_deselect else R.string.favorites_action_select
        } else {
            R.string.favorites_play_action
        },
    )
    val longClickLabel = if (isSelectionMode) {
        selectionActionLabel
    } else {
        enterSelectionLabel
    }
    val durationMs = item.durationMs
    val progressPositionMs = MediaWatchStatusPolicy.currentPlaybackPositionMs(
        positionMs = item.positionMs,
        durationMs = durationMs,
        lastPlayedAt = item.lastPlayedAt,
    )
    val progress = HistoryPolicy.progressFraction(progressPositionMs, durationMs)
    val selectionAdornment: (@Composable () -> Unit)? = if (isSelectionMode) {
        {
            SelectionMarker(
                isSelected = isSelected,
                modifier = Modifier.padding(start = Spacing.s8),
            )
        }
    } else {
        null
    }
    MediaListRow(
        title = item.title,
        uri = item.uri,
        mediaType = item.mediaType,
        onClick = onClick,
        onLongClick = {
            haptics.perform(HapticTier.SELECT)
            onLongClick()
        },
        onClickLabel = clickLabel,
        onLongClickLabel = longClickLabel,
        selected = if (isSelectionMode) isSelected else null,
        durationMs = durationMs,
        progressFraction = progress,
        stackActions = stackActions,
        titleAdornment = selectionAdornment,
        status = {
            PlaybackProgressBadge(
                positionMs = item.positionMs,
                durationMs = durationMs,
                lastPlayedAt = item.lastPlayedAt,
            )
        },
        tags = {
            MediaTagChips(tags = entry.tags, onEditTags = null)
        },
        trailing = if (isSelectionMode) null else actionsMenu,
    )
}

@Composable
private fun SelectionMarker(
    isSelected: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = appDesignPalette
    Box(
        modifier = modifier
            .size(AppComponentTokens.CheckboxSize)
            .clip(CircleShape)
            .background(
                if (isSelected) palette.accent else palette.surfaceSunken,
            )
            .border(
                width = AppComponentTokens.CheckboxBorderWidth,
                color = if (isSelected) palette.accent else palette.textSecondary,
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (isSelected) {
            Icon(
                imageVector = AppIcons.Check,
                contentDescription = null,
                tint = palette.onAccent,
                modifier = Modifier.size(AppIconSize.inline),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FavoritesSelectionActionBar(
    selectedCount: Int,
    allSelected: Boolean,
    onToggleSelectAll: () -> Unit,
    onRemoveSelected: () -> Unit,
    onPlaySelected: () -> Unit,
    selectAllFocusRequester: FocusRequester? = null,
) {
    val palette = appDesignPalette
    val selectionCountDescription = pluralStringResource(
        R.plurals.favorites_selected_count_title,
        selectedCount,
        selectedCount,
    )
    val removeStateDescription = pluralStringResource(
        R.plurals.favorites_remove_selected_state_description,
        selectedCount,
        selectedCount,
    )
    val playStateDescription = pluralStringResource(
        R.plurals.favorites_play_selected_state_description,
        selectedCount,
        selectedCount,
    )
    val playSelectedLabel = stringResource(R.string.favorites_play_selected_action)
    val selectAllLabel = stringResource(
        if (allSelected) R.string.favorites_deselect_all else R.string.favorites_select_all,
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = AppSpacing.screenHorizontal,
                end = AppSpacing.screenHorizontal,
                bottom = Spacing.s8,
            )
            .semantics {
                contentDescription = selectionCountDescription
                liveRegion = LiveRegionMode.Polite
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppCheckbox(
            checked = allSelected,
            onCheckedChange = { onToggleSelectAll() },
            modifier = if (selectAllFocusRequester != null) {
                Modifier.focusRequester(selectAllFocusRequester)
            } else {
                Modifier
            },
            options = AppCheckboxOptions(
                indeterminate = selectedCount > 0 && !allSelected,
                contentDescription = selectAllLabel,
            ),
        )
        Spacer(Modifier.width(AppSpacing.tightGap))
        Text(
            text = selectAllLabel,
            style = AppTextStyles.label,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(AppSpacing.controlGap))
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
        ) {
            AppButton(
                text = stringResource(R.string.favorites_remove_selected_action),
                onClick = onRemoveSelected,
                variant = AppButtonVariant.Destructive,
                options = AppButtonOptions(
                    enabled = selectedCount > 0,
                    leadingIcon = AppIcons.StarBorder,
                ),
                modifier = Modifier.semantics {
                    stateDescription = removeStateDescription
                },
            )
            AppIconButton(
                icon = AppIcons.PlayArrow,
                hint = playSelectedLabel,
                onClick = onPlaySelected,
                options = AppIconButtonOptions(
                    enabled = selectedCount > 0,
                    tint = palette.accent,
                ),
                modifier = Modifier.semantics {
                    stateDescription = playStateDescription
                },
            )
        }
    }
}

@Composable
private fun favoriteLocationText(rawLabel: String, isLibraryRoot: Boolean): String = if (isLibraryRoot) {
    stringResource(R.string.favorites_location_library)
} else {
    rawLabel
}

@Composable
internal fun favoritesFilterLabel(filter: FavoritesFilter): String = stringResource(
    when (filter) {
        FavoritesFilter.ALL -> R.string.favorites_filter_all
        FavoritesFilter.VIDEO -> R.string.favorites_filter_video
        FavoritesFilter.AUDIO -> R.string.favorites_filter_audio
    },
)

/** 按屏幕展示顺序展平当前分组的可见收藏媒体 id。 */
internal fun flattenVisibleFavoriteIds(groups: List<FavoriteGroup>): List<Long> = groups.flatMap { group -> group.entries.map { entry -> entry.item.id } }

/** 切换收藏多选集合中的单个媒体 id，保持其余选中顺序不变。 */
internal fun toggleFavoriteSelection(selectedIds: List<Long>, mediaId: Long): List<Long> = if (mediaId in selectedIds) {
    selectedIds.filterNot { id -> id == mediaId }
} else {
    selectedIds + mediaId
}

/** 按当前可见收藏展示顺序筛选出已选媒体 id 作为播放队列；忽略不在当前可见列表中的选中项。 */
internal fun buildSelectedFavoritePlayOrder(
    groups: List<FavoriteGroup>,
    selectedIds: Collection<Long>,
): List<Long> {
    if (selectedIds.isEmpty()) return emptyList()
    val selectedSet = selectedIds.toSet()
    return flattenVisibleFavoriteIds(groups)
        .filter { id -> id in selectedSet }
        .distinct()
}

/** 按当前筛选、排序与标签过滤后的可见收藏生成播放顺序；shuffle 为 true 时经 QueuePlaybackPolicy 洗牌。 */
internal fun buildFavoritePlayOrder(
    groups: List<FavoriteGroup>,
    shuffle: Boolean,
    randomIndex: (bound: Int) -> Int = { bound -> Random.nextInt(bound) },
): List<Long> = QueuePlaybackPolicy.buildPlayOrder(
    mediaIds = flattenVisibleFavoriteIds(groups),
    shuffle = shuffle,
    randomIndex = randomIndex,
)
