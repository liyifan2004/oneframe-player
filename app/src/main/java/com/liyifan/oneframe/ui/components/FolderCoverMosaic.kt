/*
[INPUT]: 依赖 Compose foundation 布局（Column、Row）与 RectangleShape；依赖 ui.theme 的 AppIconSize、AppIcons；依赖 domain 的 FolderCover、MediaType；依赖同包 FolderCoverLayout、folderCoverLayoutFor、MediaPlaceholderCover、MediaThumbnail
[OUTPUT]: 导出 FolderCoverMosaic 组件（generatedIconSize 默认 AppIconSize.empty 32dp，全部缩略图与拼图格关闭描边）
[POS]: ui/components 的文件夹封面。首页文件夹卡与目录页子文件夹卡共用：有视频时用内容缩略图（三个及以上拼 2x2，少数用首张），没有视频时用按名称与当前主题强调色派生的同色系生成封面；所有媒体缩略图统一 showBorder=false，组件本身不叠加任何外框，避免双描边
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
*/

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.domain.FolderCover
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons

private const val MOSAIC_COLUMNS: Int = 2

/** 文件夹封面：内容缩略图或生成封面，铺满调用方给定的区域。 */
@Composable
fun FolderCoverMosaic(
    covers: List<FolderCover>,
    seed: String,
    modifier: Modifier = Modifier,
    generatedIconSize: Dp = AppIconSize.empty,
) {
    when (folderCoverLayoutFor(covers)) {
        FolderCoverLayout.GENERATED -> MediaPlaceholderCover(
            seed = seed,
            icon = if (covers.isEmpty()) AppIcons.FolderOpen else AppIcons.MusicNote,
            modifier = modifier,
            iconSize = generatedIconSize,
        )
        FolderCoverLayout.SINGLE_VIDEO -> {
            val cover = covers.firstOrNull { it.isVideo } ?: return
            MediaThumbnail(
                uri = cover.uri,
                mediaType = MediaType.VIDEO,
                modifier = modifier,
                shape = RectangleShape,
                iconSize = AppIconSize.empty,
                showBorder = false,
            )
        }
        FolderCoverLayout.MOSAIC -> {
            val rows = covers.take(MOSAIC_COLUMNS * MOSAIC_COLUMNS).chunked(MOSAIC_COLUMNS)
            Column(modifier = modifier) {
                rows.forEach { rowCovers ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) {
                        rowCovers.forEach { cover ->
                            MediaThumbnail(
                                uri = cover.uri,
                                mediaType = if (cover.isVideo) MediaType.VIDEO else MediaType.AUDIO,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                                shape = RectangleShape,
                                iconSize = AppIconSize.nav,
                                showBorder = false,
                            )
                        }
                        repeat(MOSAIC_COLUMNS - rowCovers.size) {
                            MediaPlaceholderCover(
                                seed = seed,
                                icon = AppIcons.FolderOpen,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                                iconSize = AppIconSize.nav,
                            )
                        }
                    }
                }
            }
        }
    }
}
