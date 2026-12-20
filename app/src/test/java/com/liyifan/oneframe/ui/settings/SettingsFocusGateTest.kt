/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/settings/SettingsScreen.kt、SettingsScreenModels.kt、SettingsAppearancePage.kt、SettingsComponents.kt、ui/about/AboutScreen.kt 及页面源码
[OUTPUT]: 导出 SettingsFocusGateTest（设置二级页经共享 requestFocusVerified 实际焦点状态判定、更新卡恢复重聚焦、关于页恒以首屏更新卡为初始焦点/无焦点补焦并保持可聚焦状态行、应用图标 IO 切换与加载态、页面禁止 requestFocus isSuccess 判断、七个页面禁止裸 runCatching requestFocus()/moveFocus() 并统一走共享 requestFocusVerified、关于页 Canvas 几何品牌标记与隐私分组层级（组标题 heading 语义）源码门禁、设置页根焦点非快照持有器不触发整页重组、备份导入确认弹层焦点归还 trigger requester，8 个用例）
[POS]: test/ui/settings 的焦点与平台线程门禁。锁定焦点成功判定改用 onFocusChanged/FocusState，设置页更新禁用态有聚焦入口，关于页初始焦点与 LifecycleResume 补焦恒指向首屏可见的更新卡，应用图标切换不在主线程做 PackageManager IPC。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SettingsFocusGateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun rawCodeOf(path: String): String = when (path) {
        "ui/folder/FolderScreen.kt" -> KotlinSourceScanner.folderScreenSource(mainJavaDir, mask = false)
        "ui/importflow/ImportScreen.kt" -> KotlinSourceScanner.importScreenSource(mainJavaDir, mask = false)
        else -> KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
            .readText(Charsets.UTF_8)
    }

    private fun codeOf(path: String): String = KotlinSourceScanner.maskNonCode(rawCodeOf(path))

    private fun strippedCodeOf(path: String): String = KotlinSourceScanner.stripComments(rawCodeOf(path))

    @Test
    fun settings_subpages_use_real_focus_state_and_retry_update_card_recovery() {
        val screen = codeOf("ui/settings/SettingsScreen.kt")
        val focusTargets = codeOf("ui/settings/SettingsScreenModels.kt")
        assertTrue(
            "二级页焦点目标必须经 onFocusChanged 记录实际焦点状态",
            screen.contains("mutableStateMapOf<SettingsPage, Boolean>()") &&
                focusTargets.contains("onFocusChanged { focus.subPageFocusStates[page] = it.hasFocus }") &&
                focusTargets.contains("initialFocusGroup(focus.subPageFocusRequester)"),
        )
        assertTrue(
            "子页焦点经共享 requestFocusVerified 以实际焦点状态判断并保留 lastFocusedSubPage",
            screen.contains("subPageFocusRequester.requestFocusVerified(") &&
                screen.contains("hasFocus = { subPageFocusStates[page] == true }") &&
                screen.contains("if (focused) lastFocusedSubPage = page"),
        )
        assertTrue(
            "更新卡从禁用态恢复可聚焦时必须重新请求焦点",
            screen.contains("val recoveredUpdateCard = page == SettingsPage.UPDATES") &&
                screen.contains("previousUpdateCardActionFocusable") &&
                screen.contains("lastFocusedSubPage == page && !recoveredUpdateCard"),
        )
        assertFalse(
            "设置页不得再用 requestFocus().isSuccess 判断聚焦成功",
            screen.contains("requestFocus() }.isSuccess"),
        )
        assertTrue(
            "设置页根焦点状态必须写入非快照 RootFocusHolder，仅在 LifecycleResumeEffect 内读取避免整页重组",
            screen.contains("val rootFocusHolder = remember { RootFocusHolder() }") &&
                screen.contains("class RootFocusHolder") &&
                screen.contains("onFocusChanged { rootFocusHolder.hasFocus = it.hasFocus }") &&
                !screen.contains("currentRootHasFocus"),
        )
    }

    @Test
    fun about_focuses_always_visible_update_card_and_refocuses_on_resume() {
        val about = codeOf("ui/about/AboutScreen.kt")
        val aboutWithStrings = strippedCodeOf("ui/about/AboutScreen.kt")
        assertTrue(
            "关于页首屏更新卡显式保持可聚焦状态行，不再传 statusFocusableWhenDisabled = false",
            !about.contains("statusFocusableWhenDisabled = false") &&
                about.contains("statusFocusableWhenDisabled = true") &&
                about.contains("UpdateSettingsCard("),
        )
        assertTrue(
            "关于页初始焦点与回退目标恒为首屏始终可见的更新卡",
            aboutWithStrings.contains("key = \"update-card\"") &&
                about.contains("isReady = updateManager != null") &&
                about.contains("if (updateManager != null)") &&
                about.contains(".initialFocusGroup(initialFocusRequester)"),
        )
        assertTrue(
            "关于页不得再把初始焦点回退到未组合的 GitHub 按钮",
            !about.contains("githubButtonHasFocus") &&
                !about.contains("updateCardFocusKey") &&
                !about.contains("Modifier.focusRequester(initialFocusRequester)"),
        )
        assertTrue(
            "关于页以 onFocusChanged 实际页面与更新卡焦点状态判定，失败重试一次并 moveFocus 兜底",
            about.contains("var rootHasFocus by remember { mutableStateOf(false) }") &&
                about.contains("var updateCardHasFocus by remember { mutableStateOf(false) }") &&
                about.contains("onFocusChanged { rootHasFocus = it.hasFocus }") &&
                about.contains("onFocusChanged { updateCardHasFocus = it.hasFocus }") &&
                about.contains("if (hasFocus()) return true") &&
                about.contains("focusManager.moveFocus(FocusDirection.Next)"),
        )
        assertTrue(
            "关于页在 LifecycleResume 页面无焦点时补焦更新卡",
            about.contains("LifecycleResumeEffect(Unit)") &&
                about.contains("val currentTvInput by rememberUpdatedState(televisionOrKeyboardInput)") &&
                about.contains("currentFocusRequester.requestFocusVerified(focusManager)"),
        )
        assertTrue(
            "关于页以 lastRequestedKey 记忆初始焦点请求",
            about.contains("var lastRequestedKey by rememberSaveable") &&
                about.contains("if (focused) lastRequestedKey = targetKey"),
        )
        assertFalse("关于页不得继续用 requestFocus().isSuccess 判断成功", about.contains("requestFocus() }.isSuccess"))
        assertFalse("关于页不得继续使用一次性 consumed 标志", about.contains("var consumed"))
    }

    @Test
    fun backup_import_confirm_sheet_restores_focus_to_last_import_trigger() {
        val screen = codeOf("ui/settings/SettingsScreen.kt")
        assertTrue(
            "备份导入确认弹层关闭后经 rememberFocusReturnOnDismiss 归还最近一次导入触发按钮焦点",
            screen.contains("rememberFocusReturnOnDismiss(") &&
                screen.contains("visible = pendingBackupImport != null") &&
                screen.contains("restoreRequester = backupImportReturnRequester") &&
                screen.contains("is PendingBackupImport.SettingsImport -> settingsImportTriggerRequester") &&
                screen.contains("is PendingBackupImport.LibraryImport -> libraryImportTriggerRequester") &&
                !screen.contains("AppAlertDialog("),
        )
    }

    @Test
    fun owned_pages_do_not_decide_focus_success_with_run_catching_is_success() {
        val ownedDirectories = listOf(
            "ui/about/",
            "ui/favorites/",
            "ui/folder/",
            "ui/hidden/",
            "ui/history/",
            "ui/home/",
            "ui/importflow/",
            "ui/search/",
            "ui/settings/",
            "ui/tags/",
            "ui/update/",
        )
        val pattern = Regex("""requestFocus\(\)\s*\}\s*\.isSuccess""")
        val violations = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .filter { file ->
                val path = KotlinSourceScanner.relativePath(file, mainJavaDir)
                ownedDirectories.any { path.startsWith(it) }
            }
            .flatMap { file ->
                val path = KotlinSourceScanner.relativePath(file, mainJavaDir)
                val content = KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
                pattern.findAll(content).map { match ->
                    "$path:${KotlinSourceScanner.lineOf(file.readText(Charsets.UTF_8), match.range.first)}"
                }.toList()
            }
        assertTrue(
            "requestFocus 返回 Unit，禁止以 runCatching.isSuccess 判断聚焦成功：\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun about_uses_geometric_brand_mark_and_grouped_privacy_hierarchy() {
        val about = codeOf("ui/about/AboutScreen.kt")
        val aboutRaw = rawCodeOf("ui/about/AboutScreen.kt")
        assertTrue(
            "关于页品牌标记必须以 Compose Canvas 绘制圆角描边框与播放三角",
            about.contains("Canvas(") &&
                about.contains("drawRoundRect(") &&
                about.contains("drawPath("),
        )
        assertTrue(
            "品牌标记使用 accent 圆角方形底与 onAccent 几何图形",
            about.contains("appDesignPalette.accent") &&
                about.contains("appDesignPalette.onAccent") &&
                about.contains("MaterialTheme.shapes.large"),
        )
        assertFalse(
            "品牌区不得继续使用手绘条纹位图",
            about.contains("ic_launcher_monochrome") || about.contains("painterResource"),
        )
        assertFalse(
            "品牌区不得重复展示版本号或依赖 BuildConfig",
            about.contains("about_version_format") || about.contains("BuildConfig"),
        )
        assertTrue(
            "隐私说明必须分本机数据与网络追踪两组并以标题层级呈现",
            aboutRaw.contains("R.string.about_privacy_device_title") &&
                aboutRaw.contains("R.string.about_privacy_network_title") &&
                aboutRaw.contains("privacyDeviceResources") &&
                aboutRaw.contains("privacyNetworkResources"),
        )
        val privacyStart = aboutRaw.indexOf("private fun PrivacyGroup(")
        val privacyBlock = aboutRaw.substring(privacyStart)
        assertTrue(
            "隐私分组标题必须具备 heading 语义",
            privacyBlock.contains("text = title") &&
                privacyBlock.contains("Modifier.semantics { heading() }") &&
                about.contains("import androidx.compose.ui.semantics.heading"),
        )
    }

    @Test
    fun app_icon_switch_runs_package_manager_ipc_on_io_and_keeps_loading_feedback() {
        val screen = codeOf("ui/settings/SettingsScreen.kt")
        assertTrue(
            "应用图标切换必须在 IO 线程执行 AppIconManager.apply",
            screen.contains("withContext(Dispatchers.IO)") &&
                screen.contains("AppIconManager.apply(context.applicationContext, requested)"),
        )
        assertFalse(
            "不得在主线程直接调用 AppIconManager.apply",
            screen.contains("when (AppIconManager.apply(context, requested))"),
        )
        assertTrue(
            "切换期间保持加载态并在回主线程后更新或回滚样式",
            screen.contains("var appIconApplying by remember { mutableStateOf(false) }") &&
                screen.contains("appIconApplying = true") &&
                screen.contains("appIconApplying = false") &&
                screen.contains("lastAppliedIconStyle = requested") &&
                screen.contains("repository.setAppIconStyle(lastAppliedIconStyle)"),
        )
        assertTrue(
            "设置页必须把加载态传给应用图标样式区",
            codeOf("ui/settings/SettingsAppearancePage.kt").contains("applying = state.appIconApplying"),
        )
    }

    @Test
    fun app_icon_switch_failure_posts_danger_notice_and_component_announces_loading() {
        val screen = codeOf("ui/settings/SettingsScreen.kt")
        val screenRaw = rawCodeOf("ui/settings/SettingsScreen.kt")
        assertTrue(
            "切换失败经全局提示总线投递危险语气提示且 id 携带 failureRevision 避免连续失败被同 id 去重",
            screen.contains("AppNoticeBus.post(") &&
                screen.contains("AppNotice.resource(") &&
                screen.contains("R.string.settings_app_icon_apply_failed") &&
                screen.contains("AppNoticeTone.DANGER") &&
                screenRaw.contains("settings-app-icon-apply-failed-\$revision") &&
                !screen.contains("SnackbarHostState") &&
                !screen.contains("showSnackbar("),
        )
        val components = codeOf("ui/settings/SettingsComponents.kt")
        assertTrue(
            "AppIconStyleSection 必须支持 applying 加载态、禁用卡片并显示加载指示",
            components.contains("applying: Boolean = false") &&
                components.contains("AppSpinner(") &&
                components.contains("clearAndSetSemantics") &&
                components.contains("enabled = !applying") &&
                components.contains("enabled = enabled"),
        )
    }

    @Test
    fun owned_page_focus_restoration_uses_shared_verified_helper_without_bare_run_catching() {
        val ownedScreens = listOf(
            "ui/settings/SettingsScreen.kt",
            "ui/home/HomeScreen.kt",
            "ui/folder/FolderScreen.kt",
            "ui/favorites/FavoritesScreen.kt",
            "ui/history/HistoryScreen.kt",
            "ui/tags/TagsScreen.kt",
            "ui/hidden/HiddenMediaScreen.kt",
        )
        val bareRequestFocus = Regex("""runCatching\s*\{[^}]*requestFocus\(\)[^}]*\}""")
        val bareMoveFocus = Regex("""runCatching\s*\{[^}]*moveFocus\([^}]*\}""")
        val violations = ownedScreens.flatMap { path ->
            val code = codeOf(path)
            bareRequestFocus.findAll(code).map { "$path: ${it.value.trim()}" }.toList() +
                bareMoveFocus.findAll(code).map { "$path: ${it.value.trim()}" }.toList()
        }
        assertTrue(
            "页面恢复焦点禁止裸 runCatching requestFocus()/moveFocus()，必须经共享聚焦辅助校验与兜底：\n" +
                violations.joinToString("\n"),
            violations.isEmpty(),
        )
        ownedScreens.forEach { path ->
            assertTrue("$path 必须经共享 requestFocusVerified 请求恢复焦点", codeOf(path).contains("requestFocusVerified("))
        }
        val helper = codeOf("ui/components/InputDeviceFocus.kt")
        assertTrue(
            "共享 InputDeviceFocus 必须导出 requestFocusVerified，等待帧、校验实际 hasFocus、失败重试一次、记录 AppLog 并经 moveFocusOrClear(FocusDirection.Next) 兜底",
            helper.contains("internal suspend fun FocusRequester.requestFocusVerified(") &&
                Regex("""runCatching \{ requestFocus\(\) \}""").findAll(helper).count() >= 2 &&
                Regex("""if \(hasFocus\(\)\) return true""").findAll(helper).count() >= 2 &&
                helper.contains("AppLog.w(tag,") &&
                helper.contains("focusManager.moveFocusOrClear(FocusDirection.Next)"),
        )
    }
}
