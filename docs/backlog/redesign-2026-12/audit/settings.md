# 设计审计：设置 / 关于 / 隐藏媒体（只读）

- 分支：`redesign/w0-foundation`
- 审计范围：`ui/settings/`、`ui/about/`、`ui/hidden/`、设置数据存储（`domain/AppSettings.kt`、`data/AppSettingsRepository.kt`、`data/AppPreferences.kt`）
- 依据：`docs/backlog/redesign-2026-12/00-brief.md` 第 1 节设计方向、第 2 节 A/B/E
- 方法：静态代码阅读，未修改源码，未运行 gradle 构建/测试
- 字阶基准（`ui/theme/Type.kt`）：`titleMedium` 17sp SemiBold、`titleSmall` 15sp SemiBold、`labelLarge` 14sp SemiBold、`bodyMedium` 14sp Normal、`bodySmall` 13sp Normal、`labelMedium` 12sp Medium、`labelSmall` 11sp Medium

## 一、问题统计

| 归属工作流 | 数量 | 编号 |
|---|---:|---|
| W0 设计基座 | 13 | S-01、S-02、S-03、S-04、S-05、S-06、S-08、S-09、S-12、S-13、S-18、S-19、S-25 |
| W3 设置 / 关于 / 隐藏 | 11 | S-07、S-10、S-11、S-14、S-15、S-16、S-17、S-22、S-23、S-24、S-26 |
| W1 播放器 | 2 | S-20、S-21 |
| W5 集成与验收 | 0 | — |
| **合计** | **26** | — |

## 二、问题清单

### 字号层级与排版

| 编号 | 问题现象 | 实现位置 | 根因 | 建议修法 | 归属工作流 |
|---|---|---|---|---|---|
| S-01 | 设置概览分组标题比卡片内条目小 5sp 且更浅，层级倒挂 | `SettingsOverviewPage.kt:139-144`（分组标题 `labelMedium` 12sp Medium `textTertiary`）对比 `SettingsComponents.kt:180-184`（条目标题 `titleMedium` 17sp SemiBold `textPrimary`）；预览同源 `SettingsOverviewContent.kt:294-299` | 概览分组借用 `labelMedium`，条目借用 `titleMedium`，没有独立的「分组标题」字阶 | W0 定义字阶层级 token（建议：分组标题 13sp Medium `textSecondary`、条目标题 15sp Medium/SemiBold `textPrimary`、说明 13sp Normal `textTertiary`）；分组标题与条目统一从该 token 取值 | W0 |
| S-02 | 「媒体轨道语言」分组标题与「首选音轨语言/首选字幕语言」条目同字号、同字重、同颜色（B2 点名实例） | `SettingsLibraryPage.kt:98-100` `SettingsGroupHeading`（`SettingsComponents.kt:398-405`：`titleMedium` 17sp SemiBold `textPrimary` + heading）对比 `SettingsLibraryPage.kt:102-107` 与 `:111-116` → `SettingsComponents.kt:906` → `SettingLabel`（`SettingsComponents.kt:381-385`：`titleMedium` 17sp SemiBold `textPrimary`） | `SettingsGroupHeading` 与 `SettingLabel` 使用同一 `titleMedium/textPrimary`，仅靠 divider 区分 | W0 拆分 `GroupHeading` 与 `SettingLabel` 两套 token：组标题降为 13sp Medium `textSecondary`（或编号+大写），条目标题保持 15–17sp；W3 重新套用 | W0 |
| S-03 | 「播放手势」分组标题与其下四个 `SwitchRow` 子项标题完全同级 | `PlayerGestureSettingsSection.kt:33-36`（`SettingLabel` → `titleMedium` 17sp SemiBold `textPrimary`）对比同文件 `:38-64` 的 `SwitchRow` → `SettingsComponents.kt:958-962`（`titleMedium` 17sp SemiBold `textPrimary`） | `SwitchRow` 标题与区块标题共用 `titleMedium`；同卡内 `SettingsGesturesPage.kt:44-113` 还叠了「双击快进/快退步长」同字号标题 | W0 将 `SwitchRow` 行标题定为 15sp Medium、组标题定为 13sp Medium；W3 手势页按新 token 重排并补分组间距 | W0 |
| S-04 | 字幕页 5 个区块标题全部为 `titleMedium` 17sp SemiBold `textPrimary`，「实时预览」与 4 个选项组无主次 | `SettingsSubtitlesPage.kt:43`（`SubtitlePreviewSection.kt:79-84` `titleMedium` 17sp SemiBold `textPrimary`）、`:51-54`、`:89-92`、`SubtitlePositionSection.kt:37-40`、`SubtitleColorSection.kt:37-40` | 所有区段复用 `SettingLabel`/相同 `titleMedium`，没有「组标题 / 子项标题」两级 | W0 提供「组标题 + 子项」双 token；W3 把「实时预览」作为页面级标题，4 个选项组降为子项标题 | W0 |
| S-05 | 关于/帮助页标题体系独立：帮助条目标题 15sp、隐私组标题 15sp、许可组件名 14sp Normal，与设置页 17sp SemiBold 不一致 | `SettingsHelpSection.kt:95-99`（`titleSmall` 15sp SemiBold `textPrimary`）、`AboutScreen.kt:659-663`（`titleSmall` 15sp SemiBold）、`AboutScreen.kt:508-513`（`bodyMedium` 14sp Normal `textPrimary`）、`AboutScreen.kt:396-400`（`titleSmall`） | 各页面自行挑选 Material 角色，未映射到统一语义层级组件 | W0 建立共享 `SettingsSectionTitle / ItemTitle / DescriptionText` 语义组件；W3 将关于页与帮助页迁移到同一套 token | W0 |
| S-06 | 选项芯片标签 12sp 反而小于其上方说明文字 13sp，主操作标签弱于说明 | `ChoiceChip.kt:67-74`（`labelMedium` 12sp Medium）对比 `SettingsComponents.kt:388-392`（`bodySmall` 13sp Normal `textTertiary`）；主题卡/图标卡名称同样 `labelMedium`（`SettingsThemeSection.kt:253-261`、`SettingsComponents.kt:731-739`） | 芯片文本沿用 M3 `labelMedium`，说明沿用 `bodySmall`，未对齐设计建议 11/13/15/17/22/28 | W0 将可选项标签提升到 13sp Medium 或 15sp；说明文字保持 13sp Normal `textTertiary`；选中态 13sp Medium | W0 |
| S-07 | 字幕页四组选项塞进单张 `SettingsCard`，组间仅 `Spacer(Spacing.s12)`、无分隔线与分组标题，视觉粘连 | `SettingsSubtitlesPage.kt:42-126`（`:49`、`:82`、`:87`、`:120` 均只有 s12 Spacer，无 `HorizontalDivider`/`SettingsGroupHeading`） | 为减少卡片数量把所有字幕设置合并为一张卡，但未补组标题与分隔 | W3 按新设计方向：每个逻辑组独立块或弱底色分组，组间使用统一 `AppSpacing.blockGap`，组标题用 13sp token；不再靠 12dp Spacer 区分 | W3 |

### 设计语言、动效、控件外观

| 编号 | 问题现象 | 实现位置 | 根因 | 建议修法 | 归属工作流 |
|---|---|---|---|---|---|
| S-08 | 设置页静态卡片普遍带 1dp 描边，并混用 Material3 `Switch`、`AlertDialog`、`TopAppBar`，与「不用 M3 观感、静态容器不描边」方向冲突 | `SettingsComponents.kt:363-376` → `AppCardContainer.kt:31-43`（`BorderStroke(CardBorderWidth, borderSubtle)`）；`SettingsComponents.kt:971-975`（M3 `Switch`）；`AppAlertDialog.kt:127-221`（M3 `AlertDialog`）；`AppTopBar.kt`（M3 `TopAppBar`） | W0 前设计基座仍以 M3 组件与描边卡片为默认 | W0 提供 `SurfaceLevel`（background / subtle / raised，无描边）+ 仅可交互对象用发丝描边；自绘开关（或统一控件 token）；对话框/顶栏改用项目组件 | W0 |
| S-09 | 页面转场与选中态仍用 tween 交叉淡入淡出，未统一为 spring 短动效 | `SettingsScreen.kt:535-559`（`AnimatedContent` 的 `fadeIn/fadeOut + slideIn/slideOut` 全为 `tween(...)`，时长 140–220ms）；`SettingsComponents.kt:453-470`（选中描边 `animateColorAsState/animateDpAsState(tween)`）；`Motion.kt:59-62` 仅一个 `MotionSpring.Smooth` | 动效 token 以 tween 为主，spring 仅用于面包屑滚动 | W0 增加 `MotionSpring` 三档（120–220ms 等效刚度/阻尼）与页面转场统一 spec；同一元素状态变化只改属性（如进度条展开）不用双元素交叉淡入；W3 替换设置/关于/隐藏页转场与选中描边 | W0 |

### 长按说明与提示可关闭（A1/A3）

| 编号 | 问题现象 | 实现位置 | 根因 | 建议修法 | 归属工作流 |
|---|---|---|---|---|---|
| S-10 | 设置概览搜索框的清除图标按钮只有 `contentDescription`，无长按/悬停说明 | `SettingsOverviewPage.kt:204-217`（`AppFocusIconButton` 未传 `tooltip`，仅内部 `Icon` 有 `contentDescription`） | 使用方漏传 `tooltip`；`AppFocusIconButton` 支持但非必填 | W3 传入 `tooltip = stringResource(R.string.settings_search_clear)`；W0 将 `tooltip` 改为必填或门禁扫描缺省即失败（A1） | W3 |
| S-11 | 隐藏媒体搜索框清除图标按钮无长按说明 | `HiddenMediaScreen.kt:631-644`（`AppFocusIconButton` 未传 `tooltip`） | 同上 | W3 传入 `tooltip = stringResource(R.string.hidden_search_clear)`；归属 W0 门禁 | W3 |
| S-12 | 顶栏返回图标按钮无长按说明（影响设置二级页、关于页、隐藏媒体页全部入口） | `AppTopBar.kt:113-126`（`AppFocusIconButton` 仅 `contentDescription = backDescription`，无 `tooltip`） | 共享组件未接入 `AppTooltip` | W0 `AppTopBar` 给返回按钮传 `tooltip = backDescription`；并纳入 A1 覆盖率门禁 | W0 |
| S-13 | Snackbar 关闭图标按钮无长按说明，且 Snackbar 未开启滑动关闭/关闭按钮（调用处全部未传 `withDismissAction`） | `AppSnackbarHost.kt:56-64`（`AppFocusIconButton` 无 `tooltip`）；调用点：`SettingsCacheSection.kt:82`、`SettingsResetSection.kt:90`、`SettingsBackupSection.kt:220`、`SettingsMissingMediaSection.kt:171/179`、`HiddenMediaScreen.kt:148/157`、`AboutScreen.kt:229/237/427`；Material3 `SnackbarHost` 默认无左右/上滑手势 | A3 要求的可滑动关闭与 A1 的工具提示未在统一宿主实现 | W0 重写 `AppSnackbarHost`：支持左右滑动关闭、默认 `withDismissAction = true`、关闭按钮传 `tooltip`；所有提示可随时关闭不阻塞 | W0 |

### 破坏性操作可逆（A2）

| 编号 | 问题现象 | 实现位置 | 根因 | 建议修法 | 归属工作流 |
|---|---|---|---|---|---|
| S-14 | 「恢复默认设置」确认后直接清空全部 `app_settings`，无快照、无撤销，提示仅普通 Snackbar | `SettingsResetViewModel.kt:70-86`（`resetSettings()`）；`AppSettingsRepository.kt:123-134`（`resetToDefaults()` 直接 `clear().commit()`，无备份）；`SettingsResetSection.kt:87-92`（仅 `showSnackbar(event.message)`）；`strings_settings.xml:341` 明示不可撤销 | 无全局撤销基础设施；重置直接清空偏好文件 | W0 提供通用「设置事务快照 + 撤销 Snackbar」能力（内存快照存 `AppSettings` 或在 reset 前 `snapshot()`）；W3 `confirmReset` 先保存快照，成功 Snackbar 带「撤销」，撤销时经 `applyBackup(snapshot)` 真正恢复并校验返回值 | W3 |
| S-15 | 「清除缓存」一键立即删除缩略图与进度预览缓存，无确认、无撤销 | `SettingsCacheSection.kt:123-138`（`onClear` 直连）；`SettingsCacheViewModel.kt:154-192`（`clearCache()` 立即 `clearCaches()` 后仅发普通消息 Snackbar） | 缓存被当作可丢弃数据，未按 A2 接入撤销 | W0/W3 方案二选一：① W0 提供软删除临时目录，W3 清除时先移入待回收目录，Snackbar 带「撤销」在超时前移回；② 若产品认定缓存可再生不提供撤销，需在 brief 中申请豁免并改成轻量确认 | W3 |
| S-16 | 「清理失效媒体」批量移除媒体库条目仅弹确认框，移除后无撤销 | `SettingsMissingMediaSection.kt:225-231`（`onConfirmRemove`）→ `SettingsMissingMediaViewModel.kt:113-145`（`removeMediaByIds`）；结果仅 `Snackbar`（`SettingsMissingMediaSection.kt:175-180`）；确认弹窗仅计数与提示（`:305-378`） | 未保存被移除条目快照；`MediaRepository.restoreMediaItems` 已存在但未接线 | W0 统一撤销 Snackbar；W3 移除前保存 `ids` 快照（或记录 `removeMediaByIds` 返回的移除条目），成功后带「撤销」调用 `MediaRepository.restoreMediaItems` 真正恢复 | W3 |
| S-17 | 导入设置/媒体库备份会整体覆盖当前设置与媒体库状态，不可撤销 | `SettingsBackupSection.kt:326-436`（`BackupImportConfirmDialog` 与确认回调）；`AppSettingsRepository.kt:72-120`（`applyBackup` 直接覆盖）；`strings_settings.xml:311-326` 文案写明不可撤销 | 导入前未做当前状态快照 | W0 提供撤销快照通道；W3 导入前保存 `repository.snapshot()`（媒体库保存受影响条目快照），成功 Snackbar 提供「撤销」恢复；弹窗改为可下滑底部弹层且保留不可逆提示 | W3 |
| S-18 | 设置/隐藏页 4 处确认弹窗全部为不可下滑关闭的 Material3 `AlertDialog`（强制居中弹窗） | `SettingsResetSection.kt:146-194`（`AppAlertDialog`）、`SettingsMissingMediaSection.kt:330-377`、`SettingsBackupSection.kt:380-435`、`HiddenMediaScreen.kt:184-236` | 统一使用 M3 `AlertDialog`，A3 要求优先可下滑关闭的底部弹层且不阻塞 | W0 提供 `AppConfirmSheet`（`ModalBottomSheet` + drag-to-dismiss + 返回键/遮罩可关）；W3 四处替换为底部确认层，破坏性操作保留取消优先与明确后果 | W0 |

### 触觉反馈（A4）

| 编号 | 问题现象 | 实现位置 | 根因 | 建议修法 | 归属工作流 |
|---|---|---|---|---|---|
| S-19 | 设置/关于/隐藏页所有可点击控件均无触觉反馈；`AppHaptics` 仅在播放器使用；触觉开关文案也只描述播放手势 | 共享控件：`SettingsComponents.kt:943-952`（`SwitchRow` `toggleable`）、`ChoiceChip.kt:189-205`、`AppFocusIconButton.kt:53-59`、`AppClickableSurface.kt:52-62`、`AppButtons.kt:74-80/154-160`、`AppTextButton.kt:74-79`、`SettingsThemeSection.kt:235-241`、`SettingsComponents.kt:710-715`（卡片 selectable）；`AppHaptics.kt:15-30` 仅被 `PlayerHaptics.kt:19` 调用；文案 `strings_settings.xml:135-136` | W0 组件层未接入统一触觉；开关仍定义在播放器手势分组 | W0 在统一可点击组件基座接入 `AppHaptics`（普通点击 light / 选择切换 confirm / 主操作 confirm / 破坏操作 warning + 长按），读取 `hapticsEnabled` 并遵循系统触觉设置；W3 将「触觉反馈」开关迁至通用交互区并改写说明为全应用触觉 | W0 |

### 设置项归属与播放设置迁移（B1/B3）

| 编号 | 问题现象 | 实现位置 | 根因 | 建议修法 | 归属工作流 |
|---|---|---|---|---|---|
| S-20 | 「倍速生效范围」同时存在于软件设置「播放」页与播放器倍速弹层，两处写同一存储 key | 软件设置：`SettingsPlaybackPage.kt:64-147`（key `speed-scope-card`，ChoiceChip 回写 `actions.onSpeedScopeSelect`）；播放器：`SpeedSheets.kt:125-173`（同一标题 `settings_speed_scope_title` 与同一组 ChoiceChip）；接线：`SettingsScreen.kt:285` / `PlayerScreen.kt:1046` → `AppSettingsRepository.kt:142` | 历史功能在设置页与播放器弹层各自实现一套入口 | W1：删除 `SettingsPlaybackPage.kt:64-147` 卡片；清理 `SettingsScreenModels.kt:64`、`SettingsScreen.kt:285`、`SettingsPlaybackPage.kt:37` 与 `SettingsComponents.kt:106/145` 对 `shouldStackSpeedScopeChips` 的依赖（抽为 W0 布局阈值）；播放器侧保留 `SpeedSheets.kt` 现有入口，或迁入 `PlayerSettingsSheetContent` 的「画面与播放」卡（`PlayerSettingsSheet.kt:152-205`，需在 `PlayerSheets.kt:332+` 与 `PlayerSheetsBinding.kt:164-190` 补 props）；`settings_speed_scope_*` 资源保留给播放器复用 | W1 |
| S-21 | 播放相关设置散落在软件设置 4 个页面（播放/手势/媒体库/字幕）与隐私卡，未收敛到播放设置 | `SettingsPlaybackPage.kt:50-227`（方向、自动下一集、常驻标题、亮屏、后台播放、自动画中画、通知）；`SettingsGesturesPage.kt:46-111`（双击步长、3 个手势开关、触觉）；`SettingsLibraryPage.kt:102-116/121-150/155-176`（首选语言、续播回退、长按倍速档位、A-B 循环、无痕播放）；`SettingsSubtitlesPage.kt:42-125`（字幕大小/位置/背景/颜色） | 设置页按「外观 / 播放 / 手势 / 字幕 / 媒体库」拆页并保留历史合并痕迹（A-B 开关夹在「高级隐私」卡中） | W1/W3：按事实 2 清单逐项迁入播放设置面板；软件设置只保留通用交互项（触觉、语言）、系统权限（通知）与需要独立长页的字幕样式（若拍板保留独立页）；W3 负责设置页信息架构与导航收敛，W1 负责播放面板承接控件 | W1 |

### 布局挤压与主题设置

| 编号 | 问题现象 | 实现位置 | 根因 | 建议修法 | 归属工作流 |
|---|---|---|---|---|---|
| S-22 | 外观页主题模式三段固定 `Row + weight(1f)` 等宽芯片，窄屏/大字号不换行也不等高 | `SettingsThemeSection.kt:130-158`（`Row` 内三个 `ChoiceChip` 各 `weight(1f)`；`ChoiceChip` 文本 `labelMedium` 最多 3 行） | 固定横向三等分，未接入其它选项组共用的 `FlowRow`/阈值降列策略 | W3 改为 `FlowRow` 或引入与 `doubleTapStepColumns` 同源的宽度/字号阈值，大字号或窄宽降为两列/单列并占满宽度 | W3 |
| S-23 | 媒体库统计四项固定两列 `Row`，数值 `maxLines = 2` 省略，大字号/大数值易截断 | `SettingsLibraryStatsSection.kt:78-114`（两行固定 `Row` + `weight(1f)`）、`:208-220`（值 `maxLines = 2, Ellipsis`） | 固定两列未按字体倍率/可用宽度降为单列 | W3 参照 `SettingsComponents.kt:142-149` 增加列数规则：字体倍率 ≥1.3× 或可用宽 <阈值时降单列并取消省略；数值使用 `tabular()` 允许自然换行 | W3 |
| S-24 | 应用图标样式常规字号固定三列，仅按字号倍率降单列、不按可用宽度判断，320dp 窄屏偏挤 | `SettingsComponents.kt:135-136`（`appIconStyleGridColumns` 只看 `fontScale`）、`:644-660`（三张卡 `weight(1f)` 横排） | 列数决策未读取可用宽度 | W3 在 `AppIconStyleSection` 外包 `BoxWithConstraints`，结合宽度与字号决策 3/2/1 列，与 `themePickerColumns` 一致 | W3 |
| S-25 | 主题设置以 9 套整包色板呈现，强调色与主题 1:1 强耦合，无独立强调色选择，且纯黑 AMOLED 只是深色主题之一而非模式 | `AppSettings.kt:10-53`（9 个 `AppThemeId`）、`:172-174`（只存 `themeId`/`followSystemTheme`）；`SettingsThemeSection.kt:68-81`（浅色 4 套/深色 5 套）、`:95-117`（仅跟随系统/浅色/深色三模式）；强调色固定在 `ui/theme/Color.kt:66/90/114/138/162/186/210/234/576`，`toPalette` 映射 `Color.kt:588-597`；无 accent 存储键与 setter | 主题模型把明暗、色相、强调色打包成九个主题枚举；`followSystemTheme` 只做浅深配对 | W0 收敛为「模式（跟随系统/浅色/深色/纯黑）+ ≤4 个精选强调色」正交模型：新增 `ThemeMode` 与 `AccentKey` 存储键（保留旧 `theme_id` 迁移映射，`SettingsCodec.parseThemeId` 兜底）；重做 `Theme.kt` 色板派生；W3 外观页改为模式四段 + 强调色选择 + 纯黑模式入口 | W0 |
| S-26 | 跟随系统模式下点击任意主题卡会静默关闭「跟随系统」，用户不知已退出跟随模式 | `SettingsAppearancePage.kt:61-73`（`onThemeSelect` 时若 `settings.followSystemTheme` 先调 `actions.onFollowSystemThemeChange(false)` 再 `onThemeSelect`） | 主题网格与模式选择共享同一状态，选择主题的隐含副作用未在 UI 提示 | W3 选择主题前给出内联说明或改为「主题族 + 明暗模式」交互，让「跟随系统」选择变为显式切换项；若保留隐含行为则切换后显示状态提示 | W3 |

## 三、必须确认的事实

### 事实 1：「倍速生效范围」定义位置、存储 key、读取方与迁移改动

**结论**：UI 定义在软件设置播放页 `SettingsPlaybackPage.kt:64-147`，同时在播放器倍速弹层 `SpeedSheets.kt:125-173` 重复实现；存储 key 是 `speed_scope`（`AppSettingsRepository.kt:491`），模型字段 `AppSettings.speedScope`（`AppSettings.kt:175`，默认 `REMEMBER_GLOBALLY`）；读取方遍布播放器、后台连播、桌面挂件、设置页与备份编解码。

**定义与存储证据**

| 项 | 文件:行 |
|---|---|
| 软件设置 UI（待移出） | `ui/settings/SettingsPlaybackPage.kt:64-147`（`SettingLabel` 73-84，ChoiceChip 96-143） |
| 播放器重复 UI | `ui/player/SpeedSheets.kt:125-173`（`PlayerSheetSectionTitle` 复用 `settings_speed_scope_title`，ChoiceChip 141-171） |
| 存储 key | `data/AppSettingsRepository.kt:491` `KEY_SPEED_SCOPE = "speed_scope"` |
| 写入 | `data/AppSettingsRepository.kt:406-412`（`update`）、`:142`（`setSpeedScope`） |
| 读取 | `data/AppSettingsRepository.kt:248` |
| 解析/编码 | `domain/AppSettings.kt:274-278`（`parseSpeedScope`） |
| 领域模型与默认值 | `domain/AppSettings.kt:175`（`speedScope`）、`domain/SpeedScopePolicy.kt:16-19` |
| 设置动作接线 | `ui/settings/SettingsScreenModels.kt:64`、`ui/settings/SettingsScreen.kt:285` |
| 播放器接线 | `ui/player/PlayerScreen.kt:1046`（`onSpeedScopeChange = settingsRepository::setSpeedScope`）、`ui/player/PlayerSheetsBinding.kt:71`（`speedScope = { settings.speedScope }`）、`ui/player/PlayerSheets.kt:132-155` |
| 备份 | `domain/AppSettingsBackup.kt:84-85`（导出）、`:195-198`（导入）、`:306-307`（构造）、`:341-344`（`speedScopeKey`） |

**读取方清单（文件:行）**

| 读取方 | 用途 |
|---|---|
| `ui/player/PlayerScreen.kt:278` | 新媒体初始倍速 `SpeedScopePolicy.speedForNewMedia(settings.speedScope, settings.rememberedSpeed)` |
| `ui/player/PlayerViewModel.kt:1104-1106` | 队列切集准备下一项初始倍速 |
| `ui/player/PlayerScreenActions.kt:214` | `shouldPersistSelectedSpeed` 决定是否写回 `rememberedSpeed` |
| `ui/player/PlayerScreenActions.kt:413-414` | 下一项初始倍速 |
| `ui/player/PlayerSheetsBinding.kt:71` | 向倍速弹层传当前 `speedScope` |
| `ui/player/PlayerSheets.kt:143-148` | 倍速弹层顶部作用域标签 |
| `ui/player/SpeedSheets.kt:137-168` | 作用域 ChoiceChip 选中态与切换回调 |
| `ui/player/PlayerBackgroundPlaybackController.kt:198-199` | 后台自动连播下一项初始倍速 |
| `widget/ContinueWatchingWidgetProvider.kt:353` | 桌面挂件续播初始倍速 |
| `ui/settings/SettingsPlaybackPage.kt:75/111/134` | 软件设置页作用域选项展示与切换 |
| `data/AppSettingsRepository.kt:76/248/406-412` | 备份应用/读取/写回 |
| `domain/AppSettingsBackup.kt:84/195/306/341` | 设置备份编解码 |
| `domain/SpeedScopePolicy.kt:16-19` | 作用域判定规则 |

**移到播放界面需要改的地方**

1. `ui/settings/SettingsPlaybackPage.kt:64-147` 删除 `speed-scope-card` 项；同步清理 `SpeedApplyScope`（行 34）、`shouldStackSpeedScopeChips`（行 37）及不再使用的布局 import。
2. `ui/settings/SettingsScreenModels.kt:64` 删除 `onSpeedScopeSelect`；`ui/settings/SettingsScreen.kt:285` 删除对应接线。
3. `ui/settings/SettingsComponents.kt:106/145` 的 `doubleTapStepColumns` 借用 `ui.player.shouldStackSpeedScopeChips`，需抽成 W0 共享布局阈值或本地规则，避免设置组件反向依赖播放器包。
4. 播放器侧：`SpeedSheets.kt:125-173` 已存在同一控制；若 B1 要求放进「播放设置」弹层，则需在 `PlayerSettingsSheetContent`（`PlayerSettingsSheet.kt:148-205`）新增作用域项，并给 `PlayerSettingsSheetHost`（`PlayerSheets.kt:332+`）与 `PlayerSheetsBinding.kt:164-190` 增加 `speedScope/onSpeedScopeChange` 参数（数据源 `settings.speedScope`、写入 `settingsRepository.setSpeedScope`）。
5. `settings_speed_scope_*` 字符串被播放器复用（`SpeedSheets.kt:125/137-138`），不可删除；`SettingsOverview.kt` 的播放入口搜索关键词含「倍速 倍速生效范围」（`strings_settings.xml:32`），按迁移后入口保留或改写。
6. 对应单测/UI 测试与预览（不在本次只读审计范围）需在 W1 同步更新。

### 事实 2：软件设置中全部「播放相关」设置项

**结论**：软件设置里播放相关项共 17 组，只有「倍速生效范围」与播放器弹层完全重复；其余为播放行为/手势/轨道/字幕设置散落在软件设置 4 个页面，播放器播放设置面板没有入口（B3 需要收敛）。

| 设置项 | 软件设置位置（文件:行） | 存储 key（定义处） | 播放界面现状 | 处置建议 |
|---|---|---|---|---|
| 倍速生效范围 | `SettingsPlaybackPage.kt:64-147` | `speed_scope`（`AppSettingsRepository.kt:491`） | **重复**：`SpeedSheets.kt:125-173` | W1 删软件设置项，只留播放 |
| 播放器屏幕方向 | `SettingsPlaybackPage.kt:50-63` → `PlayerOrientationSection.kt:44-70` | `player_orientation`（`AppSettings.kt:260`） | 无 | 迁入播放设置（或随播放页重排） |
| 播完自动下一集 | `SettingsPlaybackPage.kt:150-155` | `auto_play_next`（`AppSettings.kt:248`） | 无 | 迁入播放设置 |
| 常驻显示标题与进度条 | `SettingsPlaybackPage.kt:157-162` | `persistent_player_chrome`（`AppSettings.kt:249`） | 无 | 迁入播放设置 |
| 视频播放时保持亮屏 | `SettingsPlaybackPage.kt:167-172` | `keep_screen_on_video`（`AppSettingsRepository.kt:494`） | 无 | 迁入播放设置 |
| 息屏 / 切后台继续播放 | `SettingsPlaybackPage.kt:174-179` | `background_playback`（`AppSettingsRepository.kt:495`） | 无 | 迁入播放设置 |
| 离开视频时自动画中画 | `SettingsPlaybackPage.kt:181-186` | `auto_pip_enabled`（`AppSettings.kt:247`） | 无 | 迁入播放设置 |
| 播放与更新通知权限 | `SettingsPlaybackPage.kt:189-227` | 系统权限，无自存 key | 播放器通知权限弹窗另有引导（`ui/player/PlayerNotificationPermission.kt`） | 系统权限保留；文案拆分为「播放通知」与「更新通知」或留系统页 |
| 双击快进 / 快退步长 | `SettingsGesturesPage.kt:46-98` | `double_tap_step_ms`（`AppSettingsRepository.kt:493`） | 无 | 迁入播放设置（手势区） |
| 横向滑动调进度 / 双击快进快退 / 长按临时倍速（开关键） | `SettingsGesturesPage.kt:102-111` → `PlayerGestureSettingsSection.kt:38-64` | `gesture_*`（`AppSettings.kt:241-243`） | 无 | 迁入播放设置（手势区） |
| 长按画面临时倍速（档位） | `SettingsLibraryPage.kt:147-150` → `LongPressInfoRow`（`SettingsComponents.kt:409-449`） | `long_press_speed`（`AppSettingsRepository.kt:496`） | 无 | 与手势开关键同组迁入播放设置 |
| 续播回退 | `SettingsLibraryPage.kt:121-143` | `resume_rewind_seconds`（`AppSettingsRepository.kt:500`） | 无 | 迁入播放设置 |
| 首选音轨语言 / 首选字幕语言 | `SettingsLibraryPage.kt:102-116` → `LanguagePreferenceSection`（`SettingsComponents.kt:900-934`） | `preferred_audio_language` / `preferred_subtitle_language`（`AppSettingsRepository.kt:498-499`） | 播放音轨弹层有手动选轨，无首选偏好 | 播放轨道偏好，建议迁入播放设置或保留媒体库语言分组（W1 拍板） |
| A-B 循环开关 | `SettingsLibraryPage.kt:155-160`（混在「高级隐私」卡） | `ab_repeat_enabled`（`AppSettings.kt:250`） | 播放设置弹层内已有 A-B 控制区（`PlayerSettingsSheet.kt:424-436`，受该开关控制显示） | 迁入播放设置，开关与 A-B 控制同处 |
| 无痕播放 | `SettingsLibraryPage.kt:162-167` | `incognito_playback`（`AppSettings.kt:246`） | 播放顶栏有无痕徽标与关闭弹窗，无开关 | 播放行为开关，建议迁入播放设置或保留隐私组（W1 拍板） |
| 字幕大小 / 位置 / 背景 / 文字颜色 | `SettingsSubtitlesPage.kt:42-125` | `subtitle_*`（`AppSettings.kt:252-255`） | 播放字幕弹层只有轨道/编码/偏移，无样式项（`TrackSelectionSheet.kt`） | 播放呈现相关；按 B3 应归播放设置或作为独立「字幕」页保留（需拍板） |
| 触觉反馈 | `SettingsGesturesPage.kt:102-111` → `PlayerGestureSettingsSection.kt:59-64` | `haptics_enabled`（`AppSettings.kt:244`） | 无（仅播放手势触发，A4 后应全局） | 迁至通用交互区并由 W0 全组件接入触觉 |

> 说明：「仅离线模式」属于更新/网络（`SettingsLibraryPage.kt:169-174`），不列为播放项；均衡器与应用内音量仅在播放器音量弹层，无软件设置重复。

### 事实 3：字号层级事故实例（≥3 个）

**结论**：范围内容易定位 5 处层级事故，根因是 `SettingLabel`、`SettingsGroupHeading`、`SwitchRow` 全用 `titleMedium` 17sp SemiBold `textPrimary`，而概览分组又退回 `labelMedium` 12sp Medium `textTertiary`，选项标签 12sp 低于说明 13sp。

| 实例 | 位置（文件:行） | 当前实际样式与颜色 | 问题 |
|---|---|---|---|
| 1. 媒体库 → 媒体轨道语言（B2 点名） | 分组标题 `SettingsLibraryPage.kt:98-100` → `SettingsComponents.kt:398-405`；子项 `SettingsLibraryPage.kt:102-107`（及 `:111-116`）→ `SettingsComponents.kt:906` → `SettingsComponents.kt:381-385` | 两者均 `MaterialTheme.typography.titleMedium`（17sp SemiBold）+ `appColors.textPrimary` + `heading()` | 分组标题与条目标题字号/字重/颜色完全一致 |
| 2. 手势卡「播放手势」与四个子项 | `PlayerGestureSettingsSection.kt:33-36`（`SettingLabel`）对比 `:38-64`（`SwitchRow` → `SettingsComponents.kt:958-962`） | 两者均 `titleMedium` 17sp SemiBold + `textPrimary` | 同一卡片内组标题与子行标题完全一致 |
| 3. 字幕页 5 个区块 | `SettingsSubtitlesPage.kt:43` → `SubtitlePreviewSection.kt:79-84`；`:51-54`；`:89-92`；`SubtitlePositionSection.kt:37-40`；`SubtitleColorSection.kt:37-40` | 全部 `MaterialTheme.typography.titleMedium`（17sp SemiBold）+ `appColors.textPrimary` + `heading()` | 「实时预览」与 4 个选项组同级，无主次 |
| 4. 设置概览分组倒挂 | 分组 `SettingsOverviewPage.kt:139-144`（预览 `SettingsOverviewContent.kt:294-299`）对比条目 `SettingsComponents.kt:180-184` | 分组 `labelMedium` 12sp Medium `textTertiary`；条目 `titleMedium` 17sp SemiBold `textPrimary` | 分组标题比条目小 5sp 且更浅，层级倒挂 |
| 5. 选项标签小于说明 | `ChoiceChip.kt:67-74`（含设置页所有 ChoiceChip）对比 `SettingsComponents.kt:388-392`；主题/图标卡名 `SettingsThemeSection.kt:253-261`、`SettingsComponents.kt:731-739` | 选项标签 `labelMedium` 12sp Medium；说明文字 `bodySmall` 13sp Normal `textTertiary` | 可选项主标签比说明文字小，主次颠倒 |

补充：`SettingsHelpSection.kt:95-99` 与 `AboutScreen.kt:659-663` 使用 `titleSmall` 15sp SemiBold，`AboutScreen.kt:508-513` 使用 `bodyMedium` 14sp Normal，与设置页 `titleMedium` 17sp SemiBold 不同源。

### 事实 4：主题设置现状（供 W0 主题收敛参考）

**结论**：共 9 套整包主题（浅色 4 套 + 深色 5 套），通过「跟随系统 / 浅色 / 深色」三模式 + 同明暗侧主题网格选择；强调色写死在每套色板里，与主题 1:1 绑定，无独立强调色选择，纯黑 AMOLED 只是深色主题之一。

| 项 | 现状与证据（文件:行） |
|---|---|
| 主题枚举（9 套） | `domain/AppSettings.kt:10-20`：`ZINC_LIGHT`、`ZINC_DARK`、`PAPER_CINNABAR`、`INK_GILT`、`PINE_PERSIMMON`、`MOON_BAMBOO`、`ROSE_PLUM`、`NIGHT_BERRY`、`AMOLED_BLACK` |
| 明暗分组 | `domain/AppSettings.kt:23-27`（浅色 4：ZINC_LIGHT/PAPER_CINNABAR/MOON_BAMBOO/ROSE_PLUM；深色 5：其余）；浅深配对 `darkCounterpart/lightCounterpart` `:32-46`、`resolveThemeId` `:48` |
| 存储与默认 | `AppSettings.kt:173-174` 默认 `themeId = ZINC_LIGHT`、`followSystemTheme = false`；key `theme_id` / `follow_system_theme` 定义 `AppSettings.kt:239-240`；读写 `AppSettingsRepository.kt:136-138/240-247/404-405`；非法/旧键回落 `SettingsCodec.parseThemeId` `AppSettings.kt:272` |
| 选择交互 | 外观页 `SettingsAppearancePage.kt:15-92`：三段外观模式 `AppearanceModeSection`（`SettingsThemeSection.kt:119-159`，`AppearanceMode` 只有 `SYSTEM/LIGHT/DARK` `:95-100`）；主题网格 `ThemeGrid` `:161-216`，按当前明暗只列同侧主题 `appearanceThemeGridThemes` `:80-81`（列表 :68-78）；选浅/深写配对主题 `appearanceModeTargetThemeId` `:112-117`；点击主题卡时若在跟随系统则先关闭跟随 `SettingsAppearancePage.kt:61-73`；关闭跟随系统时冻结当前有效主题 `SettingsScreen.kt:637-646` |
| 生效解析 | `StartupThemePolicy.kt:12-21`（启动解析）；`MainActivity.kt:939-944`（`effectiveThemeId` → `toPalette()`）；`OneFrameTheme` `ui/theme/Theme.kt:149-164`（`followSystemTheme` 时 `resolveThemeId(systemDark)`） |
| 强调色与主题耦合 | 每套色板固定 `accent`：`ui/theme/Color.kt:66` 锌白 `#18181B`、`:90` 锌夜 `#FAFAFA`、`:114` 宣纸 `#A43320`、`:138` 墨夜 `#D8A25B`、`:162` 松烟 `#E98C60`、`:186` 月白 `#2F6B53`、`:210` 藕粉 `#8E3B5B`、`:234` 夜莓 `#E08A9C`、`:576` 纯黑 `#FAFAFA`；`toPalette` 映射 `Color.kt:588-597`；`AppSettings` 无 accent 字段（`AppSettings.kt:172-206`），`AppSettingsRepository` 无 accent setter（仅 `setTheme` `:136-138`）；主题切换动画包含 accent `Theme.kt:136`；accent 同步派生 M3 `ColorScheme.primary` `Color.kt:649-653` |
| 与设计方向差距 | 设计方向第 7 条要求「跟随系统 / 浅色 / 深色 / 纯黑（AMOLED）」四档模式 + ≤4 个精选强调色且去掉冷蓝色相。现状：无独立纯黑模式（`AppearanceMode` 仅 3 档），9 套主题各自绑定一个强调色（暖/绿/红/粉/金/中性，未见冷蓝），只能整包切换，无法组合「纯黑 + 强调色」 |

## 四、修复优先级建议（给 W0/W3）

1. **W0 先做**：字号语义 token 与共享组件（S-01~S-06）、无描边表面 + 非 M3 控件（S-08）、spring 动效与统一页面转场（S-09）、确认底部弹层（S-18）、统一触觉（S-19）、主题正交模型（S-25）、工具提示门禁（S-12/S-13）。
2. **W3 随基座落地**：重排字幕/手势/媒体库页层级与间距（S-02~S-07）、为恢复默认/缓存/失效媒体/备份导入接撤销快照（S-14~S-17）、修窄屏/大字号布局（S-22~S-24）、补齐页面图标提示（S-10/S-11）。
3. **W1 播放器**：按事实 1 从软件设置删除倍速范围重复入口，并把事实 2 表中播放行为/手势/轨道项迁入播放设置（S-20/S-21），与 W3 协调页面壳层改动。
