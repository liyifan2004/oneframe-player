/*
[INPUT]: 依赖 JUnit 4、kotlinx.coroutines（CancellationException、CoroutineScope、delay、runBlocking）、kotlinx.coroutines.flow.MutableStateFlow、util（AppLog、AppLogLevel、AppLogWriter）、test/testing.KotlinSourceScanner 与主源码 ui.components.UiAction、ui.notice（AppNotice、AppNoticeAction、AppNoticeText、AppNoticeBus）与各页消息映射
[OUTPUT]: 导出 UiActionConvergenceGateTest（UiAction 纯行为用例：目录/标签/首页/隐藏页消息映射到 AppNotice 保留语义且不携带动作，历史/收藏页无私有消息且经 undoRepository.perform 与 AppNotice/AppNoticeBus 投递、runUiAction 成功/失败日志/取消重抛、launchUiAction 忙碌闸门与 finally 释放；源码门禁：旧 AppUiMessage/AppUiUndoAction/resolveAppSnackbarText 已删除且不得回流、禁止目标 ViewModel/控制器新增私有取消 catch 模板、限制重复消息基类，共 4 个用例）
[POS]: test/ui/components 的 ENG-62 统一消息与异步动作收敛测试。锁定页面消息统一映射到 AppNotice 与统一异步执行器的行为及源码边界，防止旧双消息模型、try/catch CancellationException 模板与重复消息基类回流。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import com.liyifan.oneframe.R
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.folder.FolderMessage
import com.liyifan.oneframe.ui.hidden.HiddenMediaMessage
import com.liyifan.oneframe.ui.hidden.hiddenMediaNotice
import com.liyifan.oneframe.ui.home.HomeMessage
import com.liyifan.oneframe.ui.notice.AppNoticeAction
import com.liyifan.oneframe.ui.notice.AppNoticeText
import com.liyifan.oneframe.ui.tags.TagsMessage
import com.liyifan.oneframe.ui.tags.tagsMessageNotice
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
import com.liyifan.oneframe.ui.folder.toNotice as folderToNotice
import com.liyifan.oneframe.ui.home.toNotice as homeToNotice

class UiActionConvergenceGateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun codeOf(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .let { KotlinSourceScanner.maskNonCode(it.readText(Charsets.UTF_8)) }

    @Test
    fun page_messages_map_to_unified_model_preserving_semantics_and_undo_targets() {
        assertPageUsesPersistentUndoAndGlobalNotice("ui/favorites/FavoritesViewModel.kt", "FavoritesMessage")
        assertPageUsesPersistentUndoAndGlobalNotice("ui/history/HistoryViewModel.kt", "HistoryMessage")
        assertOtherPageMessagesMapToUnifiedModel()
    }

    private fun assertPageUsesPersistentUndoAndGlobalNotice(path: String, legacyMessageType: String) {
        val source = codeOf(path)
        assertFalse(
            "$path 不得再保留私有 $legacyMessageType 消息类型或旧消息映射",
            source.contains(legacyMessageType) || source.contains("toUiMessage("),
        )
        assertTrue(
            "$path 可逆操作经 undoRepository.perform 且提示经 AppNotice/AppNoticeBus 投递",
            source.contains("undoRepository.perform(") &&
                source.contains("captureUpdated(UndoTable.MEDIA_ITEMS") &&
                source.contains("AppNotice.plain(") &&
                source.contains("AppNoticeBus::post"),
        )
    }

    private fun assertOtherPageMessagesMapToUnifiedModel() {
        val folderNotice = FolderMessage.LocalizedInfo(
            resId = R.plurals.folder_hide_success_format,
            args = listOf(2),
            quantity = 2,
        ).folderToNotice(id = "folder-message-1")
        assertEquals("folder-message-1", folderNotice.id)
        assertEquals(
            AppNoticeText.Quantity(R.plurals.folder_hide_success_format, 2, listOf(2)),
            folderNotice.text,
        )
        assertNull("目录页可逆操作由撤销基座发全局提示，页面消息不携带动作", folderNotice.action)
        assertEquals(
            AppNoticeText.Plain("已导出播放列表"),
            FolderMessage.Info("已导出播放列表").folderToNotice(id = "folder-message-2").text,
        )

        val tagsNotFound = tagsMessageNotice(message = TagsMessage.NotFound, id = "tags-message-1")
        assertEquals(AppNoticeText.Resource(R.string.tags_error_not_found), tagsNotFound.text)
        assertNull("标签页失败消息不携带撤销动作", tagsNotFound.action)

        val homeFolder = HomeMessage(
            resId = R.string.home_delete_folder_success_format,
            args = listOf("F"),
        ).homeToNotice(id = "home-message-1", action = null)
        assertEquals(
            AppNoticeText.Resource(R.string.home_delete_folder_success_format, listOf("F")),
            homeFolder.text,
        )
        assertNull(homeFolder.action)
        assertEquals(AppNoticeText.Plain("done"), HomeMessage(rawText = "done").homeToNotice("home-2").text)
        val homePlural = HomeMessage(
            resId = R.plurals.home_expand_success_format,
            args = listOf("F", 3),
            quantity = 3,
        ).homeToNotice(id = "home-3", action = AppNoticeAction("撤销") {})
        assertEquals(
            AppNoticeText.Quantity(R.plurals.home_expand_success_format, 3, listOf("F", 3)),
            homePlural.text,
        )
        assertEquals("撤销", homePlural.action?.label)

        val hidden = hiddenMediaNotice(
            message = HiddenMediaMessage(
                resId = R.string.hidden_unhide_failed,
                args = listOf("X"),
            ),
            id = "hidden-message-1",
        )
        assertEquals(AppNoticeText.Resource(R.string.hidden_unhide_failed, listOf("X")), hidden.text)
        assertNull("隐藏页消息不携带撤销动作", hidden.action)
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
        val allPaths = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .map { file -> KotlinSourceScanner.relativePath(file, mainJavaDir) }
            .toSet()
        assertFalse("旧消息模型 AppUiMessage.kt 已删除，不得回流", "ui/components/AppUiMessage.kt" in allPaths)
        val sharedNotice = codeOf("ui/notice/AppNotice.kt")
        assertTrue(
            "唯一消息模型 AppNotice 必须提供文本/资源/复数来源与可选动作",
            sharedNotice.contains("sealed interface AppNoticeText") &&
                sharedNotice.contains("data class Plain(") &&
                sharedNotice.contains("data class Resource(") &&
                sharedNotice.contains("data class Quantity(") &&
                sharedNotice.contains("data class AppNoticeAction(") &&
                sharedNotice.contains("fun resource(") &&
                sharedNotice.contains("fun plural("),
        )
        val retiredMessageTokens = listOf(
            "AppUiMessage",
            "AppUiUndoAction",
            "toUiMessage(",
            "resolveAppSnackbarText(",
            "asComposableText(",
        )
        KotlinSourceScanner.kotlinSources(mainJavaDir)
            .filter { file -> KotlinSourceScanner.relativePath(file, mainJavaDir).startsWith("ui/") }
            .forEach { file ->
                val relative = KotlinSourceScanner.relativePath(file, mainJavaDir)
                val code = KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
                retiredMessageTokens.forEach { token ->
                    assertFalse(
                        "$relative 不得再引用已删除的旧消息模型符号：$token",
                        code.contains(token),
                    )
                }
            }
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
            "ui/search/SearchScreen.kt",
            "ui/folder/FolderMessages.kt",
            "ui/tags/TagsFeedback.kt",
            "ui/home/HomeViewModel.kt",
            "ui/hidden/HiddenMediaScreen.kt",
        ).forEach { path ->
            val code = codeOf(path)
            assertTrue(
                "$path 必须把页面消息映射为 AppNotice 全局提示模型",
                code.contains("AppNotice") &&
                    (code.contains("AppNotice.") || code.contains("AppNotice(") || code.contains("AppNoticeText.")),
            )
        }

        val allowedMessageTypes = setOf(
            "SearchMessage",
            "FolderMessage",
            "TagsMessage",
        )
        val sealedMessage = Regex("""sealed\s+interface\s+(\w*Message)\b""")
        val newMessageTypes = KotlinSourceScanner.kotlinSources(mainJavaDir).flatMap { file ->
            val relative = KotlinSourceScanner.relativePath(file, mainJavaDir)
            if (!relative.startsWith("ui/")) return@flatMap emptyList()
            val code = KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
            sealedMessage.findAll(code).map { it.groupValues[1] to relative }.toList()
        }.filter { (name, _) -> name !in allowedMessageTypes }
        assertTrue(
            "不得再新增私有消息 sealed interface 基类，请映射到 AppNotice：\n" +
                newMessageTypes.joinToString("\n") { (name, path) -> "$path: $name" },
            newMessageTypes.isEmpty(),
        )
    }
}
