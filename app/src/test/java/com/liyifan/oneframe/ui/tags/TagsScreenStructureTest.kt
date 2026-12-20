/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取主源码 ui/tags/TagsScreen.kt、ui/tags/TagsFeedback.kt 与 ui/tags/TagsComponents.kt；依赖同包 TagsMessage 与 ui.notice.AppNoticeTone
[OUTPUT]: 导出 TagsScreenStructureTest（合并标签弹窗正文限高可滚动并 IME 避让、命中数与合并目标媒体计数等宽数字、输入错误统一错误槽与错误态 polite liveRegion、标签行删除图标常态使用 textSecondary 仅删除确认按钮使用 danger 危险色、删除确认显示关联媒体数与经全局提示通道投递撤销动作、标签消息到全局提示的映射、弹窗使用 AppAlertDialog 默认外观与新 token、首焦与 LifecycleResume 不因输入模式翻转重跑、弹窗焦点归还旋转后回退持久锚点、首焦仅验证成功后才记录 lastRequestedKey、新建标签输入行顶对齐与默认 48dp 按钮高度、EditTagDialog 经 holder 使用弹窗窗口焦点管理器的源码门禁，13 个用例）
[POS]: test/ui/tags 的标签管理页布局与焦点门禁。锁定合并弹窗在 200% 字号与软键盘下按钮可达、错误槽统一、命中数与合并目标媒体计数等宽、标签行删除图标常态中性色（仅确认弹窗保留 danger 危险色）、输入错误 polite liveRegion 播报、删除确认关联媒体数文案与全局提示通道撤销动作接线、标签消息映射的唯一 id 与危险语气、弹窗改用 AppAlertDialog 默认外观与新色板 token、输入模式翻转不重跑首焦/补焦、旋转后重命名/合并/删除弹窗焦点归还回退页面持久锚点、首焦失败可重试、新建输入行与按钮顶对齐保持一致，以及 EditTagDialog 焦点兜底作用于弹窗窗口而非父窗口。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.tags

import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.notice.AppNoticeTone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TagsScreenStructureTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private val rawSource: String by lazy {
        KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/tags/TagsScreen.kt" }
            .readText(Charsets.UTF_8)
    }

    private val code: String by lazy { KotlinSourceScanner.maskNonCode(rawSource) }

    private val feedbackRawSource: String by lazy {
        KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/tags/TagsFeedback.kt" }
            .readText(Charsets.UTF_8)
    }

    private val feedbackCode: String by lazy { KotlinSourceScanner.maskNonCode(feedbackRawSource) }

    private fun assertContainsAll(source: String, label: String, vararg fragments: String) {
        fragments.forEach { fragment ->
            assertTrue("$label 缺少片段：$fragment", source.contains(fragment))
        }
    }

    @Test
    fun merge_dialog_body_scrolls_with_height_cap_and_ime_padding() {
        val start = rawSource.indexOf("private fun MergeTagDialog(")
        val end = rawSource.indexOf("private fun DeleteTagDialog(", start)
        assertTrue("找不到 MergeTagDialog 函数块", start >= 0 && end > start)
        val dialog = KotlinSourceScanner.maskNonCode(rawSource.substring(start, end))
        assertTrue(
            "合并弹窗正文必须限高并可垂直滚动以在 200% 字号与软键盘下保持按钮可达",
            dialog.contains(".heightIn(max = AppLayout.dialogMaxHeight)") &&
                dialog.contains(".verticalScroll(rememberScrollState())") &&
                dialog.contains(".imePadding()"),
        )
        assertFalse(
            "合并弹窗不得再嵌套限高滚动列表",
            dialog.contains("heightIn(max = Spacing.s176)"),
        )
    }

    @Test
    fun search_result_count_uses_tabular_numbers() {
        assertTrue(
            "搜索命中数必须使用等宽数字样式",
            code.contains("bodySmall.tabular()") && rawSource.contains("tags_search_result_count_format"),
        )
    }

    @Test
    fun merge_target_media_count_uses_tabular_numbers_and_top_bar_keeps_plural_subtitle() {
        val countAnchor = code.indexOf("R.plurals.tags_media_count_format")
        assertTrue("应找到合并目标标签媒体计数", countAnchor >= 0)
        val countBlock = code.substring(countAnchor, (countAnchor + 500).coerceAtMost(code.length))
        assertTrue(
            "合并目标标签媒体计数必须使用等宽数字样式",
            countBlock.contains("bodySmall.tabular()"),
        )
        assertTrue(
            "顶栏副标题仍传递复数标签数交给统一 AppTopBar（由 AppTopBar 统一等宽数字样式）",
            code.contains("R.plurals.tags_count_subtitle_format") &&
                Regex("""AppTopBar\([\s\S]{0,400}?R\.plurals\.tags_count_subtitle_format""").containsMatchIn(code),
        )
    }

    @Test
    fun create_and_edit_errors_use_the_field_error_slot() {
        assertTrue(
            "新建与重命名输入校验错误必须统一经 AppOutlinedTextField errorMessage 错误槽展示",
            code.contains("errorMessage = createErrorText") &&
                code.contains("errorMessage = errorText"),
        )
        assertTrue(
            "新建与重命名输入错误态必须附加 mergeDescendants polite liveRegion 播报",
            Regex("""if \((createErrorText|errorText) != null\) \{""").findAll(code).count() >= 2 &&
                Regex(
                    """Modifier\.semantics\(mergeDescendants = true\) \{\s*liveRegion = LiveRegionMode\.Polite\s*\}""",
                ).findAll(code).count() >= 2,
        )
    }

    @Test
    fun tag_row_delete_icon_uses_neutral_secondary_tint_while_confirm_keeps_error_red() {
        val components = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/tags/TagsComponents.kt" }
            .readText(Charsets.UTF_8)
        val rowStart = components.indexOf("internal fun TagRow(")
        assertTrue("找不到 TagRow 函数块", rowStart >= 0)
        val rowCode = KotlinSourceScanner.maskNonCode(components.substring(rowStart))
        val deleteStart = rowCode.indexOf("AppIcons.DeleteOutline")
        val editStart = rowCode.indexOf("AppIcons.Edit")
        assertTrue("TagRow 应包含编辑与删除图标", editStart >= 0 && deleteStart > editStart)
        val deleteBlock = rowCode.substring(deleteStart)
        assertTrue(
            "标签行删除图标常态使用 textSecondary、禁用态 textTertiary，不使用常驻 error 红色",
            deleteBlock.contains("tint = if (enabled) appColors.textSecondary else appColors.textTertiary") &&
                !deleteBlock.contains("appColors.error"),
        )
        val rowStartIndex = rowCode.indexOf("Row(")
        assertTrue(
            "标签行编辑与删除相邻 48dp 图标按钮必须保留 AppSpacing.controlGap 8dp 间距",
            rowStartIndex >= 0 &&
                Regex("""Row\([\s\S]{0,400}?horizontalArrangement = Arrangement\.spacedBy\(AppSpacing\.controlGap\)""")
                    .containsMatchIn(rowCode),
        )
        val dialogStart = code.indexOf("private fun DeleteTagDialog(")
        assertTrue("找不到 DeleteTagDialog 函数块", dialogStart >= 0)
        val dialogCode = code.substring(dialogStart)
        assertTrue(
            "删除确认弹窗确认文字保留新 danger 危险色，不得回退 appColors.error",
            dialogCode.contains("if (busy) appDesignPalette.textTertiary else appDesignPalette.danger") &&
                !dialogCode.contains("appColors.error"),
        )
    }

    @Test
    fun delete_dialog_shows_associated_media_count_and_route_wires_undo() {
        assertTrue(
            "删除确认弹窗必须使用复数资源展示受影响媒体数",
            code.contains("pluralStringResource(\n                    R.plurals.tags_delete_dialog_message_format,") &&
                rawSource.contains("tags_delete_dialog_message_format") &&
                code.contains("tag.mediaCount"),
        )
        assertContainsAll(
            code,
            "TagsRoute 全局提示",
            "LocalAppNoticeController.current",
            "noticeController.post(",
            "tagsMessageNotice(",
            "onUndo = { undone ->",
            "is TagsMessage.Deleted -> viewModel.undoDelete(undone.deleteId)",
            "is TagsMessage.Merged -> viewModel.undoMerge(undone.mergeId)",
            "viewModel.consumeMessage()",
            "R.string.tags_undo",
        )
        assertContainsAll(
            rawSource,
            "TagsRoute 唯一 id",
            "id = \"tags-message-\${tagsNoticeSequence.incrementAndGet()}\"",
        )
        assertContainsAll(code, "TagsRoute 进程内唯一序号", "private val tagsNoticeSequence = AtomicLong(0L)")
        assertFalse(
            "标签页不得保留自建 Snackbar 宿主、SnackbarHostState 或 showSnackbar",
            code.contains("SnackbarHostState") ||
                code.contains("AppSnackbarHost") ||
                code.contains("showSnackbar("),
        )
        assertContainsAll(
            feedbackCode,
            "标签消息映射撤销动作",
            "is TagsMessage.Deleted -> AppNoticeAction(label = undoLabel)",
            "is TagsMessage.Merged -> AppNoticeAction(label = undoLabel)",
            "onUndo(message)",
        )
    }

    @Test
    fun tags_messages_map_to_notices_with_tone_and_undo_actions() {
        var undone: TagsMessage? = null
        val deletedMessage = TagsMessage.Deleted(tagName = "纪录片", deleteId = 7L)
        val deleted = tagsMessageNotice(
            message = deletedMessage,
            id = "tags-message-1",
            text = "已删除标签",
            undoLabel = "撤销",
            onUndo = { undone = it },
        )
        assertEquals("tags-message-1", deleted.id)
        assertEquals(AppNoticeTone.NEUTRAL, deleted.tone)
        assertEquals("撤销", deleted.action?.label)
        deleted.action?.onAction?.invoke()
        assertEquals("删除撤销动作必须传回原消息", deletedMessage, undone)

        undone = null
        val mergedMessage = TagsMessage.Merged(targetName = "目标", mergeId = 9L)
        val merged = tagsMessageNotice(
            message = mergedMessage,
            id = "tags-message-2",
            text = "已合并到「目标」",
            undoLabel = "撤销",
            onUndo = { undone = it },
        )
        assertEquals("tags-message-2", merged.id)
        assertEquals("撤销", merged.action?.label)
        merged.action?.onAction?.invoke()
        assertEquals("合并撤销动作必须传回原消息", mergedMessage, undone)

        listOf(
            TagsMessage.NotFound,
            TagsMessage.DeleteFailed,
            TagsMessage.DeleteUndoFailed,
            TagsMessage.MergeUndoFailed,
        ).forEach { message ->
            assertEquals("失败类标签消息使用危险语气：$message", AppNoticeTone.DANGER, tagsMessageTone(message))
        }
        listOf(
            TagsMessage.DeleteUndone("纪录片"),
            TagsMessage.MergeUndone("原标签"),
        ).forEach { message ->
            assertEquals("撤销成功消息使用中性语气：$message", AppNoticeTone.NEUTRAL, tagsMessageTone(message))
            assertNull("无撤销目标的消息不带动作", tagsMessageNotice(message, "id", "文字", "撤销") {}.action)
        }
    }

    @Test
    fun dialogs_keep_app_alert_dialog_defaults_and_new_palette_tokens() {
        val dialogStarts = listOf(
            "private fun EditTagDialog(",
            "private fun MergeTagDialog(",
            "private fun DeleteTagDialog(",
        )
        val dialogs = dialogStarts.mapIndexed { index, startMarker ->
            val start = code.indexOf(startMarker)
            val end = if (index + 1 < dialogStarts.size) {
                code.indexOf(dialogStarts[index + 1], start)
            } else {
                code.length
            }
            assertTrue("找不到弹窗函数块：$startMarker", start >= 0 && end > start)
            code.substring(start, end)
        }
        dialogs.forEach { dialog ->
            assertTrue("对话框必须保留 AppAlertDialog", dialog.contains("AppAlertDialog("))
            assertFalse(
                "对话框不得显式覆盖 legacy 外观（shape/containerColor/titleContentColor/textContentColor）",
                dialog.contains("shape = MaterialTheme.shapes.extraLarge") ||
                    dialog.contains("containerColor = appColors.") ||
                    dialog.contains("titleContentColor") ||
                    dialog.contains("textContentColor"),
            )
            assertFalse("对话框内不得继续引用 legacy appColors", dialog.contains("appColors."))
        }
    }

    @Test
    fun focus_helpers_ignore_input_mode_flip() {
        assertTrue(
            "首焦 LaunchedEffect 仅以 isReady/key 为键并经 rememberUpdatedState 读取输入模式",
            code.contains("val currentEnabled by rememberUpdatedState(enabled)") &&
                code.contains("LaunchedEffect(isReady, key)"),
        )
        assertFalse(
            "首焦 LaunchedEffect 不得以 enabled 为键",
            code.contains("LaunchedEffect(enabled, isReady, key)"),
        )
        assertTrue(
            "LifecycleResume 以状态 key 注册并经 rememberUpdatedState 读取输入模式",
            code.contains("LifecycleResumeEffect(initialFocusKey)") &&
                code.contains("val currentTelevisionOrKeyboardInput by rememberUpdatedState(televisionOrKeyboardInput)"),
        )
        assertFalse(
            "LifecycleResumeEffect 不得以输入模式为 key",
            code.contains("LifecycleResumeEffect(televisionOrKeyboardInput"),
        )
    }

    @Test
    fun dialogs_return_focus_to_persistent_anchor_when_rotation_lost_trigger_requester() {
        assertTrue(
            "重命名与合并弹窗归还焦点时必须回退初始焦点持久锚点",
            Regex(Regex.escape("returnFocusRequester = editingTriggerRequester ?: initialFocusRequester"))
                .findAll(code).count() >= 2,
        )
        assertTrue(
            "删除弹窗归还焦点时必须回退初始焦点持久锚点",
            code.contains("returnFocusRequester = deletingTriggerRequester ?: initialFocusRequester"),
        )
        assertFalse(
            "不得在旋转重建后直接向丢失的临时触发 requester 请求焦点",
            code.contains("returnFocusRequester = editingTriggerRequester,") ||
                code.contains("returnFocusRequester = deletingTriggerRequester,"),
        )
    }

    @Test
    fun initial_focus_only_records_last_requested_key_after_verified_success() {
        val helperStart = code.indexOf("private fun rememberFirstEntryFocusRequester(")
        val helperEnd = code.indexOf("private fun EditTagDialog(", helperStart)
        assertTrue("找不到 rememberFirstEntryFocusRequester", helperStart >= 0 && helperEnd > helperStart)
        val helper = code.substring(helperStart, helperEnd)
        val verifiedIndex = helper.indexOf("val focused = requester.requestFocusVerified(")
        val recordIndex = helper.indexOf("if (focused) lastRequestedKey = targetKey")
        assertTrue(
            "必须经 requestFocusVerified 成功后才写入 lastRequestedKey，失败同 key 可重试",
            verifiedIndex >= 0 && recordIndex > verifiedIndex,
        )
        assertFalse(
            "不得在请求焦点前预写 lastRequestedKey",
            Regex("""lastRequestedKey = targetKey\s*\n\s*requester\.requestFocusVerified""")
                .containsMatchIn(helper),
        )
    }

    @Test
    fun create_tag_row_aligns_top_with_default_48dp_button_height() {
        val rowStart = Regex("""AppOutlinedTextField\(\s*value = newTagName""").find(code)?.range?.first ?: -1
        assertTrue("应找到新建标签输入框", rowStart >= 0)
        val rowContainerStart = code.lastIndexOf("Row(", rowStart)
        assertTrue(
            "新建标签输入行必须顶对齐",
            rowContainerStart >= 0 &&
                code.substring(rowContainerStart, rowStart).contains("verticalAlignment = Alignment.Top"),
        )
        val buttonStart = code.indexOf("AppPrimaryButton(", rowStart)
        val buttonEnd = Regex("""\n\s*\)""").find(code, buttonStart)?.range?.first ?: -1
        assertTrue("应找到新建标签按钮", buttonStart > rowStart && buttonEnd > buttonStart)
        assertFalse(
            "新建标签按钮不得覆写固定 56dp 高度，沿用组件默认 48dp 最小高度",
            code.substring(buttonStart, buttonEnd).contains("height =") ||
                code.contains("height = Spacing.s56"),
        )
    }

    @Test
    fun edit_tag_dialog_uses_dialog_window_focus_manager_via_holder() {
        val dialogStart = code.indexOf("private fun EditTagDialog(")
        val dialogEnd = code.indexOf("private fun MergeTagDialog(", dialogStart)
        assertTrue("找不到 EditTagDialog", dialogStart >= 0 && dialogEnd > dialogStart)
        val dialog = code.substring(dialogStart, dialogEnd)
        val alertIndex = dialog.indexOf("AppAlertDialog(")
        assertTrue(
            "不得在 AppAlertDialog 之外（父窗口）读取 LocalFocusManager.current",
            alertIndex >= 0 && !dialog.substring(0, alertIndex).contains("LocalFocusManager.current"),
        )
        val textStart = dialog.indexOf("text = {", alertIndex)
        val confirmStart = dialog.indexOf("confirmButton = {", alertIndex)
        assertTrue("应找到 text 与 confirmButton lambda", textStart > alertIndex && confirmStart > textStart)
        val textBlock = dialog.substring(textStart, confirmStart)
        assertTrue(
            "弹窗内容 lambda 内读取弹窗窗口 LocalFocusManager 并经 holder 传递异步失败回调",
            textBlock.contains("val dialogFocusManager = LocalFocusManager.current") &&
                textBlock.contains("SideEffect { dialogFocusManagerHolder.focusManager = dialogFocusManager }") &&
                textBlock.contains("LaunchedEffect(tag.id)") &&
                textBlock.contains("focusRequester.requestFocusVerified(") &&
                textBlock.contains("focusManager = dialogFocusManager"),
        )
        assertTrue(
            "异步重命名失败回调必须经 holder 取弹窗窗口焦点管理器回焦输入框",
            Regex("""val dialogFocusManager = dialogFocusManagerHolder\.focusManager\s*\?: return@launch""")
                .containsMatchIn(dialog) &&
                dialog.contains("focusManager = dialogFocusManager"),
        )
        assertTrue(
            "EditTagDialog 持有 DialogFocusManagerHolder 且提供对应类",
            dialog.contains("val dialogFocusManagerHolder = remember { DialogFocusManagerHolder() }") &&
                code.contains("private class DialogFocusManagerHolder") &&
                code.contains("var focusManager: FocusManager? = null"),
        )
    }
}
