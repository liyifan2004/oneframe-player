/*
[INPUT]: 依赖 Compose animation（AnimatedVisibility、fadeIn/fadeOut、slideInVertically/slideOutVertically）、foundation（ExperimentalFoundationApi、combinedClickable、border、background、interaction.MutableInteractionSource、Arrangement、FlowRow、布局）、Material3（Text、MaterialTheme shapes）、runtime（mutableStateOf/remember）、platform.LocalDensity、semantics（Role/selected）、ui（draw.clip、res.stringResource 与 R.string.folder_* 资源）、ui.components（AppMediaCard、MediaTagChips、WatchStatusBadge、interactivePointerIcon、rememberTelevisionDevice、rememberTelevisionOrKeyboardInput、LocalAppHaptics、HapticTier）与 ui.components.tv（TvMediaCard、shouldUseTvComponents）、ui.theme（AppIconSize、AppSpacing、Motion、AppTextStyles、appDesignPalette、AppComponentTokens、AppRadii、MediaOverlayTokens、rememberAppFocusIndicationForShape）与 ui.navigation（LocalMediaSharedTransitionActive、shouldHideSharedContainerOverlays）、data.MediaItemEntity、domain（MediaType、MediaWatchStatusPolicy、TagSummary）；依赖同包 FOLDER_GRID_CARD_ASPECT_RATIO、FolderMediaActionsMenu、SelectionMarker、MediaMoreActionsButton、FavoriteToggleButton、MediaMetaText
[OUTPUT]: 导出 internal MediaGridTile（目录媒体网格卡，经共享 AppMediaCard 渲染缩略图、时长角标、续播进度条、高亮标题与相对路径/元信息槽并向其传入 mediaSharedTransitionId=item.id 参与播放页共享容器转场；TV 设备经 ui.components.tv.TvMediaCard 承载同一内容与底部操作行；新增可选 modifier 参数由列表项动画传入）
[POS]: ui/folder 的媒体网格卡视觉层。整卡在手机/平板路径 combinedClickable 声明 Role.Button 并经独立 MutableInteractionSource 与 rememberAppFocusIndicationForShape(shapes.medium) 接入共享焦点环（TV 与键盘只留焦点环，不放大）并经 interactivePointerIcon 显示桌面手型指针，点击触发 TAP 或选择切换 SELECT 触觉、长按触发 TAP 或选择切换 SELECT 触觉；TV 设备经 shouldUseTvComponents(rememberTelevisionDevice()) 分流到 ui/components/tv/TvMediaCard（保留点击/长按标签、选中语义与收藏/更多操作行）。共享转场进行中按 shouldHideSharedContainerOverlays 隐藏右上叠加层只保留封面画面；更多操作按钮在封面右上角统一衬 MediaOverlayTokens.scrim 圆底并取 OverlayTextPrimary 图标色（视频与音频一致），圆形衬底经 MediaMoreActionsButton 传 options circular = true 使按压覆盖层同为圆形；媒体缩略图与文件夹封面共用 FOLDER_GRID_CARD_ASPECT_RATIO（16:10）；非多选态在封面右上角（Alignment.TopEnd、Spacing.s8 内边距）叠加更多操作按钮（触屏仅此按钮，TV/键盘输入另加左置收藏星标，顺序为星标在左、更多在右，间距 AppSpacing.controlGap 8dp），卡片外列不预留底部操作条，视频封面时更多按钮衬 40dp scrimSoft 圆形底并取 overlayTextPrimary 图标色、非视频取 textSecondary；右上叠加层与选中边框、缩略图左上选中标记载体经 Motion.Enter / Motion.Exit 淡入淡出并以 Motion.shortSpring<IntOffset>()/Motion.microSpring<IntOffset>() 位移进出，多选态隐藏右上叠加层；选中态叠加 accent 边框与选中标记，常态无边框；缩略图、时长角标、仅观看中条目显示的续播进度条（已看完/未看不绘制）、高亮标题（AppTextStyles.item）与相对路径/元信息槽委托共享 AppMediaCard 渲染，观看状态徽标或选中标记经缩略图左上叠加槽挂载，标题下方以单个 FlowRow 短信息块把类型元信息与非多选态标签芯片就近成组展示；长按与按钮菜单经共享 FolderMediaActionsMenu（含 onPlaybackHistory 播放记录入口）挂在封面右上角 ⋮ 按钮同一 Box 内使菜单右对齐锚定 ⋮，统一 AppDropdownMenuItem、48dp 菜单项高与全项图标列并在关闭后归还实际触发节点，重命名回调、编辑标签回调与移除确认回调透出实际挂载的 requester 供弹层关闭归还，隐藏动作经 onHide 直接触发；不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.MediaWatchStatusPolicy
import com.liyifan.oneframe.domain.TagSummary
import com.liyifan.oneframe.ui.components.AppIconButtonOptions
import com.liyifan.oneframe.ui.components.AppMediaCard
import com.liyifan.oneframe.ui.components.HapticTier
import com.liyifan.oneframe.ui.components.LocalAppHaptics
import com.liyifan.oneframe.ui.components.MediaTagChips
import com.liyifan.oneframe.ui.components.WatchStatusBadge
import com.liyifan.oneframe.ui.components.interactivePointerIcon
import com.liyifan.oneframe.ui.components.rememberTelevisionDevice
import com.liyifan.oneframe.ui.components.rememberTelevisionOrKeyboardInput
import com.liyifan.oneframe.ui.components.tv.TvMediaCard
import com.liyifan.oneframe.ui.components.tv.shouldUseTvComponents
import com.liyifan.oneframe.ui.navigation.LocalMediaSharedTransitionActive
import com.liyifan.oneframe.ui.navigation.shouldHideSharedContainerOverlays
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndicationForShape

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun MediaGridTile(
    item: MediaItemEntity,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    highlightQuery: String = "",
    searchSubpath: String = "",
    tags: List<TagSummary> = emptyList(),
    onEditTags: ((FocusRequester) -> Unit)? = null,
    onRequestRename: ((FocusRequester) -> Unit)? = null,
    onHide: (() -> Unit)? = null,
    onRequestRemove: ((FocusRequester) -> Unit)? = null,
    onPlaybackHistory: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val keyboardOrTvInput = rememberTelevisionOrKeyboardInput()
    val progress = MediaWatchStatusPolicy.unfinishedProgressFraction(
        positionMs = item.positionMs,
        durationMs = item.durationMs,
        lastPlayedAt = item.lastPlayedAt,
        isWatchedCompleted = item.isWatchedCompleted,
    )
    val shape = MaterialTheme.shapes.medium
    val interactionSource = remember { MutableInteractionSource() }
    val focusIndication = rememberAppFocusIndicationForShape(
        shape = shape,
        drawPressOverlay = true,
    )
    val haptics = LocalAppHaptics.current
    val density = LocalDensity.current
    val enterOffsetY = remember(density) { with(density) { Motion.Enter.offsetY.roundToPx() } }
    val exitOffsetY = remember(density) { with(density) { Motion.Exit.offsetY.roundToPx() } }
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
    val hideSharedTileOverlay = shouldHideSharedContainerOverlays(
        mediaId = item.id,
        transitionActive = LocalMediaSharedTransitionActive.current,
    )
    val openMoreMenu: () -> Unit = {
        menuOpenedFromButton = true
        menuExpanded = true
    }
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
    val thumbnailOverlay: @Composable BoxScope.() -> Unit = {
        AnimatedVisibility(
            visible = isSelectionMode,
            modifier = Modifier.align(Alignment.TopStart),
            enter = fadeIn(animationSpec = Motion.Enter.spec) +
                slideInVertically(animationSpec = Motion.shortSpring<IntOffset>()) { enterOffsetY },
            exit = fadeOut(animationSpec = Motion.Exit.spec) +
                slideOutVertically(animationSpec = Motion.microSpring<IntOffset>()) { exitOffsetY },
        ) {
            SelectionMarker(
                isSelected = isSelected,
                modifier = Modifier.padding(Spacing.s4),
            )
        }
        if (!isSelectionMode) {
            WatchStatusBadge(
                positionMs = item.positionMs,
                durationMs = item.durationMs,
                lastPlayedAt = item.lastPlayedAt,
                isWatchedCompleted = item.isWatchedCompleted,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(Spacing.s4),
            )
        }
    }
    val subtitleContent: (@Composable () -> Unit)? = if (searchSubpath.isNotBlank()) {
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
    }
    val metaContent: @Composable () -> Unit = {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
            verticalArrangement = Arrangement.spacedBy(Spacing.s4),
        ) {
            MediaMetaText(item = item)
            if (!isSelectionMode) {
                MediaTagChips(tags = tags, onEditTags = null)
            }
        }
    }
    Box(modifier = modifier.fillMaxWidth()) {
        if (useTvComponents) {
            TvMediaCard(
                title = item.title,
                uri = item.uri,
                mediaType = item.mediaType,
                onClick = onClick,
                modifier = Modifier.fillMaxWidth(),
                cardModifier = Modifier.focusRequester(rowMenuTriggerRequester),
                onLongClick = {
                    if (isSelectionMode) {
                        onLongClick()
                    } else {
                        menuOpenedFromButton = false
                        menuExpanded = true
                    }
                },
                onClickLabel = clickLabel,
                onLongClickLabel = longClickLabel,
                selected = if (isSelectionMode) isSelected else null,
                durationMs = item.durationMs,
                progressFraction = progress,
                highlightQuery = highlightQuery,
                thumbnailOverlay = thumbnailOverlay,
                subtitle = subtitleContent,
                meta = metaContent,
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .interactivePointerIcon()
                    .focusRequester(rowMenuTriggerRequester)
                    .combinedClickable(
                        interactionSource = interactionSource,
                        indication = focusIndication,
                        onClickLabel = clickLabel,
                        onLongClickLabel = longClickLabel,
                        role = Role.Button,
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
                        onClick = {
                            haptics.perform(if (isSelectionMode) HapticTier.SELECT else HapticTier.TAP)
                            onClick()
                        },
                    )
                    .semantics { if (isSelectionMode) selected = isSelected },
            ) {
                AppMediaCard(
                    title = item.title,
                    uri = item.uri,
                    mediaType = item.mediaType,
                    durationMs = item.durationMs,
                    progressFraction = progress,
                    highlightQuery = highlightQuery,
                    thumbnailAspectRatio = FOLDER_GRID_CARD_ASPECT_RATIO,
                    shape = shape,
                    thumbnailShape = shape,
                    titleStyle = AppTextStyles.item,
                    thumbnailOverlay = thumbnailOverlay,
                    subtitle = subtitleContent,
                    meta = metaContent,
                    mediaSharedTransitionId = item.id,
                )
            }
        }
        if (!useTvComponents) {
            AnimatedVisibility(
                visible = isSelected,
                modifier = Modifier.matchParentSize(),
                enter = fadeIn(animationSpec = Motion.Enter.spec),
                exit = fadeOut(animationSpec = Motion.Exit.spec),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .border(AppComponentTokens.SelectionBorderWidth, appDesignPalette.accent, shape),
                )
            }
        }
        AnimatedVisibility(
            visible = !isSelectionMode,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(Spacing.s8),
            enter = fadeIn(animationSpec = Motion.Enter.spec) +
                slideInVertically(animationSpec = Motion.shortSpring<IntOffset>()) { enterOffsetY },
            exit = fadeOut(animationSpec = Motion.Exit.spec) +
                slideOutVertically(animationSpec = Motion.microSpring<IntOffset>()) { exitOffsetY },
        ) {
            Row(
                modifier = Modifier.graphicsLayer {
                    alpha = if (hideSharedTileOverlay) 0f else 1f
                },
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (keyboardOrTvInput) {
                    FavoriteToggleButton(
                        title = item.title,
                        isFavorite = item.isFavorite,
                        onClick = onToggleFavorite,
                    )
                }
                Box {
                    Box(
                        modifier = Modifier
                            .size(AppIconSize.s40)
                            .clip(AppRadii.pill)
                            .background(MediaOverlayTokens.scrim),
                        contentAlignment = Alignment.Center,
                    ) {
                        MediaMoreActionsButton(
                            title = item.title,
                            onClick = openMoreMenu,
                            focusRequester = moreButtonRequester,
                            options = AppIconButtonOptions(
                                circular = true,
                                tint = MediaOverlayTokens.OverlayTextPrimary,
                            ),
                        )
                    }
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
            }
        }
    }
}
