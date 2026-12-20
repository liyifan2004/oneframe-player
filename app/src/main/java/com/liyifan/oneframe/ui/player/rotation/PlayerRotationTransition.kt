/*
[INPUT]: 依赖 Compose animation.core（Animatable、SpringSpec、VectorConverter）、Compose ui（Modifier、ModifierNodeElement、LayoutModifierNode、MeasureScope、Constraints、IntSize、IntOffset、clipToBounds、invalidateMeasurement）、ui.theme.Motion 与 kotlinx.coroutines（Job、launch）
[OUTPUT]: 导出 Modifier.playerRotationTransition(enabled, onTransitionStarted, onTransitionFinished)，以及内部节点 PlayerRotationTransitionNode 与 ROTATION_SPRING
[POS]: ui/player/rotation 的旋转连续过渡基础件。容器竖 ↔ 横翻转且 enabled 时以旧尺寸为首帧、以 Motion.rotation（阻尼比 1.0 / 刚度 250 / 1px 阈值）连续过渡到新尺寸；过渡期按动画尺寸固定约束测量子内容、居中放置并外层裁剪。首次布局、非翻转尺寸变化与 enabled=false 立即到位；每次翻转过渡开始回调 onTransitionStarted 一次，每次落定回调 onTransitionFinished 一次。由播放页布局挂载到根容器。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player.rotation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateMeasurement
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.liyifan.oneframe.ui.theme.Motion
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val HASH_SEED = 31

internal val ROTATION_SPRING: SpringSpec<IntSize> = Motion.rotation

/** 容器竖 ↔ 横翻转：宽高大小关系互换（正方形按竖屏处理）。 */
internal fun isOrientationFlip(previous: IntSize, next: IntSize): Boolean = (previous.width > previous.height) != (next.width > next.height)

/**
 * 旋转连续过渡 Modifier。
 *
 * @param enabled 为 true 时翻转按弹性过渡；为 false 时翻转立即到位。
 * @param onTransitionStarted 每次翻转开始弹簧过渡时同步回调一次（反向翻转重新开始也算一次）。
 * @param onTransitionFinished 每次布局落定回调一次：首次布局、非翻转尺寸变化、立即到位与过渡结束。
 */
fun Modifier.playerRotationTransition(
    enabled: Boolean,
    onTransitionStarted: () -> Unit = {},
    onTransitionFinished: () -> Unit = {},
): Modifier = this
    .clipToBounds()
    .then(
        PlayerRotationTransitionElement(
            enabled = enabled,
            onTransitionStarted = onTransitionStarted,
            onTransitionFinished = onTransitionFinished,
        ),
    )

private class PlayerRotationTransitionElement(
    private val enabled: Boolean,
    private val onTransitionStarted: () -> Unit,
    private val onTransitionFinished: () -> Unit,
) : ModifierNodeElement<PlayerRotationTransitionNode>() {
    override fun create(): PlayerRotationTransitionNode = PlayerRotationTransitionNode(
        enabled = enabled,
        onTransitionStarted = onTransitionStarted,
        onTransitionFinished = onTransitionFinished,
    )

    override fun update(node: PlayerRotationTransitionNode) {
        node.update(
            enabled = enabled,
            onTransitionStarted = onTransitionStarted,
            onTransitionFinished = onTransitionFinished,
        )
    }

    override fun equals(other: Any?): Boolean = other is PlayerRotationTransitionElement &&
        other.enabled == enabled &&
        other.onTransitionStarted === onTransitionStarted &&
        other.onTransitionFinished === onTransitionFinished

    override fun hashCode(): Int = HASH_SEED * (enabled.hashCode() + onTransitionStarted.hashCode() + onTransitionFinished.hashCode())
}

internal class PlayerRotationTransitionNode(
    private var enabled: Boolean,
    private var onTransitionStarted: () -> Unit,
    private var onTransitionFinished: () -> Unit,
) : Modifier.Node(),
    LayoutModifierNode {
    private var animatable = Animatable(IntSize.Zero, IntSize.VectorConverter)
    private var containerSize: IntSize = IntSize.Zero
    private var transitionFrom: IntSize = IntSize.Zero
    private var transitionGeneration: Long = 0L
    private var animationJob: Job? = null
    private var isTransitioning: Boolean = false
    private var hasLaidOut: Boolean = false

    fun update(
        enabled: Boolean,
        onTransitionStarted: () -> Unit,
        onTransitionFinished: () -> Unit,
    ) {
        val wasEnabled = this.enabled
        this.enabled = enabled
        this.onTransitionStarted = onTransitionStarted
        this.onTransitionFinished = onTransitionFinished
        if (wasEnabled && !enabled) {
            snapToCurrentContainer()
        }
    }

    override fun onDetach() {
        cancelTransition()
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        if (!constraints.hasBoundedWidth || !constraints.hasBoundedHeight) {
            val placeable = measurable.measure(constraints)
            return layout(placeable.width, placeable.height) { placeable.place(IntOffset.Zero) }
        }
        val targetSize = IntSize(constraints.maxWidth, constraints.maxHeight)
        val displaySize = resolveDisplaySize(targetSize)
        val placeable = measurable.measure(
            Constraints.fixed(
                width = displaySize.width.coerceAtLeast(0),
                height = displaySize.height.coerceAtLeast(0),
            ),
        )
        val offset = IntOffset(
            x = (targetSize.width - placeable.width) / 2,
            y = (targetSize.height - placeable.height) / 2,
        )
        return layout(targetSize.width, targetSize.height) {
            placeable.place(offset)
        }
    }

    private fun resolveDisplaySize(targetSize: IntSize): IntSize {
        if (!hasLaidOut) {
            hasLaidOut = true
            containerSize = targetSize
            resetAnimatable(targetSize)
            notifyFinished()
            return targetSize
        }
        if (targetSize != containerSize) {
            val previousSize = containerSize
            if (enabled && isOrientationFlip(previousSize, targetSize)) {
                val fromSize = if (isTransitioning) clampToTransition(animatable.value) else previousSize
                containerSize = targetSize
                startTransition(fromSize = fromSize, toSize = targetSize)
                return clampToTransition(animatable.value)
            }
            containerSize = targetSize
            cancelTransition()
            resetAnimatable(targetSize)
            notifyFinished()
            return targetSize
        }
        return if (isTransitioning) clampToTransition(animatable.value) else containerSize
    }

    private fun clampToTransition(value: IntSize): IntSize = IntSize(
        width = value.width.coerceIn(
            minOf(transitionFrom.width, containerSize.width),
            maxOf(transitionFrom.width, containerSize.width),
        ),
        height = value.height.coerceIn(
            minOf(transitionFrom.height, containerSize.height),
            maxOf(transitionFrom.height, containerSize.height),
        ),
    )

    private fun startTransition(fromSize: IntSize, toSize: IntSize) {
        cancelTransition()
        val generation = transitionGeneration
        transitionFrom = fromSize
        resetAnimatable(fromSize)
        isTransitioning = true
        onTransitionStarted()
        animationJob = coroutineScope.launch {
            val running = animatable
            running.animateTo(toSize, ROTATION_SPRING)
            running.snapTo(toSize)
            if (generation == transitionGeneration) {
                isTransitioning = false
                animationJob = null
                onTransitionFinished()
            }
        }
    }

    private fun snapToCurrentContainer() {
        if (!hasLaidOut) return
        val wasAnimating = isTransitioning
        cancelTransition()
        resetAnimatable(containerSize)
        if (wasAnimating) {
            notifyFinished()
            invalidateMeasurement()
        }
    }

    private fun cancelTransition() {
        transitionGeneration++
        animationJob?.cancel()
        animationJob = null
        isTransitioning = false
    }

    private fun resetAnimatable(size: IntSize) {
        animatable = Animatable(size, IntSize.VectorConverter)
    }

    private fun notifyFinished() {
        val callback = onTransitionFinished
        coroutineScope.launch { callback() }
    }
}
