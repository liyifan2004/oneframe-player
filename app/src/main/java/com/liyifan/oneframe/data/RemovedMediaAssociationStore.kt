/*
[INPUT]: 依赖 android.content.Context、java.util.Base64、util.AppLog 与同包 AppPreferences
[OUTPUT]: 导出 RemovedMediaAssociationAccess 接口（recordRemoved、readRemovedAt、removeRecorded）与实现类 RemovedMediaAssociationStore（单键编码媒体 URI 与移除时间毫秒）
[POS]: data 层的可逆移除外挂关联软删除账本。可逆移除媒体时记录 URI 与移除时间而不删除字幕/歌词关联；清理超过 24 小时且仍不在媒体库中的条目后由 MediaRepository 删除对应关联。全部读写经 AppPreferences 捕获异常并记录 AppLog，损坏行跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import android.content.Context
import com.liyifan.oneframe.util.AppLog
import java.util.Base64

/** 被可逆移除媒体的 URI 与移除时间账本读写边界，供 MediaRepository 注入与测试替换。 */
interface RemovedMediaAssociationAccess {
    /** 记录给定媒体 URI 的移除时间毫秒，已有记录被覆盖；空集合直接返回 true。 */
    fun recordRemoved(mediaUris: Collection<String>, removedAtMs: Long): Boolean

    /** 读取全部记录（媒体 URI 到移除时间毫秒）。 */
    fun readRemovedAt(): Map<String, Long>

    /** 删除给定媒体 URI 的记录；空集合或没有匹配记录时返回 true。 */
    fun removeRecorded(mediaUris: Collection<String>): Boolean
}

class RemovedMediaAssociationStore internal constructor(
    private val preferences: AppPreferences,
) : RemovedMediaAssociationAccess {
    constructor(context: Context) : this(AppPreferences(context, PREFERENCES_NAME, TAG))

    private val lock = Any()

    override fun recordRemoved(mediaUris: Collection<String>, removedAtMs: Long): Boolean {
        val uris = mediaUris.filter { it.isNotBlank() }.distinct()
        if (uris.isEmpty()) return true
        synchronized(lock) {
            val updated = readEntriesLocked().toMutableMap()
            uris.forEach { uri -> updated[uri] = removedAtMs }
            return writeEntriesLocked(updated)
        }
    }

    override fun readRemovedAt(): Map<String, Long> = synchronized(lock) {
        readEntriesLocked()
    }

    override fun removeRecorded(mediaUris: Collection<String>): Boolean {
        val targets = mediaUris.filter { it.isNotBlank() }.toSet()
        if (targets.isEmpty()) return true
        synchronized(lock) {
            val current = readEntriesLocked()
            if (current.keys.none { uri -> uri in targets }) return true
            val updated = current.filterKeys { uri -> uri !in targets }
            return writeEntriesLocked(updated)
        }
    }

    private fun readEntriesLocked(): Map<String, Long> {
        val raw = preferences.getString(KEY_ENTRIES, "读取移除媒体关联账本失败") ?: return emptyMap()
        if (raw.isBlank()) return emptyMap()
        val entries = LinkedHashMap<String, Long>()
        raw.split('\n').forEach { line ->
            if (line.isBlank()) return@forEach
            val separator = line.lastIndexOf(':')
            if (separator <= 0) {
                AppLog.w(TAG, "跳过损坏的移除媒体关联账本条目")
                return@forEach
            }
            val uri = decodeUri(line.substring(0, separator))
            val removedAt = line.substring(separator + 1).toLongOrNull()
            if (uri == null || removedAt == null || removedAt <= 0L) {
                AppLog.w(TAG, "跳过损坏的移除媒体关联账本条目")
                return@forEach
            }
            entries[uri] = removedAt
        }
        return entries
    }

    private fun writeEntriesLocked(entries: Map<String, Long>): Boolean {
        if (entries.isEmpty()) {
            return preferences.removeAll(listOf(KEY_ENTRIES), "清空移除媒体关联账本失败")
        }
        val encoded = entries.entries.joinToString("\n") { (uri, removedAt) ->
            "${encodeUri(uri)}:$removedAt"
        }
        if (encoded.isBlank()) {
            return preferences.removeAll(listOf(KEY_ENTRIES), "清空移除媒体关联账本失败")
        }
        return preferences.putString(KEY_ENTRIES, encoded, "保存移除媒体关联账本失败")
    }

    private fun encodeUri(uri: String): String = Base64.getUrlEncoder().withoutPadding().encodeToString(uri.toByteArray(Charsets.UTF_8))

    private fun decodeUri(encoded: String): String? = try {
        String(Base64.getUrlDecoder().decode(encoded), Charsets.UTF_8)
    } catch (error: IllegalArgumentException) {
        AppLog.w(TAG, "解码移除媒体 URI 失败", error)
        null
    }

    private companion object {
        const val TAG = "RemovedMediaAssociationStore"
        const val PREFERENCES_NAME = "removed_media_associations"
        const val KEY_ENTRIES = "entries"
    }
}
