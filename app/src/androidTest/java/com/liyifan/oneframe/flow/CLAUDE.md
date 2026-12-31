module: androidTest/flow/
level: L2
parent: ../CLAUDE.md
members:
  AppPlayerFlowTest.kt: 端到端播放链路仪器测试（ComponentActivity 宿主 + 内存 Room + 真实 ExoPlayer + 生产 AppNavHost：首页→目录→播放器自动播放→暂停/恢复→返回目录→返回首页→进度落盘，2.0× 大字号冒烟）
  JourneyTestSupport.kt: 端到端旅程共享夹具（内存 Room + 真实 ExoPlayer + 隔离设置偏好 + 临时 WAV 与 /storage 外部文件 URI、依赖装配与清理）
  PlayerTransitionFlowTest.kt: 播放页转场端到端仪器测试（生产 MainActivity + 应用容器 + 真实 ExoPlayer：播放开始即设置 REPEAT_MODE_ONE 防止 CI 无 GPU 慢机下 6s 片段播完进入终态，竖屏目录↔视频播放页进入退出回目录且停播、横屏切换后 showPlayerControlsIfHidden 确保控制层可见再等待退全屏按钮、横屏退出先回转竖屏再停播出栈，落定后断言播放器控件层语义清零且根内容几何铺满窗口，超时统一 15_000L；使用 AndroidX Compose Test v2 createAndroidComposeRule（StandardTestDispatcher）排队执行 LaunchedEffect，避免 BoxWithConstraints 测量期间同步触发布局导致 performMeasureAndLayout called during measure layout，2 个用例）
  PlayerTransitionEvidenceTest.kt: G-19 逐帧取证辅助测试（仅 q6Capture=true 运行，冻结 Compose 测试时钟逐帧 screencap 导出起点、竖屏进入/退出 55 帧与横屏退出旋转/折叠 107 帧 PNG 到应用外部 q6frames 目录，转场落定后回到首页再进入目录采集无焦点伪影静止落定帧，超时统一 15_000L；读取 q6Appearance=dark 切换深色主题；assets/q6_transition_clip.mp4 测试视频）
  SystemJourneyTest.kt: 系统入口旅程仪器测试（目录与播放器深链返回首页、搜索快捷方式、空库继续观看快捷方式进入导入（以导入页标题 heading 识别）、无效深链、外部分享音频临时文件进入播放器、未授权导入引导与暂不授权返回）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
