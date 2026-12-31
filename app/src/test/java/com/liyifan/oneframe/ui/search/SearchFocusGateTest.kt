/*
[INPUT]: 依赖 JUnit 4、java.io.File、test/testing.KotlinSourceScanner 与主源码 ui/search/SearchScreen.kt 源码
[OUTPUT]: 导出 SearchFocusGateTest（搜索页 lastRequestedKey + 实际焦点状态判定 + 重试一次 + moveFocus 兜底 + LifecycleResume 补焦 + 清空查询统一入口 + 输入模式翻转不重跑首焦/补焦 + 首次组合自动聚焦一次性消费不因键盘切触摸重弹键盘 + 返回清理会话恢复自动聚焦、全局提示 AppNotice 投递且无页面 Snackbar、空库导入直达、多按钮空态全宽等宽与 PredictiveBackHandler 返回门禁，8 个用例）
[POS]: test/ui/search 的搜索页焦点门禁。锁定首次进入、返回补焦与清空查询统一走 requestFocusVerified 与 onFocusChanged 实际输入焦点状态，禁止旧 consumed 单次请求，锁定首焦与 LifecycleResume 不因输入模式翻转重跑，自动聚焦在首次组合即消费 autoFocusHandled 且以 LaunchedEffect(Unit) 与 rememberUpdatedState 读取输入模式避免键盘切触摸抢焦点弹键盘，并锁定返回清会话、空查询自动聚焦门、全局提示 AppNotice 投递与空库导入直达接线。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.search

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SearchFocusGateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun rawCode(): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/search/SearchScreen.kt" }
        .readText(Charsets.UTF_8)

    @Test
    fun search_uses_last_requested_key_actual_focus_state_retry_and_move_focus_fallback() {
        val source = rawCode()
        val code = KotlinSourceScanner.maskNonCode(source)
        val stripped = KotlinSourceScanner.stripComments(source)
        assertTrue(
            "初始焦点记忆必须使用 lastRequestedKey 而非一次性 consumed",
            code.contains("var lastRequestedKey by rememberSaveable { mutableStateOf<String?>(null) }") &&
                code.contains("if (focused) lastRequestedKey = targetKey") &&
                stripped.contains("key = \"search-input\""),
        )
        assertFalse("搜索页不得继续使用一次性 consumed 标志", code.contains("var consumed"))
        assertTrue(
            "输入框必须经 onFocusChanged 记录实际焦点状态",
            code.contains("var inputHasFocus by remember { mutableStateOf(false) }") &&
                code.contains("onFocusChanged { onInputFocusChanged(it.hasFocus) }") &&
                code.contains("onInputFocusChanged = { inputHasFocus = it }") &&
                code.contains("hasFocus = { inputHasFocus }"),
        )
        assertTrue(
            "统一 requestFocusVerified 必须等待帧、实际焦点判定、失败重试一次并 moveFocus(Next) 兜底",
            code.contains("private suspend fun FocusRequester.requestFocusVerified(") &&
                Regex("if \\(hasFocus\\(\\)\\) return true").findAll(code).count() >= 2 &&
                code.contains("focusManager.moveFocus(FocusDirection.Next)"),
        )
        assertEquals(
            "只允许在 requestFocusVerified 内经 runCatching 调用 requestFocus",
            2,
            Regex("runCatching \\{ requestFocus\\(\\) \\}").findAll(code).count(),
        )
    }

    @Test
    fun search_restores_focus_consistently_and_unifies_clear_query_focus() {
        val source = rawCode()
        val code = KotlinSourceScanner.maskNonCode(source)
        assertTrue(
            "返回页面无焦点时必须经 LifecycleResume 补焦输入框并走实际焦点验证",
            code.contains("LifecycleResumeEffect(Unit)") &&
                code.contains("currentFocusRequester.requestFocusVerified(focusManager)") &&
                code.contains("if (!currentPageHasFocus)"),
        )
        assertTrue(
            "清空查询（输入框清除按钮与空结果空态）必须共用同一 clearQueryAndFocusInput 入口",
            code.contains("val clearQueryAndFocusInput: () -> Unit = {") &&
                Regex("onClearQuery = clearQueryAndFocusInput").findAll(code).count() >= 2,
        )
        assertTrue(
            "触屏清空查询与首次进入自动聚焦在真实聚焦后才显示键盘",
            code.contains("val focused = focusRequester.requestFocusVerified(focusManager) { inputHasFocus }") &&
                code.contains("if (focused && showKeyboard) keyboardController?.show()") &&
                code.contains("requestInputFocus(!televisionOrKeyboardInput)"),
        )
        assertFalse(
            "不得再以裸 requestFocus 作为聚焦恢复或清空查询的实现",
            code.contains("runCatching { focusRequester.requestFocus() }") ||
                code.contains("currentFocusRequester.requestFocus()"),
        )
    }

    @Test
    fun search_initial_autofocus_is_consumed_once_on_entry_and_ignores_input_mode_flip() {
        val code = KotlinSourceScanner.maskNonCode(rawCode())
        assertTrue(
            "自动聚焦状态必须经 rememberSaveable 保留",
            code.contains("var autoFocusHandled by rememberSaveable { mutableStateOf(false) }"),
        )
        assertFalse(
            "自动聚焦 LaunchedEffect 不得以输入模式为键导致键盘切回触摸重新触发弹键盘",
            code.contains("LaunchedEffect(televisionOrKeyboardInput) {"),
        )
        val effectStart = code.indexOf("var autoFocusHandled by rememberSaveable")
        val effectEnd = code.indexOf("val currentMessage = uiState.message", effectStart)
        assertTrue("应找到自动聚焦 effect 块", effectStart >= 0 && effectEnd > effectStart)
        val effect = code.substring(effectStart, effectEnd)
        assertTrue(
            "自动聚焦必须仅在首次组合执行一次并经 rememberUpdatedState 读取最新输入模式",
            effect.contains("LaunchedEffect(Unit) {") &&
                effect.contains("if (autoFocusHandled) return@LaunchedEffect"),
        )
        val consumeIndex = effect.indexOf("autoFocusHandled = true")
        val inputModeIndex = effect.indexOf("currentTelevisionOrKeyboardInput")
        assertTrue(
            "进入 effect 后必须在判断输入模式之前无条件消费 autoFocusHandled",
            consumeIndex >= 0 && inputModeIndex > consumeIndex,
        )
        assertTrue(
            "仅查询为空、处于空闲且触屏输入时调用 requestInputFocus(true)",
            effect.contains("if (uiState.query.isNotEmpty() || uiState.phase !is SearchPhase.Idle)") &&
                effect.contains("requestInputFocus(true)"),
        )
        assertTrue(
            "自动聚焦读取最新输入模式需经 rememberUpdatedState",
            code.contains("val currentTelevisionOrKeyboardInput by rememberUpdatedState(televisionOrKeyboardInput)"),
        )
    }

    @Test
    fun search_input_mode_flip_does_not_rerun_initial_or_resume_focus() {
        val code = KotlinSourceScanner.maskNonCode(rawCode())
        assertTrue(
            "首焦 LaunchedEffect 仅以 isReady/key 为键并经 rememberUpdatedState 读取 enabled",
            code.contains("val currentEnabled by rememberUpdatedState(enabled)") &&
                code.contains("LaunchedEffect(isReady, key)") &&
                code.contains("if (!currentEnabled || !isReady || targetKey == lastRequestedKey) return@LaunchedEffect"),
        )
        assertFalse(
            "首焦 LaunchedEffect 不得以 enabled 为键导致硬件键盘首键重跑首焦",
            code.contains("LaunchedEffect(enabled, isReady, key)"),
        )
        assertTrue(
            "LifecycleResume 以稳定 key 注册并经 rememberUpdatedState 读取输入模式",
            code.contains("val currentTelevisionOrKeyboardInput by rememberUpdatedState(televisionOrKeyboardInput)") &&
                code.contains("LifecycleResumeEffect(Unit)") &&
                code.contains("if (currentTelevisionOrKeyboardInput && !currentPageHasFocus)"),
        )
        assertFalse(
            "LifecycleResumeEffect 不得以输入模式为 key 导致硬件键盘首键重跑补焦",
            code.contains("LifecycleResumeEffect(televisionOrKeyboardInput)"),
        )
    }

    @Test
    fun search_route_clears_session_on_back_and_messages_use_global_notice_queue() {
        val source = rawCode()
        val code = KotlinSourceScanner.maskNonCode(source)
        val stripped = KotlinSourceScanner.stripComments(source)
        assertTrue(
            "SearchRoute 返回前必须调用 clearSessionOnLeave 清理查询/筛选与会话存储",
            code.contains("viewModel.clearSessionOnLeave()") &&
                code.contains("onBack = {") &&
                code.contains("onBack()"),
        )
        assertTrue(
            "空查询且空闲时仍保留触屏自动聚焦与 TV/键盘首焦门",
            code.contains("if (uiState.query.isNotEmpty() || uiState.phase !is SearchPhase.Idle)") &&
                code.contains("requestInputFocus(true)") &&
                stripped.contains("key = \"search-input\""),
        )
        assertTrue(
            "搜索页消息必须经全局提示控制器投递 AppNotice，历史撤销使用 AppNoticeAction",
            code.contains("LocalAppNoticeController") &&
                code.contains("noticeController.post(") &&
                code.contains("AppNotice.plain(") &&
                code.contains("AppNoticeAction(label = undoLabel)") &&
                code.contains("is SearchMessage.HistoryCleared ->") &&
                code.contains("onMessageShown()"),
        )
        assertFalse(
            "页面不得再自建 Snackbar 宿主或私有 Snackbar 展示协程",
            code.contains("SnackbarHostState") ||
                code.contains("AppSnackbarHost") ||
                code.contains("SearchSnackbarJobHolder") ||
                code.contains("showSnackbar("),
        )
    }

    @Test
    fun search_empty_library_import_keeps_back_session_cleanup() {
        val code = KotlinSourceScanner.maskNonCode(rawCode())
        assertTrue(
            "旧库主按钮改用 onImportClick 直达导入，同时保留返回清会话入口",
            code.contains("onImportClick: () -> Unit") &&
                code.contains("onImportClick = onImportClick") &&
                code.contains("viewModel.clearSessionOnLeave()") &&
                code.contains("onClick = onImportClick"),
        )
        val nav = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/navigation/AppNavHost.kt" }
            .let { KotlinSourceScanner.maskNonCode(it.readText(Charsets.UTF_8)) }
        assertTrue(
            "AppNavHost 的搜索路由必须注入导入路由跳转",
            nav.contains("onImportClick = { navController.navigate(Routes.IMPORT) }"),
        )
    }

    @Test
    fun multi_action_empty_state_uses_full_width_equal_buttons() {
        val code = KotlinSourceScanner.maskNonCode(rawCode())
        assertTrue(
            "清除筛选与清除搜索双按钮空态动作容器必须全宽",
            Regex("""Column\(\s*modifier = Modifier\.fillMaxWidth\(\),\s*horizontalAlignment = Alignment\.CenterHorizontally,?\s*\)\s*\{\s*AppPrimaryButton\(\s*text = stringResource\(R\.string\.search_clear_filters\),\s*onClick = onClearFilters,\s*modifier = Modifier\.fillMaxWidth\(\),\s*\)\s*Spacer\(Modifier\.height\(AppSpacing\.controlGap\)\)\s*AppSecondaryButton\(\s*text = stringResource\(R\.string\.search_clear_query\),\s*onClick = clearAndFocus,\s*modifier = Modifier\.fillMaxWidth\(\),\s*\)""")
                .containsMatchIn(code),
        )
        assertTrue(
            "单按钮无结果空态保持默认紧凑居中宽度",
            Regex("""AppPrimaryButton\(\s*text = stringResource\(R\.string\.search_clear_query\),\s*onClick = clearAndFocus,\s*leadingIcon = AppIcons\.Close,?\s*\)""")
                .containsMatchIn(code),
        )
    }

    @Test
    fun search_back_is_handled_by_navhost_predictive_back_and_clears_session_on_pop() {
        val source = rawCode()
        val code = KotlinSourceScanner.maskNonCode(source)
        assertFalse(
            "搜索页不得在页面内启用返回处理器拦截系统返回，由 NavHost 预测式返回按手势进度驱动转场与出栈",
            code.contains("AppNavigationBackHandler(") ||
                source.contains("import com.liyifan.oneframe.ui.components.AppNavigationBackHandler") ||
                source.contains("import androidx.activity.compose.BackHandler") ||
                Regex("""(?<!AppNavigation)(?<!Predictive)BackHandler\s*[({]""").containsMatchIn(code),
        )
        val viewModel = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/search/SearchViewModel.kt" }
            .readText(Charsets.UTF_8)
        val viewModelCode = KotlinSourceScanner.maskNonCode(viewModel)
        assertTrue(
            "系统返回出栈后由 SearchViewModel.onCleared 调用 clearSessionOnLeave 清理会话",
            Regex("""override fun onCleared\(\)\s*\{\s*if \(!sessionCleared\) clearSessionOnLeave\(\)""")
                .containsMatchIn(viewModelCode),
        )
    }
}
