/*
[INPUT]: 依赖 Android（Build、RoundedCorner、View、ViewTreeObserver、WindowInsets、RequiresApi）、Compose runtime（Composable、DisposableEffect、State、compositionLocalOf、getValue/mutableStateOf/remember/setValue）、ui（Modifier、platform.LocalView、unit.Dp）、ui.theme.Spacing 与 ui.components.SeekBarEndStyle
[OUTPUT]: 导出 internal SeekBarCornerTreatment、FallbackCornerSafeInset、resolveBottomCornerRadiusDp、resolveSeekBarCornerTreatment、resolveSeekBarEndInset、resolveSeekBarExtraEndInset、resolveSeekBarEndpointMarkerAlpha、ScreenCornerRadiusOverride、LocalScreenCornerRadiusOverride、SeekBarCornerAdaptation、rememberSeekBarCornerAdaptation 与 rememberScreenBottomCornerRadiusDp
[POS]: ui/player 的进度条圆角安全区适配层。进度条绘制内缩在呼出与常驻两态保持一致：外层容器已按 O1 基础内缩 horizontalInset（16dp），屏幕底部圆角安全区（API 31+ 经 WindowInsets.getRoundedCorner 读取底部两角半径取较大值加 4dp；读不到时兜底 16dp）大于基础内缩时仅补足差额，不再额外叠加。展开与常驻共用同一内缩值，细条任何方向都不延伸到屏幕外。LocalScreenCornerRadiusOverride 仅供截图与渲染测试固定圆角模式。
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
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liyifan.oneframe.ui.components.SeekBarEndStyle
import com.liyifan.oneframe.ui.theme.Spacing

/** 进度条两端相对屏幕边缘的圆角安全内缩：保证展开与常驻共用同一安全区。 */
internal data class SeekBarCornerTreatment(
    val cornerSafeInset: Dp,
)

/** 读不到系统圆角时的兜底内缩距离，让细条避开屏幕圆角并一眼可见是有意内缩。 */
internal val FallbackCornerSafeInset: Dp = Spacing.s16

/** 圆角安全区外再留出的呼吸间距，避免圆头端点贴住屏幕圆角弧线。 */
private val ScreenCornerSafeGap: Dp = Spacing.s4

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

/** 选择进度条圆角安全内缩量：有正圆角半径时为半径加安全间距，否则走兜底内缩。 */
internal fun resolveSeekBarCornerTreatment(screenCornerRadius: Dp?): SeekBarCornerTreatment {
    val radius = screenCornerRadius?.takeIf { it > Spacing.none }
    val inset = if (radius != null) radius + ScreenCornerSafeGap else FallbackCornerSafeInset
    return SeekBarCornerTreatment(cornerSafeInset = inset)
}

/** 进度条绘制边相对屏幕边缘的统一内缩：呼出与常驻一致，取 O1 基础内缩与圆角安全区的较大值。 */
internal fun resolveSeekBarEndInset(
    horizontalInset: Dp,
    treatment: SeekBarCornerTreatment,
): Dp = maxOf(horizontalInset, treatment.cornerSafeInset)

/** 进度条内容相对外层容器再追加的内缩：外层容器已内缩 horizontalInset，圆角安全区更大时仅补足差额。 */
internal fun resolveSeekBarExtraEndInset(
    horizontalInset: Dp,
    treatment: SeekBarCornerTreatment,
): Dp = (resolveSeekBarEndInset(horizontalInset, treatment) - horizontalInset).coerceAtLeast(Spacing.none)

/** 端点圆头标记不透明度：常驻态为 1，随展开淡出。 */
internal fun resolveSeekBarEndpointMarkerAlpha(expansionFraction: Float): Float = 1f - expansionFraction.coerceIn(0f, 1f)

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

/** 圆角安全区适配结果：内缩量策略与传给 PlayerSeekBar 的端点样式。 */
internal class SeekBarCornerAdaptation(
    val treatment: SeekBarCornerTreatment,
    val horizontalInset: Dp,
) {
    /** 展开与常驻共用同一内缩并绘制端点圆点，端点标记随展开淡出。 */
    val endStyle: SeekBarEndStyle
        get() = SeekBarEndStyle(
            inset = resolveSeekBarExtraEndInset(horizontalInset, treatment),
            showMarkers = resolveSeekBarEndpointMarkerAlpha(expansionFraction = 0f) > 0f,
        )
}

@Composable
internal fun rememberSeekBarCornerAdaptation(horizontalInset: Dp = Spacing.none): SeekBarCornerAdaptation {
    val systemRadius = rememberScreenBottomCornerRadiusDp()
    val override = LocalScreenCornerRadiusOverride.current
    val radius = when (override) {
        is ScreenCornerRadiusOverride.Fixed -> override.radius
        ScreenCornerRadiusOverride.FromWindowInsets -> systemRadius
    }
    val treatment = remember(radius) { resolveSeekBarCornerTreatment(radius) }
    return remember(treatment, horizontalInset) { SeekBarCornerAdaptation(treatment = treatment, horizontalInset = horizontalInset) }
}
