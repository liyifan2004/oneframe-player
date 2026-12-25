/*
[INPUT]: 依赖 Compose foundation（Canvas、background、clip、layout）、Material3（Icon、Text）、runtime（Composable、getValue、remember）、ui（Alignment、Modifier、draw.clip、geometry、res.stringResource、semantics.contentDescription、text.style.TextOverflow）、R.string.playback_history_*、domain（PlaybackSessionRecord、PlaybackSessionSource）、ui.components.AppCard、ui.formatPlaybackTime 与 ui.theme（AppComponentTokens、AppIconSize、AppIcons、AppRadii、AppSpacing、AppTextStyles、Spacing、appDesignPalette、tabular）
[OUTPUT]: 导出 internal 可组合 PlaybackSessionCard（会话卡片起止时间、来源标签、区间分段高亮进度条、播完状态与区间摘要）
[POS]: ui/playbackhistory 的会话卡片视觉层。PlaybackHistoryScreen LazyColumn 逐次渲染；PlaybackSessionHeader 展示本地时间范围与来源，PlaybackSessionRanges 用 Canvas 按媒体时长比例绘制区间高亮，CompletedBadge/SessionCompletedBadge 统一播完与已看完徽标，不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.playbackhistory

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.PlaybackSessionRecord
import com.liyifan.oneframe.domain.PlaybackSessionSource
import com.liyifan.oneframe.ui.components.AppCard
import com.liyifan.oneframe.ui.formatPlaybackTime
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.tabular
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun PlaybackSessionCard(
    session: PlaybackSessionRecord,
    durationMs: Long,
    modifier: Modifier = Modifier,
) {
    val rangesSummary = rememberSessionRangesSummary(session)
    AppCard(modifier = modifier) {
        PlaybackSessionHeader(session = session)
        Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
        PlaybackSessionRanges(
            session = session,
            durationMs = durationMs,
            rangesSummary = rangesSummary,
        )
    }
}

@Composable
private fun PlaybackSessionHeader(session: PlaybackSessionRecord) {
    val palette = appDesignPalette
    val timePattern = stringResource(R.string.playback_history_session_time_format)
    val timeFormatter = remember(timePattern) {
        SimpleDateFormat(timePattern, Locale.getDefault())
    }
    val startText = remember(session.startedAt, timeFormatter) {
        timeFormatter.format(Date(session.startedAt.coerceAtLeast(0L)))
    }
    val endText = remember(session.endedAt, timeFormatter) {
        timeFormatter.format(Date(session.endedAt.coerceAtLeast(0L)))
    }
    val timeRange = stringResource(
        R.string.playback_history_session_time_range_format,
        startText,
        endText,
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = timeRange,
                style = AppTextStyles.item,
                color = palette.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(Spacing.s4))
            SessionSourceTag(source = session.source)
        }
        Spacer(Modifier.size(Spacing.s8))
        SessionCompletedBadge(completed = session.completed)
    }
}

@Composable
private fun rememberSessionRangesSummary(session: PlaybackSessionRecord): String {
    val rangePattern = stringResource(R.string.playback_history_session_range_format)
    val rangeSeparator = stringResource(R.string.playback_history_session_range_separator)
    return remember(session.ranges, rangePattern, rangeSeparator) {
        session.ranges.joinToString(separator = rangeSeparator) { range ->
            String.format(
                Locale.getDefault(),
                rangePattern,
                formatPlaybackTime(range.startMs),
                formatPlaybackTime(range.endMs),
            )
        }
    }
}

@Composable
private fun PlaybackSessionRanges(
    session: PlaybackSessionRecord,
    durationMs: Long,
    rangesSummary: String,
) {
    val palette = appDesignPalette
    val rangesDescription = stringResource(
        R.string.playback_history_session_ranges_description,
        rangesSummary,
    )
    Text(
        text = stringResource(R.string.playback_history_session_ranges_label),
        style = AppTextStyles.caption,
        color = palette.textSecondary,
    )
    Spacer(Modifier.height(Spacing.s8))
    if (durationMs > 0L) {
        SessionRangeBar(
            session = session,
            durationMs = durationMs,
            contentDescription = rangesDescription,
        )
    } else {
        Text(
            text = stringResource(R.string.playback_history_duration_unknown),
            style = AppTextStyles.caption,
            color = palette.textTertiary,
        )
    }
    if (rangesSummary.isNotBlank()) {
        Spacer(Modifier.height(Spacing.s8))
        Text(
            text = rangesSummary,
            style = AppTextStyles.caption.tabular(),
            color = palette.textSecondary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SessionRangeBar(
    session: PlaybackSessionRecord,
    durationMs: Long,
    contentDescription: String,
) {
    val palette = appDesignPalette
    val shape = RoundedCornerShape(AppRadii.small)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(AppComponentTokens.ProgressHeight * 2f)
            .clip(shape)
            .background(palette.surfaceSunken)
            .semantics { this.contentDescription = contentDescription },
    ) {
        val total = durationMs.toFloat()
        if (total <= 0f) return@Canvas
        val width = size.width
        val height = size.height
        for (range in session.ranges) {
            val startRatio = range.startMs.coerceIn(0L, durationMs).toFloat() / total
            val endRatio = range.endMs.coerceIn(0L, durationMs).toFloat() / total
            if (endRatio <= startRatio) continue
            val startX = startRatio * width
            val segmentWidth = ((endRatio - startRatio) * width).coerceAtLeast(2f)
            drawRect(
                color = palette.accent,
                topLeft = Offset(startX, 0f),
                size = Size(segmentWidth.coerceAtMost(width - startX), height),
            )
        }
    }
}

@Composable
internal fun CompletedBadge(completed: Boolean) {
    val palette = appDesignPalette
    val shape = RoundedCornerShape(AppRadii.small)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(palette.surfaceSunken)
            .padding(horizontal = Spacing.s8, vertical = Spacing.s4),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s4),
    ) {
        if (completed) {
            Icon(
                imageVector = AppIcons.Check,
                contentDescription = null,
                tint = palette.textPrimary,
                modifier = Modifier.size(AppIconSize.inline),
            )
        }
        Text(
            text = stringResource(
                if (completed) R.string.playback_history_watched else R.string.playback_history_unwatched,
            ),
            style = AppTextStyles.micro,
            color = if (completed) palette.textPrimary else palette.textSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun SessionCompletedBadge(completed: Boolean) {
    val palette = appDesignPalette
    Text(
        text = stringResource(
            if (completed) R.string.playback_history_session_completed else R.string.playback_history_session_incomplete,
        ),
        style = AppTextStyles.caption,
        color = if (completed) palette.textPrimary else palette.textSecondary,
        maxLines = 1,
    )
}

@Composable
private fun SessionSourceTag(source: PlaybackSessionSource) {
    val palette = appDesignPalette
    val shape = RoundedCornerShape(AppRadii.small)
    val label = stringResource(
        when (source) {
            PlaybackSessionSource.MANUAL -> R.string.playback_history_source_manual
            PlaybackSessionSource.AUTO_RESUME -> R.string.playback_history_source_auto_resume
            PlaybackSessionSource.QUEUE_NEXT -> R.string.playback_history_source_queue_next
        },
    )
    Text(
        text = label,
        style = AppTextStyles.micro,
        color = palette.textSecondary,
        maxLines = 1,
        modifier = Modifier
            .clip(shape)
            .background(palette.surfaceSunken)
            .padding(horizontal = Spacing.s8, vertical = Spacing.s4),
    )
}
