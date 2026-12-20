/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode、ApplicationProvider）、Compose UI Test（createComposeRule、onNodeWithText、onNodeWithTag、onNodeWithContentDescription、assertExists、assertDoesNotExist、assertIsFocused、performClick、performTouchInput、swipe）、Compose foundation（clickable、focusable、focusRequester、layout.Box/fillMaxSize/padding/size、platform.testTag）、Compose geometry.Offset、FocusRequester、Compose runtime、OneFrameTheme、AppAppearance、AppThemeMode、AppAccentId、R 字符串资源与主源码 ui.notice（AppNotice、AppNoticeAction、AppNoticeHost、DefaultAppNoticeController、UndoOfferSource、UndoOfferUi）、testing.DebugVariantComposeUiRule 与 JUnit RuleChain
[OUTPUT]: 导出 AppNoticeHostTest（显示文案、关闭按钮关闭、上滑关闭、左滑关闭、右滑关闭、提示不阻塞下层按钮、提示不抢焦点、动作回调触发一次、启动恢复撤销提示并执行撤销、启动恢复多条待撤销并受队列上限约束、待恢复与活动流按 id 去重、生命周期 ON_START/ON_STOP 上报宿主挂载计数、已投撤销 id 经 rememberSaveable 跨状态恢复保留且新 offer 仍投递、跨进程标识变化时旧待撤销 id 重新投递、对话框窗口内显示提示且不阻塞下层并可关闭、底部弹层窗口内显示提示并可上滑关闭，16 个用例）
[POS]: ui/notice 的 Robolectric + Compose 宿主行为测试。验证 AppNoticeHost 经真实 DefaultAppNoticeController 渲染当前提示、关闭按钮与三向滑动交互、不阻塞下层点击且不抢焦点、动作触发与多条撤销来源接入去重、STARTED/STOPPED 生命周期驱动挂载上报、旋转状态恢复后不重复投递已消费撤销提示、跨进程恢复时丢弃旧已投集合重新投递。经 RuleChain 以 DebugVariantComposeUiRule 在 release 变体跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.notice

import android.app.Application
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.components.AppAlertDialog
import com.liyifan.oneframe.ui.components.AppBottomSheet
import com.liyifan.oneframe.ui.components.AppButton
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class AppNoticeHostTest {
    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private lateinit var scope: CoroutineScope
    private lateinit var controller: DefaultAppNoticeController

    @Before
    fun setUp() {
        scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher())
        controller = DefaultAppNoticeController(scope)
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun setHostContent(undoOfferSource: UndoOfferSource = UndoOfferSource.None) {
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER), fontScale = 1f) {
                AppNoticeHost(
                    controller = controller,
                    undoOfferSource = undoOfferSource,
                )
            }
        }
    }

    @Test
    fun notice_text_is_displayed() {
        setHostContent()
        composeRule.runOnIdle {
            controller.post(AppNotice.plain(id = "plain", text = "已加入播放队列"))
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("已加入播放队列").assertExists()
    }

    @Test
    fun close_button_dismisses_current_notice() {
        setHostContent()
        composeRule.runOnIdle {
            controller.post(AppNotice.plain(id = "close", text = "提示关闭测试"))
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription(context.getString(R.string.components_dismiss)).performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) { controller.current.value == null }
        composeRule.waitForIdle()

        assertNull(controller.current.value)
        composeRule.onNodeWithText("提示关闭测试").assertDoesNotExist()
    }

    @Test
    fun swipe_up_dismisses_current_notice() {
        setHostContent()
        composeRule.runOnIdle {
            controller.post(AppNotice.plain(id = "swipe", text = "上滑关闭测试"))
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("上滑关闭测试").performTouchInput {
            val distance = AppComponentTokens.TouchTarget.toPx() * 2f
            swipe(
                start = center,
                end = center + Offset(x = 0f, y = -distance),
                durationMillis = 200,
            )
        }
        composeRule.waitUntil(timeoutMillis = 5_000L) { controller.current.value == null }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("上滑关闭测试").assertDoesNotExist()
    }

    @Test
    fun swipe_left_dismisses_current_notice() {
        setHostContent()
        composeRule.runOnIdle {
            controller.post(AppNotice.plain(id = "swipe-left", text = "左滑关闭测试"))
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("左滑关闭测试").performTouchInput {
            val distance = AppComponentTokens.TouchTarget.toPx() * 2f
            swipe(
                start = center,
                end = center + Offset(x = -distance, y = 0f),
                durationMillis = 200,
            )
        }
        composeRule.waitUntil(timeoutMillis = 5_000L) { controller.current.value == null }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("左滑关闭测试").assertDoesNotExist()
    }

    @Test
    fun swipe_right_dismisses_current_notice() {
        setHostContent()
        composeRule.runOnIdle {
            controller.post(AppNotice.plain(id = "swipe-right", text = "右滑关闭测试"))
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("右滑关闭测试").performTouchInput {
            val distance = AppComponentTokens.TouchTarget.toPx() * 2f
            swipe(
                start = center,
                end = center + Offset(x = distance, y = 0f),
                durationMillis = 200,
            )
        }
        composeRule.waitUntil(timeoutMillis = 5_000L) { controller.current.value == null }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("右滑关闭测试").assertDoesNotExist()
    }

    @Test
    fun notice_does_not_block_touch_on_underlying_content() {
        var clicks = 0
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER), fontScale = 1f) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 24.dp)
                            .size(width = 160.dp, height = 48.dp)
                            .testTag(UNDERLYING_BUTTON_TAG)
                            .clickable { clicks += 1 },
                    )
                    AppNoticeHost(controller = controller)
                }
            }
        }
        composeRule.runOnIdle {
            controller.post(AppNotice.plain(id = "non-blocking", text = "不阻塞下层点击"))
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("不阻塞下层点击").assertExists()
        composeRule.onNodeWithTag(UNDERLYING_BUTTON_TAG).performClick()
        composeRule.waitForIdle()

        assertEquals("提示显示时下层按钮仍应可点击", 1, clicks)
    }

    @Test
    fun notice_does_not_steal_focus() {
        val requester = FocusRequester()
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER), fontScale = 1f) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .size(100.dp)
                            .testTag(FOCUS_TARGET_TAG)
                            .focusRequester(requester)
                            .focusable(),
                    )
                    AppNoticeHost(controller = controller)
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle { requester.requestFocus() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(FOCUS_TARGET_TAG).assertIsFocused()

        composeRule.runOnIdle {
            controller.post(AppNotice.plain(id = "no-focus", text = "不抢焦点测试"))
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("不抢焦点测试").assertExists()
        composeRule.onNodeWithTag(FOCUS_TARGET_TAG).assertIsFocused()
    }

    @Test
    fun action_click_invokes_callback_once_and_dismisses() {
        var actionCount = 0
        setHostContent()
        composeRule.runOnIdle {
            controller.post(
                AppNotice.plain(
                    id = "action",
                    text = "已移除 1 项",
                    action = AppNoticeAction(label = "撤销") { actionCount += 1 },
                ),
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("撤销").performClick()
        composeRule.waitForIdle()

        assertEquals(1, actionCount)
        assertNull(controller.current.value)
    }

    @Test
    fun pending_recovery_offer_posts_undo_notice_and_undoes_by_id() {
        val source = FakeUndoOfferSource(pending = UndoOfferUi(id = 42L, summary = "已删除「测试音频」"))
        setHostContent(undoOfferSource = source)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("已删除「测试音频」").assertExists()
        composeRule.onNodeWithText(context.getString(R.string.history_undo)).performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) { source.undoneIds.isNotEmpty() }

        assertEquals(listOf(42L), source.undoneIds)
    }

    @Test
    fun pending_recoveries_post_up_to_queue_limit_in_order() {
        val source = FakeUndoOfferSource(
            recoveries = listOf(
                UndoOfferUi(id = 4L, summary = "已删除「丁」"),
                UndoOfferUi(id = 3L, summary = "已删除「丙」"),
                UndoOfferUi(id = 2L, summary = "已删除「乙」"),
                UndoOfferUi(id = 1L, summary = "已删除「甲」"),
            ),
        )
        setHostContent(undoOfferSource = source)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("已删除「丁」").assertExists()
        val undoLabel = context.getString(R.string.notice_undo_action)
        listOf(
            "已删除「丙」" to listOf(4L),
            "已删除「乙」" to listOf(4L, 3L),
        ).forEach { (nextText, expectedIds) ->
            composeRule.onNodeWithText(undoLabel).performClick()
            composeRule.waitUntil(timeoutMillis = 5_000L) { source.undoneIds == expectedIds }
            composeRule.waitForIdle()
            composeRule.onNodeWithText(nextText).assertExists()
        }
        composeRule.onNodeWithText(undoLabel).performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) { source.undoneIds == listOf(4L, 3L, 2L) }
        composeRule.waitForIdle()

        assertNull(controller.current.value)
        composeRule.onNodeWithText("已删除「甲」").assertDoesNotExist()
    }

    @Test
    fun pending_and_offers_are_deduplicated_by_offer_id() {
        val source = FakeUndoOfferSource(
            recoveries = listOf(
                UndoOfferUi(id = 5L, summary = "已删除「戊」"),
                UndoOfferUi(id = 6L, summary = "已删除「己」"),
            ),
            offers = flowOf(
                UndoOfferUi(id = 5L, summary = "重复的戊"),
                UndoOfferUi(id = 7L, summary = "已删除「庚」"),
            ),
        )
        setHostContent(undoOfferSource = source)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("已删除「戊」").assertExists()
        composeRule.onNodeWithText(context.getString(R.string.notice_undo_action)).performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) { source.undoneIds == listOf(5L) }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("已删除「己」").assertExists()
        composeRule.onNodeWithText(context.getString(R.string.notice_undo_action)).performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) { source.undoneIds == listOf(5L, 6L) }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("已删除「庚」").assertExists()
        composeRule.onNodeWithText("重复的戊").assertDoesNotExist()
        composeRule.onNodeWithText(context.getString(R.string.notice_undo_action)).performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) { source.undoneIds == listOf(5L, 6L, 7L) }
        composeRule.waitForIdle()

        assertNull(controller.current.value)
    }

    @Test
    fun lifecycle_start_stop_transitions_report_host_mount_count() {
        val recordingController = RecordingNoticeController()
        val owner = TestLifecycleOwner().apply {
            registry.currentState = Lifecycle.State.CREATED
        }
        composeRule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER), fontScale = 1f) {
                    AppNoticeHost(controller = recordingController)
                }
            }
        }
        composeRule.waitForIdle()
        assertEquals("组合存在但未 STARTED 时不计时", 0, recordingController.activeHosts)

        composeRule.runOnIdle { owner.registry.currentState = Lifecycle.State.STARTED }
        composeRule.waitForIdle()
        assertEquals(1, recordingController.activeHosts)

        composeRule.runOnIdle { owner.registry.currentState = Lifecycle.State.CREATED }
        composeRule.waitForIdle()
        assertEquals("退后台 ON_STOP 必须卸载计数", 0, recordingController.activeHosts)

        composeRule.runOnIdle { owner.registry.currentState = Lifecycle.State.STARTED }
        composeRule.waitForIdle()
        assertEquals(1, recordingController.activeHosts)
        assertEquals(2, recordingController.mountEvents)
        assertEquals(1, recordingController.unmountEvents)
    }

    @Test
    fun posted_offer_ids_survive_state_restoration() {
        val restorationTester = StateRestorationTester(composeRule)
        val source = FakeUndoOfferSource(
            pending = UndoOfferUi(id = 42L, summary = "已删除「旋转测试」"),
        )
        restorationTester.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER), fontScale = 1f) {
                AppNoticeHost(controller = controller, undoOfferSource = source)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("已删除「旋转测试」").assertExists()
        composeRule.onNodeWithText(context.getString(R.string.notice_undo_action)).performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) { source.undoneIds == listOf(42L) }
        composeRule.waitForIdle()
        assertNull(controller.current.value)
        source.recoveryOffers += UndoOfferUi(id = 43L, summary = "已删除「新恢复」")

        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()

        assertEquals("恢复后新 offer 仍应投递", "undo-offer-43", controller.current.value?.id)
        composeRule.onNodeWithText("已删除「新恢复」").assertExists()
        composeRule.onNodeWithText("已删除「旋转测试」").assertDoesNotExist()
    }

    @Test
    fun posted_offer_ids_are_redelivered_when_process_session_changes() {
        val previousOverride = AppNoticeBus.processSessionIdOverrideForTest
        try {
            AppNoticeBus.processSessionIdOverrideForTest = "process-a"
            val restorationTester = StateRestorationTester(composeRule)
            val source = FakeUndoOfferSource(
                pending = UndoOfferUi(id = 42L, summary = "已删除「跨进程」"),
            )
            restorationTester.setContent {
                OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER), fontScale = 1f) {
                    AppNoticeHost(controller = controller, undoOfferSource = source)
                }
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithText("已删除「跨进程」").assertExists()
            composeRule.onNodeWithText(context.getString(R.string.notice_undo_action)).performClick()
            composeRule.waitUntil(timeoutMillis = 5_000L) { source.undoneIds == listOf(42L) }
            composeRule.waitForIdle()
            assertNull(controller.current.value)

            AppNoticeBus.processSessionIdOverrideForTest = "process-b"
            restorationTester.emulateSavedInstanceStateRestore()
            composeRule.waitForIdle()

            assertNotNull("跨进程恢复后旧待撤销提示必须重新投递", controller.current.value)
            assertEquals("undo-offer-42", controller.current.value?.id)
            composeRule.onNodeWithText("已删除「跨进程」").assertExists()
        } finally {
            AppNoticeBus.processSessionIdOverrideForTest = previousOverride
        }
    }

    @Test
    fun alert_dialog_window_shows_notice_without_blocking_and_close_button_dismisses() {
        var confirmed = 0
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER), fontScale = 1f) {
                CompositionLocalProvider(LocalAppNoticeController provides controller) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AppAlertDialog(
                            onDismissRequest = {},
                            confirmButton = { AppButton(text = "确定", onClick = { confirmed += 1 }) },
                            title = { androidx.compose.material3.Text("确认") },
                            text = { androidx.compose.material3.Text("窗口内对话框") },
                        )
                    }
                }
            }
        }
        composeRule.runOnIdle {
            controller.post(AppNotice.plain(id = "dialog-notice", text = "对话框内提示可见"))
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("对话框内提示可见").assertExists()
        composeRule.onNodeWithText("确定").performClick()
        composeRule.waitForIdle()
        assertEquals("提示不得阻塞下层对话框按钮", 1, confirmed)

        composeRule.onNodeWithContentDescription(context.getString(R.string.components_dismiss)).performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) { controller.current.value == null }
        composeRule.waitForIdle()
        assertNull(controller.current.value)
        composeRule.onNodeWithText("对话框内提示可见").assertDoesNotExist()
    }

    @Test
    fun bottom_sheet_window_shows_notice_and_swipe_up_dismisses() {
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER), fontScale = 1f) {
                CompositionLocalProvider(LocalAppNoticeController provides controller) {
                    AppBottomSheet(onDismissRequest = {}) {
                        androidx.compose.material3.Text("弹层内容")
                    }
                }
            }
        }
        composeRule.runOnIdle {
            controller.post(AppNotice.plain(id = "sheet-notice", text = "弹层内提示可见"))
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("弹层内提示可见").assertExists()
        composeRule.onNodeWithText("弹层内提示可见").performTouchInput {
            val distance = AppComponentTokens.TouchTarget.toPx() * 2f
            swipe(
                start = center,
                end = center + Offset(x = 0f, y = -distance),
                durationMillis = 200,
            )
        }
        composeRule.waitUntil(timeoutMillis = 5_000L) { controller.current.value == null }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("弹层内提示可见").assertDoesNotExist()
    }

    private class RecordingNoticeController : AppNoticeController {
        override val current: StateFlow<AppNotice?> = MutableStateFlow(null)
        var activeHosts: Int = 0
            private set
        var mountEvents: Int = 0
            private set
        var unmountEvents: Int = 0
            private set

        override fun post(notice: AppNotice) = Unit

        override fun dismiss(id: String) = Unit

        override fun performAction(id: String) = Unit

        override fun onHostMounted() {
            activeHosts += 1
            mountEvents += 1
        }

        override fun onHostUnmounted() {
            if (activeHosts > 0) activeHosts -= 1
            unmountEvents += 1
        }
    }

    private class TestLifecycleOwner : LifecycleOwner {
        val registry: LifecycleRegistry = LifecycleRegistry.createUnsafe(this)
        override val lifecycle: Lifecycle
            get() = registry
    }

    private class FakeUndoOfferSource(
        private val pending: UndoOfferUi? = null,
        recoveries: List<UndoOfferUi> = listOfNotNull(pending),
        override val offers: Flow<UndoOffer> = emptyFlow(),
    ) : UndoOfferSource {
        val recoveryOffers: MutableList<UndoOfferUi> = recoveries.toMutableList()
        val undoneIds: MutableList<Long> = mutableListOf()

        override suspend fun pendingRecovery(): UndoOffer? = pending

        override suspend fun pendingRecoveries(limit: Int): List<UndoOffer> = recoveryOffers.take(limit)

        override suspend fun undo(id: Long) {
            undoneIds += id
        }
    }

    private companion object {
        const val UNDERLYING_BUTTON_TAG: String = "underlyingButton"
        const val FOCUS_TARGET_TAG: String = "focusTarget"
    }
}
