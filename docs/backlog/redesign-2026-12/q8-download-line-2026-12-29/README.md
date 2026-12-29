---
meta:
  mode: Q8 反馈批次（G-20–G-22）交付说明
  branch: redesign/q8-download-line
  created: 2026-12-29
---

# Q8 反馈批次交付说明

依据：`docs/backlog/redesign-2026-12/14-feedback-2026-12-29.md`（G-20、G-21、G-22）。只改底部下载进度呈现、全局更新横幅自动收起与手势信息气泡配色，不改其他屏、不改 G-09 位置规则与 G-10 系统栏规则。

## 1. 根因与修法

- **G-20 底部下载进度改为导航条上边界 2dp 细线**：
  1. `UpdateBottomProgressBarContent` 删除卡片、逆向卡底、`borderHairline` 边界、「正在下载 N%」文案与 `AppInverseLinearProgress`，改为 `Canvas` 全宽绘制 2dp 细线：轨道取 `MediaOverlayTokens.ProgressTrack`（中性灰 `#808080` 60% 半透明），填充取主题 `palette.accent`，两端 1dp 圆角与播放页常驻进度条一致；无衬底、无描边、无端帽、无文字、无点击交互；保留 `contentDescription = 更新下载进度`、百分比 `stateDescription` 与 `progressBarRangeInfo` 语义。
  2. `RootTabShell` 紧凑底栏改为在 `RootTabBar` 内用 `Box` 将 `UpdateBottomProgressBar` 叠在导航条上边界（`Alignment.TopCenter`），不改变页签行高度、不进入按压/选中胶囊区域；展开布局仍挂载在内容区底部（`Alignment.BottomCenter`）。
  3. `UpdateBottomProgressBar` 改为始终组合，经 `AnimatedVisibility`（`fadeIn(Motion.Enter.spec)` / `fadeOut(Motion.Exit.spec)`）控制显隐：横幅收起后下载中显示，下载完成（`downloading=false`）或失败（`ERROR` 横幅）后淡出消失。
  4. 删除旧下载卡专用 token `updateBottomCardSurface/Content/Track`、组件 `AppInverseLinearProgress`、点击热区 token `UpdateProgressHitHeight` 与旧文案资源 `update_bottom_progress_label` / `update_bottom_progress_open_settings`，并同步门禁与截图基线。
- **G-21 更新提示无操作 5 秒自动收起**：
  1. `InteractionTiming` 新增 `UpdateBannerAutoDismissMs = 5_000L`；`UpdatePrompt.kt` 新增纯规则 `shouldStartUpdateBannerAutoDismiss(visible, currentKey, userInteractedKey)`。
  2. `UpdateStatusBannerHost` 以 `LaunchedEffect(visible, currentKey, userInteractedKey)` 在横幅可见且当前键无用户操作时延迟 5 秒，到时写入 `dismissedKey = currentKey`：经既有 `AnimatedVisibility` `fadeOut(Motion.Exit.spec)`（约 200ms 弹簧）淡出收起，同一次更新同一横幅键不再重复弹出；手动关闭仍保留 `clearTransientError()`，自动收起只记录键，不同步取消下载。
  3. 在横幅外层 `Box` 挂载 `pointerInput(currentKey)`，以 `PointerEventPass.Initial` 监听 `PointerEventType.Press`（点击、滑动、按按钮的首个按下事件）写入 `userInteractedKey = currentKey` 取消本次计时且不消费事件；当前键变化时重置。
  4. 就绪态（`READY_SUSPENDED`）同样自动收起；`UpdateSettingsCard` 保留「立即更新到 vX」入口；`UpdatePromptHost` 弹层行为不变。
- **G-22 手势信息气泡改主题强调色背景**：
  1. `PlayerGestureHud.kt` 中 `GestureStatusHud` 的 `Surface` 底色由 `MediaOverlayTokens.scrimStrong` 改为 `appDesignPalette.accent`，`contentColor` 与 `Text` 前景改为 `appDesignPalette.onAccent`，圆角保持 `AppRadii.pill`；临时倍速、逐秒位移、双击累加三种气泡共用同一实现。
  2. 3 模式 × 3 强调色 `onAccent/accent` 对比度门禁 ≥4.5:1（浅色琥珀实测 5.25:1，深色琥珀 6.17:1）；G-09 气泡定位（中心对齐当前进度、底边距轨道顶 8dp、RTL 镜像）与 G-10 系统栏隐藏规则未改动，既有 `Q4PlayerGestureHudTest` 与新增 `Q8GestureBubbleTest` 共同锁定。

## 2. 验收截图（绝对路径）

G-20 下载中（导航条上边界 2dp 细线，42%）：
- 浅色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q8-download-line/app/src/test/screenshots/q8_g20_downloading_line_light_w400dp.png`
- 深色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q8-download-line/app/src/test/screenshots/q8_g20_downloading_line_dark_w400dp.png`

G-20 下载完成（细线消失，无卡片）：
- 浅色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q8-download-line/app/src/test/screenshots/q8_g20_completed_no_line_light_w400dp.png`
- 深色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q8-download-line/app/src/test/screenshots/q8_g20_completed_no_line_dark_w400dp.png`

G-21 提示出现（横幅可见、底部细线尚未出现）：
- 浅色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q8-download-line/app/src/test/screenshots/q8_g21_banner_visible_light_w400dp.png`
- 深色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q8-download-line/app/src/test/screenshots/q8_g21_banner_visible_dark_w400dp.png`

G-21 无操作 5 秒自动收起后（横幅消失、底部细线出现）：
- 浅色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q8-download-line/app/src/test/screenshots/q8_g21_banner_auto_collapsed_light_w400dp.png`
- 深色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q8-download-line/app/src/test/screenshots/q8_g21_banner_auto_collapsed_dark_w400dp.png`

G-22 手势气泡三态（临时倍速 / 逐秒位移 / 双击累加）：
- 临时倍速 浅色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q8-download-line/app/src/test/screenshots/q8_g22_speed_bubble_light_w400dp.png`
- 临时倍速 深色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q8-download-line/app/src/test/screenshots/q8_g22_speed_bubble_dark_w400dp.png`
- 逐秒位移 浅色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q8-download-line/app/src/test/screenshots/q8_g22_step_seek_bubble_light_w400dp.png`
- 逐秒位移 深色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q8-download-line/app/src/test/screenshots/q8_g22_step_seek_bubble_dark_w400dp.png`
- 双击累加 浅色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q8-download-line/app/src/test/screenshots/q8_g22_double_tap_bubble_light_w400dp.png`
- 双击累加 深色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q8-download-line/app/src/test/screenshots/q8_g22_double_tap_bubble_dark_w400dp.png`

证据测试：`app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q8RedesignScreenshotTest.kt`（Roborazzi record/verify，浅深共 14 张 q8_* PNG）。

## 3. 像素扫描与相对边界实测（xhdpi，2px = 1dp，800×1600px）

主控四条红线自检见 `redline-self-check.md`，逐元素「元素 / 实测 px / 换算 dp / 判据 / 与判据差值」表见 `bounds-report.md`。摘要：

- **G-20**：细线垂直带 y=1472..1475px（4px = **2.0dp**），细线顶 y=1472px **等于导航条 surface 顶边**（完成态截图 y=1472 起为导航条 surface，差 **0px / 0dp**）；水平 x=0..799px（**400.0dp 整宽**）；42% 填充右界约 335.9px（168.0dp），与 42%×800=336px 差约 **0.1px（0.05dp）**；选中胶囊顶 y=1484px，与细线底边界 1476px 间距 **8px = 4.0dp**；浅色填充 `#B05008` / 轨道合成 `#B3B3B3`，深色填充 `#F07A2E` / 轨道合成 `#5C5B5A`；无卡片、无文字、无衬底/描边/端帽；完成态与失败态细线行无绘制像素。
- **G-21**：提示出现截图顶部 y=100..600 非页面底采样 **20,004** 个（横幅存在），细线带 0 个非 surface 像素；5.4 秒后（5 秒计时 + 退场）截图顶部非页面底采样 **0**，细线带恢复 2dp 全宽 42% 填充；Robolectric 主时钟测试 4.8 秒仍在、5.2 秒已消失；触摸与滑动均取消本次计时；就绪横幅同样自动收起且设置页保留「立即更新到 v99.0.0」。
- **G-22**：气泡实心背景浅色 `#B05008`（白色前景 `#FFFFFF`，对比 **5.25:1**，判据 +0.75）、深色 `#F07A2E`（暖墨前景 `#1C1B19`，对比 **6.17:1**，判据 +1.67）；倍速气泡中心 x=400.0px = 50% 进度位置（差 **0.0px / 0.0dp**）；逐秒位移气泡中心 x=260.0px 对 30% 进度 260.8px（差 **−0.8px / −0.4dp ≤1dp**）；双击累加中心 x=260.5px（差 **−0.3px / −0.15dp ≤1dp**）；三态气泡底边界 y=1580px 与轨道顶 y=1596px 间距 **16px = 8.0dp**。

## 4. 行为与结构验证

- `Q8UpdateFeedbackTest`：9 个用例。锁定自动收起纯规则矩阵；横幅宿主计时器/Initial Press 监听/淡出退场源码门禁；下载横幅 5 秒无操作自动收起（4.8 秒仍在、5.2 秒消失）且同一次更新进度变化不重复弹出；触摸点按与滑动取消本次计时；就绪横幅同样自动收起且设置页保留立即更新；底部细线下载中 2dp 全宽、完成态与失败态淡出消失；RootTabShell 细线不进入页签区域；播放页/横幅未收起/失败/完成隐藏。
- `Q8GestureBubbleTest`：3 个用例。锁定手势气泡取 `appDesignPalette.accent` + `onAccent` 与 `AppRadii.pill`、不得回退 `scrimStrong`/`OverlayTextPrimary`；3 模式 × 3 强调色 `onAccent/accent` 对比 ≥4.5:1；G-09 位置规则与 G-10 系统栏规则源码不回退。
- `UpdateW20ExperienceTest` / `UpdateW20InteractionTest`：底栏进度细线改为 2dp 全宽、带无障碍描述、不可点击、不重叠页签、清除收起键后消失且不触发页签切换/设置页请求（按新规格等强更新）。
- `UpdatePromptProgressContrastTest`：底部细线无衬底/描边/端帽/文字/点击、与播放页常驻进度条同源 token、旧逆向卡 token 与 `AppInverseLinearProgress` 已删除、填充与轨道 9 套外观可辨（≥2:1）。
- 既有 `Q4PlayerGestureHudTest`（G-09/G-10 位置与系统栏）、`PlayerGestureHudTest`、`PlayerGestureFixRegressionTest`、`PlayerSeventhRoundStructureTest`、`PlayerFifteenthRoundStructureTest`、`UpdateBannerSwipePolicyTest`、`UpdateBannerSwipeInteractionTest`、`UpdateBannerLayoutGateTest`、`UpdatePromptLayoutGateTest`、`UpdateRound12AccessibilityTest` 等全量单测保持通过；未放宽任何既有断言或 `design-adoption-audit` 基线数字。

## 5. 门禁结果

- `scripts/preflight.sh`：通过（docs-gate、design-adoption-audit、脚本单测、ux-static-audit、商店素材、版本一致性、`testDebugUnitTest`、`lintDebug`）。
- `./gradlew :app:testReleaseUnitTest`：通过。
- `./gradlew :app:detekt :app:ktlintCheck`：通过（无新增问题、未改 detekt 基线）。
- `./gradlew :app:verifyRoborazziDebug`：通过（受影响基线已重录见下；新增 14 张 `q8_*`）。
  - 重录既有基线：`update_bottom_progress_downloading_{light,dark}_w400dp.png` 2 张、`q4_g09_*` 6 张、`q3_g07_speed_hud_{light,dark}_w800dp.png` 2 张。
- `python3 scripts/docs-gate.py`：通过（设计规范 version 3.31）。
- `./gradlew :app:connectedDebugAndroidTest`：**未执行**——本机 `emulator-5554` 在运行中处于 `unauthorized/offline` 状态，无法作为已授权设备执行仪器测试；待模拟器恢复授权后可由主控补跑。

## 6. 改动文件清单

主源码：

- `app/src/main/java/com/liyifan/oneframe/domain/InteractionTiming.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/update/UpdatePrompt.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/navigation/RootTabShell.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerGestureHud.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/theme/Color.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/theme/ComponentTokens.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppLinearProgress.kt`
- `app/src/main/res/values/strings_update.xml`
- `app/src/main/res/values-en/strings_update.xml`
- 文档头/L2：`ui/update/CLAUDE.md`、`ui/navigation/CLAUDE.md`、`ui/player/CLAUDE.md`、`ui/theme/CLAUDE.md`、`ui/components/CLAUDE.md`、`domain/CLAUDE.md`

测试、配置与文档：

- `app/src/test/java/com/liyifan/oneframe/ui/update/Q8UpdateFeedbackTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/ui/player/Q8GestureBubbleTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q8RedesignScreenshotTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/domain/InteractionTimingTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/update/UpdatePromptProgressContrastTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/update/UpdateW20ExperienceTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/update/UpdateW20InteractionTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/UpdateW20ScreenshotTest.kt`
- 测试 L2：`test/domain/CLAUDE.md`、`test/ui/update/CLAUDE.md`、`test/ui/player/CLAUDE.md`、`test/ui/screenshots/CLAUDE.md`
- `app/build.gradle.kts`（Roborazzi 截图测试名单新增 `Q8RedesignScreenshotTest`）
- `docs/design-system.md`（version 3.31）
- `docs/architecture.md`
- `docs/backlog/redesign-2026-12/q8-download-line-2026-12-29/README.md`（本文件）
- `docs/backlog/redesign-2026-12/q8-download-line-2026-12-29/bounds-report.md`
- `docs/backlog/redesign-2026-12/q8-download-line-2026-12-29/redline-self-check.md`
- 截图：`app/src/test/screenshots/q8_*` 新增 14 张；`update_bottom_progress_downloading_*` 2 张、`q4_g09_*` 6 张、`q3_g07_speed_hud_*` 2 张重录。
