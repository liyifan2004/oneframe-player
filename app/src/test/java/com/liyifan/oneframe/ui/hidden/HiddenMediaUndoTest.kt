/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；依赖主源码 ui.hidden（HiddenMediaUndoStore、HiddenMediaUndoSnapshot、resolveHiddenUndoResult、HiddenUndoResult、HiddenMediaMessage、hiddenMediaNotice、hiddenMediaNoticeTone）、ui.notice（AppNoticeText、AppNoticeTone）与 R 资源；读取 HiddenMediaScreen.kt、HiddenMediaViewModel.kt 与中英 strings_hidden.xml
[OUTPUT]: 导出 HiddenMediaUndoTest（撤销快照槽记录去重/覆盖/清空与空快照忽略、撤销结果判定矩阵、撤销消息默认不可撤销标记的纯规则用例、消息到全局提示的映射用例，以及取消隐藏撤销经全局提示通道投递、undoUnhide 重新隐藏与空态纯来源说明文案源码门禁，共 4 个用例）
[POS]: test/ui/hidden 的隐藏媒体撤销与空态文案纯 JVM 测试。锁定恢复快照只保留最近一次、撤销完整成功才清空，并检查隐藏消息经全局提示通道投递、唯一 id、失败危险语气、撤销动作与中英资源接线（空态说明只列来源，不指引空列表时不存在的恢复入口）。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.hidden

import com.liyifan.oneframe.R
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.notice.AppNoticeText
import com.liyifan.oneframe.ui.notice.AppNoticeTone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class HiddenMediaUndoTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun source(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .readText(Charsets.UTF_8)

    private fun resourceFile(relativePath: String): File {
        val candidates = listOf(
            File(workingDir, "src/main/res/$relativePath"),
            File(workingDir, "app/src/main/res/$relativePath"),
        )
        return candidates.first { it.isFile }
    }

    private fun stringResource(relativePath: String, name: String): String {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(resourceFile(relativePath))
        val nodes = document.getElementsByTagName("string")
        for (index in 0 until nodes.length) {
            val element = nodes.item(index) as Element
            if (element.getAttribute("name") == name) return element.textContent.trim()
        }
        error("$relativePath 缺少 $name")
    }

    @Test
    fun hidden_messages_map_to_notices_with_unique_ids_danger_failures_and_undo_action() {
        var undone = 0
        val failed = hiddenMediaNotice(
            message = HiddenMediaMessage(R.string.hidden_unhide_failed),
            id = "hidden-message-1",
            text = "取消隐藏失败，请重试",
            undoLabel = "撤销",
            onUndo = { undone += 1 },
        )
        assertEquals("hidden-message-1", failed.id)
        assertEquals(AppNoticeText.Plain("取消隐藏失败，请重试"), failed.text)
        assertEquals(AppNoticeTone.DANGER, failed.tone)
        assertNull("失败消息不提供撤销动作", failed.action)

        val undoable = hiddenMediaNotice(
            message = HiddenMediaMessage(
                resId = R.string.hidden_unhide_success,
                args = listOf("片"),
                undoable = true,
            ),
            id = "hidden-message-2",
            text = "已恢复显示「片」",
            undoLabel = "撤销",
            onUndo = { undone += 1 },
        )
        assertEquals("hidden-message-2", undoable.id)
        assertEquals(AppNoticeTone.NEUTRAL, undoable.tone)
        assertEquals("撤销", undoable.action?.label)
        undoable.action?.onAction?.invoke()
        assertEquals("撤销动作必须回调传入的 undoUnhide", 1, undone)

        listOf(
            R.string.hidden_unhide_failed,
            R.string.hidden_unhide_all_failed,
            R.string.hidden_undo_failed,
            R.plurals.hidden_unhide_all_partial_format,
        ).forEach { resId ->
            assertEquals(
                "失败与部分失败消息必须使用危险语气：$resId",
                AppNoticeTone.DANGER,
                hiddenMediaNoticeTone(HiddenMediaMessage(resId)),
            )
        }
        listOf(
            R.string.hidden_unhide_success,
            R.plurals.hidden_unhide_all_success,
            R.plurals.hidden_undo_success,
        ).forEach { resId ->
            assertEquals(
                "成功消息使用中性语气：$resId",
                AppNoticeTone.NEUTRAL,
                hiddenMediaNoticeTone(HiddenMediaMessage(resId)),
            )
        }
    }

    @Test
    fun undo_store_keeps_latest_non_empty_deduplicated_snapshot() {
        val store = HiddenMediaUndoStore()
        assertNull(store.current)
        store.record(HiddenMediaUndoSnapshot(emptyList()))
        assertNull("空快照不得覆盖或写入", store.current)

        store.record(HiddenMediaUndoSnapshot(listOf(3L, 1L, 3L)))
        assertEquals(listOf(3L, 1L), store.current?.mediaIds)

        store.record(HiddenMediaUndoSnapshot(listOf(9L)))
        assertEquals("最新一次恢复替换旧快照", listOf(9L), store.current?.mediaIds)

        store.clear()
        assertNull(store.current)
    }

    @Test
    fun undo_result_requires_requested_items_to_be_hidden_again() {
        assertEquals(HiddenUndoResult.RESTORED_TO_HIDDEN, resolveHiddenUndoResult(affected = 3, requested = 3))
        assertEquals(HiddenUndoResult.RESTORED_TO_HIDDEN, resolveHiddenUndoResult(affected = 4, requested = 3))
        assertEquals(HiddenUndoResult.PARTIAL, resolveHiddenUndoResult(affected = 2, requested = 3))
        assertEquals(HiddenUndoResult.FAILED, resolveHiddenUndoResult(affected = 0, requested = 3))
        assertEquals(HiddenUndoResult.FAILED, resolveHiddenUndoResult(affected = 2, requested = 0))
        assertEquals(HiddenUndoResult.FAILED, resolveHiddenUndoResult(affected = -1, requested = 2))

        assertFalse(
            "普通消息默认不提供撤销动作",
            HiddenMediaMessage(resId = 1).undoable,
        )
        assertTrue(
            "恢复成功消息可显式标记 undoable",
            HiddenMediaMessage(resId = 1, undoable = true).undoable,
        )
    }

    @Test
    fun unhide_undo_is_wired_through_message_channel_and_empty_copy_lists_sources_only() {
        val viewModel = source("ui/hidden/HiddenMediaViewModel.kt")
        val screen = source("ui/hidden/HiddenMediaScreen.kt")
        val viewModelCode = KotlinSourceScanner.maskNonCode(viewModel)
        val screenCode = KotlinSourceScanner.maskNonCode(screen)
        assertTrue(
            "ViewModel 必须保存最近恢复快照并在单条/全部恢复成功后标记 undoable",
            viewModelCode.contains("private val undoStore = HiddenMediaUndoStore()") &&
                viewModelCode.contains("undoStore.record(HiddenMediaUndoSnapshot(listOf(item.id)))") &&
                viewModelCode.contains("undoStore.record(HiddenMediaUndoSnapshot(ids))") &&
                Regex("""HiddenMediaMessage\([\s\S]{0,200}undoable = true""").containsMatchIn(viewModelCode),
        )
        assertTrue(
            "ViewModel 必须提供 undoUnhide 批量重新隐藏并在完整成功后清空快照",
            viewModelCode.contains("fun undoUnhide()") &&
                viewModelCode.contains("repository?.setHiddenBatch(snapshot.mediaIds, hidden = true)") &&
                viewModelCode.contains("resolveHiddenUndoResult(affected, snapshot.mediaIds.size)") &&
                viewModelCode.contains("undoStore.clear()") &&
                viewModelCode.contains("R.plurals.hidden_undo_success") &&
                viewModelCode.contains("R.string.hidden_undo_failed"),
        )
        assertHiddenScreenDeliversNotices(screen = screen, screenCode = screenCode)

        val zhDescription = stringResource("values/strings_hidden.xml", "hidden_empty_description")
        val enDescription = stringResource("values-en/strings_hidden.xml", "hidden_empty_description")
        listOf("文件夹", "搜索", "播放历史", "收藏").forEach { keyword ->
            assertTrue("中文空态说明缺少来源 $keyword：$zhDescription", zhDescription.contains(keyword))
        }
        listOf("folders", "search", "history", "favorites").forEach { keyword ->
            assertTrue("英文空态说明缺少来源 $keyword：$enDescription", enDescription.contains(keyword))
        }
        listOf("取消隐藏", "全部恢复", "点条目", "顶部").forEach { keyword ->
            assertFalse("中文空态说明不得指引空列表时不存在的操作「$keyword」：$zhDescription", zhDescription.contains(keyword))
        }
        listOf("Unhide", "top bar", "Tap").forEach { keyword ->
            assertFalse("英文空态说明不得指引空列表时不存在的操作「$keyword」：$enDescription", enDescription.contains(keyword))
        }
        assertTrue(stringResource("values/strings_hidden.xml", "hidden_undo") == "撤销")
        assertTrue(stringResource("values-en/strings_hidden.xml", "hidden_undo") == "Undo")
        assertTrue(resourceFile("values/strings_hidden.xml").readText().contains("<plurals name=\"hidden_undo_success\">"))
        assertTrue(resourceFile("values-en/strings_hidden.xml").readText().contains("<plurals name=\"hidden_undo_success\">"))
    }

    private fun assertHiddenScreenDeliversNotices(screen: String, screenCode: String) {
        assertTrue(
            "隐藏页必须经全局提示通道投递带「撤销」动作的提示，撤销动作调用 undoUnhide",
            screenCode.contains("LocalAppNoticeController.current") &&
                screenCode.contains("noticeController.post(") &&
                screenCode.contains("hiddenMediaNotice(") &&
                screenCode.contains("onUndo = { viewModel.undoUnhide() }") &&
                screenCode.contains("R.string.hidden_undo") &&
                screenCode.contains("AppNoticeAction(label = undoLabel, onAction = onUndo)"),
        )
        assertTrue(
            "隐藏页每次消息必须投递进程内唯一 id 防止同 id 去重吞掉提示",
            screen.contains("id = \"hidden-message-\${hiddenNoticeSequence.incrementAndGet()}\"") &&
                screenCode.contains("private val hiddenNoticeSequence = AtomicLong(0L)"),
        )
        assertFalse(
            "隐藏页不得保留自建 Snackbar 宿主、SnackbarHostState 或 showSnackbar",
            screenCode.contains("SnackbarHostState") ||
                screenCode.contains("AppSnackbarHost") ||
                screenCode.contains("showSnackbar("),
        )
        val dialogBlocks = KotlinSourceScanner.callBlocks(screen, "AppAlertDialog")
        assertEquals("隐藏页应保留唯一的全部恢复确认弹窗", 1, dialogBlocks.size)
        val dialogCode = KotlinSourceScanner.maskNonCode(dialogBlocks.single().text)
        listOf(
            "MaterialTheme.shapes.extraLarge",
            "appColors.",
            "MaterialTheme.typography",
        ).forEach { legacy ->
            assertFalse("隐藏页确认弹窗不得覆盖 legacy 外观：$legacy", dialogCode.contains(legacy))
        }
    }
}
