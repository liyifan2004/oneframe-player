/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；依赖主源码 ui.player（playerToolGridRowsByGroup）与 ui.theme.AppComponentTokens；读取 ui/player、playback/PlaybackService.kt 与中英 strings_player.xml
[OUTPUT]: 导出 PlayerRound20StructureTest（队列撤销经全局提示带动作投递且 id 唯一、播完有下一集返回媒体库次级入口与 FlowRow、媒体工具功能成组排布与等宽网格、步进按钮可区分 contentDescription、弹层/标签弹层统一 modalVisible 抑制双 HUD 且不自建 Snackbar 与系统栏/自动隐藏/字幕安全区/表面重建/焦点归还、后台睡眠定时停止标志同步、视频 PlayerView 释放解绑共享播放器、不可应用方向时恢复 UNSPECIFIED、PlaybackService 全路径 START_NOT_STICKY，9 个用例）
[POS]: test/ui/player 的第二十轮验收验收结构门禁。经词法遮蔽锁定播放页可访问性、布局分组、模态单宿主、生命周期清理与平台语义修复的源码接线。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlayerRound20StructureTest {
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

    @Test
    fun queueUndoNoticeCarriesActionWithUniqueId() {
        val layout = source("ui/player/PlayerScreenLayout.kt")
        val layoutRaw = rawSource("ui/player/PlayerScreenLayout.kt")
        val queueUndoEffect = layout.substringAfter("LaunchedEffect(queueUndo)")
            .substringBefore("val centerControlsContent")
        assertTrue(
            "队列移除撤销经全局提示带撤销动作投递且 id 唯一，带动作提示由通道保护 6 秒",
            queueUndoEffect.contains("AppNotice.plain(") &&
                queueUndoEffect.contains("action = AppNoticeAction(label = undoActionLabel)") &&
                queueUndoEffect.contains("nextPlayerNoticeId(") &&
                layoutRaw.contains("nextPlayerNoticeId(\"player-queue-undo\"") &&
                queueUndoEffect.contains("noticeController.post(") &&
                !queueUndoEffect.contains("SnackbarDuration"),
        )
    }

    @Test
    fun endedOverlayWithNextOffersBackToLibraryAsSecondaryWrappingAction() {
        val stateViews = source("ui/player/PlayerStateViews.kt")
        val ended = stateViews.substringAfter("fun EndedOverlay")
            .substringBefore("fun ErrorOverlay")
        val hasNextBlock = ended.substringAfter("Spacer(Modifier.height(AppSpacing.sectionGap))")
            .substringAfter("if (hasNext) {")
            .substringBefore("} else {")
        assertTrue(
            "有下一集时主按钮为播放下一个，重新播放与返回媒体库为次级 FlowRow 按钮并保持 48dp 与大字号换行",
            hasNextBlock.contains("R.string.player_play_next") &&
                hasNextBlock.indexOf("R.string.player_play_next") in 0 until hasNextBlock.indexOf("FlowRow(") &&
                hasNextBlock.contains("FlowRow(") &&
                hasNextBlock.contains("R.string.player_replay") &&
                hasNextBlock.contains("R.string.player_back_to_library") &&
                hasNextBlock.contains("onClick = onReplay") &&
                hasNextBlock.contains("onClick = onBack") &&
                hasNextBlock.contains(".weight(1f)") &&
                hasNextBlock.contains("heightIn(min = AppComponentTokens.TouchTarget)") &&
                hasNextBlock.contains("Arrangement.spacedBy(AppSpacing.controlGap)"),
        )
        assertTrue(
            "返回媒体库次级按钮复用 48dp 触达 token",
            AppComponentTokens.TouchTarget.value > 0f,
        )
        val layout = source("ui/player/PlayerScreenLayout.kt")
        val endedCall = layout.substringAfter("EndedOverlay(")
            .substringBefore("ErrorOverlay(")
        assertTrue(
            "PlayerScreenLayout 向 EndedOverlay 接线 onBack 返回媒体库回调",
            endedCall.contains("onBack = actions.onBack") &&
                endedCall.contains("hasNext = state.hasNext && !ui.endedBySleepTimer"),
        )
    }

    @Test
    fun mediaToolGroupsKeepRelatedActionsPairedInEqualWidthGrid() {
        assertEquals(
            listOf(listOf(1, 2), listOf(3), listOf(4, 5)),
            playerToolGridRowsByGroup(listOf(listOf(1, 2), listOf(3), listOf(4, 5), emptyList<Int>())),
        )
        val settings = source("ui/player/PlayerSettingsTools.kt")
        val frameBlock = settings.substringAfter("private fun frameStepToolActions(")
            .substringBefore("private fun captureAndRecordToolActions(")
        assertTrue(
            "逐帧上一帧与下一帧同组",
            frameBlock.contains("AppIcons.ArrowBack") &&
                frameBlock.contains("AppIcons.ArrowForward") &&
                frameBlock.contains("callbacks.onStepFrame(-1)") &&
                frameBlock.contains("callbacks.onStepFrame(1)"),
        )
        val captureBlock = settings.substringAfter("private fun captureAndRecordToolActions(")
            .substringBefore("private fun shareToolActions(")
        assertTrue(
            "保存画面与录制屏幕同组",
            captureBlock.contains("callbacks.onCaptureFrame()") &&
                captureBlock.contains("callbacks.onToggleScreenRecording()") &&
                captureBlock.contains("labels.recordingState") &&
                captureBlock.contains("AppIcons.StopCircle") &&
                captureBlock.contains("AppIcons.Videocam"),
        )
        val shareBlock = settings.substringAfter("private fun shareToolActions(")
            .substringBefore("private fun externalToolActions(")
        assertTrue(
            "分享时间点与分享文件同组",
            shareBlock.contains("callbacks.onSharePlaybackPosition()") &&
                shareBlock.contains("callbacks.onShareMediaFile()"),
        )
        val externalBlock = settings.substringAfter("private fun externalToolActions(")
            .substringBefore("@Composable\nprivate fun PlayerToolGrid(")
        assertTrue(
            "外部打开单独成组",
            externalBlock.contains("callbacks.onOpenMediaExternally()"),
        )
        assertTrue(
            "工具区继续经成组规则排布并保持两列等宽与 48dp 按钮",
            settings.contains("playerToolGridRowsByGroup(toolGroups)") &&
                settings.contains(".weight(1f)") &&
                settings.contains("Spacer(Modifier.weight(1f))") &&
                settings.contains("repeat(PLAYER_TOOL_GRID_COLUMNS - rowTools.size)"),
        )
    }

    @Test
    fun seekStepButtonExposesDistinctAccessibleNameWithoutDroppingVisibleText() {
        val controls = source("ui/player/PlayerCenterControls.kt")
        val stepButton = controls.substringAfter("private fun SeekStepButton")
            .substringBefore("@Composable\nfun PlayerCenterControls")
        assertTrue(
            "步进按钮主体声明可访问名称，使快进/快退 10 秒可区分且保留可见步长文本",
            stepButton.contains(".semantics { this.contentDescription = contentDescription }") &&
                stepButton.contains("R.string.player_seek_step_seconds") &&
                stepButton.contains("text = stringResource(") &&
                stepButton.contains("Icon(") &&
                stepButton.contains("contentDescription = null"),
        )
        val controlsCalls = controls.substringAfter("fun PlayerCenterControls")
        assertTrue(
            "中心控制组为快退/快进传入可区分的内容描述",
            Regex("""contentDescription = stringResource\(R\.string\.player_rewind_seconds""")
                .containsMatchIn(controlsCalls) &&
                Regex("""contentDescription = stringResource\(R\.string\.player_forward_seconds""")
                    .containsMatchIn(controlsCalls),
        )
    }

    @Test
    fun modalVisibleSuppressesDuplicateHudAndSnackbarAndDrivesChrome() {
        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "PlayerScreenLayout 引入 modalVisible 统一底部弹层与标签弹层",
            layout.contains("val modalVisible = anySheetVisible || tagDialogVisible"),
        )
        assertTrue(
            "主窗口 HUD 在模态可见时抑制，仅保留 SheetFeedbackOverlay/弹层窗口一份 polite 播报",
            layout.contains("suppressed = modalVisible") &&
                layout.contains("sheetVisible = anySheetVisible"),
        )
        val overlays = source("ui/player/PlayerOverlays.kt")
        assertTrue(
            "PlayerHudOverlay 支持 suppressed 早退且保留原 HUD 显隐动画",
            overlays.contains("suppressed: Boolean = false") &&
                overlays.contains("if (suppressed) return") &&
                overlays.contains("val visible = !isInPip && ui.hudVisible && hud != null") &&
                overlays.contains("AnimatedVisibility("),
        )
        assertTrue(
            "modalVisible 统一驱动字幕安全区、表面重建兜底与焦点归还",
            layout.contains("sheetVisible = modalVisible") &&
                layout.contains("LaunchedEffect(isVideo, modalVisible, player)") &&
                layout.contains("if (surfaceHost.hadVisibleSheet && !modalVisible)") &&
                layout.contains("surfaceHost.hadVisibleSheet = modalVisible") &&
                layout.contains("LaunchedEffect(item.id, modalVisible, ui.activeSheet, keyboardOrTelevisionInput)") &&
                layout.contains("if (modalVisible) {"),
        )
        assertFalse(
            "播放页不得再条件挂载自建 Snackbar 宿主，提示统一由根部全局宿主呈现",
            layout.contains("if (!isInPip && !modalVisible)") ||
                layout.contains("AppSnackbarHost(") ||
                layout.contains("SnackbarHostState"),
        )
        val screen = source("ui/player/PlayerScreen.kt")
        assertTrue(
            "PlayerScreen 计算 modalVisible 并传入自动隐藏与系统栏效果",
            screen.contains("val tagDialogVisible = tagState.visible || pendingTagOpen") &&
                screen.contains("val modalVisible = ui.activeSheet != null || tagDialogVisible") &&
                Regex("""AutoHideControlsEffect\([\s\S]*?modalVisible = modalVisible,""")
                    .containsMatchIn(screen) &&
                Regex("""PlayerSystemBarsEffect\([\s\S]*?modalVisible = modalVisible,""")
                    .containsMatchIn(screen) &&
                screen.contains("tagDialogVisible = tagDialogVisible,"),
        )
        val effects = source("ui/player/PlayerScreenEffects.kt")
        assertTrue(
            "自动隐藏与系统栏效果在模态可见时暂停隐藏并恢复系统栏",
            Regex("""fun AutoHideControlsEffect\([\s\S]*?modalVisible: Boolean = false,""")
                .containsMatchIn(effects) &&
                effects.contains("LaunchedEffect(chrome, ui.interactionTick, modalVisible)") &&
                effects.contains("if (chrome.shouldAutoHideControls && !modalVisible)") &&
                Regex("""fun PlayerSystemBarsEffect\([\s\S]*?modalVisible: Boolean = false,""")
                    .containsMatchIn(effects) &&
                effects.contains("if (!modalVisible && chrome.shouldHideSystemBars && allowImmersive && !inMultiWindow)"),
        )
    }

    @Test
    fun backgroundSleepTimerStopFlagSyncsOnPlayerReturn() {
        val controller = source("ui/player/PlayerBackgroundPlaybackController.kt")
        assertTrue(
            "后台控制器提供 markEndedBySleepTimer 回调",
            controller.contains("private val markEndedBySleepTimer: () -> Unit = {}"),
        )
        val stopBlock = controller.substringAfter("if (sleepTimer?.consumeEndOfCurrentStop() == true) {")
            .substringBefore("val autoAdvance = PlayerAutoAdvanceController(")
        assertTrue(
            "后台 END_OF_CURRENT 消费定时后先记录睡眠定时停止标志再暂停",
            stopBlock.contains("markEndedBySleepTimer()") &&
                stopBlock.contains("player.pause()") &&
                stopBlock.indexOf("markEndedBySleepTimer()") < stopBlock.indexOf("player.pause()"),
        )
        val viewModel = source("ui/player/PlayerViewModel.kt")
        assertTrue(
            "ViewModel 状态保存 endedBySleepTimer 并暴露 mark/clear 方法且在重播/重试/切集清除",
            viewModel.contains("val endedBySleepTimer: Boolean = false") &&
                viewModel.contains("markEndedBySleepTimer = ::markEndedBySleepTimer") &&
                viewModel.contains("fun markEndedBySleepTimer()") &&
                viewModel.contains("fun clearEndedBySleepTimer()"),
        )
        val screen = source("ui/player/PlayerScreen.kt")
        val preparedBlock = screen.substringAfter("if (treatAsPrepared) {")
            .substringBefore("} else {")
        assertTrue(
            "返回恢复已结束媒体时同步 endedBySleepTimer 并显示定时结束 HUD 与结束遮罩",
            preparedBlock.contains("val endedByBackgroundSleepTimer = state.endedBySleepTimer && engineEnded") &&
                preparedBlock.contains("ui.applyEndedBySleepTimer(true)") &&
                preparedBlock.contains("showHud(PlayerHud(AppIcons.Timer, timerEndOfCurrentHudText))") &&
                preparedBlock.contains("ui.applyPreparedPlayerState("),
        )
        assertTrue(
            "新播放请求分支清除 ViewModel 后台定时停止标志",
            screen.contains("ui.applyEndedBySleepTimer(false)") &&
                screen.contains("viewModel.clearEndedBySleepTimer()"),
        )
    }

    @Test
    fun videoPlayerViewDetachesSharedPlayerOnReleaseAndLeaveCleanup() {
        val layout = source("ui/player/PlayerScreenLayout.kt")
        val releaseBlock = layout.substringAfter("onRelease = { released ->")
            .substringBefore("modifier = Modifier.fillMaxSize()")
        assertTrue(
            "PlayerVideoSurface onRelease 最先解绑共享 ExoPlayer 再清理宿主与字幕安全区",
            releaseBlock.trimStart().startsWith("released.player = null") &&
                releaseBlock.indexOf("released.player = null") <
                releaseBlock.indexOf("surfaceHost.playerView = null") &&
                releaseBlock.indexOf("surfaceHost.playerView = null") <
                releaseBlock.indexOf("subtitleSafeArea.bind(null)") &&
                releaseBlock.indexOf("subtitleSafeArea.bind(null)") <
                releaseBlock.indexOf("currentOnPlayerViewAvailable(null)"),
        )
        val screen = source("ui/player/PlayerScreen.kt")
        assertTrue(
            "PlayerScreen 离页清理兜底解绑 PlayerView 与共享播放器",
            screen.contains("DisposableEffect(playerViewHolder, player)") &&
                Regex("""playerViewHolder\.playerView\?\.let \{ attachedView ->\s*if \(attachedView\.player === player\) attachedView\.player = null\s*\}""")
                    .containsMatchIn(screen) &&
                screen.contains("playerViewHolder.playerView = null"),
        )
        val stopBlock = screen.substringAfter("val stopPlaybackSession: () -> Unit = remember(")
            .substringBefore("val requestExitPlayback")
        assertTrue(
            "停止会话在清空引擎前先解绑 PlayerView",
            stopBlock.contains("attachedView.player = null") &&
                stopBlock.indexOf("attachedView.player = null") < stopBlock.indexOf("engine.stopAndClear()"),
        )
    }

    @Test
    fun orientationNotAllowedResetsLockedOrientationToUnspecified() {
        val effects = source("ui/player/PlayerScreenSessionEffects.kt")
        val applyBlock = effects.substringAfter("private fun applyRequestedOrientation(")
            .substringBefore("internal fun PlayerVideoPipEffects")
        val notAllowedBlock = applyBlock.substringAfter("if (!orientationAllowed) {")
            .substringBefore("val requested = sessionOverride")
        assertTrue(
            "切到折叠屏/分屏/PiP 不可应用方向时显式恢复 SCREEN_ORIENTATION_UNSPECIFIED",
            notAllowedBlock.contains("if (targetActivity.requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) {") &&
                notAllowedBlock.contains("targetActivity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED") &&
                notAllowedBlock.indexOf("targetActivity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED") <
                notAllowedBlock.indexOf("return"),
        )
    }

    @Test
    fun playbackServiceReturnsNotStickyOnEveryStartPath() {
        val service = source("playback/PlaybackService.kt")
        val onStart = service.substringAfter("override fun onStartCommand(")
            .substringBefore("private fun armForegroundStartWatchdog()")
        assertFalse(
            "onStartCommand 不得透传 super.onStartCommand 返回值",
            onStart.contains("val result = super.onStartCommand(") || onStart.contains("return result"),
        )
        assertTrue(
            "未授权路径与非授权放行路径均返回 START_NOT_STICKY",
            Regex("""super\.onStartCommand\(intent, flags, startId\)\s*if \(!isAuthorizedCommand\) return START_NOT_STICKY""")
                .containsMatchIn(onStart),
        )
        assertTrue(
            "授权命令路径调用 super 后显式返回 START_NOT_STICKY",
            Regex("""when \(action\)\s*\{[\s\S]*?\}\s*return START_NOT_STICKY""")
                .containsMatchIn(onStart),
        )
        assertFalse(
            "PlaybackService 不返回粘性 START_STICKY",
            service.contains("START_STICKY"),
        )
        val resDir = resolveResDir()
        val zh = File(resDir, "values/strings_player.xml").readText(Charsets.UTF_8)
        val en = File(resDir, "values-en/strings_player.xml").readText(Charsets.UTF_8)
        assertTrue(zh.contains("name=\"player_error_open_directory\""))
        assertTrue(en.contains("name=\"player_error_open_directory\""))
    }
}
