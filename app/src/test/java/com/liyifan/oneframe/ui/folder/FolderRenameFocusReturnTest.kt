/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/folder/FolderScreen.kt、FolderContent.kt、FolderMediaItems.kt 源码
[OUTPUT]: 导出 FolderRenameFocusReturnTest（单条重命名弹窗关闭归还至实际挂载的行菜单触发 requester 与旋转后持久锚点回退的源码门禁，2 个用例）
[POS]: test/ui/folder 的目录单条重命名焦点归还门禁。防止单条重命名弹窗关闭时归还到未挂载的多选操作栏 requester，并锁定旋转重建后触发 requester 丢失时按选择模式回退到搜索按钮持久锚点。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FolderRenameFocusReturnTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun codeOf(path: String): String {
        if (path == "ui/folder/FolderScreen.kt") return KotlinSourceScanner.folderScreenSource(mainJavaDir, mask = true)
        return KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
            .let { KotlinSourceScanner.maskNonCode(it.readText(Charsets.UTF_8)) }
    }

    @Test
    fun single_item_rename_returns_focus_to_actual_mounted_trigger_requester() {
        val screen = codeOf("ui/folder/FolderScreen.kt")
        assertTrue(
            "单条重命名入口必须记录实际触发 requester 并在弹窗关闭时归还",
            screen.contains("var singleItemRenameTriggerRequester by mutableStateOf<FocusRequester?>(null)") &&
                screen.contains("singleItemRenameTriggerRequester = triggerRequester") &&
                screen.contains("returnFocusRequester = singleItemRenameTriggerRequester ?: selectionRenameFocusRequester") &&
                screen.contains("val onRequestRenameItem: (Long, FocusRequester) -> Unit"),
        )
        val content = codeOf("ui/folder/FolderContent.kt")
        assertTrue(
            "目录内容必须把行菜单触发 requester 透传给单条重命名回调",
            content.contains("onRequestRenameItem: (Long, FocusRequester) -> Unit") &&
                content.contains("onRequestRename = { trigger -> onRequestRenameItem(item.id, trigger) }"),
        )
        val items = codeOf("ui/folder/FolderMediaItems.kt")
        assertTrue(
            "行菜单必须把菜单关闭实际归还的触发 requester 传给重命名回调",
            items.contains("val menuReturnRequester = if (menuOpenedFromButton)") &&
                items.contains("onRequestRename(menuReturnRequester)"),
        )
    }

    @Test
    fun rename_dialog_focus_fallback_after_rotation_uses_persistent_search_anchor_when_not_selecting() {
        val screen = codeOf("ui/folder/FolderScreen.kt")
        assertTrue(
            "FolderRoute 必须创建搜索按钮持久锚点并按选择模式选择重命名归还 requester",
            screen.contains("val searchButtonAnchorRequester = remember { FocusRequester() }") &&
                screen.contains("val selectionRenameFocusRequester = if (uiState.selectionMode)") &&
                screen.contains("searchButtonAnchorRequester") &&
                screen.contains("searchButtonFocusRequester = searchButtonAnchorRequester"),
        )
        assertTrue(
            "FolderScreen 必须支持外部注入搜索按钮焦点 requester 并在未注入时回退本地 requester",
            screen.contains("searchButtonFocusRequester: FocusRequester? = null") &&
                screen.contains("val effectiveSearchButtonFocusRequester =") &&
                screen.contains("Modifier.focusRequester(effectiveSearchButtonFocusRequester)"),
        )
    }
}
