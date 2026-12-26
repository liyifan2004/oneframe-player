/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取主源码 playback 与 ui/player 关键文件及 ui/components/AppWindowInsets.kt、ChoiceChip.kt
[OUTPUT]: 导出 PlayerSeventhRoundStructureTest（字幕轨过滤与移除配置、定时播完 HUD 顺序、切集解锁、打开目录先停播、设置实时续播回退、音频隐藏画面比例、底部控制层 displayCutout 避让与唯一 PlayerUnifiedSeekBar 收敛、底栏大字号拆行与单行文本、HUD/长按提示合并语义 liveRegion、播放器弹层不自叠 navigationBarsPadding 的结构门禁）
[POS]: test/ui/player 的第七轮复验结构门禁。经词法遮蔽验证播放器与播放层关键接线，防止回归。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlayerSeventhRoundStructureTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun source(relativePath: String): String {
        if (relativePath == "ui/player/PlayerScreenLayout.kt") {
            return KotlinSourceScanner.playerScreenLayoutSource(mainJavaDir)
        }
        val file = File(mainJavaDir, "com/liyifan/oneframe/$relativePath")
        assertTrue("找不到源码：$relativePath", file.isFile)
        return KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
    }

    @Test
    fun engineRespectsExternalSubtitleSelectionAndRemovesConfigurationOnClear() {
        val engine = source("playback/PlaybackEngine.kt")
        assertTrue(
            "PlaybackEngine 必须用一次性标记与纯规则决定外挂字幕强制选中",
            engine.contains("externalSubtitleForceSelectionPending") &&
                engine.contains("resolveExternalSubtitleSelectionAction(") &&
                engine.contains("ExternalSubtitleSelectionAction.SELECT_EXTERNAL"),
        )
        assertTrue(
            "移除外挂字幕必须从 MediaItem 去掉外挂 SubtitleConfiguration 并保留播放位置",
            engine.contains(".setSubtitleConfigurations(remaining)") &&
                engine.contains("replaceCurrentMediaItem(updatedItem, enableTextTracks = false)"),
        )
        val effects = source("ui/player/PlayerTrackEffects.kt")
        assertTrue(
            "字幕选项必须过滤 EXTERNAL_SUBTITLE_TRACK_ID",
            effects.contains("isExternalSubtitleTrackId(format.id)"),
        )
        val controller = source("ui/player/PlayerExternalSubtitle.kt")
        assertTrue(
            "自动恢复外挂字幕必须以 forceSelect = false 尊重用户选择",
            controller.contains("forceSelect = false"),
        )
    }

    @Test
    fun sleepTimerHudKeepsVisibleAndLockUnlocksOnMediaChange() {
        val screen = source("ui/player/PlayerScreen.kt")
        val handlerStart = screen.indexOf("setForegroundPlaybackEndedHandler")
        assertTrue("必须存在前台播完处理器", handlerStart >= 0)
        val handlerBlock = screen.substring(handlerStart, (handlerStart + 900).coerceAtMost(screen.length))
        assertTrue(
            "定时播完停止必须先处理播放结束再显示 HUD，避免被 hideHud 清掉",
            handlerBlock.contains("actions.handlePlaybackEnded()") &&
                handlerBlock.indexOf("actions.handlePlaybackEnded()") <
                handlerBlock.indexOf("PlayerHud(AppIcons.Timer, timerEndOfCurrentHudText)"),
        )
        val actions = source("ui/player/PlayerScreenActions.kt")
        assertTrue(
            "showEndedState 必须经 shouldHideHudOnPlaybackEnded 决定是否隐藏 HUD",
            actions.contains("shouldHideHudOnPlaybackEnded(ui.endedBySleepTimer)"),
        )
        assertTrue(
            "切集必须按 PlayerLockPolicy.resolveLockStateAfterMediaChange 真正解锁",
            screen.contains("PlayerLockPolicy.resolveLockStateAfterMediaChange(") &&
                screen.contains("ui.unlockControls()"),
        )
    }

    @Test
    fun openingDirectoryStopsOrphanPlaybackAfterPersistingProgress() {
        val screen = source("ui/player/PlayerScreen.kt")
        assertTrue(
            "打开目录必须经 shouldStopPlaybackWhenLeavingPlayer 判定",
            screen.contains("shouldStopPlaybackWhenLeavingPlayer(PlayerLeaveReason.OPEN_DIRECTORY)"),
        )
        val openDirStart = screen.indexOf("val openDirectoryFromPlayer")
        assertTrue("必须存在打开目录停止封装", openDirStart >= 0)
        val block = screen.substring(openDirStart, (openDirStart + 700).coerceAtMost(screen.length))
        assertTrue(
            "打开目录必须先停止播放会话再导航",
            block.contains("stopPlaybackSession()") && block.contains("currentOnOpenDirectory("),
        )
        val stopStart = screen.indexOf("val stopPlaybackSession")
        val stopBlock = screen.substring(stopStart, (stopStart + 800).coerceAtMost(screen.length))
        assertTrue(
            "停止会话必须落盘进度、清空引擎并停止前台服务",
            stopBlock.contains("currentPersistProgress(") &&
                stopBlock.contains("engine.stopAndClear()") &&
                stopBlock.contains("PlaybackService.stop(context)"),
        )
    }

    @Test
    fun resumeRewindReadsLiveSettingsAndRestorePrefersLibraryProgress() {
        val viewModel = source("ui/player/PlayerViewModel.kt")
        assertTrue(
            "每次计算续播起点必须实时读取设置仓库续播回退秒数",
            viewModel.contains("settingsRepository?.settings?.value?.resumeRewindSeconds") &&
                viewModel.contains("resolveLiveResumeRewindMs("),
        )
        assertTrue(
            "内部媒体恢复必须使用媒体库进度而非快照位置",
            viewModel.contains("resolveRestoredPlaybackStartPositionMs(") &&
                viewModel.contains("libraryPositionMs = current.positionMs"),
        )
    }

    @Test
    fun audioSettingsHideResizeAndPlayerSheetsAvoidDuplicateNavPadding() {
        val sheet = source("ui/player/PlayerSettingsSheet.kt")
        assertTrue(
            "设置弹层画面比例行必须经 shouldShowPlayerResizeSetting 门控",
            sheet.contains("if (shouldShowPlayerResizeSetting(state.isVideo))"),
        )
        val actions = source("ui/player/PlayerScreenActions.kt")
        assertTrue(
            "cycleResize 必须拒绝音频媒体",
            actions.contains("if (!shouldShowPlayerResizeSetting(isVideo)) return@cycleResize"),
        )
        val sheetFiles = listOf(
            "PlayerSettingsSheet.kt",
            "PlayerSettingsSpeedSection.kt",
            "PlayerSpeedSheet.kt",
            "VolumeSheets.kt",
            "QueueSheet.kt",
            "TrackSelectionSheet.kt",
            "BrightnessTimerSheets.kt",
        )
        sheetFiles.forEach { fileName ->
            val content = source("ui/player/$fileName")
            assertFalse(
                "$fileName 不得在 appSheetWindowInsets 之外叠加 navigationBarsPadding",
                content.contains("navigationBarsPadding"),
            )
        }
        val host = source("ui/player/PlayerSheets.kt")
        assertTrue(
            "PlayerBottomSheetHost 必须复用 appSheetWindowInsets",
            host.contains("contentWindowInsets = { appSheetWindowInsets() }"),
        )
        val insets = source("ui/components/AppWindowInsets.kt")
        assertTrue(
            "appSheetWindowInsets 必须包含底部安全区",
            insets.contains("fun appSheetWindowInsets") &&
                insets.contains("safeDrawing.only(WindowInsetsSides.Bottom)"),
        )
    }

    @Test
    fun videoBottomChromeRespectsDisplayCutout() {
        val layout = source("ui/player/PlayerScreenLayout.kt")
        val controlLayers = source("ui/player/PlayerScreenControlLayers.kt")
        val chromeLayout = source("ui/player/PlayerChromeLayout.kt")
        val controls = source("ui/player/PlayerControls.kt")
        assertTrue(
            "视频底部控制层按三段式对称安全区避让开孔与导航栏并保留 96–120dp 底部渐变遮罩",
            controlLayers.contains("overlayScrimBrush(MediaOverlayTokens.BottomBarScrimStops)") &&
                controlLayers.contains("rememberPlayerChromeInsets(") &&
                controlLayers.contains("padding(bottom = insets.bottom)") &&
                chromeLayout.contains("displayCutout.getLeft(density, layoutDirection)") &&
                chromeLayout.contains("displayCutout.getRight(density, layoutDirection)") &&
                chromeLayout.contains("maxOf(leftInset, rightInset) + AppSpacing.screenHorizontal"),
        )
        assertTrue(
            "常驻细条与完整进度条收敛为底部控制层唯一 PlayerUnifiedSeekBar，不再保留独立 PersistentProgressBar",
            controls.contains("PlayerUnifiedSeekBar(") &&
                !source("ui/player/PlayerPersistentChrome.kt").contains("PersistentProgressBar") &&
                !layout.contains("PersistentProgressBar("),
        )
    }

    @Test
    fun bottomControlsStackForLargeFontAndHudMergesLiveRegionDescendants() {
        val controls = source("ui/player/PlayerControls.kt")
        assertTrue(
            "底栏必须按字号与宽度决定上下拆行",
            source("ui/player/PlayerChromeLayout.kt").contains("shouldStackBottomControls(") &&
                controls.contains("shouldStackBottomControls(") &&
                controls.contains("if (stackControls)"),
        )
        assertTrue(
            "时间与工具文案必须单行不换行",
            controls.contains("softWrap = false") &&
                controls.contains("maxLines = 1"),
        )
        assertTrue(
            "工具按钮必须保持 48dp 最小触达",
            controls.contains(".size(AppComponentTokens.TouchTarget)") &&
                controls.contains(".size(AppComponentTokens.IconButtonSize)"),
        )
        val hudControls = source("ui/player/PlayerHudViews.kt")
        val gestureHud = source("ui/player/PlayerGestureHud.kt")
        val mergedSemanticsCount = Regex(
            """semantics\(mergeDescendants\s*=\s*true\)\s*\{\s*liveRegion\s*=\s*LiveRegionMode\.Polite\s*\}""",
        ).findAll(hudControls + "\n" + gestureHud).count()
        assertTrue(
            "PlayerHudPill 与手势位移/倍速 HUD 必须使用 mergeDescendants 的 polite liveRegion，实际=$mergedSemanticsCount",
            mergedSemanticsCount >= 2,
        )
        val hudPill = hudControls.substringAfter("fun PlayerHudPill")
        assertTrue("PlayerHudPill 必须合并后代播报", hudPill.contains("mergeDescendants = true"))
        assertTrue(
            "手势位移/倍速 HUD 必须合并后代播报",
            gestureHud.substringAfter("private fun GestureStatusHud").contains("mergeDescendants = true"),
        )
    }
}
