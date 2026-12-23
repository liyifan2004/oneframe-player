/*
[INPUT]: 依赖 Android（Build、RoundedCorner、View、ViewTreeObserver、WindowInsets、RequiresApi）、Compose runtime（Composable、DisposableEffect、State、compositionLocalOf、getValue/mutableStateOf/remember/setValue）、ui（Modifier、geometry Offset/Rect/Size、graphics Outline/Path/Shape、graphicsLayer、platform.LocalView、unit Density/Dp/LayoutDirection）、ui.theme.Spacing 与 ui.components.SeekBarCollapsedEndStyle/LocalSeekBarCollapsedEndStyle
[OUTPUT]: 导出 internal SeekBarCornerTreatment、FallbackCornerSafeInset、resolveBottomCornerRadiusDp、resolveSeekBarCornerTreatment、resolveSeekBarCornerClipRadius、resolveSeekBarCollapsedEndInset、resolveSeekBarEndpointMarkerAlpha、BottomCornerClipShape、ScreenCornerRadiusOverride、LocalScreenCornerRadiusOverride、SeekBarCornerAdaptation、rememberSeekBarCornerAdaptation、rememberScreenBottomCornerRadiusDp 与 Modifier.seekBarScreenCornerClip
[POS]: ui/player 的常驻进度条圆角适配层。API 31+ 经 WindowInsets.getRoundedCorner 读取底部两角半径并用 BottomCornerClipShape 按真实圆弧裁切贴住屏幕底边、横贯全屏宽度的常驻细条容器，只在完全收起时裁切、一旦展开即取消裁切避免出现屏幕内弧线；API 26–30 或读不到圆角时返回 ShortenedEnds(16dp) 由 PlayerSeekBar 两端内缩并绘制 2dp 端点圆点。LocalScreenCornerRadiusOverride 仅供截图与渲染测试固定圆角模式。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.os.Build
import android.view.RoundedCorner
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowInsets
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.liyifan.oneframe.ui.components.SeekBarCollapsedEndStyle
import com.liyifan.oneframe.ui.theme.Spacing

/** 常驻进度条圆角适配策略：能读到系统圆角时按底部圆角裁切，读不到时两端缩短并绘制端点圆点。 */
internal sealed interface SeekBarCornerTreatment {
    data class ScreenCornerClip(val cornerRadius: Dp) : SeekBarCornerTreatment
    data class ShortenedEnds(val inset: Dp) : SeekBarCornerTreatment
}

/** 兜底路径两端缩短的安全距离，让细条避开屏幕圆角并一眼可见是有意缩短。 */
internal val FallbackCornerSafeInset: Dp = Spacing.s16

/** 截图与渲染测试固定系统圆角模式的覆盖入口；默认读取窗口 Insets。 */
internal sealed interface ScreenCornerRadiusOverride {
    data object FromWindowInsets : ScreenCornerRadiusOverride
    data class Fixed(val radius: Dp?) : ScreenCornerRadiusOverride
}

internal val LocalScreenCornerRadiusOverride = compositionLocalOf<ScreenCornerRadiusOverride> {
    ScreenCornerRadiusOverride.FromWindowInsets
}

/** 从系统底部圆角像素值换算 dp：取左右底部圆角较大值，无圆角或密度非法返回 null。 */
internal fun resolveBottomCornerRadiusDp(
    bottomLeftRadiusPx: Int,
    bottomRightRadiusPx: Int,
    density: Float,
): Dp? {
    if (density <= 0f) return null
    val radiusPx = maxOf(bottomLeftRadiusPx, bottomRightRadiusPx)
    if (radiusPx <= 0) return null
    return (radiusPx / density).dp
}

/** 选择常驻进度条圆角适配策略：有正圆角半径走按圆角裁切，否则走缩短端点兜底。 */
internal fun resolveSeekBarCornerTreatment(screenCornerRadius: Dp?): SeekBarCornerTreatment = if (screenCornerRadius != null && screenCornerRadius > Spacing.none) {
    SeekBarCornerTreatment.ScreenCornerClip(screenCornerRadius)
} else {
    SeekBarCornerTreatment.ShortenedEnds(FallbackCornerSafeInset)
}

/**
 * 按圆角裁切模式的裁切半径：仅在完全收起（贴住屏幕底边）时按真实屏幕圆角半径裁切；
 * 一旦开始展开（细条离开屏幕底边并内缩）立即取消裁切，避免在屏幕内部留下错误弧线。
 */
internal fun resolveSeekBarCornerClipRadius(
    treatment: SeekBarCornerTreatment,
    expansionFraction: Float,
): Dp? = (treatment as? SeekBarCornerTreatment.ScreenCornerClip)?.let { clip ->
    if (expansionFraction <= CORNER_CLIP_EXPANSION_EPSILON) clip.cornerRadius else Spacing.none
}

private const val CORNER_CLIP_EXPANSION_EPSILON: Float = 0.0001f

/** 常驻细条两端缩短量：仅兜底模式生效，随展开分数线性归零。 */
internal fun resolveSeekBarCollapsedEndInset(
    treatment: SeekBarCornerTreatment,
    expansionFraction: Float,
): Dp = when (treatment) {
    is SeekBarCornerTreatment.ScreenCornerClip -> Spacing.none
    is SeekBarCornerTreatment.ShortenedEnds -> treatment.inset * (1f - expansionFraction.coerceIn(0f, 1f))
}

/** 兜底端点标记不透明度：兜底模式常驻态为 1，随展开淡出；圆角裁切模式不绘制标记。 */
internal fun resolveSeekBarEndpointMarkerAlpha(
    treatment: SeekBarCornerTreatment,
    expansionFraction: Float,
): Float = when (treatment) {
    is SeekBarCornerTreatment.ScreenCornerClip -> 0f
    is SeekBarCornerTreatment.ShortenedEnds -> 1f - expansionFraction.coerceIn(0f, 1f)
}

/** 底部两角按半径绘制圆弧的裁切形状：不把半径夹取到高度一半，保留真实屏幕圆角弧线。 */
internal class BottomCornerClipShape : Shape {
    var cornerRadiusPx: Float = 0f

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val radius = cornerRadiusPx.coerceIn(0f, size.width / 2f)
        if (radius <= 0f || size.width <= 0f || size.height <= 0f) {
            return Outline.Rectangle(Rect(Offset.Zero, size))
        }
        val path = Path().apply {
            moveTo(0f, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width, size.height - radius)
            arcTo(
                rect = Rect(
                    left = size.width - 2f * radius,
                    top = size.height - 2f * radius,
                    right = size.width,
                    bottom = size.height,
                ),
                startAngleDegrees = 0f,
                sweepAngleDegrees = 90f,
                forceMoveTo = false,
            )
            lineTo(radius, size.height)
            arcTo(
                rect = Rect(
                    left = 0f,
                    top = size.height - 2f * radius,
                    right = 2f * radius,
                    bottom = size.height,
                ),
                startAngleDegrees = 90f,
                sweepAngleDegrees = 90f,
                forceMoveTo = false,
            )
            close()
        }
        return Outline.Generic(path)
    }
}

/** 读取并观察系统底部圆角半径（API 31+ 经 WindowInsets.getRoundedCorner）；取不到返回 null 走兜底。 */
@Composable
internal fun rememberScreenBottomCornerRadiusDp(): Dp? {
    val view = LocalView.current
    var cornerRadius by remember(view) { mutableStateOf(readScreenBottomCornerRadiusDp(view)) }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        DisposableEffect(view) {
            val listener = ViewTreeObserver.OnGlobalLayoutListener {
                cornerRadius = readScreenBottomCornerRadiusDp(view)
            }
            view.viewTreeObserver.addOnGlobalLayoutListener(listener)
            listener.onGlobalLayout()
            onDispose {
                view.viewTreeObserver.removeOnGlobalLayoutListener(listener)
            }
        }
    }
    return cornerRadius
}

private fun readScreenBottomCornerRadiusDp(view: View): Dp? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val insets = view.rootWindowInsets ?: return null
        return readBottomCornerRadiusDp(insets, view.resources.displayMetrics.density)
    }
    return null
}

@RequiresApi(Build.VERSION_CODES.S)
private fun readBottomCornerRadiusDp(insets: WindowInsets, density: Float): Dp? {
    val bottomLeft = insets.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_LEFT)?.radius ?: 0
    val bottomRight = insets.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_RIGHT)?.radius ?: 0
    return resolveBottomCornerRadiusDp(bottomLeft, bottomRight, density)
}

/** 圆角适配结果：策略、按策略创建的裁切形状与兜底端点样式。 */
internal class SeekBarCornerAdaptation(
    val treatment: SeekBarCornerTreatment,
    val clipShape: BottomCornerClipShape?,
) {
    /** 兜底模式下传给 PlayerSeekBar 的常驻两端样式；圆角裁切模式不内缩、不绘制端点圆点。 */
    val collapsedEndStyle: SeekBarCollapsedEndStyle
        get() = SeekBarCollapsedEndStyle(
            inset = resolveSeekBarCollapsedEndInset(treatment, expansionFraction = 0f),
            showMarkers = resolveSeekBarEndpointMarkerAlpha(treatment, expansionFraction = 0f) > 0f,
        )
}

@Composable
internal fun rememberSeekBarCornerAdaptation(): SeekBarCornerAdaptation {
    val systemRadius = rememberScreenBottomCornerRadiusDp()
    val override = LocalScreenCornerRadiusOverride.current
    val radius = when (override) {
        is ScreenCornerRadiusOverride.Fixed -> override.radius
        ScreenCornerRadiusOverride.FromWindowInsets -> systemRadius
    }
    val treatment = remember(radius) { resolveSeekBarCornerTreatment(radius) }
    return remember(treatment) {
        SeekBarCornerAdaptation(
            treatment = treatment,
            clipShape = (treatment as? SeekBarCornerTreatment.ScreenCornerClip)?.let { BottomCornerClipShape() },
        )
    }
}

/** 仅圆角裁切模式生效：在绘制阶段按展开分数收缩底部圆角半径并裁切容器。 */
internal fun Modifier.seekBarScreenCornerClip(
    adaptation: SeekBarCornerAdaptation,
    expansion: State<Float>,
): Modifier {
    val clipShape = adaptation.clipShape ?: return this
    return graphicsLayer {
        val radiusPx = resolveSeekBarCornerClipRadius(
            treatment = adaptation.treatment,
            expansionFraction = expansion.value,
        )?.toPx() ?: 0f
        if (radiusPx > 0f) {
            clipShape.cornerRadiusPx = radiusPx
            shape = clipShape
            clip = true
        } else {
            clip = false
        }
    }
}
