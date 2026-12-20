/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；依赖主源码 ui.hidden（HiddenMediaMessage、hiddenMediaNotice、hiddenMediaNoticeTone）、ui.notice（AppNoticeText、AppNoticeTone）与 R 资源；读取 HiddenMediaScreen.kt、HiddenMediaViewModel.kt 与中英 strings_hidden.xml
[OUTPUT]: 导出 HiddenMediaUndoTest（消息到全局提示的资源/复数/危险语气映射用例、ViewModel 可逆数据层调用与无内存撤销源码门禁、页面经全局提示通道投递且无 Snackbar 宿主与撤销接线源码门禁、中英资源键集与空态纯来源说明文案校验，共 4 个用例）
[POS]: test/ui/hidden 的隐藏媒体提示与空态文案纯 JVM 测试。锁定隐藏页只经数据层 setHiddenReversible / setHiddenBatchReversible 写入、成功提示与撤销由撤销基座全局发出、页面仅经 LocalAppNoticeController 投递不可撤销失败消息且无自建 Snackbar，并检查全部恢复确认弹窗沿用默认外观、中英资源接线与空态说明只列来源。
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

    private fun parseResource(relativePath: String): org.w3c.dom.Document = DocumentBuilderFactory.newInstance()
        .newDocumentBuilder()
        .parse(resourceFile(relativePath))

    private fun stringResource(relativePath: String, name: String): String {
        val nodes = parseResource(relativePath).getElementsByTagName("string")
        for (index in 0 until nodes.length) {
            val element = nodes.item(index) as Element
            if (element.getAttribute("name") == name) return element.textContent.trim()
        }
        error("$relativePath 缺少 $name")
    }
    private fun resourceKeys(relativePath: String): Set<String> {
        val document = parseResource(relativePath)
        return listOf("string", "plurals").flatMap { tag ->
            val nodes = document.getElementsByTagName(tag)
            (0 until nodes.length).map { index -> (nodes.item(index) as Element).getAttribute("name") }
        }.toSet()
    }

    @Test
    fun hidden_messages_map_to_notices_with_unique_ids_and_danger_failures() {
        val failed = hiddenMediaNotice(
            message = HiddenMediaMessage(R.string.hidden_unhide_failed),
            id = "hidden-message-1",
        )
        assertEquals("hidden-message-1", failed.id)
        assertEquals(AppNoticeText.Resource(R.string.hidden_unhide_failed), failed.text)
        assertEquals(AppNoticeTone.DANGER, failed.tone)
        assertNull("隐藏页消息不提供动作", failed.action)

        val allFailed = hiddenMediaNotice(
            message = HiddenMediaMessage(R.string.hidden_unhide_all_failed),
            id = "hidden-message-2",
        )
        assertEquals("hidden-message-2", allFailed.id)
        assertEquals(AppNoticeText.Resource(R.string.hidden_unhide_all_failed), allFailed.text)
        assertEquals(AppNoticeTone.DANGER, allFailed.tone)
        assertNull(allFailed.action)

        listOf(
            R.string.hidden_unhide_failed,
            R.string.hidden_unhide_all_failed,
        ).forEach { resId ->
            assertEquals(
                "失败消息必须使用危险语气：$resId",
                AppNoticeTone.DANGER,
                hiddenMediaNoticeTone(HiddenMediaMessage(resId)),
            )
        }
    }

    @Test
    fun hidden_message_maps_to_resource_or_plural_notice_without_undo_action() {
        val resourceNotice = hiddenMediaNotice(
            message = HiddenMediaMessage(
                resId = R.string.hidden_unhide_failed,
                args = listOf("x"),
            ),
            id = "hidden-message-3",
        )
        assertEquals(
            AppNoticeText.Resource(R.string.hidden_unhide_failed, listOf("x")),
            resourceNotice.text,
        )
        assertNull("隐藏页失败消息不得携带撤销动作", resourceNotice.action)

        val pluralNotice = hiddenMediaNotice(
            message = HiddenMediaMessage(
                resId = R.string.hidden_unhide_failed,
                args = listOf("x"),
                quantity = 1,
            ),
            id = "hidden-message-4",
        )
        assertEquals(
            AppNoticeText.Quantity(R.string.hidden_unhide_failed, 1, listOf("x")),
            pluralNotice.text,
        )
        assertNull("隐藏页失败消息不得携带撤销动作", pluralNotice.action)
    }

    @Test
    fun hidden_viewmodel_uses_reversible_repository_without_in_memory_undo() {
        val viewModelCode = KotlinSourceScanner.maskNonCode(
            source("ui/hidden/HiddenMediaViewModel.kt"),
        )
        assertTrue(
            "ViewModel 必须经数据层可逆方法取消隐藏与全部恢复",
            viewModelCode.contains("setHiddenReversible(") &&
                viewModelCode.contains("setHiddenBatchReversible("),
        )
        assertTrue(
            "ViewModel 必须保留不可撤销失败消息资源",
            viewModelCode.contains("R.string.hidden_unhide_failed") &&
                viewModelCode.contains("R.string.hidden_unhide_all_failed"),
        )
        listOf(
            "HiddenMediaUndoStore",
            "HiddenMediaUndoSnapshot",
            "undoUnhide",
            "resolveHiddenUndoResult",
            "HiddenUndoResult",
            "undoStore",
            "undoable",
        ).forEach { token ->
            assertFalse(
                "ViewModel 不得保留页面内存撤销成员：$token",
                viewModelCode.contains(token),
            )
        }
    }

    @Test
    fun hidden_screen_delivers_notices_without_snackbar_or_undo_wiring() {
        val screen = source("ui/hidden/HiddenMediaScreen.kt")
        val screenCode = KotlinSourceScanner.maskNonCode(screen)
        assertFalse(
            "隐藏页不得自建 Snackbar 宿主或保留撤销动作接线",
            screenCode.contains("SnackbarHostState") ||
                screenCode.contains("showSnackbar") ||
                screenCode.contains("AppSnackbarHost") ||
                screenCode.contains("snackbarHost") ||
                screenCode.contains("undoUnhide") ||
                screenCode.contains("HiddenMediaUndoStore") ||
                screenCode.contains("AppNoticeAction"),
        )
        assertTrue(
            "隐藏页必须经全局提示通道投递失败消息",
            screenCode.contains("LocalAppNoticeController.current") &&
                screenCode.contains("noticeController.post(") &&
                screenCode.contains("hiddenMediaNotice("),
        )
        assertTrue(
            "隐藏页每次消息必须投递进程内唯一 id 防止同 id 去重吞掉提示",
            screen.contains("id = \"hidden-message-\${hiddenNoticeSequence.incrementAndGet()}\"") &&
                screenCode.contains("private val hiddenNoticeSequence = AtomicLong(0L)"),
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

    @Test
    fun hidden_resources_are_localized_consistent_and_empty_copy_lists_sources_only() {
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

        assertEquals(
            "中英隐藏页资源键集必须一致",
            resourceKeys("values/strings_hidden.xml"),
            resourceKeys("values-en/strings_hidden.xml"),
        )
        val removedKeys = listOf(
            "hidden_undo",
            "hidden_undo_failed",
            "hidden_undo_success",
            "hidden_unhide_success",
            "hidden_unhide_all_success",
            "hidden_unhide_all_partial_format",
        )
        val zhKeys = resourceKeys("values/strings_hidden.xml")
        removedKeys.forEach { key ->
            assertFalse("隐藏页已移除内存撤销提示，不得保留资源 $key", key in zhKeys)
        }
        listOf(
            "hidden_unhide_all_confirm_title",
            "hidden_unhide_all_confirm_message",
            "hidden_unhide_all_confirm",
        ).forEach { key ->
            assertTrue("全部恢复确认弹窗必须保留资源 $key", key in zhKeys)
        }
    }
}
