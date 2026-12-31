/*
[INPUT]: 依赖 android.content.Context、android.os.SystemClock；依赖 Compose 图标 AppIcons.Timer；依赖 domain.SleepTimerOption、domain.SleepTimerPolicy、domain.SleepTimerState、R.string.player_hud_timer_* 与 player_timer_end_of_current 资源；依赖同包 PlayerSleepTimerCoordinator、PlayerScreenState、PlayerHud 与 SleepTimerPersistence
[OUTPUT]: 导出 internal PlayerSleepTimerActions（刻度尺分钟提交 selectSleepTimerMinutes 与「定时到本集结束」开关 setSleepTimerEndOfCurrent 两个回调）
[POS]: ui/player 的睡眠定时动作委托。PlayerScreenActions 构造它并把 selectSleepTimerMinutes、setSleepTimerEndOfCurrent 转发给定时弹层绑定；状态写入随 PlayerViewModel 存活的 PlayerSleepTimerCoordinator 并持久化 wall-clock 截止时间、立即启动后台倒计时，HUD 经 showHud（文案经 Context 取自字符串资源）。刻度尺拖到 0 提交 0 即取消定时，大于 0 启动对应分钟数；弹层保持打开以显示实时倒计时，关闭由 closeTimerSheet 负责。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.content.Context
import android.os.SystemClock
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.SleepTimerOption
import com.liyifan.oneframe.domain.SleepTimerPolicy
import com.liyifan.oneframe.domain.SleepTimerState
import com.liyifan.oneframe.ui.theme.AppIcons

internal class PlayerSleepTimerActions(
    private val context: Context,
    private val sleepTimer: PlayerSleepTimerCoordinator,
    private val ui: PlayerScreenState,
    private val showHud: (PlayerHud) -> Unit,
    private val touchControls: () -> Unit,
) {
    private fun applySleepTimerState(newState: SleepTimerState, nowElapsedRealtimeMs: Long, label: String) {
        val remainingLabel = newState.deadlineElapsedRealtimeMs?.let { deadline ->
            SleepTimerPolicy.formatRemaining(deadline - nowElapsedRealtimeMs)
        }
        sleepTimer.applyTimerState(
            newState = newState,
            remainingLabel = remainingLabel,
            nowElapsedRealtimeMs = nowElapsedRealtimeMs,
            nowWallMs = System.currentTimeMillis(),
        )
        showHud(PlayerHud(AppIcons.Timer, label))
    }

    private fun clearTimerWithHud() {
        sleepTimer.clear()
        showHud(PlayerHud(AppIcons.Timer, context.getString(R.string.player_hud_timer_off)))
    }

    /** 刻度尺唯一控制：0 取消定时，1–120 分钟启动或替换定时；不关闭弹层以便面板内看到倒计时。 */
    val selectSleepTimerMinutes: (Int) -> Unit = { minutes ->
        val now = SystemClock.elapsedRealtime()
        val clamped = minutes.coerceIn(0, SleepTimerPolicy.RULER_MAX_MINUTES)
        if (clamped == 0) {
            clearTimerWithHud()
        } else {
            val newState = SleepTimerPolicy.startCustom(clamped, now)
            applySleepTimerState(
                newState = newState,
                nowElapsedRealtimeMs = now,
                label = context.getString(R.string.player_hud_timer_set, clamped),
            )
        }
        touchControls()
        ui.noteInteraction()
    }

    /** 「定时到本集结束」开关：打开替换为播完当前停止，关闭清除定时。 */
    val setSleepTimerEndOfCurrent: (Boolean) -> Unit = { enabled ->
        if (enabled) {
            val now = SystemClock.elapsedRealtime()
            val newState = SleepTimerPolicy.start(SleepTimerOption.END_OF_CURRENT, now)
            applySleepTimerState(
                newState = newState,
                nowElapsedRealtimeMs = now,
                label = context.getString(R.string.player_timer_end_of_current),
            )
        } else {
            clearTimerWithHud()
        }
        touchControls()
        ui.noteInteraction()
    }
}
