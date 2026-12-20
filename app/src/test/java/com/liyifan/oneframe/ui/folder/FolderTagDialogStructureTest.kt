/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/folder/FolderTagDialog.kt
[OUTPUT]: 导出 FolderTagDialogStructureTest（标签弹层经 W0 AppBottomSheet 呈现且无嵌套滚动与限高、无旧 M3 弹层与旧组件/旧 token、保留 IME 与焦点恢复、预设芯片复用 ChoiceChip enabled 与媒体计数等宽数字、单条媒体独立副标题与多选三态说明门禁、新建输入行顶对齐与默认按钮高度、FolderScreen/PlayerScreen 调用点参数完整，7 个用例）
[POS]: test/ui/folder 的标签弹层布局门禁。防止标签弹层退回 M3 ModalBottomSheet、嵌套滚动容器或旧输入框/按钮组件，并锁定新建输入行顶对齐、预设芯片禁用态与等宽计数。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FolderTagDialogStructureTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }
    private val dialogSource: String by lazy {
        val source = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/folder/FolderTagDialog.kt" }
            .readText(Charsets.UTF_8)
        val start = source.indexOf("internal fun FolderTagDialog(")
        val end = source.indexOf("@Composable\nprivate fun FolderTagRow(", start)
        assertTrue("找不到 FolderTagDialog 函数块", start >= 0 && end > start)
        source.substring(start, end)
    }

    @Test
    fun dialog_uses_shared_bottom_sheet_without_nested_scroll() {
        assertTrue("标签弹层必须经 W0 AppBottomSheet 呈现", dialogSource.contains("AppBottomSheet("))
        assertFalse("标签弹层不得再使用 Material3 ModalBottomSheet", dialogSource.contains("ModalBottomSheet("))
        assertFalse("标签弹层不得使用外层 verticalScroll", dialogSource.contains("verticalScroll"))
        assertFalse("标签弹层不得使用 rememberScrollState", dialogSource.contains("rememberScrollState"))
        assertFalse(
            "标签弹层不得保留 360dp 限高",
            dialogSource.contains("heightIn(max = AppLayout.dialogMaxHeight)"),
        )
        val mask = KotlinSourceScanner.maskNonCode(dialogSource)
        assertEquals(
            "标签弹层内容由 AppBottomSheet 自身滚动容器承载，不得嵌套 LazyColumn",
            0,
            Regex("\\bLazyColumn\\s*\\(").findAll(mask).count(),
        )
    }

    @Test
    fun dialog_uses_w0_text_field_and_button_without_legacy_tokens() {
        assertTrue(
            "新建输入框与关闭/添加按钮必须使用 W0 AppTextField 与 AppButton",
            dialogSource.contains("AppTextField(") &&
                dialogSource.contains("AppTextFieldOptions(") &&
                dialogSource.contains("AppButton(") &&
                dialogSource.contains("AppButtonOptions("),
        )
        assertFalse(
            "标签弹层不得保留旧 AppOutlinedTextField / AppPrimaryButton",
            dialogSource.contains("AppOutlinedTextField") || dialogSource.contains("AppPrimaryButton"),
        )
        val code = KotlinSourceScanner.maskNonCode(dialogSource)
        assertFalse(
            "标签弹层不得引用旧颜色/旧字阶/旧弹层组件与内联字重",
            code.contains("appColors") ||
                code.contains("MaterialTheme.typography") ||
                code.contains("FontWeight") ||
                code.contains("BottomSheetDefaults"),
        )
    }

    @Test
    fun dialog_preserves_ime_focus_restorer_and_tag_row_focus_ring() {
        assertTrue(dialogSource.contains(".imePadding()"))
        assertTrue(dialogSource.contains(".focusRestorer()"))
        assertTrue(dialogSource.contains(".initialFocusGroup(initialFocusRequester)"))
        val source = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/folder/FolderTagDialog.kt" }
            .readText(Charsets.UTF_8)
        val rowStart = source.indexOf("private fun FolderTagRow(")
        assertTrue("找不到 FolderTagRow", rowStart >= 0)
        val row = KotlinSourceScanner.maskNonCode(source.substring(rowStart))
        assertTrue(
            "标签行保持三态切换并接入 SELECT 触觉",
            row.contains("triStateToggleable(") &&
                row.contains("haptics.perform(HapticTier.SELECT)") &&
                row.contains("LocalAppHaptics.current"),
        )
    }

    @Test
    fun tag_dialog_subtitle_is_concise_action_oriented_in_both_languages() {
        val workingDir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        val resDir = listOf(
            File(workingDir, "src/main/res"),
            File(workingDir, "app/src/main/res"),
        ).first { File(it, "values").isDirectory && File(it, "values-en").isDirectory }
        val zh = File(resDir, "values/strings_folder.xml").readText(Charsets.UTF_8)
        val en = File(resDir, "values-en/strings_folder.xml").readText(Charsets.UTF_8)
        assertTrue(
            "中文标签弹层副标题必须收敛为动作导向短句并保留部分选中说明",
            zh.contains("已选 %1\$d 个媒体 · 点按标签添加或移除，部分选中时点按会全部添加"),
        )
        assertTrue(
            "英文标签弹层副标题必须同步收敛并保留部分选中说明",
            en.contains("Selected %1\$d item · Tap a tag to add or remove; tapping a partially selected tag adds it to all") &&
                en.contains("Selected %1\$d items · Tap a tag to add or remove; tapping a partially selected tag adds it to all"),
        )
        assertFalse(
            "副标题不得再罗列四段三态枚举说明",
            zh.contains("全部未选中时全部添加") || en.contains("adds to all when none or some are selected"),
        )
        assertTrue(
            "单条媒体必须使用独立简短文案，不再展示多选部分选中三态说明",
            zh.contains("""<string name="folder_tag_dialog_subtitle_single">点按标签添加或移除</string>""") &&
                en.contains("""<string name="folder_tag_dialog_subtitle_single">Tap a tag to add or remove</string>"""),
        )
        val code = KotlinSourceScanner.maskNonCode(dialogSource)
        assertTrue(
            "selectedMediaIds.size == 1 时使用单条文案，仅多选保留三态说明复数资源",
            Regex("""if \(state\.selectedMediaIds\.size == 1\)\s*\{\s*stringResource\(R\.string\.folder_tag_dialog_subtitle_single\)""")
                .containsMatchIn(code) &&
                Regex("""pluralStringResource\(\s*R\.plurals\.folder_tag_dialog_subtitle,""").containsMatchIn(code),
        )
    }

    @Test
    fun new_tag_input_row_aligns_top_with_default_button_height() {
        val code = KotlinSourceScanner.maskNonCode(dialogSource)
        val inputStart = code.indexOf("AppTextField(")
        val buttonStart = code.indexOf("AppButton(", inputStart)
        assertTrue("应找到新建输入框与按钮", inputStart >= 0 && buttonStart > inputStart)
        val rowStart = code.lastIndexOf("Row(", inputStart)
        assertTrue(
            "新建输入行必须顶对齐，与标签管理页输入行保持一致",
            rowStart >= 0 && code.substring(rowStart, inputStart).contains("verticalAlignment = Alignment.Top"),
        )
        assertFalse(
            "新建按钮不得覆写固定高度，沿用组件默认触控高度",
            Regex("""AppButton\([\s\S]{0,300}?\bheight\s*=""").containsMatchIn(code.substring(buttonStart)) ||
                dialogSource.contains("Spacing.s56"),
        )
    }

    @Test
    fun tag_dialog_call_sites_pass_complete_arguments() {
        val screen = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/folder/FolderScreen.kt" }
            .readText(Charsets.UTF_8)
        val player = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/player/PlayerScreen.kt" }
            .readText(Charsets.UTF_8)
        listOf("FolderScreen" to screen, "PlayerScreen" to player).forEach { (name, source) ->
            val calls = KotlinSourceScanner.callBlocks(source, "FolderTagDialog")
            assertTrue("$name 应调用 FolderTagDialog", calls.isNotEmpty())
            calls.forEach { call ->
                listOf(
                    "state =",
                    "onDismiss =",
                    "onToggleTag =",
                    "onCreateTag =",
                    "returnFocusRequester =",
                ).forEach { param ->
                    assertTrue("$name 的 FolderTagDialog 调用缺少 $param", call.text.contains(param))
                }
            }
        }
    }

    @Test
    fun preset_chips_delegate_disabled_state_to_choice_chip_and_count_uses_tabular_numbers() {
        val source = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/folder/FolderTagDialog.kt" }
            .readText(Charsets.UTF_8)
        val start = source.indexOf("private fun TagPresetChip(")
        assertTrue("找不到 TagPresetChip 函数块", start >= 0)
        val preset = source.substring(start)
        assertTrue(
            "预设芯片必须向共享 ChoiceChip 传入 enabled 参数",
            preset.contains("ChoiceChip(") &&
                preset.contains("enabled = enabled") &&
                preset.contains("role = Role.Button"),
        )
        assertFalse("预设芯片不得再叠加手写透明度", preset.contains(".alpha("))
        assertFalse("预设芯片不得再手写 disabled 语义", preset.contains("disabled()"))
        val code = KotlinSourceScanner.maskNonCode(source)
        assertTrue(
            "标签行媒体计数与已选媒体副标题必须使用等宽数字",
            code.contains("AppTextStyles.caption.tabular()") &&
                Regex(
                    """R\.plurals\.folder_tag_dialog_subtitle[\s\S]{0,400}AppTextStyles\.caption\.tabular\(\)""",
                ).containsMatchIn(code),
        )
    }
}
