/*
[INPUT]: 依赖 JUnit 4、kotlinx.coroutines（runBlocking）、testing（FakeImportedFolderDao、FakeMediaItemDao、FakeTagDao、FakeMediaResumeStateDao）、主源码 data（MediaRepository、MediaResumeStateEntity、MediaItemDao、MediaItemEntity）与 domain（MediaCandidate、PlannedImportFolder、PlannedImportItem、ImportSummary、MediaType、ImportedFolderOrganizationPolicy、TagPolicy）及 util.AppLog
[OUTPUT]: 导出 MediaRepositoryImportRestoreTest（导入时按 pathKey 恢复进度/最近播放/收藏/隐藏与标签快照、复用既有文件夹与已存在 URI 跳过、空计划跳过与 400 分块读取恢复账本、单条恢复异常记录日志并继续其余条目，5 个用例）
[POS]: test/data 的导入恢复账本与文件夹复用单测。用内存 Fake DAO 驱动真实 MediaRepository.importFolders，锁定移除后重新导入可恢复状态且整批事务语义不被破坏。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import com.liyifan.oneframe.domain.ImportSummary
import com.liyifan.oneframe.domain.ImportedFolderOrganizationPolicy
import com.liyifan.oneframe.domain.MediaCandidate
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.PlannedImportFolder
import com.liyifan.oneframe.domain.PlannedImportItem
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

class MediaRepositoryImportRestoreTest {
    private fun planItem(
        sourcePath: String,
        relativePath: String,
        uri: String,
        title: String = relativePath.substringAfterLast('/'),
        mediaType: MediaType = MediaType.VIDEO,
    ): PlannedImportItem {
        val fileName = relativePath.substringAfterLast('/')
        val parentPath = relativePath.substringBeforeLast('/', "")
        return PlannedImportItem(
            candidate = MediaCandidate(
                uri = uri,
                fileName = fileName,
                title = title,
                directoryPath = sourcePath,
                mediaType = mediaType,
                durationMs = 60_000L,
                sizeBytes = 1_000L,
                dateModifiedMs = 0L,
            ),
            relativePath = relativePath,
            parentPath = parentPath,
            fileName = fileName,
        )
    }

    private fun plan(
        sourcePath: String,
        name: String = sourcePath.substringAfterLast('/'),
        items: List<PlannedImportItem>,
    ): PlannedImportFolder = PlannedImportFolder(sourcePath = sourcePath, name = name, items = items)

    private fun scope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @Test
    fun importFolders_restores_resume_ledger_progress_flags_and_tags() = runBlocking {
        val mediaDao = FakeMediaItemDao()
        val folderDao = FakeImportedFolderDao(mediaDao = mediaDao)
        val tagDao = FakeTagDao(
            initialTags = listOf(TagEntity(id = 1L, name = "动作", createdAt = 10L)),
        )
        val resumeDao = FakeMediaResumeStateDao(
            listOf(
                MediaResumeStateEntity(
                    pathKey = ImportedFolderOrganizationPolicy.pathKey(
                        "Movies",
                        "S01/ep1.mp4",
                    ),
                    positionMs = 15_000L,
                    lastPlayedAt = 1_700L,
                    isFavorite = true,
                    isHidden = true,
                    tagNames = "动作\n新标签\n  \nbad/name",
                    updatedAt = 99L,
                ),
            ),
        )
        val repository = MediaRepository(
            folderDao = folderDao,
            mediaItemDao = mediaDao,
            externalScope = scope(),
            tagDao = tagDao,
            resumeStateDao = resumeDao,
        )
        val items = listOf(
            planItem("Movies", "S01/ep1.mp4", "content://media/1"),
            planItem("Movies", "S01/ep2.mp4", "content://media/2"),
        )

        val summary = repository.importFolders(listOf(plan("Movies", items = items)), nowMs = 5_000L)

        assertEquals(ImportSummary(1, 0, 2, 0), summary)
        val imported = mediaDao.currentItems().associateBy { it.uri }
        val ep1 = imported.getValue("content://media/1")
        val ep2 = imported.getValue("content://media/2")
        assertEquals(15_000L, ep1.positionMs)
        assertEquals(1_700L, ep1.lastPlayedAt)
        assertTrue(ep1.isFavorite)
        assertTrue(ep1.isHidden)
        assertEquals(0L, ep2.positionMs)
        assertNull(ep2.lastPlayedAt)
        assertTrue(!ep2.isFavorite && !ep2.isHidden)

        val tagIds = repository.tags.getTagIdsForMedia(listOf(ep1.id, ep2.id))
        val newTag = tagDao.currentTags().firstOrNull { it.name == "新标签" }
        assertNotNull(newTag)
        val createdTag = newTag!!
        assertEquals(5_000L, createdTag.createdAt)
        assertEquals(setOf(1L, createdTag.id), tagIds[ep1.id])
        assertEquals(emptySet<Long>(), tagIds[ep2.id])
        assertTrue(tagDao.currentTags().none { it.name.contains('/') })
        assertEquals(listOf(listOf("Movies/S01/ep1.mp4", "Movies/S01/ep2.mp4")), resumeDao.readChunks)
    }

    @Test
    fun importFolders_reuses_existing_folder_and_skips_existing_uri() = runBlocking {
        val mediaDao = FakeMediaItemDao(
            listOf(
                makeMediaItem(id = 10L, folderId = 5L, uri = "content://media/existing", relativePath = "a.mp3"),
            ),
        )
        val folderDao = FakeImportedFolderDao(
            initial = listOf(ImportedFolderEntity(id = 5L, name = "Music", sourcePath = "Music", importedAt = 1L)),
            mediaDao = mediaDao,
        )
        val resumeDao = FakeMediaResumeStateDao(
            listOf(
                MediaResumeStateEntity(
                    pathKey = "Music/a.mp3",
                    positionMs = 99_000L,
                    isFavorite = true,
                ),
                MediaResumeStateEntity(
                    pathKey = "Music/b.mp3",
                    positionMs = 4_000L,
                    isFavorite = true,
                ),
            ),
        )
        val repository = MediaRepository(
            folderDao = folderDao,
            mediaItemDao = mediaDao,
            externalScope = scope(),
            resumeStateDao = resumeDao,
        )
        val items = listOf(
            planItem("Music", "a.mp3", "content://media/existing", mediaType = MediaType.AUDIO),
            planItem("Music", "b.mp3", "content://media/new", mediaType = MediaType.AUDIO),
        )

        val summary = repository.importFolders(listOf(plan("Music", items = items)), nowMs = 2_000L)

        assertEquals(ImportSummary(0, 1, 1, 1), summary)
        assertEquals(1, folderDao.currentFolders().size)
        val existing = mediaDao.currentItems().first { it.uri == "content://media/existing" }
        assertEquals("既有条目不得被覆盖", 0L, existing.positionMs)
        assertEquals(false, existing.isFavorite)
        val added = mediaDao.currentItems().first { it.uri == "content://media/new" }
        assertEquals(5L, added.folderId)
        assertEquals(4_000L, added.positionMs)
        assertTrue(added.isFavorite)
    }

    @Test
    fun importFolders_skips_empty_plans_without_creating_folders_or_reading_ledger() = runBlocking {
        val mediaDao = FakeMediaItemDao()
        val folderDao = FakeImportedFolderDao(mediaDao = mediaDao)
        val resumeDao = FakeMediaResumeStateDao()
        val repository = MediaRepository(
            folderDao = folderDao,
            mediaItemDao = mediaDao,
            externalScope = scope(),
            resumeStateDao = resumeDao,
        )

        val summary = repository.importFolders(listOf(plan("Empty", items = emptyList())), nowMs = 1L)

        assertEquals(ImportSummary(0, 0, 0, 0), summary)
        assertTrue(folderDao.currentFolders().isEmpty())
        assertTrue(mediaDao.currentItems().isEmpty())
        assertTrue(resumeDao.readChunks.isEmpty())
    }

    @Test
    fun importFolders_reads_resume_ledger_in_400_key_chunks() = runBlocking {
        val mediaDao = FakeMediaItemDao()
        val folderDao = FakeImportedFolderDao(mediaDao = mediaDao)
        val resumeDao = FakeMediaResumeStateDao(
            listOf(
                MediaResumeStateEntity(pathKey = "Big/f450.mp4", positionMs = 45_000L, isFavorite = true),
            ),
        )
        val repository = MediaRepository(
            folderDao = folderDao,
            mediaItemDao = mediaDao,
            externalScope = scope(),
            resumeStateDao = resumeDao,
        )
        val items = (1..450).map { index ->
            planItem("Big", "f$index.mp4", "content://media/$index")
        }

        val summary = repository.importFolders(listOf(plan("Big", items = items)), nowMs = 7_000L)

        assertEquals(ImportSummary(1, 0, 450, 0), summary)
        assertEquals(listOf(400, 50), resumeDao.readChunks.map { chunk -> chunk.size })
        val restored = mediaDao.currentItems().first { it.uri == "content://media/450" }
        assertEquals(45_000L, restored.positionMs)
        assertTrue(restored.isFavorite)
    }

    @Test
    fun importFolders_logs_restore_failure_and_keeps_restoring_other_items() = runBlocking {
        val delegate = FakeMediaItemDao()
        val mediaDao = object : MediaItemDao by delegate {
            override suspend fun applyResumeState(
                id: Long,
                state: MediaResumeStateFields,
            ) {
                if (id == 1L) throw IllegalStateException("resume boom")
                delegate.applyResumeState(id, state)
            }
        }
        val folderDao = FakeImportedFolderDao(mediaDao = delegate)
        val resumeDao = FakeMediaResumeStateDao(
            listOf(
                MediaResumeStateEntity(pathKey = "Movies/ep1.mp4", positionMs = 1_000L),
                MediaResumeStateEntity(pathKey = "Movies/ep2.mp4", positionMs = 2_000L, isFavorite = true),
            ),
        )
        val logged = mutableListOf<String>()
        AppLog.installWriterForTest(AppLogWriter { _, _, message, _ -> logged += message })
        try {
            val repository = MediaRepository(
                folderDao = folderDao,
                mediaItemDao = mediaDao,
                externalScope = scope(),
                resumeStateDao = resumeDao,
            )
            val items = listOf(
                planItem("Movies", "ep1.mp4", "content://media/1"),
                planItem("Movies", "ep2.mp4", "content://media/2"),
            )

            val summary = repository.importFolders(listOf(plan("Movies", items = items)), nowMs = 10L)

            assertEquals(ImportSummary(1, 0, 2, 0), summary)
            val first = delegate.currentItems().first { it.uri == "content://media/1" }
            val second = delegate.currentItems().first { it.uri == "content://media/2" }
            assertEquals(0L, first.positionMs)
            assertEquals(2_000L, second.positionMs)
            assertTrue(second.isFavorite)
            assertTrue(logged.any { it.contains("导入恢复进度失败 mediaId=1") })
        } finally {
            AppLog.installWriterForTest(null)
        }
    }
}
