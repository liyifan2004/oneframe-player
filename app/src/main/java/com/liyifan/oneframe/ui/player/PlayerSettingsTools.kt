/*
[INPUT]: 依赖 Compose foundation（Arrangement、Column、IntrinsicSize、Row、Spacer、fillMaxHeight、fillMaxWidth、height、heightIn、size）、Material3（Icon、Text）、runtime.Composable、ui.res.stringResource、ui.semantics（disabled、semantics、stateDescription）、ui.graphics.vector.ImageVector、R.string 的 player_settings_*、player_*、player_capture_*、player_record_*、player_share_*、player_open_* 资源；依赖同包 PlayerSettingsState、PlayerSettingsCallbacks、PlayerSettingsSheetContent、PlayerMediaSharePolicy、PlayerSheetSectionTitle 与 ui.components（AppCard、rememberTelevisionDevice）、ui.theme（AppComponentTokens、AppIconSize、AppIcons、AppSpacing、AppTextStyles、Spacing、appDesignPalette）
[OUTPUT]: 导出 internal 可组合 PlayerToolsSection、PLAYER_TOOL_GRID_COLUMNS 与纯规则 playerToolGridRows/playerToolGridRowsByGroup
[POS]: ui/player 播放设置面板的媒体工具分区：按功能成组（逐帧、保存画面/录制屏幕、分享时间点/分享文件、外部打开）经两列等宽网格排布为可点击 AppCard，图标与可换行文字居中；TV 与音频按条件隐藏不适用工具，外部临时媒体与网络直链文案由 PlayerMediaSharePolicy 决定。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.components.AppCard
import com.liyifan.oneframe.ui.components.rememberTelevisionDevice
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

internal const val PLAYER_TOOL_GRID_COLUMNS: Int = 2

/** 将工具操作按固定 2 列等宽网格切分为行；末行不足一列时由调用方以等宽空位补齐。 */
internal fun <T> playerToolGridRows(items: List<T>): List<List<T>> = if (items.isEmpty()) emptyList() else items.chunked(PLAYER_TOOL_GRID_COLUMNS)

/** 将已按功能分组的工具操作逐组排布为等宽网格行；同组保持相邻，组内不足两列由调用方补齐空位。 */
internal fun <T> playerToolGridRowsByGroup(groups: List<List<T>>): List<List<T>> = groups.filter { it.isNotEmpty() }.flatMap { group -> playerToolGridRows(group) }

private data class PlayerToolAction(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val stateDescription: String? = null,
)

private data class PlayerToolLabels(
    val capture: String,
    val record: String,
    val recordingState: String?,
    val framePrevious: String,
    val frameNext: String,
    val sharePosition: String,
    val shareMedia: String,
    val openExternal: String,
)

@Composable
internal fun PlayerToolsSection(
    state: PlayerSettingsState,
    callbacks: PlayerSettingsCallbacks,
) {
    val televisionUi = rememberTelevisionDevice()
    val networkMedia = PlayerMediaSharePolicy.isNetworkMediaUri(state.item.uri)
    val labels = PlayerToolLabels(
        capture = stringResource(
            if (callbacks.isCapturing) R.string.player_capture_saving else R.string.player_settings_capture,
        ),
        record = stringResource(
            if (callbacks.isRecording) R.string.player_settings_stop_record else R.string.player_settings_record,
        ),
        recordingState = if (callbacks.isRecording) {
            stringResource(R.string.player_record_screen_state_recording)
        } else {
            null
        },
        framePrevious = stringResource(R.string.player_settings_frame_previous),
        frameNext = stringResource(R.string.player_settings_frame_next),
        sharePosition = stringResource(R.string.player_settings_share_position),
        shareMedia = stringResource(
            if (networkMedia) R.string.player_share_link else R.string.player_share_file,
        ),
        openExternal = stringResource(
            if (networkMedia) R.string.player_open_in_browser else R.string.player_open_externally,
        ),
    )
    val toolGroups = buildPlayerToolGroups(state, callbacks, televisionUi, labels)
    if (toolGroups.isEmpty()) return
    Spacer(Modifier.height(AppSpacing.sectionGap))
    PlayerSheetSectionTitle(text = stringResource(R.string.player_settings_section_tools))
    Spacer(Modifier.height(Spacing.s8))
    PlayerToolGrid(toolGroups = toolGroups)
}

private fun buildPlayerToolGroups(
    state: PlayerSettingsState,
    callbacks: PlayerSettingsCallbacks,
    televisionUi: Boolean,
    labels: PlayerToolLabels,
): List<List<PlayerToolAction>> = listOf(
    frameStepToolActions(state, callbacks, labels),
    captureAndRecordToolActions(state, callbacks, televisionUi, labels),
    shareToolActions(callbacks, televisionUi, labels),
    externalToolActions(callbacks, televisionUi, labels),
)

private fun frameStepToolActions(
    state: PlayerSettingsState,
    callbacks: PlayerSettingsCallbacks,
    labels: PlayerToolLabels,
): List<PlayerToolAction> = if (state.isVideo && callbacks.onStepFrame != null) {
    listOf(
        PlayerToolAction(
            icon = AppIcons.ArrowBack,
            label = labels.framePrevious,
            onClick = { callbacks.onStepFrame(-1) },
        ),
        PlayerToolAction(
            icon = AppIcons.ArrowForward,
            label = labels.frameNext,
            onClick = { callbacks.onStepFrame(1) },
        ),
    )
} else {
    emptyList()
}

private fun captureAndRecordToolActions(
    state: PlayerSettingsState,
    callbacks: PlayerSettingsCallbacks,
    televisionUi: Boolean,
    labels: PlayerToolLabels,
): List<PlayerToolAction> = buildList {
    if (state.isVideo && callbacks.onCaptureFrame != null) {
        add(
            PlayerToolAction(
                icon = AppIcons.PhotoCamera,
                label = labels.capture,
                enabled = !callbacks.isCapturing,
                onClick = { callbacks.onCaptureFrame() },
            ),
        )
    }
    if (state.isVideo && !televisionUi && callbacks.onToggleScreenRecording != null) {
        add(
            PlayerToolAction(
                icon = if (callbacks.isRecording) AppIcons.StopCircle else AppIcons.Videocam,
                label = labels.record,
                stateDescription = labels.recordingState,
                onClick = { callbacks.onToggleScreenRecording() },
            ),
        )
    }
}

private fun shareToolActions(
    callbacks: PlayerSettingsCallbacks,
    televisionUi: Boolean,
    labels: PlayerToolLabels,
): List<PlayerToolAction> = buildList {
    if (!televisionUi && callbacks.onSharePlaybackPosition != null) {
        add(
            PlayerToolAction(
                icon = AppIcons.Share,
                label = labels.sharePosition,
                onClick = { callbacks.onSharePlaybackPosition() },
            ),
        )
    }
    if (!televisionUi && callbacks.onShareMediaFile != null) {
        add(
            PlayerToolAction(
                icon = AppIcons.Share,
                label = labels.shareMedia,
                onClick = { callbacks.onShareMediaFile() },
            ),
        )
    }
}

private fun externalToolActions(
    callbacks: PlayerSettingsCallbacks,
    televisionUi: Boolean,
    labels: PlayerToolLabels,
): List<PlayerToolAction> = if (!televisionUi && callbacks.onOpenMediaExternally != null) {
    listOf(
        PlayerToolAction(
            icon = AppIcons.OpenInNew,
            label = labels.openExternal,
            onClick = { callbacks.onOpenMediaExternally() },
        ),
    )
} else {
    emptyList()
}

@Composable
private fun PlayerToolGrid(toolGroups: List<List<PlayerToolAction>>) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
    ) {
        playerToolGridRowsByGroup(toolGroups).forEach { rowTools ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
            ) {
                rowTools.forEach { tool ->
                    PlayerToolCard(
                        tool = tool,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
                repeat(PLAYER_TOOL_GRID_COLUMNS - rowTools.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PlayerToolCard(
    tool: PlayerToolAction,
    modifier: Modifier = Modifier,
) {
    val palette = appDesignPalette
    AppCard(
        onClick = { if (tool.enabled) tool.onClick() },
        modifier = modifier
            .heightIn(min = AppComponentTokens.TouchTarget)
            .semantics {
                if (tool.stateDescription != null) {
                    stateDescription = tool.stateDescription
                }
                if (!tool.enabled) {
                    disabled()
                }
            },
        contentPadding = Spacing.s12,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.s4),
        ) {
            Icon(
                imageVector = tool.icon,
                contentDescription = null,
                tint = palette.textPrimary,
                modifier = Modifier.size(AppIconSize.control),
            )
            Text(
                text = tool.label,
                style = AppTextStyles.label,
                color = palette.textPrimary,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
