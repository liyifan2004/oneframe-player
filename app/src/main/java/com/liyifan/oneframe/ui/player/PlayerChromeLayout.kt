/*
[INPUT]: 依赖 Android（content.pm.ActivityInfo）、Compose ui.unit.Dp、ui.theme（AppComponentTokens、AppIconSize、AppSpacing、Spacing）
[OUTPUT]: 导出 PlayerChromeOrientation、PlayerChromeMetrics、playerChromeMetrics、resolvePlayerChromeOrientation、shouldUseLandscapeControlStrip、PlayerBottomBarLayout 与 resolvePlayerBottomBarLayout、PlayerCalloutHeights、resolvePlayerCalloutHeights、resolveFullscreenOrientationRequest、PLAYER_UTILITY_ICON_SIZE、PLAYER_LOCK_ICON_SIZE、PlayerTopBarTransitionState 与 LocalPlayerTopBarTransition、LocalPlayerPersistentTitle、TopBarPalette 与 resolveTopBarPalette、TopBarTitleColors 与 resolveTopBarTitleColors、topBarDownFocusModifier、TopBarScrimLayer
[POS]: ui/player 的横竖屏独立布局度量层。竖屏与横屏各自持有独立的顶栏/底栏内边距、工具行间距与中线控制组间距，并按方向给出呼出控件上下合计高度预算与全屏方向切换请求；所有布局组件与测试共同读取此唯一来源。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.content.pm.ActivityInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appColors
import com.liyifan.oneframe.ui.theme.withOverlayAlpha

/** 播放页独立布局方向：竖屏与横屏分别取各自度量，不互相拉伸。 */
enum class PlayerChromeOrientation {
    Portrait,
    Landscape,
}

/** 单一方向下一整套播放器控件度量，竖屏与横屏各自独立设定。 */
internal data class PlayerChromeMetrics(
    val horizontalPadding: Dp,
    val topBarVerticalPadding: Dp,
    val bottomBarTopPadding: Dp,
    val bottomBarBottomPadding: Dp,
    val utilityButtonSpacing: Dp,
    val bottomRowGap: Dp,
    val centerControlGap: Dp,
    val inlineControlStrip: Boolean,
)

/** 底部工具图标统一尺寸：底栏工具行按钮共用同一常量。 */
internal val PLAYER_UTILITY_ICON_SIZE: Dp = AppIconSize.s18

/** 锁定图标光学修正尺寸：闭锁字形在 24 画布中占比高于其余工具图标，缩小一档与 18dp 工具图标视觉等重。 */
internal val PLAYER_LOCK_ICON_SIZE: Dp = AppIconSize.s16

/** 竖屏与横屏各自独立的度量表：竖屏压缩工具行间距保证单行，横屏压缩为单行控制条。 */
internal fun playerChromeMetrics(orientation: PlayerChromeOrientation): PlayerChromeMetrics = when (orientation) {
    PlayerChromeOrientation.Portrait -> PlayerChromeMetrics(
        horizontalPadding = AppSpacing.screenHorizontal,
        topBarVerticalPadding = Spacing.s4,
        bottomBarTopPadding = Spacing.s4,
        bottomBarBottomPadding = AppSpacing.inlineGap,
        utilityButtonSpacing = Spacing.s4,
        bottomRowGap = Spacing.s4,
        centerControlGap = AppSpacing.controlGap,
        inlineControlStrip = false,
    )
    PlayerChromeOrientation.Landscape -> PlayerChromeMetrics(
        horizontalPadding = AppSpacing.screenHorizontal,
        topBarVerticalPadding = Spacing.none,
        bottomBarTopPadding = Spacing.none,
        bottomBarBottomPadding = Spacing.none,
        utilityButtonSpacing = Spacing.s8,
        bottomRowGap = AppSpacing.inlineGap,
        centerControlGap = Spacing.s16,
        inlineControlStrip = true,
    )
}

internal fun resolvePlayerChromeOrientation(isLandscape: Boolean): PlayerChromeOrientation = if (isLandscape) {
    PlayerChromeOrientation.Landscape
} else {
    PlayerChromeOrientation.Portrait
}

/** 横屏单行控制条所需可用宽度：大字号或过窄窗口退回两行布局，保持 48dp 热区。 */
internal const val LANDSCAPE_CONTROL_STRIP_MIN_WIDTH_DP: Float = 560f
internal const val LANDSCAPE_CONTROL_STRIP_MAX_FONT_SCALE: Float = 1.3f

internal fun shouldUseLandscapeControlStrip(
    availableWidthDp: Float,
    fontScale: Float,
): Boolean = fontScale < LANDSCAPE_CONTROL_STRIP_MAX_FONT_SCALE &&
    availableWidthDp >= LANDSCAPE_CONTROL_STRIP_MIN_WIDTH_DP

/** 呼出控件上下两段实测高度预算：顶部标题操作区与底部进度工具区。 */
internal data class PlayerCalloutHeights(
    val top: Dp,
    val bottom: Dp,
) {
    val total: Dp get() = top + bottom
}

/**
 * 按方向计算呼出控件上下合计高度：
 * 顶部 = 上下内边距 + 48dp 按钮行 + 竖屏标题行 48dp；
 * 底部 = 上下内边距 + 48dp 进度条 + 时间/工具行（窄宽竖屏上下拆行时再加 48dp 与行距）+ 可选定时行 48dp；
 * 横屏单行控制条把时间、进度条与工具按钮并排，因此底部仅一行。
 */
internal fun resolvePlayerCalloutHeights(
    orientation: PlayerChromeOrientation,
    withTimerLabel: Boolean = false,
    fontScale: Float = 1f,
    layoutWidthDp: Float = 400f,
): PlayerCalloutHeights {
    val metrics = playerChromeMetrics(orientation)
    val touchTarget = AppComponentTokens.TouchTarget
    val rowHeight = touchTarget * fontScale.coerceAtLeast(1f)
    val titleRow = if (orientation == PlayerChromeOrientation.Portrait) touchTarget else Spacing.none
    val top = metrics.topBarVerticalPadding * 2 + rowHeight + titleRow
    val bottom = if (metrics.inlineControlStrip) {
        metrics.bottomBarTopPadding + rowHeight + metrics.bottomBarBottomPadding +
            if (withTimerLabel) rowHeight else Spacing.none
    } else {
        val usableWidth = bottomBarUsableWidthDp(layoutWidthDp, metrics.horizontalPadding.value)
        val stacked = shouldStackBottomControls(fontScale = fontScale, availableWidthDp = usableWidth)
        val stackedExtra = if (stacked) rowHeight + metrics.bottomRowGap else Spacing.none
        metrics.bottomBarTopPadding + rowHeight + rowHeight + stackedExtra + metrics.bottomBarBottomPadding +
            if (withTimerLabel) rowHeight else Spacing.none
    }
    return PlayerCalloutHeights(top = top, bottom = bottom)
}

/** 底栏布局形态：横屏单行控制条、竖屏/窄宽上下拆行、宽屏单行。 */
internal enum class PlayerBottomBarLayout {
    InlineStrip,
    Stacked,
    SingleRow,
}

internal fun resolvePlayerBottomBarLayout(
    orientation: PlayerChromeOrientation,
    availableWidthDp: Float,
    fontScale: Float,
): PlayerBottomBarLayout = when {
    playerChromeMetrics(orientation).inlineControlStrip &&
        shouldUseLandscapeControlStrip(availableWidthDp = availableWidthDp, fontScale = fontScale) ->
        PlayerBottomBarLayout.InlineStrip
    shouldStackBottomControls(fontScale = fontScale, availableWidthDp = availableWidthDp) ->
        PlayerBottomBarLayout.Stacked
    else -> PlayerBottomBarLayout.SingleRow
}

/** 顶栏呼出动画状态：操作区显隐、标题常驻↔呼出插值分数与极弱渐变透明度。 */
internal data class PlayerTopBarTransitionState(
    val actionsVisible: Boolean = true,
    val actionsAlpha: Float = 1f,
    val titleExpansionFraction: Float? = null,
    val scrimAlpha: Float = 1f,
)

internal val LocalPlayerTopBarTransition = compositionLocalOf { PlayerTopBarTransitionState() }

/** 常驻标题联动开关：由播放页以 CompositionLocal 下发，顶栏始终保留同一标题元素。 */
internal val LocalPlayerPersistentTitle = compositionLocalOf { false }

internal data class TopBarPalette(
    val foreground: Color,
    val secondaryForeground: Color,
    val actionTint: Color,
)

internal data class TopBarTitleColors(
    val title: Color,
    val secondary: Color,
)

@Composable
internal fun resolveTopBarPalette(withScrim: Boolean): TopBarPalette = if (withScrim) {
    TopBarPalette(
        foreground = MediaOverlayTokens.OverlayTextPrimary,
        secondaryForeground = MediaOverlayTokens.overlayText,
        actionTint = MediaOverlayTokens.overlayText,
    )
} else {
    TopBarPalette(
        foreground = appColors.textPrimary,
        secondaryForeground = appColors.textSecondary,
        actionTint = appColors.textSecondary,
    )
}

internal fun resolveTopBarTitleColors(
    typography: PlayerTitleTypography?,
    fallbackTitle: Color,
    fallbackSecondary: Color,
): TopBarTitleColors = if (typography == null) {
    TopBarTitleColors(title = fallbackTitle, secondary = fallbackSecondary)
} else {
    TopBarTitleColors(
        title = MediaOverlayTokens.OverlayTextPrimary.withOverlayAlpha(typography.titleAlpha),
        secondary = MediaOverlayTokens.overlayText.withOverlayAlpha(typography.pathAlpha),
    )
}

internal fun topBarDownFocusModifier(requester: FocusRequester?): Modifier = if (requester == null) {
    Modifier
} else {
    Modifier.focusProperties { down = requester }
}

@Composable
internal fun TopBarScrimLayer(
    withScrim: Boolean,
    scrimAlpha: Float,
    modifier: Modifier = Modifier,
) {
    if (!withScrim) return
    Box(
        modifier = modifier
            .graphicsLayer { alpha = scrimAlpha.coerceIn(0f, 1f) }
            .background(overlayScrimBrush(MediaOverlayTokens.TopBarScrimStops)),
    )
}

/** 全屏按钮点击后的目标方向：横屏全屏点击回到竖屏，竖屏点击进入横屏全屏。 */
internal fun resolveFullscreenOrientationRequest(isLandscape: Boolean): Int = if (isLandscape) {
    ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
} else {
    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
}
