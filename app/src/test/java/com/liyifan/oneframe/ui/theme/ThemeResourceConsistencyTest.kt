/*
[INPUT]: 依赖 JUnit 4 与 java.io.File；读取 AppThemeId、ui.theme（toPalette、isLight）、AndroidManifest.xml 与 app/src/main/res 下各 values 目录 themes.xml、values/colors.xml、mipmap-anydpi-v26/v33 图标资源
[OUTPUT]: 导出 ThemeResourceConsistencyTest（九套主题在 values / values-v27 / values-v31 的样式定义、导航栏明暗与启动色/强调色资源存在性断言、应用级图标与九套 Splash 启动图标必须为黑框白芯资源断言、纯黑主题启动与导航栏不回退浅色断言、API 26–30 挂件中性进度 drawable 对新色板表面与填充 ≥3:1 断言、系统表面通知/磁贴/小组件图标共用 24dp/2dp 圆角描边规范断言）
[POS]: ui/theme 的 Android 资源一致性单元测试门禁。启动画面与系统栏资源样式在本阶段保持旧值不动，本测试只锁定结构与导航栏明暗（与新模式映射的 isLight 4 浅 5 深一致）以及挂件中性进度对比度，不再断言资源色值等于新色板字面值。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import androidx.compose.ui.graphics.Color
import com.liyifan.oneframe.domain.AppThemeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.pow

class ThemeResourceConsistencyTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile

    private fun resolveResDir(): File {
        val candidates = buildList {
            add(File(workingDir, "app/src/main/res"))
            add(File(workingDir, "src/main/res"))
            var cursor: File? = workingDir
            while (cursor != null) {
                add(File(cursor, "app/src/main/res"))
                add(File(cursor, "src/main/res"))
                cursor = cursor.parentFile
            }
        }.distinct()
        return candidates.firstOrNull { it.isDirectory } ?: throw AssertionError(
            "找不到 Android 资源目录。当前工作目录：${workingDir.absolutePath}",
        )
    }

    private fun styleSuffix(themeId: AppThemeId): String = when (themeId) {
        AppThemeId.ZINC_LIGHT -> "ZincLight"
        AppThemeId.ZINC_DARK -> "ZincDark"
        AppThemeId.PAPER_CINNABAR -> "PaperCinnabar"
        AppThemeId.INK_GILT -> "InkGilt"
        AppThemeId.PINE_PERSIMMON -> "PinePersimmon"
        AppThemeId.MOON_BAMBOO -> "MoonBamboo"
        AppThemeId.ROSE_PLUM -> "RosePlum"
        AppThemeId.NIGHT_BERRY -> "NightBerry"
        AppThemeId.AMOLED_BLACK -> "AmoledBlack"
    }

    private fun styleBody(xml: String, styleName: String): String? {
        val pattern = Regex(
            """<style\s+name="${Regex.escape(styleName)}"[^>]*>(.*?)</style>""",
            RegexOption.DOT_MATCHES_ALL,
        )
        return pattern.find(xml)?.groupValues?.get(1)
    }

    private fun parseColors(xml: String): Map<String, Color> {
        val pattern = Regex("""<color\s+name="([^"]+)">(#?[0-9A-Fa-f]+)</color>""")
        return pattern.findAll(xml).associate { match ->
            val name = match.groupValues[1]
            val raw = match.groupValues[2].removePrefix("#")
            val argb = when (raw.length) {
                6 -> "FF$raw"
                8 -> raw
                else -> throw AssertionError("无法解析颜色资源 $name=$raw")
            }
            name to Color(argb.toLong(16))
        }
    }

    private fun readResFile(path: String): String {
        val file = File(resolveResDir(), path)
        assertTrue("资源文件不存在：${file.absolutePath}", file.isFile)
        return file.readText(Charsets.UTF_8)
    }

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

    @Test
    fun every_theme_has_base_splash_style_and_color_resources() {
        val themesXml = readResFile("values/themes.xml")
        val colors = parseColors(readResFile("values/colors.xml"))
        AppThemeId.entries.forEach { themeId ->
            val suffix = styleSuffix(themeId)
            val baseStyle = styleBody(themesXml, "Theme.OneFrame.$suffix")
            assertNotNull("values/themes.xml 缺少 Theme.OneFrame.$suffix", baseStyle)
            val splashStyle = styleBody(themesXml, "Theme.OneFrame.Splash.$suffix")
            assertNotNull("values/themes.xml 缺少 Theme.OneFrame.Splash.$suffix", splashStyle)
            assertTrue(
                "Theme.OneFrame.Splash.$suffix 的 postSplashScreenTheme 未指向 Theme.OneFrame.$suffix",
                splashStyle!!.contains("postSplashScreenTheme\">@style/Theme.OneFrame.$suffix<"),
            )
            assertNotNull("values/colors.xml 缺少 startup_${themeId.storageKey}", colors["startup_${themeId.storageKey}"])
            assertNotNull("values/colors.xml 缺少 theme_accent_${themeId.storageKey}", colors["theme_accent_${themeId.storageKey}"])
        }
        assertNotNull("values/colors.xml 缺少 startup_amoled_black", colors["startup_amoled_black"])
    }

    @Test
    fun every_theme_style_is_overridden_in_values_v27_and_v31() {
        val themesV27 = readResFile("values-v27/themes.xml")
        val themesV31 = readResFile("values-v31/themes.xml")
        AppThemeId.entries.forEach { themeId ->
            val suffix = styleSuffix(themeId)
            val palette = themeId.toPalette()
            val key = themeId.storageKey
            val lightNavBar = palette.isLight.toString()
            val styleName = "Theme.OneFrame.$suffix"

            val bodyV27 = styleBody(themesV27, styleName)
            assertNotNull("values-v27/themes.xml 缺少 $styleName", bodyV27)
            assertTrue(
                "values-v27 $styleName windowBackground 必须指向 @color/startup_$key",
                bodyV27!!.contains("android:windowBackground\">@color/startup_$key<"),
            )
            assertTrue(
                "values-v27 $styleName windowLightNavigationBar 必须为 $lightNavBar",
                bodyV27.contains("android:windowLightNavigationBar\">$lightNavBar<"),
            )
            assertTrue(
                "values-v27 $styleName colorEdgeEffect 必须指向 @color/theme_accent_$key",
                bodyV27.contains("android:colorEdgeEffect\">@color/theme_accent_$key<"),
            )

            val bodyV31 = styleBody(themesV31, styleName)
            assertNotNull("values-v31/themes.xml 缺少 $styleName", bodyV31)
            assertTrue(
                "values-v31 $styleName windowBackground 必须指向 @color/startup_$key",
                bodyV31!!.contains("android:windowBackground\">@color/startup_$key<"),
            )
            assertTrue(
                "values-v31 $styleName windowSplashScreenBackground 必须指向 @color/startup_$key",
                bodyV31.contains("android:windowSplashScreenBackground\">@color/startup_$key<"),
            )
            assertTrue(
                "values-v31 $styleName windowLightNavigationBar 必须为 $lightNavBar",
                bodyV31.contains("android:windowLightNavigationBar\">$lightNavBar<"),
            )
            assertTrue(
                "values-v31 $styleName colorEdgeEffect 必须指向 @color/theme_accent_$key",
                bodyV31.contains("android:colorEdgeEffect\">@color/theme_accent_$key<"),
            )
        }
    }

    @Test
    fun default_launcher_icon_and_splash_styles_use_black_frame_asset() {
        val resDir = resolveResDir()
        val manifestFile = File(resDir.parentFile, "AndroidManifest.xml")
        assertTrue("找不到 AndroidManifest.xml：${manifestFile.absolutePath}", manifestFile.isFile)
        val manifest = manifestFile.readText(Charsets.UTF_8)
        val applicationTag = Regex("""<application\b[^>]*>""", RegexOption.DOT_MATCHES_ALL)
            .find(manifest)?.value ?: throw AssertionError("AndroidManifest 缺少 <application>")
        assertTrue(
            "application android:icon 必须指向黑框白芯图标",
            applicationTag.contains("android:icon=\"@mipmap/ic_launcher_black_frame\""),
        )
        assertTrue(
            "application android:roundIcon 必须指向黑框白芯图标",
            applicationTag.contains("android:roundIcon=\"@mipmap/ic_launcher_black_frame_round\""),
        )
        val themesXml = readResFile("values/themes.xml")
        AppThemeId.entries.forEach { themeId ->
            val suffix = styleSuffix(themeId)
            val splashStyle = styleBody(themesXml, "Theme.OneFrame.Splash.$suffix")
            assertNotNull("values/themes.xml 缺少 Theme.OneFrame.Splash.$suffix", splashStyle)
            assertTrue(
                "Theme.OneFrame.Splash.$suffix 的 windowSplashScreenAnimatedIcon 必须使用黑框白芯前景",
                splashStyle!!.contains("windowSplashScreenAnimatedIcon\">@drawable/ic_launcher_foreground_black_frame<"),
            )
            assertTrue(
                "Theme.OneFrame.Splash.$suffix 不得引用旧浅色前景",
                !splashStyle.contains("@drawable/ic_launcher_foreground<"),
            )
        }
        val baseV31 = styleBody(readResFile("values-v31/themes.xml"), "Theme.OneFrame")
        assertNotNull("values-v31/themes.xml 缺少 Theme.OneFrame", baseV31)
        assertTrue(
            "values-v31 Theme.OneFrame 的 android:windowSplashScreenAnimatedIcon 必须使用黑框白芯前景",
            baseV31!!.contains("android:windowSplashScreenAnimatedIcon\">@drawable/ic_launcher_foreground_black_frame<"),
        )
        assertTrue(
            "ic_launcher_foreground_black_frame 资源必须存在",
            File(resDir, "drawable-nodpi/ic_launcher_foreground_black_frame.png").isFile,
        )
    }

    @Test
    fun amoled_black_startup_and_navigation_bar_never_fall_back_to_light() {
        val themesV27 = readResFile("values-v27/themes.xml")
        val themesV31 = readResFile("values-v31/themes.xml")
        val bodyV27 = styleBody(themesV27, "Theme.OneFrame.AmoledBlack")
        val bodyV31 = styleBody(themesV31, "Theme.OneFrame.AmoledBlack")
        assertNotNull("values-v27 缺少纯黑 OLED 主题", bodyV27)
        assertNotNull("values-v31 缺少纯黑 OLED 主题", bodyV31)
        assertTrue(
            "API 27+ 纯黑 OLED 必须关闭浅色导航栏",
            bodyV27!!.contains("android:windowLightNavigationBar\">false<"),
        )
        assertTrue(
            "API 31+ 纯黑 OLED 启动画面必须使用纯黑背景",
            bodyV31!!.contains("android:windowSplashScreenBackground\">@color/startup_amoled_black<"),
        )
    }

    @Test
    fun widget_neutral_progress_drawable_contrasts_with_all_theme_surfaces() {
        val colors = parseColors(readResFile("values/widget_colors.xml"))
        val neutralTrack = colors["widget_progress_neutral_track"]
        val neutralFill = colors["widget_progress_neutral_fill"]
        assertNotNull("values/widget_colors.xml 缺少 widget_progress_neutral_track", neutralTrack)
        assertNotNull("values/widget_colors.xml 缺少 widget_progress_neutral_fill", neutralFill)
        val drawable = readResFile("drawable/widget_progress_drawable.xml")
        assertTrue(
            "widget_progress_drawable 必须引用 widget_progress_neutral_track",
            drawable.contains("@color/widget_progress_neutral_track"),
        )
        assertTrue(
            "widget_progress_drawable 必须引用 widget_progress_neutral_fill",
            drawable.contains("@color/widget_progress_neutral_fill"),
        )
        AppThemeId.entries.forEach { themeId ->
            val palette = themeId.toPalette()
            val trackRatio = contrast(neutralTrack!!, palette.surface)
            assertTrue(
                "${themeId.name} 挂件中性底轨对新色板表面对比 $trackRatio < 3",
                trackRatio >= 3.0,
            )
        }
        val fillRatio = contrast(neutralFill!!, neutralTrack!!)
        assertTrue("挂件中性填充对底轨对比 $fillRatio < 3", fillRatio >= 3.0)
        val layout = readResFile("layout/widget_continue_watching.xml")
        assertTrue(
            "widget_continue_watching.xml 进度条必须使用 widget_progress_drawable",
            layout.contains("@drawable/widget_progress_drawable"),
        )
        assertTrue(
            "widget_continue_watching.xml 不应保留随系统明暗变化的 progressTint 属性",
            !layout.contains("android:progressTint") &&
                !layout.contains("android:progressBackgroundTint"),
        )
    }

    @Test
    fun system_surface_icons_share_lucide_stroke_specification() {
        val expectedStrokeColors = mapOf(
            "drawable/ic_notification_oneframe.xml" to "@android:color/white",
            "drawable/ic_tile_playback.xml" to "@android:color/white",
            "drawable/ic_tile_play.xml" to "@android:color/white",
            "drawable/ic_tile_pause.xml" to "@android:color/white",
            "drawable/ic_widget_play.xml" to "@color/widget_progress",
            "drawable/ic_widget_pause.xml" to "@color/widget_progress",
        )
        expectedStrokeColors.forEach { (path, expectedStrokeColor) ->
            val xml = readResFile(path)
            assertTrue(
                "$path 必须使用 24dp 网格",
                xml.contains("android:width=\"24dp\"") &&
                    xml.contains("android:height=\"24dp\"") &&
                    xml.contains("android:viewportWidth=\"24\"") &&
                    xml.contains("android:viewportHeight=\"24\""),
            )
            assertTrue(
                "$path 必须使用 2dp 圆角描边（与 AppIcons 一致）",
                xml.contains("android:strokeWidth=\"2\"") &&
                    xml.contains("android:strokeLineCap=\"round\"") &&
                    xml.contains("android:strokeLineJoin=\"round\""),
            )
            assertTrue(
                "$path 描边色必须为 $expectedStrokeColor",
                xml.contains("android:strokeColor=\"$expectedStrokeColor\""),
            )
            assertFalse(
                "$path 不得使用实心填充",
                xml.contains("android:fillColor=\"#FFFFFFFF\"") ||
                    xml.contains("android:fillColor=\"@color/widget_progress\"") ||
                    xml.contains("android:fillType="),
            )
            assertFalse("$path 不得使用渐变或阴影", xml.contains("<gradient") || xml.contains("<layer"))
        }
        val pathData = Regex("android:pathData=\"([^\"]+)\"")
        fun singlePath(path: String): String {
            val matches = pathData.findAll(readResFile(path)).map { it.groupValues[1] }.toList()
            assertEquals("$path 应只包含一个路径", 1, matches.size)
            return matches.first()
        }
        assertEquals(
            "磁贴与小组件播放图标必须共享同一路径",
            singlePath("drawable/ic_tile_play.xml"),
            singlePath("drawable/ic_widget_play.xml"),
        )
        assertEquals(
            "磁贴与小组件暂停图标必须共享同一路径",
            singlePath("drawable/ic_tile_pause.xml"),
            singlePath("drawable/ic_widget_pause.xml"),
        )
        val notificationPaths = pathData.findAll(readResFile("drawable/ic_notification_oneframe.xml"))
            .map { it.groupValues[1] }
            .toList()
        val tilePlaybackPaths = pathData.findAll(readResFile("drawable/ic_tile_playback.xml"))
            .map { it.groupValues[1] }
            .toList()
        assertTrue(
            "通知小图标与磁贴应用标识必须共享同一组应用图形路径",
            notificationPaths == tilePlaybackPaths && notificationPaths.size == 2,
        )
        val notification = readResFile("drawable/ic_notification_oneframe.xml")
        assertFalse(
            "通知小图标必须为单色 alpha 友好矢量，不得引用颜色资源",
            notification.contains("@color/"),
        )
    }
}
