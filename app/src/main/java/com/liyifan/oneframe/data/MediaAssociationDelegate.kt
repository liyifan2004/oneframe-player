/*
[INPUT]: 依赖同包 SubtitleAssociationAccess、LyricsAssociationAccess、MediaAssociationSnapshot；依赖 domain.SubtitleAssociation、util.AppLog、kotlinx.coroutines（CancellationException、CoroutineDispatcher、NonCancellable、withContext）
[OUTPUT]: 导出 internal 类 MediaAssociationDelegate（snapshotMediaAssociations、restoreMediaAssociations、applyMediaAssociationsAtomically、rollbackMediaAssociations）与 internal 数据类 MediaAssociationRestoreUndo
[POS]: data 层外挂字幕与歌词关联快照委托。snapshotMediaAssociations 与 restoreMediaAssociations 在注入调度器上按媒体 URI 读取与写回关联快照，单条异常记录 AppLog 后跳过或继续写回，不向调用方抛出；applyMediaAssociationsAtomically 供撤销恢复使用，写回前记录原关联与自动匹配关闭标记，任一条目失败或取消时回滚已写条目并返回 null，全部成功返回补偿句柄供后续数据库步骤失败时经 rollbackMediaAssociations 恢复写回前状态；供 MediaRepository 移除前快照与撤销恢复复用。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import com.liyifan.oneframe.domain.SubtitleAssociation
import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** 单个关联存储的写回前状态：目标 URI 原关联值与自动匹配关闭标记集合。 */
private data class CapturedAssociationState<T>(
    val previous: Map<String, T>,
    val dismissed: Set<String>,
)

/** 外挂关联写回前的目标条目原值、自动匹配关闭标记与本次尝试写回的条目，供失败补偿回滚。 */
internal data class MediaAssociationRestoreUndo(
    val applied: MediaAssociationSnapshot,
    val previous: MediaAssociationSnapshot,
    val previouslyDismissedSubtitles: Set<String>,
    val previouslyDismissedLyrics: Set<String>,
)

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

    /**
     * 原子写回外挂字幕与歌词关联：写回前记录目标 URI 的原关联值与自动匹配关闭标记。
     * 任一条目写入失败或取消时把已写条目恢复为写回前状态并返回 null；全部成功返回补偿句柄，
     * 供调用方在后续数据库步骤失败时经 [rollbackMediaAssociations] 恢复写回前状态。
     */
    suspend fun applyMediaAssociationsAtomically(snapshot: MediaAssociationSnapshot): MediaAssociationRestoreUndo? = withContext(associationDispatcher) {
        val undo = captureRestoreUndo(snapshot)
        val written = try {
            writeSubtitles(snapshot) && writeLyrics(snapshot)
        } catch (cancelled: CancellationException) {
            rollbackMediaAssociations(undo)
            throw cancelled
        }
        if (written) {
            undo
        } else {
            rollbackMediaAssociations(undo)
            null
        }
    }

    /** 在不可取消上下文中把已写回的外挂关联恢复为写回前状态；单条回滚失败记录 AppLog 后继续其余条目。 */
    suspend fun rollbackMediaAssociations(undo: MediaAssociationRestoreUndo) {
        withContext(NonCancellable + associationDispatcher) {
            subtitleAssociationStore?.let { store ->
                undo.applied.subtitlesByUri.keys.forEach { uri ->
                    rollbackSubtitleAssociation(store, uri, undo)
                }
            }
            lyricsAssociationStore?.let { store ->
                undo.applied.lyricsByUri.keys.forEach { uri ->
                    rollbackLyricsAssociation(store, uri, undo)
                }
            }
        }
    }

    private fun writeSubtitles(snapshot: MediaAssociationSnapshot): Boolean {
        val entries = snapshot.subtitlesByUri
        if (entries.isEmpty()) return true
        val store = subtitleAssociationStore
        if (store == null) {
            AppLog.w(TAG, "恢复字幕关联失败：存储未注入 count=${entries.size}")
            return false
        }
        for ((uri, association) in entries) {
            val restored = try {
                store.put(uri, association)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AppLog.failure(TAG, "restoreSubtitleAssociation", error, "uriLength=${uri.length}")
                false
            }
            if (!restored) {
                AppLog.w(TAG, "恢复字幕关联失败 length=${uri.length}")
                return false
            }
        }
        return true
    }

    private fun writeLyrics(snapshot: MediaAssociationSnapshot): Boolean {
        val entries = snapshot.lyricsByUri
        if (entries.isEmpty()) return true
        val store = lyricsAssociationStore
        if (store == null) {
            AppLog.w(TAG, "恢复歌词关联失败：存储未注入 count=${entries.size}")
            return false
        }
        for ((uri, lyricsUri) in entries) {
            val restored = try {
                store.put(uri, lyricsUri)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AppLog.failure(TAG, "restoreLyricsAssociation", error, "uriLength=${uri.length}")
                false
            }
            if (!restored) {
                AppLog.w(TAG, "恢复歌词关联失败 length=${uri.length}")
                return false
            }
        }
        return true
    }

    private fun captureRestoreUndo(snapshot: MediaAssociationSnapshot): MediaAssociationRestoreUndo {
        val subtitleStore = subtitleAssociationStore
        val subtitleState = if (subtitleStore == null) {
            CapturedAssociationState<SubtitleAssociation>(emptyMap(), emptySet())
        } else {
            captureAssociationState(
                uris = snapshot.subtitlesByUri.keys,
                get = { uri -> subtitleStore.get(uri) },
                isDismissed = { uri -> subtitleStore.isAutoMatchDismissed(uri) },
                operation = "captureSubtitleAssociation",
            )
        }
        val lyricsStore = lyricsAssociationStore
        val lyricsState = if (lyricsStore == null) {
            CapturedAssociationState<String>(emptyMap(), emptySet())
        } else {
            captureAssociationState(
                uris = snapshot.lyricsByUri.keys,
                get = { uri -> lyricsStore.get(uri) },
                isDismissed = { uri -> lyricsStore.isAutoMatchDismissed(uri) },
                operation = "captureLyricsAssociation",
            )
        }
        return MediaAssociationRestoreUndo(
            applied = snapshot,
            previous = MediaAssociationSnapshot(
                subtitlesByUri = subtitleState.previous,
                lyricsByUri = lyricsState.previous,
            ),
            previouslyDismissedSubtitles = subtitleState.dismissed,
            previouslyDismissedLyrics = lyricsState.dismissed,
        )
    }

    private fun <T> captureAssociationState(
        uris: Set<String>,
        get: (String) -> T?,
        isDismissed: (String) -> Boolean,
        operation: String,
    ): CapturedAssociationState<T> {
        val previous = LinkedHashMap<String, T>()
        val dismissed = LinkedHashSet<String>()
        for (uri in uris) {
            try {
                val value = get(uri)
                if (value != null) previous[uri] = value
                if (isDismissed(uri)) dismissed.add(uri)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AppLog.failure(TAG, operation, error, "uriLength=${uri.length}")
            }
        }
        return CapturedAssociationState(previous = previous, dismissed = dismissed)
    }

    private fun rollbackSubtitleAssociation(
        store: SubtitleAssociationAccess,
        uri: String,
        undo: MediaAssociationRestoreUndo,
    ) {
        try {
            val previous = undo.previous.subtitlesByUri[uri]
            if (previous != null) {
                if (!store.put(uri, previous)) AppLog.w(TAG, "回滚字幕关联失败 length=${uri.length}")
            } else {
                store.remove(uri)
            }
            if (uri in undo.previouslyDismissedSubtitles) store.dismissAutoMatch(uri)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AppLog.failure(TAG, "rollbackSubtitleAssociation", error, "uriLength=${uri.length}")
        }
    }

    private fun rollbackLyricsAssociation(
        store: LyricsAssociationAccess,
        uri: String,
        undo: MediaAssociationRestoreUndo,
    ) {
        try {
            val previous = undo.previous.lyricsByUri[uri]
            if (previous != null) {
                if (!store.put(uri, previous)) AppLog.w(TAG, "回滚歌词关联失败 length=${uri.length}")
            } else {
                store.remove(uri)
            }
            if (uri in undo.previouslyDismissedLyrics) store.dismissAutoMatch(uri)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AppLog.failure(TAG, "rollbackLyricsAssociation", error, "uriLength=${uri.length}")
        }
    }

    private companion object {
        const val TAG = "MediaRepository"
    }
}
