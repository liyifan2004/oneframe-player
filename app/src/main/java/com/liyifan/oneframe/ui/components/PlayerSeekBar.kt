/*
[INPUT]: 依赖 Compose Foundation 手势/focusable/Canvas/布局、foundation.interaction.MutableInteractionSource、androidx.compose.ui.AbsoluteAlignment、androidx.compose.ui.geometry、platform.LocalDensity/LocalLayoutDirection、ui.unit（Dp、LayoutDirection、lerp）、ui.layout.onSizeChanged、ui.input.key（Key、KeyEventType、key、onKeyEvent、type）、semantics（progressBarRangeInfo/customActions/setProgress/stateDescription/clearAndSetSemantics）、runtime（State、compositionLocalOf、getValue、rememberUpdatedState）、ui.graphics.lerp、ui.res.stringResource 与 R.string.components_seek_*、R.string.player_time_unknown、kotlinx.coroutines.CancellationException、ui.formatPlaybackTime、ui.theme（appDesignPalette、MediaOverlayTokens、AppComponentTokens、AppPlayerLayout、AppTextStyles、tabular()）与同包 LocalAppHaptics/appFocusRing
[OUTPUT]: 导出 PlayerSeekBar 可组合函数（AppComponentTokens.TouchTarget 48dp 展开触控高度、已播/缓冲/底轨三层轨道、拖动手柄光晕经 MediaOverlayTokens.scrubThumbHalo、darkBackground 明暗适配、两端 1.2% 磁吸、起步轻触觉反馈、取消回滚、拖动时间气泡最小宽随内容与字体倍率加宽、标准 SetProgress 语义动作与按 keyboardSeekStepMs 动态本地化文案的前进/后退自定义动作、状态描述、D-pad 左右键按可配置 keyboardSeekStepMs（默认 10 秒）跳转的焦点支持与聚焦焦点环；轨道与触点分数按布局方向水平镜像，拖动气泡绝对左上锚定后按物理分数水平放置；经 LocalSeekBarExpansion 读取展开分数 0..1 与 interactive 标志，同一条元素在常驻细条（槽位 6dp 内 2dp 细条距底 2dp、ProgressCollapsedBacking 不透明暖黑 1dp 衬底包围细条与两端圆点、ProgressCollapsedTrack 38% 白轨道与 ProgressCollapsedBuffered 72% 白缓冲段、无滑块、无交互语义）与完整进度条（4/6dp 轨道、滑块与完整交互）间插值轨道中心、粗细、颜色与滑块半径；展开与常驻共用同一 endInset（由 LocalSeekBarEndStyle 提供，不再随展开分数变化），showMarkers 在细条两端绘制 SeekBarEndpointMarkerRadius 端点圆点（填充取轨道色、随展开淡出，前于缓冲/已播段绘制），深色背景下先以 ProgressCollapsedBacking 绘制半径加 1dp 的端点描边圆环）与 internal SeekBarExpansionState、LocalSeekBarExpansion、seekBarTrackCenterY、SemanticProgressThrottle、resolveSeekStepMs、seekStepLabelSeconds、clampSetProgressFraction、seekRelativeTargetPositionMs、clampSeekBubbleOffset、resolveSeekBubbleFraction 与 SeekBarEndpointMarkerRadius 纯规则
[POS]: ui/components 的播放器进度条组件。视频轨道使用 MediaOverlayTokens.ScrubTrack 38% 白 / ScrubBufferedTrack 88% 白 / ScrubFill 纯白（最坏白帧+底栏遮罩下 ≥3:1），收起常驻细条切到 ProgressCollapsedTrack 38% 白轨道与 ProgressCollapsedBuffered 72% 白缓冲段以在纯黑与暗画面上 ≥3:1 且三者可区分；常驻细条由 1dp ProgressCollapsedBacking 深色衬底包围 2dp 细条与端点圆点，在纯白/高亮/中灰画面可读、暗画面不回退；端点圆点为轨道色端帽而非纯白进度点；呼出与常驻绘制内缩统一；音频页使用 appDesignPalette 的 surfaceSunken 轨道 / borderControl 缓冲 / accent 已播 token；拖动时滑块光晕经 MediaOverlayTokens.scrubThumbHalo 着色（ScrubThumbHaloAlpha 24%），起步与端点磁吸触觉经 LocalAppHaptics 发出 tap 档；经 PlayerControlMath.snapSeekFraction 吸附到 0%/100%，指针流取消时调用 onScrubCancel 不提交 seek；无障碍自定义动作与标准 setProgress 动作优先调用 onAccessibilitySeek 直接定位，未提供时经 onScrubStart/onScrub/onScrubEnd 提交夹取后的分数；自定义前后动作步长取 resolveSeekStepMs(keyboardSeekStepMs) 并以 components_seek_back_format/components_seek_forward_format 动态秒数文案本地化；非拖动时无障碍进度语义经 SemanticProgressThrottle 在 remember 中按输入键值节流计算（1 秒差值或拖动状态变化才更新，不写 snapshot 状态、无 SideEffect），时长已知时 stateDescription 使用 components_seek_state_format 拼装并暴露 progressBarRangeInfo、setProgress 与四个自定义动作；durationMs <= 0（时长未知）时 stateDescription 使用 player_time_unknown 中英资源，不设置 progressBarRangeInfo、setProgress 与自定义动作，避免播报虚假 00:00 或暴露必然返回 false 的无障碍动作，可见布局不变；进度条宽度经 Modifier.onSizeChanged 写入非快照持有器而不使用 BoxWithConstraints（进度每 200ms 更新不触发约束子组合与额外测量），拖动气泡布局期从持有器读取宽度，气泡宽度以 widthIn(min = AppComponentTokens.ScrubBubbleWidth/ScrubBubblePreviewWidth) 为最小宽，经 Modifier.layout 测量实际宽度后夹取偏移避免溢出，不在布局阶段写状态；气泡以 AbsoluteAlignment.TopLeft 锚定物理左上角，再经 resolveSeekBubbleFraction 把逻辑分数按布局方向镜像为物理分数（RTL 取 1 - fraction）水平放置，与滑块物理位置同源且不被 RTL 布局方向二次偏移；时间气泡与帧预览圆角引用 shapes.small/extraSmall，时间文本单行省略号兜底；focusable 与 appFocusRing 共享同一 InteractionSource，聚焦时绘制 AppFocusIndication 焦点描边且不叠加按压覆盖层。LTR 轨道自左向右填充，RTL 轨道自右向左填充且触点 x 映射为 1 - x/width，时间气泡跟随滑块并夹取在条内。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.PlayerControlMath
import com.liyifan.oneframe.ui.formatPlaybackTime
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppPlayerLayout
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.tabular
import com.liyifan.oneframe.ui.theme.withOverlayAlpha
import kotlinx.coroutines.CancellationException
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.unit.lerp as lerpDp

private val SeekBarHeight = AppComponentTokens.TouchTarget
private const val SEMANTIC_PROGRESS_STEP_MS = 1_000L
private const val KEYBOARD_SEEK_STEP_MS = 10_000L
private const val SCRUB_HALO_RADIUS_MULTIPLIER = 1.9f

/** 兜底模式常驻细条两端端点圆点半径：4dp 直径，在 2dp 细条两端清晰可辨。 */
internal val SeekBarEndpointMarkerRadius: Dp = AppComponentTokens.ProgressThinHeight

/** 进度条展开状态：fraction 为 0（底部常驻细条）..1（完整进度条）的动画分数，interactive 为 false 时关闭手势与无障碍动作。 */
internal class SeekBarExpansionState(
    val fraction: State<Float>,
    val interactive: Boolean,
)

/** 由 PlayerUnifiedSeekBar 提供展开状态；未提供时按完整展开、可交互的默认进度条渲染。 */
internal val LocalSeekBarExpansion = compositionLocalOf<SeekBarExpansionState?> { null }

/** 进度条两端适配样式：inset 为展开与常驻共用的额外绘制内缩，showMarkers 在常驻细条两端绘制端点圆点。 */
internal class SeekBarEndStyle(
    val inset: Dp,
    val showMarkers: Boolean,
)

/** 由 PlayerUnifiedSeekBar 按屏幕圆角策略提供；未提供时不额外内缩、不绘制端点圆点。 */
internal val LocalSeekBarEndStyle = compositionLocalOf<SeekBarEndStyle> {
    SeekBarEndStyle(inset = Spacing.none, showMarkers = false)
}

/** 轨道中心相对槽位顶部的位置：常驻细条居中于含 1dp 深色衬底的槽位（3dp），随展开插值到 AppPlayerLayout.seekBarCenterY。 */
internal fun seekBarTrackCenterY(expansionFraction: Float): Dp = lerpDp(
    AppComponentTokens.ProgressCollapsedSlotHeight / 2f,
    AppPlayerLayout.seekBarCenterY,
    expansionFraction.coerceIn(0f, 1f),
)

/** 无障碍语义进度的节流器：非拖动时仅在位置差异达到 1 秒或拖动状态变化时更新。 */
internal class SemanticProgressThrottle(
    initialPositionMs: Long,
    initialScrubbing: Boolean,
) {
    private var lastSemanticPositionMs: Long = initialPositionMs
    private var lastScrubbing: Boolean = initialScrubbing

    fun update(positionMs: Long, isScrubbing: Boolean): Long {
        if (isScrubbing) {
            lastSemanticPositionMs = positionMs
            lastScrubbing = true
            return lastSemanticPositionMs
        }
        if (lastScrubbing || abs(positionMs - lastSemanticPositionMs) >= SEMANTIC_PROGRESS_STEP_MS) {
            lastSemanticPositionMs = positionMs
        }
        lastScrubbing = false
        return lastSemanticPositionMs
    }
}

/** 解析键盘/无障碍步长：非正值回退默认 10 秒。 */
internal fun resolveSeekStepMs(configuredStepMs: Long): Long = if (configuredStepMs > 0L) configuredStepMs else KEYBOARD_SEEK_STEP_MS

/** 自定义动作文案秒数：按实际步长四舍五入到秒，最少 1 秒。 */
internal fun seekStepLabelSeconds(configuredStepMs: Long): Int = ((resolveSeekStepMs(configuredStepMs) + 500L) / 1_000L).coerceAtLeast(1L).toInt()

/** 标准 setProgress 语义入参夹取：非数视为 0，其余夹取到 0..1。 */
internal fun clampSetProgressFraction(fraction: Float): Float = if (fraction.isNaN()) 0f else fraction.coerceIn(0f, 1f)

/** 相对跳转目标位置：时长未知返回 null，否则夹取到 0..duration。 */
internal fun seekRelativeTargetPositionMs(
    positionMs: Long,
    deltaMs: Long,
    durationMs: Long,
): Long? {
    if (durationMs <= 0L) return null
    return (positionMs + deltaMs).coerceIn(0L, durationMs)
}

/** 气泡物理水平分数：按布局方向镜像逻辑分数，RTL 下取 1 - fraction 与滑块物理位置同源。 */
internal fun resolveSeekBubbleFraction(
    fraction: Float,
    isRtl: Boolean,
): Float = if (isRtl) 1f - fraction else fraction

/** 拖动气泡水平偏移：居中于目标分数并把气泡完整夹取在进度条宽度内。 */
internal fun clampSeekBubbleOffset(
    barWidthPx: Float,
    bubbleWidthPx: Float,
    fraction: Float,
): Float {
    if (barWidthPx <= 0f || bubbleWidthPx <= 0f) return 0f
    val maxOffset = (barWidthPx - bubbleWidthPx).coerceAtLeast(0f)
    return (barWidthPx * fraction - bubbleWidthPx / 2f).coerceIn(0f, maxOffset)
}

/** 进度条实测宽度持有器：不在快照状态中写入，避免进度更新时额外重组或约束子组合。 */
private class SeekBarWidthHolder {
    var widthPx: Float = 0f
}

@Composable
fun PlayerSeekBar(
    positionMs: Long,
    bufferedPositionMs: Long,
    durationMs: Long,
    isScrubbing: Boolean,
    onScrubStart: (fraction: Float) -> Unit,
    onScrub: (fraction: Float) -> Unit,
    onScrubEnd: () -> Unit,
    modifier: Modifier = Modifier,
    darkBackground: Boolean = true,
    onScrubCancel: () -> Unit = {},
    onAccessibilitySeek: ((fraction: Float) -> Unit)? = null,
    scrubPreview: ImageBitmap? = null,
    keyboardSeekStepMs: Long = KEYBOARD_SEEK_STEP_MS,
) {
    val palette = appDesignPalette
    val accent = if (darkBackground) MediaOverlayTokens.OverlayTextPrimary else palette.accent
    val trackColor = if (darkBackground) MediaOverlayTokens.ScrubTrack else palette.surfaceSunken
    val bufferedColor = if (darkBackground) MediaOverlayTokens.ScrubBufferedTrack else palette.borderControl
    val collapsedTrackColor = if (darkBackground) MediaOverlayTokens.ProgressCollapsedTrack else trackColor
    val collapsedBufferedColor = if (darkBackground) MediaOverlayTokens.ProgressCollapsedBuffered else bufferedColor
    val activeColor = if (darkBackground) MediaOverlayTokens.ScrubFill else palette.accent
    val thumbColor = if (darkBackground) MediaOverlayTokens.OverlayTextPrimary else palette.accent
    val expansionState = LocalSeekBarExpansion.current
    val endStyle = LocalSeekBarEndStyle.current
    val trackEndInset = endStyle.inset
    val collapsedEndpointMarkers = endStyle.showMarkers
    val expansionFraction: () -> Float = remember(expansionState) {
        { expansionState?.fraction?.value ?: 1f }
    }
    val interactive = expansionState?.interactive ?: true
    val currentInteractive by rememberUpdatedState(interactive)
    val fraction = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val bufferedFraction = if (durationMs > 0L) {
        (bufferedPositionMs.toFloat() / durationMs.toFloat()).coerceIn(fraction, 1f)
    } else {
        0f
    }
    val semanticThrottle = remember { SemanticProgressThrottle(positionMs, isScrubbing) }
    val semanticPositionMs = remember(positionMs, isScrubbing) {
        semanticThrottle.update(positionMs, isScrubbing)
    }
    val semanticFraction = if (durationMs > 0L) {
        (semanticPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val density = LocalDensity.current
    val haptics = LocalAppHaptics.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val currentOnScrubStart by rememberUpdatedState(onScrubStart)
    val currentOnScrub by rememberUpdatedState(onScrub)
    val currentOnScrubEnd by rememberUpdatedState(onScrubEnd)
    val currentOnScrubCancel by rememberUpdatedState(onScrubCancel)
    val currentOnAccessibilitySeek by rememberUpdatedState(onAccessibilitySeek)
    val interactionSource = remember { MutableInteractionSource() }
    val barWidthHolder = remember { SeekBarWidthHolder() }
    val keyboardStepMs = resolveSeekStepMs(keyboardSeekStepMs)
    val stepSeconds = seekStepLabelSeconds(keyboardSeekStepMs)
    val seekBarDescription = stringResource(R.string.components_seek_bar_description)
    val seekStateFormat = stringResource(R.string.components_seek_state_format)
    val seekBackLabel = stringResource(R.string.components_seek_back_format, stepSeconds)
    val seekForwardLabel = stringResource(R.string.components_seek_forward_format, stepSeconds)
    val seekToStartLabel = stringResource(R.string.components_seek_to_start)
    val seekToEndLabel = stringResource(R.string.components_seek_to_end)
    val unknownDurationLabel = stringResource(R.string.player_time_unknown)
    val hasKnownDuration = durationMs > 0L
    fun seekToFraction(fraction: Float): Boolean {
        if (durationMs <= 0L) return false
        val clamped = clampSetProgressFraction(fraction)
        val direct = currentOnAccessibilitySeek
        if (direct != null) {
            direct(clamped)
        } else {
            currentOnScrubStart(clamped)
            currentOnScrub(clamped)
            currentOnScrubEnd()
        }
        return true
    }
    fun seekRelative(deltaMs: Long): Boolean {
        val target = seekRelativeTargetPositionMs(positionMs, deltaMs, durationMs) ?: return false
        return seekToFraction(target.toFloat() / durationMs)
    }

    val semanticsModifier = if (interactive) {
        Modifier.semantics {
            contentDescription = seekBarDescription
            stateDescription = seekStateFormat.format(
                formatPlaybackTime(semanticPositionMs),
                if (hasKnownDuration) formatPlaybackTime(durationMs) else unknownDurationLabel,
            )
            if (hasKnownDuration) {
                progressBarRangeInfo = ProgressBarRangeInfo(semanticFraction, 0f..1f)
                setProgress { requestedFraction ->
                    seekToFraction(requestedFraction)
                }
                customActions = listOf(
                    CustomAccessibilityAction(seekBackLabel) { seekRelative(-keyboardStepMs) },
                    CustomAccessibilityAction(seekForwardLabel) { seekRelative(keyboardStepMs) },
                    CustomAccessibilityAction(seekToStartLabel) { seekRelative(-durationMs) },
                    CustomAccessibilityAction(seekToEndLabel) { seekRelative(durationMs) },
                )
            }
        }
    } else {
        Modifier.clearAndSetSemantics { }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(SeekBarHeight)
            .onSizeChanged { size -> barWidthHolder.widthPx = size.width.toFloat() }
            .appFocusRing(interactionSource = interactionSource)
            .then(semanticsModifier)
            .pointerInput(isRtl) {
                var scrubbing = false
                try {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!currentInteractive) return@awaitEachGesture
                        val width = size.width.toFloat()
                        if (width <= 0f) return@awaitEachGesture
                        fun toFraction(x: Float): Float {
                            val physicalFraction = x / width
                            val logicalFraction = if (isRtl) 1f - physicalFraction else physicalFraction
                            return PlayerControlMath.snapSeekFraction(logicalFraction)
                        }
                        var lastSnappedEdge = false
                        fun update(x: Float) {
                            val fraction = toFraction(x)
                            val atEdge = fraction == 0f || fraction == 1f
                            if (atEdge && !lastSnappedEdge) {
                                haptics.perform(HapticTier.TAP)
                            }
                            lastSnappedEdge = atEdge
                            currentOnScrub(fraction)
                        }
                        haptics.perform(HapticTier.TAP)
                        scrubbing = true
                        currentOnScrubStart(toFraction(down.position.x))
                        currentOnScrub(toFraction(down.position.x))
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            update(change.position.x)
                            change.consume()
                        }
                        currentOnScrubEnd()
                        scrubbing = false
                    }
                } catch (cancelled: CancellationException) {
                    if (scrubbing) currentOnScrubCancel()
                    throw cancelled
                }
            }
            .onKeyEvent { event ->
                if (!currentInteractive || durationMs <= 0L) return@onKeyEvent false
                val deltaMs = when (event.key) {
                    Key.DirectionLeft -> if (isRtl) keyboardStepMs else -keyboardStepMs
                    Key.DirectionRight -> if (isRtl) -keyboardStepMs else keyboardStepMs
                    else -> 0L
                }
                if (deltaMs == 0L) return@onKeyEvent false
                if (event.type == KeyEventType.KeyDown) {
                    seekRelative(deltaMs)
                }
                true
            }
            .focusable(interactionSource = interactionSource, enabled = interactive),
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val width = size.width
            if (width <= 0f) return@Canvas
            val expansion = expansionFraction().coerceIn(0f, 1f)
            val centerY = with(density) { seekBarTrackCenterY(expansion).toPx() }
            val expandedTrackHeight = if (isScrubbing) {
                AppPlayerLayout.seekBarScrubTrackHeight
            } else {
                AppComponentTokens.ProgressHeight
            }
            val trackHeight = with(density) {
                lerpDp(AppComponentTokens.ProgressThinHeight, expandedTrackHeight, expansion).toPx()
            }
            val trackCorner = CornerRadius(trackHeight / 2f, trackHeight / 2f)
            val trackTop = centerY - trackHeight / 2f
            val edgeInsetPx = with(density) { trackEndInset.toPx() }
            val trackLeft = edgeInsetPx
            val trackWidth = (width - edgeInsetPx * 2f).coerceAtLeast(0f)
            val collapsedOutlinePx = with(density) { AppComponentTokens.ProgressCollapsedOutlineWidth.toPx() }
            val collapsedBackingAlpha = (1f - expansion).coerceIn(0f, 1f)
            if (darkBackground && collapsedBackingAlpha > 0f) {
                val backingColor = MediaOverlayTokens.ProgressCollapsedBacking.withOverlayAlpha(
                    MediaOverlayTokens.ProgressCollapsedBacking.alpha * collapsedBackingAlpha,
                )
                val backingHeight = trackHeight + collapsedOutlinePx * 2f
                drawRoundRect(
                    color = backingColor,
                    topLeft = Offset(trackLeft - collapsedOutlinePx, trackTop - collapsedOutlinePx),
                    size = Size(trackWidth + collapsedOutlinePx * 2f, backingHeight),
                    cornerRadius = CornerRadius(backingHeight / 2f, backingHeight / 2f),
                )
            }

            drawRoundRect(
                color = lerpColor(collapsedTrackColor, trackColor, expansion),
                topLeft = Offset(trackLeft, trackTop),
                size = Size(trackWidth, trackHeight),
                cornerRadius = trackCorner,
            )
            // 常驻两端端点圆点是中性端帽：填充取轨道色并衬深色描边圆环，先于缓冲/已播段绘制。
            // 已播纯白段覆盖处不再显示白色端点，避免右端被误读为「已播到此」。
            if (collapsedEndpointMarkers && expansion < 1f && trackWidth > 0f) {
                val markerAlpha = (1f - expansion).coerceIn(0f, 1f)
                val markerRadius = with(density) { SeekBarEndpointMarkerRadius.toPx() }
                if (darkBackground) {
                    val outlineColor = MediaOverlayTokens.ProgressCollapsedBacking.withOverlayAlpha(
                        MediaOverlayTokens.ProgressCollapsedBacking.alpha * markerAlpha,
                    )
                    val outlineRadius = markerRadius + collapsedOutlinePx
                    drawCircle(
                        color = outlineColor,
                        radius = outlineRadius,
                        center = Offset(trackLeft, centerY),
                    )
                    drawCircle(
                        color = outlineColor,
                        radius = outlineRadius,
                        center = Offset(trackLeft + trackWidth, centerY),
                    )
                }
                val markerColor = collapsedTrackColor.withOverlayAlpha(collapsedTrackColor.alpha * markerAlpha)
                drawCircle(
                    color = markerColor,
                    radius = markerRadius,
                    center = Offset(trackLeft, centerY),
                )
                drawCircle(
                    color = markerColor,
                    radius = markerRadius,
                    center = Offset(trackLeft + trackWidth, centerY),
                )
            }
            val bufferedWidth = trackWidth * bufferedFraction
            if (bufferedWidth > 0f) {
                drawRoundRect(
                    color = lerpColor(collapsedBufferedColor, bufferedColor, expansion),
                    topLeft = Offset(if (isRtl) trackLeft + trackWidth - bufferedWidth else trackLeft, trackTop),
                    size = Size(bufferedWidth, trackHeight),
                    cornerRadius = trackCorner,
                )
            }
            val activeWidth = trackWidth * fraction
            if (activeWidth > 0f) {
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(if (isRtl) trackLeft + trackWidth - activeWidth else trackLeft, trackTop),
                    size = Size(activeWidth, trackHeight),
                    cornerRadius = trackCorner,
                )
            }
            val thumbRadius = with(density) {
                (if (isScrubbing) AppPlayerLayout.seekBarScrubThumbRadius else AppPlayerLayout.seekBarThumbRadius).toPx() * expansion
            }
            val thumbProgressX = if (isRtl) {
                trackLeft + trackWidth * (1f - fraction)
            } else {
                trackLeft + trackWidth * fraction
            }
            if (expansion > 0f) {
                val thumbX = thumbProgressX.coerceIn(
                    trackLeft + thumbRadius,
                    (trackLeft + trackWidth - thumbRadius).coerceAtLeast(trackLeft + thumbRadius),
                )
                if (isScrubbing) {
                    drawCircle(
                        color = MediaOverlayTokens.scrubThumbHalo(accent),
                        radius = thumbRadius * SCRUB_HALO_RADIUS_MULTIPLIER,
                        center = Offset(thumbX, centerY),
                    )
                }
                drawCircle(
                    color = thumbColor,
                    radius = thumbRadius,
                    center = Offset(thumbX, centerY),
                )
            }
        }

        if (isScrubbing) {
            val hasPreview = scrubPreview != null
            val minBubbleWidth = if (hasPreview) {
                AppComponentTokens.ScrubBubblePreviewWidth
            } else {
                AppComponentTokens.ScrubBubbleWidth
            }
            val yOffset = if (hasPreview) {
                -with(density) { AppComponentTokens.ScrubPreviewLift.toPx() }.roundToInt()
            } else {
                0
            }
            Box(
                modifier = Modifier
                    .align(AbsoluteAlignment.TopLeft)
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        val xOffset = clampSeekBubbleOffset(
                            barWidthPx = barWidthHolder.widthPx,
                            bubbleWidthPx = placeable.width.toFloat(),
                            fraction = resolveSeekBubbleFraction(fraction, isRtl),
                        )
                        layout(placeable.width, placeable.height) {
                            placeable.place(xOffset.roundToInt(), yOffset)
                        }
                    }
                    .widthIn(min = minBubbleWidth)
                    .background(
                        color = palette.surface,
                        shape = RoundedCornerShape(AppRadii.control),
                    )
                    .padding(horizontal = if (hasPreview) Spacing.s4 else Spacing.s8, vertical = Spacing.s4),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (scrubPreview != null) {
                        Image(
                            bitmap = scrubPreview,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .width(AppComponentTokens.ScrubPreviewWidth)
                                .height(AppComponentTokens.ScrubPreviewHeight)
                                .clip(RoundedCornerShape(AppRadii.small)),
                        )
                        Spacer(Modifier.height(Spacing.s4))
                    }
                    Text(
                        text = formatPlaybackTime(positionMs),
                        style = AppTextStyles.caption.tabular(),
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
