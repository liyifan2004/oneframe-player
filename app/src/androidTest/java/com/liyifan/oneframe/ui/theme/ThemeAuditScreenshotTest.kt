/*
[INPUT]: 依赖 Compose UI Test（createComposeRule、onRoot、captureToImage）、Android Bitmap 与文件输出、AppSettingsRepository、ThumbnailStore、SettingsRoute、FolderGridContent、FolderUiState、HomeRoute、HomeViewModel、AudioPlayerLayout、TopBarOverlay、PlayerCenterControls、PlayerBottomControls、OneFrameTheme、data（ImportedFolderEntity、MediaItemEntity、MediaLibraryDatabase、MediaRepository、ThumbnailStore）、domain（AppAccentId、AppAppearance、AppThemeMode、MediaType、MediaCandidate、PlannedImportFolder、PlannedImportItem）、Room.inMemoryDatabaseBuilder 与 kotlinx.coroutines.runBlocking
[OUTPUT]: 导出 ThemeAuditScreenshotTest（遍历 3 已解析模式 × 3 强调色共 9 套已解析外观渲染设置页、目录网格页、首页与音频播放器布局，文件名为 mode_accent，并生成字号 6 个字号线（1.3×/1.5×/2.0× 设置页、2.0× 目录网格、2.0× 首页与播放器）JPEG 巡检截图到应用外部文件目录 theme-audit/，共 42 张）
[POS]: androidTest 的主题巡检截图生成器。配合 scripts/theme-audit.sh 拉取 9 套已解析外观四屏 + 6 张字号共 42 张巡检截图用于视觉评审与回归对照；首页巡检按当前 HomeRoute 签名传入 onOpenTab 一级页签回调。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.liyifan.oneframe.data.AppSettingsRepository
import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.MediaLibraryDatabase
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.data.ThumbnailStore
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.MediaCandidate
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.PlannedImportFolder
import com.liyifan.oneframe.domain.PlannedImportItem
import com.liyifan.oneframe.ui.components.LocalThumbnailStore
import com.liyifan.oneframe.ui.folder.FolderGridContent
import com.liyifan.oneframe.ui.folder.FolderUiState
import com.liyifan.oneframe.ui.home.HomeRoute
import com.liyifan.oneframe.ui.home.HomeViewModel
import com.liyifan.oneframe.ui.player.AudioPlayerLayout
import com.liyifan.oneframe.ui.player.PlayerBottomControls
import com.liyifan.oneframe.ui.player.PlayerCenterControls
import com.liyifan.oneframe.ui.player.TopBarOverlay
import com.liyifan.oneframe.ui.settings.LocalAppSettingsRepository
import com.liyifan.oneframe.ui.settings.SettingsRoute
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.io.FileOutputStream

class ThemeAuditScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private val appearanceMatrix: List<AppAppearance> = listOf(
        AppThemeMode.LIGHT,
        AppThemeMode.DARK,
        AppThemeMode.BLACK,
    ).flatMap { mode ->
        AppAccentId.entries.map { accent -> AppAppearance(mode = mode, accent = accent) }
    }

    private fun appearanceFileSuffix(appearance: AppAppearance): String = "${appearance.mode.storageKey}_${appearance.accent.storageKey}"

    @Test
    fun capture_settings_screen_for_all_twelve_appearances() {
        val repository = AppSettingsRepository(context)
        val thumbnailStore = ThumbnailStore(context)
        val currentAppearance = mutableStateOf(appearanceMatrix.first())
        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppSettingsRepository provides repository,
                LocalThumbnailStore provides thumbnailStore,
            ) {
                OneFrameTheme(appearance = currentAppearance.value) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        SettingsRoute(onBack = {})
                    }
                }
            }
        }
        val outputDir = File(context.getExternalFilesDir(null), "theme-audit").apply { mkdirs() }
        var captured = 0
        appearanceMatrix.forEach { appearance ->
            composeRule.runOnUiThread { currentAppearance.value = appearance }
            composeRule.waitForIdle()
            val bitmap = composeRule.onRoot().captureToImage().asAndroidBitmap()
            val file = File(outputDir, "${appearanceFileSuffix(appearance)}.jpg")
            FileOutputStream(file).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 82, stream)
            }
            assertTrue("截图写入失败：${file.absolutePath}", file.length() > 0L)
            captured += 1
        }
        assertTrue("应为全部 9 套已解析外观生成设置页巡检截图，实际 $captured", captured == appearanceMatrix.size)
    }

    @Test
    fun capture_folder_grid_for_all_twelve_appearances() {
        val thumbnailStore = ThumbnailStore(context)
        val folder = ImportedFolderEntity(
            id = 1L,
            name = "示例文件夹",
            sourcePath = "Movies/Sample",
            importedAt = 1L,
        )
        val items = listOf(
            sampleItem(1L, "晨间片段", MediaType.VIDEO, "晨间片段.mp4"),
            sampleItem(2L, "夜间配乐", MediaType.AUDIO, "夜间配乐.mp3"),
            sampleItem(3L, "胶片记录", MediaType.VIDEO, "胶片记录.mkv"),
            sampleItem(4L, "旅行声音", MediaType.AUDIO, "旅行声音.flac"),
        )
        val uiState = FolderUiState(
            isLoading = false,
            folder = folder,
            items = items,
            allItems = items,
            totalMediaCount = items.size,
            mediaInDirectoryCount = items.size,
        )
        val currentAppearance = mutableStateOf(appearanceMatrix.first())
        composeRule.setContent {
            CompositionLocalProvider(LocalThumbnailStore provides thumbnailStore) {
                OneFrameTheme(appearance = currentAppearance.value) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(appColors.background),
                    ) {
                        FolderGridContent(
                            uiState = uiState,
                            onOpenDirectory = {},
                            onItemClick = {},
                            onToggleFavorite = {},
                            onToggleSelection = {},
                            onClearFilters = {},
                            onClearSearch = {},
                            initialScroll = null,
                            onSaveScroll = { _, _, _, _ -> },
                        )
                    }
                }
            }
        }
        val outputDir = File(context.getExternalFilesDir(null), "theme-audit").apply { mkdirs() }
        var captured = 0
        appearanceMatrix.forEach { appearance ->
            composeRule.runOnUiThread { currentAppearance.value = appearance }
            composeRule.waitForIdle()
            val bitmap = composeRule.onRoot().captureToImage().asAndroidBitmap()
            val file = File(outputDir, "folder_${appearanceFileSuffix(appearance)}.jpg")
            FileOutputStream(file).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 82, stream)
            }
            assertTrue("截图写入失败：${file.absolutePath}", file.length() > 0L)
            captured += 1
        }
        assertTrue("应为全部 9 套已解析外观生成目录网格巡检截图，实际 $captured", captured == appearanceMatrix.size)
    }

    private fun sampleItem(id: Long, title: String, mediaType: MediaType, fileName: String) = MediaItemEntity(
        id = id,
        folderId = 1L,
        uri = "content://sample/$id",
        title = title,
        fileName = fileName,
        mediaType = mediaType,
        durationMs = 180_000L + id * 15_000L,
        sizeBytes = 4_000_000L + id * 1_000_000L,
        relativePath = fileName,
        parentPath = "",
        addedAt = 100L + id,
        positionMs = if (id == 1L) 60_000L else 0L,
        isFavorite = id == 2L || id == 4L,
    )

    @Test
    fun capture_home_for_all_twelve_appearances() {
        val thumbnailStore = ThumbnailStore(context)
        val database = Room.inMemoryDatabaseBuilder(context, MediaLibraryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repository = MediaRepository(
            folderDao = database.importedFolderDao(),
            mediaItemDao = database.mediaItemDao(),
            externalScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
        )
        runBlocking {
            repository.importFolders(
                listOf(
                    PlannedImportFolder(
                        sourcePath = "Movies/Sample",
                        name = "示例文件夹",
                        items = listOf(
                            sampleItem(1L, "晨间片段", MediaType.VIDEO, "晨间片段.mp4"),
                            sampleItem(2L, "夜间配乐", MediaType.AUDIO, "夜间配乐.mp3"),
                        ).mapIndexed { index, entity ->
                            PlannedImportItem(
                                candidate = MediaCandidate(
                                    uri = entity.uri,
                                    fileName = entity.fileName,
                                    title = entity.title,
                                    directoryPath = "",
                                    mediaType = entity.mediaType,
                                    durationMs = entity.durationMs,
                                    sizeBytes = entity.sizeBytes,
                                    dateModifiedMs = 0L,
                                ),
                                relativePath = entity.relativePath,
                                parentPath = entity.parentPath,
                                fileName = entity.fileName,
                            )
                        },
                    ),
                ),
            )
        }
        val viewModel = HomeViewModel(repository = repository)
        val currentAppearance = mutableStateOf(appearanceMatrix.first())
        val currentScale = mutableStateOf(1f)
        composeRule.setContent {
            CompositionLocalProvider(LocalThumbnailStore provides thumbnailStore) {
                OneFrameTheme(appearance = currentAppearance.value, fontScale = currentScale.value) {
                    HomeRoute(
                        viewModel = viewModel,
                        importResultMessage = null,
                        onImportResultMessageShown = {},
                        onImportClick = {},
                        onSearchClick = {},
                        onOpenTab = {},
                        onFolderClick = { _, _ -> },
                        onPlayItem = {},
                        onOpenNetworkMedia = {},
                    )
                }
            }
        }
        val outputDir = File(context.getExternalFilesDir(null), "theme-audit").apply { mkdirs() }
        var captured = 0
        appearanceMatrix.forEach { appearance ->
            composeRule.runOnUiThread { currentAppearance.value = appearance }
            composeRule.waitForIdle()
            val bitmap = composeRule.onRoot().captureToImage().asAndroidBitmap()
            val file = File(outputDir, "home_${appearanceFileSuffix(appearance)}.jpg")
            FileOutputStream(file).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 82, stream)
            }
            assertTrue("截图写入失败：${file.absolutePath}", file.length() > 0L)
            captured += 1
            if (appearance == appearanceMatrix.first()) {
                composeRule.runOnUiThread { currentScale.value = 2.0f }
                composeRule.waitForIdle()
                val large = composeRule.onRoot().captureToImage().asAndroidBitmap()
                val largeFile = File(outputDir, "font_2.0_home.jpg")
                FileOutputStream(largeFile).use { stream ->
                    large.compress(Bitmap.CompressFormat.JPEG, 82, stream)
                }
                assertTrue("截图写入失败：${largeFile.absolutePath}", largeFile.length() > 0L)
                composeRule.runOnUiThread { currentScale.value = 1f }
                composeRule.waitForIdle()
            }
        }
        assertTrue("应为全部 9 套已解析外观生成首页巡检截图，实际 $captured", captured == appearanceMatrix.size)
    }

    @Test
    fun capture_player_audio_layout_for_all_twelve_appearances() {
        val thumbnailStore = ThumbnailStore(context)
        val item = sampleItem(2L, "夜间配乐", MediaType.AUDIO, "夜间配乐.mp3").copy(
            positionMs = 82_000L,
            durationMs = 210_000L,
        )
        val currentAppearance = mutableStateOf(appearanceMatrix.first())
        val currentScale = mutableStateOf(1f)
        composeRule.setContent {
            CompositionLocalProvider(LocalThumbnailStore provides thumbnailStore) {
                OneFrameTheme(appearance = currentAppearance.value, fontScale = currentScale.value) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(appColors.background),
                    ) {
                        AudioPlayerLayout(
                            item = item,
                            artworkSizeDp = 196,
                            isLandscape = false,
                            controlsShown = true,
                            centerControls = { _ ->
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
                                    controlBackground = appColors.surfaceElevated,
                                    foreground = appColors.textPrimary,
                                )
                            },
                            bottomControls = {
                                PlayerBottomControls(
                                    displayedPositionMs = 82_000L,
                                    bufferedPositionMs = 140_000L,
                                    durationMs = 210_000L,
                                    speed = 1.0f,
                                    volumeLevel = 1.0f,
                                    timerLabel = null,
                                    isScrubbing = false,
                                    onScrubStart = {},
                                    onScrub = {},
                                    onScrubEnd = {},
                                    onSpeedClick = {},
                                    onVolumeClick = {},
                                    onTimerClick = {},
                                    onLockClick = {},
                                    darkOverlay = false,
                                )
                            },
                        )
                        Box(modifier = Modifier.align(Alignment.TopCenter)) {
                            TopBarOverlay(
                                item = item,
                                withScrim = false,
                                showTitle = true,
                                onBack = {},
                            )
                        }
                    }
                }
            }
        }
        val outputDir = File(context.getExternalFilesDir(null), "theme-audit").apply { mkdirs() }
        var captured = 0
        appearanceMatrix.forEach { appearance ->
            composeRule.runOnUiThread { currentAppearance.value = appearance }
            composeRule.waitForIdle()
            val bitmap = composeRule.onRoot().captureToImage().asAndroidBitmap()
            val file = File(outputDir, "player_${appearanceFileSuffix(appearance)}.jpg")
            FileOutputStream(file).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 82, stream)
            }
            assertTrue("截图写入失败：${file.absolutePath}", file.length() > 0L)
            captured += 1
            if (appearance == appearanceMatrix.first()) {
                composeRule.runOnUiThread { currentScale.value = 2.0f }
                composeRule.waitForIdle()
                val large = composeRule.onRoot().captureToImage().asAndroidBitmap()
                val largeFile = File(outputDir, "font_2.0_player.jpg")
                FileOutputStream(largeFile).use { stream ->
                    large.compress(Bitmap.CompressFormat.JPEG, 82, stream)
                }
                assertTrue("截图写入失败：${largeFile.absolutePath}", largeFile.length() > 0L)
                composeRule.runOnUiThread { currentScale.value = 1f }
                composeRule.waitForIdle()
            }
        }
        assertTrue("应为全部 9 套已解析外观生成播放器巡检截图，实际 $captured", captured == appearanceMatrix.size)
    }

    @Test
    fun capture_settings_at_font_scale_variants() {
        val repository = AppSettingsRepository(context)
        val thumbnailStore = ThumbnailStore(context)
        val currentScale = mutableStateOf(1.3f)
        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppSettingsRepository provides repository,
                LocalThumbnailStore provides thumbnailStore,
            ) {
                OneFrameTheme(appearance = appearanceMatrix.first(), fontScale = currentScale.value) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        SettingsRoute(onBack = {})
                    }
                }
            }
        }
        val outputDir = File(context.getExternalFilesDir(null), "theme-audit").apply { mkdirs() }
        listOf("1.3" to 1.3f, "1.5" to 1.5f, "2.0" to 2.0f).forEach { (label, scale) ->
            composeRule.runOnUiThread { currentScale.value = scale }
            composeRule.waitForIdle()
            val bitmap = composeRule.onRoot().captureToImage().asAndroidBitmap()
            val file = File(outputDir, "font_${label}_settings.jpg")
            FileOutputStream(file).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 82, stream)
            }
            assertTrue("截图写入失败：${file.absolutePath}", file.length() > 0L)
        }
    }

    @Test
    fun capture_folder_at_max_font_scale() {
        val thumbnailStore = ThumbnailStore(context)
        val folder = ImportedFolderEntity(
            id = 1L,
            name = "示例文件夹",
            sourcePath = "Movies/Sample",
            importedAt = 1L,
        )
        val items = listOf(
            sampleItem(1L, "晨间片段", MediaType.VIDEO, "晨间片段.mp4"),
            sampleItem(2L, "夜间配乐", MediaType.AUDIO, "夜间配乐.mp3"),
            sampleItem(3L, "胶片记录", MediaType.VIDEO, "胶片记录.mkv"),
            sampleItem(4L, "旅行声音", MediaType.AUDIO, "旅行声音.flac"),
        )
        val uiState = FolderUiState(
            isLoading = false,
            folder = folder,
            items = items,
            allItems = items,
            totalMediaCount = items.size,
            mediaInDirectoryCount = items.size,
        )
        composeRule.setContent {
            CompositionLocalProvider(LocalThumbnailStore provides thumbnailStore) {
                OneFrameTheme(appearance = appearanceMatrix.first(), fontScale = 2.0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(appColors.background),
                    ) {
                        FolderGridContent(
                            uiState = uiState,
                            onOpenDirectory = {},
                            onItemClick = {},
                            onToggleFavorite = {},
                            onToggleSelection = {},
                            onClearFilters = {},
                            onClearSearch = {},
                            initialScroll = null,
                            onSaveScroll = { _, _, _, _ -> },
                        )
                    }
                }
            }
        }
        val outputDir = File(context.getExternalFilesDir(null), "theme-audit").apply { mkdirs() }
        composeRule.waitForIdle()
        val bitmap = composeRule.onRoot().captureToImage().asAndroidBitmap()
        val file = File(outputDir, "font_2.0_folder.jpg")
        FileOutputStream(file).use { stream ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 82, stream)
        }
        assertTrue("截图写入失败：${file.absolutePath}", file.length() > 0L)
    }
}
