---
meta:
  mode: Q6 转场批次（G-19）交付说明
  branch: redesign/q6-transition
  created: 2026-12-29
  updated: 2026-12-29（看图验收阻断项修复返工）
---

# Q6 转场批次交付说明

依据：`docs/backlog/redesign-2026-12/13-feedback-2026-12-28.md` 第 1 节 G-19 与第 3 节 Q6（G-19 播放页 ↔ 媒体库共享元素/容器转场，横屏退出连贯）。只改导航转场、播放页退出与首页/目录缩略图共享容器接线及验收阻断项，不改其他屏布局与交互。

## 1. 根因与修法

- **G-19 转场生硬（无共享元素/容器转场）**：
  1. 新增 `ui/navigation/MediaSharedTransition.kt`：`MediaSharedTransitionRoot` 在 `AppNavHost` 外层提供 `SharedTransitionLayout`；`MediaSharedRouteHost` 为首页、目录与播放页路由注入路由级 `AnimatedVisibilityScope`、全局转场进行中标记 `LocalMediaSharedTransitionActive` 与当前路由离场标记 `LocalMediaSharedTransitionLeaving`（`targetState == PostExit`）；`rememberMediaSharedContainerModifier` 为库内正 `mediaId` 生成同 key 的 `sharedBounds`（key = `media-shared-container-<mediaId>`）：边界弹簧 `Motion.mediumSpring<Rect>()`、内容淡入 `Motion.Enter.spec` / 淡出 `Motion.Exit.spec`、`ResizeMode.scaleToBounds(Crop, Center)` 与 `OverlayClip(缩略图形状)`；`mediaSharedContainerKey` / `shouldShareMediaContainer` / `shouldHideSharedContainerOverlays` / `shouldHidePlayerChromeDuringSharedTransition` 为纯规则。
  2. 媒体库侧共享容器源：目录网格卡 `AppMediaCard` 与目录列表行 `MediaListRow` 新增可选 `mediaSharedTransitionId`，分别在缩略图 Box 挂载 `sharedBounds`；目录网格卡与列表行传入 `item.id`；首页继续观看 Hero 根卡片以 `rememberMediaSharedContainerModifier(primary.id, RoundedCornerShape(AppRadii.card))` 挂载共享容器（挂在 `clip(shape)` 与 `testTag(HERO_CARD_TAG)` 之后、`clickable` 之前）。
  3. 播放页侧共享容器目标：`PlayerRoute` 根 `AnimatedContent` 挂载 `rememberMediaSharedContainerModifier(state.item?.id?.takeIf { it > 0L } ?: viewModel.routeMediaId)`；`PlayerViewModel` 暴露 `internal routeMediaId`。共享转场进行中 `PlayerScreenLayout` 不挂载 `VideoSurfaceLayer`（`LocalMediaSharedTransitionActive`），转场结束后再挂载视频表面。
  4. 路由层只做淡入淡出：`PageTransitions` 新增 `enterRouteTransition` / `exitRouteTransition`（`isPlayerRoutePair` 为真时返回 `enterRootTabTransition` / `exitRootTabTransition`，否则透传普通页面转场）；`AppNavHost` 四个全局路由转场使用这两个函数，播放页路由移除原有位移转场覆盖；`AppNavHost` 改为 `MediaSharedTransitionRoot` 薄包装并委托私有 `AppNavHostContent`。
- **G-19 横屏退出不连贯**：
  1. 新增 `PlayerExitRotationPolicy.kt`（`PlayerDeviceOrientation`、`PlayerRotationSettings`、`PlayerExitRotationInput`、`PlayerOrientationRestore`、`PLAYER_EXIT_ROTATION_FALLBACK_MS = 1500ms`、`deviceOrientationFromAngle`、`restoreOrientationResolvesToLandscape`、`shouldRotateBackBeforeExit`）与 `PlayerDeviceOrientation.kt`（`rememberPlayerDeviceOrientation` 以 `OrientationEventListener` 跟踪物理朝向；`readPlayerRotationSettings` 读取系统自动旋转与用户旋转锁定）。
  2. `PlayerScreen` 的退出与打开所在目录动作统一经 `runOrDeferLeave`：窗口处于横屏且还原方向最终解析为竖屏时，先置 `pendingExitAction` 并把 `PlayerOrientationRestore(exitTarget = restoreOrientation)` 传给 `PlayerOrientationEffects`；`LaunchedEffect` 等待旋转过渡开始并落定后执行停播清理与导航；超时兜底直接退出。
  3. `PlayerOrientationEffects` 将还原目标与退出回转合并为 `PlayerOrientationRestore`（`disposeTarget`、`exitTarget`），保留 `DisposableEffect(activity, orientation, isInPip, sessionOverride, windowSize)` 窗口尺寸重判语义。
- **看图验收阻断项一（缩略图 Finished 角标被共享容器 Crop 硬裁出残字）**：
  - 根因：`ResizeMode.scaleToBounds(Crop, Center)` 把媒体侧整个缩略图 Box（含 `WatchStatusBadge`、`DurationBadge`、进度条与叠加槽）按 `max(W/482, H/301)` 居中放大，两侧对称裁切导致左侧 Finished 角标与右侧角标出现 `ed/shed` 等渐进残段。
  - 修法：转场进行中经 `shouldHideSharedContainerOverlays` 隐藏参与共享缩略图的全部叠加层——`AppMediaCard` 隐藏 `thumbnailOverlay` 与 `MediaCardOverlays`（Finished/进度徽标、时长角标、进度条），`MediaListRow` 隐藏时长角标与进度条，`FolderMediaGridTile` 隐藏右上更多/收藏叠加行，`HomeHeroCard` 将渐变遮罩与文案/按钮层透明度置 0 只保留封面画面；转场落定后（`isTransitionActive == false`）叠加层原样恢复，静态布局与节点结构不变。中段帧容器内部只有视频画面，不再出现任何被裁残字。
- **看图验收阻断项二（横屏退出落定帧残留进度条/播放器控件，控件层淡出晚于边界）**：
  - 根因一：播放页离场时只在 `sharedBounds` 退出淡出中淡出，而容器边界弹簧仍在收缩，中段帧可见渐变残影控件；修法：`PlayerScreenLayout` 读取 `LocalMediaSharedTransitionLeaving`，当 `shouldHidePlayerChromeDuringSharedTransition(transitionActive, routeLeaving)` 为真时把内层内容与全部控件层经 `graphicsLayer { alpha = 0 }` 隐藏，只保留根容器底色；落定前控件层不再残留。
  - 根因二：目录缩略图直接使用 `item.progressFraction()`，当已看完条目（`isWatchedCompleted = true` 或片尾阈值内）重播中途退出写入 `positionMs > 0` 时，会同时显示 `Finished` 角标与续播进度条；修法：domain 新增 `MediaWatchStatusPolicy.unfinishedProgressFraction`（仅 `IN_PROGRESS` 返回进度比例，未看/已看完返回 0），目录网格 `FolderMediaGridTile` 与目录列表 `FolderMediaItems` 改用它传给缩略图进度条。**静止态渲染变更说明（按验收硬要求单独列出）**：已完成条目在 `positionMs > 0` 时不再绘制进度条（此前会与 Finished 角标同显）；其余静止态渲染零变化，Roborazzi 既有基线零改动并通过。
  - 说明：旧证据 `light_landscape_collapse_mid` 右缘疑似「半截圆形按钮」实为测试视频自带的深色圆形图案被容器右缘裁切，不是 UI 控件；本次 UI 控件层已完全隐藏。
- **顺带项（逐项闭环）**：
  1. `PlayerTransitionEvidenceTest` 仍按 `q6Capture=true` 门控，但几何/朝向/控件残留断言已移入不带门控的 `PlayerTransitionFlowTest`：横竖屏断言根内容 bounds 与窗口视图完全重合（宽度/高度差 ≤1px）且方向几何一致，退出落定后等待并断言播放器 chrome 语义标签（`player_chrome_progress` / `player_chrome_top_actions` / `player_chrome_transport`）全部消失。
  2. 两个新 androidTest 的 20 处 `timeoutMillis = 20_000L` 全部对齐仓库约定 `15_000L`；`showPlayerControlsIfHidden` 内部两处 5_000L 同步对齐 `15_000L`（见下方 CI 返工说明）。
  3. `redline-self-check.md` 与本文均补充：`config/detekt/baseline.xml` 仅 5 条既有条目签名更新、无新增豁免、条目总数 1252 未变。
- **CI 第二轮返工（run 52482087430，head 4f382dd7，line 226 超时）**：
  - 根因：CI 模拟器无 GPU（整轮 13m24s，远慢于本地 6m），测试 6s 视频片段在横屏切换后的主线程卡顿（`Skipped 85 frames`）与约 3s 的 `activityOrientation()` waitForIdleSync 阻塞期间继续真实播放并**播完进入终态**（logcat：`AudioTrack stop position 6026`），`chromeAvailable=false` 隐藏顶栏与退全屏按钮；同时控件自动隐藏，导致 `waitUntil { hasNodeWithContentDescription(exitFullscreenLabel) }` 在 15s 内永远不满足。不是等待预算不足（20s 同样永远不满足），也不是 `AppLocale` 旋转修复回退。
  - 修法（改确定状态，不靠时间碰运气）：`waitForPlaybackStarted` 取得引擎后即设置 `Media3 Player.REPEAT_MODE_ONE`，测试片段循环播放不进入终态；横屏切换并 `waitForIdle()` 后先调用 `showPlayerControlsIfHidden()` 重新唤出控制层，再等待退全屏按钮；`showPlayerControlsIfHidden` 内部等待与其余条件统一 15_000L。本地通过临时在横屏等待前注入 7s 延迟（模拟无 GPU CI 卡顿）复现原 line 226 超时，修复后同一延迟下通过；移除临时延迟后用例与全量套件通过。
  - 未把任何断言超时放宽到 20s，也未删除或跳过用例；证据图与 Roborazzi 基线均未改动。

## 2. 验收证据（绝对路径）

逐帧截图由 `PlayerTransitionEvidenceTest`（`-e q6Capture true`，冻结 Compose 测试时钟按 `advanceTimeBy(16L)` 逐帧推进（帧间隔约 16ms；测试时钟帧对齐时相邻帧出现同帧重复或 ±1 帧相位差，实际状态步进约 16–32ms）并用 `uiAutomation` 执行 `screencap -p` 整屏抓帧，真实生产 `MainActivity` + `AppNavHost` + 真实 ExoPlayer 播放 `assets/q6_transition_clip.mp4`）采集：emulator `q6_api34`（API 34，1080×2400，420dpi，2.625px/dp，**触屏输入模式**：避免模拟器硬件键盘把焦点环/提示气泡带入静止落定帧），浅色与深色（`q6Appearance=dark`）各一套，每套 206 帧（`tile_start` 1 + enter 40 + exit 55 + `landscape_player` 1 + `landscape_exit` 107 + 落定静止帧 2）。转场落定静止帧（`tile_landed_settled`、`landscape_landed_settled`）在转场完全结束后回到首页再进入同一目录页采集，保证与 `tile_start` 同源且无焦点环/气泡伪影。

浅色（浅色与深色均重出，文件名保持前缀不变）：

- G-19 竖屏进入（40 帧逐帧总览（约 16ms/帧））：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_light_enter_sheet_40f.png`
- G-19 竖屏退出（40 帧逐帧总览（约 16ms/帧））：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_light_exit_sheet_40f.png`
- G-19 横屏退出回转（41 帧逐帧总览（约 16ms/帧，帧 01–41））：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_light_landscape_rotate_sheet_41f.png`
- G-19 横屏退出折叠（30 帧逐帧总览（约 16ms/帧，帧 42–71））：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_light_landscape_collapse_sheet_30f.png`
- G-19 关键帧：目录缩略图起点（无 Finished 角标）：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_light_tile_start.png`
- G-19 关键帧：进入中段（enter_10）：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_light_enter_mid.png`
- G-19 关键帧：播放页全屏（exit_00）：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_light_player_full.png`
- G-19 关键帧：退出中段（exit_08，无角标残字/无控件残留）：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_light_exit_mid.png`
- G-19 关键帧：落回目录缩略图（静止落定帧，Finished 角标完整、无进度条/控件）：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_light_tile_landed.png`
- G-19 关键帧：横屏播放页（2400×1080）：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_light_landscape_player.png`
- G-19 关键帧：横屏回转后折叠中段（landscape_exit_50，无角标残字/无控件残留）：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_light_landscape_collapse_mid.png`
- G-19 关键帧：横屏退出落回缩略图（静止落定帧）：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_light_landscape_landed.png`

深色：

- G-19 竖屏进入（40 帧逐帧总览）：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_dark_enter_sheet_40f.png`
- G-19 竖屏退出（40 帧逐帧总览）：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_dark_exit_sheet_40f.png`
- G-19 横屏退出回转（41 帧逐帧总览）：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_dark_landscape_rotate_sheet_41f.png`
- G-19 横屏退出折叠（30 帧逐帧总览）：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_dark_landscape_collapse_sheet_30f.png`
- G-19 关键帧：目录缩略图起点：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_dark_tile_start.png`
- G-19 关键帧：进入中段（enter_09）：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_dark_enter_mid.png`
- G-19 关键帧：播放页全屏：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_dark_player_full.png`
- G-19 关键帧：退出中段（exit_08）：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_dark_exit_mid.png`
- G-19 关键帧：落回目录缩略图（静止落定帧）：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_dark_tile_landed.png`
- G-19 关键帧：横屏播放页（2400×1080）：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_dark_landscape_player.png`
- G-19 关键帧：横屏回转后折叠中段（landscape_exit_51）：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_dark_landscape_collapse_mid.png`
- G-19 关键帧：横屏退出落回缩略图（静止落定帧）：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q6-transition/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_dark_landscape_landed.png`

说明：`landscape_exit_00` 为 Android 系统横→竖旋转瞬间截图快照；`landscape_exit_01..41` 为 Compose 旋转过渡逐帧；`landscape_exit_42..106` 为回转落定后出栈折叠及叠加层复现逐帧（折叠落定约在 71 帧，叠加层在 sharedBounds 转场结束时恢复约 87 帧）；落定静止帧在转场结束后采集。

## 3. 相对边界实测摘要（420dpi，2.625px = 1dp）

完整逐元素表见 `bounds-report.md`。摘要：

- **目录缩略图共享容器（起点/终点/落定）**：x=42..523px、y=507..807px（482×301px = 183.62×114.67dp，16:10）；左缘与 16dp 栅格差 **0px / 0dp**。
- **缩略图内部元素相对边界（浅深一致）**：Finished 角标胶囊 (53,518)-(227,569) 175×52px，距缩略图左/上各 11px=4.19dp（4dp token +0.19dp）；时长角标胶囊约 (390,724)-(503,781) 114×58px，距右 20px=7.62dp（8dp token −0.38dp）、距下 26px=9.90dp（10dp token −0.10dp）；更多按钮圆形 (397,528)-(502,633) 105×105px=40dp，距右/上各 21px=8.00dp（0dp 差），白色三点中心 (450,580) 与圆心 (449.5,580.5) 差 **≤0.5px**；Finished 条目进度条 **0px**（accent/track 像素计数均 0，与 tile_start 一致）。
- **转场中段容器内部元素**：`light/dark_exit_mid` 容器 (25,297,754,1468)、`light_collapse_mid` (33,401,639,1141)、`dark_collapse_mid` (35,425,612,1063) 内角标底色、accent 进度条、轨道灰、白色控件像素计数全部 **0**（深色 exit_mid 仅有 14 个零散非连续底色像素且目标角标区域 0）。
- **播放页全屏容器**：竖屏 `0..1079 × 0..2399`、横屏 `2400×1080`，四边与窗口差 **0px / 0dp**；完整播放器进度条（player_full）横向 x=43..1037（995px=379.05dp），距容器左右各 42px=16.00dp（0dp 差），轨道 y=2133..2141，白色滑块 31×31px 中心 (1010,2137)。
- **竖屏进入**：起 (42,507,523,807) → 止 (0,0,1079,2399)，起止四边差 **0px**；单调扩张，无反向帧；测试时钟帧对齐下单向步进约 16–32ms。
- **竖屏退出**：起 (0,0,1079,2399) → 止 (42,507,523,807)，四边差 **0px / 0dp**；单调收缩。
- **横屏退出回转**：帧 01–41 容器纵向范围从 660..1739 单调扩展到 0..2399（中心 y=1199.5px 对齐窗口中心 **0px**）；浅深一致。
- **横屏退出折叠**：帧 42 全屏 → 帧 43 (6,68,1006,2186) 单调收缩 → 帧 71 (42,507,523,808) → 帧 75+/静止落定 (42,507,523,807)，与起点四边差 ≤1px（0.38dp 圆角抗锯齿取整）。
- **静止态**：Roborazzi 既有基线文件零改动且全量通过；唯一静止态渲染变更为已完成条目不绘制进度条（见 §1 阻断项二说明）。

## 4. 行为与结构验证

- `PlayerTransitionFlowTest`（androidTest，2 个用例，生产 `MainActivity` + `OneFrameApplication.container` 真实 Room/ExoPlayer，导入缓存 `assets/q6_transition_clip.mp4`，播放开始即设置 `REPEAT_MODE_ONE` 防止 CI 慢机下片段播完进入终态，超时统一 15_000L）：
  - 竖屏：首页 → 目录 → 点击视频进入播放页（真实播放中）→ 点击顶栏返回 → 目录页媒体卡可见、等待并断言播放器 chrome 语义（`player_chrome_progress`/`player_chrome_top_actions`/`player_chrome_transport`）全部消失、播放器 `currentMediaItem == null` 且停止。
  - 横屏：进入播放页 → 顶栏全屏按钮切横屏（`ORIENTATION_LANDSCAPE`）→ `waitForIdle()` 后经 `showPlayerControlsIfHidden()` 确保控制层可见，再等待退全屏按钮 → 断言根内容 bounds 与窗口视图宽高差 ≤1px 且为横向几何；点击返回 → 回转瞬间断言 `currentMediaItem != null` → 目录可见、播放器 chrome 语义清零、播放器停止、窗口与根内容恢复竖向几何且铺满窗口。
- `PlayerTransitionEvidenceTest`（androidTest，默认 `Assume` 跳过；仅 `-e q6Capture=true` 时逐帧采集 206 帧并渲染落定静止帧，支持 `-e q6Appearance=dark`）。
- `PlayerExitRotationPolicyTest`（6 个用例）：角度映射、方向还原、需回转矩阵与 1500ms 兜底常量。
- `MediaSharedTransitionPolicyTest`（3 个用例）：共享容器 key 稳定唯一与非正 mediaId 拒绝；转场进行中隐藏库内叠加层与播放页离场隐藏控件层规则；`isPlayerRoutePair` 与 `enterRouteTransition/exitRouteTransition` 播放页路由对仅淡入淡出、普通路由透传。
- `MediaWatchStatusPolicyTest`（3 个用例）：新增 `unfinishedProgressFraction` 仅观看中返回比例、已看完/未看/未知时长返回 0。
- 既有 `NavigationTransitionsAndRoutesTest`、`RootTabShellGateTest`、`PlayerGestureFixRegressionTest`、`Q5HomeRedesignTest`、`AppMediaCardConvergenceGateTest`、`MediaBadge*`、`Folder*`、`Player*` 等 Debug 单测全部通过，未放宽任何既有断言或阈值。

## 5. 门禁结果

- `scripts/preflight.sh`：通过（docs-gate、design-adoption-audit、脚本单测、ux-static-audit、商店素材、版本一致性、`testDebugUnitTest`、`lintDebug`）。
- `./gradlew :app:testReleaseUnitTest`：通过。
- `./gradlew :app:verifyRoborazziDebug`：通过（既有基线零改动，未重录）。
- `./gradlew :app:connectedDebugAndroidTest`：通过（API 34 模拟器，全量用例通过）。
- `./gradlew :app:detekt :app:ktlintCheck`：通过（`config/detekt/baseline.xml` 仅对既有 5 条条目按签名变化重键——`AppMediaCard`/`MediaListRow`/`MediaListRowMain` 4 条参数/长方法条目按新增 `mediaSharedTransitionId` 参数重键、`AppNavHost` 1 条 LongMethod 因抽出私有 `AppNavHostContent` 重键，无新增豁免、条目总数 1252 未变；新增问题全部以代码消除）。
- `./gradlew :app:koverXmlReportDebug && python3 scripts/coverage-ratchet.py --check`：通过（无包低于基线）。

## 6. 改动文件清单

主源码：

- `app/src/main/java/com/liyifan/oneframe/ui/navigation/MediaSharedTransition.kt`（新增，含本轮转场期间叠加层/离场控件隐藏规则）
- `app/src/main/java/com/liyifan/oneframe/ui/navigation/AppNavHost.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/navigation/PageTransitions.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/navigation/CLAUDE.md`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerExitRotationPolicy.kt`（新增）
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerDeviceOrientation.kt`（新增）
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerRoute.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerScreen.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerScreenSessionEffects.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerScreenLayout.kt`（本轮增加离场控件层隐藏）
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerViewModel.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/CLAUDE.md`
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppMediaCard.kt`（本轮增加转场期间叠加层隐藏）
- `app/src/main/java/com/liyifan/oneframe/ui/components/MediaListRow.kt`（本轮增加转场期间角标/进度隐藏）
- `app/src/main/java/com/liyifan/oneframe/ui/components/CLAUDE.md`
- `app/src/main/java/com/liyifan/oneframe/ui/folder/FolderMediaGridTile.kt`（本轮仅观看中显示进度条 + 隐藏右上叠加行）
- `app/src/main/java/com/liyifan/oneframe/ui/folder/FolderMediaItems.kt`（本轮仅观看中显示进度条）
- `app/src/main/java/com/liyifan/oneframe/ui/folder/CLAUDE.md`
- `app/src/main/java/com/liyifan/oneframe/ui/home/HomeHeroCard.kt`（本轮转场期间透明化渐变/文案/按钮）
- `app/src/main/java/com/liyifan/oneframe/ui/home/CLAUDE.md`
- `app/src/main/java/com/liyifan/oneframe/domain/MediaWatchStatusPolicy.kt`（本轮新增 unfinishedProgressFraction）
- `app/src/main/java/com/liyifan/oneframe/domain/CLAUDE.md`

测试、基线与文档：

- `app/src/test/java/com/liyifan/oneframe/ui/player/PlayerExitRotationPolicyTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/ui/player/CLAUDE.md`
- `app/src/test/java/com/liyifan/oneframe/ui/navigation/MediaSharedTransitionPolicyTest.kt`（新增，本轮增用例）
- `app/src/test/java/com/liyifan/oneframe/ui/navigation/CLAUDE.md`
- `app/src/test/java/com/liyifan/oneframe/domain/MediaWatchStatusPolicyTest.kt`（本轮增用例）
- `app/src/androidTest/java/com/liyifan/oneframe/flow/PlayerTransitionFlowTest.kt`（新增，本轮增几何/控件残留断言并统一 15s 超时）
- `app/src/androidTest/java/com/liyifan/oneframe/flow/PlayerTransitionEvidenceTest.kt`（新增，本轮扩展落定帧采集并统一 15s 超时）
- `app/src/androidTest/assets/q6_transition_clip.mp4`（新增，6s 320×180 测试视频，72KB）
- `app/src/androidTest/java/com/liyifan/oneframe/flow/CLAUDE.md`
- `config/detekt/baseline.xml`（仅 5 条既有条目签名更新、无新增豁免）
- `docs/design-system.md`（v3.29 增共享容器转场规范；本轮增补转场期间叠加层/控件隐藏规则与变更记录）
- `docs/backlog/redesign-2026-12/q6-transition-2026-12-29/README.md`
- `docs/backlog/redesign-2026-12/q6-transition-2026-12-29/bounds-report.md`（本轮补容器内部角标/控件层相对边界）
- `docs/backlog/redesign-2026-12/q6-transition-2026-12-29/redline-self-check.md`（本轮补 detekt 基线说明）
- `docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/`（24 张浅/深逐帧总览与关键帧，本轮全部重出）

## 7. 边界与未覆盖

- 共享容器接线范围为目录网格卡、目录列表行（手机/平板路径）与首页继续观看 Hero 卡；首页最近/收藏轨道卡、搜索/历史/收藏/隐藏页列表行与 TV 组件未挂共享容器，其进入/退出播放页复用播放页路由对淡入淡出转场（无位移、无跳变），不参与缩略图展开/收缩。
- 转场期间隐藏叠加层/播放器控件层只在 `isTransitionActive`/路由离场且共享转场进行中生效，静止态节点与布局结构不变；Roborazzi 既有截图基线未改动，唯一静止态渲染变更为完成条目不再绘制缩略图进度条。
- 真机物理旋转（陀螺仪/自动旋转）路径由 `PlayerExitRotationPolicy` 纯规则与模拟器 `OrientationEventListener` 路径覆盖；无传感器设备的 `UNKNOWN` 兜底由 1500ms 超时保证可退出。
- 未合入 main、未发版。
