/*
[INPUT]: 依赖 Media3 Player、data.AppSettingsRepository、data.MediaItemEntity、domain（AppSettings、IncognitoPolicy、PlaybackSpeedPolicy、SpeedScopePolicy）、playback.PlaybackEngine 与同包 PlayerAutoAdvanceController、PlayerSleepTimerCoordinator、PlayerUiState、resetTrackSelection、applyTrackLanguagePreferences
[OUTPUT]: 导出 internal PlayerBackgroundPlaybackController（主构造接收 Player、实时设置读取、下一条准备回调与结束回调供 JVM 单测注入替身；生产次构造绑定 PlaybackEngine 与 AppSettingsRepository；setForegroundEndHandler/release；监听共享 ExoPlayer STATE_ENDED，先按所有权规则与 mediaId 校验归属，前台处理器存在时转交播放页，否则 END_OF_CURRENT 消费睡眠定时并先调用 markEndedBySleepTimer 记录定时停止标志再暂停不连播，其他情况按实时设置与 ViewModel 队列执行自动连播/单曲重播并立即准备引擎，同一媒体重播经 shouldClearPlaybackForNextItem 判定保留外挂字幕与轨道覆盖、切到不同媒体仍清理，准备抛错记录日志且不标记已处理以便返回页面重准备暴露错误）、internal shouldHandlePlaybackEndedEvent 纯规则与 internal ActivePlaybackScreenRegistry 前台播放页归属登记
[POS]: ui/player 的后台播放结束协调器。由 PlayerViewModel 在持有引擎与设置仓库时创建并随 ViewModel 存活，不依赖 PlayerScreen 组合；离开播放页到设置/目录后仍执行播完自动连播与睡眠定时到期暂停，END_OF_CURRENT 停止经 markEndedBySleepTimer 回调写入 ViewModel 供返回播放页恢复结束语义；多个播放页实例共享播放器时旧 ViewModel 因非活跃归属且 mediaId 不匹配而静默，防止错误续播旧队列。 后台自动连播经 engine.prepareAndPlay 准备下一条媒体并标记播放会话来源为队列连播。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.media3.common.Player
import com.liyifan.oneframe.data.AppSettingsRepository
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.AppSettings
import com.liyifan.oneframe.domain.IncognitoPolicy
import com.liyifan.oneframe.domain.PlaybackSessionSource
import com.liyifan.oneframe.domain.PlaybackSpeedPolicy
import com.liyifan.oneframe.domain.SpeedScopePolicy
import com.liyifan.oneframe.playback.PlaybackEngine
import com.liyifan.oneframe.util.AppLog

/**
 * 播放结束事件归属规则：
 * - 当前 ViewModel 为活跃播放页时处理；
 * - 存在其他活跃播放页时静默，避免旧实例（即使残留前台处理器）抢占新播放页的结束事件；
 * - 无其他活跃播放页时，本页前台处理器或事件媒体 id 与当前条目一致才处理。
 */
internal fun shouldHandlePlaybackEndedEvent(
    eventMediaId: Long?,
    viewModelItemId: Long?,
    hasForegroundHandler: Boolean,
    isActivePlaybackScreen: Boolean,
    hasOtherActivePlaybackScreen: Boolean,
): Boolean {
    if (isActivePlaybackScreen) return true
    if (hasOtherActivePlaybackScreen) return false
    if (hasForegroundHandler) return true
    if (eventMediaId == null || viewModelItemId == null) return false
    return eventMediaId == viewModelItemId
}

/** 前台播放页归属登记：同一时刻仅有最近激活的播放页视为活跃，旧页面离开后自动解除。 */
internal object ActivePlaybackScreenRegistry {
    private var activeOwner: Any? = null

    @Synchronized
    fun activate(owner: Any) {
        activeOwner = owner
    }

    @Synchronized
    fun deactivate(owner: Any) {
        if (activeOwner === owner) activeOwner = null
    }

    @Synchronized
    fun isActive(owner: Any): Boolean = activeOwner === owner

    @Synchronized
    fun hasOtherActive(owner: Any): Boolean = activeOwner != null && activeOwner !== owner

    @Synchronized
    internal fun clearForTest() {
        activeOwner = null
    }
}

internal class PlayerBackgroundPlaybackController(
    private val player: Player,
    private val currentSettings: () -> AppSettings,
    private val prepareNextItem: (MediaItemEntity, Long, AppSettings) -> Boolean,
    private val currentState: () -> PlayerUiState,
    private val persistEndedProgress: (MediaItemEntity, Long) -> Unit,
    private val playIndex: (Int) -> Unit,
    private val replayCurrent: (Boolean) -> Unit,
    private val markPlayRequestHandled: (Int) -> Unit,
    private val sleepTimer: PlayerSleepTimerCoordinator? = null,
    private val markEndedBySleepTimer: () -> Unit = {},
    private val isActivePlaybackScreen: () -> Boolean = { false },
    private val hasOtherActivePlaybackScreen: () -> Boolean = { false },
) {
    constructor(
        engine: PlaybackEngine,
        settingsRepository: AppSettingsRepository,
        currentState: () -> PlayerUiState,
        persistEndedProgress: (MediaItemEntity, Long) -> Unit,
        playIndex: (Int) -> Unit,
        replayCurrent: (Boolean) -> Unit,
        markPlayRequestHandled: (Int) -> Unit,
        sleepTimer: PlayerSleepTimerCoordinator? = null,
        markEndedBySleepTimer: () -> Unit = {},
        isActivePlaybackScreen: () -> Boolean = { false },
        hasOtherActivePlaybackScreen: () -> Boolean = { false },
    ) : this(
        player = engine.player,
        currentSettings = { settingsRepository.settings.value },
        prepareNextItem = { item, startPositionMs, liveSettings ->
            prepareBackgroundAutoAdvanceItem(
                engine = engine,
                player = engine.player,
                item = item,
                startPositionMs = startPositionMs,
                liveSettings = liveSettings,
            )
        },
        currentState = currentState,
        persistEndedProgress = persistEndedProgress,
        playIndex = playIndex,
        replayCurrent = replayCurrent,
        markPlayRequestHandled = markPlayRequestHandled,
        sleepTimer = sleepTimer,
        markEndedBySleepTimer = markEndedBySleepTimer,
        isActivePlaybackScreen = isActivePlaybackScreen,
        hasOtherActivePlaybackScreen = hasOtherActivePlaybackScreen,
    )

    @Volatile
    private var foregroundEndHandler: (() -> Unit)? = null

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                handlePlaybackEnded()
            }
        }
    }

    init {
        player.addListener(listener)
    }

    fun setForegroundEndHandler(handler: (() -> Unit)?) {
        foregroundEndHandler = handler
    }

    fun release() {
        foregroundEndHandler = null
        player.removeListener(listener)
    }

    private fun handlePlaybackEnded() {
        val handler = foregroundEndHandler
        if (!shouldHandlePlaybackEndedEvent(
                eventMediaId = player.currentMediaItem?.mediaId?.toLongOrNull(),
                viewModelItemId = currentState().item?.id,
                hasForegroundHandler = handler != null,
                isActivePlaybackScreen = isActivePlaybackScreen(),
                hasOtherActivePlaybackScreen = hasOtherActivePlaybackScreen(),
            )
        ) {
            return
        }
        if (handler != null) {
            handler()
            return
        }
        if (sleepTimer?.consumeEndOfCurrentStop() == true) {
            markEndedBySleepTimer()
            runCatching { player.pause() }
                .onFailure { AppLog.w(TAG, "睡眠定时播完当前暂停失败", it) }
            return
        }
        val autoAdvance = PlayerAutoAdvanceController(
            currentState = currentState,
            currentSettings = currentSettings,
            persistEndedProgress = {
                val liveSettings = currentSettings()
                if (IncognitoPolicy.shouldPersistProgress(liveSettings.incognitoPlayback)) {
                    val item = currentState().item
                    val durationMs = player.duration.takeIf { it > 0L } ?: item?.durationMs ?: 0L
                    if (item != null && durationMs > 0L) {
                        persistEndedProgress(item, durationMs)
                    }
                }
            },
            playIndex = playIndex,
            replayCurrent = { persist -> replayCurrent(persist) },
            prepareItem = { item, startPositionMs, playRequestId, liveSettings ->
                if (prepareNextItem(item, startPositionMs, liveSettings)) {
                    markPlayRequestHandled(playRequestId)
                }
            },
            showEnded = {},
        )
        autoAdvance.onPlaybackEnded(endedBySleepTimer = false)
    }
}

private const val TAG = "PlayerBackgroundPlaybackController"

/** 不依赖界面重组，直接将下一条媒体交给共享引擎准备并播放；准备失败记录 AppLog 并返回 false。 */
private fun prepareBackgroundAutoAdvanceItem(
    engine: PlaybackEngine,
    player: Player,
    item: MediaItemEntity,
    startPositionMs: Long,
    liveSettings: AppSettings,
): Boolean {
    val nextSpeed = SpeedScopePolicy.speedForNewMedia(
        liveSettings.speedScope,
        liveSettings.rememberedSpeed,
    )
    val currentMedia = player.currentMediaItem
    if (shouldClearPlaybackForNextItem(
            itemId = item.id,
            itemUri = item.uri,
            engineMediaId = currentMedia?.mediaId,
            engineMediaUri = currentMedia?.localConfiguration?.uri?.toString(),
        )
    ) {
        engine.clearExternalSubtitleForNextItem()
        resetTrackSelection(player)
    }
    applyTrackLanguagePreferences(
        player = player,
        preferredAudioLanguage = liveSettings.preferredAudioLanguage,
        preferredSubtitleLanguage = liveSettings.preferredSubtitleLanguage,
    )
    val prepared = runCatching {
        engine.prepareAndPlay(
            uri = item.uri,
            startPositionMs = startPositionMs.coerceAtLeast(0L),
            speed = PlaybackSpeedPolicy.effectiveSpeed(nextSpeed, false),
            title = item.title,
            displayTitle = item.title,
            mediaId = item.id,
            sessionSource = PlaybackSessionSource.QUEUE_NEXT,
        )
    }
    val failure = prepared.exceptionOrNull()
    if (failure != null) {
        AppLog.w(TAG, "后台自动连播准备媒体失败 mediaId=${item.id}", failure)
        return false
    }
    return true
}
