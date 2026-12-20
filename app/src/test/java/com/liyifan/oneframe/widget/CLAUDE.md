module: test/widget/
level: L2
parent: ../../../../../../../../CLAUDE.md
members:
  WidgetPlaybackSettingsTest.kt: 挂件冷启动播放设置纯映射单测（应用音量与均衡器字段透传、支持语言 zh/en 与扩充语言 ko/pt 保留、语言别名与区域变体归一、空串与不支持语言 xx 转 null、默认设置中性音量/FLAT/全 0/语言 null，6 个用例）
  WidgetThemeStyleTest.kt: 挂件主题纯映射单测（widgetThemeStyle(AppAppearance, systemDark) 遍历三已解析模式 × 三强调色，背景 drawable 映射 light/dark/black 三档，style.appearance 为解析后外观，文字/进度轨对齐新语义 token，图标回退与进度填充对底轨/背景 ≥3:1，SYSTEM 按系统明暗解析且永不进入 BLACK，3 个用例）
  ContinueWatchingWidgetAsyncGateTest.kt: 挂件广播与冷启动主线程 I/O 源码门禁（onReceive 先 goAsync 在 IO 协程校验私有令牌并 finally finish、performToggle 在 IO 读取挂件播放设置且播放动作留在主线程，2 个用例）
  WidgetResizeRefreshTest.kt: 挂件尺寸调整刷新门禁：isCompactWidgetHeight 紧凑高度纯规则边界与 onAppWidgetOptionsChanged 读取新 options 后经 goAsync + 8 秒超时保护刷新对应实例源码门禁（2 个用例）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
