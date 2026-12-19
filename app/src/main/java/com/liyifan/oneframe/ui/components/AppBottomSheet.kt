/*
[INPUT]: 依赖 Compose foundation（background、gestures.detectVerticalDragGestures、gestures.detectTapGestures、layout.Box/BoxWithConstraints/Column/ColumnScope/fillMaxSize/fillMaxWidth/heightIn/padding/size/WindowInsets/navigationBars/windowInsetsPadding、rememberScrollState、verticalScroll）、animation.core.Animatable、runtime（Composable、LaunchedEffect、SideEffect、remember、rememberCoroutineScope）、ui（Alignment、Modifier、draw.clip、graphics.Shape/graphicsLayer、input.pointer.pointerInput、platform.LocalDensity/LocalView、unit.Dp）、ui.window（Dialog、DialogProperties、DialogWindowProvider 存在？需 import）、ui.theme（AppComponentTokens、AppIconSize、AppRadii、AppSpacing、Motion、Spacing、appDesignPalette）与 kotlinx.coroutines.launch
[OUTPUT]: 导出 AppBottomSheet(onDismissRequest, modifier, content) 共享底部弹层（Dialog 全屏容器、scrim token 遮罩、顶角 radiusSheet 24dp、surface 底、32×4dp radiusPill borderControl 拖柄、左右 20dp 底部 24dp + 导航栏安全区、最大高 90% 屏高、下滑关闭、无投影）与 internal AppBottomSheetSurface 供预览与确认弹层复用
[POS]: ui/components 的新设计底部弹层唯一容器。替代 M3 ModalBottomSheet 默认外观以获得严格无投影、token 遮罩与规范拖柄；自成模态 Dialog 窗口以支持返回关闭、点击遮罩关闭与下滑关闭，内容区可滚动，布局进入经 Motion.medium spring。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private const val SHEET_MAX_HEIGHT_FRACTION: Float = 0.9f

private val SheetShape: Shape = RoundedCornerShape(
    topStart = AppRadii.sheet,
    topEnd = AppRadii.sheet,
)
private val HandleWidth: Dp = AppIconSize.s32
private val HandleHeight: Dp = AppComponentTokens.ProgressHeight
private val DismissDragThreshold: Dp = AppComponentTokens.TouchTarget + AppIconSize.s16

@Composable
fun AppBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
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
                    .pointerInput(onDismissRequest) {
                        detectTapGestures { onDismissRequest() }
                    },
            )
            AppBottomSheetSurface(
                onDismissRequest = onDismissRequest,
                modifier = modifier.align(Alignment.BottomCenter),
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

private fun Modifier.appBottomSheetDrag(
    scope: CoroutineScope,
    dragOffset: Animatable<Float, AnimationVector1D>,
    dismissThresholdPx: Float,
    onDismissRequest: () -> Unit,
): Modifier = pointerInput(dismissThresholdPx) {
    detectVerticalDragGestures(
        onVerticalDrag = { change, dragAmount ->
            change.consume()
            scope.launch {
                dragOffset.snapTo((dragOffset.value + dragAmount).coerceAtLeast(0f))
            }
        },
        onDragEnd = {
            if (dragOffset.value >= dismissThresholdPx) {
                onDismissRequest()
            } else {
                scope.launch { dragOffset.animateTo(0f, Motion.medium) }
            }
        },
        onDragCancel = {
            scope.launch { dragOffset.animateTo(0f, Motion.medium) }
        },
    )
}

@Composable
internal fun AppBottomSheetSurface(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    animateEntrance: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = appDesignPalette
    val scope = rememberCoroutineScope()
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val maxSheetHeight = maxHeight * SHEET_MAX_HEIGHT_FRACTION
        val sheetHeightPx = with(density) { maxSheetHeight.toPx() }
        val dismissThresholdPx = with(density) { DismissDragThreshold.toPx() }
        val appear = remember { Animatable(if (animateEntrance) 0f else 1f) }
        val dragOffset = remember { Animatable(0f) }
        LaunchedEffect(animateEntrance) {
            if (animateEntrance) {
                appear.animateTo(1f, Motion.medium)
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxSheetHeight)
                .graphicsLayer {
                    translationY = dragOffset.value + (1f - appear.value) * sheetHeightPx
                }
                .clip(SheetShape)
                .background(palette.surface, SheetShape)
                .appBottomSheetDrag(scope, dragOffset, dismissThresholdPx, onDismissRequest),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .padding(top = Spacing.s12, bottom = Spacing.s12)
                    .size(width = HandleWidth, height = HandleHeight)
                    .clip(AppRadii.pill)
                    .background(palette.borderControl, AppRadii.pill),
            )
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
