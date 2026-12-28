module: test/ui/history/
level: L2
parent: ../CLAUDE.md
members:
  HistoryEntryActionsTest.kt: 历史进度快捷操作纯规则测试：片尾阈值与归零已播完、菜单启用禁用、进度分组、统计摘要归一化（4 个用例）
  HistoryDateLabelTest.kt: 历史日期结构化标签与中英文格式测试（今天/昨天/月日/跨年/闰年/未知/午夜边界/时区差异与资源一致性，7 个用例）
  HistoryTagFilterTest.kt: 历史标签筛选纯规则测试：null 不筛选/空集全不匹配、保序、叠加筛选、无关联对与标签删除回落（7 个用例）
  HistoryPlaylistExportTest.kt: 历史 M3U 导出纯函数测试（展示顺序映射、标题回退、URI 过滤、空列表、默认当前时间与默认时区、MIME/M3U 输出与资源一致性，8 个用例）
  HistoryTextResourcesTest.kt: 历史文案资源解析测试（Robolectric 应用 Context 下无参字符串、带参字符串、带参与无参复数资源解析且不残留占位符，1 个用例）
  HistoryDateHeaderUiTest.kt: 日期分组标题 Robolectric + Compose UI 测试（普通字体倍率单行布局与 1.5× 大字号条数下移布局均渲染日期文案、条数复数文本与 heading 语义，2 个用例）
  HistoryViewModelTestSupport.kt: 历史 ViewModel 测试共享夹具（HistoryViewModelTestSupport 基类共享默认 StandardTestDispatcher 的 MainDispatcherRule、Fixture/FixtureConfig/TestHistoryTexts、FailingFolderDao/FailingTagDao/ControllableMediaItemDao 失败注入、TestScope.withFixture 内存 Room 装配与 backgroundScope 子作用域收集器、先停收集器再等待取消且最后关库的收尾顺序、awaitReady/awaitError/awaitOffer/awaitNotice 的 StateFlow.first 真实时间等待与 testString/testQuantity 文案替身）
  HistoryViewModelTest.kt: 历史 ViewModel 成功路径与撤销单测（注入 computationDispatcher 断言派生链调度、初始 Loading 与统计、类型/收藏/未看完/标签筛选及删除回落、收藏成功提示、标记已播完与时长未知提示、重置进度与撤销恢复、清空历史重置筛选并可整体撤销恢复（含隐藏条目与标签关联保留）、SavedStateHandle 筛选与标签持久化恢复，7 个用例）
  HistoryViewModelFailureTest.kt: 历史 ViewModel 失败回滚与边界单测（Ready 默认构造统计、历史/文件夹流失败转 Error 与 retryLoad 重订阅、retryLoad 重启标签摘要与标签关联流、重置进度与清空历史写库失败回滚提示、隐藏流观察失败回退 0、根目录位置判定、移出历史与撤销恢复及缺失/写库失败回滚提示、隐藏条目逐条独立撤销与失败回滚、SavedStateHandle 未知筛选名回落、Ready.hiddenCount 统计隐藏且 lastPlayedAt 大于 0 条目并忽略未播放隐藏条目与清空后归零、工厂缺少 OneFrameApplication 报错，12 个用例）
  HistoryRowLayoutPolicyTest.kt: 历史页迁移共享 MediaListRow/MediaRowStackPolicy、保留历史菜单/进度/星标插槽，以及进度条与单行副标题文案合入缩略图与副标题且不再使用独立进度块的源码门禁（3 个用例）
  HistoryUxRegressionTest.kt: 历史头部移入 LazyColumn、可逆操作去除确认弹窗直接执行并由全局撤销兜底、行菜单拆分移出历史与重置观看进度及新图标语义、HistoryMenuItemTone 语气枚举与 AppIconButton hint、日期分组标题 AppTextStyles.heading 与 caption 计数及 heading 语义与大字号条数下移独占一行、全部历史被隐藏空态（仅统计隐藏且已播放条目）与 onOpenHidden 跳转隐藏媒体页、顶栏清空改为 AppButton Neutral 中性文字按钮、导出为 AppButton Ghost accent 文字按钮且导出经全局提示、历史页使用 undoRepository.perform 与全局提示无私有 Snackbar 通道、错误态采用 EmptyState 默认中性样式与 appDesignPalette、空态唯一救援按钮统一 AppButton、筛选行 FlowRow 换行及中英资源键源码门禁（9 个用例）
  HistoryMinuteRefreshTest.kt: 整分钟刷新纯规则测试（下一整分钟等待与最低 1 秒等待边界、仅分钟桶变化触发刷新）与 HistoryScreen 生命周期感知定时器、entries 变化不重置 nowMs 源码门禁（3 个用例）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
