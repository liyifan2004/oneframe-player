# Q9 反馈批次红线自检

依据 `docs/backlog/redesign-2026-12/15-feedback-2026-12-30.md` 与本次任务硬要求。

| 红线 | 自检结论 | 依据 |
|---|---|---|
| 不许用衬底、描边、外框、端帽去换可见性 | 通过 | 横幅继续使用既有 `updateBannerBorder`（既有对比度门禁要求，未新增外框），主/次操作分别复用设计系统 `AppButton Primary/Secondary`；未新增衬底、端帽或装饰描边。焦点问题以 `focusReturnAnchor` 真实焦点观测 + `fallbackRequester` + `AppFocusReturnSink` 修复，不靠焦点框样式遮掩。 |
| 不许给按钮加实心激活底块 | 通过 | 未增加任何按钮激活态；`AppButton Primary/Secondary` 共用既有变体与按压反馈，无新增实心激活底块。 |
| 不许放宽既有断言或 design-adoption-audit 基线数字 | 通过 | 未修改任何既有测试断言；`design-adoption-audit --check` 通过（基线文件未改）；全量 3498+ 既有单测通过；`config/detekt/baseline.xml` 仅按旧条目签名变化重键 `AppTopBar` LongParameterList 一条（条目数不增），其余 detekt 新问题全部通过重构代码修复；既有受影响视觉基线重录仅因 G-23/G-25 规格要求变化（清单见 README §5）。 |
| 只做本批范围，不改其他屏 | 通过 | 仅新增顶栏末端横幅占位（`AppTopBar` 默认 + 搜索/目录顶栏显式挂载，不改其视觉与交互）、更新相关卡片/弹层焦点与检查失败文案；未改其他页面业务与视觉。 |
| 量元素相对边界并附实测表 | 通过 | `bounds-report.md` 逐项给出元素 / 实测 px / 换算 dp / 判据 / 与判据差值，且 Compose 测试交叉断言（按钮内容盒 ±1dp、横幅不与下方卡片重叠、状态文案与按钮不重叠、拖动边框同步、断网失败文案与重试）。 |
| 交付浅色与深色两套截图 + 逐项实测表 + G-28 断网/弱网证据 | 通过 | 26 张 q9_* Roborazzi 浅深截图 + G-24 真实窗口浅深前后 4 张 + G-28 模拟器断网截图；README §2 列绝对路径，bounds-report 与单测提供断网/弱网行为证据。 |
