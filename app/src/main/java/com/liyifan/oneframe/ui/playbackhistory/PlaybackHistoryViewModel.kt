/*
[INPUT]: 依赖 android.content.Context、androidx.annotation.StringRes、androidx.lifecycle（ViewModel、ViewModelProvider、viewModelScope、createSavedStateHandle、viewModelFactory、initializer）、OneFrameApplication、data.MediaRepository、domain（PlaybackHistoryPolicy、PlaybackSessionRecord）、ui.notice（AppNotice、AppNoticeBus、AppNoticeTone）、util.withAppLocale 与 R.string.playback_history_*
[OUTPUT]: 导出 PlaybackHistoryUiState、PlaybackHistoryTextResources、AndroidPlaybackHistoryTextResources 与 PlaybackHistoryViewModel（uiState、retryLoad、clearPlaybackRecords、factory）
[POS]: ui/playbackhistory 的详情页状态持有者。按媒体加载条目、会话与区间，派生累计覆盖率与媒体级已看完；清空该媒体播放记录后重新加载并保留已看完标记与观看进度；失败与成功经全局提示通道反馈。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.playbackhistory

import android.content.Context
import android.database.SQLException
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.liyifan.oneframe.OneFrameApplication
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.domain.PlaybackHistoryPolicy
import com.liyifan.oneframe.domain.PlaybackSessionRecord
import com.liyifan.oneframe.ui.notice.AppNotice
import com.liyifan.oneframe.ui.notice.AppNoticeBus
import com.liyifan.oneframe.ui.notice.AppNoticeTone
import com.liyifan.oneframe.util.AppLog
import com.liyifan.oneframe.util.withAppLocale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

internal interface PlaybackHistoryTextResources {
    fun string(@StringRes resId: Int, vararg args: Any): String
}

internal class AndroidPlaybackHistoryTextResources(
    private val context: Context,
) : PlaybackHistoryTextResources {
    override fun string(resId: Int, vararg args: Any): String {
        val localized = context.withAppLocale()
        return if (args.isEmpty()) localized.getString(resId) else localized.getString(resId, *args)
    }
}

data class PlaybackHistoryUiState(
    val isLoading: Boolean = true,
    val notFound: Boolean = false,
    val loadFailed: Boolean = false,
    val mediaTitle: String = "",
    val durationMs: Long = 0L,
    val sessions: List<PlaybackSessionRecord> = emptyList(),
    val coveragePercent: Int = 0,
    val isCompleted: Boolean = false,
    val isClearing: Boolean = false,
)

class PlaybackHistoryViewModel internal constructor(
    private val repository: MediaRepository,
    private val mediaId: Long,
    private val texts: PlaybackHistoryTextResources,
    private val noticeSink: (AppNotice) -> Unit = AppNoticeBus::post,
) : ViewModel() {
    private val mutableUiState = kotlinx.coroutines.flow.MutableStateFlow(PlaybackHistoryUiState())
    val uiState: StateFlow<PlaybackHistoryUiState> = mutableUiState

    init {
        load()
    }

    fun retryLoad() {
        mutableUiState.value = mutableUiState.value.copy(isLoading = true, loadFailed = false, notFound = false)
        load()
    }

    /** 清空该媒体的播放会话记录；保留媒体级已看完标记与观看进度，成功后刷新详情状态。 */
    fun clearPlaybackRecords() {
        val current = mutableUiState.value
        if (current.isClearing || current.isLoading || current.sessions.isEmpty()) return
        mutableUiState.value = current.copy(isClearing = true)
        viewModelScope.launch {
            val cleared = repository.clearPlaybackRecords(mediaId)
            if (cleared) {
                load(keepClearing = false)
                postNotice(
                    id = "playback-history-cleared-$mediaId-${System.currentTimeMillis()}",
                    resId = R.string.playback_history_cleared_notice,
                    tone = AppNoticeTone.NEUTRAL,
                )
            } else {
                mutableUiState.value = mutableUiState.value.copy(isClearing = false)
                postNotice(
                    id = "playback-history-clear-failed-$mediaId-${System.currentTimeMillis()}",
                    resId = R.string.playback_history_clear_failed_notice,
                    tone = AppNoticeTone.DANGER,
                )
            }
        }
    }

    private fun load(keepClearing: Boolean = false) {
        viewModelScope.launch {
            try {
                val next = readState()
                mutableUiState.value = if (keepClearing) next.copy(isClearing = true) else next
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: SQLException) {
                onLoadFailed(error, keepClearing)
            } catch (error: IllegalStateException) {
                onLoadFailed(error, keepClearing)
            }
        }
    }

    private fun onLoadFailed(error: Throwable, keepClearing: Boolean) {
        AppLog.w(TAG, "加载播放记录失败 mediaId=$mediaId", error)
        mutableUiState.value = PlaybackHistoryUiState(
            isLoading = false,
            loadFailed = true,
            isClearing = keepClearing,
        )
    }

    private suspend fun readState(): PlaybackHistoryUiState {
        if (!PlaybackHistoryPolicy.isEntryAvailableForMedia(mediaId)) {
            return PlaybackHistoryUiState(isLoading = false, notFound = true)
        }
        val item = repository.getItemById(mediaId)
            ?: return PlaybackHistoryUiState(isLoading = false, notFound = true)
        val sessions = repository.getPlaybackSessions(mediaId)
        val durationMs = item.durationMs
        return PlaybackHistoryUiState(
            isLoading = false,
            mediaTitle = item.title.ifBlank { item.fileName },
            durationMs = durationMs,
            sessions = sessions,
            coveragePercent = PlaybackHistoryPolicy.coveragePercent(sessions, durationMs),
            isCompleted = PlaybackHistoryPolicy.isCompleted(
                persistedCompleted = item.isWatchedCompleted,
                sessions = sessions,
                durationMs = durationMs,
            ),
        )
    }

    private fun postNotice(
        id: String,
        @StringRes resId: Int,
        tone: AppNoticeTone,
    ) {
        noticeSink(AppNotice.plain(id = id, text = texts.string(resId), tone = tone))
    }

    companion object {
        private const val TAG = "PlaybackHistoryViewModel"

        fun factory(
            repository: MediaRepository,
            mediaId: Long,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as? OneFrameApplication
                    ?: error("PlaybackHistoryViewModel.factory 需要 OneFrameApplication")
                PlaybackHistoryViewModel(
                    repository = repository,
                    mediaId = mediaId,
                    texts = AndroidPlaybackHistoryTextResources(application),
                )
            }
        }
    }
}
