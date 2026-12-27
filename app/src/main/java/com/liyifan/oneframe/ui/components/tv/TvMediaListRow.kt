/*
[INPUT]: 依赖 androidx.tv.material3 的 ListItem、ListItemDefaults、Border；依赖 Compose foundation（BorderStroke、layout.Arrangement/Box/Column/Row/Spacer/fillMaxWidth/height/heightIn/padding/width、draw.clip）、Material3（LocalContentColor、ProvideTextStyle）、runtime（Composable、CompositionLocalProvider）、ui（Alignment、Modifier、focus.focusRequester 透传、semantics Role.Button/contentDescription/onClick/onLongClick/role/selected/semantics、text.style.TextOverflow）、domain.MediaType、同包 ui.components（DurationBadge、HighlightedText、MediaThumbnail、PlaybackProgressBar、PlaybackProgressBarTotalHeight、HapticTier、LocalAppHaptics）、ui.theme（AppComponentTokens、AppIconSize、AppList、AppRadii、AppSpacing、AppTextStyles、AppTransparent、Spacing、appDesignPalette）与同包 TvComponentPolicy、TvTheme
[OUTPUT]: 导出内部组合函数 TvMediaListRow(title, uri, mediaType, onClick, modifier, itemModifier, durationMs, progressFraction, stackActions, onClickLabel, contentDescription, highlightQuery, subtitle, metadata, trailing, leading, onLongClick, onLongClickLabel, selected)
[POS]: ui/components/tv 的 TV 媒体列表行组件，映射 tv-material ListItem。ListItem 经 ListItemDefaults.shape/colors/scale/border 配置 AppRadii.control 圆角、surfaceSunken 聚焦/按下底色、accentSoft 选中底色与 onAccentSoft 选中文字、3dp focusRing 焦点描边、不缩放焦点与 48dp 最小行高；外层 Box mergeDescendants 声明 Role.Button、点击与长按标签及选中语义，点击触发 tap 档触觉；前导槽与 96×54 圆角 8dp 无描边缩略图（时长角标底部让出进度条总高与 s4 避免重叠，续播进度条含深色衬底）置入 leadingContent，item 字阶高亮标题置于 headlineContent，caption 副标题与元信息槽置入 supportingContent，行尾操作置于 ListItem 外侧以保证收藏/更多按钮保持独立可聚焦语义节点，stackActions 时移至行下方右对齐；供目录媒体列表行在电视设备上替换手机行。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components.tv

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.Border
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.ui.components.DurationBadge
import com.liyifan.oneframe.ui.components.HapticTier
import com.liyifan.oneframe.ui.components.HighlightedText
import com.liyifan.oneframe.ui.components.LocalAppHaptics
import com.liyifan.oneframe.ui.components.MediaThumbnail
import com.liyifan.oneframe.ui.components.MediaThumbnailIconPlacement
import com.liyifan.oneframe.ui.components.PlaybackProgressBar
import com.liyifan.oneframe.ui.components.PlaybackProgressBarTotalHeight
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppList
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.AppTransparent
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

@Composable
internal fun TvMediaListRow(
    title: String,
    uri: String,
    mediaType: MediaType,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    itemModifier: Modifier = Modifier,
    durationMs: Long = 0L,
    progressFraction: Float = 0f,
    stackActions: Boolean = false,
    onClickLabel: String? = null,
    contentDescription: String? = null,
    highlightQuery: String = "",
    subtitle: (@Composable () -> Unit)? = null,
    metadata: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    selected: Boolean? = null,
) {
    TvMaterialThemeScope {
        if (stackActions) {
            Column(modifier = modifier.fillMaxWidth()) {
                TvListRowItem(
                    title = title,
                    uri = uri,
                    mediaType = mediaType,
                    onClick = onClick,
                    modifier = itemModifier,
                    durationMs = durationMs,
                    progressFraction = progressFraction,
                    onClickLabel = onClickLabel,
                    contentDescription = contentDescription,
                    highlightQuery = highlightQuery,
                    subtitle = subtitle,
                    metadata = metadata,
                    leading = leading,
                    onLongClick = onLongClick,
                    onLongClickLabel = onLongClickLabel,
                    selected = selected,
                )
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
                modifier = modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    TvListRowItem(
                        title = title,
                        uri = uri,
                        mediaType = mediaType,
                        onClick = onClick,
                        modifier = itemModifier,
                        durationMs = durationMs,
                        progressFraction = progressFraction,
                        onClickLabel = onClickLabel,
                        contentDescription = contentDescription,
                        highlightQuery = highlightQuery,
                        subtitle = subtitle,
                        metadata = metadata,
                        leading = leading,
                        onLongClick = onLongClick,
                        onLongClickLabel = onLongClickLabel,
                        selected = selected,
                    )
                }
                trailing?.invoke()
            }
        }
    }
}

@Composable
private fun TvListRowItem(
    title: String,
    uri: String,
    mediaType: MediaType,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    durationMs: Long = 0L,
    progressFraction: Float = 0f,
    onClickLabel: String? = null,
    contentDescription: String? = null,
    highlightQuery: String = "",
    subtitle: (@Composable () -> Unit)? = null,
    metadata: (@Composable () -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    selected: Boolean? = null,
) {
    val palette = appDesignPalette
    val haptics = LocalAppHaptics.current
    val clampedProgress = progressFraction.coerceIn(0f, 1f)
    val shape = RoundedCornerShape(AppRadii.control)
    val thumbnailShape = RoundedCornerShape(AppRadii.small)
    val policy = resolveTvComponentVisualPolicy()
    val focusBorder = Border(
        border = BorderStroke(policy.focusedBorderWidth, palette.focusRing),
        inset = Spacing.none,
        shape = shape,
    )
    val selectedBorder = Border(
        border = BorderStroke(AppComponentTokens.SelectionBorderWidthCompact, palette.focusRing),
        inset = Spacing.none,
        shape = shape,
    )
    val performClick = onClick
    val performLongClick = onLongClick
    val supportingContent: (@Composable () -> Unit)? = if (subtitle != null || metadata != null) {
        {
            CompositionLocalProvider(LocalContentColor provides palette.textSecondary) {
                ProvideTextStyle(AppTextStyles.caption) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (subtitle != null) {
                            Spacer(Modifier.height(AppSpacing.tightGap))
                            subtitle()
                        }
                        if (metadata != null) {
                            Spacer(Modifier.height(AppSpacing.tightGap))
                            metadata()
                        }
                    }
                }
            }
        }
    } else {
        null
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                role = Role.Button
                if (contentDescription != null) this.contentDescription = contentDescription
                if (selected != null) this.selected = selected
                if (onClickLabel != null) {
                    onClick(label = onClickLabel) {
                        performClick()
                        true
                    }
                }
                if (performLongClick != null && onLongClickLabel != null) {
                    onLongClick(label = onLongClickLabel) {
                        performLongClick()
                        true
                    }
                }
            },
    ) {
        ListItem(
            selected = selected == true,
            onClick = {
                haptics.perform(HapticTier.TAP)
                performClick()
            },
            headlineContent = {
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
                }
            },
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = AppComponentTokens.TouchTarget),
            onLongClick = performLongClick?.let { longClick ->
                {
                    haptics.perform(HapticTier.TAP)
                    longClick()
                }
            },
            supportingContent = supportingContent,
            leadingContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    leading?.invoke()
                    Box(
                        modifier = Modifier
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
                        if (clampedProgress > 0f) {
                            PlaybackProgressBar(
                                progress = clampedProgress,
                                modifier = Modifier.align(Alignment.BottomStart),
                            )
                        }
                    }
                    Spacer(Modifier.width(AppSpacing.cardGap))
                }
            },
            shape = ListItemDefaults.shape(shape = shape),
            colors = ListItemDefaults.colors(
                containerColor = AppTransparent,
                contentColor = palette.textPrimary,
                focusedContainerColor = palette.surfaceSunken,
                focusedContentColor = palette.textPrimary,
                pressedContainerColor = palette.surfaceSunken,
                pressedContentColor = palette.textPrimary,
                selectedContainerColor = palette.accentSoft,
                selectedContentColor = palette.onAccentSoft,
                disabledContainerColor = AppTransparent,
                disabledContentColor = palette.textTertiary,
                focusedSelectedContainerColor = palette.accentSoft,
                focusedSelectedContentColor = palette.onAccentSoft,
                pressedSelectedContainerColor = palette.accentSoft,
                pressedSelectedContentColor = palette.onAccentSoft,
            ),
            scale = ListItemDefaults.scale(focusedScale = policy.focusedScale),
            border = ListItemDefaults.border(
                border = Border.None,
                focusedBorder = focusBorder,
                pressedBorder = focusBorder,
                selectedBorder = selectedBorder,
                disabledBorder = Border.None,
                focusedSelectedBorder = focusBorder,
                pressedSelectedBorder = selectedBorder,
            ),
            glow = ListItemDefaults.glow(),
        )
    }
}
