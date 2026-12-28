/*
[INPUT]: 依赖 Compose foundation.layout（WindowInsets、statusBarsIgnoringVisibility、navigationBarsIgnoringVisibility、displayCutout、safeDrawing、ime、only、exclude、union、WindowInsetsSides）、runtime（Composable、staticCompositionLocalOf）、Material3（MaterialTheme、TopAppBarDefaults）、ui.platform.LocalDensity、ui.unit.Dp、同包 AppTopBarMetrics.computeAppTopBarExpandedHeight 与同包 InputDeviceFocus（rememberTelevisionDevice、TelevisionOverscanHorizontal/Vertical）、ui.theme.Spacing
[OUTPUT]: 导出 appTopSafeInsets() 顶部与横向安全区组合函数（在未被 AppNavHost 过扫描容器消费的独立窗口补齐 TV 过扫描顶部与横向安全区）、appSheetWindowInsets() 底部 safeDrawing 排除 IME 后叠加 TV 过扫描横向/纵向安全区（供独立窗口 ModalBottomSheet contentWindowInsets 使用）、内部 LocalAppOverscanInsetsConsumed 与 appTopBarHeight(hasSubtitle: Boolean = false) 顶栏内容高度偏移（与 AppTopBar 的 expandedHeight 经 computeAppTopBarExpandedHeight 同源计算，普通字号始终 TopAppBarExpandedHeight；大字号无副标题只预留两行标题，hasSubtitle=true 时才预留两行副标题）
[POS]: ui/components 的安全区唯一来源。AppTopBar 与播放器顶栏/提示条使用 appTopSafeInsets 避让状态栏、横向系统栏与挖孔；AppNavHost 以 LocalAppOverscanInsetsConsumed = true 包裹已由页面容器或播放器内部提供过扫描边距的页面，避免顶栏重复叠加；独立窗口（弹层、全局横幅）读取 TV 过扫描 token（Spacing.s32 横向 / Spacing.s24 纵向）补齐安全边距。全局更新横幅用 appTopBarHeight(hasSubtitle = false) 计算顶栏下方偏移避免遮挡返回/搜索/导入（默认匹配大多数无副标题路由，带副标题页面可传 true）；首页网络媒体弹层、目录标签弹层与播放器弹层使用 appSheetWindowInsets，保持仅底部 safeDrawing 语义并叠加 TV 过扫描横向/纵向安全边距，顶部状态栏空白带与横屏横向偏移仍不回归；ModalBottomSheet 会把 contentWindowInsets 以 windowInsetsPadding 应用到内容且不消费，调用方内容内部仍以 imePadding 避让键盘，故 appSheetWindowInsets 排除 WindowInsets.ime，键盘弹出时底部仅由内容层 imePadding 避让一次，避免与 contentWindowInsets 双倍顶起，键盘收起时仍由导航栏与显示开孔底部安全区兜底。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.ui.theme.Spacing

/** AppNavHost 标记当前组合已由页面容器或播放器内部提供 TV 过扫描安全边距，appTopSafeInsets 据此避免重复叠加。 */
internal val LocalAppOverscanInsetsConsumed = staticCompositionLocalOf { false }

@Composable
private fun televisionOverscanTopInsets(): WindowInsets {
    if (!rememberTelevisionDevice()) return WindowInsets(0, 0, 0, 0)
    return WindowInsets(
        left = TelevisionOverscanHorizontal,
        top = TelevisionOverscanVertical,
        right = TelevisionOverscanHorizontal,
        bottom = Spacing.none,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun appTopSafeInsets(): WindowInsets {
    val base = WindowInsets.statusBarsIgnoringVisibility
        .union(WindowInsets.navigationBarsIgnoringVisibility)
        .union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
    return if (LocalAppOverscanInsetsConsumed.current) {
        base
    } else {
        base.union(televisionOverscanTopInsets())
    }
}

/**
 * 底部弹层 contentWindowInsets：仅底部 safeDrawing（导航栏与显示开孔）并排除 IME，再叠加 TV 过扫描。
 * ModalBottomSheet 会以 windowInsetsPadding 应用本 insets 且不消费，弹层内容内部以 imePadding 避让键盘；
 * 若此处包含 IME，键盘弹出时内容会被 contentWindowInsets 与 imePadding 双倍顶起。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun appSheetWindowInsets(): WindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
    .exclude(WindowInsets.ime)
    .union(televisionOverscanWindowInsets())

@Composable
private fun televisionOverscanWindowInsets(): WindowInsets {
    if (!rememberTelevisionDevice()) return WindowInsets(0, 0, 0, 0)
    return WindowInsets(
        left = TelevisionOverscanHorizontal,
        top = TelevisionOverscanVertical,
        right = TelevisionOverscanHorizontal,
        bottom = TelevisionOverscanVertical,
    )
}

/**
 * 全局横幅在顶栏下方定位所需的顶栏内容高度（不含状态栏安全区，由 appTopSafeInsets 另行避让）。
 * 与 AppTopBar 的 expandedHeight 共用 computeAppTopBarExpandedHeight：普通字号取 TopAppBarExpandedHeight；
 * 大字号按标题两行加垂直内边距计算，仅在 [hasSubtitle] 为 true 时再预留两行副标题行高。
 * 多数路由顶栏无副标题，默认 [hasSubtitle] = false 避免横幅与顶栏之间出现大块空白。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun appTopBarHeight(hasSubtitle: Boolean = false): Dp {
    val density = LocalDensity.current
    val titleLineHeight = with(density) {
        MaterialTheme.typography.titleLarge.lineHeight.toDp()
    }
    val subtitleLineHeight = with(density) {
        MaterialTheme.typography.bodySmall.lineHeight.toDp()
    }
    return computeAppTopBarExpandedHeight(
        fontScale = density.fontScale,
        hasSubtitle = hasSubtitle,
        titleLineHeight = titleLineHeight,
        subtitleLineHeight = subtitleLineHeight,
        minHeight = TopAppBarDefaults.TopAppBarExpandedHeight,
    )
}
