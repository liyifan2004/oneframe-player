/*
[INPUT]: 依赖 Media3 Player（playWhenReady、isPlaying、pause、play）
[OUTPUT]: 导出 StepSeekPlaybackController（onStepSeekEnter、onStepSeekExit、isResumePending）
[POS]: ui/player 的逐秒位移播放控制。进入逐秒位移时记录进入前播放状态并在播放中暂停；退出时仅对进入前正在播放的情况恢复播放，进入前已暂停则保持暂停；由 PlayerGestureHost 持有并在 StepSeekEnter / StepSeekExit 效果上调用。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.media3.common.Player

internal class StepSeekPlaybackController(private val player: Player) {
    var isResumePending: Boolean = false
        private set

    /** 进入逐秒位移：记录进入前是否在播放，播放中则立即暂停；已暂停则不改变。 */
    fun onStepSeekEnter() {
        val wasPlaying = player.playWhenReady || player.isPlaying
        isResumePending = wasPlaying
        if (wasPlaying) {
            player.pause()
        }
    }

    /** 退出逐秒位移：仅当进入前在播放时恢复播放，并在一次恢复后清除待恢复标记。 */
    fun onStepSeekExit() {
        if (!isResumePending) return
        isResumePending = false
        player.play()
    }
}
