/*
[INPUT]: 依赖 Compose foundation（Canvas、background、clip、布局、Box、padding）、geometry（Offset、Size）、material3（MaterialTheme、Text）、semantics（progressBarRangeInfo、semantics）、platform.LocalLayoutDirection 与 ui.unit（Dp、LayoutDirection）；依赖 ui.formatDuration、ui.theme（MediaOverlayTokens、AppComponentTokens、AppRadii、AppTextStyles、Spacing、AppTransparent、appDesignPalette、tabular()）
[OUTPUT]: 导出 DurationBadge（micro 等宽白字 + 媒体遮罩 scrim 圆角 8dp 时长角标，compact 收紧横向内边距）、AppLinearProgress（线性进度条基础组件，默认 surface 场景 trackColor 取 surfaceSunken、progressColor 取 accent、圆形胶囊轨道 AppRadii.pill、默认不绘制分隔带）与 PlaybackProgressBar（续播进度条）及 internal PlaybackProgressBarTotalHeight、shouldDrawTrackOverlay、resolveProgressBoundaryX、clampProgressSeparatorLeft 纯规则
[POS]: ui/components 的媒体卡片叠加信息组件。首页最近观看/最近播放、目录网格与列表卡片共用，统一角标底色 MediaOverlayTokens.scrim 与 shapes.extraSmall（AppRadii.small 8dp）；主题表面上的线性进度条默认以 surfaceSunken 为轨道、accent 为已播填充，不再使用旧高对比轨道与双色分隔带（保留可选参数与纯规则供调用方兼容）；PlaybackProgressBar 外层为 1dp scrimStrong 深色衬底（总高 PlaybackProgressBarTotalHeight）、内层复用 AppLinearProgress（ProgressHeight 4dp 胶囊形、CardProgressTrack 中性浅灰轨道 + 主题 accent 已播填充），并暴露 progressBarRangeInfo(0..1) 供 TalkBack 播报进度；时长角标底部留出 PlaybackProgressBarTotalHeight + s4 间距避免压住进度条。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import com.liyifan.oneframe.ui.formatDuration
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.AppTransparent
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.tabular

@Composable
fun DurationBadge(
    durationMs: Long,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val horizontalPadding = if (compact) Spacing.s4 else Spacing.s8
    Box(
        modifier = modifier
            .background(
                color = MediaOverlayTokens.scrim,
                shape = RoundedCornerShape(AppRadii.small),
            )
            .padding(horizontal = horizontalPadding, vertical = Spacing.s4),
    ) {
        Text(
            text = formatDuration(durationMs),
            style = AppTextStyles.micro.tabular(),
            color = MediaOverlayTokens.OverlayTextPrimary,
        )
    }
}

/** 线性进度条统一基础组件：胶囊形、可配置高度/轨道/填充色，并暴露无障碍进度语义。 */
@Composable
fun AppLinearProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = AppComponentTokens.ProgressHeight,
    trackColor: Color = appDesignPalette.surfaceSunken,
    progressColor: Color = appDesignPalette.accent,
    trackOverlayColor: Color = AppTransparent,
    separatorColor: Color = AppTransparent,
    showSeparator: Boolean = false,
    shape: Shape = AppRadii.pill,
) {
    val clamped = progress.coerceIn(0f, 1f)
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(trackColor)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(clamped, 0f..1f) },
    ) {
        if (shouldDrawTrackOverlay(trackColor, trackOverlayColor)) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(trackOverlayColor),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth(clamped)
                .height(height)
                .background(progressColor),
        )
        if (showSeparator && separatorColor.alpha > 0f && clamped > 0f && clamped < 1f) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val separatorWidth = AppComponentTokens.ProgressSeparatorWidth.toPx()
                val boundary = resolveProgressBoundaryX(
                    widthPx = size.width,
                    fraction = clamped,
                    isRtl = isRtl,
                )
                val left = clampProgressSeparatorLeft(
                    boundaryX = boundary,
                    widthPx = size.width,
                    separatorWidthPx = separatorWidth,
                )
                drawRect(
                    color = separatorColor,
                    topLeft = Offset(left, 0f),
                    size = Size(separatorWidth, size.height),
                )
            }
        }
    }
}

/** 仅在叠加轨非透明且与底轨不同色时绘制，避免同色半透明轨叠两层形成双重轨道。 */
internal fun shouldDrawTrackOverlay(trackColor: Color, trackOverlayColor: Color): Boolean = trackOverlayColor != AppTransparent && trackOverlayColor != trackColor

/** 线性进度条已播段与未激活段的物理边界 x：与 fillMaxWidth 起始边同源，RTL 时镜像到 width * (1 - fraction)。 */
internal fun resolveProgressBoundaryX(
    widthPx: Float,
    fraction: Float,
    isRtl: Boolean,
): Float = if (isRtl) widthPx * (1f - fraction) else widthPx * fraction

/** 将分隔带居中于边界并夹取在条宽内。 */
internal fun clampProgressSeparatorLeft(
    boundaryX: Float,
    widthPx: Float,
    separatorWidthPx: Float,
): Float = (boundaryX - separatorWidthPx / 2f)
    .coerceIn(0f, (widthPx - separatorWidthPx).coerceAtLeast(0f))

/** 卡片封面进度条总高：4dp 轨道上下各叠 1dp scrimStrong 衬底，供角标避让与非重叠判据复用。 */
internal val PlaybackProgressBarTotalHeight: Dp = AppComponentTokens.ProgressHeight + AppComponentTokens.HairlineWidth * 2

@Composable
fun PlaybackProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val accent = appDesignPalette.accent
    val backingWidth = AppComponentTokens.HairlineWidth
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(PlaybackProgressBarTotalHeight)
            .background(MediaOverlayTokens.scrimStrong, AppRadii.pill)
            .padding(backingWidth),
    ) {
        AppLinearProgress(
            progress = progress,
            modifier = Modifier.fillMaxWidth(),
            height = AppComponentTokens.ProgressHeight,
            trackColor = MediaOverlayTokens.CardProgressTrack,
            progressColor = accent,
            showSeparator = false,
        )
    }
}
