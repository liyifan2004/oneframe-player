/*
[INPUT]: 依赖 Compose foundation.lazy（LazyListScope、item、itemsIndexed）、foundation.ExperimentalFoundationApi、runtime.Composable、ui.res（stringResource、pluralStringResource）、ui.Modifier、ui.unit.dp 无关；依赖 domain（ImportFolderTreeNode、MediaFolderTree）、ui.components（BreadcrumbBar、SectionHeader）、ui.theme（AppLayout、AppSpacing、Motion）、同包 ImportComponents（LimitedAccessBanner、CurrentFolderCard、GroupedRowContainer、FolderNodeRow、DirectMediaRow）与 ImportModels
[OUTPUT]: 导出 internal LazyListScope.ImportDirectoryItems（按受限横幅、面包屑、当前文件夹卡、子文件夹段与直属媒体段顺序追加条目并串联段间距）；文件内私有 importLimitedAccessItem、importBreadcrumbItem、importCurrentFolderItem、importChildrenItems 与 importMediaItems
[POS]: ui/importflow 的导入目录列表条目层。ImportFolderBrowser 的 LazyColumn 内容槽调用 ImportDirectoryItems；每个条目统一叠加 rowContentInset 栅格与 Motion.Enter/Exit 入场/退场动画。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.importflow

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.ImportFolderTreeNode
import com.liyifan.oneframe.domain.MediaFolderTree
import com.liyifan.oneframe.ui.components.BreadcrumbBar
import com.liyifan.oneframe.ui.components.SectionHeader
import com.liyifan.oneframe.ui.theme.AppLayout
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.Motion

@OptIn(ExperimentalFoundationApi::class)
internal fun LazyListScope.importDirectoryItems(
    context: ImportBodyContext,
    currentNode: ImportFolderTreeNode,
) {
    val input = context.input
    val uiState = input.uiState
    var hasPrecedingSection = false
    fun sectionTopSpacing(): Modifier = if (hasPrecedingSection) Modifier.padding(top = AppSpacing.cardGap) else Modifier

    if (input.limitedAccess) {
        importLimitedAccessItem(context)
        hasPrecedingSection = true
    }
    if (uiState.currentPath.isNotEmpty()) {
        importBreadcrumbItem(context, sectionTopSpacing())
        hasPrecedingSection = true
    }
    importCurrentFolderItem(context, currentNode, sectionTopSpacing())
    hasPrecedingSection = true
    if (currentNode.children.isNotEmpty()) {
        importChildrenItems(context, currentNode, sectionTopSpacing())
        hasPrecedingSection = true
    }
    if (currentNode.directMedia.isNotEmpty()) {
        importMediaItems(currentNode, sectionTopSpacing())
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun LazyListScope.importLimitedAccessItem(context: ImportBodyContext) {
    item(key = "limited-banner") {
        LimitedAccessBanner(
            onOpenSettings = context.input.actions.onOpenSettings,
            onRequestMoreAccess = context.input.actions.onRequestMoreAccess,
            modifier = Modifier.padding(horizontal = AppLayout.rowContentInset),
        )
    }
}

private fun LazyListScope.importBreadcrumbItem(context: ImportBodyContext, topSpacing: Modifier) {
    val uiState = context.input.uiState
    item(key = "breadcrumb") {
        BreadcrumbBar(
            crumbs = MediaFolderTree.breadcrumbs(
                path = uiState.currentPath,
                rootLabel = context.derived.rootName,
            ),
            onNavigate = context.input.actions.onEnterDirectory,
            modifier = topSpacing,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun LazyListScope.importCurrentFolderItem(
    context: ImportBodyContext,
    currentNode: ImportFolderTreeNode,
    topSpacing: Modifier,
) {
    val uiState = context.input.uiState
    val derived = context.derived
    item(key = "current-folder") {
        CurrentFolderCard(
            node = currentNode,
            currentPath = uiState.currentPath,
            selectedPaths = derived.selectedPaths,
            onToggleSelection = { context.input.actions.onToggleSelection(uiState.currentPath) },
            importedStatus = derived.importedStatusForPath(uiState.currentPath),
            modifier = topSpacing
                .animateItem(
                    fadeInSpec = Motion.Enter.spec,
                    fadeOutSpec = Motion.Exit.spec,
                )
                .padding(horizontal = AppLayout.rowContentInset),
            enabled = !uiState.isImporting,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun LazyListScope.importChildrenItems(
    context: ImportBodyContext,
    currentNode: ImportFolderTreeNode,
    topSpacing: Modifier,
) {
    item(key = "children-header") {
        SectionHeader(
            title = stringResource(R.string.import_subfolders_title),
            meta = pluralStringResource(
                R.plurals.import_subfolders_meta_format,
                currentNode.children.size,
                currentNode.children.size,
            ),
            modifier = topSpacing.padding(horizontal = AppLayout.rowContentInset),
        )
    }
    val selectedPaths = context.derived.selectedPaths
    val enabled = !context.input.uiState.isImporting
    itemsIndexed(
        items = currentNode.children,
        key = { _, child -> "dir:" + child.path },
        contentType = { _, _ -> "folder-row" },
    ) { index, child ->
        GroupedRowContainer(
            isFirst = index == 0,
            isLast = index == currentNode.children.lastIndex,
            modifier = Modifier.animateItem(
                fadeInSpec = Motion.Enter.spec,
                fadeOutSpec = Motion.Exit.spec,
            ),
        ) {
            FolderNodeRow(
                node = child,
                selected = child.path in selectedPaths,
                coveredByAncestor = MediaFolderTree.isCoveredBySelectedAncestor(
                    child.path,
                    selectedPaths,
                ),
                onEnter = { context.input.actions.onEnterDirectory(child.path) },
                onToggleSelection = { context.input.actions.onToggleSelection(child.path) },
                importedStatus = context.derived.importedStatusForPath(child.path),
                enabled = enabled,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun LazyListScope.importMediaItems(
    currentNode: ImportFolderTreeNode,
    topSpacing: Modifier,
) {
    item(key = "media-header") {
        SectionHeader(
            title = stringResource(R.string.import_direct_media_title),
            meta = pluralStringResource(
                R.plurals.import_section_media_meta_format,
                currentNode.directMedia.size,
                currentNode.directMedia.size,
            ),
            modifier = topSpacing.padding(horizontal = AppLayout.rowContentInset),
        )
    }
    itemsIndexed(
        items = currentNode.directMedia,
        key = { _, media -> "media:" + media.uri },
        contentType = { _, _ -> "media-row" },
    ) { index, media ->
        GroupedRowContainer(
            isFirst = index == 0,
            isLast = index == currentNode.directMedia.lastIndex,
            modifier = Modifier.animateItem(
                fadeInSpec = Motion.Enter.spec,
                fadeOutSpec = Motion.Exit.spec,
            ),
        ) {
            DirectMediaRow(candidate = media)
        }
    }
}
