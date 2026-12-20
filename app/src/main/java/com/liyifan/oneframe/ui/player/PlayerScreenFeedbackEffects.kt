/*
[INPUT]: 依赖 android.content.Context、android.view.accessibility.AccessibilityManager、Compose runtime（Composable/LaunchedEffect/getValue/mutableStateOf/remember/rememberUpdatedState/setValue）、ui.platform.LocalContext、ui.res.stringResource、R.string.player_*、domain.InteractionTiming、ui.notice（AppNotice、AppNoticeAction、LocalAppNoticeController）、kotlinx.coroutines（Dispatchers/delay/withContext）与同包 GestureHintItems/gestureHintItems/GestureHintBanner/isPlayerGestureHintAllowed/shouldShowGestureHint/shouldPostQueueUndoNotice/nextPlayerNoticeId/shouldOfferCaptureShare/CaptureResult/QueueUndo/PlayerScreenState
[OUTPUT]: 导出 internal PlayerGestureHintEffects 组合函数（返回手势提示插槽）与 PlayerScreenNoticeEffects 组合函数
[POS]: ui/player 的播放页反馈副作用层：读取并持久化首次手势提示偏好、驱动提示自动消失并产出提示插槽；把截图结果与队列撤销事件经 LocalAppNoticeController 投递全局 AppNotice（唯一序号 id，分享/撤销动作回调不变，不再抢占顶掉当前提示），由 PlayerScreenLayout 组合。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.InteractionTiming
import com.liyifan.oneframe.ui.findActivity
import com.liyifan.oneframe.ui.notice.AppNotice
import com.liyifan.oneframe.ui.notice.AppNoticeAction
import com.liyifan.oneframe.ui.notice.LocalAppNoticeController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
internal fun PlayerGestureHintEffects(
    itemId: Long,
    isVideo: Boolean,
    keyboardOrTelevisionInput: Boolean,
    ui: PlayerScreenState,
    isInPip: Boolean,
    gestureHorizontalSeekEnabled: Boolean,
    gestureDoubleTapSeekEnabled: Boolean,
    gestureLongPressSpeedEnabled: Boolean,
): (@Composable () -> Unit)? {
    val appContext = LocalContext.current
    val touchExplorationActive = remember(ui.touchExplorationEnabled, appContext) {
        val manager = appContext.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        ui.touchExplorationEnabled || manager?.isTouchExplorationEnabled == true
    }
    val gestureHintAllowed = isPlayerGestureHintAllowed(
        keyboardOrTelevisionInput = keyboardOrTelevisionInput,
        touchExplorationEnabled = touchExplorationActive,
        gestureHorizontalSeekEnabled = gestureHorizontalSeekEnabled,
        gestureDoubleTapSeekEnabled = gestureDoubleTapSeekEnabled,
        gestureLongPressSpeedEnabled = gestureLongPressSpeedEnabled,
    )
    var gestureHintVisible by remember { mutableStateOf(false) }
    val gestureHintSeparator = stringResource(R.string.player_gesture_hint_separator)
    val gestureHintDoubleTap = stringResource(R.string.player_gesture_hint_double_tap)
    val gestureHintHorizontalSeek = stringResource(R.string.player_gesture_hint_horizontal_seek)
    val gestureHintVerticalVideo = stringResource(R.string.player_gesture_hint_vertical_video)
    val gestureHintVerticalAudio = stringResource(R.string.player_gesture_hint_vertical_audio)
    val gestureHintLongPress = stringResource(R.string.player_gesture_hint_long_press)
    val gestureHintItemTexts = gestureHintItems(
        isVideo = isVideo,
        gestureHorizontalSeekEnabled = gestureHorizontalSeekEnabled,
        gestureDoubleTapSeekEnabled = gestureDoubleTapSeekEnabled,
        gestureLongPressSpeedEnabled = gestureLongPressSpeedEnabled,
    ).map { item ->
        when (item) {
            GestureHintItem.DOUBLE_TAP -> gestureHintDoubleTap
            GestureHintItem.HORIZONTAL_SEEK -> gestureHintHorizontalSeek
            GestureHintItem.VERTICAL_VIDEO -> gestureHintVerticalVideo
            GestureHintItem.VERTICAL_AUDIO -> gestureHintVerticalAudio
            GestureHintItem.LONG_PRESS_SPEED -> gestureHintLongPress
        }
    }
    val gestureHintText = gestureHintItemTexts.joinToString(gestureHintSeparator)
    val showGestureHint = gestureHintVisible &&
        gestureHintAllowed &&
        !isInPip &&
        !ui.isControlsLocked &&
        !ui.isEnded &&
        ui.playbackErrorCategory == null
    val gestureHintSlot: (@Composable () -> Unit)? = if (showGestureHint) {
        {
            GestureHintBanner(
                text = gestureHintText,
                items = gestureHintItemTexts,
                onDismiss = { gestureHintVisible = false },
            )
        }
    } else {
        null
    }
    LaunchedEffect(
        isVideo,
        itemId,
        gestureHintAllowed,
        ui.playbackErrorCategory,
    ) {
        if (ui.playbackErrorCategory == null) {
            val alreadyShown = withContext(Dispatchers.IO) {
                runCatching {
                    appContext.getSharedPreferences(GESTURE_HINT_PREFERENCES_NAME, 0)
                        .getBoolean(GESTURE_HINT_PREF_KEY, false)
                }.getOrDefault(false)
            }
            if (shouldShowGestureHint(
                    alreadyShown = alreadyShown,
                    keyboardOrTelevisionInput = keyboardOrTelevisionInput,
                    touchExplorationEnabled = touchExplorationActive,
                    gestureHorizontalSeekEnabled = gestureHorizontalSeekEnabled,
                    gestureDoubleTapSeekEnabled = gestureDoubleTapSeekEnabled,
                    gestureLongPressSpeedEnabled = gestureLongPressSpeedEnabled,
                )
            ) {
                gestureHintVisible = true
                withContext(Dispatchers.IO) {
                    runCatching {
                        appContext.getSharedPreferences(GESTURE_HINT_PREFERENCES_NAME, 0)
                            .edit()
                            .putBoolean(GESTURE_HINT_PREF_KEY, true)
                            .apply()
                    }
                }
            }
        }
    }
    LaunchedEffect(gestureHintVisible) {
        if (gestureHintVisible) {
            delay(InteractionTiming.GestureHintDurationMs)
            gestureHintVisible = false
        }
    }
    return gestureHintSlot
}

@Composable
internal fun PlayerScreenNoticeEffects(
    captureResult: CaptureResult.Success?,
    queueUndo: QueueUndo?,
    onShareCapture: (() -> Unit)?,
    onDismissCaptureResult: () -> Unit,
    onUndoQueueRemove: (() -> Unit)?,
) {
    val noticeController = LocalAppNoticeController.current
    val activity = LocalContext.current.findActivity()
    var queueUndoNoticeId by remember { mutableStateOf<String?>(null) }
    val queueRemovedMessage = if (queueUndo != null) {
        stringResource(R.string.player_queue_removed_format, queueUndo.item.title)
    } else {
        null
    }
    val undoActionLabel = stringResource(R.string.player_queue_undo_action)
    val captureShareActionLabel = stringResource(R.string.player_capture_share_action)
    val currentOnUndoQueueRemove by rememberUpdatedState(onUndoQueueRemove)
    val currentOnShareCapture by rememberUpdatedState(onShareCapture)
    val currentOnDismissCaptureResult by rememberUpdatedState(onDismissCaptureResult)
    var handledQueueUndo by remember { mutableStateOf<QueueUndo?>(null) }
    LaunchedEffect(captureResult) {
        val capture = captureResult ?: return@LaunchedEffect
        val action = if (
            shouldOfferCaptureShare(
                hasShareUri = capture.shareUri != null,
                hasShareHandler = currentOnShareCapture != null,
            )
        ) {
            // 点击时读取最新回调：旋转后指向新组合的 context / activity，不绑定投递时的旧闭包。
            AppNoticeAction(label = captureShareActionLabel) { currentOnShareCapture?.invoke() }
        } else {
            null
        }
        noticeController.post(
            AppNotice.plain(
                id = nextPlayerNoticeId("player-capture"),
                text = capture.message,
                action = action,
            ),
        )
        currentOnDismissCaptureResult()
    }
    LaunchedEffect(queueUndo) {
        val undo = queueUndo ?: return@LaunchedEffect
        if (!shouldPostQueueUndoNotice(undo, handledQueueUndo)) return@LaunchedEffect
        val message = queueRemovedMessage ?: return@LaunchedEffect
        handledQueueUndo = undo
        val noticeId = nextPlayerNoticeId("player-queue-undo")
        queueUndoNoticeId = noticeId
        noticeController.post(
            AppNotice.plain(
                id = noticeId,
                text = message,
                action = AppNoticeAction(label = undoActionLabel) { currentOnUndoQueueRemove?.invoke() },
            ),
        )
    }
    // 离开播放页（非配置重建）后 ViewModel 已清理，撤销动作失效：关掉仍显示或排队的队列撤销提示，不留点了没反应的按钮。
    DisposableEffect(noticeController, activity) {
        onDispose {
            if (activity?.isChangingConfigurations != true) {
                queueUndoNoticeId?.let(noticeController::dismiss)
            }
        }
    }
}

private const val GESTURE_HINT_PREFERENCES_NAME = "player_ui_prefs"
private const val GESTURE_HINT_PREF_KEY = "gesture_hint_shown"
