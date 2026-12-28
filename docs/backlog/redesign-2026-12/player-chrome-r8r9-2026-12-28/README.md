---
meta:
  mode: 播放器 chrome R8/R9 修正交付说明与逐像素实测
  branch: redesign/player-chrome-r8r9
  base: origin/main 92efbb1a
  created: 2026-12-28
---

# 播放器 chrome R8/R9 修正（v0.11.38 真机反馈）

依据：`docs/backlog/redesign-2026-12/12-player-chrome-fix-2026-12-28.md` 第 7 节（R8、R9）。不回退 R1–R6，不恢复端帽，不加衬底、描边或外框，不改播放器 chrome 以外界面。

## 1. 改动摘要

- **R8 竖屏传输组居中**：`PlayerChromeEdge` 扩展 `Center`；`PLAYER_PORTRAIT_TRANSPORT_EDGE = PlayerChromeEdge.Center`；新增 `PLAYER_PORTRAIT_TIME_EDGE = PlayerChromeEdge.Start` 使时间恒靠左，不随传输组对齐侧漂移；`PLAYER_PORTRAIT_TOOL_EDGE` 在传输组居中时仍为 `End`（工具组恒靠右）；`BottomPortraitTransportSection` 以 `when` 映射 `Start/Center/End → CenterStart/Center/CenterEnd`；横屏传输组仍居中于画面层，未改动。
- **R9 常驻进度条避开屏幕底部圆角**：新增 `PlayerChromeCornerInsets.kt`：
  - `resolveCollapsedPlayerProgressHorizontalInset(contentInset, screenCornerRadius)` = `max(contentInset, screenCornerRadius + 2dp)`；API < 31 或读数缺失（null）回退固定 32dp 安全内缩；
  - API 31+ 经 `View.rootWindowInsets` 调 `WindowInsets.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_LEFT / POSITION_BOTTOM_RIGHT)` 取左右下角较大值换算 dp，`LaunchedEffect + OnGlobalLayoutListener` 在首帧与布局变化时刷新；
  - `PlayerControls` 在进度条外层使用 `Modifier.playerChromeProgressHorizontalInset(expansion, contentInset, collapsedInset)`，按现有 `Motion.medium` spring 展开分数 `0→1` 从常驻圆角内缩连续插值到内容盒内缩，收起/展开不硬切；展开态最终值仍等于内容盒内缩（R1 不回退）；`PlayerSeekBar` 内部仍从 0 铺到 width，不做额外绘制内缩；
  - 斜率值收口为设计系统 token：`AppPlayerLayout.collapsedProgressCornerGap = 2dp`、`AppPlayerLayout.collapsedProgressFallbackInset = 32dp`。
- **行为保持**：常驻细条 2dp 贴底、无衬底/描边/外框/端帽（R3）、展开与常驻同色（R4）、工具激活态只改颜色（R5）、进度条/时间/工具与内容盒同缘（R1）、常驻不显示标题路径（R2）均未改动。

## 2. 四态截图（绝对路径，浅/深各 8 张）

截图由 `PlayerChromeFixScreenshotTest`（Roborazzi + Robolectric，xhdpi，2px = 1dp）渲染真实三段式 chrome 组件生成；测试舞台通过 `LocalPlayerScreenCornerRadius provides PlayerScreenCornerRadiusSource.Fixed(24.dp)` 注入屏幕圆角 24dp，用于覆盖 R9 设备圆角场景（Robolectric 无真实圆角读数）。

- 竖屏呼出 浅色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/player-chrome-r8r9/docs/backlog/redesign-2026-12/player-chrome-r8r9-2026-12-28/evidence/player_chrome_fix_portrait_expanded_light.png`
- 竖屏呼出 深色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/player-chrome-r8r9/docs/backlog/redesign-2026-12/player-chrome-r8r9-2026-12-28/evidence/player_chrome_fix_portrait_expanded_dark.png`
- 竖屏常驻 浅色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/player-chrome-r8r9/docs/backlog/redesign-2026-12/player-chrome-r8r9-2026-12-28/evidence/player_chrome_fix_portrait_collapsed_light.png`
- 竖屏常驻 深色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/player-chrome-r8r9/docs/backlog/redesign-2026-12/player-chrome-r8r9-2026-12-28/evidence/player_chrome_fix_portrait_collapsed_dark.png`
- 横屏呼出 浅色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/player-chrome-r8r9/docs/backlog/redesign-2026-12/player-chrome-r8r9-2026-12-28/evidence/player_chrome_fix_landscape_expanded_light.png`
- 横屏呼出 深色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/player-chrome-r8r9/docs/backlog/redesign-2026-12/player-chrome-r8r9-2026-12-28/evidence/player_chrome_fix_landscape_expanded_dark.png`
- 横屏常驻 浅色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/player-chrome-r8r9/docs/backlog/redesign-2026-12/player-chrome-r8r9-2026-12-28/evidence/player_chrome_fix_landscape_collapsed_light.png`
- 横屏常驻 深色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/player-chrome-r8r9/docs/backlog/redesign-2026-12/player-chrome-r8r9-2026-12-28/evidence/player_chrome_fix_landscape_collapsed_dark.png`

同一组基线文件位于 `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/player-chrome-r8r9/app/src/test/screenshots/player_chrome_fix_*.png`。

## 3. 量测方式

1. `magick <png> <ppm>` 转 P6 PPM；
2. Python 逐行扫描非背景像素（RGB 任一通道 > 2，背景为 (0,0,0)），求每行左右边界并合并连续行；
3. 截图尺寸：竖屏 800×1600 px = 400×800 dp（xhdpi，2px/dp）；横屏 1600×800 px = 800×400 dp；
4. 坐标为 0 起始像素，区间含端点；换算 dp = px ÷ 2；屏幕中心竖屏 x=400px（200dp），横屏 x=800px（400dp）。
5. 浅色与深色截图的元素边界逐组一致（已比对，8 张两两相同），下表合并列出示意，括号内为浅/深主色。

## 4. 逐项实测表

### 4.1 竖屏呼出（800×1600 px / 400×800 dp）

| 元素 | 实测 px | 换算 dp | 判据 | 与判据差值 |
|---|---|---|---|---|
| 顶栏按钮行 | x 60..739，y 26..69 | x 30.0..369.5，y 13.0..34.5 | 顶栏槽位内容盒 16..384dp | 可见像素在内容盒内；槽位左右边距 16dp ✓ |
| 标题主行 | x 33..202，y 120..154 | x 16.5..101.0，y 60.0..77.0 | 左缘=内容盒左缘 16dp（±1dp） | 可见字形 +0.5dp（字面留白）✓ |
| 标题路径行 | x 35..426，y 177..205 | x 17.5..213.0，y 88.5..102.5 | 左缘=内容盒左缘 16dp（±1dp） | 可见字形 +1.5dp（字面留白；布局盒 16dp）✓ |
| **传输组（上一首/快退/播放暂停/快进/下一首）** | x 144..655，y 1226..1294 | x 72.0..327.5，y 613.0..647.0；组宽 256dp | 组中心 = 屏幕中心 200dp（±1dp） | 中心 399.5px=199.75dp，**差 0.25dp** ✓ |
| 展开态进度条轨道 | x 32..767，y 1390..1413 | x 16.0..384.0，y 695.0..706.5；轨宽 368dp | 左右缘=内容盒 16dp / 384dp（±1dp） | 0dp ✓ |
| 时间行 | x 33..194，y 1463..1483 | x 16.5..97.0，y 731.5..741.5 | 左缘=内容盒左缘 16dp（±1dp） | 可见字形 +0.5dp ✓ |
| 工具组可见像素 | x 289..732，y 1536..1567 | x 144.5..366.0，y 768.0..783.5 | 最右槽位右缘=内容盒右缘 384dp（±1dp） | 槽位右缘 768px=384dp，**差 0dp**；可见图标距槽位边 18dp 为 48dp 槽位内图标留白 ✓ |
| 工具组（布局推导） | 5×48dp 槽位 + 4×4dp 间距 = 256dp；起点 x=256px | x 128..384dp | 靠右、顺序不变 | 右缘 384dp 贴内容盒 ✓ |

### 4.2 竖屏常驻（800×1600 px / 400×800 dp）

| 元素 | 实测 px | 换算 dp | 判据 | 与判据差值 |
|---|---|---|---|---|
| 常驻进度条 | x 52..747，y 1596..1599 | x 26.0..374.0（宽 348dp），y 798.0..800.0（高 2dp） | 左右内缩 = max(16, 24+2)=26dp；底边=屏幕底 800dp（±1dp） | 左右各 52px=26dp，**差 0dp**；底边 800dp，差 0dp ✓ |
| 衬底/描边/外框/端帽 | 仅 y=1596..1599 四行非黑像素，x 52..747 连续轨道 | — | 上下无更亮/更暗外框像素，两端无圆点 | 0 额外像素 ✓ |
| 颜色 | x52..471 强调色填充；x472..747 中性灰轨道（浅 #B05008 / 深 #F07A2E 填充，轨道 #808080 60%） | — | R4 与展开同色 | 与 `PlayerProgressContrastTest` 一致 ✓ |
| 圆角裁切复核 | 24dp 圆角矩形遮罩（R=48px）下非背景像素越界数 = 0 | — | 常驻条像素不得落在可见区域外 | 0 颗越界 ✓（旧 16dp 内缩在 x=32/767 会越界 28 颗） |

### 4.3 横屏呼出（1600×800 px / 800×400 dp）

| 元素 | 实测 px | 换算 dp | 判据 | 与判据差值 |
|---|---|---|---|---|
| 传输组（画面层居中） | x 496..1103，y 368..436 | x 248.0..551.5，y 184.0..218.0 | 横屏不变：画面中心 400dp | 中心 799.5px=399.75dp，差 0.25dp ✓（与修复前一致） |
| 展开态进度条轨道 | x 32..1567，y 636..659 | x 16.0..784.0，y 318.0..329.5；轨宽 768dp | 左右缘=内容盒 16dp / 784dp | 0dp ✓（截图舞台无 cutout，横屏内容盒 16dp；真机 cutout 内容盒 = max(cutout,nav)+16dp） |
| 时间行 | x 33..194，y 736..767 | x 16.5..97.0，y 368.0..383.5 | 左缘=内容盒左缘 16dp | 可见字形 +0.5dp ✓ |
| 工具组可见像素 | x 1189..1532，y 736..767 | x 594.5..766.0，y 368.0..383.5 | 最右槽位右缘=内容盒右缘 784dp | 槽位右缘 1568px=784dp，**差 0dp** ✓ |

### 4.4 横屏常驻（1600×800 px / 800×400 dp）

| 元素 | 实测 px | 换算 dp | 判据 | 与判据差值 |
|---|---|---|---|---|
| 常驻进度条 | x 52..1547，y 796..799 | x 26.0..774.0（宽 748dp），y 398.0..400.0（高 2dp） | 截图舞台内容盒 16dp + 注入圆角 24dp → max(16, 26)=26dp；真机横屏内容盒 ≈57dp > 26dp 时保持 57dp 不变；底边=400dp | 左右 26dp，差 0dp；底边差 0dp ✓ |
| 圆角裁切复核 | R=48px 遮罩下非背景像素越界数 = 0 | — | 不得被圆角裁切 | 0 颗越界 ✓ |

## 5. R8 组中心与屏幕中心差值

- **竖屏呼出**：传输组可见像素 x=144..655px → 组中心 `(144+655)/2 = 399.5px`；屏幕中心 `800/2 = 400px`；**差值 0.5px = 0.25dp ≤ 1dp ✓**（修复前主控实测组中心 339px vs 368.5px，左偏 14.5dp）。
- **横屏呼出**：传输组可见像素 x=496..1103px → 组中心 `799.5px`；屏幕中心 `800px`；差值 0.5px = 0.25dp ✓（未回退）。
- 工具组最右槽位右缘 768px（竖屏）/1568px（横屏）= 内容盒右缘 384dp / 784dp，差 0dp；时间左缘字形 16.5dp、展开进度条 16..384dp / 16..784dp，R1 未回退。

## 6. R9 内缩取值与来源

| 场景 | 取值 | 来源 |
|---|---|---|
| 竖屏截图常驻 | 26dp | 截图舞台 `LocalPlayerScreenCornerRadius = Fixed(24dp)`（模拟设备圆角 24dp），规则 `max(16, 24+2)=26dp` |
| 横屏截图常驻 | 26dp | 同上（截图舞台无 cutout，内容盒 16dp） |
| 生产 API 31+ | `max(内容盒内缩, 平台圆角半径 + 2dp)` | `rememberPlayerScreenCornerRadiusDp` → `readPlayerScreenCornerRadiusDp(view.rootWindowInsets, density)`：`WindowInsets.getRoundedCorner(POSITION_BOTTOM_LEFT)` 与 `POSITION_BOTTOM_RIGHT` 取 radius 较大值 px → dp；insets 未就绪时视为读不到 |
| 生产 API < 31 | `max(内容盒内缩, 32dp)`（竖屏 32dp；横屏内容盒更大时保持内容盒值） | 平台无 `getRoundedCorner`，`readPlayerScreenCornerRadiusDp` 返回 null，规则回退 `PLAYER_COLLAPSED_PROGRESS_FALLBACK_INSET = 32dp` |
| 展开态 | 内容盒内缩（竖屏 16dp；横屏 max(cutout,nav)+16dp） | `playerChromeProgressHorizontalInset` 在 expansion=1 时取 `contentInset = horizontalPadding`，不受圆角影响 |

注：模拟器/无圆角屏上平台读数 radius=0 → `max(内容盒, 0+2)` 保持内容盒内缩，不额外内缩；真机切角屏按实际底部圆角半径 + 2dp 内缩。

## 7. 圆角裁切验证方法

1. 取常驻态四张截图（竖/横 × 浅/深），按 `PlayerChromeFixScreenshotTest` 注入的设备圆角半径 24dp（xhdpi = 48px）建立圆角矩形可见区遮罩：像素中心若落入四个角圆角方形区域，则判定 `dx² + dy² ≤ R²` 为可见，否则为被系统圆角裁切区。
2. 对截图中所有非背景像素（RGB 任一 >2）逐颗检查是否都在可见区内：**8 张截图越界像素均为 0**。
3. 对照实验：把同一遮罩套在旧内容盒内缩 16dp（32px）的轨道两端像素上，竖屏/横屏各有 28 颗像素落在可见区外（如左侧 x=32、y=1597/1598 8 颗），证明旧值确实会被圆角裁切，新值 26dp 已完全避开。
4. 截图舞台注入 24dp 的原因：Robolectric 顶点绘制无设备物理圆角，注入固定半径以复现真机圆角几何；生产平台读数路径与 API < 31 回退由 `PlayerChromeCornerInsets.kt` 源码门禁与纯规则单测覆盖。

## 8. 新增/更新单测

- `PlayerPersistentChromeAdaptationTest.r9CollapsedProgressInsetRespectsScreenCornerRadiusWithApiFallback`：
  - `contentInset=16dp + cornerRadius=24dp → 26dp`
  - `contentInset=16dp + cornerRadius=8dp → 16dp`
  - `contentInset=16dp + cornerRadius=null（API < 31）→ 32dp`
  - 补充横屏 `contentInset=57dp + cornerRadius=24dp → 57dp` 不收缩；
  - 源码门禁：平台读数 `getRoundedCorner(BOTTOM_LEFT/RIGHT)` 取较大值、`Build.VERSION_CODES.S` 守卫、token 值 2dp/32dp、`playerChromeProgressHorizontalInset` 使用 `expansion` 与 `rememberPlayerScreenCornerRadiusDp()`。
- `r6r8PortraitTransportAlignmentIsCenteredAndTimeToolsStayPinned`：传输组常量 `Center → Alignment.Center`、时间常量 `Start → Alignment.Start`、工具组 `End`、横屏策略保持。
- `PlayerChromeLayoutTest`、`PlayerChromePolishTest`、`PlayerPersistentChromeAdaptationTest.r1*` 同步更新为“展开态与内容盒同缘 + 常驻态圆角安全内缩”，未放宽既有断言。

## 9. 基线重录与门禁

- 受 R8 影响重录的 Roborazzi 基线：`player_chrome_fix_portrait_{expanded,collapsed}_{light,dark}.png`、`player_chrome_fix_landscape_collapsed_{light,dark}.png`、`player_video_controls_w{400,600,840}dp_font{1.0,1.5}.png`、`player_video_expanded_{light,dark}_w400dp.png`、`player_video_unlocked_{light,dark}_w400dp.png`（`player_chrome_fix_landscape_expanded_*` 与 `player_video_persistent_*` 逐字节未变）。
- 门禁：`scripts/preflight.sh` 通过；`./gradlew :app:detekt :app:ktlintCheck` 通过；`./gradlew :app:testReleaseUnitTest` 通过；`./gradlew :app:verifyRoborazziDebug` 通过；`./gradlew :app:connectedDebugAndroidTest` 通过（medium_phone AVD，130 tests，0 failed）。
