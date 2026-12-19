module: test/ui/settings/
level: L2
parent: ../CLAUDE.md
members:
  AppLanguageSettingsTest.kt: 应用内语言切换源码门禁（媒体库页展示 AppLanguageSection 并按 titleMedium/textPrimary 的界面语言/媒体轨道语言一级分组与首选音轨/字幕语言分层且不重复渲染应用语言标题、概览摘要精简不截断且媒体库摘要与播放摘要用短模板、切换经 repository::setAppLanguage 保存后 SettingsScreen 监听 settings.appLanguage 变化先刷新 UpdateManager 通知/播放与录屏通知渠道/桌面挂件/HomeViewModel 本地化名称再调用 activity?.recreate() 且 page 经 rememberSaveable 保留、AppLanguageSection 复用 FlowRow/selectableGroup/ChoiceChip/读屏模板与 appLanguageLabelRes 映射、仓库 app_language 持久化与 AppLanguageStore 小文件同步及 readPersistedAppLanguage 委托、中英文案与媒体库搜索关键词一致性及英文副标题 120 字符预算，5 个用例）
  SettingsCacheFormatTest.kt: 缩略图缓存大小格式化测试（B/KB/MB/GB 边界与无效值）
  PlayerOrientationVisibilityTest.kt: 播放器屏幕方向设置显示判定测试（紧凑手机/横屏紧凑显示，平板/宽屏/多窗口/TV 隐藏，最短边 600dp 边界，6 个用例）
  SettingsPendingImportCodecTest.kt: 待确认备份导入 rememberSaveable 轻量编解码测试（空值、设置导入仅 URI 往返、媒体库导入摘要往返且不含完整 JSON、URI 特殊字符转义、损坏文本回退 null）与媒体库导出 UTF-8 2MB 上限判定及常量同源断言（6 个用例）
  SettingsSwitchRowStructureTest.kt: SwitchRow 整行热区位于垂直 padding 之前与 52dp 最小高度门禁（1 个用例）
  SettingsBackupReadFailureTest.kt: 备份读取超限异常归类 TOO_LARGE 与普通读取失败 READ_FAILED 映射测试、backupDecodeErrorResourceId 将内部细节归并为无效或已损坏提示的纯规则、读取阶段抛 BackupFileTooLargeException 且经 backupReadFailureMessage 映射并记录 AppLog 的源码门禁与资源去内部术语门禁（4 个用例）
  SettingsHelpFocusGateTest.kt: 并入关于与数据页的帮助条目 focusGroup + 共享 InteractionSource 可见焦点环可聚焦、focusable 前合并子文本语义且 heading 只声明一次、关于页首卡承接二级页焦点目标与共享 requestFocusVerified/moveFocusOrClear 兜底门禁（1 个用例）
  SettingsFocusGateTest.kt: 设置二级页经共享 requestFocusVerified 以 onFocusChanged 实际焦点状态判定与更新卡恢复重聚焦、关于页恒以首屏更新卡为初始焦点与 LifecycleResume 补焦且不传 statusFocusableWhenDisabled = false、页面禁止 requestFocus().isSuccess 与裸 runCatching requestFocus()/moveFocus()，统一走共享 requestFocusVerified；设置页应用图标 IO 切换/加载/失败提示、关于页 Canvas 几何品牌标记与隐私分组层级（PrivacyGroup 标题 heading 语义）源码门禁、设置页根焦点非快照 RootFocusHolder 不触发整页重组（6 个用例）
  SettingsFollowSystemThemeTest.kt: 关闭跟随系统保存当前生效主题纯规则、概览行复用 SettingsEntryRow 与入口行 ChevronRight 使用 AppIconSize.s20 RTL 镜像、统计文件夹名两行、LongPressInfoRow 标题与芯片左缘对齐无前置图标缩进、图标卡禁用外观统一 borderSubtle/textTertiary 无手写透明度、设置对话框标题 heading 与主题选择器 3/2 列自适应源码门禁（3 个用例）
  SettingsRound12GateTest.kt: 概览返回重聚焦纯规则矩阵、历史/收藏/设置首焦与 Resume 补焦不随输入模式翻转重跑、选项读屏描述中英模板化（含外观明暗模式）与无硬编码全角冒号、应用图标切换 liveRegion polite 与禁用可聚焦焦点迁移源码门禁（4 个用例）
  SettingsMissingMediaRescanTest.kt: 失效媒体清理授权返回自动重检纯规则矩阵与 LifecycleResume 清错误/重检接线源码门禁（2 个用例）
  SettingsBackupExportPreflightTest.kt: 媒体库备份导出预检先于系统文件选择器、结果回调超限删空文件、2MB 常量同源与重试或少量精简文案且不引导删除数据源码门禁（2 个用例）
  SettingsRound14GateTest.kt: 离开页面清空一次性事件纯规则、备份与失效媒体 ViewModel 作用域旋转续跑、备份结果不常驻、设置 Lazy 列表 contentType、概览按 settingsOverviewGroups 三组单卡渲染（overview-group-{group}、labelMedium textTertiary 组标题、24dp 上间距与行内 borderSubtle 分割线、分区行复用 SettingsEntryRow 唯一实现）、入口行摘要按 settingsSummaryMaxLines 常规单行/≥1.3× 两行、合并后媒体库页高级分区去嵌套并以 borderSubtle 分割线分层、并入播放页的通知状态行 FlowRow 换行、恢复按钮复用 AppSecondaryButton(destructive = true) 并保留禁用/进行中/triggerModifier/stateDescription 且无手写描边与按 page 经 SaveableStateProvider 保留 LazyListState 源码门禁（9 个用例）
  SettingsThemeGridPolicyTest.kt: 外观主题选择器纯规则与源码门禁（九套主题全开放且顺序固定、themePickerColumns 常规 3 列/窄宽或 ≥1.3× 字体降 2 列、ThemeGrid 以色板绘制背景表面文字强调色缩略预览并显示主题名与选中描边勾选、缩略预览复用 AppThemePreviewTokens、旧主题提示与两行说明已移除、九套主题名中英资源齐备，4 个用例）
  AppIconStyleApplyCoordinatorTest.kt: 应用图标切换协调器纯 JVM 测试（成功持久化已应用样式并幂等跳过、按持久化已应用样式核对补做、失败记录回滚与回调、并发提交合并到最新样式、设置页经进程级协调器提交源码门禁、SharedPreferences 存储经 lazy(SYNCHRONIZED) 构造期不触碰磁盘并由 IO 协程首次读取，6 个用例）
  SettingsRound15GateTest.kt: 图标卡与主题卡选中描边动画 State 仅在 drawWithContent 绘制阶段读取与禁用组合期 by 委托、主题卡复用共享选中描边与 RadioButton 选中态及勾选、本包 tween 动画显式指定 MotionEasing 源码门禁（2 个用例）
  SettingsPlaybackSwitchCardTest.kt: 播放页自动下一集与常驻标题两个开关合于同一 SettingsCard item 并以 HorizontalDivider 分隔、保留 SwitchRow 回调的源码门禁（1 个用例）
  SettingsOverviewGroupTest.kt: 设置概览分组纯 JVM 测试（观看/播放四入口、媒体库两入口、其他一入口的顺序与无重复完整覆盖、设置二级页归并七个、更新管理器不可用时省略软件更新、中英分组标题资源存在，3 个用例）
  SettingsOverviewSearchTest.kt: 设置概览搜索纯 JVM 测试与源码门禁（空白查询保留三组全部入口、按空白拆词且同入口全覆盖过滤并隐藏空分组、无匹配返回空列表、常见中英文关键词与复合查询（字幕颜色/清除缓存/主题 浅色/subtitle color/clear cache/theme light）命中对应页面且中英关键词键一致覆盖七个入口（含媒体库「重置 / reset」、关于「帮助 / help」、播放「后台 / 通知」）、关于摘要为「备份与帮助」且不再宣称重置、搜索框/清除/IME/结果数 polite liveRegion/空态接线与中英资源键，5 个用例）
  AppearanceModePolicyTest.kt: 外观明暗模式纯 JVM 测试与源码门禁（followSystemTheme 映射 SYSTEM、九套主题按调色板明暗映射 LIGHT/DARK、浅色/深色目标 Zinc Light/Dark 与跟随系统 null、外观页顶部三段等宽 ChoiceChip 位于九套主题网格上方且主题卡直接选择主题并关闭跟随、ThemeCard 以 Role.RadioButton 可选并复用共享选中描边、旧主题提示与预览卡模式映射已移除、资源接线，3 个用例）
  SettingsRound18GateTest.kt: 第十八轮验收回归门禁（概览与二级页复用唯一 SettingsEntryRow、图标样式网格大字号单列纯规则与源码、选项组标题到芯片间距统一 AppSpacing.sectionHeaderGap、手势副标题去内部术语中英同步、返回迁移 PredictiveBackHandler 保留概览焦点恢复优先级、失效媒体设置入口以 suppressPause = false 经外部 Activity 守卫且备份 CreateDocument/OpenDocument/媒体库导出启动器保持默认守卫，6 个用例）
  SettingsRound20GateTest.kt: 第二十轮验收回归门禁（倍速生效范围与双击步长等宽分段、BoxWithConstraints 自适应与 doubleTapStepColumns 窄宽大字号降列纯规则、字幕概览短标签摘要与中英资源、通知/失效媒体单向系统设置跳转 suppressPause = false 且备份结果型选择器保持抑制暂停，3 个用例）
  SettingsRound21GateTest.kt: 第二十一轮验收回归门禁（备份导出/导入进行中按钮文案与加载/stateDescription/liveRegion 及中英资源、概览首块顶留白收敛 8dp、字幕预览标题 titleMedium 与 SettingLabel 对齐、统计视频/音频值占位符资源化、observeLibraryStats 经 flowOn(Dispatchers.Default) 后台聚合源码与运行线程断言、设计规范 v3.1 与实现同构门禁（覆盖层/语义 token/字阶/描边/动效/主题卡），6 个用例）
  SettingsRound22GateTest.kt: 第二十二轮验收回归门禁（已导入文件夹专用复数资源仅输出数值单位避免与标签重复、图标样式选中卡装饰性 Check 徽标非颜色线索且不改变布局、设计规范 v3.1 主题/语义 token/形状/布局基线/组件清单/禁忌与实现同构、设置备份确认中英列出应用语言、字幕无背景/描边透明与琥珀色替换青色及中灰暖调纯色样张白/黄/琥珀/绿四色前景均 ≥4.5:1（GREEN #FFC8E6C9 约 5.16:1）与黑色描边 ≥3:1、设计规范 §1.7 token 登记与 §1.8 hiddenLabelSlotColor 迁移为 AppTransparent 及通知图标 @android:color/white 同步、恢复默认与缓存清理委托 ViewModel 作用域保留一次性结果事件，8 个用例）
  SettingsResetViewModelTest.kt: 恢复默认设置 ViewModel JVM 单测（确认弹窗请求/取消与未确认防重、进行中防重复/取消、成功与失败及异常结果事件、事件跨新收集者保留直到消费/清空，5 个用例）
  SettingsCacheViewModelTest.kt: 缓存 ViewModel JVM 单测（刷新加载占用、读取失败与重试恢复、清除完成刷新与结果事件、清除失败保留旧占用、部分失败且重读失败标记、进行中重复清除/刷新忽略与事件消费清空，6 个用例）
  AboutPrivacyCopyTest.kt: 隐私说明与备份确认文案纯 JVM 测试（中英 about_privacy_* 不含 Room/SharedPreferences/allowBackup/URI 等技术术语、本机存储/设置与使用记录只存本机/系统云备份关闭/主动导出不含文件名路径/无账号无追踪等事实保留且中英键集一致、不含通知引导标记等内部术语、设置备份确认弹窗明示应用语言及导入后界面语言切换，3 个用例）
  PreferredLanguageOptionsTest.kt: 首选音轨/字幕语言选项回归门禁（PREFERRED_LANGUAGE_CODES 含跟随默认与 zh/en/ja/ko/fr/de/es/ru/pt/it、别名与区域变体解析/未知码回退、SettingsLabelMappings 映射与中英 settings_language_* 文案一致、LanguagePreferenceSection 遍历共享语言码表，3 个用例）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
