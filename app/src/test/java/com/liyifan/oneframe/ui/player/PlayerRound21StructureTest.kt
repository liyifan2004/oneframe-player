/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；依赖主源码 MainActivity.buildStartupContentState 与 domain（AppAppearance、AppThemeMode、AppAccentId）；读取 ui/player、MainActivity.kt 与中英 strings_player.xml
[OUTPUT]: 导出 PlayerRound21StructureTest（移除当前媒体弹窗进行中状态、防重复提交与可逆移除路径门禁、播放器文案分隔符模板化、录屏弹窗焦点经调用点 rememberFocusReturnOnDismiss 归还可见主播放键、配置重建首帧主题读取内存设置与启动状态纯规则）
[POS]: test/ui/player 的第二十一轮验收结构门禁。经词法遮蔽锁定移除弹窗进度态、可见焦点归还、分隔符资源化与启动主题缓存刷新。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import com.liyifan.oneframe.buildStartupContentState
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlayerRound21StructureTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun rawSource(relativePath: String): String {
        if (relativePath == "ui/player/PlayerScreenLayout.kt") {
            return KotlinSourceScanner.playerScreenLayoutSource(mainJavaDir, mask = false)
        }
        val file = File(mainJavaDir, "com/liyifan/oneframe/$relativePath")
        assertTrue("找不到源码：$relativePath", file.isFile)
        return file.readText(Charsets.UTF_8)
    }

    private fun source(relativePath: String): String = KotlinSourceScanner.maskNonCode(rawSource(relativePath))

    private fun resolveResDir(): File {
        val candidates = listOf(
            File(workingDir, "src/main/res"),
            File(workingDir, "app/src/main/res"),
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: throw AssertionError("找不到 res 目录：${workingDir.absolutePath}")
    }

    private fun strings(localeDir: String): String = File(resolveResDir(), "$localeDir/strings_player.xml").readText(Charsets.UTF_8)

    @Test
    fun remove_current_media_dialog_has_removing_state_and_dedupes_submission() {
        val stateViews = source("ui/player/PlayerStateViews.kt")
        val dialog = stateViews.substringAfter("internal fun RemoveCurrentMediaDialog")
            .substringBefore("fun PlayerErrorContent")
        assertTrue(
            "移除确认弹窗接收 removing 状态并显示「正在移除…」",
            dialog.contains("removing: Boolean = false") &&
                dialog.contains("R.string.player_error_remove_in_progress") &&
                dialog.contains("R.string.player_error_remove_in_progress_state"),
        )
        assertTrue(
            "移除进行中禁用确认与取消按钮并忽略关闭确认",
            dialog.contains("onDismissRequest = { if (!removing) onDismiss() }") &&
                dialog.contains("enabled = !removing") &&
                dialog.contains("onClick = { if (!removing) onConfirm() }") &&
                dialog.contains("onClick = { if (!removing) onDismiss() }"),
        )
        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "布局由 ViewModel 移除状态派生进行中与失败提示并传入弹窗",
            layout.contains("mediaRemovalState: PlayerMediaRemovalState") &&
                layout.contains("val removingCurrentMedia = mediaRemovalState.removingMediaId == item.id") &&
                layout.contains("mediaRemovalState.failedMediaId == item.id") &&
                layout.contains("removing = removingCurrentMedia") &&
                layout.contains("if (!removingCurrentMedia) {"),
        )
        val dialogBlock = layout.substringAfter("val removeCurrentMediaAction = onRemoveCurrentMedia")
        val confirmBlock = dialogBlock.substringAfter("onConfirm = {")
            .substringBefore("onDismiss = {")
        val dismissBlock = dialogBlock.substringAfter("onDismiss = {")
            .substringBefore("returnFocusRequester")
        assertTrue(
            "确认回调经 ViewModel 发起移除不再维护本地进行中状态，关闭弹窗清除失败提示",
            confirmBlock.contains("removeCurrentMediaAction()") &&
                !confirmBlock.contains("removingCurrentMedia = true") &&
                dismissBlock.contains("onClearMediaRemovalFailure()"),
        )
        val screen = source("ui/player/PlayerScreen.kt")
        assertTrue(
            "播放页收集 ViewModel 移除状态并在成功后退出播放页，旋转重建不重复发请求",
            screen.contains("viewModel.mediaRemovalState.collectAsStateWithLifecycle()") &&
                screen.contains("mediaRemovalState.removedMediaId == item.id") &&
                screen.contains("viewModel.removeCurrentMediaFromLibrary()") &&
                screen.contains("actions.onBack()"),
        )
        val viewModel = source("ui/player/PlayerViewModel.kt")
        assertTrue(
            "ViewModel 以 StateFlow 暴露移除状态并对同一媒体在途去重、等待结果回调一次",
            viewModel.contains("data class PlayerMediaRemovalState(") &&
                viewModel.contains("val mediaRemovalState: StateFlow<PlayerMediaRemovalState>") &&
                viewModel.contains("removalInFlightMediaIds") &&
                viewModel.contains("removalInFlightMediaIds.add(mediaId)") &&
                viewModel.contains("removalInFlightMediaIds.remove(mediaId)") &&
                viewModel.contains("removalInFlightCallbacks") &&
                viewModel.contains("if (!shouldStart) return"),
        )
        assertTrue(
            "移除当前媒体经可逆移除路径执行，不再直写非可逆移除",
            viewModel.contains("repository.removeMediaByIdsReversible(listOf(mediaId))") &&
                !viewModel.contains("repository.removeMediaByIds(listOf(mediaId))"),
        )
        val zh = strings("values")
        val en = strings("values-en")
        assertTrue(zh.contains("""<string name="player_error_remove_in_progress">正在移除…</string>"""))
        assertTrue(en.contains("""<string name="player_error_remove_in_progress">Removing…</string>"""))
    }

    @Test
    fun player_visible_separator_copy_uses_localized_string_templates() {
        val queue = source("ui/player/QueueSheet.kt")
        val queueRaw = rawSource("ui/player/QueueSheet.kt")
        assertTrue(
            "队列模式摘要经字符串模板拼接",
            queue.contains("R.string.player_queue_mode_summary_format") &&
                !queueRaw.contains("\"\$modeHint · \$shuffleSummary\""),
        )
        val gesture = source("ui/player/PlayerGestureHost.kt")
        val gestureRaw = rawSource("ui/player/PlayerGestureHost.kt")
        val seekBar = source("ui/components/PlayerSeekBar.kt")
        assertTrue(
            "手势横滑进度改由进度条拖动时间气泡经 formatPlaybackTime 本地化，不再弹模板拼接的居中 HUD",
            !gesture.contains("player_hud_seek_time_format") &&
                !gestureRaw.contains("/ \${formatPlaybackTime(ui.durationMs)}") &&
                seekBar.contains("formatPlaybackTime(positionMs)"),
        )
        val mediaInfo = source("ui/player/QueueMediaInfoSection.kt")
        val mediaInfoRaw = rawSource("ui/player/QueueMediaInfoSection.kt")
        assertTrue(
            "媒体信息播放进度与声音技术行经字符串模板与分隔符资源拼接",
            mediaInfo.contains("R.string.player_media_info_progress_format") &&
                mediaInfo.contains("R.string.player_media_info_separator") &&
                !mediaInfoRaw.contains("/ \${formatPlaybackTime(if (durationMs > 0L) durationMs else item.durationMs)}") &&
                !mediaInfoRaw.contains("joinToString(\" · \")"),
        )
        val stateViews = source("ui/player/PlayerStateViews.kt")
        val stateViewsRaw = rawSource("ui/player/PlayerStateViews.kt")
        assertTrue(
            "错误遮罩播报经字符串模板拼接",
            stateViews.contains("R.string.player_error_announcement_format") &&
                !stateViewsRaw.contains("announcement = \"\$problemTitle, \$message\""),
        )
        val zh = strings("values")
        val en = strings("values-en")
        assertTrue(zh.contains("""<string name="player_queue_mode_summary_format">%1${'$'}s · %2${'$'}s</string>"""))
        assertTrue(en.contains("""<string name="player_queue_mode_summary_format">%1${'$'}s · %2${'$'}s</string>"""))
        assertTrue(zh.contains("""<string name="player_error_announcement_format">%1${'$'}s，%2${'$'}s</string>"""))
        assertTrue(en.contains("""<string name="player_error_announcement_format">%1${'$'}s: %2${'$'}s</string>"""))
        assertTrue(zh.contains("""<string name="player_hud_seek_time_format">%1${'$'}s / %2${'$'}s</string>"""))
        assertTrue(en.contains("""<string name="player_hud_seek_time_format">%1${'$'}s / %2${'$'}s</string>"""))
        assertTrue(zh.contains("""<string name="player_media_info_progress_format">%1${'$'}s / %2${'$'}s</string>"""))
        assertTrue(en.contains("""<string name="player_media_info_progress_format">%1${'$'}s / %2${'$'}s</string>"""))
        assertTrue(zh.contains("""<string name="player_media_info_separator">" · "</string>"""))
        assertTrue(en.contains("""<string name="player_media_info_separator">" · "</string>"""))
    }

    @Test
    fun recording_dialog_returns_focus_to_visible_play_button_not_zero_dp_anchor() {
        val recording = source("ui/player/PlayerScreenRecording.kt")
        assertFalse(
            "录屏控制器不再挂载 0dp focusTarget 焦点锚点",
            recording.contains(".focusTarget()") || recording.contains("Spacing.none"),
        )
        assertTrue(
            "录屏控制器接收调用方提供的可见焦点请求器并经受控调用点 rememberFocusReturnOnDismiss 归还焦点",
            recording.contains("dialogReturnFocusRequester: FocusRequester,") &&
                recording.contains("rememberFocusReturnOnDismiss(") &&
                recording.contains("restoreRequester = dialogReturnFocusRequester") &&
                recording.contains("dialogReturnFocusRequester = dialogReturnFocusRequester") &&
                !recording.contains("returnFocusRequester = dialogReturnFocusRequester"),
        )
        val screen = source("ui/player/PlayerScreen.kt")
        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "录屏焦点请求器同时接入主播放键与控制器",
            screen.contains("val recordingDialogReturnFocusRequester = remember { FocusRequester() }") &&
                screen.contains("dialogReturnFocusRequester = recordingDialogReturnFocusRequester,") &&
                screen.contains("recordingDialogReturnFocusRequester = recordingDialogReturnFocusRequester,") &&
                layout.contains("recordingDialogReturnFocusRequester: FocusRequester? = null") &&
                layout.contains("FocusRequestTarget(recordingDialogReturnFocusRequester ?: FocusRequester())"),
        )
    }

    @Test
    fun playback_service_stop_keeps_shared_session_while_player_viewmodel_owner_active() {
        val holder = source("ui/player/PlaybackSessionHolder.kt")
        assertTrue(
            "播放服务销毁广播仅在 activeOwners 为空时清理共享会话，仍有持有者时仅注销保留的旧队列处理器",
            holder.contains("PlaybackSessionLifecycle.addListener { clearSleepTimerSessionIfNoActiveOwners() }") &&
                holder.contains("if (activeOwners.isNotEmpty()) {") &&
                holder.contains("releasedQueueHandler = retainedQueueHandler"),
        )
        assertTrue(
            "用户退出路径仍保留显式无条件清空入口",
            holder.contains("fun clearSleepTimerSession()") &&
                holder.contains("detachSessionLocked()") &&
                holder.contains("activeOwners.clear()"),
        )
        val viewModel = source("ui/player/PlayerViewModel.kt")
        assertTrue(
            "用户退出显式调用共享会话清理且系统回收保留会话",
            viewModel.contains("PlaybackSessionHolder.clearSleepTimerSession()") &&
                viewModel.contains("PlaybackSessionHolder.releaseSleepTimer(activeScreenToken, keepSession = true)"),
        )
    }

    @Test
    fun startup_content_state_resolves_theme_and_font_scale_from_live_settings() {
        val lightState = buildStartupContentState(
            appearance = AppAppearance(mode = AppThemeMode.SYSTEM, accent = AppAccentId.BERRY),
            fontScale = 1.25f,
            systemDark = true,
        )
        assertEquals(
            AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.BERRY),
            lightState.resolvedAppearance,
        )
        assertEquals(1.25f, lightState.fontScale)
        assertEquals(
            AppAppearance(mode = AppThemeMode.SYSTEM, accent = AppAccentId.BERRY),
            lightState.appearance,
        )

        val darkState = buildStartupContentState(
            appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER),
            fontScale = 0.85f,
            systemDark = true,
        )
        assertEquals(
            AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER),
            darkState.resolvedAppearance,
        )
        assertEquals(0.85f, darkState.fontScale)

        val blackState = buildStartupContentState(
            appearance = AppAppearance(mode = AppThemeMode.BLACK, accent = AppAccentId.MOSS),
            fontScale = 1f,
            systemDark = false,
        )
        assertEquals(
            AppAppearance(mode = AppThemeMode.BLACK, accent = AppAccentId.MOSS),
            blackState.resolvedAppearance,
        )

        val main = source("MainActivity.kt")
        val cachedStartupBlock = main.substringAfter("val cachedStartup = if (savedInstanceState != null)")
            .substringBefore("fun applyLoadedStartupContent")
        assertTrue(
            "配置重建时用内存 settingsRepository.settings.value 构造 StartupContentState，避免复用过期启动缓存",
            cachedStartupBlock.contains("container.settingsRepository.settings.value") &&
                cachedStartupBlock.contains("buildStartupContentState(") &&
                cachedStartupBlock.contains("appearance = settings.appearance") &&
                cachedStartupBlock.contains("fontScale = settings.fontScale"),
        )
        val coldStartIoBlock = main.substringAfter("val loadedState = try {")
            .substringBefore("repositoryWarmUp.await()")
        assertTrue(
            "冷启动异步预读与配置重建共用启动状态构造规则",
            coldStartIoBlock.contains("buildStartupContentState(") &&
                coldStartIoBlock.contains("appearance = settings.appearance"),
        )
    }
}
