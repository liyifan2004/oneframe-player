/*
[INPUT]: 依赖 Compose runtime.Composable、data.MediaItemEntity、domain.LrcLine 与同包 AudioPlayerLayout、TabletopCenterControlsPlacement、PlayerScreenState、PlayerScreenActions、isAudioOpenDirectoryEnabled、isExternalMediaId
[OUTPUT]: 导出 internal PlayerAudioLayer
[POS]: ui/player 的音频页布局层：把编排层传入的 folderName、尺寸、折叠控制组放置与中心/底部控制插槽接到 AudioPlayerLayout，并按锁定与终态门控打开所在文件夹入口。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.runtime.Composable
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
) {
    AudioPlayerLayout(
        item = item,
        folderName = folderName,
        artworkSizeDp = artworkSizeDp,
        isLandscape = isLandscape,
        controlsShown = controlsShown,
        tabletopControlsPlacement = tabletopControlsPlacement,
        centerControls = centerControls,
        bottomControls = bottomControls,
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
