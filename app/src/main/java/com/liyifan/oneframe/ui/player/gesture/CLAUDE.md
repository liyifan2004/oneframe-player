module: ui/player/gesture/
level: L2
parent: ../CLAUDE.md
members:
  PlayerGestureConfig.kt: 引擎配置数据类（horizontalSeekEnabled、doubleTapSeekEnabled、stepSeekEnabled、longPressSpeedEnabled、doubleTapForwardStepMs、doubleTapBackwardStepMs、longPressSpeed、currentSpeed），默认值取自 PlayerGestureTuning
  PlayerGestureEffect.kt: 输出效果密封接口与嵌套类型（ToggleControls、TogglePlayPause、SeekBy、StepSeekEnter/Exit、TemporarySpeedEnter/Change/Exit/Cancel/Locked、LockedSpeedReleased、DragSeekStart/Move/Commit/Cancel、VerticalAdjustStart/Move/End/Cancel、HapticTick、HapticSelect、HapticPress）
  PlayerGestureEngine.kt: 状态机入口类，暴露 state、update（返回关闭开关产生的恢复效果）、dispatch、nextDeadlineMs、releaseLockedSpeed、reset；事件分发前先推进到事件时刻的定时器
  PlayerGestureEvent.kt: 输入事件密封接口与嵌套类型（Down、Move、Up、Cancel、Advance），时间均为调用方单调时钟毫秒
  PlayerGestureGeometry.kt: 尺寸数据类（widthPx、density、touchSlopPx）
  PlayerGesturePressHandlers.kt: 指针按压路由，主指针按下发出 HapticPress 并取消待定单击，登记区域与双击/序列/累加候选，越过 touchSlop 后分流横向拖动或左亮度/右音量竖向调节，抬起结算点击或提交，取消与第二指回滚当前手势且不触发 HapticPress
  PlayerGestureSpeedHandlers.kt: 临时倍速与锁定处理，12dp 死区外按增量方向分流横向调速、向下 0.5s 圆环锁定与向上取消，松手未锁定恢复进入前倍速，开关关闭时清理并发出恢复效果
  PlayerGestureSpeedMath.kt: 临时倍速纯计算（entrySpeed 恒取长按倍速设定值并夹在 0.5–4.0、slotsForDx 向零截断、adjustedSpeed 按 0.5 档位吸附与夹取）
  PlayerGestureState.kt: internal 可变会话状态容器（相位、指针按压与序列追踪、待定单击截止时刻 pendingTapDeadlineMs、双击资格 doubleTapEligible、双击第二击候选 doubleTapCandidate、累加、逐秒节拍、倍速与锁定字段），含 settleToRest、clearPointer、clearLastTap、clearAccumulation、resetAll 与 snapshot
  PlayerGestureTapHandlers.kt: 点击规则（全区域单击登记为 250ms 待定显隐；待定窗口内同区第二击判双击：中区播放暂停、左右位移并进入 1.2s 累加窗口；单击生效后失去双击资格但保留 600ms 序列窗口；累加点击与超窗回退）
  PlayerGestureTimerHandlers.kt: 时间推进与 nextDeadlineMs，按到期顺序结算待定单击显隐（发出 ToggleControls 并清除双击资格）、250ms 长按分流（逐秒位移或临时倍速）、逐秒加速节拍、累加窗口过期与锁定完成
  PlayerGestureTuning.kt: 唯一数值常量表（三区、250/600/250/1200ms 判定、500→300→200→150→120→100ms 加速序列、12dp 死区、48dp 档位、0.5–4.0 倍速、500ms 锁定、默认步长与倍速）
  PlayerGestureUiState.kt: 只读界面状态数据类（含 lockDownActive 锁定圆环填充标志）与嵌套 Phase 枚举（IDLE、PENDING_TAP、STEP_SEEK、ACCUMULATING、SPEED_ADJUST、SPEED_LOCKED、DRAG_SEEK、VERTICAL_ADJUST）
  PlayerGestureZone.kt: 屏幕三区枚举 LEFT/CENTER/RIGHT 与 fromX(x, widthPx) 按当前宽度三等分判区（非正宽度或 NaN 回退中区）
  StepSeekSchedule.kt: 逐秒位移节奏表读取（firstDueDelayMs 与 intervalAfterTick 封顶）
  VerticalAdjustTarget.kt: 竖向拖动目标枚举 BRIGHTNESS/VOLUME
protocol: 变更时更新此头部，然后检查 CLAUDE.md
