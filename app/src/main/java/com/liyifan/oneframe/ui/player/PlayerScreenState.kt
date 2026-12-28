/*
[INPUT]: 依赖 Compose runtime（Composable、remember、rememberSaveable、mutableStateOf、mutableFloatStateOf、mutableIntStateOf、mutableLongStateOf、getValue/setValue、saveable.listSaver）；依赖 Material3（ExperimentalMaterial3Api、SheetState、rememberModalBottomSheetState）；依赖 data.MediaItemEntity、domain（AbRepeatPolicy、AbRepeatState、AppSettings、AudioEqualizerPolicy、EqualizerPreset、PlaybackErrorCategory、VolumeGainPolicy）与 playback.PlaybackEngine；依赖同包 PlayerHud
[OUTPUT]: 导出 VerticalMode 枚举、PlayerSheet 枚举、PlayerBottomChromeState、LocalPlayerBottomChromeState、AlwaysExpandedChromeExpansion、PlayerScreenState、PlayerItemState、PlayerSheetStates 状态类、PlayerScreenState.displayedPositionMs 扩展、PlayerSheetStates.anySheetVisible 扩展、savePlayerScreenState/restorePlayerScreenState 保存恢复纯函数与一次初始化工厂 rememberInitialPlayerScreenState、rememberPlayerItemState(itemId, itemUri, initialSpeed)、rememberPlayerSheetStates
[POS]: ui/player 的播放页状态容器。全部状态字段私有 setter，仅经意图方法变更：播放快照、条目准备、控制层显隐、弹层单源 activeSheet（六个弹层：音量/定时/音轨/队列/播放设置/倍速专属面板）与先关旧再开的 pendingSheet、弹层触发焦点（FocusRequestTarget）记录与消费、HUD、手势与 gestureInProgress 手势进行中标记（驱动系统栏在手势期间保持隐藏，切集与锁定时复位）、锁定（默认收起为角落闭锁图标，展开态显示解锁小控件并递增重绘代际）与进度条顶边根坐标 seekBarTopYPx（供单击收起判定）、旋转过渡进行中标志（beginRotationTransition/finishRotationTransition 供根容器与系统栏效果协调）与错误意图方法；PlayerBottomChromeState/LocalPlayerBottomChromeState/AlwaysExpandedChromeExpansion 为底部控制层提供常驻细条 ↔ 完整控件展开分数与目标展开态；条目级 PlayerItemState 以 playerMediaAssociationKey(itemId, itemUri) 为 rememberSaveable 键在切集或网络直链换 URI 时重建；错误态（类别、截断详情与关联 playRequestId）、定时播完停止标志 endedBySleepTimer、打开中的 activeSheet 与旋转过渡进行中标志随 listSaver 保存并在旋转/返回时恢复（避免定时停止结束页恢复可播放下一个、弹层预览旋转丢失），保存与恢复经 savePlayerScreenState/restorePlayerScreenState 供单测直接覆盖；rememberInitialPlayerScreenState 明确只在首次创建读取 item/settings/engine 初值，配置重建经 listSaver 保留比例模式、锁定、控制层、音量、亮度、均衡器、错误、定时停止、activeSheet 与旋转过渡 UI 状态；条目级 PlayerItemState 按 itemId+itemUri 媒体键重建并经方法更新倍速、轨道覆盖与 A-B 循环；画面比例经 advanceResizeIndex 循环或 selectResizeIndex 直接选择下标（越界保持现值）；睡眠定时状态由 PlayerViewModel 持有的 PlayerSleepTimerCoordinator 承担。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.AbRepeatPolicy
import com.liyifan.oneframe.domain.AbRepeatState
import com.liyifan.oneframe.domain.AppSettings
import com.liyifan.oneframe.domain.AudioEqualizerPolicy
import com.liyifan.oneframe.domain.EqualizerPreset
import com.liyifan.oneframe.domain.PlaybackErrorCategory
import com.liyifan.oneframe.domain.VolumeGainPolicy
import com.liyifan.oneframe.playback.PlaybackEngine

internal enum class VerticalMode { NONE, BRIGHTNESS, VOLUME }

internal enum class PlayerSheet { VOLUME, TIMER, TRACKS, QUEUE, SETTINGS, SPEED }

/** 底部控制层展开状态：expansion 为 0（常驻细条）..1（完整控件）的动画分数，expanded 为目标展开态。 */
internal class PlayerBottomChromeState(
    val expansion: State<Float>,
    val expanded: Boolean,
    val onSeekBarPositioned: (Float) -> Unit = {},
)

/** 由播放页布局为底部控制层提供展开状态；未提供时按完整展开渲染。 */
internal val LocalPlayerBottomChromeState = compositionLocalOf<PlayerBottomChromeState?> { null }

/** 直接调用底栏（预览、截图与音频页）时使用的常量展开状态。 */
internal val AlwaysExpandedChromeExpansion: State<Float> = mutableFloatStateOf(1f)

@Stable
internal class PlayerScreenState(
    initialDurationMs: Long,
    initialVolumeLevel: Float,
    equalizerSupportedInitially: Boolean,
    equalizerEnabledInitially: Boolean,
    equalizerPresetInitially: EqualizerPreset,
    equalizerValuesInitially: List<Int> = AudioEqualizerPolicy.resetCustom(),
) {
    var isPlaying by mutableStateOf(false)
        private set
    var playWhenReady by mutableStateOf(false)
        private set
    var isBuffering by mutableStateOf(false)
        private set
    var currentPositionMs by mutableLongStateOf(0L)
        private set
    var bufferedPositionMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(initialDurationMs)
        private set
    var isEnded by mutableStateOf(false)
        private set
    var endedBySleepTimer by mutableStateOf(false)
        private set
    var playbackErrorCategory by mutableStateOf<PlaybackErrorCategory?>(null)
        private set
    var playbackErrorDetail by mutableStateOf<String?>(null)
        private set
    var errorPlayRequestId by mutableIntStateOf(-1)
        private set
    var controlsVisible by mutableStateOf(true)
        private set
    var controlsHaveFocus by mutableStateOf(false)
        private set
    var interactionTick by mutableIntStateOf(0)
        private set
    var longPressHolding by mutableStateOf(false)
        private set
    var gestureInProgress by mutableStateOf(false)
        private set
    var activeSheet by mutableStateOf<PlayerSheet?>(null)
        private set
    var pendingSheet by mutableStateOf<PlayerSheet?>(null)
        private set
    val volumeSheetVisible: Boolean get() = activeSheet == PlayerSheet.VOLUME
    val timerSheetVisible: Boolean get() = activeSheet == PlayerSheet.TIMER
    val tracksSheetVisible: Boolean get() = activeSheet == PlayerSheet.TRACKS
    val queueSheetVisible: Boolean get() = activeSheet == PlayerSheet.QUEUE
    val settingsSheetVisible: Boolean get() = activeSheet == PlayerSheet.SETTINGS
    val speedSheetVisible: Boolean get() = activeSheet == PlayerSheet.SPEED
    var volumeLevel by mutableFloatStateOf(initialVolumeLevel)
        private set
    var equalizerSupported by mutableStateOf(equalizerSupportedInitially)
        private set
    var equalizerEnabled by mutableStateOf(equalizerEnabledInitially)
        private set
    var equalizerPreset by mutableStateOf(equalizerPresetInitially)
        private set
    var equalizerValues by mutableStateOf(equalizerValuesInitially)
        private set
    var isDraggingSeek by mutableStateOf(false)
        private set
    var backgroundPreparedItemId by mutableStateOf<Long?>(null)
        private set
    var backgroundPreparedPlayRequestId by mutableIntStateOf(-1)
        private set
    var backgroundPreparedEnded by mutableStateOf(false)
        private set
    var dragSeekPositionMs by mutableLongStateOf(0L)
        private set
    var resizeIndex by mutableIntStateOf(0)
        private set
    var hud by mutableStateOf<PlayerHud?>(null)
        private set
    var hudVisible by mutableStateOf(false)
        private set
    var hudRevision by mutableIntStateOf(0)
        private set
    var brightnessValue by mutableFloatStateOf(0.5f)
        private set
    var horizontalDragStartPositionMs by mutableLongStateOf(0L)
        private set
    var verticalMode by mutableStateOf(VerticalMode.NONE)
        private set
    var verticalStartBrightness by mutableFloatStateOf(0.5f)
        private set
    var verticalStartVolumeLevel by mutableFloatStateOf(VolumeGainPolicy.DEFAULT_LEVEL)
        private set
    var pipWasActive by mutableStateOf(false)
        private set
    var touchExplorationEnabled by mutableStateOf(false)
        private set
    var isCapturing by mutableStateOf(false)
        private set
    var isControlsLocked by mutableStateOf(false)
        private set
    var lockOverlayVisible by mutableStateOf(false)
        private set
    var seekBarTopYPx by mutableFloatStateOf(0f)
        private set
    var lockOverlayRevision by mutableIntStateOf(0)
        private set
    var rotationTransitionInProgress by mutableStateOf(false)
        private set

    fun applyPlaybackSnapshot(
        isPlaying: Boolean,
        playWhenReady: Boolean,
        isBuffering: Boolean,
        durationMs: Long,
        bufferedPositionMs: Long,
        currentPositionMs: Long,
    ) {
        this.isPlaying = isPlaying
        this.playWhenReady = playWhenReady
        this.isBuffering = isBuffering
        if (durationMs > 0L) this.durationMs = durationMs
        this.bufferedPositionMs = bufferedPositionMs
        if (!isDraggingSeek) this.currentPositionMs = currentPositionMs
    }

    fun resetPlaybackForItemChange() {
        isEnded = false
        endedBySleepTimer = false
        longPressHolding = false
        gestureInProgress = false
        setPlaybackError(null, null, showControls = false)
        clearHud()
        isDraggingSeek = false
        verticalMode = VerticalMode.NONE
    }

    fun applyPreparedPlayerState(
        currentPositionMs: Long,
        bufferedPositionMs: Long,
        durationMs: Long,
        ended: Boolean,
    ) {
        this.durationMs = durationMs
        this.bufferedPositionMs = bufferedPositionMs
        this.currentPositionMs = if (ended) durationMs else currentPositionMs
        if (ended) {
            this.isEnded = true
            this.bufferedPositionMs = durationMs
        } else {
            this.currentPositionMs = currentPositionMs
        }
    }

    fun applyStartingPosition(positionMs: Long, durationMs: Long) {
        currentPositionMs = positionMs
        bufferedPositionMs = positionMs
        this.durationMs = durationMs
    }

    fun enterPreparedEndedState(durationMs: Long) {
        isEnded = true
        isDraggingSeek = false
        verticalMode = VerticalMode.NONE
        clearHud()
        applyPreparedPlayerState(
            currentPositionMs = durationMs,
            bufferedPositionMs = durationMs,
            durationMs = durationMs,
            ended = true,
        )
        controlsVisible = !isControlsLocked
        noteInteraction()
    }

    fun applyEnded(ended: Boolean) {
        isEnded = ended
    }

    fun applyEndedBySleepTimer(value: Boolean) {
        endedBySleepTimer = value
    }

    fun setCurrentPosition(positionMs: Long) {
        currentPositionMs = positionMs
    }

    fun setDurationIfKnown(durationMs: Long) {
        if (durationMs > 0L) this.durationMs = durationMs
    }

    fun pauseOptimistic() {
        isPlaying = false
        playWhenReady = false
    }

    fun playOptimistic() {
        playWhenReady = true
        isPlaying = true
    }

    fun applyPlayWhenReady(value: Boolean) {
        playWhenReady = value
    }

    fun setPlaybackError(
        category: PlaybackErrorCategory?,
        detail: String?,
        showControls: Boolean = true,
        playRequestId: Int = -1,
    ) {
        playbackErrorCategory = category
        playbackErrorDetail = detail
        errorPlayRequestId = if (category != null) playRequestId else -1
        if (category != null && showControls) controlsVisible = true
    }

    fun clearPlaybackErrorState() {
        playbackErrorCategory = null
        playbackErrorDetail = null
        errorPlayRequestId = -1
    }

    fun openSheet(sheet: PlayerSheet) {
        pendingSheet = null
        activeSheet = sheet
    }

    fun closeSheet(sheet: PlayerSheet) {
        if (activeSheet == sheet) activeSheet = null
    }

    /**
     * 从当前弹层切到另一弹层：先关闭旧弹层并登记待打开目标，
     * 由布局等待旧弹层完全退场后再打开，避免两个 ModalBottomSheet 同时存在。
     */
    fun switchSheetAfterCurrentCloses(sheet: PlayerSheet) {
        if (activeSheet == null) {
            pendingSheet = null
            activeSheet = sheet
        } else if (activeSheet != sheet) {
            pendingSheet = sheet
            activeSheet = null
            clearSheetTriggerFocus()
        }
    }

    fun consumePendingSheet(): PlayerSheet? {
        val next = pendingSheet
        pendingSheet = null
        return next
    }

    fun restoreActiveSheet(sheetName: String?) {
        pendingSheet = null
        activeSheet = PlayerSheet.entries.firstOrNull { it.name == sheetName }
        clearSheetTriggerFocus()
    }

    fun closeAllSheets() {
        pendingSheet = null
        activeSheet = null
        clearSheetTriggerFocus()
    }

    fun showControls() {
        controlsVisible = true
    }

    fun hideControls() {
        controlsVisible = false
    }

    fun applyControlsVisible(visible: Boolean) {
        controlsVisible = visible
    }

    fun toggleControlsVisibility() {
        controlsVisible = !controlsVisible
    }

    fun applyControlsHaveFocus(hasFocus: Boolean) {
        controlsHaveFocus = hasFocus
    }

    private var sheetTriggerFocusTarget: FocusRequestTarget? = null
    private var sheetTriggerOwner: PlayerSheet? = null

    /** 记录打开指定弹层的触发焦点节点与对应弹层类型，仅同类型弹层关闭时归还焦点。 */
    fun recordSheetTriggerFocus(sheet: PlayerSheet, target: FocusRequestTarget?) {
        sheetTriggerOwner = sheet
        sheetTriggerFocusTarget = target
    }

    /**
     * 取出并清除待归还的弹层触发焦点节点；传入 closedSheet 时仅当记录所有者与关闭弹层一致才返回，
     * 无论是否匹配都会消费清除，避免切集或触屏关闭后残留触发者。
     */
    fun consumeSheetTriggerFocus(closedSheet: PlayerSheet? = null): FocusRequestTarget? {
        val owner = sheetTriggerOwner
        val target = sheetTriggerFocusTarget
        sheetTriggerOwner = null
        sheetTriggerFocusTarget = null
        if (closedSheet != null && owner != closedSheet) return null
        return target
    }

    /** 丢弃尚未消费的弹层触发焦点记录（切集、关闭全部弹层与条目变化时调用）。 */
    fun clearSheetTriggerFocus() {
        sheetTriggerOwner = null
        sheetTriggerFocusTarget = null
    }

    fun noteInteraction() {
        interactionTick++
    }

    fun applyLongPressHolding(holding: Boolean) {
        longPressHolding = holding
    }

    /** 手势进行中标记：仅在实际手势相位或指针按下期间为真，驱动系统栏在手势期间保持隐藏。 */
    fun applyGestureInProgress(inProgress: Boolean) {
        if (gestureInProgress == inProgress) return
        gestureInProgress = inProgress
    }

    fun showHud(newHud: PlayerHud) {
        hud = newHud
        hudVisible = true
        hudRevision++
    }

    fun hideHud() {
        hudVisible = false
    }

    fun clearHud() {
        hud = null
        hudVisible = false
        hudRevision++
    }

    fun applyVolumeLevel(level: Float) {
        volumeLevel = level
    }

    fun applyEqualizerSupported(supported: Boolean) {
        equalizerSupported = supported
    }

    fun applyEqualizerEnabled(enabled: Boolean) {
        equalizerEnabled = enabled
    }

    fun applyEqualizerPreset(preset: EqualizerPreset) {
        equalizerPreset = preset
    }

    fun applyEqualizerValues(values: List<Int>) {
        equalizerValues = values
    }

    fun beginScrubSeek(positionMs: Long) {
        isDraggingSeek = true
        dragSeekPositionMs = positionMs
    }

    fun beginHorizontalSeek(startPositionMs: Long) {
        horizontalDragStartPositionMs = startPositionMs
        isDraggingSeek = true
        dragSeekPositionMs = startPositionMs
    }

    fun updateDragSeekPosition(positionMs: Long) {
        dragSeekPositionMs = positionMs
    }

    fun endHorizontalSeek(targetPositionMs: Long?) {
        if (targetPositionMs != null) currentPositionMs = targetPositionMs
        isDraggingSeek = false
    }

    fun stopSeekDrag() {
        isDraggingSeek = false
    }

    fun cancelSeekDrag() {
        isDraggingSeek = false
        dragSeekPositionMs = currentPositionMs
    }

    fun beginBrightnessAdjust() {
        verticalMode = VerticalMode.BRIGHTNESS
        verticalStartBrightness = brightnessValue
    }

    fun beginVolumeAdjust() {
        verticalMode = VerticalMode.VOLUME
        verticalStartVolumeLevel = volumeLevel
    }

    fun applyBrightnessValue(value: Float) {
        brightnessValue = value
    }

    fun finishVerticalAdjust(): VerticalMode {
        val mode = verticalMode
        verticalMode = VerticalMode.NONE
        return mode
    }

    fun applyPipWasActive(active: Boolean) {
        pipWasActive = active
    }

    fun applyTouchExplorationEnabled(enabled: Boolean) {
        touchExplorationEnabled = enabled
    }

    fun applyCapturing(capturing: Boolean) {
        isCapturing = capturing
    }

    fun lockControls() {
        isControlsLocked = true
        gestureInProgress = false
        lockOverlayVisible = false
        lockOverlayRevision++
    }

    fun beginRotationTransition() {
        rotationTransitionInProgress = true
    }

    fun finishRotationTransition() {
        rotationTransitionInProgress = false
    }

    internal fun restoreRotationTransitionInProgress(inProgress: Boolean) {
        rotationTransitionInProgress = inProgress
    }

    fun unlockControls() {
        isControlsLocked = false
        lockOverlayVisible = false
    }

    fun showLockOverlay() {
        lockOverlayVisible = true
        lockOverlayRevision++
    }

    fun hideLockOverlay() {
        lockOverlayVisible = false
    }

    fun updateSeekBarTopYPx(topYPx: Float) {
        seekBarTopYPx = topYPx
    }

    fun markBackgroundPrepared(itemId: Long, playRequestId: Int) {
        backgroundPreparedItemId = itemId
        backgroundPreparedPlayRequestId = playRequestId
        backgroundPreparedEnded = false
    }

    fun markBackgroundPreparedEnded() {
        if (backgroundPreparedItemId != null) {
            backgroundPreparedEnded = true
        }
    }

    fun clearBackgroundPrepared() {
        backgroundPreparedItemId = null
        backgroundPreparedPlayRequestId = -1
        backgroundPreparedEnded = false
    }

    fun advanceResizeIndex(modeCount: Int): Int {
        if (modeCount <= 0) return resizeIndex
        resizeIndex = (resizeIndex + 1) % modeCount
        return resizeIndex
    }

    /** 直接选择画面比例模式下标；越界时保持当前模式并返回现有下标。 */
    fun selectResizeIndex(index: Int, modeCount: Int): Int {
        if (modeCount <= 0 || index !in 0 until modeCount) return resizeIndex
        resizeIndex = index
        return resizeIndex
    }

    internal fun restoreTransientUiState(
        resizeIndex: Int,
        controlsLocked: Boolean,
        controlsVisible: Boolean,
        volumeLevel: Float,
        brightnessValue: Float,
        equalizerSupported: Boolean,
        equalizerEnabled: Boolean,
        equalizerPreset: EqualizerPreset,
        equalizerValues: List<Int>,
    ) {
        this.resizeIndex = resizeIndex.coerceAtLeast(0)
        this.isControlsLocked = controlsLocked
        this.controlsVisible = controlsVisible && !controlsLocked
        this.volumeLevel = VolumeGainPolicy.clampLevel(volumeLevel)
        this.brightnessValue = brightnessValue.coerceIn(0f, 1f)
        this.equalizerSupported = equalizerSupported
        this.equalizerEnabled = equalizerEnabled
        this.equalizerPreset = equalizerPreset
        this.equalizerValues = equalizerValues
    }

    internal fun restorePlaybackError(
        categoryName: String?,
        detail: String?,
        playRequestId: Int,
    ) {
        val category = PlaybackErrorCategory.entries.firstOrNull { it.name == categoryName }
        playbackErrorCategory = category
        playbackErrorDetail = if (category != null) detail else null
        errorPlayRequestId = if (category != null) playRequestId else -1
    }
}

/** 当前展示位置：拖动进度时取拖动位置，否则取播放快照位置。由进度叶子组件在自身重组域内读取。 */
internal fun PlayerScreenState.displayedPositionMs(): Long = if (isDraggingSeek) dragSeekPositionMs else currentPositionMs

@Stable
internal class PlayerItemState(initialSpeed: Float) {
    var speed by mutableFloatStateOf(initialSpeed)
        private set
    var manualTrackOverride by mutableStateOf(false)
        private set
    var abRepeatState by mutableStateOf(AbRepeatPolicy.start())
        private set
    var lastAbLoopSeekAtMs by mutableLongStateOf(0L)
        private set
    var abLoopHintShown by mutableStateOf(false)
        private set

    fun applySpeed(value: Float) {
        speed = value
    }

    fun applyManualTrackOverride(value: Boolean) {
        manualTrackOverride = value
    }

    fun updateAbRepeatState(state: AbRepeatState) {
        abRepeatState = state
        resetAbLoopTracking()
    }

    fun resetAbLoopTracking() {
        lastAbLoopSeekAtMs = 0L
        abLoopHintShown = false
    }

    fun recordAbLoopSeek(nowMs: Long) {
        lastAbLoopSeekAtMs = nowMs
    }

    fun markAbLoopHintShown() {
        abLoopHintShown = true
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Stable
internal class PlayerSheetStates(
    val volume: SheetState,
    val timer: SheetState,
    val tracks: SheetState,
    val queue: SheetState,
    val settings: SheetState,
    val speed: SheetState,
)

/** 将播放页 UI 状态编码为 listSaver 列表；末尾包含定时播完停止标志、打开中的 activeSheet 与旋转过渡进行中标志。 */
internal fun savePlayerScreenState(state: PlayerScreenState): List<Any> = listOf(
    state.resizeIndex,
    state.isControlsLocked,
    state.controlsVisible,
    state.volumeLevel,
    state.brightnessValue,
    state.equalizerSupported,
    state.equalizerEnabled,
    state.equalizerPreset.name,
    state.equalizerValues.joinToString(","),
    state.playbackErrorCategory?.name ?: "",
    state.playbackErrorDetail ?: "",
    state.errorPlayRequestId,
    state.endedBySleepTimer,
    state.activeSheet?.name ?: "",
    state.rotationTransitionInProgress,
)

private const val SAVED_ROTATION_TRANSITION_SLOT = 14

/** 从 listSaver 列表恢复播放页 UI 状态；缺失字段回退默认值，定时播完停止标志与 activeSheet 一并恢复。 */
@OptIn(ExperimentalMaterial3Api::class)
internal fun restorePlayerScreenState(
    state: PlayerScreenState,
    values: List<Any>,
    settings: AppSettings,
) {
    val presetName = values.getOrNull(7) as? String
    state.restoreTransientUiState(
        resizeIndex = values.getOrNull(0) as? Int ?: 0,
        controlsLocked = values.getOrNull(1) as? Boolean ?: false,
        controlsVisible = values.getOrNull(2) as? Boolean ?: true,
        volumeLevel = values.getOrNull(3) as? Float ?: settings.appVolumeLevel,
        brightnessValue = values.getOrNull(4) as? Float ?: 0.5f,
        equalizerSupported = values.getOrNull(5) as? Boolean ?: false,
        equalizerEnabled = values.getOrNull(6) as? Boolean ?: false,
        equalizerPreset = EqualizerPreset.entries.firstOrNull { it.name == presetName }
            ?: EqualizerPreset.FLAT,
        equalizerValues = (values.getOrNull(8) as? String)
            ?.split(',')
            ?.mapNotNull { it.toIntOrNull() }
            ?.takeIf { it.size == AudioEqualizerPolicy.BAND_COUNT }
            ?: AudioEqualizerPolicy.resetCustom(),
    )
    state.restorePlaybackError(
        categoryName = values.getOrNull(9) as? String,
        detail = values.getOrNull(10) as? String,
        playRequestId = values.getOrNull(11) as? Int ?: -1,
    )
    state.applyEndedBySleepTimer(values.getOrNull(12) as? Boolean ?: false)
    state.restoreActiveSheet(values.getOrNull(13) as? String)
    state.restoreRotationTransitionInProgress(
        values.getOrNull(SAVED_ROTATION_TRANSITION_SLOT) as? Boolean ?: false,
    )
}

/**
 * 创建播放页状态容器的可组合工厂。参数只在首次创建时读取，之后不随 item/settings/engine 重建；
 * 配置重建经 saver 恢复；切集与设置变化由 PlayerScreen 的意图方法显式同步。
 */
@Composable
internal fun rememberInitialPlayerScreenState(
    item: MediaItemEntity,
    settings: AppSettings,
    engine: PlaybackEngine,
): PlayerScreenState {
    val equalizerPreset = settings.equalizerPreset
    val equalizerValues = if (equalizerPreset == EqualizerPreset.CUSTOM) {
        AudioEqualizerPolicy.normalizeBandValues(settings.equalizerBandValues)
    } else {
        AudioEqualizerPolicy.valuesFor(equalizerPreset).map { it.toInt() }
    }
    val createInitial: () -> PlayerScreenState = {
        PlayerScreenState(
            initialDurationMs = item.durationMs,
            initialVolumeLevel = settings.appVolumeLevel,
            equalizerSupportedInitially = engine.isEqualizerAvailable(),
            equalizerEnabledInitially = settings.equalizerEnabled,
            equalizerPresetInitially = equalizerPreset,
            equalizerValuesInitially = equalizerValues,
        )
    }
    val saver = remember {
        listSaver<PlayerScreenState, Any>(
            save = { state -> savePlayerScreenState(state) },
            restore = { values ->
                createInitial().apply {
                    restorePlayerScreenState(
                        state = this,
                        values = values,
                        settings = settings,
                    )
                }
            },
        )
    }
    return rememberSaveable(saver = saver) { createInitial() }
}

@Composable
internal fun rememberPlayerItemState(
    itemId: Long,
    itemUri: String,
    initialSpeed: Float,
): PlayerItemState {
    val saver = remember {
        listSaver<PlayerItemState, Any>(
            save = { state ->
                listOf(
                    state.speed,
                    state.manualTrackOverride,
                    state.abRepeatState.aMs ?: -1L,
                    state.abRepeatState.bMs ?: -1L,
                    state.lastAbLoopSeekAtMs,
                    state.abLoopHintShown,
                )
            },
            restore = { values ->
                PlayerItemState(initialSpeed = (values[0] as? Float) ?: initialSpeed).apply {
                    applySpeed((values[0] as? Float) ?: initialSpeed)
                    applyManualTrackOverride(values[1] as? Boolean ?: false)
                    val aMs = (values[2] as? Long)?.takeIf { it >= 0L }
                    val bMs = (values[3] as? Long)?.takeIf { it >= 0L }
                    updateAbRepeatState(AbRepeatState(aMs = aMs, bMs = bMs))
                    (values[4] as? Long)?.let { recordAbLoopSeek(it) }
                    if (values[5] as? Boolean == true) markAbLoopHintShown()
                }
            },
        )
    }
    val mediaKey = playerMediaAssociationKey(itemId, itemUri)
    return rememberSaveable(mediaKey, saver = saver) { PlayerItemState(initialSpeed) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun rememberPlayerSheetStates(): PlayerSheetStates {
    val volume = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val timer = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val tracks = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val queue = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val settings = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val speed = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    return remember(volume, timer, tracks, queue, settings, speed) {
        PlayerSheetStates(
            volume = volume,
            timer = timer,
            tracks = tracks,
            queue = queue,
            settings = settings,
            speed = speed,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
internal fun PlayerSheetStates.anySheetVisible(): Boolean = volume.isVisible ||
    timer.isVisible ||
    tracks.isVisible ||
    queue.isVisible ||
    settings.isVisible ||
    speed.isVisible
