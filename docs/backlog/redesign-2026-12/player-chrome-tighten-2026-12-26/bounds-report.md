# 播放器底栏收紧成「簇」四态 bounds 与证据报告（2026-12-26）

设备：Android 36 模拟器（`medium_phone`，1080×2400 @ 420dpi，密度 2.625；竖屏 411.43dp × 914.29dp，横屏 914.29dp × 411.43dp）。  
系统安全区实测：状态栏顶 inset = 63px = 24.00dp；手势导航栏底 inset = 63px = 24.00dp；无横向开孔时 O1 基础内缩 = 42px = 16.00dp。  
状态：`light` = 应用外观 LIGHT + AMBER（`app_settings.xml theme_mode=light`），`dark` = DARK + AMBER（`theme_mode=dark`）。视频覆盖层使用固定 `MediaOverlayTokens`，因此 light 与 dark 的四态 chrome 几何 bounds **完全一致**（仅状态栏时钟与视频帧不同）；原始层级 XML 见 `bounds/`，截图见 `screenshots/`。  
入口：`adb shell am start -a android.intent.action.VIEW -d content://media/external/video/media/309 -t video/mp4 com.liyifan.oneframe/.MainActivity`（外部媒体 `sample.mp4`，20:00）；持久化标题与进度条开关均为默认 `true`。

## 竖屏呼出（`portrait_expanded`）

light / dark 实测一致（`light_portrait_expanded.xml`、`dark_portrait_expanded.xml`）。

| 元素 | left | top | right | bottom | 说明 |
|---|---:|---:|---:|---:|---|
| A1 按钮行 | 42 | 63 | 1038 | 189 | `player_chrome_top_actions` |
| A2 标题块（容器） | 42 | 210 | 1038 | 313 | `player_chrome_top_title` |
| B1 传输控件（容器） | 42 | 1793 | 801 | 1982 | `player_chrome_transport` |
| C1 进度条（容器） | 42 | 2003 | 1038 | 2129 | `player_chrome_progress` |
| C2 时间（容器） | 42 | 2150 | 252 | 2190 | `player_chrome_time` |
| C3 工具按钮行（容器） | 42 | 2211 | 1038 | 2337 | `player_chrome_tools` |
| 工具·队列 | 364 | 2211 | 490 | 2337 | `player_chrome_tool_queue` |
| 工具·倍速 | 501 | 2211 | 627 | 2337 | `player_chrome_tool_speed` |
| 工具·定时 | 638 | 2211 | 764 | 2337 | `player_chrome_tool_timer` |
| 工具·音量 | 775 | 2211 | 901 | 2337 | `player_chrome_tool_volume` |
| 工具·锁定 | 912 | 2211 | 1038 | 2337 | `player_chrome_tool_lock` |
| 顶栏·返回热区 | 42 | 63 | 168 | 189 | 48dp |
| 顶栏·全屏热区 | 638 | 63 | 764 | 189 | `Fullscreen`，48dp |
| 顶栏·画中画热区 | 775 | 63 | 901 | 189 | 48dp |
| 顶栏·设置热区 | 912 | 63 | 1038 | 189 | 48dp |
| 传输·上一首热区 | 42 | 1825 | 168 | 1951 | 48dp |
| 传输·快退热区 | 179 | 1819 | 316 | 1956 | 52.19dp 宽步进胶囊 |
| 传输·播放暂停热区 | 327 | 1793 | 516 | 1982 | 72dp 主播放键 |
| 传输·快进热区 | 527 | 1819 | 664 | 1956 | 52.19dp 宽步进胶囊 |
| 传输·下一首热区 | 675 | 1825 | 801 | 1951 | 48dp |
| 标题文本 | 42 | 210 | 187 | 262 | 去扩展名标题 |
| 路径文本 | 42 | 273 | 622 | 313 | 完整路径 |

**判据计算**

- **F-36**：A1 top = 63px = 24.00dp（状态栏 inset 24.00dp，偏差 0.00dp ≤ 2dp ✓）；A1 bottom = 189，A2 top = 210 ≥ 189 ✓。
- **F-37（呼出态）**：A2 top = 210 = A1 bottom 189 + 21px（8dp）✓；字号 17sp / 13sp、alpha 1.0 / 0.88。
- **F-38**：竖屏为 `Fullscreen` 图标 [670,95][733,158]，热区 [638,63][764,189]；恒可见可点击 ✓。
- **F-39**：顺序 队列→倍速→定时→音量→锁定；槽位宽 = 126px = 48.00dp；相邻间距 = 11px = 4.19dp（4dp 在 2.625 密度取整），四处全部相等 ✓；最右锁定 right = 1038px = 1080px − 42px（16dp），偏差 0.00dp（≤2dp ✓）；整行靠右无居中。
- **F-40**：竖屏传输组并入 C 层最上方靠左：容器 [42,1793][801,1982]，left = 42px = 16.00dp ✓；传输按钮热区间距 = 11px = 4.19dp 等距 ✓；与进度条行距 21px = 8.00dp ✓。
- **F-41 / O1**：进度条 [42,2003][1038,2129]；左右内缩均 42px = 16.00dp，差 0.00dp ✓；中心 x = 540.0px = 屏幕中心 540px ✓。
- **O7**：组内 4dp（取整 4.19dp）、行间 8dp（21px）；时间行与工具行在 411dp 可用宽 379dp < 400dp 下拆行，`bottomRowGap` 实测 2211 − 2190 = 21px = 8.00dp ✓。
- **O4**：工具槽位 48dp；图标 24dp 网格、18dp/16dp 光学尺寸；全部热区 ≥ 48dp ✓。

## 竖屏常驻（`portrait_persistent`）

light / dark 实测一致（`light_portrait_persistent.xml`、`dark_portrait_persistent.xml`）。

| 元素 | left | top | right | bottom | 说明 |
|---|---:|---:|---:|---:|---|
| A2 标题块（容器） | 42 | 63 | 1038 | 148 | `player_chrome_top_title` |
| C1 进度条（容器） | 42 | 2332 | 1038 | 2337 | `player_chrome_progress` |
| 标题文本 | 42 | 63 | 154 | 103 | 去扩展名标题 |
| 路径文本 | 42 | 114 | 523 | 148 | 完整路径 |

**判据计算**

- **F-36**：常驻态 A1 退出无障碍树且不可交互，A2 top = 63px。
- **F-37（常驻态）**：标题 top = 63px = 24.00dp = 状态栏 inset（偏差 0.00dp ✓）；标题 13sp / 路径 11sp、alpha 0.72 / 0.55；无整宽遮罩或阴影（`scrimAlpha = 0`）。
- **F-41 / O1**：进度条容器 [42,2332][1038,2337]（左右内缩 42px = 16.00dp，中心 x = 540.0px ✓）。**P5b 实测口径修正（2026-12-28）**：容器 bounds 不等于细条绘制宽度；旧版在容器 16dp 内缩之上又叠加常驻圆角内缩（实测细条只绘于 79..1000），常驻两端比呼出各多内缩约 14dp。P5b 起呼出与常驻统一为同一内缩 `max(16dp, 屏幕底部圆角半径 + 4dp；读不到兜底 16dp)`：本机圆角安全区小于 16dp，细条轨道与容器同宽（自 42px 起、至 1038px 止，左右各 42px = 16.00dp）；两端 3dp 描边圆环外缘约在 34..1046px（距屏幕边约 13dp），端点圆点填充取轨道色。Roborazzi xhdpi 像素实测：兜底 16dp 档轨道起点 32px、圆环外缘 26px；固定 36dp 圆角档轨道起点 80px、圆环外缘 74px。
- **O3**：常驻细条高 5px = 1.90dp（2dp），bottom = 2337px = 2400 − 63px 导航栏 inset，距安全区底边 0.00dp ✓。

## 横屏呼出（`landscape_expanded`）

light / dark 实测一致（`light_landscape_expanded.xml`、`dark_landscape_expanded.xml`）。

| 元素 | left | top | right | bottom | 说明 |
|---|---:|---:|---:|---:|---|
| A1 按钮行 | 42 | 63 | 2358 | 189 | `player_chrome_top_actions` |
| A2 标题块（容器） | 42 | 210 | 2358 | 313 | `player_chrome_top_title` |
| B1 传输控件（容器） | 759 | 446 | 1642 | 635 | `player_chrome_transport` |
| C1 进度条（容器） | 42 | 744 | 2358 | 870 | `player_chrome_progress` |
| C2 时间（容器） | 42 | 934 | 252 | 974 | `player_chrome_time` |
| C3 工具按钮行（容器） | 273 | 891 | 2358 | 1017 | `player_chrome_tools` |
| 工具·队列 | 1684 | 891 | 1810 | 1017 | `player_chrome_tool_queue` |
| 工具·倍速 | 1821 | 891 | 1947 | 1017 | `player_chrome_tool_speed` |
| 工具·定时 | 1958 | 891 | 2084 | 1017 | `player_chrome_tool_timer` |
| 工具·音量 | 2095 | 891 | 2221 | 1017 | `player_chrome_tool_volume` |
| 工具·锁定 | 2232 | 891 | 2358 | 1017 | `player_chrome_tool_lock` |
| 顶栏·退出全屏热区 | 1958 | 63 | 2084 | 189 | `Exit fullscreen`，48dp |
| 顶栏·画中画热区 | 2095 | 63 | 2221 | 189 | 48dp |
| 顶栏·设置热区 | 2232 | 63 | 2358 | 189 | 48dp |
| 退出全屏图标 | 1990 | 95 | 2053 | 158 | `Exit fullscreen` |
| 传输·上一首热区 | 759 | 478 | 885 | 604 | 48dp |
| 传输·快退热区 | 927 | 472 | 1064 | 609 | 52.19dp |
| 传输·播放暂停热区 | 1106 | 446 | 1295 | 635 | 72dp |
| 传输·快进热区 | 1337 | 472 | 1474 | 609 | 52.19dp |
| 传输·下一首热区 | 1516 | 478 | 1642 | 604 | 48dp |
| 标题文本 | 42 | 210 | 187 | 262 | 去扩展名标题 |
| 路径文本 | 42 | 273 | 622 | 313 | 完整路径 |

**判据计算**

- **F-36**：A1 top = 63px = 24.00dp ✓；A1 bottom 189，A2 top 210 ✓。
- **F-38**：全屏态存在 `Exit fullscreen` 图标 [1990,95][2053,158]，热区 [1958,63][2084,189]；点击热区中心后 `dumpsys window displays` 返回 `cur=1080x2400`、`ROTATION_0`，`requestedOrientation=SCREEN_ORIENTATION_SENSOR_PORTRAIT`（见 `bounds/{light,dark}_exit_fullscreen_state.txt`）✓；现场截图见 `screenshots/{light,dark}_exit_fullscreen_portrait.png`。
- **F-39**：工具槽位 126px = 48.00dp；间距 11px = 4.19dp 全部相等 ✓；最右锁定 right = 2358px = 2400 − 42px（16dp），偏差 0.00dp ✓。
- **F-40**：B1 容器 [759,446][1642,635]，中心 = (1200.5, 540.5)px；屏幕中心 = (1200, 540)px → 水平差 0.5px = 0.19dp、垂直差 0.5px = 0.19dp（≤ 4dp ✓）。横屏画面层传输组间 `centerControlGap` 保持 16dp（热区间距 42px = 16.00dp）；本轮拍板只收紧 8dp → 4dp（竖屏）。
- **F-41 / O1**：进度条 [42,744][2358,870]；左右内缩均 42px = 16.00dp，差 0.00dp ✓；中心 x = 1200.0px = 屏幕中心 1200px ✓。
- **F-42**：横屏呼出态底部 `BottomBarScrimStops` 渐变遮罩 112dp 覆盖时间（top 934）与工具（top 891）行；真实合成证据见 `evidence/player_evidence_progress_{30,85}_white_scrim_dark_w800dp.png`。
- **A1 / O7**：右侧三按钮热区宽度均 126px = 48dp，间距 11px = 4.19dp 等距 ✓；顶栏图标中心距 137px = 52.19dp。
- **O7 行间**：时间右边界 252 与工具容器左边界 273 间距 21px = 8.00dp ✓。

## 横屏常驻（`landscape_persistent`）

light / dark 实测一致（`light_landscape_persistent.xml`、`dark_landscape_persistent.xml`）。

| 元素 | left | top | right | bottom | 说明 |
|---|---:|---:|---:|---:|---|
| A2 标题块（容器） | 42 | 63 | 2358 | 148 | `player_chrome_top_title` |
| C1 进度条（容器） | 42 | 1012 | 2358 | 1017 | `player_chrome_progress` |
| 标题文本 | 42 | 63 | 154 | 103 | 去扩展名标题 |
| 路径文本 | 42 | 114 | 523 | 148 | 完整路径 |

**判据计算**

- **F-36 / F-37**：常驻标题 top = 63px = 24.00dp（偏差 0.00dp ✓），13sp/11sp、0.72/0.55，无整宽遮罩。
- **F-41 / O1**：进度条左右内缩均 42px = 16.00dp，中心 x = 1200.0px ✓。
- **O3**：常驻细条高 5px = 1.90dp，bottom = 1017px = 1080 − 63px 导航栏 inset，距安全区底边 0.00dp ✓。

## 7.2 / 7.4 追加判据实测（2026-12-26）

| 判据 | 实测值 | 结论 |
|---|---|---|
| 工具组 `utilityButtonSpacing` = 4dp | 硬编码 `Spacing.s4`；竖屏/横屏实测相邻热区间距 11px = 4.19dp（2.625 密度取整） | ✓ |
| 竖屏传输组 `centerControlGap` 8dp → 4dp | 热区间距 11px = 4.19dp（横屏保持 16dp = 42px） | ✓ |
| 顶栏右侧三按钮 `actionButtonSpacing` 8dp → 4dp | 竖屏与横屏热区间距均 11px = 4.19dp | ✓ |
| 行间 `bottomRowGap` 保持 8dp | 竖屏时间行底 2190 → 工具行顶 2211 = 21px = 8.00dp | ✓ |
| 槽位保持 48dp | 所有工具/顶栏按钮热区宽高 ≥ 126px = 48.00dp | ✓ |
| 最右按钮 right = 安全区右边界 − 16dp（±2dp） | 竖屏 1038px = 1080 − 42；横屏 2358px = 2400 − 42；偏差 0.00dp | ✓ |
| 组内相邻图标中心距 = 52dp（±1dp） | 竖屏工具中心 427/564/701/838/975px，间距 137px = 52.19dp；横屏同 52.19dp；Robolectric 渲染实测 52.0dp | ✓ |
| 竖屏工具组总宽 ≤ 屏宽 45%（400dp 下 ≤ 180dp） | 外框总宽 = 1038 − 364 = 674px = 256.76dp = 屏宽 411.43dp 的 **62.41%**（400dp 下 64.19%） | ✗ **与硬要求冲突** |
| 倍速胶囊 1.0× / 1.2× / 4.0× 三态宽度相同（±1dp） | Robolectric 渲染实测三态均为 48.00dp（`PlayerUtilityButtonRowWidthTest#speed_capsule_width_is_identical_for_1_0_1_2_and_4_0`）；现场 1x 槽位 126px = 48.00dp | ✓ |

**关于「竖屏工具组总宽 ≤ 45%」的冲突说明**：硬要求同时规定 5 个工具按钮与槽位保持 48dp，5 × 48dp + 4 × 4dp = **256dp**；在 400dp 屏宽下最小即占 **64.0%**，已超过 180dp 上限，几何上无法同时满足。本轮未删减按钮、未缩小槽位、未违反硬要求 1；实测值如实上报，待主控决定修正判据、删减工具或改变槽位规则。

## 7.3 六项证据截图

| 项 | 证据文件（`evidence/`） | 说明 |
|---|---|---|
| 1 激活态 · 倍速 ≠ 1.0 | `player_evidence_active_speed_dark_w800dp.png` | 2x 激活：倍速文字与 `accentSoft` 胶囊底使用 `appDesignPalette.accent` / `accentSoft` |
| 1 激活态 · 定时已设 | `player_evidence_active_timer_dark_w800dp.png` | 定时 `15:00`：定时行图标与工具行定时图标使用 accent，其余工具保持中性 |
| 1 激活态 · 锁定已开 | `player_evidence_active_lock_dark_w800dp.png` | `controlsLocked=true` 渲染态下锁定图标使用 accent（生产态锁定时底栏隐藏，本图为 O5 颜色契约证据） |
| 2 常驻细条 · 纯白帧 | `player_evidence_persistent_white_frame_dark_w800dp.png` | 2dp 常驻细条叠在纯白 `#FFFFFF` 上：38% 白轨道与纯白填充同底色 1:1，整体不可见（既有行为，本轮不改行为，如实出图） |
| 2 常驻细条 · 暗画面 | `player_evidence_persistent_dark_frame_dark_w800dp.png` | 2dp 常驻细条叠在 `#0F0E0D` 上清晰可辨 |
| 3 真实底栏遮罩合成帧 | `player_evidence_progress_30_white_scrim_dark_w800dp.png`、`player_evidence_progress_85_white_scrim_dark_w800dp.png` | 经真实 `PlayerVideoBottomControlsLayer` 的 112dp `BottomBarScrimStops` 渐变遮罩 + 真实 `PlayerBottomControlsLive` 合成在纯白帧上 |
| 4 退出全屏现场帧 | `screenshots/dark_exit_fullscreen_portrait.png`、`screenshots/light_exit_fullscreen_portrait.png` | 横屏点击 `Exit fullscreen` 后回到竖屏（rotation=0、requestedOrientation=SENSOR_PORTRAIT）现场截图 |
| 5 进度条两态 | `player_evidence_progress_30_white_scrim_dark_w800dp.png`（30%）、`player_evidence_progress_85_white_scrim_dark_w800dp.png`（85%） | 同一白色合成帧下进度条填充 30% / 85% 两态（暗中带遮罩） |
| 6 legacy1 / legacy2 dark 与 light 逐字节相同 | 说明见下 | 确认是同一渲染，不改图 |

### legacy1 / legacy2 dark 与 light 逐字节相同的原因

- 复算指纹：`legacy1_top_bar_pure_white_frame_dark.png` 与 `legacy1_top_bar_pure_white_frame_light.png` 同为 `ca3a4e7d…`；`legacy2_persistent_progress_{black,dark}_frame_dark.png` 与对应 `_light.png` 分别同为 `376f3832…`、`05b9cf86…`。它们确实是同一渲染结果，不是误拷贝。
- 原因：这些证据只包含视频覆盖层 chrome（顶栏渐变、常驻标题、常驻 2dp 细进度条）与纯白/黑/暗画面底。视频覆盖层颜色来自固定 `MediaOverlayTokens`（纯白/黑半透明）与 `MediaOverlayTokens.SubtitlePreviewBackground`，不读取 `appDesignPalette` 的浅/深主题；因此切换 LIGHT / DARK 外观不会改变任何像素。
- 对照：`legacy1_top_bar_landscape_expanded_{dark,light}.png` 指纹不同（`9ee5fedc…` vs `846a3021…`），因为该图含激活定时行与定时工具图标，使用 `appDesignPalette.accent`（AMBER 浅色 `#B05008`、深色 `#F07A2E`），随明暗变化。本轮四态截图同为中性态，light/dark 画面底与 chrome 一致，仅系统状态栏时钟/视频帧进度不同。
- 结论：无需修正 legacy1 纯白帧与 legacy2 的重复文件；它们恰好证明视频覆盖层不受应用浅深主题影响。今后若需区分 light/dark，应选含 accent 激活态的画面。

## 重录与验证

- 证据截图由 `PlayerChromeEvidenceScreenshotTest`（Robolectric + Roborazzi，`w800dp-h400dp-land-xhdpi`，深色 AMBER）生成，并复制到本目录 `evidence/`。
- 四态现场截图与 XML 由上述模拟器命令实采；`light`/`dark` 通过 `app_settings.xml` 的 `theme_mode` 切换。
- 规格原文：`docs/backlog/redesign-2026-12/09-player-chrome-2026-12-26.md` 第 7 节；旧四态基线：`docs/backlog/redesign-2026-12/player-chrome-2026-12-26/`。
