/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；依赖主源码 ui.importflow 的 shouldAutoFocusImportSearch 与 ui/importflow/ImportSearchBar.kt、ImportScreen.kt、ImportBrowseStateStore.kt、ImportViewModel.kt 源码（搜索框已改走 W0 AppSearchField）
[OUTPUT]: 导出 ImportRound18GateTest（搜索自动聚焦纯规则与一次性标记源码门禁、系统设置单向跳转 suppressPause=false 与权限请求结果型默认抑制应用内主动启动守卫门禁、PredictiveBackHandler 返回优先级门禁、浏览状态存储经 AppPreferences 惰性读写门禁，5 个用例）
[POS]: test/ui/importflow 的第十八轮导入页验收门禁。锁定搜索框仅用户点击展开时自动聚焦一次、外部 Activity 启动经统一守卫（单向系统设置 suppressPause=false、结果型权限请求保留默认）、系统返回迁至 PredictiveBackHandler、浏览状态存储经 AppPreferences 惰性读写、构造期不触碰磁盘且首次读写在 IO。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.importflow

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ImportRound18GateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun source(relativePath: String): String {
        if (relativePath == "ui/importflow/ImportScreen.kt") {
            return KotlinSourceScanner.importScreenSource(mainJavaDir, mask = false)
        }
        return KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == relativePath }
            .readText(Charsets.UTF_8)
    }

    private fun code(relativePath: String): String = KotlinSourceScanner.maskNonCode(source(relativePath))

    @Test
    fun should_auto_focus_import_search_only_when_user_expanded_empty_touch_input() {
        assertTrue(
            shouldAutoFocusImportSearch(
                autoFocus = true,
                autoFocusHandled = false,
                query = "",
                televisionOrKeyboardInput = false,
            ),
        )
        assertFalse(
            shouldAutoFocusImportSearch(
                autoFocus = false,
                autoFocusHandled = false,
                query = "",
                televisionOrKeyboardInput = false,
            ),
        )
        assertFalse(
            shouldAutoFocusImportSearch(
                autoFocus = true,
                autoFocusHandled = true,
                query = "",
                televisionOrKeyboardInput = false,
            ),
        )
        assertFalse(
            shouldAutoFocusImportSearch(
                autoFocus = true,
                autoFocusHandled = false,
                query = "movie",
                televisionOrKeyboardInput = false,
            ),
        )
        assertFalse(
            shouldAutoFocusImportSearch(
                autoFocus = true,
                autoFocusHandled = false,
                query = "",
                televisionOrKeyboardInput = true,
            ),
        )
    }

    @Test
    fun import_search_auto_focus_is_one_shot_and_not_retriggered_by_recreation_or_input_switch() {
        val searchBar = code("ui/importflow/ImportSearchBar.kt")
        assertTrue(
            "搜索框必须以 rememberSaveable 保存一次性 autoFocusHandled 并仅在用户展开标记时聚焦一次",
            searchBar.contains("var autoFocusHandled by rememberSaveable { mutableStateOf(false) }") &&
                searchBar.contains("LaunchedEffect(televisionOrKeyboardInput, autoFocus)") &&
                searchBar.contains("if (!autoFocus || autoFocusHandled) return@LaunchedEffect") &&
                searchBar.contains("shouldAutoFocusImportSearch(") &&
                searchBar.contains("autoFocusHandled = true") &&
                searchBar.contains("onAutoFocusHandled()"),
        )
        assertFalse(
            "搜索框不得再无条件自动聚焦并弹键盘",
            searchBar.contains("LaunchedEffect(televisionOrKeyboardInput) {\n        if (!televisionOrKeyboardInput)"),
        )
        val screen = code("ui/importflow/ImportScreen.kt")
        assertEquals(
            "searchAutoFocus 仅在用户点击展开搜索时置位一次",
            1,
            Regex("""searchAutoFocus = true""").findAll(screen).count(),
        )
        assertTrue(
            "用户点击展开搜索才置位 searchAutoFocus，并由 onAutoFocusHandled 立即清除",
            screen.contains("var searchAutoFocus by rememberSaveable { mutableStateOf(false) }") &&
                screen.contains("search.searchExpanded = true") &&
                screen.contains("search.searchAutoFocus = true") &&
                screen.contains("onSearchAutoFocusHandled = { search.searchAutoFocus = false }") &&
                screen.contains("autoFocus = searchAutoFocus") &&
                screen.contains("onAutoFocusHandled = onSearchAutoFocusHandled"),
        )
    }

    @Test
    fun import_screen_external_launches_use_app_initiated_guard() {
        val screen = code("ui/importflow/ImportScreen.kt")
        assertTrue(
            "媒体权限请求契约必须叠加 FLAG_ACTIVITY_NO_USER_ACTION 并经应用内主动启动守卫",
            screen.contains("private object AppInitiatedRequestMultiplePermissionsContract") &&
                screen.contains("private val delegate = ActivityResultContracts.RequestMultiplePermissions()") &&
                screen.contains("markAppInitiatedExternalIntent(delegate.createIntent(context, input))") &&
                screen.contains("contract = AppInitiatedRequestMultiplePermissionsContract") &&
                screen.contains(
                    "val launched = launchAppInitiatedExternalActivity {\n            permissionLauncher.launch(MediaPermissions.requiredPermissions())\n        }",
                ),
        )
        assertTrue(
            "权限系统弹窗为结果型启动，保留默认 suppressPause=true 的守卫",
            screen.contains(
                "val launched = launchAppInitiatedExternalActivity {\n            permissionLauncher.launch(MediaPermissions.requiredPermissions())\n        }",
            ),
        )
        assertTrue(
            "跳转应用设置页为单向系统跳转，必须经 markAppInitiatedExternalIntent 与 launchAppInitiatedExternalActivity(suppressPause = false)",
            screen.contains("val intent = markAppInitiatedExternalIntent(") &&
                screen.contains("Settings.ACTION_APPLICATION_DETAILS_SETTINGS") &&
                screen.contains(
                    "val launched = launchAppInitiatedExternalActivity(suppressPause = false) { startActivity(intent) }",
                ),
        )
        assertFalse(
            "应用设置页单向跳转不得使用默认 suppressPause=true 的重载",
            Regex("""launchAppInitiatedExternalActivity\s*\{\s*startActivity\(""").containsMatchIn(screen),
        )
        assertFalse(
            "导入页不得保留裸 startActivity 外部启动",
            Regex("""(?<!launchAppInitiatedExternalActivity\(suppressPause = false\) \{ )startActivity\(""").containsMatchIn(screen),
        )
    }

    @Test
    fun import_back_uses_predictive_back_handler_with_existing_priority() {
        val raw = source("ui/importflow/ImportScreen.kt")
        val screen = code("ui/importflow/ImportScreen.kt")
        assertFalse(
            "不得保留旧 BackHandler 导入",
            raw.contains("import androidx.activity.compose.BackHandler\n"),
        )
        assertTrue(
            "系统返回必须经 AppNavigationBackHandler 在手势完成后仍按 importBackAction 优先级分派",
            screen.contains("AppNavigationBackHandler(\n        enabled = hasPermission &&") &&
                screen.contains("when (importBackAction(searchExpanded, uiState.searchQuery, uiState.currentPath))"),
        )
        assertTrue(
            "关闭搜索返回动作同时清除一次性搜索自动聚焦标记",
            screen.contains("ImportBackAction.CLOSE_SEARCH -> {\n                if (uiState.searchQuery.isNotEmpty()) viewModel.clearSearch()\n                search.searchExpanded = false\n                search.searchAutoFocus = false"),
        )
    }

    @Test
    fun browse_state_store_defers_shared_preferences_parse_and_runs_on_io() {
        val store = code("ui/importflow/ImportBrowseStateStore.kt")
        assertTrue(
            "SharedPreferencesImportBrowseStateStore 必须经 AppPreferences 惰性封装并保留测试注入构造",
            store.contains("AppPreferences(context, PREFERENCES_NAME, TAG)") &&
                store.contains("internal constructor(") &&
                store.contains("preferences: AppPreferences"),
        )
        assertFalse(
            "不得直接调用 getSharedPreferences",
            store.contains("getSharedPreferences("),
        )
        val viewModel = code("ui/importflow/ImportViewModel.kt")
        assertTrue(
            "ImportViewModel 默认注入懒加载浏览状态存储并在 IO 线程首次读取",
            viewModel.contains("browseStateStore: ImportBrowseStateStore =\n        SharedPreferencesImportBrowseStateStore(application)") &&
                Regex("""withContext\(ioDispatcher\) \{\s*runCatching \{ browseStateStore\.load\(\) \}""")
                    .containsMatchIn(viewModel),
        )
    }
}
