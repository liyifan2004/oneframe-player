/*
[INPUT]: 依赖同包 AppNotice、AppNoticeAction
[OUTPUT]: 导出 NOTICE_QUEUE_MAX_SIZE(3)、AppNoticeQueueState（current、waiting、currentShownAtMillis 与 all/size/containsId）、AppNoticeActionClaim（state 与一次性认领的 action）、AppNoticeQueuePolicy（durationMillis、deadlineMillis、onHostMounted、shouldRunExpiry、enqueue、dismiss、expire、consumeAction 纯规则）
[POS]: ui/notice 的纯队列规则，不依赖 Compose 与 Android，供 JVM 单测与 DefaultAppNoticeController 复用。同一时刻仅 current 可见；全部提示排队；队列上限 3 条，超出时只淘汰最旧无动作提示；带动作提示永不丢弃，无普通提示可淘汰时允许超出上限；同 id 去重；同一提示的动作只认领一次；到期自动出队并提升下一条；仅宿主已挂载且存在当前提示时运行过期定时器，宿主挂载时当前提示重新按完整时长计时。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.notice

const val NOTICE_QUEUE_MAX_SIZE: Int = 3

/** 队列状态：current 为当前唯一显示项，waiting 为按先后排队的等待项，currentShownAtMillis 为 current 开始计时时刻。 */
data class AppNoticeQueueState(
    val current: AppNotice? = null,
    val waiting: List<AppNotice> = emptyList(),
    val currentShownAtMillis: Long = 0L,
) {
    val all: List<AppNotice>
        get() = listOfNotNull(current) + waiting

    val size: Int
        get() = waiting.size + if (current != null) 1 else 0

    fun containsId(id: String): Boolean = all.any { it.id == id }
}

/** 动作认领结果：state 为认领后的队列状态，action 为一次性返回的动作（重复认领或不存在时为 null）。 */
data class AppNoticeActionClaim(
    val state: AppNoticeQueueState,
    val action: AppNoticeAction?,
)

class AppNoticeQueuePolicy(
    private val maxQueueSize: Int = NOTICE_QUEUE_MAX_SIZE,
) {
    init {
        require(maxQueueSize > 0) { "提示队列上限必须大于 0" }
    }

    /** 有动作提示 6000ms，无动作提示 4000ms。 */
    fun durationMillis(notice: AppNotice): Long = if (notice.hasAction) {
        AppNotice.DURATION_WITH_ACTION_MS
    } else {
        AppNotice.DURATION_WITHOUT_ACTION_MS
    }

    /** 当前提示的到期时刻；无当前提示返回 null。 */
    fun deadlineMillis(state: AppNoticeQueueState): Long? = state.current?.let { current ->
        state.currentShownAtMillis + durationMillis(current)
    }

    /** 宿主挂载时当前提示重新按完整时长计时；无当前提示原样返回。 */
    fun onHostMounted(
        state: AppNoticeQueueState,
        nowMillis: Long,
    ): AppNoticeQueueState = if (state.current == null) {
        state
    } else {
        state.copy(currentShownAtMillis = nowMillis)
    }

    /** 过期定时器只在宿主已挂载且存在当前提示时运行。 */
    fun shouldRunExpiry(
        state: AppNoticeQueueState,
        hostMounted: Boolean,
    ): Boolean = hostMounted && state.current != null

    /** 入队：同 id 去重；超过上限时从最旧到最新淘汰无动作提示，带动作提示永不丢弃。 */
    fun enqueue(
        state: AppNoticeQueueState,
        notice: AppNotice,
        nowMillis: Long,
    ): AppNoticeQueueState {
        if (state.containsId(notice.id)) return state
        val trimmed = evictOverflow(state.all + notice)
        if (trimmed.isEmpty()) return state
        if (trimmed.first().id == state.current?.id) {
            return state.copy(waiting = trimmed.drop(1))
        }
        return state.copy(
            current = trimmed.first(),
            waiting = trimmed.drop(1),
            currentShownAtMillis = nowMillis,
        )
    }

    /** 关闭指定 id 的提示（当前或排队中）；关闭当前项时提升下一条并重新计时。 */
    fun dismiss(
        state: AppNoticeQueueState,
        id: String,
        nowMillis: Long,
    ): AppNoticeQueueState {
        if (state.current?.id == id) {
            return promote(state.waiting, state, nowMillis)
        }
        if (state.waiting.none { it.id == id }) return state
        return state.copy(waiting = state.waiting.filterNot { it.id == id })
    }

    /** 到期检查：当前提示达到截止时刻则出队并提升下一条，未到期原样返回。 */
    fun expire(
        state: AppNoticeQueueState,
        nowMillis: Long,
    ): AppNoticeQueueState {
        val current = state.current ?: return state
        val deadline = state.currentShownAtMillis + durationMillis(current)
        if (nowMillis < deadline) return state
        return dismiss(state, current.id, nowMillis)
    }

    /** 一次性认领动作：成功时移除该提示并返回 action，重复认领或提示无动作返回 null。 */
    fun consumeAction(
        state: AppNoticeQueueState,
        id: String,
        nowMillis: Long,
    ): AppNoticeActionClaim {
        val entry = state.all.firstOrNull { it.id == id } ?: return AppNoticeActionClaim(state, null)
        val action = entry.action ?: return AppNoticeActionClaim(state, null)
        return AppNoticeActionClaim(dismiss(state, id, nowMillis), action)
    }

    private fun evictOverflow(items: List<AppNotice>): List<AppNotice> {
        val result = items.toMutableList()
        while (result.size > maxQueueSize) {
            val index = result.indexOfFirst { it.action == null }
            if (index == -1) break
            result.removeAt(index)
        }
        return result
    }

    private fun promote(
        remaining: List<AppNotice>,
        state: AppNoticeQueueState,
        nowMillis: Long,
    ): AppNoticeQueueState {
        val next = remaining.firstOrNull() ?: return state.copy(
            current = null,
            waiting = emptyList(),
            currentShownAtMillis = 0L,
        )
        return state.copy(
            current = next,
            waiting = remaining.drop(1),
            currentShownAtMillis = nowMillis,
        )
    }
}
