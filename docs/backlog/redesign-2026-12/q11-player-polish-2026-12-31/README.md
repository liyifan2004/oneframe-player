---
meta:
  mode: Q11 播放器打磨批次（G-30–G-33）交付说明
  branch: redesign/q11-player-polish
  created: 2026-12-31
---

# Q11 播放器打磨批次交付说明

依据：`docs/backlog/redesign-2026-12/15-feedback-2026-12-30.md`（G-30–G-33）与 `13-feedback-2026-12-28.md` 第 0 节纪律。只改播放器顶部/底部控制层、手势进度撤销入口与遮罩渐变，不改其它屏。

## 1. 根因与修法

- **G-30 手势改变进度后的撤销入口**
  1. 根因：逐秒位移、双击累加与横向拖动直接调用 `seekByGesture`/`player.seekTo` 改进度，结束后无回退入口，误操作只能手动拖回。
  2. 新增 `ui/player/PlayerSeekUndo.kt`：`SeekUndoRecorder` 记录三类手势的起始进度（逐秒位移 `StepSeekEnter`、双击累加首次 `SeekBy`、拖动 `DragSeekStart`），手势结束时（`StepSeekExit`/离开累加相位/`DragSeekCommit`）输出撤销起点；`shouldOfferSeekUndo` 确保位置未变化不提供撤销。
  3. `PlayerGestureHost` 新增 `onSeekUndoOffer` 回调并按相位接入记录器；`PlayerScreenLayout` 以普通状态持有 `PlayerSeekUndoOffer(previousPositionMs, revision)`，换条目清空；`PlayerScreenActions` 新增 `undoGestureSeek` 回到手势前进度且不弹旧快退/快进 HUD。
  4. `PlayerSeekUndoHost` 在底栏右上方显示既有共享组件 `AppHudPill`「撤销」胶囊（`AppIcons.RotateCcw` + 资源文案 `player_seek_undo` / `player_seek_undo_hint`，中英齐全）；`InteractionTiming.SeekUndoVisibleMs = 4000ms` 无操作自动消失（3–5 秒窗口），点击后立即收起并回调；手势进度相位（含气泡）、弹层、锁定、终态、错误、PiP 下隐藏。
  5. 定位纯规则 `resolveSeekUndoBottomOffsetPx`：展开底栏时抬到底栏上沿上方 8dp，收起/常驻态高于底部安全区 8dp；视频经 `PlayerVideoBottomControlsLayer` 实测高度，音频经 `PlayerScreenAudioLayer` 包一层 `onSizeChanged` 把底栏内容高度写回共享 `BottomControlsHeightHolder` 并计入底部安全区。撤销入口右缘对齐内容盒右缘，不覆盖常驻细进度条/展开底栏/手势气泡。
- **G-31 收起控件时顶部元素向上位移淡出**
  1. 根因：顶栏退出使用 `slideOutVertically { exitOffsetPx }`（正值 4dp 向下）+ `fadeOut`，位移极小接近原地消失，与底部控制层向下收拢方向相反且不对称。
  2. 抽出 `PlayerTopBarVisibilityHost`（`PlayerOverlays.kt`）：进入 `fadeIn(Enter.spec) + slideInVertically(shortSpring) { -it }` 自上方整层高度滑入，退出 `fadeOut(Exit.spec) + slideOutVertically(microSpring) { -it }` 向上整层高度滑出；`PlayerTopBarOverlay` 改为使用该容器。顶部按钮行、标题与路径、顶部渐变遮罩作为同一层一起向上移出。
  3. 竖屏传输组在收起过程中不再瞬间移除：`PlayerBottomChrome.shouldShowPortraitTransportSection(chromeControlsVisible, expanded, transportVisible)` 让控件收起（expanded=false）时保留到展开分数归零随底栏一起向下位移淡出，而弹层/拖动等临时隐藏（expanded=true 且 transportVisible=false）仍立即移除。
- **G-32 顶部阴影不自然 / 底部按钮与标题路径多余阴影**
  1. 根因：顶部 144dp 遮罩色标为 `scrimStrong(78%) → 中点(50%) scrim(60%) → 0`，上半段几乎保持 60–78% 深色平台、下半段才快速归零，在画面上读作一块深色阴影；底部遮罩 45% 高度才到 60% 后陡增到 88%，同样呈阴影带观感；控件本身并无投影，但遮罩曲线与过重平台让顶部按钮、标题/路径与底部按钮看似带阴影。
  2. `MediaOverlayTokens.TopBarScrimStops` 改为 `0 → scrimStrong(78%)`、`30% → scrim(60%)`、`60% → scrimSoft(40%)`、`100% → 0`（近线性连续回落）；`BottomBarScrimStops` 改为 `0 → 0`、`22% → scrimSoft(40%)`、`42% → scrim(60%)`、`100% → scrimDense(88%)`（上沿平滑起步）；纯白帧对比度门禁现为顶栏最低 3.13:1、底栏最低 3.93:1（均 ≥3:1）。遮罩仍只在视频播放页用于保证控件可读性（`withScrim = isVideo` / 仅视频底栏层），音频页不使用。
  3. 门禁：`Q11PlayerPolishTest` 断言 `PlayerTopBarControls.kt`/`PlayerControls.kt`/`PlayerBottomChrome.kt` 不含 `.shadow(`、`TextShadow`、`Shadow(`、`dropShadow`、`shadowElevation`、`.elevation(`；`Q11PlayerPolishPixelTest` 逐行核对渐变色标与标题/按钮周围无阴影像素。
- **G-33 横屏顶部标题与路径同按钮一行**
  1. 根因：顶栏固定为 A1 按钮行 + A2 标题块两行结构，横屏下 A2 另起一行占 24dp，高度预算 80dp。
  2. `TopBarOverlay` 在横屏（`orientation == Landscape` 且 `showTitle`）改为单行 `Row`：左 `TopBarBackButton`、中间 `weight(1f)` 标题容器（`TopBarTitleBlock(singleLine = true)`：标题 `widthIn(max = 62% 容器宽)`、路径 `weight(1f)` 占剩余宽度，皆 `maxLines=1` 省略）、右 `TopBarActionButtons` 靠右，整行 `height(IconButtonSize) = 48dp` 垂直居中，互不重叠；竖屏保持 A1+A2 两行。窄/长标题时标题先省略，路径仍保留可见宽度并省略。
  3. `resolvePlayerCalloutHeights` 横屏顶部由 80dp 收紧为 48dp（合计 176→144dp）；移除无引用的 `AppPlayerLayout.landscapeCompactTitleHeight`。

## 2. 验收截图（绝对路径）

G-30 手势后撤销入口（出现与消失前后，收起常驻细条 + 展开底栏 × 浅/深）：
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q11-player-polish/app/src/test/screenshots/q11_g30_undo_collapsed_visible_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q11-player-polish/app/src/test/screenshots/q11_g30_undo_collapsed_visible_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q11-player-polish/app/src/test/screenshots/q11_g30_undo_collapsed_dismissed_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q11-player-polish/app/src/test/screenshots/q11_g30_undo_collapsed_dismissed_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q11-player-polish/app/src/test/screenshots/q11_g30_undo_expanded_visible_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q11-player-polish/app/src/test/screenshots/q11_g30_undo_expanded_visible_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q11-player-polish/app/src/test/screenshots/q11_g30_undo_expanded_dismissed_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q11-player-polish/app/src/test/screenshots/q11_g30_undo_expanded_dismissed_dark_w400dp.png`

G-31 收起控件逐帧（静止 / 起始 / 32ms / 64ms / 96ms / 隐藏 × 浅/深）：
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q11-player-polish/app/src/test/screenshots/q11_g31_collapse_frame0_rest_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q11-player-polish/app/src/test/screenshots/q11_g31_collapse_frame0_rest_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q11-player-polish/app/src/test/screenshots/q11_g31_collapse_frame1_start_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q11-player-polish/app/src/test/screenshots/q11_g31_collapse_frame1_start_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q11-player-polish/app/src/test/screenshots/q11_g31_collapse_frame2_t032_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q11-player-polish/app/src/test/screenshots/q11_g31_collapse_frame2_t032_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q11-player-polish/app/src/test/screenshots/q11_g31_collapse_frame3_t064_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q11-player-polish/app/src/test/screenshots/q11_g31_collapse_frame3_t064_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q11-player-polish/app/src/test/screenshots/q11_g31_collapse_frame4_t096_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q11-player-polish/app/src/test/screenshots/q11_g31_collapse_frame4_t096_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q11-player-polish/app/src/test/screenshots/q11_g31_collapse_frame5_hidden_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q11-player-polish/app/src/test/screenshots/q11_g31_collapse_frame5_hidden_dark_w400dp.png`

G-32 顶部与底部遮罩对照（顶部遮罩、无标题参照、底部遮罩 × 浅/深）：
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q11-player-polish/app/src/test/screenshots/q11_g32_top_mask_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q11-player-polish/app/src/test/screenshots/q11_g32_top_mask_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q11-player-polish/app/src/test/screenshots/q11_g32_top_no_title_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q11-player-polish/app/src/test/screenshots/q11_g32_top_no_title_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q11-player-polish/app/src/test/screenshots/q11_g32_bottom_mask_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q11-player-polish/app/src/test/screenshots/q11_g32_bottom_mask_dark_w400dp.png`

G-33 横屏一行顶部（常规标题与超长标题 × 浅/深）：
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q11-player-polish/app/src/test/screenshots/q11_g33_landscape_top_row_light_w800dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q11-player-polish/app/src/test/screenshots/q11_g33_landscape_top_row_dark_w800dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q11-player-polish/app/src/test/screenshots/q11_g33_landscape_top_long_light_w800dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q11-player-polish/app/src/test/screenshots/q11_g33_landscape_top_long_dark_w800dp.png`

证据测试：`app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q11RedesignScreenshotTest.kt`（Roborazzi record/verify，q11_* 共 30 张）与 `app/src/test/java/com/liyifan/oneframe/ui/player/Q11PlayerPolishTest.kt`（7 个纯规则/Compose/源码门禁用例）、`app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q11PlayerPolishPixelTest.kt`（5 个像素实测门禁，普通单测执行）。

## 3. 逐项实测（xhdpi，2px = 1dp）

完整表与相对边界见 `bounds-report.md`，红线自检见 `redline-self-check.md`。摘要：
- **G-30**：收起态撤销入口差异 bbox (620,1501)..(767,1570)（视觉 148×70px = 74×35dp），右缘对齐内容盒右缘 768px 差 **0px**；视觉底边 1570px 与常驻细条上沿 1596px 差 **26px=13dp**（触点盒差 12px=6dp）。展开态 bbox (620,1133)..(767,1202)，视觉底边 1202px 与竖屏传输组上沿 1232px 差 **30px=15dp**；Compose 语义 bounds 测得触点底边与传输组上沿差 **8.0dp**。点击撤销回调手势前位置 320000ms；4000ms 超时只回调一次并消失。
- **G-31**：逐帧顶部标题/路径亮像素 y 121..205 → t=32ms 90..174（**向上 31px=15.5dp**）→ t=64ms 0..61（下缘再上移 144px）；底部锁定图标中心 1551.5 → t=32ms 1556.5（**向下 5px**）→ t=64ms 1580.5（**向下 29px=14.5dp**）；底部传输组 t=64ms 下移 95px；t=96ms 无亮像素，隐藏帧整帧与底色差异像素 0。同一 t=32ms 帧顶部上移与底部下移同时反向发生。
- **G-32**：顶部 288px 与底部 224px 遮罩逐行与 `TopBarScrimStops`/`BottomBarScrimStops` 解析值最大差 ≤1/255，横向左右一致，无相邻行跳变 >2，遮罩外恢复底色 (94,89,83)；标题/路径与无标题参照差异 6966px（bbox 33..426 × 120..205），外围 2–4px 环 6475px 最大通道差 **0**；底部 5 个工具按钮周边 56 个采样点与理论渐变最大差 **1**（容差 4）；顶/底按钮与标题周边抽样点最大差 ≤2。
- **G-33**：横屏 800×400dp 顶部亮像素带 y=27..68px（高 42px=21dp），第二行区域 100..287px 亮像素 0；返回 x 60..98、标题路径 x 145..715（长标题 145..1340）、按钮组 x 1397..1538；返回→标题间隙 47px、标题路径→按钮组间隙 682px（长标题 57px），无重叠；Compose 语义 bounds 测得整行高 48.0dp、返回/标题/路径/按钮中心 y 与行中心差 ≤1dp、容器右缘 ≤ 按钮组左缘。`resolvePlayerCalloutHeights` 横屏顶部 48dp、合计 144dp。

## 4. 行为与结构验证

- `Q11PlayerPolishTest`：7 个用例。G-30 `SeekUndoRecorder` 三类手势起点/结束回调与重置、`shouldOfferSeekUndo`/4 秒窗口/`resolveSeekUndoBottomOffsetPx`/`shouldShowPortraitTransportSection` 纯规则、撤销入口点击回到手势前位置并收起、3800ms 仍可见→4000ms 自动消失只一次、收起态高于常驻细条且展开态与传输组 8dp 间隙、G-31 顶部整层高度向上滑出与进入方向源码门禁、G-32 4 色标近线性曲线与无阴影源码门禁、G-33 横屏长标题 62% 上限与路径保留且不与按钮重叠。
- `Q11PlayerPolishPixelTest`：5 个用例（G-30 差异边界与常驻/展开底栏相对边界、G-31 逐帧位移与隐藏帧纯底色、G-32 顶部/底部渐变逐行对照与无阴影环、G-33 横屏单行亮像素带与不重叠）。
- 既有测试适配（设计变更后等强或更强，未放宽阈值）：`Q3PlayerCompactTest`（横屏预算 48/144dp 与同行居中/不重叠/48dp 整行断言）、`GoldenScreenshotTest`/`PlayerChromeEvidenceScreenshotTest`/`PlayerChromeFixScreenshotTest`/`Q3PlayerCompactScreenshotTest`/`Q4GestureHudScreenshotTest` 受遮罩渐变与横屏一行影响的 25 张既有基线按最新 main 重录；`PlayerOverlayContrastTest`、`MediaOverlayTokensGateTest`、`PlayerChromeLayoutTest`、`PlayerChromePolishTest`、`PlayerResidualCleanupTest`、`PlayerFifteenthRoundStructureTest`、`PlayerRegressionsA1ToA4Test` 等既有门禁全部保持通过。
- detekt 基线仅对 4 条既有函数签名（`PlayerGestureHost`×3、`PlayerAudioLayer`×1）重键，条目数不变；新增问题（`PlayerSeekUndoHost` 参数、`PlayerBottomControlsLive` 复杂度、测试方法长度/嵌套）全部改代码消除。

## 5. 门禁结果

- `scripts/preflight.sh`：通过（docs-gate、design-adoption-audit、脚本单测、ux-static-audit、商店素材、版本一致性、`testDebugUnitTest` 3519 tests 0 failed、`lintDebug`）。
- `./gradlew :app:testReleaseUnitTest`：通过。
- `./gradlew :app:verifyRoborazziDebug`：通过（Q11 新增 30 张；受影响 25 张既有基线重录后全部校验通过）。
- `./gradlew :app:ktlintCheck :app:detekt`：通过。
- `./gradlew :app:connectedDebugAndroidTest`：通过（q10_api34 AVD / emulator-5554：Finished 138 tests，1 skipped 既有 PlayerTransitionEvidenceTest，0 failed）

## 6. 改动文件清单

主源码：
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerSeekUndo.kt`（新增）
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerGestureHost.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerScreenLayout.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerScreenActions.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerScreenAudioLayer.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerOverlays.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerTopBarControls.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerChromeLayout.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerControls.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerBottomChrome.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/theme/Color.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/theme/ComponentTokens.kt`
- `app/src/main/java/com/liyifan/oneframe/domain/InteractionTiming.kt`
- `app/src/main/res/values/strings_player.xml`
- `app/src/main/res/values-en/strings_player.xml`

文档与测试：
- `app/build.gradle.kts`（注册 Q11RedesignScreenshotTest）
- `config/detekt/baseline.xml`（4 条既有签名重键）
- `app/src/main/java/com/liyifan/oneframe/ui/player/CLAUDE.md`
- `app/src/main/java/com/liyifan/oneframe/ui/theme/CLAUDE.md`
- `app/src/main/java/com/liyifan/oneframe/domain/CLAUDE.md`
- `app/src/test/java/com/liyifan/oneframe/ui/player/CLAUDE.md`
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/CLAUDE.md`
- `app/src/test/java/com/liyifan/oneframe/ui/player/Q11PlayerPolishTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/ui/player/Q3PlayerCompactTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q11RedesignScreenshotTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q11PlayerPolishPixelTest.kt`（新增）
- `docs/design-system.md`（v3.34 与色标/播放器规约/变更记录）
- `docs/backlog/redesign-2026-12/q11-player-polish-2026-12-31/README.md`
- `docs/backlog/redesign-2026-12/q11-player-polish-2026-12-31/bounds-report.md`
- `docs/backlog/redesign-2026-12/q11-player-polish-2026-12-31/redline-self-check.md`
- `app/src/test/screenshots/q11_*.png`（新增 30 张）
- 受影响的 25 张既有播放器截图基线（顶部/底部遮罩渐变与横屏一行顶部）
