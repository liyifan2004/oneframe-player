/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode、ApplicationProvider）、Compose UI Test（createComposeRule、onNodeWithText、onNodeWithContentDescription、performClick、performTouchInput、swipe）、Compose runtime、OneFrameTheme、AppThemeId、R 字符串资源与主源码 ui.notice（AppNotice、AppNoticeAction、AppNoticeHost、DefaultAppNoticeController、UndoOfferSource、UndoOfferUi）、testing.DebugVariantComposeUiRule 与 JUnit RuleChain
[OUTPUT]: 导出 AppNoticeHostTest（显示文案、关闭按钮关闭、上滑关闭、动作回调触发一次、启动恢复撤销提示并执行撤销，5 个用例）
[POS]: ui/notice 的 Robolectric + Compose 宿主行为测试。验证 AppNoticeHost 经真实 DefaultAppNoticeController 渲染当前提示、关闭与滑动交互、动作触发与撤销来源接入。经 RuleChain 以 DebugVariantComposeUiRule 在 release 变体跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.notice

import android.app.Application
import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppThemeId
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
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
            OneFrameTheme(
                themeId = AppThemeId.ZINC_LIGHT,
                followSystemTheme = false,
                fontScale = 1f,
            ) {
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

    private class FakeUndoOfferSource(
        private val pending: UndoOfferUi?,
    ) : UndoOfferSource {
        override val offers: Flow<UndoOffer> = emptyFlow()
        val undoneIds: MutableList<Long> = mutableListOf()

        override suspend fun pendingRecovery(): UndoOffer? = pending

        override suspend fun undo(id: Long) {
            undoneIds += id
        }
    }
}
