module: test/ui/notice/
level: L2
parent: ../CLAUDE.md
members:
  AppNoticeQueuePolicyTest.kt: 纯 JVM 提示队列规则单测（同屏单条与排队顺序、上限 3 淘汰最旧无动作提示、带动作提示永不丢弃与全保护溢出、同 id 去重、动作只认领一次、4000/6000ms 到期与提升计时、关闭指定项，8 个用例）
  AppNoticeHostTest.kt: Robolectric + Compose 提示宿主行为测试（显示文案、关闭按钮关闭、上滑关闭、动作回调触发一次、启动恢复撤销提示并执行撤销，5 个用例）
  RepositoryUndoOfferSourceTest.kt: 撤销仓库适配器 Robolectric 内存 Room 单测（offers 与 pendingRecovery 映射为 UndoOfferUi、撤销成功不投递提示、撤销失败投递 danger 提示、关闭数据库后 pendingRecovery 抛非 SQLite 异常时记 warning 返回 null、offers 上游抛异常时记 warning 正常结束流，5 个用例）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
