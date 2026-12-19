/*
[INPUT]: 依赖 android.content.Context、android.content.res.Configuration（读取系统深浅）、OneFrameApplication 与 AppSettingsRepository（读取主题偏好）、R.drawable.widget_background_*（最近旧资源兜底）、domain.AppThemeId、ui.theme（toDesignSelection、AppDesignPalette、AppDesignSelection、AppThemeMode、AppAccentId、appDesignPalette）与 androidx.compose.ui.graphics（Color、toArgb、亮度计算）
[OUTPUT]: 导出 internal WidgetThemeStyle（挂件背景 drawable 与标题/副标题/更新时间/图标/进度轨/进度色 ARGB）与 resolveWidgetThemeStyle(context)；widgetThemeStyle(themeId) 纯映射供 Provider 与测试复用，经 toDesignSelection + appDesignPalette 取色，进度轨取主题层 widgetProgressTrack（textTertiary 以 75% 叠 surface，对表面 ≥3:1）、进度色由 highContrastProgressColor 保持 accent 色相派生至对底轨与表面 ≥3:1
[POS]: widget 子包的主题解析边界。ContinueWatchingWidgetProvider 每次构建 RemoteViews 时按设置中的 themeId + followSystemTheme 与系统深浅经 AppThemeId.toDesignSelection 解析设计选择，再经纯函数 appDesignPalette 取色映射到挂件配色：图标色取 accent 并在对表面不足 3:1 时回退 textPrimary；进度轨取主题层 widgetProgressTrack（textTertiary 以 75% 叠 surface，对表面 ≥3:1），进度填充保持 accent 色相并压暗/提亮至对底轨与表面均 ≥3:1；背景 drawable 暂映射最近旧资源，设置读取异常时回退到系统深浅对应的默认主题。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.widget

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.liyifan.oneframe.OneFrameApplication
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppThemeId
import com.liyifan.oneframe.ui.theme.AppAccentId
import com.liyifan.oneframe.ui.theme.AppDesignPalette
import com.liyifan.oneframe.ui.theme.AppDesignSelection
import com.liyifan.oneframe.ui.theme.AppThemeMode
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.toDesignSelection
import com.liyifan.oneframe.ui.theme.widgetProgressTrack
import com.liyifan.oneframe.util.AppLog
import kotlin.math.pow

internal data class WidgetThemeStyle(
    val themeId: AppThemeId,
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
    val themeId = settings?.themeId ?: if (systemDark) AppThemeId.ZINC_DARK else AppThemeId.ZINC_LIGHT
    val selection = themeId.toDesignSelection(
        followSystemTheme = settings?.followSystemTheme ?: false,
        systemDark = systemDark,
    )
    return widgetThemeStyle(themeId, selection)
}

internal fun widgetThemeStyle(themeId: AppThemeId): WidgetThemeStyle {
    val selection = themeId.toDesignSelection(followSystemTheme = false, systemDark = false)
    return widgetThemeStyle(themeId, selection)
}

private fun widgetThemeStyle(
    themeId: AppThemeId,
    selection: AppDesignSelection,
): WidgetThemeStyle {
    val palette = appDesignPalette(selection.mode, selection.accent)
    val progressTrack = palette.widgetProgressTrack
    return WidgetThemeStyle(
        themeId = themeId,
        backgroundDrawableRes = backgroundDrawableRes(selection),
        titleColor = palette.textPrimary.toArgb(),
        subtitleColor = palette.textSecondary.toArgb(),
        updatedColor = palette.textTertiary.toArgb(),
        iconColor = highContrastIconColor(palette).toArgb(),
        progressTrackColor = progressTrack.toArgb(),
        progressColor = highContrastProgressColor(
            palette = palette,
            isLight = selection.mode == AppThemeMode.LIGHT,
            track = progressTrack,
        ).toArgb(),
    )
}

/**
 * 挂件进度填充色：保留 accent 色相，朝黑（浅色主题）或白（深色主题）混色至对底轨 ≥3:1，
 * 同时保证对挂件表面 ≥3:1；accent 已达标时保持不变。
 */
private fun highContrastProgressColor(
    palette: AppDesignPalette,
    isLight: Boolean,
    track: Color,
): Color {
    val accent = palette.accent
    if (contrastRatio(accent, track) >= MIN_PROGRESS_CONTRAST &&
        contrastRatio(accent, palette.surface) >= MIN_PROGRESS_CONTRAST
    ) {
        return accent
    }
    val target = if (isLight) Color.Black else Color.White
    if (contrastRatio(target, track) < MIN_PROGRESS_CONTRAST ||
        contrastRatio(target, palette.surface) < MIN_PROGRESS_CONTRAST
    ) {
        return palette.textPrimary
    }
    var low = 0f
    var high = 1f
    repeat(20) {
        val middle = (low + high) / 2f
        val mixed = mixColors(accent, target, middle)
        if (contrastRatio(mixed, track) >= MIN_PROGRESS_CONTRAST &&
            contrastRatio(mixed, palette.surface) >= MIN_PROGRESS_CONTRAST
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

/** 挂件播放/暂停图标色：优先 accent；若对挂件表面不足 3:1 非文本对比则回退 textPrimary。 */
private fun highContrastIconColor(palette: AppDesignPalette): Color = if (contrastRatio(palette.accent, palette.surface) >= MIN_ICON_CONTRAST) {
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

/** 背景 drawable 暂映射最近旧资源（待后续统一删除旧九套资源）。 */
private fun backgroundDrawableRes(selection: AppDesignSelection): Int = when (selection.mode) {
    AppThemeMode.LIGHT -> when (selection.accent) {
        AppAccentId.AMBER -> R.drawable.widget_background_zinc_light
        AppAccentId.MOSS -> R.drawable.widget_background_moon_bamboo
        AppAccentId.BERRY -> R.drawable.widget_background_paper_cinnabar
    }
    AppThemeMode.DARK -> when (selection.accent) {
        AppAccentId.AMBER -> R.drawable.widget_background_zinc_dark
        AppAccentId.MOSS -> R.drawable.widget_background_pine_persimmon
        AppAccentId.BERRY -> R.drawable.widget_background_night_berry
    }
    AppThemeMode.BLACK, AppThemeMode.SYSTEM -> R.drawable.widget_background_amoled_black
}

private const val TAG = "WidgetThemeStyle"
