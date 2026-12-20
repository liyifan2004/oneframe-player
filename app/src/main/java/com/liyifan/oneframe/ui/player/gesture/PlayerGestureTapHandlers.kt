/*
[INPUT]: 依赖同包 PlayerGestureState、PlayerGestureConfig、PlayerGestureEffect、PlayerGestureUiState、PlayerGestureZone、PlayerGestureTuning
[OUTPUT]: 导出 PlayerGestureTapHandlers（handleQuickTap、cancelPendingToggle、handlePendingToggleFire、accumulate）
[POS]: ui/player/gesture 的点击类手势规则：中区单击立即显隐控件，左/右单次点击延迟 200ms 显隐；同区 600ms 内第二击识别为中区播放暂停或左右区双击位移并进入 1.2s 累加窗口；累加点击与双击位移共用 seekAccumulatedMs。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player.gesture

internal object PlayerGestureTapHandlers {
    /** 手指抬起且未成为长按/滑动时结算为点击：优先累加，其次序列第二击，否则登记单击。 */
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
        if (state.sequenceCandidate) {
            resolveSequenceTap(state, config, zone, timeMs, effects)
            return
        }
        registerSingleTap(state, zone, timeMs, effects)
    }

    /** 取消待判定的左/右单击显隐；若相位仍为 PENDING_TAP 则回到静止态。 */
    fun cancelPendingToggle(state: PlayerGestureState) {
        if (state.pendingToggleDeadlineMs == null) return
        state.pendingToggleDeadlineMs = null
        if (state.phase == PlayerGestureUiState.Phase.PENDING_TAP) state.settleToRest()
    }

    /** 200ms 延迟到期：发出 ToggleControls 并清除待定；若相位仍为 PENDING_TAP 则回到静止态。 */
    fun handlePendingToggleFire(state: PlayerGestureState, effects: MutableList<PlayerGestureEffect>) {
        state.pendingToggleDeadlineMs = null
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
            if (downZone != null) registerSingleTap(state, downZone, timeMs, effects)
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

    private fun registerSingleTap(
        state: PlayerGestureState,
        zone: PlayerGestureZone,
        timeMs: Long,
        effects: MutableList<PlayerGestureEffect>,
    ) {
        state.lastTapZone = zone
        state.lastTapUpTimeMs = timeMs
        if (zone == PlayerGestureZone.CENTER) {
            effects += PlayerGestureEffect.ToggleControls
            state.settleToRest()
            return
        }
        state.pendingToggleDeadlineMs = timeMs + PlayerGestureTuning.TAP_CONTROLS_DELAY_MS
        state.phase = PlayerGestureUiState.Phase.PENDING_TAP
    }

    private fun resolveSequenceTap(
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
            registerSingleTap(state, zone, timeMs, effects)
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
