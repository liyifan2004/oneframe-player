/*
[INPUT]: 依赖 JUnit 4；依赖主源码 ui.notice（AppNotice、AppNoticeAction、AppNoticeQueuePolicy、AppNoticeQueueState）
[OUTPUT]: 导出 AppNoticeQueuePolicyTest（同屏单条与排队顺序、上限 3 淘汰最旧无动作提示、带动作提示永不丢弃且全保护溢出保留、同 id 去重、动作只认领一次、到期出队与提升计时、关闭指定项、宿主挂载重计完整时长与定时器运行条件，9 个用例）
[POS]: ui/notice 的纯 JVM 队列规则单测，不依赖 Compose 与 Android，锁定 AppNoticeQueuePolicy 的去重、上限淘汰、保护撤销提示、一次性动作与到期语义。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.notice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppNoticeQueuePolicyTest {
    private val policy = AppNoticeQueuePolicy()

    private fun plainNotice(id: String): AppNotice = AppNotice.plain(id = id, text = id)

    private fun undoNotice(id: String, onUndo: () -> Unit = {}): AppNotice = AppNotice.plain(
        id = id,
        text = id,
        action = AppNoticeAction(label = "撤销", onAction = onUndo),
    )

    @Test
    fun enqueue_shows_one_at_a_time_and_queues_the_rest_in_order() {
        var state = AppNoticeQueueState()
        state = policy.enqueue(state, plainNotice("a"), nowMillis = 100L)
        state = policy.enqueue(state, plainNotice("b"), nowMillis = 200L)
        state = policy.enqueue(state, plainNotice("c"), nowMillis = 300L)

        assertEquals("a", state.current?.id)
        assertEquals(listOf("b", "c"), state.waiting.map { it.id })
        assertEquals(3, state.size)
        assertEquals(100L, state.currentShownAtMillis)
    }

    @Test
    fun overflow_evicts_oldest_plain_notice_and_keeps_limit_three() {
        var state = AppNoticeQueueState()
        state = policy.enqueue(state, plainNotice("a"), nowMillis = 0L)
        state = policy.enqueue(state, plainNotice("b"), nowMillis = 10L)
        state = policy.enqueue(state, plainNotice("c"), nowMillis = 20L)
        state = policy.enqueue(state, plainNotice("d"), nowMillis = 30L)

        assertEquals(3, state.size)
        assertEquals("b", state.current?.id)
        assertEquals(listOf("c", "d"), state.waiting.map { it.id })
        assertEquals(30L, state.currentShownAtMillis)
        assertFalse(state.containsId("a"))
    }

    @Test
    fun action_notice_is_never_evicted_and_oldest_plain_is_dropped_instead() {
        var state = AppNoticeQueueState()
        state = policy.enqueue(state, plainNotice("a"), nowMillis = 0L)
        state = policy.enqueue(state, undoNotice("undo-1"), nowMillis = 10L)
        state = policy.enqueue(state, plainNotice("c"), nowMillis = 20L)
        state = policy.enqueue(state, plainNotice("d"), nowMillis = 30L)

        assertEquals(3, state.size)
        assertEquals("undo-1", state.current?.id)
        assertEquals(listOf("c", "d"), state.waiting.map { it.id })
        assertTrue(state.containsId("undo-1"))
        assertFalse(state.containsId("a"))
    }

    @Test
    fun protected_notices_overflow_only_when_no_plain_notice_exists() {
        var state = AppNoticeQueueState()
        state = policy.enqueue(state, undoNotice("u1"), nowMillis = 0L)
        state = policy.enqueue(state, undoNotice("u2"), nowMillis = 10L)
        state = policy.enqueue(state, undoNotice("u3"), nowMillis = 20L)
        state = policy.enqueue(state, undoNotice("u4"), nowMillis = 30L)

        assertEquals(4, state.size)
        assertEquals("u1", state.current?.id)
        assertEquals(listOf("u2", "u3", "u4"), state.waiting.map { it.id })

        val afterPlain = policy.enqueue(state, plainNotice("plain"), nowMillis = 40L)
        assertEquals(state, afterPlain)
        assertFalse(afterPlain.containsId("plain"))
    }

    @Test
    fun same_id_is_deduplicated_against_current_and_waiting() {
        var state = AppNoticeQueueState()
        state = policy.enqueue(state, plainNotice("a"), nowMillis = 0L)
        val duplicateCurrent = policy.enqueue(state, plainNotice("a"), nowMillis = 10L)
        assertEquals(state, duplicateCurrent)

        state = policy.enqueue(state, plainNotice("b"), nowMillis = 20L)
        val duplicateWaiting = policy.enqueue(state, plainNotice("b"), nowMillis = 30L)
        assertEquals(state, duplicateWaiting)
        assertEquals(2, state.size)
    }

    @Test
    fun action_is_claimed_only_once_and_closes_notice() {
        var invocations = 0
        var state = policy.enqueue(
            AppNoticeQueueState(),
            undoNotice("undo-1") { invocations += 1 },
            nowMillis = 0L,
        )

        val firstClaim = policy.consumeAction(state, "undo-1", nowMillis = 100L)
        assertEquals("撤销", firstClaim.action?.label)
        firstClaim.action?.onAction?.invoke()
        state = firstClaim.state
        assertNull(state.current)
        assertEquals(1, invocations)

        val secondClaim = policy.consumeAction(state, "undo-1", nowMillis = 200L)
        assertNull(secondClaim.action)
        secondClaim.action?.onAction?.invoke()
        assertEquals(1, invocations)
    }

    @Test
    fun notices_expire_at_tone_specific_durations_and_promote_next() {
        var state = AppNoticeQueueState()
        state = policy.enqueue(state, plainNotice("plain"), nowMillis = 1_000L)
        state = policy.enqueue(state, undoNotice("undo-1"), nowMillis = 1_010L)

        assertEquals(4_000L, policy.durationMillis(plainNotice("x")))
        assertEquals(6_000L, policy.durationMillis(undoNotice("y")))
        assertEquals(5_000L, policy.deadlineMillis(state))

        assertEquals(state, policy.expire(state, nowMillis = 4_999L))
        state = policy.expire(state, nowMillis = 5_000L)
        assertEquals("undo-1", state.current?.id)
        assertEquals(5_000L, state.currentShownAtMillis)

        assertEquals(state, policy.expire(state, nowMillis = 10_999L))
        state = policy.expire(state, nowMillis = 11_000L)
        assertNull(state.current)
        assertEquals(0, state.size)
    }

    @Test
    fun dismiss_removes_waiting_or_current_and_promotes_next() {
        var state = AppNoticeQueueState()
        state = policy.enqueue(state, plainNotice("a"), nowMillis = 0L)
        state = policy.enqueue(state, plainNotice("b"), nowMillis = 10L)
        state = policy.enqueue(state, plainNotice("c"), nowMillis = 20L)

        state = policy.dismiss(state, "b", nowMillis = 30L)
        assertEquals(listOf("c"), state.waiting.map { it.id })
        assertEquals("a", state.current?.id)

        state = policy.dismiss(state, "a", nowMillis = 40L)
        assertEquals("c", state.current?.id)
        assertEquals(40L, state.currentShownAtMillis)

        state = policy.dismiss(state, "c", nowMillis = 50L)
        assertNull(state.current)
        assertEquals(0, state.size)
    }

    @Test
    fun host_mount_restarts_current_timing_and_expiry_requires_mounted_host() {
        val empty = AppNoticeQueueState()
        assertEquals(empty, policy.onHostMounted(empty, nowMillis = 500L))
        assertFalse(policy.shouldRunExpiry(empty, hostMounted = true))
        assertFalse(policy.shouldRunExpiry(empty, hostMounted = false))

        var state = policy.enqueue(AppNoticeQueueState(), plainNotice("plain"), nowMillis = 100L)
        state = policy.enqueue(state, undoNotice("undo-1"), nowMillis = 110L)
        assertFalse("宿主未挂载时不得运行过期定时器", policy.shouldRunExpiry(state, hostMounted = false))
        assertTrue("宿主已挂载且存在当前提示时运行过期定时器", policy.shouldRunExpiry(state, hostMounted = true))

        val mounted = policy.onHostMounted(state, nowMillis = 5_000L)
        assertEquals(5_000L, mounted.currentShownAtMillis)
        assertEquals(9_000L, policy.deadlineMillis(mounted))
        assertEquals(listOf("undo-1"), mounted.waiting.map { it.id })
    }
}
