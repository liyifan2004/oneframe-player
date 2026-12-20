module: ui/player/rotation/
level: L2
parent: ../CLAUDE.md
members:
  PlayerRotationTransition.kt: 旋转连续过渡基础件（Modifier.playerRotationTransition 监听容器尺寸，竖 ↔ 横翻转且 enabled 时以旧尺寸布局首帧并用与 Motion.medium 同参数、1px 阈值、dampingRatio 1.0 的弹簧连续过渡到新尺寸；过渡期按动画尺寸固定约束测量子内容、居中放置并由外层 clipToBounds 裁剪；首次布局、非翻转尺寸变化与 enabled=false 立即到位，每次落定回调 onTransitionFinished 一次；导出 ROTATION_SPRING 与 isOrientationFlip）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
