/*
[INPUT]: 依赖 androidx.tv.material3 的 MaterialTheme（别名 TvMaterialTheme）、Shapes（别名 TvShapes）、Typography（别名 TvTypography）、lightColorScheme、darkColorScheme；依赖 androidx.compose.foundation.shape.RoundedCornerShape 别名 RoundedCornerShape、runtime Composable/remember、ui.graphics.luminance 与 ui.theme（AppRadii、AppTextStyles、appDesignPalette）
[OUTPUT]: 导出内部组合函数 TvMaterialThemeScope(content)，在局部向 tv-material 组件提供由 appDesignPalette 新语义色板派生的 ColorScheme、由 AppRadii 构造的 Shapes 与由 AppTextStyles 构造的 Typography
[POS]: ui/components/tv 的局部 tv-material 主题适配层。不替换 OneFrameTheme 全局主题，仅在 TV 专用组件内部经 TvMaterialTheme 提供 tv-material 所需的主题值；ColorScheme 映射 appDesignPalette 的 accent/onAccent/accentSoft/onAccentSoft/surface/surfaceSunken/textPrimary/textSecondary/danger/onDanger/dangerSoft/bg/scrim 等语义 token（border 取 focusRing、borderVariant 取 borderHairline），不引入 tv-material 默认紫蓝色；Shapes 由 AppRadii 四档构造，Typography 由 AppTextStyles 八角色逐槽映射，保持圆角与字体层级一致。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components.tv

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.luminance
import androidx.tv.material3.darkColorScheme
import androidx.tv.material3.lightColorScheme
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.appDesignPalette
import androidx.tv.material3.MaterialTheme as TvMaterialTheme
import androidx.tv.material3.Shapes as TvShapes
import androidx.tv.material3.Typography as TvTypography

@Composable
internal fun TvMaterialThemeScope(content: @Composable () -> Unit) {
    val palette = appDesignPalette
    val colorScheme = remember(palette) {
        val base = if (palette.bg.luminance() > LIGHT_BG_LUMINANCE_THRESHOLD) {
            lightColorScheme()
        } else {
            darkColorScheme()
        }
        base.copy(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.accentSoft,
            onPrimaryContainer = palette.onAccentSoft,
            inversePrimary = palette.accent,
            secondary = palette.textSecondary,
            onSecondary = palette.surface,
            secondaryContainer = palette.surfaceSunken,
            onSecondaryContainer = palette.textPrimary,
            tertiary = palette.warning,
            onTertiary = palette.surface,
            tertiaryContainer = palette.surfaceSunken,
            onTertiaryContainer = palette.textPrimary,
            background = palette.bg,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceSunken,
            onSurfaceVariant = palette.textSecondary,
            surfaceTint = palette.surface,
            inverseSurface = palette.textPrimary,
            inverseOnSurface = palette.surface,
            error = palette.danger,
            onError = palette.onDanger,
            errorContainer = palette.dangerSoft,
            onErrorContainer = palette.textPrimary,
            border = palette.focusRing,
            borderVariant = palette.borderHairline,
            scrim = palette.scrim,
        )
    }
    val shapes = remember {
        TvShapes(
            extraSmall = RoundedCornerShape(AppRadii.small),
            small = RoundedCornerShape(AppRadii.control),
            medium = RoundedCornerShape(AppRadii.card),
            large = RoundedCornerShape(AppRadii.sheet),
            extraLarge = RoundedCornerShape(AppRadii.sheet),
        )
    }
    val typography = remember {
        TvTypography(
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
    }
    TvMaterialTheme(
        colorScheme = colorScheme,
        shapes = shapes,
        typography = typography,
        content = content,
    )
}

private const val LIGHT_BG_LUMINANCE_THRESHOLD = 0.5f
