/*
[INPUT]: 依赖 JUnit 4、java.io.File、androidx.compose.ui.semantics.Role 与 test/testing.KotlinSourceScanner；依赖主源码 ui.components（resolveChipVisualState、ChipVisualState、chipUsesSelectableSemantics）；读取 ui/components/ChoiceChip.kt 源码
[OUTPUT]: 导出 ChipVisualStateTest（resolveChipVisualState 禁用优先于选中/未选的纯规则、shouldShowChipSelectedMark 禁用优先于选中的纯规则，ChoiceChip tonal 选中态/未选态/禁用态配色与 1dp 描边及选中 14dp Check 勾选图标非颜色线索源码门禁，FilterToggleChip 复用同一勾选线索、内边距与 Switch 语义源码门禁，chipUsesSelectableSemantics 纯规则与 Role.Button 走 clickable 不暴露 Selected 语义的源码门禁，5 个用例）
[POS]: test/ui/components 的芯片视觉状态与语义门禁。锁定 ChoiceChip 与 FilterToggleChip 共享容器的 tonal 选中语义，并锁定 Role.Button 操作型芯片仅触发点击而不播报已选中/未选中状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.ui.semantics.Role
import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ChipVisualStateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun codeOnly(path: String): String {
        val file = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        return KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
    }

    @Test
    fun chip_visual_state_prefers_disabled_then_selected_then_unselected() {
        assertEquals(ChipVisualState.DISABLED, resolveChipVisualState(selected = true, enabled = false))
        assertEquals(ChipVisualState.DISABLED, resolveChipVisualState(selected = false, enabled = false))
        assertEquals(ChipVisualState.SELECTED, resolveChipVisualState(selected = true, enabled = true))
        assertEquals(ChipVisualState.UNSELECTED, resolveChipVisualState(selected = false, enabled = true))
    }

    @Test
    fun chip_selected_mark_shows_only_for_enabled_selected_chips() {
        assertEquals(true, shouldShowChipSelectedMark(selected = true, enabled = true))
        assertEquals(false, shouldShowChipSelectedMark(selected = false, enabled = true))
        assertEquals(false, shouldShowChipSelectedMark(selected = true, enabled = false))
        assertEquals(false, shouldShowChipSelectedMark(selected = false, enabled = false))
    }

    @Test
    fun choice_chip_uses_tonal_selection_and_always_draws_hairline_border() {
        val code = codeOnly("ui/components/ChoiceChip.kt")
        assertTrue(
            "选中态必须为 accentSoft 底、onAccentSoft 文字与 accent 描边",
            code.contains("ChipVisualState.SELECTED -> palette.accentSoft") &&
                code.contains("ChipVisualState.SELECTED -> palette.onAccentSoft") &&
                code.contains("ChipVisualState.SELECTED -> palette.accent"),
        )
        assertFalse(
            "选中态不得再使用实色 accent 底或 onAccent 文字抢占视觉",
            code.contains("selected -> appColors.accent") || code.contains("selected -> appColors.onAccent"),
        )
        assertTrue(
            "未选态保持 surface 底、textSecondary 文字与 borderControl 发丝描边",
            code.contains("ChipVisualState.UNSELECTED -> palette.surface") &&
                code.contains("ChipVisualState.UNSELECTED -> palette.textSecondary") &&
                code.contains("ChipVisualState.UNSELECTED -> palette.borderControl"),
        )
        assertTrue(
            "禁用态保持 surfaceSunken 底、textTertiary 文字与 borderHairline 描边",
            code.contains("ChipVisualState.DISABLED -> palette.surfaceSunken") &&
                code.contains("ChipVisualState.DISABLED -> palette.textTertiary") &&
                code.contains("ChipVisualState.DISABLED -> palette.borderHairline"),
        )
        assertTrue(
            "共享容器对选中与未选态统一绘制 1dp 描边",
            code.contains(".border(AppComponentTokens.HairlineWidth, colors.border, shape)") &&
                !code.contains("if (selected && enabled)"),
        )
        assertTrue(
            "选中芯片必须渲染左侧 16dp AppIcons.Check 勾选图标作为非颜色线索且不参与语义",
            code.contains("shouldShowChipSelectedMark(selected = selected, enabled = enabled)") &&
                code.contains("AppIcons.Check") &&
                code.contains("contentDescription = null") &&
                code.contains("AppIconSize.inline") &&
                code.contains("if (showSelectedMark)"),
        )
    }

    @Test
    fun choice_chip_button_role_uses_clickable_without_selected_semantics() {
        assertFalse(chipUsesSelectableSemantics(Role.Button))
        assertTrue(chipUsesSelectableSemantics(Role.RadioButton))
        assertTrue(chipUsesSelectableSemantics(Role.Checkbox))
        assertTrue(chipUsesSelectableSemantics(Role.Switch))

        val raw = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/components/ChoiceChip.kt" }
            .readText(Charsets.UTF_8)
        val code = KotlinSourceScanner.maskNonCode(raw)
        assertTrue(
            "ChoiceChip 必须经 chipUsesSelectableSemantics 分流选择角色与按钮角色",
            code.contains("if (chipUsesSelectableSemantics(role))") &&
                code.contains("Modifier.selectable(") &&
                code.contains("role = role,"),
        )
        val clickableBlocks = KotlinSourceScanner.callBlocks(raw, "clickable")
        assertTrue(
            "Role.Button 必须改用 clickable(role = Role.Button, indication = focusIndication) 保留焦点环与按压覆盖层",
            clickableBlocks.any { block ->
                val masked = KotlinSourceScanner.maskNonCode(block.text)
                masked.contains("role = Role.Button") &&
                    masked.contains("indication = focusIndication") &&
                    masked.contains("onClick = handleClick") &&
                    masked.contains("enabled = enabled")
            },
        )
        assertTrue(
            "Role.Button 的 clickable 分支不得携带 selectable 的 selected 参数或暴露 Selected 语义",
            clickableBlocks.none { block ->
                val masked = KotlinSourceScanner.maskNonCode(block.text)
                Regex("""\bselected\s*=""").containsMatchIn(masked) ||
                    masked.contains("toggleable")
            },
        )
    }

    @Test
    fun filter_toggle_chip_shares_selected_check_mark_with_choice_chip() {
        val choice = codeOnly("ui/components/ChoiceChip.kt")
        val filter = codeOnly("ui/components/FilterChips.kt")
        val filterToggle = filter.substringBefore("fun TagFilterChip(")
        assertTrue(
            "ChoiceChip 与 FilterToggleChip 必须共用 shouldShowChipSelectedMark 规则",
            choice.contains("shouldShowChipSelectedMark(selected = selected, enabled = enabled)") &&
                filterToggle.contains("shouldShowChipSelectedMark(selected = checked, enabled = enabled)"),
        )
        assertTrue(
            "FilterToggleChip 选中时复用 ChoiceChip 的 ChipContentRow 勾选线索且不参与语义",
            filterToggle.contains("ChipContentRow(") &&
                choice.contains("imageVector = AppIcons.Check") &&
                choice.contains("contentDescription = null") &&
                choice.contains("AppIconSize.inline") &&
                choice.contains("if (showSelectedMark)"),
        )
        assertTrue(
            "FilterToggleChip 与 ChoiceChip 共用 36dp 高度与 SELECT 触觉",
            filterToggle.contains("heightIn(min = AppChipHeight)") &&
                filterToggle.contains("haptics.perform(HapticTier.SELECT)") &&
                choice.contains("heightIn(min = AppChipHeight)"),
        )
        assertTrue(
            "FilterToggleChip 保持 toggleable Role.Switch 与 Row 垂直居中布局",
            filterToggle.contains(".toggleable(") &&
                filterToggle.contains("role = role") &&
                choice.contains("Row(") &&
                choice.contains("verticalAlignment = Alignment.CenterVertically"),
        )
    }
}
