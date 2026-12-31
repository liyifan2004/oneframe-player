---
meta:
  mode: Q15b 倍速刻度尺次刻度抽稀交付说明（仅倍速面板与证据/断言同步）
  branch: redesign/q15b-speed-tick-density
  created: 2027-01-01
---

# Q15b 倍速刻度尺次刻度抽稀交付说明

依据：`docs/backlog/redesign-2026-12/17-feedback-2026-12-31-settings.md` 第 3 节 G-39 与 `13-feedback-2026-12-28.md` 第 0 节纪律。只改倍速刻度尺次刻度密度；不改睡眠定时面板、不改共享 `AppRuler` token 数值、不改其他屏；无衬底/描边/外框/端帽，无实心激活底块。

## 1. 实现

- `PlaybackSpeedPolicy.RULER_MINOR_TICK_STEP = 0.25f`：倍速刻度尺次刻度步长唯一来源（仅绘制密度）。
- `PlayerSpeedSheet` 的 `AppRulerOptions.minorTickStep` 改用 `PlaybackSpeedPolicy.RULER_MINOR_TICK_STEP`；吸附步长仍为 `PlaybackSpeedPolicy.FINE_STEP = 0.05f`，主刻度标签（0.5–4.0）、强震整档（0.5 的倍数）、拖动预览/松手提交与持久化不变。
- 0.25× 网格从范围起点 0.25 起算，恰好覆盖全部 0.5 倍数主刻度；每一根次刻度都落在 0.05× 可吸附档位上；每根主刻度仍由 `AppRuler` 按 `majorTicks` 判定为 2dp×18dp 主刻度线。
- 共享 `AppRuler` 与 `AppComponentTokens` 刻度 token（2dp/1dp 线宽、18dp/10dp 高度、游标 36dp×2dp、已选区间 28dp、左右内缩 24dp）未改；睡眠定时面板未改（重录后睡眠定时截图零差异）。
- 同步 `docs/design-system.md`：版本 3.37 → 3.38，更新 `AppRuler` 行（次刻度步长与 pitch）并新增 3.38 变更记录。

## 2. 实测表（改前 vs 改后）

测量来源：`Q15RedesignPixelTest` 读取 `q15_g39_speed_mid_{light,dark}_w400dp.png` 与 `q15_g40_ruler_speed_mid_{light,dark}_w400dp.png` 实际像素（xhdpi 2px = 1dp）；`Q15RulerLayoutTest` 以 Compose `boundsInRoot` 量取标签热区边界；token 断言见 `Q15RulerLayoutTest`。

| 指标 | 改前（0.05× 次刻度） | 改后（0.25× 抽稀） | 验收 |
|---|---|---|---|
| 次刻度根数（面板 312dp 可用宽） | 68 根次刻度（总刻度 76 根，含 8 根主刻度） | **8 根次刻度**（总刻度 16 根，含 8 根主刻度；移除 60 根次刻度） | 像素实测 `allRuns=16`、`minorRuns=8`、`majorRuns=8`（浅深一致） |
| 次刻度 pitch（面板 312dp） | 4.16dp（4.14–4.16dp） | **20.8dp**（≥ 8dp）；像素实测 41.5–42.0px = 20.75–21.0dp | 像素逐段间距 20.0–21.5dp 且与 0.25× 网格期望中心差 ≤1.5px |
| 次刻度 pitch（组件态 272dp） | 3.63dp | **18.13dp**（≥ 8dp）；像素实测 36.0–36.5px = 18.0–18.25dp | 组件截图同法实测 |
| 0.05× 旧刻度 | 每 4.16dp 一根梳状栅格 | 全部消失（60 个非 0.25× 网格位置无墨迹） | 像素在 60 个旧 0.05× 位置逐点断言背景色 |
| 次刻度线宽 | 1dp | **1dp**（不变）；像素核心 2–3px = 1.0–1.5dp（含抗锯齿） | token `RulerMinorTickWidth=1dp`；像素核心宽断言 2–3px |
| 主刻度线宽 | 2dp | **2dp**（不变）；像素核心 4–5px = 2.0–2.5dp（含抗锯齿） | token `RulerMajorTickWidth=2dp`；像素核心宽断言 4–5px |
| 与主刻度高度差 | 主 18dp − 次 10dp = 8dp | **8dp**（不变）；像素主刻度底端较次刻度长 16–17px = 8.0–8.5dp（8dp 高度差 + 0.5dp 线端帽半径差），主刻度 38–40px/次刻度 20–22px | token 高度差断言 8dp；像素高度与底端差逐根断言 |
| 主刻度标签位置（面板 400dp） | 中心 x：65.0 / 106.5 / 148.0 / 189.5 / 231.0 / 273.0 / 314.5 / 356.0dp；相邻中心距 41.5–42.0dp；48dp 热区、32dp 圆形 | **不变** | `Q15RulerLayoutTest.speed_header_and_major_labels_do_not_overlap` 未改且通过 |
| 游标位置（1.5×） | 中心 148.0dp（296px）；已选区间左缘 44.0dp（88px） | **不变**；像素游标中心 295.5px = 147.75dp（±0.25dp 像素取整），已选区间左缘 88px 不变 | 像素游标中心与 148.0dp 差 ≤1.5px、游标核心 4px、高度 68–78px；`selected_range_left_edge_starts_at_tick_origin_light/dark` 通过 |
| 吸附精度 / 档位 | 0.05×，任意 0.05× 可达 | **不变**（`FINE_STEP=0.05f`；0.30×/0.95×/3.65× 纯规则断言；拖动仍吸附 0.05×） | `PlaybackSpeedPolicyTest`、`PlayerSpeedPolicy` 吸附与拖动用例未改且通过 |

相对边界结论：刻度原点 44.0dp；首根次刻度位于 44.0dp（0.25×），相邻刻度中心横向净距 20.8dp（线宽 1dp/2dp 之外净空 18.8dp），主刻度较次刻度在底端多出 8dp；8 根主刻度中心依次 64.8 / 106.4 / 148.0 / 189.6 / 231.2 / 272.8 / 314.4 / 356.0dp（相邻主刻度中心距 41.6dp，像素实测 41.5–42.0px），首根主刻度距刻度原点 20.8dp；无元素重叠或越界。

> 说明：主刻度标签中心 x 由 `Q15RulerLayoutTest` 实测并按 0.5dp 取整（上表沿用既有基线值）；刻度原点 44.0dp 与首根主刻度（0.5×）中心 64.8dp（129.6px）一致。

## 3. 验收截图（绝对路径，共 8 张；另重录 2 张既有金色基线）

倍速面板三态（1.0× / 1.5× / 4.0× × 浅深）：

- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15b-speed-tick-density/app/src/test/screenshots/q15_g39_speed_default_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15b-speed-tick-density/app/src/test/screenshots/q15_g39_speed_default_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15b-speed-tick-density/app/src/test/screenshots/q15_g39_speed_mid_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15b-speed-tick-density/app/src/test/screenshots/q15_g39_speed_mid_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15b-speed-tick-density/app/src/test/screenshots/q15_g39_speed_max_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15b-speed-tick-density/app/src/test/screenshots/q15_g39_speed_max_dark_w400dp.png`

刻度尺组件态（倍速 1.5× × 浅深）：

- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15b-speed-tick-density/app/src/test/screenshots/q15_g40_ruler_speed_mid_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15b-speed-tick-density/app/src/test/screenshots/q15_g40_ruler_speed_mid_dark_w400dp.png`

既有金色基线重录（同一倍速面板）：

- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15b-speed-tick-density/app/src/test/screenshots/player_speed_sheet_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q15b-speed-tick-density/app/src/test/screenshots/player_speed_sheet_dark_w400dp.png`

## 4. 测试与断言

- 新增 `PlaybackSpeedPolicyTest.rulerMinorTickStep_is_quarter_thinned_with_pitch_at_least_eight_dp`：0.25× 常量、312dp pitch 20.8dp ≥ 8dp、16 根总刻度 / 8 根次刻度、主刻度落在 0.25× 网格、所有刻度落在 0.05× 档位、吸附精度不变。
- 新增 `Q15RulerLayoutTest.speed_ruler_minor_ticks_are_thinned_to_at_least_eight_dp_pitch`：token 宽高与 8dp 高度差、pitch ≥ 8dp、16 根刻度 / 8 根次刻度。
- 扩展 `Q15RulerLayoutTest.ruler_tokens_and_source_lock_widths_ring_color_and_unified_circle_labels`：倍速使用 `PlaybackSpeedPolicy.RULER_MINOR_TICK_STEP` 作次刻度且不得回退 `FINE_STEP`，吸附仍为 `FINE_STEP`。
- 扩展 `PlayerSpeedSheetTest.speed_sheet_contains_only_ruler_speed_controls_and_entry_targets_speed_sheet`、`PlayerEleventhRoundStructureTest.speedRulerRetainsExistingRangeAndDropsLegacyControls`：源码锁定次刻度抽稀常量与 0.05 吸附。
- 新增 `Q15RedesignPixelTest.speed_ruler_minor_ticks_are_thinned_to_quarter_step_light_and_dark` 与 `ruler_component_speed_minor_ticks_are_thinned_to_quarter_step_light_and_dark`：从截图实测量刻度根数、pitch、0.05× 残余缺失、线宽、高度差、游标位置与宽度。
- 未放宽既有断言或基线数字：`AppRulerTest`、`PlayerSleepTimerSheetTest`、`Q15RulerLayoutTest` 原有用例、`Q15RedesignPixelTest` 原 6 个用例全部保持原断言并通过；睡眠定时相关 12 张截图与 `q15_g38_*`/`q15_g40_ruler_timer_*` 重录后零差异。

## 5. 门禁结果

- `scripts/preflight.sh`：通过（docs-gate、design-adoption-audit、UX 静态审计自测与棘轮、商店素材、版本唯一来源、`testDebugUnitTest`、`lintDebug`）。
- `./gradlew :app:testReleaseUnitTest`：通过。
- `./gradlew :app:verifyRoborazziDebug`：通过（仅 10 张倍速相关基线变化，其余 457 张零变化）。
- `./gradlew :app:connectedDebugAndroidTest`：通过（onewake_verify(AVD) - 15，138 tests，1 skipped，0 failed）。
- 开 PR 前已基于最新 `origin/main`（含 7285c00d）重录基线，无冲突。

## 6. 改动文件清单

- `app/src/main/java/com/liyifan/oneframe/domain/PlaybackSpeedPolicy.kt`
- `app/src/main/java/com/liyifan/oneframe/domain/CLAUDE.md`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerSpeedSheet.kt`
- `app/src/main/java/com/liyifan/oneframe/ui/player/PlayerSpeedSheetState.kt`（detekt 返工：`PlayerSpeedSheetState` 拆出独立文件，使文件名与顶层声明同名）
- `app/src/main/java/com/liyifan/oneframe/ui/player/CLAUDE.md`
- `app/src/test/java/com/liyifan/oneframe/domain/PlaybackSpeedPolicyTest.kt`
- `app/src/test/java/com/liyifan/oneframe/domain/CLAUDE.md`
- `app/src/test/java/com/liyifan/oneframe/ui/player/Q15RulerLayoutTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/player/PlayerSpeedSheetTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/player/PlayerEleventhRoundStructureTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/player/CLAUDE.md`
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q15RedesignScreenshotTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q15RedesignPixelTest.kt`
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/CLAUDE.md`
- `docs/design-system.md`
- `docs/backlog/redesign-2026-12/q15b-speed-tick-density-2027-01-01/README.md`
- `app/src/test/screenshots/player_speed_sheet_w400dp.png`
- `app/src/test/screenshots/player_speed_sheet_dark_w400dp.png`
- `app/src/test/screenshots/q15_g39_speed_default_light_w400dp.png`
- `app/src/test/screenshots/q15_g39_speed_default_dark_w400dp.png`
- `app/src/test/screenshots/q15_g39_speed_mid_light_w400dp.png`
- `app/src/test/screenshots/q15_g39_speed_mid_dark_w400dp.png`
- `app/src/test/screenshots/q15_g39_speed_max_light_w400dp.png`
- `app/src/test/screenshots/q15_g39_speed_max_dark_w400dp.png`
- `app/src/test/screenshots/q15_g40_ruler_speed_mid_light_w400dp.png`
- `app/src/test/screenshots/q15_g40_ruler_speed_mid_dark_w400dp.png`
