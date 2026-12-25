module: ui/
level: L2
parent: ../CLAUDE.md
members:
  ContextExt.kt: Context.findActivity 扩展，供导入页权限判断与播放器沉浸式系统栏控制使用
  MediaFormat.kt: 展示格式化工具 formatDuration、formatPlaybackTime、formatFileSize、formatPlaybackSpeed（委托 domain.PlaybackSpeedPolicy.format 保证 1.05/1.15/2.1/2.35 等与弹层/HUD 一致）
  components/CLAUDE.md: 通用组件子包（新设计契约组件 AppButton/AppIconButton/AppTextField/AppSearchField/AppSwitch/AppCheckbox/AppRadio/AppSlider/AppCard/AppBottomSheet/AppConfirmSheet/AppStatusBanner/AppDownloadProgress/AppHudPill/AppHintBubble/SelectionActionBar，统一顶栏、输入框、菜单、区块标题、面包屑、空态、芯片、媒体行/卡片/缩略图与角标、进度条、手势层、骨架与延迟加载指示器、文件夹封面拼图、tv/ TV 专用组件子包）
  about/CLAUDE.md: 关于子包（版本与定位品牌区、隐私说明、开源许可与 GitHub 链接）
  navigation/CLAUDE.md: 导航子包（十屏路由、四个一级页签常驻导航骨架、静态快捷方式消费、转场与装配）
  history/CLAUDE.md: 播放历史子包（全部播放记录倒序列表、观看进度与清空确认）
  playbackhistory/CLAUDE.md: 播放记录详情子包（媒体名与累计覆盖率、已看到结尾/未看到结尾徽标、会话卡片与区间分段高亮、空态与二次确认清空）
  favorites/CLAUDE.md: 收藏聚合子包（跨文件夹收藏媒体按位置分组、全部/视频/音频计数筛选、播放与取消收藏）
  update/CLAUDE.md: 更新提示弹窗（UpdatePromptHost）、生命周期触发与设置页软件更新卡
  notice/CLAUDE.md: 全局提示通道子包（AppNotice 统一消息模型、AppNoticeQueuePolicy 纯排队规则、AppNoticeController 默认实现与 LocalAppNoticeController、进程级 AppNoticeBus、全局唯一 AppNoticeHost 与撤销提示来源契约 UndoOfferSource）
  theme/CLAUDE.md: 主题子包（四档模式 × 三强调色色板工厂与 18 语义颜色 token、legacy AppColors 兼容别名、六档字阶与八语义字体角色、圆角形状、动效、图标集与主题切换入口）
  home/CLAUDE.md: 首页子包（继续观看 Hero、最近播放与收藏轨道、文件夹封面卡与更多菜单、搜索/导入/网络媒体入口与一级页签切换）
  search/CLAUDE.md: 搜索子包（防抖关键词搜索、类型/未看完筛选、结果播放跳转与零结果救援）
  settings/CLAUDE.md: 设置子包（四档模式 × 三强调色外观选择器与预览、应用图标、播放与屏幕方向、手势页仅全局触觉反馈、字幕样式与预览、媒体库统计/失效清理/缓存清理、高级开关与恢复默认可撤销、设置备份与媒体库备份导出/导入、关于与帮助）
  importflow/CLAUDE.md: 导入子包（权限、系统文件夹树浏览与勾选、导入计划提交）
  folder/CLAUDE.md: 目录浏览子包（子目录面包屑、子文件夹与媒体缩略图网格/列表双视图、多选批量打标签底部弹层）
  hidden/CLAUDE.md: 隐藏媒体子包（隐藏媒体列表与取消隐藏管理页，串联设置入口与目录多选隐藏）
  tags/CLAUDE.md: 标签管理子包（标签列表与媒体计数、新建/重命名/删除标签与校验提示）
  player/CLAUDE.md: 播放器子包（编排与手势、控制层、倍速/音量/定时弹层、终态视图、后台播放）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
