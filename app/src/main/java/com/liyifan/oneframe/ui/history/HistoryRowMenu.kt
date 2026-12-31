/*
[INPUT]: 依赖 androidx.annotation.StringRes、Compose foundation.layout.Box 与 size、Material3（Icon、LocalContentColor、Text）、ui.graphics.vector.ImageVector、semantics.stateDescription、ui.focus（FocusRequester、focusRequester）、runtime.remember、ui.res.stringResource 与 R.string 的 history_* 与 playback_history_* 字符串资源、domain（PlaybackHistoryPolicy、MediaWatchStatusPolicy）、ui.formatDuration；依赖 ui.theme（AppIconSize、AppIcons、AppTextStyles、appDesignPalette）；依赖 ui.components（AppIconButton、AppIconButtonOptions、AppDropdownMenu、AppDropdownMenuItem）；依赖同包 canMarkWatched、canResetProgress
[OUTPUT]: 导出 internal 可组合函数 HistoryRowMenu（行尾 AppIconButton 更多操作按钮 + AppDropdownMenu/AppDropdownMenuItem 菜单）
[POS]: ui/history 的行尾操作菜单层。HistoryRow 挂载它承载收藏/取消收藏（Star/StarBorder）、「播放记录」（History，仅正 mediaId 展示）、「标记为已播完」（CheckCircle，已播完禁用）、「重置观看进度（清零并移出）」（RotateCcw，无进度且未播完禁用，danger 破坏项）、「隐藏此媒体」（VisibilityOff）与 danger 破坏项「移出历史（保留进度）」（DeleteOutline）；更多操作按钮 hint 带媒体标题，行进度经 stateDescription 播报当前播放进度（「看到 时间」或「已播放」，不播报已播完标签），菜单关闭后经 returnFocusRequester 归还触发按钮，菜单项文字统一 AppTextStyles.body 并继承菜单项语义色，不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.history

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.MediaWatchStatusPolicy
import com.liyifan.oneframe.domain.PlaybackHistoryPolicy
import com.liyifan.oneframe.ui.components.AppDropdownMenu
import com.liyifan.oneframe.ui.components.AppDropdownMenuItem
import com.liyifan.oneframe.ui.components.AppIconButton
import com.liyifan.oneframe.ui.components.AppIconButtonOptions
import com.liyifan.oneframe.ui.formatDuration
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.appDesignPalette

@Composable
internal fun HistoryRowMenu(
    title: String,
    positionMs: Long,
    durationMs: Long,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onMarkWatched: () -> Unit,
    onResetProgress: () -> Unit,
    onHide: () -> Unit,
    onRemove: () -> Unit,
    isWatchedCompleted: Boolean = false,
    onOpenPlaybackHistory: () -> Unit = {},
    mediaId: Long = 0L,
) {
    val markWatchedEnabled = canMarkWatched(positionMs, durationMs, isWatchedCompleted)
    val resetEnabled = canResetProgress(positionMs, durationMs, isWatchedCompleted)
    val moreActionsLabel = stringResource(R.string.history_more_actions_format, title)
    val progressPositionMs = MediaWatchStatusPolicy.currentPlaybackPositionMs(
        positionMs = positionMs,
        durationMs = durationMs,
        lastPlayedAt = null,
    )
    val progressStateLabel = if (progressPositionMs > 0L) {
        stringResource(
            R.string.history_progress_watched,
            formatDuration(progressPositionMs),
        )
    } else {
        stringResource(R.string.history_state_played)
    }
    val triggerFocusRequester = remember { FocusRequester() }
    val dismissAndRun: (() -> Unit) -> (() -> Unit) = { action ->
        {
            onExpandedChange(false)
            action()
        }
    }
    Box {
        AppIconButton(
            icon = AppIcons.MoreVert,
            hint = moreActionsLabel,
            onClick = { onExpandedChange(true) },
            modifier = Modifier
                .focusRequester(triggerFocusRequester)
                .semantics { stateDescription = progressStateLabel },
            options = AppIconButtonOptions(),
        )
        AppDropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) },
            returnFocusRequester = triggerFocusRequester,
        ) {
            HistoryMenuItem(
                textRes = if (isFavorite) R.string.history_favorite_remove else R.string.history_favorite_add,
                icon = if (isFavorite) AppIcons.Star else AppIcons.StarBorder,
                tone = if (isFavorite) HistoryMenuItemTone.ACCENT else HistoryMenuItemTone.NORMAL,
                onClick = dismissAndRun(onToggleFavorite),
            )
            if (PlaybackHistoryPolicy.isEntryAvailableForMedia(mediaId)) {
                HistoryMenuItem(
                    textRes = R.string.playback_history_entry,
                    icon = AppIcons.History,
                    onClick = dismissAndRun(onOpenPlaybackHistory),
                )
            }
            HistoryMenuItem(
                textRes = R.string.history_mark_watched,
                icon = AppIcons.CheckCircle,
                enabled = markWatchedEnabled,
                onClick = dismissAndRun(onMarkWatched),
            )
            HistoryMenuItem(
                textRes = R.string.history_action_reset_progress,
                icon = AppIcons.RotateCcw,
                enabled = resetEnabled,
                tone = HistoryMenuItemTone.DESTRUCTIVE,
                onClick = dismissAndRun(onResetProgress),
            )
            HistoryMenuItem(
                textRes = R.string.history_hide_media,
                icon = AppIcons.VisibilityOff,
                onClick = dismissAndRun(onHide),
            )
            HistoryMenuItem(
                textRes = R.string.history_action_remove_from_history,
                icon = AppIcons.DeleteOutline,
                tone = HistoryMenuItemTone.DESTRUCTIVE,
                onClick = dismissAndRun(onRemove),
            )
        }
    }
}

/** 菜单项语气：普通、强调（图标取强调色）、破坏（danger 语义）。 */
private enum class HistoryMenuItemTone { NORMAL, ACCENT, DESTRUCTIVE }

@Composable
private fun HistoryMenuItem(
    @StringRes textRes: Int,
    icon: ImageVector,
    onClick: () -> Unit,
    enabled: Boolean = true,
    tone: HistoryMenuItemTone = HistoryMenuItemTone.NORMAL,
) {
    val palette = appDesignPalette
    AppDropdownMenuItem(
        text = {
            Text(
                text = stringResource(textRes),
                style = AppTextStyles.body,
            )
        },
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (tone == HistoryMenuItemTone.ACCENT) palette.accent else LocalContentColor.current,
                modifier = Modifier.size(AppIconSize.control),
            )
        },
        enabled = enabled,
        destructive = tone == HistoryMenuItemTone.DESTRUCTIVE,
        onClick = onClick,
    )
}
