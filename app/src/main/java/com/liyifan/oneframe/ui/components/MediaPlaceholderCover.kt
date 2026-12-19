/*
[INPUT]: 依赖 Compose foundation（Canvas、Box、size）、Material3 Icon、ui.theme 的 AppIconSize、MediaOverlayTokens、PlaceholderCoverTokens
[OUTPUT]: 导出 MediaPlaceholderCover 组件（iconSize 默认 AppIconSize.nav 24dp）与 placeholderCoverColors 纯函数
[POS]: ui/components 的无缩略图封面。为没有可用画面的视频、音频与文件夹绘制按名称派生的暖调双色封面（不得出现冷蓝），替代纯色占位块；MediaThumbnail 在加载失败无画面时以其为底，FolderCoverMosaic 在文件夹无视频时直接使用
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
*/

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.PlaceholderCoverTokens

private const val BAND_START_AT_START_EDGE: Float = 0.62f
private const val BAND_START_AT_END_EDGE: Float = 0.36f

/** 按名称派生封面配色：同一名称始终得到同一组颜色。 */
internal fun placeholderCoverColors(seed: String): Pair<Color, Color> {
    val palettes = PlaceholderCoverTokens.palettes
    return palettes[(seed.hashCode() and Int.MAX_VALUE) % palettes.size]
}

/** 生成封面：底色加一道斜切的第二色，居中一个白色图标。 */
@Composable
fun MediaPlaceholderCover(
    seed: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    iconSize: Dp = AppIconSize.nav,
    showIcon: Boolean = true,
) {
    val (base, second) = placeholderCoverColors(seed)
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.matchParentSize()) {
            drawRect(base)
            val band = Path().apply {
                moveTo(0f, size.height * BAND_START_AT_START_EDGE)
                lineTo(size.width, size.height * BAND_START_AT_END_EDGE)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(band, second)
        }
        if (showIcon) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MediaOverlayTokens.OverlayTextPrimary,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}
