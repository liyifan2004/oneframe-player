/*
[INPUT]: 依赖 androidx.lifecycle.ViewModel/ViewModelProvider/creation.createSavedStateHandle/SavedStateHandle、kotlinx.coroutines；依赖 data.MediaRepository、AppSettingsRepository、MediaItemEntity；依赖 domain（PlaybackResumePolicy、PlaybackQueuePolicy、QueueMoveResult、QueueRemovalResult、QueueRestoreResult、PlaybackShufflePolicy、QueuePlaybackPolicy、PlaybackSpeedPolicy、RepeatMode、SpeedScopePolicy、MediaType）；依赖 playback（PlaybackEngine、PlaybackQueueCommands、PlaybackQueueCommandHandler）与 util.AppLog；依赖同包 PlaybackQueueHandoff、ExternalMediaHandoff、ExternalMediaRequest、EXTERNAL_MEDIA_ID、externalMediaItemId、isExternalMediaId、PlayerSessionSnapshot/PlayerSessionSnapshotCodec/ExternalSessionItem、PlayerBackgroundPlaybackController、ActivePlaybackScreenRegistry、PlaybackSessionHolder、PlayerSleepTimerCoordinator、SleepTimerStorage、shouldPrepareQueueSwitchInSession、queueSwitchProgressToPersist、shouldReleasePlaybackSessionOnCleared、resetTrackSelection 与 applyTrackLanguagePreferences
[OUTPUT]: 导出 PlayerViewModel（含 sessionResumePositionMs、replayCurrent(persistProgress)、retryCurrent、retryLoad、loadExternalUrl、removeCurrentMediaFromLibrary、mediaRemovalState、clearMediaRemovalFailure、consumeMediaRemovalResult、recordPlaybackState、toggleShuffle/setShuffle、removeQueueIndex、moveQueueIndex、resetQueueOrder、clearQueue、undoQueueRemoval、markPlayRequestHandled/handledPlayRequestId、setForegroundPlaybackEndedHandler、setPlaybackScreenActive、setOrientationOverride/clearOrientationOverride、clearSleepTimerSession、markUserExit、recordHostActivityDestroyState、markEndedBySleepTimer/clearEndedBySleepTimer、sleepTimer 协调器）、PlayerExternalMediaProvenance、PlayerUiState（resumePaused 标记进程恢复暂停态、endedBySleepTimer 记录后台 END_OF_CURRENT 停止标志、queueOrderIsManual 标记当前队列存在手动排序；hasPrevious/hasNext 以 NONE 线程安全 lazy 缓存）、QueueUndo、PlayerMediaRemovalState（removingMediaId/failedMediaId/removedMediaId）与 PlayerLoadError（EXTERNAL_LOCAL_MEDIA_MISSING 区分本地外部文件缺失）、internal routeMediaId 路由参数只读视图
[POS]: ui/player 的状态持有者。removeCurrentMediaFromLibrary 登记在途媒体 id 与等待回调、把进行中/失败/成功结果收敛到 mediaRemovalState StateFlow 供旋转恢复，同一媒体在途重复调用等待同一结果且各回调仅触发一次、失败保留 failedMediaId 并支持清除后重试；mediaId 为负值时消费 ExternalMediaHandoff 构造外部队列，否则经 loadInternalMedia 消费 PlaybackQueueHandoff 整队列并回退同目录同类型兄弟队列；进程重建且交接为空时从 SavedStateHandle 恢复经 encodeBounded 有界写入的会话快照（超 64KiB 降级仅保留当前条目，单条仍超限跳过写入避免过大事务）并还原队列/当前项/重复与随机状态且置 resumePaused 禁止自动开播，内部媒体起点以刚加载的媒体库进度经 resolveRestoredPlaybackStartPositionMs 计算（快照位置只用于外部媒体）；外部媒体加载与修改链接时经 PlayerExternalMediaProvenance 与 SavedStateHandle 记录最近外部 URI，外部媒体缺失经 resolveExternalMediaMissingLoadError 区分本地文件与网络直链；所有续播起点每次实时经 resolveLiveResumeRewindMs 读取 settingsRepository.settings.value.resumeRewindSeconds 换算并在缺失时回退构造值；retryLoad 对内部媒体重置 Loading 后重新查库重建队列（外部媒体交接已消费不重试）；loadExternalUrl 递增 playRequestId、替换外部队列 URI 并清理引擎待附加字幕配置，驱动播放页按新 itemId+uri 重置并恢复字幕/歌词关联；removeCurrentMediaFromLibrary 仅对内部媒体经 repository.removeMediaByIdsReversible 可逆移除当前条目并回调结果，对同一媒体在途移除经 removalInFlightMediaIds 去重防止重复 delete；管理原始顺序、随机洗牌、移除/撤销、重复模式与重播/重试起点（重播与重试清空 errorMessage/loadError，loadExternalUrl 以全新状态清空错误）；hasPrevious/hasNext 惰性缓存；队列命令处理器随 ViewModel 存活并在切集前落盘当前引擎进度，离开播放页组合时由 ViewModel 直接调用 engine.prepareAndPlay 准备目标媒体（前台组合存在时由 PlayerScreen LaunchedEffect 准备避免重复），队列可切状态变化经 PlaybackQueueCommands.notifyChanged 刷新 MediaSession；睡眠定时协调器经 PlaybackSessionHolder 在应用内多 ViewModel 间共享唯一实例与唯一任务，onCleared 按 shouldReleasePlaybackSessionOnCleared 判定：用户退出或 Activity finish 时释放并在最后一个持有者退出时清理持久化，系统回收后台 Activity（未 finish）时保留共享会话、后台播放协调器并把队列命令处理器移交 PlaybackSessionHolder.retainQueueHandler 直至会话结束广播或前台恢复新 ViewModel 时注销（init 注册前先释放保留旧处理器避免重复）；注入引擎与设置仓库时创建 PlayerBackgroundPlaybackController（经 markEndedBySleepTimer 回调记录后台定时停止）并登记到 PlaybackSessionHolder 在离开播放页组合后维护播完自动连播与 END_OF_CURRENT 停止，重播/重试/切集清空 endedBySleepTimer，并以 handledPlayRequestId 区分配置重建复用与用户新请求；会话横竖屏覆盖与进程恢复快照经 SavedStateHandle 持久化；handoff/恢复队列经 repository.getItemsByIds 批量查库，内部队列同时经 repository.getFolderNames 单次读取队列涉及文件夹 id 的名称写入 PlayerUiState.folderNames 供标题副行显示含已导入文件夹名的完整路径（外部媒体不查库、失败记录日志回退空映射）；不持有 ExoPlayer 实例本身。 后台队列切集经 engine.prepareAndPlay 准备目标媒体并标记播放会话来源为队列连播。队列顺序持久化：注入 QueueOrderStorage，交接携带 queueKey 或兄弟队列按 folderId+parentPath+mediaType 生成标识，载入时用 applyQueueOrder 应用保存顺序（缺失丢弃、新条目稳定追加），手动拖动后立即同步保存，显式 resetQueueOrder 与 clearQueue 清除保存顺序并分别恢复来源默认顺序/仅保留当前条目；兄弟队列回退经注入的 queueSortPreferenceProvider 读取持久化目录排序偏好，用 sortSiblingQueue 按相同排序规则排序，并以 QueueOrderIdentity.siblingFolderQueueKey 还原的目录队列标识为主标识、兄弟队列标识为别名同步读写，使继续播放入口与目录入口共享手动顺序且不回落名称排序；queueKey 写入 SavedStateHandle 供进程恢复后继续持久化；外部媒体队列不持久化手动顺序。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.liyifan.oneframe.data.AppSettingsRepository
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.PlaybackQueuePolicy
import com.liyifan.oneframe.domain.PlaybackResumePolicy
import com.liyifan.oneframe.domain.PlaybackSessionSource
import com.liyifan.oneframe.domain.PlaybackShufflePolicy
import com.liyifan.oneframe.domain.PlaybackSpeedPolicy
import com.liyifan.oneframe.domain.QueueMoveResult
import com.liyifan.oneframe.domain.QueuePlaybackPolicy
import com.liyifan.oneframe.domain.QueueRemovalResult
import com.liyifan.oneframe.domain.QueueRestoreResult
import com.liyifan.oneframe.domain.RepeatMode
import com.liyifan.oneframe.domain.SpeedScopePolicy
import com.liyifan.oneframe.playback.PlaybackEngine
import com.liyifan.oneframe.playback.PlaybackQueueCommandHandler
import com.liyifan.oneframe.playback.PlaybackQueueCommands
import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** 播放页媒体加载失败类别；UI 层经字符串资源映射为当前语言的提示文案。 */
enum class PlayerLoadError {
    MEDIA_NOT_FOUND,
    EXTERNAL_MEDIA_MISSING,
    EXTERNAL_LOCAL_MEDIA_MISSING,
}

/** 最近一次加载的外部媒体 URI 进程内记忆，用于外部媒体缺失时区分本地文件与网络直链。 */
internal object PlayerExternalMediaProvenance {
    @Volatile
    private var lastExternalUri: String? = null

    fun remember(uri: String) {
        if (uri.isNotBlank()) lastExternalUri = uri
    }

    fun lastKnownUri(savedUri: String?): String? = savedUri?.takeIf { it.isNotBlank() } ?: lastExternalUri

    internal fun clearForTest() {
        lastExternalUri = null
    }
}

/** 最近一次从队列移除的条目与它在当前队列、原始队列中的下标，用于撤销恢复。 */
data class QueueUndo(
    val item: MediaItemEntity,
    val removedIndex: Int,
    val originalIndex: Int,
)

/**
 * 从媒体库移除当前内部媒体的状态：由 ViewModel 持有以跨配置重建保留在途与结果。
 * removingMediaId 表示正在移除的媒体，failedMediaId 保留最近失败供重试提示，removedMediaId 为待消费成功结果。
 */
data class PlayerMediaRemovalState(
    val removingMediaId: Long? = null,
    val failedMediaId: Long? = null,
    val removedMediaId: Long? = null,
)

data class PlayerUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val loadError: PlayerLoadError? = null,
    val item: MediaItemEntity? = null,
    val siblings: List<MediaItemEntity> = emptyList(),
    /** 当前队列涉及文件夹 id 到已导入文件夹名的映射；缺失时标题副行回退为不含文件夹名的相对路径。 */
    val folderNames: Map<Long, String> = emptyMap(),
    val currentIndex: Int = 0,
    val startPositionMs: Long = 0L,
    val playRequestId: Int = 0,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val shuffleEnabled: Boolean = false,
    val undoQueueRemoval: QueueUndo? = null,
    val resumePaused: Boolean = false,
    val endedBySleepTimer: Boolean = false,
    /** 当前队列存在手动排序（来自已保存顺序或本次拖动）；仅显式恢复自动排序才清零。 */
    val queueOrderIsManual: Boolean = false,
) {
    val hasPrevious: Boolean by lazy(LazyThreadSafetyMode.NONE) {
        PlaybackQueuePolicy.resolvePreviousIndex(
            currentIndex = currentIndex,
            size = siblings.size,
            repeatMode = repeatMode,
        ) != null
    }
    val hasNext: Boolean by lazy(LazyThreadSafetyMode.NONE) {
        PlaybackQueuePolicy.resolveNextIndex(
            currentIndex = currentIndex,
            size = siblings.size,
            repeatMode = repeatMode,
            userInitiated = true,
        ) != null
    }
    val nextItem: MediaItemEntity? get() = siblings.getOrNull(currentIndex + 1)
    val previousItem: MediaItemEntity? get() = siblings.getOrNull(currentIndex - 1)
}

private data class HandoffQueue(
    val siblings: List<MediaItemEntity>,
    val index: Int,
)

class PlayerViewModel internal constructor(
    private val repository: MediaRepository,
    private val mediaId: Long,
    private val resumeRewindMs: Long = 0L,
    private val savedStateHandle: SavedStateHandle? = null,
    private val playbackEngine: PlaybackEngine? = null,
    private val settingsRepository: AppSettingsRepository? = null,
    sleepTimerStorage: SleepTimerStorage = NoOpSleepTimerStorage,
    private val queueOrderStorage: QueueOrderStorage = NoOpQueueOrderStorage,
    private val queueSortPreferenceProvider: suspend () -> QueueSortPreference = { QueueSortPreference() },
) : ViewModel() {
    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    /** 路由参数 mediaId：播放页根共享容器在条目尚未加载时以它生成共享 key。 */
    internal val routeMediaId: Long get() = mediaId

    private val _mediaRemovalState = MutableStateFlow(PlayerMediaRemovalState())
    val mediaRemovalState: StateFlow<PlayerMediaRemovalState> = _mediaRemovalState.asStateFlow()

    /** 已交给引擎准备/复用的 playRequestId；配置重建与返回页面沿用，用户重播/切集产生新 id 触发重新准备。 */
    private var handledPlayRequestId: Int = -1

    private val activeScreenToken = Any()

    /** 应用内共享的睡眠定时协调器：多播放页 ViewModel 复用同一 StateFlow 与唯一倒计时任务。 */
    val sleepTimer: PlayerSleepTimerCoordinator = PlaybackSessionHolder.acquireSleepTimer(
        owner = activeScreenToken,
        storage = sleepTimerStorage,
        pausePlayback = { playbackEngine?.player?.pause() },
        applyVolumeLevel = { level -> playbackEngine?.applyVolumeLevel(level) },
        restoreVolumeLevel = { playbackEngine?.applyVolumeLevel(currentVolumeLevel()) },
        baseVolumeLevel = { currentVolumeLevel() },
    )

    private fun currentVolumeLevel(): Float = settingsRepository?.settings?.value?.appVolumeLevel ?: 1f

    /** 实时续播回退毫秒：优先读取设置仓库当前值，设置仓库缺失时回退构造期值。 */
    private fun currentResumeRewindMs(): Long = resolveLiveResumeRewindMs(
        liveRewindSeconds = settingsRepository?.settings?.value?.resumeRewindSeconds,
        fallbackMs = resumeRewindMs,
    )

    private val _orientationOverride = MutableStateFlow<Int?>(
        savedStateHandle?.get<Int>(KEY_ORIENTATION_OVERRIDE),
    )
    val orientationOverride: StateFlow<Int?> = _orientationOverride.asStateFlow()

    /**
     * 队列命令处理器随 ViewModel 存活并常驻注册：离开播放页组合后 MediaSession 上一首/下一首仍可切集；
     * 多个播放页实例按注册顺序以最后注册者生效，旧实例释放后自动回退。
     */
    private val queueCommandHandler = object : PlaybackQueueCommandHandler {
        override fun canGoNext(): Boolean = _uiState.value.hasNext

        override fun canGoPrevious(): Boolean = _uiState.value.hasPrevious

        override fun goNext(): Boolean {
            val state = _uiState.value
            val nextIndex = PlaybackQueuePolicy.resolveNextIndex(
                currentIndex = state.currentIndex,
                size = state.siblings.size,
                repeatMode = state.repeatMode,
                userInitiated = true,
            ) ?: return false
            switchToIndex(nextIndex, prepareWhenInactive = true)
            return true
        }

        override fun goPrevious(): Boolean {
            val state = _uiState.value
            val previousIndex = PlaybackQueuePolicy.resolvePreviousIndex(
                currentIndex = state.currentIndex,
                size = state.siblings.size,
                repeatMode = state.repeatMode,
            ) ?: return false
            switchToIndex(previousIndex, prepareWhenInactive = true)
            return true
        }
    }

    private val backgroundPlaybackController: PlayerBackgroundPlaybackController? = run {
        val engine = playbackEngine ?: return@run null
        val settings = settingsRepository ?: return@run null
        PlayerBackgroundPlaybackController(
            engine = engine,
            settingsRepository = settings,
            currentState = { _uiState.value },
            persistEndedProgress = { item, durationMs ->
                recordPositionForItem(item.id, durationMs, durationMs)
            },
            playIndex = { index -> playIndex(index) },
            replayCurrent = { persist -> replayCurrent(persist) },
            markPlayRequestHandled = { requestId -> markPlayRequestHandled(requestId) },
            sleepTimer = sleepTimer,
            markEndedBySleepTimer = ::markEndedBySleepTimer,
            isActivePlaybackScreen = { ActivePlaybackScreenRegistry.isActive(activeScreenToken) },
            hasOtherActivePlaybackScreen = {
                ActivePlaybackScreenRegistry.hasOtherActive(activeScreenToken)
            },
        ).also { controller ->
            PlaybackSessionHolder.attachBackgroundController(controller)
        }
    }

    /** 用户已主动退出播放会话（返回或打开目录），onCleared 需要释放后台播放与共享睡眠定时。 */
    private var sessionExitRequested: Boolean = false

    /** 宿主 Activity 销毁前登记的配置重建与 finish 状态，用于区分用户退出与系统回收后台页面。 */
    private var hostIsChangingConfigurations: Boolean = false
    private var hostIsFinishing: Boolean = false

    /** 本次播放页会话内每个条目的最新位置，避免切换剧集时读到尚未落库的旧进度。 */
    private val latestPositions = mutableMapOf<Long, Long>()

    /** 正在执行从媒体库移除的媒体 id 集合与等待同一在途结果的回调列表，防止重复 delete 并保证回调各触发一次。 */
    private val removalInFlightLock = Any()
    private val removalInFlightMediaIds = mutableSetOf<Long>()
    private val removalInFlightCallbacks = mutableMapOf<Long, MutableList<(Boolean) -> Unit>>()

    /** 首次加载完成后的原始队列顺序，关闭随机播放时用于恢复。 */
    private var originalSiblings: List<MediaItemEntity> = emptyList()

    /** 当前队列的顺序持久化主标识；外部媒体队列与无标识交接为空，不持久化手动顺序。 */
    private var queueOrderKey: String? = null

    /** 与主标识同步读写的最多一组别名标识（兄弟队列回退同时读写目录队列标识与兄弟队列标识）。 */
    private var queueOrderExtraKeys: List<String> = emptyList()

    /** 来源默认顺序的条目 id 列表，显式恢复自动排序时以其重排当前队列。 */
    private var autoQueueOrderIds: List<Long> = emptyList()

    /** 最近一次观测到的播放意图，随会话快照保存但不用于自动开播。 */
    private var lastPlayWhenReady: Boolean = true

    /** 最近一次写入 SavedStateHandle 的会话快照串，未变化时跳过重复写入。 */
    private var lastPersistedSnapshot: String? = null

    init {
        PlaybackSessionHolder.releaseRetainedQueueHandler()
        PlaybackQueueCommands.register(queueCommandHandler)
        viewModelScope.launch {
            _uiState
                .map { state -> state.hasNext to state.hasPrevious }
                .distinctUntilChanged()
                .collect { PlaybackQueueCommands.notifyChanged() }
        }
        if (isExternalMediaId(mediaId)) {
            loadExternalMedia()
        } else {
            loadInternalMedia()
        }
    }

    /** 标记当前播放页组合是否处于前台活跃状态，用于旧播放页实例静默共享播放器的结束事件。 */
    fun setPlaybackScreenActive(active: Boolean) {
        if (active) {
            ActivePlaybackScreenRegistry.activate(activeScreenToken)
        } else {
            ActivePlaybackScreenRegistry.deactivate(activeScreenToken)
        }
    }

    /** 记录本次播放页会话的横竖屏覆盖（仅本次）；Activity 配置重建后经 SavedStateHandle 恢复。 */
    fun setOrientationOverride(requestedOrientation: Int) {
        savedStateHandle?.set(KEY_ORIENTATION_OVERRIDE, requestedOrientation)
        _orientationOverride.value = requestedOrientation
    }

    /** 离开播放页或用户退出时清除会话方向覆盖，恢复设置中的屏幕方向。 */
    fun clearOrientationOverride() {
        savedStateHandle?.remove<Int>(KEY_ORIENTATION_OVERRIDE)
        _orientationOverride.value = null
    }

    /** 媒体加载失败后重新查询媒体库并重建队列；外部媒体交接已消费，无法重试。 */
    fun retryLoad() {
        if (isExternalMediaId(mediaId)) return
        clearSavedSession()
        setQueueOrderKey(null)
        autoQueueOrderIds = emptyList()
        _uiState.value = PlayerUiState(isLoading = true)
        loadInternalMedia()
    }

    private fun loadInternalMedia() {
        // 在协程启动前同步消费，确保队列只被本次播放页初始化取走一次。
        val pendingQueue = PlaybackQueueHandoff.consume()
        viewModelScope.launch {
            val handoffQueue = pendingQueue?.let { loadHandoffQueue(it) }
            if (handoffQueue != null) {
                setQueueOrderKey(pendingQueue.queueKey)
                autoQueueOrderIds = handoffQueue.siblings.map { it.id }
                val (ordered, manual) = applySavedQueueOrder(
                    items = handoffQueue.siblings,
                    queueKeys = listOfNotNull(pendingQueue.queueKey),
                )
                originalSiblings = ordered
                val startId = handoffQueue.siblings[handoffQueue.index].id
                val currentIndex = ordered.indexOfFirst { it.id == startId }.takeIf { it >= 0 } ?: handoffQueue.index
                val current = ordered.getOrNull(currentIndex) ?: ordered.first()
                _uiState.value = PlayerUiState(
                    isLoading = false,
                    item = current,
                    siblings = ordered,
                    folderNames = loadFolderNames(ordered),
                    currentIndex = currentIndex,
                    startPositionMs = PlaybackResumePolicy.startPositionMs(
                        current.positionMs,
                        current.durationMs,
                        currentResumeRewindMs(),
                    ),
                    playRequestId = 0,
                    queueOrderIsManual = manual,
                )
                persistSessionSnapshot()
            } else if (restoreInternalMedia()) {
                // 进程重建恢复了会话快照，保持暂停态由界面按 resumePaused 准备。
            } else {
                loadSiblingQueue()
            }
        }
    }

    /** 进程重建且无队列交接时按 SavedStateHandle 会话快照恢复内部队列；快照缺失或失效返回 false。 */
    private suspend fun restoreInternalMedia(): Boolean {
        val snapshot = loadSavedSession() ?: return false
        if (snapshot.external || snapshot.internalIds.isEmpty()) return false
        val requestedIds = (snapshot.internalIds + snapshot.originalInternalIds).distinct()
        val itemsById = findItemsByIds(requestedIds).associateBy { it.id }
        val siblings = snapshot.internalIds.mapNotNull { itemsById[it] }
        if (siblings.isEmpty()) return false
        val currentSnapshotId = snapshot.internalIds.getOrNull(snapshot.currentIndex) ?: return false
        val restoredIndex = siblings.indexOfFirst { it.id == currentSnapshotId }
        if (restoredIndex < 0) return false
        val loadedOriginals = ArrayList<MediaItemEntity>(snapshot.originalInternalIds.size)
        for (id in snapshot.originalInternalIds) {
            itemsById[id]?.let { loadedOriginals += it }
        }
        originalSiblings = if (loadedOriginals.size == snapshot.originalInternalIds.size) {
            loadedOriginals
        } else {
            siblings
        }
        queueOrderKey = savedStateHandle?.get(KEY_QUEUE_ORDER_KEY)
        queueOrderExtraKeys = savedStateHandle?.get<ArrayList<String>>(KEY_QUEUE_ORDER_EXTRA_KEYS)?.toList().orEmpty()
        autoQueueOrderIds = originalSiblings.map { it.id }
        val manual = queueOrderKeys().any { key -> queueOrderStorage.load(key) != null }
        _uiState.value = restoredUiState(
            siblings = siblings,
            currentIndex = restoredIndex,
            snapshot = snapshot,
            folderNames = loadFolderNames(siblings),
        ).copy(queueOrderIsManual = manual)
        return true
    }

    /** 外部媒体（网络直链或系统打开/分享的本地文件队列）：同步消费一次性交接构造临时状态，不访问媒体库数据库。 */
    private fun loadExternalMedia() {
        PlaybackQueueHandoff.clear()
        setQueueOrderKey(null)
        val request = ExternalMediaHandoff.consume()
        val snapshot = if (request == null) {
            loadSavedSession()?.takeIf { it.external && it.externalItems.isNotEmpty() }
        } else {
            null
        }
        if (request == null && snapshot == null) {
            val lastExternalUri = PlayerExternalMediaProvenance.lastKnownUri(
                savedStateHandle?.get<String>(KEY_LAST_EXTERNAL_URI),
            )
            _uiState.value = PlayerUiState(
                isLoading = false,
                loadError = resolveExternalMediaMissingLoadError(lastExternalUri),
            )
            return
        }
        if (request != null) {
            val siblings = request.items.mapIndexed { index, external ->
                externalMediaEntity(
                    id = externalMediaItemId(index),
                    uri = external.uri,
                    title = external.title,
                    mediaType = external.mediaType,
                )
            }
            val startIndex = request.startIndex.coerceIn(0, siblings.lastIndex)
            originalSiblings = siblings
            autoQueueOrderIds = siblings.map { it.id }
            rememberExternalMediaProvenance(siblings[startIndex].uri)
            _uiState.value = PlayerUiState(
                isLoading = false,
                item = siblings[startIndex],
                siblings = siblings,
                currentIndex = startIndex,
                startPositionMs = 0L,
                playRequestId = 0,
            )
        } else if (snapshot != null) {
            val siblings = snapshot.externalItems.map { external ->
                externalMediaEntity(
                    id = external.id,
                    uri = external.uri,
                    title = external.title,
                    mediaType = external.mediaType,
                )
            }
            val originals = snapshot.originalExternalItems
                .takeIf { it.isNotEmpty() }
                ?.map { external ->
                    externalMediaEntity(
                        id = external.id,
                        uri = external.uri,
                        title = external.title,
                        mediaType = external.mediaType,
                    )
                }
                ?: siblings
            originalSiblings = originals
            autoQueueOrderIds = originals.map { it.id }
            val restoredIndex = snapshot.currentIndex.coerceIn(0, siblings.lastIndex)
            rememberExternalMediaProvenance(siblings[restoredIndex].uri)
            _uiState.value = restoredUiState(siblings, restoredIndex, snapshot)
        }
        persistSessionSnapshot()
    }

    /** 记录最近加载的外部媒体 URI（进程内与 SavedStateHandle），供缺失页区分本地文件与网络直链。 */
    private fun rememberExternalMediaProvenance(uri: String) {
        PlayerExternalMediaProvenance.remember(uri)
        savedStateHandle?.set(KEY_LAST_EXTERNAL_URI, uri)
    }

    /** 外部媒体临时条目构造：统一负值 id、空路径与零时长元数据。 */
    private fun externalMediaEntity(
        id: Long,
        uri: String,
        title: String,
        mediaType: MediaType,
    ): MediaItemEntity = MediaItemEntity(
        id = id,
        folderId = -1L,
        uri = uri,
        title = title,
        fileName = title,
        mediaType = mediaType,
        durationMs = 0L,
        sizeBytes = 0L,
        relativePath = "",
        parentPath = "",
        addedAt = 0L,
    )

    /** 进程恢复状态：恢复位置、重复/随机状态并置 resumePaused 由界面准备但不自动播放。 */
    private fun restoredUiState(
        siblings: List<MediaItemEntity>,
        currentIndex: Int,
        snapshot: PlayerSessionSnapshot,
        folderNames: Map<Long, String> = emptyMap(),
    ): PlayerUiState {
        val current = siblings[currentIndex]
        val restoredPositionMs = resolveRestoredPlaybackStartPositionMs(
            isExternal = snapshot.external,
            libraryPositionMs = current.positionMs,
            snapshotPositionMs = snapshot.positionMs,
            durationMs = current.durationMs,
            resumeRewindMs = currentResumeRewindMs(),
        )
        lastPlayWhenReady = snapshot.wasPlaying
        return PlayerUiState(
            isLoading = false,
            item = current,
            siblings = siblings,
            folderNames = folderNames,
            currentIndex = currentIndex,
            startPositionMs = restoredPositionMs,
            playRequestId = 0,
            repeatMode = snapshot.repeatMode,
            shuffleEnabled = snapshot.shuffleEnabled,
            resumePaused = true,
        )
    }

    /**
     * 加载指定网络直链为单条外部队列（外部媒体失效页重新输入后使用）；递增 playRequestId 确保同 id 重载重新准备。
     * 先清理引擎待附加字幕配置，避免旧链接的外挂字幕随新链接的 MediaItem 复用；
     * 新链接的 uri 变化驱动播放页按 itemId+uri 键重置并恢复字幕/歌词关联。
     */
    fun loadExternalUrl(uri: String, title: String, mediaType: MediaType) {
        playbackEngine?.clearExternalSubtitleForNextItem()
        val item = externalMediaEntity(
            id = EXTERNAL_MEDIA_ID,
            uri = uri,
            title = title,
            mediaType = mediaType,
        )
        val previousRequestId = _uiState.value.playRequestId
        latestPositions.clear()
        setQueueOrderKey(null)
        autoQueueOrderIds = listOf(item.id)
        originalSiblings = listOf(item)
        lastPlayWhenReady = true
        rememberExternalMediaProvenance(item.uri)
        _uiState.value = PlayerUiState(
            isLoading = false,
            item = item,
            siblings = listOf(item),
            currentIndex = 0,
            startPositionMs = 0L,
            playRequestId = previousRequestId + 1,
        )
        persistSessionSnapshot()
    }

    /**
     * 从媒体库移除当前内部媒体（不动设备原始文件）；外部临时媒体直接回调 false。
     * 在途状态与结果收敛到 mediaRemovalState 供旋转恢复后继续显示进行中；
     * 同一媒体在途期间重复调用只登记回调并等待同一结果，不并发重复 delete，结果返回后各回调恰好触发一次。
     */
    fun removeCurrentMediaFromLibrary(onResult: ((Boolean) -> Unit)? = null) {
        val current = _uiState.value.item
        if (current == null || current.id <= 0L) {
            onResult?.invoke(false)
            return
        }
        val mediaId = current.id
        val shouldStart = synchronized(removalInFlightLock) {
            val alreadyInFlight = mediaId in removalInFlightMediaIds
            if (onResult != null) {
                removalInFlightCallbacks.getOrPut(mediaId) { mutableListOf() }.add(onResult)
            }
            if (alreadyInFlight) {
                false
            } else {
                removalInFlightMediaIds.add(mediaId)
                _mediaRemovalState.update {
                    it.copy(removingMediaId = mediaId, failedMediaId = null, removedMediaId = null)
                }
                true
            }
        }
        if (!shouldStart) return
        viewModelScope.launch {
            var removed = false
            try {
                removed = try {
                    repository.removeMediaByIdsReversible(listOf(mediaId)).removedCount > 0
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Exception) {
                    AppLog.w(TAG, "从媒体库移除当前媒体失败 mediaId=$mediaId", error)
                    false
                }
            } finally {
                val callbacks = synchronized(removalInFlightLock) {
                    removalInFlightMediaIds.remove(mediaId)
                    removalInFlightCallbacks.remove(mediaId).orEmpty()
                }
                if (isActive) {
                    _mediaRemovalState.update { state ->
                        if (removed) {
                            state.copy(removingMediaId = null, failedMediaId = null, removedMediaId = mediaId)
                        } else {
                            state.copy(removingMediaId = null, failedMediaId = mediaId)
                        }
                    }
                    callbacks.forEach { callback ->
                        runCatching { callback(removed) }
                            .onFailure { AppLog.w(TAG, "移除结果回调失败 mediaId=$mediaId", it) }
                    }
                } else {
                    // 协程随 ViewModel 清理被取消时清除进行中状态，避免残留。
                    _mediaRemovalState.update { state ->
                        if (state.removingMediaId == mediaId) {
                            state.copy(removingMediaId = null)
                        } else {
                            state
                        }
                    }
                }
            }
        }
    }

    /** 清除移除失败提示，供重新打开确认弹窗或关闭弹窗时重置。 */
    fun clearMediaRemovalFailure() {
        _mediaRemovalState.update { state ->
            if (state.failedMediaId == null) state else state.copy(failedMediaId = null)
        }
    }

    /** 消费移除成功结果，供播放页完成退出导航后清除。 */
    fun consumeMediaRemovalResult() {
        _mediaRemovalState.update { state ->
            if (state.removedMediaId == null) state else state.copy(removedMediaId = null)
        }
    }

    private fun loadSavedSession(): PlayerSessionSnapshot? = savedStateHandle?.get<String>(KEY_SESSION_SNAPSHOT)?.let(PlayerSessionSnapshotCodec::decode)

    private fun clearSavedSession() {
        savedStateHandle?.remove<String>(KEY_SESSION_SNAPSHOT)
        lastPersistedSnapshot = null
    }

    /** 记录当前 playRequestId 已由播放页或后台自动连播交给引擎处理。 */
    fun markPlayRequestHandled(requestId: Int) {
        if (requestId >= 0) handledPlayRequestId = requestId
    }

    /** 最近一次已处理的 playRequestId；未处理为 -1。 */
    fun handledPlayRequestId(): Int = handledPlayRequestId

    /** 播放页组合存活期间登记结束处理器，组合销毁后回退后台自动连播实现。 */
    fun setForegroundPlaybackEndedHandler(handler: (() -> Unit)?) {
        backgroundPlaybackController?.setForegroundEndHandler(handler)
    }

    /** 用户退出播放会话时立即清理共享睡眠定时的持久化、保留任务与后台播放结束协调器。 */
    fun clearSleepTimerSession() {
        sessionExitRequested = true
        PlaybackSessionHolder.clearSleepTimerSession()
    }

    /** 显式登记用户已离开播放页（错误页返回/系统返回等），onCleared 必须释放后台协调器并清理共享会话。 */
    fun markUserExit() {
        sessionExitRequested = true
    }

    /**
     * 由播放页在宿主 Activity 销毁前登记其销毁状态：系统回收后台 Activity 时 isFinishing 为 false，
     * onCleared 不将其视为用户退出，保留后台播放协调器与共享睡眠定时。
     */
    fun recordHostActivityDestroyState(isChangingConfigurations: Boolean, isFinishing: Boolean) {
        hostIsChangingConfigurations = isChangingConfigurations
        hostIsFinishing = isFinishing
    }

    override fun onCleared() {
        val releaseSession = shouldReleasePlaybackSessionOnCleared(
            exitRequested = sessionExitRequested,
            isChangingConfigurations = hostIsChangingConfigurations,
            isFinishing = hostIsFinishing,
        )
        ActivePlaybackScreenRegistry.deactivate(activeScreenToken)
        if (releaseSession) {
            PlaybackQueueCommands.unregister(queueCommandHandler)
            PlaybackSessionHolder.releaseBackgroundController(backgroundPlaybackController)
            PlaybackSessionHolder.clearSleepTimerSession()
        } else {
            // 系统回收后台页面：保留后台播放协调器、共享睡眠定时会话与队列命令处理器，
            // 使会话存活期间 MediaSession 上一首/下一首仍可切集；仅移除本 ViewModel 的 owner 计数。
            PlaybackSessionHolder.retainQueueHandler(queueCommandHandler)
            PlaybackSessionHolder.releaseSleepTimer(activeScreenToken, keepSession = true)
        }
        super.onCleared()
    }

    /** 进程恢复暂停态已被播放页消费后清除标记，后续切集恢复正常自动播放。 */
    fun consumeResumePaused() {
        if (_uiState.value.resumePaused) {
            _uiState.update { it.copy(resumePaused = false) }
        }
    }

    /** 记录后台 END_OF_CURRENT 睡眠定时停止标记，返回播放页恢复已结束媒体时同步结束遮罩与 HUD。 */
    fun markEndedBySleepTimer() {
        _uiState.update { it.copy(endedBySleepTimer = true) }
    }

    /** 新播放请求或切集后清除后台定时停止标记。 */
    fun clearEndedBySleepTimer() {
        if (_uiState.value.endedBySleepTimer) {
            _uiState.update { it.copy(endedBySleepTimer = false) }
        }
    }

    /** 记录播放意图变化，随会话快照持久化；同值不重复写。 */
    fun recordPlaybackState(playWhenReady: Boolean) {
        if (lastPlayWhenReady == playWhenReady) return
        lastPlayWhenReady = playWhenReady
        persistSessionSnapshot()
    }

    /** 把当前队列、原始队列、索引、位置与播放意图编码写入 SavedStateHandle。 */
    private fun persistSessionSnapshot() {
        val handle = savedStateHandle ?: return
        val state = _uiState.value
        val current = state.item ?: return
        if (state.isLoading || state.loadError != null) return
        val external = isExternalMediaId(current.id)
        val snapshot = if (external) {
            val items = state.siblings.mapNotNull { item ->
                if (!isExternalMediaId(item.id)) return@mapNotNull null
                ExternalSessionItem(item.id, item.uri, item.title, item.mediaType)
            }
            if (items.isEmpty()) return
            val originals = originalSiblings.mapNotNull { item ->
                if (!isExternalMediaId(item.id)) return@mapNotNull null
                ExternalSessionItem(item.id, item.uri, item.title, item.mediaType)
            }.ifEmpty { items }
            val currentIndex = items.indexOfFirst { it.id == current.id }
                .takeIf { it >= 0 }
                ?: state.currentIndex.coerceIn(0, items.lastIndex)
            PlayerSessionSnapshot(
                external = true,
                externalItems = items,
                originalExternalItems = originals,
                currentIndex = currentIndex,
                positionMs = snapshotPositionMs(current.id),
                repeatMode = state.repeatMode,
                shuffleEnabled = state.shuffleEnabled,
                wasPlaying = lastPlayWhenReady,
            )
        } else {
            val ids = state.siblings.map { it.id }
            if (ids.isEmpty()) return
            val originalIds = originalSiblings.map { it.id }.ifEmpty { ids }
            PlayerSessionSnapshot(
                external = false,
                internalIds = ids,
                originalInternalIds = originalIds,
                currentIndex = state.currentIndex.coerceIn(0, ids.lastIndex),
                positionMs = snapshotPositionMs(current.id),
                repeatMode = state.repeatMode,
                shuffleEnabled = state.shuffleEnabled,
                wasPlaying = lastPlayWhenReady,
            )
        }
        when (val encoded = PlayerSessionSnapshotCodec.encodeBounded(snapshot)) {
            is PlayerSessionSnapshotEncoding.Full -> writeSessionSnapshot(handle, encoded.encoded)
            is PlayerSessionSnapshotEncoding.Degraded -> writeSessionSnapshot(handle, encoded.encoded)
            PlayerSessionSnapshotEncoding.Skipped -> {
                handle.remove<String>(KEY_SESSION_SNAPSHOT)
                lastPersistedSnapshot = null
            }
        }
    }

    /** 仅在编码结果变化时写入 SavedStateHandle，避免进度刷新反复提交相同快照。 */
    private fun writeSessionSnapshot(handle: SavedStateHandle, encoded: String) {
        if (encoded == lastPersistedSnapshot) return
        lastPersistedSnapshot = encoded
        handle.set(KEY_SESSION_SNAPSHOT, encoded)
    }

    private fun snapshotPositionMs(itemId: Long): Long = (latestPositions[itemId] ?: _uiState.value.startPositionMs).coerceAtLeast(0L)

    /** 按交接队列顺序加载条目；缺失条目跳过，当前媒体不在队列或未成功加载时返回 null 以回退兄弟队列。 */
    private suspend fun loadHandoffQueue(
        pending: PlaybackQueueHandoff.PendingQueue,
    ): HandoffQueue? {
        val order = QueuePlaybackPolicy.buildPlayOrder(pending.mediaIds, shuffle = false)
        val startId = QueuePlaybackPolicy.resolveInitialMediaId(
            playOrder = order,
            requestedMediaId = mediaId,
            initialMediaId = pending.initialMediaId,
        ) ?: return null
        val itemsById = findItemsByIds(order).associateBy { it.id }
        val loaded = order.mapNotNull { id -> itemsById[id] }
        val startIndex = QueuePlaybackPolicy.initialIndexOf(loaded.map { it.id }, startId)
        if (startIndex < 0) return null
        return HandoffQueue(siblings = loaded, index = startIndex)
    }

    /** 回退加载：按 mediaId 取条目，并以同目录同类型兄弟条目自然序作为队列。 */
    private suspend fun loadSiblingQueue() {
        val item = findItem(mediaId)
        if (item == null) {
            _uiState.value = PlayerUiState(
                isLoading = false,
                loadError = PlayerLoadError.MEDIA_NOT_FOUND,
            )
            return
        }
        val sortPreference = loadQueueSortPreference()
        val rawSiblings = runCatching { repository.getSiblings(item) }.getOrDefault(emptyList())
        val siblings = sortSiblingQueue(
            items = if (rawSiblings.any { it.id == item.id } || rawSiblings.isEmpty()) {
                rawSiblings
            } else {
                rawSiblings + item
            },
            preference = sortPreference,
        )
        autoQueueOrderIds = siblings.map { it.id }
        val folderKey = QueueOrderIdentity.siblingFolderQueueKey(item, sortPreference)
        val siblingKey = QueueOrderIdentity.sibling(item.folderId, item.parentPath, item.mediaType.name)
        setQueueOrderKey(folderKey, extraKeys = listOf(siblingKey))
        val (ordered, manual) = applySavedQueueOrder(siblings, queueOrderKeys())
        val index = ordered.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
        val current = ordered.getOrNull(index) ?: item
        originalSiblings = ordered
        _uiState.value = PlayerUiState(
            isLoading = false,
            item = current,
            siblings = ordered,
            folderNames = loadFolderNames(ordered),
            currentIndex = index,
            startPositionMs = PlaybackResumePolicy.startPositionMs(
                current.positionMs,
                current.durationMs,
                currentResumeRewindMs(),
            ),
            playRequestId = 0,
            queueOrderIsManual = manual,
        )
        persistSessionSnapshot()
    }

    /**
     * 解析队列条目涉及文件夹的显示名，单次读取全部文件夹表并仅保留队列用到的 id。
     * 外部媒体（folderId 为负）不查库；查库失败记录日志并返回空映射，标题副行回退旧口径且不中断播放。
     */
    private suspend fun loadFolderNames(items: List<MediaItemEntity>): Map<Long, String> {
        val ids = items.map { it.folderId }.filter { it > 0L }.toSet()
        if (ids.isEmpty()) return emptyMap()
        return try {
            repository.getFolderNames().filterKeys { it in ids }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            AppLog.w(TAG, "加载队列文件夹名称失败 count=${ids.size}", error)
            emptyMap()
        }
    }

    private suspend fun findItem(id: Long): MediaItemEntity? = try {
        repository.getItemById(id)
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (_: Exception) {
        null
    }

    /** 批量查库并经统一日志门面降级：失败时按全部缺失处理，避免初始化队列永久停在加载态。 */
    private suspend fun findItemsByIds(ids: List<Long>): List<MediaItemEntity> = try {
        repository.getItemsByIds(ids)
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: Exception) {
        AppLog.w(TAG, "批量加载播放队列媒体失败 count=${ids.size}", error)
        emptyList()
    }

    /** 本次播放页会话内该条目最近位置（离开后返回时恢复播放位置使用）。 */
    fun sessionResumePositionMs(itemId: Long): Long? = latestPositions[itemId]

    /** 播放器上报当前位置；durationMs 未知（<= 0）时忽略本次上报。 */
    fun recordPosition(positionMs: Long, durationMs: Long) {
        val current = _uiState.value.item ?: return
        recordPositionForItem(current.id, positionMs, durationMs)
    }

    /** 按播放源条目 id 落盘进度，避免切集瞬间把旧播放源进度写入新条目。 */
    fun recordPositionForItem(sourceItemId: Long, positionMs: Long, durationMs: Long) {
        if (sourceItemId == 0L) return
        if (durationMs <= 0L) return
        val persistable = PlaybackResumePolicy.persistablePositionMs(positionMs, durationMs)
        latestPositions[sourceItemId] = persistable
        if (sourceItemId > 0L) {
            repository.saveProgressInBackground(sourceItemId, persistable)
        }
        persistSessionSnapshot()
    }

    fun setRepeatMode(mode: RepeatMode) {
        _uiState.update { it.copy(repeatMode = mode) }
        persistSessionSnapshot()
    }

    fun toggleShuffle() {
        setShuffle(!_uiState.value.shuffleEnabled)
    }

    /**
     * 开启：保留当前条目原索引位置，仅洗牌其余条目，不改 item/startPositionMs/playRequestId。
     * 关闭：恢复原始队列顺序，并把 currentIndex 定位到当前条目在原始队列中的下标。
     */
    fun setShuffle(enabled: Boolean) {
        val state = _uiState.value
        if (state.shuffleEnabled == enabled) return
        if (enabled) {
            if (originalSiblings.isEmpty()) return
            val shuffled = PlaybackShufflePolicy.shuffleRemaining(
                items = state.siblings,
                currentIndex = state.currentIndex,
            )
            _uiState.update {
                it.copy(
                    siblings = shuffled,
                    currentIndex = state.currentIndex,
                    shuffleEnabled = true,
                )
            }
            persistSessionSnapshot()
        } else {
            val original = originalSiblings
            if (original.isEmpty()) {
                _uiState.update { it.copy(shuffleEnabled = false) }
                persistSessionSnapshot()
                return
            }
            val currentId = state.item?.id
            val foundIndex = if (currentId != null) {
                PlaybackShufflePolicy.originalIndexOf(original, currentId) { it.id }
            } else {
                -1
            }
            val restoredIndex = if (foundIndex >= 0) {
                foundIndex
            } else {
                state.currentIndex.coerceIn(0, original.lastIndex)
            }
            _uiState.update {
                it.copy(
                    siblings = original,
                    currentIndex = restoredIndex,
                    shuffleEnabled = false,
                )
            }
            persistSessionSnapshot()
        }
    }

    fun playNext() {
        val state = _uiState.value
        val nextIndex = PlaybackQueuePolicy.resolveNextIndex(
            currentIndex = state.currentIndex,
            size = state.siblings.size,
            repeatMode = state.repeatMode,
            userInitiated = true,
        ) ?: return
        switchToIndex(nextIndex)
    }

    fun playPrevious() {
        val state = _uiState.value
        val previousIndex = PlaybackQueuePolicy.resolvePreviousIndex(
            currentIndex = state.currentIndex,
            size = state.siblings.size,
            repeatMode = state.repeatMode,
        ) ?: return
        switchToIndex(previousIndex)
    }

    /** 队列弹层点击条目时切换到指定索引；越界忽略。 */
    fun playIndex(index: Int) {
        switchToIndex(index)
    }

    /**
     * 从当前播放队列移除指定索引的条目（仅影响本次会话队列，不改数据库）。
     * 经 PlaybackQueuePolicy.removeQueueItem 校验：越界、当前项、队列只剩一项等无效调用直接忽略且不覆盖撤销记录。
     * 移除后保持 item/startPositionMs/playRequestId/repeatMode/shuffleEnabled 不变，不重新准备当前播放；
     * 同步从 originalSiblings 移除同 id 条目，关闭随机播放恢复原始队列时不再包含被移除项；
     * 成功移除时记录最近一次 QueueUndo 供 undoQueueRemoval 恢复。
     */
    fun removeQueueIndex(index: Int) {
        val state = _uiState.value
        val result = PlaybackQueuePolicy.removeQueueItem(
            currentIndex = state.currentIndex,
            size = state.siblings.size,
            removeIndex = index,
        )
        if (result !is QueueRemovalResult.Removed) return
        val removedItem = state.siblings[index]
        val removedId = removedItem.id
        val updatedSiblings = state.siblings.toMutableList().also { it.removeAt(index) }
        val originalIndex = PlaybackShufflePolicy.originalIndexOf(
            originalItems = originalSiblings,
            currentItemId = removedId,
            idOf = { it.id },
        )
        val recordedOriginalIndex = if (originalIndex >= 0) originalIndex else index
        if (originalIndex >= 0) {
            originalSiblings = originalSiblings.toMutableList().also { it.removeAt(originalIndex) }
        }
        _uiState.update {
            it.copy(
                siblings = updatedSiblings,
                currentIndex = result.newCurrentIndex,
                undoQueueRemoval = QueueUndo(
                    item = removedItem,
                    removedIndex = index,
                    originalIndex = recordedOriginalIndex,
                ),
            )
        }
        persistSessionSnapshot()
    }

    /**
     * 在队列弹层拖动排序：把 siblings 中 fromIndex 的条目移动到 toIndex，并按策略重算当前播放下标。
     * 非随机播放时同步调整 originalSiblings，确保关闭随机后仍保留手动顺序；随机播放时只调整当前打乱顺序。
     * 无效下标或同位移动直接忽略；不重新准备当前播放。
     */
    fun moveQueueIndex(fromIndex: Int, toIndex: Int) {
        val state = _uiState.value
        val result = PlaybackQueuePolicy.moveQueueItem(
            currentIndex = state.currentIndex,
            size = state.siblings.size,
            fromIndex = fromIndex,
            toIndex = toIndex,
        )
        if (result !is QueueMoveResult.Moved) return
        val moved = state.siblings[fromIndex]
        val reordered = state.siblings.toMutableList().also {
            it.removeAt(fromIndex)
            it.add(toIndex, moved)
        }
        val persistedIds = reordered.map { it.id }
        if (!state.shuffleEnabled && originalSiblings.isNotEmpty()) {
            originalSiblings = originalSiblings.toMutableList().also { original ->
                val originalFrom = original.indexOfFirst { it.id == moved.id }
                if (originalFrom >= 0) {
                    original.removeAt(originalFrom)
                    original.add(toIndex.coerceIn(0, original.size), moved)
                }
            }
        }
        if (!state.shuffleEnabled) {
            saveQueueOrder(persistedIds)
        }
        _uiState.update {
            it.copy(
                siblings = reordered,
                currentIndex = result.newCurrentIndex,
                queueOrderIsManual = it.queueOrderIsManual || !state.shuffleEnabled,
            )
        }
        persistSessionSnapshot()
    }

    /**
     * 撤销最近一次队列移除：把记录条目插回 siblings 与 originalSiblings 并保持当前播放不变。
     * 无记录或条目已存在于 siblings 时仅清空记录（后者不重复插入）。
     * 插入位置：随机播放开启用移除时的队列下标，否则用原始队列下标，经 PlaybackQueuePolicy.restoreQueueItem 夹取并调整 currentIndex。
     * 恢复后清空撤销记录；重复调用无效果。
     */
    fun undoQueueRemoval() {
        val state = _uiState.value
        val undo = state.undoQueueRemoval ?: return
        if (state.siblings.any { it.id == undo.item.id }) {
            _uiState.update { it.copy(undoQueueRemoval = null) }
            persistSessionSnapshot()
            return
        }
        val insertionIndex = if (state.shuffleEnabled) undo.removedIndex else undo.originalIndex
        val result = PlaybackQueuePolicy.restoreQueueItem(
            currentIndex = state.currentIndex,
            size = state.siblings.size,
            restoredIndex = insertionIndex,
        )
        if (result !is QueueRestoreResult.Restored) return
        val restoredSiblings = state.siblings.toMutableList().also {
            it.add(result.restoredIndex, undo.item)
        }
        if (originalSiblings.none { it.id == undo.item.id }) {
            val originalInsertIndex = undo.originalIndex.coerceIn(0, originalSiblings.size)
            originalSiblings = originalSiblings.toMutableList().also {
                it.add(originalInsertIndex, undo.item)
            }
        }
        _uiState.update {
            it.copy(
                siblings = restoredSiblings,
                currentIndex = result.newCurrentIndex,
                undoQueueRemoval = null,
            )
        }
        persistSessionSnapshot()
    }

    /**
     * 显式恢复自动排序：清除已保存的手动顺序，按来源默认顺序重排当前队列并定位回当前媒体，
     * 同时关闭随机播放；当前项与播放进度不重新准备。
     */
    fun resetQueueOrder() {
        val state = _uiState.value
        if (state.siblings.isEmpty()) return
        clearSavedQueueOrder()
        val autoOrdered = applyQueueOrder(autoQueueOrderIds, state.siblings) { it.id }
        val currentId = state.item?.id
        val restoredIndex = autoOrdered.indexOfFirst { it.id == currentId }
            .takeIf { it >= 0 }
            ?: state.currentIndex.coerceIn(0, autoOrdered.lastIndex)
        originalSiblings = autoOrdered
        _uiState.update {
            it.copy(
                siblings = autoOrdered,
                currentIndex = restoredIndex,
                shuffleEnabled = false,
                queueOrderIsManual = false,
            )
        }
        persistSessionSnapshot()
    }

    /**
     * 清空播放队列：仅保留当前播放条目并停止对其他条目的连续播放，当前播放不中断、不重新准备。
     * 同时清除该队列已保存的手动顺序、关闭随机播放与撤销移除记录，并把来源默认顺序收敛为仅当前条目。
     */
    fun clearQueue() {
        val state = _uiState.value
        val current = state.item ?: return
        val onlyCurrentItem = state.siblings.size <= 1 && state.siblings.firstOrNull()?.id == current.id
        val noPendingQueueChange = onlyCurrentItem && !state.shuffleEnabled && !state.queueOrderIsManual
        if (noPendingQueueChange && state.undoQueueRemoval == null) return
        clearSavedQueueOrder()
        originalSiblings = listOf(current)
        autoQueueOrderIds = listOf(current.id)
        _uiState.update {
            it.copy(
                siblings = listOf(current),
                currentIndex = 0,
                shuffleEnabled = false,
                queueOrderIsManual = false,
                undoQueueRemoval = null,
            )
        }
        persistSessionSnapshot()
    }

    /** 记录当前队列的顺序持久化主标识与别名标识并同步主标识到 SavedStateHandle，进程恢复后仍可继续保存手动顺序。 */
    private fun setQueueOrderKey(key: String?, extraKeys: List<String> = emptyList()) {
        queueOrderKey = key
        queueOrderExtraKeys = if (key == null) emptyList() else extraKeys.distinct()
        if (key == null) {
            savedStateHandle?.remove<String>(KEY_QUEUE_ORDER_KEY)
            savedStateHandle?.remove<ArrayList<String>>(KEY_QUEUE_ORDER_EXTRA_KEYS)
        } else {
            savedStateHandle?.set(KEY_QUEUE_ORDER_KEY, key)
            savedStateHandle?.set(KEY_QUEUE_ORDER_EXTRA_KEYS, ArrayList(queueOrderExtraKeys))
        }
    }

    private fun queueOrderKeys(): List<String> = (listOfNotNull(queueOrderKey) + queueOrderExtraKeys).distinct()

    private fun saveQueueOrder(ids: List<Long>) {
        queueOrderKeys().forEach { key -> queueOrderStorage.save(key, ids) }
    }

    private fun clearSavedQueueOrder() {
        queueOrderKeys().forEach { key -> queueOrderStorage.clear(key) }
    }

    /** 读取持久化目录排序偏好供兄弟队列回退排序与队列标识还原；读取失败记录日志并回退名称自然升序。 */
    private suspend fun loadQueueSortPreference(): QueueSortPreference = try {
        queueSortPreferenceProvider()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: Exception) {
        AppLog.w(TAG, "读取目录排序偏好失败，回退默认排序", error)
        QueueSortPreference()
    }

    /** 按队列标识依次读取已保存顺序并应用到来源默认条目列表；全部无保存顺序时原样返回。 */
    private fun applySavedQueueOrder(
        items: List<MediaItemEntity>,
        queueKeys: List<String>,
    ): Pair<List<MediaItemEntity>, Boolean> {
        val saved = queueKeys.firstNotNullOfOrNull { key -> queueOrderStorage.load(key) } ?: return items to false
        return applyQueueOrder(saved, items) { it.id } to true
    }

    fun replayCurrent(persistProgress: Boolean = true) {
        val current = _uiState.value.item ?: return
        if (persistProgress && current.id > 0L) {
            latestPositions[current.id] = 0L
            repository.saveProgressInBackground(current.id, 0L)
        }
        _uiState.update {
            it.copy(
                startPositionMs = 0L,
                playRequestId = it.playRequestId + 1,
                errorMessage = null,
                loadError = null,
                endedBySleepTimer = false,
            )
        }
        persistSessionSnapshot()
    }

    /**
     * 播放错误后原位重试当前媒体：不切集、不清空也不写入进度。
     * 起点优先取本次会话内该条目最近记录的位置（经续播回退规则），否则沿用 state.startPositionMs；
     * playRequestId 递增驱动 PlayerScreen 重新 prepareAndPlay，errorMessage 归零。
     */
    fun retryCurrent() {
        val state = _uiState.value
        val current = state.item ?: return
        val latestPositionMs = latestPositions[current.id]
        val startPositionMs = if (latestPositionMs != null) {
            PlaybackResumePolicy.startPositionMs(
                latestPositionMs,
                current.durationMs,
                currentResumeRewindMs(),
            )
        } else {
            state.startPositionMs.coerceAtLeast(0L)
        }
        _uiState.update {
            it.copy(
                startPositionMs = startPositionMs,
                playRequestId = it.playRequestId + 1,
                errorMessage = null,
                loadError = null,
                endedBySleepTimer = false,
            )
        }
    }

    private fun switchToIndex(index: Int, prepareWhenInactive: Boolean = false) {
        val state = _uiState.value
        if (index !in state.siblings.indices) return
        val target = state.siblings[index]
        persistCurrentItemProgressBeforeSwitch()
        val savedPosition = latestPositions[target.id] ?: target.positionMs
        val startPositionMs = PlaybackResumePolicy.startPositionMs(
            savedPosition,
            target.durationMs,
            currentResumeRewindMs(),
        )
        val nextPlayRequestId = state.playRequestId + 1
        _uiState.update {
            it.copy(
                item = target,
                currentIndex = index,
                startPositionMs = startPositionMs,
                playRequestId = nextPlayRequestId,
                errorMessage = null,
                loadError = null,
                resumePaused = false,
                endedBySleepTimer = false,
            )
        }
        persistSessionSnapshot()
        if (prepareWhenInactive) {
            if (shouldPrepareQueueSwitchInSession(
                    hasPlaybackEngine = playbackEngine != null,
                    hasSettingsRepository = settingsRepository != null,
                )
            ) {
                prepareQueueSwitchInSession(
                    target = target,
                    startPositionMs = startPositionMs,
                    playRequestId = nextPlayRequestId,
                )
            }
        }
    }

    /** 队列切集前把当前引擎媒体进度落盘并更新会话位置缓存（无痕或时长未知时跳过）。 */
    private fun persistCurrentItemProgressBeforeSwitch() {
        val engine = playbackEngine ?: return
        val current = _uiState.value.item ?: return
        val player = engine.player
        if (player.currentMediaItem?.mediaId != current.id.toString()) return
        val durationMs = player.duration.takeIf { it > 0L } ?: current.durationMs
        val incognito = settingsRepository?.settings?.value?.incognitoPlayback == true
        val persistable = queueSwitchProgressToPersist(
            mediaId = current.id,
            positionMs = player.currentPosition.coerceAtLeast(0L),
            durationMs = durationMs,
            incognitoPlayback = incognito,
        ) ?: return
        recordPositionForItem(current.id, persistable, durationMs)
    }

    /** 不依赖播放页组合直接准备下一队列条目，供后台/离开播放页时的 MediaSession 队列命令切集。 */
    private fun prepareQueueSwitchInSession(
        target: MediaItemEntity,
        startPositionMs: Long,
        playRequestId: Int,
    ) {
        val engine = playbackEngine ?: return
        val settings = settingsRepository?.settings?.value ?: return
        val nextSpeed = SpeedScopePolicy.speedForNewMedia(
            settings.speedScope,
            settings.rememberedSpeed,
        )
        engine.clearExternalSubtitleForNextItem()
        resetTrackSelection(engine.player)
        applyTrackLanguagePreferences(
            player = engine.player,
            preferredAudioLanguage = settings.preferredAudioLanguage,
            preferredSubtitleLanguage = settings.preferredSubtitleLanguage,
        )
        engine.applyVolumeLevel(settings.appVolumeLevel)
        engine.prepareAndPlay(
            uri = target.uri,
            startPositionMs = startPositionMs.coerceAtLeast(0L),
            speed = PlaybackSpeedPolicy.effectiveSpeed(nextSpeed, false),
            title = target.title,
            displayTitle = target.title,
            mediaId = target.id,
            sessionSource = PlaybackSessionSource.QUEUE_NEXT,
        )
        markPlayRequestHandled(playRequestId)
    }

    companion object {
        private const val TAG = "PlayerViewModel"
        private const val KEY_SESSION_SNAPSHOT = "player_session_snapshot_v1"
        private const val KEY_ORIENTATION_OVERRIDE = "player_orientation_override_v1"
        private const val KEY_LAST_EXTERNAL_URI = "player_last_external_uri_v1"
        private const val KEY_QUEUE_ORDER_KEY = "player_queue_order_key_v1"
        private const val KEY_QUEUE_ORDER_EXTRA_KEYS = "player_queue_order_extra_keys_v1"

        internal fun factory(
            repository: MediaRepository,
            mediaId: Long,
            resumeRewindMs: Long = 0L,
            playbackEngine: PlaybackEngine? = null,
            settingsRepository: AppSettingsRepository? = null,
            sleepTimerStorage: SleepTimerStorage = NoOpSleepTimerStorage,
            queueOrderStorage: QueueOrderStorage = NoOpQueueOrderStorage,
            queueSortPreferenceProvider: suspend () -> QueueSortPreference = { QueueSortPreference() },
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                PlayerViewModel(
                    repository = repository,
                    mediaId = mediaId,
                    resumeRewindMs = resumeRewindMs,
                    savedStateHandle = createSavedStateHandle(),
                    playbackEngine = playbackEngine,
                    settingsRepository = settingsRepository,
                    sleepTimerStorage = sleepTimerStorage,
                    queueOrderStorage = queueOrderStorage,
                    queueSortPreferenceProvider = queueSortPreferenceProvider,
                )
            }
        }
    }
}
