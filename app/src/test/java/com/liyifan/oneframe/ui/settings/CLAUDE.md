module: test/ui/settings/
level: L2
parent: ../CLAUDE.md
members:
  AppLanguageSettingsTest.kt: 应用内语言切换源码门禁（概览摘要间隔号与「已开启/已关闭」全状态文案）（媒体库页展示 AppLanguageSection 并用 AppTextStyles.heading + appDesignPalette.textPrimary 的 SettingsGroupHeading 区分界面语言/媒体轨道语言分组与 item 子项、概览摘要精简且媒体库摘要与播放摘要用短模板、切换经 repository::setAppLanguage 保存后 SettingsScreen 刷新更新/通知渠道/挂件/首页本地化再 recreate 且 page 经 rememberSaveable 保留、AppLanguageSection 复用 FlowRow/selectableGroup/ChoiceChip/读屏模板与 appLanguageLabelRes 映射、仓库持久化与中英文案一致性，5 个用例）
  SettingsCacheFormatTest.kt: 缩略图缓存大小格式化测试（B/KB/MB/GB 边界与无效值）
  PlayerOrientationVisibilityTest.kt: 播放器屏幕方向设置显示判定测试（紧凑手机/横屏紧凑显示，平板/宽屏/多窗口/TV 隐藏，最短边 600dp 边界，6 个用例）
  SettingsPendingImportCodecTest.kt: 待确认备份导入 rememberSaveable 轻量编解码测试与媒体库导出 UTF-8 2MB 上限判定及常量同源断言（6 个用例）
  SettingsSwitchRowBehaviorTest.kt: SwitchRow 真实交互行为测试（Robolectric + Compose UI，键盘输入模式下点击标题区域与开关视觉区域各切换一次并各触发一次 SELECT 触觉、整行唯一 Role.Switch 语义节点、moveFocus 跳过内层 AppSwitch 直达下一可聚焦项，3 个用例）
  SettingsSwitchRowStructureTest.kt: SwitchRow 行级 toggleable 在 heightIn 后、contentPadding 前包裹整行形成唯一开关语义节点、AppSwitch 经 clearAndSetSemantics 清空语义并 focusProperties { canFocus = false } 不停靠焦点、select 档触觉、不保留 Material3 Switch/appSwitchColors、保持 52dp 最小行高与 item/caption 字阶的源码门禁（2 个用例）
  SettingsBackupReadFailureTest.kt: 备份读取超限异常归类 TOO_LARGE 与普通读取失败 READ_FAILED 映射、backupDecodeErrorResourceId 归并内部细节、读取阶段抛 BackupFileTooLargeException 且经 backupReadFailureMessage 映射并记录 AppLog、SettingsBackupViewModel 各失败路径 emitResult 带 isFailure 标记、资源去内部术语门禁（5 个用例）
  SettingsHelpFocusGateTest.kt: 并入关于与数据页的帮助条目 focusGroup + 共享 InteractionSource 可见焦点环可聚焦、focusable 前合并子文本语义且 heading 只声明一次、关于页首卡承接二级页焦点目标与共享 requestFocusVerified/moveFocusOrClear 兜底门禁（1 个用例）
  SettingsFocusGateTest.kt: 设置二级页经共享 requestFocusVerified 判定与更新卡恢复重聚焦、关于页恒以更新卡为初始焦点与补焦、设置页应用图标 IO 切换/加载与失败经 AppNoticeBus 投递 DANGER 提示且 id 带 failureRevision（无 SnackbarHostState/showSnackbar）、备份导入确认弹层经 rememberFocusReturnOnDismiss 归还触发 requester、关于页 Canvas 品牌标记与隐私分组 heading、根焦点非快照 RootFocusHolder 源码门禁（8 个用例）
  SettingsFollowSystemThemeTest.kt: 四档模式与三强调色替代旧跟随系统开关并经 setAppearance 写回、概览行复用 SettingsEntryRow 与 ChevronRight RTL 镜像、统计文件夹名两行、图标卡禁用外观用 appDesignPalette 无手写透明度、恢复默认/失效媒体不再使用 AppAlertDialog 且确认文案中英同步删除、备份导入改 AppConfirmSheet、确认按钮 stateDescription 与 paneTitle 接入及组件标题 heading 源码门禁、外观模式与强调色区块布局 token 门禁（5 个用例）
  SettingsRound12GateTest.kt: 概览返回重聚焦纯规则矩阵、历史/收藏/设置首焦与 Resume 补焦不随输入模式翻转重跑、选项读屏描述中英模板化（含外观明暗模式）与无硬编码全角冒号、应用图标切换 liveRegion polite 与禁用可聚焦焦点迁移源码门禁（4 个用例）
  SettingsMissingMediaRescanTest.kt: 失效媒体清理授权返回自动重检纯规则矩阵与 MissingMediaTransientState/LifecycleResume 经 clearScanOutcome 清扫描结果/重检接线、权限策略委托源码门禁（2 个用例）
  SettingsBackupExportPreflightTest.kt: 媒体库备份导出预检先于系统文件选择器（startLibraryBackupExport 校验 payload 与 ViewModel Ready 才发 picker 请求、effect 消费请求后启动 CreateDocument）、结果回调超限删空文件、2MB 常量同源与重试或少量精简文案源码门禁（2 个用例）
  SettingsRound14GateTest.kt: 离开页面清空一次性事件纯规则、备份与失效媒体 ViewModel 作用域旋转续跑、备份结果不常驻、设置 Lazy 列表 contentType、概览三组单卡（heading textPrimary 组标题、24dp 上间距、appDesignPalette.borderHairline 分割线、唯一 SettingsEntryRow）、入口行摘要按 settingsSummaryMaxLines 单行/≥1.3× 两行、媒体库页去嵌套与 borderHairline 分层、播放页通知状态 FlowRow 换行、恢复按钮复用 Neutral 中性文字按钮 AppButton 并经 onReset 直接执行、设置页按钮统一迁移 AppButton 且无旧 AppSecondaryButton、按 page 经 SaveableStateProvider 保留 LazyListState 源码门禁（10 个用例）
  SettingsThemeGridPolicyTest.kt: 外观选择器源码门禁（四档模式与三强调色枚举及稳定 testTag、外观预览卡按当前外观色板取色、强调色色卡与 AppearancePreviewParts.kt 迷你样张按当前模式 × 强调色色板取色、三张强调色色卡等高单行与共享选中描边及勾选徽标、模式与强调色中英资源齐备，6 个用例）
  AppIconStyleApplyCoordinatorTest.kt: 应用图标切换协调器纯 JVM 测试与设置页经进程级协调器提交源码门禁（6 个用例）
  SettingsRound15GateTest.kt: 图标卡与主题卡选中描边动画 State 仅在 drawWithContent 绘制阶段读取与禁用组合期 by 委托、主题卡复用共享选中描边与 RadioButton 选中态及勾选（1 个用例）
  SettingsPlaybackSwitchCardTest.kt: 播放页自动下一集与常驻标题两个开关合于同一 SettingsCard item 并以 appDesignPalette.borderHairline HorizontalDivider 分隔、保留 SwitchRow 回调的源码门禁（1 个用例）
  SettingsOverviewGroupTest.kt: 设置概览分组纯 JVM 测试（3 个用例）
  SettingsOverviewSearchTest.kt: 设置概览搜索纯 JVM 测试与源码门禁（5 个用例）
  AppearanceModePolicyTest.kt: 模式四档与强调色三档 testTag 契约、模式与强调色互不联动值选择、模式与强调色区块源码门禁与旧主题网格移除、外观页声明顺序与独立 copy 单字段经 repository::setAppearance 落库源码门禁、标签映射与中英资源齐备（9 个用例）
  SettingsRound18GateTest.kt: 第十八轮验收回归门禁（概览与二级页复用唯一 SettingsEntryRow、图标样式网格大字号单列、选项组间距统一、手势副标题去内部术语、返回经 AppNavigationBackHandler（带状态）+ SeekableTransitionState 按 backGestureProgress 跟手过渡并保留概览焦点恢复、失效媒体设置入口以 suppressPause = false 经外部 Activity 守卫且备份选择器保持默认守卫，6 个用例）
  SettingsRound20GateTest.kt: 第二十轮验收回归门禁（软件设置不再重复倍速范围/双击步长/手势开关/长按倍速而由播放设置面板承载、播放设置保留音轨字幕入口与常驻进度条开关且常驻标题开关已移除、字幕概览短标签摘要与中英资源、通知/失效媒体单向系统设置跳转 suppressPause = false 且备份结果型选择器保持抑制暂停）
  SettingsRound21GateTest.kt: 第二十一轮验收回归门禁（备份导出/导入进行中按钮文案与加载/stateDescription/liveRegion 与中英资源、概览首块顶留白 8dp、字幕预览标题 AppTextStyles.item 与 SettingLabel 对齐、统计视频/音频值占位符资源化、observeLibraryStats flowOn(Dispatchers.Default) 后台聚合、设计规范 v3.21 与实现同构门禁（含 ProgressTrack/ProgressBufferedTrack 视频进度 token），6 个用例）
  SettingsRound22GateTest.kt: 第二十二轮验收回归门禁（已导入文件夹专用复数资源、图标样式选中卡 Check 徽标用 appDesignPalette.onAccent、设计规范 v3.1 同构、设置备份确认中英列出应用语言、字幕无背景/描边透明与四色前景 ≥4.5:1、§1.7/§1.8 token 同步、恢复默认直接执行可撤销重置与缓存清理 ViewModel 作用域且失败事件经 AppNoticeBus 投递，8 个用例）
  SettingsResetViewModelTest.kt: 恢复默认设置 ViewModel JVM 单测（点击直接执行并传本地化摘要、进行中防重复、成功不发额外事件、失败/异常结果事件与 isFailure 标记、跨收集者保留消费清空，5 个用例）
  SettingsResetUndoTest.kt: 恢复默认设置 ViewModel + 真实仓库 Robolectric 集成测试（成功直接执行产生带摘要的撤销 offer、撤销还原全部设置与界面语言且无额外结果事件、缺少撤销仓库失败事件带 isFailure，2 个用例）
  SettingsMissingMediaViewModelTest.kt: 失效媒体清理 ViewModel + 真实仓库 Robolectric 集成测试（扫描发现失效媒体并直接清理产生撤销 offer、撤销恢复媒体行、清理失败 RemoveCompleted.isFailure 为真并保留待清理结果可重试、扫描异常 ScanFailed、权限不足中止标记 permissionRequired、clearScanOutcome 清结果，5 个用例）
  SettingsCacheViewModelTest.kt: 缓存 ViewModel JVM 单测（刷新、读取失败重试、清除完成与失败/部分失败事件及 isFailure 标记、进行中忽略、事件消费清空，6 个用例）
  AboutPrivacyCopyTest.kt: 隐私说明与备份确认文案纯 JVM 测试（中英 about_privacy_* 与设置备份确认文案一致性与去内部术语，3 个用例）
  PreferredLanguageOptionsTest.kt: 首选音轨/字幕语言选项回归门禁（3 个用例）
  SettingsOperationNoticeTest.kt: 操作结果事件到全局提示映射纯 JVM 单测（成功事件 NEUTRAL plain、失败事件 DANGER、前缀隔离 id 与默认非失败，3 个用例）
  SettingsSheetAndNoticeGateTest.kt: 提示通道与底部弹层接入源码门禁（设置页禁止 SnackbarHostState/AppSnackbarHost/showSnackbar/Toast、结果经 AppNoticeBus + settingsOperationNotice 且失败 DANGER、备份导入与清理缓存走 AppConfirmSheet 破坏性确认且无假撤销、备份导入确认 stateDescription 与中英恢复文案锁定、确认弹层组件统一挂载 paneTitle、清理确认文案中英齐备，5 个用例）
  Q18MotionOptionsTest.kt: Q18 动效可选项界面与持久化测试（真实设置播放页点击「增强动效」「长动效（motionLong）」行落库并重建仓库后保持、默认关闭、中英文案齐备与播放页/设置页/仓库/MainActivity 接线源码门禁，3 个用例）
  SettingsTypographyHierarchyGateTest.kt: 设置页字阶与语义色收敛源码门禁（禁止 MaterialTheme.typography/AppTypography/FontWeight/裸 Color、禁止 tween 与 legacy 动效 token 并校验设置页转场经 LocalMotionOptions + MotionPolicy.resolve 解析与选中描边使用 Motion 泛型 spring、分组标题 AppTextStyles.heading、条目标题与子项 AppTextStyles.item、说明 AppTextStyles.caption textSecondary、统计大数字 display 等宽与 libraryStatsColumns 大字号降单列，6 个用例）
  SettingsRowContainerGateTest.kt: 设置行容器统一门禁（行容器只在 SettingsComponents.kt 声明，FolderStatsRow 统计展示行除外；页面文件不自建 clickable/toggleable/AppClickableSurface 行，2 个用例）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
