module: test/ui/hidden/
level: L2
parent: ../CLAUDE.md
members:
  HiddenRowLayoutPolicyTest.kt: 隐藏媒体页迁移共享 MediaListRow/MediaRowStackPolicy、保留取消隐藏按钮可访问描述、空态与错误态唯一主救援操作统一 AppPrimaryButton、输入模式翻转不重跑首焦/补焦及仅聚焦成功才记录 lastRequestedKey 源码门禁（4 个用例）
  HiddenMediaSearchTest.kt: 隐藏媒体搜索过滤纯规则（空白查询、标题/路径大小写不敏感与裁剪、无匹配不改原列表）与搜索框/空结果空态/查询非空结果数复数文本 polite liveRegion 播报/清除/IME/焦点/内容态保持/200% 字号适配源码门禁（5 个用例）
  HiddenUndoRestartTest.kt: 隐藏全部恢复撤销持久化集成测试（真实 Room + UndoRepository 执行 setHiddenBatchReversible 后新建 UndoRepository 模拟进程重启仍可撤销并恢复原隐藏状态，1 个用例）
  HiddenMediaUndoTest.kt: 隐藏页消息与资源门禁（失败消息经 hiddenMediaNotice 映射为资源/复数 AppNotice、DANGER 语气且不带动作，ViewModel 调 setHiddenReversible/setHiddenBatchReversible 且无内存撤销成员，页面经 LocalAppNoticeController 投递唯一 id 提示且无 Snackbar 宿主与撤销接线，全部恢复无确认弹窗直接执行，中英资源键集一致且撤销与确认键已移除，空态纯来源说明中英文案，4 个用例）
  HiddenMediaViewModelTest.kt: HiddenMediaViewModel 纯 JVM 单测（Fake DAO 驱动真实 MediaRepository：单条取消隐藏成功不发页面消息且清隐藏标记、条目不存在与写库异常发 hidden_unhide_failed、全部恢复成功不发页面消息、批量写库异常发 hidden_unhide_all_failed，夹具结束取消收集器与 viewModelScope 并等待取消完成，5 个用例）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
