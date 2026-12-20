/*
[INPUT]: 依赖 Compose foundation（FlowRow/布局/selectableGroup）、Material3（MaterialTheme）、ui.res.stringResource 与 R.string 搜索筛选资源、ui.components（ChoiceChip、FilterToggleChip、TagFilterChip）、ui.theme、domain（MediaSearchFilter、TagSummary）
[OUTPUT]: 导出内部 FilterChips 横向筛选行与 mediaSearchFilterLabel 可组合标签映射
[POS]: ui/search 的筛选控件层。FilterChips 以 FlowRow 换行（横向与纵向间距均 8dp）渲染共享 TagFilterChip（固定行首，内部经 AppDropdownMenu + AppDropdownMenuItem 获得统一焦点环）＋类型单选芯片（内层 selectableGroup 单选组）＋共享 FilterToggleChip 收藏开关（toggleable Role.Switch，不重复 stateDescription），避免窄屏裁切；全部芯片 48dp 最小触达；只接受状态与回调，不持有业务状态；全部用户可见文案取自共享组件资源与 strings_search 中英资源。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.MediaSearchFilter
import com.liyifan.oneframe.domain.TagSummary
import com.liyifan.oneframe.ui.components.ChoiceChip
import com.liyifan.oneframe.ui.components.FilterToggleChip
import com.liyifan.oneframe.ui.components.TagFilterChip
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.Spacing

@Composable
internal fun mediaSearchFilterLabel(filter: MediaSearchFilter): String = when (filter) {
    MediaSearchFilter.ALL -> stringResource(R.string.search_filter_all)
    MediaSearchFilter.VIDEO -> stringResource(R.string.search_filter_video)
    MediaSearchFilter.AUDIO -> stringResource(R.string.search_filter_audio)
    MediaSearchFilter.UNFINISHED -> stringResource(R.string.search_filter_unfinished)
    MediaSearchFilter.FAVORITES -> stringResource(R.string.search_filter_favorites)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FilterChips(
    selected: MediaSearchFilter,
    favoritesOnly: Boolean,
    tags: List<TagSummary>,
    selectedTagId: Long?,
    onSelect: (MediaSearchFilter) -> Unit,
    onToggleFavoritesOnly: () -> Unit,
    onTagFilterChange: (Long?) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
        verticalArrangement = Arrangement.spacedBy(Spacing.s8),
    ) {
        if (tags.isNotEmpty() || selectedTagId != null) {
            TagFilterChip(
                tags = tags,
                selectedTagId = selectedTagId,
                onTagFilterChange = onTagFilterChange,
            )
        }
        FlowRow(
            modifier = Modifier.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
            verticalArrangement = Arrangement.spacedBy(Spacing.s8),
        ) {
            MediaSearchFilter.entries
                .filter { filter -> filter != MediaSearchFilter.FAVORITES }
                .forEach { filter ->
                    ChoiceChip(
                        text = mediaSearchFilterLabel(filter),
                        selected = filter == selected,
                        onClick = { onSelect(filter) },
                        modifier = Modifier.heightIn(min = AppComponentTokens.TouchTarget),
                    )
                }
        }
        FilterToggleChip(
            text = stringResource(R.string.search_filter_favorites),
            checked = favoritesOnly,
            onCheckedChange = { onToggleFavoritesOnly() },
        )
    }
}
