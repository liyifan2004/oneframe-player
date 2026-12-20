module: test/ui/a11y/
level: L2
parent: ../CLAUDE.md
members:
  AccessibilityGateTest.kt: 经 KotlinSourceScanner 词法解析的无障碍源码门禁（每个 Icon 声明 contentDescription、IconButton/AppFocusIconButton 必须有非空描述/非空 semantics/contentDescription/可见文本（空串、空白、null 均拦截；AppFocusIconButton 仅豁免 wrapper 内部带 appFocusRing 的 IconButton，不再整文件跳过），禁止 Material 图标库导入（统一 AppIcons/Lucide），页面禁止裸 IconButton/TextButton/Surface(onClick) 绕过焦点环（player/importflow 暂缓白名单），对话框必须使用 AppAlertDialog，ui/components 的 polite/assertive liveRegion 语义块必须合并子节点、位于 Text 节点或自带描述/状态，EmptyState 标题说明合并为单一 polite liveRegion，AppOutlinedTextField 隐藏标签槽清空语义并保留空值可访问名称）
  EmptyStateErrorTokenGateTest.kt: 八个页面错误态 EmptyState 源码门禁（采用默认中性图标样式并保留 ErrorOutline、禁止页面错误态引用 errorContainerColor/onErrorContainer、播放器 ErrorOverlay 与 PlayerErrorContent 中性表面提示，2 个用例）
  PageAccessibilityGateTest.kt: 页面级源码门禁（liveRegion 必须位于 Text 节点或 mergeDescendants/contentDescription 语义容器，允许组件内部 AppStatusMessage/HomeSkeletonPlaceholder 等实现；appSheetWindowInsets 仅底部 safeDrawing 且不含顶部/横向安全区或 appTopSafeInsets，网络媒体与播放器弹层同步引用，标签弹层改经 W0 AppBottomSheet 并断言不再直接使用 ModalBottomSheet；收藏/历史/首页/标签页使用 lastRequestedKey 并经共享 requestFocusVerified 校验重试与 moveFocusOrClear 兜底；页面小字号不覆盖 SemiBold 且目录标签弹层不得内联覆盖字重；隐藏媒体空态使用通用「返回上一页」文案）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
