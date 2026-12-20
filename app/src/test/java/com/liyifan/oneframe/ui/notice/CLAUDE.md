module: test/ui/notice/
level: L2
parent: ../CLAUDE.md
members:
  AppNoticeQueuePolicyTest.kt: 纯 JVM 提示队列规则单测（同屏单条与排队顺序、上限 3 淘汰最旧无动作提示、带动作提示永不丢弃与全保护溢出、同 id 去重、动作只认领一次、4000/6000ms 到期与提升计时、关闭指定项、宿主挂载重计完整时长与过期定时器运行条件，9 个用例）
  AppNoticeHostTest.kt: Robolectric + Compose 提示宿主行为测试（显示文案、关闭按钮关闭、上滑/左滑/右滑关闭、提示不阻塞下层点击、提示不抢焦点、动作回调触发一次、启动恢复单条与多条待撤销提示受上限约束、待恢复与活动流按 id 去重、ON_START/ON_STOP 生命周期驱动宿主挂载计数、已投撤销 id 经 rememberSaveable 跨状态恢复保留且新 offer 仍投递、跨进程标识变化时旧待撤销 id 重新投递、对话框窗口内提示可见且不阻塞下层并可关闭、底部弹层窗口内提示可见并可上滑关闭，16 个用例）
  AppNoticeControllerTest.kt: DefaultAppNoticeController 虚拟时间单测（宿主未挂载投递不过期且挂载后完整 4000ms 计时、卸载暂停倒计时且重新挂载重计完整时长、重复挂载不重置进行中计时且空挂载卸载幂等、多宿主挂载计数先挂后卸且全部卸载才暂停，4 个用例）
  AppNoticeTextFormattingTest.kt: Robolectric + Compose 提示文案格式化测试（AppNoticeText.asString、resolveNoticeResourceText 与 resolveNoticePluralText 对资源/复数文案 0–4 个格式化参数的分派、AppNotice.resource/plural 构造器与超过 4 个参数的明确异常，3 个用例）
  RepositoryUndoOfferSourceTest.kt: 撤销仓库适配器 Robolectric 内存 Room 单测（offers 与 pendingRecovery 映射为 UndoOfferUi、多条 pendingRecoveries 新到旧与上限映射、撤销成功不投递提示、撤销失败投递 danger 提示、合并后父文件夹新增内容导致的撤销失败投递专用提示、标签撤销同名冲突失败投递专用提示、部分恢复投递带重试关联动作的提示且重试只重跑部分快照、撤销失败原因为文件夹路径被占用时投递专用提示、关闭数据库后单条与多条待恢复抛非 SQLite 异常时记 warning 返回 null/空列表、offers 上游抛异常时记 warning 正常结束流，11 个用例）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
