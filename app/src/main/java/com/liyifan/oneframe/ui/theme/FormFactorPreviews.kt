/*
[INPUT]: 依赖 Compose foundation 布局（background、Arrangement、Box、BoxWithConstraints、Column、Row、Spacer、fillMaxHeight、fillMaxSize、fillMaxWidth、padding、widthIn、rememberScrollState、verticalScroll）、runtime（Composable、CompositionLocalProvider、remember）、ui（Alignment、Modifier、Color、LocalContext、LocalDensity、Preview、dp）；依赖 domain（AppAccentId、AppAppearance、AppThemeMode、MediaType、ScreenLayoutPolicy）、data（ImportedFolderEntity、ThumbnailStore）、ui.components（LocalThumbnailStore、MediaListRow、MediaRowStackPolicy、SectionHeader）、ui.home（FolderSummary、FolderTile）、ui.settings（SettingsOverviewPreviewContent）、ui.player（PlayerBottomControls、PlayerCenterControls）与 ui.theme（OneFrameTheme、appDesignPalette、AppLayout、AppSpacing、Spacing、MediaOverlayTokens）
[OUTPUT]: 导出 Phone/Foldable/Tablet/Desktop 四档形态的 @Preview 组合（首页文件夹网格组件、目录媒体列表行、设置概览页、播放控制层，共 16 个 @Preview）
[POS]: ui/theme 的多形态因子预览样本，与 DesignSystemPreviews.kt 同属设计系统预览层。四档宽度分别以 AppAppearance 组合浅色琥珀、深色琥珀、浅色墨绿与纯黑莓红，经 OneFrameTheme(appearance) 注入色板；首页预览明确为组件级（文件夹网格复用 ScreenLayoutPolicy.gridColumns 真实列数，不含 HomeScreen 顶栏/Hero 及一级页签导航）；设置概览经 SettingsOverviewPreviewContent(appearance) 复用真实 settingsOverviewGroups、摘要生成与搜索框；目录与播放器保持组件级样张。只组合已有组件与 token，不含业务状态，不改动真实页面；仅用于 Android Studio 与 android preview render 无设备出图，不引入截图测试依赖。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.ThumbnailStore
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.ScreenLayoutPolicy
import com.liyifan.oneframe.ui.components.LocalThumbnailStore
import com.liyifan.oneframe.ui.components.MediaListRow
import com.liyifan.oneframe.ui.components.MediaRowStackPolicy
import com.liyifan.oneframe.ui.components.SectionHeader
import com.liyifan.oneframe.ui.home.FolderSummary
import com.liyifan.oneframe.ui.home.FolderTile
import com.liyifan.oneframe.ui.player.PlayerBottomControls
import com.liyifan.oneframe.ui.player.PlayerCenterControls
import com.liyifan.oneframe.ui.settings.SettingsOverviewPreviewContent

private const val HOME_GRID_MIN_TILE_WIDTH_DP = 180f

@Composable
private fun FormFactorHomeFolderContent(appearance: AppAppearance) {
    OneFrameTheme(appearance = appearance, fontScale = 1f) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(appDesignPalette.bg),
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                    val columns = ScreenLayoutPolicy.gridColumns(
                        widthDp = maxWidth.value,
                        minTileWidthDp = HOME_GRID_MIN_TILE_WIDTH_DP,
                        fontScale = LocalDensity.current.fontScale,
                    )
                    val summaries = remember {
                        listOf(
                            FolderSummary(
                                folder = ImportedFolderEntity(
                                    id = 1L,
                                    name = "电影收藏",
                                    sourcePath = "Movies",
                                    importedAt = 1_700_000_000_000L,
                                ),
                                videoCount = 24,
                                audioCount = 0,
                                subfolderCount = 3,
                                totalSizeBytes = 12_000_000_000L,
                                coverItems = emptyList(),
                            ),
                            FolderSummary(
                                folder = ImportedFolderEntity(
                                    id = 2L,
                                    name = "音乐现场",
                                    sourcePath = "Music",
                                    importedAt = 1_700_000_100_000L,
                                ),
                                videoCount = 0,
                                audioCount = 18,
                                subfolderCount = 2,
                                totalSizeBytes = 2_400_000_000L,
                                coverItems = emptyList(),
                            ),
                            FolderSummary(
                                folder = ImportedFolderEntity(
                                    id = 3L,
                                    name = "纪录片",
                                    sourcePath = "Documentaries",
                                    importedAt = 1_700_000_200_000L,
                                ),
                                videoCount = 9,
                                audioCount = 0,
                                subfolderCount = 1,
                                totalSizeBytes = 8_600_000_000L,
                                coverItems = emptyList(),
                            ),
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(
                                start = AppSpacing.screenHorizontal,
                                end = AppSpacing.screenHorizontal,
                                top = AppSpacing.screenTop,
                                bottom = AppSpacing.screenBottom,
                            ),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.cardGap),
                    ) {
                        summaries.chunked(columns).forEach { rowItems ->
                            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.cardGap)) {
                                rowItems.forEach { summary ->
                                    FolderTile(
                                        summary = summary,
                                        wide = false,
                                        isScanning = false,
                                        rescanEnabled = false,
                                        onClick = {},
                                        onRescanRequest = {},
                                        onRenameRequest = {},
                                        onDeleteRequest = {},
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                repeat(columns - rowItems.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FormFactorDirectoryListContent(appearance: AppAppearance) {
    OneFrameTheme(appearance = appearance, fontScale = 1f) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(appDesignPalette.bg),
        ) {
            val fontScale = LocalDensity.current.fontScale
            val stackActions = MediaRowStackPolicy.shouldStackActions(
                availableWidthDp = maxWidth.value - AppSpacing.screenHorizontal.value * 2f,
                fontScale = fontScale,
            )
            val contentMaxWidthDp = ScreenLayoutPolicy.contentMaxWidthDp(maxWidth.value)
            val widthModifier = if (contentMaxWidthDp != null) {
                Modifier.widthIn(max = contentMaxWidthDp.dp).fillMaxWidth()
            } else {
                Modifier.fillMaxWidth()
            }
            val context = LocalContext.current
            val thumbnailStore = remember(context) { ThumbnailStore(context) }
            CompositionLocalProvider(LocalThumbnailStore provides thumbnailStore) {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .then(widthModifier)
                        .padding(horizontal = AppLayout.screenHorizontal, vertical = AppSpacing.blockGap),
                    verticalArrangement = Arrangement.spacedBy(Spacing.s4),
                ) {
                    SectionHeader(title = "目录列表", meta = "3 项")
                    MediaListRow(
                        title = "海边日落 4K 延时摄影",
                        uri = "content://preview/video-1",
                        mediaType = MediaType.VIDEO,
                        onClick = {},
                        durationMs = 2_700_000L,
                        progressFraction = 0.32f,
                        stackActions = stackActions,
                    )
                    MediaListRow(
                        title = "雨夜爵士现场 · 第三乐章",
                        uri = "content://preview/audio-1",
                        mediaType = MediaType.AUDIO,
                        onClick = {},
                        durationMs = 1_542_000L,
                        progressFraction = 0.64f,
                        stackActions = stackActions,
                    )
                    MediaListRow(
                        title = "山林徒步记录",
                        uri = "content://preview/video-2",
                        mediaType = MediaType.VIDEO,
                        onClick = {},
                        durationMs = 3_960_000L,
                        progressFraction = 0f,
                        stackActions = stackActions,
                    )
                }
            }
        }
    }
}

@Composable
private fun FormFactorSettingsOverviewContent(appearance: AppAppearance) {
    OneFrameTheme(appearance = appearance, fontScale = 1f) {
        SettingsOverviewPreviewContent(appearance = appearance)
    }
}

@Composable
private fun FormFactorPlayerControlsContent(appearance: AppAppearance) {
    OneFrameTheme(appearance = appearance, fontScale = 1f) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(appDesignPalette.bg),
        ) {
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
                PlayerCenterControls(
                    isPlaying = true,
                    hasPrevious = true,
                    hasNext = true,
                    stepMs = 10_000L,
                    onPrevious = {},
                    onRewind = {},
                    onTogglePlayPause = {},
                    onForward = {},
                    onNext = {},
                    controlBackground = Color.Transparent,
                    foreground = MediaOverlayTokens.OverlayTextPrimary,
                    transparentBackground = true,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = AppSpacing.sectionGap),
                )
                PlayerBottomControls(
                    displayedPositionMs = 14_000L,
                    bufferedPositionMs = 45_000L,
                    durationMs = 120_000L,
                    speed = 1.5f,
                    volumeLevel = 1.48f,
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
}

@Preview(name = "Phone Home Folder Grid Component", group = "form-factor", widthDp = 320, heightDp = 720, showBackground = true)
@Composable
fun FormFactorPhoneHome() {
    FormFactorHomeFolderContent(AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER))
}

@Preview(name = "Foldable Home Folder Grid Component", group = "form-factor", widthDp = 600, heightDp = 840, showBackground = true)
@Composable
fun FormFactorFoldableHome() {
    FormFactorHomeFolderContent(AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER))
}

@Preview(name = "Tablet Home Folder Grid Component", group = "form-factor", widthDp = 840, heightDp = 1000, showBackground = true)
@Composable
fun FormFactorTabletHome() {
    FormFactorHomeFolderContent(AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.MOSS))
}

@Preview(name = "Desktop Home Folder Grid Component", group = "form-factor", widthDp = 1280, heightDp = 800, showBackground = true)
@Composable
fun FormFactorDesktopHome() {
    FormFactorHomeFolderContent(AppAppearance(mode = AppThemeMode.BLACK, accent = AppAccentId.BERRY))
}

@Preview(name = "Phone Directory List", group = "form-factor", widthDp = 320, heightDp = 720, showBackground = true)
@Composable
fun FormFactorPhoneDirectory() {
    FormFactorDirectoryListContent(AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER))
}

@Preview(name = "Foldable Directory List", group = "form-factor", widthDp = 600, heightDp = 840, showBackground = true)
@Composable
fun FormFactorFoldableDirectory() {
    FormFactorDirectoryListContent(AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER))
}

@Preview(name = "Tablet Directory List", group = "form-factor", widthDp = 840, heightDp = 1000, showBackground = true)
@Composable
fun FormFactorTabletDirectory() {
    FormFactorDirectoryListContent(AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.MOSS))
}

@Preview(name = "Desktop Directory List", group = "form-factor", widthDp = 1280, heightDp = 800, showBackground = true)
@Composable
fun FormFactorDesktopDirectory() {
    FormFactorDirectoryListContent(AppAppearance(mode = AppThemeMode.BLACK, accent = AppAccentId.BERRY))
}

@Preview(name = "Phone Settings Overview", group = "form-factor", widthDp = 320, heightDp = 720, showBackground = true)
@Composable
fun FormFactorPhoneSettings() {
    FormFactorSettingsOverviewContent(AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER))
}

@Preview(name = "Foldable Settings Overview", group = "form-factor", widthDp = 600, heightDp = 840, showBackground = true)
@Composable
fun FormFactorFoldableSettings() {
    FormFactorSettingsOverviewContent(AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER))
}

@Preview(name = "Tablet Settings Overview", group = "form-factor", widthDp = 840, heightDp = 1000, showBackground = true)
@Composable
fun FormFactorTabletSettings() {
    FormFactorSettingsOverviewContent(AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.MOSS))
}

@Preview(name = "Desktop Settings Overview", group = "form-factor", widthDp = 1280, heightDp = 800, showBackground = true)
@Composable
fun FormFactorDesktopSettings() {
    FormFactorSettingsOverviewContent(AppAppearance(mode = AppThemeMode.BLACK, accent = AppAccentId.BERRY))
}

@Preview(name = "Phone Player Controls", group = "form-factor", widthDp = 320, heightDp = 720, showBackground = true)
@Composable
fun FormFactorPhonePlayer() {
    FormFactorPlayerControlsContent(AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER))
}

@Preview(name = "Foldable Player Controls", group = "form-factor", widthDp = 600, heightDp = 840, showBackground = true)
@Composable
fun FormFactorFoldablePlayer() {
    FormFactorPlayerControlsContent(AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER))
}

@Preview(name = "Tablet Player Controls", group = "form-factor", widthDp = 840, heightDp = 1000, showBackground = true)
@Composable
fun FormFactorTabletPlayer() {
    FormFactorPlayerControlsContent(AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.MOSS))
}

@Preview(name = "Desktop Player Controls", group = "form-factor", widthDp = 1280, heightDp = 800, showBackground = true)
@Composable
fun FormFactorDesktopPlayer() {
    FormFactorPlayerControlsContent(AppAppearance(mode = AppThemeMode.BLACK, accent = AppAccentId.BERRY))
}
