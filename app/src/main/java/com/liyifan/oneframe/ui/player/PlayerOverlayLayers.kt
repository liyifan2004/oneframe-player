/*
[INPUT]: 依赖 android.view（Gravity/WindowManager）、Compose animation（AnimatedVisibility/fadeIn/fadeOut/tween）、foundation.layout（Box/BoxScope/FlowRow/Row/Spacer/heightIn/padding/size/width/windowInsetsPadding）、material3（Icon/MaterialTheme/Surface/Text）、runtime（Composable/SideEffect/key）、ui（Alignment/Modifier/Dp/LocalDensity/LocalView）、ui.focus.FocusRequester、ui.res.stringResource、ui.semantics、ui.window（Dialog/DialogProperties/DialogWindowProvider）、data.MediaItemEntity、ui.components（AppClickableSurface/AppSpinner/appTopSafeInsets/rememberTelevisionOverscanHorizontal/rememberTelevisionOverscanVertical）、ui.theme（AppComponentTokens/AppIconSize/AppIcons/AppPlayerLayout/AppSpacing/MediaOverlayTokens/MotionDuration/MotionEasing/Spacing/appColors）、R.string.player_* 与同包 EndedOverlay、ErrorOverlay、RemoveCurrentMediaDialog、PlayerLockOverlay、PlayerTopBarOverlay、IncognitoBadgeHost、PlayerHudPill、shouldOfferRemoveFromLibrary、shouldShowRecordingIndicator、playbackErrorMessageRes
[OUTPUT]: 导出 internal SheetFeedbackOverlay、PlayerTopBarHost、PlayerEndedOverlayHost、PlayerErrorOverlayHost、PlayerLockOverlayHost、PlayerRecordingIndicatorHost、BufferingOverlayHost、LiveAnnouncementNode、GestureHintBanner、RecordingIndicator 与私有 SheetHudDialog、BufferingOverlay
[POS]: ui/player 的浮层宿主层：装配顶栏（可选 folderName 透传至 PlayerTopBarOverlay）与独立无痕徽标、弹层 HUD 反馈、缓冲指示、结束/错误/移除确认/锁定遮罩、录制指示与手势提示；PlayerScreenLayout 计算状态并接线焦点与回调。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.view.Gravity
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.ui.components.AppClickableSurface
import com.liyifan.oneframe.ui.components.AppSpinner
import com.liyifan.oneframe.ui.components.appTopSafeInsets
import com.liyifan.oneframe.ui.components.rememberTelevisionOverscanHorizontal
import com.liyifan.oneframe.ui.components.rememberTelevisionOverscanVertical
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppPlayerLayout
import com.liyifan.oneframe.ui.theme.AppSize
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.MotionDuration
import com.liyifan.oneframe.ui.theme.MotionEasing
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appColors

@Composable
internal fun BoxScope.SheetFeedbackOverlay(
    ui: PlayerScreenState,
    sheetVisible: Boolean,
    isInPip: Boolean,
) {
    if (!sheetVisible || isInPip) return
    val hud = ui.hud
    if (ui.hudVisible && hud != null) {
        SheetHudDialog(hud = hud, revision = ui.hudRevision)
    }
}

@Composable
private fun SheetHudDialog(
    hud: PlayerHud,
    revision: Int,
) {
    val density = LocalDensity.current
    val verticalOffsetPx = with(density) { AppSize.PlayerHudVerticalOffset.roundToPx() }
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.apply {
                clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                addFlags(
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                )
                setDimAmount(0f)
                setLayout(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                )
                val params = attributes
                params.gravity = Gravity.CENTER
                params.y = -verticalOffsetPx
                attributes = params
            }
        }
        Box(contentAlignment = Alignment.Center) {
            key(revision) {
                PlayerHudPill(hud = hud)
            }
        }
    }
}

@Composable
internal fun BoxScope.PlayerTopBarHost(
    item: MediaItemEntity,
    downFocusRequester: FocusRequester?,
    isVideo: Boolean,
    controlsVisible: Boolean,
    hasPlaybackError: Boolean,
    incognitoActive: Boolean,
    isInPip: Boolean,
    isEnded: Boolean,
    actions: PlayerScreenActions,
    onSettingsClick: () -> Unit,
    settingsTriggerModifier: Modifier,
    isLocked: Boolean,
    isLandscape: Boolean,
    modifier: Modifier,
    gestureHint: (@Composable () -> Unit)?,
    incognitoBadgeVisible: Boolean,
    badgePlacement: IncognitoBadgePlacement,
    folderName: String? = null,
) {
    PlayerTopBarOverlay(
        item = item,
        folderName = folderName,
        downFocusRequester = downFocusRequester,
        isVideo = isVideo,
        controlsVisible = controlsVisible,
        hasPlaybackError = hasPlaybackError,
        incognitoActive = incognitoActive,
        isInPip = isInPip,
        isEnded = isEnded,
        actions = actions,
        onSettingsClick = onSettingsClick,
        settingsTriggerModifier = settingsTriggerModifier,
        isLocked = isLocked,
        isLandscape = isLandscape,
        modifier = modifier,
        gestureHint = gestureHint,
    )
    if (incognitoBadgeVisible &&
        badgePlacement == IncognitoBadgePlacement.STANDALONE
    ) {
        val tvOverscanHorizontal = rememberTelevisionOverscanHorizontal()
        val tvOverscanVertical = rememberTelevisionOverscanVertical()
        IncognitoBadgeHost(
            incognitoActive = true,
            isVideo = isVideo,
            actions = actions,
            modifier = Modifier
                .align(Alignment.TopStart)
                .windowInsetsPadding(appTopSafeInsets())
                .padding(
                    start = AppSpacing.cardPaddingCompact + tvOverscanHorizontal,
                    top = AppSpacing.inlineGap + tvOverscanVertical,
                ),
        )
    }
}

@Composable
internal fun PlayerEndedOverlayHost(
    isInPip: Boolean,
    ui: PlayerScreenState,
    item: MediaItemEntity,
    state: PlayerUiState,
    actions: PlayerScreenActions,
) {
    AnimatedVisibility(
        visible = !isInPip && !ui.isControlsLocked && ui.isEnded && ui.playbackErrorCategory == null,
        enter = fadeIn(tween(MotionDuration.Entrance, easing = MotionEasing.EmphasizedDecelerate)),
        exit = fadeOut(tween(MotionDuration.Standard, easing = MotionEasing.EmphasizedAccelerate)),
    ) {
        EndedOverlay(
            item = item,
            hasNext = state.hasNext && !ui.endedBySleepTimer,
            onReplay = actions.replayCurrent,
            onNext = actions.goNext,
            onBack = actions.onBack,
        )
    }
}

@Composable
internal fun PlayerErrorOverlayHost(
    ui: PlayerScreenState,
    item: MediaItemEntity,
    state: PlayerUiState,
    isInPip: Boolean,
    actions: PlayerScreenActions,
    onReenterExternalUrl: (() -> Unit)?,
    isInternalMedia: Boolean,
    onRemoveCurrentMedia: (() -> Unit)?,
    onClearMediaRemovalFailure: () -> Unit,
    showRemoveCurrentMediaDialog: Boolean,
    onShowRemoveCurrentMediaDialog: (Boolean) -> Unit,
    removingCurrentMedia: Boolean,
    removeCurrentMediaFailed: Boolean,
    removeActionFocusRequester: FocusRequester?,
    reenterUrlActionFocusRequester: FocusRequester?,
) {
    ui.playbackErrorCategory?.let { category ->
        AnimatedVisibility(
            visible = !isInPip && !ui.isControlsLocked,
            enter = fadeIn(tween(MotionDuration.Entrance, easing = MotionEasing.EmphasizedDecelerate)),
            exit = fadeOut(tween(MotionDuration.Standard, easing = MotionEasing.EmphasizedAccelerate)),
        ) {
            ErrorOverlay(
                message = stringResource(playbackErrorMessageRes(category)),
                onBack = actions.onBack,
                onRetry = actions.retryCurrent,
                onNext = if (state.hasNext) actions.goNext else null,
                detail = ui.playbackErrorDetail,
                category = category,
                onReenterExternalUrl = onReenterExternalUrl,
                onOpenDirectory = if (isInternalMedia) {
                    { actions.onOpenDirectory(item.folderId, item.parentPath) }
                } else {
                    null
                },
                onRemoveFromLibrary = if (
                    shouldOfferRemoveFromLibrary(category, isInternalMedia) &&
                    onRemoveCurrentMedia != null
                ) {
                    {
                        onClearMediaRemovalFailure()
                        onShowRemoveCurrentMediaDialog(true)
                    }
                } else {
                    null
                },
                removeActionFocusRequester = removeActionFocusRequester,
                reenterUrlActionFocusRequester = reenterUrlActionFocusRequester,
            )
        }
    }
    val removeCurrentMediaAction = onRemoveCurrentMedia
    if (showRemoveCurrentMediaDialog && removeCurrentMediaAction != null && ui.playbackErrorCategory != null) {
        RemoveCurrentMediaDialog(
            errorMessage = if (removeCurrentMediaFailed) {
                stringResource(R.string.player_error_remove_failed)
            } else {
                null
            },
            onConfirm = {
                if (!removingCurrentMedia) {
                    removeCurrentMediaAction()
                }
            },
            onDismiss = {
                if (!removingCurrentMedia) {
                    onClearMediaRemovalFailure()
                    onShowRemoveCurrentMediaDialog(false)
                }
            },
            returnFocusRequester = removeActionFocusRequester,
            removing = removingCurrentMedia,
        )
    }
}

@Composable
internal fun BoxScope.PlayerLockOverlayHost(
    ui: PlayerScreenState,
    actions: PlayerScreenActions,
) {
    PlayerLockOverlay(
        locked = ui.isControlsLocked,
        unlockOverlayVisible = ui.lockOverlayVisible,
        touchExplorationEnabled = ui.touchExplorationEnabled,
        lockOverlayRevision = ui.lockOverlayRevision,
        onTapLockedScreen = actions.showLockUnlockOverlay,
        onHideUnlockOverlay = actions.hideLockUnlockOverlay,
        onUnlock = { actions.unlockControls() },
    )
}

@Composable
internal fun BoxScope.PlayerRecordingIndicatorHost(
    isRecording: Boolean,
    onStopRecording: (() -> Unit)?,
    isInPip: Boolean,
    terminalOverlayActive: Boolean,
) {
    if (
        shouldShowRecordingIndicator(
            isRecording = isRecording,
            isInPip = isInPip,
            terminalOverlayActive = terminalOverlayActive,
        )
    ) {
        val tvOverscanHorizontal = rememberTelevisionOverscanHorizontal()
        val tvOverscanVertical = rememberTelevisionOverscanVertical()
        RecordingIndicator(
            onStopRecording = onStopRecording,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(appTopSafeInsets())
                .padding(
                    top = AppPlayerLayout.recordingIndicatorTop + tvOverscanVertical,
                    end = AppSpacing.screenHorizontal + tvOverscanHorizontal,
                ),
        )
    }
}

@Composable
internal fun BoxScope.BufferingOverlayHost(
    ui: PlayerScreenState,
    isVideo: Boolean,
    isInPip: Boolean,
    tabletopTopPaneHeight: Dp? = null,
) {
    if (isInPip || ui.isEnded || ui.playbackErrorCategory != null || !ui.isBuffering) return
    BufferingOverlay(isVideo = isVideo, tabletopTopPaneHeight = tabletopTopPaneHeight)
}

@Composable
private fun BoxScope.BufferingOverlay(
    isVideo: Boolean,
    tabletopTopPaneHeight: Dp? = null,
) {
    val bufferingLabel = stringResource(R.string.player_buffering)
    val placementModifier = if (tabletopTopPaneHeight != null) {
        Modifier
            .align(Alignment.TopCenter)
            .padding(
                top = ((tabletopTopPaneHeight - AppPlayerLayout.bufferingIndicatorSize) / 2f)
                    .coerceAtLeast(Spacing.none),
            )
    } else {
        Modifier.align(Alignment.Center)
    }
    AppSpinner(
        modifier = placementModifier
            .semantics {
                contentDescription = bufferingLabel
                liveRegion = LiveRegionMode.Polite
            },
        size = AppPlayerLayout.bufferingIndicatorSize,
        strokeWidth = AppComponentTokens.SpinnerLargeStroke,
        color = if (isVideo) MediaOverlayTokens.OverlayTextPrimary else appColors.textPrimary,
    )
}

@Composable
internal fun BoxScope.LiveAnnouncementNode(message: String, revision: Int) {
    if (message.isEmpty()) return
    key(revision) {
        Box(
            modifier = Modifier
                .size(AppComponentTokens.SemanticsAnchorSize)
                .semantics {
                    contentDescription = message
                    liveRegion = LiveRegionMode.Polite
                },
        )
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun GestureHintBanner(
    text: String,
    items: List<String>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dismissLabel = stringResource(R.string.player_gesture_hint_dismiss)
    val itemDot = stringResource(R.string.player_gesture_hint_dot)
    Box(
        modifier = modifier.clearAndSetSemantics {
            role = Role.Button
            contentDescription = text
            liveRegion = LiveRegionMode.Polite
            onClick(label = dismissLabel) {
                onDismiss()
                true
            }
        },
    ) {
        AppClickableSurface(
            onClick = onDismiss,
            modifier = Modifier.heightIn(min = AppComponentTokens.TouchTarget),
            shape = MaterialTheme.shapes.large,
            color = MediaOverlayTokens.scrimStrong,
            contentColor = MediaOverlayTokens.OverlayTextPrimary,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = Spacing.s16, vertical = Spacing.s12),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
                    verticalArrangement = Arrangement.spacedBy(Spacing.s4),
                ) {
                    items.forEach { hint ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = itemDot,
                                style = MaterialTheme.typography.labelMedium,
                                color = MediaOverlayTokens.overlayText,
                            )
                            Spacer(Modifier.width(Spacing.s4))
                            Text(
                                text = hint,
                                style = MaterialTheme.typography.labelMedium,
                                color = MediaOverlayTokens.OverlayTextPrimary,
                            )
                        }
                    }
                }
                Spacer(Modifier.width(Spacing.s8))
                Icon(
                    imageVector = AppIcons.Close,
                    contentDescription = null,
                    tint = MediaOverlayTokens.overlayText,
                    modifier = Modifier.size(AppIconSize.s18),
                )
            }
        }
    }
}

@Composable
internal fun RecordingIndicator(
    onStopRecording: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(R.string.player_recording_indicator)
    val stopLabel = stringResource(R.string.player_recording_indicator_stop)
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.s12, vertical = Spacing.s8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = AppIcons.StopCircle,
                contentDescription = null,
                tint = MediaOverlayTokens.OverlayTextPrimary,
                modifier = Modifier.size(AppIconSize.s16),
            )
            Spacer(Modifier.width(Spacing.s4))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MediaOverlayTokens.OverlayTextPrimary,
            )
        }
    }
    if (onStopRecording != null) {
        AppClickableSurface(
            onClick = onStopRecording,
            modifier = modifier
                .heightIn(min = AppComponentTokens.TouchTarget)
                .semantics {
                    stateDescription = stopLabel
                },
            shape = MaterialTheme.shapes.extraSmall,
            color = MediaOverlayTokens.scrim,
            contentColor = MediaOverlayTokens.OverlayTextPrimary,
            content = content,
        )
    } else {
        Surface(
            modifier = modifier.heightIn(min = AppComponentTokens.TouchTarget),
            shape = MaterialTheme.shapes.extraSmall,
            color = MediaOverlayTokens.scrim,
            contentColor = MediaOverlayTokens.OverlayTextPrimary,
            content = content,
        )
    }
}
