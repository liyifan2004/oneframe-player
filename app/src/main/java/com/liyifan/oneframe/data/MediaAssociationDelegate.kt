/*
[INPUT]: 依赖同包 SubtitleAssociationAccess、LyricsAssociationAccess、MediaAssociationSnapshot；依赖 domain.SubtitleAssociation、util.AppLog、kotlinx.coroutines（CancellationException、CoroutineDispatcher、withContext）
[OUTPUT]: 导出 internal 类 MediaAssociationDelegate（snapshotMediaAssociations、restoreMediaAssociations）
[POS]: data 层外挂字幕与歌词关联快照委托。在注入调度器上按媒体 URI 读取与写回关联快照，单条异常记录 AppLog 后跳过或继续写回，不向调用方抛出；供 MediaRepository 移除前快照与撤销恢复复用。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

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
}
