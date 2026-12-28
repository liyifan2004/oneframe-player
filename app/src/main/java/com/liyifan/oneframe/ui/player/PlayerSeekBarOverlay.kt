/*
[INPUT]: 依赖 Compose foundation（Canvas）、runtime（Composable、State）、ui（Modifier、geometry.Offset/Size、layout.layout、platform.LocalDensity/LocalLayoutDirection、unit.Constraints/LayoutDirection、unit.lerp）、domain（AbRepeatPolicy 的调用方判定与 AbRepeatState）、ui.components（LocalSeekBarExpansion、seekBarTrackCenterY）、ui.theme（AppComponentTokens、AppPlayerLayout、MediaOverlayTokens）
[OUTPUT]: 导出 internal Modifier.playerSeekBarSlotLayout(expansion)（常驻收起 2dp ↔ 展开 48dp 槽位高度插值）与 internal AbRepeatMarkerOverlay(state, durationMs, markerColor, expansion, modifier)（A-B 区间高亮与端点标记层）
[POS]: ui/player 的唯一进度条覆盖层与槽位排版。playerSeekBarSlotLayout 供 PlayerUnifiedSeekBar 使用，在横向铺满外层内容盒的前提下按展开分数插值槽位高度；AbRepeatMarkerOverlay 叠加在 PlayerSeekBar 之上，按展开分数与 RTL 镜像绘制 A-B 区间高亮与 A/B 端点标记，不新增内容盒或外框。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import com.liyifan.oneframe.domain.AbRepeatState
import com.liyifan.oneframe.ui.components.LocalSeekBarExpansion
import com.liyifan.oneframe.ui.components.seekBarTrackCenterY
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppPlayerLayout
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import androidx.compose.ui.unit.lerp as lerpDp

/** 播放器唯一进度条槽位高度：常驻收起 2dp 与展开 48dp 之间随展开分数插值，横向铺满外层内容盒。 */
internal fun Modifier.playerSeekBarSlotLayout(expansion: State<Float>): Modifier = layout { measurable, constraints ->
    if (!constraints.hasBoundedWidth) {
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
    } else {
        val fraction = expansion.value.coerceIn(0f, 1f)
        val slotHeight = lerpDp(
            AppComponentTokens.ProgressCollapsedSlotHeight,
            AppComponentTokens.TouchTarget,
            fraction,
        ).roundToPx()
        val width = constraints.maxWidth
        val placeable = measurable.measure(Constraints.fixed(width, slotHeight))
        layout(width, slotHeight) { placeable.placeRelative(0, 0) }
    }
}

@Composable
internal fun AbRepeatMarkerOverlay(
    state: AbRepeatState,
    durationMs: Long,
    markerColor: Color,
    expansion: State<Float>,
    modifier: Modifier = Modifier,
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current
    val expandedTrackCenterY = LocalSeekBarExpansion.current?.expandedTrackCenterY ?: AppPlayerLayout.seekBarCenterY
    Canvas(modifier = modifier) {
        val width = size.width
        if (width <= 0f || durationMs <= 0L) return@Canvas
        val aMs = state.aMs ?: return@Canvas
        val bMs = state.bMs ?: return@Canvas
        val fraction = expansion.value.coerceIn(0f, 1f)
        if (fraction <= 0f) return@Canvas
        val aFraction = (aMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        val bFraction = (bMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        fun xFor(value: Float): Float = if (isRtl) width * (1f - value) else width * value
        val xA = xFor(aFraction)
        val xB = xFor(bFraction)
        val left = minOf(xA, xB)
        val right = maxOf(xA, xB)
        val centerY = with(density) { seekBarTrackCenterY(fraction, expandedTrackCenterY).toPx() }
        val trackHalf = with(density) { AppPlayerLayout.abTrackHalfHeight.toPx() } * fraction
        val markerHalf = with(density) { AppPlayerLayout.abMarkerHalfSize.toPx() } * fraction
        val markerHalfWidth = with(density) { AppPlayerLayout.abMarkerHalfWidth.toPx() }
        drawRect(
            color = MediaOverlayTokens.abLoopHighlight(markerColor),
            topLeft = Offset(left, centerY - trackHalf),
            size = Size((right - left).coerceAtLeast(0f), trackHalf * 2f),
            alpha = fraction,
        )
        drawRect(
            color = markerColor,
            topLeft = Offset(xA - markerHalfWidth, centerY - markerHalf),
            size = Size(markerHalfWidth * 2f, markerHalf * 2f),
            alpha = fraction,
        )
        drawRect(
            color = markerColor,
            topLeft = Offset(xB - markerHalfWidth, centerY - markerHalf),
            size = Size(markerHalfWidth * 2f, markerHalf * 2f),
            alpha = fraction,
        )
    }
}
