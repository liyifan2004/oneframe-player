module: test/ui/player/gesture/
level: L2
parent: ../CLAUDE.md
members:
  PlayerGestureTestDriver.kt: 单元测试事件驱动封装（down/move/up/advance/cancel/tap/doubleTap/longPressEnter），默认 300px 宽、密度 1、touchSlop 16px
  PlayerGestureZoneTest.kt: 三区三等分判定、竖横屏宽度换算、越界坐标与非法输入回退测试
  PlayerGestureMathTest.kt: 不倒退进入倍率、48dp 档位向零截断、0.5 吸附与 0.5–4.0 夹取、加速间隔表、契约默认常量与引擎初始态测试
  PlayerGestureTapTest.kt: 左右单击 200ms 延迟、中区即时单击、200ms 内第二按取消、左右双击默认/配置步长与触觉、中区双击播放暂停、600ms 序列边界与指针跟踪测试
  PlayerGestureAccumulationTest.kt: 同区点击累加与 HUD 累计、右区前进累加、1.2s 边界与过期重置、换区/长按/滑动退出、中区不累加、关闭双击、超窗按压回退单击测试
  PlayerGestureStepSeekTest.kt: 单击后长按逐秒位移 0.5→0.3→0.2→0.15→0.12→0.10s 加速封顶、左右方向、单次 Advance 补发、到期抬起、600ms 边界与换区/中区/关闭开关分流、步进中移动忽略测试
  PlayerGestureSpeedTest.kt: 250ms 长按进入默认 2.0× 与松手退出、左右区进入、不倒退、48dp 档位吸附触觉、0.5–4.0 夹取无多余触觉、密度换算、12dp 死区、微移/竖向忽略与上划取消测试
  PlayerGestureSpeedLockTest.kt: 下划 0.5s 圆环填充与锁定确认触觉、回死区与横向切换归零、常驻锁定保持、胶囊释放一次、锁定后再长按重新调速的松手恢复/上划取消/再锁定/低锁定不倒退测试
  PlayerGestureDragTest.kt: touchSlop 后横向进度拖动与提交、关闭横向不回落纵向、左亮度/右音量/中区无响应、未越阈值保持单击、第二指与系统取消回滚拖动/竖向/倍速、取消清理步进与累加测试
  PlayerGestureSwitchAndResetTest.kt: 运行中关闭横向/双击/步进/长按倍速的效果与状态清理、配置与尺寸热更新、reset 取消进行中手势与释放锁定、重置清理步进/累加/待定单击测试
protocol: 变更时更新此头部，然后检查 CLAUDE.md
