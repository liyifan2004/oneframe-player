/*
[INPUT]: 依赖 Compose foundation（background、gestures.awaitEachGesture/awaitFirstDown、layout Box/BoxScope/Column/FlowRow/PaddingValues/Row/Spacer/fillMaxWidth/height/padding/size/width/weight、lazy LazyColumn/itemsIndexed/rememberLazyListState、selection.selectableGroup）、Material3（Icon、MaterialTheme、Text）、runtime（getValue、remember、rememberUpdatedState）、ui（Alignment、ExperimentalComposeUiApi、Modifier、draw.clip、focus.focusRestorer、geometry.Offset、graphics.Brush/graphicsLayer、hapticfeedback 经 LocalAppHaptics、input.pointer.PointerEventPass/pointerInput、input.nestedscroll（NestedScrollConnection、NestedScrollSource、nestedScroll）、platform.LocalDensity/testTag、res.pluralStringResource/stringResource、semantics heading/semantics/contentDescription、unit.IntOffset、unit.Velocity、zIndex）、图标 AppIcons.Undo、ui.components（AppButton、AppButtonVariant、ChoiceChip、FilterToggleChip、HapticTier、LocalAppHaptics、rememberAppWindowSize）、ui.theme（AppComponentTokens、AppIconSize、AppRadii、AppSize、AppSpacing、Motion、Spacing、appColors、appDesignPalette、withOverlayAlpha）、R.string.player_* 与 player_repeat_* 资源、data.MediaItemEntity、domain.RepeatMode 与同包 QueueItemRow、QueueDragState、QueueDragCallbacks、queueDragHapticTier、QueueDragHandle、resolveQueueDropTargetIndex、QueueSheetDismissState、LocalQueueSheetDismissState、rememberQueueSheetDismissState、QueueSheetDismissThreshold、PlayerSheetHeader、PlayerSheetSectionTitle、SheetTextAction
[OUTPUT]: 导出 QUEUE_SHEET_LIST_TEST_TAG（LazyColumn 测试标签）、QueueSheetContent（紧凑队列弹层：顶部固定共享 PlayerSheetHeader 标题 + 数量副标题 + 关闭 ×，列表区容纳播放顺序/随机、撤销移除与队列条目并占据主要空间，无底部占位按钮；空队列隐藏播放顺序区并以 EmptyState 展示空态标题、引导说明与「去媒体库」主操作按钮（回调 onGoToLibrary 由宿主在退场动画后关闭面板并退出到媒体库）；横竖屏统一按标题/芯片组/摘要说明行排列；可继续滚动时内容区底部叠 32dp surface 渐隐；手动排序生效时显示「恢复自动排序」；下拉关闭与拖动排序三档触觉；拖动偏移非零时在目标槽位沿方向绘制 2dp accent 插入指示线并跟随抬升缩放宽度；当前项标「正在播放」且行尾保留禁用 ×、下一首标「即将播放」；旧参数兼容重载保留）与 internal resolveQueueUpNextIndex
[POS]: ui/player 弹层的播放队列层。根 Box 挂载 rememberQueueSheetNestedScrollConnection 与手势起点锁存 pointerInput：列表在手势起点可向前滚动时忽略下拉关闭，列表位于顶部时下拉经 QueueSheetDismissState 阻尼跟手并在松手达阈值后回调关闭（宿主经 LocalQueueSheetDismissState 注入状态，独立渲染自建）；顶部标题行经共享 PlayerSheetHeader 固定不随列表滚动（48dp 触达、20dp textTertiary 关闭 ×）；LazyColumn 经 weight(1f, fill = false) 短队列自适应、长队列滚动并声明稳定 contentType，经 focusRestorer 恢复焦点；循环模式经 selectableGroup 分组，随机播放复用 FilterToggleChip；撤销移除复用 SheetTextAction；队列条目经 QueueDragState/queueDragReorder 与 QueueDragHandle 支持长按拖动排序与三档触觉，拿起时 graphicsLayer 经 Motion.short 抬升放大（无投影）、拖起卡片改中性 surfaceSunken 抬升底而当前播放项保持 accentSoft + accent 强调（一屏仅一个强调焦点）、空队列 EmptyState 提供 AppButton Primary「去媒体库」入口，插入指示线经 QueueDragInsertionLine 绘制，松手经 QueueSheetDragEffects 以 Motion.medium 弹簧回弹；横屏限宽与侧栏由宿主 PlayerQueueSheetHost 负责；A-B 循环与媒体信息/工具位于 PlayerSettingsSheetContent；底部安全区由宿主 appSheetWindowInsets 提供。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.RepeatMode
import com.liyifan.oneframe.ui.components.AppButton
import com.liyifan.oneframe.ui.components.AppButtonVariant
import com.liyifan.oneframe.ui.components.ChoiceChip
import com.liyifan.oneframe.ui.components.EmptyState
import com.liyifan.oneframe.ui.components.FilterToggleChip
import com.liyifan.oneframe.ui.components.LocalAppHaptics
import com.liyifan.oneframe.ui.components.rememberAppWindowSize
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSize
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appColors
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.withOverlayAlpha

internal const val QUEUE_SHEET_LIST_TEST_TAG: String = "queueSheetList"

@OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)
@Composable
fun QueueSheetContent(
    items: List<MediaItemEntity>,
    currentMediaId: Long,
    repeatMode: RepeatMode,
    onRepeatModeChange: (RepeatMode) -> Unit,
    shuffleEnabled: Boolean = false,
    onShuffleToggle: () -> Unit = {},
    onSelectIndex: (Int) -> Unit,
    onRemoveIndex: (Int) -> Unit = {},
    onMoveIndex: (Int, Int) -> Unit = { _, _ -> },
    canResetQueueOrder: Boolean = false,
    onResetQueueOrder: () -> Unit = {},
    canUndoRemove: Boolean = false,
    undoRemoveTitle: String? = null,
    onUndoRemove: () -> Unit = {},
    onClose: () -> Unit = {},
    onGoToLibrary: () -> Unit = {},
) {
    val lazyListState = rememberLazyListState()
    val dragState = remember { QueueDragState() }
    val draggingItemId = dragState.draggingItemId
    QueueSheetDragEffects(
        dragState = dragState,
        lazyListState = lazyListState,
        draggingItemId = draggingItemId,
    )
    val currentItemIds by rememberUpdatedState(items.map { it.id })
    val currentOnMoveIndex by rememberUpdatedState(onMoveIndex)
    val currentHaptics = rememberUpdatedState(LocalAppHaptics.current)
    val localDismissState = rememberQueueSheetDismissState(onDismissRequest = onClose)
    val dismissState = LocalQueueSheetDismissState.current ?: localDismissState
    val dragCallbacks = remember(dragState) {
        QueueDragCallbacks(
            onMoveIndex = { fromIndex, toIndex -> currentOnMoveIndex(fromIndex, toIndex) },
            onHaptic = { event -> currentHaptics.value.perform(queueDragHapticTier(event)) },
        )
    }
    val thresholdPx = with(LocalDensity.current) { QueueSheetDismissThreshold.toPx() }
    val nestedScrollConnection = rememberQueueSheetNestedScrollConnection(
        dismissState = dismissState,
        thresholdPx = thresholdPx,
        dragState = dragState,
    )
    val currentIndex = items.indexOfFirst { it.id == currentMediaId }
    val upNextIndex = resolveQueueUpNextIndex(currentIndex, items.size, repeatMode)
    val compactLayout = rememberAppWindowSize().isLandscape
    val queueSubtitle = pluralStringResource(
        if (shuffleEnabled) {
            R.plurals.player_queue_subtitle_shuffle_format
        } else {
            R.plurals.player_queue_subtitle_format
        },
        items.size,
        items.size,
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(QUEUE_SHEET_CONTENT_TEST_TAG)
            .nestedScroll(nestedScrollConnection)
            .pointerInput(dismissState, lazyListState) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    dismissState.beginListGesture(lazyListState.canScrollBackward)
                }
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = AppSpacing.sheetHorizontal,
                    end = AppSpacing.sheetHorizontal,
                    bottom = AppSpacing.sheetBottom,
                ),
        ) {
            PlayerSheetHeader(
                title = stringResource(R.string.player_playback_queue),
                subtitle = queueSubtitle,
                onClose = { dismissState.requestDismiss() },
            )
            Spacer(Modifier.height(Spacing.s8))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(QUEUE_SHEET_LIST_TEST_TAG)
                        .focusRestorer(),
                    state = lazyListState,
                ) {
                    if (items.isNotEmpty()) {
                        item(key = "queue_mode", contentType = "queue_mode") {
                            QueueSheetModeBlock(
                                repeatMode = repeatMode,
                                shuffleEnabled = shuffleEnabled,
                                onRepeatModeChange = onRepeatModeChange,
                                onShuffleToggle = onShuffleToggle,
                            )
                        }
                    }
                    if (canUndoRemove) {
                        item(key = "queue_undo", contentType = "queue_undo") {
                            QueueSheetUndoBlock(
                                undoRemoveTitle = undoRemoveTitle,
                                onUndoRemove = onUndoRemove,
                            )
                        }
                    }
                    item(key = "queue_list_header", contentType = "queue_list_header") {
                        QueueSheetListHeader(
                            compactLayout = compactLayout,
                            canResetQueueOrder = canResetQueueOrder,
                            onResetQueueOrder = onResetQueueOrder,
                        )
                    }
                    if (items.isEmpty()) {
                        item(key = "queue_empty", contentType = "queue_empty") {
                            QueueSheetEmptyBlock(onGoToLibrary = onGoToLibrary)
                        }
                    } else {
                        itemsIndexed(
                            items,
                            key = { _, queueItem -> queueItem.id },
                            contentType = { _, _ -> "queue_item" },
                        ) { index, queueItem ->
                            val isCurrent = queueItem.id == currentMediaId
                            val isDraggingOrSettling = dragState.draggingItemId == queueItem.id
                            val isActiveDrag = isDraggingOrSettling && !dragState.isSettling
                            val liftFraction = animateFloatAsState(
                                targetValue = if (isActiveDrag) 1f else 0f,
                                animationSpec = Motion.short,
                                label = "queueDragLift",
                            )
                            val dragGestureModifier = Modifier.queueDragReorder(
                                itemId = queueItem.id,
                                dragState = dragState,
                                lazyListState = lazyListState,
                                itemIds = { currentItemIds },
                                callbacks = dragCallbacks,
                            )
                            val placementModifier = if (isDraggingOrSettling) {
                                Modifier
                            } else {
                                Modifier.animateItem(
                                    fadeInSpec = Motion.Enter.spec,
                                    fadeOutSpec = Motion.Exit.spec,
                                    placementSpec = Motion.shortSpring<IntOffset>(),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .zIndex(if (isDraggingOrSettling) 1f else 0f)
                                    .then(placementModifier),
                            ) {
                                Box(modifier = Modifier.padding(bottom = Spacing.s4)) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .graphicsLayer {
                                                translationY = if (isDraggingOrSettling) dragState.dragOffsetY else 0f
                                                val scale = 1f + (QUEUE_DRAG_LIFT_SCALE - 1f) * liftFraction.value
                                                scaleX = scale
                                                scaleY = scale
                                            },
                                    ) {
                                        QueueItemRow(
                                            title = queueItem.title,
                                            durationMs = queueItem.durationMs,
                                            isCurrent = isCurrent,
                                            isUpNext = index == upNextIndex,
                                            onClick = { onSelectIndex(index) },
                                            canRemove = items.size > 1,
                                            removeEnabled = !isCurrent,
                                            onRemove = { onRemoveIndex(index) },
                                            isDragging = isActiveDrag,
                                            dragHandle = if (items.size > 1) {
                                                {
                                                    QueueDragHandle(
                                                        title = queueItem.title,
                                                        index = index,
                                                        itemCount = items.size,
                                                        onMoveIndex = onMoveIndex,
                                                        gestureModifier = dragGestureModifier,
                                                    )
                                                }
                                            } else {
                                                null
                                            },
                                        )
                                    }
                                }
                                QueueDragInsertionLine(
                                    visible = isActiveDrag && dragState.dragOffsetY != 0f,
                                    draggingDown = dragState.isDraggingDown,
                                    liftFraction = { liftFraction.value },
                                )
                            }
                        }
                    }
                }
                QueueSheetScrollHintFade(visible = lazyListState.canScrollForward)
            }
        }
    }
}

/**
 * 旧版媒体工具/A-B 参数兼容重载：仅当调用方显式传入已移除的 onStepFrame 与 onSetA 时匹配，
 * 避免遗留测试源码直接编译失败；新代码统一使用主重载与 PlayerSettingsSheetContent。
 */
@Deprecated("旧媒体工具参数已移除，请改用 PlayerSettingsSheetContent")
@Composable
fun QueueSheetContent(
    items: List<MediaItemEntity>,
    currentMediaId: Long,
    repeatMode: RepeatMode,
    onRepeatModeChange: (RepeatMode) -> Unit,
    onSelectIndex: (Int) -> Unit,
    onStepFrame: ((Int) -> Unit)?,
    onSetA: (() -> Unit)?,
    onSetB: (() -> Unit)? = null,
    onRemoveIndex: (Int) -> Unit = {},
    canUndoRemove: Boolean = false,
    undoRemoveTitle: String? = null,
    onUndoRemove: () -> Unit = {},
    onGoToLibrary: () -> Unit = {},
) {
    QueueSheetContent(
        items = items,
        currentMediaId = currentMediaId,
        repeatMode = repeatMode,
        onRepeatModeChange = onRepeatModeChange,
        onSelectIndex = onSelectIndex,
        onRemoveIndex = onRemoveIndex,
        canUndoRemove = canUndoRemove,
        undoRemoveTitle = undoRemoveTitle,
        onUndoRemove = onUndoRemove,
        onGoToLibrary = onGoToLibrary,
    )
}

/** 计算队列中当前项之后的下一首下标；单项、当前项缺失、单曲循环或顺序播放末尾返回 -1。 */
internal fun resolveQueueUpNextIndex(
    currentIndex: Int,
    itemCount: Int,
    repeatMode: RepeatMode,
): Int = when {
    currentIndex < 0 || itemCount <= 1 || repeatMode == RepeatMode.ONE -> -1
    currentIndex + 1 < itemCount -> currentIndex + 1
    repeatMode == RepeatMode.ALL -> 0
    else -> -1
}

@Composable
private fun BoxScope.QueueSheetScrollHintFade(visible: Boolean) {
    if (!visible) return
    Box(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .height(AppSize.ScrollHintFadeHeight)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        appDesignPalette.surface.withOverlayAlpha(0f),
                        appDesignPalette.surface,
                    ),
                ),
            ),
    )
}

@Composable
private fun BoxScope.QueueDragInsertionLine(
    visible: Boolean,
    draggingDown: Boolean,
    liftFraction: () -> Float,
) {
    if (!visible) return
    Box(
        modifier = Modifier
            .align(if (draggingDown) Alignment.BottomCenter else Alignment.TopCenter)
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = 1f + (QUEUE_DRAG_LIFT_SCALE - 1f) * liftFraction()
            }
            .height(AppComponentTokens.SelectionBorderWidth)
            .clip(AppRadii.pill)
            .background(appDesignPalette.accent),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QueueSheetModeBlock(
    repeatMode: RepeatMode,
    shuffleEnabled: Boolean,
    onRepeatModeChange: (RepeatMode) -> Unit,
    onShuffleToggle: () -> Unit,
) {
    val modeHint = stringResource(
        when (repeatMode) {
            RepeatMode.OFF -> R.string.player_queue_mode_off_hint
            RepeatMode.ALL -> R.string.player_queue_mode_all_hint
            RepeatMode.ONE -> R.string.player_queue_mode_one_hint
        },
    )
    val shuffleSummary = stringResource(
        if (shuffleEnabled) {
            R.string.player_queue_shuffle_summary_on
        } else {
            R.string.player_queue_shuffle_summary_off
        },
    )
    val summaryText = stringResource(
        R.string.player_queue_mode_summary_format,
        modeHint,
        shuffleSummary,
    )
    Column {
        PlayerSheetSectionTitle(text = stringResource(R.string.player_queue_section_mode))
        Spacer(Modifier.height(Spacing.s8))
        ModeChips(
            repeatMode = repeatMode,
            shuffleEnabled = shuffleEnabled,
            onRepeatModeChange = onRepeatModeChange,
            onShuffleToggle = onShuffleToggle,
        )
        Spacer(Modifier.height(Spacing.s8))
        Text(
            text = summaryText,
            style = MaterialTheme.typography.bodySmall,
            color = appColors.textTertiary,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModeChips(
    repeatMode: RepeatMode,
    shuffleEnabled: Boolean,
    onRepeatModeChange: (RepeatMode) -> Unit,
    onShuffleToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shuffleLabel = stringResource(R.string.player_shuffle)
    FlowRow(
        modifier = modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
    ) {
        RepeatMode.entries.forEach { mode ->
            ChoiceChip(
                text = stringResource(
                    when (mode) {
                        RepeatMode.OFF -> R.string.player_repeat_off
                        RepeatMode.ALL -> R.string.player_repeat_all
                        RepeatMode.ONE -> R.string.player_repeat_one
                    },
                ),
                selected = mode == repeatMode,
                onClick = { onRepeatModeChange(mode) },
            )
        }
        FilterToggleChip(
            text = shuffleLabel,
            checked = shuffleEnabled,
            onCheckedChange = { onShuffleToggle() },
        )
    }
}

@Composable
private fun QueueSheetUndoBlock(
    undoRemoveTitle: String?,
    onUndoRemove: () -> Unit,
) {
    val undoLabel = if (undoRemoveTitle.isNullOrBlank()) {
        stringResource(R.string.player_queue_undo_remove)
    } else {
        stringResource(R.string.player_queue_undo_remove_format, undoRemoveTitle)
    }
    val undoStateLabel = stringResource(R.string.player_queue_undo_remove_state)
    Column {
        Spacer(Modifier.height(Spacing.s8))
        SheetTextAction(
            text = undoLabel,
            enabled = true,
            onClick = onUndoRemove,
            modifier = Modifier.semantics { stateDescription = undoStateLabel },
            leadingIcon = AppIcons.Undo,
        )
    }
}

@Composable
private fun QueueSheetEmptyBlock(onGoToLibrary: () -> Unit) {
    EmptyState(
        icon = AppIcons.QueueMusic,
        title = stringResource(R.string.player_queue_empty),
        description = stringResource(R.string.player_queue_empty_description),
        modifier = Modifier.padding(vertical = Spacing.s8),
        action = {
            AppButton(
                text = stringResource(R.string.player_queue_empty_go_library),
                onClick = onGoToLibrary,
                variant = AppButtonVariant.Primary,
            )
        },
    )
}

/** 队列列表分区标题行：手动排序生效时在右侧显示显式「恢复自动排序」文字按钮。 */
@Composable
internal fun QueueSheetListHeader(
    compactLayout: Boolean,
    canResetQueueOrder: Boolean,
    onResetQueueOrder: () -> Unit,
) {
    Column {
        Spacer(Modifier.height(if (compactLayout) Spacing.s8 else AppSpacing.blockGap))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlayerSheetSectionTitle(
                text = stringResource(R.string.player_queue_section_list),
                modifier = Modifier.weight(1f),
            )
            if (canResetQueueOrder) {
                val restoreStateLabel = stringResource(R.string.player_queue_restore_auto_order_state)
                SheetTextAction(
                    text = stringResource(R.string.player_queue_restore_auto_order),
                    enabled = true,
                    onClick = onResetQueueOrder,
                    modifier = Modifier.semantics { stateDescription = restoreStateLabel },
                )
            }
        }
        Spacer(Modifier.height(Spacing.s8))
    }
}
