/*
[INPUT]: 依赖 Compose foundation（gestures.awaitEachGesture/awaitFirstDown、layout（Box、Column、FlowRow、PaddingValues、Row、Spacer、fillMaxWidth、height、padding、size、weight）、lazy（LazyColumn、itemsIndexed、rememberLazyListState）、selection.selectableGroup）、Material3（Icon、MaterialTheme、Text）、runtime（getValue、remember、rememberUpdatedState）、ui（ExperimentalComposeUiApi、Modifier、focus.focusRestorer、geometry.Offset、graphics.graphicsLayer、hapticfeedback 经 LocalAppHaptics、input.pointer.PointerEventPass/pointerInput、input.nestedscroll（NestedScrollConnection、NestedScrollSource、nestedScroll）、platform.LocalDensity/testTag、res.pluralStringResource/stringResource、semantics heading/semantics/contentDescription、unit.Velocity、zIndex）、图标 AppIcons.Close/Undo、ui.components（AppFocusIconButton、ChoiceChip、FilterToggleChip、HapticTier、LocalAppHaptics）、ui.theme（AppComponentTokens、AppIconSize、AppSpacing、Spacing、appColors）、R.string.player_* 与 player_repeat_* 资源、data.MediaItemEntity、domain.RepeatMode 与同包 QueueItemRow、QueueDragState、QueueDragCallbacks、queueDragHapticTier、QueueDragHandle、resolveQueueDropTargetIndex、QueueSheetDismissState、LocalQueueSheetDismissState、rememberQueueSheetDismissState、QueueSheetDismissThreshold、PlayerSheetSectionTitle、SheetTextAction
[OUTPUT]: 导出 QueueSheetContent（紧凑队列弹层：顶部固定标题行与右上角克制关闭图标，列表区容纳播放顺序/随机播放、撤销移除与队列条目并占据主要空间，无底部占位按钮；手动排序生效时列表分区标题行右侧显示「恢复自动排序」文字按钮；列表手势在手势起点位于顶部时下拉经阻尼关闭，已滚动时下拉不关闭，拖动排序期间忽略下拉关闭；条目支持行首拖动手柄排序并带拿起/越过/落下三档触觉，拿起时条目经弹簧抬升放大并高亮底色，被越过条目经 animateItem 平滑让位，松手后回弹落位；当前项标「正在播放」、下一首标「即将播放」；旧媒体/A-B 参数已移除，仅保留一个必需旧参数的 @Deprecated 编译兼容重载）与 internal resolveQueueUpNextIndex
[POS]: ui/player 弹层的播放队列层。根 Box 挂载 rememberQueueSheetNestedScrollConnection 与手势起点锁存 pointerInput：列表在手势起点可向前滚动时忽略下拉关闭，列表位于顶部时下拉经 QueueSheetDismissState 阻尼跟手并在松手达阈值后回调关闭（宿主经 LocalQueueSheetDismissState 注入状态，独立渲染自建）；顶部标题行固定不随列表滚动，关闭按钮复用 AppFocusIconButton（48dp 触达、20dp textTertiary 图标、带说明与可访问名称）；LazyColumn 经 weight(1f, fill = false) 短队列自适应、长队列滚动，每个 item 与 itemsIndexed 声明稳定 contentType，并经 focusRestorer 在删除聚焦行后恢复焦点；标题/分区带 heading 语义且分区标题复用共享 PlayerSheetSectionTitle，循环模式经 selectableGroup 分组，随机播放复用 ui.components.FilterToggleChip 与模式芯片同排；撤销移除复用 SheetTextAction 并仅补充 stateDescription；队列副标题数量经 plurals 资源，播放顺序与随机摘要经 player_queue_mode_summary_format 模板拼接；队列条目经 QueueDragState/queueDragReorder 与 QueueDragHandle 支持长按拖动排序，GraphicLayer 抬升缩放与阴影经 Motion.short 动画、松手经 QueueSheetDragEffects 以 Motion.medium 弹簧回弹，触觉经 LocalAppHaptics 按 queueDragHapticTier 分档；列表分区标题行由 QueueSheetListHeader 渲染并可显示恢复自动排序入口；A-B 循环与媒体信息/工具位于 PlayerSettingsSheetContent。底部安全区由宿主 PlayerQueueSheetHost 的 appSheetWindowInsets 提供，内容不叠加 navigationBarsPadding；横屏（rememberAppWindowSize().isLandscape）把播放顺序标题与模式芯片合并一行并省略摘要行，为列表让出高度。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.RepeatMode
import com.liyifan.oneframe.ui.components.AppFocusIconButton
import com.liyifan.oneframe.ui.components.ChoiceChip
import com.liyifan.oneframe.ui.components.FilterToggleChip
import com.liyifan.oneframe.ui.components.LocalAppHaptics
import com.liyifan.oneframe.ui.components.rememberAppWindowSize
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appColors
import com.liyifan.oneframe.ui.theme.appDesignPalette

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
) {
    val lazyListState = rememberLazyListState()
    val dragState = remember { QueueDragState() }
    val rowShape = MaterialTheme.shapes.extraSmall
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
            QueueSheetHeaderRow(
                itemCount = items.size,
                shuffleEnabled = shuffleEnabled,
                onClose = { dismissState.requestDismiss() },
            )
            Spacer(Modifier.height(if (compactLayout) Spacing.s4 else Spacing.s8))
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .focusRestorer(),
                state = lazyListState,
            ) {
                item(key = "queue_mode", contentType = "queue_mode") {
                    QueueSheetModeBlock(
                        repeatMode = repeatMode,
                        shuffleEnabled = shuffleEnabled,
                        onRepeatModeChange = onRepeatModeChange,
                        onShuffleToggle = onShuffleToggle,
                        compact = compactLayout,
                    )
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
                        QueueSheetEmptyBlock()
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
                        val liftElevation = animateDpAsState(
                            targetValue = if (isActiveDrag) {
                                AppComponentTokens.DragShadowElevation
                            } else {
                                AppComponentTokens.NoElevation
                            },
                            animationSpec = Motion.shortSpring(),
                            label = "queueDragElevation",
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
                                .then(placementModifier)
                                .padding(bottom = Spacing.s4),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        translationY = if (isDraggingOrSettling) dragState.dragOffsetY else 0f
                                        val scale = 1f + (QUEUE_DRAG_LIFT_SCALE - 1f) * liftFraction.value
                                        scaleX = scale
                                        scaleY = scale
                                        shadowElevation = liftElevation.value.toPx()
                                        shape = rowShape
                                        clip = false
                                    },
                            ) {
                                QueueItemRow(
                                    title = queueItem.title,
                                    durationMs = queueItem.durationMs,
                                    isCurrent = isCurrent,
                                    isUpNext = index == upNextIndex,
                                    onClick = { onSelectIndex(index) },
                                    canRemove = items.size > 1 && !isCurrent,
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
                    }
                }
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
private fun QueueSheetHeaderRow(
    itemCount: Int,
    shuffleEnabled: Boolean,
    onClose: () -> Unit,
) {
    val closeLabel = stringResource(R.string.components_dismiss)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.s4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QueueSheetHeaderBlock(
            itemCount = itemCount,
            shuffleEnabled = shuffleEnabled,
            modifier = Modifier.weight(1f),
        )
        AppFocusIconButton(
            onClick = onClose,
            modifier = Modifier.semantics { contentDescription = closeLabel },
            focusCornerRadius = AppComponentTokens.IconButtonCornerRadius,
            tooltip = closeLabel,
        ) {
            Icon(
                imageVector = AppIcons.Close,
                contentDescription = null,
                tint = appDesignPalette.textTertiary,
                modifier = Modifier.size(AppIconSize.s20),
            )
        }
    }
}

@Composable
private fun QueueSheetHeaderBlock(
    itemCount: Int,
    shuffleEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val queueSubtitle = pluralStringResource(
        if (shuffleEnabled) {
            R.plurals.player_queue_subtitle_shuffle_format
        } else {
            R.plurals.player_queue_subtitle_format
        },
        itemCount,
        itemCount,
    )
    Column(modifier = modifier) {
        Text(
            text = stringResource(R.string.player_playback_queue),
            style = MaterialTheme.typography.titleLarge,
            color = appColors.textPrimary,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(AppSpacing.tightGap))
        Text(
            text = queueSubtitle,
            style = MaterialTheme.typography.bodySmall,
            color = appColors.textTertiary,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QueueSheetModeBlock(
    repeatMode: RepeatMode,
    shuffleEnabled: Boolean,
    onRepeatModeChange: (RepeatMode) -> Unit,
    onShuffleToggle: () -> Unit,
    compact: Boolean,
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
    Column {
        if (compact) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PlayerSheetSectionTitle(text = stringResource(R.string.player_queue_section_mode))
                Spacer(Modifier.width(Spacing.s12))
                ModeChips(
                    repeatMode = repeatMode,
                    shuffleEnabled = shuffleEnabled,
                    onRepeatModeChange = onRepeatModeChange,
                    onShuffleToggle = onShuffleToggle,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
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
                text = stringResource(
                    R.string.player_queue_mode_summary_format,
                    modeHint,
                    shuffleSummary,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = appColors.textTertiary,
            )
        }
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
                text = stringResource(repeatModeLabelRes(mode)),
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
private fun QueueSheetEmptyBlock() {
    Text(
        text = stringResource(R.string.player_queue_empty),
        style = MaterialTheme.typography.bodySmall,
        color = appColors.textTertiary,
        modifier = Modifier.padding(vertical = Spacing.s8),
    )
}

private fun repeatModeLabelRes(mode: RepeatMode): Int = when (mode) {
    RepeatMode.OFF -> R.string.player_repeat_off
    RepeatMode.ALL -> R.string.player_repeat_all
    RepeatMode.ONE -> R.string.player_repeat_one
}
