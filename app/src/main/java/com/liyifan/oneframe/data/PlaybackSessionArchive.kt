/*
[INPUT]: 依赖同包 PlaybackSessionDao、PlaybackSessionArchiveDao、PlaybackSessionEntity、PlaybackSessionRangeEntity 与 domain.BackupJson（解析、对象取值与转义）
[OUTPUT]: 导出 PlaybackSessionSnapshotCodec（encode/decode 会话与区间快照）与 internal PlaybackSessionArchive（snapshotPayload、restoreSnapshot、deleteForMedia、deleteAll）
[POS]: data 层的播放会话快照与批量清理支撑。供重置观看进度、移出历史、清空最近播放与移除媒体的撤销路径在删除前捕获会话并恢复；非法载荷抛出 IllegalArgumentException 使撤销事务回滚。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import com.liyifan.oneframe.domain.BackupJson
import com.liyifan.oneframe.domain.BackupJsonArray
import com.liyifan.oneframe.domain.BackupJsonBoolean
import com.liyifan.oneframe.domain.BackupJsonFormatException
import com.liyifan.oneframe.domain.BackupJsonNumber
import com.liyifan.oneframe.domain.BackupJsonObject
import com.liyifan.oneframe.domain.BackupJsonString
import com.liyifan.oneframe.domain.BackupJsonValue

internal data class PlaybackSessionSnapshotEntry(
    val session: PlaybackSessionEntity,
    val ranges: List<PlaybackSessionRangeEntity>,
)

internal object PlaybackSessionSnapshotCodec {
    private const val SNAPSHOT_QUERY_CHUNK_SIZE = 400

    fun encode(entries: List<PlaybackSessionSnapshotEntry>): String = buildString {
        append('{').append(BackupJson.quote("sessions")).append(":[")
        entries.forEachIndexed { index, entry ->
            if (index > 0) append(',')
            val session = entry.session
            append('{')
            append("\"id\":").append(session.id)
            append(",\"mediaId\":").append(session.mediaId)
            append(",\"startedAt\":").append(session.startedAt)
            append(",\"endedAt\":").append(session.endedAt)
            append(",\"lastPositionMs\":").append(session.lastPositionMs)
            append(",\"completed\":").append(session.completed)
            append(",\"source\":").append(BackupJson.quote(session.source))
            append(",\"ranges\":[")
            entry.ranges.forEachIndexed { rangeIndex, range ->
                if (rangeIndex > 0) append(',')
                append('{')
                append("\"startMs\":").append(range.startMs)
                append(",\"endMs\":").append(range.endMs)
                append('}')
            }
            append("]}")
        }
        append("]}")
    }

    fun decode(raw: String): List<PlaybackSessionSnapshotEntry> {
        val root = try {
            BackupJson.parseObject(raw)
        } catch (error: BackupJsonFormatException) {
            invalidSnapshot("Playback session snapshot is not a valid JSON object", error)
        }
        val sessions = root["sessions"] as? BackupJsonArray
            ?: invalidSnapshot("Playback session snapshot is missing sessions array")
        return sessions.items.map(::decodeEntry)
    }

    private fun decodeEntry(item: BackupJsonValue): PlaybackSessionSnapshotEntry {
        val obj = item as? BackupJsonObject
            ?: invalidSnapshot("Playback session snapshot entry must be an object")
        val session = PlaybackSessionEntity(
            id = obj.requiredLong("id"),
            mediaId = obj.requiredLong("mediaId"),
            startedAt = obj.requiredLong("startedAt"),
            endedAt = obj.requiredLong("endedAt"),
            lastPositionMs = obj.requiredLong("lastPositionMs"),
            completed = obj.requiredBoolean("completed"),
            source = obj.requiredString("source"),
        )
        val ranges = (obj.entries["ranges"] as? BackupJsonArray)
            ?: invalidSnapshot("Playback session snapshot is missing ranges array")
        val decodedRanges = ranges.items.map { rangeItem ->
            val rangeObj = rangeItem as? BackupJsonObject
                ?: invalidSnapshot("Playback session range must be an object")
            PlaybackSessionRangeEntity(
                sessionId = session.id,
                startMs = rangeObj.requiredLong("startMs"),
                endMs = rangeObj.requiredLong("endMs"),
            )
        }
        return PlaybackSessionSnapshotEntry(session = session, ranges = decodedRanges)
    }

    private fun invalidSnapshot(message: String, cause: Throwable? = null): Nothing = throw IllegalArgumentException(message, cause)

    private fun BackupJsonObject.requiredLong(field: String): Long {
        val number = this.entries[field] as? BackupJsonNumber
            ?: invalidSnapshot("Playback session snapshot field $field must be a number")
        val value = number.value
        if (!value.isFinite() || value != kotlin.math.floor(value)) {
            invalidSnapshot("Playback session snapshot field $field must be an integer")
        }
        return value.toLong()
    }

    private fun BackupJsonObject.requiredBoolean(field: String): Boolean {
        val flag = this.entries[field] as? BackupJsonBoolean
            ?: invalidSnapshot("Playback session snapshot field $field must be a boolean")
        return flag.value
    }

    private fun BackupJsonObject.requiredString(field: String): String {
        val text = this.entries[field] as? BackupJsonString
            ?: invalidSnapshot("Playback session snapshot field $field must be a string")
        return text.value
    }

    fun chunkIds(ids: Collection<Long>): List<List<Long>> = ids.distinct().filter { it > 0L }.chunked(SNAPSHOT_QUERY_CHUNK_SIZE)
}

internal class PlaybackSessionArchive(
    private val sessionDao: PlaybackSessionDao?,
    private val archiveDao: PlaybackSessionArchiveDao?,
) {
    /** 读取指定媒体全部会话与区间编码为快照载荷；未注入 DAO 或无可捕获会话时返回 null。 */
    suspend fun snapshotPayload(mediaIds: Collection<Long>): String? {
        val sessionDao = sessionDao ?: return null
        val archiveDao = archiveDao ?: return null
        val chunks = PlaybackSessionSnapshotCodec.chunkIds(mediaIds)
        if (chunks.isEmpty()) return null
        val entries = mutableListOf<PlaybackSessionSnapshotEntry>()
        for (chunk in chunks) {
            val sessions = archiveDao.getSessionsForMediaIds(chunk)
            for (session in sessions) {
                entries += PlaybackSessionSnapshotEntry(
                    session = session,
                    ranges = sessionDao.getRanges(session.id),
                )
            }
        }
        if (entries.isEmpty()) return null
        return PlaybackSessionSnapshotCodec.encode(entries)
    }

    /** 按快照写回会话与区间；载荷非法或写入失败抛出异常使撤销事务回滚。 */
    suspend fun restoreSnapshot(payload: String) {
        val sessionDao = checkNotNull(sessionDao) { "Playback session store is not injected" }
        val entries = PlaybackSessionSnapshotCodec.decode(payload)
        for (entry in entries) {
            sessionDao.insertSessionWithRanges(entry.session, entry.ranges)
        }
    }

    /** 删除指定媒体的全部播放会话与区间；空集合或未注入 DAO 时安全空转。 */
    suspend fun deleteForMedia(mediaIds: Collection<Long>) {
        val archiveDao = archiveDao ?: return
        for (chunk in PlaybackSessionSnapshotCodec.chunkIds(mediaIds)) {
            archiveDao.deleteSessionsForMediaIds(chunk)
        }
    }

    /** 删除全部媒体的播放会话与区间。 */
    suspend fun deleteAll() {
        archiveDao?.deleteAllSessions()
    }
}
