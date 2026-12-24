/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；依赖主源码 ui.player（shouldStackSpeedScopeChips、playerTrackRestoreKey、isEngineMediaSameAsItem、shouldClearPlaybackForNextItem、resolvePlayerCenterControlsLayout）与 ui.theme（AppPlayerLayout、AppComponentTokens、AppSpacing）；读取 ui/player 关键文件、playback/PlaybackService.kt 与 ui/theme/ComponentTokens.kt
[OUTPUT]: 导出 PlayerRound19StructureTest（标签弹层先关设置再开与 modalVisible 焦点按序归还、步进按钮自适应胶囊、倍速作用域芯片单列策略、底栏定时/A-B 状态行不溢出、音频中心控制组 304dp 紧凑阈值与五键可操作、媒体键 itemId+uri 切换重置与轨道恢复键、同一媒体重播保留字幕与轨道覆盖、错误/加载页退出清理会话、系统栏 API 26 深色 scrim 图标配色，11 个用例）
[POS]: test/ui/player 的第十九轮验收修复门禁。锁定 A11y 焦点归还、窄宽与大字号布局自适应、网络直链换 URI 重置、轨道恢复竞态与会话清理的接线和纯规则。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppPlayerLayout
import com.liyifan.oneframe.ui.theme.AppSpacing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlayerRound19StructureTest {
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

    @Test
    fun speed_scope_chips_stack_on_large_font_or_narrow_width() {
        assertFalse(shouldStackSpeedScopeChips(availableWidthDp = 320f, fontScale = 1f))
        assertFalse(shouldStackSpeedScopeChips(availableWidthDp = 300f, fontScale = 1f))
        assertTrue(shouldStackSpeedScopeChips(availableWidthDp = 299f, fontScale = 1f))
        assertFalse(shouldStackSpeedScopeChips(availableWidthDp = 411f, fontScale = 1.29f))
        assertTrue(shouldStackSpeedScopeChips(availableWidthDp = 411f, fontScale = 1.3f))
        assertTrue(shouldStackSpeedScopeChips(availableWidthDp = 411f, fontScale = 2f))
        assertFalse(shouldStackSpeedScopeChips(availableWidthDp = 411f, fontScale = Float.NaN))
        assertTrue(shouldStackSpeedScopeChips(availableWidthDp = Float.NaN, fontScale = 1.3f))

        val sheet = source("ui/player/PlayerSettingsSheet.kt")
        assertTrue(
            "播放设置分段行以 selectableGroup + 等宽 weight(1f) 芯片承载枚举选择",
            sheet.contains("internal fun <T> PlayerSettingsSegmentedRow(") &&
                sheet.contains("selectableGroup()") &&
                sheet.contains("ChoiceChip(") &&
                sheet.contains("Modifier") &&
                Regex("""Modifier\s*\.weight\(1f\)""").containsMatchIn(sheet) &&
                !sheet.contains("expand ="),
        )
        val speed = source("ui/player/PlayerSettingsSpeedSection.kt")
        assertTrue(
            "播放速度分区经 PlayerSettingsSegmentedRow 呈现倍速生效范围",
            speed.contains("PlayerSettingsSegmentedRow(") &&
                speed.contains("SpeedApplyScope.CURRENT_MEDIA") &&
                speed.contains("SpeedApplyScope.REMEMBER_GLOBALLY"),
        )
        val chip = source("ui/components/ChoiceChip.kt")
        assertTrue(
            "ChoiceChip 文本允许最多三行在大字号窄宽下完整显示选项含义",
            chip.contains("maxLines = 3,"),
        )
    }

    @Test
    fun audio_center_controls_switch_to_compact_layout_below_304dp() {
        val normal = resolvePlayerCenterControlsLayout(availableWidthDp = 304f)
        assertFalse(normal.compact)
        assertEquals(48f, normal.secondaryButtonSizeDp, 0f)
        assertEquals(52f, normal.stepButtonMinWidthDp, 0f)
        assertEquals(72f, normal.primaryButtonSizeDp, 0f)
        assertEquals(36f, normal.primaryButtonCornerRadiusDp, 0f)
        assertEquals(8f, normal.gapDp, 0f)

        val compactAt320 = resolvePlayerCenterControlsLayout(availableWidthDp = 272f)
        assertTrue(
            "320dp 屏幕扣除左右 24dp 安全边距后可用 272dp 必须切换紧凑布局",
            compactAt320.compact,
        )
        assertEquals(48f, compactAt320.secondaryButtonSizeDp, 0f)
        assertEquals(48f, compactAt320.stepButtonMinWidthDp, 0f)
        assertEquals(48f, compactAt320.primaryButtonSizeDp, 0f)
        assertEquals(24f, compactAt320.primaryButtonCornerRadiusDp, 0f)
        assertEquals(4f, compactAt320.gapDp, 0f)
        val compactBaseWidth = compactAt320.secondaryButtonSizeDp * 2f +
            compactAt320.stepButtonMinWidthDp * 2f +
            compactAt320.primaryButtonSizeDp +
            compactAt320.gapDp * 4f
        assertTrue(
            "紧凑五键基础总宽必须不超过 320dp 可用宽度 272dp",
            compactBaseWidth <= 272f,
        )

        assertTrue(resolvePlayerCenterControlsLayout(303.9f).compact)
        assertTrue(resolvePlayerCenterControlsLayout(0f).compact)
        assertTrue(resolvePlayerCenterControlsLayout(-10f).compact)
        assertTrue(resolvePlayerCenterControlsLayout(Float.NaN).compact)
        assertFalse(resolvePlayerCenterControlsLayout(Float.POSITIVE_INFINITY).compact)

        val controls = source("ui/player/PlayerCenterControls.kt")
        val center = controls.substringAfter("fun PlayerCenterControls")
            .substringBefore("fun PlayerBottomControls(")
        assertTrue(
            "中心控制组必须经 BoxWithConstraints 以实际可用宽度解析紧凑布局",
            center.contains("BoxWithConstraints(modifier = modifier)") &&
                center.contains("resolvePlayerCenterControlsLayout(") &&
                center.contains("availableWidthDp = maxWidth.value") &&
                center.contains("AppPlayerLayout.compactCenterSecondaryButtonSize") &&
                center.contains("AppPlayerLayout.compactCenterStepButtonSize") &&
                center.contains("AppPlayerLayout.compactCenterPrimaryButtonSize") &&
                center.contains("AppSpacing.compactControlGap"),
        )
        assertEquals(48f, AppPlayerLayout.compactCenterPrimaryButtonSize.value, 0f)
        assertEquals(304f, AppPlayerLayout.centerControlsRequiredWidth.value, 0f)
        assertEquals(48f, AppComponentTokens.IconButtonSize.value, 0f)
        assertEquals(4f, AppSpacing.compactControlGap.value, 0f)
    }

    @Test
    fun seek_step_button_is_adaptive_capsule_without_clipping_text() {
        val controls = source("ui/player/PlayerCenterControls.kt")
        val stepButton = controls.substringAfter("private fun SeekStepButton")
            .substringBefore("@Composable\nfun PlayerCenterControls")
        assertTrue(
            "步进按钮改为 widthIn(min) + heightIn(min) 自适应胶囊并随文字增长",
            stepButton.contains("widthIn(min = minWidth)") &&
                stepButton.contains("heightIn(min = size)") &&
                stepButton.contains("AppPlayerLayout.stepButtonSize") &&
                stepButton.contains("AppPlayerLayout.stepButtonCornerRadius") &&
                stepButton.contains("softWrap = false") &&
                !stepButton.contains(".size(AppPlayerLayout.stepButtonSize)"),
        )
        assertEquals(52f, AppPlayerLayout.stepButtonSize.value, 0f)
        assertEquals(28f, AppPlayerLayout.stepButtonCornerRadius.value, 0f)
    }

    @Test
    fun bottom_status_row_keeps_timer_shrinkable_and_ab_fixed() {
        val controls = source("ui/player/PlayerControls.kt")
        assertTrue(
            "底栏定时状态行必须接收 stackControls 与 shouldStackBottomControls 联动",
            controls.contains("stackControls = stackControls,") &&
                source("ui/player/PlayerChromeLayout.kt").contains("shouldStackBottomControls(") &&
                controls.contains("stackControls: Boolean = false"),
        )
        val row = controls.substringAfter("private fun BottomTimerLabelRow")
            .substringBefore("private fun LivePlayerSeekBar")
        assertTrue(
            "定时 + A-B 双状态行在 stackControls 时上下排布，否则单行中定时子行 weight(1f, fill=false) 限行、A-B 固定不压缩",
            row.contains("if (stackControls)") &&
                row.contains("timerBadge(Modifier.weight(1f, fill = false))") &&
                row.contains("abBadge(Modifier)") &&
                row.contains("maxLines = 2") &&
                row.contains("overflow = TextOverflow.Ellipsis") &&
                row.contains("maxLines = 1") &&
                row.contains("softWrap = false"),
        )
    }

    @Test
    fun tag_dialog_closes_settings_before_opening_and_returns_focus_in_order() {
        val screen = source("ui/player/PlayerScreen.kt")
        assertTrue(
            "打开标签先关闭设置弹层并登记 pendingTagOpen，等待弹层退场后再打开标签弹层",
            Regex("""actions\.closeSettingsSheet\(\)\s*pendingTagOpen = true""").containsMatchIn(screen) &&
                screen.contains("LaunchedEffect(pendingTagOpen, ui.activeSheet, tagState.visible)") &&
                screen.contains("while (sheetStates.anySheetVisible())") &&
                screen.contains("controller.open(listOf(item.id))") &&
                screen.contains("val controller = tagController"),
        )
        assertTrue(
            "PlayerScreen 为标签弹层保存并传入 returnFocusRequester",
            screen.contains("val tagDialogReturnFocusRequester = remember { FocusRequester() }") &&
                screen.contains("returnFocusRequester = tagDialogReturnFocusRequester") &&
                screen.contains("tagDialogVisible = tagState.visible || pendingTagOpen") &&
                screen.contains("tagDialogReturnFocusRequester = tagDialogReturnFocusRequester"),
        )
        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "PlayerScreenLayout 退焦 effect 仅在弹层与标签弹层统一模态关闭后才请求主窗口设置触发或主播放键",
            layout.contains("LaunchedEffect(item.id, modalVisible, ui.activeSheet, keyboardOrTelevisionInput)") &&
                layout.contains("if (modalVisible)") &&
                layout.contains("ui.activeSheet?.let { lastOpenSheet = it }"),
        )
        val effect = layout.substringAfter("if (modalVisible)")
            .substringBefore("val centerControlsVisible")
        assertTrue(
            "标签关闭后按序归还设置触发焦点并在失败时回退主播放键",
            effect.contains("requestFocusWithRetry(triggerTarget,") &&
                effect.contains("focusManager)") &&
                effect.contains("videoPlayPauseFocusTarget") &&
                effect.contains("audioPlayPauseFocusTarget"),
        )
        assertTrue(
            "设置触发节点同时绑定标签弹层 returnFocusRequester",
            layout.contains("tagDialogReturnFocusRequester != null") &&
                layout.contains("Modifier.focusRequester(tagDialogReturnFocusRequester)") &&
                layout.contains("settingsTriggerFocusTarget.modifier().then("),
        )
    }

    @Test
    fun media_key_uses_item_id_and_uri_and_resets_on_uri_change() {
        assertEquals("5|https://example.com/a.mp4", playerMediaAssociationKey(5L, "https://example.com/a.mp4"))
        val screen = source("ui/player/PlayerScreen.kt")
        assertTrue(
            "媒体切换判定使用 itemId|uri 媒体键而非仅 item.id",
            screen.contains("val itemMediaKey = playerMediaAssociationKey(item.id, item.uri)") &&
                screen.contains("var lastPlayedMediaKey by remember { mutableStateOf(itemMediaKey) }") &&
                screen.contains("val mediaChanged = lastPlayedMediaKey != itemMediaKey") &&
                screen.contains("lastPlayedMediaKey = itemMediaKey") &&
                !screen.contains("lastPlayedItemId"),
        )
        val mediaChangedBlock = screen.substringAfter("if (mediaChanged) {")
            .substringBefore("val engineAlreadyPrepared")
        assertTrue(
            "同 id 换 URI 触发完整重置：解除锁定、重置播放态、关闭弹层、清手动轨道覆盖与 A-B",
            mediaChangedBlock.contains("PlayerLockPolicy.resolveLockStateAfterMediaChange(") &&
                mediaChangedBlock.contains("ui.resetPlaybackForItemChange()"),
        )
        val resetBlock = screen.substringAfter("if (mediaChanged) {\n            ui.closeAllSheets()")
            .substringBefore("if (preparedExternally)")
        assertTrue(
            "换 URI 时关闭弹层并清理手动轨道覆盖、恢复键与 A-B 跟踪",
            screen.contains("if (mediaChanged) {\n            ui.closeAllSheets()") &&
                resetBlock.contains("itemUi.applyManualTrackOverride(false)") &&
                resetBlock.contains("restoredTrackItemKey = null") &&
                resetBlock.contains("itemUi.resetAbLoopTracking()"),
        )
        val state = source("ui/player/PlayerScreenState.kt")
        assertTrue(
            "PlayerItemState 的 rememberSaveable 键包含 itemId 与 itemUri",
            state.contains("itemUri: String,") &&
                state.contains("val mediaKey = playerMediaAssociationKey(itemId, itemUri)") &&
                state.contains("rememberSaveable(mediaKey, saver = saver)"),
        )
        assertTrue(
            "PlayerScreen 调用 rememberPlayerItemState 时传入 itemUri",
            screen.contains("itemUri = item.uri,"),
        )
    }

    @Test
    fun track_preference_restore_records_key_only_after_completion_and_matches_latest_descriptors() {
        val key = playerTrackRestoreKey(7L, "content://media/7", 3)
        assertEquals("7|content://media/7|3", key)
        assertTrue(key != playerTrackRestoreKey(7L, "content://media/7", 4))
        assertTrue(key != playerTrackRestoreKey(7L, "content://media/other", 3))
        assertTrue(key != playerTrackRestoreKey(8L, "content://media/7", 3))

        val screen = source("ui/player/PlayerScreen.kt")
        val effect = screen.substringAfter("LaunchedEffect(\n        item.id,\n        item.uri,\n        state.playRequestId,\n        trackUiState.sourceMediaId,")
            .substringBefore("PlayerPlaybackLifecycleEffect(")
        assertTrue(
            "轨道恢复键包含 playRequestId 且 descriptors 经 rememberUpdatedState 读取最新值",
            effect.contains("trackUiState.sourceMediaUri,") &&
                effect.contains("trackUiState.hasTrackDescriptors,") &&
                effect.contains("playerTrackRestoreKey(item.id, item.uri, state.playRequestId)") &&
                effect.contains("val currentTracks = latestTrackUiState") &&
                effect.contains("val latestTracks = latestTrackUiState") &&
                screen.contains("val latestTrackUiState by rememberUpdatedState(trackUiState)") &&
                !effect.contains("trackUiState.audioDescriptors") &&
                !effect.contains("trackUiState.subtitleDescriptors"),
        )
        val beforeIo = effect.substringBefore("withContext(Dispatchers.IO)")
        assertTrue(
            "IO 之前不得提前写入 restoredTrackItemKey，避免取消后永久跳过恢复",
            !beforeIo.contains("restoredTrackItemKey = restoreKey"),
        )
        assertTrue(
            "恢复流程完成且媒体仍匹配后才写入 restoredTrackItemKey",
            effect.contains("if (latestTracks.sourceMediaId != item.id || latestTracks.sourceMediaUri != item.uri) {") &&
                effect.contains("restoredTrackItemKey = restoreKey") &&
                effect.contains("if (preference == null) {\n            restoredTrackItemKey = restoreKey") &&
                effect.contains("catch (cancellation: CancellationException) {\n                throw cancellation"),
        )
    }

    @Test
    fun same_media_replay_preserves_external_subtitle_and_manual_tracks() {
        assertTrue(isEngineMediaSameAsItem(3L, "content://media/3", "3", "content://media/3"))
        assertFalse(isEngineMediaSameAsItem(3L, "content://media/3", "3", "content://media/other"))
        assertFalse(isEngineMediaSameAsItem(3L, "content://media/3", "4", "content://media/3"))
        assertFalse(isEngineMediaSameAsItem(3L, "content://media/3", null, null))
        assertFalse(shouldClearPlaybackForNextItem(3L, "content://media/3", "3", "content://media/3"))
        assertTrue(shouldClearPlaybackForNextItem(3L, "content://media/other", "3", "content://media/3"))
        assertTrue(shouldClearPlaybackForNextItem(3L, "content://media/3", "4", "content://media/4"))
        assertTrue(shouldClearPlaybackForNextItem(3L, "content://media/3", null, null))

        listOf(
            "ui/player/PlayerScreenActions.kt",
            "ui/player/PlayerBackgroundPlaybackController.kt",
        ).forEach { path ->
            val code = source(path)
            assertTrue(
                "$path 同一媒体重播经 shouldClearPlaybackForNextItem 跳过清理，切换到不同媒体仍清理",
                code.contains("shouldClearPlaybackForNextItem(") &&
                    Regex(
                        """shouldClearPlaybackForNextItem\([\s\S]*?\)\s*\{\s*engine\.clearExternalSubtitleForNextItem\(\)\s*resetTrackSelection\(player\)\s*\}""",
                    ).containsMatchIn(code),
            )
        }
        val screen = source("ui/player/PlayerScreen.kt")
        assertTrue(
            "同一媒体重播/重试重置轨道后同步清空 manualTrackOverride 并允许偏好恢复重跑",
            Regex(
                """if \(!mediaChanged\) \{\s*itemUi\.applyManualTrackOverride\(false\)\s*restoredTrackItemKey = null\s*\}""",
            ).containsMatchIn(screen),
        )
    }

    @Test
    fun user_exit_from_error_and_loading_states_releases_session() {
        val route = source("ui/player/PlayerRoute.kt")
        assertTrue(
            "PlayerRoute 返回与系统返回均经 exitPlayer 显式告知 ViewModel 用户退出",
            route.contains("import androidx.activity.compose.BackHandler") &&
                route.contains("val exitPlayer: () -> Unit = {") &&
                route.contains("viewModel.markUserExit()") &&
                route.contains("BackHandler(enabled = stage !is PlayerRouteStage.Player)") &&
                route.contains("onBack = exitPlayer,"),
        )
        val viewModel = source("ui/player/PlayerViewModel.kt")
        assertTrue(
            "PlayerViewModel 提供 markUserExit 标记用户退出",
            viewModel.contains("fun markUserExit() {\n        sessionExitRequested = true\n    }"),
        )
        val onCleared = viewModel.substringAfter("override fun onCleared()")
            .substringBefore("super.onCleared()")
        assertTrue(
            "用户退出或 finish 时 onCleared 始终释放后台协调器并清理共享睡眠定时会话",
            onCleared.contains("PlaybackSessionHolder.releaseBackgroundController(backgroundPlaybackController)") &&
                onCleared.contains("PlaybackSessionHolder.clearSleepTimerSession()"),
        )
        assertTrue(
            "系统进程回收未 finish 的后台 Activity 仍保留 keepSession 分支",
            onCleared.contains("PlaybackSessionHolder.releaseSleepTimer(activeScreenToken, keepSession = true)"),
        )
        assertTrue(
            "释放判定继续区分配置重建、系统回收与用户退出",
            onCleared.contains("shouldReleasePlaybackSessionOnCleared(") &&
                onCleared.contains("exitRequested = sessionExitRequested") &&
                onCleared.contains("isChangingConfigurations = hostIsChangingConfigurations") &&
                onCleared.contains("isFinishing = hostIsFinishing"),
        )
    }

    @Test
    fun api_26_light_theme_navigation_bar_uses_white_icons_with_dark_scrim() {
        val effects = source("ui/player/PlayerScreenEffects.kt")
        val raw = rawSource("ui/player/PlayerScreenEffects.kt")
        assertTrue(
            "PlayerScreenEffects 引入 Build 与 MainActivity 的深色 scrim 判定",
            raw.contains("import android.os.Build") &&
                raw.contains("import com.liyifan.oneframe.shouldUseDarkScrimForLightNavigationBar"),
        )
        assertTrue(
            "PlayerSystemBarsEffect 与 RestoreSystemBarsEffect 均复用 shouldUseDarkScrimForLightNavigationBar(paletteIsLight, Build.VERSION.SDK_INT)",
            Regex(
                """shouldUseDarkScrimForLightNavigationBar\(\s*paletteIsLight,\s*Build\.VERSION\.SDK_INT,?\s*\)""",
            ).findAll(effects).count() >= 1 &&
                Regex(
                    """shouldUseDarkScrimForLightNavigationBar\(\s*latestPaletteIsLight,\s*Build\.VERSION\.SDK_INT,?\s*\)""",
                ).containsMatchIn(effects),
        )
        assertTrue(
            "使用深色 scrim 时关闭浅色导航栏图标保持白色图标",
            effects.contains("controller.isAppearanceLightNavigationBars = lightIcons && !darkNavigationScrim") &&
                Regex("""latestPaletteIsLight\s*&&\s*!darkNavigationScrim""").containsMatchIn(effects),
        )
        val playerBars = effects.substringAfter("internal fun PlayerSystemBarsEffect")
            .substringBefore("@Composable\nfun RestoreSystemBarsEffect")
        val restore = effects.substringAfter("fun RestoreSystemBarsEffect(")
        assertTrue(
            "播放页状态栏图标仍按视频遮罩/浅色主题决定，导航栏按深色 scrim 修正",
            playerBars.contains("val lightIcons = if (chrome.isVideo) false else paletteIsLight") &&
                playerBars.contains("controller.isAppearanceLightStatusBars = lightIcons") &&
                restore.contains("controller.isAppearanceLightStatusBars = latestPaletteIsLight"),
        )
    }

    @Test
    fun playback_service_ignores_unauthorized_intents_while_session_alive() {
        val service = source("playback/PlaybackService.kt")
        assertTrue(
            "PlaybackService 未授权分支经 shouldStopServiceOnUnauthorizedStart 判定是否 stopSelf",
            service.contains("shouldStopServiceOnUnauthorizedStart(") &&
                service.contains("hasLoadedMedia = hasLoadedMedia") &&
                service.contains("isPlaying = isPlaying") &&
                service.contains("stopSelf(startId)"),
        )
        val unauth = service.substringAfter("if (!isAuthorizedCommand && !isTrustedMediaAction && !isMedia3SelfStart) {")
            .substringBefore("super.onStartCommand(intent, flags, startId)")
        assertTrue(
            "有效会话时忽略未授权 Intent 不 stopSelf，仍返回 START_NOT_STICKY 且不调用 super",
            unauth.contains("return START_NOT_STICKY") &&
                !unauth.contains("super.onStartCommand") &&
                unauth.indexOf("stopSelf(startId)") > unauth.indexOf("if (shouldStopServiceOnUnauthorizedStart("),
        )
    }
}
