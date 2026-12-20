/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config）、Compose UI Test（createComposeRule、mainClock、waitForIdle）、Compose foundation/layout/runtime/ui（Box、requiredSize、fillMaxSize、mutableStateOf、LocalDensity、onGloballyPositioned、positionInParent）、主源码 ui.player.rotation.playerRotationTransition 与 test.testing.DebugVariantComposeUiRule
[OUTPUT]: 导出 PlayerRotationTransitionTest（首次布局尺寸与单次回调、翻转首帧旧尺寸并弹性过渡到新尺寸与居中、过渡结束单次回调与收敛时长、过渡开始回调仅随动画翻转触发、enabled=false 立即到位、非翻转尺寸变化不动画、过渡中关闭立即到位，7 个用例）
[POS]: ui/player/rotation 的 Robolectric + Compose 行为测试。经主时钟逐帧断言子内容布局尺寸与父容器内偏移，验证旋转连续过渡基础件。经 RuleChain 以 DebugVariantComposeUiRule 在 release 变体跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player.rotation

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class PlayerRotationTransitionTest {
    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private val containerSize = mutableStateOf(IntSize(200, 320))
    private val transitionEnabled = mutableStateOf(true)
    private var startedCount = 0
    private var finishedCount = 0
    private var childSize = IntSize.Zero
    private var childPosition = IntOffset.Zero
    private var containerPosition = IntOffset.Zero

    private fun setTransitionContent() {
        composeRule.setContent {
            val size = containerSize.value
            val enabled = transitionEnabled.value
            val density = LocalDensity.current
            Box(
                modifier = Modifier
                    .requiredSize(
                        width = with(density) { size.width.toDp() },
                        height = with(density) { size.height.toDp() },
                    )
                    .onGloballyPositioned { coordinates ->
                        val position = coordinates.positionInRoot()
                        containerPosition = IntOffset(position.x.toInt(), position.y.toInt())
                    },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .playerRotationTransition(
                            enabled = enabled,
                            onTransitionStarted = { startedCount++ },
                            onTransitionFinished = { finishedCount++ },
                        ),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .onGloballyPositioned { coordinates ->
                                childSize = coordinates.size
                                val position = coordinates.positionInRoot()
                                childPosition = IntOffset(position.x.toInt(), position.y.toInt())
                            },
                    )
                }
            }
        }
    }

    private fun applyContainerSize(size: IntSize) {
        containerSize.value = size
        Snapshot.sendApplyNotifications()
    }

    private fun assertCentered(container: IntSize) {
        val childOffset = IntOffset(
            x = childPosition.x - containerPosition.x,
            y = childPosition.y - containerPosition.y,
        )
        assertEquals(
            "过渡期间子内容必须水平居中",
            (container.width - childSize.width) / 2,
            childOffset.x,
        )
        assertEquals(
            "过渡期间子内容必须垂直居中",
            (container.height - childSize.height) / 2,
            childOffset.y,
        )
    }

    @Test
    fun firstLayout_fillsContainer_and_notifiesOnce() {
        setTransitionContent()
        composeRule.waitForIdle()

        assertEquals(IntSize(200, 320), childSize)
        assertEquals(containerPosition, childPosition)
        assertEquals("首次布局必须回调一次", 1, finishedCount)
    }

    @Test
    fun flipWithEnabled_laysOutOldSizeFirst_thenConvergesToNewSize() {
        setTransitionContent()
        composeRule.waitForIdle()
        assertEquals(1, finishedCount)

        composeRule.mainClock.autoAdvance = false
        try {
            val landscape = IntSize(320, 200)
            applyContainerSize(landscape)
            composeRule.mainClock.advanceTimeByFrame()
            assertEquals("翻转首帧必须仍按旧尺寸布局", IntSize(200, 320), childSize)
            assertEquals("过渡未结束时不得额外回调", 1, finishedCount)
            assertCentered(landscape)

            composeRule.mainClock.advanceTimeBy(120L)
            val midSize = childSize
            assertTrue("过渡中宽度应严格介于旧新尺寸之间：$midSize", midSize.width in 201..319)
            assertTrue("过渡中高度应严格介于旧新尺寸之间：$midSize", midSize.height in 201..319)
            assertNotEquals("过渡中不得一步跳到新尺寸", landscape, midSize)
            assertTrue("过渡中不得放大超过新旧尺寸范围：$midSize", midSize.width <= 320 && midSize.height <= 320)
            assertCentered(landscape)
            assertEquals("过渡中不得提前回调", 1, finishedCount)

            var elapsedMs = 120L
            while (finishedCount == 1 && elapsedMs < 2_000L) {
                val before = composeRule.mainClock.currentTime
                composeRule.mainClock.advanceTimeByFrame()
                elapsedMs += composeRule.mainClock.currentTime - before
            }
            assertEquals("过渡结束必须回调一次", 2, finishedCount)
            assertEquals("过渡结束必须精确落定新尺寸", landscape, childSize)
            assertCentered(landscape)
            assertTrue("弹簧收敛时长应在 400–600ms 区间：${elapsedMs}ms", elapsedMs in 400L..600L)

            composeRule.mainClock.advanceTimeBy(200L)
            assertEquals("落定后不得重复回调", 2, finishedCount)
            assertEquals(landscape, childSize)
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun onTransitionStarted_onlyNotifiesWhenAnimatedFlipBegins() {
        setTransitionContent()
        composeRule.waitForIdle()
        assertEquals("首次布局不得回调过渡开始", 0, startedCount)

        composeRule.mainClock.autoAdvance = false
        try {
            val landscape = IntSize(320, 200)
            applyContainerSize(landscape)
            composeRule.mainClock.advanceTimeByFrame()
            assertEquals("翻转开始必须回调一次过渡开始", 1, startedCount)
            composeRule.mainClock.advanceTimeBy(120L)
            assertEquals("过渡进行中不得重复回调开始", 1, startedCount)
            var elapsedMs = 120L
            while (finishedCount == 1 && elapsedMs < 2_000L) {
                val before = composeRule.mainClock.currentTime
                composeRule.mainClock.advanceTimeByFrame()
                elapsedMs += composeRule.mainClock.currentTime - before
            }
            assertEquals("过渡结束不得改变开始回调次数", 1, startedCount)
        } finally {
            composeRule.mainClock.autoAdvance = true
        }

        transitionEnabled.value = false
        Snapshot.sendApplyNotifications()
        applyContainerSize(IntSize(200, 320))
        composeRule.waitForIdle()
        assertEquals("enabled=false 翻转立即到位不得回调过渡开始", 1, startedCount)
        assertEquals("enabled=false 翻转立即到位必须落定回调", 3, finishedCount)
    }

    @Test
    fun flipWithDisabled_snapsImmediately_andNotifiesOnce() {
        transitionEnabled.value = false
        setTransitionContent()
        composeRule.waitForIdle()
        assertEquals(1, finishedCount)

        composeRule.mainClock.autoAdvance = false
        try {
            val landscape = IntSize(320, 200)
            applyContainerSize(landscape)
            composeRule.mainClock.advanceTimeByFrame()
            assertEquals("enabled=false 必须立即到新尺寸", landscape, childSize)
            assertEquals("立即到位必须回调一次", 2, finishedCount)
            assertCentered(landscape)

            composeRule.mainClock.advanceTimeBy(200L)
            assertEquals(landscape, childSize)
            assertEquals("立即到位后不得继续过渡或回调", 2, finishedCount)
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun nonFlipSizeChange_doesNotAnimate_andNotifiesOnce() {
        setTransitionContent()
        composeRule.waitForIdle()
        assertEquals(1, finishedCount)

        composeRule.mainClock.autoAdvance = false
        try {
            val tallerPortrait = IntSize(260, 400)
            applyContainerSize(tallerPortrait)
            composeRule.mainClock.advanceTimeByFrame()
            assertEquals("非翻转尺寸变化不得动画", tallerPortrait, childSize)
            assertEquals("非翻转尺寸变化必须回调一次", 2, finishedCount)
            assertCentered(tallerPortrait)

            composeRule.mainClock.advanceTimeBy(200L)
            assertEquals(tallerPortrait, childSize)
            assertEquals(2, finishedCount)
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun disablingMidTransition_snapsImmediately_andNotifiesOnce() {
        setTransitionContent()
        composeRule.waitForIdle()

        composeRule.mainClock.autoAdvance = false
        try {
            val landscape = IntSize(320, 200)
            applyContainerSize(landscape)
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.mainClock.advanceTimeBy(100L)
            assertNotEquals("过渡中应偏离目标尺寸", landscape, childSize)
            assertEquals(1, finishedCount)

            transitionEnabled.value = false
            Snapshot.sendApplyNotifications()
            composeRule.mainClock.advanceTimeByFrame()
            assertEquals("关闭 enabled 必须立即到目标尺寸", landscape, childSize)
            assertEquals("关闭 enabled 落定必须回调一次", 2, finishedCount)
            assertCentered(landscape)

            composeRule.mainClock.advanceTimeBy(200L)
            assertEquals(landscape, childSize)
            assertEquals(2, finishedCount)
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun flipBackDuringTransition_remainsContinuousAndNotifiesOnce() {
        setTransitionContent()
        composeRule.waitForIdle()

        composeRule.mainClock.autoAdvance = false
        try {
            val landscape = IntSize(320, 200)
            applyContainerSize(landscape)
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.mainClock.advanceTimeBy(100L)
            val midSize = childSize
            assertEquals(1, finishedCount)

            applyContainerSize(IntSize(200, 320))
            composeRule.mainClock.advanceTimeByFrame()
            assertTrue(
                "反向翻转首帧不得跳到任一目标尺寸：$childSize",
                childSize != landscape && childSize != IntSize(200, 320),
            )
            assertTrue(
                "反向翻转首帧应承接当前过渡尺寸：$midSize → $childSize",
                childSize.width >= midSize.width && childSize.height <= midSize.height,
            )
            assertCentered(IntSize(200, 320))
            assertEquals("反向翻转中断旧过渡不得回调", 1, finishedCount)

            var elapsedMs = 0L
            while (finishedCount == 1 && elapsedMs < 2_000L) {
                composeRule.mainClock.advanceTimeByFrame()
                elapsedMs += 16L
            }
            assertEquals(IntSize(200, 320), childSize)
            assertEquals("最终落定仅回调一次", 2, finishedCount)
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
    }
}
