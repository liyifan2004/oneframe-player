/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、ApplicationProvider）、Room.inMemoryDatabaseBuilder、test/testing.KotlinSourceScanner、kotlinx.coroutines（CoroutineScope、Dispatchers、SupervisorJob、runBlocking）、主源码 data（MediaLibraryDatabase、MediaAssociationSnapshotCodec、MediaAssociationSnapshotEntry、MediaRepository、ImportedFolderEntity、MediaItemEntity、MediaResumeStateEntity、MediaTagCrossRef、TagEntity、MediaAccessPermissionPolicy 无关的 MediaItemDao、SubtitleAssociationStore、LyricsAssociationStore、SubtitleAssociationAccess、LyricsAssociationAccess）与 data.undo（UndoRepository、UndoResult、UndoSnapshotKind）及 domain（MediaTagPair、MediaType、SubtitleAssociation）
[OUTPUT]: 导出 MediaRepositoryMissingMediaUndoTest（失效媒体清理一次捕获并撤销恢复媒体行/标签关联/恢复账本前像与新增行/外挂字幕与歌词关联及自动匹配关闭标记、两次清理各自独立撤销且重复撤销幂等（含自定义 action 写入撤销日志）、删除注入失败事务回滚且无撤销记录、删库后 undo_log 写入失败回滚且外挂关联保持完整、无条目时不写撤销记录、关联快照编解码往返与非法载荷拒绝、外挂关联清理先于缩略图删除顺序门禁、可逆移除 applyRemoved 先记账后删缩略图顺序门禁、外部清理失败不影响已提交结果与撤销记录，9 个用例）
[POS]: test/data 的失效媒体清理可逆性 Robolectric 单测。用真实内存 Room、真实 UndoRepository 与真实外挂关联存根验证 MediaRepository.removeMediaByIdsUndoable 的捕获、恢复与失败回滚语义。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.data.undo.UndoRepository
import com.liyifan.oneframe.data.undo.UndoResult
import com.liyifan.oneframe.data.undo.UndoSnapshotKind
import com.liyifan.oneframe.domain.MediaTagPair
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.SubtitleAssociation
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.util.AppLog
import com.liyifan.oneframe.util.AppLogWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class MediaRepositoryMissingMediaUndoTest {
    private class CleanupScenario {
        lateinit var first: MediaItemEntity
        lateinit var second: MediaItemEntity
        lateinit var untouched: MediaItemEntity
        var itemsBefore: List<MediaItemEntity> = emptyList()
        var tagRefsBefore: Set<MediaTagPair> = emptySet()
        var ledgerBefore: MediaResumeStateEntity? = null
        lateinit var subtitle: SubtitleAssociation
        lateinit var untouchedSubtitle: SubtitleAssociation
        var lyricsUri: String = ""
    }

    private lateinit var context: Context
    private lateinit var database: MediaLibraryDatabase
    private lateinit var undoRepository: UndoRepository
    private lateinit var subtitleStore: SubtitleAssociationStore
    private lateinit var lyricsStore: LyricsAssociationStore
    private lateinit var repository: MediaRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        clearAssociationPreferences()
        database = Room.inMemoryDatabaseBuilder(context, MediaLibraryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        undoRepository = UndoRepository(database)
        subtitleStore = SubtitleAssociationStore(context)
        lyricsStore = LyricsAssociationStore(context)
        repository = createRepository(database.mediaItemDao())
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

    private fun createRepository(
        mediaItemDao: MediaItemDao,
        subtitleAccess: SubtitleAssociationAccess = subtitleStore,
    ): MediaRepository = MediaRepository(
        folderDao = database.importedFolderDao(),
        mediaItemDao = mediaItemDao,
        externalScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
        subtitleAssociationStore = subtitleAccess,
        lyricsAssociationStore = lyricsStore,
        tagDao = database.tagDao(),
        resumeStateDao = database.mediaResumeStateDao(),
        associationDispatcher = Dispatchers.Unconfined,
    )

    private suspend fun seedItems(): CleanupScenario {
        val folderId = database.importedFolderDao().insert(
            ImportedFolderEntity(name = "Movies", sourcePath = "Movies", importedAt = 10L),
        )
        val first = database.insertItem(folderId, "content://media/1", "第一项", "ep1.mp4") {
            it.copy(positionMs = 12_000L, lastPlayedAt = 500L, isFavorite = true)
        }
        val second = database.insertItem(folderId, "content://media/2", "第二项", "ep2.mp4") {
            it.copy(isHidden = true)
        }
        val untouched = database.insertItem(folderId, "content://media/3", "保留项", "ep3.mp4")
        val tagId = database.tagDao().insertTag(TagEntity(name = "动作", createdAt = 1L))
        database.tagDao().insertCrossRefs(
            listOf(
                MediaTagCrossRef(mediaId = first.id, tagId = tagId),
                MediaTagCrossRef(mediaId = second.id, tagId = tagId),
            ),
        )
        return CleanupScenario().apply {
            this.first = first
            this.second = second
            this.untouched = untouched
        }
    }

    private suspend fun seedPreState(scenario: CleanupScenario): CleanupScenario {
        val staleLedger = MediaResumeStateEntity(
            pathKey = "Movies/ep1.mp4",
            positionMs = 3_000L,
            lastPlayedAt = 100L,
            isFavorite = false,
            isHidden = false,
            tagNames = "旧标签",
            updatedAt = 111L,
        )
        database.mediaResumeStateDao().upsert(staleLedger)
        val subtitle = SubtitleAssociation("content://subtitles/1.srt", "application/x-subrip", "zh", "中文")
        val untouchedSubtitle = SubtitleAssociation("content://subtitles/3.srt", "application/x-subrip", "en", "English")
        subtitleStore.put(scenario.first.uri, subtitle)
        subtitleStore.put(scenario.untouched.uri, untouchedSubtitle)
        subtitleStore.dismissAutoMatch(scenario.second.uri)
        lyricsStore.put(scenario.first.uri, "content://lyrics/1.lrc")
        lyricsStore.dismissAutoMatch(scenario.second.uri)
        scenario.itemsBefore = database.mediaItemDao().getAll().sortedBy { it.id }
        scenario.tagRefsBefore = database.tagDao().getCrossRefsForMedia(listOf(scenario.first.id, scenario.second.id)).toSet()
        scenario.ledgerBefore = database.mediaResumeStateDao().getByPathKey("Movies/ep1.mp4")
        scenario.subtitle = subtitle
        scenario.untouchedSubtitle = untouchedSubtitle
        scenario.lyricsUri = "content://lyrics/1.lrc"
        return scenario
    }

    private suspend fun seedScenario(): CleanupScenario = seedPreState(seedItems())

    private suspend fun assertCleanupApplied(scenario: CleanupScenario) {
        assertEquals(listOf(scenario.untouched.id), database.mediaItemDao().getAll().map { it.id })
        assertTrue(database.tagDao().getCrossRefsForMedia(listOf(scenario.first.id, scenario.second.id)).isEmpty())
        val updatedLedger = requireNotNull(database.mediaResumeStateDao().getByPathKey("Movies/ep1.mp4"))
        assertEquals(12_000L, updatedLedger.positionMs)
        assertEquals(500L, updatedLedger.lastPlayedAt)
        assertEquals("动作", updatedLedger.tagNames)
        val insertedLedger = requireNotNull(database.mediaResumeStateDao().getByPathKey("Movies/ep2.mp4"))
        assertTrue(insertedLedger.isHidden)
        assertEquals("动作", insertedLedger.tagNames)
        assertNull(subtitleStore.get(scenario.first.uri))
        assertFalse(subtitleStore.isAutoMatchDismissed(scenario.second.uri))
        assertNull(lyricsStore.get(scenario.first.uri))
        assertFalse(lyricsStore.isAutoMatchDismissed(scenario.second.uri))
        assertEquals(scenario.untouchedSubtitle, subtitleStore.get(scenario.untouched.uri))
    }

    private suspend fun assertPreStateRestored(scenario: CleanupScenario) {
        assertEquals(scenario.itemsBefore, database.mediaItemDao().getAll().sortedBy { it.id })
        assertEquals(
            scenario.tagRefsBefore,
            database.tagDao().getCrossRefsForMedia(listOf(scenario.first.id, scenario.second.id)).toSet(),
        )
        assertEquals(scenario.ledgerBefore, database.mediaResumeStateDao().getByPathKey("Movies/ep1.mp4"))
        assertNull(database.mediaResumeStateDao().getByPathKey("Movies/ep2.mp4"))
        assertEquals(scenario.subtitle, subtitleStore.get(scenario.first.uri))
        assertTrue(subtitleStore.isAutoMatchDismissed(scenario.second.uri))
        assertEquals(scenario.lyricsUri, lyricsStore.get(scenario.first.uri))
        assertTrue(lyricsStore.isAutoMatchDismissed(scenario.second.uri))
        assertEquals(scenario.untouchedSubtitle, subtitleStore.get(scenario.untouched.uri))
    }

    @Test
    fun cleanup_captures_and_undo_restores_rows_tags_ledger_and_associations() = runBlocking {
        val scenario = seedScenario()
        val ids = listOf(scenario.first.id, scenario.second.id)

        val result = repository.removeMediaByIdsUndoable(undoRepository, ids, "已清理 2 个失效条目")

        assertEquals(2, result.requestedCount)
        assertEquals(2, result.removedCount)
        assertCleanupApplied(scenario)
        val offer = requireNotNull(undoRepository.pendingRecovery())
        assertEquals("已清理 2 个失效条目", offer.summary)
        assertEquals(MediaRepository.ACTION_REMOVE_MISSING_MEDIA, database.undoLogDao().getById(offer.id)?.action)

        assertEquals(UndoResult.Restored, undoRepository.undo(offer.id))

        assertPreStateRestored(scenario)
        assertEquals(true, database.undoLogDao().getById(offer.id)?.restored)
    }

    @Test
    fun consecutive_cleanups_undo_independently_and_repeat_undo_is_idempotent() = runBlocking {
        val folderId = database.importedFolderDao().insert(
            ImportedFolderEntity(name = "Movies", sourcePath = "Movies", importedAt = 10L),
        )
        val first = database.insertItem(folderId, "content://media/1", "第一项", "ep1.mp4")
        val second = database.insertItem(folderId, "content://media/2", "第二项", "ep2.mp4")
        val third = database.insertItem(folderId, "content://media/3", "第三项", "ep3.mp4")

        repository.removeMediaByIdsUndoable(undoRepository, listOf(first.id), "已清理 1 个失效条目")
        repository.removeMediaByIdsUndoable(
            undoRepository,
            listOf(second.id),
            "已清理 1 个失效条目",
            action = CUSTOM_REMOVE_ACTION,
        )
        assertEquals(listOf(third.id), database.mediaItemDao().getAll().map { it.id })

        val offers = undoRepository.pendingRecoveries(limit = 10)
        assertEquals(2, offers.size)
        assertEquals(MediaRepository.ACTION_REMOVE_MISSING_MEDIA, database.undoLogDao().getById(offers[1].id)?.action)
        assertEquals(CUSTOM_REMOVE_ACTION, database.undoLogDao().getById(offers[0].id)?.action)
        assertEquals(UndoResult.Restored, undoRepository.undo(offers[1].id))
        assertEquals(listOf(first.id, third.id), database.mediaItemDao().getAll().map { it.id }.sorted())
        assertEquals("重复撤销幂等返回 AlreadyRestored", UndoResult.AlreadyRestored, undoRepository.undo(offers[1].id))
        assertEquals(listOf(first.id, third.id), database.mediaItemDao().getAll().map { it.id }.sorted())

        assertEquals(UndoResult.Restored, undoRepository.undo(offers[0].id))
        assertEquals(listOf(first.id, second.id, third.id), database.mediaItemDao().getAll().map { it.id }.sorted())
    }

    @Test
    fun cleanup_failure_rolls_back_everything_and_leaves_no_undo_log() = runBlocking {
        val scenario = seedScenario()
        val failingDao = object : MediaItemDao by database.mediaItemDao() {
            override suspend fun deleteByIds(ids: List<Long>): Int = error("delete failure")
        }
        val failingRepository = createRepository(failingDao)

        val failure = runCatching {
            failingRepository.removeMediaByIdsUndoable(undoRepository, listOf(scenario.first.id), "已清理 1 个失效条目")
        }

        assertTrue(failure.isFailure)
        assertEquals("delete failure", failure.exceptionOrNull()?.message)
        assertPreStateRestored(scenario)
        assertNull(database.mediaResumeStateDao().getByPathKey("Movies/ep2.mp4"))
        assertNull(undoRepository.pendingRecovery())
        assertTrue(database.undoLogDao().getPendingRecoveries(Long.MAX_VALUE, 10).isEmpty())
    }

    @Test
    fun failure_after_delete_rolls_back_rows_and_keeps_external_associations() = runBlocking {
        val scenario = seedScenario()
        database.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER fail_undo_log_insert BEFORE INSERT ON undo_log " +
                "BEGIN SELECT RAISE(ABORT, 'undo insert failure'); END",
        )
        val failure = try {
            runCatching {
                repository.removeMediaByIdsUndoable(
                    undoRepository,
                    listOf(scenario.first.id, scenario.second.id),
                    "已清理 2 个失效条目",
                )
            }
        } finally {
            database.openHelper.writableDatabase.execSQL("DROP TRIGGER fail_undo_log_insert")
        }

        assertTrue(failure.isFailure)
        assertPreStateRestored(scenario)
        assertNull("撤销日志写入失败后不得留下待恢复记录", undoRepository.pendingRecovery())
        assertTrue(database.undoLogDao().getPendingRecoveries(Long.MAX_VALUE, 10).isEmpty())
    }

    @Test
    fun cleanup_without_existing_items_writes_no_undo_log() = runBlocking {
        val emptyResult = repository.removeMediaByIdsUndoable(undoRepository, emptyList(), "未清理任何条目")
        assertEquals(0, emptyResult.requestedCount)
        assertEquals(0, emptyResult.removedCount)

        val missingResult = repository.removeMediaByIdsUndoable(undoRepository, listOf(999L, 1_000L), "未清理任何条目")

        assertEquals(2, missingResult.requestedCount)
        assertEquals(0, missingResult.removedCount)
        assertTrue(missingResult.removedItems.isEmpty())
        assertNull(undoRepository.pendingRecovery())
    }

    @Test
    fun external_cleanup_failure_does_not_fail_committed_removal() = runBlocking {
        val scenario = seedScenario()
        val throwingRepository = createRepository(
            database.mediaItemDao(),
            ThrowingRemoveSubtitleStore(subtitleStore),
        )
        val logged = mutableListOf<String>()
        AppLog.installWriterForTest(AppLogWriter { _, _, message, _ -> logged += message })
        val result = try {
            throwingRepository.removeMediaByIdsUndoable(
                undoRepository,
                listOf(scenario.first.id, scenario.second.id),
                "已清理 2 个失效条目",
            )
        } finally {
            AppLog.installWriterForTest(null)
        }

        assertEquals(2, result.removedCount)
        assertEquals(listOf(scenario.untouched.id), database.mediaItemDao().getAll().map { it.id })
        val offer = requireNotNull(undoRepository.pendingRecovery())
        assertEquals("已清理 2 个失效条目", offer.summary)
        assertTrue(logged.any { it.contains("清理已移除媒体的外部状态失败") })
    }

    @Test
    fun external_cleanup_removes_associations_before_slow_thumbnail_cache() {
        val workingDir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        val mainJavaDir = KotlinSourceScanner.resolveMainJavaDir(workingDir)
        val source = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "data/MediaRepository.kt" }
            .readText(Charsets.UTF_8)
        val start = source.indexOf("private suspend fun cleanupRemovedMediaExternalState(")
        val end = source.indexOf("\n    }", start)
        assertTrue("找不到 cleanupRemovedMediaExternalState 实现块", start >= 0 && end > start)
        val block = source.substring(start, end)
        val subtitleIndex = block.indexOf("subtitleAssociationStore?.removeAll(removedUris)")
        val lyricsIndex = block.indexOf("lyricsAssociationStore?.removeAll(removedUris)")
        val thumbnailIndex = block.indexOf("thumbnailStore?.remove(removedUris)")
        assertTrue(
            "外挂关联清理必须先于缩略图删除，避免提交后立刻撤销时恢复的关联被迟到清理再次删除",
            subtitleIndex >= 0 &&
                lyricsIndex >= 0 &&
                thumbnailIndex >= 0 &&
                subtitleIndex < thumbnailIndex &&
                lyricsIndex < thumbnailIndex,
        )
    }

    @Test
    fun apply_removed_records_ledger_before_slow_thumbnail_cache() {
        val workingDir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        val mainJavaDir = KotlinSourceScanner.resolveMainJavaDir(workingDir)
        val source = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "data/MediaRemovalSideEffects.kt" }
            .readText(Charsets.UTF_8)
        val start = source.indexOf("suspend fun applyRemoved(")
        val end = source.indexOf("\n    }", start)
        assertTrue("找不到 applyRemoved 实现块", start >= 0 && end > start)
        val block = source.substring(start, end)
        val recordIndex = block.indexOf("recordRemoved(mediaUris, nowMs)")
        val thumbnailIndex = block.indexOf("thumbnailStore?.remove(mediaUris)")
        assertTrue(
            "applyRemoved 必须先记录移除 URI 账本再删除缩略图，避免记账前进程被杀导致过期关联永不清理",
            recordIndex >= 0 && thumbnailIndex >= 0 && recordIndex < thumbnailIndex,
        )
    }

    @Test
    fun association_snapshot_codec_round_trips_and_rejects_malformed_payloads() {
        val entry = MediaAssociationSnapshotEntry(
            mediaId = 7L,
            mediaUri = "content://media/7",
            subtitle = SubtitleAssociation("content://sub/7.srt", "application/x-subrip", "zh", "中文"),
            lyricsUri = "content://lyrics/7.lrc",
            subtitleAutoMatchDismissed = true,
            lyricsAutoMatchDismissed = false,
        )
        val encoded = MediaAssociationSnapshotCodec.encode(listOf(entry))

        assertEquals(listOf(entry), MediaAssociationSnapshotCodec.decode(encoded))
        listOf(
            "not json",
            "{}",
            """{"entries":[1]}""",
            """{"entries":[{"mediaUri":"content://media/7"}]}""",
            """{"entries":[{"mediaId":1.5,"mediaUri":"content://media/7"}]}""",
            """{"entries":[{"mediaId":1,"mediaUri":2}]}""",
            """{"entries":[{"mediaId":1,"mediaUri":"u","subtitle":1}]}""",
            """{"entries":[{"mediaId":1,"mediaUri":"u","subtitleAutoMatchDismissed":"yes"}]}""",
        ).forEach { raw ->
            assertThrows(IllegalArgumentException::class.java) {
                MediaAssociationSnapshotCodec.decode(raw)
            }
        }
    }
}

private suspend fun MediaLibraryDatabase.insertItem(
    folderId: Long,
    uri: String,
    title: String,
    relativePath: String,
    customize: (MediaItemEntity) -> MediaItemEntity = { it },
): MediaItemEntity {
    val base = MediaItemEntity(
        folderId = folderId,
        uri = uri,
        title = title,
        fileName = relativePath,
        mediaType = MediaType.VIDEO,
        durationMs = 60_000L,
        sizeBytes = 1_024L,
        relativePath = relativePath,
        parentPath = "",
        addedAt = 100L,
    )
    val entity = customize(base)
    val id = mediaItemDao().insertAll(listOf(entity)).single()
    return entity.copy(id = id)
}

private const val CUSTOM_REMOVE_ACTION: String = "remove_media"

private class ThrowingRemoveSubtitleStore(
    private val delegate: SubtitleAssociationAccess,
) : SubtitleAssociationAccess by delegate {
    override fun removeAll(mediaUris: Collection<String>) {
        error("association cleanup failure")
    }
}
