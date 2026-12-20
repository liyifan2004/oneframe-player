module: androidTest/ui/player/
level: L2
parent: ../CLAUDE.md
members:
  PlayerSheetsTest.kt: 播放设置面板倍速范围与保持音高、面板内媒体工具与回调、音量弹层预设与关闭、定时弹层选中与关闭定时、播放队列弹层条目/循环/移除/撤销、视频逐帧按钮与顶栏两行元数据（去扩展名文件名 + 完整相对路径）仪器测试
  PlayerFeedbackTest.kt: 手势反馈集成仪器测试（长按显示 2.0× 临时倍速 HUD 松手隐藏、逐秒位移进入暂停播放且松手恢复、进入前已暂停保持暂停，3 个用例）
  PlayerAudioLayoutTest.kt: ComponentActivity 宿主下 AudioPlayerLayout 竖屏整体顺序与居中、横屏左右分布、隐藏控制层插槽移除仪器测试
  PlaybackQueueHandoffInstrumentedTest.kt: 整目录混合队列交接仪器测试（handoff 顺序与起始索引、跨音视频切换、一次性消费回退兄弟队列、缺失 id 跳过与当前项回退）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
