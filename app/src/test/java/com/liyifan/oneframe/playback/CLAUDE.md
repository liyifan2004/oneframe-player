module: test/playback/
level: L2
parent: ../../../../../../../../CLAUDE.md
members:
  GainAudioProcessorTest.kt: 软件增益处理器缓冲测试（PCM16/Float 增益放大、1x 大振幅采样原样透传、1.5x/2x 仍软限幅，纯 JVM 不依赖 ExoPlayer）
  PlaybackQueueCommandsTest.kt: MediaSession 队列命令桥测试（未注册安全返回 false、上一首/下一首转发到处理器、只解除匹配处理器、多处理器后进先出与注销回退上一处理器、buildQueueAwarePlayerCommands 按可切性暴露/移除 NEXT/PREVIOUS 及 window 命令、PlaybackSessionLifecycle 广播并隔离监听异常）
  PlaybackBackgroundPolicyTest.kt: 后台暂停纯规则测试（关闭后台播放的后台 STOP 暂停、配置重建与画中画不暂停、后台播放开启不暂停、应用内主动启动外部 Activity 抑制期间不暂停、暂停抑制短窗口过期与一次性消费、单向启动仅抑制 PiP 不抑制暂停、AppInitiatedActivityLaunchState mark/clear 共享状态，8 个用例）
  ExternalSubtitleAttachPolicyTest.kt: 外挂字幕附加目标校验、源修订键与选中决策纯规则测试（mediaId/URI/代际匹配放行、引擎侧省略代际放行、切集 id 变化拒绝、同 id 换网络链接拒绝、代际推进拒绝、当前媒体为空拒绝；externalSubtitleSourceRevisionKey 同配置稳定与 URI/MIME/语言/标签变化换键、无字幕返回 null；外挂轨一次性强制选中/等待轨道出现/已选中/尊重用户关闭字幕或内嵌轨道选择，轨道 id 识别，11 个用例）
  PlaybackServiceCommandAuthTest.kt: 播放服务命令授权与连接信任门禁（私有命令令牌匹配与动作白名单纯规则、未知动作拒绝、Media3 媒体会话可信动作白名单与随机会话 URI 匹配规则、暂停态通知/锁屏媒体键恢复放行与非播放中空 action 拒绝、Media3 空 action 无令牌前台自启纯规则、onStartCommand 在 super 前校验并在未授权时经 shouldStopServiceOnUnauthorizedStart 仅在无已加载媒体且未播放时 stopSelf(startId) 而有效会话忽略不停止并补发 Media3 同 id 静默前台通知完成 5 秒义务并返回 START_NOT_STICKY、所有启动路径包括授权命令与 Media3 自启均显式返回 START_NOT_STICKY 不透传 super 结果、随机 SESSION_ID 与 Media3 自启放行源码门禁、清单 exported=true 且无服务级签名权限并保留 MediaSessionService intent-filter、isTrustedPlaybackController 仅接受可信系统或本应用控制者、onGetSession/onConnect 信任校验与应用内启动统一经 createCommandIntent 注入令牌，9 个用例）
  PlaybackServiceProgressTest.kt: 播放服务兜底进度协程门禁（shouldServicePersistOnTick 仅播放中且满足无观察者/正媒体 id/已知时长/非无痕才落盘、5 秒节流间隔、去除 500ms 轮询与 startProgressObserver 源码门禁、暂停/IDLE/ENDED/销毁取消协程及暂停/seek 保留立即落盘、播放开始取消前台启动看门狗、Media3 自启经 super 后显式返回 START_NOT_STICKY 且不取消进度协程）
  PlaybackServiceSelfStartTest.kt: Media3 前台自启回归门禁（前台播放进行中空 action 无令牌自启通过启动校验、暂停退前台后通知媒体键与自定义通知动作经会话 URI 放行恢复、服务未运行时外部未授权 startForegroundService 保持拒绝、外部未知动作即使播放中也不放行、onStartCommand 媒体会话动作不依赖 isPlaybackOngoing 而自启判定仍要求 isPlaybackOngoing 的源码门禁、未授权 stopSelf 边界及授权命令隔离，4 个用例）
  PlaybackNotificationGateTest.kt: 播放通知结构门禁（buildQueueAwarePlayerCommands 保留播放暂停/进度跳转/快进快退命令并按队列可切性增删上一首/下一首，PlaybackService 创建本地化低重要性静音播放通知渠道并配置 DefaultMediaNotificationProvider 渠道 id/名称与小图标，sessionActivity、媒体上一首/下一首按键转发与队列命令动态刷新、暂停态通知媒体动作不依赖 isPlaybackOngoing 的源码门禁、PlaybackEngine 标题/艺术家/封面元数据及中英渠道文案断言）
  PlaybackEqualizerPolicyTest.kt: 均衡器纯规则与线程纪律测试（毫贝转 dB 向外取整区间、5 段预设/自定义映射到设备段数并夹取毫贝、状态签名去重、PlaybackEngine 均衡器创建与 setBandLevel 必须在专用单线程执行器 off-main 串行执行的源码门禁，4 个用例）
  PlaybackLocalDataSourceTest.kt: 本地播放数据源与外挂字幕替换回归门禁（PlaybackEngine 媒体源工厂必须用 DefaultDataSource.Factory 包装 HTTP 数据源以支持本地 URI，保留网络超时配置；外挂字幕经 replaceMediaItem 与源修订键更新且不在替换路径 setMediaItem+prepare，2 个用例）
  QueueAwarePlaybackPlayerTest.kt: MediaSession 播放器适配器纯 JVM 单测（availableCommands/isCommandAvailable 按处理器可切性增删并保留基础命令、hasNextMediaItem/hasPreviousMediaItem 转发、seekToNext/seekToNextMediaItem/seekToPrevious/seekToPreviousMediaItem 全部转发队列桥且不调用委托人 seek、无处理器安全空操作、buildQueueAwarePlayerCommands 增删边界，5 个用例）
  PlaybackServiceRuleBoundaryTest.kt: 播放服务纯规则边界测试（命令授权空动作/空字符串/空令牌、可信控制器空包名与受信任优先、Media3 空字符串动作自启拒绝、未授权停服与补前台互补矩阵、画中画切换全状态矩阵，3 个用例）
  PlaybackEngineAssemblyGateTest.kt: 播放内核装配与恢复源码门禁（GainAudioProcessor 接入/重试策略/LoadControl 缓冲常量/音频属性/唤醒模式切换、ensurePreparedForPlayback 与 playFromCurrentState 状态恢复及失败日志、prepareAndPlay 媒体 ID/元数据/外挂字幕配置/起播位置/倍速/playWhenReady 顺序，3 个用例）
  PlaybackRound21Test.kt: 第二十一轮验收门禁（画中画切换按 playWhenReady/结束态判定纯规则、QueueAwarePlaybackPlayer hasPreviousMediaItem/seekToPrevious 转发测试、PlaybackMediaButtonReceiver 非导出清单与按键过滤/私有令牌冷启动门禁、PlaybackService 画中画切换与 ACTION_MEDIA_KEY 受控入口源码门禁、MainActivity PiP 监听 playWhenReady/playbackState 与动作构造门禁，5 个用例）
  PlaybackSessionRecorderTest.kt: 播放会话记录状态机单测（拖动跳跃不产生区间且 seek 前已播前缀落库、相邻区间 ≤2 秒合并、拖到结尾只播 1 秒不算播完、尾段 ≥5 秒算播完、连续播放并入上一会话且保留原来源、回头重看或超时新开会话、source 标记、切集结算旧会话并记录新媒体、非正媒体 id 不记录）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
