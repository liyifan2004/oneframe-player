/*
[INPUT]: 依赖 androidx.compose.ui.unit.dp 与 Dp、androidx.compose.foundation.shape.CircleShape 与 androidx.compose.ui.graphics.Shape
[OUTPUT]: 导出 AppRadii（small 8dp、control 12dp、card 16dp、sheet 24dp、pill 全圆角 CircleShape）、AppSheetShape（仅顶部 24dp 圆角的底部弹层形状）、AppComponentTokens（HairlineWidth 1dp、TouchTarget 48dp、ButtonHeight 48dp、ButtonCornerRadius 12dp、FieldLeadingIconSize 20dp、ChipMinHeight 48dp/ChipMinWidth 48dp、IconButtonSize 48dp、IconButtonVisualSize 40dp、IconTextGap 8dp 与 IconButtonIconInset 8dp（图标按钮统一 24dp 光学网格）、IconButtonCornerRadius 24dp、形状体系圆角 ShapeCornerRadiusExtraSmall 8dp/ShapeCornerRadiusSmall 12dp/ShapeCornerRadiusMedium 16dp/ShapeCornerRadiusLarge 24dp/ShapeCornerRadiusExtraLarge 24dp（large 别名）、CardBorderWidth 1dp、SelectionBorderWidth 2dp/紧凑 1.5dp、CheckboxSize 24dp/边框 1.5dp/标题对齐上移量 CheckboxTitleAlignOffset 12dp、GroupedCardCornerRadius 16dp、NoElevation 0dp、SemanticsAnchorSize 1dp、BadgePaddingVertical 2dp/BadgeContentGap 2dp/BadgeMaxWidth 96dp/StatusDotSize 6dp、EmptyStateIconContainerSize 56dp、BrandMarkSize 72dp、SwitchFocusCornerRadius 24dp、BadgeRadius 8dp、ProgressHeight 4dp、ProgressThinHeight 2dp、ProgressCollapsedSlotHeight 2dp（与 ProgressThinHeight 同值）、ProgressSeparatorWidth 1dp、MenuShadowElevation 3dp、MenuItemLeadingSlotEndPadding 44dp、Spinner 小/中/大三档尺寸与线宽、ScrubBubbleWidth 76dp 最小宽/ScrubBubblePreviewWidth 188dp 最小宽/ScrubPreviewWidth 176dp/ScrubPreviewHeight 100dp/ScrubPreviewLift 140dp、刻度尺组件尺寸 RulerHorizontalInset 24dp/RulerHeight 48dp/RulerLabelCircleSize 32dp/RulerMajorTickWidth 2dp/RulerMinorTickWidth 1dp/RulerCursorWidth 2dp/RulerMajorTickHeight 18dp/RulerMinorTickHeight 10dp/RulerCursorHeight 36dp/RulerSelectionHeight 28dp/RulerBoundaryTickHeight 28dp、滑杆中心刻度线 SliderCenterTickWidth 2dp/SliderCenterTickHeight 28dp）、AppLayout（页面左右/底部基线、顶栏分隔线间距、分组 inset、对话框尺寸、单栏/横幅限宽）、AppList（列表行最小高度/内边距/行距/媒体缩略图尺寸，新增共享媒体列表行 mediaRowMinHeight 64dp / mediaRowPaddingHorizontal 16dp / mediaRowPaddingVertical 12dp / mediaRowThumbWidth 96dp / mediaRowThumbHeight 54dp）、AppCard（卡片内边距与行内边距）、AppHomeLayout（首页 Hero 横竖屏最小高度）、AppThemePreviewTokens（主题迷你样张色块与线条尺寸及 previewHeight 64dp 预览容器高度）、AppSettingsLayout（设置一级菜单与入口行尺寸、大屏单列内容限宽 contentMaxWidth 640dp、带图标行分隔线左起偏移 dividerInsetWithLeadingIcon 56dp）、AppPlayerLayout（播放器布局与进度条/按钮保留尺寸、步进按钮最小边 52dp 自适应胶囊宽与 28dp 圆角、中心控制组 304dp 常规所需宽与 48/48/48dp 紧凑尺寸/24dp 圆角 token、呼出态底部遮罩高度 chromeScrimHeight 112dp、顶部遮罩高度 topBarScrimHeight 144dp、横屏展开态进度条轨道中心 landscapeSeekBarCenterY 36dp、横屏音频页歌词块/封面信息区/封面最小边长预留 token 与横屏队列面板限宽 queueSheetLandscapeMaxWidth 400dp、常驻进度条圆角安全间隙 collapsedProgressCornerGap 2dp 与 API < 31 回退内缩 collapsedProgressFallbackInset 32dp）
[POS]: ui/theme 的组件级 token 真相源。AppRadii 定义新四档圆角与胶囊形状，legacy AppComponentTokens.ShapeCornerRadius* 与 AppShapes 同源重指向 8/12/16/24/24；按钮、芯片、图标按钮、描边与角标尺寸统一引用，避免界面散落魔法常量；播放器步进按钮按宽度自适应胶囊且中心控制组在窄宽下切换紧凑尺寸；常驻进度条圆角安全间隙与低版本回退内缩收口于此。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 形状圆角语义 token：小 8 / 控件 12 / 卡片 18 / 弹层顶角 24 / 胶囊全圆角。 */
object AppRadii {
    val small: Dp = 8.dp
    val control: Dp = 12.dp
    val card: Dp = 16.dp
    val sheet: Dp = 24.dp
    val pill: Shape = CircleShape
}

/** 底部弹层形状：仅顶部两角取 24dp 圆角，底边与屏幕底贴合不露角部缺口。 */
val AppSheetShape: Shape = RoundedCornerShape(
    topStart = AppRadii.sheet,
    topEnd = AppRadii.sheet,
)

object AppComponentTokens {
    /** 全局最小触控高度（48dp）。 */
    val TouchTarget: Dp = 48.dp

    /** 主/次按钮与顶部操作按钮高度。 */
    val ButtonHeight: Dp = TouchTarget

    /** ChoiceChip 最小高度（与全局 48dp 触控基线一致）。 */
    val ChipMinHeight: Dp = TouchTarget

    /** ChoiceChip 最小宽度（短标签同样保证 48dp 触控热区）。 */
    val ChipMinWidth: Dp = TouchTarget

    /** 发丝描边宽度（1dp）。 */
    val HairlineWidth: Dp = 1.dp

    /** 形状体系各档圆角（与 AppRadii 同源，供焦点环按 shape 对齐角半径；extraLarge 复用 large 的 24dp 以兼容 Material3 弹层槽位）。 */
    val ShapeCornerRadiusExtraSmall: Dp = AppRadii.small
    val ShapeCornerRadiusSmall: Dp = AppRadii.control
    val ShapeCornerRadiusMedium: Dp = AppRadii.card
    val ShapeCornerRadiusLarge: Dp = AppRadii.sheet
    val ShapeCornerRadiusExtraLarge: Dp = AppRadii.sheet

    /** 独立图标按钮触达尺寸（48dp）。 */
    val IconButtonSize: Dp = TouchTarget

    /** 图标与文字标签的统一间距（8dp），供按钮标签布局与像素换算引用。 */
    val IconTextGap: Dp = 8.dp

    /** 图标按钮视觉容器尺寸（40dp：24dp 图标 + 四周各 8dp 统一留白）。 */
    val IconButtonVisualSize: Dp = 40.dp

    /** 图标按钮图标与视觉容器边缘的统一留白（8dp）。 */
    val IconButtonIconInset: Dp = 8.dp

    /** 48dp 圆形图标按钮焦点环圆角。 */
    val IconButtonCornerRadius: Dp = 24.dp

    /** 卡片/控件 1dp 边框宽度。 */
    val CardBorderWidth: Dp = 1.dp

    /** 选中态强调边框宽度（跨页面统一的选中描边）。 */
    val SelectionBorderWidth: Dp = 2.dp

    /** 列表行选中态紧凑描边宽度。 */
    val SelectionBorderWidthCompact: Dp = 1.5.dp

    /** 复选框描边宽度。 */
    val CheckboxBorderWidth: Dp = 1.5.dp

    /** 选择标记容器尺寸。 */
    val CheckboxSize: Dp = 24.dp

    /** 复选框与标题行顶部对齐时 48dp 触控热区的上移量（视觉方框对齐首行文字中心）。 */
    val CheckboxTitleAlignOffset: Dp = 12.dp

    /** 分组列表卡片圆角（与卡片 medium 一致）。 */
    val GroupedCardCornerRadius: Dp = ShapeCornerRadiusMedium

    /** 零投影与外层表面零色调抬升。 */
    val NoElevation: Dp = 0.dp

    /** 无障碍语义播报锚点节点尺寸（视觉不可见）。 */
    val SemanticsAnchorSize: Dp = 1.dp

    /** 状态徽标上下内边距。 */
    val BadgePaddingVertical: Dp = 2.dp

    /** 徽标图标与文案间距。 */
    val BadgeContentGap: Dp = 2.dp

    /** 标签徽标最大宽度。 */
    val BadgeMaxWidth: Dp = 96.dp

    /** 观看状态圆点直径。 */
    val StatusDotSize: Dp = 6.dp

    /** 空态图标容器尺寸。 */
    val EmptyStateIconContainerSize: Dp = 56.dp

    /** 关于页品牌徽标容器尺寸。 */
    val BrandMarkSize: Dp = 72.dp

    /** 开关焦点环圆角。 */
    val SwitchFocusCornerRadius: Dp = 24.dp

    /** 角标与小容器圆角。 */
    val BadgeRadius: Dp = ShapeCornerRadiusExtraSmall

    /** 按钮圆角（与 MaterialTheme.shapes.small 的 12dp 一致）。 */
    val ButtonCornerRadius: Dp = ShapeCornerRadiusSmall

    /** 输入框前置/后置图标标准尺寸。 */
    val FieldLeadingIconSize: Dp = AppIconSize.s20

    /** 媒体卡与更新进度条标准高度。 */
    val ProgressHeight: Dp = 4.dp

    /** 常驻播放细进度条高度。 */
    val ProgressThinHeight: Dp = 2.dp

    /** 常驻细条槽位高度：与 2dp 轨道等高，无衬底、无描边、无端帽，轨道贴屏幕底边。 */
    val ProgressCollapsedSlotHeight: Dp = ProgressThinHeight

    /** 双色进度轨道中已播段与未激活段之间的表面色分隔带宽度。 */
    val ProgressSeparatorWidth: Dp = 1.dp

    /** 下拉菜单投影（M3 菜单 3dp 例外）。 */
    val MenuShadowElevation: Dp = 3.dp

    /** 下拉菜单带前置图标列时文字右侧对称内边距（12dp 边距 + 20dp 图标列 + 12dp 间距）。 */
    val MenuItemLeadingSlotEndPadding: Dp = 44.dp

    /** 按钮内加载指示器。 */
    val SpinnerSmallSize: Dp = AppIconSize.s18
    val SpinnerSmallStroke: Dp = 2.dp

    /** 行内/卡片加载指示器。 */
    val SpinnerMediumSize: Dp = AppIconSize.s24
    val SpinnerMediumStroke: Dp = 2.5.dp

    /** 页面级加载指示器。 */
    val SpinnerLargeSize: Dp = 40.dp
    val SpinnerLargeStroke: Dp = 3.dp

    /** 进度条拖动时间气泡最小宽度（纯时间文案，随内容与字体倍率加宽）。 */
    val ScrubBubbleWidth: Dp = 76.dp

    /** 含帧预览时的时间气泡最小宽度（内容超出时随字体倍率加宽）。 */
    val ScrubBubblePreviewWidth: Dp = 188.dp

    /** 帧预览缩略图尺寸。 */
    val ScrubPreviewWidth: Dp = 176.dp
    val ScrubPreviewHeight: Dp = 100.dp

    /** 含帧预览气泡相对进度条的上移距离。 */
    val ScrubPreviewLift: Dp = 140.dp

    /** 刻度尺组件左右边缘内缩：等于圆形标签触控热区的一半，使两端主刻度标签不越界。 */
    val RulerHorizontalInset: Dp = TouchTarget / 2

    /** 刻度尺刻度与指针绘制区高度（与触控基线一致）。 */
    val RulerHeight: Dp = TouchTarget

    /** 刻度尺圆形主刻度标签的视觉圆直径（外层仍为 48dp 触控热区）。 */
    val RulerLabelCircleSize: Dp = 32.dp

    /** 刻度尺主/次刻度线与当前值游标的线宽：主刻度 2dp、次刻度 1dp，游标 2dp。 */
    val RulerMajorTickWidth: Dp = 2.dp
    val RulerMinorTickWidth: Dp = 1.dp
    val RulerCursorWidth: Dp = 2.dp

    /** 刻度尺主/次刻度线高度与游标高度。 */
    val RulerMajorTickHeight: Dp = 18.dp
    val RulerMinorTickHeight: Dp = 10.dp
    val RulerCursorHeight: Dp = 36.dp

    /** 刻度尺左侧已选区间高亮带高度。 */
    val RulerSelectionHeight: Dp = 28.dp

    /** 刻度尺可选边界标记刻度高度（宽度复用 RulerMajorTickWidth 2dp，高于游标区其余刻度以标记阈值边界）。 */
    val RulerBoundaryTickHeight: Dp = 28.dp

    /** 滑杆中心（0 dB）刻度线尺寸：2dp 宽 × 28dp 高，高于 16dp 滑块直径，滑块居中时上下各外伸 6dp。 */
    val SliderCenterTickWidth: Dp = 2.dp
    val SliderCenterTickHeight: Dp = 28.dp
}

/** 页面级布局基线。 */
object AppLayout {
    val screenHorizontal: Dp = AppSpacing.screenHorizontal
    val screenBottom: Dp = AppSpacing.screenBottom
    val topBarDividerGap: Dp = Spacing.s8
    val groupedInset: Dp = Spacing.s8
    val rowContentInset: Dp = Spacing.s8
    val dialogMaxHeight: Dp = 360.dp
    val dialogMaxWidth: Dp = 360.dp
    val singleColumnMaxWidth: Dp = 420.dp
    val bannerMaxWidth: Dp = 560.dp
}

/** 列表与媒体行统一尺寸。 */
object AppList {
    val rowMinHeight: Dp = 52.dp
    val rowPaddingHorizontal: Dp = Spacing.s8
    val rowPaddingVertical: Dp = Spacing.s8
    val rowGapCompact: Dp = Spacing.s4
    val rowGapCard: Dp = AppSpacing.cardGap
    val mediaThumbWidth: Dp = 112.dp
    val mediaThumbHeight: Dp = 64.dp
    val compactThumbWidth: Dp = 84.dp
    val compactThumbHeight: Dp = 48.dp

    /** 共享媒体列表行规格：左右 16、上下 12、最小高 64、缩略图 96×54。 */
    val mediaRowMinHeight: Dp = 64.dp
    val mediaRowPaddingHorizontal: Dp = Spacing.s16
    val mediaRowPaddingVertical: Dp = Spacing.s12
    val mediaRowThumbWidth: Dp = 96.dp
    val mediaRowThumbHeight: Dp = 54.dp
}

/** 首页 Hero 卡片最小高度。 */
object AppHomeLayout {
    val heroMinHeightPortrait: Dp = 184.dp
    val heroMinHeightLandscape: Dp = 168.dp
}

/** 设置页主题迷你样张尺寸。 */
object AppThemePreviewTokens {
    /** 迷你样张容器高度：容纳上下内边距与两行内容（约 62dp），高于 48dp 触控基线避免强调色条与进度轨被裁切。 */
    val previewHeight: Dp = 64.dp
    val swatchWidth: Dp = 32.dp
    val swatchHeight: Dp = 20.dp
    val accentBarWidth: Dp = 28.dp
    val barHeight: Dp = 10.dp
    val shortBarWidth: Dp = 20.dp
    val progressTrackWidth: Dp = 44.dp
    val primaryLineHeight: Dp = 5.dp
    val secondaryLineHeight: Dp = 4.dp
    val progressHeight: Dp = 4.dp
}

/** 卡片统一内边距。 */
object AppCard {
    val padding: Dp = AppSpacing.cardPadding
    val paddingDense: Dp = AppSpacing.cardPaddingCompact
    val rowPaddingHorizontal: Dp = Spacing.s16
    val rowPaddingVertical: Dp = Spacing.s12
}

/** 设置页列表与入口行统一尺寸。 */
object AppSettingsLayout {
    val menuRowMinHeight: Dp = 56.dp
    val menuRowPaddingHorizontal: Dp = Spacing.s16
    val menuRowPaddingVertical: Dp = Spacing.s12
    val menuRowGap: Dp = AppSpacing.cardGap
    val entryRowMinHeight: Dp = 52.dp
    val entryRowPaddingVertical: Dp = Spacing.s12
    val entryRowPaddingHorizontal: Dp = Spacing.s16

    /** 大屏设置页单列内容最大宽度（640dp 居中）。 */
    val contentMaxWidth: Dp = 640.dp

    /** 带 32dp 前导图标入口行的分隔线左起偏移（16dp 内边距 + 32dp 图标 + 8dp 间距），对齐标题文字起点。 */
    val dividerInsetWithLeadingIcon: Dp = 56.dp
}

/** 播放器专用布局保留尺寸。 */
object AppPlayerLayout {
    val topClearance: Dp = 56.dp
    val contentHorizontal: Dp = 24.dp
    val bottomReserved: Dp = 148.dp
    val topControlsClearance: Dp = 44.dp
    val recordingIndicatorTop: Dp = 72.dp
    val snackbarBottomClearance: Dp = 120.dp
    val bufferingIndicatorSize: Dp = 44.dp

    /** 播放器呼出态底部线性渐变遮罩高度：落在规范 96–120dp 区间。 */
    val chromeScrimHeight: Dp = 112.dp

    /** 播放器呼出态顶部线性渐变遮罩高度：132–144dp 区间，承托顶栏并保证亮画面上图标 ≥3:1。 */
    val topBarScrimHeight: Dp = 144.dp

    /** 快进/快退步进按钮基准边长与最小宽度（宽度按内容自适应胶囊，不裁剪大字号文字）。 */
    val stepButtonSize: Dp = 52.dp
    val stepButtonCornerRadius: Dp = 28.dp
    val primaryButtonSize: Dp = 72.dp
    val primaryButtonCornerRadius: Dp = 36.dp

    /** 中心控制组五键常规排布所需宽度（48 + 52 + 72 + 52 + 48 + 4×8 = 304dp）。 */
    val centerControlsRequiredWidth: Dp = 304.dp

    /** 底栏横向滚动区右侧渐隐提示宽度（24dp）。 */
    val utilityScrollFadeWidth: Dp = 24.dp

    /** 可用宽度不足 304dp 时的中心控制组紧凑按钮尺寸与圆角（五键基础总宽 256dp，大字号步长按钮自适应增长仍可容纳于 320dp 屏）。 */
    val compactCenterSecondaryButtonSize: Dp = 48.dp
    val compactCenterStepButtonSize: Dp = 48.dp
    val compactCenterPrimaryButtonSize: Dp = 48.dp
    val compactCenterPrimaryButtonCornerRadius: Dp = 24.dp
    val unlockButtonSize: Dp = 56.dp
    val unlockButtonCornerRadius: Dp = 28.dp
    val titleLineGap: Dp = 2.dp
    val hudProgressWidth: Dp = 96.dp
    val seekBarCenterY: Dp = 28.dp

    /** 横屏展开态进度条轨道中心相对 48dp 槽位顶部位置：视觉轨道更贴近底栏（距槽底 12dp，小于竖屏 20dp）。 */
    val landscapeSeekBarCenterY: Dp = 36.dp
    val seekBarScrubTrackHeight: Dp = 6.dp
    val seekBarThumbRadius: Dp = 6.dp

    /** 常驻收起进度条圆角安全内缩：圆角半径外的安全间隙与 API < 31 读不到圆角时的回退内缩。 */
    val collapsedProgressCornerGap: Dp = 2.dp
    val collapsedProgressFallbackInset: Dp = 32.dp
    val seekBarScrubThumbRadius: Dp = 8.dp
    val abTrackHalfHeight: Dp = 3.dp
    val abMarkerHalfSize: Dp = 8.dp
    val abMarkerHalfWidth: Dp = 1.5.dp

    /** 横屏音频页有歌词时在封面下方为歌词块预留的基础高度（调用方按字体倍率缩放）。 */
    val landscapeLyricsReserve: Dp = 72.dp

    /** 横屏音频页高度预算中为封面下方标题与目录行预留的固定高度。 */
    val landscapeArtworkChromeReserve: Dp = 64.dp

    /** 横屏音频页高度预算收缩后的封面最小边长。 */
    val landscapeArtworkMinSize: Dp = 72.dp

    /** 横屏队列面板限宽（400dp），面板靠右形成侧栏并避免标题与时长之间过大空白。 */
    val queueSheetLandscapeMaxWidth: Dp = 400.dp
}
