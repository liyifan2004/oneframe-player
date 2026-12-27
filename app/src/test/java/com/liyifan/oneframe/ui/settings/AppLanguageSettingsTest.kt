/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/settings 下 SettingsScreen.kt、SettingsOverviewPage.kt、SettingsLibraryPage.kt、SettingsOverviewContent.kt、SettingsComponents.kt、SettingsLabelMappings.kt、data/AppSettingsRepository.kt、data/AppLanguageStore.kt 与 values/values-en strings_settings.xml（含界面语言/媒体轨道语言分组与英文副标题长度预算断言）
[OUTPUT]: 导出 AppLanguageSettingsTest（合并后媒体库页中的应用语言选择 UI 与界面/媒体轨道语言一级分组及去重标题、AppLanguageSection 复用 ChoiceChip/selectableGroup/读屏模板且不重复渲染标题、语言变更保存后刷新更新通知/播放与录屏通知渠道/桌面挂件/首页本地化再 Activity recreate、仓库 app_language 持久化与 AppLanguageStore 同步及 attach 轻量读取入口、中英资源文案与键集一致性与紧凑概览摘要规则源码门禁，5 个用例）
[POS]: test/ui/settings 的应用内语言切换回归门禁。锁定媒体库页（并入原高级设置）中的跟随系统/简体中文/English 入口与首选音轨/字幕语言分组分离、概览摘要精简不截断，切换后主动刷新非 Activity 表面与首页本地化名称并经 Activity recreate 生效且中英文案同步。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AppLanguageSettingsTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun rawSource(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .readText(Charsets.UTF_8)

    private fun codeOf(path: String): String = KotlinSourceScanner.maskNonCode(rawSource(path))

    private fun resource(relativePath: String): String {
        val candidates = listOf(
            File(workingDir, "src/main/res/$relativePath"),
            File(workingDir, "app/src/main/res/$relativePath"),
        )
        return candidates.first { it.isFile }.readText(Charsets.UTF_8)
    }

    private fun stringValue(xml: String, name: String): String = Regex("""<string name="$name">([^<]*)</string>""").find(xml)?.groupValues?.get(1).orEmpty()

    @Test
    fun settings_advanced_shows_app_language_choices_separate_from_track_languages() {
        val screen = rawSource("ui/settings/SettingsScreen.kt")
        val routeStart = screen.indexOf("fun SettingsRoute(")
        val screenStart = screen.indexOf("private fun SettingsScreen(")
        assertTrue("找不到 SettingsRoute/SettingsScreen", routeStart >= 0 && screenStart > routeStart)
        val routeBlock = screen.substring(routeStart, screenStart)
        assertTrue(
            "SettingsRoute 必须把应用语言选择接到 repository::setAppLanguage",
            routeBlock.contains("onAppLanguageSelect = repository::setAppLanguage"),
        )
        val advancedPage = rawSource("ui/settings/SettingsLibraryPage.kt")
        val languageStart = advancedPage.indexOf("item(key = \"language-card\"")
        val advancedStart = advancedPage.indexOf("item(key = \"advanced-playback-card\"", languageStart)
        assertTrue("找不到高级设置语言卡", languageStart >= 0 && advancedStart > languageStart)
        val languageBlock = advancedPage.substring(languageStart, advancedStart)
        assertTrue(
            "高级设置语言卡必须展示 AppLanguageSection 并绑定 settings.appLanguage 与 onAppLanguageSelect",
            languageBlock.contains("AppLanguageSection(") &&
                languageBlock.contains("selectedLanguage = settings.appLanguage") &&
                languageBlock.contains("onSelect = actions.onAppLanguageSelect") &&
                languageBlock.indexOf("AppLanguageSection(") < languageBlock.indexOf("LanguagePreferenceSection("),
        )
        assertTrue(
            "语言卡内明确区分界面语言与媒体轨道语言分组",
            languageBlock.indexOf("R.string.settings_language_group_interface") <
                languageBlock.indexOf("AppLanguageSection(") &&
                languageBlock.indexOf("R.string.settings_language_group_media") >
                languageBlock.indexOf("AppLanguageSection(") &&
                languageBlock.indexOf("R.string.settings_language_group_media") <
                languageBlock.indexOf("LanguagePreferenceSection(") &&
                languageBlock.contains("SettingsGroupHeading("),
        )
        assertTrue(
            "保留首选音轨/字幕语言两组且与 AppLanguageSection 以 divider 分层",
            Regex("""AppLanguageSection\([\s\S]*?HorizontalDivider\(color = appDesignPalette\.borderHairline\)[\s\S]*?LanguagePreferenceSection\(""")
                .containsMatchIn(languageBlock),
        )
        val screenCode = codeOf("ui/settings/SettingsScreen.kt")
        assertTrue(
            "切换应用语言保存后必须经 Activity recreate 使新资源 Locale 生效",
            screenCode.contains("LaunchedEffect(settings.appLanguage)") &&
                screenCode.contains("appliedAppLanguage") &&
                screenCode.contains("activity?.recreate()") &&
                screenCode.contains("remember { mutableStateOf(settings.appLanguage) }"),
        )
        val languageEffectStart = screenCode.indexOf("LaunchedEffect(settings.appLanguage)")
        val languageEffect = screenCode.substring(
            languageEffectStart,
            screenCode.indexOf("val windowSize = rememberAppWindowSize()", languageEffectStart),
        )
        assertTrue(
            "重建前必须刷新更新通知本地化、播放/录屏通知渠道、桌面挂件与首页本地化缓存",
            languageEffect.contains("updateManager?.refreshLocalization()") &&
                languageEffect.contains("ensurePlaybackNotificationChannel(appContext)") &&
                languageEffect.contains("ensureRecordingNotificationChannel(appContext)") &&
                languageEffect.contains("ContinueWatchingWidgetProvider.updateAll(appContext)") &&
                languageEffect.contains("HomeViewModel.notifyAppLanguageChanged()") &&
                languageEffect.indexOf("refreshLocalization()") < languageEffect.indexOf("activity?.recreate()") &&
                languageEffect.indexOf("HomeViewModel.notifyAppLanguageChanged()") <
                languageEffect.indexOf("activity?.recreate()"),
        )
        assertTrue(
            "重建后设置页当前二级页由 rememberSaveable 保留",
            screenCode.contains("var page by rememberSaveable { mutableStateOf(SettingsPage.OVERVIEW) }"),
        )
    }

    @Test
    fun app_language_section_reuses_choice_chip_group_accessibility_and_label_mappings() {
        val components = rawSource("ui/settings/SettingsComponents.kt")
        val sectionStart = components.indexOf("internal fun AppLanguageSection(")
        val sectionEnd = components.indexOf("internal fun LanguagePreferenceSection(", sectionStart)
        assertTrue("找不到 AppLanguageSection 实现", sectionStart >= 0 && sectionEnd > sectionStart)
        val section = components.substring(sectionStart, sectionEnd)
        assertTrue(
            "AppLanguageSection 复用 FlowRow/selectableGroup/ChoiceChip 与读屏描述模板",
            section.contains("FlowRow(") &&
                section.contains(".selectableGroup()") &&
                section.contains("contentDescription = title") &&
                section.contains("R.string.settings_option_content_description_format") &&
                section.contains("ChoiceChip(") &&
                section.contains("shape = MaterialTheme.shapes.small") &&
                section.contains("selected = selectedLanguage == option"),
        )
        assertTrue(
            "界面语言分组标题为一级标题且应用语言卡片不再重复渲染第二个标题，只保留一条说明",
            !section.contains("SettingLabel(") &&
                section.contains("text = subtitle") &&
                section.contains("AppSpacing.sectionHeaderGap"),
        )
        val headingStart = components.indexOf("internal fun SettingsGroupHeading(")
        val headingEnd = components.indexOf("@Composable", headingStart + 1).let {
            val next = components.indexOf("@OptIn", headingStart + 1)
            if (it < 0) {
                next
            } else if (next < 0) {
                it
            } else {
                minOf(it, next)
            }
        }
        assertTrue("找不到 SettingsGroupHeading 实现", headingStart >= 0 && headingEnd > headingStart)
        val heading = components.substring(headingStart, headingEnd)
        assertTrue(
            "SettingsGroupHeading 使用 heading 与 textPrimary 一级标题层级而非更小更暗的 labelLarge/textSecondary",
            heading.contains("AppTextStyles.heading") &&
                heading.contains("appDesignPalette.textPrimary") &&
                heading.contains("heading()") &&
                !heading.contains("labelLarge") &&
                !heading.contains("textSecondary"),
        )
        assertTrue(
            "选项来源为 AppLanguagePolicy.options，标签经 appLanguageLabelRes 映射",
            section.contains("AppLanguagePolicy.options.forEach") &&
                section.contains("stringResource(appLanguageLabelRes(option))") &&
                !section.contains("PREFERRED_LANGUAGE_CODES"),
        )
        val mappings = rawSource("ui/settings/SettingsLabelMappings.kt")
        assertTrue(
            "三种应用语言选项映射到中英资源键",
            mappings.contains("AppLanguage.SYSTEM -> R.string.settings_app_language_system") &&
                mappings.contains("AppLanguage.CHINESE -> R.string.settings_app_language_chinese") &&
                mappings.contains("AppLanguage.ENGLISH -> R.string.settings_app_language_english"),
        )
    }

    @Test
    fun repository_persists_app_language_and_exposes_attach_time_reader() {
        val repository = codeOf("data/AppSettingsRepository.kt")
        assertTrue(
            "仓库读写 app_language 键并提供 setAppLanguage 与 applyBackup 处理",
            repository.contains("SettingsCodec.KEY_APP_LANGUAGE") &&
                repository.contains("fun setAppLanguage(") &&
                repository.contains("appLanguage = AppLanguagePolicy.parse(") &&
                repository.contains("encodeAppLanguageKey(next.appLanguage)") &&
                repository.contains("AppLanguageStore.update(appContext, next.appLanguage)") &&
                repository.contains("AppLanguageStore.update(appContext, defaults.appLanguage)") &&
                repository.contains("_settings.value = defaults"),
        )
        assertTrue(
            "仓库提供 attachBaseContext 轻量读取入口并委托极小语言存储与异常回退 SYSTEM",
            repository.contains("fun readPersistedAppLanguage(context: Context): AppLanguage") &&
                repository.contains("AppLanguageStore.current(context)") &&
                repository.contains("AppLanguagePolicy.DEFAULT_OPTION"),
        )
        val store = rawSource("data/AppLanguageStore.kt")
        val storeCode = codeOf("data/AppLanguageStore.kt")
        assertTrue(
            "语言存储使用独立极小 app_language 文件单键并保留 app_settings 旧键回退",
            store.contains("const val PREFERENCES_NAME: String = \"app_language\"") &&
                store.contains("KEY_APP_LANGUAGE: String = \"app_language\"") &&
                storeCode.contains("getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)") &&
                storeCode.contains("getSharedPreferences(SettingsCodec.PREFERENCES_NAME, Context.MODE_PRIVATE)"),
        )
        assertTrue(
            "语言存储读取进程内缓存、兼容旧键并支持后台迁移写回小文件",
            storeCode.contains("cachedLanguage?.let { return it }") &&
                store.contains("SettingsCodec.parseAppLanguageKey(") &&
                store.contains("AppLanguagePolicy.DEFAULT_OPTION") &&
                storeCode.contains("fun migrateLegacyIfNeeded(context: Context)") &&
                storeCode.contains("small.edit()"),
        )
        val defaults = rawSource("domain/AppSettings.kt")
        assertTrue(
            "AppSettings 默认应用语言为 SYSTEM 且支持 system/zh/en 键解析",
            defaults.contains("val appLanguage: AppLanguage = AppLanguagePolicy.DEFAULT_OPTION") &&
                defaults.contains("SYSTEM(\"system\")") &&
                defaults.contains("CHINESE(\"zh\")") &&
                defaults.contains("ENGLISH(\"en\")"),
        )
    }

    @Test
    fun app_language_strings_exist_with_matching_keys_in_both_locales() {
        val zhXml = resource("values/strings_settings.xml")
        val enXml = resource("values-en/strings_settings.xml")
        val keys = listOf(
            "settings_app_language_title",
            "settings_app_language_subtitle",
            "settings_app_language_system",
            "settings_app_language_chinese",
            "settings_app_language_english",
        )
        keys.forEach { key ->
            assertTrue("中文缺少 $key", stringValue(zhXml, key).isNotEmpty())
            assertTrue("英文缺少 $key", stringValue(enXml, key).isNotEmpty())
        }
        assertEquals("应用语言", stringValue(zhXml, "settings_app_language_title"))
        assertEquals("App language", stringValue(enXml, "settings_app_language_title"))
        assertEquals("跟随系统", stringValue(zhXml, "settings_app_language_system"))
        assertEquals("Follow system", stringValue(enXml, "settings_app_language_system"))
        assertEquals("简体中文", stringValue(zhXml, "settings_app_language_chinese"))
        assertEquals("简体中文", stringValue(enXml, "settings_app_language_chinese"))
        assertEquals("English", stringValue(zhXml, "settings_app_language_english"))
        assertEquals("English", stringValue(enXml, "settings_app_language_english"))
        val zhSubtitle = stringValue(zhXml, "settings_app_language_subtitle")
        val enSubtitle = stringValue(enXml, "settings_app_language_subtitle")
        assertEquals(
            "只改变本应用的界面语言；跟随系统时，非中文或英文系统语言显示为英文",
            zhSubtitle,
        )
        assertEquals(
            "Changes this app\\'s UI language only. Follow system uses Android\\'s per-app language; other languages show English.",
            enSubtitle,
        )
        assertTrue("中文副标题说明只改变界面语言与跟随系统英文回退", zhSubtitle.contains("只改变本应用的界面语言") && zhSubtitle.contains("非中文或英文系统语言显示为英文"))
        assertTrue("英文副标题说明 UI only、per-app language 与英文回退", enSubtitle.contains("UI language only") && enSubtitle.contains("per-app language") && enSubtitle.contains("other languages show English"))
        assertTrue("英文副标题控制在 120 字符预算内", enSubtitle.replace("\\'", "'").length <= 120)
        assertFalse("应用语言副标题与音轨首选语言文案分离", zhSubtitle.contains("音轨"))
        listOf(
            "settings_language_group_interface",
            "settings_language_group_media",
        ).forEach { key ->
            assertTrue("中文缺少 $key", stringValue(zhXml, key).isNotEmpty())
            assertTrue("英文缺少 $key", stringValue(enXml, key).isNotEmpty())
        }
        assertEquals("界面语言", stringValue(zhXml, "settings_language_group_interface"))
        assertEquals("Interface language", stringValue(enXml, "settings_language_group_interface"))
        assertEquals("媒体轨道语言", stringValue(zhXml, "settings_language_group_media"))
        assertEquals("Media track language", stringValue(enXml, "settings_language_group_media"))
        val zhKeywords = stringValue(zhXml, "settings_search_keywords_library")
        val enKeywords = stringValue(enXml, "settings_search_keywords_library")
        assertTrue("中文媒体库搜索关键词覆盖并入的应用语言", "应用语言" in zhKeywords)
        assertTrue("英文媒体库搜索关键词覆盖并入的 app language", "app language" in enKeywords)
    }

    @Test
    fun overview_summaries_are_compact_without_truncation() {
        val overviewPage = rawSource("ui/settings/SettingsOverviewPage.kt")
        val overviewContent = rawSource("ui/settings/SettingsOverviewContent.kt")
        assertTrue(
            "高级设置已并入媒体库，概览不再生成独立高级设置摘要与入口",
            !overviewContent.contains("settings_summary_advanced_format") &&
                !overviewContent.contains("SettingsPage.ADVANCED") &&
                !overviewPage.contains("summaryFieldCount") &&
                !overviewPage.contains("SETTINGS_MULTI_FIELD_SUMMARY_MIN_FIELDS"),
        )
        val zhXml = resource("values/strings_settings.xml")
        val enXml = resource("values-en/strings_settings.xml")
        val zhPlayback = stringValue(zhXml, "settings_summary_playback_format")
        val enPlayback = stringValue(enXml, "settings_summary_playback_format")
        assertEquals("自动连播 %1\$s · 后台播放 %2\$s", zhPlayback)
        assertEquals("Auto next %1\$s · Background playback %2\$s", enPlayback)
        val zhSubtitles = stringValue(zhXml, "settings_summary_subtitles_format")
        val enSubtitles = stringValue(enXml, "settings_summary_subtitles_format")
        assertEquals("大小%1\$s · 位置%2\$s", zhSubtitles)
        assertEquals("Size %1\$s · Position %2\$s", enSubtitles)
        val zhAbout = stringValue(zhXml, "settings_summary_about_format")
        val enAbout = stringValue(enXml, "settings_summary_about_format")
        assertEquals("版本 v%1\$s · 备份与帮助", zhAbout)
        assertEquals("v%1\$s · Backup &amp; help", enAbout)
        assertTrue(
            "概览摘要为单行短文案，仅大字号允许两行",
            settingsSummaryMaxLines(1f) == 1 &&
                settingsSummaryMaxLines(1.29f) == 1 &&
                settingsSummaryMaxLines(1.3f) == 2,
        )
        assertTrue(
            "字幕摘要只保留大小与位置两段带标签短文案，避免窄屏截断",
            zhSubtitles.contains("大小") &&
                enSubtitles.contains("Size") &&
                overviewContent.contains("R.string.settings_summary_playback_format") &&
                overviewContent.contains("R.string.settings_summary_subtitles_format") &&
                overviewContent.contains("R.string.settings_summary_about_format"),
        )
    }
}
