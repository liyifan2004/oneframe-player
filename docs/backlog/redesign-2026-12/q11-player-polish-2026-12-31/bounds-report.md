# Q11 逐项实测与相对边界（xhdpi，2px = 1dp）

测量口径：读取 `app/src/test/screenshots/q11_*` 已录制 PNG（`Q11PlayerPolishPixelTest` 普通单测逐像素门禁 + 开发期脚本复核），结合 `Q11PlayerPolishTest` 的 Compose 语义 bounds 测距。所有空间结论均给出元素之间的相对边界（差值），不只看单元素绝对位置。

## 1. G-30 手势后撤销入口

### 1.1 画面差异区域与相对边界（800×1600px，400×800dp）

| 主题 | 状态 | 可见帧 vs 消失帧差异 bbox（px） | 视觉胶囊尺寸（px / dp） | 右缘对齐内容盒右缘 768px | 底边与常驻细进度条/传输组相对边界 |
|---|---|---|---|---|---|
| 浅 | 常驻收起（细条） | (620,1501)..(767,1570)，9370 px | 148×70 / 74×35dp | 767+1=768px，差 **0px** | 胶囊底边 1570px（785dp）与常驻细条上沿 1596px（798dp）差 **26px = 13dp**；触点盒底边 1584px（792dp）与细条上沿差 **12px = 6dp**，不重叠 |
| 深 | 常驻收起（细条） | (620,1501)..(767,1570)，9345 px | 148×70 / 74×35dp | 差 **0px** | 同上（几何一致，仅胶囊底色随主题） |
| 浅 | 展开底栏 | (620,1133)..(767,1202)，9370 px | 148×70 / 74×35dp | 差 **0px** | 胶囊底边 1202px（601dp）与竖屏传输组上沿 1232px（616dp）差 **30px = 15dp**；触点盒底边 1216px 与传输组上沿差 **16px = 8.0dp**；距进度条槽位上沿 1392px 差 190px（95dp） |
| 深 | 展开底栏 | (620,1133)..(767,1202)，9345 px | 148×70 / 74×35dp | 差 **0px** | 同上 |

Compose 语义 bounds 实测（`Q11PlayerPolishTest.undo_entry_clears_persistent_progress_and_expanded_bottom_bar`）：
- 收起态：撤销入口触点底边 ≤ 常驻进度条 `PLAYER_CHROME_PROGRESS_TAG` 上沿；右缘对齐内容盒右缘 384dp（±1dp）。
- 展开态：`transport.top − undo.bottom = 8.0dp`（容差 ±1dp）；撤销入口底边同时高于进度条槽位上沿。
- 消失帧该位置像素恢复为画面底色 (94,89,83)，差异为 0。

### 1.2 行为

| 判据 | 实测 | 证据 |
|---|---|---|
| 手势改变进度后出现撤销入口 | 逐秒位移、双击累加、横向拖动结束时经 `SeekUndoRecorder` 输出手势前位置并生成 `PlayerSeekUndoOffer` | `Q11PlayerPolishTest.seek_undo_recorder_tracks_step_accumulation_and_drag` |
| 点击后回到手势前进度 | 点击「撤销」回调 `onUndo(320000)` 后调用 `actions.undoGestureSeek(320000)` 回到手势前位置 | `undo_entry_detail_click_callback_previous_position` |
| 约 3–5 秒无操作自动消失 | `InteractionTiming.SeekUndoVisibleMs = 4000ms`；3980ms 仍可见，4000ms 触发 `onExpired` 且只回调一次，退场后节点不存在 | `undo_entry_auto_dismisses_after_window`、`seek_undo_offer_window_and_anchor_rules` |
| 不与常驻控件冲突 | 收起态高于常驻细条 13dp（视觉）/6dp（触点）；展开态高于传输组 15dp（视觉）/8dp（触点）；手势进行中隐藏，避免与气泡同屏 | 见 1.1 与 `Q11PlayerPolishTest` |

## 2. G-31 收起控件顶部向上位移淡出

400dp 竖屏逐帧（`Q11RedesignScreenshotTest.capture_g31_chrome_collapse_frames_light_and_dark`，浅深同值）：

| 帧 | 顶部标题/路径亮像素纵向范围（px） | 顶部相对静止帧位移 | 底部锁定图标纵向范围（px / 中心） | 底部相对静止帧位移 | 底部传输组纵向范围（px） |
|---|---|---|---|---|---|
| frame0 静止 | 121..205 | 0 | 1538..1565（center 1551.5） | 0 | 1272..1459 |
| frame1 起始（状态应用帧） | 121..205 | 0 | 1538..1565（center 1551.5） | 0 | 1272..1459 |
| frame2 t=32ms | 90..174 | **向上 31px（15.5dp）** | 1543..1570（center 1556.5） | **向下 5px（2.5dp）** | 1288..1465（下移 16px） |
| frame3 t=64ms | 0..61（已裁出上缘） | 下缘 **向上 144px（72dp）** | 1567..1594（center 1580.5） | **向下 29px（14.5dp）** | 1367..1495（下移 95px） |
| frame4 t=96ms | 无亮像素（淡出完成） | — | 无亮像素 | — | 无亮像素 |
| frame5 隐藏 | 整帧与画面底色差异像素 **0**（浅/深） | — | — | — | — |

相对边界与对称性：
- 同一 t=32ms 帧顶部上移 31px、底部下移 5px，方向相反同时发生。
- 顶部经 `PlayerTopBarVisibilityHost` 以**整层高度**（含 144dp 遮罩层）向上滑出；退出淡出与进入同一 `Motion.Enter/Exit` 体系（短/微弹簧），与底部控制层 `Motion.medium` 展开分数向下收拢方向对称。
- 竖屏传输组在控件收起时不再瞬间移除，保留到展开分数归零随底栏一起向下位移淡出（t=64ms 时下移 95px）。
- 源码门禁：`PlayerOverlays.kt` 含 `slideOutVertically(...) { fullHeight -> -fullHeight }` 与 `slideInVertically(...) { fullHeight -> -fullHeight }`；底部 `shouldShowPortraitTransportSection` 纯规则覆盖收起保留、展开态临时隐藏立即移除、底部层不可见不显示三种情形。

## 3. G-32 顶部/底部遮罩渐变与无多余阴影

### 3.1 渐变曲线（#5E5953 纯色底，`MediaOverlayTokens` 色标解析值 vs 截图采样，容差 ≤3/255）

顶栏遮罩 144dp = 288px（`TopBarScrimStops` = 0→0.78、30%→0.60、60%→0.40、100%→0）：

| y（px / dp） | 理论合成 RGB | 截图 x=6 / x=793 | 与色标差 | 相邻行 R 变化 |
|---|---|---|---|---|
| 0 / 0 | (21,20,18) | (21,20,19) / 同 | ≤1 | — |
| 72 / 36 | (35,33,31) | (35,33,31) / 同 | 0 | ≤2 |
| 144 / 72 | (50,48,44) | (51,48,45) / 同 | ≤1 | ≤2 |
| 216 / 108 | (71,67,62) | (71,67,63) / 同 | ≤1 | ≤2 |
| 287 / 143.5 | (94,89,83) | (94,89,83) / 同 | 0 | ≤2 |
| 288 起 | (94,89,83) | (94,89,83) / 同 | 0 | 下方无额外压暗 |

底栏遮罩 112dp = 224px（`BottomBarScrimStops` = 0→0、22%→0.40、42%→0.60、100%→0.88），自 y=1376 起：

| y（px / 距底） | 理论合成 RGB | 截图 x=6 / x=793 | 与色标差 |
|---|---|---|---|
| 1376（顶沿） | (94,89,83) | (94,89,83) / 同 | 0 |
| 1400 | (75,71,66) | (76,72,67) / 同 | ≤1 |
| 1440 | (50,47,44) | (50,48,44) / 同 | ≤1 |
| 1480 | (35,34,31) | (36,34,32) / 同 | ≤1 |
| 1520 | (27,26,24) | (28,26,25) / 同 | ≤1 |
| 1560 | (19,18,17) | (20,19,17) / 同 | ≤1 |
| 1599（贴底） | (11,11,10) | (12,11,10) / 同 | ≤1 |
| 1375 以上 | (94,89,83) | (94,89,83) / 同 | 0（上方无额外压暗） |

单调性：顶栏 R 单调递增（向下变亮）、底栏 R 单调递减（向下变暗）；横向 x=6 与 x=793 逐行差 ≤2（纯纵向渐变，无横向阴影形状）；无相邻行跳变 >2（无生硬阴影边）。

### 3.2 标题/路径与底部按钮周围无阴影像素

| 检查 | 实测 | 判据 |
|---|---|---|
| 顶栏标题/路径（与无标题参照帧对比） | 差异像素 6966 px，bbox (33,120)..(426,205) 全在标题块预算内；差异区外围 Chebyshev 距离 2–4px 检测环 6475 px，最大通道差 **0** | 无文字阴影/光晕 |
| 顶栏按钮/标题周围抽样 | (16,48) (136,48) (540,48) (775,48) (400,10) (400,250) 六点与理论渐变差 ≤2 | 按钮与标题/路径不叠加多余阴影 |
| 底栏 5 个工具按钮周围抽样 | 5 槽位视觉框内外圈、槽间距、工具行上方 8dp 间隔、工具行左侧等 56 个采样点，与理论渐变最大差 **1**（容差 4） | 底部按钮周围无阴影像素 |
| 源码门禁 | `PlayerTopBarControls.kt` / `PlayerControls.kt` / `PlayerBottomChrome.kt` 不含 `.shadow(`、`TextShadow`、`Shadow(`、`dropShadow`、`shadowElevation`、`.elevation(` | 阴影仅由顶部/底部线性渐变遮罩保证可读性 |

新增遮罩对比度复核（`PlayerOverlayContrastTest` 原门禁继续通过）：纯白帧 88% 白图标顶栏 y=24..72dp 最低对比 **3.13:1**，底栏距底 24..72dp 最低 **3.93:1**（原 3.13/3.23 与 3.23，均 ≥3:1，未放宽）。

## 4. G-33 横屏顶部单行

800×400dp（1600×800px），`Q11RedesignScreenshotTest.capture_g33_landscape_top_single_row_light_and_dark`：

| 项目 | 常规标题（`q11_g33_landscape_top_row`） | 超长标题（`q11_g33_landscape_top_long`） |
|---|---|---|
| 顶部亮像素（min 通道 ≥140）纵向带 | y=27..68px，高 42px = **21dp** | y=27..68px，高 42px = **21dp** |
| 第二行区域 y=100..287px 亮像素 | 0 | 0 |
| 返回按钮亮像素 x 范围 | 60..98px（左缘 30dp，内容盒左 16dp + 槽内 14dp） | 60..98px |
| 标题/路径亮像素 x 范围 | 145..715px（标题 145..313，路径 325..715） | 145..1340px（标题 145..879，路径 904..1340） |
| 右侧按钮组亮像素 x 范围 | 1397..1538px（全屏 1397..1434，设置 1501..1538） | 1397..1538px |
| 返回右缘 → 标题左缘间隙 | **47px（23.5dp）** 无重叠 | **47px（23.5dp）** 无重叠 |
| 标题/路径右缘 → 按钮组左缘间隙 | **682px（341dp）** 无重叠 | **57px（28.5dp）** 无重叠 |
| 标题宽度上限（容器 62%） | 169px ≤ 748px | 734px ≤ 748px（62% × 1208px 标题容器） |
| 路径可见宽度 | 390px | 436px（合理省略） |
| 行高 | 48dp（`PLAYER_CHROME_TOP_ACTIONS_TAG` 实测 48.0dp） | 48dp |

Compose 语义 bounds 实测（`Q3PlayerCompactTest.landscape_top_bar_renders_title_and_path_on_single_line`、`Q11PlayerPolishTest.landscape_top_row_keeps_long_title_and_path_ellipsized_without_overlap`）：
- 返回按钮、标题、路径、标题容器与右侧按钮的中心 y 与整行中心差 ≤1dp，全部落在 48dp 行内。
- `container.left ≥ back.right − 0.5dp`；`container.right ≤ firstAction.left + 0.5dp`；按钮组从左到右递增且最右缘 ≤ 行右缘 + 0.5dp。
- 长标题：`title.width ≤ 0.62 × container.width + 1dp`，路径宽度 > 0，容器右缘不越过按钮组左缘。
- `resolvePlayerCalloutHeights` 横屏顶部 = 48dp（原 80dp），横屏合计 = 144dp（原 176dp）；竖屏顶部/合计保持 104dp/280dp。
