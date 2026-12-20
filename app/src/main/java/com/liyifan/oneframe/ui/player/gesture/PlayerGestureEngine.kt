/*
[INPUT]: 依赖同包 PlayerGestureConfig、PlayerGestureGeometry、PlayerGestureEvent、PlayerGestureEffect、PlayerGestureUiState、PlayerGestureState、PlayerGestureTimerHandlers、PlayerGesturePressHandlers、PlayerGestureSpeedHandlers 与 kotlin.collections 标准库
[OUTPUT]: 导出 PlayerGestureEngine（state、update、dispatch、nextDeadlineMs、releaseLockedSpeed、reset）；update 额外返回关闭开关时产生的恢复效果，reset 在逐秒位移中返回 StepSeekExit
[POS]: ui/player/gesture 的纯 Kotlin 状态机入口。不依赖 Android/Compose/协程/系统时钟，所有时间由事件传入；按事件自动推进到期定时器后分发手势，并返回本次产生的全部效果。update 返回效果是对契约的兼容补充（调用方按语句调用可忽略返回值）；逐秒位移进入发 StepSeekEnter，Up/Cancel/第二指/关闭开关/reset 离开时发 StepSeekExit。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player.gesture

class PlayerGestureEngine(
    private var config: PlayerGestureConfig,
    private var geometry: PlayerGestureGeometry,
) {
    private val session = PlayerGestureState()

    val state: PlayerGestureUiState
        get() = session.snapshot()

    /** 更新开关、步长、倍速或画面尺寸；运行中关闭某手势会干净退出并返回需下发的恢复效果。 */
    fun update(config: PlayerGestureConfig, geometry: PlayerGestureGeometry): List<PlayerGestureEffect> {
        this.config = config
        this.geometry = geometry
        val effects = mutableListOf<PlayerGestureEffect>()
        val disablingDrag = !config.horizontalSeekEnabled && session.phase == PlayerGestureUiState.Phase.DRAG_SEEK
        if (disablingDrag) {
            effects += PlayerGestureEffect.DragSeekCancel
            markDisabledGesture(session)
        }
        val disablingAccumulation = !config.doubleTapSeekEnabled &&
            session.phase == PlayerGestureUiState.Phase.ACCUMULATING
        if (disablingAccumulation) {
            session.clearAccumulation()
            markDisabledGesture(session)
        }
        val disablingStepSeek = !config.stepSeekEnabled && session.phase == PlayerGestureUiState.Phase.STEP_SEEK
        if (disablingStepSeek) {
            session.seekAccumulatedMs = 0L
            session.stepTickCount = 0
            effects += PlayerGestureEffect.StepSeekExit
            markDisabledGesture(session)
        }
        if (!config.longPressSpeedEnabled) {
            PlayerGestureSpeedHandlers.onLongPressSpeedDisabled(session, effects)
        }
        return effects
    }

    /** 分发单个输入事件；先推进到事件时刻的到期定时器，再处理事件本身。 */
    fun dispatch(event: PlayerGestureEvent): List<PlayerGestureEffect> {
        val effects = mutableListOf<PlayerGestureEffect>()
        when (event) {
            is PlayerGestureEvent.Down -> {
                advanceTo(event.timeMs, effects)
                PlayerGesturePressHandlers.handleDown(session, config, geometry, event, effects)
            }
            is PlayerGestureEvent.Move -> {
                advanceTo(event.timeMs, effects)
                PlayerGesturePressHandlers.handleMove(session, config, geometry, event, effects)
            }
            is PlayerGestureEvent.Up -> {
                advanceTo(event.timeMs, effects)
                PlayerGesturePressHandlers.handleUp(session, config, event.timeMs, effects)
            }
            PlayerGestureEvent.Cancel -> PlayerGesturePressHandlers.handleCancel(session, effects)
            is PlayerGestureEvent.Advance -> advanceTo(event.timeMs, effects)
        }
        return effects
    }

    /** 下一次需要 Advance 的时刻；null 表示当前无需定时。 */
    fun nextDeadlineMs(): Long? = PlayerGestureTimerHandlers.nextDeadlineMs(session)

    /** 常驻倍速胶囊点击释放锁定倍速；无锁定倍速时不产生效果。 */
    fun releaseLockedSpeed(): List<PlayerGestureEffect> {
        if (session.lockedSpeed == null) return emptyList()
        session.lockedSpeed = null
        if (session.pointerDown) {
            session.pressIgnored = true
            session.clearPointer()
        }
        session.settleToRest()
        return listOf(PlayerGestureEffect.LockedSpeedReleased)
    }

    /** 离开页面等重置：取消进行中的拖动/调节/临时倍速并释放锁定倍速，清空全部临时状态。 */
    fun reset(): List<PlayerGestureEffect> {
        val effects = mutableListOf<PlayerGestureEffect>()
        when (session.phase) {
            PlayerGestureUiState.Phase.STEP_SEEK -> effects += PlayerGestureEffect.StepSeekExit
            PlayerGestureUiState.Phase.DRAG_SEEK -> effects += PlayerGestureEffect.DragSeekCancel
            PlayerGestureUiState.Phase.VERTICAL_ADJUST -> effects += PlayerGestureEffect.VerticalAdjustCancel
            PlayerGestureUiState.Phase.SPEED_ADJUST -> effects += PlayerGestureEffect.TemporarySpeedCancel
            else -> Unit
        }
        if (session.lockedSpeed != null) effects += PlayerGestureEffect.LockedSpeedReleased
        session.resetAll()
        return effects
    }

    private fun advanceTo(timeMs: Long, effects: MutableList<PlayerGestureEffect>) {
        PlayerGestureTimerHandlers.advanceTo(session, config, timeMs, effects)
    }

    private fun markDisabledGesture(state: PlayerGestureState) {
        if (state.pointerDown) {
            state.pressIgnored = true
            state.clearPointer()
        }
        state.settleToRest()
    }
}
