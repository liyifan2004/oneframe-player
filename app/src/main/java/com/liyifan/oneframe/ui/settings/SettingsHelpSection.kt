/*
[INPUT]: 依赖 Compose foundation（Arrangement、Column、Spacer、fillMaxWidth、height、focusGroup、focusable、indication、interaction.MutableInteractionSource）、Material3（MaterialTheme、Text）、runtime（Composable、remember）、ui.Modifier、ui.res.stringResource 与 R.string 的 settings_help_* 字符串资源、ui.text.style.TextOverflow、ui.theme（AppTextStyles、Spacing、appDesignPalette、rememberAppFocusIndicationForShape）
[OUTPUT]: 导出 SettingsHelpSection(firstEntryModifier) 可组合函数
[POS]: ui/settings 的帮助与功能说明页内容。直接铺陈在页面背景上，不再包外层卡片；按功能分区列出入库导入、播放手势、字幕音轨、搜索筛选、历史收藏、标签隐藏、备份清理与系统入口的 1–2 句可执行说明，全部文案取自 strings_settings 中英资源；只读静态内容，不持有状态。导语与正文使用 AppTextStyles.body textSecondary，条目之间以 Spacing.s16 留白分层，条目标题使用 AppTextStyles.item textPrimary。每个说明条目经共享 MutableInteractionSource + rememberAppFocusIndicationForShape 绘制可见焦点环并以 focusable(interactionSource) 可聚焦，位于 focusGroup 中供 TV 遥控器/键盘逐项移动焦点并带动外层列表滚动；条目在 focusable 前声明 semantics(mergeDescendants = true) 并将 heading 语义挂在合并后的焦点节点，使读屏聚焦时一次朗读标题与正文且标题 heading 不重复；首条接收外部焦点修饰符供页面初始聚焦。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndicationForShape

@Composable
internal fun SettingsHelpSection(firstEntryModifier: Modifier = Modifier) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .focusGroup(),
        verticalArrangement = Arrangement.spacedBy(Spacing.s16),
    ) {
        Text(
            text = stringResource(R.string.settings_help_intro),
            style = AppTextStyles.body,
            color = appDesignPalette.textSecondary,
        )
        HelpEntry(
            title = stringResource(R.string.settings_help_import_title),
            body = stringResource(R.string.settings_help_import_body),
            modifier = firstEntryModifier,
        )
        HelpEntry(
            title = stringResource(R.string.settings_help_playback_title),
            body = stringResource(R.string.settings_help_playback_body),
        )
        HelpEntry(
            title = stringResource(R.string.settings_help_subtitles_title),
            body = stringResource(R.string.settings_help_subtitles_body),
        )
        HelpEntry(
            title = stringResource(R.string.settings_help_search_title),
            body = stringResource(R.string.settings_help_search_body),
        )
        HelpEntry(
            title = stringResource(R.string.settings_help_history_favorites_title),
            body = stringResource(R.string.settings_help_history_favorites_body),
        )
        HelpEntry(
            title = stringResource(R.string.settings_help_tags_hidden_title),
            body = stringResource(R.string.settings_help_tags_hidden_body),
        )
        HelpEntry(
            title = stringResource(R.string.settings_help_backup_cleanup_title),
            body = stringResource(R.string.settings_help_backup_cleanup_body),
        )
        HelpEntry(
            title = stringResource(R.string.settings_help_system_title),
            body = stringResource(R.string.settings_help_system_body),
        )
    }
}

@Composable
private fun HelpEntry(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focusIndication = rememberAppFocusIndicationForShape(shape = MaterialTheme.shapes.small)
    Column(
        modifier = modifier
            .semantics(mergeDescendants = true) { heading() }
            .indication(interactionSource = interactionSource, indication = focusIndication)
            .focusable(interactionSource = interactionSource),
    ) {
        Text(
            text = title,
            style = AppTextStyles.item,
            color = appDesignPalette.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(Spacing.s4))
        Text(
            text = body,
            style = AppTextStyles.body,
            color = appDesignPalette.textSecondary,
        )
    }
}
