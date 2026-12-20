module: androidTest/system/
level: L2
parent: ../CLAUDE.md
members:
  AppIconManagerInstrumentedTest.kt: 桌面图标三种样式别名互斥切换与恢复默认仪器测试
  SystemComponentsInstrumentedTest.kt: 系统清单与组件集成测试（三个静态快捷方式动作含 CONTINUE_WATCHING、深链与分享意图解析到 MainActivity、PlaybackService 的 MediaSessionService 声明与前台类型、ScreenRecordingService 前台类型与不可导出、磁贴服务权限、挂件接收器不可导出且忽略无令牌切换广播、UiAutomator 先唤醒屏幕、解除锁屏、收起通知栏并关闭其他应用的无响应对话框，再启动目录深链使 MainActivity 进入前台，失败时附带焦点窗口与 logcat 尾部取证）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
