module: test/ui/tags/
level: L2
parent: ../CLAUDE.md
members:
  TagsScreenStructureTest.kt: 标签页源码门禁与消息映射测试（合并标签弹窗正文限高垂直滚动 + imePadding、标签行编辑与删除相邻 48dp 图标按钮保持 AppSpacing.controlGap 间距、命中数与合并目标标签媒体计数等宽数字、创建/编辑错误统一 AppOutlinedTextField errorMessage 错误槽与错误态 polite liveRegion、标签行删除图标常态 textSecondary 仅确认弹窗保留 appDesignPalette.danger 危险色、删除确认显示关联媒体数与经全局提示通道投递唯一 id 撤销动作、标签消息到全局提示的语气/撤销动作映射、弹窗保留 AppAlertDialog 默认外观且不使用 legacy appColors、首焦与 LifecycleResume 不因输入模式翻转重跑、旋转后弹窗焦点归还回退页面持久锚点、首焦仅验证成功才记录 lastRequestedKey、新建输入行顶对齐与默认 48dp 按钮高度、EditTagDialog 经 DialogFocusManagerHolder 使用弹窗窗口焦点管理器，13 个用例）
  TagsComponentsTest.kt: TagsComponents 展示组件 Robolectric + Compose UI 行为测试（TagsSearchField 清除按钮说明与长按 tooltip 等于 tags_clear_search 并回调清除、TagRow 编辑与删除按钮说明与长按 tooltip 等于带标签名格式化资源并回调携带 FocusRequester、标签名与复数媒体数渲染、禁用态不触发回调，6 个用例）
  TagsViewModelTest.kt: TagsViewModel JVM 单测（标签自然序与搜索过滤、加载失败转 Error 与 retryLoad 重订阅、创建校验/重名/异常与 busy 防重、重命名/删除消息、按 deleteId 定向撤销删除并恢复关联及失败保留快照、合并校验与成功消息、连续合并按 mergeId 定向撤销，10 个用例）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
