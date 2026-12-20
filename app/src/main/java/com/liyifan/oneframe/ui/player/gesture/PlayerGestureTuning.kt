/*
[INPUT]: 仅使用 Kotlin 标准库
[OUTPUT]: 导出 PlayerGestureTuning 数值常量表（三区划分、单击判定延迟、序列与累加窗口、逐秒位移加速序列、滑动死区、调速档位与范围、锁定填充时长、默认步长与倍速）
[POS]: ui/player/gesture 的唯一数值常量来源。状态机引擎、速度换算与测试统一读取此对象，禁止散落字面量。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player.gesture

object PlayerGestureTuning {
    /** 画面宽度三等分的份数。 */
    const val ZONE_COUNT: Float = 3f

    /** 全区域单击判定延迟毫秒数：抬起后等待此时长，无第二次点击才生效显示/隐藏控件。 */
    const val SINGLE_TAP_DECISION_DELAY_MS: Long = 250L

    /** 单击后再次按下的序列窗口毫秒数（含边界）。 */
    const val SEQUENCE_WINDOW_MS: Long = 600L

    /** 长按进入阈值毫秒数（含边界）。 */
    const val LONG_PRESS_MS: Long = 250L

    /** 双击累加窗口毫秒数（含边界）。 */
    const val ACCUMULATION_WINDOW_MS: Long = 1_200L

    /** 累加过期定时器相对窗口的 1ms 余量，使恰好 1.2s 仍可累加。 */
    const val ACCUMULATION_EXPIRY_MARGIN_MS: Long = 1L

    /** 逐秒位移每次移动的毫秒数。 */
    const val STEP_SEEK_STEP_MS: Long = 1_000L

    /** 逐秒位移第一次移动距第二次按下的毫秒数。 */
    const val STEP_SEEK_INTERVAL_START_MS: Long = 500L

    /** 逐秒位移第一次移动后的加速间隔毫秒数。 */
    const val STEP_SEEK_INTERVAL_SECOND_MS: Long = 300L

    /** 逐秒位移第二次加速间隔毫秒数。 */
    const val STEP_SEEK_INTERVAL_THIRD_MS: Long = 200L

    /** 逐秒位移第三次加速间隔毫秒数。 */
    const val STEP_SEEK_INTERVAL_FOURTH_MS: Long = 150L

    /** 逐秒位移第四次加速间隔毫秒数。 */
    const val STEP_SEEK_INTERVAL_FIFTH_MS: Long = 120L

    /** 逐秒位移封顶间隔毫秒数。 */
    const val STEP_SEEK_INTERVAL_MAX_SPEED_MS: Long = 100L

    /** 逐秒位移间隔序列：首段 0.5s，随后 0.3s、0.2s、0.15s、0.12s，0.10s 封顶。 */
    val STEP_SEEK_INTERVALS_MS: LongArray = longArrayOf(
        STEP_SEEK_INTERVAL_START_MS,
        STEP_SEEK_INTERVAL_SECOND_MS,
        STEP_SEEK_INTERVAL_THIRD_MS,
        STEP_SEEK_INTERVAL_FOURTH_MS,
        STEP_SEEK_INTERVAL_FIFTH_MS,
        STEP_SEEK_INTERVAL_MAX_SPEED_MS,
    )

    /** 临时倍速态下判定横向调速与竖向锁定/取消的滑动死区（dp）。 */
    const val SLIDE_DEADZONE_DP: Float = 12f

    /** 临时倍速态横向滑动每跨一档的 dp 距离。 */
    const val SPEED_SLOT_DP: Float = 48f

    /** 临时倍速横向滑动每档步长。 */
    const val SPEED_STEP: Float = 0.5f

    /** 临时倍速下限。 */
    const val SPEED_MIN: Float = 0.5f

    /** 临时倍速上限。 */
    const val SPEED_MAX: Float = 4f

    /** 下划锁定圆环从开始到填满的毫秒数。 */
    const val LOCK_FILL_DURATION_MS: Long = 500L

    /** 右区双击默认前进毫秒数。 */
    const val DEFAULT_DOUBLE_TAP_FORWARD_STEP_MS: Long = 10_000L

    /** 左区双击默认后退毫秒数。 */
    const val DEFAULT_DOUBLE_TAP_BACKWARD_STEP_MS: Long = 5_000L

    /** 长按临时倍速默认倍率。 */
    const val DEFAULT_LONG_PRESS_SPEED: Float = 2f

    /** 播放器当前倍速默认值。 */
    const val DEFAULT_CURRENT_SPEED: Float = 1f
}
