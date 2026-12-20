/*
[INPUT]: 依赖 Kotlin 标准库、java.net.URI、java.util.Locale；依赖 domain（MediaType、NaturalOrder、NetworkMediaPolicy）
[OUTPUT]: 导出 NetworkMediaEntry、NetworkMediaPlayback、NetworkMediaRemovalSnapshot、NetworkMediaHistoryPersistResult 与 persistNetworkMediaHistory、persistNetworkMediaHistorySuspending（挂起写入，承接 suspend 写盘）、NetworkMediaHistoryPolicy（normalizeUrl/urlKey/updateRecent/toggleFavorite/removeEntry/updateEntry/clearRecentKeepFavorites/sortEntries/savedMetadataFor/playbackFor/removalSnapshot/restoreRemoval 与上限常量）、NetworkMediaHistoryCodec（encode/decode 与上限常量）
[POS]: ui/home 的网络媒体历史纯规则与编解码层。标题回退函数接受可选本地化 fallbackTitle；updateEntry 支持编辑链接与标题并保留收藏/最近使用时间，非法或重复链接拒绝；playbackFor 生成播放交接元数据并仅在标题/类型缺失时回退推导；删除撤销只把被删条目按原索引插回当前列表（已存在忽略），不覆盖后续修改；persistNetworkMediaHistory 与挂起版本 persistNetworkMediaHistorySuspending 按写盘结果返回新列表或回滚原列表，供弹窗在 IO 写盘后主线程更新或回滚。收藏条目始终置顶并独立于最近 10 条上限，最近记录按使用时间倒序；单行转义文本写入 SharedPreferences，坏数据回退空列表，不依赖 Android。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.home

import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.NaturalOrder
import com.liyifan.oneframe.domain.NetworkMediaPolicy
import java.net.URI
import java.util.Locale

data class NetworkMediaEntry(
    val url: String,
    val title: String,
    val mediaType: MediaType? = null,
    val isFavorite: Boolean = false,
    val lastUsedAt: Long = 0L,
)

/** 删除前快照：保存规范化排序前的完整列表与原条目位置，供会话内撤销提示按原索引插回。 */
data class NetworkMediaRemovalSnapshot(
    val entries: List<NetworkMediaEntry>,
    val removed: NetworkMediaEntry,
    val index: Int,
)

/** 网络媒体交给播放页的交接数据：保存标题与媒体类型，仅缺失时回退 URL 推导。 */
data class NetworkMediaPlayback(
    val url: String,
    val title: String,
    val mediaType: MediaType,
)

/** 网络媒体历史写盘结果：成功采用更新后列表，失败回滚到写盘前的列表。 */
data class NetworkMediaHistoryPersistResult(
    val entries: List<NetworkMediaEntry>,
    val saved: Boolean,
)

/** 尝试持久化更新后的网络媒体列表：写盘成功返回新列表，失败返回原列表供界面回滚。 */
internal fun persistNetworkMediaHistory(
    current: List<NetworkMediaEntry>,
    updated: List<NetworkMediaEntry>,
    write: (List<NetworkMediaEntry>) -> Boolean,
): NetworkMediaHistoryPersistResult {
    val saved = write(updated)
    return persistNetworkMediaHistoryResult(current, updated, saved)
}

/** 挂起版本写盘结果：承接在 IO 线程执行并返回布尔结果的 suspend 写盘，成功采用新列表，失败回滚原列表。 */
internal suspend fun persistNetworkMediaHistorySuspending(
    current: List<NetworkMediaEntry>,
    updated: List<NetworkMediaEntry>,
    write: suspend (List<NetworkMediaEntry>) -> Boolean,
): NetworkMediaHistoryPersistResult {
    val saved = write(updated)
    return persistNetworkMediaHistoryResult(current, updated, saved)
}

private fun persistNetworkMediaHistoryResult(
    current: List<NetworkMediaEntry>,
    updated: List<NetworkMediaEntry>,
    saved: Boolean,
): NetworkMediaHistoryPersistResult = if (saved) {
    NetworkMediaHistoryPersistResult(entries = updated, saved = true)
} else {
    NetworkMediaHistoryPersistResult(entries = current, saved = false)
}

object NetworkMediaHistoryPolicy {
    const val MAX_RECENT: Int = 10
    const val MAX_ENTRIES: Int = 20
    const val MAX_TITLE_LENGTH: Int = 200
    val MAX_URL_LENGTH: Int = NetworkMediaPolicy.MAX_URL_LENGTH

    /** 去除首尾空白后按 NetworkMediaPolicy 校验；合法返回规范化 URL，否则返回 null。 */
    fun normalizeUrl(raw: String): String? {
        val trimmed = raw.trim()
        return if (NetworkMediaPolicy.validateNetworkUrl(trimmed) == null) trimmed else null
    }

    /** 去重键：scheme 与 host 小写，用户信息/端口/路径/查询/片段保持原大小写。 */
    fun urlKey(url: String): String {
        val trimmed = url.trim()
        val parsed = runCatching { URI(trimmed) }.getOrNull() ?: return trimmed
        val scheme = parsed.scheme?.lowercase(Locale.ROOT) ?: return trimmed
        val host = parsed.host?.lowercase(Locale.ROOT) ?: return trimmed
        return buildString {
            append(scheme)
            append("://")
            parsed.rawUserInfo?.let {
                append(it)
                append('@')
            }
            append(host)
            if (parsed.port != -1) {
                append(':')
                append(parsed.port)
            }
            parsed.rawPath?.let(::append)
            parsed.rawQuery?.let {
                append('?')
                append(it)
            }
            parsed.rawFragment?.let {
                append('#')
                append(it)
            }
        }
    }

    /** 过滤非法 URL、补全空标题并裁剪标题长度；无效条目返回 null。fallbackTitle 供调用层本地化传入。 */
    fun sanitizeEntry(
        entry: NetworkMediaEntry,
        fallbackTitle: String = NetworkMediaPolicy.FALLBACK_TITLE,
    ): NetworkMediaEntry? {
        val normalizedUrl = normalizeUrl(entry.url) ?: return null
        val trimmedTitle = entry.title.trim()
        val title = trimmedTitle.ifEmpty { NetworkMediaPolicy.titleFromUrl(normalizedUrl, fallbackTitle) }
        val safeTitle = if (title.length <= MAX_TITLE_LENGTH) title else title.take(MAX_TITLE_LENGTH)
        return entry.copy(
            url = normalizedUrl,
            title = safeTitle,
            lastUsedAt = entry.lastUsedAt.coerceAtLeast(0L),
        )
    }

    /** 按 URL 去重键合并重复条目：收藏标记取或、使用时间取最大、标题与类型取较新非空值。 */
    private fun dedupe(
        entries: List<NetworkMediaEntry>,
        fallbackTitle: String,
    ): List<NetworkMediaEntry> {
        val merged = LinkedHashMap<String, NetworkMediaEntry>()
        for (raw in entries) {
            val entry = sanitizeEntry(raw, fallbackTitle) ?: continue
            val key = urlKey(entry.url)
            val existing = merged[key]
            merged[key] = if (existing == null) {
                entry
            } else {
                val newer = if (entry.lastUsedAt >= existing.lastUsedAt) entry else existing
                val older = if (entry.lastUsedAt >= existing.lastUsedAt) existing else entry
                newer.copy(
                    title = newer.title.ifBlank { older.title },
                    mediaType = newer.mediaType ?: older.mediaType,
                    isFavorite = existing.isFavorite || entry.isFavorite,
                    lastUsedAt = maxOf(existing.lastUsedAt, entry.lastUsedAt),
                )
            }
        }
        return merged.values.toList()
    }

    /** 收藏在前，其余最近使用倒序；同时间按标题自然序与 URL 兜底。 */
    fun sortEntries(
        entries: List<NetworkMediaEntry>,
        fallbackTitle: String = NetworkMediaPolicy.FALLBACK_TITLE,
    ): List<NetworkMediaEntry> = dedupe(entries, fallbackTitle).sortedWith { first, second ->
        if (first.isFavorite != second.isFavorite) {
            if (first.isFavorite) -1 else 1
        } else {
            val timeComparison = second.lastUsedAt.compareTo(first.lastUsedAt)
            if (timeComparison != 0) {
                timeComparison
            } else {
                val titleComparison = NaturalOrder.compare(first.title, second.title)
                if (titleComparison != 0) titleComparison else first.url.compareTo(second.url)
            }
        }
    }

    /** 写入或置顶一条记录：保留原收藏标记，收藏不计入最近上限，非收藏最多保留 limit 条，总数封顶 MAX_ENTRIES。 */
    fun updateRecent(
        entries: List<NetworkMediaEntry>,
        entry: NetworkMediaEntry,
        limit: Int = MAX_RECENT,
        fallbackTitle: String = NetworkMediaPolicy.FALLBACK_TITLE,
    ): List<NetworkMediaEntry> {
        val cleaned = dedupe(entries, fallbackTitle)
        val normalized = sanitizeEntry(entry, fallbackTitle)
        val combined = if (normalized == null) {
            cleaned
        } else {
            val key = urlKey(normalized.url)
            val existing = cleaned.firstOrNull { urlKey(it.url) == key }
            val saved = normalized.copy(
                isFavorite = normalized.isFavorite || existing?.isFavorite == true,
                mediaType = normalized.mediaType ?: existing?.mediaType,
            )
            cleaned.filterNot { urlKey(it.url) == key } + saved
        }
        return prune(combined, limit)
    }

    /** 切换指定 URL 的收藏状态；不存在时按合法 URL 新建收藏条目。 */
    fun toggleFavorite(
        entries: List<NetworkMediaEntry>,
        url: String,
        fallbackTitle: String = NetworkMediaPolicy.FALLBACK_TITLE,
    ): List<NetworkMediaEntry> {
        val cleaned = dedupe(entries, fallbackTitle)
        val normalized = normalizeUrl(url) ?: return prune(cleaned, MAX_RECENT)
        val key = urlKey(normalized)
        val existing = cleaned.firstOrNull { urlKey(it.url) == key }
        if (existing != null) {
            val toggled = cleaned.map {
                if (urlKey(it.url) == key) it.copy(isFavorite = !it.isFavorite) else it
            }
            return prune(toggled, MAX_RECENT)
        }
        val created = NetworkMediaEntry(
            url = normalized,
            title = NetworkMediaPolicy.titleFromUrl(normalized, fallbackTitle),
            mediaType = NetworkMediaPolicy.mediaTypeFromUrl(normalized),
            isFavorite = true,
            lastUsedAt = 0L,
        )
        return prune(cleaned + created, MAX_RECENT)
    }

    /**
     * 编辑既有条目的链接与标题，保留原收藏标记与最近使用时间。
     * 新链接非法或与其它条目重复时返回 null；仅修改标题时 URL 可保持不变。
     */
    fun updateEntry(
        entries: List<NetworkMediaEntry>,
        originalUrl: String,
        newUrl: String,
        newTitle: String,
        fallbackTitle: String = NetworkMediaPolicy.FALLBACK_TITLE,
    ): List<NetworkMediaEntry>? {
        val cleaned = dedupe(entries, fallbackTitle)
        val originalKey = urlKey(normalizeUrl(originalUrl) ?: originalUrl.trim())
        val original = cleaned.firstOrNull { urlKey(it.url) == originalKey } ?: return null
        val normalizedNewUrl = normalizeUrl(newUrl) ?: return null
        val newKey = urlKey(normalizedNewUrl)
        val duplicate = cleaned.any { entry ->
            val key = urlKey(entry.url)
            key == newKey && key != originalKey
        }
        if (duplicate) return null
        val trimmedTitle = newTitle.trim()
        val title = trimmedTitle.ifEmpty {
            NetworkMediaPolicy.titleFromUrl(normalizedNewUrl, fallbackTitle)
        }
        val safeTitle = if (title.length <= MAX_TITLE_LENGTH) title else title.take(MAX_TITLE_LENGTH)
        val updated = original.copy(
            url = normalizedNewUrl,
            title = safeTitle,
            mediaType = NetworkMediaPolicy.mediaTypeFromUrl(normalizedNewUrl),
        )
        return sortEntries(
            cleaned.map { entry ->
                if (urlKey(entry.url) == originalKey) updated else entry
            },
            fallbackTitle,
        )
    }

    /** 主输入框提交时查找已保存 URL 的条目，用于复用自定义标题与媒体类型，避免再次播放覆盖标题。 */
    fun savedMetadataFor(entries: List<NetworkMediaEntry>, url: String): NetworkMediaEntry? {
        val normalized = normalizeUrl(url) ?: return null
        val key = urlKey(normalized)
        return sortEntries(entries).firstOrNull { urlKey(it.url) == key }
    }

    /** 生成删除前可撤销快照（保持传入列表顺序）；目标不存在时返回 null。 */
    fun removalSnapshot(entries: List<NetworkMediaEntry>, url: String): NetworkMediaRemovalSnapshot? {
        val normalized = normalizeUrl(url) ?: url.trim()
        val key = urlKey(normalized)
        val index = entries.indexOfFirst { urlKey(it.url) == key }
        if (index < 0) return null
        return NetworkMediaRemovalSnapshot(
            entries = entries,
            removed = entries[index],
            index = index,
        )
    }

    /** 解析播放交接数据：保留保存的标题与媒体类型，仅缺失时按规范化 URL 回退推导。 */
    fun playbackFor(
        entry: NetworkMediaEntry,
        fallbackTitle: String = NetworkMediaPolicy.FALLBACK_TITLE,
    ): NetworkMediaPlayback {
        val normalized = normalizeUrl(entry.url) ?: entry.url.trim()
        val title = entry.title.trim().ifEmpty {
            NetworkMediaPolicy.titleFromUrl(normalized, fallbackTitle)
        }
        return NetworkMediaPlayback(
            url = normalized,
            title = title,
            mediaType = entry.mediaType ?: NetworkMediaPolicy.mediaTypeFromUrl(normalized),
        )
    }

    /**
     * 撤销删除：只把快照中被删条目按原索引插回当前列表，保留删除后发生的其他增删改。
     * 当前列表已存在同去重键条目时忽略插入；原索引越界时夹取到当前列表末尾。
     */
    fun restoreRemoval(
        snapshot: NetworkMediaRemovalSnapshot,
        currentEntries: List<NetworkMediaEntry>,
    ): List<NetworkMediaEntry> {
        val removedKey = urlKey(snapshot.removed.url)
        if (currentEntries.any { entry -> urlKey(entry.url) == removedKey }) return currentEntries
        val insertIndex = snapshot.index.coerceIn(0, currentEntries.size)
        return currentEntries.toMutableList().apply {
            add(insertIndex, snapshot.removed)
        }
    }

    /** 按规范化 URL 去重键移除单条记录。 */
    fun removeEntry(entries: List<NetworkMediaEntry>, url: String): List<NetworkMediaEntry> {
        val normalized = normalizeUrl(url) ?: url.trim()
        val key = urlKey(normalized)
        return sortEntries(entries.filterNot { urlKey(it.url) == key })
    }

    /** 清空非收藏的最近记录，收藏条目保留。 */
    fun clearRecentKeepFavorites(entries: List<NetworkMediaEntry>): List<NetworkMediaEntry> = prune(entries, limit = 0)

    private fun prune(entries: List<NetworkMediaEntry>, limit: Int): List<NetworkMediaEntry> {
        val sorted = sortEntries(entries)
        val safeLimit = limit.coerceAtLeast(0)
        val favorites = sorted.filter { it.isFavorite }.take(MAX_ENTRIES)
        val recent = sorted.filterNot { it.isFavorite }
            .take(minOf(safeLimit, MAX_ENTRIES - favorites.size))
        return favorites + recent
    }
}

object NetworkMediaHistoryCodec {
    const val VERSION: String = "v1"
    val MAX_ENTRIES: Int = NetworkMediaHistoryPolicy.MAX_ENTRIES
    val MAX_URL_LENGTH: Int = NetworkMediaHistoryPolicy.MAX_URL_LENGTH
    val MAX_TITLE_LENGTH: Int = NetworkMediaHistoryPolicy.MAX_TITLE_LENGTH
    const val MAX_ENCODED_LENGTH: Int = 32 * 1024

    private const val SEPARATOR = '|'
    private const val ENTRY_FIELD_COUNT = 5
    private const val TYPE_VIDEO = "v"
    private const val TYPE_AUDIO = "a"
    private const val TYPE_NONE = "-"

    /** 编码为单行文本：v1|数量|转义 url|转义标题|类型|收藏|时间戳|...；过滤非法 URL 并裁剪条目与总长。 */
    fun encode(entries: List<NetworkMediaEntry>): String {
        var sanitized = entries
            .mapNotNull { entry -> NetworkMediaHistoryPolicy.sanitizeEntry(entry) }
            .take(MAX_ENTRIES)
        while (true) {
            val encoded = buildEncoded(sanitized)
            if (encoded.length <= MAX_ENCODED_LENGTH || sanitized.isEmpty()) {
                return encoded
            }
            sanitized = sanitized.dropLast(1)
        }
    }

    /** 解码 encode 的输出；空、超长、版本/字段数/转义/URL/类型/布尔/时间非法时回退空列表。 */
    fun decode(raw: String?): List<NetworkMediaEntry> {
        if (raw.isNullOrEmpty() || raw.length > MAX_ENCODED_LENGTH) return emptyList()
        if (raw.any { it == '\n' || it == '\r' }) return emptyList()
        val fields = splitEscaped(raw) ?: return emptyList()
        if (fields.size < 2 || fields[0] != VERSION) return emptyList()
        val count = fields[1].toIntOrNull() ?: return emptyList()
        if (count < 0 || count > MAX_ENTRIES) return emptyList()
        if (fields.size != 2 + count * ENTRY_FIELD_COUNT) return emptyList()
        val entries = ArrayList<NetworkMediaEntry>(count)
        var index = 2
        repeat(count) {
            val url = fields[index]
            val title = fields[index + 1]
            val mediaType = when (fields[index + 2]) {
                TYPE_VIDEO -> MediaType.VIDEO
                TYPE_AUDIO -> MediaType.AUDIO
                TYPE_NONE -> null
                else -> return emptyList()
            }
            val isFavorite = when (fields[index + 3]) {
                "1" -> true
                "0" -> false
                else -> return emptyList()
            }
            val lastUsedAt = fields[index + 4].toLongOrNull() ?: return emptyList()
            if (url.length > MAX_URL_LENGTH || title.length > MAX_TITLE_LENGTH) return emptyList()
            if (lastUsedAt < 0L) return emptyList()
            if (NetworkMediaPolicy.validateNetworkUrl(url) != null) return emptyList()
            if (title.isEmpty()) return emptyList()
            entries += NetworkMediaEntry(
                url = url,
                title = title,
                mediaType = mediaType,
                isFavorite = isFavorite,
                lastUsedAt = lastUsedAt,
            )
            index += ENTRY_FIELD_COUNT
        }
        return entries
    }

    private fun buildEncoded(entries: List<NetworkMediaEntry>): String = buildString {
        append(VERSION)
        append(SEPARATOR)
        append(entries.size)
        for (entry in entries) {
            append(SEPARATOR)
            append(escape(entry.url))
            append(SEPARATOR)
            append(escape(entry.title))
            append(SEPARATOR)
            append(
                when (entry.mediaType) {
                    MediaType.VIDEO -> TYPE_VIDEO
                    MediaType.AUDIO -> TYPE_AUDIO
                    null -> TYPE_NONE
                },
            )
            append(SEPARATOR)
            append(if (entry.isFavorite) "1" else "0")
            append(SEPARATOR)
            append(entry.lastUsedAt)
        }
    }

    private fun escape(value: String): String = buildString(value.length) {
        for (char in value) {
            when (char) {
                '\\' -> append("\\\\")
                SEPARATOR -> append("\\p")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                else -> append(char)
            }
        }
    }

    /** 按未转义的 `|` 切分并还原转义；未知转义或结尾悬空反斜杠返回 null。 */
    private fun splitEscaped(raw: String): List<String>? {
        val fields = mutableListOf<String>()
        val current = StringBuilder()
        var escaped = false
        for (char in raw) {
            when {
                escaped -> {
                    when (char) {
                        '\\' -> current.append('\\')
                        'p' -> current.append(SEPARATOR)
                        'n' -> current.append('\n')
                        'r' -> current.append('\r')
                        else -> return null
                    }
                    escaped = false
                }

                char == '\\' -> escaped = true
                char == SEPARATOR -> {
                    fields += current.toString()
                    current.clear()
                }

                else -> current.append(char)
            }
        }
        if (escaped) return null
        fields += current.toString()
        return fields
    }
}
