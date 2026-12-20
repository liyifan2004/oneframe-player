# 一格 OneFrame · UX 静态扫描与预算报告

> 由 `scripts/ux-static-audit.py --write-report` 只读生成；源码根 `app/src/main/java/com/liyifan/oneframe/ui`。
> 归档文件：`docs/backlog/audits/ux-static-audit-report.md` 与 `.json`。

## 指标总览

| 指标 | 当前值 | 说明 |
|---|---:|---|
| `ui_kotlin_files` | 316 | UI Kotlin 文件数 |
| `ui_lines_of_code` | 79484 | UI Kotlin 代码行数（含注释） |
| `empty_state_calls` | 33 | `EmptyState(` 调用点数量 |
| `empty_state_actions_without_primary_button` | 0 | `action = { ... }` 内未使用主操作按钮（`AppButton` 省略 variant 或 `AppButtonVariant.Primary`，或旧 `AppPrimaryButton`）的空态数 |
| `empty_state_forwarded_actions` | 1 | 包装器转发 `action = action` 的空态数 |
| `raw_snackbar_host_calls` | 0 | 统一宿主外直接使用 Material3 `SnackbarHost(` 次数 |
| `raw_snackbar_component_calls` | 0 | 统一宿主外直接使用 Material3 `Snackbar(` 次数 |
| `snackbar_host_uses` | 8 | `AppSnackbarHost` / `AppUndoSnackbarHost` 调用次数 |
| `show_snackbar_calls` | 12 | `showSnackbar(` 调用次数 |
| `hardcoded_separator_literals` | 0 | 白名单外硬编码分隔符字面量（`·`、`|`、`•` 等） |
| `hardcoded_visible_copy_literals` | 0 | 生产界面 `Text` / 按钮组件位置参数中文文案与 `text/title/label/description` 中文字面量 |
| `long_string_resources_over_120_chars` | 35 | 单资源 key 各 locale 最长值超过 120 字符的数量 |
| `sub_48dp_literal_sizes` | 0 | 尺寸字面量小于 48dp（触控基线）数量 |
| `bare_icon_button_calls` | 0 | 裸 Material3 `IconButton(` 数量（应改用 `AppFocusIconButton`） |
| `clickable_calls_without_role` | 0 | `.clickable(` / `.combinedClickable(` / `.selectable(` 调用块缺少 `role =` 的数量 |
| `live_region_declarations` | 58 | `liveRegion =` 语义声明数量 |
| `heading_declarations` | 50 | `heading()` 语义声明数量 |
| `horizontal_scroll_usages` | 2 | `horizontalScroll(` 总次数 |
| `disallowed_horizontal_scroll` | 0 | 白名单外横向滚动次数 |
| `lazy_row_usages` | 2 | `LazyRow(` 次数（首页轨道列表允许） |
| `bare_dp_literals_outside_theme` | 0 | `ui/theme` 外裸 dp 字面量（与 `DesignSystemGateTest` 互补） |

## 预算校验

通过：`docs/backlog/audits/ux-static-budget.json` 全部静态指标阈值与 6 条 flow 预算一致。

## 违例明细（findings）

全部受约束类别为 0 命中。

## 白名单（每条注明原因）

### `separator_literals`

- `ui/player/PlayerExternalSubtitle.kt`：兼容旧版持久化标签「中文 · 文件名」的分隔符解析，不拼装新界面文案
- `ui/player/PlayerTrackEffects.kt`：轨道标签内部拼接分隔符（语言名 + 文件名/轨道描述），显示文案由资源与轨道策略约束
- `ui/about/AboutScreen.kt`：开源许可列表项目符号「•」，非文案拼接分隔符

### `horizontal_scroll`

- `ui/components/BreadcrumbBar.kt`：面包屑路径超长时单行横向滚动并随焦点自动滚动，属于设计允许的边界例外
- `ui/player/PlayerBottomChrome.kt`：底栏工具行宽度不足时横向滚动且首屏保留锁定、音轨字幕、定时、音量、倍速五个必显入口，播放队列置于末尾滚动可达，每个按钮保持 48dp 热区不压缩

### `raw_snackbar_host`

- `ui/components/AppSnackbarHost.kt`：AppSnackbarHost 唯一允许直接调用 Material3 SnackbarHost/Snackbar 的主题化宿主实现

## 核心旅程预算（与 docs/flow-audit.md 对齐）

| 旅程 | 点击 | 字段 | 字符 | 页面 | 预算（点击 / 字段 / 字符 / 页面） |
|---|---:|---:|---:|---:|---|
| 1 首次导入文件夹 | 5 | 0 | 0 | 5 | ≤5 / 0 / 0 / ≤5 |
| 2 搜索找片播放 | 2 | 1 | 4 | 3 | ≤2 / 1 / 4 / ≤3 |
| 3 首页续播 | 1 | 0 | 0 | 2 | ≤1 / 0 / 0 / ≤2 |
| 4 修改单条媒体显示标题 | 4 | 1 | 8 | 3 | ≤4 / 1 / 8 / ≤3 |
| 5 为单条媒体打标签 | 5 | 0 | 0 | 3 | ≤5 / 0 / 0 / ≤3 |
| 6 设置改主题 / 字号 | 3 | 0 | 0 | 3 | ≤3 / 0 / 0 / ≤3 |

## 复跑方式

```bash
python3 scripts/ux-static-audit.py --check
python3 scripts/ux-static-audit.py --write-report
```
