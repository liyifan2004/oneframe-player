/*
[INPUT]: 依赖 androidx.compose.material3.Typography、Shapes、androidx.compose.ui.text.TextStyle、FontFamily、FontWeight、sp 与 foundation.shape.RoundedCornerShape；依赖 domain.FontScalePolicy 与同包 AppComponentTokens / AppRadii
[OUTPUT]: 导出 AppTextStyles（8 个语义字体角色：display 28/600、title 22/600、heading 17/600、item 15/500、body 15/400、caption 13/400、label 13/500、micro 11/500，行高统一字号 ×1.35 取整、字距 0、不内置颜色）、legacy AppTypography（15 个 Material3 槽位重指向 AppTextStyles 角色，W1–W4 迁移后删除）、TabularNumberFeature、TextStyle.tabular()、TV 字号倍率常量与 computeCombinedFontScale(systemFontScale, themeFontScale, television)、legacy AppShapes（五槽重指向 8/12/18/24/24）
[POS]: ui/theme 的字体层级、数字对齐、圆角形状与 TV 字号策略真相源。字号只允许 11/13/15/17/22/28sp，字重只允许 400/500/600，全部使用系统无衬线字体；AppTextStyles 为唯一语义字阶入口，AppTypography 仅保留旧角色名并映射到同名字号与字重供 W1–W4 迁移；AppShapes 旧槽位与 AppRadii 同源（medium 改为 18dp 卡片圆角）；TV 设备在应用倍率之上叠加 1.2× 字号并受总倍率 2.0× 封顶，触屏手机保持原倍率。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.liyifan.oneframe.domain.FontScalePolicy
import kotlin.math.roundToInt

/** TV 10-foot 字号在应用倍率之上额外放大的倍率。 */
internal const val TELEVISION_FONT_SCALE_MULTIPLIER: Float = 1.2f

/** 系统字体缩放、应用倍率与 TV 倍率叠加后的总上限，避免撑破固定 dp 布局。 */
internal const val MAX_COMBINED_FONT_SCALE: Float = 2.0f

/** 计算最终字体倍率：仅 TV 叠加 1.2×，其余设备保持 FontScalePolicy 夹取后的原行为。 */
internal fun computeCombinedFontScale(
    systemFontScale: Float,
    themeFontScale: Float,
    television: Boolean,
): Float {
    val safeSystemFontScale = if (systemFontScale.isFinite()) systemFontScale else 1f
    val themeMultiplier = if (television) TELEVISION_FONT_SCALE_MULTIPLIER else 1f
    return (safeSystemFontScale * FontScalePolicy.clampedThemeScale(themeFontScale) * themeMultiplier)
        .coerceAtMost(MAX_COMBINED_FONT_SCALE)
}

/** 等宽数字特性：防止播放时间、时长与倍速数值在刷新时左右跳动。 */
const val TabularNumberFeature: String = "tnum"

fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = TabularNumberFeature)

private const val LINE_HEIGHT_RATIO = 1.35f

/**
 * 八个语义字体角色唯一入口；不内置颜色，由调用方按语义选择前景 token。
 * 字体构造逻辑收在本对象内，避免其初始化反向触发 TypeKt 静态块提前创建 AppTypography 并读到空的文字样式。
 */
object AppTextStyles {
    private val fontFamily: FontFamily = FontFamily.SansSerif

    private fun create(sizeSp: Int, weight: FontWeight): TextStyle = TextStyle(
        fontFamily = fontFamily,
        fontWeight = weight,
        fontSize = sizeSp.sp,
        lineHeight = (sizeSp * LINE_HEIGHT_RATIO).roundToInt().sp,
        letterSpacing = 0.sp,
    )

    val display: TextStyle = create(sizeSp = 28, weight = FontWeight.SemiBold)
    val title: TextStyle = create(sizeSp = 22, weight = FontWeight.SemiBold)
    val heading: TextStyle = create(sizeSp = 17, weight = FontWeight.SemiBold)
    val item: TextStyle = create(sizeSp = 15, weight = FontWeight.Medium)
    val body: TextStyle = create(sizeSp = 15, weight = FontWeight.Normal)
    val caption: TextStyle = create(sizeSp = 13, weight = FontWeight.Normal)
    val label: TextStyle = create(sizeSp = 13, weight = FontWeight.Medium)
    val micro: TextStyle = create(sizeSp = 11, weight = FontWeight.Medium)
}

/**
 * legacy 字体槽位（W1–W4 迁移后删除）：12 个在用 M3 槽位与 3 个历史未定义槽位
 * 全部重指向 AppTextStyles 语义角色，不再回落 Material3 默认字号。
 */
val AppTypography = Typography(
    displayLarge = AppTextStyles.display,
    displayMedium = AppTextStyles.display,
    displaySmall = AppTextStyles.display,
    headlineLarge = AppTextStyles.title,
    headlineMedium = AppTextStyles.display,
    headlineSmall = AppTextStyles.title,
    titleLarge = AppTextStyles.title,
    titleMedium = AppTextStyles.heading,
    titleSmall = AppTextStyles.item,
    bodyLarge = AppTextStyles.body,
    bodyMedium = AppTextStyles.body,
    bodySmall = AppTextStyles.caption,
    labelLarge = AppTextStyles.label,
    labelMedium = AppTextStyles.label,
    labelSmall = AppTextStyles.micro,
)

/** legacy 形状槽位（W1–W4 迁移后删除）：五槽重指向 AppRadii 8/12/18/24/24。 */
val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(AppComponentTokens.ShapeCornerRadiusExtraSmall),
    small = RoundedCornerShape(AppComponentTokens.ShapeCornerRadiusSmall),
    medium = RoundedCornerShape(AppComponentTokens.ShapeCornerRadiusMedium),
    large = RoundedCornerShape(AppComponentTokens.ShapeCornerRadiusLarge),
    extraLarge = RoundedCornerShape(AppComponentTokens.ShapeCornerRadiusExtraLarge),
)
