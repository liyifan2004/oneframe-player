---
meta:
  mode: W5 集成与验收记录（总纲第 2 节逐条结论与证据）
  stage: active
  source: docs/backlog/redesign-2026-12/00-brief.md
  updated: 2026-12-20
---

# W5 集成与验收记录

基线：`origin/main@c299028a`（W0–W4 全部合入）。本记录只写实测与取证得到的结论；未满足项的归属见 `05-leftovers.md`。

## 1. 回归门禁（集成分支实测）

| 门禁 | 命令 | 结果 |
|---|---|---|
| 静态分析 | `./gradlew :app:detekt :app:ktlintCheck` | 通过，无新增问题，未改 baseline |
| 单元测试 | `./gradlew testDebugUnitTest` | 3086 用例，0 失败 |
| 覆盖率棘轮 | `./gradlew :app:koverXmlReportDebug && python3 scripts/coverage-ratchet.py --check` | 通过，总行覆盖 38.82% |
| 视觉金图 | `./gradlew :app:verifyRoborazziDebug` | 通过 |
| 仪器测试 | `./gradlew :app:connectedDebugAndroidTest`（`medium_phone`，API 36） | 127 用例，0 失败 |
| 主题巡检 | `./scripts/theme-audit.sh --compare` | 42 张全部通过（基线已按重做后界面重录） |
| UX 静态审计 | `python3 scripts/ux-static-audit.py --check` | 通过（退出码 0） |
| 文档门禁 | `python3 scripts/docs-gate.py` | 通过 |

## 2. 逐条验收

### A. 全局机制

| 编号 | 结论 | 证据 |
|---|---|---|
| A1 长按说明全覆盖 + 门禁 | 已满足 | 7 处旧 `AppFocusIconButton` 补齐说明；`IconButtonHintGateTest` 基线收紧到 0，覆盖率 100%；门禁扫描范围有限见 L5-07 |
| A2 操作可逆 | 部分满足 | 清空最近播放、历史单条/清空、目录批量移除、重置进度、恢复默认设置、合并到父级、播放器移除当前媒体均走可逆路径并带撤销提示；`MediaRepositoryUndoTest`（16）、`UndoPreconditionTest`（3）。未满足：标签删除/合并与隐藏页撤销不持久（L5-03）；清理缓存口径待拍板（L5-04）；历史无批量移除功能 |
| A3 提示不强制 | 未满足 | `AppNoticeHost` 与 `AppBottomSheet` 可滑动关闭；22 处 `AppAlertDialog` 不可滑动关闭，5 处页面自建 Snackbar 宿主（L5-01） |
| A4 触觉反馈 | 已满足 | 四档触觉；应用级开关注入 `LocalHapticsEnabled` 后对新组件生效，`ThemeHapticsTest`（3） |
| A5 动效统一 | 部分满足 | `ui/theme/Motion.kt` 与 `DesignSystemGateTest` 已落地；11 个文件仍用 legacy `tween`（L5-02） |
| A6 自动更新后台可续 | 已满足 | `UpdateWorkers`、`UpdateDownloadSession`、`UpdateApkVerifier`；`UpdateDownloadSessionPersistenceTest` 等；提交 `1d53bebf` |

### B. 设置页

| 编号 | 结论 | 证据 |
|---|---|---|
| B1 倍速范围迁入播放设置 | 已满足 | `PlayerSettingsSpeedSection`；`SettingsPlaybackPage` 不再渲染；提交 `c299028a` |
| B2 字号层级 | 已满足 | `SettingsGroupHeading` 三级字阶；`SettingsTypographyHierarchyGateTest` |
| B3 设置归属无重复 | 已满足（抽查） | `SettingsGesturesPage`、`SettingsPlaybackPage`；抽查倍速范围、手势开关、长按倍速、双击步长四类 |

### C. 播放界面

| 编号 | 结论 | 证据 |
|---|---|---|
| C1 进度条唯一与同一元素过渡 | 已满足 | `PlayerBottomChrome.kt` 的 `PlayerUnifiedSeekBar`；`PlayerSeventhRoundStructureTest` |
| C2 标题区 | 部分满足 | 文件名去扩展名 + 完整相对路径已实现（`PlayerTitleTextPolicyTest`）；路径是否含已导入文件夹名与总纲示例不一致（L5-05） |
| C3 锁定重做 | 已满足 | `PlayerLockOverlay` 透明捕获层 + 边缘解锁入口；`PlayerEleventhRoundStructureTest` |
| C4 播放设置单层内联 | 已满足 | `PlayerSettingsSheet`；`PlayerEleventhRoundStructureTest` |
| C5 去重与取舍理由 | 部分满足 | 去重已做；取舍理由未成文（L5-06） |
| C6 控件对齐一致 | 部分满足（证据不足） | 统一行容器已存在；缺「全部行走同一行容器」门禁与截图验证（L5-06） |

### D. 媒体库 / 历史 / 首页

| 编号 | 结论 | 证据 |
|---|---|---|
| D1 历史右上角图标 | 已满足 | `HistoryTopBarActions` 改为「清空」「导出」文字按钮；`HistoryUxRegressionTest`；提交 `739858b1` |
| D2 逐页排查 | 部分满足 | 六份审计文档共 202 条；UX 静态审计在本分支已修绿；22 处对话框与 11 个 legacy 动效文件未处理（L5-01、L5-02） |

### E. 主动巡检

| 编号 | 结论 | 证据 |
|---|---|---|
| E | 部分满足 | `docs/backlog/redesign-2026-12/audit/*.md` 与 `01-audit.md` 记录巡检结论；无逐批次交付文档；未处理项登记在 `05-leftovers.md` 的 W5 表 |

## 3. W1 交接项

| 项 | 自动化 | 结论 |
|---|---|---|
| 逐秒位移暂停与松手恢复 | 已补 | `PlayerGestureHostStepSeekTest`（7）：宿主接线、四条退出路径恢复播放、位移期间位置不前进 |
| 320dp 底栏工具行溢出 | 已补 | `PlayerUtilityButtonRowWidthTest`（3）：实测溢出 53dp（默认）、65dp（1.3× 字号）、53dp（英文），阈值 56/72/56dp |
| 横屏三区双击 | 已补 | `PlayerGestureLayerLandscapeTest`（5） |
| 旋转过渡黑边 | 部分 | `PlayerRotationSurfaceContinuityTest`（1）验证实例与播放位置连续；黑边本身不可自动化，转人工走查（L5-11） |
| 手势手感 | 不可自动化 | 人工走查（L5-11） |
