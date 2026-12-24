/*
[INPUT]: 依赖 Compose UI Test（createComposeRule、onRoot、onNodeWithText、assertExists）、Robolectric（AndroidJUnit4、@Config、@GraphicsMode、ApplicationProvider）、Roborazzi（captureRoboImage、RoborazziOptions）、Room.inMemoryDatabaseBuilder、java.time（LocalDate、ZoneId）、kotlinx-coroutines-test.UnconfinedTestDispatcher、OneFrameTheme、AppAppearance、AppThemeMode、AppAccentId、data（MediaLibraryDatabase、MediaRepository、ImportedFolderEntity、MediaTagCrossRef、TagEntity、AppSettingsRepository）、data.undo.UndoRepository、domain（MediaCandidate、MediaType、ImportFolderTreeNode）、testing（DebugVariantComposeUiRule、FakeImportedFolderDao、FakeMediaItemDao、FakeTagDao、cancelAndJoinScope、cancelViewModelScopeAndJoin、makeMediaItem）、ui（RootTab、RootTabShell、HistoryRoute、HistoryViewModel、AndroidHistoryTextResources、FavoritesRoute、FavoritesViewModel、AndroidFavoritesTextResources、HiddenMediaScreen、TagsRoute、TagsViewModel、ImportContent、ImportUiState、AboutRoute、LocalAppSettingsRepository、LocalUpdateManager）、update（UpdateManager、UpdateDownloader、CountingReleaseSource、FakeHttpTransport）与 appDesignPalette
[OUTPUT]: 导出 PageBaselineScreenshotTest（直播历史页、收藏页、隐藏媒体页、标签管理页、导入页与关于页各浅色/深色 w400dp 共 12 张 golden PNG 到 app/src/test/screenshots）
[POS]: test/ui/screenshots 的 B5 页面基线扩面 Roborazzi 截图回归测试。直接渲染真实页面组合（历史页与收藏页套真实 RootTabShell 一级页签骨架，导入页与隐藏媒体页直接注入状态，标签页与关于页走真实 Route 与 ViewModel/更新管理器），仅在 recordRoborazzi/verifyRoborazzi/compareRoborazzi 任务下执行，普通 testDebugUnitTest 经前置假设跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.screenshots

import android.app.Application
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.liyifan.oneframe.data.AppSettingsRepository
import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.MediaLibraryDatabase
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.data.MediaTagCrossRef
import com.liyifan.oneframe.data.TagEntity
import com.liyifan.oneframe.data.undo.UndoRepository
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.ImportFolderTreeNode
import com.liyifan.oneframe.domain.MediaCandidate
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.testing.FakeImportedFolderDao
import com.liyifan.oneframe.testing.FakeMediaItemDao
import com.liyifan.oneframe.testing.FakeTagDao
import com.liyifan.oneframe.testing.cancelAndJoinScope
import com.liyifan.oneframe.testing.cancelViewModelScopeAndJoin
import com.liyifan.oneframe.testing.makeMediaItem
import com.liyifan.oneframe.ui.about.AboutRoute
import com.liyifan.oneframe.ui.components.LocalThumbnailStore
import com.liyifan.oneframe.ui.favorites.AndroidFavoritesTextResources
import com.liyifan.oneframe.ui.favorites.FavoritesRoute
import com.liyifan.oneframe.ui.favorites.FavoritesViewModel
import com.liyifan.oneframe.ui.hidden.HiddenMediaScreen
import com.liyifan.oneframe.ui.history.AndroidHistoryTextResources
import com.liyifan.oneframe.ui.history.HistoryRoute
import com.liyifan.oneframe.ui.history.HistoryViewModel
import com.liyifan.oneframe.ui.importflow.ImportContent
import com.liyifan.oneframe.ui.importflow.ImportUiState
import com.liyifan.oneframe.ui.navigation.RootTab
import com.liyifan.oneframe.ui.navigation.RootTabShell
import com.liyifan.oneframe.ui.settings.LocalAppSettingsRepository
import com.liyifan.oneframe.ui.tags.TagsRoute
import com.liyifan.oneframe.ui.tags.TagsViewModel
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.update.LocalUpdateManager
import com.liyifan.oneframe.update.CountingReleaseSource
import com.liyifan.oneframe.update.FakeHttpTransport
import com.liyifan.oneframe.update.UpdateDownloader
import com.liyifan.oneframe.update.UpdateManager
import com.liyifan.oneframe.update.UpdateUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class PageBaselineScreenshotTest {
    private val composeRule = createComposeRule()

    private val roborazziTaskGate = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val enabled = ROBORAZZI_TASK_PROPERTIES.any { property ->
                    System.getProperty(property) == "true"
                }
                assumeTrue(
                    "B5 页面基线 golden 截图仅在 Roborazzi record/verify/compare 任务下执行",
                    enabled,
                )
                base.evaluate()
            }
        }
    }

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule)
        .around(roborazziTaskGate)
        .around(composeRule)

    private val roborazziOptions = RoborazziOptions(
        compareOptions = RoborazziOptions.CompareOptions(
            imageComparator = SimpleImageComparator(maxDistance = 0.02F),
            changeThreshold = 0.0001F,
        ),
    )

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val lightAppearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)
    private val darkAppearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER)

    private var externalScope: CoroutineScope? = null
    private var historyViewModel: HistoryViewModel? = null
    private var favoritesViewModel: FavoritesViewModel? = null
    private var database: MediaLibraryDatabase? = null
    private var manager: UpdateManager? = null

    @After
    fun tearDown() {
        historyViewModel?.let { viewModel -> kotlinx.coroutines.runBlocking { viewModel.cancelViewModelScopeAndJoin() } }
        historyViewModel = null
        favoritesViewModel?.let { viewModel -> kotlinx.coroutines.runBlocking { viewModel.cancelViewModelScopeAndJoin() } }
        favoritesViewModel = null
        externalScope?.let { scope -> kotlinx.coroutines.runBlocking { scope.cancelAndJoinScope() } }
        externalScope = null
        database?.close()
        database = null
        manager?.release()
        manager = null
    }

    private fun capturePair(
        fileNamePrefix: String,
        switchToDark: () -> Unit,
    ) {
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            filePath = "${fileNamePrefix}_light_w400dp.png",
            roborazziOptions = roborazziOptions,
        )
        composeRule.runOnUiThread { switchToDark() }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            filePath = "${fileNamePrefix}_dark_w400dp.png",
            roborazziOptions = roborazziOptions,
        )
    }

    private fun sampleTagsDao(): FakeTagDao = FakeTagDao(
        initialTags = listOf(
            TagEntity(id = 1L, name = "旅行", createdAt = 1L),
            TagEntity(id = 2L, name = "原声带", createdAt = 2L),
            TagEntity(id = 3L, name = "待重看", createdAt = 3L),
        ),
        initialRefs = listOf(
            MediaTagCrossRef(mediaId = 1L, tagId = 1L),
            MediaTagCrossRef(mediaId = 2L, tagId = 1L),
            MediaTagCrossRef(mediaId = 3L, tagId = 1L),
            MediaTagCrossRef(mediaId = 2L, tagId = 2L),
            MediaTagCrossRef(mediaId = 4L, tagId = 2L),
            MediaTagCrossRef(mediaId = 1L, tagId = 3L),
        ),
    )

    private fun sampleLibraryItems(): List<com.liyifan.oneframe.data.MediaItemEntity> = listOf(
        makeMediaItem(
            id = 1L,
            folderId = 1L,
            title = "深潜第一集",
            fileName = "deep_dive_ep1.mp4",
            mediaType = MediaType.VIDEO,
            relativePath = "第 1 季/深潜第一集.mp4",
            parentPath = "第 1 季",
            durationMs = 2_700_000L,
            positionMs = 754_000L,
            isFavorite = true,
        ),
        makeMediaItem(
            id = 2L,
            folderId = 1L,
            title = "海岸线原声",
            fileName = "coastline_theme.mp3",
            mediaType = MediaType.AUDIO,
            relativePath = "原声带/海岸线原声.mp3",
            parentPath = "原声带",
            durationMs = 245_000L,
            positionMs = 245_000L,
            isFavorite = true,
        ),
        makeMediaItem(
            id = 3L,
            folderId = 1L,
            title = "雨夜片段",
            fileName = "rainy_night.mp4",
            mediaType = MediaType.VIDEO,
            relativePath = "花絮/雨夜片段.mp4",
            parentPath = "花絮",
            durationMs = 420_000L,
            positionMs = 150_000L,
            isFavorite = true,
        ),
        makeMediaItem(
            id = 4L,
            folderId = 1L,
            title = "旧城漫步",
            fileName = "old_town_walk.mp3",
            mediaType = MediaType.AUDIO,
            relativePath = "原声带/旧城漫步.mp3",
            parentPath = "原声带",
            durationMs = 310_000L,
            positionMs = 310_000L,
            isFavorite = true,
        ),
    )

    private fun sampleFolders(): List<ImportedFolderEntity> = listOf(
        ImportedFolderEntity(id = 1L, name = "电影收藏", sourcePath = "Movies", importedAt = 1L),
    )

    private fun newDatabase(): MediaLibraryDatabase = Room.inMemoryDatabaseBuilder(
        context.applicationContext,
        MediaLibraryDatabase::class.java,
    ).allowMainThreadQueries().build()

    /** 固定更新卡显示的版本号，避免发版递增 appVersionName 时关于页 golden 漂移。 */
    @Suppress("UNCHECKED_CAST")
    private fun pinUpdateManagerVersion(manager: UpdateManager, versionName: String) {
        val stateField = UpdateManager::class.java.getDeclaredField("_state")
        stateField.isAccessible = true
        val stateFlow = stateField.get(manager) as MutableStateFlow<UpdateUiState>
        stateFlow.value = stateFlow.value.copy(currentVersionName = versionName)
    }

    private fun sampleHistoryItems(): List<com.liyifan.oneframe.data.MediaItemEntity> {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val todayNoon = today.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        val yesterdayEvening = today.minusDays(1).atTime(18, 30).atZone(zone).toInstant().toEpochMilli()
        val earlierDay = Instant.parse("2025-11-15T12:00:00Z").toEpochMilli()
        return listOf(
            makeMediaItem(
                id = 1L,
                folderId = 1L,
                title = "深潜第一集",
                fileName = "deep_dive_ep1.mp4",
                mediaType = MediaType.VIDEO,
                relativePath = "第 1 季/深潜第一集.mp4",
                parentPath = "第 1 季",
                durationMs = 2_700_000L,
                positionMs = 754_000L,
                lastPlayedAt = todayNoon,
                isFavorite = true,
            ),
            makeMediaItem(
                id = 2L,
                folderId = 1L,
                title = "海岸线原声",
                fileName = "coastline_theme.mp3",
                mediaType = MediaType.AUDIO,
                relativePath = "原声带/海岸线原声.mp3",
                parentPath = "原声带",
                durationMs = 245_000L,
                positionMs = 245_000L,
                lastPlayedAt = todayNoon - 60_000L,
            ),
            makeMediaItem(
                id = 3L,
                folderId = 1L,
                title = "雨夜片段",
                fileName = "rainy_night.mp4",
                mediaType = MediaType.VIDEO,
                relativePath = "花絮/雨夜片段.mp4",
                parentPath = "花絮",
                durationMs = 420_000L,
                positionMs = 150_000L,
                lastPlayedAt = yesterdayEvening,
            ),
            makeMediaItem(
                id = 4L,
                folderId = 1L,
                title = "旧城漫步",
                fileName = "old_town_walk.mp3",
                mediaType = MediaType.AUDIO,
                relativePath = "原声带/旧城漫步.mp3",
                parentPath = "原声带",
                durationMs = 310_000L,
                positionMs = 310_000L,
                lastPlayedAt = earlierDay,
            ),
        )
    }

    private fun sampleImportCandidate(
        id: Long,
        fileName: String,
        title: String,
        durationMs: Long,
        sizeBytes: Long,
    ): MediaCandidate = MediaCandidate(
        uri = "content://media/external/video/media/$id",
        fileName = fileName,
        title = title,
        directoryPath = "Movies",
        mediaType = MediaType.VIDEO,
        durationMs = durationMs,
        sizeBytes = sizeBytes,
        dateModifiedMs = 1_700_000_000_000L + id,
    )

    private fun sampleImportFolder(
        path: String,
        name: String,
        recursiveMediaCount: Int,
        children: List<ImportFolderTreeNode> = emptyList(),
        directMedia: List<MediaCandidate> = emptyList(),
    ): ImportFolderTreeNode = ImportFolderTreeNode(
        path = path,
        name = name,
        directMedia = directMedia,
        children = children,
        recursiveMediaCount = recursiveMediaCount,
    )

    private fun sampleImportUiState(): ImportUiState {
        val movies = sampleImportFolder(
            path = "Movies",
            name = "Movies",
            recursiveMediaCount = 5,
            children = listOf(
                sampleImportFolder(path = "Movies/第 1 季", name = "第 1 季", recursiveMediaCount = 3),
                sampleImportFolder(path = "Movies/花絮", name = "花絮", recursiveMediaCount = 2),
            ),
            directMedia = listOf(
                sampleImportCandidate(101L, "deep_dive_ep1.mp4", "深潜第一集", 2_700_000L, 64_000_000L),
                sampleImportCandidate(102L, "deep_dive_ep2.mp4", "深潜第二集", 2_520_000L, 61_000_000L),
            ),
        )
        val root = sampleImportFolder(
            path = "",
            name = "内部存储",
            recursiveMediaCount = 17,
            children = listOf(
                movies,
                sampleImportFolder(path = "Music", name = "Music", recursiveMediaCount = 8),
                sampleImportFolder(path = "Download", name = "Download", recursiveMediaCount = 4),
            ),
        )
        return ImportUiState(
            root = root,
            currentPath = "Movies",
            selectedPaths = setOf("Movies/第 1 季"),
            importedSourcePaths = setOf("Movies/花絮"),
        )
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_history_page() {
        val dispatcher = UnconfinedTestDispatcher()
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        externalScope = scope
        val db = newDatabase()
        database = db
        val mediaDao = FakeMediaItemDao(sampleHistoryItems())
        val repository = MediaRepository(
            folderDao = FakeImportedFolderDao(sampleFolders(), mediaDao),
            mediaItemDao = mediaDao,
            externalScope = scope,
            tagDao = sampleTagsDao(),
        )
        val viewModel = HistoryViewModel(
            repository = repository,
            undoRepository = UndoRepository(db),
            texts = AndroidHistoryTextResources(context),
            computationDispatcher = dispatcher,
        )
        historyViewModel = viewModel
        val thumbnailStore = NoThumbnailStore(context)
        var currentAppearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = currentAppearance, fontScale = 1f) {
                CompositionLocalProvider(LocalThumbnailStore provides thumbnailStore) {
                    Box(modifier = Modifier.fillMaxSize().background(appDesignPalette.bg)) {
                        RootTabShell(currentTab = RootTab.HISTORY, onTabSelected = {}, modifier = Modifier.fillMaxSize()) {
                            HistoryRoute(
                                viewModel = viewModel,
                                onBack = {},
                                showBack = false,
                                onPlayItem = {},
                                onBrowseLibrary = {},
                                onOpenHidden = {},
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("深潜第一集", substring = true).assertExists()
        capturePair("history") { currentAppearance = darkAppearance }
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_favorites_page() {
        val dispatcher = UnconfinedTestDispatcher()
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        externalScope = scope
        val db = newDatabase()
        database = db
        val mediaDao = FakeMediaItemDao(sampleLibraryItems())
        val repository = MediaRepository(
            folderDao = FakeImportedFolderDao(sampleFolders(), mediaDao),
            mediaItemDao = mediaDao,
            externalScope = scope,
            tagDao = sampleTagsDao(),
        )
        val viewModel = FavoritesViewModel(
            repository = repository,
            undoRepository = UndoRepository(db),
            texts = AndroidFavoritesTextResources(context),
            computationDispatcher = dispatcher,
        )
        favoritesViewModel = viewModel
        val thumbnailStore = NoThumbnailStore(context)
        var currentAppearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = currentAppearance, fontScale = 1f) {
                CompositionLocalProvider(LocalThumbnailStore provides thumbnailStore) {
                    Box(modifier = Modifier.fillMaxSize().background(appDesignPalette.bg)) {
                        RootTabShell(currentTab = RootTab.FAVORITES, onTabSelected = {}, modifier = Modifier.fillMaxSize()) {
                            FavoritesRoute(
                                viewModel = viewModel,
                                onBack = {},
                                showBack = false,
                                onPlayItem = {},
                                onBrowseLibrary = {},
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("深潜第一集", substring = true).assertExists()
        capturePair("favorites") { currentAppearance = darkAppearance }
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_hidden_page() {
        val hiddenItems = listOf(
            makeMediaItem(
                id = 11L,
                folderId = 1L,
                title = "雨夜片段",
                fileName = "rainy_night.mp4",
                mediaType = MediaType.VIDEO,
                relativePath = "花絮/雨夜片段.mp4",
                parentPath = "花絮",
                durationMs = 420_000L,
                positionMs = 150_000L,
                isHidden = true,
            ),
            makeMediaItem(
                id = 12L,
                folderId = 1L,
                title = "旧城漫步",
                fileName = "old_town_walk.mp3",
                mediaType = MediaType.AUDIO,
                relativePath = "原声带/旧城漫步.mp3",
                parentPath = "原声带",
                durationMs = 310_000L,
                positionMs = 310_000L,
                isHidden = true,
            ),
        )
        val thumbnailStore = NoThumbnailStore(context)
        var currentAppearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = currentAppearance, fontScale = 1f) {
                CompositionLocalProvider(LocalThumbnailStore provides thumbnailStore) {
                    Box(modifier = Modifier.fillMaxSize().background(appDesignPalette.bg)) {
                        HiddenMediaScreen(
                            items = hiddenItems,
                            onBack = {},
                            onUnhide = {},
                            onUnhideAll = {},
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("雨夜片段").assertExists()
        capturePair("hidden") { currentAppearance = darkAppearance }
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_tags_page() {
        val dispatcher = UnconfinedTestDispatcher()
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        externalScope = scope
        val mediaDao = FakeMediaItemDao(sampleLibraryItems())
        val repository = MediaRepository(
            folderDao = FakeImportedFolderDao(sampleFolders(), mediaDao),
            mediaItemDao = mediaDao,
            externalScope = scope,
            tagDao = sampleTagsDao(),
        )
        val viewModel = TagsViewModel(repository)
        var currentAppearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = currentAppearance, fontScale = 1f) {
                Box(modifier = Modifier.fillMaxSize().background(appDesignPalette.bg)) {
                    TagsRoute(viewModel = viewModel, onBack = {})
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("旅行", substring = true).assertExists()
        capturePair("tags") { currentAppearance = darkAppearance }
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_import_page() {
        val uiState = sampleImportUiState()
        var currentAppearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = currentAppearance, fontScale = 1f) {
                Box(modifier = Modifier.fillMaxSize().background(appDesignPalette.bg)) {
                    ImportContent(
                        uiState = uiState,
                        limitedAccess = false,
                        searchExpanded = false,
                        searchAutoFocus = false,
                        onSearchAutoFocusHandled = {},
                        onBack = {},
                        onNavigateUp = {},
                        onRefresh = {},
                        onCancelScan = {},
                        onCancelImport = {},
                        onOpenSettings = {},
                        onRequestMoreAccess = {},
                        onOpenSearch = {},
                        onCloseSearch = {},
                        onSearchQueryChange = {},
                        onClearSearch = {},
                        onSubmitSearch = {},
                        onEnterDirectory = {},
                        onToggleSelection = {},
                        onImportClick = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("第 1 季", substring = true).assertExists()
        capturePair("import") { currentAppearance = darkAppearance }
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_about_page() {
        val settingsRepository = AppSettingsRepository(context.applicationContext)
        val created = UpdateManager(
            context = context,
            releaseSource = CountingReleaseSource(),
            downloader = UpdateDownloader(context, FakeHttpTransport(emptyList())),
        )
        pinUpdateManagerVersion(created, "0.0.0")
        manager = created
        var currentAppearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = currentAppearance, fontScale = 1f) {
                CompositionLocalProvider(
                    LocalUpdateManager provides created,
                    LocalAppSettingsRepository provides settingsRepository,
                ) {
                    Box(modifier = Modifier.fillMaxSize().background(appDesignPalette.bg)) {
                        AboutRoute(onBack = {})
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("关于一格").assertExists()
        capturePair("about") { currentAppearance = darkAppearance }
    }

    private companion object {
        val ROBORAZZI_TASK_PROPERTIES: List<String> = listOf(
            "roborazzi.test.record",
            "roborazzi.test.verify",
            "roborazzi.test.compare",
        )
    }
}
