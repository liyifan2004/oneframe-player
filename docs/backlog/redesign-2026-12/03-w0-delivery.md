---
meta:
  mode: W0 设计基座交付说明（基座 API 清单、门禁结果、迁移义务）
  stage: ready
  source: docs/backlog/redesign-2026-12/00-brief.md
  branch: redesign/w0-foundation
  design_system: docs/design-system.md v3.2
---

# W0 设计基座交付说明

## 1. 交付范围

- 分支 `redesign/w0-foundation`，未合入 main，等主控验收。
- W0 只改地基：`ui/theme`、`ui/components`、`ui/notice`、`data/undo`、根装配、测试、门禁脚本、文档。业务页面零改动。
- 设计规范 `docs/design-system.md` v3.2 是唯一事实源。代码是它的渲染产物。
- 审计见 `01-audit.md`，实施蓝图见 `02-foundation-blueprint.md`。

## 2. 基座 API

路径缩写：`…/` = `app/src/main/java/com/liyifan/oneframe/`。

### 2.1 颜色

`appDesignPalette`（`…/ui/theme/DesignTokens.kt` 的 CompositionLocal 访问器）暴露 18 个语义 token：

`bg`、`surface`、`surfaceSunken`、`borderHairline`、`borderControl`、`textPrimary`、`textSecondary`、`textTertiary`、`scrim`、`danger`、`onDanger`、`dangerSoft`、`warning`、`focusRing`、`accent`、`onAccent`、`accentSoft`、`onAccentSoft`。

- 新代码只用这套 token。旧 `appColors` / `AppColors` 是 legacy 兼容别名，门禁只许其引用数下降。
- `borderControl` 与 `borderHairline` 同值（发丝描边）。
- 非 Compose 层取色：`appDesignPalette(mode, accent)` 纯函数 + `Color.toArgb()`。
- 主题模式 `AppThemeMode`（SYSTEM / LIGHT / DARK / BLACK）与强调色 `AppAccentId`（AMBER / MOSS / BERRY）。

### 2.2 字体

`AppTextStyles`（`…/ui/theme/Type.kt`）八个角色：`display` 28/600、`title` 22/600、`heading` 17/600、`item` 15/500、`body` 15/400、`caption` 13/400、`label` 13/500、`micro` 11/500。

层级规则：分组标题 `heading` > 条目标题 `item` > 说明 `caption`。颜色由调用方给。

### 2.3 形状、间距、图标、动效、触觉

| 维度 | 入口 | 用法 |
|---|---|---|
| 圆角 | `AppRadii.small 8` / `control 12` / `card 18` / `sheet 24`（Dp）、`pill`（Shape） | `RoundedCornerShape(AppRadii.card)` |
| 描边 | `AppComponentTokens.HairlineWidth` | 1dp |
| 间距 | `AppSpacing`、`Spacing` | 4dp 栅格 |
| 图标 | `AppIconSize.inline 16` / `control 20` / `nav 24` / `empty 32` | 显式传档位 |
| 图标集 | `AppIcons.*` | Lucide 24dp / 2dp；新增 `Library`、`MicVocal`、`RotateCcw`、`Download` |
| 动效 | `Motion.micro` / `short` / `medium`、`Motion.Enter` / `Motion.Exit` | 全 spring，阻尼比 1.0 |
| 触觉 | `LocalAppHaptics.current.perform(HapticTier.TAP / SELECT / PRIMARY / DESTRUCTIVE)`、`Modifier.appHaptic(tier)` | 组件内置，页面不写平台 API |

### 2.4 主题入口

`OneFrameTheme(themeId, followSystemTheme, fontScale, selection: AppDesignSelection? = null, content)`。

`selection` 为空时由旧主题 id 映射推导。W3 把设置页换成「模式 + 强调色」后直接传 `selection`。

### 2.5 新共享组件

全部在 `…/ui/components/`，自带触觉，无 ripple，无投影。

| 组件 | 签名要点 |
|---|---|
| `AppButton` | `(text, onClick, modifier, variant, options)`；`AppButtonVariant.Primary / Secondary / Destructive / Ghost`；`AppButtonOptions(enabled, loading, leadingIcon)` |
| `AppIconButton` | `(icon, hint: String, onClick, modifier, options)`；`hint` 必填，长按 400ms / 悬停 500ms 出气泡；`AppIconButtonOptions(enabled, selected, circular, iconSize, tint)` |
| `AppHintBubble` | `(text, modifier)` |
| `AppTextField` | `(value, onValueChange, modifier, options)`；`AppTextFieldOptions(label, placeholder, errorMessage, enabled, singleLine, leadingIcon, trailingContent, keyboardOptions, keyboardActions)` |
| `AppSearchField` | `(value, onValueChange, clearHint: String, modifier, options)` |
| `AppBottomSheet` | `(onDismissRequest, modifier, content)`；可下滑关闭 |
| `AppConfirmSheet` | `(texts, onConfirm, onDismiss, modifier, options)`；默认焦点在取消；`AppConfirmSheetOptions(destructive, confirming)` |
| `AppStatusBanner` | `(title, modifier, options)`；Info / Warning / Error |
| `AppDownloadProgress` | `(progress, modifier, options)` |
| `AppHudPill` | `(text, hint: String, onClick, modifier, icon)`；播放器锁定倍速胶囊 |
| `SelectionActionBar` | `(countText, modifier, onCancel, cancelHint, actions)`；`SelectionActionBarButton(icon, hint, onClick, enabled, destructive)` |
| `AppCard` | `(modifier, onClick, selected, contentPadding, content)` |
| `AppSwitch` | `(checked, onCheckedChange, modifier, enabled, contentDescription)` |
| `AppCheckbox` | `(checked, onCheckedChange, modifier, options)`；`AppCheckboxOptions(enabled, indeterminate, contentDescription)` |
| `AppRadio` | `(selected, onClick, modifier, enabled, contentDescription)` |
| `AppSlider` | `(value, onValueChange, modifier, options)` |
| `AppLinearProgress` | `(fraction, modifier, bufferedFraction, contentDescription, height)` |

### 2.6 提示通道

`…/ui/notice/`：

- `AppNotice(id, text, tone, action)`；`AppNoticeText.Plain / Resource / Quantity`；`AppNoticeTone.NEUTRAL / DANGER`；`AppNoticeAction(label, onAction)`。
- 构造器：`AppNotice.plain(id, text)`、`AppNotice.resource(id, resId)`、`AppNotice.plural(id, resId, quantity)`。
- 投递：`AppNoticeBus.post(notice)`（进程级，非 Composable 也可用）或 `LocalAppNoticeController.current.post(notice)`。
- 宿主 `AppNoticeHost` 已挂在 MainActivity 根部，全局唯一。页面不要再建 Snackbar 宿主，不要用 `Toast.makeText`。
- 规则：同屏一条；全部排队；上限 3；带撤销的提示永不丢弃；上滑或左右滑动关闭。

### 2.7 撤销

`…/data/undo/`：

```kotlin
val repository: UndoRepository = container.undoRepository

repository.perform(summary = "已清空播放历史", action = "clear_history") {
    captureDeleted(UndoTable.MEDIA_RESUME_STATES, "mediaId IN (?, ?)", listOf(a, b))
    captureUpdated(UndoTable.MEDIA_ITEMS, primaryKeys = listOf(a, b))
    noteInserted(UndoTable.TAGS, primaryKey = newTagId)
    // 在同一事务内执行真正的数据修改
}
```

- `perform` 在一个事务里完成捕获前像、业务修改、写撤销日志；失败整体回滚。
- `undo(id)` 在一个事务里恢复；返回 `UndoResult.Restored / NotFound / AlreadyRestored / Expired / Failed(reason)`。
- 记录 24 小时有效，进程被杀后仍可恢复；启动时 `pendingRecovery()` 提供最近一条。
- 提示与撤销动作由 `RepositoryUndoOfferSource` 自动接上，页面只调 `perform`。
- `UndoTable` 枚举列出五张业务表。

### 2.8 旧共享组件

`ui/components` 下原有组件的公开签名不变，内部已换成新视觉与触觉。W1–W4 可以继续调用，迁到新组件时再替换。

## 3. 门禁

| 门禁 | 入口 | 规则 |
|---|---|---|
| 静态分析 | `./gradlew :app:detekt :app:ktlintCheck` | 基线条目只减不增 |
| 单元测试 | `./gradlew :app:testDebugUnitTest` | 全绿 |
| 覆盖率棘轮 | `./gradlew :app:koverXmlReportDebug && python3 scripts/coverage-ratchet.py --check` | 逐包不低于基线 |
| 图标按钮长按说明 | `IconButtonHintGateTest` | 新组件 `hint` 零容忍；旧 `AppFocusIconButton` 缺 `tooltip` 数严格棘轮（基线 29） |
| token 一致性 | `python3 scripts/design-adoption-audit.py --check` | 总量与每目录只许下降；W0 新组件与 `ui/notice` 零容忍；旧颜色 / 旧字阶 / 旧动效 / `Toast.makeText` 四个指标只许下降 |
| 文档同构 | `python3 scripts/docs-gate.py` | L3 文件头、L2 成员、设计规范版本 |
| 截图回归 | `./gradlew verifyRoborazziDebug` | 80 张 golden |
| 仪器测试编译 | `./gradlew :app:compileDebugAndroidTestKotlin` | 通过；未在设备上运行 |

## 4. 迁移义务（W1–W4）

| 事项 | 现状 | 要求 |
|---|---|---|
| 旧图标按钮说明 | `AppFocusIconButton` 50 处调用缺 29 处（覆盖率 42%） | 各流清零自己页面；W5 验收时必须 100% |
| 旧 token | `appColors` 756 处、`AppTypography` 377 处、`MotionDuration` / `MotionEasing` 110 处 | 只许下降；改页面时换成新 token |
| `Toast.makeText` | `ui/` 下 8 处 | W3 迁到 `AppNoticeBus` |
| 一图多义 | `FolderOpen`、`MusicNote`、`PlayArrow`、`PlaylistPlay`、`Repeat`、`Replay` 六个 | 按设计规范 §6.2 收敛；`FileDownload` 换文字或菜单项 |
| TV 焦点缩放 | `tvFocusScale` 1.05× 仍在业务页面使用 | 规范已取消缩放，只留 3dp 焦点环 |
| 截图矩阵 | 仍含旧主题变体 `_ink_` / `_paper_` | W3 改成 4 模式 × 3 强调色 |
| 设置概览层级 | 分组标题 13sp 灰、条目 17sp，层级倒挂 | W3 按 B2 修 |

## 5. 未决与取舍

- **数据库迁移 9→10 未在设备上跑过。** 仪器测试用例已写并编译通过，JVM schema 门禁通过。
- **主题巡检截图（androidTest 42 张）未重录。** 需要设备，归 W5。
- **清理缓存按不可逆处理。** 缓存删除后无法真正恢复，与 brief A2「清理缓存可撤销」有出入；改为先确认。
- **`data/undo` 内部诊断文案的多语言门禁豁免。** 主控拍板保留：只放行内部异常与日志，不放行用户可见文案。
- **控件描边用发丝，低于无障碍非文本 3:1 建议。** 主控拍板；可点击性由按压反馈、聚焦环与文字标识传达。
