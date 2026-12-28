/*
[INPUT]: 依赖 JUnit 4、Robolectric（RobolectricTestRunner、Config、GraphicsMode）、Compose UI Test（createComposeRule、onNodeWithTag/onNodeWithText/onNodeWithContentDescription、performScrollToIndex、performTouchInput、swipe/down/moveBy/up、waitUntil）、Compose foundation Box/fillMaxSize、Compose runtime CompositionLocalProvider/remember/mutableStateOf、Compose ui.geometry.Offset、unit.dp、OneFrameTheme、AppAppearance/AppThemeMode/AppAccentId、ui.components（AppHapticsController、HapticTier、LocalAppHaptics）、testing.DebugVariantComposeUiRule、data.MediaItemEntity、domain（MediaType、RepeatMode）与主源码 ui.player（QueueSheetContent、QUEUE_SHEET_CONTENT_TEST_TAG、QUEUE_SHEET_DRAG_HANDLE_TEST_TAG）与 R.string.player_queue_drag_named_format
[OUTPUT]: 导出 QueueSheetInteractionTest（队列列表滚动后下拉不关闭面板、列表位于顶部时下拉关闭面板、右上角关闭图标点击回调关闭、拖动排序触发拿起/越过/落下三档触觉、默认不显示恢复自动排序入口、手动排序时点击恢复自动排序触发回调、空队列「去媒体库」主操作按钮回调、队列宿主弹层渲染且关闭图标回调，8 个用例）
[POS]: test/ui/player 队列面板 Robolectric + Compose UI 真实触摸行为测试。经真实滑动手势验证滚动冲突修复与关闭入口，经长按拖动注入验证拖动排序的语义分档触觉序列。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.RepeatMode
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.components.AppHapticsController
import com.liyifan.oneframe.ui.components.HapticTier
import com.liyifan.oneframe.ui.components.LocalAppHaptics
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi", application = Application::class)
class QueueSheetInteractionTest {
    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private var dismissed = 0
    private val hapticTiers = mutableListOf<HapticTier>()
    private val hapticRecorder = AppHapticsController { hapticTiers += it }

    private fun queueItem(id: Long, title: String): MediaItemEntity = MediaItemEntity(
        id = id,
        folderId = 1L,
        uri = "file:///test/$id.mp3",
        title = title,
        fileName = "$title.mp3",
        mediaType = MediaType.AUDIO,
        durationMs = 60_000L,
        sizeBytes = 1024L,
        relativePath = "$title.mp3",
        parentPath = "",
        addedAt = 0L,
    )

    private data class QueueContentCallbacks(
        val onResetQueueOrder: () -> Unit = {},
        val onGoToLibrary: () -> Unit = {},
        val onClearQueue: () -> Unit = {},
    )

    private fun setQueueContent(
        itemCount: Int,
        currentMediaId: Long = 1L,
        canResetQueueOrder: Boolean = false,
        callbacks: QueueContentCallbacks = QueueContentCallbacks(),
    ) {
        val items = (1..itemCount).map { index -> queueItem(index.toLong(), "第 $index 集") }
        composeRule.setContent {
            OneFrameTheme(
                appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER),
            ) {
                CompositionLocalProvider(LocalAppHaptics provides hapticRecorder) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        QueueSheetContent(
                            items = items,
                            currentMediaId = currentMediaId,
                            repeatMode = RepeatMode.OFF,
                            onRepeatModeChange = {},
                            onSelectIndex = {},
                            canResetQueueOrder = canResetQueueOrder,
                            onResetQueueOrder = callbacks.onResetQueueOrder,
                            onClose = { dismissed += 1 },
                            onGoToLibrary = callbacks.onGoToLibrary,
                            onClearQueue = callbacks.onClearQueue,
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun pull_down_after_list_scrolled_does_not_dismiss() {
        setQueueContent(itemCount = 30)
        composeRule.onNode(hasScrollAction()).performScrollToIndex(13)
        composeRule.waitForIdle()
        val swipeDownPx = with(composeRule.density) { 480.dp.toPx() }
        composeRule.onNodeWithTag(QUEUE_SHEET_CONTENT_TEST_TAG).performTouchInput {
            val startX = center.x
            val startY = 220.dp.toPx()
            swipe(
                start = Offset(startX, startY),
                end = Offset(startX, startY + swipeDownPx),
                durationMillis = 200,
            )
        }
        composeRule.waitForIdle()
        assertEquals("列表已滚动时下拉不得关闭队列面板", 0, dismissed)
        composeRule.onNodeWithText("播放队列").assertExists()
    }

    @Test
    fun pull_down_at_list_top_dismisses() {
        setQueueContent(itemCount = 30)
        val swipeDownPx = with(composeRule.density) { 240.dp.toPx() }
        composeRule.onNodeWithTag(QUEUE_SHEET_CONTENT_TEST_TAG).performTouchInput {
            swipe(
                start = center,
                end = center + Offset(0f, swipeDownPx),
                durationMillis = 200,
            )
        }
        composeRule.waitUntil(timeoutMillis = 5_000L) { dismissed == 1 }
        assertEquals("列表在顶部时下拉越过阻尼阈值应关闭队列面板", 1, dismissed)
    }

    @Test
    fun close_icon_click_invokes_close_callback() {
        setQueueContent(itemCount = 3)
        val closeLabel = ApplicationProvider.getApplicationContext<Application>()
            .getString(R.string.components_dismiss)
        composeRule.onNodeWithContentDescription(closeLabel).performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) { dismissed == 1 }
        assertEquals("右上角关闭图标触发关闭回调", 1, dismissed)
    }

    @Test
    fun drag_reorder_emits_pickup_cross_and_drop_haptics() {
        setQueueContent(itemCount = 3)
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dragLabel = context.getString(R.string.player_queue_drag_named_format, "第 1 集")
        val dragPx = with(composeRule.density) { 80.dp.toPx() }
        composeRule.mainClock.autoAdvance = false
        try {
            val handle = composeRule.onNodeWithContentDescription(dragLabel)
            handle.performTouchInput { down(center) }
            composeRule.mainClock.advanceTimeBy(700)
            handle.performTouchInput { moveBy(Offset(0f, dragPx)) }
            composeRule.mainClock.advanceTimeByFrame()
            handle.performTouchInput { moveBy(Offset(0f, dragPx)) }
            composeRule.mainClock.advanceTimeByFrame()
            handle.performTouchInput { up() }
            composeRule.mainClock.advanceTimeByFrame()
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()
        assertEquals("拿起触觉应是第一档", HapticTier.PRIMARY, hapticTiers.firstOrNull())
        assertEquals("落下触觉应是最后一档", HapticTier.SELECT, hapticTiers.lastOrNull())
        assertTrue("越过条目边界应触发轻刻度触觉", hapticTiers.contains(HapticTier.TAP))
        assertEquals("拿起只触发一次", 1, hapticTiers.count { it == HapticTier.PRIMARY })
        assertEquals("落下只触发一次", 1, hapticTiers.count { it == HapticTier.SELECT })
    }

    @Test
    fun empty_queue_go_to_library_action_invokes_callback() {
        var goToLibraryCount = 0
        setQueueContent(itemCount = 0, callbacks = QueueContentCallbacks(onGoToLibrary = { goToLibraryCount += 1 }))
        val label = ApplicationProvider.getApplicationContext<Application>()
            .getString(R.string.player_queue_empty_go_library)
        composeRule.onNodeWithText(label).assertExists().performClick()
        composeRule.waitForIdle()
        assertEquals("空队列点击去媒体库触发回调一次", 1, goToLibraryCount)
    }

    @Test
    fun restore_auto_order_action_is_hidden_by_default() {
        setQueueContent(itemCount = 3)
        val label = ApplicationProvider.getApplicationContext<Application>()
            .getString(R.string.player_queue_restore_auto_order)
        composeRule.onNodeWithText(label).assertDoesNotExist()
    }

    @Test
    fun restore_auto_order_action_invokes_callback_when_manual() {
        var resetCount = 0
        setQueueContent(
            itemCount = 3,
            canResetQueueOrder = true,
            callbacks = QueueContentCallbacks(onResetQueueOrder = { resetCount += 1 }),
        )
        val label = ApplicationProvider.getApplicationContext<Application>()
            .getString(R.string.player_queue_restore_auto_order)
        composeRule.onNodeWithText(label).assertExists().performClick()
        composeRule.waitForIdle()
        assertEquals("点击恢复自动排序调用重置回调", 1, resetCount)
    }

    @Test
    fun clear_queue_action_confirms_before_invoking_callback() {
        var clearCount = 0
        setQueueContent(itemCount = 4, callbacks = QueueContentCallbacks(onClearQueue = { clearCount += 1 }))
        val context = ApplicationProvider.getApplicationContext<Application>()
        val triggerLabel = context.getString(R.string.player_queue_clear_action)
        composeRule.onNodeWithText(triggerLabel).assertExists().performClick()
        composeRule.waitForIdle()
        assertEquals("点击清空队列先弹出确认弹层，不立即清空", 0, clearCount)
        val confirmLabel = context.getString(R.string.player_queue_clear_confirm_action)
        composeRule.onNodeWithText(confirmLabel).assertExists().performClick()
        composeRule.waitForIdle()
        assertEquals("确认清空后调用清空回调一次", 1, clearCount)
    }

    @Test
    fun clear_queue_action_is_hidden_for_single_item_queue() {
        setQueueContent(itemCount = 1)
        val triggerLabel = ApplicationProvider.getApplicationContext<Application>()
            .getString(R.string.player_queue_clear_action)
        composeRule.onNodeWithText(triggerLabel).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w800dp-h400dp-land-xhdpi")
    fun landscape_compact_top_hides_mode_summary_row() {
        setQueueContent(itemCount = 4)
        val context = ApplicationProvider.getApplicationContext<Application>()
        composeRule.onNodeWithText(context.getString(R.string.player_queue_section_list)).assertExists()
        composeRule.onNodeWithText(context.getString(R.string.player_queue_section_mode)).assertDoesNotExist()
        composeRule.onNodeWithText(context.getString(R.string.player_repeat_all)).assertExists()
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun host_renders_queue_sheet_and_close_icon_dismisses() {
        var hostDismissed = 0
        val items = listOf(queueItem(1L, "第 1 集"), queueItem(2L, "第 2 集"))
        composeRule.setContent {
            OneFrameTheme(
                appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER),
            ) {
                val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                PlayerQueueSheetHost(
                    visible = true,
                    sheetState = sheetState,
                    queueItems = { items },
                    currentMediaId = 1L,
                    repeatMode = { RepeatMode.OFF },
                    shuffleEnabled = { false },
                    canUndoRemove = { false },
                    undoRemoveTitle = { null },
                    onRepeatModeChange = {},
                    onShuffleToggle = {},
                    onQueueDismiss = { hostDismissed += 1 },
                    onSelectQueueIndex = {},
                    onRemoveQueueIndex = {},
                    onUndoRemove = {},
                )
            }
        }
        composeRule.waitForIdle()
        val closeLabel = ApplicationProvider.getApplicationContext<Application>()
            .getString(R.string.components_dismiss)
        composeRule.onNode(isDialog()).assertExists()
        composeRule.onNodeWithContentDescription(closeLabel).performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) { hostDismissed == 1 }
        assertEquals("队列宿主弹层的关闭图标触发 onQueueDismiss", 1, hostDismissed)
    }
}
