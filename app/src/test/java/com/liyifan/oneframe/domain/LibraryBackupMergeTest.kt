/*
[INPUT]: 依赖 JUnit 4 与主源码 domain（LibraryBackup、LibraryBackupEntry、MergeStats）
[OUTPUT]: 导出 LibraryBackupMergeTest（按 URI 匹配合并、重复 URI 保留最近时间、空 URI 跳过、同时间戳后者优先、标签并集、未匹配不产生标签、sanitizeEntry/sanitizeTags 与 shouldExport 覆盖已看完标记，9 个用例）
[POS]: test/domain 的媒体库备份合并与导出范围纯 JVM 单元测试。从 LibraryBackupTest 拆出以控制测试类规模，锁定 mergeIntoExisting 去重统计与 shouldExport 判定。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryBackupMergeTest {
    @Test
    fun merge_matches_existing_uris_and_counts_skipped() {
        val backup = listOf(
            LibraryBackupEntry(
                uri = "content://media/1",
                positionMs = 100L,
                lastPlayedAt = 10L,
                isFavorite = true,
            ),
            LibraryBackupEntry(
                uri = "content://media/missing",
                positionMs = 200L,
                lastPlayedAt = 20L,
                isFavorite = true,
            ),
            LibraryBackupEntry(
                uri = "content://media/2",
                positionMs = -30L,
                lastPlayedAt = 30L,
                isFavorite = false,
            ),
        )
        val plan = LibraryBackup.mergeIntoExisting(
            backupEntries = backup,
            existingUris = setOf("content://media/1", "content://media/2"),
        )
        assertEquals(
            listOf(
                LibraryBackupEntry(
                    uri = "content://media/1",
                    positionMs = 100L,
                    lastPlayedAt = 10L,
                    isFavorite = true,
                ),
                LibraryBackupEntry(
                    uri = "content://media/2",
                    positionMs = 0L,
                    lastPlayedAt = 30L,
                    isFavorite = false,
                ),
            ),
            plan.entries,
        )
        assertEquals(MergeStats(updated = 2, skipped = 1), plan.stats)
    }

    @Test
    fun merge_duplicate_uris_keep_latest_play_time_and_skip_duplicates() {
        val backup = listOf(
            LibraryBackupEntry(
                uri = "content://media/1",
                positionMs = 10L,
                lastPlayedAt = 100L,
                isFavorite = false,
            ),
            LibraryBackupEntry(
                uri = "content://media/1",
                positionMs = 20L,
                lastPlayedAt = 200L,
                isFavorite = true,
            ),
            LibraryBackupEntry(
                uri = "content://media/missing",
                positionMs = 5L,
                lastPlayedAt = 300L,
                isFavorite = true,
            ),
        )
        val plan = LibraryBackup.mergeIntoExisting(
            backupEntries = backup,
            existingUris = setOf("content://media/1"),
        )
        assertEquals(
            listOf(
                LibraryBackupEntry(
                    uri = "content://media/1",
                    positionMs = 20L,
                    lastPlayedAt = 200L,
                    isFavorite = true,
                ),
            ),
            plan.entries,
        )
        assertEquals(MergeStats(updated = 1, skipped = 2), plan.stats)
    }

    @Test
    fun merge_ignores_blank_uri_entries() {
        val plan = LibraryBackup.mergeIntoExisting(
            backupEntries = listOf(
                LibraryBackupEntry(
                    uri = " ",
                    positionMs = 10L,
                    lastPlayedAt = 5L,
                    isFavorite = true,
                ),
                LibraryBackupEntry(
                    uri = "content://media/1",
                    positionMs = 10L,
                    lastPlayedAt = 5L,
                    isFavorite = true,
                ),
            ),
            existingUris = setOf("content://media/1"),
        )
        assertEquals(listOf("content://media/1"), plan.entries.map { it.uri })
        assertEquals(MergeStats(updated = 1, skipped = 1), plan.stats)
    }

    @Test
    fun merge_same_timestamp_duplicate_prefers_later_entry() {
        val plan = LibraryBackup.mergeIntoExisting(
            backupEntries = listOf(
                LibraryBackupEntry(
                    uri = "content://media/1",
                    positionMs = 5L,
                    lastPlayedAt = 100L,
                    isFavorite = false,
                ),
                LibraryBackupEntry(
                    uri = "content://media/1",
                    positionMs = 6L,
                    lastPlayedAt = 100L,
                    isFavorite = true,
                ),
            ),
            existingUris = setOf("content://media/1"),
        )
        assertEquals(6L, plan.entries.single().positionMs)
        assertTrue(plan.entries.single().isFavorite)
        assertEquals(MergeStats(updated = 1, skipped = 1), plan.stats)
    }

    @Test
    fun merge_keeps_matched_tags_and_unions_duplicate_uri_tags() {
        val backup = listOf(
            LibraryBackupEntry("content://media/1", 10L, 100L, false, listOf("动作", " 科幻 ")),
            LibraryBackupEntry("content://media/1", 20L, 200L, true, listOf("科幻", "收藏")),
            LibraryBackupEntry("content://media/missing", 30L, 300L, false, listOf("不应创建")),
        )
        val plan = LibraryBackup.mergeIntoExisting(backup, setOf("content://media/1"))
        assertEquals(
            listOf(
                LibraryBackupEntry("content://media/1", 20L, 200L, true, listOf("动作", "收藏", "科幻")),
            ),
            plan.entries,
        )
        assertEquals(MergeStats(updated = 1, skipped = 2), plan.stats)
        assertEquals(0, plan.stats.tagsAdded)
        assertEquals(0, plan.stats.tagFailures)
    }

    @Test
    fun merge_unmatched_entries_do_not_contribute_tags() {
        val plan = LibraryBackup.mergeIntoExisting(
            backupEntries = listOf(LibraryBackupEntry(uri = "content://media/missing", tags = listOf("孤立标签"))),
            existingUris = setOf("content://media/1"),
        )
        assertTrue(plan.entries.isEmpty())
        assertEquals(MergeStats(updated = 0, skipped = 1), plan.stats)
    }

    @Test
    fun sanitize_entry_clamps_negative_progress_and_clears_non_positive_played_at() {
        val sanitized = LibraryBackup.sanitizeEntry(
            LibraryBackupEntry(
                uri = "content://media/1",
                positionMs = -100L,
                lastPlayedAt = -5L,
                isFavorite = true,
                tags = listOf(" 标签 ", "标签", "bad/name", ""),
            ),
        )
        assertEquals(
            LibraryBackupEntry(
                uri = "content://media/1",
                positionMs = 0L,
                lastPlayedAt = null,
                isFavorite = true,
                tags = listOf("标签"),
            ),
            sanitized,
        )
    }

    @Test
    fun sanitize_tags_normalizes_dedupes_sorts_and_caps() {
        val longName = "a".repeat(25)
        val sanitized = LibraryBackup.sanitizeTags(
            listOf("  b  b ", "a", "b b", "a", "x\ny", "z/w", longName, "   "),
        )
        assertEquals(listOf("a", "b b"), sanitized)
        val many = (40 downTo 1).map { index -> "t$index" }
        val capped = LibraryBackup.sanitizeTags(many)
        assertEquals(LibraryBackup.MAX_TAGS_PER_MEDIA, capped.size)
        assertEquals("t1", capped.first())
    }

    @Test
    fun should_export_covers_progress_favorite_or_tags_only() {
        assertTrue(LibraryBackup.shouldExport(LibraryBackupEntry(uri = "u", positionMs = 1L)))
        assertTrue(LibraryBackup.shouldExport(LibraryBackupEntry(uri = "u", isFavorite = true)))
        assertTrue(LibraryBackup.shouldExport(LibraryBackupEntry(uri = "u", tags = listOf("标签"))))
        assertTrue(LibraryBackup.shouldExport(LibraryBackupEntry(uri = "u", tags = listOf(" 标签 "))))
        assertTrue(LibraryBackup.shouldExport(LibraryBackupEntry(uri = "u", isWatchedCompleted = true)))
        assertTrue(!LibraryBackup.shouldExport(LibraryBackupEntry(uri = "u", positionMs = -5L)))
        assertTrue(
            !LibraryBackup.shouldExport(LibraryBackupEntry(uri = "u", tags = listOf("", "bad/name"))),
        )
    }
}
