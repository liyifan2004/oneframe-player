/*
[INPUT]: 依赖同包 SubtitleAssociationAccess、LyricsAssociationAccess、MediaAssociationSnapshot；依赖 domain.SubtitleAssociation、util.AppLog、kotlinx.coroutines（CancellationException、CoroutineDispatcher、withContext）
[OUTPUT]: 导出 internal 类 MediaAssociationDelegate（snapshotMediaAssociations、restoreMediaAssociations、captureAssociationSnapshotPayload、restoreImportedFolderAssociationsSnapshot）
[POS]: data 层外挂字幕与歌词关联快照委托。在注入调度器上按媒体 URI 读取与写回关联快照，单条异常记录 AppLog 后跳过或继续写回，不向调用方抛出；另提供撤销用的条目快照编码与文件夹关联部分恢复（单条失败记警告并返回 FAILURE_REASON_FOLDER_ASSOCIATIONS_INCOMPLETE）；供 MediaRepository 与 MediaFolderUndoDelegate 复用。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import com.liyifan.oneframe.data.undo.UndoRepository
import com.liyifan.oneframe.domain.SubtitleAssociation
import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

internal class MediaAssociationDelegate(
    private val subtitleAssociationStore: SubtitleAssociationAccess?,
    private val lyricsAssociationStore: LyricsAssociationAccess?,
    private val associationDispatcher: CoroutineDispatcher,
) {
    /**
     * 在移除媒体条目前读取外挂字幕与歌词关联快照；空 URI 集合直接返回空快照。
     * 单个 URI 读取异常记录 AppLog 后跳过，不向调用方抛出，写入在注入调度器线程执行。
     */
    suspend fun snapshotMediaAssociations(mediaUris: Collection<String>): MediaAssociationSnapshot {
        val uris = mediaUris.filter { it.isNotBlank() }.distinct()
        if (uris.isEmpty()) return MediaAssociationSnapshot()
        if (subtitleAssociationStore == null && lyricsAssociationStore == null) {
            return MediaAssociationSnapshot()
        }
        return withContext(associationDispatcher) {
            val subtitles = LinkedHashMap<String, SubtitleAssociation>()
            val lyrics = LinkedHashMap<String, String>()
            for (uri in uris) {
                subtitleAssociationStore?.let { store ->
                    try {
                        store.get(uri)?.let { association -> subtitles[uri] = association }
                    } catch (cancellation: CancellationException) {
                        throw cancellation
                    } catch (error: Exception) {
                        AppLog.failure(TAG, "snapshotSubtitleAssociation", error, "uriLength=${uri.length}")
                    }
                }
                lyricsAssociationStore?.let { store ->
                    try {
                        store.get(uri)?.let { lyricsUri -> lyrics[uri] = lyricsUri }
                    } catch (cancellation: CancellationException) {
                        throw cancellation
                    } catch (error: Exception) {
                        AppLog.failure(TAG, "snapshotLyricsAssociation", error, "uriLength=${uri.length}")
                    }
                }
            }
            MediaAssociationSnapshot(subtitlesByUri = subtitles, lyricsByUri = lyrics)
        }
    }

    /**
     * 按快照写回外挂字幕与歌词关联；空快照返回 true。单条写入失败或存储未注入时记录 AppLog 并返回 false，
     * 其余条目继续写回，不向调用方抛出异常。
     */
    suspend fun restoreMediaAssociations(snapshot: MediaAssociationSnapshot): Boolean {
        if (snapshot.isEmpty) return true
        return withContext(associationDispatcher) {
            var allRestored = true
            for ((uri, association) in snapshot.subtitlesByUri) {
                val store = subtitleAssociationStore
                if (store == null) {
                    AppLog.w(TAG, "恢复字幕关联失败：存储未注入 length=${uri.length}")
                    allRestored = false
                    continue
                }
                val restored = try {
                    store.put(uri, association)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Exception) {
                    AppLog.failure(TAG, "restoreSubtitleAssociation", error, "uriLength=${uri.length}")
                    false
                }
                if (!restored) {
                    AppLog.w(TAG, "恢复字幕关联失败 length=${uri.length}")
                    allRestored = false
                }
            }
            for ((uri, lyricsUri) in snapshot.lyricsByUri) {
                val store = lyricsAssociationStore
                if (store == null) {
                    AppLog.w(TAG, "恢复歌词关联失败：存储未注入 length=${uri.length}")
                    allRestored = false
                    continue
                }
                val restored = try {
                    store.put(uri, lyricsUri)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Exception) {
                    AppLog.failure(TAG, "restoreLyricsAssociation", error, "uriLength=${uri.length}")
                    false
                }
                if (!restored) {
                    AppLog.w(TAG, "恢复歌词关联失败 length=${uri.length}")
                    allRestored = false
                }
            }
            allRestored
        }
    }

    private companion object {
        const val TAG = "MediaRepository"
    }

    /** 按受影响媒体条目编码可恢复的外挂关联与关闭标记快照载荷，供撤销日志捕获。 */
    fun captureAssociationSnapshotPayload(items: List<MediaItemEntity>): String = captureMediaAssociationsSnapshot(
        items = items,
        subtitleAssociationStore = subtitleAssociationStore,
        lyricsAssociationStore = lyricsAssociationStore,
    )

    /** 逐条写回文件夹外挂关联快照：载荷非法抛异常；任一条失败记录警告并返回部分失败原因码。 */
    fun restoreImportedFolderAssociationsSnapshot(payload: String): String? {
        val entries = MediaAssociationSnapshotCodec.decode(payload)
        var incomplete = false
        entries.forEach { entry ->
            val outcome = runCatching {
                restoreMediaAssociationEntry(
                    entry = entry,
                    subtitleAssociationStore = subtitleAssociationStore,
                    lyricsAssociationStore = lyricsAssociationStore,
                )
            }
            outcome.exceptionOrNull()?.let { error ->
                if (error is CancellationException) throw error
                incomplete = true
                AppLog.w(TAG, "恢复文件夹外挂关联部分失败 mediaId=${entry.mediaId}", error)
            }
        }
        return if (incomplete) UndoRepository.FAILURE_REASON_FOLDER_ASSOCIATIONS_INCOMPLETE else null
    }
}
