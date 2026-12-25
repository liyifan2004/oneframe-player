/*
[INPUT]: 依赖 android.content.Context、java.security.MessageDigest、data.AppPreferences 与同包 ui/player 偏好命名空间约定
[OUTPUT]: 导出 internal 接口 QueueOrderStorage、空实现 NoOpQueueOrderStorage、SharedPreferencesQueueOrderStorage（player_queue_order_prefs，按队列标识 SHA-256 摘要存条目 id 顺序）、纯编解码 QueueOrderCodec、队列标识工厂 QueueOrderIdentity 与顺序合并纯函数 applyQueueOrder
[POS]: ui/player 播放队列顺序持久化存储层。队列标识由来源页面与筛选条件经 QueueOrderIdentity 生成，PlayerViewModel 载入队列时按标识读取已保存 id 顺序并由 applyQueueOrder 把缺失新条目稳定追加在末尾、丢弃已不存在条目；手动拖动后立即 save；显式恢复自动排序时 clear。AppPreferences 负责惰性获取偏好文件与异常日志，本层只保留键摘要与编解码规则。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.content.Context
import com.liyifan.oneframe.data.AppPreferences
import java.security.MessageDigest

/** 队列顺序存储接口：按队列标识读写条目 id 顺序，空列表不写入。 */
internal interface QueueOrderStorage {
    fun load(queueKey: String): List<Long>?

    fun save(queueKey: String, ids: List<Long>)

    fun clear(queueKey: String)
}

/** 未注入存储时的空实现：不持久化队列顺序。 */
internal object NoOpQueueOrderStorage : QueueOrderStorage {
    override fun load(queueKey: String): List<Long>? = null

    override fun save(queueKey: String, ids: List<Long>) = Unit

    override fun clear(queueKey: String) = Unit
}

/** 队列顺序字符串编解码：v1 前缀加逗号分隔十进制 id；损坏或缺前缀返回 null。 */
internal object QueueOrderCodec {
    private const val PREFIX = "v1:"

    fun encode(ids: List<Long>): String? {
        if (ids.isEmpty()) return null
        return PREFIX + ids.joinToString(",")
    }

    fun decode(raw: String?): List<Long>? {
        if (raw == null || !raw.startsWith(PREFIX)) return null
        val body = raw.removePrefix(PREFIX)
        if (body.isEmpty()) return null
        val ids = ArrayList<Long>()
        val seen = HashSet<Long>()
        for (token in body.split(',')) {
            val id = token.toLongOrNull() ?: return null
            if (seen.add(id)) ids += id
        }
        return ids.takeIf { it.isNotEmpty() }
    }
}

/**
 * 队列标识工厂：把来源与筛选条件编码为无歧义字符串（长度前缀分段，避免分隔符冲突）。
 * 来源页在写入 PlaybackQueueHandoff 时生成，同一来源加同一筛选条件得到同一标识。
 */
internal object QueueOrderIdentity {
    private const val VERSION = "v1"

    private fun key(vararg parts: String): String = buildString {
        append(VERSION)
        for (part in parts) {
            append('|')
            append(part.length)
            append(':')
            append(part)
        }
    }

    private fun optionalId(id: Long?): String = id?.toString() ?: "none"

    fun folder(scope: QueueOrderFolderScope): String = key(
        "folder",
        optionalId(scope.folderId),
        scope.relativePath,
        scope.searchQuery.trim(),
        scope.searchRecursive.toString(),
        scope.playbackFilter,
        scope.mediaTypeFilter,
        scope.onlyFavorites.toString(),
        optionalId(scope.selectedTagId),
        scope.sortField,
        scope.sortDirection,
    )

    fun favorites(
        filter: String,
        selectedTagId: Long?,
        sortField: String,
        sortDirection: String,
    ): String = key(
        "favorites",
        filter,
        optionalId(selectedTagId),
        sortField,
        sortDirection,
    )

    fun favoritesSelection(
        filter: String,
        selectedTagId: Long?,
        sortField: String,
        sortDirection: String,
        selectedIds: List<Long>,
    ): String = key(
        "favorites-selected",
        filter,
        optionalId(selectedTagId),
        sortField,
        sortDirection,
        selectedIds.sorted().joinToString(","),
    )

    fun history(filter: String, selectedTagId: Long?) = key(
        "history",
        filter,
        optionalId(selectedTagId),
    )

    fun search(scope: QueueOrderSearchScope): String = key(
        "search",
        scope.query.trim(),
        scope.filter,
        scope.favoritesOnly.toString(),
        optionalId(scope.selectedTagId),
        scope.sortField,
        scope.sortDirection,
    )

    fun playlist(folderId: Long?, relativePath: String) = key(
        "playlist",
        optionalId(folderId),
        relativePath,
    )

    fun sibling(folderId: Long, parentPath: String, mediaType: String) = key(
        "sibling",
        folderId.toString(),
        parentPath,
        mediaType,
    )
}

/** 目录来源队列标识的输入：来源文件夹路径与搜索、筛选、排序条件。 */
internal data class QueueOrderFolderScope(
    val folderId: Long?,
    val relativePath: String,
    val searchQuery: String,
    val searchRecursive: Boolean,
    val playbackFilter: String,
    val mediaTypeFilter: String,
    val onlyFavorites: Boolean,
    val selectedTagId: Long?,
    val sortField: String,
    val sortDirection: String,
)

/** 搜索来源队列标识的输入：查询词与筛选、排序条件。 */
internal data class QueueOrderSearchScope(
    val query: String,
    val filter: String,
    val favoritesOnly: Boolean,
    val selectedTagId: Long?,
    val sortField: String,
    val sortDirection: String,
)

/**
 * 把已保存的 id 顺序应用到当前条目列表：已保存且仍存在的条目按保存顺序在前，
 * 已不存在的条目丢弃，未出现在保存顺序中的新条目按当前顺序稳定追加在末尾。
 */
internal fun <T> applyQueueOrder(
    savedIds: List<Long>?,
    items: List<T>,
    idOf: (T) -> Long,
): List<T> {
    if (savedIds.isNullOrEmpty()) return items
    val byId = items.associateBy(idOf)
    val ordered = ArrayList<T>(items.size)
    val added = HashSet<Long>(items.size)
    for (id in savedIds) {
        val item = byId[id]
        if (item != null && added.add(id)) ordered += item
    }
    for (item in items) {
        val id = idOf(item)
        if (added.add(id)) ordered += item
    }
    return ordered
}

/** SharedPreferences 队列顺序存储：按队列标识的 SHA-256 摘要存键，避免超长键与特殊字符。 */
internal class SharedPreferencesQueueOrderStorage internal constructor(
    private val preferences: AppPreferences,
) : QueueOrderStorage {
    constructor(context: Context) : this(
        AppPreferences(context, PREFERENCES_NAME, TAG),
    )

    override fun load(queueKey: String): List<Long>? = QueueOrderCodec.decode(
        preferences.getString(prefKey(queueKey), "读取队列顺序失败 length=${queueKey.length}"),
    )

    override fun save(queueKey: String, ids: List<Long>) {
        val encoded = QueueOrderCodec.encode(ids) ?: return
        preferences.putString(prefKey(queueKey), encoded, "保存队列顺序失败 length=${queueKey.length}")
    }

    override fun clear(queueKey: String) {
        preferences.remove(prefKey(queueKey), "清除队列顺序失败 length=${queueKey.length}")
    }

    private fun prefKey(queueKey: String): String = KEY_PREFIX + sha256Hex(queueKey)

    companion object {
        const val PREFERENCES_NAME: String = "player_queue_order_prefs"
        private const val TAG = "QueueOrderStore"
        private const val KEY_PREFIX = "order:"
        private const val HEX_DIGITS = "0123456789abcdef"
        private const val HEX_HALF_BYTE_BITS = 4
        private const val HEX_LOW_NIBBLE_MASK = 0x0F
        private const val BYTE_MASK = 0xFF

        internal fun sha256Hex(value: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
            return buildString(digest.size * 2) {
                for (byte in digest) {
                    val unsigned = byte.toInt() and BYTE_MASK
                    append(HEX_DIGITS[unsigned ushr HEX_HALF_BYTE_BITS])
                    append(HEX_DIGITS[unsigned and HEX_LOW_NIBBLE_MASK])
                }
            }
        }
    }
}
