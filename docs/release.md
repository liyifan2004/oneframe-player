# 发布与应用内更新

## 机制概览

- **更新源**：公开 GitHub 仓库 `liyifan2004/oneframe-player` 的 Releases。应用读取网页端 `https://github.com/liyifan2004/oneframe-player/releases/latest` 的 302 跳转地址（不使用 GitHub REST API，无匿名限流），**不内置任何 GitHub token 或密钥**；因此仓库必须保持公开。
- **版本契约**：
  - `versionName` 唯一来源是 `gradle/libs.versions.toml` 的 `appVersionName`，`app/build.gradle.kts` 只通过 `libs.versions.appVersionName.get()` 读取；`versionCode` 位于 `app/build.gradle.kts`。`scripts/release.sh` 只改写这两处，`scripts/preflight.sh` 校验唯一来源未被绕过。
  - GitHub Release 的 `tag_name` 为 `v<versionName>`（如 `v0.2.1`），其中 `<versionName>` 必须与 APK 的 `versionName` 完全一致。
  - Release 至少包含一个 `.apk` 资产（本仓库固定上传 `app-release.apk`）。
  - `versionCode` 必须严格大于上一版本；应用下载后会校验 APK 的包名、`versionCode`、`versionName` 与签名证书 SHA-256，不合法则拒绝。
- **检查时机**：
  - 应用每次回到前台（带 60 秒节流）立即检查；
  - WorkManager 周期任务每 6 小时检查一次（需联网；系统可能因省电策略延后）；
  - 设置页「软件更新」卡可手动「检查更新」。
- **下载策略**：
  - 当前网络为不计费网络（Wi‑Fi 等 `NOT_METERED`）时立即静默下载到 `filesDir/updates/`；
  - 移动网络下仅登记待下载，交给 WorkManager 的 `UNMETERED` 约束任务，在连接 Wi‑Fi 后自动下载；
  - 下载由 WorkManager 前台任务（`dataSync` 通知显示进度）在后台执行，退出应用或进程被杀后仍从本地临时文件断点续传（带 `Range` 与 `If-Range`，校验 `ETag`/`Last-Modified`）；下载完成校验长度与 APK 的包名、`versionCode`、`versionName` 与签名后，以 `commit` 写入就绪状态与「已校验」标记，安装前再次复验文件长度与标记，并重跑 `UpdateApkVerifier` 校验包名、版本与签名；
  - 下载完成后写入本地状态，应用内弹出「新版本已就绪」对话框，设置页同时显示「立即更新到 vX」。
- **安装**：
  - 点击「立即更新」通过 `FileProvider` + 系统安装器安装（`ACTION_VIEW` + `application/vnd.android.package-archive`）。
  - 首次使用需在系统「允许来自此来源的应用」中允许本应用安装未知应用；应用会跳到对应设置页，返回后自动继续拉起安装器（一次性授权，后续免操作）。
  - 系统安装器仍会显示一次系统级确认（Android 非设备所有者应用无法静默安装）。
- **签名**：后续版本必须使用同一把 release 签名密钥，否则系统会拒绝覆盖安装。

## 本地签名密钥（严禁提交）

- `keystore/release.jks` 与 `keystore.properties` 已被 `.gitignore` 忽略。
- 首次配置参考 `keystore.properties.example`：
  ```
  storeFile=keystore/release.jks
  storePassword=...
  keyAlias=oneframe
  keyPassword=...
  ```
- 请将这两个文件与密码另行安全备份；丢失后无法再向已安装用户推送可覆盖更新。
- 没有 `keystore.properties` 时，`app/build.gradle.kts` 的 release 构建会回退使用 debug 签名。该构建**仅用于本地/CI 构建校验，产物不可分发**，不得上传为发布资产或安装分发给用户。
- 正式签名只在本地或受保护环境（具备受保护的 `keystore.properties` 与 `keystore/release.jks`）进行，通过 `scripts/release.sh` 发布；发布前必须用 `apksigner verify` 校验签名。

### CI 中的 Release 构建校验

- `.github/workflows/android-ci.yml` 的 `build` job 运行 `testReleaseUnitTest`、`lintRelease` 与 `assembleRelease`，用于提前暴露 Release 专属问题（R8 keep 规则、资源精简、release 变体编译/单测/Lint）。
- CI 环境不提供 `keystore.properties`，因此 `assembleRelease` 产物使用 debug 签名回退；CI **只把该产物当作构建校验结果**，成功即止，**不上传 APK、不创建 Release、不冒充正式签名产物**。
- 可追溯产物由 `release-build-metadata` artifact 上传：`release-build-summary.txt`（应用版本号 `versionName`/`versionCode`、提交 SHA、APK 路径/字节大小/SHA256、签名状态说明）与 R8 `mapping.txt`（混淆映射，用于还原 release 崩溃堆栈）；摘要同时写入 GitHub Step Summary。
- 需要安装验证或仪器测试时使用 debug 变体（`./gradlew assembleDebug`、`./gradlew connectedDebugAndroidTest` 与 CI `instrumented` job），不使用 CI 的 release 校验产物。
- 正式签名的 release APK 仅通过上述本地/受保护环境流程生成并上传 GitHub Releases。

## 发布新版本

1. 确保本机已登录 `gh`、工作区干净且位于与 `origin/main` 一致的 `main` 分支；模拟器已连接时建议传 `--with-device-tests`。
2. 执行：
   ```bash
   scripts/release.sh 0.2.1 "本次更新说明" [--with-device-tests]
   ```
   脚本会：校验 `gh` 登录与远端无同名 tag/Release → 递增 `app/build.gradle.kts` 的 `versionCode`、更新 `gradle/libs.versions.toml` 的 `appVersionName`（经递增语义校验）→ 运行 `scripts/preflight.sh`（`docs-gate.py`、设计采用度基线、版本唯一来源校验、`testDebugUnitTest`、`lintDebug`；带 `--with-device-tests` 时追加 `connectedDebugAndroidTest` 与 `theme-audit.sh --compare`，否则在 `build/preflight-skip-reason.txt` 记录跳过原因）→ 构建 Debug/Release APK → 用 `apksigner verify` 校验签名 → 提交 `chore(release): v0.2.1`（含两处版本文件）并建本地 tag → **先创建 draft Release 并上传 `app-release.apk`** → `git push --atomic` 原子推送 `main` 与 tag → 发布 draft Release。构建、签名、推送或草稿创建任一环节失败时自动恢复 `app/build.gradle.kts` 与 `gradle/libs.versions.toml` 并清理本地提交/草稿；发布 draft 失败时保留草稿并打印恢复命令 `gh release edit v0.2.1 --draft=false`。
3. 如需手动复核，可运行 `./scripts/preflight.sh --with-device-tests`。
4. 用户首次手动安装一次新签名规则的 Release APK（从 GitHub Releases 页面下载安装）；之后应用内即可自动检查、Wi‑Fi 下载并一键更新。

## 构建诊断与仪器测试隔离

- **Compose 编译器报告**：`app/build.gradle.kts` 的 `composeCompiler` DSL 将指标与稳定性报告输出到 `app/build/reports/compose/`（位于被 gitignore 的 `build/`，无需提交）。执行任一 Kotlin 编译任务（如 `./gradlew compileDebugKotlin` 或 `./gradlew assembleDebug`）后查看：
  - `module*.json` / `module*.txt`：统计 Composable 数量、skippable/restartable 计数与编译耗时；
  - `classes*.txt` 与 `composables*.txt`：标记 unstable 参数类型，并列出每个 Composable 的稳定性与是否可跳过。
  CI 的 `Android CI` 在工作流中上传可选产物 `compose-compiler-reports`（目录不存在时忽略）。
- **AndroidX Test Orchestrator**：`app/build.gradle.kts` 声明 `androidTestUtil(libs.androidx.test.orchestrator)`（`androidx.test:orchestrator:1.6.1`）、`testOptions.execution = "ANDROIDX_TEST_ORCHESTRATOR"` 与 `testInstrumentationRunnerArguments["clearPackageData"] = "true"`。运行 `./gradlew :app:connectedDebugAndroidTest` 或 `./scripts/preflight.sh --with-device-tests` 时 Gradle 自动安装 Orchestrator APK，每个用例在独立进程运行并在用例前后清空应用数据。直接执行 `adb shell am instrument`（例如 `scripts/theme-audit.sh` 的单类巡检）不经过 Orchestrator；需要进程隔离时统一走 Gradle 任务。
- **CI 模拟器仪器测试**：`.github/workflows/android-ci.yml` 新增 `instrumented` job，经 `reactivecircus/android-emulator-runner`（固定 SHA `a421e43855164a8197daf9d8d40fe71c6996bb0d`，v2.38.0）在 ubuntu-24.04 启动 API 34（Google APIs、x86_64、Pixel 6）模拟器运行 `./gradlew :app:connectedDebugAndroidTest`，触发条件为 `pull_request`、`main` push、每日 nightly `schedule`（UTC 19:00）与 `workflow_dispatch`；报告目录 `app/build/reports/androidTests/connected/` 与 `app/build/outputs/androidTest-results/connected/` 以 `android-instrumented-test-reports` artifact 上传。`androidTestImplementation` 新增 `androidx.test.uiautomator:uiautomator:2.3.0` 供系统级深链启动旅程使用；`StateRestorationTester` 状态恢复测试放在 `androidTest`（不引入 Robolectric）。

## android-cli 发布巡检（只读，可选）

> 本机 `android` CLI 版本以 `android --version` 为准（当前实测 `1.1.17205650`）。以下命令用于补充发布前的人工/自动化证据，输出统一放到被 gitignore 的 `build/android-cli/`；不属于阻断门禁，设备与预览项按需执行。命令参数以 `android <子命令> --help` 为准，不确定的子命令不要编造。

1. 环境与设备确认：
   ```bash
   android --version
   android info
   android emulator list --long
   adb devices
   ```
2. Compose 预览无设备出图（`ui/theme/DesignSystemPreviews.kt` 已有九主题/大字号/组件状态/RTL/确认弹窗/进度条气泡共 15 个 `@Preview`，另有首页、目录、隐藏页预览）：
   ```bash
   mkdir -p build/android-cli
   android preview list :app
   android preview render :app --fqn <从 preview list 输出的 FQN> --component-tree --output build/android-cli/preview
   ```
   渲染完可运行 `android preview release` 释放预览引擎资源；重点核对九主题、1.4×/2.0× 大字号、RTL 与弹层状态无裁切/重叠。
3. 设备布局树与带标注截图（首页、搜索、设置、播放器边界：输入法弹出、横屏、TV D-pad）：
   ```bash
   android layout --pretty --output build/android-cli/home-layout.json
   android screen capture --annotate --output build/android-cli/home.png
   android screen resolve --screenshot build/android-cli/home.png --string "#3"
   android input tap text=设置
   android input key back
   ```
   `android layout` 输出 UI 树 JSON，用于核对 `content-desc`、可点击节点与焦点；`screen capture --annotate` 给元素标号，`screen resolve` 可把 `#N` 替换成中心坐标。
4. 冒烟旅程：当前安装的 `android` CLI **没有 `journey` 子命令**（`android --help` 无此项），因此不提供虚构的 journey XML 命令。冒烟旅程用 `android input`（`tap`/`text`/`key`/`swipe`/`scroll`）逐步驱动并在关键步骤执行 `android screen capture` 留证，或直接运行已有仪器测试：`AppPlayerFlowTest`（首页→目录→播放→返回）、`SystemJourneyTest`（深链/快捷方式/外部分享/未授权导入）、`SystemComponentsInstrumentedTest`（系统组件与深链启动）、`TvFocusTest`（遥控器焦点）与 `WindowSizeTest`（多尺寸/字号）；建议真机继续覆盖后台/画中画/Widget 实机交互。
5. APK 分析（在 `./gradlew assembleRelease` 之后）：
   ```bash
   android analyze app/build/outputs/apk/release/app-release.apk --analysis basic,permissions,optimization --format json > build/android-cli/apk-analysis.json
   ```
   用于核对权限、体积、资源/方法数与 baseline profile 落地情况，与 `apksigner verify`、`scripts/preflight.sh` 结果互相补充。
6. `scripts/preflight.sh` 在结尾打印 `android-cli` 是否可用（只读提示，不联网、不阻断）；`docs/release-checklist.md` 提供可选巡检勾选项。

## 已验证流程（模拟器 Android 16）

> 以下按时间倒序保留历史发布记录，其中「八套主题 / 32–38 张基线 / 旧仪器测试数」等为当时版本的事实；当前为九套主题（含纯黑 OLED）/ 42 张基线（36 主题四屏 + 6 字号），最新验证口径见 `docs/feature-ledger.md` 与 `docs/regression-matrix.md`。

- v0.2.0 检查 releases/latest 重定向：与远端同版本 → 「已是最新版本」；断网 → 「网络不可用，无法检查更新」。
- v0.2.0 自动更新链路：发现新版本 → Wi‑Fi 自动下载 → 弹出「新版本已就绪」→ 设置卡显示「立即更新到 vX」→ 首次点击「立即更新」跳到系统「安装未知应用」设置，授权后返回自动拉起系统安装器，确认框显示「一格 / Do you want to update this app?」。
- v0.2.1（新包名 `com.liyifan.oneframe`）公开发布后，从 releases/latest 下载安装并检查更新：显示「当前版本 v0.2.1 / 已是最新版本」；WorkManager 周期任务经 `dumpsys jobscheduler` 确认注册。
- v0.3.0 已发布：八套浅深主题与首轮交互优化；Release 资产 `app-release.apk` 已上传。
- v0.3.1 已发布：修复浅色主题下播放器主播放键、音频页控件、进度条与弹层滑杆对比度；已在模拟器验证锌白石墨主题的视频与音频播放页。
- v0.3.2 已发布：修复主按钮加载态转圈对比度、HUD 音量/亮度进度条与媒体续播进度条浅色可见性；`PaletteContrastTest` 新增一级文字 ≥7:1 断言。
- v0.4.0 已发布：手势即时单击与取消回滚、TalkBack 无障碍动作与语义、HUD 计时修复、导入页虚拟化、更新安全校验（HTTPS 白名单/签名证书 SHA-256/路径边界）、allowBackup=false、前台服务异常防护、PCM Float 增益、播放进度 5 秒节流。
- v0.4.1 已发布：跟随系统深浅、长按倍速 1.5x/2x/3x、自适应单色启动图标与通知小图标、浅色音频主播放键描边。
- v0.4.2 已发布：全局搜索（标题/文件名、防抖、视频/音频/未看完筛选、零结果救援）、目录排序与筛选、拔耳机自动暂停且通知停止保留进度。
- v0.4.3 已发布：嵌入音轨与字幕轨道选择、关于/隐私/开源许可页、设置 JSON 导出/导入备份。
- v0.4.4 已发布：视频画中画、亮度无障碍弹层、媒体收藏与收藏筛选（Room v1→v2 迁移）。
- v0.4.5 已发布：首页「我的收藏」轨道与清空最近播放、更新下载进度条与「忽略此版本」策略。
- v0.4.6 已发布：播放队列弹层、循环模式（关闭/列表循环/单曲循环）与自动下一集；GitHub Actions CI、SECURITY/ROADMAP/CONTRIBUTING 与发布检查清单。
- v0.4.7 已发布：静态应用快捷方式（搜索/导入）、播放历史页、睡眠定时 3 秒渐弱、弹层无障碍焦点与进度语义节流。
- v0.4.8 已发布：外挂字幕选择与加载（srt/vtt/ssa/ass/ttml）、媒体库播放进度与收藏 JSON 备份恢复。
- v0.4.9 已发布：首选音轨/字幕语言偏好、搜索历史（最近 10 条/单条删除/清空）与搜索结果收藏切换。
- v0.4.10 已发布：外挂字幕关联按媒体持久化并自动恢复；续播回退 0/3/5/10 秒设置；设置备份 v2 纳入语言偏好与续播回退并兼容 v1。
- v0.4.11 已发布：目录多选与批量收藏、A-B 循环片段（队列弹层内设置 A/B 点）。
- v0.4.12 已发布：无痕播放、仅离线模式、首页超长文件拆分。
- v0.4.13 已发布：字幕大小与背景样式设置并实时应用到播放器。
- v0.4.14 已发布：Media3 MediaSessionService 系统通知/锁屏控制、播放历史统计与筛选/收藏。
- v0.4.15 已发布：继续观看桌面小组件、音频均衡器预设（平坦/摇滚/流行/古典/低音增强）。
- v0.4.16 已发布：离开视频自动画中画设置、桌面小组件在前后台切换时刷新、PlayerSheets 拆分为 7 个文件。
- v0.5.73 已发布：完善现有 .github/workflows/android-ci.yml（新增 compileDebugAndroidTestKotlin 步骤）、新增 .github/pull_request_template.md（设计评审检查清单，核销 VIS-F16）并补充 CONTRIBUTING.md 设计系统与视觉回归约定；releases/latest 重定向指向 v0.5.73。
- v0.8.8 已发布：优化更新下载：连接超时提升至 30 秒、读取 60 秒，最多 4 次自动重试并支持 HTTP Range 断点续传、完整性校验与超时友好提示；应用根层新增全局更新提示条，发现新版本、自动开始下载、等待 Wi-Fi、下载失败重试与播放页就绪安装均可在任意页面看到；releases/latest 重定向指向 v0.8.8。
- v0.8.7 已发布：将「黑框白芯」图标中央的播放三角内部填充为纯黑，外围保持全黑、文件夹内部保持白色，更新相关品牌文档与功能台账；releases/latest 重定向指向 v0.8.7。
- v0.8.6 已发布：修正「黑框白芯」图标外围填充：改为在完整画布透明边距上执行洪水填充，确保最外圈线框以外的区域全部涂黑、线框内部保持白色，解决此前因裁切边界导致白色泄漏到外框外的问题；releases/latest 重定向指向 v0.8.6。
- v0.8.5 已发布：允许用户在设置 → 外观 → 应用图标自由切换三款图标：浅色原版、深色反色（黑底白线）、黑框白芯（外围涂黑、中间保持白色）；通过三个 LAUNCHER activity-alias 与 AppIconManager 免重启切换，持久化 app_icon_style 并在启动/切换/恢复默认时同步；新增图标选择预览卡片、3 个单元测试与别名切换仪器测试；releases/latest 重定向指向 v0.8.5。
- v0.8.4 已发布：临时将应用图标替换为手绘文件夹+播放三角图形，裁切透明边界后居中放入自适应图标安全区（432×432 前景与单色 PNG，背景 #FAFAFA），同步用于启动图标、Android 13+ 主题图标与关于页品牌标记；releases/latest 重定向指向 v0.8.4。
- v0.8.3 已发布：修复息屏/后台无法自动播放下一条：新增 PlayerAutoAdvanceController 读取 ViewModel 与设置实时状态，播完直接同步调用 PlaybackEngine.prepareAndPlay 准备下一媒体，不再依赖界面收集与 LaunchedEffect 重组；支持连续多集链式自动推进与单曲循环重播；新增后台已准备标记，解锁/回前台时跳过重复准备并同步实时位置；后台已播完最后一项时保留结束态；准备下一条前清空旧外挂字幕配置；新增 5 个后台自动连播决策单元测试；releases/latest 重定向指向 v0.8.3。
- v0.8.2 已发布：进度条缩略图激进预加载（进入视频页后台按时间轴生成 20 帧、磁盘 JPEG 缓存与 32 帧内存 LRU，拖动先展示最近缓存帧再 12ms 防抖精确抽取）；统一设计规范（AppLayout/AppList/AppCard/AppSettingsLayout/AppPlayerLayout token，设置一级菜单 56dp 行高/16dp 横边距/12dp 间距/8dp 顶部基线，媒体行 112×63dp，门禁禁止散落尺寸与边距减法）；动效打磨（路由分层横向推入与播放器缩放淡入、设置二级页 AnimatedContent 与标题淡入淡出、ThemeCard 边框与说明展开动画、横竖屏切换图标旋转与 HUD）；首页已导入文件夹按父路径分组、组头一键合并到父级、文件夹菜单按子文件夹展开；数据库 v5 新增 media_resume_states 移除快照账本，移除后重新导入按路径继承进度/历史/收藏/隐藏/标签；自动更新冷启动即检查、Wi-Fi 检查后内联下载、网络恢复续下、下载完成或回前台自动请求安装、忽略版本不自动下载、后台检查失败重试；releases/latest 重定向指向 v0.8.2。
- v0.8.1 已发布：修复双击触发单击导致控件误显隐：开启双击时单击延迟到 doubleTapTimeout 触发，双击使用第一击坐标且不再触发单击；双击左右快退/快进与中间播放暂停只显示瞬时 HUD 反馈（播放/暂停新增文案），不切换控件；顶部安全区统一为 appTopSafeInsets（忽略系统栏显隐并包含横屏系统栏与屏幕开孔），覆盖 AppTopBar、播放器顶栏/常驻标题/长按提示/无痕标识/音频布局、播放终态与错误页，以及全部 8 个 ModalBottomSheet（含可滚动修复）；交互自洽修复：从目录/全局设置返回播放器按会话最近位置恢复、系统返回在控制层可见时先收起控制层、切集关闭全部弹层并保留锁定态、用户切集才解锁、跟随系统主题时点击主题卡直接选中、设置页各页面独立滚动、首页宽屏去重入口、目录多选态返回/隐藏收藏标签/禁用子目录跳转、锁定态隐藏系统栏、音频缓冲指示修复；releases/latest 重定向指向 v0.8.1。
- v0.8.0 已发布：播放横竖屏放大改为可逆切换（横屏显示退出横屏）；缩略图预览放大至 176×99dp 并复用 MediaMetadataRetriever + 时间桶缓存；播放页只保留音量/倍速/锁定/小窗核心图标，亮度/定时/字幕/画面比例/队列/标签/录屏/截图/媒体信息等收进顶部「设置」弹层并可一键打开全局设置；视频中心控制组透明且拖动进度/打开弹层/手势/长按/HUD 时自动隐藏；标题显示文件名与完整相对路径；按钮统一长按名称+说明；设置项说明折叠为 i 图标；播放队列只保留播放顺序与队列列表；A-B 循环迁到高级设置默认关闭；播放中可直接编辑当前媒体标签；首页 Hero 与文件夹卡片收紧；根 Box 铺主题背景与 PlayerView keepContentOnPlayerReset 防黑屏；releases/latest 重定向指向 v0.8.0。
- v0.7.2 已发布：设置页改为分类入口概览 + 二级页面（外观/播放/手势/字幕/屏幕与后台/媒体库/高级设置/软件更新/关于与数据），高级设置收拢首选语言、续播回退、长按倍速、无痕与离线；移除无效顶部快捷索引；更新模块新增 ConnectivityManager 默认网络回调实时唤醒等待下载、下载默认交由 WorkManager 后台/进程重启续传、手动移动网络下载用 CONNECTED 约束、失败后「重试下载」按钮；releases/latest 重定向指向 v0.7.2。
- v0.7.1 已发布：新增 MediaWatchStatusPolicy 与 WatchStatusBadge（未看/观看中%/已看完，片尾 3 秒判定），目录网格/列表、搜索结果、收藏行显示观看状态与自定义标签 MediaTagChips；目录卡片标签区可直接打开单条标签弹层（openTagDialogForMedia），标签弹层新增「精选/重要/稍后看/待处理」预设标签芯片（不存在时一键创建并关联），并保留自定义输入新建；releases/latest 重定向指向 v0.7.1。
- v0.7.0 已发布：设置页信息架构重构（分组快速跳转索引、播放/手势拆分、紧凑卡片与字号、倍速作用域迁入倍速弹层）并修正跟随系统主题选中/点选归一化逻辑；更新等待 Wi-Fi 时提供「使用移动网络下载」；首页继续观看卡新增进入所在目录按钮；目录多选新增批量标记已看完/未观看；左右双击区域调整为 25%/50%/25%；播放器顶栏按系统栏安全区适配、竖屏标题独立成行完整显示、中央控制组下移至底部、遮罩更通透；新增竖屏视频横屏放大按钮与「常驻显示标题与进度条」设置；进度条拖动显示帧缩略图；图标体系全量迁移至 Lucide（AppIcons，移除 material-icons-extended）并刷新 42 张巡检基线；releases/latest 重定向指向 v0.7.0。
- v0.6.5 已发布：生成 docs/design-assets/store/ 素材（icon-512、暖纸/深墨 Feature Graphic 1024×500、手机截图模板）；新增 docs/decision-log.md 记录剩余设计候选的取舍决策；核销 VIS-A24/B28/B29 并归档其余 P2/P3 评估结论；releases/latest 重定向指向 v0.6.5。
- v0.6.4 已发布：AboutScreen 在 LocalUpdateManager 存在时展示 UpdateSettingsCard（当前版本/检查更新/下载进度），关于页现包含品牌标记、版本、软件更新、隐私说明、开源许可与 GitHub 链接；核销 VIS-D27；releases/latest 重定向指向 v0.6.4。
- v0.6.3 已发布：新增 scripts/design-token-audit.py 只读解析 Color.kt 输出九套主题对比度矩阵与 OKLCH 色阶报告 docs/design-assets/contrast-matrix.md，低于 4.5:1 返回非零；核销 VIS-F22/F23；releases/latest 重定向指向 v0.6.3。
- v0.6.2 已发布：OneFrameTheme 新增 animatedColors 对九套主题 15 个语义颜色做 180ms 过渡动画，主题切换不再整屏瞬变；design-system 补充卡片密度两档内边距说明，核销 VIS-A12/D11；releases/latest 重定向指向 v0.6.2。
- v0.6.1 已发布：design-system.md 新增 §9.6 评估记录（Material You 动态取色不启用理由、840dp 可读行宽、APCA 补充定位、品牌展示背景取舍），核销 VIS-A23/C23/G13/B27；releases/latest 重定向指向 v0.6.1。
- v0.6.0 已发布：新增第九套主题 AmoledBlackPalette（纯黑 OLED：纯黑背景/深层级表面/高对比浅色强调），AppThemeId、Settings 选择器、中英资源、Splash 样式、overscroll 强调色全链路接入；SettingsCodecTest 更新为 9 套主题，九套主题四屏与字号巡检基线全部刷新并通过 RMSE 对比；核销 VIS-A19；releases/latest 重定向指向 v0.6.0。
- v0.5.99 已发布：colors.xml 新增八套 theme_accent_* 与 values/v27/v31 themes.xml 为每套主题配置 android:colorEdgeEffect，使 overscroll 边缘效果使用主题强调色；核销 VIS-D33；releases/latest 重定向指向 v0.5.99。
- v0.5.98 已发布：新增 docs/design-system-modules.md（1+7 专项索引）与 docs/design-assets/asset-naming.md（占位/空态、缩略图格式缓存、商店素材命名规范），核销 VIS-F20/F26/F27/F28；releases/latest 重定向指向 v0.5.98。
- v0.5.97 已发布：ScreenLayoutPolicy 新增 recentCardWidthDp（默认 168dp / ≥1.1× 188dp / ≥1.25× 208dp），首页最近播放与收藏横向卡片宽度随字体倍率自适应并补单测，核销 VIS-D19；releases/latest 重定向指向 v0.5.97。
- v0.5.96 已发布：新增 docs/copywriting-guide.md（中文全角标点、中英混排、省略号统一、行首禁则与 ICU 换行、对比度分级说明）并在 design-system §3 链接；核销 VIS-C18/C10/C15；releases/latest 重定向指向 v0.5.96。
- v0.5.95 已发布：AppFocusDefaults 按压覆盖层增强为 16% accent + 12% onAccent，提升浅色 zinc 与深色主题下按压反馈可见性；design-system §7 补充按压覆盖层规则，核销 VIS-E6；releases/latest 重定向指向 v0.5.95。
- v0.5.94 已发布：design-system.md 新增 §9.5 空态素材体系（Rounded 图标 + 56dp 容器）、中文小字号字重规则与 320dp 多窗口降级说明，核销 VIS-D16/C21/D34；releases/latest 重定向指向 v0.5.94。
- v0.5.93 已发布：新增 SkeletonPlaceholder/HomeSkeletonPlaceholder 静态骨架屏（Hero + 双卡片占位，无无限 shimmer，自然遵循减弱动态效果），首页 Loading 态改用骨架屏；核销 VIS-D14/D15；releases/latest 重定向指向 v0.5.93。
- v0.5.92 已发布：design-system.md 新增 §1.4 Token 三层架构（Primitive/Semantic/Component）与阴影例外单一光源规则，核销 VIS-F3/F9；releases/latest 重定向指向 v0.5.92。
- v0.5.91 已发布：新增 ui/components/AppHaptics（light=TextHandleMove、confirm/warning=LongPress，统一 enabled 过滤），PlayerHaptics.performPlayerHaptic 委托 AppHaptics.perform；新增 AppHapticsTest 2 用例，核销 VIS-F7；releases/latest 重定向指向 v0.5.91。
- v0.5.90 已发布：新增 ui/theme/ComponentTokens.kt（ButtonHeight 48dp / ChipMinHeight 44dp / IconButtonSize 48dp / CardBorderWidth 1dp / BadgeRadius 6dp）并接入 AppButtons 与 ChoiceChip；design-system 补充组件级 Token 与缩略图比例评估说明，核销 VIS-F4/D23；releases/latest 重定向指向 v0.5.90。
- v0.5.89 已发布：AndroidManifest 启用 enableOnBackInvokedCallback 支持系统预测性返回，design-system YAML omitted 清单清零；DesignSystemGateTest 新增禁止 blur/RenderEffect/glass 效果门禁；核销 VIS-F21/F11/F15/A20/A21/B21；releases/latest 重定向指向 v0.5.89。
- v0.5.88 已发布：PaletteContrastTest 新增表面层级 ΔL 断言（background→surface→surfaceElevated→surfaceHigh 相邻 CIELAB 亮度差 ≥1.5），核销 VIS-A17；releases/latest 重定向指向 v0.5.88。
- v0.5.87 已发布：brand-guidelines.md 补充图标层级纪律（统一 Rounded，Star/StarBorder 仅作收藏状态切换）与最小安全尺寸 24dp 规则（不单独绘制 16dp 简化稿），核销 VIS-B23/B17；releases/latest 重定向指向 v0.5.87。
- v0.5.86 已发布：PaletteContrastTest 新增复选框未选描边/选中色/勾选标记 ≥3:1 断言，确认 ImportComponents 已使用 accent/onAccent/textSecondary 主题色，核销 VIS-E10；releases/latest 重定向指向 v0.5.86。
- v0.5.85 已发布：新增 AppDropdownMenu（surfaceElevated 容器、medium 圆角、3dp 阴影、0 色调抬升），首页/收藏/目录/搜索/历史共 12 处 DropdownMenu 统一替换；核销 VIS-E15；releases/latest 重定向指向 v0.5.85。
- v0.5.84 已发布：新增 AppSnackbarHost（surfaceElevated 容器、textPrimary 文本、accent 操作色、small 圆角），设置/首页/隐藏/收藏/目录/标签/搜索/历史八处 SnackbarHost 统一替换；核销 VIS-E13；releases/latest 重定向指向 v0.5.84。
- v0.5.83 已发布：新增 HomeNavigationRail（NavigationRailItem 提供搜索/播放历史/收藏/设置/导入入口，主题色与中英资源），HomeScreen 在 expanded 宽度（≥840dp）于网格左侧显示；核销 VIS-D5；releases/latest 重定向指向 v0.5.83。
- v0.5.82 已发布：Type.kt 将 displaySmall/headlineMedium/headlineSmall/titleLarge 字距统一归零避免中文紧排；design-system.md 补充中英文混排规则并更新字体表，核销 VIS-C7/C4；刷新 38 张主题/字号巡检基线且 RMSE 对比通过；releases/latest 重定向指向 v0.5.82。
- v0.5.81 已发布：新增 docs/regression-matrix.md（尺寸/方向、字号、主题、语言/RTL 与验证命令矩阵，核销 VIS-G12）；design-system.md 新增 §9.4 平面层次与替代手法库，核销 VIS-F8/F33；releases/latest 重定向指向 v0.5.81。
- v0.5.80 已发布：新增 domain.FileNameEllipsisPolicy（按码点中间省略、保留扩展名与 SxxExx/第N集/EP 集数标记、emoji 代理对安全），媒体信息区文件名与相对路径改用中间省略；新增 4 个单测，核销 VIS-C16；releases/latest 重定向指向 v0.5.80。
- v0.5.79 已发布：八套主题 title/description 在中英资源与 AppThemeId.description 补充情绪/场景定位（日间/夜间/影院/护眼/柔光/氛围），AppThemePairingTest 新增描述非空唯一与场景断言；刷新设置页四张字号巡检基线与八张主题设置基线，theme-audit.sh --compare 38 张图 RMSE=0；核销 VIS-A15；releases/latest 重定向指向 v0.5.79。
- v0.5.78 已发布：OneFrameTheme 读取系统 high_text_contrast_enabled 并通过 AppColors.withHighContrast 增强文字与边框对比度，PaletteContrastTest 新增高对比度增强断言；design-system.md 新增 §9.3 系统辅助功能适配（高对比度/减弱动态/大字号），核销 VIS-G4/G5；releases/latest 重定向指向 v0.5.78。
- v0.5.77 已发布：PaletteContrastTest 新增 protan/deutan/tritan 色觉缺陷模拟测试（八套主题 accent/warning/error 模拟后两两距离 ≥0.04）；新增 docs/design-assets/color-vision-audit.md 审计记录，核销 VIS-G3；releases/latest 重定向指向 v0.5.77。
- v0.5.76 已发布：ScreenLayoutPolicy 新增 contentMaxWidthDp（expanded 限宽 840dp）与单测；SettingsScreen 与 AboutScreen 在 expanded 宽度使用 BoxWithConstraints + widthIn(max=840dp) 居中内容；核销 VIS-D7；releases/latest 重定向指向 v0.5.76。
- v0.5.75 已发布：新增 docs/design-assets/brand-guidelines.md（中英字标字重/字距/最小尺寸与安全间距、墨白/朱砂/松烟/鎏金/莓果玫瑰品牌色与主题映射、图标禁止项/安全区/应用内品牌标记规范），核销 VIS-B15/B30/B32；releases/latest 重定向指向 v0.5.75。
- v0.5.74 已发布：清理重复的 ci.yml 工作流，保留并增强既有 .github/workflows/android-ci.yml；恢复完整 CONTRIBUTING.md 并追加设计系统/视觉回归说明；releases/latest 重定向指向 v0.5.74。
- v0.5.72 已发布：ThemeAuditScreenshotTest 补充首页与音频播放器 2.0× 字号巡检截图，字号基线增到 6 张（设置页 1.3/1.5/2.0 × 目录/首页/播放器 2.0）；theme-audit.sh --compare 38 张图 RMSE=0 通过，核销 VIS-C12/G7/F17；releases/latest 重定向指向 v0.5.72。
- v0.5.71 已发布：ThemeAuditScreenshotTest 新增字号巡检截图：设置页 1.3×/1.5×/2.0× 与目录网格 2.0×（Zinc 浅色），归档至 docs/design-assets/theme-screens/font/；theme-audit.sh --compare 支持 font_* 映射并 36 张图 RMSE=0 通过；releases/latest 重定向指向 v0.5.71。
- v0.5.70 已发布：scripts/theme-audit.sh 新增 --compare 模式，使用 ImageMagick RMSE 将四屏×八主题 32 张巡检截图与 docs/design-assets 基线比较（默认阈值 0.03，可用 THEME_AUDIT_RMSE_THRESHOLD 覆盖，超阈值返回非零）；实测 32 张基线 RMSE=0 通过；releases/latest 重定向指向 v0.5.70。
- v0.5.69 已发布：ThemeAuditScreenshotTest 新增音频播放器布局巡检截图（AudioPlayerLayout + TopBarOverlay + PlayerCenterControls/PlayerBottomControls），四屏×八主题共 32 张基线截图归档到 docs/design-assets/theme-screens/，核销 VIS-F29；releases/latest 重定向指向 v0.5.69。
- v0.5.68 已发布：ThemeAuditScreenshotTest 新增首页巡检截图（HomeRoute + 内存 Room 示例文件夹），共生成 24 张八套主题设置/目录/首页截图；首页基线归档到 docs/design-assets/theme-screens/home/；releases/latest 重定向指向 v0.5.68。
- v0.5.67 已发布：ThemeAuditScreenshotTest 新增目录网格页截图（FolderGridContent + 示例文件夹媒体卡），共生成 16 张八套主题设置页/目录页截图；目录页基线归档到 docs/design-assets/theme-screens/folder/；releases/latest 重定向指向 v0.5.67。
- v0.5.66 已发布：新增 ThemeAuditScreenshotTest 遍历八套主题渲染设置页并输出 JPEG，新增 scripts/theme-audit.sh 自动安装测试 APK、运行截图测试并拉取到 build/theme-audit/；八套主题设置页基线截图归档到 docs/design-assets/theme-screens/settings/；releases/latest 重定向指向 v0.5.66。
- v0.5.65 已发布：SettingsScreenTest 新增 320dp×320dp 紧凑横屏 + 2.0× 字号压力测试；design-system.md 更新图标现状与 §9.1 验收清单（动态字号、主题巡检、非文本/图标对比等）并核销 VIS-C13/F34；仪器测试 47/47 通过；releases/latest 重定向指向 v0.5.65。
- v0.5.64 已发布：ScreenLayoutPolicy 新增 ScreenWidthClass（compact <600 / medium 600–840 / expanded ≥840dp）、widthClass 与 themeGridColumns；设置页 ThemeGrid 用 BoxWithConstraints 在 expanded 宽度渲染 4 列、其余 2 列；补充断点与主题网格列数单测，核销 VIS-D6/D8；releases/latest 重定向指向 v0.5.64。
- v0.5.63 已发布：AccessibilityGateTest 新增 Material 图标导入白名单门禁（仅 Icons / rounded.* / automirrored.rounded.*），核销 VIS-F14；design-system.md 升级 meta stage=verified / version=2.1 并新增变更记录一节，核销 VIS-F24；releases/latest 重定向指向 v0.5.63。
- v0.5.62 已发布：隐藏管理页顶栏在有隐藏项时显示「全部恢复」动作，调用 MediaRepository.setHiddenBatch 批量取消隐藏并 Snackbar 提示恢复数量或失败；补充中英字符串；releases/latest 重定向指向 v0.5.62。
- v0.5.61 已发布：新增 AccessibilityGateTest 无障碍源码门禁（扫描全部 Icon 调用必须声明 contentDescription，IconButton/AppFocusIconButton 必须含可见文本、非空描述或 semantics 名称），核销 VIS-G6；releases/latest 重定向指向 v0.5.61。
- v0.5.60 已发布：AppPlayerFlowTest 新增 2.0× 大字号端到端回归测试（首页/目录/播放器关键标题与返回按钮可见），大字号冒烟覆盖设置、隐藏管理、首页、目录与播放器；仪器测试 46/46 通过；releases/latest 重定向指向 v0.5.60。
- v0.5.59 已发布：设计资产归档到 docs/design-assets/（7 套图标 SVG 母版、UI 提案与图标展示页、导出脚本与资产清单 README），核销 VIS-F18/VIS-B31；releases/latest 重定向指向 v0.5.59。
- v0.5.58 已发布：接入 androidx.core:core-splashscreen 1.0.1，MainActivity 在 super.onCreate 前 applyStartupTheme + installSplashScreen，新增八套 Theme.OneFrame.Splash.* 启动样式（windowSplashScreenBackground / windowSplashScreenAnimatedIcon / postSplashScreenTheme），API 26+ 与八套主题启动画面一致；仪器测试 45/45 通过；releases/latest 重定向指向 v0.5.58。
- v0.5.57 已发布：新增 ui/theme/IconSize.kt 的 AppIconSize 图标尺寸 token（12–44dp 阶梯与 inline/compact/standard/large/extraLarge 别名），替换界面 32 个文件约 101 处 Modifier.size 数字字面量；DesignSystemGateTest 新增图标尺寸源码门禁；releases/latest 重定向指向 v0.5.57。
- v0.5.56 已发布：锌夜石墨 borderSubtle 由 #27272A 调整为 #3F3F46 与 outline/surfaceHigh 区分并补深色主题区分断言；新增 HiddenMediaFontScaleTest 验证 1.5×/2.0× 字号下隐藏管理页标题/条目/取消隐藏按钮可见；releases/latest 重定向指向 v0.5.56。
- v0.5.55 已发布：Motion.kt 新增 MotionSpring.Snappy/Smooth 弹簧 token，DesignSystemGateTest 新增禁止 Motion.kt 之外裸 spring() 源码门禁；核销 VIS-F5/F30；releases/latest 重定向指向 v0.5.55。
- v0.5.54 已发布：搜索结果行与收藏行新增 48dp VisibilityOff 隐藏按钮；SearchViewModel.hideResult 成功即时从结果移除并提示标题，FavoritesViewModel.hideFavorite 写 isHidden 后由收藏流自动移除并提示结果；补充中英字符串与 L2 文档；releases/latest 重定向指向 v0.5.54。
- v0.5.53 已发布：历史行菜单新增「隐藏此媒体」（VisibilityOff 图标），HistoryViewModel.hideEntry 写 isHidden 并提示结果，隐藏后自动移出历史流；SettingsScreenTest 新增 1.5×/2.0× 字号下设置外观与主题分组可见回归测试；releases/latest 重定向指向 v0.5.53。
- v0.5.52 已发布：媒体库备份升级 v3（LibraryBackupEntry 增加 isHidden，导出/导入通过 applyBackupEntry 恢复隐藏标记，decode 兼容 v1/v2 默认 false；导出范围含仅隐藏条目；新增隐藏标记 round-trip 与类型错误单测）；releases/latest 重定向指向 v0.5.52。
- v0.5.51 已发布：AppColors 新增 controlBorder（textTertiary 语义别名），AppSecondaryButton、8 处 OutlinedTextField 未聚焦边框与 ChoiceChip 未选态统一使用，交互控件边界对全部表面层 ≥3:1；PaletteContrastTest 新增 controlBorder 对比度断言；releases/latest 重定向指向 v0.5.51。
- v0.5.50 已发布：PaletteContrastTest 新增功能图标色对全部表面层 ≥3:1 对比度测试与八套主题禁止蓝紫色相测试；新增 MigrationInstrumentedTest 手工构造 v1 数据库验证 1→2→3→4 全链迁移保留数据且 isFavorite/isHidden 默认 false；releases/latest 重定向指向 v0.5.50。
- v0.5.49 已发布：媒体条目新增 isHidden（Room DB v4 + MIGRATION_3_4），仓库常规观察流/搜索/兄弟查询排除隐藏条目并提供 observeHiddenItems 与 setHidden/setHiddenBatch；目录多选操作栏新增隐藏所选按钮与 ViewModel.hideSelectedMedia；设置页新增隐藏的媒体入口与 ui/hidden/HiddenMediaScreen 管理页（列表 + 取消隐藏 + 空态）；新增 HiddenMediaInstrumentedTest 2 个内存 Room 仪器测试；releases/latest 重定向指向 v0.5.49。
- v0.5.48 已发布：AppColors 新增 overlayAccent/overlayWarning 收敛播放器顶栏、定时激活与进度条暗底强调色，并新增八套主题对黑底 ≥4.5:1 对比度测试；新增 values-v31/themes.xml 为八套启动样式设置 windowSplashScreenBackground，Android 12+ 系统启动画面底色与上次主题一致；releases/latest 重定向指向 v0.5.48。
- v0.5.47 已发布：新增 `ui/theme/ControlColors.kt` 的 appSwitchColors() 统一设置页与均衡器 Switch 配色（关闭边框 textTertiary、开启轨道 accent，关闭/开启边界 ≥3:1）并补单测；`values-v27/themes.xml` 为八套启动样式补齐 windowLightNavigationBar 明暗同步；导入页内联错误迁移到 AppStatusMessage；releases/latest 重定向指向 v0.5.47。
- v0.5.46 已发布：关于页品牌卡新增 72dp accentContainer 圆底 + 44dp 主题着色 ic_launcher_monochrome 品牌标记；新增 mipmap-anydpi-v33 自适应图标声明 monochrome 单色层支持 Android 13+ 主题图标；核销 P0 图标条目 VIS-B5–B9 与品牌标记 VIS-B12；releases/latest 重定向指向 v0.5.46。
- v0.5.45 已发布：设置页主题网格按浅色/深色两段分组（ThemeGrid 分组标题 heading 语义与中英资源）；新增 AppStatusMessage 内联状态组件，表单错误统一带 ErrorOutline 图标与 polite liveRegion，警告使用 WarningAmber 图标（导入部分授权提示已切换），颜色+形状双重编码；releases/latest 重定向指向 v0.5.45。
- v0.5.44 已发布：冷启动窗口底色跟随上次主题（StartupThemePolicy 纯规则 3 测试，MainActivity 在 super.onCreate 前读取 app_settings 并 setTheme 八套启动样式含对应状态栏图标明暗；主题存储键迁入 SettingsCodec.KEY_THEME/KEY_FOLLOW_SYSTEM_THEME）；releases/latest 重定向指向 v0.5.44。
- v0.5.43 已发布：新增 `ui/theme/Motion.kt` 动效 Token（MotionDuration 六档时长 + MotionEasing.Emphasized），全部页面转场/浮层/缩略图/选中变色统一引用；`DesignSystemGateTest` 源码门禁禁止 `ui/theme` 外硬编码颜色字面量与数字 tween/CubicBezierEasing；`PaletteContrastTest` 新增 accent/warning/error 对全部表面层 ≥3:1 非文本对比度断言；`MediaOverlayTokens.PlayIconInk` 收敛播放主键固定色；releases/latest 重定向指向 v0.5.43。
- v0.5.42 已发布：录屏 API29+ MediaStore 分段保存后自动加入媒体库「录屏」文件夹（RecordingLibraryImportPolicy 纯规则 13 测试、RecordingLibraryImporter 进程级静默导入、sourcePath Movies/OneFrame、重复 URI 自动去重；ScreenRecordingNotifications 拆分保持 Service ≤600 行）；releases/latest 重定向指向 v0.5.42。
- v0.5.41 已发布：接入 Media3 HLS（media3-exoplayer-hls）与 DASH（media3-exoplayer-dash）扩展，网络媒体直链与外部流支持 .m3u8/.mpd 自适应流播放；清理 QueueSheet Undo 图标弃用警告；releases/latest 重定向指向 v0.5.41。
- v0.5.40 已发布：PlaybackEngine 添加 Player.Listener，在播放状态变化/媒体切换/准备就绪与结束时刷新继续观看桌面小组件，使挂件播放/暂停按钮图标实时同步；releases/latest 重定向指向 v0.5.40。
- v0.5.39 已发布：播放队列移除支持「撤销移除」恢复原位置（PlaybackQueuePolicy.restoreQueueItem 纯规则 7 测试、PlayerViewModel undo 状态与 originalSiblings/siblings 同步、QueueSheet 48dp 按钮与 2 个新仪器测试）；继续观看桌面小组件新增播放/暂停按钮（WidgetPlaybackPolicy 7 测试、显式广播控制 PlaybackEngine/恢复最近未看完、RemoteViews 图标与中英资源）；releases/latest 重定向指向 v0.5.39。
- v0.5.38 已发布：播放队列支持会话内移除非当前条目（PlaybackQueuePolicy.removeQueueItem/canRemoveQueueItem 纯规则、PlayerViewModel 同步 siblings/originalSiblings 与下标、QueueItemRow 48dp 移除按钮、当前项/单条目禁用、资源化文案与 stateDescription）；releases/latest 重定向指向 v0.5.38。
- v0.5.37 已发布：批量移除媒体时同步清理 LyricsAssociationStore 歌词关联（MediaRepository 注入可选歌词关联存储，AppContainer 装配，LyricsAssociationStore 新增 removeAll），避免遗留孤儿关联；releases/latest 重定向指向 v0.5.37。
- v0.5.36 已发布：音频新增外挂 LRC 歌词（LyricsPolicy 解析/offset/当前行 16 测试、LyricsAssociationStore、PlayerLyrics 控制器与 TrackSelectionSheet 歌词节、AudioPlayerLayout 当前/下一行同步显示）；补齐播放器自定义控件/滑杆/开关焦点环（AppFocusRing/AppFocusIconButton）；releases/latest 重定向指向 v0.5.36。
- v0.5.35 已发布：新增快速设置磁贴 PlaybackTileService（TileStatePolicy 纯规则 8 测试、面板打开期间短暂监听播放状态、暂停/继续/无媒体打开一格、API 34 PendingIntent 与低版本 Intent 兼容、磁贴图标与中英文案 5 key）；releases/latest 重定向指向 v0.5.35。
- v0.5.34 已发布：视频播放器新增逐帧微调（FrameStepPolicy 帧率清洗/帧时长/步进夹取纯规则 10 测试；resolveVideoFrameRate 读取视频轨帧率；stepFrame 播放先暂停并 seek+HUD；队列弹层上一帧/下一帧 48dp 按钮复用长按连发；2 个新仪器测试）；releases/latest 重定向指向 v0.5.34。
- v0.5.33 已发布：新增动态 App Shortcuts（DynamicShortcutPolicy 过滤未看完/去重倒序最多 3 条与标题截断、DynamicShortcutUpdater 使用 ShortcutManagerCompat 写入 oneframe://player/{id}、Mutex+签名缓存节流、MainActivity onResume 异步刷新、空历史清理动态保留静态）；releases/latest 重定向指向 v0.5.33。
- v0.5.32 已发布：录屏支持麦克风音频（按需请求 RECORD_AUDIO、可选 MICROPHONE 前台服务类型、AAC 128kbps/44.1kHz、音频配置失败自动降级无声、旋转分段保持音频与通知文案切换）；releases/latest 重定向指向 v0.5.32。
- v0.5.31 已发布：新增 oneframe:// Deep Link（player/folder 路由、DeepLinkPolicy 校验/编码与 12 测试、MainActivity/AppNavHost 冷启动与 singleTop 处理）；Android 13+ 通知权限改为应用内说明引导后请求、持久化不再反复打扰（纯规则 6 测试）；releases/latest 重定向指向 v0.5.31。
- v0.5.30 已发布：多文件系统分享改为全部按顺序进入外部队列（外部条目唯一负 id、isExternalMediaId 统一识别、队列弹层切换/循环/随机可用、目录入口对全部外部条目隐藏，上限 200）；releases/latest 重定向指向 v0.5.30。
- v0.5.29 已发布：注册 ACTION_VIEW/SEND/SEND_MULTIPLE 接收音视频（Manifest filters、MainActivity 解析 Uri/ClipData、AppNavHost IO 查询 displayName/MIME、ExternalFilePolicy 纯规则 12 测试、ExternalMediaHandoff 播放、多文件仅首个 Toast、同路由重建处理）；releases/latest 重定向指向 v0.5.29。
- v0.5.28 已发布：抽取公共 M3uPlaylistExportController（CreateDocument/快照/ISO 写入/导出中状态/结果回调），目录、收藏、历史三处导出复用并删除重复代码，行为与资源文案不变；新增 4 个公共控制器测试；releases/latest 重定向指向 v0.5.28。
- v0.5.27 已发布：播放历史顶栏新增导出 M3U 播放列表（按日期分组展示顺序导出当前筛选/标签结果，独立 Channel Snackbar、导出中禁用、6 条中英资源 key 与 7 个纯函数测试）；releases/latest 重定向指向 v0.5.27。
- v0.5.26 已发布：录屏屏幕旋转自动分段（DisplayListener + API34 onCapturedContentResize 合并检测，保留 MediaProjection 以 VirtualDisplay.resize/setSurface 重绑 MediaRecorder，新片段序号命名，失败安全清理已保存片段，HUD 提示 N 段录屏）；releases/latest 重定向指向 v0.5.26。
- v0.5.25 已发布：收藏聚合页 PlayQueueMenu 新增导出 M3U 播放列表（当前筛选/标签/排序结果、CreateDocument 保存、导出中禁用、Channel 串行 Snackbar、6 条中英资源 key 与 5 个纯函数测试）；releases/latest 重定向指向 v0.5.25。
- v0.5.24 已发布：新增屏幕录制（MediaProjection 前台服务、MediaRecorder MP4 写入 MediaStore Movies/OneFrame 与旧版目录、通知停止 Action、播放器弹层录制/停止按钮与 HUD 结果提示、ScreenRecordingPolicy 纯规则测试）；新增 TV/键盘统一焦点环 AppFocusIndication 并接入主题与主要按钮；releases/latest 重定向指向 v0.5.24。
- v0.5.23 已发布：新增「继续观看」静态应用快捷方式（ContinueWatchingPolicy.latestResumable 纯规则+10 测试，AppNavHost 消费快捷方式按最近未看完条目导航播放器，无记录回首页 Toast）；releases/latest 重定向指向 v0.5.23。
- v0.5.22 已发布：设置页字幕分组新增字幕垂直位置（较低/标准/较高对应 bottomPaddingFraction 0.02/0.08/0.18，默认与 Media3 一致不改旧外观）；持久化与设置备份兼容；播放页实时调用 SubtitleView.setBottomPaddingFraction；releases/latest 重定向指向 v0.5.22。
- v0.5.21 已发布：网络媒体直链入口新增最近记录（10 条）与收藏书签（合计 20 条）持久化（纯规则/编解码与 SharedPreferences）；设置/媒体库备份解析失败新增 BackupDecodeError 结构化错误并映射中英资源；releases/latest 重定向指向 v0.5.21。
- v0.5.20 已发布：新增网络媒体 HTTPS 直链播放入口（NetworkMediaPolicy 校验/标题/类型识别、ExternalMediaHandoff 一次性交接、PlayerViewModel 临时单条目播放且不写进度、首页 Link 入口与输入弹窗、播放器隐藏目录入口）；releases/latest 重定向指向 v0.5.20。
- v0.5.19 已发布：播放历史新增标签下拉筛选（HistoryFiltering 纯规则叠加 HistoryFilter、标签删除自动回落、无结果空态清除同时清类型与标签筛选、新增 10 条中英资源）；releases/latest 重定向指向 v0.5.19。
- v0.5.18 已发布：Android TV 基础适配（leanback 可选特性、LEANBACK_LAUNCHER 入口、320x180 矢量 banner；播放器 D-pad 唤出控制层/锁定解锁、进度条方向键 ±10 秒与步长键焦点确认）；releases/latest 重定向指向 v0.5.18。
- v0.5.17 已发布：更新错误改为 UpdateErrorKind 结构化（26 类 + errorDetailKind/detail），UpdateManager/Downloader 统一写入，UI 直接按类型映射资源；新增 PlayerSeekBarRtlTest 3 例与 BreadcrumbBarRtlTest 2 例，仪器测试增至 34 个全部通过；releases/latest 重定向指向 v0.5.17。
- v0.5.16 已发布：继续观看桌面小组件文案与更新错误提示按当前语言资源化（strings_widget 7 key、strings_update 新增 26 错误 key）；RTL 审计修复 ChevronRight 镜像、PlayerSeekBar RTL 反向拖动/绘制与滑块定位；releases/latest 重定向指向 v0.5.16。
- v0.5.15 已发布：首页/历史/收藏/搜索/导入 ViewModel 结果与错误消息资源化（HomeMessage/History Localized 消息/FavoritesMessage/SearchError/ImportError 与导入结果 Snackbar 资源模板，共 16+18 新 key，旧纯函数常量保留兼容）；releases/latest 重定向指向 v0.5.15。
- v0.5.14 已发布：音轨/字幕轨道标签与外挂字幕标签按当前语言资源本地化（30 个 player_* 新 key，持久化兼容旧中文前缀）；标签管理页/目录标题与标签弹窗校验错误及文件夹重命名错误改用错误枚举映射资源（strings_tags 42 key、strings_folder 25 key 新增）；releases/latest 重定向指向 v0.5.14。
- v0.5.13 已发布：播放历史日期标题结构化本地化（HistoryDateLabel/dateLabel 与 history_date_* 中英资源、英文格式 12/15 与 12/31/2025）；播放器分享时间点/媒体文件正文主题与声道标签本地化（PlayerShareText 与 player_* 9 个新 key）；新增 HistoryDateLabelTest；releases/latest 重定向指向 v0.5.13。
- v0.5.12 已发布：新增 StringResourceParityTest 资源一致性门禁（中英 key/占位符/重复/非空/XML 7 用例）；收口播放历史根目录标签、PlayerViewModel 加载失败错误类别与资源映射、公开 FolderListMetaPolicy.nameMeta 消除重复实现；releases/latest 重定向指向 v0.5.12。
- v0.5.11 已发布：播放错误友好文案、目录列表排序元信息、收藏/首页收藏卡片类型与位置标签、搜索结果根目录标签改由 UI 层 stringResource 按类别映射（新增 15 条中英资源 key，domain 纯规则与测试不变）；releases/latest 重定向指向 v0.5.11。
- v0.5.10 已发布：第四批字符串资源化：设置页 190 key、播放器 176 key、更新弹窗 26 key 迁入 values/values-en 资源并覆盖主题/选项标签与无障碍描述；仪器测试适配资源化文案；后台进度写入增加异常防护；releases/latest 重定向指向 v0.5.10。
- v0.5.9 已发布：仪器测试改为读取本地化资源字符串，修复英文系统语言模拟器下断言失败；28/28 仪器测试通过；releases/latest 重定向指向 v0.5.9。
- v0.5.8 已发布：第三批字符串资源化：目录页 123 key、首页 47 key、通用组件 9 key 迁入 values/values-en 资源（stringResource、默认中文保持一致，Folder 排序/消息等纯函数保留兼容默认）；releases/latest 重定向指向 v0.5.8。
- v0.5.7 已发布：第二批字符串资源化：播放历史（34 key）、收藏（41 key）、搜索（51 key）、导入（48 key）Compose 文案迁入 values/values-en 资源并保持默认中文一致；非 Compose/ViewModel 文案留待后续；releases/latest 重定向指向 v0.5.7。
- v0.5.6 已发布：多语言资源化起步（关于页 23 条文案迁入 strings.xml、values-en 全量英文翻译 34 条、locales_config 与 Manifest localeConfig 声明）；M3U 导入部分匹配/重复时新增确认摘要弹窗（取消不播放、确认后经 handoff 播放，全部匹配直接播放）；releases/latest 重定向指向 v0.5.6。
- v0.5.5 已发布：目录 PlayQueueMenu 新增导入 M3U 播放列表（M3uPlaylistPolicy 扩展 parseM3u/matchEntries 纯规则、OpenDocument 1MB 上限读取、按当前文件夹全部媒体 URI 去重保序匹配、未匹配/重复数量提示并写入 PlaybackQueueHandoff 播放）；releases/latest 重定向指向 v0.5.5。
- v0.5.4 已发布：目录页 PlayQueueMenu 新增导出 M3U8 播放列表（M3uPlaylistPolicy 纯规则、CreateDocument 保存、标题/URI 清理与安全文件名、结果 Snackbar）；收藏页新增播放全部/随机播放（按当前筛选排序与标签过滤结果经 PlaybackQueueHandoff 传队列）；releases/latest 重定向指向 v0.5.4。
- v0.5.3 已发布：播放历史按本地播放日期分组展示（HistoryGroupingPolicy 纯规则与 9 个测试、日期标题行今天/昨天/月日/跨年日期、筛选后分组、非法时间归未知组）；releases/latest 重定向指向 v0.5.3。
- v0.5.2 已发布：目录多选单选媒体支持编辑显示标题（MediaTitlePolicy 校验、Room title 更新、编辑弹窗与横向滚动操作栏、各页 Flow 刷新）；PlayerScreenActions 拆分出 A-B 循环/均衡器/睡眠定时三个动作委托类（608→445 行）；清理排序图标弃用警告；releases/latest 重定向指向 v0.5.2。
- v0.5.1 已发布：MediaRepository 按职责拆分为主仓库（331 行）、MediaTagRepository 与 MediaBackupRepository（原逻辑零变化、调用点最小适配）；设置页新增触觉反馈开关（PlayerHaptics 统一闸门覆盖播放暂停/双击/长按倍速/进度条拖动与磁吸，持久化并纳入备份）；releases/latest 重定向指向 v0.5.1。
- v0.5.0 已发布：目录列表视图按当前排序字段展示对应元信息（目录/添加日期/大小/已看百分比，FolderListMetaPolicy 纯规则与测试）；作为 v0.4 系列 30+ 次迭代后的里程碑版本；releases/latest 重定向指向 v0.5.0。
- v0.4.48 已发布：目录页记忆排序字段、排序方向与网格/列表视图模式（FolderPreferences 编解码与回退纯规则、SharedPreferences 存储、ViewModel/Factory 兼容恢复与持久化）；releases/latest 重定向指向 v0.4.48。
- v0.4.47 已发布：PlayerScreen 拆分为编排入口/会话副作用/媒体回调，QueueSheet 拆分为入口/信息区/A-B 区/条目行（均 ≤450 行）；新增 4 个混合音视频队列交接仪器测试，仪器测试总计 28 个；releases/latest 重定向指向 v0.4.47。
- v0.4.46 已发布：播放队列弹层新增随机播放模式（PlaybackQueuePolicy 之外的 PlaybackShufflePolicy 洗牌纯规则、保留当前项位置不重置播放、关闭恢复原顺序并定位当前项、与循环模式叠加）；releases/latest 重定向指向 v0.4.46。
- v0.4.45 已发布：首页导入文件夹支持重命名显示名称（FolderAliasPolicy 校验与显示名回退、Room name 更新、各页 Flow 自动刷新、重命名对话框与菜单项）；修正错误策略测试计数文档；releases/latest 重定向指向 v0.4.45。
- v0.4.44 已发布：播放错误遮罩新增「重试播放」主按钮、可选「播放下一个」与返回媒体库文本次操作，错误按 PlaybackErrorPolicy 归类为文件不可访问/格式解码/IO/未知中文提示并保留截断详情；PlayerViewModel.retryCurrent 重新准备当前媒体不写进度；releases/latest 重定向指向 v0.4.44。
- v0.4.43 已发布：设置页字幕分组新增字幕文字颜色（白/黄/青/绿，SubtitleStylePolicy 与 CaptionStyleCompat 前景色映射、持久化与备份兼容，播放页即时生效）；修正字幕背景说明文案；releases/latest 重定向指向 v0.4.43。
- v0.4.42 已发布：设置页新增「播完自动下一集」开关（默认开启，关闭后 OFF/ALL 停结束页、ONE 单曲重播；持久化与备份兼容）；PlaybackQueuePolicy 新增 resolveEndAction 纯规则；releases/latest 重定向指向 v0.4.42。
- v0.4.41 已发布：队列弹层媒体信息区新增画面/声音技术信息行（监听轨道与视频尺寸、MediaInfoPolicy 轨道选取与格式化，弹层支持整体滚动）；导入页记忆上次浏览路径与已选文件夹（转义编解码、首次扫描安全恢复、持久化时机与上限保护）；releases/latest 重定向指向 v0.4.41。
- v0.4.40 已发布：导入页底部汇总栏新增已选文件夹预计总占用大小（ImportSelectionPreviewPolicy 归一化防重复累加与大小格式化纯规则）；同步播放器弹层绑定文档；releases/latest 重定向指向 v0.4.40。
- v0.4.39 已发布：设置页新增恢复默认设置（确认弹窗、仅清空 app_settings 并即时刷新设置流，不影响媒体库/进度/标签/缓存）；队列弹层媒体信息区新增分享媒体文件与用其他应用打开（ClipData 与读权限授予、Manifest queries、HUD 错误提示）；releases/latest 重定向指向 v0.4.39。
- v0.4.38 已发布：设置页新增播放手势开关（横向滑动调进度/双击快进快退/长按临时倍速，独立开关、持久化与备份兼容，播放页实时生效并安全回滚进行中手势）；releases/latest 重定向指向 v0.4.38。
- v0.4.37 已发布：目录页新增「播放全部 / 随机播放」（按当前可见排序筛选结果经 PlaybackQueueHandoff 作为队列，随机洗牌纯规则）；设置页新增清理失效媒体（MediaAccessChecker 权限预检与 UNKNOWN 过半安全中止、确认弹窗仅移除库记录）；清理 AutoMirrored PlaylistPlay 警告；releases/latest 重定向指向 v0.4.37。
- v0.4.36 已发布：播放历史行新增更多操作菜单（标记为已看完、重置观看进度并移出历史、从历史中移除并保留撤销）；统一 HistoryPolicy 已看完语义（片尾 3 秒阈值、全长与自然播完归零约定）并让历史展示/筛选/统计共用；releases/latest 重定向指向 v0.4.36。
- v0.4.35 已发布：设置页新增播放器屏幕方向偏好（跟随系统/锁定横屏/锁定竖屏，持久化与备份兼容），播放页应用并在离开时恢复进入前方向、PiP 中跳过；releases/latest 重定向指向 v0.4.35。
- v0.4.34 已发布：播放器中心快退/快进按钮支持长按连续跳转（350ms 后每 150ms 重复，松手/取消停止，TalkBack 保持单次语义）；设置页新增媒体库统计概览（总条目/音视频/总占用/文件夹数与占用前三文件夹）；清理 AutoMirrored QueueMusic 弃用警告；releases/latest 重定向指向 v0.4.34。
- v0.4.33 已发布：队列弹层新增「分享播放时间点」（系统分享面板、标题/进度/路径文本、未知时长与长标题纯规则）；导入页对已导入文件夹显示「已导入」/「已包含在已导入中」标记（兼容搜索与递归上下文）；清理 AutoMirrored 排序图标弃用警告；releases/latest 重定向指向 v0.4.33。
- v0.4.32 已发布：播放页新增触控锁定防误触（底部锁定按钮、锁定时禁用手势并隐藏控制层、解锁浮层与返回键解锁、切集/进入 PiP 自动解锁）；设置页新增缩略图缓存占用统计与清除缓存（互斥锁 + 清除代数防回写）；releases/latest 重定向指向 v0.4.32。
- v0.4.31 已发布：首页导入文件夹卡菜单新增「重新扫描更新」（复用 MediaStoreScanner 与导入计划，增量补入新文件并提示结果）；收藏聚合页新增按标签筛选与五种字段升降序排序；releases/latest 重定向指向 v0.4.31。
- v0.4.30 已发布：均衡器启用状态、当前预设与自定义 5 段增益持久化到设置并纳入设置备份/恢复（进入播放页单次恢复，避免设置变化重置）；标签管理页新增按名称搜索过滤与无匹配空态；releases/latest 重定向指向 v0.4.30。
- v0.4.29 已发布：全局与目录内搜索支持多词 AND（空白拆词、大小写不敏感去重、最多 8 词、跨标题与文件名交集匹配）；导入页新增系统文件夹搜索（目录名/相对路径匹配、祖先链上下文、保留已勾选隐藏项与返回键优先级）；releases/latest 重定向指向 v0.4.29。
- v0.4.28 已发布：全局搜索结果新增五种字段升降序排序菜单（复用目录排序规则、默认名称自然升序、筛选后排序）；媒体库备份升级 v2 包含标签并兼容 v1（缺失标签自动创建、去重合并、统计标签恢复/失败数）；releases/latest 重定向指向 v0.4.28。
- v0.4.27 已发布：播放历史单条移除与 Snackbar「撤销」恢复最近播放时间戳（保留进度与收藏）；全局搜索筛选新增「仅收藏」与按标签筛选（与观看状态/类型/未看完叠加，可一键清除）；releases/latest 重定向指向 v0.4.27。
- v0.4.26 已发布：标签管理支持「合并标签」（来源标签关联媒体去重并入目标后删除来源，事务原子性；编辑弹窗合并入口与目标选择对话框）；音频均衡器新增自定义 5 段滑杆实时调节（CUSTOM 预设、手动编辑后自动归属匹配预设、引擎按设备段数与毫贝范围映射）；releases/latest 重定向指向 v0.4.26。
- v0.4.25 已发布：修复未注入 TagDao 时标签观察 Flow 永不发射导致目录页无法显示媒体的问题（改为回退 `flowOf(emptyList())`）；仪器测试 22/22 通过；releases/latest 重定向指向 v0.4.25。
- v0.4.24 已发布：目录页筛选栏新增标签下拉筛选（全部标签/各标签媒体数、与搜索递归及现有筛选叠加、空态提示）；设置页新增字体大小四档（小/标准/大/超大，FontScalePolicy + LocalDensity 全局即时缩放，持久化与备份兼容）；MediaTagPair 下沉至 domain 消除反向依赖；releases/latest 重定向指向 v0.4.24。
- v0.4.23 已发布：媒体标签体系第一阶段（Room v2→v3 新增 tags 与 media_tags 级联表；TagPolicy 名称规范化/校验/三态切换纯规则与测试；设置页「标签管理」新建/重命名/删除；目录多选批量打标签三态弹层与快速新建）；releases/latest 重定向指向 v0.4.23。
- v0.4.22 已发布：睡眠定时新增 1–180 分钟自定义时长（±5 分钟步进、边界夹取、状态持久化、CUSTOM 选项）；全局搜索与目录内搜索命中关键词高亮（`HighlightedText` + 多词不重叠区间合并纯规则）；全局搜索页拆出 SearchResults.kt；releases/latest 重定向指向 v0.4.22。
- v0.4.21 已发布：视频播放页「保存当前画面」截图（PixelCopy 抓帧、安全命名与尺寸上限、Android 10+ MediaStore Pictures/OneFrame、旧版本应用专属目录与 HUD 提示）；目录批量移除新增 Snackbar「撤销」恢复媒体库记录；releases/latest 重定向指向 v0.4.21。
- v0.4.20 已发布：目录页新增当前文件夹内搜索（含子文件夹递归开关、结果计数、空态清除动作、多选与返回键适配）；新增「我的收藏」聚合页（位置分组、全部/视频/音频计数筛选、播放与取消收藏）；releases/latest 重定向指向 v0.4.20。
- v0.4.19 已发布：播放队列弹层新增「媒体信息」区（文件名、类型、时长、大小、相对路径、播放进度，经 MediaInfoPolicy 格式化）；releases/latest 重定向指向 v0.4.19。
- v0.4.18 已发布：PlayerScreen 按职责拆分为编排入口、状态容器、动作集合、外挂字幕控制器、布局、浮层、手势宿主与弹层绑定（单文件均 ≤616 行）；目录多选批量从媒体库移除（不删原始文件，清理缩略图缓存与字幕关联）；新增媒体信息展示纯规则 MediaInfoPolicy；releases/latest 重定向指向 v0.4.18。
- v0.4.17 已发布：FolderScreen、SettingsScreen、ImportScreen 按职责拆分（单文件均 ≤600 行）；releases/latest 重定向指向 v0.4.17。

## 首次安装说明

- 在手机浏览器打开 `https://github.com/liyifan2004/oneframe-player/releases/latest`，下载 `app-release.apk` 安装（或从 Mac 传输一次）。
- 当前版本以 `gradle/libs.versions.toml` 的 `appVersionName`、`app/build.gradle.kts` 的 `versionCode` 与 GitHub Releases 最新发布为准（当前源码为 `versionCode=214 / versionName=0.9.38`，包名 `com.liyifan.oneframe`）；旧包名 `com.liyifan.localmediaplayer` 的 v0.2.0 需先卸载再安装新版。以后每个 Release 的 `versionCode` 递增，应用即可识别为更新。
