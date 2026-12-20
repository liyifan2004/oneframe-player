/*
[INPUT]: 依赖 JUnit 4、java.io.File、kotlinx.coroutines（CompletableDeferred、CoroutineScope、SupervisorJob、flow.first、ExperimentalCoroutinesApi）、kotlinx-coroutines-test（TestScope、UnconfinedTestDispatcher、advanceUntilIdle、runCurrent、runTest）、同包 HomeViewModel/HomeUiState/HomeMessage/HomeUndoAction、data.MediaRepository/MediaItemDao/ImportedFolderEntity/TagEntity/MediaTagCrossRef/SubtitleAssociationAccess/LyricsAssociationAccess/MediaStoreScanResult、domain.MediaType/MediaCandidate/MediaScanProgress/MediaScanProgressPolicy/MediaScanStage/SubtitleAssociation、util.AppLog/AppLogWriter、R.string/R.plurals 与 testing 的 MainDispatcherRule/Fake 存储/cancelAndJoinScope/cancelViewModelScopeAndJoin
[OUTPUT]: 导出 HomeViewModelTest（首页聚合统计与继续观看卡片、含隐藏条目与全隐藏文件夹的确认媒体数、文件夹重命名、合并文件夹走可逆路径且成功不写页面消息仅空结果提示、删除与撤销恢复、清空最近播放与清空失败文案、重扫分类权限缺失提示、重扫进度与取消状态、扫描为空时移除全部已有条目并区分空文件夹无媒体、新增/移除汇总与中英资源校验、外挂关联写回失败如实提示，19 个用例）
[POS]: ui/home ViewModel 的 JVM 单元测试，使用内存 Fake DAO 与外挂关联存储验证首页派生状态（计算与 IO 调度器及仓库外部作用域注入共享 scheduler 的 UnconfinedTestDispatcher，等待 Ready）与文件夹写操作消息状态机；MainDispatcherRule 默认 StandardTestDispatcher 作 Main，用例在 runTest 中执行，夹具统一登记视图模型与外部作用域并在 finally 中先 cancelViewModelScopeAndJoin() 再 cancelAndJoinScope() 释放；重命名失败只回调弹窗、不写入全局消息；FolderSummary.mediaCount 汇总可见与隐藏条目，全隐藏文件夹确认数不为 0；文件夹移除后按 undoFolderId 定向撤销恢复目录、条目、进度/收藏、标签与字幕/歌词关联，连续移除多个文件夹时互不覆盖，路径冲突时记录 AppLog 并提示撤销失败；无撤销仓库时清空最近播放回退直接清空并输出资源化成功消息；重扫经 onProgress 上报实时进度、取消立即清空状态并汇总新增与移除数量；扫描结果为空时已有条目全部作为失效项移除并反馈移除数，原本无条目才提示无媒体。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.home

import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.LyricsAssociationAccess
import com.liyifan.oneframe.data.MediaItemDao
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.data.MediaStoreScanResult
import com.liyifan.oneframe.data.MediaTagCrossRef
import com.liyifan.oneframe.data.SubtitleAssociationAccess
import com.liyifan.oneframe.data.TagEntity
import com.liyifan.oneframe.domain.MediaCandidate
import com.liyifan.oneframe.domain.MediaScanProgress
import com.liyifan.oneframe.domain.MediaScanProgressPolicy
import com.liyifan.oneframe.domain.MediaScanStage
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.SubtitleAssociation
import com.liyifan.oneframe.testing.FakeImportedFolderDao
import com.liyifan.oneframe.testing.FakeMediaItemDao
import com.liyifan.oneframe.testing.FakeTagDao
import com.liyifan.oneframe.testing.MainDispatcherRule
import com.liyifan.oneframe.testing.cancelAndJoinScope
import com.liyifan.oneframe.testing.cancelViewModelScopeAndJoin
import com.liyifan.oneframe.testing.makeMediaItem
import com.liyifan.oneframe.util.AppLog
import com.liyifan.oneframe.util.AppLogWriter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val trackedViewModels = mutableListOf<HomeViewModel>()
    private val trackedScopes = mutableListOf<CoroutineScope>()

    private val dispatcherScheduler get() = mainDispatcherRule.testDispatcher.scheduler

    private fun runHomeTest(body: suspend TestScope.() -> Unit) = runTest(mainDispatcherRule.testDispatcher) {
        try {
            body()
        } finally {
            releaseFixtures()
        }
    }

    private suspend fun releaseFixtures() {
        trackedViewModels.forEach { viewModel -> viewModel.cancelViewModelScopeAndJoin() }
        trackedScopes.forEach { scope -> scope.cancelAndJoinScope() }
        trackedViewModels.clear()
        trackedScopes.clear()
    }

    private class FakeSubtitleStore(
        initial: Map<String, SubtitleAssociation> = emptyMap(),
    ) : SubtitleAssociationAccess {
        val associations: MutableMap<String, SubtitleAssociation> = initial.toMutableMap()
        var rejectPut: Boolean = false

        override fun get(mediaUri: String): SubtitleAssociation? = associations[mediaUri]

        override fun put(mediaUri: String, association: SubtitleAssociation): Boolean {
            if (rejectPut) return false
            associations[mediaUri] = association
            return true
        }

        override fun remove(mediaUri: String) {
            associations.remove(mediaUri)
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

        override fun remove(mediaUri: String) {
            associations.remove(mediaUri)
        }

        override fun removeAll(mediaUris: Collection<String>) {
            mediaUris.forEach { uri -> associations.remove(uri) }
        }
    }

    private data class Fixture(
        val viewModel: HomeViewModel,
        val folderDao: FakeImportedFolderDao,
        val mediaDao: FakeMediaItemDao,
        val repository: MediaRepository,
        val tagDao: FakeTagDao,
        val subtitleStore: FakeSubtitleStore,
        val lyricsStore: FakeLyricsStore,
    )

    private fun createFixture(
        hasMediaTypeAccess: (MediaType) -> Boolean = { true },
        scanMediaStore: (suspend ((MediaScanProgress) -> Unit) -> MediaStoreScanResult)? = null,
        tagDao: FakeTagDao = FakeTagDao(),
        subtitleStore: FakeSubtitleStore = FakeSubtitleStore(),
        lyricsStore: FakeLyricsStore = FakeLyricsStore(),
        mediaDaoWrapper: (FakeMediaItemDao) -> MediaItemDao = { it },
    ): Fixture {
        val mediaDao = FakeMediaItemDao(
            initial = listOf(
                makeMediaItem(
                    id = 1L,
                    folderId = 1L,
                    title = "Episode 1",
                    fileName = "ep1.mp4",
                    mediaType = MediaType.VIDEO,
                    relativePath = "ep1.mp4",
                    positionMs = 10_000L,
                    durationMs = 60_000L,
                    lastPlayedAt = 200L,
                    sizeBytes = 1_000L,
                ),
                makeMediaItem(
                    id = 2L,
                    folderId = 1L,
                    title = "Episode 2",
                    fileName = "ep2.mp4",
                    mediaType = MediaType.VIDEO,
                    relativePath = "ep2.mp4",
                    durationMs = 60_000L,
                    lastPlayedAt = 100L,
                    sizeBytes = 2_000L,
                ),
                makeMediaItem(
                    id = 3L,
                    folderId = 1L,
                    title = "Theme",
                    fileName = "theme.mp3",
                    mediaType = MediaType.AUDIO,
                    relativePath = "Music/theme.mp3",
                    parentPath = "Music",
                    sizeBytes = 500L,
                ),
                makeMediaItem(
                    id = 4L,
                    folderId = 1L,
                    title = "Favorite",
                    fileName = "fav.mp4",
                    mediaType = MediaType.VIDEO,
                    relativePath = "fav.mp4",
                    isFavorite = true,
                    sizeBytes = 1_500L,
                ),
            ),
        )
        val folderDao = FakeImportedFolderDao(
            initial = listOf(
                ImportedFolderEntity(id = 1L, name = "Show", sourcePath = "Show", importedAt = 1L),
            ),
            mediaDao = mediaDao,
        )
        val testDispatcher = UnconfinedTestDispatcher(dispatcherScheduler)
        val externalScope = CoroutineScope(SupervisorJob() + testDispatcher)
        val repository = MediaRepository(
            folderDao = folderDao,
            mediaItemDao = mediaDaoWrapper(mediaDao),
            externalScope = externalScope,
            subtitleAssociationStore = subtitleStore,
            lyricsAssociationStore = lyricsStore,
            tagDao = tagDao,
            associationDispatcher = testDispatcher,
        )
        val viewModel = HomeViewModel(
            repository = repository,
            hasMediaPermission = { true },
            hasMediaTypeAccess = hasMediaTypeAccess,
            scanMediaStore = scanMediaStore,
            computationDispatcher = testDispatcher,
            ioDispatcher = testDispatcher,
        )
        trackedScopes += externalScope
        trackedViewModels += viewModel
        return Fixture(
            viewModel = viewModel,
            folderDao = folderDao,
            mediaDao = mediaDao,
            repository = repository,
            tagDao = tagDao,
            subtitleStore = subtitleStore,
            lyricsStore = lyricsStore,
        )
    }

    @Test
    fun builds_ready_state_with_folder_counts_and_continue_card() = runHomeTest {
        val fixture = createFixture()
        val ready = fixture.viewModel.uiState.first { it is HomeUiState.Ready } as HomeUiState.Ready

        assertEquals(4, ready.totalMediaCount)
        val summary = ready.folders.single()
        assertEquals("Show", summary.folder.name)
        assertEquals(3, summary.videoCount)
        assertEquals(1, summary.audioCount)
        assertEquals(1, summary.subfolderCount)
        assertEquals(5_000L, summary.totalSizeBytes)
        assertEquals(3, summary.coverItems.size)
        assertEquals(listOf(1L, 2L), ready.recentlyPlayed.map { it.id })
        assertEquals(listOf(4L), ready.favorites.map { it.id })
        assertEquals(1L, ready.continueCard?.primaryItem?.id)
        assertTrue(ready.continueCard?.isResume == true)
    }

    @Test
    fun rename_folder_emits_success_or_validation_message() = runHomeTest {
        val fixture = createFixture()
        val viewModel = fixture.viewModel

        var result: HomeMessage? = null
        var invocations = 0
        viewModel.renameFolder(1L, "  New Name  ") {
            invocations++
            result = it
        }
        advanceUntilIdle()
        assertEquals(1, invocations)
        assertNull(result)
        assertEquals("New Name", fixture.folderDao.currentFolders().single().name)
        assertEquals(R.string.home_rename_success_format, viewModel.rescanState.value.message?.resId)
        viewModel.consumeRescanMessage()
        assertNull(viewModel.rescanState.value.message)

        viewModel.renameFolder(1L, "   ") { result = it }
        advanceUntilIdle()
        assertEquals(R.string.folder_alias_error_empty, result?.resId)
        assertNull(viewModel.rescanState.value.message)
    }

    @Test
    fun merge_folders_into_parent_uses_reversible_path_and_leaves_success_feedback_to_undo_base() = runHomeTest {
        val fixture = createFixture()
        fixture.folderDao.insert(ImportedFolderEntity(name = "A", sourcePath = "Show/A", importedAt = 2L))
        fixture.folderDao.insert(ImportedFolderEntity(name = "B", sourcePath = "Show/B", importedAt = 3L))

        fixture.viewModel.mergeFoldersIntoParent("Show")
        advanceUntilIdle()

        assertEquals(
            listOf("Show"),
            fixture.folderDao.currentFolders().map { folder -> folder.sourcePath },
        )
        assertNull(
            "合并成功不写页面消息，撤销提示由撤销基座经全局提示宿主发出",
            fixture.viewModel.rescanState.value.message,
        )

        fixture.viewModel.mergeFoldersIntoParent("Show")
        advanceUntilIdle()

        assertEquals(
            R.string.home_folder_operation_empty,
            fixture.viewModel.rescanState.value.message?.resId,
        )
    }

    @Test
    fun rescan_reports_permission_required_when_existing_media_type_is_not_readable() = runHomeTest {
        val fixture = createFixture(
            hasMediaTypeAccess = { mediaType -> mediaType != MediaType.AUDIO },
            scanMediaStore = { _ -> error("permission check must run before scanning") },
        )
        fixture.viewModel.rescanFolder(1L)
        advanceUntilIdle()
        val state = fixture.viewModel.rescanState.value
        assertEquals(R.string.home_rescan_permission_required, state.message?.resId)
        assertEquals(true, state.message?.openSettingsAction)
        assertNull(state.scanningFolderId)
    }

    @Test
    fun rescan_reports_permission_required_when_scanner_skips_denied_media_type() = runHomeTest {
        val fixture = createFixture(
            scanMediaStore = { _ ->
                MediaStoreScanResult(
                    candidates = emptyList(),
                    deniedMediaTypes = setOf(MediaType.AUDIO),
                )
            },
        )
        fixture.viewModel.rescanFolder(1L)
        advanceUntilIdle()
        val state = fixture.viewModel.rescanState.value
        assertEquals(R.string.home_rescan_permission_required, state.message?.resId)
        assertEquals(true, state.message?.openSettingsAction)
        assertNull(state.scanningFolderId)
    }

    @Test
    fun rescan_permission_check_only_flags_denied_types_needed_by_folder() {
        assertEquals(
            true,
            rescanRequiresMissingPermission(
                existingMediaTypes = setOf(MediaType.AUDIO),
                deniedMediaTypes = setOf(MediaType.AUDIO),
            ),
        )
        assertEquals(
            true,
            rescanRequiresMissingPermission(
                existingMediaTypes = emptySet(),
                deniedMediaTypes = setOf(MediaType.VIDEO),
            ),
        )
        assertEquals(
            false,
            rescanRequiresMissingPermission(
                existingMediaTypes = setOf(MediaType.AUDIO),
                deniedMediaTypes = setOf(MediaType.VIDEO),
            ),
        )
        assertEquals(
            false,
            rescanRequiresMissingPermission(
                existingMediaTypes = setOf(MediaType.AUDIO),
                deniedMediaTypes = emptySet(),
            ),
        )
    }

    @Test
    fun rescan_reports_progress_and_cancel_resets_state() = runHomeTest {
        val gate = CompletableDeferred<Unit>()
        val fixture = createFixture(
            scanMediaStore = { onProgress ->
                onProgress(MediaScanProgressPolicy.video(50))
                gate.await()
                MediaStoreScanResult(candidates = emptyList())
            },
        )
        fixture.viewModel.rescanFolder(1L)
        runCurrent()
        val scanning = fixture.viewModel.rescanState.value
        assertEquals(1L, scanning.scanningFolderId)
        assertEquals(MediaScanProgress(MediaScanStage.VIDEO, 50), scanning.scanProgress)
        assertNull(scanning.message)

        fixture.viewModel.cancelRescan()
        val cancelled = fixture.viewModel.rescanState.value
        assertNull(cancelled.scanningFolderId)
        assertNull(cancelled.scanProgress)
        assertEquals(R.string.home_rescan_cancelled, cancelled.message?.resId)

        gate.complete(Unit)
        advanceUntilIdle()
        val after = fixture.viewModel.rescanState.value
        assertNull(after.scanningFolderId)
        assertNull(after.scanProgress)
        assertEquals(R.string.home_rescan_cancelled, after.message?.resId)
    }

    @Test
    fun rescan_summarizes_added_and_removed_counts() = runHomeTest {
        fun candidate(uri: String, fileName: String) = MediaCandidate(
            uri = uri,
            fileName = fileName,
            title = fileName.substringBeforeLast('.'),
            directoryPath = "Show",
            mediaType = MediaType.VIDEO,
            durationMs = 60_000L,
            sizeBytes = 1_000L,
            dateModifiedMs = 1_000L,
        )
        val fixture = createFixture(
            scanMediaStore = { onProgress ->
                onProgress(MediaScanProgressPolicy.video(2))
                MediaStoreScanResult(
                    candidates = listOf(
                        candidate("content://media/1", "ep1.mp4"),
                        candidate("content://media/10", "ep3.mp4"),
                    ),
                )
            },
        )
        fixture.viewModel.rescanFolder(1L)
        advanceUntilIdle()
        val state = fixture.viewModel.rescanState.value
        assertNull(state.scanningFolderId)
        assertNull(state.scanProgress)
        val message = state.message
        assertNotNull(message)
        assertEquals(R.plurals.home_rescan_result_added_removed_format, message?.resId)
        assertEquals(listOf(1, 3), message?.args)
        assertEquals(1, message?.quantity)
        val remainingPaths = fixture.mediaDao.currentItems().map { it.relativePath }.toSet()
        assertEquals(setOf("ep1.mp4", "ep3.mp4"), remainingPaths)
    }

    @Test
    fun rescan_strings_cover_progress_removal_and_busy_reason_in_both_locales() {
        val workingDir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        val resDir = listOf(
            File(workingDir, "src/main/res"),
            File(workingDir, "app/src/main/res"),
        ).first { File(it, "values").isDirectory && File(it, "values-en").isDirectory }
        val zh = File(resDir, "values/strings_home.xml").readText(Charsets.UTF_8)
        val en = File(resDir, "values-en/strings_home.xml").readText(Charsets.UTF_8)
        listOf(
            "home_rescan_progress_format",
            "home_rescan_result_removed_format",
            "home_rescan_result_added_removed_format",
        ).forEach { key ->
            assertTrue("中文缺少复数资源 $key", zh.contains("name=\"$key\""))
            assertTrue("英文缺少复数资源 $key", en.contains("name=\"$key\""))
        }
        assertTrue(zh.contains("name=\"home_rescan_busy\"") && zh.contains("正在扫描其他文件夹"))
        assertTrue(en.contains("name=\"home_rescan_busy\"") && en.contains("Another folder is scanning"))
    }

    @Test
    fun delete_folder_and_clear_recently_played_update_storage() = runHomeTest {
        val fixture = createFixture()
        val viewModel = fixture.viewModel

        viewModel.clearRecentlyPlayed()
        advanceUntilIdle()
        assertTrue(fixture.mediaDao.currentItems().all { it.lastPlayedAt == null })

        viewModel.deleteFolder(1L)
        advanceUntilIdle()
        assertTrue(fixture.folderDao.currentFolders().isEmpty())
        assertTrue(fixture.mediaDao.currentItems().isEmpty())
    }

    @Test
    fun delete_folder_is_undoable_and_undo_restores_snapshot_with_tags_and_associations() = runHomeTest {
        val tagDao = FakeTagDao(
            initialTags = listOf(TagEntity(id = 1L, name = "Fav", createdAt = 1L)),
            initialRefs = listOf(MediaTagCrossRef(mediaId = 1L, tagId = 1L)),
        )
        val subtitle = SubtitleAssociation(
            uri = "content://subs/1.srt",
            mimeType = "application/x-subrip",
            language = "zh",
            label = "中文",
        )
        val fixture = createFixture(
            tagDao = tagDao,
            subtitleStore = FakeSubtitleStore(mapOf("content://media/1" to subtitle)),
            lyricsStore = FakeLyricsStore(mapOf("content://media/1" to "content://lyrics/1.lrc")),
        )
        fixture.mediaDao.setItems(
            fixture.mediaDao.currentItems().map { item ->
                if (item.id == 2L) item.copy(isHidden = true) else item
            },
        )
        val originalItems = fixture.mediaDao.currentItems()

        fixture.viewModel.deleteFolder(1L)
        advanceUntilIdle()

        assertTrue(fixture.folderDao.currentFolders().isEmpty())
        assertTrue(fixture.mediaDao.currentItems().isEmpty())
        assertTrue("移除文件夹需清理外挂字幕关联", fixture.subtitleStore.associations.isEmpty())
        assertTrue("移除文件夹需清理外挂歌词关联", fixture.lyricsStore.associations.isEmpty())
        val removedMessage = fixture.viewModel.rescanState.value.message
        assertEquals(R.string.home_delete_folder_success_format, removedMessage?.resId)
        assertEquals(listOf("Show"), removedMessage?.args)
        assertEquals(true, removedMessage?.undoable)
        assertEquals(HomeUndoAction.RESTORE_FOLDER, removedMessage?.undoAction)
        assertEquals(1L, removedMessage?.undoFolderId)

        // 模拟生产数据库对 media_tags 的级联删除，验证撤销会写回标签关联。
        tagDao.deleteCrossRefsByMedia(listOf(1L, 2L, 3L, 4L))
        fixture.viewModel.consumeRescanMessage()
        fixture.viewModel.undoRemovedFolder(1L)
        advanceUntilIdle()

        val restoredFolder = fixture.folderDao.currentFolders().single()
        assertEquals(1L, restoredFolder.id)
        assertEquals("Show", restoredFolder.name)
        assertEquals("Show", restoredFolder.sourcePath)
        val restoredItems = fixture.mediaDao.currentItems().associateBy { it.id }
        assertEquals(originalItems.associateBy { it.id }, restoredItems)
        assertEquals(10_000L, restoredItems.getValue(1L).positionMs)
        assertEquals(200L, restoredItems.getValue(1L).lastPlayedAt)
        assertTrue(restoredItems.getValue(4L).isFavorite)
        assertTrue(restoredItems.getValue(2L).isHidden)
        assertEquals(mapOf(1L to setOf(1L)), fixture.repository.tags.getTagIdsForMedia(listOf(1L)))
        assertEquals(subtitle, fixture.subtitleStore.associations["content://media/1"])
        assertEquals("content://lyrics/1.lrc", fixture.lyricsStore.associations["content://media/1"])
        val restoredMessage = fixture.viewModel.rescanState.value.message
        assertNotNull(restoredMessage)
        assertEquals(R.string.home_delete_folder_restore_success_format, restoredMessage?.resId)
        assertEquals(listOf("Show"), restoredMessage?.args)
        assertEquals(false, restoredMessage?.undoable)
    }

    @Test
    fun undo_removed_folder_reports_failure_and_logs_when_path_is_reoccupied() = runHomeTest {
        val fixture = createFixture()
        fixture.viewModel.deleteFolder(1L)
        advanceUntilIdle()
        fixture.folderDao.insert(
            ImportedFolderEntity(name = "Other", sourcePath = "Show", importedAt = 2L),
        )
        fixture.viewModel.consumeRescanMessage()
        val logs = mutableListOf<String>()
        AppLog.installWriterForTest(
            AppLogWriter { _, tag, message, _ -> logs += "$tag:$message" },
        )
        try {
            fixture.viewModel.undoRemovedFolder(1L)
            advanceUntilIdle()
        } finally {
            AppLog.installWriterForTest(null)
        }

        assertEquals(
            R.string.home_delete_folder_restore_failed,
            fixture.viewModel.rescanState.value.message?.resId,
        )
        assertEquals(listOf("Other"), fixture.folderDao.currentFolders().map { it.name })
        assertTrue(fixture.mediaDao.currentItems().isEmpty())
        assertTrue(
            "撤销写库失败必须记录 AppLog",
            logs.any { line -> line.contains("MediaRepository") && line.contains("恢复已移除文件夹失败") },
        )
    }

    @Test
    fun undo_removed_folder_reports_association_failure_instead_of_success() = runHomeTest {
        val subtitle = SubtitleAssociation(
            uri = "content://subs/1.srt",
            mimeType = "application/x-subrip",
            language = "zh",
            label = "中文",
        )
        val fixture = createFixture(
            subtitleStore = FakeSubtitleStore(mapOf("content://media/1" to subtitle)),
            lyricsStore = FakeLyricsStore(mapOf("content://media/1" to "content://lyrics/1.lrc")),
        )
        fixture.viewModel.deleteFolder(1L)
        advanceUntilIdle()
        assertEquals(
            R.string.home_delete_folder_success_format,
            fixture.viewModel.rescanState.value.message?.resId,
        )
        fixture.viewModel.consumeRescanMessage()
        fixture.subtitleStore.rejectPut = true
        fixture.viewModel.undoRemovedFolder(1L)
        advanceUntilIdle()

        val message = fixture.viewModel.rescanState.value.message
        assertNotNull(message)
        assertEquals(R.string.home_delete_folder_restore_association_failed, message?.resId)
        assertTrue(
            "关联写回失败不得发出恢复成功提示",
            message?.resId != R.string.home_delete_folder_restore_success_format &&
                message?.resId != R.string.home_delete_folder_restore_success_generic,
        )
        assertTrue("外挂关联写回失败不得恢复文件夹记录", fixture.folderDao.currentFolders().isEmpty())
        assertTrue("外挂关联写回失败不得恢复媒体条目", fixture.mediaDao.currentItems().isEmpty())
        assertTrue("外挂关联写回失败需回滚已写关联", fixture.subtitleStore.associations.isEmpty())
        assertTrue(fixture.lyricsStore.associations.isEmpty())
    }

    @Test
    fun removed_folder_undo_snapshots_are_keyed_by_folder_id() = runHomeTest {
        val fixture = createFixture()
        val secondId = fixture.folderDao.insert(
            ImportedFolderEntity(name = "Second", sourcePath = "Second", importedAt = 2L),
        )

        fixture.viewModel.deleteFolder(1L)
        advanceUntilIdle()
        val firstMessage = fixture.viewModel.rescanState.value.message
        assertEquals(R.string.home_delete_folder_success_format, firstMessage?.resId)
        assertEquals(1L, firstMessage?.undoFolderId)
        fixture.viewModel.deleteFolder(secondId)
        advanceUntilIdle()
        val secondMessage = fixture.viewModel.rescanState.value.message
        assertEquals(R.string.home_delete_folder_success_format, secondMessage?.resId)
        assertEquals(secondId, secondMessage?.undoFolderId)
        assertTrue(fixture.folderDao.currentFolders().isEmpty())

        // 旧提示条（folderId=1）与新提示条（folderId=2）各自按 id 恢复对应文件夹，互不覆盖。
        fixture.viewModel.undoRemovedFolder(1L)
        advanceUntilIdle()
        assertEquals(listOf("Show"), fixture.folderDao.currentFolders().map { it.name })
        fixture.viewModel.consumeRescanMessage()
        fixture.viewModel.undoRemovedFolder(secondId)
        advanceUntilIdle()
        assertEquals(setOf("Show", "Second"), fixture.folderDao.currentFolders().map { it.name }.toSet())
        val restoredMessage = fixture.viewModel.rescanState.value.message
        assertEquals(R.string.home_delete_folder_restore_success_format, restoredMessage?.resId)
        assertNull(restoredMessage?.undoFolderId)
    }

    @Test
    fun delete_folder_dialog_and_restore_strings_exist_in_both_languages() {
        val workingDir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        val resDir = listOf(
            File(workingDir, "src/main/res"),
            File(workingDir, "app/src/main/res"),
        ).first { File(it, "values").isDirectory && File(it, "values-en").isDirectory }
        val zh = File(resDir, "values/strings_home.xml").readText(Charsets.UTF_8)
        val en = File(resDir, "values-en/strings_home.xml").readText(Charsets.UTF_8)
        assertTrue(
            "中文移除确认文案需说明可在提示条中撤销",
            zh.contains("home_delete_folder_dialog_message") && zh.contains("可在提示条中撤销"),
        )
        assertTrue(
            "英文移除确认文案需说明可在提示条中撤销",
            en.contains("home_delete_folder_dialog_message") && en.contains("undo from the message bar"),
        )
        listOf(
            "home_delete_folder_restore_success_format",
            "home_delete_folder_restore_success_generic",
            "home_delete_folder_restore_failed",
            "home_delete_folder_restore_association_failed",
        ).forEach { key ->
            assertTrue("中文缺少 $key", zh.contains("name=\"$key\""))
            assertTrue("英文缺少 $key", en.contains("name=\"$key\""))
        }
    }

    @Test
    fun folder_summary_media_count_includes_hidden_items() = runHomeTest {
        val fixture = createFixture()
        fixture.mediaDao.setItems(
            fixture.mediaDao.currentItems() + makeMediaItem(
                id = 5L,
                folderId = 1L,
                title = "Hidden",
                fileName = "hidden.mp4",
                mediaType = MediaType.AUDIO,
                relativePath = "hidden.mp4",
                sizeBytes = 700L,
                isHidden = true,
            ),
        )
        val ready = fixture.viewModel.uiState.first { it is HomeUiState.Ready } as HomeUiState.Ready
        val summary = ready.folders.single()
        assertEquals("可见视频数保持排除隐藏条目", 3, summary.videoCount)
        assertEquals("可见音频数保持排除隐藏条目", 1, summary.audioCount)
        assertEquals("确认用媒体数包含隐藏条目", 5, summary.mediaCount)
        assertEquals("首页总媒体数保持可见条目口径", 4, ready.totalMediaCount)
    }

    @Test
    fun all_hidden_folder_keeps_nonzero_media_count() = runHomeTest {
        val fixture = createFixture()
        fixture.mediaDao.setItems(
            listOf(
                makeMediaItem(
                    id = 10L,
                    folderId = 1L,
                    title = "Hidden 1",
                    fileName = "hidden1.mp4",
                    mediaType = MediaType.VIDEO,
                    relativePath = "hidden1.mp4",
                    isHidden = true,
                ),
                makeMediaItem(
                    id = 11L,
                    folderId = 1L,
                    title = "Hidden 2",
                    fileName = "hidden2.mp3",
                    mediaType = MediaType.AUDIO,
                    relativePath = "hidden2.mp3",
                    isHidden = true,
                ),
            ),
        )
        val ready = fixture.viewModel.uiState.first { it is HomeUiState.Ready } as HomeUiState.Ready
        val summary = ready.folders.single()
        assertEquals(0, summary.videoCount)
        assertEquals(0, summary.audioCount)
        assertEquals("全隐藏文件夹的确认媒体数不得为 0", 2, summary.mediaCount)
    }

    @Test
    fun restore_recently_played_failure_strings_exist_in_both_languages() {
        val workingDir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        val resDir = listOf(
            File(workingDir, "src/main/res"),
            File(workingDir, "app/src/main/res"),
        ).first { File(it, "values").isDirectory && File(it, "values-en").isDirectory }
        val zh = File(resDir, "values/strings_home.xml").readText(Charsets.UTF_8)
        val en = File(resDir, "values-en/strings_home.xml").readText(Charsets.UTF_8)
        assertTrue(
            "中文恢复失败文案需与清空失败文案区分",
            zh.contains("<string name=\"home_restore_recently_played_failed\">恢复最近播放失败，请重试</string>") &&
                zh.contains("<string name=\"home_clear_recently_played_failed\">清空最近播放失败，请重试</string>"),
        )
        assertTrue(
            "英文恢复失败文案需与清空失败文案区分",
            en.contains("home_restore_recently_played_failed") &&
                en.contains("Could not restore recently played. Try again.") &&
                en.contains("Could not clear recently played. Try again."),
        )
        listOf("home_remove_folder_confirm", "home_remove_confirm").forEach { key ->
            assertTrue("中文缺少 $key", zh.contains("name=\"$key\""))
            assertTrue("英文缺少 $key", en.contains("name=\"$key\""))
        }
    }

    @Test
    fun rescan_removes_all_existing_items_when_scan_finds_no_media_and_empty_folder_reports_no_media() = runHomeTest {
        val fixture = createFixture(
            scanMediaStore = { _ -> MediaStoreScanResult(candidates = emptyList()) },
        )
        fixture.mediaDao.setItems(
            fixture.mediaDao.currentItems() + makeMediaItem(
                id = 5L,
                folderId = 1L,
                title = "Hidden",
                fileName = "hidden.mp4",
                mediaType = MediaType.VIDEO,
                relativePath = "hidden.mp4",
                durationMs = 60_000L,
                sizeBytes = 700L,
                isHidden = true,
            ),
        )

        fixture.viewModel.rescanFolder(1L)
        advanceUntilIdle()
        val state = fixture.viewModel.rescanState.value
        assertNull(state.scanningFolderId)
        assertNull(state.scanProgress)
        val message = state.message
        assertNotNull(message)
        assertEquals(R.plurals.home_rescan_result_removed_format, message?.resId)
        assertEquals(listOf(5), message?.args)
        assertEquals(5, message?.quantity)
        assertTrue("扫描为空时所有已有条目（含隐藏）都应移除", fixture.mediaDao.currentItems().isEmpty())

        fixture.viewModel.consumeRescanMessage()
        fixture.viewModel.rescanFolder(1L)
        advanceUntilIdle()
        assertEquals(
            "原本无条目的文件夹扫描为空仍提示未找到媒体",
            R.string.home_rescan_no_media,
            fixture.viewModel.rescanState.value.message?.resId,
        )
    }
}
