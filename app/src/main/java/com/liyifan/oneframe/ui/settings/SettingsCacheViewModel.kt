/*
[INPUT]: 依赖 androidx.lifecycle（ViewModel、viewModelScope）、android.content.Context、data（ThumbnailStore、ThumbnailCacheUsage）、ui.player.SeekPreviewDiskCache、java.io.File、kotlinx.coroutines（CancellationException、CoroutineDispatcher、Dispatchers、Job、launch、withContext）、flow（MutableStateFlow、StateFlow、asStateFlow、update）、R.string/plurals 的 settings_cache_* 资源、同包 SettingsOperationEvent 与 util（AppLog、withAppLocale）
[OUTPUT]: 导出 ThumbnailCacheUiState、CacheClearOutcome、cacheClearMessage 纯规则、SettingsCacheState（cache、events）与 SettingsCacheViewModel（refresh、retry、clearCache、consumeEvent、clearEvents）
[POS]: ui/settings 的缩略图与进度预览缓存状态持有者。占用读取、清除与清除后重读在 viewModelScope + IO 调度器执行，旋转不取消在途任务并保留 loading/clearing/readFailed/usage 与一次性结果事件；清除结果经一次性事件队列交付页面投递全局提示并在展示后按 id 消费，失败结果带 isFailure = true，离开页面非配置变更时清空；清除结果文案经 applicationContext.withAppLocale() 按当前应用语言读取，合并两处缓存占用的读取与清除逻辑保持与 ThumbnailStore/SeekPreviewDiskCache 协作。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.ThumbnailCacheUsage
import com.liyifan.oneframe.data.ThumbnailStore
import com.liyifan.oneframe.ui.player.SeekPreviewDiskCache
import com.liyifan.oneframe.util.AppLog
import com.liyifan.oneframe.util.withAppLocale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal data class ThumbnailCacheUiState(
    val usage: ThumbnailCacheUsage? = null,
    val loading: Boolean = true,
    val clearing: Boolean = false,
    val readFailed: Boolean = false,
)

internal data class CacheClearOutcome(
    val clearedBytes: Long,
    val clearedFiles: Int,
    val isSuccess: Boolean,
)

internal data class SettingsCacheState(
    val cache: ThumbnailCacheUiState = ThumbnailCacheUiState(),
    val events: List<SettingsOperationEvent> = emptyList(),
)

/** 清除结果文案规则：双失败/任一失败、清除字节数、清除文件数、已清空四档。 */
internal fun cacheClearMessage(context: Context, outcome: CacheClearOutcome?): String = when {
    outcome == null -> context.getString(R.string.settings_cache_clear_failed)
    !outcome.isSuccess -> context.getString(R.string.settings_cache_clear_failed)
    outcome.clearedBytes > 0L -> context.getString(
        R.string.settings_cache_cleared_size_format,
        formatCacheSize(outcome.clearedBytes),
    )
    outcome.clearedFiles > 0 -> context.resources.getQuantityString(
        R.plurals.settings_cache_cleared_files_format,
        outcome.clearedFiles,
        outcome.clearedFiles,
    )
    else -> context.getString(R.string.settings_cache_cleared)
}

private suspend fun readCombinedCacheUsage(
    thumbnailStore: ThumbnailStore,
    cacheDir: File,
): ThumbnailCacheUsage {
    val thumbnail = thumbnailStore.cacheUsage()
    val seekPreview = SeekPreviewDiskCache.usage(cacheDir)
    return ThumbnailCacheUsage(
        bytes = thumbnail.bytes + seekPreview.bytes,
        fileCount = thumbnail.fileCount + seekPreview.fileCount,
    )
}

private suspend fun clearCombinedCaches(
    thumbnailStore: ThumbnailStore,
    cacheDir: File,
): CacheClearOutcome? {
    val thumbnailOutcome = try {
        thumbnailStore.clearCache()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        AppLog.w("SettingsCacheViewModel", "清除缩略图缓存失败", error)
        null
    }
    val seekPreviewOutcome = try {
        SeekPreviewDiskCache.clear(cacheDir)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        AppLog.w("SettingsCacheViewModel", "清除进度预览缓存失败", error)
        null
    }
    return if (thumbnailOutcome == null && seekPreviewOutcome == null) {
        null
    } else {
        CacheClearOutcome(
            clearedBytes = (thumbnailOutcome?.clearedBytes ?: 0L) +
                (seekPreviewOutcome?.clearedBytes ?: 0L),
            clearedFiles = (thumbnailOutcome?.clearedFiles ?: 0) +
                (seekPreviewOutcome?.clearedFiles ?: 0),
            isSuccess = thumbnailOutcome?.isSuccess == true &&
                seekPreviewOutcome?.isSuccess == true,
        )
    }
}

internal class SettingsCacheViewModel(
    private val readUsage: suspend () -> ThumbnailCacheUsage,
    private val clearCaches: suspend () -> CacheClearOutcome?,
    private val messageForOutcome: (CacheClearOutcome?) -> String,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    constructor(
        context: Context,
        thumbnailStore: ThumbnailStore,
        dispatcher: CoroutineDispatcher = Dispatchers.IO,
    ) : this(
        readUsage = {
            val appContext = context.applicationContext
            readCombinedCacheUsage(thumbnailStore, appContext.cacheDir)
        },
        clearCaches = {
            val appContext = context.applicationContext
            clearCombinedCaches(thumbnailStore, appContext.cacheDir)
        },
        messageForOutcome = { outcome ->
            cacheClearMessage(context.applicationContext.withAppLocale(), outcome)
        },
        ioDispatcher = dispatcher,
    )

    private val _state = MutableStateFlow(SettingsCacheState())
    val state: StateFlow<SettingsCacheState> = _state.asStateFlow()
    private var nextEventId = 0L
    private var refreshJob: Job? = null

    fun refresh() {
        if (_state.value.cache.clearing) return
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch { performRefresh() }
    }

    fun retry() {
        val cache = _state.value.cache
        if (cache.loading || cache.clearing) return
        _state.update { it.copy(cache = it.cache.copy(loading = true, readFailed = false)) }
        refresh()
    }

    fun clearCache() {
        val cache = _state.value.cache
        if (cache.clearing) return
        _state.update { it.copy(cache = it.cache.copy(clearing = true, readFailed = false)) }
        viewModelScope.launch {
            val outcome = try {
                withContext(ioDispatcher) { clearCaches() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AppLog.w("SettingsCacheViewModel", "清除缓存失败", error)
                null
            }
            val message = messageForOutcome(outcome)
            val refreshedUsage = try {
                withContext(ioDispatcher) { readUsage() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AppLog.w("SettingsCacheViewModel", "刷新缓存占用失败", error)
                null
            }
            _state.update { current ->
                val previous = current.cache
                current.copy(
                    cache = previous.copy(
                        usage = if (outcome == null) previous.usage else refreshedUsage,
                        loading = false,
                        clearing = false,
                        readFailed = outcome != null && refreshedUsage == null,
                    ),
                    events = current.events + SettingsOperationEvent(
                        id = nextEventId++,
                        message = message,
                        isFailure = outcome == null || !outcome.isSuccess,
                    ),
                )
            }
        }
    }

    fun consumeEvent(id: Long) {
        _state.update { current ->
            current.copy(events = current.events.filterNot { it.id == id })
        }
    }

    fun clearEvents() {
        _state.update { it.copy(events = emptyList()) }
    }

    private suspend fun performRefresh() {
        try {
            val usage = withContext(ioDispatcher) { readUsage() }
            _state.update {
                it.copy(cache = it.cache.copy(usage = usage, loading = false, readFailed = false))
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AppLog.w("SettingsCacheViewModel", "读取缓存占用失败", error)
            _state.update {
                it.copy(cache = it.cache.copy(usage = null, loading = false, readFailed = true))
            }
        }
    }
}
