/*
[INPUT]: 依赖 domain.PlaybackSessionPolicy、domain.PlaybackSessionRecord、domain.PlaybackSessionSource、domain.PlaybackSessionStore、domain.WatchedRange
[OUTPUT]: 导出 PlaybackSessionRecorder（onPlaybackStarted、onTick、onSeek、onPlaybackPaused、onMediaChanged、discardActive）
[POS]: playback 层的播放会话记录状态机。PlaybackEngine 在播放中每 2 秒调用 onTick 记录连续观看区间，seek 时调用 onSeek 结束旧区间并从新位置另起一段；暂停或切集结束会话。首次落区间时查询上一会话并按 PlaybackSessionPolicy.shouldMergeSession 决定并入或新开，播完判定委托 isSessionCompleted。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.playback

import com.liyifan.oneframe.domain.PlaybackSessionPolicy
import com.liyifan.oneframe.domain.PlaybackSessionRecord
import com.liyifan.oneframe.domain.PlaybackSessionSource
import com.liyifan.oneframe.domain.PlaybackSessionStore
import com.liyifan.oneframe.domain.WatchedRange
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class PlaybackSessionRecorder(
    private val store: PlaybackSessionStore,
    private val nowMs: () -> Long = System::currentTimeMillis,
) {
    private val mutex = Mutex()
    private var active: ActiveSession? = null

    private data class ActiveSession(
        val mediaId: Long,
        var source: PlaybackSessionSource,
        var durationMs: Long,
        val runStartedAtMs: Long,
        var anchorPositionMs: Long,
        var lastKnownPositionMs: Long,
        var sessionId: Long? = null,
        var startedAtMs: Long = runStartedAtMs,
        var completed: Boolean = false,
        var ranges: List<WatchedRange> = emptyList(),
    )

    /** 播放真正开始：建立本次连续播放段，锚定实际起播位置。同一媒体的重复回调只刷新时长。 */
    suspend fun onPlaybackStarted(
        mediaId: Long,
        source: PlaybackSessionSource,
        durationMs: Long,
        positionMs: Long,
    ) = mutex.withLock {
        val current = active
        if (current != null && current.mediaId == mediaId) {
            current.durationMs = durationMs
            return@withLock
        }
        if (current != null) flushActiveAtLastKnownPosition(current)
        if (mediaId <= 0L) {
            active = null
            return@withLock
        }
        val position = positionMs.coerceAtLeast(0L)
        active = ActiveSession(
            mediaId = mediaId,
            source = source,
            durationMs = durationMs,
            runStartedAtMs = nowMs(),
            anchorPositionMs = position,
            lastKnownPositionMs = position,
        )
    }

    /** 播放中节流采样：只记录锚点到当前位置的实际前进片段。 */
    suspend fun onTick(durationMs: Long, positionMs: Long) = mutex.withLock {
        val current = active ?: return@withLock
        current.durationMs = durationMs
        val position = positionMs.coerceAtLeast(0L)
        current.lastKnownPositionMs = position
        val anchor = current.anchorPositionMs
        if (position < anchor) {
            current.anchorPositionMs = position
            return
        }
        recordChunk(current, anchor, position)
        current.anchorPositionMs = position
    }

    /** 用户 seek：先把锚点到 seek 前位置的已播片段落库，再从跳转后位置另起锚点，跳跃区间不产生区间。 */
    suspend fun onSeek(durationMs: Long, oldPositionMs: Long, newPositionMs: Long) = mutex.withLock {
        val current = active ?: return@withLock
        current.durationMs = durationMs
        val anchor = current.anchorPositionMs
        val oldPosition = oldPositionMs.coerceAtLeast(0L)
        if (oldPosition > anchor) recordChunk(current, anchor, oldPosition)
        val newPosition = newPositionMs.coerceAtLeast(0L)
        current.anchorPositionMs = newPosition
        current.lastKnownPositionMs = newPosition
    }

    /** 暂停或停止：补记最后的连续片段并结束当前会话，下次播放重新按合并规则判定。 */
    suspend fun onPlaybackPaused(durationMs: Long, positionMs: Long) = mutex.withLock {
        val current = active ?: return@withLock
        active = null
        current.durationMs = durationMs
        val anchor = current.anchorPositionMs
        val position = positionMs.coerceAtLeast(0L)
        if (position > anchor) {
            recordChunk(current, anchor, position)
        } else if (current.sessionId != null) {
            touchEndedAt(current)
        }
    }

    /** 切集：按最后已知位置结束旧媒体会话，新媒体正在播放时立即开启新一轮记录。 */
    suspend fun onMediaChanged(
        newMediaId: Long,
        source: PlaybackSessionSource,
        durationMs: Long,
        positionMs: Long,
        isPlaying: Boolean,
    ) = mutex.withLock {
        val current = active
        if (current != null && current.mediaId != newMediaId) {
            flushActiveAtLastKnownPosition(current)
            active = null
        }
        if (isPlaying && active?.mediaId != newMediaId && newMediaId > 0L) {
            val position = positionMs.coerceAtLeast(0L)
            active = ActiveSession(
                mediaId = newMediaId,
                source = source,
                durationMs = durationMs,
                runStartedAtMs = nowMs(),
                anchorPositionMs = position,
                lastKnownPositionMs = position,
            )
        }
    }

    /** 丢弃尚未落库的活跃会话（例如切换为无痕播放），不写入任何数据。 */
    suspend fun discardActive() = mutex.withLock {
        active = null
    }

    private suspend fun flushActiveAtLastKnownPosition(current: ActiveSession) {
        val anchor = current.anchorPositionMs
        val lastKnown = current.lastKnownPositionMs
        if (lastKnown > anchor) {
            recordChunk(current, anchor, lastKnown)
        } else if (current.sessionId != null) {
            touchEndedAt(current)
        }
    }

    private suspend fun recordChunk(current: ActiveSession, startMs: Long, endMs: Long) {
        if (endMs <= startMs) return
        val now = nowMs()
        var sessionId = current.sessionId
        if (sessionId == null) {
            val previous = store.latestSession(current.mediaId)
            val mergeTarget = previous?.takeIf { candidate ->
                PlaybackSessionPolicy.shouldMergeSession(
                    newFirstRangeStartMs = startMs,
                    newPlaybackStartedAtMs = current.runStartedAtMs,
                    previousLastPositionMs = candidate.lastPositionMs,
                    previousEndedAtMs = candidate.endedAt,
                )
            }
            if (mergeTarget != null) {
                sessionId = mergeTarget.id
                val previous = mergeTarget
                current.startedAtMs = previous.startedAt
                current.completed = previous.completed
                current.source = previous.source
                current.ranges = previous.ranges
            } else {
                sessionId = store.createSession(
                    PlaybackSessionRecord(
                        id = 0L,
                        mediaId = current.mediaId,
                        startedAt = current.startedAtMs,
                        endedAt = now,
                        lastPositionMs = endMs,
                        completed = false,
                        source = current.source,
                        ranges = emptyList(),
                    ),
                )
            }
            current.sessionId = sessionId
        }
        current.ranges = PlaybackSessionPolicy.mergeRanges(current.ranges + WatchedRange(startMs, endMs))
        current.completed = current.completed ||
            PlaybackSessionPolicy.isSessionCompleted(current.durationMs, current.ranges)
        store.saveSession(
            PlaybackSessionRecord(
                id = sessionId,
                mediaId = current.mediaId,
                startedAt = current.startedAtMs,
                endedAt = now,
                lastPositionMs = endMs,
                completed = current.completed,
                source = current.source,
                ranges = current.ranges,
            ),
        )
    }

    private suspend fun touchEndedAt(current: ActiveSession) {
        val sessionId = current.sessionId ?: return
        store.saveSession(
            PlaybackSessionRecord(
                id = sessionId,
                mediaId = current.mediaId,
                startedAt = current.startedAtMs,
                endedAt = nowMs(),
                lastPositionMs = current.lastKnownPositionMs,
                completed = current.completed,
                source = current.source,
                ranges = current.ranges,
            ),
        )
    }
}
