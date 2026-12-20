module: test/ui/hidden/
level: L2
parent: ../CLAUDE.md
members:
  HiddenRowLayoutPolicyTest.kt: 隐藏媒体页迁移共享 MediaListRow/MediaRowStackPolicy、保留取消隐藏按钮可访问描述、空态与错误态唯一主救援操作统一 AppPrimaryButton、输入模式翻转不重跑首焦/补焦及仅聚焦成功才记录 lastRequestedKey 源码门禁（4 个用例）
  HiddenMediaSearchTest.kt: 隐藏媒体搜索过滤纯规则（空白查询、标题/路径大小写不敏感与裁剪、无匹配不改原列表）与搜索框/空结果空态/查询非空结果数复数文本 polite liveRegion 播报/清除/IME/焦点/内容态保持/200% 字号适配源码门禁（5 个用例）
  HiddenMediaUndoTest.kt: 取消隐藏撤销纯规则与源码门禁（HiddenMediaUndoStore 记录去重/覆盖/清空与空快照忽略、resolveHiddenUndoResult 成功/部分/失败矩阵、HiddenMediaMessage 默认不可撤销、消息到全局提示的唯一 id/语气/撤销动作映射、undoUnhide 经全局提示通道「撤销」动作重新隐藏、全部恢复确认弹窗不得覆盖 legacy shape/appColors/typography、空态纯来源说明中英文案且不指引不存在的恢复入口，4 个用例）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
