---
meta:
  mode: Q18 动效可选项交付说明（两个默认关闭设置项 + 按 Q7 动效规范接入增强动效与 motionLong）
  branch: redesign/q18-motion-options
  created: 2027-01-01
---

# Q18 动效可选项交付说明

依据：`docs/backlog/redesign-2026-12/19-decisions-2026-12-31.md` 第 1 节 D-2 与第 2 节 Q18 全部判据、`docs/backlog/redesign-2026-12/13-feedback-2026-12-28.md` 第 0 节纪律、`docs/motion-system.md`（Q7 动效规范：micro 1200 / short 700 / medium 420 / long 260 四档与 8dp/4dp/16dp/8dp 位移）。

## 1. 实现

- 设置播放页新增独立 `motion-options-card` 卡片，包含两个**默认关闭**的开关：`settings_enhanced_motion_title`「增强动效」与 `settings_long_motion_title`「长动效（motionLong）」；沿用既有 `SettingsCard` + 发丝分割线 + `SwitchRow`，不新增衬底、描边、外框、端帽或实心激活底块。
- 设置模型与持久化：`AppSettings` 新增 `enhancedMotionEnabled` / `longMotionEnabled`（`SettingsCodec.DEFAULT_* = false`，键 `enhanced_motion_enabled` / `long_motion_enabled`）；`AppSettingsRepository` 新增 `setEnhancedMotionEnabled` / `setLongMotionEnabled` 并写入同一 `app_settings` SharedPreferences 文件；缺失或非法值回退 `false`。
- 动效 token：`Motion.long` / `Motion.longSpring<T>()`（阻尼比 1.0、stiffness 260、95% 收敛 294ms）与 `Motion.Enhanced`（进 16dp / 出 8dp）；既有 `micro/short/medium` 与 `Motion.Enter/Exit`（8dp/4dp，short/micro）数值未改。
- 动效解析层：新增 `ui/theme/MotionOptions.kt`，`MotionOptions` + `MotionPolicy.resolve` + `LocalMotionOptions`；`MainActivity` 按 `settings.enhancedMotionEnabled` / `settings.longMotionEnabled` 注入 `LocalMotionOptions`；`SettingsScreen` 二级页转场读取该 CompositionLocal 并经 `MotionPolicy.resolve` 取淡入淡出规格、位移与横向滑动弹簧（Q7 §2.4 明确本批关键转场仅设置二级页，未修改全局 `PageTransitions` 与其他屏）。默认关闭时解析结果与既有 `Motion.Enter/Exit` + `short/microSpring` 逐字段一致，既有回归截图（除新增开关行本身）零差异。
- 同步 `docs/design-system.md`：版本 3.38 → 3.39，frontmatter `motion.tiers` 增加 `long: 260` 与 `optional_switches`，§7.1 新增 `motionLong（可选）` 行，§7.2 新增关键转场可选档并说明唯一消费方为设置二级页，新增 3.39 变更记录。
- 同步各层 L2/L3 文档：`ui/theme`、`ui/settings`、`domain`、`data`、`MainActivity` 与对应测试 L2。

## 2. 逐项实测表

测量来源：`MotionOptionsTest` 对 `MotionPolicy.resolve` 解析结果逐字段断言（`SpringSpec.dampingRatio/stiffness`、`enterOffsetY/exitOffsetY` 与泛型弹簧），并以临界阻尼阶跃响应 `s(t) = 1 - (1 + ωt)e^(-ωt)` 二分求 `s(t) = 0.95` 的毫秒值断言锁定（实测取整：micro 137ms / short 179ms / medium 231ms / long 294ms，四舍五入误差 ≤1ms）；视觉状态见第 3 节截图。

| 开关状态 | 进场淡入规格（stiffness / 95% 收敛） | 退场淡出规格（stiffness / 95% 收敛） | 进场位移 | 退场位移 | 横向滑动弹簧（进 / 出） | 验收断言 |
|---|---|---|---|---|---|---|
| 默认（两开关关闭） | `Motion.Enter.spec` = short（700 / **179ms**） | `Motion.Exit.spec` = micro（1200 / **137ms**） | **8dp** | **4dp** | short（700）/ micro（1200） | `MotionOptionsTest.default_options_match_current_enter_exit_presets_exactly` |
| 增强动效 | medium（420 / **231ms**） | short（700 / **179ms**） | **16dp** | **8dp** | medium（420）/ short（700） | `MotionOptionsTest.enhanced_motion_uses_obvious_tier_duration_and_displacement` |
| 长动效（motionLong） | long（260 / **294ms**） | medium（420 / **231ms**） | **8dp**（保持默认） | **4dp**（保持默认） | long（260）/ medium（420） | `MotionOptionsTest.long_motion_uses_motion_long_tier_and_keeps_default_displacement` |
| 两档叠加 | long（260 / **294ms**） | medium（420 / **231ms**） | **16dp** | **8dp** | long（260）/ medium（420） | `MotionOptionsTest.enhanced_and_long_motion_options_stack`（并断言退场刚度大于进场刚度，退场不慢于进场） |

硬约束核对：

- 位移不超过 Q7 硬上限 16dp；两档叠加仍为 16dp / 8dp；
- 全部 spring `dampingRatio = 1.0f`，无回弹/过冲、无 `tween`、无缩放 >1.0；
- 「增强动效」= Q7 明显档时长（进 medium / 出 short）+ R4 大表面位移（16dp / 8dp）；「长动效」= Q7 `motionLong` 档（进 long 260 / 出 medium 420，符合 R4 进慢退快）；
- 默认关闭时 `MotionPolicy.resolve(MotionOptions())` 与 `Motion.Enter.spec`、`Motion.Exit.spec`、`Motion.Enter.offsetY`、`Motion.Exit.offsetY`、`Motion.shortSpring<IntOffset>()`、`Motion.microSpring<IntOffset>()` 逐字段相等。

## 3. 验收截图（绝对路径，共 8 张新增；另重录 2 张既有金色基线）

设置播放页动效可选项四态（默认态 / 增强动效 / 长动效 / 两档叠加）× 浅色/深色（w400dp）：

- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q18-motion-options/app/src/test/screenshots/q18_motion_default_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q18-motion-options/app/src/test/screenshots/q18_motion_default_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q18-motion-options/app/src/test/screenshots/q18_motion_enhanced_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q18-motion-options/app/src/test/screenshots/q18_motion_enhanced_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q18-motion-options/app/src/test/screenshots/q18_motion_long_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q18-motion-options/app/src/test/screenshots/q18_motion_long_dark_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q18-motion-options/app/src/test/screenshots/q18_motion_both_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q18-motion-options/app/src/test/screenshots/q18_motion_both_dark_w400dp.png`

既有金色基线重录（仅设置播放页新增动效卡片导致外观变化；其余金色零差异）：

- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q18-motion-options/app/src/test/screenshots/q12_settings_playback_back_p050_light_w400dp.png`
- `/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q18-motion-options/app/src/test/screenshots/q12_settings_playback_back_p050_dark_w400dp.png`

## 4. 测试与断言

新增：

- `MotionOptionsTest.default_options_match_current_enter_exit_presets_exactly`
- `MotionOptionsTest.enhanced_motion_uses_obvious_tier_duration_and_displacement`
- `MotionOptionsTest.long_motion_uses_motion_long_tier_and_keeps_default_displacement`
- `MotionOptionsTest.enhanced_and_long_motion_options_stack`
- `MotionOptionsTest.motion_tiers_converge_to_95_percent_at_spec_durations`
- `MotionSpringFactoryTest.long_motion_tier_shares_damping_ratio_and_stiffness_across_factories`
- `DesignPaletteTest.optional_motion_tokens_expose_long_tier_and_enhanced_offsets`
- `SettingsCodecTest.motion_option_keys_default_false_and_parse_boolean`
- `AppSettingsRepositoryTest.motion_option_switches_persist_and_survive_repository_recreation`
- `Q18MotionOptionsTest.motion_switches_default_off_toggle_repository_and_survive_recreation`（真实设置页点击两行开关落库，重建 `AppSettingsRepository`（模拟杀进程重进）后仍保持开启）
- `Q18MotionOptionsTest.motion_switch_copy_exists_in_chinese_and_english`
- `Q18MotionOptionsTest.motion_option_switches_and_wiring_are_locked_in_sources`
- `Q18RedesignScreenshotTest.capture_motion_option_states_light_and_dark`

既有断言更新（等价或更强，未放宽）：

- `SettingsTypographyHierarchyGateTest.legacy_motion_tokens_are_removed_from_settings_sources`：设置页转场旧源码字符串锁定改为锁定 `LocalMotionOptions.current`、`MotionPolicy.resolve(motionOptions)` 与 `transitionMotion.enterSpec/exitSpec/enterOffsetY/exitOffsetY/enterSlideSpec/exitSlideSpec`；默认关闭数值等价由 `MotionOptionsTest` 锁死；仍禁止 `tween(` 与 legacy 动效 token。`Motion.Enter/Exit` 8dp/4dp 与 `shortSpring/microSpring` 既有断言（`MotionSpringFactoryTest`、`DesignPaletteTest`、`PlayerFifteenthRoundStructureTest`、`SettingsPlaybackSwitchCardTest` 等）全部保持原样通过。

## 5. 门禁结果

- `scripts/preflight.sh`：通过（docs-gate、design-adoption-audit、UX 静态审计自测与棘轮、商店素材、版本唯一来源、`testDebugUnitTest`、`lintDebug`）。
- `./gradlew :app:testReleaseUnitTest`：通过。
- `./gradlew :app:connectedDebugAndroidTest`：通过（onewake_verify(AVD) - 15，138 tests，1 skipped，0 failed）。
- `./gradlew :app:verifyRoborazziDebug`：通过（新增 8 张 q18_*，重录 2 张 q12_settings_playback_back_p050_*，其余金色零变化）。
- `./gradlew :app:detekt :app:ktlintCheck`：通过。
- `./gradlew :app:koverXmlReportDebug && python3 scripts/coverage-ratchet.py --check`：通过（total 49.78%，无包低于基线）。
- `./gradlew :app:lintRelease :app:assembleDebug :app:compileDebugAndroidTestKotlin`：通过。
- 开 PR 前已重新 `git fetch` 核对 `origin/main` 仍为 `5995af42`（无新提交），基线基于最新 main 重录一次，无冲突。

## 6. 改动文件清单

主源码：

- `app/src/main/java/com/liyifan/oneframe/ui/theme/Motion.kt`（新增 `long` / `longSpring` / `Enhanced`，既有三档与 Enter/Exit 不变）
- `app/src/main/java/com/liyifan/oneframe/ui/theme/MotionOptions.kt`（新增）
- `app/src/main/java/com/liyifan/oneframe/ui/theme/CLAUDE.md`
- `app/src/main/java/com/liyifan/oneframe/domain/AppSettings.kt`（新增两个布尔设置、键与解析）
- `app/src/main/java/com/liyifan/oneframe/domain/CLAUDE.md`
- `app/src/main/java/com/liyifan/oneframe/data/AppSettingsRepository.kt`（读取、写库、setter、applyBackup）
- `app/src/main/java/com/liyifan/oneframe/data/CLAUDE.md`
- `app/src/main/java/com/liyifan/oneframe/MainActivity.kt`（注入 `LocalMotionOptions`）
- `app/src/main/java/com/liyifan/oneframe/ui/settings/SettingsScreen.kt`（二级页转场经 `MotionPolicy.resolve` 解析）
- `app/src/main/java/com/liyifan/oneframe/ui/settings/SettingsScreenModels.kt`（两个开关回调）
- `app/src/main/java/com/liyifan/oneframe/ui/settings/SettingsPlaybackPage.kt`（`motion-options-card` 两个 `SwitchRow`）
- `app/src/main/java/com/liyifan/oneframe/ui/settings/CLAUDE.md`
- `app/src/main/res/values/strings_settings.xml`
- `app/src/main/res/values-en/strings_settings.xml`

测试与基线：

- `app/build.gradle.kts`（注册 `Q18RedesignScreenshotTest`）
- `app/src/test/java/com/liyifan/oneframe/ui/theme/MotionOptionsTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/ui/theme/MotionSpringFactoryTest.kt`（追加 long 断言）
- `app/src/test/java/com/liyifan/oneframe/ui/theme/DesignPaletteTest.kt`（追加可选 token 断言）
- `app/src/test/java/com/liyifan/oneframe/ui/theme/CLAUDE.md`
- `app/src/test/java/com/liyifan/oneframe/domain/SettingsCodecTest.kt`（追加动效键用例）
- `app/src/test/java/com/liyifan/oneframe/domain/CLAUDE.md`
- `app/src/test/java/com/liyifan/oneframe/data/AppSettingsRepositoryTest.kt`（追加持久化用例）
- `app/src/test/java/com/liyifan/oneframe/data/CLAUDE.md`
- `app/src/test/java/com/liyifan/oneframe/ui/settings/Q18MotionOptionsTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/ui/settings/SettingsTypographyHierarchyGateTest.kt`（转场门禁改为等价更强断言）
- `app/src/test/java/com/liyifan/oneframe/ui/settings/CLAUDE.md`
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q18RedesignScreenshotTest.kt`（新增）
- `app/src/test/java/com/liyifan/oneframe/ui/screenshots/CLAUDE.md`
- `app/src/test/screenshots/q18_motion_{default,enhanced,long,both}_{light,dark}_w400dp.png`（新增 8 张）
- `app/src/test/screenshots/q12_settings_playback_back_p050_{light,dark}_w400dp.png`（重录 2 张）

文档：

- `docs/design-system.md`（3.39：可选动效档位、motionLong 与变更记录）
- `docs/backlog/redesign-2026-12/q18-motion-options-2027-01-01/README.md`（本文件）
