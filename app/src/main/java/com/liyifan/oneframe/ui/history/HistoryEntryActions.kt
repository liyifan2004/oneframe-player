/*
[INPUT]: 依赖 domain 的 HistoryPolicy、HistoryProgressKind、HistoryRecord 与 HistoryStats
[OUTPUT]: 导出 isHistoryFinished、canMarkWatched、canResetProgress、rowProgressKind（返回同包 HistoryRowProgressKind）、statsRecords 与 historyStats
[POS]: ui/history 的纯规则层。已播完/未播完/已播放判定与统计全部委托 domain.HistoryPolicy（片尾 3 秒阈值、全长与自然播完归零一致）；HistoryViewModel 用 historyStats 刷新统计，HistoryRow 与 HistoryRowMenu 用 rowProgressKind、canMarkWatched 与 canResetProgress 决定行进度展示与菜单禁用态；行状态描述与提示文案由界面层经字符串资源解析。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.history

import com.liyifan.oneframe.domain.HistoryPolicy
import com.liyifan.oneframe.domain.HistoryProgressKind
import com.liyifan.oneframe.domain.HistoryRecord
import com.liyifan.oneframe.domain.HistoryStats

/** 已播完判定委托 HistoryPolicy：片尾 3 秒阈值、到达全长、自然播完归零与持久已看完标记均为已播完。 */
internal fun isHistoryFinished(
    positionMs: Long,
    durationMs: Long,
    isWatchedCompleted: Boolean = false,
): Boolean = HistoryPolicy.progressKind(
    positionMs = positionMs,
    durationMs = durationMs,
    isWatchedCompleted = isWatchedCompleted,
) == HistoryProgressKind.FINISHED

/** 标记为已播完仅对未播完条目可用；时长未知仍允许点击，由 ViewModel 提示时长未知。 */
internal fun canMarkWatched(
    positionMs: Long,
    durationMs: Long,
    isWatchedCompleted: Boolean = false,
): Boolean = !isHistoryFinished(positionMs, durationMs, isWatchedCompleted)

/** 重置观看进度对存在正进度、已播完或持久已看完标记的条目可用。 */
internal fun canResetProgress(
    positionMs: Long,
    durationMs: Long = 0L,
    isWatchedCompleted: Boolean = false,
): Boolean = positionMs > 0L || isHistoryFinished(positionMs, durationMs, isWatchedCompleted) || isWatchedCompleted

internal fun rowProgressKind(
    positionMs: Long,
    durationMs: Long,
    isWatchedCompleted: Boolean = false,
): HistoryRowProgressKind = when (
    HistoryPolicy.progressKind(
        positionMs = positionMs,
        durationMs = durationMs,
        isWatchedCompleted = isWatchedCompleted,
    )
) {
    HistoryProgressKind.FINISHED -> HistoryRowProgressKind.FINISHED
    HistoryProgressKind.IN_PROGRESS -> HistoryRowProgressKind.IN_PROGRESS
    HistoryProgressKind.PLAYED -> HistoryRowProgressKind.PLAYED
}

/** 统计摘要直接委托 HistoryPolicy，与筛选和行内进度展示保持同一语义。 */
internal fun statsRecords(records: List<HistoryRecord>): List<HistoryRecord> = records

internal fun historyStats(records: List<HistoryRecord>): HistoryStats = HistoryPolicy.stats(records)
