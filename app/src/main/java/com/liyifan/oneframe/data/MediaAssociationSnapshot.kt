/*
[INPUT]: 依赖 domain（BackupJson、BackupJsonArray、BackupJsonBoolean、BackupJsonFormatException、BackupJsonNumber、BackupJsonObject、BackupJsonString、BackupJsonValue 与 SubtitleAssociation）与同包 MediaItemEntity、SubtitleAssociationAccess、LyricsAssociationAccess
[OUTPUT]: 导出 internal MediaAssociationSnapshotEntry（mediaId、mediaUri、subtitle、lyricsUri、subtitleAutoMatchDismissed、lyricsAutoMatchDismissed）、internal MediaAssociationSnapshotCodec（encode、decode）与 internal 辅助 captureMediaAssociationsSnapshot(items, subtitleStore, lyricsStore)、restoreMediaAssociationEntry(entry, subtitleStore, lyricsStore)
[POS]: data 层的撤销快照载荷模型、编解码器与关联读写辅助。MediaRepository 与 MediaFolderUndoDelegate 在移除媒体/文件夹前按受影响媒体构建条目并编码捕获前像，撤销时解码后逐条写回外挂字幕/歌词关联与自动匹配关闭标记；载荷以 mediaId 与 mediaUri 索引，非法 JSON 与非法结构抛 IllegalArgumentException。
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
import com.liyifan.oneframe.domain.SubtitleAssociation

/** MEDIA_ASSOCIATIONS 快照中的单个媒体关联条目：媒体 id 与 URI、外挂字幕/歌词关联及自动匹配关闭标记。 */
internal data class MediaAssociationSnapshotEntry(
    val mediaId: Long,
    val mediaUri: String,
    val subtitle: SubtitleAssociation? = null,
    val lyricsUri: String? = null,
    val subtitleAutoMatchDismissed: Boolean = false,
    val lyricsAutoMatchDismissed: Boolean = false,
)

/** MEDIA_ASSOCIATIONS 撤销快照载荷编解码：以 mediaId 与 mediaUri 索引受影响媒体的外挂关联与关闭标记。 */
internal fun captureMediaAssociationsSnapshot(
    items: List<MediaItemEntity>,
    subtitleAssociationStore: SubtitleAssociationAccess?,
    lyricsAssociationStore: LyricsAssociationAccess?,
): String {
    val entries = items.map { item ->
        MediaAssociationSnapshotEntry(
            mediaId = item.id,
            mediaUri = item.uri,
            subtitle = subtitleAssociationStore?.get(item.uri),
            lyricsUri = lyricsAssociationStore?.get(item.uri),
            subtitleAutoMatchDismissed = subtitleAssociationStore?.isAutoMatchDismissed(item.uri) == true,
            lyricsAutoMatchDismissed = lyricsAssociationStore?.isAutoMatchDismissed(item.uri) == true,
        )
    }
    return MediaAssociationSnapshotCodec.encode(entries)
}

/** 写回单条关联快照：存储未注入或写入失败时抛出异常，由调用方决定回滚或标记部分失败。 */
internal fun restoreMediaAssociationEntry(
    entry: MediaAssociationSnapshotEntry,
    subtitleAssociationStore: SubtitleAssociationAccess?,
    lyricsAssociationStore: LyricsAssociationAccess?,
) {
    entry.subtitle?.let { subtitle ->
        val store = checkNotNull(subtitleAssociationStore) { "未注入外挂字幕存储，无法恢复字幕关联" }
        check(store.put(entry.mediaUri, subtitle)) { "恢复外挂字幕关联失败 mediaId=${entry.mediaId}" }
    }
    if (entry.subtitleAutoMatchDismissed) {
        val store = checkNotNull(subtitleAssociationStore) { "未注入外挂字幕存储，无法恢复字幕自动匹配关闭标记" }
        store.dismissAutoMatch(entry.mediaUri)
    }
    entry.lyricsUri?.let { lyricsUri ->
        val store = checkNotNull(lyricsAssociationStore) { "未注入外挂歌词存储，无法恢复歌词关联" }
        check(store.put(entry.mediaUri, lyricsUri)) { "恢复外挂歌词关联失败 mediaId=${entry.mediaId}" }
    }
    if (entry.lyricsAutoMatchDismissed) {
        val store = checkNotNull(lyricsAssociationStore) { "未注入外挂歌词存储，无法恢复歌词自动匹配关闭标记" }
        store.dismissAutoMatch(entry.mediaUri)
    }
}

internal object MediaAssociationSnapshotCodec {
    private const val KEY_ENTRIES = "entries"
    private const val KEY_MEDIA_ID = "mediaId"
    private const val KEY_MEDIA_URI = "mediaUri"
    private const val KEY_SUBTITLE = "subtitle"
    private const val KEY_SUBTITLE_URI = "uri"
    private const val KEY_SUBTITLE_MIME = "mimeType"
    private const val KEY_SUBTITLE_LANGUAGE = "language"
    private const val KEY_SUBTITLE_LABEL = "label"
    private const val KEY_LYRICS_URI = "lyricsUri"
    private const val KEY_SUBTITLE_DISMISSED = "subtitleAutoMatchDismissed"
    private const val KEY_LYRICS_DISMISSED = "lyricsAutoMatchDismissed"

    fun encode(entries: List<MediaAssociationSnapshotEntry>): String = buildString {
        append('{').append(BackupJson.quote(KEY_ENTRIES)).append(":[")
        entries.forEachIndexed { index, entry ->
            if (index > 0) append(',')
            appendEntry(entry)
        }
        append("]}")
    }

    fun decode(raw: String): List<MediaAssociationSnapshotEntry> {
        val root = try {
            BackupJson.parseObject(raw)
        } catch (error: BackupJsonFormatException) {
            throw IllegalArgumentException("invalid media associations snapshot json", error)
        }
        val entries = root[KEY_ENTRIES] as? BackupJsonArray
            ?: throw IllegalArgumentException("media associations snapshot missing entries")
        return entries.items.map(::decodeEntry)
    }

    private fun StringBuilder.appendEntry(entry: MediaAssociationSnapshotEntry) {
        append('{')
        append(BackupJson.quote(KEY_MEDIA_ID)).append(':').append(entry.mediaId)
        append(',').append(BackupJson.quote(KEY_MEDIA_URI)).append(':').append(BackupJson.quote(entry.mediaUri))
        entry.subtitle?.let { subtitle -> appendSubtitle(subtitle) }
        entry.lyricsUri?.let { lyricsUri ->
            append(',').append(BackupJson.quote(KEY_LYRICS_URI)).append(':').append(BackupJson.quote(lyricsUri))
        }
        if (entry.subtitleAutoMatchDismissed) {
            append(',').append(BackupJson.quote(KEY_SUBTITLE_DISMISSED)).append(":true")
        }
        if (entry.lyricsAutoMatchDismissed) {
            append(',').append(BackupJson.quote(KEY_LYRICS_DISMISSED)).append(":true")
        }
        append('}')
    }

    private fun StringBuilder.appendSubtitle(subtitle: SubtitleAssociation) {
        append(',').append(BackupJson.quote(KEY_SUBTITLE)).append(":{")
        append(BackupJson.quote(KEY_SUBTITLE_URI)).append(':').append(BackupJson.quote(subtitle.uri))
        append(',').append(BackupJson.quote(KEY_SUBTITLE_MIME)).append(':').append(BackupJson.quote(subtitle.mimeType))
        subtitle.language?.let { language ->
            append(',').append(BackupJson.quote(KEY_SUBTITLE_LANGUAGE)).append(':').append(BackupJson.quote(language))
        }
        append(',').append(BackupJson.quote(KEY_SUBTITLE_LABEL)).append(':').append(BackupJson.quote(subtitle.label))
        append('}')
    }

    private fun decodeEntry(value: BackupJsonValue): MediaAssociationSnapshotEntry {
        val obj = value as? BackupJsonObject
            ?: throw IllegalArgumentException("media association entry must be an object")
        val mediaId = (obj.entries[KEY_MEDIA_ID] as? BackupJsonNumber)?.value
            ?.takeIf { number -> number.isFinite() && number == number.toLong().toDouble() }
            ?.toLong()
            ?: throw IllegalArgumentException("media association entry missing mediaId")
        val subtitle = obj.entries[KEY_SUBTITLE]?.let(::decodeSubtitle)
        val lyricsUri = obj.entries[KEY_LYRICS_URI]?.let { field -> requireStringValue(field, KEY_LYRICS_URI) }
        return MediaAssociationSnapshotEntry(
            mediaId = mediaId,
            mediaUri = requireString(obj, KEY_MEDIA_URI),
            subtitle = subtitle,
            lyricsUri = lyricsUri,
            subtitleAutoMatchDismissed = readBoolean(obj, KEY_SUBTITLE_DISMISSED),
            lyricsAutoMatchDismissed = readBoolean(obj, KEY_LYRICS_DISMISSED),
        )
    }

    private fun decodeSubtitle(value: BackupJsonValue): SubtitleAssociation {
        val obj = value as? BackupJsonObject ?: throw IllegalArgumentException("subtitle entry must be an object")
        val language = obj.entries[KEY_SUBTITLE_LANGUAGE]?.let { field -> requireStringValue(field, KEY_SUBTITLE_LANGUAGE) }
        return SubtitleAssociation(
            uri = requireString(obj, KEY_SUBTITLE_URI),
            mimeType = requireString(obj, KEY_SUBTITLE_MIME),
            language = language,
            label = requireString(obj, KEY_SUBTITLE_LABEL),
        )
    }

    private fun requireString(obj: BackupJsonObject, key: String): String = (obj.entries[key] as? BackupJsonString)?.value
        ?: throw IllegalArgumentException("media associations snapshot missing $key")

    private fun requireStringValue(value: BackupJsonValue, key: String): String = (value as? BackupJsonString)?.value
        ?: throw IllegalArgumentException("media associations snapshot field $key must be a string")

    private fun readBoolean(obj: BackupJsonObject, key: String): Boolean = when (val field = obj.entries[key]) {
        null -> false
        is BackupJsonBoolean -> field.value
        else -> throw IllegalArgumentException("media associations snapshot field $key must be a boolean")
    }
}
