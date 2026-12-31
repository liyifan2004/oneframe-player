/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取主源码 ui/player 下播放器相关文件与中英 strings_player.xml；依赖主源码纯规则 planEqualizerBandUpdate/shouldPersistEqualizerBandCommit
[OUTPUT]: 导出 PlayerEleventhRoundStructureTest（均衡器松手落盘、旋转不复位控制层/轨道/AB、播放页偏好 IO 读取、弹层反馈 HUD 浮层与弹层窗口默认参数全局 AppNoticeHost、播放器对话框弹层化与无 legacy 外观覆盖、外挂入口按媒体类型显隐、共享分区标题、遮罩 token（无痕徽标取 scrim、锁定捕获层不遮屏且入口取 scrimStrong/overlayText）与交互时序常量、步进按钮动态播报、48dp 触达与目录最小宽、详情语义与错误页按钮、弹层先关旧再开与焦点恢复、弹层切换焦点记录与标签弹层纳入 modalVisible 阻塞退焦等结构门禁）
[POS]: test/ui/player 的第十一轮复验结构门禁。经词法遮蔽与纯函数断言锁定本轮修复的接线与行为，防止回退。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import com.liyifan.oneframe.domain.AudioEqualizerPolicy
import com.liyifan.oneframe.domain.EqualizerPreset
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

class PlayerEleventhRoundStructureTest {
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

    private fun countOccurrences(text: String, needle: String): Int {
        var count = 0
        var index = text.indexOf(needle)
        while (index >= 0) {
            count++
            index = text.indexOf(needle, index + needle.length)
        }
        return count
    }

    @Test
    fun equalizerCommitPersistsEvenWhenPreviewAlreadyUpdatedUiValue() {
        val initial = AudioEqualizerPolicy.resetCustom()
        val first = planEqualizerBandUpdate(currentValues = initial, index = 1, level = 3)
        assertTrue("首次改值 plan.changed 应为 true", first.changed)
        assertEquals(3, first.updatedValues[1])
        assertEquals(EqualizerPreset.CUSTOM, first.assignedPreset)
        assertTrue("首次应用成功提交必须落盘", shouldPersistEqualizerBandCommit(changed = true, applied = true))
        assertFalse("首次引擎应用失败不得落盘", shouldPersistEqualizerBandCommit(changed = true, applied = false))

        val commitAfterPreview = planEqualizerBandUpdate(
            currentValues = first.updatedValues,
            index = 1,
            level = 3,
        )
        assertFalse("预览已更新 UI 值后松手提交 changed 为 false", commitAfterPreview.changed)
        assertTrue(
            "预览已改 UI 值后松手提交仍必须写盘",
            shouldPersistEqualizerBandCommit(changed = commitAfterPreview.changed, applied = false),
        )

        val actions = source("ui/player/PlayerEqualizerActions.kt")
        assertTrue(
            "updateBand 必须经纯函数计划并判定提交持久化",
            actions.contains("planEqualizerBandUpdate(") &&
                actions.contains("shouldPersistEqualizerBandCommit(") &&
                actions.contains("val persistedPreset"),
        )
    }

    @Test
    fun rotationReuseKeepsControlsTracksAbAndSheetsUntilRealMediaChange() {
        val screen = source("ui/player/PlayerScreen.kt")
        val closeIndex = screen.indexOf("ui.closeAllSheets()")
        assertTrue("切集需关闭弹层", closeIndex >= 0)
        val firstGuardStart = screen.lastIndexOf("if (mediaChanged) {", closeIndex)
        assertTrue("切集重置必须由 mediaChanged 守卫", firstGuardStart >= 0 && closeIndex - firstGuardStart < 200)
        val firstGuard = screen.substring(firstGuardStart, (firstGuardStart + 420).coerceAtMost(screen.length))
        assertTrue(
            "仅在真正切集时关闭弹层、清除手动轨道覆盖与 A-B 回环跟踪",
            firstGuard.contains("ui.closeAllSheets()") &&
                firstGuard.contains("itemUi.applyManualTrackOverride(false)") &&
                firstGuard.contains("restoredTrackItemKey = null") &&
                firstGuard.contains("itemUi.resetAbLoopTracking()"),
        )
        val controlsGuard = screen.indexOf("if (mediaChanged) {\n            ui.applyControlsVisible")
        assertTrue("控制层可见性重置必须同样由 mediaChanged 守卫", controlsGuard >= 0)
        assertFalse(
            "不得在切集 LaunchedEffect 中无条件关闭弹层",
            screen.contains("ui.closeAllSheets()\n        itemUi.applyManualTrackOverride(false)"),
        )
        assertFalse(
            "不得在切集 LaunchedEffect 中无条件重置控制层",
            screen.contains("lyricsState.restoreForItem(item.id, item.uri)\n        ui.applyControlsVisible"),
        )
    }

    @Test
    fun gestureHintPrefsAndNotificationPermissionReadOnIo() {
        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "手势提示偏好读取与写入必须在 Dispatchers.IO 内完成",
            layout.contains("withContext(Dispatchers.IO)") &&
                layout.contains("GESTURE_HINT_PREF_KEY"),
        )
        assertFalse(
            "布局组合期不得 remember SharedPreferences 并在主线程读取",
            layout.contains("val gestureHintPrefs = remember"),
        )
        val notification = source("ui/player/PlayerNotificationPermission.kt")
        assertTrue(
            "通知权限提示标记读取必须经 Dispatchers.IO 异步完成",
            notification.contains("withContext(Dispatchers.IO)") &&
                notification.contains("store.isPrompted()"),
        )
    }

    @Test
    fun sheetFeedbackOverlayShowsHudAboveOpenBottomSheetAndSheetUsesGlobalNoticeHost() {
        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "布局必须装配弹层反馈浮层并传入弹层可见状态",
            layout.contains("SheetFeedbackOverlay(") &&
                layout.contains("sheetVisible = anySheetVisible"),
        )
        val overlay = layout.substringAfter("fun BoxScope.SheetFeedbackOverlay")
        assertTrue(
            "弹层反馈保留非聚焦 Dialog 浮层承载 HUD",
            overlay.contains("SheetHudDialog(") &&
                overlay.contains("Dialog(") &&
                overlay.contains("FLAG_NOT_FOCUSABLE") &&
                overlay.contains("FLAG_NOT_TOUCH_MODAL") &&
                overlay.contains("WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE"),
        )
        assertFalse(
            "弹层反馈不得再创建独立非聚焦 Snackbar 窗口",
            layout.contains("SheetSnackbarDialog") || overlay.contains("SheetSnackbarDialog("),
        )
        assertFalse(
            "主窗口不得再条件挂载自建 Snackbar 宿主，提示由根部与弹层窗口的全局 AppNoticeHost 呈现",
            layout.contains("if (!isInPip && !modalVisible)") ||
                layout.contains("AppSnackbarHost(") ||
                layout.contains("SnackbarHostState"),
        )
        val sheets = source("ui/player/PlayerSheets.kt")
        assertTrue(
            "弹层宿主在弹层窗口内挂载默认参数 AppNoticeHost 且不消费撤销来源",
            sheets.contains("AppNoticeHost()") &&
                !sheets.contains("LocalPlayerSheetSnackbarHostState") &&
                !sheets.contains("AppSnackbarHost(") &&
                !sheets.contains("UndoOfferSource"),
        )
    }

    @Test
    fun externalSubtitleAndLyricsEntriesFollowMediaTypeWithSharedSectionTitle() {
        val track = source("ui/player/TrackSelectionSheet.kt")
        assertTrue(
            "TrackSelectionSheet 声明媒体类型 CompositionLocal 并按类型隐藏外挂入口",
            track.contains("internal val LocalPlayerMediaType") &&
                track.contains("val mediaType = LocalPlayerMediaType.current") &&
                track.contains("val showExternalSubtitleSection = mediaType != MediaType.AUDIO") &&
                track.contains("val showLyricsSection = mediaType != MediaType.VIDEO") &&
                track.contains("if (showExternalSubtitleSection)") &&
                track.contains("if (showLyricsSection)"),
        )
        val screen = source("ui/player/PlayerScreen.kt")
        assertTrue(
            "PlayerScreen 必须在弹层外提供当前媒体类型",
            screen.contains("CompositionLocalProvider(LocalPlayerMediaType provides item.mediaType)"),
        )
        assertTrue(
            "TrackSelectionSheet 四个分区标题统一复用 PlayerSheetSectionTitle",
            countOccurrences(track, "PlayerSheetSectionTitle(") >= 4,
        )
        val queue = source("ui/player/QueueSheet.kt")
        assertTrue(
            "QueueSheet 分区标题统一复用 PlayerSheetSectionTitle",
            countOccurrences(queue, "PlayerSheetSectionTitle(") >= 2,
        )
        val settings = source("ui/player/PlayerSettingsSheet.kt") + "\n" + source("ui/player/PlayerSettingsTools.kt")
        assertTrue(
            "PlayerSettingsSheet 定义共享 PlayerSheetSectionTitle 并经 PlayerSettingsSection 与媒体工具分区复用",
            settings.contains("internal fun PlayerSheetSectionTitle(") &&
                settings.contains("PlayerSettingsSection(") &&
                countOccurrences(settings, "PlayerSheetSectionTitle(") >= 3,
        )
        assertFalse(
            "弹层分区标题不得再保留 titleSmall 标题分支",
            track.contains("MaterialTheme.typography.titleSmall,\n                color = appColors.textPrimary,\n                modifier = Modifier.semantics { heading() }"),
        )
    }

    @Test
    fun overlayAlphaAndTimingUseTokensAndInteractionTimingConstants() {
        val controls = listOf(
            "ui/player/PlayerControls.kt",
            "ui/player/PlayerTopBarControls.kt",
            "ui/player/PlayerCenterControls.kt",
            "ui/player/PlayerHudViews.kt",
        ).joinToString("\n") { source(it) }
        assertFalse(
            "PlayerControls 不得硬编码 0.64 次级文字或 0.78/0.76 遮罩 alpha",
            controls.contains("Color.White.copy(alpha = 0.64f)") ||
                controls.contains("Color.Black.copy(alpha = 0.78f)") ||
                controls.contains("Color.Black.copy(alpha = 0.76f)"),
        )
        assertTrue(
            "PlayerControls 次级文字与提示胶囊改用 MediaOverlayTokens",
            controls.contains("MediaOverlayTokens.overlayText") &&
                controls.contains("MediaOverlayTokens.scrimStrong") &&
                controls.contains("MediaOverlayTokens.OverlayTextPrimary"),
        )
        val overlays = source("ui/player/PlayerOverlays.kt")
        assertFalse("无痕徽标不得硬编码 0.68 alpha", overlays.contains("alpha = 0.68f"))
        assertTrue(
            "无痕徽标改用 MediaOverlayTokens.scrim 与 OverlayTextPrimary",
            overlays.contains("MediaOverlayTokens.scrim") &&
                overlays.contains("MediaOverlayTokens.OverlayTextPrimary"),
        )
        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertFalse("手势提示不得硬编码 0.78 alpha", layout.contains("Color.Black.copy(alpha = 0.78f)"))
        assertTrue(
            "手势提示改用 MediaOverlayTokens.scrimStrong 与 OverlayTextPrimary",
            layout.contains("MediaOverlayTokens.scrimStrong") &&
                layout.contains("MediaOverlayTokens.OverlayTextPrimary"),
        )
        val lock = source("ui/player/PlayerLockOverlay.kt")
        assertFalse("锁定浮层不得硬编码 0.82 alpha", lock.contains("alpha = 0.82f"))
        assertFalse("锁定浮层不得使用全屏 scrimDense 覆盖画面", lock.contains("MediaOverlayTokens.scrimDense"))
        assertTrue(
            "锁定浮层仅以 scrimStrong 圆底与 overlayText 描边承托边缘解锁入口",
            lock.contains("MediaOverlayTokens.scrimStrong") &&
                lock.contains("MediaOverlayTokens.overlayText") &&
                lock.contains("MediaOverlayTokens.OverlayTextPrimary"),
        )
        val effects = source("ui/player/PlayerScreenEffects.kt")
        assertTrue(
            "自动隐藏与 HUD 停留使用 InteractionTiming 常量",
            effects.contains("InteractionTiming.ControlsAutoHideMs") &&
                effects.contains("InteractionTiming.HudVisibleMs"),
        )
        assertFalse(
            "自动隐藏与 HUD 不得保留手写毫秒数字",
            effects.contains("delay(3_500L)") ||
                effects.contains("delay(5_000L)") ||
                effects.contains("delay(1_100L)"),
        )
        assertTrue(
            "锁定浮层自动隐藏取 InteractionTiming.LockAutoHideMs",
            lock.contains("InteractionTiming.LockAutoHideMs") && !lock.contains("3_000L"),
        )
    }

    @Test
    fun speedRulerRetainsExistingRangeAndDropsLegacyControls() {
        val speedPanel = source("ui/player/PlayerSpeedSheet.kt")
        assertTrue(
            "倍速专属面板必须改用 AppRuler 刻度尺并保持 0.25×–4.0× 与 0.05 吸附和松手提交",
            speedPanel.contains("AppRuler(") &&
                speedPanel.contains("PlaybackSpeedPolicy.MIN_SPEED..PlaybackSpeedPolicy.MAX_SPEED") &&
                speedPanel.contains("PlaybackSpeedPolicy.FINE_STEP") &&
                speedPanel.contains("PlaybackSpeedPolicy.RULER_MAJOR_SPEEDS") &&
                speedPanel.contains("minorTickStep = PlaybackSpeedPolicy.RULER_MINOR_TICK_STEP") &&
                speedPanel.contains("PlaybackSpeedPolicy.snapToFineStep(") &&
                speedPanel.contains("selectSpeed(value, commit = false)") &&
                speedPanel.contains("onValueChangeFinished = { selectSpeed(draftSpeed, commit = true) }"),
        )
        assertTrue(
            "倍速面板不得保留胶囊堆、加减按钮与旧滑杆",
            !speedPanel.contains("ChoiceChip") &&
                !speedPanel.contains("AppSlider(") &&
                !speedPanel.contains("seekPressRepeat"),
        )
        val speedSection = source("ui/player/PlayerSettingsSpeedSection.kt")
        assertTrue(
            "播放设置速度分区的当前倍速入口只打开倍速专属面板",
            speedSection.contains("callbacks.onOpenSpeedSheet") &&
                !speedSection.contains("AppSlider("),
        )
    }

    @Test
    fun timerPanelUsesRulerCountdownAndEndOfCurrentSwitch() {
        val timer = source("ui/player/BrightnessTimerSheets.kt")
        assertTrue(
            "睡眠定时面板必须使用 0–120 分钟步长 1 的 AppRuler 刻度尺与圆形可点主刻度标签",
            timer.contains("AppRuler(") &&
                timer.contains("0f..SleepTimerPolicy.RULER_MAX_MINUTES.toFloat()") &&
                timer.contains("step = 1f") &&
                timer.contains("minorTickStep = SleepTimerPolicy.RULER_STRONG_STEP_MINUTES.toFloat()") &&
                timer.contains("SleepTimerPolicy.RULER_MAJOR_MINUTES.map") &&
                timer.contains("SleepTimerPolicy.RULER_STRONG_MINUTES.map") &&
                timer.contains("circularLabels = true") &&
                timer.contains("onSelectMinutes(target)"),
        )
        assertTrue(
            "睡眠定时面板必须显示与呼出控件同源的实时倒计时与「定时到本集结束」开关行",
            timer.contains("remainingText: String?") &&
                timer.contains("state.remainingText != null -> state.remainingText") &&
                timer.contains("AppSwitch(") &&
                timer.contains("player_timer_end_of_current_row_title"),
        )
        assertTrue(
            "睡眠定时面板不得保留旧的单选列表、自定义 ±5 步进与分散开始按钮",
            !timer.contains("CustomDurationSection") &&
                !timer.contains("TimerOptionRow") &&
                !timer.contains("player_timer_start") &&
                !timer.contains("onSelectCustom"),
        )
    }

    @Test
    fun trackOffsetStepButtonsExposeStateDescriptions() {
        val track = source("ui/player/TrackSelectionSheet.kt")
        assertTrue(
            "字幕偏移步进按钮携带当前偏移 stateDescription",
            track.contains("val offsetButtonModifier = Modifier.semantics") &&
                track.contains("stateDescription = offsetStateDescription") &&
                countOccurrences(track, "modifier = offsetButtonModifier") >= 4,
        )
    }

    @Test
    fun minimumTouchTargetsAndAudioDirectoryWidthAreEnforced() {
        val layout = source("ui/player/PlayerScreenLayout.kt")
        val gestureHint = layout.substringAfter("fun GestureHintBanner")
            .substringBefore("fun RecordingIndicator")
        assertTrue(
            "手势提示点击表面至少 48dp 高",
            gestureHint.contains("heightIn(min = AppComponentTokens.TouchTarget)"),
        )
        val recording = layout.substringAfter("fun RecordingIndicator")
            .substringBefore("private const val GESTURE_HINT_PREFERENCES_NAME")
        assertTrue(
            "录像停止按钮与指示条至少 48dp 高",
            recording.contains("heightIn(min = AppComponentTokens.TouchTarget)"),
        )
        val audio = source("ui/player/PlayerAudioLayout.kt")
        assertTrue(
            "音频目录链接复用 AppTextButton 并保持至少 48dp 最小宽",
            audio.contains("AppTextButton(") &&
                audio.contains("minWidth = AppComponentTokens.TouchTarget"),
        )
    }

    @Test
    fun mediaInfoDetailSemanticsAndErrorViewsAreAccessible() {
        assertStateViewDialogContracts()
        assertNotificationDialogContracts()
        val resDir = resolveResDir()
        val zh = File(resDir, "values/strings_player.xml").readText(Charsets.UTF_8)
        val en = File(resDir, "values-en/strings_player.xml").readText(Charsets.UTF_8)
        listOf("player_error_detail_expanded", "player_error_detail_collapsed").forEach { key ->
            assertTrue("中文缺少资源 $key", zh.contains("name=\"$key\""))
            assertTrue("英文缺少资源 $key", en.contains("name=\"$key\""))
        }
    }

    private fun assertStateViewDialogContracts() {
        val stateViews = source("ui/player/PlayerStateViews.kt")
        assertSourceAll(
            "详情开关带展开/收起 stateDescription",
            stateViews,
            "player_error_detail_expanded",
            "player_error_detail_collapsed",
            "stateDescription = detailStateDescription",
        )
        val detailBlock = stateViews.substringAfter("R.string.player_error_detail_format")
            .substringBefore("}")
        assertTrue("技术详情文本声明 polite liveRegion", detailBlock.contains("liveRegion = LiveRegionMode.Polite"))
        assertTrue("加载失败页图标改用 ErrorOutline", stateViews.contains("AppIcons.ErrorOutline"))
        val errorContent = stateViews.substringAfter("fun PlayerErrorContent")
        assertTrue("加载失败页主按钮与次按钮统一满宽", countOccurrences(errorContent, ".fillMaxWidth()") >= 4)
        assertFalse(
            "加载失败页主按钮不得使用旧焦点包装写法",
            errorContent.contains("modifier = Modifier.then(primaryButtonFocus.modifier())"),
        )
        val removeDialog = stateViews.substringAfter("internal fun RemoveCurrentMediaDialog")
            .substringBefore("fun PlayerErrorContent")
        assertSourceAll(
            "RemoveCurrentMediaDialog 保留 AppAlertDialog 并支持 returnFocusRequester",
            removeDialog,
            "AppAlertDialog(",
            "returnFocusRequester = returnFocusRequester",
            "text = dialogTitle",
        )
        assertSourceNone(
            "RemoveCurrentMediaDialog 移除组件自身 legacy 外观覆盖",
            removeDialog,
            "MaterialTheme.shapes.extraLarge",
            "appColors.surfaceElevated",
            "titleContentColor",
            "textContentColor",
            "MaterialTheme.typography",
        )
        assertSourceAll(
            "错误遮罩移除按钮可挂焦点请求器供弹窗关闭归还",
            stateViews,
            "removeActionFocusRequester: FocusRequester? = null",
            "removeActionFocusRequester",
        )
    }

    private fun assertNotificationDialogContracts() {
        val notification = source("ui/player/PlayerNotificationPermission.kt")
        val missingDialog = notification.substringAfter("private fun RecordingNotificationMissingDialog")
            .substringBefore("fun BackgroundPlaybackNotificationPromptEffect")
        assertSourceAll(
            "录屏通知缺失弹窗改为 AppBottomSheet 自定义内容：paneTitle/heading/liveRegion 与破坏/次要/幽灵按钮",
            missingDialog,
            "AppBottomSheet(",
            "paneTitle = title",
            "Modifier.semantics { heading() }",
            "Modifier.semantics { liveRegion = LiveRegionMode.Polite }",
            "AppButtonVariant.Destructive",
            "AppButtonVariant.Secondary",
            "AppButtonVariant.Ghost",
            "onDismissRequest = onKeepRecording",
        )
        assertFalse("通知权限文件不得继续使用 AppAlertDialog", notification.contains("AppAlertDialog("))
        val rationaleDialog = notification.substringAfter("internal fun PlayerNotificationPermissionDialog")
        assertSourceAll(
            "通知权限说明改为 AppConfirmSheet 纯确认弹层并经 confirmStateDescription 保留允许状态描述",
            rationaleDialog,
            "AppConfirmSheet(",
            "AppConfirmSheetTexts(",
            "R.string.player_notification_rationale_title",
            "R.string.player_notification_allow",
            "R.string.player_notification_later",
            "confirmStateDescription = allowStateDescription",
            "onDismiss = onLater",
        )
        val overlays = source("ui/player/PlayerOverlays.kt")
        assertSourceAll(
            "无痕关闭确认改为 AppConfirmSheet 纯确认并经 rememberFocusReturnOnDismiss 归还徽标焦点",
            overlays,
            "AppConfirmSheet(",
            "AppConfirmSheetTexts(",
            "R.string.player_incognito_disable_title",
            "rememberFocusReturnOnDismiss(",
            "visible = confirmDisableIncognito",
            "restoreRequester = badgeFocusRequester",
        )
        assertSourceNone(
            "无痕确认不得继续使用 AppAlertDialog 或 returnFocusRequester",
            overlays,
            "AppAlertDialog(",
            "returnFocusRequester = badgeFocusRequester",
        )
    }

    @Test
    fun sheetSwitchClosesOldSheetBeforeOpeningNextAndRestoresQueueFocus() {
        val state = source("ui/player/PlayerScreenState.kt")
        assertTrue(
            "状态容器提供 pendingSheet 与先关旧再开的意图方法",
            state.contains("var pendingSheet by mutableStateOf<PlayerSheet?>(null)") &&
                state.contains("fun switchSheetAfterCurrentCloses(sheet: PlayerSheet)") &&
                state.contains("fun consumePendingSheet(): PlayerSheet?") &&
                state.contains("fun restoreActiveSheet(sheetName: String?)") &&
                state.contains("state.activeSheet?.name ?:"),
        )
        val screen = source("ui/player/PlayerScreen.kt")
        assertTrue(
            "PlayerScreen 等待旧弹层退场后再打开 pendingSheet",
            screen.contains("LaunchedEffect(ui.pendingSheet, ui.activeSheet)") &&
                screen.contains("while (sheetStates.anySheetVisible())") &&
                screen.contains("ui.openSheet(next)"),
        )
        val queue = source("ui/player/QueueSheet.kt")
        assertTrue(
            "队列 LazyColumn 启用 focusRestorer 在删除聚焦行后恢复焦点",
            queue.contains(".focusRestorer()"),
        )
        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "弹层焦点归还记录按 activeSheet 更新 lastOpenSheet",
            layout.contains("LaunchedEffect(item.id, modalVisible, ui.activeSheet, keyboardOrTelevisionInput)"),
        )
    }

    @Test
    fun settingsPanelIsSingleLayerWithoutSecondarySheetNavigation() {
        val actions = source("ui/player/PlayerScreenActions.kt")
        assertTrue(
            "播放设置面板仅当前倍速与音轨字幕入口可先关旧再开对应弹层，其余项不得切换到其他弹层",
            actions.contains("switchSheetAfterCurrentCloses(PlayerSheet.SPEED)") &&
                actions.contains("switchSheetAfterCurrentCloses(PlayerSheet.TRACKS)") &&
                !actions.contains("switchSheetAfterCurrentCloses(PlayerSheet.SETTINGS)") &&
                !actions.contains("switchSheetAfterCurrentCloses(PlayerSheet.VOLUME)") &&
                !actions.contains("switchSheetAfterCurrentCloses(PlayerSheet.TIMER)") &&
                !actions.contains("switchSheetAfterCurrentCloses(PlayerSheet.QUEUE)") &&
                !actions.contains("openBrightnessSheetFromSettings") &&
                !actions.contains("openTimerSheetFromSettings"),
        )
        assertTrue(
            "播放设置面板不再保留队列的二级入口，音轨字幕入口直接复用 openTracksSheet",
            !actions.contains("openTracksSheetFromSettings") &&
                !actions.contains("openQueueSheetFromSettings"),
        )
        val settings = source("ui/player/PlayerSettingsSheet.kt")
        assertTrue(
            "播放设置面板单层滚动并承载音轨字幕入口，不再保留定时/队列/亮度二级入口",
            settings.contains("verticalScroll(rememberScrollState())") &&
                settings.contains("onTracksClick") &&
                !settings.contains("onTimerClick") &&
                !settings.contains("onQueueClick") &&
                !settings.contains("onBrightnessClick"),
        )
        assertTrue(
            "亮度改为面板内联滑杆",
            settings.contains("PlayerSettingsSliderRow(") &&
                settings.contains("R.string.player_brightness_slider_description"),
        )
    }

    @Test
    fun trackSheetLimitsHeightScrollsBodyAndFixesDoneFooter() {
        val track = source("ui/player/TrackSelectionSheet.kt")
        val scrollIndex = track.indexOf("verticalScroll(scrollState)")
        val doneIndex = track.indexOf("R.string.player_action_done")
        assertTrue(
            "音轨字幕弹层内容区必须可滚动且外层以 weight(fill = false) 限高",
            track.contains(".weight(1f, fill = false)") &&
                scrollIndex >= 0,
        )
        assertTrue(
            "底部「完成」按钮必须位于滚动内容区之外且在其后固定渲染，并可滚动时展示底部渐隐提示",
            doneIndex > scrollIndex &&
                track.contains("PLAYER_SHEET_CARD_HORIZONTAL_INSET") &&
                track.contains("PLAYER_SHEET_CARD_MAX_HEIGHT_FRACTION") &&
                track.contains("if (scrollState.canScrollForward)") &&
                track.contains("AppSize.ScrollHintFadeHeight") &&
                track.contains("Brush.verticalGradient("),
        )
        val sheets = source("ui/player/PlayerSheets.kt")
        assertTrue(
            "音轨字幕弹层宿主必须启用 cardInset 卡片宽度与最大高度限制",
            sheets.contains("cardInset = true") &&
                sheets.contains("sheetMaxWidth = cardBounds.maxWidth") &&
                sheets.contains("PLAYER_SHEET_CARD_HORIZONTAL_INSET * 2") &&
                sheets.contains("Modifier.heightIn(max = it)"),
        )
    }
}
