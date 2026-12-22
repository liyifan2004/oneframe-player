/*
[INPUT]: 依赖 Compose Material3（MaterialTheme、Text）、foundation（Box、Column、FlowRow、LazyColumn、itemsIndexed、rememberLazyListState、selectableGroup、padding、graphicsLayer、zIndex）、runtime（getValue、remember、rememberUpdatedState）、ui（ExperimentalComposeUiApi、Modifier、focusRestorer、res.stringResource/pluralStringResource、semantics heading/semantics/stateDescription）、图标 AppIcons.Undo、ui.components（ChoiceChip、FilterToggleChip）、ui.theme（AppSpacing、Spacing、appColors）、R.string.player_queue_*、player_repeat_* 与 player_action_done 资源、data.MediaItemEntity、domain.RepeatMode 与同包 QueueItemRow、QueueDragState、queueDragReorder、QueueDragHandle、resolveQueueDropTargetIndex、PlayerSheetSectionTitle、SheetTextAction
[OUTPUT]: 导出 QueueSheetContent（单一 LazyColumn 承载标题、播放顺序、随机播放、撤销移除、队列表头与队列条目，底部固定「完成」关闭动作；队列条目支持行首拖动排序手柄与 TalkBack 上移/下移自定义动作，当前项标「正在播放」、下一首标「即将播放」；旧媒体/A-B 参数已移除，仅保留一个必需旧参数的 @Deprecated 编译兼容重载）与 internal resolveQueueUpNextIndex
[POS]: ui/player 弹层的播放队列层。整层为单一 LazyColumn（头部区块与队列 items 同列滚动，不经 verticalScroll 嵌套 LazyColumn 或 300dp 限高，并经 focusRestorer 在删除聚焦行后恢复焦点；每个 item 与 itemsIndexed 均声明稳定 contentType 以复用组合），弹层高度由内容与 ModalBottomSheet 自适应；标题与分区标题带 heading 语义且分区标题复用共享 PlayerSheetSectionTitle，循环模式经 selectableGroup 分组，随机播放直接复用 ui.components.FilterToggleChip（toggleable Role.Switch、与 ChoiceChip 同视觉/48dp 触达/焦点环，开关语义自带状态，不叠加重复 stateDescription）；队列副标题数量经 plurals 资源，播放顺序与随机摘要经 player_queue_mode_summary_format 资源模板拼接；撤销移除复用 SheetTextAction（AppTextButton）并仅补充 stateDescription 避免重复朗读；队列条目经 QueueDragState/queueDragReorder 与 QueueDragHandle 支持长按拖动排序并回调 onMoveIndex；A-B 循环与媒体信息/工具位于 PlayerSettingsSheetContent。底部安全区由宿主 appSheetWindowInsets 提供，内容不叠加 navigationBarsPadding。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.zIndex
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.RepeatMode
import com.liyifan.oneframe.ui.components.ChoiceChip
import com.liyifan.oneframe.ui.components.FilterToggleChip
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appColors

@OptIn(ExperimentalComposeUiApi::class)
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
    canUndoRemove: Boolean = false,
    undoRemoveTitle: String? = null,
    onUndoRemove: () -> Unit = {},
    onClose: () -> Unit = {},
) {
    val lazyListState = rememberLazyListState()
    val dragState = remember { QueueDragState() }
    val currentItemIds by rememberUpdatedState(items.map { it.id })
    val currentOnMoveIndex by rememberUpdatedState(onMoveIndex)
    val currentIndex = items.indexOfFirst { it.id == currentMediaId }
    val upNextIndex = resolveQueueUpNextIndex(currentIndex, items.size, repeatMode)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = AppSpacing.sheetHorizontal,
                end = AppSpacing.sheetHorizontal,
                bottom = AppSpacing.sheetBottom,
            ),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .focusRestorer(),
            state = lazyListState,
            contentPadding = PaddingValues(top = Spacing.s4),
        ) {
            item(key = "queue_header", contentType = "queue_header") {
                QueueSheetHeaderBlock(itemCount = items.size, shuffleEnabled = shuffleEnabled)
            }
            item(key = "queue_mode", contentType = "queue_mode") {
                QueueSheetModeBlock(
                    repeatMode = repeatMode,
                    shuffleEnabled = shuffleEnabled,
                    onRepeatModeChange = onRepeatModeChange,
                    onShuffleToggle = onShuffleToggle,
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
                Column {
                    Spacer(Modifier.height(AppSpacing.sectionGap))
                    PlayerSheetSectionTitle(text = stringResource(R.string.player_queue_section_list))
                    Spacer(Modifier.height(Spacing.s8))
                }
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
                    val isDragging = dragState.draggingItemId == queueItem.id
                    val dragGestureModifier = Modifier.queueDragReorder(
                        itemId = queueItem.id,
                        dragState = dragState,
                        lazyListState = lazyListState,
                        itemIds = { currentItemIds },
                        onMoveIndex = { fromIndex, toIndex ->
                            currentOnMoveIndex(fromIndex, toIndex)
                        },
                    )
                    Box(
                        modifier = Modifier
                            .padding(bottom = Spacing.s4)
                            .zIndex(if (isDragging) 1f else 0f)
                            .graphicsLayer {
                                translationY = if (dragState.draggingItemId == queueItem.id) dragState.dragOffsetY else 0f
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
        Spacer(Modifier.height(Spacing.s8))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            SheetTextAction(
                text = stringResource(R.string.player_action_done),
                enabled = true,
                onClick = onClose,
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
private fun QueueSheetHeaderBlock(
    itemCount: Int,
    shuffleEnabled: Boolean,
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
    Column {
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
) {
    val shuffleLabel = stringResource(R.string.player_shuffle)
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
        Spacer(Modifier.height(AppSpacing.sectionGap))
        PlayerSheetSectionTitle(text = stringResource(R.string.player_queue_section_mode))
        Spacer(Modifier.height(Spacing.s8))
        FlowRow(
            modifier = Modifier.selectableGroup(),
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
        }
        Spacer(Modifier.height(AppSpacing.controlGap))
        FilterToggleChip(
            text = shuffleLabel,
            checked = shuffleEnabled,
            onCheckedChange = { onShuffleToggle() },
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
    )
}

private fun repeatModeLabelRes(mode: RepeatMode): Int = when (mode) {
    RepeatMode.OFF -> R.string.player_repeat_off
    RepeatMode.ALL -> R.string.player_repeat_all
    RepeatMode.ONE -> R.string.player_repeat_one
}
