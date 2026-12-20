/*
[INPUT]: 依赖 android.app.Application、android.content（ComponentCallbacks、Context、ContentResolver）、android.content.res.Configuration、androidx.annotation.StringRes、androidx.lifecycle.ViewModel/ViewModelProvider、kotlinx.coroutines（Dispatchers、flow 操作符与 catch/flatMapLatest/first）、R.string 的 home_* 与 folder_alias_error_* 字符串资源；依赖 data（MediaRepository、FolderRenameResult、RemovedFolderSnapshot、ImportedFolderEntity、MediaItemEntity、MediaStoreScanResult、MediaStoreScanner）与 data.undo（UndoRepository、UndoTable）；依赖 domain 的媒体类型、继续观看、目录树、排序、首页库、重扫、别名策略与导入汇总类型；依赖 ui.components（AppUiMessage、AppUiUndoAction、UiActionResult、launchUiAction、runUiAction、resolveText）；依赖 ui.importflow.MediaPermissions 判断扫描前媒体权限；依赖 util.AppLog 记录写操作失败、util.withAppLocale 按当前应用语言读取根目录与未命名文件夹名
[OUTPUT]: 导出 HomeViewModel、HomeUiState（Loading/Ready/Error）、FolderSummary（含封面条目与含隐藏媒体的 mediaCount）、ContinueCardState、HomeUndoAction（RESTORE_FOLDER）、HomeMessage（资源 ID、参数、可撤销标记、撤销动作、可空复数 quantity、直出文本、去设置标记与可撤销文件夹目标 undoFolderId）与 HomeMessage.toUiMessage() 统一消息薄映射、RescanUiState（scanningFolderId 与 HomeMessage 结果 message）、renamingFolderId 及 consumeRescanMessage/cancelRescan/retryLoad/undoRemovedFolder(folderId)；文件内 internal 导出 folderRenameResultMessage、rescanResultMessage、rescanRequiresMissingPermission 与 HomeMessage.resolveText（经共享模型解析）；构造支持注入根目录名与未命名文件夹回退名提供者（工厂提供经 withAppLocale() 按当前语言实时读取的 lambda）与可撤销仓库，语言切换由 notifyAppLanguageChanged() 与注册到 Application 的 ComponentCallbacks 触发重订阅刷新
[POS]: ui/home 的状态持有者。合并观察导入文件夹、全部可见媒体条目、收藏条目与隐藏媒体条目并在后台计算汇总（FolderSummary.mediaCount 统计含隐藏条目的全部条目数）、分组、最近播放、收藏与继续观看卡片，流异常映射为 Error 状态并可经 retryLoad 重订阅；HomeMessage 经 toUiMessage 映射到共享 AppUiMessage 并保留直出文本、复数参数与撤销动作；全部一次性写库动作经共享 launchUiAction/runUiAction 统一取消重抛、AppLog 失败记录、忙碌/在途在 finally 释放与消息映射；deleteFolder 成功后按 folderId 保存返回的 RemovedFolderSnapshot 到撤销快照表并以携带 undoFolderId 的可撤销消息提供恢复入口（失败写失败消息并去重），undoRemovedFolder(folderId) 按 id 取出对应快照经 repository.restoreRemovedFolderResult 先原子写回外挂关联再事务恢复目录/条目/标签，外挂关联写回失败写 home_delete_folder_restore_association_failed、数据库失败写 home_delete_folder_restore_failed，失败均记录 AppLog；clearRecentlyPlayed 对重复请求去重，在 UndoRepository.perform 单事务内按已播放媒体 id 以 captureUpdated 捕获整行前像并调用 repository.clearRecentlyPlayed 清空 lastPlayedAt，撤销提示由全局提示宿主经撤销仓库记录展示，无撤销仓库时回退直接清空并写成功消息，失败写入 home_clear_recently_played_failed 提示并记录 AppLog；renameFolder 失败仅经回调在弹窗内展示，成功才写入消息；rescanFolder 校验权限后按目标文件夹已有媒体类型与扫描结果中被拒绝的媒体类型判断分类权限缺失（Android 13+ 单类型授权不误报无媒体/已是最新），在 IO 线程扫描、同一时间只运行一个可取消的扫描任务并在安全检查点响应取消，终态消息与扫描状态清理经 launchUiAction finally 按代际一致提交；merge 走 mergeGroupIntoParentReversible，成功反馈交给撤销基座仅页面提示失败与无可整理内容，expand 结果经资源化 HomeMessage 反馈；暴露后台导入任务状态与终态消费入口供首页监听，重扫缺少权限消息携带「去设置」操作标记。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.home

import android.app.Application
import android.content.ComponentCallbacks
import android.content.ContentResolver
import android.content.Context
import android.content.res.Configuration
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.FolderRenameResult
import com.liyifan.oneframe.data.ImportTaskState
import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.data.MediaStoreScanResult
import com.liyifan.oneframe.data.MediaStoreScanner
import com.liyifan.oneframe.data.RemovedFolderSnapshot
import com.liyifan.oneframe.data.RestoreRemovedFolderResult
import com.liyifan.oneframe.data.undo.UndoRepository
import com.liyifan.oneframe.data.undo.UndoTable
import com.liyifan.oneframe.domain.ContinueCandidate
import com.liyifan.oneframe.domain.ContinueWatchingPolicy
import com.liyifan.oneframe.domain.ExistingMediaIdentity
import com.liyifan.oneframe.domain.FolderAliasError
import com.liyifan.oneframe.domain.FolderAliasPolicy
import com.liyifan.oneframe.domain.FolderRescanPolicy
import com.liyifan.oneframe.domain.HomeLibraryPolicy
import com.liyifan.oneframe.domain.HomePlayedKey
import com.liyifan.oneframe.domain.ImportSummary
import com.liyifan.oneframe.domain.ImportedFolderOrganizationPolicy
import com.liyifan.oneframe.domain.MediaFolderTree
import com.liyifan.oneframe.domain.MediaScanProgress
import com.liyifan.oneframe.domain.MediaScanProgressPolicy
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.NaturalOrder
import com.liyifan.oneframe.domain.RelativeFolderTree
import com.liyifan.oneframe.ui.components.AppUiMessage
import com.liyifan.oneframe.ui.components.AppUiUndoAction
import com.liyifan.oneframe.ui.components.launchUiAction
import com.liyifan.oneframe.ui.components.resolveText
import com.liyifan.oneframe.ui.components.runUiAction
import com.liyifan.oneframe.ui.importflow.MediaPermissions
import com.liyifan.oneframe.util.AppLog
import com.liyifan.oneframe.util.withAppLocale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

data class FolderSummary(
    val folder: ImportedFolderEntity,
    val videoCount: Int,
    val audioCount: Int,
    val subfolderCount: Int,
    val totalSizeBytes: Long,
    val coverItems: List<MediaItemEntity>,
    /** 文件夹全部条目数（含隐藏媒体），供移除与合并确认计数避免遗漏隐藏记录。 */
    val mediaCount: Int = videoCount + audioCount,
)

data class FolderGroupSummary(
    val parentPath: String,
    val title: String,
    val folders: List<FolderSummary>,
)

data class ContinueCardState(
    val primaryItem: MediaItemEntity,
    val nextItem: MediaItemEntity?,
    val isResume: Boolean,
    val lastPlayedItem: MediaItemEntity,
)

sealed interface HomeUiState {
    data object Loading : HomeUiState
    data object Error : HomeUiState
    data class Ready(
        val folders: List<FolderSummary>,
        val folderGroups: List<FolderGroupSummary> = emptyList(),
        val continueCard: ContinueCardState?,
        val recentlyPlayed: List<MediaItemEntity>,
        val favorites: List<MediaItemEntity>,
        val totalMediaCount: Int,
    ) : HomeUiState
}

/** 文件夹级操作撤销提示的动作类型：恢复已移除文件夹。 */
enum class HomeUndoAction {
    RESTORE_FOLDER,
}

/** 首页一次性提示与重命名错误消息；resId 与 args 交由页面按当前语言解析文案。 */
data class HomeMessage(
    val resId: Int = 0,
    val args: List<Any> = emptyList(),
    /** 为 true 时全局提示提供「撤销」操作，具体回调由 undoAction 决定。 */
    val undoable: Boolean = false,
    /** 非空时按复数资源解析，数值用于选择单复数形式。 */
    val quantity: Int? = null,
    /** 非空时直接作为全局提示文案，用于跨模块已格式化的导入结果通知。 */
    val rawText: String? = null,
    /** 为 true 时全局提示提供「去设置」操作，打开本应用系统设置页。 */
    val openSettingsAction: Boolean = false,
    /** 可撤销消息对应的撤销动作。 */
    val undoAction: HomeUndoAction = HomeUndoAction.RESTORE_FOLDER,
    /** 撤销恢复文件夹时按 folderId 定向取快照，避免旧提示条恢复错对象。 */
    val undoFolderId: Long? = null,
)

/** 首页消息到统一一次性消息模型的薄映射：保留直出文本、复数参数与撤销动作。 */
internal fun HomeMessage.toUiMessage(): AppUiMessage {
    val action = if (undoable) {
        AppUiUndoAction.of(kind = undoAction.name, id = undoFolderId)
    } else {
        null
    }
    val directText = rawText
    return if (directText != null) {
        AppUiMessage(text = directText, undoAction = action)
    } else {
        AppUiMessage(
            resId = resId,
            args = args,
            quantity = quantity,
            undoAction = action,
        )
    }
}

/** 按当前 Context 语言解析 HomeMessage 文案。 */
internal fun HomeMessage.resolveText(context: Context): String = toUiMessage().resolveText(context)

/** 重新扫描状态：scanningFolderId 非空时表示正在扫描该文件夹；scanProgress 为实时扫描进度；message 为待展示一次的结果消息。 */
data class RescanUiState(
    val scanningFolderId: Long? = null,
    val scanProgress: MediaScanProgress? = null,
    val message: HomeMessage? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val repository: MediaRepository,
    private val contentResolver: ContentResolver? = null,
    private val hasMediaPermission: () -> Boolean = { true },
    private val hasMediaTypeAccess: (MediaType) -> Boolean = { true },
    private val scanMediaStore: (suspend ((MediaScanProgress) -> Unit) -> MediaStoreScanResult)? = null,
    private val rootFolderNameProvider: () -> String = { MediaFolderTree.STORAGE_ROOT_NAME },
    private val unnamedFolderNameProvider: () -> String = { FolderAliasPolicy.FALLBACK_NAME },
    private val application: Application? = null,
    private val undoRepository: UndoRepository? = null,
    private val computationDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val rootFolderName: String get() = rootFolderNameProvider()
    private val unnamedFolderName: String get() = unnamedFolderNameProvider()

    private val reloadTrigger = MutableStateFlow(0L)

    private val configurationCallbacks = object : ComponentCallbacks {
        override fun onConfigurationChanged(newConfig: Configuration) {
            notifyAppLanguageChanged()
        }

        override fun onLowMemory() = Unit
    }

    init {
        application?.registerComponentCallbacks(configurationCallbacks)
    }

    override fun onCleared() {
        application?.unregisterComponentCallbacks(configurationCallbacks)
        super.onCleared()
    }

    val uiState: StateFlow<HomeUiState> =
        combine(reloadTrigger, languageRevision) { reload, _ -> reload }.flatMapLatest {
            combine(
                repository.observeFolders(),
                repository.observeAllItems(),
                repository.observeFavorites(),
                repository.observeHiddenItems(),
            ) { folders, items, favorites, hiddenItems ->
                buildReadyState(folders, items, favorites, hiddenItems) as HomeUiState
            }.catch { error ->
                AppLog.failure("Home", "observeLibrary", error)
                emit(HomeUiState.Error)
            }
        }.flowOn(computationDispatcher).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = HomeUiState.Loading,
        )

    /** 重新订阅媒体库 Flow；用于加载失败后的重试。 */
    fun retryLoad() {
        reloadTrigger.update { it + 1 }
    }

    /** 后台导入任务状态镜像，由首页在 RESUMED 期间监听并消费终态，避免离开导入页后无反馈。 */
    val importTaskState: StateFlow<ImportTaskState> = repository.importTaskState

    /** 仅当状态仍等于 expected 时消费后台导入终态，返回是否消费成功。 */
    fun consumeImportTaskState(expected: ImportTaskState): Boolean = repository.consumeImportTaskState(expected)

    /** 复用首页一次性提示消息通道展示已格式化的跨模块通知。 */
    fun showHomeMessage(message: HomeMessage) {
        _rescanState.update { it.copy(message = message) }
    }

    private val _rescanState = MutableStateFlow(RescanUiState())
    val rescanState: StateFlow<RescanUiState> = _rescanState.asStateFlow()

    private val _renamingFolderId = MutableStateFlow<Long?>(null)
    val renamingFolderId: StateFlow<Long?> = _renamingFolderId.asStateFlow()

    private var folderOperationJob: Job? = null
    private var rescanJob: Job? = null
    private var rescanGeneration: Long = 0L
    private val deletingFolderIds = mutableSetOf<Long>()
    private var clearRecentInFlight = false
    private val removedFolderUndoSnapshots = mutableMapOf<Long, RemovedFolderSnapshot>()
    private var undoRemovedFolderInFlight = false

    /** 移除导入文件夹并保存撤销快照；同一文件夹移除进行中时忽略重复请求，成功与失败均写入提示消息。 */
    fun deleteFolder(folderId: Long) {
        if (!deletingFolderIds.add(folderId)) return
        viewModelScope.launchUiAction(
            tag = "Home",
            action = "deleteFolder",
            detail = { "folderId=$folderId" },
            onFailure = {
                _rescanState.update {
                    it.copy(message = HomeMessage(R.string.home_delete_folder_failed))
                }
            },
            onFinally = { deletingFolderIds.remove(folderId) },
        ) {
            val lookup = runUiAction(
                tag = "Home",
                action = "deleteFolder.lookup",
                detail = { "folderId=$folderId" },
            ) {
                repository.getFolderById(folderId)
            }
            val folder = if (lookup.isSuccess) lookup.value else null
            val displayName = folder?.let {
                FolderAliasPolicy.displayName(it.name, it.sourcePath, unnamedFolderName)
            }
            val snapshot = repository.deleteFolder(folderId)
            if (snapshot != null) {
                removedFolderUndoSnapshots[folderId] = snapshot
            }
            val undoable = snapshot != null
            val undoFolderId = if (snapshot != null) folderId else null
            _rescanState.update {
                it.copy(
                    message = if (displayName != null) {
                        HomeMessage(
                            R.string.home_delete_folder_success_format,
                            listOf(displayName),
                            undoable = undoable,
                            undoAction = HomeUndoAction.RESTORE_FOLDER,
                            undoFolderId = undoFolderId,
                        )
                    } else {
                        HomeMessage(
                            R.string.home_delete_folder_success_generic,
                            undoable = undoable,
                            undoAction = HomeUndoAction.RESTORE_FOLDER,
                            undoFolderId = undoFolderId,
                        )
                    },
                )
            }
        }
    }

    /** 按 folderId 撤销对应文件夹移除：取对应快照事务恢复目录、条目、标签与外挂关联；失败记录 AppLog 并按原因提示重试。 */
    fun undoRemovedFolder(folderId: Long) {
        val snapshot = removedFolderUndoSnapshots[folderId] ?: return
        if (undoRemovedFolderInFlight) return
        undoRemovedFolderInFlight = true
        viewModelScope.launchUiAction(
            tag = "Home",
            action = "undoRemovedFolder",
            detail = { "folderId=${snapshot.folder.id}" },
            onSuccess = { result ->
                when (result) {
                    RestoreRemovedFolderResult.SUCCESS -> {
                        removedFolderUndoSnapshots.remove(folderId)
                        val displayName = FolderAliasPolicy.displayName(
                            snapshot.folder.name,
                            snapshot.folder.sourcePath,
                            unnamedFolderName,
                        )
                        _rescanState.update {
                            it.copy(
                                message = if (displayName.isNotBlank()) {
                                    HomeMessage(
                                        R.string.home_delete_folder_restore_success_format,
                                        listOf(displayName),
                                    )
                                } else {
                                    HomeMessage(R.string.home_delete_folder_restore_success_generic)
                                },
                            )
                        }
                    }
                    RestoreRemovedFolderResult.ASSOCIATION_FAILURE -> {
                        AppLog.w("Home", "undoRemovedFolder 外挂关联恢复失败 folderId=${snapshot.folder.id}")
                        _rescanState.update {
                            it.copy(message = HomeMessage(R.string.home_delete_folder_restore_association_failed))
                        }
                    }
                    RestoreRemovedFolderResult.DATABASE_FAILURE -> {
                        AppLog.w("Home", "undoRemovedFolder 恢复失败 folderId=${snapshot.folder.id}")
                        _rescanState.update {
                            it.copy(message = HomeMessage(R.string.home_delete_folder_restore_failed))
                        }
                    }
                }
            },
            onFailure = {
                _rescanState.update {
                    it.copy(message = HomeMessage(R.string.home_delete_folder_restore_failed))
                }
            },
            onFinally = { undoRemovedFolderInFlight = false },
        ) {
            repository.restoreRemovedFolderResult(snapshot)
        }
    }

    /**
     * 重命名导入文件夹在媒体库中的显示名称；成功后文件夹 Flow 自动刷新。
     * 同一时间只允许一个重命名任务；失败结果只经回调在弹窗内展示，成功后写入一次性全局提示消息。
     */
    fun renameFolder(folderId: Long, newName: String, onResult: (HomeMessage?) -> Unit = {}) {
        if (_renamingFolderId.value != null) return
        _renamingFolderId.value = folderId
        viewModelScope.launchUiAction(
            tag = "Home",
            action = "renameFolder",
            detail = { "folderId=$folderId" },
            onSuccess = { error ->
                _renamingFolderId.value = null
                if (error == null) {
                    val normalized = FolderAliasPolicy.normalizeAlias(newName)
                    _rescanState.update {
                        it.copy(
                            message = HomeMessage(
                                R.string.home_rename_success_format,
                                listOf(normalized),
                            ),
                        )
                    }
                }
                onResult(error)
            },
            onFailure = {
                _renamingFolderId.value = null
                onResult(HomeMessage(R.string.home_rename_failed))
            },
            onFinally = { _renamingFolderId.value = null },
        ) {
            folderRenameResultMessage(repository.renameFolder(folderId, newName))
        }
    }

    /** 把同一父级下的已导入文件夹可逆合并归入父级文件夹；成功反馈由撤销基座经全局提示发出，页面仅提示失败与无可整理内容。 */
    fun mergeFoldersIntoParent(parentSourcePath: String) {
        if (folderOperationJob?.isActive == true) return
        folderOperationJob = viewModelScope.launchUiAction(
            tag = "Home",
            action = "mergeFoldersIntoParent",
            onFailure = {
                _rescanState.update {
                    it.copy(message = HomeMessage(R.string.home_folder_operation_failed))
                }
            },
        ) {
            val result = repository.mergeGroupIntoParentReversible(parentSourcePath)
            val message = when {
                !result.success -> HomeMessage(R.string.home_folder_operation_failed)
                result.foldersChanged == 0 -> HomeMessage(R.string.home_folder_operation_empty)
                else -> null
            }
            if (message != null) {
                _rescanState.update { it.copy(message = message) }
            }
        }
    }

    /** 把已导入父文件夹按子目录拆分成多个独立文件夹。 */
    fun expandFolderIntoChildren(folderId: Long) {
        if (folderOperationJob?.isActive == true) return
        folderOperationJob = viewModelScope.launchUiAction(
            tag = "Home",
            action = "expandFolderIntoChildren",
            detail = { "folderId=$folderId" },
            onFailure = {
                _rescanState.update {
                    it.copy(message = HomeMessage(R.string.home_folder_operation_failed))
                }
            },
        ) {
            val lookup = runUiAction(
                tag = "Home",
                action = "expandFolderIntoChildren.lookup",
                detail = { "folderId=$folderId" },
            ) {
                repository.getFolderById(folderId)?.let { folder ->
                    FolderAliasPolicy.displayName(folder.name, folder.sourcePath, unnamedFolderName)
                }.orEmpty()
            }
            val folderName = if (lookup.isSuccess) lookup.value else ""
            val result = repository.expandFolderIntoChildren(folderId)
            val message = when {
                !result.success -> HomeMessage(R.string.home_folder_operation_failed)
                result.foldersChanged == 0 -> HomeMessage(R.string.home_folder_operation_empty)
                folderName.isNotEmpty() -> HomeMessage(
                    R.plurals.home_expand_success_format,
                    listOf(folderName, result.foldersChanged),
                    quantity = result.foldersChanged,
                )
                else -> HomeMessage(
                    R.plurals.home_expand_success_named_fallback_format,
                    listOf(result.foldersChanged),
                    quantity = result.foldersChanged,
                )
            }
            _rescanState.update { it.copy(message = message) }
        }
    }

    /**
     * 清空最近播放记录：在撤销仓库单事务内捕获全部已播放行前像并清空 lastPlayedAt，
     * 撤销提示由全局提示宿主接上；进行中忽略重复请求，失败写入提示消息。
     */
    fun clearRecentlyPlayed() {
        if (clearRecentInFlight) return
        clearRecentInFlight = true
        viewModelScope.launchUiAction(
            tag = "Home",
            action = "clearRecentlyPlayed",
            onFailure = {
                _rescanState.update {
                    it.copy(message = HomeMessage(R.string.home_clear_recently_played_failed))
                }
            },
            onFinally = { clearRecentInFlight = false },
        ) {
            val playedIds = repository.getHistoryIncludingHidden()
                .filter { item -> (item.lastPlayedAt ?: 0L) > 0L }
                .map { item -> item.id }
            val undo = undoRepository
            if (undo == null) {
                repository.clearRecentlyPlayed()
                _rescanState.update {
                    it.copy(
                        message = HomeMessage(
                            resId = R.plurals.home_clear_recent_success_format,
                            args = listOf(playedIds.size),
                            quantity = playedIds.size,
                        ),
                    )
                }
                return@launchUiAction
            }
            if (playedIds.isEmpty()) {
                repository.clearRecentlyPlayed()
                return@launchUiAction
            }
            undo.perform(
                summary = clearRecentSummary(playedIds.size),
                action = CLEAR_RECENT_ACTION,
            ) {
                captureUpdated(UndoTable.MEDIA_ITEMS, playedIds)
                repository.clearRecentlyPlayed()
            }
        }
    }

    /** 按当前应用语言生成清空最近播放提示文案，供撤销提示摘要使用。 */
    private fun clearRecentSummary(clearedCount: Int): String {
        val resources = application?.withAppLocale()?.resources ?: return ""
        return runCatching {
            resources.getQuantityString(
                R.plurals.home_clear_recent_success_format,
                clearedCount,
                clearedCount,
            )
        }.getOrDefault("")
    }

    /** 重新扫描已导入文件夹对应系统目录，增量补充新媒体文件；同一时间只允许一个扫描任务。 */
    fun rescanFolder(folderId: Long) {
        if (_rescanState.value.scanningFolderId != null || rescanJob?.isActive == true) return
        val resolver = contentResolver
        if (resolver == null && scanMediaStore == null) {
            _rescanState.update { it.copy(message = HomeMessage(R.string.home_rescan_failed)) }
            return
        }
        if (!hasMediaPermission()) {
            _rescanState.update {
                it.copy(
                    message = HomeMessage(
                        resId = R.string.home_rescan_permission_required,
                        openSettingsAction = true,
                    ),
                )
            }
            return
        }
        val generation = ++rescanGeneration
        _rescanState.update {
            it.copy(
                scanningFolderId = folderId,
                scanProgress = MediaScanProgressPolicy.initial(),
                message = null,
            )
        }
        var rescanMessage: HomeMessage? = null
        rescanJob = viewModelScope.launchUiAction(
            tag = "Home",
            action = "rescanFolder",
            detail = { "folderId=$folderId" },
            onSuccess = { message -> rescanMessage = message },
            onFailure = { rescanMessage = HomeMessage(R.string.home_rescan_failed) },
            onFinally = {
                if (rescanGeneration == generation) {
                    _rescanState.update { it.copy(scanningFolderId = null, scanProgress = null) }
                    rescanMessage?.let { message ->
                        _rescanState.update { it.copy(message = message) }
                    }
                }
            },
        ) {
            performRescan(folderId, resolver, generation)
        }
    }

    /** 取消正在进行的重新扫描；扫描在后台线程执行，取消后在安全检查点停止且不写入任何结果。 */
    fun cancelRescan() {
        val active = rescanJob?.isActive == true || _rescanState.value.scanningFolderId != null
        if (!active) return
        rescanGeneration++
        rescanJob?.cancel()
        rescanJob = null
        _rescanState.update {
            it.copy(
                scanningFolderId = null,
                scanProgress = null,
                message = HomeMessage(R.string.home_rescan_cancelled),
            )
        }
    }

    /** 消费已展示的重新扫描结果消息。 */
    fun consumeRescanMessage() {
        _rescanState.update { it.copy(message = null) }
    }

    private suspend fun performRescan(
        folderId: Long,
        resolver: ContentResolver?,
        generation: Long,
    ): HomeMessage {
        val folder = repository.getFolderById(folderId)
            ?: return HomeMessage(R.string.home_rescan_folder_missing)
        val existingItems = withContext(ioDispatcher) {
            repository.observeItemsByFolder(folderId).first() +
                repository.observeHiddenItems().first().filter { item -> item.folderId == folderId }
        }
        val existingMediaTypes = existingItems.map { it.mediaType }.toSet()
        coroutineContext.ensureActive()
        if (existingMediaTypes.any { mediaType -> !hasMediaTypeAccess(mediaType) }) {
            return HomeMessage(
                resId = R.string.home_rescan_permission_required,
                openSettingsAction = true,
            )
        }
        val onProgress: (MediaScanProgress) -> Unit = { progress ->
            if (rescanGeneration == generation) {
                _rescanState.update { state ->
                    if (state.scanningFolderId == folderId) {
                        state.copy(scanProgress = progress)
                    } else {
                        state
                    }
                }
            }
        }
        val injectedScanner = scanMediaStore
        val scanResult = withContext(ioDispatcher) {
            if (injectedScanner != null) {
                injectedScanner(onProgress)
            } else {
                MediaStoreScanner.scanWithPermissions(
                    resolver ?: return@withContext MediaStoreScanResult(emptyList()),
                    onProgress = onProgress,
                )
            }
        }
        coroutineContext.ensureActive()
        if (rescanRequiresMissingPermission(existingMediaTypes, scanResult.deniedMediaTypes)) {
            return HomeMessage(
                resId = R.string.home_rescan_permission_required,
                openSettingsAction = true,
            )
        }
        val candidates = scanResult.candidates
        if (repository.getFolderById(folderId) == null) {
            return HomeMessage(R.string.home_rescan_folder_missing)
        }
        val plan = withContext(computationDispatcher) {
            FolderRescanPolicy.buildPlan(
                importedSourcePath = folder.sourcePath,
                importedName = folder.name,
                candidates = candidates,
            )
        }
        if (plan == null && existingItems.isEmpty()) {
            return HomeMessage(R.string.home_rescan_no_media)
        }
        val summary = if (plan != null) {
            repository.importFolders(listOf(plan))
        } else {
            ImportSummary(
                foldersImported = 0,
                foldersReused = 0,
                filesImported = 0,
                filesSkipped = 0,
            )
        }
        val scannedRelativePaths = plan?.items?.mapTo(HashSet()) { item -> item.relativePath }.orEmpty()
        val staleIds = FolderRescanPolicy.staleMediaIds(
            existingItems = existingItems.map { item ->
                ExistingMediaIdentity(id = item.id, relativePath = item.relativePath)
            },
            scannedRelativePaths = scannedRelativePaths,
        )
        val removedCount = removeStaleMedia(folderId, staleIds)
        return rescanResultMessage(summary, removedCount)
    }

    private suspend fun removeStaleMedia(folderId: Long, staleIds: List<Long>): Int {
        if (staleIds.isEmpty()) return 0
        val outcome = runUiAction(
            tag = "Home",
            action = "rescan.removeStale",
            detail = { "folderId=$folderId" },
        ) {
            repository.removeMediaByIds(staleIds).removedCount
        }
        return if (outcome.isSuccess) outcome.value else 0
    }

    private fun buildReadyState(
        folders: List<ImportedFolderEntity>,
        items: List<MediaItemEntity>,
        favorites: List<MediaItemEntity>,
        hiddenItems: List<MediaItemEntity>,
    ): HomeUiState.Ready {
        val itemsByFolder = items.groupBy { it.folderId }
        val hiddenByFolder = hiddenItems.groupBy { it.folderId }
        val summaries = folders.map { folder ->
            val folderItems = itemsByFolder[folder.id].orEmpty()
            val videos = folderItems.filter { it.mediaType == MediaType.VIDEO }
            val coverPool = videos.ifEmpty { folderItems }
            FolderSummary(
                folder = folder,
                videoCount = videos.size,
                audioCount = folderItems.count { it.mediaType == MediaType.AUDIO },
                subfolderCount = RelativeFolderTree.allDirectoryPaths(folderItems.map { it.parentPath }).size,
                totalSizeBytes = folderItems.sumOf { it.sizeBytes },
                coverItems = coverPool
                    .sortedWith { first, second -> NaturalOrder.compare(first.relativePath, second.relativePath) }
                    .take(4),
                mediaCount = folderItems.size + hiddenByFolder[folder.id].orEmpty().size,
            )
        }
        val itemsById = items.associateBy { it.id }
        val continueCard = ContinueWatchingPolicy
            .suggest(items.map { it.toContinueCandidate() })
            ?.let { suggestion ->
                val primary = itemsById[suggestion.primaryItemId] ?: return@let null
                ContinueCardState(
                    primaryItem = primary,
                    nextItem = suggestion.nextItemId?.let { itemsById[it] },
                    isResume = suggestion.primaryIsResume,
                    lastPlayedItem = itemsById[suggestion.lastPlayedItemId] ?: primary,
                )
            }
        val recentlyPlayed = HomeLibraryPolicy
            .recentlyPlayedIds(items.map { HomePlayedKey(id = it.id, lastPlayedAt = it.lastPlayedAt) })
            .mapNotNull { itemsById[it] }
        val folderGroups = ImportedFolderOrganizationPolicy
            .groupIndices(folders.map { it.sourcePath })
            .map { group ->
                FolderGroupSummary(
                    parentPath = group.parentPath,
                    title = ImportedFolderOrganizationPolicy.mergeTargetName(group.parentPath, rootFolderName),
                    folders = group.indices.map { summaries[it] },
                )
            }
        return HomeUiState.Ready(
            folders = summaries,
            folderGroups = folderGroups,
            continueCard = continueCard,
            recentlyPlayed = recentlyPlayed,
            favorites = favorites,
            totalMediaCount = items.size,
        )
    }

    companion object {
        private val languageRevision = MutableStateFlow(0L)

        /** 应用内切换语言后由设置页与系统配置回调触发，让存活的首页 ViewModel 按新语言重建名称。 */
        internal fun notifyAppLanguageChanged() {
            languageRevision.update { it + 1 }
        }

        fun factory(
            repository: MediaRepository,
            undoRepository: UndoRepository? = null,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                HomeViewModel(
                    repository = repository,
                    contentResolver = application?.contentResolver,
                    hasMediaPermission = {
                        application?.let { MediaPermissions.hasPermission(it) } ?: true
                    },
                    hasMediaTypeAccess = { mediaType ->
                        application?.let {
                            MediaPermissions.hasAccessForMediaType(it, mediaType)
                        } ?: true
                    },
                    rootFolderNameProvider = {
                        application?.withAppLocale()?.getString(
                            R.string.home_internal_storage,
                        ) ?: MediaFolderTree.STORAGE_ROOT_NAME
                    },
                    unnamedFolderNameProvider = {
                        application?.withAppLocale()?.getString(
                            R.string.settings_stats_unnamed_folder,
                        ) ?: FolderAliasPolicy.FALLBACK_NAME
                    },
                    application = application,
                    undoRepository = undoRepository,
                )
            }
        }

        private const val CLEAR_RECENT_ACTION = "clear_recently_played"
    }
}

/** 重扫分类权限缺失判定：目标文件夹已有媒体类型或未知类型（空文件夹）命中被拒绝集合时提示缺少权限。 */
internal fun rescanRequiresMissingPermission(
    existingMediaTypes: Set<MediaType>,
    deniedMediaTypes: Set<MediaType>,
): Boolean = deniedMediaTypes.isNotEmpty() &&
    (existingMediaTypes.isEmpty() || existingMediaTypes.any { it in deniedMediaTypes })

/** 将文件夹重命名结果映射为资源消息；成功返回 null。 */
internal fun folderRenameResultMessage(result: FolderRenameResult): HomeMessage? = when (result) {
    FolderRenameResult.Success -> null
    is FolderRenameResult.Invalid -> HomeMessage(
        resId = when (result.error) {
            FolderAliasError.EMPTY -> R.string.folder_alias_error_empty
            FolderAliasError.TOO_LONG -> R.string.folder_alias_error_too_long
            FolderAliasError.INVALID_CHARACTER -> R.string.folder_alias_error_invalid
        },
        args = when (result.error) {
            FolderAliasError.TOO_LONG -> listOf(FolderAliasPolicy.MAX_ALIAS_CODE_POINTS)
            FolderAliasError.EMPTY,
            FolderAliasError.INVALID_CHARACTER,
            -> emptyList()
        },
    )
    FolderRenameResult.NotFound -> HomeMessage(R.string.home_rename_folder_missing)
    FolderRenameResult.Failure -> HomeMessage(R.string.home_rename_failed)
}

/** 根据导入汇总与移除数量生成资源化重新扫描结果；新增与移除均为 0 时提示已是最新。 */
internal fun rescanResultMessage(summary: ImportSummary, removedCount: Int = 0): HomeMessage {
    val added = summary.filesImported.coerceAtLeast(0)
    val removed = removedCount.coerceAtLeast(0)
    return when {
        added > 0 && removed > 0 -> HomeMessage(
            R.plurals.home_rescan_result_added_removed_format,
            listOf(added, removed),
            quantity = added,
        )
        added > 0 -> HomeMessage(
            R.plurals.home_rescan_result_format,
            listOf(added),
            quantity = added,
        )
        removed > 0 -> HomeMessage(
            R.plurals.home_rescan_result_removed_format,
            listOf(removed),
            quantity = removed,
        )
        else -> HomeMessage(R.string.home_rescan_up_to_date)
    }
}

private fun MediaItemEntity.toContinueCandidate(): ContinueCandidate = ContinueCandidate(
    id = id,
    folderId = folderId,
    parentPath = parentPath,
    fileName = fileName,
    mediaType = mediaType.name,
    positionMs = positionMs,
    durationMs = durationMs,
    lastPlayedAtMs = lastPlayedAt,
)
