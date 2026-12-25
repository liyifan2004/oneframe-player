/*
[INPUT]: 依赖 Compose（Composable、foundation Arrangement/BoxWithConstraints/Column/ExperimentalLayoutApi/FlowRow/Row/Spacer/fillMaxWidth/height/padding/widthIn）、LocalDensity、Dp、Material3（MaterialTheme、Text）、ui.res.stringResource、同包 AppMediaActionRow、data.MediaItemEntity、domain（MediaInfoPolicy、MediaType、TrackFormatSelection）、ui.formatPlaybackTime、ui.theme（AppSpacing、Spacing、appColors、tabular）、R.string.player_* 与 player_channel_* 资源
[OUTPUT]: 导出 internal 可组合 MediaInfoSection（含 onStepFrame 逐帧步进与 onOpenPlaybackHistory 播放记录入口回调，默认 null）与 internal 纯规则 MediaInfoGridPolicy（twoColumnMinWidth、largeFontScaleThreshold、shouldUseSingleColumn）；文件内私有 MediaInfoRow、MediaInfoField、MediaInfoShortGrid、MediaInfoCell、ScreenRecordingAction、CaptureFrameAction、FrameStepAction、SharePositionAction、ShareFileAction、OpenExternallyAction（六个操作均委托 AppMediaActionRow）
[POS]: ui/player 当前媒体信息区：标题行「媒体信息」带 heading 语义（不再用 paneTitle 标记子区块），FlowRow 操作区包含录制屏幕（视频时显示）、保存当前画面、逐帧步进（长按连续）、分享时间点、文件分享/链接分享与外部打开/浏览器打开（按 URI scheme 经 PlayerMediaSharePolicy 选择文案；分享动作的 onClickLabel 与可见「分享文件 / 分享链接」一致）；底部提供可选「播放记录」AppMediaActionRow 入口（appDesignPalette.textSecondary 中性色、底部 sectionGap 留白），仅由调用方对正内部 mediaId 传入；六个操作统一经 AppMediaActionRow 渲染，由可见文字提供可访问名称，仅用 stateDescription 补充状态；操作区 FlowRow 的可点操作水平/垂直间距统一取 AppSpacing.controlGap 满足 ≥8dp 规范；媒体信息标签使用 widthIn 最小宽度允许大字号自适应换行；文件名与相对路径等长内容各占一整行 MediaInfoRow，类型/时长/大小/播放进度四个短字段经 MediaInfoShortGrid 组成两列块（每格标签在上值在下、mergeDescendants 合并语义），可用宽度低于 MediaInfoGridPolicy.twoColumnMinWidth 或字体倍率 ≥ largeFontScaleThreshold 时退化为单列，画面/声音技术长行保持独立整行；显示文件名/类型/时长/大小/相对路径/播放进度与本地化的画面/声音技术信息（声道数量经 plurals 资源，播放进度经 player_media_info_progress_format、技术信息分隔符经 player_media_info_separator 资源）；可嵌入 PlayerSettingsSheetContent 折叠区（showTitle/showActions=false）。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.FileNameEllipsisPolicy
import com.liyifan.oneframe.domain.MediaInfoPolicy
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.TrackFormatSelection
import com.liyifan.oneframe.ui.formatPlaybackTime
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppSize
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppThreshold
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appColors
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.tabular

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MediaInfoSection(
    item: MediaItemEntity,
    positionMs: Long,
    durationMs: Long,
    techInfo: PlayerTechInfoState = PlayerTechInfoState(),
    isRecording: Boolean = false,
    onToggleScreenRecording: (() -> Unit)? = null,
    isCapturing: Boolean = false,
    onCaptureFrame: (() -> Unit)? = null,
    onStepFrame: ((Int) -> Unit)? = null,
    onSharePlaybackPosition: (() -> Unit)? = null,
    onShareMediaFile: (() -> Unit)? = null,
    onOpenMediaExternally: (() -> Unit)? = null,
    onOpenPlaybackHistory: (() -> Unit)? = null,
    showTitle: Boolean = true,
    showActions: Boolean = true,
) {
    val unknownLabel = stringResource(R.string.player_media_info_unknown)
    val networkMedia = PlayerMediaSharePolicy.isNetworkMediaUri(item.uri)
    Column(
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (showTitle || showActions) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showTitle) {
                    Text(
                        text = stringResource(R.string.player_media_info_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = appColors.textPrimary,
                        modifier = Modifier.semantics { heading() },
                    )
                }
                Spacer(Modifier.weight(1f))
                if (showActions) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
                    ) {
                        if (onToggleScreenRecording != null) {
                            ScreenRecordingAction(
                                isRecording = isRecording,
                                onClick = onToggleScreenRecording,
                            )
                        }
                        if (item.mediaType == MediaType.VIDEO && onCaptureFrame != null) {
                            CaptureFrameAction(
                                isCapturing = isCapturing,
                                onClick = onCaptureFrame,
                            )
                        }
                        if (item.mediaType == MediaType.VIDEO && onStepFrame != null) {
                            FrameStepAction(forward = false, onClick = { onStepFrame(-1) })
                            FrameStepAction(forward = true, onClick = { onStepFrame(1) })
                        }
                        if (onSharePlaybackPosition != null) {
                            SharePositionAction(onClick = onSharePlaybackPosition)
                        }
                        if (onShareMediaFile != null) {
                            ShareFileAction(networkMedia = networkMedia, onClick = onShareMediaFile)
                        }
                        if (onOpenMediaExternally != null) {
                            OpenExternallyAction(networkMedia = networkMedia, onClick = onOpenMediaExternally)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(AppSpacing.tightGap))
        MediaInfoRow(
            label = stringResource(R.string.player_media_info_file_name),
            value = FileNameEllipsisPolicy.ellipsizeMiddle(item.fileName),
        )
        MediaInfoShortGrid(
            fields = listOf(
                MediaInfoField(
                    label = stringResource(R.string.player_media_info_type),
                    value = if (item.mediaType == MediaType.VIDEO) {
                        stringResource(R.string.player_media_info_type_video)
                    } else {
                        stringResource(R.string.player_media_info_type_audio)
                    },
                ),
                MediaInfoField(
                    label = stringResource(R.string.player_media_info_duration),
                    value = formatDurationVerboseLocalized(
                        if (durationMs > 0L) durationMs else item.durationMs,
                    ),
                ),
                MediaInfoField(
                    label = stringResource(R.string.player_media_info_size),
                    value = localizeUnknown(
                        MediaInfoPolicy.formatFileSize(item.sizeBytes),
                        unknownLabel,
                    ),
                ),
                MediaInfoField(
                    label = stringResource(R.string.player_media_info_progress),
                    value = if (positionMs > 0L) {
                        stringResource(
                            R.string.player_media_info_progress_format,
                            formatPlaybackTime(positionMs),
                            formatPlaybackTime(if (durationMs > 0L) durationMs else item.durationMs),
                        )
                    } else {
                        stringResource(R.string.player_media_info_not_started)
                    },
                ),
            ),
        )
        if (item.relativePath.isNotBlank()) {
            MediaInfoRow(
                label = stringResource(R.string.player_media_info_relative_path),
                value = FileNameEllipsisPolicy.ellipsizeMiddle(item.relativePath, maxCodePoints = 56),
            )
        }
        val videoTechLine = techInfo.video?.let {
            MediaInfoPolicy.formatVideoTechLine(it.width, it.height, it.mimeType, it.bitrateBps)
        }
        val audioTechLine = localizedAudioTechLine(techInfo.audio)
        if (item.mediaType == MediaType.VIDEO) {
            if (videoTechLine != null || techInfo.tracksLoaded) {
                MediaInfoRow(
                    label = stringResource(R.string.player_media_info_video),
                    value = videoTechLine?.let { localizeUnknown(it, unknownLabel) }
                        ?: unknownLabel,
                )
            }
            if (audioTechLine != null || techInfo.tracksLoaded) {
                MediaInfoRow(
                    label = stringResource(R.string.player_media_info_audio),
                    value = audioTechLine?.let { localizeUnknown(it, unknownLabel) }
                        ?: unknownLabel,
                )
            }
        } else if (audioTechLine != null || techInfo.tracksLoaded) {
            MediaInfoRow(
                label = stringResource(R.string.player_media_info_audio),
                value = audioTechLine?.let { localizeUnknown(it, unknownLabel) }
                    ?: unknownLabel,
            )
        }
        if (onOpenPlaybackHistory != null) {
            Spacer(Modifier.height(AppSpacing.tightGap))
            AppMediaActionRow(
                icon = AppIcons.History,
                label = stringResource(R.string.playback_history_entry),
                stateDescription = stringResource(R.string.playback_history_entry),
                onClick = onOpenPlaybackHistory,
                tint = appDesignPalette.textSecondary,
                modifier = Modifier.padding(bottom = AppSpacing.sectionGap),
            )
        }
    }
}

@Composable
private fun ScreenRecordingAction(
    isRecording: Boolean,
    onClick: () -> Unit,
) {
    val label = stringResource(
        if (isRecording) R.string.player_stop_record_screen else R.string.player_record_screen,
    )
    val stateText = stringResource(
        if (isRecording) {
            R.string.player_record_screen_state_recording
        } else {
            R.string.player_record_screen_state_idle
        },
    )
    AppMediaActionRow(
        icon = if (isRecording) AppIcons.StopCircle else AppIcons.Videocam,
        label = label,
        stateDescription = stateText,
        onClick = onClick,
        tint = if (isRecording) appColors.error else appColors.accent,
    )
}

@Composable
private fun CaptureFrameAction(
    isCapturing: Boolean,
    onClick: () -> Unit,
) {
    val saveFrameLabel = stringResource(R.string.player_capture_save_frame)
    val label = if (isCapturing) {
        stringResource(R.string.player_capture_saving)
    } else {
        saveFrameLabel
    }
    val stateText = if (isCapturing) {
        stringResource(R.string.player_capture_state_saving)
    } else {
        stringResource(R.string.player_capture_state_ready)
    }
    AppMediaActionRow(
        icon = AppIcons.PhotoCamera,
        label = label,
        stateDescription = stateText,
        onClick = onClick,
        enabled = !isCapturing,
        tint = if (isCapturing) appColors.textTertiary else appColors.accent,
        onClickLabel = saveFrameLabel,
    )
}

@Composable
private fun FrameStepAction(
    forward: Boolean,
    onClick: () -> Unit,
) {
    val label = stringResource(
        if (forward) R.string.player_frame_next else R.string.player_frame_previous,
    )
    val stateText = stringResource(
        if (forward) R.string.player_frame_next_state else R.string.player_frame_previous_state,
    )
    AppMediaActionRow(
        icon = if (forward) AppIcons.ArrowForward else AppIcons.ArrowBack,
        label = label,
        stateDescription = stateText,
        onClick = onClick,
        repeating = true,
    )
}

@Composable
private fun SharePositionAction(onClick: () -> Unit) {
    val label = stringResource(R.string.player_share_position)
    val stateText = stringResource(R.string.player_share_position_state)
    AppMediaActionRow(
        icon = AppIcons.Share,
        label = label,
        stateDescription = stateText,
        onClick = onClick,
    )
}

@Composable
private fun ShareFileAction(networkMedia: Boolean, onClick: () -> Unit) {
    val label = stringResource(
        if (networkMedia) R.string.player_share_link else R.string.player_share_file,
    )
    val stateText = stringResource(
        if (networkMedia) R.string.player_share_link_state else R.string.player_share_file_state,
    )
    AppMediaActionRow(
        icon = AppIcons.Share,
        label = label,
        stateDescription = stateText,
        onClick = onClick,
        onClickLabel = label,
    )
}

@Composable
private fun OpenExternallyAction(networkMedia: Boolean, onClick: () -> Unit) {
    val label = stringResource(
        if (networkMedia) R.string.player_open_in_browser else R.string.player_open_externally,
    )
    val stateText = stringResource(
        if (networkMedia) {
            R.string.player_open_in_browser_state
        } else {
            R.string.player_open_externally_state
        },
    )
    AppMediaActionRow(
        icon = AppIcons.OpenInNew,
        label = label,
        stateDescription = stateText,
        onClick = onClick,
    )
}

/** 媒体信息短字段两列网格阈值：可用宽度不足两列最小宽度或字体倍率过大时退化为单列。 */
internal object MediaInfoGridPolicy {
    val twoColumnMinWidth: Dp = AppThreshold.MediaInfoTwoColumnMinWidth
    const val largeFontScaleThreshold: Float = 1.3f

    fun shouldUseSingleColumn(availableWidthDp: Float, fontScale: Float): Boolean = availableWidthDp < twoColumnMinWidth.value || fontScale >= largeFontScaleThreshold
}

private data class MediaInfoField(
    val label: String,
    val value: String,
)

@Composable
private fun MediaInfoShortGrid(fields: List<MediaInfoField>) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val singleColumn = MediaInfoGridPolicy.shouldUseSingleColumn(
            availableWidthDp = maxWidth.value,
            fontScale = LocalDensity.current.fontScale,
        )
        Column(modifier = Modifier.fillMaxWidth()) {
            if (singleColumn) {
                fields.forEach { field ->
                    MediaInfoCell(field = field, modifier = Modifier.fillMaxWidth())
                }
            } else {
                fields.chunked(2).forEach { rowFields ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.inlineGap),
                    ) {
                        rowFields.forEach { field ->
                            MediaInfoCell(field = field, modifier = Modifier.weight(1f))
                        }
                        if (rowFields.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaInfoCell(
    field: MediaInfoField,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .padding(vertical = Spacing.s4)
            .semantics(mergeDescendants = true) {},
    ) {
        Text(
            text = field.label,
            style = MaterialTheme.typography.labelMedium,
            color = appColors.textTertiary,
        )
        Spacer(Modifier.height(AppSpacing.tightGap))
        Text(
            text = field.value,
            style = MaterialTheme.typography.bodySmall.tabular(),
            color = appColors.textSecondary,
        )
    }
}

@Composable
private fun MediaInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.s4)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = appColors.textTertiary,
            modifier = Modifier.widthIn(min = AppSize.MediaInfoLabelMinWidth),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.tabular(),
            color = appColors.textSecondary,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun localizeUnknown(value: String, unknownLabel: String): String = if (value == MediaInfoPolicy.UNKNOWN_LABEL) unknownLabel else value

@Composable
private fun localizedAudioTechLine(audio: TrackFormatSelection?): String? {
    if (audio == null) return null
    val channelLabel = if (audio.channelCount > 0) {
        localizedChannelLabel(audio.channelCount)
    } else {
        null
    }
    val parts = buildList {
        audio.mimeType?.takeIf { it.isNotBlank() }?.let { add(MediaInfoPolicy.codecLabel(it)) }
        if (channelLabel != null) add(channelLabel)
        if (audio.sampleRateHz > 0) add(MediaInfoPolicy.formatSampleRate(audio.sampleRateHz))
        if (audio.bitrateBps > 0L) add(MediaInfoPolicy.formatBitrate(audio.bitrateBps))
    }
    val separator = stringResource(R.string.player_media_info_separator)
    return parts.joinToString(separator).ifEmpty { MediaInfoPolicy.UNKNOWN_LABEL }
}

@Composable
private fun localizedChannelLabel(channelCount: Int): String = when {
    channelCount <= 0 -> MediaInfoPolicy.UNKNOWN_LABEL
    channelCount == 1 -> stringResource(R.string.player_channel_mono)
    channelCount == 2 -> stringResource(R.string.player_channel_stereo)
    else -> pluralStringResource(R.plurals.player_channel_count, channelCount, channelCount)
}

@Composable
private fun formatDurationVerboseLocalized(durationMs: Long): String {
    if (durationMs <= 0L) return stringResource(R.string.player_media_info_unknown)
    val hours = durationMs / 3_600_000L
    val minutes = (durationMs % 3_600_000L) / 60_000L
    val seconds = (durationMs % 60_000L) / 1_000L
    val parts = mutableListOf<String>()
    if (hours > 0L) parts += stringResource(R.string.player_duration_hours, hours.toInt())
    if (minutes > 0L) parts += stringResource(R.string.player_duration_minutes, minutes.toInt())
    if (seconds > 0L || parts.isEmpty()) {
        parts += stringResource(R.string.player_duration_seconds, seconds.toInt())
    }
    return parts.joinToString(" ")
}
