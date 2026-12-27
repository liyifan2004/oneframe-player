/*
[INPUT]: 依赖 Compose foundation（background、布局、IntrinsicSize、rememberScrollState、selectableGroup、verticalScroll）、Material3（Icon、Text）、runtime（Composable、getValue、mutableStateOf、rememberSaveable、setValue）、ui.res.stringResource、ui.semantics（heading、semantics、stateDescription）、ui.graphics（RectangleShape、graphicsLayer）、R.string 的 player_settings_*、player_follow_system_brightness、player_*、settings_* 资源；依赖 data.MediaItemEntity、domain（AbRepeatPolicy、AbRepeatState、AppSettings、RotationTransition、SpeedApplyScope）、ui.components（AppButton、AppButtonVariant、AppCard、AppClickableSurface、AppSlider、AppSliderOptions、AppSwitch、ChoiceChip）、ui.theme（AppComponentTokens、AppIconSize、AppIcons、AppRadii、AppSpacing、AppTextStyles、Spacing、appDesignPalette、tabular）与同包 PlayerSheetHeader、PlayerSpeedSection、PlayerGestureSection、PlayerToolsSection、AbRepeatSection、MediaInfoSection、PlayerResizeModes、shouldShowPlayerResizeSetting、isExternalMediaId、formatBrightnessPercent、PlayerTechInfoState
[OUTPUT]: 导出 PlayerSettingsSheetContent（单层内联播放设置面板，固定 PlayerSheetHeader 标题 + 关闭 × 在滚动区之外）、PlayerSettingsState、PlayerSettingsCallbacks、PlayerSheetSectionTitle，以及 internal 行组件 PlayerSettingsSection/PlayerSettingsDivider/PlayerSettingsRowFrame/PlayerSettingsSwitchRow/PlayerSettingsSliderRow/PlayerSettingsSegmentedRow/PlayerSettingsSegmentedGridRow；媒体工具与手势分区分别由同目录 PlayerSettingsTools.kt 与 PlayerSettingsGestureSection.kt 提供
[POS]: ui/player 的唯一播放设置面板。顶部为不随滚动移出的共享 PlayerSheetHeader（滚动区顶部叠 12dp surface 渐隐遮挡滚动残行）（标题「播放设置」+ 关闭 ×，onClose 默认空操作供预览/测试），其余分区在下方独立滚动区；分区顺序为播放速度、音轨与字幕入口、画面、常驻显示、手势、其他、媒体工具、媒体信息与 A-B 循环；音轨与字幕入口在面板内打开音轨字幕弹层，常驻显示分区提供标题/路径常驻与进度条常驻两个开关；播放速度分区只保留当前倍速入口、倍速生效范围与保持音高，点击当前倍速进入倍速专属面板；开关、分段芯片与滑杆分别承担布尔、枚举与连续值；滚动区顶部叠 12dp surface 渐隐遮挡滚动残行；每行经统一行容器 PlayerSettingsRowFrame 渲染左侧标题 + 说明、可选行尾值、右侧控件或下方控件与 16/12 内边距、hairline 分隔；亮度改为面板内滑杆并在其下提供跟随系统亮度入口（AppButton Ghost 调用 onFollowSystemBrightness），播放队列与定时停止保留底部入口，音轨字幕改由本面板承载；媒体信息区经 onPlaybackHistoryClick 回调提供播放记录入口；媒体工具分区见 PlayerSettingsTools.kt，手势分区见 PlayerSettingsGestureSection.kt。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.AbRepeatPolicy
import com.liyifan.oneframe.domain.AbRepeatState
import com.liyifan.oneframe.domain.AppSettings
import com.liyifan.oneframe.domain.RotationTransition
import com.liyifan.oneframe.domain.SpeedApplyScope
import com.liyifan.oneframe.ui.components.AppButton
import com.liyifan.oneframe.ui.components.AppButtonVariant
import com.liyifan.oneframe.ui.components.AppCard
import com.liyifan.oneframe.ui.components.AppClickableSurface
import com.liyifan.oneframe.ui.components.AppSlider
import com.liyifan.oneframe.ui.components.AppSliderOptions
import com.liyifan.oneframe.ui.components.AppSwitch
import com.liyifan.oneframe.ui.components.ChoiceChip
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.tabular

private const val BRIGHTNESS_MIN = 0.01f
private const val BRIGHTNESS_MAX = 1f
private const val PLAYER_SETTINGS_SEGMENT_GRID_COLUMNS = 3

/** 播放设置面板的全部展示状态与回调；数据类承载组合参数，避免单函数超长参数列表。 */
data class PlayerSettingsState(
    val item: MediaItemEntity,
    val isVideo: Boolean,
    val currentSpeed: Float,
    val brightnessValue: Float,
    val resizeIndex: Int,
    val abRepeatState: AbRepeatState = AbRepeatPolicy.start(),
    val techInfo: PlayerTechInfoState = PlayerTechInfoState(),
    val settings: AppSettings = AppSettings(),
    val positionMs: () -> Long = { 0L },
    val durationMs: () -> Long = { 0L },
)

data class PlayerSettingsCallbacks(
    val onSpeedPreview: (Float) -> Unit = {},
    val onSpeedCommit: (Float) -> Unit = {},
    val onOpenSpeedSheet: () -> Unit = {},
    val onSpeedScopeChange: (SpeedApplyScope) -> Unit = {},
    val onPreservePitchChange: (Boolean) -> Unit = {},
    val onSelectResize: (Int) -> Unit = {},
    val onBrightnessChange: (Float) -> Unit = {},
    val onFollowSystemBrightness: (() -> Unit)? = null,
    val onHorizontalSeekChange: (Boolean) -> Unit = {},
    val onDoubleTapSeekChange: (Boolean) -> Unit = {},
    val onStepSeekChange: (Boolean) -> Unit = {},
    val onLongPressSpeedEnabledChange: (Boolean) -> Unit = {},
    val onLongPressSpeedChange: (Float) -> Unit = {},
    val onSeekBackwardStepSelect: (Long) -> Unit = {},
    val onSeekForwardStepSelect: (Long) -> Unit = {},
    val onPersistentTitleChange: (Boolean) -> Unit = {},
    val onPersistentProgressChange: (Boolean) -> Unit = {},
    val onTracksClick: (() -> Unit)? = null,
    val onRotationTransitionSelect: (RotationTransition) -> Unit = {},
    val onResetGestureGuide: () -> Unit = {},
    val onTagsClick: (() -> Unit)? = null,
    val onOpenDirectory: (() -> Unit)? = null,
    val onOpenGlobalSettings: (() -> Unit)? = null,
    val onSetAbA: () -> Unit = {},
    val onSetAbB: () -> Unit = {},
    val onClearAb: () -> Unit = {},
    val isRecording: Boolean = false,
    val onToggleScreenRecording: (() -> Unit)? = null,
    val isCapturing: Boolean = false,
    val onCaptureFrame: (() -> Unit)? = null,
    val onStepFrame: ((Int) -> Unit)? = null,
    val onSharePlaybackPosition: (() -> Unit)? = null,
    val onShareMediaFile: (() -> Unit)? = null,
    val onOpenMediaExternally: (() -> Unit)? = null,
    val onPlaybackHistoryClick: (() -> Unit)? = null,
)

internal data class PlayerSettingsSliderSpec(
    val title: String,
    val description: String,
    val valueLabel: String,
    val value: Float,
    val options: AppSliderOptions,
)

internal data class PlayerSettingsSegment<T>(
    val value: T,
    val label: String,
)

@Composable
fun PlayerSettingsSheetContent(
    state: PlayerSettingsState,
    callbacks: PlayerSettingsCallbacks = PlayerSettingsCallbacks(),
    onClose: () -> Unit = {},
) {
    val palette = appDesignPalette
    Column(modifier = Modifier.fillMaxWidth()) {
        PlayerSheetHeader(
            title = stringResource(R.string.player_settings_title),
            onClose = onClose,
        )
        Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
        PlayerSheetScrollTopFade {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = AppSpacing.sheetHorizontal)
                    .padding(bottom = AppSpacing.sheetBottom),
            ) {
                PlayerSpeedSection(currentSpeed = state.currentSpeed, settings = state.settings, callbacks = callbacks)
                if (callbacks.onTracksClick != null) {
                    Spacer(Modifier.height(AppSpacing.sectionGap))
                    PlayerTracksSection(onTracksClick = callbacks.onTracksClick)
                }
                Spacer(Modifier.height(AppSpacing.sectionGap))
                PlayerPictureSection(state = state, callbacks = callbacks)
                Spacer(Modifier.height(AppSpacing.sectionGap))
                PlayerPersistentChromeSection(state = state, callbacks = callbacks)
                Spacer(Modifier.height(AppSpacing.sectionGap))
                PlayerGestureSection(state = state, callbacks = callbacks)
                if (hasOtherRows(callbacks)) {
                    Spacer(Modifier.height(AppSpacing.sectionGap))
                    PlayerOtherSection(callbacks = callbacks)
                }
                if (isExternalMediaId(state.item.id)) {
                    Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
                    Text(
                        text = stringResource(R.string.player_settings_temp_media_note),
                        style = AppTextStyles.caption,
                        color = palette.textSecondary,
                    )
                }
                PlayerToolsSection(state = state, callbacks = callbacks)
                Spacer(Modifier.height(AppSpacing.sectionGap))
                PlayerMediaInfoSection(state = state, callbacks = callbacks)
                if (state.settings.abRepeatEnabled) {
                    Spacer(Modifier.height(AppSpacing.sectionGap))
                    PlayerAbRepeatCard(state = state, callbacks = callbacks)
                }
            }
        }
    }
}

@Composable
internal fun PlayerSheetSectionTitle(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = AppTextStyles.heading,
        color = appDesignPalette.textPrimary,
        modifier = modifier.semantics { heading() },
    )
}

@Composable
internal fun PlayerSettingsSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        PlayerSheetSectionTitle(text = title)
        Spacer(Modifier.height(Spacing.s8))
        AppCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = Spacing.none,
            content = content,
        )
    }
}

@Composable
internal fun PlayerSettingsDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.s16)
            .height(AppComponentTokens.HairlineWidth)
            .background(appDesignPalette.borderHairline),
    )
}

@Composable
private fun PlayerSettingsRowDescription(description: String) {
    Spacer(Modifier.height(Spacing.s4))
    Text(
        text = description,
        style = AppTextStyles.caption,
        color = appDesignPalette.textSecondary,
    )
}

private fun Modifier.playerSettingsRowStateDescription(stateDescription: String?): Modifier = if (stateDescription == null) {
    this
} else {
    semantics { this.stateDescription = stateDescription }
}

internal data class PlayerSettingsRowSlots(
    val headerTrailing: (@Composable () -> Unit)? = null,
    val below: (@Composable () -> Unit)? = null,
    val trailing: (@Composable () -> Unit)? = null,
)

internal data class PlayerSettingsRowClick(
    val onClick: () -> Unit,
    val onClickLabel: String,
    val stateDescription: String? = null,
)

@Composable
internal fun PlayerSettingsRowFrame(
    title: String,
    description: String?,
    click: PlayerSettingsRowClick? = null,
    slots: PlayerSettingsRowSlots = PlayerSettingsRowSlots(),
) {
    val palette = appDesignPalette
    val content: @Composable () -> Unit = {
        Column(
            modifier = Modifier.fillMaxWidth()
                .heightIn(min = AppComponentTokens.TouchTarget)
                .padding(horizontal = Spacing.s16, vertical = Spacing.s12),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = title,
                            style = AppTextStyles.item,
                            color = palette.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        slots.headerTrailing?.invoke()
                    }
                    if (!description.isNullOrBlank()) {
                        PlayerSettingsRowDescription(description)
                    }
                }
                slots.trailing?.let { trailing ->
                    Spacer(Modifier.width(Spacing.s12))
                    trailing()
                }
            }
            slots.below?.let { below ->
                Spacer(Modifier.height(Spacing.s8))
                below()
            }
        }
    }
    if (click == null) {
        content()
    } else {
        AppClickableSurface(
            onClick = click.onClick,
            modifier = Modifier
                .fillMaxWidth()
                .playerSettingsRowStateDescription(click.stateDescription),
            shape = RectangleShape,
            color = palette.surface,
            contentColor = palette.textPrimary,
            focusCornerRadius = AppRadii.control,
            onClickLabel = click.onClickLabel,
            content = content,
        )
    }
}

@Composable
internal fun PlayerSettingsSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    PlayerSettingsRowFrame(
        title = title,
        description = description,
        slots = PlayerSettingsRowSlots(
            trailing = {
                AppSwitch(
                    checked = checked,
                    onCheckedChange = onCheckedChange,
                    contentDescription = title,
                )
            },
        ),
    )
}

@Composable
internal fun PlayerSettingsSliderRow(
    spec: PlayerSettingsSliderSpec,
    onValueChange: (Float) -> Unit,
) {
    val palette = appDesignPalette
    PlayerSettingsRowFrame(
        title = spec.title,
        description = spec.description,
        slots = PlayerSettingsRowSlots(
            headerTrailing = {
                Spacer(Modifier.width(Spacing.s8))
                Text(
                    text = spec.valueLabel,
                    style = AppTextStyles.item.tabular(),
                    color = palette.textPrimary,
                )
            },
            below = {
                AppSlider(
                    value = spec.value,
                    onValueChange = onValueChange,
                    modifier = Modifier.fillMaxWidth(),
                    options = spec.options,
                )
            },
        ),
    )
}

@Composable
internal fun <T> PlayerSettingsSegmentedRow(
    title: String,
    description: String?,
    options: List<PlayerSettingsSegment<T>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    PlayerSettingsRowFrame(
        title = title,
        description = description,
        slots = PlayerSettingsRowSlots(
            below = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max)
                        .selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
                ) {
                    options.forEach { option ->
                        ChoiceChip(
                            text = option.label,
                            selected = option.value == selected,
                            onClick = { onSelect(option.value) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                }
            },
        ),
    )
}

@Composable
internal fun <T> PlayerSettingsSegmentedGridRow(
    title: String,
    description: String?,
    options: List<PlayerSettingsSegment<T>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    PlayerSettingsRowFrame(
        title = title,
        description = description,
        slots = PlayerSettingsRowSlots(
            below = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
                ) {
                    options.chunked(PLAYER_SETTINGS_SEGMENT_GRID_COLUMNS).forEach { rowOptions ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
                        ) {
                            rowOptions.forEach { option ->
                                ChoiceChip(
                                    text = option.label,
                                    selected = option.value == selected,
                                    onClick = { onSelect(option.value) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                )
                            }
                            repeat(PLAYER_SETTINGS_SEGMENT_GRID_COLUMNS - rowOptions.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            },
        ),
    )
}

@Composable
private fun PlayerSettingsActionRow(
    title: String,
    description: String,
    onClick: () -> Unit,
) {
    val palette = appDesignPalette
    PlayerSettingsRowFrame(
        title = title,
        description = description,
        click = PlayerSettingsRowClick(onClick = onClick, onClickLabel = title),
        slots = PlayerSettingsRowSlots(
            trailing = {
                Icon(
                    imageVector = AppIcons.ChevronRight,
                    contentDescription = null,
                    tint = palette.textTertiary,
                    modifier = Modifier.size(AppIconSize.control),
                )
            },
        ),
    )
}

@Composable
private fun PlayerTracksSection(onTracksClick: () -> Unit) {
    PlayerSettingsSection(title = stringResource(R.string.player_tracks_and_subtitles)) {
        PlayerSettingsActionRow(
            title = stringResource(R.string.player_settings_tracks_entry_title),
            description = stringResource(R.string.player_settings_tracks_entry_hint),
            onClick = onTracksClick,
        )
    }
}

@Composable
private fun PlayerPersistentChromeSection(
    state: PlayerSettingsState,
    callbacks: PlayerSettingsCallbacks,
) {
    PlayerSettingsSection(title = stringResource(R.string.player_settings_section_persistent)) {
        PlayerSettingsSwitchRow(
            title = stringResource(R.string.player_settings_persistent_title_title),
            description = stringResource(R.string.player_settings_persistent_title_hint),
            checked = state.settings.persistentPlayerTitle,
            onCheckedChange = callbacks.onPersistentTitleChange,
        )
        PlayerSettingsDivider()
        PlayerSettingsSwitchRow(
            title = stringResource(R.string.player_settings_persistent_progress_title),
            description = stringResource(R.string.player_settings_persistent_progress_hint),
            checked = state.settings.persistentPlayerProgress,
            onCheckedChange = callbacks.onPersistentProgressChange,
        )
    }
}

@Composable
private fun PlayerPictureSection(
    state: PlayerSettingsState,
    callbacks: PlayerSettingsCallbacks,
) {
    PlayerSettingsSection(title = stringResource(R.string.player_settings_section_picture)) {
        if (shouldShowPlayerResizeSetting(state.isVideo)) {
            val resizeOptions = PlayerResizeModes.mapIndexed { index, mode ->
                PlayerSettingsSegment(value = index, label = stringResource(mode.second))
            }
            PlayerSettingsSegmentedRow(
                title = stringResource(R.string.player_settings_resize),
                description = stringResource(R.string.player_settings_resize_hint),
                options = resizeOptions,
                selected = state.resizeIndex.coerceIn(0, PlayerResizeModes.lastIndex),
                onSelect = callbacks.onSelectResize,
            )
            PlayerSettingsDivider()
        }
        val brightness = state.brightnessValue.coerceIn(BRIGHTNESS_MIN, BRIGHTNESS_MAX)
        PlayerSettingsSliderRow(
            spec = PlayerSettingsSliderSpec(
                title = stringResource(R.string.player_settings_brightness),
                description = stringResource(R.string.player_settings_brightness_hint),
                valueLabel = formatBrightnessPercent(brightness),
                value = brightness,
                options = AppSliderOptions(
                    valueRange = BRIGHTNESS_MIN..BRIGHTNESS_MAX,
                    contentDescription = stringResource(R.string.player_brightness_slider_description),
                ),
            ),
            onValueChange = callbacks.onBrightnessChange,
        )
        val followSystem = callbacks.onFollowSystemBrightness
        if (followSystem != null) {
            PlayerSettingsDivider()
            PlayerSettingsRowFrame(
                title = stringResource(R.string.player_settings_brightness_follow_system_title),
                description = stringResource(R.string.player_settings_brightness_follow_system_hint),
                slots = PlayerSettingsRowSlots(
                    trailing = {
                        AppButton(
                            text = stringResource(R.string.player_follow_system_brightness),
                            onClick = followSystem,
                            variant = AppButtonVariant.Ghost,
                        )
                    },
                ),
            )
        }
    }
}

private fun hasOtherRows(callbacks: PlayerSettingsCallbacks): Boolean = callbacks.onTagsClick != null ||
    callbacks.onOpenDirectory != null ||
    callbacks.onOpenGlobalSettings != null

@Composable
private fun PlayerOtherSection(callbacks: PlayerSettingsCallbacks) {
    val entries = listOfNotNull(
        callbacks.onTagsClick?.let {
            Triple(R.string.player_settings_tags, R.string.player_settings_tags_hint, it)
        },
        callbacks.onOpenDirectory?.let {
            Triple(
                R.string.player_settings_open_directory,
                R.string.player_settings_open_directory_hint,
                it,
            )
        },
        callbacks.onOpenGlobalSettings?.let {
            Triple(
                R.string.player_settings_global,
                R.string.player_settings_global_hint,
                it,
            )
        },
    )
    PlayerSettingsSection(title = stringResource(R.string.player_settings_section_other)) {
        entries.forEachIndexed { index, (titleRes, descriptionRes, onClick) ->
            if (index > 0) PlayerSettingsDivider()
            PlayerSettingsActionRow(
                title = stringResource(titleRes),
                description = stringResource(descriptionRes),
                onClick = onClick,
            )
        }
    }
}

@Composable
private fun PlayerMediaInfoSection(
    state: PlayerSettingsState,
    callbacks: PlayerSettingsCallbacks,
) {
    var infoExpanded by rememberSaveable { mutableStateOf(false) }
    val infoStateDescription = stringResource(
        if (infoExpanded) {
            R.string.player_settings_media_info_expanded
        } else {
            R.string.player_settings_media_info_collapsed
        },
    )
    val mediaInfoToggleLabel = stringResource(R.string.player_settings_media_info_toggle)
    PlayerSettingsSection(title = stringResource(R.string.player_settings_section_info)) {
        PlayerMediaInfoToggleRow(
            title = state.item.title.ifBlank { state.item.fileName },
            expanded = infoExpanded,
            stateDescription = infoStateDescription,
            onClickLabel = mediaInfoToggleLabel,
            onClick = { infoExpanded = !infoExpanded },
        )
        if (infoExpanded) {
            PlayerSettingsDivider()
            PlayerMediaInfoContent(state, callbacks)
        }
    }
}

@Composable
private fun PlayerMediaInfoToggleRow(
    title: String,
    expanded: Boolean,
    stateDescription: String,
    onClickLabel: String,
    onClick: () -> Unit,
) {
    val palette = appDesignPalette
    PlayerSettingsRowFrame(
        title = title,
        description = null,
        click = PlayerSettingsRowClick(
            onClick = onClick,
            onClickLabel = onClickLabel,
            stateDescription = stateDescription,
        ),
        slots = PlayerSettingsRowSlots(
            trailing = {
                Icon(
                    imageVector = AppIcons.ChevronRight,
                    contentDescription = null,
                    tint = palette.textTertiary,
                    modifier = Modifier
                        .size(AppIconSize.control)
                        .graphicsLayer { rotationZ = if (expanded) 90f else 0f },
                )
            },
        ),
    )
}

@Composable
private fun PlayerMediaInfoContent(
    state: PlayerSettingsState,
    callbacks: PlayerSettingsCallbacks,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.s16, vertical = Spacing.s12),
    ) {
        MediaInfoSection(
            item = state.item,
            positionMs = state.positionMs(),
            durationMs = state.durationMs(),
            techInfo = state.techInfo,
            showTitle = false,
            showActions = false,
            onOpenPlaybackHistory = callbacks.onPlaybackHistoryClick,
        )
    }
}

@Composable
private fun PlayerAbRepeatCard(
    state: PlayerSettingsState,
    callbacks: PlayerSettingsCallbacks,
) {
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = AppSpacing.cardPadding,
    ) {
        AbRepeatSection(
            state = state.abRepeatState,
            currentPositionMs = state.positionMs(),
            durationMs = state.durationMs(),
            onSetA = callbacks.onSetAbA,
            onSetB = callbacks.onSetAbB,
            onClearAb = callbacks.onClearAb,
        )
    }
}
