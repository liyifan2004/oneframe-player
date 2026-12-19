/*
[INPUT]: 依赖 Compose foundation（Column/Row/Spacer/fillMaxWidth/height）、Material3（Text）、ui.components（AppBottomSheet、AppButton、AppButtonVariant、rememberTelevisionOrKeyboardInput、restoreFocusOrFallback）、platform.LocalDensity、runtime（DisposableEffect、rememberUpdatedState）、ui.platform.LocalFocusManager、domain.ScreenLayoutPolicy、semantics（liveRegion、paneTitle、stateDescription、heading）、ui.res.pluralStringResource/stringResource 与 R.string/R.plurals 的 folder_* 字符串资源；依赖 ui.theme（AppTextStyles、Spacing、appDesignPalette）；依赖同包 PendingPlaylistImport
[OUTPUT]: 导出 internal 可组合 PlaylistImportConfirmDialog（播放列表导入确认底部弹层）与 unmatchedPreviewTitles 纯规则
[POS]: ui/folder 的播放列表导入确认弹层。FolderRoute 在 pendingImport 非空时挂载，经 W0 AppBottomSheet 呈现（可下滑关闭等于取消，内容由弹层自身滚动容器承载）；按复数资源逐行展示匹配/未匹配/重复跳过数量摘要，各行在合并语义的单一 polite liveRegion 容器中渲染而不使用硬编码换行拼接，显示文件名兜底匹配数量与最多 5 条未匹配条目标题（每条允许两行省略，长文件名与大字号可辨）便于核对，并保留顺序播放说明；超大字号（≥1.5×）时未匹配标题折叠为前 2 条并把其余计入「还有 N 条」；底部按钮经 W0 AppButton 呈现取消（secondary）与开始播放（primary），两按钮等宽并携带复数状态描述，标题 heading、正文 body；弹层销毁时在 TV/键盘输入下经父窗口归还队列菜单触发焦点。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.ScreenLayoutPolicy
import com.liyifan.oneframe.ui.components.AppBottomSheet
import com.liyifan.oneframe.ui.components.AppButton
import com.liyifan.oneframe.ui.components.AppButtonVariant
import com.liyifan.oneframe.ui.components.rememberTelevisionOrKeyboardInput
import com.liyifan.oneframe.ui.components.restoreFocusOrFallback
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

/** 超大字号下折叠未匹配标题预览，保留前 2 条并把其余计入「还有 N 条」。 */
internal fun unmatchedPreviewTitles(unmatchedTitles: List<String>, largeFont: Boolean): List<String> = if (largeFont) unmatchedTitles.take(2) else unmatchedTitles

@Composable
internal fun PlaylistImportConfirmDialog(
    pending: PendingPlaylistImport,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    returnFocusRequester: FocusRequester? = null,
) {
    val palette = appDesignPalette
    val title = if (pending.unmatchedCount > 0) {
        stringResource(R.string.folder_playlist_import_partial_title)
    } else {
        stringResource(R.string.folder_playlist_import_title)
    }
    val paneTitleText = stringResource(R.string.folder_playlist_import_confirm_pane_title)
    val matchedLine = pluralStringResource(
        R.plurals.folder_playlist_import_matched_count,
        pending.matchedCount,
        pending.matchedCount,
    )
    val unmatchedLine = if (pending.unmatchedCount > 0) {
        pluralStringResource(
            R.plurals.folder_playlist_import_unmatched_suffix,
            pending.unmatchedCount,
            pending.unmatchedCount,
        )
    } else {
        null
    }
    val duplicateLine = if (pending.duplicateCount > 0) {
        pluralStringResource(
            R.plurals.folder_playlist_import_duplicate_skipped,
            pending.duplicateCount,
            pending.duplicateCount,
        )
    } else {
        null
    }
    val fallbackLine = if (pending.fileNameMatchedCount > 0) {
        pluralStringResource(
            R.plurals.folder_playlist_import_fallback_note_format,
            pending.fileNameMatchedCount,
            pending.fileNameMatchedCount,
        )
    } else {
        null
    }
    val summaryLines = listOfNotNull(
        matchedLine,
        fallbackLine,
        unmatchedLine,
        duplicateLine,
    )
    val unmatchedListTitle = if (pending.unmatchedTitles.isNotEmpty()) {
        stringResource(R.string.folder_playlist_import_unmatched_list_title)
    } else {
        null
    }
    val largeFont = LocalDensity.current.fontScale >= ScreenLayoutPolicy.THEME_GRID_LARGE_FONT_SCALE
    val previewUnmatchedTitles = unmatchedPreviewTitles(pending.unmatchedTitles, largeFont)
    val unmatchedMoreCount = (pending.unmatchedCount - previewUnmatchedTitles.size)
        .coerceAtLeast(0)
    val unmatchedMoreLine = if (unmatchedMoreCount > 0) {
        pluralStringResource(
            R.plurals.folder_playlist_import_unmatched_more_format,
            unmatchedMoreCount,
            unmatchedMoreCount,
        )
    } else {
        null
    }
    val confirmNote = stringResource(R.string.folder_playlist_import_confirm_note)
    val confirmStateDescription = pluralStringResource(
        R.plurals.folder_playlist_import_start_state_description,
        pending.matchedCount,
        pending.matchedCount,
    )
    val confirmText = stringResource(R.string.folder_playlist_import_start)
    val dismissStateDescription = stringResource(R.string.folder_playlist_import_dismiss_state_description)
    val cancelText = stringResource(R.string.folder_cancel)
    val parentFocusManager = LocalFocusManager.current
    val televisionOrKeyboardInput = rememberTelevisionOrKeyboardInput()
    val currentReturnFocusRequester by rememberUpdatedState(returnFocusRequester)
    val currentTelevisionOrKeyboardInput by rememberUpdatedState(televisionOrKeyboardInput)
    AppBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.semantics { paneTitle = paneTitleText },
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = title,
                style = AppTextStyles.title,
                color = palette.textPrimary,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(Spacing.s8))
            Column(
                modifier = Modifier.semantics(mergeDescendants = true) {
                    liveRegion = LiveRegionMode.Polite
                },
                verticalArrangement = Arrangement.spacedBy(Spacing.s4),
            ) {
                summaryLines.forEach { line ->
                    Text(
                        text = line,
                        style = AppTextStyles.body,
                        color = palette.textPrimary,
                    )
                }
            }
            if (unmatchedListTitle != null) {
                Spacer(Modifier.height(Spacing.s8))
                Text(
                    text = unmatchedListTitle,
                    style = AppTextStyles.label,
                    color = palette.textSecondary,
                )
                previewUnmatchedTitles.forEach { unmatchedTitle ->
                    Text(
                        text = unmatchedTitle,
                        style = AppTextStyles.caption,
                        color = palette.textTertiary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (unmatchedMoreLine != null) {
                    Text(
                        text = unmatchedMoreLine,
                        style = AppTextStyles.caption,
                        color = palette.textTertiary,
                    )
                }
            }
            Spacer(Modifier.height(Spacing.s8))
            Text(
                text = confirmNote,
                style = AppTextStyles.caption,
                color = palette.textTertiary,
            )
            Spacer(Modifier.height(Spacing.s12))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
            ) {
                AppButton(
                    text = cancelText,
                    onClick = onDismiss,
                    variant = AppButtonVariant.Secondary,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { stateDescription = dismissStateDescription },
                )
                AppButton(
                    text = confirmText,
                    onClick = onConfirm,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { stateDescription = confirmStateDescription },
                )
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            if (!currentTelevisionOrKeyboardInput) return@onDispose
            val requester = currentReturnFocusRequester ?: return@onDispose
            parentFocusManager.restoreFocusOrFallback(requester)
        }
    }
}
