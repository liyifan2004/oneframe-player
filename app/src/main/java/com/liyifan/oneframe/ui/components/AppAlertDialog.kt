/*
[INPUT]: 依赖 Android View.requestFocusFromTouch、Compose ui.window.Dialog/DialogProperties、foundation（background、gestures.detectTapGestures、gestures.detectDragGestures、input.pointer.pointerInput）、Material3（LocalContentColor、ProvideTextStyle、Surface）、foundation（layout.Box/Column/Row/Spacer/Arrangement/fillMaxSize/fillMaxWidth/height/width/widthIn/padding）、runtime（Composable、DisposableEffect、LaunchedEffect、getValue、mutableFloatStateOf、mutableStateOf、remember、rememberCoroutineScope、rememberUpdatedState、setValue、withFrameNanos）、animation.core（SpringSpec、VectorConverter、animate）、ui（Alignment、Modifier、MotionDurationScale、focus.FocusRequester、focus.focusProperties、focus.focusTarget、focus.onFocusChanged、geometry.Offset、graphics.Color、graphics.Shape、graphics.graphicsLayer、platform.LocalDensity、platform.LocalFocusManager、platform.LocalView、platform.LocalWindowInfo、platform.testTag、semantics.heading、semantics.semantics、unit.Dp、window.DialogProperties）、ui.notice.AppNoticeHost、ui.theme（AppComponentTokens、AppLayout、AppSpacing、AppTextStyles、Motion、Spacing、appDesignPalette）与同包 rememberTelevisionOrKeyboardInput、initialFocusGroup、FocusObservationRegistry、requestFocusBestEffort、moveFocusOrClear、restoreFocusOrFallback；kotlinx.coroutines（CoroutineScope、Job、launch）与 kotlin.math.hypot
[OUTPUT]: 导出 AppAlertDialog（标准对话框包装与自定义 content 重载，默认 shapes.medium 18dp radiusCard 圆角、surface 底、scrim 遮罩、无投影无色调抬升、内边距 24dp、标题 heading、按钮右对齐间距 8dp；卡片支持上滑/左滑/右滑滑动关闭：松手累计位移 ≥ TouchTarget 48dp 且允许关闭时沿滑动方向淡出并追加 Motion.Exit.offsetY 位移，Motion.Exit.spec/microSpring 动画结束才回调 onDismissRequest，未过阈值或取消经 microSpring 归位，MotionDurationScale 为 0 时直接到位并回调，下滑不累计，退出中忽略新手势，回调后仍未移除时归位恢复）、AlertDialogInitialFocus（CONFIRM/DISMISS/NONE）、rememberFocusReturnOnDismiss(visible, restoreRequester, enabled, fallbackRequester, allowMoveFocusFallback)（关闭后优先归还 restoreRequester 失败再试 fallbackRequester，allowMoveFocusFallback=false 时失败转入 AppFocusReturnSink 回收锚点而不跳到页面首个按钮）、internal AppAlertDialogSwipeState 与测试标签常量
[POS]: ui/components 的统一对话框包装。重载经自建全屏 scrim 遮罩 + 非点击 Surface 自绘内容，不再使用 Material3 AlertDialog 外观：palette.scrim 遮罩、surface 底、radiusCard 18dp、内边距 24dp、标题 AppTextStyles.heading、正文 AppTextStyles.body、按钮右对齐间距 8dp；同一 Dialog 窗口内挂载 AppNoticeHost 使全局提示显示在对话框之上且不阻塞与可滑动关闭；卡片外层挂 detectDragGestures 滑动关闭，子组件消费的拖拽（可滚动正文、文本选择、按钮点击）不触发关闭，遮罩点击与返回键仍走原有 onDismissRequest，properties 两个关闭开关都为 false 时滑动也不关闭；TV/键盘输入下在弹窗内容自身的 FocusManager 内于弹窗窗口获得焦点后确定性聚焦确认或取消按钮（危险操作默认取消、输入弹窗设为 NONE 保留输入框焦点），以按钮容器 onFocusChanged 的真实 FocusState.hasFocus 判定成败，失败时先对弹窗视图调用 requestFocusFromTouch 退出触摸模式再重试一次并回退到另一个按钮，仍失败经弹窗内 moveFocusOrClear 兜底；关闭时仅在显式提供 returnFocusRequester 时经它归还打开前节点，未提供时不调用父窗 moveFocus；标准 title 槽统一经 mergeDescendants + heading 语义包裹；rememberFocusReturnOnDismiss 仅在显式请求失败时兜底。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import android.view.View
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.liyifan.oneframe.ui.notice.AppNoticeHost
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppLayout
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.hypot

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

internal const val APP_ALERT_DIALOG_SURFACE_TEST_TAG: String = "appAlertDialogSurface"
internal const val APP_ALERT_DIALOG_SCRIM_TEST_TAG: String = "appAlertDialogScrim"

/**
 * 对话框滑动关闭状态：卡片可上滑、左滑、右滑跟手拖动（下滑位移钳制为 0，不关闭），
 * 松手累计位移达到阈值且允许关闭时沿滑动方向淡出并追加退出位移（Motion.Exit / microSpring），
 * 动画结束后才回调 onDismissRequest；未过阈值或手势取消时经 microSpring 归位；
 * MotionDurationScale 为 0 时直接到位并回调；退出动画进行中忽略新手势。
 * 回调后若调用方未移除对话框（忙碌守卫拒绝），经 restoreAfterIgnoredDismiss 归位恢复。
 */
@Stable
internal class AppAlertDialogSwipeState(
    private val scope: CoroutineScope,
    private val canDismiss: () -> Boolean,
    private val onDismissRequest: () -> Unit,
) {
    var dragOffset by mutableStateOf(Offset.Zero)
        private set
    var exitProgress by mutableFloatStateOf(0f)
        private set
    var exitDirection by mutableStateOf(Offset(0f, -1f))
        private set
    var dismissing by mutableStateOf(false)
        private set
    var awaitingRemoval by mutableStateOf(false)
        private set

    private var animationJob: Job? = null

    fun onDragStart() {
        if (dismissing) return
        cancelAnimation()
    }

    fun onDrag(delta: Offset) {
        if (dismissing) return
        dragOffset = Offset(
            x = dragOffset.x + delta.x,
            y = (dragOffset.y + delta.y).coerceAtMost(0f),
        )
    }

    fun settleAfterDrag(thresholdPx: Float) {
        if (dismissing) return
        val released = dragOffset
        if (released == Offset.Zero) return
        val distance = hypot(released.x.toDouble(), released.y.toDouble())
        if (distance >= thresholdPx && canDismiss()) {
            requestDismiss(released)
        } else {
            animateBackToRest(released)
        }
    }

    fun cancelDrag() {
        if (dismissing) return
        val released = dragOffset
        if (released == Offset.Zero) return
        animateBackToRest(released)
    }

    private fun requestDismiss(released: Offset) {
        dismissing = true
        cancelAnimation()
        val distance = hypot(released.x.toDouble(), released.y.toDouble())
        exitDirection = if (distance > 0.0) {
            Offset(released.x / distance.toFloat(), released.y / distance.toFloat())
        } else {
            Offset(0f, -1f)
        }
        if (animationsDisabled()) {
            dragOffset = Offset.Zero
            exitProgress = 1f
            onDismissRequest()
            awaitingRemoval = true
            return
        }
        animationJob = scope.launch {
            animate(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = Motion.Exit.spec,
            ) { value, _ ->
                exitProgress = value
            }
            exitProgress = 1f
            dragOffset = Offset.Zero
            onDismissRequest()
            awaitingRemoval = true
        }
    }

    /** 回调后调用方未移除对话框时归位恢复，避免被忙碌守卫拒绝后停留在不可见状态。 */
    fun restoreAfterIgnoredDismiss() {
        if (!dismissing) return
        awaitingRemoval = false
        cancelAnimation()
        if (animationsDisabled()) {
            exitProgress = 0f
            dismissing = false
            return
        }
        val from = exitProgress
        animationJob = scope.launch {
            animate(
                initialValue = from,
                targetValue = 0f,
                animationSpec = Motion.microSpring<Float>(),
            ) { value, _ ->
                exitProgress = value
            }
            exitProgress = 0f
            dismissing = false
        }
    }

    private fun animateBackToRest(initial: Offset) {
        if (animationsDisabled()) {
            dragOffset = Offset.Zero
            return
        }
        cancelAnimation()
        animationJob = scope.launch {
            animateSwipeOffset(
                initial = initial,
                target = Offset.Zero,
                spec = Motion.microSpring<Offset>(),
            ) { value ->
                dragOffset = value
            }
            dragOffset = Offset.Zero
        }
    }

    private fun animationsDisabled(): Boolean = (scope.coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f) <= 0f

    private fun cancelAnimation() {
        animationJob?.cancel()
        animationJob = null
    }
}

private suspend fun animateSwipeOffset(
    initial: Offset,
    target: Offset,
    spec: SpringSpec<Offset>,
    onValue: (Offset) -> Unit,
) {
    animate(
        typeConverter = Offset.VectorConverter,
        initialValue = initial,
        targetValue = target,
        animationSpec = spec,
        block = { value, _ -> onValue(value) },
    )
}

@Composable
private fun rememberAppAlertDialogSwipeState(
    onDismissRequest: () -> Unit,
    canDismiss: Boolean,
): AppAlertDialogSwipeState {
    val scope = rememberCoroutineScope()
    val latestOnDismissRequest = rememberUpdatedState(onDismissRequest)
    val latestCanDismiss = rememberUpdatedState(canDismiss)
    return remember(scope) {
        AppAlertDialogSwipeState(
            scope = scope,
            canDismiss = { latestCanDismiss.value },
            onDismissRequest = { latestOnDismissRequest.value() },
        )
    }
}

@Composable
private fun AppDialogCard(
    swipeState: AppAlertDialogSwipeState,
    swipeDismissEnabled: Boolean,
    dismissThresholdPx: Float,
    exitOffsetPx: Float,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .testTag(APP_ALERT_DIALOG_SURFACE_TEST_TAG)
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        Box(
            modifier = Modifier
                .graphicsLayer {
                    translationX = swipeState.dragOffset.x +
                        swipeState.exitDirection.x * exitOffsetPx * swipeState.exitProgress
                    translationY = swipeState.dragOffset.y +
                        swipeState.exitDirection.y * exitOffsetPx * swipeState.exitProgress
                    alpha = 1f - swipeState.exitProgress
                }
                .then(
                    if (swipeDismissEnabled) {
                        Modifier.pointerInput(swipeState, dismissThresholdPx) {
                            detectDragGestures(
                                onDragStart = { swipeState.onDragStart() },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    swipeState.onDrag(dragAmount)
                                },
                                onDragEnd = {
                                    swipeState.settleAfterDrag(dismissThresholdPx)
                                },
                                onDragCancel = { swipeState.cancelDrag() },
                            )
                        }
                    } else {
                        Modifier
                    },
                ),
        ) {
            content()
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
    val swipeDismissEnabled = properties.dismissOnBackPress || properties.dismissOnClickOutside
    val swipeState = rememberAppAlertDialogSwipeState(
        onDismissRequest = onDismissRequest,
        canDismiss = swipeDismissEnabled,
    )
    val density = LocalDensity.current
    val dismissThresholdPx = remember(density) { with(density) { AppComponentTokens.TouchTarget.toPx() } }
    val exitOffsetPx = remember(density) { with(density) { Motion.Exit.offsetY.toPx() } }
    LaunchedEffect(swipeState.awaitingRemoval) {
        if (!swipeState.awaitingRemoval) return@LaunchedEffect
        withFrameNanos { }
        swipeState.restoreAfterIgnoredDismiss()
    }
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
                .testTag(APP_ALERT_DIALOG_SCRIM_TEST_TAG)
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
            AppDialogCard(
                swipeState = swipeState,
                swipeDismissEnabled = swipeDismissEnabled,
                dismissThresholdPx = dismissThresholdPx,
                exitOffsetPx = exitOffsetPx,
                content = content,
            )
            // 对话框为独立窗口，需在窗口内同样挂载全局提示宿主，避免根部提示被对话框遮挡。
            AppNoticeHost()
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
 * 优先归还 [restoreRequester]；请求失败而提供 [fallbackRequester] 时再尝试后备目标，
 * 仍未成功且 [allowMoveFocusFallback] 为真时移到父窗口下一个可聚焦控件，否则清焦点，避免跳到页面首个按钮。
 * 两者均未提供且允许兜底时不干预；触屏手机不干预。
 * 经 initialFocusGroup 观测的目标以 FocusObservationRegistry 的真实 hasFocus 判定并重试一次；
 * 未观测的外部触发节点以请求是否抛出判定并重试一次。
 */
@Composable
fun rememberFocusReturnOnDismiss(
    visible: Boolean,
    restoreRequester: FocusRequester? = null,
    enabled: Boolean = rememberTelevisionOrKeyboardInput(),
    fallbackRequester: FocusRequester? = null,
    allowMoveFocusFallback: Boolean = true,
) {
    val focusManager = LocalFocusManager.current
    val currentRestoreRequester by rememberUpdatedState(restoreRequester)
    val currentFallbackRequester by rememberUpdatedState(fallbackRequester)
    val currentAllowMoveFocusFallback by rememberUpdatedState(allowMoveFocusFallback)
    var wasVisible by remember { mutableStateOf(visible) }
    LaunchedEffect(visible, enabled) {
        val shouldRestore = wasVisible && !visible && enabled
        wasVisible = visible
        if (!shouldRestore) return@LaunchedEffect
        // 等待新树完成布局，再在后备目标与焦点回收锚点策略下覆盖焦点目标移除触发的自动焦点迁移。
        repeat(2) { withFrameNanos { } }
        val requester = currentRestoreRequester
        val fallback = currentFallbackRequester
        if (requester == null && fallback == null && currentAllowMoveFocusFallback) {
            return@LaunchedEffect
        }
        var restored = requester?.let { restoreFocusToRequester(it) } ?: false
        if (!restored) {
            restored = fallback?.let { restoreFocusToRequester(it) } ?: false
        }
        if (!restored) {
            if (currentAllowMoveFocusFallback) {
                focusManager.moveFocusOrClear()
            } else {
                restoreFocusToRequester(AppFocusReturnSink.requester)
            }
        }
    }
}

private suspend fun restoreFocusToRequester(requester: FocusRequester): Boolean {
    if (FocusObservationRegistry.isObserved(requester)) {
        FocusObservationRegistry.reset(requester)
        runCatching { requester.requestFocus() }
        withFrameNanos { }
        var restored = FocusObservationRegistry.hasFocus(requester)
        if (!restored) {
            withFrameNanos { }
            runCatching { requester.requestFocus() }
            withFrameNanos { }
            restored = FocusObservationRegistry.hasFocus(requester)
        }
        return restored
    }
    return requester.requestFocusBestEffort()
}
