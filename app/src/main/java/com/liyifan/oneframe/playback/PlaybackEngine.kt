/*
[INPUT]: 依赖 android.app.Activity、android.app.Application、android.content.Context、android.net.Uri、android.media.audiofx.Equalizer、android.os（Handler、Looper）、java.io.File、java.util.concurrent（Executors、atomic.AtomicInteger）、Media3 ExoPlayer/Player、DefaultRenderersFactory、DefaultAudioSink、AudioSink、DefaultLoadControl、DefaultMediaSourceFactory、DefaultDataSource、DefaultHttpDataSource、DefaultLoadErrorHandlingPolicy、TrackSelectionOverride、Tracks、C、AudioAttributes、MediaItem、util.AppLog、OneFrameApplication、domain.VolumeGainPolicy、domain.AudioEqualizerPolicy、domain.EqualizerPreset、domain.PlaybackTransportPolicy、domain.PlaybackSpeedPolicy、domain.SettingsCodec、domain.SubtitleFilePolicy、domain.PlaybackSessionPolicy、domain.PlaybackSessionSource、domain.PlaybackSessionStore、kotlinx.coroutines（CompletableDeferred、CoroutineScope、Dispatchers、Job、SupervisorJob、delay、isActive、launch、withContext）；依赖同包 GainAudioProcessor、PlaybackSessionRecorder、ExternalSubtitleAttachPolicy（EXTERNAL_SUBTITLE_TRACK_ID、ExternalSubtitleAttachTarget、ExternalSubtitleAttachOutcome、ExternalSubtitleSourceIdentity、externalSubtitleSourceRevisionKey、ExternalSubtitleSelectionAction、isExternalSubtitleAttachTargetCurrent、resolveExternalSubtitleSelectionAction）、shouldPauseOnActivityStop 与 AppInitiatedActivityLaunchState
[OUTPUT]: 导出 PlaybackEngine（单例播放内核，按 URI 切换本地/网络唤醒模式，配置网络 HTTP 超时/重试与起播/最大缓冲阈值，内置软限幅软件增益处理器，支持外挂字幕验证/编码归一化/一次性强制选中/移除时从 MediaItem 去掉字幕配置、attachExternalSubtitle(forceSelect) 按期望 mediaId/URI 与 isTargetStillCurrent 在 IO 前后校验目标并返回 ExternalSubtitleAttachOutcome、记录已附加字幕原始 URI 并在同源字幕已附加时跳过重建、均衡器与频段 Binder 写入全部经专用单线程执行器 off-main 串行执行（按 ExoPlayer audioSessionId 绑定并在会话变化时重绑 Android Equalizer，同状态跳过重复频段写入），restoreEqualizerState/restoreEqualizerStateAwaiting/ensureEqualizerAwaiting 与当前增益读取，失败记录 AppLog 并降级；prepareAndPlay 可写入标题/艺术家（默认应用名）/封面地址元数据供系统媒体通知与锁屏展示，并可按 playWhenReady=false 仅准备不自动开播（进程恢复暂停态），可选 sessionSource 标记手动/自动续播/队列连播并在可选 playbackSessionStore 非空时经 PlaybackSessionRecorder 记录播放会话（播放中每 2 秒节流 tick 记录连续区间、seek 结束旧段并另起锚点、暂停/切集/停止落库并结束会话、无痕丢弃会话、跳过非正 mediaId）；ensurePreparedForPlayback/playFromCurrentState 供挂件、磁贴与画中画从 STATE_ENDED（先 seekToDefaultPosition）或 STATE_IDLE（prepare）安全恢复播放；自动处理拔耳机暂停；播放状态变更经 400ms 防抖合并刷新桌面挂件；acquireScreenProgressObserver/releaseScreenProgressObserver/isScreenProgressObserverActive 统计前台播放页进度观察者以协调服务兜底写进度；注册应用级 ActivityLifecycleCallbacks 在非配置重建、非画中画且非短窗口内结果型应用内主动启动外部 Activity 暂停抑制（consumeForPauseSuppression 一次性消费）期间的后台 STOP 按 backgroundPlayback 设置暂停播放），导出 LocalPlaybackEngine 与惰性提供者 LocalPlaybackEngineProvider 与纯函数 equalizerBandRangeFromMb/equalizerMappedBandLevelsMb/equalizerStateSignature
[POS]: playback 层的全局播放引擎。倍速写入经 PlaybackSpeedPolicy.playbackParameters 并按设置仓库 speedPreservePitch 决定保持音高或让音调跟随倍速。AppContainer 创建唯一 ExoPlayer；MainActivity 经 LocalPlaybackEngineProvider 在播放页首次组合时惰性获取该引擎，PlayerScreen 通过 LocalPlaybackEngine 或提供者复用它以支持息屏/后台播放，并统一应用 0–200% 应用内音量；存在前台播放页进度观察者时 PlaybackService 跳过兜底落盘避免重复写入；外挂字幕在 IO 线程读取并按 BOM/UTF-8/UTF-16/GB18030 解码、校验结构，非 UTF-8 内容写入缓存 UTF-8 副本；以 MediaItem.SubtitleConfiguration（固定 track id）附加并经 player.replaceMediaItem 原位替换当前媒体项，随外挂字幕源变化的 customCacheKey 驱动 Media3 仅在字幕增删/变换时于当前位置重建媒体源、元数据未变时原地更新，不调用 setMediaItem 重置播放状态，IO 返回后与替换媒体项前按 ExternalSubtitleAttachPolicy 复核当前播放媒体与期望目标一致，不匹配时删除临时文件并返回 TARGET_CHANGED 防旧字幕覆盖当前播放；onTracksChanged 只在附加后的一站式强制标记下选中外挂文本轨一次，并通过 ExternalSubtitleSelectionAction 尊重用户已关闭字幕或其他文本轨覆盖；移除外挂字幕从当前 MediaItem 去掉外挂 SubtitleConfiguration 并经 replaceMediaItem 保持播放位置、速度与播放状态；isExternalSubtitleAttached 判定当前媒体是否已附加同源外挂字幕，避免旋转/返回页面重复重建与重缓冲；均衡器以 5 段预设 dB 表或自定义 5 段增益映射到设备实际段数与毫贝范围，Equalizer 创建、频段 setBandLevel、开关与释放均在 oneframe-equalizer 单线程执行器串行执行，期望状态由锁保护并以 epoch 丢弃释放后的过期同步任务，onAudioSessionIdChanged 自动重绑，stopAndClear 时关闭并释放避免残留影响其他应用；后台暂停生命周期回调不依赖界面组合，配置重建、画中画与文档选择器/权限授权等结果型应用内主动启动外部 Activity 短窗口内不暂停，分享/外部打开/浏览器/系统设置等单向启动不抑制暂停；挂件刷新、均衡器、字幕与播放会话记录等异常路径记录 AppLog 后降级。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.playback

import android.app.Activity
import android.app.Application
import android.content.Context
import android.media.audiofx.Equalizer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import com.liyifan.oneframe.OneFrameApplication
import com.liyifan.oneframe.domain.AudioEqualizerPolicy
import com.liyifan.oneframe.domain.EqualizerPreset
import com.liyifan.oneframe.domain.PlaybackSessionPolicy
import com.liyifan.oneframe.domain.PlaybackSessionSource
import com.liyifan.oneframe.domain.PlaybackSessionStore
import com.liyifan.oneframe.domain.PlaybackSpeedPolicy
import com.liyifan.oneframe.domain.PlaybackTransportPolicy
import com.liyifan.oneframe.domain.SettingsCodec
import com.liyifan.oneframe.domain.SubtitleFilePolicy
import com.liyifan.oneframe.domain.VolumeGainPolicy
import com.liyifan.oneframe.util.AppLog
import com.liyifan.oneframe.widget.ContinueWatchingWidgetProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/** 将设备均衡器毫贝范围换算为向上向外取整的 dB 区间；范围无效返回空区间。 */
internal fun equalizerBandRangeFromMb(lowMb: Int, highMb: Int): IntRange {
    val minMb = minOf(lowMb, highMb)
    val maxMb = maxOf(lowMb, highMb)
    val minDb = kotlin.math.floor(minMb / 100.0).toInt()
    val maxDb = kotlin.math.ceil(maxMb / 100.0).toInt()
    return minDb..maxDb
}

/** 按预设或自定义 5 段增益映射到设备实际段数并夹取到毫贝范围，返回逐段写入值。 */
internal fun equalizerMappedBandLevelsMb(
    preset: EqualizerPreset,
    customBands: List<Short>,
    bandCount: Int,
    minMb: Int,
    maxMb: Int,
): List<Short> {
    if (bandCount <= 0) return emptyList()
    val sourceValues = if (preset == EqualizerPreset.CUSTOM) {
        AudioEqualizerPolicy.normalizeValues(EqualizerPreset.CUSTOM, customBands)
    } else {
        AudioEqualizerPolicy.valuesFor(preset)
    }
    val lowMb = minOf(minMb, maxMb)
    val highMb = maxOf(minMb, maxMb)
    return AudioEqualizerPolicy.mapValuesToBandCount(sourceValues, bandCount).map { levelDb ->
        (levelDb.toInt() * 100).coerceIn(lowMb, highMb).toShort()
    }
}

/** 均衡器已应用状态签名：会话、开关、预设与归一化增益一致时跳过重复频段写入。 */
internal fun equalizerStateSignature(
    sessionId: Int,
    enabled: Boolean,
    preset: EqualizerPreset,
    customBands: List<Short>,
): String {
    val values = if (preset == EqualizerPreset.CUSTOM) {
        AudioEqualizerPolicy.normalizeValues(EqualizerPreset.CUSTOM, customBands)
    } else {
        AudioEqualizerPolicy.valuesFor(preset)
    }
    return "$sessionId|$enabled|${preset.name}|${values.joinToString(",")}"
}

@androidx.annotation.OptIn(UnstableApi::class)
class PlaybackEngine(
    context: Context,
    private val playbackSessionStore: PlaybackSessionStore? = null,
) {
    private val appContext: Context = context.applicationContext
    private val gainProcessor = GainAudioProcessor()
    private val sessionRecorder: PlaybackSessionRecorder? = playbackSessionStore?.let { store ->
        PlaybackSessionRecorder(store)
    }
    private val sessionScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var sessionTickJob: Job? = null
    private var preparedSessionMediaId: Long? = null
    private var preparedSessionSource: PlaybackSessionSource = PlaybackSessionSource.MANUAL

    private val renderersFactory = object : DefaultRenderersFactory(appContext) {
        override fun buildAudioSink(
            context: Context,
            enableFloatOutput: Boolean,
            enableAudioTrackPlaybackParams: Boolean,
        ): AudioSink = DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            .setAudioProcessors(arrayOf<androidx.media3.common.audio.AudioProcessor>(gainProcessor))
            .build()
    }

    private val mediaSourceFactory = DefaultMediaSourceFactory(
        DefaultDataSource.Factory(
            appContext,
            DefaultHttpDataSource.Factory()
                .setConnectTimeoutMs(PlaybackTransportPolicy.NETWORK_CONNECT_TIMEOUT_MS)
                .setReadTimeoutMs(PlaybackTransportPolicy.NETWORK_READ_TIMEOUT_MS),
        ),
    ).setLoadErrorHandlingPolicy(
        DefaultLoadErrorHandlingPolicy(PlaybackTransportPolicy.NETWORK_LOAD_ERROR_RETRY_COUNT),
    )

    private val loadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            PlaybackTransportPolicy.LOAD_CONTROL_MIN_BUFFER_MS,
            PlaybackTransportPolicy.LOAD_CONTROL_MAX_BUFFER_MS,
            PlaybackTransportPolicy.LOAD_CONTROL_BUFFER_FOR_PLAYBACK_MS,
            PlaybackTransportPolicy.LOAD_CONTROL_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS,
        )
        .build()

    val player: ExoPlayer = ExoPlayer.Builder(appContext, renderersFactory)
        .setMediaSourceFactory(mediaSourceFactory)
        .setLoadControl(loadControl)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            true,
        )
        .build()

    init {
        player.setWakeMode(C.WAKE_MODE_LOCAL)
        player.setHandleAudioBecomingNoisy(true)
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                refreshExternalSurfaces()
                handleSessionPlayingChanged(isPlaying)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                applyWakeModeForUri(mediaItem?.localConfiguration?.uri?.toString())
                refreshExternalSurfaces()
                handleSessionMediaTransition()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY || playbackState == Player.STATE_ENDED) {
                    refreshExternalSurfaces()
                }
                if (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) {
                    stopSessionTick()
                }
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                    handleSessionSeek(oldPosition.positionMs, newPosition.positionMs)
                }
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (isEqualizerEnabled() && audioSessionId != 0) {
                    requestEqualizerSync(audioSessionId)
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                ensureExternalSubtitleSelected(tracks)
            }
        })
        registerBackgroundPauseCallbacks()
    }

    /**
     * 应用级 Activity 生命周期监听：主 Activity 真正退到后台（非配置重建、非画中画）且
     * backgroundPlayback 关闭时暂停共享 ExoPlayer，不依赖 PlayerScreen 组合。
     */
    private fun registerBackgroundPauseCallbacks() {
        val application = appContext as? Application ?: return
        application.registerActivityLifecycleCallbacks(
            object : Application.ActivityLifecycleCallbacks {
                override fun onActivityStopped(activity: Activity) {
                    val isInPictureInPicture = runCatching { activity.isInPictureInPictureMode }
                        .getOrDefault(false)
                    val isChangingConfigurations = activity.isChangingConfigurations
                    val backgroundPlayback = runCatching {
                        (appContext.applicationContext as? OneFrameApplication)
                            ?.container
                            ?.settingsRepository
                            ?.settings
                            ?.value
                            ?.backgroundPlayback
                    }.getOrNull() ?: return
                    val wouldPauseWithoutLaunch = !backgroundPlayback &&
                        !isInPictureInPicture &&
                        !isChangingConfigurations
                    val isAppInitiatedActivityLaunch = wouldPauseWithoutLaunch &&
                        AppInitiatedActivityLaunchState.consumeForPauseSuppression()
                    if (shouldPauseOnActivityStop(
                            backgroundPlayback = backgroundPlayback,
                            isInPictureInPicture = isInPictureInPicture,
                            isChangingConfigurations = isChangingConfigurations,
                            isAppInitiatedActivityLaunch = isAppInitiatedActivityLaunch,
                        )
                    ) {
                        runCatching { player.pause() }
                            .onFailure { AppLog.w(TAG, "后台暂停播放失败", it) }
                    }
                }

                override fun onActivityCreated(activity: Activity, savedInstanceState: android.os.Bundle?) = Unit
                override fun onActivityStarted(activity: Activity) = Unit
                override fun onActivityResumed(activity: Activity) = Unit
                override fun onActivityPaused(activity: Activity) = Unit
                override fun onActivitySaveInstanceState(activity: Activity, outState: android.os.Bundle) = Unit
                override fun onActivityDestroyed(activity: Activity) = Unit
            },
        )
    }

    /** 网络直链使用 WAKE_MODE_NETWORK 同时持有 WifiLock，本地媒体保持 WAKE_MODE_LOCAL。 */
    private fun applyWakeModeForUri(uri: String?) {
        val mode = if (PlaybackTransportPolicy.isRemoteUri(uri)) {
            C.WAKE_MODE_NETWORK
        } else {
            C.WAKE_MODE_LOCAL
        }
        runCatching { player.setWakeMode(mode) }
    }

    /** 读取设置仓库的保持音高开关；容器不可用时回落默认开启。 */
    private fun currentSpeedPreservePitch(): Boolean = runCatching {
        (appContext.applicationContext as? OneFrameApplication)
            ?.container
            ?.settingsRepository
            ?.settings
            ?.value
            ?.speedPreservePitch
    }.getOrNull() ?: SettingsCodec.DEFAULT_SPEED_PRESERVE_PITCH

    /** 当前媒体项附加的外挂字幕配置；无外挂字幕时为 null。 */
    private var externalSubtitleConfig: MediaItem.SubtitleConfiguration? = null

    /** 当前外挂字幕对应的原始字幕 URI（变换前），用于判定同源字幕是否已附加。 */
    private var externalSubtitleSourceUri: String? = null

    /** 外挂字幕选中一次性标记：仅在主动附加或首次出现外挂轨时强制选中一次，之后尊重用户选择。 */
    private var externalSubtitleForceSelectionPending: Boolean = false

    /** 非 UTF-8 字幕改写为 UTF-8 后生成的缓存文件；切换字幕或清理会话时删除。 */
    private var currentSubtitleTempFile: File? = null
    private val staleSubtitleTempFiles = mutableSetOf<File>()

    /** 均衡器专用单线程执行器：Equalizer 创建、频段写入、开关与释放全部在 IO 线程串行执行，避免阻塞主线程 Binder。 */
    private val equalizerExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "oneframe-equalizer").apply { isDaemon = true }
    }
    private val equalizerLock = Any()

    /** 系统均衡器句柄与已应用签名仅在 equalizerExecutor 线程访问；设备不支持时为 null。 */
    private var equalizer: Equalizer? = null
    private var equalizerBoundSessionId: Int = 0
    private var equalizerAppliedSignature: String? = null

    /** 期望均衡器状态与请求信息由 equalizerLock 保护，可在任意线程更新。 */
    private var equalizerEnabled: Boolean = AudioEqualizerPolicy.DEFAULT_ENABLED
    private var equalizerPreset: EqualizerPreset = AudioEqualizerPolicy.DEFAULT_PRESET
    private var equalizerCustomBands: List<Short> =
        AudioEqualizerPolicy.valuesFor(EqualizerPreset.FLAT)
    private var equalizerRequestSessionId: Int = 0
    private var equalizerAllowBindWhenDisabled: Boolean = true
    private var equalizerEpoch: Int = 0

    /** 供主线程读取的均衡器能力缓存，由 equalizerExecutor 线程写入。 */
    @Volatile
    private var equalizerAvailable: Boolean = false

    @Volatile
    private var equalizerBandCountCache: Int = 0

    @Volatile
    private var equalizerBandRangeCache: IntRange? = null

    /** 设备支持状态：null 未知、true 可绑定、false 不支持或初始化失败。 */
    @Volatile
    private var equalizerSupported: Boolean? = null

    private data class EqualizerDesiredState(
        val enabled: Boolean,
        val preset: EqualizerPreset,
        val customBands: List<Short>,
    )

    /** 桌面挂件播放状态刷新经主线程防抖合并，避免连续播放状态回调触发广播风暴。 */
    private val mainHandler = Handler(Looper.getMainLooper())
    private val widgetRefreshRunnable = Runnable { updateWidgetsNow() }

    /**
     * 前台播放页进度观察者计数：播放页自身的进度轮询负责落盘期间，
     * PlaybackService 的兜底进度观察跳过写入，避免同一媒体重复落盘。
     */
    private val screenProgressObservers = AtomicInteger(0)

    fun acquireScreenProgressObserver() {
        screenProgressObservers.incrementAndGet()
    }

    fun releaseScreenProgressObserver() {
        screenProgressObservers.updateAndGet { count -> (count - 1).coerceAtLeast(0) }
    }

    fun isScreenProgressObserverActive(): Boolean = screenProgressObservers.get() > 0

    /** 播放状态变化时防抖刷新桌面小组件播放/暂停按钮（无挂件时 updateAll 直接返回）。 */
    private fun refreshExternalSurfaces() {
        mainHandler.removeCallbacks(widgetRefreshRunnable)
        mainHandler.postDelayed(widgetRefreshRunnable, WIDGET_REFRESH_DEBOUNCE_MS)
    }

    private fun updateWidgetsNow() {
        try {
            ContinueWatchingWidgetProvider.updateAll(appContext)
        } catch (error: Exception) {
            AppLog.w(TAG, "刷新桌面挂件失败", error)
        }
    }

    /** 应用 0–200% 应用内音量：先写入软件增益再写入播放器音量，跨 100% 边界不产生瞬时尖峰或跌落。 */
    fun applyVolumeLevel(level: Float) {
        gainProcessor.setGain(VolumeGainPolicy.softwareGain(level))
        player.volume = VolumeGainPolicy.playerVolume(level)
    }

    fun isEqualizerEnabled(): Boolean = synchronized(equalizerLock) { equalizerEnabled }

    fun currentEqualizerPreset(): EqualizerPreset = synchronized(equalizerLock) { equalizerPreset }

    /** 当前生效的 5 段增益（dB）：CUSTOM 返回自定义值，其他预设返回预设表。 */
    fun currentEqualizerBandValues(): List<Int> = synchronized(equalizerLock) {
        equalizerBandValuesLocked(equalizerPreset, equalizerCustomBands).map { it.toInt() }
    }

    private fun equalizerBandValuesLocked(
        preset: EqualizerPreset,
        customBands: List<Short>,
    ): List<Short> = if (preset == EqualizerPreset.CUSTOM) {
        AudioEqualizerPolicy.normalizeValues(EqualizerPreset.CUSTOM, customBands)
    } else {
        AudioEqualizerPolicy.valuesFor(preset)
    }

    fun isEqualizerAvailable(): Boolean = equalizerAvailable

    /** 均衡器实际可用段数；尚未绑定或不可用时返回 0（读取缓存值，不访问 Binder）。 */
    fun equalizerBandCount(): Int = equalizerBandCountCache

    /** 均衡器实际增益范围（dB，向上向外取整）；不可用时返回 null（读取缓存值，不访问 Binder）。 */
    fun equalizerBandRange(): IntRange? = equalizerBandRangeCache

    /**
     * 请求在均衡器专用线程延迟创建或重建系统均衡器并应用最新状态：
     * session 为 0 时等待音频轨创建；设备不支持或创建失败时后台静默降级并记录日志。
     * 调用线程不执行任何 Equalizer Binder 操作。
     */
    fun ensureEqualizer(): Boolean {
        val sessionId = readAudioSessionId()
        if (sessionId == 0) return equalizerAvailable
        requestEqualizerSync(sessionId)
        return equalizerSupported != false
    }

    /** 挂起等待均衡器在 IO 线程完成绑定并应用当前期望状态，返回是否绑定成功。 */
    suspend fun ensureEqualizerAwaiting(): Boolean {
        val sessionId = readAudioSessionId()
        return awaitEqualizerSync(sessionId)
    }

    /** 开启或关闭均衡器；开关写入在均衡器专用线程执行。 */
    fun setEqualizerEnabled(enabled: Boolean): Boolean {
        updateEqualizerDesired { current -> current.copy(enabled = enabled) }
        val sessionId = readAudioSessionId()
        requestEqualizerSync(sessionId, allowBindWhenDisabled = enabled)
        if (!enabled) return true
        val optimistic = if (sessionId == 0) equalizerAvailable else equalizerSupported != false
        if (!optimistic) updateEqualizerDesired { current -> current.copy(enabled = false) }
        return optimistic
    }

    /**
     * 恢复持久化的均衡器期望状态：记录开关、预设与 5 段自定义增益并请求后台绑定应用；
     * 关闭时不主动绑定。返回当前乐观绑定结果，需要等待真实绑定结果时使用 [restoreEqualizerStateAwaiting]。
     */
    fun restoreEqualizerState(
        enabled: Boolean,
        preset: EqualizerPreset,
        bandValues: List<Int>,
    ): Boolean {
        val normalized = AudioEqualizerPolicy.normalizeBandValues(bandValues).map { it.toShort() }
        updateEqualizerDesired { current ->
            current.copy(
                enabled = enabled,
                preset = preset,
                customBands = normalized,
            )
        }
        val sessionId = readAudioSessionId()
        requestEqualizerSync(sessionId, allowBindWhenDisabled = enabled)
        if (!enabled) return false
        val optimistic = if (sessionId == 0) equalizerAvailable else equalizerSupported != false
        if (!optimistic && sessionId != 0) {
            updateEqualizerDesired { current -> current.copy(enabled = false) }
        }
        return optimistic
    }

    /**
     * 挂起等待持久化均衡器状态在 IO 线程真实绑定并应用：关闭时不主动绑定并返回 false；
     * 会话就绪但绑定/应用失败时保持关闭并返回 false。
     */
    suspend fun restoreEqualizerStateAwaiting(
        enabled: Boolean,
        preset: EqualizerPreset,
        bandValues: List<Int>,
    ): Boolean {
        val normalized = AudioEqualizerPolicy.normalizeBandValues(bandValues).map { it.toShort() }
        updateEqualizerDesired { current ->
            current.copy(
                enabled = enabled,
                preset = preset,
                customBands = normalized,
            )
        }
        val sessionId = readAudioSessionId()
        if (!enabled) {
            awaitEqualizerSync(sessionId, allowBindWhenDisabled = false)
            return false
        }
        val bound = awaitEqualizerSync(sessionId, allowBindWhenDisabled = true)
        if (!bound && sessionId != 0) {
            updateEqualizerDesired { current -> current.copy(enabled = false) }
        }
        return bound
    }

    /**
     * 应用预设并开启均衡器。
     * CUSTOM 且传入 customBands 时更新自定义 5 段增益（非法列表回退全 0）；
     * CUSTOM 且未传入时沿用上次保存的自定义增益（初始全 0）。
     */
    fun applyEqualizerPreset(
        preset: EqualizerPreset,
        customBands: List<Short>? = null,
    ): Boolean {
        updateEqualizerDesired { current ->
            EqualizerDesiredState(
                enabled = true,
                preset = preset,
                customBands = if (preset == EqualizerPreset.CUSTOM && customBands != null) {
                    AudioEqualizerPolicy.normalizeValues(preset, customBands)
                } else {
                    current.customBands
                },
            )
        }
        return requestEqualizerSyncForDesiredEnabled()
    }

    /**
     * 应用自定义 5 段增益（dB）并开启均衡器：逐段夹取后按设备实际段数映射，
     * 再按设备毫贝范围夹取写入；设备不支持或会话未就绪时安全返回 false，不抛异常。
     * 传入值恰好匹配某个内置预设时，当前预设同步归为该预设。
     */
    fun applyEqualizerBandValues(values: List<Int>): Boolean {
        val normalized = AudioEqualizerPolicy.normalizeBandValues(values)
        val assigned = AudioEqualizerPolicy.assignedPresetAfterManualEdit(normalized)
        updateEqualizerDesired { current ->
            EqualizerDesiredState(
                enabled = true,
                preset = assigned,
                customBands = normalized.map { it.toShort() },
            )
        }
        return requestEqualizerSyncForDesiredEnabled()
    }

    private fun requestEqualizerSyncForDesiredEnabled(): Boolean {
        val sessionId = readAudioSessionId()
        requestEqualizerSync(sessionId)
        val optimistic = (sessionId != 0 || equalizerAvailable) && equalizerSupported != false
        if (!optimistic) {
            updateEqualizerDesired { current -> current.copy(enabled = false) }
        }
        return optimistic
    }

    /** 关闭并释放系统均衡器句柄（在均衡器专用线程执行）；不重置期望的开关与预设状态。 */
    fun releaseEqualizer() {
        synchronized(equalizerLock) {
            equalizerEpoch++
            equalizerRequestSessionId = 0
        }
        equalizerExecutor.execute { performEqualizerRelease() }
    }

    private fun updateEqualizerDesired(transform: (EqualizerDesiredState) -> EqualizerDesiredState) {
        synchronized(equalizerLock) {
            val current = EqualizerDesiredState(
                enabled = equalizerEnabled,
                preset = equalizerPreset,
                customBands = equalizerCustomBands,
            )
            val updated = transform(current)
            equalizerEnabled = updated.enabled
            equalizerPreset = updated.preset
            equalizerCustomBands = updated.customBands
        }
    }

    private fun readAudioSessionId(): Int = try {
        player.audioSessionId
    } catch (error: Exception) {
        AppLog.w(TAG, "读取音频会话 ID 失败", error)
        0
    }

    /** 提交后台均衡器同步任务；epoch 在释放/停止时推进，使过期的排队同步任务直接跳过。 */
    private fun requestEqualizerSync(
        sessionId: Int,
        allowBindWhenDisabled: Boolean = true,
    ) {
        val epoch = synchronized(equalizerLock) {
            if (sessionId != 0) equalizerRequestSessionId = sessionId
            equalizerAllowBindWhenDisabled = allowBindWhenDisabled
            equalizerEpoch
        }
        equalizerExecutor.execute {
            if (!isEqualizerEpochCurrent(epoch)) return@execute
            performEqualizerSync()
        }
    }

    private suspend fun awaitEqualizerSync(
        sessionId: Int,
        allowBindWhenDisabled: Boolean = true,
    ): Boolean {
        val epoch = synchronized(equalizerLock) {
            if (sessionId != 0) equalizerRequestSessionId = sessionId
            equalizerAllowBindWhenDisabled = allowBindWhenDisabled
            equalizerEpoch
        }
        val deferred = CompletableDeferred<Boolean>()
        equalizerExecutor.execute {
            val ok = if (isEqualizerEpochCurrent(epoch)) performEqualizerSync() else false
            deferred.complete(ok)
        }
        return deferred.await()
    }

    private fun isEqualizerEpochCurrent(epoch: Int): Boolean = synchronized(equalizerLock) { epoch == equalizerEpoch }

    private fun performEqualizerSync(): Boolean {
        val snapshot = synchronized(equalizerLock) {
            EqualizerSyncSnapshot(
                sessionId = equalizerRequestSessionId,
                allowBindWhenDisabled = equalizerAllowBindWhenDisabled,
                desired = EqualizerDesiredState(
                    enabled = equalizerEnabled,
                    preset = equalizerPreset,
                    customBands = equalizerCustomBands,
                ),
            )
        }
        val targetSessionId = if (snapshot.sessionId != 0) {
            snapshot.sessionId
        } else {
            equalizerBoundSessionId
        }
        if (targetSessionId == 0) {
            equalizerAvailable = equalizer != null
            return equalizerAvailable
        }
        var freshBind = false
        val existing = equalizer
        if (existing == null || equalizerBoundSessionId != targetSessionId) {
            if (existing != null) releaseEqualizerHandle(existing)
            equalizer = null
            equalizerBoundSessionId = 0
            equalizerAppliedSignature = null
            if (!snapshot.desired.enabled && !snapshot.allowBindWhenDisabled) {
                equalizerAvailable = false
                equalizerBandCountCache = 0
                equalizerBandRangeCache = null
                return false
            }
            val created = try {
                Equalizer(0, targetSessionId)
            } catch (error: Exception) {
                AppLog.w(TAG, "创建系统均衡器失败 sessionId=$targetSessionId", error)
                null
            }
            if (created == null) {
                equalizerAvailable = false
                equalizerSupported = false
                equalizerBandCountCache = 0
                equalizerBandRangeCache = null
                return false
            }
            val usable = try {
                created.numberOfBands > 0
            } catch (error: Exception) {
                AppLog.w(TAG, "读取均衡器段数失败 sessionId=$targetSessionId", error)
                false
            }
            if (!usable) {
                releaseEqualizerHandle(created)
                equalizerAvailable = false
                equalizerSupported = false
                equalizerBandCountCache = 0
                equalizerBandRangeCache = null
                return false
            }
            equalizer = created
            equalizerBoundSessionId = targetSessionId
            freshBind = true
        }
        val handle = equalizer ?: run {
            equalizerAvailable = false
            return false
        }
        val signature = equalizerStateSignature(
            sessionId = targetSessionId,
            enabled = snapshot.desired.enabled,
            preset = snapshot.desired.preset,
            customBands = snapshot.desired.customBands,
        )
        if (equalizerAppliedSignature == signature) {
            equalizerAvailable = true
            equalizerSupported = true
            return true
        }
        val applied = applyEqualizerState(handle, targetSessionId, snapshot.desired)
        if (applied) {
            equalizerAvailable = true
            equalizerSupported = true
            return true
        }
        if (freshBind) {
            releaseEqualizerHandle(handle)
            equalizer = null
            equalizerBoundSessionId = 0
            equalizerAppliedSignature = null
            equalizerAvailable = false
            equalizerSupported = false
            equalizerBandCountCache = 0
            equalizerBandRangeCache = null
            return false
        }
        equalizerAvailable = equalizer != null
        return false
    }

    private fun applyEqualizerState(
        handle: Equalizer,
        sessionId: Int,
        desired: EqualizerDesiredState,
    ): Boolean {
        return try {
            val bandCount = handle.numberOfBands.toInt()
            if (bandCount <= 0) return false
            val range = handle.bandLevelRange
            if (range.size < 2) return false
            val minMb = minOf(range[0].toInt(), range[1].toInt())
            val maxMb = maxOf(range[0].toInt(), range[1].toInt())
            val mappedValues = equalizerMappedBandLevelsMb(
                preset = desired.preset,
                customBands = desired.customBands,
                bandCount = bandCount,
                minMb = minMb,
                maxMb = maxMb,
            )
            mappedValues.forEachIndexed { index, levelMb ->
                handle.setBandLevel(index.toShort(), levelMb)
            }
            handle.setEnabled(desired.enabled)
            equalizerAppliedSignature = equalizerStateSignature(
                sessionId = sessionId,
                enabled = desired.enabled,
                preset = desired.preset,
                customBands = desired.customBands,
            )
            equalizerBandCountCache = bandCount
            equalizerBandRangeCache = equalizerBandRangeFromMb(minMb, maxMb)
            true
        } catch (error: Exception) {
            equalizerAppliedSignature = null
            AppLog.w(
                TAG,
                "应用均衡器状态失败 preset=${desired.preset} enabled=${desired.enabled}",
                error,
            )
            false
        }
    }

    private fun performEqualizerRelease() {
        equalizer?.let(::releaseEqualizerHandle)
        equalizer = null
        equalizerBoundSessionId = 0
        equalizerAppliedSignature = null
        equalizerAvailable = false
        equalizerSupported = null
        equalizerBandCountCache = 0
        equalizerBandRangeCache = null
    }

    private data class EqualizerSyncSnapshot(
        val sessionId: Int,
        val allowBindWhenDisabled: Boolean,
        val desired: EqualizerDesiredState,
    )

    private fun releaseEqualizerHandle(handle: Equalizer) {
        try {
            handle.setEnabled(false)
        } catch (error: Exception) {
            AppLog.w(TAG, "停用均衡器失败", error)
        }
        try {
            handle.release()
        } catch (error: Exception) {
            AppLog.w(TAG, "释放均衡器失败", error)
        }
    }

    private fun sessionMediaId(): Long? = player.currentMediaItem?.mediaId?.toLongOrNull()?.takeIf { it > 0L }

    private fun currentSessionSource(mediaId: Long?): PlaybackSessionSource = if (mediaId != null && mediaId == preparedSessionMediaId) {
        preparedSessionSource
    } else {
        PlaybackSessionSource.MANUAL
    }

    private fun isIncognitoPlayback(): Boolean = runCatching {
        (appContext.applicationContext as? OneFrameApplication)
            ?.container
            ?.settingsRepository
            ?.settings
            ?.value
            ?.incognitoPlayback
    }.getOrNull() == true

    private fun handleSessionPlayingChanged(isPlaying: Boolean) {
        val recorder = sessionRecorder ?: return
        if (isIncognitoPlayback()) {
            stopSessionTick()
            sessionScope.launch { runCatching { recorder.discardActive() } }
            return
        }
        if (isPlaying) {
            startSessionTick(recorder)
            val mediaId = sessionMediaId()
            val source = currentSessionSource(mediaId)
            val durationMs = player.duration
            val positionMs = player.currentPosition
            sessionScope.launch {
                runCatching {
                    recorder.onPlaybackStarted(
                        mediaId = mediaId ?: 0L,
                        source = source,
                        durationMs = durationMs,
                        positionMs = positionMs,
                    )
                }.onFailure { AppLog.w(TAG, "记录播放会话开始失败", it) }
            }
        } else {
            stopSessionTick()
            val durationMs = player.duration
            val positionMs = player.currentPosition
            sessionScope.launch {
                runCatching { recorder.onPlaybackPaused(durationMs, positionMs) }
                    .onFailure { AppLog.w(TAG, "记录播放会话暂停失败", it) }
            }
        }
    }

    private fun handleSessionMediaTransition() {
        val recorder = sessionRecorder ?: return
        if (isIncognitoPlayback()) {
            stopSessionTick()
            sessionScope.launch { runCatching { recorder.discardActive() } }
            return
        }
        val mediaId = sessionMediaId()
        val source = currentSessionSource(mediaId)
        val durationMs = player.duration
        val positionMs = player.currentPosition
        val isPlaying = player.isPlaying
        sessionScope.launch {
            runCatching {
                recorder.onMediaChanged(
                    newMediaId = mediaId ?: 0L,
                    source = source,
                    durationMs = durationMs,
                    positionMs = positionMs,
                    isPlaying = isPlaying,
                )
            }.onFailure { AppLog.w(TAG, "记录播放会话切集失败", it) }
        }
        if (isPlaying) startSessionTick(recorder) else stopSessionTick()
    }

    private fun handleSessionSeek(oldPositionMs: Long, newPositionMs: Long) {
        val recorder = sessionRecorder ?: return
        if (isIncognitoPlayback()) {
            sessionScope.launch { runCatching { recorder.discardActive() } }
            return
        }
        val durationMs = player.duration
        sessionScope.launch {
            runCatching { recorder.onSeek(durationMs, oldPositionMs, newPositionMs) }
                .onFailure { AppLog.w(TAG, "记录播放会话 seek 失败", it) }
        }
    }

    private fun startSessionTick(recorder: PlaybackSessionRecorder) {
        sessionTickJob?.cancel()
        sessionTickJob = sessionScope.launch {
            while (isActive && player.isPlaying) {
                delay(PlaybackSessionPolicy.RANGE_RECORD_INTERVAL_MS)
                if (isIncognitoPlayback()) {
                    runCatching { recorder.discardActive() }
                } else {
                    runCatching { recorder.onTick(player.duration, player.currentPosition) }
                        .onFailure { AppLog.w(TAG, "记录播放会话区间失败", it) }
                }
            }
        }
    }

    private fun stopSessionTick() {
        sessionTickJob?.cancel()
        sessionTickJob = null
    }

    private fun flushSessionBeforeStop() {
        val recorder = sessionRecorder ?: return
        stopSessionTick()
        val durationMs = player.duration
        val positionMs = player.currentPosition
        sessionScope.launch {
            runCatching { recorder.onPlaybackPaused(durationMs, positionMs) }
                .onFailure { AppLog.w(TAG, "记录播放会话停止失败", it) }
        }
    }

    fun prepareAndPlay(
        uri: String,
        startPositionMs: Long,
        speed: Float,
        title: String? = null,
        displayTitle: String? = null,
        mediaId: Long? = null,
        artist: String? = null,
        artworkUri: String? = null,
        playWhenReady: Boolean = true,
        sessionSource: PlaybackSessionSource = PlaybackSessionSource.MANUAL,
    ) {
        preparedSessionMediaId = mediaId
        preparedSessionSource = sessionSource
        val mediaItemBuilder = MediaItem.Builder().setUri(uri)
        if (mediaId != null) {
            mediaItemBuilder.setMediaId(mediaId.toString())
        }
        val resolvedArtist = artist?.takeIf { it.isNotBlank() } ?: runCatching {
            appContext.applicationInfo.loadLabel(appContext.packageManager)?.toString()
        }.getOrNull()?.takeIf { it.isNotBlank() }
        if (title != null ||
            displayTitle != null ||
            resolvedArtist != null ||
            artworkUri != null
        ) {
            val metadataBuilder = MediaMetadata.Builder()
            if (title != null) metadataBuilder.setTitle(title)
            if (displayTitle != null) metadataBuilder.setDisplayTitle(displayTitle)
            if (resolvedArtist != null) metadataBuilder.setArtist(resolvedArtist)
            if (artworkUri != null) {
                runCatching { metadataBuilder.setArtworkUri(Uri.parse(artworkUri)) }
                    .onFailure { AppLog.w(TAG, "解析媒体封面地址失败 uri=$artworkUri", it) }
            }
            mediaItemBuilder.setMediaMetadata(metadataBuilder.build())
        }
        externalSubtitleConfig?.let { subtitleConfig ->
            mediaItemBuilder.setSubtitleConfigurations(listOf(subtitleConfig))
        }
        applyWakeModeForUri(uri)
        player.setMediaItem(withExternalSubtitleSourceRevision(mediaItemBuilder.build()), startPositionMs)
        player.playbackParameters = PlaybackSpeedPolicy.playbackParameters(speed, currentSpeedPreservePitch())
        player.prepare()
        if (isEqualizerEnabled()) {
            requestEqualizerSync(readAudioSessionId())
        }
        player.playWhenReady = playWhenReady
        cleanupStaleSubtitleTempFiles()
    }

    /**
     * 安全准备当前已加载媒体以从任意可播状态恢复：
     * 结束态先 seekToDefaultPosition 回到开头，空闲态重新 prepare；无已加载媒体或失败返回 false。
     * 供挂件、磁贴、画中画等外部播放入口在调用 play() 前统一恢复结束态/空闲态。
     */
    fun ensurePreparedForPlayback(): Boolean {
        if (player.mediaItemCount <= 0) return false
        return runCatching {
            when (player.playbackState) {
                Player.STATE_ENDED -> player.seekToDefaultPosition()
                Player.STATE_IDLE -> player.prepare()
                else -> Unit
            }
        }.onFailure { AppLog.w(TAG, "播放前恢复准备状态失败 state=${player.playbackState}", it) }
            .isSuccess
    }

    /** 从当前媒体安全恢复播放：先经 ensurePreparedForPlayback 处理结束态/空闲态，再置 playWhenReady。 */
    fun playFromCurrentState(): Boolean {
        if (!ensurePreparedForPlayback()) return false
        return runCatching { player.play() }
            .onFailure { AppLog.w(TAG, "恢复播放失败", it) }
            .isSuccess
    }

    /** 清空待附加的外挂字幕配置，仅用于后台准备下一条媒体前避免沿用上一条字幕。 */
    fun clearExternalSubtitleForNextItem() {
        externalSubtitleConfig = null
        externalSubtitleSourceUri = null
        externalSubtitleForceSelectionPending = false
        retireCurrentSubtitleTempFile()
    }

    /** 当前媒体是否已附加同一原始字幕文件与 MIME 的外挂字幕轨道。 */
    fun isExternalSubtitleAttached(originalUri: String, mimeType: String): Boolean {
        val config = externalSubtitleConfig ?: return false
        if (externalSubtitleSourceUri != originalUri || config.mimeType != mimeType) return false
        val currentItem = player.currentMediaItem ?: return false
        return currentItem.localConfiguration?.subtitleConfigurations.orEmpty()
            .any { it.id == EXTERNAL_SUBTITLE_TRACK_ID }
    }

    /**
     * 为当前媒体项附加外挂字幕：在 IO 线程读取并检测编码（UTF-8/UTF-16/GB18030），
     * 非 UTF-8 内容改写为应用缓存中的 UTF-8 副本，结构校验失败时抛出异常由调用方提示添加失败；
     * IO 返回后与替换媒体项前按目标媒体 id/URI 与调用方 isTargetStillCurrent 重新校验，
     * 切换媒体导致不匹配时删除临时文件并返回 TARGET_CHANGED，避免旧字幕覆盖当前播放；
     * 成功后保留当前播放位置与播放状态并强制启用字幕轨道。
     * forceSelect=false（自动恢复）时不覆盖用户已禁用的字幕轨或其他字幕轨选择。
     */
    suspend fun attachExternalSubtitle(
        uri: String,
        mimeType: String,
        language: String?,
        label: String,
        originalUri: String = uri,
        expectedMediaId: String? = null,
        expectedMediaUri: String? = null,
        isTargetStillCurrent: (() -> Boolean)? = null,
        forceSelect: Boolean = true,
    ): ExternalSubtitleAttachOutcome {
        fun isTargetCurrent(item: MediaItem?): Boolean {
            if (item == null) return false
            if (isTargetStillCurrent?.invoke() == false) return false
            return isExternalSubtitleAttachTargetCurrent(
                expected = ExternalSubtitleAttachTarget(
                    mediaId = expectedMediaId ?: item.mediaId,
                    mediaUri = expectedMediaUri ?: item.localConfiguration?.uri?.toString().orEmpty(),
                ),
                current = ExternalSubtitleAttachTarget(
                    mediaId = item.mediaId,
                    mediaUri = item.localConfiguration?.uri?.toString().orEmpty(),
                ),
            )
        }
        val currentItem = player.currentMediaItem ?: return ExternalSubtitleAttachOutcome.TARGET_CHANGED
        if (!isTargetCurrent(currentItem)) return ExternalSubtitleAttachOutcome.TARGET_CHANGED
        if (isExternalSubtitleAttached(originalUri, mimeType) && externalSubtitleConfig?.uri?.toString() == uri) {
            externalSubtitleForceSelectionPending = true
            ensureExternalSubtitleSelected(player.currentTracks)
            return ExternalSubtitleAttachOutcome.ATTACHED
        }
        val prepared = prepareExternalSubtitle(uri, mimeType)
        val latestItem = player.currentMediaItem
        if (latestItem == null || !isTargetCurrent(latestItem)) {
            prepared.tempFile?.let { file -> runCatching { file.delete() } }
            return ExternalSubtitleAttachOutcome.TARGET_CHANGED
        }
        val subtitleConfig = MediaItem.SubtitleConfiguration.Builder(Uri.parse(prepared.uri))
            .setId(EXTERNAL_SUBTITLE_TRACK_ID)
            .setMimeType(mimeType)
            .apply { if (language != null) setLanguage(language) }
            .setLabel(label)
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .build()
        retireCurrentSubtitleTempFile()
        currentSubtitleTempFile = prepared.tempFile
        externalSubtitleConfig = subtitleConfig
        externalSubtitleSourceUri = originalUri
        externalSubtitleForceSelectionPending = true
        val existing = latestItem.localConfiguration?.subtitleConfigurations.orEmpty()
            .filterNot { it.id == EXTERNAL_SUBTITLE_TRACK_ID }
        val updatedItem = latestItem.buildUpon()
            .setSubtitleConfigurations(existing + subtitleConfig)
            .build()
        replaceCurrentMediaItem(updatedItem, enableTextTracks = forceSelect)
        cleanupStaleSubtitleTempFiles()
        return ExternalSubtitleAttachOutcome.ATTACHED
    }

    /**
     * 移除当前媒体项的外挂字幕：从未重建配置的 MediaItem 去掉外挂 SubtitleConfiguration，
     * 保留播放位置、速度与播放状态并清除外挂轨覆盖；用户关闭字幕状态保持不变。
     */
    fun clearExternalSubtitle() {
        val removed = externalSubtitleConfig ?: return
        externalSubtitleConfig = null
        externalSubtitleSourceUri = null
        externalSubtitleForceSelectionPending = false
        retireCurrentSubtitleTempFile()
        val currentItem = player.currentMediaItem ?: return
        val existing = currentItem.localConfiguration?.subtitleConfigurations.orEmpty()
        val remaining = existing.filterNot { config ->
            isExternalSubtitleTrackId(config.id) || config.matches(removed)
        }
        if (remaining.size == existing.size) {
            deselectExternalTextTrack()
            cleanupStaleSubtitleTempFiles()
            return
        }
        clearExternalSubtitleOverride()
        val updatedItem = currentItem.buildUpon()
            .setSubtitleConfigurations(remaining)
            .build()
        replaceCurrentMediaItem(updatedItem, enableTextTracks = false)
        cleanupStaleSubtitleTempFiles()
    }

    fun stopAndClear() {
        flushSessionBeforeStop()
        externalSubtitleConfig = null
        externalSubtitleSourceUri = null
        externalSubtitleForceSelectionPending = false
        retireCurrentSubtitleTempFile()
        cleanupStaleSubtitleTempFiles()
        clearExternalSubtitleOverride()
        updateEqualizerDesired { _ ->
            EqualizerDesiredState(
                enabled = AudioEqualizerPolicy.DEFAULT_ENABLED,
                preset = AudioEqualizerPolicy.DEFAULT_PRESET,
                customBands = AudioEqualizerPolicy.valuesFor(EqualizerPreset.FLAT),
            )
        }
        releaseEqualizer()
        player.stop()
        player.clearMediaItems()
    }

    private data class PreparedSubtitle(
        val uri: String,
        val tempFile: File?,
    )

    private suspend fun prepareExternalSubtitle(uri: String, mimeType: String): PreparedSubtitle = withContext(Dispatchers.IO) {
        val bytes = readSubtitleBytes(uri)
        val decoded = SubtitleFilePolicy.decodeContent(bytes) ?: run {
            AppLog.w(TAG, "外挂字幕编码无法识别 uri=$uri")
            throw IllegalArgumentException("外挂字幕编码无法识别")
        }
        if (!SubtitleFilePolicy.isValidContent(mimeType, decoded.text)) {
            AppLog.w(TAG, "外挂字幕内容无效 uri=$uri mimeType=$mimeType")
            throw IllegalArgumentException("外挂字幕内容无效")
        }
        if (!decoded.requiresUtf8Rewrite) {
            return@withContext PreparedSubtitle(uri = uri, tempFile = null)
        }
        val directory = File(appContext.cacheDir, SUBTITLE_CACHE_DIR).apply { mkdirs() }
        val file = File(directory, "subtitle-${System.nanoTime()}.txt")
        file.writeText(decoded.text, Charsets.UTF_8)
        PreparedSubtitle(uri = Uri.fromFile(file).toString(), tempFile = file)
    }

    private fun readSubtitleBytes(uri: String): ByteArray {
        val input = appContext.contentResolver.openInputStream(Uri.parse(uri))
            ?: throw IllegalArgumentException("无法读取外挂字幕")
        return input.use { stream ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(SUBTITLE_READ_BUFFER_BYTES)
            var total = 0
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                total += read
                if (total > SubtitleFilePolicy.MAX_SUBTITLE_BYTES) {
                    throw IllegalArgumentException("外挂字幕文件过大")
                }
                output.write(buffer, 0, read)
            }
            output.toByteArray()
        }
    }

    private fun retireCurrentSubtitleTempFile() {
        currentSubtitleTempFile?.let { staleSubtitleTempFiles += it }
        currentSubtitleTempFile = null
    }

    private fun cleanupStaleSubtitleTempFiles() {
        val iterator = staleSubtitleTempFiles.iterator()
        while (iterator.hasNext()) {
            val file = iterator.next()
            runCatching { if (file.exists()) file.delete() }
                .onFailure { AppLog.w(TAG, "删除外挂字幕缓存失败 file=${file.name}", it) }
            iterator.remove()
        }
    }

    /** 移除外挂字幕选择：不重建当前媒体项，仅更新轨道选择参数。 */
    private fun deselectExternalTextTrack() {
        val tracks = player.currentTracks
        val embedded = tracks.groups.firstNotNullOfOrNull { group ->
            if (group.type != C.TRACK_TYPE_TEXT) return@firstNotNullOfOrNull null
            val trackIndex = (0 until group.length).firstOrNull { index ->
                group.getTrackFormat(index).id != EXTERNAL_SUBTITLE_TRACK_ID &&
                    group.isTrackSupported(index)
            } ?: return@firstNotNullOfOrNull null
            group to trackIndex
        }
        val builder = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
        val updated = if (embedded != null) {
            builder
                .setOverrideForType(
                    TrackSelectionOverride(embedded.first.mediaTrackGroup, embedded.second),
                )
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .build()
        } else {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
        }
        player.trackSelectionParameters = updated
    }

    /**
     * 原位替换当前媒体项的外挂字幕配置：经 replaceMediaItem 保留播放位置与 playWhenReady，
     * 不调用 setMediaItem 重置播放状态；subtitleConfigurations 变化时借 externalSubtitleSourceRevisionKey
     * 驱动的 customCacheKey 让 Media3 重建当前媒体源（Media3 1.5.1 的 canUpdateMediaItem 不比较字幕配置），
     * 配置未变时原地更新媒体项避免不必要重缓冲。
     */
    private fun replaceCurrentMediaItem(mediaItem: MediaItem, enableTextTracks: Boolean) {
        if (player.mediaItemCount <= 0) return
        val index = player.currentMediaItemIndex.coerceIn(0, player.mediaItemCount - 1)
        val positionMs = player.currentPosition.coerceAtLeast(0L)
        val keepPlaying = player.playWhenReady
        val wasPrepared = player.playbackState != Player.STATE_IDLE
        val playbackSpeed = player.playbackParameters.speed
        val playbackParameters = PlaybackSpeedPolicy.playbackParameters(playbackSpeed, currentSpeedPreservePitch())
        player.replaceMediaItem(index, withExternalSubtitleSourceRevision(mediaItem))
        if (player.currentPosition != positionMs) {
            player.seekTo(index, positionMs)
        }
        if (enableTextTracks) {
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .build()
        }
        if (wasPrepared && player.playbackState == Player.STATE_IDLE) {
            player.prepare()
        }
        if (player.playbackParameters != playbackParameters) {
            player.playbackParameters = playbackParameters
        }
        player.playWhenReady = keepPlaying
    }

    /** 写入随外挂字幕源变化的 customCacheKey，驱动 replaceMediaItem 在源变化时原位重建、未变化时原地更新。 */
    private fun withExternalSubtitleSourceRevision(mediaItem: MediaItem): MediaItem {
        val subtitleConfig = mediaItem.localConfiguration?.subtitleConfigurations.orEmpty()
            .firstOrNull { isExternalSubtitleTrackId(it.id) }
        val identity = subtitleConfig?.let { config ->
            ExternalSubtitleSourceIdentity(
                trackId = config.id,
                uri = config.uri.toString(),
                mimeType = config.mimeType,
                language = config.language,
                label = config.label,
            )
        }
        return mediaItem.buildUpon()
            .setCustomCacheKey(externalSubtitleSourceRevisionKey(identity))
            .build()
    }

    /**
     * 外挂字幕轨道进入 Tracks 后按一次性标记强制选中外挂文本轨；
     * 用户已关闭字幕或改选内嵌字幕时消费标记并保留用户选择。
     */
    private fun ensureExternalSubtitleSelected(tracks: Tracks) {
        val parameters = player.trackSelectionParameters
        val externalTextGroup = tracks.groups.firstOrNull { group ->
            group.type == C.TRACK_TYPE_TEXT &&
                (0 until group.length).any { index ->
                    isExternalSubtitleTrackId(group.getTrackFormat(index).id)
                }
        }
        val hasExternalOverride = parameters.overrides.keys.any { group ->
            group.type == C.TRACK_TYPE_TEXT &&
                (0 until group.length).any { index ->
                    isExternalSubtitleTrackId(group.getFormat(index).id)
                }
        }
        val hasOtherTextOverride = parameters.overrides.keys.any { group ->
            group.type == C.TRACK_TYPE_TEXT &&
                (0 until group.length).none { index ->
                    isExternalSubtitleTrackId(group.getFormat(index).id)
                }
        }
        val action = resolveExternalSubtitleSelectionAction(
            forceSelectionPending = externalSubtitleForceSelectionPending,
            externalSubtitleConfigured = externalSubtitleConfig != null,
            externalTrackAvailable = externalTextGroup != null,
            hasExternalTextOverride = hasExternalOverride,
            hasOtherTextOverride = hasOtherTextOverride,
            textTracksDisabled = parameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT),
        )
        when (action) {
            ExternalSubtitleSelectionAction.SELECT_EXTERNAL -> {
                val group = externalTextGroup ?: return
                val trackIndex = (0 until group.length).firstOrNull { index ->
                    isExternalSubtitleTrackId(group.getTrackFormat(index).id)
                } ?: return
                externalSubtitleForceSelectionPending = false
                player.trackSelectionParameters = parameters.buildUpon()
                    .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, trackIndex))
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    .build()
            }

            ExternalSubtitleSelectionAction.ALREADY_SELECTED,
            ExternalSubtitleSelectionAction.RESPECT_USER_SELECTION,
            -> externalSubtitleForceSelectionPending = false

            ExternalSubtitleSelectionAction.WAIT_FOR_TRACK,
            ExternalSubtitleSelectionAction.NONE,
            -> Unit
        }
    }

    private fun clearExternalSubtitleOverride() {
        val parameters = player.trackSelectionParameters
        val externalGroups = parameters.overrides.keys.filter { group ->
            (0 until group.length).any { index ->
                group.getFormat(index).id == EXTERNAL_SUBTITLE_TRACK_ID
            }
        }
        if (externalGroups.isEmpty()) return
        var builder = parameters.buildUpon()
        externalGroups.forEach { group ->
            builder = builder.clearOverride(group)
        }
        player.trackSelectionParameters = builder.build()
    }

    private fun MediaItem.SubtitleConfiguration.matches(other: MediaItem.SubtitleConfiguration): Boolean = uri == other.uri && mimeType == other.mimeType && label == other.label

    private companion object {
        const val TAG = "PlaybackEngine"
        const val SUBTITLE_CACHE_DIR = "external_subtitles"
        const val SUBTITLE_READ_BUFFER_BYTES = 16 * 1024
        const val WIDGET_REFRESH_DEBOUNCE_MS = 400L
    }
}

val LocalPlaybackEngine = staticCompositionLocalOf<PlaybackEngine> {
    error("LocalPlaybackEngine 未提供：请在 MainActivity 注入 AppContainer.playbackEngine")
}

/**
 * 惰性播放引擎提供者：MainActivity 只注入工厂，由播放页首次组合时再访问 container.playbackEngine，
 * 避免冷启动主线程构造 ExoPlayer；测试直接注入 LocalPlaybackEngine 时回退该提供者。
 */
val LocalPlaybackEngineProvider = staticCompositionLocalOf<(() -> PlaybackEngine)?> { null }
