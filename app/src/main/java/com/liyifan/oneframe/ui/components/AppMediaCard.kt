/*
[INPUT]: 依赖 Compose foundation（Box/BoxScope/Column/Spacer/aspectRatio/fillMaxWidth/height/padding）、Material3（LocalContentColor、MaterialTheme、ProvideTextStyle）、runtime（Composable、CompositionLocalProvider）、ui.draw.clip、ui.graphics（Color/Shape）、ui.text（TextStyle/TextOverflow）、ui.unit.Dp、domain.MediaType；依赖同包 MediaThumbnail、DurationBadge、PlaybackProgressBar、HighlightedText；依赖 ui.navigation（LocalMediaSharedTransitionActive、rememberMediaSharedContainerModifier、shouldHideSharedContainerOverlays）；依赖 ui.theme（AppIconSize、AppTextStyles、Spacing、appDesignPalette）
[OUTPUT]: 导出 AppMediaCard（统一媒体卡片：可选比例无描边缩略图 + 左上叠加槽 + 时长角标 + 续播进度条 + item 字阶两行高亮标题 + caption 副标题/元信息槽，16:10 网格默认、16:9 轨道与圆角可配；可选 mediaSharedTransitionId 同包共享容器缩略图元素）
[POS]: ui/components 的共享媒体卡片。目录媒体网格卡与首页最近/收藏轨道卡统一经由它渲染缩略图、时长角标（底部让出 PlaybackProgressBarTotalHeight + tightGap 与进度条不重叠）、进度条、标题与元信息；缩略图默认 24dp textTertiary 占位图标、高亮底色 surfaceSunken，文字主色 textPrimary，副标题与元信息默认承接 caption 字阶与次级文字色；缩略图 Box 在传入正 mediaSharedTransitionId 时经 ui.navigation.rememberMediaSharedContainerModifier 以缩略图形状挂载 sharedBounds 与播放页根容器共用同一媒体共享容器 key，并在共享转场进行中经 shouldHideSharedContainerOverlays 隐藏角标、进度条与叠加槽避免 Crop 缩放裁切残字；点击、焦点环、长按菜单与收藏/更多操作槽由调用方包在外层，不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.ui.navigation.LocalMediaSharedTransitionActive
import com.liyifan.oneframe.ui.navigation.rememberMediaSharedContainerModifier
import com.liyifan.oneframe.ui.navigation.shouldHideSharedContainerOverlays
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

@Composable
fun AppMediaCard(
    title: String,
    uri: String,
    mediaType: MediaType,
    modifier: Modifier = Modifier,
    durationMs: Long = 0L,
    progressFraction: Float = 0f,
    highlightQuery: String = "",
    thumbnailAspectRatio: Float = 16f / 10f,
    shape: Shape = RoundedCornerShape(AppRadii.card),
    thumbnailShape: Shape = shape,
    thumbnailIconSize: Dp = AppIconSize.nav,
    durationBadgePadding: Dp = Spacing.s8,
    titleStyle: TextStyle = AppTextStyles.item,
    titleColor: Color = appDesignPalette.textPrimary,
    thumbnailOverlay: (@Composable BoxScope.() -> Unit)? = null,
    subtitle: (@Composable () -> Unit)? = null,
    meta: (@Composable () -> Unit)? = null,
    mediaSharedTransitionId: Long? = null,
) {
    val palette = appDesignPalette
    val progress = progressFraction.coerceIn(0f, 1f)
    val sharedContainerModifier = mediaSharedTransitionId?.let { mediaId ->
        rememberMediaSharedContainerModifier(mediaId = mediaId, clipShape = thumbnailShape)
    } ?: Modifier
    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .then(sharedContainerModifier)
                .fillMaxWidth()
                .aspectRatio(thumbnailAspectRatio)
                .clip(thumbnailShape),
        ) {
            MediaThumbnail(
                uri = uri,
                mediaType = mediaType,
                modifier = Modifier.matchParentSize(),
                shape = thumbnailShape,
                iconSize = thumbnailIconSize,
                showBorder = false,
            )
            MediaCardOverlaySlot(
                mediaId = mediaSharedTransitionId,
                thumbnailOverlay = thumbnailOverlay,
                durationMs = durationMs,
                durationBadgePadding = durationBadgePadding,
                progress = progress,
            )
        }
        Spacer(Modifier.height(Spacing.s8))
        HighlightedText(
            text = title,
            query = highlightQuery,
            style = titleStyle,
            color = titleColor,
            highlightColor = palette.surfaceSunken,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (subtitle != null) {
            Spacer(Modifier.height(Spacing.s4))
            CompositionLocalProvider(LocalContentColor provides palette.textSecondary) {
                ProvideTextStyle(AppTextStyles.caption) {
                    subtitle()
                }
            }
        }
        if (meta != null) {
            Spacer(Modifier.height(Spacing.s4))
            CompositionLocalProvider(LocalContentColor provides palette.textSecondary) {
                ProvideTextStyle(AppTextStyles.caption) {
                    meta()
                }
            }
        }
    }
}

@Composable
private fun BoxScope.MediaCardOverlaySlot(
    mediaId: Long?,
    thumbnailOverlay: (@Composable BoxScope.() -> Unit)?,
    durationMs: Long,
    durationBadgePadding: Dp,
    progress: Float,
) {
    if (shouldHideSharedContainerOverlays(mediaId, LocalMediaSharedTransitionActive.current)) return
    thumbnailOverlay?.invoke(this)
    MediaCardOverlays(
        durationMs = durationMs,
        durationBadgePadding = durationBadgePadding,
        progress = progress,
    )
}

@Composable
private fun BoxScope.MediaCardOverlays(
    durationMs: Long,
    durationBadgePadding: Dp,
    progress: Float,
) {
    if (durationMs > 0L) {
        val badgeBottomPadding = maxOf(
            durationBadgePadding,
            PlaybackProgressBarTotalHeight + AppSpacing.tightGap,
        )
        DurationBadge(
            durationMs = durationMs,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(
                    start = durationBadgePadding,
                    top = durationBadgePadding,
                    end = durationBadgePadding,
                    bottom = badgeBottomPadding,
                ),
        )
    }
    if (progress > 0f) {
        PlaybackProgressBar(
            progress = progress,
            modifier = Modifier.align(Alignment.BottomStart),
        )
    }
}
