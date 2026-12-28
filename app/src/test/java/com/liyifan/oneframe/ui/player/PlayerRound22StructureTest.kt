/*
[INPUT]: 依赖 JUnit 4、java.io.File、test/testing.KotlinSourceScanner、ui.formatPlaybackSpeed 与测试源码同包纯规则；读取 ui/player、ui/MediaFormat.kt 与中英 strings_player.xml
[OUTPUT]: 导出 PlayerRound22StructureTest（顶栏与底栏工具行 4dp 簇间距取自三段式度量、播放器设置画面比例改为面板内嵌分段选择器并直接选择下标、底栏倍速取整一致性、无痕徽标纳入顶栏焦点观察容器、底栏按可用宽度拆行并经受控展开内边距布局、RTL 步进按钮/手势 HUD/seekTo HUD 快进快退镜像的纯规则与结构门禁）
[POS]: test/ui/player 的第二十二轮验收结构门禁。经词法遮蔽锁定间距、选择器选中语义、焦点容器、宽度判决与 RTL 镜像接线，纯规则验证倍速格式化。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.formatPlaybackSpeed
import com.liyifan.oneframe.ui.theme.Spacing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlayerRound22StructureTest {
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
    fun top_bar_icon_buttons_use_cluster_gap_from_chrome_metrics() {
        val topBarControls = source("ui/player/PlayerTopBarControls.kt")
        val actionButtons = topBarControls
            .substringAfter("private fun TopBarActionButtons(")
            .substringBefore("private fun TopBarBackButton(")
        assertTrue(
            "顶栏全屏/画中画/设置按钮行必须使用 Row 与三段式度量 actionButtonSpacing（4dp 簇间距）",
            actionButtons.contains("Row(") &&
                actionButtons.contains("horizontalArrangement = Arrangement.spacedBy(params.actionSpacing)") &&
                actionButtons.contains("AppComponentTokens.IconButtonSize") &&
                topBarControls.contains("actionSpacing = metrics.actionButtonSpacing") &&
                playerChromeMetrics(PlayerChromeOrientation.Portrait).actionButtonSpacing == Spacing.s4,
        )
        val controls = source("ui/player/PlayerControls.kt")
        val utilityButtons = controls.substringAfter("val utilityButtons")
            .substringBefore("BoxWithConstraints(")
        val bottomChrome = source("ui/player/PlayerBottomChrome.kt")
        assertTrue(
            "底栏工具按钮行经 PlayerUtilityButtonRow 单行排列并以统一 4dp 簇间距固定槽位布局，不再用 Spacer 或换行 FlowRow",
            utilityButtons.contains("PlayerIconUtilityButton(") &&
                !utilityButtons.contains("Spacer(") &&
                bottomChrome.contains("PlayerUtilityButtonRow") &&
                bottomChrome.contains("spacing: Dp = Spacing.s4") &&
                !bottomChrome.contains("FlowRow("),
        )
    }

    @Test
    fun aspect_ratio_row_is_inline_segmented_selector_with_current_value() {
        val sheet = source("ui/player/PlayerSettingsSheet.kt")
        val picture = sheet.substringAfter("private fun PlayerPictureSection(")
            .substringBefore("private fun PlayerOtherSection(")
        assertTrue(
            "画面比例行改为面板内嵌分段芯片并直接选择下标，不再依赖下拉或循环切换",
            picture.contains("if (shouldShowPlayerResizeSetting(state.isVideo))") &&
                picture.contains("PlayerResizeModes.mapIndexed") &&
                picture.contains("PlayerSettingsSegmentedRow(") &&
                picture.contains("selected = state.resizeIndex") &&
                picture.contains("onSelect = callbacks.onSelectResize"),
        )
        assertTrue(
            "播放设置不再保留画面比例下拉与循环切换",
            !picture.contains("AppDropdownMenu(") &&
                !sheet.contains("onCycleResize") &&
                !sheet.contains("resizeLabel"),
        )
    }

    @Test
    fun aspect_ratio_selection_binding_and_actions_drive_resize_index() {
        val binding = source("ui/player/PlayerSheetsBinding.kt")
        assertTrue(
            "设置弹层绑定传入当前比例下标与选择回调",
            binding.contains("resizeIndex = ui.resizeIndex") &&
                binding.contains("onSelectResize = actions.selectResize"),
        )
        val actions = source("ui/player/PlayerScreenActions.kt")
        assertTrue(
            "selectResize 拒绝音频与越界下标并更新并显示 HUD",
            actions.contains("val selectResize: (Int) -> Unit") &&
                actions.contains("ui.selectResizeIndex(index, PlayerResizeModes.size)") &&
                actions.contains("if (!shouldShowPlayerResizeSetting(isVideo)) return@selectResize") &&
                actions.contains("if (index !in PlayerResizeModes.indices) return@selectResize"),
        )
        val state = source("ui/player/PlayerScreenState.kt")
        assertTrue(
            "PlayerScreenState 提供 selectResizeIndex 直接设置下标",
            state.contains("fun selectResizeIndex(index: Int, modeCount: Int): Int"),
        )
        assertTrue(
            "中英画面比例提示改为选择语义并复用现有选项文案",
            strings("values").contains("player_settings_resize_hint\">选择适应屏幕、铺满裁剪或拉伸填充") &&
                strings("values-en").contains("player_settings_resize_hint\">Choose fit, crop or stretch") &&
                strings("values").contains("player_resize_fit\">适应屏幕") &&
                strings("values-en").contains("player_resize_fit\">Fit to screen"),
        )
    }

    @Test
    fun playback_speed_format_rounds_like_playback_policy() {
        assertEquals("1.05x", formatPlaybackSpeed(1.05f))
        assertEquals("1.15x", formatPlaybackSpeed(1.15f))
        assertEquals("2.1x", formatPlaybackSpeed(2.1f))
        assertEquals("2.35x", formatPlaybackSpeed(2.35f))
        assertEquals("1x", formatPlaybackSpeed(1f))
        assertEquals("0.5x", formatPlaybackSpeed(0.5f))
        assertEquals("4x", formatPlaybackSpeed(10f))
        val mediaFormat = rawSource("ui/MediaFormat.kt")
        assertTrue(
            "formatPlaybackSpeed 委托 PlaybackSpeedPolicy.format 与弹层/HUD 一致",
            mediaFormat.contains("PlaybackSpeedPolicy.format(speed)"),
        )
    }

    @Test
    fun incognito_badge_focus_is_observed_by_top_bar_column() {
        val overlays = source("ui/player/PlayerOverlays.kt")
        val topBar = overlays
            .substringAfter("internal fun BoxScope.PlayerTopBarOverlay(")
            .substringBefore("internal fun IncognitoBadgeHost(")
        assertTrue(
            "焦点观察 modifier 挂在外层 Column 覆盖顶栏操作、无痕徽标与手势提示插槽",
            topBar.contains("Column(modifier = Modifier.fillMaxWidth().then(modifier))") &&
                topBar.contains("Box(modifier = Modifier.fillMaxWidth())") &&
                !topBar.contains("Box(modifier = Modifier.fillMaxWidth().then(modifier))"),
        )
        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "布局继续向 PlayerTopBarOverlay 传入 controlsFocusModifier",
            layout.contains("modifier = controlsFocusModifier,") &&
                layout.contains("PlayerTopBarOverlay("),
        )
    }

    @Test
    fun bottom_bar_stacks_by_usable_width_and_displayed_time_is_not_clipped() {
        val controls = source("ui/player/PlayerControls.kt")
        val live = controls
            .substringAfter("internal fun PlayerBottomControlsLive(")
            .substringBefore("private fun PlayerVolumeUtilityButton(")
        assertTrue(
            "底栏经 BoxWithConstraints 实测宽度并扣除水平内边距计算可用宽度后判决拆行",
            live.contains("BoxWithConstraints(") &&
                live.contains("playerBottomControlsGestureShield()") &&
                live.contains("bottomBarUsableWidthDp(layoutWidthDp, horizontalPadding.value)") &&
                live.contains("availableWidthDp = usableWidthDp") &&
                live.contains("playerChromeExpansionPaddings(") &&
                live.contains("horizontal = Spacing.none") &&
                live.contains("val horizontalPadding = insets.horizontal"),
        )
        val bottomChrome = source("ui/player/PlayerBottomChrome.kt")
        assertTrue(
            "窄宽拆行时将时间行与工具按钮行上下分排",
            bottomChrome.contains("if (stackControls) {") &&
                live.contains("BottomTimeAndToolsSection(") &&
                live.contains("LivePlaybackTimeTexts(") &&
                bottomChrome.contains("pinnedContent = utilityButtons") &&
                !live.contains("scrollableUtilityButtons"),
        )
    }

    @Test
    fun rtl_mirrors_fast_forward_and_rewind_step_buttons_and_gesture_hud() {
        val centerControls = source("ui/player/PlayerCenterControls.kt")
        val stepButton = centerControls
            .substringAfter("private fun SeekStepButton(")
            .substringBefore("fun PlayerCenterControls(")
        assertTrue(
            "步进按钮读取 LocalLayoutDirection 并在 RTL 镜像快进快退图标",
            stepButton.contains("LocalLayoutDirection.current == LayoutDirection.Rtl") &&
                stepButton.contains("graphicsLayer { scaleX = seekIconScaleX(isRtl) }"),
        )
        val hudControls = source("ui/player/PlayerHudViews.kt")
        val hudPill = hudControls
            .substringAfter("fun PlayerHudPill(")
        assertTrue(
            "HUD 图标在 mirrorInRtl 标记下按布局方向镜像",
            hudPill.contains("LocalLayoutDirection.current == LayoutDirection.Rtl") &&
                hudPill.contains("if (hud.mirrorInRtl) seekIconScaleX(isRtl) else 1f"),
        )
        val gesture = source("ui/player/PlayerGestureHost.kt")
        val dragSeekMove = gesture
            .substringAfter("private fun handleDragSeekMove(")
            .substringBefore("private fun handleVerticalAdjustStart(")
        assertTrue(
            "手势横滑进度不再弹居中 HUD（进度信息由进度条气泡承载），RTL 下位移方向需反向",
            !gesture.contains("mirrorInRtl = true") &&
                !dragSeekMove.contains("showHud(") &&
                !dragSeekMove.contains("PlayerHud(") &&
                gesture.contains("logicalDxFraction = if (isRtl) -dxFraction else dxFraction"),
        )
        val actions = source("ui/player/PlayerScreenActions.kt")
        val seekTo = actions
            .substringAfter("val seekTo: (Long, Long) -> Unit")
            .substringBefore("val stepFrame:")
        assertTrue(
            "中心控制组步进、遥控媒体键与方向键触发的快退/快进 HUD 必须标记 mirrorInRtl 供 RTL 镜像",
            seekTo.contains("AppIcons.FastRewind") &&
                seekTo.contains("AppIcons.FastForward") &&
                seekTo.contains("mirrorInRtl = true"),
        )
    }
}
