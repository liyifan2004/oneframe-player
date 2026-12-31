/*
[INPUT]: 依赖 Compose animation（AnimatedVisibility、fadeIn、fadeOut）、foundation.layout（BoxScope、offset、padding）、runtime（Composable、LaunchedEffect）、ui（Alignment、Modifier、platform.LocalDensity、platform.testTag、unit.Dp、unit.IntOffset）、domain.InteractionTiming、ui.components.AppHudPill、ui.theme（AppIcons、AppSpacing、Motion）与 R.string.player_seek_undo / player_seek_undo_hint、kotlinx.coroutines.delay
[OUTPUT]: 导出 internal PLAYER_SEEK_UNDO_TAG、PlayerSeekUndoOffer、PlayerSeekUndoPlacement、SeekUndoRecorder、shouldOfferSeekUndo、resolveSeekUndoBottomOffsetPx 与 BoxScope.PlayerSeekUndoHost（手势改变进度后的短暂撤销入口，4 秒无操作自动消失）
[POS]: ui/player 的手势进度撤销入口与记录规则。PlayerGestureHost 经 SeekUndoRecorder 记录逐秒位移/双击累加/拖动前的进度并在手势结束时上报；PlayerSeekUndoHost 在底栏右上方显示 AppHudPill「撤销」胶囊，位于常驻进度条与展开底栏之上不覆盖常驻控件，点击回到手势前进度。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.InteractionTiming
import com.liyifan.oneframe.ui.components.AppHudPill
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.Motion
import kotlinx.coroutines.delay

/** 手势进度撤销入口测试标签：供 Robolectric 测距与像素扫描定位。 */
internal const val PLAYER_SEEK_UNDO_TAG: String = "player_seek_undo"

/** 手势进度撤销报价：revision 标识同一条报价实例，供自动消失计时与连续手势重置。 */
internal data class PlayerSeekUndoOffer(
    val previousPositionMs: Long,
    val revision: Int,
)

/** 手势改变进度前值得撤销的纯规则：目标与起点不同才提供撤销。 */
internal fun shouldOfferSeekUndo(previousPositionMs: Long, targetPositionMs: Long): Boolean = previousPositionMs != targetPositionMs

/**
 * 撤销入口底边离屏幕底部的距离：展开底栏时抬到底栏上沿 + 间隙（底栏高度含底部安全区），
 * 其余情况高于底部安全区 + 间隙，避免覆盖常驻细进度条与展开底栏。
 */
internal fun resolveSeekUndoBottomOffsetPx(
    bottomChromeExpanded: Boolean,
    bottomChromeHeightPx: Int,
    bottomInsetPx: Int,
    gapPx: Int,
): Int {
    val base = if (bottomChromeExpanded && bottomChromeHeightPx > bottomInsetPx) {
        bottomChromeHeightPx
    } else {
        bottomInsetPx
    }
    return base + gapPx
}

/** 逐秒位移 / 双击累加 / 拖动三种手势的撤销起点记录器；不持有 Compose 状态，由手势宿主与单测驱动。 */
internal class SeekUndoRecorder {
    private var stepSeekStartMs: Long? = null
    private var stepSeekMoved: Boolean = false
    private var accumulationStartMs: Long? = null
    private var dragStartMs: Long? = null

    fun onStepSeekEnter(positionMs: Long) {
        stepSeekStartMs = positionMs
        stepSeekMoved = false
    }

    /** 逐秒位移每个节拍在跳转前调用；start 缺失时以当前位置兜底。 */
    fun onStepSeekTick(currentPositionMs: Long, deltaMs: Long) {
        if (stepSeekStartMs == null) stepSeekStartMs = currentPositionMs
        if (deltaMs != 0L) stepSeekMoved = true
    }

    fun onStepSeekExit(currentPositionMs: Long): Long? {
        val start = stepSeekStartMs
        val moved = stepSeekMoved
        stepSeekStartMs = null
        stepSeekMoved = false
        return start?.takeIf { moved && shouldOfferSeekUndo(it, currentPositionMs) }
    }

    /** 双击累加序列的首次 SeekBy 在跳转前调用，记录序列起点；后续累加不覆盖。 */
    fun onAccumulationSeek(currentPositionMs: Long) {
        if (accumulationStartMs == null) accumulationStartMs = currentPositionMs
    }

    /** 累加窗口结束或离开累加相位时调用；起点与当前位置不同才返回撤销起点。 */
    fun onAccumulationEnd(currentPositionMs: Long): Long? {
        val start = accumulationStartMs
        accumulationStartMs = null
        return start?.takeIf { shouldOfferSeekUndo(it, currentPositionMs) }
    }

    fun onDragSeekStart(positionMs: Long) {
        dragStartMs = positionMs
    }

    fun onDragSeekCommit(targetPositionMs: Long?): Long? {
        val start = dragStartMs
        dragStartMs = null
        return if (start != null && targetPositionMs != null && shouldOfferSeekUndo(start, targetPositionMs)) {
            start
        } else {
            null
        }
    }

    fun onDragSeekCancel() {
        dragStartMs = null
    }

    fun reset() {
        stepSeekStartMs = null
        stepSeekMoved = false
        accumulationStartMs = null
        dragStartMs = null
    }
}

/** 撤销入口定位参数：底栏是否展开、底栏高度读取器、底部安全区与内容盒水平内缩。 */
internal data class PlayerSeekUndoPlacement(
    val bottomChromeExpanded: Boolean,
    val bottomChromeHeightProvider: () -> Int,
    val bottomInset: Dp,
    val horizontalPadding: Dp,
)

/**
 * 手势进度撤销入口：展现于底栏右上方并可点击回到手势前进度；无操作 [InteractionTiming.SeekUndoVisibleMs]
 * 后回调 onExpired 自动消失，隐藏态不参与点击。
 */
@Composable
internal fun BoxScope.PlayerSeekUndoHost(
    offer: PlayerSeekUndoOffer?,
    visible: Boolean,
    placement: PlayerSeekUndoPlacement,
    onUndo: (Long) -> Unit,
    onExpired: () -> Unit,
) {
    val density = LocalDensity.current
    val revision = offer?.revision
    LaunchedEffect(revision) {
        if (revision == null) return@LaunchedEffect
        delay(InteractionTiming.SeekUndoVisibleMs)
        onExpired()
    }
    val bottomInsetPx = with(density) { placement.bottomInset.roundToPx() }
    val gapPx = with(density) { AppSpacing.controlGap.roundToPx() }
    AnimatedVisibility(
        visible = visible && offer != null,
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(end = placement.horizontalPadding)
            .offset {
                IntOffset(
                    x = 0,
                    y = -resolveSeekUndoBottomOffsetPx(
                        bottomChromeExpanded = placement.bottomChromeExpanded,
                        bottomChromeHeightPx = placement.bottomChromeHeightProvider(),
                        bottomInsetPx = bottomInsetPx,
                        gapPx = gapPx,
                    ),
                )
            },
        enter = fadeIn(animationSpec = Motion.Enter.spec),
        exit = fadeOut(animationSpec = Motion.Exit.spec),
    ) {
        val currentOffer = offer ?: return@AnimatedVisibility
        AppHudPill(
            text = stringResource(R.string.player_seek_undo),
            hint = stringResource(R.string.player_seek_undo_hint),
            onClick = {
                onUndo(currentOffer.previousPositionMs)
                onExpired()
            },
            icon = AppIcons.RotateCcw,
            modifier = Modifier.testTag(PLAYER_SEEK_UNDO_TAG),
        )
    }
}
