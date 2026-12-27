/*
[INPUT]: 依赖 androidx.compose.material3（ColorScheme、darkColorScheme、lightColorScheme）、androidx.compose.runtime（Composable、ReadOnlyComposable、staticCompositionLocalOf）、androidx.compose.ui.graphics.Color、domain.AppAccentId、domain.AppThemeMode 与同包 DesignTokens（AppDesignPalette、appDesignPalette、withHighContrast、controlTrack、deepColor、mixColors）
[OUTPUT]: 导出兼容层 AppColors（19 个 legacy 字段 + isLight，逐字段重指向 AppDesignPalette 语义 token，全部标注 legacy，W1–W4 迁移后删除）、LocalAppColors/appColors、派生扩展 widgetProgressTrack（挂件进度底轨，textTertiary 以 75% 叠 surface）、updateBannerBorder（横幅浮层边界，borderHairline 叠 textPrimary 4 成，三模式对页面底 ≥3:1）、controlBorder/inactiveTrackSeparator/playerAudioSeekBarColors/thumbnailPlaceholderIcon/hiddenLabelSlotColor/themePreviewPrimaryLine/themePreviewSecondaryLine/errorContainerColor/scrim/overlayAccent/overlayWarning/withHighContrast、Color.withOverlayAlpha、toColorScheme、AppTransparent、PlaceholderCoverTokens（forSeed 按模式取中性灰阶 4 档双色封面）与 MediaOverlayTokens（含 ProgressCollapsedBacking 不透明暖黑深色衬底、顶栏 scrimStrong→scrim→0 与底栏 0→scrim→scrimDense 分段线性渐变色标）
[POS]: ui/theme 的旧颜色兼容边界。唯一配色真相源已迁移至 DesignTokens.appDesignPalette；本文件只做旧名字到新语义 token 的重指向与 Material3 ColorScheme 桥接，派生色仍在 Color.kt 统一构造（界面禁止就地 copy(alpha)）。legacy inactiveTrack 重指向 controlTrack，surfaceHigh 重指向 surfaceSunken；LocalAppColors 默认值由工厂 LIGHT + AMBER 生成。PlaceholderCoverTokens 按 resolvedMode 取浅深中性灰阶 4 档「底色 + 更暗一档的斜切第二色」，与强调色无关，颜色 R=G=B 无彩度。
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
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppThemeMode
import kotlin.math.pow

/** 桌面挂件进度底轨的不透明度：textTertiary 以此比例叠 surface。 */
private const val WIDGET_PROGRESS_TRACK_ALPHA = 0.75f

/**
 * 桌面挂件进度底轨：textTertiary 以 75% 叠 surface，对表面 ≥3:1。
 * 应用内控件用发丝描边，挂件进度条没有卡片衬托，底轨需要看得见，所以单独派生。
 */
val AppDesignPalette.widgetProgressTrack: Color
    get() = textTertiary.copy(alpha = WIDGET_PROGRESS_TRACK_ALPHA).compositeOver(surface)

/** 禁用态图标前景不透明度：在 textTertiary 基础上降透明度，与启用态 icon 前景明确可辨。 */
private const val DISABLED_ICON_ALPHA = 0.55f

/** 禁用态图标：textTertiary 以 55% 不透明度呈现，用于当前项禁用 × 等不可交互图标。 */
val AppDesignPalette.disabledIcon: Color
    get() = textTertiary.copy(alpha = DISABLED_ICON_ALPHA)

/**
 * 更新底部下载进度卡的逆向表面：浅色下取深墨底、深色与纯黑下取暖白底，
 * 卡底对页面底在 3 模式 × 3 强调色均 ≥ 3:1，文字内容取 bg 保持 ≥ 4.5:1。
 */
val AppDesignPalette.updateBottomCardSurface: Color
    get() = textPrimary

/** 更新底部下载进度卡文字色：取 page bg，与逆向卡底保持高对比。 */
val AppDesignPalette.updateBottomCardContent: Color
    get() = bg

/**
 * 更新底部下载进度卡未填充轨道：浅色逆向卡上朝纯白混 80%，深色/纯黑逆向卡上朝纯黑混 70%，
 * 对卡底与各强调色已播填充均 ≥ 3:1。
 */
val AppDesignPalette.updateBottomCardTrack: Color
    get() = if (resolvedMode == AppThemeMode.LIGHT) {
        mixColors(base = textPrimary, overlay = Color.White, overlayRatio = 0.80f)
    } else {
        mixColors(base = textPrimary, overlay = Color.Black, overlayRatio = 0.70f)
    }

/** 顶部更新横幅边界混色比例：textPrimary 占 4 成，令边界对页面底与卡底三模式均 ≥ 3:1。 */
private const val UPDATE_BANNER_BORDER_TEXT_RATIO = 0.4f

/**
 * 顶部更新横幅的浮层边界：borderHairline 叠 textPrimary 4 成。
 * 横幅悬浮在页面内容上方，发丝边界对页面底仅约 1.3–1.7:1，加深后三模式对页面底均 ≥ 3:1 可辨。
 */
val AppDesignPalette.updateBannerBorder: Color
    get() = mixColors(
        base = borderHairline,
        overlay = textPrimary,
        overlayRatio = UPDATE_BANNER_BORDER_TEXT_RATIO,
    )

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
    surfaceHigh = surfaceSunken,
    outline = borderControl,
    borderSubtle = borderHairline,
    inactiveTrack = controlTrack,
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

/** 全透明色令牌。界面需要透明底色时引用它，避免在主题之外直接写 Color.Transparent。 */
val AppTransparent: Color = Color.Transparent

/**
 * 无缩略图时的生成封面配色：按主题模式取中性灰阶 4 档「底色 + 极弱斜切第二色」，与强调色无关。
 * 所有颜色 R=G=B 无彩度；同一模式与名称始终得到同一组颜色。
 */
object PlaceholderCoverTokens {
    private const val LIGHT_T0_BASE: Long = 0xFFEFEFEF
    private const val LIGHT_T0_SECOND: Long = 0xFFE5E5E5
    private const val LIGHT_T1_BASE: Long = 0xFFE9E9E9
    private const val LIGHT_T1_SECOND: Long = 0xFFDFDFDF
    private const val LIGHT_T2_BASE: Long = 0xFFE3E3E3
    private const val LIGHT_T2_SECOND: Long = 0xFFD9D9D9
    private const val LIGHT_T3_BASE: Long = 0xFFDDDDDD
    private const val LIGHT_T3_SECOND: Long = 0xFFD3D3D3
    private const val DARK_T0_BASE: Long = 0xFF3C3C3C
    private const val DARK_T0_SECOND: Long = 0xFF333333
    private const val DARK_T1_BASE: Long = 0xFF383838
    private const val DARK_T1_SECOND: Long = 0xFF2F2F2F
    private const val DARK_T2_BASE: Long = 0xFF343434
    private const val DARK_T2_SECOND: Long = 0xFF2B2B2B
    private const val DARK_T3_BASE: Long = 0xFF303030
    private const val DARK_T3_SECOND: Long = 0xFF272727
    private const val BLACK_T0_BASE: Long = 0xFF262626
    private const val BLACK_T0_SECOND: Long = 0xFF1F1F1F
    private const val BLACK_T1_BASE: Long = 0xFF232323
    private const val BLACK_T1_SECOND: Long = 0xFF1C1C1C
    private const val BLACK_T2_BASE: Long = 0xFF202020
    private const val BLACK_T2_SECOND: Long = 0xFF191919
    private const val BLACK_T3_BASE: Long = 0xFF1D1D1D
    private const val BLACK_T3_SECOND: Long = 0xFF161616
    private val LIGHT_PAIRS: List<Pair<Long, Long>> = listOf(
        LIGHT_T0_BASE to LIGHT_T0_SECOND,
        LIGHT_T1_BASE to LIGHT_T1_SECOND,
        LIGHT_T2_BASE to LIGHT_T2_SECOND,
        LIGHT_T3_BASE to LIGHT_T3_SECOND,
    )
    private val DARK_PAIRS: List<Pair<Long, Long>> = listOf(
        DARK_T0_BASE to DARK_T0_SECOND,
        DARK_T1_BASE to DARK_T1_SECOND,
        DARK_T2_BASE to DARK_T2_SECOND,
        DARK_T3_BASE to DARK_T3_SECOND,
    )
    private val BLACK_PAIRS: List<Pair<Long, Long>> = listOf(
        BLACK_T0_BASE to BLACK_T0_SECOND,
        BLACK_T1_BASE to BLACK_T1_SECOND,
        BLACK_T2_BASE to BLACK_T2_SECOND,
        BLACK_T3_BASE to BLACK_T3_SECOND,
    )

    /** 按 mode 选灰阶表，再按 seed 的稳定哈希在 4 档中选一档，返回底色与更暗一档的第二色。 */
    fun forSeed(mode: AppThemeMode, seed: String): Pair<Color, Color> {
        val pairs = when (mode) {
            AppThemeMode.LIGHT, AppThemeMode.SYSTEM -> LIGHT_PAIRS
            AppThemeMode.DARK -> DARK_PAIRS
            AppThemeMode.BLACK -> BLACK_PAIRS
        }
        val (base, second) = pairs[(seed.hashCode() and Int.MAX_VALUE) % pairs.size]
        return Color(base) to Color(second)
    }
}

object MediaOverlayTokens {
    /** 视频播放画面底：全主题固定纯黑，避免非视频主题底色透出。 */
    val VideoBackground = Color.Black

    /**
     * 媒体遮罩纯黑半透明档位：播放器顶栏/底栏呼出态遮罩以 scrim（60% 黑）为边缘起点渐变归零，
     * 弱化整幅画面用 scrimSoft，角标与浅层压暗用 scrim，
     * 锁定浮层、提示胶囊与终态遮罩用 scrimStrong，全屏锁定与加重遮罩用 scrimDense。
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

    /**
     * 媒体卡片封面进度条轨道：中性浅灰，配合 1dp scrimStrong 深色衬底，
     * 在浅色与深色占位封面上均保持 ≥3:1 边界，已播段由主题 accent 承载。
     */
    val CardProgressTrack = Color(CARD_PROGRESS_TRACK_COLOR)

    /**
     * 播放器常驻细进度条轨道：38% 白，在纯黑 letterbox 与 #0F0E0D 暗画面上均 ≥3:1；
     * 已播填充为纯白，展开后过渡到 ScrubTrack。
     */
    val ProgressCollapsedTrack = Color.White.copy(alpha = 0.38f)

    /**
     * 播放器常驻细进度条缓冲段：72% 白，叠在未播轨道上同步提亮，与纯白已播段保持层级可辨。
     */
    val ProgressCollapsedBuffered = Color.White.copy(alpha = 0.72f)

    /**
     * 播放器常驻细进度条深色衬底：不透明暖黑，铺在 2dp 细条与两端端点圆点下方并外扩 1dp 作为描边。
     * 在纯白与高亮画面上为未播轨道 / 缓冲段 / 已播段提供 ≥3:1 的局部深底；
     * 在纯黑与 #0F0E0D 暗画面上几乎不可见，既有对比度不回退。
     */
    val ProgressCollapsedBacking = Color(0xFF14120F)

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
     * 对比约 3.65:1；与 HudFill 纯白对比约 3.21:1，三档模式通用。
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
     * 视频顶栏遮罩色标（位置 0..1 → alpha）：呼出态顶部线性渐变，贴顶 scrimStrong（78% 黑），
     * 中点回落到 scrim（60% 黑）后向下归零；高度 144dp，保证亮画面上退出全屏图标保持 ≥3:1。
     */
    val TopBarScrimStops: List<Pair<Float, Float>> = listOf(
        0f to scrimStrong.alpha,
        TOP_BAR_SCRIM_MIDPOINT to scrim.alpha,
        1f to 0f,
    )

    /**
     * 视频底部控制栏遮罩色标（位置 0..1 → alpha）：呼出态底部一条分段线性渐变遮罩，上沿归零，
     * 45% 高度到 scrim（60% 黑），贴底加到 scrimDense（88% 黑）；高度 112dp 由 PlayerChromeLayout 限制在 96–120dp。
     * 纯白帧上底栏工具区（距底 24–72dp）内 overlayText 88% 白图标对比最低约 3.23:1，保证 ≥3:1。
     */
    val BottomBarScrimStops: List<Pair<Float, Float>> = listOf(
        0f to 0f,
        BOTTOM_BAR_SCRIM_MIDPOINT to scrim.alpha,
        1f to scrimDense.alpha,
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

private const val CARD_PROGRESS_TRACK_COLOR: Long = 0xFFD0D0D0
private const val TOP_BAR_SCRIM_MIDPOINT: Float = 0.5f
private const val BOTTOM_BAR_SCRIM_MIDPOINT: Float = 0.45f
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

/** 错误容器底色：legacy 重指向 dangerSoft（danger 三模式 12% 叠 surface，与 toColorScheme.errorContainer 同源）。 */
val AppColors.errorContainerColor: Color
    get() = error.copy(alpha = if (isLight) LEGACY_DANGER_SOFT_LIGHT_ALPHA else LEGACY_DANGER_SOFT_DARK_ALPHA).compositeOver(surface)

private const val LEGACY_DANGER_SOFT_LIGHT_ALPHA = 0.12f
private const val LEGACY_DANGER_SOFT_DARK_ALPHA = 0.12f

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

val LocalAppColors = staticCompositionLocalOf {
    appDesignPalette(AppThemeMode.LIGHT, AppAccentId.AMBER).toLegacyAppColors(isLight = true)
}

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

/** 以指定 alpha 覆盖前景色透明度，供遮罩标题与进度条端点按状态调节不透明度。 */
fun Color.withOverlayAlpha(alpha: Float): Color = copy(alpha = alpha)
