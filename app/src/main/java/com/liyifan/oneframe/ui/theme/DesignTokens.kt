/*
[INPUT]: 依赖 androidx.compose.runtime（Composable、ReadOnlyComposable、staticCompositionLocalOf）、androidx.compose.ui.graphics.Color、domain.AppThemeMode、domain.AppAccentId 与同包 AppDesignPalette
[OUTPUT]: 导出纯函数 appDesignPalette(mode, accent, systemDark)、desaturatedAccent(color)（与同亮度中性灰按 0.4 比例混合）与 AppDesignPalette.withHighContrast(enabled)、AppDesignPalette.desaturatedPreview()（外观页未选中强调色卡去饱和色板）、派生扩展 AppDesignPalette.controlTrack（borderHairline 与 textTertiary 按 4:6 混色）与 AppAccentId.deepColor（该强调色的浅色模式取值）、internal mixColors、LocalAppDesignPalette 与 appDesignPalette 的 CompositionLocal 访问器
[POS]: ui/theme 的设计契约层与颜色语义唯一真相源（色板值类型 AppDesignPalette 定义在同包 AppDesignPalette.kt）。四档模式 × 三强调色经纯函数工厂确定生成，不依赖 Composable；色板工厂同时服务 Compose 主题与 widget 非 Compose 取色。DARK 表面抬到石墨灰，BLACK 保持纯黑底，两者 bg / surface / surfaceSunken 保持层级；三强调色在同一模式内明度对齐（LIGHT 相对亮度约 0.13–0.16，DARK 约 0.32–0.33）。accentSoft 由 accent 以浅色 14% / 深色与纯黑 20% 叠 surface 合成，dangerSoft 由 danger 以 12% 叠 surface 合成，不手写结果色值；SYSTEM 仅解析为 LIGHT 或 DARK，永不进入 BLACK。AppThemeMode 与 AppAccentId 由 domain 定义；旧九套主题迁移由 domain.AppAppearancePolicy 负责。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppThemeMode

private object ColorPrimitives {
    const val WARM_INK: Long = 0xFF1C1B19
    const val PURE_WHITE: Long = 0xFFFFFFFF
    const val PURE_BLACK: Long = 0xFF000000

    const val LIGHT_BG: Long = 0xFFFBFBFA
    const val LIGHT_SURFACE: Long = 0xFFFFFFFF
    const val LIGHT_SURFACE_SUNKEN: Long = 0xFFF1EFEC
    const val LIGHT_BORDER_HAIRLINE: Long = 0xFFE2DFDA
    const val LIGHT_TEXT_PRIMARY: Long = 0xFF1C1B19
    const val LIGHT_TEXT_SECONDARY: Long = 0xFF57534E
    const val LIGHT_TEXT_TERTIARY: Long = 0xFF6B665F

    // DARK 表面抬到石墨灰，与纯黑模式拉开；三层文字色分别满足 7:1 / 4.5:1 / 4.5:1。
    const val DARK_BG: Long = 0xFF1B1A18
    const val DARK_SURFACE: Long = 0xFF252321
    const val DARK_SURFACE_SUNKEN: Long = 0xFF302E2B
    const val DARK_BORDER_HAIRLINE: Long = 0xFF423F3B
    const val DARK_TEXT_PRIMARY: Long = 0xFFF2F0EC
    const val DARK_TEXT_SECONDARY: Long = 0xFFB0ACA4
    const val DARK_TEXT_TERTIARY: Long = 0xFF9A958D

    // BLACK 保持纯黑页面底，表面按纯黑层级微抬，文字与状态色同 DARK。
    const val BLACK_BG: Long = 0xFF000000
    const val BLACK_SURFACE: Long = 0xFF0A0A0A
    const val BLACK_SURFACE_SUNKEN: Long = 0xFF141414
    const val BLACK_BORDER_HAIRLINE: Long = 0xFF242424
    const val BLACK_TEXT_PRIMARY: Long = 0xFFF2F0EC
    const val BLACK_TEXT_SECONDARY: Long = 0xFFB0ACA4
    const val BLACK_TEXT_TERTIARY: Long = 0xFF9A958D

    const val DANGER_LIGHT: Long = 0xFFB42318
    const val DANGER_DARK: Long = 0xFFF97066
    const val WARNING_LIGHT: Long = 0xFFA15C07
    const val WARNING_DARK: Long = 0xFFE5A93B

    // 三个强调色在同一模式内明度对齐：LIGHT 相对亮度约 0.13–0.16，DARK/BLACK 约 0.32–0.33。
    // 琥珀浅色取 #B05008：与 danger #B42318 的 ΔE76 由 13.9 提升到 23.2，对 surfaceSunken 4.58:1、
    // 对 surface 5.25:1，且相对亮度 0.150 与墨绿 0.149 对齐（#B45309 对 surfaceSunken 仅 4.38:1）。
    const val AMBER_LIGHT_ACCENT: Long = 0xFFB05008
    const val AMBER_LIGHT_ON_ACCENT_SOFT: Long = 0xFF7C2D12
    const val AMBER_DARK_ACCENT: Long = 0xFFF07A2E
    const val AMBER_DARK_ON_ACCENT_SOFT: Long = 0xFFFDBA74

    // 墨绿浅色 accent 取 #4A780E：对 surfaceSunken 达 4.59:1，满足非文本文字色 4.5:1 门禁。
    const val MOSS_LIGHT_ACCENT: Long = 0xFF4A780E
    const val MOSS_LIGHT_ON_ACCENT_SOFT: Long = 0xFF3F6212
    const val MOSS_DARK_ACCENT: Long = 0xFF7DAA3A
    const val MOSS_DARK_ON_ACCENT_SOFT: Long = 0xFFB9DB86

    const val BERRY_LIGHT_ACCENT: Long = 0xFFC41E62
    const val BERRY_LIGHT_ON_ACCENT_SOFT: Long = 0xFF9D174D
    const val BERRY_DARK_ACCENT: Long = 0xFFEE6FA0
    const val BERRY_DARK_ON_ACCENT_SOFT: Long = 0xFFF9B4CC
}

private const val SOFT_LIGHT_ALPHA = 0.14f
private const val SOFT_DARK_ALPHA = 0.20f

// dangerSoft 深色 16% 在抬亮后的 surface #252321 上对 danger 仅 4.39:1，三模式统一 12%。
private const val DANGER_SOFT_ALPHA = 0.12f
private const val SCRIM_LIGHT_ALPHA = 0.40f
private const val SCRIM_DARK_ALPHA = 0.60f
private const val SCRIM_BLACK_ALPHA = 0.70f

private fun Color.withAlpha(alpha: Float): Color = Color(
    red = red,
    green = green,
    blue = blue,
    alpha = alpha,
)

private data class ModeTokens(
    val bg: Color,
    val surface: Color,
    val surfaceSunken: Color,
    val borderHairline: Color,
    val borderControl: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val danger: Color,
    val onDanger: Color,
    val warning: Color,
)

private data class AccentTokens(
    val accent: Color,
    val onAccent: Color,
    val onAccentSoft: Color,
)

private fun modeTokens(mode: AppThemeMode): ModeTokens = when (mode) {
    AppThemeMode.LIGHT, AppThemeMode.SYSTEM -> ModeTokens(
        bg = Color(ColorPrimitives.LIGHT_BG),
        surface = Color(ColorPrimitives.LIGHT_SURFACE),
        surfaceSunken = Color(ColorPrimitives.LIGHT_SURFACE_SUNKEN),
        borderHairline = Color(ColorPrimitives.LIGHT_BORDER_HAIRLINE),
        // 主控拍板：控件边界用发丝描边，不追求非文本 3:1；token 保留独立名字以便日后单独调整。
        borderControl = Color(ColorPrimitives.LIGHT_BORDER_HAIRLINE),
        textPrimary = Color(ColorPrimitives.LIGHT_TEXT_PRIMARY),
        textSecondary = Color(ColorPrimitives.LIGHT_TEXT_SECONDARY),
        textTertiary = Color(ColorPrimitives.LIGHT_TEXT_TERTIARY),
        danger = Color(ColorPrimitives.DANGER_LIGHT),
        onDanger = Color(ColorPrimitives.PURE_WHITE),
        warning = Color(ColorPrimitives.WARNING_LIGHT),
    )
    AppThemeMode.DARK -> ModeTokens(
        bg = Color(ColorPrimitives.DARK_BG),
        surface = Color(ColorPrimitives.DARK_SURFACE),
        surfaceSunken = Color(ColorPrimitives.DARK_SURFACE_SUNKEN),
        borderHairline = Color(ColorPrimitives.DARK_BORDER_HAIRLINE),
        // 主控拍板：控件边界用发丝描边，不追求非文本 3:1；token 保留独立名字以便日后单独调整。
        borderControl = Color(ColorPrimitives.DARK_BORDER_HAIRLINE),
        textPrimary = Color(ColorPrimitives.DARK_TEXT_PRIMARY),
        textSecondary = Color(ColorPrimitives.DARK_TEXT_SECONDARY),
        textTertiary = Color(ColorPrimitives.DARK_TEXT_TERTIARY),
        danger = Color(ColorPrimitives.DANGER_DARK),
        onDanger = Color(ColorPrimitives.WARM_INK),
        warning = Color(ColorPrimitives.WARNING_DARK),
    )
    AppThemeMode.BLACK -> ModeTokens(
        bg = Color(ColorPrimitives.BLACK_BG),
        surface = Color(ColorPrimitives.BLACK_SURFACE),
        surfaceSunken = Color(ColorPrimitives.BLACK_SURFACE_SUNKEN),
        borderHairline = Color(ColorPrimitives.BLACK_BORDER_HAIRLINE),
        // 主控拍板：控件边界用发丝描边，不追求非文本 3:1；token 保留独立名字以便日后单独调整。
        borderControl = Color(ColorPrimitives.BLACK_BORDER_HAIRLINE),
        textPrimary = Color(ColorPrimitives.BLACK_TEXT_PRIMARY),
        textSecondary = Color(ColorPrimitives.BLACK_TEXT_SECONDARY),
        textTertiary = Color(ColorPrimitives.BLACK_TEXT_TERTIARY),
        danger = Color(ColorPrimitives.DANGER_DARK),
        onDanger = Color(ColorPrimitives.WARM_INK),
        warning = Color(ColorPrimitives.WARNING_DARK),
    )
}

private fun accentTokens(isLight: Boolean, accent: AppAccentId): AccentTokens {
    val (accentColor, onAccentSoft) = when (accent) {
        AppAccentId.AMBER -> if (isLight) {
            ColorPrimitives.AMBER_LIGHT_ACCENT to ColorPrimitives.AMBER_LIGHT_ON_ACCENT_SOFT
        } else {
            ColorPrimitives.AMBER_DARK_ACCENT to ColorPrimitives.AMBER_DARK_ON_ACCENT_SOFT
        }
        AppAccentId.MOSS -> if (isLight) {
            ColorPrimitives.MOSS_LIGHT_ACCENT to ColorPrimitives.MOSS_LIGHT_ON_ACCENT_SOFT
        } else {
            ColorPrimitives.MOSS_DARK_ACCENT to ColorPrimitives.MOSS_DARK_ON_ACCENT_SOFT
        }
        AppAccentId.BERRY -> if (isLight) {
            ColorPrimitives.BERRY_LIGHT_ACCENT to ColorPrimitives.BERRY_LIGHT_ON_ACCENT_SOFT
        } else {
            ColorPrimitives.BERRY_DARK_ACCENT to ColorPrimitives.BERRY_DARK_ON_ACCENT_SOFT
        }
    }
    return AccentTokens(
        accent = Color(accentColor),
        onAccent = Color(if (isLight) ColorPrimitives.PURE_WHITE else ColorPrimitives.WARM_INK),
        onAccentSoft = Color(onAccentSoft),
    )
}

private fun scrimFor(mode: AppThemeMode): Color = when (mode) {
    AppThemeMode.LIGHT, AppThemeMode.SYSTEM ->
        Color(ColorPrimitives.WARM_INK).withAlpha(SCRIM_LIGHT_ALPHA)
    AppThemeMode.DARK ->
        Color(ColorPrimitives.PURE_BLACK).withAlpha(SCRIM_DARK_ALPHA)
    AppThemeMode.BLACK ->
        Color(ColorPrimitives.PURE_BLACK).withAlpha(SCRIM_BLACK_ALPHA)
}

/**
 * 色板工厂唯一入口：纯函数、无 Composable 依赖。
 * 传入 SYSTEM 时先按 systemDark 解析为 LIGHT 或 DARK；accentSoft/dangerSoft 由前景叠 surface 合成。
 */
fun appDesignPalette(
    mode: AppThemeMode,
    accent: AppAccentId,
    systemDark: Boolean = false,
): AppDesignPalette {
    val resolvedMode = mode.resolve(systemDark)
    val isLight = resolvedMode == AppThemeMode.LIGHT
    val base = modeTokens(resolvedMode)
    val accentTokens = accentTokens(isLight, accent)
    val softAlpha = if (isLight) SOFT_LIGHT_ALPHA else SOFT_DARK_ALPHA
    return AppDesignPalette(
        bg = base.bg,
        surface = base.surface,
        surfaceSunken = base.surfaceSunken,
        borderHairline = base.borderHairline,
        borderControl = base.borderControl,
        textPrimary = base.textPrimary,
        textSecondary = base.textSecondary,
        textTertiary = base.textTertiary,
        scrim = scrimFor(resolvedMode),
        danger = base.danger,
        onDanger = base.onDanger,
        dangerSoft = base.danger.withAlpha(DANGER_SOFT_ALPHA).compositeOver(base.surface),
        warning = base.warning,
        focusRing = accentTokens.accent,
        accent = accentTokens.accent,
        onAccent = accentTokens.onAccent,
        accentSoft = accentTokens.accent.withAlpha(softAlpha).compositeOver(base.surface),
        onAccentSoft = accentTokens.onAccentSoft,
        accentId = accent,
        resolvedMode = resolvedMode,
    )
}

/** 以 overlayRatio 将 overlay 混入 base，alpha 固定为 1；用于派生色与同色系封面档位。 */
internal fun mixColors(base: Color, overlay: Color, overlayRatio: Float): Color {
    val ratio = overlayRatio.coerceIn(0f, 1f)
    return Color(
        red = base.red + (overlay.red - base.red) * ratio,
        green = base.green + (overlay.green - base.green) * ratio,
        blue = base.blue + (overlay.blue - base.blue) * ratio,
        alpha = 1f,
    )
}

/** 降低强调色饱和度：与同亮度中性灰按比例混合，保持明度与色相辨识度。 */
fun desaturatedAccent(color: Color): Color {
    val luminance = LUMINANCE_RED * color.red + LUMINANCE_GREEN * color.green + LUMINANCE_BLUE * color.blue
    val neutral = Color(red = luminance, green = luminance, blue = luminance, alpha = color.alpha)
    return mixColors(base = neutral, overlay = color, overlayRatio = DESATURATED_ACCENT_CHROMA_RATIO)
}

private const val DESATURATED_ACCENT_CHROMA_RATIO: Float = 0.4f
private const val LUMINANCE_RED: Float = 0.2126f
private const val LUMINANCE_GREEN: Float = 0.7152f
private const val LUMINANCE_BLUE: Float = 0.0722f

/** 外观页未选中强调色色卡样张色板：强调色去饱和，其余语义 token 不变。 */
fun AppDesignPalette.desaturatedPreview(): AppDesignPalette = copy(accent = desaturatedAccent(accent))

/** 控件轨道色：发丝描边色与三级文字色按 4:6 混色，用于关闭态开关与未激活进度轨道。 */
val AppDesignPalette.controlTrack: Color
    get() = mixColors(base = borderHairline, overlay = textTertiary, overlayRatio = CONTROL_TRACK_TEXT_RATIO)

private const val CONTROL_TRACK_TEXT_RATIO: Float = 0.4f

/** 强调色的深色形态：取该强调色的浅色模式取值，确保白色图标在任何模式下对比度达标。 */
val AppAccentId.deepColor: Color
    get() = when (this) {
        AppAccentId.AMBER -> Color(ColorPrimitives.AMBER_LIGHT_ACCENT)
        AppAccentId.MOSS -> Color(ColorPrimitives.MOSS_LIGHT_ACCENT)
        AppAccentId.BERRY -> Color(ColorPrimitives.BERRY_LIGHT_ACCENT)
    }

/** 系统高对比度文字：次级与三级文字并入主文字，发丝描边与控件描边并入主文字。 */
fun AppDesignPalette.withHighContrast(enabled: Boolean): AppDesignPalette = if (!enabled) {
    this
} else {
    copy(
        textSecondary = textPrimary,
        textTertiary = textPrimary,
        borderHairline = textPrimary,
        borderControl = textPrimary,
    )
}

val LocalAppDesignPalette = staticCompositionLocalOf {
    appDesignPalette(AppThemeMode.LIGHT, AppAccentId.AMBER)
}

val appDesignPalette: AppDesignPalette
    @Composable
    @ReadOnlyComposable
    get() = LocalAppDesignPalette.current
