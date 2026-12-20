---
meta:
  mode: 重做各流的遗留清单（验收后登记，不在原工作流内补）
  stage: active
  source: docs/backlog/redesign-2026-12/00-brief.md
  updated: 2026-12-21
---

# 重做遗留清单

本清单登记验收时确认「不在本流补」的遗留。每条写明现状与归属；归属方处理后删除该行。

## W4 导入流程与文件夹管理（PR #13）

| 编号 | 遗留 | 现状 | 归属 |
|---|---|---|---|
| L4-07 | 触屏网格卡「更多」入口占独立一行 | 验收拍板按现状保留 | 后续走查提出再改 |

拆分工作流已处理并删除的条目：L4-02（`FolderScreen` 与 `ImportContent` 按职责拆分为路由、状态、效果、脚手架、状态页与条目层小文件，不改行为与 UI；失效的 detekt 基线条目移除，目录页与导入页读取测试改经 `KotlinSourceScanner.folderScreenSource`/`importScreenSource` 聚合源码）。

W5 已处理并删除的条目：L4-01（首页合并改接可逆方法并删除直写公开方法）、L4-03（撤销前校验，合并后新增内容时拒绝撤销并整体回滚）、L4-04（移除记账提前到事务之前、先记账后删缩略图）、L4-05（删除文件夹的恢复账本与删行并入同一事务，外部清理移到提交之后）、L4-06（仪器测试在 `medium_phone` API 36 实跑全绿，主题巡检 42 张基线重录后像素对比通过）、L4-08a（目录页与导入页搜索清除后回焦）、L4-08c（多选底栏数量文本限两行省略）、L4-09（历史行硬编码分隔符改资源模板；空态主操作判据识别 Primary 变体 `AppButton`）。

## W5 集成与验收（PR #19）

| 编号 | 遗留 | 现状 | 归属 |
|---|---|---|---|
| L5-04 | A2 清理缓存与设计规范冲突 | 已解决（2026-12-20 用户拍板）：清理缓存不做撤销，执行前必须确认提示并写清影响范围与后果（`docs/backlog/redesign-2026-12/02-interaction-decisions.md` §11.1） | 已解决 |
| L5-05 | C2 标题区路径口径与总纲示例一致 | 已解决（W7）：副行改为 已导入文件夹名/相对路径（`A/B/c.mp4`，根目录文件 `A/c.mp4`），文件夹名缺失回退仅相对路径，`PlayerTitleTextPolicyTest` 锁定新口径 | 已解决 |
| L5-06 | C5 取舍理由未成文、C6 缺统一对齐门禁 | 已解决（W10）：滑杆行、分段行、动作行与媒体信息开关行全部改走 PlayerSettingsRowFrame，设置行容器门禁收紧为未走容器的行必须为空集 | 已解决 |
| L5-07 | A1 门禁扫描范围有限 | 已解决（W6e）：门禁扩到全部 `clickable` 承载的无文字图标入口（21 个）并校验说明字符串资源非空；唯一缺失项 `TagChipHitTarget` 已补说明 | 已解决 |
| L5-08 | `AppBottomSheet` 两处观感项 | 内容按钮触发的程序化关闭无退出动画；遮罩不随弹层淡出 | 低优先级，随 UI 走查合并 |
| L5-10 | UX 静态审计未接入 CI、脚本无自测 | 已解决（用户拍板接入 CI）：W6d/W8 已将 `scripts/ux-static-audit.py --check` 接入 CI 并补齐脚本自测 | 已解决 |
| L5-11 | W1 真机手感与黑边只能人工走查 | 手势节奏与触觉强度、逐秒位移期间画面冻结与恢复、旋转过渡期间 SurfaceView 黑边、320dp 与 1.3× 字号下工具行滚动手感；自动化只覆盖几何、状态与时序 | 真机走查 |
| L5-12 | 首页重扫清理失效条目保持不可逆 | 条目对应文件已不在磁盘，撤销恢复只会产生死链；已加结构门禁锁定 | 已拍板保留 |

## W6a 对话框与动效收尾（PR #31）

| 编号 | 遗留 | 现状 | 归属 |
|---|---|---|---|
| L6-01 | 弹层打开时全局提示被遮住 | 已解决（W10）：`AppBottomSheet` 与 `AppAlertDialog` 的独立窗口内挂载默认参数 `AppNoticeHost`（播放器弹层沿用），弹层期间提示可见、不阻塞下层且可滑动或按钮关闭 | 已解决 |
| L6-02 | 旧 `AppUiMessage` 消息模型仍在使用 | 已解决（W10）：各页非撤销消息迁到 `AppNotice`（资源/复数文案支持格式化参数），删除 `AppUiMessage.kt` 与 `resolveAppSnackbarText` 死代码，收敛门禁锁定为 `AppNotice` 唯一模型 | 已解决 |

## W6b 撤销持久化与失败回滚

W6b 已处理并删除的条目：L5-03（标签删除/合并与隐藏媒体页撤销改为撤销基座持久化，提示走全局唯一宿主；撤销前校验同名标签冲突，冲突时拒绝撤销并整体回滚）、L5-09（`restoreRemovedFolder` 改为 `FolderRestoreResult` 三态，关联写回失败返回部分失败并如实提示）。同时把标签页与隐藏页纳入「必须走全局提示、不得自建 Snackbar」门禁名单。

| 编号 | 遗留 | 现状 | 归属 |
|---|---|---|---|
| L6b-01 | 首页「移除导入文件夹」撤销仍是 ViewModel 内存快照 | 已解决（W10）：移除改走 `deleteFolderReversible` 写入 UndoRepository 持久撤销日志与 `IMPORTED_FOLDER_ASSOCIATIONS` 快照，撤销提示由全局宿主承接，进程被杀后仍可恢复 | 已解决 |
| L6b-02 | 文件夹恢复的部分失败没有重试入口 | 已解决（W10）：UndoRepository 支持部分快照恢复器与 `retryPartialSnapshots`，关联写回失败投递带「重试关联」动作的提示并只重跑关联快照 | 已解决 |
| L6b-03 | 标签删除与隐藏页「全部恢复」仍弹确认框 | `docs/design-system.md` §12.1 要求可逆操作先执行给撤销、不弹确认；W6a 保留确认框，W6b 沿用 | 待用户拍板 |

## W0 已知（来自 `03-w0-delivery.md` 与 PR #11）

| 编号 | 遗留 | 现状 | 归属 |
|---|---|---|---|
| L0-01 | 仪器测试偶发失败、模拟器偶发 `device offline` | W5 在 `medium_phone` API 36 上实跑 127 例全绿，PR #19 的 API 34 模拟器三轮全绿；main 的失败 run 多为仪器测试编译失败与模拟器问题，未取得稳定复现条件 | W5 持续观察 |
| L0-02 | 单元测试偶发 `UncaughtExceptionsBeforeTest` | 根因是跨测试残留协程：使用 `MainDispatcherRule(UnconfinedTestDispatcher())` 的视图模型测试（收藏、历史、目录）取消 `viewModelScope` 后，`stateIn` 协程从后台线程恢复到已被下一测试替换的 `Dispatchers.Main` 时抛 `UnsupportedOperationException`，由下一个进入 `TestScope` 的测试承受。main 最近 60 次 run 出现 3 次（`AppIconStyleApplyCoordinatorTest`、`SearchViewModelTest`）；PR #19 出现 1 次（`AppNoticeHostTest`），同一提交重跑即全绿；本地整包 3 次、notice 包 10 次、新增测试与 notice 同 JVM 10 次均未复现 | 已根治（W6d），见 L0-03 |
| L0-03 | L0-02 的根治：测试夹具协程卫生 | 建议：取消 `viewModelScope` 前先停 UI collector 并等待取消完成；此类测试改用 `StandardTestDispatcher` + `runTest`；仿 `SharedSessionTestHygieneTest` 加扫描门禁禁止「未等待取消完成就 `viewModelStore.clear()` / `viewModelScope.cancel()`」 | 已收口（W6d）：收藏、历史、目录、搜索、首页、标签、设置、播放的视图模型测试迁到 StandardTestDispatcher + runTest，收尾先取消再等待；新增协程卫生门禁 |
