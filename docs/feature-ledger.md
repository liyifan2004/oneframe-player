# 功能账簿（Feature Ledger）

> 与代码同步维护。每次提交前更新状态、测试覆盖与待办；状态说明：✅ 已完成（有测试/验证） · 🧪 已实现（待自动化 UI 测试或真机细化） · ⬜ 待办。
> 验证命令：`./gradlew testDebugUnitTest`、`./gradlew :app:connectedDebugAndroidTest`；当前仓库静态统计为 **1334** 个单元测试（`@Test`）+ **89** 个 Compose UI / 端到端 / 系统集成 / TV 焦点 / 状态恢复 / 窗口尺寸仪器测试（CI `instrumented` job 在 API 34 模拟器执行 `connectedDebugAndroidTest`，最新结果以 CI 与本地执行输出为准）。

## 1. 工程与环境

| 功能 | 需求来源 | 状态 | 测试覆盖 | 待办 |
|---|---|---|---|---|
| Android 构建环境就绪（JDK17 / SDK35 / AVD） | 首轮任务：检查并搭建环境 | ✅ | 本机构建 + 模拟器运行 | 真机 USB 调试安装 |
| Android 工程骨架（Kotlin + Compose + Media3 + Room） | 首轮任务 | ✅ | `assembleDebug`、`lintDebug`、34→57 单测 | 版本升级时同步 Lint 基线 |
| 分形文档 L1/L2/L3 | 全局约定 GEB | ✅ | `scripts/docs-gate.py` 校验 L3 四字段、L2 成员/父链、设计规范版本与主题基线数量；已接入 CI | 每次新增文件同步 L2 |
| Release R8 混淆与资源精简（AND-47） | 2026-12-17 审计清单 | 🧪 | 配置：`isMinifyEnabled = true`、`isShrinkResources = true`、`app/proguard-rules.pro` | 待 `assembleRelease` + 真机核心流程冒烟验证 |
| Baseline Profile 与 profileinstaller（AND-48） | 2026-12-17 审计清单 | 🧪 | 手写冷启动 `app/src/main/baseline-prof.txt` + 显式 `androidx.profileinstaller:1.3.1`；AGP 合并 Compose/Media3/AndroidX 库基线；新增 `:macrobenchmark` 冷启动/首页滚动基准（`./gradlew :macrobenchmark:connectedBenchmarkAndroidTest`），CI nightly 与手动触发时运行并上传 JSON 报告 | 部分完成：首次真机实测基线待补填至 `docs/backlog/audits/benchmark-baseline.md`；`:baselineprofile` 自动生成尚未接入 |

## 2. 导入与媒体库

| 功能 | 需求来源 | 状态 | 测试覆盖 | 待办 |
|---|---|---|---|---|
| 系统文件夹树浏览与整夹导入（保留层级） | 首轮 + 补充需求 1 | ✅ | `MediaFolderTreeTest`（8）；模拟器手工验证 | SAF 补充非媒体库文件 |
| 多文件夹勾选与嵌套归一化 | 首轮补充 | ✅ | `MediaFolderTreeTest` | — |
| 导入去重（URI 唯一）与复用已有文件夹 | 首轮补充 | ✅ | 模拟器验证；逻辑见 `MediaRepository` | — |
| 导入进度与取消（后台导入进度上报、取消整体回滚） | 2026-12 整体重设计（W4 导入与文件夹） | ✅ | `ImportTaskTest`（13）、`ImportViewModelTest`（14）、`ImportModernizationGateTest`（5）、`ImportScreenSemanticsTest`（21，扫描进度与取消焦点） | — |
| 导入页已选清单底部弹层（相对根路径、逐行移除） | 2026-12 整体重设计（W4 导入与文件夹） | ✅ | `ImportSelectedFoldersTest`（2）、`ImportModernizationGateTest`（5） | — |
| Android 13/14 媒体权限與部分授权 | 首轮 | ✅ | 模拟器验证权限与部分授权提示 | 真机厂商 ROM 适配 |
| 首页主视觉继续观看卡片 | 补充需求 3 | ✅ | `ContinueWatchingPolicyTest`（8）；模拟器验证 | 补充 Compose UI 测试 |
| 首页最近播放横向轨道 | UI 精修阶段 | 🧪 | 模拟器验证 | 历史清空入口 |
| 已导入文件夹封面拼图网格 | UI 精修阶段 | 🧪 | 模拟器验证 | 文件变更后缩略图刷新 |
| 移除导入文件夹（不删原文件） | 首轮补充 | ✅ | 模拟器验证 | — |
| 目录页移除/隐藏/重置进度/标记已看未看直接执行与全局撤销提示 | 2026-12 整体重设计（W4 导入与文件夹） | ✅ | `MediaRepositoryUndoTest`（16）、`FolderViewModelTest`（16）、`FolderRemovalUndoTest`（2）、`SharedControlsConvergenceGateTest`（3） | — |
| 文件夹合并到父级并可撤销（首页入口已接可逆方法，撤销摘要含文件夹数、媒体数与目标名） | 2026-12 整体重设计（W4 导入与文件夹，W5 接线） | ✅ | `MediaRepositoryUndoTest`（16，合并与撤销回滚用例）、`UndoPreconditionTest`（3，合并后新增内容时拒绝撤销并整体回滚） | — |
| 外挂字幕/歌词关联软删除与 24 小时后清理 | 2026-12 整体重设计（W4 导入与文件夹） | ✅ | `MediaRepositoryUndoTest`（16，关联保留与 24 小时过期清理）、`RemovedMediaAssociationStoreTest`（6） | — |
| 标签删除/合并与隐藏媒体页撤销改为持久化（撤销基座 + 全局提示；同名标签冲突时拒绝撤销并整体回滚），文件夹恢复区分全部恢复与部分失败 | 2026-12 整体重设计（W6b 撤销持久化） | ✅ | `MediaTagRepositoryUndoTest`（10）、`UndoPreconditionRegistryTest`（6）、`HiddenMediaViewModelTest`（5）、`HomeFolderRestoreTest`（6） | — |
| 目录页面包屑相对路径与任意层级跳转 | 补充需求 4 | ✅ | `RelativeFolderTreeTest`（4）；模拟器验证 | — |
| 目录页子文件夹卡片与递归计数 | 补充需求 4/5 | ✅ | `RelativeFolderTreeTest` | — |
| 目录页网格/列表双视图切换 | UI 精修阶段 | 🧪 | 模拟器验证 | 按目录记忆视图偏好 |
| 自然排序（ep2 在 ep10 前） | 补充需求 4 | ✅ | `NaturalOrderTest`（3） | — |
| 真实视频缩略图与音频封面缓存 | UI 精修阶段 | 🧪 | 模拟器验证（图缓存生成） | 缓存时间戳失效校验 |

## 3. 播放器基础与进度

| 功能 | 需求来源 | 状态 | 测试覆盖 | 待办 |
|---|---|---|---|---|
| 视频/音频播放（ExoPlayer） | 首轮任务 | ✅ | 模拟器验证 | 字幕轨道选择（见待办） |
| 播放进度落盘与续播（3 秒片尾阈值） | 首轮任务 | ✅ | `PlaybackResumePolicyTest`（8）；模拟器验证强杀重启续播 | — |
| 查看进度（首页/最近/目录网格与列表） | 首轮 + 补充需求 3 | ✅ | 模拟器验证 | — |
| 播放页唯一进度条：同一元素在常驻细条与完整进度条之间连续过渡，常驻细条 2dp 贴屏幕底边无衬底无描边无端帽且不接收点击，展开后承载 A-B 标记、帧预览与时间码；展开与常驻同色（中性灰轨道 + accent 填充），轨道左右缘与内容盒完全重合 | 播放交互决策 v2 + chrome 修正 2026-12-28 | 🧪 | `PlayerPersistentChromeAdaptationTest`、`PlayerChromePolishTest`、`PlayerProgressContrastTest`、`PlayerChromeFixScreenshotTest` 四态浅深截图；待真机拖动与展开体验验证 | — |
| 标题区：顶栏标题固定在 A1 下方，主行去扩展名文件名（`heading` 17sp）+ 副行含已导入文件夹名的完整路径（`caption` 13sp，根目录文件显示 `A/c.mp4`，文件夹名缺失回退仅相对路径），单行省略、不可点击，收起控件时与控件一起淡出 | 播放交互决策 v2 + chrome 修正 2026-12-28 | 🧪 | `PlayerTitleTextPolicyTest`（6）、`PlayerUiRefinementTest`、`PlayerRegressionsA1ToA4Test`、`PlayerSheetsTest`（标题路径） | 真机窄屏长路径省略复核 |
| 常驻显示只保留进度条开关（默认开启、显式关闭保持关闭；收起控件时标题与路径完全隐藏，只保留贴底常驻细进度条，与完整进度条为同一元素） | W7 标题与常驻体验 + chrome 修正 2026-12-28 | 🧪 | `AppSettingsDefaultsTest`、`SettingsCodecTest`、`AppSettingsRepositoryTest`、`AppSettingsBackupTest`、`PlayerPersistentChromeAdaptationTest`、Roborazzi 播放页截图 | 真机播放体验复核 |
| 触控锁定：无全屏黑遮罩与居中大锁，画面完全可见，只保留屏幕边缘 48dp 圆形解锁入口（触屏自动隐藏，单击或确认键唤出） | 播放交互决策 v2 | 🧪 | `PlayerLockOverlay` 结构门禁、`PlayerLifecyclePolicyTest`（解锁浮层自动隐藏） | 真机误触与解锁手感验证 |
| 上一集/下一集/重新播放/播完弹层 | 补充需求 2/3 | ✅ | 模拟器验证 | 自动连播开关 |
| 画面比例切换（适应/铺满/拉伸） | 自驱体验优化 | 🧪 | 模拟器验证按钮存在与状态 | 横屏手势锁定选项 |
| 文件失效/格式不支持错误提示 | 健壮性 | 🧪 | 代码路径 + 模拟器曾验证 | — |
| 播放速度刻度尺（倍速专属面板：0.25×–4.0× 步长 0.05 拖拽实时预览松手提交，主刻度标签 0.5–4.0 为 32dp 圆形按钮点击跳值，0.5 的倍数强震，标题行右侧当前倍速，次刻度 1dp 宽，移除胶囊堆与加减按钮，倍速生效范围与保持音高仍在播放设置速度分区） | 用户 2026-12-31 反馈 G-39（Q15） | 🧪 | `PlaybackSpeedPolicyTest`、`PlayerSpeedSheetTest`、`AppRulerTest`；`Q15RedesignScreenshotTest` 三态浅深 | 真机手感与触觉强度验证 |
| 倍速保持音高开关（默认开启，切换立即生效） | 播放交互决策 v2 | 🧪 | `PlaybackSpeedPolicyTest`、`PlaybackEngineAssemblyGateTest`；播放设置面板开关 | 真机不同机型音质对比 |
| 长按临时倍速：倍率恒等于「长按倍速」设定值（默认 2.0×，档位 1.5× / 2.0× / 3.0×），横滑 48dp 一档 0.5× 调速（0.5×–4.0×）、下划圆环约 0.5 秒锁定、上划取消，松手未锁定回原速，不写入持久状态 | 播放交互决策 v2 | 🧪 | `ui/player/gesture/PlayerGestureSpeedTest`、`PlayerGestureSpeedLockTest`、`PlayerGestureMathTest`、`PlayerGestureHudTest`、`PlayerSpeedGuideOverlayTest`、`PlayerSpeedLockRingTest`；待真机实测 | 真机手感与锁定圆环时长调优 |
| 三区双击：左区快退 5 秒、右区快进 10 秒、中区播放 / 暂停；同区 1.2 秒内连点累加步长并显示累计位移 HUD；暂停状态同样按步长执行（不做逐帧） | 原补充需求 + 播放交互决策 v2 | 🧪 | `ui/player/gesture/PlayerGestureTapTest`、`PlayerGestureAccumulationTest`、`PlayerGestureZoneTest`、`PlayerGestureHudTest`、`PlayerControlMathTest`、`PlayerGestureLayerLandscapeTest`（5，横屏三区双击与序列窗口）；待真机实测 | — |
| 双击步长可配置（5/10/15/30 秒，播放设置面板；左区后退固定 5 秒） | 本轮需求 1「自由人性化」 + 播放交互决策 v2 | ✅ | `SettingsCodecTest`（4）；`PlayerSettingsGestureSection` 内联分段；模拟器验证 | 真机手感调优 |
| 倍速作用域：仅当前音视频 / 全局记住（播放设置面板内联分段） | 本轮需求 1「倍速是否只应用到当前音视频」 + 播放交互决策 v2 | ✅ | `SpeedScopePolicyTest`（2）、`SettingsCodecTest`；模拟器验证 1.5x 跨集/重进保持 | 补充「切换时立即生效」UI 测试 |

## 4. 手势与音频体验

| 功能 | 需求来源 | 状态 | 测试覆盖 | 待办 |
|---|---|---|---|---|
| 单击显隐控制层 + 自动隐藏（左 / 右区延迟 200ms 判定，中区不延迟） | UI 精修阶段 + 播放交互决策 v2 | 🧪 | `ui/player/gesture/PlayerGestureTapTest`；模拟器验证 | — |
| 单击后长按逐秒位移（左区后退 / 右区前进）：600ms 序列窗口、250ms 长按阈值、0.5 秒起步后 0.5→0.3→0.2→0.15→0.12→0.10 秒封顶；进入时暂停播放、松手恢复 | 播放交互决策 v2 | 🧪 | `ui/player/gesture/PlayerGestureStepSeekTest`、`StepSeekPlaybackControllerTest`、`PlayerGestureSwitchAndResetTest`、`PlayerGestureHostStepSeekTest`（7，宿主接线与四条退出路径恢复播放）；待真机实测 | 真机长按手感调优 |
| 手势开关组（横向滑动调进度 / 双击快进快退 / 单击后长按逐秒位移 / 长按临时倍速）位于播放设置；关闭时对应手势不触发且不留残余状态 | 播放交互决策 v2 | 🧪 | `PlayerGestureSwitchAndResetTest`、`PlayerSettingsGestureSection`；播放设置面板内联 | — |
| 手势引导与提示：进入临时倍速态中部偏上显示「左右划动调速 · 向下划动锁定」；前 5 次完整引导（首次约 3 秒，之后约 2 秒），之后只显示倍速胶囊；下划锁定圆环与「继续下划」提示；播放设置提供「重置手势引导」 | 播放交互决策 v2 | 🧪 | `PlayerSpeedGuideOverlayTest`、`PlayerSpeedLockRingTest`、`PlayerGestureHudTest`、`PlayerGestureHostRulesTest` | 真机动画与停留时长体验验证 |
| 横向滑动预览/跳转进度（受手势开关组控制） | 原需求手势 + 本轮交互优化 | ✅ | `PlayerControlMathTest`；模拟器验证（01:32 预览） | 拖动起止点吸附关键帧 |
| 左侧上下滑动调亮度（离开恢复） | 原需求手势 | ✅ | `PlayerControlMathTest`；模拟器验证 67% | — |
| 应用内音量 0–300%（左减右增，独立于系统音量） | 本轮需求 1「音量增大/减小，突破系统极限」 | ✅ | `VolumeGainPolicyTest`（4）；模拟器验证手势 149% 与弹层 | 真机不同机型增益音质验证 |
| PCM16 软件增益处理器（超 100% 增益削波保护） | 本轮需求 1 | ✅ | `VolumeGainPolicyTest`（4）；模拟器音量弹层增益生效 | 支持 Float PCM 输出设备（已旁路回退） |
| 音量快捷弹层（滑杆 + 0/50/100/150/200/250/300% 预设） | 本轮交互优化 | 🧪 | 模拟器验证 149% 展示 | 按压音量键与手势同步提示 |
| 应用内音量跨会话持久化 | 本轮交互优化 | ✅ | `SettingsCodecTest`（5）；模拟器可复验 | 系统媒体音量与硬件键联动提示 |
| 手势触觉反馈：双击累加每次位移一次 `tap`；逐秒位移每移动 1 秒一次 `tap`（同一档）；临时倍速每跨一档一次 `tap`；锁定倍速一次 `select` | 本轮交互优化 + 播放交互决策 v2 | 🧪 | `ui/player/gesture/` 各手势单测、`PlayerHapticsTest`；待真机触感调优 | — |
| 亮屏控制（视频默认保持亮屏，可关闭） | 本轮需求 1「适合长时间使用」 | ✅ | `SettingsCodecTest`；设置持久化 | 实时切换已由 key 触发，补自动化验证 |

## 5. 长时间使用、主题与设置

| 功能 | 需求来源 | 状态 | 测试覆盖 | 待办 |
|---|---|---|---|---|
| 九套浅深主题（锌白石墨/锌夜石墨/宣纸朱砂/墨夜鎏金/松烟柿渋/月白竹青/藕粉梅子/夜莓酒红/纯黑 OLED），全部不含蓝色系，shadcn/ui 式圆角卡片与发丝描边，无装饰渐变 | 本轮主题扩展与整体设计优化 | ✅ | `SettingsCodecTest`（6）、`PaletteContrastTest`（22 个用例，含九套主题对比度、色弱模拟、遮罩合成与高对比模式）；42 张主题/字号巡检基线；模拟器设置页截图验证 | 选定默认主题与最终保留方案；跟随系统明暗 |
| 全局主题切换即时生效与持久化、系统栏图标随明暗切换 | 本轮需求 1 + 主题扩展 | ✅ | `SettingsCodecTest`；模拟器切换与截图验证 | 跟随系统明暗模式开关 |
| 设置页面（九套主题 2 列卡片含浅深色标注、分类概览入口与 10 个二级页） | 本轮需求 1 | 🧪 | `SettingsCodecTest`；`SettingsScreenTest`；模拟器页面与持久化验证 | 主题保留方案收敛 |
| 睡眠定时刻度尺（0–120 分钟步长 1 拖拽，主刻度 32dp 圆形可点按钮 0/15/30/45/60/90/120（1dp textTertiary 圆环），5 的倍数强震，运行态游标按剩余时间显示（24:39→24.65），拖到 0 取消/大于 0 启动单一控制，面板标题行右侧实时倒计时与呼出控件同源，保留「定时到本集结束」独立开关行） | 用户 2026-12-31 反馈 G-38（Q15） | 🧪 | `SleepTimerPolicyTest`、`AppRulerTest`、`PlayerSleepTimerSheetTest`；`Q15RedesignScreenshotTest` 三态浅深 | 真机后台倒计时与触觉强度验证 |
| 睡眠定时「定时到本集结束」独立开关行 | 本轮需求 1 + 用户 2026-12-31 反馈 G-38 | ✅ | `SleepTimerPolicyTest`、`PlayerSleepTimerSheetTest`；模拟器验证播完弹层隐藏下一集且清空定时 | — |
| 息屏/切后台继续播放（前台服务+媒体通知+唤醒锁） | 本轮需求 1「息屏播放」 | ✅ | 模拟器息屏 4 秒后播放位置继续前进；dumpsys 验证 FGS 与 wake lock | 通知栏切集/进度拖动的 MediaSession 升级 |
| 唤醒锁仅播放时持有（省电） | 本轮需求 1「适合长时间使用」 | ✅ | 代码路径 + dumpsys 验证 | 补充电量长测 |
| 设置项 SharedPreferences 持久化（含应用内音量） | 本轮需求 1 | ✅ | `SettingsCodecTest`（5）；模拟器重启验证主题持久化 | — |
| 播放设置单层内联面板：播放速度（当前倍速 / 生效范围 / 保持音高）、画面（比例 / 亮度）、手势（四个开关 / 长按倍速 / 双击步长 / 旋转过渡 / 重置手势引导）、其他、媒体工具、媒体信息、A-B 循环；播放相关设置从软件设置迁入，两处不重复 | 播放交互决策 v2 | 🧪 | `PlayerSheetsTest` 播放设置面板结构；`PlayerSettingsGestureSection`、`SpeedSheets.kt`；模拟器验证 | 补充大字号/横屏内联面板回归 |
| 应用内语言切换（跟随系统/简体中文/English）与非 Activity 多上下文传播（FT-77） | 第十四/二十二轮验收 | 🧪 | `AppLanguageSettingsTest`、`ResourceLocalePolicyTest`、`AppLanguageStoreTest`、`AppLocalePropagationTest`；极轻 `app_language` 单键存储 + `AppLocale.withAppLocale()` 覆盖服务/通知渠道/挂件/磁贴/ViewModel，切换时刷新更新通知/渠道/挂件并重建 Activity | 真机切换语言后验证通知、挂件、磁贴与后台提示文案；系统每应用语言与显式应用语言交互回归 |

## 6. 横竖屏与布局

| 功能 | 需求来源 | 状态 | 测试覆盖 | 待办 |
|---|---|---|---|---|
| 横竖屏检测与自适应网格列数 | 本轮需求 1「横竖屏适配与优化」 | ✅ | `ScreenLayoutPolicyTest`（3）；模拟器横屏首页/目录验证 | 平板/折叠屏比例细调 |
| 播放器横屏视频控制层与弹层限宽 | 本轮需求 1 | 🧪 | 模拟器横屏播放与播完弹层验证 | 横屏底部弹层分栏布局 |
| 音频竖屏居中 / 横屏左侧封面信息栏 | 本轮需求 1 | 🧪 | 模拟器横屏音频验证（封面左置、控制居中） | 超宽屏歌词占位（无歌词功能） |
| 播放页旋转不重建与连续过渡：`MainActivity` 声明 `configChanges="orientation|screenSize|screenLayout|keyboardHidden"`，播放器实例与播放状态跨配置保留；画面与控件约 400–600ms 连续过渡（旋转过渡：即时 / 平滑），系统栏切换延后到过渡结束，不做倒计时 | 播放交互决策 v2 | 🧪 | `ui/player/rotation/MainActivityRotationConfigTest`、`PlayerRotationTransitionTest`、`PlayerGestureHostRulesTest`、`PlayerRotationSurfaceContinuityTest`（1，容器竖横翻转时 PlayerView 实例与播放位置连续）；待真机旋转与折叠屏回归 | 真机旋转、折叠与多窗口体验验证 |
| 底栏工具行：播放队列/音轨字幕/倍速/定时/锁定固定在首屏（FlowRow，任何宽度每按钮 ≥48dp），音量等低频项进入带右侧渐隐提示的横向滚动区；队列图标 PlaylistPlay + 长按说明；队列面板支持拖动排序、当前播放/即将播放标记 | 维护期第 4 件（2026-12-22） | ✅ | `PlayerUtilityButtonRowWidthTest`、`PlaybackQueuePolicyTest`、golden 截图 | 真机拖动排序手感 |

## 7. 测试、文档与设计系统

| 功能 | 需求来源 | 状态 | 测试覆盖 | 待办 |
|---|---|---|---|---|
| TDD 流程：功能先写失败测试再实现 | 本轮任务 3 | ✅ | 新增 6 个测试类 + 1 个扩展（共 58 用例），红灯→绿灯记录于开发过程 | 为 Compose UI 交互补充仪器测试（androidTest） |
| 功能账簿 | 本轮任务 2 | ✅ | 本文档 | 每次提交同步 |
| 统一设计系统规范（YAML 参数头 + 五段正文 + 设计禁令 + 速查卡，九套主题、AA 三级文字、等宽数字、4dp 间距、6/10/12/16/24 圆角、1dp 发丝描边） | 本轮任务 4 + 整体设计优化 | ✅ | `docs/design-system.md`；`PaletteContrastTest`；`scripts/docs-gate.py` | 新页面按检查清单评审 |
| 动效 Token 与源码门禁：`MotionDuration` 六档时长、`MotionEasing.Emphasized` 统一转场/浮层/缩略图/选中变色；源码扫描禁止 `ui/theme` 外硬编码颜色与数字 tween 曲线；图形色 ≥3:1 对比度测试 | 设计系统架构落盘（VIS-F5/F6/F12/A18） | ✅ | `DesignSystemGateTest`（7）、`AccessibilityGateTest`（8）、`PaletteContrastTest`（22）非文本对比度；1334 单测 + 89 仪器测试静态统计；`scripts/design-adoption-audit.py --check` 基线门禁 | HUD 缩放入场与更多动效后续按需治理 |
| UI/UX 系统性重构：通用组件库（AppTopBar/按钮/区块标题/面包屑/空态/ChoiceChip/时长角标与进度条）并重构首页/目录/导入/设置/播放器 | 本轮 UI/UX 审查升级 | 🧪 | 模拟器竖屏/横屏、极光/暖琥珀截图；`assembleDebug`、`testDebugUnitTest`、`lintDebug` 通过 | 补充 Compose UI 截图测试；其余两套主题人工巡检 |
| 播放器拆分与交互修复：`PlayerRoute`/`PlayerScreen`/`PlayerScreenEffects`/`PlayerAudioLayout`/`PlayerControls`/`PlayerSheets`/`PlayerStateViews`（最大文件 ≤800 行）；音频单击不隐藏控件、拖动/纵向手势暂停自动隐藏、进度条 48dp 热区与拖动时间气泡、弹层关闭提交设置 | 本轮 UI/UX 审查升级 | 🧪 | 模拟器验证拖动时间气泡、长按提示、播完弹层、音频横竖屏 | 补充手势自动化测试 |
| 导入页信息减法：根目录隐藏面包屑、文件夹与直属媒体分组容器、底部操作栏仅在有选中项时出现 | 本轮 UI/UX 审查升级 | 🧪 | 模拟器验证根目录/选中态/子目录面包屑 | — |
| 最近播放轨道贴屏幕边缘滚动与主题卡片迷你预览细化 | 近期 D1 | 🧪 | 模拟器截图验证首页与设置页 | — |
| 交互细节优化：进度/倍速/音量磁吸档位、轻触觉反馈、播放暂停乐观更新、延迟 180ms 加载指示器、目录按路径记忆滚动位置、面包屑 48dp 热区、220/140ms 强 ease-out 转场 | 用户交互设计清单 + Emil/Impeccable 规范 | ✅ | 新增 4 项域层单测；`testDebugUnitTest`、`assembleDebug`、`connectedDebugAndroidTest` 与模拟器实测 | 预测性返回、音频焦点、MediaSession 等（见 `docs/interaction-design.md`） |
| Compose UI 仪器测试：手势层、进度条、播放器弹层、长按反馈、音频横竖屏布局、主题切换、迁移与端到端链路等 | 近期 D2/D3 | ✅ | 仓库当前 89 个仪器测试；CI 在 API 34 模拟器执行 `connectedDebugAndroidTest`（PR/main/nightly/workflow_dispatch，见 `docs/regression-matrix.md`） | 真机 nightly 与 PiP/Widget 实机旅程补充 |
| 端到端播放链路测试（AppNavHost + 内存 Room + 真实 ExoPlayer） | 近期端到端补充 | ✅ | `AppPlayerFlowTest`：自动播放、暂停/恢复、返回栈与进度落盘 | 多集切换、倍速/定时全链路 |
| 应用内检查更新（公开 GitHub Releases/latest 重定向，匿名无 token，无 API 限流） | 自动更新需求 | ✅ | `AppVersionTest`（7）、`GitHubReleaseSourceTest`（3）；模拟器 Release APK 检查最新版与断网错误 | 多端/弱网细化 |
| Wi‑Fi 自动下载 + 移动网络等待 Wi‑Fi（WorkManager UNMETERED） | 自动更新需求 | ✅ | 模拟器实测 v0.2.1 在 Wi‑Fi 自动下载完成；`dumpsys jobscheduler` 确认周期任务注册 | 真机弱网/省电策略验证 |
| 下载完成后应用内一键更新弹窗 + 设置页软件更新卡 + 首次安装未知应用权限引导 | 自动更新需求 | ✅ | 模拟器验证：就绪弹窗、设置卡状态、首次跳转「安装未知应用」设置、授权后拉起系统安装器并显示 Update 确认 | 真机系统安装器交互回归 |
| Release 签名（独立 keystore，gitignored）与 `scripts/release.sh` 发布流程 | 自动更新需求 | ✅ | `assembleRelease` + `apksigner verify` 通过；`docs/release.md` | 密钥离线备份 |
| 架构文档与分形文档同步 | 全局约定 GEB | ✅ | `docs/architecture.md`、各级 CLAUDE.md | — |

| v0.8.0 播放体验收敛：横竖屏放大可逆切换、缩略图放大加速与缓存、核心图标精简（音量/倍速/锁定/小窗）与进阶功能收进播放设置弹层、中心按钮透明且操作时自动隐藏、标题文件名+完整相对路径、统一长按提示、设置说明折叠、播放队列精简、A-B 循环迁至高级设置默认关闭、播放中打标签、首页 Hero 与文件夹卡片紧凑化、根背景与 PlayerView 保留内容防黑屏 | 用户反馈 2026-12-17 | ✅ | `testDebugUnitTest` 1079、`connectedDebugAndroidTest` 60、`lintDebug`、主题巡检 42 张 RMSE=0 | 真机继续观察偶发黑屏 |

| v0.8.1 操作逻辑与安全区：单击延迟到双击窗口后切换控件、双击仅执行快退/快进/播放暂停并显示瞬时 HUD（不切换控件）；顶部安全区统一 appTopSafeInsets（忽略系统栏显隐+横屏开孔）并覆盖全部顶栏、播放器浮层与 8 个底部弹层；返回播放页恢复会话位置、系统返回先收起控制层、切集关闭全部弹层并保留锁定态、自动恢复、宽屏首页去重、多选态交互修复、跟随系统选主题直接生效 | 用户反馈 2026-12-17 | ✅ | `testDebugUnitTest` 1080、`connectedDebugAndroidTest` 64、`lintDebug`、主题巡检 42 张 RMSE=0 | 真机继续观察极端分屏/大字体场景 |

| v0.8.2 体验与架构：缩略图进入视频页即后台预加载 20 帧并写入磁盘/内存 LRU，拖动先展示最近缓存再精确抽取；统一 AppLayout/AppList/AppCard/AppSettingsLayout/AppPlayerLayout token 并门禁；路由分层横向/播放器缩放转场、设置二级页 AnimatedContent、顶栏标题与主题卡/说明动画、横竖屏旋转图标与 HUD；首页按父路径分组并支持合并到父级/按子文件夹展开；数据库 v5 移除快照账本按路径继承进度/收藏/隐藏/标签；更新冷启动自动检查、Wi-Fi 检查后内联下载、网络恢复续下、下载完成/回前台自动请求安装、后台检查失败重试 | 用户反馈 2026-12-17 | ✅ | `testDebugUnitTest` 1089、`connectedDebugAndroidTest` 67、`lintDebug`、主题巡检 42 张 RMSE=0 | 真机验证自动更新安装与超长视频缩略图 |

| v0.8.3 后台自动连播：新增 PlayerAutoAdvanceController 读取 ViewModel/设置实时状态，播放结束直接同步准备引擎下一媒体，绕过息屏/后台时 Compose 停止收集与重组；支持连续多集链式推进、后台准备标记避免恢复时重复准备、后台结束保留结束态；PlaybackEngine 清空下一条外挂字幕配置；新增 5 个单元测试 | 用户反馈 2026-12-17 | ✅ | `testDebugUnitTest` 1094、`connectedDebugAndroidTest` 67、`lintDebug` | 真机息屏长时间连播与锁屏控制回归 |

| v0.8.4 临时图标：将启动图标替换为手绘文件夹+播放三角图形，裁切透明边界并居中到自适应安全区，生成 432×432 前景与单色 PNG，保留自适应背景与主题单色层 | 用户反馈 2026-12-17 | ✅ | `assembleDebug`、`lintDebug` 与图标合成预览 | 正式图标定稿后替换 |

| v0.8.5 可切换桌面图标：新增浅色原版、深色反色、黑框白芯三套自适应图标（前景/单色/背景与 v26/v33 XML），通过三个 activity-alias 与 AppIconManager 免重启切换；设置 → 外观新增图标预览单选卡并持久化 app_icon_style，启动/切换/恢复默认自动同步；新增 3 个单元测试与 1 个仪器测试 | 用户反馈 2026-12-17 | ✅ | `testDebugUnitTest` 1097、`connectedDebugAndroidTest` 68、`lintDebug`、Release 构建 | 正式图标定稿后替换三套素材 |

| v0.8.6 黑框白芯图标修正：在完整画布透明边距上执行外围洪水填充，避免裁切边界阻断填充导致白色泄漏，确保最外圈线框外全部为黑色、线框内部保持白色 | 用户反馈 2026-12-17 | ✅ | 透明底与黑底合成预览检查、`assembleDebug`、`lintDebug`、Release 构建 | 正式图标定稿后替换 |

| v0.8.7 黑框白芯三角填充：将中央播放三角内部洪水填充为纯黑，与黑色外围和白色文件夹内部形成清晰对比；同步更新文档台账与图标说明 | 用户反馈 2026-12-17 | ✅ | 黑底合成预览检查、`assembleDebug`、`lintDebug`、Release 构建 | 正式图标定稿后替换 |

| v0.8.8 更新下载增强与全局提示条：下载器连接 30s/读取 60s、4 次自动退避重试、HTTP Range 断点续传与完整性校验，超时映射 DOWNLOAD_TIMEOUT；根层新增 UpdateStatusBannerHost 展示发现新版本/自动下载进度/等待 Wi-Fi/失败重试/播放页就绪安装，安全区避让并自动收起；新增 4 个单元测试 | 用户反馈 2026-12-17 | ✅ | `testDebugUnitTest` 1101、`connectedDebugAndroidTest` 68、`lintDebug`、Release 构建 | 真机弱网下载回归 |

## 8. 重做 W3 交付（2026-12）

| 功能 | 需求来源 | 状态 | 测试覆盖 | 待办 |
|---|---|---|---|---|
| 撤销基座机制补齐：Room v10 新建 `undo_log` 表（24 小时 TTL 与过期清理）、`UndoRepository.perform`/`undo` 单事务捕获与恢复、多列与文本主键（`media_tags` 复合主键、`media_resume_states` 路径主键）、非 Room 快照通道（`APP_SETTINGS` / `MEDIA_ASSOCIATIONS` 恢复器注册）、多条待恢复查询；失效媒体清理接入可撤销并真实恢复 | W3（`docs/backlog/redesign-2026-12/00-brief.md` A2 操作可逆） | ✅ | `UndoRepositoryTest`（25）、`UndoPayloadCodecTest`（7）、`UndoRowKeyTest`（4）、`UndoRestoreOrderingTest`（2）、`AppSettingsSnapshotTest`（12）、`MediaAssociationSnapshotTest`（6）、`MediaRepositoryMissingMediaUndoTest`（8） | 其余页面的撤销接入属 W1/W2/W4；真机验证属 W5 |
| 全局提示通道与底部弹层机制：进程级 `AppNoticeBus` + 全局唯一 `AppNoticeHost`（同屏一条、排队上限 3、同 id 去重、带动作提示永不丢弃、上滑与左右滑关闭、宿主未挂载不计时）、首帧恢复多条待撤销提示并按进程标识去重；`AppBottomSheet` / `AppConfirmSheet` 可下滑关闭确认弹层 | W3（`docs/backlog/redesign-2026-12/00-brief.md` A3 提示不强制） | ✅ | `AppNoticeQueuePolicyTest`（9）、`AppNoticeControllerTest`（4）、`AppNoticeHostTest`（14）、`RepositoryUndoOfferSourceTest`（7）、`SettingsSheetAndNoticeGateTest`（5） | 其余页面的旧 Snackbar/Toast 迁移与撤销接入属 W1/W2/W4；真机 TalkBack 与手势验证属 W5 |
| 设置页字号层级修复与可逆操作接入：分组标题 `heading` / 条目与子项 `item` / 说明 `caption` 三级字阶及源码门禁、设置页操作结果统一经 `AppNoticeBus` 投递、备份导入与清理缓存走破坏性 `AppConfirmSheet`、恢复默认设置与清理失效媒体直接执行可撤销 | W3（`docs/backlog/redesign-2026-12/00-brief.md` B2 字号层级 + A2 操作可逆） | ✅ | `SettingsTypographyHierarchyGateTest`（6）、`SettingsSheetAndNoticeGateTest`（5）、`SettingsResetUndoTest`（2）、`SettingsResetViewModelTest`（5）、`SettingsMissingMediaViewModelTest`（5）、`SettingsScreenTest`（6 仪器） | 其余页面的撤销接入属 W1/W2/W4；真机大字号与焦点验证属 W5 |
| 自动更新后台可续：每 6 小时周期检查、`UpdateDownloadWorker` 前台 `dataSync` + 进度通知、下载会话持久化与进程重启续传（`Range`/`If-Range`）、完成校验与安装前复验、通知 ID 隔离（进度 4101 / 状态 4100） | W3（`docs/backlog/redesign-2026-12/00-brief.md` A6 自动更新后台可续） | ✅ | update 包 19 个含 @Test 的测试类共 151 个 @Test 用例，含 `UpdateDownloadSessionPersistenceTest`（15）、`UpdateInstallReverifyAndForegroundTest`（9）、`UpdateNotificationTest`（15）、`UpdateDownloadCancellationTest`（6）、`UpdateDownloaderBehaviorTest`（13） | 真机弱网、省电策略与 Android 15 `dataSync` 6 小时上限回归属 W5 |

## 9. 明确待办（后续迭代）

1. **字幕**：外挂同名 `.srt/.ass/.vtt` 导入与解析、内嵌字幕轨道切换、字号/样式设置。
2. **播放列表**：自建列表、顺序/循环/随机、自动连播倒计时开关。
3. **MediaSession 升级**：通知栏展示进度条、锁屏控制与系统媒体中心集成（当前为自定义前台通知）。
4. **自动化 UI 测试**：已有 89 个 Compose UI / 端到端 / 系统集成 / TV 焦点 / 状态恢复 / 窗口尺寸仪器测试；后续补多集切换、倍速/音量/定时全链路、核心旅程 UX 预算门禁与设备 CI 回归。
5. **媒体库增强**：缩略图时间戳校验、空文件夹占位、SAF 导入。
6. **真机验收**：不同厂商 ROM 的前台服务保活、软件增益音质、亮度手势与旋转体验。
