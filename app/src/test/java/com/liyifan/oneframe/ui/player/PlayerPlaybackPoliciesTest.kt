/*
[INPUT]: 依赖 JUnit 4 与主源码同包 SubtitleSafeAreaPolicy、hiddenControlsSeekDeltaMs、abRepeatEndLoopTargetMs、isEngineAlreadyPreparedForItem、shouldReusePreparedEngine、isCompactDeviceConfiguration、canApplyPlayerOrientation、shouldPrepareQueueSwitchInSession、queueSwitchProgressToPersist、subtitleViewFractionalTextSize、DEFAULT_SUBTITLE_TEXT_SIZE_FRACTION、playerErrorPrimaryAction、shouldOfferRemoveFromLibrary、formatPlaybackDurationLabel、playerMediaAssociationKey、shouldResetExternalSubtitleForItem、shouldRestoreMediaAssociation、MediaAssociationRestoreTracker、isMediaAssociationPickStillCurrent、PlayerPrimaryFocusTracker、PlayerPrimaryFocusReason、playerLoadErrorPrimaryAction、PlayerLoadErrorPrimaryAction、resolveExternalMediaMissingLoadError、PlayerLoadError、incognitoBadgePlacement 与 IncognitoBadgePlacement、shouldHideHudOnPlaybackEnded、PlayerLeaveReason 与 shouldStopPlaybackWhenLeavingPlayer、shouldReleasePlaybackSessionOnCleared、resolveRestoredPlaybackStartPositionMs、resolveLiveResumeRewindMs、shouldShowPlayerResizeSetting、shouldStackBottomControls、bottomBarUsableWidthDp、seekIconScaleX，以及 domain（PlaybackErrorCategory、PlaybackErrorPolicy）
[OUTPUT]: 导出 PlayerPlaybackPoliciesTest（字幕安全区适应屏幕/铺满裁剪/控制层高度、控制层隐藏方向键 RTL 镜像、A-B 片尾回环判定、配置重建复用已准备引擎与后台准备失效重准备判定、同 id 换 URI 拒绝复用、横竖屏紧凑设备宽度与 TV 排除判定、方向生效统一判定、后台队列命令直接准备引擎判定、切集前进度落盘准入与字幕 fraction 换算、错误恢复主操作与移除准入、未知时长分隔符文案、itemId+uri 媒体键与字幕引擎清理守卫、恢复完成后置位与选择代际快照校验、主播放键焦点触发矩阵、媒体加载失败页主操作（含本地外部文件缺失）与无痕徽标布局归属、定时播完 HUD 保留、离开播放页停播原因、ViewModel 清理释放会话判定、恢复起点库进度优先与续播回退实时读取、画面比例仅视频、底栏大字号或窄宽拆行）
[POS]: ui/player 播放页纯规则单元测试。锁定字幕底部安全区计算、盲操方向键增量、A-B 片尾行为、后台队列切集与进度保存策略、后台已准备引擎在 IDLE/错误后必须重新准备、错误恢复动作、未知时长分隔与换链接字幕/歌词守卫及选择快照校验、主播放键焦点在首次进入/遮罩关闭/控制层唤出/切集/页面恢复与弹层阻塞时的判定、本地与网络外部媒体缺失主操作分流、无痕徽标布局流归属、定时播完 HUD 保留、打开目录停播判定、恢复起点与实时续播回退、画面比例仅视频、底栏大字号或窄宽拆行，无需 Android 运行时。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import com.liyifan.oneframe.domain.PlaybackErrorCategory
import com.liyifan.oneframe.domain.PlaybackErrorPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerPlaybackPoliciesTest {
    @Test
    fun fitModeUsesVisibleVideoRectForLetterboxedVideo() {
        val rect = SubtitleSafeAreaPolicy.visibleVideoRect(
            resizeMode = 0,
            videoAspectRatio = 16f / 9f,
            viewAspectRatio = 9f / 16f,
        )
        assertTrue(rect.heightFraction in 0.31f..0.32f)
        assertTrue(rect.bottomInsetFraction in 0.34f..0.35f)
        val padding = SubtitleSafeAreaPolicy.bottomPaddingFraction(
            positionFraction = 0.08f,
            controlsVisible = false,
            sheetVisible = false,
            controlsHeightFraction = 0f,
            resizeMode = 0,
            videoAspectRatio = 16f / 9f,
            viewAspectRatio = 9f / 16f,
        )
        assertTrue(padding in 0.36f..0.38f)
    }

    @Test
    fun zoomAndFillModesUseFullViewHeightAndMeasuredControlsClearance() {
        val zoomRect = SubtitleSafeAreaPolicy.visibleVideoRect(
            resizeMode = 4,
            videoAspectRatio = 16f / 9f,
            viewAspectRatio = 9f / 16f,
        )
        assertEquals(0f, zoomRect.bottomInsetFraction, 0.0001f)
        assertEquals(1f, zoomRect.heightFraction, 0.0001f)
        val fillPadding = SubtitleSafeAreaPolicy.bottomPaddingFraction(
            positionFraction = 0.08f,
            controlsVisible = true,
            sheetVisible = false,
            controlsHeightFraction = 0.20f,
            resizeMode = 3,
            videoAspectRatio = 16f / 9f,
            viewAspectRatio = 9f / 16f,
        )
        assertEquals(0.28f, fillPadding, 0.0001f)
    }

    @Test
    fun safeAreaClampsAndFallsBackWhenControlsHeightMissing() {
        val fallback = SubtitleSafeAreaPolicy.bottomPaddingFraction(
            positionFraction = 0.18f,
            controlsVisible = true,
            sheetVisible = true,
            controlsHeightFraction = 0f,
            resizeMode = 0,
            videoAspectRatio = 16f / 9f,
            viewAspectRatio = 16f / 9f,
        )
        assertEquals(0.34f, fallback, 0.0001f)
        val clamped = SubtitleSafeAreaPolicy.bottomPaddingFraction(
            positionFraction = 0.5f,
            controlsVisible = true,
            sheetVisible = true,
            controlsHeightFraction = 0.5f,
            resizeMode = 0,
            videoAspectRatio = 16f / 9f,
            viewAspectRatio = 16f / 9f,
        )
        assertEquals(0.6f, clamped, 0.0001f)
    }

    @Test
    fun hiddenControlsSeekRespectsRtlAndStep() {
        assertEquals(-5_000L, hiddenControlsSeekDeltaMs(true, false, 5_000L, 10_000L))
        assertEquals(10_000L, hiddenControlsSeekDeltaMs(false, false, 5_000L, 10_000L))
        assertEquals(10_000L, hiddenControlsSeekDeltaMs(true, true, 5_000L, 10_000L))
        assertEquals(-5_000L, hiddenControlsSeekDeltaMs(false, true, 5_000L, 10_000L))
        assertNull(hiddenControlsSeekDeltaMs(true, false, 0L, 10_000L))
    }

    @Test
    fun abRepeatEndLoopsToAOnlyWhenActiveAndNotSleepTimerStop() {
        assertEquals(5_000L, abRepeatEndLoopTargetMs(true, 5_000L, 9_000L, false))
        assertNull(abRepeatEndLoopTargetMs(false, 5_000L, 9_000L, false))
        assertNull(abRepeatEndLoopTargetMs(true, 5_000L, 9_000L, true))
        assertNull(abRepeatEndLoopTargetMs(true, 9_000L, 5_000L, false))
        assertNull(abRepeatEndLoopTargetMs(true, 5_000L, null, false))
    }

    @Test
    fun enginePreparedReuseMatchesCurrentMediaIncludingNegativeExternalIds() {
        assertTrue(isEngineAlreadyPreparedForItem(12L, "12", 1, isIdle = false))
        assertTrue(isEngineAlreadyPreparedForItem(-2L, "-2", 3, isIdle = false))
        assertFalse(isEngineAlreadyPreparedForItem(12L, "12", 1, isIdle = true))
        assertFalse(isEngineAlreadyPreparedForItem(12L, "13", 1, isIdle = false))
        assertFalse(isEngineAlreadyPreparedForItem(-1L, null, 1, isIdle = false))
        assertFalse(isEngineAlreadyPreparedForItem(12L, "12", 0, isIdle = false))
    }

    @Test
    fun replayAfterEndedRequiresFreshPreparationWhileConfigRebuildReusesEndedState() {
        // 配置重建/返回页面：同一 playRequestId 已处理过，复用引擎并显示结束态
        assertTrue(
            shouldReusePreparedEngine(
                itemId = 12L,
                currentMediaId = "12",
                mediaItemCount = 1,
                isIdle = false,
                isEnded = true,
                playRequestId = 3,
                handledPlayRequestId = 3,
            ),
        )
        // 用户点击重播/播放：playRequestId 递增，必须重新 prepareAndPlay
        assertFalse(
            shouldReusePreparedEngine(
                itemId = 12L,
                currentMediaId = "12",
                mediaItemCount = 1,
                isIdle = false,
                isEnded = true,
                playRequestId = 4,
                handledPlayRequestId = 3,
            ),
        )
        // 播放中或暂停未结束可继续复用
        assertTrue(
            shouldReusePreparedEngine(
                itemId = 12L,
                currentMediaId = "12",
                mediaItemCount = 1,
                isIdle = false,
                isEnded = false,
                playRequestId = 4,
                handledPlayRequestId = 3,
            ),
        )
        // 错误后进入 IDLE 或后台已准备标记时按规则处理
        assertFalse(
            shouldReusePreparedEngine(
                itemId = 12L,
                currentMediaId = "12",
                mediaItemCount = 1,
                isIdle = true,
                isEnded = false,
                playRequestId = 4,
                handledPlayRequestId = 4,
            ),
        )
        assertTrue(
            shouldReusePreparedEngine(
                itemId = 12L,
                currentMediaId = "12",
                mediaItemCount = 1,
                isIdle = false,
                isEnded = true,
                playRequestId = 5,
                handledPlayRequestId = 4,
                preparedExternally = true,
            ),
        )
    }

    @Test
    fun preparedExternallyFallsBackToReprepareWhenEngineIdleOrErrored() {
        // 后台自动连播到失败条目后引擎回到 IDLE/错误：返回页面必须重新 prepareAndPlay 暴露错误。
        assertFalse(
            shouldReusePreparedEngine(
                itemId = 12L,
                currentMediaId = "12",
                mediaItemCount = 1,
                isIdle = true,
                isEnded = false,
                playRequestId = 5,
                handledPlayRequestId = 5,
                preparedExternally = true,
            ),
        )
        // 引擎未持有目标媒体或已切到其他媒体时同样不得复用后台准备标记。
        assertFalse(
            shouldReusePreparedEngine(
                itemId = 12L,
                currentMediaId = "13",
                mediaItemCount = 1,
                isIdle = false,
                isEnded = false,
                playRequestId = 5,
                handledPlayRequestId = 5,
                preparedExternally = true,
            ),
        )
        assertFalse(
            shouldReusePreparedEngine(
                itemId = -1L,
                currentMediaId = "-1",
                mediaItemCount = 1,
                isIdle = false,
                isEnded = false,
                playRequestId = 5,
                handledPlayRequestId = 5,
                preparedExternally = true,
                itemUri = "https://example.com/new.mp4",
                currentMediaUri = "https://example.com/old.mp4",
            ),
        )
    }

    @Test
    fun landscapePhoneStaysCompactUsingShorterDimension() {
        assertTrue(isCompactDeviceConfiguration(widthDp = 800f, heightDp = 360f))
        assertTrue(isCompactDeviceConfiguration(widthDp = 360f, heightDp = 800f))
        assertTrue(isCompactDeviceConfiguration(widthDp = 599f, heightDp = 599f))
        // 平板/折叠屏较短边达到 600dp 不误判为紧凑手机
        assertTrue(!isCompactDeviceConfiguration(widthDp = 1280f, heightDp = 800f))
        assertTrue(!isCompactDeviceConfiguration(widthDp = 800f, heightDp = 600f))
        // TV（如 960×540dp）即使短边紧凑也不按手机处理
        assertTrue(isCompactDeviceConfiguration(widthDp = 960f, heightDp = 540f))
        assertTrue(!isCompactDeviceConfiguration(widthDp = 960f, heightDp = 540f, isTv = true))
    }

    @Test
    fun orientationRequiresCompactPhoneWithoutTvMultiWindowOrPip() {
        assertTrue(canApplyPlayerOrientation(360f, 800f, isTv = false, isInMultiWindow = false))
        assertTrue(canApplyPlayerOrientation(800f, 360f, isTv = false, isInMultiWindow = false))
        assertTrue(!canApplyPlayerOrientation(360f, 800f, isTv = true, isInMultiWindow = false))
        assertTrue(!canApplyPlayerOrientation(360f, 800f, isTv = false, isInMultiWindow = true))
        assertTrue(!canApplyPlayerOrientation(360f, 800f, isTv = false, isInMultiWindow = false, isInPip = true))
        assertTrue(!canApplyPlayerOrientation(800f, 600f, isTv = false, isInMultiWindow = false))
    }

    @Test
    fun queueSwitchPreparesInSessionWhenEngineAndSettingsAreAvailable() {
        assertTrue(shouldPrepareQueueSwitchInSession(true, true))
        assertTrue(!shouldPrepareQueueSwitchInSession(false, true))
        assertTrue(!shouldPrepareQueueSwitchInSession(true, false))
    }

    @Test
    fun queueSwitchProgressPersistsOnlyForValidNonIncognitoMedia() {
        assertEquals(30_000L, queueSwitchProgressToPersist(7L, 30_000L, 60_000L, false))
        assertEquals(0L, queueSwitchProgressToPersist(7L, 59_500L, 60_000L, false))
        assertNull(queueSwitchProgressToPersist(7L, 30_000L, 60_000L, true))
        assertNull(queueSwitchProgressToPersist(0L, 30_000L, 60_000L, false))
        assertNull(queueSwitchProgressToPersist(7L, 30_000L, 0L, false))
        assertEquals(15_000L, queueSwitchProgressToPersist(-1L, 15_000L, 60_000L, false))
    }

    @Test
    fun subtitleFractionUsesMedia3DefaultTextSizeFactor() {
        assertEquals(0.0533f, DEFAULT_SUBTITLE_TEXT_SIZE_FRACTION, 0.00001f)
        assertEquals(0.0533f, subtitleViewFractionalTextSize(1f), 0.00001f)
        assertEquals(0.066625f, subtitleViewFractionalTextSize(1.25f), 0.0001f)
    }

    @Test
    fun errorRetryabilityOnlyAllowsTransientCategories() {
        listOf(
            PlaybackErrorCategory.NETWORK_CONNECTION_FAILED,
            PlaybackErrorCategory.NETWORK_TIMEOUT,
            PlaybackErrorCategory.NETWORK_HTTP_ERROR,
            PlaybackErrorCategory.READ_FAILED,
            PlaybackErrorCategory.UNKNOWN,
            null,
        ).forEach { category ->
            assertTrue("$category 应可重试", PlaybackErrorPolicy.isRetryable(category))
        }
        assertFalse(PlaybackErrorPolicy.isRetryable(PlaybackErrorCategory.FILE_UNAVAILABLE))
        assertFalse(PlaybackErrorPolicy.isRetryable(PlaybackErrorCategory.UNSUPPORTED_FORMAT))
    }

    @Test
    fun nonRetryableErrorsPreferDirectoryThenNextThenBack() {
        assertEquals(
            PlayerErrorPrimaryAction.RETRY,
            playerErrorPrimaryAction(PlaybackErrorCategory.NETWORK_TIMEOUT, canOpenDirectory = true, hasNext = true),
        )
        assertEquals(
            PlayerErrorPrimaryAction.OPEN_DIRECTORY,
            playerErrorPrimaryAction(PlaybackErrorCategory.FILE_UNAVAILABLE, canOpenDirectory = true, hasNext = true),
        )
        assertEquals(
            PlayerErrorPrimaryAction.NEXT,
            playerErrorPrimaryAction(PlaybackErrorCategory.UNSUPPORTED_FORMAT, canOpenDirectory = false, hasNext = true),
        )
        assertEquals(
            PlayerErrorPrimaryAction.BACK,
            playerErrorPrimaryAction(PlaybackErrorCategory.FILE_UNAVAILABLE, canOpenDirectory = false, hasNext = false),
        )
    }

    @Test
    fun removeFromLibraryOfferedOnlyForNonRetryableInternalMedia() {
        assertTrue(shouldOfferRemoveFromLibrary(PlaybackErrorCategory.FILE_UNAVAILABLE, isInternalMedia = true))
        assertTrue(shouldOfferRemoveFromLibrary(PlaybackErrorCategory.UNSUPPORTED_FORMAT, isInternalMedia = true))
        assertFalse(shouldOfferRemoveFromLibrary(PlaybackErrorCategory.FILE_UNAVAILABLE, isInternalMedia = false))
        assertFalse(shouldOfferRemoveFromLibrary(PlaybackErrorCategory.NETWORK_TIMEOUT, isInternalMedia = true))
        assertFalse(shouldOfferRemoveFromLibrary(null, isInternalMedia = true))
    }

    @Test
    fun unknownDurationLabelUsesSeparatorInChineseAndEnglish() {
        assertEquals(" · 时长未知", formatPlaybackDurationLabel(0L, "时长未知", "·"))
        assertEquals(" · Duration unknown", formatPlaybackDurationLabel(0L, "Duration unknown", "·"))
        assertEquals(" / 01:05", formatPlaybackDurationLabel(65_000L, "时长未知", "·"))
        assertEquals(" / 01:05", formatPlaybackDurationLabel(65_000L, "Duration unknown", "·"))
        assertFalse("00:00" + formatPlaybackDurationLabel(0L, "时长未知", "·") == "00:00时长未知")
        assertEquals("00:00 · 时长未知", "00:00" + formatPlaybackDurationLabel(0L, "时长未知", "·"))
    }

    @Test
    fun preparedEngineReuseRejectsSameIdDifferentUri() {
        assertTrue(
            shouldReusePreparedEngine(
                itemId = -1L,
                currentMediaId = "-1",
                mediaItemCount = 1,
                isIdle = false,
                isEnded = false,
                playRequestId = 1,
                handledPlayRequestId = 0,
                itemUri = "https://example.com/new.mp4",
                currentMediaUri = "https://example.com/new.mp4",
            ),
        )
        assertFalse(
            shouldReusePreparedEngine(
                itemId = -1L,
                currentMediaId = "-1",
                mediaItemCount = 1,
                isIdle = false,
                isEnded = false,
                playRequestId = 1,
                handledPlayRequestId = 0,
                itemUri = "https://example.com/new.mp4",
                currentMediaUri = "https://example.com/old.mp4",
            ),
        )
        assertFalse(
            isEngineAlreadyPreparedForItem(
                itemId = -1L,
                currentMediaId = "-1",
                mediaItemCount = 1,
                isIdle = false,
                itemUri = "https://example.com/new.mp4",
                currentMediaUri = "https://example.com/old.mp4",
            ),
        )
    }

    @Test
    fun mediaAssociationKeyAndGuardsReactToUriChangeWithSameId() {
        val oldUri = "https://example.com/old.mp4"
        val newUri = "https://example.com/new.mp4"
        val oldKey = playerMediaAssociationKey(-1L, oldUri)
        val newKey = playerMediaAssociationKey(-1L, newUri)
        assertNotEquals(oldKey, newKey)
        assertEquals(oldKey, playerMediaAssociationKey(-1L, oldUri))

        assertTrue(shouldRestoreMediaAssociation(oldKey, -1L, newUri))
        assertFalse(shouldRestoreMediaAssociation(newKey, -1L, newUri))
        assertTrue(shouldRestoreMediaAssociation(null, 3L, "content://media/3"))

        // 同 id 换链接必须清理引擎待附加字幕；同 itemId+uri 且引擎已准备时保留。
        assertTrue(
            shouldResetExternalSubtitleForItem(
                itemId = -1L,
                mediaUri = newUri,
                previousKey = oldKey,
                engineMediaId = "-1",
                engineMediaUri = oldUri,
            ),
        )
        assertFalse(
            shouldResetExternalSubtitleForItem(
                itemId = -1L,
                mediaUri = newUri,
                previousKey = newKey,
                engineMediaId = "-1",
                engineMediaUri = newUri,
            ),
        )
        assertTrue(
            shouldResetExternalSubtitleForItem(
                itemId = 2L,
                mediaUri = "content://media/2",
                previousKey = playerMediaAssociationKey(1L, "content://media/1"),
                engineMediaId = "1",
                engineMediaUri = "content://media/1",
            ),
        )
        assertFalse(
            shouldResetExternalSubtitleForItem(
                itemId = 1L,
                mediaUri = "content://media/1",
                previousKey = null,
                engineMediaId = "1",
                engineMediaUri = "content://media/1",
            ),
        )
        assertTrue(
            shouldResetExternalSubtitleForItem(
                itemId = 1L,
                mediaUri = "content://media/1",
                previousKey = null,
                engineMediaId = null,
                engineMediaUri = null,
            ),
        )
    }

    @Test
    fun primaryPlayFocusRequestsOnceOnEntryThenAgainOnOverlayDismissRevealItemChangeAndResume() {
        val tracker = PlayerPrimaryFocusTracker()
        fun decide(
            controlsShown: Boolean = true,
            anySheetVisible: Boolean = false,
            overlayActive: Boolean = false,
            itemId: Long = 1L,
            resumeGeneration: Int = 0,
            keyboard: Boolean = true,
            initialPreviouslyRequested: Boolean = false,
        ) = tracker.decide(
            keyboardOrTelevisionInput = keyboard,
            controlsShown = controlsShown,
            anySheetVisible = anySheetVisible,
            overlayActive = overlayActive,
            itemId = itemId,
            resumeGeneration = resumeGeneration,
            initialPreviouslyRequested = initialPreviouslyRequested,
        )

        assertEquals(PlayerPrimaryFocusReason.INITIAL, decide())
        // 同一状态再次评估不重复请求焦点。
        assertNull(decide())

        // 进入终态遮罩再关闭（重播/下一集/重试）：遮罩期间控制层隐藏，关闭后重新聚焦主播放键。
        assertNull(decide(controlsShown = false, overlayActive = true))
        assertEquals(PlayerPrimaryFocusReason.OVERLAY_DISMISSED, decide())

        // 切集：同状态持续显示时 item 变化重新聚焦。
        assertEquals(PlayerPrimaryFocusReason.ITEM_CHANGED, decide(itemId = 2L))

        // 隐藏态唤出控制层。
        assertNull(decide(controlsShown = false))
        assertEquals(PlayerPrimaryFocusReason.CONTROLS_REVEALED, decide())

        // 页面恢复（从设置页返回）通过恢复代际触发。
        assertEquals(PlayerPrimaryFocusReason.PAGE_RESUMED, decide(resumeGeneration = 1))

        // 弹层打开期间不抢焦点，弹层关闭本身不触发主播放键聚焦。
        assertNull(decide(anySheetVisible = true))
        assertNull(decide(anySheetVisible = false))
    }

    @Test
    fun primaryPlayFocusSkipsTouchInputAndFocusesOnReentryWithPriorInitialRequest() {
        val touchTracker = PlayerPrimaryFocusTracker()
        assertNull(
            touchTracker.decide(
                keyboardOrTelevisionInput = false,
                controlsShown = true,
                anySheetVisible = false,
                overlayActive = false,
                itemId = 1L,
                resumeGeneration = 0,
                initialPreviouslyRequested = false,
            ),
        )
        // 触屏不请求；接入键盘后按首次可见控制聚焦。
        assertEquals(
            PlayerPrimaryFocusReason.INITIAL,
            touchTracker.decide(
                keyboardOrTelevisionInput = true,
                controlsShown = true,
                anySheetVisible = false,
                overlayActive = false,
                itemId = 1L,
                resumeGeneration = 0,
                initialPreviouslyRequested = false,
            ),
        )

        // 页面重新组合返回（rememberSaveable 已请求过）时聚焦可见控制，即使恢复代际尚未递增。
        val reentryTracker = PlayerPrimaryFocusTracker()
        assertEquals(
            PlayerPrimaryFocusReason.PAGE_RESUMED,
            reentryTracker.decide(
                keyboardOrTelevisionInput = true,
                controlsShown = true,
                anySheetVisible = false,
                overlayActive = false,
                itemId = 1L,
                resumeGeneration = 0,
                initialPreviouslyRequested = true,
            ),
        )
    }

    @Test
    fun primaryPlayFocusWaitsWhileOverlayOrHiddenControls() {
        val tracker = PlayerPrimaryFocusTracker()
        assertNull(
            tracker.decide(
                keyboardOrTelevisionInput = true,
                controlsShown = false,
                anySheetVisible = false,
                overlayActive = true,
                itemId = 1L,
                resumeGeneration = 0,
                initialPreviouslyRequested = false,
            ),
        )
        // 遮罩关闭且控制层恢复显示后聚焦。
        assertEquals(
            PlayerPrimaryFocusReason.OVERLAY_DISMISSED,
            tracker.decide(
                keyboardOrTelevisionInput = true,
                controlsShown = true,
                anySheetVisible = false,
                overlayActive = false,
                itemId = 1L,
                resumeGeneration = 0,
                initialPreviouslyRequested = false,
            ),
        )
    }

    @Test
    fun mediaNotFoundLoadErrorUsesBackAsPrimaryInsteadOfRetry() {
        assertEquals(
            PlayerLoadErrorPrimaryAction.BACK,
            playerLoadErrorPrimaryAction(PlayerLoadError.MEDIA_NOT_FOUND),
        )
        assertEquals(
            PlayerLoadErrorPrimaryAction.BACK,
            playerLoadErrorPrimaryAction(PlayerLoadError.EXTERNAL_LOCAL_MEDIA_MISSING),
        )
        assertEquals(
            PlayerLoadErrorPrimaryAction.REENTER_URL,
            playerLoadErrorPrimaryAction(PlayerLoadError.EXTERNAL_MEDIA_MISSING),
        )
        assertEquals(
            PlayerLoadErrorPrimaryAction.RETRY,
            playerLoadErrorPrimaryAction(null),
        )
    }

    @Test
    fun externalMissingLoadErrorDistinguishesLocalFileFromNetworkLink() {
        assertEquals(
            PlayerLoadError.EXTERNAL_LOCAL_MEDIA_MISSING,
            resolveExternalMediaMissingLoadError("content://media/external/video/1"),
        )
        assertEquals(
            PlayerLoadError.EXTERNAL_LOCAL_MEDIA_MISSING,
            resolveExternalMediaMissingLoadError("file:///storage/emulated/0/movie.mp4"),
        )
        assertEquals(
            PlayerLoadError.EXTERNAL_MEDIA_MISSING,
            resolveExternalMediaMissingLoadError("https://example.com/video.mp4"),
        )
        assertEquals(
            PlayerLoadError.EXTERNAL_MEDIA_MISSING,
            resolveExternalMediaMissingLoadError(null),
        )
    }

    @Test
    fun pickSnapshotRequiresSameMediaAndGenerationAndRestoreTrackerWaitsForCompletion() {
        assertTrue(
            isMediaAssociationPickStillCurrent(
                snapshotItemId = 7L,
                snapshotMediaUri = "content://media/7",
                currentItemId = 7L,
                currentMediaUri = "content://media/7",
                snapshotGeneration = 3,
                currentGeneration = 3,
            ),
        )
        assertFalse(
            isMediaAssociationPickStillCurrent(
                snapshotItemId = 7L,
                snapshotMediaUri = "content://media/7",
                currentItemId = 8L,
                currentMediaUri = "content://media/8",
                snapshotGeneration = 3,
                currentGeneration = 3,
            ),
        )
        assertFalse(
            isMediaAssociationPickStillCurrent(
                snapshotItemId = -1L,
                snapshotMediaUri = "https://example.com/new.mp4",
                currentItemId = -1L,
                currentMediaUri = "https://example.com/new.mp4",
                snapshotGeneration = 3,
                currentGeneration = 4,
            ),
        )

        val tracker = MediaAssociationRestoreTracker()
        assertTrue(tracker.shouldAttempt(5L, "content://media/5"))
        // 未完成（取消/失败）不置位，可重试。
        assertTrue(tracker.shouldAttempt(5L, "content://media/5"))
        tracker.markCompleted(5L, "content://media/5")
        assertFalse(tracker.shouldAttempt(5L, "content://media/5"))
        assertTrue(tracker.shouldAttempt(5L, "content://media/5?v=2"))
        tracker.clear()
        assertTrue(tracker.shouldAttempt(5L, "content://media/5"))
    }

    @Test
    fun incognitoBadgeFollowsTopBarThenPersistentTitleFlowAndStandaloneFallback() {
        assertEquals(
            IncognitoBadgePlacement.TOP_BAR_FLOW,
            incognitoBadgePlacement(controlsShown = true, persistentTitleVisible = false),
        )
        assertEquals(
            IncognitoBadgePlacement.PERSISTENT_TITLE_FLOW,
            incognitoBadgePlacement(controlsShown = false, persistentTitleVisible = true),
        )
        assertEquals(
            IncognitoBadgePlacement.STANDALONE,
            incognitoBadgePlacement(controlsShown = false, persistentTitleVisible = false),
        )
    }

    @Test
    fun sleepTimerEndOfCurrentKeepsHudOnPlaybackEnded() {
        assertFalse(shouldHideHudOnPlaybackEnded(endedBySleepTimer = true))
        assertTrue(shouldHideHudOnPlaybackEnded(endedBySleepTimer = false))
    }

    @Test
    fun leavingPlayerStopsPlaybackOnlyForBackAndOpenDirectory() {
        assertTrue(shouldStopPlaybackWhenLeavingPlayer(PlayerLeaveReason.BACK))
        assertTrue(shouldStopPlaybackWhenLeavingPlayer(PlayerLeaveReason.OPEN_DIRECTORY))
        assertFalse(shouldStopPlaybackWhenLeavingPlayer(PlayerLeaveReason.OPEN_SETTINGS))
        assertFalse(shouldStopPlaybackWhenLeavingPlayer(PlayerLeaveReason.CONFIGURATION_CHANGE))
    }

    @Test
    fun viewModelClearedReleasesSessionOnlyOnUserExitOrFinishingActivity() {
        assertFalse(
            shouldReleasePlaybackSessionOnCleared(
                exitRequested = false,
                isChangingConfigurations = false,
                isFinishing = false,
            ),
        )
        assertFalse(
            shouldReleasePlaybackSessionOnCleared(
                exitRequested = false,
                isChangingConfigurations = true,
                isFinishing = true,
            ),
        )
        assertTrue(
            shouldReleasePlaybackSessionOnCleared(
                exitRequested = true,
                isChangingConfigurations = false,
                isFinishing = false,
            ),
        )
        assertTrue(
            shouldReleasePlaybackSessionOnCleared(
                exitRequested = false,
                isChangingConfigurations = false,
                isFinishing = true,
            ),
        )
    }

    @Test
    fun restoredStartPositionUsesLibraryProgressForInternalAndSnapshotForExternal() {
        assertEquals(
            30_000L,
            resolveRestoredPlaybackStartPositionMs(
                isExternal = false,
                libraryPositionMs = 30_000L,
                snapshotPositionMs = 5_000L,
                durationMs = 60_000L,
                resumeRewindMs = 0L,
            ),
        )
        assertEquals(
            25_000L,
            resolveRestoredPlaybackStartPositionMs(
                isExternal = false,
                libraryPositionMs = 30_000L,
                snapshotPositionMs = 5_000L,
                durationMs = 60_000L,
                resumeRewindMs = 5_000L,
            ),
        )
        assertEquals(
            0L,
            resolveRestoredPlaybackStartPositionMs(
                isExternal = false,
                libraryPositionMs = 59_000L,
                snapshotPositionMs = 5_000L,
                durationMs = 60_000L,
                resumeRewindMs = 0L,
            ),
        )
        assertEquals(
            12_000L,
            resolveRestoredPlaybackStartPositionMs(
                isExternal = true,
                libraryPositionMs = 0L,
                snapshotPositionMs = 12_000L,
                durationMs = 0L,
                resumeRewindMs = 5_000L,
            ),
        )
        assertEquals(
            60_000L,
            resolveRestoredPlaybackStartPositionMs(
                isExternal = true,
                libraryPositionMs = 0L,
                snapshotPositionMs = 90_000L,
                durationMs = 60_000L,
                resumeRewindMs = 5_000L,
            ),
        )
    }

    @Test
    fun liveResumeRewindReadsCurrentSettingsAndFallsBackToConstructorValue() {
        assertEquals(8_000L, resolveLiveResumeRewindMs(liveRewindSeconds = 8, fallbackMs = 2_000L))
        assertEquals(0L, resolveLiveResumeRewindMs(liveRewindSeconds = 0, fallbackMs = 2_000L))
        assertEquals(2_000L, resolveLiveResumeRewindMs(liveRewindSeconds = null, fallbackMs = 2_000L))
    }

    @Test
    fun resizeSettingOnlyShownForVideo() {
        assertTrue(shouldShowPlayerResizeSetting(isVideo = true))
        assertFalse(shouldShowPlayerResizeSetting(isVideo = false))
    }

    @Test
    fun bottomControlsStackForLargeFontOrNarrowWidth() {
        assertFalse(shouldStackBottomControls(fontScale = 1f, availableWidthDp = 440f))
        assertTrue(shouldStackBottomControls(fontScale = 2f, availableWidthDp = 440f))
        assertTrue(shouldStackBottomControls(fontScale = 1.3f, availableWidthDp = 440f))
        assertTrue(shouldStackBottomControls(fontScale = 1f, availableWidthDp = 280f))
        assertTrue(shouldStackBottomControls(fontScale = 1.2f, availableWidthDp = 320f))
        assertTrue(shouldStackBottomControls(fontScale = 1f, availableWidthDp = 399f))
        assertTrue(shouldStackBottomControls(fontScale = 1f, availableWidthDp = 360f))
        assertFalse(shouldStackBottomControls(fontScale = 1f, availableWidthDp = 400f))
    }

    @Test
    fun bottomBarUsableWidthDeductsHorizontalPaddingAndKeeps320dpMediumFontStacked() {
        assertEquals(288f, bottomBarUsableWidthDp(contentWidthDp = 320f, horizontalPaddingDp = 16f), 0.001f)
        assertEquals(379f, bottomBarUsableWidthDp(contentWidthDp = 411f, horizontalPaddingDp = 16f), 0.001f)
        assertTrue(
            "320dp 屏幕扣除左右 16dp 内边距与 1.15x 字号必须拆行避免时长截断",
            shouldStackBottomControls(
                fontScale = 1.15f,
                availableWidthDp = bottomBarUsableWidthDp(320f, 16f),
            ),
        )
        assertTrue(
            "411dp 屏幕扣除内边距后 1.15x 字号拆行，避免六个工具按钮与时间挤在一行截断时长",
            shouldStackBottomControls(
                fontScale = 1.15f,
                availableWidthDp = bottomBarUsableWidthDp(411f, 16f),
            ),
        )
        assertFalse(
            "480dp 屏幕扣除内边距后 1.15x 字号保持单行",
            shouldStackBottomControls(
                fontScale = 1.15f,
                availableWidthDp = bottomBarUsableWidthDp(480f, 16f),
            ),
        )
        assertEquals(0f, bottomBarUsableWidthDp(Float.NaN, 16f), 0f)
        assertEquals(0f, bottomBarUsableWidthDp(10f, 16f), 0f)
    }

    @Test
    fun seekIconMirrorsOnlyInRtl() {
        assertEquals(-1f, seekIconScaleX(isRtl = true), 0f)
        assertEquals(1f, seekIconScaleX(isRtl = false), 0f)
    }
}
