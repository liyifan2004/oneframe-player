# UX 静态审计门禁契约

> 脚本：`scripts/ux-static-audit.py`（纯 Python 标准库，只读扫描）
> 自测：`scripts/tests/test_ux_static_audit.py`（标准库 `unittest`）
> 预算：`docs/backlog/audits/ux-static-budget.json`
> 流程基线：`docs/flow-audit.md`
> 报告归档：`docs/backlog/audits/ux-static-audit-report.md` / `.json`

## 1. 接入位置

UX 静态审计与 detekt/ktlint 在同一个 CI job `build`（`Test, Lint & Build`）内执行，不单开流水线。步骤顺序固定为：

1. `Docs gate (L3/L2/design metadata)`（已有）
2. `Design system adoption ratchet`（已有）
3. `UX static audit self-test`：`python3 -m unittest discover -s scripts/tests -p 'test_*.py'`
4. `UX static audit ratchet`：`python3 scripts/ux-static-audit.py --check`
5. `Static analysis (detekt + ktlint)`（已有）

`scripts/preflight.sh` 在「设计系统采用度基线」之后、「商店素材」之前执行同样的自测与棘轮两条命令，保持本地与 CI 一致。

## 2. 退出码契约

| 命令 / 场景 | 退出码 | 说明 |
|---|---:|---|
| `python3 scripts/ux-static-audit.py --check` 通过 | 0 | 全部棘轮指标在预算内，且 flow 表实际值、预算列与预算配置三方一致 |
| `--check` 任一指标超 `max`、低于 `min`，或 flow 三方不一致 | 1 | 错误列表输出到 stderr |
| `--check` 缺少预算文件 | 1 | stderr 输出 `缺少预算文件：…` |
| 预算文件不是合法 JSON、顶层不是对象、无法读取 | 1 | stderr 输出具体原因 |
| `--check` 预算缺少关键指标、约束未知指标、规则非对象 | 1 | 归入预算校验错误 |
| UI 源码目录不存在或为空 | 非零 | `scan_ui` 抛出 `SystemExit` |
| 不带 `--check` 且预算文件缺失 | 0 | 仅打印扫描摘要，不校验预算 |
| `python3 -m unittest discover -s scripts/tests -p 'test_*.py'` | 0 / 非零 | unittest 全部通过为 0，任一用例失败为非零 |

## 3. 判据清单（受预算约束指标）

以下 15 项指标由 `CHECKED_METRICS` 定义，必须与 `ux-static-budget.json` 的 `ratchet.metrics` 键集合完全一致；自测会在不一致时失败。预算是唯一阈值来源，本文不复制具体数值。

| 指标 | 判据 |
|---|---|
| `empty_state_calls` | `EmptyState(` 调用点数量（排除函数定义本身） |
| `empty_state_actions_without_primary_button` | `action = { … }` 块内没有 `AppPrimaryButton(` 或 Primary 变体 `AppButton(` 的空态数量；`AppButton` 支持命名 `variant = AppButtonVariant.Primary`、缺省变体或第 4 个位置参数（签名 `text, onClick, modifier, variant, options`）判定 |
| `raw_snackbar_host_calls` | 白名单外直接调用 Material3 `SnackbarHost(` 的次数 |
| `raw_snackbar_component_calls` | 白名单外直接调用 Material3 `Snackbar(` 的次数 |
| `hardcoded_separator_literals` | 白名单外字符串字面量含 `·`、竖线（半角/全角）、`•` 等分隔符的次数（注释与 `*Previews.kt` 不计） |
| `hardcoded_visible_copy_literals` | 生产界面中包含中文的可见文案字面量：`Text(` / `AppButton(` / `AppPrimaryButton(` / `AppSecondaryButton(` / `AppTextButton(` 的位置字符串参数，以及 `text` / `title` / `label` / `description` 命名参数（含 `${` 的模板字符串与 `*Previews.kt` 不计） |
| `long_string_resources_over_120_chars` | `res/values*/strings*.xml` 中同一 `name` 取各 locale 最长值（去标签、反转义后）超过 120 字符的条目数 |
| `sub_48dp_literal_sizes` | `theme/` 之外 `size` / `requiredSize` / `width` / `height` / `heightIn` / `widthIn` / `minWidth` / `minHeight` 字面量小于 48dp 的次数 |
| `bare_icon_button_calls` | 裸 Material3 `IconButton(` 调用次数（`AppIconButton` / `AppFocusIconButton` 不计） |
| `clickable_calls_without_role` | `.clickable(`、`.combinedClickable(`、`.selectable(` 调用块缺少 `role =` 的次数 |
| `disallowed_horizontal_scroll` | 白名单外 `horizontalScroll(` 次数 |
| `lazy_row_usages` | `LazyRow(` 次数 |
| `live_region_declarations` | `liveRegion =` 语义声明次数 |
| `heading_declarations` | `heading()` 语义声明次数 |
| `bare_dp_literals_outside_theme` | `theme/` 之外裸 `<数字>.dp` 字面量次数 |

仅说明、不参与棘轮预算的指标归类在 `INFO_METRICS`：`ui_kotlin_files`、`ui_lines_of_code`、`empty_state_forwarded_actions`、`snackbar_host_uses`、`show_snackbar_calls`、`horizontal_scroll_usages`、`allowlisted_separator_files`、`allowlisted_horizontal_scroll_files`、`allowlisted_raw_snackbar_files`。

## 4. 豁免规则

- **`*Previews.kt` 样张画廊**：文件名以 `Previews.kt` 结尾的文件跳过分隔符与可见文案统计（预览样张不进入生产界面）。
- **`theme/` 目录**：跳过 `sub_48dp_literal_sizes` 与 `bare_dp_literals_outside_theme`（设计令牌允许直接声明 dp）。
- **白名单**：`ALLOWLISTS` 按类别列出相对 `ui/` 根的路径，每条必须带原因。当前 6 条：

| 类别 | 文件 | 原因 |
|---|---|---|
| `separator_literals` | `player/PlayerExternalSubtitle.kt` | 兼容旧版持久化标签「中文 · 文件名」的分隔符解析，不拼装新界面文案 |
| `separator_literals` | `player/PlayerTrackEffects.kt` | 轨道标签内部拼接分隔符（语言名 + 文件名/轨道描述），显示文案由资源与轨道策略约束 |
| `separator_literals` | `about/AboutScreen.kt` | 开源许可列表项目符号「•」，非文案拼接分隔符 |
| `horizontal_scroll` | `components/BreadcrumbBar.kt` | 面包屑路径超长时单行横向滚动并随焦点自动滚动，属于设计允许的边界例外 |
| `horizontal_scroll` | `player/PlayerBottomChrome.kt` | 底栏工具行宽度不足时横向滚动且首屏保留五个必显入口，播放队列末尾滚动可达，按钮保持 48dp 热区 |
| `raw_snackbar_host` | `components/AppSnackbarHost.kt` | 唯一允许直接调用 Material3 `SnackbarHost` / `Snackbar` 的主题化宿主实现 |

白名单豁免只作用于对应类别（例如分隔符白名单不免除可见文案判据）。

## 5. 自测覆盖（`scripts/tests/test_ux_static_audit.py`）

- 通过 `AuditPaths.from_root(root, allowlists=...)` 与 `--root` 注入临时夹具仓库，不依赖真实源码即可逐条验证判据。
- **判据正反例**：注释/字符串遮罩；`EmptyState` 主按钮（命名变体、默认变体、旧 `AppPrimaryButton`、第 4 位置参数、转发 `action`、函数定义跳过）；Snackbar 裸调用与白名单豁免、主题化宿主与 `showSnackbar`；分隔符正例/白名单/`*Previews.kt`/注释；可见文案 `Text`、命名参数、`AppButton` 位置中文文案、模板字符串与英文反例；字符串资源阈值边界、多 locale 取最长值、实体反转义与标签剥离、非 `strings*.xml` 忽略；48dp 尺寸正反例与 `theme/` 排除；裸 `IconButton`；`clickable` / `combinedClickable` / `selectable` 的 role 正反例；`liveRegion` / `heading` / `LazyRow`；横向滚动白名单与注入式白名单。
- **预算与 CLI**：`--check` 退出码 0/1；超 `max` 与低于 `min`；预算缺失、非法 JSON、顶层非对象；schema/source 错误、未知指标、缺少关键指标、规则非对象、缺少 `flow_budgets`；flow 表实际值/预算列/预算配置三方不一致、未知标签、行数不一致、文档缺失、重复 id、负数；`--write-report` 写入注入根目录。
- **防脱节守卫（针对真实仓库）**：
  - 白名单每条路径必须仍存在且原因非空；把白名单清空后重新扫描，每条白名单必须仍命中对应判据（避免文件改名后白名单静默失效或堆积）。
  - `app/src/main/java` 中判据依赖的组件签名必须存在：`fun AppButton(`、`fun EmptyState(`、`fun AppSnackbarHost(`、`fun AppFocusIconButton(`、`fun AppUndoSnackbarHost(`、`fun AppPrimaryButton(`、`enum class AppButtonVariant`、`AppButtonVariant.Primary`。
  - `AppButton` 参数顺序必须保持 `text, onClick, modifier, variant, options` 且 `variant` 默认 `AppButtonVariant.Primary`；`EmptyState` 必须保留 `action` 参数。
  - `ux-static-budget.json` 的棘轮指标集合必须等于 `CHECKED_METRICS`；`scan_ui` 产出指标集合必须等于 `CHECKED_METRICS ∪ INFO_METRICS`（新增指标未归类或未进预算即失败）。
  - `.github/workflows/android-ci.yml` 的 `build` job 中两条命令必须存在且位于 design-adoption 之后、detekt/ktlint 之前；`scripts/preflight.sh` 必须包含同样两条命令。
  - 本文必须列出全部 `CHECKED_METRICS` 指标、全部白名单路径与自测脚本路径。

## 6. 已知限制

- **尾随 lambda 写法不匹配**：`.clickable { … }`、`.combinedClickable { … }`、`.selectable { … }`、`.toggleable { … }` 不带圆括号时不进入 role 判据；当前仓库都使用带括号调用。
- **`toggleable` 未纳入 role 判据**：当前只检查 `.clickable` / `.combinedClickable` / `.selectable`；`toggleable` 目前由 `SwitchRow`、`FilterToggleChip` 等组件显式传 `role`，由代码评审与组件测试覆盖。
- **分隔符与文案判据基于正则**：只识别直接字符串字面量；通过常量拼接、`stringResource` 或跨行拼接构造的文案不在扫描范围。中文判定只匹配 CJK 统一表意文字区间 `\u4e00-\u9fff`，不含中文标点或扩展区汉字。
- **AppButton 位置变体判定**：只认命名 `variant =` 或第 4 个位置参数；`AppButton` 参数顺序变化时必须同步 `is_primary_app_button` 与自测守卫。第 5 个位置参数 `options` 不参与主按钮判定。
- **role 判据的块级匹配**：以最外层括号（按圆括号平衡）为调用块，块内出现任意 `role =` 即视为满足；不分析嵌套 lambda 中 role 属于哪一层调用。
- **字符串资源解析**：用正则匹配 `<string name="…">…</string>`，不处理 `translatable` 语义、plurals、CDATA 与转义换行；只读取 `res/values*/strings*.xml`。
- **flow 表解析**：要求 `docs/flow-audit.md` 旅程表为 10 列且预算列符合 `≤N / N / N / ≤N` 格式；格式漂移会解析出 0 条并因行数不一致而失败。
- **白名单质量**：自测只保证路径存在且仍命中，原因文字是否合理仍需代码评审。
- **性能**：真实仓库全量扫描约 5–7 秒；自测中的真实仓库守卫只做一次空白名单扫描。

## 7. 如何新增判据

1. 在 `scan_ui` 中新增指标计数与 findings 类别（如需白名单，在 `ALLOWLISTS` 增加带原因的路径）。
2. 受预算约束的指标加入 `CHECKED_METRICS`，并在 `docs/backlog/audits/ux-static-budget.json` 的 `ratchet.metrics` 增加 `min` 或 `max` 规则；仅说明指标加入 `INFO_METRICS`。`CHECKED_METRICS` 与 `INFO_METRICS` 不得重叠。
3. 在 `scripts/tests/test_ux_static_audit.py` 为新指标补充夹具正例与反例；若依赖新组件签名，在 `RepositoryGuardTests` 增加签名守卫；若新增白名单类别，在 `ALLOWLIST_CATEGORIES` 增加类别映射。
4. 在本文「判据清单」「豁免规则」同步补充新指标与白名单条目（自测会检查文档覆盖）。
5. 若存在已知误报或覆盖边界，写入本文「已知限制」，不要用放宽预算或 skip/ignore 规避。
6. 本地验证两条命令后，再运行 `python3 scripts/ux-static-audit.py --write-report` 刷新归档报告。

## 8. 本地复跑

```bash
python3 -m unittest discover -s scripts/tests -p 'test_*.py'
python3 scripts/ux-static-audit.py --check
```
