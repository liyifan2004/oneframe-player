/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；依赖主源码 ui.player 纯规则 portraitCenterControlsBottomPaddingDp、resolvePortraitAudioContentBudget；读取 ui/player 与 MainActivity.kt 源码
[OUTPUT]: 导出 PlayerNinthRoundStructureTest（竖屏中心控制组按底栏实测高度偏移、加载失败页可滚动与安全区/IME 避让、音频竖屏预算约束与固定底栏且内容垂直居中及宽度自适应封面请求/256dp 上限/占位徽章纯规则、重新输入链接保留 AppAlertDialog 与 initialUrl 预填、移除 legacy 外观覆盖与禁用色由 AppTextButton 默认承接、关闭归还触发焦点、PiP 隐藏全局更新 UI、外挂字幕/歌词/录屏/通知入口抑制自动画中画的结构门禁与纯规则断言）
[POS]: test/ui/player 的第九轮复验结构门禁。锁定布局/导航/平台问题的真实接线与纯规则，防止大字号、水印弹窗与 PiP 误触发回归。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlayerNinthRoundStructureTest {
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
    fun portraitCenterControlsFollowMeasuredBottomBarHeightWithMinimumGap() {
        assertEquals(
            148f,
            portraitCenterControlsBottomPaddingDp(
                measuredBottomBarHeightDp = null,
                fallbackDp = 148f,
                minGapDp = 16f,
            ),
            0.0001f,
        )
        assertEquals(
            148f,
            portraitCenterControlsBottomPaddingDp(
                measuredBottomBarHeightDp = 0f,
                fallbackDp = 148f,
                minGapDp = 16f,
            ),
            0.0001f,
        )
        assertEquals(
            148f,
            portraitCenterControlsBottomPaddingDp(
                measuredBottomBarHeightDp = 80f,
                fallbackDp = 148f,
                minGapDp = 16f,
            ),
            0.0001f,
        )
        val tallTimerOrStackedBar = portraitCenterControlsBottomPaddingDp(
            measuredBottomBarHeightDp = 240f,
            fallbackDp = 148f,
            minGapDp = 16f,
        )
        assertEquals(256f, tallTimerOrStackedBar, 0.0001f)
        assertTrue(
            "竖屏中心控制组底部偏移必须大于底栏实测高度并保留最小间距",
            tallTimerOrStackedBar >= 240f + 16f,
        )
        val layout = source("ui/player/PlayerScreenLayout.kt")
        val controlLayers = source("ui/player/PlayerScreenControlLayers.kt")
        assertTrue(
            "底栏测量回调必须把实测高度写入非快照持有器供折叠屏下区中心控制组读取",
            layout.contains("bottomControlsHeight.heightPx = size.height") &&
                layout.contains("BottomControlsHeightHolder") &&
                !layout.contains("var bottomControlsHeightPx by remember"),
        )
        assertTrue(
            "折叠屏下区中心控制组使用底栏实测驱动偏移；横屏 B1 绝对居中不依赖底栏高度",
            controlLayers.contains(".offset {") &&
                controlLayers.contains("tabletopControlsPlacement(measuredBottomBarHeightDp).bottomPaddingDp") &&
                controlLayers.contains("Modifier.align(Alignment.Center).then(controlsGestureModifier)") &&
                !layout.contains(".padding(bottom = AppPlayerLayout.bottomReserved)"),
        )
    }

    @Test
    fun playerErrorContentScrollsWithSafeAreaAndImePadding() {
        val stateViews = source("ui/player/PlayerStateViews.kt")
        val errorContent = stateViews.substringAfter("fun PlayerErrorContent")
        assertTrue(
            "加载失败页外层必须使用 BoxWithConstraints 承载可滚动内容",
            errorContent.contains("BoxWithConstraints("),
        )
        assertTrue(
            "加载失败页内容必须可垂直滚动且用 heightIn(min = maxHeight) 保持居中",
            errorContent.contains("verticalScroll(rememberScrollState())") &&
                errorContent.contains("heightIn(min = maxHeight)"),
        )
        assertTrue(
            "加载失败页必须保留 safeDrawing 安全区并叠加 imePadding",
            errorContent.contains("windowInsetsPadding(WindowInsets.safeDrawing)") &&
                errorContent.contains("imePadding()"),
        )
        assertTrue("加载失败页继续复用 EmptyState", errorContent.contains("EmptyState("))
    }

    @Test
    fun portraitAudioLayoutConstrainsCoverAndLyricsAboveFixedControls() {
        val noLyrics = resolvePortraitAudioContentBudget(
            artworkSizeDp = 196,
            fontScale = 1f,
            availableHeightDp = 500f,
            hasLyrics = false,
        )
        assertEquals(196, noLyrics.artworkSizeDp)
        assertEquals(0, noLyrics.lyricsMaxLines)

        val smallScreenWithLyrics = resolvePortraitAudioContentBudget(
            artworkSizeDp = 196,
            fontScale = 1f,
            availableHeightDp = 400f,
            hasLyrics = true,
        )
        assertEquals(196, smallScreenWithLyrics.artworkSizeDp)
        assertEquals(1, smallScreenWithLyrics.lyricsMaxLines)

        val tighterScreenWithLyrics = resolvePortraitAudioContentBudget(
            artworkSizeDp = 196,
            fontScale = 1f,
            availableHeightDp = 300f,
            hasLyrics = true,
        )
        assertEquals(1, tighterScreenWithLyrics.lyricsMaxLines)
        assertTrue(
            "小屏时封面必须按剩余高度收缩且不低于最小尺寸",
            tighterScreenWithLyrics.artworkSizeDp in 72..195,
        )

        val tallScreenWithLyrics = resolvePortraitAudioContentBudget(
            artworkSizeDp = 196,
            fontScale = 1f,
            availableHeightDp = 800f,
            hasLyrics = true,
        )
        assertEquals(196, tallScreenWithLyrics.artworkSizeDp)
        assertEquals(2, tallScreenWithLyrics.lyricsMaxLines)

        val invalidHeight = resolvePortraitAudioContentBudget(
            artworkSizeDp = 196,
            fontScale = 1f,
            availableHeightDp = 0f,
            hasLyrics = true,
        )
        assertEquals(196, invalidHeight.artworkSizeDp)
        assertEquals(2, invalidHeight.lyricsMaxLines)

        val layout = source("ui/player/PlayerAudioLayout.kt")
        val portrait = layout.substringAfter("private fun PortraitAudioLayout")
        assertTrue(
            "音频竖屏内容区必须使用 BoxWithConstraints 与内容预算",
            portrait.contains("BoxWithConstraints(") &&
                portrait.contains("resolvePortraitAudioContentBudget("),
        )
        assertTrue(
            "音频竖屏歌词必须接收预算行数限制",
            portrait.contains("maxLines = contentBudget.lyricsMaxLines"),
        )
        assertTrue(
            "音频竖屏中心控制组与底部控制栏必须固定在加权内容区之外",
            portrait.indexOf("centerControls()") > portrait.indexOf("BoxWithConstraints(") &&
                portrait.indexOf("bottomControls()") > portrait.indexOf("BoxWithConstraints("),
        )
        assertTrue(
            "音频竖屏内容列在加权区内垂直居中使上下留白均衡",
            portrait.contains("verticalArrangement = Arrangement.Center") &&
                !portrait.contains("verticalArrangement = Arrangement.Bottom"),
        )
        val lyrics = source("ui/player/PlayerLyrics.kt")
        assertTrue(
            "AudioLyricsView 必须支持可选的 maxLines 参数",
            lyrics.contains("maxLines: Int = Int.MAX_VALUE") &&
                lyrics.contains("maxLines = maxLines"),
        )
    }

    @Test
    fun portraitAudioArtworkRequestsWidthBoundSizeAndUsesTonalPlaceholder() {
        assertEquals(196, portraitArtworkRequestDp(0f, 24f, 196))
        assertEquals(256, portraitArtworkRequestDp(411f, 24f, 196))
        assertEquals(256, portraitArtworkRequestDp(360f, 24f, 196))
        assertEquals(252, portraitArtworkRequestDp(300f, 24f, 196))
        assertEquals(152, portraitArtworkRequestDp(200f, 24f, 196))
        assertEquals(48, portraitArtworkMedallionSizeDp(72))
        assertEquals(67, portraitArtworkMedallionSizeDp(160))
        assertEquals(134, portraitArtworkMedallionSizeDp(320))
        assertEquals(144, portraitArtworkMedallionSizeDp(400))

        val portrait = source("ui/player/PlayerAudioLayout.kt")
        assertTrue(
            "竖屏音频必须先把宽度约束后的封面请求交内容预算收缩",
            portrait.contains("portraitArtworkRequestDp(") &&
                portrait.contains("resolvePortraitAudioContentBudget(") &&
                portrait.contains("baseArtworkSizeDp = artworkSizeDp"),
        )
        assertTrue(
            "无封面时必须使用中性占位与居中弱化徽章图标",
            portrait.contains("LocalThumbnailStore") &&
                portrait.contains("AudioArtworkPlaceholder(") &&
                portrait.contains("background(appColors.surfaceElevated)") &&
                portrait.contains("background(appDesignPalette.borderHairline)") &&
                portrait.contains("AppIcons.MusicNote") &&
                portrait.contains("portraitArtworkMedallionSizeDp("),
        )
    }

    @Test
    fun reenterExternalUrlDialogPrefillsCurrentUrlAndDisablesConfirmTone() {
        val route = source("ui/player/PlayerRoute.kt")
        assertTrue(
            "播放页网络错误路径必须把当前媒体链接传入重新输入链接弹窗",
            route.contains("initialUrl = state.item?.uri.orEmpty()"),
        )
        assertTrue(
            "重新输入链接弹窗必须支持可选 initialUrl 并以 rememberSaveable 保存输入",
            route.contains("initialUrl: String = ") &&
                route.contains("rememberSaveable { mutableStateOf(initialUrl) }"),
        )
        assertTrue(
            "确认按钮按 canConfirm 启用且禁用态由 AppTextButton 默认 colors 承接（启用 accent、禁用 textTertiary）",
            route.contains("enabled = canConfirm,") &&
                route.contains("R.string.player_error_reenter_url_confirm") &&
                !route.contains("color = appColors.accent,") &&
                !route.contains("fontWeight ="),
        )
        val textButton = source("ui/components/AppTextButton.kt")
        assertTrue(
            "AppTextButton 默认启用 accent、禁用 textTertiary 承接确认按钮配色",
            textButton.contains("contentColor = appDesignPalette.accent") &&
                textButton.contains("disabledContentColor = appDesignPalette.textTertiary"),
        )
        val dialog = route.substringAfter("private fun ReenterExternalUrlDialog")
        assertTrue(
            "输入表单保留 AppAlertDialog 并移除 legacy 外观覆盖与内联字重",
            dialog.contains("AppAlertDialog(") &&
                dialog.contains("initialFocus = AlertDialogInitialFocus.NONE") &&
                !dialog.contains("MaterialTheme.shapes.extraLarge") &&
                !dialog.contains("appColors.surfaceElevated") &&
                !dialog.contains("titleContentColor") &&
                !dialog.contains("textContentColor") &&
                !dialog.contains("MaterialTheme.typography") &&
                !dialog.contains("appColors.") &&
                !route.contains("FontWeight"),
        )
    }

    @Test
    fun globalUpdateHostsAreHiddenWhileInPip() {
        val mainActivity = source("MainActivity.kt")
        assertTrue(
            "MainActivity 必须收集 PipModeState.isInPip",
            mainActivity.contains("val isInPip by PipModeState.isInPip.collectAsStateWithLifecycle()"),
        )
        assertTrue(
            "PiP 小窗中不得渲染全局更新横幅与更新提示弹窗",
            Regex(
                """if \(!isInPip\) \{\s*UpdateStatusBannerHost\(container\.updateManager\)\s*UpdatePromptHost\(container\.updateManager\)\s*\}""",
            ).containsMatchIn(mainActivity),
        )
    }

    @Test
    fun appInitiatedExternalActivityLaunchSuppressesAutoPip() {
        val mainActivity = source("MainActivity.kt")
        val resumeBlock = mainActivity.substringAfter("override fun onResume()")
        assertTrue(
            "MainActivity.onResume 必须清除应用内主动启动抑制标记",
            resumeBlock.substringBefore("private fun").contains("PipModeState.clearAppInitiatedActivityLaunch()"),
        )
        val maybeEnterBlock = mainActivity
            .substringAfter("private fun maybeEnterAutoPip()")
            .substringBefore("private fun observedPlaybackPlayerForPip")
        assertTrue(
            "maybeEnterAutoPip 遇抑制标记必须直接跳过",
            maybeEnterBlock.contains("PipModeState.isAppInitiatedActivityLaunchMarked()") &&
                maybeEnterBlock.contains("appInitiatedExternalLaunch = PipModeState.isAppInitiatedActivityLaunchMarked()"),
        )
        val guard = source("ui/player/AppInitiatedActivityLaunch.kt")
        assertTrue(
            "外部 Activity 启动助手必须叠加 FLAG_ACTIVITY_NO_USER_ACTION 并维护抑制标记",
            guard.contains("FLAG_ACTIVITY_NO_USER_ACTION") &&
                guard.contains("AppInitiatedOpenDocumentContract") &&
                guard.contains("PipModeState.markAppInitiatedActivityLaunch()") &&
                guard.contains("PipModeState.clearAppInitiatedActivityLaunch()"),
        )
        val subtitle = source("ui/player/PlayerExternalSubtitle.kt")
        assertTrue(
            "外挂字幕 OpenDocument 入口必须经应用内主动启动守卫",
            subtitle.contains("AppInitiatedOpenDocumentContract") &&
                subtitle.contains("launchAppInitiatedExternalActivity"),
        )
        val lyrics = source("ui/player/PlayerLyrics.kt")
        assertTrue(
            "外挂歌词 OpenDocument 入口必须经应用内主动启动守卫",
            lyrics.contains("AppInitiatedOpenDocumentContract") &&
                lyrics.contains("launchAppInitiatedExternalActivity"),
        )
        val recording = source("ui/player/PlayerScreenRecording.kt")
        assertTrue(
            "录屏屏幕捕获授权入口必须标记抑制并叠加 NO_USER_ACTION，录音权限请求经应用内主动启动守卫",
            recording.contains("markAppInitiatedExternalIntent") &&
                recording.contains("launchAppInitiatedExternalActivity") &&
                recording.contains("AppInitiatedRequestPermissionContract"),
        )
        val notification = source("ui/player/PlayerNotificationPermission.kt")
        assertTrue(
            "通知权限与通知设置入口必须标记抑制并叠加 NO_USER_ACTION，设置跳转不抑制后台暂停",
            notification.contains("launchAppInitiatedExternalActivity(suppressPause = false)") &&
                notification.contains("markAppInitiatedExternalIntent(") &&
                notification.contains("PipModeState.markAppInitiatedActivityLaunch(pauseSuppression = false)") &&
                notification.contains("PipModeState.clearAppInitiatedActivityLaunch()"),
        )
    }

    @Test
    fun reenterUrlDialogReturnsFocusToActualTriggerThroughAlertDialog() {
        val route = source("ui/player/PlayerRoute.kt")
        assertTrue(
            "PlayerRoute 必须为错误页与错误遮罩各自持有稳定触发 FocusRequester 并记录本次触发来源",
            route.contains("val errorPageReenterFocusRequester = remember { FocusRequester() }") &&
                route.contains("val overlayReenterFocusRequester = remember { FocusRequester() }") &&
                route.contains("var reenterDialogReturnFocusRequester by remember") &&
                route.contains("reenterDialogReturnFocusRequester = errorPageReenterFocusRequester") &&
                route.contains("reenterDialogReturnFocusRequester = overlayReenterFocusRequester"),
        )
        assertTrue(
            "ReenterExternalUrlDialog 必须接收 returnFocusRequester 并透传 AppAlertDialog 关闭归还焦点",
            route.contains("returnFocusRequester: FocusRequester? = null") &&
                route.contains("returnFocusRequester = reenterDialogReturnFocusRequester") &&
                route.contains("returnFocusRequester = returnFocusRequester"),
        )
        assertTrue(
            "播放页错误遮罩触发焦点请求器必须经组合局部提供给 PlayerScreenLayout",
            route.contains("LocalReenterExternalUrlTriggerFocusRequester") &&
                route.contains("LocalReenterExternalUrlTriggerFocusRequester provides overlayReenterFocusRequester") &&
                route.contains("reenterUrlFocusRequester = errorPageReenterFocusRequester"),
        )
        val stateViews = source("ui/player/PlayerStateViews.kt")
        assertTrue(
            "ErrorOverlay 修改链接按钮必须挂载 reenterUrlActionFocusRequester",
            stateViews.contains("reenterUrlActionFocusRequester: FocusRequester? = null") &&
                stateViews.contains("Modifier.focusRequester(reenterUrlActionFocusRequester)"),
        )
        assertTrue(
            "PlayerErrorContent 重新输入链接主按钮必须复用 reenterUrlFocusRequester 作为主按钮请求器",
            stateViews.contains("reenterUrlFocusRequester: FocusRequester? = null") &&
                stateViews.contains("FocusRequestTarget(reenterUrlFocusRequester ?: FocusRequester())"),
        )
        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "PlayerScreenLayout 必须读取触发请求器并透传给 ErrorOverlay",
            layout.contains("LocalReenterExternalUrlTriggerFocusRequester.current") &&
                layout.contains("reenterUrlActionFocusRequester = reenterExternalUrlFocusRequester"),
        )
    }
}
