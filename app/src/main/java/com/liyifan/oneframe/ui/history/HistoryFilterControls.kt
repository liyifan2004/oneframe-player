/*
[INPUT]: 依赖 Compose foundation（Column、FlowRow、fillMaxWidth、selection.selectableGroup）、runtime.Composable、ui.Modifier、ui.res.stringResource 与 R.string 的 history_* 字符串资源；依赖 ui.components（ChoiceChip、TagFilterChip）、ui.theme（AppSpacing、Spacing）、domain（HistoryFilter、TagSummary）
[OUTPUT]: 导出内部可组合 HistoryFilterChips 与 historyFilterLabel
[POS]: ui/history 的筛选控件层。HistoryFilterChips 以 Column 分组（组间距 8dp）渲染共享 TagFilterChip 标签下拉入口（独立一行 FlowRow，无标签且未选中标签时隐藏）与 FlowRow 换行的类型单选芯片（全部/视频/音频/收藏/未播完，selectableGroup 单选组、芯片间距与行距 8dp、ChoiceChip 自带 48dp 热区）；共享标签芯片角色、操作提示、标签计数与焦点归还统一由 ui.components 提供；只接受状态与回调，不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.HistoryFilter
import com.liyifan.oneframe.domain.TagSummary
import com.liyifan.oneframe.ui.components.ChoiceChip
import com.liyifan.oneframe.ui.components.TagFilterChip
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.Spacing

@Composable
internal fun historyFilterLabel(filter: HistoryFilter): String = stringResource(
    when (filter) {
        HistoryFilter.ALL -> R.string.history_filter_all
        HistoryFilter.VIDEO -> R.string.history_filter_video
        HistoryFilter.AUDIO -> R.string.history_filter_audio
        HistoryFilter.FAVORITE -> R.string.history_filter_favorite
        HistoryFilter.UNFINISHED -> R.string.history_filter_unfinished
    },
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HistoryFilterChips(
    selected: HistoryFilter,
    tags: List<TagSummary>,
    selectedTagId: Long?,
    onSelect: (HistoryFilter) -> Unit,
    onTagFilterChange: (Long?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.s8),
    ) {
        if (tags.isNotEmpty() || selectedTagId != null) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
                verticalArrangement = Arrangement.spacedBy(Spacing.s8),
            ) {
                TagFilterChip(
                    tags = tags,
                    selectedTagId = selectedTagId,
                    onTagFilterChange = onTagFilterChange,
                )
            }
        }
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
            verticalArrangement = Arrangement.spacedBy(Spacing.s8),
        ) {
            HistoryFilter.entries.forEach { filter ->
                ChoiceChip(
                    text = historyFilterLabel(filter),
                    selected = filter == selected,
                    onClick = { onSelect(filter) },
                )
            }
        }
    }
}
