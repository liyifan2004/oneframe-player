# Q10 四条红线自检

1. **不许用衬底、描边、外框或端帽换可见性**
   - 结论：通过。
   - 证据：本轮删除 `MediaOverlayTokens.OverlayControlPressed`（78% 黑整块底色）、`AppClickableSurface.pressedColor`、`AppFocusIconButton.pressedContainerColor`、`MediaListRow` 按压灰块与 `AppIconButton` 按压底块；所有按压反馈仅由共享 `AppFocusIndication`/`AppPressIndication` 的半透明圆角覆盖层（16% accent + 12% onAccent）表达，未新增任何衬底、描边、外框、阴影或端帽。G-29 仅去掉 `MediaThumbnail` 的重复圆角裁切（`clipToShape = false`），未加描边/衬底遮瑕。`PressFeedbackPolicyTest` 扫描全 `ui/` 无残留 `pressedColor`/`pressedContainerColor`/`OverlayControlPressed`，`Q5HomeRedesignTest` 保持 Hero 无 `BorderStroke`/`drawRoundRect`/`Stroke(`/`border(`。
2. **不许给按钮加实心激活底块**
   - 结论：通过。
   - 证据：Hero 继续播放按钮按压后保持强调色实底，采样背景 浅 (176,80,8)→(184,98,33)、深 (240,122,46)→(219,112,43)，亮度比 1.27/0.82；下一个按钮透明底按压变为暖调半透明覆盖，浅 (74,59,47)、深 (46,27,14)，色度 27/32，不是实心黑块。播放器 `PlayerCircleButton` 同时移除 0.72 透明度变暗叠层，只保留 0.98 缩放 + 整圆共享覆盖层，未新增任何实心激活块。
3. **验收必须量元素之间的相对边界**
   - 结论：通过。
   - 证据：见 `bounds-report.md` 第 2 节逐控件实测的相对边界差（继续播放按钮中心偏移 0.5px/宽比 0.983；下一个按钮与 0.98 缩放控件边界差 ≤1px；文件夹三点与 40dp 圆形衬底同心偏移 0px、每边 1px 缩放内缩、圆形填充率 0.791/0.796；历史行对主点击行左/上/下/右 0px、菜单列 0 变化像素；设置入口行相对卡片宽比 0.981/高比 0.986、中心偏移 0px；设置开关行四边 0px）。G-29 四角以几何圆角弧内最大亮度 12.35/255、弧外偏离 0 像素量化，而非目测自述。
4. **G-35 判据（单一按压层、形状与控件一致、无整块变黑、无大圆角矩形阴影、无圆形与圆角矩形嵌套）**
   - 单一按压层：`Q10PressFeedbackPixelTest` 各控件变化区域填充率 0.977–0.995（单层完整圆角矩形）或 0.791/0.796（单层圆形），`PressFeedbackPolicyTest` 逐项校验焦点环只画焦点、按压层经单一共享 `AppPressIndication` 挂载。
   - 形状与控件一致：圆角矩形控件等效圆角 11.03–11.95dp（12dp token，抗锯齿误差内）；图标/复选框/单选框/开关等视觉盒独立挂载；文件夹三点 78×78px 单层圆形、外围圆形衬底不变。
   - 无整块变黑：Hero 主按钮亮度比 ≥0.82 且保持 accent 色相；所有遮罩控件改用共享覆盖层并删除 78% 黑 token；`MediaOverlayTokensGateTest` 验证最坏合成底上白字对比度 ≥4.5:1、按压底相对亮度 ≥0.06。
   - 无大圆角矩形阴影：历史行/设置行原 16dp 灰块与 18dp 灰块已改为 12dp 暖调半透明覆盖层，填充率与等效圆角实测符合控件自身形状；设置开关行与入口行边界对齐。
   - 无圆形与圆角矩形嵌套：文件夹卡与媒体网格卡圆形衬底更多按钮传 `circular = true`，按压层 78×78px 圆形同心覆盖，四角无变化。
5. **G-29 判据（卡片四角不得出现白线/亮边，深浅主题都核）**
   - 结论：通过。
   - 证据：浅/深真实缩略图 Hero 四角弧内 774 像素最大亮度 11.14–12.35（浅）/7.35–9.14（深），弧外偏离页面底色 0 像素；四角放大图 `q10_g29_hero_corners_light.png` / `q10_g29_hero_corners_dark.png`。
