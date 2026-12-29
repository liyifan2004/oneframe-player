---
meta:
  mode: 主控四条红线自检（Q6 转场批次）
  branch: redesign/q6-transition
  created: 2026-12-29
---

# Q6 主控四条红线自检结论

自检对象：本批次主源码改动（`app/src/main/java`）、测试、基线与文档。结论：**四条红线全部满足**。

## 一、不许为了「在某种背景下可见」加衬底、描边、外框或端帽

**结论：满足。**

| 检查项 | 证据 |
|---|---|
| 新增绘制代码 | `git diff origin/main -- app/src/main/java` 新增主源码行不含 `background(`/`border(`/`BorderStroke`/`drawRoundRect`/`Stroke(`/`Canvas(`/`Color.` 等绘制调用 |
| 共享容器裁切 | 仅以既有缩略图/卡片形状（`MaterialTheme.shapes.medium`、`RoundedCornerShape(AppRadii.small)`、`RoundedCornerShape(AppRadii.card)`）作为 `sharedBounds` 的 `OverlayClip`，不新增外框、描边或端帽；播放页侧容器无圆角改动（全屏目标维持系统原样） |
| 路由转场 | 播放页路由对由原「淡入/淡出 + 8dp/4dp 位移」改为纯淡入淡出（`enterRootTabTransition`/`exitRootTabTransition`），未增加任何遮罩/衬底；转场期间反而少挂载视频表面层 |

## 二、不许给按钮加实心激活底块，激活态只用图标或文字本身变色

**结论：满足。**

| 检查项 | 证据 |
|---|---|
| 按钮样式改动 | 本次未修改任何按钮组件（`AppButton`/`AppIconButton`/`AppTextButton` 等）或激活态绘制 |
| 播放页控件 | 顶栏/底栏/中心控制组/锁定按钮代码未改；共享转场只改变容器边界与内容淡入淡出 |

## 三、向更少元素、更少装饰收敛，不加补偿层

**结论：满足。**

| 元素 | 改前 | 改后 | 差值 |
|---|---|---|---|
| 静止态视觉节点 | 目录卡缩略图 / 列表行缩略图 / Hero 卡片 / 播放页 | 同一节点挂载 `sharedBounds`，无共享转场作用域（预览、截图测试、非导航场景）时 `rememberMediaSharedContainerModifier` 直接返回空 `Modifier` | 0 新增常驻元素/背景/描边/图标 |
| 转场期间播放页视频表面层 | 始终挂载 `VideoSurfaceLayer` | `LocalMediaSharedTransitionActive` 为真（共享容器动画进行中）时不挂载 `VideoSurfaceLayer`，落定后挂载 | 转场期间 −1 层（无补偿层） |
| 路由层转场 | 播放页路由：淡入/淡出 + 8dp/4dp 纵向位移 | 纯淡入淡出 + 共享容器承载位移 | 位移装饰 −1 处（由容器唯一承载） |
| Roborazzi 基线 | 17MB 既有 golden | `verifyRoborazziDebug` 全量通过，基线文件零改动 | 静止态像素零差异 |

## 四、相对边界实测表

完整逐元素「实测 px / 换算 dp / 判据 / 与判据差值」表见 `bounds-report.md` §1–§3；核心摘要：

- **缩略图共享容器**：x=42..523px（16.00..199.24dp，宽 183.62dp），y=507..807px（193.14..307.43dp，高 114.67dp）；左缘与页面 16dp 栅格左缘差 **0px / 0dp**；16:10 比例误差 +0.001。
- **播放页全屏容器**：竖屏 0..1079 × 0..2399px（411.43×914.29dp），四边与窗口差 **0px / 0dp**；横屏 2400×1080px 铺满显示区，四边差 **0px**。
- **竖屏进入**：起点与缩略图边界四边 **0px**，终点与窗口边界四边 **0px**；逐帧单调扩张（宽/高单步最大 12.4%/12.5% 总行程，无反向帧）。
- **竖屏退出**：起点与窗口边界四边 **0px**，终点与缩略图边界四边 **0px / 0dp**；逐帧单调收缩（无反向帧）。
- **横屏退出**：回转帧 01–41 可见容器纵向高度 1116→2400px 单调增大（中心始终与窗口中心 **0px** 差，单步最大 9.5%）；折叠帧 42–71 单调收缩到缩略图边界（四边差 ≤1px / 0.38dp）；回转落定前保持播放，落定后停播出栈（`PlayerTransitionFlowTest` 断言）。
- **浅色与深色**：起点/终点边界差 **0px**，逐帧几何一致（个别中间帧相位差 0–2 帧）。
