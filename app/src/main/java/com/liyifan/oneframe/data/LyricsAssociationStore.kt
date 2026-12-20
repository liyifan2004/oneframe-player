/*
[INPUT]: 依赖 android.content.Context、java.util.Base64、util.AppLog 与同包 AppPreferences
[OUTPUT]: 导出 LyricsAssociationAccess 接口（get、put、isAutoMatchDismissed、dismissAutoMatch、remove、removeAll）与实现它的 LyricsAssociationStore（get、put、remove、removeByUser、isAutoMatchDismissed、dismissAutoMatch、clearAutoMatchDismissed、removeAll）
[POS]: data 层的外挂歌词关联持久化入口。使用 AppPreferences 封装的 lyrics_associations 文件，按媒体 URI 的 URL 安全 Base64 键保存单个 LRC 歌词 URI，并以独立前缀键记录用户手动移除歌词后的自动匹配关闭标记；PlayerLyricsController 选择歌词时写入并清除关闭标记、手动移除时删除关联并写入关闭标记、损坏关联仅在读取时删除、进入播放页时读取并校验可读性、自动匹配路径查询关闭标记后扫描同目录同名 lrc；MediaRepository 经 LyricsAssociationAccess 读取快照、撤销时写回并在批量移除媒体条目时清理关联与关闭标记，撤销恢复失败回滚经接口 remove 仅删关联保留自动匹配关闭标记，失效媒体清理撤销快照经接口的 isAutoMatchDismissed 与 dismissAutoMatch 保存并恢复关闭标记；损坏条目清理并记录 AppLog，读写失败经 AppPreferences 记录日志后安全回退；非法键值忽略；提供可注入 AppPreferences 的内部构造供单测替换。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import android.content.Context
import com.liyifan.oneframe.util.AppLog
import java.util.Base64

/** 外挂歌词关联读写边界，供 MediaRepository 注入与纯 JVM 测试替换。 */
interface LyricsAssociationAccess {
    fun get(mediaUri: String): String?
    fun put(mediaUri: String, lyricsUri: String): Boolean

    /** 读取该媒体的外挂歌词自动匹配关闭标记；未实现或不支持时返回 false。 */
    fun isAutoMatchDismissed(mediaUri: String): Boolean = false

    /** 写入该媒体的外挂歌词自动匹配关闭标记；未实现或不支持时忽略。 */
    fun dismissAutoMatch(mediaUri: String) = Unit

    /** 删除该媒体的外挂歌词关联并保留自动匹配关闭标记；未覆盖时退回批量删除。 */
    fun remove(mediaUri: String) = removeAll(listOf(mediaUri))

    fun removeAll(mediaUris: Collection<String>)
}

class LyricsAssociationStore internal constructor(
    private val preferences: AppPreferences,
) : LyricsAssociationAccess {
    constructor(context: Context) : this(AppPreferences(context, PREFERENCES_NAME, TAG))

    /** 读取媒体 URI 对应的 LRC 歌词 URI；缺失、损坏或非法条目返回 null，损坏条目会被静默清理。 */
    override fun get(mediaUri: String): String? {
        val key = associationKey(mediaUri) ?: return null
        val raw = preferences.getString(key, "读取歌词关联失败 length=${mediaUri.length}") ?: return null
        if (!isValidLyricsUri(raw)) {
            AppLog.w(TAG, "清理损坏歌词关联 length=${mediaUri.length}")
            remove(mediaUri)
            return null
        }
        return raw
    }

    /** 写入媒体 URI 对应的 LRC 歌词 URI 并清除自动匹配关闭标记；参数非法或写入失败返回 false，不抛出异常。 */
    override fun put(mediaUri: String, lyricsUri: String): Boolean {
        val key = associationKey(mediaUri) ?: return false
        if (!isValidLyricsUri(lyricsUri)) return false
        val written = preferences.putString(key, lyricsUri, "保存歌词关联失败 length=${mediaUri.length}")
        if (written) clearAutoMatchDismissed(mediaUri)
        return written
    }

    /** 删除媒体 URI 对应的歌词关联；缺失键、非法键或写入失败静默忽略，不抛出异常。 */
    override fun remove(mediaUri: String) {
        val key = associationKey(mediaUri) ?: return
        preferences.removeAll(listOf(key), "删除歌词关联失败 length=${mediaUri.length}")
    }

    /** 用户手动移除歌词：删除关联并记录自动匹配关闭标记，后续播放不再自动匹配同名 lrc。 */
    fun removeByUser(mediaUri: String) {
        remove(mediaUri)
        dismissAutoMatch(mediaUri)
    }

    /** 该媒体的外挂歌词自动匹配是否已被用户手动移除关闭。 */
    override fun isAutoMatchDismissed(mediaUri: String): Boolean {
        val key = dismissalKey(mediaUri) ?: return false
        return preferences.getString(key, "读取歌词自动匹配关闭标记失败 length=${mediaUri.length}") ==
            DISMISSED_VALUE
    }

    /** 记录用户手动移除歌词；写入失败静默忽略，不抛出异常。 */
    override fun dismissAutoMatch(mediaUri: String) {
        val key = dismissalKey(mediaUri) ?: return
        preferences.putString(
            key,
            DISMISSED_VALUE,
            "保存歌词自动匹配关闭标记失败 length=${mediaUri.length}",
        )
    }

    /** 清除自动匹配关闭标记；手动写入关联或媒体从库中删除时调用。 */
    fun clearAutoMatchDismissed(mediaUri: String) {
        val key = dismissalKey(mediaUri) ?: return
        preferences.removeAll(listOf(key), "清除歌词自动匹配关闭标记失败 length=${mediaUri.length}")
    }

    /** 批量删除多个媒体 URI 对应的歌词关联与自动匹配关闭标记；空集合与无效项静默跳过，写入失败不抛出异常。 */
    override fun removeAll(mediaUris: Collection<String>) {
        val keys = mediaUris
            .flatMap { uri -> listOfNotNull(associationKey(uri), dismissalKey(uri)) }
            .distinct()
        if (keys.isEmpty()) return
        preferences.removeAll(keys, "批量删除歌词关联失败 count=${keys.size}")
    }

    private fun associationKey(mediaUri: String): String? = encodedMediaKey(mediaUri)?.let { encoded -> KEY_PREFIX + encoded }

    private fun dismissalKey(mediaUri: String): String? = encodedMediaKey(mediaUri)?.let { encoded -> DISMISSAL_KEY_PREFIX + encoded }

    private fun encodedMediaKey(mediaUri: String): String? {
        if (!isValidText(mediaUri)) return null
        return try {
            Base64.getUrlEncoder().withoutPadding()
                .encodeToString(mediaUri.toByteArray(Charsets.UTF_8))
        } catch (error: Exception) {
            AppLog.w(TAG, "生成歌词关联键失败 length=${mediaUri.length}", error)
            null
        }
    }

    private fun isValidLyricsUri(uri: String): Boolean = isValidText(uri) && uri.none { it == '\n' || it == '\r' || it == '\u0000' }

    private fun isValidText(value: String): Boolean = value.isNotBlank() && value.length <= MAX_VALUE_LENGTH

    private companion object {
        const val TAG = "LyricsAssociationStore"
        const val PREFERENCES_NAME = "lyrics_associations"
        const val KEY_PREFIX = "lyrics:"
        const val DISMISSAL_KEY_PREFIX = "lyrics_auto_off:"
        const val DISMISSED_VALUE = "1"
        const val MAX_VALUE_LENGTH = 8192
    }
}
