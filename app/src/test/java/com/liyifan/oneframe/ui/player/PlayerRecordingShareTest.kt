/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；依赖主源码 ui.player（isRecordingShareable、decideRecordingResultPresentation、RecordingResultPresentation）与 recording.ScreenRecordingOutcome/ScreenRecordingState
[OUTPUT]: 导出 PlayerRecordingShareTest（录屏保存结果可分享纯规则、结果反馈投递分流纯规则、结果分享 URI 透传、全局提示分享动作与失败 DANGER 提示接线、多分段 ACTION_SEND_MULTIPLE 分享门禁、应用专属目录 FileProvider 分享路径与中英资源门禁，6 个用例）
[POS]: test/ui/player 的录屏完成下一步分享门禁测试。锁定已保存录屏结果携带 content:// URI 并在播放页经全局 AppNotice 提供分享动作只提示一次、失败结果投递 DANGER 提示、其余回退 HUD，分享走应用内主动启动守卫的 chooser 语义。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import com.liyifan.oneframe.recording.ScreenRecordingOutcome
import com.liyifan.oneframe.recording.ScreenRecordingState
import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

private fun assertSourceAll(label: String, source: String, vararg tokens: String) {
    val missing = tokens.filterNot(source::contains)
    assertTrue("$label：缺少 $missing", missing.isEmpty())
}

private fun assertSourceNone(label: String, source: String, vararg tokens: String) {
    val found = tokens.filter(source::contains)
    assertTrue("$label：不应出现 $found", found.isEmpty())
}

class PlayerRecordingShareTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun rawSource(relativePath: String): String {
        val file = File(mainJavaDir, "com/liyifan/oneframe/$relativePath")
        assertTrue("找不到源码：$relativePath", file.isFile)
        return file.readText(Charsets.UTF_8)
    }

    private fun source(relativePath: String): String = KotlinSourceScanner.maskNonCode(rawSource(relativePath))

    private fun resDir(): File {
        val candidates = listOf(
            File(workingDir, "src/main/res"),
            File(workingDir, "app/src/main/res"),
        )
        return candidates.firstOrNull { File(it, "values").isDirectory && File(it, "values-en").isDirectory }
            ?: error("找不到 res 目录：${workingDir.absolutePath}")
    }

    @Test
    fun only_saved_results_with_share_uris_are_shareable() {
        assertTrue(
            isRecordingShareable(
                ScreenRecordingOutcome.SAVED,
                listOf("content://media/external/video/media/1"),
            ),
        )
        assertTrue(
            isRecordingShareable(
                ScreenRecordingOutcome.SAVED_APP_STORAGE,
                listOf("content://com.liyifan.oneframe.fileprovider/recordings/OneFrame_1.mp4"),
            ),
        )
        assertFalse(isRecordingShareable(ScreenRecordingOutcome.SAVED, emptyList()))
        assertFalse(isRecordingShareable(ScreenRecordingOutcome.SAVED, listOf("  ")))
        assertFalse(isRecordingShareable(ScreenRecordingOutcome.STARTED, listOf("content://media/1")))
        assertFalse(isRecordingShareable(ScreenRecordingOutcome.FAILED, listOf("content://media/1")))
        assertFalse(isRecordingShareable(ScreenRecordingOutcome.PERMISSION_DENIED, listOf("content://media/1")))
    }

    @Test
    fun recording_result_carries_and_publishes_share_uris() {
        val state = source("recording/ScreenRecordingState.kt")
        assertTrue(
            "ScreenRecordingResult 必须携带 shareUris 且 publishOutcome 默认透传",
            state.contains("val shareUris: List<String> = emptyList()") &&
                state.contains("shareUris: List<String> = emptyList(),") &&
                state.contains("shareUris = shareUris,"),
        )
        ScreenRecordingState.publishOutcome(
            outcome = ScreenRecordingOutcome.SAVED,
            segmentCount = 2,
            shareUris = listOf("content://media/external/video/media/1", "content://media/external/video/media/2"),
        )
        val published = ScreenRecordingState.result.value
        assertEquals(
            listOf("content://media/external/video/media/1", "content://media/external/video/media/2"),
            published?.shareUris,
        )
        val service = source("recording/ScreenRecordingService.kt")
        val serviceRaw = rawSource("recording/ScreenRecordingService.kt")
        assertTrue(
            "录屏服务保存分段后收集 MediaStore URI 并为应用专属目录生成 FileProvider URI",
            service.contains("savedShareUris.clear()") &&
                service.contains("target.mediaStoreUri?.toString()?.let { savedShareUris += it }") &&
                service.contains("FileProvider.getUriForFile(") &&
                serviceRaw.contains("\"\$packageName.fileprovider\"") &&
                service.contains("shareUris = if (totalSaved > 0) savedShareUris.toList() else emptyList()"),
        )
        val paths = File(resDir(), "xml/update_file_paths.xml").readText(Charsets.UTF_8)
        assertTrue(
            "FileProvider 路径必须暴露应用专属 Movies/OneFrame 录屏目录",
            paths.contains("<external-files-path") &&
                paths.contains("Movies/OneFrame/"),
        )
    }

    @Test
    fun recording_result_presentation_routes_share_failure_and_hud() {
        assertEquals(
            RecordingResultPresentation.SHARE_NOTICE,
            decideRecordingResultPresentation(
                outcome = ScreenRecordingOutcome.SAVED,
                shareUris = listOf("content://media/1"),
                canShare = true,
            ),
        )
        assertEquals(
            RecordingResultPresentation.HUD,
            decideRecordingResultPresentation(
                outcome = ScreenRecordingOutcome.SAVED,
                shareUris = listOf("content://media/1"),
                canShare = false,
            ),
        )
        assertEquals(
            RecordingResultPresentation.FAILURE_NOTICE,
            decideRecordingResultPresentation(
                outcome = ScreenRecordingOutcome.FAILED,
                shareUris = listOf("content://media/1"),
                canShare = true,
            ),
        )
        assertEquals(
            RecordingResultPresentation.FAILURE_NOTICE,
            decideRecordingResultPresentation(
                outcome = ScreenRecordingOutcome.PERMISSION_DENIED,
                shareUris = emptyList(),
                canShare = true,
            ),
        )
        assertEquals(
            RecordingResultPresentation.HUD,
            decideRecordingResultPresentation(
                outcome = ScreenRecordingOutcome.STARTED,
                shareUris = emptyList(),
                canShare = true,
            ),
        )
        assertEquals(
            RecordingResultPresentation.HUD,
            decideRecordingResultPresentation(
                outcome = ScreenRecordingOutcome.SAVED,
                shareUris = emptyList(),
                canShare = true,
            ),
        )
    }

    @Test
    fun recording_result_effect_posts_share_and_failure_notices_to_global_controller() {
        val recording = source("ui/player/PlayerScreenRecording.kt")
        val recordingRaw = rawSource("ui/player/PlayerScreenRecording.kt")
        val effect = recording.substringAfter("internal fun rememberScreenRecordingResultEffect")
        val post = recording.substringAfter("private fun postRecordingResult")
        assertSourceAll(
            "结果副作用经全局提示控制器投递且不再接收 SnackbarHostState",
            effect,
            "LocalAppNoticeController.current",
            "onShareRecording: ((List<String>) -> Unit)? = null",
            "postRecordingResult(",
        )
        assertSourceNone(
            "结果副作用不得保留 Snackbar 宿主与顶掉提示调用",
            effect,
            "SnackbarHostState",
            "AppSnackbarHost",
            "showSnackbar(",
            "currentSnackbarData",
            "SnackbarDuration",
        )
        assertSourceAll(
            "可分享保存结果经唯一序号 id 的全局 AppNotice 提供分享动作并回传分段 URI",
            post,
            "decideRecordingResultPresentation(",
            "RecordingResultPresentation.SHARE_NOTICE",
            "nextPlayerNoticeId(",
            "action = AppNoticeAction(label = sink.shareActionLabel) { handler(shareUris) }",
            "noticeController.post(",
        )
        assertTrue(
            "可分享保存结果提示 id 使用 player-recording-share 序号前缀",
            recordingRaw.contains("nextPlayerNoticeId(\"player-recording-share\""),
        )
        assertSourceAll(
            "失败类录屏结果投递 DANGER 语气全局提示",
            post,
            "RecordingResultPresentation.FAILURE_NOTICE",
            "tone = AppNoticeTone.DANGER",
            "nextPlayerNoticeId(",
        )
        assertTrue(
            "失败类结果提示 id 使用 player-recording-failure 序号前缀",
            recordingRaw.contains("nextPlayerNoticeId(\"player-recording-failure\""),
        )
        assertTrue(
            "非分享且非失败结果仍回退 HUD 展示",
            post.contains("RecordingResultPresentation.HUD -> showHud(PlayerHud(AppIcons.Videocam, text))"),
        )
        assertRecordingShareHandlerWiring()
    }

    private fun assertRecordingShareHandlerWiring() {
        val screen = source("ui/player/PlayerScreen.kt")
        assertSourceAll(
            "PlayerScreen 接入录屏结果副作用且不再传递 SnackbarHostState",
            screen,
            "rememberScreenRecordingResultEffect(",
            "onShareRecording = onShareRecording,",
            "shareRecordedVideos(",
            "scope = captureScope,",
        )
        assertSourceNone("PlayerScreen 不得持有 snackbarHostState", screen, "snackbarHostState")
        val callbacks = source("ui/player/PlayerScreenMediaCallbacks.kt")
        val shareBlock = callbacks
            .substringAfter("internal fun shareRecordedVideos(")
            .substringBefore("internal fun sharePlaybackPosition(")
        assertSourceAll(
            "shareRecordedVideos 经协程调用多文件分享并使用 video/mp4 MIME 与分享主题资源",
            shareBlock,
            ".launch {",
            "launchShareMediaFiles(",
            "ScreenRecordingPolicy.MIME_TYPE",
            "R.string.player_record_screen_share_subject",
            "R.string.player_hud_share_failed_open",
        )
    }

    @Test
    fun multi_segment_share_uses_send_multiple_and_app_initiated_guard() {
        val actions = source("ui/player/PlayerMediaFileActions.kt")
        val block = actions
            .substringAfter("internal suspend fun launchShareMediaFiles(")
            .substringBefore("internal suspend fun launchOpenMediaExternally(")
        assertTrue(
            "单分段复用 ACTION_SEND，多分段使用 ACTION_SEND_MULTIPLE 与 ClipData 授权",
            actions.contains("internal suspend fun launchShareMediaFiles(") &&
                block.contains("launchShareMediaFileWithUri(") &&
                block.contains("Intent.ACTION_SEND_MULTIPLE") &&
                block.contains("putParcelableArrayListExtra(Intent.EXTRA_STREAM") &&
                block.contains("ClipData.newRawUri(") &&
                block.contains("Intent.FLAG_GRANT_READ_URI_PERMISSION"),
        )
        assertTrue(
            "多分段分享同样经 resolveShareableMediaUri 净化并走应用内主动启动守卫 chooser",
            block.contains("resolveShareableMediaUri(context, uri)") &&
                block.contains("markAppInitiatedExternalIntent(") &&
                block.contains("startChooser(") &&
                actions.contains("launchAppInitiatedExternalActivity(suppressPause = false)") &&
                !block.contains("Uri.fromFile("),
        )
    }

    @Test
    fun recording_share_resources_exist_in_both_locales() {
        val resDir = resDir()
        val zh = File(resDir, "values/strings_player.xml").readText(Charsets.UTF_8)
        val en = File(resDir, "values-en/strings_player.xml").readText(Charsets.UTF_8)
        listOf(
            "player_record_screen_share_action",
            "player_record_screen_share_subject",
        ).forEach { key ->
            assertTrue("中文缺少 $key", zh.contains("name=\"$key\""))
            assertTrue("英文缺少 $key", en.contains("name=\"$key\""))
        }
    }
}
