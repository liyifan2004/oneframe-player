/*
[INPUT]: 依赖 kotlinx.coroutines.flow（Flow、emptyFlow）与同包 NOTICE_QUEUE_MAX_SIZE
[OUTPUT]: 导出 data class UndoOfferUi(id、summary)、类型别名 UndoOffer 与 UndoOfferSource 接口（offers、pendingRecovery、默认委托单条查询的 pendingRecoveries(limit = NOTICE_QUEUE_MAX_SIZE)、undo 与空实现 None）
[POS]: ui/notice 的撤销提示来源契约，隔离 AppNoticeHost 与撤销数据层。适配器 RepositoryUndoOfferSource 把 UndoRepository 的撤销记录映射为 UndoOfferUi 传入 AppNoticeHost；宿主据此投递带「撤销」动作的提示并在启动首帧消费最多队列上限条未过期恢复记录，默认 pendingRecoveries 保证旧单条实现继续兼容。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.notice

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/** 撤销提示的最小视图模型：id 用于去重与执行撤销，summary 为提示正文。 */
data class UndoOfferUi(
    val id: Long,
    val summary: String,
)

/** 与 data.undo.UndoOffer 字段一致的别名，供撤销提示消费方按原接口约定书写。 */
typealias UndoOffer = UndoOfferUi

/** 撤销记录来源：活动撤销流、启动首帧恢复查询与按 id 执行撤销。 */
interface UndoOfferSource {
    val offers: Flow<UndoOffer>

    suspend fun pendingRecovery(): UndoOffer?

    /** 启动首帧恢复查询（新的在前，最多 limit 条）；默认委托单条 pendingRecovery 保持旧实现兼容。 */
    suspend fun pendingRecoveries(limit: Int = NOTICE_QUEUE_MAX_SIZE): List<UndoOffer> =
        pendingRecovery()?.let { offer -> listOf(offer) }.orEmpty()

    suspend fun undo(id: Long)

    object None : UndoOfferSource {
        override val offers: Flow<UndoOffer> = emptyFlow()

        override suspend fun pendingRecovery(): UndoOffer? = null

        override suspend fun undo(id: Long) = Unit
    }
}
