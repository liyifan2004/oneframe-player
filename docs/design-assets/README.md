# 设计资产归档

本目录保存 OneFrame（一格）视觉设计阶段产出的提案、图标母版与导出脚本，取代未纳入版本控制的 `.tmp/design-20261216/`。

## 内容清单

- `asset-naming.md`：占位/空态、缩略图与商店素材命名规范。
- `contrast-matrix.md`：三已解析模式 × 三强调色（9 套外观组合）对比度矩阵与 OKLCH 色阶报告（`python3 scripts/design-token-audit.py` 只读生成）。
- `color-vision-audit.md`：色觉缺陷模拟审计（protan/deutan/tritan 三色区分度测试结论）。
- `brand-guidelines.md`：品牌专项规范（字标字重/字距/最小尺寸、品牌色映射、图标禁止项与安全区）。
- `store/`：商店素材 5 份——`icon-512.png`（512×512）、`feature-graphic-1024x500-warm.png` / `feature-graphic-1024x500-ink.png`（暖纸编辑 / 深墨影院，1024×500）、`phone-01-home-1080x2400.png` / `phone-02-settings-1080x2400.png`（首页 / 设置截图，1080×2400）；命名与尺寸由 `scripts/preflight.sh` 只读校验。

- `icons/*-export.svg`：7 套图标候选彩色导出 SVG（01 单格、02 叠格、03 悬格、04 胶片、05 取景框、06 折格、07 一口）；母版定义位于 `build_icons.py` 的 `VARIANTS`，运行脚本按需生成 `icons/svg/` 母版与 `icons/exports/` PNG 预览。
- `proposals/ui-proposal.html`：整体 UI 改版提案（配色、组件与页面方向）。
- `proposals/icons-showcase.html`：图标候选展示对比页。
- `design-adoption-baseline.json`：设计系统采用度基线（`python3 scripts/design-adoption-audit.py --write-baseline` 生成，CI 用 `--check` 棘轮只允许下降）。
- `build_icons.py`：从 7 套 SVG 母版生成母版/彩色导出 SVG 与 24/48/512/1024 PNG 预览的可重复脚本。

## 已落地到应用

- 自适应图标：`res/mipmap-anydpi-v26/ic_launcher.xml`、`res/mipmap-anydpi-v26/ic_launcher_round.xml`（前景 `drawable/ic_launcher_foreground.xml` + 背景 `color/ic_launcher_background`）。
- Android 13+ 单色主题图标：`res/mipmap-anydpi-v33/ic_launcher*.xml`（`drawable/ic_launcher_monochrome.xml`）。
- 启动画面图标：`values/themes.xml` 中 `Theme.OneFrame.Splash.Light/Dark/Black` 引用 `@drawable/ic_launcher_foreground_black_frame`。
- 关于页品牌标记：`AboutScreen.kt` 使用 `ic_launcher_monochrome` 主题着色显示。

## 主题巡检截图

- `theme-screens/settings/*.jpg`：9 套已解析外观（3 已解析模式 × 3 强调色）设置页基线截图，文件名为 `mode_accent.jpg`（如 `light_amber.jpg`、`dark_moss.jpg`、`black_berry.jpg`，由 `ThemeAuditScreenshotTest` 生成）。
- `theme-screens/folder/*.jpg`：9 套已解析外观目录网格页基线截图，文件名为 `folder_mode_accent.jpg`。
- `theme-screens/home/*.jpg`：9 套已解析外观首页基线截图，文件名为 `home_mode_accent.jpg`。
- `theme-screens/player/*.jpg`：9 套已解析外观音频播放器布局基线截图，文件名为 `player_mode_accent.jpg`（AudioPlayerLayout + TopBarOverlay + 播放/进度控件）。
- `theme-screens/font/*.jpg`：6 张字号巡检基线（设置页 1.3×/1.5×/2.0×、目录网格/首页/播放器 2.0×，浅色琥珀外观）。
- 重新生成：`./scripts/theme-audit.sh`（自动安装 debug/androidTest APK，运行截图测试并拉取到 `build/theme-audit/`）。
- 像素对比：`./scripts/theme-audit.sh --compare`（使用 ImageMagick RMSE 与 42 张基线对比，默认阈值 0.03，可用 `THEME_AUDIT_RMSE_THRESHOLD` 覆盖；截图缺失、数量不符或解析失败即失败）。
- 四屏 × 9 套已解析外观 36 张 + 字号巡检 6 张共 42 张基线截图齐全；`scripts/docs-gate.py` 校验基线数量为 9 套已解析外观 × 4 屏 + 6 张字号 = 42 张。

## 导出流程

1. 修改 `docs/design-assets/build_icons.py` 中的 `VARIANTS`（或对应图标 SVG 定义）。
2. 运行 `python3 docs/design-assets/build_icons.py`：脚本自动创建 `icons/svg/` 与 `icons/exports/`，写出 7 套母版 `icons/svg/<slug>.svg`、彩色导出 `icons/<slug>-export.svg` 与 `icons/exports/<slug>-{24,48,512,1024}.png`。PNG 导出依赖本机可用的 `rsvg-convert`、ImageMagick（`magick`/`convert`）、Inkscape 或 Python `cairosvg` 之一（可用环境变量 `SVG_TO_PNG_CLI` 指定命令名）；仅需 SVG 时运行 `python3 docs/design-assets/build_icons.py --svg-only`。
3. 将最终图形同步到 `drawable-nodpi/ic_launcher_foreground[_inverted|_black_frame].png`、`drawable-nodpi/ic_launcher_monochrome[_black_frame].png` 与 `mipmap-anydpi-v26/v33/ic_launcher*.xml`（三款可选样式见 `docs/design-assets/brand-guidelines.md`）。
4. 运行 `./gradlew assembleDebug lintDebug` 并核对启动画面与关于页品牌标记。
