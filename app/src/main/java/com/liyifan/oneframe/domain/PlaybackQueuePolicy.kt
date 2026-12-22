/*
[INPUT]: 不依赖任何模块，仅使用 Kotlin 标准库；依赖同包 UserFacingText/DomainStringKey（及 DomainPluralKey）读取本地化用户文案资源
[OUTPUT]: 导出 RepeatMode（含经 UserFacingText 读取资源的本地化 label）、PlaybackEndAction（ADVANCE/REPLAY_CURRENT/SHOW_ENDED）、QueueRemovalRejection（INVALID_QUEUE/OUT_OF_RANGE/ONLY_ITEM/CURRENT_ITEM）、QueueRemovalResult（Removed/Unchanged）、QueueRestoreRejection（INVALID_QUEUE）、QueueRestoreResult（Restored/Unchanged）、QueueMoveRejection（INVALID_QUEUE/OUT_OF_RANGE/SAME_INDEX）、QueueMoveResult（Moved/Unchanged）、PlaybackQueuePolicy（resolveNextIndex、resolvePreviousIndex、resolveEndAction、removeQueueItem、canRemoveQueueItem、restoreQueueItem、moveQueueItem）
[POS]: domain 层的播放队列顺序规则。PlayerViewModel 依据用户手动上一首/下一首计算目标索引，并依据 removeQueueItem 校验从当前播放队列移除条目并调整 currentIndex，依据 restoreQueueItem 把撤销移除的条目夹取插入位置并调整 currentIndex，依据 moveQueueItem 校验队列内拖动排序并重算当前播放条目下标；PlayerScreenActions 依据播放结束动作规则决定自动前进、重播当前项或停在结束页；PlayerSheets 与 PlayerScreen 使用 RepeatMode 与本地化标签。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

enum class RepeatMode {
    OFF,
    ALL,
    ONE,
    ;

    /** 循环模式展示标签，按当前应用语言读取 player_repeat_* 资源。 */
    val label: String
        get() = UserFacingText.string(
            when (this) {
                OFF -> DomainStringKey.REPEAT_OFF
                ALL -> DomainStringKey.REPEAT_ALL
                ONE -> DomainStringKey.REPEAT_ONE
            },
        )
}

enum class PlaybackEndAction {
    ADVANCE,
    REPLAY_CURRENT,
    SHOW_ENDED,
}

/** 从当前播放队列移除条目被拒绝的原因。 */
enum class QueueRemovalRejection {
    INVALID_QUEUE,
    OUT_OF_RANGE,
    ONLY_ITEM,
    CURRENT_ITEM,
}

/** 从当前播放队列移除纯规则的结果。 */
sealed interface QueueRemovalResult {
    data class Removed(val newCurrentIndex: Int) : QueueRemovalResult
    data class Unchanged(val reason: QueueRemovalRejection) : QueueRemovalResult
}

/** 将条目恢复到播放队列被拒绝的原因。 */
enum class QueueRestoreRejection {
    INVALID_QUEUE,
}

/** 在播放队列内移动条目被拒绝的原因。 */
enum class QueueMoveRejection {
    INVALID_QUEUE,
    OUT_OF_RANGE,
    SAME_INDEX,
}

/** 在播放队列内移动条目纯规则的结果。 */
sealed interface QueueMoveResult {
    data class Moved(val newCurrentIndex: Int) : QueueMoveResult
    data class Unchanged(val reason: QueueMoveRejection) : QueueMoveResult
}

/** 将条目恢复到播放队列纯规则的结果；restoredIndex 为夹取后的插入下标。 */
sealed interface QueueRestoreResult {
    data class Restored(val restoredIndex: Int, val newCurrentIndex: Int) : QueueRestoreResult
    data class Unchanged(val reason: QueueRestoreRejection) : QueueRestoreResult
}

object PlaybackQueuePolicy {
    /**
     * 计算播放结束后的动作。
     * 队列为空或当前索引越界返回 SHOW_ENDED。
     * autoPlayNext = false 时 OFF/ALL 返回 SHOW_ENDED，ONE 返回 REPLAY_CURRENT。
     * autoPlayNext = true 时按 resolveNextIndex 自动前进语义：null 返回 SHOW_ENDED，同索引返回 REPLAY_CURRENT，其余返回 ADVANCE。
     */
    fun resolveEndAction(
        currentIndex: Int,
        size: Int,
        repeatMode: RepeatMode,
        autoPlayNext: Boolean,
    ): PlaybackEndAction {
        if (size <= 0 || currentIndex !in 0 until size) return PlaybackEndAction.SHOW_ENDED
        if (!autoPlayNext) {
            return if (repeatMode == RepeatMode.ONE) {
                PlaybackEndAction.REPLAY_CURRENT
            } else {
                PlaybackEndAction.SHOW_ENDED
            }
        }
        val nextIndex = resolveNextIndex(currentIndex, size, repeatMode, userInitiated = false)
            ?: return PlaybackEndAction.SHOW_ENDED
        return if (nextIndex == currentIndex) {
            PlaybackEndAction.REPLAY_CURRENT
        } else {
            PlaybackEndAction.ADVANCE
        }
    }

    /**
     * 计算下一首索引。
     * userInitiated = true 表示用户手动点下一首：优先 currentIndex + 1，越界时仅 ALL 回到 0，OFF/ONE 返回 null。
     * userInitiated = false 表示播放结束自动前进：ONE 重复当前项，ALL 环绕，OFF 到末尾返回 null。
     * size <= 0 或 currentIndex 越界时返回 null。
     */
    fun resolveNextIndex(
        currentIndex: Int,
        size: Int,
        repeatMode: RepeatMode,
        userInitiated: Boolean,
    ): Int? {
        if (size <= 0 || currentIndex !in 0 until size) return null
        if (userInitiated) {
            val next = currentIndex + 1
            if (next < size) return next
            return if (repeatMode == RepeatMode.ALL) 0 else null
        }
        return when (repeatMode) {
            RepeatMode.ONE -> currentIndex
            RepeatMode.ALL -> (currentIndex + 1) % size
            RepeatMode.OFF -> if (currentIndex + 1 < size) currentIndex + 1 else null
        }
    }

    /**
     * 计算上一首索引（始终为用户手动触发）。
     * 优先 currentIndex - 1；在队首时仅 ALL 回到末尾，OFF/ONE 返回 null。
     * size <= 0 或 currentIndex 越界时返回 null。
     */
    fun resolvePreviousIndex(currentIndex: Int, size: Int, repeatMode: RepeatMode): Int? {
        if (size <= 0 || currentIndex !in 0 until size) return null
        val previous = currentIndex - 1
        if (previous >= 0) return previous
        return if (repeatMode == RepeatMode.ALL) size - 1 else null
    }

    /**
     * 计算从当前播放队列移除指定索引后的新 currentIndex。
     * size <= 0 或 currentIndex 越界返回 Unchanged(INVALID_QUEUE)。
     * removeIndex 越界返回 Unchanged(OUT_OF_RANGE)。
     * size <= 1（只剩当前项）返回 Unchanged(ONLY_ITEM)。
     * removeIndex == currentIndex 返回 Unchanged(CURRENT_ITEM)。
     * removeIndex < currentIndex 返回 Removed(currentIndex - 1)；removeIndex > currentIndex 返回 Removed(currentIndex)。
     */
    fun removeQueueItem(
        currentIndex: Int,
        size: Int,
        removeIndex: Int,
    ): QueueRemovalResult {
        if (size <= 0 || currentIndex !in 0 until size) {
            return QueueRemovalResult.Unchanged(QueueRemovalRejection.INVALID_QUEUE)
        }
        if (removeIndex !in 0 until size) {
            return QueueRemovalResult.Unchanged(QueueRemovalRejection.OUT_OF_RANGE)
        }
        if (size <= 1) {
            return QueueRemovalResult.Unchanged(QueueRemovalRejection.ONLY_ITEM)
        }
        if (removeIndex == currentIndex) {
            return QueueRemovalResult.Unchanged(QueueRemovalRejection.CURRENT_ITEM)
        }
        val newCurrentIndex = if (removeIndex < currentIndex) currentIndex - 1 else currentIndex
        return QueueRemovalResult.Removed(newCurrentIndex)
    }

    /** 队列条目是否可移除：委托 removeQueueItem 返回 Removed。 */
    fun canRemoveQueueItem(
        currentIndex: Int,
        size: Int,
        removeIndex: Int,
    ): Boolean = removeQueueItem(currentIndex, size, removeIndex) is QueueRemovalResult.Removed

    /**
     * 计算把被移除条目插回队列后的插入下标与当前条目新下标。
     * size 为移除后的当前队列条目数；restoredIndex 为被移除条目原下标，夹取到 [0, size] 作为插入位置。
     * size < 0、size > 0 时 currentIndex 越界、或空队列（size == 0）且 currentIndex != 0 返回 Unchanged(INVALID_QUEUE)。
     * 空队列恢复返回 Restored(0, 0)。
     * 插入位置 <= currentIndex 时当前条目后移一位（newCurrentIndex = currentIndex + 1），否则 currentIndex 不变。
     */
    fun restoreQueueItem(
        currentIndex: Int,
        size: Int,
        restoredIndex: Int,
    ): QueueRestoreResult {
        if (size < 0) return QueueRestoreResult.Unchanged(QueueRestoreRejection.INVALID_QUEUE)
        if (size > 0 && currentIndex !in 0 until size) {
            return QueueRestoreResult.Unchanged(QueueRestoreRejection.INVALID_QUEUE)
        }
        if (size == 0 && currentIndex != 0) {
            return QueueRestoreResult.Unchanged(QueueRestoreRejection.INVALID_QUEUE)
        }
        val insertIndex = restoredIndex.coerceIn(0, size)
        if (size == 0) return QueueRestoreResult.Restored(restoredIndex = 0, newCurrentIndex = 0)
        val newCurrentIndex = if (insertIndex <= currentIndex) currentIndex + 1 else currentIndex
        return QueueRestoreResult.Restored(
            restoredIndex = insertIndex,
            newCurrentIndex = newCurrentIndex,
        )
    }

    /**
     * 计算把队列条目从 fromIndex 拖动到 toIndex 后的当前条目新下标。
     * size <= 0、currentIndex 越界或 fromIndex/toIndex 越界返回 Unchanged(INVALID_QUEUE/OUT_OF_RANGE)。
     * fromIndex == toIndex 返回 Unchanged(SAME_INDEX)。
     * 当前条目自身被移动时 newCurrentIndex = toIndex；其他条目跨过当前条目时当前下标随其位移 ±1。
     */
    fun moveQueueItem(
        currentIndex: Int,
        size: Int,
        fromIndex: Int,
        toIndex: Int,
    ): QueueMoveResult {
        if (size <= 0 || currentIndex !in 0 until size) {
            return QueueMoveResult.Unchanged(QueueMoveRejection.INVALID_QUEUE)
        }
        if (fromIndex !in 0 until size || toIndex !in 0 until size) {
            return QueueMoveResult.Unchanged(QueueMoveRejection.OUT_OF_RANGE)
        }
        if (fromIndex == toIndex) {
            return QueueMoveResult.Unchanged(QueueMoveRejection.SAME_INDEX)
        }
        val newCurrentIndex = when {
            currentIndex == fromIndex -> toIndex
            fromIndex < currentIndex && toIndex >= currentIndex -> currentIndex - 1
            fromIndex > currentIndex && toIndex <= currentIndex -> currentIndex + 1
            else -> currentIndex
        }
        return QueueMoveResult.Moved(newCurrentIndex = newCurrentIndex)
    }
}
