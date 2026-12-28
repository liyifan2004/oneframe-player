/*
[INPUT]: 依赖 Android（content.pm.ActivityInfo）、Compose（foundation.background、foundation.layout.WindowInsets/displayCutout/navigationBars/statusBarsIgnoringVisibility、runtime.Composable/compositionLocalOf/remember、ui.Modifier/focus.FocusRequester/graphics.Color/graphicsLayer、ui.platform.LocalDensity/LocalLayoutDirection、ui.unit.Dp）、ui.theme（AppComponentTokens、AppIconSize、AppPlayerLayout、AppSpacing、MediaOverlayTokens、Spacing、appColors）
[OUTPUT]: 导出三段式布局模型（PlayerChromeOrientation、PlayerChromeEdge Start/Center/End 与竖屏传输/时间/工具靠边常量、PlayerChromeInsets/PlayerChromeSystemInsets 与 resolvePlayerChromeInsets、rememberPlayerChromeInsets、PlayerChromeMetrics 与 playerChromeMetrics、resolvePlayerChromeOrientation、PlayerCalloutHeights 与 resolvePlayerCalloutHeights（横屏顶部按 landscapeCompactTitleHeight 估算、有效拆行扣除可同行的时间与工具行）、chrome 容器测试标签常量）、resolveFullscreenOrientationRequest、PLAYER_UTILITY_ICON_SIZE、PLAYER_LOCK_ICON_SIZE、PLAYER_TOOL_SLOT_WIDTH、PlayerTopBarTransitionState 与 LocalPlayerTopBarTransition、TopBarPalette 与 resolveTopBarPalette、topBarDownFocusModifier、TopBarScrimLayer
[POS]: ui/player 的三段式播放器 chrome 布局唯一来源：A 顶部层（A1 按钮行 + A2 标题块）、B 画面层（B1 传输控件）与 C 底部层（C1 进度条 + C2 时间 + C3 工具按钮行）共用同一套安全区边距（O1 左右对称 max(left,right)+16dp、O2 顶部状态栏 inset、O3 底部导航栏 inset）与簇间距（组内 4dp、行间 8dp）；内容盒左右缘是展开态进度条、时间、工具组与标题的对齐基准，竖屏传输组按 Center 常量居中且时间恒靠左、工具组恒靠右；常驻收起进度条圆角安全内缩规则见 PlayerChromeCornerInsets.kt；所有布局组件与测试共同读取此唯一来源。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.content.pm.ActivityInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppPlayerLayout
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appColors

/** 播放页独立布局方向：竖屏与横屏分别取各自度量，不互相拉伸。 */
enum class PlayerChromeOrientation {
    Portrait,
    Landscape,
}

/** 播放器底部层对齐方向：Start 为左、Center 为居中、End 为右。 */
enum class PlayerChromeEdge {
    Start,
    Center,
    End,
}

/** 三段式 chrome 容器测试标签：经 uiautomator 资源 id 读取各层实测 bounds 供验收。 */
internal const val PLAYER_CHROME_TOP_ACTIONS_TAG: String = "player_chrome_top_actions"
internal const val PLAYER_CHROME_TOP_TITLE_TAG: String = "player_chrome_top_title"
internal const val PLAYER_CHROME_TRANSPORT_TAG: String = "player_chrome_transport"
internal const val PLAYER_CHROME_PROGRESS_TAG: String = "player_chrome_progress"
internal const val PLAYER_CHROME_TIME_TAG: String = "player_chrome_time"
internal const val PLAYER_CHROME_TOOLS_TAG: String = "player_chrome_tools"
internal const val PLAYER_CHROME_TOOL_QUEUE_TAG: String = "player_chrome_tool_queue"
internal const val PLAYER_CHROME_TOOL_SPEED_TAG: String = "player_chrome_tool_speed"
internal const val PLAYER_CHROME_TOOL_TIMER_TAG: String = "player_chrome_tool_timer"
internal const val PLAYER_CHROME_TOOL_VOLUME_TAG: String = "player_chrome_tool_volume"
internal const val PLAYER_CHROME_TOOL_LOCK_TAG: String = "player_chrome_tool_lock"

/** 竖屏 C 层传输组对齐侧（R8 拍板居中）；只需改这一处即可切换左/中/右。 */
internal val PLAYER_PORTRAIT_TRANSPORT_EDGE: PlayerChromeEdge = PlayerChromeEdge.Center

/** 竖屏 C 层时间靠边侧：恒左对齐内容盒，不随传输组对齐侧变化。 */
internal val PLAYER_PORTRAIT_TIME_EDGE: PlayerChromeEdge = PlayerChromeEdge.Start

/** 竖屏 C 层工具组靠边侧：传输组居中时仍恒靠右。 */
internal val PLAYER_PORTRAIT_TOOL_EDGE: PlayerChromeEdge
    get() = when (PLAYER_PORTRAIT_TRANSPORT_EDGE) {
        PlayerChromeEdge.Start -> PlayerChromeEdge.End
        PlayerChromeEdge.Center -> PlayerChromeEdge.End
        PlayerChromeEdge.End -> PlayerChromeEdge.Start
    }

/**
 * 三段式 chrome 安全区边距：左右恒对称（O1）、顶部取状态栏/横屏开孔较大值（O2）、底部取导航栏（O3）。
 */
internal data class PlayerChromeInsets(
    val top: Dp,
    val bottom: Dp,
    val left: Dp,
    val right: Dp,
) {
    val horizontal: Dp get() = left
}

/** 窗口原始安全区值：状态栏顶、开孔顶与左右、导航栏底与左右。 */
internal data class PlayerChromeSystemInsets(
    val statusBarTop: Dp,
    val displayCutoutTop: Dp,
    val displayCutoutLeft: Dp,
    val displayCutoutRight: Dp,
    val navigationBarBottom: Dp,
    val navigationBarLeft: Dp = Spacing.none,
    val navigationBarRight: Dp = Spacing.none,
)

/** 纯规则：由系统安全区原始值解析三段式边距；O1 对称内缩 = max(左内缩, 右内缩) + 16dp。 */
internal fun resolvePlayerChromeInsets(
    orientation: PlayerChromeOrientation,
    system: PlayerChromeSystemInsets,
    extraTop: Dp = Spacing.none,
    extraHorizontal: Dp = Spacing.none,
): PlayerChromeInsets {
    val top = if (orientation == PlayerChromeOrientation.Landscape) {
        maxOf(system.statusBarTop, system.displayCutoutTop)
    } else {
        system.statusBarTop
    }
    val leftInset = maxOf(system.displayCutoutLeft, system.navigationBarLeft)
    val rightInset = maxOf(system.displayCutoutRight, system.navigationBarRight)
    val symmetricSide = maxOf(leftInset, rightInset) + AppSpacing.screenHorizontal + extraHorizontal
    return PlayerChromeInsets(
        top = top + extraTop,
        bottom = system.navigationBarBottom,
        left = symmetricSide,
        right = symmetricSide,
    )
}

/** 组合内读取当前窗口安全区并按三段式模型解析；额外过扫描仅作用于 TV。 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun rememberPlayerChromeInsets(
    orientation: PlayerChromeOrientation,
    extraTop: Dp = Spacing.none,
    extraHorizontal: Dp = Spacing.none,
): PlayerChromeInsets {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val statusBars = WindowInsets.statusBarsIgnoringVisibility
    val displayCutout = WindowInsets.displayCutout
    val navigationBars = WindowInsets.navigationBarsIgnoringVisibility
    val statusTop = statusBars.getTop(density)
    val cutoutTop = displayCutout.getTop(density)
    val cutoutLeft = displayCutout.getLeft(density, layoutDirection)
    val cutoutRight = displayCutout.getRight(density, layoutDirection)
    val navBottom = navigationBars.getBottom(density)
    val navLeft = navigationBars.getLeft(density, layoutDirection)
    val navRight = navigationBars.getRight(density, layoutDirection)
    return remember(
        orientation,
        statusTop,
        cutoutTop,
        cutoutLeft,
        cutoutRight,
        navBottom,
        navLeft,
        navRight,
        extraTop,
        extraHorizontal,
        density,
    ) {
        with(density) {
            resolvePlayerChromeInsets(
                orientation = orientation,
                system = PlayerChromeSystemInsets(
                    statusBarTop = statusTop.toDp(),
                    displayCutoutTop = cutoutTop.toDp(),
                    displayCutoutLeft = cutoutLeft.toDp(),
                    displayCutoutRight = cutoutRight.toDp(),
                    navigationBarBottom = navBottom.toDp(),
                    navigationBarLeft = navLeft.toDp(),
                    navigationBarRight = navRight.toDp(),
                ),
                extraTop = extraTop,
                extraHorizontal = extraHorizontal,
            )
        }
    }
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
    val actionButtonSpacing: Dp,
    val transportButtonSpacing: Dp,
    val rowGap: Dp,
    val scrimHeight: Dp,
)

/** 底部工具图标统一尺寸：24dp 光学网格图标集在底栏的 18dp 光学尺寸。 */
internal val PLAYER_UTILITY_ICON_SIZE: Dp = AppIconSize.s18

/** 锁定图标光学修正尺寸：闭锁字形在 24dp 画布中占比高于其余工具图标，缩小一档与其他工具图标视觉等重。 */
internal val PLAYER_LOCK_ICON_SIZE: Dp = AppIconSize.s16

/** 底栏工具槽位固定宽度：48dp 触控目标，倍速胶囊按最长倍速文案 4x 同宽占位（1.0x / 1.2x / 4.0x 三态等宽）。 */
internal val PLAYER_TOOL_SLOT_WIDTH: Dp = AppComponentTokens.IconButtonSize

/** 竖屏与横屏各自独立的度量表：组内收紧为 4dp 簇间距（O7），行间保持 8dp；横屏画面层传输组维持 16dp 间距。 */
internal fun playerChromeMetrics(orientation: PlayerChromeOrientation): PlayerChromeMetrics = when (orientation) {
    PlayerChromeOrientation.Portrait -> PlayerChromeMetrics(
        horizontalPadding = AppSpacing.screenHorizontal,
        topBarVerticalPadding = Spacing.none,
        bottomBarTopPadding = Spacing.none,
        bottomBarBottomPadding = Spacing.none,
        utilityButtonSpacing = Spacing.s4,
        bottomRowGap = Spacing.s8,
        centerControlGap = Spacing.s4,
        actionButtonSpacing = Spacing.s4,
        transportButtonSpacing = Spacing.s8,
        rowGap = Spacing.s8,
        scrimHeight = AppPlayerLayout.topBarScrimHeight,
    )
    PlayerChromeOrientation.Landscape -> PlayerChromeMetrics(
        horizontalPadding = AppSpacing.screenHorizontal,
        topBarVerticalPadding = Spacing.none,
        bottomBarTopPadding = Spacing.none,
        bottomBarBottomPadding = Spacing.none,
        utilityButtonSpacing = Spacing.s4,
        bottomRowGap = Spacing.s8,
        centerControlGap = Spacing.s16,
        actionButtonSpacing = Spacing.s4,
        transportButtonSpacing = Spacing.s16,
        rowGap = Spacing.s8,
        scrimHeight = AppPlayerLayout.topBarScrimHeight,
    )
}

internal fun resolvePlayerChromeOrientation(isLandscape: Boolean): PlayerChromeOrientation = if (isLandscape) {
    PlayerChromeOrientation.Landscape
} else {
    PlayerChromeOrientation.Portrait
}

/** 展开态进度条轨道中心：横屏取 landscapeSeekBarCenterY（36dp，贴近底栏），竖屏取 seekBarCenterY（28dp）。 */
internal fun resolveExpandedSeekBarCenterY(orientation: PlayerChromeOrientation): Dp = when (orientation) {
    PlayerChromeOrientation.Landscape -> AppPlayerLayout.landscapeSeekBarCenterY
    PlayerChromeOrientation.Portrait -> AppPlayerLayout.seekBarCenterY
}

/** 呼出控件上下两段高度预算：A 顶部层与 C 底部层（竖屏计入传输组）。 */
internal data class PlayerCalloutHeights(
    val top: Dp,
    val bottom: Dp,
) {
    val total: Dp get() = top + bottom
}

/**
 * 按三段式模型估算呼出态上下层高度：
 * A 层 = A1 按钮行 48dp + 行间 8dp + A2 标题块（竖屏 48dp、横屏单行标题 24dp）；
 * C 层 = 竖屏传输组 72dp + 行间 8dp + 进度条槽位 48dp + 时间与工具行（窄宽或大字号拆行且无法合回同一行时再加 48dp 与行间 8dp）+ 可选定时行 48dp。
 */
internal fun resolvePlayerCalloutHeights(
    orientation: PlayerChromeOrientation,
    withTimerLabel: Boolean = false,
    fontScale: Float = 1f,
    layoutWidthDp: Float = 400f,
): PlayerCalloutHeights {
    val metrics = playerChromeMetrics(orientation)
    val rowHeight = AppComponentTokens.TouchTarget * fontScale.coerceAtLeast(1f)
    val titleHeight = if (orientation == PlayerChromeOrientation.Landscape) {
        AppPlayerLayout.landscapeCompactTitleHeight
    } else {
        AppComponentTokens.TouchTarget
    }
    val top = AppComponentTokens.IconButtonSize + metrics.rowGap + titleHeight
    val usableWidth = bottomBarUsableWidthDp(layoutWidthDp, metrics.horizontalPadding.value)
    val stacked = shouldStackBottomControls(fontScale = fontScale, availableWidthDp = usableWidth) &&
        !shouldInlineTimeAndTools(fontScale = fontScale, availableWidthDp = usableWidth)
    val controlsRows = rowHeight + if (stacked) metrics.bottomRowGap + rowHeight else Spacing.none
    val transportRow = if (orientation == PlayerChromeOrientation.Portrait) {
        AppPlayerLayout.primaryButtonSize + metrics.rowGap
    } else {
        Spacing.none
    }
    val bottom = transportRow + AppComponentTokens.TouchTarget + controlsRows +
        if (withTimerLabel) rowHeight else Spacing.none
    return PlayerCalloutHeights(top = top, bottom = bottom)
}

/** 顶栏呼出动画状态：操作区显隐、操作区透明度与呼出态渐变遮罩透明度。 */
internal data class PlayerTopBarTransitionState(
    val actionsVisible: Boolean = true,
    val actionsAlpha: Float = 1f,
    val scrimAlpha: Float = 1f,
)

internal val LocalPlayerTopBarTransition = compositionLocalOf { PlayerTopBarTransitionState() }

internal data class TopBarPalette(
    val foreground: Color,
    val secondaryForeground: Color,
    val actionTint: Color,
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

internal fun topBarDownFocusModifier(requester: FocusRequester?): Modifier = if (requester == null) {
    Modifier
} else {
    Modifier.focusProperties { down = requester }
}

/** 呼出态顶部线性渐变遮罩：铺满 topBarScrimHeight（144dp）并随呼出分数淡入淡出。 */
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
