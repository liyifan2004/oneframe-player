/*
[INPUT]: 依赖 JUnit 4、kotlinx.coroutines（CancellationException、CoroutineScope、delay、runBlocking）、kotlinx.coroutines.flow.MutableStateFlow、util（AppLog、AppLogLevel、AppLogWriter）、test/testing.KotlinSourceScanner 与主源码 ui.components（AppUiMessage、UiAction）及各页消息映射
[OUTPUT]: 导出 UiActionConvergenceGateTest（AppUiMessage/UiAction 纯行为用例：消息映射保留语义与撤销目标、runUiAction 成功/失败日志/取消重抛、launchUiAction 忙碌闸门与 finally 释放；源码门禁：禁止目标 ViewModel/控制器新增私有取消 catch 模板、限制重复消息基类并锁定各页 toUiMessage 映射，共 4 个用例）
[POS]: test/ui/components 的 ENG-62 统一消息与异步动作收敛测试。锁定一次性消息薄映射与统一异步执行器的行为及源码边界，防止 try/catch CancellationException 模板与重复消息基类回流。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import com.liyifan.oneframe.R
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.favorites.FavoritesMessage
import com.liyifan.oneframe.ui.folder.FolderMessage
import com.liyifan.oneframe.ui.hidden.HiddenMediaMessage
import com.liyifan.oneframe.ui.history.HistoryMessage
import com.liyifan.oneframe.ui.home.HomeMessage
import com.liyifan.oneframe.ui.home.HomeUndoAction
import com.liyifan.oneframe.ui.search.SearchMessage
import com.liyifan.oneframe.ui.tags.TagsMessage
import com.liyifan.oneframe.util.AppLog
import com.liyifan.oneframe.util.AppLogLevel
import com.liyifan.oneframe.util.AppLogWriter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import com.liyifan.oneframe.ui.favorites.toUiMessage as favoritesToUiMessage
import com.liyifan.oneframe.ui.folder.toUiMessage as folderToUiMessage
import com.liyifan.oneframe.ui.hidden.toUiMessage as hiddenToUiMessage
import com.liyifan.oneframe.ui.history.toUiMessage as historyToUiMessage
import com.liyifan.oneframe.ui.home.toUiMessage as homeToUiMessage
import com.liyifan.oneframe.ui.search.toUiMessage as searchToUiMessage
import com.liyifan.oneframe.ui.tags.toUiMessage as tagsToUiMessage

class UiActionConvergenceGateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun codeOf(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .let { KotlinSourceScanner.maskNonCode(it.readText(Charsets.UTF_8)) }

    @Test
    fun page_messages_map_to_unified_model_preserving_semantics_and_undo_targets() {
        val removed = FavoritesMessage.Removed(mediaId = 7L, title = "A").favoritesToUiMessage()
        assertEquals(R.string.favorites_message_removed, removed.resId)
        assertTrue(removed.undoable)
        assertEquals("REMOVE", removed.undoAction?.kind)
        assertEquals(listOf(7L), removed.undoAction?.targets)

        val batch = FavoritesMessage.RemovedBatch(listOf(1L, 2L)).favoritesToUiMessage()
        assertEquals(2, batch.quantity)
        assertEquals(listOf(1L, 2L), batch.undoAction?.targets)
        assertFalse(FavoritesMessage.RemoveFailed.favoritesToUiMessage().undoable)

        val folderInfo = FolderMessage.LocalizedInfo(
            resId = R.plurals.folder_hide_success_format,
            args = listOf(2),
            quantity = 2,
        ).folderToUiMessage()
        assertFalse("目录页可逆操作由撤销基座发全局提示，页面消息不再携带撤销动作", folderInfo.undoable)
        assertNull(folderInfo.undoAction)
        assertEquals(2, folderInfo.quantity)
        assertFalse(FolderMessage.LocalizedInfo(R.string.folder_favorite_failed).folderToUiMessage().undoable)

        val searchHidden = SearchMessage.Hidden("Clip", 3L).searchToUiMessage()
        assertEquals(R.string.search_message_hidden_format, searchHidden.resId)
        assertEquals(listOf(3L), searchHidden.undoAction?.targets)
        val searchHistory = SearchMessage.HistoryRemoved("alpha").searchToUiMessage()
        assertEquals("alpha", searchHistory.undoAction?.targetText)
        assertFalse(SearchMessage.UndoFailed.searchToUiMessage().undoable)

        val tagsDeleted = TagsMessage.Deleted("Tag", 5L).tagsToUiMessage()
        assertEquals(listOf(5L), tagsDeleted.undoAction?.targets)
        assertFalse(TagsMessage.NotFound.tagsToUiMessage().undoable)

        val historyUndo = HistoryMessage.LocalizedUndoable(
            resId = R.string.history_message_hidden_format,
            args = listOf("Clip"),
            undoMediaId = 9L,
        ).historyToUiMessage()
        assertEquals(listOf(9L), historyUndo.undoAction?.targets)
        assertFalse(HistoryMessage.Info("ok").historyToUiMessage().undoable)

        val homeFolder = HomeMessage(
            resId = R.string.home_delete_folder_success_format,
            args = listOf("F"),
            undoable = true,
            undoAction = HomeUndoAction.RESTORE_FOLDER,
            undoFolderId = 11L,
        ).homeToUiMessage()
        assertEquals("RESTORE_FOLDER", homeFolder.undoAction?.kind)
        assertEquals(listOf(11L), homeFolder.undoAction?.targets)
        assertEquals("done", HomeMessage(rawText = "done").homeToUiMessage().text)

        val hidden = HiddenMediaMessage(
            resId = R.string.hidden_unhide_success,
            args = listOf("X"),
            undoable = true,
        ).hiddenToUiMessage()
        assertTrue(hidden.undoable)
        assertEquals("X", hidden.args.first())
    }

    @Test
    fun run_ui_action_wraps_success_logs_failure_and_rethrows_cancellation() = runBlocking {
        val entries = mutableListOf<Triple<String, String, Throwable?>>()
        AppLog.installWriterForTest(
            AppLogWriter { level, tag, message, throwable ->
                if (level == AppLogLevel.WARN) {
                    entries += Triple(tag, message, throwable)
                }
            },
        )
        try {
            val success = runUiAction("UiActionTest", "ok", detail = { "id=1" }) { 42 }
            assertTrue(success.isSuccess)
            assertEquals(42, success.value)

            val error = IllegalStateException("boom")
            val failure = runUiAction<String>("UiActionTest", "fail", detail = { "id=2" }) { throw error }
            assertTrue(failure.isFailure)
            assertTrue(failure.error === error)
            assertTrue(
                "失败必须记录操作名与原始异常",
                entries.any { entry ->
                    entry.second.contains("fail") &&
                        entry.second.contains("id=2") &&
                        entry.third === error
                },
            )

            var cancelled = false
            try {
                runUiAction("UiActionTest", "cancel") {
                    throw CancellationException("stop")
                }
            } catch (cancellation: CancellationException) {
                cancelled = cancellation.message == "stop"
            }
            assertTrue("取消异常必须原样重抛", cancelled)
            assertFalse(
                "取消不得记录失败日志",
                entries.any { entry -> entry.second.contains("cancel") },
            )
        } finally {
            AppLog.installWriterForTest(null)
        }
    }

    @Test
    fun launch_ui_action_enforces_busy_gate_and_releases_on_finally() = runBlocking {
        val busy = MutableStateFlow(false)
        var started = 0
        var finished = false
        val job = launchUiAction(
            tag = "UiActionTest",
            action = "busy",
            busy = busy,
            onFinally = { finished = true },
        ) {
            started += 1
            delay(10)
        }
        assertNotNull("空闲时应启动任务", job)
        assertNull(
            "忙碌闸门不得重复启动",
            launchUiAction(tag = "UiActionTest", action = "busy", busy = busy) { started += 1 },
        )
        job?.join()
        assertFalse("完成后忙碌态必须释放", busy.value)
        assertTrue("finally 清理必须执行", finished)
        assertEquals(1, started)
    }

    @Test
    fun viewmodels_use_shared_runner_and_messages_map_without_private_cancellation_catch_or_new_base_types() {
        val sharedMessage = codeOf("ui/components/AppUiMessage.kt")
        assertTrue(
            "AppUiMessage 必须提供统一消息模型、撤销动作、文本/资源解析与共享 Snackbar 映射",
            sharedMessage.contains("data class AppUiMessage(") &&
                sharedMessage.contains("data class AppUiUndoAction(") &&
                sharedMessage.contains("fun AppUiMessage.resolveText(") &&
                sharedMessage.contains("resolveAppSnackbarText(") &&
                sharedMessage.contains("fun AppUiMessage.toAppUndoSnackbarMessage(") &&
                sharedMessage.contains("fun AppUiMessage.asComposableText("),
        )
        val sharedAction = codeOf("ui/components/UiAction.kt")
        assertTrue(
            "UiAction 必须统一取消重抛、AppLog 失败记录、结果映射与忙碌闸门",
            sharedAction.contains("suspend fun <T> runUiAction(") &&
                sharedAction.contains("fun <T> CoroutineScope.launchUiAction(") &&
                sharedAction.contains("catch (cancellation: CancellationException)") &&
                sharedAction.contains("throw cancellation") &&
                sharedAction.contains("AppLog.failure(tag, action, error, detail())") &&
                sharedAction.contains("busy.compareAndSet(") &&
                sharedAction.contains("onFinally()"),
        )

        val migratedOwners = listOf(
            "ui/favorites/FavoritesViewModel.kt",
            "ui/search/SearchViewModel.kt",
            "ui/folder/FolderViewModel.kt",
            "ui/folder/FolderTagController.kt",
            "ui/folder/FolderTitleController.kt",
            "ui/tags/TagsViewModel.kt",
            "ui/history/HistoryViewModel.kt",
            "ui/home/HomeViewModel.kt",
            "ui/hidden/HiddenMediaViewModel.kt",
        )
        val privateCancellationCatch = Regex(
            """catch\s*\(\s*\w+\s*:\s*CancellationException\s*\)""",
        )
        migratedOwners.forEach { path ->
            val code = codeOf(path)
            assertFalse(
                "$path 不得再保留私有 CancellationException catch 模板",
                privateCancellationCatch.containsMatchIn(code),
            )
            assertTrue(
                "$path 必须复用 runUiAction 或 launchUiAction",
                code.contains("runUiAction(") || code.contains("launchUiAction("),
            )
        }

        listOf(
            "ui/favorites/FavoritesViewModel.kt",
            "ui/search/SearchScreen.kt",
            "ui/folder/FolderUiState.kt",
            "ui/tags/TagsFeedback.kt",
            "ui/history/HistoryMessages.kt",
            "ui/home/HomeViewModel.kt",
            "ui/hidden/HiddenMediaViewModel.kt",
        ).forEach { path ->
            val code = codeOf(path)
            assertTrue(
                "$path 必须声明 toUiMessage 薄映射到统一消息模型",
                code.contains("toUiMessage(") && code.contains("AppUiMessage"),
            )
        }

        val allowedMessageTypes = setOf(
            "FavoritesMessage",
            "SearchMessage",
            "FolderMessage",
            "TagsMessage",
            "HistoryMessage",
            "AppUndoSnackbarMessage",
        )
        val sealedMessage = Regex("""sealed\s+interface\s+(\w*Message)\b""")
        val newMessageTypes = KotlinSourceScanner.kotlinSources(mainJavaDir).flatMap { file ->
            val relative = KotlinSourceScanner.relativePath(file, mainJavaDir)
            if (!relative.startsWith("ui/")) return@flatMap emptyList()
            val code = KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
            sealedMessage.findAll(code).map { it.groupValues[1] to relative }.toList()
        }.filter { (name, _) -> name !in allowedMessageTypes }
        assertTrue(
            "不得再新增私有消息 sealed interface 基类，请映射到 AppUiMessage：\n" +
                newMessageTypes.joinToString("\n") { (name, path) -> "$path: $name" },
            newMessageTypes.isEmpty(),
        )
    }
}
