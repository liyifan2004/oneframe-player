---
title: W0 设计基座审计（theme / components / navigation / widget）
scope: app/src/main/java/com/liyifan/oneframe/ui/theme/、ui/components/（含 tv/）、ui/navigation/、widget/
mode: 只读审计（未修改源码，未跑 gradle）
created: 2026-12-19
---

# W0 设计基座审计

## 结论速览

| 项 | 结论 |
|---|---|
| 问题总数 | **52 条**（F-01 ～ F-52） |
| 主题 | 9 套整包调色板（4 浅 5 深，含纯黑），强调色写死在每套色板内，与主题强耦合；无「模式 × 强调色」维度 |
| 色板结构 | 每套 `AppColors` 19 个颜色字段 + 约 10 个派生扩展；另有 `MediaOverlayTokens`（约 20 个固定遮罩/叠层色）与 `PlaceholderCoverTokens`（6 组封面双色） |
| 字阶 | 12 个 M3 角色、11 个字号（11/12/13/14/15/16/17/20/24/28/36）、3 个字重（Normal/Medium/SemiBold）；不成体系，分组标题与条目标题同为 `titleMedium` 17sp |
| 图标 | 全部为 `AppIcons.kt` 自建 Lucide 风格 `ImageVector`（69 个，24dp 视口 / 2dp 描边 / Round 端帽），已移除 Material Icons；但尺寸用了 11 档、2 个未用、多处一图标多义 |
| components 文件 | 52 个 `.kt` 文件（根目录 45 个 + tv/ 7 个）；**死代码 4 个组合函数**（`AppCardClickableContainer`、`AppDialogTitle`、`TvButton`、`TvOutlinedButton`，生产代码 0 调用，仅测试/预览引用）；另有 2 个未用图标（`Delete`、`MicOff`） |
| 产出文件 | `docs/backlog/redesign-2026-12/audit/foundation.md` |

---

## 1. 颜色

### 1.1 现有主题结构

| 项 | 现状 | 位置 |
|---|---|---|
| 主题数量 | 9 套：锌白石墨、锌夜石墨、宣纸朱砂、墨夜鎏金、松烟柿渋、月白竹青、藕粉梅子、夜莓酒红、纯黑 OLED | `Color.kt:54-243`、`Color.kt:564-585` |
| 定义方式 | 每套一个 `AppColors` 数据类字面量（19 个颜色字段）；派生色（controlBorder、errorContainer、overlayAccent 等）用混色/对比度二分算法计算 | `Color.kt:20-51`、`Color.kt:444-561` |
| 切换方式 | `OneFrameTheme(themeId, followSystemTheme, fontScale)`；`followSystemTheme=true` 时经 `AppThemeId.resolveThemeId(systemDark)` 解析配对；同明暗主题间 180ms 逐字段 `animateColorAsState`，跨明暗直接 `snap()` | `Theme.kt:149-168`、`Theme.kt:113-146`、`Theme.kt:50` |
| 强调色耦合 | `accent` 是 `AppColors` 的普通字段，写死在每套色板内；选主题即选强调色，无法独立更换 | `Color.kt:54-243` |
| 系统高对比文字 | 读取 `Settings.Secure/Global.high_text_contrast_enabled`，`withHighContrast()` 把次级文字并入主文字 | `Theme.kt:68-99`、`Color.kt:444-455` |
| 注入到 M3 | `toColorScheme()` 把 `AppColors` 映射到 M3 `ColorScheme`，`MaterialTheme` 仍作为载体 | `Color.kt:643-686`、`Theme.kt:200-204` |

### 1.2 九套色板与强调色

| 主题 | 明暗 | background / surface | accent | 色相定位 | 位置 |
|---|---|---|---|---|---|
| ZincLight 锌白 | 浅 | `#F4F4F5` / `#FFFFFF` | `#18181B` | 中性近黑 | `Color.kt:54-75` |
| ZincDark 锌夜 | 深 | `#050506` / `#111113` | `#FAFAFA` | 中性近白 | `Color.kt:78-99` |
| PaperCinnabar 宣纸朱砂 | 浅 | `#F2EDE2` / `#FAF6EE` | `#A43320` | 红 | `Color.kt:102-123` |
| InkGilt 墨夜鎏金 | 深 | `#0B0A08` / `#191714` | `#D8A25B` | 金/琥珀 | `Color.kt:126-147` |
| PinePersimmon 松烟柿渋 | 深 | `#0B0F0C` / `#17211C` | `#E98C60` | 柿橘 | `Color.kt:150-171` |
| MoonBamboo 月白竹青 | 浅 | `#F1F2EC` / `#F9FAF5` | `#2F6B53` | 竹青绿 | `Color.kt:174-195` |
| RosePlum 藕粉梅子 | 浅 | `#F6F1F2` / `#FCF9FA` | `#8E3B5B` | 梅子紫红 | `Color.kt:198-219` |
| NightBerry 夜莓酒红 | 深 | `#0C090A` / `#1B1518` | `#E08A9C` | 莓果玫瑰 | `Color.kt:222-243` |
| AmoledBlack 纯黑 | 深 | `#000000` / `#0A0A0B` | `#FAFAFA` | 中性近白 | `Color.kt:564-585` |

结论：无冷蓝色相（符合）；但「9 套整包」与目标「4 档明暗模式 + ≤4 个精选强调色」结构上不兼容。

### 1.3 色板字段（`AppColors`，`Color.kt:20-51`）

- 19 个颜色字段：`background`、`surface`、`surfaceElevated`、`surfaceHigh`、`outline`、`borderSubtle`、`inactiveTrack`、`audioProgressTrack`、`audioProgressBuffered`、`audioProgressFill`、`accent`、`onAccent`、`accentContainer`、`onAccentContainer`、`warning`、`error`、`textPrimary`、`textSecondary`、`textTertiary`，加 `isLight`。
- 派生扩展：`controlBorder`（`Color.kt:463`）、`inactiveTrackSeparator`（`Color.kt:473`）、`playerAudioSeekBarColors`（`Color.kt:503`）、`thumbnailPlaceholderIcon`（`Color.kt:523`）、`hiddenLabelSlotColor`（`Color.kt:530`）、`themePreviewPrimaryLine` / `themePreviewSecondaryLine`（`Color.kt:534,538`）、`errorContainerColor`（`Color.kt:542`）、`withHighContrast`（`Color.kt:444`）、`overlayAccent` / `overlayWarning`（`Color.kt:550,557`）、`mediaPrimaryButtonColors`（`ControlColors.kt:64`）、`toColorScheme`（`Color.kt:643`）。
- 固定遮罩：`MediaOverlayTokens`（`Color.kt:266-394`），含 4 档黑 scrim、2 档白叠层、进度条固定色、渐变遮罩色标等约 20 个符号。
- 封面生成色：`PlaceholderCoverTokens.palettes` 6 组暖调双色（`Color.kt:253-264`）。

### 1.4 硬编码颜色清单（范围外仅列本范围内非 `Color.kt` 字面量）

| 位置 | 值 | 用途 | 说明 |
|---|---|---|---|
| `ui/theme/Color.kt` | 全文件 `Color(0xFF…)` | 9 套色板 + 遮罩 token | 颜色真相源（集中定义，不算散落） |
| `ui/theme/ControlColors.kt:68` | `Color.Transparent` | `mediaPrimaryButtonColors` 描边透明 | 应使用已有 `AppTransparent`（`Color.kt:247`） |
| `ui/components/MediaBadges.kt:69,142` | `Color.Transparent` 默认参数 | `trackOverlayColor` / `PlaybackProgressBar.trackColor` | 应使用 `AppTransparent` |
| `ui/components/MediaBadges.kt:121` | `Color.Transparent` | `shouldDrawTrackOverlay` 比较 | 应使用 `AppTransparent` |
| `widget/WidgetThemeStyle.kt:78` | `Color.Black` / `Color.White` | 对比度混色目标端点 | 算法常量；建议移入 theme 公共混色工具 |
| `ui/theme/AppIcons.kt:115,120` | `SolidColor(Color.Black)` | ImageVector 描边/填充蒙版（由 Icon tint 重新着色） | 矢量蒙版惯例，可加注释或改为统一常量 |
| `ui/theme/FormFactorPreviews.kt:250` | `Color.Transparent` | 预览样本 | 预览文件 |
| `ui/theme/Color.kt:39` 等派生 | `Color.White/Black` | 遮罩、对比端点 | token 定义内部 |

### 1.5 颜色问题清单

| 编号 | 问题现象 | 实现位置（文件:行） | 根因 | 建议修法 | 归属 |
|---|---|---|---|---|---|
| F-01 | 强调色与主题耦合：9 套主题各带一套固定强调色（6 套彩色 + 3 套中性 accent = 文字色），无法「同色板换强调色」；且总数超过 ≤4 强调色上限 | `Color.kt:54-243,564-585`；`Theme.kt:149-168` | 主题 = 整包色板一维枚举 | 拆成 `ThemeMode(SYSTEM/LIGHT/DARK/BLACK)` × `AccentId(≤4，均为非冷蓝)` 二维；由 mode 的中性色阶 + accent 在调色板工厂生成 `AppColors`；`OneFrameTheme` 参数改为 `(mode, accent, fontScale)` | W0 基座 |
| F-02 | 纯黑 AMOLED 做成第 9 套独立主题而非模式；无法「跟随系统 + 纯黑」组合；色板定义夹在派生函数中间 | `Color.kt:564-597`；`WidgetThemeStyle.kt:132-142`；`res/drawable/widget_background_*`（9 个） | 模式与强调色未拆分，硬件/背景多态靠主题枚举 | 模式枚举含 `BLACK`；`toPalette(mode, accent)` 单函数生成；删除 9 个 `widget_background_*` 改为运行时着色；删除 9 路 `when` | W0 基座 |
| F-03 | 主题切换逐字段 19 个 `animateColorAsState`（180ms tween M3 Standard）；跨明暗直接 `snap()`，切换生硬；无 spring | `Theme.kt:113-146,50` | 以 M3 颜色动画套路实现 | 跟随新动效 token（spring 短时长或 160–180ms 自定义曲线）；跨明暗可用短遮罩/淡入，不闪不跳；字段收敛减少动画节点 | W0 基座 |
| F-04 | 颜色 token 过多且含历史补偿派生：`inactiveTrackSeparator` 双色轨道、`playerAudioSeekBarColors`、`audioProgress*` 4 个字段、`errorContainerColor` 四分混色、`inactiveTrack` 高对比边界亮度 | `Color.kt:28-41,463-561`；`ComponentTokens.kt` 无 | 为通过 3:1/4.5:1 对比门禁逐项打补丁 | 在调色板工厂一次性派生对比达标色；对外只暴露语义 token（surface 4 级、text 3 级、accent 组、border 1 级、warning/error）；历史补偿色内部化或删除；同步重写对比测试为全组合循环 | W0 基座 |
| F-05 | 已定义 `AppTransparent` 令牌，但多处仍写 `Color.Transparent`；widget 复制 `Color.Black/White` 混色逻辑 | `ControlColors.kt:68`；`MediaBadges.kt:69,121,142`；`WidgetThemeStyle.kt:78`；`Color.kt:247` | 令牌未收口、无 lint/门禁 | 全部替换为 `AppTransparent`；混色/对比工具下沉为单份公共实现并加门禁禁止 `Color.Transparent` 与 `Color(0x` 出现在 theme/Color.kt 之外 | W0 基座 |
| F-06 | 主题/组件 L3 与 L2 文档漂移：`Color.kt` 头注释仍列已删 token（`ProgressTrack`、`BadgeScrim`、`LockOverlayScrim` 等）；`AppButtons.kt:4` 称 shapes.small 10dp（实为 12dp）；`AppTextButton.kt:4` 称 10dp；`AppCardContainer.kt:3` 称 12dp（实为 16dp）；`BreadcrumbBar.kt:4` 称 extraSmall 6dp（实为 8dp）；`AppIcons.kt:4` 提到不存在的 `AppIcons.X` | 上述文件头部注释；`ui/theme/CLAUDE.md`；`ui/components/CLAUDE.md` | 多轮小改累积未同步文档 | W0 重写 `docs/design-system.md` 与各 L2/L3；用脚本校验头部 token 名/圆角值与代码一致 | W0 基座 |
| F-07 | 对比度门禁把 9 套手调色板逐项锁死（`PaletteContrastTest` 800+ 行），颜色微调成本高，阻碍收敛 | `Color.kt` 全体；`app/src/test/java/com/liyifan/oneframe/ui/theme/PaletteContrastTest.kt` | 色板是字面量而非生成函数 | 色板改生成式后，对比测试改为遍历 mode×accent 全组合断言；删除针对单套主题的特例断言 | W0 基座 |
| F-08 | 令牌命名风格与分区不统一：`AppColors` 小驼峰、`MediaOverlayTokens`/`PlaceholderCoverTokens` 大驼峰、`AppTransparent` 顶层 val；`AmoledBlackPalette` 与派生函数混排；`AppColor` 相关工具散落在 `ControlColors.kt` | `Color.kt:245-585`；`ControlColors.kt` | 历史演进无命名规范 | 统一令牌命名规则（颜色字段小驼峰、常量组大驼峰作对象）并调整文件分区：定义区 / 派生区 / 工具区 / 映射区 | W0 基座 |

---

## 2. 字体

### 2.1 现有字阶（`Type.kt:44-129`）

全部使用 `AppFontFamily = FontFamily.SansSerif`（`Type.kt:37`）。

| 角色 | 行号 | 字号/行高 | 字重 | 字距 | 全仓使用次数（不含预览） |
|---|---|---|---|---|---|
| displaySmall | 45-51 | 36 / 44 | SemiBold | 0 | 3 |
| headlineMedium | 52-58 | 28 / 36 | SemiBold | 0 | 2 |
| headlineSmall | 59-65 | 24 / 32 | SemiBold | 0 | 1 |
| titleLarge | 66-72 | 20 / 28 | SemiBold | 0 | 49 |
| titleMedium | 73-79 | 17 / 24 | SemiBold | 0 | 45 |
| titleSmall | 80-86 | 15 / 22 | SemiBold | 0 | 18 |
| bodyLarge | 87-93 | 16 / 24 | Normal | 0.1 | 0 |
| bodyMedium | 94-100 | 14 / 21 | Normal | 0.1 | 102 |
| bodySmall | 101-107 | 13 / 18 | Normal | 0.2 | 117 |
| labelLarge | 108-114 | 14 / 20 | SemiBold | 0.1 | 38 |
| labelMedium | 115-121 | 12 / 16 | Medium | 0.2 | 38 |
| labelSmall | 122-128 | 11 / 14 | Medium | 0.3 | 32 |
| displayLarge / displayMedium / headlineLarge | 未定义 | 回落 M3 默认 | 默认 | 默认 | 0 |

补充：
- 等宽数字：`TabularNumberFeature = "tnum"` 与 `TextStyle.tabular()`（`Type.kt:40-42`），全仓 121 处使用。
- 本地字重覆盖：`BreadcrumbBar.kt:106` 在 `labelLarge` 上按当前/父级切换 `SemiBold` / `Normal`。
- 字号倍率：`computeCombinedFontScale`（`Type.kt:26-35`）系统倍率 × 应用倍率（0.8–1.4 夹取）× TV 1.2×，总上限 2.0×。
- 大字号换行阈值 1.3× 在四处硬编码：`AppTopBarMetrics.kt:20`、`MediaRowStackPolicy.kt:18`、`SectionHeader.kt:31`、`SkeletonPlaceholder.kt:106`。
- Widget 独立字阶：`widget_continue_watching.xml` 标题 14sp `sans-serif-medium`、副标题 12sp、更新时间 12sp，未引用 `AppTypography`。

### 2.2 字体问题清单

| 编号 | 问题现象 | 实现位置 | 根因 | 建议修法 | 归属 |
|---|---|---|---|---|---|
| F-09 | 12 角色 11 个字号（11/12/13/14/14/15/16/17/20/24/28/36），间距过密（15/16/17 三连、12/13/14/14 四连），与目标建议字阶 11/13/15/17/22/28 不一致；两个角色同为 14sp | `Type.kt:44-129` | 沿用 M3 15 角色槽位平铺 | 收敛为 6 档：`11 / 13 / 15 / 17 / 22 / 28`，每档定义行高与字重（标题 600、控件 500、正文 400）；删除 12/14/16/20/24/36 档并用 sed/编译器迁移 | W0 基座 |
| F-10 | 分组标题与条目标题完全同字号同字重：`SectionHeader` 用 `titleMedium` 17 SemiBold，`MediaListRow` 条目标题也用 `titleMedium` 17 SemiBold，`EmptyState` 标题同样 `titleMedium` | `SectionHeader.kt:85`；`MediaListRow.kt:262`；`EmptyState.kt:79` | 没有「分组标题 / 条目标题 / 说明」语义角色 | 新增 `sectionTitle`（13–15sp Medium/次级色）与 `itemTitle`（15–17sp SemiBold/主色）两个语义样式；三类调用分别切换；验收样式测试确保字号不同 | W0 基座 |
| F-11 | 同类「媒体标题」在卡片与列表不一致：列表 17sp（`titleMedium`），卡片默认 15sp（`titleSmall`），TV 卡又传 `titleMedium` | `MediaListRow.kt:262`；`AppMediaCard.kt:48`；`TvMediaCard.kt:66` | 卡片与行各自选角色 | 统一 `itemTitle` 角色（建议 15sp SemiBold），卡片/列表只调整行数、颜色与间距 | W0 基座 |
| F-12 | 绕过字阶的局部字重与私有字阶：`BreadcrumbBar` 在 `labelLarge` 上直接改 `fontWeight`；Widget XML 硬写 14sp/12sp 与 `sans-serif-medium` | `BreadcrumbBar.kt:106`；`res/layout/widget_continue_watching.xml` | 缺少「当前路径/父路径」角色与 Widget 字阶约束 | 为面包屑增加专用角色（如 `labelStrong` / `label`）；Widget 文本尺寸与字重对齐新字阶并抽到资源注释/常量 | W0 基座 |
| F-13 | `AppTypography` 只定义 12/15 个 M3 角色，`displayLarge/displayMedium/headlineLarge` 未覆盖，任何误用会回落 M3 默认字体（与项目字体体系断链） | `Type.kt:44-129` | 复用 M3 `Typography` 槽位但只填一部分 | 改用项目自有 `AppTextStyle` 对象（不继承 M3）；若保留 `Typography` 则 15 槽全部显式赋值 | W0 基座 |
| F-14 | 字体族直接 `FontFamily.SansSerif`，无字体资产/系统字体策略；非零字距（0.1/0.2/0.3sp）在中文字形上无意义且与「字距归零」头部描述冲突 | `Type.kt:37`、`Type.kt:92,99,106,113,120,127` | 沿用 M3 默认字距、未定字体方案 | W0 定字体方案（系统默认或打包可变字体）；中英文统一 `letterSpacing = 0.sp`；等宽数字继续保留 `tnum` | W0 基座 |
| F-15 | 大字号阈值 `1.3f` 在 4 个文件重复硬编码，未使用 `FontScaleOption.XLARGE.scale` 常量（仅 `AppTopBarMetrics` 引用） | `AppTopBarMetrics.kt:20`；`MediaRowStackPolicy.kt:18`；`SectionHeader.kt:31`；`SkeletonPlaceholder.kt:106` | 缺少统一字号策略常量 | 统一引用 `FontScaleOption.XLARGE.scale` 或新增 `AppTypographyThresholds.LargeScale`；加门禁禁止字面量 1.3f | W0 基座 |

---

## 3. 形状与间距

### 3.1 圆角

| 令牌 | 值 | 用途 | 位置 |
|---|---|---|---|
| `ShapeCornerRadiusExtraSmall` / `AppShapes.extraSmall` | 8dp | 角标、面包屑、预览、印章 | `ComponentTokens.kt:27`、`Type.kt:132` |
| `ShapeCornerRadiusSmall` / `AppShapes.small` | 12dp | 按钮、芯片、输入框、列表行、Snackbar、行选择描边 | `ComponentTokens.kt:28`、`Type.kt:133` |
| `ShapeCornerRadiusMedium` / `AppShapes.medium` | 16dp | 卡片、菜单、对话框菜单、空态图标框、缩略图默认 | `ComponentTokens.kt:29`、`Type.kt:134` |
| `ShapeCornerRadiusLarge` / `AppShapes.large` | 24dp | 大卡片/封面（注释称与 16 同义但值为 24） | `ComponentTokens.kt:30`、`Type.kt:135` |
| `ShapeCornerRadiusExtraLarge` / `AppShapes.extraLarge` | 24dp | 对话框、底部弹层 | `ComponentTokens.kt:31`、`Type.kt:136` |
| `IconButtonCornerRadius` | 24dp | 48dp 圆形图标按钮焦点环 | `ComponentTokens.kt:37` |
| `ButtonCornerRadius` | 12dp | 按钮圆角 | `ComponentTokens.kt:88` |
| `BadgeRadius` | 8dp | 角标/小容器 | `ComponentTokens.kt:85` |
| `SwitchFocusCornerRadius` | 24dp | 开关焦点环 | `ComponentTokens.kt:82` |
| `AppPlayerLayout` 特例 | 28 / 36 / 24 / 28dp | 步进按钮、主播放键、中心紧凑键、解锁键 | `ComponentTokens.kt:209,211,220,222` |
| `CircleShape` | 圆 | 进度条胶囊、标签添加圆钮 | `MediaBadges.kt:72`、`MediaStatusIndicators.kt:210` |

### 3.2 间距与尺寸

| 组 | 内容 | 位置 |
|---|---|---|
| `Spacing` | 0/4/8/12/16/20/24/32（4dp 阶梯） | `Spacing.kt:14-23` |
| `AppSpacing` | screenHorizontal 16、screenTop 4、screenBottom 32、sectionGap 24、sectionHeaderGap 12、blockGap 16、cardGap 12、cardPadding 16、cardPaddingCompact 12、inlineGap 8、tightGap 4、controlGap 8、compactControlGap 4、sheetHorizontal 20、sheetBottom 24、sheetTitleGap 4、sheetOptionGap 8 | `Spacing.kt:33-84` |
| `AppSize` | 17 个几何 token（触控 48、导航栏 80/64/56、媒体标签宽、HUD 偏移、占位、骨架等） | `Spacing.kt:89-140` |
| `AppThreshold` | 4 个宽度阈值（308/304/280/336） | `Spacing.kt:145-157` |
| `AppComponentTokens` | 约 40 个组件尺寸/描边/进度/气泡 token | `ComponentTokens.kt:13-129` |
| `AppLayout` / `AppList` / `AppHomeLayout` / `AppThemePreviewTokens` / `AppCard` / `AppSettingsLayout` / `AppPlayerLayout` | 页面、列表、首页、主题预览、卡片、设置、播放器专用尺寸（约 60 个 token） | `ComponentTokens.kt:132-241` |
| `AppFocusDefaults` | 描边 2dp / TV 3dp+2dp / 内衬 2dp / 缩放 1.05 / 按压 16%+12% | `AppFocusIndication.kt:38-69` |
| 动画焦点边距 | `FocusEdgeMargin = 0.5.dp` | `AppFocusIndication.kt:72` |
| `AppIconSize` | s12/s14/s16/s18/s20/s22/s24/s28/s32/s36/s40/s44/s48 + 5 个语义别名 | `IconSize.kt:13-42` |

### 3.3 形状与间距问题清单

| 编号 | 问题现象 | 实现位置 | 根因 | 建议修法 | 归属 |
|---|---|---|---|---|---|
| F-16 | 圆角体系五档 8/12/16/24/24（large 与 extraLarge 重复 24），对话框/弹层 24 超出「卡片 16–20、控件 10–12」方向；播放器另有 28/36/24/28 特例；`ButtonCornerRadius` 未使用、`BadgeRadius` 与 `extraSmall` 同值无意义别名 | `Type.kt:131-137`；`ComponentTokens.kt:27-37,82-88,209-222` | 继承 M3 Shapes 五槽 + 播放器逐功能定值 | 定为 4 档：控件 10–12、菜单/输入 12、卡片 16–20、大容器 20；主按钮可选胶囊 `CircleShape`；删除重复别名与播放器特例（改用档位或胶囊）；`AppShapes` 按新档位映射 | W0 基座 |
| F-17 | 间距语义误用与多套尺寸并存：媒体行用 `sectionHeaderGap`（区块标题与内容间距）当缩略图与正文间距；共 10 个尺寸对象并存；`AppFocusDefaults` 中 2dp/3dp/0.5dp 与 `Spacing` 并列；零散字面 dp 仍存在（如 `PlayerSeekBar.kt:344` 光晕半径 `*1.9f`、`RootTabShell.kt:190/227` 几何切换） | `MediaListRow.kt:253`；`Spacing.kt`、`ComponentTokens.kt` 全量；`AppFocusIndication.kt:40-72`；`PlayerSeekBar.kt:344` | 语义 token 定义不严格、按页面堆 token 对象 | 规范化语义间距（如 `gapThumbText = 12`），修正误用；几何尺寸全部进 `AppComponentTokens`；加门禁禁止组件内出现字面 `dp`/倍率常量（允许 token 文件） | W0 基座 |
| F-18 | 发丝描边与分隔线不统一且与方向冲突：顶部栏 `HorizontalDivider` 用 M3 默认 1dp；页签栏显式 `CardBorderWidth`；静态卡片带 1dp `borderSubtle` 外框（设计方向：静态容器不描边）；选中描边 2dp / 1.5dp 两套 | `AppTopBar.kt:142`；`RootTabShell.kt:120-123`；`AppCardContainer.kt:36,64`；`MediaThumbnail.kt:73`；`MediaListRow.kt:88-92`；`ComponentTokens.kt:40-46` | 描边用途未分档 | 统一 `HairlineWidth = 1.dp` 用于分隔线与可操作对象边框；静态卡片取消边框改底色/留白；选中态统一 1 档（建议 1.5dp 或 2dp）；`HorizontalDivider` 统一传 `thickness = Hairline` | W0 基座 |

---

## 4. 图标

### 4.1 现状

- **来源**：全部在 `ui/theme/AppIcons.kt` 用 `PathParser` 自建 `ImageVector`，基准为 `lucide-static v0.468.0` 的 24×24 SVG 路径，少量手写等价路径；`lucide()` 构造器统一设 `24dp` 默认尺寸、`24f` 视口、描边 `strokeLineWidth = 2f`、`StrokeCap.Round`、`StrokeJoin.Round`（`AppIcons.kt:96-128`）；仅 `Star` 为 `filled = true`（`AppIcons.kt:75`），`ArrowBack`/`ArrowForward` 开 `autoMirror`（`:20-25`）。
- **数量**：定义 69 个（`AppIcons.kt:18-94`）。
- **未使用**：`Delete`（`:32`，与 `DeleteOutline` 重复语义）、`MicOff`（`:50`）在生产代码 0 调用。
- **尺寸**：`AppIconSize` 13 档（`IconSize.kt:13-42`）；范围内实际用到 11 档：s12/s14/s16/s18/s20/s22/s24/s28/s32/s40/s48；部分 `Icon` 不显式设 size，依赖 ImageVector 默认 24dp。
- **着色**：全部经 `Icon(tint=…)` 或 `LocalContentColor` 主题着色；`MediaPlaceholderCover.kt:60` 固定白 `OverlayTextPrimary`。

### 4.2 范围内图标使用点与语义

| 位置 | 图标 | 尺寸 | 语义 / 问题 |
|---|---|---|---|
| `AppTopBar.kt:119-123` | `ArrowBack` | 未显式（默认 24dp） | 返回 |
| `AppSnackbarHost.kt:66-70` | `Close` | 未显式（默认 24dp） | 关闭提示 |
| `AppStatusMessage.kt:44-45,53-58` | `ErrorOutline` / `WarningAmber` | s16 | 错误/警告 |
| `MediaStatusIndicators.kt:103-112` | `Check` / `PlayArrow` | s12 | 已看完 / 观看中（`PlayArrow` 借播放语义表示「进行中」，与播放动作冲突） |
| `MediaStatusIndicators.kt:155-159,192-196` | `Sell` | s12 | 标签（出现在标签芯片与「添加标签」入口两处） |
| `MediaStatusIndicators.kt:221-225` | `Add` | s12 | 添加标签 |
| `MediaThumbnail.kt:82` | `Movie` / `MusicNote` | 参数（默认 s28） | 占位封面类型图标 |
| `MediaPlaceholderCover.kt:57-62` | 传入（`Movie`/`MusicNote`/`FolderOpen`） | 参数 | 占位封面居中图标 |
| `FolderCoverMosaic.kt:34-39` | `FolderOpen` / `MusicNote` | 参数（默认 s32） | 空文件夹 / 仅有非视频内容 |
| `FolderCoverMosaic.kt:73-80` | `FolderOpen` | s24 | 2×2 拼图缺格占位 |
| `ChoiceChip.kt:216-221` | `Check` | s14 | 选中标记 |
| `FilterChips.kt:97-102` | `Check` | s14 | 开关筛选选中标记 |
| `FilterChips.kt:224-229` | `Check` | s18 | 标签菜单选中项 |
| `AppSortMenu.kt:91-95` | `Sort` | 未显式（24dp） | 排序入口 |
| `AppSortMenu.kt:159-164` | `Check` | s18 | 当前排序字段选中标记 |
| `BreadcrumbBar.kt:113-120` | `ChevronRight` | s14 | 路径分隔（RTL 用 `scaleX` 镜像，未用向量 autoMirror） |
| `AppPlayQueueMenu.kt:68-72` | `triggerIcon`（调用方传入） | 未显式（24dp） | 播放队列/导出入口 |
| `AppPlayQueueMenu.kt:117-122` | `item.icon`（调用方传入） | s20 | 菜单项图标 |
| `AppButtons.kt:111-115,174-178` | `leadingIcon` | s18 | 按钮前置图标 |
| `TvButton.kt:161-166` | `leadingIcon` | s18 | TV 按钮前置图标 |
| `TvFolderCard.kt:118-123` | `FolderOpen` | s22 | 子文件夹图标瓦片 |
| `AppOutlinedTextField.kt:189-194` | `leadingIcon` | `FieldLeadingIconSize` = s20 | 输入框前置图标 |
| `AppDropdownMenu.kt:152-178` | 调用方图标（前导槽固定 s20，尾随槽 s24） | s20 / s24 | 菜单项图标 |
| `RootTab.kt:21-24` | `FolderOpen` / `History` / `StarBorder` / `Settings` | s24（`RootTabShell.kt:206-211`） | 一级页签（媒体库用 FolderOpen 与文件夹义重叠） |
| `EmptyState.kt:69-74` | 调用方传入 | s28 | 空态图标 |

### 4.3 图标问题清单

| 编号 | 问题现象 | 实现位置 | 根因 | 建议修法 | 归属 |
|---|---|---|---|---|---|
| F-19 | 未使用与语义重复图标：`Delete` 0 调用且与 `DeleteOutline` 同义双胞胎；`MicOff` 0 调用；`AppIcons` 文档提到不存在的 `AppIcons.X` | `AppIcons.kt:32-33,50,4` | 缺少图标使用门禁 | 删除 `Delete`、`MicOff`（或确认后接入）；保留唯一垃圾桶图标；新增单测扫描 AppIcons 成员是否被引用 | W0 基座 |
| F-20 | 同一图标多义：`FolderOpen` = 媒体库页签 + 空文件夹生成封面 + 拼图缺格占位 + TV 子文件夹；`PlayArrow` = 播放动作 + 「观看中」状态徽标；`MusicNote` = 音频媒体 + 无视频文件夹封面 | `RootTab.kt:21`；`FolderCoverMosaic.kt:36,75`；`TvFolderCard.kt:119`；`MediaStatusIndicators.kt:108`；`MediaThumbnail.kt:82` | 图标名按形状而非用途选取 | 一图标一义：页签用 Library 语义图标（新增 Lucide `Library` 或 `LayoutGrid`）；观看中改用 `CircleDot`/`Clock` 或纯百分比文字；缺格占位用中性图形/底色；文件夹与音频占位区分 | W0 基座 |
| F-21 | 图标尺寸 13 档、范围用到 11 档；同角色不统一（按钮图标 18、状态行内 12–16、菜单 20/24、未显式处默认 24） | `IconSize.kt:13-42`；各使用点见 4.2 | 尺寸 token 粒度过细且无场景约束 | 收敛为 4 档：16（行内）/ 20（控件与菜单）/ 24（导航与顶栏）/ 28（空态与大封面）；所有 `Icon` 强制显式 `size = AppIconSize.*`；门禁禁止裸 `Icon` 不带 size | W0 基座 |
| F-22 | 命名沿用 Material 旧名（`ArrowBack`/`PlayArrow`/`MoreVert`/`WarningAmber`/`ErrorOutline`/`WbSunny` 等），与 Lucide 语义名不一致；`ChevronRight` 手写 RTL 镜像而 `ArrowBack/ArrowForward` 用 `autoMirror` 两套 RTL 策略 | `AppIcons.kt:20-25,30,45,51,58,87,88`；`BreadcrumbBar.kt:119` | 中途从 Material Icons 迁到自建 Lucide 保留旧名 | 给出「旧名→新名」映射表并统一（若已发布名需保留可加 `@Deprecated` 别名）；方向类图标统一 `autoMirror` | W0 基座 |
| F-23 | 占位封面白色图标叠在 6 组暖调双色底上，未做对比度保证 | `MediaPlaceholderCover.kt:43-63`；`Color.kt:253-264` | 固定白字未按底色校验 | 封面双色压暗到与白图标 ≥3:1（生成期断言）或图标叠加半透明底 | W0 基座 |

---

## 5. 动效

### 5.1 现有动效 token（`Motion.kt`）

| 类别 | 令牌 | 值 | 位置 |
|---|---|---|---|
| 时长 | Micro | 120ms | `Motion.kt:18` |
| 时长 | Fast | 140ms | `Motion.kt:21` |
| 时长 | Standard | 160ms | `Motion.kt:24` |
| 时长 | Comfortable | 180ms（兼作延迟加载等待阈值） | `Motion.kt:27` |
| 时长 | Entrance | 220ms | `Motion.kt:30` |
| 时长 | Slow | 320ms（缩略图淡入） | `Motion.kt:33` |
| 时长 | BreadcrumbScroll | 60ms | `Motion.kt:36` |
| 缓动 | Standard | `CubicBezierEasing(0.2, 0, 0, 1)`（M3） | `Motion.kt:42` |
| 缓动 | Emphasized | `CubicBezierEasing(0.23, 1, 0.32, 1)` | `Motion.kt:45` |
| 缓动 | EmphasizedDecelerate | `CubicBezierEasing(0.05, 0.7, 0.1, 1)`（M3） | `Motion.kt:48` |
| 缓动 | EmphasizedAccelerate | `CubicBezierEasing(0.3, 0, 0.8, 0.15)`（M3） | `Motion.kt:51` |
| 弹簧 | Smooth | `spring(dampingRatio = 0.9f, stiffness = 260f)` | `Motion.kt:57` |

### 5.2 范围内动画使用点

| 位置 | 写法 | 时长/曲线 | 备注 |
|---|---|---|---|
| `Theme.kt:106-146` | 19 个 `animateColorAsState` | `tween(Comfortable 180, Standard)`；跨明暗 `snap()` | 主题切换 |
| `FocusScale.kt:24-31` | `animateFloatAsState` | `tween(Fast 140, Standard)` | TV/键盘焦点缩放 1.05× |
| `DelayedLoadingIndicator.kt:45-49` | `AnimatedVisibility` | `fadeIn(tween(Standard 160, EmphasizedDecelerate))` / `fadeOut(tween(Micro 120, EmphasizedAccelerate))` | 加载指示器淡入淡出 |
| `AppTopBar.kt:83-91` | `AnimatedContent` | 进 `fadeIn(Standard 160, EmphasizedDecelerate)` / 出 `fadeOut(Fast 140, EmphasizedAccelerate)` | 标题切换两元素交叉淡入淡出 |
| `BreadcrumbBar.kt:64-70` | `animateScrollTo` | 延迟 `BreadcrumbScroll 60` + `MotionSpring.Smooth` | 唯一 spring 使用点 |
| `MediaThumbnail.kt:88-101` | `animateFloatAsState`（alpha） | `tween(Slow 320, Emphasized)` | 缩略图淡入 |
| `AppNavHost.kt:308-311` | 页面转场 `fadeIn/fadeOut` | 进 `Standard 160` / 出 `Fast 140`，EmphasizedDecelerate/Accelerate | 页签根路由 |
| `AppNavHost.kt:358-373` | 页面转场 `fade + slideInHorizontally`（`it/12` 与 `-it/24`） | 淡入 Comfortable 180 / 位移 Entrance 220 / 淡出 Standard 160 / 位移 Fast 140 | 下钻 push/pop |
| `AppNavHost.kt:552-579` | 播放页转场 `fade + scaleIn/scaleOut`（0.92 / 0.96） | 180/220/140 | 缩放转场 |
| `AppFocusIndication.kt:224-229` | 按压覆盖层立即绘制（无动画） | 无 | pressed 布尔直切 |
| `ChoiceChip.kt:126-148` 等 | 选中/禁用状态色立即切换（无动画） | 无 | 控件状态变化无过渡 |

未发现 `Crossfade`、`updateTransition`、`infiniteRepeatable`、`rememberInfiniteTransition`、`Animatable`。

### 5.3 动效问题清单

| 编号 | 问题现象 | 实现位置 | 根因 | 建议修法 | 归属 |
|---|---|---|---|---|---|
| F-24 | 动效体系以 M3 tween 与 M3 Emphasized 曲线为主；spring 仅 1 个 `Smooth` 且只用于面包屑滚动；存在 320ms 超长淡入与 4 条曲线，与「spring 为主、120–220ms」冲突 | `Motion.kt:16-58`；`MediaThumbnail.kt:90` | 直接搬用 M3 动效 token | 重建 `Motion`：`springFast` / `springDefault` / `springGentle`（或 `spring(dampingRatio, stiffness)` 3 档，视觉时长 120–220ms）+ 最多 1 条退出缓动；所有引用点迁移；缩略图淡入压到 ≤220ms | W0 基座 |
| F-25 | 顶栏标题切换用 `AnimatedContent` 在两个独立 `Text` 间交叉淡入淡出，违反「同一元素过渡，禁止两个元素交叉淡入淡出」 | `AppTopBar.kt:83-101` | 使用 M3 AnimatedContent 模板 | 改为单个 `Text` 文本直接更新（配短淡入/轻微位移由同一节点承载），或整块顶栏标题层做单节点过渡 | W0 基座 |
| F-26 | 转场两套且带缩放：页签根路由只有 fade（160/140），下钻路由 fade+slide（220/180/160/140）系数写死 `it/12`、`it/24`；播放页进入 `scaleIn(0.92)` / 退出 `scaleOut(0.96)` 属缩放转场 | `AppNavHost.kt:302-313,358-373,552-579` | NavHost 逐路由手写 transition | 抽象 2 个转场预设（tab 切换：淡入/轻微位移单节点；下钻：位移+淡入）并用 spring 参数；删除播放页 scale 转场或降到 ≥0.98；系数入 token | W0 基座 |
| F-27 | 按压反馈无动画：`AppFocusIndication` 收到 PressInteraction 直接布尔翻转重绘 16%+12% 覆盖层 | `AppFocusIndication.kt:194-210,224-242` | 自定义 Indication 用即时状态 | 在节点内用 `Animatable`/`animateFloatAsState` 驱动按压透明度（spring 短时长），且与焦点环共用状态；保持节点稳定不重建 | W0 基座 |
| F-28 | 覆盖缺口：列表项入场、底栏/侧栏显隐、弹层/对话框/菜单/Tooltip/Snackbar 均无统一动效 token；物料间表现不一致 | 组件层全部；`AppSnackbarHost.kt`、`AppAlertDialog.kt`、`AppDropdownMenu.kt`、`AppTooltip.kt` | 动效只做到页面转场与加载 | W0 增加语义动效映射（`enter`、`exit`、`expand`、`sheet`、`listItem`、`press`、`focus`），基座组件统一调用 | W0 基座 |
| F-29 | 焦点缩放两套实现：`tvFocusScale` tween 140ms（手机/键盘路径），TV 组件另由 tv-material 内置 `scale`（`TvCard`/`TvButton`/`TvMediaListRow`）驱动 | `FocusScale.kt:21-35`；`TvCard.kt:102`；`TvButton.kt:66,127`；`TvMediaListRow.kt:282` | 手机组件与 tv-material 组件双轨 | 主题收敛后统一一套焦点缩放实现（或统一 spring 参数），确保 TV/键盘一致；数值归 `AppFocusDefaults` | W0 基座 |
| F-30 | 控件状态变色无过渡：Chip 选中/未选、按钮禁用态、输入框聚焦描边均瞬时变色；与主题切换 180ms 过渡不协调 | `ChoiceChip.kt:126-148`；`AppOutlinedTextField.kt:134-152`；`AppButtons.kt:94-95,143-148` | 直接读取状态色 | 提供 `animateAppColor` 包装并按 `MotionSpring` 短时长过渡；选中/聚焦/禁用状态一致 | W0 基座 |

---

## 6. 组件（ui/components 与 tv/）

详见文末「现有资产清单」。以下为结构性问题。

| 编号 | 问题现象 | 实现位置 | 根因 | 建议修法 | 归属 |
|---|---|---|---|---|---|
| F-31 | 死代码 4 个组合函数：`AppCardClickableContainer`（0 生产调用）、`AppDialogTitle`（0 生产调用）、`TvButton` 与 `TvOutlinedButton`（0 生产调用），仅被门禁测试/文档引用，测试反而保护死代码 | `AppCardContainer.kt:48-72`；`AppAlertDialog.kt:58-70`；`tv/TvButton.kt:42-151`；测试 `ComponentRound14GateTest.kt:77`、`ComponentRound11GateTest.kt:48`、`TvComponentsGateTest.kt:150` | 组件先建后用/页面未迁移，门禁只检查文件存在 | W0 决定保留并接入真实页面，或删除并同步删改对应测试；同步更新 `ui/components/CLAUDE.md` | W0 基座 |
| F-32 | 重复实现四组：① 手机按钮 `Surface+clickable`（`AppButtons`/`AppTextButton`）与 TV 按钮 `tv-material Button/OutlinedButton`；② 媒体行 `MediaListRow` 与 `TvMediaListRow` 复制缩略图+角标+进度条+标题高亮（`MediaListRow.kt:223-252` vs `TvMediaListRow.kt:229-263`）；③ 芯片 `ChoiceChip` 与 `FilterToggleChip` 复制布局/padding/勾选图标（`ChoiceChip.kt:164-228` vs `FilterChips.kt:56-116`）；④ Snackbar `AppUndoSnackbarHost` 仅转发 `AppSnackbarHost`（`AppUndoSnackbar.kt:48-54`） | 上述文件 | 无共享原子拆分；TV 走独立组件库 | 抽出 `MediaThumbForeground`、`ChipSurface` 等原子；`FilterToggleChip` 改为 `ChoiceChip` 的模式参数；`AppUndoSnackbarHost` 收为唯一宿主别名或删除；TV 视觉统一到同一套 token 后仅保留焦点差异 | W0 基座 |
| F-33 | 卡片描边策略与设计方向冲突：静态卡片 `AppCardContainer` 带 `borderSubtle` 1dp 外框；`MediaThumbnail` 默认 `showBorder=true`；设计方向要求「发丝描边只用于可单独操作的对象，静态容器靠留白与极弱底色」 | `AppCardContainer.kt:36,64`；`MediaThumbnail.kt:53,72-75` | 旧规范「全部描边」遗留 | 默认去静态边框（纯底色/留白分组）；可点卡片保留 1dp `controlBorder` 或仅按下/焦点态描边；缩略图默认 `showBorder=false` | W0 基座 |
| F-34 | 多个基础组件仍是 M3 默认观感：`AppTopBar` 基于 `TopAppBar`；`AppAlertDialog` 基于 M3 `AlertDialog`（默认 `AlertDialogDefaults.TonalElevation` 未归零）；`AppDropdownMenu` 保留 3dp `shadowElevation`；`AppSnackbarHost` 基于 M3 `Snackbar` 反色容器；`AppOutlinedTextField` 基于 `BasicTextField` 手绘；`AppTooltip` 基于 M3 `PlainTooltip` | `AppTopBar.kt:78-141`；`AppAlertDialog.kt:87-92,127`；`AppDropdownMenu.kt:93-112`（`MenuShadowElevation=3dp`，`ComponentTokens.kt:103`）；`AppSnackbarHost.kt:77-92`；`AppOutlinedTextField.kt:88-261`；`AppTooltip.kt:55-71` | 以 M3 组件为容器只换色 | W0 重建视觉：顶栏/对话框/菜单/提示/输入/气泡全部改为自有基础组件 + 新 token；去投影与 M3 tonal elevation；`AppOutlinedTextField` 更名 `AppTextField`（实为填充式） | W0 基座 |
| F-35 | 菜单/对话框圆角与目标冲突：对话框 `extraLarge` 24dp、菜单 `medium` 16dp、Snackbar `small` 12dp 混用三档；对话框无下拉关闭替代 | `AppAlertDialog.kt:86,234`；`AppDropdownMenu.kt:63`；`AppSnackbarHost.kt:80` | 直接沿用 M3 Shapes 槽位 | 随 F-16 统一定档：菜单/输入 12、卡片 16、对话框改底部弹层（20） | W0 基座 |
| F-36 | 图标按钮/文本按钮默认语义与样式冗余：`AppTextButton` 默认 `ButtonDefaults.textButtonColors()`（M3 主色），覆盖方多；`AppPrimaryButton` 禁用态用 `surfaceElevated + textTertiary`，次级 `AppSecondaryButton` 与 `AppTextButton` 边界不清 | `AppTextButton.kt:44-49`；`AppButtons.kt:94-95,143-166` | 三套按钮 API 并行 | W0 收敛为 Button（primary / secondary / ghost / destructive）4 变体 + 单一 `AppButton`，删除冗余重载 | W0 基座 |
| F-37 | 组件内硬编码几何/透明度常量未进 token：`PlayerSeekBar` 光晕半径 ×1.9、拖拽轨高/滑块半径引用 `AppPlayerLayout`，`AppFocusDefaults` 2/3/0.5dp，`AppSpinner` 三档线宽，进度条分隔带 1dp | `PlayerSeekBar.kt:344`；`AppFocusIndication.kt:40-72`；`ComponentTokens.kt:106-115` | 组件级数值即兴写入 | 全量收进 `AppComponentTokens`；加 lint/门禁禁止组件文件出现字面 dp（token 文件白名单） | W0 基座 |
| F-38 | TV 顶栏隐藏返回按钮且标题区不可聚焦（`!televisionDevice` 才渲染），TV 下依赖遥控器系统返回 | `AppTopBar.kt:113-126` | 认为 TV 有物理返回键 | 核实 TV 返回可达性；若需显式入口，提供 TV 可聚焦返回项或纳入焦点组 | W0 基座 |
| F-39 | 组件参数/命名不一致：`AppDropdownMenu(returnFocusRequester)` vs `AppAlertDialog(returnFocusRequester)` vs `rememberFocusReturnOnDismiss(restoreRequester)` 同一概念三种参数名；`AppFocusIconButton` 为 `internal` 而多数组件 `public`，公共面不规则 | `AppDropdownMenu.kt:55`；`AppAlertDialog.kt:94,239,328`；`AppFocusIconButton.kt:29` | 无组件 API 规范 | W0 定组件 API 约定（统一命名 `focusReturnRequester`、可见性、默认参数、slot 命名），同步重写 L2 | W0 基座 |

---

## 7. 提示通道

| 通道 | 当前用法 | 位置 | 可滑动关闭 | 备注 |
|---|---|---|---|---|
| Snackbar | `AppSnackbarHost` 包 M3 `SnackbarHost`，反色容器 + `small` 圆角 + 关闭按钮 `AppFocusIconButton`（仅 `withDismissAction=true` 显示） | `AppSnackbarHost.kt:32-93`；`AppUndoSnackbar.kt:48-76` | 否 | `showAppUndoSnackbar` 调 `showSnackbar(message.text)` / `showSnackbar(message, actionLabel, duration=Long)`，未传 `withDismissAction`，无关闭按钮也无滑动关闭 |
| Undo Snackbar | `AppUndoSnackbarMessage`（Info/Undoable）、`showAppUndoSnackbar`（先 dismiss 当前再显示）、`AppUndoSnackbarHost`（纯转发） | `AppUndoSnackbar.kt:19-76` | 否 | 撤销操作只在点「撤销」时恢复；无数据软删除基础设施在组件层 |
| 统一消息模型 | `AppUiMessage`（文本/资源/复数/撤销描述） + `toAppUndoSnackbarMessage` | `AppUiMessage.kt:20-99` | — | 与 `AppUndoSnackbarMessage` 两套模型并存 |
| Toast | 系统 `Toast.makeText`：深链错误、外部媒体不支持/超限/无进度、继续观看空态 | `DeepLinkNavigator.kt:127`；`ExternalMediaResolver.kt:34,48,77,90`；`ShortcutNavigator.kt:79`（范围内 6 处；全仓 12 处） | 否（系统 Toast 不可滑） | 无主题、无撤销、不受统一入口管理 |
| AlertDialog | 仅 `AppAlertDialog`（标准重载 + 自定义 content 重载）封装 M3 `AlertDialog`/`BasicAlertDialog`；默认 24dp 圆角、`surfaceElevated`、默认 tonalElevation；TV/键盘初始焦点与归还逻辑 | `AppAlertDialog.kt:78-299` | 否 | 不可下滑关闭；未优先引导为底部弹层；全仓 34 处调用 |
| ModalBottomSheet | components 下无共享封装，仅 `appSheetWindowInsets()`；各页直接用 M3 `ModalBottomSheet`（范围内无调用点；全仓 3 处：`NetworkMediaDialog.kt:341`、`FolderTagDialog.kt:146`、`PlayerSheets.kt:84`） | `AppWindowInsets.kt:63-67` | 依 M3 默认手势（未统一配置） | 三处各自配置圆角/样式 |
| 内联状态提示 | `AppStatusMessage`（ERROR/WARNING 图标+色） | `AppStatusMessage.kt:33-67` | — | 非模态，不涉及关闭 |

问题：

| 编号 | 问题现象 | 实现位置 | 根因 | 建议修法 | 归属 |
|---|---|---|---|---|---|
| F-40 | Snackbar 不可滑动关闭、撤销型提示默认无关闭按钮，只能等超时 | `AppSnackbarHost.kt:43-93`；`AppUndoSnackbar.kt:62-70` | 直接包 M3 `SnackbarHost`，未做 swipe | 自建 `AppSnackbarHost`：支持左右/上滑 `SwipeToDismissBox`（或自定义拖拽）关闭；`showAppUndoSnackbar` 传 `withDismissAction = true`；整体入场/退场走新动效 token | W0 基座 |
| F-41 | 6 处系统 Toast（全仓 12 处）处理用户可见错误/提示，不可滑、无主题、与 Snackbar 体系割裂 | `DeepLinkNavigator.kt:127`；`ExternalMediaResolver.kt:34,48,77,90`；`ShortcutNavigator.kt:79` | 导航适配层无 UI host 直接调系统 API | 建立全局消息总线（`AppMessenger`/`SharedFlow`）由 AppNavHost 层 `AppSnackbarHost` 消费；导航层只发事件不直接 `Toast`；门禁禁止 `Toast.makeText` | W0 基座 / W3 |
| F-42 | 对话框强制模态且不可下滑关闭；未遵循「优先可下滑关闭底部弹层」；默认 tonalElevation 未归零 | `AppAlertDialog.kt:87-92,127-221,234-237,258` | 以 M3 AlertDialog 为唯一对话框 | 基座提供 `AppBottomSheet`（下滑关闭、拖柄、圆角 20、insets、动效）与极简 `AppAlertDialog`（仅确认/输入，`tonalElevation = 0`，明确场景清单）；页面迁移 | W0 基座 |
| F-43 | 无共享底部弹层组件，3 处页面各自直连 M3 `ModalBottomSheet`，样式/圆角/关闭行为难统一 | `AppWindowInsets.kt:58-78`（仅 insets helper）；页面 3 处见上表 | 弹层逻辑留在页面 | W0 提供 `AppBottomSheet` 封装（统一 shape、contentWindowInsets、拖柄、下滑关闭、焦点归还、动效），页面只写内容 | W0 基座 |
| F-44 | 提示视觉四套并行：Snackbar 反色 M3、AlertDialog surfaceElevated、Toast 系统、内联 AppStatusMessage；`AppUiMessage` 与 `AppUndoSnackbarMessage` 双模型 | `AppSnackbarHost.kt`、`AppAlertDialog.kt`、`AppStatusMessage.kt`、`AppUiMessage.kt:20-99`、`AppUndoSnackbar.kt:19-46` | 多轮迭代各起一套 | 统一提示 token（容器/文字/描边/圆角）与单一消息模型；`AppUndoSnackbarMessage` 合并入 `AppUiMessage` 或反向 | W0 基座 |

---

## 8. 触觉反馈

| 位置 | 现状 | 说明 |
|---|---|---|
| `AppHaptics.kt:13-30` | `perform` / `light`（TextHandleMove）/ `confirm`（LongPress）/ `warning`（LongPress） | 语义封装存在，但 `confirm` 与 `warning` 同为 `LongPress` 不可区分，无「选择切换/主操作/破坏操作」档；无全局开关/系统设置读取 |
| `PlayerSeekBar.kt:264,269` | 直接 `haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)` | 绕过 `AppHaptics`；仅拖动起步与端点吸附 |
| `AppButtons.kt`、`AppFocusIconButton.kt`、`AppClickableSurface.kt`、`AppTextButton.kt`、`ChoiceChip.kt`、`FilterChips.kt`、`AppDropdownMenuItem.kt`、`MediaListRow.kt`、`AppAlertDialog.kt`、`RootTabShell.kt` 等 | **0 触觉** | 所有通用可点击控件无震动反馈 |
| `ui/player/PlayerHaptics.kt:19`（范围外） | `AppHaptics.perform` 唯一生产调用方 | 仅播放器 |

| 编号 | 问题现象 | 实现位置 | 根因 | 建议修法 | 归属 |
|---|---|---|---|---|---|
| F-45 | 触觉基础设施未接入任何通用控件；PlayerSeekBar 直接调用平台 API 绕过 `AppHaptics` | `AppHaptics.kt:13-30`；`PlayerSeekBar.kt:264,269`；上述通用组件 | 触觉只在播放器零散使用 | 在基座可点击组件（按钮/图标按钮/卡片/芯片/菜单项/行/页签）统一注入 `LocalHapticFeedback` + `AppHaptics`；`PlayerSeekBar` 改走 `AppHaptics.light`；门禁要求共享交互组件全部有触觉调用 | W0 基座 |
| F-46 | `AppHaptics` 分档不完整：缺普通点击/选择切换/主操作/破坏操作四档语义，confirm 与 warning 同为 LongPress；无遵循系统触觉设置的全局开关 | `AppHaptics.kt:22-29` | 早期只为播放器临时定义 | 定义 `click` / `select` / `primary` / `destructive` 四档映射到 `HapticFeedbackType`（或 `View.performHapticFeedback` 常量，按 API 兼容）；从 Settings 读取触觉开关并作为 CompositionLocal 全局生效 | W0 基座 |

---

## 9. 图标按钮长按说明 / Tooltip

| 项 | 现状 | 位置 |
|---|---|---|
| 机制 | `AppFocusIconButton(onClick, modifier, enabled, focusCornerRadius, tooltip: String? = null, tooltipDescription: String? = null, content)`；`tooltip` 为空/空白时**不包装** `AppTooltip` 直接渲染按钮 | `AppFocusIconButton.kt:29-71` |
| Tooltip 实现 | `AppTooltip(label, description, content)` 包 M3 `TooltipBox` + `PlainTooltip`（`inverseSurface` 容器、`bodySmall`），通过 `hoverable` + `collectIsHoveredAsState` 与 `onFocusChanged` 触发 `show()/dismiss()`，`isPersistent = false` | `AppTooltip.kt:32-73` |
| 覆盖率 | 全仓 50 处 `AppFocusIconButton(` 调用，仅 17 行传 `tooltip =`（约 34%）；`AppTopBar` 返回按钮不传 tooltip；`AppSortMenu`/`AppPlayQueueMenu` 触发按钮不传 tooltip（仅有 contentDescription） | grep 统计；`AppTopBar.kt:115-124`；`AppSortMenu.kt:84-96`；`AppPlayQueueMenu.kt:59-73` |
| 非图标按钮 | 其余 `AppTextButton`/`AppPrimaryButton`/`AppSecondaryButton`/`AppClickableSurface`/`ChoiceChip` 无长按说明机制 | — |

| 编号 | 问题现象 | 实现位置 | 根因 | 建议修法 | 归属 |
|---|---|---|---|---|---|
| F-47 | 长按说明覆盖不足：`tooltip` 可选默认 null，约 66% 图标按钮调用未传；无自动门禁扫描缺说明 | `AppFocusIconButton.kt:34,66-70`；调用点统计如上 | API 容许可选 + 无门禁 | 将 `tooltip` 设为必填（或 `contentDescription` 自动作为 fallback label）；`AppTopBar` 返回、排序、队列菜单补传；新增单测扫描所有 `AppFocusIconButton` 调用必须带 tooltip；`AppTooltip` 统一由组件内部默认挂载 | W0 基座 |
| F-48 | Tooltip 外观与触发为 M3 模板：`PlainTooltip` 反色胶囊；悬停/焦点由 `LaunchedEffect` 直接调用 `show/dismiss`，未定义显示延迟 token，长按依赖 M3 内部手势不可控；非图标按钮无长按说明入口 | `AppTooltip.kt:41-72` | 直接包 M3 TooltipBox | 按新视觉自建气泡组件（surfaceHigh 底 + 发丝边/极弱影 + 12dp 圆角）；定义 hover 延迟/长按时长 token；提供 `Modifier.appLongPressHint` 用于非图标可操作对象 | W0 基座 |

---

## 10. 导航与 Widget 专项

| 编号 | 问题现象 | 实现位置 | 根因 | 建议修法 | 归属 |
|---|---|---|---|---|---|
| F-49 | 一级页签选中态只靠文字/图标颜色（textPrimary vs textTertiary），无指示器或图标填充，弱可辨；底栏顶部 1dp 分隔线 + surface 底；标签 `labelSmall` 11sp；侧栏宽 80dp/项高 56dp、底栏 64dp 为散落几何 | `RootTabShell.kt:109-169,171-225`；`Spacing.kt:93-109` | 极简尝试但缺少选中视觉线索规范 | W0 导航规范：保持克制但给选中态明确线索（图标填充/指示点/文字加粗三选一，配 token）；几何 token 复核；底栏/侧栏动效统一 | W0 基座 |
| F-50 | 页签图标语义冲突：LIBRARY 用 `FolderOpen`（与文件夹、空封面、拼图占位同义） | `RootTab.kt:21` | 图标复用（并入 F-20） | 换专用媒体库图标；收藏 `StarBorder` 与收藏按钮一致可保留 | W0 基座 |
| F-51 | Widget 自成一套主题与排版：9 个 `widget_background_*` drawable + `widgetThemeStyle` 9 路 `when`；复制 `relativeLuminance/contrastRatio/mixColors` 私有实现；`widget_colors.xml` / `values-night/widget_colors.xml` 硬编码 Zinc 色值；`widget_continue_watching.xml` 硬写 14sp/12sp/12sp、`sans-serif-medium`、padding 16/12dp、间距 2/8/4dp | `widget/WidgetThemeStyle.kt:52-142`；`res/drawable/widget_background_*`（9 个）；`res/values/widget_colors.xml`；`res/layout/widget_continue_watching.xml` | Widget 在 XML/RemoteViews 层手写主题，未消费新 token | 主题收敛后 Widget 改为 `mode + accent` 解析：背景/文字/图标/进度色由同一调色板工厂产出，`RemoteViews.setInt(view, "setBackgroundColor", …)` 或单一可着色背景，删除 9 个 drawable；删除重复对比函数改用共享工具；字阶与尺寸对齐新 token（14→15 或 13、12→13/11 按新档位） | W0 基座 |
| F-52 | Widget 无主题化 tint 保障与九套色板同步负担：API 26–30 进度条固定中性色 drawable，API 31+ 动态 tint；每增一套主题需同步 drawable/XML/映射表 | `WidgetThemeStyle.kt:132-142`；`ContinueWatchingWidgetProvider.kt:543-584`；`res/drawable/widget_progress_drawable.xml` | 主题数硬编码 | 主题数收敛为 4 模式 × ≤4 强调色后，Widget 只需按模式+强调色生成 ARGB，不再维护 N 份资源 | W0 基座 |

---

## 11. 最严重 5 条

1. **F-01 / F-02**：9 套整包主题 + 写死强调色 + AMOLED 做成独立主题，与「4 档模式 × ≤4 强调色」结构不兼容；这是色板、Widget、派生对比色的共同根因。
2. **F-10 / F-09**：字阶未成体系（12 角色 11 字号），且分组标题 `SectionHeader` 与条目标题 `MediaListRow` 同为 `titleMedium` 17sp SemiBold，直接造成 B2 的层级事故。
3. **F-24 / F-25 / F-26**：动效体系是 M3 tween 曲线而非 spring；顶栏 `AnimatedContent` 双元素交叉淡入淡出、页面转场带 0.92 缩放，与 A5 动效方向正面冲突。
4. **F-45 / F-46**：触觉基础设施 `AppHaptics` 未被任何通用可点击控件使用，分档不全且不读系统设置，A4 基本空白。
5. **F-47 / F-40 / F-41 / F-42**：图标按钮 Tooltip 覆盖约 34%（`tooltip` 可选）、Snackbar 不可滑动关闭且撤销提示无关闭按钮、6 处系统 Toast 游离、AlertDialog 不可下滑关闭且无共享底部弹层，A1/A3 均未达标。

---

## 12. 现有资产清单（theme 与 components 每个文件一行）

调用点数量为全仓 `app/src/main`（不含预览文件与测试）的近似调用行数；标注「规则/工具」的为被引用行数。

### 12.1 ui/theme/

| 文件 | 职责 | 调用点数量 |
|---|---|---|
| `ui/theme/AppFocusIndication.kt` | 统一焦点环 + 全局按压覆盖层（IndicationNodeFactory），手机 2dp 双色描边、TV/键盘 3dp+2dp 外圈+16% 底色；`rememberAppFocusIndication` / `rememberAppFocusIndicationForShape` | 合并调用：`rememberAppFocusIndication` 14 处、`ForShape` 57 处 |
| `ui/theme/AppIcons.kt` | 69 个自建 Lucide 风格 `ImageVector` 唯一图标源（24dp/2dp/Round） | 图标引用数百处（全仓 `AppIcons.` 引用见 4.2 / 统计：FolderOpen 18、Check 18、MusicNote 17 等）；2 个未用 |
| `ui/theme/Color.kt` | 9 套 `AppColors` 调色板、`MediaOverlayTokens`、`PlaceholderCoverTokens`、`AppTransparent`、对比度派生扩展、`toColorScheme`、`withHighContrast`、`LocalAppColors` / `appColors` | `appColors` 987 处、`MediaOverlayTokens` 119 处、`overlayAccent` 11 处、`controlBorder` 23 处、`tabular` 另计 121 处 |
| `ui/theme/ComponentTokens.kt` | 组件级/页面级尺寸、圆角、描边、进度条、菜单阴影、播放器布局 token（`AppComponentTokens`、`AppLayout`、`AppList`、`AppHomeLayout`、`AppThemePreviewTokens`、`AppCard`、`AppSettingsLayout`、`AppPlayerLayout`） | `AppComponentTokens` 296 处 |
| `ui/theme/ControlColors.kt` | 表单控件配色封装 `appSwitchColors` / `appCheckboxColors` / `appRadioButtonColors` / `appSliderColors` 与 `mediaPrimaryButtonColors` | Switch 4、Checkbox 3、Radio 2、Slider 7、`mediaPrimaryButtonColors` 2 |
| `ui/theme/DesignSystemPreviews.kt` | 设计系统 @Preview 画廊（19 个预览：主题、字号、组件态、对话框、底部弹层、焦点、高对比等） | 仅预览，无生产调用 |
| `ui/theme/FocusScale.kt` | `Modifier.tvFocusScale`：TV/键盘焦点态 1.05× 绘制期缩放，触屏透传 | `tvFocusScale` 20 处 |
| `ui/theme/FormFactorPreviews.kt` | 多形态因子 @Preview 样本（17 个预览：Phone/Foldable/Tablet/Desktop × 组件） | 仅预览，无生产调用 |
| `ui/theme/IconSize.kt` | `AppIconSize` 13 档图标尺寸与 5 个语义别名 | `AppIconSize` 192 处 |
| `ui/theme/Motion.kt` | `MotionDuration`（7 档）、`MotionEasing`（4 条 M3 曲线）、`MotionSpring.Smooth`（1 个 spring） | `MotionDuration` 79 处、`MotionEasing` 76 处、`MotionSpring` 2 处 |
| `ui/theme/Spacing.kt` | `Spacing` 4dp 阶梯、`AppSpacing` 语义间距、`AppSize` 组件尺寸、`AppThreshold` 布局阈值 | `AppSpacing` 539 处、`Spacing` 609 处、`AppSize` 79 处、`AppThreshold` 11 处 |
| `ui/theme/Theme.kt` | `OneFrameTheme(themeId, followSystemTheme, fontScale)` 主题入口：明暗解析、高对比文字监听、颜色过渡、字体倍率、注入 `LocalIndication` 与 M3 `MaterialTheme` | `OneFrameTheme` 30 处 |
| `ui/theme/Type.kt` | `AppTypography`（12 角色）、`AppShapes`（5 档圆角）、`tabular()`、TV 字号倍率 `computeCombinedFontScale` | `AppShapes` 2 处、`AppTypography` 1 处（经 `MaterialTheme.typography` 访问） |
| `ui/theme/CLAUDE.md` | L2 模块地图 | 文档 |

### 12.2 ui/components/

| 文件 | 职责（对外 API） | 调用点数量 |
|---|---|---|
| `AppAlertDialog.kt` | 统一对话框 `AppAlertDialog`（标准重载 + 自定义 content 重载）、`AppDialogTitle`（**未使用**）、`AlertDialogInitialFocus`、`rememberFocusReturnOnDismiss` | `AppAlertDialog` 34 处；`AppDialogTitle` 0；`rememberFocusReturnOnDismiss` 6 处（含组件内部） |
| `AppButtons.kt` | `AppPrimaryButton(text, onClick, modifier, enabled, loading, leadingIcon, height)`、`AppSecondaryButton(text, onClick, modifier, enabled, leadingIcon, height, destructive)` | `AppPrimaryButton` 54、`AppSecondaryButton` 34 |
| `AppCardContainer.kt` | `AppCardContainer(modifier, elevated, padding, content)` 静态卡片；`AppCardClickableContainer`（**未使用**）可点卡片 | `AppCardContainer` 4 处；`AppCardClickableContainer` 0 |
| `AppClickableSurface.kt` | `AppClickableSurface(onClick, modifier, enabled, shape, color, contentColor, border, focusCornerRadius, onClickLabel, content)` 可点击 Surface 焦点包装 | 12 处 |
| `AppDropdownMenu.kt` | `AppDropdownMenu(expanded, onDismissRequest, modifier, returnFocusRequester, focusCornerRadius, content)`；`AppDropdownMenuItem(text, onClick, modifier, leadingIcon, trailingIcon, enabled, contentPadding)` | 菜单 10 处、菜单项 28 处 |
| `AppFocusIconButton.kt` | `internal AppFocusIconButton(onClick, modifier, enabled, focusCornerRadius, tooltip, tooltipDescription, content)` 唯一允许的图标按钮 | 50 处（其中带 tooltip 17 处） |
| `AppFocusRing.kt` | `Modifier.appFocusRing(interactionSource, cornerRadius, drawPressOverlay)` / `Modifier.appFocusRingForShape(interactionSource, shape, drawPressOverlay)` 焦点环 modifier 辅助 | `appFocusRing` 9、`appFocusRingForShape` 2 |
| `AppHaptics.kt` | `AppHaptics.perform / light / confirm / warning` 触觉语义封装 | 直接调用 0（仅 `ui/player/PlayerHaptics.kt:19` 经 `perform` 使用） |
| `AppMediaCard.kt` | `AppMediaCard(title, uri, mediaType, modifier, durationMs, progressFraction, highlightQuery, thumbnailAspectRatio, shape, thumbnailShape, thumbnailIconSize, durationBadgePadding, titleStyle, titleColor, thumbnailOverlay, subtitle, meta)` 共享媒体卡片 | 4 处（含内部/TV） |
| `AppNavigationBackHandler.kt` | `AppNavigationBackHandler(enabled, state, onBackCancelled, onBack)`、`rememberAppBackState()`、`backGestureProgress` 返回手势入口 | 6 处 / 3 处 / 3 处 |
| `AppOutlinedTextField.kt` | `AppOutlinedTextField(value, onValueChange, modifier, enabled, singleLine, isError, label, placeholder, supportingText, errorMessage, leadingIcon, leadingIconContentDescription, trailingIcon, keyboardOptions, keyboardActions, textStyle, shape)` 填充式输入框 + 纯规则 | 16 处 |
| `AppPlayQueueMenu.kt` | `AppPlayQueueMenuItem(label, icon, onClick, stateDescription, enabled, destructive)`、`AppPlayQueueMenu(triggerIcon, triggerContentDescription, triggerStateDescription, groups, modifier, visible, triggerFocusRequester)` | 菜单 2 处、数据项 8 处 |
| `AppSnackbarHost.kt` | `AppSnackbarHost(hostState, modifier)` 主题化 Snackbar 宿主 | 12 处（含 Undo 宿主转发） |
| `AppSortMenu.kt` | `AppSortMenu(sortField, sortDirection, onSortFieldChange, onSortDirectionChange, modifier, footer)` 与标签映射函数 | 3 处 |
| `AppSpinner.kt` | `AppSpinner(modifier, size, strokeWidth, color)` 与 `AppSpinnerDefaults` 三档尺寸/线宽 | `AppSpinner` 9 处、`AppSpinnerDefaults` 23 处 |
| `AppStatusMessage.kt` | `AppMessageSeverity(ERROR/WARNING)`、`AppStatusMessage(text, severity, modifier)` 内联状态提示 | 8 处 |
| `AppTextButton.kt` | `AppTextButton(onClick, modifier, enabled, shape, colors, border, contentPadding, content)` 文本按钮焦点包装 | 97 处 |
| `AppTooltip.kt` | `internal AppTooltip(label, description, content)` 长按/悬停/焦点提示包装 | 6 处（`AppFocusIconButton` + `PlayerCenterControls`） |
| `AppTopBar.kt` | `AppTopBar(title, modifier, subtitle, onBack, backContentDescription, actions)` 统一顶栏 | 14 处 |
| `AppTopBarMetrics.kt` | 顶栏高度/换行纯规则 `shouldWrapAppTopBarText`、`computeAppTopBarExpandedHeight` 与常量 | 被 `AppTopBar` / `AppWindowInsets` 引用（内部规则） |
| `AppUiMessage.kt` | `AppUiMessage`、`AppUiUndoAction`、`appUiText`、`appUiResource`、`resolveText`、`asComposableText`、`toAppUndoSnackbarMessage` 消息模型 | 5 处（模型/映射） |
| `AppUndoSnackbar.kt` | `AppUndoSnackbarMessage`（Info/Undoable）、`appSnackbarMessage`、`AppUndoSnackbarHost`、`showAppUndoSnackbar`、`resolveAppSnackbarText` | 宿主 3 处、展示 4 处 |
| `AppWindowInsets.kt` | `appTopSafeInsets()`、`appSheetWindowInsets()`、`appTopBarHeight(hasSubtitle)`、`LocalAppOverscanInsetsConsumed` | `appTopSafeInsets` 10、`appSheetWindowInsets` 3、`appTopBarHeight` 2 |
| `AppWindowSize.kt` | `AppWindowSize`、`rememberAppWindowSize()`、`rememberScreenWidthClass()`、`appWindowSize` 纯规则 | 9 处 |
| `BreadcrumbBar.kt` | `BreadcrumbBar(crumbs, onNavigate, modifier)` 横向路径导航 | 4 处 |
| `ChoiceChip.kt` | `ChoiceChip(text, selected, onClick, modifier, shape, role, enabled)` + content 槽重载；共享 `appChipColors` / `appChipContainer` 等内部规则 | 32 处（含 FilterChips 内部） |
| `DelayedLoadingIndicator.kt` | `DelayedLoadingIndicator(modifier, delayMillis, size)` 延迟淡入加载指示器 | 9 处 |
| `EmptyState.kt` | `EmptyState(icon, title, description, modifier, iconTint, iconContainer, action)` 空/错误状态 | 37 处 |
| `FilterChips.kt` | `FilterToggleChip(text, checked, onCheckedChange, modifier, shape, expand, role, enabled)`、`TagFilterChip(tags, selectedTagId, onTagFilterChange, modifier)` | 开关 5 处、标签 4 处 |
| `FolderCoverLayout.kt` | `FolderCoverLayout` 枚举与 `folderCoverLayoutFor` 纯规则（0/1-2/≥3 视频分档） | 被 `FolderCoverMosaic` 引用（规则） |
| `FolderCoverMosaic.kt` | `FolderCoverMosaic(covers, seed, modifier, generatedIconSize)` 文件夹封面 | 4 处 |
| `HighlightedText.kt` | `HighlightedText(text, query, style, highlightColor, modifier, maxLines, overflow, color)` 关键词高亮文本 | 5 处 |
| `InputDeviceFocus.kt` | TV 判定/输入模式/焦点缩放准入、`interactivePointerIcon`、TV 过扫描边距、`initialFocusGroup`、`releaseFocusOnBack`、`rememberInitialScreenFocusRequester`、焦点请求/归还辅助 | `rememberTelevisionOrKeyboardInput` 41、`rememberTelevisionDevice` 16、`initialFocusGroup` 17、`interactivePointerIcon` 11、`rememberInitialScreenFocusRequester` 4 |
| `M3uPlaylistExportController.kt` | M3U 导出控制器 `rememberM3uPlaylistExport`、会话存储、进程级执行器、`planM3uPlaylistExport` 等纯规则 | 3 处（目录/收藏/历史导出器） |
| `MediaBadges.kt` | `DurationBadge(durationMs, modifier)`、`AppLinearProgress(...)`、`PlaybackProgressBar(progress, modifier, trackColor)` 与 RTL 纯规则 | 角标 3、线性进度 3、续播进度 4（含内部） |
| `MediaListRow.kt` | `MediaListRow(title, uri, mediaType, onClick, modifier, durationMs, progressFraction, stackActions, onClickLabel, contentDescription, highlightQuery, titleAdornment, subtitle, metadata, progressLabel, status, tags, trailing, mainRowModifier, leading, onLongClick, onLongClickLabel, selected, interactionSource)` 共享列表行 | 7 处 |
| `MediaPlaceholderCover.kt` | `MediaPlaceholderCover(seed, icon, modifier, iconSize, showIcon)` 与 `placeholderCoverColors` 生成封面 | 3 处 |
| `MediaRowStackPolicy.kt` | `MediaRowStackPolicy.shouldStackActions(availableWidthDp, fontScale)` 紧凑堆叠阈值纯规则 | 13 处 |
| `MediaStatusIndicators.kt` | `WatchStatusBadge(positionMs, durationMs, modifier, lastPlayedAt)`、`MediaTagChips(tags, onEditTags, modifier)`、`watchStatusLabel` | 徽标 5、标签 5 |
| `MediaThumbnail.kt` | `LocalThumbnailStore`、`MediaThumbnail(uri, mediaType, modifier, shape, contentScale, iconSize, showBorder, showPlaceholderIcon)` | 7 处 |
| `PlayerGestures.kt` | `PlayerGestureHandlers` 数据类、`PlayerGestureLayer(handlers, modifier, enabled, horizontalSeekEnabled, doubleTapEnabled, longPressEnabled)` 手势识别层 | 1 处 |
| `PlayerSeekBar.kt` | `PlayerSeekBar(positionMs, bufferedPositionMs, durationMs, isScrubbing, onScrubStart, onScrub, onScrubEnd, modifier, darkBackground, onScrubCancel, onAccessibilitySeek, scrubPreview, keyboardSeekStepMs)` 播放进度条 + 语义纯规则 | 2 处（玩家 + 预览） |
| `SectionHeader.kt` | `SectionHeader(title, modifier, meta, trailing)` 区块标题与换行纯规则 | 16 处 |
| `SkeletonPlaceholder.kt` | `SkeletonPlaceholder(modifier, shape)`、`HomeSkeletonPlaceholder(modifier, columns)` 静态骨架占位 | 4 处（含内部） |
| `UiAction.kt` | `UiActionResult`、`runUiAction(tag, action, detail, block)`、`launchUiAction(...)` 异步动作执行器 | 19 / 42 处 |
| `tv/TvButton.kt` | `internal TvButton(text, onClick, modifier, enabled, leadingIcon)`、`TvOutlinedButton(...)`（**均未使用**） | 0 / 0 |
| `tv/TvCard.kt` | `internal TvCard(onClick, modifier, cardModifier, onLongClick, enabled, onClickLabel, onLongClickLabel, selected, contentDescription, shape, containerColor, contentColor, content)` TV 卡片容器 | 3 处（内部） |
| `tv/TvComponentPolicy.kt` | `TvComponentVisualPolicy`、`resolveTvComponentVisualPolicy()`、`shouldUseTvComponents(isTelevisionDevice)` 纯规则 | 被 TV 组件引用（`shouldUseTvComponents` 7 处） |
| `tv/TvFolderCard.kt` | `internal TvFolderCard(...)`、`TvSubfolderGridCard(...)` TV 文件夹卡 | 1 / 1 处（预览外为内部） |
| `tv/TvMediaCard.kt` | `internal TvMediaCard(...)` TV 媒体网格卡（复用 `AppMediaCard`） | 1 处 |
| `tv/TvMediaListRow.kt` | `internal TvMediaListRow(...)` TV 媒体列表行（映射 tv-material ListItem） | 1 处 |
| `tv/TvTheme.kt` | `internal TvMaterialThemeScope(content)` 局部 tv-material 主题适配（不替换全局） | 4 处（TV 组件内部） |
| `ui/components/CLAUDE.md`、`ui/components/tv/CLAUDE.md` | L2 模块地图（多处与代码漂移，见 F-06） | 文档 |

### 12.3 ui/navigation/ 与 widget/（范围内其他文件）

| 文件 | 职责 | 调用点数量 / 备注 |
|---|---|---|
| `navigation/AppNavHost.kt` | NavHost、路由、页签切换、转场、深链/外部媒体/快捷方式消费、动态快捷方式刷新 | 应用唯一导航宿主 |
| `navigation/AppCurrentRoute.kt` | 当前顶层路由快照状态单例 | 2 处 |
| `navigation/AppTopBarObstruction.kt` | 顶栏附加遮挡高度状态单例 | 3 处 |
| `navigation/DeepLinkNavigator.kt` | 深链解析与导航适配（含 1 处 Toast） | 深链路由 |
| `navigation/ExternalMediaResolver.kt` | 外部媒体意图解析（含 4 处 Toast） | 外部打开 |
| `navigation/RootTab.kt` | 四个一级页签（route/labelRes/icon） | 被 RootTabShell/AppNavHost 使用 |
| `navigation/RootTabShell.kt` | 底栏/侧栏常驻页签骨架 | 4 处 |
| `navigation/ShortcutNavigator.kt` | 继续观看快捷方式（含 1 处 Toast） | 快捷方式 |
| `navigation/DynamicShortcutUpdater.kt` | 动态快捷方式写入（图标用 `@mipmap/ic_launcher`） | 2 处 |
| `widget/ContinueWatchingWidgetProvider.kt` | 桌面继续观看挂件 Provider（RemoteViews 渲染、主题应用、播放控制） | 挂件入口 |
| `widget/WidgetThemeStyle.kt` | 挂件主题解析（9 套色板映射、对比度混色） | 挂件内部 |
| `widget/WidgetPlaybackInitialization.kt` | 挂件冷启动播放设置应用 | 挂件内部 |
| `widget/WidgetPlaybackSettings.kt` | 挂件播放设置快照纯映射 | 挂件内部 |

---

## 13. 给 W0 的重建输入清单（按优先级）

1. **令牌重建**：`ThemeMode(4) × Accent(≤4)` 二维 → 生成 `AppColors`（收敛 19 字段与派生）；`AppTransparent` 收口；命名统一（F-01～F-08）。
2. **字阶重建**：6 档 11/13/15/17/22/28 + 3 字重；新增 `sectionTitle` / `itemTitle` / `body` / `caption` 语义角色；字距归零（F-09～F-15）。
3. **形状与间距**：4 档圆角 + 发丝描边策略（静态不描边）；间距/几何全 token 化（F-16～F-18）。
4. **图标收敛**：删未用、一图标一义、4 档尺寸、全部显式 size（F-19～F-23）。
5. **动效重建**：3 个 spring token + 1 条退场曲线，120–220ms；替换顶栏/转场动画，补按压与状态过渡（F-24～F-30）。
6. **组件基座**：清死代码、合并重复、去 M3 外观（顶栏/对话框/菜单/提示/输入/气泡）、按钮收敛 4 变体（F-31～F-39）。
7. **提示通道**：可滑关闭 Snackbar 宿主、Toast 总线化、`AppBottomSheet` 共享封装、单一消息模型（F-40～F-44）。
8. **触觉**：`AppHaptics` 四档 + 全局开关 + 所有可点击组件统一注入（F-45～F-46）。
9. **Tooltip**：`tooltip` 必填 + 自动 fallback + 门禁扫描；自建气泡视觉（F-47～F-48）。
10. **导航与 Widget**：页签选中态规范、图标语义；Widget 改为模式+强调色运行时生成，字阶尺寸对齐 token（F-49～F-52）。
