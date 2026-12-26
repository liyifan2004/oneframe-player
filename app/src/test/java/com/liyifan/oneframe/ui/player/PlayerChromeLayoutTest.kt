/*
[INPUT]: 依赖 JUnit 4、android.content.pm.ActivityInfo、androidx.compose.ui.unit.dp/sp、testing.KotlinSourceScanner、ui.player 三段式布局模型（PlayerChromeOrientation、playerChromeMetrics、resolvePlayerChromeOrientation、resolvePlayerChromeInsets、resolvePlayerCalloutHeights、resolveFullscreenOrientationRequest、PLAYER_UTILITY_ICON_SIZE、PLAYER_LOCK_ICON_SIZE、PLAYER_TOOL_SLOT_WIDTH、PLAYER_PORTRAIT_TRANSPORT_EDGE、resolveSeekBarCornerTreatment、resolveSeekBarCollapsedEndInset、resolvePlayerTitleTypography、resolveAnimatedPlayerTitleTypography、PERSISTENT_TITLE_SIZE_SP/PERSISTENT_PATH_SIZE_SP 等）与 ui.theme（AppComponentTokens、AppIconSize、AppPlayerLayout、MediaOverlayTokens、Spacing）
[OUTPUT]: 导出 PlayerChromeLayoutTest（三段式安全区 O1–O3 对称内缩与状态栏/导航栏 inset、A 顶部层 A1→A2 与全屏退出不依赖允许判定、B1 横屏绝对居中与竖屏靠左、C 底部层进度条对称与时间靠左工具靠右 4dp 簇间距与 48dp 槽位 52dp 图标中心距、标题 13/11sp↔17/13sp 与同一曲线过渡、呼出态 60% 黑 96–120dp 遮罩、锁定图标光学修正、工具行固定槽位靠右，13 个用例）
[POS]: test/ui/player 的播放器 chrome 三段式重排门禁，覆盖 F-36/F-37/F-38/F-39/F-40/F-41/F-42 与视觉硬约束 O1–O7。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.content.pm.ActivityInfo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppPlayerLayout
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.Spacing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlayerChromeLayoutTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun source(relativePath: String): String {
        val file = File(mainJavaDir, "com/liyifan/oneframe/$relativePath")
        assertTrue("找不到源码：$relativePath", file.isFile)
        return KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
    }

    private fun resolveResDir(): File {
        val candidates = listOf(
            File(workingDir, "src/main/res"),
            File(workingDir, "app/src/main/res"),
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: throw AssertionError("找不到 res 目录：${workingDir.absolutePath}")
    }

    @Test
    fun safeInsetsAreSymmetricWithMaxCutoutPlus16AndTopBottomRules() {
        val portrait = resolvePlayerChromeInsets(
            orientation = PlayerChromeOrientation.Portrait,
            system = PlayerChromeSystemInsets(
                statusBarTop = 24.dp,
                displayCutoutTop = 32.dp,
                displayCutoutLeft = 0.dp,
                displayCutoutRight = 0.dp,
                navigationBarBottom = 24.dp,
            ),
        )
        assertEquals("O2 竖屏顶部只取状态栏 inset", 24.dp, portrait.top)
        assertEquals("O3 底部取导航栏 inset", 24.dp, portrait.bottom)
        assertEquals("O1 无横向开孔时左右各 16dp", 16.dp, portrait.left)
        assertEquals(portrait.left, portrait.right)

        // 横屏左侧前置摄像头开孔：单侧内缩必须被 max(left,right)+16dp 收敛成对称值。
        val landscape = resolvePlayerChromeInsets(
            orientation = PlayerChromeOrientation.Landscape,
            system = PlayerChromeSystemInsets(
                statusBarTop = 24.dp,
                displayCutoutTop = 0.dp,
                displayCutoutLeft = 46.dp,
                displayCutoutRight = 0.dp,
                navigationBarBottom = 24.dp,
            ),
        )
        assertEquals("O2 横屏顶部取状态栏与开孔顶的较大值", 24.dp, landscape.top)
        assertEquals("O1 对称内缩 = max(46,0)+16", 62.dp, landscape.left)
        assertEquals("O1 左右必须完全相等", landscape.left, landscape.right)
        assertEquals(landscape.horizontal, landscape.left)

        val landscapeTopCutout = resolvePlayerChromeInsets(
            orientation = PlayerChromeOrientation.Landscape,
            system = PlayerChromeSystemInsets(
                statusBarTop = 24.dp,
                displayCutoutTop = 40.dp,
                displayCutoutLeft = 0.dp,
                displayCutoutRight = 0.dp,
                navigationBarBottom = 24.dp,
            ),
        )
        assertEquals("O2 横屏顶部取 max(状态栏, cutout 顶)", 40.dp, landscapeTopCutout.top)

        val rightCutout = resolvePlayerChromeInsets(
            orientation = PlayerChromeOrientation.Landscape,
            system = PlayerChromeSystemInsets(
                statusBarTop = 24.dp,
                displayCutoutTop = 0.dp,
                displayCutoutLeft = 10.dp,
                displayCutoutRight = 46.dp,
                navigationBarBottom = 24.dp,
            ),
        )
        assertEquals("O1 右侧开孔同样取两侧较大值后对称", 62.dp, rightCutout.left)
        assertEquals(rightCutout.left, rightCutout.right)
    }

    @Test
    fun portraitAndLandscapeUseIndependentMetricsWithRowSpacingLadder() {
        val portrait = playerChromeMetrics(PlayerChromeOrientation.Portrait)
        val landscape = playerChromeMetrics(PlayerChromeOrientation.Landscape)
        assertEquals(PlayerChromeOrientation.Portrait, resolvePlayerChromeOrientation(isLandscape = false))
        assertEquals(PlayerChromeOrientation.Landscape, resolvePlayerChromeOrientation(isLandscape = true))
        assertNotEquals("横竖屏中线控制组间距必须独立设定", portrait.centerControlGap, landscape.centerControlGap)
        assertEquals("竖屏传输组 8dp → 4dp 簇间距", Spacing.s4, portrait.centerControlGap)
        assertEquals("横屏画面层传输组维持 16dp", Spacing.s16, landscape.centerControlGap)
        assertEquals("C3 工具组统一 4dp 簇间距", Spacing.s4, portrait.utilityButtonSpacing)
        assertEquals(Spacing.s4, landscape.utilityButtonSpacing)
        assertEquals("A1 操作按钮行统一 4dp 簇间距", Spacing.s4, portrait.actionButtonSpacing)
        assertEquals(Spacing.s4, landscape.actionButtonSpacing)
        assertEquals("竖屏传输组 8dp 等间距", Spacing.s8, portrait.transportButtonSpacing)
        assertEquals(Spacing.s16, landscape.transportButtonSpacing)
        assertEquals("行间间距取 8dp 阶梯", Spacing.s8, portrait.rowGap)
        assertEquals(Spacing.s8, landscape.rowGap)
        assertEquals("底部行间 bottomRowGap 保持 8dp", Spacing.s8, portrait.bottomRowGap)
        assertEquals(Spacing.s8, landscape.bottomRowGap)
        assertEquals("工具槽位保持 48dp 触控目标", AppComponentTokens.TouchTarget, PLAYER_TOOL_SLOT_WIDTH)
        assertEquals(
            "组内相邻图标中心距 = 48 + 4 = 52dp",
            52f,
            (PLAYER_TOOL_SLOT_WIDTH + portrait.utilityButtonSpacing).value,
            0.001f,
        )
        assertTrue("顶部遮罩高度必须在 132–144dp", portrait.scrimHeight.value in 132f..144f)
        assertEquals(AppPlayerLayout.topBarScrimHeight, portrait.scrimHeight)
        assertEquals(AppPlayerLayout.topBarScrimHeight, landscape.scrimHeight)
        assertTrue("底部遮罩高度必须在 96–120dp", AppPlayerLayout.chromeScrimHeight.value in 96f..120f)
        assertEquals(Spacing.none, portrait.topBarVerticalPadding)
        assertEquals(Spacing.none, landscape.topBarVerticalPadding)
    }

    @Test
    fun calloutHeightsReflectThreeSectionModel() {
        val portrait = resolvePlayerCalloutHeights(PlayerChromeOrientation.Portrait, layoutWidthDp = 400f)
        val landscape = resolvePlayerCalloutHeights(PlayerChromeOrientation.Landscape, layoutWidthDp = 800f)
        val portraitRatio = portrait.total.value / 800f
        val landscapeRatio = landscape.total.value / 400f
        assertTrue("竖屏呼出控件上下合计 $portraitRatio 必须 ≤ 45%", portraitRatio <= 0.45f + 0.0001f)
        assertTrue("横屏呼出控件上下合计 $landscapeRatio 必须 ≤ 55%", landscapeRatio <= 0.55f + 0.0001f)
        assertTrue("横屏上下合计绝对高度必须低于竖屏", landscape.total < portrait.total)
        val portraitWithTimer = resolvePlayerCalloutHeights(
            PlayerChromeOrientation.Portrait,
            withTimerLabel = true,
            layoutWidthDp = 400f,
        )
        val landscapeWithTimer = resolvePlayerCalloutHeights(
            PlayerChromeOrientation.Landscape,
            withTimerLabel = true,
            layoutWidthDp = 800f,
        )
        assertTrue(portraitWithTimer.total.value / 800f <= 0.50f + 0.0001f)
        assertTrue(landscapeWithTimer.total.value / 400f <= 0.65f + 0.0001f)
        assertTrue("带定时行时横屏绝对高度仍低于竖屏", landscapeWithTimer.total < portraitWithTimer.total)
        assertTrue("竖屏底部层必须计入传输组", portrait.bottom > landscape.bottom)
        val layout = source("ui/player/PlayerScreenLayout.kt")
        val controls = source("ui/player/PlayerControls.kt")
        val bottomChrome = source("ui/player/PlayerBottomChrome.kt")
        assertTrue(
            "底栏实际按三段式安全区与统一 C 层排版",
            layout.contains("portraitTransport = if (!isLandscape) videoTransportControls else null") &&
                controls.contains("rememberPlayerChromeInsets(") &&
                controls.contains("PLAYER_CHROME_PROGRESS_TAG") &&
                bottomChrome.contains("PLAYER_CHROME_TIME_TAG") &&
                bottomChrome.contains("PLAYER_CHROME_TOOLS_TAG"),
        )
    }

    @Test
    fun topBarActionRowPrecedesTitleBlockInBothOrientations() {
        val topBar = source("ui/player/PlayerTopBarControls.kt")
        val layout = topBar.substringAfter("fun TopBarOverlay(").substringBefore("private data class TopBarActionParams")
        assertFalse("顶栏不得保留 stackTitleBelow 竖屏分支", layout.contains("stackTitleBelow"))
        assertFalse("顶栏不得再按方向拆成横屏单行 Row[返回, 标题, 按钮]", layout.contains("Row(\n                modifier = containerModifier"))
        val actionRowIndex = layout.indexOf("PLAYER_CHROME_TOP_ACTIONS_TAG")
        val titleIndex = layout.indexOf("PLAYER_CHROME_TOP_TITLE_TAG")
        assertTrue("A1 按钮行必须在 A2 标题块之前创建", actionRowIndex in 0 until titleIndex)
        assertTrue(
            "A1 按钮行贴安全区顶边且高度 48dp，上下不加额外 padding",
            layout.contains(".padding(top = insets.top, start = insets.horizontal, end = insets.horizontal)") &&
                layout.contains(".height(AppComponentTokens.IconButtonSize)"),
        )
        assertTrue(
            "A1 右侧操作按钮行间距取自三段式度量 actionButtonSpacing",
            layout.contains("actionSpacing = metrics.actionButtonSpacing") &&
                topBar.contains("horizontalArrangement = Arrangement.spacedBy(params.actionSpacing)"),
        )
        assertTrue(
            "A2 标题块位于 A1 下方并随呼出分数位移到安全区顶边",
            layout.contains(".padding(top = metrics.rowGap)") &&
                layout.contains(".offset {") &&
                layout.contains("y = -(collapseDistancePx * (1f - expansionFraction)).roundToInt()"),
        )
    }

    @Test
    fun collapsedPersistentTopBarActionsLeaveAccessibilityAndFocusTraversal() {
        val topBar = source("ui/player/PlayerTopBarControls.kt")
        val overlay = topBar.substringAfter("fun TopBarOverlay(").substringBefore("private data class TopBarActionParams")
        assertTrue(
            "A1 按钮行收起态必须显式声明 invisibleToUser 与不可聚焦",
            overlay.contains("semantics { invisibleToUser() }") &&
                overlay.contains("focusProperties { canFocus = false }"),
        )
        val actions = topBar.substringAfter("private fun TopBarActionButtons(")
            .substringBefore("private fun TopBarBackButton(")
        assertTrue(
            "A1 右侧操作按钮收起态必须清语义并退出焦点遍历且禁掉工具提示交互",
            actions.contains("clearAndSetSemantics { invisibleToUser() }") &&
                actions.contains("focusProperties { canFocus = false }") &&
                actions.contains("fullscreenLabel.takeIf { params.actionsVisible }") &&
                actions.contains("pipLabel.takeIf { params.actionsVisible }") &&
                actions.contains("settingsLabel.takeIf { params.actionsVisible }"),
        )
        val back = topBar.substringAfter("private fun TopBarBackButton(")
        assertTrue(
            "A1 返回按钮收起态必须清语义并退出焦点遍历且禁掉工具提示交互",
            back.contains("clearAndSetSemantics { invisibleToUser() }") &&
                back.contains("focusProperties { canFocus = false }") &&
                back.contains("backLabel.takeIf { transition.actionsVisible }"),
        )
    }

    @Test
    fun fullscreenButtonAlwaysVisibleAndReturnsToPortrait() {
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
            resolveFullscreenOrientationRequest(isLandscape = true),
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
            resolveFullscreenOrientationRequest(isLandscape = false),
        )
        val topBar = source("ui/player/PlayerTopBarControls.kt")
        val actions = topBar.substringAfter("private fun TopBarActionButtons(").substringBefore("private fun TopBarBackButton(")
        assertTrue(
            "横屏全屏按钮图标与说明切换为退出全屏",
            actions.contains("AppIcons.ExitFullscreen") &&
                actions.contains("AppIcons.Fullscreen") &&
                actions.contains("R.string.player_exit_fullscreen") &&
                actions.contains("R.string.player_force_landscape"),
        )
        assertFalse(
            "全屏按钮不得再被 canApplyPlayerOrientation 门控隐藏",
            actions.contains("canApplyPlayerOrientation") || topBar.contains("fullscreenAllowed"),
        )
        val overlays = source("ui/player/PlayerOverlays.kt")
        assertTrue(
            "点击全屏按钮按当前方向切换并回到竖屏",
            overlays.contains("actions.toggleFullscreenOrientation(isLandscape)"),
        )
        val screenActions = source("ui/player/PlayerScreenActions.kt")
        assertTrue(
            "方向切换请求统一经 resolveFullscreenOrientationRequest 生成",
            screenActions.contains("resolveFullscreenOrientationRequest(isLandscape)") &&
                !screenActions.contains("SCREEN_ORIENTATION_SENSOR_PORTRAIT") &&
                !screenActions.contains("SCREEN_ORIENTATION_SENSOR_LANDSCAPE"),
        )
        val toggle = screenActions.substringAfter("fun toggleFullscreenOrientation(").substringBefore("fun lockControls(")
        assertTrue(
            "退出全屏不依赖允许进入全屏的窗口判定，仅进入全屏才检查 canApplyPlayerOrientation",
            toggle.contains("if (!isLandscape)") &&
                toggle.indexOf("if (!isLandscape)") < toggle.indexOf("canApplyPlayerOrientation("),
        )
        val effects = source("ui/player/PlayerScreenSessionEffects.kt")
        val applyBlock = effects.substringAfter("private fun applyRequestedOrientation(")
        assertTrue(
            "显式会话方向覆盖优先且不会被重置为 UNSPECIFIED",
            applyBlock.indexOf("if (sessionOverride != null)") in 0..applyBlock.indexOf("if (!orientationAllowed)") &&
                applyBlock.contains("targetActivity.requestedOrientation = sessionOverride"),
        )
        val zh = File(resolveResDir(), "values/strings_player.xml").readText(Charsets.UTF_8)
        val en = File(resolveResDir(), "values-en/strings_player.xml").readText(Charsets.UTF_8)
        assertTrue(zh.contains("name=\"player_exit_fullscreen\">退出全屏"))
        assertTrue(en.contains("name=\"player_exit_fullscreen\">Exit fullscreen"))
    }

    @Test
    fun landscapeTransportIsCenteredInPictureLayerAndPortraitTransportSitsInBottomLayer() {
        val layers = source("ui/player/PlayerScreenControlLayers.kt")
        val centerLayer = layers.substringAfter("internal fun BoxScope.PlayerVideoCenterControlsLayer(")
            .substringBefore("internal fun BoxScope.PlayerVideoBottomControlsLayer(")
        val landscapeBranch = centerLayer
            .substringAfter("if (isLandscape && !foldPosture.isTabletop) {")
            .substringBefore("} else {")
        assertTrue(
            "横屏 B1 传输组绝对居中于画面层（无 offset、无底部预留、无导航栏补偿）",
            landscapeBranch.contains("Modifier.align(Alignment.Center).then(controlsGestureModifier)") &&
                !landscapeBranch.contains(".offset {") &&
                !landscapeBranch.contains("navigationBarsPadding()"),
        )
        assertTrue(
            "C 底部层锚定屏幕底部并保留实测高度回写",
            layers.contains("Modifier.align(Alignment.BottomCenter)") &&
                layers.contains("bottomControlsHeight.heightPx = size.height") &&
                layers.contains("subtitleSafeArea.updateControlsHeight(size.height)"),
        )
        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "竖屏不渲染画面层中心控制组，而是把传输组并入底部层",
            layout.contains("if (isLandscape || foldPosture.isTabletop)") &&
                layout.contains("portraitTransport = if (!isLandscape) videoTransportControls else null"),
        )
        val controls = source("ui/player/PlayerControls.kt")
        val bottomChrome = source("ui/player/PlayerBottomChrome.kt")
        assertTrue(
            "竖屏传输组靠边可翻转常量控制",
            bottomChrome.contains("PLAYER_PORTRAIT_TRANSPORT_EDGE") &&
                controls.contains("portraitTransport") &&
                layout.contains("PLAYER_CHROME_TRANSPORT_TAG"),
        )
        assertEquals(PlayerChromeEdge.Start, PLAYER_PORTRAIT_TRANSPORT_EDGE)
        assertEquals(PlayerChromeEdge.End, PLAYER_PORTRAIT_TOOL_EDGE)
    }

    @Test
    fun bottomLayerSeekBarIsSymmetricAcrossCutoutAndToolsRightAlignedEqualSpacing() {
        val controls = source("ui/player/PlayerControls.kt")
        assertTrue(
            "底部 C 层所有水平内缩来自三段式对称安全区",
            controls.contains("rememberPlayerChromeInsets(") &&
                controls.contains("val horizontalPadding = insets.horizontal") &&
                !controls.contains("appTopSafeInsets") &&
                !controls.contains("displayCutout.only"),
        )
        val layers = source("ui/player/PlayerScreenControlLayers.kt")
        assertTrue(
            "底部层不再使用单侧自定义 playerBottomChromeInsets",
            !layers.contains("playerBottomChromeInsets") &&
                layers.contains("padding(bottom = insets.bottom)"),
        )
        val bottomChrome = source("ui/player/PlayerBottomChrome.kt")
        assertUtilityToolRowLayout(bottomChrome)
        val utilityButtons = controls.substringAfter("val utilityButtons")
            .substringBefore("val windowSize")
        assertUtilityToolOrder(controls, utilityButtons)
        assertUtilityRowNoScrollAndScale(bottomChrome)
        assertBottomGestureShield(controls)
    }

    private fun assertUtilityToolRowLayout(bottomChrome: String) {
        val row = bottomChrome.substringAfter("internal fun PlayerUtilityButtonRow(")
        assertTrue(
            "C3 工具行固定等宽槽位、右对齐、统一 4dp 簇间距且不再居中",
            row.contains("Constraints.fixed(slotPx, slotPx)") &&
                row.contains("spacing: Dp = Spacing.s4") &&
                row.contains("val slotPx = PLAYER_TOOL_SLOT_WIDTH.roundToPx()") &&
                row.contains("var x = (maxWidth - contentWidth).coerceAtLeast(0)") &&
                !row.contains("(maxWidth - contentWidth) / 2f"),
        )
    }

    private fun assertUtilityToolOrder(controls: String, utilityButtons: String) {
        val order = listOf(
            "AppIcons.PlaylistPlay",
            "PlayerSpeedUtilityButton(",
            "AppIcons.Timer",
            "PlayerVolumeUtilityButton(",
            "PlayerLockEntryButton(",
        ).map { token ->
            utilityButtons.indexOf(token).also { index ->
                assertTrue("工具行缺少 $token", index >= 0)
            }
        }
        assertTrue("工具行必须按 队列→倍速→定时→音量→锁定 排序：$order", order == order.sorted())
        assertTrue("锁定为最外侧按钮", order.last() == utilityButtons.indexOf("PlayerLockEntryButton("))
        assertFalse("底栏不再保留字幕/音轨图标", utilityButtons.contains("AppIcons.Subtitles"))
        assertFalse("音量不得再放进需左滑才可见的横向滚动区", controls.contains("scrollableUtilityButtons"))
    }

    private fun assertUtilityRowNoScrollAndScale(bottomChrome: String) {
        assertFalse(
            "底栏工具行取消横向滚动区且绝不换行",
            bottomChrome.contains("horizontalScroll(") || bottomChrome.contains("FlowRow("),
        )
        assertTrue(
            "底栏工具行放不下时仍等比缩小不换行",
            bottomChrome.contains("Layout(") &&
                bottomChrome.contains("scaleX = scale") &&
                bottomChrome.contains("scaleY = scale"),
        )
    }

    private fun assertBottomGestureShield(controls: String) {
        assertTrue(
            "底栏根节点挂手势屏障消费指针事件且不阻挡进度条上方空白单击收起",
            controls.contains("playerBottomControlsGestureShield()") &&
                controls.contains("PointerEventPass.Main") &&
                controls.contains("change.consume()"),
        )
    }

    @Test
    fun titleTypographyMatchesPersistentThirteenAndExpandedSeventeenWithSingleCurve() {
        val persistent = resolvePlayerTitleTypography(controlsVisible = false)
        val expanded = resolvePlayerTitleTypography(controlsVisible = true)
        assertEquals(13.sp, persistent.titleStyle.fontSize)
        assertEquals(11.sp, persistent.pathStyle.fontSize)
        assertEquals(17.sp, expanded.titleStyle.fontSize)
        assertEquals(13.sp, expanded.pathStyle.fontSize)
        assertEquals(1f, expanded.titleAlpha, 0.0001f)
        assertEquals(0.72f, persistent.titleAlpha, 0.0001f)
        assertEquals(0.55f, persistent.pathAlpha, 0.0001f)
        assertEquals(MediaOverlayTokens.overlayText.alpha, expanded.pathAlpha, 0.0001f)
        val start = resolveAnimatedPlayerTitleTypography(0f)
        val middle = resolveAnimatedPlayerTitleTypography(0.5f)
        val end = resolveAnimatedPlayerTitleTypography(1f)
        assertEquals(persistent.titleStyle.fontSize, start.titleStyle.fontSize)
        assertEquals(expanded.titleStyle.fontSize, end.titleStyle.fontSize)
        assertEquals(persistent.pathStyle.fontSize, start.pathStyle.fontSize)
        assertEquals(expanded.pathStyle.fontSize, end.pathStyle.fontSize)
        assertEquals(persistent.titleAlpha, start.titleAlpha, 0.0001f)
        assertEquals(expanded.titleAlpha, end.titleAlpha, 0.0001f)
        assertEquals(persistent.pathAlpha, start.pathAlpha, 0.0001f)
        assertEquals(expanded.pathAlpha, end.pathAlpha, 0.0001f)
        assertTrue(middle.titleStyle.fontSize.value in 13f..17f)
        assertTrue(middle.titleStyle.fontSize.value > 13f && middle.titleStyle.fontSize.value < 17f)
        assertTrue(middle.pathStyle.fontSize.value in 11f..13f)
        assertTrue(middle.titleAlpha > PERSISTENT_TITLE_ALPHA && middle.titleAlpha < 1f)
        assertTrue(middle.pathAlpha > PERSISTENT_PATH_ALPHA && middle.pathAlpha < MediaOverlayTokens.overlayText.alpha)
        val overlays = source("ui/player/PlayerOverlays.kt")
        val transition = overlays.substringAfter("val titleExpansionFraction by animateFloatAsState(")
            .substringBefore("val transitionState")
        assertTrue(
            "收起与呼出共用 Motion.medium 同一曲线驱动标题位移、缩放与透明度",
            transition.contains("animationSpec = Motion.medium") &&
                transition.contains("val actionsAlpha = titleExpansionFraction") &&
                transition.contains("val scrimAlpha = if (isVideo) titleExpansionFraction else 0f") &&
                overlays.contains("PlayerTopBarTransitionState(") &&
                source("ui/player/PlayerTopBarControls.kt").contains("LocalPlayerTopBarTransition.current"),
        )
    }

    @Test
    fun chromeScrimsAreLinearGradientsWithinHeightRange() {
        val bottomStops = MediaOverlayTokens.BottomBarScrimStops
        assertTrue("底栏遮罩必须包含透明端点", bottomStops.any { it.second == 0f })
        assertTrue(
            "底栏遮罩 alpha 不得超过 scrim（60% 黑）且必须达到 60% 黑边缘",
            bottomStops.all { it.second <= MediaOverlayTokens.scrim.alpha + 0.002f } &&
                bottomStops.any { kotlin.math.abs(it.second - MediaOverlayTokens.scrim.alpha) < 0.002f },
        )
        val topStops = MediaOverlayTokens.TopBarScrimStops
        assertTrue("顶栏遮罩必须包含透明端点", topStops.any { it.second == 0f })
        assertTrue(
            "顶栏遮罩贴顶必须达到 scrimStrong（78% 黑）并单调回落到 0",
            topStops.first().second == MediaOverlayTokens.scrimStrong.alpha &&
                topStops.last().second == 0f &&
                topStops.zipWithNext().all { (upper, lower) -> upper.second >= lower.second },
        )
        assertTrue("底部遮罩高度必须在 96–120dp", AppPlayerLayout.chromeScrimHeight.value in 96f..120f)
        assertTrue("顶部遮罩高度必须在 132–144dp", AppPlayerLayout.topBarScrimHeight.value in 132f..144f)
        val surface = source("ui/player/PlayerVideoSurfaceLayer.kt")
        assertFalse(
            "视频表面不得叠加整屏压暗遮罩",
            surface.contains("VideoControlsScrim") || surface.contains("MediaOverlayTokens.scrimSoft"),
        )
        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertFalse("播放页不得再挂整屏压暗遮罩", layout.contains("MediaOverlayTokens.scrimSoft"))
        val persistent = source("ui/player/PlayerPersistentChrome.kt")
        assertFalse(
            "常驻标题不得带整宽阴影",
            persistent.contains("overlayScrimBrush") || persistent.contains("ScrimStops"),
        )
        val topBar = source("ui/player/PlayerTopBarControls.kt")
        val chromeLayout = source("ui/player/PlayerChromeLayout.kt")
        val layers = source("ui/player/PlayerScreenControlLayers.kt")
        assertTrue(
            "呼出态顶部 132–144dp、底部 96–120dp 线性渐变遮罩并随分数淡入淡出",
            topBar.contains("TopBarScrimLayer(") &&
                topBar.contains(".height(metrics.scrimHeight)") &&
                chromeLayout.contains("overlayScrimBrush(MediaOverlayTokens.TopBarScrimStops)") &&
                chromeLayout.contains("graphicsLayer { alpha = scrimAlpha.coerceIn(0f, 1f) }") &&
                layers.contains(".height(AppPlayerLayout.chromeScrimHeight)") &&
                layers.contains("overlayScrimBrush(MediaOverlayTokens.BottomBarScrimStops)") &&
                layers.contains("graphicsLayer { alpha = expansion.value.coerceIn(0f, 1f) }"),
        )
    }

    @Test
    fun persistentSeekBarEndsStayInsideScreenCornerSafeAreaInBothOrientations() {
        val layers = source("ui/player/PlayerScreenControlLayers.kt")
        assertTrue(
            "底部控制层按三段式安全区贴底并保留 96–120dp 底部渐变遮罩",
            layers.contains("rememberPlayerChromeInsets(") &&
                layers.contains("BottomBarScrimStops") &&
                !layers.contains("SeekBarCornerTreatment.ScreenCornerClip"),
        )
        listOf(PlayerChromeOrientation.Portrait, PlayerChromeOrientation.Landscape).forEach { orientation ->
            assertTrue("${orientation.name} 必须共用底部控制层装配", playerChromeMetrics(orientation).horizontalPadding.value > 0f)
        }
        val corner = source("ui/player/PlayerSeekBarCornerTreatment.kt")
        assertTrue(
            "常驻细条始终内缩到屏幕圆角安全区并绘制圆头收尾，不再使用屏幕边缘裁切形状",
            corner.contains("resolveSeekBarCornerTreatment(") &&
                corner.contains("resolveSeekBarCollapsedEndInset(") &&
                corner.contains("resolveSeekBarEndpointMarkerAlpha(") &&
                corner.contains("rememberScreenBottomCornerRadiusDp()") &&
                !corner.contains("BottomCornerClipShape") &&
                !corner.contains("shape = clipShape"),
        )
        val styled = resolveSeekBarCornerTreatment(36.dp)
        assertEquals(40.dp, styled.collapsedEndInset)
        assertEquals(40.dp, resolveSeekBarCollapsedEndInset(styled, expansionFraction = 0f))
        assertEquals(0.dp, resolveSeekBarCollapsedEndInset(styled, expansionFraction = 1f))
        val floatDensityBarWidthDp = 400f
        assertTrue(
            "400dp 竖屏下两端内缩后轨道仍有可见长度",
            floatDensityBarWidthDp - 2 * styled.collapsedEndInset.value > 0f,
        )
        val landscapeWidthDp = 800f
        assertTrue(
            "800dp 横屏下两端内缩后轨道仍有可见长度",
            landscapeWidthDp - 2 * styled.collapsedEndInset.value > 0f,
        )
        val fallback = resolveSeekBarCornerTreatment(null)
        assertEquals(16.dp, fallback.collapsedEndInset)
        assertEquals(16.dp, resolveSeekBarCollapsedEndInset(fallback, expansionFraction = 0f))
        assertEquals(1f, resolveSeekBarEndpointMarkerAlpha(expansionFraction = 0f), 0f)
        val chrome = source("ui/player/PlayerBottomChrome.kt")
        assertTrue(
            "唯一进度条继续接线圆角安全区内缩与端点样式",
            chrome.contains("seekBarScreenCornerClip") == false &&
                chrome.contains("LocalSeekBarCollapsedEndStyle provides collapsedEndStyle"),
        )
    }

    @Test
    fun lockIconUsesOpticalCorrectionAndIconsUseTwentyFourDpGrid() {
        assertEquals(AppIconSize.s18, PLAYER_UTILITY_ICON_SIZE)
        assertEquals(AppIconSize.s16, PLAYER_LOCK_ICON_SIZE)
        assertTrue("锁定图标光学修正必须小于常规工具图标", PLAYER_LOCK_ICON_SIZE < PLAYER_UTILITY_ICON_SIZE)
        val controls = source("ui/player/PlayerControls.kt")
        assertTrue(
            "底栏纯图标与带文字工具按钮统一引用 PLAYER_UTILITY_ICON_SIZE",
            controls.contains("modifier = Modifier.size(PLAYER_UTILITY_ICON_SIZE),") &&
                Regex("""PLAYER_UTILITY_ICON_SIZE""").findAll(controls).count() >= 2,
        )
        val lock = source("ui/player/PlayerLockOverlay.kt")
        val entry = lock.substringAfter("internal fun PlayerLockEntryButton")
            .substringBefore("internal fun BoxScope.PlayerLockOverlay")
        assertTrue(
            "锁定入口经 PLAYER_LOCK_ICON_SIZE 光学修正",
            entry.contains("Modifier.size(PLAYER_LOCK_ICON_SIZE)") &&
                !entry.contains("PLAYER_UTILITY_ICON_SIZE"),
        )
        val topBar = source("ui/player/PlayerTopBarControls.kt")
        val actionButtons = topBar.substringAfter("private fun TopBarActionButtons(")
        assertTrue(
            "顶栏 A1 操作图标全部 24dp 光学网格（1.5dp 线宽 AppIcons）",
            Regex("""AppIconSize\.s24""").findAll(actionButtons).count() >= 3,
        )
        val center = source("ui/player/PlayerCenterControls.kt")
        assertTrue(
            "传输组次级图标 24dp 网格且主播放键 32dp 为唯一放大图标",
            center.contains("AppIconSize.s24") &&
                center.contains("AppIconSize.s32") &&
                !center.contains("AppIconSize.s20"),
        )
        assertEquals(AppComponentTokens.TouchTarget.value >= 48f, true)
        val portrait = playerChromeMetrics(PlayerChromeOrientation.Portrait)
        val landscape = playerChromeMetrics(PlayerChromeOrientation.Landscape)
        assertEquals(portrait.horizontalPadding, landscape.horizontalPadding)
    }

    @Test
    fun activeTintsUseDesignPaletteAccentAndInactiveUseNeutralOverlayTokens() {
        val controls = source("ui/player/PlayerControls.kt")
        assertTrue(
            "激活态使用 appDesignPalette.accent（倍速 ≠ 1.0、定时已设、锁定已开）",
            controls.contains("val accentToken = appDesignPalette.accent") &&
                controls.contains("activeTint = appDesignPalette.accent") &&
                controls.contains("overlayAccent = accentToken") &&
                controls.contains("tint = if (controlsLocked) accentToken else MediaOverlayTokens.overlayText"),
        )
        assertTrue(
            "非激活态使用中性 overlayText / OverlayTextPrimary",
            controls.contains("val iconTint = if (darkOverlay) MediaOverlayTokens.overlayText else appColors.textSecondary") &&
                controls.contains("normalTint = if (darkOverlay) MediaOverlayTokens.overlayText else appColors.textSecondary"),
        )
        assertFalse("不得硬编码颜色值", controls.contains("Color(0x") || controls.contains("Color.White"))
        val layers = source("ui/player/PlayerScreenControlLayers.kt")
        assertTrue(
            "播放底部层同时写入 controlsLocked 激活态",
            layers.contains("controlsLocked = ui.isControlsLocked"),
        )
    }
}
