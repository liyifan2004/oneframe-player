module: test/ui/navigation/
level: L2
parent: ../CLAUDE.md
members:
  RootTabShellGateTest.kt: 页签骨架门禁（四个页签共用 RootTabShell、媒体库页签 AppIcons.Library、导航项自绘无 Material3 导航项与 ripple、底栏无顶部描边、AppTextStyles.micro 标签与图标背后 surfaceSunken 中性胶囊选中态（底栏 64dp/侧栏 56dp 宽、32dp 高、距底 ≥16dp）、中性按压覆盖层挂在图标胶囊（与选中态同形状同尺寸同范围，指示层只画焦点环）、SELECT 触觉与无 tvFocusScale、页签根路由仅淡入淡出无纵向位移、AppNavHost 转场使用 Motion.Enter/Exit 无 tween 与缩放、底栏安全区、中性胶囊指示与 16dp 距底校验、页签切换状态保存恢复，10 个用例）
  PlayerNavigationPolicyTest.kt: 导航栈策略与结构门禁（播放页打开目录按 folderId 与路径双匹配回退复用否则替换、播放器目标导航 IGNORE/POP_TO_EXISTING_PLAYER/REPLACE_CURRENT_PLAYER/NAVIGATE_NEW 决策、播放器导航读取完整返回栈 visibleEntries.value 按返回栈含 FOLDER 保留目录下层栈的 resolvePlayerNavigationPopUpTo 规则、Folder 深链在返回栈任意位置存在 PLAYER 时按 resolveShouldStopPlaybackForFolderDeepLink(backStackRoutes, target) 停播且 AppNavHost 落盘进度/清睡眠定时/停引擎与前台服务、继续观看快捷方式复用 navigateToPlayerTarget 与 resolveObservedEngineMediaId、AppNavHost 目录-播放器返回栈与 savedStateHandle 路径读取，7 个用例）
  MediaSharedTransitionPolicyTest.kt: 共享容器 key 与播放页路由转场规格单测（key 稳定唯一、非正 mediaId 拒绝、转场进行中库内缩略图叠加层与离场播放页控件层隐藏规则、播放页路由对仅淡入淡出，3 个用例）
  MainActivityIntentPolicyTest.kt: MainActivity 带 savedInstanceState 重建的入口 Intent 指纹策略纯 JVM 测试（已消费旧载荷/空指纹跳过，新分享/深链/快捷方式按指纹不同处理，3 个用例）
  ImportCompletionPolicyTest.kt: 导入完成返回首页纯规则与 AppNavHost 结构门禁（来自首页复用上一首页条目 popBackStack，来自快捷方式等非首页路径 popBackStack 到 HOME 或导航首页并把汇总/来源写入首页 savedStateHandle，2 个用例）
  MainActivityNavigationBarPolicyTest.kt: API 26 浅色主题导航栏深色半透明 scrim 兼容策略纯规则与 MainActivity 分别应用状态栏/导航栏样式结构门禁（2 个用例）
  MainActivitySavedPayloadPolicyTest.kt: SavedState 待消费外部媒体/深链载荷与指纹限长限额纯 JVM 测试（URI 数量/单条/总字符上限与 MIME、droppedCount 默认 0 与保存恢复及非负收敛、深链 raw 上限、SHA-256 指纹收敛、恢复过滤非法与超限载荷、MainActivity 保存恢复入口与 droppedCount 透传使用纯策略，4 个用例）
  ExternalMediaLimitNoticeTest.kt: 外部分享/打开超限提示测试（resolveExternalMediaLimitNotice 合并格式忽略数与 droppedCount 截断数及负数防御、isGenericMimeType 通用 MIME 判定纯规则、ExternalMediaResolver 以 AppNotice.plural + danger 经 AppNoticeBus 投递且 id 带数量、不再使用 Toast 的源码门禁、external_media_dropped_over_limit_format 中英复数资源、MainActivity 不得只记日志静默截断，5 个用例）
  MainActivityRepositoryWarmupTest.kt: MainActivity 仓库预热源码门禁（AppContainer 保持 repository 懒初始化并暴露 warmUpRepository/isRepositoryWarmedUp、MainActivity 在 onCreate 经进程 IO 作用域预热并在组合前等待完成、缓存重建守卫与不主线程读 SharedPreferences，2 个用例）
  NavigationTransitionsAndRoutesTest.kt: 导航页签、遮挡状态与转场规格单测（RootTab 四项页签映射根路由且标签与图标唯一、AppTopBarObstruction.extraHeightDp 默认 0f 可写并可复位、PageTransitions 使用 Motion.Enter/Exit 弹簧预设组合非空进出转场且页签纯淡入淡出转场与位移转场互不相同、deepLinkErrorMessageRes 区分失效目标与格式错误资源，4 个用例）
  Q12PredictiveBackTest.kt: Q12（G-34）侧滑返回跟手门禁（设置类别页经 backGestureProgress 驱动 SeekableTransitionState seekTo/取消回弹/完成回概览的 Robolectric + Compose 行为测试、NavHost 预测式返回在页面内处理器启用时被拦截与无处理器时按进度显示双页并取消恢复、设置/搜索/关于/标签/隐藏媒体/播放记录详情/导入/目录/播放页返回入口与进度预览源码门禁，3 个用例）
  RootTabBarStabilityTest.kt: 页签底栏布局稳定性 Robolectric + Compose UI 测试（400dp 紧凑宽度组合真实 RootTabShell，记录点击前后 4 个页签项 boundsInRoot 并断言切换页签与来回切换后横向与纵向边界保持不变，2 个用例）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
