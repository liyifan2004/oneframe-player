/*
[INPUT]: 依赖同包的 NaturalOrder 与 MediaWatchStatusPolicy
[OUTPUT]: 导出 ContinueCandidate、ContinueSuggestion 与 ContinueWatchingPolicy（首页继续观看建议）
[POS]: domain 层的续播入口规则。ContinueCandidate/ResumeHistoryEntry 携带 isWatchedCompleted 持久已看完标记；HomeViewModel 把媒体条目映射为 ContinueCandidate 后调用 suggest，得到一键继续/下一个的目标。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

data class ContinueCandidate(
    val id: Long,
    val folderId: Long,
    val parentPath: String,
    val fileName: String,
    val mediaType: String,
    val positionMs: Long,
    val durationMs: Long,
    val lastPlayedAtMs: Long?,
    val isWatchedCompleted: Boolean = false,
)

data class ContinueSuggestion(
    val primaryItemId: Long,
    val nextItemId: Long?,
    val primaryIsResume: Boolean,
    val lastPlayedItemId: Long,
    val lastPlayedPositionMs: Long,
    val lastPlayedDurationMs: Long,
)

/** 静态快捷方式选取继续观看目标所需的最小历史条目；与 data 层实体解耦。 */
data class ResumeHistoryEntry(
    val id: Long,
    val lastPlayedAtMs: Long?,
    val positionMs: Long,
    val durationMs: Long,
    val isWatchedCompleted: Boolean = false,
)

object ContinueWatchingPolicy {
    /**
     * 规则：
     * 1. 取最近播放过的条目（lastPlayedAtMs 最大）。
     * 2. 它有未看完进度（MediaWatchStatusPolicy.isUnfinished，片尾 3 秒内视为已看完）时：一键继续它；同时给出同目录同类型自然排序的下一个。
     * 3. 它已看完（零进度或有播放时间但进度落在片尾阈值内）时：一键开始同目录的下一个。
     * 4. 它已看完且同目录没有下一个时：回退到最近一个未看完的条目；仍没有则返回 null。
     */
    fun suggest(candidates: List<ContinueCandidate>): ContinueSuggestion? {
        val played = candidates.filter { it.lastPlayedAtMs != null }
        val latest = played
            .maxWithOrNull(
                compareBy<ContinueCandidate> { it.lastPlayedAtMs ?: Long.MIN_VALUE }
                    .thenBy { it.id },
            )
            ?: return null
        val latestSuggestion = suggestionFor(candidates, latest)
        if (latestSuggestion != null) return latestSuggestion
        val fallback = played
            .filter { it.id != latest.id && isUnfinishedCandidate(it) }
            .maxWithOrNull(
                compareBy<ContinueCandidate> { it.lastPlayedAtMs ?: Long.MIN_VALUE }
                    .thenBy { it.id },
            )
            ?: return null
        return suggestionFor(candidates, fallback)
    }

    /**
     * 从播放历史选取「继续观看」快捷方式目标 id：
     * 1. 过滤 lastPlayedAtMs 为空或非正的条目；
     * 2. 同 id 去重并保留最大时间戳；
     * 3. 按 lastPlayedAtMs 倒序、id 倒序取首个未看完条目；
     * 4. 未看完要求 positionMs > 0、durationMs > 0 且距片尾超过 3 秒；
     * 5. 没有未看完条目返回 null。
     */
    fun latestResumable(entries: List<ResumeHistoryEntry>): Long? {
        val latestById = LinkedHashMap<Long, ResumeHistoryEntry>()
        entries.forEach { entry ->
            val playedAt = entry.lastPlayedAtMs
            if (!HistoryPolicy.isHistoryEntry(playedAt)) return@forEach
            val safePlayedAt = playedAt ?: return@forEach
            val existing = latestById[entry.id]
            if (existing == null || safePlayedAt > (existing.lastPlayedAtMs ?: Long.MIN_VALUE)) {
                latestById[entry.id] = entry.copy(lastPlayedAtMs = safePlayedAt)
            }
        }
        return latestById.values
            .sortedWith(
                compareByDescending<ResumeHistoryEntry> { it.lastPlayedAtMs ?: Long.MIN_VALUE }
                    .thenByDescending { it.id },
            )
            .firstOrNull { isResumableEntry(it) }
            ?.id
    }

    private fun isResumableEntry(entry: ResumeHistoryEntry): Boolean = entry.durationMs > 0L &&
        MediaWatchStatusPolicy.isUnfinished(
            positionMs = entry.positionMs,
            durationMs = entry.durationMs,
            lastPlayedAt = entry.lastPlayedAtMs,
            isWatchedCompleted = entry.isWatchedCompleted,
        )

    private fun isUnfinishedCandidate(candidate: ContinueCandidate): Boolean = MediaWatchStatusPolicy.isUnfinished(
        positionMs = candidate.positionMs,
        durationMs = candidate.durationMs,
        lastPlayedAt = candidate.lastPlayedAtMs,
        isWatchedCompleted = candidate.isWatchedCompleted,
    )

    private fun suggestionFor(
        candidates: List<ContinueCandidate>,
        target: ContinueCandidate,
    ): ContinueSuggestion? {
        val siblings = candidates
            .filter {
                it.folderId == target.folderId &&
                    it.parentPath == target.parentPath &&
                    it.mediaType == target.mediaType
            }
            .sortedWith { first, second ->
                val nameComparison = NaturalOrder.compare(first.fileName, second.fileName)
                if (nameComparison != 0) nameComparison else first.id.compareTo(second.id)
            }
        val index = siblings.indexOfFirst { it.id == target.id }
        if (index < 0) return null
        val next = siblings.getOrNull(index + 1)
        val afterNext = siblings.getOrNull(index + 2)
        return when {
            isUnfinishedCandidate(target) -> ContinueSuggestion(
                primaryItemId = target.id,
                nextItemId = next?.id,
                primaryIsResume = true,
                lastPlayedItemId = target.id,
                lastPlayedPositionMs = target.positionMs,
                lastPlayedDurationMs = target.durationMs,
            )

            next != null -> ContinueSuggestion(
                primaryItemId = next.id,
                nextItemId = afterNext?.id,
                primaryIsResume = false,
                lastPlayedItemId = target.id,
                lastPlayedPositionMs = target.positionMs,
                lastPlayedDurationMs = target.durationMs,
            )

            else -> null
        }
    }
}
