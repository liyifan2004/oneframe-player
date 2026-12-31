---
meta:
  mode: Q12 侧滑返回跟手批次（G-34）交付说明
  branch: redesign/q12-predictive-back
  created: 2026-12-31
---

# Q12 侧滑返回跟手批次交付说明

依据：`docs/backlog/redesign-2026-12/15-feedback-2026-12-30.md`（G-34）与 `13-feedback-2026-12-28.md` 第 0 节纪律。只改系统侧滑返回（Predictive Back）的页面转场与搜索页返回拦截，不改与侧滑返回无关的界面。

## 1. 根因与修法

- **设置 → 七类二级页返回不跟手**
  1. 根因：`SettingsScreen` 的类别页是同一路由内的 `page` 状态，页面切换由固定 `AnimatedContent(targetState = page)` 播放进/出弹簧；`AppNavigationBackHandler` 只在手势完成后调用 `returnToOverview()`，手势进行中的 `backGestureProgress` 未被读取，因此侧滑过程页面静止，松手才切换。
  2. 改为 `SeekableTransitionState(page)` + `rememberTransition` + `pageTransition.AnimatedContent`：`AppNavigationBackHandler` 传入 `state = backState`；`LaunchedEffect(backState)` 经 `snapshotFlow` 读取手势 `backGestureProgress`，按 `progress × 0.5` 映射到 `seekTo(targetState = OVERVIEW)`（`SETTINGS_BACK_SEEK_PROGRESS_SCALE = 0.5f`，使短进度内弹簧过渡仅完成部分、全程可见淡化/位移，释放后 `animateTo` 快速落定）；取消手势经 `onBackCancelled` 调 `animateTo` 回弹当前类别页；普通点选、顶栏返回与 `SettingsPageRequest` 切换经 `LaunchedEffect(page)` 调 `animateTo(page)`。
  3. 将整页 `Scaffold` 与 `AppTopBar` 移入 `pageTransition.AnimatedContent` 的目标内容内，使类别页顶栏标题与返回按钮同内容一起淡化/位移；退出页经 `zIndex` 居上淡出，露出下方概览页；备份导入确认弹层留在 `AnimatedContent` 外层，避免过渡期间重复组合。
- **搜索页侧滑返回被页面内返回处理器阻断**
  1. 根因：`SearchScreen` 注册 `AppNavigationBackHandler(enabled = true) { onBack() }`，在系统返回手势中抢占了 NavHost 的 `PredictiveBackHandler`，导致 NavHost 的 seekable 转场不运行（`Q12PredictiveBackTest` 用真实 NavHost 复现：启用页面处理器时手势中前页不进入组合，移除后前页与当前页按进度同时渲染，取消后恢复当前页）。
  2. 移除搜索页的页面内返回处理器，系统侧滑返回交由 NavHost 预测式返回按手势进度驱动转场并出栈；出栈后 `SearchViewModel.onCleared` 调用 `clearSessionOnLeave()` 清理会话（原有兜底逻辑，补门禁锁定）；顶栏返回按钮仍经 `SearchRoute.onBack` 先清理再出栈。
- **其它二级页逐页核查**
  - 关于与数据、标签管理、隐藏媒体、播放记录详情：`composable(Routes.*)` 路由，无页面内返回处理器，系统返回由 NavHost 预测式返回驱动（与媒体库→文件夹同一机制），无需改动。
  - 导入页与目录页根级：`AppNavigationBackHandler` 仅在搜索展开、多选、子目录等页面内状态启用；根级退出由 NavHost 处理（参照页目录未改）。
  - 收藏与历史为一级页签根页面（根级返回退出应用，由系统处理）；多选模式的内部返回保持原行为。
  - 播放页：保留既有进度预览——视频控件可见时手势进行中按 `backGestureProgress` 淡出控制层；音频页或控件隐藏时下一步为退出，沿用 Q6 共享容器退场（本次未改）。

## 2. 逐页核查清单

| 页面 / 二级入口 | 返回路径 | 是否跟手 | 证据 |
|---|---|---|---|
| 媒体库 → 已导入文件夹 → 返回 | NavHost `composable(Routes.FOLDER)` 出栈 | 是（参照，未改） | `FolderRouteBackDispatcher` 仅在 `canHandleBack` 启用；`Q12PredictiveBackTest.second_level_pages_predictive_back_contract` 锁定参照结构；空库设备无法现场截图，沿用用户已确认现象 |
| 设置 → 外观 | 页内 `page` 状态回概览 | 是（本次补齐） | `q12_settings_appearance_back_frame0_rest_*`、`frame1_p025_*`、`frame2_p050_*`、`frame3_p075_*`、`frame4_completed_*`（浅/深）；`Q12PredictiveBackTest.settings_category_back_follows_gesture_progress_and_cancels_or_completes` |
| 设置 → 播放 | 同上 | 是（本次补齐） | `q12_settings_playback_back_p050_{light,dark}_w400dp.png`；同上行为测试 |
| 设置 → 手势与触控 | 同上 | 是（本次补齐） | `q12_settings_gestures_back_p050_{light,dark}_w400dp.png` |
| 设置 → 字幕 | 同上 | 是（本次补齐） | `q12_settings_subtitles_back_p050_{light,dark}_w400dp.png` |
| 设置 → 媒体库 | 同上 | 是（本次补齐） | `q12_settings_library_back_p050_{light,dark}_w400dp.png` |
| 设置 → 软件更新 | 同上 | 是（本次补齐） | `q12_settings_updates_back_p050_{light,dark}_w400dp.png` |
| 设置 → 关于与数据 | 同上 | 是（本次补齐） | `q12_settings_about_back_p050_{light,dark}_w400dp.png` |
| 搜索 | NavHost `composable(Routes.SEARCH)` 出栈 | 是（本次补齐） | `q12_search_back_p050_{light,dark}_w400dp.png`（真实 SearchRoute + 真实 NavHost 预测式返回）；`Q12PredictiveBackTest.navhost_predictive_back_is_blocked_by_enabled_page_handler_and_follows_without_it`；`SearchFocusGateTest.search_back_is_handled_by_navhost_predictive_back_and_clears_session_on_pop` |
| 导入页（根级） | NavHost `composable(Routes.IMPORT)` 出栈 | 是（NavHost 路由；内部搜索/子目录状态保持原处理器） | `Q12PredictiveBackTest.second_level_pages_predictive_back_contract` 校验仅在搜索/子目录启用处理器 |
| 关于与数据 / 标签管理 / 隐藏媒体 / 播放记录详情 | NavHost `composable(Routes.*)` 出栈 | 是（NavHost 路由，无页面内处理器） | `Q12PredictiveBackTest.second_level_pages_predictive_back_contract` 扫描四页无 `AppNavigationBackHandler(`/`BackHandler(` |
| 播放页 | 控件可见：收起控制层；控件隐藏/音频：退出 | 部分：控件淡出随进度（既有）；退出分支在松手后触发共享容器退场 | `Q12PredictiveBackTest.second_level_pages_predictive_back_contract` 校验 `backState.backGestureProgress` 与 `alpha = 1f - backHideControlsProgress()` 保留；退出路径不在本次改动范围 |
| 设置 → 标签 / 隐藏媒体；目录/历史 → 播放记录详情 | NavHost 路由出栈 | 是（与上同，NavHost 路由） | 同路由机制与 `second_level_pages_predictive_back_contract` |

## 3. 验收截图（绝对路径）

设置 → 外观 返回逐帧（静止 / 25% / 50% / 75% / 完成回概览，浅色与深色）：
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q12-predictive-back/app/src/test/screenshots/q12_settings_appearance_back_frame0_rest_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q12-predictive-back/app/src/test/screenshots/q12_settings_appearance_back_frame0_rest_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q12-predictive-back/app/src/test/screenshots/q12_settings_appearance_back_frame1_p025_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q12-predictive-back/app/src/test/screenshots/q12_settings_appearance_back_frame1_p025_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q12-predictive-back/app/src/test/screenshots/q12_settings_appearance_back_frame2_p050_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q12-predictive-back/app/src/test/screenshots/q12_settings_appearance_back_frame2_p050_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q12-predictive-back/app/src/test/screenshots/q12_settings_appearance_back_frame3_p075_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q12-predictive-back/app/src/test/screenshots/q12_settings_appearance_back_frame3_p075_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q12-predictive-back/app/src/test/screenshots/q12_settings_appearance_back_frame4_completed_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q12-predictive-back/app/src/test/screenshots/q12_settings_appearance_back_frame4_completed_dark_w400dp.png`

设置七类二级页返回手势 50% 进度（浅色与深色）：
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q12-predictive-back/app/src/test/screenshots/q12_settings_appearance_back_p050_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q12-predictive-back/app/src/test/screenshots/q12_settings_appearance_back_p050_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q12-predictive-back/app/src/test/screenshots/q12_settings_playback_back_p050_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q12-predictive-back/app/src/test/screenshots/q12_settings_playback_back_p050_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q12-predictive-back/app/src/test/screenshots/q12_settings_gestures_back_p050_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q12-predictive-back/app/src/test/screenshots/q12_settings_gestures_back_p050_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q12-predictive-back/app/src/test/screenshots/q12_settings_subtitles_back_p050_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q12-predictive-back/app/src/test/screenshots/q12_settings_subtitles_back_p050_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q12-predictive-back/app/src/test/screenshots/q12_settings_library_back_p050_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q12-predictive-back/app/src/test/screenshots/q12_settings_library_back_p050_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q12-predictive-back/app/src/test/screenshots/q12_settings_updates_back_p050_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q12-predictive-back/app/src/test/screenshots/q12_settings_updates_back_p050_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q12-predictive-back/app/src/test/screenshots/q12_settings_about_back_p050_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q12-predictive-back/app/src/test/screenshots/q12_settings_about_back_p050_dark_w400dp.png`

搜索页 NavHost 预测式返回 50% 进度（浅色与深色）：
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q12-predictive-back/app/src/test/screenshots/q12_search_back_p050_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q12-predictive-back/app/src/test/screenshots/q12_search_back_p050_dark_w400dp.png`

证据测试：`app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q12RedesignScreenshotTest.kt`（Roborazzi record/verify，q12_* 共 26 张，经 `ComponentActivity.onBackPressedDispatcher` 派发真实 `BackEventCompat` 开始/进度/取消/完成事件）与 `app/src/test/java/com/liyifan/oneframe/ui/navigation/Q12PredictiveBackTest.kt`（3 个 Robolectric + Compose 行为/源码门禁用例）。

## 4. 实测与行为验证

- 外观页逐帧（800×1600，RGB 平均绝对差，`ImageIO` 实测）：
  - 浅色：相对静止帧 `p025 9.57 → p050 12.22 → p075 12.79 → 完成 12.78`；相对完成帧 `p025 8.46 → p050 5.91 → p075 4.04 → 完成 0.00`。过渡中段均同时包含两页像素，非单页瞬切。
  - 深色：相对完成帧 `p025 79.92 → p050 57.32 → p075 26.74 → 完成 0.00`（p025 触发主题色彩过渡动画，整体亮度偏高）。
- `Q12PredictiveBackTest.settings_category_back_follows_gesture_progress_and_cancels_or_completes`：进入外观页后手势 0.35/0.7 均同时渲染概览页与类别页；取消手势后概览页退出组合；完成手势后回到概览页（`设置` 1、`外观` 入口行 1）。
- `Q12PredictiveBackTest.navhost_predictive_back_is_blocked_by_enabled_page_handler_and_follows_without_it`：启用 `AppNavigationBackHandler(enabled = true)` 时手势中前页 0；禁用后手势中前页 1 + 当前页 1，取消后恢复当前页。
- `Q12PredictiveBackTest.second_level_pages_predictive_back_contract`：设置页 `SeekableTransitionState` + `backState.backGestureProgress` + `seekTo`/`animateTo`；搜索页无返回处理器且 `SearchViewModel.onCleared` 清理会话；关于/标签/隐藏媒体/播放记录详情无返回处理器；目录与导入保持条件启用；播放页保留控制层进度淡出。
- 既有测试适配（等强或更强，未放宽阈值）：`SearchFocusGateTest` 改为断言搜索页不安装返回处理器并由 `onCleared` 清理会话；`SettingsRound18GateTest` 拆为两用例，分别锁定返回入口（带状态）与 `SeekableTransitionState` 跟手行为。

## 5. 门禁结果

- `scripts/preflight.sh`：见本轮执行日志（docs-gate、design-adoption-audit、脚本单测、ux-static-audit、商店素材、版本一致性、`testDebugUnitTest`、`lintDebug`）。
- `./gradlew :app:testReleaseUnitTest`：见本轮执行日志。
- `./gradlew :app:verifyRoborazziDebug`：见本轮执行日志。
- `./gradlew :app:ktlintCheck :app:detekt`：通过（未改 detekt 基线）。
- `./gradlew :app:connectedDebugAndroidTest`：见本轮执行日志。

## 6. CI 仪器测试修复（PR #86 失败项）

- 现象：PR #86 的 Instrumented Tests（run 52907807624）仅 `PlayerTransitionFlowTest.portrait_player_enter_and_exit_returns_to_folder_and_stops_playback` 失败，应用主进程抛 `IllegalArgumentException: performMeasureAndLayout called during measure layout`，栈为 `AndroidComposeView.dispatchDraw -> MeasureAndLayoutDelegate.measureAndLayout`。
- 根因：Q12 主源码只改 `SettingsScreen.kt` 与 `SearchScreen.kt`，该用例路径（首页→目录→播放页→返回目录）不经过这两页，主源码改动与崩溃无关。失败来自**测试规则**：`PlayerTransitionFlowTest` 使用已弃用的 `androidx.compose.ui.test.junit4.createAndroidComposeRule`，其副作用调度器为 `UnconfinedTestDispatcher`；当 `NavHost` 转场在 `BoxWithConstraints` 测量中组合页面时，`LaunchedEffect` 被同步执行，在测量/布局尚未结束时触发同步重排（测量回调内改状态 / 布局请求），Compose 的 `MeasureAndLayoutDelegate` 中 `performMeasureAndLayout called during measure layout` 检查抛出重入异常；生产运行时副作用经主调度器延后执行，不会出现该路径。CI 机器更快，恰好在转场测量窗口内触发，本地 arm64 模拟器复跑 20 次未复现（与 Compose issue 中 Lightning `BoxWithConstraints` + 无约束测试规则的机理一致）。
- 修法：`PlayerTransitionFlowTest` 改用 `androidx.compose.ui.test.junit4.v2.createAndroidComposeRule`（默认 `StandardTestDispatcher`，与 Compose 弃用提示一致），使 `LaunchedEffect` 排队到测量结束后执行；不删用例、不改任何 `waitUntil` 超时与断言。
- 验证：本机 API 34 模拟器（`q10_api34`，禁用动画，`emulator-5558`）单跑该用例通过；`./gradlew :app:connectedDebugAndroidTest` 全套通过（138 tests，1 skipped，0 failed；BUILD SUCCESSFUL in 4m 42s）；`scripts/preflight.sh` 通过；`./gradlew :app:testReleaseUnitTest --rerun-tasks` 通过（36 tasks executed）。

## 7. 改动文件清单

主源码：
- `app/src/main/java/com/liyifan/oneframe/ui/settings/SettingsScreen.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/search/SearchScreen.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppNavigationBackHandler.kt`（仅 L3 头部说明）

文档与测试：
- `app/build.gradle.kts`（注册 Q12RedesignScreenshotTest）
- `app/src/main/java/com/liyifan/oneframe/ui/components/CLAUDE.md`
- `app/src/main/java/com/liyifan/oneframe/ui/settings/CLAUDE.md`
- `app/src/main/java/com/liyifan/oneframe/ui/search/CLAUDE.md`
- `app/src/test/java/com/liyifan/oneframe/ui/navigation/CLAUDE.md`
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/CLAUDE.md`
- `app/src/test/java/com/liyifan/oneframe/ui/settings/CLAUDE.md`
- `docs/architecture.md`（预测性返回现状）
- `app/src/test/java/com/liyifan/oneframe/ui/navigation/Q12PredictiveBackTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q12RedesignScreenshotTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/ui/settings/SettingsRound18GateTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/search/SearchFocusGateTest.kt`
- `app/src/androidTest/java/com/liyifan/oneframe/flow/PlayerTransitionFlowTest.kt`（测试规则切到 Compose Test v2，修 CI 重入 measure 崩溃）
- `app/src/androidTest/java/com/liyifan/oneframe/flow/CLAUDE.md`
- `app/src/test/screenshots/q12_*.png`（新增 26 张）
- `docs/backlog/redesign-2026-12/q12-predictive-back-2026-12-31/README.md`
