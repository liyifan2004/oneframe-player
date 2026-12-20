/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、ApplicationProvider）、Compose UI Test（createComposeRule、onNodeWithText、assertExists）、Compose material3.Text、Compose runtime、R 资源、testing.DebugVariantComposeUiRule、ui.notice（AppNotice、AppNoticeTone、AppNoticeText、asString、resolveNoticeResourceText）与 JUnit RuleChain
[OUTPUT]: 导出 AppNoticeTextFormattingTest（资源/复数文案 0–4 个格式化参数的组合解析与非组合解析、AppNotice.resource/plural 构造器与超限参数拒绝，3 个用例）
[POS]: test/ui/notice 的提示文案格式化单测。覆盖 AppNoticeText.asString 与 resolveNoticeResourceText 的参数分派分支、资源/复数 AppNotice 工厂及超过 4 个参数时的明确异常，保证 AppNotice 唯一模型承接旧资源消息语义。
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
        composeRule.setContent {
            Column {
                Text(AppNoticeText.Resource(R.string.home_delete_folder_success_format, listOf("Show")).asString())
                Text(
                    AppNoticeText.Resource(
                        R.string.home_delete_folder_success_format,
                        listOf("Show", "extra"),
                    ).asString(),
                )
                Text(
                    AppNoticeText.Resource(
                        R.string.home_delete_folder_success_format,
                        listOf("Show", "extra", "more"),
                    ).asString(),
                )
                Text(
                    AppNoticeText.Resource(
                        R.string.home_delete_folder_success_format,
                        listOf("Show", "extra", "more", "last"),
                    ).asString(),
                )
                Text(
                    AppNoticeText.Resource(R.string.tags_error_not_found).asString(),
                )
                Text(
                    AppNoticeText.Quantity(
                        R.plurals.home_clear_recent_success_format,
                        quantity,
                        listOf(quantity),
                    ).asString(),
                )
                Text(
                    AppNoticeText.Quantity(
                        R.plurals.home_clear_recent_success_format,
                        quantity,
                        listOf(quantity, "extra"),
                    ).asString(),
                )
                Text(
                    AppNoticeText.Quantity(
                        R.plurals.home_clear_recent_success_format,
                        quantity,
                        listOf(quantity, "extra", "more"),
                    ).asString(),
                )
                Text(
                    AppNoticeText.Quantity(
                        R.plurals.home_clear_recent_success_format,
                        quantity,
                        listOf(quantity, "extra", "more", "last"),
                    ).asString(),
                )
                Text(
                    AppNoticeText.Quantity(
                        R.plurals.home_clear_recent_success_format,
                        quantity,
                    ).asString(),
                )
            }
        }
        composeRule.waitForIdle()

        assertEquals(
            4,
            composeRule.onAllNodesWithText(resourceText).fetchSemanticsNodes().size,
        )
        assertEquals(
            4,
            composeRule.onAllNodesWithText(pluralText).fetchSemanticsNodes().size,
        )
        composeRule.onNodeWithText(context.getString(R.string.tags_error_not_found)).assertExists()
    }

    @Test
    fun non_composable_resource_resolution_dispatches_format_args_and_quantity() {
        val formattedResource = context.getString(R.string.home_delete_folder_success_format, "Show")
        assertEquals(
            context.getString(R.string.home_delete_folder_success_format),
            resolveNoticeResourceText(context, R.string.home_delete_folder_success_format),
        )
        assertEquals(
            formattedResource,
            resolveNoticeResourceText(
                context,
                R.string.home_delete_folder_success_format,
                args = listOf("Show"),
            ),
        )
        assertEquals(
            formattedResource,
            resolveNoticeResourceText(
                context,
                R.string.home_delete_folder_success_format,
                args = listOf("Show", "b"),
            ),
        )
        assertEquals(
            formattedResource,
            resolveNoticeResourceText(
                context,
                R.string.home_delete_folder_success_format,
                args = listOf("Show", "b", "c"),
            ),
        )
        assertEquals(
            formattedResource,
            resolveNoticeResourceText(
                context,
                R.string.home_delete_folder_success_format,
                args = listOf("Show", "b", "c", "d"),
            ),
        )
        val quantity = 2
        val pluralText = context.resources.getQuantityString(
            R.plurals.home_clear_recent_success_format,
            quantity,
            quantity,
        )
        assertEquals(
            context.resources.getQuantityString(R.plurals.home_clear_recent_success_format, quantity),
            resolveNoticeResourceText(
                context,
                R.plurals.home_clear_recent_success_format,
                quantity = quantity,
            ),
        )
        assertEquals(
            pluralText,
            resolveNoticeResourceText(
                context,
                R.plurals.home_clear_recent_success_format,
                args = listOf(quantity),
                quantity = quantity,
            ),
        )
        assertEquals(
            pluralText,
            resolveNoticeResourceText(
                context,
                R.plurals.home_clear_recent_success_format,
                args = listOf(quantity, "b"),
                quantity = quantity,
            ),
        )
        assertEquals(
            pluralText,
            resolveNoticeResourceText(
                context,
                R.plurals.home_clear_recent_success_format,
                args = listOf(quantity, "b", "c"),
                quantity = quantity,
            ),
        )
        assertEquals(
            pluralText,
            resolveNoticeResourceText(
                context,
                R.plurals.home_clear_recent_success_format,
                args = listOf(quantity, "b", "c", "d"),
                quantity = quantity,
            ),
        )
    }

    @Test
    fun resource_and_plural_notice_factories_and_too_many_args_guard() {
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

        val plural = AppNotice.plural(
            id = "plural",
            resId = R.plurals.home_clear_recent_success_format,
            quantity = 2,
        )
        assertEquals("plural", plural.id)
        assertEquals(
            AppNoticeText.Quantity(R.plurals.home_clear_recent_success_format, 2),
            plural.text,
        )

        assertThrows(IllegalArgumentException::class.java) {
            resolveNoticeResourceText(
                context,
                R.string.home_delete_folder_success_format,
                args = listOf("a", "b", "c", "d", "e"),
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            resolveNoticeResourceText(
                context,
                R.plurals.home_clear_recent_success_format,
                args = listOf(1, "b", "c", "d", "e"),
                quantity = 1,
            )
        }
    }
}
