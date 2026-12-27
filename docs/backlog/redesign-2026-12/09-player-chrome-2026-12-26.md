---
meta:
  mode: 播放器 chrome 重排规格（硬性布局模型 + 可量化验收）
  stage: active
  owner: 主控（Alma）定规格与验收；实现流（Claude Code / DeepSeek-Flash）实施
  created: 2026-12-26
  起因: 用户 2026-12-26 13:25–13:29 三张真机截图反馈；A2 / A10 / F-01 / F-08 / F-12 / F-15 / F-17 / F-22 此前标记「已发待确认」，用户实测仍未解决
---

# 播放器 chrome 重排规格（F-36 – F-42）

## 0. 为什么这轮是重排，不是再打补丁

播放器 chrome 已经历 W6a、G1 #45、#46、#48 多轮修补，用户 2026-12-26 实测仍有 7 处硬伤，其中 5 处是此前「已发」的条目。
结论：现有布局是逐轮叠加出来的，没有单一布局模型。**本轮不允许在旧结构上继续加偏移量或条件分支**，必须先把第 2 节的三段式布局模型落成代码，再逐条满足第 3 节。

## 1. 用户原话（2026-12-26，勿改写）

1. 顶部一系列按钮应该放在最上方，而不是视频标题和路径的下方。
2. 视频标题和路径只有在单击屏幕任意位置收起控件时才有一个动画：变小、变淡、移动到屏幕最上方。
3. 顶部按钮里的放大全屏，在放大全屏之后，按钮应该变成缩小的按钮，然后可以点击回到竖屏播放，现在没法回去。
4. 底部的按钮的排列非常难看，排序很不合理，间隔有大有小，位置也很难受。必须优化。不要再居中了，靠左或靠右。
5. 全屏播放状态，屏幕中间的控件位置偏上，不在中间，很不合理。
6. 常驻的视频标题和路径，在收起控件后，位置依然偏低，没有向上退到屏幕最边缘，现在影响视频画面了。
7. 底部的进度条在横屏时，无论是呼出控件时的进度条还是常驻底部的进度条，都往一侧偏。屏幕前置摄像头在左侧时，就靠右偏。而视频是居中的，这就很奇怪。

参考截图（用户真机，v0.11.25）：

- 竖屏呼出：`/Users/liyifan/Library/Application Support/alma/attachments/c3bd191f722c7608/Screenshot_2026-12-26-13-25-06-38_566b50a3bea11d8974ce5fd66679e924.jpg`
- 横屏呼出：`/Users/liyifan/Library/Application Support/alma/attachments/e5f6b6b1d84989b7/Screenshot_2026-12-26-13-28-32-81_566b50a3bea11d8974ce5fd66679e924.jpg`
- 横屏常驻：`/Users/liyifan/Library/Application Support/alma/attachments/873504d6235fa7b6/Screenshot_2026-12-26-13-29-42-46_566b50a3bea11d8974ce5fd66679e924.jpg`

## 2. 布局模型（三段式，横竖屏同构）

### A 顶部层（贴安全区顶边）

- **A1 按钮行**：左 = 返回；右 = 全屏/退出全屏、画中画、设置（三者等间距 8dp）。
- **A2 标题块**（仅呼出态）：大字标题（去扩展名）+ 小字路径，左对齐，位于 A1 **下方**。

### B 画面层

- **B1 传输控件**（上一首 / 快退 / 播放暂停 / 快进 / 下一首）：
  - 横屏：位于**画面可见区域正中**（水平、垂直都居中，容差 ±4dp）。
  - 竖屏：属于底部层（见 C），靠左。

### C 底部层（贴安全区底边）

- **C1 进度条**：左右对称内缩，横跨安全区宽度。
- **C2 时间**：靠左，格式 `30:45 / 32:30`。
- **C3 工具按钮行**：**靠右**，等间距 12dp，顺序 队列 → 倍速 → 定时 → 音量 → 锁定。
- 竖屏时 C 层自上而下：传输组（靠左）→ 进度条 → 时间（靠左）+ 工具组（靠右）。

### 对齐硬规则

| 编号 | 规则 |
|---|---|
| O1 | 所有 chrome 的水平内缩必须**左右对称**：`inset = max(leftInset, rightInset) + 16dp`。禁止按单侧 cutout 内缩。视频画面居中，chrome 必须与它同心。 |
| O2 | 顶部内缩 = 状态栏 inset（横屏 = max(状态栏, cutout 顶)），不加额外 padding。 |
| O3 | 底部内缩 = 导航栏 inset；常驻进度条贴底（距底 ≤ 2dp）。 |
| O4 | 图标统一 24dp 光学网格、1.5dp 线宽；除主播放键外不放大；触控目标 ≥ 48dp。 |
| O5 | 非激活态一律中性色（`overlayText` / `overlayTextPrimary`）；激活态（倍速 ≠ 1.0、定时已设、锁定已开）才用 `appDesignPalette` 的 accent token，禁止硬编码色值。 |
| O6 | 呼出态上下各一条线性渐变遮罩（60% 黑 → 0，高约 96–120dp）。禁止整块黑底或大面积半透明面板（F-18）。 |
| O7 | 同一行内按钮间距必须完全相等；行间用 8 / 12 / 16dp 阶梯，不允许出现看起来不等的空隙。 |

### 主控已拍板的取舍（实现流不必再问）

- **竖屏底部一律靠边，不居中**：传输组靠左、工具组靠右、时间靠左。用户只说「靠左或靠右」，具体侧由主控定；实现时把它做成一个可翻转的常量，后续若用户要换侧只需改一处。
- **横屏传输控件居中**：用户第 5 条明确要求它在画面中间，与竖屏的靠边不冲突（横屏它是画面中部的浮层）。
- **收起与呼出用同一曲线过渡**：用户第 2 条要求收起时必须「变小变淡上移」；呼出时反向过渡，保持 F-08 要求的连贯性。

## 3. 逐条硬性要求与验收判据

### F-36 顶部按钮行必须在最上

- 竖屏与横屏都是 A1 在 A2 之上。
- 当前竖屏是 `Column[标题, 按钮行]`（`stackTitleBelow` 分支），横屏是 `Row[返回, 标题, 按钮]` —— 两处都要改成 A1 → A2。
- **判据**：按钮行 top = 状态栏 inset（±2dp）；标题块 top ≥ 按钮行 bottom。

### F-37 标题/路径的收起动画与常驻位置

- 收起控件时，标题块必须**同时**位移到安全区顶边、缩小、变淡；时长用现有 `Motion.medium`（≈300ms），位移、缩放、透明度同一曲线。
- 常驻态：标题 13sp、路径 11sp；标题 alpha ≈ 0.72、路径 alpha ≈ 0.55；距顶 = 状态栏 inset（+0–4dp），**不得低于安全区顶边 8dp**。
- 常驻态禁止整宽阴影或渐变遮挡画面（F-10），只允许文字自身的极弱阴影。
- 呼出态回到 A2 位置与现有字号（17sp / alpha 1.0 / 0.88）。
- **判据**：常驻态标题 top = 状态栏 inset（±2dp）；标题不进入画面中部。

### F-38 全屏必须能回竖屏

- 图标：竖屏 = 进入全屏；横屏/全屏 = 退出全屏（缩小）。图标与 contentDescription 都必须随状态切换。
- **任何情况下不得隐藏或禁用该按钮**。已知线索：`fullscreenAllowed` 每次用当前窗口尺寸重算，横屏后 `min(w,h) ≥ 600dp` 或进入分屏/PiP 时按钮会消失；`PlayerScreenSessionEffects` 还会把 `requestedOrientation` 重置为 `UNSPECIFIED`。必须查清并从根上改掉：**退出全屏的能力不得依赖「是否允许进入全屏」的判定**。
- 点击全屏态按钮 → `SCREEN_ORIENTATION_SENSOR_PORTRAIT`，回到竖屏且播放不中断。
- **判据**：全屏态存在可点击的「退出全屏」控件；点击后 orientation 回到竖屏（用 `adb shell dumpsys activity` 或 display 佐证）。

### F-39 底部按钮行：靠边、等距、按语义排序

- 工具组靠右；顺序 队列 → 倍速 → 定时 → 音量 → 锁定（锁定是模式开关，误触代价最高，放最外侧）。
- 组内间距统一 12dp；不得居中；宽度不同的元素（倍速胶囊）按固定宽度占位，不许把间距撑开。
- 竖屏传输组靠左，等间距 8dp，主播放键最大。
- **判据**：最右按钮 right = 安全区右边界 − 16dp（±2dp）；相邻按钮间距全部相等（±1dp）；整行无居中。

### F-40 横屏传输控件必须居中

- 当前横屏是 `Alignment.Center`，但实测偏上约 9%。必须查清偏移来源（外层 padding、底部预留、遮罩高度），让传输控件垂直中心 = 画面垂直中心。
- **判据**：横屏呼出态传输控件中心与画面中心差 ≤ 4dp（用 uiautomator bounds 计算）。

### F-41 横屏底部进度条不得偏一侧

- 呼出态与常驻态的进度条、时间、工具行都必须按 O1 左右对称内缩。
- 已知根因方向：底部 chrome 用自定义 layout 按 `max(displayCutout, navigationBars)` **单侧**内缩，而视频 Surface 不消费 inset（整窗居中）→ chrome 与视频不同心。
- **判据**：左右内缩相等（±1dp）；进度条中心 = 屏幕中心（±2dp）。

### F-42 横屏底部工具行压住字幕（主控推断，用户未明说）

- 横屏呼出态工具行与时间直接压在画面字幕上且无遮罩。按 O6 加底部渐变遮罩保证可读。

## 4. 禁止事项

- 不得放宽任何既有断言、阈值、基线数字（`scripts/design-adoption-audit.py --check` 超标时换设计系统 token，不改基线）。
- 不得改动播放器 chrome 以外的界面（本轮只做 chrome；其他屏由审计流处理）。
- 不得引入第二套颜色、间距、图标来源：图标只用 `AppIcons`，间距只用 `AppSpacing` / `AppPlayerLayout`。
- 不得为绕过 F-38 加「再点一次」之类的临时开关；必须写清根因。

## 5. 交付物（缺一视为未完成）

1. 四态截图的**绝对路径**：竖屏呼出、竖屏常驻、横屏呼出、横屏常驻 × 浅色/深色（模拟器真机截图一份 + 更新后的 Roborazzi 基线一份）。
2. 四态的 uiautomator 层级 bounds 报告（markdown 表格：元素 / left / top / right / bottom / 由此算出的判据值），逐条对应第 3 节判据。
3. 三条根因说明：全屏回不去、横屏 chrome 偏一侧、横屏传输控件偏上。
4. 门禁全绿：`scripts/preflight.sh`、`./gradlew :app:testReleaseUnitTest`、有模拟器时 `:app:connectedDebugAndroidTest`。
5. 基线按规则重录：开 PR 前基于最新 main 录一次；冲突时取 main 一侧再本地重录，不手工拼二进制。
6. **不合入、不发版**；开 PR 后把 PR 号与截图路径报给主控。

## 6. 代码线索（侦察结果，仅供参考，以实际代码为准）

- 顶栏：`PlayerTopBarControls.kt`（`TopBarOverlay` / `TopBarTitleBlock` / `TopBarActionButtons`；竖屏 `stackTitleBelow` 分支、横屏单行分支）
- 常驻标题排版：`PlayerPersistentChrome.kt` 的 `resolveAnimatedPlayerTitleTypography`（生产只用到它，`PersistentChromeHost` 在生产已无调用者）
- 底部：`PlayerControls.kt`（`PlayerBottomControlsLive` / `PlayerUtilityButtonRow`，当前是自定义居中 Layout）、`PlayerBottomChrome.kt`（`playerChromeSectionCollapse` / `playerChromeExpansionPaddings`）
- 中间控件：`PlayerCenterControls.kt` + `PlayerScreenControlLayers.kt`（横屏 `Alignment.Center`，竖屏 `BottomCenter + offset`）
- 全屏方向：`PlayerScreenActions.kt`（`canApplyPlayerOrientation` / `resolveFullscreenOrientationRequest`）+ `PlayerChromeLayout.kt` + `PlayerScreenSessionEffects.kt`
- 底部 insets：`PlayerScreenControlLayers.kt` 的 `playerBottomChromeInsets` 自定义 layout
- 测试：`PlayerChromeLayoutTest.kt`、`GoldenScreenshotTest.kt`（`capture_player_landscape_fullscreen_chrome` / `capture_player_persistent_chrome`）

## 7. 追加：底栏收紧成「簇」+ 补齐验收证据（2026-12-26 22:50，用户授权主控拍板）

用户回复原话：「你自己看情况拍板。标准就是让整体更加简洁美观。也可以参考相关软件比如播放器、音视频平台等的播放界面的相关设计。」

### 7.1 为什么要改

v0.11.26 已发的底栏在验收里留下一条观感问题：工具行槽位 48dp + 组内间距 12dp，竖屏整组宽约屏宽 70%，读起来「松散、像中偏右」而不是「贴右的一簇」。主流播放器（VLC / MX Player / Bilibili 底栏）的惯例是 **48dp 槽位、几乎不加额外间距**，图标视觉间距约 24dp。

### 7.2 拍板内容（硬性）

1. **槽位保持 48dp**（触控目标不缩），**组内额外间距收紧**：工具组 `utilityButtonSpacing` 12dp → 4dp；传输组 `centerControlGap` 8dp → 4dp；顶栏右侧三按钮 `actionButtonSpacing` 8dp → 4dp（同一套簇规则）。行与行之间的 `bottomRowGap` 保持 8dp 不变。
2. **倍速胶囊定宽**：按最长文案（4.0×）取固定宽度，1.0× / 1.2× / 4.0× 三态宽度相同（±1dp），不许把整行间距撑开。
3. 竖屏：传输组贴左 16dp、工具组贴右 16dp，两组之间留空即自然分组；横屏：传输组居中、工具组贴右、时间贴左。
4. **不改**：三段式结构、图标尺寸与线宽、颜色规则、渐变遮罩、动画曲线、任何断言阈值。

### 7.3 同时补齐 v0.11.26 / v0.11.27 验收留下的证据缺口（不改行为，只补截图与断言）

1. 激活态三张：倍速 ≠ 1.0、定时已设、锁定已开（O5 的颜色证据）。
2. 常驻 2dp 细条在**纯白 / 高亮帧**与**暗画面**两种背景下的截图（v0.11.27 只覆盖暗画面）。
3. 带**真实底栏遮罩**的合成帧（v0.11.27 的 legacy2 是无 chrome 裸帧）。
4. **退出全屏现场帧**：点击缩小按钮后回到竖屏的界面截图。
5. 进度条覆盖两种以上状态（如 30% 与 85%）。
6. legacy1 / legacy2 的 dark 与 light 目前逐字节相同 —— 确认是否真为同一渲染；若是须说明原因或修正。

### 7.4 追加判据

- 工具组最右按钮 right = 安全区右边界 − 16dp（±2dp）；组内相邻图标中心距 = 52dp（48+4，±1dp）。
- 工具组总宽 ≤ 屏宽 65%（竖屏）/ ≤ 30%（横屏），不再出现「看起来居中偏右」。
  - **2026-12-27 主控拍板**：本条原写「竖屏 ≤ 屏宽 45%（400dp 下 ≤ 180dp）」，与 7.2 第 1 条「5 个工具 × 48dp 槽位」几何互斥（5×48+4×4 = 256dp 即最小宽度，实测 256.76dp = 屏宽 62.41%）。**以 48dp 触控槽位为优先**，判据改写为实测值口径（竖屏 ≤65% / 横屏 ≤30%），并保留「组内中心距 52dp、最右按钮贴安全区右边界 −16dp、偏差 0dp」作为替代硬判据。已发 v0.11.28，实测：竖屏 62.41%、横屏 28.1%。
- 倍速胶囊三态宽度相同（±1dp）。
- 7.3 的六项证据截图齐全，路径回报主控。

### 7.5 验收结论与转后续批次的遗留（2026-12-27）

**已发 v0.11.28**（PR #61 squash `12f2045a`，主控派视觉子代理真实 Read 17 张 PNG + 像素采样后合入）。`git log v0.11.27..v0.11.28` = #61 + docs + `cc943efe` chore(release)；Release 非草稿、含 app-release.apk 5.51MB。

- **拍板②**：常驻 2dp 细条叠纯白帧 1:1 不可见属既有局限（非本轮回退），**转后续批次**，与「白底 + 112dp 遮罩下已播/缓冲仅 1.035:1」合并处理（给未播轨道加深色底或提高缓冲色差）。
- 转后续批次的非阻断观察：
  1. 呼出/常驻进度条绘制内缩不一致（呼出 16dp，常驻实测约 30dp，收起时两端各内缩约 14dp），且 `bounds-report.md` 写「常驻细条左右内缩均 42px」与像素不符（容器 bounds 42..1038，绘出条 79..1000）—— 报告口径需修正。
  2. 激活态纯靠颜色信号（色弱可用性）。
  3. 横屏呼出态白图标压亮画面 2.5–2.6:1，可加强 112dp 遮罩底部不透明度。
  4. 常驻细条右端 8–10px 纯白小方块疑似端帽，需确认是否有意。
  5. 竖屏路径文本「content://media/external/video/media」硬截断无省略号（基线同样存在）。
- 未验证项（如实记录）：倍速胶囊 1.0×/1.2×/4.0× 三态等宽无截图（仅 `PlayerUtilityButtonRowWidthTest` 依据）；legacy1/legacy2 的 dark-light 逐字节相同原因未查；交互/动画/热区静态帧无法验证；AMBER 主题表现；`bounds/*.xml` 原始层级未打开。

### 7.6 后续批次：常驻细条亮画面可见性（2026-12-27）

- 常驻 2dp 细进度条新增 1dp 不透明深色衬底 `ProgressCollapsedBacking`（槽位 6dp，含两端端点圆点 1dp 描边）：纯白与高亮帧可读，暗画面既有对比度不回退，保持已播 > 缓冲 > 未播。
- 单测：`PlayerProgressContrastTest` 覆盖纯白帧与高亮帧（#FFE066）；截图：纯白/高亮/暗帧 × 横屏/竖屏，见 `docs/backlog/redesign-2026-12/player-chrome-bright-2026-12-27/evidence/` 与 `app/src/test/screenshots/`。

### 7.7 P5b 播放器 chrome 观察收尾（2026-12-28）

处理 7.5 / 7.6 验收留下的非阻断观察与 P1 证据缺口，不改三段式结构、图标尺寸与其余 chrome。

- **进度条绘制内缩统一**：呼出与常驻改为同一内缩 `max(16dp, 屏幕底部圆角半径 + 4dp；读不到兜底 16dp)`。旧版外层容器始终保留 16dp 内缩，常驻细条又叠加圆角内缩，导致收起时两端各多内缩约 14dp；P5b 让 `PlayerSeekBar` 在展开与常驻两态使用同一 `trackEndInset`，不再乘展开分数。`bounds-report.md` 的「常驻细条左右内缩均 42px」口径改为容器 / 轨道 / 端点圆环外缘三组实测值（见 `player-chrome-tighten-2026-12-26/bounds-report.md` 竖屏常驻 F-41 / O1 行）。
- **激活态非颜色信号**：倍速 ≠ 1.0、定时已设、锁定已开三种激活态在 `appDesignPalette.accent` 着色之外统一叠加 `accentSoft` 视觉底色块 + 1dp `accent` 描边（图标按钮 40dp 视觉盒经 `AppFocusIconButton(active = true)`，倍速胶囊同款；倍速激活继续以文字标签替代图标）。非激活态保持中性无底色无描边。
- **横屏呼出底栏遮罩加强**：`BottomBarScrimStops` 由 0→60% 线性改为 `0f → 0f`、`0.45f → scrim (60%)`、`1f → scrimDense (88%)`，高度仍为 112dp。纯白帧上底栏工具区对比度写两个口径：保守包围带最坏 **3.23:1**（距底 72dp、含导航栏，逐 dp 扫描距底 24–72dp 的最坏点）与真实字形实测最坏 **7.95:1**（按实际字形像素采样）；前者是保守包围带，后者是字形实测。原 60% 底边约 2.5–2.6:1。逐 dp 断言锁定在 `PlayerOverlayContrastTest`。
- **常驻端点圆点**：右端 8–10px 白色小块即 `SeekBarEndpointMarkerRadius`（2dp 半径）端点圆点，是有意端帽而非进度；旧版填充恒取已播纯白，纯白帧上会被读成「已播到此」。P5b 改为轨道色填充，并先于缓冲/已播段绘制，已播纯白段覆盖处不再显示白点；1dp `ProgressCollapsedBacking` 描边圆环保留，作为中性端帽写入设计规范 §10 与 §1.7。
- **竖屏路径省略号**：`PlayerTitleHeader` 主行与路径行均显式 `maxLines = 1`、`softWrap = false`、`overflow = TextOverflow.Ellipsis`；证据图以超长路径验证单行「…」截断。说明：旧现场截图中的 `content://media/external/video/media` 是 `externalMediaDirectory` 去掉文件名段后的完整外部媒体目录，并非硬截断。
- **中灰帧证据与断言**：`SubtitlePreviewBackground #5E5953` 上实测衬底对画面 2.70:1（最亮可辨元素，旧未播轨道 2.41 降为 1.32）、缓冲段 4.76:1（旧 5.36）。新增中灰证据图（w800dp / w400dp）与 `PlayerProgressContrastTest` 中灰断言：衬底 ≥2.5、未播对画面 ≥1.3、缓冲对画面 ≥4.5、轨道/缓冲/已播对 1dp 衬底 ≥3 且保持已播 > 缓冲 > 未播；纯白/高亮帧既有 ≥3 阈值不变。设计规范 §1.7 与 3.18 的对比度口径改写为「对 1dp 衬底不低于 3:1，对画面由衬底勾边保证可见」。
- **展开态槽位对照**：P4 把常驻槽位由 2dp 升至 6dp 只影响常驻态；展开态槽位插值终值恒为 48dp `TouchTarget`（与旧 2dp 常驻槽位无关），工具行在展开态位置不变。新增浅/深展开态证据图（含超长路径省略号与定时激活非颜色信号）及 `PlayerChromePolishTest` 几何断言。
- **亮底证据图性质与范围**：P4 的 6 张亮底图是 Roborazzi 合成色块（只画进度条，无顶栏/底栏遮罩），不能当作全屏 chrome 证据。P4 重录 6 张全屏 golden 与重录前逐像素比对：变化落在底部进度条 12 行槽位带内，实际变化 8 行（w800dp xhdpi 下 6dp 槽位 = 12px，槽位带行 788–799，实际变化 790–797；w400dp 槽位带行 1588–1599，实际变化 1590–1597），顶栏与圆角区 0 像素变化。
- **P1 证据缺口**：legacy2 真实底栏遮罩合成帧由 P4 `PlayerChromeEvidenceScreenshotTest` 的 30% / 85% 白帧真实遮罩合成图补齐；legacy1/legacy2 dark 与 light 逐字节相同的原因（覆盖层独立于浅深主题）已在 `player-chrome-tighten-2026-12-26/bounds-report.md` 记录并复算 SHA-1 指纹一致（ca3a4e7d… / 376f3832… / 05b9cf86…）；U-01 / U-03 / U-12 截图已从最新 main golden 基线重出（`p1-ui-fixes-2026-12-26/screenshots/`）；进度状态由 30% 与 85% 两态真实遮罩合成帧覆盖。

交付证据与逐条绝对路径见 `docs/backlog/redesign-2026-12/player-chrome-polish-2026-12-28/README.md`。
