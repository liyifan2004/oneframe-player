module: test/ui/tags/
level: L2
parent: ../CLAUDE.md
members:
  TagsUndoRestartTest.kt: 标签删除撤销持久化集成测试（真实 Room + UndoRepository 删除标签后新建 UndoRepository 模拟进程重启仍可撤销并恢复标签行与全部媒体关联，1 个用例）
  TagsScreenStructureTest.kt: 标签页源码门禁与消息映射测试（删除标签不弹确认直接执行且无确认资源/无 DeleteTagDialog、合并标签弹窗正文限高垂直滚动 + imePadding、标签行编辑与删除相邻 48dp 图标按钮保持 AppSpacing.controlGap 间距、命中数与合并目标标签媒体计数等宽数字、创建/编辑错误统一 AppOutlinedTextField errorMessage 错误槽与错误态 polite liveRegion、标签行删除图标常态 textSecondary、删除直接执行并经全局提示通道投递唯一 id 且页面无撤销接线、标签消息到全局提示的危险语气与无动作映射、弹窗保留 AppAlertDialog 默认外观且不使用 legacy appColors、首焦与 LifecycleResume 不因输入模式翻转重跑、旋转后弹窗焦点归还回退页面持久锚点、首焦仅验证成功才记录 lastRequestedKey、新建输入行顶对齐与默认 48dp 按钮高度、EditTagDialog 经 DialogFocusManagerHolder 使用弹窗窗口焦点管理器，13 个用例）
  TagsComponentsTest.kt: TagsComponents 展示组件 Robolectric + Compose UI 行为测试（TagsSearchField 清除按钮说明与长按 tooltip 等于 tags_clear_search 并回调清除、TagRow 编辑按钮说明与长按 tooltip 等于带标签名格式化资源并回调携带 FocusRequester、删除按钮说明与 tooltip 并直接回调 onDelete、标签名与复数媒体数渲染、禁用态不触发回调、TagsSearchEmptyState 渲染说明并回调清除、TagsError/TagsMessage 全部文案本地化渲染，8 个用例）
  TagsFeedbackTest.kt: TagsFeedback 纯 JVM 单测（TagsMessage 两种失败消息 NotFound/DeleteFailed 经 tagsMessageNotice 映射为对应错误资源、DANGER 语气且不带动作，TagWriteResult/TagMergeError/TagNameError 到 TagsError 全部分支映射，3 个用例）
  TagsViewModelTest.kt: TagsViewModel JVM 单测（标签自然序与搜索过滤、加载失败转 Error 与 retryLoad 重订阅、创建校验/重名/异常与 busy 防重、重命名错误只走回调、删除成功不发页面消息与不存在/写库失败消息、合并参数校验内联回调与成功不发页面消息、合并 Failure 与写库异常只走回调不发页面消息、夹具结束取消收集器与 viewModelScope 并等待完成，11 个用例）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
