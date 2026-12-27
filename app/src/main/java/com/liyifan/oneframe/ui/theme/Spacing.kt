/*
[INPUT]: 依赖 androidx.compose.ui.unit.dp 与 Dp；依赖同包 AppComponentTokens.TouchTarget
[OUTPUT]: 导出 Spacing（4dp 基础间距阶梯）、AppSpacing（按格式塔关系定义的产品语义间距，含紧凑控件组间距 compactControlGap）、AppSize（组件尺寸令牌）与 AppThreshold（布局阈值令牌）
[POS]: ui/theme 的间距、组件尺寸与布局阈值唯一真相源。padding / 间距 / Spacer 只引用 Spacing 或 AppSpacing；组件宽高与偏移只引用 AppSize 或组件/页面尺寸令牌；布局退化阈值只引用 AppThreshold。Spacing 不得用于 width / height / offset / size 或算术表达式。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 4dp 基础网格阶梯（4 的倍数）。 */
object Spacing {
    val none: Dp = 0.dp
    val s4: Dp = 4.dp
    val s8: Dp = 8.dp
    val s12: Dp = 12.dp
    val s16: Dp = 16.dp
    val s20: Dp = 20.dp
    val s24: Dp = 24.dp
    val s32: Dp = 32.dp
}

/**
 * 语义化间距，按格式塔原则赋值：
 * - 接近性：组内强关联用 tightGap(4) / inlineGap(8)，组件之间用 controlGap(8) / itemGap(12)。
 * - 相似性：同角色容器复用同一 cardPadding(16) 与 cardGap(12)。
 * - 连续性与对齐：所有页面统一 screenHorizontal(16) 作为栅格基线。
 * - 共同区域：卡片内部 16，嵌套子块 12，卡片与独立区块间 16，大区块间 24。
 * - 图底关系：底部弹层左右 20、底部 24，将弹层与底层页面区分开。
 */
object AppSpacing {
    /** 页面左右栅格基线（16） */
    val screenHorizontal: Dp = Spacing.s16

    /** 顶栏下首块内容起始（4） */
    val screenTop: Dp = Spacing.s4

    /** 列表底部安全留白（32） */
    val screenBottom: Dp = Spacing.s32

    /** 独立大区块之间（24，如主题区 → 播放区） */
    val sectionGap: Dp = Spacing.s24

    /** 区块标题与其内容之间（12） */
    val sectionHeaderGap: Dp = Spacing.s12

    /** 独立卡片/模块之间（16） */
    val blockGap: Dp = Spacing.s16

    /** 网格与同级列表项之间（12） */
    val cardGap: Dp = Spacing.s12

    /** 卡片内边距（16） */
    val cardPadding: Dp = Spacing.s16

    /** 紧凑卡片/列表行内边距（12） */
    val cardPaddingCompact: Dp = Spacing.s12

    /** 图标与文字等强关联行内间距（8） */
    val inlineGap: Dp = Spacing.s8

    /** 标题与副标题等极强关联间距（4） */
    val tightGap: Dp = Spacing.s4

    /** 按钮组/控件组之间（8） */
    val controlGap: Dp = Spacing.s8

    /** 窄宽播放器中心控制组紧凑按钮间距（4） */
    val compactControlGap: Dp = Spacing.s4

    /** 底部弹层左右内边距（20） */
    val sheetHorizontal: Dp = Spacing.s20

    /** 底部弹层底部内边距（24） */
    val sheetBottom: Dp = Spacing.s24

    /** 弹层标题与说明（4） */
    val sheetTitleGap: Dp = Spacing.s4

    /** 弹层内选项之间（8） */
    val sheetOptionGap: Dp = Spacing.s8
}

/**
 * 组件尺寸令牌：组件自身的宽、高、偏移等几何尺寸，不再借用 Spacing 间距阶梯。
 */
object AppSize {
    /** 全局最小触控热区（48dp）。 */
    val TouchTarget: Dp = AppComponentTokens.TouchTarget

    /** 首页宽屏侧边导航栏宽度（80dp）。 */
    val NavigationRailWidth: Dp = 80.dp

    /** 底部导航栏最小高度（64dp）。 */
    val NavigationBarMinHeight: Dp = 64.dp

    /** 侧边导航项最小高度（56dp）。 */
    val NavigationRailItemMinHeight: Dp = 56.dp

    /** 底部导航选中胶囊指示器宽度（64dp）。 */
    val NavigationBarIndicatorWidth: Dp = 64.dp

    /** 侧边导航选中胶囊指示器宽度（56dp）。 */
    val NavigationRailIndicatorWidth: Dp = 56.dp

    /** 导航选中胶囊指示器高度（32dp）。 */
    val NavigationIndicatorHeight: Dp = 32.dp

    /** 媒体信息标签列最小宽度（72dp）。 */
    val MediaInfoLabelMinWidth: Dp = 72.dp

    /** 均衡器频段标签列最小宽度（60dp）。 */
    val EqualizerFrequencyLabelMinWidth: Dp = 60.dp

    /** 均衡器增益标签列最小宽度（64dp）。 */
    val EqualizerGainLabelMinWidth: Dp = 64.dp

    /** 播放器 HUD 居中后垂直上移距离（112dp）。 */
    val PlayerHudVerticalOffset: Dp = 112.dp

    /** 设置页图标样式单列预览尺寸（56dp）。 */
    val IconPreviewSize: Dp = 56.dp

    /** 选中态圆形徽标容器尺寸（16dp）。 */
    val SelectionBadgeSize: Dp = 16.dp

    /** 加载态占位容器最小高度（96dp）。 */
    val LoadingStateMinHeight: Dp = 96.dp

    /** 导入分组缩进分隔线起始偏移（56dp）。 */
    val ImportRowDividerInset: Dp = 56.dp

    /** 骨架占位条相对文本行高的行高收窄量（4dp）。 */
    val SkeletonBarVerticalInset: Dp = 4.dp

    /** 骨架占位条最小高度与滚动内容底部渐隐高度（8dp）。 */
    val SkeletonBarMinHeight: Dp = 8.dp

    /** 滚动内容底部渐隐提示高度（32dp）。 */
    val ScrollHintFadeHeight: Dp = 32.dp

    /** 固定头部下方滚动区顶部渐隐高度（12dp）。 */
    val ScrollHintTopFadeHeight: Dp = 12.dp
}

/**
 * 布局阈值令牌：组件或布局在窄宽/大字号下退化到紧凑形态的宽度边界。
 */
object AppThreshold {
    /** 平铺媒体行尾部操作并排所需最小可用宽度（308dp）。 */
    val CompactRowWidth: Dp = 308.dp

    /** 媒体信息短字段两列布局所需最小可用宽度（304dp）。 */
    val MediaInfoTwoColumnMinWidth: Dp = 304.dp

    /** 目录双窗格左栏宽度下限（280dp）。 */
    val FolderDualPaneListMinWidth: Dp = 280.dp

    /** 大字号目录双窗格左栏宽度下限（336dp，280 + 56）。 */
    val FolderDualPaneLargeFontListMinWidth: Dp = 336.dp
}
