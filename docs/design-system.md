---
meta:
  mode: 视觉与交互设计规范（唯一事实源）
  stage: active
  version: 3.41

palette:
  modes: [system, light, dark, black]
  accents: [amber, moss, berry]
  default_accent: amber
  layers: [primitive, semantic, component]
  forbidden_hues: [blue, sky, cyan, teal, indigo]
typography:
  family: system-sans
  scale: [11, 13, 15, 17, 22, 28]
  weights: [400, 500, 600]
  roles: [display, title, heading, item, body, caption, label, micro]
  line_height_ratio: 1.35
shape:
  radius: { small: 8, control: 12, card: 16, sheet: 24, pill: 999 }
  spacing_grid: 4
  icon_button_hit: 48
  icon_button_visual: 40
motion:
  engine: spring
  damping_ratio: 1.0
  tiers: { micro: 1200, short: 700, medium: 420, long: 260 }
  optional_switches: [enhanced_motion_enabled, long_motion_enabled]
  press_scale: 0.98
haptics: [tap, select, primary, destructive]
icons:
  set: Lucide
  viewport: 24
  stroke: 1.5
  sizes: [16, 20, 24, 32]
  hint_delay_ms: { long_press: 400, hover: 500 }
notice:
  host: global-root
  durations_ms: { normal: 4000, undoable: 6000 }
  swipe: [up, left, right]
  single_visible: true
  queue_max: 3
  drop_oldest_normal: true
omitted: []
---

# 设计系统规范（一格 OneFrame）
> 本文件是一格 App 视觉与交互的唯一事实源。任何界面改动先改本规范，再改 Compose 代码；代码是规范的渲染产物。
> 唯一需求事实源：`docs/backlog/redesign-2026-12/00-brief.md`；播放手势决策：`docs/backlog/redesign-2026-12/02-interaction-decisions.md`。

## 0. 设计原则（一页纸）
**气质**：简洁、克制、现代、优雅，对标 Arc / T3 Chat。**不使用 Google Material 3 观感**。
**画面**：暖调近单色表面，一个克制强调色，清晰字阶，大留白，极简导航。

| 编号 | 原则 | 落地要求 |
|---|---|---|
| P1 | 克制 | 一屏只有一个主操作；强调色只用于主操作、选中态与进度；一个区域只有一个视觉焦点。 |
| P2 | 层级靠排版 | 分组标题 → 条目标题 → 说明文字三级必须可区分；静态容器不描边、不投影。 |
| P3 | 用够用的最弱方式分隔 | 顺序：留白 → `surfaceSunken` 底色 → 1dp 发丝描边；够用即止。 |
| P4 | 一图一义 | 每个图标只有一个含义；需要解释的图标换成文字或收进「更多」菜单。 |
| P5 | 操作可逆 | 可逆操作先执行再给撤销提示；不可逆操作必须先确认。 |
| P6 | 提示不强制 | 全部提示可滑动或点按关闭，不阻塞操作；对话框优先用可下滑关闭的底部弹层。 |
| P7 | 反馈即时克制 | 可点控件必有触觉；状态变化用 spring；禁止回弹与放大超过 1.0 的弹出。 |
| P8 | 同一元素过渡 | 同一事物的状态变化由同一元素完成；禁止两个元素交叉淡入淡出。 |
| P9 | 无障碍底线 | 一级文字对比 ≥ 7:1，其余文字对比 ≥ 4.5:1（大号 ≥ 3:1）；可操作对象有可访问名称；遵循系统减动与触觉设置。 |
| P10 | 内容优先 | 先展示内容与状态，再展示操作；低频操作收进菜单，禁止遮住内容或用框线堆层级。 |

**冲突取舍顺序（从高到低）**：内容可读 → 无障碍与对比度 → 信息层级 → 一致性 → 品牌气质 → 动效与装饰。

**Token 三层结构**

| 层级 | 代码载体 | 职责与约束 |
|---|---|---|
| 原始色阶 Primitive | `ui/theme/Color.kt` 的 `ColorPrimitives` | 只存原始色值；界面与组件禁止直接引用。 |
| 语义 Token Semantic | `AppColors`（18 个 token） | 表达角色；界面唯一可引用的颜色入口。 |
| 组件 Token Component | `AppComponentTokens`、`MediaOverlayTokens`、`AppSpacing`、`AppShapes`、`Motion`、`AppIconSize` | 组件尺寸、圆角、间距、动效、图标档位与媒体遮罩。 |

新增视觉常量先判定层级；禁止跳过语义层或组件层写魔法数。颜色只在 `Color.kt` 的 token 定义与合成函数中调用 `copy(alpha = …)`，界面不得就地改透明度。

## 1. 颜色
### 1.1 主题模式与强调色
主题 = **4 档模式 × 3 个强调色**，由调色板工厂生成，不再有整包主题。

| 维度 | 取值 | 说明 |
|---|---|---|
| 模式 | `system` / `light` / `dark` / `black` | 跟随系统 / 浅色 / 深色 / 纯黑（AMOLED）。`system` 跟随系统明暗解析为浅色或深色，不进入纯黑。 |
| 强调色 | `amber`（默认）/ `moss` / `berry` | 琥珀 / 墨绿 / 莓红。旧九套主题（Zinc、宣纸、墨夜、松烟、月白、藕粉、夜莓、AMOLED 独立主题）直接删除，不再保留。 |
| 禁止色相 | 任何冷蓝色相 | 蓝、天蓝、青、青绿、靛、紫一律禁止。 |

### 1.2 原始色阶表（Primitive，禁止界面直接引用）
暖中性色阶 `neutral`：

| 原始 token | 值 | 原始 token | 值 |
|---|---|---|---|
| `neutral.0` | `#FFFFFF` | `neutral.25` | `#FBFBFA` |
| `neutral.50` | `#F1EFEC` | `neutral.100` | `#E2DFDA` |
| `neutral.300` | `#6B665F` | `neutral.350` | `#B0ACA4` |
| `neutral.450` | `#9A958D` | `neutral.600` | `#57534E` |
| `neutral.650` | `#423F3B` | `neutral.700` | `#302E2B` |
| `neutral.750` | `#252321` | `neutral.800` | `#1B1A18` |
| `neutral.900` | `#242424` | `neutral.925` | `#141414` |
| `neutral.950` | `#0A0A0A` | `neutral.1000` | `#000000` |
| `warm.ink` | `#1C1B19` | `warm.paper` | `#F2F0EC` |

强调色与状态原始色：

| 原始 token | 值 | 用途落点 |
|---|---|---|
| `amber.600` / `amber.800` | `#B05008` / `#7C2D12` | 琥珀：浅色 accent / 浅色 onAccentSoft |
| `amber.500` / `amber.300` | `#F07A2E` / `#FDBA74` | 琥珀：深色与纯黑 accent / onAccentSoft |
| `moss.600` / `moss.800` | `#4A780E` / `#3F6212` | 墨绿：浅色 accent / 浅色 onAccentSoft |
| `moss.400` / `moss.200` | `#7DAA3A` / `#B9DB86` | 墨绿：深色与纯黑 accent / onAccentSoft |
| `berry.600` / `berry.800` | `#C41E62` / `#9D174D` | 莓红：浅色 accent / 浅色 onAccentSoft |
| `berry.400` / `berry.200` | `#EE6FA0` / `#F9B4CC` | 莓红：深色与纯黑 accent / onAccentSoft |
| `red.700` / `red.400` | `#B42318` / `#F97066` | danger：浅色 / 深色与纯黑 |
| `gold.700` / `gold.400` | `#A15C07` / `#E5A93B` | warning：浅色 / 深色与纯黑 |
| `pure.white` / `warm.ink` | `#FFFFFF` / `#1C1B19` | onAccent、onDanger：浅色 / 深色与纯黑 |

### 1.3 语义 Token 表（`AppColors`，18 个固定名字）
| Token | 浅色 | 深色 | 纯黑 | 用途 |
|---|---|---|---|---|
| `bg` | `#FBFBFA` | `#1B1A18` | `#000000` | 页面底色。 |
| `surface` | `#FFFFFF` | `#252321` | `#0A0A0A` | 卡片、列表容器、弹层、菜单、提示条底色。 |
| `surfaceSunken` | `#F1EFEC` | `#302E2B` | `#141414` | 页面内次级容区块、缩略图占位、输入区、按下态底、进度轨道。 |
| `borderHairline` | `#E2DFDA` | `#423F3B` | `#242424` | 列表内分隔线、菜单与气泡/提示条的弱边界、可点击卡片（例外）。 |
| `borderControl` | `#E2DFDA` | `#423F3B` | `#242424` | 次要按钮、芯片、输入框、复选框、开关轨道等控件边界；与 `borderHairline` 同值（§17 第 11 条）。 |
| `textPrimary` | `#1C1B19` | `#F2F0EC` | `#F2F0EC` | 标题、条目名、主文字；对三级表面对比 ≥ 7:1。 |
| `textSecondary` | `#57534E` | `#B0ACA4` | `#B0ACA4` | 说明文字、次信息、未选控件。 |
| `textTertiary` | `#6B665F` | `#9A958D` | `#9A958D` | 角标、时间戳、占位、禁用文字。 |
| `scrim` | `#1C1B19` @40% | `#000000` @60% | `#000000` @70% | 模态遮罩：底部弹层、对话框。 |
| `danger` | `#B42318` | `#F97066` | `#F97066` | 破坏操作与错误状态（文字、图标、错误描边）。 |
| `onDanger` | `#FFFFFF` | `#1C1B19` | `#1C1B19` | danger 实底上的文字与图标。 |
| `dangerSoft` | danger 12% 叠 surface | danger 12% 叠 surface | danger 12% 叠 surface | 错误提示容器、破坏操作次级底。 |
| `warning` | `#A15C07` | `#E5A93B` | `#E5A93B` | 非阻塞警告文字与图标。 |
| `focusRing` | 同 accent | 同 accent | 同 accent | 键盘/TV/输入框聚焦描边。 |
| `accent` | 见 §1.4 | 见 §1.4 | 见 §1.4 | 主操作、选中态、进度填充、激活图标。 |
| `onAccent` | 见 §1.4 | 见 §1.4 | 见 §1.4 | accent 实底上的文字与图标。 |
| `accentSoft` | accent 14% 叠 surface | accent 20% 叠 surface | accent 20% 叠 surface | 选中行、选中芯片、强调容器底。 |
| `onAccentSoft` | 见 §1.4 | 见 §1.4 | 见 §1.4 | accentSoft 上的文字与图标（独立 token，不取 accent 本身）。 |

不设 `success` 颜色。成功状态用中性色（`textPrimary`/`textSecondary`）+ 对勾图标（`Check`/`CheckCircle`）表达。

派生 token `controlTrack`（不计入 18 个固定名字）：`borderHairline` 与 `textTertiary` 按 6:4 混色（`textTertiary` 占 4 成），用于滑块未激活轨道与开关关闭轨道。发丝描边单独作轨道时对表面只有约 1.3:1，看不见；`textTertiary` 直接作轨道又过重。`controlTrack` 对表面约 2–3:1，目标是看得见而不是 3:1 门禁。

派生 token `updateBannerBorder`（不计入 18 个固定名字）：`borderHairline` 叠 `textPrimary` 4 成，用于顶部更新横幅浮层边界。横幅悬浮在页面之上，发丝边界对页面底仅约 1.3–1.7:1；加深后三模式对页面底与卡底均 ≥3:1，可辨但弱于正文层级。

### 1.4 强调色表
| 强调色 | 浅色 `accent` | 浅色 `onAccent` | 浅色 `onAccentSoft` | 深色/纯黑 `accent` | 深色/纯黑 `onAccent` | 深色/纯黑 `onAccentSoft` |
|---|---|---|---|---|---|---|
| 琥珀（默认） | `#B05008` | `#FFFFFF` | `#7C2D12` | `#F07A2E` | `#1C1B19` | `#FDBA74` |
| 墨绿 | `#4A780E` | `#FFFFFF` | `#3F6212` | `#7DAA3A` | `#1C1B19` | `#B9DB86` |
| 莓红 | `#C41E62` | `#FFFFFF` | `#9D174D` | `#EE6FA0` | `#1C1B19` | `#F9B4CC` |

- `accentSoft`：浅色模式为 `accent` 以 14% 叠在 `surface` 上；深色与纯黑模式为 20%。计算入 `Color.kt`，界面不得手写透明度。
- `onAccentSoft` 是独立 token，不是 `accent` 本身：琥珀 `#7C2D12` / `#FDBA74`，墨绿 `#3F6212` / `#B9DB86`，莓红 `#9D174D` / `#F9B4CC`（浅色 / 深色与纯黑）。
- `focusRing`：取该模式下的 `accent`。`onDanger`：浅色 `#FFFFFF`，深色与纯黑 `#1C1B19`；`dangerSoft`：`danger` 以 12% 叠在 `surface` 上（三模式统一）。
- 同一模式下三个强调色明度对齐：浅色 accent 亮度 0.13–0.15，深色与纯黑 accent 亮度 0.32–0.33；同模式任意两强调色 HSV 色相差 ≥ 30°（最低 42.1°，琥珀–莓红浅色）。

**`onAccentSoft` 对比度核验（全部 ≥ 4.5:1）**

| 强调色 | 模式 | `onAccentSoft` | `accentSoft` 合成底 | 对 `accentSoft` | 对 `surface` |
|---|---|---|---|---|---|
| 琥珀 | 浅色 | `#9A3412` | `#F6E4DD` | 5.96:1 | 7.31:1 |
| 琥珀 | 深色 | `#FDBA74` | `#4E3424` | 6.75:1 | 9.29:1 |
| 琥珀 | 纯黑 | `#FDBA74` | `#382011` | 8.98:1 | 11.74:1 |
| 墨绿 | 浅色 | `#3F6212` | `#E6ECDD` | 5.87:1 | 7.08:1 |
| 墨绿 | 深色 | `#B9DB86` | `#373E26` | 7.21:1 | 10.10:1 |
| 墨绿 | 纯黑 | `#B9DB86` | `#212A14` | 9.63:1 | 12.76:1 |
| 莓红 | 浅色 | `#9D174D` | `#F7E0E9` | 6.28:1 | 7.88:1 |
| 莓红 | 深色 | `#F9B4CC` | `#4D323A` | 6.76:1 | 9.27:1 |
| 莓红 | 纯黑 | `#F9B4CC` | `#381E28` | 8.98:1 | 11.72:1 |

### 1.5 对比度约束
| 规则 | 阈值 | 验收方式 |
|---|---|---|
| 一级文字 `textPrimary` 对 `bg` / `surface` / `surfaceSunken` | ≥ 7:1 | 自动测试遍历 3 模式 × 3 强调色；不达标调值并回写本规范。 |
| 二级与三级文字 `textSecondary` / `textTertiary` 对三级表面 | ≥ 4.5:1 | 同上。 |
| 任何语义文字色（含作为文字的 `accent`、`danger`、`warning`）与背景 | ≥ 4.5:1 | 同上。 |
| `onAccent` 与 `accent` | ≥ 4.5:1 | 同上。 |
| `onAccentSoft` 与合成后的 `accentSoft` | ≥ 4.5:1 | 同上。 |
| `accent`（焦点环与非文字控件）与 `surface` | ≥ 3:1 | 同上。 |
| 大号文字（≥ 17sp 半粗体及以上） | ≥ 3:1 | 同上。 |
| 模式区分度：LIGHT / DARK / BLACK 两两 `bg` 与 `surface`；DARK 与 BLACK 另比 `surfaceSunken` | ≥ 1.15:1 | 同上。 |
| 强调色区分度：同模式任意两强调色 HSV 色相差与 hex 唯一性 | 色相差 ≥ 30° 且 hex 两两不同 | 同上。 |

- 文字色含：`textPrimary`、`textSecondary`、`textTertiary`、作为文字的 `accent`、`danger`、`warning`、`onAccent`、`onAccentSoft`、`onDanger`；背景含：`bg`、`surface`、`surfaceSunken`、`accentSoft`、`dangerSoft`、`accent`、`danger`。
- 实测最低值：`textPrimary` 对三级表面 11.89:1（DARK / `surfaceSunken`）；`textSecondary` 5.98:1（DARK / `surfaceSunken`）；`textTertiary` 对 `surfaceSunken` 浅色 4.96:1、深色 4.55:1、纯黑 6.19:1；`onAccent` 对 `accent` 最低 5.18:1（LIGHT / AMBER）；`accent` 对 `surface` 最低 5.18:1、对 `surfaceSunken` 最低 4.51:1（LIGHT / AMBER）；`onAccentSoft` 对 `accentSoft` 最低 5.87:1（LIGHT / MOSS）；`danger` / `warning` 对三级表面最低 4.52:1（LIGHT / `warning` / `surfaceSunken`）；`danger` 对 `dangerSoft` 最低 4.70:1（DARK）。
- 模式区分度实测：DARK 与 BLACK 的 `bg` 1.21:1、`surface` 1.26:1、`surfaceSunken` 1.36:1；LIGHT 与 DARK 的 `bg` 16.80:1、`surface` 15.66:1；LIGHT 与 BLACK 的 `bg` 20.28:1、`surface` 19.80:1。
- 强调色色相差实测：LIGHT 琥珀–墨绿 68.6°、琥珀–莓红 42.1°、墨绿–莓红 110.6°；DARK 与 BLACK 琥珀–墨绿 60.6°、琥珀–莓红 46.7°、墨绿–莓红 107.3°。
- `borderControl` 与 `borderHairline` 同值，控件边界不设 3:1 阈值：主控拍板应用内控件用发丝描边，优先克制感（§17 第 11 条）。控件的可操作性同时由按压反馈、聚焦环与文字标识传达。

- 所有时间、时长、进度、倍速、音量百分比与计数使用等宽数字 `TextStyle.tabular()`。
- 系统高对比度文字开启时：`textSecondary`、`textTertiary` 并入 `textPrimary`；`borderHairline`、`borderControl` 并入 `textPrimary`。

### 1.6 禁用色
- 禁止蓝、天蓝、青、青绿、靛、紫等任何冷蓝色相；禁止 `success` 色、绿色通过色、红色大面积铺底。
- 禁止装饰渐变、渐变文字、玻璃模糊、彩色光晕与彩色投影。
- 禁止颜色作为唯一状态编码（选中、错误、警告必须同时有图标、文字或形状线索）。
- 禁止旧九套主题的色值与新 token 并存；迁移完成后 `Color.kt` 只保留 4 模式 × 3 强调色的生成结果。
- 禁止裸色值（`Color(0x…)`、`Color.Red` 等）出现在 `Color.kt` 之外；`AppTransparent` 替代 `Color.Transparent`。

### 1.7 媒体覆盖层组件 Token（例外层）
视频/缩略图上的覆盖层不随主题反转，使用组件层 `MediaOverlayTokens`，只允许以下固定档位：

| Token | 值 | 用途 |
|---|---|---|
| `scrimSoft` / `scrim` / `scrimStrong` / `scrimDense` | 黑 40% / 60% / 78% / 88% | 媒体缩略图角标、Hero 与播放器顶底遮罩、终态遮罩；播放器顶部呼出遮罩 144dp 以 `scrimStrong` 起、30% 高度回落 `scrim`、60% 高度回落 `scrimSoft`、底部归零（近线性渐变而非深色平台段；纯白帧退出全屏图标逐 dp ≥3:1）；播放器底部呼出遮罩 112dp 自上沿 0 起，22% 高度到 `scrimSoft`、42% 高度到 `scrim`、贴底达 `scrimDense`（纯白帧底栏工具区白图标 ≥3:1）；底部按钮与标题/路径不叠加任何投影/文字阴影，阴影只经这两条渐变遮罩保证可读性；首页 Hero 遮罩铺满整卡（根 Box 与内容容器 `propagateMinConstraints=true` 使高度仅设 min 时遮罩与内容列同铺满卡片），色标 `0% scrim 60% → 30% scrim 60% → 60% scrimStrong 78% → 100% scrimStrong 78%`，不过黑且底部不露亮条。 |
| `overlayTextPrimary` / `overlayText` / `overlayTextSoft` | 纯白 / 白 88% / 白 64% | 遮罩上的一级文字 / 次级文字与图标 / 弱化文字。 |
| `PlayIconInk` | `#14120F` | 白色主播放键圆底上的图标。 |
| `CardProgressTrack` | `#D0D0D0` 中性浅灰 | 媒体卡片封面进度条底轨：配 1dp `scrimStrong` 深色衬底，在浅色与深色封面上均 ≥3:1；已播段取主题 `accent`。 |
| `ProgressTrack` | `#808080` 60% | 播放器视频进度条未播轨道（展开与常驻同色）：中性灰，不叠衬底、不描边、不加端帽；已播段取当前主题 `accent`。 |
| `ProgressBufferedTrack` | `#808080` 85% | 播放器视频进度条缓冲段（展开与常驻同色）：同色相中性灰提亮，与未播轨道保持层级可辨。 |
| `HudTrack` | 白 44% | 播放器 HUD 进度条底轨。 |
| `AbLoopHighlight` | 白 35% | A-B 循环区间高亮。 |
| `SubtitlePreviewBackground` | `#5E5953` | 字幕样式预览纯色底。 |

覆盖层上的白色文字与固定白填充不受浅色主题影响；非覆盖层界面一律不得引用本节 token。

### 1.8 颜色迁移对照（`Color.kt` 旧字段 → 新 token）
| 旧字段 / 派生 | 新 token | 处理说明 |
|---|---|---|
| `isLight` | 由 `mode` 判断 | `light` 为 true；`dark`/`black` 为 false。 |
| `background` / `surface` | `bg` / `surface` | 直接改名；`surfaceElevated`、`surfaceHigh` 合并为 `surfaceSunken`。 |
| `outline` / `borderSubtle` | `borderHairline` | 装饰轮廓与 1dp 发丝描边。 |
| `controlBorder`（派生） | `borderControl` | 交互控件 1dp 发丝描边。 |
| `inactiveTrack` | `controlTrack`（派生） | 滑块未激活轨道与开关关闭轨道：`borderHairline` 与 `textTertiary` 按 6:4 混色。 |
| `audioProgressTrack` / `inactiveTrackSeparator` | `surfaceSunken` / `borderHairline` | 音频进度底轨用次级表面；双色轨道分隔带用发丝描边色。 |
| `audioProgressBuffered` / `audioProgressFill` | `borderControl` / `accent` | 缓冲段用控件边界色；已播段用强调色。 |
| `accent` / `onAccent` | `accent` / `onAccent` | 直接保留，改由模式 × 强调色生成。 |
| `accentContainer` / `onAccentContainer` | `accentSoft` / `onAccentSoft` | 改名并改透明度派生。 |
| `warning` | `warning` | 直接保留。 |
| `error` | `danger` | 改名；`dangerSoft` 替代 `errorContainerColor`。 |
| `onError` / `errorContainerColor` | `onDanger` / `dangerSoft` | 派生色收口到语义 token。 |
| `textPrimary` / `textSecondary` / `textTertiary` | 同名 | 直接保留。 |
| `scrim`（M3 `Color.Black`） | `scrim` | 改为模式相关 token：浅 40%、深 60%、纯黑 70%。 |
| `themePreviewPrimaryLine` / `themePreviewSecondaryLine` | 删除 | 主题样张改用 4 模式 × 3 强调色语义 token 渲染。 |
| `hiddenLabelSlotColor` / `thumbnailPlaceholderIcon` / `playerAudioSeekBarColors` | 删除 | 由 `surfaceSunken`、`textTertiary`、新进度 token 直接表达。 |
| `MediaOverlayTokens` / `PlaceholderCoverTokens` | 保留 | 组件层 token；生成封面按主题模式取中性灰阶 4 档（R=G=B，底色加更暗一档斜切第二色），与强调色无关，不得含彩度。 |
| 旧九套 `*Palette` | 已删除 | 由 `appDesignPalette(mode, accent)` 生成，不再保留兼容别名。 |

**兼容过渡（W0）**：W0 期间旧的公开名字（`AppColors` 旧字段、`AppTypography` 旧角色、`AppShapes` 旧槽位、`AppIconSize` 旧档位、`MotionDuration` / `MotionEasing`）全部保留为指向新 token 的兼容别名，保证业务页面继续编译；统一标注 `legacy`，待 W1–W4 迁完后由 W5 删除。本规范中的「删除」指界面不再使用，不是立刻删符号。

### 1.9 旧主题存储迁移
旧九套主题的存储键 `theme_id` 与跟随系统开关 `follow_system_theme` 在读取时由 `domain.AppAppearancePolicy.migrateLegacy` 迁移为 `theme_mode` 与 `accent`，写回新键并保留旧键；备份导入同时接受新旧两套键。设置页只展示模式与强调色，不展示旧主题。

## 2. 字体
系统无衬线字体（中文由系统回退），不使用打包字体。字号只有 **11 / 13 / 15 / 17 / 22 / 28 sp** 六档；字重只有 **Regular 400 / Medium 500 / SemiBold 600** 三档；最小字号 **11sp**；字距一律 **0**；行高 = 字号 × 1.35 四舍五入到整数 sp。

### 2.1 字阶表
| 字号 | 行高 | 允许字重 |
|---|---|---|
| 11sp | 15sp | 500 |
| 13sp | 18sp | 400 / 500 |
| 15sp | 20sp | 400 / 500 |
| 17sp | 23sp | 600 |
| 22sp | 30sp | 600 |
| 28sp | 38sp | 600 |

### 2.2 语义角色表（固定八个）
| 角色 | 字号/行高/字重 | 默认颜色 | 用途 |
|---|---|---|---|
| `display` | 28 / 38 / 600 | `textPrimary` | 播放页文件名、大数字（统计、倍速、音量、亮度）。 |
| `title` | 22 / 30 / 600 | `textPrimary` | 页面标题、底部弹层标题、一级页签页标题。 |
| `heading` | 17 / 23 / 600 | `textPrimary` | 分组标题、设置分组标题、对话框标题。 |
| `item` | 15 / 20 / 500 | `textPrimary` | 条目标题、卡片标题、设置项标题、输入正文。 |
| `body` | 15 / 20 / 400 | `textPrimary` | 长正文、弹层正文、空态说明段落。 |
| `caption` | 13 / 18 / 400 | `textSecondary` | 说明文字、列表副信息、路径、分类计数。 |
| `label` | 13 / 18 / 500 | `textPrimary`（按钮内按变体取 `onAccent` / `textSecondary`） | 按钮与芯片内文字、行内文字操作、标签。 |
| `micro` | 11 / 15 / 500 | `textTertiary` | 角标、时间戳、Tab 标签、计数徽标。 |

### 2.3 层级规则
- 分组标题 `heading`（17/600，`textPrimary`）> 条目标题 `item`（15/500，`textPrimary`）> 说明文字 `caption`（13/400，`textSecondary`），三级必须同时在字号、字重或颜色上可区分。
- 相邻两级不得字号与字重都相同：`heading` 与 `item` 字号、字重均不同；`item` 与 `body` 字号相同，但字重不同（500 vs 400）且用途互斥；`item` 与 `caption` 字号、字重、颜色均不同。
- `label` 与 `caption` 字号相同、字重不同（500 vs 400），且 `label` 只出现在控件内，`caption` 只出现在说明文字中。
- 所有时间、时长、进度、倍速、音量百分比与计数叠加 `TextStyle.tabular()`。
- 字号使用 `sp` 并遵循系统字体缩放；应用倍率与 TV 倍率沿用 `computeCombinedFontScale`（TV 额外 ×1.2，总倍率上限 2.0×）。
- 每行默认 `maxLines = 1` + `TextOverflow.Ellipsis`；条目标题允许 2 行；`body` 不限行。

### 2.4 字体角色迁移对照（`Type.kt`）
| 旧角色 | 旧值 | 新角色 | 说明 |
|---|---|---|---|
| `displaySmall` / `headlineMedium` | 36/44、28/36 SemiBold | `display` | 大数字、播放页文件名、品牌与 Hero 标题统一 28/600。 |
| `headlineSmall` / `titleLarge` | 24/32、20/28 SemiBold | `title` | 页面标题与音频封面标题改 22/600。 |
| `titleMedium` / `titleSmall` | 17/24、15/22 SemiBold | `heading` 或 `item` | 分组标题改 `heading`（17/600）；条目/卡片标题改 `item`（15/500）。 |
| `bodyLarge` / `bodyMedium` | 16/24、14/21 Normal | `body` 或 `caption` | 长正文改 `body`（15/400）；列表副信息改 `caption`（13/400）。 |
| `bodySmall` | 13/18 Normal | `caption` | 辅助说明、路径。 |
| `labelLarge` | 14/20 SemiBold | `label` | 按钮文字改 13/500；禁止局部覆盖字重（如面包屑）。 |
| `labelMedium` / `labelSmall` | 12/16、11/14 Medium | `label` 或 `micro` | 芯片与按钮文字改 13/500；角标改 `micro`（11/500）。 |
| `displayLarge` / `displayMedium` / `headlineLarge` | 未定义（回落 M3） | 删除 | 新 `AppTypography` 不继承 M3 槽位，只暴露八个语义角色。 |

**兼容过渡（W0）**：W0 期间旧的公开名字（`AppColors` 旧字段、`AppTypography` 旧角色、`AppShapes` 旧槽位、`AppIconSize` 旧档位、`MotionDuration` / `MotionEasing`）全部保留为指向新 token 的兼容别名，保证业务页面继续编译；统一标注 `legacy`，待 W1–W4 迁完后由 W5 删除。上表「删除」指界面不再使用，不是立刻删符号。

旧字距 0.1 / 0.2 / 0.3sp 全部归零。

### 2.5 可点按文字与纯文本（G-04）
| 类别 | 视觉语言 | 组件载体 | 约束 |
|---|---|---|---|
| 可点按文字 | **强调色 `accent` + 按压反馈**（无底无框，按下 0.98 缩放 + 按压覆盖层，TAP 触觉，48dp 热区，`Role.Button`；禁用 `textTertiary`） | `AppTextButton` 默认参数；`AppButton` 的 `Ghost` 变体 | 页面不得用裸 `Text` + `clickable` 模拟文字按钮，也不得在 `AppTextButton` 内单独覆盖文字颜色；不规定字重维度 |
| 纯文本 | **正文色 `textPrimary` 或次级色 `textSecondary` / `textTertiary` + 无按压反馈** | 普通 `Text` | 不挂点击语义与按压反馈；普通文案不使用 `accent`（选中/激活状态语义除外） |

- 可点按文字包括面包屑父级、弹窗与提示条动作、区块标题行尾操作、行内「管理 / 移除 / 取消隐藏 / 清除筛选 / 清空」等；全部归位到「强调色 + 按压反馈」同一视觉语言，不以字重区分。
- 页面正文里的破坏性触发器（清空最近播放、清空历史、清空播放记录、清空网络媒体最近、恢复默认设置、清理失效媒体等）使用**中性文字按钮** `AppButton(variant = Neutral)`（无底无框 `textSecondary` 字 + 按压反馈），仍配二次确认；`danger` 只用于规范豁免的三处：破坏性菜单项、多选底栏破坏操作图标、确认弹层破坏确认按钮。
- 视频播放器覆盖层内的图标 + 文字控件沿用 `overlayText` / `OverlayTextPrimary`，按压与全应用一致走共享 `16% accent + 12% onAccent` 圆角覆盖层（叠在 `scrimStrong` 最坏合成底上仍保持白字对比度 ≥4.5:1），不套用页面浅色 `surfaceSunken`，也不整块变黑。

## 3. 形状
| Token | 值 | 用途 |
|---|---|---|
| `radiusSmall` | 8dp | 芯片、角标、内嵌缩略图、复选框。 |
| `radiusControl` | 12dp | 按钮（含主操作）、输入框、菜单、图标按钮、提示条、状态条。 |
| `radiusCard` | 16dp | 卡片、列表容器、对话框、空态图标容器、提示类卡片。 |
| `radiusSheet` | 24dp | 底部弹层顶角（底部两角为 0）。 |
| `radiusPill` | 全圆角（`CircleShape` / `RoundedCornerShape(50)`） | 开关轨道与滑块、进度条、圆形按钮。 |
| 图标按钮热区 / 视觉 | 48dp / 40dp | 所有图标按钮热区 48dp、视觉 40dp。 |

- 同一层级只用同一档圆角；禁止同一页面出现 10 / 14 / 20 等未定义圆角。
- 播放器步进按钮、主播放键、解锁按钮统一改用 `radiusPill` 或 `radiusControl`，不得再写 28 / 36 等特例圆角。
- 焦点环圆角与组件形状一致。

## 4. 间距
### 4.1 基础阶梯（4dp 栅格）
| Token | 值 | Token | 值 |
|---|---|---|---|
| `s1` | 4dp | `s6` | 24dp |
| `s2` | 8dp | `s8` | 32dp |
| `s3` | 12dp | `s10` | 40dp |
| `s4` | 16dp | `s5` | 20dp |

### 4.2 布局基线（强制）
| 场景 | 数值 |
|---|---|
| 页面左右留白 | 20dp（`s5`） |
| 列表行左右 / 上下内边距 | 16dp（`s4`） / 12dp（`s3`） |
| 分组之间 | 24dp（`s6`） |
| 卡片内边距 | 16dp（`s4`） |
| 标题 ↔ 副标题 | 4dp（`s1`） |
| 图标 ↔ 文字 | 8dp（`s2`） |
| 按钮 ↔ 按钮、芯片 ↔ 芯片 | 8dp（`s2`） |
| 卡片 ↔ 卡片 | 12dp（`s3`） |
| 分组标题 ↔ 首行内容 | 8dp（`s2`） |
| 顶栏高度 | 56dp，左右内边距 20dp |
| 底部导航栏高度 | 56dp + 导航栏安全区 |
| 页面底部滚动留白 | 32dp（`s8`） + 导航栏安全区 |
| 底部弹层左右 / 底部内边距 | 20dp（`s5`） / 24dp（`s6`） + 导航栏安全区 |
| 列表可读最大宽 | 840dp（展开宽度居中；目录列表起始对齐） |

- `Spacing` 只用于间距与内边距，不得用于组件宽高、偏移或像素换算。
- 禁止字面量 dp 散落在页面/组件：尺寸与内边距必须引用 `AppSpacing`、`AppComponentTokens` 或本规范表格中的组件 token。

## 5. 描边与投影
| 规则 | 要求 |
|---|---|
| 控件边界描边 | 1dp `borderControl` 只用于可单独操作的控件边界：按钮、芯片、输入框、复选框、开关轨道等；取值与 `borderHairline` 相同，不设 3:1 阈值（§17 第 11 条）。 |
| 弱边界描边 | 1dp `borderHairline` 只用于分隔线、菜单与气泡的弱边界；选中芯片用 1dp `accent`。 |
| 内容卡片 | 文件夹卡、子文件夹卡与媒体卡不描边、不投影，统一用 `surface` 底色与留白区分；可点击卡片经按压缩放、触觉与标题文字标识可点击性。 |
| 可点击卡片例外 | 可点击 `AppCard` 用 1dp `borderHairline`：卡片以标题文字标识可点击对象，不靠边界识别可点击性，因此用弱边界避免框线堆叠。 |
| 静态容器 | 静态卡片、列表容器、页面区块不描边、不投影，靠留白与 `surface` 或 `surfaceSunken` 底色区分。 |
| 列表分隔线 | 仅同组条目之间使用 1dp `borderHairline`，左右缩进 16dp；分组之间不用分隔线，改用 24dp 留白。 |
| 弹层 | 底部弹层与对话框只用 `scrim` 遮罩，不投影。 |
| 锚定浮层 | 菜单与说明气泡不投影，用 `surface` 底 + 1dp `borderHairline` 区分；提示条用 `surface` 底、无描边；不用 scrim。 |
| 禁止堆叠 | 禁止同一元素同时有描边与投影；禁止任何投影样式。 |
| 焦点环 | 2dp `focusRing` 内描边；TV/键盘输入 3dp；圆角与组件形状一致。 |

## 6. 图标
### 6.1 规格
- 图标集固定为 Lucide：24dp 视口、1.5dp 描边、圆头线帽与圆角连接、透明填充；唯一例外 `Star` 为实心变体。
- 尺寸只有 **16 / 20 / 24 / 32dp** 四档，必须显式传 `size`：**16dp** 用于文字行内图标、按钮内前置/尾随图标、面包屑分隔；**20dp** 用于列表行次要操作、芯片内图标、菜单项图标、输入框前导/尾随图标、状态条图标；**24dp** 用于顶栏操作、图标按钮、底部导航栏、一级页签；**32dp** 只用于空态主图标与大面积占位。
- 着色只用语义 token：默认 `textSecondary`；强调/选中 `textPrimary` 或 `accent`；禁用 `textTertiary`；accent 实底上用 `onAccent`；danger 状态用 `danger`。禁止 emoji 充当图标；禁止混用其他图标集；方向类图标统一 `autoMirror`（RTL 自动镜像）。
- **长按说明**：所有图标按钮长按 400ms 或悬停 500ms 显示说明气泡；说明文字同时作为该按钮的无障碍描述（`contentDescription`）。覆盖率必须 100%，由门禁扫描全部图标按钮调用验证。
- 含义需要解释才能懂的图标必须换成文字按钮或收进「更多」菜单；菜单项必须同时显示文字标签。

### 6.2 图标语义表（69 个，一图标一义）
> 状态说明：`保留` = 含义唯一；`一图多义` = 当前多处语义冲突，须按「修正方案」收敛；`含义不明` = 必须替换；`未使用` = 删除。

| 图标名 | 唯一含义 | 允许使用的场景 | 禁止使用的场景 | 状态 |
|---|---|---|---|---|
| `Add` | 添加 / 新建 | 导入文件夹、新建标签、添加网络媒体、添加标签 | 删除、关闭、单纯打开 | 保留 |
| `ArrowBack` | 返回 / 上一项 | 顶栏返回、上一帧、上一首 | 关闭弹层、收起键盘、前进 | 保留 |
| `ArrowForward` | 前进 / 下一项 | 下一帧、下一首 | 进入详情、播放 | 保留 |
| `AspectRatio` | 画面比例 | 播放器画面比例设置 | 屏幕旋转、全屏切换 | 保留 |
| `Check` | 选中 / 完成标记 | 芯片选中、菜单当前项、勾选态 | 独立操作按钮 | 保留 |
| `CheckBox` | 全选（三态之全选） | 标签多选全选 | 单选、普通确认 | 保留 |
| `CheckBoxOutlineBlank` | 未选（三态之未选） | 标签多选无选中 | 普通未选控件、开关 | 保留 |
| `ChevronRight` | 进入下一级 / 路径分隔 | 设置入口行、面包屑分隔、进入文件夹 | 返回、播放 | 保留 |
| `Close` | 关闭 / 清除 | 关闭弹层与提示、清空输入、移除标签 | 删除持久数据 | 保留 |
| `Delete` | 删除数据（与 `DeleteOutline` 重复） | 无 | 全项目禁止使用 | 未使用 |
| `DeleteOutline` | 删除 / 移除持久数据 | 移除文件夹/媒体/标签/历史、清空确认 | 关闭弹层、清空输入 | 保留 |
| `Edit` | 编辑 / 重命名 | 重命名文件夹、重命名/编辑标签与标题 | 保存、写入 | 保留 |
| `ErrorOutline` | 错误状态 | 加载失败、错误空态、错误状态条 | 删除确认、普通提醒 | 保留 |
| `FastForward` | 快进 | 播放器快进按钮、快进 HUD | 下一集、倍速 | 保留 |
| `FastRewind` | 快退 | 播放器快退按钮、快退 HUD | 上一集 | 保留 |
| `FileDownload` | 导出播放列表 / 下载 | 无（须替换：导出播放列表改文字或菜单文字项，下载改专用下载图标并配文字） | 顶栏无文字图标按钮 | 含义不明 |
| `FileUpload` | 导入播放列表 | 播放列表导入菜单项（必须配文字） | 文件上传、备份导出 | 保留 |
| `FilterList` | 筛选 | 目录/历史/收藏筛选入口与空态 | 排序、搜索 | 保留 |
| `FolderOpen` | 文件夹 / 子文件夹 | 子文件夹、打开所在文件夹、空文件夹占位 | 一级页签（改用媒体库图标）、音频/视频占位 | 一图多义 |
| `GridView` | 网格视图 | 切换为网格视图 | 列表视图、全屏 | 保留 |
| `History` | 播放历史 | 历史页签与入口 | 最近播放文字入口、重播 | 保留 |
| `IndeterminateCheckBox` | 部分选中 | 标签三态部分选中 | 全选、未选 | 保留 |
| `Info` | 信息 / 说明 | 说明入口、信息提示 | 错误、警告 | 保留 |
| `Link` | 网络链接 / 直链媒体 | 网络媒体入口、外部链接、分享链接 | 本地文件、文件夹 | 保留 |
| `Lock` | 锁定 | 播放器触控锁定、权限受限说明 | 解锁、隐私说明 | 保留 |
| `LockOpen` | 解锁 | 播放器解锁按钮、解锁 HUD | 锁定、打开目录 | 保留 |
| `Merge` | 合并 | 合并文件夹到父级、合并标签 | 拆分、移动 | 保留 |
| `MicOff` | 麦克风禁用 | 无 | 全项目禁止使用 | 未使用 |
| `MoreVert` | 更多操作 | 行尾/卡片溢出菜单触发 | 排序、筛选、导航 | 保留 |
| `Movie` | 视频媒体类型 | 视频缩略图占位与类型标识 | 播放动作、录制 | 保留 |
| `MusicNote` | 音频媒体类型 | 音频缩略图占位与音轨类型标识 | 歌词占位（改专用歌词图标）、播放动作 | 一图多义 |
| `OpenInNew` | 外部打开 | 浏览器/系统应用打开入口 | 分享、站内跳转 | 保留 |
| `Pause` | 暂停 | 播放中控制按钮、暂停 HUD | 停止、关闭 | 保留 |
| `PhotoCamera` | 截图 / 保存画面 | 保存当前画面、截图 HUD | 录制屏幕、相册 | 保留 |
| `PictureInPictureAlt` | 画中画 | 进入画中画按钮 | 全屏、小窗开关 | 保留 |
| `PlayArrow` | 播放动作 | 播放按钮、播放 HUD | 观看中状态徽标（改用文字或 `Clock`） | 一图多义 |
| `PlaylistPlay` | 播放列表 | 播放器底栏播放队列入口 | 播放全部、队列菜单触发（改用 `QueueMusic`） | 一图多义 |
| `QueueMusic` | 播放队列 | 队列菜单触发、队列页标题 | 播放器底栏入口（改用 `PlaylistPlay`）、播放列表导入/导出 | 保留 |
| `Refresh` | 刷新 / 重新扫描 | 刷新媒体库、重新扫描、重新检测 | 重试播放、同步 | 保留 |
| `Remove` | 减少 / 减号 | 步进减量（倍速、亮度、定时） | 删除数据、收起 | 保留 |
| `Repeat` | 循环播放模式 | 循环播放模式按钮与 HUD | A-B 循环（改专用 A-B 图标或文字） | 一图多义 |
| `Replay` | 重播 / 重试 | 重新播放、重试失败加载 | 重置观看进度（改文字或 `RotateCcw`） | 一图多义 |
| `Search` | 搜索 | 搜索入口、搜索框前导 | 筛选 | 保留 |
| `SearchOff` | 无搜索结果 | 搜索无结果空态 | 加载失败 | 保留 |
| `Sell` | 标签 | 标签徽标、标签选择、添加标签、标签管理 | 价格、收藏 | 保留 |
| `Settings` | 设置 | 设置页签、播放设置入口 | 更多菜单、筛选 | 保留 |
| `Share` | 分享 | 分享文件、链接、时间点、录屏 | 外部打开、导出播放列表 | 保留 |
| `Shuffle` | 随机播放 | 随机播放全部 | 循环、排序乱序 | 保留 |
| `SkipNext` | 下一项 | 下一集、下一首、播放下一个 | 快进 | 保留 |
| `SkipPrevious` | 上一项 | 上一集、上一首 | 快退 | 保留 |
| `Sort` | 排序 | 排序菜单触发与排序菜单项 | 筛选 | 保留 |
| `Speed` | 倍速 | 倍速入口、倍速 HUD、长按倍速提示 | 快进 | 保留 |
| `Star` | 已收藏（实心） | 已收藏状态、取消收藏操作 | 评分、推荐 | 保留 |
| `StarBorder` | 未收藏（描边） | 未收藏状态、添加收藏、收藏页签 | 已收藏状态 | 保留 |
| `StopCircle` | 停止录制 | 停止屏幕录制 | 停止播放、关闭弹层 | 保留 |
| `Subtitles` | 字幕 | 字幕入口、字幕轨选择、外挂字幕 | 歌词、说明文字 | 保留 |
| `Timer` | 定时停止 | 睡眠定时入口与 HUD | 历史时间、计时器录制 | 保留 |
| `Undo` | 撤销 | 撤销上一步操作、队列移除撤销 | 返回、重做 | 保留 |
| `Videocam` | 录制屏幕 | 开始录制屏幕、录制成功 | 视频媒体类型、画中画 | 保留 |
| `VideocamOff` | 录制失败 / 关闭录制 | 录屏失败提示 | 无视频类型、音量静音 | 保留 |
| `ViewAgenda` | 列表视图 | 切换为列表视图 | 网格视图、菜单 | 保留 |
| `VisibilityOff` | 隐藏媒体 | 隐藏媒体入口、隐藏媒体页、隐藏状态 | 隐私说明、关闭显示 | 保留 |
| `VolumeUp` | 音量 | 音量按钮、音量 HUD、音量设置 | 静音状态、音轨 | 保留 |
| `VolumeX` | 静音 | 静音按钮、音量 0 HUD | 音量正常状态、录制关闭 | 保留 |
| `WarningAmber` | 警告 | 非阻塞限制提示、警告状态条与空态 | 错误、破坏操作确认 | 保留 |
| `WbSunny` | 亮度 | 亮度设置入口与亮度 HUD | 浅色主题切换、天气 | 保留 |
| `Fullscreen` | 进入全屏 | 进入全屏按钮 | 退出全屏、画中画 | 保留 |
| `ExitFullscreen` | 退出全屏 | 退出全屏按钮 | 进入全屏 | 保留 |
| `CheckCircle` | 完成 / 就绪 | 成功完成状态、更新就绪、操作完成 | 普通选中、错误 | 保留 |

**图标表统计**：共 69 个；`一图多义` 6 个（`FolderOpen`、`MusicNote`、`PlayArrow`、`PlaylistPlay`、`Repeat`、`Replay`）；`含义不明` 1 个（`FileDownload`）；`未使用` 2 个（`Delete`、`MicOff`）。W0 需按修正方案新增媒体库图标（如 `Library`）、歌词图标、A-B 图标、重置进度图标与下载图标，并删除两个未使用图标。

## 7. 动效
### 7.1 动效 Token（全部 spring，阻尼比固定 1.0，无回弹）
| Token | Compose 参数 | 视觉时长 | 用途 |
|---|---|---|---|
| `motionMicro` | `spring(dampingRatio = 1f, stiffness = 1200f)` | 约 120ms | 按压、开关、选中态、退出、快速状态切换。 |
| `motionShort` | `spring(dampingRatio = 1f, stiffness = 700f)` | 约 180ms | 提示进出、底栏显隐、列表项入场、页面转场。 |
| `motionMedium` | `spring(dampingRatio = 1f, stiffness = 420f)` | 约 220ms | 底部弹层、展开与收回（同一元素）。 |
| `motionLong`（可选） | `spring(dampingRatio = 1f, stiffness = 260f)` | 约 300ms（95% 收敛 294ms） | 关键转场仅在设置「长动效（motionLong）」开启时使用；默认关闭不启用。 |

### 7.2 进入与退出规范
| 场景 | 进入 | 退出 | 档位 |
|---|---|---|---|
| 提示条 / 列表项 / 底栏 | 淡入 + 位移 Y 8dp→0 | 淡出 + 位移 Y 0→4dp | 进 `motionShort`；出 `motionMicro` |
| 页面转场 | 淡入 + 位移 8dp→0 | 淡出 + 位移 0→4dp | 进 `motionShort`；出 `motionMicro` |
| 播放页 ↔ 媒体库共享容器转场 | 媒体缩略图容器经 sharedBounds 展开为播放页全屏容器，内容交叉淡换；路由层只淡入不做位移；转场进行中隐藏参与共享缩略图的角标/进度/文案叠加层与播放页视频表面层 | 播放页容器经 sharedBounds 收缩回媒体缩略图并交叉淡换；路由层只淡出不做位移；横屏退出先按旋转过渡回转竖屏再收缩；离场转场中隐藏播放页全部控件层仅保留容器底色，落定后叠加层恢复 | 边界 `motionMedium`；内容进 `motionShort` / 出 `motionMicro`；横屏退出回转 `rotation` |
| 底部弹层 / 展开区 / 进度条展开收回 | 淡入 + 位移 8dp→0（弹层由底部滑入） | 淡出 + 位移 0→4dp（弹层向下滑出） | `motionMedium` |
| 主题切换 | 同一元素颜色过渡（`animateColorAsState`，短 spring） | 同左 | `motionShort` |
| 按压反馈 | 缩放至 0.98 | 回到 1.0 | `motionMicro` |
| 加载指示器 | 延迟 180ms 后才淡入 | 淡出 | 进 `motionShort`；出 `motionMicro` |
| 关键转场可选档（设置「增强动效」「长动效（motionLong）」，默认关闭） | 默认关闭与页面转场一致（淡入 + 位移 8dp→0、进 `motionShort`）；开启增强动效为 16dp→0、进 `motionMedium`；开启长动效为进 `motionLong`（位移保持 8dp→0）；两档叠加为 16dp→0 + 进 `motionLong` | 默认关闭 0→4dp、出 `motionMicro`；开启增强动效 0→8dp、出 `motionShort`；开启长动效出 `motionMedium`（位移保持 0→4dp）；两档叠加 0→8dp、出 `motionMedium` | 默认 `motionShort`/`motionMicro`；增强 `motionMedium`/`motionShort`；长动效 `motionLong`/`motionMedium`；叠加 `motionLong`/`motionMedium` |

- 同一事物的状态变化必须由同一元素完成（如播放器常驻细进度条 ↔ 完整进度条展开收回、锁定态显示 ↔ 解锁入口、顶部标题文本更新），禁止用两个元素交叉淡入淡出。
- 遵循系统「移除动画」设置：系统动画时长缩放为 0 时，直接到达目标状态，不做位移、缩放与淡入淡出。
- 关键转场可选档当前唯一消费方为设置二级页转场（`SettingsScreen` 经 `LocalMotionOptions` + `MotionPolicy.resolve` 解析）；两开关默认关闭时与既有 `Motion.Enter`/`Motion.Exit` 预设及 8dp/4dp 位移逐像素一致。
- 禁止无限循环装饰动画；列表滚动落位可用 `motionMedium` spring。

### 7.3 禁止项
- 禁止回弹或过冲（`dampingRatio` 不得小于 1.0）。
- 禁止放大超过 1.0 的弹出与转场（删除旧播放页 0.92 缩放转场与旧 TV 焦点 1.05 放大）。
- 禁止两个元素交叉淡入淡出（顶层标题、常驻进度条与完整进度条必须同元素过渡）。
- 禁止 `tween`、Material 3 easing 曲线、关键帧动画与自写缓动；禁止页面散落数字时长与自定义曲线。
- 禁止去掉按压反馈或跳过减动降级。
- 按压覆盖层唯一实现为 `AppFocusIndication` / `AppPressIndication`（16% `accent` + 12% `onAccent` 圆角矩形，沿控件自身形状与边界绘制）：触控热区与视觉盒分离时经 `rememberAppPressIndication` 只铺在视觉盒（如 40dp 图标容器、20dp 复选框/单选框、40×24dp 开关轨道、芯片视觉盒、44/40dp 按钮视觉盒）；不得用整块底色替换（78% 黑或 `surfaceSunken` 大圆角底块）、不得让圆形控件出现圆角矩形按压层、不得出现多层嵌套。独立成形的按钮/图标/卡片保留 0.98 缩放；铺满静态卡片或列表行的行控件（设置入口行、设置开关行、媒体列表行）不缩放内容，按压覆盖层与承载卡片/行边界四边齐平，避免卡片静止时的白环与内容位移。

## 8. 触觉反馈
四档语义，全部通过 `AppHaptics` 调用；所有共享可点击组件内置触觉，页面不得手写平台触觉 API。

| 档位 | 语义 | 触发场景 | Android 映射 |
|---|---|---|---|
| `tap` | 普通点击 | 按钮、图标按钮、列表行、卡片、菜单项点击；双击累加每次位移一次；逐秒位移每移动 1 秒一次（同一档，不随加速变强）；临时倍速每跨一档一次；进度条拖动只在起步与停止各一次 | `HapticFeedbackConstants.CLOCK_TICK` |
| `select` | 选择切换 | 开关、芯片选中、单选与复选框、页签切换、锁定倍速确认 | `HapticFeedbackConstants.CONTEXT_CLICK` |
| `primary` | 主操作 | 主按钮（播放/暂停、导入、确认主操作） | `HapticFeedbackConstants.CONFIRM`（API 26–29 回退 `LONG_PRESS`） |
| `destructive` | 破坏操作 | 删除、移除、清空、重置等破坏操作及其确认 | `HapticFeedbackConstants.REJECT`（API 26–29 回退 `LONG_PRESS`） |

- 遵循系统触觉设置：系统触觉关闭或应用触觉开关关闭时不触发任何触觉。
- 进度条拖动只在起步与停止各触发一次 `tap`；逐秒位移每移动 1 秒触发一次 `tap`；临时倍速横向滑动每跨一档触发一次 `tap`；禁止每帧触发。
- 刻度尺（`AppRuler`）拖动每跨一档触发一次触觉：跨到调用方指定整档（睡眠定时 5 的倍数、倍速 0.5 的倍数、音量 50% 的倍数）用 `select`，其余用 `tap`；松手一次 `select` 确认震；点击主刻度标签按目标档位 `tap`/`select` 一次；起点为强档不触发，一步跨过多档经过强档按强震处理。
- 带锚点的滑杆（`AppSlider` 配 `strongHapticValues`，如均衡器频段）：拖动每跨一档 `tap` 轻震，跨入或落在强震锚点（0 dB）用 `select` 强震；停在同一档不重复震动；松手不追加触觉；双击归零触发一次 `select`。
- 禁用、加载中与不可用控件不触发触觉。

## 9. 手势语法（播放器）
> 来源：`docs/backlog/redesign-2026-12/02-interaction-decisions.md`（播放交互决策 v2）。屏幕按当前画面宽度三等分为左区 / 中区 / 右区，竖屏与横屏同样三等分；所有手势先判区域，再判类型。

### 9.1 区域与手势表

| 区域 | 手势 | 行为 | 参数与边界 |
|---|---|---|---|
| 全区域 | 单击画面 | 显示 / 隐藏控件 | 全区域统一延迟 250ms 判定；窗口内第二次点击判双击并取消单击动作；窗口内第二次按下并保持转入序列手势或长按，同样取消单击动作；窗口超时单击生效，且该次点击永久失去双击资格，此后下一次点击是全新单击；按下瞬间给一次极轻触觉反馈。 |
| 左区 | 双击 | 快退 5 秒 | 双击后同区域每点一次累加再退 5 秒。 |
| 右区 | 双击 | 快进 10 秒 | 双击后同区域每点一次累加再进 10 秒。 |
| 中区 | 双击 | 播放 / 暂停 | 不进入累加。 |
| 左区 | 单击后长按 | 逐秒后退 | 进入、节奏、触觉与播放状态见 §9.2。 |
| 右区 | 单击后长按 | 逐秒前进 | 同左区，方向相反。 |
| 全区域 | 长按 | 临时倍速 | 见 §9.3。 |
| 全区域 | 临时倍速态 + 横向滑动 | 调速 | 见 §9.3。 |
| 全区域 | 临时倍速态 + 下划 | 锁定倍速 | 见 §9.3。 |
| 全区域 | 临时倍速态 + 上划 | 取消临时倍速 | 回到原倍速。 |
| 进度条 | 拖动 | 精细落点 | 拖动时时间轴放大并显示帧预览与时间码；与逐秒位移并存。 |
| 快退 / 快进按钮 | 按住 | 连续步进 | 按下立即一步，350ms 后每 150ms 一步；松手即停。 |

### 9.2 双击累加与逐秒位移

- 双击累加：首次双击触发一次位移；之后在同一区域的每一次点击（单击即可）各累加同样步长；距上一次点击超过 1.2 秒、换区、长按或滑动即退出累加；HUD 显示累计位移（如 `−15s`），不逐次闪烁。
- 暂停状态下左 / 右区双击仍按步长执行，不做逐帧。
- 逐秒位移进入：左 / 右区单击抬起后 600ms 内，同区域再次按下并保持 ≥250ms 进入；超过窗口或换区按普通长按处理（进入临时倍速）。单击生效只作废双击资格，不作废本序列窗口。
- 逐秒位移节奏：按住累计 0.5 秒移动第 1 秒；移动间隔依次为 0.5 → 0.3 → 0.2 → 0.15 → 0.12 → 0.10 秒，0.10 秒封顶。
- 逐秒位移触觉：每移动 1 秒触发一次 `tap`，同一档强度，不随加速变强。
- 逐秒位移与双击累加气泡：显示累计位移（如 `−3s` / `+7s`），数字用等宽字体；以进度条气泡展示在当前进度位置上方（数字不逐 tick 播报），不悬在画面中部、不遮挡字幕与画面中心；气泡为主题强调色实心胶囊（背景 `accent`、前景 `onAccent`，圆角 `radiusPill`，对比度 ≥4.5:1）。
- 进度条气泡规则：进度条常驻开启时无论是否呼出控件，气泡始终显示在进度条当前进度位置；常驻关闭且控件收起时，操作期间底部临时出现与常驻同款的 2dp 细进度条（无衬底、无描边、无外框、无端帽）并显示气泡，操作结束随临时细条淡出；横向滑动进度由进度条自身的拖动时间气泡（含帧预览）承担，不再弹居中 HUD 胶囊；气泡中心对齐当前进度位置（两端在轨道内夹取），底边位于轨道顶上方 8dp。
- 逐秒位移播放状态：进入时暂停播放；松手提交位移并恢复播放；进入前本就暂停则保持暂停；位移期间画面静止。
- 退出：松手即停。

### 9.3 临时倍速与锁定倍速

- 进入：任意区域长按 ≥250ms 且不在逐秒位移的序列窗口内，立即进入临时倍速态。
- 倍率：进入倍率恒等于播放设置的「长按倍速」设定值（默认 2.0×），不参考当前播放倍速。
- 调速：进入后保持按住横向滑动，每 48dp 一档，步长 0.5×，范围 0.5×–4.0×，吸附到档位，向右更快；长按态下横向滑动一律解释为调速，不再是进度 / 音量 / 亮度手势；每跨一档一次 `tap`。
- 滑动死区：进入临时倍速态后位移 < 12dp 不判为滑动。
- 锁定：保持按住向下划动，圆环进度约 0.5 秒填满即锁定当前倍率；锁图标由虚变实并伴随一次 `select`；锁定后松手倍率保持。
- 临时倍速气泡：进入临时倍速态后，当前倍率以进度条气泡显示在当前播放进度位置上方（与亮度和音量居中 HUD 分离），气泡为主题强调色实心胶囊（背景 `accent`、前景 `onAccent`，圆角 `radiusPill`，对比度 ≥4.5:1），不再使用顶部居中倍速胶囊；下划锁定圆环保留顶部固定栈槽 2 水平居中。
- 常驻倍速胶囊：锁定后播放页常驻一个倍速胶囊（如 `1.5×`），点击取消锁定并回到进入前倍速。
- 取消：上划取消临时倍速并回到原速；松手未锁定同样回到原速。
- 持久化：临时倍速与锁定倍速都不写入该视频的持久播放状态，下次打开回到默认。
- 音高：倍速默认保持音高；播放设置提供「保持音高」开关并标明默认值。

### 9.4 手势开关组

- 播放设置提供手势开关组：横向滑动调进度、双击快进快退、单击后长按逐秒位移、长按临时倍速。
- 关闭某项时对应手势不触发，且不留残余状态；在途手势立即清理并恢复原状态。
- 触觉遵循系统触觉设置与应用触觉反馈开关。

### 9.5 引导与提示

- 进入临时倍速态时，画面顶部显示「左右划动调速 · 向下划动锁定」，配左右箭头与向下箭头的微动画；不遮挡字幕与画面中心。
- 下划锁定进行中，顶部固定槽位内的圆环进度条持续填充，锁图标由虚变实；圆环未满时提示「继续下划」。
- 锁定完成时锁图标闭合动画与一次 `select` 触觉。
- 逐秒位移与双击累加在进度条气泡显示累计位移；逐秒位移每秒一次刻度跳动。
- 完整引导在前 5 次进入临时倍速态时显示：首次约 3 秒，之后约 2 秒；第 6 次起只显示进度条倍速气泡。
- 播放设置提供「重置手势引导」。

### 9.6 旋转过渡

- 播放页不因旋转重建：`MainActivity` 声明 `configChanges="orientation|screenSize|screenLayout|keyboardHidden"`，播放器实例与播放状态跨配置保留，播放不中断。
- 平滑过渡：画面与控件从竖屏布局连续过渡到横屏布局，约 400–600ms；期间画面始终居中可见、不闪黑、不重建；字幕随过渡连续移动。
- 收尾：系统栏与沉浸式切换延后到过渡结束。
- 播放设置提供「旋转过渡：即时 / 平滑」两档；不做倒计时。

### 9.7 磁吸与触觉

- 进度条靠近 0% / 100% 各 1.2% 磁吸到端点；倍速预设 ±0.02x、音量 0% / 100% / 300% ±0.02 磁吸。
- 触觉：双击累加每次位移一次 `tap`；逐秒位移每移动 1 秒一次 `tap`；临时倍速每跨一档一次 `tap`；锁定倍速确认一次 `select`。

## 10. 播放页界面规约

| 元素 | 规约 |
|---|---|
| 进度条 | 播放页唯一进度条元素：同一元素在常驻细条（2dp 视觉高、槽位 2dp、贴屏幕最底边 bottom 0dp 且不加导航栏 inset；无衬底、无描边、无外框、无端帽圆点，两端最多 1dp 圆角；无滑块、无交互）与完整进度条（48dp 热区、A-B 标记、拖动帧预览与时间码）之间连续过渡；展开与常驻同色：轨道 `ProgressTrack`（`#808080` 60%）与缓冲 `ProgressBufferedTrack`（`#808080` 85%），填充取主题 `accent`；展开态轨道左右缘与内容盒完全重合（竖屏 16dp、横屏 max(cutout 左右, 导航栏水平) + 16dp），常驻收起态轨道左右内缩取 `max(内容盒内缩, 屏幕底部圆角半径 + 2dp)`（API 31+ 读 `WindowInsets.getRoundedCorner` 左右下角较大值，API < 31 读不到时回退 32dp 安全内缩），收起/展开内缩差随现有 spring 展开分数连续过渡，`PlayerSeekBar` 内部不做额外绘制内缩；滑块圆心只在轨道两端之间移动，圆点半径允许溢出内容盒；常驻细条不接收点击，热区在展开后的完整进度条上。手势倍速与位移累计以进度条气泡显示在当前进度位置（气泡中心对齐当前进度并夹取在轨道内，底边位于轨道顶上方 8dp，RTL 镜像物理分数），气泡为主体强调色实心胶囊（背景 `accent`、前景 `onAccent`，圆角 `radiusPill`，对比度 ≥4.5:1），不新增衬底、描边、外框或端帽，也不增加实心激活底块。 |
| 对齐网格 | 播放器 chrome 共用三段式内容盒：竖屏左右 16dp，横屏左右 `max(cutout 左右, 导航栏水平) + 16dp`；展开态进度条、时间、传输组、工具组与标题同用内容盒左右缘。竖屏呼出态传输组（上一首/快退/播放暂停/快进/下一首）整体水平居中于内容盒与屏幕中心（±1dp），时间恒靠左对齐内容盒，工具组恒靠右对齐内容盒；横屏传输组居中于画面层。 |
| 标题区 | 竖屏顶栏标题固定在 A1 按钮行下方 8dp 处（两行：`heading` 17/600 主行 + `caption` 13/400 路径副行），仅随控件一起显隐，不做位移或缩小动画；横屏呼出态顶部只有一行 48dp：返回在左、标题与路径同行紧跟（标题最多占标题容器宽度 62%，路径占剩余宽度，均单行省略）、右侧按钮组靠右，三者居中对齐且互不重叠。主行取去扩展名的文件名；副行取含已导入文件夹名的完整路径（`A/B/c.mp4`，根目录文件同样显示 `A/c.mp4`）；文件夹名缺失或空白时退回仅相对路径且根目录文件不重复显示副行；外部媒体保持 URI 所在目录。收起控件时顶部整层（按钮行、标题/路径）按整层高度向上位移淡出，与底部控制层向下位移淡出方向对称，不得原地消失。 |
| 常驻显示 | 设置只保留「常驻显示进度条」开关（默认开启，显式关闭保持关闭）；收起控件时标题与路径完全隐藏，只保留贴屏幕底边的常驻细进度条，与完整进度条为同一元素的状态过渡。常驻关闭且控件收起时，手势操作期间底部临时显示与常驻同款的 2dp 收起细条承载气泡，操作结束淡出；常驻开启时无论是否呼出控件，气泡始终显示在进度条上。 |
| 系统栏 | 视频播放页仅在控制层被单击呼出时显示系统栏；长按调速、双击位移累加、逐秒位移、横向/纵向滑动、拖动进度与单击待定窗口等手势进行期间系统栏保持隐藏（含长按不因 holding 状态呼出系统栏），控件收起时全程沉浸。 |
| 手势进度撤销 | 逐秒位移、双击累加与横向拖动改变进度后，底部右上方短暂出现 `AppHudPill`「撤销」胶囊（`surface` 底 + 1px 发型描边 + `radiusPill`，与锁定倍速胶囊同款），点击回到手势前进度；无操作 4 秒后自动消失（3–5 秒窗口），新手势开始时暂时隐藏并在结束时替换撤销目标；收起态高于常驻细进度条与底部安全区，展开底栏时抬到底栏上沿上方 8dp，不与常驻进度条/展开底栏/手势气泡重叠。 |
| 底部工具激活态 | 倍速 ≠ 1.0、定时已设、锁定已开、音量 >100% 时只把图标或文字本身染成 `appDesignPalette.accent`，不得画任何实心底块或描边；倍速文字放在 48dp 槽位内居中、无背景、无描边、宽度固定不随数值跳宽；非激活态保持中性 `overlayText` / `OverlayTextPrimary`。 |
| 锁定 | 锁定后不显示全屏黑遮罩与居中大锁，画面保持完全可见；只保留不遮挡画面的解锁入口（屏幕边缘 48dp 圆形按钮；触屏唤醒后定时自动隐藏，单击或确认键唤出）。 |
| 播放设置 | 播放设置是单层内联面板，无二级弹页与嵌套弹层；分区顺序为播放速度、画面、手势、其他、媒体工具、媒体信息与 A-B 循环。 |
| 设置不重复 | 播放相关设置只在播放设置面板出现（当前倍速、保持音高、倍速生效范围、画面比例、亮度、手势开关组、长按倍速、双击步长、旋转过渡、重置手势引导）；软件设置的手势与触控页只保留全局触觉反馈开关。音轨与字幕、定时停止、播放队列只在底部控制条提供入口，播放设置不重复这三项。理由：底栏已有入口；播放界面做减法；面板保持单层，不留跳转到底栏功能的入口。 |

## 11. 提示通道
### 11.1 全局唯一提示宿主
- `AppNoticeHost` 位于应用根部，全局唯一；禁止各页面自建 Snackbar 宿主，禁止 `Toast.makeText`（门禁扫描）。
- 同一时刻只显示一条提示。带撤销动作的提示（`undoable`）停留 **6 秒**，普通提示停留 **4 秒**；普通提示与带撤销提示都排队，不丢弃。队列上限 3 条；超出时丢弃最旧的普通提示，带撤销的提示永不丢弃。
- 关闭方式：可上滑或左右滑动关闭；可点关闭按钮；不阻塞操作、不抢焦点、不覆盖系统栏安全区。
- 视觉：`surface` 底、无描边 + `radiusControl` 12dp，最小高 48dp，左右内边距 16dp、上下 12dp，距底部 16dp + 导航栏安全区，左右各留 20dp；正文 `body` 15/400 `textPrimary`；操作文字 `label` 13/500 `accent`；关闭按钮 `Close` 16dp，热区 48dp、视觉 40dp。
- 唯一消息模型 `AppNotice`（文本/资源/复数、可选撤销动作）；删除旧 `AppUiMessage` 与 `AppUndoSnackbarMessage` 双模型。

### 11.2 其他反馈通道
| 通道 | 用途 | 规则 |
|---|---|---|
| `AppStatusBanner` | 持久非阻塞状态（更新下载、权限受限、扫描失败） | 内联于内容顶部；`surfaceSunken` 底、`radiusControl` 12dp、无描边、内边距 12/16dp；图标 20dp；可关闭，不遮挡内容。 |
| `AppBottomSheet` | 设置面板、列表选择、详情 | 顶角 `radiusSheet` 24dp，`surface` 底，只配 `scrim`，可下滑关闭，内容左右 20dp、底部 24dp；拖柄 32×4dp `radiusPill` `borderControl`。 |
| `AppConfirmSheet` | 确认与破坏性操作 | 优先于对话框；标题 `heading`、正文 `body`；默认焦点在取消；可下滑关闭等于取消；破坏操作按钮用 `danger` 实底。 |
| `AppAlertDialog` | 仅输入表单等必须模态且不适合弹层的场景 | 宽最大 360dp，`radiusCard` 16dp，`surface` 底，`scrim` 遮罩，无投影，内边距 24dp，按钮右对齐间距 8dp。 |
| HUD | 播放器瞬时状态（音量、位移、倍速、定时） | 仅播放器覆盖层使用；无操作 1.1s 自动消失；锁定倍速胶囊常驻到取消；不承载可撤销操作。 |
| 手势进度条气泡 | 播放器手势倍速（如 `2.0×`）与位移累计（如 `−3s` / `+7s`）瞬时信息 | 进度条气泡承载，不悬在画面中部；常驻进度条开启时无论是否呼出控件都在进度条上显示；常驻关闭且控件收起时操作期间底部临时出现同款 2dp 收起细条并显示气泡；气泡中心对齐当前进度位置（轨道内夹取）、底边位于轨道顶上方 8dp，RTL 镜像；主题强调色实心胶囊（背景 `accent`、前景 `onAccent`，圆角 `radiusPill`，对比 ≥4.5:1）；不新增衬底、描边、外框、端帽或实心激活底块；不承载可撤销操作。 |
| 更新提示与下载进度细线 | 顶部更新横幅（发现/下载中/等待 Wi-Fi/失败/就绪）与底栏下载进度细线 | 横幅为独立卡片：`surface` 底 + `updateBannerBorder` 边界 + `AppRadii.card` 16dp 圆角，与页面内容同水平边距 16dp；宿主把卡片布局底边经 `AppTopBarBannerReservation` 发布，页面顶栏末端占位把内容推下，横幅不压住其它卡片；内容左右内边距 16dp、标题行 + 内容区纵向排布，主操作 `AppButton Primary` 全宽实底、次操作 `AppButton Secondary` 全宽描边（含「开启通知」与取消下载），按钮左/右缘与卡片内容盒对齐；滑动位移修饰符先于 border，拖动与收起时边框与内容同步位移淡出；设置 → 软件更新页内不显示全局横幅与就绪弹层；无操作 5 秒自动淡出收起（记录当前横幅键不重复弹出），用户点击/滑动/按按钮取消本次计时；收起后仍可在「设置 → 软件更新」查看与操作。下载中且横幅收起时，在底部导航条上边界画 2dp 进度细线（强调色填充 + `ProgressTrack` 中性灰半透明轨道，无衬底、无描边、无端帽、无文字卡片、无点击交互，不进入导航按压/选中胶囊区域），下载完成或失败后淡出消失。检查更新失败显示「无法检查更新」与全宽「重试」入口，不得显示已是最新版本；更新相关弹层关闭后焦点回到触发元素或后备更新操作，失败转入不可见焦点回收锚点，不跳到页面首个按钮。 |

## 12. 可逆性与撤销
### 12.1 判定规则
| 操作类型 | 执行策略 | 反馈 |
|---|---|---|
| 可逆（能通过事务快照或软删除真正恢复） | 先执行，不弹确认；给带「撤销」的提示，停留 6s | 提示带撤销按钮；撤销立即生效并关闭提示。 |
| 不可逆（无法恢复或恢复成本高） | 必须先确认（优先 `AppConfirmSheet`，默认焦点在取消，确认按钮用 danger） | 确认后才执行；禁止提供假撤销。 |

- 撤销必须**真正恢复数据**：写库使用事务快照或软删除标记；撤销栈至少保存最近一条快照；撤销回调必须幂等，连续操作各自独立撤销。
- 边界：撤销窗口内进程被杀或应用重启时，撤销记录在 24 小时内仍可恢复；撤销记录持久化在数据库。W0 只提供基础设施与单测，各页面在 W1–W4 接入。
- 撤销提示显示期间，后续提示排队等待，不得顶掉带撤销的提示。

### 12.2 操作清单
| 操作 | 类型 | 执行前确认 | 撤销恢复方式 |
|---|---|---|---|
| 清空最近播放 / 清空播放历史 | 可逆 | 否 | 事务快照恢复原记录与顺序。 |
| 历史单条 / 批量移除、隐藏媒体 | 可逆 | 否 | 按条目 id 快照恢复。 |
| 导入文件夹合并到父级 | 可逆 | 否 | 事务回滚子文件夹行与关联。 |
| 目录批量移除、移除当前媒体、移除导入文件夹 | 可逆 | 否 | 软删除/快照恢复记录与标签、字幕、歌词关联；原文件不动。 |
| 重置观看进度 / 标记未看完 | 可逆 | 否 | 保存进度快照并恢复。 |
| 标签删除、标签合并 | 可逆 | 否 | 快照恢复标签、媒体关联与顺序。 |
| 移除播放队列项 | 可逆 | 否 | 按原位置插回。 |
| 恢复默认设置 | 可逆 | 否 | 保存设置快照 6s 内可恢复。 |
| 清理缩略图 / 进度预览缓存 | 不可逆 | 是 | 缓存删除后无法真正恢复，不提供假撤销。 |
| 系统跳转、卸载等外部动作 | 不可逆 | 是 | 无撤销。 |

## 13. 组件清单
> 通用尺寸约定：按钮/输入框触控高度 44dp 或 48dp；所有可点控件触觉由组件内置；所有图标按钮必须带说明。以下「何时不用」是硬约束。

| 组件 | 用途 | 变体 | 状态 | 尺寸与内边距 | Token 用法 | 何时不用 |
|---|---|---|---|---|---|---|
| `AppTopBar` | 页面顶栏 | 标准 / 带副标题 / 搜索态 / 多选态 | 默认 | 高 56dp，左右 20dp；可选 `contentMaxWidth` 使标题行随内容列限宽居中（设置页取 640dp）；返回与操作图标按钮热区 48dp、视觉 40dp；标题 `title` 22/600，副标题 `caption`；操作间距 8dp | `bg` 底、无底线、标题 `textPrimary`、副标题 `textSecondary` | 播放器沉浸页（用覆盖层顶栏）；空态页可用标题块代替。 |
| `AppButton` | 文字按钮唯一组件 | `primary` / `secondary` / `destructive` / `ghost` / `neutral` | 默认 / 按下 / 禁用 / 加载 | 热区 48dp、视觉 44dp（`destructive` 与 `ghost` 视觉 40dp），默认最小宽 88dp、左右内边距 20dp（`AppButtonOptions(compact = true)` 取消最小宽并取左右 12dp 内边距，用于区块标题行尾短暂文字操作）；文字 `label` 13/500；图标 16dp；图标间距 8dp；按钮间距 8dp | `primary`：`accent` 底 `onAccent` 字 `radiusControl` 12dp；`secondary`：`surface` 底 1dp `borderControl` `textPrimary` `radiusControl`；`destructive`：无底无框 `danger` 字（仅确认弹层破坏确认等规范豁免场景）；`ghost`：无底无框 `accent` 字可点按文字；`neutral`：无底无框 `textSecondary` 字中性文字按钮（页面正文破坏性触发器，配二次确认）；可点按文字统一 0.98 + 按压覆盖层（见 §2.5） | 列表行整行操作用行点击；图标专用操作用图标按钮；破坏性操作必须配确认。 |
| `AppIconButton` | 图标按钮 | 顶栏 / 列表行次要操作 / 圆形（播放器、封面叠加） | 默认 / 按下 / 选中 / 禁用 | 热区 48×48dp、视觉 40×40dp，圆角 `radiusControl` 12dp（圆形变体 `radiusPill`）；图标 24dp（列表行 20dp）；按下缩放 0.98 | `textSecondary` 默认，激活 `textPrimary` 或 `accent`，禁用 `textTertiary`；按压覆盖层经 `rememberAppPressIndication` 只铺在 40dp 视觉盒内（圆形变体为圆形、与圆形衬底同形同界）；共享指示层只画焦点环 | 有文字含义更清楚的操作用 `AppButton` 或菜单文字项；禁止无说明图标按钮。 |
| `AppTextField` | 单行/多行输入 | 标准 / 错误 / 多行 / 搜索框 | 默认 / 聚焦 / 错误 / 禁用 | 高 48dp，左右内边距 16dp，圆角 `radiusControl` 12dp；输入文字 `body` 15/400 `textPrimary`；标签/占位 `caption`；前置图标 20dp | `surface` 底 + 1dp `borderControl`；聚焦 2dp `focusRing`；错误 1dp `danger` + `caption` `danger`；禁用 `surfaceSunken` + `textTertiary` | 只读信息用文本行；无需输入的筛选用芯片。 |
| `AppSearchField` | 搜索输入 | 折叠 / 展开 | 默认 / 聚焦 / 有内容 | 高 44dp，左右 12dp，圆角 `radiusControl` 12dp；前导 `Search` 20dp；清除 `Close` 20dp 图标按钮热区 48dp、视觉 40dp | `surfaceSunken` 底无描边；聚焦 2dp `focusRing` | 全局搜索入口用顶栏图标按钮；单项筛选用芯片。 |
| `AppCard` | 内容卡片 | 静态 / 可点击 | 默认 / 按下 / 选中 | 圆角 `radiusCard` 16dp，内边距 16dp；卡片间距 12dp；可点击卡 1dp 描边 | 静态：`surface` 底无描边；可点击：1dp `borderHairline`（例外：卡片靠标题文字标识可点击性）；按下走共享圆角按压覆盖层 + 0.98（不切换底色）；选中 `accentSoft` 底 | 单个条目用列表行；不做无意义卡片套卡片。 |
| `MediaListRow` | 媒体/文件夹/设置列表行 | 媒体行 / 文件夹行 / 设置项行 / 开关行 | 默认 / 按下 / 选中 / 禁用 | 左右 16dp、上下 12dp，最小高 64dp；缩略图 96×54dp 圆角 `radiusSmall` 8dp；文字与缩略图间距 12dp；标题 `item` 15/500 最多 2 行，副信息 `caption`；行尾图标按钮热区 48dp、视觉 40dp；分隔线 1dp 左右缩进 16dp | `bg` 底；按压与长按走共享 12dp 圆角按压覆盖层（沿主点击行边界，不含右侧独立菜单列），选中以内容同宽 `accentSoft` 底色表达；设置项入口行与开关行在零内边距设置卡内铺满卡片、16dp 卡片圆角共享覆盖层贴卡 0px、不缩放内容；指示层只画焦点环；分隔线 `borderHairline`；缩略图无静态描边 | 详情正文用页面段落；空态用 `EmptyState`。 |
| `AppChoiceChip` | 单选/多选/筛选芯片 | 单选 / 开关筛选 / 标签筛选 | 未选 / 选中 / 禁用 | 热区 48dp、视觉 36dp，最小宽 44dp，左右 12dp，圆角 `radiusSmall` 8dp；文字 `label` 13/500；图标 20dp；芯片间距 8dp | 未选：`surface` 底 + 1dp `borderControl` + `textSecondary`；选中：`accentSoft` 底 + `onAccentSoft` + 1dp `accent`；禁用 `surfaceSunken` + `textTertiary` + `borderHairline` | 长文字选项或 ≥4 项用底部弹层单选列表；纯执行操作不用芯片。 |
| `AppSwitch` | 布尔开关 | 设置行内 / 独立 | 开 / 关 / 禁用 | 轨道 40×24dp 圆角 `radiusPill`，滑块 20dp，热区 48dp | 开：`accent` 轨道 + `surface` 滑块；关：`surfaceSunken` 轨道 + 1dp `borderControl`；禁用 `textTertiary` | 多选一用分段芯片；立即执行动作不用开关。 |
| `AppCheckbox` / `AppRadio` | 勾选与单选 | 复选框 / 单选圆点 / 三态 | 未选 / 选中 / 部分 / 禁用 | 图形 20dp，热区 48dp；复选框 `radiusSmall` 8dp，单选 `radiusPill` | 选中 `accent` 填充 + `onAccent` `Check` 20dp；未选 1dp `textTertiary`（复选框例外，对三级表面 ≥3:1）；`AppRadio` 未选仍用 `borderControl` | 单个布尔项用 `AppSwitch`；选项少且需全宽点击用列表行单选。 |
| `AppSlider` / `AppSeekBar` / `AppLinearProgress` | 滑杆与进度条 | 带滑块滑杆 / 带锚点滑杆（均衡器频段）/ 进度条 / 常驻细条 / 线性进度 | 默认 / 拖动 / 禁用 | 进度条高 4dp 圆角 `radiusPill`；滑块 16dp 圆形；触摸热区高 48dp；拖动时间气泡用 `caption`；可选 `centerTickValue` 中心刻度线 2dp×28dp（`SliderCenterTickWidth/Height`）中性灰（`textTertiary`，禁用 `borderControl`），先于轨道与滑块绘制：中段（轨道 4dp 与滑块 16dp 直径）覆盖刻度、滑块居中时上下各外伸 6dp，已播轨道不被刻度切分；`magneticAnchors` + `magneticRange` 磁吸；`strongHapticValues` 启用逐档触觉、`onDoubleTap` 双击回调；`setProgress` 后回调 `onValueChangeFinished` | 轨道 `surfaceSunken`；已播 `accent`；缓冲 `borderControl`；滑块 `accent` + 2dp `surface` 边（既有规格，非本次新增装饰）；下载进度不覆盖颜色；未配 `strongHapticValues` 时保持起步与松手各一次 `tap` | 精确数值输入用步进按钮 + 数字；多档离散用芯片或弹层；无进度数据用 `AppSpinner`；均衡器 5 段并行调音用横向 `AppSlider` 同屏对照，不改 5 条刻度尺。 |
| `AppRuler` | 高频连续细精度刻度尺（睡眠定时、播放速度、播放音量） | 定时分钟刻度尺 / 倍速刻度尺 / 音量刻度尺 | 默认 / 拖动 / 禁用 | 刻度区高 48dp 触控热区；左右内缩 24dp（刻度原点）；主刻度 18dp 高 2dp 宽、次刻度 10dp 高 1dp 宽（主次高度差 8dp，顶端对齐）；次刻度步长：定时每 5 分钟、倍速按 0.25× 抽稀（312dp 可用宽 pitch 20.8dp ≥ 8dp）、音量按 25% 抽稀（312dp 可用宽 pitch 26dp，7 根主刻度中心距 52dp ≥ 48dp 热区不重叠）；可选 `boundaryValue` 阈值边界标记 2dp×28dp（`RulerBoundaryTickHeight`，`textSecondary`，高于普通主刻度与次刻度，音量用于 100% 软件增益边界）；游标 36dp 高、2dp 宽；已选区间高亮 28dp；主刻度标签视觉 32dp 圆形（三面板统一）、外层 48dp 触控热区；标签 `caption` 等宽数字；命中按指针 x 取最近标签中心 | 刻度 `textTertiary` 中性灰；当前值游标与当前标签 `accent`；左侧已选区间 `accentSoft` 且左缘等于刻度原点（值为起点时不绘制）；圆形标签 1dp `textTertiary` 圆环（对三级表面 ≥3:1）；边界标记 `textSecondary`；无衬底、无外框、无端帽；运行态未编辑时游标按剩余时间绘制（24:39→24.65 分钟，可不在整数吸附网格上），编辑态吸附整数草稿；当前值/单步字号由调用方传入（定时 0–120 分钟步长 1，主刻度 0/15/30/45/60/90/120，5 的倍数强震；倍速 0.25×–4.0× 吸附步长 0.05、次刻度步长 0.25，主刻度 0.5–4.0，0.5 的倍数强震；音量 0–300% 吸附步长 0.05、次刻度步长 0.25，主刻度 0/50/100/150/200/250/300，50% 的倍数强震并保留 100%/200%/300% 关键档停靠，100% 为边界标记） | 少量离散互斥选项用分段控件；只需粗略百分比用 `AppSlider`；精确数值输入用直接输入。 |
| `AppBottomSheet` | 底部弹层 | 设置面板 / 选择列表 / 详情 / 播放器面板 | 展开 / 关闭中 | 顶角 `radiusSheet` 24dp；左右 20dp、底部 24dp + 导航栏安全区；拖柄 32×4dp；最大高 90% 屏高（含拖柄）；播放器面板（播放设置、音轨与字幕、音量、睡眠定时、倍速、播放队列）统一固定头部：标题 `title` + 关闭 ×（48dp 热区、20dp `textTertiary` 图标），头部在滚动区之外，内容独立滚动（睡眠定时、倍速与音量面板头部不绘制 1dp 分隔线；音量面板标题行行尾同排当前百分比与软件增益徽标，固定头部下方滚动区在可继续滚动时底部叠 32dp `surface` 渐隐提示）；队列横屏限宽 400dp 靠右成侧栏，滚动区底部可继续滚动时叠 32dp 渐隐；队列顶部紧凑化：竖屏为单行「播放顺序 + 模式摘要」与一行循环/随机芯片，横屏改为标题行与说明行紧贴且与关闭按钮同高的 48dp 紧凑头部并收起摘要行，均移除分区块标题与说明文本堆叠；队列总时长复用顶部现有信息行：标题行行尾显示「总时长 X 小时 Y 分 / 总时长 Y 分 Z 秒」（`label` 字阶 `textSecondary`），说明行行尾在存在未知时长条目时显示「另有 N 项时长未知」（`caption` 字阶 `textTertiary`），空队列不显示，不新增行、不增加面板顶部高度；队列列表头右侧承载「恢复自动排序」与多条目时的中性「清空队列」文字入口，清空经破坏性确认弹层确认后仅保留当前播放条目 | `surface` 底；`scrim` 遮罩；拖柄 `borderControl`；无投影 | 仅确认用 `AppConfirmSheet`；必须输入表单且屏幕空间不足用 `AppAlertDialog`。 |
| `AppConfirmSheet` | 确认弹层 | 普通确认 / 破坏确认 | 确认中（防重复） | 同底部弹层；标题 `heading` 17/600；正文 `body` 15/400 `textSecondary`；按钮高 44dp，间距 8dp，纵向全宽或横向等宽 | 确认用 `primary` 或 `danger`；取消用 `ghost`/`secondary`；默认焦点在取消；可下滑关闭 | 可逆操作不用它（直接执行给撤销提示）；设置选择不用它。 |
| `AppAlertDialog` | 极简对话框 | 输入表单 / 系统约束场景 | 默认 / 提交中 | 最大宽 360dp，圆角 `radiusCard` 16dp，内边距 24dp；标题 `heading`，按钮右对齐间距 8dp | `surface` 底、`scrim` 遮罩、无投影 | 其他场景一律用 `AppBottomSheet` 或 `AppConfirmSheet`。 |
| `AppDropdownMenu` | 下拉菜单 | 操作菜单 / 单选当前项 / 带图标 | 默认 / 禁用项 | 圆角 `radiusControl` 12dp，上下 8dp，项高 48dp，左右 12dp；图标 20dp；项文字 `body` 15/400；锚定触发按钮的 ⋮ 锚点（菜单挂在触发按钮同级 Box，右对齐到锚点） | `surface` 底 + 1dp `borderHairline`；破坏项 `danger`；选中 `Check` 20dp `accent`；无投影；关闭归还触发焦点；同一菜单图标列统一（全带或全不带） | 超过 7 项且需说明的选项用底部弹层；主操作不放进菜单。 |
| `AppTooltip` | 图标说明气泡 | 长按 / 悬停 | 显示 | 圆角 `radiusSmall` 8dp，左右 10dp、上下 6dp；文字 `caption` 13/400 | `surface` 底 + 1dp `borderHairline`；无投影；长按 400ms、悬停 500ms；说明文字同时作 `contentDescription` | 有文字标签的按钮不强制；不要用于承载操作。 |
| `AppNoticeHost` | 全局唯一提示条 | 普通 / 带撤销 | 显示 / 滑动关闭 | 最小高 48dp，左右 16dp、上下 12dp；圆角 `radiusControl` 12dp；底部 16dp + 安全区；行动文字 `label`；关闭按钮热区 48dp、视觉 40dp | `surface` 底、无描边；`body` 字；操作文字 `accent`；无投影；不阻塞；队列上限 3，溢出丢最旧普通提示 | 页面内持久状态用 `AppStatusBanner`；确认用底部弹层。 |
| `AppStatusBanner` | 内联状态条 | 信息 / 警告 / 错误 | 默认 / 可关闭 | 内边距 12/16dp，圆角 `radiusControl` 12dp；图标 20dp；标题 `item` 15/500，说明 `caption` | `surfaceSunken` 底无描边；警告 `warning`、错误 `danger`，普通 `textSecondary` | 瞬时提示用 `AppNoticeHost`；不要用它重复顶栏标题。 |
| `EmptyState` | 空态与错误态 | 空 / 无结果 / 错误 / 权限 | 默认 / 带主操作 | 图标容器 56dp 圆角 `radiusCard` 16dp，内图标 32dp；图标与标题间距 16dp；标题 `heading` 17/600，说明 `caption`；主操作 `AppButton(primary)` | 容器 `surfaceSunken`，图标 `textSecondary`（错误 `danger`，警告 `warning`）；居中且可滚动 | 列表已有内容时不用整页空态；小范围无结果可用单行说明。 |
| `SelectionActionBar` | 多选底部操作条 | 单选操作 / 批量操作 | 显示 / 隐藏 | 固定底部导航上方，高 56dp + 安全区，左右 20dp；操作按钮热区 48dp、视觉 40dp；文字 `label` | `surface` 底 + 1dp `borderHairline`；数量 `textSecondary`；破坏项 `danger` | 普通浏览态不显示；不把主操作常驻在列表行内。 |
| `AppSpinner` / `DelayedLoadingIndicator` | 加载指示 | 行内 / 居中 | 加载 | 20dp 直径，2dp 线宽；延迟 180ms 后淡入 | `textSecondary` 或 `accent`；进出用 `motionShort` / `motionMicro` | 已知 0ms 完成不显示；骨架列表用骨架占位。 |
| `NavigationBar` / `NavigationRail` | 一级页签导航 | 底栏 / 侧栏 | 选中 / 未选 | 底栏高 64dp + 安全区；侧栏宽 80dp；图标 24dp；标签 `micro` 11/500；图标胶囊高 32dp，底栏宽 64dp、侧栏宽 56dp，距底 ≥16dp | `surface` 底、无顶部描边；选中 `textPrimary` + `surfaceSunken` 胶囊底，未选 `textTertiary`；按压态与选中态同宽同高同范围且统一使用同一 `surfaceSunken` 胶囊底色；页签图标统一 Lucide 描边填充策略 | 二级页不显示一级页签；层级高于 2 不用底栏。 |
| `MediaThumbnail` | 缩略图与角标 | 16:9 / 16:10 / 封面拼图 | 加载中 / 已加载 / 占位 | 内嵌圆角 `radiusSmall` 8dp；列表缩略图 96×54dp；时长角标 `micro` 11/500 白字 + `scrim` 圆角 8dp | 占位 `surfaceSunken` + 24dp `textTertiary` 类型图标；静态缩略图无描边 | 大图封面用卡片；无缩略图时用生成封面，不用纯色块。 |
| `BreadcrumbBar` | 路径导航 | 横向滚动路径 | 当前 / 父级 | 每级热区 48dp 高；文字 `label` 13/500；分隔 `ChevronRight` 16dp | 当前 `textPrimary`，父级 `textSecondary`；无底色 | 只有一级时隐藏；禁止做成横向滑动筛选条。 |

## 14. 现有共享组件 → 新规范组件 对照表
> 供 W0 实施与 W1–W4 消费。处置分四类：保留 / 改造 / 删除 / 新增。

| 现有文件 / 组件 | 处置 | 新规范组件 / 替代 | 要点 |
|---|---|---|---|
| `AppAlertDialog.kt`（含未用 `AppDialogTitle`） | 改造 + 删除 | `AppAlertDialog`；`AppConfirmSheet` | 确认场景迁到可下滑确认弹层；`AppDialogTitle` 删除；去 tonalElevation 与投影。 |
| `AppButtons.kt` + `AppTextButton.kt` | 改造 + 删除 | `AppButton` | 合并 `primary`/`secondary`/`destructive`/`ghost` 四变体；文本按钮 97 处迁 `ghost`。 |
| `AppCardContainer.kt`（含未用 `AppCardClickableContainer`） | 改造 + 删除 | `AppCard` | 静态卡无描边；死代码删除。 |
| `AppClickableSurface.kt` | 改造 | 可点表面原子 | 接 `focusRing`、按压 0.98、四档触觉。 |
| `AppDropdownMenu.kt` + `AppSortMenu.kt` + `AppPlayQueueMenu.kt` | 改造 | `AppDropdownMenu` | 去 3dp 阴影；圆角 12dp；`borderHairline`；统一 `focusReturnRequester`；触发按钮带说明。 |
| `AppFocusIconButton.kt` + `AppFocusRing.kt` + `AppFocusIndication.kt` | 改造 | `AppIconButton` / 焦点与按压指示 | 热区 48dp、视觉 40dp；说明必填；图标 24/20dp；2dp/3dp `focusRing`；删除 1.05 焦点放大。 |
| `AppHaptics.kt` | 改造 | `AppHaptics` 四档 | `tap`/`select`/`primary`/`destructive`；读系统与应用触觉开关。 |
| `AppOutlinedTextField.kt` | 改造 | `AppTextField` | 更名与填充式新 token；错误与聚焦态统一。 |
| `AppSnackbarHost.kt` + `AppUndoSnackbar.kt` + `AppUiMessage.kt` | 改造 + 删除 | `AppNoticeHost` / `AppNotice` | 合并双模型；单宿主、滑关、关闭按钮、4s/6s、撤销排队。 |
| `AppStatusMessage.kt` | 改造 | `AppStatusBanner` | 内联非阻塞；无 success 色；无描边。 |
| `AppTooltip.kt` | 改造 | `AppTooltip` 自建气泡 | 去 `PlainTooltip`；长按 400ms / 悬停 500ms；必填说明。 |
| `AppTopBar.kt` + `AppTopBarMetrics.kt` | 改造 + 保留 | `AppTopBar` | 去 M3 `TopAppBar`；高 56dp、无底线；标题 `title` 22/600。 |
| `BreadcrumbBar.kt` | 改造 | `BreadcrumbBar` | `label` 13/500；当前 `textPrimary`；每级热区 48dp。 |
| `ChoiceChip.kt` + `FilterChips.kt` | 改造 | `AppChoiceChip` | 圆角 8dp；`accentSoft` 选中；删除重复实现；触觉 `select`。 |
| `EmptyState.kt` | 改造 | `EmptyState` | 56dp `surfaceSunken` 容器 + 32dp 图标；标题 `heading`；单一合并语义节点。 |
| `AppMediaCard.kt` + `MediaListRow.kt` + `MediaBadges.kt` + `MediaStatusIndicators.kt` + `MediaThumbnail.kt` + `MediaPlaceholderCover.kt` | 改造 | `MediaCard` / `MediaListRow` / 缩略图与角标 | 新字阶行距；无静态描边；缩略图 96×54dp 圆角 8dp；观看中不借 `PlayArrow`；标签用 `Sell`；封面对比 ≥3:1。 |
| `PlayerGestures.kt` + `PlayerSeekBar.kt` | 保留 + 改造 | 同组件 + `AppSeekBar` | 手势按 §9；触觉走 `AppHaptics`；进度条与常驻条同一元素过渡（W1）。 |
| `SectionHeader.kt` | 改造 | `SectionHeader` | 分组标题 `heading` 17/600；计数 `caption`。 |
| `AppSpinner.kt` + `DelayedLoadingIndicator.kt` | 保留 + 改造 | 同组件 | 尺寸/线宽入 token；延迟 180ms。 |
| `tv/TvButton.kt` | 删除 | `AppButton` | 死代码；TV 复用 `AppButton` 并保留 3dp 焦点环。 |
| `tv/TvCard.kt` / `TvFolderCard.kt` / `TvMediaCard.kt` / `TvMediaListRow.kt` + `TvComponentPolicy.kt` / `TvTheme.kt` | 改造 + 保留 | 同组件 | 视觉统一到新 token；仅保留 TV 焦点差异；主题注入新 `AppColors`。 |
| `AppNavigationBackHandler.kt` / `AppWindowInsets.kt` / `AppWindowSize.kt` / `InputDeviceFocus.kt` / `MediaRowStackPolicy.kt` / `UiAction.kt` / `M3uPlaylistExportController.kt` / `HighlightedText.kt` / `SkeletonPlaceholder.kt` / `FolderCoverMosaic.kt` / `FolderCoverLayout.kt` | 保留 | 同组件 | 行为不变；仅替换 token 与图标语义（高亮用 `accentSoft`、骨架用 `surfaceSunken`、拼图去双描边）。 |
| 主题文件 `Color.kt` / `Type.kt` / `Motion.kt` / `Spacing.kt` / `ComponentTokens.kt` / `IconSize.kt` / `Theme.kt` / `ControlColors.kt` | 改造 | 新 token 与主题入口 | 4×3 色板工厂；8 角色；3 spring；4 图标档；`OneFrameTheme(themeId, followSystemTheme, fontScale, selection)`。 |
| `AppIcons.kt` | 改造 | 同组件 | 删 `Delete`/`MicOff`；补媒体库、歌词、A-B、重置、下载图标；修正一图多义。 |
| `AppBottomSheet` / `AppConfirmSheet` / `AppNoticeHost` / `AppStatusBanner` / `AppIconButton` / `AppButton` / `AppTextField` / `AppSearchField` / `AppSwitch` / `AppCheckbox` / `AppSlider` / `SelectionActionBar` | 新增 | 见 §13 | W0 基座先落地并接入全部页面。 |

## 15. 设计禁忌（清单）
- 禁止使用 Material 3 组件外观（M3 `TopAppBar`、`AlertDialog`、`Snackbar`、`PlainTooltip`、ripple、tonal elevation）。
- 禁止冷蓝色相、旧九套主题色板、`success` 色、彩色投影、装饰渐变、玻璃模糊。
- 禁止静态容器描边或投影；禁止描边与投影堆叠；禁止卡片套卡片。
- 禁止文字对比低于 4.5:1（大号低于 3:1）；禁止颜色成为唯一状态编码。
- 禁止使用 11/13/15/17/22/28 之外的字号；禁止 11sp 以下文字；禁止非零字距；禁止局部覆盖字重造成相邻层级同字号同字重。
- 禁止未定义圆角与散落 dp 魔法数；禁止组件内就地 `copy(alpha)` 与裸色值。
- 禁止一个图标表达两件事；禁止无说明图标按钮；禁止 emoji 充当图标。
- 禁止回弹、scale > 1.0 的弹出、双元素交叉淡入淡出、tween/M3 缓动曲线。
- 禁止 Toast、页面自建 Snackbar 宿主、不可滑动关闭的提示、被新提示顶掉的撤销提示。
- 禁止可逆操作弹确认框；禁止不可逆操作不确认；禁止假撤销。
- 禁止 `Delete` 与 `MicOff` 在新代码中出现；禁止裸 `Icon` 不传尺寸。
- 禁止跳过系统「移除动画」与触觉设置。

## 16. 速查卡（一页）
- **主题**：4 模式（跟随系统 / 浅色 / 深色 / 纯黑）× 3 强调色（琥珀默认 / 墨绿 / 莓红）；无蓝、无 success 色。
- **颜色**：`bg` → `surface` → `surfaceSunken` 三层；1dp 控件描边 `borderControl` 是发丝，与 `borderHairline` 同值（未勾选复选框例外，用 `textTertiary` 达 ≥3:1）；弹层只用 `scrim` 不投影。
- **字阶**：11 / 13 / 15 / 17 / 22 / 28；行高 ×1.35；八角色：display 28/600 · title 22/600 · heading 17/600 · item 15/500 · body 15/400 · caption 13/400 · label 13/500 · micro 11/500。
- **层级**：分组标题 17/600 白 > 条目标题 15/500 白 > 说明 13/400 灰。
- **形状**：小 8 · 控件 12 · 卡片 16 · 弹层顶角 24 · 按钮（含主操作）12dp；开关/进度条/导航选中胶囊全圆角；图标按钮热区 48dp、视觉 40dp。
- **间距**：4 栅格（s1 4 / s2 8 / s3 12 / s4 16 / s5 20 / s6 24 / s8 32 / s10 40）；页面 20；列表行 16/12；分组 24；卡片 16。
- **图标**：Lucide 24 视口 1.5 描边；尺寸 16 / 20 / 24 / 32；长按 400ms 或悬停 500ms 说明；覆盖率 100%。
- **动效与触觉**：全 spring，阻尼 1.0；micro 1200（120ms）/ short 700（180ms）/ medium 420（220ms）；进 淡入 + 8→0；出 淡出 + 0→4（micro）；按压 0.98；触觉 tap / select / primary / destructive；遵循系统设置。
- **提示**：唯一宿主在根部；普通 4s、撤销 6s；全部排队，队列上限 3，溢出丢最旧普通提示、撤销提示永不丢弃；可上滑/左右滑/点关闭；对话框优先可下滑底部弹层。
- **可逆**：可逆先执行给撤销；不可逆先确认；撤销真正恢复数据，记录持久化数据库 24 小时内可恢复；清理缓存按不可逆先确认。
- **组件底线**：按钮 44 高；输入 48 高；顶栏 56 高；导航 56 高；列表行 ≥64 高；弹层左右 20 底部 24；卡片 16 圆角 16 内边距。

## 17. 拍板记录
| 编号 | 议题 | 结论 |
|---|---|---|
| 1 | `onDanger` / `dangerSoft` / `focusRing` | 采纳暂定值：`onDanger` 浅色 `#FFFFFF`、深色与纯黑 `#1C1B19`；`dangerSoft` 为 `danger` 三模式 12% 叠 `surface`（深色 16% 在抬亮后的 surface 上对 danger 文字仅 4.39:1）；`focusRing` 取该模式 `accent`。 |
| 2 | 强调色 `accentSoft` 对比度 | `onAccentSoft` 为独立 token：琥珀浅 `#9A3412` / 深与纯黑 `#FDBA74`，墨绿浅 `#3F6212` / 深与纯黑 `#B9DB86`，莓红浅 `#9D174D` / 深与纯黑 `#F9B4CC`；`accentSoft` 为 `accent` 浅色 14% / 深色与纯黑 20% 叠 `surface`。3 强调色 × 3 模式对 `accentSoft` 与 `surface` 均 ≥ 4.5:1。 |
| 3 | `borderStrong` 对比度 | 改名 `borderControl` 并加深：浅色 `#8F8A82`、深色与纯黑 `#6E6A64`；三模式对 `bg` / `surface` / `surfaceSunken` 均 ≥ 3:1。`borderHairline` 只用于分隔线、菜单与气泡弱边界；可点击卡片用 `borderHairline` 为唯一例外（靠标题文字标识可点击）。 |
| 4 | 图标按钮热区 | 热区 48dp、视觉 40dp；覆盖图标按钮、顶栏操作、行尾图标按钮、提示条关闭按钮、多选操作条按钮；YAML `icon_button_hit: 48` + `icon_button_visual: 40`。 |
| 5 | 空态图标 | 图标尺寸改为四档 16 / 20 / 24 / 32dp；32dp 只用于空态主图标与大面积占位；空态用 32dp。 |
| 6 | 清理缓存可逆性 | 按不可逆处理，先确认；理由：缓存删除后无法真正恢复，不提供假撤销。 |
| 7 | 提示排队策略 | 普通提示也排队不丢弃；队列上限 3 条，超出丢弃最旧普通提示；带撤销提示永不丢弃。 |
| 8 | 旧主题存储映射 | 采用确定性映射表（§1.9）；跟随系统时按旧主题明暗解析后查表；W0 不改设置页与旧枚举，只在 `ui/theme` 提供映射函数；W3 换设置页。 |
| 9 | TV 焦点缩放 | 采纳：TV 与键盘只用 3dp `focusRing`，不缩放；删除旧 1.05× 放大。 |
| 11 | 控件描边深度 | 应用内控件边界改回发丝描边：`borderControl` 与 `borderHairline` 同值（浅 `#E2DFDA`、深 `#423F3B`、纯黑 `#242424`），不设非文本 3:1 阈值；第 3 条的加深方案作废。桌面挂件进度底轨仍需看得见，单独取 `textTertiary` 以 75% 叠 `surface`。 |
| 10 | 组件尺寸 | 全部采纳（按钮 44dp、输入 48dp、顶栏 56dp、芯片 36dp、卡片内边距 16dp、列表缩略图 96×54dp 等）。 |
| 12 | 播放设置去重 | 音轨与字幕、定时停止、播放队列只保留底部控制条入口，播放设置删除这三项。理由：底栏已有入口；播放界面做减法；面板保持单层。亮度改为面板内联滑杆，不属于去重。 |
| 13 | P2a 一致性批次 | 按钮（含旧主按钮）圆角统一 `radiusControl` 12dp；文件夹卡、子文件夹卡与媒体卡一律无描边并用 `surface` 底色（可点击 `AppCard` 保留 1dp 边界，播放器设置面板基线不变），全局提示条 `AppNoticeHost` 去描边，描边只留给可点击/可输入控件与锚定菜单/气泡弱边界；文字按钮与状态标签改用 `textSecondary`，首页与历史「清空」统一 Ghost 文字按钮 + 确认；顶栏图标统一 1.5dp Lucide 描边源；目录媒体网格卡 ⋮ 移回封面右上角；外观页「视频」胶囊改中性描边 + `textSecondary`、预览卡「播放」改 `surfaceSunken` 中性实底、未选中强调色色卡样张强调色彩度保持 40%；底部导航按压覆盖层改中性灰（`textPrimary` 10%）、选中指示改图标背后 `surfaceSunken` 胶囊（高 32dp、底栏宽 64dp、侧栏宽 56dp、距底 ≥16dp）、页签图标统一 outline 填充策略。 |
| 14 | P2b 一致性批次 | 未勾选复选框描边改用 `textTertiary`（对 `bg`/`surface`/`surfaceSunken` ≥3:1，作为控件发丝描边规则的单点例外，其余控件仍用 `borderControl`）；更新横幅使用 `surface` 底 + 整行 `surfaceSunken` 轨道进度条、主操作 `AppButton` Primary、每态右上角关闭入口、下载态百分比与取消同行左右分布；导航栏上方下载进度卡以 `surface` 卡 + `borderHairline` 边界 + 整行轨道与「正在下载 N%」承载，完成或取消后按设计消失并由顶部就绪横幅接管；关于页拆为版本更新卡与通知权限卡（间距 12dp），权限入口压成一行提示 + `textSecondary` 文字按钮，两卡总高不超过屏幕四分之一；导入页当前文件夹卡标题用 `item` 15/500 低于区块标题；顶部队列菜单触发图标与全局提示动作文字改中性（筛选/搜索激活态仍用强调色）；目录网格卡更多按钮统一衬 `scrim` 60% 黑圆底；列表缩略图占位类型图标左对齐让开右下角紧凑时长角标。 |
| 15 | P3a 面板结构与触控目标批次 | 播放器面板统一固定头部（共享 `PlayerSheetHeader`：标题 + 可选副标题/行尾槽 + 关闭 ×），标题不再随内容滚出屏幕；面板内容最大高 90% 屏高（含拖柄预留）；队列横屏限宽 400dp 靠右成侧栏并保留播放顺序摘要说明行，列表底部可滚动渐隐；目录溢出行菜单挂在 ⋮ 按钮同级 Box 右对齐锚点、全项统一 20dp 图标列、全局菜单项高提到 48dp；队列拖动在目标槽位沿方向绘制 2dp 插入指示线，拖起卡片沿用 `accentSoft` + `accent` 文字卡片语言且去投影；倍速预设档改 4×2 等宽 48dp 网格并去掉勾选线索，选中只换描边/底色不改宽度。 |
| 17 | P5a 列表与设置收尾批次 | 队列空态补 `AppButton(primary)`「去媒体库」入口（退场动画后关闭面板并退出播放页）；队列拖动抬升行改中性 `surfaceSunken` 抬升底，正在播放行独占 `accentSoft` + `accent` 强调（同屏一个强调焦点）；设置页顶栏新增可选 `contentMaxWidth` 按 640dp 内容列居中；关于页「隐私说明」改为 `AppCardContainer` 卡内 `heading` 标题；顶部更新横幅边界改用派生 token `updateBannerBorder`（三模式对页面底与卡底 ≥3:1）；底部下载进度卡已播段对比断言覆盖三模式 × 三强调色。 |
| 16 | P3b 建议项与更新卡观察批次 | 播放记录详情单一结论与中性清空；队列空态引导与禁用状态行；固定头部 hairline 分隔与 AppSheetShape 仅顶部圆角；底部更新进度卡采用逆向表面 token 满足卡底/轨道/填充/文字四组对比；设置概览卡内标题、分割线文字起点内缩、摘要间隔号与全状态、大屏 640dp 居中；隐藏页 16dp 栅格对齐；收藏标签行与历史一致、队列触发图标 PlaylistPlay；排序菜单对称内边距；顶栏图标 24dp 光学网格；破坏性语义色与品牌图标豁免写入视觉硬约束。 |
| 18 | 播放器 chrome 修正（2026-12-28 打回） | 撤销 v0.11.27/v0.11.34 的常驻进度条衬底与端帽、v0.11.35 的工具按钮激活底块/描边，以及圆角安全区额外内缩；落单一对齐网格：进度条、时间、传输组、工具组与标题同用三段式内容盒左右缘（竖屏 16dp、横屏 max(cutout, nav)+16dp），进度条轨道不再有任何额外绘制内缩；常驻进度条 2dp 贴屏幕底边且不加导航栏 inset、无衬底无描边无端帽，展开与常驻同用中性灰轨道 + accent 填充；移除「常驻显示标题与路径」设置项与其行为，收起控件时标题路径与控件一起淡出且不做上移缩小；工具激活态只改图标/文字颜色，倍速文字 48dp 槽位居中定宽；竖屏传输组左对齐做成可翻转常量，横屏传输组保持居中。 |
| 22 | Q2 播放队列批次（2026-12-28 反馈 G-11–G-14） | 队列顶部紧凑化分竖屏/横屏两套：竖屏把「播放顺序」标题与模式摘要合并为一行 caption 级信息行（文字模板不变）并移除独立分区标题与说明行，横屏改用标题与数量同行单行头部并收起摘要行；队列列表头右侧同时承载「恢复自动排序」与中性「清空队列」按钮，清空先经破坏性 `AppConfirmSheet` 确认后仅保留当前播放条目并清除保存的手动顺序与随机播放；队列手动顺序同步 `commit` 落盘，兄弟队列回退沿用持久化目录排序偏好并复用目录队列标识，使继续播放入口与目录入口共享手动顺序且不回落名称排序。 |
| 23 | Q3 播放器紧凑化批次（2026-12-28 反馈 G-05–G-08） | 竖屏默认字号且可用宽度足够时时间与工具行合回同一行（4dp 间距），预算下降；横屏顶部标题与路径单行同行压缩高度预算、展开态进度条轨道中心下移到 36dp；手势顶部反馈栈只消费顶部安全区使横屏倍速 HUD 水平居中；播放设置滚动区顶部留出 12dp 让位使首项「播放速度」标题完整可见。 |
| 21 | Q1 验收返工（PR #74 评审 B1/B2/N1–N4） | 播放器遮罩控件按压底色改用遮罩专用深色半透明 token `OverlayControlPressed`（78% 黑，与白色图标/文字 ≥4.5:1，不在浅色主题复用页面 `surfaceSunken`）；底栏五个工具按钮统一 48dp 槽位内 40dp 视觉按压框（12dp 圆角），按压框不贴屏幕底边；底部导航按压与选中统一同一 `surfaceSunken` 图标胶囊且同宽同高；列表按压/长按高亮改为左右各 16dp 内缩、圆角 16dp 的单层卡片底色，去掉 1dp 描边感；页面正文破坏性触发器统一 `AppButtonVariant.Neutral` 中性文字按钮，`danger` 只保留破坏性菜单项、多选底栏破坏图标、确认弹层破坏确认按钮三处；G-04 规则去掉字重维度：可点按文字 = 强调色 + 按压反馈，纯文本 = 正文/次级色 + 无按压反馈。 |
| 20 | Q1 交互反馈与可点按语义（2026-12-28 反馈 G-01–G-04） | 底部导航按压态改为只高亮图标胶囊，与选中态同形状同尺寸同范围；列表长按/按压只保留整行一层 `surfaceSunken` 高亮，指示层只画焦点环；播放器底栏五按钮去掉圆形指示覆盖与 40dp 圆角矩形的嵌套，保留单一按压层；新增 §2.5「可点按文字与纯文本」规则：可点按文字统一 `accent`（破坏性 `danger`）+ `label` 13/500 + 0.98 缩放/按压覆盖层，纯文本用正文/次级/三级色且无按压反馈，页面 AppTextButton 不得再单独覆盖颜色与字阶。 |
| 19 | 播放器 chrome 二次修正（v0.11.38 反馈） | 竖屏呼出态传输组改为整体水平居中（组中心与屏幕中心差 ≤1dp），时间仍靠左、工具组仍靠右、横屏传输组保持居中；常驻（收起态）进度条左右内缩改为 `max(内容盒内缩, 屏幕底部圆角半径 + 2dp)`，API 31+ 读平台 `WindowInsets.getRoundedCorner` 左右下角较大值，API < 31 回退固定 32dp 安全内缩；展开态进度条保持与内容盒同缘，常驻/展开内缩差随现有 spring 展开分数连续过渡；不恢复端帽、不加衬底/描边/外框。 |

| 24 | Q15 刻度尺组件与面板重做（G-38–G-40） | 新增共享 `AppRuler` 刻度尺组件：中性灰主/次刻度、accent 当前值游标与当前标签、`accentSoft` 左侧已选区间高亮，主刻度标签为 48dp 热区可点按钮（睡眠定时与倍速面板统一 32dp 圆形视觉按钮 + 1dp textTertiary 圆环），拖动按 step 吸附、震动轻/强两档（跨到调用方整档 `select`，其余 `tap`，松手 `select` 确认）、`progressBarRangeInfo`/`stateDescription`/`setProgress` 语义；无衬底无外框无端帽。睡眠定时面板改为 0–120 分钟步长 1 刻度尺，主刻度标签 0/15/30/45/60/90/120，5 的倍数强震，拖到 0 取消、大于 0 启动，开始与关闭合并为刻度尺一个控制；标题行右侧显示「关」或与呼出控件同源的实时倒计时；保留「定时到本集结束」独立开关行。倍速面板改为刻度尺，保留现有 0.25×–4.0× 范围与 0.05 精度（不砍功能），主刻度标签 0.5–4.0，0.5 的倍数强震，标题行右侧显示当前倍速，去掉胶囊堆与加减按钮。 |

## 18. 变更记录
| 版本 | 阶段 | 内容 |
|---|---|---|
| 3.41 | active | Q20 视觉验收返工：① `AppSlider` 中心 0 dB 刻度线改 2dp×28dp 且先于轨道与滑块绘制（中段被轨道/滑块覆盖、已播轨道不被切分，0 dB 滑块居中时上下各外伸 6dp），新增 `SliderCenterTickWidth/Height` token；`Q20RedesignPixelTest` 新增 0 dB 与 +5 dB 两态可见像素 >0 且对 surface ≥3:1 断言；② `AppRuler` 新增可选 `boundaryValue` 阈值边界标记（2dp×28dp `textSecondary`，新增 `RulerBoundaryTickHeight`），音量 100% 标记软件增益边界；音量增益/范围说明改为左对齐内容左缘避开 300% 刻度端；③ 软件增益徽标移入标题行与当前百分比同排居中（槽宽固定，≤100% 清空语义保留占位，font 1.5 无碰撞）；④ 均衡器开启溢出时滚动区底部新增 32dp surface 渐隐滚动提示（`VOLUME_SHEET_SCROLL_HINT_TEST_TAG`），滚到底消失；副标题文案收紧避免 1.0× 孤字换行；滑块 16dp + 2dp surface 边、AppSwitch 40dp 轨道居中于 48dp 热区、主/次刻度顶端对齐均为既有规格保持不变。新增 font 1.5、均衡器滚动到底、0 dB 滑杆与 100% 边界标记证据截图。 |
| 3.39 | active | Q18 动效可选项：新增 `Motion.long` / `longSpring<T>()`（阻尼比 1.0、stiffness 260、95% 收敛 294ms）与 `Motion.Enhanced`（进 16dp / 出 8dp）；设置播放页新增默认关闭的「增强动效」「长动效（motionLong）」两个开关（键 `enhanced_motion_enabled` / `long_motion_enabled`），`MotionOptions` + `MotionPolicy.resolve` 解析设置二级页转场规格（默认关闭与 `Motion.Enter/Exit` + short/micro 一致；增强 medium/short + 16dp/8dp；长动效 long/medium；两档叠加 long/medium + 16dp/8dp），`LocalMotionOptions` 由 MainActivity 注入；不改其他屏转场与既有断言值。 |
| 3.38 | active | Q15b 倍速刻度尺次刻度抽稀：`PlaybackSpeedPolicy.RULER_MINOR_TICK_STEP = 0.25`（仅次刻度绘制密度，`FINE_STEP = 0.05` 吸附精度、0.5× 主刻度标签、强震整档与持久化不变）；倍速刻度尺次刻度根数由 68 根降为 8 根（总刻度 16 根），312dp 可用宽下 pitch 由 4.16dp 提升到 20.8dp（≥ 8dp），线宽保持次刻度 1dp / 主刻度 2dp、高度 10dp / 18dp（高度差 8dp 不变），标签与游标位置不变；不改共享 `AppRuler` token 数值与睡眠定时面板，无衬底/描边/外框/端帽与实心激活底块。 |
| 3.37 | active | Q15 刻度尺组件与面板重做批次（G-38–G-40）：新增共享 `AppRuler`（纯规则 `AppRulerMath`）刻度尺组件，中性灰主刻度 2dp/次刻度 1dp、accent 当前值游标与当前标签、`accentSoft` 左侧已选区间高亮（左缘等于刻度原点，值为起点不绘制）、32dp 圆形主刻度标签 1dp `textTertiary` 圆环（对三级表面 ≥3:1，睡眠定时与倍速面板统一）、标签按钮点击跳值、步长吸附、重叠 48dp 热区按指针 x 取最近中心、轻/强两档震动与松手确认、slider 语义，无衬底无外框无端帽；睡眠定时面板头部不绘制 1dp 分隔线，0–120 分钟步长 1 刻度尺，圆形可点标签 0/15/30/45/60/90/120，5 的倍数强震，拖到 0 取消/大于 0 启动合并为唯一控制，标题行右侧实时倒计时与呼出控件同源（`PlayerSleepTimerBinding` 传递 `remainingText` State），运行态未编辑游标按剩余时间绘制（24:39→24.65 分钟，不在整数网格，属设计意图），「定时到本集结束」为独立 `AppSwitch` 行；倍速面板改为 0.25×–4.0× 步长 0.05 刻度尺（保留既有范围，主刻度 0.5–4.0），0.5 的倍数强震，标题行右侧当前倍速，头部不绘制分隔线，移除胶囊堆、加减按钮与旧滑杆。新增 `AppRulerTest`（12 用例）、`PlayerSleepTimerSheetTest`（8 用例）、`Q15RulerLayoutTest`（5 用例）、`Q15RedesignPixelTest`（6 用例），更新 `PlayerSpeedSheetTest`（5 用例）、`SleepTimerPolicyTest`/`PlaybackSpeedPolicyTest` 规则测试与 `Q15RedesignScreenshotTest`（20 张 q15_* 浅深证据截图）。 |
| 3.36 | active | Q14 播放队列总时长批次（G-37）：新增 `domain.QueueDurationPolicy` 汇总当前队列全部条目的已知时长并统计未知时长数量；`PlayerSheetHeader` 与 `PlayerSheetCompactHeader` 新增标题行尾 `titleTrailing` 与说明行尾 `subtitleTrailing` 插槽，`QueueSheetContent` 在竖屏顶部标题行行尾显示「总时长 X 小时 Y 分 / 总时长 Y 分 Z 秒」（`label` 字阶 `textSecondary`）、说明行行尾在存在未知时长条目时显示「另有 N 项时长未知」（`caption` 字阶 `textTertiary`），空队列两者均不显示；横屏 `PlayerSheetCompactHeader` 改为标题行与说明行紧贴并约束在 48dp 与关闭按钮同高，面板顶部高度保持 v0.11.48 实测值（竖屏 64.5dp、横屏 57dp）不增加；队列增删后经 `remember(items)` 立即刷新。新增 `QueueDurationPolicyTest`（9 用例）、`Q14QueueDurationTest`（12 用例）与 `Q14RedesignScreenshotTest`（12 张 q14_g37_* 浅深证据截图）。 |
| 3.35 | active | Q17 继续播放逻辑修复与卡片遮罩批次（G-42–G-45）：继续播放候选模型移除 `isWatchedCompleted`，`ContinueWatchingPolicy` 只按最近播放时间选主条目且主条目恒为当前/最近视频，「已播完」不参与候选选择与按钮语义；主按钮仅在当前正进度未落入片尾 3 秒阈值时为「继续播放」，片尾/零进度/满进度改为「重新播放」，次按钮恒为「下一个」，移除「播放下一个」「接下来播放」与「上次 X 已播完，接着播放同文件夹」文案；快捷方式 `latestResumable` 同样只取最近有效历史条目。`MediaWatchStatusPolicy.currentPlaybackPositionMs` 提供不读取完成标签的当前播放进度位置；「已播完」标签只保留于已导入文件夹视图（`WatchStatusBadge`），首页最近播放、搜索、收藏改用 `PlaybackProgressBadge`「播放到 时间」与 `MediaItemEntity.progressFraction` 当前进度比例，历史行与行菜单状态描述改为「看到 时间/已播放」，历史菜单的「标记为已播完」动作与筛选芯片保留。Hero 卡片遮罩铺满整卡并改为 `scrim 60% → scrimStrong 78%`，消除底部亮条与过黑。新增 `Q17ContinueCardTest`（5 用例）、`Q17RedesignScreenshotTest`（12 张 q17_* 浅深证据截图）与 `Q17RedesignPixelTest`（2 个像素门禁）。 |
| 3.34 | active | Q11 播放器打磨批次（G-30–G-33）：G-30 手势改变进度后经 `SeekUndoRecorder` 记录手势前位置并由 `PlayerSeekUndoHost` 在底栏右上方显示 `AppHudPill`「撤销」胶囊，点击经 `undoGestureSeek` 回到手势前进度，`InteractionTiming.SeekUndoVisibleMs` 4 秒无操作自动消失，展开底栏时抬到底栏上沿上方 8dp、其余高于底部安全区 8dp，不覆盖常驻细进度条与展开底栏。G-31 抽出 `PlayerTopBarVisibilityHost`：顶栏进入自上方整层高度滑入、退出按整层高度向上位移淡出，与底部控制层向下位移淡出方向对称；竖屏传输组在控件收起时保留到展开分数归零随底栏一起向下位移淡出。G-32 顶栏遮罩改 `0% scrimStrong→30% scrim→60% scrimSoft→100% 0`、底栏遮罩改 `0→22% scrimSoft→42% scrim→100% scrimDense` 近线性渐变，底部按钮与标题/路径不叠加投影/文字阴影。G-33 横屏顶部返回/标题路径/右侧按钮组同处一行 48dp：标题上限 62% 容器宽、路径占剩余宽度省略，互不重叠；`resolvePlayerCalloutHeights` 横屏顶部 48dp、合计 144dp。新增 `Q11PlayerPolishTest`（7 用例）、`Q11RedesignScreenshotTest`（30 张 q11_* 浅深证据截图）与 `Q11PlayerPolishPixelTest`（5 个像素门禁）。 |
| 3.33 | active | Q10 按压反馈统一与继续播放卡片圆角白线（G-35、G-29）：新增共享 `AppPressIndication` / `rememberAppPressIndication` 只绘制与 `AppFocusIndication` 相同的 `16% accent + 12% onAccent` 圆角按压覆盖层；`AppClickableSurface`/`AppCard`/`MediaListRow` 统一启用共享覆盖层并移除 `surfaceSunken` 底色替换与 `pressedColor`；`AppButton`/`AppButtons`/`AppIconButton`/`AppFocusIconButton`/`ChoiceChip`/`FilterToggleChip`/`AppCheckbox`/`AppRadio`/`AppSwitch`/`AppHudPill`/播放器底栏工具按钮把按压层挂在视觉盒自身形状边界内（圆形变体为圆形、按钮 44/40dp、图标 40dp、芯片 36dp、复选框/单选框 20dp、开关 40×24dp）；删除 `MediaOverlayTokens.OverlayControlPressed`（78% 黑整块按压底色）与 `PlayerCircleButton` 透明度变暗叠层；文件夹/媒体网格卡更多按钮圆形衬底传 `circular = true`；设置入口行与开关行圆角统一取 `AppShapeCard` 16dp 并与卡片边界四边贴齐 0px（行铺满零内边距卡片，入口行 `scaleOnPress = false`、开关行不缩放，内容不位移）；继续播放 Hero 的 `MediaThumbnail` 传 `clipToShape = false` 由根卡片单层 `clip(shape)` 完成圆角裁切，消除双层圆角抗锯齿透底亮边。新增 `Q10RedesignScreenshotTest`（22 张 q10_* 浅深证据截图）与 `Q10PressFeedbackPixelTest`（7 个像素实测门禁）。 |
| 3.32 | active | Q9 更新流程批次（G-23–G-28）：G-23 全局更新横幅改为独立卡片：与页面内容同水平边距 16dp、`AppRadii.card` 16dp 圆角，宿主发布卡片底边经 `AppTopBarBannerReservation` 在顶栏末端撑出占位推下页面内容不压住下方卡片；内容左右 16dp、主操作 `AppButton Primary` 全宽实底、次操作 `AppButton Secondary` 全宽描边，按钮左右缘对齐卡片内容盒 ±1dp。G-24 更新相关弹层焦点归还增加 `fallbackRequester`/`allowMoveFocusFallback`，触发控件经 `focusReturnAnchor` 观测真实焦点，失败转全局不可见 `AppFocusReturnSink` 回收锚点，软件更新页恢复焦点失败不再 moveFocus 到页面首个按钮。G-25 设置卡操作区改 `Column` 纵向排布，等待 Wi-Fi 与离线态按钮不再压住文字。G-26 设置 → 软件更新页内隐藏全局更新横幅，离页恢复。G-27 横幅滑动位移修饰符提前到 border 之前，边框与内容同步位移淡出无残影。G-28 检查更新失败（网络不可达/超时/连接失败/解析失败）显示「无法检查更新」与全宽「重试」入口，不显示已是最新版本；设置卡失败态 advisory copy 中性化。 |
| 3.31 | active | Q8 反馈批次（G-20–G-22）：G-20 去掉底部下载进度卡片与百分比文案，改为导航条上边界 2dp 进度细线（`UpdateBottomProgressBarContent` 以 Canvas 全宽绘制，强调色填充 + `MediaOverlayTokens.ProgressTrack` 中性灰半透明轨道，无衬底/无描边/无端帽/无点击交互，与播放页常驻进度条同款；`RootTabBar` 顶部叠加且不进入页签按压/选中胶囊区域；下载完成或失败经 `AnimatedVisibility` 淡出消失；删除旧 `updateBottomCard*` token、`AppInverseLinearProgress`、`UpdateProgressHitHeight` 与旧卡片文案资源）。G-21 更新横幅在可见且当前横幅键无用户操作时经 `InteractionTiming.UpdateBannerAutoDismissMs`（5000ms）自动淡出收起并写入 `dismissedKey` 使同一次更新不重复弹出；Initial 阶段 `pointerInput` 监听 Press（点击/滑动/按钮）取消本次自动收起计时且不消费事件；就绪横幅同样自动收起，设置页仍保留立即更新入口。G-22 手势信息气泡（临时倍速 / 逐秒位移 / 双击累加）改为 `appDesignPalette.accent` 实心胶囊 + `onAccent` 前景（对比度 3 模式 × 3 强调色 ≥4.5:1，圆角 `AppRadii.pill`）；G-09 进度位置对齐与 G-10 系统栏规则保持不变。 |
| 3.30 | active | Q6 看图验收阻断项修复：转场进行中经 `shouldHideSharedContainerOverlays` 隐藏参与共享缩略图（`AppMediaCard`/`MediaListRow`/`FolderMediaGridTile`）的角标/进度条/文案叠加层，`HomeHeroCard` 同规则透明化渐变与文案层，避免 `ResizeMode.scaleToBounds(Crop)` 裁切出 Finished 残字；`PlayerScreenLayout` 依据 `LocalMediaSharedTransitionLeaving`（路由 `targetState == PostExit`）与 `shouldHidePlayerChromeDuringSharedTransition` 在离场转场期间隐藏全部控件层；`MediaWatchStatusPolicy.unfinishedProgressFraction` 仅观看中返回进度比例，目录网格/列表缩略图不再为已看完条目绘制进度条；`PlayerTransitionFlowTest` 增根内容铺满窗口几何与落定后播放器 chrome 语义清零断言、两个新仪器测试 20 处超时对齐 `15_000L`；`PlayerTransitionEvidenceTest` 扩展采集 206 帧并回首页重进目录采集无焦点伪影静止落定帧；24 张浅深证据图重出。 |
| 3.29 | active | Q6 转场批次（G-19）：新增 `ui.navigation.MediaSharedTransition`，`AppNavHost` 外层经 `MediaSharedTransitionRoot` 提供 `SharedTransitionLayout`，首页、目录与播放页路由经 `MediaSharedRouteHost` 注入路由共享转场作用域；目录网格卡/列表行（`AppMediaCard`/`MediaListRow` 新增可选 `mediaSharedTransitionId`）与首页继续观看 Hero 的缩略图容器经 `rememberMediaSharedContainerModifier` 挂载 `sharedBounds`（`Motion.mediumSpring<Rect>` 边界、`Motion.Enter/Exit` 内容淡入淡出、`Crop` 缩放到边界、卡片圆角 OverlayClip），与 `PlayerRoute` 根 `AnimatedContent` 以同一媒体 key 在播放页 ↔ 媒体库之间展开/收缩；`PageTransitions.isPlayerRoutePair` 使起止路由任一为播放页时路由层只淡入淡出、不做纵向位移；共享转场进行中 `PlayerScreenLayout` 不挂载视频表面层避免 SurfaceView 脱离容器变换。横屏退出连贯：`PlayerExitRotationPolicy`/`PlayerDeviceOrientation` 判定横屏窗口且还原方向最终为竖屏时，`PlayerScreen` 先经 `PlayerOrientationEffects(exitRestoring=true)` 写入还原方向并等待旋转过渡落定（即时模式等窗口变竖屏再过一帧）后再停播并出栈，超时兜底 1500ms。 |
| 3.28 | active | Q5 首页卡片与入口位置批次（G-15–G-16）：G-15 继续播放 Hero 整卡成为 Role.Button 可点击表面（根 Box clip(AppRadii.card) + clickable + rememberAppFocusIndication(cornerRadius = AppRadii.card, drawPressOverlay = true)，整卡按压覆盖层覆盖整卡并触发 TAP 触觉播放主媒体，内部主播放/下一项/打开目录按钮独立消费点击）；标签与进度文案退为 overlayText / overlayTextSoft 次级文字色、标题保持白色；次级「下一个」去掉 1dp 描边装饰改为无底无框 overlayText 文字，主次按钮按压统一使用遮罩专用 OverlayControlPressed，主按钮保留主题 accent 实底 + onAccent 文字与 AppRadii.control 12dp 圆角，按钮与进度条间距收紧到 inlineGap 8dp。G-16 最近播放分组标题经 SectionHeader baselineAlignedTrailing 与行尾「查看全部」（AppButton Ghost compact 12dp 横向内边距、accent 可点按文字）、「清空」（AppButton Neutral compact、textSecondary 中性文字按钮）通过 Modifier.alignByBaseline() 共用文字基线；AppButton 新增 compact 选项（取消 88dp 最小宽、12dp 横向内边距）并由 AppButtonLabelLayout + TouchTargetLayout 转发文案 FirstBaseline/LastBaseline；两入口紧邻右对齐到内容盒右缘，文字可见间距 24dp（各自 12dp 内边距），大字号 ≥1.3× 仍移至标题下方独立右对齐行。 |
| 3.27 | active | Q4 手势气泡与系统栏批次（G-09–G-10）：G-09 手势倍速与位移累计改为进度条气泡：`PlayerGestureProgressBubble`（倍速一位小数/位移累计带符号秒数）由 `PlayerUnifiedSeekBar` 内的 `PlayerSeekBarGestureBubble` 定位到当前进度位置（气泡中心对齐进度并夹取在轨道内，底边位于轨道顶上方 8dp，RTL 镜像物理分数，不新增衬底/描边/外框/端帽）；常驻进度条开启时无论是否呼出控件都显示在进度条上，常驻关闭且控件收起时经 `resolvePlayerBottomChromePresentation` 在操作期间临时显示同款 2dp 收起细条承载气泡；横向滑动进度由进度条自身拖动时间气泡承担，不再弹居中 HUD；顶部手势反馈栈移除倍速胶囊槽，锁定圆环槽居中；拖动进度条气泡在收起态按轨道顶向上放置不出屏。G-10 系统栏只随单击呼出的控制层显示：`PlayerChromeState.shouldHideSystemBars` 改为 `(!controlsVisible \|\| gestureInProgress)`，不再因 `longPressHolding` 呼出；`isGestureInProgress` 覆盖指针按下、单击待定窗口与调速/逐秒位移/双击累加/拖动/竖向调节相位，由布局写入 `PlayerScreenState.gestureInProgress`。 | 
| 3.26 | active | Q3 播放器紧凑化批次（G-05–G-08）：G-05 新增 `shouldInlineTimeAndTools(fontScale, availableWidthDp)`，字号在 (0, 1.3) 且可用宽度 ≥ 256 + 4 + 96 × fontScale 时时间与工具合回同一行（行内间距 4dp，预算有效拆行同步扣除）；G-06 新增 `AppPlayerLayout.landscapeCompactTitleHeight` 24dp 与 `landscapeSeekBarCenterY` 36dp，横屏 `TopBarOverlay` 标题与路径单行同行，`PlayerSeekBar`/`SeekBarExpansionState` 支持 `expandedTrackCenterY` 使横屏展开态轨道下移；G-07 `PlayerGestureFeedbackLayer` 仅消费 `appTopSafeInsets().only(WindowInsetsSides.Top)`，避免横屏不对称左右开孔/导航栏把倍速 HUD 推离水平中心；G-08 `PlayerSettingsSheetContent` 滚动 Column 在 `verticalScroll` 后增加 `padding(top = AppSize.ScrollHintTopFadeHeight)`，让位顶部 12dp 渐隐使首项「播放速度」标题完整可见。 |
| 3.25 | active | Q2 播放队列批次（G-11–G-14）：队列顶部紧凑化（竖屏单行「播放顺序」标题 + 本地化模式摘要 + 一行芯片；横屏标题与数量同行单行头并收起摘要行；移除堆叠分区标题与独立说明行）；队列列表头新增中性「清空队列」文字入口（多条目时显示），经破坏性确认弹层确认后只保留当前播放条目、关闭随机并清除保存的手动顺序与撤销记录；队列手动顺序存储改同步 `commit` 落盘并与兄弟队列标识双写，恢复兄弟队列时按持久化目录排序偏好（含自然排序数字与方向）排序并复用目录队列标识，继续播放入口与目录入口共享同一手动顺序；`PlayerViewModel` 新增 `clearQueue` 并注入目录排序偏好 provider。 |
| 3.24 | active | Q1 验收返工（PR #74 评审 B1/B2/N1–N4）：新增 `MediaOverlayTokens.OverlayControlPressed`（78% 黑遮罩专用）并用于视频遮罩底栏五按钮按压底色，浅/深主题白色图标与文字对比度 ≥4.5:1，不再出现浅色主题近白按压块；底栏五按钮统一 48dp 槽位 + 40dp 视觉按压框（12dp 圆角），按压框距屏幕底边保留槽位内边距；底部导航按压与选中统一同一 `surfaceSunken` 胶囊（同宽同高同圆角同底色同范围）；列表按压/长按高亮改 drawBehind 内容同宽（左右 16dp 内缩、上下 4dp 内缩、圆角 16dp 卡片语言）单层底色，无 1dp 描边；新增 `AppButtonVariant.Neutral`（textSecondary 中性文字按钮）并用于页面正文破坏性触发器（首页/历史/播放记录清空、网络最近清空、恢复默认设置、清理失效媒体），`danger` 仅保留破坏性菜单项、多选底栏破坏图标、确认弹层破坏确认按钮；G-04 规则去掉字重维度（可点按文字 = accent + 按压反馈，纯文本 = 正文/次级色且无按压反馈），同步门禁断言。 |
| 3.23 | active | Q1 交互反馈与可点按语义批次（G-01–G-04）：底部导航按压覆盖层改挂图标胶囊，与选中态 `surfaceSunken` 胶囊同形状、同尺寸、同范围；列表行按压/长按只保留整行单层 `surfaceSunken` 高亮（MediaListRow 指示层只画焦点环），AppCard/AppClickableSurface/AppIconButton/AppFocusIconButton 自绘按压底色时关闭指示层按压覆盖层，任一屏只出现一层按压反馈；播放器底栏图标工具按钮去掉圆形覆盖层与 40dp 圆角矩形的嵌套；新增 §2.5「可点按文字与纯文本」规则：可点按文字统一 `accent`（破坏性 `danger`、禁用 `textTertiary`）+ `label` 13/500 + 0.98 缩放 + 按压覆盖层 + TAP 触觉，纯文本用正文色无按压反馈；AppButton Ghost 改 accent、页面内清空类破坏性文字改 Destructive danger、AppTextButton 调用点移除文字色与字阶覆盖、面包屑父级与音频目录入口改用 AppTextButton、提示动作改 AppTextButton。 |
| 3.22 | active | 播放器 chrome R8/R9 修正（v0.11.38 真机反馈）：R8 竖屏呼出态传输组整体水平居中（`PlayerChromeEdge.Center`，组中心 = 屏幕中心 ±1dp），时间恒靠左、工具组恒靠右、横屏不变；R9 常驻收起态进度条左右内缩 = `max(内容盒内缩, 屏幕底部圆角半径 + 2dp)`，圆角半径 API 31+ 经 `WindowInsets.getRoundedCorner(POSITION_BOTTOM_LEFT/RIGHT)` 取较大值，API < 31 回退 32dp 安全内缩，展开态进度条仍与内容盒同缘且内缩差随 spring 展开分数连续过渡；不恢复端帽、不加衬底/描边/外框。 |
| 3.21 | active | 播放器 chrome 修正（用户 2026-12-28 真机打回）：常驻进度条改贴屏幕底边 2dp 细条，无衬底/描边/端帽；展开与常驻同色（`ProgressTrack` 中性灰 #808080 60% + `ProgressBufferedTrack` 85% + 主题 `accent` 填充），删除 `ProgressCollapsedTrack`/`ProgressCollapsedBuffered`/`ProgressCollapsedBacking`/`ScrubTrack`/`ScrubBufferedTrack`/`ScrubFill`；进度条轨道与内容盒左右缘完全重合，删除圆角安全区额外内缩；移除常驻显示标题与路径设置项与常驻标题层，顶栏标题固定 heading 17/caption 13 仅随控件淡出；工具按钮激活态去掉实心底块与描边，仅图标或文字用 accent；倍速文字固定 48dp 槽位居中；竖屏传输组按可翻转常量左对齐内容盒，横屏保持居中。 |
| 3.20 | active | P5b 播放器 chrome 收尾批次：呼出与常驻进度条共用同一绘制内缩（O1 基础内缩 16dp 与屏幕圆角半径 + 4dp 取较大值，兜底 16dp），常驻端点圆点改取轨道色并先于缓冲/已播段绘制作为中性端帽；激活态（倍速、定时、锁定）补 `accentSoft` 底色块 + 1dp `accent` 描边非颜色信号；横屏呼出底栏遮罩 `BottomBarScrimStops` 改为 0→45% 高度 `scrim` 60%→贴底 `scrimDense` 88%，纯白帧底栏工具图标 ≥3:1；常驻细条对比度口径改写为「对 1dp 衬底 ≥3:1、对画面由衬底勾边保证可见」并补中灰帧 #5E5953 断言（衬底 2.70、未播 1.32、缓冲 4.76）与证据；竖屏路径显式单行省略号截断；补展开态浅深对照证据。 |
| 3.19 | active | P5a 列表与设置收尾批次：队列空态补「去媒体库」主操作按钮；队列拖起卡片改中性 `surfaceSunken` 抬升底、正在播放行唯一保留 `accentSoft` + `accent` 强调；`AppTopBar` 新增可选 `contentMaxWidth`，设置页顶栏在宽屏随 640dp 内容列居中；关于页「隐私说明」收入 `AppCardContainer` 卡片作为卡内 `heading` 标题；顶部更新横幅边界改用 `updateBannerBorder`（`borderHairline` 叠 `textPrimary` 4 成，三模式对页面底与卡底 ≥3:1）；底部下载进度卡对比断言与更新横幅边界断言覆盖三模式 × 三强调色。 |
| 3.18 | active | 常驻 2dp 细进度条新增 1dp 不透明深色衬底 ProgressCollapsedBacking（槽位 6dp 容纳 2dp 细条、两端圆点与描边），未播轨道/缓冲段/已播段对 1dp 衬底 ≥3:1、对画面由衬底勾边保证可见，且保持已播 > 缓冲 > 未播，暗画面既有对比度不回退；补纯白/高亮/暗帧横竖屏证据截图与对比度单测。 |
| 3.17 | active | P3b 建议项与更新卡观察批次：播放记录详情仅保留累计覆盖率单一结论、会话播完徽标按时间行基线对齐、清空改为中性文字按钮 + 二次确认；队列空态隐藏播放顺序区并以 EmptyState 展示引导，当前项行尾保留 55% 透明度 disabledIcon 禁用 ×（与启用态 textSecondary 可辨）、时长列统一中性色，拖动插入线在偏移为零时不绘制并跟随抬升宽度；固定头部面板下方加内缩 hairline 分隔线并叠 12dp surface 顶部渐隐；底部弹层统一 AppSheetShape 仅顶部 24dp 圆角；更新横幅补 borderHairline 边界，底部下载进度卡改用逆向高对比三级表面 token（卡底对页面底、轨道对卡底、已播对轨道均 ≥3:1，内容对卡底 ≥4.5:1）；设置概览组标题迁入卡内与次级设置页统一容器语言、分割线按文字起点内缩、概览摘要统一间隔号并写全「已开启/已关闭」状态、大屏单列限宽 640dp 居中；隐藏页顶栏/搜索/列表行右边缘统一对齐 16dp；收藏页标签筛选独占首行与历史页一致、顶栏队列图标改 PlaylistPlay 区分排序图标；排序菜单左右文字内边距对称，自然排序夹具标题去扩展名；顶栏图标按 24dp 光学网格校正（返回/前进 18 单位、更多三点为 4dp 实心圆点）；音轨字幕选中行文字保持前景色仅对勾取强调色；03-visual-rules 写明破坏性语义色与品牌图标豁免。 |
| 3.16 | active | P3a 面板结构与触控目标批次：播放设置/音轨字幕/音量/定时/倍速/队列面板统一固定标题 + 关闭 × 头部（共享 `PlayerSheetHeader`，滚动区外固定），媒体信息区随播放设置固定头部拥有标题与关闭，面板内容限高 90% 屏高（含拖柄）；队列横屏限宽 400dp 靠右成侧栏、保留摘要说明行并加底部渐隐，取消横屏标题与芯片同行合并；目录溢出菜单右对齐 ⋮ 锚点、补齐全部菜单项图标并统一 48dp 菜单项高；队列拖动绘制 2dp 插入指示线且拖起态与正在播放共用 `accentSoft` 卡片语言、移除拖起投影；倍速预设档改 4×2 等宽 48dp 网格（选中只换描边不改宽度）。 |
| 3.15 | active | P2b 一致性批次：复选框未选描边改 `textTertiary` 达 ≥3:1；更新横幅改 `surface` 底 + 整行进度轨道 + 主操作实底 + 每态关闭入口 + 等待态两动作并排 + 下载态百分比与取消同行；底部下载进度卡抬到导航栏上方并以 `surface` 卡底 + `borderHairline` 边界承载可见整行轨道与「正在下载 N%」文案（完成或取消后消失，由顶部就绪横幅接管）；收藏行删去与分组标题重复的位置副标题；导入卡标题用 `item` 15/500 且复选框与标题行顶部对齐；孤字孤词四处文案与断行保护修正；关于页拆为版本更新卡与通知权限卡（间距 12dp）并压缩到屏高四分之一内；提示动作文字改 `textPrimary` 中性、网格卡更多按钮衬 60% 黑 `scrim` 圆底、列表时长角标紧凑贴右下角且占位类型图标左对齐零重叠、顶栏队列菜单图标改中性。 |
| 3.14 | active | P2a 一致性批次：按钮（含主操作）圆角统一 12dp；文件夹卡、子文件夹卡、媒体卡与全局提示条去描边统一 `surface` 底色，可点击 `AppCard` 保留原 1dp 边界；文字按钮与状态标签改 `textSecondary`，两处「清空」统一中性文字按钮 + 确认；顶栏图标统一 1.5dp Lucide 描边源；目录网格卡 ⋮ 移回封面右上角；外观页「视频」胶囊中性化、预览卡「播放」改中性实底、未选中色卡去饱和；底部导航按压中性灰、选中指示改图标背后 `surfaceSunken` 胶囊（距底 ≥16dp）、页签图标统一 outline 填充策略。 |
| 3.13 | active | P1 验收打回二次整改：常驻细进度条未播轨道提亮至 `ProgressCollapsedTrack` 白 38%、新增缓冲段 `ProgressCollapsedBuffered` 白 72%，在纯黑与 #0F0E0D 暗画面上均 ≥3:1 且已播 > 缓冲 > 未播；音轨字幕弹层可继续滚动时底部叠 32dp surface 渐隐提示。 |
| 3.12 | active | P1 审计整改：卡片封面进度条轨道改 `CardProgressTrack` 并叠 1dp `scrimStrong` 深色衬底、已播段改主题 `accent`，时长角标底部让出进度条总高避免重叠；播放器顶部呼出遮罩改 `scrimStrong` 起点 144dp 渐变（亮画面图标 ≥3:1）；常驻细条轨道改 `ProgressCollapsedTrack` 12% 白；音轨字幕弹层改限高卡片、滚动内容区与固定「完成」按钮。 |
| 3.11 | active | 占位封面改为中性灰阶：按浅/深/纯黑三模式取 4 档无彩度灰阶（底色加更暗一档斜切第二色），图标用 `textTertiary` 弱化，与强调色无关；强调色只保留在主按钮填充、进度条、选中指示、激活图标四处。 |
| 3.10 | active | W9 视觉走查与重做并入：更新卡片、按钮体系（主按钮 `radiusControl` 12dp，破坏与幽灵按钮改为无实底文字按钮）、图标线宽 1.5dp。 |
| 3.9 | active | 播放设置去重的取舍理由成文：§10「设置不重复」补理由，§17 第 12 条记录拍板。 |
| 3.8 | active | 单击判定改为全区域统一延迟 250ms：窗口内第二次点击判双击并取消单击动作，窗口内第二次按下并保持转入序列手势或长按，超时单击生效后该次点击永久失去双击资格（不取消 600ms 逐秒位移序列窗口）；按下瞬间给一次极轻触觉反馈。 |
| 3.7 | active | 九套主题收敛为 4 模式 × 3 强调色并接入生产：外观页改为预览卡 + 四档模式 + 三张强调色卡，模式与强调色独立落库；生成封面改随强调色变化的同色系四档；新增派生 token `controlTrack`；琥珀浅色 accent 改 `#B05008`、`onAccentSoft` 改 `#7C2D12`；`AppButton` 破坏按钮改为无实底文字按钮，区块标题里的破坏操作不再铺红色实底；旧九套调色板与旧主题映射表删除，迁移收口到 `domain.AppAppearancePolicy`。 |
| 3.6 | active | 播放页标题副行改为含已导入文件夹名的完整路径（根目录文件显示 `A/c.mp4`，文件夹名缺失回退仅相对路径，外部媒体保持 URI 所在目录）；补充「常驻标题与进度条」默认开启及显示条件规约。 |
| 3.5 | active | 重校三档色板与强调色：DARK 表面抬到石墨灰、BLACK 保持纯黑底；三强调色同模式明度对齐并各自独立 `onAccentSoft`；`accentSoft` 透明度浅 14% / 深与纯黑 20%，`dangerSoft` 三模式 12%；一级文字 ≥ 7:1、模式区分度、强调色色相差写入对比度约束并实测。 |
| 3.4 | active | 播放手势采用区域 + 序列手势体系（左 / 中 / 右三区、双击累加、单击后长按逐秒位移、长按临时倍速、横向调速、下划锁定圆环与上划取消）；触觉改为逐秒位移每秒一次 `tap`、临时倍速每跨一档一次 `tap`、锁定用 `select`；补充手势开关组、引导与提示、旋转过渡及播放页界面规约（唯一进度条、标题区、解锁入口、播放设置单层内联且与软件设置不重复）。 |
| 3.3 | active | 按钮与芯片明确双尺寸：触控热区不小于 48dp，视觉维持 `AppButton` 44dp（`ghost` 40dp）、`AppChoiceChip` 36dp；组件外层经 `TouchTargetLayout` 保证可交互语义节点布局尺寸不小于 48dp。 |
| 3.2 | active | 主控拍板：应用内控件描边改回发丝，`borderControl` 与 `borderHairline` 同值；挂件进度底轨单独取 `textTertiary` 75% 叠 `surface`；`data/undo` 内部诊断文案的多语言门禁豁免保留。 |
| 3.1 | active | 主控拍板修订：落定 `onDanger`/`dangerSoft`/`focusRing`；琥珀 `onAccentSoft` 改独立 token；`borderStrong` 更名 `borderControl` 并达 ≥3:1；图标按钮热区 48/视觉 40；图标四档新增 32dp 空态；清理缓存按不可逆；提示全排队上限 3；新增旧主题映射表 §1.9；TV 取消焦点缩放；组件尺寸定稿；章节编号修正、变更记录移到文末；§1.8/§2.4 补兼容过渡；触觉连续移动硬规则；撤销 24 小时数据库持久化边界；§17 改为拍板记录。 |
| 3.0 | active | 2026-12 整体重做：四档模式 × 三强调色、三层色彩 token、六档字阶与八个语义角色、五档形状、4dp 间距与布局基线、描边与投影规则、Lucide 四档尺寸与 69 图标语义表、三档 spring 动效、四档触觉、播放手势语法、全局唯一提示通道、可逆性与撤销、组件清单与迁移对照、设计禁忌、速查卡。 |

