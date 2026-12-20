/*
[INPUT]: 无外部依赖（纯枚举）
[OUTPUT]: 导出 internal enum class HistoryRowProgressKind（FINISHED、IN_PROGRESS、PLAYED）
[POS]: ui/history 的行进度展示分组。HistoryEntryActions.rowProgressKind 将 domain.HistoryProgressKind 映射到本枚举，HistoryMediaItemRow 与 HistoryRowMenu 据此选择进度文案与状态描述。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.history

/** 播放历史行进度展示分组：已播完、未播完、已播放（时长未知）。 */
internal enum class HistoryRowProgressKind {
    FINISHED,
    IN_PROGRESS,
    PLAYED,
}
