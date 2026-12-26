/*
[INPUT]: 依赖 Compose Material3 MaterialTheme、图标 AppIcons.Check、foundation verticalScroll/selectable/selectableGroup/FlowRow、字段布局与 semantics（Role、contentDescription、semantics、stateDescription）、runtime（LaunchedEffect、compositionLocalOf、mutableStateOf、remember）、ui.res.stringResource、R.string.player_* 资源、domain（InteractionTiming、MediaType、TrackChoice）、同包 PlayerSheetCommon.SheetTextAction 与 PlayerSettingsSheet.PlayerSheetSectionTitle、ui.components（ChoiceChip、AppStatusMessage、AppMessageSeverity）与同包 SubtitleEncodingOption/ExternalSubtitleTransform 与 kotlinx.coroutines.delay
[OUTPUT]: 导出 TrackSelectionSheetContent（音轨与字幕弹层内容，外层支持宿主限高与卡片宽度、内容区垂直滚动、底部固定「完成」按钮，含外挂字幕编码选择与时间偏移控件、切换超时回滚与失败提示、Android 11+ 无已关联字幕/歌词时的目录授权自动匹配入口）、LocalPlayerMediaType 与文件内私有 TrackOptionRow；另接收 subtitleAutoMatchDirectory、lyricsAutoMatchDirectory 与 onRemoveAuthorizedTree，授权入口仅在无关联、目录可定位且未被覆盖时展示并附选择范围说明，已授权文件夹列表提供移除，入口消失时焦点交还稳定按钮；移除按钮带目录名可访问名称，入口消失与移除后按实际焦点状态重试交还焦点
[POS]: ui/player 弹层集合的音轨与字幕层。按音轨/字幕两节渲染经 rememberAppFocusIndicationForShape(extraSmall) 对齐 6dp 形状焦点环的 selectableGroup 单选行（外带「音轨选项」「字幕选项」组级描述）并本地乐观更新选中态，经 InteractionTiming.TrackSwitchConfirmDelayMs（1.2 秒）未确认切换时回滚并通过 onTrackSelectionFailed 提示；按 LocalPlayerMediaType 隐藏不适用外挂入口（音频隐藏外挂字幕节、视频隐藏外挂歌词节）；外挂字幕节展示当前标签与记住提示，提供自动/UTF-8/GBK/Big5 编码选择与 ±0.5s/±1s 时间偏移控制（步进按钮带当前偏移 stateDescription）；外挂歌词节保留选择/更换/移除操作；外挂字幕/歌词尚无已关联文件且调用方提供目录授权回调时展示「授权目录以自动匹配」入口（恢复已有关联后隐藏）；各节标题统一使用 PlayerSheetSectionTitle，全部文案取自字符串资源。底部安全区由宿主 appSheetWindowInsets 提供，内容不叠加 navigationBarsPadding；外层由宿主限高，滚动内容区以 weight(1f, fill = false) 自适应，可继续滚动时底部叠 32dp surface 渐隐提示，底部「完成」按钮固定于滚动区之外始终可见。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.InteractionTiming
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.TrackChoice
import com.liyifan.oneframe.ui.components.AppMessageSeverity
import com.liyifan.oneframe.ui.components.AppStatusMessage
import com.liyifan.oneframe.ui.components.ChoiceChip
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppList
import com.liyifan.oneframe.ui.theme.AppSize
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appColors
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndicationForShape
import com.liyifan.oneframe.ui.theme.tabular
import com.liyifan.oneframe.ui.theme.withOverlayAlpha
import kotlinx.coroutines.delay

/** 当前播放媒体类型，由 PlayerScreen 在弹层外提供，供弹层按音视频隐藏不适用的外挂入口。 */
internal val LocalPlayerMediaType = compositionLocalOf<MediaType?> { null }

/** 音轨/字幕弹层收回为左右留白的卡片：侧边距复用页面栅格基线，最大高度限制在可用窗口的 90%。 */
internal val PLAYER_SHEET_CARD_HORIZONTAL_INSET: Dp = AppSpacing.screenHorizontal
internal const val PLAYER_SHEET_CARD_MAX_HEIGHT_FRACTION: Float = 0.9f

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TrackSelectionSheetContent(
    audioChoices: List<TrackChoice>,
    subtitleChoices: List<TrackChoice>,
    onAudioSelect: (String) -> Unit,
    onSubtitleSelect: (String?) -> Unit,
    onClose: () -> Unit,
    externalSubtitleLabel: String? = null,
    onPickSubtitleFile: () -> Unit = {},
    onRemoveExternalSubtitle: () -> Unit = {},
    lyricsLabel: String? = null,
    onPickLyricsFile: () -> Unit = {},
    onRemoveLyrics: () -> Unit = {},
    subtitleEncoding: SubtitleEncodingOption = SubtitleEncodingOption.AUTO,
    subtitleOffsetMs: Long = 0L,
    onSubtitleEncodingChange: (SubtitleEncodingOption) -> Unit = {},
    onSubtitleOffsetChange: (Long) -> Unit = {},
    onTrackSelectionFailed: ((Boolean) -> Unit)? = null,
    onAuthorizeSubtitleDirectory: (() -> Unit)? = null,
    onAuthorizeLyricsDirectory: (() -> Unit)? = null,
    subtitleAutoMatchDirectory: AutoMatchDirectoryState = AutoMatchDirectoryState(),
    lyricsAutoMatchDirectory: AutoMatchDirectoryState = AutoMatchDirectoryState(),
    onRemoveAuthorizedTree: (String) -> Unit = {},
) {
    val pickSubtitleFocusRequester = remember { FocusRequester() }
    val pickLyricsFocusRequester = remember { FocusRequester() }
    val changeLyricsFocusRequester = remember { FocusRequester() }
    var pickSubtitleButtonFocused by remember { mutableStateOf(false) }
    var pickLyricsButtonFocused by remember { mutableStateOf(false) }
    var changeLyricsButtonFocused by remember { mutableStateOf(false) }
    var subtitleAuthorizeEntryHadFocus by remember { mutableStateOf(false) }
    var lyricsAuthorizeEntryHadFocus by remember { mutableStateOf(false) }
    // 授权入口只在媒体目录可定位且尚未被已授权树覆盖时出现；入口消失时把焦点交还稳定按钮。
    val subtitleAuthorizeVisible = externalSubtitleLabel == null &&
        onAuthorizeSubtitleDirectory != null &&
        subtitleAutoMatchDirectory.eligible &&
        !subtitleAutoMatchDirectory.covered
    val lyricsAuthorizeVisible = lyricsLabel == null &&
        onAuthorizeLyricsDirectory != null &&
        lyricsAutoMatchDirectory.eligible &&
        !lyricsAutoMatchDirectory.covered
    LaunchedEffect(subtitleAuthorizeVisible) {
        if (!subtitleAuthorizeVisible && subtitleAuthorizeEntryHadFocus) {
            subtitleAuthorizeEntryHadFocus = false
            requestFocusWithRetry(
                focusRequester = pickSubtitleFocusRequester,
                isFocused = { pickSubtitleButtonFocused },
                tag = "TrackSelectionSheet",
            )
        }
    }
    LaunchedEffect(lyricsAuthorizeVisible) {
        if (!lyricsAuthorizeVisible && lyricsAuthorizeEntryHadFocus) {
            lyricsAuthorizeEntryHadFocus = false
            val labelPresent = lyricsLabel != null
            requestFocusWithRetry(
                focusRequester = if (labelPresent) changeLyricsFocusRequester else pickLyricsFocusRequester,
                isFocused = { if (labelPresent) changeLyricsButtonFocused else pickLyricsButtonFocused },
                tag = "TrackSelectionSheet",
            )
        }
    }
    var optimisticAudioId by remember(audioChoices) { mutableStateOf<String?>(null) }
    var optimisticSubtitleApplied by remember(subtitleChoices) { mutableStateOf(false) }
    var optimisticSubtitleId by remember(subtitleChoices) { mutableStateOf<String?>(null) }
    var audioSwitchFailed by remember(audioChoices) { mutableStateOf(false) }
    var subtitleSwitchFailed by remember(subtitleChoices) { mutableStateOf(false) }
    LaunchedEffect(optimisticAudioId, audioChoices) {
        val pendingId = optimisticAudioId ?: return@LaunchedEffect
        delay(InteractionTiming.TrackSwitchConfirmDelayMs)
        val actualId = audioChoices.firstOrNull { it.isSelected }?.id
        if (actualId != pendingId) {
            optimisticAudioId = null
            audioSwitchFailed = true
            onTrackSelectionFailed?.invoke(false)
        } else {
            optimisticAudioId = null
        }
    }
    LaunchedEffect(optimisticSubtitleApplied, optimisticSubtitleId, subtitleChoices) {
        if (!optimisticSubtitleApplied) return@LaunchedEffect
        val pendingId = optimisticSubtitleId
        delay(InteractionTiming.TrackSwitchConfirmDelayMs)
        val actualId = subtitleChoices.firstOrNull { it.isSelected }?.id
        if (actualId != pendingId) {
            optimisticSubtitleApplied = false
            subtitleSwitchFailed = true
            onTrackSelectionFailed?.invoke(true)
        } else {
            optimisticSubtitleApplied = false
        }
    }
    val hasSubtitleTracks = subtitleChoices.any { it.id != null }
    val selectedAudioId = optimisticAudioId ?: audioChoices.firstOrNull { it.isSelected }?.id
    val selectedSubtitleId = if (optimisticSubtitleApplied) {
        optimisticSubtitleId
    } else {
        subtitleChoices.firstOrNull { it.isSelected }?.id
    }
    val subtitlesOffLabel = stringResource(R.string.player_subtitles_off)
    val mediaType = LocalPlayerMediaType.current
    val showExternalSubtitleSection = mediaType != MediaType.AUDIO
    val showLyricsSection = mediaType != MediaType.VIDEO
    val scrollState = rememberScrollState()
    // 外层限高容器由宿主提供；内容区可滚动，底部「完成」按钮固定在滚动区之外始终可见。
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(
                        start = AppSpacing.sheetHorizontal,
                        end = AppSpacing.sheetHorizontal,
                        bottom = AppSpacing.sheetBottom,
                    ),
            ) {
                Text(
                    text = stringResource(R.string.player_tracks_and_subtitles),
                    style = MaterialTheme.typography.titleLarge,
                    color = appColors.textPrimary,
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(Modifier.height(AppSpacing.tightGap))
                Text(
                    text = stringResource(R.string.player_tracks_source),
                    style = MaterialTheme.typography.bodySmall,
                    color = appColors.textTertiary,
                )
                Spacer(Modifier.height(AppSpacing.sectionGap))
                PlayerSheetSectionTitle(text = stringResource(R.string.player_audio_track))
                Spacer(Modifier.height(Spacing.s8))
                if (audioChoices.isEmpty()) {
                    Text(
                        text = stringResource(R.string.player_no_audio_tracks),
                        style = MaterialTheme.typography.bodySmall,
                        color = appColors.textTertiary,
                    )
                } else {
                    val audioGroupLabel = stringResource(R.string.player_audio_tracks_group)
                    Column(
                        modifier = Modifier
                            .selectableGroup()
                            .semantics { contentDescription = audioGroupLabel },
                        verticalArrangement = Arrangement.spacedBy(Spacing.s4),
                    ) {
                        audioChoices.forEach { choice ->
                            TrackOptionRow(
                                label = choice.label,
                                selected = choice.id == selectedAudioId,
                                onClick = {
                                    choice.id?.let { id ->
                                        audioSwitchFailed = false
                                        optimisticAudioId = id
                                        onAudioSelect(id)
                                    }
                                },
                            )
                        }
                    }
                }
                if (audioSwitchFailed) {
                    AppStatusMessage(
                        text = stringResource(R.string.player_track_audio_switch_failed),
                        severity = AppMessageSeverity.ERROR,
                        modifier = Modifier.padding(top = Spacing.s8),
                    )
                }
                Spacer(Modifier.height(AppSpacing.sectionGap))
                PlayerSheetSectionTitle(text = stringResource(R.string.player_subtitles))
                Spacer(Modifier.height(Spacing.s8))
                if (!hasSubtitleTracks) {
                    Text(
                        text = stringResource(R.string.player_no_embedded_subtitles),
                        style = MaterialTheme.typography.bodySmall,
                        color = appColors.textTertiary,
                    )
                } else {
                    val subtitleGroupLabel = stringResource(R.string.player_subtitles_group)
                    Column(
                        modifier = Modifier
                            .selectableGroup()
                            .semantics { contentDescription = subtitleGroupLabel },
                        verticalArrangement = Arrangement.spacedBy(Spacing.s4),
                    ) {
                        subtitleChoices.forEach { choice ->
                            TrackOptionRow(
                                label = if (choice.id == null) subtitlesOffLabel else choice.label,
                                selected = choice.id == selectedSubtitleId,
                                onClick = {
                                    subtitleSwitchFailed = false
                                    optimisticSubtitleApplied = true
                                    optimisticSubtitleId = choice.id
                                    onSubtitleSelect(choice.id)
                                },
                            )
                        }
                    }
                }
                if (subtitleSwitchFailed) {
                    AppStatusMessage(
                        text = stringResource(R.string.player_track_subtitle_switch_failed),
                        severity = AppMessageSeverity.ERROR,
                        modifier = Modifier.padding(top = Spacing.s8),
                    )
                }
                if (showExternalSubtitleSection) {
                    Spacer(Modifier.height(AppSpacing.sectionGap))
                    PlayerSheetSectionTitle(text = stringResource(R.string.player_external_subtitles))
                    Spacer(Modifier.height(Spacing.s8))
                    if (externalSubtitleLabel != null) {
                        Text(
                            text = stringResource(R.string.player_external_subtitle_remembered),
                            style = MaterialTheme.typography.bodySmall,
                            color = appColors.textTertiary,
                        )
                        Spacer(Modifier.height(Spacing.s4))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = AppList.rowMinHeight),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = externalSubtitleLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = appColors.accent,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(Spacing.s8))
                            SheetTextAction(
                                text = stringResource(R.string.player_remove_external_subtitle),
                                enabled = true,
                                onClick = onRemoveExternalSubtitle,
                            )
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.player_no_external_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = appColors.textTertiary,
                        )
                    }
                    Spacer(Modifier.height(Spacing.s8))
                    SheetTextAction(
                        text = stringResource(R.string.player_pick_subtitle_file),
                        enabled = true,
                        onClick = onPickSubtitleFile,
                        modifier = Modifier
                            .focusRequester(pickSubtitleFocusRequester)
                            .onFocusChanged { state -> pickSubtitleButtonFocused = state.isFocused },
                    )
                    if (subtitleAuthorizeVisible) {
                        Spacer(Modifier.height(Spacing.s8))
                        SheetTextAction(
                            text = stringResource(R.string.player_authorize_subtitle_directory),
                            enabled = true,
                            onClick = onAuthorizeSubtitleDirectory,
                            modifier = Modifier.onFocusChanged { state ->
                                if (state.isFocused) subtitleAuthorizeEntryHadFocus = true
                            },
                        )
                        Spacer(Modifier.height(Spacing.s4))
                        Text(
                            text = stringResource(R.string.player_authorize_directory_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = appColors.textTertiary,
                        )
                    }
                    if (onAuthorizeSubtitleDirectory != null) {
                        AuthorizedTreeList(
                            trees = subtitleAutoMatchDirectory.trees,
                            onRemove = onRemoveAuthorizedTree,
                            fallbackFocusRequester = pickSubtitleFocusRequester,
                            fallbackIsFocused = { pickSubtitleButtonFocused },
                        )
                    }
                    if (externalSubtitleLabel != null) {
                        Spacer(Modifier.height(AppSpacing.sectionGap))
                        PlayerSheetSectionTitle(text = stringResource(R.string.player_subtitle_encoding_label))
                        Spacer(Modifier.height(Spacing.s8))
                        FlowRow(
                            modifier = Modifier.selectableGroup(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
                        ) {
                            SubtitleEncodingOption.entries.forEach { option ->
                                ChoiceChip(
                                    text = stringResource(subtitleEncodingLabelRes(option)),
                                    selected = option == subtitleEncoding,
                                    onClick = { onSubtitleEncodingChange(option) },
                                )
                            }
                        }
                        Spacer(Modifier.height(AppSpacing.sectionGap))
                        PlayerSheetSectionTitle(text = stringResource(R.string.player_subtitle_offset_label))
                        Spacer(Modifier.height(Spacing.s8))
                        val offsetLabel = ExternalSubtitleTransform.formatOffsetLabel(subtitleOffsetMs)
                        val offsetStateDescription = stringResource(
                            R.string.player_subtitle_offset_value_format,
                            offsetLabel,
                        )
                        Text(
                            text = offsetStateDescription,
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = appColors.textTertiary,
                        )
                        Spacer(Modifier.height(Spacing.s8))
                        val offsetButtonModifier = Modifier.semantics {
                            stateDescription = offsetStateDescription
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
                        ) {
                            val maxOffset = ExternalSubtitleTransform.MAX_OFFSET_MS
                            SheetTextAction(
                                text = stringResource(R.string.player_subtitle_offset_minus_1s),
                                enabled = subtitleOffsetMs > -maxOffset,
                                onClick = { onSubtitleOffsetChange(subtitleOffsetMs - 1_000L) },
                                modifier = offsetButtonModifier,
                            )
                            SheetTextAction(
                                text = stringResource(R.string.player_subtitle_offset_minus_half),
                                enabled = subtitleOffsetMs > -maxOffset,
                                onClick = { onSubtitleOffsetChange(subtitleOffsetMs - 500L) },
                                modifier = offsetButtonModifier,
                            )
                            SheetTextAction(
                                text = stringResource(R.string.player_subtitle_offset_plus_half),
                                enabled = subtitleOffsetMs < maxOffset,
                                onClick = { onSubtitleOffsetChange(subtitleOffsetMs + 500L) },
                                modifier = offsetButtonModifier,
                            )
                            SheetTextAction(
                                text = stringResource(R.string.player_subtitle_offset_plus_1s),
                                enabled = subtitleOffsetMs < maxOffset,
                                onClick = { onSubtitleOffsetChange(subtitleOffsetMs + 1_000L) },
                                modifier = offsetButtonModifier,
                            )
                            if (subtitleOffsetMs != 0L) {
                                SheetTextAction(
                                    text = stringResource(R.string.player_subtitle_offset_reset),
                                    enabled = true,
                                    onClick = { onSubtitleOffsetChange(0L) },
                                    modifier = offsetButtonModifier,
                                )
                            }
                        }
                    }
                }
                if (showLyricsSection) {
                    Spacer(Modifier.height(AppSpacing.sectionGap))
                    PlayerSheetSectionTitle(text = stringResource(R.string.player_lyrics))
                    Spacer(Modifier.height(Spacing.s8))
                    if (lyricsLabel != null) {
                        Text(
                            text = stringResource(R.string.player_lyrics_remembered),
                            style = MaterialTheme.typography.bodySmall,
                            color = appColors.textTertiary,
                        )
                        Spacer(Modifier.height(Spacing.s4))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = AppList.rowMinHeight),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = lyricsLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = appColors.accent,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(Spacing.s8))
                            SheetTextAction(
                                text = stringResource(R.string.player_remove_lyrics),
                                enabled = true,
                                onClick = onRemoveLyrics,
                            )
                        }
                        Spacer(Modifier.height(Spacing.s8))
                        SheetTextAction(
                            text = stringResource(R.string.player_change_lyrics_file),
                            enabled = true,
                            onClick = onPickLyricsFile,
                            modifier = Modifier
                                .focusRequester(changeLyricsFocusRequester)
                                .onFocusChanged { state -> changeLyricsButtonFocused = state.isFocused },
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.player_no_lyrics),
                            style = MaterialTheme.typography.bodySmall,
                            color = appColors.textTertiary,
                        )
                        Spacer(Modifier.height(Spacing.s8))
                        SheetTextAction(
                            text = stringResource(R.string.player_pick_lyrics_file),
                            enabled = true,
                            onClick = onPickLyricsFile,
                            modifier = Modifier
                                .focusRequester(pickLyricsFocusRequester)
                                .onFocusChanged { state -> pickLyricsButtonFocused = state.isFocused },
                        )
                        if (lyricsAuthorizeVisible) {
                            Spacer(Modifier.height(Spacing.s8))
                            SheetTextAction(
                                text = stringResource(R.string.player_authorize_lyrics_directory),
                                enabled = true,
                                onClick = onAuthorizeLyricsDirectory,
                                modifier = Modifier.onFocusChanged { state ->
                                    if (state.isFocused) lyricsAuthorizeEntryHadFocus = true
                                },
                            )
                            Spacer(Modifier.height(Spacing.s4))
                            Text(
                                text = stringResource(R.string.player_authorize_directory_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = appColors.textTertiary,
                            )
                        }
                    }
                    if (onAuthorizeLyricsDirectory != null) {
                        AuthorizedTreeList(
                            trees = lyricsAutoMatchDirectory.trees,
                            onRemove = onRemoveAuthorizedTree,
                            fallbackFocusRequester = if (lyricsLabel != null) {
                                changeLyricsFocusRequester
                            } else {
                                pickLyricsFocusRequester
                            },
                            fallbackIsFocused = {
                                if (lyricsLabel != null) changeLyricsButtonFocused else pickLyricsButtonFocused
                            },
                        )
                    }
                }
            }
            if (scrollState.canScrollForward) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(AppSize.ScrollHintFadeHeight)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    appColors.surface.withOverlayAlpha(0f),
                                    appColors.surface,
                                ),
                            ),
                        ),
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = AppSpacing.sheetHorizontal,
                    end = AppSpacing.sheetHorizontal,
                    top = AppSpacing.inlineGap,
                    bottom = AppSpacing.sheetBottom,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.weight(1f))
            SheetTextAction(
                text = stringResource(R.string.player_action_done),
                enabled = true,
                onClick = onClose,
            )
        }
    }
}

private fun subtitleEncodingLabelRes(option: SubtitleEncodingOption): Int = when (option) {
    SubtitleEncodingOption.AUTO -> R.string.player_subtitle_encoding_auto
    SubtitleEncodingOption.UTF_8 -> R.string.player_subtitle_encoding_utf8
    SubtitleEncodingOption.GBK -> R.string.player_subtitle_encoding_gbk
    SubtitleEncodingOption.BIG5 -> R.string.player_subtitle_encoding_big5
}

@Composable
private fun TrackOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = MaterialTheme.shapes.extraSmall
    val interactionSource = remember { MutableInteractionSource() }
    val focusIndication = rememberAppFocusIndicationForShape(shape)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = focusIndication,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .heightIn(min = AppList.rowMinHeight)
            .padding(vertical = Spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = if (selected) appColors.accent else appColors.textPrimary,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                imageVector = AppIcons.Check,
                contentDescription = null,
                tint = appColors.accent,
                modifier = Modifier.size(AppIconSize.s20),
            )
        }
    }
}

/** 已授权文件夹列表：展示可读目录名、带目录名的移除按钮，移除后把焦点交还首行或稳定按钮。 */
@Composable
private fun AuthorizedTreeList(
    trees: List<String>,
    onRemove: (String) -> Unit,
    fallbackFocusRequester: FocusRequester,
    fallbackIsFocused: () -> Boolean,
) {
    if (trees.isEmpty()) return
    val firstRemoveFocusRequester = remember { FocusRequester() }
    var firstRemoveFocused by remember { mutableStateOf(false) }
    var pendingFocusRestore by remember { mutableStateOf(false) }
    val rootFallback = stringResource(R.string.player_authorized_folder_root)
    LaunchedEffect(trees) {
        if (!pendingFocusRestore) return@LaunchedEffect
        pendingFocusRestore = false
        if (trees.isNotEmpty()) {
            requestFocusWithRetry(
                focusRequester = firstRemoveFocusRequester,
                isFocused = { firstRemoveFocused },
                tag = "AuthorizedTreeList",
            )
        } else {
            requestFocusWithRetry(
                focusRequester = fallbackFocusRequester,
                isFocused = fallbackIsFocused,
                tag = "AuthorizedTreeList",
            )
        }
    }
    Spacer(Modifier.height(AppSpacing.sectionGap))
    PlayerSheetSectionTitle(text = stringResource(R.string.player_authorized_folders_title))
    Spacer(Modifier.height(Spacing.s8))
    trees.forEachIndexed { index, treeUri ->
        val displayName = authorizedTreeDisplayName(treeUri, rootFallback)
        val removeLabel = stringResource(R.string.player_remove_authorized_folder_named, displayName)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AppList.rowMinHeight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = displayName,
                style = MaterialTheme.typography.titleSmall,
                color = appColors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(Spacing.s8))
            SheetTextAction(
                text = stringResource(R.string.player_remove_authorized_folder),
                enabled = true,
                onClick = { onRemove(treeUri) },
                modifier = Modifier
                    .then(
                        if (index == 0) {
                            Modifier
                                .focusRequester(firstRemoveFocusRequester)
                                .onFocusChanged { state -> firstRemoveFocused = state.isFocused }
                        } else {
                            Modifier
                        },
                    )
                    .onFocusChanged { state -> if (state.isFocused) pendingFocusRestore = true }
                    .semantics { contentDescription = removeLabel },
            )
        }
    }
}
