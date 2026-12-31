/*
[INPUT]: 依赖同包 PlaybackResumePolicy.END_THRESHOLD_MS
[OUTPUT]: 导出 MediaWatchStatus（UNWATCHED / IN_PROGRESS / WATCHED）与 MediaWatchStatusPolicy（status、isWatched、isUnfinished、progressPercent、unfinishedProgressFraction、currentPlaybackPositionMs；支持持久已看完标记 isWatchedCompleted）
[POS]: domain 层的媒体观看状态权威纯规则。目录、搜索、收藏、历史与首页统一据此判定「未看/观看中/已看完」：持久已看完标记成立即永远 WATCHED；否则正进度按片尾 3 秒阈值判定，零进度但存在播放时间与有效时长视为自然播完归零后的已看完；HistoryPolicy 与 MediaBrowsePolicy 均委托本规则；currentPlaybackPositionMs 提供不读取完成标签的当前播放进度位置供目录外展示。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

enum class MediaWatchStatus {
    UNWATCHED,
    IN_PROGRESS,
    WATCHED,
}

object MediaWatchStatusPolicy {
    /**
     * 观看状态：
     * - 正进度且距片尾 3 秒内为已看完；其余正进度为观看中；
     * - 零进度（自然播完归零）但 lastPlayedAt > 0 且 durationMs > 0 为已看完；
     * - 其余零进度为未看。
     * lastPlayedAt 未提供时按未看处理，保持仅凭进度无法区分已看完与未看的保守语义。
     */
    fun status(
        positionMs: Long,
        durationMs: Long,
        lastPlayedAt: Long? = null,
        isWatchedCompleted: Boolean = false,
    ): MediaWatchStatus = when {
        isWatchedCompleted -> MediaWatchStatus.WATCHED
        positionMs > 0L -> {
            if (durationMs > 0L &&
                positionMs >= durationMs - PlaybackResumePolicy.END_THRESHOLD_MS
            ) {
                MediaWatchStatus.WATCHED
            } else {
                MediaWatchStatus.IN_PROGRESS
            }
        }
        lastPlayedAt != null && lastPlayedAt > 0L && durationMs > 0L -> MediaWatchStatus.WATCHED
        else -> MediaWatchStatus.UNWATCHED
    }

    /** 视为已看完：持久已看完标记成立，或正进度落在片尾阈值内，或零进度且存在播放时间与有效时长。 */
    fun isWatched(
        positionMs: Long,
        durationMs: Long,
        lastPlayedAt: Long? = null,
        isWatchedCompleted: Boolean = false,
    ): Boolean = status(positionMs, durationMs, lastPlayedAt, isWatchedCompleted) == MediaWatchStatus.WATCHED

    /** 视为未看完：持久已看完标记未成立且仅有正进度未达到已看完阈值。 */
    fun isUnfinished(
        positionMs: Long,
        durationMs: Long,
        lastPlayedAt: Long? = null,
        isWatchedCompleted: Boolean = false,
    ): Boolean = status(positionMs, durationMs, lastPlayedAt, isWatchedCompleted) == MediaWatchStatus.IN_PROGRESS

    /** 缩略图续播进度条比例：仅观看中条目显示进度，未看/已看完返回 0 不绘制进度条。 */
    fun unfinishedProgressFraction(
        positionMs: Long,
        durationMs: Long,
        lastPlayedAt: Long? = null,
        isWatchedCompleted: Boolean = false,
    ): Float = if (status(positionMs, durationMs, lastPlayedAt, isWatchedCompleted) == MediaWatchStatus.IN_PROGRESS) {
        HistoryPolicy.progressFraction(positionMs, durationMs)
    } else {
        0f
    }

    /** 观看百分比（0..100），仅用于观看中状态；无有效时长返回 null。 */
    fun progressPercent(positionMs: Long, durationMs: Long): Int? {
        if (durationMs <= 0L || positionMs <= 0L) return null
        return ((positionMs.toDouble() / durationMs.toDouble()) * 100.0)
            .toInt().coerceIn(0, 100)
    }

    /**
     * 当前播放进度位置：用于「已导入文件夹」之外的位置展示当前播放进度，不读取 isWatchedCompleted 完成标签。
     * 正进度夹取到已知全长；零进度但存在播放时间且时长已知（自然播完归零）返回全长；其余返回 0。
     */
    fun currentPlaybackPositionMs(
        positionMs: Long,
        durationMs: Long,
        lastPlayedAt: Long?,
    ): Long = when {
        positionMs > 0L -> if (durationMs > 0L) positionMs.coerceAtMost(durationMs) else positionMs
        positionMs == 0L && durationMs > 0L && lastPlayedAt != null && lastPlayedAt > 0L -> durationMs
        else -> 0L
    }
}
