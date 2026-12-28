---
meta:
  mode: Q2 播放队列批次（G-11–G-14）交付说明
  branch: redesign/q2-queue
  created: 2026-12-29
---

# Q2 播放队列批次交付说明

依据：`docs/backlog/redesign-2026-12/13-feedback-2026-12-28.md` Q2（G-11、G-12、G-13、G-14）。只改播放队列相关界面与状态，不改其他屏。

## 1. 根因与修法

- **G-12 手动顺序未持久化**：
  1. 队列顺序写入经 `AppPreferences.putString` 走异步 `apply`，手动拖动后立即杀进程可能丢失未落盘写入；改为同步 `commit`。
  2. 目录入口以 `QueueOrderIdentity.folder`（含排序条件）保存手动顺序，而无交接的继续播放入口使用 `QueueOrderIdentity.sibling`，两个标识互不读取；兄弟队列回退改为同时以目录队列标识为主标识、兄弟队列标识为别名同步读写（含 SavedStateHandle 恢复别名），目录入口与继续播放入口共享同一手动顺序。
- **G-14 继续播放排序回落名称排序**：`PlayerViewModel.loadSiblingQueue` 固定按 `NaturalOrder` 排兄弟队列；改为注入 `queueSortPreferenceProvider`，由 `AppNavHost` 在 IO 线程读取 `SharedPreferencesFolderPreferencesStore`（字段与方向），经 `sortSiblingQueue` 复用 `MediaBrowsePolicy.compareMedia` 排序。
- **G-11 队列顶部紧凑化**：竖屏将「播放顺序」标题与模式摘要合并为单行 caption（保留本地化模板与分区标题语义），移除独立分区标题/说明段与多余间距；横屏改为 `PlayerSheetCompactHeader` 标题与数量同行单行头部并收起摘要行，横竖各一套紧凑布局。
- **G-13 清空队列**：队列列表头新增多条目时可见的中性文字入口「清空队列」，点击弹出破坏性 `AppConfirmSheet` 确认（取消默认聚焦）；确认后 `PlayerViewModel.clearQueue` 仅保留当前播放条目、关闭随机、清除撤销记录与已保存手动顺序，当前播放不中断。

## 2. 验收截图（绝对路径）

- G-11 竖屏 浅色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q2-queue/app/src/test/screenshots/q2_g11_portrait_light_w400dp.png`
- G-11 竖屏 深色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q2-queue/app/src/test/screenshots/q2_g11_portrait_dark_w400dp.png`
- G-11 横屏 浅色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q2-queue/app/src/test/screenshots/q2_g11_landscape_light_w800dp.png`
- G-11 横屏 深色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q2-queue/app/src/test/screenshots/q2_g11_landscape_dark_w800dp.png`
- G-12 浅色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q2-queue/app/src/test/screenshots/q2_g12_manual_order_restored_light_w400dp.png`
- G-12 深色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q2-queue/app/src/test/screenshots/q2_g12_manual_order_restored_dark_w400dp.png`
- G-13 确认弹层 浅色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q2-queue/app/src/test/screenshots/q2_g13_clear_confirm_light_w400dp.png`
- G-13 确认弹层 深色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q2-queue/app/src/test/screenshots/q2_g13_clear_confirm_dark_w400dp.png`
- G-13 清空结果 浅色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q2-queue/app/src/test/screenshots/q2_g13_cleared_light_w400dp.png`
- G-13 清空结果 深色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q2-queue/app/src/test/screenshots/q2_g13_cleared_dark_w400dp.png`
- G-14 浅色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q2-queue/app/src/test/screenshots/q2_g14_natural_sort_light_w400dp.png`
- G-14 深色：`/Users/liyifan/Projects/oneframe-player/.claude/worktrees/q2-queue/app/src/test/screenshots/q2_g14_natural_sort_dark_w400dp.png`

证据测试：`app/src/test/java/com/liyifan/oneframe/ui/screenshots/Q2QueueScreenshotTest.kt`（Roborazzi record/verify）。

## 3. 行为验证

- `QueueOrderStoreTest`：同步 commit 写入、持久化目录排序（含方向）排序、继续播放还原目录队列标识。
- `QueueOrderPersistenceTest`：继续播放入口按持久化自然排序（数字）排列、目录入口与继续播放入口双向共享手动顺序、`clearQueue` 仅保留当前条目并清掉保存顺序/随机/撤销。
- `QueueSheetInteractionTest`：清空入口先确认再回调、单条目隐藏、横屏紧凑顶部隐藏模式摘要行。
- 门禁：`scripts/preflight.sh`、`./gradlew :app:testReleaseUnitTest`、`./gradlew :app:connectedDebugAndroidTest`、`scripts/docs-gate.py`、`:app:detekt`、`:app:ktlintCheck`、队列截图 `verifyRoborazziDebug` 全绿。
