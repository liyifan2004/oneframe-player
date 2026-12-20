/*
[INPUT]: 依赖 util.AppLog、同包 ThumbnailStore、SubtitleAssociationAccess、LyricsAssociationAccess、RemovedMediaAssociationAccess、kotlinx.coroutines（CancellationException、CoroutineDispatcher、withContext）
[OUTPUT]: 导出 internal 类 MediaRemovalSideEffects（recordRemoved、applyRemoved、readRemovedAt、removeExpiredAssociations、pruneRemoved）
[POS]: data 层可逆移除的非数据库副作用与软删除账本边界。recordRemoved 供事务提交前先记录被移除 URI 的移除时间，applyRemoved 先记账后清理缩略图；按需读取账本、删除过期外挂字幕/歌词关联并修剪账本；账本写入失败记录 AppLog，数据库异常由 MediaRepository 包装层记录 AppLog 后降级。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

internal class MediaRemovalSideEffects(
    private val thumbnailStore: ThumbnailStore?,
    private val subtitleAssociationStore: SubtitleAssociationAccess?,
    private val lyricsAssociationStore: LyricsAssociationAccess?,
    private val removedMediaAssociationStore: RemovedMediaAssociationAccess?,
    private val associationDispatcher: CoroutineDispatcher,
) {
    /** 提交后先记录被移除 URI 的移除时间、再清理缩略图缓存，避免记账前被杀导致过期关联永不清理；账本写入失败记录 AppLog 不中断移除结果。 */
    suspend fun applyRemoved(mediaUris: List<String>, nowMs: Long) {
        if (mediaUris.isEmpty()) return
        recordRemoved(mediaUris, nowMs)
        thumbnailStore?.remove(mediaUris)
    }

    /** 记录被移除 URI 的移除时间毫秒；空集合直接返回，存储写入失败或异常记录 AppLog 不向调用方抛出。 */
    suspend fun recordRemoved(mediaUris: List<String>, nowMs: Long) {
        if (mediaUris.isEmpty()) return
        val store = removedMediaAssociationStore ?: return
        val outcome = runCatching {
            withContext(associationDispatcher) { store.recordRemoved(mediaUris, nowMs) }
        }
        val failure = outcome.exceptionOrNull()
        if (failure != null) {
            if (failure is CancellationException) throw failure
            AppLog.w(TAG, "记录移除媒体关联账本失败 count=${mediaUris.size}", failure)
            return
        }
        if (!outcome.getOrDefault(false)) AppLog.w(TAG, "记录移除媒体关联账本失败 count=${mediaUris.size}")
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

    private companion object {
        const val TAG = "MediaRepository"
    }
}
