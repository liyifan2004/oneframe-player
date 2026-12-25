/*
[INPUT]: 依赖 Compose animation.core.animateFloatAsState、foundation（background、focusGroup、LazyColumn/items、rememberLazyListState、rememberScrollState、verticalScroll、PaddingValues 与布局）、Material3（Icon/Text/MaterialTheme shapes）、ui.res.stringResource/pluralStringResource 与 R.string/R.plurals 的 folder_* 资源、ui.platform.LocalLayoutDirection/LocalDensity 与 DrawScope.scale；依赖同包 FolderUiState、FolderUiActions、SubfolderListRow、FolderGridContent、FolderListContent、FolderGridPolicy.shouldWrapSubfolderMetaText 与 ui.components（AppClickableSurface、BreadcrumbBar、EmptyState、SectionHeader）、ui.theme（AppComponentTokens、AppIconSize、AppIcons、AppSpacing、AppTextStyles、Motion、Spacing、appDesignPalette）、domain.Breadcrumb 与 data.MediaItemEntity
[OUTPUT]: 导出 internal FolderDualPane（展开宽度子文件夹导航双窗格容器，左栏 FolderSubfolderPane 复用 SubfolderListRow 导航语义与面包屑/返回上级，右栏复用 FolderGridContent/FolderListContent 渲染当前目录直属媒体并透传 initialScroll、anchorMediaId 与 onSaveScroll；新增可选 leftPaneVisible 参数默认 true，左栏宽度与分隔线以 Motion.medium / Motion.short spring 过渡）与 internal FolderSubfolderPane（叶目录无子文件夹时仍保留祖先路径、返回上级导航与无子文件夹说明）；文件内私有 FolderBackToParentRow、FolderNoDirectMediaEmpty 与双窗格左栏宽度常量（常规 280dp，大字号 ≥1.3× 加宽 56dp）
[POS]: ui/folder 的展开宽度子文件夹导航双窗格布局层，仅由 FolderScreen 在 shouldUseFolderDualPane(widthClass) 为真且非搜索态时挂载；叶目录（无子文件夹）下左栏不消失，继续展示 BreadcrumbBar、返回上级行与无子文件夹说明，右栏渲染当前目录直属媒体，避免进入叶目录时内容区宽度突变。左栏为当前目录子文件夹导航列表（非多选态展示 BreadcrumbBar 与返回上级行，SubfolderListRow clickable/Role.Button 48dp 触达与共享焦点环，点击经 onNavigate 调用与单栏相同的 openDirectory 进入该目录；currentPath 相对上一次组合发生变化才重置左栏滚动到顶部，配置重建与返回页面保留已存位置；多选态隐藏面包屑与返回上级并禁用子文件夹行），右侧 1dp borderHairline 分隔线；leftPaneVisible 为 false 时左栏宽度以 Motion.medium spring 收拢到 0 并淡出分隔线，归位同理。右栏经 uiState.copy(subfolders = emptyList()) 复用现有网格/列表媒体渲染与筛选 header，列表分支传 contentAlignment = Alignment.TopStart 起始对齐并保留 840dp 可读行宽，媒体数据源与单栏同为 uiState.items；左栏已消费起始安全区，右栏 contentPadding 的 start 归零只承接结束安全区，分隔线两侧左右栅格间距对称（AppSpacing.screenHorizontal）；有子文件夹但当前目录无直属媒体且非搜索/筛选态时展示引导空态；两栏 focusGroup 配合既有方向键焦点遍历。不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.Breadcrumb
import com.liyifan.oneframe.ui.components.AppClickableSurface
import com.liyifan.oneframe.ui.components.BreadcrumbBar
import com.liyifan.oneframe.ui.components.EmptyState
import com.liyifan.oneframe.ui.components.SectionHeader
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.AppThreshold
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

private val FolderDualPaneListWidth = AppThreshold.FolderDualPaneListMinWidth
private val FolderDualPaneLargeFontListWidth = AppThreshold.FolderDualPaneLargeFontListMinWidth

@Composable
internal fun FolderDualPane(
    uiState: FolderUiState,
    crumbs: List<Breadcrumb>,
    header: (@Composable () -> Unit)?,
    actions: FolderUiActions,
    scrollKey: String,
    initialScroll: List<Int>?,
    anchorMediaId: Long? = null,
    onSaveScroll: (String, Int, Int, Long?) -> Unit,
    innerPadding: PaddingValues,
    modifier: Modifier = Modifier,
    leftPaneVisible: Boolean = true,
) {
    val layoutDirection = LocalLayoutDirection.current
    val rightPanePadding = PaddingValues(
        start = Spacing.none,
        top = innerPadding.calculateTopPadding(),
        end = innerPadding.calculateEndPadding(layoutDirection),
        bottom = innerPadding.calculateBottomPadding(),
    )
    val mediaState = remember(uiState) { uiState.copy(subfolders = emptyList()) }
    val listWidth = if (shouldWrapSubfolderMetaText(LocalDensity.current.fontScale)) {
        FolderDualPaneLargeFontListWidth
    } else {
        FolderDualPaneListWidth
    }
    val leftPaneFraction by animateFloatAsState(
        targetValue = if (leftPaneVisible) 1f else 0f,
        animationSpec = Motion.medium,
        label = "folderDualPaneLeftWidth",
    )
    val dividerFraction by animateFloatAsState(
        targetValue = if (leftPaneVisible) 1f else 0f,
        animationSpec = Motion.short,
        label = "folderDualPaneDivider",
    )
    val showNoDirectMediaEmpty = uiState.subfolders.isNotEmpty() &&
        uiState.items.isEmpty() &&
        uiState.mediaInDirectoryCount == 0 &&
        !uiState.hasActiveFilters &&
        !uiState.isSearchActive
    Row(modifier = modifier) {
        if (leftPaneVisible || leftPaneFraction > 0f) {
            Box(
                modifier = Modifier
                    .width(listWidth * leftPaneFraction)
                    .fillMaxHeight()
                    .clipToBounds(),
            ) {
                FolderSubfolderPane(
                    uiState = uiState,
                    crumbs = crumbs,
                    onNavigate = actions.onOpenDirectory,
                    onNavigateUp = actions.onNavigateUp,
                    innerPadding = innerPadding,
                    modifier = Modifier
                        .width(listWidth)
                        .fillMaxHeight(),
                )
            }
            Box(
                modifier = Modifier
                    .graphicsLayer { alpha = dividerFraction }
                    .width(AppComponentTokens.ProgressSeparatorWidth)
                    .fillMaxHeight()
                    .background(appDesignPalette.borderHairline),
            )
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .focusGroup(),
        ) {
            if (showNoDirectMediaEmpty) {
                FolderNoDirectMediaEmpty(
                    innerPadding = rightPanePadding,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (mediaState.gridMode) {
                FolderGridContent(
                    uiState = mediaState,
                    onOpenDirectory = actions.onOpenDirectory,
                    onItemClick = actions.onItemClick,
                    onToggleFavorite = actions.onToggleFavorite,
                    onEditMediaTags = actions.onEditMediaTags,
                    onRequestRenameItem = actions.onRequestRenameItem,
                    onHideItem = actions.onHideItem,
                    onRequestRemoveItem = actions.onRequestRemoveItem,
                    onOpenPlaybackHistory = actions.onOpenPlaybackHistory,
                    onToggleSelection = actions.onToggleSelection,
                    onClearFilters = actions.onClearFilters,
                    onClearSearch = actions.onClearSearch,
                    initialScroll = initialScroll,
                    anchorMediaId = anchorMediaId,
                    onSaveScroll = onSaveScroll,
                    modifier = Modifier.fillMaxSize(),
                    scrollKey = scrollKey,
                    innerPadding = rightPanePadding,
                    header = header,
                )
            } else {
                FolderListContent(
                    uiState = mediaState,
                    onOpenDirectory = actions.onOpenDirectory,
                    onItemClick = actions.onItemClick,
                    onToggleFavorite = actions.onToggleFavorite,
                    onEditMediaTags = actions.onEditMediaTags,
                    onRequestRenameItem = actions.onRequestRenameItem,
                    onHideItem = actions.onHideItem,
                    onRequestRemoveItem = actions.onRequestRemoveItem,
                    onOpenPlaybackHistory = actions.onOpenPlaybackHistory,
                    onToggleSelection = actions.onToggleSelection,
                    onClearFilters = actions.onClearFilters,
                    onClearSearch = actions.onClearSearch,
                    initialScroll = initialScroll,
                    anchorMediaId = anchorMediaId,
                    onSaveScroll = onSaveScroll,
                    modifier = Modifier.fillMaxSize(),
                    scrollKey = scrollKey,
                    innerPadding = rightPanePadding,
                    header = header,
                    contentAlignment = Alignment.TopStart,
                )
            }
        }
    }
}

@Composable
internal fun FolderSubfolderPane(
    uiState: FolderUiState,
    crumbs: List<Breadcrumb>,
    onNavigate: (String) -> Unit,
    onNavigateUp: () -> Unit,
    innerPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val layoutDirection = LocalLayoutDirection.current
    val safeStart = innerPadding.calculateStartPadding(layoutDirection)
    // 仅在路径真正变化时回到顶部；初始组合与配置重建交给 LazyListState 自身恢复滚动位置。
    var handledPath by rememberSaveable { mutableStateOf(uiState.currentPath) }
    LaunchedEffect(uiState.currentPath) {
        if (handledPath != uiState.currentPath) {
            handledPath = uiState.currentPath
            listState.scrollToItem(0)
        }
    }
    LazyColumn(
        state = listState,
        modifier = modifier.focusGroup(),
        contentPadding = PaddingValues(
            start = safeStart + AppSpacing.screenHorizontal,
            end = AppSpacing.screenHorizontal,
            top = AppSpacing.screenTop + innerPadding.calculateTopPadding(),
            bottom = AppSpacing.screenBottom + innerPadding.calculateBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.s4),
    ) {
        if (!uiState.selectionMode) {
            item(key = "dual-breadcrumbs", contentType = "breadcrumbs") {
                BreadcrumbBar(
                    crumbs = crumbs,
                    onNavigate = onNavigate,
                    modifier = Modifier.padding(bottom = Spacing.s4),
                )
            }
            if (uiState.currentPath.isNotEmpty()) {
                item(key = "dual-back-parent", contentType = "back") {
                    FolderBackToParentRow(onClick = onNavigateUp)
                }
            }
        }
        if (uiState.subfolders.isNotEmpty()) {
            item(key = "dual-subfolder-header", contentType = "section-header") {
                SectionHeader(
                    title = stringResource(R.string.folder_section_folders),
                    meta = pluralStringResource(
                        R.plurals.folder_count_format,
                        uiState.subfolders.size,
                        uiState.subfolders.size,
                    ),
                    modifier = Modifier.padding(top = Spacing.s4),
                )
            }
            items(
                items = uiState.subfolders,
                key = { "dual-dir-${it.path}" },
                contentType = { "folder" },
            ) { subfolder ->
                SubfolderListRow(
                    subfolder = subfolder,
                    enabled = !uiState.selectionMode,
                    onClick = { onNavigate(subfolder.path) },
                )
            }
        } else if (uiState.subfolders.isEmpty() && !uiState.selectionMode) {
            item(key = "dual-no-subfolders", contentType = "empty-hint") {
                Text(
                    text = stringResource(R.string.folder_dual_pane_no_subfolders),
                    style = AppTextStyles.caption,
                    color = appDesignPalette.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = Spacing.s4),
                )
            }
        }
    }
}

@Composable
private fun FolderNoDirectMediaEmpty(
    innerPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val layoutDirection = LocalLayoutDirection.current
    val safeStart = innerPadding.calculateStartPadding(layoutDirection)
    val safeEnd = innerPadding.calculateEndPadding(layoutDirection)
    Box(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(
                start = safeStart + AppSpacing.screenHorizontal,
                end = safeEnd + AppSpacing.screenHorizontal,
                top = innerPadding.calculateTopPadding() + AppSpacing.screenTop,
                bottom = innerPadding.calculateBottomPadding() + AppSpacing.screenBottom,
            ),
        contentAlignment = Alignment.Center,
    ) {
        EmptyState(
            icon = AppIcons.FolderOpen,
            title = stringResource(R.string.folder_dual_pane_empty_title),
            description = stringResource(R.string.folder_dual_pane_empty_description),
        )
    }
}

@Composable
private fun FolderBackToParentRow(onClick: () -> Unit) {
    val label = stringResource(R.string.folder_back_to_parent)
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    AppClickableSurface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = appDesignPalette.surface,
        onClickLabel = label,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AppComponentTokens.TouchTarget)
                .padding(horizontal = Spacing.s8, vertical = Spacing.s12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = AppIcons.ArrowBack,
                contentDescription = null,
                tint = appDesignPalette.textSecondary,
                modifier = Modifier
                    .size(AppIconSize.control)
                    .scale(scaleX = if (isRtl) -1f else 1f, scaleY = 1f),
            )
            Spacer(Modifier.width(AppSpacing.sectionHeaderGap))
            Text(
                text = label,
                style = AppTextStyles.item,
                color = appDesignPalette.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
