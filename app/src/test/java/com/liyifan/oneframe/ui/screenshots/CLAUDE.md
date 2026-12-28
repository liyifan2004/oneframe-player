module: test/ui/screenshots/
level: L2
parent: ../CLAUDE.md
members:
  ScreenshotVersionFixture.kt: 截图版本号夹具（SCREENSHOT_CURRENT_VERSION_NAME 固定为 0.0.0，pinUpdateManagerVersion 经反射固定 UpdateManager 当前版本，供关于页与软件更新页 golden 使用，避免发版漂移）
  PageBaselineScreenshotTest.kt: Roborazzi + Robolectric B5 页面基线 golden 截图回归（播放历史页与收藏页套真实 RootTabShell 一级页签骨架、隐藏媒体页与导入页直接注入真实状态、标签管理页走真实 TagsRoute/TagsViewModel、关于页走真实 AboutRoute 与 UpdateManager/AppSettingsRepository 且当前版本经 ScreenshotVersionFixture 固定为 0.0.0，各浅色/深色 w400dp 共 12 张，历史页今天/昨天相对日期分组与固定过去日期 2025年11月15日）
  AppearanceDistinctnessTest.kt: 外观区分度门禁（纯 JVM 读取已提交的 400dp 外观矩阵 PNG：含强调色首屏首页的强调色系像素占比 ≥1%、同模式三强调色两两像素差占比 ≥1%、首页与目录网格同强调色三模式两两像素差占比 ≥30%，3 个用例）
  NoThumbnailStore.kt: 截图用缩略图桩（ThumbnailStore 子类，peek 与 load 立即返回 null，不触碰磁盘与 IO 调度），让 golden 恒定截到生成封面而不是加载占位
  QueueSheetScreenshotTest.kt: Roborazzi + Robolectric 队列面板 golden 截图回归（长队列/短队列/空队列 × 浅色/深色 × 竖屏 w400dp 与横屏 w800dp_land 共 12 张；竖屏长队列滚动后渐隐带内含半截行证据浅深 2 张；真实 PlayerQueueSheetHost ModalBottomSheet 宿主浅深 2 张；真实长按拖动三态拿起/拖动中/落下后 × 浅色/深色 × 竖屏 w400dp 共 6 张；均输出 AppSheetShape 仅顶部圆角舞台/宿主）
  PlayerSettingsScreenshotTest.kt: Roborazzi + Robolectric 播放设置面板 golden 截图回归（浅色/深色 × 顶部、常驻进度条所在分区与快退/快进步长分区共 6 张，竖屏 w400dp）
  UndoFeedbackScreenshotTest.kt: Roborazzi + Robolectric B4 撤销提示 golden 截图回归（真实 TagsRoute 删除标签后撤销提示与 HiddenMediaScreen 全部恢复后撤销提示 × 浅色/深色共 4 张，叠加真实 AppNoticeHost 与真实撤销摘要文案）
  UpdateW20ScreenshotTest.kt: Roborazzi + Robolectric W20 更新体验 golden 截图回归（横幅收起后导航栏上方下载进度卡下载中/完成 × 浅深、设置软件更新页内更新不弹提示卡 × 浅深、设置卡等待 Wi-Fi 两动作并排 × 浅深、手动与自动取消文案 × 浅深共 14 张，使用真实 RootTabShell/UpdateSettingsCard/UpdatePromptHost/UpdateStatusBanner，当前版本经 ScreenshotVersionFixture 固定为 0.0.0）
  SettingsOverviewScreenshotTest.kt: Roborazzi + Robolectric 设置概览外观矩阵 golden 截图回归（浅色/深色 × 琥珀/墨绿/莓红共 6 张 w400dp，渲染真实 SettingsOverviewPreviewContent，验证中性入口图标与三组分组结构）
  Q1PressFeedbackScreenshotTest.kt: Q1 交互反馈与可点按语义（G-01–G-04）及验收返工 Roborazzi 证据截图（G-01 底部导航按压浅/深 2 张、G-02 媒体列表按压与长按浅/深 4 张、G-02 带 ⋮ 溢出按钮媒体行按压与长按浅/深 4 张、G-03 播放器底栏五按钮按压浅/深 10 张、G-03 w600dp 与横屏队列按压浅/深各 2 张共 4 张、G-04 可点按文字常态与按压浅/深 4 张，共 28 张 q1_* PNG 到 app/src/test/screenshots）
  PlaybackHistoryScreenshotTest.kt: Roborazzi + Robolectric D1 播放记录详情 golden 截图回归（有记录/空态 × 浅深 4 张、清空播放记录二次确认弹层浅深 2 张、目录更多菜单入口与播放设置媒体信息入口各浅深 2 张，固定 Asia/Shanghai 时区与固定时间戳，共 10 张输出到 app/src/test/screenshots）
  NaturalSortScreenshotTest.kt: Roborazzi + Robolectric F-33 自然排序（数字）golden 截图回归（真实 AppSortMenu 展开态与经 MediaBrowsePolicy.compareMedia(NATURAL_DIGITS) 排序的真实 FolderListContent 列表，浅色/深色 w400dp 共 4 张）
  GoldenScreenshotTest.kt: Roborazzi + Robolectric golden 截图回归测试（含音轨字幕弹层深色 1.0 两态）（@GraphicsMode(NATIVE) 与 robolectric.graphicsMode=NATIVE，固定 AndroidJUnit4 与 sdk 34，RuleChain 前置假设使普通 testDebugUnitTest 跳过；首页、目录网格、设置概览与音频播放页各覆盖浅色与深色默认外观 × 宽度 400/600/840dp × 字体倍率 1.0/1.5，400dp 新增 3 已解析模式 × 3 强调色共 9 套已解析外观矩阵覆盖首页、目录网格、设置外观页与音频播放页（文件名带 mode_accent），搜索页与视频播放控制层 × 三宽度 × 1.0/1.5，音轨与字幕弹层无外挂字幕态与已关联字幕态 × 400dp × 1.0/1.5/2.0 及深色 1.0 两态，目录空态、首页错误态、首页 RTL 各 × 400dp × 1.0/1.5，另覆盖视频页常驻进度条与呼出态各浅色/深色共 4 张，更新横幅下载中/等待网络/可安装三态浅深共 6 张，锁定态低调闭锁图标/展开解锁小控件/解锁后各浅深共 6 张，W18 底栏正常/按压态与图标按钮展示浅深共 6 张，输出 148 张 PNG（含倍速面板浅色与深色各一张、竖屏与横屏全屏各常驻/呼出/锁定浅深 12 张、音量面板含均衡器入口与软件增益浅深 2 张） 到 app/src/test/screenshots；截图用 SearchViewModel 与仓库外部作用域注入共享 TestCoroutineScheduler 的 UnconfinedTestDispatcher，用例结束前等待 viewModelScope 与外部作用域取消完成）
  PlayerChromeFixScreenshotTest.kt: Roborazzi + Robolectric 播放器 chrome 修正四态验收截图（竖屏/横屏 × 呼出/常驻 × 浅色/深色共 8 张，使用真实三段式 chrome 组件渲染并注入屏幕圆角 24dp 覆盖 R9 常驻条内缩 26dp，输出 player_chrome_fix_* PNG 到 app/src/test/screenshots，供 R1–R9 逐像素实测）
  PlayerChromeEvidenceScreenshotTest.kt: Roborazzi + Robolectric 播放器 chrome 验收证据截图（13 张：激活态倍速 2x/定时 15:00/锁定已开三张只用 accent 图标/文字颜色无底色块无描边、常驻 2dp 贴底细条无衬底无描边无端帽在纯白/高亮 #FFE066/暗画面 #0F0E0D/中灰 #5E5953 四背景 × 横屏 w800dp 与竖屏 w400dp 八张（中性灰轨道 + accent 填充）、真实 PlayerVideoBottomControlsLayer 分段底栏渐变遮罩合成帧 30%/85% 两张；另 capture_expanded_controls_light_and_dark 输出展开态浅深 w400dp 两张（超长路径单行省略号 + 定时激活只染图标颜色），输出 player_evidence_* PNG 到 app/src/test/screenshots）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
