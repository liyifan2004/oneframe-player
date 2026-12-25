/*
[INPUT]: 依赖 JUnit 4、kotlinx.coroutines（runBlocking）、util.AppLog/AppLogWriter、testing（FakeMediaItemDao、FakeTagDao、makeMediaItem）、主源码 data（MediaBackupRepository、TagEntity、MediaTagCrossRef）与 domain（LibraryBackupEntry、MergeStats）
[OUTPUT]: 导出 MediaBackupRepositoryTest（导出过滤进度/收藏/标签/隐藏/已看完并排序与标签规范化、导入写回进度时间收藏隐藏已看完并新建/复用标签且未知 URI 跳过、既有已看完不被旧备份清除、空条目早返回、未注入 TagDao 全部标签关联计入失败、标签创建异常记录日志并按块计失败，7 个用例）
[POS]: test/data 的媒体库备份仓储单测。用内存 Fake DAO 驱动真实 MediaBackupRepository，锁定导出范围、按 URI 导入写回与批量标签恢复容错计数。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import com.liyifan.oneframe.domain.LibraryBackupEntry
import com.liyifan.oneframe.domain.MergeStats
import com.liyifan.oneframe.testing.FakeMediaItemDao
import com.liyifan.oneframe.testing.FakeTagDao
import com.liyifan.oneframe.testing.makeMediaItem
import com.liyifan.oneframe.util.AppLog
import com.liyifan.oneframe.util.AppLogWriter
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaBackupRepositoryTest {
    @Test
    fun export_filters_relevant_entries_sorts_by_uri_and_includes_tags_and_hidden() = runBlocking {
        val mediaDao = FakeMediaItemDao(
            listOf(
                makeMediaItem(
                    id = 1L,
                    uri = "content://media/b",
                    positionMs = 100L,
                    lastPlayedAt = 50L,
                ),
                makeMediaItem(
                    id = 2L,
                    uri = "content://media/a",
                    isHidden = true,
                ),
                makeMediaItem(id = 3L, uri = "content://media/c"),
                makeMediaItem(
                    id = 4L,
                    uri = "content://media/d",
                    isFavorite = true,
                ),
                makeMediaItem(
                    id = 5L,
                    uri = "content://media/e",
                    positionMs = 5L,
                    lastPlayedAt = 10L,
                ),
                makeMediaItem(
                    id = 6L,
                    uri = "content://media/f",
                    isWatchedCompleted = true,
                ),
            ),
        )
        val tagDao = FakeTagDao(
            initialTags = listOf(
                TagEntity(id = 1L, name = "科幻", createdAt = 1L),
                TagEntity(id = 2L, name = "动作", createdAt = 1L),
            ),
            initialRefs = listOf(
                MediaTagCrossRef(mediaId = 1L, tagId = 1L),
                MediaTagCrossRef(mediaId = 1L, tagId = 2L),
            ),
        )
        val repository = MediaBackupRepository(mediaDao, tagDao)

        val exported = repository.exportLibraryBackupEntries()

        assertEquals(
            listOf(
                "content://media/a",
                "content://media/b",
                "content://media/d",
                "content://media/e",
                "content://media/f",
            ),
            exported.map { it.uri },
        )
        assertEquals(
            LibraryBackupEntry(
                uri = "content://media/b",
                positionMs = 100L,
                lastPlayedAt = 50L,
                isFavorite = false,
                tags = listOf("动作", "科幻"),
                isHidden = false,
            ),
            exported.first { it.uri == "content://media/b" },
        )
        assertTrue(exported.first { it.uri == "content://media/a" }.isHidden)
        assertTrue(exported.first { it.uri == "content://media/d" }.isFavorite)
        assertEquals(10L, exported.first { it.uri == "content://media/e" }.lastPlayedAt)
        assertTrue("仅已看完的条目也必须导出", exported.first { it.uri == "content://media/f" }.isWatchedCompleted)

        assertTrue(MediaBackupRepository(FakeMediaItemDao(), tagDao).exportLibraryBackupEntries().isEmpty())
        assertTrue(MediaBackupRepository(mediaDao).exportLibraryBackupEntries().all { it.tags.isEmpty() })
    }

    @Test
    fun import_writes_back_fields_and_restores_tags_by_creating_or_reusing() = runBlocking {
        val mediaDao = FakeMediaItemDao(
            listOf(
                makeMediaItem(id = 1L, uri = "content://media/a"),
                makeMediaItem(id = 2L, uri = "content://media/b"),
            ),
        )
        val tagDao = FakeTagDao(
            initialTags = listOf(TagEntity(id = 1L, name = "动作", createdAt = 1L)),
            initialRefs = listOf(
                MediaTagCrossRef(mediaId = 1L, tagId = 1L),
                MediaTagCrossRef(mediaId = 2L, tagId = 1L),
            ),
        )
        val repository = MediaBackupRepository(mediaDao, tagDao)
        val entries = listOf(
            LibraryBackupEntry(
                uri = "content://media/a",
                positionMs = 5_000L,
                lastPlayedAt = 900L,
                isFavorite = true,
                tags = listOf("动作", "新标签"),
                isHidden = true,
                isWatchedCompleted = true,
            ),
            LibraryBackupEntry(
                uri = "content://media/b",
                positionMs = 1_000L,
                lastPlayedAt = null,
                isFavorite = false,
                tags = listOf("新标签"),
            ),
            LibraryBackupEntry(
                uri = "content://media/unknown",
                positionMs = 9_000L,
                tags = listOf("忽略"),
            ),
        )

        val stats = repository.importLibraryBackup(entries)

        assertEquals(MergeStats(updated = 2, skipped = 1, tagsAdded = 2, tagFailures = 0), stats)
        val first = mediaDao.currentItems().first { it.id == 1L }
        assertEquals(5_000L, first.positionMs)
        assertEquals(900L, first.lastPlayedAt)
        assertTrue(first.isFavorite)
        assertTrue(first.isHidden)
        assertTrue("备份已看完标记写回条目", first.isWatchedCompleted)
        val second = mediaDao.currentItems().first { it.id == 2L }
        assertEquals(1_000L, second.positionMs)
        assertFalse(second.isFavorite)
        assertFalse(second.isHidden)
        val newTag = tagDao.currentTags().firstOrNull { it.name == "新标签" }
        assertNotNull(newTag)
        assertTrue(tagDao.currentTags().none { it.name == "忽略" })
        assertEquals(2, tagDao.currentTags().size)
        val tagIds = MediaTagRepository(tagDao).getTagIdsForMedia(listOf(1L, 2L))
        val namesById = tagDao.currentTags().associate { tag -> tag.id to tag.name }
        assertEquals(
            setOf("动作", "新标签"),
            tagIds.getValue(1L).mapNotNull { id -> namesById[id] }.toSet(),
        )
        assertEquals(
            setOf("动作", "新标签"),
            tagIds.getValue(2L).mapNotNull { id -> namesById[id] }.toSet(),
        )
    }

    @Test
    fun import_keeps_existing_watched_flag_when_backup_lacks_it() = runBlocking {
        val mediaDao = FakeMediaItemDao(
            listOf(
                makeMediaItem(
                    id = 1L,
                    uri = "content://media/a",
                    positionMs = 80_000L,
                    isWatchedCompleted = true,
                ),
            ),
        )
        val repository = MediaBackupRepository(mediaDao)

        repository.importLibraryBackup(
            listOf(LibraryBackupEntry(uri = "content://media/a", positionMs = 1_000L)),
        )

        val item = mediaDao.currentItems().single()
        assertEquals(1_000L, item.positionMs)
        assertTrue("备份未包含已看完时不得清除既有已看完标记", item.isWatchedCompleted)
    }

    @Test
    fun import_empty_entries_returns_zero_stats() = runBlocking {
        val mediaDao = FakeMediaItemDao(listOf(makeMediaItem(id = 1L, uri = "content://media/a")))
        val repository = MediaBackupRepository(mediaDao, FakeTagDao())

        assertEquals(MergeStats(updated = 0, skipped = 0), repository.importLibraryBackup(emptyList()))
        assertEquals(0L, mediaDao.currentItems().single().positionMs)
    }

    @Test
    fun import_without_tag_dao_counts_planned_associations_as_failures() = runBlocking {
        val mediaDao = FakeMediaItemDao(
            listOf(
                makeMediaItem(id = 1L, uri = "content://media/a"),
                makeMediaItem(id = 2L, uri = "content://media/b"),
            ),
        )
        val repository = MediaBackupRepository(mediaDao, tagDao = null)

        val stats = repository.importLibraryBackup(
            listOf(
                LibraryBackupEntry(uri = "content://media/a", positionMs = 10L, tags = listOf("x", "y")),
                LibraryBackupEntry(uri = "content://media/b", positionMs = 20L, tags = listOf("y")),
            ),
        )

        assertEquals(MergeStats(updated = 2, skipped = 0, tagsAdded = 0, tagFailures = 3), stats)
    }

    @Test
    fun import_logs_and_counts_tag_failures_when_tag_creation_throws() = runBlocking {
        val mediaDao = FakeMediaItemDao(listOf(makeMediaItem(id = 1L, uri = "content://media/a")))
        val tagDao = FakeTagDao().apply {
            insertFailure = IllegalStateException("insert boom")
        }
        val repository = MediaBackupRepository(mediaDao, tagDao)
        val logged = mutableListOf<String>()
        AppLog.installWriterForTest(AppLogWriter { _, _, message, _ -> logged += message })
        try {
            val stats = repository.importLibraryBackup(
                listOf(
                    LibraryBackupEntry(
                        uri = "content://media/a",
                        positionMs = 100L,
                        tags = listOf("新标签"),
                    ),
                ),
            )

            assertEquals(MergeStats(updated = 1, skipped = 0, tagsAdded = 0, tagFailures = 1), stats)
            assertTrue(logged.any { it.contains("批量创建备份标签失败 count=1") })
        } finally {
            AppLog.installWriterForTest(null)
        }
    }

    @Test
    fun import_handles_duplicate_uris_and_blank_tags() = runBlocking {
        val mediaDao = FakeMediaItemDao(listOf(makeMediaItem(id = 1L, uri = "content://media/a")))
        val tagDao = FakeTagDao()
        val repository = MediaBackupRepository(mediaDao, tagDao)

        val stats = repository.importLibraryBackup(
            listOf(
                LibraryBackupEntry(
                    uri = "content://media/a",
                    positionMs = 100L,
                    lastPlayedAt = 10L,
                    tags = listOf(" 动作 ", ""),
                ),
                LibraryBackupEntry(
                    uri = "content://media/a",
                    positionMs = 200L,
                    lastPlayedAt = 20L,
                    isFavorite = true,
                    tags = listOf("动作", "  科幻  "),
                ),
            ),
        )

        assertEquals(MergeStats(updated = 1, skipped = 1, tagsAdded = 2, tagFailures = 0), stats)
        val item = mediaDao.currentItems().single()
        assertEquals(200L, item.positionMs)
        assertEquals(20L, item.lastPlayedAt)
        assertTrue(item.isFavorite)
        assertEquals(setOf("动作", "科幻"), tagDao.currentTags().map { it.name }.toSet())
    }
}
