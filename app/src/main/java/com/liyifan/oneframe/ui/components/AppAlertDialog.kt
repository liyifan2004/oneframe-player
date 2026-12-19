/*
[INPUT]: 依赖 Android View.requestFocusFromTouch、Compose ui.window.Dialog/DialogProperties、foundation（background、gestures.detectTapGestures、input.pointer.pointerInput）、Material3（LocalContentColor、ProvideTextStyle、Surface）、foundation（layout.Box/Column/Row/Spacer/Arrangement/fillMaxWidth/height/width/widthIn/padding）、runtime（Composable、DisposableEffect、LaunchedEffect、getValue、mutableStateOf、remember、rememberUpdatedState、setValue、withFrameNanos）、ui（Modifier、focus.FocusRequester、focus.focusProperties、focus.focusTarget、focus.onFocusChanged、graphics.Color、graphics.Shape、platform.LocalFocusManager、platform.LocalView、platform.LocalWindowInfo、semantics.heading、semantics.semantics、unit.Dp、window.DialogProperties）；依赖 ui.theme（AppComponentTokens、AppLayout、AppSpacing、AppTextStyles、appDesignPalette）；依赖同包 rememberTelevisionOrKeyboardInput、initialFocusGroup、FocusObservationRegistry、requestFocusBestEffort、moveFocusOrClear、restoreFocusOrFallback
[OUTPUT]: 导出 AppAlertDialog（标准对话框包装与自定义 content 重载，默认 shapes.medium 18dp radiusCard 圆角、surface 底、scrim 遮罩、无投影无色调抬升、内边距 24dp、标题 heading、按钮右对齐间距 8dp）、AlertDialogInitialFocus（CONFIRM/DISMISS/NONE）与 rememberFocusReturnOnDismiss(visible, restoreRequester, enabled)
[POS]: ui/components 的统一对话框包装。重载经自建全屏 scrim 遮罩 + 非点击 Surface 自绘内容，不再使用 Material3 AlertDialog 外观：palette.scrim 遮罩、surface 底、radiusCard 18dp、内边距 24dp、标题 AppTextStyles.heading、正文 AppTextStyles.body、按钮右对齐间距 8dp；TV/键盘输入下在弹窗内容自身的 FocusManager 内于弹窗窗口获得焦点后确定性聚焦确认或取消按钮（危险操作默认取消、输入弹窗设为 NONE 保留输入框焦点），以按钮容器 onFocusChanged 的真实 FocusState.hasFocus 判定成败，失败时先对弹窗视图调用 requestFocusFromTouch 退出触摸模式再重试一次并回退到另一个按钮，仍失败经弹窗内 moveFocusOrClear 兜底；关闭时仅在显式提供 returnFocusRequester 时经它归还打开前节点，未提供时不调用父窗 moveFocus；标准 title 槽统一经 mergeDescendants + heading 语义包裹；rememberFocusReturnOnDismiss 仅在显式请求失败时兜底。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppLayout
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

/** 对话框打开后的初始焦点目标；[NONE] 保留自定义内容（如输入框）自己的焦点处理。 */
enum class AlertDialogInitialFocus {
    CONFIRM,
    DISMISS,
    NONE,
}

/**
 * 统一确认对话框包装：自绘 surface 卡片、radiusCard 圆角与 24dp 内边距，无投影无色调抬升；
 * 在 TV/键盘输入下把焦点确定性落到 [initialFocus] 指定按钮的焦点组，
 * 关闭时仅在提供 [returnFocusRequester] 时归还焦点，未提供时保留父窗口原有焦点。
 */
@Composable
fun AppAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    shape: Shape = AppShapeCard,
    containerColor: Color = appDesignPalette.surface,
    iconContentColor: Color = appDesignPalette.textSecondary,
    titleContentColor: Color = appDesignPalette.textPrimary,
    textContentColor: Color = appDesignPalette.textSecondary,
    tonalElevation: Dp = AppComponentTokens.NoElevation,
    properties: DialogProperties = DialogProperties(),
    initialFocus: AlertDialogInitialFocus = AlertDialogInitialFocus.CONFIRM,
    returnFocusRequester: FocusRequester? = null,
) {
    val confirmFocusRequester = remember { FocusRequester() }
    val dismissFocusRequester = remember { FocusRequester() }
    val focusRequestEnabled = rememberTelevisionOrKeyboardInput()
    val parentFocusManager = LocalFocusManager.current
    val currentReturnFocusRequester by rememberUpdatedState(returnFocusRequester)
    val currentFocusRequestEnabled by rememberUpdatedState(focusRequestEnabled)
    var confirmButtonHasFocus by remember { mutableStateOf(false) }
    var dismissButtonHasFocus by remember { mutableStateOf(false) }
    val titleContent = title
    val iconContent = icon
    val textContent = text
    val renderedTitle: (@Composable () -> Unit)? = if (titleContent != null) {
        {
            Box(
                modifier = Modifier.semantics(mergeDescendants = true) { heading() },
            ) {
                CompositionLocalProvider(LocalContentColor provides titleContentColor) {
                    ProvideTextStyle(AppTextStyles.heading) {
                        titleContent()
                    }
                }
            }
        }
    } else {
        null
    }

    DisposableEffect(Unit) {
        onDispose {
            if (!currentFocusRequestEnabled) return@onDispose
            val focusManager = parentFocusManager
            if (currentReturnFocusRequester != null) {
                focusManager.restoreFocusOrFallback(currentReturnFocusRequester)
            }
        }
    }

    AppDialogContainer(
        onDismissRequest = onDismissRequest,
        properties = properties,
    ) {
        Surface(
            modifier = modifier,
            shape = shape,
            color = containerColor,
            contentColor = textContentColor,
            tonalElevation = tonalElevation.coerceAtMost(AppComponentTokens.NoElevation),
            shadowElevation = AppComponentTokens.NoElevation,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = AppLayout.dialogMaxWidth)
                    .padding(Spacing.s24),
            ) {
                if (iconContent != null) {
                    CompositionLocalProvider(LocalContentColor provides iconContentColor) {
                        iconContent()
                    }
                    Spacer(Modifier.height(AppSpacing.blockGap))
                }
                if (renderedTitle != null) {
                    renderedTitle()
                    Spacer(Modifier.height(AppSpacing.inlineGap))
                }
                if (textContent != null) {
                    CompositionLocalProvider(LocalContentColor provides textContentColor) {
                        ProvideTextStyle(AppTextStyles.body) {
                            textContent()
                        }
                    }
                    Spacer(Modifier.height(AppSpacing.sectionGap))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val dismissContent = dismissButton
                    if (dismissContent != null) {
                        Box(
                            modifier = Modifier
                                .onFocusChanged { dismissButtonHasFocus = it.hasFocus }
                                .initialFocusGroup(dismissFocusRequester),
                        ) {
                            dismissContent()
                        }
                        Spacer(Modifier.width(AppSpacing.controlGap))
                    }
                    Box(
                        modifier = Modifier
                            .onFocusChanged { confirmButtonHasFocus = it.hasFocus }
                            .initialFocusGroup(confirmFocusRequester),
                    ) {
                        val focusManager = LocalFocusManager.current
                        val dialogView = LocalView.current
                        val dialogWindowFocused = LocalWindowInfo.current.isWindowFocused
                        var initialFocusApplied by remember(initialFocus) { mutableStateOf(false) }
                        LaunchedEffect(
                            initialFocus,
                            focusRequestEnabled,
                            dismissContent != null,
                            dialogWindowFocused,
                        ) {
                            if (!focusRequestEnabled ||
                                initialFocus == AlertDialogInitialFocus.NONE ||
                                !dialogWindowFocused ||
                                initialFocusApplied
                            ) {
                                return@LaunchedEffect
                            }
                            initialFocusApplied = true
                            val preferred = if (
                                initialFocus == AlertDialogInitialFocus.DISMISS && dismissContent != null
                            ) {
                                dismissFocusRequester
                            } else {
                                confirmFocusRequester
                            }
                            val fallback = if (preferred === confirmFocusRequester && dismissContent != null) {
                                dismissFocusRequester
                            } else {
                                confirmFocusRequester
                            }
                            val preferredHasFocus: () -> Boolean = if (preferred === confirmFocusRequester) {
                                { confirmButtonHasFocus }
                            } else {
                                { dismissButtonHasFocus }
                            }
                            val fallbackHasFocus: () -> Boolean = if (fallback === confirmFocusRequester) {
                                { confirmButtonHasFocus }
                            } else {
                                { dismissButtonHasFocus }
                            }
                            confirmButtonHasFocus = false
                            dismissButtonHasFocus = false
                            withFrameNanos { }
                            runCatching { preferred.requestFocus() }
                            withFrameNanos { }
                            var focused = preferredHasFocus()
                            if (!focused) {
                                runCatching { dialogView.requestFocusFromTouch() }
                                withFrameNanos { }
                                runCatching { preferred.requestFocus() }
                                withFrameNanos { }
                                focused = preferredHasFocus()
                            }
                            if (!focused) {
                                runCatching { fallback.requestFocus() }
                                withFrameNanos { }
                                if (!fallbackHasFocus()) {
                                    focusManager.moveFocusOrClear()
                                }
                            }
                        }
                        confirmButton()
                    }
                }
            }
        }
    }
}

/**
 * 自定义内容对话框重载：使用同一套表面样式与 [AppAlertDialog] 焦点策略，
 * 内容由调用方完全掌控，可经 [initialFocusRequester] 指定首个聚焦控件。
 */
@Composable
fun AppAlertDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    properties: DialogProperties = DialogProperties(),
    shape: Shape = AppShapeCard,
    containerColor: Color = appDesignPalette.surface,
    contentColor: Color = appDesignPalette.textSecondary,
    tonalElevation: Dp = AppComponentTokens.NoElevation,
    initialFocusRequester: FocusRequester? = null,
    returnFocusRequester: FocusRequester? = null,
    content: @Composable () -> Unit,
) {
    val focusRequestEnabled = rememberTelevisionOrKeyboardInput()
    val parentFocusManager = LocalFocusManager.current
    val currentReturnFocusRequester by rememberUpdatedState(returnFocusRequester)
    val currentFocusRequestEnabled by rememberUpdatedState(focusRequestEnabled)
    var contentHasFocus by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            if (!currentFocusRequestEnabled) return@onDispose
            val focusManager = parentFocusManager
            if (currentReturnFocusRequester != null) {
                focusManager.restoreFocusOrFallback(currentReturnFocusRequester)
            }
        }
    }

    AppDialogContainer(
        onDismissRequest = onDismissRequest,
        properties = properties,
    ) {
        val dialogFocusManager = LocalFocusManager.current
        Surface(
            modifier = modifier,
            shape = shape,
            color = containerColor,
            contentColor = contentColor,
            tonalElevation = tonalElevation.coerceAtMost(AppComponentTokens.NoElevation),
            shadowElevation = AppComponentTokens.NoElevation,
        ) {
            Box(
                modifier = Modifier
                    .onFocusChanged { contentHasFocus = it.hasFocus }
                    .focusProperties { canFocus = false }
                    .focusTarget(),
                propagateMinConstraints = true,
            ) {
                val dialogView = LocalView.current
                val dialogWindowFocused = LocalWindowInfo.current.isWindowFocused
                var initialFocusApplied by remember(initialFocusRequester) { mutableStateOf(false) }
                LaunchedEffect(initialFocusRequester, focusRequestEnabled, dialogWindowFocused) {
                    if (!focusRequestEnabled || !dialogWindowFocused || initialFocusApplied) {
                        return@LaunchedEffect
                    }
                    val requester = initialFocusRequester ?: return@LaunchedEffect
                    initialFocusApplied = true
                    contentHasFocus = false
                    val focused = requester.requestDialogInitialFocus(
                        dialogView = dialogView,
                        hasFocus = { contentHasFocus },
                    )
                    if (!focused) {
                        dialogFocusManager.moveFocusOrClear()
                    }
                }
                content()
            }
        }
    }
}

@Composable
private fun AppDialogContainer(
    onDismissRequest: () -> Unit,
    properties: DialogProperties,
    content: @Composable () -> Unit,
) {
    val palette = appDesignPalette
    val dialogProperties = DialogProperties(
        dismissOnBackPress = properties.dismissOnBackPress,
        dismissOnClickOutside = properties.dismissOnClickOutside,
        securePolicy = properties.securePolicy,
        usePlatformDefaultWidth = false,
        decorFitsSystemWindows = false,
    )
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = dialogProperties,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.scrim)
                .then(
                    if (properties.dismissOnClickOutside) {
                        Modifier.pointerInput(onDismissRequest) {
                            detectTapGestures(onTap = { onDismissRequest() })
                        }
                    } else {
                        Modifier
                    },
                )
                .padding(horizontal = Spacing.s20),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier.pointerInput(Unit) { detectTapGestures { } },
            ) {
                content()
            }
        }
    }
}

/**
 * 对话框初始焦点请求：等待一帧后请求目标焦点，失败时先对弹窗视图调用
 * requestFocusFromTouch 退出触摸模式（键盘/TV 输入下窗口仍可能处于触摸模式）再重试一次。
 */
private suspend fun FocusRequester.requestDialogInitialFocus(
    dialogView: View,
    hasFocus: () -> Boolean,
): Boolean {
    withFrameNanos { }
    runCatching { requestFocus() }
    withFrameNanos { }
    if (hasFocus()) return true
    runCatching { dialogView.requestFocusFromTouch() }
    withFrameNanos { }
    runCatching { requestFocus() }
    withFrameNanos { }
    return hasFocus()
}

/**
 * 弹层/对话框可见性关闭后的焦点归还：在 TV/键盘输入下等待下一帧，
 * 仅在显式提供 [restoreRequester] 且请求失败时才移到父窗口下一个可聚焦控件，
 * 仍失败则清焦点；未提供 [restoreRequester] 时不干预，保留调用方自身的聚焦逻辑。
 * 经 initialFocusGroup 观测的目标以 FocusObservationRegistry 的真实 hasFocus 判定并重试一次；
 * 未观测的外部触发节点以请求是否抛出判定并重试一次。触屏手机不干预。
 */
@Composable
fun rememberFocusReturnOnDismiss(
    visible: Boolean,
    restoreRequester: FocusRequester? = null,
    enabled: Boolean = rememberTelevisionOrKeyboardInput(),
) {
    val focusManager = LocalFocusManager.current
    val currentRestoreRequester by rememberUpdatedState(restoreRequester)
    var wasVisible by remember { mutableStateOf(visible) }
    LaunchedEffect(visible, enabled) {
        val shouldRestore = wasVisible && !visible && enabled
        wasVisible = visible
        if (!shouldRestore) return@LaunchedEffect
        withFrameNanos { }
        val requester = currentRestoreRequester ?: return@LaunchedEffect
        var restored: Boolean
        if (FocusObservationRegistry.isObserved(requester)) {
            FocusObservationRegistry.reset(requester)
            runCatching { requester.requestFocus() }
            withFrameNanos { }
            restored = FocusObservationRegistry.hasFocus(requester)
            if (!restored) {
                withFrameNanos { }
                runCatching { requester.requestFocus() }
                withFrameNanos { }
                restored = FocusObservationRegistry.hasFocus(requester)
            }
        } else {
            restored = requester.requestFocusBestEffort()
        }
        if (!restored) {
            focusManager.moveFocusOrClear()
        }
    }
}
