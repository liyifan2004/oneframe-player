---
meta:
  mode: Q13 回归核查（G-36）只读审计
  branch: redesign/q13-regression-audit
  base: origin/main 6f0893c7（v0.11.56，2027-01-01）
  created: 2027-01-01
  scope: docs/backlog/redesign-2026-12/13-feedback-2026-12-28.md 的 G-01–G-19、14-feedback-2026-12-29.md 的 G-20–G-22、12-player-chrome-fix-2026-12-28.md 的 R1–R9（含 §7 追加 R8/R9），共 31 条
---

# Q13 回归核查表（G-36）

## 0. 方法与边界

- 只读审计：未改源码、未改测试、未改门禁、未重录任何既有基线、未放宽任何断言；`git status` 在本文件写入前为空。
- 当前 main 基线校验：`./gradlew :app:verifyRoborazziDebug` 通过（48s），475 张 golden 结果 JSON 全为 `unchanged`（0 changed / 0 added / 0 removed），即仓库内既有金基线逐像素等于当前 main 的渲染输出；下文所有像素实测均针对这些已校验基线。
- 单测：`scripts/preflight.sh` 通过；因 preflight 内 `testDebugUnitTest` 命中构建缓存，追加 `./gradlew :app:testDebugUnitTest --rerun` 实跑 531 个测试类共 **3607 tests / 0 failures / 0 errors / 0 skipped**；`./gradlew :app:testReleaseUnitTest` 通过（3607 tests / 0 failures / 306 skipped 为既有假设跳过）。
- 量测方法：ImageMagick 7（`magick`）将 PNG 转 PPM，Python 逐像素扫描（非 PIL）；语义边界取当前 main 的 Compose 单测断言（已实跑通过）；源码行号取自当前 main。
- 截图表记：`S = /Users/liyifan/Projects/oneframe-player/.claude/worktrees/q13-regression-audit/app/src/test/screenshots`（下文证据列给出完整绝对路径）。
- 未执行：`connectedDebugAndroidTest`（本机唯一模拟器 `emulator-5564` 正被其他会话占用，前台为 `com.liyifan.onewake/RingActivity`，按多会话纪律未抢用、未启动新实例）；因此依赖仪器测试的条目在结论中如实标注。

## 1. 核查表 · G-01 – G-22

| 编号 | 结论 | 证据（截图绝对路径 / 实测值与量测方法） | 未验证项与原因 |
|---|---|---|---|
| G-01 | 成立 | `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q13-regression-audit/app/src/test/screenshots/q1_g01_bottom_nav_pressed_light_w400dp.png`（及 `_dark_`）。实测（PPM 按胶囊色 ±2 扫描行宽 ≥50%）：选中胶囊 x=36..163、y=1484..1547 = **128×64px = 64×32dp**；按压胶囊 x=236..363、y=1484..1547 = **128×64px = 64×32dp**，宽/高/圆角差 **0px**；两胶囊同为 surfaceSunken（浅 241,239,236 / 深 48,46,43）。源码 `RootTabShell.kt:226-232` 选中与按压共用同宽同高同色胶囊；`RootTabShellGateTest` 11/11 通过。 | 无（侧栏 rail 未单独截屏，由 `RootTabItem` 同一尺寸 token + 门禁覆盖）。 |
| G-02 | 成立 | `S/q1_g02_media_list_press_light_w400dp.png`、`S/q1_g02_media_list_long_press_light_w400dp.png`（深色同）；溢出变体 `S/q1_g02_overflow_press_light_w400dp.png`、`S/q1_g02_overflow_long_press_light_w400dp.png`。实测：按压 vs 长按浅/深像素差 **0**；单层覆盖 bbox x=4..795（792px≈396dp）、y=230..369（140px=70dp）；溢出变体覆盖仅 x=4..699（696px=348dp），右侧独立菜单列保持页面底 (251,251,250)；行内除缩略图内容与文字外仅一层均匀覆盖色 (239,224,212)（浅），无第二层嵌套矩形。`Q10PressFeedbackPixelTest` 8/8、`MediaListRow.kt:220-227` 唯一 `rememberAppFocusIndicationForShape(drawPressOverlay=true)`。 | 无。 |
| G-03 | 成立 | `S/q1_g03_player_bottom_{queue,speed,timer,volume,lock}_pressed_light_w400dp.png`（及 `_dark_`、`_w600dp_`、`_landscape_`）。实测：五按钮按压覆盖 bbox 均为 **78×78px（≈40dp 视觉框，12dp 圆角）**，y=1513..1590，x 起点 265/369/473/577/681 → 槽位节距 104px=52dp；覆盖色浅 (211,193,176)/深 (198,177,159)，每按钮仅一层，无圆形+圆角矩形嵌套；w600dp 与横屏同图覆盖像素数同为 5276。源码 `PlayerBottomChrome.kt:65-67`（`PlayerToolSlotVisual` 只挂共享 `AppPressIndication`）；`Q10PressFeedbackPixelTest`、`PlayerChromePolishTest` 7/7 通过。 | 无。 |
| G-04 | 成立 | `S/q1_g04_text_action_normal_light_w400dp.png`、`S/q1_g04_text_action_pressed_light_w400dp.png`（深色同）。实测：normal→pressed 差异 bbox 仅 (33,176)-(146,255)（「管理」`AppTextButton` 区域，8583/8551px），页面纯文本及其它区域差异 **0px**。`TextActionPolicyTest` 2/2 通过（可点按文字 = accent + 按压反馈、不按字重区分；页面正文破坏性触发统一 Neutral）；`AppTextButton.kt:52` contentColor=accent + `AppFocusIndication(drawPressOverlay=true)`。 | 无（全应用逐页归位由源码门禁锁定，未逐屏截图）。 |
| G-05 | 成立 | `S/q3_g05_portrait_light_w400dp.png`（及 `_dark_`）。实测（800×1600，2px=1dp）：进度条下方仅 **1 条内容带** y=1536..1567（Q3 改前 2 行）；时间字形左缘 x=33、行中心 y=1552.0，工具行中心 y=1551.5 → **中心差 0.5px=0.25dp ≤1dp**（同一行）；进度条 x=32..767（16..384dp）；工具字形中心 303.5/408.5/511.5/615.5/719.5 → 节距 105/103/104/104px（**51.5–52.5dp≈52dp**）；最右槽右缘 767.5≈768px=384dp。`Q3PlayerCompactTest` 8/8、`PlayerUtilityButtonRowWidthTest` 7/7 通过；`PlayerSettingsSheet.kt` 自 Q3 后未修改。 | 无。 |
| G-06 | 成立 | `S/q3_g06_landscape_light_w800dp.png`（及 `_dark_`，Q11 重录后当前值）。实测（1600×800）：顶部仅 1 条带 y=26..69 = **44px（22dp）**（Q3 129px、改前 180px）；进度条带 y=652..675（轨道顶 652 与 Q3 同）；底部行 y=736..767；进度条底→工具行顶 736−675=61px（30.5dp，与 Q3 同）；底部 chrome 占用 652→767=**116px（58dp）**；顶部+底部合计 **160px（80dp）**（Q3 245px、改前 312px）。`Q3PlayerCompactTest` 8/8（横屏预算 48/144dp、顶部单行不重叠）。 | 无（Q11 按 G-33 进一步压缩顶部，同向优化）。 |
| G-07 | 成立（按 G-09 新形态） | `S/q3_g07_speed_hud_light_w800dp.png`（及 `_dark_`）。实测（1600×800）：倍速气泡 bbox x=751..849（中心 **800.0px**），轨道 x=52..1547，50% 进度位置 (52+1547)/2=**799.5px** → 差 **+0.5px=+0.25dp ≤1dp**；气泡底 y=779 到轨道顶 y=796 间距 **16px=8dp**；屏幕中心 800px，气泡中心差 **0px**。顶部手势反馈栈：`Q3PlayerCompactTest.gesture_feedback_layer_stays_centered_under_asymmetric_cutout` 通过（左侧 40dp cutout 下锁环槽中心与根中心差 ≤1dp）。原「横屏居中 HUD」已被 G-09 改为「进度条当前进度气泡」，本屏 50% 进度恰在屏幕中心。 | 无。 |
| G-08 | 成立 | `S/q3_g08_settings_light_w400dp.png`（及 `_dark_`）。实测：首项「播放速度」字形 y=427..460（34px=17dp 完整行高），首行即满对比（浅 28,27,25 差 230；深 242,240,236 差 205），y≤426 为纯表面色无渐隐压暗。`PlayerSettingsSheet.kt` 在 `verticalScroll` 后 `.padding(top = ScrollHintTopFadeHeight)`；`Q3PlayerCompactTest.player_settings_scroll_content_reserves_top_fade_height` 通过；该文件自 Q3 后未修改。 | 无。 |
| G-09 | 成立 | `S/q4_g09_persistent_speed_light_w400dp.png`、`S/q4_g09_expanded_speed_light_w400dp.png`、`S/q4_g09_temporary_seek_light_w400dp.png`（及 `_dark_`；Q8 G-22 改色后重录，Q11 后当前值）。实测（800×1600）：① 常驻开·收起：气泡 bbox x=351..449 中心 **400.0** vs 50% 进度填充右界 399（理论 399.5）→ **+0.5px=+0.25dp**；气泡底 1579→轨道顶 1596 间距 **16px=8dp**；细条 x=52..747、y=1596..1599（2dp 贴底）。② 常驻开·展开：气泡中心 **400.0** vs 滑块白芯中心 399.5 → **+0.25dp**；气泡底 1427→轨道顶 1444 间距 **16px=8dp**。③ 常驻关·临时：气泡中心 **260.5** vs 30% 进度位置 260.5 → **0.0px**；同款临时细条 x=52..747、y=1596..1599。`Q4PlayerGestureHudTest` 10/10、`Q8GestureBubbleTest` 3/3 通过。 | 无。 |
| G-10 | 成立 | 规则与接线（当前 main 实跑）：`Q4PlayerGestureHudTest.system_bars_hide_during_gestures_and_never_reveal_on_long_press` 通过——长按 holding=true 仍隐藏、控件已显示但 `gestureInProgress=true` 仍隐藏、仅 `controlsVisible=true` 且非手势时显示、`PlayerScreenState.applyGestureInProgress/applyLongPressHolding` 状态迁移断言通过；源码 `PlayerScreenEffects.kt:282/359`（`shouldHideSystemBars` + `PlayerSystemBarsEffect`）、`PlayerGestureProgress.kt:57`（`isGestureInProgress` 覆盖指针按下/单击待定/调速/逐秒/双击累加/拖动/竖向）；`PlayerScreenEffects.kt`、`PlayerGestureProgress.kt` 自 Q4 后未修改。既有真机实拍 4 张：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q13-regression-audit/docs/backlog/redesign-2026-12/q4-gesture-hud-2026-12-29/screenshots/g10_{longpress,doubletap}_{light,dark}.png`（顶部 0..149px 与底部导航区非黑像素 0）。 | 真机系统栏实拍未在本次重拍（模拟器被其他会话占用）；逻辑与接线已由当前 main 单测覆盖。 |
| G-11 | 成立 | `S/q2_g11_portrait_light_w400dp.png`、`S/q2_g11_landscape_light_w800dp.png`（及 `_dark_`）、`S/q14_g37_multiple_light_w400dp.png`、`S/q14_g37_landscape_multiple_light_w800dp.png`。实测：竖屏面板顶 563→头部 hairline 底 787 = **224px**；q14_g37_multiple 为 675→899 = **224px**（同一定义增量 **0px**；Q14 定义下内容头部高 64.5dp）；横屏面板顶 80→hairline 289 = **209px≈210px**（内含内容 114px=57dp）；模式区为单行「播放顺序 …」+ 一行芯片，横屏无模式摘要行。`Q14QueueDurationTest` 12/12（`header_height_with_duration_matches_v01148_baseline` 64.5dp / 横屏 57dp）通过。 | 无。 |
| G-12 | 成立 | 源码：`QueueOrderStore.kt:269/275` 同步 `.commit()`；`QueueOrderIdentity.siblingFolderQueueKey`（`QueueOrderStore.kt:158`）+ `PlayerViewModel.kt:816-817` 主标识/别名双键；`QueueOrderStoreTest` 10/10、`QueueOrderPersistenceTest` 9/9 通过（含手动拖动立即持久化、跨存储实例重启保留）。当前金基线 `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q13-regression-audit/app/src/test/screenshots/q2_g12_manual_order_restored_light_w400dp.png`（及 `_dark_`）：经真实 SharedPreferences 往返恢复后顺序为「第三集、第一集、第二集、第四集」并显示「恢复自动排序」。 | 无（未真机杀进程；单测以全新存储实例模拟重启）。 |
| G-13 | 成立 | `S/q2_g13_clear_confirm_light_w400dp.png`、`S/q2_g13_cleared_light_w400dp.png`（及 `_dark_`）：列表头右侧「清空队列」文字入口；确认弹层标题「清空队列?」、正文「将移除除当前播放外的 3 个队列条目，当前播放不会中断。」、取消默认焦点 + 清空（danger 文字）；确认后仅保留当前条目。`QueueSheetInteractionTest` 11/11、`QueueOrderPersistenceTest`（`clearQueue` 仅保留当前条目并清除保存顺序/随机/撤销）通过。 | 无。 |
| G-14 | 成立 | 源码：`PlayerViewModel.kt:807-817`（`queueSortPreferenceProvider` → `sortSiblingQueue`，主键=目录队列标识、别名=兄弟队列标识）；`AppNavHost.kt:595/617` 注入 `SharedPreferencesFolderPreferencesStore` 读取持久化目录排序偏好。`QueueOrderPersistenceTest`（继续播放入口沿用目录排序偏好、目录与继续播放双向共享手动顺序）通过。当前金基线 `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q13-regression-audit/app/src/test/screenshots/q2_g14_natural_sort_light_w400dp.png`（及 `_dark_`）：队列顺序「第一集、第二集、第三集、第十集」（自然数序，非字典序）。 | 无。 |
| G-15 | 成立 | `S/q5_g15_home_light_w400dp.png`、`S/q5_g15_pressed_light_w400dp.png`（及 `_dark_`，Q10/Q17 后当前值）。实测：整卡 bbox x=32..767、y=120..532（736×413px=368×206.5dp）；常态→按压差异 bbox 与整卡边界差 **0px**，卡内变化 **302,784/303,968=99.61%**（浅）/ **302,706/303,968=99.58%**（深），卡外 **0px**；主播放/下一个/打开目录按钮各自独立。`Q5HomeRedesignTest` 5/5（真实触摸整卡播放主媒体、三内按钮独立、按压指示 Role.Button 源码门禁）、`Q10PressFeedbackPixelTest` 8/8、`Q17RedesignPixelTest`（G-45 遮罩）通过。 | 无。 |
| G-16 | 成立 | `S/q5_g16_recent_header_light_w400dp.png`（及 `_dark_`，两主题数值一致）。实测：标题「最近播放」字形 x=33..167、底 y=117；「查看全部」x=541..642、底 y=117；「清空」x=693..741、底 y=116（1px=0.5dp 抗锯齿）→ 基线差 **≤0.5dp**；两入口可见文字间距 693−642−1=**50px≈25dp**（24dp 布局 + 字距）；「清空」右缘槽 768px=384dp=内容盒右缘。`Q5HomeRedesignTest.recent_header_actions_share_title_baseline_with_uniform_insets_and_trailing_edge` 通过（Compose 基线差 0px、12dp 内边距、24dp 可见间距、384dp 右缘、48dp 触控高）。 | 无。 |
| G-17 | 成立（按 D-1 裁定不换） | 调研与裁定文档：`docs/icon-library-research.md`（Kubai 无 Android 包、动画为 JS、三档建议推荐 C 不换）；`docs/backlog/redesign-2026-12/19-decisions-2026-12-31.md` §D-1 裁定不换且不设切换项；`gradle/libs.versions.toml` 与 `app/build.gradle.kts` 无 Lottie/动态图标库依赖（grep 0 命中）；`AppIcons.kt` 仍 76 处 Lucide 引用，`AppIconsTest` 2/2 通过（24dp 视口、1.5dp 描边）。 | 无（纯文档/决策项，无运行时行为）。 |
| G-18 | 成立（按 D-2 裁定范围） | `docs/motion-system.md`（四档 95% 收敛 137/179/231/294ms、位移 8/4/16/8dp、进慢退快、无回弹、无 tween）；`docs/design-system.md` v3.39 §7 同步；实现 `ui/theme/Motion.kt`（long 260）、`ui/theme/MotionOptions.kt:33-60`；`MotionOptionsTest` 5/5、`MotionSpringFactoryTest` 3/3、`DesignPaletteTest` 9/9、`Q18MotionOptionsTest` 3/3 通过（默认关闭时逐字段等于既有 Enter/Exit 与 short/micro spring）；`S/q18_motion_{default,enhanced,long,both}_{light,dark}_w400dp.png` 8 张当前金基线 verify 通过（默认态与既有行为逐像素一致）。 | 无（按 D-2 仅设置二级页消费可选档；其余屏默认克制档沿用既有 Motion token，未逐屏重测）。 |
| G-19 | **未验证** | 现状核对（不计为结论证据）：`MediaSharedTransition.kt:65/101/108`（`SharedTransitionLayout` + `sharedBounds`）；接线仍在 `HomeHeroCard.kt:131`、`FolderMediaGridTile.kt:128`、`MediaListRow`、`PlayerRoute`、`PlayerScreenLayout`（`LocalMediaSharedTransitionActive/Leaving`）；`MediaSharedTransitionPolicyTest` 3/3、`PlayerExitRotationPolicyTest` 6/6 通过；既有 Q6 逐帧证据 `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q13-regression-audit/docs/backlog/redesign-2026-12/q6-transition-2026-12-29/screenshots/q6_g19_light_exit_mid.png` 等（2026-12-29/30 采集，早于 Q11/Q17/Q15）。 | **原因**：判据「转场连续、无跳变」需在当前 main 实跑仪器测试 `PlayerTransitionFlowTest`（androidTest，逐帧/录屏）；`emulator-5564` 被其他会话占用，未连接/未新建实例，`connectedDebugAndroidTest` 未执行。未发现回退迹象，但按只读纪律不计为成立。 |
| G-20 | 成立 | `S/q8_g20_downloading_line_light_w400dp.png`（及 `_dark_`）。实测（800×1600）：细线 y=1472..1475（**4px=2dp**）整宽 x=0..799（**400dp**）；细线顶 y=1472 = 导航条上边界（完成态同位置 y=1472 起为导航表面 255,255,255）；填充列 0..335 → **336/800=42.0%**；填充色浅 (176,80,8)/深 (240,122,46)，轨道浅 (179,179,179)/深 (92,91,90)；选中胶囊顶 y=1484，与细线底 1475 间距 **8px=4dp**，不进入胶囊区；y=1471 为页面底 (251,251,250)，无卡片/无文字。完成态 `S/q8_g20_completed_no_line_light_w400dp.png`（及 `_dark_`）y=1472..1475 为导航表面色（细线已消失）。`Q8UpdateFeedbackTest` 9/9（下载可见、完成/失败淡出消失、不进入页签区）通过。 | 无（完成/失败淡出由 Robolectric 状态切换单测覆盖，未真机实测下载）。 |
| G-21 | 成立 | 源码：`InteractionTiming.kt:36` `UpdateBannerAutoDismissMs = 5_000L`；`UpdatePrompt.kt:429-433`（LaunchedEffect 5 秒后写 `dismissedKey`）、`:526-527`（Initial 阶段 Press 取消本次计时）、`:594-598` `shouldStartUpdateBannerAutoDismiss`、退场 `fadeOut(Motion.Exit.spec)`。`Q8UpdateFeedbackTest` 9/9 通过（4.8s 仍在、5.2s 已消失、进度变化后 6s 不再出现；touch/swipe 取消计时；就绪横幅自动收起且设置页保留立即更新）。截图对比：`S/q8_g21_banner_visible_light_w400dp.png` vs `S/q8_g21_banner_auto_collapsed_light_w400dp.png`（及 `_dark_`）实测顶部非底色像素 **36,602→317**（浅）/横幅存在→消失；自动收起态底部细线加权像素 **0→1340**（浅）/ **0→1342**（深），恢复 42% 细线。 | 无（5 秒计时由 Robolectric 主时钟推进实测，未真机录屏）。 |
| G-22 | 成立 | `S/q8_g22_{speed,step_seek,double_tap}_bubble_light_w400dp.png`（及 `_dark_`）。实测气泡填充色：浅 **(176,80,8)=#B05008**、前景 (255,255,255)=#FFFFFF；深 **(240,122,46)=#F07A2E**、前景 (28,27,25)=#1C1B19；按 sRGB 相对亮度公式计算 WCAG 对比度 **5.25:1 / 6.17:1 ≥4.5:1**；三态气泡中心与进度差 **0.0–0.5px（≤1dp）**、底边距轨道顶 **16px=8dp**（见 G-09 实测）；`Q8GestureBubbleTest` 3/3 通过（3 模式×3 强调色对比 ≥4.5:1；G-09/G-10 源码不回退）。 | 无。 |

## 2. 核查表 · R1–R9（含 §7 追加 R8/R9）

| 编号 | 结论 | 证据（截图绝对路径 / 实测值与量测方法） | 未验证项与原因 |
|---|---|---|---|
| R1 | 成立（两条从属条款已被后续需求取代，见 §4） | `S/player_chrome_fix_portrait_expanded_light.png`（及 `_dark_`）实测：轨道 x=32..767（**16..384dp，与内容盒重合 0px**）；时间字形左缘 33px（+0.5dp）；标题字形左缘 33px（+0.5dp）；工具最右槽右缘 ≈768px（384dp）；轨道 y=1444..1451（4dp 高）。`S/player_chrome_fix_landscape_expanded_light.png`（及 `_dark_`）：轨道 x=32..1567（**16..784dp**）、时间左缘 33px、最右工具槽右缘 ≈1568px=784dp。`PlayerPersistentChromeAdaptationTest` 10/10、`PlayerChromeLayoutTest` 11/11 通过。 | 无。 |
| R2 | 成立（淡入淡出条款已被 G-31 取代，见 §4） | `S/player_chrome_fix_portrait_collapsed_light.png`（及 `_dark_`、`landscape_collapsed_*`）：全图非黑像素仅底部进度条 **2,784px**（800×1600）/ **5,984px**（1600×800），顶部及其它区域非黑像素 **0**（常驻态无标题/路径）；真实渲染基线 `S/player_video_persistent_{light,dark}_w400dp.png` 非底色像素 2,944=736×4（仅细线）。`PlayerPersistentChromeAdaptationTest.r2PersistentTitleLayerIsRemovedAndTitleFadesWithControls`、`.r2PersistentTitleSettingAndStringsAreRemoved` 通过（旧 `persistent_player_title` 键不再读写、无常驻标题层与字符串）；`PlayerSettingsBatchG2bTest` 5/5 通过。 | 无。 |
| R3 | 成立 | `S/player_chrome_fix_portrait_collapsed_light.png`（及 `_dark_`）实测：进度条 y=1596..1599（**4px=2dp**），底边 1599=屏幕最后一行（距底 **0px/0dp**）；上方 y=1593..1595 非黑像素 **0**（无衬底/描边/外框）；左右邻列 x=51、748 非黑像素 **0**（无端帽圆点），两端平直；填充浅 (176,80,8)/深 (240,122,46)，轨道 (77,77,77)=#808080×60% 叠黑（0.6×128=76.8→77）。真实渲染 `S/player_video_persistent_light_w400dp.png` 全图非底色像素 **2944=736×4**（仅 2dp 细线）；`S/player_landscape_persistent_light_w800dp.png` **6144=1536×4**。`PlayerPersistentChromeAdaptationTest.r3*` 3 用例、`PlayerProgressContrastTest` 5/5 通过。 | 无。 |
| R4 | 成立 | 同 R3/R1 图采样，浅/深两主题：常驻态与展开态填充色同为 (176,80,8)/(240,122,46)、轨道色同为 (77,77,77) → **色差 0%**（判据 ±2%）；展开态轨道高 8px=4dp、白色滑块存在（中心 x≈399.5），常驻态 2dp 无滑块。`PlayerPersistentChromeAdaptationTest.r3r4VideoProgressTokensAreNeutralGrayTrackWithAccentFillInBothStates` 通过。 | 无。 |
| R5 | 成立 | `S/player_evidence_active_speed_dark_w800dp.png`（倍速「2x」仅文字染 accent，无底块无描边）、`S/player_evidence_active_lock_dark_w800dp.png`（锁图标仅染 accent）、`S/player_evidence_active_timer_dark_w800dp.png`；`S/player_chrome_fix_portrait_expanded_light.png` 中 1.2× 仅 accent 文字。代码 `PlayerControls.kt:440-530`（图标/倍速/音量激活仅 `resolvedTint`/`activeTint = appDesignPalette.accent`，无 background/border）；`PlayerUtilityButtonRowWidthTest` 7/7（倍速 1.0×/1.2×/4.0× 三态 48dp 等宽）；`PlayerPersistentChromeAdaptationTest.r5UtilityButtonsActiveStateIsColorOnlyWithoutBlocksOrBorders` 通过。 | 无。 |
| R6 | 成立 | 同 R1/R8 实测：竖屏时间左缘 x=33（内容盒 32，+0.5dp）、工具字形中心 303.5/408.5/511.5/615.5/719.5（节距 **51.5–52.5dp≈52dp**）、最右槽右缘 767.5≈768px、传输组居中；横屏传输组簇中心 (511.5+1087.5)/2=**799.5 vs 屏幕中心 800（−0.25dp）**、时间左缘 33、工具簇 1103.5/1208/1311.5/1415.5/1519.5（节距 103.5–104.5px≈52dp）、最右槽右缘 1567.5≈1568px=784dp。常量 `PLAYER_PORTRAIT_TRANSPORT_EDGE = Center`（`PlayerChromeLayout`）；`PlayerChromeLayoutTest` 11/11、`PlayerRegressionsA1ToA4Test` 4/4 通过。 | 无。 |
| R7 | 成立（两条条款已被后续需求取代，见 §4） | 竖屏顶栏按钮行 y=26..69 在标题 y=121..205 上方（F-36 保持，`S/q3_g05_portrait_light_w400dp.png` 实测）；F-38 全屏可回竖屏（`PlayerChromeLayoutTest.fullscreenButtonAlwaysVisibleAndReturnsToPortrait` 通过、`PlayerScreenActions.kt:123-148` 退出全屏不受方向准入限制）；F-40 横屏传输居中（799.5 vs 800，−0.25dp）；F-41 横屏 chrome 左右对称同心（`PlayerPersistentChromeAdaptationTest.r1ContentBoxInsetsAreSymmetricAndMatchRules` 断言横屏 57/57dp 对称，通过）；图标中性着色（R5 实测）；渐变遮罩（`Q11PlayerPolishPixelTest` 5/5 逐行核对 `TopBarScrimStops`/`BottomBarScrimStops` 差 ≤1/255，Q11 按 G-32 调色标仍为线性渐变）；动画曲线（`PlayerFifteenthRoundStructureTest` 通过：播放器动效仅引用 Motion token、禁 tween/自写曲线；`MotionSpringFactoryTest` 3/3）。 | 无。 |
| R8 | 成立 | `S/player_chrome_fix_portrait_expanded_light.png`（及 `_dark_`、`S/q3_g05_portrait_light_w400dp.png`）实测：5 个传输按钮字形簇 144..175（中心 159.5）、246..289（267.5）、382..417（399.5）、509..554（531.5）、624..655（639.5）；组中心 (159.5+639.5)/2=**399.5 vs 屏幕中心 400 → −0.5px=−0.25dp ≤1dp**；工具组最右槽右缘 767.5≈768px（内容盒右缘 ±0.5px）；轨道仍与标题/时间同缘（32 vs 33/33）；横屏不变（799.5 vs 800）。`PLAYER_PORTRAIT_TRANSPORT_EDGE=Center`；`PlayerPersistentChromeAdaptationTest.r6r8PortraitTransportAlignmentIsCenteredAndTimeToolsStayPinned` 通过。 | 无。 |
| R9 | 成立 | 单测 `PlayerPersistentChromeAdaptationTest.r9CollapsedProgressInsetRespectsScreenCornerRadiusWithApiFallback` 通过：contentInset 16dp + radius 24dp → **26dp**；radius 8dp → **16dp**；不可读（null，API<31/insets 未就绪）→ **32dp**；横屏 57dp 内容盒不被收缩；gap 2dp、fallback 32dp。源码 `PlayerChromeCornerInsets.kt:51-58/68-77`（API≥31 `getRoundedCorner(BOTTOM_LEFT/BOTTOM_RIGHT)` 取较大值，`Build.VERSION_CODES.S` 判断；`PlayerControls.kt:214-217` 经展开分数 spring 插值）。截图 `S/player_chrome_fix_portrait_collapsed_light.png`：注入半径 24dp 后细条 x=52..747（**26dp 内缩**，较 16dp 内容盒多缩 10dp）；底边直段为 24dp..376dp（x=48..752），细条 26..373.5dp 两端各留 2dp 安全间隙，无圆角裁切；展开态轨道 x=32..767 仍 16dp 与内容同缘（R1 不回退）。真实渲染 `S/player_video_persistent_light_w400dp.png` 在 Robolectric 无圆角读数（radius 0）下为 max(16,0+2)=16dp → x=32..767，与公式一致。 | 真机圆角读数路径未真机截图（同 G-10 模拟器限制；规则与源码测试、注入 24dp 截图均已覆盖）。 |

## 3. 回退条目清单

**本轮核查未发现回退（0 条）。** 无新增登记条目；未发现以下情形：既有断言或门禁被放宽（475 张金基线零差异、3607 项 debug 单测与 release 单测全通过、preflight 全绿）、后续批次改动导致任一 G/R 判据失效。

## 4. 规格演进说明（不登记为回退）

以下条款在 Q13 核查时与原文逐字不一致，但均为**后续用户反馈批次的明确需求**变更，且原需求的其余判据仍成立；建议主控知悉，不按回退处理：

| 原条款 | 现行形态 | 来源 |
|---|---|---|
| R1「竖屏传输组第一个槽位左缘 = 进度条左缘」 | 竖屏传输组整体水平居中（实测中心 399.5 vs 400，−0.25dp），时间/工具/轨道仍与内容盒同缘 | R8（12-player-chrome-fix §7 追加，2026-12-28 用户澄清） |
| R1「横屏标题左缘 = 进度条左缘」 | 横屏顶栏改为单行：返回在最左、标题紧跟其后（标题左缘 x=145px），轨道/时间/工具仍贴内容盒 16..784dp | G-33 / Q11（15-feedback-2026-12-30） |
| R2「收起/呼出过程中标题只有淡入淡出」 | 顶栏整层改为「淡入+自上方滑入 / 淡出+向上滑出」（收起态仍无任何标题/路径像素） | G-31 / Q11（15-feedback-2026-12-30） |
| R7「顶栏按钮行在标题上方（F-36，横屏）」 | 竖屏保持按钮行在标题上方（y=26..69 vs y=121..205）；横屏改为按钮/标题/路径同一行 48dp | G-33 / Q11 |
| R7「渐变遮罩保持」 | 仍为线性渐变遮罩，色标按 G-32 调为 4 档近线性（`TopBarScrimStops` / `BottomBarScrimStops`），`Q11PlayerPolishPixelTest` 逐行核对 | G-32 / Q11 |
| G-07「横屏倍速 HUD 居中」 | 倍速信息改由进度条气泡承载、随当前进度定位（50% 进度时中心 800.0px = 屏幕中心）；顶部手势反馈栈在不对称 cutout 下仍居中 | G-09 / Q4（12-28 同批，新规格覆盖旧 HUD） |
| G-11「队列顶部紧凑」 | Q14 在既有标题行/说明行行尾追加总时长与未知时长标注，不新增行：竖屏头部 64.5dp、横屏 57dp 与 Q14 前一致（增量 0px） | Q14 / G-37（16-feedback-2026-12-31） |

## 5. 未验证项清单

| 项 | 原因 | 建议 |
|---|---|---|
| G-19 播放页↔媒体库共享容器转场（含横屏退出回转）端到端连续性 | 判据需在当前 main 实跑 androidTest `PlayerTransitionFlowTest` / 逐帧取证；`emulator-5564` 被其他会话占用（前台 `com.liyifan.onewake/RingActivity`），未抢用也未新建 AVD；源码接线与规则单测（`MediaSharedTransitionPolicyTest` 3/3、`PlayerExitRotationPolicyTest` 6/6）通过，未发现回退迹象 | 模拟器空闲时在最新 main 跑 `connectedDebugAndroidTest`（`PlayerTransitionFlowTest`）或按 Q6 方法重采一组逐帧 |
| （次级）G-10 真机系统栏实拍 | 真机实拍证据仍为 Q4 时期 4 张（`docs/backlog/redesign-2026-12/q4-gesture-hud-2026-12-29/screenshots/g10_*.png`）；当前 main 规则与接线单测通过、核心文件自 Q4 未改 | 同上，模拟器空闲时可补拍，逻辑结论已成立 |
| （次级）R9 真机圆角读数路径 | 真机 `WindowInsets.getRoundedCorner` 读数路径以规则/源码测试 + 注入 24dp 截图覆盖，未真机截图 | 真机/模拟器有圆角设备时补拍常驻细条 |

## 6. 本轮未执行的验证与限制

- `./gradlew :app:connectedDebugAndroidTest` 未执行（原因见 §5）。
- 真机/模拟器行为条目（G-12 杀进程、G-20 完成/失败淡出、G-21 5 秒计时、G-15 整卡触摸、G-16 基线）由当前 main 的 Robolectric/Compose 单测与金基线覆盖，未用实体设备复测。
- 未创建任何 `q13_` 新截图：所有看图证据均来自既有金基线（verifyRoborazzi 已证明与当前 main 逐像素一致），未重录任何既有基线。

## 7. 附：本轮命令与结果

| 命令 | 结果 |
|---|---|
| `git fetch origin`；进入 `q13-regression-audit` worktree（分支 `redesign/q13-regression-audit`） | HEAD = origin/main = `6f0893c7`（v0.11.56） |
| `./gradlew :app:verifyRoborazziDebug` | BUILD SUCCESSFUL（48s），475/475 golden `unchanged` |
| `scripts/preflight.sh` | 通过（docs-gate、design-adoption-audit、脚本单测、ux-static-audit、商店素材、版本唯一来源、lintDebug；其内 testDebugUnitTest 命中缓存故另行实跑） |
| `./gradlew :app:testDebugUnitTest --rerun` | BUILD SUCCESSFUL，531 个测试类 **3607 tests / 0 failures / 0 errors / 0 skipped** |
| `./gradlew :app:testReleaseUnitTest` | BUILD SUCCESSFUL，3607 tests / 0 failures / 306 skipped（既有假设跳过） |
| PPM 像素量测 | ImageMagick `magick` 转 PPM + Python 逐像素扫描（见各条「实测」） |
