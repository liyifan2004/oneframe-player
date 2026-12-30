/*
[INPUT]: 依赖 JUnit 4、Compose UI Test（createAndroidComposeRule、ComponentActivity、assertIsFocused/assertIsNotFocused、onNodeWithText、onNodeWithContentDescription、performSemanticsAction、performClick）、InstrumentationRegistry、Compose runtime（CompositionLocalProvider、mutableStateOf、remember、getValue/setValue）、LocalInputModeManager/InputModeManager/InputMode.Keyboard、SemanticsActions、OneFrameTheme、AppAppearance、ui.components（AppTopBar、AppButton、AppConfirmSheet、AppConfirmSheetTexts、initialFocusGroup、rememberFocusReturnOnDismiss）
[OUTPUT]: 导出 Q9UpdateFocusInstrumentedTest（G-24 键盘输入焦点归还仪器测试：确认弹层确认后触发按钮被替换时焦点落到更新操作后备焦点并不得跳到页面返回按钮、取消弹层后焦点回到触发按钮、无后备目标时失败只清焦点不跳页面首个按钮，3 个用例）
[POS]: androidTest 的 Q9 更新流程焦点真实窗口回归测试。使用原生窗口验证 FocusRequester 回到触发元素或弹层内按钮的行为。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.update

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.ui.components.AppButton
import com.liyifan.oneframe.ui.components.AppConfirmSheet
import com.liyifan.oneframe.ui.components.AppConfirmSheetTexts
import com.liyifan.oneframe.ui.components.AppTopBar
import com.liyifan.oneframe.ui.components.focusReturnAnchor
import com.liyifan.oneframe.ui.components.initialFocusGroup
import com.liyifan.oneframe.ui.components.rememberFocusReturnOnDismiss
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.appDesignPalette
import org.junit.Rule
import org.junit.Test

class Q9UpdateFocusInstrumentedTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val keyboardInputModeManager: InputModeManager = object : InputModeManager {
        override val inputMode: InputMode = InputMode.Keyboard
        override fun requestInputMode(inputMode: InputMode): Boolean = true
    }

    private fun launchContent(content: @androidx.compose.runtime.Composable () -> Unit) {
        composeRule.setContent {
            CompositionLocalProvider(LocalInputModeManager provides keyboardInputModeManager) {
                OneFrameTheme(appearance = AppAppearance()) {
                    Box(Modifier.fillMaxSize().background(appDesignPalette.bg)) {
                        content()
                        com.liyifan.oneframe.ui.components.AppFocusReturnSinkHost()
                    }
                }
            }
        }
    }

    @Test
    fun confirm_replacing_trigger_focuses_fallback_action_not_back_button() {
        var sheetVisible by mutableStateOf(false)
        var triggerVisible by mutableStateOf(true)
        var replacementVisible by mutableStateOf(false)
        launchContent {
            val triggerRequester = remember { FocusRequester() }
            val actionRequester = remember { FocusRequester() }
            rememberFocusReturnOnDismiss(
                visible = sheetVisible,
                restoreRequester = triggerRequester,
                fallbackRequester = actionRequester,
                allowMoveFocusFallback = false,
            )
            Column(Modifier.fillMaxSize()) {
                AppTopBar(title = "软件更新", onBack = {})
                if (triggerVisible) {
                    AppButton(
                        text = "使用移动网络下载",
                        onClick = { sheetVisible = true },
                        modifier = Modifier.focusReturnAnchor(triggerRequester),
                    )
                }
                if (replacementVisible) {
                    Box(modifier = Modifier.initialFocusGroup(actionRequester)) {
                        AppButton(text = "取消下载", onClick = {})
                    }
                }
            }
            if (sheetVisible) {
                AppConfirmSheet(
                    texts = AppConfirmSheetTexts("使用移动网络下载更新？", "将使用移动数据下载。", "确定", "取消"),
                    onConfirm = {
                        sheetVisible = false
                        triggerVisible = false
                        replacementVisible = true
                    },
                    onDismiss = { sheetVisible = false },
                )
            }
        }
        composeRule.onNodeWithText("使用移动网络下载").performSemanticsAction(SemanticsActions.RequestFocus)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("使用移动网络下载").assertIsFocused()
        composeRule.onNodeWithText("使用移动网络下载").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("取消").assertIsFocused()
        composeRule.onNodeWithContentDescription(composeRule.activity.getString(com.liyifan.oneframe.R.string.components_back)).assertIsNotFocused()
        composeRule.onNodeWithText("确定").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription(composeRule.activity.getString(com.liyifan.oneframe.R.string.components_back)).assertIsNotFocused()
        composeRule.onNodeWithText("取消下载").assertIsFocused()
    }

    @Test
    fun cancel_returns_focus_to_trigger() {
        var sheetVisible by mutableStateOf(false)
        launchContent {
            val triggerRequester = remember { FocusRequester() }
            val actionRequester = remember { FocusRequester() }
            rememberFocusReturnOnDismiss(
                visible = sheetVisible,
                restoreRequester = triggerRequester,
                fallbackRequester = actionRequester,
                allowMoveFocusFallback = false,
            )
            Column(Modifier.fillMaxSize()) {
                AppTopBar(title = "软件更新", onBack = {})
                AppButton(
                    text = "重新下载",
                    onClick = { sheetVisible = true },
                    modifier = Modifier.focusReturnAnchor(triggerRequester),
                )
            }
            if (sheetVisible) {
                AppConfirmSheet(
                    texts = AppConfirmSheetTexts("使用移动网络下载更新？", "将使用移动数据下载。", "确定", "取消"),
                    onConfirm = { sheetVisible = false },
                    onDismiss = { sheetVisible = false },
                )
            }
        }
        composeRule.onNodeWithText("重新下载").performSemanticsAction(SemanticsActions.RequestFocus)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("重新下载").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("取消").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription(composeRule.activity.getString(com.liyifan.oneframe.R.string.components_back)).assertIsNotFocused()
        composeRule.onNodeWithText("重新下载").assertIsFocused()
    }

    @Test
    fun missing_trigger_without_fallback_clears_focus_instead_of_focusing_back_button() {
        var sheetVisible by mutableStateOf(false)
        var triggerVisible by mutableStateOf(true)
        launchContent {
            val triggerRequester = remember { FocusRequester() }
            rememberFocusReturnOnDismiss(
                visible = sheetVisible,
                restoreRequester = triggerRequester,
                allowMoveFocusFallback = false,
            )
            Column(Modifier.fillMaxSize()) {
                AppTopBar(title = "软件更新", onBack = {})
                if (triggerVisible) {
                    AppButton(
                        text = "立即更新",
                        onClick = { sheetVisible = true },
                        modifier = Modifier.focusReturnAnchor(triggerRequester),
                    )
                }
                AppButton(text = "页面其它按钮", onClick = {})
            }
            if (sheetVisible) {
                AppConfirmSheet(
                    texts = AppConfirmSheetTexts("忽略此版本？", "之后不再自动提示。", "忽略", "取消"),
                    onConfirm = {
                        sheetVisible = false
                        triggerVisible = false
                    },
                    onDismiss = { sheetVisible = false },
                )
            }
        }
        composeRule.onNodeWithText("立即更新").performSemanticsAction(SemanticsActions.RequestFocus)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("立即更新").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("忽略").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription(composeRule.activity.getString(com.liyifan.oneframe.R.string.components_back)).assertIsNotFocused()
        composeRule.onNodeWithText("页面其它按钮").assertIsNotFocused()
    }

    @Test
    fun capture_g24_focus_evidence_light_and_dark() {
        var appearance by mutableStateOf(AppAppearance())
        var sheetVisible by mutableStateOf(false)
        var triggerVisible by mutableStateOf(true)
        var replacementVisible by mutableStateOf(false)
        var flowRun by mutableStateOf(0)
        composeRule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                LocalInputModeManager provides keyboardInputModeManager,
            ) {
                OneFrameTheme(appearance = appearance) {
                    Box(Modifier.fillMaxSize().background(appDesignPalette.bg)) {
                        androidx.compose.runtime.key(flowRun) {
                            val triggerRequester = remember { FocusRequester() }
                            val actionRequester = remember { FocusRequester() }
                            rememberFocusReturnOnDismiss(
                                visible = sheetVisible,
                                restoreRequester = triggerRequester,
                                fallbackRequester = actionRequester,
                                allowMoveFocusFallback = false,
                            )
                            Column(Modifier.fillMaxSize()) {
                                AppTopBar(title = "软件更新", onBack = {})
                                if (triggerVisible) {
                                    AppButton(
                                        text = "使用移动网络下载",
                                        onClick = { sheetVisible = true },
                                        modifier = Modifier.focusReturnAnchor(triggerRequester),
                                    )
                                }
                                if (replacementVisible) {
                                    Box(modifier = Modifier.initialFocusGroup(actionRequester)) {
                                        AppButton(text = "取消下载", onClick = {})
                                    }
                                }
                            }
                            if (sheetVisible) {
                                AppConfirmSheet(
                                    texts = AppConfirmSheetTexts("使用移动网络下载更新？", "将使用移动数据下载。", "确定", "取消"),
                                    onConfirm = {
                                        sheetVisible = false
                                        triggerVisible = false
                                        replacementVisible = true
                                    },
                                    onDismiss = { sheetVisible = false },
                                )
                            }
                        }
                        com.liyifan.oneframe.ui.components.AppFocusReturnSinkHost()
                    }
                }
            }
        }
        fun saveScreenshot(name: String) {
            composeRule.waitForIdle()
            val bitmap = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
            val resolver = composeRule.activity.contentResolver
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Downloads.DISPLAY_NAME, name)
                put(android.provider.MediaStore.Downloads.MIME_TYPE, "image/png")
                put(android.provider.MediaStore.Downloads.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS)
                put(android.provider.MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("无法创建截图 MediaStore 条目 $name")
            resolver.openOutputStream(uri)?.use { output ->
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, output)
            }
            values.clear()
            values.put(android.provider.MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        fun runFlow(suffix: String, target: AppAppearance, reset: Boolean) {
            composeRule.runOnIdle {
                appearance = target
                if (reset) {
                    sheetVisible = false
                    triggerVisible = true
                    replacementVisible = false
                    flowRun += 1
                }
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithText("使用移动网络下载").performSemanticsAction(SemanticsActions.RequestFocus)
            composeRule.waitForIdle()
            saveScreenshot("q9_g24_${suffix}_before.png")
            composeRule.onNodeWithText("使用移动网络下载").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("确定").performClick()
            composeRule.waitForIdle()
            composeRule.waitUntil(timeoutMillis = 3_000L) {
                composeRule.onAllNodes(androidx.compose.ui.test.hasText("确定"))
                    .fetchSemanticsNodes().isEmpty()
            }
            composeRule.waitUntil(timeoutMillis = 3_000L) {
                composeRule.onAllNodes(androidx.compose.ui.test.hasText("取消下载"))
                    .fetchSemanticsNodes().isNotEmpty()
            }
            Thread.sleep(250)
            composeRule.waitForIdle()
            saveScreenshot("q9_g24_${suffix}_after.png")
        }
        runFlow("light", AppAppearance(), reset = false)
        runFlow("dark", AppAppearance(mode = com.liyifan.oneframe.domain.AppThemeMode.DARK), reset = true)
    }
}
