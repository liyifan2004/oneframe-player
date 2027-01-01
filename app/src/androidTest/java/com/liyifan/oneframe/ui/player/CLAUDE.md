module: androidTest/ui/player/
level: L2
parent: ../CLAUDE.md
members:
  PlayerSheetsTest.kt: 播放设置面板倍速范围与保持音高、面板内媒体工具与回调、音量弹层刻度尺标签跳值与软件增益提示/关闭、定时弹层选中与关闭定时、播放队列弹层条目/循环/移除/撤销、视频逐帧按钮与顶栏两行元数据（去扩展名文件名 + 含已导入文件夹名的完整路径，根目录文件也显示路径）仪器测试
  PlayerFeedbackTest.kt: 手势反馈集成仪器测试（长按显示 2.0× 临时倍速 HUD 松手隐藏、逐秒位移进入暂停播放且松手恢复、进入前已暂停保持暂停，3 个用例）
  PlayerAudioLayoutTest.kt: ComponentActivity 宿主下 AudioPlayerLayout 竖屏整体顺序与居中、横屏左右分布、隐藏控制层插槽移除仪器测试
  PlayerGestureHostStepSeekTest.kt: 逐秒位移宿主接线仪器测试（进入暂停与松手恢复、进入前已暂停保持暂停、取消/第二指/关闭开关/组合销毁四条退出路径恢复播放、位移期间位置不前进，7 个用例）
  PlayerRotationSurfaceContinuityTest.kt: 旋转过渡表面连续性仪器测试（容器竖横翻转时 PlayerView 实例与回调不重建、playWhenReady 与 currentPosition 连续、无重新 prepare/seek、过渡期间无 0 尺寸布局帧，1 个用例）
  PlaybackQueueHandoffInstrumentedTest.kt: 整目录混合队列交接仪器测试（handoff 顺序与起始索引、跨音视频切换、一次性消费回退兄弟队列、缺失 id 跳过与当前项回退）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
