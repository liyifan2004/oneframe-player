module: test/ui/search/
level: L2
parent: ../CLAUDE.md
members:
  SearchPersistenceStoreTest.kt: 搜索历史与会话 SharedPreferences 存储纯 JVM 测试（内存假偏好后端驱动真实 Store：历史编码往返与清空、缺失或空白查询返回空会话、完整会话往返与移除可选字段、非法枚举与负标签 id 回退默认、仅查询键时可选字段回退默认，5 个用例）
  SearchRowLayoutPolicyTest.kt: 搜索结果迁移共享 MediaListRow/MediaRowStackPolicy/HighlightedText、顶栏复用共享 AppSortMenu、最近搜索行共享焦点环/语义/TAP 触觉与 DeleteOutline 删除按钮、顶栏横向安全区与 micro 等宽计数、筛选芯片 8dp 间距、空库主按钮导入路由接线、收藏星标/成功失败消息映射与错误态中性 EmptyState、隐藏空态跳转门禁（8 个用例）
  SearchFocusGateTest.kt: 搜索页焦点门禁（lastRequestedKey、实际焦点状态、requestFocusVerified 重试与 moveFocus 兜底、LifecycleResume 补焦、clearQueryAndFocusInput 统一入口、首次组合消费 autoFocusHandled、输入模式翻转不重跑首焦/补焦、返回清会话、一次性消息经全局提示 AppNotice 投递且无页面 Snackbar、空库导入直达、多按钮空态全宽等宽与 PredictiveBackHandler 返回，8 个用例）
  SearchViewModelTest.kt: 搜索 ViewModel 单测（主调度器为 StandardTestDispatcher 且经 runSearchTest 在 runTest 运行、注入共享 testScheduler 的 UnconfinedTestDispatcher，收尾先取消 backgroundScope 并对全部已构造视图模型调用 cancelViewModelScopeAndJoin：离开搜索清理查询/筛选/会话并忽略晚到旧会话、200ms 防抖进入 Loading 且不旁路记历史、显式提交与短查询过滤、筛选排序标签、搜索失败、乐观收藏回滚与成功反馈、隐藏结果经撤销事务捕获前像并移除、库观察检测隐藏条目恢复后重新查询、搜索历史删除重插撤销与清空整表会话内撤销及失效规则、会话恢复与清空、可见结果播放队列顺序、持久化读盘经 ioDispatcher 源码门禁，20 个用例）
  SearchUndoIntegrationTest.kt: Robolectric 内存 Room 撤销接线集成测试（搜索 ViewModel + UndoRepository：隐藏结果捕获 media_items 前像，撤销恢复后库观察重新查询出结果；主调度器为 StandardTestDispatcher、测试体用 runTest、UI collector 挂 backgroundScope，收尾先等待 collector 再等待 viewModelScope 与外部作用域取消完成，1 个用例）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
