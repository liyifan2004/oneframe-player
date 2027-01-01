module: test/ui/theme/
level: L2
parent: ../CLAUDE.md
members:
  ThemeDefaultsTest.kt: 主题默认值契约（未提供主题时两个 CompositionLocal 的默认值等于 LIGHT + AMBER 工厂输出，1 个用例）
  AppFocusIndicationTest.kt: 焦点指示工厂契约（动态提供者构造的实例按提供者引用与参数判等、固定颜色次构造器可创建节点，2 个用例）
  ComponentTokensTest.kt: 组件令牌同源门禁（卡片内边距与设置入口行尺寸来自间距阶梯且大小关系成立，1 个用例）
  AppIconsTest.kt: 图标集构造门禁（反射遍历 AppIcons 每个图标属性，断言 24dp 视口、名称非空、至少一条非空路径；顶栏与页签图标共享 1.5dp 描边源与 outline 填充策略，2 个用例）
  ControlColorsTest.kt: 控件配色契约（开关、单选、滑杆配色等于语义 token；播放器主按钮在媒体覆盖层与主题表面两种场景取色，2 个用例）
  PaletteContrastTest.kt: 新色板对比度门禁：遍历 3 已解析模式 × 3 强调色断言正文/语义文字对 bg/surface/surfaceSunken ≥4.5:1、controlTrack 对 surface 与 bg 在 1.8–3.0 之间、onAccent/accent、onDanger/danger、onAccentSoft/accentSoft 与 surface、danger/dangerSoft 与 textPrimary/Secondary 对 soft 容器、borderControl 与 focusRing ≥3:1、soft 合成规则、scrim 40%/60%/70%、无冷蓝紫、高对比模式与 legacy 派生别名（按 3 × 3 外观组合）、desaturatedPreview 降低强调色彩度且保持 onAccent 对比 ≥4.5:1、媒体遮罩 SubtitleTextColor/Hero（60%→78% 上下界、单调与对比度）/Scrub/Hud/锁定遮罩与派生透明度
  AppTypographyTest.kt: 字阶门禁（字号仅 11/13/15/17/22/28sp、字重仅 400/500/600、行高 ×1.35 取整、字距 0、八语义角色字号/字重/无内置颜色、legacy 15 槽位重指向新角色、AppShapes 与 AppRadii 同源）
  DesignSystemGateTest.kt: 经 KotlinSourceScanner 词法遮蔽注释与字符串，含顶部安全区、裸 dp 与页面布局语义门禁（ui/theme 之外禁止任意裸 dp 字面量，页面布局禁止散落 112/63dp 与 screenHorizontal 减法；设置一级菜单必须引用 AppSettingsLayout/AppLayout token），门禁仅 Color.kt 与 AppFocusIndication 按压/焦点动画白名单允许 copy(alpha = …) 派生色，并锁定 DesignSystemPreviews + FormFactorPreviews 至少 18 个 @Preview 且每个声明 name/group/widthDp/heightDp/showBackground，覆盖底部弹层样张、播放器控制层焦点态、高对比度预览与 Phone/Foldable/Tablet/Desktop 16 个多形态预览，同时扫描 app/src/main/java 全部 Kotlin 源码门禁 ui/theme 之外硬编码颜色、copy(alpha = …) 派生色（白名单 Color.kt 与 AppFocusIndication）、数字 tween/曲线/裸 spring、非 token 图标尺寸（含 requiredSize）、裸 dp 字面量、模糊效果、顶部安全区与页面布局语义、滑块与 AppLinearProgress 默认轨道必须引用 inactiveTrack、设计系统预览覆盖底部弹层/播放器焦点态/高对比度/四档形态并保持 @Preview 格式，新增 Settings/Search/Tags/Import/History/Favorites/Player 页面级 @Preview 至少三个代表态且经 OneFrameTheme 组合的门禁
  ThemeResourceConsistencyTest.kt: values / values-v27 / values-v31 三档 Light/Dark/Black 主题与 Splash 样式、导航栏明暗与 startup_* / theme_accent_* 三档资源存在性、黑框白芯应用图标与三套 Splash、纯黑主题不回退浅色、挂件中性进度色对新三档表面与填充 ≥3:1、系统表面图标 lucide 描边规范断言（6 个用例）
  TvFocusScalePolicyTest.kt: TV/键盘焦点不缩放源码门禁（全仓主源码不得出现 tvFocusScale / TvFocusScale / shouldScaleFocusedItem / rememberShouldScaleFocusedItem、FocusScale.kt 已删除、AppFocusIndication 无 1.05× 缩放常量且 ui/theme 不再引入焦点缩放动画、AppFocusDefaults 只保留 3dp 外圈 / 2dp 内圈 / 16% 底色焦点环、共享媒体行与按钮/目录卡/首页轨道/页签骨架均不接入焦点缩放且保留共享焦点环与 AppClickableSurface，3 个用例）
  AppFocusDefaultsTest.kt: 焦点环圆角随 AppShapes 8/12/18/24/24 推导、RectangleShape 推导 0dp 与未知形状回退 12dp；AppShapes 与 AppRadii/AppComponentTokens 圆角同源及 pill 全圆角断言
  TvTypographyPolicyTest.kt: TV 10-foot 字号策略测试（1.2× 仅 TV 生效、手机倍率不变、应用夹取与总倍率 2.0× 封顶、非法输入回退）
  ThemePreviewTokensTest.kt: 主题迷你样张尺寸单测（AppThemePreviewTokens.previewHeight 覆盖上下内边距与双行内容所需高度，且高于 48dp 触控基线）
  FocusStabilityAndOverlayTokensTest.kt: 焦点环跨主题/输入模式稳定性与新增播放器遮罩 token 纯 JVM 测试（rememberUpdatedState 动态颜色、节点绘制期读取、新增次级文字与遮罩 alpha 及白字对比度 ≥4.5:1，2 个用例）
  MediaOverlayTokensGateTest.kt: MediaOverlayTokens 孤立 token 与对比度源码门禁（Color.kt 声明的每个 token 在 Color.kt 外至少被引用一次、AbLoopHighlight 35% 纯白属性、次级文字/强调文字/次级图标与全部深色遮罩 alpha 顺序及最坏合成底对比度 ≥4.5:1 或 ≥3:1、底栏呼出遮罩中段 scrim 60% 且贴底 scrimDense 88% 不超过该档、共享按压覆盖层叠在遮罩最坏合成底后纯白一级/次级图标文字对比度 ≥4.5:1，4 个用例）
  ThemeHapticsTest.kt: 应用级触觉开关注入 Robolectric + Compose UI 测试（OneFrameTheme 关闭触觉时 W0 新组件点击不触发 View 触觉且 LocalHapticsEnabled=false、开启时经 View.performHapticFeedback 发出 CLOCK_TICK、运行时切换开关即时生效，3 个用例）
  ThemeHighContrastPolicyTest.kt: 高对比度主题读取测试（Secure/Global 开关纯规则、Theme 首帧安全默认 false、组合期经 Dispatchers.IO 读取后写回状态、ContentObserver 回调仅调度后台刷新不主线程查 Settings，2 个用例）
  ThemeTransitionPolicyTest.kt: 主题切换过渡测试（shouldAnimateThemeColors 浅深同侧才动画、跨明暗含高对比调色板立即 snap 纯规则；Theme 以非快照 PreviousTargetColorsHolder 保存上一目标色并在 SideEffect 更新、组合期不以 mutableStateOf 持有或读取快照值，颜色动画使用 Motion.shortSpring<Color>() 且不含 tween/MotionDuration/MotionEasing/updateTransition，2 个用例）
  PlayerLayoutTokensTest.kt: 播放器布局 token 纯 JVM 单测（横屏音频页 landscapeLyricsReserve 72dp、landscapeArtworkChromeReserve 64dp、landscapeArtworkMinSize 72dp 数值与关系断言，1 个用例）
  PressFeedbackPolicyTest.kt: 按压反馈单一策略纯 JVM 测试（AppFocusDefaults 16% accent + 12% onAccent 与中性 10% 变体 token、共享 AppPressIndication 与控件逐项挂载边界（AppClickableSurface/AppCard/AppTextButton/MediaListRow 直接覆盖层，AppIconButton/AppFocusIconButton/AppButton/AppButtons/ChoiceChip/FilterChips/AppCheckbox/AppRadio/AppSwitch/AppHudPill 视觉盒覆盖层）、禁止整块底色替换式按压与残留 pressedColor/pressedContainerColor/OverlayControlPressed、AppFocusIndication 默认 drawPressOverlay = true 且支持 rememberNeutralPressIndication、OneFrameTheme 经 LocalIndication 注入覆盖层且不引入 ripple，3 个用例）
  MotionSpringFactoryTest.kt: Motion 泛型弹簧工厂测试（microSpring/shortSpring/mediumSpring 三档共享阻尼比 1.0 与 1200/700/420 刚度并支持 Color、Dp、IntOffset 等非 Float 值、与 Motion.micro/short/medium 及进出预设一致；追加 longSpring 共享阻尼比 1.0 与 260 刚度且与 Motion.long 一致，3 个用例）
  MotionOptionsTest.kt: Q18 动效可选项契约测试（默认关闭与既有 Enter/Exit 及 short/micro 弹簧逐字段一致；增强动效取明显档 medium/short 与 16dp/8dp；长动效取 motionLong 档 long/medium 并保留 8dp/4dp；两档叠加 long/medium + 16dp/8dp；四档临界阻尼 95% 收敛时长 137/179/231/294ms 数值锁定，5 个用例）
  DesignPaletteTest.kt: 新色板工厂与兼容契约单测（工厂确定性、accentSoft/dangerSoft compositeOver 合成、SYSTEM 解析永不进入 BLACK、AppDesignPalette.accentId/resolvedMode 与工厂一致、AppAppearancePolicy 九旧主题 9 × 2 迁移表与非法值回退、AppColors 19 字段与派生扩展指向新 token（inactiveTrack→controlTrack、surfaceHigh→surfaceSunken）、强调色 deepColor、四档图标尺寸与旧 13 档、三档 spring 阻尼 1.0 与进出预设，9 个用例）
  SurfaceSeparationTest.kt: 三层表面层级门禁（遍历 3 模式 × 3 强调色断言 bg/surface/surfaceSunken 互不相同且明度按模式有序）
  PlaceholderCoverPaletteTest.kt: 无缩略图生成封面色板测试（三模式 forSeed 四档中性灰阶 R=G=B、四档两两不同且第二色更暗、textTertiary 图标对每档底色 ≥3:1、同 seed 确定、配色不随强调色变化、三强调色色相差 ≥30° 且 hex 互异，2 个用例）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
