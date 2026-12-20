/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、ApplicationProvider）、Room.inMemoryDatabaseBuilder、kotlinx.coroutines（CoroutineScope、ExperimentalCoroutinesApi、SupervisorJob、flow.first）、kotlinx-coroutines-test（TestDispatcher、UnconfinedTestDispatcher、runTest）与 testing（MainDispatcherRule、cancelAndJoinScope、cancelViewModelScopeAndJoin）；依赖主源码 data（ImportedFolderEntity、MediaAccessChecker、MediaAccessState、MediaItemDao、MediaItemEntity、MediaLibraryDatabase、MediaRepository、SubtitleAssociationStore、LyricsAssociationStore）、data.undo（UndoRepository、UndoResult、UndoSnapshotKind）、domain.MediaType、ui.settings（SettingsMissingMediaViewModel、MissingMediaOperationEvent）与 util.withAppLocale 及 R.string/R.plurals 资源
[OUTPUT]: 导出 SettingsMissingMediaViewModelTest（扫描发现失效媒体并直接清理产生撤销 offer、撤销真正恢复媒体行、清理失败发出 RemoveCompleted 且 isFailure = true 并保留待清理结果可重试、扫描异常发出 ScanFailed、权限不足中止标记 permissionRequired、clearScanOutcome 清除扫描结果，5 个用例）
[POS]: test/ui/settings 的失效媒体清理 ViewModel 集成测试（Robolectric 内存 Room + 真实仓库）。MainDispatcherRule 默认 StandardTestDispatcher 作 Main，测试体在 runTest 中执行，仓库外部作用域与视图模型 io 调度器注入共享 scheduler 的 UnconfinedTestDispatcher，经 state.first { !it.scanning / !it.removing } 等待真实 Room/IO 扫描与清理终态；用例结束先 cancelViewModelScopeAndJoin() 取消视图模型再 cancelAndJoinScope() 取消仓库外部作用域，@After 关闭数据库与清理偏好。锁定直接执行可撤销清理、RemoveCompleted.isFailure 失败标记、事务失败不留撤销记录与外挂关联/账本真实恢复。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.LyricsAssociationStore
import com.liyifan.oneframe.data.MediaAccessChecker
import com.liyifan.oneframe.data.MediaAccessState
import com.liyifan.oneframe.data.MediaItemDao
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.MediaLibraryDatabase
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.data.SubtitleAssociationStore
import com.liyifan.oneframe.data.undo.UndoRepository
import com.liyifan.oneframe.data.undo.UndoResult
import com.liyifan.oneframe.data.undo.UndoSnapshotKind
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.testing.MainDispatcherRule
import com.liyifan.oneframe.testing.cancelAndJoinScope
import com.liyifan.oneframe.testing.cancelViewModelScopeAndJoin
import com.liyifan.oneframe.ui.notice.AppNoticeTone
import com.liyifan.oneframe.util.withAppLocale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class SettingsMissingMediaViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class MissingAccessChecker(
        private val requiredAccess: Boolean = true,
    ) : MediaAccessChecker {
        override suspend fun check(item: MediaItemEntity): MediaAccessState = MediaAccessState.MISSING

        override fun hasRequiredAccess(): Boolean = requiredAccess
    }

    private lateinit var context: Context
    private lateinit var database: MediaLibraryDatabase
    private lateinit var undoRepository: UndoRepository
    private lateinit var subtitleStore: SubtitleAssociationStore
    private lateinit var lyricsStore: LyricsAssociationStore
    private lateinit var testDispatcher: TestDispatcher
    private lateinit var repositoryScope: CoroutineScope

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        clearAssociationPreferences()
        database = Room.inMemoryDatabaseBuilder(context, MediaLibraryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        testDispatcher = UnconfinedTestDispatcher(mainDispatcherRule.testDispatcher.scheduler)
        repositoryScope = CoroutineScope(SupervisorJob() + testDispatcher)
        undoRepository = UndoRepository(database)
        subtitleStore = SubtitleAssociationStore(context)
        lyricsStore = LyricsAssociationStore(context)
        val repository = createRepository(database.mediaItemDao(), MissingAccessChecker())
        undoRepository.registerSnapshotRestorer(UndoSnapshotKind.MEDIA_ASSOCIATIONS) { payload ->
            repository.restoreMediaAssociationsSnapshot(payload)
        }
    }

    @After
    fun tearDown() {
        database.close()
        clearAssociationPreferences()
    }

    private fun clearAssociationPreferences() {
        context.getSharedPreferences("subtitle_associations", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("lyrics_associations", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun createRepository(mediaItemDao: MediaItemDao, checker: MediaAccessChecker): MediaRepository = MediaRepository(
        folderDao = database.importedFolderDao(),
        mediaItemDao = mediaItemDao,
        externalScope = repositoryScope,
        subtitleAssociationStore = subtitleStore,
        lyricsAssociationStore = lyricsStore,
        tagDao = database.tagDao(),
        mediaAccessChecker = checker,
        resumeStateDao = database.mediaResumeStateDao(),
        associationDispatcher = testDispatcher,
    )

    private fun createViewModel(mediaRepository: MediaRepository?): SettingsMissingMediaViewModel = SettingsMissingMediaViewModel(
        context = context,
        mediaRepository = mediaRepository,
        undoRepositoryProvider = { undoRepository },
        ioDispatcher = testDispatcher,
    )

    private suspend fun seedItems(): List<Long> {
        val folderId = database.importedFolderDao().insert(
            ImportedFolderEntity(name = "Movies", sourcePath = "Movies", importedAt = 10L),
        )
        return listOf(
            database.mediaItemDao().insertAll(listOf(sampleItem(folderId, 1L, "ep1.mp4"))).single(),
            database.mediaItemDao().insertAll(listOf(sampleItem(folderId, 2L, "ep2.mp4"))).single(),
        )
    }

    private fun localized() = context.applicationContext.withAppLocale()

    @Test
    fun scan_then_direct_cleanup_posts_undo_offer_and_undo_restores_items() = runTest(mainDispatcherRule.testDispatcher) {
        val seeded = seedItems()
        val ids = seeded.sorted()
        val viewModel = createViewModel(createRepository(database.mediaItemDao(), MissingAccessChecker()))
        try {
            assertTrue(viewModel.startScan())
            viewModel.state.first { !it.scanning }

            val scanned = viewModel.state.value
            assertEquals(ids, scanned.pendingMissing?.missingIds.orEmpty().sorted())
            assertFalse(scanned.permissionRequired)
            assertEquals(
                localized().resources.getQuantityString(R.plurals.settings_missing_media_found_format, 2, 2),
                scanned.statusMessage,
            )

            assertTrue(viewModel.removeMissing())
            viewModel.state.first { !it.removing }

            val cleaned = viewModel.state.value
            assertNull(cleaned.pendingMissing)
            assertNull(cleaned.statusMessage)
            assertTrue("成功不额外发结果事件，由撤销提示承接", cleaned.events.isEmpty())
            assertTrue(database.mediaItemDao().getAll().isEmpty())
            val offer = requireNotNull(undoRepository.pendingRecovery())
            assertEquals(
                localized().resources.getQuantityString(R.plurals.settings_missing_media_removed_format, 2, 2),
                offer.summary,
            )

            assertEquals(UndoResult.Restored, undoRepository.undo(offer.id))
            assertEquals(ids, database.mediaItemDao().getAll().map { it.id }.sorted())
        } finally {
            viewModel.cancelViewModelScopeAndJoin()
            repositoryScope.cancelAndJoinScope()
        }
    }

    @Test
    fun cleanup_failure_emits_remove_completed_with_is_failure_and_keeps_pending_result() = runTest(mainDispatcherRule.testDispatcher) {
        val seeded = seedItems()
        val failingDao = object : MediaItemDao by database.mediaItemDao() {
            override suspend fun deleteByIds(ids: List<Long>): Int = error("delete failure")
        }
        val viewModel = createViewModel(createRepository(failingDao, MissingAccessChecker()))
        try {
            viewModel.startScan()
            viewModel.state.first { !it.scanning }
            assertTrue(viewModel.removeMissing())
            viewModel.state.first { !it.removing }

            val state = viewModel.state.value
            assertEquals("失败保留待清理结果供重试", seeded.sorted(), state.pendingMissing?.missingIds.orEmpty().sorted())
            val event = state.events.single()
            assertTrue(event is MissingMediaOperationEvent.RemoveCompleted)
            val completed = event as MissingMediaOperationEvent.RemoveCompleted
            assertEquals(localized().getString(R.string.settings_missing_media_remove_failed), completed.message)
            assertTrue("清理失败事件必须带 isFailure = true", completed.isFailure)
            val notice = settingsOperationNotice(
                "settings-missing-remove",
                SettingsOperationEvent(id = completed.id, message = completed.message, isFailure = completed.isFailure),
            )
            assertEquals(AppNoticeTone.DANGER, notice.tone)
            assertEquals(seeded.sorted(), database.mediaItemDao().getAll().map { it.id }.sorted())
            assertTrue(undoRepository.pendingRecoveries(limit = 10).isEmpty())
        } finally {
            viewModel.cancelViewModelScopeAndJoin()
            repositoryScope.cancelAndJoinScope()
        }
    }

    @Test
    fun scan_exception_emits_scan_failed_event() = runTest(mainDispatcherRule.testDispatcher) {
        val failingDao = object : MediaItemDao by database.mediaItemDao() {
            override suspend fun getAll(): List<MediaItemEntity> = error("scan failure")
        }
        val viewModel = createViewModel(createRepository(failingDao, MissingAccessChecker()))
        try {
            viewModel.startScan()
            viewModel.state.first { !it.scanning }

            val state = viewModel.state.value
            val event = state.events.single()
            assertTrue(event is MissingMediaOperationEvent.ScanFailed)
            val failed = event as MissingMediaOperationEvent.ScanFailed
            assertEquals(localized().getString(R.string.settings_missing_media_scan_failed), failed.message)
            assertNull(state.pendingMissing)
            assertFalse(viewModel.removeMissing())
        } finally {
            viewModel.cancelViewModelScopeAndJoin()
            repositoryScope.cancelAndJoinScope()
        }
    }

    @Test
    fun scan_without_permission_aborts_and_marks_permission_required() = runTest(mainDispatcherRule.testDispatcher) {
        seedItems()
        val viewModel = createViewModel(createRepository(database.mediaItemDao(), MissingAccessChecker(requiredAccess = false)))
        try {
            viewModel.startScan()
            viewModel.state.first { !it.scanning }

            val state = viewModel.state.value
            assertNull(state.pendingMissing)
            assertTrue(state.permissionRequired)
            assertEquals(localized().getString(R.string.settings_missing_media_permission), state.statusMessage)
            assertTrue(state.events.isEmpty())
            assertEquals(2, database.mediaItemDao().getAll().size)
        } finally {
            viewModel.cancelViewModelScopeAndJoin()
            repositoryScope.cancelAndJoinScope()
        }
    }

    @Test
    fun clear_scan_outcome_clears_pending_and_status_after_permission_change() = runTest(mainDispatcherRule.testDispatcher) {
        seedItems()
        val viewModel = createViewModel(createRepository(database.mediaItemDao(), MissingAccessChecker()))
        try {
            viewModel.startScan()
            viewModel.state.first { !it.scanning }
            assertTrue(viewModel.state.value.pendingMissing != null)

            viewModel.clearScanOutcome()

            val state = viewModel.state.value
            assertNull(state.pendingMissing)
            assertNull(state.statusMessage)
            assertFalse(state.permissionRequired)
        } finally {
            viewModel.cancelViewModelScopeAndJoin()
            repositoryScope.cancelAndJoinScope()
        }
    }
}

private fun sampleItem(folderId: Long, id: Long, relativePath: String): MediaItemEntity = MediaItemEntity(
    folderId = folderId,
    uri = "content://media/$id",
    title = "Item $id",
    fileName = relativePath,
    mediaType = MediaType.VIDEO,
    durationMs = 60_000L,
    sizeBytes = 1_024L,
    relativePath = relativePath,
    parentPath = "",
    addedAt = 100L,
)
