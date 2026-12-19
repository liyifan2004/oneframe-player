/*
[INPUT]: 依赖 domain.FontScaleOption 与 ui.theme（Spacing、AppSpacing、AppComponentTokens）；依赖 Compose ui.unit.Dp；不依赖 Material3 与运行时
[OUTPUT]: 导出 shouldWrapAppTopBarText、computeAppTopBarExpandedHeight 与顶栏行数/内边距/最小高度常量（APP_TOP_BAR_MAX_TITLE_LINES、APP_TOP_BAR_MAX_SUBTITLE_LINES、APP_TOP_BAR_VERTICAL_TEXT_PADDING、APP_TOP_BAR_MIN_HEIGHT 56dp）
[POS]: ui/components 的顶栏高度与换行阈值纯规则唯一来源。AppTopBar 计算 expandedHeight 时调用，按 hasSubtitle 区分是否预留两行副标题；普通字号取 56dp 最小高度，大字号按标题两行与可选副标题两行行高加垂直内边距计算。无 Compose 运行时与 Android 依赖，可被纯 JVM 单测直接覆盖。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.domain.FontScaleOption
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.Spacing

internal const val APP_TOP_BAR_MAX_TITLE_LINES = 2
internal const val APP_TOP_BAR_MAX_SUBTITLE_LINES = 2

internal val APP_TOP_BAR_VERTICAL_TEXT_PADDING: Dp = Spacing.s16

/** 顶栏最小高度：宽高 48dp 触控基线加 8dp 控件间距 = 56dp。 */
internal val APP_TOP_BAR_MIN_HEIGHT: Dp = AppComponentTokens.TouchTarget + AppSpacing.controlGap

/** 应用最大档字体倍率（FontScaleOption.XLARGE.scale = 1.3×）及以上触发顶栏标题/副标题两行换行。 */
internal fun shouldWrapAppTopBarText(fontScale: Float): Boolean = fontScale >= FontScaleOption.XLARGE.scale

/**
 * 顶栏 expandedHeight 纯计算：普通字号直接返回 [minHeight]；大字号下按标题两行与
 * [hasSubtitle] 决定的两行副标题行高加垂直文字内边距计算，并不低于 [minHeight]。
 */
internal fun computeAppTopBarExpandedHeight(
    fontScale: Float,
    hasSubtitle: Boolean,
    titleLineHeight: Dp,
    subtitleLineHeight: Dp,
    minHeight: Dp,
): Dp {
    if (!shouldWrapAppTopBarText(fontScale)) return minHeight
    val titleHeight = titleLineHeight * APP_TOP_BAR_MAX_TITLE_LINES
    val subtitleHeight = if (hasSubtitle) {
        subtitleLineHeight * APP_TOP_BAR_MAX_SUBTITLE_LINES
    } else {
        subtitleLineHeight * 0
    }
    return (titleHeight + subtitleHeight + APP_TOP_BAR_VERTICAL_TEXT_PADDING)
        .coerceAtLeast(minHeight)
}
