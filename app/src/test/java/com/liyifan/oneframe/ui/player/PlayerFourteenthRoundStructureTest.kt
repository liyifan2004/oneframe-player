/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；依赖主源码 ui.player.PlaybackServiceSyncGate、ui.theme.AppSpacing/Spacing；读取主源码 ui/player（PlayerScreen、PlayerScreenEffects、PlayerScreenLayout、PlayerSheets、PlayerSheetsBinding、PlayerLockOverlay、PlayerControls、QueueMediaInfoSection、QueueAbRepeatSection、QueueSheet、PlayerAudioLayout）
[OUTPUT]: 导出 PlayerFourteenthRoundStructureTest（前台服务回前台/开播重建与去重纯规则、弹层同窗口 Snackbar 可聚焦与主窗口 Snackbar 模态隐藏、锁定透明捕获层语义与遍历门禁、相邻可点控件 ≥8dp 间距与底栏工具行横向滚动居中、队列 LazyColumn contentType、横屏音频预算 resolveLandscapeAudioContentBudget 纯规则与水平内边距/歌词行数/ token 门禁）
[POS]: test/ui/player 的第十四轮复验结构门禁与纯规则。锁定本轮修复的接线与状态转换，防止服务停止后不重建、弹层 Snackbar 不可聚焦、空焦点节点、过密触控间距、缺 contentType 与裸 dp 预留回归。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.Spacing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlayerFourteenthRoundStructureTest {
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

    private fun countOccurrences(text: String, needle: String): Int {
        var count = 0
        var index = text.indexOf(needle)
        while (index >= 0) {
            count++
            index = text.indexOf(needle, index + needle.length)
        }
        return count
    }

    private fun PlaybackServiceSyncGate.attemptSync(
        itemKey: String,
        foregroundGeneration: Int,
        playWhenReady: Boolean,
        lifecycleStarted: Boolean,
        serviceRunning: Boolean,
    ): Boolean {
        val allowed = decide(
            itemKey = itemKey,
            foregroundGeneration = foregroundGeneration,
            playWhenReady = playWhenReady,
            lifecycleStarted = lifecycleStarted,
            serviceRunning = serviceRunning,
        )
        if (allowed) commit(itemKey, foregroundGeneration, playWhenReady)
        return allowed
    }

    @Test
    fun playbackServiceSyncGateResyncsOnForegroundAndPlayWithoutDuplicates() {
        val firstGate = PlaybackServiceSyncGate()
        assertFalse(
            "未进入 STARTED 不请求同步",
            firstGate.attemptSync("1", 0, false, lifecycleStarted = false, serviceRunning = false),
        )
        assertTrue(
            "首次进入 STARTED 必须同步启动服务",
            firstGate.attemptSync("1", 0, false, lifecycleStarted = true, serviceRunning = false),
        )
        assertFalse(
            "相同输入重复调用不得重复启动服务",
            firstGate.attemptSync("1", 0, false, lifecycleStarted = true, serviceRunning = false),
        )

        val foregroundGate = PlaybackServiceSyncGate()
        assertTrue(foregroundGate.attemptSync("1", 0, true, lifecycleStarted = true, serviceRunning = false))
        assertFalse(foregroundGate.attemptSync("1", 0, true, lifecycleStarted = true, serviceRunning = false))
        assertTrue(
            "ON_START 代际前进且服务未运行必须重建前台服务",
            foregroundGate.attemptSync("1", 1, true, lifecycleStarted = true, serviceRunning = false),
        )
        assertFalse(foregroundGate.attemptSync("1", 1, true, lifecycleStarted = true, serviceRunning = false))

        val runningGate = PlaybackServiceSyncGate()
        assertFalse(
            "服务已运行时不得重复启动",
            runningGate.attemptSync("1", 0, true, lifecycleStarted = true, serviceRunning = true),
        )
        assertFalse(
            "服务已运行时回前台也不重复启动",
            runningGate.attemptSync("1", 1, true, lifecycleStarted = true, serviceRunning = true),
        )
        assertTrue(
            "服务被系统停止后再次回前台必须重建",
            runningGate.attemptSync("1", 2, true, lifecycleStarted = true, serviceRunning = false),
        )
        assertFalse(runningGate.attemptSync("1", 2, true, lifecycleStarted = true, serviceRunning = false))

        val playGate = PlaybackServiceSyncGate()
        assertTrue(playGate.attemptSync("1", 0, false, lifecycleStarted = true, serviceRunning = false))
        assertFalse(playGate.attemptSync("1", 0, false, lifecycleStarted = true, serviceRunning = false))
        assertTrue(
            "playWhenReady 由假变真必须重建前台服务与通知",
            playGate.attemptSync("1", 0, true, lifecycleStarted = true, serviceRunning = false),
        )
        assertFalse(playGate.attemptSync("1", 0, true, lifecycleStarted = true, serviceRunning = false))
        assertFalse(
            "暂停（playWhenReady 变假）不触发同步",
            playGate.attemptSync("1", 0, false, lifecycleStarted = true, serviceRunning = false),
        )
        assertTrue(
            "再次开播仍触发同步",
            playGate.attemptSync("1", 0, true, lifecycleStarted = true, serviceRunning = false),
        )

        val itemGate = PlaybackServiceSyncGate()
        assertTrue(itemGate.attemptSync("1", 0, false, lifecycleStarted = true, serviceRunning = false))
        assertFalse(itemGate.attemptSync("1", 0, false, lifecycleStarted = true, serviceRunning = false))
        assertTrue(
            "切集（媒体键变化）必须同步",
            itemGate.attemptSync("2", 0, false, lifecycleStarted = true, serviceRunning = false),
        )
        assertFalse(itemGate.attemptSync("2", 0, false, lifecycleStarted = true, serviceRunning = false))

        val failedGate = PlaybackServiceSyncGate()
        assertTrue(
            "首次同步失败后未提交状态，相同输入必须可再次重试",
            failedGate.decide("1", 0, false, lifecycleStarted = true, serviceRunning = false) &&
                failedGate.decide("1", 0, false, lifecycleStarted = true, serviceRunning = false),
        )
        assertFalse(
            "未提交前 isSynced 必须为假，供 ON_RESUME 触发重试",
            failedGate.isSynced("1", 0, false),
        )
        failedGate.commit("1", 0, false)
        assertFalse(failedGate.decide("1", 0, false, lifecycleStarted = true, serviceRunning = false))
        assertTrue(failedGate.isSynced("1", 0, false))
        assertTrue(
            "失败后开播（playWhenReady 变真）必须重试同步",
            failedGate.decide("1", 0, true, lifecycleStarted = true, serviceRunning = false),
        )

        val screen = source("ui/player/PlayerScreen.kt")
        assertTrue(
            "播放页必须经 PlaybackServiceSyncEffect 在回前台与开播时同步服务",
            screen.contains("PlaybackServiceSyncEffect(") &&
                screen.contains("itemKey = ") &&
                screen.contains("title = item.title") &&
                screen.contains("lifecycleOwner = lifecycleOwner"),
        )
        assertFalse(
            "播放页不得仅在媒体键变化时调用 PlaybackService.sync",
            screen.contains("PlaybackService.sync("),
        )
        val mediaResetBlock = screen.substringAfter("LaunchedEffect(item.id, item.uri)")
            .substringBefore("PlaybackServiceSyncEffect(")
        assertTrue(
            "媒体键变化效果仅重置字幕与歌词",
            mediaResetBlock.contains("subtitleState.resetForItem(") &&
                mediaResetBlock.contains("lyricsState.resetForItem("),
        )
        val effects = source("ui/player/PlayerScreenEffects.kt")
        val syncEffect = effects.substringAfter("internal fun PlaybackServiceSyncEffect")
        assertTrue(
            "PlaybackServiceSyncEffect 监听 ON_START/ON_RESUME 与 playWhenReady 并经服务运行态去重",
            syncEffect.contains("Lifecycle.Event.ON_START") &&
                syncEffect.contains("Lifecycle.Event.ON_RESUME") &&
                syncEffect.contains("gate.isSynced(") &&
                syncEffect.contains("foregroundGeneration") &&
                syncEffect.contains("val playWhenReady = ui.playWhenReady") &&
                syncEffect.contains("PlaybackService.isRunning()") &&
                syncEffect.contains("gate.decide(") &&
                syncEffect.contains("val synced = PlaybackService.sync(context, currentTitle)") &&
                syncEffect.contains("if (synced)") &&
                syncEffect.contains("gate.commit("),
        )
        val syncCallIndex = syncEffect.indexOf("PlaybackService.sync(context, currentTitle)")
        val successGuardIndex = syncEffect.indexOf("if (synced)")
        val commitIndex = syncEffect.indexOf("gate.commit(")
        assertTrue(
            "已同步状态提交必须位于 sync 成功分支之后",
            syncCallIndex >= 0 &&
                successGuardIndex > syncCallIndex &&
                commitIndex > successGuardIndex,
        )
    }

    @Test
    fun sheetSnackbarRendersInSheetWindowWithFocusableUndoAction() {
        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertFalse(
            "不得保留非聚焦独立 Snackbar 弹窗（TV/键盘无法聚焦撤销）",
            layout.contains("SheetSnackbarDialog"),
        )
        assertTrue(
            "主窗口 Snackbar 仅在弹层隐藏且非 PiP 时渲染避免双窗口宿主",
            layout.contains("if (!isInPip && !modalVisible)"),
        )
        val overlay = layout.substringAfter("fun BoxScope.SheetFeedbackOverlay")
        assertTrue(
            "弹层反馈浮层只保留 HUD 非聚焦 Dialog",
            overlay.contains("SheetHudDialog(") && overlay.contains("FLAG_NOT_FOCUSABLE"),
        )
        val sheets = source("ui/player/PlayerSheets.kt")
        val host = sheets.substringAfter("internal fun PlayerBottomSheetHost")
            .substringBefore("internal fun PlayerVolumeSheetHost")
        assertTrue(
            "弹层宿主在同一弹层窗口内渲染 AppSnackbarHost",
            host.contains("LocalPlayerSheetSnackbarHostState.current") &&
                host.contains("AppSnackbarHost(") &&
                host.contains("hostState = snackbarHostState") &&
                host.contains("Alignment.BottomCenter"),
        )
        assertFalse("弹层宿主不得另起 Dialog 窗口承载 Snackbar", host.contains("Dialog("))
        val binding = source("ui/player/PlayerSheetsBinding.kt")
        assertTrue(
            "弹层绑定经 CompositionLocal 向全部弹层宿主提供共享 SnackbarHostState",
            binding.contains("CompositionLocalProvider(LocalPlayerSheetSnackbarHostState provides binding.snackbarHostState)"),
        )
        val screen = source("ui/player/PlayerScreen.kt")
        assertTrue(
            "SnackbarHostState 提升至播放页并同时传入布局与弹层绑定",
            screen.contains("val snackbarHostState = remember { SnackbarHostState() }") &&
                countOccurrences(screen, "snackbarHostState = snackbarHostState") >= 2,
        )
    }

    @Test
    fun lockOverlayCaptureLayerHasSemanticsAndSkipsTraversalWhenControlVisible() {
        val lock = source("ui/player/PlayerLockOverlay.kt")
        assertTrue(
            "解锁入口可见时全屏捕获层退出焦点遍历",
            lock.contains("val overlayFocusable = !showUnlockButton"),
        )
        assertTrue("必须声明 overlayFocusModifier", lock.contains("val overlayFocusModifier = if (overlayFocusable)"))
        assertTrue(
            "捕获层声明 Role.Button 可访问名称与点击动作",
            lock.contains("role = Role.Button") &&
                lock.contains("contentDescription = showUnlockLabel") &&
                lock.contains("onClick(label = showUnlockLabel)"),
        )
        assertFalse(
            "捕获层不得再使用无角色/名称的裸 focusable",
            lock.contains(".focusable(interactionSource = remember { MutableInteractionSource() })"),
        )
        val captureBlock = lock.substringAfter(".matchParentSize()")
            .substringAfter("overlayFocusTarget.modifier()")
            .substringBefore("if (showUnlockButton)")
        assertTrue(
            "全屏捕获层挂载条件化焦点与语义 modifier",
            captureBlock.contains("overlayFocusModifier"),
        )
        assertTrue(
            "条件化 focusable 使用独立 InteractionSource",
            lock.contains("val overlayInteractionSource = remember { MutableInteractionSource() }") &&
                lock.contains("focusable(interactionSource = overlayInteractionSource)"),
        )
    }

    @Test
    fun adjacentClickableControlsUseAtLeastEightDpGap() {
        assertTrue("AppSpacing.controlGap 必须满足 ≥8dp 规范", AppSpacing.controlGap.value >= 8f)
        assertEquals(Spacing.s8.value, AppSpacing.controlGap.value)

        val controls = source("ui/player/PlayerControls.kt")
        val utilityButtons = controls.substringAfter("val utilityButtons")
            .substringBefore("BoxWithConstraints(")
        val bottomChrome = source("ui/player/PlayerBottomChrome.kt")
        assertTrue(
            "底栏工具按钮行改用 AppSpacing.controlGap 统一间距且保留 48dp 热区",
            !utilityButtons.contains("Spacing.s4") &&
                controls.contains("PlayerUtilityButtonRow(") &&
                bottomChrome.contains("horizontalArrangement = Arrangement.spacedBy(") &&
                bottomChrome.contains("space = AppSpacing.controlGap") &&
                bottomChrome.contains("horizontalScroll(rememberScrollState())"),
        )
        val mediaInfo = source("ui/player/QueueMediaInfoSection.kt")
        assertTrue(
            "媒体信息操作 FlowRow 间距改用 AppSpacing.controlGap",
            !mediaInfo.contains("Arrangement.spacedBy(Spacing.s4)") &&
                countOccurrences(mediaInfo, "Arrangement.spacedBy(AppSpacing.controlGap)") == 2,
        )
        val abRepeat = source("ui/player/QueueAbRepeatSection.kt")
        assertTrue(
            "A-B 循环按钮 FlowRow 间距改用 AppSpacing.controlGap",
            !abRepeat.contains("Arrangement.spacedBy(Spacing.s4)") &&
                countOccurrences(abRepeat, "Arrangement.spacedBy(AppSpacing.controlGap)") == 2,
        )
        val notification = source("ui/player/PlayerNotificationPermission.kt")
        val notificationFlowRow = notification.substringAfter("FlowRow(")
            .substringBefore(") {")
        assertTrue(
            "录屏通知缺失弹窗 FlowRow 横纵间距 ≥8dp 且不再使用 4dp",
            notificationFlowRow.contains("verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap)") &&
                notificationFlowRow.contains("horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap)") &&
                !notification.contains("Arrangement.spacedBy(Spacing.s4)"),
        )
        val recording = source("ui/player/PlayerScreenRecording.kt")
        val legacyDialog = recording.substringAfter("private fun PlayerRecordingLegacyAudioDialog")
            .substringBefore("internal fun rememberScreenRecordingResultEffect")
        assertTrue(
            "录屏 API 26–28 版本提示弹窗按钮使用 AppTextButton 与 48dp 触达高度且不出现 4dp 间距",
            legacyDialog.contains("AppTextButton(") &&
                legacyDialog.contains("Modifier.heightIn(min = AppComponentTokens.TouchTarget)") &&
                !legacyDialog.contains("Spacing.s4") &&
                !recording.contains("Arrangement.spacedBy(Spacing.s4)"),
        )
    }

    @Test
    fun queueLazyColumnDeclaresStableContentTypeForEveryItem() {
        val raw = rawSource("ui/player/QueueSheet.kt")
        val itemBlocks = KotlinSourceScanner.callBlocks(raw, "item")
        assertEquals("队列弹层应保留五个固定 item 区块", 5, itemBlocks.size)
        assertTrue(
            "每个 item 必须声明 contentType",
            itemBlocks.all { it.text.contains("contentType =") },
        )
        val indexedBlocks = KotlinSourceScanner.callBlocks(raw, "itemsIndexed")
        assertEquals(1, indexedBlocks.size)
        assertTrue(
            "队列 itemsIndexed 必须声明 contentType",
            indexedBlocks.single().text.contains("contentType =") &&
                indexedBlocks.single().text.contains("\"queue_item\""),
        )
    }

    @Test
    fun landscapeAudioBudgetCountsChromeFontScaleAndLyrics() {
        val fullHeight = resolveLandscapeAudioContentBudget(
            artworkSizeDp = 160,
            fontScale = 1f,
            availableHeightDp = 300f,
            hasLyrics = false,
            hasDirectory = false,
        )
        assertEquals(160, fullHeight.artworkSizeDp)
        assertEquals(0, fullHeight.lyricsMaxLines)

        val withLyricsAndDirectory = resolveLandscapeAudioContentBudget(
            artworkSizeDp = 160,
            fontScale = 1f,
            availableHeightDp = 300f,
            hasLyrics = true,
            hasDirectory = true,
        )
        assertEquals(108, withLyricsAndDirectory.artworkSizeDp)
        assertEquals(1, withLyricsAndDirectory.lyricsMaxLines)

        val largeFont = resolveLandscapeAudioContentBudget(
            artworkSizeDp = 160,
            fontScale = 2f,
            availableHeightDp = 360f,
            hasLyrics = true,
            hasDirectory = true,
        )
        assertEquals(72, largeFont.artworkSizeDp)
        assertEquals(1, largeFont.lyricsMaxLines)

        val largeFontNoLyrics = resolveLandscapeAudioContentBudget(
            artworkSizeDp = 160,
            fontScale = 2f,
            availableHeightDp = 360f,
            hasLyrics = false,
            hasDirectory = true,
        )
        assertEquals(80, largeFontNoLyrics.artworkSizeDp)
        assertEquals(0, largeFontNoLyrics.lyricsMaxLines)

        val invalidHeight = resolveLandscapeAudioContentBudget(
            artworkSizeDp = 160,
            fontScale = 2f,
            availableHeightDp = 0f,
            hasLyrics = true,
            hasDirectory = true,
        )
        assertEquals(80, invalidHeight.artworkSizeDp)
        assertEquals(2, invalidHeight.lyricsMaxLines)
    }

    @Test
    fun landscapeAudioBudgetUsesTokensAndClampsLyricsLines() {
        val audio = source("ui/player/PlayerAudioLayout.kt")
        val budget = audio.substringAfter("internal fun resolveLandscapeAudioContentBudget(")
            .substringBefore("@Composable\nfun AudioPlayerLayout(")
        assertFalse(
            "横屏音频预算不得保留 72f/64f 裸数值",
            budget.contains("72f") || budget.contains("64f"),
        )
        assertTrue(
            "横屏音频预算引用 AppSpacing/TouchTarget/最小封面 token 并计入标题与目录高度",
            budget.contains("AppSpacing.cardGap") &&
                budget.contains("AppSpacing.tightGap") &&
                budget.contains("AppComponentTokens.TouchTarget") &&
                budget.contains("AppPlayerLayout.landscapeArtworkMinSize") &&
                budget.contains("LANDSCAPE_AUDIO_TITLE_LINE_HEIGHT_DP") &&
                budget.contains("safeFontScale"),
        )
        val landscape = audio.substringAfter("if (isLandscape) {")
            .substringBefore("PortraitAudioLayout(")
        assertTrue(
            "横屏左侧内容必须经预算收缩封面并把歌词行数交给 AudioLyricsView",
            landscape.contains("resolveLandscapeAudioContentBudget(") &&
                landscape.contains("artworkSizeDp = contentBudget.artworkSizeDp") &&
                landscape.contains("maxLines = contentBudget.lyricsMaxLines"),
        )
        assertTrue(
            "横屏中心控制组容器必须保留 contentHorizontal 加 TV 过扫描水平内边距",
            landscape.contains(
                ".padding(horizontal = AppPlayerLayout.contentHorizontal + tvOverscanHorizontal)",
            ),
        )
    }
}
