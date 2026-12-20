/*
[INPUT]: 依赖 android.content.Context、util.AppLog；依赖 domain.SubtitleFilePolicy（associationKey、encodeAssociation、decodeAssociation）、domain.SubtitleAssociation 与同包 AppPreferences
[OUTPUT]: 导出 SubtitleAssociationAccess 接口（get、put、isAutoMatchDismissed、dismissAutoMatch、remove、removeAll）与实现它的 SubtitleAssociationStore（get、put、remove、removeByUser、isAutoMatchDismissed、dismissAutoMatch、clearAutoMatchDismissed、removeAll）
[POS]: data 层的外挂字幕关联持久化入口。使用 AppPreferences 封装的 subtitle_associations 文件，按媒体 URI 的转义键保存单个外挂字幕关联，并以独立前缀键记录用户手动移除外挂字幕后的自动匹配关闭标记；PlayerScreen 添加字幕时写入并清除自动匹配关闭标记，手动移除时删除关联并写入关闭标记，自动恢复发现文件不可读时仅删除关联，进入播放页时读取并在 IO 线程校验可读性，自动匹配路径先查询关闭标记再扫描同目录同名文件；MediaRepository 经 SubtitleAssociationAccess 读取快照、撤销时写回并在批量移除媒体条目时调用 removeAll 同时清理关联与关闭标记，撤销恢复失败回滚经接口 remove 仅删关联保留自动匹配关闭标记，失效媒体清理撤销快照经接口的 isAutoMatchDismissed 与 dismissAutoMatch 保存并恢复关闭标记；损坏条目清理与读写失败均记录 AppLog 后安全回退；提供可注入 AppPreferences 的内部构造供单测替换。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import android.content.Context
import com.liyifan.oneframe.domain.SubtitleAssociation
import com.liyifan.oneframe.domain.SubtitleFilePolicy
import com.liyifan.oneframe.util.AppLog

/** 外挂字幕关联读写边界，供 MediaRepository 注入与纯 JVM 测试替换。 */
interface SubtitleAssociationAccess {
    fun get(mediaUri: String): SubtitleAssociation?
    fun put(mediaUri: String, association: SubtitleAssociation): Boolean

    /** 读取该媒体的外挂字幕自动匹配关闭标记；未实现或不支持时返回 false。 */
    fun isAutoMatchDismissed(mediaUri: String): Boolean = false

    /** 写入该媒体的外挂字幕自动匹配关闭标记；未实现或不支持时忽略。 */
    fun dismissAutoMatch(mediaUri: String) = Unit

    /** 删除该媒体的外挂字幕关联并保留自动匹配关闭标记；未覆盖时退回批量删除。 */
    fun remove(mediaUri: String) = removeAll(listOf(mediaUri))

    fun removeAll(mediaUris: Collection<String>)
}

class SubtitleAssociationStore internal constructor(
    private val preferences: AppPreferences,
) : SubtitleAssociationAccess {
    constructor(context: Context) : this(AppPreferences(context, PREFERENCES_NAME, TAG))

    /** 读取媒体 URI 对应的外挂字幕关联；缺失、损坏或非法条目返回 null，损坏条目会被静默清理。 */
    override fun get(mediaUri: String): SubtitleAssociation? {
        val key = SubtitleFilePolicy.associationKey(mediaUri) ?: return null
        val raw = preferences.getString(key, "读取字幕关联失败 length=${mediaUri.length}") ?: return null
        val decoded = SubtitleFilePolicy.decodeAssociation(raw)
        if (decoded == null) {
            AppLog.w(TAG, "清理损坏字幕关联 length=${mediaUri.length}")
            remove(mediaUri)
        }
        return decoded
    }

    /** 写入媒体 URI 对应的外挂字幕关联并清除自动匹配关闭标记；参数非法或写入失败返回 false，不抛出异常。 */
    override fun put(mediaUri: String, association: SubtitleAssociation): Boolean {
        val key = SubtitleFilePolicy.associationKey(mediaUri) ?: return false
        val encoded = SubtitleFilePolicy.encodeAssociation(
            uri = association.uri,
            mimeType = association.mimeType,
            language = association.language,
            label = association.label,
        ) ?: return false
        val written = preferences.putString(key, encoded, "保存字幕关联失败 length=${mediaUri.length}")
        if (written) clearAutoMatchDismissed(mediaUri)
        return written
    }

    /** 删除媒体 URI 对应的外挂字幕关联；缺失键或写入失败静默忽略，不抛出异常。 */
    override fun remove(mediaUri: String) {
        val key = SubtitleFilePolicy.associationKey(mediaUri) ?: return
        preferences.removeAll(listOf(key), "删除字幕关联失败 length=${mediaUri.length}")
    }

    /** 用户手动移除外挂字幕：删除关联并记录自动匹配关闭标记，后续播放不再自动匹配同名文件。 */
    fun removeByUser(mediaUri: String) {
        remove(mediaUri)
        dismissAutoMatch(mediaUri)
    }

    /** 该媒体的外挂字幕自动匹配是否已被用户手动移除关闭。 */
    override fun isAutoMatchDismissed(mediaUri: String): Boolean {
        val key = dismissalKey(mediaUri) ?: return false
        return preferences.getString(key, "读取字幕自动匹配关闭标记失败 length=${mediaUri.length}") ==
            DISMISSED_VALUE
    }

    /** 记录用户手动移除外挂字幕；写入失败静默忽略，不抛出异常。 */
    override fun dismissAutoMatch(mediaUri: String) {
        val key = dismissalKey(mediaUri) ?: return
        preferences.putString(
            key,
            DISMISSED_VALUE,
            "保存字幕自动匹配关闭标记失败 length=${mediaUri.length}",
        )
    }

    /** 清除自动匹配关闭标记；手动写入关联或媒体从库中删除时调用。 */
    fun clearAutoMatchDismissed(mediaUri: String) {
        val key = dismissalKey(mediaUri) ?: return
        preferences.removeAll(listOf(key), "清除字幕自动匹配关闭标记失败 length=${mediaUri.length}")
    }

    /** 批量删除多个媒体 URI 的外挂字幕关联与自动匹配关闭标记；空键或写入失败静默忽略，不抛出异常。 */
    override fun removeAll(mediaUris: Collection<String>) {
        val keys = mediaUris
            .flatMap { uri ->
                listOfNotNull(
                    SubtitleFilePolicy.associationKey(uri),
                    dismissalKey(uri),
                )
            }
            .distinct()
        if (keys.isEmpty()) return
        preferences.removeAll(keys, "批量删除字幕关联失败 count=${keys.size}")
    }

    private fun dismissalKey(mediaUri: String): String? = SubtitleFilePolicy.associationKey(mediaUri)?.let { key ->
        DISMISSAL_KEY_PREFIX + key
    }

    private companion object {
        const val TAG = "SubtitleAssociationStore"
        const val PREFERENCES_NAME = "subtitle_associations"
        const val DISMISSAL_KEY_PREFIX = "auto_match_off:"
        const val DISMISSED_VALUE = "1"
    }
}
