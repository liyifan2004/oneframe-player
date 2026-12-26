# 播放器 chrome 四态 uiautomator bounds 报告（2026-12-26）

设备：Android 36 模拟器（`medium_phone`，1080×2400 @ 420dpi，密度 2.625；竖屏 411×914dp，横屏 914×411dp）。  
系统安全区实测：状态栏顶 inset = 63px = 24.00dp；手势导航栏底 inset = 63px = 24.00dp；无开孔时 O1 基础横向内缩 = 42px = 16.00dp。  
状态：`light` = 应用外观 LIGHT + AMBER（`app_settings.xml theme_mode=light`），`dark` = DARK + AMBER（`theme_mode=dark`）；截图见 `screenshots/`，原始层级 XML 与退出全屏状态见 `bounds/`。  
容器语义资源 id 由 `Modifier.testTag` + 根节点 `testTagsAsResourceId = true` 暴露，用于精确读取三段式各层 bounds。

## 竖屏呼出（`portrait_expanded`）

### light（`light_portrait_expanded.xml`）

| 元素 | left | top | right | bottom | 说明 |
|---|---:|---:|---:|---:|---|
| A1 按钮行 | 42 | 63 | 1038 | 189 | `player_chrome_top_actions` |
| A2 标题块（容器） | 42 | 210 | 1038 | 313 | `player_chrome_top_title` |
| B1 传输控件（容器） | 42 | 1793 | 841 | 1982 | `player_chrome_transport` |
| C1 进度条（容器） | 42 | 2003 | 1038 | 2129 | `player_chrome_progress` |
| C2 时间（容器） | 42 | 2150 | 252 | 2190 | `player_chrome_time` |
| C3 工具按钮行（容器） | 42 | 2211 | 1038 | 2337 | `player_chrome_tools` |
| 工具·队列 | 280 | 2211 | 406 | 2337 | `player_chrome_tool_queue` |
| 工具·倍速 | 438 | 2211 | 564 | 2337 | `player_chrome_tool_speed` |
| 工具·定时 | 596 | 2211 | 722 | 2337 | `player_chrome_tool_timer` |
| 工具·音量 | 754 | 2211 | 880 | 2337 | `player_chrome_tool_volume` |
| 工具·锁定 | 912 | 2211 | 1038 | 2337 | `player_chrome_tool_lock` |
| 标题文本 | 42 | 210 | 187 | 262 | 去扩展名标题 |
| 路径文本 | 42 | 273 | 622 | 313 | 完整路径 |
| 全屏按钮图标 | 650 | 95 | 713 | 158 | `Fullscreen` 进入全屏 |
| 全屏按钮可点击热区 | 618 | 63 | 744 | 189 | 48dp 热区 |

**判据计算（逐条对应规格第 3 节）**

- **F-36**：A1 按钮行 top = 63px = 24.00dp，状态栏 inset = 63px = 24.00dp → 偏差 0.00dp（≤2dp ✓）；A1 bottom = 189；A2 标题块 top = 210（≥ 189 ✓）。标题文本 top = 210px = 80.00dp。
- **F-37（呼出态）**：A2 top = 210 = A1 bottom 189 + 8dp 行距（21px）≈ 210 ✓；字号 17sp / 路径 13sp、alpha 1.0 / 0.88；收起/呼出统一由 `Motion.medium` 驱动位移、缩放、透明度与操作区/遮罩。
- **F-38**：竖屏态全屏按钮为 `Fullscreen`（进入全屏；图标 [650,95][713,158]，48dp 热区 [618,63][744,189]）✓；按钮不依赖窗口能力隐藏或禁用。
- **F-39**：顺序 队列→倍速→定时→音量→锁定；槽位宽 = 126px = 48.00dp（固定 48dp）；相邻间距 = [32, 32, 32, 32]px = [12.19, 12.19, 12.19, 12.19]dp（全部相等 ✓）；最右锁定 right = 1038px，屏幕右边界 1080px − 16dp(42px) = 1038px → 偏差 0.00dp（≤2dp ✓）；整行靠右无居中。
- **F-40**：竖屏传输组按规范并入 C 层最上方靠左：容器 [42,1793][841,1982]，left = 42px = 16.00dp（= 16dp 安全区左边界 ✓），与进度条行距 8dp。
- **F-41 / O1**：进度条 [42,2003][1038,2129]；左内缩 = 42px = 16.00dp，右内缩 = 42px = 16.00dp → 差 0.00dp（≤1dp ✓）；中心 x = 540.0px vs 屏幕中心 540px → 差 0.00dp（≤2dp ✓）。
- **O6**：顶部遮罩 112dp、60% 黑 → 0；底部遮罩 112dp、0 → 60% 黑（`MediaOverlayTokens.scrim = 0.60`）；常驻态无遮罩。  
- **O4**：顶栏图标 24dp、传输次级/步进图标 24dp、主播放键图标 32dp（唯一放大）、工具图标光学尺寸 18dp / 锁定 16dp（AppIcons 24dp 光学网格、1.5dp 线宽），全部热区 ≥48dp。

### dark（`dark_portrait_expanded.xml`）

| 元素 | left | top | right | bottom | 说明 |
|---|---:|---:|---:|---:|---|
| A1 按钮行 | 42 | 63 | 1038 | 189 | `player_chrome_top_actions` |
| A2 标题块（容器） | 42 | 210 | 1038 | 313 | `player_chrome_top_title` |
| B1 传输控件（容器） | 42 | 1793 | 841 | 1982 | `player_chrome_transport` |
| C1 进度条（容器） | 42 | 2003 | 1038 | 2129 | `player_chrome_progress` |
| C2 时间（容器） | 42 | 2150 | 252 | 2190 | `player_chrome_time` |
| C3 工具按钮行（容器） | 42 | 2211 | 1038 | 2337 | `player_chrome_tools` |
| 工具·队列 | 280 | 2211 | 406 | 2337 | `player_chrome_tool_queue` |
| 工具·倍速 | 438 | 2211 | 564 | 2337 | `player_chrome_tool_speed` |
| 工具·定时 | 596 | 2211 | 722 | 2337 | `player_chrome_tool_timer` |
| 工具·音量 | 754 | 2211 | 880 | 2337 | `player_chrome_tool_volume` |
| 工具·锁定 | 912 | 2211 | 1038 | 2337 | `player_chrome_tool_lock` |
| 标题文本 | 42 | 210 | 187 | 262 | 去扩展名标题 |
| 路径文本 | 42 | 273 | 622 | 313 | 完整路径 |
| 全屏按钮图标 | 650 | 95 | 713 | 158 | `Fullscreen` 进入全屏 |
| 全屏按钮可点击热区 | 618 | 63 | 744 | 189 | 48dp 热区 |

**判据计算（逐条对应规格第 3 节）**

- **F-36**：A1 按钮行 top = 63px = 24.00dp，状态栏 inset = 63px = 24.00dp → 偏差 0.00dp（≤2dp ✓）；A1 bottom = 189；A2 标题块 top = 210（≥ 189 ✓）。标题文本 top = 210px = 80.00dp。
- **F-37（呼出态）**：A2 top = 210 = A1 bottom 189 + 8dp 行距（21px）≈ 210 ✓；字号 17sp / 路径 13sp、alpha 1.0 / 0.88；收起/呼出统一由 `Motion.medium` 驱动位移、缩放、透明度与操作区/遮罩。
- **F-38**：竖屏态全屏按钮为 `Fullscreen`（进入全屏；图标 [650,95][713,158]，48dp 热区 [618,63][744,189]）✓；按钮不依赖窗口能力隐藏或禁用。
- **F-39**：顺序 队列→倍速→定时→音量→锁定；槽位宽 = 126px = 48.00dp（固定 48dp）；相邻间距 = [32, 32, 32, 32]px = [12.19, 12.19, 12.19, 12.19]dp（全部相等 ✓）；最右锁定 right = 1038px，屏幕右边界 1080px − 16dp(42px) = 1038px → 偏差 0.00dp（≤2dp ✓）；整行靠右无居中。
- **F-40**：竖屏传输组按规范并入 C 层最上方靠左：容器 [42,1793][841,1982]，left = 42px = 16.00dp（= 16dp 安全区左边界 ✓），与进度条行距 8dp。
- **F-41 / O1**：进度条 [42,2003][1038,2129]；左内缩 = 42px = 16.00dp，右内缩 = 42px = 16.00dp → 差 0.00dp（≤1dp ✓）；中心 x = 540.0px vs 屏幕中心 540px → 差 0.00dp（≤2dp ✓）。
- **O6**：顶部遮罩 112dp、60% 黑 → 0；底部遮罩 112dp、0 → 60% 黑（`MediaOverlayTokens.scrim = 0.60`）；常驻态无遮罩。  
- **O4**：顶栏图标 24dp、传输次级/步进图标 24dp、主播放键图标 32dp（唯一放大）、工具图标光学尺寸 18dp / 锁定 16dp（AppIcons 24dp 光学网格、1.5dp 线宽），全部热区 ≥48dp。

## 竖屏常驻（`portrait_persistent`）

### light（`light_portrait_persistent.xml`）

| 元素 | left | top | right | bottom | 说明 |
|---|---:|---:|---:|---:|---|
| A1 按钮行 | 42 | 63 | 1038 | 189 | `player_chrome_top_actions` |
| A2 标题块（容器） | 42 | 63 | 1038 | 148 | `player_chrome_top_title` |
| C1 进度条（容器） | 42 | 2332 | 1038 | 2337 | `player_chrome_progress` |
| 标题文本 | 42 | 63 | 154 | 103 | 去扩展名标题 |
| 路径文本 | 42 | 114 | 523 | 148 | 完整路径 |

**判据计算（逐条对应规格第 3 节）**

- **F-36**：常驻态 A1 操作区隐藏（alpha 0、不可点），A2 标题块 top = 63px。
- **F-37（常驻态）**：标题文本 top = 63px = 24.00dp，状态栏 inset = 63px = 24.00dp → 偏差 0.00dp（≤2dp ✓）；标题 13sp / 路径 11sp、alpha 0.72 / 0.55（`PlayerPersistentChrome.kt` 常量与单测锁定）；标题贴安全区顶边不进入画面中部；无整宽渐变/阴影（`scrimAlpha = 0`）。
- **F-41 / O1**：进度条 [42,2332][1038,2337]；左内缩 = 42px = 16.00dp，右内缩 = 42px = 16.00dp → 差 0.00dp（≤1dp ✓）；中心 x = 540.0px vs 屏幕中心 540px → 差 0.00dp（≤2dp ✓）。
- **O3**：常驻进度条 [42,2332][1038,2337]，高 5px = 1.90dp（2dp）；安全区底边 = 2400px − 导航栏 inset 63px = 2337px，距安全区底边 0.00dp（≤2dp ✓）。

### dark（`dark_portrait_persistent.xml`）

| 元素 | left | top | right | bottom | 说明 |
|---|---:|---:|---:|---:|---|
| A1 按钮行 | 42 | 63 | 1038 | 189 | `player_chrome_top_actions` |
| A2 标题块（容器） | 42 | 63 | 1038 | 148 | `player_chrome_top_title` |
| C1 进度条（容器） | 42 | 2332 | 1038 | 2337 | `player_chrome_progress` |
| 标题文本 | 42 | 63 | 154 | 103 | 去扩展名标题 |
| 路径文本 | 42 | 114 | 523 | 148 | 完整路径 |

**判据计算（逐条对应规格第 3 节）**

- **F-36**：常驻态 A1 操作区隐藏（alpha 0、不可点），A2 标题块 top = 63px。
- **F-37（常驻态）**：标题文本 top = 63px = 24.00dp，状态栏 inset = 63px = 24.00dp → 偏差 0.00dp（≤2dp ✓）；标题 13sp / 路径 11sp、alpha 0.72 / 0.55（`PlayerPersistentChrome.kt` 常量与单测锁定）；标题贴安全区顶边不进入画面中部；无整宽渐变/阴影（`scrimAlpha = 0`）。
- **F-41 / O1**：进度条 [42,2332][1038,2337]；左内缩 = 42px = 16.00dp，右内缩 = 42px = 16.00dp → 差 0.00dp（≤1dp ✓）；中心 x = 540.0px vs 屏幕中心 540px → 差 0.00dp（≤2dp ✓）。
- **O3**：常驻进度条 [42,2332][1038,2337]，高 5px = 1.90dp（2dp）；安全区底边 = 2400px − 导航栏 inset 63px = 2337px，距安全区底边 0.00dp（≤2dp ✓）。

## 横屏呼出（`landscape_expanded`）

### light（`light_landscape_expanded.xml`）

| 元素 | left | top | right | bottom | 说明 |
|---|---:|---:|---:|---:|---|
| A1 按钮行 | 42 | 63 | 2358 | 189 | `player_chrome_top_actions` |
| A2 标题块（容器） | 42 | 210 | 2358 | 313 | `player_chrome_top_title` |
| B1 传输控件（容器） | 759 | 446 | 1642 | 635 | `player_chrome_transport` |
| C1 进度条（容器） | 42 | 744 | 2358 | 870 | `player_chrome_progress` |
| C2 时间（容器） | 42 | 934 | 252 | 974 | `player_chrome_time` |
| C3 工具按钮行（容器） | 273 | 891 | 2358 | 1017 | `player_chrome_tools` |
| 工具·队列 | 1600 | 891 | 1726 | 1017 | `player_chrome_tool_queue` |
| 工具·倍速 | 1758 | 891 | 1884 | 1017 | `player_chrome_tool_speed` |
| 工具·定时 | 1916 | 891 | 2042 | 1017 | `player_chrome_tool_timer` |
| 工具·音量 | 2074 | 891 | 2200 | 1017 | `player_chrome_tool_volume` |
| 工具·锁定 | 2232 | 891 | 2358 | 1017 | `player_chrome_tool_lock` |
| 标题文本 | 42 | 210 | 187 | 262 | 去扩展名标题 |
| 路径文本 | 42 | 273 | 622 | 313 | 完整路径 |
| 退出全屏按钮图标 | 1970 | 95 | 2033 | 158 | `Exit fullscreen` 退出全屏 |
| 退出全屏可点击热区 | 1938 | 63 | 2064 | 189 | 48dp 热区 |

**判据计算（逐条对应规格第 3 节）**

- **F-36**：A1 按钮行 top = 63px = 24.00dp，状态栏 inset = 63px = 24.00dp → 偏差 0.00dp（≤2dp ✓）；A1 bottom = 189；A2 标题块 top = 210（≥ 189 ✓）。标题文本 top = 210px = 80.00dp。
- **F-37（呼出态）**：A2 top = 210 = A1 bottom 189 + 8dp 行距（21px）≈ 210 ✓；字号 17sp / 路径 13sp、alpha 1.0 / 0.88；收起/呼出统一由 `Motion.medium` 驱动位移、缩放、透明度与操作区/遮罩。
- **F-38**：全屏态存在「退出全屏」控件 `Exit fullscreen`（图标 [1970,95][2033,158]，可点击 48dp 热区 [1938,63][2064,189]）；点击热区中心 `(2001,126)` 后 `dumpsys window displays` 返回 `cur=1080x2400`，`requestedOrientation=SCREEN_ORIENTATION_SENSOR_PORTRAIT`（见 `bounds/light_exit_fullscreen_state.txt`）✓；图标与说明随状态切换。
- **F-39**：顺序 队列→倍速→定时→音量→锁定；槽位宽 = 126px = 48.00dp（固定 48dp）；相邻间距 = [32, 32, 32, 32]px = [12.19, 12.19, 12.19, 12.19]dp（全部相等 ✓）；最右锁定 right = 2358px，屏幕右边界 2400px − 16dp(42px) = 2358px → 偏差 0.00dp（≤2dp ✓）；整行靠右无居中。
- **F-40**：横屏 B1 传输控件容器 [759,446][1642,635]，中心 = (1200.5, 540.5)px；画面中心 = (1200, 540)px → 水平差 0.19dp，垂直差 0.19dp（均 ≤4dp ✓）。
- **F-41 / O1**：进度条 [42,744][2358,870]；左内缩 = 42px = 16.00dp，右内缩 = 42px = 16.00dp → 差 0.00dp（≤1dp ✓）；中心 x = 1200.0px vs 屏幕中心 1200px → 差 0.00dp（≤2dp ✓）。
- **F-42**：横屏呼出态底部渐变遮罩 `BottomBarScrimStops` 高 112dp = 294px（y=786..1080px，96–120dp 内），覆盖时间行（top=934px）与工具行（top=891px）；alpha 随展开分数淡入 ✓。
- **O6**：顶部遮罩 112dp、60% 黑 → 0；底部遮罩 112dp、0 → 60% 黑（`MediaOverlayTokens.scrim = 0.60`）；常驻态无遮罩。  
- **O4**：顶栏图标 24dp、传输次级/步进图标 24dp、主播放键图标 32dp（唯一放大）、工具图标光学尺寸 18dp / 锁定 16dp（AppIcons 24dp 光学网格、1.5dp 线宽），全部热区 ≥48dp。

### dark（`dark_landscape_expanded.xml`）

| 元素 | left | top | right | bottom | 说明 |
|---|---:|---:|---:|---:|---|
| A1 按钮行 | 42 | 63 | 2358 | 189 | `player_chrome_top_actions` |
| A2 标题块（容器） | 42 | 210 | 2358 | 313 | `player_chrome_top_title` |
| B1 传输控件（容器） | 759 | 446 | 1642 | 635 | `player_chrome_transport` |
| C1 进度条（容器） | 42 | 744 | 2358 | 870 | `player_chrome_progress` |
| C2 时间（容器） | 42 | 934 | 252 | 974 | `player_chrome_time` |
| C3 工具按钮行（容器） | 273 | 891 | 2358 | 1017 | `player_chrome_tools` |
| 工具·队列 | 1600 | 891 | 1726 | 1017 | `player_chrome_tool_queue` |
| 工具·倍速 | 1758 | 891 | 1884 | 1017 | `player_chrome_tool_speed` |
| 工具·定时 | 1916 | 891 | 2042 | 1017 | `player_chrome_tool_timer` |
| 工具·音量 | 2074 | 891 | 2200 | 1017 | `player_chrome_tool_volume` |
| 工具·锁定 | 2232 | 891 | 2358 | 1017 | `player_chrome_tool_lock` |
| 标题文本 | 42 | 210 | 187 | 262 | 去扩展名标题 |
| 路径文本 | 42 | 273 | 622 | 313 | 完整路径 |
| 退出全屏按钮图标 | 1970 | 95 | 2033 | 158 | `Exit fullscreen` 退出全屏 |
| 退出全屏可点击热区 | 1938 | 63 | 2064 | 189 | 48dp 热区 |

**判据计算（逐条对应规格第 3 节）**

- **F-36**：A1 按钮行 top = 63px = 24.00dp，状态栏 inset = 63px = 24.00dp → 偏差 0.00dp（≤2dp ✓）；A1 bottom = 189；A2 标题块 top = 210（≥ 189 ✓）。标题文本 top = 210px = 80.00dp。
- **F-37（呼出态）**：A2 top = 210 = A1 bottom 189 + 8dp 行距（21px）≈ 210 ✓；字号 17sp / 路径 13sp、alpha 1.0 / 0.88；收起/呼出统一由 `Motion.medium` 驱动位移、缩放、透明度与操作区/遮罩。
- **F-38**：全屏态存在「退出全屏」控件 `Exit fullscreen`（图标 [1970,95][2033,158]，可点击 48dp 热区 [1938,63][2064,189]）；点击热区中心 `(2001,126)` 后 `dumpsys window displays` 返回 `cur=1080x2400`，`requestedOrientation=SCREEN_ORIENTATION_SENSOR_PORTRAIT`（见 `bounds/dark_exit_fullscreen_state.txt`）✓；图标与说明随状态切换。
- **F-39**：顺序 队列→倍速→定时→音量→锁定；槽位宽 = 126px = 48.00dp（固定 48dp）；相邻间距 = [32, 32, 32, 32]px = [12.19, 12.19, 12.19, 12.19]dp（全部相等 ✓）；最右锁定 right = 2358px，屏幕右边界 2400px − 16dp(42px) = 2358px → 偏差 0.00dp（≤2dp ✓）；整行靠右无居中。
- **F-40**：横屏 B1 传输控件容器 [759,446][1642,635]，中心 = (1200.5, 540.5)px；画面中心 = (1200, 540)px → 水平差 0.19dp，垂直差 0.19dp（均 ≤4dp ✓）。
- **F-41 / O1**：进度条 [42,744][2358,870]；左内缩 = 42px = 16.00dp，右内缩 = 42px = 16.00dp → 差 0.00dp（≤1dp ✓）；中心 x = 1200.0px vs 屏幕中心 1200px → 差 0.00dp（≤2dp ✓）。
- **F-42**：横屏呼出态底部渐变遮罩 `BottomBarScrimStops` 高 112dp = 294px（y=786..1080px，96–120dp 内），覆盖时间行（top=934px）与工具行（top=891px）；alpha 随展开分数淡入 ✓。
- **O6**：顶部遮罩 112dp、60% 黑 → 0；底部遮罩 112dp、0 → 60% 黑（`MediaOverlayTokens.scrim = 0.60`）；常驻态无遮罩。  
- **O4**：顶栏图标 24dp、传输次级/步进图标 24dp、主播放键图标 32dp（唯一放大）、工具图标光学尺寸 18dp / 锁定 16dp（AppIcons 24dp 光学网格、1.5dp 线宽），全部热区 ≥48dp。

## 横屏常驻（`landscape_persistent`）

### light（`light_landscape_persistent.xml`）

| 元素 | left | top | right | bottom | 说明 |
|---|---:|---:|---:|---:|---|
| A1 按钮行 | 42 | 63 | 2358 | 189 | `player_chrome_top_actions` |
| A2 标题块（容器） | 42 | 63 | 2358 | 148 | `player_chrome_top_title` |
| C1 进度条（容器） | 42 | 1012 | 2358 | 1017 | `player_chrome_progress` |
| 标题文本 | 42 | 63 | 154 | 103 | 去扩展名标题 |
| 路径文本 | 42 | 114 | 523 | 148 | 完整路径 |

**判据计算（逐条对应规格第 3 节）**

- **F-36**：常驻态 A1 操作区隐藏（alpha 0、不可点），A2 标题块 top = 63px。
- **F-37（常驻态）**：标题文本 top = 63px = 24.00dp，状态栏 inset = 63px = 24.00dp → 偏差 0.00dp（≤2dp ✓）；标题 13sp / 路径 11sp、alpha 0.72 / 0.55（`PlayerPersistentChrome.kt` 常量与单测锁定）；标题贴安全区顶边不进入画面中部；无整宽渐变/阴影（`scrimAlpha = 0`）。
- **F-41 / O1**：进度条 [42,1012][2358,1017]；左内缩 = 42px = 16.00dp，右内缩 = 42px = 16.00dp → 差 0.00dp（≤1dp ✓）；中心 x = 1200.0px vs 屏幕中心 1200px → 差 0.00dp（≤2dp ✓）。
- **O3**：常驻进度条 [42,1012][2358,1017]，高 5px = 1.90dp（2dp）；安全区底边 = 1080px − 导航栏 inset 63px = 1017px，距安全区底边 0.00dp（≤2dp ✓）。

### dark（`dark_landscape_persistent.xml`）

| 元素 | left | top | right | bottom | 说明 |
|---|---:|---:|---:|---:|---|
| A1 按钮行 | 42 | 63 | 2358 | 189 | `player_chrome_top_actions` |
| A2 标题块（容器） | 42 | 63 | 2358 | 148 | `player_chrome_top_title` |
| C1 进度条（容器） | 42 | 1012 | 2358 | 1017 | `player_chrome_progress` |
| 标题文本 | 42 | 63 | 154 | 103 | 去扩展名标题 |
| 路径文本 | 42 | 114 | 523 | 148 | 完整路径 |

**判据计算（逐条对应规格第 3 节）**

- **F-36**：常驻态 A1 操作区隐藏（alpha 0、不可点），A2 标题块 top = 63px。
- **F-37（常驻态）**：标题文本 top = 63px = 24.00dp，状态栏 inset = 63px = 24.00dp → 偏差 0.00dp（≤2dp ✓）；标题 13sp / 路径 11sp、alpha 0.72 / 0.55（`PlayerPersistentChrome.kt` 常量与单测锁定）；标题贴安全区顶边不进入画面中部；无整宽渐变/阴影（`scrimAlpha = 0`）。
- **F-41 / O1**：进度条 [42,1012][2358,1017]；左内缩 = 42px = 16.00dp，右内缩 = 42px = 16.00dp → 差 0.00dp（≤1dp ✓）；中心 x = 1200.0px vs 屏幕中心 1200px → 差 0.00dp（≤2dp ✓）。
- **O3**：常驻进度条 [42,1012][2358,1017]，高 5px = 1.90dp（2dp）；安全区底边 = 1080px − 导航栏 inset 63px = 1017px，距安全区底边 0.00dp（≤2dp ✓）。

## 附加：开孔模拟（O1 对称内缩验证，横屏呼出）

模拟系统 `display.cutout.emulation.tall`：横屏左侧开孔 inset = 126px = 48dp，右侧 0。  

| 元素 | bounds | 判据计算 |
|---|---|---|
| A1 按钮行 | [168,63][2232,189] | top 63px = 24.00dp = 状态栏 inset ✓ |
| B1 传输控件 | [759,446][1642,635] | 中心 (1200.5,540.5) vs 屏幕中心 (1200,540) → 差 0.19dp / 0.19dp ✓ |
| C1 进度条 | [168,744][2232,870] | 左内缩 168px = 64.00dp，右内缩 168px = 64.00dp，均 = max(48dp,0)+16dp = 64dp；差 0.00dp；中心 x 1200.0 vs 1200 → 0.00dp ✓ |
| 工具·锁定（最右） | [2106,891][2232,1017] | right = 2232px = 2400 − (48dp+16dp)×2.625 = 2232px ✓ |

O2/O3：横屏顶部 inset 取 max(状态栏, cutout 顶) = 24dp，底部取导航栏 24dp；左右对称由 `resolvePlayerChromeInsets` 以 `max(leftInset, rightInset) + 16dp` 计算。

## 三条根因说明

### 1. 全屏回不去（F-38）
- **主因**：`MainActivity.attachBaseContext(newBase.withAppLocale())` 用 `Context.createConfigurationContext` 包装 Activity 基上下文；在 Manifest `configChanges` 不重建 Activity 的前提下，旋转后系统只更新 `Activity.mCurrentConfig`，包装上下文的 `Resources.configuration` 仍停留在启动时的竖屏值（`dumpsys activity top` 实测 `mCurrentConfig=w914dp h411dp land` 而 `mLastConfigurationFromResources=w411dp h914dp port`）。Compose `LocalConfiguration` / `rememberAppWindowSize()` 因此仍报告竖屏：全屏按钮保持「进入全屏」图标（点击仍请求横屏），顶部/底部也仍按竖屏排版，表现为「没法回去」。
- **叠加缺陷**：顶栏 `fullscreenAllowed` 每次用 `canApplyPlayerOrientation(当前窗口)` 重算，大屏/分屏/PiP 时按钮直接消失；`PlayerScreenActions.toggleFullscreenOrientation` 连退出全屏也走同一允许判定；`PlayerOrientationEffects` 在判定不可应用时把 `requestedOrientation` 重置为 `UNSPECIFIED`，吞掉显式会话覆盖。
- **根治**：① `MainActivity.onConfigurationChanged` 用 `AppLocale.localizedConfiguration(this, newConfig)` 把新配置叠加应用语言后写回包装上下文 `Resources` 并 `dispatchConfigurationChanged`，让旋转后 `rememberAppWindowSize()` 与 Compose 配置同步（无临时开关）；② 顶栏全屏按钮对视频且非 TV 恒显示可点击，仅按真实横屏状态切换 `Exit fullscreen` 图标/说明；③ 退出全屏（`isLandscape=true`）跳过 `canApplyPlayerOrientation` 判定恒请求 `SCREEN_ORIENTATION_SENSOR_PORTRAIT`，仅进入全屏检查窗口能力；④ `applyRequestedOrientation` 优先应用显式 `sessionOverride`，不再被 `UNSPECIFIED` 重置。
- **验证**：全屏态点击 `Exit fullscreen` 后 `cur=1080x2400`、`requestedOrientation=SCREEN_ORIENTATION_SENSOR_PORTRAIT`，播放不中断。

### 2. 横屏 chrome 偏一侧（F-41 / F-39 居中）
- **主因 A（开孔单侧内缩）**：底部控制层 `playerBottomChromeInsets` 自定义 layout 分别取 `max(displayCutout, navigationBars)` 的 left/right，只按单侧 cutout 内缩；视频 Surface 不消费 inset，整窗居中，左侧前置摄像头时 chrome 整体右偏、与视频不同心。顶部栏走 `appTopSafeInsets()` 的 `union(displayCutout).only(Horizontal)`，同样单侧。
- **主因 B（窗口方向陈旧）**：与第 1 条同源的 `Resources.configuration` 不更新，横屏仍走竖屏底栏布局（时间/工具上下拆行、控制组贴底偏移），加剧不对称。
- **根治**：删除 `playerBottomChromeInsets` 与顶栏单侧 cutout 用法；三段式统一经 `resolvePlayerChromeInsets` 计算 `horizontal = max(leftInset, rightInset) + 16dp` 并同时应用到 A1/A2、B1、C1/C2/C3；工具槽位固定 48dp、12dp 等间距、整行靠右。
- **验证**：无开孔时左右均 42px；开孔模拟（左 48dp）时左右均 168px，进度条中心恒为屏幕中心 1200px（偏差 0.5px = 0.19dp）。

### 3. 横屏传输控件偏上（F-40）
- **主因**：`PlayerVideoCenterControlsLayer` 只在 `isLandscape=true` 分支用 `Alignment.Center`；由于第 1 条的窗口方向陈旧，横屏实际走了竖屏分支 `Alignment.BottomCenter + navigationBarsPadding + offset(-portraitCenterControlsBottomPaddingDp(底栏实测高度))`（`max(实测底栏+16dp, 148dp)`），控件位置由底栏高度反推而非画面中心，在用户设备上落点偏上约 9%。
- **根治**：修复窗口尺寸来源后横屏分支真正执行 `Modifier.align(Alignment.Center)`（0dp offset、无 navigationBarsPadding、不依赖底栏高度）；竖屏传输组按规范移入 C 层最上方靠左（不挂手势屏障，空白处仍可单击收起）。
- **验证**：横屏呼出态传输控件 bounds `[759,446][1642,635]`，中心 `(1200.5,540.5)`，与画面中心 `(1200,540)` 相差 0.5px = 0.19dp（≤4dp 判据）。

## Roborazzi 基线重录
- 基于最新 `origin/main`（`33b7b8b1`）执行 `./gradlew :app:recordRoborazziDebug --tests "com.liyifan.oneframe.ui.screenshots.GoldenScreenshotTest"` 重录；只更新播放器 chrome 相关 PNG（竖屏/横屏 呼出/常驻/锁定/解锁、视频控制层、音频播放页），未手工拼接二进制。
- 基线目录：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/player-chrome/app/src/test/screenshots/`（文件如 `player_video_expanded_light_w400dp.png`、`player_video_persistent_rounded_light_w400dp.png`、`player_landscape_expanded_light_w800dp.png`、`player_landscape_persistent_light_w800dp.png` 及对应 `_dark` 版本）。
