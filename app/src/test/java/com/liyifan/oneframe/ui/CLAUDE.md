module: test/ui/
level: L2
parent: ../../../../../../CLAUDE.md
members:
  playbackhistory/CLAUDE.md: 播放记录入口可见性门禁测试子包（正 mediaId 准入与非正/外部 id 拒绝）
  player/CLAUDE.md: 播放页单元测试子包（触觉统一闸门开关过滤、seek_previews 磁盘缓存策略、PlayerViewModel 队列/交接/进度单测）
  navigation/CLAUDE.md: 导航单元测试子包（播放页打开目录复用/替换返回栈策略与 AppNavHost 结构门禁）
  home/CLAUDE.md: 首页单元测试子包（文件夹重命名结果文案映射、HomeViewModel 与清空最近播放撤销单测、首页结构/视觉/大字号与网络媒体弹层门禁）
  about/CLAUDE.md: 关于页单元测试子包（LazyColumn 稳定 contentType 源码门禁）
  components/CLAUDE.md: 通用组件单元测试子包（新设计契约组件 AppButton/AppConfirmSheet/AppControls/AppIconButton/AppTextField/EmptyState/FoundationComponentsUi/MediaListRow/SectionHeader 交互与 token 测试、共享排序/播放队列菜单与全局提示宿主收敛门禁、M3U 导出控制器纯逻辑、TV 组件准入纯规则与第一阶段源码门禁）
  favorites/CLAUDE.md: 收藏页单元测试子包（可见收藏展平、播放顺序、行紧凑规则与 FavoritesViewModel 单测）
  hidden/CLAUDE.md: 隐藏媒体单元测试子包（隐藏页可逆恢复与全局提示源码门禁、HiddenMediaViewModel 单测、隐藏媒体行紧凑规则单测、全部恢复撤销重启恢复集成测试）
  folder/CLAUDE.md: 目录页单元测试子包（可逆操作直连数据层与全局提示通道、多选底栏行为、目录浏览纯规则与源码门禁、FolderViewModel 单测）
  history/CLAUDE.md: 播放历史单元测试子包（单条移除撤销快照与提示文案、HistoryViewModel 单测）
  importflow/CLAUDE.md: 导入页单元测试子包（文件夹行无障碍状态描述映射、ImportUiState 派生状态单测）
  settings/CLAUDE.md: 设置页单元测试子包（缩略图缓存大小格式化）
  search/CLAUDE.md: 搜索页单元测试子包（SearchViewModel 防抖/筛选/回滚/历史单测）
  screenshots/CLAUDE.md: Roborazzi golden 截图回归子包（浅深默认外观首页/目录网格/设置概览/音频播放页 + 400dp 9 套已解析外观矩阵（首页/目录网格/设置外观页/音频播放页）+ 搜索页/视频控制层/音轨字幕弹层/目录空态/首页错误态/首页 RTL/手势提示栈/更新横幅/B4 撤销提示/B5 历史收藏隐藏标签导入关于页面基线，golden 校验）
  tags/CLAUDE.md: 标签页单元测试子包（TagsViewModel 成功不发页面消息与失败消息、合并校验、页面全局提示与无删除确认弹窗源码门禁、删除撤销重启恢复集成测试）
  update/CLAUDE.md: 更新错误映射单元测试子包（结构化错误详情解析与资源映射、更新提示决策矩阵）
  a11y/CLAUDE.md: 无障碍源码门禁子包（Icon contentDescription、图标按钮可访问名称与焦点环包装扫描）
  theme/CLAUDE.md: ui/theme 契约测试子包（4 模式 × 3 强调色新色板对比度、色板工厂与旧主题映射、legacy 别名、字阶、形状、动效与资源一致性断言）
  notice/CLAUDE.md: 提示通道单元测试子包（AppNoticeQueuePolicy 纯 JVM 排队/去重/保护/动作/到期规则单测与 AppNoticeHost Robolectric + Compose 交互单测）
  ux/CLAUDE.md: UX 预算配置纯 JVM 测试子包（读取 ux-static-budget.json 校验静态指标阈值与核心旅程预算格式并对齐 docs/flow-audit.md）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
