/*
[INPUT]: 依赖同包的 NaturalOrder、HistoryPolicy 与 PlaybackResumePolicy
[OUTPUT]: 导出 ContinueCandidate、ContinueSuggestion、ResumeHistoryEntry 与 ContinueWatchingPolicy（首页继续观看建议与快捷方式目标）
[POS]: domain 层的续播入口规则。候选与目标只按最近播放时间选取，不读取「已播完」等完成标签；primaryIsResume 只表示最近播放条目当前持有未落入片尾阈值的正进度（续播与重新播放的按钮语义），主条目始终是最近播放条目本身。HomeViewModel 把媒体条目映射为 ContinueCandidate 后调用 suggest；ShortcutNavigator 调用 latestResumable。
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
)

object ContinueWatchingPolicy {
    /**
     * 规则：
     * 1. 取最近播放过的条目（lastPlayedAtMs 最大，并列取 id 最大）。
     * 2. 主条目永久指向该条目本身，即使它在上一轮已经播完；「已播完」标签不参与选择。
     * 3. 仅按该条目当前进度决定主按钮语义：正进度未落入片尾 3 秒阈值时为续播；
     *    零进度（含自然播完归零）、片尾阈值内或未知时长零进度为重播（primaryIsResume=false）。
     * 4. 次条目为同目录同类型自然排序的下一个条目；没有下一个时为 null。
     */
    fun suggest(candidates: List<ContinueCandidate>): ContinueSuggestion? {
        val played = candidates.filter { it.lastPlayedAtMs != null }
        val latest = played
            .maxWithOrNull(
                compareBy<ContinueCandidate> { it.lastPlayedAtMs ?: Long.MIN_VALUE }
                    .thenBy { it.id },
            )
            ?: return null
        val siblings = candidates
            .filter {
                it.folderId == latest.folderId &&
                    it.parentPath == latest.parentPath &&
                    it.mediaType == latest.mediaType
            }
            .sortedWith { first, second ->
                val nameComparison = NaturalOrder.compare(first.fileName, second.fileName)
                if (nameComparison != 0) nameComparison else first.id.compareTo(second.id)
            }
        val index = siblings.indexOfFirst { it.id == latest.id }
        val next = if (index >= 0) siblings.getOrNull(index + 1) else null
        return ContinueSuggestion(
            primaryItemId = latest.id,
            nextItemId = next?.id,
            primaryIsResume = hasResumableProgress(latest),
            lastPlayedItemId = latest.id,
            lastPlayedPositionMs = latest.positionMs,
            lastPlayedDurationMs = latest.durationMs,
        )
    }

    /**
     * 从播放历史选取「继续观看」快捷方式目标 id：
     * 1. 过滤 lastPlayedAtMs 为空或非正的条目；
     * 2. 同 id 去重并保留最大时间戳；
     * 3. 按 lastPlayedAtMs 倒序、id 倒序取首个条目，不受完成标签与当前进度影响；
     * 4. 没有有效历史条目返回 null。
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
            .maxWithOrNull(
                compareBy<ResumeHistoryEntry> { it.lastPlayedAtMs ?: Long.MIN_VALUE }
                    .thenBy { it.id },
            )
            ?.id
    }

    /** 仅有未落入片尾阈值的正进度才续播；未知时长但正进度按续播，零进度或片尾内从头重播。 */
    private fun hasResumableProgress(candidate: ContinueCandidate): Boolean {
        if (candidate.positionMs <= 0L) return false
        if (candidate.durationMs <= 0L) return true
        return candidate.positionMs < candidate.durationMs - PlaybackResumePolicy.END_THRESHOLD_MS
    }
}
