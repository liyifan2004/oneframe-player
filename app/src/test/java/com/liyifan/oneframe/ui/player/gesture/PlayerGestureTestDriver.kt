/*
[INPUT]: 依赖 JUnit 之外的纯 Kotlin 断言辅助；依赖主源码 PlayerGestureEngine、PlayerGestureConfig、PlayerGestureGeometry、PlayerGestureEvent、PlayerGestureEffect、PlayerGestureUiState、PlayerGestureTuning
[OUTPUT]: 导出 PlayerGestureTestDriver（down/move/up/advance/cancel/tap/doubleTap/longPressEnter 与 engine/state 访问）
[POS]: ui/player/gesture 单元测试的薄驱动封装，把事件分发与常见点击/双击/长按序列收敛为短调用，不承载断言。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player.gesture

class PlayerGestureTestDriver(
    config: PlayerGestureConfig = PlayerGestureConfig(),
    val geometry: PlayerGestureGeometry = PlayerGestureGeometry(
        widthPx = 300f,
        density = 1f,
        touchSlopPx = 16f,
    ),
) {
    val engine = PlayerGestureEngine(config, geometry)
    val state: PlayerGestureUiState get() = engine.state

    fun down(x: Float, y: Float, timeMs: Long): List<PlayerGestureEffect> = engine.dispatch(PlayerGestureEvent.Down(x, y, timeMs))

    fun move(x: Float, y: Float, timeMs: Long): List<PlayerGestureEffect> = engine.dispatch(PlayerGestureEvent.Move(x, y, timeMs))

    fun up(timeMs: Long): List<PlayerGestureEffect> = engine.dispatch(PlayerGestureEvent.Up(timeMs))

    fun advance(timeMs: Long): List<PlayerGestureEffect> = engine.dispatch(PlayerGestureEvent.Advance(timeMs))

    fun cancel(): List<PlayerGestureEffect> = engine.dispatch(PlayerGestureEvent.Cancel)

    fun tap(x: Float, y: Float, downMs: Long, upMs: Long): List<PlayerGestureEffect> {
        down(x, y, downMs)
        return up(upMs)
    }

    fun doubleTap(
        x: Float,
        startMs: Long,
        firstHoldMs: Long,
        gapMs: Long,
        secondHoldMs: Long,
    ): List<PlayerGestureEffect> {
        val y = 100f
        val firstUpMs = startMs + firstHoldMs
        val secondDownMs = firstUpMs + gapMs
        val secondUpMs = secondDownMs + secondHoldMs
        down(x, y, startMs)
        up(firstUpMs)
        down(x, y, secondDownMs)
        return up(secondUpMs)
    }

    fun longPressEnter(x: Float, y: Float, downMs: Long): List<PlayerGestureEffect> {
        down(x, y, downMs)
        return advance(downMs + PlayerGestureTuning.LONG_PRESS_MS)
    }
}
