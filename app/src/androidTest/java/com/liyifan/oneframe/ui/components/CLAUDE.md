module: androidTest/ui/components/
level: L2
parent: ../CLAUDE.md
members:
  AppAlertDialogSwipeTest.kt: AppAlertDialog 真实手势仪器测试（真实文本框内横向拖选/拖动光标不关闭、SelectionContainer 长按拖选不关闭、卡片空白处上滑超过阈值在退出动画结束后回调一次关闭，3 个用例，断言仅用回调计数与虚拟主时钟推进）
  PlayerSeekBarTest.kt: PlayerSeekBar 仪器测试（拖动显示时间气泡与松手消失、点击跳转分数、大字号 2.0× 下长时长时间气泡随内容加宽不截断）
  PlayerGestureLayerTest.kt: PlayerGestureLayer 仪器测试（三区单击统一 250ms 待定、待定窗口内第二击判双击、单击生效后失去双击资格、双击与同区累加、单击后长按逐秒位移与加速、长按 250ms 临时倍速、横向 48dp 分档、下划锁定圆环与胶囊释放、上划取消、开关禁用与第二指取消，12 个用例）
  PlayerGestureLayerLandscapeTest.kt: 横屏 800×360dp 容器下 PlayerGestureLayer 仪器测试（左右区双击步进、中区双击播放暂停、600ms 序列窗口同区判定，5 个用例）
  PlayerSeekBarRtlTest.kt: RTL 进度条仪器测试（点击/拖动分数 1-x/width 换算、气泡时间、资源化无障碍描述与自定义动作）
  BreadcrumbBarRtlTest.kt: RTL 面包屑仪器测试（层级可见、点击回调路径与当前层级无点击动作）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
