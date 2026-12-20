/*
[INPUT]: 依赖 JUnit 4、kotlinx.coroutines（runBlocking）、util.AppLog/AppLogWriter、testing（FakeImportedFolderDao、FakeMediaItemDao、FakeTagDao、FakeMediaResumeStateDao、makeMediaItem）、主源码 data（MediaRepository、ImportedFolderEntity、MediaItemEntity、MediaTagCrossRef、SubtitleAssociationAccess、LyricsAssociationAccess、MediaAssociationSnapshot、FolderRestoreResult）与 domain.SubtitleAssociation
[OUTPUT]: 导出 MediaRepositoryFolderSnapshotTest（deleteFolder 快照目录/条目/标签/外挂关联并清理与写入恢复账本、缺失目录仍清理残留条目、提交后外部清理失败不阻止已提交删除且快照可恢复、恢复账本写入失败整体回滚目录条目与账本、restoreRemovedFolder 事务恢复目录/条目/标签/外挂关联且可重复恢复、关联写回失败返回 ASSOCIATIONS_INCOMPLETE 且数据库已恢复、路径冲突失败不写入且记录 AppLog 返回 FAILED、同 id 目录存在时复用原 id，8 个用例）
[POS]: test/data 的文件夹移除撤销快照单测。用内存 Fake DAO 与假外挂关联存储驱动真实 MediaRepository，锁定删除前快照完整性、移除清理与事务恢复语义。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import com.liyifan.oneframe.domain.SubtitleAssociation
import com.liyifan.oneframe.testing.FakeImportedFolderDao
import com.liyifan.oneframe.testing.FakeMediaItemDao
import com.liyifan.oneframe.testing.FakeMediaResumeStateDao
import com.liyifan.oneframe.testing.FakeTagDao
import com.liyifan.oneframe.testing.makeMediaItem
import com.liyifan.oneframe.util.AppLog
import com.liyifan.oneframe.util.AppLogWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaRepositoryFolderSnapshotTest {
    private class FakeSubtitleStore(
        initial: Map<String, SubtitleAssociation> = emptyMap(),
        private val removeFailure: Exception? = null,
        private val putSucceeds: Boolean = true,
    ) : SubtitleAssociationAccess {
        val associations: MutableMap<String, SubtitleAssociation> = initial.toMutableMap()
        val removedUris: MutableList<Collection<String>> = mutableListOf()

        override fun get(mediaUri: String): SubtitleAssociation? = associations[mediaUri]

        override fun put(mediaUri: String, association: SubtitleAssociation): Boolean {
            if (!putSucceeds) return false
            associations[mediaUri] = association
            return true
        }

        override fun removeAll(mediaUris: Collection<String>) {
            removeFailure?.let { throw it }
            removedUris.add(mediaUris.toList())
            mediaUris.forEach { uri -> associations.remove(uri) }
        }
    }

    private class FakeLyricsStore(
        initial: Map<String, String> = emptyMap(),
        private val putSucceeds: Boolean = true,
    ) : LyricsAssociationAccess {
        val associations: MutableMap<String, String> = initial.toMutableMap()
        val removedUris: MutableList<Collection<String>> = mutableListOf()

        override fun get(mediaUri: String): String? = associations[mediaUri]

        override fun put(mediaUri: String, lyricsUri: String): Boolean {
            if (!putSucceeds) return false
            associations[mediaUri] = lyricsUri
            return true
        }

        override fun removeAll(mediaUris: Collection<String>) {
            removedUris.add(mediaUris.toList())
            mediaUris.forEach { uri -> associations.remove(uri) }
        }
    }

    private val subtitle = SubtitleAssociation(
        uri = "content://subtitles/1.srt",
        mimeType = "application/x-subrip",
        language = "zh",
        label = "中文",
    )

    private fun repository(
        folderDao: FakeImportedFolderDao,
        mediaDao: FakeMediaItemDao,
        tagDao: FakeTagDao = FakeTagDao(),
        subtitleStore: SubtitleAssociationAccess? = null,
        lyricsStore: LyricsAssociationAccess? = null,
        resumeStateDao: MediaResumeStateDao? = null,
    ): MediaRepository = MediaRepository(
        folderDao = folderDao,
        mediaItemDao = mediaDao,
        externalScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
        subtitleAssociationStore = subtitleStore,
        lyricsAssociationStore = lyricsStore,
        tagDao = tagDao,
        resumeStateDao = resumeStateDao,
        associationDispatcher = Dispatchers.Unconfined,
    )

    @Test
    fun deleteFolder_snapshots_and_cleans_folder_items_tags_associations_and_ledger() = runBlocking {
        val mediaDao = FakeMediaItemDao(
            listOf(
                makeMediaItem(
                    id = 1L,
                    folderId = 1L,
                    uri = "content://media/1",
                    relativePath = "ep1.mp4",
                    positionMs = 12_000L,
                    lastPlayedAt = 500L,
                    isFavorite = true,
                    isHidden = false,
                ),
                makeMediaItem(
                    id = 2L,
                    folderId = 1L,
                    uri = "content://media/2",
                    relativePath = "ep2.mp4",
                    isHidden = true,
                ),
                makeMediaItem(id = 3L, folderId = 2L, uri = "content://media/3", relativePath = "x.mp4"),
            ),
        )
        val linkedFolderDao = FakeImportedFolderDao(
            initial = listOf(
                ImportedFolderEntity(id = 1L, name = "Movies", sourcePath = "Movies", importedAt = 100L),
                ImportedFolderEntity(id = 2L, name = "Other", sourcePath = "Other", importedAt = 200L),
            ),
            mediaDao = mediaDao,
        )
        val tagDao = FakeTagDao(
            initialTags = listOf(TagEntity(id = 1L, name = "动作", createdAt = 1L)),
            initialRefs = listOf(MediaTagCrossRef(mediaId = 1L, tagId = 1L)),
        )
        val subtitleStore = FakeSubtitleStore(mapOf("content://media/1" to subtitle))
        val lyricsStore = FakeLyricsStore(mapOf("content://media/1" to "content://lyrics/1.lrc"))
        val resumeDao = FakeMediaResumeStateDao()
        val repository = repository(
            folderDao = linkedFolderDao,
            mediaDao = mediaDao,
            tagDao = tagDao,
            subtitleStore = subtitleStore,
            lyricsStore = lyricsStore,
            resumeStateDao = resumeDao,
        )

        val snapshot = repository.deleteFolder(1L)

        assertNotNull(snapshot)
        val removed = snapshot!!
        assertEquals(1L, removed.folder.id)
        assertEquals(listOf(1L, 2L), removed.items.map { it.id })
        assertEquals(mapOf(1L to setOf(1L), 2L to emptySet<Long>()), removed.tagIdsByMedia)
        assertEquals(mapOf("content://media/1" to subtitle), removed.associations.subtitlesByUri)
        assertEquals(mapOf("content://media/1" to "content://lyrics/1.lrc"), removed.associations.lyricsByUri)
        assertEquals(
            MediaAssociationSnapshot(
                subtitlesByUri = mapOf("content://media/1" to subtitle),
                lyricsByUri = mapOf("content://media/1" to "content://lyrics/1.lrc"),
            ),
            removed.associations.limitedTo(listOf("content://media/1", "content://media/other")),
        )
        assertTrue(removed.associations.limitedTo(emptyList()).isEmpty)

        assertEquals(listOf(2L), linkedFolderDao.currentFolders().map { it.id })
        assertEquals(listOf(3L), mediaDao.currentItems().map { it.id })
        assertEquals(listOf(listOf("content://media/1", "content://media/2")), subtitleStore.removedUris)
        assertEquals(listOf(listOf("content://media/1", "content://media/2")), lyricsStore.removedUris)
        assertTrue(subtitleStore.associations.isEmpty())
        assertTrue(lyricsStore.associations.isEmpty())

        val ledgerEp1 = resumeDao.stateFor("Movies/ep1.mp4")
        assertNotNull(ledgerEp1)
        val savedEp1 = ledgerEp1!!
        assertEquals(12_000L, savedEp1.positionMs)
        assertEquals(500L, savedEp1.lastPlayedAt)
        assertTrue(savedEp1.isFavorite)
        assertEquals("动作", savedEp1.tagNames)
        assertTrue(savedEp1.updatedAt > 0L)
        val ledgerEp2 = resumeDao.stateFor("Movies/ep2.mp4")
        assertNotNull(ledgerEp2)
        assertTrue(ledgerEp2!!.isHidden)
    }

    @Test
    fun deleteFolder_without_folder_row_still_cleans_orphan_items_and_returns_null() = runBlocking {
        val mediaDao = FakeMediaItemDao(
            listOf(makeMediaItem(id = 1L, folderId = 7L, uri = "content://media/1", relativePath = "a.mp4")),
        )
        val folderDao = FakeImportedFolderDao(mediaDao = mediaDao)
        val subtitleStore = FakeSubtitleStore(mapOf("content://media/1" to subtitle))
        val repository = repository(folderDao, mediaDao, subtitleStore = subtitleStore)

        val snapshot = repository.deleteFolder(7L)

        assertNull(snapshot)
        assertTrue(mediaDao.currentItems().isEmpty())
        assertTrue(subtitleStore.associations.isEmpty())
    }

    @Test
    fun deleteFolder_cleanup_failure_after_commit_keeps_deletion_and_snapshot_restorable() = runBlocking {
        val mediaDao = FakeMediaItemDao(
            listOf(makeMediaItem(id = 1L, folderId = 1L, uri = "content://media/1", relativePath = "ep1.mp4")),
        )
        val folderDao = FakeImportedFolderDao(
            initial = listOf(ImportedFolderEntity(id = 1L, name = "Movies", sourcePath = "Movies", importedAt = 100L)),
            mediaDao = mediaDao,
        )
        val subtitleStore = FakeSubtitleStore(
            initial = mapOf("content://media/1" to subtitle),
            removeFailure = IllegalStateException("removeAll boom"),
        )
        val repository = repository(folderDao, mediaDao, subtitleStore = subtitleStore)
        val logged = mutableListOf<String>()
        AppLog.installWriterForTest(AppLogWriter { _, _, message, _ -> logged += message })
        val snapshot = try {
            repository.deleteFolder(1L)
        } finally {
            AppLog.installWriterForTest(null)
        }

        assertNotNull("外部清理失败不得阻止已提交删除返回快照", snapshot)
        assertTrue(folderDao.currentFolders().isEmpty())
        assertTrue(mediaDao.currentItems().isEmpty())
        assertTrue(logged.any { it.contains("清理已移除文件夹的外部状态失败") })

        assertEquals(FolderRestoreResult.RESTORED, repository.restoreRemovedFolder(snapshot!!))
        assertEquals(listOf(1L), folderDao.currentFolders().map { it.id })
        assertEquals(listOf(1L), mediaDao.currentItems().map { it.id })
        assertEquals(subtitle, subtitleStore.associations["content://media/1"])
    }

    @Test
    fun deleteFolder_rolls_back_folder_items_and_ledger_when_resume_ledger_write_fails() = runBlocking {
        val mediaDao = FakeMediaItemDao(
            listOf(makeMediaItem(id = 1L, folderId = 1L, uri = "content://media/1", relativePath = "ep1.mp4")),
        )
        val folderDao = FakeImportedFolderDao(
            initial = listOf(ImportedFolderEntity(id = 1L, name = "Movies", sourcePath = "Movies", importedAt = 100L)),
            mediaDao = mediaDao,
        )
        val resumeDao = FakeMediaResumeStateDao().apply {
            upsertFailure = IllegalStateException("ledger boom")
        }
        val repository = repository(folderDao, mediaDao, resumeStateDao = resumeDao)

        val failure = runCatching { repository.deleteFolder(1L) }

        assertTrue(failure.isFailure)
        assertEquals(listOf(1L), folderDao.currentFolders().map { it.id })
        assertEquals(listOf(1L), mediaDao.currentItems().map { it.id })
        assertNull(resumeDao.stateFor("Movies/ep1.mp4"))
    }

    @Test
    fun restoreRemovedFolder_restores_folder_items_tags_associations_and_is_idempotent() = runBlocking {
        val mediaDao = FakeMediaItemDao(
            listOf(
                makeMediaItem(
                    id = 1L,
                    folderId = 1L,
                    uri = "content://media/1",
                    relativePath = "ep1.mp4",
                    positionMs = 12_000L,
                    lastPlayedAt = 500L,
                    isFavorite = true,
                    isHidden = false,
                ),
                makeMediaItem(
                    id = 2L,
                    folderId = 1L,
                    uri = "content://media/2",
                    relativePath = "ep2.mp4",
                    isHidden = true,
                ),
            ),
        )
        val folderDao = FakeImportedFolderDao(
            initial = listOf(
                ImportedFolderEntity(id = 1L, name = "Movies", sourcePath = "Movies", importedAt = 100L),
            ),
            mediaDao = mediaDao,
        )
        val tagDao = FakeTagDao(
            initialTags = listOf(TagEntity(id = 1L, name = "动作", createdAt = 1L)),
            initialRefs = listOf(MediaTagCrossRef(mediaId = 1L, tagId = 1L)),
        )
        val subtitleStore = FakeSubtitleStore(mapOf("content://media/1" to subtitle))
        val lyricsStore = FakeLyricsStore(mapOf("content://media/1" to "content://lyrics/1.lrc"))
        val repository = repository(
            folderDao = folderDao,
            mediaDao = mediaDao,
            tagDao = tagDao,
            subtitleStore = subtitleStore,
            lyricsStore = lyricsStore,
        )
        val snapshot = repository.deleteFolder(1L)!!
        assertTrue(mediaDao.currentItems().isEmpty())

        assertEquals(FolderRestoreResult.RESTORED, repository.restoreRemovedFolder(snapshot))

        assertEquals(listOf(1L), folderDao.currentFolders().map { it.id })
        val restoredItems = mediaDao.currentItems().associateBy { it.id }
        assertEquals(setOf(1L, 2L), restoredItems.keys)
        assertEquals(12_000L, restoredItems.getValue(1L).positionMs)
        assertEquals(500L, restoredItems.getValue(1L).lastPlayedAt)
        assertTrue(restoredItems.getValue(1L).isFavorite)
        assertTrue(restoredItems.getValue(2L).isHidden)
        assertEquals(mapOf(1L to setOf(1L), 2L to emptySet<Long>()), repository.tags.getTagIdsForMedia(listOf(1L, 2L)))
        assertEquals(mapOf("content://media/1" to subtitle), subtitleStore.associations)
        assertEquals(mapOf("content://media/1" to "content://lyrics/1.lrc"), lyricsStore.associations)

        assertEquals("重复恢复应幂等成功", FolderRestoreResult.RESTORED, repository.restoreRemovedFolder(snapshot))
        assertEquals(setOf(1L, 2L), mediaDao.currentItems().map { it.id }.toSet())
        assertEquals(1, folderDao.currentFolders().size)
        assertEquals(setOf(1L), repository.tags.getTagIdsForMedia(listOf(1L))[1L])
    }

    @Test
    fun restoreRemovedFolder_fails_atomically_when_source_path_is_occupied() = runBlocking {
        val mediaDao = FakeMediaItemDao(
            listOf(makeMediaItem(id = 1L, folderId = 1L, uri = "content://media/1", relativePath = "ep1.mp4")),
        )
        val folderDao = FakeImportedFolderDao(
            initial = listOf(
                ImportedFolderEntity(id = 1L, name = "Movies", sourcePath = "Movies", importedAt = 100L),
            ),
            mediaDao = mediaDao,
        )
        val subtitleStore = FakeSubtitleStore(mapOf("content://media/1" to subtitle))
        val repository = repository(folderDao, mediaDao, subtitleStore = subtitleStore)
        val snapshot = repository.deleteFolder(1L)!!
        folderDao.insert(
            ImportedFolderEntity(id = 9L, name = "Other", sourcePath = "Movies", importedAt = 999L),
        )
        val logged = mutableListOf<String>()
        AppLog.installWriterForTest(AppLogWriter { _, _, message, _ -> logged += message })
        try {
            assertEquals(FolderRestoreResult.FAILED, repository.restoreRemovedFolder(snapshot))
        } finally {
            AppLog.installWriterForTest(null)
        }

        assertEquals(listOf(9L), folderDao.currentFolders().map { it.id })
        assertTrue(mediaDao.currentItems().isEmpty())
        assertTrue("冲突失败不得写回关联", subtitleStore.associations.isEmpty())
        assertTrue(logged.any { it.contains("恢复已移除文件夹失败 folderId=1") })
    }

    @Test
    fun restoreRemovedFolder_keeps_original_folder_id_when_same_id_still_exists() = runBlocking {
        val mediaDao = FakeMediaItemDao(
            listOf(makeMediaItem(id = 1L, folderId = 1L, uri = "content://media/1", relativePath = "ep1.mp4")),
        )
        val folderDao = FakeImportedFolderDao(
            initial = listOf(
                ImportedFolderEntity(id = 1L, name = "Movies", sourcePath = "Movies", importedAt = 100L),
            ),
            mediaDao = mediaDao,
        )
        val repository = repository(folderDao, mediaDao)
        val snapshot = repository.deleteFolder(1L)!!
        folderDao.insert(
            ImportedFolderEntity(id = 1L, name = "Movies", sourcePath = "Movies", importedAt = 100L),
        )

        assertEquals(FolderRestoreResult.RESTORED, repository.restoreRemovedFolder(snapshot))
        assertEquals(listOf(1L), folderDao.currentFolders().map { it.id })
        assertEquals(1L, mediaDao.currentItems().single().folderId)
    }

    @Test
    fun restoreRemovedFolder_reports_incomplete_associations_when_writeback_fails() = runBlocking {
        val mediaDao = FakeMediaItemDao(
            listOf(makeMediaItem(id = 1L, folderId = 1L, uri = "content://media/1", relativePath = "ep1.mp4")),
        )
        val folderDao = FakeImportedFolderDao(
            initial = listOf(
                ImportedFolderEntity(id = 1L, name = "Movies", sourcePath = "Movies", importedAt = 100L),
            ),
            mediaDao = mediaDao,
        )
        val subtitleStore = FakeSubtitleStore(
            initial = mapOf("content://media/1" to subtitle),
            putSucceeds = false,
        )
        val repository = repository(folderDao, mediaDao, subtitleStore = subtitleStore)
        val snapshot = repository.deleteFolder(1L)!!
        assertTrue(mediaDao.currentItems().isEmpty())
        assertTrue(subtitleStore.associations.isEmpty())

        val logged = mutableListOf<String>()
        AppLog.installWriterForTest(AppLogWriter { _, _, message, _ -> logged += message })
        val result = try {
            repository.restoreRemovedFolder(snapshot)
        } finally {
            AppLog.installWriterForTest(null)
        }

        assertEquals(FolderRestoreResult.ASSOCIATIONS_INCOMPLETE, result)
        assertEquals(listOf(1L), folderDao.currentFolders().map { it.id })
        assertEquals(listOf(1L), mediaDao.currentItems().map { it.id })
        assertTrue("写回失败的关联保持未恢复", subtitleStore.associations.isEmpty())
        assertTrue(logged.any { it.contains("恢复文件夹外挂关联部分失败 folderId=1") })
    }
}
