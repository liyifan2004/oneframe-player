/*
[INPUT]: 依赖 Compose foundation 点击/背景/布局/rememberScrollState/verticalScroll/imePadding/CircleShape/clip、Material3 Surface/Text/Icon、图标 Replay/SkipNext/Info、runtime（LaunchedEffect、remember、mutableStateOf、getValue、setValue、withFrameNanos）、ui.focus（FocusDirection、FocusManager、FocusRequester、focusRequester、onFocusChanged）、ui.platform.LocalFocusManager、ui.semantics（LiveRegionMode、contentDescription、heading、liveRegion、paneTitle、semantics、stateDescription）、ui.res.stringResource、ui.components（AppAlertDialog、AlertDialogInitialFocus、AppPrimaryButton、AppSecondaryButton、AppTextButton、EmptyState、rememberTelevisionOrKeyboardInput）、data.MediaItemEntity、domain（InteractionTiming、PlaybackErrorCategory、PlaybackErrorPolicy）、ui.theme、util.AppLog、kotlinx.coroutines.delay、R.string.player_* 资源与同包 SheetTextAction、playerErrorPrimaryAction
[OUTPUT]: 导出 EndedOverlay（本地化完结 announcement）、ErrorOverlay（可选 onReenterExternalUrl 修改链接与 reenterUrlActionFocusRequester 触发焦点、onOpenDirectory 打开所在目录、onRemoveFromLibrary 从媒体库移除入口与 removeActionFocusRequester）、RemoveCurrentMediaDialog（移除当前媒体的确认弹窗，支持 returnFocusRequester 与 removing 进行中状态：禁用确认/取消并显示「正在移除…」与进行中状态描述，失败保留内联提示并恢复可操作）、PlayerErrorContent（可选 onRetry 重新加载、onReenterExternalUrl 重新输入网络链接与 reenterUrlFocusRequester 主操作触发焦点）组合函数、internal class FocusRequestTarget（接受可选 FocusRequester 的外部焦点请求器，含实际 FocusState.hasFocus 状态与 modifier()）与 internal suspend requestFocusWithRetry(target, tag, focusManager) / requestFocusWithRetry(focusRequester, isFocused, tag, focusManager): Boolean
[POS]: ui/player 的播放终态与错误视图（安全区避让系统栏与开孔，播完弹层可滚动）。共用 PlayerOverlayScaffold（遮罩底色取 MediaOverlayTokens.scrimStrong/scrimDense，仅 TV/键盘输入自动聚焦主按钮，触屏不请求焦点；可选 announcement 以 polite liveRegion 播报标题与原因，EndedOverlay 播报播放结束与可重播/下一集；可选圆形图标容器位于标题上方，终态与错误态均取 surfaceHigh/textSecondary 中性图标容器，加载失败页使用 EmptyState 默认中性图标样式）；主按钮焦点经 FocusRequestTarget 的 onFocusChanged 实际 FocusState.hasFocus 判定成功，requestFocusWithRetry 等待一帧、失败按 InteractionTiming.FocusRetryDelayMs（80ms）重试一次、仍失败记录 AppLog 并经 FocusManager.moveFocus(Next) 兜底，兜底失败 clearFocus；标题带 heading；错误弹层经 PlaybackErrorPolicy.isRetryable 与 playerErrorPrimaryAction 调整主次操作：不可重试类别隐藏重试并优先提供「打开所在目录」、其次「播放下一个」、最后「返回媒体库」，内部不可重试媒体额外提供「从媒体库移除」并弹出确认（移除按钮可挂 returnFocusRequester 供弹窗关闭归还）；网络/外部直链提供「修改链接」入口回调复用重新输入链接对话框（按钮可挂 reenterUrlActionFocusRequester 供弹窗关闭归还触发焦点），并可折叠展示技术详情（开关带展开/收起 stateDescription，详情文本 polite liveRegion）与播报标题原因；RemoveCurrentMediaDialog 标题带 heading、支持 returnFocusRequester 与 removing 进行中状态；ErrorOverlay announcement 经 player_error_announcement_format 资源模板拼接；媒体加载失败页根容器带 paneTitle 与 safeDrawing/imePadding 避让，内容区经 BoxWithConstraints + verticalScroll 在高度不足或大字号横屏时可滚动且用 heightIn(min = maxHeight) 保持居中，标题与原因由 EmptyState 内置的单一 mergeDescendants polite liveRegion 播报（不叠加额外 liveRegion 节点），图标使用 ErrorOutline 且主次按钮统一满宽，主操作由路由经 playerLoadErrorPrimaryAction 决定：可重试时主按钮为「重新加载」、外部媒体缺失时主按钮为「重新输入链接」、MEDIA_NOT_FOUND 等无主操作回调时主按钮为「返回媒体库」且主按钮挂载焦点请求器，TV/键盘输入自动聚焦该有效主操作。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.InteractionTiming
import com.liyifan.oneframe.domain.PlaybackErrorCategory
import com.liyifan.oneframe.domain.PlaybackErrorPolicy
import com.liyifan.oneframe.ui.components.AlertDialogInitialFocus
import com.liyifan.oneframe.ui.components.AppAlertDialog
import com.liyifan.oneframe.ui.components.AppPrimaryButton
import com.liyifan.oneframe.ui.components.AppSecondaryButton
import com.liyifan.oneframe.ui.components.AppTextButton
import com.liyifan.oneframe.ui.components.EmptyState
import com.liyifan.oneframe.ui.components.rememberTelevisionOrKeyboardInput
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppLayout
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appColors
import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.delay

@Composable
private fun PlayerOverlayScaffold(
    title: String,
    focusTarget: FocusRequestTarget,
    focusKey: Any?,
    scrimColor: Color,
    horizontalPadding: Dp,
    verticalPadding: Dp,
    modifier: Modifier = Modifier,
    announcement: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = appColors.onAccentContainer,
    iconContainerColor: Color = appColors.accentContainer,
    content: @Composable ColumnScope.() -> Unit,
) {
    val keyboardOrTelevisionInput = rememberTelevisionOrKeyboardInput()
    val focusManager = LocalFocusManager.current
    LaunchedEffect(focusKey, keyboardOrTelevisionInput) {
        if (keyboardOrTelevisionInput) {
            requestFocusWithRetry(focusTarget, "PlayerStateViews", focusManager)
        }
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .semantics { paneTitle = title }
            .background(scrimColor)
            .pointerInput(Unit) { detectTapGestures(onTap = {}) }
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = horizontalPadding, vertical = verticalPadding),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = appColors.surfaceElevated,
            modifier = Modifier.widthIn(max = AppLayout.dialogMaxWidth),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(Spacing.s24),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (icon != null) {
                    Box(
                        modifier = Modifier
                            .size(AppComponentTokens.EmptyStateIconContainerSize)
                            .clip(CircleShape)
                            .background(iconContainerColor),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(AppIconSize.s28),
                        )
                    }
                    Spacer(Modifier.height(AppSpacing.blockGap))
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = appColors.textPrimary,
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(Modifier.height(AppSpacing.inlineGap))
                content()
            }
        }
        if (!announcement.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .size(AppComponentTokens.SemanticsAnchorSize)
                    .semantics {
                        contentDescription = announcement
                        liveRegion = LiveRegionMode.Polite
                    },
            )
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun EndedOverlay(
    item: MediaItemEntity,
    hasNext: Boolean,
    onReplay: () -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val primaryButtonFocus = remember { FocusRequestTarget() }
    val paneTitleText = stringResource(R.string.player_playback_ended)
    val announcement = stringResource(
        if (hasNext) {
            R.string.player_ended_announcement_with_next
        } else {
            R.string.player_ended_announcement
        },
    )
    PlayerOverlayScaffold(
        title = paneTitleText,
        focusTarget = primaryButtonFocus,
        focusKey = item.id to hasNext,
        scrimColor = MediaOverlayTokens.scrimStrong,
        horizontalPadding = Spacing.s32,
        verticalPadding = Spacing.none,
        modifier = modifier,
        announcement = announcement,
        icon = AppIcons.CheckCircle,
        iconTint = appColors.textSecondary,
        iconContainerColor = appColors.surfaceHigh,
    ) {
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodyMedium,
            color = appColors.textSecondary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(AppSpacing.sectionGap))
        if (hasNext) {
            AppPrimaryButton(
                text = stringResource(R.string.player_play_next),
                onClick = onNext,
                leadingIcon = AppIcons.SkipNext,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(primaryButtonFocus.modifier()),
            )
            Spacer(Modifier.height(AppSpacing.controlGap))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
            ) {
                AppSecondaryButton(
                    text = stringResource(R.string.player_replay),
                    onClick = onReplay,
                    leadingIcon = AppIcons.Replay,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = AppComponentTokens.TouchTarget),
                )
                AppSecondaryButton(
                    text = stringResource(R.string.player_back_to_library),
                    onClick = onBack,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = AppComponentTokens.TouchTarget),
                )
            }
        } else {
            AppPrimaryButton(
                text = stringResource(R.string.player_back_to_library),
                onClick = onBack,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(primaryButtonFocus.modifier()),
            )
            Spacer(Modifier.height(AppSpacing.controlGap))
            AppSecondaryButton(
                text = stringResource(R.string.player_replay),
                onClick = onReplay,
                leadingIcon = AppIcons.Replay,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun ErrorOverlay(
    message: String,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onNext: (() -> Unit)? = null,
    detail: String? = null,
    category: PlaybackErrorCategory? = null,
    modifier: Modifier = Modifier,
    onReenterExternalUrl: (() -> Unit)? = null,
    onOpenDirectory: (() -> Unit)? = null,
    onRemoveFromLibrary: (() -> Unit)? = null,
    removeActionFocusRequester: FocusRequester? = null,
    reenterUrlActionFocusRequester: FocusRequester? = null,
) {
    val primaryButtonFocus = remember { FocusRequestTarget() }
    val problemTitle = stringResource(R.string.player_playback_problem)
    val retryable = PlaybackErrorPolicy.isRetryable(category)
    val directoryAction = if (retryable) null else onOpenDirectory
    val removeAction = if (retryable) null else onRemoveFromLibrary
    var detailExpanded by remember(message) { mutableStateOf(false) }
    val primaryAction = playerErrorPrimaryAction(
        category = category,
        canOpenDirectory = directoryAction != null,
        hasNext = onNext != null,
    )
    val primaryText = when (primaryAction) {
        PlayerErrorPrimaryAction.RETRY -> stringResource(R.string.player_retry_playback)
        PlayerErrorPrimaryAction.OPEN_DIRECTORY ->
            stringResource(R.string.player_error_open_directory)
        PlayerErrorPrimaryAction.NEXT -> stringResource(R.string.player_play_next)
        PlayerErrorPrimaryAction.BACK -> stringResource(R.string.player_back_to_library)
    }
    val primaryIcon: ImageVector? = when (primaryAction) {
        PlayerErrorPrimaryAction.RETRY -> AppIcons.Replay
        PlayerErrorPrimaryAction.OPEN_DIRECTORY -> AppIcons.FolderOpen
        PlayerErrorPrimaryAction.NEXT -> AppIcons.SkipNext
        PlayerErrorPrimaryAction.BACK -> null
    }
    val onPrimary: () -> Unit = when (primaryAction) {
        PlayerErrorPrimaryAction.RETRY -> onRetry
        PlayerErrorPrimaryAction.OPEN_DIRECTORY -> directoryAction ?: onBack
        PlayerErrorPrimaryAction.NEXT -> onNext ?: onBack
        PlayerErrorPrimaryAction.BACK -> onBack
    }
    PlayerOverlayScaffold(
        title = problemTitle,
        focusTarget = primaryButtonFocus,
        focusKey = message to category,
        scrimColor = MediaOverlayTokens.scrimDense,
        horizontalPadding = Spacing.s32,
        verticalPadding = Spacing.s24,
        modifier = modifier,
        announcement = stringResource(
            R.string.player_error_announcement_format,
            problemTitle,
            message,
        ),
        icon = AppIcons.ErrorOutline,
        iconTint = appColors.textSecondary,
        iconContainerColor = appColors.surfaceHigh,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = appColors.textSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(AppSpacing.sectionGap))
        AppPrimaryButton(
            text = primaryText,
            onClick = onPrimary,
            leadingIcon = primaryIcon,
            modifier = Modifier
                .fillMaxWidth()
                .then(primaryButtonFocus.modifier()),
        )
        if (primaryAction != PlayerErrorPrimaryAction.OPEN_DIRECTORY && directoryAction != null) {
            Spacer(Modifier.height(AppSpacing.controlGap))
            AppSecondaryButton(
                text = stringResource(R.string.player_error_open_directory),
                onClick = directoryAction,
                leadingIcon = AppIcons.FolderOpen,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (primaryAction != PlayerErrorPrimaryAction.NEXT && onNext != null) {
            Spacer(Modifier.height(AppSpacing.controlGap))
            AppSecondaryButton(
                text = stringResource(R.string.player_play_next),
                onClick = onNext,
                leadingIcon = AppIcons.SkipNext,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (removeAction != null) {
            Spacer(Modifier.height(AppSpacing.controlGap))
            AppSecondaryButton(
                text = stringResource(R.string.player_error_remove_from_library),
                onClick = removeAction,
                leadingIcon = AppIcons.DeleteOutline,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (removeActionFocusRequester != null) {
                            Modifier.focusRequester(removeActionFocusRequester)
                        } else {
                            Modifier
                        },
                    ),
                destructive = true,
            )
        }
        if (onReenterExternalUrl != null) {
            Spacer(Modifier.height(AppSpacing.controlGap))
            AppSecondaryButton(
                text = stringResource(R.string.player_error_modify_url),
                onClick = onReenterExternalUrl,
                leadingIcon = AppIcons.Link,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (reenterUrlActionFocusRequester != null) {
                            Modifier.focusRequester(reenterUrlActionFocusRequester)
                        } else {
                            Modifier
                        },
                    ),
            )
        }
        if (primaryAction != PlayerErrorPrimaryAction.BACK) {
            Spacer(Modifier.height(AppSpacing.controlGap))
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                SheetTextAction(
                    text = stringResource(R.string.player_back_to_library),
                    enabled = true,
                    onClick = onBack,
                )
            }
        }
        if (!detail.isNullOrBlank()) {
            Spacer(Modifier.height(AppSpacing.tightGap))
            val detailStateDescription = stringResource(
                if (detailExpanded) {
                    R.string.player_error_detail_expanded
                } else {
                    R.string.player_error_detail_collapsed
                },
            )
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                SheetTextAction(
                    text = stringResource(
                        if (detailExpanded) {
                            R.string.player_error_hide_detail
                        } else {
                            R.string.player_error_show_detail
                        },
                    ),
                    enabled = true,
                    onClick = { detailExpanded = !detailExpanded },
                    modifier = Modifier.semantics { stateDescription = detailStateDescription },
                )
            }
            if (detailExpanded) {
                Spacer(Modifier.height(AppSpacing.tightGap))
                Text(
                    text = stringResource(R.string.player_error_detail_format, detail),
                    style = MaterialTheme.typography.labelSmall,
                    color = appColors.textTertiary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
    }
}

/**
 * 从媒体库移除当前媒体的确认弹窗：默认聚焦取消，正文 polite 播报，失败信息内联显示，确认按钮错误色；
 * 移除进行中禁用确认与取消并显示「正在移除…」，防止重复提交。
 */
@Composable
internal fun RemoveCurrentMediaDialog(
    errorMessage: String?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    returnFocusRequester: FocusRequester? = null,
    removing: Boolean = false,
) {
    val dialogTitle = stringResource(R.string.player_error_remove_dialog_title)
    val dialogMessage = stringResource(R.string.player_error_remove_dialog_message)
    val confirmStateDescription = stringResource(R.string.player_error_remove_confirm_state)
    val removingStateDescription = stringResource(R.string.player_error_remove_in_progress_state)
    val dismissLabel = stringResource(R.string.player_error_remove_cancel)
    AppAlertDialog(
        onDismissRequest = { if (!removing) onDismiss() },
        initialFocus = AlertDialogInitialFocus.DISMISS,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = appColors.surfaceElevated,
        titleContentColor = appColors.textPrimary,
        textContentColor = appColors.textSecondary,
        returnFocusRequester = returnFocusRequester,
        title = {
            Text(
                text = dialogTitle,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
        },
        text = {
            Column {
                Text(
                    text = dialogMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                if (!errorMessage.isNullOrBlank()) {
                    Spacer(Modifier.height(Spacing.s8))
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = appColors.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        },
        confirmButton = {
            AppTextButton(
                onClick = { if (!removing) onConfirm() },
                enabled = !removing,
                modifier = Modifier.semantics {
                    stateDescription = if (removing) {
                        removingStateDescription
                    } else {
                        confirmStateDescription
                    }
                },
            ) {
                Text(
                    text = stringResource(
                        if (removing) {
                            R.string.player_error_remove_in_progress
                        } else {
                            R.string.player_error_remove_confirm
                        },
                    ),
                    color = if (removing) appColors.textTertiary else appColors.error,
                )
            }
        },
        dismissButton = {
            AppTextButton(
                onClick = { if (!removing) onDismiss() },
                enabled = !removing,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = appColors.textSecondary,
                    disabledContentColor = appColors.textTertiary,
                ),
            ) {
                Text(
                    text = dismissLabel,
                    color = if (removing) appColors.textTertiary else appColors.textSecondary,
                )
            }
        },
    )
}

@Composable
fun PlayerErrorContent(
    message: String,
    onBack: () -> Unit,
    onRetry: (() -> Unit)? = null,
    onReenterExternalUrl: (() -> Unit)? = null,
    reenterUrlFocusRequester: FocusRequester? = null,
) {
    val primaryButtonFocus = remember(reenterUrlFocusRequester) {
        FocusRequestTarget(reenterUrlFocusRequester ?: FocusRequester())
    }
    val keyboardOrTelevisionInput = rememberTelevisionOrKeyboardInput()
    val focusManager = LocalFocusManager.current
    val title = stringResource(R.string.player_media_load_failed)
    LaunchedEffect(
        keyboardOrTelevisionInput,
        message,
        onRetry != null,
        onReenterExternalUrl != null,
    ) {
        if (keyboardOrTelevisionInput) {
            requestFocusWithRetry(primaryButtonFocus, "PlayerErrorContent", focusManager)
        }
    }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(appColors.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
            .semantics { paneTitle = title },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(vertical = AppSpacing.sectionGap),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            EmptyState(
                icon = AppIcons.ErrorOutline,
                title = title,
                description = message,
                modifier = Modifier.widthIn(max = AppLayout.singleColumnMaxWidth),
                action = {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (onRetry != null) {
                            AppPrimaryButton(
                                text = stringResource(R.string.player_error_retry_load),
                                onClick = onRetry,
                                leadingIcon = AppIcons.Replay,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(primaryButtonFocus.modifier()),
                            )
                            Spacer(Modifier.height(AppSpacing.controlGap))
                            AppSecondaryButton(
                                text = stringResource(R.string.player_back_to_library),
                                onClick = onBack,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else if (onReenterExternalUrl != null) {
                            AppPrimaryButton(
                                text = stringResource(R.string.player_error_reenter_url),
                                onClick = onReenterExternalUrl,
                                leadingIcon = AppIcons.Link,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(primaryButtonFocus.modifier()),
                            )
                            Spacer(Modifier.height(AppSpacing.controlGap))
                            AppSecondaryButton(
                                text = stringResource(R.string.player_back_to_library),
                                onClick = onBack,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            AppPrimaryButton(
                                text = stringResource(R.string.player_back_to_library),
                                onClick = onBack,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(primaryButtonFocus.modifier()),
                            )
                        }
                    }
                },
            )
        }
    }
}

/** 与目标节点 onFocusChanged 绑定的焦点请求目标；聚焦成功以实际 FocusState.hasFocus 判定。 */
internal class FocusRequestTarget(
    val requester: FocusRequester = FocusRequester(),
) {
    var hasFocus by mutableStateOf(false)
        private set

    fun modifier(): Modifier = Modifier
        .focusRequester(requester)
        .onFocusChanged { state -> hasFocus = state.hasFocus }
}

/**
 * 请求焦点并以 onFocusChanged 写入的实际 FocusState.hasFocus 判定成功；
 * 失败等 80ms 重试一次，仍失败时记录 AppLog，并尝试 moveFocus(Next) 兜底，兜底也失败则 clearFocus。
 */
internal suspend fun requestFocusWithRetry(
    target: FocusRequestTarget,
    tag: String,
    focusManager: FocusManager? = null,
): Boolean = requestFocusWithRetry(
    focusRequester = target.requester,
    isFocused = { target.hasFocus },
    tag = tag,
    focusManager = focusManager,
)

internal suspend fun requestFocusWithRetry(
    focusRequester: FocusRequester,
    isFocused: () -> Boolean,
    tag: String,
    focusManager: FocusManager? = null,
): Boolean {
    withFrameNanos { }
    runCatching { focusRequester.requestFocus() }
    withFrameNanos { }
    var focused = isFocused()
    if (!focused) {
        delay(InteractionTiming.FocusRetryDelayMs)
        runCatching { focusRequester.requestFocus() }
        withFrameNanos { }
        focused = isFocused()
    }
    if (!focused) {
        AppLog.w(tag, "焦点请求失败，目标节点未获得焦点")
        val moved = focusManager?.let { manager ->
            runCatching { manager.moveFocus(FocusDirection.Next) }.getOrDefault(false)
        } ?: false
        if (moved) {
            AppLog.w(tag, "焦点请求失败后已 moveFocus(Next) 兜底")
        } else {
            if (focusManager != null) {
                runCatching { focusManager.clearFocus() }
            }
            AppLog.w(tag, "焦点请求与兜底均失败，已清除焦点")
        }
    }
    return focused
}
