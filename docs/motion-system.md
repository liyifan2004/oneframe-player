---
meta:
  mode: G-18 动效规范与代表屏样板（Q7）
  status: 提案待拍板（本批只交规范与样板文档，不改代码、不改基线）
  created: 2026-12-29
  scope: 时长档、缓动曲线、进场退场配对；3 个代表屏样板：目录页、设置页、播放页
---

# G-18 动效规范与代表屏样板

> 需求来源：`docs/backlog/redesign-2026-12/13-feedback-2026-12-28.md` §1 G-18、§3 Q7。
> 用户反馈：「整体动画不够精致丝滑，偏向敏捷迅速或直接切换，需要优化」。
> 本文件是**提案稿**：先定规范，再在 2–3 个代表屏写样板配方；**本批不写代码**。主控拍板后，实现批按本文落地样板并同步并入 `docs/design-system.md` §7（届时升版本号、补变更记录，本批不动该文件）。

## 0. 结论摘要与现状诊断

### 0.1 现状核查（2026-12-29，基于 `ui/theme/Motion.kt` 与 UI 源码）

| 事实 | 现状 |
|---|---|
| 动效唯一入口 | `Motion.kt` 三档临界阻尼 spring：`micro` stiffness 1200、`short` 700、`medium` 420；另有旋转专用 `rotation`（stiffness 250、1px 阈值） |
| 进出预设 | `Motion.Enter`：淡入 + Y 8dp→0，用 `short`；`Motion.Exit`：淡出 + Y 0→4dp，用 `micro` |
| 页面与控件 | 子页面转场（含设置二级页）`Motion.Enter/Exit`（`short`/`micro`，淡入 + Y 8dp→0 / 淡出 + Y 0→4dp）；`PlayerScreenControlLayers` 中央/底部控制层仅淡入 `short` / 淡出 `micro`；`PlayerOverlays` 顶栏叠加层按 `Motion.Enter.spec` 淡入 + 8dp→0、`Motion.Exit.spec` 淡出 + 0→4dp，HUD 仅淡入淡出；底部弹层按 `design-system.md` §7.2 记 `medium` 进出（8dp/4dp）；按压 0.98 用 `micro`；主题换色 `short` |
| 列表 | `FolderContent` 的条目只做 `fadeIn(short)/fadeOut(micro)`，落位用 Lazy 默认 spring；首屏没有统一的入场节奏 |
| 图标 | 图标本体无状态动效；状态切换多为直接换 tint/换图标 |
| 已知禁止项 | 禁止回弹、禁止放大 >1.0、禁止 `tween` / Material easing / 自写缓动、禁止两个元素交叉淡入淡出、禁止无限循环装饰、遵循系统减动 |

**判断**：当前不是「没有动效」，而是三处缺口叠加造成「敏捷迅速 / 直接切换」的观感：

1. **缺少大表面时长档**：整页推入/大面板与约 137–231ms（旧文档约 120–220ms）的小组件共用同一套快节奏，页面切换显得急。
2. **进出配对没有按表面大小分层**：小提示、面板、整页目前多数走同一组 `Enter/Exit`（8dp/4dp + short/micro），大表面没有「进慢退快」的层次。
3. **按屏落地的样板缺失**：目录首屏、筛选/多选面板、设置二级页、播放器控件层的节奏不统一；内容首次出现多为直接显示或仅淡入。

### 0.2 本规范的改动边界

- **保留既有三档数值与 `Enter/Exit` 预设**，不修改现有测试锁定的 `micro/short/medium` 与 8dp/4dp 预设；
- **新增 `long` 档（提案）**：只用于整页/大表面进入，需在实现批新增 `Motion.long` 与 `longSpring<T>()`；既有断言只新增、不放宽；
- **保持全部禁止项**：无回弹、无过冲、无缩放 >1.0、无 `tween`、无交叉淡入淡出、无循环装饰；
- **显式披露覆盖既有规范**：本文 R3/R4 对 `docs/design-system.md` §7.2 第 459、461 行的位移/档位调整（以及折中保留底部弹层的处理）集中列在 §2.4；合并时同步改写 §7.1/§7.2 与相关门禁，本批不改 `design-system.md` 或任何测试；
- **时长口径**：全文 `micro/short/medium/long` 后的毫秒数均为 95% 收敛口径（137 / 179 / 231 / 294ms）；`design-system.md` §7.1 的「约 120/180/220ms」仅为历史近似说明，不作为验收判据；
- **样板先写在本文件**：3 个代表屏（目录页、设置页、播放页）给出逐项配方、时间线、验收判据与预计涉及文件；本批不写代码。

## 1. 动效原则（承接设计原则 P7 / P8 / P9）

| 原则 | 落地要求 |
|---|---|
| M1 克制顺滑 | 只为「状态变化 / 显隐 / 导航 / 同元素展开」做动效；不为主屏静止内容、滚动中列表、键盘/焦点移动加装饰动画；一屏一次只让一个视觉焦点运动。 |
| M2 同一元素连续 | 同一事物的状态变化由同一元素连续过渡（标题、进度条、展开区、选中态）；禁止用两个元素交叉淡入淡出伪造切换。 |
| M3 进慢退快 | 同类表面退场时长 ≤ 进场时长，退场位移 ≤ 进场位移；返回/关闭要果断。 |
| M4 无回弹无过冲 | 全部临界阻尼（dampingRatio = 1.0）；禁止 bounce / overshoot / 放大超过 1.0 的弹出；允许的缩放只有 ≤1.0 的按压回缩。 |
| M5 可打断 | 动画由目标状态驱动；中途反向或重复触发时从当前值继续或直接转向目标，不闪回起点、不排队等待、不阻塞点击。 |
| M6 无障碍优先 | 系统动画时长缩放为 0 时直接到达目标状态，不做位移、缩放、淡入淡出；不因动画延迟可点控件的可点性；不改变语义树与触觉触发。 |
| M7 性能预算 | 只做 alpha / translate / scale(≤1) / color / 同一元素尺寸变化；避免每帧读状态、避免整屏布局抖动；单屏同时运动元素不超过 8 个（错峰入场按批次）。 |
| M8 样式边界 | 所有时长、缓动、位移、延迟必须引用 `Motion.kt` 具名 token；界面不得出现魔法数字、`tween`、Material easing 或自写曲线。 |

## 2. 时长档与缓动曲线

### 2.1 时长档

**统一口径**：本规范用「临界阻尼 spring 收敛到目标值的 95% 所需时间」作为标称时长（现有文档的「约 120/180/220ms」为近似值，均不改值）。临界阻尼阶跃响应为 `s(t) = 1 - (1 + ωt)e^(-ωt)`，其中 `ω = sqrt(stiffness)`。

| Token | Compose 参数 | 90% 收敛 | 95% 收敛（标称） | 99% 收敛 | 用途 |
|---|---|---|---|---|---|
| `motionMicro` | `spring(dampingRatio = 1f, stiffness = 1200f)` | 112ms | **137ms（文档约 120ms）** | 192ms | 按压、开关、勾选、选中态、颜色/图标状态、退场、快速状态切换 |
| `motionShort` | `spring(dampingRatio = 1f, stiffness = 700f)` | 147ms | **179ms（文档约 180ms）** | 251ms | 小浮层进出、提示条、列表/卡片入场、手势气泡、轻量面板 |
| `motionMedium` | `spring(dampingRatio = 1f, stiffness = 420f)` | 190ms | **231ms（文档约 220ms）** | 324ms | 底部弹层（维持 §7.2 8dp/4dp）、展开/收起（同一元素）、播放器控件层显隐、筛选/多选面板、中尺寸面板 |
| `motionLong`（**新增提案**） | `spring(dampingRatio = 1f, stiffness = 260f)` | 241ms | **294ms（标称约 300ms）** | 412ms | 整页推入/返回、大表面进入、设置二级页、播放器级大层切换（克制使用） |
| `motionRotation`（保留） | `spring(dampingRatio = 1f, stiffness = 250f, visibilityThreshold = IntSize(1, 1))` | — | 约 420–600ms（实测常规 456ms） | — | 仅物理旋转过渡（横竖屏回转），不用于常规界面 |

> `motionLong` 的落地条件：实现批新增 `Motion.long` 与 `Motion.longSpring<T>()` 并在 `MotionSpringFactoryTest` / `DesignPaletteTest` 追加断言；既有三档与 `Enter/Exit` 断言保持不变。

### 2.2 缓动曲线（唯一曲线：临界阻尼弹簧响应）

本规范**不使用** tween 或 Material 3 easing；所有档位共用同一条**临界阻尼弹簧响应曲线**（仅时间刻度不同）：

- 曲线从 0 平滑起步（初速度 0），中段最快，末段指数减速收尾，**全程无过冲、无回弹**；
- 归一化采样（横轴为 `t / T95`，纵轴为完成度）：

| 时间进度 | 0% | 10% | 20% | 30% | 40% | 50% | 60% | 70% | 80% | 90% | 100% |
|---|---|---|---|---|---|---|---|---|---|---|---|
| 位移/透明度完成度 | 0% | 8.3% | 24.5% | 41.6% | 56.6% | 68.5% | 77.7% | 84.4% | 89.2% | 92.6% | 95.0% |

- 设计走查、录屏逐帧核对、非 Compose 参考实现统一用上表采样；**Compose 代码只允许调 `Motion` token**。
- 视觉感受：前 1/3 时间完成约 5 成位移，后 1/3 时间从约 8 成收尾到 95%，收尾柔和；任何「线性匀速」「急停」「先快后慢到突然停」的观感都视为未达标。
- 档位时间线参考（按 95% 标称时长的 1/4、1/2、3/4 采样）：

| 档位 | 0ms | 1/4 时长 | 1/2 时长 | 3/4 时长 | 标称时长（95%） |
|---|---|---|---|---|---|
| `micro` 137ms | 0% | 34ms → 33% | 68ms → 69% | 103ms → 87% | 137ms → 95% |
| `short` 179ms | 0% | 45ms → 33% | 90ms → 69% | 134ms → 87% | 179ms → 95% |
| `medium` 231ms | 0% | 58ms → 33% | 116ms → 69% | 173ms → 87% | 231ms → 95% |
| `long` 294ms | 0% | 74ms → 33% | 147ms → 69% | 220ms → 87% | 294ms → 95% |

### 2.3 位移与缩放幅度

| 令牌/场景 | 幅度 |
|---|---|
| `Motion.Enter.offsetY`（既有，R2 使用） | 8dp（进入） |
| `Motion.Exit.offsetY`（既有，R2 使用） | 4dp（退出） |
| 底部弹层（**维持 `design-system.md` §7.2 现值，不纳入 R3**） | 8dp 进 / 4dp 出，进出均为 `motionMedium` |
| 中表面 R3（不含底部弹层：筛选面板、多选底栏等） | 12dp 进 / 8dp 出；播放器中央/底部控制层仅淡入淡出、无位移 |
| 大表面 R4（整页推入/返回等） | 16dp 进 / 8dp 出 |
| 按压缩放 | 0.98（仅 `micro`；不得放大超过 1.0） |
| 列表错峰 | 每项延迟 24ms（网格 24ms，首页区块 32ms），总延迟上限 160ms；**仅进场错峰，退场不错峰** |
| 错峰作用范围 | 仅首次内容可见时生效；滚动回收、返回本页、页签切回、旋转恢复不重播 |

位移方向：进入从运动方向的反方向滑入（下钻页面从 +Y / +X 滑入；底部筛选面板从 -Y 滑入；底部弹层维持既有 8dp 底部滑入）；退出沿反方向回退且位移小于进入（R2 8→4、R3 12→8、R4 16→8；底部弹层维持 8→4）。RTL 下水平方向按 `LocalLayoutDirection` 镜像。

### 2.4 对既有 `design-system.md` §7 的覆盖与迁移影响（显式披露）

本文不修改 `docs/design-system.md`；主控拍板并合并时，以下条目须同步改写 §7.1/§7.2 并升版本（3.32）与变更记录。**旧值仅作历史近似说明，不再作为新样板屏判据**。

| 既有规范/实现 | 本文处理 | 合并时同步改写与受影响门禁 |
|---|---|---|
| **§7.2 第 459 行「页面转场」**：淡入 + 8dp→0 / 淡出 + 0→4dp，进 `motionShort` / 出 `motionMicro`（§7.1 第 452 行也把页面转场列为 `motionShort` 用途） | **R4 覆盖**：整页推入/返回改为 16dp 进 / 8dp 出，进 `long` 294ms / 出 `medium` 231ms。本批仅用于设置二级页；若后续推广到全局页面转场同步改 `PageTransitions` | 改写 §7.2 第 459 行与 §7.1 第 452 行（移除「页面转场」的 `motionShort` 用途）；新增 §7.1 `motionLong` 行。受影响门禁：`SettingsTypographyHierarchyGateTest` 的 `Motion.Enter/Exit.offsetY` 与 `shortSpring/microSpring` 断言（第 56–65 行）；若推广全局转场还涉及 `RootTabShellGateTest`、`NavigationTransitionsAndRoutesTest`、`MediaSharedTransitionPolicyTest` 中 `Motion.Enter/Exit.spec`、`Motion.Enter/Exit.offsetY` 与 `shortSpring/microSpring` 断言。R6 共享容器转场行（第 460 行）保持不动 |
| **§7.2 第 461 行「底部弹层 / 展开区 / 进度条展开收回」**：8dp 进 / 4dp 出，`motionMedium` | **拆分处理**：第 461 行中的「展开区 / 进度条展开收回」由 **R5 覆盖**为同一元素连续过渡 `medium` 231ms（不再套用 8dp/4dp 位移，若现实现有位移以 R5 为准）；「底部弹层」**不覆盖**，明确维持 8dp 进 / 4dp 出 + `motionMedium`（R3 已剔除底部弹层） | 合并时把 §7.2 第 461 行拆成两行：「底部弹层（8dp/4dp，`motionMedium`）」与「展开区/进度条（同元素连续，`motionMedium`）」。受影响门禁：`PlayerFifteenthRoundStructureTest` 的底栏展开 `Motion.medium` 断言保留；涉及旧 `Motion.Enter/Exit.offsetY` 的 `FolderControlsStructureTest`（第 591–597 行）只在对应屏改按 R3/R5 时同步改写；`Motion.Enter/Exit.offsetY` 与 `shortSpring/microSpring` 两条断言在设置/目录屏按 R3/R4 改写为同等强度新规格断言 |
| **§7.2 中表面（现无独立行）与现状实现**：筛选面板/多选底栏现走 `FolderScreenTransitions` 的 `Motion.Enter/Exit`（8dp/4dp，`short`/`micro`）；播放器中央/底部控制层现走 `fadeIn(Motion.short)` / `fadeOut(Motion.micro)`（纯淡入淡出） | **R3 新增中表面行并覆盖上述实现**：筛选面板/多选底栏 12dp/8dp，进 `medium` 231ms / 出 `short` 179ms；播放器中央/底部控制层仅淡入淡出，进 `medium` 231ms / 出 `short` 179ms，无位移 | 合并时 §7.2 新增「中表面」行。受影响门禁：`FolderControlsStructureTest` 的 `Motion.Enter.spec`、`Motion.Exit.spec`、`Motion.Enter.offsetY`、`Motion.Exit.offsetY` 断言；`PlayerFifteenthRoundStructureTest`（第 145–148 行）控制层 `fadeIn(Motion.short)` / `fadeOut(Motion.micro)` 断言。另 `Motion.Enter/Exit.offsetY` 与 `shortSpring/microSpring` 仍保留供 R2 使用，不删除 |
| **§7.1 时长表**：`motionShort` 用途含「页面转场」，无 `long` 档 | 新增 `motionLong`（stiffness 260，95% 收敛 294ms）；`motionShort` 用途移除「页面转场」，改归 `motionLong` | 合并时改写 §7.1 表与 YAML `motion.tiers`；`DesignPaletteTest` / `MotionSpringFactoryTest` 只追加 `long` 断言，既有三档与 `Enter/Exit` 8dp/4dp、`shortSpring/microSpring` 绑定保持通过、不改值 |
| **播放器 `PlayerOverlays.kt` 顶栏叠加层**：`Motion.Enter.spec` 淡入 + 8dp→0、`Motion.Exit.spec` 淡出 + 0→4dp，`shortSpring/microSpring` 锁定；HUD 仅 `Motion.Enter/Exit` 淡入淡出 | **不纳入 R3 改动，维持既有行为**（见 §4.3 范围）；`PlayerFifteenthRoundStructureTest` 第 152–156 行断言保持通过、不改 | 无需改写该断言；4.3 的「控制层纯淡入淡出」仅指 `PlayerScreenControlLayers` 中央/底部层，不含 `PlayerOverlays` 顶栏 |

> 以上改写均为「按新规格替换为同等或更强断言」，不属于放宽；实现批禁止删除、跳过或弱化任何既有断言。

## 3. 进场退场配对表

| 配方 | 适用表面 | 进场 | 退场 | 时长档 | 说明 |
|---|---|---|---|---|---|
| **R1 微反馈** | 按压、开关、勾选、单选、芯片选中、选中描边/底色、图标状态色 | 缩放 0.98 / 颜色或位置过渡到目标；透明度可 0→1 | 回到 1.0 / 回到未选态 | `micro` / `micro`（137ms / 137ms，95%） | 同一元素状态过渡；不动布局；不位移 |
| **R2 轻浮层** | 提示条、HUD、手势气泡、列表/网格条目、轻量面板、页签根切换 | 淡入 0→1 + 位移 8dp→0（气泡可 4dp→0） | 淡出 1→0 + 位移 0→4dp | 进 `short` 179ms / 出 `micro` 137ms（95%） | 沿用既有 `Motion.Enter / Exit` 预设；气泡/提示只淡入淡出时位移可省 |
| **R3 中表面**（不含底部弹层、不含同元素展开） | 筛选面板、多选底栏；播放器中央/底部控制层（仅淡入淡出，无位移） | 淡入 0→1 + 位移 12dp→0（播放器控制层无位移） | 淡出 1→0 + 位移 0→8dp（播放器控制层无位移） | 进 `medium` 231ms / 出 `short` 179ms（95%） | **底部弹层不在 R3**（见 R3b）；播放器控件层只淡入淡出不位移；同元素展开见 R5 |
| **R3b 底部弹层（维持现状）** | 所有 `AppBottomSheet` 底部弹层 | 淡入 + 位移 Y 8dp→0（弹层由底部滑入） | 淡出 + 位移 Y 0→4dp（弹层向下滑出） | 进 `medium` 231ms / 出 `medium` 231ms（95%） | **维持 `design-system.md` §7.2 第 461 行现值：8dp/4dp + `motionMedium`**；不拆两段、不纳入 R3 的 12dp/8dp 配方 |
| **R4 大表面** | 整页推入/返回（下钻、设置二级页）、大内容区首次出现 | 淡入 0→1 + 位移 16dp→0 | 淡出 1→0 + 位移 0→8dp | 进 `long` 294ms / 出 `medium` 231ms（95%） | 仅用于页面级切换；不得用于列表项或按钮；页面切换期间不叠加缩放；覆盖 §7.2 第 459 行见 §2.4 |
| **R5 同元素展开** | 常驻细条 ↔ 完整进度条、双窗格左栏、展开区 | 同一元素连续过渡到展开态 | 同一元素连续收回 | `medium` 双向 231ms（95%） | 禁止两个元素交叉淡入淡出（P8）；过程可反向且不跳变；不再套用 8dp/4dp 位移 |
| **R6 共享容器转场** | 播放页 ↔ 媒体库缩略图（G-19 已实现） | 容器 `sharedBounds` 展开 + 内容淡换 | 容器 `sharedBounds` 收缩 + 内容淡换；横屏先回转 | 边界 `medium`；内容进 `short` 179ms / 出 `micro` 137ms；横屏回转 `rotation` | **保持 Q6 已合入实现，不在本批改动**；转场期间隐藏角标/进度/控件层规则不变 |
| **R7 主题/颜色** | 主题切换颜色、激活态颜色、选中描边颜色 | 同元素颜色过渡 | 同左 | `short` 179ms（主题）/ `micro` 137ms（控件激活） | 跨明暗切换按既有规则 snap，不跨明暗做长过渡 |
| **R8 加载指示** | 延迟加载指示器 | 延迟 180ms 后淡入 | 淡出 | 进 `short` 179ms / 出 `micro` 137ms | 延迟常量 `Motion.Delay.LoadingIndicatorMs` 既有 |
| **R9 跟手手势** | 进度拖动、音量/亮度拖动、队列拖拽 | 跟手 1:1，不加弹簧延迟 | 松手按 `micro` 137ms 落位或 `medium` 231ms 弹簧落位 | 拖动中无固定时长 | 拖动过程禁止用动画追赶手指；气泡只做显隐 |

**配对硬规则**：

1. **退场不得慢于进场**；R2/R3/R4 的退场档位分别为 `micro` 137ms / `short` 179ms / `medium` 231ms（R3b 底部弹层进出均为 `medium` 231ms，维持 §7.2）。
2. **位移不得超过 16dp**；单次转场不做旋转 + 位移 + 缩放三重叠加。
3. **禁止交叉淡入淡出**（R5 与 P8 特别约束）：标题、进度条、锁态、同一面板展开必须由同一元素完成。
4. **禁止循环装饰**；图标动效只在状态变化时触发，不做自动循环（与 G-17 结论一致）。
5. **减动**：系统动画时长缩放为 0 时，R1–R9（含 R3b）全部直接到达目标状态；延迟加载的 180ms 阈值保留（避免闪烁），但不做淡入淡出。
6. **触觉与可点性**：动画不延迟点击命中、不改变触觉触发时序与次数；`AppClickableSurface` / `AppFocusIconButton` 等共享按压反馈保持原样。

## 4. 代表屏样板（先写规范，待拍板后实现）

> 样板范围：**目录页、设置页、播放页**，共 3 屏。选择理由：覆盖浏览列表（目录）、二级页与控件（设置）、沉浸播放与覆盖层（播放）三类主要动效场景；首页/搜索/历史/收藏/导入按同一规范在后续批次推广。**本批不写任何代码，以下「预计涉及文件」仅供后续实现批拆解。**

### 4.1 样板一：目录页（FolderScreen，对应 `ui/folder/`）

**范围**：目录页内部的列表/网格入场与重排、筛选面板、多选底栏、视图切换、双窗格收拢；不改 G-19 播放页共享容器转场与既有布局。

**现状**：条目只用 `animateItem(fadeIn = short, fadeOut = micro)`，无落位规格、无首屏错峰；筛选面板与多选底栏共用 `Motion.Enter/Exit`（short/micro，8dp/4dp）；网格 ↔ 列表直接切换。

**目标配方**：

| 场景 | 触发 | 进场 / 状态变化 | 退场 | 档位与参数 | 约束 |
|---|---|---|---|---|---|
| 目录内容首次可见 | 进入目录、搜索/筛选首个结果批次 | 子文件夹、媒体卡片、空态：淡入 + Y 8dp→0；按视觉顺序错峰 24ms，单批最多 6 项，总错峰上限 160ms | — | 进 `short` 179ms（95%）；`Motion.Enter.spec` + offset 8dp | 仅首次可见；滚动、返回本页、旋转恢复、同目录刷新不重播；首屏最多 6 项错峰，后续项立即入场 |
| 条目新增 / 删除 / 筛选变化 | 搜索、筛选、排序、删除 | 新增淡入；重排落位连续位移 | 删除淡出 | 进 `short` 179ms / 出 `micro` 137ms；落位 `medium` spring 231ms（均 95%） | `animateItem(fadeInSpec = short, fadeOutSpec = micro, placementSpec = medium)`；禁止整列表闪烁 |
| 视图切换（网格 ↔ 列表） | 点击视图切换按钮 | 新视图淡入，无位移无缩放 | 旧视图淡出 | 进 `short` 179ms / 出 `micro` 137ms（95%） | 同内容不同布局用纯淡换；保持滚动锚点（`initialScroll/anchorMediaId`）；不叠加高度动画 |
| 筛选面板展开 / 收起 | 点击筛选入口 | 淡入 + Y -12dp→0（从顶栏下方展开） | 淡出 + Y 0→-8dp | 进 `medium` 231ms / 出 `short` 179ms（95%） | 面板内容不得因展开重新触发列表入场错峰 |
| 多选底栏出现 / 收起 | 进入/退出多选 | 淡入 + Y 12dp→0（从底部滑入） | 淡出 + Y 0→8dp | 进 `medium` 231ms / 出 `short` 179ms（95%） | 与筛选面板分开配置进出，避免共用同一位移方向；不遮挡导航安全区 |
| 双窗格左栏收拢 / 归位 | 进入搜索、无子文件夹等既有条件 | 宽度连续过渡、分隔线淡出/淡入 | 同左 | 宽度 `medium` 231ms；分隔线 `short` 179ms（95%） | 沿用 `FolderDualPane` 既有同一元素过渡，不改成两个布局交叉淡换 |
| 卡片/行按压、选中 | 按下、长按进入多选、选中切换 | 缩放 0.98；选中覆盖层/描边颜色过渡 | 回到 1.0；取消选中 | `micro` 137ms（95%） | 沿用共享 `AppClickableSurface` / `AppFocusIndication`；只保留一层按压反馈（Q1 规则不回退） |
| 打开播放页 | 点击媒体 | 保持 Q6：共享容器 `sharedBounds` 展开，路由只淡入淡出 | 保持 Q6：收缩回缩略图；横屏先回转 | 边界 `medium`；内容进 `short` / 出 `micro`；回转 `rotation` | 不改 `MediaSharedTransition.kt`、不改 G-19 行为与测试 |

**时间线示例（首屏 6 张卡片）**：t=0 第 1 张开始（95% 收敛 @179ms）；第 2 张 24ms 开始；…第 6 张在 5×24=120ms 开始，第 6 张于 120+179=299ms 落定。筛选面板：t=0 透明度 0/位移 -12dp → 80ms 49%/约 -6.1dp → 160ms 84%/约 -1.9dp → 231ms 95%/约 -0.6dp；收起 `short` 179ms 反向。

**验收判据**：

- 目录首次出现时，条目按顺序柔和错峰进入，总时长 ≤ 360ms（推导：6 项错峰为 5 个 24ms 间隔=120ms，加单次入场 179ms 得 299ms；若错峰取上限 160ms，则 160+179=339ms，故上限 360ms）；滚动、返回、旋转后不重播首屏错峰。
- 筛选面板展开 231ms（95%）、收起 179ms（95%）；多选底栏出现 231ms（95%）、收起 179ms（95%）；两者方向相反且均不遮挡安全区。
- 网格 ↔ 列表为纯淡换，无缩放、无布局跳动，滚动位置与锚点保持。
- 任何条目按压仍为 0.98/137ms（95%）；选中/多选反馈保持单层；G-19 共享转场无回退。

**预计涉及文件（后续实现批）**：`ui/folder/FolderContent.kt`、`FolderScreenTransitions.kt`、`FolderMediaGridTile.kt`、`FolderDualPane.kt`、`FolderSelectionActionBar.kt`、`FolderToolbarFilterPanel.kt`；共享 `Motion.kt` 仅新增 `long`（若采纳），不改现有三档；相关 Roborazzi/主题基线在实现批重录。

### 4.2 样板二：设置页（SettingsScreen，对应 `ui/settings/`）

**范围**：设置概览 ↔ 各二级页的推入/返回转场、设置页控件状态（开关、可选卡、芯片、输入框聚焦/错误）、主题换色；不改设置信息架构与控件尺寸。

**现状**：`AnimatedContent` 用 `Motion.Enter/Exit`（short/micro）+ 水平 8dp/4dp 位移，偏快；开关/选中卡/颜色过渡已走 `micro`，但页面级转场没有「大表面」层次。

**目标配方**：

| 场景 | 触发 | 进场 / 状态变化 | 退场 | 档位与参数 | 约束 |
|---|---|---|---|---|---|
| 进入二级页（前进） | 点击概览入口 | 新页淡入 + X 16dp→0（RTL 镜像方向） | 旧页淡出 + X 0→-8dp | 进 `long` 294ms / 出 `medium` 231ms（95%） | 纯 translate + fade；不缩放、不平移背景、不改变顶栏位置；顶栏返回按钮即时可用；覆盖 §7.2 第 459 行见 §2.4 |
| 返回上一级（后退） | 顶栏返回、系统返回 | 上一级淡入 + X -16dp→0 | 当前页淡出 + X 0→8dp | 进 `long` 294ms / 出 `medium` 231ms（95%） | 与前进方向严格相反；中途再点返回/进入时由 `AnimatedContent` 从当前值转向，不闪回 |
| 开关 / 复选 / 单选 / 芯片 | 点击切换 | 同一控件滑块/轨道/选中描边/底色过渡 | 同左 | `micro` 137ms（95%） | 沿用 `AppSwitch`、`AppCheckbox`、`AppRadio`、`AppChoiceChip`；不整页重绘 |
| 可选卡（应用图标样式等） | 选中切换 | 描边/底色颜色过渡 | 同左 | `micro` 137ms（95%） | 沿用 `Motion.microSpring<Color>()`；选中徽标淡入不缩放超过 1.0 |
| 外部动作行 / 入口行按压 | 按下 | 按压覆盖层 + 可选 0.98 缩放（沿用共享组件） | 复位 | `micro` 137ms（95%） | 不增加逐行入场动画，保持设置页克制 |
| 主题切换 | 外观页切换模式/强调色 | 同侧明暗：颜色逐字段 `short` 过渡；跨明暗：直接 snap | 同左 | `short` 179ms（95%）/ snap | 沿用 `Theme.kt` 既有规则，不新增过场遮罩 |
| 导入/导出确认底部弹层 | 打开确认 | 沿用 `AppBottomSheet` 现有 `medium` 进出（8dp/4dp） | 同左 | `medium` 231ms（95%） | **维持 §7.2 第 461 行与 R3b，不在 R3 范围**；若后续要改底部弹层，另开提案并先改 `design-system.md` §7.2，并回归全部弹层 |

**时间线示例（进入二级页）**：新页 t=0 透明度 0/位移 16dp → 74ms 33%/10.7dp → 147ms 69%/5.0dp → 220ms 87%/2.1dp → 294ms 95%/0.8dp；旧页 `medium`：0ms 0/0 → 58ms 33%/-5.3dp → 116ms 69%/-2.5dp → 173ms 87%/-1.0dp → 231ms 95%/-0.4dp。返回时方向取反。

**验收判据**：

- 进入/返回方向与 RTL 镜像正确；新页 294ms（95%）、旧页 231ms（95%）退尽；无缩放、无背景位移；连续快速点击不卡死、不闪回起点。
- 系统动画时长缩放为 0 时立即切换页面与控件状态，不闪动。
- 控件状态变化 137ms（95%），视觉上无跳动；选中徽标/开关不超出 1.0 缩放。
- 设置页转场门禁在本样板落地时须由旧 `Motion.Enter/Exit` + `short`/`micro` 改写为 R4 新规格同等强度断言（见 §2.4 与 §5），不得删除或放宽；新增 `long` 断言只增不放宽。

**预计涉及文件（后续实现批）**：`ui/settings/SettingsScreen.kt`（`AnimatedContent` 的 `transitionSpec` 与位移/档位）、`SettingsComponents.kt`（如需统一按压/选中过渡）；共享 `Motion.kt` 新增 `long`；既有门禁测试在实现批追加 `long` 断言；不修改 `AppBottomSheet.kt`。

### 4.3 样板三：播放页（PlayerScreen，对应 `ui/player/`）

**范围**：`PlayerScreenControlLayers` 中央/底部控制层与遮罩显隐（**不含 `PlayerOverlays` 顶栏叠加层与 HUD**）、常驻细条 ↔ 完整进度条、手势气泡、播放页按钮按压与激活态颜色；不改 Q6 共享容器转场、旋转过渡机制、手势判定与布局尺寸。

**现状**：`PlayerScreenControlLayers` 中央/底部视频控制层 `fadeIn(Motion.short)` / `fadeOut(Motion.micro)`；`PlayerOverlays.kt` 顶栏叠加层按 `Motion.Enter.spec` 淡入 + Y 8dp→0、`Motion.Exit.spec` 淡出 + Y 0→4dp（`shortSpring/microSpring`），HUD 仅 `Motion.Enter/Exit` 淡入淡出，顶栏与 144dp 遮罩共用 `Motion.medium` 分数；底部 chrome 展开分数 `animateFloatAsState(Motion.medium)`；手势气泡与按钮激活态多为直接显隐/换色；旋转过渡使用 `Motion.rotation`。

**范围声明（关于 PlayerOverlays 与 F-37）**：

- R3 在本屏只改 `PlayerScreenControlLayers` 的中央/底部控制层（`short`/`micro` → `medium`/`short`，仍为纯淡入淡出）；**`PlayerOverlays` 顶栏叠加层与 HUD 不纳入 R3**，保留现有 `Motion.Enter/Exit`（8dp/4dp，`shortSpring/microSpring`）行为，`PlayerFifteenthRoundStructureTest` 第 152–156 行断言保持通过、不改。
- 旧文档 `docs/backlog/redesign-2026-12/09-player-chrome-2026-12-26.md` 第 81 行 F-37 要求收起控件时标题块位移到安全区顶边、缩小、变淡并用 `Motion.medium`（该文件写作≈300ms），**已被后续「常驻标题层移除」新口径取代**：`PlayerOverlays.kt` 头注释与 `docs/design-system.md` §10「标题区」「常驻显示」规定收起态不保留标题路径或独立常驻标题层，标题仅随控件淡入淡出、不做上移或缩小动画。F-37 的 ≈300ms 也与 `design-system.md` §7.1 第 449–453 行的约 220ms 不一致，属历史文档遗留；本规范不以 F-37 为依据，时长一律按 §2.1 的 95% 口径。

**目标配方**：

| 场景 | 触发 | 进场 / 状态变化 | 退场 | 档位与参数 | 约束 |
|---|---|---|---|---|---|
| 呼出/收起中央/底部控制层与遮罩（仅 `PlayerScreenControlLayers`） | 单击画面、自动隐藏 | 控制层纯淡入（无位移、无缩放） | 纯淡出 | 进 `medium` 231ms / 出 `short` 179ms（95%） | 本行仅约束中央/底部控制层不得新增位移或缩放；**不含 `PlayerOverlays` 顶栏叠加层**；遮罩与控件同步；不改变手势区与单击/双击判定 |
| 顶栏叠加层与 HUD（`PlayerOverlays`，**不在 R3 范围**） | 控件呼出/隐藏 | 顶栏沿用 `Motion.Enter.spec` 淡入 + Y 8dp→0；HUD 仅 `Enter` 淡入 | 顶栏沿用 `Motion.Exit.spec` 淡出 + Y 0→4dp；HUD 仅 `Exit` 淡出 | 现有 `Enter/Exit` 预设：`short` 179ms / `micro` 137ms（95%），不改 | **本样板不改**；`PlayerFifteenthRoundStructureTest` 第 152–156 行与 `PlayerTwelfthRoundStructureTest` 保持；顶栏与 144dp 遮罩共用 `Motion.medium` 分数；F-37 旧口径已失效（见上） |
| 常驻细条 ↔ 完整进度条 | 控件显隐、拖动、点击 | 同一元素尺寸/位置连续过渡 | 同左 | `medium` 231ms 双向（95%） | 同一元素（P8），不交叉淡换；位置/进度填充跟手不加弹簧；不再套用 8dp/4dp 位移；RTL 镜像不变 |
| 手势倍速 / 位移气泡 | 手势进入、数值变化、手势结束 | 气泡淡入 + Y 4dp→0；数值变化只更新同一气泡文本/宽度，不重新进出场 | 淡出 + Y 0→4dp | 进 `short` 179ms / 出 `micro` 137ms（95%） | 气泡水平位置锚定当前进度且跟手 1:1；位置更新不用弹簧追赶；常驻开/关规则与 G-09 保持不变 |
| 中央/底部按钮按压 | 按下 | 缩放 0.98 + 按压底色 | 回到 1.0 | `micro` 137ms（95%） | 沿用共享 `AppFocusIconButton` / `PlayerControls`；不得放大超过 1.0 |
| 激活态图标/文字变色 | 倍速 ≠1、定时、锁定、音量 >100% 切换 | 同一图标/文字颜色过渡到 `accent`（或从 `accent` 回到中性） | 同左 | `micro` 137ms（95%） | 不画实心激活底块、不描边（既有规则）；颜色只走语义 token |
| 尾帧提示/错误/结束浮层 | 进入终态 | 按既有 `Motion.Enter` 淡入 + Y 8dp→0 | `Motion.Exit` 淡出 + Y 0→4dp | 进 `short` 179ms / 出 `micro` 137ms（95%） | 保留既有结构门禁；不得加入 tween/缩放；控件隐藏状态保持可访问 |
| 队列/播放设置底部弹层 | 打开/关闭 | 沿用 `AppBottomSheet` 现有 `medium` 进出（R3b：8dp/4dp）与拖拽跟手 | 同左 | `medium` 231ms（95%）；未过阈值 `micro` 137ms 归位 | **共享组件不在本样板改动范围**；拖拽跟手 1:1，退出位移沿用 `Motion.Exit.offsetY` 4dp |
| 锁定引导圆环 | 长按/下划锁定 | 圆环进度按操作时间线性填充（非动效曲线）；锁图标状态切换淡换 | 取消即回退 | 进度线性约 0.5s；图标状态 `micro` 137ms（95%） | 进度必须与手势进度一致，不得换成弹簧或缓动；确认触觉 `select` 不改 |
| 旋转过渡 | 横竖屏切换 | 沿用 `Motion.rotation` | 同左 | stiffness 250 / 1px 阈值 | 只在物理旋转路径使用，不迁移到普通页面转场 |

**时间线示例**：呼出控件 t=0 透明度 0 → 58ms 33% → 116ms 69% → 173ms 87% → 231ms 95%；收起 `short`：0ms 1 → 45ms 67% → 90ms 31% → 134ms 13% → 179ms 5%。手势气泡进入：0ms 0/4dp → 60ms 47%/2.1dp → 120ms 83%/0.7dp → 179ms 95%/0.2dp；退出 `micro` 137ms 完成。进度条展开：同一元素 231ms 连续到位，无第二层淡入。

**验收判据**：

- 中央/底部控制层呼出 231ms（95%）、收起 179ms（95%）；这两层纯淡入淡出、无位移/无缩放，遮罩与控件同步；`PlayerOverlays` 顶栏叠加层保持既有 `Enter/Exit` 8dp/4dp 不变，HUD 保持纯淡入淡出。
- 常驻细条 ↔ 完整进度条保持同一元素连续过渡 231ms（95%），无交叉淡入淡出、无跳变；RTL 与 400–600ms 旋转过渡不回退。
- 气泡进出 179ms / 137ms（95%）；拖动手势下气泡位置跟手无弹簧滞后；G-09/G-10 行为与测试不回退。
- 激活态变色 137ms（95%），且仍只染图标/文字本身，不加实心底块/描边；按压 0.98/137ms（95%）。
- 系统减动下全部直接到位；`PlayerOverlays` 叠加层 `Motion.Enter/Exit.spec` + `shortSpring/microSpring` 断言保持，尾帧/错误浮层保持 `Motion.Enter/Exit` 且无 tween/缩放；`PlayerScreenControlLayers` 的 `short`/`micro` 断言在实现批按 R3 改为 `medium`/`short` 同等强度断言（见 §2.4 与 §5）。

**预计涉及文件（后续实现批）**：`ui/player/PlayerScreenControlLayers.kt`（中央/底部控制层进出档位）、`PlayerScreenLayout.kt`（chrome 展开/气泡接线）、`PlayerGestureHud.kt` / `PlayerHudViews.kt`（气泡进出与跟手）、`PlayerControls.kt`（激活态颜色过渡）、`PlayerBottomChrome.kt`（进度条同元素过渡确认）；共享 `Motion.kt` 新增 `long`（若采纳）；**不改 `PlayerOverlays.kt`**、`AppBottomSheet.kt`、`MediaSharedTransition.kt`、`PlayerRotationTransition.kt`；不改 `09-player-chrome-2026-12-26.md`（历史文档遗留以本文说明为准）。

## 5. 落地顺序与门禁

| 阶段 | 内容 | 门禁 |
|---|---|---|
| 阶段 0（本批） | 只交两份文档：G-17 调研报告 + G-18 规范与样板 | 仅文档改动；`scripts/preflight.sh` 与 `:app:testReleaseUnitTest` 全绿；不改源码、不改基线 |
| 阶段 1（拍板后） | 新增 `Motion.long` / `longSpring`（仅新增，不改既有三档）；按 3 屏样板实现；同步更新 `docs/design-system.md` §7（按 §2.4 覆盖第 459/461 行、新增中表面行与 `motionLong`，升版本 3.32 + 变更记录） | 源码/文档同构；既有断言只增不放宽；Roborazzi/主题基线在实现批按新视觉重录并说明差异；`preflight.sh` + `testReleaseUnitTest` + 设备/预览验证 |
| 阶段 2 | 首页、搜索、历史、收藏、导入、设置其余弹层按 R1–R9 推广 | 每屏单独验收，不一次性全改；先样板验证再复制 |
| 阶段 3 | 沉淀门禁：源码扫描新增 `long` 使用范围、禁止在列表/按钮使用 `long`、禁止位移 >16dp 等 | 规则只增不减；与既有 `DesignSystemGateTest` 合并归口，不散落脚本 |

**既有门禁影响（实现批须知）**：

当前仓库的源码门禁用字符串锁定了三个样板屏的旧动效写法（本批不改测试，以下仅作实现批提醒）：

| 测试 | 锁定内容 | 本文处理（收紧 / 放宽 / 保持不变） |
|---|---|---|
| `ui/settings/SettingsTypographyHierarchyGateTest`（第 56–65 行） | 设置页转场必须含 `fadeIn(animationSpec = Motion.Enter.spec)`、`Motion.shortSpring<IntOffset>()`、`fadeOut(animationSpec = Motion.Exit.spec)`、`Motion.microSpring<IntOffset>()` 与 `Motion.Enter/Exit.offsetY` | R4 覆盖 §7.2 第 459 行：改为锁定 `long`/`medium` 与 16dp/8dp 新规格，**同等严格、非放宽**；旧 `Motion.Enter/Exit.offsetY` 与 `shortSpring/microSpring` 断言随该屏转场一起替换为新 token/位移断言 |
| `ui/player/PlayerFifteenthRoundStructureTest`（第 145–156 行）、`PlayerTwelfthRoundStructureTest` | 中央/底部控制层 `fadeIn(animationSpec = Motion.short)` / `fadeOut(animationSpec = Motion.micro)`；叠加层 `Motion.Enter/Exit.spec` + `Motion.shortSpring/Motion.microSpring`；底栏展开 `Motion.medium` | R3 仅改中央/底部控制层档位：`short/micro` 断言改为 `medium/short`（同等严格）；**`PlayerOverlays` 顶栏保持 8dp/4dp `Enter/Exit`，第 152–156 行断言与底栏 `Motion.medium` 保持不变**；不取消顶栏位移，故不涉及移除 `offsetY` 锁定 |
| `ui/folder/FolderControlsStructureTest`（第 591–597 行）、`FolderDualPaneLayoutTest` | `FolderScreenTransitions` 使用 `Motion.Enter/Exit.spec` 与 `Motion.Enter/Exit.offsetY`；双窗格左栏 `Motion.medium` / 分隔线 `Motion.short` | 筛选/多选面板按 R3 改为 `medium`/`short` + 12dp/8dp，`Motion.Enter/Exit.offsetY` 与 `shortSpring/microSpring` 断言替换为同等强度新断言；双窗格保持 `medium`/`short` 不变 |
| `ui/theme/DesignPaletteTest`、`MotionSpringFactoryTest` | 三档 spring 参数、`Enter/Exit` 8dp/4dp 与 `short`/`micro` 绑定 | **保持不变**（R2 继续使用 `Motion.Enter/Exit` 8dp/4dp）；仅追加 `Motion.long` / `longSpring` 断言，不改既有值 |
| `ui/navigation/RootTabShellGateTest`、`NavigationTransitionsAndRoutesTest`、`MediaSharedTransitionPolicyTest` | 全局路由转场含 `Motion.Enter/Exit.spec`、`Motion.Enter/Exit.offsetY`、`shortSpring/microSpring` | 本批样板**不改全局转场**，断言保持；若后续把 R4 推广到 `AppNavHost`/`PageTransitions`，再同等强度改写 |

实现批按 R3/R4 改动这些屏时，必须把对应断言同步改为**新规格的同等或更强断言**（仍显式锁定具体 token、位移幅度、禁止 `tween`），**不得删除、跳过或放宽断言**；随新规格一起提交并在 PR 说明。若拍板后决定不改某屏（或保留 `PlayerOverlays` 顶栏 8dp/4dp 位移），则该屏/该层保留旧配方且不动其门禁。

**实现约束**：

- 不改 `Motion.micro/short/medium` 与 `Motion.Enter/Exit` 既定数值；`long` 为新增 token；
- 所有页面动效必须经 `Motion.kt`；不得在界面写时长/曲线/位移魔法数；
- 不使用 `tween`、Material easing、关键帧、自写贝塞尔、`animateContentSize` 隐式曲线替代 token；
- 基线数字（设计采用度、覆盖率、detekt、Roborazzi、42 张主题截图）不得放宽；视觉基线变化只在实现批按正常流程重录并在 PR 说明；
- 先做样板屏并交浅/深截图或录屏逐帧证据，确认「克制顺滑」尺度后再推广。

## 6. 需要拍板

1. **动效尺度**：偏「克制顺滑」还是「明显有动效」？本文推荐**克制顺滑**（进 179–294ms、退 137–231ms，均为 95% 收敛；位移 8–16dp、无回弹、错峰 ≤160ms）。
2. **是否采纳 `motionLong` 档（stiffness 260，95% 收敛 294ms）** 用于整页/大表面进入；若担心偏慢，可改为整页沿用 `medium`（95% 收敛 231ms），其他配方不变。
3. **样板屏选择**：确认先做目录页、设置页、播放页 3 屏；或缩减为 2 屏（优先目录页 + 播放页）。
4. **与 G-17 的联动**：若 G-17 选 C（推荐），图标状态动效按本文 R1/R2 用 Compose 原生实现；若选 B，仅做 4 个状态图标原型，不引入 Lottie/JS。
5. **§2.4 覆盖确认**：确认 R3/R4 按 §2.4 覆盖 `design-system.md` §7.2 第 459/461 行相关配方，同时底部弹层维持 §7.2 8dp/4dp + `motionMedium`、`PlayerOverlays` 顶栏维持现有 8dp/4dp `Enter/Exit`；合并时同步改写 §7 与相关门禁断言。

---

**附：既有规范关系说明**：当前 `docs/design-system.md` §7 仍是唯一正在生效的动效事实源；本文为 Q7 提案稿，**未修改** `design-system.md`、`Motion.kt` 或任何测试/基线。主控拍板后，实现批将本文 R1–R9、§2.4 覆盖清单与 `motionLong` 合并回 `docs/design-system.md` §7 并删除重复表述，保持单一事实源。
