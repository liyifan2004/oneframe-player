/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/folder 下 FolderMediaItemMenu.kt、FolderMediaItems.kt、FolderMediaGridTile.kt、FolderContent.kt、FolderScreen.kt、FolderViewModel.kt、FolderControls.kt 源码
[OUTPUT]: 导出 FolderMediaItemMenuStructureTest（单条隐藏/移除菜单直出、48dp 触达、焦点归还、SelectionMarker 取 surfaceSunken、图标按钮经 AppIconButton 携带说明、单条移除直连不弹确认、撤销项与多选顺序及移除置末分隔线、FolderScreen 首焦记录时机的源码门禁，7 个用例）
[POS]: test/ui/folder 的媒体条目菜单与单条操作门禁。锁定单条隐藏与移除无需进入多选即可从菜单触发、移除为可逆操作直接执行不弹确认、隐藏沿用撤销机制、未选标记底色取 surfaceSunken、更多与收藏按钮经 W0 AppIconButton 带长按说明，危险项移除位于进入多选之后并置菜单末尾带分隔线，防止回退到硬编码透明度或绕行多选。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FolderMediaItemMenuStructureTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun codeOf(path: String): String {
        if (path == "ui/folder/FolderScreen.kt") return KotlinSourceScanner.folderScreenSource(mainJavaDir, mask = true)
        return KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
            .let { KotlinSourceScanner.maskNonCode(it.readText(Charsets.UTF_8)) }
    }

    @Test
    fun item_menu_exposes_direct_hide_and_remove_with_48dp_targets() {
        val menu = codeOf("ui/folder/FolderMediaItemMenu.kt")
        val start = menu.indexOf("internal fun FolderMediaActionsMenu(")
        val end = menu.indexOf("internal fun SelectionMarker(", start)
        assertTrue("应找到 FolderMediaActionsMenu", start >= 0 && end > start)
        val body = menu.substring(start, end)
        assertTrue(
            "媒体条目菜单必须提供 onHide 与 onRequestRemove 回调参数",
            body.contains("onHide: (() -> Unit)? = null") &&
                body.contains("onRequestRemove: ((FocusRequester) -> Unit)? = null"),
        )
        assertTrue(
            "菜单必须直出隐藏与移除项并引用资源化文案",
            body.contains("R.string.folder_hide_content_description") &&
                body.contains("R.string.folder_remove_content_description"),
        )
        assertTrue(
            "隐藏与移除项必须保持 48dp 最小触达并带图标语义",
            Regex("""Modifier\.heightIn\(min = AppComponentTokens\.TouchTarget\)""")
                .findAll(body).count() >= 2 &&
                body.contains("AppIcons.VisibilityOff") &&
                body.contains("AppIcons.DeleteOutline"),
        )
        assertTrue(
            "移除动作必须把菜单归还的触发 requester 透传给移除回调",
            body.contains("onRequestRemove(returnFocusRequester)"),
        )
    }

    @Test
    fun item_menu_places_enter_selection_before_dangerous_remove_last_with_divider() {
        val menu = codeOf("ui/folder/FolderMediaItemMenu.kt")
        val start = menu.indexOf("internal fun FolderMediaActionsMenu(")
        val end = menu.indexOf("internal fun SelectionMarker(", start)
        assertTrue("应找到 FolderMediaActionsMenu", start >= 0 && end > start)
        val body = menu.substring(start, end)
        val hideIndex = body.indexOf("R.string.folder_hide_content_description")
        val enterSelectionIndex = body.indexOf("R.string.folder_action_enter_selection")
        val removeIndex = body.indexOf("R.string.folder_remove_content_description")
        assertTrue(
            "进入多选必须位于隐藏之后、危险项移除之前",
            hideIndex >= 0 && enterSelectionIndex > hideIndex && removeIndex > enterSelectionIndex,
        )
        val removeClickIndex = body.indexOf("onRequestRemove(returnFocusRequester)")
        assertTrue("移除菜单项必须把触发 requester 透传给移除回调", removeClickIndex > removeIndex)
        assertFalse(
            "危险项移除必须位于菜单最后，其后不得再渲染任何菜单项",
            body.substring(removeClickIndex).contains("AppDropdownMenuItem("),
        )
        assertTrue(
            "危险项移除前方必须用 borderHairline 发丝分隔线分区",
            body.contains("HorizontalDivider(") &&
                body.contains("color = appDesignPalette.borderHairline"),
        )
        assertTrue(
            "编辑标签项必须把菜单归还的触发 requester 回调出去",
            body.contains("onEditTags: ((FocusRequester) -> Unit)?") &&
                body.contains("onEditTags(returnFocusRequester)"),
        )
    }

    @Test
    fun selection_marker_uses_surface_sunken_instead_of_hardcoded_alpha() {
        val menu = codeOf("ui/folder/FolderMediaItemMenu.kt")
        assertTrue(
            "未选标记底色必须取语义 token surfaceSunken",
            menu.contains("else appDesignPalette.surfaceSunken"),
        )
        assertFalse(
            "未选标记不得保留硬编码 0.9f 透明度",
            menu.contains("surface.copy(alpha = 0.9f)"),
        )
    }

    @Test
    fun row_action_icon_buttons_use_app_icon_button_with_hints() {
        val menu = codeOf("ui/folder/FolderMediaItemMenu.kt")
        val moreStart = menu.indexOf("internal fun MediaMoreActionsButton(")
        val favoriteStart = menu.indexOf("internal fun FavoriteToggleButton(", moreStart)
        assertTrue("应找到 MediaMoreActionsButton 与 FavoriteToggleButton", moreStart >= 0 && favoriteStart > moreStart)
        val moreBlock = menu.substring(moreStart, favoriteStart)
        val favoriteBlock = menu.substring(favoriteStart)
        assertTrue(
            "更多按钮必须改用 W0 AppIconButton 并传入长按说明 hint",
            moreBlock.contains("AppIconButton(") &&
                moreBlock.contains("hint = description") &&
                moreBlock.contains("icon = AppIcons.MoreVert") &&
                !moreBlock.contains("AppFocusIconButton"),
        )
        assertTrue(
            "收藏按钮必须改用 W0 AppIconButton 并传入长按说明 hint 与选中语义",
            favoriteBlock.contains("AppIconButton(") &&
                favoriteBlock.contains("hint = favoriteDescription") &&
                favoriteBlock.contains("selected = isFavorite") &&
                !favoriteBlock.contains("AppFocusIconButton"),
        )
    }

    @Test
    fun folder_rows_and_content_wire_hide_and_remove_callbacks() {
        val items = codeOf("ui/folder/FolderMediaItems.kt")
        val grid = codeOf("ui/folder/FolderMediaGridTile.kt")
        val content = codeOf("ui/folder/FolderContent.kt")
        assertTrue(
            "列表行与网格卡必须接收并透传 onHide/onRequestRemove",
            items.contains("onHide: (() -> Unit)? = null") &&
                items.contains("onRequestRemove: ((FocusRequester) -> Unit)? = null") &&
                grid.contains("onHide: (() -> Unit)? = null") &&
                grid.contains("onRequestRemove: ((FocusRequester) -> Unit)? = null") &&
                items.contains("onHide = onHide") &&
                grid.contains("onRequestRemove = onRequestRemove"),
        )
        assertTrue(
            "目录内容必须提供单条隐藏与移除回调并透传 item.id 与触发 requester",
            content.contains("onHideItem: (Long) -> Unit = {}") &&
                content.contains("onRequestRemoveItem: (Long, FocusRequester) -> Unit = { _, _ -> }") &&
                Regex("""onHide = \{ onHideItem\(item\.id\) \}""").findAll(content).count() >= 2 &&
                Regex("""onRequestRemove = \{ trigger -> onRequestRemoveItem\(item\.id, trigger\) \}""")
                    .findAll(content).count() >= 2,
        )
    }

    @Test
    fun folder_screen_removes_single_item_directly_without_confirmation() {
        val screen = codeOf("ui/folder/FolderScreen.kt")
        val viewModel = codeOf("ui/folder/FolderViewModel.kt")
        assertTrue(
            "FolderRoute 必须直连 hideMedia 与单条移除；移除是可逆操作，直接执行不弹确认",
            screen.contains("onHideItem = viewModel::hideMedia") &&
                screen.contains("onRequestRemoveItem = { mediaId, _ -> viewModel.removeMedia(mediaId) }"),
        )
        assertFalse(
            "目录页不得残留单条移除确认弹窗状态",
            screen.contains("RemoveSelectedMediaDialog(") ||
                screen.contains("singleItemRemoveId") ||
                screen.contains("singleRemoveTarget"),
        )
        assertTrue(
            "目录页不再保留确认弹窗文件",
            KotlinSourceScanner.kotlinSources(mainJavaDir).none { file ->
                KotlinSourceScanner.relativePath(file, mainJavaDir) == "ui/folder/FolderConfirmDialogs.kt"
            },
        )
        assertTrue(
            "ViewModel 必须暴露 hideMedia 与 removeMedia 并复用隐藏/移除管线",
            viewModel.contains("fun hideMedia(mediaId: Long)") &&
                viewModel.contains("fun removeMedia(mediaId: Long)") &&
                viewModel.contains("private fun hideMediaIds(ids: List<Long>)") &&
                viewModel.contains("private fun removeMediaIds(mediaIds: List<Long>)"),
        )
    }

    @Test
    fun folder_screen_records_last_requested_key_only_after_focus_success() {
        val screen = codeOf("ui/folder/FolderScreen.kt")
        assertTrue(
            "FolderScreen 首焦必须仅在聚焦成功时写入 lastRequestedKey",
            screen.contains("if (focused) lastRequestedKey = targetKey"),
        )
        assertFalse(
            "FolderScreen 首焦不得在请求前就写入 lastRequestedKey",
            screen.contains("lastRequestedKey = targetKey\n        withFrameNanos"),
        )
    }
}
