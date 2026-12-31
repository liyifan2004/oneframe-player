/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/components 源码与 ui/theme 源码
[OUTPUT]: 导出 ComponentRound19GateTest（MediaListRow 接入共享形状焦点环并保留 Role.Button/onClickLabel/48dp、列表按压/长按高亮为内容同宽 16dp 圆角单层卡片底色无描边、AppOutlinedTextField 空值垂直居中校正与固定高度稳定、ChoiceChip 允许三行不截断，4 个用例）
[POS]: test/ui/components 的第十九轮验收修复门禁。锁定共享媒体行焦点环、输入框空值对齐与芯片三行展示不回退。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ComponentRound19GateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun codeOf(path: String): String {
        val file = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        return KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
    }

    @Test
    fun media_list_row_uses_shared_focus_ring_and_keeps_click_semantics() {
        val row = codeOf("ui/components/MediaListRow.kt")
        assertTrue(
            "MediaListRow 主点击目标必须接入共享 interactionSource 与 rememberAppFocusIndicationForShape 焦点环",
            Regex("""interactionSource[^\n]*remember \{ MutableInteractionSource\(\) \}""").containsMatchIn(row) &&
                row.contains("val focusIndication = rememberAppFocusIndicationForShape(shape, drawPressOverlay = true)") &&
                row.contains("interactionSource = interactionSource,") &&
                row.contains("indication = focusIndication,"),
        )
        assertTrue(
            "主点击目标保留 clickable 的 Role.Button、onClickLabel 与合并语义",
            row.contains("onClickLabel = onClickLabel,") &&
                row.contains("role = Role.Button,") &&
                row.contains("semantics(mergeDescendants = onClick != null)"),
        )
        assertTrue(
            "主点击目标保持 64dp 最小行高与 small 形状圆角裁切",
            row.contains("heightIn(min = AppList.mediaRowMinHeight)") &&
                row.contains("val shape = RoundedCornerShape(AppRadii.control)"),
        )
    }

    @Test
    fun text_field_empty_state_centers_input_with_fixed_height() {
        val field = codeOf("ui/components/AppOutlinedTextField.kt")
        assertTrue(
            "空值态通过标签行高测量与 textFieldEmptyInputOffsetPx 上移输入区对齐前置图标且不改变高度",
            field.contains("internal fun textFieldEmptyInputOffsetPx(") &&
                field.contains("var labelHeightPx by remember(accessibleLabel) { mutableIntStateOf(0) }") &&
                field.contains(".onSizeChanged { size ->") &&
                field.contains("labelHeightPx = size.height") &&
                field.contains(".offset {") &&
                field.contains("textFieldEmptyInputOffsetPx(") &&
                field.contains("IntOffset("),
        )
        assertTrue(
            "透明标签槽仍参与布局且清空语义，空值/有值切换高度稳定",
            field.contains("AppTransparent") &&
                field.contains("Modifier.clearAndSetSemantics { }") &&
                Regex("""\.then\(\s*if \(showFloatingLabel\)""").containsMatchIn(field),
        )
        assertTrue(
            "非空值时才显示浮动标签并保持原语义关联",
            field.contains("shouldShowTextFieldLabel(label, value)") &&
                field.contains("textFieldEmptyHint(label, placeholder)"),
        )
    }

    @Test
    fun choice_chip_allows_three_lines_for_full_option_labels() {
        val chip = codeOf("ui/components/ChoiceChip.kt")
        assertTrue(
            "ChoiceChip 文本最多三行并以 Ellipsis 兜底，配合 36dp heightIn 自适应高度",
            chip.contains("maxLines = 3,") &&
                chip.contains("overflow = TextOverflow.Ellipsis,") &&
                chip.contains("heightIn(min = AppChipHeight)"),
        )
    }

    @Test
    fun media_list_row_highlight_is_content_width_card_rounded_without_border() {
        val row = codeOf("ui/components/MediaListRow.kt")
        assertTrue(
            "列表按压/长按走共享 AppFocusIndication 按压覆盖层且与主点击行形状同界，选中态以内容同宽圆角底色表达",
            row.contains("rememberAppFocusIndicationForShape(shape, drawPressOverlay = true)") &&
                row.contains("Modifier.mediaRowHighlight(highlightColor)") &&
                row.contains("drawRoundRect(") &&
                row.contains("AppList.mediaRowPaddingHorizontal.toPx()") &&
                row.contains("AppSpacing.tightGap.toPx()") &&
                row.contains("CornerRadius(AppRadii.card.toPx(), AppRadii.card.toPx())") &&
                !row.contains("pressed -> palette.surfaceSunken"),
        )
        assertFalse("列表高亮不得绘制 1dp 描边或边线", row.contains(".border("))
    }
}
