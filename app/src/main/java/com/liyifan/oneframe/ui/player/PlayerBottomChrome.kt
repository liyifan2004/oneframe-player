/*
[INPUT]: 依赖 Compose foundation（Canvas、horizontalScroll、rememberScrollState、ScrollState、layout（Box/BoxWithConstraints/FlowRow/FlowRowScope/Row/RowScope、fillMaxWidth/widthIn）、runtime（Composable、CompositionLocalProvider、State、remember）、ui（Alignment、Modifier、draw.clipToBounds/drawWithContent、geometry、graphics.BlendMode/Brush/Color/CompositingStrategy/ImageBitmap/graphicsLayer、layout.layout、platform.LocalDensity/LocalLayoutDirection、unit.Dp/LayoutDirection/lerp）、ui.components（PlayerSeekBar、LocalSeekBarExpansion、SeekBarExpansionState、seekBarTrackCenterY）、ui.theme（AppComponentTokens、AppPlayerLayout、AppSpacing、AppTransparent、MediaOverlayTokens）、同包 PlayerSeekBarCornerTreatment（rememberSeekBarCornerAdaptation、seekBarScreenCornerClip）、domain（AbRepeatPolicy、AbRepeatState）
||||||| f3a63b7d
[INPUT]: 依赖 Compose foundation（Canvas、horizontalScroll、rememberScrollState、layout、Box/BoxWithConstraints/Row/RowScope、fillMaxWidth/widthIn）、runtime（Composable、CompositionLocalProvider、State、remember）、ui（Alignment、Modifier、draw.clipToBounds、geometry、graphics.Color/ImageBitmap/graphicsLayer、layout.layout、platform.LocalDensity/LocalLayoutDirection、unit.Dp/LayoutDirection/lerp）、ui.components（PlayerSeekBar、LocalSeekBarExpansion、SeekBarExpansionState、seekBarTrackCenterY）、ui.theme（AppComponentTokens、AppPlayerLayout、AppSpacing、MediaOverlayTokens）、domain（AbRepeatPolicy、AbRepeatState）
[OUTPUT]: 导出 internal Modifier.playerChromeSectionCollapse、PlayerChromeCollapsibleSection、Modifier.playerChromeExpansionPaddings、PlayerUnifiedSeekBar 与 PlayerUtilityButtonRow
[POS]: ui/player 的底部控制层唯一进度条与展开载体。PlayerScreenLayout 创建展开分数 State<Float> 经 LocalPlayerBottomChromeState 下发给底部控制层与遮罩；PlayerUnifiedSeekBar 以同一元素承载常驻细条（2dp 贴底、无滑块、无交互）到完整进度条（48dp 槽位、A-B 标记、时间气泡与拖动）的连续 spring 过渡，不渲染第二个进度条；常驻细条按系统底部圆角自适应：API 31+ 读到圆角半径时用底部两角圆角形状裁切容器（半径随展开分数归零），读不到圆角（API 26–30 或半径为零）时两端各缩短 16dp 由 PlayerSeekBar 绘制端点圆点并随展开淡出；playerChromeSectionCollapse 与 PlayerChromeCollapsibleSection 让其余底部控件高度与透明度同步收展；PlayerUtilityButtonRow 将首屏高频按钮（播放队列、音轨与字幕、倍速、定时、锁定）经 FlowRow 固定在横向滚动区之外（任何宽度不压缩 48dp 热区，极窄大字号允许换行），音量在右侧横向滚动区显示并在可继续滚动时以右侧透明度渐隐提示，剩余宽度不足以容纳单个 48dp 热区时不组合滚动区。
||||||| f3a63b7d
[POS]: ui/player 的底部控制层唯一进度条与展开载体。PlayerScreenLayout 创建展开分数 State<Float> 经 LocalPlayerBottomChromeState 下发给底部控制层与遮罩；PlayerUnifiedSeekBar 以同一元素承载常驻细条（2dp 贴底、无滑块、无交互）到完整进度条（48dp 槽位、A-B 标记、时间气泡与拖动）的连续 spring 过渡，不渲染第二个进度条；playerChromeSectionCollapse 与 PlayerChromeCollapsibleSection 让其余底部控件高度与透明度同步收展；PlayerUtilityButtonRow 将首屏高频按钮（播放队列、音轨与字幕、倍速、定时、锁定）经 FlowRow 固定在横向滚动区之外（任何宽度不压缩 48dp 热区，极窄大字号允许换行），音量在右侧横向滚动区显示并在可继续滚动时以右侧透明度渐隐提示，剩余宽度不足以容纳单个 48dp 热区时不组合滚动区。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import com.liyifan.oneframe.domain.AbRepeatPolicy
import com.liyifan.oneframe.domain.AbRepeatState
import com.liyifan.oneframe.ui.components.LocalSeekBarCollapsedEndStyle
import com.liyifan.oneframe.ui.components.LocalSeekBarExpansion
import com.liyifan.oneframe.ui.components.PlayerSeekBar
import com.liyifan.oneframe.ui.components.SeekBarExpansionState
import com.liyifan.oneframe.ui.components.seekBarTrackCenterY
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppPlayerLayout
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTransparent
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import kotlin.math.roundToInt
import androidx.compose.ui.unit.lerp as lerpDp

/** 其余底部控件收起时高度与透明度同步过渡：收起过程只裁剪高度和淡出，不引入第二套可见性状态。 */
internal fun Modifier.playerChromeSectionCollapse(expansion: State<Float>): Modifier = this
    .graphicsLayer { alpha = expansion.value.coerceIn(0f, 1f) }
    .clipToBounds()
    .layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val fraction = expansion.value.coerceIn(0f, 1f)
        val visibleHeight = (placeable.height * fraction).roundToInt().coerceIn(0, placeable.height)
        layout(placeable.width, visibleHeight) {
            placeable.placeRelative(0, 0)
        }
    }

/** 底部控制层可收起区段：完全收起后不再组合，避免不可见按钮留在无障碍与焦点遍历中。 */
@Composable
internal fun PlayerChromeCollapsibleSection(
    visible: Boolean,
    expansion: State<Float>,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (!visible) return
    Box(modifier = modifier.playerChromeSectionCollapse(expansion)) {
        content()
    }
}

/** 底部控制层内边距随展开分数同步收放：收起时左右内边距与上下留白归零，细条贴住屏幕底边。 */
internal fun Modifier.playerChromeExpansionPaddings(
    expansion: State<Float>,
    horizontal: Dp,
    top: Dp,
    bottom: Dp,
): Modifier = layout { measurable, constraints ->
    if (!constraints.hasBoundedWidth) {
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
    } else {
        val fraction = expansion.value.coerceIn(0f, 1f)
        val horizontalPx = (horizontal * fraction).roundToPx()
        val topPx = (top * fraction).roundToPx()
        val bottomPx = (bottom * fraction).roundToPx()
        val width = constraints.maxWidth
        val childWidth = (width - horizontalPx * 2).coerceAtLeast(0)
        val childMaxHeight = if (constraints.hasBoundedHeight) {
            (constraints.maxHeight - topPx - bottomPx).coerceAtLeast(0)
        } else {
            constraints.maxHeight
        }
        val placeable = measurable.measure(
            constraints.copy(
                minWidth = constraints.minWidth.coerceAtMost(childWidth),
                maxWidth = childWidth,
                minHeight = 0,
                maxHeight = childMaxHeight,
            ),
        )
        layout(width, placeable.height + topPx + bottomPx) {
            placeable.placeRelative(horizontalPx, topPx)
        }
    }
}

/**
 * 播放器唯一进度条元素：展开分数在 0..1 之间由外部 Motion.medium 弹簧驱动，
 * 同一个 PlayerSeekBar 与 A-B 标记层在常驻细条与完整进度条之间插值高度、轨道、滑块与颜色。
 */
@Composable
internal fun PlayerUnifiedSeekBar(
    expanded: Boolean,
    expansion: State<Float>,
    positionMs: () -> Long,
    bufferedPositionMs: () -> Long,
    durationMs: () -> Long,
    isScrubbing: Boolean,
    onScrubStart: (Float) -> Unit,
    onScrub: (Float) -> Unit,
    onScrubEnd: () -> Unit,
    onScrubCancel: () -> Unit,
    darkOverlay: Boolean,
    onAccessibilitySeek: ((Float) -> Unit)?,
    scrubPreview: ImageBitmap?,
    keyboardSeekStepMs: Long,
    abRepeatState: AbRepeatState,
    abRepeatEnabled: Boolean,
    markerColor: Color,
) {
    val totalDurationMs = durationMs()
    val expansionState = remember(expansion, expanded) { SeekBarExpansionState(fraction = expansion, interactive = expanded) }
    val cornerAdaptation = rememberSeekBarCornerAdaptation()
    val collapsedEndStyle = remember(cornerAdaptation) { cornerAdaptation.collapsedEndStyle }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .seekBarScreenCornerClip(cornerAdaptation, expansion)
            .layout { measurable, constraints ->
                if (!constraints.hasBoundedWidth) {
                    val placeable = measurable.measure(constraints)
                    layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
                } else {
                    val fraction = expansion.value.coerceIn(0f, 1f)
                    val slotHeight = lerpDp(
                        AppComponentTokens.ProgressThinHeight,
                        AppComponentTokens.TouchTarget,
                        fraction,
                    ).roundToPx()
                    val width = constraints.maxWidth
                    val placeable = measurable.measure(Constraints.fixed(width, slotHeight))
                    layout(width, slotHeight) { placeable.placeRelative(0, 0) }
                }
            },
    ) {
        CompositionLocalProvider(
            LocalSeekBarExpansion provides expansionState,
            LocalSeekBarCollapsedEndStyle provides collapsedEndStyle,
        ) {
            PlayerSeekBar(
                positionMs = positionMs(),
                bufferedPositionMs = bufferedPositionMs(),
                durationMs = totalDurationMs,
                isScrubbing = isScrubbing,
                onScrubStart = onScrubStart,
                onScrub = onScrub,
                onScrubEnd = onScrubEnd,
                darkBackground = darkOverlay,
                onScrubCancel = onScrubCancel,
                onAccessibilitySeek = onAccessibilitySeek,
                scrubPreview = scrubPreview,
                keyboardSeekStepMs = keyboardSeekStepMs,
            )
        }
        if (abRepeatEnabled && totalDurationMs > 0L && AbRepeatPolicy.isActive(abRepeatState)) {
            AbRepeatMarkerOverlay(
                state = abRepeatState,
                durationMs = totalDurationMs,
                markerColor = markerColor,
                expansion = expansion,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

@Composable
private fun AbRepeatMarkerOverlay(
    state: AbRepeatState,
    durationMs: Long,
    markerColor: Color,
    expansion: State<Float>,
    modifier: Modifier = Modifier,
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current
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
        val centerY = with(density) { seekBarTrackCenterY(fraction).toPx() }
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

/**
 * 底部工具按钮行：首屏高频按钮固定在左侧不参与横向滚动（极窄宽度允许按 FlowRow 换行且每按钮保持 ≥48dp）；
 * 剩余低频按钮放入右侧横向滚动区，可滚动时右侧以透明度渐隐提示还有内容；
 * 剩余宽度不足一个触控热区时不组合滚动区，避免出现 0dp 可点节点。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlayerUtilityButtonRow(
    modifier: Modifier = Modifier,
    pinnedContent: @Composable FlowRowScope.() -> Unit,
    scrollableContent: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(
                space = AppSpacing.controlGap,
                alignment = Alignment.CenterHorizontally,
            ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
            content = pinnedContent,
        )
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .padding(start = AppSpacing.controlGap),
        ) {
            val viewportWidth = maxWidth
            if (viewportWidth >= AppComponentTokens.TouchTarget) {
                val scrollState = rememberScrollState()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScrollFadeEdge(scrollState)
                        .horizontalScroll(scrollState),
                ) {
                    Row(
                        modifier = Modifier.widthIn(min = viewportWidth),
                        horizontalArrangement = Arrangement.spacedBy(
                            space = AppSpacing.controlGap,
                            alignment = Alignment.CenterHorizontally,
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                        content = scrollableContent,
                    )
                }
            }
        }
    }
}

/** 横向滚动区右侧渐隐：可继续向右滚动时把内容右缘经离屏图层按透明度擦除，背景由下层自行透出。 */
private fun Modifier.horizontalScrollFadeEdge(scrollState: ScrollState): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        if (scrollState.canScrollForward) {
            val fadeWidthPx = AppPlayerLayout.utilityScrollFadeWidth.toPx()
            val fadeStart = (size.width - fadeWidthPx).coerceAtLeast(0f)
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(AppTransparent, MediaOverlayTokens.VideoBackground),
                    startX = fadeStart,
                    endX = size.width,
                ),
                topLeft = Offset(fadeStart, 0f),
                size = Size(size.width - fadeStart, size.height),
                blendMode = BlendMode.DstOut,
            )
        }
    }
