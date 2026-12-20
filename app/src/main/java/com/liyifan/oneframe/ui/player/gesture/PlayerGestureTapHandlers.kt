/*
[INPUT]: 依赖同包 PlayerGestureState、PlayerGestureConfig、PlayerGestureEffect、PlayerGestureUiState、PlayerGestureZone、PlayerGestureTuning
[OUTPUT]: 导出 PlayerGestureTapHandlers（handleQuickTap、cancelPendingSingleTap、firePendingSingleTap、accumulate）
[POS]: ui/player/gesture 的点击类手势规则：全区域单击登记为 250ms 待定并带双击资格，待定窗口内同区第二击判为双击（中区播放暂停、左右区位移并进入 1.2s 累加窗口）；单击生效后失去双击资格但保留 600ms 序列窗口；累加点击与双击位移共用 seekAccumulatedMs。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player.gesture

internal object PlayerGestureTapHandlers {
    /** 手指抬起且未成为长按/滑动时结算为点击：优先累加，其次待定窗口内的双击，否则登记待定单击。 */
    fun handleQuickTap(
        state: PlayerGestureState,
        config: PlayerGestureConfig,
        timeMs: Long,
        effects: MutableList<PlayerGestureEffect>,
    ) {
        val zone = state.downZone ?: return
        if (state.accumulationPress) {
            accumulate(state, config, timeMs, effects)
            return
        }
        if (state.doubleTapCandidate) {
            resolveDoubleTap(state, config, zone, timeMs, effects)
            return
        }
        registerSingleTap(state, zone, timeMs)
    }

    /** 取消尚未生效的待定单击并清除本次点击的双击资格；若相位仍为 PENDING_TAP 则回到静止态。 */
    fun cancelPendingSingleTap(state: PlayerGestureState) {
        if (state.pendingTapDeadlineMs == null) return
        state.pendingTapDeadlineMs = null
        state.doubleTapEligible = false
        if (state.phase == PlayerGestureUiState.Phase.PENDING_TAP) state.settleToRest()
    }

    /** 单击判定延迟到期：发出 ToggleControls 并使本次点击永久失去双击资格；若相位仍为 PENDING_TAP 则回到静止态。 */
    fun firePendingSingleTap(state: PlayerGestureState, effects: MutableList<PlayerGestureEffect>) {
        state.pendingTapDeadlineMs = null
        state.doubleTapEligible = false
        effects += PlayerGestureEffect.ToggleControls
        if (state.phase == PlayerGestureUiState.Phase.PENDING_TAP) state.settleToRest()
    }

    /** 累加窗口内点击：距上次点击未超过 1.2s 则同区步长累加，超时则清除累加并按新单击登记。 */
    fun accumulate(
        state: PlayerGestureState,
        config: PlayerGestureConfig,
        timeMs: Long,
        effects: MutableList<PlayerGestureEffect>,
    ) {
        val zone = state.accumulationZone
        if (zone == null || timeMs - state.lastClickTimeMs > PlayerGestureTuning.ACCUMULATION_WINDOW_MS) {
            val downZone = state.downZone
            state.clearAccumulation()
            if (downZone != null) registerSingleTap(state, downZone, timeMs)
            return
        }
        val delta = deltaForZone(config, zone)
        val accumulated = state.accumulationMs + delta
        state.accumulationMs = accumulated
        state.lastClickTimeMs = timeMs
        state.seekAccumulatedMs = accumulated
        state.phase = PlayerGestureUiState.Phase.ACCUMULATING
        effects += PlayerGestureEffect.SeekBy(delta, accumulated)
        effects += PlayerGestureEffect.HapticTick
    }

    /** 全区域登记待定单击：等待单击判定延迟后再生效，同时赋予本次点击双击资格。 */
    private fun registerSingleTap(
        state: PlayerGestureState,
        zone: PlayerGestureZone,
        timeMs: Long,
    ) {
        state.lastTapZone = zone
        state.lastTapUpTimeMs = timeMs
        state.doubleTapEligible = true
        state.pendingTapDeadlineMs = timeMs + PlayerGestureTuning.SINGLE_TAP_DECISION_DELAY_MS
        state.phase = PlayerGestureUiState.Phase.PENDING_TAP
    }

    private fun resolveDoubleTap(
        state: PlayerGestureState,
        config: PlayerGestureConfig,
        zone: PlayerGestureZone,
        timeMs: Long,
        effects: MutableList<PlayerGestureEffect>,
    ) {
        if (zone != PlayerGestureZone.CENTER) {
            resolveSideDoubleTap(state, config, zone, timeMs, effects)
            return
        }
        state.clearLastTap()
        state.settleToRest()
        effects += PlayerGestureEffect.TogglePlayPause
    }

    private fun resolveSideDoubleTap(
        state: PlayerGestureState,
        config: PlayerGestureConfig,
        zone: PlayerGestureZone,
        timeMs: Long,
        effects: MutableList<PlayerGestureEffect>,
    ) {
        state.clearLastTap()
        if (!config.doubleTapSeekEnabled) {
            registerSingleTap(state, zone, timeMs)
            return
        }
        val delta = deltaForZone(config, zone)
        state.accumulationZone = zone
        state.accumulationMs = delta
        state.lastClickTimeMs = timeMs
        state.seekAccumulatedMs = delta
        state.phase = PlayerGestureUiState.Phase.ACCUMULATING
        effects += PlayerGestureEffect.SeekBy(delta, delta)
        effects += PlayerGestureEffect.HapticTick
    }

    private fun deltaForZone(config: PlayerGestureConfig, zone: PlayerGestureZone): Long = if (zone == PlayerGestureZone.LEFT) -config.doubleTapBackwardStepMs else config.doubleTapForwardStepMs
}
