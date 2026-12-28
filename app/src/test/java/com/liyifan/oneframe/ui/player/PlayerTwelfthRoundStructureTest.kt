/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；依赖主源码 domain（DoubleTapAction、EqualizerPreset、PlayerGesturePolicy）、ui.player（PlayerChromeState、PlayerScreenState、shouldStopPlaybackOnDispose、GestureHintItem、gestureHintItems）；读取 ui/player 源码与中英 strings_player.xml
[OUTPUT]: 导出 PlayerTwelfthRoundStructureTest（关闭双击 seek 保留中央播放暂停、音频控件常显与返回不先隐藏、手势提示按开关动态拼接、系统回收后台 Activity 不停播、旋转保留 endedBySleepTimer、遮罩 token 与禁用透明度、顶栏标题保持 OverlayText 层级且无独立常驻标题层、ErrorOverlay 与 EndedOverlay 经 Motion.Enter/Exit 淡入淡出且不得含 tween、唤出层 contentDescription 结构门禁）
[POS]: test/ui/player 的第十二轮复验结构门禁与纯规则。经纯函数断言与词法遮蔽源码扫描锁定本轮修复的接线，防止回退。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import com.liyifan.oneframe.domain.DoubleTapAction
import com.liyifan.oneframe.domain.EqualizerPreset
import com.liyifan.oneframe.domain.PlayerGesturePolicy
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlayerTwelfthRoundStructureTest {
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
    fun disabledDoubleTapSeekStillTogglesPlayPauseInCenter() {
        assertEquals(
            DoubleTapAction.TOGGLE_PLAY,
            PlayerGesturePolicy.effectiveDoubleTapAction(false, DoubleTapAction.TOGGLE_PLAY),
        )
        assertNull(PlayerGesturePolicy.effectiveDoubleTapAction(false, DoubleTapAction.REWIND))
        assertNull(PlayerGesturePolicy.effectiveDoubleTapAction(false, DoubleTapAction.FORWARD))

        val gestureHost = source("ui/player/PlayerGestureHost.kt")
        assertTrue(
            "手势开关传入 PlayerGestureConfig，关闭两侧 seek 时引擎仍保留中央双击播放暂停",
            gestureHost.contains("PlayerGestureConfig(") &&
                gestureHost.contains("doubleTapSeekEnabled = gestureDoubleTapSeekEnabled") &&
                !gestureHost.contains("doubleTapSeekEnabled = false"),
        )
    }

    @Test
    fun audioControlsStayVisibleAndBackDoesNotHideThemFirst() {
        val audioChrome = PlayerChromeState(
            isVideo = false,
            isPlaying = true,
            controlsVisible = true,
            isEnded = false,
            hasPlaybackError = false,
        )
        assertFalse("音频页控件不得自动隐藏", audioChrome.shouldAutoHideControls)
        val videoChrome = audioChrome.copy(isVideo = true)
        assertTrue("视频页保持控制层自动隐藏", videoChrome.shouldAutoHideControls)

        val screen = source("ui/player/PlayerScreen.kt")
        assertTrue(
            "返回键仅在视频页先收起控制层，音频控件常显",
            screen.contains("val hideControlsOnBack = isVideo &&"),
        )
        assertTrue(
            "播放页返回迁至 AppNavigationBackHandler 保留锁定→收起控制层→退出优先级",
            screen.contains("import com.liyifan.oneframe.ui.components.AppNavigationBackHandler") &&
                screen.contains("AppNavigationBackHandler(enabled = true") &&
                screen.contains("resolvePlayerBackAction(ui.isControlsLocked, hideControlsOnBack)") &&
                !screen.contains("import androidx.activity.compose.BackHandler") &&
                !Regex("""(?<!AppNavigation)(?<!Predictive)BackHandler\(enabled = true\)""").containsMatchIn(screen),
        )
        assertTrue(
            "返回手势进行中按进度预览收起控制层且进度只在绘制阶段读取",
            screen.contains("backHideControlsProgress = backHideControlsProgress") &&
                screen.contains("backState.backGestureProgress") &&
                source("ui/player/PlayerScreenLayout.kt")
                    .contains("alpha = 1f - backHideControlsProgress().coerceIn(0f, 1f)"),
        )
        assertEquals(
            PlayerBackAction.UNLOCK_CONTROLS,
            resolvePlayerBackAction(isControlsLocked = true, hideControlsOnBack = true),
        )
        assertEquals(
            PlayerBackAction.HIDE_CONTROLS,
            resolvePlayerBackAction(isControlsLocked = false, hideControlsOnBack = true),
        )
        assertEquals(
            PlayerBackAction.EXIT,
            resolvePlayerBackAction(isControlsLocked = false, hideControlsOnBack = false),
        )
        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "音频页 controlsShown 不受 controlsVisible 隐藏影响",
            layout.contains("val controlsShown = chromeAvailable && (!isVideo || ui.controlsVisible)"),
        )
        val gestureHost = source("ui/player/PlayerGestureHost.kt")
        assertTrue(
            "音频页单击手势不得隐藏控件，仅视频切换控制层显隐",
            gestureHost.contains("if (isVideo) {\n                    ui.toggleControlsVisibility()\n                }") ||
                gestureHost.contains("if (isVideo) {") &&
                gestureHost.contains("ui.toggleControlsVisibility()"),
        )
    }

    @Test
    fun gestureHintItemsReflectEnabledSwitches() {
        assertEquals(
            listOf(
                GestureHintItem.DOUBLE_TAP,
                GestureHintItem.HORIZONTAL_SEEK,
                GestureHintItem.VERTICAL_VIDEO,
                GestureHintItem.LONG_PRESS_SPEED,
            ),
            gestureHintItems(
                isVideo = true,
                gestureHorizontalSeekEnabled = true,
                gestureDoubleTapSeekEnabled = true,
                gestureLongPressSpeedEnabled = true,
            ),
        )
        assertEquals(
            listOf(GestureHintItem.VERTICAL_AUDIO, GestureHintItem.LONG_PRESS_SPEED),
            gestureHintItems(
                isVideo = false,
                gestureHorizontalSeekEnabled = false,
                gestureDoubleTapSeekEnabled = false,
                gestureLongPressSpeedEnabled = true,
            ),
        )
        assertEquals(
            listOf(GestureHintItem.DOUBLE_TAP, GestureHintItem.VERTICAL_AUDIO),
            gestureHintItems(
                isVideo = false,
                gestureHorizontalSeekEnabled = false,
                gestureDoubleTapSeekEnabled = true,
                gestureLongPressSpeedEnabled = false,
            ),
        )

        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "手势提示文案必须按开关与媒体类型动态拼接",
            layout.contains("gestureHintItems(") &&
                layout.contains("R.string.player_gesture_hint_double_tap") &&
                layout.contains("R.string.player_gesture_hint_horizontal_seek") &&
                layout.contains("R.string.player_gesture_hint_vertical_video") &&
                layout.contains("R.string.player_gesture_hint_vertical_audio") &&
                layout.contains("R.string.player_gesture_hint_long_press") &&
                !layout.contains("R.string.player_gesture_hint_video") &&
                !layout.contains("R.string.player_gesture_hint_audio"),
        )
        val resDir = resolveResDir()
        val zh = File(resDir, "values/strings_player.xml").readText(Charsets.UTF_8)
        val en = File(resDir, "values-en/strings_player.xml").readText(Charsets.UTF_8)
        listOf(
            "player_gesture_hint_double_tap",
            "player_gesture_hint_horizontal_seek",
            "player_gesture_hint_vertical_video",
            "player_gesture_hint_vertical_audio",
            "player_gesture_hint_long_press",
            "player_gesture_hint_separator",
        ).forEach { key ->
            assertTrue("中文缺少资源 $key", zh.contains("name=\"$key\""))
            assertTrue("英文缺少资源 $key", en.contains("name=\"$key\""))
        }
    }

    @Test
    fun systemReclaimOfBackgroundActivityDoesNotStopPlayback() {
        assertFalse(
            "系统回收后台 Activity（isChangingConfigurations=false、isFinishing=false）不得停止后台播放",
            shouldStopPlaybackOnDispose(
                exitRequested = false,
                isChangingConfigurations = false,
                isFinishing = false,
            ),
        )
        assertFalse(
            shouldStopPlaybackOnDispose(
                exitRequested = false,
                isChangingConfigurations = true,
                isFinishing = false,
            ),
        )
        assertTrue(
            shouldStopPlaybackOnDispose(
                exitRequested = true,
                isChangingConfigurations = false,
                isFinishing = false,
            ),
        )
        assertTrue(
            shouldStopPlaybackOnDispose(
                exitRequested = false,
                isChangingConfigurations = false,
                isFinishing = true,
            ),
        )
        val screen = source("ui/player/PlayerScreen.kt")
        assertTrue(
            "离页清理不得把 isDestroyed 当作退出停止条件",
            screen.contains("isFinishing = activity?.isFinishing == true") &&
                !screen.contains("isDestroyed = activity?.isDestroyed == true"),
        )
        val effects = source("ui/player/PlayerScreenEffects.kt")
        val disposeRule = effects.substringAfter("internal fun shouldStopPlaybackOnDispose(")
            .substringBefore("/** 在 IO 线程")
        assertFalse("纯规则不得读取 isDestroyed", disposeRule.contains("isDestroyed"))
        assertTrue("纯规则仅在 exitRequested 或 isFinishing 时停止", disposeRule.contains("return isFinishing"))
    }

    @Test
    fun rotationKeepsEndedBySleepTimerUntilRealMediaChange() {
        val state = PlayerScreenState(
            initialDurationMs = 60_000L,
            initialVolumeLevel = 1f,
            equalizerSupportedInitially = false,
            equalizerEnabledInitially = false,
            equalizerPresetInitially = EqualizerPreset.FLAT,
        )
        state.applyEndedBySleepTimer(true)
        state.resetPlaybackForItemChange()
        assertFalse("真正切集时 resetPlaybackForItemChange 清除定时播完标志", state.endedBySleepTimer)

        val screen = source("ui/player/PlayerScreen.kt")
        val resetIndex = screen.indexOf("ui.resetPlaybackForItemChange()")
        assertTrue("播放页仍会调用 resetPlaybackForItemChange", resetIndex >= 0)
        val preceding = screen.substring((resetIndex - 220).coerceAtLeast(0), resetIndex)
        assertTrue(
            "resetPlaybackForItemChange 必须由 mediaChanged 守卫，旋转不得清掉已恢复的 endedBySleepTimer",
            preceding.contains("if (mediaChanged) {"),
        )
    }

    @Test
    fun overlayScrimsAndDisabledIconsUseMediaOverlayTokens() {
        val controls = listOf(
            "ui/player/PlayerControls.kt",
            "ui/player/PlayerBottomChrome.kt",
            "ui/player/PlayerSeekBarOverlay.kt",
            "ui/player/PlayerTopBarControls.kt",
            "ui/player/PlayerCenterControls.kt",
            "ui/player/PlayerHudViews.kt",
        ).joinToString("\n") { source(it) }
        assertFalse("禁用图标不得再使用 0.36 透明度", controls.contains("0.36f"))
        assertTrue(
            "禁用图标透明度统一经 MediaOverlayTokens.disabledOverlayTint 读取 overlayTextSoft",
            controls.contains("MediaOverlayTokens.disabledOverlayTint("),
        )
        assertTrue(
            "PlayerControls 使用次级图标、强调文字、渐变遮罩与 HUD 胶囊 token",
            controls.contains("MediaOverlayTokens.overlayText") &&
                controls.contains("MediaOverlayTokens.emphasizedOverlayText(") &&
                controls.contains("MediaOverlayTokens.scrimColors(") &&
                controls.contains("MediaOverlayTokens.abLoopHighlight(") &&
                controls.contains("MediaOverlayTokens.disabledOverlayTint(") &&
                controls.contains("MediaOverlayTokens.scrimStrong"),
        )
        assertTrue(
            "禁用图标透明度取 overlayTextSoft.alpha 且高于旧 0.36",
            MediaOverlayTokens.overlayTextSoft.alpha >= 0.6f,
        )
        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "视频表面不得叠加整屏压暗遮罩（已改为顶栏/底栏两段极弱渐变）",
            !layout.contains("MediaOverlayTokens.scrimSoft") &&
                !layout.contains("VideoControlsScrim") &&
                !layout.contains("Color.Black.copy(alpha = 0.3f)"),
        )
        val stateViews = source("ui/player/PlayerStateViews.kt")
        assertTrue(
            "终态与错误遮罩取 scrimStrong/scrimDense",
            stateViews.contains("MediaOverlayTokens.scrimStrong") &&
                stateViews.contains("MediaOverlayTokens.scrimDense") &&
                !stateViews.contains("scrimAlpha = 0.7f") &&
                !stateViews.contains("scrimAlpha = 0.84f"),
        )
        val overlays = source("ui/player/PlayerOverlays.kt")
        assertTrue(
            "无痕徽标取 scrim",
            overlays.contains("MediaOverlayTokens.scrim"),
        )
        val lock = source("ui/player/PlayerLockOverlay.kt")
        assertTrue(
            "锁定捕获层保持透明不遮屏，仅解锁入口使用 scrimStrong 与 overlayText 圆底描边",
            !lock.contains("MediaOverlayTokens.scrimDense") &&
                lock.contains("MediaOverlayTokens.scrimStrong") &&
                lock.contains("MediaOverlayTokens.overlayText"),
        )
    }

    @Test
    fun topBarTitleUsesOverlayTextHierarchyWithoutPersistentTitleLayer() {
        val titleControls = source("ui/player/PlayerTopBarControls.kt")
        val overlays = source("ui/player/PlayerOverlays.kt")
        assertTrue(
            "顶栏标题取调色板 OverlayTextPrimary / overlayText，且收起态不渲染常驻标题",
            titleControls.contains("val titleForeground = palette.foreground") &&
                titleControls.contains("val titleSecondaryForeground = palette.secondaryForeground") &&
                titleControls.contains("foreground = titleForeground") &&
                titleControls.contains("secondaryForeground = titleSecondaryForeground") &&
                !overlays.contains("LocalPlayerPersistentTitle") &&
                !File(
                    KotlinSourceScanner.resolveMainJavaDir(workingDir),
                    "com/liyifan/oneframe/ui/player/PlayerPersistentChrome.kt",
                ).exists(),
        )
        val header = titleControls.substringAfter("internal fun PlayerTitleHeader(")
        assertTrue(
            "共用标题组件主行 foreground、副行 secondaryForeground 且单行省略",
            header.contains("color = foreground") &&
                header.contains("color = secondaryForeground") &&
                Regex("""maxLines = 1,""").findAll(header).count() >= 2,
        )
    }

    @Test
    fun errorOverlayFadesInLikeEndedOverlay() {
        val layout = source("ui/player/PlayerScreenLayout.kt")
        val errorIndex = layout.indexOf("ErrorOverlay(")
        assertTrue("播放页仍挂载 ErrorOverlay", errorIndex >= 0)
        val wrapping = layout.substring((errorIndex - 700).coerceAtLeast(0), errorIndex)
        assertTrue(
            "ErrorOverlay 包在 AnimatedVisibility 中使用 Motion.Enter.spec 淡入与 Motion.Exit.spec 淡出且不得含 tween",
            wrapping.contains("AnimatedVisibility(") &&
                wrapping.contains("fadeIn(animationSpec = Motion.Enter.spec)") &&
                wrapping.contains("fadeOut(animationSpec = Motion.Exit.spec)") &&
                !wrapping.contains("tween("),
        )
        val endedIndex = layout.indexOf("EndedOverlay(")
        val endedWrapping = layout.substring((endedIndex - 400).coerceAtLeast(0), endedIndex)
        assertTrue(
            "ErrorOverlay 与 EndedOverlay 使用同一 Entry 动效 token",
            endedWrapping.contains("fadeIn(animationSpec = Motion.Enter.spec)") &&
                !endedWrapping.contains("tween("),
        )
        assertFalse(
            "播放页布局源码不得再出现 legacy tween 动效",
            layout.contains("tween("),
        )
    }

    @Test
    fun hiddenControlsRevealLayerHasContentDescription() {
        val layout = source("ui/player/PlayerScreenLayout.kt")
        val revealIndex = layout.indexOf("showControlsLabel")
        assertTrue("播放页保留显示控制文案", revealIndex >= 0)
        val blockStart = layout.indexOf("if (isVideo && canRevealControlsByKey && !ui.controlsVisible)")
        assertTrue("隐藏控制层唤出层仅视频挂载", blockStart >= 0)
        val block = layout.substring(blockStart, (blockStart + 420).coerceAtMost(layout.length))
        assertTrue(
            "全屏唤出层提供 contentDescription 供 TalkBack 朗读",
            block.contains("role = Role.Button") &&
                block.contains("contentDescription = showControlsLabel") &&
                block.contains("onClick(label = showControlsLabel)"),
        )
    }
}
