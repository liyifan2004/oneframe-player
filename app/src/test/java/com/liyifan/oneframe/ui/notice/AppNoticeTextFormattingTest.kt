/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、ApplicationProvider）、Compose UI Test（createComposeRule、onAllNodesWithText、onNodeWithText、assertExists）、Compose material3.Text、Compose runtime、R 资源、testing.DebugVariantComposeUiRule、ui.notice（AppNotice、AppNoticeTone、AppNoticeText、asString、resolveNoticePluralText、resolveNoticeResourceText）与 JUnit RuleChain
[OUTPUT]: 导出 AppNoticeTextFormattingTest（资源/复数文案 0–4 个格式化参数的组合解析与非组合解析、AppNotice.resource/plural 构造器与超限参数拒绝，3 个用例）
[POS]: test/ui/notice 的提示文案格式化单测。覆盖 AppNoticeText.asString 与 resolveNoticeResourceText/resolveNoticePluralText 的参数分派分支、资源/复数 AppNotice 工厂及超过 4 个参数时的明确异常，保证 AppNotice 唯一模型承接旧资源消息语义。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.notice

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class AppNoticeTextFormattingTest {
    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun composable_resource_and_plural_notices_resolve_up_to_four_format_args() {
        val resourceText = context.getString(R.string.home_delete_folder_success_format, "Show")
        val quantity = 2
        val pluralText = context.resources.getQuantityString(
            R.plurals.home_clear_recent_success_format,
            quantity,
            quantity,
        )
        val resourceArgs = listOf(
            listOf("Show"),
            listOf("Show", "extra"),
            listOf("Show", "extra", "more"),
            listOf("Show", "extra", "more", "last"),
        )
        val pluralArgs: List<List<Any>> = listOf(
            listOf(quantity),
            listOf(quantity, "extra"),
            listOf(quantity, "extra", "more"),
            listOf(quantity, "extra", "more", "last"),
        )
        composeRule.setContent {
            Column {
                resourceArgs.forEach { args ->
                    Text(AppNoticeText.Resource(R.string.home_delete_folder_success_format, args).asString())
                }
                pluralArgs.forEach { args ->
                    Text(
                        AppNoticeText.Quantity(
                            R.plurals.home_clear_recent_success_format,
                            quantity,
                            args,
                        ).asString(),
                    )
                }
                Text(AppNoticeText.Resource(R.string.tags_error_not_found).asString())
                Text(
                    AppNoticeText.Quantity(
                        R.plurals.home_clear_recent_success_format,
                        quantity,
                    ).asString(),
                )
            }
        }
        composeRule.waitForIdle()

        assertEquals(4, composeRule.onAllNodesWithText(resourceText).fetchSemanticsNodes().size)
        assertEquals(4, composeRule.onAllNodesWithText(pluralText).fetchSemanticsNodes().size)
        composeRule.onNodeWithText(context.getString(R.string.tags_error_not_found)).assertExists()
    }

    @Test
    fun non_composable_resource_resolution_dispatches_format_args() {
        val resId = R.string.home_delete_folder_success_format
        val formatted = context.getString(resId, "Show")
        assertEquals(context.getString(resId), resolveNoticeResourceText(context, resId))
        listOf(
            listOf("Show"),
            listOf("Show", "b"),
            listOf("Show", "b", "c"),
            listOf("Show", "b", "c", "d"),
        ).forEach { args ->
            assertEquals(formatted, resolveNoticeResourceText(context, resId, args))
        }
    }

    @Test
    fun non_composable_plural_resolution_and_notice_factories_guard_args() {
        val quantity = 2
        val pluralId = R.plurals.home_clear_recent_success_format
        val pluralText = context.resources.getQuantityString(pluralId, quantity, quantity)
        assertEquals(
            context.resources.getQuantityString(pluralId, quantity),
            resolveNoticePluralText(context, pluralId, quantity),
        )
        listOf(
            listOf<Any>(quantity),
            listOf(quantity, "b"),
            listOf(quantity, "b", "c"),
            listOf(quantity, "b", "c", "d"),
        ).forEach { args ->
            assertEquals(pluralText, resolveNoticePluralText(context, pluralId, quantity, args))
        }

        val resource = AppNotice.resource(
            id = "resource",
            resId = R.string.home_delete_folder_success_format,
            tone = AppNoticeTone.DANGER,
            args = listOf("Show"),
        )
        assertEquals("resource", resource.id)
        assertEquals(
            AppNoticeText.Resource(R.string.home_delete_folder_success_format, listOf("Show")),
            resource.text,
        )
        assertEquals(AppNoticeTone.DANGER, resource.tone)

        val plural = AppNotice.plural(id = "plural", resId = pluralId, quantity = quantity)
        assertEquals("plural", plural.id)
        assertEquals(AppNoticeText.Quantity(pluralId, quantity), plural.text)

        assertThrows(IllegalArgumentException::class.java) {
            resolveNoticeResourceText(
                context,
                R.string.home_delete_folder_success_format,
                listOf("a", "b", "c", "d", "e"),
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            resolveNoticePluralText(
                context,
                pluralId,
                quantity = 1,
                args = listOf(1, "b", "c", "d", "e"),
            )
        }
    }
}
