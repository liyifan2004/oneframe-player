/*
[INPUT]: 依赖 JUnit 4；依赖主源码 domain.ContinueWatchingPolicy、ContinueCandidate
[OUTPUT]: 导出 ContinueWatchingPolicyTest（首页继续观看建议规则测试）
[POS]: domain 层续播入口规则的单元测试。覆盖第二轮播放仍指向当前条目、片尾阈值与零进度改为重播语义、主次条目语义不重复、目录隔离与自然排序，以及判定源码不读取已播完标记的门禁。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ContinueWatchingPolicyTest {
    private fun item(
        id: Long,
        fileName: String,
        positionMs: Long = 0L,
        durationMs: Long = 60_000L,
        lastPlayedAtMs: Long? = null,
        folderId: Long = 1L,
        parentPath: String = "",
        mediaType: String = "VIDEO",
    ): ContinueCandidate = ContinueCandidate(
        id = id,
        folderId = folderId,
        parentPath = parentPath,
        fileName = fileName,
        mediaType = mediaType,
        positionMs = positionMs,
        durationMs = durationMs,
        lastPlayedAtMs = lastPlayedAtMs,
    )

    @Test
    fun suggest_returns_null_when_nothing_was_played() {
        val result = ContinueWatchingPolicy.suggest(
            listOf(item(1, "ep1.mp4"), item(2, "ep2.mp4")),
        )
        assertNull(result)
    }

    @Test
    fun suggest_resumes_latest_unfinished_item_and_offers_next() {
        val result = ContinueWatchingPolicy.suggest(
            listOf(
                item(1, "ep1.mp4", positionMs = 5_000L, lastPlayedAtMs = 100L),
                item(2, "ep2.mp4", positionMs = 20_000L, lastPlayedAtMs = 200L),
                item(3, "ep10.mp4", positionMs = 10_000L, lastPlayedAtMs = 50L),
            ),
        )
        val suggestion = result!!
        assertEquals(2L, suggestion.primaryItemId)
        assertEquals(3L, suggestion.nextItemId)
        assertTrue(suggestion.primaryIsResume)
        assertEquals(2L, suggestion.lastPlayedItemId)
        assertEquals(20_000L, suggestion.lastPlayedPositionMs)
    }

    @Test
    fun suggest_uses_natural_file_name_order_for_next_item() {
        val result = ContinueWatchingPolicy.suggest(
            listOf(
                item(1, "ep2.mp4", positionMs = 1_000L, lastPlayedAtMs = 100L),
                item(2, "ep10.mp4", positionMs = 2_000L, lastPlayedAtMs = 200L),
                item(3, "ep11.mp4"),
            ),
        )
        val suggestion = result!!
        assertEquals(2L, suggestion.primaryItemId)
        assertEquals(3L, suggestion.nextItemId)
    }

    @Test
    fun second_round_progress_after_folder_was_fully_watched_resumes_current_item() {
        // 第一轮已全部播完不再作为候选条件：第二轮刚播开头仍指向当前视频并以续播语义提供下一个。
        val result = ContinueWatchingPolicy.suggest(
            listOf(
                item(1, "1.4-因果.mp4", positionMs = 3_000L, lastPlayedAtMs = 200L),
                item(2, "1.5-决策.mp4", positionMs = 0L, lastPlayedAtMs = 100L),
            ),
        )
        val suggestion = result!!
        assertEquals(1L, suggestion.primaryItemId)
        assertEquals(2L, suggestion.nextItemId)
        assertTrue(suggestion.primaryIsResume)
        assertEquals(1L, suggestion.lastPlayedItemId)
    }

    @Test
    fun latest_at_full_position_keeps_primary_item_and_uses_replay_semantics() {
        val result = ContinueWatchingPolicy.suggest(
            listOf(
                item(1, "ep1.mp4", positionMs = 60_000L, lastPlayedAtMs = 200L),
                item(2, "ep2.mp4", lastPlayedAtMs = 100L),
            ),
        )
        val suggestion = result!!
        assertEquals(1L, suggestion.primaryItemId)
        assertEquals(2L, suggestion.nextItemId)
        assertFalse(suggestion.primaryIsResume)
        assertEquals(1L, suggestion.lastPlayedItemId)
    }

    @Test
    fun latest_within_end_threshold_keeps_primary_item_and_uses_replay_semantics() {
        val result = ContinueWatchingPolicy.suggest(
            listOf(
                item(1, "ep1.mp4", positionMs = 57_000L, lastPlayedAtMs = 200L),
                item(2, "ep2.mp4", lastPlayedAtMs = 100L),
            ),
        )
        val suggestion = result!!
        assertEquals(1L, suggestion.primaryItemId)
        assertEquals(2L, suggestion.nextItemId)
        assertFalse(suggestion.primaryIsResume)
    }

    @Test
    fun latest_at_end_threshold_boundary_is_replay_but_one_ms_before_is_resume() {
        val atBoundary = ContinueWatchingPolicy.suggest(
            listOf(item(1, "ep1.mp4", positionMs = 57_000L, lastPlayedAtMs = 200L)),
        )!!
        assertFalse(atBoundary.primaryIsResume)
        val beforeBoundary = ContinueWatchingPolicy.suggest(
            listOf(item(1, "ep1.mp4", positionMs = 56_999L, lastPlayedAtMs = 200L)),
        )!!
        assertTrue(beforeBoundary.primaryIsResume)
    }

    @Test
    fun latest_with_zero_position_keeps_primary_item_and_uses_replay_semantics() {
        val result = ContinueWatchingPolicy.suggest(
            listOf(
                item(1, "ep1.mp4", positionMs = 0L, lastPlayedAtMs = 100L),
                item(2, "ep2.mp4", positionMs = 0L, lastPlayedAtMs = null),
                item(3, "ep3.mp4"),
            ),
        )
        val suggestion = result!!
        assertEquals(1L, suggestion.primaryItemId)
        assertEquals(2L, suggestion.nextItemId)
        assertFalse(suggestion.primaryIsResume)
        assertEquals(1L, suggestion.lastPlayedItemId)
    }

    @Test
    fun latest_with_unknown_duration_and_positive_progress_resumes_current_item() {
        val result = ContinueWatchingPolicy.suggest(
            listOf(item(1, "ep1.mp4", positionMs = 12_000L, durationMs = 0L, lastPlayedAtMs = 200L)),
        )!!
        assertEquals(1L, result.primaryItemId)
        assertTrue(result.primaryIsResume)
    }

    @Test
    fun latest_finished_item_never_falls_back_to_older_unfinished_item() {
        val result = ContinueWatchingPolicy.suggest(
            listOf(
                item(1, "ep1.mp4", positionMs = 30_000L, lastPlayedAtMs = 100L),
                item(2, "ep2.mp4", positionMs = 0L, lastPlayedAtMs = 200L),
            ),
        )!!
        assertEquals(2L, result.primaryItemId)
        assertNull(result.nextItemId)
        assertFalse(result.primaryIsResume)
        assertEquals(2L, result.lastPlayedItemId)
    }

    @Test
    fun latest_finished_last_in_directory_still_returns_primary_with_null_next() {
        val result = ContinueWatchingPolicy.suggest(
            listOf(
                item(1, "ep1.mp4", positionMs = 30_000L, lastPlayedAtMs = 100L),
                item(2, "ep2.mp4", positionMs = 0L, lastPlayedAtMs = 200L),
            ),
        )!!
        assertEquals(2L, result.primaryItemId)
        assertNull(result.nextItemId)
    }

    @Test
    fun suggest_picks_latest_by_id_when_timestamps_tie() {
        val result = ContinueWatchingPolicy.suggest(
            listOf(
                item(1, "ep1.mp4", positionMs = 5_000L, lastPlayedAtMs = 200L),
                item(2, "ep2.mp4", positionMs = 6_000L, lastPlayedAtMs = 200L),
            ),
        )!!
        assertEquals(2L, result.primaryItemId)
    }

    @Test
    fun suggest_only_considers_siblings_in_same_folder_path_and_media_type() {
        val result = ContinueWatchingPolicy.suggest(
            listOf(
                item(1, "ep1.mp4", positionMs = 10_000L, lastPlayedAtMs = 100L, parentPath = "Season1"),
                item(2, "ep2.mp4", parentPath = "Season2"),
                item(3, "ep1.mp3", parentPath = "Season1", mediaType = "AUDIO"),
                item(4, "ep2.mp4", positionMs = 15_000L, lastPlayedAtMs = 200L, parentPath = "Season1"),
            ),
        )
        val suggestion = result!!
        assertEquals(4L, suggestion.primaryItemId)
        assertNull(suggestion.nextItemId)
    }

    @Test
    fun policy_decision_source_never_reads_watched_completed_flag_or_watch_status() {
        val workingDir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        val mainJavaDir = KotlinSourceScanner.resolveMainJavaDir(workingDir)
        val source = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "domain/ContinueWatchingPolicy.kt" }
            .readText(Charsets.UTF_8)
        val code = KotlinSourceScanner.maskNonCode(source)
        assertFalse("继续播放候选与按钮语义不得读取 isWatchedCompleted", code.contains("isWatchedCompleted"))
        assertFalse("继续播放候选与按钮语义不得调用 MediaWatchStatusPolicy", code.contains("MediaWatchStatusPolicy"))
        assertFalse("继续播放候选与按钮语义不得使用 isUnfinished/isWatched 完成判定", code.contains("isUnfinished") || code.contains("isWatched("))
        val candidateStart = code.indexOf("data class ContinueCandidate(")
        val candidateEnd = code.indexOf("data class ContinueSuggestion(", candidateStart)
        assertTrue("应找到 ContinueCandidate 声明", candidateStart >= 0 && candidateEnd > candidateStart)
        assertFalse(
            "ContinueCandidate 不得携带 isWatchedCompleted 字段，避免完成标签进入候选选择",
            code.substring(candidateStart, candidateEnd).contains("isWatchedCompleted"),
        )
    }
}
