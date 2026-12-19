/*
[INPUT]: 依赖 JUnit 4；依赖 ui.theme（AppTextStyles、AppTypography、AppShapes、AppRadii）与 androidx.compose.ui.text.font（FontFamily、FontWeight）、ui.graphics.Color、ui.unit（sp、TextUnit）
[OUTPUT]: 导出 AppTypographyTest（字号只允许 11/13/15/17/22/28sp、字重只允许 400/500/600、行高 = 字号 ×1.35 取整、字距 0、八个语义角色字号/行高/字重与不内置颜色、legacy 12 角色与 3 个历史槽位重指向新角色、AppShapes 五槽重指向 AppRadii）
[POS]: ui/theme 的字体与形状阶梯门禁。锁定六个字号档、三档字重与八个语义字体角色，防止未定义角色回落 Material3 默认字号或引入第四种字重。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppTypographyTest {
    private data class RoleExpectation(
        val name: String,
        val style: TextStyle,
        val fontSize: TextUnit,
        val lineHeight: TextUnit,
        val weight: FontWeight,
    )

    private val semanticRoles = listOf(
        RoleExpectation("display", AppTextStyles.display, 28.sp, 38.sp, FontWeight.SemiBold),
        RoleExpectation("title", AppTextStyles.title, 22.sp, 30.sp, FontWeight.SemiBold),
        RoleExpectation("heading", AppTextStyles.heading, 17.sp, 23.sp, FontWeight.SemiBold),
        RoleExpectation("item", AppTextStyles.item, 15.sp, 20.sp, FontWeight.Medium),
        RoleExpectation("body", AppTextStyles.body, 15.sp, 20.sp, FontWeight.Normal),
        RoleExpectation("caption", AppTextStyles.caption, 13.sp, 18.sp, FontWeight.Normal),
        RoleExpectation("label", AppTextStyles.label, 13.sp, 18.sp, FontWeight.Medium),
        RoleExpectation("micro", AppTextStyles.micro, 11.sp, 15.sp, FontWeight.Medium),
    )

    @Test
    fun semantic_roles_follow_the_design_ladder() {
        semanticRoles.forEach { expected ->
            assertEquals("${expected.name} 字体族", FontFamily.SansSerif, expected.style.fontFamily)
            assertEquals("${expected.name} 字号", expected.fontSize, expected.style.fontSize)
            assertEquals("${expected.name} 行高", expected.lineHeight, expected.style.lineHeight)
            assertEquals("${expected.name} 字重", expected.weight, expected.style.fontWeight)
            assertEquals("${expected.name} 字距必须为 0sp", 0.sp, expected.style.letterSpacing)
            assertEquals("${expected.name} 不内置颜色", Color.Unspecified, expected.style.color)
        }
    }

    @Test
    fun typography_only_uses_six_sizes_and_three_weights() {
        val allowedSizes = setOf(11.sp, 13.sp, 15.sp, 17.sp, 22.sp, 28.sp)
        val allowedWeights = setOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold)
        val allStyles = semanticRoles.map { it.style } + allLegacyStyles()
        allStyles.forEach { style ->
            assertTrue("出现未定义字号 ${style.fontSize}", style.fontSize in allowedSizes)
            assertTrue("出现未定义字重 ${style.fontWeight}", style.fontWeight in allowedWeights)
            assertEquals("字距必须为 0sp", 0.sp, style.letterSpacing)
            assertEquals(
                "行高必须为字号 ×1.35 取整",
                kotlin.math.round(style.fontSize.value * 1.35f).toInt().sp,
                style.lineHeight,
            )
        }
    }

    @Test
    fun legacy_typography_slots_point_to_semantic_roles() {
        assertEquals(AppTextStyles.display, AppTypography.displayLarge)
        assertEquals(AppTextStyles.display, AppTypography.displayMedium)
        assertEquals(AppTextStyles.display, AppTypography.displaySmall)
        assertEquals(AppTextStyles.title, AppTypography.headlineLarge)
        assertEquals(AppTextStyles.display, AppTypography.headlineMedium)
        assertEquals(AppTextStyles.title, AppTypography.headlineSmall)
        assertEquals(AppTextStyles.title, AppTypography.titleLarge)
        assertEquals(AppTextStyles.heading, AppTypography.titleMedium)
        assertEquals(AppTextStyles.item, AppTypography.titleSmall)
        assertEquals(AppTextStyles.body, AppTypography.bodyLarge)
        assertEquals("bodyMedium 业务页面主要作正文，映射 body", AppTextStyles.body, AppTypography.bodyMedium)
        assertEquals(AppTextStyles.caption, AppTypography.bodySmall)
        assertEquals(AppTextStyles.label, AppTypography.labelLarge)
        assertEquals(AppTextStyles.label, AppTypography.labelMedium)
        assertEquals(AppTextStyles.micro, AppTypography.labelSmall)
    }

    @Test
    fun shapes_follow_radii_ladder() {
        assertEquals(AppComponentTokens.ShapeCornerRadiusExtraSmall, AppRadii.small)
        assertEquals(AppComponentTokens.ShapeCornerRadiusSmall, AppRadii.control)
        assertEquals(AppComponentTokens.ShapeCornerRadiusMedium, AppRadii.card)
        assertEquals(AppComponentTokens.ShapeCornerRadiusLarge, AppRadii.sheet)
    }

    private fun allLegacyStyles(): List<TextStyle> = listOf(
        AppTypography.displayLarge,
        AppTypography.displayMedium,
        AppTypography.displaySmall,
        AppTypography.headlineLarge,
        AppTypography.headlineMedium,
        AppTypography.headlineSmall,
        AppTypography.titleLarge,
        AppTypography.titleMedium,
        AppTypography.titleSmall,
        AppTypography.bodyLarge,
        AppTypography.bodyMedium,
        AppTypography.bodySmall,
        AppTypography.labelLarge,
        AppTypography.labelMedium,
        AppTypography.labelSmall,
    )
}
