/*
[INPUT]: 依赖 android.content.Context、android.provider.Settings、Compose foundation（background、gestures.detectTapGestures、gestures.detectVerticalDragGestures、layout.Box/BoxWithConstraints/Column/ColumnScope/fillMaxSize/fillMaxWidth/heightIn/padding/size/WindowInsets/navigationBars/windowInsetsPadding、rememberScrollState、verticalScroll）、animation.core（Animatable、animate）、runtime（Composable、LaunchedEffect、SideEffect、getValue、mutableFloatStateOf、mutableStateOf、remember、rememberCoroutineScope、rememberUpdatedState、setValue）、ui（Alignment、Modifier、draw.clip、geometry.Offset、graphics.Shape/graphicsLayer、input.pointer.pointerInput、input.nestedscroll（NestedScrollConnection、NestedScrollSource、nestedScroll）、layout.onSizeChanged、platform.LocalContext/LocalDensity/LocalView、platform.testTag、unit.Dp、unit.Velocity）、ui.window（Dialog、DialogProperties、DialogWindowProvider）、ui.theme（AppComponentTokens、AppIconSize、AppRadii、AppSpacing、Motion、Spacing、appDesignPalette）与 kotlinx.coroutines（CoroutineScope、Job、launch）
[OUTPUT]: 导出 AppBottomSheet(onDismissRequest, modifier, dismissEnabled, content) 共享底部弹层（Dialog 全屏容器、scrim token 遮罩、顶角 radiusSheet 24dp、surface 底、32×4dp radiusPill borderControl 拖柄、左右 20dp 底部 24dp + 导航栏安全区、最大高 90% 屏高、拖柄与内容顶部继续下滑关闭、nestedScroll 串联内容滚动与弹层拖拽、退出淡出 + 向下位移 Motion.medium 动画结束后回调、未过阈值 Motion.micro 回弹归位、遮罩点击与返回键走退出动画、dismissEnabled=false 时忽略关闭手势并回弹、系统动画时长缩放为 0 时直接关闭、无投影）、internal AppBottomSheetState 与 rememberAppBottomSheetState、internal AppBottomSheetSurface 供预览与确认弹层复用、internal 测试标签常量与 internal areBottomSheetAnimationsEnabled(context)
[POS]: ui/components 的新设计底部弹层唯一容器。替代 M3 ModalBottomSheet 默认外观以获得严格无投影、token 遮罩与规范拖柄；自成模态 Dialog 窗口以支持返回关闭、点击遮罩关闭与下滑关闭，内容区可滚动且经 nestedScroll 在滚动到顶部后把继续下滑交给弹层拖拽，布局进入经 Motion.medium spring 淡入 + 底部滑入。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.appDesignPalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val SHEET_MAX_HEIGHT_FRACTION: Float = 0.9f

private val SheetShape: Shape = RoundedCornerShape(
    topStart = AppRadii.sheet,
    topEnd = AppRadii.sheet,
)
private val HandleWidth: Dp = AppIconSize.s32
private val HandleHeight: Dp = AppComponentTokens.ProgressHeight
private val DismissDragThreshold: Dp = AppComponentTokens.TouchTarget + AppIconSize.s16

internal const val APP_BOTTOM_SHEET_SURFACE_TEST_TAG: String = "appBottomSheetSurface"
internal const val APP_BOTTOM_SHEET_HANDLE_TEST_TAG: String = "appBottomSheetHandle"
internal const val APP_BOTTOM_SHEET_SCRIM_TEST_TAG: String = "appBottomSheetScrim"

/** 系统动画时长缩放为 0 时弹层直接关闭、不做位移与淡入淡出。 */
internal fun areBottomSheetAnimationsEnabled(context: Context): Boolean {
    val scale = Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    )
    return scale > 0f
}

/**
 * 底部弹层关闭状态：持有拖拽位移、退出进度与弹出高度。
 * 拖拽超过阈值后播放 Motion.medium 淡出 + 向下位移，动画结束才回调 onDismissRequest；
 * 未过阈值经 Motion.micro 回弹归位；系统移除动画时直接复位并回调。
 */
@Stable
internal class AppBottomSheetState(
    private val scope: CoroutineScope,
    private val animationsEnabled: () -> Boolean,
    private val canDismiss: () -> Boolean,
    private val onDismissRequest: () -> Unit,
) {
    var dragOffsetPx by mutableFloatStateOf(0f)
        private set
    var exitProgress by mutableFloatStateOf(0f)
        private set
    var sheetHeightPx by mutableFloatStateOf(0f)

    var dismissing by mutableStateOf(false)
        private set

    private var animationJob: Job? = null

    /** 累加向下拖拽位移（向上拖拽仅削减已有位移，不小于 0），返回本次实际消耗的位移。 */
    fun onDrag(deltaY: Float): Float {
        if (dismissing) return 0f
        cancelAnimation()
        val previous = dragOffsetPx
        val next = (previous + deltaY).coerceAtLeast(0f)
        dragOffsetPx = next
        return next - previous
    }

    /** 松手结算：达到阈值走退出动画，未达到或当前禁止关闭时回弹归位；已处理返回 true。 */
    fun settleAfterDrag(thresholdPx: Float): Boolean {
        if (dismissing) return true
        val offset = dragOffsetPx
        if (offset <= 0f) return false
        if (offset >= thresholdPx && canDismiss()) {
            requestDismiss()
        } else {
            animateBackToRest(offset)
        }
        return true
    }

    /** 手势取消时始终回弹归位。 */
    fun cancelDrag() {
        if (dismissing) return
        val offset = dragOffsetPx
        if (offset <= 0f) return
        animateBackToRest(offset)
    }

    /** 请求关闭：播放淡出 + 向下位移退出动画，结束后回调；移除动画时立即复位并回调。 */
    fun requestDismiss() {
        if (dismissing || !canDismiss()) return
        dismissing = true
        cancelAnimation()
        if (!animationsEnabled()) {
            dragOffsetPx = 0f
            exitProgress = 1f
            onDismissRequest()
            return
        }
        animationJob = scope.launch {
            animate(
                initialValue = exitProgress,
                targetValue = 1f,
                animationSpec = Motion.medium,
            ) { value, _ ->
                exitProgress = value
            }
            onDismissRequest()
        }
    }

    private fun animateBackToRest(initial: Float) {
        if (!animationsEnabled()) {
            dragOffsetPx = 0f
            return
        }
        cancelAnimation()
        animationJob = scope.launch {
            animate(
                initialValue = initial,
                targetValue = 0f,
                animationSpec = Motion.micro,
            ) { value, _ ->
                dragOffsetPx = value
            }
        }
    }

    private fun cancelAnimation() {
        animationJob?.cancel()
        animationJob = null
    }
}

@Composable
private fun rememberAppBottomSheetState(
    onDismissRequest: () -> Unit,
    animationsEnabled: Boolean,
    dismissEnabled: Boolean = true,
): AppBottomSheetState {
    val scope = rememberCoroutineScope()
    val latestOnDismissRequest = rememberUpdatedState(onDismissRequest)
    val latestAnimationsEnabled = rememberUpdatedState(animationsEnabled)
    val latestDismissEnabled = rememberUpdatedState(dismissEnabled)
    return remember(scope) {
        AppBottomSheetState(
            scope = scope,
            animationsEnabled = { latestAnimationsEnabled.value },
            canDismiss = { latestDismissEnabled.value },
            onDismissRequest = { latestOnDismissRequest.value() },
        )
    }
}

@Composable
fun AppBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    dismissEnabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val context = LocalContext.current
    val animationsEnabled = remember(context) { areBottomSheetAnimationsEnabled(context) }
    val state = rememberAppBottomSheetState(
        onDismissRequest = onDismissRequest,
        animationsEnabled = animationsEnabled,
        dismissEnabled = dismissEnabled,
    )
    Dialog(
        onDismissRequest = state::requestDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        ClearDialogDim()
        val palette = appDesignPalette
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(palette.scrim)
                    .testTag(APP_BOTTOM_SHEET_SCRIM_TEST_TAG)
                    .pointerInput(state) {
                        detectTapGestures { state.requestDismiss() }
                    },
            )
            AppBottomSheetSurface(
                onDismissRequest = state::requestDismiss,
                modifier = modifier.align(Alignment.BottomCenter),
                sheetState = state,
                content = content,
            )
        }
    }
}

@Composable
private fun ClearDialogDim() {
    val view = LocalView.current
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        if (window.attributes.dimAmount != 0f) {
            val attributes = window.attributes
            attributes.dimAmount = 0f
            window.attributes = attributes
        }
    }
}

private fun Modifier.appBottomSheetHandleDrag(
    state: AppBottomSheetState,
    thresholdPx: Float,
): Modifier = pointerInput(state, thresholdPx) {
    detectVerticalDragGestures(
        onVerticalDrag = { change, dragAmount ->
            change.consume()
            state.onDrag(dragAmount)
        },
        onDragEnd = { state.settleAfterDrag(thresholdPx) },
        onDragCancel = { state.cancelDrag() },
    )
}

@Composable
internal fun AppBottomSheetSurface(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    animateEntrance: Boolean = true,
    sheetState: AppBottomSheetState? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = appDesignPalette
    val context = LocalContext.current
    val systemAnimationsEnabled = remember(context) { areBottomSheetAnimationsEnabled(context) }
    val state = sheetState ?: rememberAppBottomSheetState(
        onDismissRequest = onDismissRequest,
        animationsEnabled = systemAnimationsEnabled,
    )
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val maxSheetHeight = maxHeight * SHEET_MAX_HEIGHT_FRACTION
        val maxSheetHeightPx = with(density) { maxSheetHeight.toPx() }
        val dismissThresholdPx = with(density) { DismissDragThreshold.toPx() }
        val appear = remember {
            Animatable(if (animateEntrance && systemAnimationsEnabled) 0f else 1f)
        }
        LaunchedEffect(animateEntrance, systemAnimationsEnabled) {
            if (animateEntrance && systemAnimationsEnabled) {
                appear.animateTo(1f, Motion.medium)
            } else {
                appear.snapTo(1f)
            }
        }
        val nestedScrollConnection = rememberSheetNestedScrollConnection(state, dismissThresholdPx)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxSheetHeight)
                .onSizeChanged { state.sheetHeightPx = it.height.toFloat() }
                .graphicsLayer {
                    val appearValue = appear.value
                    val exit = state.exitProgress
                    val fallbackHeight = if (state.sheetHeightPx > 0f) state.sheetHeightPx else maxSheetHeightPx
                    alpha = appearValue * (1f - exit)
                    translationY = (1f - appearValue) * maxSheetHeightPx +
                        state.dragOffsetPx + (fallbackHeight - state.dragOffsetPx) * exit
                }
                .clip(SheetShape)
                .background(palette.surface, SheetShape)
                .nestedScroll(nestedScrollConnection)
                .pointerInput(Unit) { detectTapGestures { } }
                .testTag(APP_BOTTOM_SHEET_SURFACE_TEST_TAG),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BottomSheetHandle(state = state, dismissThresholdPx = dismissThresholdPx)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = AppSpacing.sheetHorizontal)
                    .padding(bottom = AppSpacing.sheetBottom),
                content = content,
            )
        }
    }
}

@Composable
private fun rememberSheetNestedScrollConnection(
    state: AppBottomSheetState,
    dismissThresholdPx: Float,
): NestedScrollConnection = remember(state, dismissThresholdPx) {
    object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (source != NestedScrollSource.UserInput || available.y >= 0f) return Offset.Zero
            return Offset(0f, state.onDrag(available.y))
        }

        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource,
        ): Offset {
            if (source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
            return Offset(0f, state.onDrag(available.y))
        }

        override suspend fun onPreFling(available: Velocity): Velocity = if (state.settleAfterDrag(dismissThresholdPx)) available else Velocity.Zero
    }
}

@Composable
private fun BottomSheetHandle(
    state: AppBottomSheetState,
    dismissThresholdPx: Float,
) {
    val palette = appDesignPalette
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AppComponentTokens.TouchTarget)
            .testTag(APP_BOTTOM_SHEET_HANDLE_TEST_TAG)
            .appBottomSheetHandleDrag(state, dismissThresholdPx),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = HandleWidth, height = HandleHeight)
                .clip(AppRadii.pill)
                .background(palette.borderControl, AppRadii.pill),
        )
    }
}
