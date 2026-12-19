/*
[INPUT]: 依赖 Compose animation（AnimatedContent、SizeTransform、fadeIn/fadeOut、slideInVertically/slideOutVertically、togetherWith、SpringSpec、animate、Offset.VectorConverter、snap）、foundation（background、border、clickable、detectDragGestures、offset、WindowInsets.safeDrawing）、material3（Text）、runtime（Composable、DisposableEffect、LaunchedEffect、getValue、mutableStateOf、remember、rememberCoroutineScope、rememberSaveable、rememberUpdatedState、setValue）、lifecycle（Lifecycle、LifecycleEventObserver）、lifecycle.compose（LocalLifecycleOwner、collectAsStateWithLifecycle）、LocalDensity、stringResource、semantics.liveRegion；依赖 ui.components（AppIconButton、AppIconButtonOptions、HapticTier、Modifier.appHaptic）、ui.theme（appDesignPalette、AppTextStyles、AppIconSize、AppIcons、AppRadii、AppComponentTokens、Spacing、Motion）、R 字符串资源与同包 AppNotice、AppNoticeText.asString、AppNoticeController、LocalAppNoticeController、NOTICE_QUEUE_MAX_SIZE、UndoOfferSource、UndoOfferUi
[OUTPUT]: 导出 AppNoticeHost(modifier, controller, undoOfferSource) 全局唯一提示宿主组合函数；内部组合 NoticeCard、NoticeActionButton、NoticeCloseButton、HostLifecycleEffect、PostedOfferState/PostedOfferStateSaver 与滑出目标计算
[POS]: ui/notice 的唯一渲染宿主，挂载在 MainActivity 根 Box 内 AppNavHost 之后。同一时刻只渲染 controller.current 一条提示，进入淡入 + Y 8dp→0（Motion.short），退出淡出 + Y 0→4dp（Motion.micro）；卡片 surface 底 + 1dp borderHairline + radiusControl 12dp，最小高 48dp，左右 16dp、上下 12dp，距底部 16dp + 安全区、左右各 20dp；支持上滑与左右滑动跟手拖动后 spring 飞出/归位（归位 Motion.micro 无过冲）、关闭按钮复用 AppIconButton（热区 48dp、视觉 40dp、radiusControl、Close 16dp）、动作文字 label + accent、正文 liveRegion 播报；HostLifecycleEffect 经 DisposableEffect 订阅 ON_START/ON_STOP/ON_DESTROY 向 controller 上报活跃宿主挂载与卸载，组合存在但未 STARTED 时不计时，退后台暂停倒计时；收集 UndoOfferSource.offers 并在首帧消费最多 NOTICE_QUEUE_MAX_SIZE 条 pendingRecoveries，已投 offer id 集合附带 AppNoticeBus.processSessionId 经 rememberSaveable 跨配置重建保留，恢复时进程标识不一致则丢弃旧集合使待撤销记录重新投递，按 id 去重逐条投递带撤销动作的提示。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.notice

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.components.AppIconButton
import com.liyifan.oneframe.ui.components.AppIconButtonOptions
import com.liyifan.oneframe.ui.components.HapticTier
import com.liyifan.oneframe.ui.components.appHaptic
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private const val UNDO_NOTICE_ID_PREFIX: String = "undo-offer-"

/** 将 Motion 三档 Float spring 的阻尼比与刚度适配为 IntOffset 位移规格，保持无回弹。 */
private val NoticeEnterSlideSpec: SpringSpec<IntOffset> = SpringSpec(
    dampingRatio = Motion.Enter.spec.dampingRatio,
    stiffness = Motion.Enter.spec.stiffness,
)

private val NoticeExitSlideSpec: SpringSpec<IntOffset> = SpringSpec(
    dampingRatio = Motion.Exit.spec.dampingRatio,
    stiffness = Motion.Exit.spec.stiffness,
)

/** 滑出动画沿用 Motion.short 无过冲弹簧；松手归位沿用 Motion.micro。 */
private val NoticeSwipeFlyOutSpec: SpringSpec<Offset> = SpringSpec(
    dampingRatio = Motion.short.dampingRatio,
    stiffness = Motion.short.stiffness,
)

private val NoticeSwipeSettleSpec: SpringSpec<Offset> = SpringSpec(
    dampingRatio = Motion.micro.dampingRatio,
    stiffness = Motion.micro.stiffness,
)

/** 已投撤销提示状态：附带生成它的进程标识，跨进程恢复时据此丢弃旧 id 集合。 */
private data class PostedOfferState(
    val processSessionId: String,
    val offerIds: LongArray,
)

private val PostedOfferStateSaver: Saver<PostedOfferState, Any> = listSaver(
    save = { state -> listOf(state.processSessionId) + state.offerIds.map { id -> id.toString() } },
    restore = { saved ->
        PostedOfferState(
            processSessionId = saved.firstOrNull().orEmpty(),
            offerIds = saved.drop(1).mapNotNull { id -> id.toLongOrNull() }.toLongArray(),
        )
    },
)

/** 非快照可变持有器：仅在菜单/提示动画的挂起块中保存当前归位任务。 */
private class SettleJobHolder {
    var job: Job? = null
}

/**
 * 全局唯一提示宿主：挂载在根 Box 内 AppNavHost 之后，不拦截宿主区域外的触摸，不请求焦点。
 * undoOfferSource 默认 None；集成阶段由 MainActivity 传入撤销仓库适配器。
 */
@Composable
fun AppNoticeHost(
    modifier: Modifier = Modifier,
    controller: AppNoticeController = LocalAppNoticeController.current,
    undoOfferSource: UndoOfferSource = UndoOfferSource.None,
) {
    val current by controller.current.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val undoLabel = stringResource(R.string.notice_undo_action)
    val latestUndoLabel = rememberUpdatedState(undoLabel)
    var postedOfferState by rememberSaveable(controller, stateSaver = PostedOfferStateSaver) {
        mutableStateOf(PostedOfferState(AppNoticeBus.processSessionId, longArrayOf()))
    }
    var hostSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val enterOffsetPx = remember(density) { with(density) { Motion.Enter.offsetY.roundToPx() } }
    val exitOffsetPx = remember(density) { with(density) { Motion.Exit.offsetY.roundToPx() } }

    LaunchedEffect(undoOfferSource, controller) {
        fun isOfferPosted(id: Long): Boolean {
            val state = postedOfferState
            return state.processSessionId == AppNoticeBus.processSessionId && id in state.offerIds
        }
        fun markOfferPosted(id: Long) {
            val state = postedOfferState
            val existing = if (state.processSessionId == AppNoticeBus.processSessionId) {
                state.offerIds
            } else {
                longArrayOf()
            }
            postedOfferState = PostedOfferState(AppNoticeBus.processSessionId, existing + id)
        }
        fun enqueueOffer(offer: UndoOfferUi) {
            if (isOfferPosted(offer.id)) return
            markOfferPosted(offer.id)
            controller.post(
                AppNotice(
                    id = "$UNDO_NOTICE_ID_PREFIX${offer.id}",
                    text = AppNoticeText.Plain(offer.summary),
                    action = AppNoticeAction(label = latestUndoLabel.value) {
                        scope.launch { undoOfferSource.undo(offer.id) }
                    },
                ),
            )
        }
        undoOfferSource.pendingRecoveries(NOTICE_QUEUE_MAX_SIZE).forEach(::enqueueOffer)
        undoOfferSource.offers.collect { offer -> enqueueOffer(offer) }
    }

    HostLifecycleEffect(controller = controller)

    Box(modifier = modifier.fillMaxSize().onSizeChanged { hostSize = it }) {
        AnimatedContent(
            targetState = current,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                )
                .padding(start = Spacing.s20, end = Spacing.s20, bottom = Spacing.s16),
            transitionSpec = {
                val enter = fadeIn(animationSpec = Motion.Enter.spec) +
                    slideInVertically(animationSpec = NoticeEnterSlideSpec) { enterOffsetPx }
                val exit = fadeOut(animationSpec = Motion.Exit.spec) +
                    slideOutVertically(animationSpec = NoticeExitSlideSpec) { exitOffsetPx }
                (enter togetherWith exit) using SizeTransform(clip = false) { _, _ -> snap() }
            },
            contentAlignment = Alignment.BottomCenter,
            contentKey = { notice -> notice?.id },
        ) { notice ->
            if (notice != null) {
                NoticeCard(
                    notice = notice,
                    hostSize = hostSize,
                    onDismiss = controller::dismiss,
                    onAction = controller::performAction,
                )
            }
        }
    }
}

@Composable
private fun HostLifecycleEffect(controller: AppNoticeController) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(controller, lifecycleOwner) {
        val lifecycle = lifecycleOwner.lifecycle
        var registered = false
        fun activate() {
            if (registered) return
            registered = true
            controller.onHostMounted()
        }
        fun deactivate() {
            if (!registered) return
            registered = false
            controller.onHostUnmounted()
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> activate()
                Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> deactivate()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            activate()
        }
        onDispose {
            lifecycle.removeObserver(observer)
            deactivate()
        }
    }
}

@Composable
private fun NoticeCard(
    notice: AppNotice,
    hostSize: IntSize,
    onDismiss: (String) -> Unit,
    onAction: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = appDesignPalette
    val shape = RoundedCornerShape(AppRadii.control)
    val scope = rememberCoroutineScope()
    val latestOnDismiss = rememberUpdatedState(onDismiss)
    val density = LocalDensity.current
    val dismissThresholdPx = remember(density) { with(density) { AppComponentTokens.TouchTarget.toPx() } }
    var dragOffset by remember(notice.id) { mutableStateOf(Offset.Zero) }
    val settleJob = remember(notice.id) { SettleJobHolder() }

    val cardModifier = modifier
        .offset { IntOffset(dragOffset.x.roundToInt(), dragOffset.y.roundToInt()) }
        .pointerInput(notice.id, hostSize, dismissThresholdPx) {
            detectDragGestures(
                onDragStart = {
                    settleJob.job?.cancel()
                    settleJob.job = null
                },
                onDrag = { change, dragAmount ->
                    change.consume()
                    dragOffset = Offset(
                        x = dragOffset.x + dragAmount.x,
                        y = (dragOffset.y + dragAmount.y).coerceAtMost(0f),
                    )
                },
                onDragEnd = {
                    val released = dragOffset
                    val horizontal = abs(released.x) >= abs(released.y)
                    val passed = if (horizontal) {
                        abs(released.x) >= dismissThresholdPx
                    } else {
                        -released.y >= dismissThresholdPx
                    }
                    val target = if (passed) flyOutTarget(released, hostSize, horizontal) else Offset.Zero
                    val spec = if (passed) NoticeSwipeFlyOutSpec else NoticeSwipeSettleSpec
                    settleJob.job = scope.launch {
                        animateNoticeOffset(released, target, spec) { value -> dragOffset = value }
                        if (passed) latestOnDismiss.value(notice.id)
                    }
                },
                onDragCancel = {
                    val released = dragOffset
                    settleJob.job = scope.launch {
                        animateNoticeOffset(released, Offset.Zero, NoticeSwipeSettleSpec) { value ->
                            dragOffset = value
                        }
                    }
                },
            )
        }
        .fillMaxWidth()
        .heightIn(min = AppComponentTokens.TouchTarget)
        .background(color = palette.surface, shape = shape)
        .border(width = AppComponentTokens.HairlineWidth, color = palette.borderHairline, shape = shape)
        .padding(horizontal = Spacing.s16)

    NoticeCardContent(notice = notice, modifier = cardModifier, onDismiss = onDismiss, onAction = onAction)
}

@Composable
private fun NoticeCardContent(
    notice: AppNotice,
    modifier: Modifier,
    onDismiss: (String) -> Unit,
    onAction: (String) -> Unit,
) {
    val palette = appDesignPalette
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
    ) {
        Text(
            text = notice.text.asString(),
            style = AppTextStyles.body,
            color = if (notice.tone == AppNoticeTone.DANGER) palette.danger else palette.textPrimary,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = Spacing.s12)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
        notice.action?.let { action ->
            NoticeActionButton(label = action.label, onClick = { onAction(notice.id) })
        }
        NoticeCloseButton(onClick = { onDismiss(notice.id) })
    }
}

private suspend fun animateNoticeOffset(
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
private fun NoticeActionButton(
    label: String,
    onClick: () -> Unit,
) {
    val palette = appDesignPalette
    val interactionSource = remember { MutableInteractionSource() }
    val indication = LocalIndication.current
    Box(
        modifier = Modifier
            .heightIn(min = AppComponentTokens.TouchTarget)
            .widthIn(min = AppComponentTokens.TouchTarget)
            .appHaptic(HapticTier.TAP)
            .clickable(
                interactionSource = interactionSource,
                indication = indication,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = Spacing.s8),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = AppTextStyles.label,
            color = palette.accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun NoticeCloseButton(onClick: () -> Unit) {
    val dismissLabel = stringResource(R.string.components_dismiss)
    AppIconButton(
        icon = AppIcons.Close,
        hint = dismissLabel,
        onClick = onClick,
        options = AppIconButtonOptions(iconSize = AppIconSize.inline),
    )
}

private fun flyOutTarget(
    released: Offset,
    hostSize: IntSize,
    horizontal: Boolean,
): Offset {
    if (horizontal) {
        val direction = if (released.x >= 0f) 1f else -1f
        val width = hostSize.width.toFloat().coerceAtLeast(abs(released.x))
        return Offset(direction * (width + abs(released.x) + FLY_OUT_MARGIN_PX), released.y)
    }
    val height = hostSize.height.toFloat().coerceAtLeast(abs(released.y))
    return Offset(released.x, -(height + abs(released.y) + FLY_OUT_MARGIN_PX))
}

private const val FLY_OUT_MARGIN_PX: Float = 1f
