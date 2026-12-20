/*
[INPUT]: 依赖 Compose foundation 布局与垂直滚动、Material3（Text、HorizontalDivider）、runtime（Composable、remember）、ui（tooling.preview.Preview、focus.FocusRequester）、ui.res（stringResource、pluralStringResource）、ui.semantics（heading、LiveRegionMode、liveRegion、semantics）与 R.string/R.plurals 的 settings_* 资源；依赖 domain（AppAppearance、AppSettings、AppThemeMode、FontScalePolicy、ScreenLayoutPolicy、SubtitleStylePolicy）、BuildConfig 与同包（SettingsPage、settingsOverviewGroups、filterSettingsOverviewGroups、SettingsOverviewSearchEntry、overviewGroupTitleRes、overviewSearchKeywordsRes、SettingsOverviewSearchField、SettingsCard、SettingsEntryRow、settingsPageLeadingIcon、appearanceModeLabelRes、appearanceAccentLabelRes、SettingsLabelMappings 标签资源映射）；依赖 ui.components（AppTopBar、AppPrimaryButton、EmptyState）与 ui.theme（AppIcons、AppLayout、AppSettingsLayout、AppSpacing、AppTextStyles、OneFrameTheme、Spacing、appDesignPalette、tabular）
[OUTPUT]: 导出 SettingsOverviewCategory、buildSettingsOverviewCategories（SettingsScreen 与多形态预览共用的概览摘要与分类入口唯一构建源）与 SettingsOverviewPreviewContent（设置概览页搜索框、三组卡片与七个入口的忠实预览，支持 appearance、searchQuery 展示过滤与无匹配空态，文件尾导出正常/1.4 倍大字号/搜索无结果 3 个页面级 @Preview）；buildSettingsOverviewCategories 与 SettingsOverviewPreviewContent 另接收 versionName（默认 BuildConfig.VERSION_NAME，供截图测试固定版本号）
[POS]: ui/settings 的设置概览内容层。按 settings_summary_* 与 settings_library_summary_format 资源生成七个入口摘要（外观摘要由当前 AppAppearance 的模式与强调色名称组装，手势入口只显示触觉反馈开关），经 settingsOverviewGroups 分组渲染 heading 17/600 textPrimary 组标题、无内边距 SettingsCard 与带语义前置图标的 SettingsEntryRow，并复用 SettingsOverviewPage 的 SettingsOverviewSearchField 搜索框，SettingsScreen 与 FormFactorPreviews 共享同一摘要生成与分组真相，不持有设置状态；背景取 appDesignPalette.bg，系统明暗由 AppAppearance 模式推导；页面级 @Preview 经 OneFrameTheme(appearance) 包装复用真实分组、搜索过滤与空态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.unit.dp
import com.liyifan.oneframe.BuildConfig
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppSettings
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.FontScalePolicy
import com.liyifan.oneframe.domain.ScreenLayoutPolicy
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

/** 按当前设置与资源生成设置概览的全部入口与当前值摘要，供真实设置页与多形态预览共用。 */
@Composable
internal fun buildSettingsOverviewCategories(
    settings: AppSettings,
    systemDark: Boolean,
    includeUpdates: Boolean,
    tagCount: Int?,
    hiddenCount: Int?,
    versionName: String = BuildConfig.VERSION_NAME,
): List<SettingsOverviewCategory> {
    val onText = stringResource(R.string.settings_summary_on)
    val offText = stringResource(R.string.settings_summary_off)
    val appearance = settings.appearance
    val fontScaleLabel = stringResource(fontScaleLabelRes(FontScalePolicy.resolve(settings.fontScale)))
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
    val playbackSummary = stringResource(
        R.string.settings_summary_playback_format,
        if (settings.autoPlayNext) onText else offText,
        if (settings.backgroundPlayback) onText else offText,
    )
    val gesturesSummary = stringResource(
        R.string.settings_summary_gestures_format,
        if (settings.hapticsEnabled) onText else offText,
    )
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
    val aboutSummary = stringResource(
        R.string.settings_summary_about_format,
        versionName,
    )
    val categories = mutableListOf<SettingsOverviewCategory>()
    categories += SettingsOverviewCategory(
        title = stringResource(R.string.settings_section_appearance),
        subtitle = appearanceSummary,
        keywords = stringResource(overviewSearchKeywordsRes(SettingsPage.APPEARANCE)),
        page = SettingsPage.APPEARANCE,
    )
    categories += SettingsOverviewCategory(
        title = stringResource(R.string.settings_section_playback),
        subtitle = playbackSummary,
        keywords = stringResource(overviewSearchKeywordsRes(SettingsPage.PLAYBACK)),
        page = SettingsPage.PLAYBACK,
    )
    categories += SettingsOverviewCategory(
        title = stringResource(R.string.settings_section_gestures),
        subtitle = gesturesSummary,
        keywords = stringResource(overviewSearchKeywordsRes(SettingsPage.GESTURES)),
        page = SettingsPage.GESTURES,
    )
    categories += SettingsOverviewCategory(
        title = stringResource(R.string.settings_section_subtitles),
        subtitle = subtitlesSummary,
        keywords = stringResource(overviewSearchKeywordsRes(SettingsPage.SUBTITLES)),
        page = SettingsPage.SUBTITLES,
    )
    categories += SettingsOverviewCategory(
        title = stringResource(R.string.settings_section_library),
        subtitle = librarySummary,
        keywords = stringResource(overviewSearchKeywordsRes(SettingsPage.LIBRARY)),
        page = SettingsPage.LIBRARY,
    )
    if (includeUpdates) {
        categories += SettingsOverviewCategory(
            title = stringResource(R.string.settings_section_updates),
            subtitle = updatesSummary,
            keywords = stringResource(overviewSearchKeywordsRes(SettingsPage.UPDATES)),
            page = SettingsPage.UPDATES,
        )
    }
    categories += SettingsOverviewCategory(
        title = stringResource(R.string.settings_section_about_data),
        subtitle = aboutSummary,
        keywords = stringResource(overviewSearchKeywordsRes(SettingsPage.ABOUT)),
        page = SettingsPage.ABOUT,
    )
    return categories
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
    val systemDark = appearance.mode == AppThemeMode.DARK || appearance.mode == AppThemeMode.BLACK
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(appDesignPalette.bg),
    ) {
        val widthDp = maxWidth.value
        val contentMaxWidthDp = ScreenLayoutPolicy.contentMaxWidthDp(widthDp)
        val widthModifier = if (contentMaxWidthDp != null) {
            Modifier.widthIn(max = contentMaxWidthDp.dp).fillMaxWidth()
        } else {
            Modifier.fillMaxWidth()
        }
        val categories = buildSettingsOverviewCategories(
            settings = settings,
            systemDark = systemDark,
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
        Column(modifier = Modifier.fillMaxSize()) {
            AppTopBar(
                title = stringResource(R.string.settings_title),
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
                    groupSpecs.forEach { groupSpec ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = AppSpacing.sectionGap),
                        ) {
                            Text(
                                text = stringResource(overviewGroupTitleRes(groupSpec.group)),
                                style = AppTextStyles.heading,
                                color = appDesignPalette.textPrimary,
                                modifier = Modifier.semantics { heading() },
                            )
                            Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
                            SettingsCard(contentPadding = PaddingValues(Spacing.none)) {
                                groupSpec.pages.forEachIndexed { index, page ->
                                    if (index > 0) {
                                        HorizontalDivider(color = appDesignPalette.borderHairline)
                                    }
                                    val category = categoriesByPage.getValue(page)
                                    SettingsEntryRow(
                                        title = category.title,
                                        subtitle = category.subtitle,
                                        trailingCount = null,
                                        onClick = {},
                                        horizontalPadding = AppSettingsLayout.menuRowPaddingHorizontal,
                                        leadingIcon = settingsPageLeadingIcon(category.page),
                                        modifier = Modifier.heightIn(min = AppSettingsLayout.menuRowMinHeight),
                                    )
                                }
                            }
                        }
                    }
                }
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
