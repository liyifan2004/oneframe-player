/*
[INPUT]: 依赖 Compose foundation.layout（Column、Row、Spacer、fillMaxWidth、padding、width）、Material3.Text、platform.LocalDensity、ui.Modifier、semantics（heading、semantics）、text.style.TextOverflow、ui.res.pluralStringResource 与 R.plurals.history_date_header_count；依赖 domain.HistoryDateLabel 与 java.util.Locale；依赖 ui.theme（AppSpacing、AppTextStyles、appDesignPalette、tabular）
[OUTPUT]: 导出 HistoryDateHeader 可组合函数（日期分组标题：标签文本 + 复数条数说明，保留 heading 语义，字体倍率 ≥1.3× 时条数下移独占一行且日期允许两行省略）与 formatHistoryDateLabel 纯格式化函数（把 HistoryDateLabel 按调用方传入的中英文案与格式串渲染）与 internal shouldStackHistoryDateHeaderCount(fontScale) 纯规则
[POS]: ui/history 的播放历史日期分组标题行。HistoryScreen 的 HistoryList 在每个日期组条目之前插入该组件，并用资源文案经 formatHistoryDateLabel 生成日期标签；标签采用 AppTextStyles.heading 与 textPrimary、最多两行省略，复数条数采用 AppTextStyles.caption 等宽数字与 textSecondary；字体倍率 ≥1.3× 时条数下移到日期下方独占整行避免 320dp 2.0× 中文完整日期被截断。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.history

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.HistoryDateLabel
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.tabular
import java.util.Locale

internal const val HISTORY_DATE_HEADER_MAX_LABEL_LINES = 2
internal const val HISTORY_DATE_HEADER_MAX_COUNT_LINES = 2
private const val HISTORY_DATE_HEADER_STACK_FONT_SCALE = 1.3f

/** 字体倍率达到大字号档位（1.3×）时把条数下移到日期下方独占一行，保证 320dp 2.0× 中文日期完整可读。 */
internal fun shouldStackHistoryDateHeaderCount(fontScale: Float): Boolean = fontScale >= HISTORY_DATE_HEADER_STACK_FONT_SCALE

/** 把结构化日期标题按调用方提供的文案与格式串渲染；格式串占位符须与对应语言资源一致。 */
internal fun formatHistoryDateLabel(
    label: HistoryDateLabel,
    todayText: String,
    yesterdayText: String,
    unknownText: String,
    monthDayFormat: String,
    fullDateFormat: String,
): String = when (label) {
    HistoryDateLabel.Today -> todayText
    HistoryDateLabel.Yesterday -> yesterdayText
    HistoryDateLabel.Unknown -> unknownText
    is HistoryDateLabel.MonthDay -> String.format(
        Locale.ROOT,
        monthDayFormat,
        label.month,
        label.day,
    )
    is HistoryDateLabel.FullDate -> String.format(
        Locale.ROOT,
        fullDateFormat,
        label.year,
        label.month,
        label.day,
    )
}

@Composable
internal fun HistoryDateHeader(
    label: String,
    count: Int,
    modifier: Modifier = Modifier,
) {
    val palette = appDesignPalette
    val countText = pluralStringResource(
        R.plurals.history_date_header_count,
        count,
        count,
    )
    val stackCount = shouldStackHistoryDateHeaderCount(LocalDensity.current.fontScale)
    if (stackCount) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {
                    heading()
                }
                .padding(vertical = AppSpacing.tightGap),
        ) {
            Text(
                text = label,
                style = AppTextStyles.heading,
                color = palette.textPrimary,
                maxLines = HISTORY_DATE_HEADER_MAX_LABEL_LINES,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = countText,
                style = AppTextStyles.caption.tabular(),
                color = palette.textSecondary,
                maxLines = HISTORY_DATE_HEADER_MAX_COUNT_LINES,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = AppSpacing.tightGap),
            )
        }
    } else {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {
                    heading()
                }
                .padding(vertical = AppSpacing.tightGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = AppTextStyles.heading,
                color = palette.textPrimary,
                maxLines = HISTORY_DATE_HEADER_MAX_LABEL_LINES,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(AppSpacing.inlineGap))
            Text(
                text = countText,
                style = AppTextStyles.caption.tabular(),
                color = palette.textSecondary,
                maxLines = 1,
            )
        }
    }
}
