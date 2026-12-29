---
meta:
  mode: G-17 动态图标库可行性调研（Q7）
  status: 提案待拍板（本批只交文档，不改代码、不改基线）
  created: 2026-12-29
  scope: https://icons.kubai.design/icons/ 与现有 Lucide / AppIcons 体系
---

# G-17 动态图标库可行性调研

> 需求来源：`docs/backlog/redesign-2026-12/13-feedback-2026-12-28.md` §1 G-17、§3 Q7。
> 用户反馈：「建议尝试动态图标库（如 https://icons.kubai.design/icons/），让整体更精致」。
> 本文只回答三件事：Android 怎么导入、代价是多少、与现有 Lucide 体系是否冲突；最后给出「全量替换 / 只换关键图标 / 不换」三档建议。

## 0. 结论摘要

- **调研对象是 Kubai Icons**：开源**动画 SVG** 图标库，不是 Android 原生图标库。截至 2026-12-29 官方提供 React / Vue / Svelte / Solid / React Native / 框架无关 JS / SwiftUI / Flutter / Rust / Go / 静态 SVG 包，**没有 Android / Kotlin / Jetpack Compose 包**。
- **它的动画本体是 JS**：每个图标是「静止态 SVG 标记 + 目标形状 + 逐属性插值函数」的 ES 模块，由浏览器运行时在 hover / 状态触发时用 `requestAnimationFrame` 驱动，统一 **460ms、cubic-bezier(.22, 1, .36, 1)**；不提供 Lottie、AnimatedVectorDrawable 或静态帧序列。
- **导入成本最低的路径是「静态 line SVG → ImageVector」**：Kubai 线稿是 24 网格、单色 `currentColor`、圆头/圆角、描边可调 0.5–3（默认 2），可以手写/脚本转换为 `AppIcons` 的 `ImageVector`；但这条路**只能换外观，拿不到动画**。想要动画，必须在 Android 侧自建 Compose 状态动效（或手工转 Lottie / AVD），工作量与风险显著上升。
- **与现有体系的最大冲突不是线宽，而是「单一图标集」与「单色 token 着色」**：线宽可调成 1.5 与现有 `APP_ICON_STROKE_WIDTH` 对齐；但 Kubai 默认的 layered / duotone 风格带渐变、阴影、滤镜，违背现有「只用语义 token 着色、暖调近单色、无投影」的规则；若只换部分图标，则会混用两套几何，直接违背 `docs/design-system.md` §6.1「禁止混用其他图标集」。
- **推荐：C 不换（主推荐）**——保留 Lucide 与零依赖 `AppIcons`，把「更精致」的预算投入 G-18 动效规范；如仍想验证动态图标观感，再做 **B 限量原型**（只挑 4 个状态图标，用 Kubai line 静态几何 + Compose 原生状态动效，先出浅/深对比截图再决定是否保留），不做全量 JS/Lottie 移植。

## 1. 调研对象事实核对（2026-12-29 实测）

### 1.1 Kubai Icons 基本盘

| 项目 | 实测事实 |
|---|---|
| 形态 | 自称「Open-source animated SVG icons, each with its own motion」，分层 SVG + hover 动效 |
| 站点数据 | `https://icons.kubai.design/data/index.json` 返回 `version: 0.39.0`、`count: 3169`、`bases: 1003`；页面文案「1003 icons in 33 categories」；仓库 README 写「5,600+ icons / 1,550+ objects」（两者统计口径不同，以实际下载包为准） |
| 风格 | 三套：layered（默认，带阴影/渐变/分层）、two-tone solid（16 网格双色）、line（24 网格线稿，1,663 个；四变体：line / line two-tone / solid / solid tint） |
| 线稿规格 | 24×24 网格；描边可在 0.5–3 之间调整，默认 2；线端可选圆头/平头、转角可调；单色 `currentColor`；`svg-line` 静态文件可独立使用 |
| 动画规格 | 运行时 `motion.js` 注释与源码：`460ms on cubic-bezier(.22, 1, .36, 1), every number interpolated on its own`；每个图标定义 `svg` 静止态 + `target` 目标几何 + `draw` 插值函数；浏览器运行时用 `requestAnimationFrame` 驱动，支持 `prefers-reduced-motion` |
| 触发方式 | 以 hover / focus / 父容器触发为主；静止时保持 rest pose，运行时只在动画期间工作；另提供 `trigger` 参数按状态或父元素触发 |
| 平台包 | React 18+、Vue 3、Svelte 5、Solid 1.9+、React Native 0.79+（Expo）、`kubai-icons`（JS/Web Component）、`kubai-icons-static`（纯 SVG 文件）、SwiftUI（Swift Package）、Flutter（`kubai_icons`）、Rust、Go（MyGo / NSGo）、`kubai-icons-nsh`（crates.io，Native Shell/NSH 的 Rust/TSX）。**无 Android Kotlin/Compose、无 Java/Kotlin JVM 包** |
| 导出格式 | 静态 SVG / PNG；无 Lottie JSON、无 AnimatedVectorDrawable、无帧序列导出 |
| 许可证 | 图标与软件包 MIT（成品不要求署名，需在源码保留版权声明）；样式引擎 `kubai-icons-style` 为独立 Kubai Style Engine License（可商用，不得把重绘结果作为图标库发布）；网站内容 All rights reserved（网站上的图标仍为 MIT） |

### 1.2 实测体积样本

以下为 2026-12-29 从官网 / npm CDN 直接拉取的真实大小，非估算：

| 样本 | 实测大小 | 说明 |
|---|---|---|
| `svg-line/play.svg` | 453 B | 1 条 path，24 视口，`stroke-width="2"`，`currentColor` |
| `svg-line/search.svg` | 391 B | 2 条 path，同上 |
| `svg-line/folder.svg` | 751 B | 2 条 path，同上 |
| `svg-line/settings.svg` | 2,572 B | 2 条长 path，同上 |
| `kubai-icons@0` line 图标 JS 模块 | 1.3–14.6 KB / 个 | 实测路径为 `dist/line/icons/*.js`；同包 `dist/cdn/line/icons/*.js` 体积约小 6%。采样：search 1,307 B、play 2,085 B、folder 3,686 B、star 6,077 B、settings 14,582 B；模块内含多档描边（如 `w:2`、`w:1.5`）与动画目标数据 |
| 核心 JS 运行时（dist） | 约 13 KB | `runtime.js` 3,615 B + `line.js` 5,991 B + `icon.js` 1,333 B + `motion.js` 892 B + `api.js` 1,539 B（未含其它工具模块） |
| 当前 `AppIcons.kt` | 19,503 B（74 个图标） | 源码单文件，零第三方运行时依赖 |

### 1.3 现有体系的硬约束

| 约束 | 出处 |
|---|---|
| 图标集固定 Lucide，24dp 视口、1.5dp 描边、圆头线帽、圆角连接、透明填充；唯一例外 `Star` 实心；禁止混用其他图标集 | `docs/design-system.md` §6.1 |
| 尺寸只允许 16 / 20 / 24 / 32dp；着色只用语义 token；方向类图标 `autoMirror` | `docs/design-system.md` §6.1 |
| 界面图标唯一来源 `AppIcons`，`AppIconsTest` 锁定 24dp 视口、至少 70 个图标、顶栏/页签 1.5dp 描边与 Round 线帽/连接 | `app/src/test/.../ui/theme/AppIconsTest.kt` |
| `AccessibilityGateTest` 禁止引用 Material 图标库，要求统一 `AppIcons`；所有 `Icon` 必须声明 `contentDescription` | `app/src/test/.../ui/a11y/AccessibilityGateTest.kt` |
| 关于页开源许可清单已登记 Lucide ISC；新增图标库须同步登记许可证与 `AboutScreen` 许可项 | `ui/about/AboutScreen.kt`、`res/raw/license_lucide_isc.txt` |
| 当前 74 个图标在主源码中有 404 处引用；其中 2 个（`MicVocal`、`VideocamOff`）当前零引用 | 2026-12-29 代码扫描 |

## 2. Android 侧导入方式对比

| 路径 | 能得到什么 | 包体成本 | 运行时性能 | 兼容性与限制 | 工作量 |
|---|---|---|---|---|---|
| **① 静态 SVG → ImageVector**（推荐作为唯一可低风险路径） | Kubai line 静态造型；**没有动画** | 极低：74 个约 20–40 KB 的 Kotlin/路径源码（按静态 SVG 391–2,572 B/个推算，Mark 为估算）；零新增依赖 | 与现有 `AppIcons` 完全同档：Compose `ImageVector` 缓存绘制，无插值、无额外 Drawable | 需逐图标读 `d`、检查 24 视口、圆头/圆角、1.5dp；Kubai 默认线稿按 2 生成，切 1.5 需取对应宽度版本或重校光学网格；`autoMirror`、实心 `Star`、`MoreVert`/`ArrowBack` 等历史定制需重做 | 74 个手工/脚本转换 + 语义核对 + 全量视觉基线重录；高 |
| **② AnimatedVectorDrawable / Compose `AnimatedImageVector`** | 原生 VectorDrawable 属性动画（`pathData`、`trimPath`、`alpha`、`rotate` 等） | 中：AVD XML 每图标约 1–10 KB（估算），74 个约 0.1–0.7 MB；无第三方运行时（`animation-graphics` 属 Compose 体系） | 好：平台/Compose 向量渲染，仅交互时播放；但每条 path 的 morph 在低端机仍逐帧重算 | Kubai 的分层渐变、滤镜、阴影、mask 无法直接进 AVD；JS 的 `target/draw` 逻辑必须逐图标手工重写成 Android animator XML，没有自动转换工具；无法照搬 460ms/贝塞尔，需改绑 `Motion` 弹簧；触发从 hover 改为按压/状态变化；RTL `autoMirror` 与动态着色需额外处理 | 非常高：74 个逐个重写（或仅做少量关键图标） |
| **③ Lottie** | 逐帧矢量动画，可复刻 Kubai 的 morph/位移 | 高：官方无 Lottie 文件，需自建转换管线（AE/Bodymovin 或脚本）；按每图标 5–20 KB JSON 估算，74 个约 0.4–1.5 MB，另加 `lottie-compose` 依赖（APK 增量需原型实测，通常数百 KB 量级） | 中—差：首次加载解析 JSON 并构建 Drawable；每个实例持有独立 LottieDrawable；列表/网格中重复 16–24dp 图标会显著增加内存与重组成本；硬件加速下仍走 Compose Canvas 层 | 多色/分层可还原，但需要把 Kubai 的单色 line 动效改写成 Lottie 的 shape/layer 结构；系统「移除动画」必须手写门控；RTL 镜像、tint、焦点环/按压层交互需适配；与「禁止新增依赖除非明确收益」的克制原则冲突 | 非常高：引入依赖 + 设计/转换管线 + 每图标资产 |
| **④ Compose 原生微动效（不改图标库）** | 在现有 `AppIcons.ImageVector` 上做状态动效：`alpha`/`scale ≤1`/`rotation`/`trimPath`/颜色过渡，或用 2 个向量状态切换 | **零新增资产、零依赖** | 最好：只对状态变化做少量属性动画，沿用现有 `Motion` 弹簧与系统减动门控；批量图标零额外开销 | 无法做 Kubai 那种逐 path 几何变形（除非手工重写 path 插值，仅适合少量图标）；但能覆盖按压、播放/暂停、收藏、完成、锁定、下载完成等「有意义的瞬间」 | 低—中：在共享组件/指定图标上按 G-18 配方实现即可 |
| **⑤ 移植 Kubai JS 运行时 / WebView / RN 包** | 完整 Kubai 动画逻辑 | WebView 方案包体小但运行时内存/启动成本高，且无法参与 Compose 语义树 | 差：WebView 实例与 JS 桥接不适合列表图标；RN 包仅适用于 React Native，不适用本项目 Kotlin Compose | 无可访问性名称、无 Compose tint/autoMirror/焦点层集成；离线资源与 R8 复杂化 | 不可接受，**排除** |

### 2.1 关键判断

1. **静态造型可以低成本拿，动画不能低成本拿。** Kubai 的静态 `svg-line` 是干净的 24 网格单色 SVG，转 `ImageVector` 容易；但官网下载的静态 SVG 只有 rest pose，动画只存在于 JS 运行时/模块中，没有 Lottie/AVD 产物。
2. **即使导入成功，Kubai 的 460ms 动效与本项目规范冲突。** 本项目 `docs/design-system.md` §7 的最长常规档 `motionMedium` 约 220ms，且禁止 `tween` 与自写缓动；Kubai 动画是 460ms 长时长 + 自绘 cubic-bezier，直接搬会显得拖沓且绕开 `Motion.kt` 唯一真相源。若要保留，必须重新配时到 `Motion` 弹簧。
3. **触屏语境下 Kubai 的核心触发（hover）不存在。** Android 手机/平板/电视以按压、聚焦、状态切换为主；真正需要「动态图标」的是状态变化瞬间（播放↔暂停、收藏↔取消、下载中→完成、锁定↔解锁、勾选），不是持续循环。现有规范 §7.2 也明确「禁止无限循环装饰动画」。
4. **单色 line 才可能融入，layered/duotone 不建议考虑。** 本项目强调暖调近单色、单一强调色、无投影、无蓝紫冷色；Kubai layered 的柔光阴影与渐变需要额外颜色计算，会与语义 token 和深色/纯黑模式冲突。

## 3. 线宽与 Lucide 体系冲突逐项核对

| 维度 | 现有 Lucide / AppIcons | Kubai line | 结论 |
|---|---|---|---|
| 网格 / 视口 | 24×24，`defaultWidth = 24.dp` | 24×24（`svg-line` 样本确认） | **一致**，可转换 |
| 描边宽度 | 统一 `APP_ICON_STROKE_WIDTH = 1.5f` | 可调 0.5–3，默认 2；line 模块内置多宽度几何（含 1.5） | 可选 1.5 对齐；需取 1.5 版本或重校光学 |
| 线帽 / 转角 | Round / Round | Round / Round（可定制平头/直角） | **一致**，保持 Round 即可 |
| 填充策略 | 几乎全部描边；仅 `Star` 实心 | line 风格为描边；默认 layered 含渐变、阴影、填充 | line 可用；layered 与本项目冲突 |
| 着色 | 只用语义 token 经 Compose tint；单一 `currentColor` | line 为 `currentColor`，可由 Compose tint 控制；layered/duotone 自带多色与阴影 | line 兼容；后者不兼容 |
| 几何 / 光学 | 少量历史定制：`ArrowBack/ArrowForward` 18 单位光学占位、`MoreVert` 三个 4dp 实心圆点、部分手写等价路径 | 自有光学网格与圆角逻辑，与 Lucide 不同 | **混用会不一致**；全量替换需重新校 16/20dp 视觉重量 |
| 语义 / 命名 | 74 个 `AppIcons.X` 名称与 69 项语义表 | 1,003 基础图标（line 1,663），名称不同；部分语义（`PictureInPictureAlt`、`AspectRatio`、`QueueMusic`、`Subtitles`、`VisibilityOff`）需人工映射 | 需要逐项映射表，不能直接按名字替换 |
| 方向镜像 | `autoMirror` 或手动 `scaleX`，已有 RTL 门禁 | 静态 SVG 无 `autoMirror` 概念 | 转换时手工保留 `autoMirror` |
| 混用规则 | `docs/design-system.md` §6.1 明确禁止混用其他图标集 | — | **只换部分图标必须先改规范并接受视觉混搭风险** |
| 许可 | Lucide ISC，已登记关于页 | 图标 MIT（成品不需署名，源码保留版权声明；样式引擎另有许可） | 新增须加许可文件与关于页条目 |

## 4. 三档建议与代价

### 方案 A：全量替换为 Kubai line（含或不含动态）

**范围**：把 `AppIcons.kt` 的 74 个图标全部换成 Kubai line 几何（24 网格 / 1.5 描边 / Round），保留 `AppIcons.*` 对外 API 名称不变。

- **静态部分代价**：
  - 74 个图标逐一取 Kubai line 1.5 几何、转 `ImageVector`，校验路径解析与 `AppIconsTest`；
  - 重建历史定制（`Star` 实心、`ArrowBack/Forward`、`MoreVert`、`autoMirror`）；
  - 重做 69 项语义表映射与 `docs/design-system.md` §6 图标清单/版本；
  - 42 张主题巡检基线 + Roborazzi 截图基线全量重录（属于后续实现批，本批不做）；
  - 更新关于页开源许可（新增 Kubai MIT 文件/条目），检查 R8/资源无回归。
- **动态部分代价（若要求「动态图标」）**：
  - 没有 Android 包；需把每个图标的 `target/draw` 手工移植成 Compose 动画或 AVD/Lottie；不能批量自动生成；
  - 下标 `Motion` 统一配时（放弃 Kubai 460ms/自绘贝塞尔），处理状态触发、减动降级、RTL、tint、无障碍；
  - 列表/网格中大量同图标需评估每帧路径重算开销，可能只能用 1–3 个图标做动态、其余静态，形成「同库内部分动态部分静态」的新不一致。
- **收益**：视觉刷新；线稿更「圆润现代」；全量后无混搭问题；若只做静态，精致度提升有限且用户需重新适应。
- **风险**：高。全量视觉回归、基线大面积变化、许可证与维护成本、未来 Kubai 更新无版本化同步机制（当前 0.x）。
- **适合**：主控明确要换品牌图标语言，并愿意单独立项、单独视觉验收。**当前不建议。**

### 方案 B：只换关键图标

**范围**：只替换高频、有状态变化、最能体现「动态」的少量图标；其余 60+ 保持 Lucide。

- **候选图标**（按状态转化收益排序）：
  1. `PlayArrow` / `Pause`（播放 ↔ 暂停，最高频）
  2. `Star` / `StarBorder`（收藏切换；注意现有 `Star` 实心例外）
  3. `Download`（下载中/完成；与 Q8 底部细线状态呼应）
  4. `Lock` / `LockOpen`（播放器触控锁定）
  5. 可选：`CheckCircle`（完成/就绪）、`Refresh`（重新扫描）
- **前提**：必须先修改 `docs/design-system.md` §6.1 的「禁止混用其他图标集」为「基准集 + 例外清单」，并逐个确认 16/20/24dp 光学重量与 Lucide 相邻图标无明显粗细跳变。
- **静态部分代价**：4–8 个图标转换 + 视觉对比，工作量小；但混搭风险真实存在（Kubai 线稿转角、圆角、端点与 Lucide 不同，同屏相邻可见差异）。
- **动态部分代价**：同样没有 Android 运行时；推荐**不引入 Lottie/JS**，用 Kubai 静态几何 + Compose 原生状态动效（`Motion` 弹簧 + `alpha`/`rotate`/`trim`/`scale≤1` 或双状态切换），每个图标约 1 段 Compose 动画代码；无需新依赖、无额外 APK 体积。
- **收益**：在关键交互瞬间更有「精致感」，可先在 4 个图标上做浅/深截图对比验证是否真比 Lucide 更协调。
- **风险**：中。混搭观感见仁见智；若验证不满意需回滚，产生两套路径维护成本；若未来再全量替换，仍需做 A 的完整工作。
- **适合**：主控想先小范围试点、愿意接受「例外清单」特批。**可作为 A 之前的小样验证，但不建议直接进入主分支。**

### 方案 C：不换（主推荐）

**范围**：保留 Lucide + `AppIcons` 零依赖体系不变；不引入 Kubai、不引入 Lottie。

- **做法**：
  - 通过 G-18 动效规范提升整体精致度：统一进出场配对、增加大表面时长档、补齐首页/列表/播放器样板屏的平滑过渡；
  - 图标动效只使用 **Compose 原生状态微动效**（若需要）：在现有 `AppIcons` 上做按压 0.98、颜色过渡、状态切换淡入淡出/旋转/缩放 ≤1.0，全部走 `Motion` 弹簧与系统减动门控；
  - 可选把少量「状态切换」图标的动效作为 G-18 实现批的一部分（例如播放/暂停按钮按压反馈、收藏星标切换、下载完成勾选），不换几何、不加依赖。
- **代价**：
  - 不获得 Kubai 的新造型与逐 path 动画；
  - 图标层面可做的动态效果受 Compose 属性动画能力限制，主要是状态反馈而非「物体自己动起来」；
  - 需要克制使用，避免为动而动导致列表/按钮抖动。
- **收益**：零包体增量、零新依赖、零许可/基线风险；保持单一图标集与现有全部门禁绿；把精力集中在用户更能感知的页面转场、弹层、列表与播放器动效上。
- **适合**：当前产品阶段（本地播放器、工具属性强、追求克制顺滑）。**推荐。**

### 4.1 三档对比速览

| 维度 | A 全量替换 | B 只换关键图标 | C 不换（推荐） |
|---|---|---|---|
| 改 74 个图标 | 是 | 否（4–8 个） | 否 |
| 破坏单一图标集 | 否（全量一致） | **是**（需规范例外） | 否 |
| 拿到 Kubai 动画 | 否（需自建移植） | 否（建议 Compose 原生动效） | — |
| 新增依赖/包体 | 静态低；动态/Lottie 中—高 | 静态低；Compose 原生零依赖 | 零 |
| 许可与关于页改动 | 需要 | 需要 | 不需要 |
| 视觉基线重录 | 全量（42 张 + Roborazzi） | 局部 | 无 |
| 主要风险 | 全量视觉回归 + 动态移植成本高 | 混搭不一致 + 例外维护 | 图标观感无变化 |
| 结论 | 不推荐 | 可做限量原型验证 | **主推荐** |

## 5. 若选择 B/C 的图标状态动效最小路径（供 G-18 实现批参考）

若主控同意「保持 Lucide 几何」，但想要用户感知到的「精致动态」，建议把以下 4 类作为 Compose 原生微动效候选（全部使用现有 `AppIcons` + `Motion` 弹簧，零新依赖）：

| 图标/场景 | 触发 | 建议动效 | 时长档 |
|---|---|---|---|
| 播放/暂停按钮 | 点击切换播放状态 | 图标状态切换：alpha 淡换或双向量切换 + 按压 0.98；不做旋转/弹跳 | `micro` 120ms |
| 收藏星标 | 点击收藏/取消 | `Star`/`StarBorder` 透明度与缩放 0.98→1 过渡（禁止放大超过 1.0） | `micro` 120ms |
| 下载/更新完成 | 状态进入完成 | `Download`→`CheckCircle` 状态淡换 + 提示条按 `Enter/Exit` 进出 | `short` 180ms |
| 锁定/解锁 | 锁定确认/解锁 | 锁图标由虚到实的透明度/颜色过渡（现有手势层已有圆环与触觉） | `short` 180ms |

约束：所有动态必须由交互/状态变化触发，不做自动循环；遵循系统「移除动画」；在 16/20dp 小尺寸下不引入逐 path 形变，避免低端机掉帧。

## 6. 风险与未决

- **待拍板**：G-17 选 A / B / C。本文推荐 **C**；若选 B，建议只做 4 个状态图标的浅/深对比原型，验证后再决定是否并入。
- **若未来做 A/B**：必须在独立实现批中完成许可证登记、42 张主题基线 + Roborazzi 基线重录、包体与启动耗时实测；不得在本批文档改动中夹带基线变化。
- **技术前提**：Kubai 当前为 0.x，图标命名与视觉可能随版本变化；若引入，应固定版本并从同一版本批量生成，避免混入不同版本几何。
- **数据口径**：文中站点 1003 基础图标 / 3169 条记录来自 `data/index.json`（2026-12-29）；README 的 5,600+ 为另一统计口径。精确数量以最终固定版本的包内容为准。
