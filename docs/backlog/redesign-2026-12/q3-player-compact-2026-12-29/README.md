---
meta:
  mode: Q3 播放器紧凑化批次（G-05–G-08）交付说明
  branch: redesign/q3-player-compact
  created: 2026-12-29
---

# Q3 播放器紧凑化批次交付说明

依据：`docs/backlog/redesign-2026-12/13-feedback-2026-12-28.md` Q3（G-05、G-06、G-07、G-08）。只改播放器 chrome 与播放设置面板，不改其他屏。

## 1. 根因与修法

- **G-05 竖屏底栏时间与工具合回同一行**：
  1. `shouldStackBottomControls` 以可用宽度 400dp 为阈值，400dp/411dp 竖屏可用宽仅 368/379dp，始终拆成时间行 + 工具行两行。新增纯函数 `shouldInlineTimeAndTools(fontScale, availableWidthDp)`：正常字号（`0 < fontScale < 1.3`）且可用宽 ≥ 工具行自然宽 256dp + 4dp 间距 + 96dp × fontScale 时允许合回；`shouldStackTimeAndTools` 组合拆行与同行判定。
  2. `PlayerControls` 保留 `stackControls = shouldStackBottomControls(...)` 供定时行与既有门禁使用，时间/工具区段改传 `shouldStackTimeAndTools(...)`；`BottomTimeAndToolsStyle` 新增 `inlineGap = Spacing.s4`（4dp 簇间距），非拆行 Row 使用该间距。400dp/411dp 默认字号由 2 行变 1 行，360dp/320dp 与大字号仍拆行，工具槽位 48dp 不缩小。
- **G-06 横屏顶部与底部 chrome 压缩**：
  1. 顶部：`TopBarTitleBlock` 在横屏渲染单行标题 + 4dp 间距 + 路径（`weight(1f)` 单行省略），竖屏继续复用两行 `PlayerTitleHeader`；新增 `AppPlayerLayout.landscapeCompactTitleHeight = 24dp`，`resolvePlayerCalloutHeights` 横屏顶部预算 104dp → 80dp。
  2. 底部：新增 `AppPlayerLayout.landscapeSeekBarCenterY = 36dp`，`SeekBarExpansionState` / `seekBarTrackCenterY` 支持可选 `expandedTrackCenterY`，`PlayerUnifiedSeekBar`、`PlayerSeekBar` 与 A-B 标记层同步使用；横屏展开态轨道中心 28dp → 36dp，视觉轨道下移 8dp 贴近底栏，槽位与触控目标仍为 48dp。
- **G-07 横屏倍速 HUD 居中**：`PlayerScreenLayout` 的手势反馈栈此前以 `.windowInsetsPadding(appTopSafeInsets())` 消费左右 displayCutout/导航栏 inset，横屏不对称左右 inset 把 `fillMaxWidth() + CenterHorizontally` 的倍速胶囊推离屏幕中心。提取 `PlayerGestureFeedbackLayer`，仅消费 `appTopSafeInsets().only(WindowInsetsSides.Top)`，顶部安全区保留，水平 inset 不再参与居中。
- **G-08 播放设置首项标题完整可见**：`PlayerSheetScrollTopFade` 的 12dp surface 渐隐覆盖滚动区顶部 0–12dp，首项「播放速度」从 y=0 起被渐隐遮住上半。`PlayerSettingsSheetContent` 滚动 Column 在 `verticalScroll` 后增加 `.padding(top = AppSize.ScrollHintTopFadeHeight)`（12dp），首项标题从渐隐下沿开始完整显示，滚动后残行仍被渐隐遮挡。

## 2. 验收截图（绝对路径）

- G-05 竖屏 浅色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q3-player-compact/app/src/test/screenshots/q3_g05_portrait_light_w400dp.png`
- G-05 竖屏 深色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q3-player-compact/app/src/test/screenshots/q3_g05_portrait_dark_w400dp.png`
- G-06 横屏 浅色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q3-player-compact/app/src/test/screenshots/q3_g06_landscape_light_w800dp.png`
- G-06 横屏 深色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q3-player-compact/app/src/test/screenshots/q3_g06_landscape_dark_w800dp.png`
- G-07 横屏倍速 HUD 浅色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q3-player-compact/app/src/test/screenshots/q3_g07_speed_hud_light_w800dp.png`
- G-07 横屏倍速 HUD 深色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q3-player-compact/app/src/test/screenshots/q3_g07_speed_hud_dark_w800dp.png`
- G-08 播放设置 浅色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q3-player-compact/app/src/test/screenshots/q3_g08_settings_light_w400dp.png`
- G-08 播放设置 深色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q3-player-compact/app/src/test/screenshots/q3_g08_settings_dark_w400dp.png`

证据测试：`app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q3PlayerCompactScreenshotTest.kt`（Roborazzi record/verify）。

## 3. 像素扫描实测（xhdpi，2px = 1dp）

主控四条红线自检（无新增衬底/描边/外框/端帽、无实心激活底块、更少元素无补偿层）与逐元素「实测 px / 换算 dp / 判据 / 与判据差值」相对边界实测表见 `bounds-report.md` §0–§4。摘要：

- **G-05**：竖屏 400dp 底栏进度条下方由「时间行 + 工具行」两行变「时间 + 工具」一行（可见横向内容带 4 条 → 3 条）；时间左缘 x=33px 与进度条左缘 x=32px/内容盒 16dp 同一左缘；最右工具槽位右缘 768px（400dp − 16dp）内，最右字形右缘 x=732px；工具字形中心距 103–105px = 51.5–52.5dp（标称 52dp，±0.5dp）。
- **G-06**：横屏 A2 标题块 86px → 35px（−51px，约 −25.5dp）；顶部 chrome 占用 180px → 129px（−51px）；进度条轨道带 y=636..659 → 652..675（下移 16px = 8dp）；进度条到工具行间距 77px → 61px（−16px）；底部 chrome 占用 132px → 116px（−16px）；顶部与底部 chrome 占用合计 312px → 245px（**−67px，约 −33.5dp**）。标题左缘 x=33px、进度条 x=32..1567px、时间左缘 x=33px、最右工具 x=1532px 前后一致。
- **G-07**：横屏 1600×800 截图 `3.0×` 像素带 x=776..824，中心 x=800.0px，屏幕中心 800.0px，**差 0.0px（0dp ≤ 1dp）**，浅深一致；`Q3PlayerCompactTest` 注入左侧 40dp 不对称 cutout 后 HUD 中心与根中心差 ≤1dp。
- **G-08**：深色面板首项「播放速度」字形行高亮最大值：改前 y=403 起 114→240 渐进（顶部被渐隐压暗 15px），改后 y=427 起首行即 233/240 满亮度，标题完整可见。

## 4. 行为与结构验证

- `Q3PlayerCompactTest`：8 个用例，覆盖 `shouldInlineTimeAndTools` 阈值矩阵、400dp 竖屏时间与工具同行且工具未缩放、横屏/竖屏 `resolvePlayerCalloutHeights` 预算、横屏轨道中心 36dp 与默认 28dp、横屏顶栏单行标题与容器高度 ≤32dp、G-07 源码门禁 + 不对称 cutout 水平居中、G-08 滚动区顶部让位源码门禁与首项标题可见。
- 既有 `PlayerChromeLayoutTest`、`PlayerChromePolishTest`、`PlayerPersistentChromeAdaptationTest`、`PlayerUtilityButtonRowWidthTest`、`PlayerRegressionsA1ToA4Test`、`PlayerPlaybackPoliciesTest`、`PlayerSpeedLockRingTest`、`PlayerSettingsBatchG2bTest`、`DesignSystemGateTest`、`PlayerLayoutTokensTest` 均保持通过，未放宽任何既有断言与基线数字。

## 5. 门禁结果

- `scripts/preflight.sh`：通过（docs-gate、design-adoption-audit、脚本单测、ux-static-audit、商店素材、版本一致性、`testDebugUnitTest`、`lintDebug`）。
- `./gradlew :app:testReleaseUnitTest`：通过。
- `./gradlew :app:connectedDebugAndroidTest`：通过（emulator-5554，130 tests，0 failed）。
- `./gradlew :app:detekt :app:ktlintCheck`：通过。
- `./gradlew :app:verifyRoborazziDebug`：通过（受影响 golden 已基于最新 `origin/main` 重录：播放器 chrome、播放设置、音轨/视频控制层与 Q1 底栏按压等 43 张；新增 Q3 8 张；音频播放器共用同一底栏组件，随 G-05 同步收紧底栏行数）。
- `python3 scripts/docs-gate.py`：通过。

## 6. 改动文件清单

主源码：

- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerPlaybackPolicies.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerChromeLayout.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerBottomChrome.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerControls.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerTopBarControls.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerScreenLayout.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerSettingsSheet.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/components/PlayerSeekBar.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/theme/ComponentTokens.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/CLAUDE.md`
- `app/src/main/java/com/liyifan/oneframe/ui/components/CLAUDE.md`
- `app/src/main/java/com/liyifan/oneframe/ui/theme/CLAUDE.md`

测试、配置与文档：

- `app/src/test/java/com/liyifan/oneframe/ui/player/Q3PlayerCompactTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q3PlayerCompactScreenshotTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/ui/player/CLAUDE.md`
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/CLAUDE.md`
- `app/build.gradle.kts`
- `config/detekt/baseline.xml`（仅按既有规则重键 `PlayerUnifiedSeekBar` 新签名，条目数未增）
- `docs/design-system.md`（version 3.26）
- `docs/architecture.md`
- `docs/backlog/redesign-2026-12/q3-player-compact-2026-12-29/README.md`（本文件）
- `docs/backlog/redesign-2026-12/q3-player-compact-2026-12-29/bounds-report.md`
- `app/src/test/screenshots/q3_g05_*`、`q3_g06_*`、`q3_g07_*`、`q3_g08_*` 8 张新增
- `app/src/test/screenshots/` 43 张受影响既有 golden 重录
