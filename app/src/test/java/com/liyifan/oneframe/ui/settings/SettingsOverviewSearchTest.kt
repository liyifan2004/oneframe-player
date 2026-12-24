/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；依赖主源码 ui.settings（settingsOverviewGroups、SettingsOverviewSearchEntry、filterSettingsOverviewGroups、SettingsOverviewGroup、SettingsPage）；读取 SettingsOverview.kt、SettingsOverviewContent.kt、SettingsScreen.kt、SettingsOverviewPage.kt 与中英 strings_settings.xml
[OUTPUT]: 导出 SettingsOverviewSearchTest（空白查询保留三组与全部入口、按空白拆词且同入口全覆盖过滤并隐藏空分组、无匹配返回空列表、常见中英文关键词与复合查询（字幕颜色/清除缓存/主题 浅色/subtitle color/clear cache/theme light）命中对应设置页且中英关键词键一致（含媒体库「重置/reset」）、关于摘要为「备份与帮助」且不再宣称重置、搜索框/清除/IME/结果数 liveRegion/空态/中英资源源码门禁，共 5 个用例）
[POS]: test/ui/settings 的设置概览搜索纯 JVM 测试。锁定过滤规则按空白分词并只裁剪入口与空分组，所有词须命中同一入口，无空格中文复合词按入口词条分段覆盖；关键词索引覆盖字体/主题/浅色/图标/音轨/倍速/清除缓存等常见查询，并检查设置页搜索框、结果数播报接线与资源键齐备。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

class SettingsOverviewSearchTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private val entries = listOf(
        SettingsOverviewSearchEntry(SettingsPage.APPEARANCE, "外观", "Zinc Light，标准", "主题 字体 图标"),
        SettingsOverviewSearchEntry(SettingsPage.PLAYBACK, "播放", "自动连播 开 · 后台 开", "倍速 通知"),
        SettingsOverviewSearchEntry(SettingsPage.GESTURES, "手势与触控", "3/3 手势 · 触觉 开", "手势"),
        SettingsOverviewSearchEntry(SettingsPage.SUBTITLES, "字幕", "标准 · 底部 · 实底", "字幕"),
        SettingsOverviewSearchEntry(SettingsPage.LIBRARY, "媒体库", "2 标签 · 隐藏 1", "缓存 音轨"),
        SettingsOverviewSearchEntry(SettingsPage.UPDATES, "软件更新", "自动检查与手动更新", "更新"),
        SettingsOverviewSearchEntry(SettingsPage.ABOUT, "关于与数据", "版本 v0.9.34 · 备份与帮助", "备份 帮助"),
    )

    @Test
    fun filter_rule_keeps_groups_hides_empty_groups_and_matches_title_summary_or_keywords() {
        val groups = settingsOverviewGroups(includeUpdates = true)
        assertEquals(groups, filterSettingsOverviewGroups(groups, entries, ""))
        assertEquals(groups, filterSettingsOverviewGroups(groups, entries, "   "))

        val subtitleMatch = filterSettingsOverviewGroups(groups, entries, "隐藏")
        assertEquals(
            listOf(SettingsOverviewGroup.WATCHING),
            subtitleMatch.map { it.group },
        )
        assertEquals(listOf(SettingsPage.LIBRARY), subtitleMatch.single().pages)

        val titleMatch = filterSettingsOverviewGroups(groups, entries, "  外观 ")
        assertEquals(
            listOf(SettingsOverviewGroup.WATCHING),
            titleMatch.map { it.group },
        )
        assertEquals(listOf(SettingsPage.APPEARANCE), titleMatch.single().pages)

        val keywordOnlyMatch = filterSettingsOverviewGroups(
            groups,
            listOf(SettingsOverviewSearchEntry(SettingsPage.LIBRARY, "X", "Y", "音轨 首选")),
            "音轨",
        )
        assertEquals(listOf(SettingsOverviewGroup.WATCHING), keywordOnlyMatch.map { it.group })
        assertEquals(listOf(SettingsPage.LIBRARY), keywordOnlyMatch.single().pages)

        val compoundEntryGroups = filterSettingsOverviewGroups(
            groups,
            listOf(
                SettingsOverviewSearchEntry(SettingsPage.SUBTITLES, "字幕", "大小标准", "字幕 大小 颜色 背景"),
                SettingsOverviewSearchEntry(SettingsPage.LIBRARY, "媒体库", "缓存", "清理 清除 缓存"),
            ),
            "字幕颜色",
        )
        assertEquals(listOf(SettingsPage.SUBTITLES), compoundEntryGroups.single().pages)

        val clearCacheGroups = filterSettingsOverviewGroups(
            groups,
            listOf(
                SettingsOverviewSearchEntry(SettingsPage.LIBRARY, "媒体库", "清理", "清除 缓存"),
                SettingsOverviewSearchEntry(SettingsPage.SUBTITLES, "字幕", "颜色", "字幕"),
            ),
            "清除缓存",
        )
        assertEquals(listOf(SettingsPage.LIBRARY), clearCacheGroups.single().pages)

        val crossEntryTokens = filterSettingsOverviewGroups(
            groups,
            listOf(
                SettingsOverviewSearchEntry(SettingsPage.APPEARANCE, "外观", "浅色", "主题 字体"),
                SettingsOverviewSearchEntry(SettingsPage.PLAYBACK, "播放", "倍速", "倍速"),
            ),
            "主题 倍速",
        )
        assertTrue("所有词必须命中同一入口，不得跨入口拼凑匹配", crossEntryTokens.isEmpty())

        val multipleGroups = filterSettingsOverviewGroups(groups, entries, "开")
        assertEquals(
            listOf(SettingsOverviewGroup.WATCHING),
            multipleGroups.map { it.group },
        )
        assertEquals(
            listOf(
                SettingsPage.PLAYBACK,
                SettingsPage.GESTURES,
            ),
            multipleGroups.single().pages,
        )

        assertTrue(filterSettingsOverviewGroups(groups, entries, "不存在的设置").isEmpty())
    }

    @Test
    fun common_queries_hit_expected_pages_through_localized_keyword_index() {
        val zh = stringResources(resource("values/strings_settings.xml"))
        val en = stringResources(resource("values-en/strings_settings.xml"))
        val pages = SettingsPage.entries.filter { it != SettingsPage.OVERVIEW }
        val zhKeywords = pages.associateWith { page ->
            zh.getValue("settings_search_keywords_${page.name.lowercase(Locale.ROOT)}")
        }
        val enKeywords = pages.associateWith { page ->
            en.getValue("settings_search_keywords_${page.name.lowercase(Locale.ROOT)}")
        }
        val groups = settingsOverviewGroups(includeUpdates = true)
        val zhEntries = pages.map { page ->
            SettingsOverviewSearchEntry(page, "", "", zhKeywords.getValue(page))
        }
        val enEntries = pages.map { page ->
            SettingsOverviewSearchEntry(page, "", "", enKeywords.getValue(page))
        }
        val zhExpected = mapOf(
            "字体" to SettingsPage.APPEARANCE,
            "主题" to SettingsPage.APPEARANCE,
            "浅色" to SettingsPage.APPEARANCE,
            "图标" to SettingsPage.APPEARANCE,
            "音轨" to SettingsPage.LIBRARY,
            "倍速" to SettingsPage.PLAYBACK,
            "重置" to SettingsPage.LIBRARY,
            "字幕颜色" to SettingsPage.SUBTITLES,
            "字幕大小" to SettingsPage.SUBTITLES,
            "字幕背景" to SettingsPage.SUBTITLES,
            "清除缓存" to SettingsPage.LIBRARY,
            "主题 浅色" to SettingsPage.APPEARANCE,
            "倍速 自动下一集" to SettingsPage.PLAYBACK,
        )
        val enExpected = mapOf(
            "font" to SettingsPage.APPEARANCE,
            "theme" to SettingsPage.APPEARANCE,
            "light" to SettingsPage.APPEARANCE,
            "icon" to SettingsPage.APPEARANCE,
            "audio track" to SettingsPage.LIBRARY,
            "speed" to SettingsPage.PLAYBACK,
            "reset" to SettingsPage.LIBRARY,
            "subtitle color" to SettingsPage.SUBTITLES,
            "subtitle size" to SettingsPage.SUBTITLES,
            "clear cache" to SettingsPage.LIBRARY,
            "theme light" to SettingsPage.APPEARANCE,
            "speed orientation" to SettingsPage.PLAYBACK,
        )
        zhExpected.forEach { (query, expectedPage) ->
            val matched = filterSettingsOverviewGroups(groups, zhEntries, query).flatMap { it.pages }
            assertTrue("中文关键词「$query」应命中 ${expectedPage.name}，实际 $matched", expectedPage in matched)
        }
        enExpected.forEach { (query, expectedPage) ->
            val matched = filterSettingsOverviewGroups(groups, enEntries, query).flatMap { it.pages }
            assertTrue("英文关键词「$query」应命中 ${expectedPage.name}，实际 $matched", expectedPage in matched)
        }
        val crossEntry = filterSettingsOverviewGroups(groups, zhEntries, "字体 倍速")
        assertTrue(
            "中文多词查询必须全部命中同一入口，字体只属于外观、倍速不属于外观",
            crossEntry.isEmpty(),
        )
        assertEquals(
            "中英文关键词资源键必须一一对应且覆盖全部设置入口",
            pages.map { "settings_search_keywords_${it.name.lowercase(Locale.ROOT)}" }.toSet(),
            zh.keys.filter { it.startsWith("settings_search_keywords_") }.toSet(),
        )
        assertEquals(
            "英文关键词资源键必须与中文一致",
            zh.keys.filter { it.startsWith("settings_search_keywords_") }.toSet(),
            en.keys.filter { it.startsWith("settings_search_keywords_") }.toSet(),
        )
    }

    @Test
    fun about_summary_points_to_backup_and_help_while_reset_keyword_lives_in_library() {
        val zh = stringResources(resource("values/strings_settings.xml"))
        val en = stringResources(resource("values-en/strings_settings.xml"))
        assertEquals("版本 v%1\$s · 备份与帮助", zh.getValue("settings_summary_about_format"))
        assertEquals("v%1\$s · Backup &amp; help", en.getValue("settings_summary_about_format"))
        assertFalse("关于摘要不得再写重置（恢复默认位于媒体库）", zh.getValue("settings_summary_about_format").contains("重置"))
        assertFalse("英文关于摘要不得再写 reset", en.getValue("settings_summary_about_format").contains("reset"))
        val zhLibrary = zh.getValue("settings_search_keywords_library").split(" ")
        val enLibrary = en.getValue("settings_search_keywords_library").split(" ")
        assertTrue("中文媒体库关键词必须包含「重置」", "重置" in zhLibrary)
        assertTrue("英文媒体库关键词必须包含 reset", "reset" in enLibrary)
        assertTrue("中文关于关键词必须覆盖帮助", "帮助" in zh.getValue("settings_search_keywords_about").split(" "))
        assertTrue("英文关于关键词必须覆盖 help", "help" in en.getValue("settings_search_keywords_about").split(" "))
        assertTrue("中文播放关键词必须覆盖屏幕与后台条目", "后台" in zh.getValue("settings_search_keywords_playback").split(" ") && "通知" in zh.getValue("settings_search_keywords_playback").split(" "))
        assertTrue("英文播放关键词必须覆盖屏幕与后台条目", "notification" in en.getValue("settings_search_keywords_playback").split(" ") && "pip" in en.getValue("settings_search_keywords_playback").split(" "))
    }

    @Test
    fun overview_search_keyword_mapping_covers_every_settings_page_in_source() {
        val source = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/settings/SettingsOverview.kt" }
            .readText(Charsets.UTF_8)
        SettingsPage.entries.filter { it != SettingsPage.OVERVIEW }.forEach { page ->
            val key = "settings_search_keywords_${page.name.lowercase(Locale.ROOT)}"
            assertTrue(
                "SettingsOverview.kt 必须为 ${page.name} 映射 $key",
                source.contains("SettingsPage.${page.name} -> R.string.$key"),
            )
        }
        val settingsScreen = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/settings/SettingsScreen.kt" }
            .readText(Charsets.UTF_8)
        val overviewContent = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first {
                KotlinSourceScanner.relativePath(it, mainJavaDir) ==
                    "ui/settings/SettingsOverviewContent.kt"
            }
            .readText(Charsets.UTF_8)
        assertTrue(
            "概览构造搜索入口时必须注入 overviewSearchKeywordsRes 关键词",
            overviewContent.contains("keywords = stringResource(overviewSearchKeywordsRes(page))") &&
                (
                    overviewContent.contains("keywords = category.keywords") ||
                        settingsScreen.contains("keywords = category.keywords")
                    ),
        )
    }

    @Test
    fun settings_screen_wires_search_field_result_count_clear_ime_empty_state_and_localized_resources() {
        val screenSource = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/settings/SettingsScreen.kt" }
            .readText(Charsets.UTF_8)
        val overviewSource = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/settings/SettingsOverviewPage.kt" }
            .readText(Charsets.UTF_8)
        val source = screenSource + "\n" + overviewSource
        val screenCode = KotlinSourceScanner.maskNonCode(screenSource)
        val overviewCode = KotlinSourceScanner.maskNonCode(overviewSource)
        val code = screenCode + "\n" + overviewCode
        assertTrue(
            "概览搜索框必须复用 AppOutlinedTextField 并接入搜索词状态与过滤纯规则",
            code.contains("SettingsOverviewSearchField(") &&
                code.contains("AppOutlinedTextField(") &&
                code.contains("filterSettingsOverviewGroups(") &&
                code.contains("var overviewSearchQuery by rememberSaveable"),
        )
        assertTrue(
            "搜索框必须带 label/placeholder、清除按钮、IME Search 与共享焦点兜底",
            code.contains("R.string.settings_search_label") &&
                code.contains("R.string.settings_search_placeholder") &&
                code.contains("R.string.settings_search_clear") &&
                code.contains("AppFocusIconButton(") &&
                code.contains("ImeAction.Search") &&
                code.contains("requestFocusBestEffort()") &&
                code.contains("moveFocusOrClear()"),
        )
        assertTrue(
            "查询非空时显示复数结果数并声明 polite liveRegion，空查询不新增结果数",
            screenCode.contains("var overviewSearchQuery by rememberSaveable") &&
                overviewCode.contains("if (overview.searchQuery.isNotEmpty())") &&
                code.contains("R.plurals.settings_search_result_count_format") &&
                source.contains("overview-search-count") &&
                code.contains("liveRegion = LiveRegionMode.Polite"),
        )
        assertTrue(
            "无结果必须展示中性空态与清除搜索动作并隐藏空分组",
            code.contains("R.string.settings_search_empty_title") &&
                code.contains("R.string.settings_search_empty_description") &&
                code.contains("R.string.settings_search_clear_action") &&
                code.contains("groupSpecs.isEmpty()") &&
                code.contains("EmptyState("),
        )
        val zh = resource("values/strings_settings.xml")
        val en = resource("values-en/strings_settings.xml")
        listOf(
            "settings_search_label",
            "settings_search_placeholder",
            "settings_search_clear",
            "settings_search_clear_action",
            "settings_search_empty_title",
            "settings_search_empty_description",
            "settings_search_result_count_format",
        ).forEach { name ->
            assertTrue("中文字符串缺少 $name", zh.contains("name=\"$name\""))
            assertTrue("英文字符串缺少 $name", en.contains("name=\"$name\""))
        }
        assertTrue(zh.contains("<string name=\"settings_search_empty_title\">没有匹配的设置</string>"))
        assertTrue(zh.contains("<string name=\"settings_search_label\">搜索设置</string>"))
        assertTrue(zh.contains("<string name=\"settings_search_placeholder\">搜索设置</string>"))
        assertTrue(zh.contains("找到 %1\$d 个设置"))
        assertTrue(en.contains("%1\$d setting found") && en.contains("%1\$d settings found"))
    }

    private fun stringResources(xml: String): Map<String, String> = Regex("""<string name="([^"]+)">([^<]*)</string>""")
        .findAll(xml)
        .associate { it.groupValues[1] to it.groupValues[2] }

    private fun resource(relativePath: String): String {
        val candidates = listOf(
            File(workingDir, "src/main/res/$relativePath"),
            File(workingDir, "app/src/main/res/$relativePath"),
        )
        return candidates.first { it.isFile }.readText(Charsets.UTF_8)
    }
}
