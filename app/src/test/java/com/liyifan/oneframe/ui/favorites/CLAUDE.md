module: test/ui/favorites/
level: L2
parent: ../CLAUDE.md
members:
  FavoritesPlayOrderTest.kt: 收藏页播放顺序测试（分组展平保序、空列表、过滤非正 id、顺序去重与注入随机源洗牌，5 个用例）
  FavoritesPlaylistExportTest.kt: 收藏 M3U 导出纯函数测试（分组展平顺序、标题回退、URI 过滤、MIME 与 M3U 输出集成，5 个用例）
  FavoritesTextResourcesTest.kt: 收藏文案资源解析测试（Robolectric 应用 Context 下无参字符串、带参字符串、带参与无参复数资源解析且不残留占位符，1 个用例）
  FavoritesComponentsUiTest.kt: 收藏组件 Robolectric + Compose UI 测试（筛选行计数芯片与点击回调、分组列表根与非根位置标题、行点击播放/长按进入多选/菜单取消收藏与隐藏及进入多选、多选态点击长按切换选中、多选操作栏全选/取消收藏所选/播放所选与全选态取消全选文案，4 个用例）
  FavoritesViewModelTestSupport.kt: 收藏 ViewModel 测试共享夹具（FavoritesViewModelTestSupport 基类共享默认 StandardTestDispatcher 的 MainDispatcherRule、Fixture/FixtureConfig/TestFavoritesTexts、FailingFolderDao/FailingTagDao/ControllableMediaItemDao 失败注入、TestScope.withFixture 内存 Room 装配与 backgroundScope 子作用域收集器、先停收集器再等待取消且最后关库的收尾顺序、awaitReady/awaitError/awaitOffer/awaitNotice 的 StateFlow.first 真实时间等待与 testFavoritesString/testFavoritesQuantity 文案替身）
  FavoritesViewModelTest.kt: FavoritesViewModel 成功路径与撤销单测（收藏聚合统计、类型/标签筛选与标签删除回落、排序切换、同值筛选标签排序不写持久化且 tagFilterActive 随选择切换、SavedStateHandle 筛选标签与排序持久化恢复、多条目逐条独立撤销、清除全部收藏含隐藏收藏并可整体撤销与失败回滚、空命中标签保留未筛选收藏总数与结构化根目录判定、注入 computationDispatcher 并断言派生链经其调度、批量取消收藏可撤销，8 个用例）
  FavoritesViewModelFailureTest.kt: FavoritesViewModel 失败回滚与流异常单测（收藏数据流失败转 Error 与 retryLoad 重订阅、retryLoad 重启标签摘要与标签关联流、取消收藏与隐藏经 undoRepository 撤销恢复与失败回滚提示、批量取消收藏失败回滚与重试、工厂缺少 OneFrameApplication 报错，6 个用例）
  FavoritesRowLayoutPolicyTest.kt: 收藏行迁移共享 MediaListRow/MediaRowStackPolicy 与筛选标签去除硬编码中文的源码门禁（2 个用例）
  FavoritesUxRegressionTest.kt: 顶栏队列菜单 PlaylistPlay 触发（与排序箭头区分）与 Download 导出图标保留文字、清除全部直接执行经撤销事务并走全局提示、全部收藏被隐藏空态提示与隐藏媒体入口导航、未就绪重置 lastRequestedKey 并经共享 requestFocusVerified 重试补焦、错误态采用 EmptyState 默认中性样式与 appDesignPalette、空态唯一救援按钮统一 AppButton、筛选行 FlowRow 换行与收藏复用共享排序/队列菜单及全局提示源码门禁（8 个用例）
  FavoritesBatchSelectionTest.kt: 收藏批量操作纯规则与源码门禁（toggleFavoriteSelection 保持顺序、buildSelectedFavoritePlayOrder 按可见顺序并忽略不可见选中、批量取消收藏撤销摘要资源与 ViewModel perform 事务、收藏多选 UI/FlowRow 不横向滚动/48dp/读屏语义/MediaListRow 内置长按 SELECT 触觉与选中态/AppIconButton hint、退出多选焦点归还与操作栏遮挡高度上报、danger AppButton 取消收藏所选与 SELECT 全选复选框及选择/取消选择标签切换，6 个用例）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
