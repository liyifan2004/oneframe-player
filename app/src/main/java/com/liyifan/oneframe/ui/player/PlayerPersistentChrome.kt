/*
[INPUT]: 依赖 Compose foundation（background/layout）、runtime.Composable、ui（Alignment/Modifier）、data.MediaItemEntity、ui.components（appTopSafeInsets/rememberTelevisionOverscanHorizontal/rememberTelevisionOverscanVertical）、ui.theme（AppSpacing/MediaOverlayTokens）与同包 overlayScrimBrush、PlayerTitleHeader、PlayerScreenState
[OUTPUT]: 导出 internal PersistentChromeHost；文件内私有 PersistentTitleOverlay
[POS]: ui/player 的常驻标题层：控制层隐藏时叠加与顶栏共用的 PlayerTitleHeader（大字文件名去扩展名、小字含已导入文件夹名的完整路径，folderName 由调用方透传），无痕徽标经调用方插槽纳入标题流；常驻进度条已并入底部控制层唯一 PlayerUnifiedSeekBar，本层不再渲染进度条。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.ui.components.appTopSafeInsets
import com.liyifan.oneframe.ui.components.rememberTelevisionOverscanHorizontal
import com.liyifan.oneframe.ui.components.rememberTelevisionOverscanVertical
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens

@Composable
internal fun BoxScope.PersistentChromeHost(
    item: MediaItemEntity,
    ui: PlayerScreenState,
    incognitoBadge: @Composable () -> Unit = {},
    folderName: String? = null,
) {
    PersistentTitleOverlay(item = item, ui = ui, incognitoBadge = incognitoBadge, folderName = folderName)
}

@Composable
private fun BoxScope.PersistentTitleOverlay(
    item: MediaItemEntity,
    ui: PlayerScreenState,
    incognitoBadge: @Composable () -> Unit = {},
    folderName: String? = null,
) {
    if (ui.controlsVisible) return
    val tvOverscanHorizontal = rememberTelevisionOverscanHorizontal()
    val tvOverscanVertical = rememberTelevisionOverscanVertical()
    Box(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .background(overlayScrimBrush(MediaOverlayTokens.PersistentTitleScrimStops))
            .windowInsetsPadding(appTopSafeInsets())
            .padding(
                horizontal = AppSpacing.screenHorizontal + tvOverscanHorizontal,
                vertical = AppSpacing.inlineGap + tvOverscanVertical,
            ),
    ) {
        Column {
            PlayerTitleHeader(
                item = item,
                foreground = MediaOverlayTokens.OverlayTextPrimary,
                secondaryForeground = MediaOverlayTokens.overlayText,
                folderName = folderName,
            )
            incognitoBadge()
        }
    }
}
