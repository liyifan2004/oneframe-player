/*
[INPUT]: 依赖 Compose foundation（clickable、combinedClickable、interaction.MutableInteractionSource、collectIsPressedAsState、FlowRow、heightIn、background、布局）、Material3（LocalContentColor、MaterialTheme、ProvideTextStyle）、runtime（Composable、CompositionLocalProvider、remember）、domain.MediaType、ui.components（DurationBadge、HighlightedText、MediaThumbnail、PlaybackProgressBar、HapticTier、LocalAppHaptics）、ui.navigation（LocalMediaSharedTransitionActive、rememberMediaSharedContainerModifier、shouldHideSharedContainerOverlays）、ui.theme（AppSpacing、Spacing、AppComponentTokens、AppList、AppIconSize、AppTextStyles、AppTransparent、appDesignPalette、rememberAppFocusIndicationForShape）与同包 InputDeviceFocus.interactivePointerIcon
[OUTPUT]: 导出 MediaListRow 共享平铺媒体行（可选前导槽、96×54 圆角 8dp 无描边缩略图、左右 16 上下 12 最小高 64 行内边距、底部 1dp borderHairline 缩进 16 分隔线、时长角标、续播进度条、item 字阶两行高亮标题、caption 副信息默认字阶与色、长按与选中态、尾部操作插槽、可访问名称与 onClickLabel、共享形状焦点环、桌面手型指针、整行点击 tap 触觉、紧凑堆叠）
[POS]: ui/components 的六页共享平铺媒体行。搜索、收藏、历史、隐藏与目录页统一经由它渲染无描边缩略图、16/12 行内边距、64dp 最小行高、Role.Button 点击语义与 onClickLabel、经 rememberAppFocusIndicationForShape(shape, drawPressOverlay = false) 按 small 圆角对齐的共享焦点环（指示层不画按压覆盖层）与 item 字阶标题两行省略；整行可点击时触发 tap 档触觉；按压与长按仅在内容同宽范围内绘制单层 surfaceSunken 卡片圆角高亮（drawBehind 左右各内缩 16dp、上下内缩 4dp、圆角 16dp、无描边，避免与分隔线相贴形成描边感），选中态同范围底色 accentSoft 且不叠加静态描边，不得出现主题色块套灰块；副信息与元信息槽默认承接 caption 字阶与次级文字色，页面显式样式仍优先；progressFraction 大于 0 时在缩略图底部叠加 PlaybackProgressBar（accent 已播 + CardProgressTrack 轨道 + 1dp scrimStrong 衬底），缩略图占位类型图标左对齐（CenterStart + 8dp 横向内边距）避开右下角时长角标，时长角标用紧凑横向内边距贴右下角并让出进度条总高 + BadgeContentGap（2dp）；stackActions 为 true 时尾部操作右对齐移至正文下方；onLongClick 启用长按（目录页长按开菜单或切换选择），selected 非空时声明选中语义，leading 承载目录选择标记；调用方以插槽保留页面特有内容（星标、文件名提示、位置高亮、进度文案、菜单与恢复按钮），不持有业务状态；可选 mediaSharedTransitionId 在正值时经 rememberMediaSharedContainerModifier 以 8dp 缩略图形状给缩略图 Box 挂载媒体共享容器，共享转场进行中经 shouldHideSharedContainerOverlays 隐藏时长角标与续播进度条。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.ui.navigation.LocalMediaSharedTransitionActive
import com.liyifan.oneframe.ui.navigation.rememberMediaSharedContainerModifier
import com.liyifan.oneframe.ui.navigation.shouldHideSharedContainerOverlays
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppList
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndicationForShape

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MediaListRow(
    title: String,
    uri: String,
    mediaType: MediaType,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    durationMs: Long = 0L,
    progressFraction: Float = 0f,
    stackActions: Boolean = false,
    onClickLabel: String? = null,
    contentDescription: String? = null,
    highlightQuery: String = "",
    titleAdornment: (@Composable () -> Unit)? = null,
    subtitle: (@Composable () -> Unit)? = null,
    metadata: (@Composable () -> Unit)? = null,
    progressLabel: (@Composable () -> Unit)? = null,
    status: (@Composable () -> Unit)? = null,
    tags: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    mainRowModifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    selected: Boolean? = null,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    showDivider: Boolean = true,
    mediaSharedTransitionId: Long? = null,
) {
    val palette = appDesignPalette
    val clampedProgress = progressFraction.coerceIn(0f, 1f)
    val pressed by interactionSource.collectIsPressedAsState()
    val highlightColor: Color? = when {
        selected == true -> palette.accentSoft
        pressed -> palette.surfaceSunken
        else -> null
    }
    val rowBackground = if (highlightColor != null) {
        Modifier.mediaRowHighlight(highlightColor)
    } else {
        Modifier
    }
    val mainRow: @Composable (Modifier) -> Unit = { rowModifier ->
        MediaListRowMain(
            title = title,
            uri = uri,
            mediaType = mediaType,
            durationMs = durationMs,
            progressFraction = clampedProgress,
            highlightQuery = highlightQuery,
            onClick = onClick,
            onClickLabel = onClickLabel,
            onLongClick = onLongClick,
            onLongClickLabel = onLongClickLabel,
            selected = selected,
            contentDescription = contentDescription,
            interactionSource = interactionSource,
            mediaSharedTransitionId = mediaSharedTransitionId,
            leading = leading,
            titleAdornment = titleAdornment,
            subtitle = subtitle,
            metadata = metadata,
            progressLabel = progressLabel,
            status = status,
            tags = tags,
            modifier = rowModifier.then(mainRowModifier),
        )
    }
    Column(modifier = modifier.fillMaxWidth()) {
        MediaListRowSurface(
            modifier = Modifier.fillMaxWidth().then(rowBackground),
            stackActions = stackActions,
            trailing = trailing,
            mainRow = mainRow,
        )
        if (showDivider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppList.mediaRowPaddingHorizontal)
                    .height(AppComponentTokens.HairlineWidth)
                    .background(palette.borderHairline),
            )
        }
    }
}

@Composable
private fun rememberSharedRowThumbnailModifier(mediaId: Long?, shape: Shape): Modifier {
    if (mediaId == null) return Modifier
    return rememberMediaSharedContainerModifier(mediaId = mediaId, clipShape = shape)
}

@Composable
private fun MediaListRowSurface(
    modifier: Modifier,
    stackActions: Boolean,
    trailing: (@Composable () -> Unit)?,
    mainRow: @Composable (Modifier) -> Unit,
) {
    Box(modifier = modifier) {
        if (stackActions) {
            Column(modifier = Modifier.fillMaxWidth()) {
                mainRow(Modifier.fillMaxWidth())
                if (trailing != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        trailing()
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                mainRow(Modifier.weight(1f))
                trailing?.invoke()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun MediaListRowMain(
    title: String,
    uri: String,
    mediaType: MediaType,
    durationMs: Long,
    progressFraction: Float,
    highlightQuery: String,
    onClick: (() -> Unit)?,
    onClickLabel: String?,
    onLongClick: (() -> Unit)?,
    onLongClickLabel: String?,
    selected: Boolean?,
    contentDescription: String?,
    leading: (@Composable () -> Unit)?,
    titleAdornment: (@Composable () -> Unit)?,
    subtitle: (@Composable () -> Unit)?,
    metadata: (@Composable () -> Unit)?,
    progressLabel: (@Composable () -> Unit)?,
    status: (@Composable () -> Unit)?,
    tags: (@Composable () -> Unit)?,
    interactionSource: MutableInteractionSource,
    modifier: Modifier = Modifier,
    mediaSharedTransitionId: Long? = null,
) {
    val palette = appDesignPalette
    val haptics = LocalAppHaptics.current
    val shape = RoundedCornerShape(AppRadii.control)
    val thumbnailShape = RoundedCornerShape(AppRadii.small)
    val sharedContainerModifier = rememberSharedRowThumbnailModifier(mediaSharedTransitionId, thumbnailShape)
    val hideSharedOverlays = shouldHideSharedContainerOverlays(
        mediaId = mediaSharedTransitionId,
        transitionActive = LocalMediaSharedTransitionActive.current,
    )
    val focusIndication = rememberAppFocusIndicationForShape(shape, drawPressOverlay = false)
    val interactionModifier = when {
        onLongClick != null ->
            Modifier
                .clip(shape)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = focusIndication,
                    onClickLabel = onClickLabel,
                    onLongClickLabel = onLongClickLabel,
                    role = Role.Button,
                    onClick = {
                        if (onClick != null) {
                            haptics.perform(HapticTier.TAP)
                            onClick()
                        }
                    },
                    onLongClick = onLongClick,
                )
        onClick != null ->
            Modifier
                .clip(shape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = focusIndication,
                    onClickLabel = onClickLabel,
                    role = Role.Button,
                    onClick = {
                        haptics.perform(HapticTier.TAP)
                        onClick()
                    },
                )
        else -> Modifier.clip(shape)
    }
    Row(
        modifier = modifier
            .interactivePointerIcon()
            .heightIn(min = AppList.mediaRowMinHeight)
            .then(interactionModifier)
            .semantics(mergeDescendants = onClick != null) {
                if (contentDescription != null) {
                    this.contentDescription = contentDescription
                }
                if (selected != null) {
                    this.selected = selected
                }
            }
            .padding(
                horizontal = AppList.mediaRowPaddingHorizontal,
                vertical = AppList.mediaRowPaddingVertical,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Box(
            modifier = Modifier
                .then(sharedContainerModifier)
                .width(AppList.mediaRowThumbWidth)
                .height(AppList.mediaRowThumbHeight)
                .clip(thumbnailShape),
        ) {
            MediaThumbnail(
                uri = uri,
                mediaType = mediaType,
                modifier = Modifier.matchParentSize(),
                shape = thumbnailShape,
                iconSize = AppIconSize.nav,
                showBorder = false,
                iconPlacement = MediaThumbnailIconPlacement(
                    alignment = Alignment.CenterStart,
                    padding = PaddingValues(horizontal = Spacing.s8),
                ),
            )
            MediaRowThumbnailOverlays(
                hidden = hideSharedOverlays,
                durationMs = durationMs,
                progressFraction = progressFraction,
            )
        }
        Spacer(Modifier.width(AppSpacing.cardGap))
        CompositionLocalProvider(LocalContentColor provides palette.textSecondary) {
            ProvideTextStyle(AppTextStyles.caption) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HighlightedText(
                            text = title,
                            query = highlightQuery,
                            style = AppTextStyles.item,
                            color = palette.textPrimary,
                            highlightColor = palette.surfaceSunken,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        titleAdornment?.invoke()
                    }
                    if (subtitle != null) {
                        Spacer(Modifier.height(AppSpacing.tightGap))
                        subtitle()
                    }
                    if (metadata != null) {
                        Spacer(Modifier.height(AppSpacing.tightGap))
                        metadata()
                    }
                    if (progressLabel != null) {
                        Spacer(Modifier.height(AppSpacing.tightGap))
                        progressLabel()
                    }
                    if (status != null || tags != null) {
                        Spacer(Modifier.height(AppSpacing.tightGap))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
                            verticalArrangement = Arrangement.spacedBy(Spacing.s4),
                        ) {
                            status?.invoke()
                            tags?.invoke()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BoxScope.MediaRowThumbnailOverlays(
    hidden: Boolean,
    durationMs: Long,
    progressFraction: Float,
) {
    if (hidden) return
    if (durationMs > 0L) {
        DurationBadge(
            durationMs = durationMs,
            compact = true,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(
                    start = Spacing.s4,
                    top = Spacing.s4,
                    end = Spacing.s4,
                    bottom = PlaybackProgressBarTotalHeight + AppComponentTokens.BadgeContentGap,
                ),
        )
    }
    if (progressFraction > 0f) {
        PlaybackProgressBar(
            progress = progressFraction,
            modifier = Modifier.align(Alignment.BottomStart),
        )
    }
}

/** 列表按压/长按/选中高亮：整行内绘制单层卡片圆角底色（左右 16dp、上下 4dp 内缩、圆角 16dp，无描边）。 */
private fun Modifier.mediaRowHighlight(color: Color): Modifier = drawBehind {
    val horizontalInset = AppList.mediaRowPaddingHorizontal.toPx()
    val verticalInset = AppSpacing.tightGap.toPx()
    val highlightWidth = size.width - horizontalInset * 2f
    val highlightHeight = size.height - verticalInset * 2f
    if (highlightWidth > 0f && highlightHeight > 0f) {
        val cornerRadius = CornerRadius(AppRadii.card.toPx(), AppRadii.card.toPx())
        drawRoundRect(
            color = color,
            topLeft = Offset(horizontalInset, verticalInset),
            size = Size(highlightWidth, highlightHeight),
            cornerRadius = cornerRadius,
        )
    }
}
