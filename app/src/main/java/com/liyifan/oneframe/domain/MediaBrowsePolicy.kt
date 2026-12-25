/*
[INPUT]: 依赖 MediaType、NaturalOrder、NumeralOrder、PlaybackResumePolicy.END_THRESHOLD_MS 与同包 MediaTagPair，仅使用 Kotlin 标准库
[OUTPUT]: 导出 MediaSortField、SortDirection、PlaybackFilter、MediaTypeFilter、MediaSortKey 以及过滤判定 matchesPlaybackFilter / matchesMediaTypeFilter / matchesFavorite / mediaIdsForTag、进度归一化 playbackProgress 与比较规则 compareMedia
[POS]: domain 层的目录浏览排序与筛选纯规则。观看状态筛选与 isWatched 统一委托 MediaWatchStatusPolicy（接收可选 lastPlayedAt 与 isWatchedCompleted，识别自然播完归零与持久已看完）。FolderViewModel 用 compareMedia 生成媒体比较器并用观看状态、媒体类型、仅收藏与标签筛选判定筛选候选媒体；mediaIdsForTag 把 media_tags 关联对收敛为指定标签的媒体 id 集合；无 Android 依赖，可直接单元测试。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

enum class MediaSortField {
    NAME,
    NATURAL_DIGITS,
    ADDED_AT,
    DURATION,
    SIZE,
    PROGRESS,
}

enum class SortDirection {
    ASC,
    DESC,
}

enum class PlaybackFilter {
    ALL,
    UNWATCHED,
    IN_PROGRESS,
    WATCHED,
}

enum class MediaTypeFilter {
    ALL,
    VIDEO,
    AUDIO,
}

/** 排序所需的媒体键值；与 data 层实体解耦，由调用方从实体映射。 */
data class MediaSortKey(
    val id: Long = 0L,
    val fileName: String,
    val addedAt: Long,
    val durationMs: Long,
    val sizeBytes: Long,
    val positionMs: Long,
)

object MediaBrowsePolicy {
    /** 观看状态筛选统一委托 MediaWatchStatusPolicy；零进度自然播完条目归入已看完。 */
    fun matchesPlaybackFilter(
        positionMs: Long,
        durationMs: Long,
        filter: PlaybackFilter,
        lastPlayedAt: Long? = null,
        isWatchedCompleted: Boolean = false,
    ): Boolean = when (filter) {
        PlaybackFilter.ALL -> true
        PlaybackFilter.UNWATCHED ->
            MediaWatchStatusPolicy.status(positionMs, durationMs, lastPlayedAt, isWatchedCompleted) ==
                MediaWatchStatus.UNWATCHED
        PlaybackFilter.WATCHED -> isWatched(positionMs, durationMs, lastPlayedAt, isWatchedCompleted)
        PlaybackFilter.IN_PROGRESS ->
            MediaWatchStatusPolicy.status(positionMs, durationMs, lastPlayedAt, isWatchedCompleted) ==
                MediaWatchStatus.IN_PROGRESS
    }

    fun matchesMediaTypeFilter(mediaType: MediaType, filter: MediaTypeFilter): Boolean = when (filter) {
        MediaTypeFilter.ALL -> true
        MediaTypeFilter.VIDEO -> mediaType == MediaType.VIDEO
        MediaTypeFilter.AUDIO -> mediaType == MediaType.AUDIO
    }

    /** 仅收藏筛选：未开启时全部匹配，开启时只保留 isFavorite 为真的条目。 */
    fun matchesFavorite(isFavorite: Boolean, onlyFavorites: Boolean): Boolean = !onlyFavorites || isFavorite

    /**
     * 标签筛选：tagId 为 null 返回 null 表示不筛选；
     * 非 null 返回关联该标签的媒体 id 集合，无关联返回空集合，重复关联对去重。
     */
    fun mediaIdsForTag(tagId: Long?, pairs: List<MediaTagPair>): Set<Long>? {
        if (tagId == null) return null
        return pairs.asSequence()
            .filter { pair -> pair.tagId == tagId }
            .map { pair -> pair.mediaId }
            .toSet()
    }

    /** 判断媒体是否通过标签筛选：允许集合为 null 表示不筛选。 */
    fun matchesTag(mediaId: Long, allowedMediaIds: Set<Long>?): Boolean = allowedMediaIds == null || mediaId in allowedMediaIds

    /** 已看完判定统一委托 MediaWatchStatusPolicy（含零进度自然播完归零语义）。 */
    fun isWatched(
        positionMs: Long,
        durationMs: Long,
        lastPlayedAt: Long? = null,
        isWatchedCompleted: Boolean = false,
    ): Boolean = MediaWatchStatusPolicy.isWatched(positionMs, durationMs, lastPlayedAt, isWatchedCompleted)

    /** 播放进度归一化到 0.0–1.0；时长非正时视为 0.0。 */
    fun playbackProgress(positionMs: Long, durationMs: Long): Double {
        if (durationMs <= 0L) return 0.0
        return positionMs.coerceIn(0L, durationMs).toDouble() / durationMs.toDouble()
    }

    /**
     * 比较两个媒体键。
     * 主键比较结果按 [direction] 取反；主键相等时始终按文件名自然序升序、再按 id 升序兜底，保证全序与稳定。
     */
    fun compareMedia(
        first: MediaSortKey,
        second: MediaSortKey,
        field: MediaSortField,
        direction: SortDirection,
    ): Int {
        val primary = when (field) {
            MediaSortField.NAME -> NaturalOrder.compare(first.fileName, second.fileName)
            MediaSortField.NATURAL_DIGITS -> NumeralOrder.compare(first.fileName, second.fileName)
            MediaSortField.ADDED_AT -> first.addedAt.compareTo(second.addedAt)
            MediaSortField.DURATION -> first.durationMs.compareTo(second.durationMs)
            MediaSortField.SIZE -> first.sizeBytes.compareTo(second.sizeBytes)
            MediaSortField.PROGRESS -> playbackProgress(first.positionMs, first.durationMs)
                .compareTo(playbackProgress(second.positionMs, second.durationMs))
        }
        val directed = if (direction == SortDirection.DESC) -primary else primary
        if (directed != 0) return directed
        val nameTieBreak = if (field == MediaSortField.NATURAL_DIGITS) {
            NumeralOrder.compare(first.fileName, second.fileName)
        } else {
            NaturalOrder.compare(first.fileName, second.fileName)
        }
        if (nameTieBreak != 0) return nameTieBreak
        return first.id.compareTo(second.id)
    }
}
