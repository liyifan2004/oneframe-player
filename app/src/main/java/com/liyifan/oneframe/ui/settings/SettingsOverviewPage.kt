/*
[INPUT]: 依赖 Compose foundation LazyListScope 与布局（Column、Spacer、height、heightIn、PaddingValues、padding）、foundation text（KeyboardActions、KeyboardOptions）、Material3（HorizontalDivider、Icon、MaterialTheme、Text）、runtime（Composable、rememberCoroutineScope）、ui.focus（FocusRequester、focusRequester）、ui.platform（LocalFocusManager、LocalSoftwareKeyboardController）、ui.res（pluralStringResource、stringResource）、ui.semantics（LiveRegionMode、heading、liveRegion、semantics）、ui.text.input.ImeAction、kotlinx.coroutines.launch 与 R.string/R.plurals 的 settings_* 资源；依赖同包 SettingsOverviewCategory、SettingsOverviewSearchEntry、settingsOverviewGroups、filterSettingsOverviewGroups、overviewGroupTitleRes、SettingsCard、SettingsEntryRow、SettingsPage 与 ui.components（AppFocusIconButton、AppOutlinedTextField、AppPrimaryButton、EmptyState、moveFocusOrClear、rememberTelevisionOrKeyboardInput、requestFocusBestEffort）与 ui.theme（AppIconSize、AppIcons、AppSettingsLayout、AppSpacing、AppTextStyles、Spacing、appDesignPalette、tabular）
[OUTPUT]: 导出 SettingsOverviewPageState 数据类、LazyListScope.settingsOverviewItems 概览页列表渲染函数与 SettingsOverviewSearchField 搜索框可组合函数
[POS]: ui/settings 的设置概览页渲染层。接收 SettingsScreen 汇总的概览状态（分类入口、搜索入口、搜索词与回调、焦点与导航）并声明搜索框、结果数、空态与分组卡片 Lazy item；分组标题用 AppTextStyles.heading textPrimary 并带 heading 语义置于 SettingsCard 内（与次级设置页容器语言一致），结果数用 AppTextStyles.caption 等宽数字 textSecondary，搜索输入文字用 AppTextStyles.body，行内分割线取 appDesignPalette.borderHairline 并从标题文字起点内缩 AppSettingsLayout.dividerInsetWithLeadingIcon，每行经 settingsPageLeadingIcon 传入语义前置图标；概览分组与摘要真相仍由 SettingsOverview.kt 与 SettingsOverviewContent.kt 持有，本文件不持有设置状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.components.AppFocusIconButton
import com.liyifan.oneframe.ui.components.AppOutlinedTextField
import com.liyifan.oneframe.ui.components.AppPrimaryButton
import com.liyifan.oneframe.ui.components.EmptyState
import com.liyifan.oneframe.ui.components.moveFocusOrClear
import com.liyifan.oneframe.ui.components.rememberTelevisionOrKeyboardInput
import com.liyifan.oneframe.ui.components.requestFocusBestEffort
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppSettingsLayout
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.tabular
import kotlinx.coroutines.launch

internal data class SettingsOverviewPageState(
    val categories: List<SettingsOverviewCategory>,
    val searchEntries: List<SettingsOverviewSearchEntry>,
    val searchQuery: String,
    val onSearchQueryChange: (String) -> Unit,
    val onClearSearch: () -> Unit,
    val searchFocusRequester: FocusRequester,
    val focusTarget: SettingsPage,
    val focusRequester: FocusRequester,
    val includeUpdates: Boolean,
    val onNavigate: (from: SettingsPage, target: SettingsPage) -> Unit,
)

internal fun LazyListScope.settingsOverviewItems(overview: SettingsOverviewPageState) {
    item(
        key = "overview-search",
        contentType = "settings-overview-search",
    ) {
        SettingsOverviewSearchField(
            query = overview.searchQuery,
            onQueryChange = overview.onSearchQueryChange,
            focusRequester = overview.searchFocusRequester,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    val categories = overview.categories.associateBy { it.page }
    val groupSpecs = filterSettingsOverviewGroups(
        groups = settingsOverviewGroups(includeUpdates = overview.includeUpdates),
        entries = overview.searchEntries,
        query = overview.searchQuery,
    )
    if (overview.searchQuery.isNotEmpty()) {
        val resultCount = groupSpecs.sumOf { it.pages.size }
        item(
            key = "overview-search-count",
            contentType = "settings-overview-search-count",
        ) {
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
    }
    if (groupSpecs.isEmpty()) {
        item(
            key = "overview-search-empty",
            contentType = "settings-overview-empty",
        ) {
            EmptyState(
                icon = AppIcons.SearchOff,
                title = stringResource(R.string.settings_search_empty_title),
                description = stringResource(
                    R.string.settings_search_empty_description,
                    overview.searchQuery.trim(),
                ),
                modifier = Modifier.padding(top = AppSpacing.blockGap),
                action = {
                    AppPrimaryButton(
                        text = stringResource(R.string.settings_search_clear_action),
                        onClick = overview.onClearSearch,
                    )
                },
            )
        }
    }
    groupSpecs.forEach { groupSpec ->
        item(
            key = "overview-group-${groupSpec.group.name}",
            contentType = "settings-category-group",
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
                        val category = categories.getValue(page)
                        SettingsEntryRow(
                            content = SettingsEntryRowContent(
                                title = category.title,
                                subtitle = category.subtitle,
                                leadingIcon = settingsPageLeadingIcon(category.page),
                            ),
                            onClick = { overview.onNavigate(SettingsPage.OVERVIEW, category.page) },
                            horizontalPadding = AppSettingsLayout.menuRowPaddingHorizontal,
                            modifier = Modifier
                                .heightIn(min = AppSettingsLayout.menuRowMinHeight)
                                .then(
                                    if (overview.focusTarget == category.page) {
                                        Modifier.focusRequester(overview.focusRequester)
                                    } else {
                                        Modifier
                                    },
                                ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SettingsOverviewSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val televisionOrKeyboardInput = rememberTelevisionOrKeyboardInput()
    val focusScope = rememberCoroutineScope()
    val requestInputFocus: () -> Unit = {
        focusScope.launch {
            if (!focusRequester.requestFocusBestEffort()) {
                focusManager.moveFocusOrClear()
            }
        }
    }
    AppOutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(focusRequester),
        label = stringResource(R.string.settings_search_label),
        placeholder = stringResource(R.string.settings_search_placeholder),
        leadingIcon = AppIcons.Search,
        trailingIcon = {
            if (query.isNotEmpty()) {
                AppFocusIconButton(
                    onClick = {
                        onQueryChange("")
                        requestInputFocus()
                        if (!televisionOrKeyboardInput) keyboardController?.show()
                    },
                    tooltip = stringResource(R.string.settings_search_clear),
                ) {
                    Icon(
                        imageVector = AppIcons.Close,
                        contentDescription = stringResource(R.string.settings_search_clear),
                        tint = appDesignPalette.textSecondary,
                        modifier = Modifier.size(AppIconSize.nav),
                    )
                }
            }
        },
        singleLine = true,
        shape = MaterialTheme.shapes.small,
        textStyle = AppTextStyles.body,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(
            onSearch = {
                keyboardController?.hide()
                if (!televisionOrKeyboardInput) {
                    focusManager.clearFocus()
                } else {
                    requestInputFocus()
                }
            },
        ),
    )
}
