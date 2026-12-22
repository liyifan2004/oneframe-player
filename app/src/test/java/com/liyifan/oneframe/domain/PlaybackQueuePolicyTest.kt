/*
[INPUT]: 依赖 JUnit 4 与同主源码包 domain.PlaybackQueuePolicy、domain.RepeatMode、domain.QueueRemovalResult、domain.QueueRemovalRejection、domain.QueueRestoreResult、domain.QueueRestoreRejection、domain.QueueMoveResult、domain.QueueMoveRejection、domain.PlaybackShufflePolicy
[OUTPUT]: 导出 PlaybackQueuePolicyTest（手动/自动下一首、上一首、循环模式、越界与中文标签，resolveEndAction 播完自动下一集开关在 OFF/ALL/ONE、单条目与越界下的动作判定，removeQueueItem/canRemoveQueueItem 移除条目边界与随机播放移除后 originalIndexOf 一致性，restoreQueueItem 撤销恢复插入位置夹取与当前下标调整，moveQueueItem 拖动排序下标移动与当前条目下标重算，共 39 个用例）
[POS]: domain 层的单元测试。锁定播放队列在 OFF/ALL/ONE 三种循环模式下手动与自动切换的目标索引、播完结束动作、移除与恢复条目后的 currentIndex 调整与随机播放原始队列定位行为。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

import com.liyifan.oneframe.testing.DomainStringsTestRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class PlaybackQueuePolicyTest {
    @get:Rule
    val domainStringsRule = DomainStringsTestRule()

    @Test
    fun next_userInitiated_advancesToFollowingItem() {
        assertEquals(2, PlaybackQueuePolicy.resolveNextIndex(1, 4, RepeatMode.OFF, userInitiated = true))
        assertEquals(2, PlaybackQueuePolicy.resolveNextIndex(1, 4, RepeatMode.ALL, userInitiated = true))
        assertEquals(2, PlaybackQueuePolicy.resolveNextIndex(1, 4, RepeatMode.ONE, userInitiated = true))
    }

    @Test
    fun next_userInitiated_atLastItem_onlyAllWrapsToStart() {
        assertNull(PlaybackQueuePolicy.resolveNextIndex(2, 3, RepeatMode.OFF, userInitiated = true))
        assertNull(PlaybackQueuePolicy.resolveNextIndex(2, 3, RepeatMode.ONE, userInitiated = true))
        assertEquals(0, PlaybackQueuePolicy.resolveNextIndex(2, 3, RepeatMode.ALL, userInitiated = true))
    }

    @Test
    fun next_userInitiated_singleItem_wrapsOnlyInAll() {
        assertNull(PlaybackQueuePolicy.resolveNextIndex(0, 1, RepeatMode.OFF, userInitiated = true))
        assertNull(PlaybackQueuePolicy.resolveNextIndex(0, 1, RepeatMode.ONE, userInitiated = true))
        assertEquals(0, PlaybackQueuePolicy.resolveNextIndex(0, 1, RepeatMode.ALL, userInitiated = true))
    }

    @Test
    fun next_auto_offAdvancesAndStopsAtLastItem() {
        assertEquals(1, PlaybackQueuePolicy.resolveNextIndex(0, 3, RepeatMode.OFF, userInitiated = false))
        assertEquals(2, PlaybackQueuePolicy.resolveNextIndex(1, 3, RepeatMode.OFF, userInitiated = false))
        assertNull(PlaybackQueuePolicy.resolveNextIndex(2, 3, RepeatMode.OFF, userInitiated = false))
    }

    @Test
    fun next_auto_allWrapsAroundQueue() {
        assertEquals(1, PlaybackQueuePolicy.resolveNextIndex(0, 3, RepeatMode.ALL, userInitiated = false))
        assertEquals(0, PlaybackQueuePolicy.resolveNextIndex(2, 3, RepeatMode.ALL, userInitiated = false))
        assertEquals(0, PlaybackQueuePolicy.resolveNextIndex(0, 1, RepeatMode.ALL, userInitiated = false))
    }

    @Test
    fun next_auto_oneRepeatsCurrentItem() {
        assertEquals(1, PlaybackQueuePolicy.resolveNextIndex(1, 3, RepeatMode.ONE, userInitiated = false))
        assertEquals(2, PlaybackQueuePolicy.resolveNextIndex(2, 3, RepeatMode.ONE, userInitiated = false))
        assertEquals(0, PlaybackQueuePolicy.resolveNextIndex(0, 1, RepeatMode.ONE, userInitiated = false))
    }

    @Test
    fun next_emptyQueueReturnsNull() {
        assertNull(PlaybackQueuePolicy.resolveNextIndex(0, 0, RepeatMode.OFF, userInitiated = false))
        assertNull(PlaybackQueuePolicy.resolveNextIndex(0, 0, RepeatMode.ALL, userInitiated = true))
        assertNull(PlaybackQueuePolicy.resolveNextIndex(0, 0, RepeatMode.ONE, userInitiated = false))
    }

    @Test
    fun next_outOfRangeCurrentIndexReturnsNull() {
        assertNull(PlaybackQueuePolicy.resolveNextIndex(-1, 3, RepeatMode.ALL, userInitiated = true))
        assertNull(PlaybackQueuePolicy.resolveNextIndex(3, 3, RepeatMode.ALL, userInitiated = false))
        assertNull(PlaybackQueuePolicy.resolveNextIndex(5, 3, RepeatMode.ONE, userInitiated = true))
    }

    @Test
    fun previous_middleItemReturnsPrecedingIndex() {
        assertEquals(1, PlaybackQueuePolicy.resolvePreviousIndex(2, 4, RepeatMode.OFF))
        assertEquals(1, PlaybackQueuePolicy.resolvePreviousIndex(2, 4, RepeatMode.ALL))
        assertEquals(1, PlaybackQueuePolicy.resolvePreviousIndex(2, 4, RepeatMode.ONE))
    }

    @Test
    fun previous_atFirstItem_onlyAllWrapsToLast() {
        assertNull(PlaybackQueuePolicy.resolvePreviousIndex(0, 3, RepeatMode.OFF))
        assertNull(PlaybackQueuePolicy.resolvePreviousIndex(0, 3, RepeatMode.ONE))
        assertEquals(2, PlaybackQueuePolicy.resolvePreviousIndex(0, 3, RepeatMode.ALL))
    }

    @Test
    fun previous_singleItemAtFirst_wrapsOnlyInAll() {
        assertNull(PlaybackQueuePolicy.resolvePreviousIndex(0, 1, RepeatMode.OFF))
        assertNull(PlaybackQueuePolicy.resolvePreviousIndex(0, 1, RepeatMode.ONE))
        assertEquals(0, PlaybackQueuePolicy.resolvePreviousIndex(0, 1, RepeatMode.ALL))
    }

    @Test
    fun previous_emptyQueueReturnsNull() {
        assertNull(PlaybackQueuePolicy.resolvePreviousIndex(0, 0, RepeatMode.ALL))
        assertNull(PlaybackQueuePolicy.resolvePreviousIndex(-1, 0, RepeatMode.OFF))
    }

    @Test
    fun previous_outOfRangeCurrentIndexReturnsNull() {
        assertNull(PlaybackQueuePolicy.resolvePreviousIndex(-1, 3, RepeatMode.ALL))
        assertNull(PlaybackQueuePolicy.resolvePreviousIndex(3, 3, RepeatMode.OFF))
        assertNull(PlaybackQueuePolicy.resolvePreviousIndex(9, 2, RepeatMode.ONE))
    }

    @Test
    fun next_userInitiated_doesNotRepeatCurrentInOneMode() {
        assertEquals(1, PlaybackQueuePolicy.resolveNextIndex(0, 2, RepeatMode.ONE, userInitiated = true))
        assertNull(PlaybackQueuePolicy.resolveNextIndex(1, 2, RepeatMode.ONE, userInitiated = true))
    }

    @Test
    fun repeatMode_hasExpectedChineseLabels() {
        assertEquals("关闭循环", RepeatMode.OFF.label)
        assertEquals("列表循环", RepeatMode.ALL.label)
        assertEquals("单曲循环", RepeatMode.ONE.label)
        assertEquals(listOf(RepeatMode.OFF, RepeatMode.ALL, RepeatMode.ONE), RepeatMode.entries)
    }

    @Test
    fun previous_oneModeStillMovesToPrecedingItem() {
        assertEquals(0, PlaybackQueuePolicy.resolvePreviousIndex(1, 2, RepeatMode.ONE))
        assertNull(PlaybackQueuePolicy.resolvePreviousIndex(0, 2, RepeatMode.ONE))
    }

    @Test
    fun endAction_autoPlayNextTrue_keepsOriginalQueueBehavior() {
        assertEquals(
            PlaybackEndAction.ADVANCE,
            PlaybackQueuePolicy.resolveEndAction(1, 3, RepeatMode.OFF, autoPlayNext = true),
        )
        assertEquals(
            PlaybackEndAction.SHOW_ENDED,
            PlaybackQueuePolicy.resolveEndAction(2, 3, RepeatMode.OFF, autoPlayNext = true),
        )
        assertEquals(
            PlaybackEndAction.ADVANCE,
            PlaybackQueuePolicy.resolveEndAction(1, 3, RepeatMode.ALL, autoPlayNext = true),
        )
        assertEquals(
            PlaybackEndAction.ADVANCE,
            PlaybackQueuePolicy.resolveEndAction(2, 3, RepeatMode.ALL, autoPlayNext = true),
        )
        assertEquals(
            PlaybackEndAction.REPLAY_CURRENT,
            PlaybackQueuePolicy.resolveEndAction(0, 1, RepeatMode.ALL, autoPlayNext = true),
        )
        assertEquals(
            PlaybackEndAction.REPLAY_CURRENT,
            PlaybackQueuePolicy.resolveEndAction(1, 3, RepeatMode.ONE, autoPlayNext = true),
        )
    }

    @Test
    fun endAction_autoPlayNextFalse_stopsOffAndAllButReplaysOne() {
        RepeatMode.entries.forEach { mode ->
            val expected = if (mode == RepeatMode.ONE) {
                PlaybackEndAction.REPLAY_CURRENT
            } else {
                PlaybackEndAction.SHOW_ENDED
            }
            assertEquals(expected, PlaybackQueuePolicy.resolveEndAction(0, 3, mode, autoPlayNext = false))
            assertEquals(expected, PlaybackQueuePolicy.resolveEndAction(1, 3, mode, autoPlayNext = false))
            assertEquals(expected, PlaybackQueuePolicy.resolveEndAction(2, 3, mode, autoPlayNext = false))
            assertEquals(expected, PlaybackQueuePolicy.resolveEndAction(0, 1, mode, autoPlayNext = false))
        }
    }

    @Test
    fun endAction_invalidQueueOrIndexAlwaysShowsEnded() {
        RepeatMode.entries.forEach { mode ->
            listOf(true, false).forEach { autoPlayNext ->
                assertEquals(
                    PlaybackEndAction.SHOW_ENDED,
                    PlaybackQueuePolicy.resolveEndAction(0, 0, mode, autoPlayNext),
                )
                assertEquals(
                    PlaybackEndAction.SHOW_ENDED,
                    PlaybackQueuePolicy.resolveEndAction(0, -1, mode, autoPlayNext),
                )
                assertEquals(
                    PlaybackEndAction.SHOW_ENDED,
                    PlaybackQueuePolicy.resolveEndAction(-1, 3, mode, autoPlayNext),
                )
                assertEquals(
                    PlaybackEndAction.SHOW_ENDED,
                    PlaybackQueuePolicy.resolveEndAction(3, 3, mode, autoPlayNext),
                )
            }
        }
    }

    @Test
    fun remove_beforeCurrent_decrementsCurrentIndex() {
        assertEquals(
            QueueRemovalResult.Removed(1),
            PlaybackQueuePolicy.removeQueueItem(currentIndex = 2, size = 4, removeIndex = 1),
        )
        assertEquals(
            QueueRemovalResult.Removed(2),
            PlaybackQueuePolicy.removeQueueItem(currentIndex = 3, size = 4, removeIndex = 0),
        )
        assertEquals(
            QueueRemovalResult.Removed(1),
            PlaybackQueuePolicy.removeQueueItem(currentIndex = 2, size = 3, removeIndex = 1),
        )
    }

    @Test
    fun remove_afterCurrent_keepsCurrentIndex() {
        assertEquals(
            QueueRemovalResult.Removed(1),
            PlaybackQueuePolicy.removeQueueItem(currentIndex = 1, size = 4, removeIndex = 2),
        )
        assertEquals(
            QueueRemovalResult.Removed(1),
            PlaybackQueuePolicy.removeQueueItem(currentIndex = 1, size = 4, removeIndex = 3),
        )
        assertEquals(
            QueueRemovalResult.Removed(0),
            PlaybackQueuePolicy.removeQueueItem(currentIndex = 0, size = 2, removeIndex = 1),
        )
    }

    @Test
    fun remove_firstAndLastEdges_adjustCorrectly() {
        assertEquals(
            QueueRemovalResult.Removed(0),
            PlaybackQueuePolicy.removeQueueItem(currentIndex = 0, size = 3, removeIndex = 2),
        )
        assertEquals(
            QueueRemovalResult.Removed(1),
            PlaybackQueuePolicy.removeQueueItem(currentIndex = 2, size = 3, removeIndex = 0),
        )
    }

    @Test
    fun remove_currentItem_rejected() {
        listOf(0, 1, 2).forEach { currentIndex ->
            assertEquals(
                QueueRemovalResult.Unchanged(QueueRemovalRejection.CURRENT_ITEM),
                PlaybackQueuePolicy.removeQueueItem(currentIndex, size = 3, removeIndex = currentIndex),
            )
        }
    }

    @Test
    fun remove_outOfRangeIndex_rejected() {
        listOf(-1, 3, 99).forEach { removeIndex ->
            assertEquals(
                QueueRemovalResult.Unchanged(QueueRemovalRejection.OUT_OF_RANGE),
                PlaybackQueuePolicy.removeQueueItem(currentIndex = 1, size = 3, removeIndex = removeIndex),
            )
        }
    }

    @Test
    fun remove_singleItemQueue_rejectedAsOnlyItem() {
        assertEquals(
            QueueRemovalResult.Unchanged(QueueRemovalRejection.ONLY_ITEM),
            PlaybackQueuePolicy.removeQueueItem(currentIndex = 0, size = 1, removeIndex = 0),
        )
    }

    @Test
    fun remove_emptyQueue_rejectedAsInvalidQueue() {
        assertEquals(
            QueueRemovalResult.Unchanged(QueueRemovalRejection.INVALID_QUEUE),
            PlaybackQueuePolicy.removeQueueItem(currentIndex = 0, size = 0, removeIndex = 0),
        )
    }

    @Test
    fun remove_invalidCurrentIndex_rejectedAsInvalidQueue() {
        listOf(-1, 3, 42).forEach { currentIndex ->
            assertEquals(
                QueueRemovalResult.Unchanged(QueueRemovalRejection.INVALID_QUEUE),
                PlaybackQueuePolicy.removeQueueItem(currentIndex, size = 3, removeIndex = 0),
            )
        }
    }

    @Test
    fun canRemove_matchesRemovalRules() {
        assertEquals(true, PlaybackQueuePolicy.canRemoveQueueItem(1, 3, 0))
        assertEquals(true, PlaybackQueuePolicy.canRemoveQueueItem(1, 3, 2))
        assertEquals(false, PlaybackQueuePolicy.canRemoveQueueItem(1, 3, 1))
        assertEquals(false, PlaybackQueuePolicy.canRemoveQueueItem(0, 1, 0))
        assertEquals(false, PlaybackQueuePolicy.canRemoveQueueItem(0, 0, 0))
        assertEquals(false, PlaybackQueuePolicy.canRemoveQueueItem(1, 3, 3))
    }

    @Test
    fun shuffle_removingItem_keepsOriginalQueueAndRestoredCurrentIndexConsistent() {
        val original = listOf(1L, 2L, 3L, 4L)
        val shuffled = PlaybackShufflePolicy.shuffleRemaining(
            items = original,
            currentIndex = 2,
            randomIndex = { 0 },
        )
        val currentIndex = 2
        val removeIndex = 0
        val removedId = shuffled[removeIndex]
        val result = PlaybackQueuePolicy.removeQueueItem(
            currentIndex = currentIndex,
            size = shuffled.size,
            removeIndex = removeIndex,
        ) as QueueRemovalResult.Removed
        val remainingShuffled = shuffled.toMutableList().also { it.removeAt(removeIndex) }
        val updatedOriginal = original.filterNot { it == removedId }
        val restoredCurrentIndex = PlaybackShufflePolicy.originalIndexOf(
            originalItems = updatedOriginal,
            currentItemId = original[currentIndex],
            idOf = { it },
        )
        assertEquals(1, result.newCurrentIndex)
        assertEquals(original[currentIndex], remainingShuffled[result.newCurrentIndex])
        assertEquals(listOf(1L, 3L, 4L), updatedOriginal)
        assertEquals(1, restoredCurrentIndex)
        assertEquals(original[currentIndex], updatedOriginal[restoredCurrentIndex])
    }

    @Test
    fun restore_beforeCurrent_shiftsCurrentIndex() {
        assertEquals(
            QueueRestoreResult.Restored(restoredIndex = 0, newCurrentIndex = 2),
            PlaybackQueuePolicy.restoreQueueItem(currentIndex = 1, size = 3, restoredIndex = 0),
        )
        assertEquals(
            QueueRestoreResult.Restored(restoredIndex = 2, newCurrentIndex = 3),
            PlaybackQueuePolicy.restoreQueueItem(currentIndex = 2, size = 3, restoredIndex = 2),
        )
    }

    @Test
    fun restore_afterCurrent_keepsCurrentIndex() {
        assertEquals(
            QueueRestoreResult.Restored(restoredIndex = 2, newCurrentIndex = 1),
            PlaybackQueuePolicy.restoreQueueItem(currentIndex = 1, size = 4, restoredIndex = 2),
        )
        assertEquals(
            QueueRestoreResult.Restored(restoredIndex = 4, newCurrentIndex = 1),
            PlaybackQueuePolicy.restoreQueueItem(currentIndex = 1, size = 4, restoredIndex = 4),
        )
    }

    @Test
    fun restore_firstAndLastEdges_adjustCorrectly() {
        assertEquals(
            QueueRestoreResult.Restored(restoredIndex = 0, newCurrentIndex = 1),
            PlaybackQueuePolicy.restoreQueueItem(currentIndex = 0, size = 2, restoredIndex = 0),
        )
        assertEquals(
            QueueRestoreResult.Restored(restoredIndex = 3, newCurrentIndex = 2),
            PlaybackQueuePolicy.restoreQueueItem(currentIndex = 2, size = 3, restoredIndex = 3),
        )
    }

    @Test
    fun restore_clampsNegativeAndOversizedIndex() {
        assertEquals(
            QueueRestoreResult.Restored(restoredIndex = 0, newCurrentIndex = 2),
            PlaybackQueuePolicy.restoreQueueItem(currentIndex = 1, size = 3, restoredIndex = -5),
        )
        assertEquals(
            QueueRestoreResult.Restored(restoredIndex = 3, newCurrentIndex = 1),
            PlaybackQueuePolicy.restoreQueueItem(currentIndex = 1, size = 3, restoredIndex = 99),
        )
    }

    @Test
    fun restore_emptyQueue_restoredAtIndexZero() {
        assertEquals(
            QueueRestoreResult.Restored(restoredIndex = 0, newCurrentIndex = 0),
            PlaybackQueuePolicy.restoreQueueItem(currentIndex = 0, size = 0, restoredIndex = 0),
        )
        assertEquals(
            QueueRestoreResult.Restored(restoredIndex = 0, newCurrentIndex = 0),
            PlaybackQueuePolicy.restoreQueueItem(currentIndex = 0, size = 0, restoredIndex = 5),
        )
        assertEquals(
            QueueRestoreResult.Restored(restoredIndex = 0, newCurrentIndex = 0),
            PlaybackQueuePolicy.restoreQueueItem(currentIndex = 0, size = 0, restoredIndex = -1),
        )
    }

    @Test
    fun restore_invalidQueueOrIndex_unchanged() {
        assertEquals(
            QueueRestoreResult.Unchanged(QueueRestoreRejection.INVALID_QUEUE),
            PlaybackQueuePolicy.restoreQueueItem(currentIndex = 0, size = -1, restoredIndex = 0),
        )
        listOf(-1, 3, 42).forEach { currentIndex ->
            assertEquals(
                QueueRestoreResult.Unchanged(QueueRestoreRejection.INVALID_QUEUE),
                PlaybackQueuePolicy.restoreQueueItem(currentIndex, size = 3, restoredIndex = 0),
            )
        }
        assertEquals(
            QueueRestoreResult.Unchanged(QueueRestoreRejection.INVALID_QUEUE),
            PlaybackQueuePolicy.restoreQueueItem(currentIndex = 1, size = 0, restoredIndex = 0),
        )
    }

    @Test
    fun restore_roundTripWithRemove_recoversQueueAndCurrentItem() {
        val original = listOf(1L, 2L, 3L, 4L)
        val currentIndex = 2
        val removeIndex = 0
        val removed = original[removeIndex]
        val removal = PlaybackQueuePolicy.removeQueueItem(currentIndex, original.size, removeIndex)
            as QueueRemovalResult.Removed
        val remaining = original.toMutableList().also { it.removeAt(removeIndex) }
        val restore = PlaybackQueuePolicy.restoreQueueItem(
            currentIndex = removal.newCurrentIndex,
            size = remaining.size,
            restoredIndex = removeIndex,
        ) as QueueRestoreResult.Restored
        val restored = remaining.toMutableList().also { it.add(restore.restoredIndex, removed) }
        assertEquals(original, restored)
        assertEquals(original[currentIndex], restored[restore.newCurrentIndex])
    }

    @Test
    fun moveQueueItem_reordersAndAdjustsCurrentIndex() {
        assertEquals(
            QueueMoveResult.Moved(newCurrentIndex = 1),
            PlaybackQueuePolicy.moveQueueItem(currentIndex = 2, size = 4, fromIndex = 0, toIndex = 3),
        )
        assertEquals(
            QueueMoveResult.Moved(newCurrentIndex = 3),
            PlaybackQueuePolicy.moveQueueItem(currentIndex = 2, size = 4, fromIndex = 3, toIndex = 0),
        )
        assertEquals(
            QueueMoveResult.Moved(newCurrentIndex = 3),
            PlaybackQueuePolicy.moveQueueItem(currentIndex = 1, size = 4, fromIndex = 1, toIndex = 3),
        )
        assertEquals(
            QueueMoveResult.Moved(newCurrentIndex = 1),
            PlaybackQueuePolicy.moveQueueItem(currentIndex = 3, size = 4, fromIndex = 3, toIndex = 1),
        )
        assertEquals(
            QueueMoveResult.Moved(newCurrentIndex = 2),
            PlaybackQueuePolicy.moveQueueItem(currentIndex = 2, size = 4, fromIndex = 0, toIndex = 1),
        )
    }

    @Test
    fun moveQueueItem_rejectsInvalidRangeAndSameIndex() {
        assertEquals(
            QueueMoveResult.Unchanged(QueueMoveRejection.INVALID_QUEUE),
            PlaybackQueuePolicy.moveQueueItem(currentIndex = -1, size = 3, fromIndex = 0, toIndex = 1),
        )
        assertEquals(
            QueueMoveResult.Unchanged(QueueMoveRejection.INVALID_QUEUE),
            PlaybackQueuePolicy.moveQueueItem(currentIndex = 0, size = 0, fromIndex = 0, toIndex = 0),
        )
        assertEquals(
            QueueMoveResult.Unchanged(QueueMoveRejection.OUT_OF_RANGE),
            PlaybackQueuePolicy.moveQueueItem(currentIndex = 1, size = 3, fromIndex = 0, toIndex = 3),
        )
        assertEquals(
            QueueMoveResult.Unchanged(QueueMoveRejection.OUT_OF_RANGE),
            PlaybackQueuePolicy.moveQueueItem(currentIndex = 1, size = 3, fromIndex = -1, toIndex = 1),
        )
        assertEquals(
            QueueMoveResult.Unchanged(QueueMoveRejection.SAME_INDEX),
            PlaybackQueuePolicy.moveQueueItem(currentIndex = 1, size = 3, fromIndex = 2, toIndex = 2),
        )
    }
}
