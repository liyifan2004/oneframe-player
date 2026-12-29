# Q8 反馈批次主控四条红线自检

依据 `docs/backlog/redesign-2026-12/14-feedback-2026-12-29.md` 第 0 节追加红线。

| 红线 | 自检结论 | 依据 |
|---|---|---|
| 一、不许用衬底、描边、外框、端帽去换「看得见」 | 通过 | G-20：`UpdateBottomProgressBarContent` 删除旧卡片衬底（`updateBottomCardSurface`）、`borderHairline` 描边、文字与卡片圆角，仅用 `Canvas` 绘制 2dp 轨道与强调色填充；两端 1dp 圆角与播放页常驻进度条同源，无端帽圆点、无额外衬底/描边；同源 token 为 `MediaOverlayTokens.ProgressTrack` 与 `palette.accent`。G-21：无新增视觉层，复用既有横幅 `surface` + `updateBannerBorder` + `AppRadii.card`，仅加 5 秒自动淡出计时与 Initial Press 监听。G-22：仅把既有手势胶囊的 Surface 颜色从 `scrimStrong` 换为 `palette.accent`、文字换为 `palette.onAccent`，圆角 `AppRadii.pill` 与尺寸不变，无新增描边/衬底/外框。 |
| 二、不许给按钮加实心激活底块 | 通过 | 未改任何按钮激活态；G-22 强调色实心气泡是信息提示（非按钮/非激活态），G-20 细线不承载交互，G-21 未改任何按钮视觉；G-01/G-03 的激活态规则保持不变。 |
| 三、向更少元素/装饰收敛，不加补偿层 | 通过 | G-20 删除底部下载卡片及其文字、`AppInverseLinearProgress`、3 个 `updateBottomCard*` token、1 个点击热区 token 与 2 个字符串资源，新细线是 1 个 2dp 元素，净减少元素与装饰；G-21 不新增可视元素；G-22 不新增元素，仅改既有气泡颜色。 |
| 四、量元素之间的相对边界并附实测表 | 通过 | 见 `bounds-report.md` §1–§4：细线高度/宽度/相对导航条上边界/填充比例、细线与选中胶囊间距、横幅 5 秒前后截图像素差与时钟推进、气泡中心与进度位置差、气泡底与轨道顶 8dp、前景与背景对比度均给出「元素 / 实测 px / 换算 dp / 判据 / 与判据差值」。 |
