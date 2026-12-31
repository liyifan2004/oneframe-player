/*
[INPUT]: 依赖 Compose runtime.Composable、foundation.layout（Box、fillMaxWidth）、ui.Modifier、ui.layout.onSizeChanged、data.MediaItemEntity、domain.LrcLine 与同包 AudioPlayerLayout、BottomControlsHeightHolder、TabletopCenterControlsPlacement、PlayerScreenState、PlayerScreenActions、isAudioOpenDirectoryEnabled、isExternalMediaId
[OUTPUT]: 导出 internal PlayerAudioLayer
[POS]: ui/player 的音频页布局层：把编排层传入的 folderName、尺寸、折叠控制组放置与中心/底部控制插槽接到 AudioPlayerLayout，并把底栏内容实测高度回写到共享 BottomControlsHeightHolder 供手势撤销入口定位；按锁定与终态门控打开所在文件夹入口。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.LrcLine

@Composable
internal fun PlayerAudioLayer(
    item: MediaItemEntity,
    folderName: String?,
    ui: PlayerScreenState,
    actions: PlayerScreenActions,
    artworkSizeDp: Int,
    isLandscape: Boolean,
    controlsShown: Boolean,
    tabletopControlsPlacement: (Float) -> TabletopCenterControlsPlacement,
    terminalOverlayActive: Boolean,
    lyricsLines: List<LrcLine>,
    centerControls: @Composable (primaryOnly: Boolean) -> Unit,
    bottomControls: @Composable () -> Unit,
    bottomControlsHeight: BottomControlsHeightHolder,
) {
    AudioPlayerLayout(
        item = item,
        folderName = folderName,
        artworkSizeDp = artworkSizeDp,
        isLandscape = isLandscape,
        controlsShown = controlsShown,
        tabletopControlsPlacement = tabletopControlsPlacement,
        centerControls = centerControls,
        bottomControls = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { size -> bottomControlsHeight.heightPx = size.height },
            ) {
                bottomControls()
            }
        },
        lyricsLines = lyricsLines,
        lyricsPositionProvider = { ui.displayedPositionMs() },
        onOpenDirectory = if (
            isAudioOpenDirectoryEnabled(
                isExternalMedia = isExternalMediaId(item.id),
                isControlsLocked = ui.isControlsLocked,
                terminalOverlayActive = terminalOverlayActive,
            )
        ) {
            { actions.onOpenDirectory(item.folderId, item.parentPath) }
        } else {
            null
        },
    )
}
