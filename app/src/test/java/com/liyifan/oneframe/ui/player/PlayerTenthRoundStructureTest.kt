/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取主源码 ui/player、ui/navigation、MainActivity.kt 与 PipModeState；依赖同包 PipModeState 抑制标记可观察状态
[OUTPUT]: 导出 PlayerTenthRoundStructureTest（竖屏音频中心控制组居中与安全边距、横屏中心控制组水平安全边距与过扫描内边距、焦点成功判定基于 FocusState.hasFocus 且禁止 requestFocus().isSuccess/isFailure、外部动作与权限请求统一应用内主动启动守卫并叠加 NO_USER_ACTION 与 PiP 参数随抑制标记刷新、HUD/音量倍速状态下沉子组合、CurrentAppRoute 路由状态同步，以及第九轮关键修复未回归）
[POS]: test/ui/player 的第十轮复验结构门禁。锁定焦点判定、外部启动抑制、重组域下沉与全局更新横幅路由状态的结构接线，并防止第九轮已修问题回退。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.navigation.CurrentAppRoute
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlayerTenthRoundStructureTest {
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
    fun portraitAudioCenterControlsAreCenteredWithSafeHorizontalMargin() {
        val audio = source("ui/player/PlayerAudioLayout.kt")
        val landscape = audio.substringAfter("if (isLandscape) {")
            .substringBefore("PortraitAudioLayout(")
        assertTrue(
            "横屏音频中心控制组容器必须保留 contentHorizontal + TV 过扫描水平内边距",
            landscape.contains("Box(") &&
                landscape.contains("contentAlignment = Alignment.Center") &&
                landscape.contains(
                    ".padding(horizontal = AppPlayerLayout.contentHorizontal + tvOverscanHorizontal)",
                ),
        )
        val portrait = audio
            .substringAfter("private fun PortraitAudioLayout")
        val portraitHeader = portrait.substringBefore("BoxWithConstraints(")
        assertTrue(
            "竖屏音频根 Column 必须水平居中子项",
            portraitHeader.contains("horizontalAlignment = Alignment.CenterHorizontally"),
        )
        val controlsSection = portrait
            .substringAfter("if (controlsShown) {")
            .substringBefore("bottomControls()")
        assertTrue(
            "竖屏中心控制组必须包在 fillMaxWidth 且 contentAlignment = Center 的 Box 中",
            controlsSection.contains("Box(") &&
                controlsSection.contains(".fillMaxWidth()") &&
                controlsSection.contains("contentAlignment = Alignment.Center"),
        )
        assertTrue(
            "竖屏中心控制组必须保留窄屏水平安全边距并叠加 TV 过扫描",
            controlsSection.contains(
                ".padding(horizontal = AppPlayerLayout.contentHorizontal + tvOverscanHorizontal)",
            ),
        )
        assertTrue(
            "centerControls 必须位于居中 Box 内、bottomControls 之前",
            controlsSection.indexOf("centerControls()") > controlsSection.indexOf("Box(") &&
                controlsSection.indexOf("centerControls()") > controlsSection.indexOf("contentAlignment = Alignment.Center"),
        )
    }

    @Test
    fun focusSuccessUsesActualFocusStateAndForbidsRequestFocusResultChecks() {
        val requestFocusResultPattern = Regex(
            """runCatching\s*\{[^{}]*requestFocus\(\)[^{}]*\}\s*\.is(?:Success|Failure)""",
        )
        val legacyPattern = Regex("""requestFocus\(\)\s*\}\s*\.is(?:Success|Failure)""")
        val violations = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .filter {
                KotlinSourceScanner.relativePath(it, mainJavaDir).startsWith("ui/player/")
            }
            .flatMap { file ->
                val path = KotlinSourceScanner.relativePath(file, mainJavaDir)
                val content = KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
                val matches = requestFocusResultPattern.findAll(content) +
                    legacyPattern.findAll(content)
                matches.map { match ->
                    "$path:${KotlinSourceScanner.lineOf(file.readText(Charsets.UTF_8), match.range.first)}"
                }.toList()
            }
        assertTrue(
            "ui/player 禁止以 requestFocus().isSuccess/isFailure 判断聚焦成功：\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )

        val stateViews = source("ui/player/PlayerStateViews.kt")
        assertTrue(
            "焦点目标必须经 onFocusChanged 记录实际 FocusState.hasFocus",
            stateViews.contains("internal class FocusRequestTarget") &&
                stateViews.contains("onFocusChanged { state -> hasFocus = state.hasFocus }") &&
                stateViews.contains("focusRequester(requester)"),
        )
        assertTrue(
            "requestFocusWithRetry 必须以实际焦点状态判定、重试并记录 AppLog",
            stateViews.contains("var focused = isFocused()") &&
                stateViews.contains("delay(InteractionTiming.FocusRetryDelayMs)") &&
                stateViews.contains("AppLog.w(tag,"),
        )
        assertTrue(
            "requestFocusWithRetry 失败后必须 moveFocus(Next) 兜底并在兜底失败时 clearFocus",
            stateViews.contains("manager.moveFocus(FocusDirection.Next)") &&
                stateViews.contains("focusManager.clearFocus()"),
        )
        val lockOverlay = source("ui/player/PlayerLockOverlay.kt")
        val lockOverlayRaw = rawSource("ui/player/PlayerLockOverlay.kt")
        assertTrue(
            "锁定浮层必须使用 FocusRequestTarget 与统一焦点重试助手",
            lockOverlay.contains("FocusRequestTarget()") &&
                lockOverlayRaw.contains("requestFocusWithRetry(target, \"PlayerLockOverlay\", focusManager)") &&
                !lockOverlay.contains("runCatching {"),
        )
        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "播放页布局焦点节点必须全部接入 FocusRequestTarget 实际焦点状态",
            layout.contains("FocusRequestTarget()") &&
                layout.contains("requestFocusWithRetry(centerPlayFocusTarget, tag, focusManager)") &&
                layout.contains("isFocused = { rootHasFocus }") &&
                layout.contains("settingsTriggerFocusTarget.modifier()") &&
                layout.contains("speedTriggerFocusTarget.modifier()") &&
                layout.contains("volumeTriggerFocusTarget.modifier()") &&
                layout.contains("timerTriggerFocusTarget.modifier()") &&
                layout.contains("abTriggerFocusTarget.modifier()"),
        )
        assertFalse(
            "布局层不得再用 runCatching.moveFocus 作为唯一成功判定",
            layout.contains("runCatching { focusManager.moveFocus(FocusDirection.Next) }"),
        )
    }

    @Test
    fun externalActionsAndPermissionRequestsUseAppInitiatedGuard() {
        val guard = source("ui/player/AppInitiatedActivityLaunch.kt")
        assertTrue(
            "应用内主动启动守卫必须为 OpenDocument 与 RequestPermission 契约叠加 NO_USER_ACTION",
            guard.contains("FLAG_ACTIVITY_NO_USER_ACTION") &&
                guard.contains("AppInitiatedOpenDocumentContract") &&
                guard.contains("AppInitiatedRequestPermissionContract") &&
                guard.contains("override fun createIntent(context: Context, input: String): Intent"),
        )
        val mediaActions = source("ui/player/PlayerMediaFileActions.kt")
        assertTrue(
            "全部媒体外部动作必须经应用内主动启动抑制并叠加 NO_USER_ACTION",
            mediaActions.contains("markAppInitiatedExternalIntent") &&
                mediaActions.contains("launchAppInitiatedExternalActivity(suppressPause = false)") &&
                !mediaActions.contains("runCatching { shareContext.startActivity") &&
                mediaActions.contains("launchShareText("),
        )
        val mediaCallbacks = source("ui/player/PlayerScreenMediaCallbacks.kt")
        assertTrue(
            "分享时间点必须走统一外部动作工具并覆盖分享文件/链接/外部打开/浏览器打开",
            mediaCallbacks.contains("launchShareText(") &&
                mediaCallbacks.contains("launchShareMediaFile(") &&
                mediaCallbacks.contains("launchOpenMediaExternally(") &&
                mediaCallbacks.contains("launchShareMediaLink(") &&
                mediaCallbacks.contains("launchOpenUriInBrowser("),
        )
        assertFalse(
            "媒体回调不得直接 startActivity 绕过抑制守卫",
            mediaCallbacks.contains("startActivity("),
        )
        val recording = source("ui/player/PlayerScreenRecording.kt")
        assertTrue(
            "录屏录音权限请求与屏幕捕获授权均经应用内主动启动守卫并叠加 NO_USER_ACTION",
            recording.contains("AppInitiatedRequestPermissionContract") &&
                !recording.contains("ActivityResultContracts.RequestPermission()") &&
                recording.contains("markAppInitiatedExternalIntent") &&
                recording.contains("launchAppInitiatedExternalActivity"),
        )
        val notification = source("ui/player/PlayerNotificationPermission.kt")
        assertTrue(
            "通知权限请求与通知设置必须走应用内主动启动守卫",
            notification.contains("AppInitiatedRequestPermissionContract") &&
                !notification.contains("ActivityResultContracts.RequestPermission()") &&
                notification.contains("launchAppInitiatedExternalActivity(suppressPause = false)") &&
                notification.contains("markAppInitiatedExternalIntent") &&
                notification.contains("PipModeState.markAppInitiatedActivityLaunch(pauseSuppression = false)") &&
                notification.contains("PipModeState.clearAppInitiatedActivityLaunch()"),
        )
        val pipState = source("ui/player/PipModeState.kt")
        assertTrue(
            "PiP 抑制标记必须暴露可观察 StateFlow 并随 mark/clear 更新",
            pipState.contains("val appInitiatedActivityLaunchMarked: StateFlow<Boolean>") &&
                pipState.contains("_appInitiatedActivityLaunchMarked.value = true") &&
                pipState.contains("_appInitiatedActivityLaunchMarked.value = false"),
        )
        val mainActivity = source("MainActivity.kt")
        assertTrue(
            "MainActivity 必须在抑制标记变化时刷新 PiP 参数以更新 setAutoEnterEnabled",
            mainActivity.contains("PipModeState.appInitiatedActivityLaunchMarked") &&
                mainActivity.contains("updatePictureInPictureParams()") &&
                mainActivity.contains("setAutoEnterEnabled(autoEnter)"),
        )
        assertTrue(
            "PiP 抑制原子标记与 StateFlow 初值必须一致",
            PipModeState.appInitiatedActivityLaunchMarked.value ==
                PipModeState.isAppInitiatedActivityLaunchMarked(),
        )
        PipModeState.markAppInitiatedActivityLaunch()
        assertTrue(PipModeState.appInitiatedActivityLaunchMarked.value)
        assertTrue(PipModeState.isAppInitiatedActivityLaunchMarked())
        PipModeState.clearAppInitiatedActivityLaunch()
        assertFalse(PipModeState.appInitiatedActivityLaunchMarked.value)
        assertFalse(PipModeState.isAppInitiatedActivityLaunchMarked())
    }

    @Test
    fun hudAndVolumeSpeedReadsAreDeferredToSubcompositions() {
        val screen = source("ui/player/PlayerScreen.kt")
        assertFalse(
            "PlayerScreen 顶层不得直接读取 hudVisible/hudRevision 驱动整页重组",
            screen.contains("ui.hudVisible") || screen.contains("ui.hudRevision"),
        )
        assertTrue(
            "PlayerScreen 必须把 ui 状态交给 HudAutoHideEffect 在自身组合读取",
            screen.contains("HudAutoHideEffect(ui = ui)"),
        )
        val effects = source("ui/player/PlayerScreenEffects.kt")
        val hudEffect = effects
            .substringAfter("fun HudAutoHideEffect(")
            .substringBefore("data class PlaybackSnapshot")
        assertTrue(
            "HudAutoHideEffect 必须接收 ui 并在自身组合读取 hudVisible/hudRevision",
            hudEffect.contains("ui: PlayerScreenState") &&
                hudEffect.contains("val hudVisible = ui.hudVisible") &&
                hudEffect.contains("val revision = ui.hudRevision") &&
                hudEffect.contains("LaunchedEffect(hudVisible, revision)") &&
                hudEffect.contains("delay(InteractionTiming.HudVisibleMs)"),
        )
        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertFalse(
            "布局顶层不得直接读取 volumeLevel 与 speed 数值",
            layout.contains("volumeLevel = ui.volumeLevel") ||
                layout.contains("speed = itemUi.speed,"),
        )
        assertTrue(
            "布局必须向底栏传入延迟读取 lambda",
            layout.contains("speed = { itemUi.speed }") &&
                layout.contains("volumeLevel = { ui.volumeLevel }"),
        )
        val controls = source("ui/player/PlayerControls.kt")
        assertTrue(
            "底栏 Live 版本必须接收 speed/volumeLevel provider lambda",
            controls.contains("PlayerBottomControlsLive(") &&
                Regex("""speed:\s*\(\)\s*->\s*Float""").containsMatchIn(controls) &&
                Regex("""volumeLevel:\s*\(\)\s*->\s*Float""").containsMatchIn(controls),
        )
        assertTrue(
            "音量与倍速必须下沉到独立叶子按钮组件内读取状态",
            controls.contains("private fun PlayerVolumeUtilityButton(") &&
                controls.contains("val level = volumeLevel()") &&
                controls.contains("private fun PlayerSpeedUtilityButton(") &&
                controls.contains("val currentSpeed = speed()"),
        )
        val overlays = source("ui/player/PlayerOverlays.kt")
        val hudControls = source("ui/player/PlayerHudViews.kt")
        assertTrue(
            "HUD 子组合必须继续在自身读取状态并以 hudRevision 为 key 保留 liveRegion 播报",
            overlays.contains("val visible = !isInPip && ui.hudVisible && hud != null") &&
                overlays.contains("key(ui.hudRevision)") &&
                hudControls.contains("liveRegion = LiveRegionMode.Polite"),
        )
    }

    @Test
    fun currentAppRouteIsProvidedAndSyncedByNavHost() {
        val routeState = source("ui/navigation/AppCurrentRoute.kt")
        assertTrue(
            "CurrentAppRoute 必须定义可变路由状态默认 null",
            routeState.contains("object CurrentAppRoute") &&
                routeState.contains("var route: String? by mutableStateOf(null)"),
        )
        val navHost = source("ui/navigation/AppNavHost.kt")
        assertTrue(
            "AppNavHost 必须用 SideEffect 同步当前回退栈路由到 CurrentAppRoute",
            navHost.contains(
                "SideEffect { CurrentAppRoute.route = currentBackStackEntry?.destination?.route }",
            ),
        )
        CurrentAppRoute.route = "search"
        assertTrue(CurrentAppRoute.route == "search")
        CurrentAppRoute.route = null
        assertTrue(CurrentAppRoute.route == null)
    }

    @Test
    fun ninthRoundFixesRemainIntact() {
        val layout = source("ui/player/PlayerScreenLayout.kt")
        val controlLayers = source("ui/player/PlayerScreenControlLayers.kt")
        assertTrue(
            "竖屏传输组并入底部 C 层靠边；横屏 B1 绝对居中；折叠屏下区中心控制组按底栏实测高度偏移",
            layout.contains("bottomControlsHeight.heightPx = size.height") &&
                layout.contains("BottomControlsHeightHolder") &&
                layout.contains("portraitTransport = if (!isLandscape) videoTransportControls else null") &&
                controlLayers.contains(".offset {") &&
                controlLayers.contains("tabletopControlsPlacement(measuredBottomBarHeightDp).bottomPaddingDp") &&
                !layout.contains(".padding(bottom = portraitCenterControlsBottomPadding)"),
        )
        val audioLayout = source("ui/player/PlayerAudioLayout.kt")
        assertTrue(
            "音频竖屏必须继续使用内容预算收缩封面与歌词行数",
            audioLayout.contains("resolvePortraitAudioContentBudget(") &&
                audioLayout.contains("maxLines = contentBudget.lyricsMaxLines"),
        )
        val mainActivity = rawSource("MainActivity.kt")
        assertTrue(
            "PiP 小窗中必须继续隐藏全局更新横幅与更新提示弹窗",
            Regex(
                """if \(!isInPip\) \{\s*UpdateStatusBannerHost\(container\.updateManager\)\s*UpdatePromptHost\(container\.updateManager\)\s*\}""",
            ).containsMatchIn(mainActivity),
        )
        val stateViews = source("ui/player/PlayerStateViews.kt")
        val errorContent = stateViews.substringAfter("fun PlayerErrorContent")
        assertTrue(
            "加载失败页必须继续可滚动并避让安全区与输入法",
            errorContent.contains("verticalScroll(rememberScrollState())") &&
                errorContent.contains("heightIn(min = maxHeight)") &&
                errorContent.contains("windowInsetsPadding(WindowInsets.safeDrawing)") &&
                errorContent.contains("imePadding()"),
        )
        val shortcutNavigator = source("ui/navigation/ShortcutNavigator.kt")
        assertTrue(
            "继续观看快捷方式必须继续复用 navigateToPlayerTarget 与同目标忽略逻辑",
            shortcutNavigator.contains("navigateToPlayerTarget(") &&
                shortcutNavigator.contains("resolveObservedEngineMediaId("),
        )
    }
}
