/*
[INPUT]: 依赖 JUnit 4、java.io.File、test/testing.KotlinSourceScanner、主源码 ui.player 的 PlayerKeyboardShortcut 与映射/步进/静音纯规则、Compose ui.input.key.Key
[OUTPUT]: 导出 PlayerKeyboardShortcutsTest（硬件键盘快捷键映射与修饰键透传、根焦点/控制层隐藏/D-pad 冲突准入矩阵、隐藏控制层非电视硬件键盘快捷键先于唤出分支消费且 F/M/DirectionCenter 回退不被吞纯规则、音量/亮度步进与静音切换纯规则，以及 PlayerScreenLayout 抢占分支条件/播放暂停与音量静音 HUD（含 VolumeX 静音图标）/touchControls 反馈、AppTooltip 自建气泡长按 400ms/悬停 500ms 与不使用 TooltipBox/PlainTooltip、interactivePointerIcon 手型指针与图标按钮 hint（含 AppSearchField clearHint）源码门禁）
[POS]: test/ui/player 的桌面输入纯规则与源码门禁。锁定快捷键只在 TV/键盘且非模态下经 onPreviewKeyEvent 消费、不抢占控制按钮的 D-pad/Enter 语义，并锁定悬停提示与指针类型接线。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.ui.input.key.Key
import com.liyifan.oneframe.domain.VolumeGainPolicy
import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

private val keyboardShortcutMainJavaDir: File by lazy {
    KotlinSourceScanner.resolveMainJavaDir(File(System.getProperty("user.dir") ?: ".").absoluteFile)
}

private fun keyboardShortcutCodeOf(path: String): String = when (path) {
    "ui/player/PlayerScreenLayout.kt" -> KotlinSourceScanner.playerScreenLayoutSource(keyboardShortcutMainJavaDir)
    "ui/folder/FolderScreen.kt" -> KotlinSourceScanner.folderScreenSource(keyboardShortcutMainJavaDir, mask = true)
    "ui/importflow/ImportScreen.kt" -> KotlinSourceScanner.importScreenSource(keyboardShortcutMainJavaDir, mask = true)
    else -> KotlinSourceScanner.kotlinSources(keyboardShortcutMainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, keyboardShortcutMainJavaDir) == path }
        .let { KotlinSourceScanner.maskNonCode(it.readText(Charsets.UTF_8)) }
}

class PlayerKeyboardShortcutsTest {
    private fun codeOf(path: String): String = keyboardShortcutCodeOf(path)

    @Test
    fun maps_playback_keys_and_passes_system_or_key_up_events() {
        assertEquals(
            PlayerKeyboardShortcut.TOGGLE_PLAY_PAUSE,
            resolvePlayerKeyboardShortcut(Key.Spacebar),
        )
        assertEquals(
            PlayerKeyboardShortcut.TOGGLE_PLAY_PAUSE,
            resolvePlayerKeyboardShortcut(Key.Enter),
        )
        assertEquals(
            PlayerKeyboardShortcut.TOGGLE_PLAY_PAUSE,
            resolvePlayerKeyboardShortcut(Key.NumPadEnter),
        )
        assertEquals(
            PlayerKeyboardShortcut.TOGGLE_PLAY_PAUSE,
            resolvePlayerKeyboardShortcut(Key.DirectionCenter),
        )
        assertEquals(
            PlayerKeyboardShortcut.SEEK_BACKWARD,
            resolvePlayerKeyboardShortcut(Key.DirectionLeft),
        )
        assertEquals(
            PlayerKeyboardShortcut.SEEK_FORWARD,
            resolvePlayerKeyboardShortcut(Key.DirectionRight),
        )
        assertEquals(
            PlayerKeyboardShortcut.VOLUME_UP,
            resolvePlayerKeyboardShortcut(Key.DirectionUp),
        )
        assertEquals(
            PlayerKeyboardShortcut.VOLUME_DOWN,
            resolvePlayerKeyboardShortcut(Key.DirectionDown),
        )
        assertEquals(
            PlayerKeyboardShortcut.BRIGHTNESS_UP,
            resolvePlayerKeyboardShortcut(Key.DirectionUp, isShiftPressed = true),
        )
        assertEquals(
            PlayerKeyboardShortcut.BRIGHTNESS_DOWN,
            resolvePlayerKeyboardShortcut(Key.DirectionDown, isShiftPressed = true),
        )
        assertEquals(
            PlayerKeyboardShortcut.TOGGLE_FULLSCREEN,
            resolvePlayerKeyboardShortcut(Key.F),
        )
        assertEquals(
            PlayerKeyboardShortcut.TOGGLE_MUTE,
            resolvePlayerKeyboardShortcut(Key.M),
        )
        assertNull(
            "KeyUp 必须透传",
            resolvePlayerKeyboardShortcut(Key.Spacebar, isKeyDown = false),
        )
        assertNull(
            "Shift+Space 不抢占文本/选择语义",
            resolvePlayerKeyboardShortcut(Key.Spacebar, isShiftPressed = true),
        )
        assertNull(
            "Shift+F/M 必须透传",
            resolvePlayerKeyboardShortcut(Key.F, isShiftPressed = true),
        )
        assertNull(
            "Shift+M 必须透传",
            resolvePlayerKeyboardShortcut(Key.M, isShiftPressed = true),
        )
        assertNull(
            "Ctrl 快捷键必须透传",
            resolvePlayerKeyboardShortcut(Key.F, isCtrlPressed = true),
        )
        assertNull(
            "Alt 快捷键必须透传",
            resolvePlayerKeyboardShortcut(Key.M, isAltPressed = true),
        )
        assertNull(
            "Meta 快捷键必须透传",
            resolvePlayerKeyboardShortcut(Key.Spacebar, isMetaPressed = true),
        )
        assertNull(
            "未映射字母键必须透传",
            resolvePlayerKeyboardShortcut(Key.A),
        )
    }

    @Test
    fun gating_avoids_dpad_focus_navigation_and_hidden_controls_conflicts() {
        assertTrue(
            "根节点持焦时空格/Enter 切换播放",
            shouldHandlePlayerKeyboardShortcut(
                PlayerKeyboardShortcut.TOGGLE_PLAY_PAUSE,
                rootHasFocus = true,
                controlsVisible = true,
                isVideo = true,
            ),
        )
        assertFalse(
            "焦点在控制按钮时不得抢占 Enter/Space 激活",
            shouldHandlePlayerKeyboardShortcut(
                PlayerKeyboardShortcut.TOGGLE_PLAY_PAUSE,
                rootHasFocus = false,
                controlsVisible = true,
                isVideo = true,
            ),
        )
        assertFalse(
            "控制层可见且焦点在按钮时左右键保留 D-pad 焦点导航",
            shouldHandlePlayerKeyboardShortcut(
                PlayerKeyboardShortcut.SEEK_FORWARD,
                rootHasFocus = false,
                controlsVisible = true,
                isVideo = true,
            ),
        )
        assertTrue(
            "根节点持焦时左右键快进快退",
            shouldHandlePlayerKeyboardShortcut(
                PlayerKeyboardShortcut.SEEK_FORWARD,
                rootHasFocus = true,
                controlsVisible = true,
                isVideo = true,
            ),
        )
        assertTrue(
            "控制层隐藏时左右键快进快退保持既有行为",
            shouldHandlePlayerKeyboardShortcut(
                PlayerKeyboardShortcut.SEEK_BACKWARD,
                rootHasFocus = false,
                controlsVisible = false,
                isVideo = true,
            ),
        )
        assertFalse(
            "上下键仅在根节点持焦时调节音量避免抢占 D-pad 焦点移动",
            shouldHandlePlayerKeyboardShortcut(
                PlayerKeyboardShortcut.VOLUME_UP,
                rootHasFocus = false,
                controlsVisible = true,
                isVideo = true,
            ),
        )
        assertTrue(
            "根节点持焦时上下键调节音量",
            shouldHandlePlayerKeyboardShortcut(
                PlayerKeyboardShortcut.VOLUME_DOWN,
                rootHasFocus = true,
                controlsVisible = true,
                isVideo = true,
            ),
        )
        assertTrue(
            "Shift+上下键在根节点持焦时调节亮度",
            shouldHandlePlayerKeyboardShortcut(
                PlayerKeyboardShortcut.BRIGHTNESS_UP,
                rootHasFocus = true,
                controlsVisible = true,
                isVideo = true,
            ),
        )
        assertTrue(
            "视频页 F 切换全屏",
            shouldHandlePlayerKeyboardShortcut(
                PlayerKeyboardShortcut.TOGGLE_FULLSCREEN,
                rootHasFocus = false,
                controlsVisible = true,
                isVideo = true,
            ),
        )
        assertFalse(
            "音频页 F 不触发全屏旋转",
            shouldHandlePlayerKeyboardShortcut(
                PlayerKeyboardShortcut.TOGGLE_FULLSCREEN,
                rootHasFocus = false,
                controlsVisible = true,
                isVideo = false,
            ),
        )
        assertTrue(
            "M 静音字母键在任意焦点下可用",
            shouldHandlePlayerKeyboardShortcut(
                PlayerKeyboardShortcut.TOGGLE_MUTE,
                rootHasFocus = false,
                controlsVisible = true,
                isVideo = false,
            ),
        )
    }

    @Test
    fun hidden_controls_hardware_keyboard_shortcuts_preempt_reveal_without_breaking_dpad() {
        assertTrue(
            "非电视硬件键盘隐藏控制层下空格先切换播放",
            shouldPreemptControlReveal(
                PlayerKeyboardShortcut.TOGGLE_PLAY_PAUSE,
                Key.Spacebar,
                controlsVisible = false,
                isTelevision = false,
            ),
        )
        assertTrue(
            "非电视硬件键盘隐藏控制层下 Enter 先切换播放",
            shouldPreemptControlReveal(
                PlayerKeyboardShortcut.TOGGLE_PLAY_PAUSE,
                Key.Enter,
                controlsVisible = false,
                isTelevision = false,
            ),
        )
        assertTrue(
            "非电视硬件键盘隐藏控制层下上下键先调音量/亮度",
            shouldPreemptControlReveal(
                PlayerKeyboardShortcut.VOLUME_UP,
                Key.DirectionUp,
                controlsVisible = false,
                isTelevision = false,
            ) &&
                shouldPreemptControlReveal(
                    PlayerKeyboardShortcut.VOLUME_DOWN,
                    Key.DirectionDown,
                    controlsVisible = false,
                    isTelevision = false,
                ) &&
                shouldPreemptControlReveal(
                    PlayerKeyboardShortcut.BRIGHTNESS_UP,
                    Key.DirectionUp,
                    controlsVisible = false,
                    isTelevision = false,
                ) &&
                shouldPreemptControlReveal(
                    PlayerKeyboardShortcut.BRIGHTNESS_DOWN,
                    Key.DirectionDown,
                    controlsVisible = false,
                    isTelevision = false,
                ),
        )
        assertFalse(
            "DirectionCenter 仍交给唤出分支",
            shouldPreemptControlReveal(
                PlayerKeyboardShortcut.TOGGLE_PLAY_PAUSE,
                Key.DirectionCenter,
                controlsVisible = false,
                isTelevision = false,
            ),
        )
        assertFalse(
            "电视遥控器保留唤出优先",
            shouldPreemptControlReveal(
                PlayerKeyboardShortcut.VOLUME_UP,
                Key.DirectionUp,
                controlsVisible = false,
                isTelevision = true,
            ),
        )
        assertFalse(
            "控制层可见时不抢占",
            shouldPreemptControlReveal(
                PlayerKeyboardShortcut.TOGGLE_PLAY_PAUSE,
                Key.Spacebar,
                controlsVisible = true,
                isTelevision = false,
            ),
        )
        assertFalse(
            "F 非唤出冲突键不走抢占分支",
            shouldPreemptControlReveal(
                PlayerKeyboardShortcut.TOGGLE_FULLSCREEN,
                Key.F,
                controlsVisible = false,
                isTelevision = false,
            ),
        )
        assertFalse(
            "M 非唤出冲突键不走抢占分支",
            shouldPreemptControlReveal(
                PlayerKeyboardShortcut.TOGGLE_MUTE,
                Key.M,
                controlsVisible = false,
                isTelevision = false,
            ),
        )
        assertFalse(
            "无快捷键映射不抢占",
            shouldPreemptControlReveal(
                shortcut = null,
                key = Key.Spacebar,
                controlsVisible = false,
                isTelevision = false,
            ),
        )
        assertTrue(
            "控制层隐藏时根节点无焦点也可播放暂停",
            shouldHandlePlayerKeyboardShortcut(
                PlayerKeyboardShortcut.TOGGLE_PLAY_PAUSE,
                rootHasFocus = false,
                controlsVisible = false,
                isVideo = true,
            ),
        )
        assertTrue(
            "控制层隐藏时上下键调节音量与亮度",
            shouldHandlePlayerKeyboardShortcut(
                PlayerKeyboardShortcut.VOLUME_UP,
                rootHasFocus = false,
                controlsVisible = false,
                isVideo = true,
            ) &&
                shouldHandlePlayerKeyboardShortcut(
                    PlayerKeyboardShortcut.BRIGHTNESS_DOWN,
                    rootHasFocus = false,
                    controlsVisible = false,
                    isVideo = true,
                ),
        )
    }

    @Test
    fun hidden_controls_fullscreen_mute_and_center_confirm_fall_through_to_later_branches() {
        val fullscreen = resolvePlayerKeyboardShortcut(Key.F)
        assertEquals(PlayerKeyboardShortcut.TOGGLE_FULLSCREEN, fullscreen)
        assertFalse(
            "F 不属于隐藏控制层抢占键，必须落回常规快捷键分支",
            shouldPreemptControlReveal(
                shortcut = fullscreen,
                key = Key.F,
                controlsVisible = false,
                isTelevision = false,
            ),
        )
        assertTrue(
            "视频页隐藏控制层下 F 仍可切换全屏",
            shouldHandlePlayerKeyboardShortcut(
                shortcut = fullscreen!!,
                rootHasFocus = false,
                controlsVisible = false,
                isVideo = true,
            ),
        )
        assertTrue(
            "控制层隐藏时 F 不在唤出按键集合，必须由常规快捷键分支消费",
            !isControlRevealKey(Key.F),
        )

        val mute = resolvePlayerKeyboardShortcut(Key.M)
        assertEquals(PlayerKeyboardShortcut.TOGGLE_MUTE, mute)
        assertFalse(
            "M 不属于隐藏控制层抢占键，必须落回常规快捷键分支",
            shouldPreemptControlReveal(
                shortcut = mute,
                key = Key.M,
                controlsVisible = false,
                isTelevision = false,
            ),
        )
        assertTrue(
            "隐藏控制层下 M 仍可静音",
            shouldHandlePlayerKeyboardShortcut(
                shortcut = mute!!,
                rootHasFocus = false,
                controlsVisible = false,
                isVideo = false,
            ),
        )
        assertTrue("M 不在唤出按键集合", !isControlRevealKey(Key.M))

        val center = resolvePlayerKeyboardShortcut(Key.DirectionCenter)
        assertEquals(PlayerKeyboardShortcut.TOGGLE_PLAY_PAUSE, center)
        assertFalse(
            "DirectionCenter 不进入抢占分支，必须交给唤出分支",
            shouldPreemptControlReveal(
                shortcut = center,
                key = Key.DirectionCenter,
                controlsVisible = false,
                isTelevision = false,
            ),
        )
        assertTrue("DirectionCenter 必须属于控制层唤出按键", isControlRevealKey(Key.DirectionCenter))
        assertTrue("空格仍属于控制层唤出按键集合", isControlRevealKey(Key.Spacebar))
        assertTrue("Enter 仍属于控制层唤出按键集合", isControlRevealKey(Key.Enter))

        val layout = codeOf("ui/player/PlayerScreenLayout.kt")
        val previewBlock = layout.substringAfter(".onPreviewKeyEvent {")
            .substringBefore(".focusRequester(rootFocusRequester)")
        val preemptIndex = previewBlock.indexOf("shouldPreemptControlReveal(")
        val arrowIndex = previewBlock.indexOf("-> {", preemptIndex)
        assertTrue("必须存在经 shouldPreemptControlReveal 的隐藏控制层分支", preemptIndex >= 0 && arrowIndex > preemptIndex)
        val branchStart = previewBlock.lastIndexOf("event.type == KeyEventType.KeyDown", preemptIndex)
        val guard = previewBlock.substring(branchStart, arrowIndex)
        assertTrue(
            "抢占条件必须直接包含 shouldPreemptControlReveal 与 shortcut 非空判断，未命中时不得匹配该分支",
            branchStart >= 0 &&
                guard.contains("canHandlePlayerKeyboardShortcuts") &&
                guard.contains("!televisionUi") &&
                guard.contains("!ui.controlsVisible") &&
                guard.contains("keyboardShortcut != null") &&
                guard.contains("shouldPreemptControlReveal("),
        )
        val bodyEnd = previewBlock.indexOf("event.type == KeyEventType.KeyDown", arrowIndex)
        val preemptBody = if (bodyEnd > arrowIndex) {
            previewBlock.substring(arrowIndex, bodyEnd)
        } else {
            previewBlock.substring(arrowIndex)
        }
        assertFalse(
            "抢占分支不得保留 else 返回 false 吞掉 F/M/DirectionCenter 后续分支",
            preemptBody.contains("else") || preemptBody.contains("false"),
        )
        assertTrue(
            "抢占分支命中后消费快捷键",
            preemptBody.contains("handlePlayerKeyboardShortcut(keyboardShortcut)") &&
                preemptBody.contains("true"),
        )
        assertTrue(
            "抢占分支之后仍保留唤出分支与常规快捷键分支",
            previewBlock.substring(arrowIndex).contains("isControlRevealKey(event.key)") &&
                previewBlock.substringAfter("isControlRevealKey(event.key)")
                    .contains("handlePlayerKeyboardShortcut(keyboardShortcut)"),
        )
    }

    @Test
    fun volume_brightness_and_mute_math_stay_in_range() {
        assertEquals(0.55f, adjustKeyboardVolume(0.5f, increase = true), 0.0001f)
        assertEquals(0.45f, adjustKeyboardVolume(0.5f, increase = false), 0.0001f)
        assertEquals(VolumeGainPolicy.MAX_LEVEL, adjustKeyboardVolume(2.99f, increase = true), 0.0001f)
        assertEquals(VolumeGainPolicy.MIN_LEVEL, adjustKeyboardVolume(0.01f, increase = false), 0.0001f)
        assertEquals(0.55f, adjustKeyboardBrightness(0.5f, increase = true), 0.0001f)
        assertEquals(0.45f, adjustKeyboardBrightness(0.5f, increase = false), 0.0001f)
        assertEquals(1f, adjustKeyboardBrightness(0.99f, increase = true), 0.0001f)
        assertEquals(0.01f, adjustKeyboardBrightness(0.02f, increase = false), 0.0001f)
        assertEquals(0f, resolveMuteToggleVolume(0.8f, 0.6f), 0.0001f)
        assertEquals(0.6f, resolveMuteToggleVolume(0f, 0.6f), 0.0001f)
        assertEquals(
            VolumeGainPolicy.DEFAULT_LEVEL,
            resolveMuteToggleVolume(0f, 0f),
            0.0001f,
        )
    }

    @Test
    fun player_screen_consumes_shortcuts_in_preview_key_and_is_gated_by_input_mode() {
        val layout = codeOf("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "快捷键仅在 TV/键盘输入且可交互时启用",
            layout.contains("val canHandlePlayerKeyboardShortcuts = keyboardOrTelevisionInput && canRevealControlsByKey"),
        )
        assertTrue(
            "快捷键必须经根 onPreviewKeyEvent 消费并在模态期间关闭",
            layout.contains(".onPreviewKeyEvent {") &&
                layout.contains("canHandlePlayerKeyboardShortcuts &&") &&
                layout.contains("!modalVisible"),
        )
        assertTrue(
            "布局必须调用纯映射与消费准入规则并读取键盘修饰键",
            layout.contains("resolvePlayerKeyboardShortcut(") &&
                layout.contains("shouldHandlePlayerKeyboardShortcut(") &&
                layout.contains("event.isShiftPressed") &&
                layout.contains("event.isCtrlPressed") &&
                layout.contains("event.isAltPressed") &&
                layout.contains("event.isMetaPressed"),
        )
        assertTrue(
            "快捷键动作接线覆盖播放暂停、快进快退、音量、亮度、全屏与静音",
            layout.contains("actions.togglePlayPause()") &&
                layout.contains("actions.seekTo(player.currentPosition - rewindStepMs, -rewindStepMs)") &&
                layout.contains("actions.seekTo(player.currentPosition + forwardStepMs, forwardStepMs)") &&
                layout.contains("actions.onVolumeLevelChange(target)") &&
                layout.contains("actions.onVolumeCommit(target)") &&
                layout.contains("actions.onBrightnessChange(target)") &&
                layout.contains("actions.toggleFullscreenOrientation(isLandscape)") &&
                layout.contains("PlayerKeyboardShortcut.TOGGLE_MUTE"),
        )
        val preemptIndex = layout.indexOf("shouldPreemptControlReveal(")
        val revealIndex = layout.indexOf("isControlRevealKey(")
        assertTrue(
            "隐藏控制层非电视硬件键盘快捷键必须经纯规则先于唤出分支消费",
            layout.contains("val televisionUi = rememberTelevisionDevice()") &&
                preemptIndex >= 0 &&
                revealIndex > preemptIndex &&
                layout.contains("shouldHandlePlayerKeyboardShortcut(") &&
                layout.contains("isTelevision = televisionUi"),
        )
        val keyboardActions = codeOf("ui/player/PlayerScreenKeyboardActions.kt")
        val handlerStart = keyboardActions.indexOf("internal fun performPlayerKeyboardShortcut(")
        val handler = if (handlerStart >= 0) {
            keyboardActions.substring(handlerStart)
        } else {
            ""
        }
        assertTrue(
            "键盘音量与静音必须复用 PlayerHud 显示百分比或静音文案并刷新控制层隐藏计时",
            handler.contains("PlayerKeyboardShortcut.VOLUME_UP,") &&
                handler.contains("PlayerKeyboardShortcut.TOGGLE_MUTE") &&
                handler.contains("PlayerHud(") &&
                handler.contains("AppIcons.VolumeUp") &&
                handler.contains("AppIcons.VolumeX") &&
                handler.contains("R.string.player_hud_volume") &&
                (
                    handler.contains("R.string.player_hud_muted") ||
                        (handler.contains("mutedHudLabel") && layout.contains("R.string.player_hud_muted"))
                    ) &&
                handler.contains("VolumeGainPolicy.percentLabel(target)") &&
                Regex("actions\\.touchControls\\(\\)").findAll(handler).count() >= 6,
        )
        assertTrue(
            "键盘播放暂停必须复用 player_hud_playing/player_hud_paused 与 PlayArrow/Pause 图标弹出 HUD",
            handler.contains("PlayerKeyboardShortcut.TOGGLE_PLAY_PAUSE") &&
                handler.contains("R.string.player_hud_playing") &&
                handler.contains("R.string.player_hud_paused") &&
                handler.contains("AppIcons.PlayArrow") &&
                handler.contains("AppIcons.Pause") &&
                handler.contains("actions.showHud("),
        )
    }

    @Test
    fun app_tooltip_shows_on_mouse_hover_without_changing_touch_long_press() {
        val tooltip = codeOf("ui/components/AppTooltip.kt")
        assertTooltipDelaysAndHover(tooltip)
        assertTooltipFocusAndLongPress(tooltip)
        assertPageTooltipLabels()
    }

    private fun assertTooltipDelaysAndHover(tooltip: String) {
        assertTrue(
            "AppTooltip 长按 400ms 与悬停 500ms 延迟常量",
            tooltip.contains("internal const val APP_TOOLTIP_LONG_PRESS_MS: Long = 400L") &&
                tooltip.contains("internal const val APP_TOOLTIP_HOVER_MS: Long = 500L"),
        )
        assertTrue(
            "AppTooltip 必须经 hoverable 收集鼠标悬停态并按 500ms 延迟显示",
            tooltip.contains("val hoverInteractionSource = remember { MutableInteractionSource() }") &&
                tooltip.contains("hoverInteractionSource.collectIsHoveredAsState()") &&
                tooltip.contains(".hoverable(hoverInteractionSource)") &&
                tooltip.contains("LaunchedEffect(hovered)") &&
                tooltip.contains("delay(APP_TOOLTIP_HOVER_MS)") &&
                tooltip.contains("hoverVisible = true"),
        )
    }

    private fun assertTooltipFocusAndLongPress(tooltip: String) {
        assertTrue(
            "AppTooltip 保留焦点态与长按 400ms 显示并在锚点旁弹出气泡",
            tooltip.contains(".onFocusChanged { focused = it.hasFocus }") &&
                tooltip.contains("withTimeoutOrNull(APP_TOOLTIP_LONG_PRESS_MS)") &&
                tooltip.contains("val visible = hoverVisible || focused || longPressVisible") &&
                tooltip.contains("Popup(") &&
                tooltip.contains("TooltipBubble("),
        )
        assertTrue(
            "气泡自绘 surface + borderHairline + radiusSmall 不再使用 Material3 TooltipBox/PlainTooltip",
            tooltip.contains("AppShapeSmall") &&
                tooltip.contains("palette.surface") &&
                tooltip.contains("palette.borderHairline") &&
                tooltip.contains("AppTextStyles.caption") &&
                !tooltip.contains("TooltipBox(") &&
                !tooltip.contains("PlainTooltip("),
        )
    }

    private fun assertPageTooltipLabels() {
        val search = codeOf("ui/search/SearchScreen.kt")
        val searchField = codeOf("ui/components/AppSearchField.kt")
        val folder = codeOf("ui/folder/FolderScreen.kt")
        val home = codeOf("ui/home/HomeScreen.kt")
        assertTrue(
            "搜索清除、目录视图切换/搜索图标按钮提供 hint，首页搜索/导入/网络媒体 AppIconButton 提供 hint 说明",
            search.contains("clearHint = stringResource(R.string.search_clear_query)") &&
                searchField.contains("hint = state.clearHint") &&
                folder.contains("hint = folderSearchLabel") &&
                folder.contains("hint = viewModeLabel") &&
                home.contains("hint = stringResource(R.string.home_search_media)") &&
                home.contains("hint = stringResource(R.string.home_import_folder)") &&
                home.contains("hint = stringResource(R.string.home_network_media)"),
        )
    }

    @Test
    fun interactive_controls_declare_hand_pointer_icon() {
        val inputFocus = codeOf("ui/components/InputDeviceFocus.kt")
        assertTrue(
            "输入设备辅助必须提供桌面手型指针修饰",
            inputFocus.contains("fun Modifier.interactivePointerIcon(): Modifier") &&
                inputFocus.contains("pointerHoverIcon(PointerIcon.Hand)"),
        )
        listOf(
            "ui/components/AppClickableSurface.kt",
            "ui/components/AppFocusIconButton.kt",
            "ui/components/AppButtons.kt",
            "ui/components/AppTextButton.kt",
            "ui/components/MediaListRow.kt",
            "ui/folder/FolderMediaItems.kt",
            "ui/folder/FolderMediaGridTile.kt",
            "ui/navigation/RootTabShell.kt",
            "ui/home/HomeRails.kt",
        ).forEach { path ->
            val code = codeOf(path)
            assertTrue(
                "$path 必须调用 interactivePointerIcon() 设置桌面手型光标",
                code.contains(".interactivePointerIcon()"),
            )
        }
    }
}
