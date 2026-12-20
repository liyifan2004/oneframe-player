/*
[INPUT]: 依赖 Compose foundation（布局、FlowRow、background、clickable、toggleable、selection、semantics、LocalIndication）、animation（animateColorAsState、fadeIn/fadeOut、slideInVertically/slideOutVertically、EnterTransition/ExitTransition）、animation.core.SpringSpec、Material3（Icon、Surface、Text）、runtime（Composable、CompositionLocalProvider、getValue、remember）、LocalLayoutDirection、LocalDensity、ui.res.stringResource 与 R.string/R.plurals 导入页资源；依赖 ui.components（AppCheckbox、AppCheckboxOptions、AppLinearProgress、AppPrimaryButton、AppSecondaryButton、AppStatusBanner、AppStatusBannerOptions、AppStatusBannerTone、AppTextButton、LocalAppHaptics、HapticTier、appFocusRing）、ui.formatDuration、ui.theme（appDesignPalette、AppRadii、AppComponentTokens、AppIconSize、AppIcons、AppSize、AppSpacing、AppTextStyles、AppList、Motion、Spacing、rememberAppFocusIndicationForShape、tabular）；依赖 domain.MediaFolderTree、ImportFolderTreeNode、MediaCandidate、MediaType、ImportedFolderStatus、ImportSelectionPreviewPolicy
[OUTPUT]: 提供 rememberImportEnterTransition/rememberImportExitTransition（Motion.Enter / Motion.Exit 淡入 + 位移预设）、ImportBottomBarState/ImportBottomBarActions 与 ImportBottomBar（单行已选摘要、管理入口、导入进度条与取消按钮、错误状态条）、LimitedAccessBanner（AppStatusBanner 警告档 + 主操作「选择更多视频」与次级「去设置」）、GroupedRowContainer、CurrentFolderCard（页面级标题 title 22/600、统一元信息 caption 与 SELECT 触觉）、FolderNodeRow（AppCheckbox 勾选、item 标题、caption 说明与可选路径标签、TAP 触觉）、DirectMediaRow（item 标题与 caption 时长）、ImportedFolderMarkerLabel；提供内部纯函数 shouldShowImportBottomBar、shouldShowImportTopBarRefresh、folderSelectionStateDescription、importedFolderStatus、normalizeImportedFolderPaths 与 selectedFolderRelativeLabel 供单元测试
[POS]: ui/importflow 的导入页行组件与底部汇总栏。ImportScreen 的 LazyColumn、底栏与底部弹层调用这些组件；层级统一为当前文件夹 title 22/600、子文件夹与直属媒体 item 15/500、说明与计数 caption 13/400；状态提示统一复用 W0 AppStatusBanner（错误 Error 档、权限受限 Warning 档）；所有背景与进出过渡使用 Motion spring 与 Enter/Exit 预设；Custom toggleable 与 clickable 接入 LocalAppHaptics 语义挡位（SELECT / TAP），W0 组件自带触觉不重复添加；图标只用 AppIconSize 四档语义尺寸。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.importflow

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.ImportFolderTreeNode
import com.liyifan.oneframe.domain.ImportSelectionPreviewPolicy
import com.liyifan.oneframe.domain.ImportedFolderMarkerPolicy
import com.liyifan.oneframe.domain.ImportedFolderStatus
import com.liyifan.oneframe.domain.MediaCandidate
import com.liyifan.oneframe.domain.MediaFolderTree
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.ui.components.AppCheckbox
import com.liyifan.oneframe.ui.components.AppCheckboxOptions
import com.liyifan.oneframe.ui.components.AppLinearProgress
import com.liyifan.oneframe.ui.components.AppPrimaryButton
import com.liyifan.oneframe.ui.components.AppSecondaryButton
import com.liyifan.oneframe.ui.components.AppStatusBanner
import com.liyifan.oneframe.ui.components.AppStatusBannerOptions
import com.liyifan.oneframe.ui.components.AppStatusBannerTone
import com.liyifan.oneframe.ui.components.AppTextButton
import com.liyifan.oneframe.ui.components.HapticTier
import com.liyifan.oneframe.ui.components.LocalAppHaptics
import com.liyifan.oneframe.ui.components.appFocusRing
import com.liyifan.oneframe.ui.formatDuration
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppList
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSize
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndicationForShape
import com.liyifan.oneframe.ui.theme.tabular

private val ImportColorMotionSpec: SpringSpec<Color> = SpringSpec(
    dampingRatio = Motion.micro.dampingRatio,
    stiffness = Motion.micro.stiffness,
)

private val ImportEnterSlideSpec: SpringSpec<IntOffset> = SpringSpec(
    dampingRatio = Motion.Enter.spec.dampingRatio,
    stiffness = Motion.Enter.spec.stiffness,
)

private val ImportExitSlideSpec: SpringSpec<IntOffset> = SpringSpec(
    dampingRatio = Motion.Exit.spec.dampingRatio,
    stiffness = Motion.Exit.spec.stiffness,
)

/** 导入页进入过渡：淡入 + 位移 Y 8dp→0，使用 Motion.Enter。 */
@Composable
internal fun rememberImportEnterTransition(): EnterTransition {
    val density = LocalDensity.current
    val offsetPx = remember(density) { with(density) { Motion.Enter.offsetY.roundToPx() } }
    return remember(offsetPx) {
        fadeIn(animationSpec = Motion.Enter.spec) +
            slideInVertically(animationSpec = ImportEnterSlideSpec) { offsetPx }
    }
}

/** 导入页退出过渡：淡出 + 位移 Y 0→4dp，使用 Motion.Exit。 */
@Composable
internal fun rememberImportExitTransition(): ExitTransition {
    val density = LocalDensity.current
    val offsetPx = remember(density) { with(density) { Motion.Exit.offsetY.roundToPx() } }
    return remember(offsetPx) {
        fadeOut(animationSpec = Motion.Exit.spec) +
            slideOutVertically(animationSpec = ImportExitSlideSpec) { offsetPx }
    }
}

/** 底栏显示规则：有媒体与已选文件夹且非扫描中才显示。 */
internal fun shouldShowImportBottomBar(
    hasMedia: Boolean,
    folderCount: Int,
    isLoading: Boolean,
): Boolean = hasMedia && folderCount > 0 && !isLoading

/** 顶栏刷新显示规则：空态/错误态/扫描中/导入中与扫描失败常驻条存在时不重复给刷新入口。 */
internal fun shouldShowImportTopBarRefresh(
    hasMedia: Boolean,
    isLoading: Boolean,
    isImporting: Boolean,
    scanFailed: Boolean,
): Boolean {
    if (!hasMedia || scanFailed) return false
    return !isLoading && !isImporting
}

/** 给持久状态条挂载 polite liveRegion，合并子节点供读屏单次播报。 */
internal fun Modifier.importStatusLiveRegion(): Modifier = semantics(mergeDescendants = true) {
    liveRegion = LiveRegionMode.Polite
}

data class ImportBottomBarState(
    val folderCount: Int,
    val mediaCount: Int,
    val totalSizeBytes: Long,
    val isImporting: Boolean,
    val importProgress: ImportProgress?,
    val errorMessage: String?,
)

data class ImportBottomBarActions(
    val onImportClick: () -> Unit,
    val onCancelImport: () -> Unit,
    val onShowSelections: () -> Unit,
    val importButtonModifier: Modifier = Modifier,
    val selectionsButtonModifier: Modifier = Modifier,
)

@Composable
internal fun ImportBottomBar(
    state: ImportBottomBarState,
    actions: ImportBottomBarActions,
    modifier: Modifier = Modifier,
) {
    val palette = appDesignPalette
    val summary = pluralStringResource(
        R.plurals.import_selection_summary_format,
        state.folderCount,
        state.folderCount,
        state.mediaCount,
        ImportSelectionPreviewPolicy.formatSelectionSize(state.totalSizeBytes),
    )
    val progressText = if (state.isImporting) {
        state.importProgress?.let { progress ->
            stringResource(
                R.string.import_importing_progress_format,
                progress.completedFolders,
                progress.totalFolders,
            )
        } ?: stringResource(R.string.import_importing)
    } else {
        null
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.surface),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = AppSpacing.screenHorizontal, vertical = Spacing.s12),
        ) {
            ImportBottomBarErrorMessage(message = state.errorMessage)
            ImportBottomBarSummaryRow(
                summary = summary,
                onShowSelections = actions.onShowSelections,
                selectionsButtonModifier = actions.selectionsButtonModifier,
            )
            if (state.isImporting && progressText != null) {
                ImportBottomBarProgress(
                    progressText = progressText,
                    progress = state.importProgress,
                    onImportClick = actions.onImportClick,
                    onCancelImport = actions.onCancelImport,
                    importButtonModifier = actions.importButtonModifier,
                )
            } else {
                ImportBottomBarImportAction(
                    enabled = state.folderCount > 0,
                    onImportClick = actions.onImportClick,
                    importButtonModifier = actions.importButtonModifier,
                )
            }
        }
    }
}

@Composable
private fun ImportBottomBarErrorMessage(message: String?) {
    if (message == null) return
    AppStatusBanner(
        title = message,
        modifier = Modifier
            .fillMaxWidth()
            .importStatusLiveRegion(),
        options = AppStatusBannerOptions(tone = AppStatusBannerTone.Error),
    )
    Spacer(Modifier.height(AppSpacing.inlineGap))
}

@Composable
private fun ImportBottomBarImportAction(
    enabled: Boolean,
    onImportClick: () -> Unit,
    importButtonModifier: Modifier,
) {
    Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
    AppPrimaryButton(
        text = stringResource(R.string.import_import_to_library),
        onClick = onImportClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .then(importButtonModifier),
    )
}

@Composable
private fun ImportBottomBarSummaryRow(
    summary: String,
    onShowSelections: () -> Unit,
    selectionsButtonModifier: Modifier,
) {
    val palette = appDesignPalette
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = summary,
            style = AppTextStyles.caption.tabular(),
            color = palette.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        AppTextButton(
            onClick = onShowSelections,
            modifier = Modifier
                .heightIn(min = AppSize.TouchTarget)
                .then(selectionsButtonModifier),
        ) {
            Text(
                text = stringResource(R.string.import_selected_folders_manage),
                color = palette.accent,
            )
        }
    }
}

@Composable
private fun ImportBottomBarProgress(
    progressText: String,
    progress: ImportProgress?,
    onImportClick: () -> Unit,
    onCancelImport: () -> Unit,
    importButtonModifier: Modifier,
) {
    Spacer(Modifier.height(AppSpacing.inlineGap))
    AppLinearProgress(
        fraction = importProgressFraction(
            completedFolders = progress?.completedFolders ?: 0,
            totalFolders = progress?.totalFolders ?: 0,
        ),
        contentDescription = progressText,
    )
    Spacer(Modifier.height(AppSpacing.inlineGap))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppPrimaryButton(
            text = progressText,
            onClick = onImportClick,
            enabled = false,
            loading = true,
            modifier = Modifier
                .weight(1f)
                .then(importButtonModifier),
        )
        AppSecondaryButton(
            text = stringResource(R.string.import_cancel_import),
            onClick = onCancelImport,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LimitedAccessBanner(
    onOpenSettings: () -> Unit,
    onRequestMoreAccess: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = appDesignPalette
    val bannerShape = RoundedCornerShape(AppRadii.control)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(appDesignPalette.surfaceSunken, bannerShape)
            .padding(bottom = Spacing.s12),
    ) {
        AppStatusBanner(
            title = stringResource(R.string.import_limited_access_title),
            modifier = Modifier
                .fillMaxWidth()
                .importStatusLiveRegion(),
            options = AppStatusBannerOptions(
                message = stringResource(R.string.import_limited_access_message),
                tone = AppStatusBannerTone.Warning,
            ),
        )
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.s16),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s8, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(Spacing.s4),
        ) {
            AppPrimaryButton(
                text = stringResource(R.string.import_select_more_videos),
                onClick = onRequestMoreAccess,
            )
            AppTextButton(
                onClick = onOpenSettings,
                modifier = Modifier.heightIn(min = AppSize.TouchTarget),
            ) {
                Text(
                    text = stringResource(R.string.import_go_to_settings),
                    color = palette.accent,
                )
            }
        }
    }
}

/**
 * 判定文件夹相对已归一化已导入路径集合的标记状态。
 * 先按归一化路径精确匹配，再沿父路径逐段检查祖先是否已导入，避免每行重新归一化整个集合。
 */
internal fun importedFolderStatus(
    nodePath: String,
    normalizedImportedPaths: Set<String>,
): ImportedFolderStatus {
    val normalizedNode = MediaFolderTree.normalizePath(nodePath)
    if (normalizedNode in normalizedImportedPaths) return ImportedFolderStatus.EXACT
    var prefix = normalizedNode
    while (prefix.isNotEmpty()) {
        val slash = prefix.lastIndexOf('/')
        prefix = if (slash < 0) "" else prefix.substring(0, slash)
        if (prefix in normalizedImportedPaths) return ImportedFolderStatus.ANCESTOR_IMPORTED
    }
    return ImportedFolderStatus.NONE
}

internal fun normalizeImportedFolderPaths(importedSourcePaths: Set<String>): Set<String> = ImportedFolderMarkerPolicy.normalizeImportedPaths(importedSourcePaths)

/** 已选文件夹在清单弹层与移除读屏描述中的相对根路径，例如 Movies/2024 -> Movies / 2024（分隔符由界面传入资源值）。 */
internal fun selectedFolderRelativeLabel(
    rootName: String,
    path: String,
    pathSeparator: String,
): String {
    val normalized = MediaFolderTree.normalizePath(path)
    return if (normalized.isEmpty()) {
        rootName
    } else {
        normalized.split('/').joinToString(pathSeparator)
    }
}

internal fun folderSelectionStateDescription(
    selected: Boolean,
    coveredByAncestor: Boolean,
    coveredByAncestorDescription: String = "已包含在上级文件夹中",
    selectedDescription: String = "已选中",
    unselectedDescription: String = "未选中",
): String = when {
    coveredByAncestor -> coveredByAncestorDescription
    selected -> selectedDescription
    else -> unselectedDescription
}

private val GroupedCornerRadius = AppComponentTokens.GroupedCardCornerRadius

private fun groupedRowShape(isFirst: Boolean, isLast: Boolean): Shape = when {
    isFirst && isLast -> RoundedCornerShape(GroupedCornerRadius)
    isFirst -> RoundedCornerShape(
        topStart = GroupedCornerRadius,
        topEnd = GroupedCornerRadius,
    )
    isLast -> RoundedCornerShape(
        bottomStart = GroupedCornerRadius,
        bottomEnd = GroupedCornerRadius,
    )
    else -> RectangleShape
}

/**
 * 分组行容器：整组以 surface 底色与圆角分层，不描边，行间保留单一缩进分隔线。
 */
@Composable
internal fun GroupedRowContainer(
    isFirst: Boolean,
    isLast: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val palette = appDesignPalette
    val density = LocalDensity.current
    val dividerWidthPx = with(density) { AppComponentTokens.HairlineWidth.toPx() }
    val dividerStartPx = with(density) { AppSize.ImportRowDividerInset.toPx() }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = Spacing.s8,
                end = Spacing.s8,
                top = if (isFirst) AppSpacing.cardGap else Spacing.none,
            ),
    ) {
        Surface(
            color = palette.surface,
            shape = groupedRowShape(isFirst, isLast),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawWithContent {
                        drawContent()
                        if (!isLast) {
                            val startX = dividerStartPx.coerceIn(0f, size.width)
                            val dividerY = size.height - dividerWidthPx / 2f
                            drawLine(
                                color = palette.borderHairline,
                                start = Offset(startX, dividerY),
                                end = Offset(size.width, dividerY),
                                strokeWidth = dividerWidthPx,
                            )
                        }
                    },
            ) {
                content()
            }
        }
    }
}

@Composable
private fun importFolderMetaText(
    mediaCount: Int,
    childCount: Int,
    coveredByAncestor: Boolean,
): String {
    val mediaText = pluralStringResource(
        R.plurals.import_folder_meta_media_format,
        mediaCount,
        mediaCount,
    )
    val childrenSuffix = if (childCount > 0) {
        pluralStringResource(
            R.plurals.import_folder_meta_children_suffix,
            childCount,
            childCount,
        )
    } else {
        ""
    }
    val coveredSuffix = if (coveredByAncestor) {
        stringResource(R.string.import_folder_meta_covered_suffix)
    } else {
        ""
    }
    return mediaText + childrenSuffix + coveredSuffix
}

@Composable
internal fun CurrentFolderCard(
    node: ImportFolderTreeNode,
    currentPath: String,
    selectedPaths: Set<String>,
    onToggleSelection: () -> Unit,
    importedStatus: ImportedFolderStatus = ImportedFolderStatus.NONE,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val palette = appDesignPalette
    val normalizedPath = MediaFolderTree.normalizePath(currentPath)
    val directlySelected = normalizedPath in selectedPaths
    val coveredByAncestor = MediaFolderTree.isCoveredBySelectedAncestor(normalizedPath, selectedPaths)
    val checked = directlySelected || coveredByAncestor
    val selectionEnabled = enabled && !coveredByAncestor
    val folderStatusText = when {
        coveredByAncestor -> stringResource(R.string.import_current_folder_covered)
        directlySelected -> stringResource(R.string.import_current_folder_selected)
        else -> stringResource(R.string.import_current_folder_unselected)
    }
    val metaText = importFolderMetaText(
        mediaCount = node.recursiveMediaCount,
        childCount = node.children.size,
        coveredByAncestor = coveredByAncestor,
    )
    val cardShape: Shape = RoundedCornerShape(AppRadii.card)
    val focusIndication = rememberAppFocusIndicationForShape(
        shape = cardShape,
        drawPressOverlay = true,
    )
    val haptics = LocalAppHaptics.current
    val backgroundColor by animateColorAsState(
        targetValue = if (checked) palette.accentSoft else palette.surface,
        animationSpec = ImportColorMotionSpec,
        label = "current-folder-bg",
    )
    val primaryColor = if (checked) palette.onAccentSoft else palette.textPrimary
    val secondaryColor = if (checked) palette.onAccentSoft else palette.textSecondary

    CompositionLocalProvider(LocalIndication provides focusIndication) {
        Surface(
            shape = cardShape,
            color = backgroundColor,
            border = if (checked) {
                BorderStroke(AppComponentTokens.HairlineWidth, palette.accent)
            } else {
                null
            },
            modifier = modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = checked,
                        enabled = selectionEnabled,
                        role = Role.Checkbox,
                        onValueChange = {
                            haptics.perform(HapticTier.SELECT)
                            onToggleSelection()
                        },
                    )
                    .padding(start = Spacing.s4, end = Spacing.s16, top = Spacing.s12, bottom = Spacing.s12),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppCheckbox(
                    checked = checked,
                    onCheckedChange = { onToggleSelection() },
                    options = AppCheckboxOptions(enabled = selectionEnabled),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.import_current_folder_format, node.name),
                        style = AppTextStyles.title,
                        color = primaryColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(AppSpacing.tightGap))
                    Text(
                        text = metaText,
                        style = AppTextStyles.caption.tabular(),
                        color = secondaryColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(AppSpacing.tightGap))
                    Text(
                        text = folderStatusText,
                        style = AppTextStyles.caption,
                        color = secondaryColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (importedStatus != ImportedFolderStatus.NONE) {
                        Spacer(Modifier.height(AppSpacing.tightGap))
                        ImportedFolderMarkerLabel(status = importedStatus, checked = checked)
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportedFolderMarkerLabel(
    status: ImportedFolderStatus,
    checked: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = appDesignPalette
    val label = when (status) {
        ImportedFolderStatus.NONE -> return
        ImportedFolderStatus.EXACT -> stringResource(R.string.import_marker_imported)
        ImportedFolderStatus.ANCESTOR_IMPORTED -> stringResource(R.string.import_marker_ancestor_imported)
    }
    Text(
        text = label,
        style = AppTextStyles.micro,
        color = when {
            checked -> palette.onAccentSoft
            status == ImportedFolderStatus.EXACT -> palette.accent
            else -> palette.textTertiary
        },
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
internal fun FolderNodeRow(
    node: ImportFolderTreeNode,
    selected: Boolean,
    coveredByAncestor: Boolean,
    onEnter: () -> Unit,
    onToggleSelection: () -> Unit,
    importedStatus: ImportedFolderStatus = ImportedFolderStatus.NONE,
    enabled: Boolean = true,
    pathLabel: String? = null,
) {
    val palette = appDesignPalette
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val checked = selected || coveredByAncestor
    val checkboxEnabled = enabled && !coveredByAncestor
    val selectDescription = stringResource(R.string.import_folder_select_content_description, node.name)
    val metaText = importFolderMetaText(
        mediaCount = node.recursiveMediaCount,
        childCount = node.children.size,
        coveredByAncestor = coveredByAncestor,
    )
    val backgroundColor by animateColorAsState(
        targetValue = if (checked) palette.accentSoft else palette.surface,
        animationSpec = ImportColorMotionSpec,
        label = "folder-row-bg",
    )
    val enterInteractionSource = remember { MutableInteractionSource() }
    val haptics = LocalAppHaptics.current
    val primaryColor = if (checked) palette.onAccentSoft else palette.textPrimary
    val secondaryColor = if (checked) palette.onAccentSoft else palette.textSecondary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(backgroundColor),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppCheckbox(
            checked = checked,
            onCheckedChange = { onToggleSelection() },
            options = AppCheckboxOptions(
                enabled = checkboxEnabled,
                contentDescription = selectDescription,
            ),
        )
        Spacer(Modifier.width(Spacing.s8))
        Row(
            modifier = Modifier
                .weight(1f)
                .appFocusRing(
                    interactionSource = enterInteractionSource,
                    drawPressOverlay = true,
                )
                .clickable(
                    interactionSource = enterInteractionSource,
                    indication = null,
                    enabled = enabled,
                    onClickLabel = stringResource(R.string.import_enter_folder_action),
                    role = Role.Button,
                    onClick = {
                        haptics.perform(HapticTier.TAP)
                        onEnter()
                    },
                )
                .padding(vertical = Spacing.s12, horizontal = Spacing.s4),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = AppIcons.FolderOpen,
                contentDescription = null,
                tint = if (checked) palette.accent else palette.textSecondary,
                modifier = Modifier.size(AppIconSize.control),
            )
            Spacer(Modifier.width(AppSpacing.sectionHeaderGap))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = node.name,
                    style = AppTextStyles.item,
                    color = primaryColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (pathLabel != null) {
                    Spacer(Modifier.height(AppSpacing.tightGap))
                    Text(
                        text = pathLabel,
                        style = AppTextStyles.caption,
                        color = secondaryColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(AppSpacing.tightGap))
                Text(
                    text = metaText,
                    style = AppTextStyles.caption.tabular(),
                    color = secondaryColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (importedStatus != ImportedFolderStatus.NONE) {
                    Spacer(Modifier.height(AppSpacing.tightGap))
                    ImportedFolderMarkerLabel(status = importedStatus, checked = checked)
                }
            }
            Icon(
                imageVector = AppIcons.ChevronRight,
                contentDescription = null,
                tint = if (checked) palette.onAccentSoft else palette.textTertiary,
                modifier = Modifier
                    .size(AppIconSize.control)
                    .scale(scaleX = if (isRtl) -1f else 1f, scaleY = 1f),
            )
            Spacer(Modifier.width(Spacing.s12))
        }
    }
}

@Composable
internal fun DirectMediaRow(candidate: MediaCandidate) {
    val palette = appDesignPalette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AppList.mediaRowMinHeight)
            .padding(horizontal = Spacing.s16, vertical = Spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (candidate.mediaType == MediaType.VIDEO) {
                AppIcons.Movie
            } else {
                AppIcons.MusicNote
            },
            contentDescription = if (candidate.mediaType == MediaType.VIDEO) {
                stringResource(R.string.import_media_type_video)
            } else {
                stringResource(R.string.import_media_type_audio)
            },
            tint = palette.textSecondary,
            modifier = Modifier.size(AppIconSize.control),
        )
        Spacer(Modifier.width(AppSpacing.sectionHeaderGap))
        Text(
            text = candidate.title,
            style = AppTextStyles.item,
            color = palette.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (candidate.durationMs > 0L) {
            Spacer(Modifier.width(AppSpacing.inlineGap))
            Text(
                text = formatDuration(candidate.durationMs),
                style = AppTextStyles.caption.tabular(),
                color = palette.textTertiary,
            )
        }
    }
}
