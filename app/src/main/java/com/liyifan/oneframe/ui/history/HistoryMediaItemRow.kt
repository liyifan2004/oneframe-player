/*
[INPUT]: 依赖 Compose foundation 布局（Spacer、size、width）、Material3（Icon、Text）、runtime（Composable、getValue、mutableStateOf、remember、setValue）、ui.Modifier、ui.res.stringResource 与 R.string.history_* 资源、ui.text.style.TextOverflow、ui.theme（AppIconSize、AppIcons、AppTextStyles、Spacing、appDesignPalette）、ui.components.MediaListRow、ui.formatDuration、domain（HistoryPolicy、MediaSearchPolicy、MediaWatchStatusPolicy）；依赖同包 HistoryEntry、HistoryRowMenu
[OUTPUT]: 导出 internal HistoryRow（经共享 MediaListRow 渲染历史媒体行，尾部挂 HistoryRowMenu，直接回调标记为已播完、重置观看进度与打开播放记录，不弹出确认框）
[POS]: ui/history 的历史媒体行层。HistoryScreen 的 HistoryList 逐条调用它；标题、位置与收藏星标经共享 MediaListRow 统一渲染，续播进度与状态文案统一经 MediaWatchStatusPolicy.currentPlaybackPositionMs 展示当前播放进度（已是「看到 时间」、无有效进度为「已播放」，不再展示已播完标签）经 progressFraction 回到缩略图底部进度条，并经 history_row_meta_format 资源模板与位置连接为单行，使用 caption 字阶与 textSecondary 颜色；长按菜单收纳收藏/标记已播完/重置观看进度/隐藏/移出历史（全部直接执行并经全局撤销提示兜底），紧凑堆叠由 HistoryList 计算的 stackActions 传入，首项焦点经 mainRowModifier 挂在可点击主体行上；HistoryScreen.kt 保留页面装配与首焦逻辑。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.history

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.HistoryPolicy
import com.liyifan.oneframe.domain.MediaSearchPolicy
import com.liyifan.oneframe.domain.MediaWatchStatusPolicy
import com.liyifan.oneframe.ui.components.MediaListRow
import com.liyifan.oneframe.ui.formatDuration
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

@Composable
internal fun HistoryRow(
    entry: HistoryEntry,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onMarkWatched: () -> Unit,
    onResetProgress: () -> Unit,
    onHide: () -> Unit,
    onRemove: () -> Unit,
    onOpenPlaybackHistory: () -> Unit = {},
    modifier: Modifier = Modifier,
    firstEntryFocusModifier: Modifier = Modifier,
    stackActions: Boolean = false,
) {
    val palette = appDesignPalette
    val item = entry.item
    var menuExpanded by remember { mutableStateOf(false) }
    val durationMs = item.durationMs
    val progressPositionMs = MediaWatchStatusPolicy.currentPlaybackPositionMs(
        positionMs = item.positionMs,
        durationMs = durationMs,
        lastPlayedAt = item.lastPlayedAt,
    )
    val progress = HistoryPolicy.progressFraction(progressPositionMs, durationMs)
    val locationLabel = if (entry.isRootLocation) {
        stringResource(R.string.history_location_root)
    } else {
        MediaSearchPolicy.buildLocationLabel(entry.folderName, item.parentPath)
    }
    val progressText = if (progressPositionMs > 0L) {
        stringResource(
            R.string.history_progress_watched,
            formatDuration(progressPositionMs),
        )
    } else {
        stringResource(R.string.history_progress_played)
    }
    val metaText = stringResource(R.string.history_row_meta_format, locationLabel, progressText)
    MediaListRow(
        title = item.title,
        uri = item.uri,
        mediaType = item.mediaType,
        onClick = onClick,
        modifier = modifier,
        durationMs = durationMs,
        progressFraction = progress,
        stackActions = stackActions,
        onClickLabel = stringResource(R.string.history_play_action),
        titleAdornment = if (item.isFavorite) {
            {
                Spacer(Modifier.width(Spacing.s4))
                Icon(
                    imageVector = AppIcons.Star,
                    contentDescription = stringResource(R.string.history_favorite_indicator),
                    tint = palette.accent,
                    modifier = Modifier.size(AppIconSize.inline),
                )
            }
        } else {
            null
        },
        subtitle = {
            Text(
                text = metaText,
                style = AppTextStyles.caption,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailing = {
            HistoryRowMenu(
                title = item.title,
                positionMs = item.positionMs,
                durationMs = durationMs,
                expanded = menuExpanded,
                onExpandedChange = { menuExpanded = it },
                isFavorite = item.isFavorite,
                onToggleFavorite = onToggleFavorite,
                onMarkWatched = onMarkWatched,
                onResetProgress = onResetProgress,
                onHide = onHide,
                onRemove = onRemove,
                isWatchedCompleted = item.isWatchedCompleted,
                onOpenPlaybackHistory = onOpenPlaybackHistory,
                mediaId = item.id,
            )
        },
        mainRowModifier = firstEntryFocusModifier,
    )
}
