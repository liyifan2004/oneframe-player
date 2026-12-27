/*
[INPUT]: 依赖 androidx.annotation.StringRes、Compose foundation 布局与垂直滚动、Material3（Text、HorizontalDivider）、runtime（Composable、remember）、ui（tooling.preview.Preview、focus.FocusRequester）、ui.res（stringResource、pluralStringResource）、ui.semantics（heading、LiveRegionMode、liveRegion、semantics）与 R.string/R.plurals 的 settings_* 资源；依赖 domain（AppAppearance、AppSettings、AppThemeMode、FontScalePolicy、SubtitleStylePolicy）、BuildConfig 与同包（SettingsPage、settingsOverviewGroups、filterSettingsOverviewGroups、SettingsOverviewSearchEntry、overviewGroupTitleRes、overviewSearchKeywordsRes、SettingsOverviewSearchField、SettingsCard、SettingsEntryRow、SettingsEntryRowContent、settingsPageLeadingIcon、appearanceModeLabelRes、appearanceAccentLabelRes、SettingsLabelMappings 标签资源映射）；依赖 ui.components（AppTopBar、AppPrimaryButton、EmptyState）与 ui.theme（AppIcons、AppLayout、AppSettingsLayout、AppSpacing、AppTextStyles、OneFrameTheme、Spacing、appDesignPalette、tabular）
[OUTPUT]: 导出 SettingsOverviewCategory、buildSettingsOverviewCategories（SettingsScreen 与多形态预览共用的概览摘要与分类入口唯一构建源）与 SettingsOverviewPreviewContent（设置概览页搜索框、三组卡片与七个入口的忠实预览，支持 appearance、searchQuery 展示过滤与无匹配空态，文件尾导出正常/1.4 倍大字号/搜索无结果 3 个页面级 @Preview）；buildSettingsOverviewCategories 与 SettingsOverviewPreviewContent 另接收 versionName（默认 BuildConfig.VERSION_NAME，供截图测试固定版本号）
[POS]: ui/settings 的设置概览内容层。按 settings_summary_* 与 settings_library_summary_format 资源生成七个入口摘要（外观摘要由当前 AppAppearance 的模式与强调色名称组装，手势入口只显示触觉反馈开关），经 settingsOverviewGroups 分组在无内边距 SettingsCard 内渲染 heading 17/600 textPrimary 组标题（与外观等次级设置页统一卡内标题语言）、按标题文字起点内缩的分割线与带语义前置图标的 SettingsEntryRow，并复用 SettingsOverviewPage 的 SettingsOverviewSearchField 搜索框，SettingsScreen 与 FormFactorPreviews 共享同一摘要生成与分组真相，不持有设置状态；背景取 appDesignPalette.bg；摘要拼装集中在私有 overviewSummaries，分类入口经 overviewCategory 构造，页面预览帧、搜索反馈与分组渲染拆为私有组合辅助函数；页面级 @Preview 经 OneFrameTheme(appearance) 包装复用真实分组、搜索过滤与空态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.liyifan.oneframe.BuildConfig
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppSettings
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.FontScalePolicy
import com.liyifan.oneframe.domain.SubtitleStylePolicy
import com.liyifan.oneframe.ui.components.AppPrimaryButton
import com.liyifan.oneframe.ui.components.AppTopBar
import com.liyifan.oneframe.ui.components.EmptyState
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppLayout
import com.liyifan.oneframe.ui.theme.AppSettingsLayout
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.tabular

internal data class SettingsOverviewCategory(
    val title: String,
    val subtitle: String,
    val keywords: String,
    val page: SettingsPage,
)

private data class OverviewSummaries(
    val appearance: String,
    val subtitles: String,
    val library: String,
    val updates: String,
)

/** 按当前设置与资源生成设置概览的全部入口与当前值摘要，供真实设置页与多形态预览共用。 */
@Composable
internal fun buildSettingsOverviewCategories(
    settings: AppSettings,
    includeUpdates: Boolean,
    tagCount: Int?,
    hiddenCount: Int?,
    versionName: String = BuildConfig.VERSION_NAME,
): List<SettingsOverviewCategory> {
    val onText = stringResource(R.string.settings_summary_on)
    val offText = stringResource(R.string.settings_summary_off)
    val fontScaleLabel = stringResource(fontScaleLabelRes(FontScalePolicy.resolve(settings.fontScale)))
    val summaries = overviewSummaries(
        settings = settings,
        fontScaleLabel = fontScaleLabel,
        tagCount = tagCount,
        hiddenCount = hiddenCount,
    )
    val playbackSummary = stringResource(
        R.string.settings_summary_playback_format,
        if (settings.autoPlayNext) onText else offText,
        if (settings.backgroundPlayback) onText else offText,
    )
    val gesturesSummary = stringResource(
        R.string.settings_summary_gestures_format,
        if (settings.hapticsEnabled) onText else offText,
    )
    val categories = mutableListOf<SettingsOverviewCategory>()
    categories += overviewCategory(SettingsPage.APPEARANCE, R.string.settings_section_appearance, summaries.appearance)
    categories += overviewCategory(SettingsPage.PLAYBACK, R.string.settings_section_playback, playbackSummary)
    categories += overviewCategory(SettingsPage.GESTURES, R.string.settings_section_gestures, gesturesSummary)
    categories += overviewCategory(SettingsPage.SUBTITLES, R.string.settings_section_subtitles, summaries.subtitles)
    categories += overviewCategory(SettingsPage.LIBRARY, R.string.settings_section_library, summaries.library)
    if (includeUpdates) {
        categories += overviewCategory(SettingsPage.UPDATES, R.string.settings_section_updates, summaries.updates)
    }
    categories += overviewCategory(
        SettingsPage.ABOUT,
        R.string.settings_section_about_data,
        stringResource(R.string.settings_summary_about_format, versionName),
    )
    return categories
}

@Composable
private fun overviewCategory(
    page: SettingsPage,
    @StringRes titleRes: Int,
    subtitle: String,
): SettingsOverviewCategory = SettingsOverviewCategory(
    title = stringResource(titleRes),
    subtitle = subtitle,
    keywords = stringResource(overviewSearchKeywordsRes(page)),
    page = page,
)

@Composable
private fun overviewSummaries(
    settings: AppSettings,
    fontScaleLabel: String,
    tagCount: Int?,
    hiddenCount: Int?,
): OverviewSummaries {
    val appearance = settings.appearance
    val appearanceSummary = if (appearance.mode == AppThemeMode.SYSTEM) {
        stringResource(R.string.settings_summary_follow_system_format, fontScaleLabel)
    } else {
        stringResource(
            R.string.settings_appearance_summary_format,
            stringResource(appearanceModeLabelRes(appearance.mode)),
            stringResource(appearanceAccentLabelRes(appearance.accent)),
            fontScaleLabel,
        )
    }
    val subtitleSize = SubtitleStylePolicy.parseSize(settings.subtitleSize.storageKey)
    val subtitlePosition = SubtitleStylePolicy.parsePosition(settings.subtitlePosition.storageKey)
    val subtitlesSummary = stringResource(
        R.string.settings_summary_subtitles_format,
        stringResource(subtitleSizeLabelRes(subtitleSize)),
        stringResource(subtitlePositionLabelRes(subtitlePosition)),
    )
    val librarySummary = if (tagCount != null && hiddenCount != null) {
        pluralStringResource(
            R.plurals.settings_library_summary_format,
            tagCount,
            tagCount,
            hiddenCount,
        )
    } else {
        stringResource(R.string.settings_library_summary_unavailable)
    }
    val updatesSummary = stringResource(
        if (settings.offlineMode) {
            R.string.settings_summary_updates_offline
        } else {
            R.string.settings_summary_updates_online
        },
    )
    return OverviewSummaries(
        appearance = appearanceSummary,
        subtitles = subtitlesSummary,
        library = librarySummary,
        updates = updatesSummary,
    )
}

/** 设置概览页的多形态预览：复用真实摘要生成、三组分组、搜索框与行项布局。 */
@Composable
internal fun SettingsOverviewPreviewContent(
    appearance: AppAppearance = AppAppearance(),
    tagCount: Int = 4,
    hiddenCount: Int = 2,
    searchQuery: String = "",
    versionName: String = BuildConfig.VERSION_NAME,
) {
    val settings = remember(appearance) { AppSettings(appearance = appearance) }
    val categories = buildSettingsOverviewCategories(
        settings = settings,
        includeUpdates = true,
        tagCount = tagCount,
        hiddenCount = hiddenCount,
        versionName = versionName,
    )
    val categoriesByPage = categories.associateBy { it.page }
    val searchEntries = categories.map { category ->
        SettingsOverviewSearchEntry(
            page = category.page,
            title = category.title,
            summary = category.subtitle,
            keywords = category.keywords,
        )
    }
    val groupSpecs = filterSettingsOverviewGroups(
        groups = settingsOverviewGroups(includeUpdates = true),
        entries = searchEntries,
        query = searchQuery,
    )
    val searchFocusRequester = remember { FocusRequester() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(appDesignPalette.bg),
    ) {
        SettingsOverviewPreviewFrame(
            widthModifier = Modifier
                .widthIn(max = AppSettingsLayout.contentMaxWidth)
                .fillMaxWidth(),
            searchQuery = searchQuery,
            searchFocusRequester = searchFocusRequester,
            groupSpecs = groupSpecs,
            categoriesByPage = categoriesByPage,
        )
    }
}

@Composable
private fun SettingsOverviewPreviewFrame(
    widthModifier: Modifier,
    searchQuery: String,
    searchFocusRequester: FocusRequester,
    groupSpecs: List<SettingsOverviewGroupSpec>,
    categoriesByPage: Map<SettingsPage, SettingsOverviewCategory>,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        AppTopBar(
            title = stringResource(R.string.settings_title),
            contentMaxWidth = AppSettingsLayout.contentMaxWidth,
            onBack = {},
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = widthModifier
                    .verticalScroll(rememberScrollState())
                    .padding(
                        start = AppLayout.screenHorizontal,
                        end = AppLayout.screenHorizontal,
                        top = AppLayout.topBarDividerGap,
                        bottom = AppLayout.screenBottom,
                    ),
            ) {
                SettingsOverviewSearchField(
                    query = searchQuery,
                    onQueryChange = {},
                    focusRequester = searchFocusRequester,
                    modifier = Modifier.fillMaxWidth(),
                )
                SettingsOverviewPreviewSearchFeedback(
                    searchQuery = searchQuery,
                    groupSpecs = groupSpecs,
                )
                groupSpecs.forEach { groupSpec ->
                    SettingsOverviewPreviewGroup(
                        groupSpec = groupSpec,
                        categoriesByPage = categoriesByPage,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsOverviewPreviewSearchFeedback(
    searchQuery: String,
    groupSpecs: List<SettingsOverviewGroupSpec>,
) {
    if (searchQuery.isNotEmpty()) {
        val resultCount = groupSpecs.sumOf { it.pages.size }
        Text(
            text = pluralStringResource(
                R.plurals.settings_search_result_count_format,
                resultCount,
                resultCount,
            ),
            style = AppTextStyles.caption.tabular(),
            color = appDesignPalette.textSecondary,
            modifier = Modifier
                .padding(top = Spacing.s8)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    if (groupSpecs.isEmpty()) {
        EmptyState(
            icon = AppIcons.SearchOff,
            title = stringResource(R.string.settings_search_empty_title),
            description = stringResource(
                R.string.settings_search_empty_description,
                searchQuery.trim(),
            ),
            modifier = Modifier.padding(top = AppSpacing.blockGap),
            action = {
                AppPrimaryButton(
                    text = stringResource(R.string.settings_search_clear_action),
                    onClick = {},
                )
            },
        )
    }
}

@Composable
private fun SettingsOverviewPreviewGroup(
    groupSpec: SettingsOverviewGroupSpec,
    categoriesByPage: Map<SettingsPage, SettingsOverviewCategory>,
) {
    SettingsCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = AppSpacing.sectionGap),
        contentPadding = PaddingValues(Spacing.none),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(overviewGroupTitleRes(groupSpec.group)),
                style = AppTextStyles.heading,
                color = appDesignPalette.textPrimary,
                modifier = Modifier
                    .padding(
                        start = Spacing.s16,
                        end = Spacing.s16,
                        top = Spacing.s12,
                    )
                    .semantics { heading() },
            )
            Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
            groupSpec.pages.forEachIndexed { index, page ->
                if (index > 0) {
                    HorizontalDivider(
                        color = appDesignPalette.borderHairline,
                        modifier = Modifier.padding(start = AppSettingsLayout.dividerInsetWithLeadingIcon),
                    )
                }
                val category = categoriesByPage.getValue(page)
                SettingsEntryRow(
                    content = SettingsEntryRowContent(
                        title = category.title,
                        subtitle = category.subtitle,
                        leadingIcon = settingsPageLeadingIcon(category.page),
                    ),
                    onClick = {},
                    horizontalPadding = AppSettingsLayout.menuRowPaddingHorizontal,
                    modifier = Modifier.heightIn(min = AppSettingsLayout.menuRowMinHeight),
                )
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun SettingsOverviewScreenPreview() {
    OneFrameTheme(appearance = AppAppearance()) {
        SettingsOverviewPreviewContent(appearance = AppAppearance())
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720, fontScale = 1.4f)
@Composable
private fun SettingsOverviewLargeFontPreview() {
    val appearance = AppAppearance(mode = AppThemeMode.DARK)
    OneFrameTheme(appearance = appearance, fontScale = 1.4f) {
        SettingsOverviewPreviewContent(appearance = appearance)
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun SettingsOverviewSearchEmptyPreview() {
    val appearance = AppAppearance()
    OneFrameTheme(appearance = appearance) {
        SettingsOverviewPreviewContent(
            appearance = appearance,
            searchQuery = "不存在的设置项",
        )
    }
}
