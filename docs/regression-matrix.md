# 回归测试矩阵

本矩阵定义 OneFrame 发布前需覆盖的屏幕尺寸、字号、主题、语言与交互维度，并与自动化门禁对应。

## 1. 尺寸与方向

| 场景 | 代表尺寸 | 覆盖方式 |
|---|---|---|
| 小屏竖屏 | 320×568dp | 断点策略单测（compact）；`WindowSizeTest` 经 `DeviceConfigurationOverride.ForcedSize` + `FontScale(2.0f)` 验证顶栏与主次按钮可见；320dp 横屏大字号设置页仪器测试 |
| 常规竖屏 | 411×891dp | 仪器测试默认模拟器；主题/字号巡检截图 |
| 紧凑横屏 | 320dp 高 | 320×320dp + 2.0× 字号设置页压力测试 |
| 横屏 | 891×411dp | 播放器横屏音频布局测试；`WindowSizeTest` 经 `ForcedSize(891×411dp)` 验证 AudioPlayerLayout 控制组位于标题右侧 |
| 中等宽度 | 600–839dp | `ScreenLayoutPolicy.widthClass` 单测（MEDIUM，主题网格 2 列） |
| 宽屏/平板 | ≥840dp | 断点单测（EXPANDED，主题网格 4 列，内容限宽 840dp）；`WindowSizeTest` 经 `ForcedSize(1280×800dp)` + 1.3× 字号验证顶栏与操作区可见 |

## 2. 字号

| 倍率 | 覆盖 |
|---|---|
| 1.0× | 默认全部仪器测试 |
| 1.3× | 设置页截图基线 `font_1.3_settings.jpg` |
| 1.5× | 设置页截图基线与 SettingsScreenTest 仪器测试 |
| 2.0× | 设置/目录/首页/播放器截图基线、HiddenMediaFontScaleTest、AppPlayerFlowTest 端到端冒烟、WindowSizeTest 紧凑屏配置覆盖、设置页 320dp 压力测试 |

## 3. 主题

- 九套主题 × 四屏（设置/目录/首页/播放器）36 张 + 字号巡检 6 张共 42 张基线截图（`docs/design-assets/theme-screens/`），`./scripts/theme-audit.sh --compare` 做 RMSE 像素对比（阈值 0.03；截图缺失、数量不符或解析失败即失败）；`scripts/docs-gate.py` 断言基线数量等于 `AppThemeId.entries.size × 4 + 6`。
- `PaletteContrastTest`（22 个用例）：文字/语义色 ≥4.5:1、一级文字 ≥7:1、图形/控件边框/开关 ≥3:1、媒体遮罩真实半透明合成 ≥4.5:1、无蓝紫相位、色弱模拟距离 ≥0.04、表面层级 ΔL、高对比度增强与 Snackbar 反色配对。
- 高对比度文字模式由 `OneFrameTheme` 读取 `high_text_contrast_enabled` 自动增强。

## 4. 语言与 RTL

- `StringResourceParityTest` 校验 `values` 与 `values-en` 键、占位符与 XML 良构。
- RTL 仪器测试：`PlayerSeekBarRtlTest`、`BreadcrumbBarRtlTest`；ChevronRight 在 RTL 下水平镜像。
- 系统语言切换后由 localeConfig 支持 zh-CN/en；界面文案使用字符串资源。

## 5. 常规验证命令

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug assembleDebug compileDebugAndroidTestKotlin
./gradlew :app:connectedDebugAndroidTest
./scripts/theme-audit.sh --compare
python3 scripts/ux-static-audit.py --check
```

- 仪器测试经 `testOptions.execution = "ANDROIDX_TEST_ORCHESTRATOR"` 使用 AndroidX Test Orchestrator（`androidx.test:orchestrator:1.6.1`），每个用例独立进程且 `clearPackageData=true`；Gradle 自动安装 Orchestrator APK。
- **CI 设备回归**：`.github/workflows/android-ci.yml` 的 `instrumented` job 在 ubuntu-24.04 上经 `reactivecircus/android-emulator-runner`（固定 commit SHA，v2.38.0）启动 API 34 Google APIs x86_64 模拟器并执行 `./gradlew :app:connectedDebugAndroidTest`，覆盖 `pull_request`、`main` push、每日 nightly `schedule` 与 `workflow_dispatch`；始终上传 `app/build/reports/androidTests/connected/` 与 `app/build/outputs/androidTest-results/connected/` 为 `android-instrumented-test-reports` artifact。`build` job 仍保留 `compileDebugAndroidTestKotlin` 快速编译门禁。
- **端到端与系统集成套件**：`flow/SystemJourneyTest`（深链、快捷方式、外部分享临时 WAV、未授权导入引导）、`flow/AppPlayerFlowTest`、`system/SystemComponentsInstrumentedTest`（Manifest 入口/服务类型/挂件广播边界 + `androidx.test.uiautomator:uiautomator:2.3.0` 启动目录深链）、`ui/tv/TvFocusTest`（D-pad 首焦点/方向移动/中心键激活/弹窗焦点归还）、`ui/navigation/ScreenStateRestorationTest`（`StateRestorationTester` 模拟重建恢复设置二级页与搜索词，运行于仪器测试以避免引入 Robolectric）与 `ui/adaptive/WindowSizeTest`（`DeviceConfigurationOverride` 多尺寸/字体倍率/深色模式）。
- `flow/AppPlayerFlowTest`、`ui/settings/SettingsScreenTest`、`ui/player/PlayerAudioLayoutTest` 以及新增的 `flow/SystemJourneyTest`、`ui/tv/TvFocusTest`、`ui/navigation/ScreenStateRestorationTest`、`ui/adaptive/WindowSizeTest` 使用 `createAndroidComposeRule<ComponentActivity>()` 提供真实 Activity 宿主与重建能力，其余既有组合测试保持 `createComposeRule()`。
- Compose 编译器指标与稳定性报告输出在 `app/build/reports/compose/`（被 gitignore），查看方式见 `docs/release.md`「构建诊断与仪器测试隔离」。

## 6. UX 静态扫描与预算门禁（R1A-02 / R1A-06）

`scripts/ux-static-audit.py` 为纯标准库、只读扫描脚本，扫描 `app/src/main/java/com/liyifan/oneframe/ui` 与字符串资源，输出可复跑的 UX 静态指标；预算定义在 `docs/backlog/audits/ux-static-budget.json`，归档报告位于 `docs/backlog/audits/ux-static-audit-report.md` 与 `.json`。

```bash
# 扫描并打印摘要（读取默认预算文件，不写文件）
python3 scripts/ux-static-audit.py
# 打印结构化 JSON
python3 scripts/ux-static-audit.py --json
# 按预算校验静态指标上限/下限与 6 条核心旅程预算，失败退出码 1
python3 scripts/ux-static-audit.py --check
# 重新生成归档 Markdown + JSON 报告（同时校验预算）
python3 scripts/ux-static-audit.py --check --write-report
# 指定其他预算文件
python3 scripts/ux-static-audit.py --check --budget path/to/budget.json
```

- **扫描项**：`EmptyState(` 调用数及 `action = { ... }` 内必须使用 `AppPrimaryButton`；Material3 裸 `SnackbarHost(`/`Snackbar(`（全局提示统一经 `AppNoticeHost`）；硬编码分隔符字面量与生产界面中文字面量；单资源 key 超过 120 字符的长文案；小于 48dp 的尺寸字面量；裸 `IconButton(`；`.clickable(` 缺 `role =`；`liveRegion`/`heading` 语义声明；`horizontalScroll(`（白名单外为 0）；`LazyRow(`；`ui/theme` 外裸 dp 字面量。
- **白名单**：脚本内 `ALLOWLISTS` 逐条注明原因（面包屑横向滚动、挂件/旧标签分隔符、静态预览样张等），报告归档同步列出；新增命中不得增加，需修复或附原因入白名单。
- **预算**：`ux-static-budget.json` 的 `ratchet.metrics` 设各指标 `min`/`max` 棘轮；`flow_budgets.journeys` 保存 6 条核心旅程的点击/字段/字符/页面预算，`--check` 会解析 `docs/flow-audit.md` 校验实际值、预算列与配置三方一致；纯 JVM 测试 `app/src/test/java/com/liyifan/oneframe/ui/ux/UxBudgetConfigTest.kt` 同步校验预算配置格式与 `docs/flow-audit.md` 对齐。
- **边界**：设备端 `connectedDebugAndroidTest` 的真实点击计数 `UxMeter` 尚未实现（`AppPlayerFlowTest` 仍只做可见/文本断言）；当前 R1A-02 以静态指标 + flow 预算配置门禁收口。CI 工作流接入由后续工作流变更处理，本轮不修改 `.github/workflows`。

## 7. 性能基线（Macrobenchmark / AND-48）

- **模块**：`:macrobenchmark`（`macrobenchmark/`，`com.android.test`，`targetProjectPath = ":app"`）；被测变体为 `:app` 的 `benchmark` buildType（`initWith(release)` + debug 签名 + `isDebuggable = false` + `isProfileable = true`），复用 release 的 R8、资源精简与 Baseline Profile。
- **用例与指标**：
  - 冷启动 `StartupBenchmark`：`StartupTimingMetric`（`timeToInitialDisplayMs` / `timeToFullDisplayMs`，即 startupTimeMs），对比 `CompilationMode.DEFAULT` 与 `CompilationMode.None()`。
  - 首页滚动 `ScrollBenchmark`：`FrameTimingMetric`（`frameDurationCpuMs` / `frameOverrunMs`，即 frameTiming）；测量前由 `BenchmarkLibrarySeed` 写入 `Music/BenchNN` 静音 WAV 种子媒体并导入 32 个文件夹，启动首页等待种子文件夹就绪后经 UiAutomator 固定上滑 5 次，保证首页网格真实滚动渲染。
- **运行命令**：
  ```bash
  ./gradlew :macrobenchmark:connectedBenchmarkAndroidTest
  ```
  结果 JSON 输出到 `macrobenchmark/build/outputs/connected_android_test_additional_output/`。
- **CI**：`.github/workflows/android-ci.yml` 的 `macrobenchmark` job 仅在 nightly `schedule` 与 `workflow_dispatch` 触发，在 API 34 模拟器上执行上述命令并上传 `macrobenchmark-reports` artifact（JSON 报告与测试报告）；首次失败后换新模拟器原样重试一次，两次都失败仍判失败。模拟器仅验证可运行与相对回归，正式基线以真机为准。
- **基线记录**：指标说明、记录流程与空白基线表见 `docs/backlog/audits/benchmark-baseline.md`；首次实测由主流程或真机补填。

## 7. 覆盖率棘轮门禁（ENG-40）

`scripts/coverage-ratchet.py` 读取 Kover 生成的 `app/build/reports/kover/reportDebug.xml`，按包汇总行覆盖率并与 `docs/backlog/audits/coverage-baseline.json` 比较；报告区分 domain 与 Android 层。任一包或总量低于基线超过容差（0.05 个百分点）时退出码为 1。

```bash
# 生成报告并按基线校验
./gradlew :app:koverXmlReportDebug
python3 scripts/coverage-ratchet.py --check
# 只打印按包覆盖率
python3 scripts/coverage-ratchet.py
# 覆盖率上升后重写基线
python3 scripts/coverage-ratchet.py --update
```

Kover 报告排除 Android 生成类与 `*_Impl`、`*_Factory`、`*ComposableSingletons$*` 等生成代码；HTML 报告在 `app/build/reports/kover/reportDebug/html`。

