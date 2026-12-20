/*
[INPUT]: 依赖 data.undo（UndoRepository、UndoResult）、data.MediaTagRepository、Compose runtime 无关的 kotlinx.coroutines（CoroutineScope、Dispatchers、SupervisorJob、CancellationException、Flow、catch、launch、map、currentCoroutineContext、isActive）与同包 AppNotice、AppNoticeAction、AppNoticeBus、AppNoticeTone、UndoOffer、UndoOfferSource、UndoOfferUi、util.AppLog；依赖 R.string.notice_undo_failed、notice_undo_failed_folder_not_empty、notice_undo_failed_tag_name_taken、notice_folder_restore_partial 与构造注入的重试关联动作文案
[OUTPUT]: 导出 RepositoryUndoOfferSource(repository, retryAssociationsLabel, scope)（把撤销仓库的记录映射为提示宿主可消费的 UndoOfferSource，含多条待恢复 pendingRecoveries 与单条 pendingRecovery；部分恢复时投递带「重试关联」动作的提示并只调用 retryPartialSnapshots 重试部分快照）与 internal mapUndoOffers 流映射入口
[POS]: ui/notice 与 data/undo 之间唯一的接线。MainActivity 用它把 container.undoRepository 交给 AppNoticeHost；撤销返回 NotFound/Expired/一般 Failed 时经 AppNoticeBus 投递 notice_undo_failed danger 提示，Failed 原因码为 FAILURE_REASON_IMPORTED_FOLDER_NOT_EMPTY 时投递 notice_undo_failed_folder_not_empty danger 提示，为 MediaTagRepository.FAILURE_REASON_TAG_NAME_TAKEN 时投递 notice_undo_failed_tag_name_taken danger 提示，为 MediaRepository.FAILURE_REASON_IMPORTED_FOLDER_PATH_TAKEN 时投递 notice_undo_failed_folder_path_taken danger 提示，PartialRestored（文件夹行已恢复但外挂关联未全部写回）时投递 notice_folder_restore_partial 并在动作中经注入 scope 只重试部分快照；重试结果复用同一结果映射，异常记录 AppLog 后按 Failed 提示；读取单条与多条待恢复记录经 runCatching 兜底异常（取消仍重抛），offers 流异常经 Flow.catch 兜底，两者均用 AppLog 记录 warning 后降级，不崩溃也不静默
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.notice

import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.data.MediaTagRepository
import com.liyifan.oneframe.data.undo.UndoRepository
import com.liyifan.oneframe.data.undo.UndoResult
import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val UNDO_OFFER_TAG = "RepositoryUndoOfferSource"

/** 撤销仓库适配器：把 data.undo 的记录映射为提示宿主契约。 */
class RepositoryUndoOfferSource(
    private val repository: UndoRepository,
    private val retryAssociationsLabel: String,
    private val scope: CoroutineScope,
) : UndoOfferSource {
    override val offers: Flow<UndoOffer> = mapUndoOffers(repository.offers)

    override suspend fun pendingRecovery(): UndoOffer? {
        val result = runCatching {
            repository.pendingRecovery()?.let { UndoOfferUi(id = it.id, summary = it.summary) }
        }
        return result.getOrElse { error ->
            if (error is CancellationException && !currentCoroutineContext().isActive) throw error
            AppLog.failure(UNDO_OFFER_TAG, "读取待恢复撤销失败", error)
            null
        }
    }

    override suspend fun pendingRecoveries(limit: Int): List<UndoOffer> {
        val result = runCatching {
            repository.pendingRecoveries(limit).map { UndoOfferUi(id = it.id, summary = it.summary) }
        }
        return result.getOrElse { error ->
            if (error is CancellationException && !currentCoroutineContext().isActive) throw error
            AppLog.failure(UNDO_OFFER_TAG, "读取待恢复撤销失败", error)
            emptyList()
        }
    }

    override suspend fun undo(id: Long) {
        handleUndoResult(id, repository.undo(id))
    }

    private fun handleUndoResult(id: Long, result: UndoResult) {
        when (result) {
            UndoResult.Restored, UndoResult.AlreadyRestored -> Unit
            UndoResult.NotFound, UndoResult.Expired -> postUndoFailed(id, R.string.notice_undo_failed)
            is UndoResult.Failed -> postUndoFailed(id, undoFailedNoticeResource(result.reason))
            is UndoResult.PartialRestored -> postPartialRestored(id)
        }
    }

    private fun postPartialRestored(id: Long) {
        AppNoticeBus.post(
            AppNotice.resource(
                id = "$UNDO_PARTIAL_NOTICE_ID_PREFIX$id",
                resId = R.string.notice_folder_restore_partial,
                action = AppNoticeAction(label = retryAssociationsLabel) {
                    scope.launch { retryPartialSnapshots(id) }
                },
            ),
        )
    }

    private suspend fun retryPartialSnapshots(id: Long) {
        val result = runCatching { repository.retryPartialSnapshots(id) }
            .getOrElse { error ->
                if (error is CancellationException) throw error
                AppLog.failure(UNDO_OFFER_TAG, "重试撤销部分快照失败 id=$id", error)
                UndoResult.Failed(error.message ?: "retry_failed")
            }
        handleUndoResult(id, result)
    }

    private fun postUndoFailed(id: Long, resId: Int) {
        AppNoticeBus.post(
            AppNotice.resource(
                id = "$UNDO_FAILED_NOTICE_ID_PREFIX$id",
                resId = resId,
                tone = AppNoticeTone.DANGER,
            ),
        )
    }

    private fun undoFailedNoticeResource(reason: String): Int = when (reason) {
        UndoRepository.FAILURE_REASON_IMPORTED_FOLDER_NOT_EMPTY -> R.string.notice_undo_failed_folder_not_empty
        MediaTagRepository.FAILURE_REASON_TAG_NAME_TAKEN -> R.string.notice_undo_failed_tag_name_taken
        MediaRepository.FAILURE_REASON_IMPORTED_FOLDER_PATH_TAKEN -> R.string.notice_undo_failed_folder_path_taken
        else -> R.string.notice_undo_failed
    }

    private companion object {
        const val UNDO_FAILED_NOTICE_ID_PREFIX = "undo-failed-"
        const val UNDO_PARTIAL_NOTICE_ID_PREFIX = "undo-partial-"
    }
}

/** 把仓库撤销记录映射为提示模型；上游异常记录 warning 后正常结束流。 */
internal fun mapUndoOffers(
    offers: Flow<com.liyifan.oneframe.data.undo.UndoOffer>,
): Flow<UndoOffer> = offers
    .map { UndoOfferUi(id = it.id, summary = it.summary) }
    .catch { error ->
        AppLog.failure(UNDO_OFFER_TAG, "收集撤销提示失败", error)
    }
