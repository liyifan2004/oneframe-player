/*
[INPUT]: 依赖 Compose foundation（clickable、aspectRatio/clip 布局）、Material3（Icon/Text/MaterialTheme shapes）、图标 ChevronRight、LocalLayoutDirection 判断 RTL、semantics（Role/selected）、ui.res.stringResource/pluralStringResource 与 R.string/plurals 的 folder_* 资源；依赖 ui.platform.LocalDensity、ui.components（AppClickableSurface、FolderCoverMosaic、MediaRowStackPolicy、MediaTagChips、WatchStatusBadge、MediaListRow as SharedMediaListRow、interactivePointerIcon、rememberTelevisionDevice、LocalAppHaptics、HapticTier）与 ui.components.tv（TvMediaListRow、TvSubfolderGridCard、shouldUseTvComponents）、ui.theme（AppTextStyles、appDesignPalette、tabular、rememberAppFocusIndicationForShape）、data.MediaItemEntity、domain（FolderDirectoryNode、MediaType、MediaSortField、FolderListMetaPolicy、ImportSelectionPreviewPolicy、MediaWatchStatusPolicy、TagSummary）、同包 FOLDER_GRID_CARD_ASPECT_RATIO、FolderMediaActionsMenu/SelectionMarker/MediaMoreActionsButton
[OUTPUT]: 导出内部 SubfolderGridTile、SubfolderListRow（导航语义列表行，clickable Role.Button 与打开文件夹 onClickLabel，点击触发 TAP 触觉）、MediaListRow（复用共享 MediaListRow 并传前导/长按/选中/尾操作插槽，含可选 sortField、stackActions 与 modifier 参数；行尾更多按钮与 FolderMediaActionsMenu 同处一个 Box 以右对齐锚定 ⋮）、shouldStackFolderMediaRowActions（委托 MediaRowStackPolicy）；文件内私有 FolderRowActions、FolderMediaMetaBlock、subfolderMetaText、folderListMetaText、mediaMetaText；导出 internal MediaMetaText（可选 sortMetaText）
[POS]: ui/folder 的条目视觉层（网格媒体卡在 FolderMediaGridTile.kt，操作菜单与按钮原子在 FolderMediaItemMenu.kt）。子文件夹网格卡为无描边的 surface 底色 shapes.medium 圆角卡，封面经 FolderCoverMosaic 按 subfolder.covers 以统一 FOLDER_GRID_CARD_ASPECT_RATIO（16:10）渲染（无内容缩略图时用按名称派生的生成封面），标题使用 AppTextStyles.item 单行并支持 enabled 禁用（多选态不可点击/聚焦，禁用时仅切换 textTertiary 文本色而不叠加手写透明度），计数文本使用 AppTextStyles.caption 等宽数字且在大字号（字体倍率 ≥1.3）经 shouldWrapSubfolderMetaText 允许两行并按两行行高预留 minHeight 保持同行等高，列表行带 Role.Button 与打开文件夹 onClickLabel，主点击目标经独立 MutableInteractionSource 与 rememberAppFocusIndicationForShape(shapes.medium) 接入共享焦点环并保持 48dp 最小触达，单栏列表与展开宽度左栏共用同一导航行；媒体列表行复用共享 ui.components.MediaListRow（shared 提供 shapes.small 无描边缩略图、时长角标、续播进度条、两行高亮标题、共享焦点环与 48dp 最小行高），以 leading 槽承载多选 SelectionMarker、onLongClick 槽承载长按菜单/切换选择（非 TV 路径长按触发 SELECT/TAP 触觉）、selected 槽声明选中态（accentSoft 底与紧凑 accent 描边）、metadata 槽承载 FolderMediaMetaBlock 单个 FlowRow（MediaMetaText 合并类型与排序依据 + WatchStatusBadge + MediaTagChips），trailing 槽经 FolderRowActions 在非多选态只显示 48dp 更多操作按钮（堆叠时移至正文下方并右对齐），行主体与缩略图统一 shapes.small 圆角，手机/平板列表行向共享 MediaListRow 传入 mediaSharedTransitionId=item.id 参与播放页共享容器转场；长按与按钮菜单经共享 FolderMediaActionsMenu（含播放记录入口回调 onPlaybackHistory）挂在行尾 ⋮ 按钮同一 Box 内使菜单右对齐锚定 ⋮，统一 AppDropdownMenuItem、48dp 菜单项高与全项图标列并在关闭后把焦点归还触发节点，重命名回调、编辑标签回调与移除确认回调透出实际挂载的触发 requester 供弹层关闭归还，隐藏动作经 onHide 直接触发；列表「添加于」经 formatFolderAddedDate 渲染与历史页一致的本地化日期；类型元信息（时长只保留角标、进度文字仅由 WatchStatusBadge 承担）、标签芯片仅作展示不嵌套可点击节点；类型与仅非名称排序时经 folderListMetaText 生成的排序依据合入 MediaMetaText 单个单行等宽文本（folder_list_meta_combined_format 连接，不可拆分换行），名称排序不重复显示相对路径；列表行紧凑标志由列表容器经 shouldStackFolderMediaRowActions（委托 MediaRowStackPolicy，低于 308dp 或字体倍率 ≥1.3）计算传入，行内不逐行使用 BoxWithConstraints；递归搜索命中子目录媒体时在标题下展示其相对目录路径。子文件夹列表行与媒体列表行只经共享焦点环表达焦点并经 interactivePointerIcon 显示桌面手型指针；SubfolderListRow 前导 40dp FolderCoverMosaic（generatedIconSize=s20）取代旧的文件夹图标瓦片，尾部 ChevronRight 在 RTL 下用 scaleX 水平镜像，元信息在大字号（≥1.3×）经 shouldWrapSubfolderMetaText 允许两行。TV 设备经 shouldUseTvComponents(rememberTelevisionDevice()) 将 SubfolderGridTile 分流至 ui/components/tv/TvSubfolderGridCard、将 MediaListRow 分流至 ui/components/tv/TvMediaListRow（保留点击/长按标签、选中语义与行尾操作独立聚焦），手机/平板保持 AppClickableSurface 与 SharedMediaListRow 路径。仅负责展示与手势回调，不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.FolderDirectoryNode
import com.liyifan.oneframe.domain.FolderListMetaPolicy
import com.liyifan.oneframe.domain.ImportSelectionPreviewPolicy
import com.liyifan.oneframe.domain.MediaSortField
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.MediaWatchStatusPolicy
import com.liyifan.oneframe.domain.TagSummary
import com.liyifan.oneframe.ui.components.AppClickableSurface
import com.liyifan.oneframe.ui.components.FolderCoverMosaic
import com.liyifan.oneframe.ui.components.HapticTier
import com.liyifan.oneframe.ui.components.LocalAppHaptics
import com.liyifan.oneframe.ui.components.MediaRowStackPolicy
import com.liyifan.oneframe.ui.components.MediaTagChips
import com.liyifan.oneframe.ui.components.WatchStatusBadge
import com.liyifan.oneframe.ui.components.interactivePointerIcon
import com.liyifan.oneframe.ui.components.rememberTelevisionDevice
import com.liyifan.oneframe.ui.components.tv.TvMediaListRow
import com.liyifan.oneframe.ui.components.tv.TvSubfolderGridCard
import com.liyifan.oneframe.ui.components.tv.shouldUseTvComponents
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppList
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndicationForShape
import com.liyifan.oneframe.ui.theme.tabular
import com.liyifan.oneframe.ui.components.MediaListRow as SharedMediaListRow

@Composable
internal fun SubfolderGridTile(
    subfolder: FolderDirectoryNode,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val titleLineHeight = with(LocalDensity.current) {
        AppTextStyles.item.lineHeight.toDp()
    }
    val titleMinHeight = titleLineHeight + titleLineHeight
    val fontScale = LocalDensity.current.fontScale
    val wrapMetaText = shouldWrapSubfolderMetaText(fontScale)
    val metaLineHeight = with(LocalDensity.current) {
        AppTextStyles.caption.lineHeight.toDp()
    }
    val metaMinHeight = if (wrapMetaText) metaLineHeight + metaLineHeight else Spacing.none
    if (shouldUseTvComponents(rememberTelevisionDevice())) {
        TvSubfolderGridCard(
            title = subfolder.name,
            meta = subfolderMetaText(
                mediaCountText = pluralStringResource(
                    R.plurals.folder_subfolder_grid_media_count_format,
                    subfolder.mediaCount,
                    subfolder.mediaCount,
                ),
                subfolderCount = subfolder.subfolderCount,
            ),
            onClick = onClick,
            enabled = enabled,
            onClickLabel = stringResource(R.string.folder_action_open_folder),
            modifier = modifier.fillMaxWidth(),
            titleMinHeight = titleMinHeight,
            metaMaxLines = if (wrapMetaText) 2 else 1,
            metaMinHeight = metaMinHeight,
        )
        return
    }
    AppClickableSurface(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        color = appDesignPalette.surface,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(Spacing.s12)) {
            FolderCoverMosaic(
                covers = subfolder.covers,
                seed = subfolder.name,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(FOLDER_GRID_CARD_ASPECT_RATIO)
                    .clip(MaterialTheme.shapes.small),
            )
            Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
            Text(
                text = subfolder.name,
                style = AppTextStyles.item,
                color = if (enabled) appDesignPalette.textPrimary else appDesignPalette.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(Spacing.s4))
            Text(
                text = subfolderMetaText(
                    mediaCountText = pluralStringResource(
                        R.plurals.folder_subfolder_grid_media_count_format,
                        subfolder.mediaCount,
                        subfolder.mediaCount,
                    ),
                    subfolderCount = subfolder.subfolderCount,
                ),
                style = AppTextStyles.caption.tabular(),
                color = appDesignPalette.textSecondary,
                maxLines = if (wrapMetaText) 2 else 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (wrapMetaText) {
                    Modifier.heightIn(min = metaMinHeight)
                } else {
                    Modifier
                },
            )
        }
    }
}

@Composable
internal fun SubfolderListRow(
    subfolder: FolderDirectoryNode,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val shape = MaterialTheme.shapes.medium
    val interactionSource = remember { MutableInteractionSource() }
    val focusIndication = rememberAppFocusIndicationForShape(
        shape = shape,
        drawPressOverlay = true,
    )
    val haptics = LocalAppHaptics.current
    val openFolderLabel = stringResource(R.string.folder_action_open_folder)
    val metaMaxLines = if (shouldWrapSubfolderMetaText(LocalDensity.current.fontScale)) 2 else 1
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = AppComponentTokens.TouchTarget)
            .interactivePointerIcon()
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = focusIndication,
                enabled = enabled,
                onClickLabel = openFolderLabel,
                role = Role.Button,
                onClick = {
                    haptics.perform(HapticTier.TAP)
                    onClick()
                },
            )
            .padding(horizontal = Spacing.s8, vertical = Spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FolderCoverMosaic(
            covers = subfolder.covers,
            seed = subfolder.name,
            modifier = Modifier
                .size(AppIconSize.s40)
                .clip(MaterialTheme.shapes.small),
            generatedIconSize = AppIconSize.s20,
        )
        Spacer(Modifier.width(AppSpacing.sectionHeaderGap))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = subfolder.name,
                style = AppTextStyles.item,
                color = if (enabled) appDesignPalette.textPrimary else appDesignPalette.textTertiary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(Spacing.s4))
            Text(
                text = subfolderMetaText(
                    mediaCountText = pluralStringResource(
                        R.plurals.folder_subfolder_list_media_count_format,
                        subfolder.mediaCount,
                        subfolder.mediaCount,
                    ),
                    subfolderCount = subfolder.subfolderCount,
                ),
                style = AppTextStyles.caption.tabular(),
                color = appDesignPalette.textSecondary,
                maxLines = metaMaxLines,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = AppIcons.ChevronRight,
            contentDescription = null,
            tint = appDesignPalette.textTertiary,
            modifier = Modifier
                .size(AppIconSize.control)
                .scale(scaleX = if (isRtl) -1f else 1f, scaleY = 1f),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun MediaListRow(
    item: MediaItemEntity,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    highlightQuery: String = "",
    searchSubpath: String = "",
    sortField: MediaSortField = MediaSortField.NAME,
    tags: List<TagSummary> = emptyList(),
    onEditTags: ((FocusRequester) -> Unit)? = null,
    onRequestRename: ((FocusRequester) -> Unit)? = null,
    onHide: (() -> Unit)? = null,
    onRequestRemove: ((FocusRequester) -> Unit)? = null,
    onPlaybackHistory: (() -> Unit)? = null,
    stackActions: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val progress = MediaWatchStatusPolicy.unfinishedProgressFraction(
        positionMs = item.positionMs,
        durationMs = item.durationMs,
        lastPlayedAt = item.lastPlayedAt,
        isWatchedCompleted = item.isWatchedCompleted,
    )
    val haptics = LocalAppHaptics.current
    val sortMetaText = folderListMetaText(
        sortField = sortField,
        sizeBytes = item.sizeBytes,
        addedAtMs = item.addedAt,
        positionMs = item.positionMs,
        durationMs = item.durationMs,
        lastPlayedAt = item.lastPlayedAt,
        isWatchedCompleted = item.isWatchedCompleted,
    )
    val clickLabel = stringResource(
        if (isSelectionMode) R.string.folder_action_select else R.string.folder_action_play,
    )
    val longClickLabel = stringResource(
        if (!isSelectionMode) R.string.folder_more_actions else R.string.folder_action_select,
    )
    var menuExpanded by remember { mutableStateOf(false) }
    var menuOpenedFromButton by remember { mutableStateOf(false) }
    val rowMenuTriggerRequester = remember { FocusRequester() }
    val moreButtonRequester = remember { FocusRequester() }
    val useTvComponents = shouldUseTvComponents(rememberTelevisionDevice())
    val menuReturnRequester = if (menuOpenedFromButton) {
        moreButtonRequester
    } else {
        rowMenuTriggerRequester
    }
    val renameMenuItemClick: (() -> Unit)? = if (onRequestRename != null) {
        { onRequestRename(menuReturnRequester) }
    } else {
        null
    }
    val actionsMenu: @Composable () -> Unit = {
        FolderMediaActionsMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            item = item,
            returnFocusRequester = menuReturnRequester,
            onRename = renameMenuItemClick,
            onEditTags = onEditTags,
            onToggleFavorite = onToggleFavorite,
            onEnterSelection = onLongClick,
            onHide = onHide,
            onRequestRemove = onRequestRemove,
            onPlaybackHistory = onPlaybackHistory,
        )
    }
    Box(modifier = modifier.fillMaxWidth()) {
        if (useTvComponents) {
            TvMediaListRow(
                title = item.title,
                uri = item.uri,
                mediaType = item.mediaType,
                onClick = onClick,
                itemModifier = Modifier.focusRequester(rowMenuTriggerRequester),
                durationMs = item.durationMs,
                progressFraction = progress,
                stackActions = stackActions,
                onClickLabel = clickLabel,
                highlightQuery = highlightQuery,
                subtitle = if (searchSubpath.isNotBlank()) {
                    {
                        Text(
                            text = searchSubpath,
                            style = AppTextStyles.caption,
                            color = appDesignPalette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    null
                },
                metadata = {
                    FolderMediaMetaBlock(
                        item = item,
                        sortMetaText = sortMetaText,
                        tags = tags,
                        isSelectionMode = isSelectionMode,
                    )
                },
                trailing = if (isSelectionMode) {
                    null
                } else {
                    {
                        FolderRowActions(
                            item = item,
                            stackActions = stackActions,
                            onMoreClick = {
                                menuOpenedFromButton = true
                                menuExpanded = true
                            },
                            moreButtonRequester = moreButtonRequester,
                            menu = actionsMenu,
                        )
                    }
                },
                leading = if (isSelectionMode) {
                    {
                        SelectionMarker(
                            isSelected = isSelected,
                            modifier = Modifier.padding(end = Spacing.s8),
                        )
                    }
                } else {
                    null
                },
                onLongClick = {
                    if (isSelectionMode) {
                        onLongClick()
                    } else {
                        menuOpenedFromButton = false
                        menuExpanded = true
                    }
                },
                onLongClickLabel = longClickLabel,
                selected = if (isSelectionMode) isSelected else null,
            )
        } else {
            SharedMediaListRow(
                title = item.title,
                uri = item.uri,
                mediaType = item.mediaType,
                onClick = onClick,
                durationMs = item.durationMs,
                progressFraction = progress,
                stackActions = stackActions,
                onClickLabel = clickLabel,
                highlightQuery = highlightQuery,
                subtitle = if (searchSubpath.isNotBlank()) {
                    {
                        Text(
                            text = searchSubpath,
                            style = AppTextStyles.caption,
                            color = appDesignPalette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    null
                },
                metadata = {
                    FolderMediaMetaBlock(
                        item = item,
                        sortMetaText = sortMetaText,
                        tags = tags,
                        isSelectionMode = isSelectionMode,
                    )
                },
                trailing = if (isSelectionMode) {
                    null
                } else {
                    {
                        FolderRowActions(
                            item = item,
                            stackActions = stackActions,
                            onMoreClick = {
                                menuOpenedFromButton = true
                                menuExpanded = true
                            },
                            moreButtonRequester = moreButtonRequester,
                            menu = actionsMenu,
                        )
                    }
                },
                mainRowModifier = Modifier.focusRequester(rowMenuTriggerRequester),
                leading = if (isSelectionMode) {
                    {
                        SelectionMarker(
                            isSelected = isSelected,
                            modifier = Modifier.padding(end = Spacing.s8),
                        )
                    }
                } else {
                    null
                },
                onLongClick = {
                    if (isSelectionMode) {
                        haptics.perform(HapticTier.SELECT)
                        onLongClick()
                    } else {
                        haptics.perform(HapticTier.TAP)
                        menuOpenedFromButton = false
                        menuExpanded = true
                    }
                },
                onLongClickLabel = longClickLabel,
                selected = if (isSelectionMode) isSelected else null,
                mediaSharedTransitionId = item.id,
            )
        }
    }
}

@Composable
private fun FolderRowActions(
    item: MediaItemEntity,
    stackActions: Boolean,
    onMoreClick: () -> Unit,
    moreButtonRequester: FocusRequester,
    menu: @Composable () -> Unit,
) {
    val moreButtonWithMenu: @Composable () -> Unit = {
        Box {
            MediaMoreActionsButton(
                title = item.title,
                onClick = onMoreClick,
                focusRequester = moreButtonRequester,
            )
            menu()
        }
    }
    if (stackActions) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = AppList.rowPaddingHorizontal,
                    end = AppList.rowPaddingHorizontal,
                    bottom = Spacing.s4,
                ),
            horizontalArrangement = Arrangement.spacedBy(
                AppSpacing.controlGap,
                Alignment.End,
            ),
        ) {
            moreButtonWithMenu()
        }
    } else {
        Row(
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            moreButtonWithMenu()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FolderMediaMetaBlock(
    item: MediaItemEntity,
    sortMetaText: String,
    tags: List<TagSummary>,
    isSelectionMode: Boolean,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
        verticalArrangement = Arrangement.spacedBy(Spacing.s4),
    ) {
        MediaMetaText(item = item, sortMetaText = sortMetaText)
        WatchStatusBadge(
            positionMs = item.positionMs,
            durationMs = item.durationMs,
            lastPlayedAt = item.lastPlayedAt,
            isWatchedCompleted = item.isWatchedCompleted,
        )
        if (!isSelectionMode) {
            MediaTagChips(tags = tags, onEditTags = null)
        }
    }
}

/** 行宽不足或大字号时把行尾操作移至正文下方；委托共享 MediaRowStackPolicy，由列表容器统一计算后传入。 */
internal fun shouldStackFolderMediaRowActions(availableWidthDp: Float, fontScale: Float): Boolean = MediaRowStackPolicy.shouldStackActions(availableWidthDp, fontScale)

@Composable
private fun subfolderMetaText(
    mediaCountText: String,
    subfolderCount: Int,
): String = if (subfolderCount > 0) {
    mediaCountText + pluralStringResource(
        R.plurals.folder_subfolder_children_suffix,
        subfolderCount,
        subfolderCount,
    )
} else {
    mediaCountText
}

@Composable
private fun folderListMetaText(
    sortField: MediaSortField,
    sizeBytes: Long,
    addedAtMs: Long,
    positionMs: Long,
    durationMs: Long,
    lastPlayedAt: Long?,
    isWatchedCompleted: Boolean,
): String = when (sortField) {
    MediaSortField.NAME, MediaSortField.NATURAL_DIGITS -> ""

    MediaSortField.ADDED_AT -> if (addedAtMs <= 0L) {
        stringResource(R.string.folder_list_meta_added_unknown)
    } else {
        val fullDateFormat = stringResource(R.string.folder_list_meta_full_date_format)
        val unknownDate = stringResource(R.string.folder_list_meta_added_unknown)
        stringResource(
            R.string.folder_list_meta_added_format,
            formatFolderAddedDate(
                epochMs = addedAtMs,
                fullDateFormat = fullDateFormat,
                unknownText = unknownDate,
            ),
        )
    }

    MediaSortField.DURATION -> ""

    MediaSortField.SIZE -> stringResource(
        R.string.folder_list_meta_size_format,
        ImportSelectionPreviewPolicy.formatSelectionSize(sizeBytes),
    )

    MediaSortField.PROGRESS -> when {
        durationMs <= 0L -> ""
        MediaWatchStatusPolicy.isWatched(positionMs, durationMs, lastPlayedAt, isWatchedCompleted) ->
            stringResource(R.string.folder_list_meta_watched)
        positionMs <= 0L -> stringResource(R.string.folder_list_meta_unwatched)
        else -> {
            val percent = FolderListMetaPolicy.progressPercent(
                positionMs = positionMs,
                durationMs = durationMs,
                lastPlayedAt = lastPlayedAt,
                isWatchedCompleted = isWatchedCompleted,
            )
            if (percent == null) {
                ""
            } else {
                stringResource(R.string.folder_list_meta_progress_format, percent)
            }
        }
    }
}

@Composable
private fun mediaMetaText(item: MediaItemEntity): String = stringResource(
    if (item.mediaType == MediaType.VIDEO) {
        R.string.folder_media_type_video
    } else {
        R.string.folder_media_type_audio
    },
)

@Composable
internal fun MediaMetaText(
    item: MediaItemEntity,
    sortMetaText: String = "",
) {
    val baseMetaText = mediaMetaText(item)
    val combinedText = if (sortMetaText.isNotBlank() && sortMetaText != baseMetaText) {
        stringResource(R.string.folder_list_meta_combined_format, baseMetaText, sortMetaText)
    } else {
        baseMetaText
    }
    Text(
        text = combinedText,
        style = AppTextStyles.caption.tabular(),
        color = appDesignPalette.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
