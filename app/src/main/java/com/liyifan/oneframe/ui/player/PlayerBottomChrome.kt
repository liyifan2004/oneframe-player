/*
[INPUT]: 依赖 Compose foundation（Canvas、layout（Box/BoxWithConstraints/Layout/Row、fillMaxWidth）、runtime（Composable、CompositionLocalProvider、State、remember）、ui（Alignment/Modifier、draw.clipToBounds、geometry、graphics.Color/ImageBitmap/TransformOrigin/graphicsLayer、layout.layout、platform.LocalDensity/LocalLayoutDirection、unit.Constraints/Dp/LayoutDirection/lerp）、ui.components（PlayerSeekBar、LocalSeekBarExpansion、SeekBarExpansionState、seekBarTrackCenterY）、ui.theme（AppComponentTokens、AppPlayerLayout、MediaOverlayTokens、Spacing）、domain（AbRepeatPolicy、AbRepeatState）
[OUTPUT]: 导出 internal Modifier.playerChromeSectionCollapse、PlayerChromeCollapsibleSection、Modifier.playerChromeExpansionPaddings、Modifier.playerChromeProgressHorizontalInset、PlayerUnifiedSeekBar、PlayerUtilityButtonRow、PlayerToolSlotVisual、BottomPortraitTransportSection、BottomTimeAndToolsSection 与 BottomTimeAndToolsStyle
[POS]: ui/player 的 C 底部层唯一进度条与工具行排版载体；PlayerToolSlotVisual 为底栏工具按钮提供统一 48dp 槽位内居中 40dp 视觉按压框（AppShapeControl 12dp 圆角，按压底色由调用方传入，视频遮罩使用 MediaOverlayTokens.OverlayControlPressed、音频页使用 surfaceSunken），五个工具按钮共用同一视觉框尺寸与圆角且按压框不贴屏幕底边。PlayerScreenLayout 创建展开分数 State<Float> 经 LocalPlayerBottomChromeState 下发给底部控制层与遮罩；PlayerChromeProgressHorizontalInset 以展开分数在常驻圆角安全内缩与展开内容盒内缩之间连续插值，spring 过渡不硬切；PlayerUnifiedSeekBar 以同一元素承载常驻细条（2dp 视觉高、贴底无衬底无描边无端帽、无滑块、无交互）到完整进度条（48dp 槽位、A-B 标记、时间气泡与拖动）的连续 spring 过渡，并经 onSeekBarPositioned 上报进度条顶边根坐标供单击收起选区判定；进度条绘制不做任何额外左右内缩，轨道左右缘贴合外层内容盒；playerChromeSectionCollapse 与 PlayerChromeCollapsibleSection 让其余底部控件高度与透明度同步收展；BottomPortraitTransportSection 在 C 层最上方按 PLAYER_PORTRAIT_TRANSPORT_EDGE（Center 居中）对齐内容盒渲染竖屏 B1 传输组且不挂手势屏障；BottomTimeAndToolsSection 把时间按 PLAYER_PORTRAIT_TIME_EDGE 靠左、工具行靠右排成同一行（非 stacked 行间距取 style.inlineGap）或上下两行（stacked 行间 Spacer 取 style.rowGap）；PlayerUnifiedSeekBar 接收 expandedTrackCenterY 驱动展开态轨道中心并经 A-B 标记层同步；PlayerUtilityButtonRow 以固定 48dp 等宽槽位、4dp 簇间距、靠右对齐单行呈现全部工具按钮，取消横向滚动区，放不下时整行等比缩小，绝不换行。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import com.liyifan.oneframe.domain.AbRepeatPolicy
import com.liyifan.oneframe.domain.AbRepeatState
import com.liyifan.oneframe.ui.components.AppShapeControl
import com.liyifan.oneframe.ui.components.LocalSeekBarExpansion
import com.liyifan.oneframe.ui.components.PlayerSeekBar
import com.liyifan.oneframe.ui.components.SeekBarExpansionState
import com.liyifan.oneframe.ui.components.seekBarTrackCenterY
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppPlayerLayout
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.Spacing
import kotlin.math.roundToInt
import androidx.compose.ui.unit.lerp as lerpDp

/** 底栏工具按钮统一视觉框：48dp 槽位内居中的 40dp 视觉框（AppShapeControl 12dp 圆角），按下时铺调用方指定的遮罩或页面按压底色。 */
@Composable
internal fun PlayerToolSlotVisual(
    pressed: Boolean,
    pressedBackground: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .size(AppComponentTokens.IconButtonVisualSize)
            .clip(AppShapeControl)
            .then(if (pressed) Modifier.background(pressedBackground, AppShapeControl) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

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
 * 进度条横向内缩：展开分数为 0 时取常驻圆角安全内缩，为 1 时取内容盒内缩，
 * 中间值由外层 Motion.medium spring 驱动连续插值，避免收起/展开硬切。
 */
internal fun Modifier.playerChromeProgressHorizontalInset(
    expansion: State<Float>,
    contentInset: Dp,
    collapsedInset: Dp,
): Modifier = layout { measurable, constraints ->
    if (!constraints.hasBoundedWidth) {
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
    } else {
        val fraction = expansion.value.coerceIn(0f, 1f)
        val insetPx = lerpDp(collapsedInset, contentInset, fraction).roundToPx()
        val width = constraints.maxWidth
        val childWidth = (width - insetPx * 2).coerceAtLeast(0)
        val placeable = measurable.measure(
            constraints.copy(
                minWidth = constraints.minWidth.coerceAtMost(childWidth),
                maxWidth = childWidth,
                minHeight = 0,
            ),
        )
        layout(width, placeable.height) {
            placeable.placeRelative(insetPx, 0)
        }
    }
}

/**
 * 播放器唯一进度条元素：展开分数在 0..1 之间由外部 Motion.medium 弹簧驱动，
 * 同一个 PlayerSeekBar 与 A-B 标记层在常驻细条（2dp 视觉高、槽位 2dp 贴底、无衬底无描边无端帽）
 * 与完整进度条（48dp 槽位）之间插值槽位高度、轨道高度、位置与滑块半径；两态同色（accent 填充 + 中性灰轨道）。
 * 轨道左右缘与外层内容盒左右缘完全重合，不做额外绘制内缩。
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
    expandedTrackCenterY: Dp = AppPlayerLayout.seekBarCenterY,
) {
    val totalDurationMs = durationMs()
    val onSeekBarPositioned = LocalPlayerBottomChromeState.current?.onSeekBarPositioned
    val expansionState = remember(expansion, expanded, expandedTrackCenterY) {
        SeekBarExpansionState(
            fraction = expansion,
            interactive = expanded,
            expandedTrackCenterY = expandedTrackCenterY,
        )
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coordinates -> onSeekBarPositioned?.invoke(coordinates.positionInRoot().y) }
            .layout { measurable, constraints ->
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
            },
    ) {
        CompositionLocalProvider(LocalSeekBarExpansion provides expansionState) {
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

/**
 * C3 底部工具按钮行：固定等宽槽位（48dp，倍速胶囊同宽占位不撑开间距）、统一 4dp 簇间距、整行靠右对齐（O7 / F-39），
 * 不设横向滚动区、不居中、绝不换行；窄宽或大字号放不下时整行等比缩小视觉尺寸并左移到安全宽度内。
 */
@Composable
internal fun PlayerUtilityButtonRow(
    modifier: Modifier = Modifier,
    spacing: Dp = Spacing.s4,
    pinnedContent: @Composable () -> Unit,
) {
    Layout(
        content = pinnedContent,
        modifier = modifier.fillMaxWidth(),
    ) { measurables, constraints ->
        val slotPx = PLAYER_TOOL_SLOT_WIDTH.roundToPx()
        val placeables = measurables.map { it.measure(Constraints.fixed(slotPx, slotPx)) }
        val spacingPx = spacing.roundToPx()
        val gapsPx = spacingPx * (placeables.size - 1).coerceAtLeast(0)
        val naturalWidth = placeables.sumOf { it.width } + gapsPx
        val maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else naturalWidth
        val scale = if (naturalWidth > maxWidth && naturalWidth > 0) {
            maxWidth.toFloat() / naturalWidth.toFloat()
        } else {
            1f
        }
        val rowHeight = (slotPx * scale).roundToInt().coerceAtLeast(0)
        val contentWidth = (naturalWidth * scale).roundToInt().coerceAtMost(maxWidth)
        layout(maxWidth, rowHeight) {
            var x = (maxWidth - contentWidth).coerceAtLeast(0)
            placeables.forEach { placeable ->
                placeable.placeRelativeWithLayer(
                    x = x,
                    y = 0,
                    layerBlock = {
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(0f, 0f)
                    },
                )
                x += (placeable.width * scale).roundToInt() + (spacingPx * scale).roundToInt()
            }
        }
    }
}

/** 竖屏 B1 传输组：位于 C 层最上方，靠 PLAYER_PORTRAIT_TRANSPORT_EDGE 对齐；不挂手势屏障。 */
@Composable
internal fun BottomPortraitTransportSection(
    visible: Boolean,
    expansion: State<Float>,
    horizontalPadding: Dp,
    rowGap: Dp,
    content: (@Composable () -> Unit)?,
) {
    if (content == null) return
    PlayerChromeCollapsibleSection(
        visible = visible,
        expansion = expansion,
        modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalPadding),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = rowGap),
            contentAlignment = when (PLAYER_PORTRAIT_TRANSPORT_EDGE) {
                PlayerChromeEdge.Start -> Alignment.CenterStart
                PlayerChromeEdge.Center -> Alignment.Center
                PlayerChromeEdge.End -> Alignment.CenterEnd
            },
        ) {
            content()
        }
    }
}

/** C2 时间与 C3 工具行：时间按 PLAYER_PORTRAIT_TIME_EDGE 恒靠左、工具组恒靠右；窄宽或大字号拆成上下两行。 */
@Composable
internal fun BottomTimeAndToolsSection(
    stackControls: Boolean,
    style: BottomTimeAndToolsStyle,
    timeContent: @Composable () -> Unit,
    utilityButtons: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        if (stackControls) {
            Box(
                modifier = Modifier
                    .testTag(PLAYER_CHROME_TIME_TAG)
                    .align(
                        when (PLAYER_PORTRAIT_TIME_EDGE) {
                            PlayerChromeEdge.Start -> Alignment.Start
                            PlayerChromeEdge.Center -> Alignment.CenterHorizontally
                            PlayerChromeEdge.End -> Alignment.End
                        },
                    ),
            ) {
                timeContent()
            }
            Spacer(Modifier.height(style.rowGap))
            PlayerUtilityButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(PLAYER_CHROME_TOOLS_TAG),
                spacing = style.toolSpacing,
                pinnedContent = utilityButtons,
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(style.inlineGap),
            ) {
                Box(modifier = Modifier.testTag(PLAYER_CHROME_TIME_TAG)) {
                    timeContent()
                }
                PlayerUtilityButtonRow(
                    modifier = Modifier
                        .weight(1f)
                        .testTag(PLAYER_CHROME_TOOLS_TAG),
                    spacing = style.toolSpacing,
                    pinnedContent = utilityButtons,
                )
            }
        }
    }
}

internal data class BottomTimeAndToolsStyle(
    val rowGap: Dp,
    val toolSpacing: Dp,
    val inlineGap: Dp = Spacing.s4,
)
