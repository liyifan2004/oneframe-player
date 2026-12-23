/*
[INPUT]: 依赖 JUnit 4、Compose ui.MotionDurationScale、ui.components.HapticTier、主源码 ui.player（shouldAllowQueueSheetDismissGesture、shouldConsumeQueueSheetDismissDrag、resolveQueueSheetDragOffset、shouldDismissQueueSheet、QueueSheetDismissState、QueueDragHapticEvent、queueDragHapticTier、QueueDragHapticTracker）与 kotlinx.coroutines（CoroutineScope、Job、cancel）
[OUTPUT]: 导出 QueueSheetDismissStateTest（列表滚动起点关闭锁存纯规则、阻尼位移递减阻力与向上收回、松手阈值判定、状态机滚动态手势不消耗不关闭、顶部手势过阈值触发唯一关闭回调、拖动触觉拿起/越过/落下三档事件各一次与语义分档，8 个用例）
[POS]: test/ui/player 队列弹层下滑关闭与拖动触觉的纯 JVM 规则与状态机单测，不依赖 Android 运行时。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.ui.MotionDurationScale
import com.liyifan.oneframe.ui.components.HapticTier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueSheetDismissStateTest {
    private object ZeroMotionScale : MotionDurationScale {
        override val scaleFactor: Float = 0f
    }

    private fun createState(
        thresholdPx: Float = 64f,
        onDismiss: () -> Unit,
    ): Pair<QueueSheetDismissState, CoroutineScope> {
        val scope = CoroutineScope(Job() + ZeroMotionScale)
        val state = QueueSheetDismissState(
            scope = scope,
            thresholdPx = { thresholdPx },
            onDismissRequest = onDismiss,
        )
        return state to scope
    }

    @Test
    fun dismiss_gesture_allowed_only_when_list_is_at_top() {
        assertTrue(shouldAllowQueueSheetDismissGesture(listCanScrollBackward = false))
        assertFalse(shouldAllowQueueSheetDismissGesture(listCanScrollBackward = true))
    }

    @Test
    fun list_drag_consumption_requires_latch_and_downward_delta() {
        assertTrue(shouldConsumeQueueSheetDismissDrag(gestureAllowsDismiss = true, availableDeltaY = 12f))
        assertFalse(shouldConsumeQueueSheetDismissDrag(gestureAllowsDismiss = true, availableDeltaY = 0f))
        assertFalse(shouldConsumeQueueSheetDismissDrag(gestureAllowsDismiss = true, availableDeltaY = -12f))
        assertFalse(shouldConsumeQueueSheetDismissDrag(gestureAllowsDismiss = false, availableDeltaY = 12f))
    }

    @Test
    fun drag_offset_applies_damped_resistance_and_reads_back_one_to_one() {
        val first = resolveQueueSheetDragOffset(currentOffsetPx = 0f, deltaPx = 100f, thresholdPx = 64f)
        assertEquals(55f, first, 0.001f)
        val second = resolveQueueSheetDragOffset(currentOffsetPx = first, deltaPx = 100f, thresholdPx = 64f)
        val secondGain = second - first
        assertTrue("位移越大阻力越大，增量应小于首段", secondGain < 55f)
        assertTrue(secondGain > 0f)
        val pullBack = resolveQueueSheetDragOffset(currentOffsetPx = second, deltaPx = -20f, thresholdPx = 64f)
        assertEquals(second - 20f, pullBack, 0.001f)
        assertEquals(0f, resolveQueueSheetDragOffset(currentOffsetPx = 10f, deltaPx = -50f, thresholdPx = 64f), 0.001f)
    }

    @Test
    fun dismiss_threshold_requires_positive_threshold_and_reaching_offset() {
        assertTrue(shouldDismissQueueSheet(offsetPx = 64f, thresholdPx = 64f))
        assertFalse(shouldDismissQueueSheet(offsetPx = 63.9f, thresholdPx = 64f))
        assertFalse(shouldDismissQueueSheet(offsetPx = 100f, thresholdPx = 0f))
    }

    @Test
    fun scrolled_list_gesture_never_consumes_drag_or_dismisses() {
        var dismissCount = 0
        val (state, scope) = createState { dismissCount++ }
        state.beginListGesture(listCanScrollBackward = true)
        assertFalse(state.canConsumeListDrag(120f))
        assertEquals(0f, state.dragOffsetPx, 0f)
        assertFalse(state.settleAfterDrag())
        assertEquals(0, dismissCount)
        scope.cancel()
    }

    @Test
    fun top_list_gesture_damped_to_threshold_settles_and_dismisses_once() {
        var dismissCount = 0
        val (state, scope) = createState { dismissCount++ }
        state.beginListGesture(listCanScrollBackward = false)
        assertTrue(state.canConsumeListDrag(120f))
        repeat(4) { state.onDrag(60f) }
        assertTrue("阻尼后累积位移应达到 64dp 阈值", state.dragOffsetPx >= 64f)
        assertTrue(state.settleAfterDrag())
        assertEquals(1, dismissCount)
        assertEquals(1f, state.exitProgress, 0f)
        state.requestDismiss()
        state.requestDismiss()
        assertEquals("关闭回调只触发一次", 1, dismissCount)
        scope.cancel()
    }

    @Test
    fun drag_haptic_tracker_emits_pickup_cross_and_drop_once() {
        val tracker = QueueDragHapticTracker()
        assertEquals(QueueDragHapticEvent.PICKED_UP, tracker.onDragStart(fromIndex = 1))
        assertNull("重复开始不重复拿起触觉", tracker.onDragStart(fromIndex = 1))
        assertNull("仍在原槽位不触发越过", tracker.onHover(targetIndex = 1))
        assertEquals(QueueDragHapticEvent.CROSSED, tracker.onHover(targetIndex = 2))
        assertNull("同一落点不重复触觉", tracker.onHover(targetIndex = 2))
        assertEquals(QueueDragHapticEvent.CROSSED, tracker.onHover(targetIndex = 3))
        assertEquals(QueueDragHapticEvent.DROPPED, tracker.onDragEnd())
        assertNull("重复结束不重复落下触觉", tracker.onDragEnd())
        tracker.onDragCancel()
        assertNull("取消不触发触觉", tracker.onDragEnd())
    }

    @Test
    fun drag_haptic_events_map_to_distinct_semantic_tiers() {
        val tiers = QueueDragHapticEvent.entries.map(::queueDragHapticTier)
        assertEquals(3, tiers.toSet().size)
        assertEquals(HapticTier.PRIMARY, queueDragHapticTier(QueueDragHapticEvent.PICKED_UP))
        assertEquals(HapticTier.TAP, queueDragHapticTier(QueueDragHapticEvent.CROSSED))
        assertEquals(HapticTier.SELECT, queueDragHapticTier(QueueDragHapticEvent.DROPPED))
        assertNotEquals(
            queueDragHapticTier(QueueDragHapticEvent.PICKED_UP),
            queueDragHapticTier(QueueDragHapticEvent.DROPPED),
        )
    }
}
