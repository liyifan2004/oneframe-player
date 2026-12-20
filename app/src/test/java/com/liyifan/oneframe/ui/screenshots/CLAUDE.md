module: test/ui/screenshots/
level: L2
parent: ../CLAUDE.md
members:
  GoldenScreenshotTest.kt: Roborazzi + Robolectric golden 截图回归测试（@GraphicsMode(NATIVE) 与 robolectric.graphicsMode=NATIVE，固定 AndroidJUnit4 与 sdk 34，RuleChain 前置假设使普通 testDebugUnitTest 跳过；首页、目录网格、设置概览与音频播放页各覆盖浅色与深色 Zinc 主题 × 宽度 400/600/840dp × 字体倍率 1.0/1.5，搜索页与视频播放控制层 × 三宽度 × 1.0/1.5，音轨与字幕弹层无外挂字幕态与已关联字幕态 × 400dp × 1.0/1.5/2.0，目录空态、首页错误态、首页 RTL 各 × 400dp × 1.0/1.5，输出 72 张 PNG 到 app/src/test/screenshots；截图用 SearchViewModel 与仓库外部作用域注入共享 TestCoroutineScheduler 的 UnconfinedTestDispatcher，用例结束前等待 viewModelScope 与外部作用域取消完成）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
