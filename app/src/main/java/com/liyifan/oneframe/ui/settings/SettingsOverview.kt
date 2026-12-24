/*
[INPUT]: 依赖 R.string 的 settings_overview_group_* 分组标题资源与 settings_search_keywords_* 关键词资源；依赖同包 SettingsPage 枚举；依赖 java.util.Locale 归一化搜索词
[OUTPUT]: 导出 SettingsOverviewGroup 枚举、SettingsOverviewGroupSpec 数据类、SettingsOverviewSearchEntry 数据类（含 keywords 关键词文本）、settingsOverviewGroups(includeUpdates) 分组纯规则、filterSettingsOverviewGroups(groups, entries, query) 按空白分词且同入口全覆盖的搜索过滤纯规则、overviewGroupTitleRes(group) 与 overviewSearchKeywordsRes(page) 映射函数
[POS]: ui/settings 的设置概览分组与搜索过滤纯规则。按任务频率将七个设置入口分为播放与媒体库（外观/播放/手势与触控/字幕/媒体库）与关于与更新（软件更新/关于与数据，更新管理器不可用时省略软件更新）两组；播放入口关键词覆盖原屏幕与后台条目，媒体库入口关键词覆盖原高级设置条目，关于与数据入口关键词覆盖原帮助与功能说明条目；overviewSearchKeywordsRes 为每个设置入口映射中英文可搜索关键词；filterSettingsOverviewGroups 将查询按空白拆词，要求全部词均命中同一入口的标题/摘要/关键词，无空格 CJK 复合词按入口已有词条切分覆盖（「字幕颜色」「清除缓存」「主题 浅色」），隐藏空分组。不依赖 Compose。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import androidx.annotation.StringRes
import com.liyifan.oneframe.R
import java.util.Locale

internal enum class SettingsOverviewGroup {
    WATCHING,
    ABOUT_UPDATES,
}

internal data class SettingsOverviewGroupSpec(
    val group: SettingsOverviewGroup,
    val pages: List<SettingsPage>,
)

internal fun settingsOverviewGroups(includeUpdates: Boolean): List<SettingsOverviewGroupSpec> = listOf(
    SettingsOverviewGroupSpec(
        group = SettingsOverviewGroup.WATCHING,
        pages = listOf(
            SettingsPage.APPEARANCE,
            SettingsPage.PLAYBACK,
            SettingsPage.GESTURES,
            SettingsPage.SUBTITLES,
            SettingsPage.LIBRARY,
        ),
    ),
    SettingsOverviewGroupSpec(
        group = SettingsOverviewGroup.ABOUT_UPDATES,
        pages = buildList {
            if (includeUpdates) {
                add(SettingsPage.UPDATES)
            }
            add(SettingsPage.ABOUT)
        },
    ),
)

internal fun overviewGroupTitleRes(group: SettingsOverviewGroup): Int = when (group) {
    SettingsOverviewGroup.WATCHING -> R.string.settings_overview_group_watching
    SettingsOverviewGroup.ABOUT_UPDATES -> R.string.settings_overview_group_about_updates
}

/** 设置概览单个入口的中英文可搜索关键词资源，覆盖入口内的具体功能词。 */
@StringRes
internal fun overviewSearchKeywordsRes(page: SettingsPage): Int = when (page) {
    SettingsPage.APPEARANCE -> R.string.settings_search_keywords_appearance
    SettingsPage.PLAYBACK -> R.string.settings_search_keywords_playback
    SettingsPage.GESTURES -> R.string.settings_search_keywords_gestures
    SettingsPage.SUBTITLES -> R.string.settings_search_keywords_subtitles
    SettingsPage.LIBRARY -> R.string.settings_search_keywords_library
    SettingsPage.UPDATES -> R.string.settings_search_keywords_updates
    SettingsPage.ABOUT -> R.string.settings_search_keywords_about
    SettingsPage.OVERVIEW -> error("概览页自身没有入口关键词")
}

/** 设置概览单个入口的当前语言可搜索文本。 */
internal data class SettingsOverviewSearchEntry(
    val page: SettingsPage,
    val title: String,
    val summary: String,
    val keywords: String = "",
)

private val SEARCH_QUERY_WHITESPACE = Regex("\\s+")
private const val MIN_COMPOUND_SEGMENT_LENGTH = 2

/**
 * 按标题、摘要或关键词过滤概览分组：查询按空白拆词，所有词都必须命中同一入口的文本；
 * 空白查询返回原分组，匹配忽略大小写，空分组隐藏。
 */
internal fun filterSettingsOverviewGroups(
    groups: List<SettingsOverviewGroupSpec>,
    entries: List<SettingsOverviewSearchEntry>,
    query: String,
): List<SettingsOverviewGroupSpec> {
    val tokens = query.lowercase(Locale.ROOT)
        .split(SEARCH_QUERY_WHITESPACE)
        .filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return groups
    val matchedPages = entries.asSequence()
        .filter { entry -> tokens.all { token -> matchesEntryToken(entry, token) } }
        .map { it.page }
        .toSet()
    return groups.mapNotNull { spec ->
        val pages = spec.pages.filter { it in matchedPages }
        if (pages.isEmpty()) null else spec.copy(pages = pages)
    }
}

/** 单个查询词命中入口：整串子串命中，或无空格 CJK 复合词可由入口已有词条分段全覆盖。 */
private fun matchesEntryToken(entry: SettingsOverviewSearchEntry, token: String): Boolean {
    val title = entry.title.lowercase(Locale.ROOT)
    val summary = entry.summary.lowercase(Locale.ROOT)
    val keywords = entry.keywords.lowercase(Locale.ROOT)
    val combined = "$title $summary $keywords"
    if (combined.contains(token)) return true
    val words = combined.split(SEARCH_QUERY_WHITESPACE).filter { it.isNotEmpty() }
    return canSegmentCompoundToken(token, words)
}

/**
 * 将无空格中文复合词（如「字幕颜色」「清除缓存」）切分为至少两段，
 * 每段长度 ≥2 且是入口某个已有关键词/标题/摘要词条的子串。
 */
private fun canSegmentCompoundToken(token: String, words: List<String>): Boolean {
    if (token.length < MIN_COMPOUND_SEGMENT_LENGTH * 2) return false
    val covered = BooleanArray(token.length + 1)
    covered[0] = true
    for (start in token.indices) {
        if (!covered[start]) continue
        for (end in start + MIN_COMPOUND_SEGMENT_LENGTH..token.length) {
            if (covered[end]) continue
            val piece = token.substring(start, end)
            if (words.any { it.contains(piece) }) {
                covered[end] = true
            }
        }
    }
    return covered[token.length]
}
