/*
[INPUT]: 依赖同包 MediaType、MediaSearchPolicy.isUnfinished 与 MediaWatchStatusPolicy；仅使用 Kotlin 标准库
[OUTPUT]: 导出 HistoryKey、HistoryProgressKind、HistoryFilter、HistoryRecord（含 isWatchedCompleted）、HistoryStats 与 HistoryPolicy（播放历史条目过滤/去重/倒序、空状态判断、进度分组与进度比例、筛选匹配、累计观看时长与统计汇总）
[POS]: domain 层的播放历史纯规则。HistoryViewModel 用 isEmpty 与 orderIds 生成全部历史顺序，用 matchesFilter 筛选、stats 汇总统计；HistoryScreen 用 progressKind 与 progressFraction 展示观看进度文案与续播进度条，progressKind 委托 MediaWatchStatusPolicy 并接受可选 lastPlayedAt 与 isWatchedCompleted；无 Android 依赖，可直接单元测试。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

/** 播放历史排序与去重所需的最小键；与 data 层实体解耦。 */
data class HistoryKey(
    val id: Long,
    val lastPlayedAt: Long?,
)

/** 观看进度文案分组：播放中、已看完（进度归零且有全长）、已播放（时长未知）。 */
enum class HistoryProgressKind {
    IN_PROGRESS,
    FINISHED,
    PLAYED,
}

/** 播放历史筛选维度：全部、视频、音频、收藏、未看完。 */
enum class HistoryFilter {
    ALL,
    VIDEO,
    AUDIO,
    FAVORITE,
    UNFINISHED,
}

/** 播放历史筛选与统计所需的最小记录；与 data 层实体解耦。 */
data class HistoryRecord(
    val id: Long,
    val mediaType: MediaType,
    val durationMs: Long,
    val positionMs: Long,
    val isFavorite: Boolean,
    val isWatchedCompleted: Boolean = false,
)

/** 播放历史统计摘要：总条数、已看完条数、观看中条数、收藏条数与累计观看时长。 */
data class HistoryStats(
    val totalCount: Int,
    val finishedCount: Int,
    val inProgressCount: Int,
    val favoriteCount: Int,
    val watchedDurationMs: Long,
)

object HistoryPolicy {
    /** lastPlayedAt 为正数才视为播放历史条目。 */
    fun isHistoryEntry(lastPlayedAt: Long?): Boolean = lastPlayedAt != null && lastPlayedAt > 0L

    /** 没有任何有效播放历史条目时为空状态。 */
    fun isEmpty(entries: List<HistoryKey>): Boolean = entries.none { isHistoryEntry(it.lastPlayedAt) }

    /**
     * 历史条目 id 顺序：过滤无效时间戳，按 id 去重并保留最大时间戳，
     * 按 lastPlayedAt 倒序、id 倒序兜底。
     */
    fun orderIds(entries: List<HistoryKey>): List<Long> {
        val latestById = LinkedHashMap<Long, Long>()
        entries.forEach { entry ->
            val playedAt = entry.lastPlayedAt
            if (!isHistoryEntry(playedAt)) return@forEach
            val safePlayedAt = playedAt ?: return@forEach
            val existing = latestById[entry.id]
            if (existing == null || safePlayedAt > existing) {
                latestById[entry.id] = safePlayedAt
            }
        }
        return latestById.entries
            .sortedWith(
                compareByDescending<Map.Entry<Long, Long>> { it.value }
                    .thenByDescending { it.key },
            )
            .map { it.key }
    }

    /**
     * 播放进度分组统一委托 MediaWatchStatusPolicy：
     * 观看中映射为进行中，已看完映射为已看完，未看映射为已播放。
     * 历史记录本身即带播放时间，零进度且有全长按自然播完归零约定视为已看完；
     * 显式传入非正 lastPlayedAt 时按未播放处理。
     */
    fun progressKind(
        positionMs: Long,
        durationMs: Long,
        lastPlayedAt: Long? = null,
        isWatchedCompleted: Boolean = false,
    ): HistoryProgressKind {
        val effectivePlayedAt = lastPlayedAt ?: if (positionMs <= 0L && durationMs > 0L) {
            HISTORY_ENTRY_PLAYED_AT
        } else {
            null
        }
        return when (MediaWatchStatusPolicy.status(positionMs, durationMs, effectivePlayedAt, isWatchedCompleted)) {
            MediaWatchStatus.WATCHED -> HistoryProgressKind.FINISHED
            MediaWatchStatus.IN_PROGRESS -> HistoryProgressKind.IN_PROGRESS
            MediaWatchStatus.UNWATCHED -> HistoryProgressKind.PLAYED
        }
    }

    private const val HISTORY_ENTRY_PLAYED_AT: Long = 1L

    /** 续播进度比例（0..1）；进度或时长非正时返回 0。 */
    fun progressFraction(positionMs: Long, durationMs: Long): Float {
        if (positionMs <= 0L || durationMs <= 0L) return 0f
        return (positionMs.toDouble() / durationMs.toDouble()).toFloat().coerceIn(0f, 1f)
    }

    /** 按筛选维度匹配历史记录；未看完沿用搜索的未看完判定。 */
    fun matchesFilter(record: HistoryRecord, filter: HistoryFilter): Boolean = when (filter) {
        HistoryFilter.ALL -> true
        HistoryFilter.VIDEO -> record.mediaType == MediaType.VIDEO
        HistoryFilter.AUDIO -> record.mediaType == MediaType.AUDIO
        HistoryFilter.FAVORITE -> record.isFavorite
        HistoryFilter.UNFINISHED ->
            MediaSearchPolicy.isUnfinished(
                positionMs = record.positionMs,
                durationMs = record.durationMs,
                isWatchedCompleted = record.isWatchedCompleted,
            )
    }

    /** 按筛选维度过滤历史记录并保持原有顺序。 */
    fun filter(records: List<HistoryRecord>, filter: HistoryFilter): List<HistoryRecord> = records.filter { matchesFilter(it, filter) }

    /**
     * 单条记录的累计观看时长：
     * 已看完计全长，观看中计已观看进度（已知全长时夹取到全长），其余计 0。
     */
    fun watchedDurationMs(
        positionMs: Long,
        durationMs: Long,
        isWatchedCompleted: Boolean = false,
    ): Long = when (progressKind(positionMs, durationMs, isWatchedCompleted = isWatchedCompleted)) {
        HistoryProgressKind.FINISHED -> durationMs.coerceAtLeast(0L)
        HistoryProgressKind.IN_PROGRESS ->
            if (durationMs > 0L) {
                positionMs.coerceIn(0L, durationMs)
            } else {
                positionMs
            }

        HistoryProgressKind.PLAYED -> 0L
    }

    /** 汇总全部历史记录（不受当前筛选影响）的统计摘要。 */
    fun stats(records: List<HistoryRecord>): HistoryStats {
        var finishedCount = 0
        var inProgressCount = 0
        var favoriteCount = 0
        var totalWatchedMs = 0L
        records.forEach { record ->
            when (progressKind(record.positionMs, record.durationMs, isWatchedCompleted = record.isWatchedCompleted)) {
                HistoryProgressKind.FINISHED -> finishedCount++
                HistoryProgressKind.IN_PROGRESS -> inProgressCount++
                HistoryProgressKind.PLAYED -> Unit
            }
            if (record.isFavorite) favoriteCount++
            totalWatchedMs += watchedDurationMs(
                positionMs = record.positionMs,
                durationMs = record.durationMs,
                isWatchedCompleted = record.isWatchedCompleted,
            )
        }
        return HistoryStats(
            totalCount = records.size,
            finishedCount = finishedCount,
            inProgressCount = inProgressCount,
            favoriteCount = favoriteCount,
            watchedDurationMs = totalWatchedMs,
        )
    }
}
