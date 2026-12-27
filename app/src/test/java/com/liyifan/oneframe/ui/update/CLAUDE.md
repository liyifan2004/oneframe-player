module: test/ui/update/
level: L2
parent: ../CLAUDE.md
members:
  UpdateErrorMessagesTest.kt: 更新错误映射纯 JVM 测试（结构化 detailKind 优先、空白详情回退 RETRY_LATER、旧中文文案原样保留、27 种错误资源不随 Locale 变化、状态字段写入、安装不兼容错误中性友好文案门禁、下载失败/HTTP/重定向/地址校验文案中性无技术词且不传状态码，8 个用例）
  UpdatePromptProgressContrastTest.kt: 更新提示进度条与横幅边界对比度源码门禁（两处 AppLinearProgress 不得覆盖 trackColor/progressColor 或关闭分隔带，默认轨道引用 inactiveTrack 与 inactiveTrackSeparator；顶部横幅使用 updateBannerBorder 且 3 模式 × 3 强调色对页面底与卡底均 ≥3:1，3 个用例）
  UpdateCancelDownloadPolicyTest.kt: 取消自动下载源码契约测试（横幅与设置卡均调用 cancelWaitingDownload、下载中横幅也提供取消、不再裸调调度器或 skipCurrentVersion）与 isCancelledDownloadOffer 纯状态判定，2 个用例
  UpdatePromptCopyConsistencyTest.kt: 需安装权限的更新提示文案与按钮名一致门禁（中文引用「去开启安装权限」、英文引用 “Open install permission”，不再写立即更新/Update now）与多段弹窗/横幅正文使用中英占位符格式资源、代码不再手工拼接换行符门禁，2 个用例
  UpdateBannerLayoutGateTest.kt: 更新横幅与设置卡单源 liveRegion 判定、按 Search/Folder/带副标题/普通路由计算横幅偏移与目录动态遮挡高度纯规则（仅目录路由叠加、负值按 0 处理；TV 顶部过扫描仅由 appTopSafeInsets 提供、偏移不再重复叠加）与 token 高度、按字体倍率动态计算搜索框高度（1.0× 72dp、1.5× 86dp、2.0× 104dp 与 <1.0×/NaN/Infinity/负值回退 72dp）纯规则、AppTopBarObstruction.extraHeightDp 状态与以 fontScale=1f 基准行高避免重复缩放的行高接线门禁、resolveGlobalBannerVisible 在播放页（Routes.PLAYER 与 player/ 路由）隐藏全局横幅纯规则与宿主经 isUpdateBannerVisible 接线门禁、CurrentAppRoute.route 读取及 AppTopBar/AppWindowInsets 共用 AppTopBarMetrics.computeAppTopBarExpandedHeight 源码门禁、错误提示中性 textSecondary 样式与离开/滑动收起时 clearTransientError 源码门禁、横幅进出场使用 Motion.Enter/Motion.Exit 与 short/micro spring 位移 token 且无 tween/MotionDuration/MotionEasing 源码门禁（9 个用例）
  UpdateSettingsCardFocusabilityTest.kt: 更新卡可聚焦操作状态矩阵纯规则（下载中取消、就绪忽略与离线关闭入口可聚焦）与禁用态可聚焦状态行、恢复可聚焦重请求焦点、离线模式说明与关闭入口接线源码门禁（3 个用例）
  UpdatePromptActionStyleTest.kt: 操作按钮配色与字体门禁（忽略版本确认经 AppConfirmSheet 并沿用既有文案资源、非破坏性确认、UpdatePrompt 不出现 appColors.error 危险红、忽略确认保持可逆措辞、AppTextButton 内容不显式覆盖 labelLarge 或字体样式，2 个用例）
  UpdateRound12AccessibilityTest.kt: 更新就绪弹层经 AppBottomSheet 内容区滚动且不自行限高/嵌套滚动/imePadding、忽略与移动数据确认改用 AppConfirmSheet 且焦点归还经 rememberFocusReturnOnDismiss、保留标题 heading 与正文 liveRegion、横幅与设置卡进度条带更新下载上下文 contentDescription 与进度 stateDescription、资源键中英完整源码门禁（2 个用例）
  UpdateRound13GateTest.kt: 断网重试先经 hasNetworkConnection 与 resolveUpdateRetryNetworkAction 判定并无网络时写网络错误不放任 0% 下载态、就绪横幅缺安装权限切换「去开启安装权限」与说明资源门禁（2 个用例）
  UpdateInstallLaunchGuardTest.kt: 更新安装权限设置与安装器启动统一经 markAppInitiatedExternalIntent 与 launchAppInitiatedExternalActivity(suppressPause = false) 单向守卫（仅抑制自动画中画不抑制后台暂停）、失败保留错误回调、横幅安装委托 startInstall 源码门禁，UpdatePrompt 通知设置与应用详情回退两处单向外部跳转显式传 suppressPause=false 且禁用默认重载，2 个用例
  UpdateNotificationPermissionGuideTest.kt: Android 13+ 未授权通知权限引导规则矩阵、更新卡与下载横幅「开启通知」入口/系统通知设置双回退均 suppressPause=false 守卫与详情回退/播放与更新同权及下载继续文案源码门禁、设置页通知卡文案与启动守卫门禁、中英资源键完备（4 个用例）
  UpdateBannerSwipePolicyTest.kt: 横幅滑动收起语义纯规则与源码门禁（左/右/上越过阈值收起、下滑永不收起、阈值边界与非法阈值、位移纵向仅向上夹取、滑出目标方向；滑动收起与关闭图标都只改 dismissedKey 不改下载状态且进度增长期间保持收起、下载完成换 READY_SUSPENDED 键重新出现、宿主 onDismiss 路径不调用 cancelWaitingDownload，5 个用例）
  UpdateBannerSwipeInteractionTest.kt: Robolectric + Compose 横幅交互行为测试（右上角关闭图标只触发收起回调、手动「取消下载」文字按钮只触发取消回调；自动下载仅显示「取消自动下载」；左滑/右滑/上滑只触发收起不触发取消；滑动收起后下载进度继续增长、横幅保持收起、下载完成后提示重新出现，4 个用例）
  UpdatePromptLayoutGateTest.kt: 更新弹层与横幅大字号布局门禁：AppBottomSheet 承载与 paneTitle、主操作/稍后/忽略按钮变体、忽略/稍后按钮 FlowRow 自动换行、设置卡等待 Wi-Fi 两动作并排一行、横幅每态关闭图标与主操作实底、整行轨道进度条与三向滑动收起接线、操作 FlowRow 纵向间距 8dp、横幅读取 AppTopBarObstruction.extraHeightDp 及字体倍率搜索框高度接线源码门禁（3 个用例）
  UpdateW20ExperienceTest.kt: W20 更新体验纯规则与接线门禁（设置软件更新页内抑制弹卡、手动与自动下载取消文案区分、底栏进度条可见性矩阵（收起下载中显示/未收起/键不匹配/完成/取消/等待 Wi-Fi/播放页/离线隐藏）、UpdatePromptHost 读取 CurrentSettingsPage 与 suppressOnUpdatesPage、RootTabShell 挂载 UpdateBottomProgressBar 并经 SettingsPageRequest 跳转软件更新、共享 dismiss 键与 Manager 手动标记源码门禁，6 个用例）
  UpdateW20InteractionTest.kt: W20 更新体验 Robolectric + Compose 交互测试（底栏细进度条带更新下载进度描述并可点击回调、横幅收起后 RootTabShell 分界处显示进度条且点击切设置页签并请求软件更新页、取消收起键后消失、设置软件更新页内不弹更新提示卡而离开后恢复，3 个用例）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
