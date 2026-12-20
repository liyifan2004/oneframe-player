/*
[INPUT]: 依赖 JUnit 4 与主源码 ui.player（isAudioOpenDirectoryEnabled、shouldShowRecordingIndicator、isPlayerRootFocusable、isPlayerGestureHintAllowed、shouldShowGestureHint、shouldPostQueueUndoNotice、shouldOfferCaptureShare、nextPlayerNoticeId）
[OUTPUT]: 导出 PlayerOverlayInteractionPolicyTest（终态/错误遮罩底层焦点入口关闭矩阵、手势提示真触屏与手势开关矩阵、队列撤销提示去重、截图分享动作准入与唯一提示 id 矩阵）
[POS]: test/ui/player 的播放页模态焦点、手势提示与全局提示投递纯规则测试，无需 Android 运行时。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerOverlayInteractionPolicyTest {
    @Test
    fun audioDirectoryEntryClosesUnderTerminalOverlayAndLock() {
        assertTrue(
            isAudioOpenDirectoryEnabled(
                isExternalMedia = false,
                isControlsLocked = false,
                terminalOverlayActive = false,
            ),
        )
        assertFalse(
            isAudioOpenDirectoryEnabled(
                isExternalMedia = false,
                isControlsLocked = false,
                terminalOverlayActive = true,
            ),
        )
        assertFalse(
            isAudioOpenDirectoryEnabled(
                isExternalMedia = false,
                isControlsLocked = true,
                terminalOverlayActive = false,
            ),
        )
        assertFalse(
            isAudioOpenDirectoryEnabled(
                isExternalMedia = true,
                isControlsLocked = false,
                terminalOverlayActive = false,
            ),
        )
    }

    @Test
    fun recordingIndicatorAndRootFocusCloseUnderTerminalOverlay() {
        assertTrue(
            shouldShowRecordingIndicator(
                isRecording = true,
                isInPip = false,
                terminalOverlayActive = false,
            ),
        )
        assertFalse(
            shouldShowRecordingIndicator(
                isRecording = true,
                isInPip = false,
                terminalOverlayActive = true,
            ),
        )
        assertFalse(
            shouldShowRecordingIndicator(
                isRecording = true,
                isInPip = true,
                terminalOverlayActive = false,
            ),
        )
        assertFalse(
            shouldShowRecordingIndicator(
                isRecording = false,
                isInPip = false,
                terminalOverlayActive = false,
            ),
        )
        assertTrue(isPlayerRootFocusable(terminalOverlayActive = false))
        assertFalse(isPlayerRootFocusable(terminalOverlayActive = true))
    }

    @Test
    fun gestureHintOnlyShowsOnceForTouchWithAnyGestureEnabled() {
        assertTrue(
            shouldShowGestureHint(
                alreadyShown = false,
                keyboardOrTelevisionInput = false,
                touchExplorationEnabled = false,
                gestureHorizontalSeekEnabled = true,
                gestureDoubleTapSeekEnabled = false,
                gestureLongPressSpeedEnabled = false,
            ),
        )
        assertTrue(
            isPlayerGestureHintAllowed(
                keyboardOrTelevisionInput = false,
                touchExplorationEnabled = false,
                gestureHorizontalSeekEnabled = false,
                gestureDoubleTapSeekEnabled = false,
                gestureLongPressSpeedEnabled = true,
            ),
        )
        assertFalse(
            "已读偏好后不重复展示",
            shouldShowGestureHint(
                alreadyShown = true,
                keyboardOrTelevisionInput = false,
                touchExplorationEnabled = false,
                gestureHorizontalSeekEnabled = true,
                gestureDoubleTapSeekEnabled = true,
                gestureLongPressSpeedEnabled = true,
            ),
        )
        assertFalse(
            "TV/键盘输入不展示手势提示",
            shouldShowGestureHint(
                alreadyShown = false,
                keyboardOrTelevisionInput = true,
                touchExplorationEnabled = false,
                gestureHorizontalSeekEnabled = true,
                gestureDoubleTapSeekEnabled = true,
                gestureLongPressSpeedEnabled = true,
            ),
        )
        assertFalse(
            "TalkBack/触摸探索不展示手势提示",
            shouldShowGestureHint(
                alreadyShown = false,
                keyboardOrTelevisionInput = false,
                touchExplorationEnabled = true,
                gestureHorizontalSeekEnabled = true,
                gestureDoubleTapSeekEnabled = true,
                gestureLongPressSpeedEnabled = true,
            ),
        )
        assertFalse(
            "全部手势开关关闭时不展示手势提示",
            shouldShowGestureHint(
                alreadyShown = false,
                keyboardOrTelevisionInput = false,
                touchExplorationEnabled = false,
                gestureHorizontalSeekEnabled = false,
                gestureDoubleTapSeekEnabled = false,
                gestureLongPressSpeedEnabled = false,
            ),
        )
    }

    @Test
    fun queueUndoNoticePostsOncePerEventAndCaptureShareRequiresUriAndHandler() {
        val firstUndo = Any()
        val secondUndo = Any()
        assertTrue(shouldPostQueueUndoNotice(pendingQueueUndoKey = firstUndo, handledQueueUndoKey = null))
        assertFalse(shouldPostQueueUndoNotice(pendingQueueUndoKey = firstUndo, handledQueueUndoKey = firstUndo))
        assertTrue(shouldPostQueueUndoNotice(pendingQueueUndoKey = secondUndo, handledQueueUndoKey = firstUndo))
        assertFalse(shouldPostQueueUndoNotice(pendingQueueUndoKey = null, handledQueueUndoKey = firstUndo))

        assertTrue(shouldOfferCaptureShare(hasShareUri = true, hasShareHandler = true))
        assertFalse(shouldOfferCaptureShare(hasShareUri = false, hasShareHandler = true))
        assertFalse(shouldOfferCaptureShare(hasShareUri = true, hasShareHandler = false))

        val firstCapture = nextPlayerNoticeId("player-capture")
        val secondCapture = nextPlayerNoticeId("player-capture")
        val queueUndo = nextPlayerNoticeId("player-queue-undo")
        assertTrue(firstCapture.startsWith("player-capture-"))
        assertTrue(secondCapture.startsWith("player-capture-"))
        assertTrue(queueUndo.startsWith("player-queue-undo-"))
        // 进程级序号：任意两次调用（含不同前缀）都不重复，跨 Activity 重建也不会回退。
        assertNotEquals(firstCapture, secondCapture)
        assertNotEquals(firstCapture, queueUndo)
    }
}
