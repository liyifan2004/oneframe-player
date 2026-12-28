/*
[INPUT]: 依赖 Android（Build、view.RoundedCorner、view.ViewTreeObserver、view.WindowInsets）、Compose（runtime.Composable/compositionLocalOf/staticCompositionLocalOf/LaunchedEffect/DisposableEffect/remember/mutableStateOf/getValue/setValue/withFrameNanos、ui.platform.LocalDensity/LocalView/LocalConfiguration、ui.unit.Density/Dp）、ui.theme.AppPlayerLayout
[OUTPUT]: 导出 internal PLAYER_COLLAPSED_PROGRESS_CORNER_GAP、PLAYER_COLLAPSED_PROGRESS_FALLBACK_INSET、PlayerScreenCornerRadiusSource、LocalPlayerScreenCornerRadius、resolveCollapsedPlayerProgressHorizontalInset、readPlayerScreenCornerRadiusDp、rememberPlayerScreenCornerRadiusDp
[POS]: ui/player 的常驻进度条圆角安全内缩唯一来源。API 31+ 经 WindowInsets.getRoundedCorner 读取左右下角取较大值，API < 31 或 insets 未就绪回退固定 32dp 安全内缩；展开态不走此内缩。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.os.Build
import android.view.RoundedCorner
import android.view.ViewTreeObserver
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.ui.theme.AppPlayerLayout
import android.view.WindowInsets as PlatformWindowInsets

/** 常驻进度条圆角安全内缩：屏幕圆角半径之外再留 2dp。 */
internal val PLAYER_COLLAPSED_PROGRESS_CORNER_GAP: Dp = AppPlayerLayout.collapsedProgressCornerGap

/** API 31 以下读不到屏幕圆角时的固定安全内缩（覆盖常见圆角半径上限）。 */
internal val PLAYER_COLLAPSED_PROGRESS_FALLBACK_INSET: Dp = AppPlayerLayout.collapsedProgressFallbackInset

/** 屏幕圆角半径读取来源：生产走平台窗口 insets，截图与测试可注入固定值或不可用路径。 */
internal sealed interface PlayerScreenCornerRadiusSource {
    data object Platform : PlayerScreenCornerRadiusSource
    data class Fixed(val radiusDp: Dp?) : PlayerScreenCornerRadiusSource
}

/** 覆盖屏幕圆角半径来源；默认走平台 API 31+ WindowInsets 圆角读数。 */
internal val LocalPlayerScreenCornerRadius = staticCompositionLocalOf<PlayerScreenCornerRadiusSource> {
    PlayerScreenCornerRadiusSource.Platform
}

/**
 * 常驻（收起态）进度条左右内缩 = max(内容盒内缩, 屏幕圆角半径 + 2dp)；
 * 屏幕圆角读不到（API < 31）时回退固定 32dp 安全内缩。展开态直接使用内容盒内缩，不受影响。
 */
internal fun resolveCollapsedPlayerProgressHorizontalInset(
    contentInset: Dp,
    screenCornerRadius: Dp?,
): Dp = if (screenCornerRadius == null) {
    maxOf(contentInset, PLAYER_COLLAPSED_PROGRESS_FALLBACK_INSET)
} else {
    maxOf(contentInset, screenCornerRadius + PLAYER_COLLAPSED_PROGRESS_CORNER_GAP)
}

/** 从平台窗口 insets 读取左右下角圆角半径较大值；API < 31 或 insets 未就绪返回 null。 */
internal fun readPlayerScreenCornerRadiusDp(
    insets: PlatformWindowInsets?,
    density: Density,
): Dp? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || insets == null) return null
    val bottomLeft = insets.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_LEFT)?.radius ?: 0
    val bottomRight = insets.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_RIGHT)?.radius ?: 0
    val radiusPx = maxOf(bottomLeft, bottomRight)
    return with(density) { radiusPx.toDp() }
}

/** 读取当前窗口底部圆角半径：API 31+ 平台读数，读不到或未就绪返回 null 供规则回退 32dp。 */
@Composable
internal fun rememberPlayerScreenCornerRadiusDp(): Dp? {
    val source = LocalPlayerScreenCornerRadius.current
    if (source is PlayerScreenCornerRadiusSource.Fixed) return source.radiusDp
    val view = LocalView.current
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    var radiusDp by remember(view, density, configuration) {
        mutableStateOf(readPlayerScreenCornerRadiusDp(view.rootWindowInsets, density))
    }
    LaunchedEffect(view, density, configuration) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            withFrameNanos { }
            radiusDp = readPlayerScreenCornerRadiusDp(view.rootWindowInsets, density)
        }
    }
    DisposableEffect(view, density, configuration) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return@DisposableEffect onDispose {}
        }
        val listener = ViewTreeObserver.OnGlobalLayoutListener {
            val updated = readPlayerScreenCornerRadiusDp(view.rootWindowInsets, density)
            if (updated != null && updated != radiusDp) radiusDp = updated
        }
        view.viewTreeObserver.addOnGlobalLayoutListener(listener)
        onDispose { view.viewTreeObserver.removeOnGlobalLayoutListener(listener) }
    }
    return radiusDp
}
