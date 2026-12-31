# Q11 红线自检

| 红线 | 结论 | 证据 |
|---|---|---|
| 只做本批范围，不改其他屏 | 通过 | 主源码改动仅在 `ui/player/`（PlayerSeekUndo 新增、PlayerGestureHost、PlayerScreenLayout、PlayerScreenActions、PlayerScreenAudioLayer、PlayerOverlays、PlayerTopBarControls、PlayerChromeLayout、PlayerControls、PlayerBottomChrome）、`ui/theme/Color.kt` 遮罩色标、`ui/theme/ComponentTokens.kt` 删除已无引用的 `landscapeCompactTitleHeight`、`domain/InteractionTiming.kt` 新增 4 秒常量与中英 `player_seek_undo*` 字符串；首页/目录/设置/更新等其它屏未改。`HeroScrimStops` 未改，仅播放器顶/底遮罩与横屏顶栏布局变化。 |
| 不放宽既有断言或基线数字 | 通过 | 现有对比度阈值（顶栏/底栏纯白帧白图标 ≥3:1、overlay 文本 ≥4.5:1）未改且实测更余量（顶 3.13:1、底 3.93:1）；`PlayerChromeLayoutTest` / `PlayerOverlayContrastTest` / `MediaOverlayTokensGateTest` / `PlayerChromePolishTest` 等既有门禁未放宽。`Q3PlayerCompactTest` 横屏预算断言随设计由 80/176dp 收紧为 48/144dp（更小占用），并新增同行居中、48dp 整行、不重叠断言；`PlayerChromeLayoutTest.topBarActionRowPrecedesTitleBlockInBothOrientations` 保持原断言通过。受影响的 25 张既有基线仅按新渐变与横屏一行外观重录（scrim 与顶栏布局），未改任何基线阈值数字。detekt 基线仅对 4 条既有函数签名（PlayerGestureHost×3、PlayerAudioLayer×1）按新增/透传参数重键，条目数不变；新增问题全部改代码消除。 |
| 不许用衬底、描边、外框或端帽换可见性 | 通过 | 进度条/顶栏/底栏未新增衬底、描边、外框或端帽；G-32 只把顶部/底部遮罩色标改为近线性渐变，未加任何边框或衬底；G-33 顶部一行无新增描边/外框；G-30 撤销入口直接复用既有共享组件 `AppHudPill`（与锁定倍速胶囊同一实现，surface + 发丝边 + 胶囊形为组件固有样式），不是为可见性新增的衬底/描边替换方案。 |
| 不许给按钮加实心激活底块 | 通过 | 未给任何按钮增加实心激活底块；顶栏/底栏按钮激活态与按压层保持 Q10 统一实现。 |
| 验收必须量元素之间的相对边界 | 通过 | `bounds-report.md` 全部以相对边界给出：撤销入口右缘与内容盒右缘差 0px、视觉底边与常驻细条上沿 13dp（触点 6dp）、展开态与传输组 8dp（触点）/15dp（视觉）；横屏返回右缘→标题左缘 47px、长标题路径右缘→按钮组 57px（28.5dp）、按钮组右缘对齐内容盒右缘；收起逐帧同帧顶部上移 31px 与底部下移 5px 反向位移。 |
| 不许与常驻控件冲突（G-30） | 通过 | 收起态撤销入口高于常驻细进度条不重叠；展开态高于底栏上沿 8dp（触点）；手势进度相位（含气泡显示）期间隐藏，气泡消失后再出现；弹层/锁定/终态/PiP 下隐藏。 |
| 顶部遮罩用渐变而非阴影 / 底部按钮与标题路径不叠加多余阴影（G-32） | 通过 | 顶部/底部遮罩均为 `overlayScrimBrush` 纵向线性渐变，逐行像素与色标解析值差 ≤1/255，无非线性平台段；标题路径与无标题参照帧外围 2–4px 环差异 0；底部 56 个按钮周边采样点与理论渐变最大差 1；三个播放器文件无 shadow/textShadow/elevation 用法；底栏与顶栏控件仅由渐变遮罩保证可读性，无额外阴影层。 |
