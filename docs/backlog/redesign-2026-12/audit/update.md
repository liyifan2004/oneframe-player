---
meta:
  mode: 只读审计（A6 自动更新后台可续）
  branch: redesign/w0-foundation
  created: 2026-12-19
  scope:
    - app/src/main/java/com/liyifan/oneframe/update/**
    - app/src/main/java/com/liyifan/oneframe/ui/update/**
    - app/src/main/AndroidManifest.xml（更新、通知、前台服务声明）
    - app/build.gradle.kts（WorkManager 依赖）
    - docs/release.md
---

# 自动更新（A6）审计报告

需求事实源：`docs/backlog/redesign-2026-12/00-brief.md` 第 2 节 A6。

> **A6**：退出到后台、甚至进程被杀后仍能继续下载更新（WorkManager + 通知进度 + 断点续传 + 完成校验），不得因退后台中断。

## 0. 结论摘要

| 项 | 结论 |
|---|---|
| 问题总数 | **18** 条（P0 4 / P1 9 / P2 5） |
| 按工作流 | **W3 13** 条、**W0 4** 条、**W5 1** 条 |
| 总体判断 | 已具备 WorkManager 调度与 HTTP Range 续传骨架，但“退后台/进程被杀可续”仍有 4 个阻断点：取消即删临时文件、Worker 未前进台服务、进程重启状态/通知不恢复、REPLACE 会杀掉在跑任务 |
| 最严重 | U-01、U-02、U-03、U-06 |

---

## 1. 必须确认的五个事实

### 事实 1：下载在哪里跑？退后台/进程被杀会怎样？

**结论**：下载运行在 `UpdateDownloadWorker`（CoroutineWorker）内，不在 ViewModel；退后台不中断下载逻辑，但 Worker 非前台/非加急受系统 10 分钟与调度限制；进程被杀后 WorkManager 会重跑 Worker 并可从临时文件续传，但 UI/通知/目标信息不恢复，且约束丢失取消时会删除临时文件。

| 场景 | 行为 | 证据 |
|---|---|---|
| 下载执行体 | `UpdateDownloadWorker` 调 `UpdateManager.backgroundDownload` → `backgroundDownloadLocked` → `UpdateDownloader.download` | `update/UpdateWorkers.kt:98-121`、`update/UpdateManager.kt:527-539`、`update/UpdateManager.kt:813-863` |
| 前台触发 | 只探测版本并 `UpdateScheduler.enqueueDownload` 入队，不内联下载 | `update/UpdateManager.kt:722-778`、`update/UpdateWorkers.kt:50-65` |
| 退后台 | 仅 `onHostPaused` 清瞬时错误；下载协程属于 Worker，不随 Activity 暂停 | `ui/update/UpdatePrompt.kt:131-137`、`update/UpdateManager.kt:1137-1140` |
| 进程被杀 | WorkManager 持久化唯一任务，重启进程后重跑 Worker；临时文件保留时走 HTTP Range | `update/UpdateWorkers.kt:55-64`、`update/UpdateDownloader.kt:104-115` |
| 风险点 | Worker 无 `setForeground`/`setExpedited`；取消（含约束丢失）删除临时文件；内存状态不持久化 | 见 U-01、U-02、U-03 |

### 事实 2：有没有断点续传？有没有完成校验？

**结论**：有 HTTP Range 续传与临时文件，但取消/最终失败会删除临时文件，且 416 场景会丢弃已完整文件；完成校验覆盖字节完整、包名、versionCode、versionName 与签名证书 SHA-256，但**没有整包 SHA-256 发布摘要**，安装前也不复验。

| 项 | 结论 | 证据 |
|---|---|---|
| 断点续传 | 支持：临时文件 `download-<version>.tmp`，按已有长度发 `Range: bytes=N-`，校验 `Content-Range` 起点 | `update/UpdateDownloader.kt:44`、`:104-115`、`:168-178`、`:237` |
| 临时文件在 Worker 内重试 | 第 1–3 次可重试失败保留临时文件 | `update/UpdateDownloader.kt:48-76`、`:423` |
| 临时文件被删 | 协程取消（含约束丢失/REPLACE 取消）删除临时与目标；最终失败也删临时 | `update/UpdateDownloader.kt:67`、`:80-83` |
| 416 边界 | 416 直接删临时文件重下，即使本地文件已等于完整大小 | `update/UpdateDownloader.kt:156-160` |
| 完成校验-基本 | 非空、可解析、包名一致、versionCode 更新、versionName 一致 | `update/UpdateDownloader.kt:272-306` |
| 完成校验-完整性 | 已知总长时校验读取字节数；206 校验 `Content-Range` 起点 | `update/UpdateDownloader.kt:201-203`、`:168-178` |
| 完成校验-签名 | 比较 APK 签名证书摘要与已安装签名 SHA-256 | `update/UpdateDownloader.kt:307-326`、`update/UpdateVerification.kt:33-42` |
| 整包 SHA-256 | 无：`sha256Hex` 只用于签名证书字节；发布契约无摘要资产 | `update/UpdateVerification.kt:33-42`、`docs/release.md:10` |
| 安装前复验 | 无：`validateApk` 只查路径存在且在 updates 目录内 | `update/UpdateInstallPolicy.kt:20-28` |

### 事实 3：有没有下载进度通知？渠道是否已建？进度是否更新到通知？

**结论**：有通知进度，通过 `UpdateManager` 状态流驱动 `UpdateNotificationController.sync` 更新 `updates` 渠道通知；渠道在首次实际发通知时才懒创建（`IMPORTANCE_LOW`）；进度按百分比写入 `setProgress`；但通知不是前台服务通知，且冷进程首次同步会先取消旧通知。

| 项 | 结论 | 证据 |
|---|---|---|
| 通知状态映射 | 下载中=ongoing 进度、等待 Wi-Fi=ongoing、失败可重试、就绪可安装 | `update/UpdateNotification.kt:108-159`、`:46-57` |
| 状态流驱动 | `_state.collect { syncNotification(state) }` 每次状态变化调用 controller | `update/UpdateManager.kt:136-140`、`:157-160` |
| 渠道 | `"updates"`，`IMPORTANCE_LOW`，静音无震动；懒创建，语言切换时重建 | `update/UpdateNotification.kt:33`、`:247-271` |
| 进度到通知 | 进度百分比变化触发 `notify`，`setProgress(100, percent, false)`；总长未知用 indeterminate | `update/UpdateNotification.kt:193-221`、`:321-329` |
| 权限门禁 | Android 13+ 未授权/通知总开关关闭/渠道关闭时跳过；应用内仅提示引导 | `update/UpdateNotification.kt:162-185`、`ui/update/UpdatePrompt.kt:793-808` |
| 非前台服务通知 | 仅 `NotificationManager.notify`；无 `ForegroundInfo`/`setForeground` | `update/UpdateNotification.kt:219`、`update/UpdateWorkers.kt:98-121` |
| 冷进程首同步 | 初始状态无 spec 时 `cancelInternal`，先清掉残留通知 | `update/UpdateNotification.kt:202-214` |

### 事实 4：现有 WorkManager 使用情况

**结论**：update 包有两个 Worker，均为唯一任务：周期检查用 `ExistingPeriodicWorkPolicy.UPDATE`；下载用 `ExistingWorkPolicy.REPLACE`（有取消在跑任务风险）；无 `KEEP`、无前台/加急配置、无 `setForeground`。范围外另有 `RecordingLibraryImportWorker`（recording 包），不在本次审计。

| 任务 | Worker | 唯一名 / 策略 | 约束与参数 | 证据 |
|---|---|---|---|---|
| 周期检查 | `UpdateCheckWorker` | `update_periodic_check` / `ExistingPeriodicWorkPolicy.UPDATE` | 6 小时周期、首次延迟 15 分钟、`NetworkType.CONNECTED` | `update/UpdateWorkers.kt:26-48`、`:74-93` |
| 下载 | `UpdateDownloadWorker` | `update_pending_download` / `ExistingWorkPolicy.REPLACE` | 默认 `UNMETERED`，手动移动网络为 `CONNECTED`；输入数据 `require_unmetered`；指数退避 10 分钟；Worker 内最多重试 3 次 | `update/UpdateWorkers.kt:50-69`、`:95-121` |
| 依赖 | `androidx.work:work-runtime-ktx` | 版本 `2.12.0` | `app/build.gradle.kts:190`、`gradle/libs.versions.toml:19` |
| Manifest | 无更新前台服务/权限声明 | 仅通用 `FOREGROUND_SERVICE` + 播放/录屏类型；无 `FOREGROUND_SERVICE_DATA_SYNC` | `AndroidManifest.xml:77-86` |
| 调度入口 | Application 启动时注册周期任务；前台恢复触发检查 | `OneFrameApplication.kt:66`、`update/UpdateManager.kt:1115-1135` | — |

### 事实 5：W0 基座要为更新提供什么

**结论**：W0 不承接 A6 的 Worker/下载器业务（归 W3）；W0 需要提供统一提示通道、通知渠道/权限基础设施、统一进度组件与可滑动关闭的弹层基座。

| W0 基座能力 | 当前问题 | 提供内容 | 对应问题 |
|---|---|---|---|
| 统一全局提示通道 | 更新横幅自建 `Surface`、自算路由顶栏偏移、`tween` 动画 | `AppStatusBanner`（安全区、滑动关闭、spring 动效、TV/键盘焦点归还） | U-15 |
| 可滑动关闭弹层/对话框 | 更新就绪与忽略确认都是模态 `AppAlertDialog` | 可下滑关闭的底部弹层/对话框基座，支持焦点归还 | U-14 |
| 统一通知渠道与权限基础设施 | `updates` 渠道懒创建；通知权限 helper 与系统设置跳转自建 | 共享渠道注册（进度 LOW / 完成 DEFAULT）、`rememberNotificationPermission`、跳转系统通知设置 helper | U-10、U-16 |
| 统一进度展示组件 | 横幅与设置卡各写一套 `AppLinearProgress` + 百分比 + 语义 | `AppDownloadProgress`（进度条+百分比+读屏语义+等宽数字） | U-17 |
| 统一动效/触觉 token | 横幅使用 `tween`，无 spring；无滑动关闭 | 复用 `MotionSpring`/手势 token | U-14、U-15 |
| 非 W0 职责 | Worker、前台服务、断点续传、校验、状态恢复 | 归 W3 全局机制；发布摘要资产由 W5 配合 | U-01～U-13 |

---

## 2. 问题清单

> 严重度：P0 直接阻断 A6；P1 明显削弱 A6 可靠性；P2 次级/基座/文档。

| 编号 | 严重度 | 问题现象 | 实现位置 | 根因 | 建议修法 | 归属 |
|---|---|---|---|---|---|---|
| U-01 | P0 | 取消或约束丢失时临时文件被删，断点续传失效 | `update/UpdateDownloader.kt:67`、`:80-83` | `CancellationException` 兜底无条件删 `tempFile` 与 `targetFile`；最终失败也删临时文件 | 区分取消来源：系统/约束/协程取消保留临时文件；仅用户显式取消、包校验失败、无法续传时删除。为 Downloader 增加 `abort(userInitiated)`；Worker 被停止时不删临时文件；下次 Worker 按字节续传 | W3 |
| U-02 | P0 | 下载 Worker 未以前台服务运行，长下载/锁屏退后台可能被系统截断 | `update/UpdateWorkers.kt:98-121`、`AndroidManifest.xml:77-86`、`update/UpdateNotification.kt:219` | 普通 `CoroutineWorker` 无 `setForeground`/`setExpedited`；Manifest 缺 `FOREGROUND_SERVICE_DATA_SYNC`；进度通知与 Worker 生命周期无关 | 覆盖 `getForegroundInfo`，`doWork` 首行 `setForeground(...)`（dataSync 类型），随进度更新；用户触发的入队加 `setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)`；Manifest 增 `FOREGROUND_SERVICE_DATA_SYNC`；捕获后台启动前台服务受限异常并优雅退化 | W3 |
| U-03 | P0 | 进程被杀后下载/等待/失败状态与通知不恢复，通知先被清掉再等重新探测 | `update/UpdateManager.kt:86-87`、`:157-160`、`:181-209`、`:284-366`、`update/UpdateNotification.kt:202-214` | 下载状态、目标版本、进度只在内存 `StateFlow`；`loadInitialState` 不加载下载态；通知首次 `sync(null)` 直接 cancel | 持久化下载快照（version/tag/apkUrl/totalBytes/downloadedBytes/state/requireUnmetered），关键节点 `commit`；初始化融合 SharedPreferences、`updates/download-*.tmp` 与 `WorkManager.getWorkInfosForUniqueWork` 恢复状态与进度；首同步不得无条件取消活跃/失败/就绪通知；由 Worker 的 `setForeground` 统一驱动进行中通知 | W3 |
| U-04 | P1 | 完成校验缺整包 SHA-256，安装前也不复验 | `update/UpdateDownloader.kt:272-327`、`update/UpdateVerification.kt:33-42`、`update/UpdateInstallPolicy.kt:20-28`、`docs/release.md:10` | 只用签名证书摘要与包名/版本判定；发布契约没有 APK 摘要资产；安装路径仅校验文件存在与目录边界 | 发布脚本发布 `app-release.apk.sha256`（或 GitHub 资产 digest）；`ReleaseInfo` 带 `expectedSha256`；下载完成后流式计算整包 SHA-256 比对，新增 `CHECKSUM_MISMATCH` 错误与中英资源；安装前重跑包名/版本/签名/摘要校验 | W3（W5 配合发布脚本与文档） |
| U-05 | P1 | 临时文件已完整但尚未校验时被杀，续传收到 416 后被删并从头重下 | `update/UpdateDownloader.kt:156-160` | 416 一律当成“本地超出服务器资源”，未读取 `Content-Range: bytes */total` 判断本地已完整 | 416 时解析总长：若等于本地长度，直接进入 `validateDownloadedApk` 并改名；否则才删除重下。续传额外携带 `If-Range`/ETag 元数据 | W3 |
| U-06 | P0 | 重复入队用 REPLACE 会取消在跑下载；冷启动探测窗口有竞态 | `update/UpdateWorkers.kt:60-64`、`update/UpdateManager.kt:259`、`:477`、`:509`、`:777` | 唯一任务策略 `ExistingWorkPolicy.REPLACE`；网络回调/手动检查/通知重试在 Worker 尚未把 `downloading` 写为 true 时可再次入队并替换正在运行的 Worker | 默认改 `ExistingWorkPolicy.KEEP`；入队前用 `WorkManager.getWorkInfosForUniqueWork` 判断 ENQUEUED/RUNNING；网络要求变化时先取消再入队且保留临时文件；Worker 输入数据带目标版本保证幂等 | W3 |
| U-07 | P1 | 远程 release tag 直接拼临时/目标文件名，存在路径穿越与非法文件名风险 | `update/UpdateDownloader.kt:44-45`、`update/GitHubReleaseSource.kt:61-72`、`domain/AppVersion.kt:12` | `versionName` 来自 URL 解码后的 tag，仅去 `v/V` 前缀；拼文件名前未做字符白名单或目录边界校验 | 用 `[A-Za-z0-9._-]` 清洗，或 `SHA-256(tag).take(16)` 作为文件名；写盘前后都调用 `UpdateVerification.isPathInsideUpdatesDir`；含 `/`、`..`、空白等字符的 tag 直接拒绝 | W3 |
| U-08 | P1 | Worker 每次重试/恢复都先探测最新 Release，探测失败就阻断续传，目标信息未持久化 | `update/UpdateManager.kt:813-822`、`:527-539`、`update/UpdateWorkers.kt:106` | `backgroundDownloadLocked` 先 `probeLatestLocked` 再下载；目标 URL 只在内存；网络失败返回 RETRY 前不会使用已有临时文件 | 检查阶段把 `DownloadTarget(version,tag,apkUrl,size)` 持久化并放入 Worker 输入数据；Worker 优先直接按目标续传，无目标或版本变更才探测；探测失败不删除临时文件 | W3 |
| U-09 | P2 | 进度回调和通知更新过密，高速下载时高频 notify/重组 | `update/UpdateDownloader.kt:428-437`、`update/UpdateManager.kt:853-863`、`update/UpdateNotification.kt:193-221` | `shouldReportProgress` 用“100ms 或 64KB”取或；通知 spec 含精确百分比，每次状态变化都 notify | 改为“百分比变化 ≥1% 或间隔 ≥500ms”；未知总长用字节阈值；通知仅在整数百分比或阶段变化时发送；Worker `setForeground` 同频更新 | W3 |
| U-10 | P2 | 通知渠道懒创建且单一 `IMPORTANCE_LOW`，完成提醒无提示；未授权时无系统层进度 | `update/UpdateNotification.kt:162-185`、`:208-214`、`:247-271`、`:273-361` | 渠道在首次实际 notify 时才创建；下载进度与完成/失败共用低重要性渠道；权限未授权直接跳过 | Application 启动时预建渠道；拆分“下载进度 LOW 静音”与“完成/失败 DEFAULT”两个渠道；权限未授权时下载继续并在应用内提示；后续接入 W0 共享渠道注册 | W3 |
| U-11 | P1 | 就绪状态用 `apply` 异步写盘，刚下载完进程瞬杀可能丢就绪记录；无下载元数据持久化 | `update/UpdateManager.kt:866-873`、`:284-366` | 关键状态写盘不等待落盘；下载进度/目标字节只存在内存（与 U-03 同源） | 就绪版本/路径与目标快照改用 `commit` 后再让 Worker 返回 `success`；统一由一份原子快照管理下载与就绪状态 | W3 |
| U-12 | P1 | 整个下载期间持有互斥锁，检查 Worker/前台检查被长时间阻塞 | `update/UpdateManager.kt:527-539`、`:605-608`、`:722-807` | `backgroundDownload` 在 `mutex.withLock` 内执行完整网络下载与内部重试 `delay`；`checkInternal` 也用同一互斥锁 | 互斥锁只保护状态切换与持久化；网络 IO 与重试等待移出锁外；检查发现存在活跃下载时直接读 WorkManager/快照返回 | W3 |
| U-13 | P2 | 续传未带 `If-Range`/ETag，服务端资源变更时会拼接出损坏文件 | `update/UpdateDownloader.kt:113-115`、`:168-178` | 只用本地长度做偏移，没有保存服务端校验器 | 首次下载保存 `ETag`/`Last-Modified` 到 metadata；续传带 `If-Range`；资源变更返回 200 时全量重写；仍保留签名校验兜底 | W3 |
| U-14 | P1 | 更新就绪与忽略确认都是模态 `AppAlertDialog`，不支持滑动关闭、非底部弹层 | `ui/update/UpdatePrompt.kt:167-336`、`:284-335` | 更新 UI 早于 W0 新规范；直接使用旧对话框组合 | W0 提供可下滑关闭的底部弹层/对话框基座；W3 将就绪提示与忽略确认迁移过去，保留焦点归还与可访问性语义 | W0 |
| U-15 | P1 | 全局更新横幅自建 `Surface`、`tween` 动画并按路由硬算顶栏偏移，未复用统一提示通道 | `ui/update/UpdatePrompt.kt:345-377`、`:434-474`、`:481-554`、`:742-878` | 横幅布局与路由顶栏强耦合；动效为 `tween` 而非统一 spring；仅点击关闭按钮无滑动关闭 | W0 抽出 `AppStatusBanner`/全局提示通道（安全区、滑动关闭、spring、TV 焦点）；宿主用布局 slot 承载横幅，删除路由偏移纯规则 | W0 |
| U-16 | P2 | 通知权限状态与系统设置跳转逻辑在更新 UI 自建，与播放通知引导重复 | `ui/update/UpdatePrompt.kt:596-635`、`:380-385`、`:893-898`、`:1013-1032` | 更新与播放各自维护权限检查与跳转实现 | W0 提供共享通知权限状态、打开系统通知设置 helper 与权限引导组件；更新与播放统一调用 | W0 |
| U-17 | P2 | 下载进度展示在横幅与设置卡各写一套，语义与样式重复 | `ui/update/UpdatePrompt.kt:863-876`、`:1033-1055` | 两处重复组合 `AppLinearProgress` + 百分比 + `semantics` | W0 提供统一 `AppDownloadProgress`（进度条、百分比、等宽数字、读屏语义），横幅与设置卡复用 | W0 |
| U-18 | P2 | 文档与实现漂移：周期检查写 15 分钟实际 6 小时；发布契约未含摘要要求 | `docs/release.md:13`、`docs/release.md:10`、`update/UpdateWorkers.kt:28-41` | 文档未随 6 小时周期与 A6 契约更新 | W5 更新 `docs/release.md`：周期为 6 小时（首次延迟 15 分钟）；补充 A6 后台续传/通知/校验契约与 APK 摘要资产说明 | W5 |

---

## 3. 统计

### 3.1 按归属工作流

| 工作流 | 数量 | 编号 |
|---|---|---|
| W0 设计基座 | 4 | U-14、U-15、U-16、U-17 |
| W3 全局机制 | 13 | U-01～U-13 |
| W5 集成与验收 | 1 | U-18 |
| **合计** | **18** | — |

### 3.2 按严重度

| 严重度 | 数量 | 编号 |
|---|---|---|
| P0 | 4 | U-01、U-02、U-03、U-06 |
| P1 | 9 | U-04、U-05、U-07、U-08、U-10、U-11、U-12、U-14、U-15 |
| P2 | 5 | U-09、U-13、U-16、U-17、U-18 |

---

## 4. 建议的 A6 目标恢复路径（W3 实施顺序）

1. 检查发现新版本时持久化 `DownloadTarget`（版本、tag、URL、大小），再入队唯一下载任务。
2. 下载任务改为 `ExistingWorkPolicy.KEEP`，输入数据携带目标版本；用户触发可用 `setExpedited`。
3. `UpdateDownloadWorker.doWork` 调用 `setForeground(ForegroundInfo)`，使用 dataSync 前台服务类型，通知随进度更新。
4. `UpdateDownloader` 保留临时文件：取消/约束丢失/Worker 重试均不删除；416 且本地已完整时直接校验。
5. 完成校验：字节完整 + 整包 SHA-256（发布摘要）+ 包名/版本 + 签名证书一致；写就绪快照用 `commit`。
6. 进程重启恢复：读取持久化快照 + 临时文件长度 + WorkManager 状态，先恢复 UI 与通知，再由 Worker 续传。
7. 安装前在 `UpdateInstallCoordinator` 复验摘要与包信息。
