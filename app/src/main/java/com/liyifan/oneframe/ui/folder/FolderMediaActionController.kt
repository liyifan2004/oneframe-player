/*
[INPUT]: 依赖 data（MediaRepository、MediaItemEntity）、domain.MediaSelectionPolicy、ui.components.launchUiAction、kotlinx.coroutines（CoroutineScope、Job、launch）与 R.string/R.plurals 的 folder_* 非撤销失败与部分结果资源；依赖同包 FolderUiState、FolderMessage
[OUTPUT]: 导出 internal 类 FolderMediaActionController（toggleFavorite、setSelectedFavorite、resetSelectedWatched、markSelectedWatched、hideMediaIds、hideSelectedMedia、hideMedia、removeMediaIds、removeSelectedMedia、removeMedia）
[POS]: ui/folder 的批量媒体动作委托。统一批量操作守卫（batchJob 互斥、取消重抛、失败日志与消息）、收藏去重在途集合；隐藏、观看进度与移除调用 MediaRepository 的目录页专用可逆方法（resetWatchedBatchReversible、setWatchedBatchReversible、setHiddenBatchReversible、removeMediaByIdsReversible），成功反馈由 data.undo 基座经全局提示通道自动发出，控制器不再持有内存撤销快照或自建撤销提示，仅发送失败、时长未知与部分跳过消息。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.domain.MediaSelectionPolicy
import com.liyifan.oneframe.ui.components.launchUiAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job

internal class FolderMediaActionController(
    private val repository: MediaRepository,
    private val scope: CoroutineScope,
    private val currentState: () -> FolderUiState,
    private val clearSelection: () -> Unit,
    private val postMessage: (FolderMessage) -> Unit,
) {
    private var batchJob: Job? = null
    private val favoriteMutationsInFlight = mutableSetOf<Long>()

    /** 切换条目收藏标记并写库；同一媒体写库进行中时忽略重复点击，失败提示重试。 */
    fun toggleFavorite(item: MediaItemEntity) {
        if (!favoriteMutationsInFlight.add(item.id)) return
        scope.launchUiAction(
            tag = "Folder",
            action = "toggleFavorite",
            detail = { "mediaId=${item.id}" },
            onFailure = {
                postMessage(FolderMessage.LocalizedInfo(R.string.folder_favorite_failed))
            },
            onFinally = { favoriteMutationsInFlight.remove(item.id) },
        ) {
            repository.setFavorite(id = item.id, favorite = !item.isFavorite)
        }
    }

    private fun selectedVisibleIds(state: FolderUiState): Set<Long> = MediaSelectionPolicy.retainSelectable(
        selectedIds = state.selectedIds,
        targets = state.items.map { it.toSelectionTarget() },
    )

    /**
     * 统一批量操作守卫：同一时间只运行一个批量任务；取消原样重抛；其他异常记录日志并发送 [failureMessage]。
     */
    private fun launchBatch(failureMessage: FolderMessage, block: suspend () -> Unit) {
        if (batchJob?.isActive == true) return
        batchJob = scope.launchUiAction(
            tag = "Folder",
            action = "batchOperation",
            onFailure = { postMessage(failureMessage) },
        ) {
            block()
        }
    }

    /**
     * 把当前可见选中项批量设为 [favorite]。
     * 成功后清空选择并发出结果消息；写库失败保留选择并提示重试。
     */
    fun setSelectedFavorite(favorite: Boolean) {
        val state = currentState()
        val visibleSelectedIds = selectedVisibleIds(state)
        if (visibleSelectedIds.isEmpty()) return
        val count = visibleSelectedIds.size
        launchBatch(FolderMessage.LocalizedInfo(R.string.folder_favorite_failed)) {
            repository.setFavoriteBatch(ids = visibleSelectedIds, favorite = favorite)
            clearSelection()
            val message = if (favorite) {
                FolderMessage.LocalizedInfo(
                    R.plurals.folder_favorite_success_format,
                    listOf(count),
                    quantity = count,
                )
            } else {
                FolderMessage.LocalizedInfo(
                    R.plurals.folder_unfavorite_success_format,
                    listOf(count),
                    quantity = count,
                )
            }
            postMessage(message)
        }
    }

    /** 把当前可见选中项批量标记为未观看：进度归零并移出历史，成功后清空选择，可撤销反馈由基座提示发出。 */
    fun resetSelectedWatched() {
        val state = currentState()
        val targets = state.items.map { it.toSelectionTarget() }
        val mediaIds = MediaSelectionPolicy.selectedMediaIds(state.selectedIds, targets)
        if (mediaIds.isEmpty()) return
        launchBatch(FolderMessage.LocalizedInfo(R.string.folder_mark_unwatched_failed)) {
            val affected = repository.resetWatchedBatchReversible(mediaIds)
            if (affected > 0) {
                clearSelection()
            } else {
                postMessage(FolderMessage.LocalizedInfo(R.string.folder_mark_unwatched_failed))
            }
        }
    }

    /** 把当前可见选中项批量标记为已看完：写 positionMs=durationMs 并清空选择，可撤销反馈由基座提示发出。 */
    fun markSelectedWatched() {
        val state = currentState()
        val targets = state.items.map { it.toSelectionTarget() }
        val mediaIds = MediaSelectionPolicy.selectedMediaIds(state.selectedIds, targets)
        if (mediaIds.isEmpty()) return
        val expectedKnownCount = state.items.count { it.id in mediaIds && it.durationMs > 0L }
        launchBatch(FolderMessage.LocalizedInfo(R.string.folder_mark_watched_failed)) {
            val affected = repository.setWatchedBatchReversible(mediaIds)
            val skipped = (mediaIds.size - affected).coerceAtLeast(0)
            when {
                affected > 0 && skipped > 0 -> {
                    clearSelection()
                    postMessage(
                        FolderMessage.LocalizedInfo(
                            R.plurals.folder_mark_watched_partial_format,
                            listOf(affected, skipped),
                            quantity = affected,
                        ),
                    )
                }
                affected > 0 -> clearSelection()
                expectedKnownCount == 0 -> postMessage(
                    FolderMessage.LocalizedInfo(R.string.folder_mark_watched_unknown_duration),
                )
                else -> postMessage(
                    FolderMessage.LocalizedInfo(R.string.folder_mark_watched_failed),
                )
            }
        }
    }

    /**
     * 把当前可见选中项批量设为隐藏（仅改 isHidden，不删库与原始文件）。
     * 成功后清空选择，可撤销反馈由基座提示发出；写库失败保留选择并提示重试。
     */
    fun hideSelectedMedia() {
        val state = currentState()
        val visibleSelectedIds = selectedVisibleIds(state)
        if (visibleSelectedIds.isEmpty()) return
        hideMediaIds(visibleSelectedIds.toList())
    }

    /** 隐藏单个媒体（不要求进入多选）；与批量隐藏共用数据层可逆方法。 */
    fun hideMedia(mediaId: Long) {
        hideMediaIds(listOf(mediaId))
    }

    fun hideMediaIds(ids: List<Long>) {
        if (ids.isEmpty()) return
        launchBatch(FolderMessage.LocalizedInfo(R.string.folder_hide_failed)) {
            val affected = repository.setHiddenBatchReversible(ids = ids, hidden = true)
            if (affected > 0) {
                clearSelection()
            } else {
                postMessage(FolderMessage.LocalizedInfo(R.string.folder_hide_failed))
            }
        }
    }

    /**
     * 从媒体库批量移除当前可见选中的媒体条目。
     * 成功后清空选择，可撤销反馈由基座提示发出；移除失败保留选择并提示重试。
     */
    fun removeSelectedMedia() {
        val state = currentState()
        val targets = state.items.map { it.toSelectionTarget() }
        val mediaIds = MediaSelectionPolicy.selectedMediaIds(state.selectedIds, targets)
        if (mediaIds.isEmpty()) return
        removeMediaIds(mediaIds.toList())
    }

    /** 从媒体库移除单个媒体条目（不要求进入多选）；与批量移除共用可逆移除管线。 */
    fun removeMedia(mediaId: Long) {
        removeMediaIds(listOf(mediaId))
    }

    fun removeMediaIds(mediaIds: List<Long>) {
        if (mediaIds.isEmpty()) return
        launchBatch(FolderMessage.LocalizedInfo(R.string.folder_removal_failed)) {
            val result = repository.removeMediaByIdsReversible(mediaIds)
            clearSelection()
            if (result.removedCount == 0) {
                postMessage(FolderMessage.LocalizedInfo(R.string.folder_removal_none_found))
            }
        }
    }
}
