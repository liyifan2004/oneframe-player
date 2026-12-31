/*
[INPUT]: 依赖 android.content.Context、android.content.pm.ActivityInfo、android.os.SystemClock、android.view.View；依赖 Compose（Composable、DisposableEffect、LaunchedEffect、getValue、setValue、mutableStateOf、remember、rememberCoroutineScope、rememberUpdatedState、LocalContext/LocalResources/LocalDensity/LocalHapticFeedback/LocalView）、ui.focus.FocusRequester、ui.res.stringResource、lifecycle-runtime-compose、ui.components（AppNavigationBackHandler、isTelevisionUi、rememberAppWindowSize）、Media3（Player、PlayerView、UnstableApi）与图标；依赖 domain（AbRepeatPolicy、IncognitoPolicy、InteractionTiming、LockBackAction、MediaType、PlaybackSpeedPolicy、PlayerLockPolicy、RotationTransition、SpeedScopePolicy、SubtitleAutoMatchPolicy、SubtitleStylePolicy）、data（SubtitleAssociationStore、LyricsAssociationStore）、playback（LocalPlaybackEngine、LocalPlaybackEngineProvider、PlaybackService）、ui.findActivity、ui.settings.LocalAppSettingsRepository/LocalMediaRepository、ui.folder（FolderMessage、resolveText、FolderTagController、FolderTagDialog、FolderTagUiState）、ui.update.LocalUpdateManager、kotlinx.coroutines（CancellationException、Dispatchers、withContext、flow.collect、flow.first、withTimeoutOrNull）与同包 PlayerExitRotationPolicy/PlayerDeviceOrientation、util.AppLog 与同包播放器组件/存储
[OUTPUT]: 导出 PlayerRoute 使用的 PlayerScreen 可组合入口（无额外公开状态；创建 recordingDialogReturnFocusRequester 同时传入录屏控制器与布局主播放键，向 FolderTagDialog 传入 tagDialogReturnFocusRequester 并按 activeSheet 与 pendingTagOpen 处理设置/标签弹层的焦点归还）
[POS]: ui/player 的播放页编排入口。队列命令处理器与共享睡眠定时协调器随 PlayerViewModel 存活（离开页面后台切集与定时暂停仍生效，退出会话立即清理定时持久化）；进度观察者经 ScreenProgressObserverLifecycleEffect 绑定 STARTED 生命周期；前台服务经 PlaybackServiceSyncEffect 在 ON_START 与 playWhenReady 变真时幂等重建（服务被系统后台停止后返回页面再播恢复通知，服务已运行时不重复启动）；不再持有 SnackbarHostState，录屏结果副作用不再接收宿主参数，提示统一经全局 AppNotice 通道（弹层内容窗口自挂默认参数 AppNoticeHost）；组合内登记活跃播放页与前台播完处理器（组合销毁后回退后台自动连播与 END_OF_CURRENT 停止；END_OF_CURRENT 先结束播放再显示定时停止 HUD 避免被 showEndedState 隐藏）；打开所在目录经 shouldStopPlaybackWhenLeavingPlayer 先落盘并停止引擎与前台服务，避免播放页 ViewModel 销毁后孤儿播放；切集按 PlayerLockPolicy.resolveLockStateAfterMediaChange 真正解除锁定；会话横竖屏覆盖经 ViewModel SavedStateHandle 跨配置重建保持并在离开时清除；使用 rememberInitialPlayerScreenState（一次初始化 + listSaver 含错误态、endedBySleepTimer 与 activeSheet）、rememberPlayerItemState 与单源 activeSheet；媒体切换判定改用 itemId|uri 媒体键（rememberPlayerItemState 的 rememberSaveable 键同步含 itemUri），仅真正切集或网络直链换 URI 时关闭弹层、清除手动轨道覆盖与 A-B 回环跟踪并重置播放态与控制层可见，配置重建复用引擎时保留控制层/轨道/AB/弹层恢复并在旋转后保留 endedBySleepTimer（重置仅由 mediaChanged 守卫）；弹层单源 activeSheet 与 pendingSheet 先关旧再开机制保留，播放设置面板已改为单层内联不再发起二级切层；打开标签先关闭设置弹层并经 pendingTagOpen 等旧弹层退场后再打开 FolderTagDialog，保存并传入 returnFocusRequester，布局在标签弹层关闭后才按序归还主窗口设置触发或主播放键焦点；经 LocalPlayerMediaType 向弹层提供媒体类型以隐藏不适用外挂入口；字幕字号按组合字体倍率缩放；通知权限说明仅在播放意图后展示；单一 AppNavigationBackHandler 在手势完成后经 resolvePlayerBackAction 仅视频按锁定→收起控制层（音频控件常显、触摸探索下跳过并直接退出）→退出分发，取消手势不触发返回；手势进行中且下一步为收起控制层时按 backState.backGestureProgress 预览淡出控制层（进度只在绘制阶段读取）；切集通过意图方法重置；进程恢复按 resumePaused 以 playWhenReady=false 准备并标记播放会话来源为自动续播（其余手动准备标记手动播放）；配置重建/返回页面经 shouldReusePreparedEngine 与已处理 playRequestId 复用已准备引擎（含 ENDED 状态复用），用户重播/重试产生新 playRequestId 必须重新 prepareAndPlay；同一媒体重播/重试时 resetTrackSelection 后同步清空 manualTrackOverride 与轨道恢复键使偏好恢复按新 playRequestId 重跑；错误态保存 playRequestId 并在同媒体已有错误时跳过自动准备，仅用户重试才重试，网络直链错误遮罩提供修改链接入口复用重新输入链接对话框；进入新请求或切集准备前经 clearPlaybackError 清除旧错误态（同请求旋转 preservedError 仍提前返回），新准备分支清除 isEnded 与 endedBySleepTimer 而保留配置重建复用 ENDED 与后台已准备结束显示；内部媒体不可重试错误经 onRemoveCurrentMedia 触发 ViewModel 移除，播放页收集 ViewModel mediaRemovalState 并在 removedMediaId 匹配当前媒体时消耗结果并退出播放页（在途与失败状态跨旋转保留不重复发请求）；字幕/歌词按 itemId+uri 重置与恢复（网络媒体修改链接同 id 换 URI 会重置并恢复新链接关联），视频凭 item.fileName 与存储根相对目录（经既有 repository.getFolderById 读取导入文件夹 sourcePath 并与 item.parentPath 交 SubtitleAutoMatchPolicy.storageRelativeDirectory 合成，根目录为空不扫描）自动匹配同目录同名字幕、音频凭同字段自动匹配同名 lrc（均受用户手动移除与关闭字幕偏好约束），外挂字幕控制器同时接收 mediaId 与 mediaUri 供附加前校验当前媒体目标并接收轨道偏好存储判定用户是否关闭字幕或改选内嵌轨；轨道偏好恢复键收敛为 itemId+uri+playRequestId，descriptors 经 rememberUpdatedState 读取最新值，仅在 IO 完成且媒体仍匹配后写入 restoredTrackItemKey，IO 取消或失败不永久跳过；挂载亮度/轨道偏好存储；外部媒体动作经 IO 查询 MIME；截图成功与队列移除撤销经全局提示通道提供分享/撤销动作，队列弹层回调新增 onResetQueueOrder 触发显式恢复自动排序，onGoToLibrary 复用 actions.onBack 退出播放页回媒体库；标签弹层消息转 HUD/liveRegion 播报；HudAutoHideEffect 直接传入 ui 并在自身组合读取 hudVisible/hudRevision，顶层不读取 HUD 状态；AutoHideControlsEffect 与 PlayerSystemBarsEffect 直接接收 ui 与 isVideo 在自身效果组合经 toChromeState 构建 chrome 快照，顶层不组装 PlayerChromeState；首次进入与每次 state.item.id 变化（切集/自动连播/队列切歌）经 announce 播报含「正在播放」前缀的媒体标题；媒体信息弹层经 onOpenPlaybackHistory 仅在正内部 mediaId 时提供播放记录入口并关闭设置面板后导航；退出清理仅在用户退出或 Activity finishing 时停止，配置重建与系统回收后台 Activity 保留会话；读取 settings.seekBackwardStepMs/seekForwardStepMs 作为双击与按钮共源快退/快进步长下发布局，并读取 settings.persistentPlayerProgress 驱动常驻进度条；退出与打开所在目录经 runOrDeferLeave 判定：窗口横屏且还原方向最终为竖屏时先写入还原方向（PlayerOrientationEffects exitRestoring），在 LaunchedEffect 中等待旋转过渡开始并落定（即时模式等待窗口变竖屏再过一帧）后执行停播与导航，PLAYER_EXIT_ROTATION_FALLBACK_MS 超时兜底直接退出。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.content.pm.ActivityInfo
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.LyricsAssociationStore
import com.liyifan.oneframe.data.SubtitleAssociationStore
import com.liyifan.oneframe.domain.AbRepeatPolicy
import com.liyifan.oneframe.domain.IncognitoPolicy
import com.liyifan.oneframe.domain.InteractionTiming
import com.liyifan.oneframe.domain.LockBackAction
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.PlaybackHistoryPolicy
import com.liyifan.oneframe.domain.PlaybackResumePolicy
import com.liyifan.oneframe.domain.PlaybackSessionSource
import com.liyifan.oneframe.domain.PlaybackSpeedPolicy
import com.liyifan.oneframe.domain.PlaybackTransportPolicy
import com.liyifan.oneframe.domain.PlayerLockPolicy
import com.liyifan.oneframe.domain.RotationTransition
import com.liyifan.oneframe.domain.SpeedScopePolicy
import com.liyifan.oneframe.domain.SubtitleAutoMatchPolicy
import com.liyifan.oneframe.domain.SubtitleStylePolicy
import com.liyifan.oneframe.playback.LocalPlaybackEngine
import com.liyifan.oneframe.playback.LocalPlaybackEngineProvider
import com.liyifan.oneframe.playback.PlaybackService
import com.liyifan.oneframe.ui.components.AppNavigationBackHandler
import com.liyifan.oneframe.ui.components.backGestureProgress
import com.liyifan.oneframe.ui.components.isTelevisionUi
import com.liyifan.oneframe.ui.components.rememberAppBackState
import com.liyifan.oneframe.ui.components.rememberAppWindowSize
import com.liyifan.oneframe.ui.findActivity
import com.liyifan.oneframe.ui.folder.FolderMessage
import com.liyifan.oneframe.ui.folder.FolderTagController
import com.liyifan.oneframe.ui.folder.FolderTagDialog
import com.liyifan.oneframe.ui.folder.FolderTagUiState
import com.liyifan.oneframe.ui.folder.resolveText
import com.liyifan.oneframe.ui.notice.AppNotice
import com.liyifan.oneframe.ui.notice.AppNoticeBus
import com.liyifan.oneframe.ui.notice.AppNoticeTone
import com.liyifan.oneframe.ui.settings.LocalAppSettingsRepository
import com.liyifan.oneframe.ui.settings.LocalMediaRepository
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.update.LocalUpdateManager
import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun PlayerScreen(
    state: PlayerUiState,
    viewModel: PlayerViewModel,
    onBack: () -> Unit,
    onOpenDirectory: (folderId: Long, path: String) -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenPlaybackHistory: (Long) -> Unit = {},
    onReenterExternalUrl: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val incognitoHudText = stringResource(R.string.player_hud_incognito_playback)
    val timerFinishedHudText = stringResource(R.string.player_hud_timer_finished)
    val timerEndOfCurrentHudText = stringResource(R.string.player_hud_timer_end_of_current)
    val abLoopHudText = stringResource(R.string.player_hud_ab_loop)
    val lifecycleOwner = LocalLifecycleOwner.current
    val view = LocalView.current
    val activity = remember(context) { context.findActivity() }
    val haptic = LocalHapticFeedback.current
    val settingsRepository = LocalAppSettingsRepository.current
    val settings by settingsRepository.settings.collectAsStateWithLifecycle()
    // LocalDensity.fontScale 已叠加系统字体缩放、应用字体倍率与 TV 倍率；
    // 字幕分数尺寸直接跟随该组合倍率，保证低视力用户同时受益于系统与应用字体设置。
    val captionFontScale = LocalDensity.current.fontScale
    val subtitleStyle = remember(
        settings.subtitleSize,
        settings.subtitlePosition,
        settings.subtitleBackground,
        settings.subtitleTextColor,
        captionFontScale,
    ) {
        val resolved = SubtitleStylePolicy.resolve(
            settings.subtitleSize,
            settings.subtitleBackground,
            settings.subtitleTextColor,
            settings.subtitlePosition,
        )
        resolved.copy(
            fractionalTextSize = (resolved.fractionalTextSize * captionFontScale)
                .coerceIn(0.5f, 2.2f),
        )
    }
    val subtitleStore = remember(context) { SubtitleAssociationStore(context) }
    val lyricsStore = remember(context) { LyricsAssociationStore(context) }
    val updateManager = LocalUpdateManager.current
    DisposableEffect(updateManager) {
        updateManager?.setPlaybackScreenActive(true)
        onDispose { updateManager?.setPlaybackScreenActive(false) }
    }
    val engineProvider = LocalPlaybackEngineProvider.current
    val engine = if (engineProvider != null) {
        remember(engineProvider) { engineProvider() }
    } else {
        LocalPlaybackEngine.current
    }
    val player = engine.player
    val item = state.item ?: return
    val itemId = item.id
    ScreenProgressObserverLifecycleEffect(engine = engine, lifecycleOwner = lifecycleOwner)
    DisposableEffect(viewModel) {
        viewModel.setPlaybackScreenActive(true)
        onDispose { viewModel.setPlaybackScreenActive(false) }
    }
    DisposableEffect(viewModel, activity) {
        onDispose {
            if (activity?.isChangingConfigurations != true) {
                viewModel.clearOrientationOverride()
            }
        }
    }
    val persistProgress: (Long, Long) -> Unit = remember(viewModel, player, settingsRepository, itemId) {
        { position: Long, duration: Long ->
            if (IncognitoPolicy.shouldPersistProgress(settingsRepository.settings.value.incognitoPlayback)) {
                val sourceItemId = player.currentMediaItem?.mediaId?.toLongOrNull() ?: itemId
                viewModel.recordPositionForItem(sourceItemId, position, duration)
            }
        }
    }
    val incognitoActive = IncognitoPolicy.shouldShowIndicator(settings.incognitoPlayback)
    val trackUiState = rememberPlayerTrackUiState(player, item.id)
    val latestTrackUiState by rememberUpdatedState(trackUiState)
    val isVideo = item.mediaType == MediaType.VIDEO
    val videoAspectRatio = trackUiState.techInfo.video?.let { video ->
        if (video.width > 0 && video.height > 0) {
            video.width.toFloat() / video.height.toFloat()
        } else {
            null
        }
    }
    val isInPip by PipModeState.isInPip.collectAsStateWithLifecycle()
    val orientationOverride by viewModel.orientationOverride.collectAsStateWithLifecycle()
    val windowSize = rememberAppWindowSize()
    val rotationTransitionEnabled = settings.rotationTransition == RotationTransition.SMOOTH
    val deviceOrientation = rememberPlayerDeviceOrientation()
    val initialRequestedOrientation = remember(activity) { activity?.requestedOrientation }
    val initialOrientationOverride = remember { orientationOverride }
    val restoreOrientation = remember(initialRequestedOrientation, initialOrientationOverride) {
        when {
            initialRequestedOrientation == null -> null
            initialOrientationOverride != null -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            else -> initialRequestedOrientation
        }
    }
    var pendingExitAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    PlayerOrientationEffects(
        activity = activity,
        orientation = settings.playerOrientation,
        isInPip = isInPip,
        sessionOverride = orientationOverride,
        orientationRestore = PlayerOrientationRestore(
            disposeTarget = restoreOrientation,
            exitTarget = if (pendingExitAction != null) restoreOrientation else null,
        ),
    )
    PlayerVideoPipEffects(
        player = player,
        itemId = item.id,
        isVideo = isVideo,
    )

    val ui = rememberInitialPlayerScreenState(item, settings, engine)
    val latestWindowSize by rememberUpdatedState(windowSize)
    val latestDeviceOrientation by rememberUpdatedState(deviceOrientation)
    val latestRestoreOrientation by rememberUpdatedState(restoreOrientation)
    val latestRotationTransitionEnabled by rememberUpdatedState(rotationTransitionEnabled)
    val latestUi by rememberUpdatedState(ui)
    val latestActivity by rememberUpdatedState(activity)
    val latestContext by rememberUpdatedState(context)
    val latestIsInPip by rememberUpdatedState(isInPip)
    val runOrDeferLeave: (() -> Unit) -> Unit = remember {
        { action ->
            if (pendingExitAction == null) {
                val targetActivity = latestActivity
                val canControlOrientation = targetActivity != null &&
                    !latestIsInPip &&
                    !targetActivity.isInMultiWindowMode &&
                    !isTelevisionUi(latestContext)
                val rotationSettings = readPlayerRotationSettings(latestContext)
                val rotateBack = shouldRotateBackBeforeExit(
                    PlayerExitRotationInput(
                        isWindowLandscape = latestWindowSize.isLandscape,
                        deviceOrientation = latestDeviceOrientation,
                        restoreOrientation = latestRestoreOrientation,
                        rotationSettings = rotationSettings,
                        canApplyOrientationRestore = canControlOrientation,
                    ),
                )
                if (rotateBack) {
                    pendingExitAction = action
                } else {
                    action()
                }
            }
        }
    }
    LaunchedEffect(pendingExitAction) {
        pendingExitAction ?: return@LaunchedEffect
        withTimeoutOrNull(PLAYER_EXIT_ROTATION_FALLBACK_MS) {
            if (latestRotationTransitionEnabled) {
                snapshotFlow { latestUi.rotationTransitionInProgress }.first { it }
                snapshotFlow { latestUi.rotationTransitionInProgress }.first { !it }
            } else {
                snapshotFlow { !latestWindowSize.isLandscape }.first { it }
                withFrameNanos { }
            }
        }
        pendingExitAction?.invoke()
    }
    val showHud: (PlayerHud) -> Unit = remember(ui) {
        showHud@{ newHud: PlayerHud ->
            if (ui.isControlsLocked) return@showHud
            ui.showHud(newHud)
        }
    }
    var liveAnnouncement by remember { mutableStateOf("") }
    var liveAnnouncementRevision by remember { mutableStateOf(0) }
    var pendingTagHudMessage by remember { mutableStateOf<String?>(null) }
    val announce: (String) -> Unit = remember {
        { message ->
            liveAnnouncement = message
            liveAnnouncementRevision++
        }
    }
    val playerMediaTitle = resolvePlayerMediaTitle(
        title = item.title,
        fileName = item.fileName,
        untitledFallback = stringResource(R.string.player_untitled_media),
    )
    val nowPlayingAnnouncement = stringResource(R.string.player_now_playing_format, playerMediaTitle)
    LaunchedEffect(item.id) {
        announce(nowPlayingAnnouncement)
    }
    val tagMessageSink: (FolderMessage) -> Unit = remember(context, showHud, announce) {
        { message ->
            val resolvedText = message.resolveText(context)
            if (resolvedText.isNotBlank()) {
                pendingTagHudMessage = resolvedText
                announce(resolvedText)
            }
        }
    }
    val brightnessStorage = remember(context) {
        SharedPreferencesPlayerBrightnessStorage(context.applicationContext)
    }
    val trackPreferenceStore = remember(context) {
        SharedPreferencesPlayerTrackPreferenceStorage(context.applicationContext)
    }
    val captureScope = rememberCoroutineScope()
    val mediaRepository = LocalMediaRepository.current
    val tagController = remember(mediaRepository, captureScope, tagMessageSink) {
        mediaRepository?.let { repository ->
            FolderTagController(
                repository = repository,
                scope = captureScope,
                messageSink = tagMessageSink,
            )
        }
    }
    val tagStateFlow = remember(tagController) {
        tagController?.state ?: MutableStateFlow(FolderTagUiState())
    }
    val tagState by tagStateFlow.collectAsStateWithLifecycle()
    var awaitingTagToggle by remember(tagController) { mutableStateOf(false) }
    var pendingTagOpen by remember { mutableStateOf(false) }
    val tagDialogVisible = tagState.visible || pendingTagOpen
    // 底部弹层与标签弹层共享同一模态可见状态，驱动自动隐藏、系统栏与布局层模态行为。
    val modalVisible = ui.activeSheet != null || tagDialogVisible
    val tagDialogReturnFocusRequester = remember { FocusRequester() }
    LaunchedEffect(item.id) {
        pendingTagOpen = false
        tagController?.dismiss()
    }
    LaunchedEffect(tagState.pendingTagIds, tagState.visible, tagState.error) {
        if (!tagState.visible) {
            awaitingTagToggle = false
            return@LaunchedEffect
        }
        if (awaitingTagToggle && tagState.pendingTagIds.isEmpty()) {
            awaitingTagToggle = false
            if (tagState.error == null) {
                val message = resources.getString(R.string.player_tag_updated)
                pendingTagHudMessage = message
                announce(message)
            }
        }
    }
    LaunchedEffect(tagState.visible) {
        if (!tagState.visible) {
            val message = pendingTagHudMessage
            if (message != null) {
                pendingTagHudMessage = null
                showHud(PlayerHud(AppIcons.Sell, message))
            }
        }
    }
    val playerViewHolder = remember { PlayerViewHolder() }
    DisposableEffect(playerViewHolder, player) {
        onDispose {
            playerViewHolder.playerView?.let { attachedView ->
                if (attachedView.player === player) attachedView.player = null
            }
            playerViewHolder.playerView = null
        }
    }
    val itemUi = rememberPlayerItemState(
        itemId = item.id,
        itemUri = item.uri,
        initialSpeed = SpeedScopePolicy.speedForNewMedia(settings.speedScope, settings.rememberedSpeed),
    )
    var restoredTrackItemKey by remember { mutableStateOf<String?>(null) }
    val sheetStates = rememberPlayerSheetStates()
    val sleepTimer = viewModel.sleepTimer
    val sleepTimerState by sleepTimer.state.collectAsStateWithLifecycle()
    val sleepTimerRemainingTextState = sleepTimer.remainingText.collectAsStateWithLifecycle()
    val sleepTimerFinishedRevision by sleepTimer.finishedRevision.collectAsStateWithLifecycle()
    var seenTimerFinishedRevision by remember { mutableStateOf(sleepTimerFinishedRevision) }
    LaunchedEffect(sleepTimerFinishedRevision) {
        if (sleepTimerFinishedRevision != seenTimerFinishedRevision) {
            seenTimerFinishedRevision = sleepTimerFinishedRevision
            showHud(PlayerHud(AppIcons.Timer, timerFinishedHudText))
        }
    }
    val rewindStepMs = settings.seekBackwardStepMs
    val forwardStepMs = settings.seekForwardStepMs
    val recordingDialogReturnFocusRequester = remember { FocusRequester() }
    val screenRecording = rememberScreenRecordingController(
        context = context,
        dialogReturnFocusRequester = recordingDialogReturnFocusRequester,
    )
    val subtitleState = rememberPlayerExternalSubtitle(
        engine = engine,
        player = player,
        subtitleStore = subtitleStore,
        mediaId = item.id,
        mediaUri = item.uri,
        showHud = showHud,
        trackPreferenceStore = trackPreferenceStore,
    )
    val lyricsState = rememberPlayerLyrics(
        store = lyricsStore,
        mediaUri = item.uri,
        mediaId = item.id,
        showHud = showHud,
    )
    val itemMediaKey = playerMediaAssociationKey(item.id, item.uri)
    var lastPlayedMediaKey by remember { mutableStateOf(itemMediaKey) }
    var hasPreparedOnce by remember { mutableStateOf(false) }
    val currentOnBack by rememberUpdatedState(onBack)
    val currentOnOpenDirectory by rememberUpdatedState(onOpenDirectory)
    val currentPersistProgress by rememberUpdatedState(persistProgress)
    // 退出清理只发生一次：onBack/系统返回兜底/Activity 真正结束时置位并立即停止；
    // 配置重建与前往设置保留播放会话；打开所在文件夹会销毁播放页 ViewModel，需先落盘并停止避免孤儿播放。
    val sessionExitState = remember { PlayerSessionExitState() }
    val stopPlaybackSession: () -> Unit = remember(
        engine,
        context,
        viewModel,
        sessionExitState,
        player,
        playerViewHolder,
    ) {
        {
            viewModel.clearOrientationOverride()
            viewModel.clearSleepTimerSession()
            if (!sessionExitState.cleaned) {
                sessionExitState.cleaned = true
                currentPersistProgress(player.currentPosition, player.duration)
                playerViewHolder.playerView?.let { attachedView ->
                    if (attachedView.player === player) attachedView.player = null
                }
                engine.stopAndClear()
                PlaybackService.stop(context)
            }
        }
    }
    val requestExitPlayback: () -> Unit = remember(engine, context, stopPlaybackSession, runOrDeferLeave) {
        {
            runOrDeferLeave {
                sessionExitState.exitRequested = true
                stopPlaybackSession()
                currentOnBack()
            }
        }
    }
    val openDirectoryFromPlayer: (Long, String) -> Unit = remember(
        viewModel,
        sessionExitState,
        stopPlaybackSession,
        runOrDeferLeave,
    ) {
        { folderId, path ->
            runOrDeferLeave {
                if (shouldStopPlaybackWhenLeavingPlayer(PlayerLeaveReason.OPEN_DIRECTORY)) {
                    sessionExitState.exitRequested = true
                    stopPlaybackSession()
                }
                currentOnOpenDirectory(folderId, path)
            }
        }
    }
    val actions = remember(
        context,
        activity,
        engine,
        player,
        viewModel,
        settingsRepository,
        haptic,
        ui,
        itemUi,
        sleepTimer,
        subtitleState,
        lyricsState,
        persistProgress,
        itemId,
        item.uri,
        isVideo,
        isInPip,
        captureScope,
        brightnessStorage,
        trackPreferenceStore,
        openDirectoryFromPlayer,
    ) {
        PlayerScreenActions(
            context = context,
            activity = activity,
            engine = engine,
            player = player,
            viewModel = viewModel,
            settingsRepository = settingsRepository,
            haptic = haptic,
            itemUri = item.uri,
            ui = ui,
            itemUi = itemUi,
            sleepTimer = sleepTimer,
            subtitleState = subtitleState,
            lyricsState = lyricsState,
            persistProgress = persistProgress,
            isVideo = isVideo,
            isInPip = isInPip,
            scope = captureScope,
            brightnessStorage = brightnessStorage,
            trackPreferenceStore = trackPreferenceStore,
            trackUiStateProvider = { latestTrackUiState },
            onSessionOrientationChange = { requested -> viewModel.setOrientationOverride(requested) },
            onBack = { requestExitPlayback() },
            onOpenDirectory = { folderId, path -> openDirectoryFromPlayer(folderId, path) },
        )
    }
    val mediaRemovalState by viewModel.mediaRemovalState.collectAsStateWithLifecycle()
    val onRemoveCurrentMedia: (() -> Unit)? = remember(
        viewModel,
        item.id,
        item.uri,
    ) {
        if (item.id > 0L && !isExternalMediaId(item.id)) {
            val action: () -> Unit = { viewModel.removeCurrentMediaFromLibrary() }
            action
        } else {
            null
        }
    }
    LaunchedEffect(mediaRemovalState.removedMediaId, item.id) {
        if (mediaRemovalState.removedMediaId == item.id) {
            viewModel.consumeMediaRemovalResult()
            actions.onBack()
        }
    }

    DisposableEffect(viewModel, actions) {
        viewModel.setForegroundPlaybackEndedHandler {
            val stoppedByEndOfCurrent = viewModel.sleepTimer.isEndOfCurrent()
            if (stoppedByEndOfCurrent) {
                viewModel.sleepTimer.clear()
                ui.applyEndedBySleepTimer(true)
            }
            actions.handlePlaybackEnded()
            if (stoppedByEndOfCurrent) {
                showHud(PlayerHud(AppIcons.Timer, timerEndOfCurrentHudText))
            }
        }
        onDispose { viewModel.setForegroundPlaybackEndedHandler(null) }
    }

    // 仅视频页返回键先收起控制层；音频控件常显且 TalkBack/触摸探索下直接退出，避免循环。
    val hideControlsOnBack = isVideo &&
        !ui.isControlsLocked &&
        ui.controlsVisible &&
        !isInPip &&
        !ui.isEnded &&
        ui.playbackErrorCategory == null &&
        !ui.touchExplorationEnabled
    // 返回键单一优先级分发：锁定先解锁 → 控制层可见且非触摸探索先收起 → 其余经退出入口出栈；
    // 触摸探索下直接退出，隐藏控制层由画面语义点击「显示播放控制」唤回，避免循环。
    val backState = rememberAppBackState()
    // 返回手势进行中且下一步是收起控制层时，按手势进度预览淡出；取消手势时进度归零自动恢复。
    val currentHideControlsOnBack by rememberUpdatedState(hideControlsOnBack)
    val backHideControlsProgress: () -> Float = remember(backState) {
        {
            val hideOnBack = currentHideControlsOnBack
            if (hideOnBack &&
                resolvePlayerBackAction(ui.isControlsLocked, hideOnBack) == PlayerBackAction.HIDE_CONTROLS
            ) {
                backState.backGestureProgress
            } else {
                0f
            }
        }
    }
    AppNavigationBackHandler(enabled = true, state = backState) {
        when (resolvePlayerBackAction(ui.isControlsLocked, hideControlsOnBack)) {
            PlayerBackAction.UNLOCK_CONTROLS -> {
                val action = PlayerLockPolicy.consumeBackWhenLocked(ui.isControlsLocked)
                if (action == LockBackAction.UNLOCK) actions.unlockControls()
            }

            PlayerBackAction.HIDE_CONTROLS -> ui.hideControls()
            PlayerBackAction.EXIT -> actions.onBack()
        }
    }

    var captureSuccess by remember { mutableStateOf<CaptureResult.Success?>(null) }
    val onCaptureFrame: () -> Unit = {
        capturePlayerFrame(
            context = context,
            playerView = playerViewHolder.playerView,
            title = item.title,
            ui = ui,
            scope = captureScope,
            showHud = showHud,
            onSuccess = { success -> captureSuccess = success },
        )
    }

    val onSharePlaybackPosition: () -> Unit = {
        sharePlaybackPosition(
            context = context,
            activity = activity,
            item = item,
            positionMs = ui.currentPositionMs,
            durationMs = ui.durationMs,
            showHud = showHud,
        )
    }

    val onShareMediaFile: () -> Unit = {
        shareMediaFile(
            context = context,
            activity = activity,
            item = item,
            showHud = showHud,
            scope = captureScope,
        )
    }
    val onOpenMediaExternally: () -> Unit = {
        openMediaExternally(
            context = context,
            activity = activity,
            item = item,
            showHud = showHud,
            scope = captureScope,
        )
    }

    // 分享动作可能在校验旋转或离开播放页后才被点击：用应用级作用域与全局提示，不绑定组合作用域与播放页 HUD。
    val postShareFailedNotice: (PlayerHud) -> Unit = { hud ->
        AppNoticeBus.post(
            AppNotice.plain(
                id = nextPlayerNoticeId("player-share-failed"),
                text = hud.text,
                tone = AppNoticeTone.DANGER,
            ),
        )
    }
    val onShareRecording: (List<String>) -> Unit = { uris ->
        shareRecordedVideos(
            context = context,
            activity = activity,
            uris = uris,
            showHud = postShareFailedNotice,
        )
    }
    rememberScreenRecordingResultEffect(
        showHud = showHud,
        onShareRecording = onShareRecording,
    )
    val onToggleScreenRecording: () -> Unit = {
        if (!screenRecording.isRecording.value) actions.closeSettingsSheet()
        screenRecording.onToggleRecording()
    }

    AccessibilityTouchExplorationEffect(context = context, ui = ui)

    PlayerPipTransitionEffect(
        isInPip = isInPip,
        player = player,
        itemUi = itemUi,
        ui = ui,
        speedPreservePitch = settings.speedPreservePitch,
    )

    NotificationPermissionEffect(
        context = context,
        isInPip = isInPip,
        playbackStarted = ui.playWhenReady || ui.isPlaying,
    )

    LaunchedEffect(incognitoActive) {
        if (incognitoActive) {
            showHud(PlayerHud(AppIcons.VisibilityOff, incognitoHudText))
        }
    }

    val shouldKeepScreenOn = isVideo && settings.keepScreenOnVideo
    KeepScreenOnAndBrightnessEffect(
        view = view,
        activity = activity,
        shouldKeepScreenOn = shouldKeepScreenOn,
        context = context,
        onBrightnessResolved = { resolved -> ui.applyBrightnessValue(resolved) },
        brightnessStorage = brightnessStorage,
    )

    PlayerEngineEffects(engine = engine, settings = settings, ui = ui)

    LaunchedEffect(item.id, item.uri) {
        subtitleState.resetForItem(item.id, item.uri)
        lyricsState.resetForItem(item.id, item.uri)
    }

    PlaybackServiceSyncEffect(
        context = context,
        itemKey = "${item.id}:${item.uri}",
        title = item.title,
        ui = ui,
        lifecycleOwner = lifecycleOwner,
    )

    LaunchedEffect(item.id, item.uri, state.playRequestId) {
        val preservedError = ui.playbackErrorCategory != null &&
            ui.errorPlayRequestId == state.playRequestId &&
            lastPlayedMediaKey == itemMediaKey &&
            player.mediaItemCount > 0 &&
            player.currentMediaItem?.mediaId == item.id.toString() &&
            player.currentMediaItem?.localConfiguration?.uri?.toString() == item.uri
        if (preservedError) {
            ui.applyControlsVisible(!ui.isControlsLocked)
            ui.noteInteraction()
            return@LaunchedEffect
        }
        ui.clearPlaybackError()
        val preparedExternally = ui.backgroundPreparedItemId == item.id &&
            ui.backgroundPreparedPlayRequestId == state.playRequestId
        val preparedAndEnded = preparedExternally && ui.backgroundPreparedEnded
        if (preparedExternally) {
            ui.clearBackgroundPrepared()
        }
        if (preparedAndEnded) {
            lastPlayedMediaKey = itemMediaKey
            viewModel.markPlayRequestHandled(state.playRequestId)
            ui.enterPreparedEndedState(item.durationMs)
            if (state.endedBySleepTimer) {
                ui.applyEndedBySleepTimer(true)
                showHud(PlayerHud(AppIcons.Timer, timerEndOfCurrentHudText))
            }
            return@LaunchedEffect
        }
        val mediaChanged = lastPlayedMediaKey != itemMediaKey
        lastPlayedMediaKey = itemMediaKey
        val sessionPositionMs = if (!hasPreparedOnce) {
            viewModel.sessionResumePositionMs(item.id)
        } else {
            null
        }
        hasPreparedOnce = true
        val effectiveStartPositionMs = sessionPositionMs?.let { latest ->
            PlaybackResumePolicy.startPositionMs(
                latest,
                item.durationMs,
                settings.resumeRewindSeconds * 1000L,
            )
        } ?: state.startPositionMs
        if (mediaChanged) {
            val keepLocked = PlayerLockPolicy.resolveLockStateAfterMediaChange(
                locked = ui.isControlsLocked,
                mediaChanged = mediaChanged,
            )
            if (keepLocked) {
                ui.hideLockOverlay()
            } else {
                ui.unlockControls()
                ui.hideLockOverlay()
            }
        }
        if (mediaChanged) {
            ui.resetPlaybackForItemChange()
        }
        val engineAlreadyPrepared = shouldReusePreparedEngine(
            itemId = item.id,
            currentMediaId = player.currentMediaItem?.mediaId,
            mediaItemCount = player.mediaItemCount,
            isIdle = player.playbackState == androidx.media3.common.Player.STATE_IDLE ||
                player.playerError != null,
            isEnded = player.playbackState == androidx.media3.common.Player.STATE_ENDED,
            playRequestId = state.playRequestId,
            handledPlayRequestId = viewModel.handledPlayRequestId(),
            preparedExternally = preparedExternally,
            itemUri = item.uri,
            currentMediaUri = player.currentMediaItem?.localConfiguration?.uri?.toString(),
        )
        val treatAsPrepared = engineAlreadyPrepared
        if (treatAsPrepared) {
            val resolvedDurationMs = player.duration.takeIf { it > 0L } ?: item.durationMs
            val engineEnded = !preparedExternally &&
                player.playbackState == androidx.media3.common.Player.STATE_ENDED
            val endedByBackgroundSleepTimer = state.endedBySleepTimer && engineEnded
            if (endedByBackgroundSleepTimer) {
                ui.applyEndedBySleepTimer(true)
            }
            ui.applyPreparedPlayerState(
                currentPositionMs = player.currentPosition.coerceAtLeast(0L),
                bufferedPositionMs = player.bufferedPosition.coerceAtLeast(0L),
                durationMs = resolvedDurationMs,
                ended = engineEnded,
            )
            if (endedByBackgroundSleepTimer) {
                showHud(PlayerHud(AppIcons.Timer, timerEndOfCurrentHudText))
            }
            viewModel.markPlayRequestHandled(state.playRequestId)
        } else {
            ui.applyEnded(false)
            ui.applyEndedBySleepTimer(false)
            viewModel.clearEndedBySleepTimer()
            ui.applyStartingPosition(effectiveStartPositionMs, item.durationMs)
        }
        if (mediaChanged) {
            ui.closeAllSheets()
            itemUi.applyManualTrackOverride(false)
            restoredTrackItemKey = null
            itemUi.resetAbLoopTracking()
        }
        if (preparedExternally) {
            applyTrackLanguagePreferences(
                player = player,
                preferredAudioLanguage = settings.preferredAudioLanguage,
                preferredSubtitleLanguage = settings.preferredSubtitleLanguage,
            )
        } else if (!treatAsPrepared) {
            resetTrackSelection(player)
            if (!mediaChanged) {
                // 同一媒体重播/重试：清空手动覆盖标记与恢复键，使轨道偏好恢复按新 playRequestId 重跑。
                itemUi.applyManualTrackOverride(false)
                restoredTrackItemKey = null
            }
            applyTrackLanguagePreferences(
                player = player,
                preferredAudioLanguage = settings.preferredAudioLanguage,
                preferredSubtitleLanguage = settings.preferredSubtitleLanguage,
            )
            engine.applyVolumeLevel(ui.volumeLevel)
            val shouldAutoPlay = !state.resumePaused
            engine.prepareAndPlay(
                uri = item.uri,
                startPositionMs = effectiveStartPositionMs,
                speed = PlaybackSpeedPolicy.effectiveSpeed(itemUi.speed, false),
                title = item.title,
                displayTitle = item.title,
                mediaId = item.id,
                playWhenReady = shouldAutoPlay,
                sessionSource = if (state.resumePaused) {
                    PlaybackSessionSource.AUTO_RESUME
                } else {
                    PlaybackSessionSource.MANUAL
                },
            )
            viewModel.markPlayRequestHandled(state.playRequestId)
            if (!shouldAutoPlay) {
                ui.applyPlayWhenReady(false)
            }
        }
        if (state.resumePaused) {
            viewModel.consumeResumePaused()
        }
        val storageRelativeDirectory = withContext(Dispatchers.IO) {
            // 外部媒体或文件夹读取失败时不回退猜测存储根，返回空目录由扫描器跳过（根目录不扫描）。
            val folderSourcePath: String? = if (item.folderId > 0L) {
                try {
                    mediaRepository?.getFolderById(item.folderId)?.sourcePath
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Exception) {
                    AppLog.w(TAG, "读取播放媒体所属文件夹失败 folderId=${item.folderId}", error)
                    null
                }
            } else {
                null
            }
            if (folderSourcePath == null) {
                ""
            } else {
                SubtitleAutoMatchPolicy.storageRelativeDirectory(folderSourcePath, item.parentPath)
            }
        }
        subtitleState.restoreForItem(
            itemId = item.id,
            mediaUri = item.uri,
            mediaFileName = if (isVideo) item.fileName else "",
            mediaRelativePath = if (isVideo) storageRelativeDirectory else "",
        )
        lyricsState.restoreForItem(
            itemId = item.id,
            mediaUri = item.uri,
            mediaFileName = if (isVideo) "" else item.fileName,
            mediaRelativePath = if (isVideo) "" else storageRelativeDirectory,
        )
        if (mediaChanged) {
            ui.applyControlsVisible(!ui.isControlsLocked)
        }
        ui.noteInteraction()
    }

    LaunchedEffect(ui.pendingSheet, ui.activeSheet) {
        val pending = ui.pendingSheet ?: return@LaunchedEffect
        if (ui.activeSheet != null) return@LaunchedEffect
        while (sheetStates.anySheetVisible()) {
            delay(InteractionTiming.SheetDismissPollIntervalMs)
        }
        withFrameNanos { }
        withFrameNanos { }
        val next = ui.consumePendingSheet() ?: return@LaunchedEffect
        if (ui.activeSheet == null && ui.pendingSheet == null) {
            ui.openSheet(next)
        }
    }

    // 标签弹层先等设置弹层完全退场后再打开，避免两层弹层窗口同时争抢焦点。
    LaunchedEffect(pendingTagOpen, ui.activeSheet, tagState.visible) {
        if (!pendingTagOpen) return@LaunchedEffect
        if (ui.activeSheet != null) return@LaunchedEffect
        if (tagState.visible) {
            pendingTagOpen = false
            return@LaunchedEffect
        }
        while (sheetStates.anySheetVisible()) {
            delay(InteractionTiming.SheetDismissPollIntervalMs)
        }
        withFrameNanos { }
        withFrameNanos { }
        val controller = tagController
        if (controller == null) {
            pendingTagOpen = false
            return@LaunchedEffect
        }
        controller.open(listOf(item.id))
    }

    LaunchedEffect(
        item.id,
        settings.preferredAudioLanguage,
        settings.preferredSubtitleLanguage,
    ) {
        if (!itemUi.manualTrackOverride) {
            applyTrackLanguagePreferences(
                player = player,
                preferredAudioLanguage = settings.preferredAudioLanguage,
                preferredSubtitleLanguage = settings.preferredSubtitleLanguage,
            )
        }
    }

    LaunchedEffect(
        item.id,
        item.uri,
        state.playRequestId,
        trackUiState.sourceMediaId,
        trackUiState.sourceMediaUri,
        trackUiState.hasTrackDescriptors,
    ) {
        val restoreKey = playerTrackRestoreKey(item.id, item.uri, state.playRequestId)
        if (restoredTrackItemKey == restoreKey) return@LaunchedEffect
        val currentTracks = latestTrackUiState
        if (currentTracks.sourceMediaId != item.id || currentTracks.sourceMediaUri != item.uri) {
            return@LaunchedEffect
        }
        if (!currentTracks.hasTrackDescriptors) return@LaunchedEffect
        if (itemUi.manualTrackOverride) return@LaunchedEffect
        val preference = withContext(Dispatchers.IO) {
            try {
                trackPreferenceStore.load(item.uri)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                AppLog.w(TAG, "读取轨道偏好失败 uri=${item.uri}", error)
                null
            }
        }
        val latestTracks = latestTrackUiState
        if (latestTracks.sourceMediaId != item.id || latestTracks.sourceMediaUri != item.uri) {
            return@LaunchedEffect
        }
        if (!latestTracks.hasTrackDescriptors) return@LaunchedEffect
        if (itemUi.manualTrackOverride) return@LaunchedEffect
        if (preference == null) {
            restoredTrackItemKey = restoreKey
            return@LaunchedEffect
        }
        val resolved = preference.resolveAgainst(
            audioDescriptors = latestTracks.audioDescriptors,
            subtitleDescriptors = latestTracks.subtitleDescriptors,
        )
        if (!resolved.applied) {
            restoredTrackItemKey = restoreKey
            return@LaunchedEffect
        }
        itemUi.applyManualTrackOverride(true)
        resolved.audioTrackId?.let { trackId -> selectAudioChoice(player, trackId) }
        if (resolved.subtitlesOff) {
            selectSubtitleChoice(player, null)
        } else {
            resolved.subtitleTrackId?.let { trackId -> selectSubtitleChoice(player, trackId) }
        }
        restoredTrackItemKey = restoreKey
    }

    PlayerPlaybackLifecycleEffect(
        player = player,
        onPlayerError = { error ->
            persistProgress(player.currentPosition, player.duration)
            ui.showPlaybackError(
                error = error,
                playRequestId = state.playRequestId,
                isRemoteMedia = PlaybackTransportPolicy.isRemoteUri(state.item?.uri),
            )
        },
        onDisposeCleanup = {
            playerViewHolder.playerView?.let { attachedView ->
                if (attachedView.player === player) attachedView.player = null
            }
            currentPersistProgress(player.currentPosition, player.duration)
            val isChangingConfigurations = activity?.isChangingConfigurations == true
            val isFinishing = activity?.isFinishing == true
            viewModel.recordHostActivityDestroyState(
                isChangingConfigurations = isChangingConfigurations,
                isFinishing = isFinishing,
            )
            val shouldStop = shouldStopPlaybackOnDispose(
                exitRequested = sessionExitState.exitRequested,
                isChangingConfigurations = isChangingConfigurations,
                isFinishing = isFinishing,
            )
            if (shouldStop && !sessionExitState.cleaned) {
                sessionExitState.cleaned = true
                engine.stopAndClear()
                PlaybackService.stop(context)
            }
        },
    )

    PlaybackProgressEffect(
        player = player,
        itemId = item.id,
        playRequestId = state.playRequestId,
        onSnapshot = { snapshot ->
            viewModel.recordPlaybackState(snapshot.playWhenReady)
            ui.applyPlaybackSnapshot(
                isPlaying = snapshot.isPlaying,
                playWhenReady = snapshot.playWhenReady,
                isBuffering = snapshot.isBuffering,
                durationMs = snapshot.durationMs,
                bufferedPositionMs = snapshot.bufferedPositionMs,
                currentPositionMs = snapshot.currentPositionMs,
            )
            if (settings.abRepeatEnabled &&
                !ui.isDraggingSeek &&
                !ui.isEnded &&
                snapshot.playWhenReady &&
                AbRepeatPolicy.shouldLoop(snapshot.currentPositionMs, itemUi.abRepeatState)
            ) {
                val loopTarget = itemUi.abRepeatState.aMs
                val now = SystemClock.elapsedRealtime()
                if (loopTarget != null && now - itemUi.lastAbLoopSeekAtMs >= AB_LOOP_SEEK_THROTTLE_MS) {
                    itemUi.recordAbLoopSeek(now)
                    player.seekTo(loopTarget)
                    ui.setCurrentPosition(loopTarget)
                    if (!itemUi.abLoopHintShown) {
                        itemUi.markAbLoopHintShown()
                        showHud(PlayerHud(AppIcons.Repeat, abLoopHudText))
                    }
                }
            }
        },
        onPersistProgress = { position, duration -> persistProgress(position, duration) },
    )

    AutoHideControlsEffect(
        ui = ui,
        isVideo = isVideo,
        onAutoHide = { ui.hideControls() },
        modalVisible = modalVisible,
    )

    HudAutoHideEffect(ui = ui) {
        ui.hideHud()
    }

    PlayerSystemBarsEffect(
        activity = activity,
        view = view,
        ui = ui,
        isVideo = isVideo,
        isInPip = isInPip,
        modalVisible = modalVisible,
    )

    RestoreSystemBarsEffect(activity = activity, view = view)

    PlayerScreenLayout(
        item = item,
        state = state,
        ui = ui,
        itemUi = itemUi,
        backHideControlsProgress = backHideControlsProgress,
        sleepTimerState = sleepTimerState,
        sleepTimerRemainingTextState = sleepTimerRemainingTextState,
        actions = actions,
        player = player,
        subtitleStyle = subtitleStyle,
        isVideo = isVideo,
        isInPip = isInPip,
        shouldKeepScreenOn = shouldKeepScreenOn,
        incognitoActive = incognitoActive,
        haptic = haptic,
        rewindStepMs = rewindStepMs,
        forwardStepMs = forwardStepMs,
        settingsRepository = settingsRepository,
        gestureHorizontalSeekEnabled = settings.gestureHorizontalSeekEnabled,
        gestureDoubleTapSeekEnabled = settings.gestureDoubleTapSeekEnabled,
        gestureLongPressSpeedEnabled = settings.gestureLongPressSpeedEnabled,
        gestureStepSeekEnabled = settings.gestureStepSeekEnabled,
        hapticsEnabled = settings.hapticsEnabled,
        longPressSpeed = settings.longPressSpeed,
        onPlayerViewAvailable = { view -> playerViewHolder.playerView = view },
        lyricsLines = lyricsState.lines,
        onShowControlsByKey = {
            ui.showControls()
            actions.touchControls()
        },
        persistentProgress = settings.persistentPlayerProgress,
        queueUndo = state.undoQueueRemoval,
        onUndoQueueRemove = { viewModel.undoQueueRemoval() },
        isRecording = screenRecording.isRecording.value,
        onStopRecording = screenRecording.onToggleRecording,
        videoAspectRatio = videoAspectRatio,
        abRepeatEnabled = settings.abRepeatEnabled,
        liveAnnouncement = liveAnnouncement,
        liveAnnouncementRevision = liveAnnouncementRevision,
        captureResult = captureSuccess,
        onShareCapture = captureSuccess?.shareUri?.let { uri ->
            {
                shareCapturedImage(
                    context = context,
                    activity = activity,
                    uri = uri,
                    showHud = postShareFailedNotice,
                )
            }
        },
        onDismissCaptureResult = { captureSuccess = null },
        onReenterExternalUrl = if (onReenterExternalUrl != null &&
            PlayerMediaSharePolicy.isNetworkMediaUri(item.uri)
        ) {
            onReenterExternalUrl
        } else {
            null
        },
        onRemoveCurrentMedia = onRemoveCurrentMedia,
        mediaRemovalState = mediaRemovalState,
        onClearMediaRemovalFailure = { viewModel.clearMediaRemovalFailure() },
        tagDialogVisible = tagDialogVisible,
        tagDialogReturnFocusRequester = tagDialogReturnFocusRequester,
        recordingDialogReturnFocusRequester = recordingDialogReturnFocusRequester,
    )

    val sheetCallbacks = PlayerSheetsCallbacks(
        shuffleEnabled = state.shuffleEnabled,
        onShuffleToggle = viewModel::toggleShuffle,
        onRemoveQueueIndex = viewModel::removeQueueIndex,
        onMoveQueueIndex = viewModel::moveQueueIndex,
        onResetQueueOrder = viewModel::resetQueueOrder,
        onClearQueue = viewModel::clearQueue,
        onUndoQueueRemove = viewModel::undoQueueRemoval,
        onGoToLibrary = { actions.onBack() },
        isRecording = screenRecording.isRecording.value,
        onToggleScreenRecording = onToggleScreenRecording,
        isCapturing = ui.isCapturing,
        onCaptureFrame = if (isVideo) onCaptureFrame else null,
        onStepFrame = if (isVideo) actions.stepFrame else null,
        onSharePlaybackPosition = onSharePlaybackPosition,
        onShareMediaFile = onShareMediaFile,
        onOpenMediaExternally = onOpenMediaExternally,
        onSpeedScopeChange = settingsRepository::setSpeedScope,
        onOpenTags = if (tagController != null && item.id > 0L) {
            {
                actions.closeSettingsSheet()
                pendingTagOpen = true
            }
        } else {
            null
        },
        onOpenDirectory = {
            actions.onOpenDirectory(item.folderId, item.parentPath)
        },
        onOpenGlobalSettings = {
            actions.closeSettingsSheet()
            onOpenSettings()
        },
        onOpenPlaybackHistory = if (PlaybackHistoryPolicy.isEntryAvailableForMedia(item.id)) {
            {
                actions.closeSettingsSheet()
                onOpenPlaybackHistory(item.id)
            }
        } else {
            null
        },
    )
    CompositionLocalProvider(LocalPlayerMediaType provides item.mediaType) {
        PlayerSheetsBinding(
            binding = PlayerSheetsBindingState(
                item = item,
                state = state,
                ui = ui,
                itemUi = itemUi,
                sheetStates = sheetStates,
            ),
            context = PlayerSheetsBindingContext(
                sleepTimer = PlayerSleepTimerBinding(
                    state = sleepTimerState,
                    remainingText = sleepTimerRemainingTextState,
                ),
                trackUiState = trackUiState,
                subtitleState = subtitleState,
                lyricsState = lyricsState,
                settings = settings,
                actions = actions,
            ),
            callbacks = sheetCallbacks,
        )
    }
    if (tagState.visible) {
        FolderTagDialog(
            state = tagState,
            onDismiss = { tagController?.dismiss() },
            onToggleTag = { tagId ->
                tagController?.let { controller ->
                    controller.toggleTag(tagId)
                    if (controller.state.value.pendingTagIds.isNotEmpty()) {
                        awaitingTagToggle = true
                    }
                }
            },
            onCreateTag = { name, onResult ->
                tagController?.createTag(name) { error ->
                    onResult(error)
                    if (error == null) {
                        val message = resources.getString(R.string.player_tag_updated)
                        pendingTagHudMessage = message
                        announce(message)
                    }
                }
            },
            returnFocusRequester = tagDialogReturnFocusRequester,
        )
    }
}

/** 组合内持有的当前 PlayerView 非快照引用，供截图与离开清理使用而不触发重组。 */
private class PlayerViewHolder {
    var playerView: PlayerView? = null
}

/** 播放页退出清理状态：标记用户已请求退出与清理是否已执行，保证停止清理幂等。 */
private class PlayerSessionExitState {
    var exitRequested: Boolean = false
    var cleaned: Boolean = false
}

private const val TAG = "PlayerScreen"
