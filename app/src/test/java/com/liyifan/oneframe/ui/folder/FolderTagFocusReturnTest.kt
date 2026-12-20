/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/folder 下 FolderMediaItemMenu.kt、FolderMediaItems.kt、FolderMediaGridTile.kt、FolderContent.kt、FolderScreen.kt、FolderTagDialog.kt 源码
[OUTPUT]: 导出 FolderTagFocusReturnTest（单条标签菜单触发 requester 透传与 FolderScreen 弹层关闭归还焦点门禁、FolderTagDialog 可选 returnFocusRequester 与弹层窗口 LocalFocusManager 下沉门禁，2 个用例）
[POS]: test/ui/folder 的标签弹层焦点归还门禁。锁定单条媒体菜单编辑标签记录实际菜单触发 requester 并在 FolderTagDialog 关闭后经 rememberFocusReturnOnDismiss 归还、失败才 moveFocusOrClear，同时锁定弹层内容 lambda 读取自身窗口焦点管理器。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FolderTagFocusReturnTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun rawCodeOf(path: String): String {
        if (path == "ui/folder/FolderScreen.kt") return KotlinSourceScanner.folderScreenSource(mainJavaDir, mask = false)
        return KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
            .readText(Charsets.UTF_8)
    }

    private fun codeOf(path: String): String = KotlinSourceScanner.maskNonCode(rawCodeOf(path))

    @Test
    fun single_item_tag_menu_returns_focus_to_trigger_requester_on_dismiss() {
        val menu = codeOf("ui/folder/FolderMediaItemMenu.kt")
        assertTrue(
            "菜单编辑标签项必须接收菜单归还的触发 requester",
            menu.contains("onEditTags: ((FocusRequester) -> Unit)?") &&
                menu.contains("onEditTags(returnFocusRequester)"),
        )
        val items = codeOf("ui/folder/FolderMediaItems.kt")
        val grid = codeOf("ui/folder/FolderMediaGridTile.kt")
        assertTrue(
            "列表行与网格卡必须透传带 requester 的 onEditTags",
            items.contains("onEditTags: ((FocusRequester) -> Unit)? = null") &&
                grid.contains("onEditTags: ((FocusRequester) -> Unit)? = null") &&
                items.contains("onEditTags = onEditTags") &&
                grid.contains("onEditTags = onEditTags"),
        )
        val content = codeOf("ui/folder/FolderContent.kt")
        assertTrue(
            "目录内容必须把行菜单触发 requester 透传给 onEditMediaTags",
            content.contains("onEditMediaTags: (Long, FocusRequester) -> Unit = { _, _ -> }") &&
                Regex("""onEditTags = \{ trigger -> onEditMediaTags\(item\.id, trigger\) \}""")
                    .findAll(content).count() >= 2,
        )
        val screen = codeOf("ui/folder/FolderScreen.kt")
        assertTrue(
            "FolderRoute 必须记录单条标签菜单触发 requester 并传给 FolderTagDialog",
            screen.contains("var singleItemTagTriggerRequester by mutableStateOf<FocusRequester?>(null)") &&
                screen.contains("singleItemTagTriggerRequester = triggerRequester") &&
                screen.contains("onEditMediaTags = editMediaTagsAction(env)") &&
                screen.contains("{ mediaId, triggerRequester ->") &&
                screen.contains("singleItemTagTriggerRequester ?: selectionRenameFocusRequester") &&
                screen.contains("returnFocusRequester = tagReturnFocusRequester"),
        )
        assertTrue(
            "标签弹层关闭后必须经 rememberFocusReturnOnDismiss 归还至实际触发 requester",
            screen.contains("rememberFocusReturnOnDismiss(") &&
                screen.contains("restoreRequester = tagReturnFocusRequester"),
        )
        assertTrue(
            "选择模式操作栏打开标签弹层时必须清除单条触发 requester",
            screen.contains("singleItemTagTriggerRequester = null"),
        )
        assertFalse(
            "标签弹层关闭不得再保留无条件 moveFocusOrClear 的旧 effect",
            screen.contains("wasTagDialogVisible") ||
                screen.contains("LaunchedEffect(tagState.visible)"),
        )
        assertEquals(
            "单条标签 requester 变量只应声明一次",
            1,
            Regex("""var singleItemTagTriggerRequester by mutableStateOf""").findAll(screen).count(),
        )
    }

    @Test
    fun tag_dialog_return_focus_uses_dialog_window_focus_manager() {
        val code = codeOf("ui/folder/FolderTagDialog.kt")
        assertTrue(
            "FolderTagDialog 必须新增可选 returnFocusRequester 参数保持既有调用兼容",
            code.contains("returnFocusRequester: FocusRequester? = null"),
        )
        assertTrue(
            "弹层销毁时必须按 requester 归还焦点并失败兜底 moveFocusOrClear",
            code.contains("val currentReturnFocusRequester by rememberUpdatedState(returnFocusRequester)") &&
                code.contains("parentFocusManager.restoreFocusOrFallback(requester)"),
        )
        val sheetStart = code.indexOf("AppBottomSheet(")
        val dialogFocusManagerIndex = code.indexOf("val dialogFocusManager = LocalFocusManager.current")
        assertTrue(
            "弹层内容 lambda 内必须读取弹窗窗口自身 LocalFocusManager",
            sheetStart >= 0 && dialogFocusManagerIndex > sheetStart,
        )
        assertTrue(
            "清焦与兜底移焦必须使用弹层窗口焦点管理器",
            code.contains("dialogFocusManager.clearFocus()") &&
                code.contains("dialogFocusManager.moveFocusOrClear()"),
        )
    }
}
