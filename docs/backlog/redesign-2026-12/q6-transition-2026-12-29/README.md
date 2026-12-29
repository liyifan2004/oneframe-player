---
meta:
  mode: Q6 转场批次（G-19）交付说明
  branch: redesign/q6-transition
  created: 2026-12-29
---

# Q6 转场批次交付说明

依据：`docs/backlog/redesign-2026-12/13-feedback-2026-12-28.md` 第 1 节 G-19 与第 3 节 Q6（G-19 播放页 ↔ 媒体库共享元素/容器转场，横屏退出连贯）。只改导航转场、播放页退出与首页/目录缩略图共享容器接线，不改其他屏布局与交互。

## 1. 根因与修法

- **G-19 转场生硬（无共享元素/容器转场）**：
  1. 新增 `ui/navigation/MediaSharedTransition.kt`：`MediaSharedTransitionRoot` 在 `AppNavHost` 外层提供 `SharedTransitionLayout`；`MediaSharedRouteHost` 为首页、目录与播放页路由注入路由级 `AnimatedVisibilityScope`，并在播放页路由暴露 `LocalMediaSharedTransitionActive`（`SharedTransitionScope.isTransitionActive`）；`rememberMediaSharedContainerModifier` 为库内正 `mediaId` 生成同 key 的 `sharedBounds`（key = `media-shared-container-<mediaId>`）：边界弹簧 `Motion.mediumSpring<Rect>()`、内容淡入 `Motion.Enter.spec` / 淡出 `Motion.Exit.spec`、`ResizeMode.scaleToBounds(Crop, Center)` 与 `OverlayClip(缩略图形状)`；`mediaSharedContainerKey` / `shouldShareMediaContainer` 为纯规则。
  2. 媒体库侧共享容器源：目录网格卡 `AppMediaCard` 与目录列表行 `MediaListRow` 新增可选 `mediaSharedTransitionId`，分别在缩略图 Box 挂载 `sharedBounds`（使用实际缩略图形状：网格卡 `MaterialTheme.shapes.medium`，列表行 `RoundedCornerShape(AppRadii.small)`）；目录网格卡与列表行传入 `item.id`；首页继续观看 Hero 根卡片以 `rememberMediaSharedContainerModifier(primary.id, RoundedCornerShape(AppRadii.card))` 挂载共享容器（挂在 `clip(shape)` 与 `testTag(HERO_CARD_TAG)` 之后、`clickable` 之前）。
  3. 播放页侧共享容器目标：`PlayerRoute` 根 `AnimatedContent` 挂载 `rememberMediaSharedContainerModifier(state.item?.id?.takeIf { it > 0L } ?: viewModel.routeMediaId)`，进入加载阶段即以路由媒体 id 参与转场，队列切集后跟随当前条目 id；`PlayerViewModel` 暴露 `internal routeMediaId`。共享转场进行中 `PlayerScreenLayout` 不挂载 `VideoSurfaceLayer`（`LocalMediaSharedTransitionActive`），避免 `SurfaceView` 脱离 Compose 共享容器变换；转场结束后再挂载视频表面。
  4. 路由层只做淡入淡出：`PageTransitions` 新增 `enterRouteTransition` / `exitRouteTransition`（`isPlayerRoutePair` 为真时返回 `enterRootTabTransition` / `exitRootTabTransition`，否则透传传入的普通页面转场）；`AppNavHost` 四个全局路由转场使用这两个函数，播放页路由移除原有位移转场覆盖，`rootTabComposable` 内容槽改为接收 `AnimatedContentScope` 供共享转场接入；`AppNavHost` 改为 `MediaSharedTransitionRoot` 薄包装并委托私有 `AppNavHostContent`。
- **G-19 横屏退出不连贯**：
  1. 新增 `PlayerExitRotationPolicy.kt`（`PlayerDeviceOrientation`、`PlayerRotationSettings`、`PlayerExitRotationInput`、`PlayerOrientationRestore`、`PLAYER_EXIT_ROTATION_FALLBACK_MS = 1500ms`、`deviceOrientationFromAngle`、`restoreOrientationResolvesToLandscape`、`shouldRotateBackBeforeExit`）与 `PlayerDeviceOrientation.kt`（`rememberPlayerDeviceOrientation` 以 `OrientationEventListener` 跟踪物理朝向；`readPlayerRotationSettings` 读取系统自动旋转与用户旋转锁定）。
  2. `PlayerScreen` 的退出与打开所在目录动作统一经 `runOrDeferLeave`：窗口处于横屏且还原方向最终解析为竖屏（物理朝向/旋转锁定判断）时，先置 `pendingExitAction` 并把 `PlayerOrientationRestore(exitTarget = restoreOrientation)` 传给 `PlayerOrientationEffects`——退出回转期间只写入还原方向并跳过设置方向重写；随后 `LaunchedEffect` 等待旋转过渡开始并落定（即时模式等待窗口变竖屏再过一帧）后，再执行原有 `stopPlaybackSession()` 停播清理与导航出栈；`PLAYER_EXIT_ROTATION_FALLBACK_MS` 超时兜底直接退出。回转落定前不提前停播、不出栈。
  3. `PlayerOrientationEffects` 将还原目标与退出回转合并为 `PlayerOrientationRestore`（`disposeTarget` 离场还原、`exitTarget` 非空表示退出回转进行中），并保留既有 `DisposableEffect(activity, orientation, isInPip, sessionOverride, windowSize)` 窗口尺寸重判语义。

## 2. 验收证据（绝对路径）

逐帧截图由 `PlayerTransitionEvidenceTest`（`-e q6Capture true`，冻结 Compose 测试时钟按 `advanceTimeBy(16L)` 逐帧推进（帧间隔约 16ms；测试时钟按帧对齐时会出现同帧重复或相邻帧 ±1 帧相位差）并用 `uiAutomation` 执行 `screencap -p` 整屏抓帧，真实生产 `MainActivity` + `AppNavHost` + 真实 ExoPlayer 播放 `assets/q6_transition_clip.mp4`）在 emulator-5554（1080×2400，420dpi，2.625px/dp）采集；浅色与深色（`q6Appearance=dark`）各一套，每套 153 帧（enter 40 + exit 40 + landscape_player 1 + landscape_exit 72；两套动画几何一致，个别帧相位相差 0–2 帧）。

浅色：

- G-19 竖屏进入（40 帧逐帧总览（约 16ms/帧））：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_light_enter_sheet_40f.png`
- G-19 竖屏退出（40 帧逐帧总览（约 16ms/帧））：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_light_exit_sheet_40f.png`
- G-19 横屏退出回转（41 帧逐帧总览（约 16ms/帧），可见容器纵向范围 1080→2400px）：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_light_landscape_rotate_sheet_41f.png`
- G-19 横屏退出折叠（30 帧逐帧总览（约 16ms/帧），竖屏容器收缩到缩略图）：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_light_landscape_collapse_sheet_30f.png`
- G-19 关键帧：目录缩略图起点：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_light_tile_start.png`
- G-19 关键帧：进入中段：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_light_enter_mid.png`
- G-19 关键帧：播放页全屏：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_light_player_full.png`
- G-19 关键帧：退出中段：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_light_exit_mid.png`
- G-19 关键帧：落回目录缩略图：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_light_tile_landed.png`
- G-19 关键帧：横屏播放页（2400×1080，退出前稳定帧）：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_light_landscape_player.png`
- G-19 关键帧：横屏回转后折叠中段：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_light_landscape_collapse_mid.png`
- G-19 关键帧：横屏退出落回缩略图：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_light_landscape_landed.png`

深色：

- G-19 竖屏进入（40 帧逐帧总览（约 16ms/帧））：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_dark_enter_sheet_40f.png`
- G-19 竖屏退出（40 帧逐帧总览（约 16ms/帧））：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_dark_exit_sheet_40f.png`
- G-19 横屏退出回转（41 帧逐帧总览（约 16ms/帧））：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_dark_landscape_rotate_sheet_41f.png`
- G-19 横屏退出折叠（30 帧逐帧总览（约 16ms/帧））：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_dark_landscape_collapse_sheet_30f.png`
- G-19 关键帧：目录缩略图起点：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_dark_tile_start.png`
- G-19 关键帧：进入中段：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_dark_enter_mid.png`
- G-19 关键帧：播放页全屏：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_dark_player_full.png`
- G-19 关键帧：退出中段：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_dark_exit_mid.png`
- G-19 关键帧：落回目录缩略图：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_dark_tile_landed.png`
- G-19 关键帧：横屏播放页（2400×1080）：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_dark_landscape_player.png`
- G-19 关键帧：横屏回转后折叠中段：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_dark_landscape_collapse_mid.png`
- G-19 关键帧：横屏退出落回缩略图：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_dark_landscape_landed.png`

说明：横屏退出原始帧 `landscape_exit_00.png` 为 Android 系统横→竖旋转瞬间的系统截图快照（浅深相同、系统旋转动画交叉淡入），未放入播放页回转总览；`landscape_player_00.png` 为点击退出前稳定横屏帧；`landscape_exit_01..41` 为 Compose 旋转过渡逐帧；`landscape_exit_42..71` 为回转落定后出栈折叠逐帧。

## 3. 相对边界实测摘要（xhdpi 实为 420dpi，2.625px = 1dp）

完整逐元素表见 `bounds-report.md`。摘要：

- **目录缩略图共享容器（起点/终点）**：x=42..523px（16.00..199.24dp，宽 482px=183.62dp），y=507..807px（193.14..307.43dp，高 301px=114.67dp），宽高比 16:10；左缘与页面 16dp 栅格左缘差 **0px / 0dp**。
- **播放页共享容器（全屏目标）**：x=0..1079px、y=0..2399px（411.43×914.29dp），四边与窗口边界差 **0px / 0dp**；横屏播放页为整屏 2400×1080px。
- **竖屏进入**：第 03 帧（静止目录）容器与缩略图边界完全一致（42,507,523,807）；第 04 帧起单调扩张（约 16ms 一帧，宽/高单步最大 71/250px，占总行程 12.4%/12.5%，无反向帧）；第 35 帧起稳定全屏（0,0,1079,2399），四边差 **0px**。
- **竖屏退出**：第 00–02 帧全屏 → 第 03 帧起单调收缩 → 第 35–39 帧稳定回到缩略图边界（42,507,523,807），四边与缩略图起点差 **0px / 0dp**。
- **横屏退出回转**：点击退出后系统先横→竖（`landscape_exit_00` 系统快照），Compose 旋转过渡帧 01–41 可见容器纵向范围 1116→2400px 单调增大（单步最大 122px = 9.5% 总行程，无反向）；期间 ExoPlayer 仍在播放（`PlayerTransitionFlowTest` 断言回转瞬间 `currentMediaItem != null`），回转落定后才停播与出栈。
- **横屏退出折叠**：帧 42–71 折叠自 (2,22,1055,2330) 单调收缩到 (42,507,523,808)，与缩略图起点四边差 ≤1px（0.38dp；圆角抗锯齿取整）。
- **浅深一致**：深色主题起止边界与浅色逐帧一致（起点/终点边界差 0px；退出单步最大约 19.0–21.7%，个别帧因测试时钟对齐相位相差 1–2 帧）。
- 静止态未改动任何屏布局：`verifyRoborazziDebug` 全量通过，既有截图基线无改动。

## 4. 行为与结构验证

- `PlayerTransitionFlowTest`（androidTest，2 个用例，生产 `MainActivity` + `OneFrameApplication.container` 真实 Room/ExoPlayer，导入缓存中的 `assets/q6_transition_clip.mp4` 视频）：
  - 竖屏：首页 → 目录 → 点击视频进入播放页（真实播放中）→ 点击顶栏返回 → 目录页媒体卡可见、播放器 `currentMediaItem == null` 且停止。
  - 横屏：进入播放页 → 顶栏全屏按钮切横屏（窗口配置 `ORIENTATION_LANDSCAPE`）→ 点击返回 → 轮询直到 `ORIENTATION_PORTRAIT` 的瞬间断言 `currentMediaItem != null`（回转落定前未停播/未出栈），随后目录媒体卡可见、播放器停止、窗口保持竖屏。
- `PlayerTransitionEvidenceTest`（androidTest，默认 `Assume` 跳过；仅 `-e q6Capture=true` 时逐帧采集，支持 `-e q6Appearance=dark`）。
- `PlayerExitRotationPolicyTest`（6 个用例）：角度映射（45/135/225/315 边界与 -1/360 非法）、锁定横竖屏还原方向覆盖、自动旋转跟随物理朝向（含 UNKNOWN 回退）、关闭自动旋转跟随用户旋转锁定、需回转仅有横屏窗口且还原为竖屏、无需回转矩阵与 1500ms 兜底常量。
- `MediaSharedTransitionPolicyTest`（2 个用例）：共享容器 key 稳定唯一与非正 mediaId 拒绝；`isPlayerRoutePair` 与 `enterRouteTransition/exitRouteTransition` 播放页路由对仅淡入淡出、普通路由透传传入页面转场。
- 既有 `NavigationTransitionsAndRoutesTest`、`RootTabShellGateTest`、`PlayerGestureFixRegressionTest`、`Q5HomeRedesignTest`、`AppMediaCardConvergenceGateTest`、`MediaBadge*`、`Folder*`、`Player*` 等 3472 个 Debug 单测全部通过，未放宽任何既有断言或阈值。

## 5. 门禁结果

- `scripts/preflight.sh`：通过（docs-gate、design-adoption-audit、脚本单测、ux-static-audit、商店素材、版本一致性、`testDebugUnitTest`、`lintDebug`）。
- `./gradlew :app:testReleaseUnitTest`：通过。
- `./gradlew :app:connectedDebugAndroidTest`：通过（emulator-5554，134 tests，1 skipped（仅取证测试按假设跳过），0 failed）。
- `./gradlew :app:detekt :app:ktlintCheck`：通过（`config/detekt/baseline.xml` 仅对既有条目按签名变化重键（`AppMediaCard`/`MediaListRow`/`MediaListRowMain` 的 4 条参数/长方法条目按新增 `mediaSharedTransitionId` 参数重键，`AppNavHost` 的 1 条 LongMethod 因抽出私有 `AppNavHostContent` 重键，共 5 条、条目总数 1252 未变）；新增问题全部以代码消除）。
- `./gradlew :app:verifyRoborazziDebug`：通过（基于最新 `origin/main` ca65cef2，既有基线无改动）。
- `./gradlew :app:koverXmlReportDebug && python3 scripts/coverage-ratchet.py --check`：通过（无包低于基线）。
- `python3 scripts/docs-gate.py`：通过。

## 6. 改动文件清单

主源码：

- `app/src/main/java/com/liyifan/oneframe/ui/navigation/MediaSharedTransition.kt`（新增）
- `app/src/main/java/com/liyifan/oneframe/ui/navigation/AppNavHost.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/navigation/PageTransitions.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/navigation/CLAUDE.md`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerExitRotationPolicy.kt`（新增）
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerDeviceOrientation.kt`（新增）
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerRoute.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerScreen.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerScreenSessionEffects.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerScreenLayout.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerViewModel.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/CLAUDE.md`
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppMediaCard.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/components/MediaListRow.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/components/CLAUDE.md`
- `app/src/main/java/com/liyifan/oneframe/ui/folder/FolderMediaGridTile.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/folder/FolderMediaItems.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/folder/CLAUDE.md`
- `app/src/main/java/com/liyifan/oneframe/ui/home/HomeHeroCard.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/home/CLAUDE.md`

测试、基线与文档：

- `app/src/test/java/com/liyifan/oneframe/ui/player/PlayerExitRotationPolicyTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/ui/player/CLAUDE.md`
- `app/src/test/java/com/liyifan/oneframe/ui/navigation/MediaSharedTransitionPolicyTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/ui/navigation/CLAUDE.md`
- `app/src/androidTest/java/com/liyifan/oneframe/flow/PlayerTransitionFlowTest.kt`（新增）
- `app/src/androidTest/java/com/liyifan/oneframe/flow/PlayerTransitionEvidenceTest.kt`（新增）
- `app/src/androidTest/assets/q6_transition_clip.mp4`（新增，6s 320×180 测试视频，72KB）
- `app/src/androidTest/java/com/liyifan/oneframe/flow/CLAUDE.md`
- `config/detekt/baseline.xml`（仅重键 4 条既有条目）
- `docs/design-system.md`（v3.29：§7.2 增加播放页 ↔ 媒体库共享容器转场规范与变更记录）
- `docs/backlog/redesign-2026-12/q6-transition-2026-12-29/README.md`
- `docs/backlog/redesign-2026-12/q6-transition-2026-12-29/bounds-report.md`
- `docs/backlog/redesign-2026-12/q6-transition-2026-12-29/redline-self-check.md`
- `docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/`（24 张浅/深逐帧总览与关键帧）

## 7. 边界与未覆盖

- 共享容器接线范围为目录网格卡、目录列表行（手机/平板路径）与首页继续观看 Hero 卡；首页最近/收藏轨道卡、搜索/历史/收藏/隐藏页列表行与 TV 组件未挂共享容器，其进入/退出播放页复用播放页路由对淡入淡出转场（无位移、无跳变），不参与缩略图展开/收缩。
- 转场本身不新增 Roborazzi golden（静止态像素零变化；逐帧证据由 `PlayerTransitionEvidenceTest` 在模拟器按需生成，CI 默认跳过）。
- 真机物理旋转（陀螺仪/自动旋转）路径由 `PlayerExitRotationPolicy` 纯规则与模拟器 `OrientationEventListener` 路径覆盖；无传感器设备的 `UNKNOWN` 兜底由 1500ms 超时保证可退出。
