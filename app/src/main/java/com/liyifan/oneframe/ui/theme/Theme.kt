/*
[INPUT]: 依赖 android.content.Context、android.database.ContentObserver、android.os.Handler、android.os.Looper、android.provider.Settings、androidx.compose.animation.animateColorAsState、androidx.compose.animation.core.AnimationSpec、androidx.compose.animation.core.snap、androidx.compose.animation.core.tween、androidx.compose.material3.MaterialTheme、androidx.compose.foundation.isSystemInDarkTheme、androidx.compose.foundation.LocalIndication、androidx.compose.runtime（Composable、CompositionLocalProvider、DisposableEffect、SideEffect、getValue、mutableStateOf、remember、rememberCoroutineScope、rememberUpdatedState、setValue）、androidx.compose.ui.graphics.Color、androidx.compose.ui.platform（LocalContext、LocalDensity）、androidx.compose.ui.unit.Density、kotlinx.coroutines（Dispatchers、Job、launch、withContext）；依赖同包 AppThemeMode、AppAccentId、appDesignPalette、withHighContrast、AppDesignPalette、toLegacyAppColors、AppColors、LocalAppDesignPalette、LocalAppColors、toColorScheme、AppTypography、AppShapes、AppFocusIndication、MotionDuration、MotionEasing、computeCombinedFontScale；依赖 domain.AppThemeId；依赖 ui.components（rememberTelevisionDevice、rememberTelevisionOrKeyboardInput、LocalAppHaptics、LocalHapticsEnabled、rememberAppHaptics）；依赖同包 toDesignSelection
[OUTPUT]: 导出 OneFrameTheme(themeId, followSystemTheme, fontScale, selection, content) 可组合函数、internal isHighTextContrastEnabled(secureValue, globalValue) 与 internal shouldAnimateThemeColors(previous, target) 纯规则
[POS]: ui/theme 的唯一主题入口。selection 为空时由 themeId.toDesignSelection(followSystemTheme, systemDark) 推导四档模式 × 三强调色，非空时覆盖推导结果；经 appDesignPalette 生成新语义色板并注入 LocalAppDesignPalette 与 LocalAppHaptics，同时由新色板映射出兼容 AppColors 注入 LocalAppColors；从根部读取 LocalHapticsEnabled 应用触觉开关并重注入同值、绑定 rememberAppHaptics 执行器，关闭时全部新组件触觉静音。同明暗侧切换时 AppColors 与 AppDesignPalette 全部字段逐字段经 animateColorAsState 与 MotionDuration.Comfortable + MotionEasing.Standard 过渡（覆盖 scrim、focusRing、onDanger、dangerSoft、accentSoft 等新字段），跨明暗切换时立即 snap 与 MainActivity 系统栏同步；上一目标色经 remember 的普通持有器保存并在 SideEffect 更新，不在组合期读写快照状态；高对比度文字开关沿用后台 IO 读取与 ContentObserver 刷新，同时增强新语义色板与兼容 AppColors；LocalIndication 注入 drawPressOverlay = true 的 AppFocusIndication 作为全局唯一按压反馈覆盖层与焦点环；LocalDensity 按 computeCombinedFontScale 缩放字体倍率。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.liyifan.oneframe.domain.AppThemeId
import com.liyifan.oneframe.ui.components.LocalAppHaptics
import com.liyifan.oneframe.ui.components.LocalHapticsEnabled
import com.liyifan.oneframe.ui.components.rememberAppHaptics
import com.liyifan.oneframe.ui.components.rememberTelevisionDevice
import com.liyifan.oneframe.ui.components.rememberTelevisionOrKeyboardInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val HIGH_TEXT_CONTRAST_KEY = "high_text_contrast_enabled"

/** 高对比度文字开关纯规则：Secure 或 Global 任一为 1 即启用。 */
internal fun isHighTextContrastEnabled(secureValue: Int, globalValue: Int): Boolean = secureValue == 1 || globalValue == 1

/** 主题色过渡纯规则：同为浅色或同为深色主题时动画过渡，跨越明暗切换时立即 snap。 */
internal fun shouldAnimateThemeColors(previous: AppColors, target: AppColors): Boolean = previous.isLight == target.isLight

/** 上一目标色非快照持有器：仅在 SideEffect 写入，避免写快照状态在组合后回写触发主题子树二次重组。 */
private class PreviousTargetColorsHolder(initial: AppColors) {
    var value: AppColors = initial
}

private fun readHighTextContrast(context: Context): Boolean {
    val resolver = context.contentResolver
    val secure = runCatching {
        Settings.Secure.getInt(resolver, HIGH_TEXT_CONTRAST_KEY, 0)
    }.getOrDefault(0)
    val global = runCatching {
        Settings.Global.getInt(resolver, HIGH_TEXT_CONTRAST_KEY, 0)
    }.getOrDefault(0)
    return isHighTextContrastEnabled(secure, global)
}

@Composable
private fun rememberHighTextContrast(): Boolean {
    val context = LocalContext.current.applicationContext
    var enabled by remember(context) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    DisposableEffect(context) {
        val resolver = context.contentResolver
        var refreshJob: Job? = null
        fun scheduleRefresh() {
            refreshJob?.cancel()
            refreshJob = scope.launch {
                val value = withContext(Dispatchers.IO) {
                    readHighTextContrast(context)
                }
                enabled = value
            }
        }
        scheduleRefresh()
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                scheduleRefresh()
            }
        }
        runCatching { resolver.registerContentObserver(Settings.Secure.getUriFor(HIGH_TEXT_CONTRAST_KEY), false, observer) }
        runCatching { resolver.registerContentObserver(Settings.Global.getUriFor(HIGH_TEXT_CONTRAST_KEY), false, observer) }
        onDispose {
            refreshJob?.cancel()
            runCatching { resolver.unregisterContentObserver(observer) }
        }
    }
    return enabled
}

@Composable
private fun animatedColor(
    target: Color,
    spec: AnimationSpec<Color>,
    label: String,
): Color = animateColorAsState(
    targetValue = target,
    animationSpec = spec,
    label = label,
).value

@Composable
private fun animatedColors(
    target: AppColors,
    animate: Boolean = true,
): AppColors {
    val spec: AnimationSpec<Color> = remember(animate) {
        if (animate) {
            tween(durationMillis = MotionDuration.Comfortable, easing = MotionEasing.Standard)
        } else {
            snap()
        }
    }
    return AppColors(
        isLight = target.isLight,
        background = animatedColor(target.background, spec, "background"),
        surface = animatedColor(target.surface, spec, "surface"),
        surfaceElevated = animatedColor(target.surfaceElevated, spec, "surfaceElevated"),
        surfaceHigh = animatedColor(target.surfaceHigh, spec, "surfaceHigh"),
        outline = animatedColor(target.outline, spec, "outline"),
        borderSubtle = animatedColor(target.borderSubtle, spec, "borderSubtle"),
        inactiveTrack = animatedColor(target.inactiveTrack, spec, "inactiveTrack"),
        audioProgressTrack = animatedColor(target.audioProgressTrack, spec, "audioProgressTrack"),
        audioProgressBuffered = animatedColor(target.audioProgressBuffered, spec, "audioProgressBuffered"),
        audioProgressFill = animatedColor(target.audioProgressFill, spec, "audioProgressFill"),
        accent = animatedColor(target.accent, spec, "accent"),
        onAccent = animatedColor(target.onAccent, spec, "onAccent"),
        accentContainer = animatedColor(target.accentContainer, spec, "accentContainer"),
        onAccentContainer = animatedColor(target.onAccentContainer, spec, "onAccentContainer"),
        warning = animatedColor(target.warning, spec, "warning"),
        error = animatedColor(target.error, spec, "error"),
        textPrimary = animatedColor(target.textPrimary, spec, "textPrimary"),
        textSecondary = animatedColor(target.textSecondary, spec, "textSecondary"),
        textTertiary = animatedColor(target.textTertiary, spec, "textTertiary"),
    )
}

@Composable
private fun animatedDesignPalette(
    target: AppDesignPalette,
    animate: Boolean = true,
): AppDesignPalette {
    val spec: AnimationSpec<Color> = remember(animate) {
        if (animate) {
            tween(durationMillis = MotionDuration.Comfortable, easing = MotionEasing.Standard)
        } else {
            snap()
        }
    }
    return AppDesignPalette(
        bg = animatedColor(target.bg, spec, "designBg"),
        surface = animatedColor(target.surface, spec, "designSurface"),
        surfaceSunken = animatedColor(target.surfaceSunken, spec, "designSurfaceSunken"),
        borderHairline = animatedColor(target.borderHairline, spec, "designBorderHairline"),
        borderControl = animatedColor(target.borderControl, spec, "designBorderControl"),
        textPrimary = animatedColor(target.textPrimary, spec, "designTextPrimary"),
        textSecondary = animatedColor(target.textSecondary, spec, "designTextSecondary"),
        textTertiary = animatedColor(target.textTertiary, spec, "designTextTertiary"),
        scrim = animatedColor(target.scrim, spec, "designScrim"),
        danger = animatedColor(target.danger, spec, "designDanger"),
        onDanger = animatedColor(target.onDanger, spec, "designOnDanger"),
        dangerSoft = animatedColor(target.dangerSoft, spec, "designDangerSoft"),
        warning = animatedColor(target.warning, spec, "designWarning"),
        focusRing = animatedColor(target.focusRing, spec, "designFocusRing"),
        accent = animatedColor(target.accent, spec, "designAccent"),
        onAccent = animatedColor(target.onAccent, spec, "designOnAccent"),
        accentSoft = animatedColor(target.accentSoft, spec, "designAccentSoft"),
        onAccentSoft = animatedColor(target.onAccentSoft, spec, "designOnAccentSoft"),
    )
}

private data class ThemeColorState(
    val targetColors: AppColors,
    val colors: AppColors,
    val designPalette: AppDesignPalette,
)

@Composable
private fun rememberThemeColors(
    themeId: AppThemeId,
    followSystemTheme: Boolean,
    systemDark: Boolean,
    mode: AppThemeMode?,
    accent: AppAccentId?,
): ThemeColorState {
    val highTextContrast = rememberHighTextContrast()
    val derivedSelection = remember(themeId, followSystemTheme, systemDark) {
        themeId.toDesignSelection(followSystemTheme = followSystemTheme, systemDark = systemDark)
    }
    val selectedMode = (mode ?: derivedSelection.mode).resolve(systemDark)
    val selectedAccent = accent ?: derivedSelection.accent
    val targetDesignPalette = remember(selectedMode, selectedAccent, highTextContrast) {
        appDesignPalette(mode = selectedMode, accent = selectedAccent).withHighContrast(highTextContrast)
    }
    val targetColors = remember(selectedMode, selectedAccent, highTextContrast) {
        appDesignPalette(mode = selectedMode, accent = selectedAccent)
            .toLegacyAppColors(isLight = selectedMode == AppThemeMode.LIGHT)
            .withHighContrast(highTextContrast)
    }
    val previousTargetColors = remember { PreviousTargetColorsHolder(targetColors) }
    val animateColors = shouldAnimateThemeColors(previousTargetColors.value, targetColors)
    SideEffect { previousTargetColors.value = targetColors }
    val colors = animatedColors(targetColors, animate = animateColors)
    val designPalette = animatedDesignPalette(targetDesignPalette, animate = animateColors)
    return ThemeColorState(
        targetColors = targetColors,
        colors = colors,
        designPalette = designPalette,
    )
}

@Composable
fun OneFrameTheme(
    themeId: AppThemeId = AppThemeId.ZINC_LIGHT,
    followSystemTheme: Boolean = false,
    fontScale: Float = 1f,
    selection: AppDesignSelection? = null,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val themeColors = rememberThemeColors(
        themeId = themeId,
        followSystemTheme = followSystemTheme,
        systemDark = systemDark,
        mode = selection?.mode,
        accent = selection?.accent,
    )
    val targetColors = themeColors.targetColors
    val baseDensity = LocalDensity.current
    val television = rememberTelevisionDevice()
    val combinedFontScale = remember(baseDensity.fontScale, fontScale, television) {
        computeCombinedFontScale(
            systemFontScale = baseDensity.fontScale,
            themeFontScale = fontScale,
            television = television,
        )
    }
    val scaledDensity = remember(baseDensity.density, combinedFontScale) {
        Density(density = baseDensity.density, fontScale = combinedFontScale)
    }
    val currentAccent by rememberUpdatedState(targetColors.accent)
    val currentOnAccent by rememberUpdatedState(targetColors.onAccent)
    val televisionOrKeyboard = rememberTelevisionOrKeyboardInput()
    val currentTelevisionOrKeyboard by rememberUpdatedState(televisionOrKeyboard)
    val focusIndication = remember {
        AppFocusIndication(
            accentColor = { currentAccent },
            onAccentColor = { currentOnAccent },
            drawPressOverlay = true,
            enhancedForTv = { currentTelevisionOrKeyboard },
        )
    }
    val hapticsEnabled = LocalHapticsEnabled.current
    val appHaptics = rememberAppHaptics(hapticsEnabled)
    CompositionLocalProvider(
        LocalAppColors provides themeColors.colors,
        LocalAppDesignPalette provides themeColors.designPalette,
        LocalHapticsEnabled provides hapticsEnabled,
        LocalAppHaptics provides appHaptics,
        LocalDensity provides scaledDensity,
    ) {
        MaterialTheme(
            colorScheme = remember(targetColors) { targetColors.toColorScheme() },
            typography = AppTypography,
            shapes = AppShapes,
        ) {
            CompositionLocalProvider(LocalIndication provides focusIndication) {
                content()
            }
        }
    }
}
