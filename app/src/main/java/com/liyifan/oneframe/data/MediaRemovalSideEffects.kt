/*
[INPUT]: 依赖 util.AppLog、同包 ThumbnailStore、SubtitleAssociationAccess、LyricsAssociationAccess、RemovedMediaAssociationAccess、kotlinx.coroutines（CoroutineDispatcher、withContext）
[OUTPUT]: 导出 internal 类 MediaRemovalSideEffects（applyRemoved、readRemovedAt、removeExpiredAssociations、pruneRemoved）
[POS]: data 层可逆移除的非数据库副作用与软删除账本边界。提交后清理缩略图并记录被移除 URI 的移除时间；按需读取账本、删除过期外挂字幕/歌词关联并修剪账本；账本写入失败记录 AppLog，数据库异常由 MediaRepository 包装层记录 AppLog 后降级。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

internal class MediaRemovalSideEffects(
    private val thumbnailStore: ThumbnailStore?,
    private val subtitleAssociationStore: SubtitleAssociationAccess?,
    private val lyricsAssociationStore: LyricsAssociationAccess?,
    private val removedMediaAssociationStore: RemovedMediaAssociationAccess?,
    private val associationDispatcher: CoroutineDispatcher,
) {
    /** 提交后清理缩略图缓存并记录被移除 URI 的移除时间；账本写入失败记录 AppLog 不中断移除结果。 */
    suspend fun applyRemoved(mediaUris: List<String>, nowMs: Long) {
        if (mediaUris.isEmpty()) return
        thumbnailStore?.remove(mediaUris)
        recordRemoved(mediaUris, nowMs)
    }

    suspend fun readRemovedAt(): Map<String, Long> {
        val store = removedMediaAssociationStore ?: return emptyMap()
        return withContext(associationDispatcher) { store.readRemovedAt() }
    }

    suspend fun removeExpiredAssociations(expiredUris: List<String>) {
        withContext(associationDispatcher) {
            subtitleAssociationStore?.removeAll(expiredUris)
            lyricsAssociationStore?.removeAll(expiredUris)
        }
    }

    suspend fun pruneRemoved(mediaUris: List<String>) {
        val store = removedMediaAssociationStore ?: return
        if (mediaUris.isEmpty()) return
        val removed = withContext(associationDispatcher) { store.removeRecorded(mediaUris) }
        if (!removed) AppLog.w(TAG, "清理移除媒体关联账本失败 count=${mediaUris.size}")
    }

    private suspend fun recordRemoved(mediaUris: List<String>, nowMs: Long) {
        val store = removedMediaAssociationStore ?: return
        val recorded = withContext(associationDispatcher) { store.recordRemoved(mediaUris, nowMs) }
        if (!recorded) AppLog.w(TAG, "记录移除媒体关联账本失败 count=${mediaUris.size}")
    }

    private companion object {
        const val TAG = "MediaRepository"
    }
}
