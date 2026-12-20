/*
[INPUT]: 依赖 android.os.Build、android.provider.Settings、android.view.View、android.content.Context、WindowCompat/WindowInsetsCompat/WindowInsetsControllerCompat、Compose DisposableEffect/SideEffect/LaunchedEffect/remember/rememberUpdatedState/mutableStateOf、LocalContext/LocalConfiguration、ui.components.rememberAppWindowSize、Lifecycle/State/LifecycleOwner/LifecycleEventObserver/LocalLifecycleOwner/repeatOnLifecycle、Media3 Player/PlaybackException、playback（PlaybackEngine、PlaybackService）、ui.theme.appColors、R.string.player_* 资源、kotlinx.coroutines delay/isActive、com.liyifan.oneframe.shouldUseDarkScrimForLightNavigationBar、同包 PlayerNotificationPermissionEffect、isCompactDeviceConfiguration 与 PlayerBrightnessPersistence
[OUTPUT]: 导出 NotificationPermissionEffect、ScreenProgressObserverLifecycleEffect、PlaybackServiceSyncGate、PlaybackServiceSyncEffect、KeepScreenOnAndBrightnessEffect、PlayerChromeState、PlayerScreenState.toChromeState(isVideo)、PlayerSystemBarsEffect、RestoreSystemBarsEffect、AutoHideControlsEffect、HudAutoHideEffect、PlaybackSnapshot、PlaybackProgressEffect、PlayerPlaybackLifecycleEffect、shouldStopPlaybackOnDispose、PlayerResizeModes、applyWindowBrightness 与 resolveSystemBrightness
[POS]: ui/player 的播放操作与生命周期副作用集合。ScreenProgressObserverLifecycleEffect 绑定 STARTED 生命周期登记进度观察者；PlaybackServiceSyncEffect 经 PlaybackServiceSyncGate 在 ON_START、回前台与 playWhenReady 变真且服务未运行时幂等重建前台服务；KeepScreenOnAndBrightnessEffect 在 IO 读取已存亮度或系统亮度并离页恢复；PlayerChromeState 与 toChromeState 在效果子组合内构建 chrome 快照；PlayerSystemBarsEffect/RestoreSystemBarsEffect 控制沉浸式系统栏与浅色图标并复用深色 scrim 判定，其中 PlayerSystemBarsEffect 在 PlayerScreenState.rotationTransitionInProgress 为真时跳过切换、待旋转过渡结束回调清除后统一应用；AutoHideControlsEffect/HudAutoHideEffect 按 InteractionTiming 自动隐藏控件与 HUD；PlaybackProgressEffect 周期快照并节流落盘；PlayerPlaybackLifecycleEffect 监听错误与离页清理；shouldStopPlaybackOnDispose 仅在用户退出或 Activity finishing 时停止；轨道状态与轨道选择副作用位于 PlayerTrackEffects.kt。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.app.Activity
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.InteractionTiming
import com.liyifan.oneframe.domain.PlaybackResumePolicy
import com.liyifan.oneframe.playback.PlaybackEngine
import com.liyifan.oneframe.playback.PlaybackService
import com.liyifan.oneframe.shouldUseDarkScrimForLightNavigationBar
import com.liyifan.oneframe.ui.components.isTelevisionUi
import com.liyifan.oneframe.ui.components.rememberAppWindowSize
import com.liyifan.oneframe.ui.theme.appColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

@Composable
fun NotificationPermissionEffect(
    context: Context,
    isInPip: Boolean = false,
    playbackStarted: Boolean = true,
) {
    PlayerNotificationPermissionEffect(
        context = context,
        isInPip = isInPip,
        playbackStarted = playbackStarted,
    )
}

/**
 * 将前台进度观察者登记绑定到 STARTED 生命周期：Activity/页面不可见时释放计数，
 * 让 PlaybackService 兜底恢复 5 秒落盘；回到前台重新登记避免重复写库。
 */
@Composable
fun ScreenProgressObserverLifecycleEffect(
    engine: PlaybackEngine,
    lifecycleOwner: LifecycleOwner,
) {
    DisposableEffect(engine, lifecycleOwner) {
        var acquired = false
        fun acquire() {
            if (!acquired) {
                engine.acquireScreenProgressObserver()
                acquired = true
            }
        }
        fun release() {
            if (acquired) {
                engine.releaseScreenProgressObserver()
                acquired = false
            }
        }
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            acquire()
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> acquire()
                Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> release()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            release()
        }
    }
}

/**
 * 前台服务同步准入：仅在生命周期 STARTED 且服务未运行时，对首次进入/切集、
 * 回前台（ON_START）与 playWhenReady 由假变真三类事件放行一次，避免重复启动。
 * decide 为只读决策，仅 sync 成功后再经 commit 提交已同步状态，失败保持待重试。
 */
internal class PlaybackServiceSyncGate {
    private var syncedItemKey: String? = null
    private var syncedForegroundGeneration: Int = -1
    private var syncedPlayWhenReady: Boolean = false

    fun decide(
        itemKey: String,
        foregroundGeneration: Int,
        playWhenReady: Boolean,
        lifecycleStarted: Boolean,
        serviceRunning: Boolean,
    ): Boolean {
        if (!playWhenReady &&
            syncedItemKey == itemKey &&
            syncedForegroundGeneration == foregroundGeneration
        ) {
            syncedPlayWhenReady = false
        }
        if (!lifecycleStarted || serviceRunning) return false
        val firstSync = syncedItemKey == null
        val itemChanged = syncedItemKey != itemKey
        val foregroundRestarted = syncedForegroundGeneration >= 0 &&
            foregroundGeneration != syncedForegroundGeneration
        val startedPlaying = !syncedPlayWhenReady && playWhenReady
        return firstSync || itemChanged || foregroundRestarted || startedPlaying
    }

    fun commit(
        itemKey: String,
        foregroundGeneration: Int,
        playWhenReady: Boolean,
    ) {
        syncedItemKey = itemKey
        syncedForegroundGeneration = foregroundGeneration
        syncedPlayWhenReady = playWhenReady
    }

    fun isSynced(
        itemKey: String,
        foregroundGeneration: Int,
        playWhenReady: Boolean,
    ): Boolean = syncedItemKey == itemKey &&
        syncedForegroundGeneration == foregroundGeneration &&
        syncedPlayWhenReady == playWhenReady
}

/**
 * 在 ON_START 与 playWhenReady 变真时重建被系统后台停止的 PlaybackService：
 * 首次进入/切集仍由 itemKey 驱动；生命周期恢复通过前台代际触发一次；
 * 经 PlaybackServiceSyncGate 与 PlaybackService.isRunning() 去重，服务已运行时不重复启动；
 * 仅 sync 返回成功才提交已同步状态，失败时在 ON_RESUME 或再次开播时重试。
 */
@Composable
internal fun PlaybackServiceSyncEffect(
    context: Context,
    itemKey: String,
    title: String,
    ui: PlayerScreenState,
    lifecycleOwner: LifecycleOwner,
) {
    val currentTitle by rememberUpdatedState(title)
    val currentItemKey by rememberUpdatedState(itemKey)
    val playWhenReady = ui.playWhenReady
    val currentPlayWhenReady by rememberUpdatedState(playWhenReady)
    val gate = remember { PlaybackServiceSyncGate() }
    val foregroundGeneration = remember { mutableStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> foregroundGeneration.value++
                Lifecycle.Event.ON_RESUME -> if (!gate.isSynced(
                        itemKey = currentItemKey,
                        foregroundGeneration = foregroundGeneration.value,
                        playWhenReady = currentPlayWhenReady,
                    )
                ) {
                    foregroundGeneration.value++
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(itemKey, foregroundGeneration.value, playWhenReady, lifecycleOwner) {
        val lifecycleStarted = lifecycleOwner.lifecycle.currentState
            .isAtLeast(Lifecycle.State.STARTED)
        if (gate.decide(
                itemKey = itemKey,
                foregroundGeneration = foregroundGeneration.value,
                playWhenReady = playWhenReady,
                lifecycleStarted = lifecycleStarted,
                serviceRunning = PlaybackService.isRunning(),
            )
        ) {
            val synced = PlaybackService.sync(context, currentTitle)
            if (synced) {
                gate.commit(
                    itemKey = itemKey,
                    foregroundGeneration = foregroundGeneration.value,
                    playWhenReady = playWhenReady,
                )
            }
        }
    }
}

@Composable
internal fun KeepScreenOnAndBrightnessEffect(
    view: View,
    activity: Activity?,
    shouldKeepScreenOn: Boolean,
    context: Context,
    onBrightnessResolved: (Float) -> Unit,
    brightnessStorage: PlayerBrightnessStorage? = null,
) {
    val currentOnBrightnessResolved by rememberUpdatedState(onBrightnessResolved)
    DisposableEffect(view, activity, shouldKeepScreenOn) {
        view.keepScreenOn = shouldKeepScreenOn
        val window = activity?.window
        val originalBrightness = window?.attributes?.screenBrightness ?: -1f
        onDispose {
            view.keepScreenOn = false
            if (window != null) {
                val attributes = window.attributes
                attributes.screenBrightness = originalBrightness
                window.attributes = attributes
            }
        }
    }
    LaunchedEffect(activity, brightnessStorage, shouldKeepScreenOn) {
        val stored = withContext(Dispatchers.IO) {
            runCatching { brightnessStorage?.load() }.getOrNull()
        }
        if (stored != null) {
            applyWindowBrightness(activity, stored)
            currentOnBrightnessResolved(stored)
            return@LaunchedEffect
        }
        val resolved = withContext(Dispatchers.IO) { resolveSystemBrightness(context) }
        currentOnBrightnessResolved(resolved)
    }
}

data class PlayerChromeState(
    val isVideo: Boolean,
    val isPlaying: Boolean,
    val controlsVisible: Boolean,
    val isEnded: Boolean,
    val hasPlaybackError: Boolean,
    val speedSheetVisible: Boolean = false,
    val volumeSheetVisible: Boolean = false,
    val timerSheetVisible: Boolean = false,
    val longPressHolding: Boolean = false,
    val tracksSheetVisible: Boolean = false,
    val brightnessSheetVisible: Boolean = false,
    val queueSheetVisible: Boolean = false,
    val settingsSheetVisible: Boolean = false,
    val isDraggingSeek: Boolean = false,
    val isVerticalAdjusting: Boolean = false,
    val isLocked: Boolean = false,
    val hasControlFocus: Boolean = false,
    val touchExplorationEnabled: Boolean = false,
) {
    val anySheetVisible: Boolean
        get() = speedSheetVisible ||
            volumeSheetVisible ||
            timerSheetVisible ||
            tracksSheetVisible ||
            brightnessSheetVisible ||
            queueSheetVisible ||
            settingsSheetVisible

    val shouldHideSystemBars: Boolean
        get() = isVideo &&
            !controlsVisible &&
            !isEnded &&
            !hasPlaybackError &&
            !longPressHolding &&
            !anySheetVisible

    val shouldAutoHideControls: Boolean
        get() = isVideo &&
            controlsVisible &&
            !isLocked &&
            !hasControlFocus &&
            isPlaying &&
            !isEnded &&
            !longPressHolding &&
            !anySheetVisible &&
            !isDraggingSeek &&
            !isVerticalAdjusting &&
            !hasPlaybackError &&
            !touchExplorationEnabled
}

/** 在副作用子组合内把播放页状态投射为界面镀铬快照，避免高频状态在 PlayerScreen 顶层读取。 */
internal fun PlayerScreenState.toChromeState(isVideo: Boolean): PlayerChromeState = PlayerChromeState(
    isVideo = isVideo,
    isPlaying = isPlaying,
    controlsVisible = controlsVisible,
    isEnded = isEnded,
    hasPlaybackError = playbackErrorCategory != null,
    speedSheetVisible = speedSheetVisible,
    volumeSheetVisible = volumeSheetVisible,
    timerSheetVisible = timerSheetVisible,
    longPressHolding = longPressHolding,
    tracksSheetVisible = tracksSheetVisible,
    brightnessSheetVisible = brightnessSheetVisible,
    queueSheetVisible = queueSheetVisible,
    settingsSheetVisible = settingsSheetVisible,
    isDraggingSeek = isDraggingSeek,
    isVerticalAdjusting = verticalMode != VerticalMode.NONE,
    isLocked = isControlsLocked,
    hasControlFocus = controlsHaveFocus,
    touchExplorationEnabled = touchExplorationEnabled,
)

@Composable
internal fun PlayerSystemBarsEffect(
    activity: Activity?,
    view: View,
    ui: PlayerScreenState,
    isVideo: Boolean,
    isInPip: Boolean = false,
    modalVisible: Boolean = false,
) {
    val chrome = ui.toChromeState(isVideo)
    val rotationTransitionInProgress = ui.rotationTransitionInProgress
    val paletteIsLight = appColors.isLight
    val configuration = LocalConfiguration.current
    val windowSize = rememberAppWindowSize()
    val context = LocalContext.current
    val allowImmersive = !isTelevisionUi(context, configuration) &&
        isCompactDeviceConfiguration(
            widthDp = windowSize.widthDp,
            heightDp = windowSize.heightDp,
        )
    SideEffect {
        if (rotationTransitionInProgress) return@SideEffect
        val window = activity?.window
        if (window != null && !isInPip) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            val lightIcons = if (chrome.isVideo) false else paletteIsLight
            val darkNavigationScrim = shouldUseDarkScrimForLightNavigationBar(
                paletteIsLight,
                Build.VERSION.SDK_INT,
            )
            controller.isAppearanceLightStatusBars = lightIcons
            controller.isAppearanceLightNavigationBars = lightIcons && !darkNavigationScrim
            val inMultiWindow = runCatching { activity?.isInMultiWindowMode == true }.getOrDefault(false)
            if (!modalVisible && chrome.shouldHideSystemBars && allowImmersive && !inMultiWindow) {
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
}

@Composable
fun RestoreSystemBarsEffect(
    activity: Activity?,
    view: View,
) {
    val paletteIsLight = appColors.isLight
    val latestPaletteIsLight by rememberUpdatedState(paletteIsLight)
    DisposableEffect(activity, view) {
        val window = activity?.window
        onDispose {
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                val darkNavigationScrim = shouldUseDarkScrimForLightNavigationBar(
                    latestPaletteIsLight,
                    Build.VERSION.SDK_INT,
                )
                controller.show(WindowInsetsCompat.Type.systemBars())
                controller.isAppearanceLightStatusBars = latestPaletteIsLight
                controller.isAppearanceLightNavigationBars =
                    latestPaletteIsLight &&
                    !darkNavigationScrim
            }
        }
    }
}

@Composable
internal fun AutoHideControlsEffect(
    ui: PlayerScreenState,
    isVideo: Boolean,
    onAutoHide: () -> Unit,
    modalVisible: Boolean = false,
) {
    val chrome = ui.toChromeState(isVideo)
    val currentOnAutoHide by rememberUpdatedState(onAutoHide)
    LaunchedEffect(chrome, ui.interactionTick, modalVisible) {
        if (chrome.shouldAutoHideControls && !modalVisible) {
            delay(InteractionTiming.ControlsAutoHideMs)
            currentOnAutoHide()
        }
    }
}

@Composable
internal fun HudAutoHideEffect(
    ui: PlayerScreenState,
    onHide: () -> Unit,
) {
    val currentOnHide by rememberUpdatedState(onHide)
    val hudVisible = ui.hudVisible
    val revision = ui.hudRevision
    LaunchedEffect(hudVisible, revision) {
        if (hudVisible) {
            delay(InteractionTiming.HudVisibleMs)
            currentOnHide()
        }
    }
}

data class PlaybackSnapshot(
    val isPlaying: Boolean,
    val playWhenReady: Boolean,
    val isBuffering: Boolean,
    val durationMs: Long,
    val bufferedPositionMs: Long,
    val currentPositionMs: Long,
)

@Composable
fun PlaybackProgressEffect(
    player: Player,
    itemId: Long,
    playRequestId: Int,
    onSnapshot: (PlaybackSnapshot) -> Unit,
    onPersistProgress: (Long, Long) -> Unit,
) {
    val currentOnSnapshot by rememberUpdatedState(onSnapshot)
    val currentOnPersistProgress by rememberUpdatedState(onPersistProgress)
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(player, itemId, playRequestId, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastSavedAt = 0L
            while (isActive) {
                val playerDuration = player.duration
                currentOnSnapshot(
                    PlaybackSnapshot(
                        isPlaying = player.isPlaying,
                        playWhenReady = player.playWhenReady,
                        isBuffering = player.playbackState == Player.STATE_BUFFERING,
                        durationMs = playerDuration,
                        bufferedPositionMs = player.bufferedPosition.coerceAtLeast(0L),
                        currentPositionMs = player.currentPosition.coerceAtLeast(0L),
                    ),
                )
                val now = SystemClock.elapsedRealtime()
                if (PlaybackResumePolicy.shouldPersist(now, lastSavedAt, player.isPlaying)) {
                    currentOnPersistProgress(player.currentPosition, playerDuration)
                    lastSavedAt = now
                }
                delay(InteractionTiming.ProgressSnapshotIntervalMs)
            }
        }
    }
}

@Composable
fun PlayerPlaybackLifecycleEffect(
    player: Player,
    onPlayerError: (PlaybackException) -> Unit,
    onDisposeCleanup: () -> Unit,
) {
    val currentOnPlayerError by rememberUpdatedState(onPlayerError)
    val currentOnDisposeCleanup by rememberUpdatedState(onDisposeCleanup)
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                currentOnPlayerError(error)
            }
        }
        player.addListener(listener)
        onDispose {
            currentOnDisposeCleanup()
            player.removeListener(listener)
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
internal val PlayerResizeModes: List<Pair<Int, Int>> = listOf(
    AspectRatioFrameLayout.RESIZE_MODE_FIT to R.string.player_resize_fit,
    AspectRatioFrameLayout.RESIZE_MODE_ZOOM to R.string.player_resize_zoom,
    AspectRatioFrameLayout.RESIZE_MODE_FILL to R.string.player_resize_fill,
)

fun applyWindowBrightness(activity: Activity?, value: Float) {
    val window = activity?.window ?: return
    val attributes = window.attributes
    attributes.screenBrightness = value
    window.attributes = attributes
}

/**
 * 判断播放页销毁时是否应停止并清空播放会话：仅在用户主动退出（onBack/系统返回）或 Activity 真正 finishing 时停止；
 * 配置重建（isChangingConfigurations）与系统回收后台 Activity（isFinishing=false）保持后台播放会话。
 */
internal fun shouldStopPlaybackOnDispose(
    exitRequested: Boolean,
    isChangingConfigurations: Boolean,
    isFinishing: Boolean,
): Boolean {
    if (exitRequested) return true
    if (isChangingConfigurations) return false
    return isFinishing
}

/** 在 IO 线程读取系统亮度设置并换算到 [0.01, 1]，读取失败回退 0.5。 */
fun resolveSystemBrightness(context: Context): Float = runCatching {
    PlayerBrightnessPersistence.fromSystemSetting(
        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS),
    )
}.getOrDefault(PlayerBrightnessPersistence.DEFAULT_SYSTEM_BRIGHTNESS)
