/*
[INPUT]: 不依赖其他模块，仅使用 Kotlin 标准库
[OUTPUT]: 导出 PlaybackQueueHandoff 单例（PendingQueue、set、consume、clear）
[POS]: ui/player 的跨页面一次性播放队列交接。FolderRoute、Favorites、History、Search 在点击条目或播放全部/随机播放时写入本次队列 id 顺序与可选队列标识 queueKey（由 QueueOrderIdentity 按来源与筛选条件生成，供手动顺序持久化），导航到 player/{mediaId} 后由 PlayerViewModel 初始化时同步消费一次并立即清空；单条点击播放前清空旧队列，避免残留队列影响其他入口。队列只保存 id，不持有 MediaItemEntity，消费后无内存驻留；进程重建或 ViewModel 重建后交接为空，自动回退兄弟队列。所有访问经对象锁串行化。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

object PlaybackQueueHandoff {
    /** 待消费队列：mediaIds 按来源默认顺序排列，initialMediaId 为可选显式起始媒体，queueKey 为手动顺序持久化标识。 */
    data class PendingQueue(
        val mediaIds: List<Long>,
        val initialMediaId: Long? = null,
        val queueKey: String? = null,
    )

    private var pending: PendingQueue? = null

    /** 写入一次性队列并覆盖旧值；空列表等价于清空。 */
    @Synchronized
    fun set(mediaIds: List<Long>, initialMediaId: Long? = null, queueKey: String? = null) {
        pending = if (mediaIds.isEmpty()) {
            null
        } else {
            PendingQueue(mediaIds = mediaIds.toList(), initialMediaId = initialMediaId, queueKey = queueKey)
        }
    }

    /** 取出待消费队列并立即清空；无队列返回 null。 */
    @Synchronized
    fun consume(): PendingQueue? {
        val current = pending
        pending = null
        return current
    }

    /** 清空待消费队列。 */
    @Synchronized
    fun clear() {
        pending = null
    }
}
