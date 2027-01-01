---
meta:
  mode: Q20 音量面板交互改造（A-20 音量改 AppRuler、A-21 均衡器开关统一、A-23 均衡器频段滑杆统一）交付说明（含 PR #94 两层视觉验收返工）
  branch: redesign/q20-volume-panel
  created: 2027-01-01
---

# Q20 音量面板交互改造交付说明

依据：`docs/backlog/redesign-2026-12/20-p0-interaction-batch.md` 第 0/2/3 节与 `q16-settings-audit-interaction-forms.md` 第 4.2 节 A-20/A-21/A-23。只改音量面板、均衡器频段滑杆与共享刻度尺/滑杆组件及证据/断言；不改音量值、软件增益、持久化与均衡器预设归属；无衬底/描边/外框/端帽换可见性，无实心激活底块，未放宽既有断言或 `design-adoption-audit` 基线数字。

## 0. PR #94 视觉验收返工（阻断 3 项 + 应修 4 项）

### 阻断 3 项

| 项 | 返工前问题 | 返工后实现 | 新实测 / 断言 |
|---|---|---|---|
| 阻断一：0 dB 中心刻度线失效 | 刻度线 1dp×10dp 画在已播轨道之上且短于 16dp 滑块直径：0 dB 时被滑块完全遮住（可见 0 像素）；>0 dB 时压在 accent 已播轨道上对比度仅 1.07:1 | `AppSlider` 中心刻度线改 2dp×28dp（新增 `SliderCenterTickWidth/Height` token），**先于轨道与滑块绘制**：中段被轨道（4dp）或滑块（16dp 直径）覆盖，已播轨道不再被刻度切分；外伸段位于 surface 上，0 dB 滑块居中时上下各外伸 6dp | 像素实测见 §3.3：+5 dB 可见 51 行、0 dB 可见 28 行（可见像素均 >0）；上/下外伸 50–109px；2dp=4px 宽；对 surface 对比度浅 **5.69:1** / 深 **5.26:1**（≥3:1）；中心行像素为 accent（轨道/滑块覆盖）；非中心列无刻度；`Q20RedesignPixelTest.equalizer_slider_center_tick_is_visible_at_plus5_and_zero_db_light_and_dark` 两态断言 |
| 阻断二：尺下标注像轴标签 + 缺 100% 边界 | 「标准范围」/「增益 ×N」右对齐到内容右缘，中心 x=706.5px 正落在 300% 刻度端（x=711.5px）下方；300% 时显示「增益 ×3.00」，尺上无 100% 阈值提示 | 增益/范围说明改为**左对齐到内容左缘 20dp**（槽宽仍按最宽文案固定，切换不改边界），右缘 82dp 远离 100%–300% 刻度端；`AppRuler` 新增可选 `boundaryValue` 阈值边界标记（2dp×28dp `textSecondary`，新增 `RulerBoundaryTickHeight` token），音量面板传 `100%` | 增益说明 left=20.0dp、right=82.0dp，100% 标签热区左缘=124dp、300% 标签中心=356dp（不相交且不落刻度端下方）；100% 边界标记实测中心 x≈268.5px（期望 269.33px）、高 60px=30dp（28dp+圆头，普通主刻度 40px=20dp）、对 accentSoft 对比度浅 **6.25:1** / 深 **5.04:1**（≥3:1）；`Q20VolumePanelTest.volume_panel_header_and_ruler_relative_boundaries_meet_spec` 与 `Q20RedesignPixelTest` 断言 |
| 阻断三：软件增益徽标与百分比不同行 | 徽标在头部整行尾插槽，中心比百分比低 20dp、左缘距副标题仅 11dp，视觉上归属副标题行，font 1.5 必相撞 | 徽标移入**标题行行尾与当前百分比同排**（百分比定宽槽 + 8dp 间距 + 徽标定宽槽），二者在标题行垂直居中；徽标 ≤100% 仍切透明度并清空语义保留占位，零重排不变 | 百分比中心 y=20.5dp、徽标中心 y=20.25dp（差 **0.25dp**）；百分比→徽标药丸左缘间隙 8dp（文字间隙 16dp）；徽标文字右缘→关闭热区左缘 8dp；徽标药丸底边 32.5dp→副标题顶边 40.5dp 间隙 8dp；**font 1.5**：百分比中心 23.5dp、徽标中心 23.25dp（差 0.25dp），标题→百分比 8dp、百分比→徽标药丸 8dp、徽标文字→关闭 8dp、徽标→副标题 8dp，无碰撞；`Q20VolumePanelTest.volume_panel_font_scale_15_keeps_badge_inline_with_percent_without_collision` 与 2 张 font15 截图 |

### 应修 4 项

| 项 | 结论与处置 | 证据 |
|---|---|---|
| ① 均衡器开启态内容溢出无提示 | **已修**：固定头部下方滚动区改为 `weight(1f, fill = false)` 可滚动容器，底部叠 32dp `surface` 渐隐滚动提示（`VOLUME_SHEET_SCROLL_HINT_TEST_TAG`），仅 `scrollState.canScrollForward` 时显示，滚到底自动消失；另收紧中文副标题文案（去掉「时」）消除 1.0× 孤字换行 | 新增 `q20_g46_volume_100_on_{light,dark}_w400dp.png`（顶部带渐隐）与 `q20_g46_volume_100_on_bottom_{light,dark}_w400dp.png`（滚到底：14 kHz 完整 + 系统说明 + 完成）；`Q20EqualizerPanelTest.equalizer_on_overflow_shows_scroll_hint_until_scrolled_to_bottom` 断言提示出现、滚到底消失 |
| ② AppSwitch 视觉右缘 375.5dp 与右对齐差 3–4.5dp | **既有规格，不改**：`AppSwitch` 为 48dp 触控热区居中承载 40×24dp 轨道，轨道天然左右各内缩 4dp；整行热区右缘恰为内容右缘 380dp。该控件与软件设置 `SwitchRow`、睡眠定时「定时到本集结束」行共用同一实现，非 Q20 新增装饰 | `AppSwitch.kt` 本次未改动（`git diff 6cd60531 -- AppSwitch.kt` 为空）；Q20 开关行热区实测 left=20dp、width=360dp（右缘 380dp），Row 高度 48dp |
| ③ 滑块外圈 Ø16.5dp 细环是否新增装饰 | **既有规格，不改**：`AppSlider` 滑块绘制代码自 `origin/main` 起即为「16dp 圆形 accent + 2dp surface 边」（design-system §13 AppSlider 明写）；外缘 1px 暖色为 accent 圆与 surface 描边同半径抗锯齿叠加，不是新增装饰层，亦未用于换取可见性 | `git diff 6cd60531 -- AppSlider.kt` 中 `drawCircle` 滑块与描边两行未变（仅中心刻度线绘制位置/尺寸与逻辑变化） |
| ④ 次刻度与主刻度顶对齐 | **与 Q15 一致，不改**：`AppRuler` 主/次刻度共用同一顶端起点（主 18dp / 次 10dp，底端差 8dp），睡眠定时、倍速、音量三面板共用同一 `drawAppRuler`；Q15 像素门禁已断言顶端齐平与底端高差 | `Q15RedesignPixelTest` 的 `assertTickHeights` 断言主/次刻度顶端差 ≤1.5px、底端差 16–17px（8dp），本次 `Q20RedesignPixelTest` 沿用同一断言并通过 |

## 1. 实现

### A-20 播放音量改 `AppRuler`

- 音量面板改 `AppRuler` 刻度尺：范围 0–300%（`VolumeGainPolicy.RULER_STEP = 0.05f` 即 5% 步长），次刻度按 25% 抽稀（`RULER_MINOR_TICK_STEP = 0.25f`），圆形主刻度标签 0／50／100／150／200／250／300（`RULER_MAJOR_LEVELS`），每 5% 轻震、50% 倍数强震（`RULER_STRONG_LEVELS`），保留 100%／200%／300% 关键档停靠（`snapToKeyLevel` 仍生效）；100% 由 `boundaryValue` 画 2dp×28dp `textSecondary` 边界标记。
- 头部沿用倍速／定时面板：标题行右侧同排显示当前百分比（强调色等宽数字）与软件增益徽标（>100% 显现，≤100% 仅切透明度并用 `clearAndSetSemantics` 清空语义），二者槽宽固定，拖动中零重排；不绘制 1dp 分隔线。
- 增益／范围说明（「标准范围」/「增益 ×1.50」）左对齐到内容左缘，槽宽按最宽文案预留，内容切换不改边界；保留系统音量说明与底部「完成」。
- 移除音量 7 个预设芯片行（0／50／100／150／200／250／300%）与 Material3 `Slider`；音量值、软件增益与 `onLevelChange`/`onCommit` 持久化不变。

### A-21 均衡器开关统一

- 均衡器行改 `AppSwitch` + 整行 `toggleable(role = Role.Switch)`，与软件设置 `SwitchRow` 一致：整行 48dp 热区、`AppRadii.card` 共享焦点环与按压覆盖层、SELECT 触觉走 `LocalAppHaptics`（AppHaptics 执行器）。
- `AppSwitch` 经 `clearAndSetSemantics { }` 清空语义并 `focusProperties { canFocus = false }` 不参与焦点停靠：整行是唯一 `Role.Switch` 语义与焦点节点；点击整行与点击开关本体结果一致、各只回调一次并各触发一次 SELECT 触觉。
- 不支持设备时整行与开关均禁用并保留原提示；标题 `item`、说明 `caption textSecondary`、标题保持 `heading`。

### A-23 均衡器 5 段频段滑杆统一为 `AppSlider`

- 保留横向 5 条滑杆同屏对照，不改成 5 条刻度尺；统一为自建 `AppSlider`（无 M3 `Slider`）。
- `AppSliderOptions` 新增：`centerTickValue`（中心刻度线 2dp×28dp 中性灰 `textTertiary`，先于轨道与滑块绘制，中段被覆盖、外伸段可见）、`magneticAnchors` + `magneticRange`（0 dB 磁吸 ±1 dB）、`strongHapticValues`（非空时逐档轻震 TAP、跨入或落到 0 dB 强震 SELECT，停在同一档不重复震）、`onDoubleTap`（双击 SELECT 触觉并回调；回调自行提交归零）。
- 频段滑杆：-15..+15 dB 每 1 dB 离散（`BAND_SLIDER_STEPS = 29` → 30 区间 31 档）、0 dB 磁吸 ±1 dB、0 dB 强震其余轻震、中心刻度线、双击归零；增益范围、预设归属、拖动预览 `onBandChange` 与松手提交 `onBandChangeFinished` 逻辑不变（本地 `pendingLevel` 同步外部预设值）。
- `setProgress` 无障碍动作后回调 `onValueChangeFinished`；无 `strongHapticValues` 的既有滑杆保持原「起步与松手各一次 TAP」行为。

## 2. 验收截图（绝对路径）

音量面板（浅色/深色 × 音量 0%／100%／300% 均衡器关 + 100% 均衡器开自定义 5 段 `[-6, 0, 5, 0, 8]`）：

- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q20-volume-panel/app/src/test/screenshots/q20_g46_volume_0_off_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q20-volume-panel/app/src/test/screenshots/q20_g46_volume_0_off_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q20-volume-panel/app/src/test/screenshots/q20_g46_volume_100_off_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q20-volume-panel/app/src/test/screenshots/q20_g46_volume_100_off_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q20-volume-panel/app/src/test/screenshots/q20_g46_volume_300_off_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q20-volume-panel/app/src/test/screenshots/q20_g46_volume_300_off_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q20-volume-panel/app/src/test/screenshots/q20_g46_volume_100_on_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q20-volume-panel/app/src/test/screenshots/q20_g46_volume_100_on_dark_w400dp.png`

均衡器开启滚动到底完整态（14 kHz + 系统说明 + 完成）与 font 1.5 软件增益徽标验证：

- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q20-volume-panel/app/src/test/screenshots/q20_g46_volume_100_on_bottom_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q20-volume-panel/app/src/test/screenshots/q20_g46_volume_100_on_bottom_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q20-volume-panel/app/src/test/screenshots/q20_g46_volume_300_font15_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q20-volume-panel/app/src/test/screenshots/q20_g46_volume_300_font15_dark_w400dp.png`

组件像素门禁证据（音量刻度尺 150% 含 100% 边界标记；均衡器频段滑杆 +5 dB 与 0 dB × 浅深）：

- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q20-volume-panel/app/src/test/screenshots/q20_g47_ruler_volume_150_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q20-volume-panel/app/src/test/screenshots/q20_g47_ruler_volume_150_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q20-volume-panel/app/src/test/screenshots/q20_g47_slider_eq_band_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q20-volume-panel/app/src/test/screenshots/q20_g47_slider_eq_band_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q20-volume-panel/app/src/test/screenshots/q20_g47_slider_eq_band_zero_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q20-volume-panel/app/src/test/screenshots/q20_g47_slider_eq_band_zero_dark_w400dp.png`

既有金色基线重录（仅音量面板浅深两张变化）：

- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q20-volume-panel/app/src/test/screenshots/player_volume_sheet_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q20-volume-panel/app/src/test/screenshots/player_volume_sheet_dark_w400dp.png`

## 3. 逐项实测表

测量来源：Compose 语义 `boundsInRoot`（Robolectric `zh-rCN-w400dp-h800dp-port-xhdpi`，密度 2px = 1dp，由 `Q20VolumePanelTest` / `Q20EqualizerPanelTest` 自动断言并打印）；像素量测读取 `Q20RedesignScreenshotTest` 产出截图（`Q20RedesignPixelTest` 自动断言）。

### 3.1 音量面板元素（400dp 宽，音量 150%，软件增益显现，返工后）

| 元素 | 实测 px（left, top, width×height） | 换算 dp | 与判据差值 |
|---|---|---|---|
| 面板内容根 | 0, 0, 800×725 | 0, 0, 400.0×362.5 | 宽 400dp 满宽；高 362.5dp（副标题单行较返工前 −18dp） |
| 标题「播放音量」 | 40, 8, 390×65 | 20.0, 4.0, 195.0×32.5 | 左缘 20dp 对齐栅格，差 0 |
| 当前百分比「150%」 | 446, 21, 82×40 | 223.0, 10.5, 41.0×20.0 | 槽宽 41dp = 最宽「300%」宽，差 0；中心 y=20.5dp |
| 软件增益徽标文字 | 560, 24, 88×33 | 280.0, 12.0, 44.0×16.5 | 中心 y=20.25dp 与百分比差 0.25dp；药丸左 272dp 右 332dp |
| 关闭按钮热区 | 664, 16, 96×96 | 332.0, 8.0, 48.0×48.0 | 48dp 热区，差 0 |
| 副标题 | 40, 81, 614×38 | 20.0, 40.5, 307.0×19.0 | 单行；左缘 20dp，差 0 |
| 均衡器开关整行 | 40, 159, 720×96 | 20.0, 79.5, 360.0×48.0 | 整行 360dp 满宽、48dp 高，差 0 |
| 刻度尺绘制/拖动区 | 40, 399, 720×96 | 20.0, 199.5, 360.0×48.0 | 宽 360dp、高 48dp，差 0 |
| 增益说明「增益 ×1.50」 | 40, 511, 124×38 | 20.0, 255.5, 62.0×19.0 | **左对齐 20dp**（右缘 82dp），差 0 |
| 主刻度 0 热区 | 40, 303, 96×96 | 20.0, 151.5, 48.0×48.0 | 48dp 热区；中心 44dp |
| 主刻度 50 热区 | 144, 303, 96×96 | 72.0, 151.5, 48.0×48.0 | 中心 96dp，中心距 52dp |
| 主刻度 100 热区 | 248, 303, 96×96 | 124.0, 151.5, 48.0×48.0 | 中心 148dp（100% 边界标记） |
| 主刻度 150 热区 | 352, 303, 96×96 | 176.0, 151.5, 48.0×48.0 | 中心 200dp |
| 主刻度 200 热区 | 456, 303, 96×96 | 228.0, 151.5, 48.0×48.0 | 中心 252dp |
| 主刻度 250 热区 | 560, 303, 96×96 | 280.0, 151.5, 48.0×48.0 | 中心 304dp |
| 主刻度 300 热区 | 664, 303, 96×96 | 332.0, 151.5, 48.0×48.0 | 中心 356dp |

相对边界：

- 标题右缘 430px（215dp）→ 当前百分比左缘 446px（223dp）：**间隙 16px = 8.0dp**，判据 ≥8dp，差 0。
- 当前百分比右缘 528px（264dp）→ 软件增益徽标文字左缘 560px（280dp）：文字间隙 32px = 16dp；徽标药丸左缘 544px（272dp）→ 药丸间隙 **16px = 8.0dp**，差 0。
- 徽标文字右缘 648px（324dp）→ 关闭按钮热区左缘 664px（332dp）：**余量 16px = 8.0dp**，不压入热区；关闭 20dp 图标左缘 692px（346dp），视觉间隙 14.0dp。
- 百分比中心 y=20.5dp、徽标中心 y=20.25dp：**差 0.25dp**（断言容差 ≤0.5dp）；徽标药丸底边 32.5dp → 副标题顶边 40.5dp：**间隙 8.0dp**。
- 标题底边 36.5dp → 副标题顶边 40.5dp：间隙 4.0dp（`tightGap`）；副标题底边 59.5dp → 均衡器行顶边 79.5dp：**间隙 20.0dp**（头部尾部 4dp + `blockGap` 16dp）。
- 均衡器行底边 255px（127.5dp）→ 主刻度标签行顶边 303px（151.5dp）：**间隙 48px = 24.0dp**（`sectionGap`），差 0。
- 主刻度标签底边 399px（199.5dp）= 刻度尺顶边 399px（199.5dp）：**间隙 0px**，紧邻。
- 主刻度 7 个热区中心：88 / 192 / 296 / 400 / 504 / 608 / 712px = **44 / 96 / 148 / 200 / 252 / 304 / 356dp**；相邻中心距 **104px = 52.0dp**（48dp 热区净距 +4.0dp）；首中心 44dp = 刻度尺左缘 20dp + 内缩 24dp（差 0）；末中心 356dp = 右缘 380dp − 24dp（差 0）。
- 刻度尺底边 495px（247.5dp）→ 增益说明顶边 511px（255.5dp）：**间隙 16px = 8.0dp**（`Spacing.s8`），差 0；增益说明左缘 40px（20dp）对齐内容左缘（差 0），右缘 164px（82dp）远离 100% 标签热区左缘 248px（124dp）与 300% 标签中心 712px（356dp）。
- 拖动/点击过程零重排：音量从 0% 拖到 5%→50%→200%→300% 及点击 150%/100% 标签时，面板高度、刻度尺、7 个主刻度热区、标题、副标题、百分比、徽标、增益说明、均衡器行、关闭与完成按钮的 left/top/width/height 最大变化 **0.0px**（断言容差 ≤0.5px）。
- **font 1.5**（300% 徽标显现）：标题 40,8 333×77（20,4 166.5×38.5dp）；百分比 389,21 107×52（194.5,10.5 53.5×26dp，中心 y=23.5dp）；徽标文字 528,24 120×45（264,12 60×22.5dp，中心 y=23.25dp，与百分比差 **0.25dp**）；副标题 40,93 624×107（20,46.5 312×53.5dp）；关闭 664,56 96×96（332,28 48×48dp）。相对边界：标题→百分比 8dp；百分比→徽标药丸 8dp（文字 16dp）；徽标文字→关闭 8dp；徽标底边 34.5dp→副标题顶边 46.5dp 12dp（药丸含内边距 8dp），全部断言通过。

### 3.2 均衡器 5 段频段滑杆（400dp 宽，均衡器开，自定义 5 段）

| 元素 | 实测 px（left, top, width×height） | 换算 dp | 与判据差值 |
|---|---|---|---|
| 频段 0（60 Hz）滑杆 | 160, 847, 456×96 | 80.0, 423.5, 228.0×48.0 | 宽 228dp、高 48dp，差 0 |
| 频段 1（230 Hz）滑杆 | 160, 951, 456×96 | 80.0, 475.5, 228.0×48.0 | 顶边中心距 52dp |
| 频段 2（910 Hz）滑杆 | 160, 1055, 456×96 | 80.0, 527.5, 228.0×48.0 | 顶边中心距 52dp |
| 频段 3（3.6 kHz）滑杆 | 160, 1159, 456×96 | 80.0, 579.5, 228.0×48.0 | 顶边中心距 52dp |
| 频段 4（14 kHz）滑杆 | 160, 1263, 456×96 | 80.0, 631.5, 228.0×48.0 | 顶边中心距 52dp |
| 频率标签（60 Hz 等） | 左 40，宽 120 | 左 20.0，宽 60.0 | 最小宽 60dp，差 0 |
| 增益标签（-6 dB 等） | 宽 128，右 760 | 宽 64.0，右 380.0 | 最小宽 64dp，差 0 |

相对边界：

- 频率标签右缘 160px（80dp）= 滑杆左缘 160px（80dp）：**间隙 0px**，不重叠。
- 滑杆右缘 616px（308dp）→ 增益标签左缘 632px（316dp）：**间隙 16px = 8.0dp**（`Spacing.s8`），差 0。
- 增益标签右缘 760px（380dp）= 内容右缘 380dp，差 0。
- 相邻频段行垂直间距 104px（52dp）= 行高 48dp + `Spacing.s4` 4dp，差 0。
- 拖动频段 0 从 -3 dB → -5 → -4 → 磁吸 0（-0.9）→ 仍在磁吸区 0（0.9）→ +2 dB 过程中，5 条滑杆、5 个增益标签与面板高度最大变化 **0.0px**（断言容差 ≤0.5px）。

### 3.3 像素门禁实测（xhdpi，2px = 1dp）

| 指标 | 实测 | 换算 | 与判据差值 |
|---|---|---|---|
| 音量刻度尺组件刻度根数（浅/深） | 13 根 = 7 主 + 6 次 | — | 25% 抽稀 6 次，差 0 |
| 13 根刻度中心（图像 px） | 87.5 / 132.5 / 178.5 / 223.5 / 268.5 / 314.5 / 359.5 / 404.5 / 450.5 / 495.5 / 540.5 / 586.5 / 631.5 | 间距 45–46px = 22.5–23.0dp | 理想 45.33px（22.67dp），差 ≤0.33px（≤0.17dp）；≥8dp |
| 旧 5% 细刻度残余 | 0 处（59 个 5% 采样点逐点断言） | — | 差 0 |
| 次刻度线宽 / 高度 | 2px / 22px | 1.0dp / 11.0dp | 宽差 0；高为 10dp + 圆头 1dp |
| 普通主刻度线宽 / 高度 | 4px / 38–40px | 2.0dp / 19–20dp | 宽差 0；高为 18dp + 圆头 1–2dp |
| **100% 边界标记**（中心 x≈268.5px，期望 269.33px） | 宽 4px，高 60px，行 146–205（中心 175.5px） | 宽 2.0dp，高 30.0dp | 28dp + 圆头 2dp；较普通主刻度 40px 高 20px（10dp）、底端超出次刻度 27px、顶端高于普通主刻度 10px；对 accentSoft 对比度浅 **6.25:1** / 深 **5.04:1**（≥3:1） |
| 游标中心（150%） | 359.5px（列 358–361，宽 4px） | 179.75dp（宽 2.0dp） | 期望 360px（180dp），差 −0.5px（−0.25dp） |
| 游标高度 | 74px | 37.0dp | 期望 36dp，+1dp（圆头） |
| 已选区间首个可见像素（刻度原点 88px） | 90px | 45.0dp | 期望原点 + 主刻度半宽 2px = 90px，差 0；原点左侧 0 像素填充 |
| **AppSlider 中心刻度线 +5 dB**（q20_g47_slider_eq_band） | 可见行 50–109（51 行，跨度 60px），列 358–361（宽 4px），采样 (107,102,95)/(154,149,141) | 可见段 30dp，宽 2.0dp | 对 surface 对比度浅 **5.69:1** / 深 **5.26:1**（≥3:1）；中心 (360,80) 像素为 accent（轨道覆盖，不划开已播轨道）；非中心列 x=320/400 无刻度 |
| **AppSlider 中心刻度线 0 dB**（q20_g47_slider_eq_band_zero） | 可见行 50–109 中 28 行（上段 50–63、下段 97–109；中段 64–96 被滑块覆盖），列 358–361（宽 4px） | 可见像素 >0，宽 2.0dp | 对 surface 对比度浅 **5.69:1** / 深 **5.26:1**（≥3:1）；中心 (360,80) 为 accent 滑块；滑块 ±10px 内不露刻度 |
| 音量面板头部 1dp 分隔线（q20_g46_volume_100_off 浅/深） | 内容顶边 +158..170px @x=560px 逐行均 `surface`（容差 2） | — | 无分隔线，差 0 |
| 均衡器开启滚动提示 | 顶部状态可见 32dp 渐隐（`VOLUME_SHEET_SCROLL_HINT_TEST_TAG`），`ScrollBy` 滚到底后节点消失；`q20_g46_volume_100_on_bottom_*` 14 kHz 与页脚完整可见 | — | 断言通过 |

## 4. 测试与断言

新增/更新的交互回放与边界断言（测试名称）：

- `Q20VolumePanelTest.volume_ruler_drag_updates_live_without_reflow_and_records_tiered_haptics`：真实触摸拖动 0→5%→50%→200%→300% 实时更新值与 stateDescription，过程 bounds 变化 ≤0.5px；触觉序列 `[TAP, SELECT, SELECT, SELECT, SELECT]`。
- `Q20VolumePanelTest.volume_major_tick_click_jumps_commits_without_reflow_and_hides_gain_badge_at_standard_range`：点击 150%/100% 主刻度标签跳值提交、零重排、≤100% 徽标清空语义且不存在。
- `Q20VolumePanelTest.volume_panel_removes_volume_preset_chips_and_material3_controls`：无音量预设芯片与 M3 Slider/Switch 界面与源码门禁；新增 100% `boundaryValue`、中心刻度 2dp×28dp 源码与 token 门禁。
- `Q20VolumePanelTest.volume_panel_header_and_ruler_relative_boundaries_meet_spec`：头部/刻度尺/左对齐增益说明/100% 边界标记相对边界实测断言，含徽标与百分比同排居中 0.25dp。
- `Q20VolumePanelTest.volume_panel_font_scale_15_keeps_badge_inline_with_percent_without_collision`：font 1.5 下徽标与百分比同行、标题/百分比/徽标/关闭/副标题互不碰撞。
- `Q20EqualizerPanelTest.equalizer_switch_row_toggles_from_row_and_switch_area_with_single_semantic_node_and_select_haptics`：点击整行与开关视觉区各切换一次、各一次 SELECT 触觉；唯一 `Role.Switch` 语义节点；切换后行与刻度尺边界不变。
- `Q20EqualizerPanelTest.unsupported_equalizer_shows_disabled_single_switch_row`：不支持时唯一开关禁用并保留说明。
- `Q20EqualizerPanelTest.band_sliders_use_app_slider_with_zero_db_magnet_strong_haptics_and_commit_on_release`：拖动 -3→-5→-4→磁吸 0（-0.9）→磁吸保持 0（0.9）→+2，预览 `[0→-5, 0→-4, 0→0, 0→2]`、松手提交 `0→2`，触觉 `[TAP, TAP, SELECT, TAP]`，滑杆/增益标签/面板高度零位移。
- `Q20EqualizerPanelTest.band_slider_double_tap_resets_band_to_zero_db_and_commits`：双击频段滑杆归零并提交，首击仍到 8 dB，触觉两次 SELECT。
- `Q20EqualizerPanelTest.equalizer_on_overflow_shows_scroll_hint_until_scrolled_to_bottom`：520dp 限高下均衡器开启溢出时滚动提示出现，`ScrollBy` 滚到底后提示消失。
- `Q20EqualizerPanelTest.app_slider_pure_rules_snap_magnet_steps_and_tier_haptics` 与 `Q20EqualizerPanelTest.app_slider_zero_db_magnet_pure_rule_keeps_integer_grid_and_window`：磁吸 ±1 dB、1 dB 整数网格、强震分级纯规则。
- `Q20EqualizerPanelTest.equalizer_rows_relative_boundaries_and_overlap_checks`：5 段滑杆/频率/增益标签相对边界实测断言。
- `Q20RedesignPixelTest.volume_ruler_uses_25_percent_thinned_ticks_half_scale_cursor_and_100_percent_boundary`：13 根刻度、pitch、无 5% 残余、100% 边界标记高度与对底色 ≥3:1、普通主刻度高度、游标与选区左缘。
- `Q20RedesignPixelTest.equalizer_slider_center_tick_is_visible_at_plus5_and_zero_db_light_and_dark`：+5 dB 与 0 dB 两态中心刻度线可见像素 >0、轨道下绘制（中段为 accent）、外伸 50–109px、2dp 宽、对 surface ≥3:1、非中心列无刻度。
- `Q20RedesignPixelTest.volume_panel_header_has_no_one_pixel_divider_light_and_dark`：头部无 1dp 分隔线。
- 更新 `PlayerSheetsTest.volume_sheet_shows_software_gain_and_closes`：改为点击刻度尺主刻度标签「150%」/「100%」验证提交与软件增益徽标显示/隐藏。
- 既有 `VolumeSheetVisibilityTest`（2 用例）与 `Q15RulerLayoutTest` / `Q15RedesignPixelTest` 未改断言并通过。

## 5. 门禁结果

- `scripts/preflight.sh`：通过（docs-gate、design-adoption-audit、UX 静态审计自测与棘轮、商店素材、版本唯一来源、`testDebugUnitTest`、`lintDebug`）。
- `./gradlew :app:detekt :app:ktlintCheck`：通过（未新增基线条目）。
- `./gradlew :app:testReleaseUnitTest`：通过。
- `./gradlew :app:verifyRoborazziDebug`：通过（仅音量面板 2 张金色基线变化 + 18 张新增/更新 q20_* 截图）。
- `./gradlew :app:connectedDebugAndroidTest`：通过（onewake_verify(AVD) - 15，138 tests，1 skipped，0 failed）。
- 基线基于最新 `origin/main`（6cd60531）重录，无冲突。

## 6. 改动文件清单

- `app/src/main/java/com/liyifan/oneframe/domain/VolumeGainPolicy.kt`
- `app/src/main/java/com/liyifan/oneframe/domain/AudioEqualizerPolicy.kt`
- `app/src/main/java/com/liyifan/oneframe/domain/CLAUDE.md`
- `app/src/main/java/com/liyifan/oneframe/ui/theme/ComponentTokens.kt`（新增 `RulerBoundaryTickHeight`、`SliderCenterTickWidth/Height`）
- `app/src/main/java/com/liyifan/oneframe/ui/theme/CLAUDE.md`
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppRuler.kt`（可选 `boundaryValue` 边界标记）
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppSlider.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/components/AppSliderMath.kt`（新增）
- `app/src/main/java/com/liyifan/oneframe/ui/components/CLAUDE.md`
- `app/src/main/java/com/liyifan/oneframe/ui/player/VolumeSheets.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/CLAUDE.md`
- `app/src/main/res/values/strings_player.xml`（刻度尺描述 + 副标题收紧）
- `app/src/main/res/values-en/strings_player.xml`（刻度尺描述）
- `app/build.gradle.kts`（Roborazzi 截图测试名单加入 Q20）
- `app/src/test/java/com/liyifan/oneframe/ui/player/Q20VolumePanelTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/ui/player/Q20EqualizerPanelTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/ui/player/CLAUDE.md`
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q20RedesignScreenshotTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q20RedesignPixelTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/CLAUDE.md`
- `app/src/androidTest/java/com/liyifan/oneframe/ui/player/PlayerSheetsTest.kt`
- `app/src/androidTest/java/com/liyifan/oneframe/ui/player/CLAUDE.md`
- `docs/design-system.md`（3.41）
- `docs/backlog/redesign-2026-12/q20-volume-panel-2027-01-01/README.md`
- `app/src/test/screenshots/q20_g46_*`（12 张）、`q20_g47_*`（6 张）
- `app/src/test/screenshots/player_volume_sheet_light_w400dp.png` / `player_volume_sheet_dark_w400dp.png`（重录）
