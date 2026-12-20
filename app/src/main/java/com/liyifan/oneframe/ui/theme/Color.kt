/*
[INPUT]: 依赖 androidx.compose.material3（ColorScheme、darkColorScheme、lightColorScheme）、androidx.compose.runtime（Composable、ReadOnlyComposable、staticCompositionLocalOf）、androidx.compose.ui.graphics.Color、domain.AppThemeId 与同包 DesignTokens（AppDesignPalette、AppThemeMode、AppAccentId、appDesignPalette、toDesignSelection）
[OUTPUT]: 导出兼容层 AppColors（19 个 legacy 字段 + isLight，逐字段重指向 AppDesignPalette 语义 token，全部标注 legacy，W1–W4 迁移后删除）、九套旧主题名保留的兼容调色板 val（ZincLight/ZincDark/PaperCinnabar/InkGilt/PinePersimmon/MoonBamboo/RosePlum/NightBerry/AmoledBlack，内部调用工厂生成）、AppThemeId.toPalette()、LocalAppColors/appColors、派生扩展 widgetProgressTrack（挂件进度底轨，textTertiary 以 75% 叠 surface）、controlBorder/inactiveTrackSeparator/playerAudioSeekBarColors/thumbnailPlaceholderIcon/hiddenLabelSlotColor/themePreviewPrimaryLine/themePreviewSecondaryLine/errorContainerColor/scrim/overlayAccent/overlayWarning/withHighContrast、toColorScheme、AppTransparent、PlaceholderCoverTokens 与 MediaOverlayTokens
[POS]: ui/theme 的旧颜色兼容边界。唯一配色真相源已迁移至 DesignTokens.appDesignPalette；本文件只做旧名字到新语义 token 的重指向与 Material3 ColorScheme 桥接，派生色仍在 Color.kt 统一构造（界面禁止就地 copy(alpha)）。MediaOverlayTokens 与 PlaceholderCoverTokens 作为媒体覆盖层与生成封面的组件层 token 保持不变。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

@file:Suppress("DEPRECATION")

package com.liyifan.oneframe.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.liyifan.oneframe.domain.AppThemeId
import kotlin.math.pow

/** 桌面挂件进度底轨的不透明度：textTertiary 以此比例叠 surface。 */
private const val WIDGET_PROGRESS_TRACK_ALPHA = 0.75f

/**
 * 桌面挂件进度底轨：textTertiary 以 75% 叠 surface，对表面 ≥3:1。
 * 应用内控件用发丝描边，挂件进度条没有卡片衬托，底轨需要看得见，所以单独派生。
 */
val AppDesignPalette.widgetProgressTrack: Color
    get() = textTertiary.copy(alpha = WIDGET_PROGRESS_TRACK_ALPHA).compositeOver(surface)

data class AppColors(
    val isLight: Boolean,
    @Deprecated("legacy，W1–W4 迁移后删除") val background: Color,
    @Deprecated("legacy，W1–W4 迁移后删除") val surface: Color,
    @Deprecated("legacy，W1–W4 迁移后删除") val surfaceElevated: Color,
    @Deprecated("legacy，W1–W4 迁移后删除") val surfaceHigh: Color,
    @Deprecated("legacy，W1–W4 迁移后删除") val outline: Color,
    @Deprecated("legacy，W1–W4 迁移后删除") val borderSubtle: Color,
    @Deprecated("legacy，W1–W4 迁移后删除") val inactiveTrack: Color,
    @Deprecated("legacy，W1–W4 迁移后删除") val audioProgressTrack: Color,
    @Deprecated("legacy，W1–W4 迁移后删除") val audioProgressBuffered: Color,
    @Deprecated("legacy，W1–W4 迁移后删除") val audioProgressFill: Color,
    @Deprecated("legacy，W1–W4 迁移后删除") val accent: Color,
    @Deprecated("legacy，W1–W4 迁移后删除") val onAccent: Color,
    @Deprecated("legacy，W1–W4 迁移后删除") val accentContainer: Color,
    @Deprecated("legacy，W1–W4 迁移后删除") val onAccentContainer: Color,
    @Deprecated("legacy，W1–W4 迁移后删除") val warning: Color,
    @Deprecated("legacy，W1–W4 迁移后删除") val error: Color,
    @Deprecated("legacy，W1–W4 迁移后删除") val textPrimary: Color,
    @Deprecated("legacy，W1–W4 迁移后删除") val textSecondary: Color,
    @Deprecated("legacy，W1–W4 迁移后删除") val textTertiary: Color,
)

/** 将 AppDesignPalette 语义 token 映射为旧 AppColors 兼容字段。 */
internal fun AppDesignPalette.toLegacyAppColors(isLight: Boolean): AppColors = AppColors(
    isLight = isLight,
    background = bg,
    surface = surface,
    surfaceElevated = surfaceSunken,
    surfaceHigh = mixColors(surfaceSunken, borderControl, LEGACY_SURFACE_HIGH_MIX_RATIO),
    outline = borderControl,
    borderSubtle = borderHairline,
    inactiveTrack = borderControl,
    audioProgressTrack = surfaceSunken,
    audioProgressBuffered = borderControl,
    audioProgressFill = accent,
    accent = accent,
    onAccent = onAccent,
    accentContainer = accentSoft,
    onAccentContainer = onAccentSoft,
    warning = warning,
    error = danger,
    textPrimary = textPrimary,
    textSecondary = textSecondary,
    textTertiary = textTertiary,
)

private const val LEGACY_SURFACE_HIGH_MIX_RATIO = 0.5f

/** 兼容旧名字：锌白石墨，内部指向 LIGHT + AMBER 新色板。 */
val ZincLightPalette: AppColors = appDesignPalette(AppThemeMode.LIGHT, AppAccentId.AMBER).toLegacyAppColors(isLight = true)

/** 兼容旧名字：锌夜石墨，内部指向 DARK + AMBER 新色板。 */
val ZincDarkPalette: AppColors = appDesignPalette(AppThemeMode.DARK, AppAccentId.AMBER).toLegacyAppColors(isLight = false)

/** 兼容旧名字：宣纸朱砂，内部指向 LIGHT + BERRY 新色板。 */
val PaperCinnabarPalette: AppColors = appDesignPalette(AppThemeMode.LIGHT, AppAccentId.BERRY).toLegacyAppColors(isLight = true)

/** 兼容旧名字：墨夜鎏金，内部指向 DARK + AMBER 新色板。 */
val InkGiltPalette: AppColors = appDesignPalette(AppThemeMode.DARK, AppAccentId.AMBER).toLegacyAppColors(isLight = false)

/** 兼容旧名字：松烟柿渋，内部指向 DARK + AMBER 新色板。 */
val PinePersimmonPalette: AppColors = appDesignPalette(AppThemeMode.DARK, AppAccentId.AMBER).toLegacyAppColors(isLight = false)

/** 兼容旧名字：月白竹青，内部指向 LIGHT + MOSS 新色板。 */
val MoonBambooPalette: AppColors = appDesignPalette(AppThemeMode.LIGHT, AppAccentId.MOSS).toLegacyAppColors(isLight = true)

/** 兼容旧名字：藕粉梅子，内部指向 LIGHT + BERRY 新色板。 */
val RosePlumPalette: AppColors = appDesignPalette(AppThemeMode.LIGHT, AppAccentId.BERRY).toLegacyAppColors(isLight = true)

/** 兼容旧名字：夜莓酒红，内部指向 DARK + BERRY 新色板。 */
val NightBerryPalette: AppColors = appDesignPalette(AppThemeMode.DARK, AppAccentId.BERRY).toLegacyAppColors(isLight = false)

/** 兼容旧名字：纯黑 OLED，内部指向 BLACK + AMBER 新色板。 */
val AmoledBlackPalette: AppColors = appDesignPalette(AppThemeMode.BLACK, AppAccentId.AMBER).toLegacyAppColors(isLight = false)

/** 全透明色令牌。界面需要透明底色时引用它，避免在主题之外直接写 Color.Transparent。 */
val AppTransparent: Color = Color.Transparent

/**
 * 无缩略图时的生成封面配色。每组为「底色 + 斜切第二色」，全部为中性灰阶极弱渐变，
 * 不使用强调色或任何高饱和色；同一名称始终得到同一组颜色。
 */
object PlaceholderCoverTokens {
    // 封面配色是组件层 token：一组组中性灰字面量在这里集中定义，界面只按名称取用。
    @Suppress("MagicNumber")
    val palettes: List<Pair<Color, Color>> = listOf(
        Color(0xFF4A4845) to Color(0xFF353331),
        Color(0xFF403E3B) to Color(0xFF2C2A28),
        Color(0xFF54514D) to Color(0xFF3B3936),
        Color(0xFF3A3835) to Color(0xFF272624),
        Color(0xFF4F4C48) to Color(0xFF383633),
        Color(0xFF44423F) to Color(0xFF2E2D2B),
    )

    /** 生成封面上的弱化图标色：中性半透明白，避免抢占内容注意力。 */
    val iconTint: Color = Color.White.copy(alpha = 0.52f)
}

object MediaOverlayTokens {
    /** 视频播放画面底：全主题固定纯黑，避免非视频主题底色透出。 */
    val VideoBackground = Color.Black

    /**
     * 媒体遮罩四档纯黑半透明色：弱化整幅画面用 scrimSoft，角标与浅层压暗用 scrim，
     * 锁定浮层、提示胶囊与终态遮罩用 scrimStrong，全屏锁定与加重遮罩用 scrimDense。
     * 所有离散黑遮罩与渐变遮罩色标只引用这四档，不再新增中间 alpha。
     */
    val scrimSoft = Color.Black.copy(alpha = 0.40f)
    val scrim = Color.Black.copy(alpha = 0.60f)
    val scrimStrong = Color.Black.copy(alpha = 0.78f)
    val scrimDense = Color.Black.copy(alpha = 0.88f)

    /**
     * 媒体遮罩白色半透明前景两档：overlayTextSoft 64% 用于弱化/次级提示，
     * overlayText 88% 用于次级文字、次级图标与强调文字；一级文字使用纯白 OverlayTextPrimary。
     */
    val overlayTextSoft = Color.White.copy(alpha = 0.64f)
    val overlayText = Color.White.copy(alpha = 0.88f)

    /**
     * 字幕实时预览的中灰暖调纯色画面底：白色文字对底色约 6.93:1、黄/琥珀约 5.68/4.91:1、
     * 绿约 5.16:1，黑色描边约 3.03:1，白字与黑色描边均可辨，透明底与描边预设无需渐变即可区分。
     */
    val SubtitlePreviewBackground = Color(0xFF5E5953)

    /** 白色主播放圆上的深色图标。 */
    val PlayIconInk = Color(0xFF14120F)

    /** 媒体缩略图与常驻进度条填充：固定白，与 scrim 黑底轨合成后对比不低于 3:1。 */
    val ProgressFill = Color.White

    /**
     * 视频进度条深色底轨：38% 白，叠在最亮白帧 + 最低 78% 黑底栏遮罩合成底（#383838）上
     * 对比约 3.12:1，满足非文本 3:1。
     */
    val ScrubTrack = Color.White.copy(alpha = 0.38f)

    /**
     * 视频进度条深色缓冲轨道：88% 白，与 ScrubTrack 合成后对比约 3.16:1，
     * 并在最坏白帧 + 底栏遮罩下对画面保持 ≥3:1。
     */
    val ScrubBufferedTrack = Color.White.copy(alpha = 0.88f)

    /**
     * 视频进度条已播填充：固定纯白，对 ScrubTrack（最坏合成底上）对比约 3.9:1；
     * 暗色主题不再使用主题强调色作为填充，避免 accent 与高对比底轨不足 3:1。
     */
    val ScrubFill = Color.White

    /**
     * 播放器 HUD 进度条底轨：44% 白，叠在 scrimStrong 78% 黑 HUD 胶囊底 + 最坏纯白帧合成底（#383838）上
     * 对比约 3.65:1；与 HudFill 纯白对比约 3.21:1，九套主题通用。
     */
    val HudTrack = Color.White.copy(alpha = 0.44f)

    /** 播放器 HUD 进度条填充：固定纯白，对底轨与最坏 HUD 合成底均 ≥3:1。 */
    val HudFill = Color.White

    /** HUD 进度条兼容别名（与 HudTrack/HudFill 同源）。 */
    val HudProgressTrack = HudTrack
    val HudProgressFill = HudFill

    /** 拖动时滑块外圈光晕透明度：24% 当前遮罩强调色，由调用方着色。 */
    const val ScrubThumbHaloAlpha: Float = 0.24f

    /** 媒体遮罩上的主文字固定色。 */
    val OverlayTextPrimary = Color.White

    /** 播放器 A-B 循环区间高亮：35% 白，叠在画面上标示循环区间并保留画面细节。 */
    val AbLoopHighlight = Color.White.copy(alpha = 0.35f)

    /** 媒体暗遮罩上的主按钮底色与内容色：全主题固定白底 + 深墨内容，边界与文字 ≥4.5:1。 */
    val OverlayPrimaryBackground = Color.White
    val OverlayPrimaryContent = PlayIconInk

    /** 媒体暗遮罩上次操作按钮的 1dp 发丝描边：中性半透明白，不引入强调色。 */
    val OverlayHairline = Color.White.copy(alpha = 0.40f)

    /**
     * 首页继续观看 Hero 的四段黑遮罩色标（位置 0..1 → alpha），取自 scrimStrong 与 scrimDense。
     * 顶部 0.78、正文区 0.78 且自顶向下单调加深；在纯白/中灰/纯黑缩略图合成后，
     * 白字与 overlayAccent/overlayWarning 仍保持 ≥4.5:1。
     */
    val HeroScrimStops: List<Pair<Float, Float>> = listOf(
        0f to scrimStrong.alpha,
        0.30f to scrimStrong.alpha,
        0.60f to scrimDense.alpha,
        1f to scrimDense.alpha,
    )

    /**
     * 视频顶栏遮罩色标（位置 0..1 → alpha），取自 scrimDense/scrimStrong/scrim：
     * 最低 0.60 黑，白字与 88% 次级文字在白帧上仍保持 ≥4.5:1 对比度。
     */
    val TopBarScrimStops: List<Pair<Float, Float>> = listOf(
        0f to scrimDense.alpha,
        0.80f to scrimStrong.alpha,
        1f to scrim.alpha,
    )

    /**
     * 视频底部控制栏遮罩色标（位置 0..1 → alpha），取自 scrimStrong/scrimDense：
     * 上沿 8% 内快速过渡到 0.78 黑，进度条/时间/工具按钮所在区域保持 ≥0.78 黑，白字与白填充均达标。
     */
    val BottomBarScrimStops: List<Pair<Float, Float>> = listOf(
        0f to 0f,
        0.08f to scrimStrong.alpha,
        0.40f to scrimDense.alpha,
        1f to scrimDense.alpha,
    )

    /** 常驻标题遮罩色标（位置 0..1 → alpha），取自 scrimDense/scrimStrong/scrim：文件名与路径区最低 0.60 黑。 */
    val PersistentTitleScrimStops: List<Pair<Float, Float>> = listOf(
        0f to scrimDense.alpha,
        0.80f to scrimStrong.alpha,
        1f to scrim.alpha,
    )

    /** 将遮罩色标（位置→alpha）转换为纯黑半透明色标；Hero/顶栏/底栏/常驻标题遮罩统一入口。 */
    fun scrimColors(stops: List<Pair<Float, Float>>): List<Pair<Float, Color>> = stops.map { (position, alpha) -> position to Color.Black.copy(alpha = alpha) }

    /** 遮罩禁用图标着色：保留着色 RGB，透明度固定为 overlayTextSoft 的 64%。 */
    fun disabledOverlayTint(tint: Color): Color = tint.copy(alpha = overlayTextSoft.alpha)

    /** 遮罩强调文字/步长着色：保留前景 RGB，透明度固定为 overlayText 的 88%。 */
    fun emphasizedOverlayText(foreground: Color): Color = foreground.copy(alpha = overlayText.alpha)

    /** 拖动时滑块外圈光晕着色：保留遮罩强调 RGB，透明度固定为 ScrubThumbHaloAlpha 的 24%。 */
    fun scrubThumbHalo(accent: Color): Color = accent.copy(alpha = ScrubThumbHaloAlpha)

    /** A-B 循环区间高亮着色：保留标记 RGB，透明度固定为 AbLoopHighlight 的 35%。 */
    fun abLoopHighlight(markerColor: Color): Color = markerColor.copy(alpha = AbLoopHighlight.alpha)
}

private const val OverlayTextMinimumContrast = 4.55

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

private fun lighten(color: Color, fraction: Float): Color = Color(
    red = color.red + (1f - color.red) * fraction,
    green = color.green + (1f - color.green) * fraction,
    blue = color.blue + (1f - color.blue) * fraction,
    alpha = color.alpha,
)

/** 以 Hero 遮罩最低 alpha 叠在纯白缩略图上的最亮合成底作为暗底前景的最坏情况。 */
private fun overlayWorstBackdrop(): Color {
    val minAlpha = MediaOverlayTokens.HeroScrimStops.minOf { it.second }
    val channel = 1f - minAlpha
    return Color(red = channel, green = channel, blue = channel, alpha = 1f)
}

private fun ensureOverlayContrast(color: Color, minimumRatio: Double): Color {
    val backdrop = overlayWorstBackdrop()
    if (contrastRatio(color, backdrop) >= minimumRatio) return color
    var low = 0f
    var high = 1f
    repeat(20) {
        val middle = (low + high) / 2f
        if (contrastRatio(lighten(color, middle), backdrop) >= minimumRatio) {
            high = middle
        } else {
            low = middle
        }
    }
    return lighten(color, high)
}

/** 系统高对比度文字模式下的配色增强：淡化色并入主文字，边框提升到可感知对比度。 */
fun AppColors.withHighContrast(enabled: Boolean): AppColors = if (!enabled) {
    this
} else {
    copy(
        textSecondary = textPrimary,
        textTertiary = textPrimary,
        outline = textPrimary,
        borderSubtle = textPrimary,
        accentContainer = surfaceHigh,
        onAccentContainer = textPrimary,
    )
}

/** 交互控件边框色：legacy 重指向 borderControl（由 outline 字段承载）。 */
val AppColors.controlBorder: Color
    get() = outline

/** 双色进度轨道分隔带：legacy 重指向 borderHairline（由 borderSubtle 字段承载）。 */
val AppColors.inactiveTrackSeparator: Color
    get() = borderSubtle

private const val PlayerAudioSeekStepContrast = 3.0

/** 将 base 朝 target 混色直到与 base 达到目标对比度（按亮度单调二分）。 */
private fun blendColorToContrast(
    base: Color,
    target: Color,
    minimumRatio: Double,
): Color {
    if (contrastRatio(base, target) <= minimumRatio) return target
    var low = 0f
    var high = 1f
    repeat(24) {
        val middle = (low + high) / 2f
        if (contrastRatio(mixColors(base, target, middle), base) >= minimumRatio) {
            high = middle
        } else {
            low = middle
        }
    }
    return mixColors(base, target, high)
}

/**
 * 音频页进度条高对比派生配色：PlayerSeekBar 读取 surfaceHigh（底轨）、textTertiary（缓冲轨）
 * 与 accent（已播/滑块）；以背景与 textPrimary 为两端，底轨对背景 3:1、缓冲对底轨 3:1、
 * 已播（textPrimary）对底轨 ≥4.6:1，缓冲与已播保持 ≥1.5:1 层级。
 */
val AppColors.playerAudioSeekBarColors: AppColors
    get() {
        val track = blendColorToContrast(
            base = background,
            target = textPrimary,
            minimumRatio = PlayerAudioSeekStepContrast,
        )
        val buffered = blendColorToContrast(
            base = track,
            target = textPrimary,
            minimumRatio = PlayerAudioSeekStepContrast,
        )
        return copy(
            surfaceHigh = track,
            textTertiary = buffered,
            accent = textPrimary,
        )
    }

/** 缩略图加载占位图标前景：legacy 重指向 textTertiary。 */
val AppColors.thumbnailPlaceholderIcon: Color
    get() = textTertiary

/** 输入框隐藏标签槽占位色：legacy 重指向 textTertiary。 */
val AppColors.hiddenLabelSlotColor: Color
    get() = textTertiary

/** 主题迷你样张主线条：legacy 重指向 accent。 */
val AppColors.themePreviewPrimaryLine: Color
    get() = accent

/** 主题迷你样张次线条：legacy 重指向 borderControl（由 outline 字段承载）。 */
val AppColors.themePreviewSecondaryLine: Color
    get() = outline

/** 错误容器底色：legacy 重指向 dangerSoft（danger 浅色 12% / 深色与纯黑 16% 叠 surface，与 toColorScheme.errorContainer 同源）。 */
val AppColors.errorContainerColor: Color
    get() = error.copy(alpha = if (isLight) LEGACY_DANGER_SOFT_LIGHT_ALPHA else LEGACY_DANGER_SOFT_DARK_ALPHA).compositeOver(surface)

private const val LEGACY_DANGER_SOFT_LIGHT_ALPHA = 0.12f
private const val LEGACY_DANGER_SOFT_DARK_ALPHA = 0.16f

private fun AppColors.legacyMode(): AppThemeMode = when {
    isLight -> AppThemeMode.LIGHT
    background == Color.Black -> AppThemeMode.BLACK
    else -> AppThemeMode.DARK
}

/** 模态遮罩色：legacy 重指向模式相关 scrim（浅色 40%、深色 60%、纯黑 70%）。 */
val AppColors.scrim: Color
    get() = appDesignPalette(legacyMode(), AppAccentId.AMBER).scrim

/** danger 实底上的前景色：浅色纯白，深色与纯黑墨色。 */
private val AppColors.onDangerColor: Color
    get() = appDesignPalette(legacyMode(), AppAccentId.AMBER).onDanger

/** 媒体遮罩上的强调色：浅色主题用白，深色主题保留色相并在最坏遮罩合成底上提亮至 ≥4.5:1。 */
fun AppColors.overlayAccent(darkBackground: Boolean): Color = if (!darkBackground) {
    accent
} else {
    ensureOverlayContrast(if (isLight) Color.White else accent, OverlayTextMinimumContrast)
}

/** 媒体遮罩上的警告/定时激活色：浅色主题用白，深色主题保留色相并在最坏遮罩合成底上提亮至 ≥4.5:1。 */
fun AppColors.overlayWarning(darkBackground: Boolean): Color = if (!darkBackground) {
    warning
} else {
    ensureOverlayContrast(if (isLight) Color.White else warning, OverlayTextMinimumContrast)
}

/** 旧 AppThemeId → 兼容 AppColors：经 toDesignSelection 查表后由新色板工厂生成。 */
fun AppThemeId.toPalette(): AppColors {
    val selection = toDesignSelection(followSystemTheme = false, systemDark = false)
    return appDesignPalette(selection.mode, selection.accent)
        .toLegacyAppColors(isLight = selection.mode == AppThemeMode.LIGHT)
}

val LocalAppColors = staticCompositionLocalOf { ZincLightPalette }

val appColors: AppColors
    @Composable
    @ReadOnlyComposable
    get() = LocalAppColors.current

private const val InversePrimaryMinimumContrast = 4.6

/**
 * Snackbar 操作色推导：以主题 accent 为色相起点，朝白（暗底）或黑（亮底）混色，
 * 直到对 inverseSurface 达到非文本对比要求，避免与正文 inverseOnSurface 同色而失去操作辨识度。
 */
private fun inversePrimaryFor(inverseSurface: Color, accent: Color): Color {
    if (contrastRatio(accent, inverseSurface) >= InversePrimaryMinimumContrast) return accent
    val target = if (relativeLuminance(inverseSurface) < 0.5) Color.White else Color.Black
    var low = 0f
    var high = 1f
    repeat(20) {
        val middle = (low + high) / 2f
        if (contrastRatio(mixColors(accent, target, middle), inverseSurface) >= InversePrimaryMinimumContrast) {
            high = middle
        } else {
            low = middle
        }
    }
    return mixColors(accent, target, high)
}

private const val SecondaryContainerAccentRatio = 0.22f
private const val TertiaryContainerWarningRatio = 0.18f

private fun mixColors(base: Color, overlay: Color, overlayRatio: Float): Color {
    val ratio = overlayRatio.coerceIn(0f, 1f)
    return Color(
        red = base.red + (overlay.red - base.red) * ratio,
        green = base.green + (overlay.green - base.green) * ratio,
        blue = base.blue + (overlay.blue - base.blue) * ratio,
        alpha = 1f,
    )
}

fun AppColors.toColorScheme(): ColorScheme {
    val base = if (isLight) lightColorScheme() else darkColorScheme()
    val secondaryContainerColor = mixColors(surfaceHigh, accent, SecondaryContainerAccentRatio)
    val tertiaryContainerColor = mixColors(surfaceHigh, warning, TertiaryContainerWarningRatio)
    val onDangerForeground = onDangerColor
    return base.copy(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = accentContainer,
        onPrimaryContainer = onAccentContainer,
        secondary = accent,
        onSecondary = onAccent,
        secondaryContainer = secondaryContainerColor,
        onSecondaryContainer = textPrimary,
        tertiary = warning,
        onTertiary = onDangerForeground,
        tertiaryContainer = tertiaryContainerColor,
        onTertiaryContainer = textPrimary,
        background = background,
        onBackground = textPrimary,
        surface = surface,
        onSurface = textPrimary,
        surfaceVariant = surfaceElevated,
        onSurfaceVariant = textSecondary,
        surfaceTint = surface,
        inverseSurface = textPrimary,
        inverseOnSurface = background,
        inversePrimary = inversePrimaryFor(inverseSurface = textPrimary, accent = accent),
        surfaceDim = if (isLight) surfaceElevated else background,
        surfaceBright = if (isLight) surface else surfaceHigh,
        surfaceContainerLowest = background,
        surfaceContainerLow = surface,
        surfaceContainer = surface,
        surfaceContainerHigh = surfaceElevated,
        surfaceContainerHighest = surfaceHigh,
        outline = controlBorder,
        outlineVariant = borderSubtle,
        error = error,
        onError = onDangerForeground,
        errorContainer = errorContainerColor,
        onErrorContainer = error,
        scrim = scrim,
    )
}
