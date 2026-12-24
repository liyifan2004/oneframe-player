/*
[INPUT]: 依赖 Compose foundation（background、Box、fillMaxSize、matchParentSize、padding、safeDrawing 由页内组件消费）、runtime.Composable、ui（Alignment、Modifier、Color、tooling.preview.Preview）、ui.res.stringResource 与 R.string.player_* 资源；依赖 domain（AppAppearance、AppThemeMode、MediaType）、data.MediaItemEntity、同包 PlayerLoadingContent、PlayerErrorContent、TopBarOverlay、PlayerCenterControls、PlayerBottomControls 与 ui.theme（OneFrameTheme、AppSpacing、AppTransparent、MediaOverlayTokens）
[OUTPUT]: 导出 Player 页面级代表态 @Preview 组合（加载、可重试错误、大字号错误、视频播放控制层正常态共 4 个）
[POS]: ui/player 的页面级预览样本。直接复用真实加载页 PlayerLoadingContent、错误页 PlayerErrorContent 与播放页顶栏/中心控制/底栏组件，经 OneFrameTheme(appearance) 组合设计 token，不持有播放引擎或 ViewModel 状态，供 Android Studio 与预览渲染无设备出图。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTransparent
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.OneFrameTheme

private fun previewPlayerItem(): MediaItemEntity = MediaItemEntity(
    id = 1L,
    folderId = 1L,
    uri = "content://media/external/file/1",
    title = "深潜第一集",
    fileName = "深潜第一集.mp4",
    mediaType = MediaType.VIDEO,
    durationMs = 2_700_000L,
    sizeBytes = 64_000_000L,
    relativePath = "第 1 季",
    parentPath = "第 1 季",
    addedAt = 1_700_000_000_000L,
    positionMs = 754_000L,
    lastPlayedAt = 1_700_000_500_000L,
    isFavorite = false,
    isHidden = false,
)

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun PlayerLoadingPreview() {
    OneFrameTheme(appearance = AppAppearance()) {
        PlayerLoadingContent()
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun PlayerErrorRetryPreview() {
    OneFrameTheme(appearance = AppAppearance()) {
        PlayerErrorContent(
            message = stringResource(R.string.player_error_media_not_found),
            onBack = {},
            onRetry = {},
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720, fontScale = 1.4f)
@Composable
private fun PlayerErrorLargeTextPreview() {
    OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.DARK), fontScale = 1.4f) {
        PlayerErrorContent(
            message = stringResource(R.string.player_error_external_missing),
            onBack = {},
            onReenterExternalUrl = {},
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun PlayerVideoControlsPreview() {
    OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.DARK)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MediaOverlayTokens.SubtitlePreviewBackground),
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(MediaOverlayTokens.scrimSoft),
            )
            Box(modifier = Modifier.align(Alignment.TopCenter)) {
                TopBarOverlay(
                    item = previewPlayerItem(),
                    onBack = {},
                    withScrim = true,
                    showTitle = true,
                    showPipButton = true,
                    showFullscreenButton = true,
                    showSettingsButton = true,
                    isLandscape = false,
                )
            }
            PlayerCenterControls(
                isPlaying = true,
                hasPrevious = true,
                hasNext = true,
                rewindStepMs = 5_000L,
                forwardStepMs = 10_000L,
                onPrevious = {},
                onRewind = {},
                onTogglePlayPause = {},
                onForward = {},
                onNext = {},
                controlBackground = AppTransparent,
                foreground = MediaOverlayTokens.OverlayTextPrimary,
                transparentBackground = true,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = AppSpacing.sectionGap),
            )
            PlayerBottomControls(
                displayedPositionMs = 754_000L,
                bufferedPositionMs = 1_200_000L,
                durationMs = 2_700_000L,
                speed = 1.0f,
                volumeLevel = 1.0f,
                timerLabel = "15:00",
                isScrubbing = false,
                onScrubStart = {},
                onScrub = {},
                onScrubEnd = {},
                onSpeedClick = {},
                onVolumeClick = {},
                onTimerClick = {},
                darkOverlay = true,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}
