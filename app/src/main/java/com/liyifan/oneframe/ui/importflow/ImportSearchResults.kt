/*
[INPUT]: 依赖 Compose foundation（Box/BoxWithConstraints/LazyColumn/itemsIndexed/PaddingValues/verticalScroll/rememberScrollState）、Material3（Icon/Text）、语义 liveRegion、ui.res.stringResource 与 R.string 导入搜索资源；依赖 domain.FolderTreeSearchRow、ImportFolderTreeNode、MediaFolderTree、ScreenLayoutPolicy；依赖同包 GroupedRowContainer、FolderNodeRow、LimitedAccessBanner、importedFolderStatus、normalizeImportedFolderPaths；依赖 ui.components（EmptyState、AppPrimaryButton、SectionHeader）、ui.theme（appDesignPalette、AppIconSize、AppIcons、AppLayout、AppSpacing、Spacing、AppTextStyles、Motion、tabular）
[OUTPUT]: 导出内部可组合函数 FolderSearchResults（每个命中文件夹独立完整路径卡片，标题在上、路径说明在下，支持传入本地化 rootLabel）与 FolderSearchContextRow（祖先上下文行）
[POS]: ui/importflow 的搜索态结果渲染层。仅渲染 FolderTreeSearchPolicy 命中行，每个命中项作为独立卡片，路径说明经 FolderNodeRow 的 pathLabel 放在标题下方（caption 13/400），避免共享祖先上下文断裂；标题、路径与卡片统一叠加 groupedInset 与 rowContentInset 形成 16dp 栅格；已导入判定按预归一化集合 O(路径段数) 计算；限制访问横幅复用 LimitedAccessBanner；搜索无结果空态使用 SearchOff 图标并由 EmptyState 统一播报 polite liveRegion，可滚动并消费 bottomInset/IME 避免键盘遮挡清除按钮；卡片入场使用 LazyItemScope 的 Motion.Enter / Motion.Exit；列表与空态按 ScreenLayoutPolicy.contentMaxWidthDp 限宽居中。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.importflow

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.FolderTreeSearchRow
import com.liyifan.oneframe.domain.ImportFolderTreeNode
import com.liyifan.oneframe.domain.MediaFolderTree
import com.liyifan.oneframe.domain.ScreenLayoutPolicy
import com.liyifan.oneframe.ui.components.AppPrimaryButton
import com.liyifan.oneframe.ui.components.EmptyState
import com.liyifan.oneframe.ui.components.SectionHeader
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppLayout
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

@OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun FolderSearchResults(
    rows: List<FolderTreeSearchRow>,
    rootLabel: String = "",
    selectedPaths: Set<String>,
    importedSourcePaths: Set<String> = emptySet(),
    limitedAccess: Boolean,
    onOpenSettings: () -> Unit,
    onRequestMoreAccess: () -> Unit,
    onEnterDirectory: (String) -> Unit,
    onToggleSelection: (String) -> Unit,
    onClearSearch: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    bottomInset: Dp = Spacing.none,
) {
    val matchedRows = remember(rows) { rows.filter { it.matched } }
    val fallbackRootLabel = remember(rows) { rows.firstOrNull()?.node?.name.orEmpty() }
    val resolvedRootLabel = rootLabel.ifEmpty { fallbackRootLabel }
    val normalizedImportedPaths = remember(importedSourcePaths) {
        normalizeImportedFolderPaths(importedSourcePaths)
    }
    val pathSeparator = stringResource(R.string.import_search_path_separator)
    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.TopCenter,
    ) {
        val maxContentWidth = ScreenLayoutPolicy.contentMaxWidthDp(maxWidth.value)
        val contentModifier = if (maxContentWidth != null) {
            Modifier
                .fillMaxHeight()
                .widthIn(max = maxContentWidth.dp)
                .fillMaxWidth()
        } else {
            Modifier.fillMaxSize()
        }
        if (rows.isEmpty()) {
            Box(
                modifier = contentModifier
                    .verticalScroll(rememberScrollState())
                    .padding(
                        start = AppSpacing.screenHorizontal,
                        end = AppSpacing.screenHorizontal,
                        bottom = bottomInset,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    icon = AppIcons.SearchOff,
                    title = stringResource(R.string.import_search_no_results_title),
                    description = stringResource(R.string.import_search_no_results_description),
                    action = {
                        AppPrimaryButton(
                            text = stringResource(R.string.import_clear_search),
                            onClick = onClearSearch,
                        )
                    },
                )
            }
        } else {
            LazyColumn(
                modifier = contentModifier.focusRestorer(),
                contentPadding = PaddingValues(
                    start = AppLayout.groupedInset,
                    end = AppLayout.groupedInset,
                    top = AppSpacing.screenTop,
                    bottom = AppLayout.screenBottom + bottomInset,
                ),
            ) {
                if (limitedAccess) {
                    item(key = "search-limited-banner", contentType = "banner") {
                        LimitedAccessBanner(
                            onOpenSettings = onOpenSettings,
                            onRequestMoreAccess = onRequestMoreAccess,
                            modifier = Modifier.padding(horizontal = AppLayout.rowContentInset),
                        )
                    }
                }
                item(key = "search-header", contentType = "header") {
                    SectionHeader(
                        title = stringResource(R.string.import_search_results_title),
                        meta = pluralStringResource(
                            R.plurals.import_search_results_meta_format,
                            matchedRows.size,
                            matchedRows.size,
                        ),
                        modifier = Modifier
                            .padding(start = Spacing.s8, end = Spacing.s8, top = AppSpacing.screenTop)
                            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                    )
                }
                itemsIndexed(
                    items = matchedRows,
                    key = { _, row -> "search:" + row.node.path },
                    contentType = { _, _ -> "search-result" },
                ) { _, row ->
                    val pathSegments = buildList {
                        if (resolvedRootLabel.isNotEmpty()) add(resolvedRootLabel)
                        addAll(row.node.path.split('/').filter { it.isNotEmpty() })
                    }
                    GroupedRowContainer(
                        isFirst = true,
                        isLast = true,
                        modifier = Modifier.animateItem(
                            fadeInSpec = Motion.Enter.spec,
                            fadeOutSpec = Motion.Exit.spec,
                        ),
                    ) {
                        FolderNodeRow(
                            node = row.node,
                            selected = row.node.path in selectedPaths,
                            coveredByAncestor = MediaFolderTree.isCoveredBySelectedAncestor(
                                row.node.path,
                                selectedPaths,
                            ),
                            onEnter = { onEnterDirectory(row.node.path) },
                            onToggleSelection = { onToggleSelection(row.node.path) },
                            importedStatus = importedFolderStatus(
                                row.node.path,
                                normalizedImportedPaths,
                            ),
                            enabled = enabled,
                            pathLabel = pathSegments.joinToString(separator = pathSeparator),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun FolderSearchContextRow(node: ImportFolderTreeNode) {
    val palette = appDesignPalette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.s12, vertical = Spacing.s8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = AppIcons.FolderOpen,
            contentDescription = null,
            tint = palette.textTertiary,
            modifier = Modifier.size(AppIconSize.control),
        )
        Spacer(Modifier.width(Spacing.s8))
        Text(
            text = node.name,
            style = AppTextStyles.body,
            color = palette.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}
