---
title: W0 设计基座实施蓝图
stage: ready
source: docs/backlog/redesign-2026-12/00-brief.md
inputs: docs/backlog/redesign-2026-12/01-audit.md、audit/foundation.md、02-interaction-decisions.md
created: 2026-12-19
---

# W0 设计基座实施蓝图

> 路径简写：`…/` = `app/src/main/java/com/liyifan/oneframe/`；`…/test/` = `app/src/test/java/com/liyifan/oneframe/`。
> 约束：W0 不改业务页面；只改 theme / components / 根部装配 / 数据层新增 / 测试 / 文档。

## 1. 结论摘要

| 项 | 结论 |
|---|---|
| 兼容策略 | **可行**。保留全部公开名字与签名，把值重指向新 token；新语义 token 与新组件另起名字并存；W1–W4 迁移。共 5 处不能无损兼容，见 §3。 |
| 旧主题处理 | 不改 `domain/AppThemeId` 九枚举与设置页；在 `ui/theme` 新增确定性映射 `AppThemeId → (AppThemeMode, AppAccentId)`；W3 再删旧枚举。 |
| 撤销设施 | **推荐方案 (b) Room 持久化撤销日志表**。进程被杀仍可恢复、满足 24h 过期与启动提示；仅需 9→10 一次建表迁移。 |
| 门禁 | 两套棘轮都用 **JVM 单测 / 现有 Python 脚本 + JSON 基线**，不建独立 detekt 规则模块。 |
| 并行拆分 | 契约层先合入；随后 **4 组并行**（旧组件、新组件、提示通道、撤销数据层）；门禁/文档最后收口。 |
| 最大风险 | 覆盖率棘轮、旧对比度门禁与新色板冲突、DB v9→v10 迁移，需拍板（§8）。 |

## 2. 调查事实（只列结论）

| 项 | 事实 |
|---|---|
| theme 公开 API | `AppColors` 19 字段 + `isLight`；`AppTypography` 12 角色；`AppShapes` 5 槽；`AppThemeId.toPalette()`；九套 `*Palette` 顶层 val（`ZincLight/ZincDark/AmoledBlackPalette` 被 `ui/settings/SettingsComponents.kt` 引用）；`LocalAppColors`/`appColors`；派生扩展 `controlBorder`/`inactiveTrackSeparator`/`playerAudioSeekBarColors`/`thumbnailPlaceholderIcon`/`hiddenLabelSlotColor`/`themePreviewPrimaryLine`/`themePreviewSecondaryLine`/`errorContainerColor`/`overlayAccent`/`overlayWarning`/`withHighContrast`/`toColorScheme`；`MediaOverlayTokens`、`PlaceholderCoverTokens`、`AppTransparent`；`AppSpacing`/`Spacing`/`AppSize`/`AppThreshold`/`AppComponentTokens`/`AppLayout`/`AppList`/`AppHomeLayout`/`AppThemePreviewTokens`/`AppCard`/`AppSettingsLayout`/`AppPlayerLayout`；`AppIconSize` 13 档；`MotionDuration`/`MotionEasing`/`MotionSpring.Smooth`；`ControlColors` 五个函数；`AppFocusDefaults`；`appFocusRing`/`rememberAppFocusIndication*`/`tvFocusScale`；`OneFrameTheme(themeId, followSystemTheme, fontScale)`。 |
| theme 引用热度 | `appColors` 1181 处；`AppSpacing` 597、`Spacing` 741、`AppComponentTokens` 342、`AppIconSize` 238、`MotionDuration` 90、`MotionEasing` 85、`AppPlayerLayout` 75、`AppLayout` 60、`tabular` 160、`MediaOverlayTokens` 151、`OneFrameTheme` 37。字段：`textTertiary` 219、`textSecondary` 206、`textPrimary` 166、`accent` 115、`surfaceElevated` 67、`borderSubtle` 38、`error` 34。 |
| components | 52 文件；高频：`AppTextButton` 99、`AppPrimaryButton` 55、`AppFocusIconButton` 52、`AppAlertDialog` 36、`AppSecondaryButton` 36、`ChoiceChip` 34、`EmptyState` 33、`AppDropdownMenuItem` 29。死代码 4 个：`AppCardClickableContainer`、`AppDialogTitle`、`TvButton`、`TvOutlinedButton`（仅测试/预览）。30 个文件直接 import M3。 |
| 长按说明 | `AppFocusIconButton(` 共 52 处，带 `tooltip =` 17 处，缺失 35 处，覆盖率 **32.7%**；`tooltip` 可空默认 null。 |
| 测试设施 | 385 个 JVM 单测文件；仅 `GoldenScreenshotTest` 用 Robolectric + Compose UI 测试，普通 `testDebugUnitTest` 排除它；`ImportViewModelTest` 仅注释提及 Robolectric（未用）。源码扫描基建：`…/test/testing/KotlinSourceScanner.kt`。 |
| 主题对比度测试 | `PaletteContrastTest.kt` 1036 行、20 个用例、118 处 assert；`ThemeResourceConsistencyTest.kt` 577 行、84 处 assert；`WidgetThemeStyleTest.kt`、`AppTypographyTest.kt`、`AppFocusDefaultsTest.kt`、`ThemeTransitionPolicyTest.kt`。色板改动会让这些测试**大面积失败**，须重写。 |
| 覆盖率棘轮 | `scripts/coverage-ratchet.py` 按包行覆盖率比较，容差 **0.05 个百分点**；同时检查 `total`。基线：`ui/theme` 50.45%（675/1338）、`ui/components` 8.29%（261/3150）、`total` 26.25%。新代码若缺测试必拉低 `total` 与所在包，直接失败。 |
| 应用根部 | `OneFrameApplication` 创建 `AppContainer`（**手动 DI，无 Hilt/Koin**）；`MainActivity` 唯一 Activity，`setContent` 内 `OneFrameTheme { Box { AppNavHost; UpdateStatusBannerHost; UpdatePromptHost } }`。全局提示宿主挂 `Box` 内 `AppNavHost` 之后；撤销仓库挂 `AppContainer`，启动清理挂 `OneFrameApplication.startupScope`。 |
| 数据层 | `MediaLibraryDatabase` 单例 Room，version 9，五张表，`MIGRATION_1_2`…`MIGRATION_8_9` 用 `object : Migration` 手写 SQL；DAO 为 `interface` + `suspend fun`，事务用 `@Transaction` 默认方法（全仓无 `withTransaction` 调用）；schema 导出 `app/schemas/.../1..9.json`。 |
| 配置入口 | `config/detekt/detekt.yml` + `baseline.xml`（仅存量）；`.editorconfig`（ktlint）；`preflight.sh` 依次跑 `docs-gate.py`、`design-adoption-audit.py --check`、`testDebugUnitTest lintDebug`。 |
| L2/L3 | 主源码 `.kt` 全部带 L3（缺失 0）；L2 共 70 个，由 `scripts/docs-gate.py` 校验成员/父链。 |
| 非 Compose 取色 | `widget/WidgetThemeStyle.kt` 已用 Compose `Color.toArgb()`，可调纯函数色板工厂；通知层目前无自定义配色引用。 |

## 3. 实施策略（兼容层）

1. **保留与重指向**：保留 §2 全部公开名字与函数签名。旧值改为调用新色板工厂/新 token，内部实现改为新视觉。
2. **并存新增**：新语义 token（`AppDesignPalette`、`AppThemeMode`、`AppAccentId`、8 个语义字阶角色、`AppRadii`、四档 icon、三档 spring、四档 haptic）与新组件用新名字，不覆盖旧名。
3. **参数只增不删**：`OneFrameTheme` 增加可选 `mode: AppThemeMode? = null, accent: AppAccentId? = null`（避免新增重载产生尾随 lambda 歧义）；旧组件只允许新增带默认值的参数。
4. **无法无损兼容的 5 处及处理**：

| 冲突点 | 处理 |
|---|---|
| 九枚举 vs 四模式 × 三强调 | 新增 `AppThemeId.toDesignSelection(followSystem = false, systemDark = false): AppDesignSelection`；`AppThemeId.isDark` 与 `toPalette().isLight` 维持 4 浅 / 5 深，保 `AppearanceModePolicyTest`。 |
| `AppColors` 旧补偿派生 token | 保留字段并标 legacy-only：`surfaceElevated→surfaceSunken`；`surfaceHigh→mix(surfaceSunken, borderStrong, 0.4)`；`outline→borderStrong`；`borderSubtle→borderHairline`；`error→danger`；`warning→warning`；`inactiveTrack/audioProgress*/controlBorder/errorContainerColor` 由工厂按旧 ≥3:1 约束派生（不可简单等于 `borderStrong`，其对比仅 1.49）。W1–W4 退场。 |
| 12 旧字阶角色 vs 6 档 | 12 个 M3 槽名保留，重指向 11/13/15/17/22/28；另增 8 个语义角色。 |
| M3 5 槽形状 / 13 档图标 / tween 动效 | 旧名保留；新增 `AppRadii`（8/12/18/24/full）、4 档 icon 别名（16/20/24/28）、`MotionSpring.Fast/Default/Gentle`（damping 1.0，stiff 1200/700/420）。 |
| 旧组件是 M3 外观 | 原地重写内部实现（保持签名）：去 tonal elevation/阴影，改自有 Surface+clickable；新组件另起名字供 W1–W4。 |

5. **色板工厂只读纯函数**：`appDesignPalette(mode: AppThemeMode, accent: AppAccentId)` 不依赖 Composable；widget 经 `settings.themeId.toDesignSelection(followSystem, systemDark)` → 工厂 → `toArgb()` 取色；通知层同法。启动画面与系统栏暂沿用现有资源样式名（颜色值同步到映射后的新色板），W3 删九套资源样式。
6. **对比度事实**：新浅色文字主/次/辅对 surface 为 17.2/7.6/5.2；深色 15.8/7.2/5.1；三强调色对浅/深背景均 ≥5.0；`onAccent` 浅色强调配白字（5.2–7.1），深色强调配近黑（5.4–7.8）；danger/warning 对表面 ≥5.0。`borderHairline`/`borderStrong` 仅 1.2–1.5，不承担文字/控件 3:1 门禁。

## 4. 旧主题 → (模式, 强调色) 映射表

| 旧 `AppThemeId` | 新 `AppThemeMode` | 新 `AppAccentId` | 说明 |
|---|---|---|---|
| `ZINC_LIGHT` | `LIGHT` | `AMBER` | 中性浅改暖琥珀（三强调无中性，取默认） |
| `ZINC_DARK` | `DARK` | `AMBER` | 同上 |
| `PAPER_CINNABAR` | `LIGHT` | `BERRY` | 朱砂 ≈ 莓红 |
| `INK_GILT` | `DARK` | `AMBER` | 鎏金 ≈ 琥珀 |
| `PINE_PERSIMMON` | `DARK` | `AMBER` | 柿渋 ≈ 琥珀 |
| `MOON_BAMBOO` | `LIGHT` | `INK_GREEN` | 竹青 ≈ 墨绿 |
| `ROSE_PLUM` | `LIGHT` | `BERRY` | 梅子 ≈ 莓红 |
| `NIGHT_BERRY` | `DARK` | `BERRY` | 莓果 ≈ 莓红 |
| `AMOLED_BLACK` | `BLACK` | `AMBER` | 纯黑模式 + 默认强调 |

规则：`followSystemTheme=true` 时模式为 `SYSTEM`，先用旧 `resolveThemeId(systemDark)` 得生效旧主题再查表取色；因此 `PAPER_CINNABAR↔INK_GILT` 跟随系统时强调色在莓红/琥珀间切换，`MOON_BAMBOO↔PINE_PERSIMMON` 在墨绿/琥珀间切换。纯黑模式固定 `BLACK` 不参与跟随系统；`AMOLED_BLACK` 且跟随系统时保留 `BLACK` 更符合旧意图（可拍板）。映射函数为纯函数并附全 9 条单测。

## 5. 公开 API 兼容对照

| 旧名 / 字段 | W0 新含义 | 备注 |
|---|---|---|
| `AppColors.background` | `bg` | 浅 `#FBFBFA` / 深 `#0E0E0D` / 纯黑 `#000000` |
| `AppColors.surface` | `surface` | `#FFFFFF` / `#171716` / `#0A0A0A` |
| `surfaceElevated` | `surfaceSunken` | `#F4F3F1` / `#1F1E1D` / `#141414` |
| `surfaceHigh` | 派生 | 仅 4 处，W1–W4 迁移 |
| `borderSubtle` | `borderHairline` | 共享描边 1dp |
| `outline` / `controlBorder` | `borderStrong` / 对比安全派生 | 旧门禁要 3:1，`controlBorder` 取派生 |
| `textPrimary/Secondary/Tertiary` | 同名新值 | 原样保留 |
| `accent` / `onAccent` | 强调 / 对比前景 | 浅白字、深近黑字 |
| `accentContainer` / `onAccentContainer` | 派生 | 混色 + 对比校验 |
| `warning` / `error` | `warning` / `danger` | 同字段名重指向 |
| `inactiveTrack` / `audioProgress*` | 派生 legacy token | 满足旧 3:1，新组件不用 |
| `isLight` | `mode != DARK && mode != BLACK` | 保持 4/5 分组 |
| `AppTypography.titleLarge` 等 12 槽 | 28/22/22/17/15/15/15/13/13/13/13/11 | 见下 |
| 新语义 8 角色 | `display` 28/600、`screenTitle` 22/600、`itemTitle` 17/600、`sectionTitle` 13/500、`body` 15/400、`bodyDense` 13/400、`label` 13/500、`caption` 11/400 | 新增 `AppTextStyles` |
| `AppShapes.extraSmall/small/medium/large/extraLarge` | 8 / 12 / 18 / 24 / 24 | 新增 `AppRadii.full` 胶囊 |
| `AppIconSize.*` | 全保留 | 新 4 别名：`inline 16`/`control 20`/`nav 24`/`empty 28` |
| `MotionDuration.*` / `MotionEasing.*` / `MotionSpring.Smooth` | 保留旧值 | 新 spring：`Fast 1200` / `Default 700` / `Gentle 420` |
| `AppHaptics.perform/light/confirm/warning` | 保留 | 新增 `tap/select/primary/destructive` 与 `LocalAppHaptics` |
| `OneFrameTheme(themeId, followSystemTheme, fontScale)` | 保留 | 新增可选 `mode`/`accent` 参数 |
| `AppFocusIconButton(tooltip = null)` | 保留可空 | 新 `AppIconButton(hint: String)` 必填；覆盖率门禁棘轮 |
| `AppOutlinedTextField` / `AppButtons` / `AppAlertDialog` / `AppSnackbarHost` / `AppTooltip` | 保留签名 | 内部改为新视觉/新 token；新名字并存 |

## 6. 文件级改动清单

### 6.1 主题与 token（组 P1）

| 路径 | 动作 | 职责 / 依赖 |
|---|---|---|
| `…/ui/theme/DesignTokens.kt` | 新建 | `AppThemeMode`、`AppAccentId`、`AppDesignPalette`、`appDesignPalette()`、`AppThemeId.toDesignSelection()`、`LocalAppDesignPalette` 与别名 getter；纯 Kotlin，无 Composable 依赖 |
| `…/ui/theme/Color.kt` | 修改 | 删九套字面色板，改调用工厂生成兼容 `AppColors`；保留全部字段/派生扩展/`MediaOverlayTokens`/`PlaceholderCoverTokens`/`toColorScheme`/`LocalAppColors`/`toPalette()` |
| `…/ui/theme/Theme.kt` | 修改 | 保留签名并加可选 `mode`/`accent`；颜色动画覆盖新增字段；注入 `LocalAppDesignPalette`；依赖 `DesignTokens.kt` |
| `…/ui/theme/Type.kt` | 修改 | 12 槽重指向 6 档；新增 `AppTextStyles` 8 角色；`AppShapes` 重指向；保留 `tabular()`/`computeCombinedFontScale` |
| `…/ui/theme/ComponentTokens.kt` | 修改 | 新增 `AppRadii`、`HairlineWidth=1.dp`；圆角值改 8/12/18/24/24；保留全部旧对象与字段 |
| `…/ui/theme/Spacing.kt` | 保持 | 4dp 栅格已达标；仅核对注释，不改名 |
| `…/ui/theme/Motion.kt` | 修改 | 新增 `MotionSpring.Fast/Default/Gentle` 与语义预设；旧 duration/easing 保留 |
| `…/ui/theme/IconSize.kt` | 修改 | 新增 4 语义别名；旧 13 档保留 |
| `…/ui/theme/AppFocusIndication.kt` | 修改 | `AppFocusDefaults` 圆角/描边改引新 token；形状推导兼容新圆角 |
| `…/ui/theme/AppIcons.kt` | 修改 | 新增 `Library`/`CircleDot`（供后续语义替换）；删 0 引用的 `Delete`/`MicOff` |
| `…/ui/theme/DesignSystemPreviews.kt` | 修改 | 预览改为 4 模式 × 3 强调 + 新字阶/新组件；保留门禁要求的预览名与结构 |
| `…/ui/theme/FormFactorPreviews.kt` | 修改 | 同步新 token 引用，不改预览覆盖 |
| `…/widget/WidgetThemeStyle.kt` | 修改 | 改经 `toDesignSelection` + 工厂取色；保留 `WidgetThemeStyle` 数据类与 `widgetThemeStyle(themeId)` 签名；背景 drawable 暂映射最近旧资源 |

### 6.2 触觉与旧组件收敛（组 P2）

| 路径 | 动作 | 职责 / 依赖 |
|---|---|---|
| `…/ui/components/AppHaptics.kt` | 修改 | 四档 `tap/select/primary/destructive`（API 不足时降级 TextHandleMove/LongPress）；`LocalAppHaptics`/`LocalHapticsEnabled`；旧方法保留 |
| `…/ui/components/AppHapticModifier.kt` | 新建 | `Modifier.appHaptic(tier)` 轻量注入；依赖 `AppHaptics` 与 `LocalHapticFeedback` |
| `…/ui/components/AppTooltip.kt` | 修改 | 自建气泡视觉（surface/borderHairline/12dp 圆角）、长按与悬停延迟 token；保留 `internal AppTooltip` 签名 |
| `…/ui/components/AppHintBubble.kt` | 新建 | 公共提示气泡 + `Modifier.appLongPressHint(hint: String)` 供非图标控件；依赖主题 token |
| `…/ui/components/AppTopBar.kt` | 修改 | 去 M3 `TopAppBar` 外观、底层自绘；标题单节点过渡；保留签名 |
| `…/ui/components/AppButtons.kt` | 修改 | `AppPrimaryButton/AppSecondaryButton` 改新视觉 + 触觉 `primary`/`tap`；保留签名 |
| `…/ui/components/AppTextButton.kt` | 修改 | 去 M3 默认色、统一新 token + 触觉 `tap`；保留签名 |
| `…/ui/components/AppClickableSurface.kt` | 修改 | 注入触觉与焦点环新圆角；保留签名 |
| `…/ui/components/AppFocusIconButton.kt` | 修改 | 注入触觉 `tap`；`tooltip` 为空时行为不变（保编译）；内部委托新 `AppIconButton` 的提示内核 |
| `…/ui/components/ChoiceChip.kt` / `FilterChips.kt` | 修改 | 注入 `select` 触觉；字阶改新 `label`；保留签名 |
| `…/ui/components/AppDropdownMenu.kt` | 修改 | 去 3dp 阴影/去 M3 菜单观感；菜单项触觉 `tap`；保留签名 |
| `…/ui/components/AppAlertDialog.kt` | 修改 | `tonalElevation=0`、新圆角；保留两种重载；`AppDialogTitle` 删除并同步测试/预览 |
| `…/ui/components/AppOutlinedTextField.kt` | 修改 | 新填充/描边 token；保留签名与纯规则 |
| `…/ui/components/AppSnackbarHost.kt` | 修改 | 视觉改新 token；触觉/关闭按钮；保留 `SnackbarHostState` 签名（W3 桥接新总线） |
| `…/ui/components/AppUndoSnackbar.kt` / `AppUiMessage.kt` | 修改 | 内部映射到新通知模型；保留全部公开函数与数据类 |
| `…/ui/components/EmptyState.kt` / `SectionHeader.kt` / `MediaListRow.kt` | 修改 | 改新字阶语义角色（分组/条目/说明层级）、去静态描边、注入触觉；保留签名 |
| `…/ui/components/AppCardContainer.kt` / `AppSpinner.kt` / `AppStatusMessage.kt` / `AppMediaCard.kt` / `MediaBadges.kt` / `MediaThumbnail.kt` / `BreadcrumbBar.kt` / `DelayedLoadingIndicator.kt` / `SkeletonPlaceholder.kt` | 修改 | 去 M3 外观/旧 token 重指向；保留签名 |
| `…/ui/components/AppFocusRing.kt` | 修改 | 圆角默认跟随 `AppRadii` |
| `…/ui/components/tv/TvButton.kt` | 删除 | 死代码（0 生产调用）；同步删 `ComponentRound14GateTest` 等引用与 L2 |
| `…/ui/components/PlayerSeekBar.kt` | 修改 | 直接平台触觉改走 `AppHaptics.light` |

### 6.3 新共享组件（组 P3）

| 路径 | 动作 | 职责 / 依赖 |
|---|---|---|
| `…/ui/components/AppButton.kt` | 新建 | 统一 `AppButton(variant = Primary/Secondary/Ghost/Destructive)`，四种触觉档，非 M3 外观；依赖 token/触觉 |
| `…/ui/components/AppIconButton.kt` | 新建 | 公共图标按钮，`hint: String` **必填**；长按/悬停气泡 + 触觉；依赖 `AppHintBubble` |
| `…/ui/components/AppTextField.kt` | 新建 | 新输入框（非 M3），支持错误/前缀/尾部槽；依赖 token/触觉 |
| `…/ui/components/AppSearchField.kt` | 新建 | 搜索框（搜索图标 + 清除按钮必填 hint）；依赖 `AppIconButton` |
| `…/ui/components/AppBottomSheet.kt` | 新建 | 共享底部弹层：下滑/返回关闭、拖柄、24dp 圆角、insets、焦点归还；内部用 M3 `ModalBottomSheet` 仅作容器 |
| `…/ui/components/AppConfirmSheet.kt` | 新建 | 危险操作确认：底部弹层优先，极简对话框兜底；按钮走 `AppButton` |
| `…/ui/components/AppStatusBanner.kt` | 新建 | 全局状态横幅（success/info/warning/error），可滑关闭 |
| `…/ui/components/AppDownloadProgress.kt` | 新建 | 下载进度行（进度 + 取消），供更新流复用 |
| `…/ui/components/SelectionActionBar.kt` | 新建 | 底部多选操作条（取消/计数/操作槽） |
| `…/ui/components/AppCard.kt` | 新建 | 无描边卡片（surface/surfaceSunken 区分层级，无投影） |

### 6.4 统一提示通道（组 P4）

| 路径 | 动作 | 职责 / 依赖 |
|---|---|---|
| `…/ui/notice/AppNotice.kt` | 新建 | 单一消息模型：id、文案（复用 `AppUiMessage`）、tone、action、onAction、duration、priority |
| `…/ui/notice/AppNoticeController.kt` | 新建 | 队列规则：同屏 1 条；普通 3s、撤销类 5s；队列上限 3，满则丢最旧普通；同 id 去重；撤销回调只触发一次 |
| `…/ui/notice/AppNoticeBus.kt` | 新建 | 全局单例/CompositionLocal `LocalAppNoticeController`；非 Composable 层可直接投递（替代 Toast 总线） |
| `…/ui/notice/AppNoticeHost.kt` | 新建 | 全局唯一宿主：上滑/左滑/右滑/关闭按钮关闭（spring），撤销动作，角落定位避开底栏，liveRegion 无障碍 |
| `…/ui/notice/CLAUDE.md` | 新建 | L2 成员表 |
| `…/ui/notice/AppNoticeQueuePolicy.kt` | 新建 | 纯规则（入队/替换/过期/去重），供 JVM 单测 |

### 6.5 撤销基础设施（组 P5）

| 路径 | 动作 | 职责 / 依赖 |
|---|---|---|
| `…/data/UndoLogEntity.kt` | 新建 | `undo_log` 表：id、createdAt、expiresAt、action、summary、payloadJson、restored |
| `…/data/UndoLogDao.kt` | 新建 | insert、getById、active(now)、markRestored、deleteExpired；`suspend` 风格 |
| `…/data/UndoModels.kt` | 新建 | `UndoOp`（table/op/pk/before）、`UndoRecordResult`、`UndoRestoreResult`；payload JSON 编解码（复用 `domain.BackupJson`） |
| `…/data/UndoRepository.kt` | 新建 | `record`、`undo`（单事务按表序恢复）、`pendingRecovery`、`cleanupExpired`；依赖 DAO/DB |
| `…/data/MediaLibraryDatabase.kt` | 修改 | version 10、加实体/DAO、`MIGRATION_9_10`（建表 + `expiresAt` 索引） |
| `app/schemas/.../10.json` | 新建 | Room 导出 schema |
| `…/AppContainer.kt` | 修改 | 暴露 lazy `undoRepository` |
| `…/OneFrameApplication.kt` | 修改 | 启动 IO 任务执行 `cleanupExpired` 与读取 `pendingRecovery` |
| `…/MainActivity.kt` | 修改 | 挂 `AppNoticeHost` + 提供 `LocalAppNoticeController`/`LocalHapticsEnabled`；首帧消费一次未过期撤销提示 |

### 6.6 测试、门禁、文档

| 路径 | 动作 | 职责 |
|---|---|---|
| `…/test/ui/theme/PaletteContrastTest.kt` | 重写 | 12 组合全循环对比度（文字 4.5、图形 3、强调色/危险色/警告色）+ 旧派生 token 3:1 回归 |
| `…/test/ui/theme/DesignPaletteTest.kt` | 新建 | 工厂确定性、映射 9 条、动画字段稳定性 |
| `…/test/ui/theme/ThemeModeMappingTest.kt` | 新建 | 九旧主题 × 跟随系统真/假映射 |
| `…/test/ui/theme/ThemeResourceConsistencyTest.kt` | 修改 | 改为断言映射后的启动色/资源值，删九套旧色断言 |
| `…/test/ui/theme/WidgetThemeStyleTest.kt` | 修改 | 按新映射断言，不要求 9 套唯一背景 |
| `…/test/ui/theme/AppTypographyTest.kt` | 修改 | 断言 6 档 + 8 语义角色与字重 |
| `…/test/ui/theme/AppFocusDefaultsTest.kt` / `ThemeTransitionPolicyTest.kt` / `ThemeHighContrastPolicyTest.kt` / `SurfaceSeparationTest.kt` | 修改 | 跟随新圆角/新色板/新过渡规则 |
| `…/test/ui/theme/DesignSystemGateTest.kt` | 修改 | 允许新 token 文件；新目录/新文件硬零字面量；允许新 spring 名 |
| `…/test/ui/components/IconButtonTooltipGateTest.kt` | 新建 | 扫描 `AppIconButton` 必填 hint；`AppFocusIconButton` 缺失数不得高于基线 |
| `app/src/test/resources/quality/icon-button-tooltip-baseline.json` | 新建 | `{"total":52,"missing":35,"coveragePercent":32.69}` 棘轮基线（只许下降） |
| `…/test/ui/components/AppHapticsTest.kt` | 修改 | 四档映射与开关、组件注入 |
| `…/test/ui/notice/AppNoticeQueuePolicyTest.kt` | 新建 | 队列/去重/过期/撤销只触发一次 |
| `…/test/data/UndoPayloadCodecTest.kt` / `UndoRepositoryTest.kt` | 新建 | JSON 编解码、恢复顺序、24h 过期、Fake DAO |
| `…/test/data/MediaLibrarySchemaGateTest.kt` | 修改 | 版本 10、schema 10 闭环、新表与索引 |
| `app/src/androidTest/.../data/MigrationInstrumentedTest.kt` | 修改 | 增加 9→10 迁移用例 |
| `scripts/design-adoption-audit.py` | 修改 | 增加新目录/新 token 白名单与 `sp`/颜色字面量统计 |
| `docs/design-assets/design-adoption-baseline.json` | 修改 | 仅允许下降后重写；不得因新增代码上升 |
| `docs/backlog/audits/coverage-baseline.json` | 修改 | 见 §7 覆盖率说明 |
| `docs/design-system.md` | 重写 | version 3.0：4×3 色板、6 档 8 角色、圆角/间距/描边、spring、触觉四档、组件规范、手势语法表、提示与撤销规范 |
| `docs/backlog/redesign-2026-12/02-foundation-blueprint.md` | 新建 | 本文件 |
| `CLAUDE.md` / `ui/CLAUDE.md` / `ui/theme/CLAUDE.md` / `ui/components/CLAUDE.md` / `ui/components/tv/CLAUDE.md` / `data/CLAUDE.md` / `widget/CLAUDE.md` | 修改 | L2 成员与职责同步；所有新增/修改 `.kt` 带 L3 |

## 7. 撤销基础设施：方案对比与推荐

| 维度 | (a) 内存撤销栈 + 事务快照 | (b) Room 持久化撤销日志表 |
|---|---|---|
| 改动面 | 仅 ViewModel/控制器；现有各页内存单槽改造 | 新增 4 个 data 文件 + DB v10 + schema 10 + 2 个测试更新 + 容器/Application/MainActivity 挂载 |
| 迁移成本 | 无 schema 迁移 | 一次 `MIGRATION_9_10`：`CREATE TABLE undo_log` + `CREATE INDEX index_undo_log_expiresAt`；不改既有表 |
| 进程被杀 | 丢失撤销窗口 | 保留 24h，启动可提示一次 |
| 状态导出影响 | 无 | 仅新增 `10.json`；旧 1–9 不变 |
| 测试可行性 | 易单测 | 纯 JSON/策略 JVM 单测 + Fake DAO；Room 迁移用现有仪器测试 |
| 与需求匹配 | 不满足「可持久化撤销栈」「启动提示」 | **满足** |

**推荐 (b)**：原因一句话——撤销必须跨进程存活 24 小时且可启动恢复，仅一次建表迁移成本即可换来各页统一复用。恢复语义：记录被删/被改行前像 JSON 与新增行主键；恢复在单事务内按外键序执行（先删新增行，再按 `imported_folders → tags → media_items → media_tags → media_resume_states` 回写前像，主键保持原值）；24h 过期；同 action 重复撤销幂等（`restored` 标记）。W0 只交付基础设施与单测，不改造业务 ViewModel；W2–W4 接入各破坏性操作。兼容现有 `SHOW`/`UndoStore` 内存实现不删，W2 起替换。

## 8. 门禁实现方式与基线

| 门禁 | 实现位置 | 基线 | 规则 |
|---|---|---|---|
| 图标按钮长按说明 | JVM 单测 `IconButtonTooltipGateTest` + `KotlinSourceScanner` | `app/src/test/resources/quality/icon-button-tooltip-baseline.json` | 新 `AppIconButton` 必须 `hint` 非空（零容忍）；旧 `AppFocusIconButton` 缺说明数 ≤ 35，只许下降；新增无说明调用直接失败 |
| 设计 token 一致性 | 扩展现有 `scripts/design-adoption-audit.py --check`（preflight 已跑）+ `DesignSystemGateTest` | `docs/design-assets/design-adoption-baseline.json` | 硬编码颜色、裸 dp/sp、裸 M3 组件计数只许下降；新目录零容忍；`ui/theme` 审计脚本之外的 token 文件白名单 |
| 文档同构 | 现有 `scripts/docs-gate.py` | 无需新基线 | AppThemeId 未动，42 张主题截图基线不变；新目录补 L2、新文件补 L3 |
| 覆盖率 | 现有 `scripts/coverage-ratchet.py --check` | `docs/backlog/audits/coverage-baseline.json` | 新纯逻辑必须配单测；Compose 行覆盖率下降需一次性 `--update`（见 §9 风险） |

**不建议**新建独立 detekt 规则模块：现有 `KotlinSourceScanner` 与 Python 棘轮已覆盖同类检查；独立模块需新增 Gradle 模块、编译期插件与基线体系，收益低、拖慢构建。detekt/ktlint 配置保持只做通用代码风格。

## 9. 实施顺序与并行拆分

| 阶段 | 内容 | 依赖 / 可并行 |
|---|---|---|
| S1 契约冻结 | `DesignTokens.kt`、`Color.kt`、`Type.kt`、`ComponentTokens.kt`、`Motion.kt`、`IconSize.kt`、`AppHaptics.kt` + 新语义 token 命名表 + `AppTextStyles`；先合入 | 必须先行，解除其他组阻塞 |
| S2 四条并行线 | **A** 旧组件改造（§6.2，不动 MainActivity）；**B** 新组件（§6.3）；**C** 提示通道（§6.4）；**D** 撤销数据层（§6.5 的 data/schema/Container/Application） | 四组文件集互不重叠，可并行 |
| S3 根部装配 | `MainActivity.kt`（宿主/触觉 provider/启动撤销提示）、`Theme.kt` 新参数、`WidgetThemeStyle.kt` | 依赖 A–D 与 S1 |
| S4 门禁与测试 | 重写对比度/主题/组件测试、新增门禁与撤销/提示单测、schema 测试；按需 `--update` 覆盖率基线 | 可与 S2 并行准备，S3 后收口 |
| S5 文档与验收 | `design-system.md` 重写、L2/L3 同步、`docs-gate.py`、`design-adoption-audit.py --check`、`detekt/ktlint`、`testDebugUnitTest`、`koverXmlReportDebug + coverage-ratchet --check`、`assembleDebug`、预览走查 | 最后 |

## 10. 风险清单

| 风险 | 触发条件 | 应对 |
|---|---|---|
| 覆盖率棘轮失败 | 新增 ~2–4k 行 Compose 代码，JVM 测不到 | 纯逻辑拆出单测；必要时经确认一次性 `coverage-baseline.json --update` 并在提交说明记录；禁止把整包排除 |
| 旧对比度/主题测试大面积失败 | 色板、圆角、字阶、动效改动 | 已规划重写 `PaletteContrastTest` 等；保留 legacy 派生 token 让旧组件视觉不崩；新增 12 组合回归测试 |
| 旧门禁与新设计冲突 | `controlBorder` 要求 3:1、`surfaceElevated` 语义、旧字阶断言 | 兼容字段保留派生值；新组件只用新 token；门禁只约束新目录 |
| 映射后视觉突变 | 中性 Zinc 旧主题被换成琥珀强调；跟随系统时强调色切换；启动资源仍是旧 9 套 | 映射表单测锁定；启动色资源同步更新；W3 统一删旧资源与设置页枚举 |
| DB 迁移风险 | v9→v10 建表失败或 schema 测试漂移 | 迁移仅新增表，不改旧表；`MediaLibrarySchemaGateTest` 与 `MigrationInstrumentedTest` 双覆盖；失败回退方案是 W0 暂不接业务（表无用无副作用） |
| 组件改动破坏编译/视觉 | 保留签名但内部重写 30+ 组件 | 分文件提交；每步 `assembleDebug`；不删旧重载；`AppFocusIconButton` 等签名不动 |
| Widget/通知取色不一致 | 非 Compose 层仍读旧 `toPalette()`/旧 drawable | `toPalette()` 本身走新工厂，widget 自动同步；旧 drawable 仅过渡，W3 删除 |
| 门禁基线被抬高 | 新组件写裸 dp/颜色或 `AppFocusIconButton` 新调用缺 tooltip | 新文件零容忍 + 棘轮只许下降；禁止用 baseline 掩盖新问题 |
| 并行冲突 | 多组同改 `ui/components/CLAUDE.md`、`MainActivity.kt`、`design-system.md` | 这些文件只在 S3/S5 由单组修改；S2 各组不改共享 L2 文档 |

**最需要拍板的 3 条**：
1. 覆盖率基线是否允许 W0 合入时一次性 `--update`（否则必须为 Compose 行补 Robolectric/仪器测试）。
2. 旧对比度/主题门禁测试是否按本蓝图重写，并以「legacy 派生字段满足旧 3:1」作为过渡契约。
3. 是否接受 W0 直接把 Room 升到 v10 新增 `undo_log` 表（含 schema 10 与迁移测试），以及中性旧主题统一映射到琥珀强调。
