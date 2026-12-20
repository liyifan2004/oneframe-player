/*
[INPUT]: 依赖 Compose UI Test（createComposeRule、SemanticsMatcher、isHeading、assertHeightIsAtLeast、assertWidthIsAtLeast、assertHasClickAction、assertIsSelected、performClick）、InstrumentationRegistry 与 R.string.components_back、androidx.compose.ui.semantics（Role、SemanticsProperties、ProgressBarRangeInfo、LiveRegionMode、liveRegion、selectableGroup、semantics、getOrNull）、material3.Text、OneFrameTheme、ui.theme.AppIcons 与 ui.components 公共组件
[OUTPUT]: 导出 ComponentAccessibilityTest（主/次按钮角色与 48dp 高度、ChoiceChip 单选角色/选中态/48dp 宽高与 role=Button 变体、FilterToggleChip Switch 角色/48dp 宽高与切换、TagFilterChip Button 角色/48dp 宽高、AppTopBar 标题 heading 与 paneTitle/返回按钮 48dp、AppOutlinedTextField 错误语义、PlaybackProgressBar 进度语义、AppAlertDialog 标题与按钮可见、EmptyState 标题说明合并 polite liveRegion 且操作按钮独立、调用方额外设置 liveRegion 时仍只有单一含文本播报节点 12 个仪器测试）
[POS]: androidTest 的无障碍语义断言套件。直接挂载通用组件，锁定可访问角色、标题语义、最小触摸高度、错误关联、进度播报与空态单次播报，防止组件回归无形状可访问信息。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.a11y

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.ui.components.AppAlertDialog
import com.liyifan.oneframe.ui.components.AppOutlinedTextField
import com.liyifan.oneframe.ui.components.AppPrimaryButton
import com.liyifan.oneframe.ui.components.AppSecondaryButton
import com.liyifan.oneframe.ui.components.AppTextButton
import com.liyifan.oneframe.ui.components.AppTopBar
import com.liyifan.oneframe.ui.components.ChoiceChip
import com.liyifan.oneframe.ui.components.EmptyState
import com.liyifan.oneframe.ui.components.FilterToggleChip
import com.liyifan.oneframe.ui.components.PlaybackProgressBar
import com.liyifan.oneframe.ui.components.TagFilterChip
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ComponentAccessibilityTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun primary_and_secondary_buttons_expose_button_role_and_touch_height() {
        val clicks = mutableListOf<String>()
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)) {
                Row(modifier = Modifier.selectableGroup()) {
                    AppPrimaryButton(text = "导入文件夹", onClick = { clicks += "primary" })
                    AppSecondaryButton(text = "取消", onClick = { clicks += "secondary" }, destructive = true)
                }
            }
        }
        val buttons = composeRule.onAllNodes(
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button),
        )
        buttons.assertCountEquals(2)
        buttons[0].assertHasClickAction().assertHeightIsAtLeast(48.dp)
        buttons[1].assertHasClickAction().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("导入文件夹").assertIsDisplayed()
        composeRule.onNodeWithText("取消").assertIsDisplayed()
        buttons[0].performClick()
        composeRule.runOnIdle {
            assertEquals(listOf("primary"), clicks)
        }
    }

    @Test
    fun choice_chip_exposes_radio_role_selected_state_and_touch_height() {
        var selected by mutableStateOf(true)
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)) {
                Row(modifier = Modifier.selectableGroup()) {
                    ChoiceChip(
                        text = "全部",
                        selected = selected,
                        onClick = { selected = !selected },
                    )
                }
            }
        }
        composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup)).assertExists()
        val chip = composeRule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
        chip.assertIsDisplayed()
            .assertIsSelected()
            .assertHasClickAction()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
        chip.performClick()
        composeRule.runOnIdle {
            assertFalse("ChoiceChip 点击未切换选中态", selected)
        }
    }

    @Test
    fun choice_chip_supports_button_role_and_minimum_touch_width() {
        var clicks = 0
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)) {
                ChoiceChip(
                    text = "添加",
                    selected = false,
                    onClick = { clicks++ },
                    role = Role.Button,
                )
            }
        }
        val chip = composeRule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        chip.assertIsDisplayed()
            .assertHasClickAction()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
        chip.performClick()
        composeRule.runOnIdle {
            assertEquals(1, clicks)
        }
    }

    @Test
    fun filter_toggle_chip_exposes_switch_role_and_touch_target() {
        var checked = false
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)) {
                FilterToggleChip(
                    text = "收藏",
                    checked = checked,
                    onCheckedChange = { checked = it },
                )
            }
        }
        val chip = composeRule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
        chip.assertIsDisplayed()
            .assertHasClickAction()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
        chip.performClick()
        composeRule.runOnIdle {
            assertTrue("FilterToggleChip 点击未切换开关状态", checked)
        }
    }

    @Test
    fun tag_filter_chip_exposes_button_role_and_touch_target() {
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)) {
                TagFilterChip(
                    tags = emptyList(),
                    selectedTagId = null,
                    onTagFilterChange = {},
                )
            }
        }
        val chip = composeRule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        chip.assertIsDisplayed()
            .assertHasClickAction()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
    }

    @Test
    fun top_bar_title_is_heading_with_pane_title_and_back_button_touch_height() {
        var backClicks = 0
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER)) {
                AppTopBar(
                    title = "设置",
                    subtitle = "播放与外观",
                    onBack = { backClicks++ },
                )
            }
        }
        composeRule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "设置")).assertExists()
        composeRule.onNodeWithText("设置").assertIsDisplayed().assert(isHeading())
        val backLabel = InstrumentationRegistry.getInstrumentation().targetContext
            .getString(R.string.components_back)
        val back = composeRule.onNodeWithContentDescription(backLabel)
        back.assertHasClickAction().assertHeightIsAtLeast(48.dp)
        back.performClick()
        composeRule.runOnIdle {
            assertEquals(1, backClicks)
        }
    }

    @Test
    fun outlined_text_field_error_exposes_error_semantics_and_message() {
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)) {
                AppOutlinedTextField(
                    value = "ftp://example.com",
                    onValueChange = {},
                    modifier = Modifier.width(280.dp),
                    isError = true,
                    label = "媒体地址",
                    errorMessage = "仅支持 HTTPS 链接",
                )
            }
        }
        composeRule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Error, "仅支持 HTTPS 链接"))
            .assertExists()
        composeRule.onNodeWithText("仅支持 HTTPS 链接").assertIsDisplayed()
    }

    @Test
    fun playback_progress_bar_exposes_progress_range_info() {
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)) {
                PlaybackProgressBar(
                    progress = 0.5f,
                    modifier = Modifier.width(200.dp),
                )
            }
        }
        composeRule.onNode(
            SemanticsMatcher.expectValue(
                SemanticsProperties.ProgressBarRangeInfo,
                ProgressBarRangeInfo(0.5f, 0f..1f),
            ),
        ).assertExists()
    }

    @Test
    fun alert_dialog_title_and_buttons_are_reachable() {
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)) {
                AppAlertDialog(
                    onDismissRequest = {},
                    title = { Text(text = "移除导入的文件夹") },
                    text = { Text(text = "原文件不会被删除。") },
                    confirmButton = {
                        AppTextButton(onClick = {}) {
                            Text(text = "确定")
                        }
                    },
                    dismissButton = {
                        AppTextButton(onClick = {}) {
                            Text(text = "取消")
                        }
                    },
                )
            }
        }
        composeRule.onNodeWithText("移除导入的文件夹").assertIsDisplayed()
        composeRule.onNodeWithText("确定").assertIsDisplayed().assertHasClickAction()
        composeRule.onNodeWithText("取消").assertIsDisplayed().assertHasClickAction()
    }

    @Test
    fun selectable_chip_inside_group_can_toggle_and_announce_selected() {
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER)) {
                Row(modifier = Modifier.selectableGroup()) {
                    var selected by remember { mutableStateOf(false) }
                    ChoiceChip(text = "音频", selected = selected, onClick = { selected = true })
                }
            }
        }
        val chip = composeRule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
        chip.assertIsDisplayed()
        chip.performClick()
        chip.assertIsSelected()
    }

    @Test
    fun empty_state_announces_merged_text_and_keeps_action_separate() {
        var actionClicks = 0
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)) {
                EmptyState(
                    icon = AppIcons.FolderOpen,
                    title = "还没有媒体",
                    description = "导入文件夹后即可在这里浏览",
                    action = {
                        AppPrimaryButton(text = "导入文件夹", onClick = { actionClicks++ })
                    },
                )
            }
        }
        composeRule.onAllNodes(
            SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite),
        ).assertCountEquals(1)
        composeRule.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
                .and(
                    SemanticsMatcher("空态朗读节点合并标题与说明") { node ->
                        val texts = node.config.getOrNull(SemanticsProperties.Text)
                            .orEmpty()
                            .map { it.text }
                        texts.containsAll(listOf("还没有媒体", "导入文件夹后即可在这里浏览"))
                    },
                ),
        ).assertExists()
        composeRule.onNodeWithText("导入文件夹")
            .assertIsDisplayed()
            .assertHasClickAction()
            .performClick()
        composeRule.runOnIdle {
            assertEquals(1, actionClicks)
        }
    }

    @Test
    fun empty_state_keeps_single_text_live_region_when_caller_sets_live_region() {
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)) {
                EmptyState(
                    icon = AppIcons.FolderOpen,
                    title = "没有结果",
                    description = "换个关键词试试",
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
        composeRule.onAllNodes(
            SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
                .and(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)),
        ).assertCountEquals(1)
    }
}
