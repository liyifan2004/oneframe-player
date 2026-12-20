/*
[INPUT]: 依赖 Compose UI Test（createAndroidComposeRule、ComponentActivity、performKeyInput、pressKey、assertIsFocused/assertIsNotFocused、SemanticsMatcher、hasText/hasClickAction、onRoot、performClick）、InstrumentationRegistry、UiDevice、Before、CompositionLocalProvider、LocalInputModeManager/InputModeManager/InputMode.Keyboard、ui.input.key.Key、OneFrameTheme、ui.components（AppPrimaryButton、AppTextButton、AppAlertDialog、AlertDialogInitialFocus、rememberInitialScreenFocusRequester）
[OUTPUT]: 导出 TvFocusTest（首焦点落在首个操作、D-pad 上下方向键在列表间移动焦点、D-pad 中心键激活聚焦按钮、二级弹窗打开后聚焦确认按钮且关闭归还触发按钮焦点，4 个 TV/遥控器焦点仪器测试；每个用例前先唤醒屏幕、解除锁屏并收起通知栏，等待焦点失败时附带设备取证）
[POS]: androidTest 的 TV 焦点与遥控器按键套件。经 ComponentActivity 宿主与 Keyboard 输入模式提供确定性键盘/TV 语义，验证共享初始焦点辅助、方向遍历、按键激活与 AppAlertDialog 焦点归还；用例显式建立窗口焦点前提（唤醒、解除锁屏、收起通知栏、关闭其他应用的无响应对话框），不依赖模拟器 ambient 状态；等待焦点失败时附带焦点窗口、顶层 Activity 与 logcat 尾部取证。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class, androidx.compose.ui.test.ExperimentalTestApi::class)

package com.liyifan.oneframe.ui.tv

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.ui.components.AlertDialogInitialFocus
import com.liyifan.oneframe.ui.components.AppAlertDialog
import com.liyifan.oneframe.ui.components.AppPrimaryButton
import com.liyifan.oneframe.ui.components.AppTextButton
import com.liyifan.oneframe.ui.components.rememberInitialScreenFocusRequester
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class TvFocusTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    /** 唤醒屏幕、解除锁屏并收起通知栏：息屏或通知栏持有窗口焦点时，弹层拿不到窗口焦点，初始焦点不会落下。 */
    @Before
    fun ensureInteractiveDevice() {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        device.wakeUp()
        device.executeShellCommand("wm dismiss-keyguard")
        device.executeShellCommand("cmd statusbar collapse")
        dismissSystemAnrDialogs(device)
        device.waitForIdle()
    }

    /**
     * 模拟器桌面过载无响应时，系统弹出的「Application Not Responding」对话框（android 包）会持有窗口焦点，
     * 被测 Activity 虽在前台却拿不到焦点。结束无响应的那个应用即可关闭对话框；被测应用自身无响应时不处理。
     */
    private fun dismissSystemAnrDialogs(device: UiDevice) {
        repeat(MAX_ANR_DIALOG_DISMISSALS) {
            val anrPackage = currentAnrDialogPackage(device) ?: return
            device.executeShellCommand("am force-stop $anrPackage")
            device.waitForIdle()
        }
    }

    private fun currentAnrDialogPackage(device: UiDevice): String? = device.executeShellCommand("dumpsys window").lineSequence()
        .mapNotNull { line -> ANR_DIALOG_WINDOW_REGEX.find(line)?.groupValues?.get(1) }
        .firstOrNull { it != InstrumentationRegistry.getInstrumentation().targetContext.packageName }

    @Test
    fun initial_focus_lands_on_first_action() {
        launchKeyboardContent {
            val initialFocusRequester = rememberInitialScreenFocusRequester(
                isReady = true,
                key = "tv-initial",
                enabled = true,
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AppPrimaryButton(
                    text = "播放",
                    onClick = {},
                    modifier = Modifier.focusRequester(initialFocusRequester),
                )
                AppPrimaryButton(text = "收藏", onClick = {})
            }
        }

        awaitFocused(hasText("播放") and hasClickAction())
        composeRule.onNode(hasText("收藏") and hasClickAction()).assertIsNotFocused()
    }

    @Test
    fun dpad_direction_keys_move_focus_through_vertical_actions() {
        launchKeyboardContent {
            val initialFocusRequester = rememberInitialScreenFocusRequester(
                isReady = true,
                key = "tv-list",
                enabled = true,
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AppPrimaryButton(
                    text = "第一项",
                    onClick = {},
                    modifier = Modifier.focusRequester(initialFocusRequester),
                )
                AppPrimaryButton(text = "第二项", onClick = {})
                AppPrimaryButton(text = "第三项", onClick = {})
            }
        }

        awaitFocused(hasText("第一项") and hasClickAction())

        composeRule.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        composeRule.waitForIdle()
        awaitFocused(hasText("第二项") and hasClickAction())

        composeRule.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        composeRule.waitForIdle()
        awaitFocused(hasText("第三项") and hasClickAction())

        composeRule.onRoot().performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.waitForIdle()
        awaitFocused(hasText("第二项") and hasClickAction())
    }

    @Test
    fun dpad_center_activates_focused_action() {
        val clicks = mutableListOf<String>()
        launchKeyboardContent {
            val initialFocusRequester = rememberInitialScreenFocusRequester(
                isReady = true,
                key = "tv-activate",
                enabled = true,
            )
            Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                AppPrimaryButton(
                    text = "立即播放",
                    onClick = { clicks += "play" },
                    modifier = Modifier.focusRequester(initialFocusRequester),
                )
            }
        }

        awaitFocused(hasText("立即播放") and hasClickAction())
        composeRule.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        composeRule.waitForIdle()
        composeRule.runOnIdle { assertEquals(listOf("play"), clicks) }
    }

    @Test
    fun dialog_initial_focus_and_dismiss_return_focus_to_trigger() {
        launchKeyboardContent {
            var dialogVisible by remember { mutableStateOf(false) }
            val triggerRequester = rememberInitialScreenFocusRequester(
                isReady = true,
                key = "tv-dialog-trigger",
                enabled = true,
            )
            Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                AppPrimaryButton(
                    text = "打开设置",
                    onClick = { dialogVisible = true },
                    modifier = Modifier.focusRequester(triggerRequester),
                )
            }
            if (dialogVisible) {
                AppAlertDialog(
                    onDismissRequest = { dialogVisible = false },
                    title = { Text("二级弹窗") },
                    text = { Text("遥控器可确认或取消") },
                    confirmButton = {
                        AppTextButton(onClick = { dialogVisible = false }) { Text("确定") }
                    },
                    dismissButton = {
                        AppTextButton(onClick = { dialogVisible = false }) { Text("取消") }
                    },
                    initialFocus = AlertDialogInitialFocus.CONFIRM,
                    returnFocusRequester = triggerRequester,
                )
            }
        }

        awaitFocused(hasText("打开设置") and hasClickAction())
        composeRule.onNode(hasText("打开设置") and hasClickAction()).performClick()
        awaitFocused(hasText("确定") and hasClickAction())

        composeRule.onNode(hasText("确定") and hasClickAction()).performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            !hasNode(hasText("二级弹窗"))
        }
        awaitFocused(hasText("打开设置") and hasClickAction())
    }

    private fun launchKeyboardContent(content: @Composable () -> Unit) {
        composeRule.setContent {
            CompositionLocalProvider(LocalInputModeManager provides keyboardInputModeManager) {
                OneFrameTheme(appearance = AppAppearance()) { content() }
            }
        }
    }

    private fun awaitFocused(matcher: SemanticsMatcher) {
        try {
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(matcher).fetchSemanticsNodes().any { node ->
                    node.config.getOrNull(SemanticsProperties.Focused) == true
                }
            }
            composeRule.onNode(matcher).assertIsFocused()
        } catch (failure: Throwable) {
            val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
            throw AssertionError("${failure.message}\n${deviceStateDump(device)}", failure)
        }
    }

    /** 失败取证：当前焦点窗口、锁屏状态、顶层 Activity 与 logcat 尾部（崩溃、ANR、与本应用相关的窗口日志）。 */
    private fun deviceStateDump(device: UiDevice): String {
        fun lines(command: String): List<String> = device.executeShellCommand(command).lineSequence().toList()
        fun List<String>.matching(vararg keys: String): List<String> = filter { line -> keys.any { key -> line.contains(key) } }.map { line -> line.take(300) }
        return buildString {
            appendLine("== focused window ==")
            lines("dumpsys window")
                .matching("mCurrentFocus", "mFocusedApp", "mDreamingLockscreen", "mShowingLockscreen")
                .takeLast(6).forEach(::appendLine)
            appendLine("== top activity ==")
            lines("dumpsys activity activities")
                .matching("topResumedActivity", "mResumedActivity")
                .take(4).forEach(::appendLine)
            appendLine("== events (anr / crash / process) ==")
            lines("logcat -d -b events -t 400")
                .matching("am_anr", "am_crash", "am_proc_died")
                .takeLast(20).forEach(::appendLine)
            appendLine("== crash buffer (tail) ==")
            lines("logcat -d -b crash -t 40").takeLast(20).forEach(::appendLine)
            appendLine("== main (oneframe / ANR / FATAL) ==")
            lines("logcat -d -t 1500")
                .matching("oneframe", "ANR", "FATAL", "AndroidRuntime", "not responding")
                .takeLast(40).forEach(::appendLine)
        }
    }

    private fun hasNode(matcher: SemanticsMatcher): Boolean = composeRule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()

    private companion object {
        const val MAX_ANR_DIALOG_DISMISSALS = 3
        val ANR_DIALOG_WINDOW_REGEX = Regex("""mCurrentFocus=Window\{.*Application Not Responding: ([A-Za-z0-9_.]+)\}""")

        val keyboardInputModeManager: InputModeManager = object : InputModeManager {
            override val inputMode: InputMode = InputMode.Keyboard
            override fun requestInputMode(inputMode: InputMode): Boolean = true
        }
    }
}
