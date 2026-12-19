/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 app/src/main/java 下全部 Kotlin 源文件
[OUTPUT]: 导出 DesignSystemGateTest（硬编码颜色字面量仅允许在 ui/theme、图标尺寸必须引用 AppIconSize（含 requiredSize）、ui/theme 之外禁止任意裸 dp 字面量、禁止在 Color.kt 与 AppFocusIndication 动画白名单之外调用 copy(alpha = …) 派生色、动画时长/缓动/弹簧只允许引用 Motion.kt、Spacing 不得用于 width/height/size/offset 或算术表达式、禁止模糊/玻璃效果、顶部安全区必须使用 appTopSafeInsets、页面布局必须引用 AppLayout/AppList/AppSettingsLayout token、滑块与 AppLinearProgress 默认轨道必须引用 inactiveTrack、设计系统预览必须覆盖底部弹层样张/播放器控制层焦点态/高对比度与 Phone/Foldable/Tablet/Desktop 多形态预览并保持 @Preview 声明格式且首页复用真实列数/HomeNavigationRail、设置概览复用真实分组/摘要/搜索框、Settings/Search/Tags/Import/History/Favorites/Player 页面级 @Preview 至少三个代表态且使用 OneFrameTheme 的源码扫描门禁）
[POS]: test/ui/theme 的设计系统形式化约束门禁。经 KotlinSourceScanner 词法遮蔽注释与字符串后扫描，防止新代码在主题外写死颜色、裸 dp 尺寸、局部 copy(alpha) 派生色或继续散落 tween 数字与 CubicBezierEasing 曲线，并锁定预览画廊覆盖弹层、播放器焦点、高对比模式与多形态因子，同时保证多形态预览与真实列数策略、导航侧栏及设置概览分组摘要同构，并锁定 Settings/Search/Tags/Import/History/Favorites/Player 页面级 @Preview 代表态覆盖。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DesignSystemGateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun kotlinSources(): List<File> = KotlinSourceScanner.kotlinSources(mainJavaDir)

    private fun relativePath(file: File): String = KotlinSourceScanner.relativePath(file, mainJavaDir)

    private fun codeOnly(file: File): String = KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))

    @Test
    fun hardcoded_color_literals_only_allowed_in_theme_package() {
        val colorLiteral = Regex("""Color\(\s*0x[0-9A-Fa-f_]+\s*\)""", RegexOption.IGNORE_CASE)
        val violations = kotlinSources().flatMap { file ->
            val path = relativePath(file)
            if (path.startsWith("ui/theme/")) return@flatMap emptyList()
            codeOnly(file).lineSequence().mapIndexedNotNull { index, line ->
                if (colorLiteral.containsMatchIn(line)) "$path:${index + 1}: ${line.trim()}" else null
            }.toList()
        }
        assertTrue(
            "ui/theme 之外出现硬编码颜色字面量，请迁入 Color.kt：\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun animation_durations_and_easing_only_use_motion_tokens() {
        val numericTween = Regex("""\btween\(\s*(?:durationMillis\s*=\s*)?\d""")
        val easingCurve = Regex("""CubicBezierEasing\(""")
        val rawSpring = Regex("""\bspring\(""")
        val violations = kotlinSources().flatMap { file ->
            val path = relativePath(file)
            if (path == "ui/theme/Motion.kt") return@flatMap emptyList()
            codeOnly(file).lineSequence().mapIndexedNotNull { index, line ->
                if (numericTween.containsMatchIn(line) || easingCurve.containsMatchIn(line) || rawSpring.containsMatchIn(line)) {
                    "$path:${index + 1}: ${line.trim()}"
                } else {
                    null
                }
            }.toList()
        }
        assertTrue(
            "动画规格出现数字时长、自定义缓动或裸弹簧，请引用 MotionDuration / MotionEasing / MotionSpring：\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun derived_colors_must_be_declared_in_color_kt() {
        val copyAlpha = Regex("""\.copy\(\s*alpha\s*=""")
        val allowed = setOf(
            "ui/theme/Color.kt",
            "ui/theme/AppFocusIndication.kt",
        )
        val violations = kotlinSources().flatMap { file ->
            val path = relativePath(file)
            if (path in allowed) return@flatMap emptyList()
            codeOnly(file).lineSequence().mapIndexedNotNull { index, line ->
                if (copyAlpha.containsMatchIn(line)) "$path:${index + 1}: ${line.trim()}" else null
            }.toList()
        }
        assertTrue(
            "出现就地 copy(alpha = …) 派生色，请迁入 ui/theme/Color.kt 语义 token（白名单仅 Color.kt 本身与 AppFocusIndication 按压/焦点动画）：\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun icon_sizes_use_app_icon_size_tokens() {
        val rawIconSize = Regex("""Modifier\.(?:size|requiredSize)\((12|14|16|18|20|22|24|28|32|36|44)\.dp\)""")
        val violations = kotlinSources().flatMap { file ->
            val path = relativePath(file)
            if (path.startsWith("ui/theme/")) return@flatMap emptyList()
            codeOnly(file).lineSequence().mapIndexedNotNull { index, line ->
                if (rawIconSize.containsMatchIn(line)) "$path:${index + 1}: ${line.trim()}" else null
            }.toList()
        }
        assertTrue(
            "发现未使用 AppIconSize 的图标尺寸字面量：\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun raw_dp_literals_only_allowed_in_theme_package() {
        val rawDp = Regex("""(?<![\w.])\d+(?:\.\d+)?\.dp\b""")
        val violations = kotlinSources().flatMap { file ->
            val path = relativePath(file)
            if (path.startsWith("ui/theme/")) return@flatMap emptyList()
            codeOnly(file).lineSequence().mapIndexedNotNull { index, line ->
                if (rawDp.containsMatchIn(line)) "$path:${index + 1}: ${line.trim()}" else null
            }.toList()
        }
        assertTrue(
            "ui/theme 之外出现裸 dp 字面量，请引用 AppComponentTokens / AppSpacing / Spacing / AppLayout / AppList / AppCard / AppHomeLayout / AppIconSize 等语义 token：\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun no_blur_or_glass_effects_in_ui() {
        val forbidden = Regex("""\.blur\s*\(|RenderEffect|BlurEffect|glassmorphism""", RegexOption.IGNORE_CASE)
        val violations = kotlinSources().flatMap { file ->
            val path = relativePath(file)
            val content = codeOnly(file)
            content.lineSequence().mapIndexedNotNull { index, line ->
                if (forbidden.containsMatchIn(line)) "$path:${index + 1}: ${line.trim()}" else null
            }.toList()
        }
        assertTrue(
            "发现禁用模糊/玻璃效果：\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun top_insets_use_app_top_safe_insets() {
        val rawTopInset = Regex("""statusBarsPadding\s*\(|WindowInsets\.statusBars\b""")
        val violations = kotlinSources().flatMap { file ->
            val path = relativePath(file)
            if (!path.startsWith("ui/") || path == "ui/components/AppWindowInsets.kt") return@flatMap emptyList()
            val content = codeOnly(file)
            content.lineSequence().mapIndexedNotNull { index, line ->
                if (rawTopInset.containsMatchIn(line)) "$path:${index + 1}: ${line.trim()}" else null
            }.toList()
        }
        assertTrue(
            "ui/ 下顶部安全区必须统一引用 appTopSafeInsets()（忽略系统栏显隐并包含开孔），禁止裸用 statusBars：\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
        val topBar = kotlinSources().first { relativePath(it) == "ui/components/AppTopBar.kt" }
        assertTrue(
            "AppTopBar 必须显式使用 appTopSafeInsets()",
            KotlinSourceScanner.stripComments(topBar.readText(Charsets.UTF_8)).contains("appTopSafeInsets()"),
        )
    }

    @Test
    fun page_layout_tokens_are_used_for_shared_row_and_inset_specs() {
        val uiSources = kotlinSources().filter { relativePath(it).startsWith("ui/") }
        val rawRowDims = Regex("""\.(width|height)\((112|64)\.dp\)""")
        val insetSubtraction = Regex("""screenHorizontal\s*-""")
        val violations = uiSources.flatMap { file ->
            val path = relativePath(file)
            val content = codeOnly(file)
            content.lineSequence().mapIndexedNotNull { index, line ->
                if (rawRowDims.containsMatchIn(line) || insetSubtraction.containsMatchIn(line)) {
                    "$path:${index + 1}: ${line.trim()}"
                } else {
                    null
                }
            }.toList()
        }
        assertTrue(
            "页面布局出现散落尺寸或边距减法，请引用 AppList/AppLayout 语义 token：\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
        val settingsScreen = kotlinSources().first { relativePath(it) == "ui/settings/SettingsScreen.kt" }
        val settingsOverviewPage = kotlinSources()
            .first { relativePath(it) == "ui/settings/SettingsOverviewPage.kt" }
        val settingsSource = KotlinSourceScanner.stripComments(
            settingsScreen.readText(Charsets.UTF_8) + "\n" + settingsOverviewPage.readText(Charsets.UTF_8),
        )
        assertTrue(
            "设置页一级菜单必须引用 AppSettingsLayout 与 AppLayout token",
            settingsSource.contains("AppSettingsLayout.menuRowMinHeight") &&
                settingsSource.contains("AppSettingsLayout.menuRowPaddingHorizontal") &&
                settingsSource.contains("AppLayout.topBarDividerGap"),
        )
    }

    @Test
    fun main_source_directory_is_scanned() {
        assertTrue("主源码目录应包含 ui/theme/Motion.kt", kotlinSources().any { relativePath(it) == "ui/theme/Motion.kt" })
    }

    private fun spacingDimensionViolations(path: String, code: String, spacingRef: Regex): List<String> {
        val dimensionCalls = listOf(
            "width",
            "height",
            "size",
            "requiredSize",
            "widthIn",
            "heightIn",
            "sizeIn",
            "offset",
            "absoluteOffset",
        )
        val spacerRanges = KotlinSourceScanner.callBlocks(code, "Spacer").map {
            it.start until (it.start + it.text.length)
        }
        val violations = mutableListOf<String>()
        dimensionCalls.forEach { name ->
            KotlinSourceScanner.callBlocks(code, name).forEach { block ->
                val insideSpacer = spacerRanges.any { block.start in it }
                if (!insideSpacer && spacingRef.containsMatchIn(block.text)) {
                    val line = KotlinSourceScanner.lineOf(code, block.start)
                    violations += "$path:$line: ${block.text.lineSequence().first().trim()}"
                }
            }
        }
        return violations
    }

    private fun spacingRegexViolations(path: String, code: String, pattern: Regex): List<String> = pattern.findAll(code)
        .map { match ->
            val line = KotlinSourceScanner.lineOf(code, match.range.first)
            "$path:$line: ${code.lineSequence().elementAt(line - 1).trim()}"
        }
        .toList()

    @Test
    fun spacing_tokens_are_not_used_as_dimensions_offsets_or_arithmetic() {
        val spacingRef = Regex("""(?<![A-Za-z])Spacing\.[A-Za-z0-9_]+""")
        val arithmetic = Regex(
            """(?<![A-Za-z])Spacing\.[A-Za-z0-9_]+\s*[+\-*/]|[+\-*/]\s*(?<![A-Za-z])Spacing\.[A-Za-z0-9_]+""",
        )
        val pixelConversion = Regex("""(?<![A-Za-z])Spacing\.[A-Za-z0-9_]+\.(?:roundToPx|toPx)\(\)""")
        val violations = kotlinSources().flatMap { file ->
            val path = relativePath(file)
            if (path == "ui/theme/Spacing.kt") return@flatMap emptyList()
            val code = codeOnly(file)
            spacingDimensionViolations(path, code, spacingRef) +
                spacingRegexViolations(path, code, arithmetic) +
                spacingRegexViolations(path, code, pixelConversion)
        }
        assertTrue(
            "Spacing 只能用于 padding / 间距 / Spacer，不得用于 width/height/size/offset、像素换算或算术表达式，请改用 AppSize / AppThreshold / AppSpacing：\n${violations.distinct().joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun design_system_previews_cover_sheet_player_focus_and_high_contrast() {
        val previewPaths = listOf(
            "ui/theme/DesignSystemPreviews.kt",
            "ui/theme/FormFactorPreviews.kt",
        )
        val previewSources = previewPaths.associateWith { path ->
            val previewsFile = kotlinSources().first { relativePath(it) == path }
            KotlinSourceScanner.stripComments(previewsFile.readText(Charsets.UTF_8))
        }
        val source = previewSources.getValue("ui/theme/DesignSystemPreviews.kt")
        val formFactorSource = previewSources.getValue("ui/theme/FormFactorPreviews.kt")
        val previewArgs = previewPaths.flatMap { path ->
            Regex("""@Preview\((.*?)\)""", RegexOption.DOT_MATCHES_ALL)
                .findAll(previewSources.getValue(path))
                .map { it.groupValues[1] }
                .toList()
        }
        assertTrue("设计系统预览数量应不少于 18 个", previewArgs.size >= 18)
        previewArgs.forEach { args ->
            assertTrue(
                "每个 @Preview 必须声明 name/group/widthDp/heightDp/showBackground：$args",
                args.contains("name = ") &&
                    args.contains("group = ") &&
                    args.contains("widthDp = ") &&
                    args.contains("heightDp = ") &&
                    args.contains("showBackground = true"),
            )
        }
        assertTrue(
            "必须提供底部弹层样张预览并复用主题圆角与拖拽条",
            source.contains("DesignSystemPreviewModalBottomSheet") &&
                source.contains("BottomSheetDefaults.DragHandle") &&
                source.contains("MaterialTheme.shapes.extraLarge"),
        )
        assertTrue(
            "必须提供播放器控制层焦点态预览并触发真实焦点环交互",
            source.contains("DesignSystemPreviewPlayerControlsFocus") &&
                source.contains("FocusInteraction.Focus()") &&
                source.contains("AppFocusIndication(") &&
                source.contains("enhancedForTv = true"),
        )
        assertTrue(
            "必须提供高对比度文字模式预览",
            source.contains("DesignSystemPreviewHighContrastText") &&
                source.contains("withHighContrast(enabled = true)") &&
                source.contains("LocalAppColors provides highContrastColors"),
        )
        assertTrue(
            "多形态预览至少应包含 16 个 form-factor 组 @Preview",
            previewArgs.count { it.contains("group = \"form-factor\"") } >= 16,
        )
        listOf("Phone", "Foldable", "Tablet", "Desktop").forEach { factor ->
            assertTrue(
                "多形态预览必须覆盖 $factor 形态",
                previewArgs.any { it.contains("group = \"form-factor\"") && it.contains(factor) },
            )
        }
        val settingsOverviewSource = kotlinSources()
            .first { relativePath(it) == "ui/settings/SettingsOverviewContent.kt" }
            .readText(Charsets.UTF_8)
        val settingsScreenSource = kotlinSources()
            .first { relativePath(it) == "ui/settings/SettingsScreen.kt" }
            .readText(Charsets.UTF_8)
        assertTrue(
            "多形态预览必须覆盖首页文件夹网格组件、目录列表行、设置概览与播放控制层",
            formFactorSource.contains("FolderTile(") &&
                formFactorSource.contains("MediaListRow(") &&
                formFactorSource.contains("SettingsOverviewPreviewContent(") &&
                formFactorSource.contains("PlayerCenterControls(") &&
                formFactorSource.contains("PlayerBottomControls(") &&
                settingsOverviewSource.contains("SettingsCard(") &&
                settingsOverviewSource.contains("SettingsEntryRow("),
        )
        assertTrue(
            "首页多形态预览复用 ScreenLayoutPolicy.gridColumns 真实列数，禁止 coerceAtMost 截断列数",
            formFactorSource.contains("ScreenLayoutPolicy.gridColumns(") &&
                !formFactorSource.contains("coerceAtMost"),
        )
        assertTrue(
            "设置概览预览复用真实 settingsOverviewGroups 分组、摘要生成与搜索框，不再写死过时摘要或四行单卡",
            settingsOverviewSource.contains("settingsOverviewGroups(includeUpdates = true)") &&
                settingsOverviewSource.contains("buildSettingsOverviewCategories(") &&
                settingsOverviewSource.contains("SettingsOverviewSearchField(") &&
                settingsOverviewSource.contains("R.string.settings_summary_subtitles_format") &&
                settingsOverviewSource.contains("R.string.settings_summary_playback_format") &&
                settingsScreenSource.contains("buildSettingsOverviewCategories(") &&
                !settingsScreenSource.contains("private fun overviewCategories(") &&
                !formFactorSource.contains("主题 · 字体大小 · 图标样式") &&
                !formFactorSource.contains("自动下一集 · 倍速范围"),
        )
    }

    @Test
    fun slider_and_linear_progress_use_high_contrast_inactive_track() {
        val controlColors = kotlinSources().first { relativePath(it) == "ui/theme/ControlColors.kt" }
        val controlSource = KotlinSourceScanner.maskNonCode(controlColors.readText(Charsets.UTF_8))
        assertTrue(
            "appSliderColors 的 inactiveTrackColor 必须引用 appColors.inactiveTrack",
            controlSource.contains("inactiveTrackColor = appColors.inactiveTrack"),
        )
        val mediaBadges = kotlinSources().first { relativePath(it) == "ui/components/MediaBadges.kt" }
        val badgesSource = KotlinSourceScanner.maskNonCode(mediaBadges.readText(Charsets.UTF_8))
        assertTrue(
            "AppLinearProgress 默认 trackColor 必须引用 appDesignPalette.surfaceSunken",
            badgesSource.contains("trackColor: Color = appDesignPalette.surfaceSunken"),
        )
    }

    @Test
    fun page_level_previews_cover_settings_search_tags_import_history_favorites_and_player() {
        val expectedPages = listOf(
            "ui/settings/SettingsOverviewContent.kt",
            "ui/search/SearchScreen.kt",
            "ui/tags/TagsScreen.kt",
            "ui/importflow/ImportScreen.kt",
            "ui/history/HistoryScreen.kt",
            "ui/favorites/FavoritesScreen.kt",
            "ui/player/PlayerPreviews.kt",
        )
        expectedPages.forEach { path ->
            val file = kotlinSources().firstOrNull { relativePath(it) == path }
            assertTrue("缺少页面级预览文件：$path", file != null)
            val source = KotlinSourceScanner.stripComments(file!!.readText(Charsets.UTF_8))
            val previewCount = Regex("""@Preview\s*\(""").findAll(source).count()
            assertTrue(
                "$path 必须包含至少 3 个页面级代表态 @Preview，当前 $previewCount 个",
                previewCount >= 3,
            )
            assertTrue("$path 的页面级预览必须经 OneFrameTheme 组合主题与设计 token", source.contains("OneFrameTheme("))
        }
    }
}
