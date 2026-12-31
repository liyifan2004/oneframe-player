module: ui/search/
level: L2
parent: ../CLAUDE.md
members:
  SearchViewModel.kt: 搜索状态持有者（SearchUiState、SearchPhase、SearchError、SearchMessage、SearchResultItem；注入 computationDispatcher/ioDispatcher，防抖 200ms 查库与内存筛选排序；隐藏搜索结果经 SearchUndoTransaction.perform 捕获 media_items 前像并写 isHidden，撤销与提示由持久化撤销仓库与全局提示宿主承接，库观察检测被隐藏条目恢复后重新查询；搜索历史删除与清空使用内存快照加带 AppNoticeAction 的提示且进程被杀失效，后续新增/删除/清空使旧快照失效；会话持久化与 clearSessionOnLeave 清理；SearchUndoScope/SearchUndoTransaction/SearchUndoSummaryFormatter、SearchUndoDependencies 与 UndoRepositorySearchTransaction；工厂从 OneFrameApplication 容器解析 UndoRepository 并构造按当前应用语言直接解析资源的撤销文案格式化器）
  SearchScreen.kt: 搜索页（SearchMessage.asText 按资源解析消息文案后经 LocalAppNoticeController 投递 AppNotice，历史删除/清空提示携带撤销 AppNoticeAction，隐藏结果由全局撤销提示承接；AppSearchField 搜索框（clearHint 必填、清除回焦、IME/硬件 Enter、触屏自动聚焦、聚焦验证与 LifecycleResume 补焦）；AppTopBar（reserveBannerSpace=false）+ 搜索输入框后挂 AppTopBarBannerReservationSpacer 为全局更新横幅预留占位 + 查询非空 AppSortMenu；最近搜索行 TAP 触觉、DeleteOutline 删除按钮、清空历史为 AppTextButton 默认 accent 可点按文字、直接执行不弹确认；筛选芯片、结果计数 micro 等宽 liveRegion、空态/错误/加载与重试 Replay 图标、宽屏限宽与 safeDrawing 内边距；系统侧滑返回不注册页面内返回处理器，由 NavHost 预测式返回按手势进度驱动转场与出栈并在 SearchViewModel.onCleared 清理会话，顶栏返回按钮仍经 onBack 先清理再出栈；页面级 @Preview）
  SearchFilterControls.kt: 搜索筛选芯片行（FlowRow 换行且横向/纵向间距 8dp，标签下拉 TagFilterChip、类型单选组 selectableGroup、收藏 FilterToggleChip，48dp 触达）
  SearchResults.kt: 搜索结果列表渲染层（SearchResultList 经 MediaRowStackPolicy 计算紧凑标志；SearchResultRow 经共享 MediaListRow 渲染，HighlightedText 高亮、文件名提示与位置标签、Star 收藏星标 inline、AppTextStyles.caption 元信息、当前播放进度徽标 PlaybackProgressBadge「播放到 时间」（不展示已播完标签）、AppIconButton 更多菜单收纳收藏与隐藏，全部使用 appDesignPalette）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
