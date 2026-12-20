/*
[INPUT]: 依赖 Compose foundation（BorderStroke、background、layout）、Material3（Icon、Text）、ui.platform.LocalDensity、ui.res.stringResource/pluralStringResource 与 R.string/R.plurals 首页字符串资源；依赖同包 FolderSummary 与 HomeHeroCard.ContinueHeroCard；依赖 ui.components（AppButton、AppButtonOptions、AppButtonVariant、AppIconButton、AppIconButtonOptions、EmptyState、FolderCoverMosaic、AppSpinner、AppSpinnerDefaults、AppDropdownMenu、AppDropdownMenuItem、AppClickableSurface、rememberTelevisionDevice）与 ui.components.tv（TvFolderCard、shouldUseTvComponents）、ui.theme（appDesignPalette、AppSpacing、AppHomeLayout、AppLayout、AppRadii、AppComponentTokens、MediaOverlayTokens、AppIconSize、AppIcons、AppTextStyles、tabular）、domain（FolderCover、MediaType、MediaScanProgress、FolderAliasPolicy、ImportedFolderOrganizationPolicy、ScreenLayoutPolicy、ScreenWidthClass）
[OUTPUT]: 导出 internal 可组合 FolderTile、FolderGroupHeader、EmptyHome 与 folderTileFooterMaxLines、WIDE_HERO_ASPECT_RATIO、shouldUseWideHeroLayout、wideHeroMinHeight、heroProgressStacksVertically 纯规则
[POS]: ui/home 的文件夹卡片与首页空态展示层。FolderTile 以 1dp borderHairline 描边、surface 底色与 AppRadii.card 圆角卡展示 16:9（宽屏 2.8:1）由 FolderCoverMosaic 渲染的文件夹封面（FolderSummary.coverItems 映射为 FolderCover，生成封面以显示名为种子）、item 字阶单行标题与按字体倍率决定行数的 caption 字阶页脚（扫描中显示进行中文案与 accent 文字），更多按钮为整卡同级叠加节点 AppIconButton（必填 hint 为文件夹操作说明，有视频封面时在其后衬 scrimSoft 圆形底并取 overlayTextPrimary 图标色）且菜单关闭后归还触发焦点；TV 设备经 shouldUseTvComponents(rememberTelevisionDevice()) 将该卡分流到 ui/components/tv/TvFolderCard 并保留打开文件夹标签与同一更多菜单，手机/平板保持 AppClickableSurface 路径；FolderGroupHeader 以留白与 AppTextStyles.heading 标题分级并在行尾放 AppButton Ghost 紧凑合并按钮并保留完整目标语义；EmptyHome 提供 AppButton Primary/Secondary 导入与播放网络媒体动作并限宽。续播 Hero 卡片 ContinueHeroCard 位于 HomeHeroCard.kt。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
*/

package com.liyifan.oneframe.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.FolderAliasPolicy
import com.liyifan.oneframe.domain.FolderCover
import com.liyifan.oneframe.domain.ImportedFolderOrganizationPolicy
import com.liyifan.oneframe.domain.MediaScanProgress
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.ScreenLayoutPolicy
import com.liyifan.oneframe.domain.ScreenWidthClass
import com.liyifan.oneframe.ui.components.AppButton
import com.liyifan.oneframe.ui.components.AppButtonOptions
import com.liyifan.oneframe.ui.components.AppButtonVariant
import com.liyifan.oneframe.ui.components.AppClickableSurface
import com.liyifan.oneframe.ui.components.AppDropdownMenu
import com.liyifan.oneframe.ui.components.AppDropdownMenuItem
import com.liyifan.oneframe.ui.components.AppIconButton
import com.liyifan.oneframe.ui.components.AppIconButtonOptions
import com.liyifan.oneframe.ui.components.AppSpinner
import com.liyifan.oneframe.ui.components.AppSpinnerDefaults
import com.liyifan.oneframe.ui.components.EmptyState
import com.liyifan.oneframe.ui.components.FolderCoverMosaic
import com.liyifan.oneframe.ui.components.rememberTelevisionDevice
import com.liyifan.oneframe.ui.components.tv.TvFolderCard
import com.liyifan.oneframe.ui.components.tv.shouldUseTvComponents
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppHomeLayout
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppLayout
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSize
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.tabular

/** 宽屏（≥840dp）Hero 采用横幅限宽与 16:9 比例，避免封面被压成贴边细条。 */
internal const val WIDE_HERO_ASPECT_RATIO: Float = 16f / 9f

/** 字体倍率 ≥ ScreenLayoutPolicy.GRID_LARGE_FONT_SCALE（1.3×）时页脚计数允许两行，避免大字号下计数被截断。 */
internal fun folderTileFooterMaxLines(fontScale: Float): Int = if (fontScale >= ScreenLayoutPolicy.GRID_LARGE_FONT_SCALE) 2 else 1

internal fun shouldUseWideHeroLayout(windowWidthDp: Float): Boolean = ScreenLayoutPolicy.widthClass(windowWidthDp) == ScreenWidthClass.EXPANDED

/** 宽屏 Hero 最小高度随字体倍率抬高，避免 16:9 固定高度裁切大字号按钮与文案。 */
internal fun wideHeroMinHeight(fontScale: Float): Dp = AppHomeLayout.heroMinHeightPortrait * fontScale.coerceAtLeast(1f)

/** 字体倍率 ≥ ScreenLayoutPolicy.GRID_LARGE_FONT_SCALE（1.3×）时 Hero 进度信息改为上下两行避免截断。 */
internal fun heroProgressStacksVertically(fontScale: Float): Boolean = fontScale >= ScreenLayoutPolicy.GRID_LARGE_FONT_SCALE

@Composable
internal fun FolderTile(
    summary: FolderSummary,
    wide: Boolean,
    isScanning: Boolean,
    rescanEnabled: Boolean,
    onClick: () -> Unit,
    onRescanRequest: () -> Unit,
    onCancelRescan: () -> Unit = {},
    scanProgress: MediaScanProgress? = null,
    onRenameRequest: () -> Unit,
    onDeleteRequest: () -> Unit,
    onExpandRequest: (() -> Unit)? = null,
    onMergeToParentRequest: (() -> Unit)? = null,
    onMenuActionTrigger: (FocusRequester) -> Unit = {},
    modifier: Modifier = Modifier,
    cardModifier: Modifier = Modifier,
) {
    val unnamedFolderFallback = stringResource(R.string.settings_stats_unnamed_folder)
    val rootFolderName = stringResource(R.string.home_internal_storage)
    val displayName = if (FolderAliasPolicy.isRootFolder(summary.folder.sourcePath)) {
        rootFolderName
    } else {
        FolderAliasPolicy.displayName(
            summary.folder.name,
            summary.folder.sourcePath,
            unnamedFolderFallback,
        )
    }
    val palette = appDesignPalette
    val density = LocalDensity.current
    val titleLineHeight = with(density) {
        AppTextStyles.item.lineHeight.toDp()
    }
    val titleMinHeight = titleLineHeight + titleLineHeight
    val footerMaxLines = folderTileFooterMaxLines(density.fontScale)
    val footerLineHeight = with(density) {
        AppTextStyles.caption.lineHeight.toDp()
    }
    val footerMinHeight = maxOf(AppSpinnerDefaults.SmallSize, footerLineHeight * footerMaxLines)
    val canRename = !FolderAliasPolicy.isRootFolder(summary.folder.sourcePath)
    val videoLabel = pluralStringResource(
        R.plurals.home_footer_video_count_format,
        summary.videoCount,
        summary.videoCount,
    )
    val audioLabel = pluralStringResource(
        R.plurals.home_footer_audio_count_format,
        summary.audioCount,
        summary.audioCount,
    )
    val folderLabel = pluralStringResource(
        R.plurals.home_footer_folder_count_format,
        summary.subfolderCount,
        summary.subfolderCount,
    )
    val metaSeparator = stringResource(R.string.home_meta_separator)
    val footerText = buildList {
        if (summary.videoCount > 0) add(videoLabel)
        if (summary.audioCount > 0) add(audioLabel)
        if (summary.subfolderCount > 0) add(folderLabel)
    }.joinToString(metaSeparator)
    val folderActionsLabel = stringResource(R.string.home_folder_actions_format, displayName)
    val scanningLabel = stringResource(R.string.home_scanning)
    val scanningProgressLabel = if (scanProgress != null) {
        pluralStringResource(
            R.plurals.home_rescan_progress_format,
            scanProgress.scannedCount,
            scanProgress.scannedCount,
        )
    } else {
        scanningLabel
    }
    val rescanLabel = stringResource(R.string.home_rescan_update)
    val rescanBusyLabel = stringResource(R.string.home_rescan_busy)
    val cancelRescanLabel = stringResource(R.string.home_cancel_rescan)
    val renameLabel = stringResource(R.string.home_rename)
    val removeLabel = stringResource(R.string.home_remove_from_library)
    val internalStorageRootLabel = stringResource(R.string.home_internal_storage_root)
    val internalStorageLabel = stringResource(R.string.home_internal_storage)
    var menuExpanded by remember { mutableStateOf(false) }
    val menuTriggerRequester = remember { FocusRequester() }
    val useTvComponents = shouldUseTvComponents(rememberTelevisionDevice())

    Box(modifier = modifier.fillMaxWidth()) {
        if (useTvComponents) {
            TvFolderCard(
                title = displayName,
                subtitle = when {
                    summary.folder.sourcePath.isEmpty() -> internalStorageRootLabel
                    summary.folder.sourcePath == summary.folder.name -> internalStorageLabel
                    else -> summary.folder.sourcePath
                },
                onClick = onClick,
                onClickLabel = stringResource(R.string.folder_action_open_folder),
                modifier = Modifier.fillMaxWidth(),
                cardModifier = cardModifier,
                titleMinHeight = titleMinHeight,
                coverAspectRatio = if (wide) 2.8f else 16f / 9f,
                cover = {
                    FolderCoverMosaic(
                        covers = summary.coverItems.map { item ->
                            FolderCover(uri = item.uri, isVideo = item.mediaType == MediaType.VIDEO)
                        },
                        seed = displayName,
                        modifier = Modifier.matchParentSize(),
                    )
                },
                footer = {
                    if (isScanning) {
                        Row(
                            modifier = Modifier.heightIn(min = footerMinHeight),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppSpinner(
                                size = AppSpinnerDefaults.SmallSize,
                                strokeWidth = AppSpinnerDefaults.SmallStroke,
                            )
                            Spacer(Modifier.width(AppSpacing.inlineGap))
                            Text(
                                text = scanningProgressLabel,
                                style = AppTextStyles.caption,
                                color = palette.accent,
                                maxLines = footerMaxLines,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        Text(
                            text = footerText,
                            style = AppTextStyles.caption.tabular(),
                            color = palette.textSecondary,
                            maxLines = footerMaxLines,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.heightIn(min = footerMinHeight),
                        )
                    }
                },
            )
        } else {
            val tileShape = RoundedCornerShape(AppRadii.card)
            AppClickableSurface(
                onClick = onClick,
                shape = tileShape,
                color = palette.surface,
                border = BorderStroke(AppComponentTokens.CardBorderWidth, palette.borderHairline),
                focusCornerRadius = AppRadii.card,
                modifier = cardModifier.fillMaxWidth(),
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(if (wide) 2.8f else 16f / 9f),
                    ) {
                        FolderCoverMosaic(
                            covers = summary.coverItems.map { item ->
                                FolderCover(uri = item.uri, isVideo = item.mediaType == MediaType.VIDEO)
                            },
                            seed = displayName,
                            modifier = Modifier.matchParentSize(),
                        )
                    }
                    Column(
                        modifier = Modifier.padding(
                            start = Spacing.s12,
                            end = Spacing.s12,
                            top = Spacing.s12,
                            bottom = Spacing.s12,
                        ),
                    ) {
                        Text(
                            text = displayName,
                            style = AppTextStyles.item,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(Spacing.s4))
                        if (isScanning) {
                            Row(
                                modifier = Modifier.heightIn(min = footerMinHeight),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AppSpinner(
                                    size = AppSpinnerDefaults.SmallSize,
                                    strokeWidth = AppSpinnerDefaults.SmallStroke,
                                )
                                Spacer(Modifier.width(AppSpacing.inlineGap))
                                Text(
                                    text = scanningProgressLabel,
                                    style = AppTextStyles.caption,
                                    color = palette.accent,
                                    maxLines = footerMaxLines,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else {
                            Text(
                                text = footerText,
                                style = AppTextStyles.caption.tabular(),
                                color = palette.textSecondary,
                                maxLines = footerMaxLines,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.heightIn(min = footerMinHeight),
                            )
                        }
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(Spacing.s8),
        ) {
            val hasCover = summary.coverItems.any { it.mediaType == MediaType.VIDEO }
            Box(
                modifier = Modifier.focusRequester(menuTriggerRequester),
                contentAlignment = Alignment.Center,
            ) {
                if (hasCover) {
                    Box(
                        modifier = Modifier
                            .size(AppIconSize.s40)
                            .clip(AppRadii.pill)
                            .background(MediaOverlayTokens.scrimSoft),
                    )
                }
                AppIconButton(
                    icon = AppIcons.MoreVert,
                    hint = folderActionsLabel,
                    onClick = { menuExpanded = true },
                    options = AppIconButtonOptions(
                        tint = if (hasCover) {
                            MediaOverlayTokens.OverlayTextPrimary
                        } else {
                            palette.textSecondary
                        },
                    ),
                )
            }
            AppDropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                returnFocusRequester = menuTriggerRequester,
            ) {
                AppDropdownMenuItem(
                    enabled = isScanning || rescanEnabled,
                    text = {
                        Text(
                            text = when {
                                isScanning -> cancelRescanLabel
                                !rescanEnabled -> rescanBusyLabel
                                else -> rescanLabel
                            },
                            style = AppTextStyles.body,
                            color = if (!isScanning && !rescanEnabled) {
                                palette.textTertiary
                            } else {
                                palette.textPrimary
                            },
                        )
                    },
                    leadingIcon = {
                        if (isScanning) {
                            AppSpinner(
                                size = AppSpinnerDefaults.SmallSize,
                                strokeWidth = AppSpinnerDefaults.SmallStroke,
                            )
                        } else {
                            Icon(
                                imageVector = AppIcons.Refresh,
                                contentDescription = null,
                                tint = if (rescanEnabled) {
                                    palette.textSecondary
                                } else {
                                    palette.textTertiary
                                },
                                modifier = Modifier.size(AppIconSize.control),
                            )
                        }
                    },
                    onClick = {
                        menuExpanded = false
                        if (isScanning) onCancelRescan() else onRescanRequest()
                    },
                )
                if (summary.subfolderCount > 0 && onExpandRequest != null) {
                    AppDropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.home_folder_action_expand_subfolders),
                                style = AppTextStyles.body,
                                color = palette.textPrimary,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = AppIcons.FolderOpen,
                                contentDescription = null,
                                tint = palette.textSecondary,
                                modifier = Modifier.size(AppIconSize.control),
                            )
                        },
                        modifier = Modifier.heightIn(min = AppSize.TouchTarget),
                        onClick = {
                            menuExpanded = false
                            onMenuActionTrigger(menuTriggerRequester)
                            onExpandRequest()
                        },
                    )
                }
                if (onMergeToParentRequest != null) {
                    val mergeTargetName = ImportedFolderOrganizationPolicy.mergeTargetName(
                        ImportedFolderOrganizationPolicy.parentGroupKey(
                            summary.folder.sourcePath,
                        ),
                        rootFolderName,
                    )
                    AppDropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(
                                    R.string.home_merge_to_parent_format,
                                    mergeTargetName,
                                ),
                                style = AppTextStyles.body,
                                color = palette.textPrimary,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = AppIcons.Merge,
                                contentDescription = null,
                                tint = palette.textSecondary,
                                modifier = Modifier.size(AppIconSize.control),
                            )
                        },
                        modifier = Modifier.heightIn(min = AppSize.TouchTarget),
                        onClick = {
                            menuExpanded = false
                            onMenuActionTrigger(menuTriggerRequester)
                            onMergeToParentRequest()
                        },
                    )
                }
                if (canRename) {
                    AppDropdownMenuItem(
                        text = {
                            Text(
                                text = renameLabel,
                                style = AppTextStyles.body,
                                color = palette.textPrimary,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = AppIcons.Edit,
                                contentDescription = null,
                                tint = palette.textSecondary,
                                modifier = Modifier.size(AppIconSize.control),
                            )
                        },
                        modifier = Modifier.heightIn(min = AppSize.TouchTarget),
                        onClick = {
                            menuExpanded = false
                            onMenuActionTrigger(menuTriggerRequester)
                            onRenameRequest()
                        },
                    )
                }
                AppDropdownMenuItem(
                    destructive = true,
                    text = {
                        Text(
                            text = removeLabel,
                            style = AppTextStyles.body,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = AppIcons.DeleteOutline,
                            contentDescription = null,
                            tint = palette.danger,
                            modifier = Modifier.size(AppIconSize.control),
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onMenuActionTrigger(menuTriggerRequester)
                        onDeleteRequest()
                    },
                )
            }
        }
    }
}

@Composable
internal fun FolderGroupHeader(
    title: String,
    folderCount: Int,
    mergeTargetName: String,
    onMergeClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = AppSpacing.tightGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val palette = appDesignPalette
        Icon(
            imageVector = AppIcons.FolderOpen,
            contentDescription = null,
            tint = palette.textSecondary,
            modifier = Modifier.size(AppIconSize.control),
        )
        Spacer(Modifier.width(AppSpacing.inlineGap))
        Text(
            text = pluralStringResource(
                R.plurals.home_folder_group_title_format,
                folderCount,
                title,
                folderCount,
            ),
            style = AppTextStyles.heading,
            color = palette.textPrimary,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(Spacing.s4))
        val mergeDescription = stringResource(R.string.home_merge_to_parent_format, mergeTargetName)
        AppButton(
            text = stringResource(R.string.home_merge_short),
            onClick = onMergeClick,
            variant = AppButtonVariant.Ghost,
            modifier = Modifier.semantics { contentDescription = mergeDescription },
        )
    }
}

@Composable
internal fun EmptyHome(
    onImportClick: () -> Unit,
    onNetworkMediaClick: (() -> Unit)? = null,
    actionModifier: Modifier = Modifier,
) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        EmptyState(
            icon = AppIcons.FolderOpen,
            title = stringResource(R.string.home_empty_title),
            description = stringResource(R.string.home_empty_description),
            modifier = Modifier.widthIn(max = AppLayout.dialogMaxWidth),
            action = {
                val hasSecondaryAction = onNetworkMediaClick != null
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AppButton(
                        text = stringResource(R.string.home_import_folder),
                        onClick = onImportClick,
                        variant = AppButtonVariant.Primary,
                        options = AppButtonOptions(leadingIcon = AppIcons.Add),
                        modifier = if (hasSecondaryAction) {
                            actionModifier.fillMaxWidth()
                        } else {
                            actionModifier
                        },
                    )
                    if (onNetworkMediaClick != null) {
                        Spacer(Modifier.height(AppSpacing.controlGap))
                        AppButton(
                            text = stringResource(R.string.home_network_media),
                            onClick = onNetworkMediaClick,
                            variant = AppButtonVariant.Secondary,
                            options = AppButtonOptions(leadingIcon = AppIcons.Link),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            },
        )
    }
}
