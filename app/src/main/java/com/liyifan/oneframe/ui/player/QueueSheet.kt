/*
[INPUT]: 依赖 Compose foundation（background、gestures.awaitEachGesture/awaitFirstDown、layout Box/BoxScope/Column/FlowRow/PaddingValues/Row/Spacer/fillMaxWidth/height/padding/size/width/weight、lazy LazyColumn/itemsIndexed/rememberLazyListState、selection.selectableGroup）、Material3（Icon、Text）、runtime（getValue、mutableStateOf、remember、rememberSaveable、rememberUpdatedState、setValue）、ui（Alignment、ExperimentalComposeUiApi、Modifier、draw.clip、focus.focusRestorer、geometry.Offset、graphics.Brush/graphicsLayer、hapticfeedback 经 LocalAppHaptics、input.pointer.PointerEventPass/pointerInput、input.nestedscroll（NestedScrollConnection、NestedScrollSource、nestedScroll）、platform.LocalDensity/testTag、res.pluralStringResource/stringResource、semantics contentDescription/heading/semantics/stateDescription、text.style.TextOverflow、unit.IntOffset、unit.Velocity、zIndex）、图标 AppIcons（Close/Undo）、ui.components（AppButton、AppButtonVariant、AppConfirmSheet、AppConfirmSheetOptions、AppConfirmSheetTexts、AppFocusIconButton、ChoiceChip、FilterToggleChip、HapticTier、LocalAppHaptics、rememberAppWindowSize）、ui.theme（AppComponentTokens、AppIconSize、AppRadii、AppSize、AppSpacing、AppTextStyles、Motion、Spacing、appColors、appDesignPalette、withOverlayAlpha）、R.string.player_* 与 player_repeat_* 资源（含 player_queue_total_duration_* 系列）、data.MediaItemEntity、domain（QueueDurationPolicy、RepeatMode）与同包 QueueItemRow、QueueDragState、QueueDragCallbacks、queueDragHapticTier、QueueDragHandle、resolveQueueDropTargetIndex、QueueSheetDismissState、LocalQueueSheetDismissState、rememberQueueSheetDismissState、QueueSheetDismissThreshold、PlayerSheetHeader、PlayerSheetCompactHeader、PlayerSheetSectionTitle、SheetTextAction、QueueSheetDraggableItem、QueueSheetDragRenderState、QueueSheetItemPresentation、QueueSheetItemQueueActions、QueueSheetModeBlock、QueueSheetUndoBlock、QueueSheetEmptyBlock、QueueSheetListHeader、QueueSheetClearQueueConfirm
[OUTPUT]: 导出 QUEUE_SHEET_LIST_TEST_TAG（LazyColumn 测试标签）、QueueSheetContent（紧凑队列弹层：竖屏顶部固定共享 PlayerSheetHeader 标题 + 数量副标题 + 关闭 ×，标题行行尾显示当前队列全部条目总时长的「总时长 X 小时 Y 分 / 总时长 Y 分 Z 秒」、说明行行尾在存在未知时长条目时显示「另有 N 项时长未知」，空队列两者均不显示且不新增行、头部高度不变；横屏改用 PlayerSheetCompactHeader 等高于单行头部的标题行 + 说明行紧凑头部并收起摘要行；模式区压缩为单行「播放顺序」标签 + 本地化模式摘要与一行循环/随机芯片；列表头右侧同时承载「恢复自动排序」与多条目时的 AppButton Neutral「清空队列」入口，点击后经破坏性 AppConfirmSheet 二次确认回调 onClearQueue；空队列隐藏播放顺序区并以 EmptyState 展示空态标题、引导说明与「去媒体库」主操作按钮（回调 onGoToLibrary 由宿主在退场动画后关闭面板并退出到媒体库）；可继续滚动时内容区底部叠 32dp surface 渐隐；下拉关闭与拖动排序三档触觉；拖动偏移非零时在目标槽位沿方向绘制 2dp accent 插入指示线并跟随抬升缩放宽度；当前项标「正在播放」且行尾保留禁用 ×、下一首标「即将播放」；旧参数兼容重载保留）与 internal resolveQueueUpNextIndex
[POS]: ui/player 弹层的播放队列层。根 Box 挂载 rememberQueueSheetNestedScrollConnection 与手势起点锁存 pointerInput：列表在手势起点可向前滚动时忽略下拉关闭，列表位于顶部时下拉经 QueueSheetDismissState 阻尼跟手并在松手达阈值后回调关闭（宿主经 LocalQueueSheetDismissState 注入状态，独立渲染自建）；队列总时长由 QueueDurationPolicy.summarize 对全部 items 的 durationMs 求和并统计未知数量（remember(items) 随队列增删即时刷新），经顶部标题行与说明行行尾插槽呈现在现有信息行内；顶部标题行竖屏经共享 PlayerSheetHeader、横屏经 PlayerSheetCompactHeader 固定不随列表滚动（48dp 触达、20dp textTertiary 关闭 ×）；顶部模式区竖屏合并为单行模式摘要 + 芯片行、横屏仅保留芯片行，移除堆叠分区标题与说明段；列表头右侧按需显示恢复自动排序与清空队列（清空先弹破坏性确认弹层，确认仅移除当前播放外条目）；LazyColumn 经 weight(1f, fill = false) 短队列自适应、长队列滚动并声明稳定 contentType，经 focusRestorer 恢复焦点；循环模式经 selectableGroup 分组，随机播放复用 FilterToggleChip；撤销移除复用 SheetTextAction；队列条目经 QueueDragState/queueDragReorder 与 QueueDragHandle 支持长按拖动排序与三档触觉，拿起时 graphicsLayer 经 Motion.short 抬升放大（无投影）、拖起卡片改中性 surfaceSunken 抬升底而当前播放项保持 accentSoft + accent 强调（一屏仅一个强调焦点）、空队列 EmptyState 提供 AppButton Primary「去媒体库」入口，插入指示线经 QueueDragInsertionLine 绘制，松手经 QueueSheetDragEffects 以 Motion.medium 弹簧回弹；横屏限宽与侧栏由宿主 PlayerQueueSheetHost 负责；A-B 循环与媒体信息/工具位于 PlayerSettingsSheetContent；底部安全区由宿主 appSheetWindowInsets 提供。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.QueueDurationPolicy
import com.liyifan.oneframe.domain.RepeatMode
import com.liyifan.oneframe.ui.components.AppButton
import com.liyifan.oneframe.ui.components.AppButtonVariant
import com.liyifan.oneframe.ui.components.ChoiceChip
import com.liyifan.oneframe.ui.components.FilterToggleChip
import com.liyifan.oneframe.ui.components.LocalAppHaptics
import com.liyifan.oneframe.ui.components.rememberAppWindowSize
import com.liyifan.oneframe.ui.theme.AppSize
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.withOverlayAlpha

internal const val QUEUE_SHEET_LIST_TEST_TAG: String = "queueSheetList"
internal const val QUEUE_SHEET_HEADER_TEST_TAG: String = "queueSheetHeader"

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
    onClearQueue: () -> Unit = {},
) {
    var showClearConfirm by rememberSaveable { mutableStateOf(false) }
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
    val durationRowTrailing = queueDurationRowTrailing(items)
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
            val queueTitle = stringResource(R.string.player_playback_queue)
            if (compactLayout) {
                PlayerSheetCompactHeader(
                    title = queueTitle,
                    subtitle = queueSubtitle,
                    onClose = { dismissState.requestDismiss() },
                    modifier = Modifier.testTag(QUEUE_SHEET_HEADER_TEST_TAG),
                    rowTrailing = durationRowTrailing,
                )
            } else {
                PlayerSheetHeader(
                    title = queueTitle,
                    subtitle = queueSubtitle,
                    onClose = { dismissState.requestDismiss() },
                    modifier = Modifier.testTag(QUEUE_SHEET_HEADER_TEST_TAG),
                    slots = PlayerSheetHeaderSlots(row = durationRowTrailing),
                )
            }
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
                                compactLayout = compactLayout,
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
                            canClearQueue = items.size > 1,
                            onClearQueue = { showClearConfirm = true },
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
                            QueueSheetDraggableItem(
                                index = index,
                                item = queueItem,
                                drag = QueueSheetDragRenderState(
                                    dragState = dragState,
                                    lazyListState = lazyListState,
                                    callbacks = dragCallbacks,
                                    itemIds = { currentItemIds },
                                ),
                                presentation = QueueSheetItemPresentation(
                                    currentMediaId = currentMediaId,
                                    itemCount = items.size,
                                    upNextIndex = upNextIndex,
                                    onSelectIndex = onSelectIndex,
                                ),
                                queueActions = QueueSheetItemQueueActions(
                                    onRemoveIndex = onRemoveIndex,
                                    onMoveIndex = onMoveIndex,
                                ),
                            )
                        }
                    }
                }
                QueueSheetScrollHintFade(visible = lazyListState.canScrollForward)
            }
        }
        if (showClearConfirm) {
            QueueSheetClearQueueConfirm(
                removableCount = (items.size - 1).coerceAtLeast(0),
                onConfirm = {
                    showClearConfirm = false
                    onClearQueue()
                },
                onDismiss = { showClearConfirm = false },
            )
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
private fun queueDurationRowTrailing(items: List<MediaItemEntity>): PlayerSheetRowTrailing? {
    val summary = remember(items) {
        QueueDurationPolicy.summarize(items.map { item -> item.durationMs })
    }
    if (!summary.hasItems) return null
    val totalLabel = if (summary.showsHours) {
        stringResource(
            R.string.player_queue_total_duration_hours_format,
            summary.hours,
            summary.minutes,
        )
    } else {
        stringResource(
            R.string.player_queue_total_duration_minutes_format,
            summary.minutes,
            summary.seconds,
        )
    }
    val unknownLabel = if (summary.unknownCount > 0) {
        pluralStringResource(
            R.plurals.player_queue_total_duration_unknown_format,
            summary.unknownCount,
            summary.unknownCount,
        )
    } else {
        null
    }
    return PlayerSheetRowTrailing(
        title = {
            Text(
                text = totalLabel,
                style = AppTextStyles.label,
                color = appDesignPalette.textSecondary,
                maxLines = 1,
            )
        },
        subtitle = if (unknownLabel != null) {
            {
                Text(
                    text = unknownLabel,
                    style = AppTextStyles.caption,
                    color = appDesignPalette.textTertiary,
                    maxLines = 1,
                )
            }
        } else {
            null
        },
    )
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QueueSheetModeBlock(
    compactLayout: Boolean,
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
        Spacer(Modifier.height(if (compactLayout) Spacing.s4 else Spacing.s8))
        if (!compactLayout) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlayerSheetSectionTitle(
                    text = stringResource(R.string.player_queue_section_mode),
                    style = AppTextStyles.label,
                    color = appDesignPalette.textSecondary,
                )
                Spacer(Modifier.width(Spacing.s8))
                Text(
                    text = summaryText,
                    style = AppTextStyles.caption,
                    color = appDesignPalette.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(Spacing.s4))
        }
        ModeChips(
            repeatMode = repeatMode,
            shuffleEnabled = shuffleEnabled,
            onRepeatModeChange = onRepeatModeChange,
            onShuffleToggle = onShuffleToggle,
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

/** 队列列表分区标题行：紧凑间距；手动排序生效时显示「恢复自动排序」，多条目时显示「清空队列」中性文字入口。 */
@Composable
internal fun QueueSheetListHeader(
    compactLayout: Boolean,
    canResetQueueOrder: Boolean,
    onResetQueueOrder: () -> Unit,
    canClearQueue: Boolean = false,
    onClearQueue: () -> Unit = {},
) {
    Column {
        Spacer(Modifier.height(if (compactLayout) Spacing.s4 else Spacing.s8))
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
            if (canClearQueue) {
                AppButton(
                    text = stringResource(R.string.player_queue_clear_action),
                    onClick = onClearQueue,
                    variant = AppButtonVariant.Neutral,
                )
            }
        }
        Spacer(Modifier.height(Spacing.s4))
    }
}
