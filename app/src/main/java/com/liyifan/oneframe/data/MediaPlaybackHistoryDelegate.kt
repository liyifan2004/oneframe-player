/*
[INPUT]: 依赖 domain（PlaybackSessionRecord、PlaybackSessionStore）、同包 MediaItemDao、PlaybackSessionArchive、RemovedHistoryEntry 与 util.AppLog、kotlinx.coroutines.CancellationException
[OUTPUT]: 导出 internal 类 MediaPlaybackHistoryDelegate（sessions、clearRecords、snapshotPayload、restore、clearRecentlyPlayed、removeHistoryEntry、restoreHistoryEntry）
[POS]: data 层的播放记录查询与清理委托。MediaRepository 暴露的详情页读取、清空记录、会话快照捕获恢复与最近播放/历史单条移除由本类执行；clearRecords 保留已看完标记与观看进度，清空最近播放与移出历史清空标记并删除会话。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import android.database.SQLException
import com.liyifan.oneframe.domain.PlaybackSessionRecord
import com.liyifan.oneframe.domain.PlaybackSessionStore
import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.CancellationException

internal class MediaPlaybackHistoryDelegate(
    private val mediaItemDao: MediaItemDao,
    private val playbackArchive: PlaybackSessionArchive,
    private val playbackSessionStore: PlaybackSessionStore?,
) {
    suspend fun sessions(mediaId: Long): List<PlaybackSessionRecord> = if (mediaId <= 0L) {
        emptyList()
    } else {
        playbackSessionStore?.sessionsForMedia(mediaId).orEmpty()
    }

    /** 清空该媒体的播放会话记录，保留观看进度与媒体级已看完标记；异常记录日志返回 false，取消重抛。 */
    suspend fun clearRecords(mediaId: Long): Boolean {
        if (mediaId <= 0L) return false
        return try {
            playbackArchive.deleteForMedia(listOf(mediaId))
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: SQLException) {
            AppLog.w(TAG, "清空播放记录失败 mediaId=$mediaId", error)
            false
        } catch (error: IllegalStateException) {
            AppLog.w(TAG, "清空播放记录失败 mediaId=$mediaId", error)
            false
        }
    }

    suspend fun snapshotPayload(mediaIds: Collection<Long>): String? = playbackArchive.snapshotPayload(mediaIds)

    suspend fun restore(payload: String) {
        playbackArchive.restoreSnapshot(payload)
    }

    /** 清空最近播放：清空 lastPlayedAt、清除已看完标记并删除全部播放会话，保留观看进度。 */
    suspend fun clearRecentlyPlayed() {
        mediaItemDao.clearRecentPlayed()
        playbackArchive.deleteAll()
    }

    /** 从播放历史移除单条：清空 lastPlayedAt、清除已看完标记并删除该媒体播放会话，保留观看进度与收藏。 */
    suspend fun removeHistoryEntry(mediaId: Long): RemovedHistoryEntry? {
        val item = mediaItemDao.getById(mediaId) ?: return null
        val playedAt = item.lastPlayedAt
        if (playedAt == null || playedAt <= 0L) return null
        val cleared = mediaItemDao.clearLastPlayedAt(mediaId)
        if (cleared <= 0) return null
        playbackArchive.deleteForMedia(listOf(mediaId))
        return RemovedHistoryEntry(
            mediaId = item.id,
            title = item.title,
            previousLastPlayedAt = playedAt,
        )
    }

    suspend fun restoreHistoryEntry(entry: RemovedHistoryEntry): Boolean {
        if (entry.previousLastPlayedAt <= 0L) return false
        return mediaItemDao.restoreLastPlayedAt(
            id = entry.mediaId,
            lastPlayedAt = entry.previousLastPlayedAt,
        ) > 0
    }

    private companion object {
        const val TAG = "MediaPlaybackHistory"
    }
}
