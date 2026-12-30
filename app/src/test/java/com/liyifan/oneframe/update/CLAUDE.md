module: test/update/
level: L2
parent: ../../../../../../../../CLAUDE.md
members:
  UpdateCheckFailureTest.kt: Q9 G-28 断网与弱网检查更新行为测试（网络不可达/超时/连接失败/解析异常归类检查失败、manualCheck 立即进入检查中且失败保留旧 lastCheckedAtMs 不落回已是最新版本、GitHubReleaseSource 响应解析对非 3xx/缺 Location/无 tag 地址抛 IOException、检查失败类错误判定矩阵，5 个用例）
  UpdateTestFakes.kt: 下载续传行为测试共享替身：CountingReleaseSource 记录探测次数、FakeHttpTransport/FakeHttpResponse 可注入假响应与请求头、ChunkedBlockingInputStream 写入部分字节后阻塞并响应关闭
  UpdateVerificationTest.kt: 下载地址白名单（HTTPS、github.com、githubusercontent 子域、伪造域名与非法协议）、SHA-256 已知向量与更新目录路径边界测试（7 个用例）
  UpdateManualSkipPolicyTest.kt: 手动检查清除忽略版本、自动检查尊重同版本忽略与新版本清除忽略规则测试（3 个用例）
  UpdatePromptPolicyTest.kt: 更新弹窗可见性、发现新版本提示、下载进度节流、错误类型资源映射与状态字段、Content-Range 解析、全局提示条状态及稍后 24 小时提醒边界测试
  GitHubReleaseSourceTest.kt: GitHub Release 302 Location 纯解析测试（绝对/相对地址、URL 编码标签、查询片段裁剪、无/空 tag 返回 null、资产与发布页地址、tag 规范化，5 个用例）
  UpdatePromptDecisionMatrixTest.kt: 更新提示决策矩阵测试：弹窗可见性全组合、手动检查清除忽略与自动检查保留/清除、发现提示矩阵、全局提示条优先级（离线/就绪挂起/权限缺失/错误/下载/等待 Wi-Fi/检查中/忽略）、就绪+错误优先错误条、重试下载 Wi-Fi 等待判定、无网络/计费/不计费重试动作矩阵、离线模式同步条件、新版本覆盖忽略、就绪/可用忽略判定、安装权限与取消自动下载入口判定、取消自动下载后自动检查按版本跳过与手动检查解除规则及版本/手动全矩阵（15 个用例）
  UpdateDownloaderRulesTest.kt: 下载器纯规则边界测试：进度回调节流时间/字节阈值与累计差值、Content-Range 总长与起始偏移解析合法与异常头、UpdateResumeRules.classifyResponse 的 206 续传起点匹配判定（3 个用例）
  UpdateDownloadSessionRulesTest.kt: 断点续传与文件名纯规则测试：Range/If-Range 请求头构造、206/200/416/412/不一致/未知状态码 Unsupported 响应分类矩阵、期望总长与长度一致性判定、强 ETag 优先/弱 ETag 回退 Last-Modified、进度分数、版本 tag 白名单清洗与确定性 SHA-256 回退名、buildVerifiedDownloadSession 保留最新会话校验子并写 VERIFIED 标记
  UpdateDownloadSessionPersistenceTest.kt: Robolectric 真实 SharedPreferences 行为测试：会话 commit 保存/读取/清空/坏数据、UpdateManager 冷启动从会话+临时文件恢复下载中与进度并补入队续传、无活跃 Worker 时 manualCheck 绕过下载中短路、非法 session apkUrl 清会话回退探测、URL 永久错误清会话与临时文件、缺失临时文件清理过期会话、Worker 会话进行中直接续传不重新探测并带 If-Range、用户取消删除断点而系统停止保留断点、取消清理保留刚写入的 VERIFIED 标记、REPLACE 时旧 Worker 取消新 Worker 沿用新临时长度续传、冷启动不误清进行中下载通知（独立前台 ID）且无会话时清理两个残留通知
  UpdateDownloaderBehaviorTest.kt: Robolectric + 假 HTTP 传输层下载器行为测试：续传 Range/If-Range 追加、200 截断重写与 chunked 不沿用旧会话总长、206 不一致及校验子变化与 416/412 从头重下且只重启一次、416 本地已完整直接完成、超长串包校验失败删除临时文件、已知总长前正常 EOF 抛可重试 IOException 保留断点、重定向缺 Location/非法最终地址断开响应、重定向逐跳保留 Range/If-Range 并重新过白名单、取消保留断点临时文件
  UpdateInstallReverifyAndForegroundTest.kt: Robolectric 安装前复验与前台通知行为测试：标记缺失迁移经包校验失败/长度不一致/APK 包损坏时删除文件回调失败且不拉起安装器、isReadyMarkerValid 纯规则矩阵、createDownloadForegroundInfo 使用独立前台 ID 与 API 29+ dataSync 类型、通知 ID 路由与状态切换清理另一 ID、cancelUpdateNotification 清理两个 ID、前台进度节流规则
  UpdateReadyPackageMigrationTest.kt: Robolectric 旧版就绪包标记迁移测试：无标记旧包经包校验后补写 VERIFIED 标记、有效标记仍重跑包校验、篡改标记拒绝且不迁移、包校验失败不写标记、非新版本或越界路径拒绝、UpdateManager 冷启动迁移保留就绪态不重下与校验失败删除清理
  UpdateInstallPolicyTest.kt: 待安装 APK 校验与检查错误归类测试：缺失/越界/合法 APK 判定、APK versionName 为 null/空串/不一致拒绝与一致放行判定、网络类检查异常可重试与未知异常不重试、未映射异常中文模板主文案与原始 detail 隔离、空消息 detailKind 回落（8 个用例）
  UpdateNotificationTest.kt: 更新下载通知纯规则与结构门禁测试（下载中已知进度/未知总长 indeterminate、等待 Wi-Fi、就绪含安装权限状态、离线保留就绪但隐藏下载、失败/超时保留非 ongoing 重试与关闭通知、非下载/不兼容错误不展示失败通知、取消/离线/已忽略清理、进度百分比舍入夹取与 NaN/无穷、通知权限与开关/渠道关闭准入矩阵、Android 13+ 权限引导规则、失败通知动作与安全权限源码门禁、安装动作 PendingIntent.getActivity 直开 MainActivity 携带 ACTION_INSTALL_READY_UPDATE 并由宿主调用 startInstall 与取消/重试/关闭不可变广播 PendingIntent 源码门禁、取消动作携带目标版本并在接收器 IO 协程等待初始化后取消、UpdateManager 状态流接线及接收器动作源码门禁、中英资源键完备、清单接收器导出关闭）
  UpdateDownloadCancellationTest.kt: 下载取消复位纯规则矩阵（离线/约束丢失回到等待 Wi-Fi/移动下载取消与用户已取消回到空闲均清进度）与 UpdateManager 取消分支复位后非用户取消补入队续传并刷新通知、Worker 透传 requireUnmetered、取消版本 commit 持久化且重启后仍跳过自动检查与网络恢复、冷进程通知取消携带目标版本等待初始化并 join 写盘后再 finish、仅手动/重新下载/新版本/无更新/下载完成清除源码门禁（6 个用例）
  UpdateStartupAsyncTest.kt: 冷启动主线程同步 I/O 源码门禁：UpdateManager 构造期不读偏好/不加载初始状态/不注册网络回调而改为 IO 初始化协程、安装协调器延迟解析更新目录、ThumbnailStore 不在构造期 mkdirs、MainActivity 不读 SharedPreferences 而经 SplashScreen 保活等待 IO 异步预读启动主题（4 个用例）
  UpdateIncompatibleErrorPolicyTest.kt: 安装不兼容错误纯 JVM 测试（签名不匹配等类型矩阵、后台自动下载静默清理下载状态与可用版本不写错误、手动检查/手动更新才展示中性提示、瞬时错误离开界面自动清除而安装权限引导错误保留、UpdateManager 静默与手动分流及 clearTransientError 源码门禁，4 个用例）
  UpdateDownloadRetryPolicyTest.kt: 后台下载重试策略纯规则矩阵（超时/临时网络/408/429/5xx 可重试，HTTP 403/404、URL/重定向校验与包校验永久失败不重试）与 UpdateManager 返回 BackgroundCheckOutcome 且 backgroundDownload 不全程持锁、Worker 仅对 RETRY 返回 Result.retry 且 FAILURE 直接 Result.failure 源码门禁（2 个用例）
  UpdateRound18GateTest.kt: 更新链路验收门禁：下载取消保留断点且仅校验失败删除损坏文件、续传 Range/If-Range 与 206/416/Unsupported 规则接线、下载 execute 后异常断开响应、会话续传不重新探测与检查不阻塞、下载写互斥与完成标记先于就绪键、用户取消标记先于清理、下载中检查不取消下载与系统停止兜底续传、通知接收器 goAsync 与偏好初始化缓存及 Scheduler 不读偏好门禁、前台 dataSync 下载/清单权限服务合并/冷启动通知保护（9 个用例）
  UpdateDownloadOptimizationTest.kt: 国内网络下载优化测试（指数退避 1/2/4/8s 封顶与非法次数防御、CDN 直链失效 400/401/403/404/410 判定矩阵、中断后自动重试按 Range/If-Range 断点续传并仍执行 APK 校验、302 后 release-assets 直链同进程复用、直链 403 回退 github.com 原始地址、直链下载校验失败中止并删临时文件、release-assets 域名白名单与生产仍用 UpdateApkVerifier.validate 源码门禁，7 个用例）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
