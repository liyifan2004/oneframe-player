module: test/testing/
level: L2
parent: ../../../../../../CLAUDE.md
members:
  DebugVariantComposeUiRule.kt: JUnit TestRule，在 release 变体下经 assumeTrue(BuildConfig.DEBUG) 以明确原因跳过 Robolectric + Compose UI 测试，需经 RuleChain 包在 createComposeRule 外层以便在 Activity 启动前判定
  DomainStringsTestRule.kt: 领域文案测试支撑（TestUserFacingStrings 按 DomainStringKey/DomainPluralKey.resourceName 解析 values/strings*.xml 中文资源并按参数格式化，DomainStringsTestRule 测试前注入 UserFacingText 结束后 reset）
  MainDispatcherRule.kt: JUnit TestWatcher 规则，测试前 setMain 为测试调度器（默认 StandardTestDispatcher）并在结束后 resetMain
  FakeMediaStorage.kt: 内存 Fake DAO（FakeImportedFolderDao/FakeMediaItemDao/FakeTagDao/FakeMediaResumeStateDao，支持 isWatchedCompleted、MediaResumeStateFields/MediaBackupUpdate 写回与 updateItem/getByUri）与 makeMediaItem 工厂，支持失败注入（含 insertAllFailureUri）与 Flow 推送，FakeMediaItemDao 对齐 DAO 契约在观察流排除隐藏条目并提供 observeRecentHistory、getRecentHistory 与含隐藏条目的 getHistoryIncludingHidden、searchByPatterns 与 searchIdsByPatterns（8 个 LIKE 模式逐个反解字面量并按多词 AND 子串交集过滤可见条目后按排序投影 id，支持 searchFailure 注入并统计 searchCalls）、observeHiddenCount、observeVisibleTotals、observeVisibleFolderSummaries 聚合投影，FakeImportedFolderDao.runImportTransaction 失败或取消时回滚文件夹与媒体条目快照，FakeMediaResumeStateDao 按 pathKey 读写恢复账本并记录 getByPathKeys 分块与支持读写失败注入，FakeTagDao 提供 getMediaIdsOnlyInSourceTag 返回拥有来源标签而缺少目标标签的媒体 id，供 ViewModel 与数据层单测构造真实 MediaRepository
  FakePlayerBackend.kt: 基于 java.lang.reflect.Proxy 的 Player 替身（记录调用方法名、维护 listener 列表、可配置 availableCommands/currentMediaItem/durationMs，未识别方法按返回类型给零值），供队列适配器与后台播放结束协调器纯 JVM 单测使用
  KotlinSourceScanner.kt: 门禁测试共用词法扫描器（resolveMainJavaDir/kotlinSources/relativePath、保留行号注释剥离 stripComments、注释与字符串遮蔽 maskNonCode、跳过声明的 callBlocks 与 trailingLambdaBlocks、contentDescription 非空与 semantics 块判定、顶层命名参数检测、playerScreenLayoutSource 聚合播放页拆分后的布局源码、folderScreenSource 与 importScreenSource 聚合目录页与导入页拆分后的屏幕源码）
  ViewModelTestTeardown.kt: 视图模型测试收尾基础设施（CoroutineScope.cancelAndJoinScope() 与 ViewModel.cancelViewModelScopeAndJoin()：先取消再等待取消完成，避免残留协程在主调度器重置后污染后续测试）
  TestCoroutineHygieneGateTest.kt: 单元测试协程卫生门禁（禁止直接 viewModelScope.cancel()；含 viewModelStore.clear() 或构造视图模型的测试必须调用 cancelViewModelScopeAndJoin()；禁止用 Unconfined 调度器作 Main，4 个用例）
  KotlinSourceScannerTest.kt: 扫描器正反例自测（行注释/嵌套块注释/字符串保留、遮蔽长度与括号、字符串内括号与尾随 lambda 调用块、空描述/null/空白字符串判定、semantics 块与顶层命名参数）
  HintGateAnalyzer.kt: 图标说明门禁分析器（具名图标组件 hint/tooltip/clearHint 与 AppTooltip label 收集、R.string 与字面量非空校验、局部 val 与函数参数调用方追踪、clickable 承载无文字图标入口及包装组件调用扫描，含 values* 字符串资源解析）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
