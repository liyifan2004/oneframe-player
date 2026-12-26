/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；依赖主源码 domain（EqualizerPreset、PlaybackErrorCategory）、ui.player（PlayerChromeState、PlayerScreenState、toChromeState、clearPlaybackError、PlayerSheet）；读取 ui/player 与 ui/components 源码
[OUTPUT]: 导出 PlayerThirteenthRoundStructureTest（新请求前清除错误态与结束态、共用标题组件纯展示不可点、统一 TV/键盘输入判定、底栏实测高度布局期读取、全屏旋转状态下沉 graphicsLayer、chrome 快照下沉效果子组合的结构门禁与纯规则断言）
[POS]: test/ui/player 的第十三轮复验结构门禁与纯规则。锁定本轮修复的接线与状态转换，防止错误/结束遮罩常驻、误触停播、焦点判定分叉与组合期高频读取回归。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import com.liyifan.oneframe.domain.EqualizerPreset
import com.liyifan.oneframe.domain.PlaybackErrorCategory
import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlayerThirteenthRoundStructureTest {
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

    private fun newScreenState(): PlayerScreenState = PlayerScreenState(
        initialDurationMs = 60_000L,
        initialVolumeLevel = 1f,
        equalizerSupportedInitially = false,
        equalizerEnabledInitially = false,
        equalizerPresetInitially = EqualizerPreset.FLAT,
    )

    @Test
    fun newPlaybackRequestClearsPlaybackErrorBeforePreparing() {
        val state = newScreenState()
        state.setPlaybackError(
            category = PlaybackErrorCategory.NETWORK_TIMEOUT,
            detail = "timeout",
            showControls = true,
            playRequestId = 7,
        )
        assertEquals(PlaybackErrorCategory.NETWORK_TIMEOUT, state.playbackErrorCategory)
        assertEquals("timeout", state.playbackErrorDetail)
        assertEquals(7, state.errorPlayRequestId)
        state.clearPlaybackError()
        assertNull("清除后不得残留错误类别", state.playbackErrorCategory)
        assertNull("清除后不得残留错误详情", state.playbackErrorDetail)
        assertEquals("清除后错误请求号复位", -1, state.errorPlayRequestId)

        val screen = source("ui/player/PlayerScreen.kt")
        val effectStart = screen.indexOf("LaunchedEffect(item.id, item.uri, state.playRequestId)")
        assertTrue("必须保留播放准备 LaunchedEffect", effectStart >= 0)
        val effectEnd = screen.indexOf("LaunchedEffect(ui.pendingSheet", effectStart)
        assertTrue("必须能定位播放准备效果块末尾", effectEnd > effectStart)
        val effect = screen.substring(effectStart, effectEnd)
        val preservedGuard = effect.indexOf("if (preservedError) {")
        val preservedReturn = effect.indexOf("return@LaunchedEffect", preservedGuard)
        val clearErrorIndex = effect.indexOf("ui.clearPlaybackError()")
        val prepareIndex = effect.indexOf("engine.prepareAndPlay(")
        assertTrue("必须保留同请求旋转 preservedError 守卫", preservedGuard >= 0 && preservedReturn > preservedGuard)
        assertTrue("必须在新播放准备前调用 clearPlaybackError", clearErrorIndex > preservedReturn)
        assertTrue("clearPlaybackError 必须早于新的 prepareAndPlay", prepareIndex > clearErrorIndex)
    }

    @Test
    fun replayAndNewPrepareClearEndedStateWhileReuseKeepsEndedDisplay() {
        val state = newScreenState()
        state.applyEnded(true)
        state.applyEndedBySleepTimer(true)
        assertTrue(state.isEnded)
        assertTrue(state.endedBySleepTimer)
        state.applyEnded(false)
        state.applyEndedBySleepTimer(false)
        assertFalse("重播后结束遮罩状态必须清除", state.isEnded)
        assertFalse("重播后定时播完标志必须清除", state.endedBySleepTimer)

        val actions = source("ui/player/PlayerScreenActions.kt")
        val replayBlock = actions.substringAfter("val replayCurrent: () -> Unit = {")
            .substringBefore("val retryCurrent")
        assertTrue(
            "重播动作必须先清除 isEnded 与 endedBySleepTimer 再请求新 playRequestId",
            replayBlock.contains("ui.applyEnded(false)") &&
                replayBlock.contains("ui.applyEndedBySleepTimer(false)") &&
                replayBlock.contains("viewModel.replayCurrent("),
        )
        val retryBlock = actions.substringAfter("val retryCurrent: () -> Unit = {")
            .substringBefore("val togglePlayPause")
        assertTrue(
            "重试动作必须清除结束态与定时播完标志",
            retryBlock.contains("ui.applyEnded(false)") &&
                retryBlock.contains("ui.applyEndedBySleepTimer(false)") &&
                retryBlock.contains("viewModel.retryCurrent()"),
        )

        val screen = source("ui/player/PlayerScreen.kt")
        val effectStart = screen.indexOf("LaunchedEffect(item.id, item.uri, state.playRequestId)")
        val effectEnd = screen.indexOf("LaunchedEffect(ui.pendingSheet", effectStart)
        val effect = screen.substring(effectStart, effectEnd)
        val startPositionIndex = effect.indexOf("ui.applyStartingPosition(")
        assertTrue(startPositionIndex > 0)
        val preparation = effect.substring((startPositionIndex - 240).coerceAtLeast(0), startPositionIndex)
        assertTrue(
            "新准备分支必须先清除结束态再写入起点",
            preparation.contains("ui.applyEnded(false)") &&
                preparation.contains("ui.applyEndedBySleepTimer(false)"),
        )
        assertTrue(
            "配置重建复用 ENDED 的显示路径必须保留",
            effect.contains("shouldReusePreparedEngine(") &&
                effect.contains("enterPreparedEndedState(") &&
                effect.contains("applyPreparedPlayerState("),
        )
    }

    @Test
    fun topBarTitleIsNotClickableAndDirectoryEntryStaysExplicit() {
        val controls = source("ui/player/PlayerTopBarControls.kt")
        val titleBlock = controls.substringAfter("internal fun PlayerTitleHeader(")
        assertFalse("共用标题组件不得整块可点击", titleBlock.contains(".clickable("))
        assertFalse("共用标题组件不得承接打开目录点击", titleBlock.contains("onOpenDirectory"))
        assertFalse("共用标题组件不得声明按钮角色", titleBlock.contains("Role.Button"))
        assertTrue("共用标题组件继续声明 heading 语义", titleBlock.contains("Modifier.semantics { heading() }"))

        val settings = source("ui/player/PlayerSettingsSheet.kt")
        assertTrue(
            "设置弹层必须保留明确的打开所在文件夹入口",
            settings.contains("R.string.player_settings_open_directory") &&
                settings.contains("callbacks.onOpenDirectory") &&
                settings.contains("PlayerSettingsActionRow("),
        )
        assertTrue(
            "媒体信息展开状态必须经 rememberSaveable 旋转保留",
            settings.contains("var infoExpanded by rememberSaveable { mutableStateOf(false) }") &&
                rawSource("ui/player/PlayerSettingsSheet.kt").contains(
                    "import androidx.compose.runtime.saveable.rememberSaveable",
                ),
        )
        val audio = source("ui/player/PlayerAudioLayout.kt")
        assertTrue(
            "音频页必须保留明确的打开所在文件夹入口",
            audio.contains("R.string.player_open_directory") &&
                audio.contains("onClick = onOpenDirectory"),
        )
    }

    @Test
    fun playerInputDetectionUsesUnifiedComponentHelper() {
        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "播放页必须复用 components 的统一 TV/键盘输入判定",
            layout.contains("val keyboardOrTelevisionInput = rememberTelevisionOrKeyboardInput()"),
        )
        assertFalse(
            "布局不得保留私有 TV/键盘输入判定实现",
            layout.contains("private fun rememberKeyboardOrTelevisionInput"),
        )
        assertFalse(
            "布局不得把无触控设备判为 TV/键盘输入",
            layout.contains("TOUCHSCREEN_NOTOUCH"),
        )
        val inputFocus = source("ui/components/InputDeviceFocus.kt")
        assertTrue(
            "统一判定由 InputDeviceFocus 提供且不依赖触屏能力",
            inputFocus.contains("fun rememberTelevisionOrKeyboardInput()") &&
                !inputFocus.contains("TOUCHSCREEN_NOTOUCH"),
        )
    }

    @Test
    fun bottomControlsHeightIsReadInLayoutOffsetLambda() {
        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "底栏测量写入非快照高度持有器",
            layout.contains("BottomControlsHeightHolder") &&
                layout.contains("bottomControlsHeight.heightPx = size.height"),
        )
        assertFalse(
            "底栏高度不得使用快照状态造成布局期回写",
            layout.contains("var bottomControlsHeightPx by remember") ||
                layout.contains("bottomControlsHeightPx = size.height"),
        )
        assertFalse(
            "组合期不得提前计算折叠屏下区中心控制组偏移",
            layout.contains("val portraitCenterControlsBottomPadding ="),
        )
        val controlLayers = source("ui/player/PlayerScreenControlLayers.kt")
        val offsetIndex = controlLayers.indexOf(".offset {")
        val helperIndex = controlLayers.indexOf("tabletopControlsPlacement(measuredBottomBarHeightDp)")
        assertTrue("折叠屏下区中心控制组偏移必须经 offset lambda 在布局期读取", offsetIndex >= 0)
        assertTrue("偏移计算必须位于 offset lambda 内部", helperIndex > offsetIndex)
        assertTrue(
            "offset lambda 必须读取持有器的底栏实测高度换算 dp",
            controlLayers.contains("bottomControlsHeight.heightPx.toDp().value"),
        )
    }

    @Test
    fun fullscreenRotationStateIsReadInsideGraphicsLayer() {
        val controls = source("ui/player/PlayerTopBarControls.kt")
        assertTrue(
            "全屏旋转动画必须保留 State 而不在组合期解包",
            controls.contains("val fullscreenRotation = animateFloatAsState(") &&
                !controls.contains("val fullscreenRotation by animateFloatAsState("),
        )
        assertTrue(
            "顶栏参数必须携带 State<Float>",
            controls.contains("fullscreenRotation: State<Float>"),
        )
        assertTrue(
            "旋转角度必须在 graphicsLayer lambda 内读取 State.value",
            controls.contains("rotationZ = params.fullscreenRotation.value"),
        )
    }

    @Test
    fun chromeStateIsBuiltInsideEffectsFromUiState() {
        val screen = source("ui/player/PlayerScreen.kt")
        assertFalse(
            "PlayerScreen 顶层不得组装 PlayerChromeState 读取高频状态",
            screen.contains("PlayerChromeState("),
        )
        assertFalse(
            "PlayerScreen 不得保留顶层 chromeState 变量",
            screen.contains("val chromeState = "),
        )
        assertTrue(
            "自动隐藏控制层效果必须直接接收 ui 与 isVideo",
            screen.contains("AutoHideControlsEffect(") &&
                screen.contains("ui = ui,") &&
                screen.contains("isVideo = isVideo,"),
        )
        assertTrue(
            "系统栏效果必须直接接收 ui 与 isVideo",
            screen.contains("PlayerSystemBarsEffect(") &&
                screen.contains("ui = ui,") &&
                screen.contains("isVideo = isVideo,"),
        )
        val effects = source("ui/player/PlayerScreenEffects.kt")
        assertTrue(
            "效果集合必须提供从 PlayerScreenState 构建 chrome 快照的纯映射",
            effects.contains("fun PlayerScreenState.toChromeState(isVideo: Boolean): PlayerChromeState"),
        )
        assertTrue(
            "AutoHideControlsEffect 签名必须接收 ui 与 isVideo 并在自身组合读取",
            effects.contains(
                "fun AutoHideControlsEffect(\n    ui: PlayerScreenState,\n    isVideo: Boolean,\n    onAutoHide: () -> Unit,",
            ) &&
                effects.contains("val chrome = ui.toChromeState(isVideo)"),
        )
        assertTrue(
            "PlayerSystemBarsEffect 签名必须接收 ui 与 isVideo 并在自身组合读取",
            effects.contains(
                "fun PlayerSystemBarsEffect(\n    activity: Activity?,\n    view: View,\n    ui: PlayerScreenState,\n    isVideo: Boolean,\n    isInPip: Boolean = false,",
            ) &&
                effects.contains("val chrome = ui.toChromeState(isVideo)"),
        )

        val state = newScreenState()
        state.applyPlaybackSnapshot(
            isPlaying = true,
            playWhenReady = true,
            isBuffering = false,
            durationMs = 60_000L,
            bufferedPositionMs = 0L,
            currentPositionMs = 1_000L,
        )
        val videoChrome = state.toChromeState(isVideo = true)
        assertTrue(videoChrome.isVideo)
        assertTrue(videoChrome.isPlaying)
        assertTrue(videoChrome.controlsVisible)
        assertFalse(videoChrome.hasPlaybackError)
        assertTrue("视频页播放中控制层可见时允许自动隐藏", videoChrome.shouldAutoHideControls)
        assertFalse("音频页控件不得自动隐藏", state.toChromeState(isVideo = false).shouldAutoHideControls)

        state.openSheet(PlayerSheet.QUEUE)
        val sheetChrome = state.toChromeState(isVideo = true)
        assertTrue("activeSheet 必须投射到对应弹层可见标志", sheetChrome.queueSheetVisible)
        assertTrue(sheetChrome.anySheetVisible)
        assertFalse("弹层可见时不得自动隐藏控制层", sheetChrome.shouldAutoHideControls)

        state.closeAllSheets()
        state.applyTouchExplorationEnabled(true)
        assertFalse(
            "触摸探索下不得自动隐藏控制层",
            state.toChromeState(isVideo = true).shouldAutoHideControls,
        )
    }
}
