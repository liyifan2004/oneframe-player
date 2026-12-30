# Q9 反馈批次像素扫描与相对边界实测报告

测量方式：对 Roborazzi 截图（xhdpi，2px = 1dp，800×1600px = 400×800dp）用 ImageMagick 读取原始 RGB 后逐行/逐列扫描；语义 bounds 与焦点行为由 `Q9UpdateFlowTest` / `Q9UpdateFocusInstrumentedTest` 的 Compose `assertIsFocused`/`assertIsNotFocused` 与 `getUnclippedBoundsInRoot()` 交叉验证。

## 0. 红线自检

见 `redline-self-check.md`。

## 1. G-23 更新弹窗改为独立卡片

截图：`q9_g23_banner_cancelled_{light,dark}_w400dp.png`（已取消自动下载·重新下载）、`q9_g23_banner_waiting_wifi_{light,dark}_w400dp.png`（主操作实底 + 次操作描边）、`q9_g23_banner_downloading_{light,dark}_w400dp.png`、`q9_g23_banner_ready_{light,dark}_w400dp.png`。浅深几何一致。

基准：400×800dp 屏，页面背景 `bg`。以下为浅色截图实测，深色一致：

| 元素 | 实测 px | 换算 dp | 判据 | 与判据差值 |
|---|---|---|---|---|
| 横幅卡片水平范围 | x=32..767px（宽 736px） | 16.0..383.5dp（宽 **368.0dp**） | 与页面内容同水平边距 16dp、左右各 16dp | 左 16.0dp、右 16.0dp，**0dp** |
| 横幅卡片垂直范围 | y=144..407px（含 border 144..145 与 406..407） | 72.0..203.5dp（高 **131.5dp**） | 16dp 圆角卡片（`AppRadii.card`） | 源码头 `RoundedCornerShape(AppRadii.card)`；`AppRadii.card=16.dp` 测试断言通过 |
| 下方「继续播放」卡片顶边 | y=424px | 212.0dp | 不压在其它卡片上（不重叠） | 横幅底 407px → 卡片顶 424px，间距 **16px = 8.0dp**，重叠 **0px** |
| 主操作「重新下载」实底 bbox | x=64..735px，y=284..371px（主色像素 57,407 个） | x=32.0..367.5dp，y=142.0..185.5dp，高 **44dp** | 主操作实底全宽；左/右缘与卡片内容盒对齐 ±1dp | 内容盒 = 卡片 x 32..767 内缩 16dp(32px) → **64..735px**；两侧差 **0px**（≤1dp） |
| 次操作「取消自动下载」描边 bbox（等待 Wi-Fi 截图） | 与主操作同宽；主操作 accent bbox x=64..735px，y=517..604px，高 88px | 高 **44dp** | 次操作描边全宽；左/右缘与内容盒对齐 | 左/右缘 **64..735px = 0px**（Compose 测试 waiting 态两按钮 `fillMaxWidth` + `spacedBy(8dp)` 断言通过） |
| 主操作实底 / 次操作描边 | 浅色主按钮 `rgb(176,80,8)` `#B05008` 实底、白字；次按钮 surface 底 + 1dp borderControl 描边 | — | 主操作实底、次操作文字/描边（设计系统 `AppButton Primary/Secondary`） | 与设计系统一致 |
| 提及圆角 | 源码头 `RoundedCornerShape(AppRadii.card)`（16dp） | — | 弹窗四角与页面卡片同圆角 | 与 `AppCardContainer` 的 `AppShapeCard` 同 token |

Compose 边界交叉验证（`Q9UpdateFlowTest.g23_banner_does_not_overlap_page_cards_and_buttons_align_to_content_box`）：
- 横幅卡片 `UPDATE_BANNER_CARD_TAG` bounds：left=16dp、right=384dp；下方 `q9_page_card` 顶边在横幅 bottom 之下（断言 `cardBounds.bottom <= pageCardBounds.top + 0.5dp` 通过）。
- 「使用移动网络下载」「取消自动下载」语义节点左右缘与内容盒（left+16dp、right-16dp）差 ≤1dp（断言通过）。

## 2. G-24 更新相关操作不得抢焦点

证据：真实模拟器窗口截图（q6_api34，`docs/backlog/redesign-2026-12/q9-update-flow-2026-12-30/screenshots/q9_g24_*`）与仪器测试 `Q9UpdateFocusInstrumentedTest` 3 个焦点用例全绿。

| 元素 | 实测 / 断言 | 判据 | 结果 |
|---|---|---|---|
| 操作前触发按钮焦点 | 语义 `assertIsFocused` 通过；截图 `q9_g24_light_before.png` 触发按钮带 accent 焦点环，返回按钮区域 accent 像素 **0** | 焦点在触发元素 | 通过 |
| 弹层内默认焦点 | 打开确认弹层后「取消」`assertIsFocused` 通过，返回按钮 `assertIsNotFocused` | 焦点在弹层内按钮 | 通过 |
| 确认后触发按钮被替换 | 焦点落到后备操作「取消下载」`assertIsFocused` 通过；返回按钮 `assertIsNotFocused` 通过；截图 `q9_g24_light_after.png` / `dark_after.png` 返回按钮区域 accent 像素 **0 / 0**，无焦点环与气泡 | 操作完成后焦点回到触发元素或后备更新操作，不得跳到页面首个按钮 | 通过 |
| 取消弹层 | 触发按钮「重新下载」`assertIsFocused` 通过；返回按钮 `assertIsNotFocused` | 焦点回到触发元素 | 通过 |
| 无后备目标且触发节点消失 | 焦点转入不可见 `AppFocusReturnSink`，返回按钮与页面其它按钮 `assertIsNotFocused` 均通过 | 不得跳到页面第一个按钮；页面无操作时不出现焦点框与气泡 | 通过 |
| 页面首个按钮焦点环像素 | 浅/深操作前后截图返回按钮区域（x=30..230,y=50..205，1080×2400）与 accent 色差 ≤12 的像素：浅 before **0** / after **0**，深 before **0** / after **0** | 页面首个按钮不出现焦点环 | 差 0 像素 |

## 3. G-25 软件更新页状态文案与按钮分区排布

截图：`q9_g25_settings_waiting_wifi_{light,dark}_w400dp.png`、`q9_g25_settings_offline_{light,dark}_w400dp.png`。浅深一致：

| 元素 | 实测 px | 换算 dp | 判据 | 与判据差值 |
|---|---|---|---|---|
| 等待 Wi-Fi 状态行「连接 Wi-Fi 后自动下载新版本」像素行 | y=505..530px（26px 高） | 252.5..265.0dp，高 **13dp** | 状态文案与按钮分区排布 | 文案底 530px |
| 主按钮「使用移动网络下载」顶边 | y=556px（accent bbox y=556..643，高 88px） | 278.0dp，高 **44dp** | 按钮不得覆盖文字 | 文案底 530px → 按钮顶 556px，间距 **26px = 13.0dp**；重叠 **0px** |
| 主按钮水平范围 | x=64..391px（328px） | 32.0..195.5dp（宽 164dp） | 内容盒 32..367.5dp 内左右对称 | 左侧对齐内容盒左缘 0px |
| 次按钮「取消自动下载」水平范围 | x=407..735px（328px，与主按钮等宽，间距 16px=8dp） | 203.5..367.5dp（宽 164dp） | 右侧对齐内容盒右缘、两按钮间距 8dp | 右侧差 0px，间距 **8dp**（`AppSpacing.controlGap`） |
| 两按钮纵向 | 同 top y=556、bottom 643px | 同高 44dp | 并排一行、不重叠 | 0px |
| 离线条目（offline 截图） | 说明文案与「去关闭离线模式」按钮在 Column 中先后排布 | — | 按钮不覆盖文字 | Compose 结构断言通过（`UpdateSettingsActionSection` 为 Column、无 Box 叠放） |

Compose 交叉验证：`Q9UpdateFlowTest.g25_...` 断言状态文案 bounds.bottom ≤ 主按钮 bounds.top + 0.5dp、两按钮 `right <= next.left` 且同 top，通过。

## 4. G-26 软件更新页内不弹更新提示

截图：`q9_g26_updates_page_no_banner_{light,dark}_w400dp.png`（页面仅显示设置卡，无横幅卡片）。行为实测：
- 纯规则：`isUpdateBannerVisible(route=SETTINGS, kind=DOWNLOADING, currentKey=..., suppressOnUpdatesPage=true) == false`，`suppressOnUpdatesPage=false == true`（`Q9UpdateFlowTest` 通过）。
- Compose：宿主挂载于 `CurrentAppRoute.route=Routes.SETTINGS` 且 `CurrentSettingsPage.page=SettingsPage.UPDATES` 时「正在下载新版本 v99.0.0」不存在；把 `CurrentSettingsPage.page` 置空后同文案恢复出现（通过）。原 `UpdatePromptHost` 就绪弹层抑制规则保持通过。

## 5. G-27 滑动关闭时边框与内容同步淡出

截图：`q9_g27_{frame0_rest,frame1_drag,frame2_drag_past_threshold,frame3_fly_out_t060,frame4_dismissed_t240}_{light,dark}_w400dp.png`（手动主时钟逐帧，xhdpi）。测量边框右缘与主操作 accent 按钮右缘：

| 帧 | accent 按钮右缘 px | 边框右缘 px | 差值 px（=内容盒右内边距） | 说明 |
|---|---|---|---|---|
| frame0_rest | 735 | 767 | **32px = 16.0dp** | 静止卡片 |
| frame1_drag（-70px 输入，过 slop 后位移 -38px） | 697 | 729 | **32px = 16.0dp** | 边框与内容同步左移 38px（767→729），无原位残留 |
| frame2_drag_past_threshold（再 -160px） | 537 | 569 | **32px = 16.0dp** | 同移 198px（767→569），边框始终贴随卡片 |
| frame3_fly_out_t060（松手 60ms） | 165 | 197 | **32px = 16.0dp** | 飞出的部分卡片边框仍与内容重合，差值不变 |
| frame4_dismissed_t240（松手 240ms） | 无 accent 像素 | 无边框像素 | — | 卡片已移除，原位置 **0** 边框残留像素 |

深色 accen 按钮几何完全一致（右缘 735→697→537→165→无），delta 与浅色相同。源码头门禁：`UpdateBannerCard` 中 `.then(swipeModifier)` 位于 `.border(...)` 之前（`Q9UpdateFlowTest` 通过），Compose 拖动测试断言拖动时整卡宽不变并左移、未过阈值归位。

## 6. G-28 检查更新失败错误态与重试

截图：`q9_g28_check_failed_{light,dark}_w400dp.png`（「无法检查更新：请稍后重试」+ 全宽「重试」，无「已是最新版本」）；模拟器飞行模式实测 `screenshots/q9_g28_emulator_airplane_en.png`（「Unable to check for updates: network unavailable...」+「Retry」）。

| 场景 | 行为证据 | 判据 | 结果 |
|---|---|---|---|
| 网络不可达 UnknownHostException | `UpdateCheckFailureTest.network_unreachable_maps_to_check_failure_error_state`：errorKind=NETWORK_UNAVAILABLE、checking=false、`isCheckErrorKind=true`；界面显示「无法检查更新：网络不可用，请检查网络后重试」+「重试」 | 出现失败提示与重试，不显示「已是最新」 | 通过 |
| 弱网超时 SocketTimeoutException | `timeout_and_generic_io_failures...`：errorKind=CHECK_TIMEOUT；`manual_check_enters_checking_immediately_and_preserves_error_after_previous_success`：点击后 `state.checking=true`（立即反馈），超时失败后保留上次 `lastCheckedAtMs` 但 `hasError=true` 优先显示错误 | 弱网点击有检查中反馈；失败显示错误态不落回已是最新 | 通过 |
| 连接失败 ConnectException | 同上矩阵：CONNECT_SERVER_FAILED | 明确错误态 | 通过 |
| 解析失败（302 无 tag/空 Location/非 3xx/404） | `release_response_parse_failures_throw_instead_of_claiming_up_to_date`：7 组响应均抛 IOException；`manualCheck` 归类 CHECK_FAILED 显示「无法检查更新：请稍后重试」+「重试」 | 解析失败必须显示无法检查更新，不得显示已是最新版本 | 通过 |
| 界面状态优先级 | `Q9UpdateFlowTest.g28...`：设置卡状态 `lastCheckedAtMs` 非空 + CHECK_FAILED 时「无法检查更新」存在、「已是最新版本」不存在、「重试」存在 | 失败态优先于已是最新版本 | 通过 |
| 断网真实设备 | 模拟器 q6_api34 打开飞行模式，在设置 → 软件更新点击检查更新，实测出现失败提示与 Retry 按钮（截图） | 断网下出现失败提示与重试 | 通过 |
