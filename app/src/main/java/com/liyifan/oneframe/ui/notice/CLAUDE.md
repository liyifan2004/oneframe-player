module: ui/notice/
level: L2
parent: ../CLAUDE.md
members:
  AppNotice.kt: 唯一提示消息模型 AppNotice（id、AppNoticeText 三种文案来源 Plain/Resource/Quantity、AppNoticeTone NEUTRAL/DANGER、可选 AppNoticeAction(label, onAction)、durationMillis 有动作 6000ms 无动作 4000ms）与组合内文案解析 asString，companion 提供 plain/resource/plural 构造器
  AppNoticeQueuePolicy.kt: 纯队列规则 AppNoticeQueuePolicy 与 AppNoticeQueueState（不依赖 Compose 与 Android）：同一时刻仅一条 current；全部排队；上限 3 条，超出只淘汰最旧无动作提示，带动作提示永不丢弃，无普通提示可淘汰时允许超过上限；同 id 去重；consumeAction 一次性认领动作；expire 到期出队并提升下一条；onHostMounted 挂载时当前提示按完整时长重新计时；shouldRunExpiry 仅在宿主已挂载且存在当前提示时运行过期定时器
  AppNoticeController.kt: 提示控制器契约 AppNoticeController（current、post、dismiss、performAction 与默认空实现的 onHostMounted/onHostUnmounted）、默认实现 DefaultAppNoticeController（锁内同步队列状态与 StateFlow、维护幂等的活跃宿主挂载计数且仅在计数大于 0 时按截止时刻延迟过期并防 timerToken 串扰、计数归零暂停计时且重新挂载重计完整时长、动作回调在锁外只触发一次）与组合入口 LocalAppNoticeController（默认回落 AppNoticeBus.controller）
  AppNoticeBus.kt: 进程级提示总线 AppNoticeBus 单例（惰性主线程 scope、controller 与 post/dismiss/performAction 静态入口），供非 Composable 代码与 LocalAppNoticeController 默认值共用一个控制器
  AppNoticeHost.kt: 全局唯一提示宿主 AppNoticeHost(modifier, controller, undoOfferSource)，位于 MainActivity 根 Box 内 AppNavHost 之后；HostLifecycleEffect 经 DisposableEffect 订阅 ON_START/ON_STOP/ON_DESTROY 上报 controller.onHostMounted/onHostUnmounted，组合存在但未 STARTED 时不计时；AnimatedContent 进出淡入淡出与位移（进 Motion.short Y 8dp→0、出 Motion.micro Y 0→4dp）；surface 底 + 1dp borderHairline + 12dp 圆角、最小高 48dp、左右 16dp 上下 12dp、距底 16dp + 安全区、左右 20dp；上滑与左右滑跟手拖动后 spring 飞出或 Motion.micro 归位、关闭按钮复用 AppIconButton（48dp 热区/40dp 视觉/radiusControl/Close 16dp）、动作文字 label + accent、正文 liveRegion polite；收集 UndoOfferSource.offers 并在首帧消费最多 NOTICE_QUEUE_MAX_SIZE 条 pendingRecoveries，已投 offer id 集合经 rememberSaveable 跨配置重建保留并按 id 去重逐条投递带撤销动作提示
  UndoOfferSource.kt: 撤销提示来源契约 UndoOfferSource（offers、pendingRecovery、默认委托单条 pendingRecovery 的 pendingRecoveries(limit = NOTICE_QUEUE_MAX_SIZE)、undo 与空实现 None）与最小视图模型 UndoOfferUi(id, summary) 及别名 UndoOffer，隔离 data.undo 尚未存在的过渡期
  RepositoryUndoOfferSource.kt: 撤销仓库适配器，把 data.undo.UndoRepository 的记录映射为 UndoOfferSource 交给 AppNoticeHost；撤销返回 NotFound / Expired / Failed 时经 AppNoticeBus 投递一条 danger 提示；pendingRecovery 与 pendingRecoveries 经 runCatching 兜底、offers 经 Flow.catch 兜底，异常用 AppLog 记 warning 后降级为 null / 空列表或正常结束流
protocol: 变更时更新此头部，然后检查 CLAUDE.md
