---
meta:
  mode: 主控四条红线自检（Q5 首页卡片与入口位置批次）
  branch: redesign/q5-home-card
  created: 2026-12-29
---

# Q5 主控四条红线自检结论

自检对象：本批次主源码改动（`app/src/main/java`）、测试、基线与文档。结论：**四条红线全部满足**。

## 一、不许为了「在某种背景下可见」加衬底、描边、外框或端帽

**结论：满足。**

| 检查项 | 证据 |
|---|---|
| 新增绘制代码 | `git diff origin/main -- app/src/main/java` 新增主源码行无 `background(`/`border(`/`outline`/`stroke`/`drawRoundRect`/`Canvas` 新绘制（`HomeHeroCard.kt` 仅挂既有 `clickable` + `rememberAppFocusIndication`；G-16 仅布局与内边距） |
| Hero 次级按钮 | 删除 1dp `OverlayHairline` 描边与 `BorderStroke` 引用，改为 `AppTransparent` 无底无框 + `overlayText` 文字；`Color.kt` 删除零引用 `OverlayHairline` token |
| G-16 两个入口 | 无背景、无描边、无外框、无端帽；仅 `SectionHeader` + `AppButton` Ghost/Neutral compact 文字按钮 |
| 整卡按压反馈 | 复用既有 `AppFocusIndication`（16% accent + 12% onAccent 圆角覆盖层，圆角 `AppRadii.card`），非新增衬底；差异像素覆盖整卡 99.7% 且卡片外 0 像素 |

## 二、不许给按钮加实心激活底块，激活态只用图标或文字本身变色

**结论：满足。**

| 检查项 | 证据 |
|---|---|
| Hero 主按钮 | 保持主题 `accent` 实底 + `onAccent` 文字（主操作静态底色，非激活态）；`pressedColor = OverlayControlPressed` 仅在按压瞬间切换，松手恢复 |
| Hero 次级按钮 | `AppTransparent` 透明底、无描边；仅按压瞬间切 `OverlayControlPressed`，无常驻/选中底块 |
| G-16 入口 | Ghost（accent 字）与 Neutral（textSecondary 字）均无底无框；未改 `AppButton` 默认外观、未改任何激活态逻辑 |

## 三、向更少元素、更少装饰收敛，不加补偿层

**结论：满足。**

| 元素 | 改前 | 改后 | 差值 |
|---|---|---|---|
| Hero 次级按钮描边 | 1dp `OverlayHairline` | 无描边 | −1 条描边装饰 |
| `MediaOverlayTokens` 成员 | 含 `OverlayHairline` | 删除零引用 token | −1 token |
| Hero 视觉层级 | 标签/进度/次按钮均纯白主文字色 | 标签与进度退为 `overlayText` / `overlayTextSoft` 次级色 | 无新增元素，层级更弱 |
| 整卡点击 | 仅主按钮可点 | 整卡 `clickable` 复用共享指示层 | +0 视觉节点/背景/图标 |
| G-16 入口 | 两个 AppButton：88dp 最小宽 + 20dp 内边距 + 4dp 盒间距，文字可见间距约 66dp | 同两个 AppButton compact：取消最小宽 + 12dp 内边距，文字可见间距 24dp | 元素数不变，间距收紧 42dp |
| G-16 新增代码 | — | `AppButtonLabelLayout.kt` 与 `TouchTargetLayout` 基线转发为布局基础设施 | 非视觉层/非补偿层 |

## 四、相对边界实测表

完整逐元素「实测 px / 换算 dp / 判据 / 与判据差值」表见 `bounds-report.md` §1–§3；核心摘要：

- **G-15**：整卡 x=32..767px、y=120..532px（368.0×206.5dp）；主按钮 x=64..295px、y=413..508px（116×48dp），左缘与卡片内容左缘 32dp 重合（0dp），底边距卡片底缘 12dp（0dp）；次级按钮与主按钮垂直中心同高（0px），按钮间距 8dp；按压态差异边界与整卡边界完全重合（0px），卡片内 99.7% 像素变化、卡片外 0 像素。
- **G-16**：分组标题、「查看全部」、「清空」文字基线 y=67px（33.5dp），两两差值 **0px / 0dp**；「查看全部」按钮盒 76.0×48.0dp，「清空」按钮盒 50.0×48.0dp，盒间距 0px，右缘 384dp（与内容盒右缘 0dp 差）；两入口四向内边距均 12dp（0px 差），可见文字间距 24dp（0px 差）；按钮盒顶边/高度差 0px。
