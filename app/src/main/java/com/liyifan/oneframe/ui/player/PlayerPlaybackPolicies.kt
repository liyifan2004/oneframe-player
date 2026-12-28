/*
[INPUT]: 不依赖 Android 或 Compose，仅使用 Kotlin 标准库与 Float/Long/Int 运算；依赖 domain（ScreenLayoutPolicy、ScreenWidthClass、IncognitoPolicy、PlaybackResumePolicy）与同包 PlayerLoadError、PlayerMediaSharePolicy
[OUTPUT]: 导出 SubtitleSafeAreaPolicy（visibleVideoRect、bottomPaddingFraction）、TabletopCenterControlsPlacement 与 resolveTabletopCenterControlsPlacement、hiddenControlsSeekDeltaMs、abRepeatEndLoopTargetMs、isEngineAlreadyPreparedForItem、shouldReusePreparedEngine、isCompactDeviceConfiguration、canApplyPlayerOrientation、shouldPrepareQueueSwitchInSession、queueSwitchProgressToPersist、subtitleViewFractionalTextSize、PlayerErrorPrimaryAction 与 playerErrorPrimaryAction、shouldOfferRemoveFromLibrary、formatPlaybackDurationLabel、playerMediaAssociationKey、shouldResetExternalSubtitleForItem 与 shouldRestoreMediaAssociation、MediaAssociationRestoreTracker、isMediaAssociationPickStillCurrent、PlayerPrimaryFocusReason 与 PlayerPrimaryFocusTracker、PlayerLoadErrorPrimaryAction 与 playerLoadErrorPrimaryAction、resolveExternalMediaMissingLoadError、IncognitoBadgePlacement 与 incognitoBadgePlacement、shouldPostQueueUndoNotice、shouldOfferCaptureShare、nextPlayerNoticeId、isAudioOpenDirectoryEnabled、shouldShowRecordingIndicator、isPlayerRootFocusable、isPlayerGestureHintAllowed 与 shouldShowGestureHint、shouldHideHudOnPlaybackEnded、PlayerLeaveReason 与 shouldStopPlaybackWhenLeavingPlayer、shouldReleasePlaybackSessionOnCleared、resolveRestoredPlaybackStartPositionMs、resolveLiveResumeRewindMs、shouldShowPlayerResizeSetting、shouldStackBottomControls、shouldInlineTimeAndTools、shouldStackTimeAndTools、bottomBarUsableWidthDp、seekIconScaleX、shouldStackSpeedScopeChips、playerTrackRestoreKey、isEngineMediaSameAsItem 与 shouldClearPlaybackForNextItem、PlayerCenterControlsLayout 与 resolvePlayerCenterControlsLayout、portraitCenterControlsBottomPaddingDp、PortraitAudioContentBudget 与 resolvePortraitAudioContentBudget、PlayerBackAction 与 resolvePlayerBackAction、resolvePlayerMediaTitle 与 playerUtilityButtonDescription、shouldToggleControlsOnTap
[POS]: ui/player 的播放页纯规则集合。SubtitleSafeAreaPolicy 按实际可见视频矩形（适应屏幕的信箱留边 / 铺满裁剪）与实际控制层高度比例计算字幕底部安全区，tabletop 分区下以 controlsOverlapVideo=false 排除下方分区控制栏对顶区字幕的遮挡；resolveTabletopCenterControlsPlacement 将实测底栏高度纳入折叠屏下区中心控制组夹取并保留净距，下区过矮时仅在下区高度 ≥ 底栏 + 净距 + 紧凑按钮高度时切换 compact 保留紧凑主播放键，否则隐藏中心控制组且不与底栏重叠；hiddenControlsSeekDeltaMs 编码控制层隐藏时方向键快进快退与 RTL 镜像；abRepeatEndLoopTargetMs 判断片尾是否回到 A 点而非自动连播；isEngineAlreadyPreparedForItem 判断配置重建后引擎是否已持有当前媒体（含负值外部 id 与可选 URI 一致校验）；shouldReusePreparedEngine 区分配置重建复用与用户重播请求，后台已准备媒体仅在引擎仍持有同 itemId+URI 且非 IDLE/错误时复用，并拒绝同 id 换链接（URL 变化）误复用；isCompactDeviceConfiguration 以 min(width,height) 判定紧凑手机（isTv 排除电视），避免横屏宽度越过 600dp 阈值；canApplyPlayerOrientation 统一紧凑手机、TV、多窗口与 PiP 的方向生效判定，供全屏按钮显示、会话方向应用与设置页显示共用；shouldPrepareQueueSwitchInSession 判定队列命令是否由 ViewModel 直接准备引擎（不依赖播放页组合）；queueSwitchProgressToPersist 判定切集前进度落盘准入；subtitleViewFractionalTextSize 将字幕倍率换算为 Media3 fraction；playerErrorPrimaryAction 在不可重试错误下把主操作切到打开目录、下一首或返回，shouldOfferRemoveFromLibrary 只对不可重试的内部媒体开放移除；formatPlaybackDurationLabel 用资源分隔符拼接未知时长，避免时间文案粘连；playerMediaAssociationKey 以 itemId+uri 组成真实媒体键，MediaAssociationRestoreTracker 仅在恢复完成后置位以支持取消后重试，isMediaAssociationPickStillCurrent 校验选择发起时快照的 itemId+URI+代际仍为当前媒体，shouldResetExternalSubtitleForItem 与 shouldRestoreMediaAssociation 供字幕/歌词重置与恢复守卫使用；PlayerPrimaryFocusTracker 按初次进入、遮罩关闭、控制层唤出、切集与页面恢复判定是否把焦点请求到主播放键；playerLoadErrorPrimaryAction 为媒体加载失败页选择主操作（缺失媒体直接返回媒体库，本地外部文件缺失返回，网络外部媒体重输链接，其余重试），resolveExternalMediaMissingLoadError 按最近外部媒体 URI 区分本地外部文件与网络直链缺失；incognitoBadgePlacement 决定无痕徽标位于顶栏布局流或顶部独立兜底位；shouldPostQueueUndoNotice 以引用身份让每个队列撤销事件只投递一次全局提示，shouldOfferCaptureShare 仅在存在分享 URI 与分享回调时提供截图分享动作，nextPlayerNoticeId 以单调序号生成唯一提示 id；isAudioOpenDirectoryEnabled、shouldShowRecordingIndicator 与 isPlayerRootFocusable 关闭终态/错误遮罩下的底层焦点入口；isPlayerGestureHintAllowed 与 shouldShowGestureHint 仅在真触屏且至少一项手势开启时首次展示并写入已读偏好；shouldHideHudOnPlaybackEnded 在定时播完停止时保留 HUD；shouldStopPlaybackWhenLeavingPlayer 判定打开所在目录等销毁播放页的离开是否先落盘并停止播放；shouldReleasePlaybackSessionOnCleared 判定 ViewModel 清理时是否释放后台播放与共享睡眠定时（系统回收未 finish 的后台 Activity 不视为退出）；resolveRestoredPlaybackStartPositionMs 让内部媒体进程恢复以数据库最新进度为准、外部媒体沿用快照位置；resolveLiveResumeRewindMs 每次计算起点实时读取设置仓库续播回退并回退构造值；shouldShowPlayerResizeSetting 仅视频显示画面比例；shouldStackBottomControls 在大字号或可用宽度不足 400dp 时拆分底栏时间与工具行，shouldInlineTimeAndTools 在正常字号且可用宽度足以容纳工具行自然宽 256dp、4dp 间距与 96dp×字体倍率时间预留时把时间与工具合回同一行，shouldStackTimeAndTools 组合拆行与同行判定得到底栏时间与工具行最终是否上下拆排，bottomBarUsableWidthDp 扣除左右水平内边距计算实际内容宽度；seekIconScaleX 在 RTL 返回 -1 供快进/快退图标镜像；shouldStackSpeedScopeChips 在大字号或窄宽时把倍速作用域芯片改为单列；playerTrackRestoreKey 以 itemId+uri+playRequestId 构成轨道偏好恢复键；isEngineMediaSameAsItem 与 shouldClearPlaybackForNextItem 判定同一引擎媒体重播不清理外挂字幕与轨道覆盖；PlayerCenterControlsLayout 与 resolvePlayerCenterControlsLayout 按可用宽度是否小于 304dp 在常规与紧凑按钮尺寸/间距间切换；portraitCenterControlsBottomPaddingDp 由底栏实测高度加最小间距与固定预留取较大值；resolvePortraitAudioContentBudget 按竖屏加权区剩余高度与字体倍率收缩音频封面并优先减少歌词行数；resolvePlayerBackAction 统一播放页返回优先级（锁定解锁→收起控制层→退出）；shouldToggleControlsOnTap 规定未呼出时全屏单击呼出，已呼出时仅进度条顶边以上的空白单击收起，进度条及其以下区域不收起。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import com.liyifan.oneframe.domain.IncognitoPolicy
import com.liyifan.oneframe.domain.PlaybackErrorCategory
import com.liyifan.oneframe.domain.PlaybackErrorPolicy
import com.liyifan.oneframe.domain.PlaybackResumePolicy
import com.liyifan.oneframe.domain.ScreenLayoutPolicy
import com.liyifan.oneframe.domain.ScreenWidthClass
import com.liyifan.oneframe.ui.formatPlaybackTime
import java.util.concurrent.atomic.AtomicLong

internal data class VisibleVideoRect(
    val bottomInsetFraction: Float,
    val heightFraction: Float,
)

internal object SubtitleSafeAreaPolicy {
    const val MAX_BOTTOM_PADDING_FRACTION: Float = 0.6f
    private const val DEFAULT_CONTROLS_CLEARANCE_FRACTION: Float = 0.16f
    private const val MAX_CONTROLS_CLEARANCE_FRACTION: Float = 0.5f
    private const val RESIZE_MODE_FIT: Int = 0

    fun visibleVideoRect(
        resizeMode: Int,
        videoAspectRatio: Float?,
        viewAspectRatio: Float?,
    ): VisibleVideoRect {
        if (resizeMode != RESIZE_MODE_FIT) {
            // 铺满裁剪与拉伸填充下画面覆盖整个视图，安全区按完整视图高度计算。
            return VisibleVideoRect(bottomInsetFraction = 0f, heightFraction = 1f)
        }
        val videoAspect = videoAspectRatio?.takeIf { it.isFinite() && it > 0f }
        val viewAspect = viewAspectRatio?.takeIf { it.isFinite() && it > 0f }
        if (videoAspect == null || viewAspect == null) {
            return VisibleVideoRect(bottomInsetFraction = 0f, heightFraction = 1f)
        }
        val heightFraction = if (videoAspect > viewAspect) {
            (viewAspect / videoAspect).coerceIn(0f, 1f)
        } else {
            1f
        }
        val bottomInset = ((1f - heightFraction) / 2f).coerceAtLeast(0f)
        return VisibleVideoRect(bottomInsetFraction = bottomInset, heightFraction = heightFraction)
    }

    fun bottomPaddingFraction(
        positionFraction: Float,
        controlsVisible: Boolean,
        sheetVisible: Boolean,
        controlsHeightFraction: Float,
        resizeMode: Int,
        videoAspectRatio: Float?,
        viewAspectRatio: Float?,
        controlsOverlapVideo: Boolean = true,
    ): Float {
        val base = positionFraction.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
        val rect = visibleVideoRect(resizeMode, videoAspectRatio, viewAspectRatio)
        val videoRelative = rect.bottomInsetFraction + base * rect.heightFraction
        val controlsClearance = controlsVisible && controlsOverlapVideo
        val clearance = if (controlsClearance || sheetVisible) {
            val measured = controlsHeightFraction
                .takeIf { controlsOverlapVideo && it.isFinite() && it > 0f }
            (measured ?: DEFAULT_CONTROLS_CLEARANCE_FRACTION)
                .coerceIn(0f, MAX_CONTROLS_CLEARANCE_FRACTION)
        } else {
            0f
        }
        return (videoRelative + clearance).coerceIn(0f, MAX_BOTTOM_PADDING_FRACTION)
    }
}

/** 折叠屏 tabletop 下区中心控制组的可见性、紧凑模式与底部偏移结果。 */
data class TabletopCenterControlsPlacement(
    val visible: Boolean,
    val bottomPaddingDp: Float,
    val compact: Boolean = false,
)

private const val TABLETOP_COMPACT_CONTROLS_HEIGHT_DP: Float = 48f

/**
 * 折叠屏 tabletop 下区中心控制组布局：底栏实测高度（未测量时用预留值）加净距的下界与
 * 不越过铰链下方分区顶边的上界夹取底部偏移；底栏增高或下区过矮导致无法同时保留净距时，
 * 仅在下区高度 ≥ 底栏高度 + 净距 + 紧凑主播放键高度时返回 compact=true，按钮始终位于底栏上方；
 * 下区连紧凑主播放键也放不下时返回 visible=false 隐藏中心控制组，绝不与底栏重叠。
 */
internal fun resolveTabletopCenterControlsPlacement(
    bottomPaneHeightDp: Float,
    measuredBottomBarHeightDp: Float?,
    fallbackBottomBarHeightDp: Float,
    controlsHeightDp: Float,
    minGapDp: Float,
    compactControlsHeightDp: Float = TABLETOP_COMPACT_CONTROLS_HEIGHT_DP,
): TabletopCenterControlsPlacement {
    val pane = bottomPaneHeightDp.takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f
    val fallback = fallbackBottomBarHeightDp.takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f
    val controls = controlsHeightDp.takeIf { it.isFinite() && it > 0f } ?: 0f
    val gap = minGapDp.takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f
    val measured = measuredBottomBarHeightDp?.takeIf { it.isFinite() && it > 0f }
    val compactControls = compactControlsHeightDp
        .takeIf { it.isFinite() && it > 0f }
        ?: TABLETOP_COMPACT_CONTROLS_HEIGHT_DP
    if (pane <= 0f) {
        return TabletopCenterControlsPlacement(visible = false, bottomPaddingDp = 0f, compact = false)
    }
    val minPadding = if (measured != null) measured + gap else fallback
    val maxPadding = pane - controls - gap
    if (maxPadding >= minPadding) {
        val desired = maxOf(fallback, minPadding)
        return TabletopCenterControlsPlacement(
            visible = true,
            bottomPaddingDp = desired.coerceIn(minPadding, maxPadding),
            compact = false,
        )
    }
    val bottomBarHeight = measured ?: fallback
    val compactBottomPadding = bottomBarHeight + gap
    if (pane >= compactBottomPadding + compactControls) {
        return TabletopCenterControlsPlacement(
            visible = true,
            bottomPaddingDp = compactBottomPadding.coerceAtMost(pane - compactControls),
            compact = true,
        )
    }
    return TabletopCenterControlsPlacement(
        visible = false,
        bottomPaddingDp = 0f,
        compact = false,
    )
}

/** 控制层隐藏时方向键快进/快退增量（毫秒）；非方向键返回 null。 */
internal fun hiddenControlsSeekDeltaMs(
    isDirectionLeft: Boolean,
    isRtl: Boolean,
    rewindStepMs: Long,
    forwardStepMs: Long,
): Long? {
    val forward = if (isDirectionLeft) isRtl else !isRtl
    val stepMs = if (forward) forwardStepMs else rewindStepMs
    if (stepMs <= 0L) return null
    return if (forward) stepMs else -stepMs
}

/** 片尾仍处于 A-B 循环区间且非定时播完停止时，返回应回到的 A 点时间（毫秒）；否则返回 null。 */
internal fun abRepeatEndLoopTargetMs(
    abRepeatEnabled: Boolean,
    aMs: Long?,
    bMs: Long?,
    endedBySleepTimer: Boolean,
): Long? {
    if (!abRepeatEnabled || endedBySleepTimer) return null
    val start = aMs ?: return null
    val end = bMs ?: return null
    if (end <= start) return null
    return start
}

/**
 * 配置重建后引擎是否已准备同一媒体：mediaId 匹配且播放列表非空且未处于 IDLE；支持负值外部媒体 id。
 * 同时提供 itemUri 与 currentMediaUri 时还要求 URI 一致，避免网络媒体修改链接同 id 换 URL 被误复用。
 */
internal fun isEngineAlreadyPreparedForItem(
    itemId: Long,
    currentMediaId: String?,
    mediaItemCount: Int,
    isIdle: Boolean,
    itemUri: String? = null,
    currentMediaUri: String? = null,
): Boolean {
    if (currentMediaId != itemId.toString() || mediaItemCount <= 0 || isIdle) return false
    if (itemUri != null && currentMediaUri != null && itemUri != currentMediaUri) return false
    return true
}

/**
 * 以窗口较短边（min(宽,高)）判定紧凑手机：横屏手机宽度超过 600dp 仍保持紧凑，平板与折叠屏不误判。
 * TV（如 960×540dp）即使短边落入紧凑区间也不视为紧凑手机，由调用方传入 [isTv] 排除。
 */
internal fun isCompactDeviceConfiguration(
    widthDp: Float,
    heightDp: Float,
    isTv: Boolean = false,
): Boolean {
    if (isTv) return false
    return ScreenLayoutPolicy.widthClass(minOf(widthDp, heightDp)) == ScreenWidthClass.COMPACT
}

/**
 * 播放器横竖屏切换与方向偏好是否在某窗口生效：仅在紧凑手机、非 TV、非多窗口、非画中画时生效。
 * 全屏按钮显示、会话方向应用与设置页方向显示统一引用此判定，避免分屏下按钮可点但无效果。
 */
internal fun canApplyPlayerOrientation(
    widthDp: Float,
    heightDp: Float,
    isTv: Boolean,
    isInMultiWindow: Boolean,
    isInPip: Boolean = false,
): Boolean {
    if (isTv || isInMultiWindow || isInPip) return false
    return isCompactDeviceConfiguration(widthDp, heightDp, isTv = false)
}

/**
 * 队列命令（MediaSession 上一首/下一首）切集后是否由 ViewModel 直接准备引擎：
 * 持有引擎与设置仓库即直接准备，不依赖播放页组合是否存活（应用后台时 Compose 重组可能暂停）；
 * 播放页在前台时 LaunchedEffect 通过 shouldReusePreparedEngine 识别引擎已准备并跳过重复准备。
 */
internal fun shouldPrepareQueueSwitchInSession(
    hasPlaybackEngine: Boolean,
    hasSettingsRepository: Boolean,
): Boolean = hasPlaybackEngine && hasSettingsRepository

/**
 * 队列切集前当前条目进度落盘值：mediaId 非零、时长已知且非无痕时返回持久化位置，否则返回 null。
 * 供 PlayerViewModel 在切集前保存当前媒体进度，避免后台切歌丢失续播位置。
 */
internal fun queueSwitchProgressToPersist(
    mediaId: Long,
    positionMs: Long,
    durationMs: Long,
    incognitoPlayback: Boolean,
): Long? {
    if (mediaId == 0L || durationMs <= 0L) return null
    if (!IncognitoPolicy.shouldPersistProgress(incognitoPlayback)) return null
    return PlaybackResumePolicy.persistablePositionMs(positionMs, durationMs)
}

/** Media3 SubtitleView 默认文字高度比例（0.0533），字幕倍率相对它换算为实际 fraction。 */
internal const val DEFAULT_SUBTITLE_TEXT_SIZE_FRACTION: Float = 0.0533f

internal fun subtitleViewFractionalTextSize(styleFractionalTextSize: Float): Float = styleFractionalTextSize * DEFAULT_SUBTITLE_TEXT_SIZE_FRACTION

/**
 * 是否复用引擎已准备的当前媒体：
 * - 引擎未持有目标媒体、处于 IDLE 或存在播放错误（错误后回到 IDLE）必须重新 prepareAndPlay；
 * - 后台已准备（preparedExternally）仅在引擎仍持有该 itemId+URI 且非 IDLE/错误时复用；
 * - 引擎处于 ENDED 时仅当本次 playRequestId 已由当前会话处理过（配置重建/返回页面）才复用显示结束态，
 *   用户重播/切集等新请求必须重新准备并起播。
 */
internal fun shouldReusePreparedEngine(
    itemId: Long,
    currentMediaId: String?,
    mediaItemCount: Int,
    isIdle: Boolean,
    isEnded: Boolean,
    playRequestId: Int,
    handledPlayRequestId: Int,
    preparedExternally: Boolean = false,
    itemUri: String? = null,
    currentMediaUri: String? = null,
): Boolean {
    if (!isEngineAlreadyPreparedForItem(
            itemId = itemId,
            currentMediaId = currentMediaId,
            mediaItemCount = mediaItemCount,
            isIdle = isIdle,
            itemUri = itemUri,
            currentMediaUri = currentMediaUri,
        )
    ) {
        return false
    }
    if (preparedExternally) return true
    if (isEnded) return handledPlayRequestId == playRequestId
    return true
}

/** 播放错误弹层主操作：可重试错误重试；不可重试时优先打开目录，其次下一首，最后返回媒体库。 */
internal enum class PlayerErrorPrimaryAction {
    RETRY,
    OPEN_DIRECTORY,
    NEXT,
    BACK,
}

internal fun playerErrorPrimaryAction(
    category: PlaybackErrorCategory?,
    canOpenDirectory: Boolean,
    hasNext: Boolean,
): PlayerErrorPrimaryAction {
    if (PlaybackErrorPolicy.isRetryable(category)) return PlayerErrorPrimaryAction.RETRY
    return when {
        canOpenDirectory -> PlayerErrorPrimaryAction.OPEN_DIRECTORY
        hasNext -> PlayerErrorPrimaryAction.NEXT
        else -> PlayerErrorPrimaryAction.BACK
    }
}

/** 从媒体库移除仅对不可重试错误的内部媒体开放；外部媒体不显示移除。 */
internal fun shouldOfferRemoveFromLibrary(
    category: PlaybackErrorCategory?,
    isInternalMedia: Boolean,
): Boolean = !PlaybackErrorPolicy.isRetryable(category) && isInternalMedia

/** 播放进度栏的时长后缀：已知时长沿用「 / 时间」，未知时长以资源分隔符拼接提示避免与当前时间粘连。 */
internal fun formatPlaybackDurationLabel(
    durationMs: Long,
    unknownDurationLabel: String,
    unknownSeparator: String,
    formatTime: (Long) -> String = ::formatPlaybackTime,
): String = if (durationMs > 0L) {
    " / ${formatTime(durationMs)}"
} else {
    " $unknownSeparator $unknownDurationLabel"
}

/** 外挂字幕/歌词关联的真实媒体键：同一媒体 id 更换 URI（网络媒体修改链接）也必须视为新条目。 */
internal fun playerMediaAssociationKey(itemId: Long, mediaUri: String): String = "$itemId|$mediaUri"

/**
 * 是否需要清理引擎待附加外挂字幕：媒体键变化（同 id 换链接）或引擎当前尚未准备该 itemId+uri 时清理。
 */
internal fun shouldResetExternalSubtitleForItem(
    itemId: Long,
    mediaUri: String,
    previousKey: String?,
    engineMediaId: String?,
    engineMediaUri: String?,
): Boolean {
    val nextKey = playerMediaAssociationKey(itemId, mediaUri)
    val itemChanged = previousKey != null && previousKey != nextKey
    val enginePreparedSameItem = engineMediaId == itemId.toString() && engineMediaUri == mediaUri
    return itemChanged || !enginePreparedSameItem
}

/** 字幕/歌词自动恢复守卫：只有未处理过相同 itemId+uri 时才恢复，避免同 id 换链接被旧守卫跳过。 */
internal fun shouldRestoreMediaAssociation(
    handledKey: String?,
    itemId: Long,
    mediaUri: String,
): Boolean = handledKey != playerMediaAssociationKey(itemId, mediaUri)

/**
 * 字幕/歌词自动恢复完成守卫：仅在恢复流程完整结束后记录已处理媒体键，
 * 取消或 IO/附加失败不置位，下次进入同一媒体仍可重试。
 */
internal class MediaAssociationRestoreTracker {
    private var handledKey: String? = null

    fun shouldAttempt(itemId: Long, mediaUri: String): Boolean = shouldRestoreMediaAssociation(handledKey, itemId, mediaUri)

    fun markCompleted(itemId: Long, mediaUri: String) {
        handledKey = playerMediaAssociationKey(itemId, mediaUri)
    }

    fun clear() {
        handledKey = null
    }
}

/**
 * 字幕/歌词选择发起时的媒体快照是否仍为当前媒体：itemId、URI 与请求代际均一致才允许关联，
 * 防止选择器返回或 IO 期间切集/换链接把文件串台到新媒体。
 */
internal fun isMediaAssociationPickStillCurrent(
    snapshotItemId: Long,
    snapshotMediaUri: String,
    currentItemId: Long,
    currentMediaUri: String,
    snapshotGeneration: Int,
    currentGeneration: Int,
): Boolean = snapshotItemId == currentItemId &&
    snapshotMediaUri == currentMediaUri &&
    snapshotGeneration == currentGeneration

/** 主播放键焦点请求原因，供测试与日志区分触发路径。 */
internal enum class PlayerPrimaryFocusReason {
    INITIAL,
    OVERLAY_DISMISSED,
    CONTROLS_REVEALED,
    ITEM_CHANGED,
    PAGE_RESUMED,
}

/**
 * 播放页主播放键焦点决策器：仅首次进入请求一次后不重复；终态/错误遮罩关闭、控制层重新显隐、
 * 切集与页面恢复时重新请求；弹层可见或控制层不可见时不请求，避免抢走弹层触发焦点归还。
 */
internal class PlayerPrimaryFocusTracker {
    private var lastControlsShown: Boolean? = null
    private var lastOverlayActive: Boolean? = null
    private var lastItemId: Long? = null
    private var lastResumeGeneration: Int = 0
    private var initialHandled: Boolean = false

    fun decide(
        keyboardOrTelevisionInput: Boolean,
        controlsShown: Boolean,
        anySheetVisible: Boolean,
        overlayActive: Boolean,
        itemId: Long,
        resumeGeneration: Int,
        initialPreviouslyRequested: Boolean,
    ): PlayerPrimaryFocusReason? {
        val controlsRevealed = lastControlsShown == false && controlsShown
        val overlayDismissed = lastOverlayActive == true && !overlayActive
        val itemChanged = lastItemId != null && lastItemId != itemId
        val pageResumed = resumeGeneration > lastResumeGeneration
        lastControlsShown = controlsShown
        lastOverlayActive = overlayActive
        lastItemId = itemId
        lastResumeGeneration = resumeGeneration
        if (!keyboardOrTelevisionInput || !controlsShown || anySheetVisible) return null
        val reason = when {
            pageResumed -> PlayerPrimaryFocusReason.PAGE_RESUMED
            overlayDismissed -> PlayerPrimaryFocusReason.OVERLAY_DISMISSED
            itemChanged -> PlayerPrimaryFocusReason.ITEM_CHANGED
            controlsRevealed -> PlayerPrimaryFocusReason.CONTROLS_REVEALED
            !initialHandled && initialPreviouslyRequested -> PlayerPrimaryFocusReason.PAGE_RESUMED
            !initialHandled -> PlayerPrimaryFocusReason.INITIAL
            else -> null
        }
        if (reason != null) initialHandled = true
        return reason
    }
}

/** 媒体加载失败页主操作：缺失媒体重试必然再次失败，本地外部文件缺失返回，仅网络直链重输链接。 */
internal enum class PlayerLoadErrorPrimaryAction {
    RETRY,
    REENTER_URL,
    BACK,
}

internal fun playerLoadErrorPrimaryAction(loadError: PlayerLoadError?): PlayerLoadErrorPrimaryAction = when (loadError) {
    PlayerLoadError.MEDIA_NOT_FOUND,
    PlayerLoadError.EXTERNAL_LOCAL_MEDIA_MISSING,
    -> PlayerLoadErrorPrimaryAction.BACK

    PlayerLoadError.EXTERNAL_MEDIA_MISSING -> PlayerLoadErrorPrimaryAction.REENTER_URL
    null -> PlayerLoadErrorPrimaryAction.RETRY
}

/** 按最近外部媒体 URI 区分缺失错误：本地文件缺失走文件不可用指引，网络直链缺失保留重输链接。 */
internal fun resolveExternalMediaMissingLoadError(lastExternalMediaUri: String?): PlayerLoadError = if (lastExternalMediaUri != null &&
    lastExternalMediaUri.isNotBlank() &&
    !PlayerMediaSharePolicy.isNetworkMediaUri(lastExternalMediaUri)
) {
    PlayerLoadError.EXTERNAL_LOCAL_MEDIA_MISSING
} else {
    PlayerLoadError.EXTERNAL_MEDIA_MISSING
}

/** 无痕徽标布局归属：控件呼出态纳入顶栏布局流，收起态仅顶部独立兜底位。 */
internal enum class IncognitoBadgePlacement {
    TOP_BAR_FLOW,
    STANDALONE,
}

internal fun incognitoBadgePlacement(controlsShown: Boolean): IncognitoBadgePlacement = if (controlsShown) {
    IncognitoBadgePlacement.TOP_BAR_FLOW
} else {
    IncognitoBadgePlacement.STANDALONE
}

/** 播放页队列移除撤销提示去重：每个队列撤销事件（以引用身份区分同条目的再次移除）只投递一次。 */
internal fun shouldPostQueueUndoNotice(
    pendingQueueUndoKey: Any?,
    handledQueueUndoKey: Any?,
): Boolean = pendingQueueUndoKey != null && pendingQueueUndoKey !== handledQueueUndoKey

/** 截图提示分享动作准入：携带分享 URI 且存在分享回调时才提供「分享」动作。 */
internal fun shouldOfferCaptureShare(
    hasShareUri: Boolean,
    hasShareHandler: Boolean,
): Boolean = hasShareUri && hasShareHandler

/** 进程级单调序号：跨 Activity 重建与重进播放页保持唯一，避免全局队列按同 id 去重吞掉新提示。 */
private val playerNoticeSequence = AtomicLong()

/** 生成带进程级单调序号的一次性提示 id。 */
internal fun nextPlayerNoticeId(prefix: String): String = "$prefix-${playerNoticeSequence.incrementAndGet()}"

/** 音频页目录行是否可点击：外部媒体、锁定态与终态/错误遮罩激活时关闭，避免模态焦点泄漏。 */
internal fun isAudioOpenDirectoryEnabled(
    isExternalMedia: Boolean,
    isControlsLocked: Boolean,
    terminalOverlayActive: Boolean,
): Boolean = !isExternalMedia && !isControlsLocked && !terminalOverlayActive

/** 录制指示条是否显示：录制中、非画中画且终态/错误遮罩未激活。 */
internal fun shouldShowRecordingIndicator(
    isRecording: Boolean,
    isInPip: Boolean,
    terminalOverlayActive: Boolean,
): Boolean = isRecording && !isInPip && !terminalOverlayActive

/** 播放页根节点是否可聚焦：终态/错误遮罩激活时移除底层焦点目标。 */
internal fun isPlayerRootFocusable(terminalOverlayActive: Boolean): Boolean = !terminalOverlayActive

/** 手势提示是否允许展示：排除 TV/键盘输入、触摸探索与全部手势开关关闭的会话。 */
internal fun isPlayerGestureHintAllowed(
    keyboardOrTelevisionInput: Boolean,
    touchExplorationEnabled: Boolean,
    gestureHorizontalSeekEnabled: Boolean,
    gestureDoubleTapSeekEnabled: Boolean,
    gestureLongPressSpeedEnabled: Boolean,
): Boolean {
    if (keyboardOrTelevisionInput || touchExplorationEnabled) return false
    return gestureHorizontalSeekEnabled || gestureDoubleTapSeekEnabled || gestureLongPressSpeedEnabled
}

/** 是否首次展示手势提示并写入已读偏好：仅真触屏且至少一项手势开启时成立。 */
internal fun shouldShowGestureHint(
    alreadyShown: Boolean,
    keyboardOrTelevisionInput: Boolean,
    touchExplorationEnabled: Boolean,
    gestureHorizontalSeekEnabled: Boolean,
    gestureDoubleTapSeekEnabled: Boolean,
    gestureLongPressSpeedEnabled: Boolean,
): Boolean {
    if (alreadyShown) return false
    return isPlayerGestureHintAllowed(
        keyboardOrTelevisionInput = keyboardOrTelevisionInput,
        touchExplorationEnabled = touchExplorationEnabled,
        gestureHorizontalSeekEnabled = gestureHorizontalSeekEnabled,
        gestureDoubleTapSeekEnabled = gestureDoubleTapSeekEnabled,
        gestureLongPressSpeedEnabled = gestureLongPressSpeedEnabled,
    )
}

/** 播放结束时是否隐藏 HUD：定时播完停止需保留定时停止提示，其余结束路径清空旧 HUD。 */
internal fun shouldHideHudOnPlaybackEnded(endedBySleepTimer: Boolean): Boolean = !endedBySleepTimer

/** 离开播放页的原因：返回与打开所在目录销毁播放页需停止会话，设置与配置重建保留播放。 */
internal enum class PlayerLeaveReason {
    BACK,
    OPEN_DIRECTORY,
    OPEN_SETTINGS,
    CONFIGURATION_CHANGE,
}

/** 离开播放页时是否先落盘并停止播放：打开所在目录会弹出播放页并销毁其 ViewModel，必须避免孤儿播放。 */
internal fun shouldStopPlaybackWhenLeavingPlayer(reason: PlayerLeaveReason): Boolean = when (reason) {
    PlayerLeaveReason.BACK,
    PlayerLeaveReason.OPEN_DIRECTORY,
    -> true

    PlayerLeaveReason.OPEN_SETTINGS,
    PlayerLeaveReason.CONFIGURATION_CHANGE,
    -> false
}

/**
 * ViewModel 清理时是否释放后台播放协调器与共享睡眠定时：用户主动退出或 Activity 真正 finish
 * 且非配置重建时才成立；系统回收后台 Activity 不会 finish，不视为用户退出，保留后台播放会话。
 */
internal fun shouldReleasePlaybackSessionOnCleared(
    exitRequested: Boolean,
    isChangingConfigurations: Boolean,
    isFinishing: Boolean,
): Boolean {
    if (exitRequested) return true
    if (isChangingConfigurations) return false
    return isFinishing
}

/**
 * 进程恢复的起始播放位置：内部媒体以刚加载的媒体库进度经续播回退规则计算，
 * 快照位置只用于外部媒体；已看完或进度归零时仍从前开始。
 */
internal fun resolveRestoredPlaybackStartPositionMs(
    isExternal: Boolean,
    libraryPositionMs: Long,
    snapshotPositionMs: Long,
    durationMs: Long,
    resumeRewindMs: Long,
): Long {
    if (!isExternal) {
        return PlaybackResumePolicy.startPositionMs(
            savedPositionMs = libraryPositionMs,
            durationMs = durationMs,
            rewindMs = resumeRewindMs,
        )
    }
    return if (durationMs > 0L) {
        snapshotPositionMs.coerceIn(0L, durationMs)
    } else {
        snapshotPositionMs.coerceAtLeast(0L)
    }
}

/** 实时续播回退毫秒：设置仓库可用时读取当前秒数换算，缺失时回退构造期值。 */
internal fun resolveLiveResumeRewindMs(
    liveRewindSeconds: Int?,
    fallbackMs: Long,
): Long = liveRewindSeconds?.let { it * 1_000L } ?: fallbackMs

/** 播放器设置弹层是否显示画面比例行：仅视频媒体有效。 */
internal fun shouldShowPlayerResizeSetting(isVideo: Boolean): Boolean = isVideo

internal const val BOTTOM_BAR_STACK_FONT_SCALE_THRESHOLD: Float = 1.3f
internal const val BOTTOM_BAR_STACK_MIN_WIDTH_DP: Float = 400f

/** 底栏实际可用宽度：扣除容器左右水平内边距与 TV 过扫描后的内容宽度，非有限值回退 0。 */
internal fun bottomBarUsableWidthDp(
    contentWidthDp: Float,
    horizontalPaddingDp: Float,
): Float {
    if (!contentWidthDp.isFinite()) return 0f
    val padding = if (horizontalPaddingDp.isFinite()) horizontalPaddingDp.coerceAtLeast(0f) else 0f
    return (contentWidthDp - padding * 2f).coerceAtLeast(0f)
}

/**
 * 播放器底栏是否拆成上下两行：大字号或窄可用宽度（扣除水平内边距后 < 400dp）时
 * 时间行与工具按钮行上下排列，避免挤压换行与截断。
 */
internal fun shouldStackBottomControls(
    fontScale: Float,
    availableWidthDp: Float,
): Boolean = fontScale >= BOTTOM_BAR_STACK_FONT_SCALE_THRESHOLD ||
    availableWidthDp < BOTTOM_BAR_STACK_MIN_WIDTH_DP

internal const val BOTTOM_BAR_INLINE_TOOLS_NATURAL_WIDTH_DP: Float = 256f
internal const val BOTTOM_BAR_INLINE_TIME_TOOLS_GAP_DP: Float = 4f
internal const val BOTTOM_BAR_INLINE_TIME_RESERVE_DP: Float = 96f

/**
 * 底栏时间与工具行是否合回同一行：字号仍在正常区间（0, 1.3）且可用宽度足以容纳
 * 工具行自然宽 256dp、时间与工具间距 4dp 与按字体倍率放大的 96dp 时间预留。
 */
internal fun shouldInlineTimeAndTools(
    fontScale: Float,
    availableWidthDp: Float,
): Boolean {
    if (!fontScale.isFinite() || fontScale <= 0f || fontScale >= BOTTOM_BAR_STACK_FONT_SCALE_THRESHOLD) return false
    if (!availableWidthDp.isFinite()) return false
    val requiredWidthDp = BOTTOM_BAR_INLINE_TOOLS_NATURAL_WIDTH_DP +
        BOTTOM_BAR_INLINE_TIME_TOOLS_GAP_DP +
        BOTTOM_BAR_INLINE_TIME_RESERVE_DP * fontScale
    return availableWidthDp >= requiredWidthDp
}

/** 底栏时间与工具行最终是否上下拆排：需同时满足窄宽/大字号拆行且不满足时间与工具合回同行条件。 */
internal fun shouldStackTimeAndTools(
    fontScale: Float,
    availableWidthDp: Float,
): Boolean = shouldStackBottomControls(fontScale, availableWidthDp) &&
    !shouldInlineTimeAndTools(fontScale, availableWidthDp)

/** RTL 下快进/快退等方向性图标是否水平镜像，LTR 保持 1 倍。 */
internal fun seekIconScaleX(isRtl: Boolean): Float = if (isRtl) -1f else 1f

/** 播放页返回动作优先级：锁定先解锁，其次收起视频控制层，其余退出播放页。 */
internal enum class PlayerBackAction {
    UNLOCK_CONTROLS,
    HIDE_CONTROLS,
    EXIT,
}

internal fun resolvePlayerBackAction(
    isControlsLocked: Boolean,
    hideControlsOnBack: Boolean,
): PlayerBackAction = when {
    isControlsLocked -> PlayerBackAction.UNLOCK_CONTROLS
    hideControlsOnBack -> PlayerBackAction.HIDE_CONTROLS
    else -> PlayerBackAction.EXIT
}

/** 播放页展示标题：优先标题，空则文件名，最后回退未命名媒体文案。 */
/**
 * 倍速弹层作用域芯片布局策略：可用宽度低于 300dp 或字体倍率 ≥1.3× 时改为单列等宽排布，
 * 避免「仅当前媒体/全局记住」在窄宽或 2.0× 字号下被截断。
 */
internal const val SPEED_SCOPE_STACK_MIN_WIDTH_DP: Float = 300f
internal const val SPEED_SCOPE_STACK_FONT_SCALE_THRESHOLD: Float = 1.3f

internal fun shouldStackSpeedScopeChips(
    availableWidthDp: Float,
    fontScale: Float,
): Boolean {
    val normalizedFontScale = fontScale.takeIf { it.isFinite() && it > 0f } ?: 1f
    val normalizedWidth = availableWidthDp.takeIf { it.isFinite() && it > 0f } ?: Float.MAX_VALUE
    return normalizedFontScale >= SPEED_SCOPE_STACK_FONT_SCALE_THRESHOLD ||
        normalizedWidth < SPEED_SCOPE_STACK_MIN_WIDTH_DP
}

/** 轨道偏好恢复键：同一媒体重播/重试产生新 playRequestId 时也允许重新恢复偏好。 */
internal fun playerTrackRestoreKey(itemId: Long, mediaUri: String, playRequestId: Int): String = "${playerMediaAssociationKey(itemId, mediaUri)}|$playRequestId"

/** 待准备媒体是否与引擎当前持有的媒体为同一 itemId+URI（同一媒体重播/循环）。 */
internal fun isEngineMediaSameAsItem(
    itemId: Long,
    itemUri: String,
    engineMediaId: String?,
    engineMediaUri: String?,
): Boolean = engineMediaId == itemId.toString() && engineMediaUri == itemUri

/** 自动连播/单曲重播准备前是否需要清理外挂字幕与轨道覆盖：仅切换到不同引擎媒体时清理。 */
internal fun shouldClearPlaybackForNextItem(
    itemId: Long,
    itemUri: String,
    engineMediaId: String?,
    engineMediaUri: String?,
): Boolean = !isEngineMediaSameAsItem(itemId, itemUri, engineMediaId, engineMediaUri)

/** 音频页中心控制组按可用宽度解析出的按钮尺寸与间距（常规 / 紧凑）。 */
internal data class PlayerCenterControlsLayout(
    val compact: Boolean,
    val secondaryButtonSizeDp: Float,
    val stepButtonMinWidthDp: Float,
    val primaryButtonSizeDp: Float,
    val primaryButtonCornerRadiusDp: Float,
    val gapDp: Float,
)

/**
 * 中心控制组布局策略：常规五键所需宽度 = 48 + 52 + 72 + 52 + 48 + 4×8 = 304dp；
 * 可用宽度不足 304dp（如 320dp 屏幕扣除左右 24dp 安全边距后为 272dp，或横屏右栏）时
 * 切换为紧凑按钮与 4dp 间距，保证五个按钮全部可操作且不被截断。
 */
internal fun resolvePlayerCenterControlsLayout(
    availableWidthDp: Float,
    normalSecondaryButtonDp: Float = 48f,
    normalStepButtonDp: Float = 52f,
    normalPrimaryButtonDp: Float = 72f,
    normalGapDp: Float = 8f,
    compactSecondaryButtonDp: Float = 48f,
    compactStepButtonDp: Float = 48f,
    compactPrimaryButtonDp: Float = 48f,
    compactGapDp: Float = 4f,
): PlayerCenterControlsLayout {
    val requiredWidthDp = normalSecondaryButtonDp * 2f +
        normalStepButtonDp * 2f +
        normalPrimaryButtonDp +
        normalGapDp * 4f
    val compact = availableWidthDp.isNaN() ||
        (availableWidthDp.isFinite() && availableWidthDp < requiredWidthDp)
    return if (compact) {
        PlayerCenterControlsLayout(
            compact = true,
            secondaryButtonSizeDp = compactSecondaryButtonDp,
            stepButtonMinWidthDp = compactStepButtonDp,
            primaryButtonSizeDp = compactPrimaryButtonDp,
            primaryButtonCornerRadiusDp = compactPrimaryButtonDp / 2f,
            gapDp = compactGapDp,
        )
    } else {
        PlayerCenterControlsLayout(
            compact = false,
            secondaryButtonSizeDp = normalSecondaryButtonDp,
            stepButtonMinWidthDp = normalStepButtonDp,
            primaryButtonSizeDp = normalPrimaryButtonDp,
            primaryButtonCornerRadiusDp = normalPrimaryButtonDp / 2f,
            gapDp = normalGapDp,
        )
    }
}

internal fun resolvePlayerMediaTitle(
    title: String,
    fileName: String,
    untitledFallback: String,
): String = title.ifBlank { fileName }.ifBlank { untitledFallback }

/** 底栏工具按钮的可访问名称：合并功能标签与当前数值，避免读屏只播报百分比或倍速数字。 */
internal fun playerUtilityButtonDescription(
    contentDescription: String,
    label: String,
): String = "$contentDescription $label"

/**
 * 竖屏中心控制组底部偏移：底栏已实测时取「实测高度 + 最小间距」与固定预留的较大值，
 * 覆盖定时/A-B 行与大字号拆行后的真实高度；底栏未测量时回退固定预留。
 */
internal fun portraitCenterControlsBottomPaddingDp(
    measuredBottomBarHeightDp: Float?,
    fallbackDp: Float,
    minGapDp: Float,
): Float {
    val fallback = fallbackDp.takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f
    val measured = measuredBottomBarHeightDp?.takeIf { it.isFinite() && it > 0f } ?: return fallback
    val gap = minGapDp.takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f
    return maxOf(fallback, measured + gap)
}

internal data class PortraitAudioContentBudget(
    val artworkSizeDp: Int,
    val lyricsMaxLines: Int,
)

private const val PORTRAIT_AUDIO_MIN_ARTWORK_DP: Int = 72
private const val PORTRAIT_AUDIO_MAX_LYRICS_LINES: Int = 2
private const val PORTRAIT_AUDIO_LYRICS_LINE_HEIGHT_DP: Float = 32f
private const val PORTRAIT_AUDIO_METADATA_RESERVE_DP: Float = 96f
private const val PORTRAIT_AUDIO_LYRICS_GAP_DP: Float = 16f

/**
 * 竖屏音频内容区预算：按加权内容区剩余高度与字体倍率收缩封面尺寸并优先减少歌词行数，
 * 歌词区按当前行与下一行两个文本预留高度，保证底部控制栏固定区之外的内容不挤压控件。
 */
internal fun resolvePortraitAudioContentBudget(
    artworkSizeDp: Int,
    fontScale: Float,
    availableHeightDp: Float,
    hasLyrics: Boolean,
): PortraitAudioContentBudget {
    val safeFontScale = fontScale.takeIf { it.isFinite() && it > 0f }?.coerceAtLeast(1f) ?: 1f
    val baseArtwork = (artworkSizeDp.coerceAtLeast(1) / safeFontScale).toInt()
        .coerceAtLeast(PORTRAIT_AUDIO_MIN_ARTWORK_DP)
    val requestedLyricsLines = if (hasLyrics) PORTRAIT_AUDIO_MAX_LYRICS_LINES else 0
    val availableHeight = availableHeightDp.takeIf { it.isFinite() && it > 0f }
        ?: return PortraitAudioContentBudget(
            artworkSizeDp = baseArtwork,
            lyricsMaxLines = requestedLyricsLines,
        )
    val metadataReserve = PORTRAIT_AUDIO_METADATA_RESERVE_DP * safeFontScale
    val lyricsGap = if (hasLyrics) PORTRAIT_AUDIO_LYRICS_GAP_DP else 0f
    val lineHeight = PORTRAIT_AUDIO_LYRICS_LINE_HEIGHT_DP * safeFontScale
    fun artworkRoom(lines: Int): Float {
        val lyricsReserve = if (lines > 0) lyricsGap + lines * lineHeight * 2f else 0f
        return availableHeight - metadataReserve - lyricsReserve
    }
    var lyricsLines = requestedLyricsLines
    var room = artworkRoom(lyricsLines)
    if (hasLyrics && room < baseArtwork && lyricsLines > 1) {
        lyricsLines = 1
        room = artworkRoom(lyricsLines)
    }
    val artwork = if (room >= baseArtwork) {
        baseArtwork
    } else {
        room.toInt().coerceAtLeast(PORTRAIT_AUDIO_MIN_ARTWORK_DP)
    }
    return PortraitAudioContentBudget(
        artworkSizeDp = artwork,
        lyricsMaxLines = lyricsLines,
    )
}

/** 单击控件区判定：未呼出时任意位置单击即呼出；已呼出时仅进度条顶边以上的空白单击收起，进度条及其以下区域不触发收起。 */
internal fun shouldToggleControlsOnTap(
    controlsVisible: Boolean,
    tapYPx: Float,
    seekBarTopYPx: Float,
): Boolean {
    if (!controlsVisible) return true
    if (tapYPx.isNaN() || seekBarTopYPx <= 0f) return false
    return tapYPx < seekBarTopYPx
}
