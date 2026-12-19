/*
[INPUT]: 依赖 domain.ScreenLayoutPolicy（THEME_GRID_LARGE_FONT_SCALE、GRID_HORIZONTAL_PADDING_DP、GRID_SPACING_DP、gridColumns）与 ui.components.MediaRowStackPolicy.largeFontScaleThreshold；仅使用 Kotlin 标准库 floor，不依赖 Compose 运行时
[OUTPUT]: 导出 internal folderGridColumns(widthDp, fontScale, televisionDevice) 与 shouldWrapSubfolderMetaText(fontScale)，以及常量 FOLDER_GRID_MIN_TILE_WIDTH_DP、FOLDER_GRID_TV_MIN_TILE_WIDTH_DP、FOLDER_GRID_CARD_ASPECT_RATIO（网格文件夹封面与媒体缩略图统一 16:10）
[POS]: ui/folder 的网格列数、卡片比例与子文件夹计数换行纯规则。FolderContent 用它按可用宽度与大字号降列，FolderMediaItems 与 FolderMediaGridTile 共用 FOLDER_GRID_CARD_ASPECT_RATIO 决定卡片媒体区域比例，FolderMediaItems 用它决定计数文本是否允许两行并预留同行等高高度；供 FolderGridTileHeightTest 直接单测。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import com.liyifan.oneframe.domain.ScreenLayoutPolicy
import com.liyifan.oneframe.ui.components.MediaRowStackPolicy
import kotlin.math.floor

internal const val FOLDER_GRID_MIN_TILE_WIDTH_DP: Float = 180f
internal const val FOLDER_GRID_TV_MIN_TILE_WIDTH_DP: Float = 280f

/** 网格卡片媒体区域统一比例（16:10）：文件夹封面与媒体缩略图共用，保证相邻卡片等高。 */
internal const val FOLDER_GRID_CARD_ASPECT_RATIO: Float = 16f / 10f

/**
 * 目录网格列数：普通字号沿用 ScreenLayoutPolicy.gridColumns 保底 2 列；
 * 字体倍率 ≥ THEME_GRID_LARGE_FONT_SCALE 时按倍率放大最小瓦片宽度并允许降为 1 列，窄屏大字号完整可读。
 */
internal fun folderGridColumns(
    widthDp: Float,
    fontScale: Float,
    televisionDevice: Boolean = false,
): Int {
    val baseMinTileWidth = if (televisionDevice) {
        FOLDER_GRID_TV_MIN_TILE_WIDTH_DP
    } else {
        FOLDER_GRID_MIN_TILE_WIDTH_DP
    }
    if (fontScale < ScreenLayoutPolicy.THEME_GRID_LARGE_FONT_SCALE) {
        return ScreenLayoutPolicy.gridColumns(widthDp, baseMinTileWidth)
    }
    val scaledMinTileWidth = baseMinTileWidth * fontScale
    val availableWidthDp = widthDp - ScreenLayoutPolicy.GRID_HORIZONTAL_PADDING_DP
    if (availableWidthDp <= 0f) return 1
    val columns = floor(
        (availableWidthDp + ScreenLayoutPolicy.GRID_SPACING_DP) /
            (scaledMinTileWidth + ScreenLayoutPolicy.GRID_SPACING_DP),
    ).toInt()
    return columns.coerceAtLeast(1)
}

/** 大字号（≥1.3×）下子文件夹计数允许两行完整显示，避免 2.0× 时单行截断。 */
internal fun shouldWrapSubfolderMetaText(fontScale: Float): Boolean = fontScale >= MediaRowStackPolicy.largeFontScaleThreshold
