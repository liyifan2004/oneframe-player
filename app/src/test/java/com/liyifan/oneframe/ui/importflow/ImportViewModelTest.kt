/*
[INPUT]: 依赖 JUnit 4、java.io.File、test/testing.KotlinSourceScanner、同包 ImportUiState/ImportError/ImportProgress/ImportViewModel 纯规则（withImportRunning/withImportCancelled/importProgressFraction/importNoticeTone/importNoticeId/shouldShowImportBottomBar/shouldShowImportTopBarRefresh）/ImportPermissionStateStore/permissionRequestOutcome/PermissionRequestOutcome/loadPermanentlyDeniedSafely、ui.notice.AppNoticeTone、data.ImportTaskState、domain（MediaFolderTree/MediaCandidate/MediaType）
[OUTPUT]: 导出 ImportViewModelTest（ImportUiState 派生状态、强制重扫启动决策、导入完成/进行中/取消终态归约与错误模型、导入进度比例、底栏与顶栏刷新显示规则、通知文案语气与去重 id、权限申请结果判定纯规则、永久拒绝安全读取、权限状态与进度取消经 ViewModel 接线源码门禁）
[POS]: ui/importflow 导入状态模型的 JVM 单元测试。ImportViewModel 构造依赖 android.app.Application 与静态 MediaStoreScanner.scan(ContentResolver)，在无 Android 运行时/Robolectric 的 JVM 单测中无法实例化；本测试覆盖其 UiState 派生逻辑与全部可测纯规则、权限申请前后快照判定（受限访问一律重扫）与永久拒绝安全读取，并以源码门禁锁定权限状态不在组合期读 SharedPreferences、导入任务进度/取消经 ViewModel 接线，浏览状态编解码与恢复由 ImportBrowseStateCodecTest/ImportBrowseRestorePolicyTest 覆盖。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.importflow

import com.liyifan.oneframe.data.ImportTaskState
import com.liyifan.oneframe.domain.ImportFolderTreeNode
import com.liyifan.oneframe.domain.ImportSummary
import com.liyifan.oneframe.domain.MediaCandidate
import com.liyifan.oneframe.domain.MediaFolderTree
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.notice.AppNoticeTone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ImportViewModelTest {
    private val root = MediaFolderTree.build(
        listOf(
            candidate("Movies", "ep1.mp4", 1_000L),
            candidate("Movies", "ep2.mkv", 2_000L),
            candidate("Movies/Season", "ep3.mp4", 4_000L),
            candidate("Music", "song.mp3", 500L, MediaType.AUDIO),
        ),
    )

    @Test
    fun resolves_current_node_from_root_and_returns_null_for_missing_directory() {
        val atSeason = ImportUiState(root = root, currentPath = "Movies/Season")
        assertEquals("Movies/Season", atSeason.currentNode?.path)
        assertEquals("Season", atSeason.currentNode?.name)
        assertEquals(1, atSeason.currentNode?.recursiveMediaCount)

        val atMissing = ImportUiState(root = root, currentPath = "Missing/Dir")
        assertNull(atMissing.currentNode)

        assertNull(ImportUiState().currentNode)
    }

    @Test
    fun search_activity_follows_trimmed_query() {
        assertFalse(ImportUiState(root = root, searchQuery = "").isSearchActive)
        assertFalse(ImportUiState(root = root, searchQuery = "   ").isSearchActive)
        assertEquals(true, ImportUiState(root = root, searchQuery = " ep ").isSearchActive)
    }

    @Test
    fun selected_counts_and_size_normalize_nested_folders() {
        val nested = ImportUiState(
            root = root,
            selectedPaths = setOf("Movies", "Movies/Season", "/Music/"),
        )
        assertEquals(2, nested.selectedFolderCount)
        assertEquals(4, nested.selectedMediaCount)
        assertEquals(7_500L, nested.selectedTotalSizeBytes)

        val seasonAndMusic = ImportUiState(
            root = root,
            selectedPaths = setOf("Movies/Season", "Music"),
        )
        assertEquals(2, seasonAndMusic.selectedFolderCount)
        assertEquals(2, seasonAndMusic.selectedMediaCount)
        assertEquals(4_500L, seasonAndMusic.selectedTotalSizeBytes)

        val deduplicated = ImportUiState(
            root = root,
            selectedPaths = setOf("Music", "/Music/", "Music"),
        )
        assertEquals(1, deduplicated.selectedFolderCount)
        assertEquals(1, deduplicated.selectedMediaCount)
        assertEquals(500L, deduplicated.selectedTotalSizeBytes)
    }

    @Test
    fun empty_selection_and_missing_root_or_paths_yield_zero_preview() {
        val emptySelection = ImportUiState(root = root)
        assertEquals(0, emptySelection.selectedFolderCount)
        assertEquals(0, emptySelection.selectedMediaCount)
        assertEquals(0L, emptySelection.selectedTotalSizeBytes)

        val missingPath = ImportUiState(root = root, selectedPaths = setOf("Deleted"))
        assertEquals(1, missingPath.selectedFolderCount)
        assertEquals(0, missingPath.selectedMediaCount)
        assertEquals(0L, missingPath.selectedTotalSizeBytes)

        val noRoot = ImportUiState(selectedPaths = setOf("Movies"))
        assertEquals(0, noRoot.selectedMediaCount)
        assertEquals(0L, noRoot.selectedTotalSizeBytes)
    }

    @Test
    fun error_model_preserves_optional_detail() {
        assertEquals(ImportError.ScanFailed(null), ImportError.ScanFailed(null))
        assertEquals(ImportError.ScanFailed("denied"), ImportError.ScanFailed("denied"))
        assertEquals(ImportError.ImportFailed(null), ImportError.ImportFailed(null))
        assertEquals(ImportError.ImportFailed("io"), ImportError.ImportFailed("io"))
    }

    @Test
    fun force_rescan_during_initial_scan_restarts_instead_of_being_dropped() {
        assertEquals(
            ScanStartDecision.RESTART,
            decideScanStart(isImporting = false, isLoading = true, hasRoot = false, force = true),
        )
        assertEquals(
            ScanStartDecision.IGNORE,
            decideScanStart(isImporting = false, isLoading = true, hasRoot = false, force = false),
        )
        assertEquals(
            ScanStartDecision.IGNORE,
            decideScanStart(isImporting = false, isLoading = false, hasRoot = true, force = false),
        )
        assertEquals(
            ScanStartDecision.START,
            decideScanStart(isImporting = false, isLoading = false, hasRoot = true, force = true),
        )
        assertEquals(
            ScanStartDecision.IGNORE,
            decideScanStart(isImporting = true, isLoading = false, hasRoot = false, force = true),
        )
    }

    @Test
    fun import_completion_is_observable_for_current_composition_and_notice_when_left() {
        val summary = ImportSummary(
            foldersImported = 1,
            foldersReused = 0,
            filesImported = 3,
            filesSkipped = 0,
        )
        val inSession = ImportUiState(isImporting = true).withImportSucceeded(
            summary = summary,
            sourcePaths = setOf("Movies"),
            returnToCaller = true,
        )
        assertEquals(false, inSession.isImporting)
        assertEquals(ImportCompletion(summary, listOf("Movies")), inSession.completedImportResult)
        assertNull(inSession.pendingNotice)

        val leftPage = ImportUiState(isImporting = true).withImportSucceeded(
            summary = summary,
            sourcePaths = setOf("Movies"),
            returnToCaller = false,
        )
        assertEquals(ImportNotice.Succeeded(summary), leftPage.pendingNotice)
        assertNull(leftPage.completedImportResult)

        val failedInSession = ImportUiState(isImporting = true).withImportFailed(
            detail = "io",
            returnToCaller = true,
        )
        assertEquals(ImportError.ImportFailed("io"), failedInSession.errorMessage)
        assertNull(failedInSession.pendingNotice)

        val failedLeft = ImportUiState(isImporting = true).withImportFailed(
            detail = "io",
            returnToCaller = false,
        )
        assertEquals(ImportNotice.Failed("io"), failedLeft.pendingNotice)
        assertNull(failedLeft.errorMessage)
    }

    @Test
    fun import_task_state_maps_terminal_states_to_notices_only() {
        val summary = ImportSummary(
            foldersImported = 1,
            foldersReused = 0,
            filesImported = 2,
            filesSkipped = 1,
        )
        assertNull(importTaskStateNotice(ImportTaskState.Idle))
        assertNull(importTaskStateNotice(ImportTaskState.Running()))
        assertEquals(
            ImportNotice.Succeeded(summary),
            importTaskStateNotice(ImportTaskState.Succeeded(summary, setOf("Movies"))),
        )
        assertEquals(
            ImportNotice.Failed("io"),
            importTaskStateNotice(ImportTaskState.Failed("io")),
        )
    }

    @Test
    fun permission_request_outcome_rescans_limited_access_and_hints_only_when_full_access_unchanged() {
        val limited = PermissionSnapshot(granted = true, limited = true, permissionStates = listOf(false, false, true))
        val full = PermissionSnapshot(granted = true, limited = false, permissionStates = listOf(true, true, false))
        val deniedSnapshot = PermissionSnapshot(granted = false, limited = true, permissionStates = listOf(false, false, false))
        assertEquals(
            "Android 14 部分授权再次选择更多视频后快照可能完全不变，仍必须强制重扫",
            PermissionRequestOutcome.RESCAN,
            permissionRequestOutcome(previous = limited, current = limited, permanentlyDenied = false),
        )
        assertEquals(
            "此前受限访问、本次变为完整授权时也必须重扫",
            PermissionRequestOutcome.RESCAN,
            permissionRequestOutcome(previous = limited, current = full, permanentlyDenied = false),
        )
        assertEquals(
            "完整授权且快照完全不变才是 NO_CHANGE",
            PermissionRequestOutcome.NO_CHANGE,
            permissionRequestOutcome(previous = full, current = full, permanentlyDenied = false),
        )
        assertEquals(
            "从完整授权退为受限访问时也必须重扫",
            PermissionRequestOutcome.RESCAN,
            permissionRequestOutcome(previous = full, current = limited, permanentlyDenied = false),
        )
        assertEquals(
            PermissionRequestOutcome.RESCAN,
            permissionRequestOutcome(
                previous = limited,
                current = limited.copy(permissionStates = listOf(false, true, true)),
                permanentlyDenied = false,
            ),
        )
        assertEquals(
            PermissionRequestOutcome.RESCAN,
            permissionRequestOutcome(
                previous = limited,
                current = full.copy(permissionStates = listOf(true, true, false)),
                permanentlyDenied = false,
            ),
        )
        assertEquals(
            PermissionRequestOutcome.RESCAN,
            permissionRequestOutcome(
                previous = PermissionSnapshot(granted = false, limited = true, permissionStates = listOf(false, false, false)),
                current = limited,
                permanentlyDenied = false,
            ),
        )
        assertEquals(
            PermissionRequestOutcome.DENIED,
            permissionRequestOutcome(previous = deniedSnapshot, current = deniedSnapshot, permanentlyDenied = false),
        )
        assertEquals(
            PermissionRequestOutcome.PERMANENTLY_DENIED,
            permissionRequestOutcome(previous = deniedSnapshot, current = deniedSnapshot, permanentlyDenied = true),
        )
    }

    @Test
    fun permanently_denied_state_loads_safely_with_false_default_on_failure() {
        val store = object : ImportPermissionStateStore {
            var denied = true
            var failure: RuntimeException? = null
            override fun loadPermanentlyDenied(): Boolean {
                failure?.let { throw it }
                return denied
            }

            override fun savePermanentlyDenied(denied: Boolean) = Unit
        }
        assertTrue(loadPermanentlyDeniedSafely(store))
        store.denied = false
        assertFalse(loadPermanentlyDeniedSafely(store))
        store.failure = IllegalStateException("disk unavailable")
        assertFalse(loadPermanentlyDeniedSafely(store))
    }

    @Test
    fun permission_state_is_loaded_through_viewmodel_io_not_composition_disk_read() {
        val workingDir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        val mainJavaDir = KotlinSourceScanner.resolveMainJavaDir(workingDir)
        val sources = KotlinSourceScanner.kotlinSources(mainJavaDir).associateBy {
            KotlinSourceScanner.relativePath(it, mainJavaDir)
        }
        val screen = KotlinSourceScanner.importScreenSource(mainJavaDir, mask = true)
        assertFalse(
            "导入页组合期不得直接 getSharedPreferences 读盘",
            screen.contains("getSharedPreferences"),
        )
        assertFalse(
            "导入页组合期不得同步 getBoolean 读取永久拒绝标记",
            screen.contains("getBoolean"),
        )
        assertTrue(
            "ImportRoute 必须从 ViewModel 收集永久拒绝状态并消费异步加载结果",
            screen.contains("viewModel.permanentlyDenied.collectAsStateWithLifecycle()"),
        )
        assertTrue(
            "权限选择器返回必须经 permissionRequestOutcome 比较授权变化并对无变化给出提示",
            screen.contains("permissionRequestOutcome(") &&
                screen.contains("PermissionRequestOutcome.NO_CHANGE") &&
                screen.contains("R.string.import_permission_no_change_message") &&
                screen.contains("viewModel.setPermanentlyDenied("),
        )
        assertTrue(
            "RESCAN 分支必须强制重扫候选媒体以纳入部分授权新增视频",
            screen.contains("PermissionRequestOutcome.RESCAN ->") &&
                screen.contains("viewModel.loadCandidates(force = true)"),
        )
        val viewModel = KotlinSourceScanner.maskNonCode(
            sources.getValue("ui/importflow/ImportViewModel.kt").readText(),
        )
        assertTrue(
            "ImportViewModel 接入后台导入 Running 进度与 Cancelled 终态并请求取消导入",
            viewModel.contains("is ImportTaskState.Running ->") &&
                viewModel.contains("withImportRunning(") &&
                viewModel.contains("ImportTaskState.Cancelled ->") &&
                viewModel.contains("withImportCancelled()") &&
                viewModel.contains("repository.cancelImportFolders()"),
        )
        assertTrue(
            "ImportViewModel 必须注入权限状态存储并在 ioDispatcher 异步加载与保存",
            viewModel.contains("permissionStateStore: ImportPermissionStateStore") &&
                viewModel.contains("loadPermanentlyDeniedSafely(permissionStateStore)") &&
                viewModel.contains("withContext(ioDispatcher)") &&
                viewModel.contains("permissionStateStore.savePermanentlyDenied(denied)") &&
                viewModel.contains("val permanentlyDenied: StateFlow<Boolean>"),
        )
    }

    @Test
    fun import_progress_reductions_and_fractions_clamp_bounds() {
        assertEquals(0f, importProgressFraction(completedFolders = 0, totalFolders = 0), 0.0001f)
        assertEquals(0f, importProgressFraction(completedFolders = 2, totalFolders = -1), 0.0001f)
        assertEquals(0.5f, importProgressFraction(completedFolders = 2, totalFolders = 4), 0.0001f)
        assertEquals(1f, importProgressFraction(completedFolders = 9, totalFolders = 4), 0.0001f)
        assertEquals(0f, importProgressFraction(completedFolders = -3, totalFolders = 4), 0.0001f)
        assertEquals(0.25f, ImportProgress(completedFolders = 1, totalFolders = 4).fraction, 0.0001f)

        val running = ImportUiState(isImporting = false, errorMessage = ImportError.ScanFailed("old"))
            .withImportRunning(ImportProgress(completedFolders = 1, totalFolders = 4))
        assertTrue(running.isImporting)
        assertNull(running.errorMessage)
        assertEquals(ImportProgress(1, 4), running.importProgress)

        val cancelled = running.copy(selectedPaths = setOf("Movies")).withImportCancelled()
        assertFalse(cancelled.isImporting)
        assertNull(cancelled.importProgress)
        assertNull(cancelled.errorMessage)
        assertEquals(setOf("Movies"), cancelled.selectedPaths)
        assertEquals(ImportNotice.ImportCancelled, cancelled.pendingNotice)
    }

    @Test
    fun import_notice_tone_and_ids_are_stable_per_notice_kind() {
        val summary = ImportSummary(
            foldersImported = 1,
            foldersReused = 0,
            filesImported = 2,
            filesSkipped = 0,
        )
        val notices = listOf(
            ImportNotice.Succeeded(summary),
            ImportNotice.Failed("io"),
            ImportNotice.DroppedSelections(2),
            ImportNotice.ScanCancelled,
            ImportNotice.ImportCancelled,
        )
        assertEquals(
            listOf(
                AppNoticeTone.NEUTRAL,
                AppNoticeTone.DANGER,
                AppNoticeTone.NEUTRAL,
                AppNoticeTone.NEUTRAL,
                AppNoticeTone.NEUTRAL,
            ),
            notices.map(::importNoticeTone),
        )
        val ids = notices.map(::importNoticeId)
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.all { it.startsWith("import-notice-") })
        assertEquals(ImportNotice.ImportCancelled, importTaskStateNotice(ImportTaskState.Cancelled))
    }

    @Test
    fun bottom_bar_and_top_bar_refresh_visibility_rules() {
        assertTrue(shouldShowImportBottomBar(hasMedia = true, folderCount = 2, isLoading = false))
        assertFalse(shouldShowImportBottomBar(hasMedia = false, folderCount = 2, isLoading = false))
        assertFalse(shouldShowImportBottomBar(hasMedia = true, folderCount = 0, isLoading = false))
        assertFalse(shouldShowImportBottomBar(hasMedia = true, folderCount = 2, isLoading = true))

        assertTrue(
            shouldShowImportTopBarRefresh(
                hasMedia = true,
                isLoading = false,
                isImporting = false,
                scanFailed = false,
            ),
        )
        assertFalse(shouldShowImportTopBarRefresh(hasMedia = false, isLoading = false, isImporting = false, scanFailed = false))
        assertFalse(shouldShowImportTopBarRefresh(hasMedia = true, isLoading = true, isImporting = false, scanFailed = false))
        assertFalse(shouldShowImportTopBarRefresh(hasMedia = true, isLoading = false, isImporting = true, scanFailed = false))
        assertFalse(shouldShowImportTopBarRefresh(hasMedia = true, isLoading = false, isImporting = false, scanFailed = true))
    }

    @Test
    fun initial_focus_key_prefers_loading_error_cancel_empty_over_content() {
        assertEquals("loading-cancel", focusKey(ImportUiState(isLoading = true)))
        assertNull(focusKey(ImportUiState(isImporting = true), hasMedia = false, importingWithoutTree = true))
        assertEquals("error", focusKey(ImportUiState(errorMessage = ImportError.ScanFailed(detail = null)), hasMedia = false))
        assertEquals("cancelled", focusKey(ImportUiState(scanCancelled = true), hasMedia = false))
        assertEquals("empty", focusKey(ImportUiState(root = null), hasMedia = false))
        assertNull(focusKey(ImportUiState(root = rootNode, currentPath = "Movies"), searchExpanded = true))
        assertNull(
            focusKey(
                ImportUiState(
                    root = rootNode,
                    currentPath = "Movies",
                    searchQuery = "movie",
                    searchResultsVisible = true,
                ),
            ),
        )
        assertEquals("content:Movies", focusKey(ImportUiState(root = rootNode, currentPath = "Movies")))
    }

    @Test
    fun search_button_focus_restore_and_permission_level_follow_input_rules() {
        assertTrue(shouldRestoreImportSearchButtonFocus(true, true, false, true))
        assertFalse(shouldRestoreImportSearchButtonFocus(false, true, false, true))
        assertFalse(shouldRestoreImportSearchButtonFocus(true, false, false, true))
        assertFalse(shouldRestoreImportSearchButtonFocus(true, true, true, true))
        assertFalse(shouldRestoreImportSearchButtonFocus(true, true, false, false))
        assertEquals(2, importPermissionLevel(hasPermission = true, limitedAccess = false))
        assertEquals(1, importPermissionLevel(hasPermission = true, limitedAccess = true))
        assertEquals(0, importPermissionLevel(hasPermission = false, limitedAccess = false))
    }

    @Test
    fun route_search_state_and_content_actions_expose_backing_values() {
        var expanded = false
        var autoFocus = false
        val search = ImportRouteSearchState(
            readExpanded = { expanded },
            writeExpanded = { expanded = it },
            readAutoFocus = { autoFocus },
            writeAutoFocus = { autoFocus = it },
        )
        assertFalse(search.searchExpanded)
        search.searchExpanded = true
        assertTrue(expanded)
        assertFalse(search.searchAutoFocus)
        search.searchAutoFocus = true
        assertTrue(autoFocus)

        val actions = ImportContentActions(
            onBack = {},
            onNavigateUp = {},
            onRefresh = {},
            onCancelScan = {},
            onCancelImport = {},
            onOpenSettings = {},
            onRequestMoreAccess = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchQueryChange = {},
            onClearSearch = {},
            onSubmitSearch = {},
            onEnterDirectory = {},
            onToggleSelection = {},
            onImportClick = {},
        )
        val input = ImportContentInput(
            uiState = ImportUiState(),
            limitedAccess = false,
            searchExpanded = false,
            searchAutoFocus = false,
            onSearchAutoFocusHandled = {},
            actions = actions,
        )
        assertEquals(actions, input.actions)
        assertFalse(input.searchExpanded)
    }

    private fun focusKey(
        uiState: ImportUiState,
        hasMedia: Boolean = true,
        importingWithoutTree: Boolean = false,
        searchExpanded: Boolean = false,
    ): String? = resolveImportInitialFocusKey(uiState, hasMedia, importingWithoutTree, searchExpanded)

    private val rootNode: ImportFolderTreeNode = ImportFolderTreeNode(
        path = "",
        name = "Internal storage",
        directMedia = emptyList(),
        children = emptyList(),
        recursiveMediaCount = 1,
    )

    private fun candidate(
        directoryPath: String,
        fileName: String,
        sizeBytes: Long,
        mediaType: MediaType = MediaType.VIDEO,
    ): MediaCandidate = MediaCandidate(
        uri = "content://media/$directoryPath/$fileName",
        fileName = fileName,
        title = fileName.substringBeforeLast('.'),
        directoryPath = directoryPath,
        mediaType = mediaType,
        durationMs = 1_000L,
        sizeBytes = sizeBytes,
        dateModifiedMs = 0L,
    )
}
