/*
[INPUT]: 不依赖任何模块，仅使用 Kotlin 标准库
[OUTPUT]: 导出 InteractionTiming（PressRepeatDelayMs 350、PressRepeatIntervalMs 150、SpeedStepRepeatDelayMs 400、SpeedStepRepeatInitialIntervalMs 120、SpeedStepRepeatMinIntervalMs 40、SpeedStepRepeatDecrementMs 12、HudVisibleMs 1100、ControlsAutoHideMs 5000、UpdateBannerAutoDismissMs 5000、LockAutoHideMs 3000、SheetFocusReturnDelayMs 240、GestureHintDurationMs 4000、SeekUndoVisibleMs 4000、SheetInitialFocusRetryDelayMs 120、TrackSwitchConfirmDelayMs 1200、FocusRetryDelayMs 80、SeekPreviewDebounceMs 12、ProgressSnapshotIntervalMs 200、SheetDismissPollIntervalMs 16、GestureGuideResetNoticeMs 2000）
[POS]: domain 层的交互停留、重试与轮询时序纯常量真相源。PlayerControlMath 的步长键长按延迟/间隔、播放器 HUD 停留、控制层收起、锁层隐藏、更新提示横幅自动收起、弹层焦点重试/归还、手势提示停留、轨道切换确认回滚、播放器焦点重试、帧预览防抖、进度快照与弹层退场轮询、播放设置面板重置手势引导内联提示停留统一引用本对象，不引入 Android 依赖。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

object InteractionTiming {
    /** 步长键长按：按下后进入连续跳转前的等待毫秒数。 */
    const val PressRepeatDelayMs: Long = 350L

    /** 步长键长按：连续跳转相邻两次的间隔毫秒数。 */
    const val PressRepeatIntervalMs: Long = 150L

    /** 倍速微调键长按：按下后进入连续调整前的等待毫秒数。 */
    const val SpeedStepRepeatDelayMs: Long = 400L

    /** 倍速微调键长按：首次连续调整的间隔毫秒数。 */
    const val SpeedStepRepeatInitialIntervalMs: Long = 120L

    /** 倍速微调键长按：连续调整加速后的最短间隔毫秒数。 */
    const val SpeedStepRepeatMinIntervalMs: Long = 40L

    /** 倍速微调键长按：每重复一次间隔缩短的毫秒数。 */
    const val SpeedStepRepeatDecrementMs: Long = 12L

    /** 播放器 HUD 反馈停留时长（毫秒）。 */
    const val HudVisibleMs: Long = 1_100L

    /** 播放器控制层无操作自动隐藏时长（毫秒）。 */
    const val ControlsAutoHideMs: Long = 5_000L

    /** 全局更新提示横幅无操作自动收起时长（毫秒）。 */
    const val UpdateBannerAutoDismissMs: Long = 5_000L

    /** 锁定浮层自动隐藏时长（毫秒）。 */
    const val LockAutoHideMs: Long = 3_000L

    /** 弹层关闭后归还触发焦点的等待时长（毫秒），确保弹层窗口完全退场。 */
    const val SheetFocusReturnDelayMs: Long = 240L

    /** 首次手势提示自动消失前停留时长（毫秒）。 */
    const val GestureHintDurationMs: Long = 4_000L

    /** 播放页手势改变进度后的撤销入口无操作自动消失时长（毫秒）。 */
    const val SeekUndoVisibleMs: Long = 4_000L

    /** 弹层打开后首次焦点定位失败时的重试等待时长（毫秒）。 */
    const val SheetInitialFocusRetryDelayMs: Long = 120L

    /** 音轨/字幕切换乐观选中等待确认时长（毫秒），超时未确认回滚。 */
    const val TrackSwitchConfirmDelayMs: Long = 1_200L

    /** 播放器焦点请求首次失败后的重试等待时长（毫秒）。 */
    const val FocusRetryDelayMs: Long = 80L

    /** 进度条拖动帧预览按最新位置加载前的防抖时长（毫秒）。 */
    const val SeekPreviewDebounceMs: Long = 12L

    /** 播放进度快照与节流落盘的轮询间隔（毫秒）。 */
    const val ProgressSnapshotIntervalMs: Long = 200L

    /** 等待旧弹层退场时轮询可见状态的间隔（毫秒）。 */
    const val SheetDismissPollIntervalMs: Long = 16L

    /** 播放设置面板重置手势引导后内联提示的停留时长（毫秒）。 */
    const val GestureGuideResetNoticeMs: Long = 2_000L
}
