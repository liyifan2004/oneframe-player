/*
[INPUT]: 依赖 kotlinx.coroutines（CoroutineScope、Job、delay、launch）、kotlinx.coroutines.flow（MutableStateFlow、StateFlow、asStateFlow）、androidx.compose.runtime.staticCompositionLocalOf；依赖同包 AppNotice、AppNoticeAction、AppNoticeQueuePolicy、AppNoticeQueueState 与 AppNoticeBus
[OUTPUT]: 导出 AppNoticeController 接口（current、post、dismiss、performAction 与默认空实现的 onHostMounted/onHostUnmounted）、DefaultAppNoticeController（注入 scope/policy/clock，同步队列状态、按活跃宿主计数仅在计数大于 0 时按截止时间自动出队并在首个宿主挂载时重计完整时长、动作只回调一次）与 LocalAppNoticeController
[POS]: ui/notice 的状态持有者与组合入口。DefaultAppNoticeController 用锁串行化队列变更，把当前提示暴露为 StateFlow 并由 timerToken 防止过期定时器串扰；onHostMounted/onHostUnmounted 维护幂等的活跃宿主挂载计数，宿主全部卸载归零时暂停倒计时且不启动过期定时器，重新有宿主挂载时按完整时长重新计时，多宿主过渡期先挂后卸不会把计数清零；LocalAppNoticeController 默认回落进程级 AppNoticeBus.controller，允许测试与局部替换注入控制器。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.notice

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 提示控制器契约：唯一当前提示、投递、关闭与动作触发。 */
interface AppNoticeController {
    val current: StateFlow<AppNotice?>

    fun post(notice: AppNotice)

    fun dismiss(id: String)

    fun performAction(id: String)

    /** 提示宿主挂载：活跃宿主计数加一，计数从 0 变 1 时按完整时长重新计时。 */
    fun onHostMounted() {}

    /** 提示宿主卸载：活跃宿主计数减一，归零时暂停倒计时并停止过期定时器。 */
    fun onHostUnmounted() {}
}

/** 当前组合的提示控制器；默认指向进程级总线，保证 Composable 与非 Composable 投递进入同一队列。 */
val LocalAppNoticeController = staticCompositionLocalOf<AppNoticeController> { AppNoticeBus.controller }

/** 默认实现：同步更新队列状态，并按当前提示的截止时刻安排一次性过期任务。 */
class DefaultAppNoticeController(
    private val scope: CoroutineScope,
    private val policy: AppNoticeQueuePolicy = AppNoticeQueuePolicy(),
    private val clock: () -> Long = { System.nanoTime() / NANOS_PER_MILLI },
) : AppNoticeController {
    private val lock = Any()
    private var queueState = AppNoticeQueueState()
    private val currentState = MutableStateFlow<AppNotice?>(null)
    private var timerToken = 0L
    private var timerJob: Job? = null
    private var activeHostCount: Int = 0

    override val current: StateFlow<AppNotice?> = currentState.asStateFlow()

    override fun onHostMounted() {
        synchronized(lock) {
            activeHostCount += 1
            if (activeHostCount > 1) return
            val next = policy.onHostMounted(queueState, clock())
            if (next != queueState) {
                queueState = next
            }
            scheduleExpiryLocked()
        }
    }

    override fun onHostUnmounted() {
        synchronized(lock) {
            if (activeHostCount == 0) return
            activeHostCount -= 1
            if (activeHostCount > 0) return
            timerJob?.cancel()
            timerJob = null
            timerToken += 1L
        }
    }

    override fun post(notice: AppNotice) {
        mutate { state -> policy.enqueue(state, notice, clock()) }
    }

    override fun dismiss(id: String) {
        mutate { state -> policy.dismiss(state, id, clock()) }
    }

    override fun performAction(id: String) {
        val action = synchronized(lock) {
            val claim = policy.consumeAction(queueState, id, clock())
            if (claim.state != queueState) {
                queueState = claim.state
                currentState.value = claim.state.current
                scheduleExpiryLocked()
            }
            claim.action
        }
        action?.onAction?.invoke()
    }

    private fun mutate(transform: (AppNoticeQueueState) -> AppNoticeQueueState) {
        synchronized(lock) {
            val next = transform(queueState)
            if (next == queueState) return
            queueState = next
            currentState.value = next.current
            scheduleExpiryLocked()
        }
    }

    private fun scheduleExpiryLocked() {
        timerJob?.cancel()
        timerJob = null
        timerToken += 1L
        val token = timerToken
        val state = queueState
        if (!policy.shouldRunExpiry(state, hostMounted = activeHostCount > 0)) return
        val currentNotice = state.current ?: return
        val deadline = policy.deadlineMillis(state) ?: return
        val remaining = (deadline - clock()).coerceAtLeast(0L)
        val shownAt = state.currentShownAtMillis
        timerJob = scope.launch {
            waitUntilDue(token, currentNotice.id, shownAt, remaining)
        }
    }

    private suspend fun waitUntilDue(
        token: Long,
        noticeId: String,
        shownAt: Long,
        initialRemaining: Long,
    ) {
        var remaining = initialRemaining
        while (true) {
            if (remaining > 0L) delay(remaining)
            remaining = synchronized(lock) {
                if (activeHostCount == 0 || token != timerToken) return
                val state = queueState
                if (state.current?.id != noticeId || state.currentShownAtMillis != shownAt) return
                val now = clock()
                val deadline = policy.deadlineMillis(state) ?: return
                if (now >= deadline) {
                    queueState = policy.expire(state, now)
                    currentState.value = queueState.current
                    scheduleExpiryLocked()
                    return
                }
                deadline - now
            }
        }
    }

    private companion object {
        const val NANOS_PER_MILLI: Long = 1_000_000L
    }
}
