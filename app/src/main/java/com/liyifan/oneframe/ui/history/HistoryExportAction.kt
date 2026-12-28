/*
[INPUT]: 依赖 Compose runtime（Composable、getValue、rememberUpdatedState）、ui.Modifier、ui.res（pluralStringResource、stringResource）、semantics.stateDescription、R.string/R.plurals 的 history_* 字符串资源、ui.notice（AppNotice、LocalAppNoticeController）、ui.components（AppButton、AppButtonOptions、AppButtonVariant）；依赖同包 HistoryEntry、HistoryPlaylistExport、rememberHistoryPlaylistExport、historyPlaylistEntries
[OUTPUT]: 导出 HistoryPlaylistExportAction、rememberHistoryPlaylistExportAction 与 HistoryTopBarActions
[POS]: ui/history 的导出入口与顶栏操作层。rememberHistoryPlaylistExportAction 把当前可见历史条目快照交给导出协调器，导出成功/失败结果经 LocalAppNoticeController 投递全局提示；HistoryTopBarActions 在历史页有记录时渲染顶栏「清空」AppButton Neutral（textSecondary 中性文字按钮，页面正文破坏性触发器）与「导出」AppButton Ghost（accent 可点按文字），导出中或可见条目为空时禁用导出并用复数 stateDescription 播报范围。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.history

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.components.AppButton
import com.liyifan.oneframe.ui.components.AppButtonOptions
import com.liyifan.oneframe.ui.components.AppButtonVariant
import com.liyifan.oneframe.ui.notice.AppNotice
import com.liyifan.oneframe.ui.notice.LocalAppNoticeController

internal class HistoryPlaylistExportAction(
    val isExporting: Boolean,
    val onExportRequested: () -> Unit,
)

@Composable
internal fun rememberHistoryPlaylistExportAction(
    visibleEntries: List<HistoryEntry>,
): HistoryPlaylistExportAction {
    val noticeController = LocalAppNoticeController.current
    val playlistExport = rememberHistoryPlaylistExport(
        onMessage = { text ->
            noticeController.post(
                AppNotice.plain(id = HISTORY_EXPORT_RESULT_NOTICE_ID, text = text),
            )
        },
    )
    val sourceName = stringResource(R.string.history_export_source_name)
    val latestEntries by rememberUpdatedState(visibleEntries)
    return HistoryPlaylistExportAction(
        isExporting = playlistExport.isExporting,
        onExportRequested = {
            playlistExport.onExportRequested(sourceName, historyPlaylistEntries(latestEntries))
        },
    )
}

private const val HISTORY_EXPORT_RESULT_NOTICE_ID = "history-export-result"

@Composable
internal fun HistoryTopBarActions(
    hasEntries: Boolean,
    visibleEntryCount: Int,
    isExportingPlaylist: Boolean,
    onClearRequest: () -> Unit,
    onExportPlaylist: () -> Unit,
) {
    if (!hasEntries) return
    AppButton(
        text = stringResource(R.string.history_clear_action),
        onClick = onClearRequest,
        variant = AppButtonVariant.Neutral,
    )
    val exportEnabled = visibleEntryCount > 0 && !isExportingPlaylist
    val exportStateDescription = if (isExportingPlaylist) {
        stringResource(R.string.history_export_playlist_state_exporting)
    } else {
        pluralStringResource(
            R.plurals.history_export_playlist_state_description,
            visibleEntryCount,
            visibleEntryCount,
        )
    }
    AppButton(
        text = stringResource(R.string.history_export_action),
        onClick = onExportPlaylist,
        variant = AppButtonVariant.Ghost,
        options = AppButtonOptions(enabled = exportEnabled),
        modifier = Modifier.semantics { stateDescription = exportStateDescription },
    )
}
