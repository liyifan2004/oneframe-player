---
meta:
  mode: Q4 手势气泡与系统栏批次（G-09、G-10）交付说明
  branch: redesign/q4-gesture-hud
  created: 2026-12-29
---

# Q4 手势气泡与系统栏批次交付说明

依据：`docs/backlog/redesign-2026-12/13-feedback-2026-12-28.md` Q4（G-09、G-10）。只改播放器手势反馈、底部进度条承载与系统栏控制，不改其他屏。

## 1. 根因与修法

- **G-09 手势倍速与进度信息改为进度条气泡**：
  1. 新增 `PlayerGestureProgress.kt`：`isGestureProgressPhase`（调速/逐秒位移/双击累加/横向拖动）、`resolveGestureProgressBubble`（倍速一位小数 / 位移累计带符号秒数）、`PlayerBottomChromePresentation` + `resolvePlayerBottomChromePresentation`（常驻开始终可见；常驻关且控件收起时手势进度期间临时显示同款 2dp 收起细条）、`resolveGestureBubbleOffset` + `PlayerSeekBarGestureBubble`（气泡中心对齐当前进度并夹取在轨道内、底边位于轨道顶上方 8dp、RTL 镜像物理分数）。
  2. `PlayerUnifiedSeekBar` 接收 `gestureBubble` 并在同一进度条 Box 内叠加气泡；`PlayerBottomControls`/`PlayerBottomControlsLive`/`playerBottomControlsContent` 透传气泡。
  3. `PlayerScreenLayout` 移除顶部 `PlayerTemporarySpeedHud` 倍速胶囊与居中 `PlayerSeekAccumulationHud`，改由 `resolveGestureProgressBubble` 传入底部进度条；`PlayerGestureFeedbackStack` 顶部栈移除倍速胶囊槽，锁定圆环槽水平居中。
  4. 横向滑动进度 `PlayerGestureHost.handleDragSeekMove` 不再弹居中 `PlayerHud`，由进度条自身拖动时间气泡（含帧预览）呈现目标进度；`PlayerSeekBar` 拖动气泡解除槽位高度上限自然测量并贴轨道顶上方放置，常驻收起细条（2dp 槽位）下时间气泡不再落到屏幕外。
  5. 常驻关闭且控件收起时，`PlayerVideoBottomControlsLayer` 在手势进度期间临时出现，复用同一 `PlayerUnifiedSeekBar` 收起态（与常驻细条同款 2dp 贴底、无衬底、无描边、无外框、无端帽）。
- **G-10 只有单击呼出控件才显示系统栏**：
  1. `PlayerChromeState.shouldHideSystemBars` 改为 `isVideo && !isEnded && !hasPlaybackError && !anySheetVisible && (!controlsVisible || gestureInProgress)`，移除 `!longPressHolding`（长按不再把系统栏呼出）；`PlayerSystemBarsEffect` 隐藏判定表达式保持不变。
  2. 新增 `isGestureInProgress`（指针按下、单击待定窗口、调速、逐秒位移、双击累加、拖动进度、纵向调节；锁定倍速常驻不算），`PlayerScreenLayout` 在 `onGestureState` 写入 `PlayerScreenState.gestureInProgress`，切集与锁定复位；手势进行中即使控制层可见也保持系统栏隐藏，只有单击呼出控制层且无手势进行时才显示系统栏。

## 2. 验收截图（绝对路径）

- G-09 常驻开启·收起细条倍速气泡 浅色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q4-gesture-hud/app/src/test/screenshots/q4_g09_persistent_speed_light_w400dp.png`
- G-09 常驻开启·收起细条倍速气泡 深色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q4-gesture-hud/app/src/test/screenshots/q4_g09_persistent_speed_dark_w400dp.png`
- G-09 常驻开启·展开进度条倍速气泡 浅色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q4-gesture-hud/app/src/test/screenshots/q4_g09_expanded_speed_light_w400dp.png`
- G-09 常驻开启·展开进度条倍速气泡 深色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q4-gesture-hud/app/src/test/screenshots/q4_g09_expanded_speed_dark_w400dp.png`
- G-09 常驻关闭·临时细条位移累计气泡 浅色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q4-gesture-hud/app/src/test/screenshots/q4_g09_temporary_seek_light_w400dp.png`
- G-09 常驻关闭·临时细条位移累计气泡 深色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q4-gesture-hud/app/src/test/screenshots/q4_g09_temporary_seek_dark_w400dp.png`
- G-10 长按倍速手势期间无系统栏 浅色（模拟器实拍）：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q4-gesture-hud/docs/backlog/redesign-2026-12/q4-gesture-hud-2026-12-29/screenshots/g10_longpress_light.png`
- G-10 长按倍速手势期间无系统栏 深色（模拟器实拍）：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q4-gesture-hud/docs/backlog/redesign-2026-12/q4-gesture-hud-2026-12-29/screenshots/g10_longpress_dark.png`
- G-10 右区双击快进手势期间无系统栏 浅色（模拟器实拍）：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q4-gesture-hud/docs/backlog/redesign-2026-12/q4-gesture-hud-2026-12-29/screenshots/g10_doubletap_light.png`
- G-10 右区双击快进手势期间无系统栏 深色（模拟器实拍）：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q4-gesture-hud/docs/backlog/redesign-2026-12/q4-gesture-hud-2026-12-29/screenshots/g10_doubletap_dark.png`

证据测试：`app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q4GestureHudScreenshotTest.kt`（Roborazzi record/verify）与 `Q4PlayerGestureHudTest.kt`（Compose 语义 bounds 测距）；G-10 两张场景为 emulator-5554 上 `input motionevent` 长按与连续两次 `input tap` 右区双击期间 `screencap` 实拍。

## 3. 像素扫描实测（xhdpi，2px = 1dp）

主控红线自检（无新增衬底/描边/外框/端帽、无实心激活底块、更少元素无补偿层）与逐元素「实测 px / 换算 dp / 判据 / 与判据差值」相对边界实测表见 `bounds-report.md`。摘要：

- **G-09 常驻开启（收起细条）**：细条轨道 x=52..747px（26.0..374.0dp，圆角安全内缩 26dp）、y=1596..1599px（2.0dp 高贴底，无衬底无描边无端帽）；50% 进度填充右界 400px（200.0dp）= 判据 200.0dp；气泡胶囊中心 x=400.0px（200.0dp），与当前进度位置差 **0.0px（0.0dp ≤ 1dp）**；气泡底边界 y=1580px（790.0dp）与轨道顶 1596px（798.0dp）差 **16px = 8.0dp**。
- **G-09 常驻关闭（临时细条）**：同一收起细条几何（x=52..747px，y=1596..1599px）；30% 进度填充右界 261px（130.5dp），气泡中心 x=260.5px（130.25dp），与当前进度位置差 **−0.5px（−0.25dp ≤ 1dp）**（理论 260.8px 差 −0.3px / −0.15dp）；气泡底到轨道顶 **16px = 8.0dp**。浅深仅强调色不同（浅色 `#B05008`、深色 `#F07A2E`），几何一致。
- **G-09 常驻开启（呼出展开进度条）**：轨道 x=32..767px（16.0..384.0dp，内容盒重合）、y=1444..1451px（轨道高 4.0dp，中心 28.0dp）；50% 滑块白芯中心 x=399.5px，气泡胶囊中心 x=400.0px（200.0dp），差 **0.5px（0.25dp ≤ 1dp）**；气泡底边界 y=1428px 到轨道顶 1444px **16px = 8.0dp**，气泡顶与传输组底留 7px（3.5dp）间隙不遮挡按钮。
- **G-10 模拟器实拍（1080×2400，2.625px = 1dp）**：长按与双击四张截图中顶部 0..149px 非黑像素 **0**（状态栏不出现），底部导航胶囊区域 x=396..684、y=2325..2365px 非黑像素 **0**（导航条不出现）；常驻细条仅在 y=2395..2399px（约 1.9dp ≈ 2dp 贴底）显示，气泡文字位于进度位置上方。

## 4. 行为与结构验证

- `Q4PlayerGestureHudTest`：10 个用例，覆盖底部层显隐矩阵（常驻/临时/呼出/不可用/音频）、手势气泡解析与 `isGestureProgressPhase`/`isGestureInProgress` 全相位、系统栏隐藏矩阵（长按、双击累加、拖动、控件可见手势进行中、弹层、音频）、气泡在常驻收起细条/展开进度条/临时细条/RTL 下对齐当前进度位置与轨道上方 8dp、收起态拖动时间气泡不出屏、布局与手势宿主接线源码门禁。
- 既有测试更新（均为设计变更后的等强或更强断言，未放宽阈值）：`PlayerSpeedLockRingTest`（顶部栈移除倍速胶囊槽、锁定圆环槽居中）、`Q3PlayerCompactTest` + `Q3PlayerCompactScreenshotTest`（G-07 倍速信息迁至进度条气泡后改为验证顶部栈居中与横屏气泡位于进度条当前进度位置）、`GoldenScreenshotTest` SpeedHudSample（移除已删除的倍速胶囊槽）、`PlayerRound22StructureTest`（横滑进度不再弹居中 HUD 且 RTL 方向反向）。
- 其余既有 `PlayerGestureHudTest`、`PlayerGestureFixRegressionTest`、`PlayerSeventhRoundStructureTest`、`PlayerProgressContrastTest`、`PlayerPersistentChromeAdaptationTest`、`PlayerPersistentChromeRenderTest`、`PlayerSettingsBatchG2bTest`、`PlayerRound20StructureTest`、`PlayerSeekBarSemanticsTest`、`ComponentRound14GateTest`、`PlayerChromeLayoutTest`、`PlayerRound27StructureTest` 等保持通过。

## 5. 门禁结果

- `scripts/preflight.sh`：通过（docs-gate、design-adoption-audit、脚本单测、ux-static-audit、商店素材、版本一致性、`testDebugUnitTest` 3458 tests 0 failed、`lintDebug`）。
- `./gradlew :app:testReleaseUnitTest`：通过。
- `./gradlew :app:connectedDebugAndroidTest`：通过（emulator-5554，130 tests，0 failed）。
- `./gradlew :app:detekt :app:ktlintCheck`：通过（detekt 基线仅对既有长参数/长方法签名按新增参数重键，条目数未增；新增问题全部以代码消除）。
- `./gradlew :app:verifyRoborazziDebug`：通过（受影响基线已基于最新 `origin/main` 重录：`q3_g07_speed_hud_*` 2 张、`player_speed_hud_guide_*`/`player_speed_hud_lock_*` 4 张；新增 `q4_g09_*` 6 张）。
- `python3 scripts/docs-gate.py`：通过。

## 6. 改动文件清单

主源码：

- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerGestureHud.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerGestureProgress.kt`（新增）
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerSeekBarOverlay.kt`（新增）
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerBottomChrome.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerControls.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerScreenControlLayers.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerScreenLayout.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerGestureHost.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerScreenState.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerScreenEffects.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerSpeedLockRing.kt`（L3 描述）
- `app/src/main/java/com/liyifan/oneframe/ui/components/PlayerSeekBar.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/CLAUDE.md`
- `app/src/main/java/com/liyifan/oneframe/ui/components/CLAUDE.md`

测试、配置与文档：

- `app/src/test/java/com/liyifan/oneframe/ui/player/Q4PlayerGestureHudTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q4GestureHudScreenshotTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/ui/player/PlayerSpeedLockRingTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/player/Q3PlayerCompactTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/player/PlayerRound22StructureTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q3PlayerCompactScreenshotTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/GoldenScreenshotTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/player/CLAUDE.md`
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/CLAUDE.md`
- `app/build.gradle.kts`（Roborazzi 截图测试名单新增 Q4 测试类）
- `config/detekt/baseline.xml`（仅重键既有签名，条目数未增）
- `docs/design-system.md`（version 3.27）
- `docs/architecture.md`
- `docs/backlog/redesign-2026-12/q4-gesture-hud-2026-12-29/README.md`（本文件）
- `docs/backlog/redesign-2026-12/q4-gesture-hud-2026-12-29/bounds-report.md`
- `docs/backlog/redesign-2026-12/q4-gesture-hud-2026-12-29/redline-self-check.md`（主控四条红线自检与相对边界实测表）
- `docs/backlog/redesign-2026-12/q4-gesture-hud-2026-12-29/screenshots/g10_*.png`（4 张模拟器实拍）
- `app/src/test/screenshots/q4_g09_*`（6 张新增）、`q3_g07_speed_hud_*`（2 张重录）、`player_speed_hud_guide_*`/`player_speed_hud_lock_*`（4 张重录）
