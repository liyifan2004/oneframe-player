---
meta:
  mode: Q10 按压反馈统一与继续播放卡片圆角白线批次（G-35、G-29）交付说明
  branch: redesign/q10-press-feedback
  created: 2026-12-31
---

# Q10 按压反馈统一与卡片圆角白线批次交付说明

依据：`docs/backlog/redesign-2026-12/15-feedback-2026-12-30.md`（G-35、G-29）与 `13-feedback-2026-12-28.md` 第 0 节通用纪律。只改按压反馈与继续播放卡片圆角裁切，不改其他屏视觉与交互流程。

## 1. 根因与修法

- **G-35 按压态全应用统一**：
  1. 根因：按压反馈分裂成三套视觉——`AppClickableSurface`/`AppCard`/`MediaListRow`/`AppIconButton`/`AppFocusIconButton` 以 `surfaceSunken` 或容器色替换绘制整块底色，其中 Hero 继续播放/下一个按钮按压切 78% 黑 `OverlayControlPressed` 整块变黑、历史行绘制左右 16dp 内缩+上下 4dp 内缩+16dp 大圆角灰块、设置入口行按 18dp 大圆角切 `surfaceSunken`；文件夹卡圆角衬底内叠 12dp 圆角矩形按压层形成圆形与圆角矩形嵌套；播放器中心播放键同时做 0.72 透明度变暗与覆盖层叠层。
  2. 在 `ui/theme/AppFocusIndication.kt` 抽出共享 `drawAppPressOverlay`（16% accent + 12% onAccent 圆角矩形，唯一按压层实现），新增 `AppPressIndication` 与 `rememberAppPressIndication(cornerRadius)` 只绘制同一按压覆盖层、不画焦点环；`AppFocusIndication` 复用同一绘制函数。
  3. 边界等于控件边界的组件直接启用共享覆盖层并移除自绘底色：`AppClickableSurface`、`AppCard`、`MediaListRow`（主点击行 12dp 圆角、不含右侧独立菜单列）、`AppTextButton`。
  4. 触控热区与视觉盒分离的组件把按压层挂到视觉盒自身形状边界内：`AppButton`（44/40dp 视觉盒 12dp 圆角）、`AppButtons` 旧主次按钮（44dp）、`AppIconButton`（40dp 视觉盒，圆形变体 `circular = true` 用圆形）、`AppFocusIconButton`（40dp 视觉盒 12dp 圆角，移除 `pressedContainerColor`）、`ChoiceChip`/`FilterToggleChip`（芯片视觉盒）、`AppCheckbox`（20dp 图形盒）、`AppRadio`（20dp 圆形图形盒）、`AppSwitch`（40×24dp 轨道）、`AppHudPill`（胶囊视觉盒）。
  5. 文件夹卡/媒体网格卡的圆形衬底更多按钮传 `AppIconButtonOptions(circular = true)`；设置入口行圆角由 `MaterialTheme.shapes.medium`（18dp）改为 `AppShapeControl` 12dp，与设置开关行（显式 `rememberAppFocusIndication(AppRadii.control, drawPressOverlay = true)`）统一 12dp 控件圆角与整行边界。
  6. 删除 `MediaOverlayTokens.OverlayControlPressed`（78% 黑）及所有 `pressedColor`/`pressedContainerColor` 底色替换；播放器底栏五按钮按压层只铺在 40dp 视觉框内，`PlayerCircleButton` 移除 0.72 透明度变暗叠层只保留 0.98 缩放 + 整圆共享按压覆盖层。
- **G-29 继续播放卡片四角白线/亮边**：
  1. 根因：`ContinueHeroCard` 根 Box 先 `.clip(RoundedCornerShape(AppRadii.card))` 做单层卡片圆角裁切，内部 `MediaThumbnail` 又以相同 `shape` 再做一次 `clip(resolvedShape)` 与背景绘制，双层圆角路径抗锯齿叠加使边界像素 alpha 衰减、透出页面底色（浅色主题为近白 #FBFBFA，形成圆角白线/亮边）。
  2. 为 `MediaThumbnail` 新增 `clipToShape: Boolean = true` 参数；`ContinueHeroCard` 传 `clipToShape = false`，封面、占位封面与渐变遮罩统一由根卡片唯一 `clip(shape)` 完成圆角裁切。

## 1.1 返工修订（PR #83 看图验收 B1–B3）

- **B1 设置入口行**：原实现所在卡片静止而 `AppClickableSurface` 对行内容与覆盖层做 0.98 缩放，导致按压层比卡片左右各短 7px（3.5dp）、上下各短 1px，内容列发生 77→84 / 703→697 位移。修订：`AppClickableSurface` 新增 `scaleOnPress: Boolean = true`，`SettingsEntryRow` 传 `scaleOnPress = false` 且形状取 `AppShapeCard` 16dp；卡片与行内容均不缩放，按压层与卡片边界四边 0px。
- **B2 设置开关行**：原实现按压层位于卡片内容盒内（相对卡片左/右内缩 32px=16dp、上/下内缩 24px=12dp）。修订：`SwitchRow` 改为行自身承载内边距（`contentPadding`，默认左右 16dp/上下 8dp；多行卡首末行由调用方传 `switchRowPadding` 保留原外缘留白），所有开关卡改为 `SettingsCard(contentPadding = PaddingValues(0.dp))`，行铺满卡片；`SwitchRow` 指示圆角改 `AppRadii.card` 16dp，按压层与卡片边界四边 0px；Q10 舞台保持原卡片尺寸（卡片仍为 x=40..759,y=203..362），入口行与开关行一致性单列为 `bounds-report.md` §2.1 判据。
- **B3 文档订正**：`bounds-report.md` 设置入口行与 `redline-self-check.md` 第 3 条已改写为“卡片不缩放、行内容不缩放、按压层相对卡片内缩 左0 右0 上0 下0 px”，并补充 0.98 缩放适用范围判据；N1（历史行 624px 主点击行 + 96px 三点菜单列 = 720px 容器，三点为独立热区）写入 §2.2；N2（独立按钮/图标/卡片保留 0.98 缩放，历史行与设置入口/开关行等行控件不缩放，颜色与透明度共享同一覆盖层）写入 §2.3。

## 2. 验收截图（绝对路径）

G-35 继续播放按钮：
- 浅色按压：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q10-press-feedback/app/src/test/screenshots/q10_g35_hero_play_pressed_light_w400dp.png`
- 深色按压：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q10-press-feedback/app/src/test/screenshots/q10_g35_hero_play_pressed_dark_w400dp.png`
- 正常参考：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q10-press-feedback/app/src/test/screenshots/q10_g35_hero_normal_light_w400dp.png`、`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q10-press-feedback/app/src/test/screenshots/q10_g35_hero_normal_dark_w400dp.png`

G-35 下一个按钮：
- 浅色按压：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q10-press-feedback/app/src/test/screenshots/q10_g35_hero_next_pressed_light_w400dp.png`
- 深色按压：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q10-press-feedback/app/src/test/screenshots/q10_g35_hero_next_pressed_dark_w400dp.png`

G-35 已导入文件夹右上角三点：
- 浅色按压：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q10-press-feedback/app/src/test/screenshots/q10_g35_folder_more_pressed_light_w400dp.png`
- 深色按压：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q10-press-feedback/app/src/test/screenshots/q10_g35_folder_more_pressed_dark_w400dp.png`
- 正常参考：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q10-press-feedback/app/src/test/screenshots/q10_g35_folder_more_normal_light_w400dp.png`、`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q10-press-feedback/app/src/test/screenshots/q10_g35_folder_more_normal_dark_w400dp.png`

G-35 播放历史每个视频行：
- 浅色按压：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q10-press-feedback/app/src/test/screenshots/q10_g35_history_pressed_light_w400dp.png`
- 深色按压：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q10-press-feedback/app/src/test/screenshots/q10_g35_history_pressed_dark_w400dp.png`
- 正常参考：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q10-press-feedback/app/src/test/screenshots/q10_g35_history_normal_light_w400dp.png`、`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q10-press-feedback/app/src/test/screenshots/q10_g35_history_normal_dark_w400dp.png`

G-35 设置页每个设置项（入口行 + 开关行）：
- 入口行浅色按压：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q10-press-feedback/app/src/test/screenshots/q10_g35_settings_entry_pressed_light_w400dp.png`
- 入口行深色按压：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q10-press-feedback/app/src/test/screenshots/q10_g35_settings_entry_pressed_dark_w400dp.png`
- 开关行浅色按压：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q10-press-feedback/app/src/test/screenshots/q10_g35_settings_switch_pressed_light_w400dp.png`
- 开关行深色按压：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q10-press-feedback/app/src/test/screenshots/q10_g35_settings_switch_pressed_dark_w400dp.png`
- 正常参考：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q10-press-feedback/app/src/test/screenshots/q10_g35_settings_normal_light_w400dp.png`、`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q10-press-feedback/app/src/test/screenshots/q10_g35_settings_normal_dark_w400dp.png`

G-29 继续播放卡片四角放大图（真实缩略图 Hero 卡片原图：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q10-press-feedback/app/src/test/screenshots/q10_g29_hero_image_light_w400dp.png`、`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q10-press-feedback/app/src/test/screenshots/q10_g29_hero_image_dark_w400dp.png`）：
- 浅色四角放大：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q10-press-feedback/docs/backlog/redesign-2026-12/q10-press-feedback-2026-12-31/screenshots/q10_g29_hero_corners_light.png`
- 深色四角放大：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q10-press-feedback/docs/backlog/redesign-2026-12/q10-press-feedback-2026-12-31/screenshots/q10_g29_hero_corners_dark.png`

证据测试：`app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q10RedesignScreenshotTest.kt`（Roborazzi record/verify，q10_* 共 22 张 PNG）与 `app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q10PressFeedbackPixelTest.kt`（7 个像素实测门禁，普通单测执行）。

## 3. 逐项实测（xhdpi，2px = 1dp）

完整表与相对边界见 `bounds-report.md`，四条红线自检见 `redline-self-check.md`。摘要：

- **继续播放按钮**：正常 accent 控件 232×96px（116×48dp，x=64..295,y=328..423）；按压差异区域（共享覆盖层 + 0.98 缩放）232×96px，被压控件实绘 228×94px（x=66..293,y=329..422，宽比 228/232=0.983、中心偏移 ≤0.5px）；填充率 0.979，等效圆角 11.61/11.62dp（浅/深），四角像素未变化；按压背景 浅 (176,80,8)→(184,98,33) 亮度比 1.27、深 (240,122,46)→(219,112,43) 亮度比 0.82，非黑实块。
- **下一个按钮**：按压差异区域 202×94px（x=314..515,y=329..422，101×47dp）；填充率 0.977-0.978，等效圆角 11.03/11.19dp，四角未变化；按压背景 浅 (27,27,27)→(74,59,47) 色度 27、深 (6,6,6)→(46,27,14) 色度 32，暖调单层覆盖。
- **文件夹右上角三点**：按压差异区域 78×78px（x=297..374,y=57..134，39×39dp），圆形填充率 0.791/0.796（π/4=0.785），等效圆半径 19.57/19.63dp（40dp 视觉圆 × 0.98 / 2 = 19.6dp）；四角像素未变化，外围圆形衬底未扩散，无圆角矩形套圆形。
- **播放历史行**：按压差异区域 624×156px（x=40..663,y=32..187），与主点击行边界 0px 差（左侧 40、顶部 32、底部 187 均与行容器重合，右侧 663 停在三操作菜单列左缘，菜单列 x=664..759 差异像素 0）；填充率 0.995，等效圆角 11.88dp，角落未变化；背景 浅 (251,251,250)→(239,224,212) 色度 27、深 (27,26,24)→(62,42,27) 色度 35（暖调覆盖而非灰色阴影）。
- **设置入口行**：按压差异 720×139px（x=40..759,y=32..170），与卡片边界四边 0px；卡片与内容均不缩放（标题列 73..250、chevron 702..713 按压前后不变）；填充率 0.9915，等效圆角 15.73/15.77dp（卡片 16dp），角落未变化；背景 浅 (255,255,255)→(242,227,215)、深 (37,35,33)→(69,49,34)。
- **设置开关行**：按压差异 720×160px（x=40..203..759..362 即 x=40..759,y=203..362），与卡片边界四边 0px；行内容不缩放（标题列 77..220、开关列 640..719 按压前后不变）；填充率 0.9924/0.9923，等效圆角 15.96/16.05dp（卡片 16dp）；背景与入口行同色同暖调。
- **G-29 Hero 四角**：卡片边界 x=32..767,y=32..447（368×208dp，圆角 32px=16dp）；四角弧内（距圆心 ≤31.5px，各角 774 像素）最大亮度 浅 11.14/11.14/12.14/12.35、深 9.14/9.14/7.35/8.14（0–255），圆角外侧与页面底色偏差像素 0；浅/深放大图无白线/亮边。

## 4. 行为与结构验证

- `PressFeedbackPolicyTest`：3 个用例（共享 token、逐控件挂载边界与全 ui/ 禁止整块底色替换、主题 LocalIndication 不引入 ripple）。
- `MediaOverlayTokensGateTest`：遮罩按压层最坏合成底上纯白一级/次级图标文字对比度 ≥4.5:1，按压背景相对亮度 ≥0.06。
- 更新既有门禁到统一按压策略：`ComponentRound19GateTest`、`ComponentRound20GateTest`、`ChipFocusGateTest`、`DesignPrincipleSeparationGateTest`、`AppMediaCardConvergenceGateTest`、`FolderMetaAndActionGateTest`、`Q5HomeRedesignTest`、`PlayerChromePolishTest`（未放宽阈值或基线数字）。
- `Q10PressFeedbackPixelTest`：8 个像素门禁，直接量取 q10_* 截图差异区域边界、等效圆角、圆形填充率、按压背景亮度、G-29 四角内侧亮度，以及设置入口/开关行贴卡 0px、内容不位移与两者一致性。
- `Q10RedesignScreenshotTest`：新增 22 张 q10_* 浅深证据截图；受 G-29 裁切修正与按压态统一的既有基线已基于最新 main 重录。

## 5. 门禁结果（返工后 head）

- `scripts/preflight.sh`：通过（docs-gate、design-adoption-audit、脚本单测、ux-static-audit、商店素材、版本一致性、`testDebugUnitTest`、`lintDebug`）。
- `./gradlew :app:testReleaseUnitTest`：通过。
- `./gradlew :app:verifyRoborazziDebug`：通过（设置入口行/开关行四张按压证据截图重录，既有基线无变化）。
- `./gradlew :app:ktlintCheck :app:detekt`：通过（`config/detekt/baseline.xml` 仅按 `AppClickableSurface` 新增 `scaleOnPress` 参数重键 1 条既有条目，条目数不变）。
- `python3 scripts/docs-gate.py`：通过（设计规范 version 3.33）。
- 说明：首个 head 曾在 emulator-5556 q10_api34 运行 `./gradlew :app:connectedDebugAndroidTest` 通过（Finished 138 tests，1 skipped 既有 `PlayerTransitionEvidenceTest.capture_g19_transition_frames`，0 failed）；本次返工按硬要求复跑 preflight、testReleaseUnitTest、verifyRoborazziDebug 与静态检查。

## 6. 改动文件清单

主源码：
- `app/src/main/java/com/liyifan/oneframe/ui/theme/AppFocusIndication.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/theme/Color.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppClickableSurface.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppCard.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppButton.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppButtons.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppIconButton.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppFocusIconButton.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppCheckbox.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppRadio.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppSwitch.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppHudPill.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/components/ChoiceChip.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/components/FilterChips.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/components/MediaListRow.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/components/MediaThumbnail.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/components/tv/TvCard.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/components/tv/TvMediaListRow.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/home/HomeHeroCard.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/home/HomeComponents.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/folder/FolderMediaGridTile.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/folder/FolderMediaItemMenu.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/settings/SettingsComponents.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/settings/SettingsPlaybackPage.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/settings/SettingsLibraryPage.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/settings/SettingsGesturesPage.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/settings/PlayerGestureSettingsSection.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerControls.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerBottomChrome.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerCenterControls.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerLockOverlay.kt`
- 模块 L2 文档：`ui/components/CLAUDE.md`、`ui/theme/CLAUDE.md`、`ui/home/CLAUDE.md`、`ui/settings/CLAUDE.md`、`ui/player/CLAUDE.md`

测试、配置与文档：
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q10RedesignScreenshotTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q10PressFeedbackPixelTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/ui/theme/PressFeedbackPolicyTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/theme/MediaOverlayTokensGateTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/components/ComponentRound19GateTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/components/ComponentRound20GateTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/components/ChipFocusGateTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/components/DesignPrincipleSeparationGateTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/components/AppMediaCardConvergenceGateTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/folder/FolderMetaAndActionGateTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/home/Q5HomeRedesignTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/player/PlayerChromePolishTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/settings/SettingsSwitchRowStructureTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/CLAUDE.md`
- `app/src/test/java/com/liyifan/oneframe/ui/theme/CLAUDE.md`
- `app/build.gradle.kts`（Roborazzi 名单新增 `Q10RedesignScreenshotTest`）
- `config/detekt/baseline.xml`（仅按签名变化重键 `AppClickableSurface`/`AppFocusIconButton`/`MediaThumbnail` 三条，条目数不变）
- `docs/design-system.md`（version 3.33）
- `docs/backlog/redesign-2026-12/q10-press-feedback-2026-12-31/README.md`
- `docs/backlog/redesign-2026-12/q10-press-feedback-2026-12-31/bounds-report.md`
- `docs/backlog/redesign-2026-12/q10-press-feedback-2026-12-31/redline-self-check.md`
- `app/src/test/screenshots/q10_*`（22 张新增）、`q1_g02_*`/`q1_g03_*`/`q5_g15_*`/`home_*` 受影响既有基线重录
