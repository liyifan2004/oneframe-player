/*
[INPUT]: 依赖 Compose animation（animateFloatAsState）、foundation（background/focusable/layout/windowInsetsPadding）、runtime（Composable/CompositionLocalProvider/State/getValue/mutableStateOf/remember/setValue）、lifecycle.compose.collectAsStateWithLifecycle、ui（Alignment/Modifier/Color/LocalContext/LocalDensity/LocalLayoutDirection/LocalResources/HapticFeedback）、ui.focus（focusRequester/onFocusChanged）、ui.input.pointer、ui.semantics（clearAndSetSemantics/invisibleToUser/paneTitle/semantics）、Media3 Player、data（AppSettingsRepository/MediaItemEntity）、domain（LrcLine/ResolvedSubtitleStyle/RotationTransition/ScreenLayoutPolicy/SleepTimerState）、ui.components（appTopSafeInsets/rememberAppWindowSize/rememberTelevisionDevice/rememberTelevisionOrKeyboardInput/rememberTelevisionOverscanHorizontal/rememberTelevisionOverscanVertical）、ui.theme（AppPlayerLayout/AppSpacing/AppTransparent/MediaOverlayTokens/Motion/Spacing/appColors）、R.string.player_rewind_seconds/player_forward_seconds、同包组件（PlayerPlaybackPolicies、PlayerKeyboardShortcuts、PlayerFoldLayout、PlayerGestureHost、PlayerOverlays、PlayerVideoSurfaceLayer、PlayerOverlayLayers、PlayerScreenControlLayers、PlayerScreenAudioLayer、PlayerScreenFocusEffects、PlayerScreenFeedbackEffects、PlayerScreenKeyEventModifier、PlayerScreenTabletopControls、PlayerScreenErrorState、PlayerScreenChromeLabels、PlayerBottomChrome、PlayerGestureHud、PlayerSpeedGuideOverlay、PlayerSpeedLockRing）与 ui.navigation（LocalMediaSharedTransitionActive、LocalMediaSharedTransitionLeaving、shouldHidePlayerChromeDuringSharedTransition）、ui.player.gesture.PlayerGestureUiState、rotation.playerRotationTransition、kotlin.math.abs
[OUTPUT]: 导出 internal PlayerScreenLayout 可组合函数（receive rewindStepMs/forwardStepMs、persistentProgress 与 gestureStepSeekEnabled 参数）、internal BoxScope.PlayerGestureFeedbackLayer 与 internal GestureHintItem/gestureHintItems 纯规则
[POS]: ui/player 的播放页编排层。读取窗口尺寸、折叠姿态与 rotationTransition 设置，维护派生显隐状态、底部控制层展开动画状态与 tabletop 放置状态，根容器开启 testTagsAsResourceId 暴露三段式 chrome 容器资源 id 供验收读取 bounds；横屏或 tabletop 时渲染画面层 B1 传输组，竖屏把同一传输组经 portraitTransport 注入 C 底部层；并以普通 Compose 状态持有手势状态、引导可见性与锁定倍速释放入口（不进 listSaver），把手势状态映射为 gestureInProgress（写入 PlayerScreenState 供系统栏手势期间保持隐藏）、进度条手势气泡（经 resolveGestureProgressBubble 传入底部控制内容，由唯一进度条在当前进度位置绘制）、顶部固定锚点栈内的倍速引导与居中下划锁定圆环（PlayerGestureFeedbackLayer 仅消费 appTopSafeInsets 顶部 inset 保持横屏水平居中）与常驻锁定倍速胶囊，底部控制层显隐经 resolvePlayerBottomChromePresentation 统一（常驻开始终可见，常驻关且控件收起时手势进度期间临时显示同款收起细条），PlayerGestureHost 经随 itemId+uri 重建的 itemUi 在换条目时重置手势引擎；在手势离开逐秒位移/累加相位时经 LiveAnnouncementNode 单次播报累计位移；装配焦点/弹层回归、手势提示、PlayerScreenNoticeEffects 全局提示投递、错误移除状态与键盘事件副作用，并组装视频表面、手势层、音频层、三段式控制层与浮层宿主，顶栏只在 controlsShown 时显示标题与路径，收起态不再渲染常驻标题；不再持有 SnackbarHostState 也不渲染自建 Snackbar 宿主（全局提示宿主位于应用根部，弹层内容窗口自挂默认参数 AppNoticeHost，不随 PiP 或弹层隐藏）；锁定倍速胶囊置顶栏下方右上角并位于锁定捕获层之上，控件或触控锁定后仍可点击解除；根容器挂载 playerRotationTransition 把翻转过渡开始/结束写入 PlayerScreenState，开启常驻进度条（由 settings.persistentPlayerProgress 传入的 persistentProgress 驱动）时底部控制层常驻并按 controlsShown 驱动同一进度条展开收回；经 state.folderNames[item.folderId] 取当前媒体文件夹名传给音频层与顶栏；读取 LocalMediaSharedTransitionActive，播放页共享容器转场进行中时不挂载视频表面层（避免 SurfaceView 脱离共享容器变换）；读取 LocalMediaSharedTransitionLeaving，播放页路由离场且共享转场进行中时按 shouldHidePlayerChromeDuringSharedTransition 把内层控件与内容透明度置 0，仅保留容器底色避免控件残留在收缩容器内；并以普通状态持有手势进度撤销报价，由 PlayerSeekUndoHost 在底栏右上方显示 4 秒自动消失的撤销胶囊，换条目或收到过期回调时清空；副作用与视觉实现下沉到同包各层文件。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.invisibleToUser
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.AppSettingsRepository
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.LrcLine
import com.liyifan.oneframe.domain.ResolvedSubtitleStyle
import com.liyifan.oneframe.domain.RotationTransition
import com.liyifan.oneframe.domain.ScreenLayoutPolicy
import com.liyifan.oneframe.domain.SleepTimerState
import com.liyifan.oneframe.ui.components.appTopSafeInsets
import com.liyifan.oneframe.ui.components.rememberAppWindowSize
import com.liyifan.oneframe.ui.components.rememberTelevisionDevice
import com.liyifan.oneframe.ui.components.rememberTelevisionOrKeyboardInput
import com.liyifan.oneframe.ui.components.rememberTelevisionOverscanHorizontal
import com.liyifan.oneframe.ui.components.rememberTelevisionOverscanVertical
import com.liyifan.oneframe.ui.navigation.LocalMediaSharedTransitionActive
import com.liyifan.oneframe.ui.navigation.LocalMediaSharedTransitionLeaving
import com.liyifan.oneframe.ui.navigation.shouldHidePlayerChromeDuringSharedTransition
import com.liyifan.oneframe.ui.player.gesture.PlayerGestureUiState
import com.liyifan.oneframe.ui.player.rotation.playerRotationTransition
import com.liyifan.oneframe.ui.theme.AppPlayerLayout
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTransparent
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.appColors
import kotlin.math.abs

internal enum class GestureHintItem {
    DOUBLE_TAP,
    HORIZONTAL_SEEK,
    VERTICAL_VIDEO,
    VERTICAL_AUDIO,
    LONG_PRESS_SPEED,
}

/** 按已开启的播放手势开关与媒体类型拼接首次手势提示项顺序；纵向亮度/音量始终可用。 */
internal fun gestureHintItems(
    isVideo: Boolean,
    gestureHorizontalSeekEnabled: Boolean,
    gestureDoubleTapSeekEnabled: Boolean,
    gestureLongPressSpeedEnabled: Boolean,
): List<GestureHintItem> = buildList {
    if (gestureDoubleTapSeekEnabled) add(GestureHintItem.DOUBLE_TAP)
    if (gestureHorizontalSeekEnabled) add(GestureHintItem.HORIZONTAL_SEEK)
    add(if (isVideo) GestureHintItem.VERTICAL_VIDEO else GestureHintItem.VERTICAL_AUDIO)
    if (gestureLongPressSpeedEnabled) add(GestureHintItem.LONG_PRESS_SPEED)
}

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun PlayerScreenLayout(
    item: MediaItemEntity,
    state: PlayerUiState,
    ui: PlayerScreenState,
    itemUi: PlayerItemState,
    sleepTimerState: SleepTimerState,
    sleepTimerRemainingTextState: State<String?>,
    actions: PlayerScreenActions,
    player: Player,
    subtitleStyle: ResolvedSubtitleStyle,
    isVideo: Boolean,
    backHideControlsProgress: () -> Float = { 0f },
    isInPip: Boolean,
    shouldKeepScreenOn: Boolean,
    incognitoActive: Boolean,
    haptic: HapticFeedback,
    rewindStepMs: Long,
    forwardStepMs: Long,
    settingsRepository: AppSettingsRepository,
    gestureHorizontalSeekEnabled: Boolean = true,
    gestureDoubleTapSeekEnabled: Boolean = true,
    gestureLongPressSpeedEnabled: Boolean = true,
    gestureStepSeekEnabled: Boolean = true,
    hapticsEnabled: Boolean = true,
    longPressSpeed: Float = com.liyifan.oneframe.domain.PlaybackSpeedPolicy.LONG_PRESS_SPEED,
    onPlayerViewAvailable: (PlayerView?) -> Unit = {},
    onShowControlsByKey: () -> Unit = {},
    lyricsLines: List<LrcLine> = emptyList(),
    persistentProgress: Boolean = false,
    queueUndo: QueueUndo? = null,
    onUndoQueueRemove: (() -> Unit)? = null,
    isRecording: Boolean = false,
    onStopRecording: (() -> Unit)? = null,
    videoAspectRatio: Float? = null,
    abRepeatEnabled: Boolean = false,
    liveAnnouncement: String = "",
    liveAnnouncementRevision: Int = 0,
    captureResult: CaptureResult.Success? = null,
    onShareCapture: (() -> Unit)? = null,
    onDismissCaptureResult: () -> Unit = {},
    onReenterExternalUrl: (() -> Unit)? = null,
    onRemoveCurrentMedia: (() -> Unit)? = null,
    mediaRemovalState: PlayerMediaRemovalState = PlayerMediaRemovalState(),
    onClearMediaRemovalFailure: () -> Unit = {},
    tagDialogVisible: Boolean = false,
    tagDialogReturnFocusRequester: FocusRequester? = null,
    recordingDialogReturnFocusRequester: FocusRequester? = null,
) {
    val subtitleSafeArea = remember { SubtitleSafeAreaController() }
    val focusTargets = rememberPlayerScreenFocusTargets(recordingDialogReturnFocusRequester)
    val rootFocusRequester = focusTargets.rootFocusRequester
    val bottomControlsHeight = remember { BottomControlsHeightHolder() }
    val screenDensity = LocalDensity.current
    val keyboardOrTelevisionInput = rememberTelevisionOrKeyboardInput()
    val televisionUi = rememberTelevisionDevice()
    val tvOverscanVertical = rememberTelevisionOverscanVertical()
    val tvOverscanHorizontal = rememberTelevisionOverscanHorizontal()
    var gestureUiState by remember {
        mutableStateOf(PlayerGestureUiState(PlayerGestureUiState.Phase.IDLE))
    }
    var speedGuideVisible by remember { mutableStateOf(false) }
    var speedGuideFirstTime by remember { mutableStateOf(false) }
    var lockedSpeedRelease by remember { mutableStateOf<(() -> Unit)?>(null) }
    var seekEndAnnouncement by remember { mutableStateOf("") }
    var seekEndAnnouncementRevision by remember { mutableStateOf(0) }
    var seekUndoOffer by remember { mutableStateOf<PlayerSeekUndoOffer?>(null) }
    var seekUndoRevision by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val resources = LocalResources.current
    val layoutDirection = LocalLayoutDirection.current
    val reenterExternalUrlFocusRequester = LocalReenterExternalUrlTriggerFocusRequester.current
    val errorState = rememberPlayerErrorMessageState(item, mediaRemovalState, ui)
    val chromeAvailable = !ui.isControlsLocked &&
        !ui.isEnded &&
        ui.playbackErrorCategory == null &&
        !isInPip
    val settings by settingsRepository.settings.collectAsStateWithLifecycle()
    val rotationTransitionEnabled = settings.rotationTransition == RotationTransition.SMOOTH
    val mediaSharedTransitionActive = LocalMediaSharedTransitionActive.current
    val hidePlayerChromeForSharedTransition = shouldHidePlayerChromeDuringSharedTransition(
        transitionActive = mediaSharedTransitionActive,
        routeLeaving = LocalMediaSharedTransitionLeaving.current,
    )
    val canRevealControlsByKey = chromeAvailable
    val anySheetVisible = ui.volumeSheetVisible ||
        ui.timerSheetVisible ||
        ui.tracksSheetVisible ||
        ui.queueSheetVisible ||
        ui.settingsSheetVisible ||
        ui.speedSheetVisible
    // 底部弹层与标签弹层共享同一模态可见状态：统一驱动自动隐藏、系统栏、字幕安全区、HUD 与表面重建。
    val modalVisible = anySheetVisible || tagDialogVisible
    val surfaceHost = remember { PlayerSurfaceHost() }
    val centerPlayFocusTarget = focusTargets.centerPlayFocusTarget(isVideo)
    val windowSize = rememberAppWindowSize()
    val isLandscape = windowSize.isLandscape
    val undoInsets = rememberPlayerChromeInsets(
        orientation = resolvePlayerChromeOrientation(isLandscape),
    )
    val undoBottomInsetPx = with(screenDensity) { undoInsets.bottom.roundToPx() }
    LaunchedEffect(item.id) {
        seekUndoOffer = null
    }
    val foldPosture = rememberPlayerFoldPosture()
    val tabletopState = rememberPlayerTabletopControlsState(foldPosture, screenDensity, bottomControlsHeight)
    val tabletopControlsPlacement: (Float) -> TabletopCenterControlsPlacement =
        tabletopState.tabletopControlsPlacement
    val tabletopCenterControlsFit = tabletopState.tabletopCenterControlsFit
    val tabletopCenterControlsCompact = tabletopState.tabletopCenterControlsCompact
    val artworkSizeDp = ScreenLayoutPolicy.audioArtworkSizeDp(windowSize.widthDp, windowSize.heightDp)
    val folderName = state.folderNames[item.folderId]
    val controlsShown = chromeAvailable && (!isVideo || ui.controlsVisible)
    val persistentBottomChrome = isVideo && persistentProgress && chromeAvailable
    val gestureProgressActive = isGestureProgressPhase(gestureUiState.phase)
    val bottomChromePresentation = resolvePlayerBottomChromePresentation(
        isVideo = isVideo,
        chromeAvailable = chromeAvailable,
        persistentBottomChrome = persistentBottomChrome,
        controlsShown = controlsShown,
        gestureProgressActive = gestureProgressActive,
    )
    val bottomChromeExpanded = bottomChromePresentation.expanded
    val undoVisible = chromeAvailable && !modalVisible && !gestureProgressActive
    val gestureBubble = resolveGestureProgressBubble(
        phase = gestureUiState.phase,
        temporarySpeed = gestureUiState.temporarySpeed,
        seekAccumulatedMs = gestureUiState.seekAccumulatedMs,
    )
    val bottomChromeExpansion = animateFloatAsState(
        targetValue = if (bottomChromeExpanded) 1f else 0f,
        animationSpec = Motion.medium,
        label = "player-bottom-chrome-expansion",
    )
    val bottomChromeState = remember(bottomChromeExpansion, bottomChromeExpanded, ui) {
        PlayerBottomChromeState(
            expansion = bottomChromeExpansion,
            expanded = bottomChromeExpanded,
            onSeekBarPositioned = { topYPx -> ui.updateSeekBarTopYPx(topYPx) },
        )
    }
    // 返回手势进度只在绘制阶段读取，不触发整页重组。
    val controlsGestureModifier = Modifier.graphicsLayer { alpha = 1f - backHideControlsProgress().coerceIn(0f, 1f) }
    val terminalOverlayActive = !ui.isControlsLocked && (ui.playbackErrorCategory != null || ui.isEnded)
    val controlsFocusModifier = Modifier.onFocusChanged { focusState -> ui.applyControlsHaveFocus(focusState.hasFocus) }
    PlayerScreenFocusEffects(
        item = item,
        isVideo = isVideo,
        ui = ui,
        targets = focusTargets,
        canRevealControlsByKey = canRevealControlsByKey,
        controlsShown = controlsShown,
        keyboardOrTelevisionInput = keyboardOrTelevisionInput,
        modalVisible = modalVisible,
        terminalOverlayActive = terminalOverlayActive,
        surfaceHost = surfaceHost,
        player = player,
        onShowControlsByKey = onShowControlsByKey,
    )
    val centerControlsVisible = controlsShown &&
        !ui.isDraggingSeek &&
        !modalVisible &&
        ui.verticalMode == VerticalMode.NONE &&
        !ui.longPressHolding
    val seekPreview = rememberSeekFramePreview(
        context = context,
        uri = item.uri,
        positionMs = { ui.displayedPositionMs() },
        active = ui.isDraggingSeek && isVideo,
        durationMs = ui.durationMs.takeIf { it > 0L } ?: item.durationMs,
        enabled = isVideo,
    )
    val labels = rememberPlayerScreenChromeLabels(item)
    val paneTitleText = labels.paneTitleText
    val gestureHintSlot = PlayerGestureHintEffects(
        itemId = item.id,
        isVideo = isVideo,
        keyboardOrTelevisionInput = keyboardOrTelevisionInput,
        ui = ui,
        isInPip = isInPip,
        gestureHorizontalSeekEnabled = gestureHorizontalSeekEnabled,
        gestureDoubleTapSeekEnabled = gestureDoubleTapSeekEnabled,
        gestureLongPressSpeedEnabled = gestureLongPressSpeedEnabled,
    )
    val baseContentIsolated = terminalOverlayActive || ui.isControlsLocked
    val incognitoBadgeVisible = incognitoActive &&
        !isInPip &&
        !ui.isControlsLocked &&
        !ui.isEnded &&
        ui.playbackErrorCategory == null
    val badgePlacement = incognitoBadgePlacement(controlsShown = controlsShown)
    PlayerScreenNoticeEffects(
        captureResult = captureResult,
        queueUndo = queueUndo,
        onShareCapture = onShareCapture,
        onDismissCaptureResult = onDismissCaptureResult,
        onUndoQueueRemove = onUndoQueueRemove,
    )

    val centerControlsContent: @Composable (Color, Color, Boolean) -> Unit = playerCenterControlsContent(
        ui = ui,
        state = state,
        actions = actions,
        player = player,
        rewindStepMs = rewindStepMs,
        forwardStepMs = forwardStepMs,
        focusModifier = controlsFocusModifier,
        primaryButtonModifier = focusTargets.audioPlayPauseFocusTarget.modifier(),
    )
    val bottomControlsContent: @Composable (Modifier, Boolean, (@Composable () -> Unit)?, Boolean) -> Unit =
        playerBottomControlsContent(
            ui = ui,
            actions = actions,
            player = player,
            itemUi = itemUi,
            sleepTimerState = sleepTimerState,
            sleepTimerRemainingTextState = sleepTimerRemainingTextState,
            timerEndOfCurrentLabel = labels.timerEndOfCurrentLabel,
            seekPreview = seekPreview,
            hapticsEnabled = hapticsEnabled,
            abRepeatEnabled = abRepeatEnabled,
            forwardStepMs = forwardStepMs,
            centerPlayFocusTarget = centerPlayFocusTarget,
            speedTriggerFocusTarget = focusTargets.speedTriggerFocusTarget,
            volumeTriggerFocusTarget = focusTargets.volumeTriggerFocusTarget,
            timerTriggerFocusTarget = focusTargets.timerTriggerFocusTarget,
            abTriggerFocusTarget = focusTargets.abTriggerFocusTarget,
            gestureBubble = gestureBubble,
        )
    val videoTransportControls: @Composable () -> Unit = {
        Box(modifier = Modifier.testTag(PLAYER_CHROME_TRANSPORT_TAG)) {
            PlayerCenterControls(
                isPlaying = ui.playWhenReady,
                hasPrevious = state.hasPrevious,
                hasNext = state.hasNext,
                rewindStepMs = rewindStepMs,
                forwardStepMs = forwardStepMs,
                onPrevious = actions.goPrevious,
                onRewind = { actions.seekTo(player.currentPosition - rewindStepMs, -rewindStepMs) },
                onTogglePlayPause = actions.togglePlayPause,
                onForward = { actions.seekTo(player.currentPosition + forwardStepMs, forwardStepMs) },
                onNext = actions.goNext,
                controlBackground = AppTransparent,
                foreground = MediaOverlayTokens.OverlayTextPrimary,
                transparentBackground = true,
                modifier = controlsFocusModifier,
                primaryButtonModifier = focusTargets.videoPlayPauseFocusTarget.modifier(),
                primaryOnly = foldPosture.isTabletop && tabletopCenterControlsCompact,
            )
        }
    }

    val keyEventModifier = rememberPlayerScreenKeyEventModifier(
        canRevealControlsByKey = canRevealControlsByKey,
        keyboardOrTelevisionInput = keyboardOrTelevisionInput,
        isInPip = isInPip,
        modalVisible = modalVisible,
        televisionUi = televisionUi,
        ui = ui,
        state = state,
        actions = actions,
        player = player,
        rewindStepMs = rewindStepMs,
        forwardStepMs = forwardStepMs,
        isLandscape = isLandscape,
        layoutDirection = layoutDirection,
        isVideo = isVideo,
        isRootFocused = { focusTargets.rootHasFocus },
        onShowControlsByKey = onShowControlsByKey,
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .playerRotationTransition(
                enabled = rotationTransitionEnabled,
                onTransitionStarted = { ui.beginRotationTransition() },
                onTransitionFinished = { ui.finishRotationTransition() },
            )
            .background(if (isVideo) MediaOverlayTokens.VideoBackground else appColors.background)
            .semantics {
                paneTitle = paneTitleText
                testTagsAsResourceId = true
            }
            .then(keyEventModifier)
            .focusRequester(rootFocusRequester)
            .onFocusChanged { focusState -> focusTargets.rootHasFocus = focusState.isFocused }
            .focusable(
                interactionSource = remember { MutableInteractionSource() },
                enabled = isPlayerRootFocusable(terminalOverlayActive),
            ),
    ) box@{
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer { alpha = if (hidePlayerChromeForSharedTransition) 0f else 1f }
                .then(
                    if (baseContentIsolated) {
                        Modifier.clearAndSetSemantics { invisibleToUser() }
                    } else {
                        Modifier
                    },
                )
                .then(
                    if (ui.isControlsLocked) {
                        Modifier.pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent(PointerEventPass.Initial).changes.forEach { change ->
                                        change.consume()
                                    }
                                }
                            }
                        }
                    } else {
                        Modifier
                    },
                ),
        ) {
            if (isVideo && !mediaSharedTransitionActive) {
                val videoViewportHeight = if (foldPosture.isTabletop) {
                    foldPosture.topPaneHeight
                } else {
                    this@box.maxHeight
                }
                val rootAspectRatio = if (this@box.maxWidth.value > 0f && videoViewportHeight.value > 0f) {
                    this@box.maxWidth.value / videoViewportHeight.value
                } else {
                    null
                }
                VideoSurfaceLayer(
                    player = player,
                    shouldKeepScreenOn = shouldKeepScreenOn,
                    resizeMode = PlayerResizeModes[ui.resizeIndex].first,
                    subtitleStyle = subtitleStyle,
                    viewAspectRatio = rootAspectRatio,
                    viewHeight = videoViewportHeight,
                    subtitleSafeArea = subtitleSafeArea,
                    controlsVisible = controlsShown,
                    sheetVisible = modalVisible,
                    videoAspectRatio = videoAspectRatio,
                    surfaceHost = surfaceHost,
                    onPlayerViewAvailable = onPlayerViewAvailable,
                    topPaneHeight = if (foldPosture.isTabletop) foldPosture.topPaneHeight else null,
                )
            }

            PlayerGestureHost(
                player = player,
                ui = ui,
                itemUi = itemUi,
                actions = actions,
                settingsRepository = settingsRepository,
                haptic = haptic,
                rewindStepMs = rewindStepMs,
                forwardStepMs = forwardStepMs,
                isVideo = isVideo,
                enabled = !ui.touchExplorationEnabled &&
                    !isInPip &&
                    !ui.isEnded &&
                    !ui.isControlsLocked &&
                    ui.playbackErrorCategory == null,
                gestureHorizontalSeekEnabled = gestureHorizontalSeekEnabled,
                gestureDoubleTapSeekEnabled = gestureDoubleTapSeekEnabled,
                gestureLongPressSpeedEnabled = gestureLongPressSpeedEnabled,
                hapticsEnabled = hapticsEnabled,
                longPressSpeed = longPressSpeed,
                modifier = Modifier.matchParentSize(),
                gestureStepSeekEnabled = gestureStepSeekEnabled,
                onGestureState = { nextState ->
                    ui.applyGestureInProgress(isGestureInProgress(nextState))
                    val announcementSeconds = resolveSeekEndAnnouncementSeconds(
                        previousPhase = gestureUiState.phase,
                        nextPhase = nextState.phase,
                        previousAccumulatedMs = gestureUiState.seekAccumulatedMs,
                    )
                    if (announcementSeconds != null) {
                        seekEndAnnouncement = resources.getString(
                            if (announcementSeconds < 0) {
                                R.string.player_rewind_seconds
                            } else {
                                R.string.player_forward_seconds
                            },
                            abs(announcementSeconds),
                        )
                        seekEndAnnouncementRevision++
                    }
                    gestureUiState = nextState
                },
                onGuideVisibility = { visible, firstTime ->
                    speedGuideVisible = visible
                    speedGuideFirstTime = firstTime
                },
                onSeekUndoOffer = { previousPositionMs ->
                    seekUndoRevision += 1
                    seekUndoOffer = PlayerSeekUndoOffer(previousPositionMs, seekUndoRevision)
                },
                onLockedSpeedReleaseReady = { release ->
                    lockedSpeedRelease = release
                    actions.bindLockedSpeedRelease(release)
                },
            )

            if (!isVideo) {
                PlayerAudioLayer(
                    item = item,
                    folderName = folderName,
                    ui = ui,
                    actions = actions,
                    artworkSizeDp = artworkSizeDp,
                    isLandscape = isLandscape,
                    controlsShown = controlsShown,
                    tabletopControlsPlacement = tabletopControlsPlacement,
                    terminalOverlayActive = terminalOverlayActive,
                    lyricsLines = lyricsLines,
                    centerControls = { primaryOnly ->
                        centerControlsContent(appColors.surfaceElevated, appColors.textPrimary, primaryOnly)
                    },
                    bottomControls = { bottomControlsContent(controlsFocusModifier, false, null, false) },
                    bottomControlsHeight = bottomControlsHeight,
                )
            }

            VideoControlsRevealLayer(
                isVideo = isVideo,
                canRevealControlsByKey = canRevealControlsByKey,
                ui = ui,
                showControlsLabel = labels.showControlsLabel,
                onShowControlsByKey = onShowControlsByKey,
            )

            BufferingOverlayHost(
                ui = ui,
                isVideo = isVideo,
                isInPip = isInPip,
                tabletopTopPaneHeight = if (foldPosture.isTabletop) foldPosture.topPaneHeight else null,
            )

            PlayerTopBarHost(
                item = item,
                downFocusRequester = if (controlsShown) centerPlayFocusTarget.requester else null,
                isVideo = isVideo,
                controlsVisible = controlsShown,
                hasPlaybackError = ui.playbackErrorCategory != null,
                incognitoActive = incognitoActive,
                isInPip = isInPip,
                isEnded = ui.isEnded,
                actions = actions,
                onSettingsClick = {
                    ui.recordSheetTriggerFocus(PlayerSheet.SETTINGS, focusTargets.settingsTriggerFocusTarget)
                    actions.openSettingsSheet()
                },
                settingsTriggerModifier = focusTargets.settingsTriggerFocusTarget.modifier().then(
                    if (tagDialogReturnFocusRequester != null) {
                        Modifier.focusRequester(tagDialogReturnFocusRequester)
                    } else {
                        Modifier
                    },
                ),
                isLocked = ui.isControlsLocked,
                isLandscape = isLandscape,
                modifier = controlsFocusModifier.then(controlsGestureModifier),
                gestureHint = gestureHintSlot,
                incognitoBadgeVisible = incognitoBadgeVisible,
                badgePlacement = badgePlacement,
                folderName = folderName,
            )

            if (isVideo) {
                // B1 传输组：横屏独立居中于画面层；竖屏并入 C 底部层最上方靠边（见 PlayerBottomControlsLive）。
                if (isLandscape || foldPosture.isTabletop) {
                    PlayerVideoCenterControlsLayer(
                        visible = centerControlsVisible && tabletopCenterControlsFit,
                        isLandscape = isLandscape,
                        foldPosture = foldPosture,
                        screenDensity = screenDensity,
                        bottomControlsHeight = bottomControlsHeight,
                        tabletopControlsPlacement = tabletopControlsPlacement,
                        controlsGestureModifier = controlsGestureModifier,
                    ) {
                        videoTransportControls()
                    }
                }

                CompositionLocalProvider(LocalPlayerBottomChromeState provides bottomChromeState) {
                    PlayerVideoBottomControlsLayer(
                        visible = bottomChromePresentation.visible,
                        controlsGestureModifier = controlsGestureModifier,
                        foldPosture = foldPosture,
                        screenDensity = screenDensity,
                        subtitleSafeArea = subtitleSafeArea,
                        bottomControlsHeight = bottomControlsHeight,
                        tabletopControlsPlacement = tabletopControlsPlacement,
                        onTabletopPlacement = tabletopState.onTabletopPlacement,
                        portraitTransport = if (!isLandscape) videoTransportControls else null,
                        transportVisible = centerControlsVisible,
                    ) { transport, transportVisible ->
                        bottomControlsContent(controlsFocusModifier, true, transport, transportVisible)
                    }
                }
            }

            if (isVideo && !isInPip) {
                SubtitleCueSemanticsHost(player = player)
            }

            PlayerHudOverlay(
                ui = ui,
                isInPip = isInPip,
                suppressed = modalVisible,
            )

            PlayerGestureFeedbackLayer(
                state = PlayerGestureFeedbackState(
                    guideVisible = speedGuideVisible,
                    guideFirstTime = speedGuideFirstTime,
                    lockInProgress = shouldShowLockContinueHint(
                        phase = gestureUiState.phase,
                        lockCompleted = gestureUiState.lockCompleted,
                        lockProgress = gestureUiState.lockProgress,
                    ),
                ),
                tvOverscanVertical = tvOverscanVertical,
                lockRing = {
                    PlayerGestureLockRingHost(
                        gestureState = gestureUiState,
                    )
                },
            )

            PlayerRecordingIndicatorHost(
                isRecording = isRecording,
                onStopRecording = onStopRecording,
                isInPip = isInPip,
                terminalOverlayActive = terminalOverlayActive,
            )

            SheetFeedbackOverlay(
                ui = ui,
                sheetVisible = anySheetVisible,
                isInPip = isInPip,
            )
        }

        PlayerEndedOverlayHost(
            isInPip = isInPip,
            ui = ui,
            item = item,
            state = state,
            actions = actions,
        )

        PlayerErrorOverlayHost(
            ui = ui,
            item = item,
            state = state,
            isInPip = isInPip,
            actions = actions,
            onReenterExternalUrl = onReenterExternalUrl,
            isInternalMedia = errorState.isInternalMedia,
            onRemoveCurrentMedia = onRemoveCurrentMedia,
            onClearMediaRemovalFailure = onClearMediaRemovalFailure,
            showRemoveCurrentMediaDialog = errorState.showRemoveCurrentMediaDialog,
            onShowRemoveCurrentMediaDialog = errorState.onShowRemoveCurrentMediaDialogChange,
            removingCurrentMedia = errorState.removingCurrentMedia,
            removeCurrentMediaFailed = errorState.removeCurrentMediaFailed,
            removeActionFocusRequester = focusTargets.removeMediaDialogReturnFocus,
            reenterUrlActionFocusRequester = reenterExternalUrlFocusRequester,
        )

        PlayerLockOverlayHost(
            ui = ui,
            actions = actions,
        )

        PlayerLockedSpeedPill(
            speed = gestureUiState.lockedSpeed,
            onRelease = { lockedSpeedRelease?.invoke() },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(appTopSafeInsets())
                .padding(
                    top = AppPlayerLayout.recordingIndicatorTop + tvOverscanVertical,
                    end = AppSpacing.screenHorizontal + tvOverscanHorizontal,
                ),
        )

        PlayerSeekUndoHost(
            offer = seekUndoOffer,
            visible = undoVisible,
            placement = PlayerSeekUndoPlacement(
                bottomChromeExpanded = if (isVideo) {
                    bottomChromePresentation.visible && bottomChromePresentation.expanded
                } else {
                    chromeAvailable
                },
                bottomChromeHeightProvider = {
                    if (isVideo) {
                        bottomControlsHeight.heightPx
                    } else {
                        bottomControlsHeight.heightPx + undoBottomInsetPx
                    }
                },
                bottomInset = undoInsets.bottom,
                horizontalPadding = undoInsets.horizontal,
            ),
            onUndo = actions.undoGestureSeek,
            onExpired = { seekUndoOffer = null },
        )

        LiveAnnouncementNode(
            message = liveAnnouncement,
            revision = liveAnnouncementRevision,
        )

        LiveAnnouncementNode(
            message = seekEndAnnouncement,
            revision = seekEndAnnouncementRevision,
        )
    }
}

/**
 * 手势顶部反馈层：仅消费 appTopSafeInsets 的顶部 side 并叠加固定顶部偏移，避免横屏不对称左右开孔/导航栏
 * 把提示行与锁定圆环推离屏幕水平中心；内部直接委托顶部固定锚点栈，不改变栈内槽位布局。
 */
@Composable
internal fun BoxScope.PlayerGestureFeedbackLayer(
    state: PlayerGestureFeedbackState,
    tvOverscanVertical: Dp,
    lockRing: @Composable () -> Unit,
) {
    PlayerGestureFeedbackStack(
        state = state,
        modifier = Modifier
            .align(Alignment.TopCenter)
            .windowInsetsPadding(appTopSafeInsets().only(WindowInsetsSides.Top))
            .padding(top = AppPlayerLayout.recordingIndicatorTop + tvOverscanVertical),
        lockRing = lockRing,
    )
}
