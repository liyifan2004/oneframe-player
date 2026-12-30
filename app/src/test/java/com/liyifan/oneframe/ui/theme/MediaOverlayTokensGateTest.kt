/*
[INPUT]: 依赖 JUnit 4、java.io.File、test/testing.KotlinSourceScanner、androidx.compose.ui.graphics.Color 与 ui.theme.MediaOverlayTokens；读取 ui/theme/Color.kt 与 app/src 下全部 Kotlin 源码
[OUTPUT]: 导出 MediaOverlayTokensGateTest（MediaOverlayTokens 每个 token 在 Color.kt 外至少被引用一次、纯黑遮罩只允许 scrimSoft 40%/scrim 60%/scrimStrong 78%/scrimDense 88% 四档并覆盖播放器呼出态 60% 边缘渐变、白色半透明文字叠层只允许 overlayTextSoft 64%/overlayText 88% 两档、渐变遮罩色标只引用四档 alpha、AbLoopHighlight 35% 白属性、共享按压覆盖层叠在遮罩最坏合成底后纯白一级/次级图标文字对比度 ≥4.5:1、全部遮罩文字与次级图标最坏合成底对比度门禁，4 个用例）
[POS]: test/ui/theme 的媒体遮罩 token 门禁。防止 Color.kt 声明后无人引用的孤立 token，锁定四档黑遮罩与两档白色叠层的收敛边界，并锁定遮罩文字 ≥4.5:1、次级图标 ≥3:1 的对比度下限。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import androidx.compose.ui.graphics.Color
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.pow

class MediaOverlayTokensGateTest {
    private val pendingPlayerIntegrationTokens = emptySet<String>()

    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }
    private val srcDir: File by lazy { mainJavaDir.parentFile.parentFile }

    @Test
    fun every_media_overlay_token_is_referenced_outside_color_kt() {
        val colorFile = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/theme/Color.kt" }
        val source = colorFile.readText(Charsets.UTF_8)
        val objectStart = source.indexOf("object MediaOverlayTokens {")
        assertTrue("Color.kt 必须声明 MediaOverlayTokens", objectStart >= 0)
        val objectEnd = source.indexOf("\n}", objectStart)
        assertTrue("MediaOverlayTokens 定义必须闭合", objectEnd > objectStart)
        val body = source.substring(objectStart, objectEnd)
        val tokens = Regex("""\b(?:val|const val)\s+(\w+)\s*(?::[^=\n]+)?=""")
            .findAll(body)
            .map { it.groupValues[1] }
            .toList()
        assertTrue("MediaOverlayTokens 应声明多个 token，实际 ${tokens.size}", tokens.size >= 20)

        val candidateSources = srcDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" && it.absolutePath != colorFile.absolutePath }
            .map { KotlinSourceScanner.maskNonCode(it.readText(Charsets.UTF_8)) }
            .toList()
        val orphans = tokens.filter { token ->
            if (token in pendingPlayerIntegrationTokens) return@filter false
            val reference = Regex("""\bMediaOverlayTokens\.${Regex.escape(token)}\b""")
            candidateSources.none { reference.containsMatchIn(it) }
        }
        assertTrue(
            "MediaOverlayTokens 存在在 Color.kt 之外零引用的孤立 token：${orphans.joinToString()}",
            orphans.isEmpty(),
        )
    }

    @Test
    fun black_scrims_only_expose_four_semantic_tiers() {
        val colorFile = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/theme/Color.kt" }
        val source = colorFile.readText(Charsets.UTF_8)
        val objectStart = source.indexOf("object MediaOverlayTokens {")
        val objectEnd = source.indexOf("\n}", objectStart)
        val body = source.substring(objectStart, objectEnd)
        val blackScrims = Regex(
            """\bval\s+(\w+)\s*=\s*Color\.Black\.copy\(\s*alpha\s*=\s*([0-9.]+)f\s*\)""",
        ).findAll(body).associate { match -> match.groupValues[1] to match.groupValues[2].toFloat() }
        assertTrue(
            "纯黑遮罩只允许四档语义 token，实际：$blackScrims",
            blackScrims == mapOf(
                "scrimSoft" to 0.40f,
                "scrim" to 0.60f,
                "scrimStrong" to 0.78f,
                "scrimDense" to 0.88f,
            ),
        )
        val whiteOverlays = Regex(
            """\bval\s+(overlayText\w*)\s*=\s*Color\.White\.copy\(\s*alpha\s*=\s*([0-9.]+)f\s*\)""",
        ).findAll(body).associate { match -> match.groupValues[1] to match.groupValues[2].toFloat() }
        assertTrue(
            "白色半透明文字叠层只允许 overlayTextSoft 64% 与 overlayText 88%，实际：$whiteOverlays",
            whiteOverlays == mapOf("overlayTextSoft" to 0.64f, "overlayText" to 0.88f),
        )
        val scrimTierAlphas = setOf(0.40f, 0.60f, 0.78f, 0.88f)
        val heroAndEdgeStops = mapOf(
            "HeroScrimStops" to MediaOverlayTokens.HeroScrimStops,
            "TopBarScrimStops" to MediaOverlayTokens.TopBarScrimStops,
            "BottomBarScrimStops" to MediaOverlayTokens.BottomBarScrimStops,
        )
        heroAndEdgeStops.forEach { (name, stops) ->
            stops.forEach { (_, alpha) ->
                assertTrue(
                    "$name 的遮罩 alpha $alpha 必须为 0 或四档之一",
                    alpha == 0f || scrimTierAlphas.any { tier -> kotlin.math.abs(alpha - tier) < 0.002f },
                )
            }
        }
        assertTrue(
            "播放器底栏呼出态遮罩中段使用 scrim（60% 黑）、贴底加强到 scrimDense（88% 黑）且不超过该档",
            MediaOverlayTokens.BottomBarScrimStops.let { stops ->
                stops.all { it.second <= MediaOverlayTokens.scrimDense.alpha + 0.002f } &&
                    stops.any { kotlin.math.abs(it.second - MediaOverlayTokens.scrim.alpha) < 0.002f } &&
                    stops.last().second == MediaOverlayTokens.scrimDense.alpha
            },
        )
        assertTrue(
            "播放器顶栏呼出态遮罩自 scrimStrong（78% 黑）起并回落至 scrim 边缘档",
            MediaOverlayTokens.TopBarScrimStops.let { stops ->
                stops.all { it.second <= MediaOverlayTokens.scrimStrong.alpha + 0.002f } &&
                    stops.any { kotlin.math.abs(it.second - MediaOverlayTokens.scrimStrong.alpha) < 0.002f } &&
                    stops.any { kotlin.math.abs(it.second - MediaOverlayTokens.scrim.alpha) < 0.002f }
            },
        )
    }

    @Test
    fun overlay_tokens_meet_contrast_floor() {
        val bottomBarWorstBackdrop = blackScrimOver(
            Color.White,
            MediaOverlayTokens.scrimStrong.alpha,
        )

        assertTrue(MediaOverlayTokens.OverlayTextPrimary.alpha >= 0.99f)
        assertTrue(MediaOverlayTokens.scrimSoft.alpha < MediaOverlayTokens.scrim.alpha)
        assertTrue(MediaOverlayTokens.scrim.alpha < MediaOverlayTokens.scrimStrong.alpha)
        assertTrue(MediaOverlayTokens.scrimStrong.alpha < MediaOverlayTokens.scrimDense.alpha)
        assertTrue(MediaOverlayTokens.overlayText.alpha > MediaOverlayTokens.overlayTextSoft.alpha)
        assertTrue(MediaOverlayTokens.AbLoopHighlight.alpha in 0.30f..0.40f)
        assertTrue(
            "AbLoopHighlight 必须是纯白半透明高亮",
            MediaOverlayTokens.AbLoopHighlight.red == 1f &&
                MediaOverlayTokens.AbLoopHighlight.green == 1f &&
                MediaOverlayTokens.AbLoopHighlight.blue == 1f,
        )

        val softComposite = alphaOver(MediaOverlayTokens.overlayTextSoft, bottomBarWorstBackdrop)
        val textComposite = alphaOver(MediaOverlayTokens.overlayText, bottomBarWorstBackdrop)
        assertTrue(
            "overlayTextSoft 在最低 78% 黑底栏遮罩 + 纯白画面合成底上对比度必须 ≥4.5:1",
            contrast(softComposite, bottomBarWorstBackdrop) >= 4.5,
        )
        assertTrue(
            "overlayText 在最低 78% 黑底栏遮罩 + 纯白画面合成底上对比度必须 ≥4.5:1",
            contrast(textComposite, bottomBarWorstBackdrop) >= 4.5,
        )

        val scrimBackdrop = blackScrimOver(Color.White, MediaOverlayTokens.scrim.alpha)
        val overlayTextOnScrim = alphaOver(MediaOverlayTokens.overlayText, scrimBackdrop)
        assertTrue(
            "overlayText 在 60% 黑遮罩 + 纯白画面合成底上对比度必须 ≥4.5:1",
            contrast(overlayTextOnScrim, scrimBackdrop) >= 4.5,
        )

        val secondaryBackdrop = blackScrimOver(Color.White, MediaOverlayTokens.scrim.alpha)
        val iconComposite = alphaOver(MediaOverlayTokens.overlayText, secondaryBackdrop)
        assertTrue(
            "overlayText 在 60% 黑遮罩 + 纯白画面合成底上作为次级图标对比度必须 ≥3:1",
            contrast(iconComposite, secondaryBackdrop) >= 3.0,
        )

        listOf(
            "scrim" to MediaOverlayTokens.scrim,
            "scrimStrong" to MediaOverlayTokens.scrimStrong,
            "scrimDense" to MediaOverlayTokens.scrimDense,
        ).forEach { (name, scrim) ->
            val backdrop = blackScrimOver(Color.White, scrim.alpha)
            assertTrue(
                "$name 上 OverlayTextPrimary 对比度必须 ≥4.5:1",
                contrast(MediaOverlayTokens.OverlayTextPrimary, backdrop) >= 4.5,
            )
        }
        assertTrue(
            "scrimSoft 必须是纯黑半透明弱化遮罩",
            MediaOverlayTokens.scrimSoft.red == 0f &&
                MediaOverlayTokens.scrimSoft.green == 0f &&
                MediaOverlayTokens.scrimSoft.blue == 0f &&
                MediaOverlayTokens.scrimSoft.alpha < 1f,
        )
    }

    @Test
    fun media_overlay_press_layer_keeps_text_contrast_floor() {
        val scrimBackdrop = blackScrimOver(Color.White, MediaOverlayTokens.scrimStrong.alpha)
        val accents = listOf(AppAccentId.AMBER, AppAccentId.MOSS, AppAccentId.BERRY).flatMap { accent ->
            listOf(AppThemeMode.LIGHT, AppThemeMode.DARK).map { mode ->
                appDesignPalette(mode = mode, accent = accent, systemDark = mode == AppThemeMode.DARK).accent
            }
        }
        accents.forEach { accent ->
            val pressedBackdrop = alphaOver(
                accent.copy(alpha = AppFocusDefaults.PressAccentAlpha),
                alphaOver(
                    Color.White.copy(alpha = AppFocusDefaults.PressOnAccentAlpha),
                    scrimBackdrop,
                ),
            )
            assertTrue(
                "共享按压覆盖层叠在 scrimStrong 最坏合成底上不得变回近黑实块",
                relativeLuminance(pressedBackdrop) >= 0.06,
            )
            listOf(
                "OverlayTextPrimary" to MediaOverlayTokens.OverlayTextPrimary,
                "overlayText" to MediaOverlayTokens.overlayText,
            ).forEach { (name, foreground) ->
                assertTrue(
                    "$name 在共享按压覆盖层 + 纯白画面最坏合成底上对比度必须 ≥4.5:1",
                    contrast(foreground, pressedBackdrop) >= 4.5,
                )
            }
        }
    }

    private fun alphaOver(foreground: Color, background: Color): Color {
        val alpha = foreground.alpha
        return Color(
            red = foreground.red * alpha + background.red * (1f - alpha),
            green = foreground.green * alpha + background.green * (1f - alpha),
            blue = foreground.blue * alpha + background.blue * (1f - alpha),
            alpha = 1f,
        )
    }

    private fun blackScrimOver(base: Color, alpha: Float): Color = alphaOver(
        Color(red = 0f, green = 0f, blue = 0f, alpha = alpha),
        base,
    )

    private fun relativeLuminance(color: Color): Double {
        fun channel(value: Float): Double {
            val linear = value.toDouble()
            return if (linear <= 0.04045) linear / 12.92 else ((linear + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
    }

    private fun contrast(first: Color, second: Color): Double {
        val firstLuminance = relativeLuminance(first)
        val secondLuminance = relativeLuminance(second)
        return (maxOf(firstLuminance, secondLuminance) + 0.05) /
            (minOf(firstLuminance, secondLuminance) + 0.05)
    }
}
