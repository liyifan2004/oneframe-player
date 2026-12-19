---
meta:
  mode: 只读设计审计（仅播放界面）
  branch: redesign/w0-foundation
  scope: ui/player/* 与 playback/ 中界面呈现相关部分
  source: docs/backlog/redesign-2026-12/00-brief.md
  created: 2026-12-19
---

# 播放界面设计审计

## 0. 统计

- 问题总数：**28**（P-01 ~ P-28）
- 按归属工作流：
  - **W0 设计基座**：5（P-16、P-19、P-20、P-24、P-25）
  - **W1 播放器**：20（P-01~P-15、P-21、P-22、P-23、P-26、P-27）
  - **W3 设置 / 全局机制**：2（P-17、P-18）
  - **W5 集成与验收**：1（P-28）

| 工作流 | 数量 | 编号 |
|---|---:|---|
| W0 基座 | 5 | P-16、P-19、P-20、P-24、P-25 |
| W1 播放器 | 20 | P-01~P-15、P-21、P-22、P-23、P-26、P-27 |
| W3 设置 / 全局机制 | 2 | P-17、P-18 |
| W5 集成 | 1 | P-28 |

## 1. 必须确认的事实

### 事实 1：常驻进度条与完整进度条是否同时显示

**结论：是。两者是两个独立 Composable 同时渲染，没有共享状态，也没有同一元素展开/收回过渡。**

证据：

- 开关来源：`PlayerScreen.kt:997` 传 `persistentChrome = settings.persistentPlayerChrome`。
- 常驻层挂载条件：`PlayerScreenLayout.kt:496-515` 只判断 `isVideo && persistentChrome && !isInPip && !isControlsLocked && !isEnded && error==null`，**不含 `!ui.controlsVisible`**，因此控制层可见时仍渲染 `PersistentChromeHost`。
- 常驻宿主：`PlayerPersistentChrome.kt:45-46` 同时渲染 `PersistentTitleOverlay` 与 `PersistentProgressBar`。
- 标题有隐藏判断：`PlayerPersistentChrome.kt:55` `if (ui.controlsVisible) return`；进度条无任何显隐判断（`PlayerPersistentChrome.kt:96-123`）。
- 常驻进度独立计算：`PlayerPersistentChrome.kt:97-102` 自行用 `ui.displayedPositionMs()/ui.durationMs` 计算 fraction。
- 完整进度条路径：`PlayerScreenLayout.kt:173` `controlsShown = chromeAvailable && (!isVideo || ui.controlsVisible)`；`PlayerScreenLayout.kt:482-493` `PlayerVideoBottomControlsLayer(visible = controlsShown)`；`PlayerScreenControlLayers.kt:239-244` 外层 `AnimatedVisibility`；`PlayerControls.kt:272-288` 内嵌 `LivePlayerSeekBar`（完整 `PlayerSeekBar`）。
- 绘制顺序：底栏层（`PlayerScreenLayout.kt:482`）先绘，常驻层（`PlayerScreenLayout.kt:496`）后绘，后者在上；常驻细条落在底栏底部区域上方，会与完整进度条同屏出现。
- 无共享状态或过渡：两处各自读取进度，常驻条没有 `AnimatedVisibility`，没有展开/收回动画，也没有共享的 seek/scrub 状态。

对应问题：**P-01**。

### 事实 2：播放设置面板的重复项与「倍速生效范围」现状

**重复项（与底栏已有入口）：3 项——定时停止、音轨与字幕、播放队列。**

| 重复项 | 播放设置位置 | 底栏位置 | 跳转链路 |
|---|---|---|---|
| 定时停止 | `PlayerSettingsSheet.kt:168-171`（`SettingsTimerRow`） | `PlayerControls.kt:208-214`（Timer 图标） | 设置行 → `PlayerSheetsBinding.kt:182` → `PlayerScreenActions.kt:595-599` 关设置弹 TIMER 弹层 |
| 音轨与字幕 | `PlayerSettingsSheet.kt:173-178` | `PlayerControls.kt:192-198`（Subtitles 图标） | 设置行 → `PlayerSheetsBinding.kt:183` → `PlayerScreenActions.kt:601-605` 关设置弹 TRACKS 弹层 |
| 播放队列 | `PlayerSettingsSheet.kt:180-185` | `PlayerControls.kt:200-206`（QueueMusic 图标） | 设置行 → `PlayerSheetsBinding.kt:184` → `PlayerScreenActions.kt:607-611` 关设置弹 QUEUE 弹层 |

补充：音频页的目录行（`PlayerAudioLayout.kt:680-708`）也提供「打开所在文件夹」，与设置面板 `PlayerSettingsSheet.kt:196-204` 功能重复（不属于底栏入口）。

**「倍速生效范围」定义与读取现状：**

- 定义：`SpeedApplyScope` 枚举与规则在 `domain/SpeedScopePolicy.kt:10-21`；字段在 `domain/AppSettings.kt:175`；写入/持久化在 `data/AppSettingsRepository.kt:142`（`setSpeedScope`）、`:248`（读取）、`:408-410`（编码），备份在 `domain/AppSettingsBackup.kt:84、195、341-343`。
- 当前 UI 位置有 **两处**：软件设置「播放」页 `ui/settings/SettingsPlaybackPage.kt:73-137`；播放器倍速弹层 `SpeedSheets.kt:125-173`（标签由 `PlayerSheets.kt:143-150` 生成，绑定在 `PlayerSheetsBinding.kt:71-72`，写回在 `PlayerScreen.kt:1046`）。**播放设置面板 `PlayerSettingsSheet.kt` 中当前没有该项。**
- 读取方（驱动播放行为）：
  - `PlayerScreen.kt:278`：新条目初始倍速（`SpeedScopePolicy.speedForNewMedia`）。
  - `PlayerViewModel.kt:1104-1107`：后台/离开播放页队列切集准备倍速。
  - `PlayerScreenActions.kt:214`：`shouldPersistSelectedSpeed` 决定是否写入 `rememberedSpeed`。
  - `PlayerScreenActions.kt:412-415`：后台自动连播准备倍速。
  - `PlayerBackgroundPlaybackController.kt:197-200`：后台自动连播准备倍速。
  - `PlayerSheets.kt:143-150`、`SpeedSheets.kt:143-172`：显示当前作用域标签并回调修改。
  - `ui/settings/SettingsPlaybackPage.kt:112、135`：设置页选择写回。

对应问题：**P-06、P-07、P-08**。

## 2. 问题清单

| 编号 | 类别 | 问题现象 | 实现位置 | 根因 | 建议修法 | 归属工作流 |
|---|---|---|---|---|---|---|
| P-01 | C1 | 开启常驻进度条后，底部细条与单击呼出的完整进度条同时显示，且为两个独立元素。 | `PlayerScreenLayout.kt:496-515`；`PlayerPersistentChrome.kt:45-46、96-123`；`PlayerControls.kt:272-288`；`PlayerScreenControlLayers.kt:239-244` | 常驻层与底栏层是两套组件、两套进度计算，无共享状态和过渡。 | 统一 `PlayerProgressStrip` 单元素；`expanded = controlsShown` 时用 spring 从 `ProgressThinHeight` 展开为完整进度条并显示时间/滑块，隐藏时收回细条；共享 fraction 与 scrub 状态；删除独立 `PersistentProgressBar`。 | W1 |
| P-02 | C1/A5 | 常驻标题与顶栏标题是两套元素，控制层显隐瞬间切换，字号也不同（titleSmall / titleMedium）。 | `PlayerPersistentChrome.kt:55、70-88`；`PlayerTopBarControls.kt:336-352`；`PlayerOverlays.kt:93-98` | 标题实现重复，显隐用两套条件与动画。 | 抽取单一 `PlayerTitleHeader`；常驻态与顶栏态用同一元素 spring 位移+淡入过渡；统一标题/路径字阶。 | W1 |
| P-03 | C2 | 标题区取可重命名的 `item.title`，`relativePath` 为空时回退到目录并丢掉文件名，与「文件名去扩展名 + 完整相对路径」不符。 | `PlayerTopBarControls.kt:91-92、323-353`；`PlayerPersistentChrome.kt:70-88`；`PlayerAudioLayout.kt:663-674`；`data/MediaStoreScanner.kt:157` | 未抽统一标题解析规则，直接复用 `title` 与 `displayDirectory()` 回退。 | 新增统一纯函数：大字 `fileName.substringBeforeLast('.').ifBlank { fileName }`，小字用 `item.relativePath` 完整原值；顶栏/常驻/音频/媒体信息/终态统一调用，移除目录回退。 | W1 |
| P-04 | C3 | 锁定时整屏 0.88 黑遮罩盖住画面，中央解锁按钮与提示胶囊再叠加遮挡。 | `PlayerLockOverlay.kt:176-193`（179 行 `background(scrimDense)`）、`194-243` | 锁定态被实现成全屏模态遮罩。 | 删除全屏 `background(scrimDense)`；保留透明空白区点击捕获；解锁入口改为不挡画面的边缘小按钮；提示改短 HUD/Toast 并自动淡出。 | W1 |
| P-05 | C3 | 竖屏底栏 6 个固定工具单行排列，锁定按钮排最后，窄屏/大字号会被挤压到 48dp 以下。 | `PlayerControls.kt:190-241、299-318、689-691`；`PlayerPlaybackPolicies.kt:621-625` | Row 非权重子项按剩余宽度测量，无换行或「更多」收纳，末项吸收溢出。 | 锁定入口移到顶栏或独立固定 48dp 槽；低频入口收进「更多」或改 FlowRow；按钮固定 `size(48.dp)` 并加 360dp/200% 字体回归测试。 | W1 |
| P-06 | C4 | 播放设置点亮度/定时/音轨/队列会关闭设置再打开另一层底部弹层，形成二级弹页。 | `PlayerSettingsSheet.kt:160-185`；`PlayerSheetsBinding.kt:181-184`；`PlayerScreenActions.kt:589-610`；`PlayerScreenState.kt:264-270` | 设置行复用独立弹层路由，没有内联展开。 | 删除 `switchSheetAfterCurrentCloses` 二级跳转；设置面板内用可展开区块内联亮度滑杆、定时选项、倍速作用域等；音轨/队列若保留改为同层分段或只留底栏入口。 | W1 |
| P-07 | C5 | 播放设置与底栏重复：音轨与字幕、播放队列、定时停止三项同时存在。 | `PlayerSettingsSheet.kt:168-185`；`PlayerControls.kt:192-214` | 设置面板照搬底栏入口，未做减法。 | 从播放设置删除三行；设置面板只留底栏没有的项；取舍理由写进 `docs/design-system.md`。 | W1 |
| P-08 | B1 | 「倍速生效范围」在系统设置页和倍速弹层各有一处，播放设置面板反而没有。 | `ui/settings/SettingsPlaybackPage.kt:73-137`；`SpeedSheets.kt:125-173`；`PlayerSheets.kt:143-150`；`PlayerSheetsBinding.kt:71-72` | B1 迁移未完成，旧入口未移除。 | 在 `PlayerSettingsSheetContent` 增加作用域分段/单选行绑定 `settings.speedScope` 与 `setSpeedScope`；删除 SpeedSheet 作用域芯片与系统设置页该项（W3 配合）。 | W1 |
| P-09 | C5/C6 | 播放设置单层长滚动混放显示设置、重复入口、标签目录、录制/截图/逐帧/分享、媒体信息、A-B、全局设置，重点不突出。 | `PlayerSettingsSheet.kt:148-205、238-363、365-448` | 未按频率分层，按存量功能全部铺开。 | 重排为「播放设置」主区 +「媒体操作」折叠区 + A-B 独立入口；删除重复入口与「全局设置」行；低频工具默认收起。 | W1 |
| P-10 | C6/B2 | 分区标题与条目字号层级扁平：部分同为 14sp，播放设置区标题 14sp 与行标题 16sp 只差 2sp。 | `PlayerSettingsSheet.kt:453-462` vs `612-617`；`TrackSelectionSheet.kt:197、236、555-559`；`BrightnessTimerSheets.kt:475-484` | 直接用 M3 typography，没有播放器语义字阶 token。 | W0 落地 11/13/15/17/22/28 字阶 token 与 `SheetSectionTitle`/`RowTitle`/`Option` 组件；W1 全量替换。 | W1 |
| P-11 | C4/C6 | 设置行尾部控件不统一：普通行 value+ChevronRight，比例行旋转 90° 箭头，信息行用 Info 图标触发折叠。 | `PlayerSettingsSheet.kt:405-410、534-541、632-639` | 各行自行实现尾部 affordance。 | 抽取统一 `PlayerSettingsRow` trailing slot：导航统一 ChevronRight；展开统一可旋转 ChevronDown；开关/分段/滑杆内联；信息行也用统一展开箭头。 | W1 |
| P-12 | 图标语义 | Play/Pause 图标在中心按钮表示动作，在 HUD 表示状态（播放中 HUD 显示 PlayArrow，中心按钮显示 Pause），同一图标两个相反含义。 | `PlayerGestureHost.kt:92-103`；`PlayerScreenKeyboardActions.kt:29-43`；`PlayerCenterControls.kt:215-221` | HUD 直接复用控制图标，未定义状态/动作语义。 | 统一 HUD 图标语义（建议按动作语义：播放中显示 Pause 动作图标；或使用状态专用图形）；集中封装 `PlayerHud` 构造。 | W1 |
| P-13 | 图标语义 | 音频页底栏仍用 Subtitles 图标且文案「音轨与字幕」，但音频弹层隐藏字幕节。 | `PlayerControls.kt:192-198`；`TrackSelectionSheet.kt:171-173` | 音视频共用同一底栏入口。 | 按 `mediaType` 切换图标（音频用 MusicNote/AudioLines）与文案（音轨 / 音轨与字幕），tooltip 同步。 | W1 |
| P-14 | 图标语义 | 一图标多义：Share 同时表示「分享时间点/分享文件」，ArrowBack 同时是「返回」与「上一帧」。 | `PlayerSettingsSheet.kt:261-270、297-315`；`QueueMediaInfoSection.kt:257-263、271、287`；`PlayerTopBarControls.kt:314` | 图标未绑定动作语义，随手复用。 | Share 仅用于文件/链接分享，时间点用 Clock/Link 或合并为单一分享菜单；上一帧改用 StepBackward 专用图标，返回保留 ArrowBack。 | W1 |
| P-15 | A1 | 4 个图标按钮未传 `tooltip`，长按无说明：解锁按钮、锁徽标、倍速 ±、自定义定时 ±。 | `PlayerLockOverlay.kt:202-223、245-278`；`SpeedSheets.kt:286-301`；`BrightnessTimerSheets.kt:421-437`；`ui/components/AppFocusIconButton.kt:66-69` | tooltip 为可选参数被遗漏，A1 门禁未落地。 | 全部补齐 `tooltip`/`tooltipDescription`；W0 增加图标按钮说明覆盖率自动门禁。 | W1 |
| P-16 | A3 | 播放页 7 处 `AppAlertDialog` 为居中模态，不能上滑/左右滑动关闭。 | `PlayerOverlays.kt:181-235`；`PlayerStateViews.kt:468-540`；`PlayerScreenRecording.kt:271-319`；`PlayerNotificationPermission.kt:395-461、553-605`；`PlayerRoute.kt:242-344` | 基座只有不可滑动关闭的居中对话框。 | W0 提供可滑动关闭的底部弹层/对话框组件替代 `AppAlertDialog`；W1 迁移播放页提示与确认，保留必要确认但可滑走。 | W0 |
| P-17 | A3 | 通知权限说明在播放意图后自动居中弹出并打断播放；录屏通知缺失也弹模态框。 | `PlayerNotificationPermission.kt:300-358、320-338、494-535、553-605、395-461` | 权限引导采用强制弹窗而不是非阻塞提示。 | 改为可滑走的一次性底部卡片或顶部提示条，用户主动点选后再请求权限；录屏通知提示改非阻塞横幅。 | W3 |
| P-18 | A2 | 「从媒体库移除」确认后直接移除并退出播放页，无撤销；外挂字幕/歌词移除立即生效且无撤销。 | `PlayerStateViews.kt:456-540`；`PlayerOverlayLayers.kt:247-285`；`PlayerScreen.kt:427-430`；`TrackSelectionSheet.kt:299-303、446-450`；`PlayerLyrics.kt:407-424`；`PlayerExternalSubtitle.kt:571-593` | 破坏性操作未接入软删除/撤销通道。 | 接入 W3 撤销 Snackbar + 恢复快照：媒体移除去改为软删可恢复；字幕/歌词移除后经 Snackbar 撤销恢复关联并重挂载；复用队列移除撤销模式。 | W3 |
| P-19 | A4 | 除播放暂停、双击/长按、进度条外，底栏工具、设置行、队列行、音轨行、定时行、目录行点击均无分档触觉；播放暂停用 `TextHandleMove`。 | `PlayerControls.kt:334-354、433-440、466-473、682-688`；`PlayerSettingsSheet.kt:388-394、501-507、596-601`；`QueueItemRow.kt:77-83`；`TrackSelectionSheet.kt:544-550`；`BrightnessTimerSheets.kt:317-323、451-464`；`PlayerAudioLayout.kt:683-689`；`PlayerHaptics.kt:14-28` | 触觉只接入少数手势路径，没有统一 clickable/selectable 封装。 | W0 定义普通点击/选择切换/主操作/破坏操作四档触觉并封装进 `AppFocusIconButton` 与点击容器；W1 替换播放页全部交互入口。 | W0 |
| P-20 | A5 | 显隐全部用 tween+Emphasized；中心控制组与 HUD 使用 scaleIn/scaleOut（0.92/0.9）；没有统一 spring 参数。 | `PlayerScreenControlLayers.kt:212-221`；`PlayerOverlays.kt:96-97、254-260`；`PlayerVideoSurfaceLayer.kt:88-89`；`PlayerTopBarControls.kt:126-130`；`PlayerRoute.kt:135-138`；`PlayerScreenLayout.kt:418-419` | 动效参数散落在调用点，缺 W0 motion token。 | W0 定义统一 spring token 与显隐/位移淡入/状态过渡 spec；W1 替换 tween 与 scale，移除夸张缩放。 | W0 |
| P-21 | 布局 | `PlayerHudPill` 没有最大宽度/行数约束，长文件名或录屏结果可能横向溢出。 | `PlayerHudViews.kt:59-108、112-141` | Row wrap content 未考虑屏幕宽度。 | HUD 容器限制为屏宽减两侧边距；Text 加 `maxLines=2`、`overflow=Ellipsis`、居中；长按横幅同样约束。 | W1 |
| P-22 | 层级/频率 | 音量弹层把低频 5 段均衡器常驻在音量滑杆下，高频音量调节变成长滚动。 | `VolumeSheets.kt:199-231、233-372`；`SpeedSheets.kt:125-173` | 高频与低频操作未分层。 | 音量弹层只留滑杆 + 常用预设 + 完成；均衡器移到设置面板高级折叠区或音量弹层内折叠入口。 | W1 |
| P-23 | 层级/交互 | 底栏 A-B 徽标点击直接打开整个设置面板，A-B 控件埋在媒体信息之后，需要滚动寻找。 | `PlayerScreenControlLayers.kt:161-164`；`PlayerControls.kt:460-491`；`PlayerSettingsSheet.kt:424-436` | A-B 缺直达入口与置顶分组。 | 点击 A-B 徽标弹出轻量 A-B 面板或内联快捷条；若保留在设置面板则置于顶部。 | W1 |
| P-24 | 设计方向 | 播放器直接使用 Material3 原语（ModalBottomSheet/DragHandle、Slider、Switch、Divider、Surface 卡片与彩色圆形图标）。 | `PlayerSheets.kt:80-90`；`SpeedSheets.kt:106-116、207-221`；`VolumeSheets.kt:267-281`；`PlayerStateViews.kt:123-161`；`PlayerSettingsSheet.kt:466-476` | W0 基座组件未替换，播放器沿用 M3 观感。 | W0 落地非 M3 的 AppSheet/AppSlider/AppSwitch/AppDialog/AppCard 与中性色 token；W1 全量迁移并移除直接 M3 调用。 | W0 |
| P-25 | 图标统一 | 图标尺寸档位杂乱（底栏 16/18、顶栏 24、中心 20/24/32、设置 18/20、HUD 18/20、空态 28/48）。 | `PlayerControls.kt:352、447、481、698`；`PlayerTopBarControls.kt:255、273、292、317`；`PlayerCenterControls.kt:80、122、223`；`PlayerSettingsSheet.kt:409、515、538、609、637、687`；`PlayerHudViews.kt:78、129`；`PlayerAudioLayout.kt:737` | 无图标尺寸 token，各处手写 dp。 | W0 定型图标尺寸档（24 默认 / 20 次级 / 16 行内）并加 lint；W1 按档替换。 | W0 |
| P-26 | C6 | 同一语义使用不同控件：二选一作用域用 ChoiceChip、随机播放用 FilterToggleChip、均衡器用 Switch、画面比例用下拉。 | `SpeedSheets.kt:140-172`；`QueueSheet.kt:136-140`；`VolumeSheets.kt:267-281`；`PlayerSettingsSheet.kt:479-577` | 无分段/开关/下拉组件选型规范。 | W0 明确二值互斥用 SegmentedControl、独立开关用 Switch、多预设用 Chip、少量选项用下拉；W1 按规范替换。 | W1 |
| P-27 | C5/层级 | 媒体信息折叠行用 `item.title` 作标题并以 Info 图标触发，展开内容又重复显示文件名/相对路径，与顶栏标题重复。 | `PlayerSettingsSheet.kt:366-421`；`QueueMediaInfoSection.kt:119-165` | 信息区未去重，标题语义与展开提示不匹配。 | 折叠行标题改固定「媒体信息详情」并用统一展开箭头；去掉与顶栏重复的文件名/路径，或仅在展开后显示一次。 | W1 |
| P-28 | A5/验收 | 页面级 `@Preview` 只有 4 个代表态，缺常驻标题/进度、锁定、音频、各弹层、HUD、窄屏/大字号，视觉回归无法提前发现。 | `PlayerPreviews.kt:46-140` | 预览样本未覆盖新状态与关键尺寸。 | 在 `PlayerPreviews.kt` 补齐上述状态与 360dp/200% 字体样本并接入视觉检查门禁；W5 走查逐项验收。 | W5 |
