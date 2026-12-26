module: ui/components/tv/
level: L2
parent: ../CLAUDE.md
members:
  TvComponentPolicy.kt: TV 组件准入与焦点视觉纯规则：shouldUseTvComponents(isTelevisionDevice) 仅在真电视设备返回 true（手机、平板与外接键盘手机保持手机组件）；resolveTvComponentVisualPolicy 让 TV 卡片取消焦点缩放（focusedScale = 1.0）并保留 3dp 焦点描边宽度
  TvTheme.kt: TvMaterialThemeScope 局部 tv-material 主题适配：经 tv-material MaterialTheme 提供由 appDesignPalette 新语义色板派生的 ColorScheme（border 取 focusRing、borderVariant 取 borderHairline）、由 AppRadii 构造的 Shapes 与由 AppTextStyles 构造的 Typography，不替换 OneFrameTheme 全局主题，不引入默认紫蓝色
  TvCard.kt: TV 可点击卡片基础容器：外层 Box mergeDescendants 声明 Role.Button、可选 onClick/onLongClick 标签、selected 与 disabled 语义；内层 Card 使用 tv-material Card 配置 1.0 焦点缩放（取消 TV 放大）、3dp focusRing 焦点描边、accentSoft 选中底色与 surfaceSunken 按下底色，48dp 最小高度，enabled=false 经 focusProperties 退出 D-pad 焦点遍历；点击触发 tap 档触觉
  TvFolderCard.kt: TV 文件夹卡片：TvFolderCard 供首页文件夹卡（16:9 或宽屏 2.8:1 封面槽、item 字阶两行最小高度、caption 路径与页脚槽），TvSubfolderGridCard 供目录子文件夹网格卡（surface 底色 shapes.medium、surfaceSunken 图标瓦片与 AppIconSize.nav 24dp 图标、AppRadii.control 瓦片圆角、item 两行最小高度与 caption 计数两行预留、enabled 禁用态 textTertiary 且不可聚焦），两者经 TvCard 获得 Role.Button、打开文件夹标签、48dp 最小触控与 3dp focusRing
  TvMediaCard.kt: TV 媒体网格卡：外层经 TvCard 承担 Role.Button、点击/长按标签、选中语义与 3dp focusRing（不缩放），内容复用共享 AppMediaCard 渲染 16:10 无描边缩略图、时长角标、续播进度条、item 字阶两行高亮标题与 caption 副标题/元信息槽，底部预留 48dp 操作行高度
  TvMediaListRow.kt: TV 媒体列表行：映射 tv-material ListItem，经 ListItemDefaults 配置 AppRadii.control 圆角、surfaceSunken 聚焦/按下底色、accentSoft 选中底色与 onAccentSoft 选中文字、3dp focusRing 焦点描边、不缩放焦点与 48dp 最小行高；外层 Box mergeDescendants 声明 Role.Button、点击/长按标签与选中语义并触发 tap 档触觉；前导槽与 96×54 圆角 8dp 无描边缩略图（时长角标底部让出 PlaybackProgressBarTotalHeight + tightGap 避免重叠，续播进度条含 1dp scrimStrong 衬底）置入 leadingContent，item 字阶高亮标题置入 headlineContent，caption 副标题与元信息置入 supportingContent，行尾操作置于 ListItem 外侧保持独立可聚焦语义节点，stackActions 时移至行下方右对齐
protocol: 变更时更新此头部，然后检查 CLAUDE.md
