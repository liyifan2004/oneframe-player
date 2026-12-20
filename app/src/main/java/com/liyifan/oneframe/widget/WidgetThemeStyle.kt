/*
[INPUT]: 依赖 android.content.Context、android.content.res.Configuration（读取系统深浅）、OneFrameApplication 与 AppSettingsRepository（读取 appearance 偏好）、domain.AppAppearance/AppThemeMode/AppAccentId、ui.theme（AppDesignPalette、appDesignPalette、widgetProgressTrack）与 androidx.compose.ui.graphics（Color、toArgb、亮度计算）
[OUTPUT]: 导出 internal WidgetThemeStyle（解析后的 appearance、挂件背景 drawable 与标题/副标题/更新时间/图标/进度轨/进度色 ARGB）、resolveWidgetThemeStyle(context) 与纯映射 widgetThemeStyle(appearance, systemDark)；背景按解析后模式映射 widget_background_light/dark/black 三档（BLACK 取 bg 纯黑底），进度轨取主题层 widgetProgressTrack，进度色由 highContrastProgressColor 保持 accent 色相派生至对底轨与挂件背景 ≥3:1
[POS]: widget 子包的主题解析边界。ContinueWatchingWidgetProvider 每次构建 RemoteViews 时从设置 appearance 解析挂件模式（SYSTEM 按系统明暗解析，设置读取异常回退 SYSTEM + AMBER）与强调色，经纯函数 appDesignPalette 取色映射到挂件配色：LIGHT/DARK 背景取 surface，BLACK 背景取 bg（#000000）与深色表面拉开差别；图标色取 accent 并在对挂件背景不足 3:1 时回退 textPrimary；进度轨取主题层 widgetProgressTrack（textTertiary 以 75% 叠 surface，对挂件背景 ≥3:1），进度填充保持 accent 色相并压暗/提亮至对底轨与挂件背景均 ≥3:1；WidgetThemeStyle.appearance 为解析后的模式与强调色（SYSTEM 已解析）供刷新签名使用。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.widget

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.liyifan.oneframe.OneFrameApplication
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.ui.theme.AppDesignPalette
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.widgetProgressTrack
import com.liyifan.oneframe.util.AppLog
import kotlin.math.pow

internal data class WidgetThemeStyle(
    val appearance: AppAppearance,
    val backgroundDrawableRes: Int,
    val titleColor: Int,
    val subtitleColor: Int,
    val updatedColor: Int,
    val iconColor: Int,
    val progressTrackColor: Int,
    val progressColor: Int,
)

internal fun resolveWidgetThemeStyle(context: Context): WidgetThemeStyle {
    val appContext = context.applicationContext
    val systemDark = (appContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
    val settings = runCatching {
        (appContext as? OneFrameApplication)
            ?.container
            ?.settingsRepository
            ?.settings
            ?.value
    }.onFailure { AppLog.w(TAG, "读取挂件主题设置失败", it) }.getOrNull()
    val appearance = settings?.appearance ?: DEFAULT_APPEARANCE
    return widgetThemeStyle(appearance, systemDark)
}

/** 纯映射：SYSTEM 先按系统明暗解析，再经色板工厂取挂件配色；appearance 字段为解析后的模式与强调色。 */
internal fun widgetThemeStyle(
    appearance: AppAppearance,
    systemDark: Boolean = false,
): WidgetThemeStyle {
    val resolvedMode = appearance.mode.resolve(systemDark)
    val palette = appDesignPalette(resolvedMode, appearance.accent, systemDark)
    val background = widgetBackgroundColor(resolvedMode, palette)
    val progressTrack = palette.widgetProgressTrack
    return WidgetThemeStyle(
        appearance = appearance.copy(mode = resolvedMode),
        backgroundDrawableRes = backgroundDrawableRes(resolvedMode),
        titleColor = palette.textPrimary.toArgb(),
        subtitleColor = palette.textSecondary.toArgb(),
        updatedColor = palette.textTertiary.toArgb(),
        iconColor = highContrastIconColor(palette, background).toArgb(),
        progressTrackColor = progressTrack.toArgb(),
        progressColor = highContrastProgressColor(
            palette = palette,
            isLight = resolvedMode == AppThemeMode.LIGHT,
            background = background,
            track = progressTrack,
        ).toArgb(),
    )
}

/**
 * 挂件进度填充色：保留 accent 色相，朝黑（浅色模式）或白（深色与纯黑模式）混色至对底轨 ≥3:1，
 * 同时保证对挂件背景 ≥3:1；accent 已达标时保持不变。
 */
private fun highContrastProgressColor(
    palette: AppDesignPalette,
    isLight: Boolean,
    background: Color,
    track: Color,
): Color {
    val accent = palette.accent
    if (contrastRatio(accent, track) >= MIN_PROGRESS_CONTRAST &&
        contrastRatio(accent, background) >= MIN_PROGRESS_CONTRAST
    ) {
        return accent
    }
    val target = if (isLight) Color.Black else Color.White
    if (contrastRatio(target, track) < MIN_PROGRESS_CONTRAST ||
        contrastRatio(target, background) < MIN_PROGRESS_CONTRAST
    ) {
        return palette.textPrimary
    }
    var low = 0f
    var high = 1f
    repeat(20) {
        val middle = (low + high) / 2f
        val mixed = mixColors(accent, target, middle)
        if (contrastRatio(mixed, track) >= MIN_PROGRESS_CONTRAST &&
            contrastRatio(mixed, background) >= MIN_PROGRESS_CONTRAST
        ) {
            high = middle
        } else {
            low = middle
        }
    }
    return mixColors(accent, target, high)
}

private fun mixColors(base: Color, overlay: Color, ratio: Float): Color = Color(
    red = base.red + (overlay.red - base.red) * ratio,
    green = base.green + (overlay.green - base.green) * ratio,
    blue = base.blue + (overlay.blue - base.blue) * ratio,
    alpha = 1f,
)

/** 挂件播放/暂停图标色：优先 accent；若对挂件背景不足 3:1 非文本对比则回退 textPrimary。 */
private fun highContrastIconColor(palette: AppDesignPalette, background: Color): Color = if (contrastRatio(palette.accent, background) >= MIN_ICON_CONTRAST) {
    palette.accent
} else {
    palette.textPrimary
}

private fun relativeLuminance(color: Color): Double {
    fun channel(value: Float): Double {
        val linear = value.toDouble()
        return if (linear <= 0.04045) linear / 12.92 else ((linear + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
}

private fun contrastRatio(first: Color, second: Color): Double {
    val firstLuminance = relativeLuminance(first)
    val secondLuminance = relativeLuminance(second)
    return (maxOf(firstLuminance, secondLuminance) + 0.05) /
        (minOf(firstLuminance, secondLuminance) + 0.05)
}

private const val MIN_ICON_CONTRAST = 3.0
private const val MIN_PROGRESS_CONTRAST = 3.1

/** 挂件背景色：LIGHT/DARK 取 surface，BLACK 取 bg（#000000）以与深色表面拉开差别。 */
private fun widgetBackgroundColor(mode: AppThemeMode, palette: AppDesignPalette): Color = when (mode) {
    AppThemeMode.LIGHT, AppThemeMode.DARK, AppThemeMode.SYSTEM -> palette.surface
    AppThemeMode.BLACK -> palette.bg
}

/** 挂件背景 drawable 按模式三档：浅色、深色、纯黑。 */
private fun backgroundDrawableRes(mode: AppThemeMode): Int = when (mode) {
    AppThemeMode.LIGHT, AppThemeMode.SYSTEM -> R.drawable.widget_background_light
    AppThemeMode.DARK -> R.drawable.widget_background_dark
    AppThemeMode.BLACK -> R.drawable.widget_background_black
}

private val DEFAULT_APPEARANCE = AppAppearance(mode = AppThemeMode.SYSTEM, accent = AppAccentId.AMBER)

private const val TAG = "WidgetThemeStyle"
