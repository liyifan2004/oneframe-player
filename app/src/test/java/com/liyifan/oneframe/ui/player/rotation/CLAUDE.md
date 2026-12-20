module: test/ui/player/rotation/
level: L2
parent: ../CLAUDE.md
members:
  PlayerRotationTransitionTest.kt: 旋转连续过渡 Robolectric + Compose 行为测试（首次布局、翻转首帧旧尺寸并弹性收敛与居中、过渡结束单次回调与 400–600ms 时长、enabled=false 立即到位、非翻转尺寸变化不动画、过渡中关闭立即到位、中途反向翻转连续且仅回调一次，6 个用例）
  MainActivityRotationConfigTest.kt: MainActivity 旋转不重建验证（PackageManager 读取清单断言 orientation/screenSize/screenLayout/keyboardHidden 四项 configChanges 齐备，并经 Robolectric ActivityController.configurationChange 证明竖横配置变化时 Activity 实例不变）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
