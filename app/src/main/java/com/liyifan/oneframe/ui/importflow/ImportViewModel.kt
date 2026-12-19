/*
[INPUT]: 依赖 android.app.Application、androidx.lifecycle（ViewModel、SavedStateHandle）、kotlinx.coroutines（含 Dispatchers.IO/withContext/CompletableDeferred/Channel/Job 等）；依赖 data.MediaRepository、MediaStoreScanner、ImportTaskState；依赖 domain.MediaFolderTree、ImportSelectionPreviewPolicy、FolderTreeSearchPolicy、ImportFolderTreeNode、ImportSummary、MediaScanProgress、MediaScanProgressPolicy；依赖 util.AppLog、util.withAppLocale；依赖同包 ImportBrowseState、ImportBrowseRestorePolicy、ImportBrowseStateStore、SharedPreferencesImportBrowseStateStore、ImportPermissionStateStore、SharedPreferencesImportPermissionStateStore、loadPermanentlyDeniedSafely
[OUTPUT]: 导出 ImportViewModel（含 permanentlyDenied StateFlow 与 setPermanentlyDenied、cancelImport）、ImportUiState（含 searchQuery、searchResultsVisible、selectedTotalSizeBytes、importedSourcePaths、importProgress、pendingNotice、completedImportResult、scanCancelled 与 scanProgress）、ImportProgress（已完成文件夹数 / 总数与 fraction）、ImportCompletion、withImportSucceeded/withImportFailed/withImportRunning/withImportCancelled/decideScanStart/importProgressFraction 纯规则、ImportNotice（Succeeded / Failed / DroppedSelections / ScanCancelled / ImportCancelled）、removeImportedSelection 纯函数与 ImportFolderTreeNode 视图派生值
[POS]: ui/importflow 的状态持有者。构造注入 ImportPermissionStateStore 并在 ioDispatcher 异步读取永久拒绝标记（首帧安全默认 false，用户写入后不被晚到读盘覆盖），避免导入页组合期主线程读 SharedPreferences；扫描本机媒体经 application.withAppLocale() 读取当前语言根目录名构建文件夹树并维护当前路径、搜索词、互不嵌套选择与已导入路径集合；搜索词写入 SavedStateHandle 支持进程重建；进入或返回目录时清空搜索词并显示目录列表；首次扫描或任意刷新经 restoreWithReport 恢复浏览状态，失效选择数量写入 pendingNotice 供全局提示通道展示；MediaStore 扫描在 ioDispatcher，扫描进度经 onProgress 回调写入 scanProgress（仅当前代际生效），MediaFolderTree.build、浏览状态恢复与 MediaFolderTree.planImport 在注入 computationDispatcher 执行；loadCandidates(force) 在已有目录树时跳过重复扫描、force 为 true 才强制刷新，可经 cancelScan 取消并写入 ScanCancelled 提示与 scanCancelled 标记；导入由应用级作用域执行并观察 ImportTaskState：Running 写入 importProgress，Succeeded 仅移除已导入路径并按是否本页会话返回 completedImportResult 或 pendingNotice，Failed 写入内联错误或 pendingNotice，Cancelled 清空导入状态并写 ImportCancelled 提示；cancelImport 经 repository.cancelImportFolders 请求取消；toggleSelection 选中状态变化时静默清除旧 ImportFailed 瞬时错误；loadCandidates(force) 在扫描中取消重启并增加代际防过期回写。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.importflow

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.ImportTaskState
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.data.MediaStoreScanner
import com.liyifan.oneframe.domain.FolderTreeSearchPolicy
import com.liyifan.oneframe.domain.ImportFolderTreeNode
import com.liyifan.oneframe.domain.ImportSelectionPreviewPolicy
import com.liyifan.oneframe.domain.ImportSummary
import com.liyifan.oneframe.domain.MediaFolderTree
import com.liyifan.oneframe.domain.MediaScanProgress
import com.liyifan.oneframe.domain.MediaScanProgressPolicy
import com.liyifan.oneframe.util.AppLog
import com.liyifan.oneframe.util.withAppLocale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 导入页错误模型；detail 保留异常原始信息，null 表示未知错误，由页面按当前语言渲染模板。 */
sealed interface ImportError {
    data class ScanFailed(val detail: String?) : ImportError

    data class ImportFailed(val detail: String?) : ImportError
}

/** 离开页面后由外部作用域完成的导入结果通知；页面经全局提示通道展示后消费。 */
sealed interface ImportNotice {
    data class Succeeded(val summary: ImportSummary) : ImportNotice

    data class Failed(val detail: String?) : ImportNotice

    /** 恢复上次浏览状态时失效的已选路径数量。 */
    data class DroppedSelections(val count: Int) : ImportNotice

    /** 用户主动取消扫描后的提示。 */
    data object ScanCancelled : ImportNotice

    /** 用户主动取消导入后的提示（导入事务已整体回滚）。 */
    data object ImportCancelled : ImportNotice
}

/** 导入进度：已完成文件夹数与待处理文件夹总数（不含空文件夹）。 */
data class ImportProgress(
    val completedFolders: Int = 0,
    val totalFolders: Int = 0,
) {
    val fraction: Float
        get() = importProgressFraction(completedFolders = completedFolders, totalFolders = totalFolders)
}

/** 导入进度比例纯规则：总数非正返回 0，已完成数夹取到 [0, totalFolders]。 */
internal fun importProgressFraction(completedFolders: Int, totalFolders: Int): Float {
    if (totalFolders <= 0) return 0f
    return completedFolders.coerceIn(0, totalFolders).toFloat() / totalFolders.toFloat()
}

/** 导入成功终态：由当前 ImportRoute 组合消费并携带来源路径返回首页显示汇总。 */
data class ImportCompletion(
    val summary: ImportSummary,
    val sourcePaths: List<String>,
)

/** 导入窗口内完成结果的可见状态归约：同一会话返回调用方，否则写一次性待展示通知。 */
internal fun ImportUiState.withImportSucceeded(
    summary: ImportSummary,
    sourcePaths: Set<String>,
    returnToCaller: Boolean,
): ImportUiState = copy(
    isImporting = false,
    importProgress = null,
    errorMessage = null,
    completedImportResult = if (returnToCaller) {
        ImportCompletion(summary = summary, sourcePaths = sourcePaths.toList())
    } else {
        completedImportResult
    },
    pendingNotice = if (returnToCaller) this.pendingNotice else ImportNotice.Succeeded(summary),
)

/** 导入失败结果归约：同一会话展示内联错误，否则写一次性通知。 */
internal fun ImportUiState.withImportFailed(
    detail: String?,
    returnToCaller: Boolean,
): ImportUiState = if (returnToCaller) {
    copy(
        isImporting = false,
        importProgress = null,
        errorMessage = ImportError.ImportFailed(detail = detail),
    )
} else {
    copy(
        isImporting = false,
        importProgress = null,
        pendingNotice = ImportNotice.Failed(detail = detail),
    )
}

/** 导入进行中状态归约：更新进度并清除旧错误。 */
internal fun ImportUiState.withImportRunning(progress: ImportProgress): ImportUiState = copy(
    isImporting = true,
    importProgress = progress,
    errorMessage = null,
)

/** 导入取消状态归约：结束导入态并写入一次性取消提示，保留当前选择。 */
internal fun ImportUiState.withImportCancelled(): ImportUiState = copy(
    isImporting = false,
    importProgress = null,
    errorMessage = null,
    pendingNotice = ImportNotice.ImportCancelled,
)

internal enum class ScanStartDecision {
    IGNORE,
    START,
    RESTART,
}

/** 扫描启动决策：导入中忽略；扫描中仅 force 取消重启；已有目录树时仅 force 重扫。 */
internal fun decideScanStart(
    isImporting: Boolean,
    isLoading: Boolean,
    hasRoot: Boolean,
    force: Boolean,
): ScanStartDecision = when {
    isImporting -> ScanStartDecision.IGNORE
    isLoading -> if (force) ScanStartDecision.RESTART else ScanStartDecision.IGNORE
    !force && hasRoot -> ScanStartDecision.IGNORE
    else -> ScanStartDecision.START
}

/** 导入成功后从已选集合移除已导入来源路径，保留未导入的新选择。 */
internal fun removeImportedSelection(
    selectedPaths: Set<String>,
    importedSourcePaths: Set<String>,
): Set<String> {
    val imported = MediaFolderTree.normalizeSelection(importedSourcePaths)
    return selectedPaths
        .map { path -> MediaFolderTree.normalizeSelection(setOf(path)).single() }
        .filterNot { path -> path in imported }
        .toSet()
}

data class ImportUiState(
    val isLoading: Boolean = false,
    val root: ImportFolderTreeNode? = null,
    val currentPath: String = "",
    val searchQuery: String = "",
    /** 进入/返回目录时保留搜索词但暂时隐藏搜索结果；输入变更或提交搜索后恢复。 */
    val searchResultsVisible: Boolean = true,
    val selectedPaths: Set<String> = emptySet(),
    val importedSourcePaths: Set<String> = emptySet(),
    val isImporting: Boolean = false,
    val errorMessage: ImportError? = null,
    val pendingNotice: ImportNotice? = null,
    /** 本页面会话内导入成功的可观察终态；配置重建后由当前 ImportRoute 消费并返回首页。 */
    val completedImportResult: ImportCompletion? = null,
    /** 首次扫描被用户取消且尚未生成目录树时为 true，用于区分「已取消」与「没有媒体文件」。 */
    val scanCancelled: Boolean = false,
    /** 扫描进行中的阶段与已读取数量；未扫描或扫描结束时为 null。 */
    val scanProgress: MediaScanProgress? = null,
    /** 导入进行中的已完成文件夹数与总数；未导入时为 null。 */
    val importProgress: ImportProgress? = null,
) {
    val currentNode: ImportFolderTreeNode?
        get() = root?.let { MediaFolderTree.findNode(it, currentPath) }

    val isSearchActive: Boolean
        get() = FolderTreeSearchPolicy.isSearchActive(searchQuery)

    val isSearchResultsShown: Boolean
        get() = isSearchActive && searchResultsVisible

    val selectedFolderCount: Int
        get() = MediaFolderTree.normalizeSelection(selectedPaths).size

    val selectedMediaCount: Int
        get() = root?.let { MediaFolderTree.countMediaInSubtree(it, selectedPaths) } ?: 0

    val selectedTotalSizeBytes: Long
        get() = root?.let { ImportSelectionPreviewPolicy.totalSelectedSizeBytes(it, selectedPaths) } ?: 0L
}

class ImportViewModel(
    private val application: Application,
    private val repository: MediaRepository,
    private val browseStateStore: ImportBrowseStateStore =
        SharedPreferencesImportBrowseStateStore(application),
    private val permissionStateStore: ImportPermissionStateStore =
        SharedPreferencesImportPermissionStateStore(application),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val computationDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val savedStateHandle: SavedStateHandle? = null,
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        ImportUiState(
            searchQuery = savedStateHandle?.get<String>(STATE_SEARCH_QUERY).orEmpty(),
        ),
    )
    val uiState: StateFlow<ImportUiState> = _uiState.asStateFlow()
    private val _permanentlyDenied = MutableStateFlow(false)
    val permanentlyDenied: StateFlow<Boolean> = _permanentlyDenied.asStateFlow()
    private var permissionDeniedTouched: Boolean = false
    private var loadJob: Job? = null
    private var importRequestInFlight: Boolean = false
    private var returnToCallerOnCompletion: Boolean = false
    private var scanGeneration: Long = 0L

    private val restoredBrowseState = CompletableDeferred<ImportBrowseState>()
    private var pendingRestoredState: ImportBrowseState = ImportBrowseState()
    private var pendingRestoredStateModified: Boolean = false
    private var hasRestoredBrowseState: Boolean = false
    private data class PendingBrowseSave(
        val currentPath: String,
        val selectedPaths: Set<String>,
    )
    private var pendingBrowseSave: PendingBrowseSave? = null
    private var browseSaveJob: Job? = null

    init {
        viewModelScope.launch {
            val loaded = withContext(ioDispatcher) {
                runCatching { browseStateStore.load() }.getOrElse { ImportBrowseState() }
            }
            if (!hasRestoredBrowseState && !pendingRestoredStateModified) {
                pendingRestoredState = loaded
            }
            restoredBrowseState.complete(loaded)
        }
        viewModelScope.launch {
            val stored = withContext(ioDispatcher) {
                loadPermanentlyDeniedSafely(permissionStateStore)
            }
            if (!permissionDeniedTouched) {
                _permanentlyDenied.value = stored
            }
        }
        viewModelScope.launch {
            repository.observeFolders().collect { folders ->
                val sourcePaths = folders.map { it.sourcePath }.toSet()
                _uiState.update { it.copy(importedSourcePaths = sourcePaths) }
            }
        }
        viewModelScope.launch {
            repository.importTaskState.collect { taskState -> handleImportTaskState(taskState) }
        }
    }

    /** 更新并持久化永久拒绝标记；相同值不重复写盘，保存经 ioDispatcher 执行。 */
    fun setPermanentlyDenied(denied: Boolean) {
        permissionDeniedTouched = true
        if (_permanentlyDenied.value == denied) return
        _permanentlyDenied.value = denied
        viewModelScope.launch {
            withContext(ioDispatcher) {
                runCatching { permissionStateStore.savePermanentlyDenied(denied) }
            }
        }
    }

    fun loadCandidates(force: Boolean = false) {
        val state = _uiState.value
        when (
            decideScanStart(
                isImporting = state.isImporting,
                isLoading = state.isLoading,
                hasRoot = state.root != null,
                force = force,
            )
        ) {
            ScanStartDecision.IGNORE -> return
            ScanStartDecision.RESTART -> {
                loadJob?.cancel()
                loadJob = null
            }
            ScanStartDecision.START -> Unit
        }
        val generation = ++scanGeneration
        _uiState.update {
            it.copy(
                isLoading = true,
                errorMessage = null,
                scanCancelled = false,
                scanProgress = MediaScanProgressPolicy.initial(),
            )
        }
        loadJob = viewModelScope.launch {
            try {
                val loadedBrowseState = restoredBrowseState.await()
                val candidates = withContext(ioDispatcher) {
                    MediaStoreScanner.scan(application.contentResolver) { progress ->
                        if (generation == scanGeneration) {
                            _uiState.update { it.copy(scanProgress = progress) }
                        }
                    }
                }
                val rootName = application.withAppLocale()
                    .getString(R.string.home_internal_storage)
                val root = withContext(computationDispatcher) {
                    MediaFolderTree.build(
                        candidates = candidates,
                        rootName = rootName,
                    )
                }
                val restoredOnFirstScan = if (hasRestoredBrowseState) {
                    null
                } else {
                    hasRestoredBrowseState = true
                    if (pendingRestoredStateModified) pendingRestoredState else loadedBrowseState
                }
                val currentState = _uiState.value
                val seed = restoredOnFirstScan ?: ImportBrowseState(
                    currentPath = currentState.currentPath,
                    selectedPaths = currentState.selectedPaths,
                )
                val report = withContext(computationDispatcher) {
                    ImportBrowseRestorePolicy.restoreWithReport(seed, root)
                }
                val restored = report.state
                if (generation != scanGeneration) return@launch
                val droppedNotice = if (report.droppedSelectionCount > 0) {
                    ImportNotice.DroppedSelections(report.droppedSelectionCount)
                } else {
                    null
                }
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        root = root,
                        currentPath = restored.currentPath,
                        selectedPaths = restored.selectedPaths,
                        pendingNotice = state.pendingNotice ?: droppedNotice,
                        scanCancelled = false,
                        scanProgress = null,
                    )
                }
                pendingRestoredState = ImportBrowseState()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                AppLog.failure("Import", "loadCandidates", error)
                if (generation != scanGeneration) return@launch
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        errorMessage = ImportError.ScanFailed(detail = error.message),
                        scanCancelled = false,
                        scanProgress = null,
                    )
                }
            }
        }
    }

    /** 取消正在进行的扫描并保留已有目录树；未在扫描时忽略。 */
    fun cancelScan() {
        if (!_uiState.value.isLoading) return
        scanGeneration++
        loadJob?.cancel()
        loadJob = null
        _uiState.update {
            it.copy(
                isLoading = false,
                pendingNotice = ImportNotice.ScanCancelled,
                scanCancelled = true,
                scanProgress = null,
            )
        }
    }

    /** 请求取消正在进行的导入；事务整体回滚后由 ImportTaskState.Cancelled 归约界面状态。 */
    fun cancelImport() {
        if (!_uiState.value.isImporting) return
        if (!repository.cancelImportFolders()) {
            AppLog.w("Import", "取消导入未生效：当前没有运行中的导入任务")
        }
    }

    /** 进入目录时清空搜索词并显示目录列表，避免旧关键词与隐藏结果残留。 */
    fun enterDirectory(path: String) {
        if (_uiState.value.isImporting) return
        val root = _uiState.value.root ?: return
        val node = MediaFolderTree.findNode(root, path) ?: return
        _uiState.update {
            it.copy(
                currentPath = node.path,
                searchQuery = "",
                searchResultsVisible = true,
            )
        }
        savedStateHandle?.set(STATE_SEARCH_QUERY, "")
        persistBrowseState()
    }

    /** 返回上一级系统目录；已在存储根目录时返回 false。同步清空搜索词。 */
    fun navigateUp(): Boolean {
        val current = _uiState.value.currentPath
        if (current.isEmpty()) return false
        _uiState.update {
            it.copy(
                currentPath = MediaFolderTree.parentDirectory(current),
                searchQuery = "",
                searchResultsVisible = true,
            )
        }
        savedStateHandle?.set(STATE_SEARCH_QUERY, "")
        persistBrowseState()
        return true
    }

    fun setSearchQuery(query: String) {
        if (_uiState.value.isImporting) return
        _uiState.update { it.copy(searchQuery = query, searchResultsVisible = true) }
        savedStateHandle?.set(STATE_SEARCH_QUERY, query)
    }

    /** 保留搜索词重新显示搜索结果（目录切换后按键盘搜索或点击搜索时调用）。 */
    fun showSearchResults() {
        if (_uiState.value.isImporting) return
        if (!_uiState.value.isSearchActive) return
        _uiState.update { it.copy(searchResultsVisible = true) }
    }

    fun clearSearch() {
        _uiState.update { it.copy(searchQuery = "", searchResultsVisible = true) }
        savedStateHandle?.set(STATE_SEARCH_QUERY, "")
    }

    fun toggleSelection(path: String) {
        if (_uiState.value.isImporting) return
        val root = _uiState.value.root ?: return
        val normalized = MediaFolderTree.normalizePath(path)
        if (MediaFolderTree.findNode(root, normalized) == null) return
        _uiState.update { state ->
            val baseState = if (state.errorMessage is ImportError.ImportFailed) {
                state.copy(errorMessage = null)
            } else {
                state
            }
            val selected = MediaFolderTree.normalizeSelection(baseState.selectedPaths)
            when {
                normalized in selected -> baseState.copy(selectedPaths = selected - normalized)
                MediaFolderTree.isCoveredBySelectedAncestor(normalized, selected) -> baseState
                else -> {
                    val remaining = selected.filterNot { MediaFolderTree.isSameOrDescendant(it, normalized) }
                    baseState.copy(selectedPaths = (remaining + normalized).toSet())
                }
            }
        }
        persistBrowseState()
    }

    fun importSelected() {
        val state = _uiState.value
        val root = state.root ?: return
        if (state.isImporting || importRequestInFlight) return
        importRequestInFlight = true
        viewModelScope.launch {
            try {
                val plans = withContext(computationDispatcher) {
                    MediaFolderTree.planImport(root, state.selectedPaths)
                }
                if (plans.isEmpty() || _uiState.value.isImporting) return@launch
                returnToCallerOnCompletion = true
                _uiState.update {
                    it.copy(
                        isImporting = true,
                        errorMessage = null,
                        completedImportResult = null,
                        importProgress = null,
                    )
                }
                if (!repository.startImportFolders(plans)) {
                    returnToCallerOnCompletion = false
                    _uiState.update { it.copy(isImporting = false, importProgress = null) }
                    return@launch
                }
            } finally {
                importRequestInFlight = false
            }
        }
    }

    /** 消费当前组合已处理的导入成功终态。 */
    fun consumeCompletedImportResult() {
        _uiState.update { it.copy(completedImportResult = null) }
    }

    /** 消费已展示的后台导入结果通知。 */
    fun consumeNotice() {
        _uiState.update { it.copy(pendingNotice = null) }
    }

    private fun handleImportTaskState(taskState: ImportTaskState) {
        when (taskState) {
            ImportTaskState.Idle -> Unit
            is ImportTaskState.Running -> _uiState.update { state ->
                state.withImportRunning(
                    ImportProgress(
                        completedFolders = taskState.completedFolders,
                        totalFolders = taskState.totalFolders,
                    ),
                )
            }
            is ImportTaskState.Succeeded -> {
                if (!repository.consumeImportTaskState(taskState)) return
                val returnToCaller = returnToCallerOnCompletion
                returnToCallerOnCompletion = false
                pruneImportedSelection(taskState.sourcePaths)
                _uiState.update { state ->
                    state.withImportSucceeded(
                        summary = taskState.summary,
                        sourcePaths = taskState.sourcePaths,
                        returnToCaller = returnToCaller,
                    )
                }
                if (!returnToCaller && _uiState.value.root == null) loadCandidates()
            }
            is ImportTaskState.Failed -> {
                if (!repository.consumeImportTaskState(taskState)) return
                val returnToCaller = returnToCallerOnCompletion
                returnToCallerOnCompletion = false
                _uiState.update { state ->
                    state.withImportFailed(
                        detail = taskState.detail,
                        returnToCaller = returnToCaller,
                    )
                }
                if (!returnToCaller && _uiState.value.root == null) loadCandidates()
            }
            ImportTaskState.Cancelled -> {
                if (!repository.consumeImportTaskState(taskState)) return
                returnToCallerOnCompletion = false
                _uiState.update { state -> state.withImportCancelled() }
                if (_uiState.value.root == null) loadCandidates()
            }
        }
    }

    /** 导入成功后从当前选择与待恢复选择中移除已导入路径；扫描恢复前先更新待恢复快照。 */
    private fun pruneImportedSelection(importedSourcePaths: Set<String>) {
        if (importedSourcePaths.isEmpty()) return
        if (!hasRestoredBrowseState) {
            val updated = pendingRestoredState.copy(
                selectedPaths = removeImportedSelection(pendingRestoredState.selectedPaths, importedSourcePaths),
            )
            pendingRestoredState = updated
            pendingRestoredStateModified = true
            viewModelScope.launch {
                withContext(ioDispatcher) {
                    runCatching { browseStateStore.save(updated) }
                }
            }
            return
        }
        _uiState.update {
            it.copy(selectedPaths = removeImportedSelection(it.selectedPaths, importedSourcePaths))
        }
        persistBrowseState()
    }

    /** 只记录最新待保存快照；规范化、编码与 SharedPreferences 写入在 IO 线程按最后一次状态合并执行。 */
    private fun persistBrowseState() {
        val state = _uiState.value
        pendingBrowseSave = PendingBrowseSave(
            currentPath = state.currentPath,
            selectedPaths = state.selectedPaths.toSet(),
        )
        if (browseSaveJob?.isActive == true) return
        browseSaveJob = viewModelScope.launch {
            while (true) {
                val snapshot = pendingBrowseSave ?: break
                pendingBrowseSave = null
                withContext(ioDispatcher) {
                    val browseState = ImportBrowseState(
                        currentPath = snapshot.currentPath,
                        selectedPaths = MediaFolderTree.normalizeSelection(snapshot.selectedPaths),
                    )
                    runCatching { browseStateStore.save(browseState) }
                }
            }
        }
    }

    companion object {
        fun factory(
            application: Application,
            repository: MediaRepository,
            savedStateHandle: SavedStateHandle? = null,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                ImportViewModel(
                    application = application,
                    repository = repository,
                    savedStateHandle = savedStateHandle,
                )
            }
        }

        private const val STATE_SEARCH_QUERY = "import_search_query"
    }
}
