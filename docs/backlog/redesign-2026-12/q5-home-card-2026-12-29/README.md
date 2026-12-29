---
meta:
  mode: Q5 首页卡片与入口位置批次（G-15、G-16）交付说明
  branch: redesign/q5-home-card
  created: 2026-12-29
---

# Q5 首页卡片与入口位置批次交付说明

依据：`docs/backlog/redesign-2026-12/13-feedback-2026-12-28.md` Q5（G-15、G-16）。只改首页继续播放 Hero、最近播放分组标题行与共享按钮/区块标题基线布局能力，不改其他屏。

## 1. 根因与修法

- **G-15 重做「继续播放」卡片并让整卡可点**：
  1. `ContinueHeroCard` 根 Box 挂 `clip(AppRadii.card)` + `clickable(interactionSource, indication = rememberAppFocusIndication(cornerRadius = AppRadii.card, drawPressOverlay = true), role = Role.Button, onClickLabel = primaryLabel)`：整卡任意非按钮区域触摸即播放主媒体并触发 TAP 触觉，按压覆盖层覆盖整张卡片（像素差异覆盖 99.7% 卡片内像素、卡片外 0 像素）。
  2. 内部主播放按钮、下一项按钮、打开所在文件夹按钮各自独立消费触摸，不触发整卡点击（真实触摸测试三者各自只触发一次目标回调）。
  3. 视觉收敛：主按钮保持主题 accent 实底 + onAccent 文字与 12dp 圆角；次级「下一个」去掉 1dp `OverlayHairline` 描边与透明底框，改为无底无框 `overlayText` 文字；主/次按钮按压统一切遮罩专用 `OverlayControlPressed`；顶部标签与进度文案退为 `overlayText` / `overlayTextSoft` 次级文字色，标题保持 `OverlayTextPrimary`；按钮与进度条间距由 12dp 收紧到 `AppSpacing.inlineGap` 8dp；删除零引用 `OverlayHairline` token。
  4. `AppClickableSurface` 新增可选 `pressedColor`（默认仍为 `palette.surfaceSunken`），供媒体遮罩内按钮使用遮罩专用按压底色，页面其它调用不受影响。
- **G-16 重排「查看全部」「清空」位置与层级**：
  1. `AppButtonOptions` 新增 `compact`（取消 88dp 最小宽、横向内边距 20dp → 12dp；默认非 compact 行为不变）。新增 `AppButtonLabelLayout.kt` 承载按钮标签布局并报告 `FirstBaseline` / `LastBaseline`，`TouchTargetLayout` 按居中位移把视觉层首尾基线转发给父布局；新增 `AppComponentTokens.IconTextGap = 8dp` 供标签像素换算引用（避免 `Spacing` 参与像素换算）。
  2. `SectionHeader` 的 trailing 槽改为 `RowScope` 直接子项执行，并新增 `baselineAlignedTrailing`（默认 false 保持其他页面不变）；为真时标题、计数与声明 `Modifier.alignByBaseline()` 的直接子项按首行文字基线对齐。
  3. 最近播放常规字号下传 `baselineAlignedTrailing = true`，`RowScope.RecentRailActions` 直接输出 `AppButton` Ghost compact（查看全部）与 `AppButton` Neutral compact（清空），两者 `Modifier.alignByBaseline()` 与标题共用文字基线（实测基线差 0px）；两入口按钮盒相邻（0px）、各自 12dp 横向内边距、可见文字间距 24dp、「清空」按钮盒右缘对齐内容盒右缘 384dp；字号倍率 ≥1.3× 仍保留标题下方独立右对齐操作行。

## 2. 验收截图（绝对路径）

- G-15 首页继续播放卡片 浅色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q5-home-card/app/src/test/screenshots/q5_g15_home_light_w400dp.png`
- G-15 首页继续播放卡片 深色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q5-home-card/app/src/test/screenshots/q5_g15_home_dark_w400dp.png`
- G-15 整卡按压反馈覆盖整卡 浅色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q5-home-card/app/src/test/screenshots/q5_g15_pressed_light_w400dp.png`
- G-15 整卡按压反馈覆盖整卡 深色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q5-home-card/app/src/test/screenshots/q5_g15_pressed_dark_w400dp.png`
- G-16 最近播放标题与查看全部/清空 浅色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q5-home-card/app/src/test/screenshots/q5_g16_recent_header_light_w400dp.png`
- G-16 最近播放标题与查看全部/清空 深色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q5-home-card/app/src/test/screenshots/q5_g16_recent_header_dark_w400dp.png`

证据测试：`app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q5HomeScreenshotTest.kt`（Roborazzi record/verify；G-15 渲染真实 `HomeScreen`，按压态在 Hero 整卡中心按下并推进 200ms 帧后截图；G-16 渲染真实 `RecentRail` 区块）与 `app/src/test/java/com/liyifan/oneframe/ui/home/Q5HomeRedesignTest.kt`（5 个用例：真实触摸整卡/按钮/目录入口、Press 与去装饰源码门禁、G-16 基线/内边距/间距/右缘相对边界实测）。

## 3. 像素扫描与相对边界实测（xhdpi，2px = 1dp）

主控四条红线自检见 `redline-self-check.md`，逐元素「实测 px / 换算 dp / 判据 / 与判据差值」表见 `bounds-report.md` §1–§3。摘要：

- **G-15**：整卡 x=32..767px，y=120..532px（368.0×206.5dp）；卡片内容左缘 64px（32dp，与主按钮左缘 **0px** 差）、内容右缘 736px（368dp）；主按钮 232×96px（116×48dp），底边距卡片底缘 24px（12dp）；进度条可见 x=66..733px；次级按钮内容与主按钮垂直中心同高（0px）；按压态与常态差异边界 x=32..767px、y=120..532px（与整卡边界 **0px** 差），卡片内 303,138/303,968 像素变化（99.7%），卡片外 0 像素。
- **G-16**：分组标题、「查看全部」、「清空」文字基线均 y=67px（33.5dp），两两差 **0px / 0dp**；「查看全部」按钮盒 x=516..668px（76.0×48.0dp），「清空」按钮盒 x=668..768px（50.0×48.0dp），盒间距 **0px**、高度差 **0px**、「清空」右缘 768px=384dp 与内容盒右缘 **0px** 差；四向内边距均 24px=12dp（**0px** 差）；可见文字间距 48px=24dp（**0px** 差）。像素扫描：浅/深截图标题与两入口字形底均 y=117px（0px 差），入口字形可见间距 50px（24dp 布局 + 约 2px 字形 bearing）。

## 4. 行为与结构验证

- `Q5HomeRedesignTest`：5 个用例。锁定真实触摸整卡播放主媒体、主按钮 / 下一项 / 打开所在文件夹按钮各自独立且不叠加整卡点击；4 个可点击语义节点；Hero 整卡按压指示与 Role.Button 源码门禁；次级按钮去描边 / 层级色 / 无新增绘制门禁；G-16 基线 0px、12dp 内边距、24dp 可见间距、384dp 右缘与 48dp 触控高；SectionHeader baselineAlignedTrailing、AppButtonLabelLayout 基线转发与 compact 内边距源码门禁。
- 既有 `HomeVisualModernizationTest`、`HomeGridLargeFontTest`、`FolderTileOverlayStructureTest`、`DesignPrincipleSeparationGateTest`、`ComponentRound20GateTest`、`SectionHeaderTest`、`AppButtonTest`、`TextActionPolicyTest`、`PaletteContrastTest`、`DesignSystemGateTest`、`MediaOverlayTokensGateTest`、`AppearanceDistinctnessTest` 保持通过，未放宽任何阈值或基线数字。

## 5. 门禁结果

- `scripts/preflight.sh`：通过（docs-gate、design-adoption-audit、脚本单测、ux-static-audit、商店素材、版本一致性、`testDebugUnitTest`、`lintDebug`）。
- `./gradlew :app:testReleaseUnitTest`：通过。
- `./gradlew :app:connectedDebugAndroidTest`：通过（emulator-5554，130 tests，0 failed）。
- `./gradlew :app:detekt :app:ktlintCheck`：通过（`config/detekt/baseline.xml` 仅按新增 `pressedColor` 参数重键既有 `AppClickableSurface` LongParameterList 条目，条目数未增；新增问题均以代码消除）。
- `./gradlew :app:verifyRoborazziDebug`：通过（受影响基线已基于最新 `origin/main` 重录：`home_*` 23 张；新增 `q5_g15_*` / `q5_g16_*` 6 张）。
- `python3 scripts/docs-gate.py`：通过。

## 6. 改动文件清单

主源码：

- `app/src/main/java/com/liyifan/oneframe/ui/home/HomeHeroCard.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/home/HomeRails.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppButton.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppButtonLabelLayout.kt`（新增）
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppClickableSurface.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/components/SectionHeader.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/components/TouchTargetLayout.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/theme/Color.kt`（删除零引用 `OverlayHairline`）
- `app/src/main/java/com/liyifan/oneframe/ui/theme/ComponentTokens.kt`（新增 `IconTextGap`）
- `app/src/main/java/com/liyifan/oneframe/ui/components/CLAUDE.md`
- `app/src/main/java/com/liyifan/oneframe/ui/home/CLAUDE.md`
- `app/src/main/java/com/liyifan/oneframe/ui/theme/CLAUDE.md`

测试、配置与文档：

- `app/src/test/java/com/liyifan/oneframe/ui/home/Q5HomeRedesignTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q5HomeScreenshotTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/ui/home/CLAUDE.md`
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/CLAUDE.md`
- `app/build.gradle.kts`（Roborazzi 截图测试名单新增 `Q5HomeScreenshotTest`）
- `config/detekt/baseline.xml`（仅按既有签名重键 `AppClickableSurface` 条目）
- `docs/design-system.md`（version 3.28）
- `docs/backlog/redesign-2026-12/q5-home-card-2026-12-29/README.md`（本文件）
- `docs/backlog/redesign-2026-12/q5-home-card-2026-12-29/bounds-report.md`
- `docs/backlog/redesign-2026-12/q5-home-card-2026-12-29/redline-self-check.md`
- `app/src/test/screenshots/q5_g15_home_{light,dark}_w400dp.png`、`q5_g15_pressed_{light,dark}_w400dp.png`、`q5_g16_recent_header_{light,dark}_w400dp.png`（6 张新增）
- `app/src/test/screenshots/home_*` 23 张受影响既有 golden 重录
