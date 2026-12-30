---
meta:
  mode: Q9 更新流程批次（G-23–G-28）交付说明
  branch: redesign/q9-update-flow
  created: 2026-12-30
---

# Q9 更新流程批次交付说明

依据：`docs/backlog/redesign-2026-12/15-feedback-2026-12-30.md`（G-23–G-28）。只改更新流程相关卡片、弹层焦点、设置卡布局、横幅可见性与检查失败错误态，不改其他屏视觉。

## 1. 根因与修法

- **G-23 更新弹窗改为独立卡片**：
  1. `UpdateBannerCard` 改为与页面内容同水平边距 16dp（`AppLayout.screenHorizontal`）、`AppRadii.card` 16dp 四角圆角、`padding(start/end=16dp, top=8dp, bottom=16dp)` 的独立卡片。
  2. 动作区 `UpdateBannerActions` 改为 `Column` 纵向 8dp 间距：主操作 `AppButton(Primary)` 全宽实底、次操作 `AppButton(Secondary)` 全宽描边（取消下载/取消自动下载），通知引导「开启通知」同为全宽 `Secondary`；按钮左右缘与卡片内容盒对齐。进度状态下百分比另起一行，取消按钮全宽。
  3. 新增 `AppTopBarBannerReservation`：横幅宿主把卡片布局底边（root 像素）发布到共享状态；`AppTopBar` 标题行后默认挂 `AppTopBarBannerReservationSpacer`（搜索页与目录页在全部顶栏内容末尾自行挂载、`reserveBannerSpace=false` 避免重复），按横幅底边撑出含 8dp 间距的占位，页面内容被顶栏自然推下而不与横幅卡片重叠。
- **G-24 更新相关操作不得抢焦点**：
  1. 根因：Compose 在被聚焦节点移出组合时把焦点自动迁移到页面首个可聚焦控件（顶栏返回按钮），且 `rememberFocusReturnOnDismiss` 原先以 `requestFocusBestEffort` 把 detached 请求器的无异常返回误判为成功，失败兜底 `moveFocusOrClear(Next)` 也落到页面首个按钮；`clearFocus` 在当前 Compose 环境同样会转焦到首个按钮。
  2. `rememberFocusReturnOnDismiss` 新增 `fallbackRequester` 与 `allowMoveFocusFallback`：先归还触发元素，失败再试后备更新操作焦点；`allowMoveFocusFallback=false` 时失败转入全局不可见 1dp `AppFocusReturnSink`（`AppFocusReturnSinkHost` 挂载在 `MainActivity` 根部，无视觉、无读屏语义）避免跳回页面首个按钮。
  3. 新增 `Modifier.focusReturnAnchor(requester)` 为更新触发按钮登记真实焦点观测，detached 节点可被识别为失败并触发后备/回收锚点；横幅弹层后备焦点指向 `bannerActionsFocusRequester`，设置卡弹层后备焦点指向 `focus.actionFocusRequester`，忽略版本确认无后备时转回收锚点。
  4. `SettingsScreen` 软件更新页二级页恢复焦点失败时 `requestFocusVerified(..., moveFocusOnFailure=false)` 转入回收锚点而不 `moveFocusOrClear`；`requestFocusVerified` 同路径转入 `AppFocusReturnSink`。
- **G-25 软件更新页状态文案与按钮分区排布**：
  1. 根因：`UpdateSettingsActionSection` 用 `Box` 承载 `Text + Spacer + Row`，子项重叠绘制；改为 `Column` 纵向排布并保留 `initialFocusGroup(actionFocusRequester)`。
  2. 等待 Wi-Fi 状态行与两个等宽按钮之间按 `AppSpacing.controlGap=8dp` 留白，离线条目说明与「去关闭离线模式」按钮同样纵向不重叠。
- **G-26 设置软件更新页内不再弹自动下载提示**：
  1. `UpdateStatusBannerHost` 读取 `CurrentSettingsPage.page == SettingsPage.UPDATES`（与 `CurrentAppRoute.route == Routes.SETTINGS`），经 `inUpdatesPage` 抑制全局更新横幅；`isUpdateBannerVisible` 增加 `suppressOnUpdatesPage` 纯规则参数。
  2. 原有 `UpdatePromptHost` 就绪弹层 `suppressOnUpdatesPage` 保持不变；离开软件更新页后横幅与弹层恢复原有行为。
- **G-27 滑动关闭时边框与内容同步淡出**：
  1. 根因：`UpdateBannerCard` 的 `.border(...)` 位于滑动 `.offset` 之外，拖动与飞出版本中边框留在原位置短暂残留。
  2. 调整 Modifier 顺序为 `.then(swipeModifier).border(...).testTag(...)`，边框与内容同属一个位移层，拖动、飞出与 `AnimatedVisibility` 淡出全程同步，无原位残影。
- **G-28 检查更新失败正确显示无法检查更新与重试**：
  1. 根因：`GitHubReleaseSource.fetchLatest()` 对 404 与无法解析 tag 的 302 跳转返回 `null`，`probeLatestLocked` 将 `null` 当作无新版本并写入 `lastCheckedAtMs`，界面因此回落显示「已是最新版本」。
  2. 新增 `GitHubReleaseSource.resolveLatestReleaseResponse`：非 3xx 状态（含 404）、缺失/空 Location、Location 无法解析出 tag 均抛 `IOException`，由 `UpdateErrorPolicy.classifyCheckFailure` 归类为检查失败；`UpdateErrorPolicy` 新增 `isCheckErrorKind` 覆盖 `NETWORK_UNAVAILABLE/CHECK_TIMEOUT/CONNECT_SERVER_FAILED/CHECK_FAILED`。
  3. `UpdateManager.manualCheck()` 同步置 `checking=true` 并清除旧错误，弱网等待立即显示「正在检查更新…」；失败后保留结构化错误且不改写上次成功检查时间，错误态优先于「已是最新版本」。
  4. 错误资源改为「无法检查更新：网络不可用，请检查网络后重试」「无法检查更新：检查超时，请稍后重试」「无法检查更新：无法连接更新服务器」「无法检查更新：%1$s」（英文同步）；设置卡与横幅失败态操作改为「重试」（新增 `update_retry_check`），检查失败类错误直接调用 `manualCheck()`，不再误走下载重试或移动数据确认。

## 2. 验收截图（绝对路径）

基础路径：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q9-update-flow/app/src/test/screenshots/`

G-23 弹窗独立卡片三态（浅/深）：
- 已取消可重新下载：`q9_g23_banner_cancelled_light_w400dp.png`、`q9_g23_banner_cancelled_dark_w400dp.png`
- 等待 Wi-Fi（主操作实底 + 次操作描边）：`q9_g23_banner_waiting_wifi_light_w400dp.png`、`q9_g23_banner_waiting_wifi_dark_w400dp.png`
- 下载中：`q9_g23_banner_downloading_light_w400dp.png`、`q9_g23_banner_downloading_dark_w400dp.png`
- 就绪：`q9_g23_banner_ready_light_w400dp.png`、`q9_g23_banner_ready_dark_w400dp.png`

G-25 软件更新页状态（浅/深）：
- 等待 Wi-Fi（文案与按钮不重叠）：`q9_g25_settings_waiting_wifi_light_w400dp.png`、`q9_g25_settings_waiting_wifi_dark_w400dp.png`
- 离线态：`q9_g25_settings_offline_light_w400dp.png`、`q9_g25_settings_offline_dark_w400dp.png`

G-28 断网检查失败（浅/深）：
- `q9_g28_check_failed_light_w400dp.png`、`q9_g28_check_failed_dark_w400dp.png`
- 模拟器断网实测（飞行模式，英文系统）：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q9-update-flow/docs/backlog/redesign-2026-12/q9-update-flow-2026-12-30/screenshots/q9_g28_emulator_airplane_en.png`

G-26 软件更新页内抑制横幅（浅/深）：
- `q9_g26_updates_page_no_banner_light_w400dp.png`、`q9_g26_updates_page_no_banner_dark_w400dp.png`

G-27 滑动关闭逐帧（浅/深，静止/拖动/拖动过阈值/松手飞出/消失）：
- 静止 浅：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q9-update-flow/app/src/test/screenshots/q9_g27_frame0_rest_light_w400dp.png`
- 静止 深：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q9-update-flow/app/src/test/screenshots/q9_g27_frame0_rest_dark_w400dp.png`
- 拖动 浅：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q9-update-flow/app/src/test/screenshots/q9_g27_frame1_drag_light_w400dp.png`
- 拖动 深：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q9-update-flow/app/src/test/screenshots/q9_g27_frame1_drag_dark_w400dp.png`
- 拖动过阈值 浅：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q9-update-flow/app/src/test/screenshots/q9_g27_frame2_drag_past_threshold_light_w400dp.png`
- 拖动过阈值 深：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q9-update-flow/app/src/test/screenshots/q9_g27_frame2_drag_past_threshold_dark_w400dp.png`
- 松手飞出 浅：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q9-update-flow/app/src/test/screenshots/q9_g27_frame3_fly_out_t060_light_w400dp.png`
- 松手飞出 深：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q9-update-flow/app/src/test/screenshots/q9_g27_frame3_fly_out_t060_dark_w400dp.png`
- 消失 浅：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q9-update-flow/app/src/test/screenshots/q9_g27_frame4_dismissed_t240_light_w400dp.png`
- 消失 深：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q9-update-flow/app/src/test/screenshots/q9_g27_frame4_dismissed_t240_dark_w400dp.png`

G-24 操作前后焦点（真实模拟器窗口截图，浅/深）：
- 操作前（触发按钮「使用移动网络下载」聚焦带焦点环）：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q9-update-flow/docs/backlog/redesign-2026-12/q9-update-flow-2026-12-30/screenshots/q9_g24_light_before.png`、`q9_g24_dark_before.png`
- 操作后（确认弹层确认，触发按钮被「取消下载」替换，焦点落在替换按钮，返回按钮无焦点环/无气泡）：`q9_g24_light_after.png`、`q9_g24_dark_after.png`

证据测试：`app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q9RedesignScreenshotTest.kt`（Roborazzi record/verify，q9_* 共 26 张 PNG）。

## 3. 逐项实测与行为证据摘要

见 `bounds-report.md` 与 `redline-self-check.md`。摘要：
- **G-23**：xhdpi 截图像素实测卡片 x=32..767px（16..383.5dp，宽 368dp，左右边距 16dp）；卡片底边 y=407px，下方继续播放卡片顶边 y=424px，间距 16px=8dp、重叠 0px；主操作 accent 实际范围 x=64..735px，与卡片内容盒 x=64..735px 差 0px；Compose 边界测试断言左/右缘 ±1dp 通过、横幅底 ≤ 下方卡片顶。
- **G-24**：模拟器仪器测试 3 个焦点用例通过（确认触发按钮替换后焦点落 `取消下载`、取消弹层回触发按钮、无后备时转回收锚点且返回按钮与页面其它按钮均不聚焦）；浅/深操作前后截图返回按钮区域 accent 像素 0 / 0（无焦点环），操作后替换按钮聚焦。
- **G-25**：等待 Wi-Fi 状态行像素 y=505..530px，按钮顶 y=556px，间距 26px=13dp，重叠 0px；Compose 断言状态文案底 ≤ 按钮顶、两按钮并排等宽不重叠。
- **G-26**：`isUpdateBannerVisible(..., suppressOnUpdatesPage=true)=false`；Compose 挂载宿主于软件更新页时横幅文本不存在，离开页面后恢复显示；截图为设置卡本身占位、无横幅。
- **G-27**：frame0→frame3 主按钮右缘 735→697→537→165px，边框右缘 767→729→569→197px，两者差值恒为 32px（16dp 内容盒内边距），说明边框与内容全程同步位移；frame4 无主按钮像素且无边框像素（0 残留）。
- **G-28**：`UpdateCheckFailureTest` 5 个用例通过（UnknownHost→NETWORK_UNAVAILABLE、SocketTimeout→CHECK_TIMEOUT、ConnectException→CONNECT_SERVER_FAILED、IOException 解析失败→CHECK_FAILED；`manualCheck` 同步进入 checking 且失败保留旧 `lastCheckedAtMs`；非 3xx/缺 Location/无 tag 跳转均抛 IOException）；界面测试断言显示「无法检查更新」与全宽「重试」且「已是最新版本」不存在；模拟器飞行模式实测显示无法检查更新 + Retry。

## 4. 行为与结构验证

- `Q9UpdateFlowTest`：8 个用例。锁定 G-23 卡片/按钮/占位与边界、G-24 焦点源码门禁与 Robolectric 键盘模式确认后返回按钮不聚焦、G-25 Column 排布与等待 Wi-Fi 不重叠、G-26 页内抑制/离页恢复、G-27 拖动整卡同步位移与未过阈值归位、G-28 失败态文案与重试。
- `UpdateCheckFailureTest`：5 个用例。锁定 G-28 断网/弱网/解析失败错误归类、检查中即时反馈与失败保留旧时间、GitHubReleaseSource 响应解析异常、检查失败类错误矩阵。
- `Q9UpdateFocusInstrumentedTest`（androidTest，模拟器 q6_api34 实跑）：4 个用例。真实窗口验证焦点归还后备目标/触发元素/回收锚点，以及浅深双主题操作前后截图取证。
- `Q9RedesignScreenshotTest`：新增 26 张 q9_* 浅深证据截图；既有受影响基线已重录（见下）。
- 全量 debug 单元测试通过；未放宽任何既有断言或 `design-adoption-audit` 基线数字；`config/detekt/baseline.xml` 仅按旧条目签名变化重键 `AppTopBar` LongParameterList 一条（条目数不变），新问题全部代码修复。

## 5. 门禁结果

- `scripts/preflight.sh`：通过（docs-gate、design-adoption-audit、脚本单测、ux-static-audit、商店素材、版本一致性、`testDebugUnitTest`、`lintDebug`）。
- `./gradlew :app:testReleaseUnitTest`：通过。
- `./gradlew :app:ktlintCheck :app:detekt`：通过（无新增问题、未改 detekt 基线条目数）。
- `./gradlew :app:verifyRoborazziDebug`：通过。
  - 重录受影响既有基线：`update_banner_{downloading,ready,waiting_wifi}_{light,dark}_w400dp.png` 6 张、`update_bottom_progress_completed_{light,dark}_w400dp.png` 2 张、`update_cancel_copy_{manual,auto}_{light,dark}_w400dp.png` 4 张、`update_settings_card_waiting_{light,dark}_w400dp.png` 2 张、`q8_g20_completed_no_line_{light,dark}_w400dp.png` 2 张、`q8_g21_banner_visible_{light,dark}_w400dp.png` 2 张；新增 26 张 q9_*。
- `./gradlew :app:connectedDebugAndroidTest`（emulator-5556 q6_api34）：通过（137 tests started / 138 finished，1 skipped 为既有 `PlayerTransitionEvidenceTest.capture_g19_transition_frames`，0 failed）。
- `python3 scripts/docs-gate.py`：通过（设计规范 version 3.32）。

## 6. 改动文件清单

主源码：
- `app/src/main/java/com/liyifan/oneframe/ui/update/UpdatePrompt.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppTopBarBannerReservation.kt`（新增）
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppTopBar.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppAlertDialog.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/components/InputDeviceFocus.kt`
- `app/src/main/java/com/liyifan/oneframe/MainActivity.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/search/SearchScreen.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/folder/FolderScreenTopBar.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/settings/SettingsScreen.kt`
- `app/src/main/java/com/liyifan/oneframe/update/GitHubReleaseSource.kt`
- `app/src/main/java/com/liyifan/oneframe/update/UpdateErrorPolicy.kt`
- `app/src/main/java/com/liyifan/oneframe/update/UpdateManager.kt`
- `app/src/main/res/values/strings_update.xml`
- `app/src/main/res/values-en/strings_update.xml`
- 文档头/L2：`ui/update/CLAUDE.md`、`ui/components/CLAUDE.md`、`update/CLAUDE.md`、`ui/search/CLAUDE.md`、`ui/folder/CLAUDE.md`、`ui/settings/CLAUDE.md`、`oneframe/CLAUDE.md`

测试、配置与文档：
- `app/src/test/java/com/liyifan/oneframe/ui/update/Q9UpdateFlowTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/update/UpdateCheckFailureTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q9RedesignScreenshotTest.kt`（新增）
- `app/src/androidTest/java/com/liyifan/oneframe/ui/update/Q9UpdateFocusInstrumentedTest.kt`（新增）与 `CLAUDE.md`
- `app/build.gradle.kts`（Roborazzi 截图测试名单新增 `Q9RedesignScreenshotTest`）
- `config/detekt/baseline.xml`（AppTopBar LongParameterList 旧条目签名重键）
- 测试 L2：`test/ui/update/CLAUDE.md`、`test/update/CLAUDE.md`、`test/ui/screenshots/CLAUDE.md`、`androidTest/ui/CLAUDE.md`、`androidTest/ui/update/CLAUDE.md`
- `docs/design-system.md`（version 3.32、§11.2 更新提示规范与变更记录）
- `docs/architecture.md`（更新界面与检查失败说明）
- `docs/backlog/redesign-2026-12/q9-update-flow-2026-12-30/README.md`（本文件）
- `docs/backlog/redesign-2026-12/q9-update-flow-2026-12-30/bounds-report.md`
- `docs/backlog/redesign-2026-12/q9-update-flow-2026-12-30/redline-self-check.md`
- 截图：`app/src/test/screenshots/q9_*` 新增 26 张 + 受影响既有基线 18 张重录；`docs/backlog/redesign-2026-12/q9-update-flow-2026-12-30/screenshots/` G-24 真实窗口 4 张与 G-28 模拟器断网 1 张。
