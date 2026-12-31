/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；依赖主源码 ui.player.PlaybackServiceSyncGate；读取主源码 ui/player（PlayerScreenLayout、PlayerOverlays、PlayerTopBarControls、PlayerRoute、PlayerGestureHud、PlayerSpeedGuideOverlay、PlayerScreenEffects、PlayerStateViews、PlayerNotificationPermission、PlayerScreenRecording）与 ui/theme/Motion.kt
[OUTPUT]: 导出 PlayerFifteenthRoundStructureTest（底栏高度非快照持有器、前台服务同步成功提交与失败重试、播放器动效统一 Motion.Enter/Exit 与 short/microSpring 且禁止 legacy tween/缩放转场、播放器对话框改为 AppBottomSheet/AppConfirmSheet 且删除 legacy 外观覆盖与内联字重、错误视图中性表面 token 的结构门禁与纯规则断言）
[POS]: test/ui/player 的第十五轮复验结构门禁与纯规则。锁定布局期快照回写、同步失败不重试、legacy 动效回归、对话框 legacy 外观与非破坏性确认误用破坏样式、错误视图暴露红色告警的回归。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import com.liyifan.oneframe.testing.KotlinSourceScanner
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

class PlayerFifteenthRoundStructureTest {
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
    fun bottomControlsHeightUsesNonSnapshotHolderReadInLayoutPhase() {
        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "底栏实测高度必须写入非快照持有器",
            layout.contains("internal class BottomControlsHeightHolder") &&
                layout.contains("var heightPx: Int = 0") &&
                layout.contains("val bottomControlsHeight = remember { BottomControlsHeightHolder() }") &&
                layout.contains("bottomControlsHeight.heightPx = size.height"),
        )
        assertFalse(
            "底栏高度不得使用快照状态在布局期回写",
            layout.contains("var bottomControlsHeightPx by remember") ||
                layout.contains("bottomControlsHeightPx = size.height"),
        )
        val controlLayers = source("ui/player/PlayerScreenControlLayers.kt")
        val offsetIndex = controlLayers.indexOf(".offset {")
        val holderReadIndex = controlLayers.indexOf("bottomControlsHeight.heightPx.toDp().value")
        assertTrue(
            "折叠屏下区中心控制组偏移须在 offset lambda 内读取持有器高度",
            offsetIndex >= 0 &&
                holderReadIndex > offsetIndex &&
                controlLayers.contains("tabletopControlsPlacement(measuredBottomBarHeightDp).bottomPaddingDp"),
        )
        assertTrue(
            "横屏 B1 传输组绝对居中不再依赖底栏高度偏移",
            controlLayers.contains("Modifier.align(Alignment.Center).then(controlsGestureModifier)"),
        )
        assertTrue(
            "底栏测量回调继续刷新字幕安全区高度",
            layout.contains("subtitleSafeArea.updateControlsHeight(size.height)"),
        )
    }

    @Test
    fun playbackServiceSyncCommitsOnlyAfterSuccessAndRetriesOnFailure() {
        val gate = PlaybackServiceSyncGate()
        assertTrue(
            "首次决策请求同步且不预先提交状态",
            gate.decide("1", 0, false, lifecycleStarted = true, serviceRunning = false) &&
                !gate.isSynced("1", 0, false),
        )
        assertTrue(
            "sync 失败未提交时相同输入仍可重试（ON_RESUME 代际前进）",
            gate.decide("1", 1, false, lifecycleStarted = true, serviceRunning = false) &&
                !gate.isSynced("1", 1, false),
        )
        assertTrue(
            "sync 失败未提交时开播仍可重试",
            gate.decide("1", 0, true, lifecycleStarted = true, serviceRunning = false),
        )
        gate.commit("1", 0, true)
        assertTrue("仅成功提交后 isSynced 为真", gate.isSynced("1", 0, true))
        assertFalse(
            "成功提交后相同输入不再重复同步",
            gate.decide("1", 0, true, lifecycleStarted = true, serviceRunning = false),
        )

        val effects = source("ui/player/PlayerScreenEffects.kt")
        val syncEffect = effects.substringAfter("internal fun PlaybackServiceSyncEffect")
        val syncCallIndex = syncEffect.indexOf("PlaybackService.sync(context, currentTitle)")
        val successGuardIndex = syncEffect.indexOf("if (synced)")
        val commitIndex = syncEffect.indexOf("gate.commit(")
        assertTrue(
            "PlaybackServiceSyncEffect 必须检查 sync 返回值后才提交已同步状态",
            syncCallIndex >= 0 &&
                successGuardIndex > syncCallIndex &&
                commitIndex > successGuardIndex,
        )
        assertTrue(
            "PlaybackServiceSyncEffect 在 ON_RESUME 未同步时推进前台代际重试",
            syncEffect.contains("Lifecycle.Event.ON_RESUME") &&
                syncEffect.contains("gate.isSynced(") &&
                syncEffect.contains("foregroundGeneration.value++"),
        )
    }

    @Test
    fun playerMotionUsesUnifiedMotionTokens() {
        val forbidden = listOf("tween(", "MotionDuration", "MotionEasing", "MotionSpring", "SpringSpec(", "CubicBezierEasing(", "scaleIn(", "scaleOut(")
        listOf(
            "ui/player/PlayerScreenLayout.kt",
            "ui/player/PlayerOverlays.kt",
            "ui/player/PlayerTopBarControls.kt",
            "ui/player/PlayerRoute.kt",
            "ui/player/PlayerGestureHud.kt",
            "ui/player/PlayerSpeedGuideOverlay.kt",
        ).forEach { path ->
            val code = source(path)
            forbidden.forEach { token ->
                assertFalse(
                    "$path 不得再使用 legacy 动效 $token（统一改引 Motion.Enter/Exit 与 short/microSpring）",
                    code.contains(token),
                )
            }
        }
        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "播放页控制层展开与旋转过渡统一引用 Motion.medium 且不得出现缩放转场",
            layout.contains("animationSpec = Motion.medium") &&
                !layout.contains("scaleIn(") &&
                !layout.contains("scaleOut("),
        )
        val controlLayers = source("ui/player/PlayerScreenControlLayers.kt")
        assertTrue(
            "视频控制层显隐统一引用 Motion.short 与 Motion.micro",
            controlLayers.contains("fadeIn(animationSpec = Motion.short)") &&
                controlLayers.contains("fadeOut(animationSpec = Motion.micro)"),
        )
        val overlays = source("ui/player/PlayerOverlays.kt")
        assertTrue(
            "叠加层进入与退出分别使用 Motion.Enter.spec / Motion.Exit.spec 与 Motion.shortSpring / Motion.microSpring",
            overlays.contains("Motion.Enter.spec") &&
                overlays.contains("Motion.Exit.spec") &&
                overlays.contains("Motion.shortSpring") &&
                overlays.contains("Motion.microSpring"),
        )
        val motion = source("ui/theme/Motion.kt")
        assertTrue(
            "Motion 提供 Enter/Exit 进出预设与 short/micro 泛型弹簧工厂",
            motion.contains("object Enter") &&
                motion.contains("object Exit") &&
                motion.contains("val spec: SpringSpec<Float> = short") &&
                motion.contains("fun <T> microSpring(): SpringSpec<T>") &&
                motion.contains("fun <T> shortSpring(): SpringSpec<T>"),
        )
    }

    @Test
    fun dialogSurfacesUseNewSheetsWithoutLegacyAppearanceOverrides() {
        assertIncognitoConfirmUsesConfirmSheet()
        val timer = source("ui/player/BrightnessTimerSheets.kt")
        assertTrue(
            "睡眠定时面板将取消并入刻度尺且不使用破坏色，不误用 error/danger",
            !timer.contains("appColors.error") &&
                !timer.contains("palette.danger") &&
                !timer.contains("AppAlertDialog("),
        )
        assertNotificationDialogsUseNewSheets()
        assertRecordingDialogsUseConfirmSheet()
    }

    private fun assertIncognitoConfirmUsesConfirmSheet() {
        val overlays = source("ui/player/PlayerOverlays.kt")
        assertSourceNone("无痕关闭确认按钮不得使用内联字重", overlays, "FontWeight", "fontWeight =")
        val incognitoConfirm = overlays.substringAfter("if (confirmDisableIncognito)")
            .substringBefore("rememberFocusReturnOnDismiss(")
        assertSourceAll(
            "无痕关闭确认为非破坏性 AppConfirmSheet",
            incognitoConfirm,
            "AppConfirmSheet(",
            "AppConfirmSheetTexts(",
            "R.string.player_incognito_disable_confirm",
        )
        assertSourceNone(
            "无痕关闭确认不得覆盖 legacy 外观或误用破坏样式",
            incognitoConfirm,
            "destructive = true",
            "AppAlertDialog(",
            "ButtonDefaults",
            "appColors.",
            "titleContentColor",
            "textContentColor",
            "MaterialTheme.typography",
        )
        assertFalse("无痕确认不得继续使用 AppAlertDialog", overlays.contains("AppAlertDialog("))
    }

    private fun assertNotificationDialogsUseNewSheets() {
        val notification = source("ui/player/PlayerNotificationPermission.kt")
        assertSourceNone("通知与录屏通知弹窗不得使用内联字重", notification, "FontWeight", "fontWeight =")
        val missingDialog = notification.substringAfter("private fun RecordingNotificationMissingDialog")
            .substringBefore("fun BackgroundPlaybackNotificationPromptEffect")
        assertSourceAll(
            "录屏通知缺失弹窗改为 AppBottomSheet：paneTitle 与破坏/次要/幽灵 AppButton",
            missingDialog,
            "AppBottomSheet(",
            "paneTitle = title",
            "AppButtonVariant.Destructive",
            "AppButtonVariant.Secondary",
            "AppButtonVariant.Ghost",
        )
        assertSourceNone(
            "录屏通知缺失弹窗不得覆盖 legacy 外观或使用旧文本按钮",
            missingDialog,
            "AppAlertDialog(",
            "ButtonDefaults",
            "AppTextButton(",
            "titleContentColor",
            "textContentColor",
            "MaterialTheme.",
        )
        assertFalse("通知权限文件不得出现 legacy appColors", notification.contains("appColors."))
        val rationaleDialog = notification.substringAfter("internal fun PlayerNotificationPermissionDialog")
        assertSourceAll(
            "通知权限说明改为非破坏性 AppConfirmSheet 且保留允许状态描述",
            rationaleDialog,
            "AppConfirmSheet(",
            "AppConfirmSheetOptions(confirmStateDescription = allowStateDescription)",
        )
        assertSourceNone(
            "通知权限说明弹层不得保留 legacy 外观或破坏样式",
            rationaleDialog,
            "destructive",
            "AppAlertDialog(",
            "AppTextButton(",
            "ButtonDefaults",
            "MaterialTheme.",
            "appColors.",
        )
    }

    private fun assertRecordingDialogsUseConfirmSheet() {
        val recording = source("ui/player/PlayerScreenRecording.kt")
        assertSourceNone("录屏提示弹窗按钮不得使用内联字重", recording, "FontWeight", "fontWeight =")
        assertSourceAll(
            "录屏版本提示与拒绝提示改为非破坏性 AppConfirmSheet 并经调用点归还焦点",
            recording,
            "AppConfirmSheet(",
            "AppConfirmSheetTexts(",
            "rememberFocusReturnOnDismiss(",
        )
        assertSourceNone(
            "录屏提示弹窗不得覆盖 legacy 外观与按钮配色",
            recording,
            "AppAlertDialog(",
            "AppTextButton(",
            "ButtonDefaults",
            "MaterialTheme.",
            "appColors.",
            "titleContentColor",
            "textContentColor",
        )
    }

    @Test
    fun errorViewsUseNeutralSurfaceTokens() {
        val stateViews = source("ui/player/PlayerStateViews.kt")
        assertFalse(
            "PlayerStateViews 不得继续使用红色 errorContainerColor",
            stateViews.contains("errorContainerColor"),
        )
        assertFalse(
            "PlayerStateViews 不得继续使用红色 onErrorContainer",
            stateViews.contains("onErrorContainer"),
        )
        assertFalse(
            "PlayerStateViews 不得绕过语义 token 直接使用 MaterialTheme.colorScheme.errorContainer",
            stateViews.contains("MaterialTheme.colorScheme.errorContainer"),
        )
        val errorOverlay = stateViews.substringAfter("fun ErrorOverlay")
            .substringBefore("fun PlayerErrorContent")
        assertTrue(
            "ErrorOverlay 错误遮罩使用中性表面容器与次级图标色",
            errorOverlay.contains("icon = AppIcons.ErrorOutline") &&
                errorOverlay.contains("iconTint = appColors.textSecondary") &&
                errorOverlay.contains("iconContainerColor = appColors.surfaceHigh"),
        )
        val errorContent = stateViews.substringAfter("fun PlayerErrorContent")
        assertTrue(
            "PlayerErrorContent 继续复用 EmptyState 默认中性样式并保留救援操作",
            errorContent.contains("EmptyState(") &&
                errorContent.contains("icon = AppIcons.ErrorOutline") &&
                errorContent.contains("action = {") &&
                !errorContent.contains("iconTint =") &&
                !errorContent.contains("iconContainer ="),
        )
    }
}
