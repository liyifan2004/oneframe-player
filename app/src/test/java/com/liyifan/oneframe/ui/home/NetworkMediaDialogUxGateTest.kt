/*
[INPUT]: 依赖 JUnit 4、java.io.File、test/testing.KotlinSourceScanner；依赖主源码 ui.home.shouldAutoFocusNetworkMediaInput 与 ui/home/NetworkMediaDialog.kt、ui/home/HomeScreen.kt、ui/home/HomeDialogs.kt、ui/components/AppConfirmSheet.kt 源码
[OUTPUT]: 导出 NetworkMediaDialogUxGateTest（首次打开聚焦判定纯规则与保存标题/媒体类型交接、AppBottomSheet 承载、会话内撤销删除与无确认清空最近、全局 AppNoticeBus 提示与写盘挂起回滚、统一错误槽/liveRegion/编辑弹窗 IME 完成保存、主表单与历史行 submitting 防重与关闭取消、历史行 AppIconButton 间距与共享焦点环、首页顶栏 AppIconButton hint、清空最近按钮使用 AppButton Destructive 变体且无确认框、文件夹撤销动作经 AppNoticeAction、移除文件夹确认走 AppConfirmSheet 破坏性确认并经 rememberFocusReturnOnDismiss 归还焦点、系统设置单向启动、隐藏媒体计数、焦点管理器读取位置，18 个用例）
[POS]: test/ui/home 的网络媒体弹层与首页入口体验门禁。锁定网络媒体弹层迁移到 AppBottomSheet 与全局提示通道，删除与清空最近走会话内撤销提示，图标按钮迁移到 AppIconButton，写盘在协程互斥锁内经挂起 Store 于 IO 执行且失败回滚提示，保留编辑与错误播报语义、首页首焦记录时机与系统设置单向启动，移除文件夹确认迁移到 AppConfirmSheet 且不再使用 AppAlertDialog。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.home

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class NetworkMediaDialogUxGateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun codeOf(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .let { KotlinSourceScanner.maskNonCode(it.readText(Charsets.UTF_8)) }

    @Test
    fun auto_focus_only_when_input_is_tv_keyboard_or_initially_empty() {
        assertTrue(shouldAutoFocusNetworkMediaInput(televisionOrKeyboardInput = true, entriesEmptyAtOpen = false))
        assertTrue(shouldAutoFocusNetworkMediaInput(televisionOrKeyboardInput = true, entriesEmptyAtOpen = true))
        assertTrue(shouldAutoFocusNetworkMediaInput(televisionOrKeyboardInput = false, entriesEmptyAtOpen = true))
        assertFalse(shouldAutoFocusNetworkMediaInput(televisionOrKeyboardInput = false, entriesEmptyAtOpen = false))
    }

    @Test
    fun dialog_passes_saved_entry_keeps_session_undo_and_does_not_refocus_on_entry_changes() {
        val dialog = codeOf("ui/home/NetworkMediaDialog.kt")
        assertTrue(
            "onPlay 必须回传完整 NetworkMediaEntry 以保留保存的标题与媒体类型",
            dialog.contains("onPlay: (NetworkMediaEntry) -> Unit") && dialog.contains("onPlay(entry)"),
        )
        assertTrue(
            "删除撤销必须基于当前列表按原索引插回而不覆盖后续修改",
            dialog.contains("NetworkMediaHistoryPolicy.restoreRemoval(snapshot, entries)"),
        )
        assertTrue(
            "删除与清空最近在会话内通过带撤销动作的全局提示兜底",
            dialog.contains("AppNoticeBus.post(") &&
                dialog.contains("AppNoticeAction(label = undoLabel)") &&
                dialog.contains("R.string.home_network_recent_cleared"),
        )
        assertTrue(
            "初始聚焦仅由弹窗是否渲染驱动并冻结首次打开时的历史空态",
            dialog.contains("LaunchedEffect(visible)") &&
                dialog.contains("entriesEmptyAtOpen") &&
                dialog.contains("shouldAutoFocusNetworkMediaInput(televisionOrKeyboardInput, initialEmpty)"),
        )
        assertFalse(
            "LaunchedEffect 不得以 entries.isEmpty() 为 key 导致删除最后一条后重复抢焦点",
            dialog.contains("LaunchedEffect(televisionOrKeyboardInput, entries.isEmpty(), rendered)"),
        )
    }

    @Test
    fun dialog_uses_app_bottom_sheet_and_global_notice_bus() {
        val dialog = codeOf("ui/home/NetworkMediaDialog.kt")
        assertTrue(
            "网络媒体弹层使用 AppBottomSheet 承载",
            dialog.contains("AppBottomSheet(") && !dialog.contains("ModalBottomSheet("),
        )
        assertFalse(
            "不得保留页面自建 Snackbar 宿主",
            dialog.contains("SnackbarHostState") || dialog.contains("AppSnackbarHost"),
        )
        assertFalse("不得使用 Toast.makeText", dialog.contains("Toast.makeText"))
        val home = codeOf("ui/home/HomeScreen.kt")
        assertFalse(
            "HomeScreen 不得自建 Snackbar 宿主与展示协程",
            home.contains("SnackbarHostState") ||
                home.contains("AppSnackbarHost") ||
                home.contains("HomeSnackbarJobHolder"),
        )
        assertTrue(
            "HomeRoute 消息经 AppNoticeBus 投递并交全局提示队列",
            home.contains("AppNoticeBus.post(") && home.contains("AppNotice.plain("),
        )
    }

    @Test
    fun home_screen_builds_external_media_request_from_saved_metadata() {
        val home = codeOf("ui/home/HomeScreen.kt")
        assertTrue(
            "HomeRoute 必须经 playbackFor 解析保存的标题与媒体类型并仅在缺失时回退推导",
            home.contains("NetworkMediaHistoryPolicy.playbackFor(") &&
                home.contains("uri = playback.url") &&
                home.contains("title = playback.title") &&
                home.contains("mediaType = playback.mediaType"),
        )
        assertFalse(
            "HomeRoute 不得直接丢弃保存标题重新按 URL 推导标题",
            home.contains("title = NetworkMediaPolicy.titleFromUrl("),
        )
    }

    @Test
    fun row_actions_stack_at_large_font_scale_or_narrow_width() {
        assertTrue(shouldStackNetworkMediaRowActions(availableWidthDp = 307.9f, fontScale = 1f))
        assertFalse(shouldStackNetworkMediaRowActions(availableWidthDp = 308f, fontScale = 1f))
        assertTrue(shouldStackNetworkMediaRowActions(availableWidthDp = 600f, fontScale = 1.3f))
        assertFalse(shouldStackNetworkMediaRowActions(availableWidthDp = 600f, fontScale = 1.29f))
    }

    @Test
    fun dialog_uses_unified_error_slot_flow_row_spacing_and_shared_focus_helpers() {
        val dialog = codeOf("ui/home/NetworkMediaDialog.kt")
        assertTrue(
            "主输入框与编辑输入框必须经 AppOutlinedTextField errorMessage 统一错误槽展示",
            dialog.contains("errorMessage = errorMessage") &&
                dialog.contains("errorMessage = editError ?: editUrlError"),
        )
        assertTrue(
            "操作按钮 FlowRow 通过 spacedBy 控制间距并随行右对齐",
            dialog.contains("horizontalArrangement = Arrangement.spacedBy(Spacing.s8, Alignment.End)"),
        )
        assertFalse(
            "FlowRow 内不得再叠加额外水平 Spacer",
            dialog.contains("Spacer(Modifier.width(Spacing.s8))"),
        )
        assertFalse(
            "播放按钮不得再叠加 start padding",
            dialog.contains("Modifier.padding(start = Spacing.s8)"),
        )
        assertTrue(
            "聚焦统一经 requestFocusBestEffort 与 moveFocusOrClear 判定与兜底",
            dialog.contains("requestFocusBestEffort()") &&
                dialog.contains("focusManager.moveFocusOrClear()") &&
                !dialog.contains(".isFailure"),
        )
    }

    @Test
    fun home_top_bar_uses_app_icon_buttons_with_hints() {
        val home = codeOf("ui/home/HomeScreen.kt")
        assertTrue(
            "顶栏三个图标按钮迁移到 AppIconButton 且 hint 来自字符串资源",
            home.contains("icon = AppIcons.Search") &&
                home.contains("hint = stringResource(R.string.home_search_media)") &&
                home.contains("icon = AppIcons.Add") &&
                home.contains("hint = stringResource(R.string.home_import_folder)") &&
                home.contains("icon = AppIcons.Link") &&
                home.contains("hint = stringResource(R.string.home_network_media)"),
        )
        assertTrue(
            "导入与网络媒体按钮保留各自持久焦点 requester",
            home.contains("importModifier") &&
                home.contains("networkModifier") &&
                home.contains("Modifier.focusRequester(folderDialogFallbackFocusRequester)") &&
                home.contains("Modifier.focusRequester(networkMediaTriggerRequester)"),
        )
        assertFalse("首页不得再使用旧 AppFocusIconButton", home.contains("AppFocusIconButton"))
        assertFalse(
            "首页顶栏不再保留溢出菜单",
            home.contains("AppDropdownMenu(") || home.contains("secondaryHeaderActions"),
        )
    }

    @Test
    fun network_clear_recent_requires_confirm_and_offers_undo() {
        val dialog = codeOf("ui/home/NetworkMediaDialog.kt")
        assertTrue(
            "清空最近必须经 AppConfirmSheet 破坏性确认弹层确认",
            dialog.contains("showClearRecentConfirm = true") &&
                dialog.contains("AppConfirmSheet(") &&
                dialog.contains("home_network_clear_recent_confirm_title") &&
                dialog.contains("AppConfirmSheetOptions(destructive = true)"),
        )
        assertTrue(
            "确认后清空并快照原列表供撤销恢复",
            dialog.contains("NetworkMediaHistoryPolicy.clearRecentKeepFavorites(entries)") &&
                dialog.contains("val snapshot = entries") &&
                dialog.contains("persistHistory(snapshot, true)"),
        )
        val anchor = dialog.indexOf("R.string.home_network_clear_recent")
        assertTrue("应找到清空最近入口", anchor >= 0)
        val neutralButton = Regex(
            """AppButton\(\s*text = stringResource\(R\.string\.home_network_clear_recent\),\s*onClick = \{ showClearRecentConfirm = true \},\s*variant = AppButtonVariant\.Neutral,?\s*\)""",
        )
        assertTrue(
            "清空最近按钮使用 AppButton Neutral 中性文字按钮变体（页面正文破坏性触发器不用 danger）",
            neutralButton.containsMatchIn(dialog),
        )
    }

    @Test
    fun edit_dialog_ime_done_saves_and_hides_keyboard() {
        val dialog = codeOf("ui/home/NetworkMediaDialog.kt")
        assertTrue(
            "编辑弹窗链接输入框 IME 完成动作必须指向统一保存逻辑 submitEdit",
            dialog.contains("keyboardActions = KeyboardActions(onDone = { submitEdit() })") &&
                dialog.contains("val submitEdit: () -> Unit = {") &&
                dialog.contains("onClick = submitEdit"),
        )
        assertTrue(
            "编辑保存须在合法校验后检查写盘结果并关闭弹窗收起键盘，写盘失败回滚并回焦链接输入框",
            dialog.contains("NetworkMediaHistoryPolicy.updateEntry(") &&
                dialog.contains("persistHistory(updated, false)") &&
                dialog.contains("if (result.saved)") &&
                dialog.contains("entries = result.entries") &&
                dialog.contains("editingEntryUrl = null") &&
                dialog.contains("editKeyboardController?.hide()") &&
                dialog.contains("editError = saveFailedNotice") &&
                dialog.contains("requestFocusOrFallback(editUrlFocusRequester)") &&
                dialog.contains("historyPersistMutex.withLock"),
        )
    }

    @Test
    fun history_write_failures_roll_back_state_and_surface_visible_notice() {
        val dialog = codeOf("ui/home/NetworkMediaDialog.kt")
        val store = codeOf("ui/home/NetworkMediaHistoryStore.kt")
        assertTrue(
            "持久化必须挂起等待写盘结果，失败回滚并触发全局提示",
            dialog.contains("val persistHistory: suspend (") &&
                dialog.contains("persistNetworkMediaHistorySuspending(entries, updated)") &&
                dialog.contains("entries = result.entries") &&
                dialog.contains("if (!result.saved)") &&
                dialog.contains("showSaveFailedNotice()") &&
                dialog.contains("R.string.home_network_save_failed"),
        )
        assertTrue(
            "所有历史写盘必须在协程内经互斥锁串行执行，不得在主线程同步调用",
            dialog.contains("rememberCoroutineScope()") &&
                dialog.contains("historyPersistMutex.withLock") &&
                Regex("""historyStore\.save\(""").findAll(dialog).count() == 1 &&
                dialog.contains("persistNetworkMediaHistorySuspending(entries, updated) { candidate ->") &&
                !dialog.contains("runCatching { historyStore.save"),
        )
        assertTrue(
            "主表单播放写盘失败与超限未保存经 AppNoticeBus 资源提示而非静默",
            dialog.contains("if (!persistResult.saved)") &&
                dialog.contains("R.string.home_network_save_failed") &&
                dialog.contains("R.string.home_network_not_saved_limit") &&
                dialog.contains("AppNotice.resource("),
        )
        assertFalse(
            "不得再以 runCatching 吞掉写盘异常",
            dialog.contains("runCatching { historyStore.save(updated) }"),
        )
        assertTrue(
            "Store save 必须是挂起写盘：在 Dispatchers.IO 以 commit 检测失败并记录 AppLog",
            store.contains("suspend fun save(entries: List<NetworkMediaEntry>): Boolean") &&
                store.contains("withContext(Dispatchers.IO)") &&
                store.contains(".commit()") &&
                store.contains("AppLog.failure("),
        )
    }

    @Test
    fun home_rename_dialog_error_uses_merged_polite_live_region() {
        val dialogs = codeOf("ui/home/HomeDialogs.kt")
        val renameStart = dialogs.indexOf("internal fun RenameFolderDialog(")
        val renameEnd = dialogs.indexOf("internal fun FolderOrganizeConfirmDialog(", renameStart)
        assertTrue("应找到 RenameFolderDialog", renameStart >= 0 && renameEnd > renameStart)
        val rename = dialogs.substring(renameStart, renameEnd)
        assertTrue(
            "首页重命名输入错误态必须附加 mergeDescendants polite liveRegion 且唯一",
            Regex(
                """if \(errorMessage != null\) \{\s*Modifier\.semantics\(mergeDescendants = true\) \{\s*liveRegion = LiveRegionMode\.Polite\s*\}""",
            ).containsMatchIn(rename) &&
                Regex("""liveRegion = LiveRegionMode\.""").findAll(rename).count() == 1,
        )
        assertFalse(
            "首页弹窗不得再覆盖 AppAlertDialog 的 shape 与 containerColor 默认值",
            dialogs.contains("MaterialTheme.shapes.extraLarge") ||
                dialogs.contains("appColors.surfaceElevated"),
        )
    }

    @Test
    fun home_focus_records_last_requested_key_only_after_success_and_uses_delete_outline_icon() {
        val home = codeOf("ui/home/HomeScreen.kt")
        val components = codeOf("ui/home/HomeComponents.kt")
        assertTrue(
            "首页首焦必须仅在聚焦成功时写入 lastRequestedKey",
            home.contains("if (focused) lastRequestedKey = targetKey") &&
                !home.contains("lastRequestedKey = targetKey\n        withFrameNanos"),
        )
        assertFalse(
            "文件夹移除菜单不得再使用实心 Delete 图标",
            components.contains("imageVector = AppIcons.Delete,"),
        )
        assertTrue(
            "文件夹移除菜单统一使用 DeleteOutline",
            components.contains("imageVector = AppIcons.DeleteOutline"),
        )
    }

    @Test
    fun home_removed_folder_undo_uses_persistent_undo_base_instead_of_memory_snapshot() {
        val home = codeOf("ui/home/HomeScreen.kt")
        val viewModel = codeOf("ui/home/HomeViewModel.kt")
        assertTrue(
            "HomeViewModel 必须经数据层可撤销移除写入撤销仓库",
            viewModel.contains("repository.deleteFolderReversible(") &&
                viewModel.contains("undoRepository = undo"),
        )
        assertFalse(
            "HomeViewModel 不得再保留内存撤销快照或页面撤销回调",
            viewModel.contains("removedFolderUndoSnapshots") ||
                viewModel.contains("fun undoRemovedFolder(") ||
                viewModel.contains("undoFolderId"),
        )
        assertFalse(
            "HomeScreen 不得再按 undoFolderId 自建撤销动作，撤销提示由撤销仓库统一发出",
            home.contains("undoFolderId"),
        )
        val repository = codeOf("data/MediaRepository.kt")
        val delegate = codeOf("data/MediaFolderUndoDelegate.kt")
        assertTrue(
            "MediaRepository 可撤销删除经撤销委托执行并捕获目录/条目/标签/恢复账本前像与外挂关联部分快照",
            repository.contains("suspend fun deleteFolderReversible(") &&
                repository.contains("folderUndo.deleteFolderReversible(") &&
                delegate.contains("captureDeleted(UndoTable.IMPORTED_FOLDERS") &&
                delegate.contains("captureDeletedByIds(UndoTable.MEDIA_ITEMS") &&
                delegate.contains("captureDeletedByIds(UndoTable.MEDIA_TAGS") &&
                delegate.contains("captureResumeLedgerChanges(") &&
                delegate.contains("UndoSnapshotKind.IMPORTED_FOLDER_ASSOCIATIONS"),
        )
    }

    @Test
    fun network_history_store_defers_shared_preferences_parse_until_first_access() {
        val store = codeOf("ui/home/NetworkMediaHistoryStore.kt")
        assertTrue(
            "SharedPreferencesNetworkMediaHistoryStore 必须经 AppPreferences 惰性封装并保留测试注入构造",
            store.contains("AppPreferences(context, PREFERENCES_NAME, TAG)") &&
                store.contains("internal constructor(") &&
                store.contains("preferences: AppPreferences"),
        )
        assertFalse(
            "不得直接调用 getSharedPreferences",
            store.contains("getSharedPreferences("),
        )
        val dialog = codeOf("ui/home/NetworkMediaDialog.kt")
        assertTrue(
            "历史首次加载必须在 Dispatchers.IO 中调用 load",
            dialog.contains("withContext(Dispatchers.IO)") && dialog.contains("historyStore.load()"),
        )
    }

    @Test
    fun network_history_row_actions_use_app_icon_buttons_with_hints_and_control_gap() {
        val dialog = codeOf("ui/home/NetworkMediaDialog.kt")
        val start = dialog.indexOf("private fun NetworkMediaHistoryActions(")
        assertTrue("找不到 NetworkMediaHistoryActions", start >= 0)
        val actions = dialog.substring(start)
        assertTrue(
            "历史行相邻图标操作按钮间距必须为 AppSpacing.controlGap (8dp)",
            actions.contains("horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap)"),
        )
        assertTrue(
            "编辑/收藏/删除三个图标按钮迁移到 AppIconButton 并带必填 hint",
            Regex("""AppIconButton\(""").findAll(actions).count() == 3 &&
                actions.contains("hint = editLabel") &&
                actions.contains("hint = favoriteLabel") &&
                actions.contains("hint = removeLabel") &&
                !actions.contains("AppFocusIconButton"),
        )
    }

    @Test
    fun home_settings_launch_marks_app_initiated_external_intent() {
        val home = codeOf("ui/home/HomeScreen.kt")
        val start = home.indexOf("private fun Context.openAppSettings()")
        assertTrue("找不到 openAppSettings", start >= 0)
        val block = home.substring(start)
        assertTrue(
            "系统设置 Intent 必须叠加 FLAG_ACTIVITY_NO_USER_ACTION 并经单向启动守卫（suppressPause = false）打开，不抑制后台暂停",
            block.contains("markAppInitiatedExternalIntent(") &&
                block.contains("launchAppInitiatedExternalActivity(suppressPause = false) { startActivity(intent) }"),
        )
        assertFalse(
            "不得使用默认 suppressPause = true 重载启动系统设置",
            Regex("""launchAppInitiatedExternalActivity\s*\{""").containsMatchIn(block),
        )
        assertFalse(
            "不得直接裸调用 startActivity 启动外部 Activity",
            block.contains("startActivity(\n        Intent("),
        )
        assertFalse(
            "HomeScreen 任何外部启动都不得回落默认抑制后台暂停的重载",
            Regex("""launchAppInitiatedExternalActivity\s*\{""").containsMatchIn(home),
        )
    }

    @Test
    fun edit_url_error_waits_for_blur_or_submit_and_clears_on_input() {
        val dialog = codeOf("ui/home/NetworkMediaDialog.kt")
        val editStart = dialog.indexOf("editingEntry?.let { original ->")
        assertTrue("找不到编辑弹窗区块", editStart >= 0)
        val edit = dialog.substring(editStart)
        assertTrue(
            "编辑弹窗链接错误仅在失焦或提交尝试后展示，输入过程不立即报错",
            edit.contains("var showEditUrlError by rememberSaveable(original.url) { mutableStateOf(false) }") &&
                edit.contains("var editUrlTouched by remember(original.url) { mutableStateOf(false) }") &&
                edit.contains("val editUrlError = if (showEditUrlError)") &&
                edit.contains("showEditUrlError = false"),
        )
        assertTrue(
            "编辑框失焦时经 touched 标记显示错误，重新聚焦记录 touched",
            edit.contains("if (state.isFocused) {\n                                    editUrlTouched = true\n                                } else if (editUrlTouched) {\n                                    showEditUrlError = true\n                                }"),
        )
        assertTrue(
            "提交/保存尝试时对非法链接显示错误并回焦输入框",
            edit.contains("if (!canSaveEdit) {\n                showEditUrlError = true\n                requestFocusOrFallback(editUrlFocusRequester)"),
        )
        assertTrue(
            "保存按钮仍按实时校验禁用，错误槽与 liveRegion 保留",
            edit.contains("val canSaveEdit = editUrl.isNotBlank() && editUrlValidation == null") &&
                edit.contains("enabled = canSaveEdit") &&
                edit.contains("if (editUrlError != null || editError != null)") &&
                edit.contains("errorMessage = editError ?: editUrlError"),
        )
    }

    @Test
    fun url_field_error_is_announced_via_polite_live_region() {
        val dialog = codeOf("ui/home/NetworkMediaDialog.kt")
        assertTrue(
            "主链接输入框存在错误时必须声明 polite liveRegion 播报失焦校验失败原因",
            dialog.contains("if (errorMessage != null)") &&
                dialog.contains("Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }") &&
                dialog.contains("isError = errorMessage != null") &&
                dialog.contains("errorMessage = errorMessage"),
        )
        assertTrue(
            "编辑弹窗链接错误同样经 polite liveRegion 播报并接入 errorMessage 错误槽",
            dialog.contains("if (editUrlError != null || editError != null)") &&
                dialog.contains("errorMessage = editError ?: editUrlError"),
        )
        assertFalse(
            "历史行不得再使用行内 FontWeight 覆盖",
            dialog.contains("FontWeight"),
        )
    }

    @Test
    fun folder_removal_and_merge_confirmation_counts_include_hidden_items() {
        val dialogs = codeOf("ui/home/HomeDialogs.kt")
        val deleteStart = dialogs.indexOf("internal fun DeleteFolderDialog(")
        val deleteEnd = dialogs.indexOf("internal fun RenameFolderDialog(", deleteStart)
        assertTrue("找不到 DeleteFolderDialog", deleteStart >= 0 && deleteEnd > deleteStart)
        val deleteBlock = dialogs.substring(deleteStart, deleteEnd)
        assertTrue(
            "移除确认媒体数必须取 FolderSummary.mediaCount（含隐藏条目）",
            deleteBlock.contains("val mediaCount = summary.mediaCount"),
        )
        assertFalse(
            "移除确认不得再只统计可见视频与音频数",
            deleteBlock.contains("summary.videoCount + summary.audioCount"),
        )
        assertTrue(
            "数量为 0 时确认按钮回退通用移除文件夹文案，避免显示「移除 0 项」",
            deleteBlock.contains("R.string.home_remove_folder_confirm"),
        )
        val confirmSheet = codeOf("ui/components/AppConfirmSheet.kt")
        assertTrue(
            "移除文件夹确认必须走 AppConfirmSheet 破坏性确认（组件按 texts.title 声明 paneTitle），不得继续使用 AppAlertDialog",
            deleteBlock.contains("AppConfirmSheet(") &&
                deleteBlock.contains("AppConfirmSheetTexts(") &&
                deleteBlock.contains("R.string.home_delete_folder_dialog_title") &&
                deleteBlock.contains("AppConfirmSheetOptions(destructive = true)") &&
                !deleteBlock.contains("AppAlertDialog(") &&
                confirmSheet.contains("modifier = modifier.semantics { paneTitle = texts.title }"),
        )
        val home = codeOf("ui/home/HomeScreen.kt")
        val homeSource = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/home/HomeScreen.kt" }
            .readText(Charsets.UTF_8)
        val focusReturnBlocks = KotlinSourceScanner.callBlocks(homeSource, "rememberFocusReturnOnDismiss")
        assertTrue(
            "移除文件夹确认弹层关闭后经同一个 rememberFocusReturnOnDismiss 调用块归还触发控件焦点",
            focusReturnBlocks.any { block ->
                block.text.contains("visible = pendingDelete != null") &&
                    block.text.contains("restoreRequester = folderDialogTriggerRequester ?: folderDialogFallbackFocusRequester")
            },
        )
        assertTrue(
            "合并确认媒体数必须汇总 mediaCount 以包含隐藏条目",
            home.contains("val mediaCount = folders.sumOf { it.mediaCount }"),
        )
        assertFalse(
            "合并确认不得再按可见视频与音频计数汇总",
            home.contains("folders.sumOf { it.videoCount + it.audioCount }"),
        )
        val viewModel = codeOf("ui/home/HomeViewModel.kt")
        assertTrue(
            "HomeViewModel 必须合并隐藏条目流并计入文件夹 mediaCount",
            viewModel.contains("repository.observeHiddenItems()") &&
                viewModel.contains("mediaCount = folderItems.size + hiddenByFolder[folder.id].orEmpty().size"),
        )
    }

    @Test
    fun home_cards_and_network_history_rows_use_shared_focus_ring() {
        val rails = codeOf("ui/home/HomeRails.kt")
        val favoriteStart = rails.indexOf("internal fun FavoriteCard(")
        val recentStart = rails.indexOf("internal fun RecentCard(", favoriteStart)
        val railsEnd = rails.indexOf("private fun homeFavoriteLocationLabel(", recentStart)
        assertTrue("找不到 FavoriteCard/RecentCard", favoriteStart >= 0 && recentStart > favoriteStart && railsEnd > recentStart)
        listOf(
            "FavoriteCard" to rails.substring(favoriteStart, recentStart),
            "RecentCard" to rails.substring(recentStart, railsEnd),
        ).forEach { (name, block) ->
            assertTrue("$name 必须共享 MutableInteractionSource", block.contains("MutableInteractionSource()"))
            assertTrue(
                "$name 必须经 rememberAppFocusIndication 按 AppRadii.card 绘制焦点环",
                block.contains("rememberAppFocusIndication(cornerRadius = AppRadii.card, drawPressOverlay = true)"),
            )
            assertTrue(
                "$name clickable 必须使用共享 interactionSource 与焦点环 indication",
                block.contains("interactionSource = interactionSource") &&
                    block.contains("indication = focusIndication"),
            )
            assertTrue(
                "$name 必须保留 Role.Button 与 onClickLabel 语义并接入 TAP 触觉",
                block.contains("role = Role.Button") &&
                    block.contains("onClickLabel = playLabel") &&
                    block.contains("appHaptic(HapticTier.TAP)"),
            )
        }
        val dialog = codeOf("ui/home/NetworkMediaDialog.kt")
        val infoStart = dialog.indexOf("private fun NetworkMediaHistoryInfo(")
        val infoEnd = dialog.indexOf("private fun NetworkMediaHistoryActions(", infoStart)
        assertTrue("找不到 NetworkMediaHistoryInfo", infoStart >= 0 && infoEnd > infoStart)
        val info = dialog.substring(infoStart, infoEnd)
        assertTrue(
            "历史行主点击区必须接入共享焦点环",
            info.contains("MutableInteractionSource()") &&
                info.contains("rememberAppFocusIndication(cornerRadius = AppRadii.control, drawPressOverlay = true)") &&
                info.contains("interactionSource = interactionSource") &&
                info.contains("indication = focusIndication"),
        )
        assertTrue(
            "历史行必须保留 Role.Button/onClickLabel、48dp 热区与 TAP 触觉",
            info.contains("role = Role.Button") &&
                info.contains("onClickLabel = playLabel") &&
                info.contains("heightIn(min = AppSize.TouchTarget)") &&
                info.contains("haptics.perform(HapticTier.TAP)"),
        )
    }

    @Test
    fun focus_managers_are_read_inside_bottom_sheet_and_dialog_content() {
        val dialogs = codeOf("ui/home/HomeDialogs.kt")
        val renameStart = dialogs.indexOf("internal fun RenameFolderDialog(")
        val renameEnd = dialogs.indexOf("internal fun FolderOrganizeConfirmDialog(", renameStart)
        assertTrue("找不到 RenameFolderDialog", renameStart >= 0 && renameEnd > renameStart)
        val rename = dialogs.substring(renameStart, renameEnd)
        val alertIndex = rename.indexOf("AppAlertDialog(")
        val textSlotIndex = rename.indexOf("text = {", alertIndex)
        val focusManagerIndex = rename.indexOf("LocalFocusManager.current")
        assertTrue(
            "重命名弹窗必须在 AppAlertDialog 内容 lambda 内读取 LocalFocusManager",
            alertIndex >= 0 && textSlotIndex > alertIndex && focusManagerIndex > textSlotIndex,
        )
        val dialog = codeOf("ui/home/NetworkMediaDialog.kt")
        val sheetIndex = dialog.indexOf("AppBottomSheet(")
        val editStart = dialog.indexOf("editingEntry?.let { original ->")
        assertTrue("找不到 AppBottomSheet 与编辑弹窗", sheetIndex >= 0 && editStart > sheetIndex)
        assertFalse(
            "网络媒体弹层外层不得读取父窗口 LocalFocusManager",
            dialog.substring(0, sheetIndex).contains("LocalFocusManager.current"),
        )
        val sheetBlock = dialog.substring(sheetIndex, editStart)
        assertTrue(
            "AppBottomSheet 内容 lambda 内必须读取弹层自身 LocalFocusManager",
            sheetBlock.contains("val focusManager = LocalFocusManager.current"),
        )
        val editBlock = dialog.substring(editStart)
        val editAlertIndex = editBlock.indexOf("AppAlertDialog(")
        val editTextIndex = editBlock.indexOf("text = {", editAlertIndex)
        val editFocusIndex = editBlock.indexOf("LocalFocusManager.current")
        assertTrue(
            "编辑弹窗必须在 AppAlertDialog 内容 lambda 内读取弹窗自身 LocalFocusManager",
            editAlertIndex >= 0 && editTextIndex > editAlertIndex && editFocusIndex > editTextIndex,
        )
    }

    @Test
    fun network_play_submission_is_guarded_and_cancelled_on_dismiss() {
        val dialog = codeOf("ui/home/NetworkMediaDialog.kt")
        assertTrue(
            "提交中状态必须存在于弹层内",
            dialog.contains("var submitting by remember { mutableStateOf(false) }"),
        )
        assertTrue(
            "playUrl 与 submit 入口必须校验 submitting 防止双击重复派发",
            dialog.contains("if (checked == null && !submitting)") &&
                dialog.contains("if (entriesLoaded && !submitting)"),
        )
        assertTrue(
            "Play 按钮提交中必须禁用并显示加载态",
            dialog.contains("enabled = entriesLoaded && !submitting") &&
                dialog.contains("loading = submitting"),
        )
        assertTrue(
            "提交协程必须经 LAZY Job 持有并在弹层关闭、隐藏或组合销毁时取消",
            dialog.contains("CoroutineStart.LAZY") &&
                dialog.contains("DisposableEffect(Unit)") &&
                dialog.contains("playJob?.cancel()") &&
                dialog.contains("if (playJob === coroutineContext[Job])") &&
                Regex("""playJob\?\.cancel\(\)""").findAll(dialog).count() >= 4,
        )
        assertTrue(
            "弹层 onDismissRequest 必须先取消提交任务",
            dialog.substring(dialog.indexOf("AppBottomSheet("))
                .substringBefore("val focusManager = LocalFocusManager.current")
                .contains("playJob?.cancel()"),
        )
        val playStart = dialog.indexOf("val playUrl:")
        val playEnd = dialog.indexOf("LaunchedEffect(visible)", playStart)
        assertTrue("找不到 playUrl 区块", playStart >= 0 && playEnd > playStart)
        val playBlock = dialog.substring(playStart, playEnd)
        val ensureIndex = playBlock.indexOf("ensureActive()")
        val onPlayIndex = playBlock.indexOf("onPlay(entry)")
        assertTrue(
            "写盘后必须 ensureActive 再执行 onPlay 跳转，划掉弹层后不再跳转",
            ensureIndex >= 0 && onPlayIndex > ensureIndex,
        )
        assertTrue(
            "写盘失败回滚与全局提示必须保留",
            playBlock.contains("persistHistory(updatedEntries, false)") &&
                playBlock.contains("if (!persistResult.saved)") &&
                playBlock.contains("R.string.home_network_save_failed") &&
                playBlock.contains("AppNoticeBus.post("),
        )
    }
}
