/*
[INPUT]: 依赖 JUnit 4、androidx.lifecycle.SavedStateHandle、kotlinx.coroutines（flow.first、cancelAndJoin）与 kotlinx-coroutines-test（runTest、UnconfinedTestDispatcher、advanceUntilIdle）、同包 FolderViewModel/FolderUiState/FolderMessage/FolderPreferences/FolderPreferencesStore/FolderTitleError/FolderTagError、data（MediaRepository/ImportedFolderEntity/TagEntity/MediaTagCrossRef/MediaItemEntity）与 testing 的 MainDispatcherRule/cancelAndJoinScope/cancelViewModelScopeAndJoin/Fake 存储
[OUTPUT]: 导出 FolderViewModelTest（偏好恢复与持久化、目录浏览与子文件夹导航、当前路径写入 SavedStateHandle 供导航复用、筛选排序与标签删除回落、搜索与递归、多选批量收藏/隐藏/标记观看（含时长未知文案且成功不重复发页内提示）、单条隐藏与移除不依赖选择、隐藏/移除当前目录唯一直接媒体后停留当前目录且标题/计数/空态规则一致、移除保留外挂字幕/歌词关联、失败保留、标题编辑与标签弹层、普通信息消息、当前目录隐藏条目计数与目录空态展示规则）
[POS]: ui/folder ViewModel 与目录展示纯规则的 JVM 单元测试，用内存 Fake DAO、Fake 关联存储与 FakePreferencesStore 驱动真实 MediaRepository 与 viewModelScope，不依赖 Android/网络/真实 SharedPreferences；主调度器为 MainDispatcherRule 默认 StandardTestDispatcher，测试体用 runTest(mainDispatcherRule.testDispatcher)，注入的偏好、计算、关联与外部作用域调度器统一为共享同一 testScheduler 的 UnconfinedTestDispatcher；目录导航经 openDirectory/navigateUp 进入与返回子目录，items 始终只包含当前目录直属（或搜索命中）可见媒体；夹具收尾先取消消息 collector 并等待，再等待 viewModelScope 与外部作用域取消完成，不留跨测试协程。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.lifecycle.SavedStateHandle
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.LyricsAssociationAccess
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.data.MediaTagCrossRef
import com.liyifan.oneframe.data.SubtitleAssociationAccess
import com.liyifan.oneframe.data.TagEntity
import com.liyifan.oneframe.domain.MediaSortField
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.MediaTypeFilter
import com.liyifan.oneframe.domain.PlaybackFilter
import com.liyifan.oneframe.domain.SortDirection
import com.liyifan.oneframe.domain.SubtitleAssociation
import com.liyifan.oneframe.testing.FakeImportedFolderDao
import com.liyifan.oneframe.testing.FakeMediaItemDao
import com.liyifan.oneframe.testing.FakeTagDao
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.testing.MainDispatcherRule
import com.liyifan.oneframe.testing.cancelAndJoinScope
import com.liyifan.oneframe.testing.cancelViewModelScopeAndJoin
import com.liyifan.oneframe.testing.makeMediaItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class FolderViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class FakePreferencesStore(
        initial: FolderPreferences = FolderPreferences(),
    ) : FolderPreferencesStore {
        var stored: FolderPreferences = initial
        var loadCalls: Int = 0
        var saveCalls: Int = 0

        override fun load(): FolderPreferences {
            loadCalls++
            return stored
        }

        override fun save(preferences: FolderPreferences) {
            stored = preferences
            saveCalls++
        }
    }

    private class FakeSubtitleStore(
        initial: Map<String, SubtitleAssociation> = emptyMap(),
    ) : SubtitleAssociationAccess {
        val associations: MutableMap<String, SubtitleAssociation> = initial.toMutableMap()

        override fun get(mediaUri: String): SubtitleAssociation? = associations[mediaUri]

        override fun put(mediaUri: String, association: SubtitleAssociation): Boolean {
            associations[mediaUri] = association
            return true
        }

        override fun removeAll(mediaUris: Collection<String>) {
            mediaUris.forEach { uri -> associations.remove(uri) }
        }
    }

    private class FakeLyricsStore(
        initial: Map<String, String> = emptyMap(),
    ) : LyricsAssociationAccess {
        val associations: MutableMap<String, String> = initial.toMutableMap()

        override fun get(mediaUri: String): String? = associations[mediaUri]

        override fun put(mediaUri: String, lyricsUri: String): Boolean {
            associations[mediaUri] = lyricsUri
            return true
        }

        override fun removeAll(mediaUris: Collection<String>) {
            mediaUris.forEach { uri -> associations.remove(uri) }
        }
    }

    private data class Fixture(
        val viewModel: FolderViewModel,
        val mediaDao: FakeMediaItemDao,
        val tagDao: FakeTagDao,
        val preferencesStore: FakePreferencesStore,
        val subtitleStore: FakeSubtitleStore,
        val lyricsStore: FakeLyricsStore,
        val messages: MutableList<FolderMessage>,
    )

    private fun defaultItems(): List<MediaItemEntity> = listOf(
        makeMediaItem(
            id = 1L,
            folderId = 1L,
            title = "Alpha",
            fileName = "alpha.mp4",
            mediaType = MediaType.VIDEO,
            relativePath = "alpha.mp4",
            parentPath = "",
            addedAt = 10L,
            durationMs = 60_000L,
            sizeBytes = 1_000L,
            positionMs = 30_000L,
            lastPlayedAt = 100L,
        ),
        makeMediaItem(
            id = 2L,
            folderId = 1L,
            title = "Beta",
            fileName = "beta.mp4",
            mediaType = MediaType.VIDEO,
            relativePath = "beta.mp4",
            parentPath = "",
            addedAt = 20L,
            durationMs = 120_000L,
            sizeBytes = 2_000L,
            isFavorite = true,
        ),
        makeMediaItem(
            id = 3L,
            folderId = 1L,
            title = "Song",
            fileName = "song.mp3",
            mediaType = MediaType.AUDIO,
            relativePath = "song.mp3",
            parentPath = "",
            addedAt = 30L,
            durationMs = 90_000L,
            sizeBytes = 500L,
        ),
        makeMediaItem(
            id = 4L,
            folderId = 1L,
            title = "Episode 1",
            fileName = "ep1.mp4",
            mediaType = MediaType.VIDEO,
            relativePath = "Season/ep1.mp4",
            parentPath = "Season",
            addedAt = 40L,
            durationMs = 50_000L,
            sizeBytes = 700L,
        ),
        makeMediaItem(
            id = 5L,
            folderId = 1L,
            title = "Extra",
            fileName = "extra.mp4",
            mediaType = MediaType.VIDEO,
            relativePath = "Season/Extras/extra.mp4",
            parentPath = "Season/Extras",
            addedAt = 50L,
            durationMs = 30_000L,
            sizeBytes = 300L,
        ),
        makeMediaItem(
            id = 6L,
            folderId = 1L,
            title = "Hidden",
            fileName = "hidden.mp4",
            mediaType = MediaType.VIDEO,
            relativePath = "hidden.mp4",
            parentPath = "",
            addedAt = 60L,
            durationMs = 10_000L,
            sizeBytes = 100L,
            isHidden = true,
        ),
    )

    private data class FixtureSetup(
        val initialPreferences: FolderPreferences = FolderPreferences(),
        val initialPath: String = "",
        val savedStateHandle: SavedStateHandle? = null,
        val subtitleAssociations: Map<String, SubtitleAssociation> = emptyMap(),
        val lyricsAssociations: Map<String, String> = emptyMap(),
    )

    private fun withFixture(
        setup: FixtureSetup = FixtureSetup(),
        block: suspend TestScope.(Fixture) -> Unit,
    ): Unit = runTest(mainDispatcherRule.testDispatcher) {
        val testDispatcher = UnconfinedTestDispatcher(testScheduler)
        val mediaDao = FakeMediaItemDao(initial = defaultItems())
        val folderDao = FakeImportedFolderDao(
            initial = listOf(
                ImportedFolderEntity(id = 1L, name = "Movies", sourcePath = "Movies", importedAt = 1L),
            ),
            mediaDao = mediaDao,
        )
        val tagDao = FakeTagDao(
            initialTags = listOf(TagEntity(id = 5L, name = "Action", createdAt = 1L)),
            initialRefs = listOf(
                MediaTagCrossRef(mediaId = 1L, tagId = 5L),
                MediaTagCrossRef(mediaId = 2L, tagId = 5L),
            ),
        )
        val subtitleStore = FakeSubtitleStore(setup.subtitleAssociations)
        val lyricsStore = FakeLyricsStore(setup.lyricsAssociations)
        val externalScope = CoroutineScope(SupervisorJob() + testDispatcher)
        val repository = MediaRepository(
            folderDao = folderDao,
            mediaItemDao = mediaDao,
            externalScope = externalScope,
            subtitleAssociationStore = subtitleStore,
            lyricsAssociationStore = lyricsStore,
            tagDao = tagDao,
            associationDispatcher = testDispatcher,
        )
        val store = FakePreferencesStore(setup.initialPreferences)
        val viewModel = FolderViewModel(
            repository = repository,
            folderId = 1L,
            initialPath = setup.initialPath,
            preferencesStore = store,
            computeDispatcher = testDispatcher,
            preferencesDispatcher = testDispatcher,
            savedStateHandle = setup.savedStateHandle,
        )
        val messages = mutableListOf<FolderMessage>()
        val messageJob = backgroundScope.launch(testDispatcher) {
            viewModel.messages.collect { message -> messages += message }
        }
        try {
            block(Fixture(viewModel, mediaDao, tagDao, store, subtitleStore, lyricsStore, messages))
        } finally {
            messageJob.cancelAndJoin()
            viewModel.cancelViewModelScopeAndJoin()
            externalScope.cancelAndJoinScope()
        }
    }

    private suspend fun TestScope.awaitUi(
        viewModel: FolderViewModel,
        predicate: (FolderUiState) -> Boolean,
    ): FolderUiState {
        advanceUntilIdle()
        return viewModel.uiState.first { state -> predicate(state) }
    }

    private fun List<MediaItemEntity>.ids(): List<Long> = map { it.id }

    @Test
    fun preferences_are_loaded_asynchronously_on_injected_dispatcher() {
        val workingDir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        val mainJavaDir = KotlinSourceScanner.resolveMainJavaDir(workingDir)
        val source = KotlinSourceScanner.kotlinSources(mainJavaDir).first {
            KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/folder/FolderViewModel.kt"
        }.readText(Charsets.UTF_8)
        val code = KotlinSourceScanner.maskNonCode(source)
        assertTrue(
            "偏好读取必须经注入的 preferencesDispatcher 在 IO 协程执行",
            code.contains("private val preferencesDispatcher: CoroutineDispatcher = Dispatchers.IO") &&
                code.contains("withContext(preferencesDispatcher) { preferencesStore?.load() }"),
        )
        assertFalse(
            "构造属性不得同步调用 preferencesStore?.load() 阻塞首帧",
            code.contains("private val initialPreferences = runCatching { preferencesStore?.load() }"),
        )
    }

    @Test
    fun restores_preferences_and_persists_sort_and_grid_changes() = withFixture(
        FixtureSetup(
            initialPreferences = FolderPreferences(
                sortField = MediaSortField.SIZE,
                sortDirection = SortDirection.DESC,
                gridMode = false,
            ),
        ),
    ) { fixture ->
        val viewModel = fixture.viewModel
        val state = awaitUi(viewModel) { it.folder != null && !it.isLoading }
        assertEquals(MediaSortField.SIZE, state.sortField)
        assertEquals(SortDirection.DESC, state.sortDirection)
        assertFalse(state.gridMode)
        assertEquals(1, fixture.preferencesStore.loadCalls)
        assertEquals(0, fixture.preferencesStore.saveCalls)

        viewModel.setGridMode(false)
        assertEquals(0, fixture.preferencesStore.saveCalls)

        viewModel.setSortField(MediaSortField.DURATION)
        viewModel.setSortDirection(SortDirection.ASC)
        viewModel.setGridMode(true)
        assertEquals(3, fixture.preferencesStore.saveCalls)
        assertEquals(
            FolderPreferences(
                sortField = MediaSortField.DURATION,
                sortDirection = SortDirection.ASC,
                gridMode = true,
            ),
            fixture.preferencesStore.stored,
        )
        val updated = awaitUi(viewModel) {
            it.sortField == MediaSortField.DURATION &&
                it.sortDirection == SortDirection.ASC &&
                it.gridMode
        }
        assertTrue(updated.gridMode)
    }

    @Test
    fun persists_current_path_in_saved_state_handle_for_navigation_reuse() {
        val handle = SavedStateHandle()
        withFixture(FixtureSetup(initialPath = "Season", savedStateHandle = handle)) { fixture ->
            val viewModel = fixture.viewModel
            assertEquals("Season", handle.get<String>(FOLDER_STATE_CURRENT_PATH))
            awaitUi(viewModel) { it.currentPath == "Season" && it.folder != null }
            viewModel.openDirectory("Season/Extras")
            awaitUi(viewModel) { it.currentPath == "Season/Extras" && it.folder != null }
            assertEquals("Season/Extras", handle.get<String>(FOLDER_STATE_CURRENT_PATH))
            assertTrue(viewModel.navigateUp())
            assertEquals("Season", handle.get<String>(FOLDER_STATE_CURRENT_PATH))
        }
    }

    @Test
    fun browses_root_subfolders_and_navigates_up_and_down() = withFixture { fixture ->
        val viewModel = fixture.viewModel
        val root = awaitUi(viewModel) { it.folder != null && !it.isLoading }
        assertEquals("", root.currentPath)
        assertEquals(listOf(1L, 2L, 3L), root.items.ids())
        assertEquals(3, root.mediaInDirectoryCount)
        assertEquals(5, root.totalMediaCount)
        assertEquals(5, root.allItems.size)
        val season = root.subfolders.single()
        assertEquals("Season", season.name)
        assertEquals(2, season.mediaCount)
        assertEquals(1, season.subfolderCount)

        viewModel.openDirectory("Season")
        val seasonState = awaitUi(viewModel) { it.currentPath == "Season" && it.folder != null }
        assertEquals(listOf(4L), seasonState.items.ids())
        assertEquals(listOf("Season/Extras"), seasonState.subfolders.map { it.path })
        assertEquals(1, seasonState.mediaInDirectoryCount)

        viewModel.openDirectory("Season/Extras")
        val extrasState = awaitUi(viewModel) { it.currentPath == "Season/Extras" && it.folder != null }
        assertEquals(listOf(5L), extrasState.items.ids())
        assertTrue(extrasState.subfolders.isEmpty())

        assertTrue(viewModel.navigateUp())
        awaitUi(viewModel) { it.currentPath == "Season" }
        assertTrue(viewModel.navigateUp())
        awaitUi(viewModel) { it.currentPath == "" }
        assertFalse(viewModel.navigateUp())
    }

    @Test
    fun filters_by_type_playback_favorites_tag_and_clears_on_tag_delete_and_filter_change() = withFixture { fixture ->
        val viewModel = fixture.viewModel
        awaitUi(viewModel) { it.folder != null && !it.isLoading }

        viewModel.setMediaTypeFilter(MediaTypeFilter.VIDEO)
        awaitUi(viewModel) { it.mediaTypeFilter == MediaTypeFilter.VIDEO && it.items.ids() == listOf(1L, 2L) }
        assertEquals(3, viewModel.uiState.value.mediaInDirectoryCount)

        viewModel.setOnlyFavorites(true)
        awaitUi(viewModel) { it.onlyFavorites && it.items.ids() == listOf(2L) }

        viewModel.setOnlyFavorites(false)
        awaitUi(viewModel) { !it.onlyFavorites && it.items.ids() == listOf(1L, 2L) }

        viewModel.setPlaybackFilter(PlaybackFilter.IN_PROGRESS)
        awaitUi(viewModel) { it.playbackFilter == PlaybackFilter.IN_PROGRESS && it.items.ids() == listOf(1L) }

        viewModel.setPlaybackFilter(PlaybackFilter.UNWATCHED)
        awaitUi(viewModel) { it.playbackFilter == PlaybackFilter.UNWATCHED && it.items.ids() == listOf(2L) }

        viewModel.clearFilters()
        awaitUi(viewModel) {
            it.playbackFilter == PlaybackFilter.ALL &&
                it.mediaTypeFilter == MediaTypeFilter.ALL &&
                !it.onlyFavorites &&
                it.items.ids() == listOf(1L, 2L, 3L)
        }

        viewModel.setTagFilter(5L)
        awaitUi(viewModel) { it.selectedTagId == 5L && it.items.ids() == listOf(1L, 2L) }

        fixture.tagDao.deleteTag(5L)
        awaitUi(viewModel) { it.selectedTagId == null && it.items.ids() == listOf(1L, 2L, 3L) }

        viewModel.toggleSelection(1L)
        awaitUi(viewModel) { it.selectedIds == setOf(1L) && it.selectionMode }
        viewModel.setMediaTypeFilter(MediaTypeFilter.AUDIO)
        awaitUi(viewModel) {
            it.mediaTypeFilter == MediaTypeFilter.AUDIO &&
                it.items.ids() == listOf(3L) &&
                it.selectedIds.isEmpty() &&
                !it.selectionMode
        }

        viewModel.clearFilters()
        awaitUi(viewModel) { it.mediaTypeFilter == MediaTypeFilter.ALL && it.items.ids() == listOf(1L, 2L, 3L) }
        viewModel.setSortField(MediaSortField.SIZE)
        viewModel.setSortDirection(SortDirection.DESC)
        awaitUi(viewModel) {
            it.sortField == MediaSortField.SIZE &&
                it.sortDirection == SortDirection.DESC &&
                it.items.ids() == listOf(2L, 1L, 3L)
        }
    }

    @Test
    fun search_filters_direct_and_recursive_clears_selection_and_resets_on_directory_change() = withFixture { fixture ->
        val viewModel = fixture.viewModel
        awaitUi(viewModel) { it.folder != null && !it.isLoading }

        viewModel.toggleSelection(1L)
        awaitUi(viewModel) { it.selectedIds == setOf(1L) && it.selectionMode }

        viewModel.setSearchQuery("ep")
        awaitUi(viewModel) {
            it.searchQuery == "ep" &&
                it.isSearchActive &&
                it.items.isEmpty() &&
                it.subfolders.isEmpty() &&
                it.selectedIds.isEmpty() &&
                !it.selectionMode
        }

        viewModel.toggleSearchRecursive()
        awaitUi(viewModel) { it.searchRecursive && it.items.ids() == listOf(4L) }

        viewModel.setSearchQuery("extra")
        awaitUi(viewModel) { it.items.ids() == listOf(5L) }

        viewModel.clearSearch()
        awaitUi(viewModel) {
            it.searchQuery == "" &&
                !it.isSearchActive &&
                it.items.ids() == listOf(1L, 2L, 3L) &&
                it.subfolders.map { folder -> folder.name } == listOf("Season")
        }

        viewModel.toggleSelection(1L)
        awaitUi(viewModel) { it.selectedIds == setOf(1L) }
        viewModel.toggleSearchRecursive()
        awaitUi(viewModel) { !it.searchRecursive && it.selectedIds.isEmpty() && !it.selectionMode }

        viewModel.setSearchQuery("alpha")
        awaitUi(viewModel) { it.isSearchActive && it.items.ids() == listOf(1L) }
        viewModel.toggleSelection(1L)
        awaitUi(viewModel) { it.selectedIds == setOf(1L) }
        viewModel.openDirectory("Season")
        awaitUi(viewModel) {
            it.currentPath == "Season" &&
                it.searchQuery == "" &&
                it.items.ids() == listOf(4L) &&
                it.selectedIds.isEmpty()
        }
    }

    @Test
    fun selection_batch_favorite_and_hide_update_storage_and_clear_selection() = withFixture { fixture ->
        val viewModel = fixture.viewModel
        awaitUi(viewModel) { it.folder != null && !it.isLoading }

        viewModel.enterSelectionMode()
        awaitUi(viewModel) { it.selectionMode && it.selectedIds.isEmpty() }

        viewModel.toggleSelection(1L)
        viewModel.toggleSelection(2L)
        awaitUi(viewModel) { it.selectedIds == setOf(1L, 2L) && it.selectionMode }
        viewModel.selectAll()
        awaitUi(viewModel) { it.selectedIds == setOf(1L, 2L, 3L) }
        viewModel.deselectAll()
        awaitUi(viewModel) { it.selectedIds.isEmpty() && it.selectionMode }
        viewModel.selectAll()
        awaitUi(viewModel) { it.selectedIds == setOf(1L, 2L, 3L) }
        viewModel.toggleSelection(2L)
        awaitUi(viewModel) { it.selectedIds == setOf(1L, 3L) }
        viewModel.clearSelection()
        awaitUi(viewModel) { it.selectedIds.isEmpty() && !it.selectionMode }

        viewModel.toggleSelection(1L)
        viewModel.toggleSelection(2L)
        awaitUi(viewModel) { it.selectedIds == setOf(1L, 2L) }
        fixture.messages.clear()
        viewModel.setSelectedFavorite(false)
        awaitUi(viewModel) {
            it.selectedIds.isEmpty() &&
                !it.selectionMode &&
                it.items.none { item -> item.isFavorite }
        }
        assertEquals(
            listOf<FolderMessage>(FolderMessage.LocalizedInfo(R.plurals.folder_unfavorite_success_format, listOf(2), quantity = 2)),
            fixture.messages,
        )

        viewModel.toggleSelection(1L)
        awaitUi(viewModel) { it.selectedIds == setOf(1L) }
        fixture.messages.clear()
        viewModel.setSelectedFavorite(true)
        awaitUi(viewModel) {
            it.selectedIds.isEmpty() && it.items.first { item -> item.id == 1L }.isFavorite
        }
        assertEquals(
            listOf<FolderMessage>(FolderMessage.LocalizedInfo(R.plurals.folder_favorite_success_format, listOf(1), quantity = 1)),
            fixture.messages,
        )

        viewModel.toggleSelection(1L)
        awaitUi(viewModel) { it.selectedIds == setOf(1L) }
        fixture.mediaDao.favoriteFailure = IllegalStateException("write failed")
        fixture.messages.clear()
        viewModel.setSelectedFavorite(false)
        awaitUi(viewModel) { it.selectedIds == setOf(1L) && it.selectionMode }
        assertEquals(
            listOf<FolderMessage>(FolderMessage.LocalizedInfo(R.string.folder_favorite_failed)),
            fixture.messages,
        )
        fixture.mediaDao.favoriteFailure = null

        viewModel.toggleSelection(2L)
        awaitUi(viewModel) { it.selectedIds == setOf(1L, 2L) }
        fixture.messages.clear()
        viewModel.hideSelectedMedia()
        awaitUi(viewModel) {
            it.selectedIds.isEmpty() &&
                !it.selectionMode &&
                it.items.ids() == listOf(3L)
        }
        assertTrue("可撤销成功提示由基座全局提示发出，目录页不再自建提示", fixture.messages.isEmpty())
        val itemsById = fixture.mediaDao.currentItems().associateBy { it.id }
        assertTrue(itemsById.getValue(1L).isHidden)
        assertTrue(itemsById.getValue(2L).isHidden)
        assertFalse(itemsById.getValue(3L).isHidden)
    }

    @Test
    fun single_item_hide_and_remove_work_without_selection() = withFixture { fixture ->
        val viewModel = fixture.viewModel
        awaitUi(viewModel) { it.folder != null && !it.isLoading }

        fixture.messages.clear()
        viewModel.hideMedia(2L)
        awaitUi(viewModel) { it.items.ids() == listOf(1L, 3L) }
        assertFalse(viewModel.uiState.value.selectionMode)
        assertTrue(fixture.mediaDao.currentItems().first { it.id == 2L }.isHidden)
        assertTrue(fixture.messages.isEmpty())

        fixture.messages.clear()
        viewModel.removeMedia(1L)
        awaitUi(viewModel) { it.items.ids() == listOf(3L) }
        assertFalse(viewModel.uiState.value.selectionMode)
        assertTrue(fixture.messages.isEmpty())
        assertTrue(fixture.mediaDao.currentItems().none { item -> item.id == 1L })

        viewModel.toggleSelection(3L)
        awaitUi(viewModel) { it.selectedIds == setOf(3L) && it.selectionMode }
        fixture.mediaDao.deleteFailure = IllegalStateException("db locked")
        fixture.messages.clear()
        viewModel.removeSelectedMedia()
        awaitUi(viewModel) { it.selectedIds == setOf(3L) && it.selectionMode }
        assertEquals(
            listOf<FolderMessage>(FolderMessage.LocalizedInfo(R.string.folder_removal_failed)),
            fixture.messages,
        )
        fixture.mediaDao.deleteFailure = null
    }

    @Test
    fun batch_mark_watched_and_unwatched_update_progress_and_report_failure() = withFixture { fixture ->
        val viewModel = fixture.viewModel
        awaitUi(viewModel) { it.folder != null && !it.isLoading }

        viewModel.toggleSelection(1L)
        viewModel.toggleSelection(2L)
        awaitUi(viewModel) { it.selectedIds == setOf(1L, 2L) }
        fixture.messages.clear()
        viewModel.markSelectedWatched()
        awaitUi(viewModel) {
            it.selectedIds.isEmpty() &&
                it.items.first { item -> item.id == 1L }.positionMs == 60_000L &&
                it.items.first { item -> item.id == 2L }.positionMs == 120_000L
        }
        assertTrue("可撤销成功提示由基座全局提示发出，目录页不再自建提示", fixture.messages.isEmpty())

        viewModel.toggleSelection(1L)
        viewModel.toggleSelection(3L)
        awaitUi(viewModel) { it.selectedIds == setOf(1L, 3L) }
        fixture.messages.clear()
        viewModel.resetSelectedWatched()
        awaitUi(viewModel) {
            it.selectedIds.isEmpty() &&
                it.items.first { item -> item.id == 1L }.positionMs == 0L &&
                it.items.first { item -> item.id == 1L }.lastPlayedAt == null
        }
        assertTrue(fixture.messages.isEmpty())

        fixture.mediaDao.setItems(
            fixture.mediaDao.currentItems().map { item ->
                if (item.id == 3L) item.copy(durationMs = 0L) else item
            },
        )
        awaitUi(viewModel) { it.items.first { item -> item.id == 3L }.durationMs == 0L }
        viewModel.toggleSelection(3L)
        awaitUi(viewModel) { it.selectedIds == setOf(3L) }
        fixture.messages.clear()
        viewModel.markSelectedWatched()
        awaitUi(viewModel) { it.selectedIds == setOf(3L) && it.selectionMode }
        assertEquals(
            listOf<FolderMessage>(FolderMessage.LocalizedInfo(R.string.folder_mark_watched_unknown_duration)),
            fixture.messages,
        )
    }

    @Test
    fun remove_selected_media_removes_items_and_reports_failure() = withFixture { fixture ->
        val viewModel = fixture.viewModel
        awaitUi(viewModel) { it.folder != null && !it.isLoading }

        viewModel.toggleSelection(1L)
        viewModel.toggleSelection(2L)
        awaitUi(viewModel) { it.selectedIds == setOf(1L, 2L) }
        fixture.messages.clear()
        viewModel.removeSelectedMedia()
        awaitUi(viewModel) {
            it.selectedIds.isEmpty() &&
                !it.selectionMode &&
                it.items.ids() == listOf(3L)
        }
        assertTrue("可撤销成功提示由基座全局提示发出，目录页不再自建提示", fixture.messages.isEmpty())
        assertTrue(fixture.mediaDao.currentItems().none { item -> item.id == 1L || item.id == 2L })

        viewModel.toggleSelection(3L)
        awaitUi(viewModel) { it.selectedIds == setOf(3L) }
        fixture.mediaDao.deleteFailure = IllegalStateException("db locked")
        fixture.messages.clear()
        viewModel.removeSelectedMedia()
        awaitUi(viewModel) { it.selectedIds == setOf(3L) && it.selectionMode }
        assertEquals(
            listOf<FolderMessage>(FolderMessage.LocalizedInfo(R.string.folder_removal_failed)),
            fixture.messages,
        )
        fixture.mediaDao.deleteFailure = null
    }

    @Test
    fun removal_keeps_subtitle_and_lyrics_associations_available() = withFixture(
        FixtureSetup(
            subtitleAssociations = mapOf(
                "content://media/1" to SubtitleAssociation(
                    uri = "content://subtitles/1.srt",
                    mimeType = "application/x-subrip",
                    language = "zh",
                    label = "中文",
                ),
            ),
            lyricsAssociations = mapOf("content://media/1" to "content://lyrics/1.lrc"),
        ),
    ) { fixture ->
        val viewModel = fixture.viewModel
        awaitUi(viewModel) { it.folder != null && !it.isLoading }

        viewModel.toggleSelection(1L)
        awaitUi(viewModel) { it.selectedIds == setOf(1L) }
        fixture.messages.clear()
        viewModel.removeSelectedMedia()
        awaitUi(viewModel) { it.items.ids() == listOf(2L, 3L) }
        assertTrue(fixture.messages.isEmpty())
        assertEquals(
            "content://subtitles/1.srt",
            fixture.subtitleStore.associations["content://media/1"]?.uri,
        )
        assertEquals(
            "content://lyrics/1.lrc",
            fixture.lyricsStore.associations["content://media/1"],
        )
    }

    @Test
    fun title_editor_and_tag_dialog_track_selection_state() = withFixture { fixture ->
        val viewModel = fixture.viewModel
        awaitUi(viewModel) { it.folder != null && !it.isLoading }
        verifyTitleEditorTrackSelection(viewModel, fixture)
        verifyTagDialogTrackSelection(viewModel, fixture)
    }

    private suspend fun TestScope.verifyTitleEditorTrackSelection(
        viewModel: FolderViewModel,
        fixture: Fixture,
    ) {
        viewModel.openTitleEditor()
        assertFalse(viewModel.titleEditState.value.visible)
        viewModel.toggleSelection(1L)
        awaitUi(viewModel) { it.selectedIds == setOf(1L) }
        viewModel.openTitleEditor()
        assertEquals(1L, viewModel.titleEditState.value.mediaId)
        assertEquals("Alpha", viewModel.titleEditState.value.initialTitle)
        assertTrue(viewModel.titleEditState.value.visible)

        viewModel.renameMediaTitle("   ")
        assertEquals(FolderTitleError.EMPTY, viewModel.titleEditState.value.error)
        assertTrue(viewModel.titleEditState.value.visible)
        viewModel.clearTitleEditError()
        assertNull(viewModel.titleEditState.value.error)

        fixture.messages.clear()
        viewModel.renameMediaTitle("  New Alpha  ")
        awaitUi(viewModel) {
            it.selectedIds.isEmpty() &&
                !it.selectionMode &&
                it.items.first { item -> item.id == 1L }.title == "New Alpha"
        }
        assertFalse(viewModel.titleEditState.value.visible)
        assertEquals(
            listOf<FolderMessage>(FolderMessage.LocalizedInfo(R.string.folder_title_renamed)),
            fixture.messages,
        )

        viewModel.toggleSelection(1L)
        viewModel.toggleSelection(2L)
        awaitUi(viewModel) { it.selectedIds == setOf(1L, 2L) }
        viewModel.openTitleEditor()
        assertFalse(viewModel.titleEditState.value.visible)
    }

    private suspend fun TestScope.verifyTagDialogTrackSelection(
        viewModel: FolderViewModel,
        fixture: Fixture,
    ) {
        viewModel.clearSelection()
        awaitUi(viewModel) { it.selectedIds.isEmpty() }
        viewModel.toggleSelection(3L)
        awaitUi(viewModel) { it.selectedIds == setOf(3L) }
        viewModel.openTagDialog()
        advanceUntilIdle()
        assertTrue(viewModel.tagState.value.visible)
        assertEquals(listOf(3L), viewModel.tagState.value.selectedMediaIds)
        assertFalse(viewModel.tagState.value.loading)

        viewModel.toggleTagForSelected(5L)
        advanceUntilIdle()
        assertTrue(viewModel.tagState.value.tagIdsByMedia[3L]?.contains(5L) == true)

        var createError: FolderTagError? = FolderTagError.CREATE_FAILED
        viewModel.createTagForSelected(" 新标签 ") { error -> createError = error }
        advanceUntilIdle()
        assertNull(createError)
        val createdTag = fixture.tagDao.currentTags().first { tag -> tag.name == "新标签" }
        assertTrue(viewModel.tagState.value.tagIdsByMedia[3L]?.contains(createdTag.id) == true)

        viewModel.clearSelection()
        awaitUi(viewModel) { it.selectedIds.isEmpty() }
        assertFalse(viewModel.tagState.value.visible)
        assertTrue(viewModel.tagState.value.selectedMediaIds.isEmpty())

        viewModel.openTagDialog()
        assertFalse(viewModel.tagState.value.visible)
        viewModel.openTagDialogForMedia(2L)
        assertTrue(viewModel.tagState.value.visible)
        assertEquals(listOf(2L), viewModel.tagState.value.selectedMediaIds)
        viewModel.dismissTagDialog()
        assertFalse(viewModel.tagState.value.visible)
    }

    @Test
    fun post_info_message_emits_to_message_stream() = withFixture { fixture ->
        fixture.viewModel.postInfoMessage("已导出播放列表")
        assertEquals(listOf<FolderMessage>(FolderMessage.Info("已导出播放列表")), fixture.messages)
    }

    @Test
    fun hiding_or_removing_last_direct_media_stays_in_current_directory_with_consistent_helpers() = withFixture { fixture ->
        val viewModel = fixture.viewModel
        awaitUi(viewModel) { it.folder != null && !it.isLoading }

        viewModel.openDirectory("Season")
        awaitUi(viewModel) { it.currentPath == "Season" && it.items.ids() == listOf(4L) }
        viewModel.hideMedia(4L)
        val seasonAfterHide = awaitUi(viewModel) {
            it.currentPath == "Season" && it.items.isEmpty() && it.mediaInDirectoryCount == 0
        }
        assertEquals(listOf("Season/Extras"), seasonAfterHide.subfolders.map { it.path })
        assertEquals(4, seasonAfterHide.totalMediaCount)
        assertFalse(
            "子目录仍有媒体时不得判定当前目录为空态",
            isFolderDirectoryEmpty(
                subfolderCount = seasonAfterHide.subfolders.size,
                itemCount = seasonAfterHide.items.size,
                directMediaCount = seasonAfterHide.mediaInDirectoryCount,
                searchActive = seasonAfterHide.isSearchActive,
            ),
        )
        assertEquals("Season", folderDirectoryTitle("Movies", seasonAfterHide.currentPath))
        assertEquals(1, folderDirectoryMediaCount(seasonAfterHide.allItems, seasonAfterHide.currentPath))

        viewModel.openDirectory("Season/Extras")
        awaitUi(viewModel) { it.currentPath == "Season/Extras" && it.items.ids() == listOf(5L) }
        viewModel.removeMedia(5L)
        val extrasAfterRemove = awaitUi(viewModel) {
            it.currentPath == "Season/Extras" && it.items.isEmpty() && it.mediaInDirectoryCount == 0
        }
        assertEquals("Season/Extras", extrasAfterRemove.currentPath)
        assertTrue(extrasAfterRemove.subfolders.isEmpty())
        assertEquals(3, extrasAfterRemove.totalMediaCount)
        assertTrue(
            isFolderDirectoryEmpty(
                subfolderCount = extrasAfterRemove.subfolders.size,
                itemCount = extrasAfterRemove.items.size,
                directMediaCount = extrasAfterRemove.mediaInDirectoryCount,
                searchActive = extrasAfterRemove.isSearchActive,
            ),
        )
        assertEquals("Extras", folderDirectoryTitle("Movies", extrasAfterRemove.currentPath))
        assertEquals(0, folderDirectoryMediaCount(extrasAfterRemove.allItems, extrasAfterRemove.currentPath))
        assertEquals(
            "Movies",
            folderDirectoryTitle("Movies", ""),
        )
    }

    @Test
    fun hidden_count_tracks_current_directory_hidden_media_for_hidden_empty_state() = withFixture { fixture ->
        val initial = awaitUi(fixture.viewModel) {
            it.folder != null && !it.isLoading && it.hiddenCount == 1
        }
        assertEquals(
            "根目录直属隐藏条目计入 hiddenCount 供空目录区分全部媒体被隐藏",
            1,
            initial.hiddenCount,
        )
        fixture.viewModel.openDirectory("Season")
        val season = awaitUi(fixture.viewModel) {
            it.currentPath == "Season" && !it.isLoading && it.hiddenCount == 0
        }
        assertEquals("其他目录的隐藏条目不误报为当前目录隐藏", 0, season.hiddenCount)
        fixture.viewModel.hideMedia(4L)
        val seasonAfterHide = awaitUi(fixture.viewModel) {
            it.currentPath == "Season" && it.hiddenCount == 1
        }
        assertEquals("当前目录隐藏条目计入 hiddenCount", 1, seasonAfterHide.hiddenCount)
        fixture.mediaDao.setItems(
            fixture.mediaDao.currentItems().map { item ->
                if (item.id == 4L) item.copy(isHidden = false) else item
            },
        )
        awaitUi(fixture.viewModel) { it.currentPath == "Season" && it.hiddenCount == 0 }
        fixture.viewModel.navigateUp()
        awaitUi(fixture.viewModel) { it.currentPath.isEmpty() && it.hiddenCount == 1 }
        fixture.viewModel.hideMedia(2L)
        val afterHide = awaitUi(fixture.viewModel) {
            it.currentPath.isEmpty() && it.hiddenCount == 2
        }
        assertEquals(2, afterHide.hiddenCount)
        fixture.mediaDao.setItems(
            fixture.mediaDao.currentItems().map { item ->
                if (item.id == 2L) item.copy(isHidden = false) else item
            },
        )
        val afterUndo = awaitUi(fixture.viewModel) {
            it.currentPath.isEmpty() && it.hiddenCount == 1
        }
        assertEquals(1, afterUndo.hiddenCount)
    }

    @Test
    fun folder_empty_and_header_helpers_keep_title_count_and_list_consistent() = withFixture { fixture ->
        val state = awaitUi(fixture.viewModel) { it.folder != null && !it.isLoading }
        assertEquals("Movies", folderDirectoryTitle("Movies", ""))
        assertEquals("Season", folderDirectoryTitle("Movies", "Season"))
        assertEquals("Extras", folderDirectoryTitle("Movies", "Season/Extras"))
        assertEquals(5, folderDirectoryMediaCount(state.allItems, ""))
        assertEquals(2, folderDirectoryMediaCount(state.allItems, "Season"))
        assertEquals(1, folderDirectoryMediaCount(state.allItems, "Season/Extras"))
        assertTrue(isFolderDirectoryEmpty(0, 0, 0, searchActive = false))
        assertFalse(isFolderDirectoryEmpty(1, 0, 0, searchActive = false))
        assertFalse(isFolderDirectoryEmpty(0, 1, 0, searchActive = false))
        assertFalse(isFolderDirectoryEmpty(0, 0, 1, searchActive = false))
        assertFalse(isFolderDirectoryEmpty(0, 0, 0, searchActive = true))
    }
}
