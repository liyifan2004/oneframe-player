/*
[INPUT]: 依赖 androidx.compose.runtime（Composable、ReadOnlyComposable、staticCompositionLocalOf）、androidx.compose.ui.graphics.Color 与 domain.AppThemeId
[OUTPUT]: 导出 AppThemeMode（SYSTEM/LIGHT/DARK/BLACK 与 resolve(systemDark)）、AppAccentId（AMBER/MOSS/BERRY）、AppDesignSelection（mode + accent）、AppDesignPalette（18 个语义颜色 token）、纯函数 appDesignPalette(mode, accent, systemDark) 与 AppDesignPalette.withHighContrast(enabled)、AppThemeId.toDesignSelection(followSystemTheme, systemDark)、LocalAppDesignPalette 与 appDesignPalette 的 CompositionLocal 访问器
[POS]: ui/theme 的新设计契约层与颜色语义唯一真相源。四档模式 × 三强调色经纯函数工厂确定生成，不依赖 Composable；色板工厂同时服务 Compose 主题与 widget 非 Compose 取色。accentSoft/dangerSoft 由对应前景色叠 surface 合成（浅色 12%、深色与纯黑 16%），不手写结果色值；SYSTEM 仅解析为 LIGHT 或 DARK，永不进入 BLACK。旧九套主题经 toDesignSelection 映射到新模式与强调色，AMOLED_BLACK 始终映射 BLACK + AMBER。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.liyifan.oneframe.domain.AppThemeId

/** 主题模式：跟随系统、浅色、深色、纯黑。SYSTEM 只解析为 LIGHT 或 DARK，永不进入 BLACK。 */
enum class AppThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    BLACK,
    ;

    /** 将模式按系统明暗解析为具体模式：SYSTEM → LIGHT 或 DARK，其余原样返回。 */
    fun resolve(systemDark: Boolean): AppThemeMode = when (this) {
        SYSTEM -> if (systemDark) DARK else LIGHT
        LIGHT, DARK, BLACK -> this
    }
}

/** 强调色：琥珀（默认）、墨绿、莓红。 */
enum class AppAccentId {
    AMBER,
    MOSS,
    BERRY,
}

/** 主题选择：模式与强调色的组合。 */
data class AppDesignSelection(
    val mode: AppThemeMode,
    val accent: AppAccentId,
)

/** 语义颜色 token（18 个固定名字），全部由 4 档模式 × 3 强调色工厂生成。 */
data class AppDesignPalette(
    val bg: Color,
    val surface: Color,
    val surfaceSunken: Color,
    val borderHairline: Color,
    val borderControl: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val scrim: Color,
    val danger: Color,
    val onDanger: Color,
    val dangerSoft: Color,
    val warning: Color,
    val focusRing: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val onAccentSoft: Color,
)

private object ColorPrimitives {
    const val WARM_INK: Long = 0xFF1C1B19
    const val PURE_WHITE: Long = 0xFFFFFFFF
    const val PURE_BLACK: Long = 0xFF000000

    const val LIGHT_BG: Long = 0xFFFBFBFA
    const val LIGHT_SURFACE: Long = 0xFFFFFFFF
    const val LIGHT_SURFACE_SUNKEN: Long = 0xFFF4F3F1
    const val LIGHT_BORDER_HAIRLINE: Long = 0xFFE7E5E2
    const val LIGHT_TEXT_PRIMARY: Long = 0xFF1C1B19
    const val LIGHT_TEXT_SECONDARY: Long = 0xFF57534E
    const val LIGHT_TEXT_TERTIARY: Long = 0xFF706C66

    const val DARK_BG: Long = 0xFF0E0E0D
    const val DARK_SURFACE: Long = 0xFF171716
    const val DARK_SURFACE_SUNKEN: Long = 0xFF1F1E1D
    const val DARK_BORDER_HAIRLINE: Long = 0xFF2A2927
    const val DARK_TEXT_PRIMARY: Long = 0xFFF2F0EC
    const val DARK_TEXT_SECONDARY: Long = 0xFFA8A49D
    const val DARK_TEXT_TERTIARY: Long = 0xFF8C8881

    const val BLACK_BG: Long = 0xFF000000
    const val BLACK_SURFACE: Long = 0xFF0A0A0A
    const val BLACK_SURFACE_SUNKEN: Long = 0xFF141414
    const val BLACK_BORDER_HAIRLINE: Long = 0xFF1E1E1E
    const val BLACK_TEXT_PRIMARY: Long = 0xFFF2F0EC
    const val BLACK_TEXT_SECONDARY: Long = 0xFFA8A49D
    const val BLACK_TEXT_TERTIARY: Long = 0xFF8C8881

    const val DANGER_LIGHT: Long = 0xFFB42318
    const val DANGER_DARK: Long = 0xFFF97066
    const val WARNING_LIGHT: Long = 0xFFA15C07
    const val WARNING_DARK: Long = 0xFFE5A93B

    const val AMBER_LIGHT_ACCENT: Long = 0xFFC2410C
    const val AMBER_LIGHT_ON_ACCENT_SOFT: Long = 0xFF9A3412
    const val AMBER_DARK_ACCENT: Long = 0xFFEA580C
    const val AMBER_DARK_ON_ACCENT_SOFT: Long = 0xFFFDBA74

    const val MOSS_LIGHT_ACCENT: Long = 0xFF3F6212
    const val MOSS_DARK_ACCENT: Long = 0xFF8FB05A

    const val BERRY_LIGHT_ACCENT: Long = 0xFFBE185D
    const val BERRY_DARK_ACCENT: Long = 0xFFE879A6
}

private const val SOFT_LIGHT_ALPHA = 0.12f
private const val SOFT_DARK_ALPHA = 0.16f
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

private fun accentTokens(isLight: Boolean, accent: AppAccentId): AccentTokens = when (accent) {
    AppAccentId.AMBER -> if (isLight) {
        AccentTokens(
            accent = Color(ColorPrimitives.AMBER_LIGHT_ACCENT),
            onAccent = Color(ColorPrimitives.PURE_WHITE),
            onAccentSoft = Color(ColorPrimitives.AMBER_LIGHT_ON_ACCENT_SOFT),
        )
    } else {
        AccentTokens(
            accent = Color(ColorPrimitives.AMBER_DARK_ACCENT),
            onAccent = Color(ColorPrimitives.WARM_INK),
            onAccentSoft = Color(ColorPrimitives.AMBER_DARK_ON_ACCENT_SOFT),
        )
    }
    AppAccentId.MOSS -> {
        val color = Color(if (isLight) ColorPrimitives.MOSS_LIGHT_ACCENT else ColorPrimitives.MOSS_DARK_ACCENT)
        AccentTokens(
            accent = color,
            onAccent = Color(if (isLight) ColorPrimitives.PURE_WHITE else ColorPrimitives.WARM_INK),
            onAccentSoft = color,
        )
    }
    AppAccentId.BERRY -> {
        val color = Color(if (isLight) ColorPrimitives.BERRY_LIGHT_ACCENT else ColorPrimitives.BERRY_DARK_ACCENT)
        AccentTokens(
            accent = color,
            onAccent = Color(if (isLight) ColorPrimitives.PURE_WHITE else ColorPrimitives.WARM_INK),
            onAccentSoft = color,
        )
    }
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
        dangerSoft = base.danger.withAlpha(softAlpha).compositeOver(base.surface),
        warning = base.warning,
        focusRing = accentTokens.accent,
        accent = accentTokens.accent,
        onAccent = accentTokens.onAccent,
        accentSoft = accentTokens.accent.withAlpha(softAlpha).compositeOver(base.surface),
        onAccentSoft = accentTokens.onAccentSoft,
    )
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

/**
 * 旧九套 AppThemeId 到新设计选择的确定性映射。
 * followSystemTheme = true 时先用旧浅深配对解析生效主题再查表；AMOLED_BLACK 始终保持 BLACK + AMBER。
 */
fun AppThemeId.toDesignSelection(
    followSystemTheme: Boolean = false,
    systemDark: Boolean = false,
): AppDesignSelection {
    if (this == AppThemeId.AMOLED_BLACK) {
        return AppDesignSelection(AppThemeMode.BLACK, AppAccentId.AMBER)
    }
    val effective = if (followSystemTheme) resolveThemeId(systemDark) else this
    return when (effective) {
        AppThemeId.ZINC_LIGHT -> AppDesignSelection(AppThemeMode.LIGHT, AppAccentId.AMBER)
        AppThemeId.ZINC_DARK -> AppDesignSelection(AppThemeMode.DARK, AppAccentId.AMBER)
        AppThemeId.PAPER_CINNABAR -> AppDesignSelection(AppThemeMode.LIGHT, AppAccentId.BERRY)
        AppThemeId.INK_GILT -> AppDesignSelection(AppThemeMode.DARK, AppAccentId.AMBER)
        AppThemeId.PINE_PERSIMMON -> AppDesignSelection(AppThemeMode.DARK, AppAccentId.AMBER)
        AppThemeId.MOON_BAMBOO -> AppDesignSelection(AppThemeMode.LIGHT, AppAccentId.MOSS)
        AppThemeId.ROSE_PLUM -> AppDesignSelection(AppThemeMode.LIGHT, AppAccentId.BERRY)
        AppThemeId.NIGHT_BERRY -> AppDesignSelection(AppThemeMode.DARK, AppAccentId.BERRY)
        AppThemeId.AMOLED_BLACK -> AppDesignSelection(AppThemeMode.BLACK, AppAccentId.AMBER)
    }
}

val LocalAppDesignPalette = staticCompositionLocalOf {
    appDesignPalette(AppThemeMode.LIGHT, AppAccentId.AMBER)
}

val appDesignPalette: AppDesignPalette
    @Composable
    @ReadOnlyComposable
    get() = LocalAppDesignPalette.current
