/*
[INPUT]: 依赖 JUnit 4、kotlinx.coroutines（CompletableDeferred/CoroutineScope/SupervisorJob/withTimeout/flow.first）、kotlinx.coroutines.test（TestScope/UnconfinedTestDispatcher/runTest）、同包 PlayerViewModel/PlayerExternalMediaProvenance/PlayerUiState/PlayerLoadError/PlaybackQueueHandoff/ExternalMediaHandoff/ExternalMediaItem/ExternalMediaRequest/playerMediaAssociationKey/shouldRestoreMediaAssociation、data（MediaRepository/ImportedFolderEntity/MediaItemEntity）与 testing 的 MainDispatcherRule/Fake 存储/ViewModelTestTeardown（cancelViewModelScopeAndJoin、cancelAndJoinScope）
[OUTPUT]: 导出 PlayerViewModelTest（兄弟队列回退自然序与切集循环、队列文件夹名称映射 folderNames 写入与外部媒体空映射、播放队列交接消费与回退、外部媒体交接与缺失错误（本地文件与网络直链区分）、媒体不存在错误与 retryLoad 恢复、进度记录与重播/原位重试续播起点、后台睡眠定时停止标志写入与重播/重试/切集清除、随机播放切换、队列移除下标调整与撤销恢复、MediaSession 队列命令桥触发 ViewModel 切集、修改链接递增请求号并更换媒体键、内部媒体移除、同一媒体在途移除去重与重复调用等待同一结果、ViewModel mediaRemovalState 进行中/成功/失败状态与旋转恢复、失败后恢复重试与外部媒体拒绝移除、系统回收后台页面保留共享睡眠定时会话与队列命令处理器直至会话结束或前台恢复、配置重建保留共享会话与队列处理器、显式用户退出释放共享会话）
[POS]: ui/player ViewModel 的 JVM 单元测试，使用内存 Fake DAO（含阻塞 delete 的在途移除去重替身）与静态交接单例驱动真实 MediaRepository 与 viewModelScope，不依赖 ExoPlayer/Android 运行时。测试体在 MainDispatcherRule 默认 StandardTestDispatcher 上经 runTest 运行，仓库外部作用域与恢复调度器注入 UnconfinedTestDispatcher(testScheduler)；收尾先取消并等待每个视图模型的 viewModelScope，再取消并等待外部作用域。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.MediaItemDao
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.RepeatMode
import com.liyifan.oneframe.playback.PlaybackQueueCommands
import com.liyifan.oneframe.playback.PlaybackSessionLifecycle
import com.liyifan.oneframe.testing.FakeImportedFolderDao
import com.liyifan.oneframe.testing.FakeMediaItemDao
import com.liyifan.oneframe.testing.FakeTagDao
import com.liyifan.oneframe.testing.MainDispatcherRule
import com.liyifan.oneframe.testing.cancelAndJoinScope
import com.liyifan.oneframe.testing.cancelViewModelScopeAndJoin
import com.liyifan.oneframe.testing.makeMediaItem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Before
    fun clearHandoffsBefore() {
        PlaybackQueueHandoff.clear()
        ExternalMediaHandoff.clear()
        PlayerExternalMediaProvenance.clearForTest()
    }

    @After
    fun clearHandoffsAfter() {
        PlaybackQueueHandoff.clear()
        ExternalMediaHandoff.clear()
        PlayerExternalMediaProvenance.clearForTest()
        // 释放共享睡眠定时会话：否则其 IO 恢复协程可能在 resetMain 之后回到主调度器，
        // 触发协程机制致命异常并污染后续测试（UncaughtExceptionsBeforeTest）。
        PlaybackSessionHolder.resetForTest()
    }

    private data class Fixture(
        val viewModel: PlayerViewModel,
        val mediaDao: FakeMediaItemDao,
        val repository: MediaRepository,
    )

    private fun baseItems(): List<MediaItemEntity> = listOf(
        makeMediaItem(
            id = 1L,
            folderId = 1L,
            title = "Ep1",
            fileName = "ep1.mp4",
            mediaType = MediaType.VIDEO,
            relativePath = "ep1.mp4",
            parentPath = "",
            durationMs = 60_000L,
            positionMs = 20_000L,
        ),
        makeMediaItem(
            id = 2L,
            folderId = 1L,
            title = "Ep2",
            fileName = "ep2.mp4",
            mediaType = MediaType.VIDEO,
            relativePath = "ep2.mp4",
            parentPath = "",
            durationMs = 60_000L,
        ),
        makeMediaItem(
            id = 3L,
            folderId = 1L,
            title = "Ep10",
            fileName = "ep10.mp4",
            mediaType = MediaType.VIDEO,
            relativePath = "ep10.mp4",
            parentPath = "",
            durationMs = 60_000L,
        ),
        makeMediaItem(
            id = 4L,
            folderId = 1L,
            title = "Song",
            fileName = "song.mp3",
            mediaType = MediaType.AUDIO,
            relativePath = "song.mp3",
            parentPath = "",
            durationMs = 90_000L,
        ),
        makeMediaItem(
            id = 5L,
            folderId = 1L,
            title = "Sub",
            fileName = "sub.mp4",
            mediaType = MediaType.VIDEO,
            relativePath = "Season/sub.mp4",
            parentPath = "Season",
            durationMs = 60_000L,
        ),
    )

    private fun withPlayer(
        mediaId: Long,
        items: List<MediaItemEntity> = baseItems(),
        resumeRewindMs: Long = 0L,
        block: suspend TestScope.(Fixture) -> Unit,
    ) = runTest(mainDispatcherRule.testDispatcher) {
        val mediaDao = FakeMediaItemDao(initial = items)
        val folderDao = FakeImportedFolderDao(
            initial = listOf(
                ImportedFolderEntity(id = 1L, name = "Movies", sourcePath = "Movies", importedAt = 1L),
            ),
            mediaDao = mediaDao,
        )
        val externalScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))
        val repository = MediaRepository(
            folderDao = folderDao,
            mediaItemDao = mediaDao,
            externalScope = externalScope,
            tagDao = FakeTagDao(),
            associationDispatcher = UnconfinedTestDispatcher(testScheduler),
        )
        val viewModel = PlayerViewModel(
            repository = repository,
            mediaId = mediaId,
            resumeRewindMs = resumeRewindMs,
        )
        try {
            block(Fixture(viewModel, mediaDao, repository))
        } finally {
            viewModel.cancelViewModelScopeAndJoin()
            externalScope.cancelAndJoinScope()
            PlaybackQueueHandoff.clear()
            ExternalMediaHandoff.clear()
            PlayerExternalMediaProvenance.clearForTest()
        }
    }

    private suspend fun PlayerViewModel.awaitLoaded(): PlayerUiState = uiState.first { !it.isLoading }

    private suspend fun PlayerViewModel.useAndCancel(block: suspend (PlayerViewModel) -> Unit) {
        try {
            block(this)
        } finally {
            cancelViewModelScopeAndJoin()
        }
    }

    private fun newStoreViewModel(
        repository: MediaRepository,
        store: ViewModelStore,
        tracked: MutableList<PlayerViewModel>,
    ): PlayerViewModel {
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = PlayerViewModel(repository = repository, mediaId = 1L) as T
        }
        return ViewModelProvider(store, factory)[PlayerViewModel::class.java].also { tracked += it }
    }

    private fun acquireTestSleepTimer(owner: Any, restoreDispatcher: CoroutineDispatcher): PlayerSleepTimerCoordinator = PlaybackSessionHolder.acquireSleepTimer(
        owner = owner,
        storage = NoOpSleepTimerStorage,
        restoreDispatcher = restoreDispatcher,
    )

    @Test
    fun fallback_loads_natural_sorted_sibling_queue_and_switches_with_repeat_modes() = withPlayer(
        mediaId = 2L,
        resumeRewindMs = 5_000L,
    ) { fixture ->
        val viewModel = fixture.viewModel
        val loaded = viewModel.awaitLoaded()
        assertEquals(listOf(1L, 2L, 3L), loaded.siblings.map { item -> item.id })
        assertEquals(1, loaded.currentIndex)
        assertEquals(2L, loaded.item?.id)
        assertEquals(0L, loaded.startPositionMs)
        assertEquals(mapOf(1L to "Movies"), loaded.folderNames)
        assertTrue(loaded.hasPrevious)
        assertTrue(loaded.hasNext)

        viewModel.playNext()
        val next = viewModel.uiState.value
        assertEquals(3L, next.item?.id)
        assertEquals(2, next.currentIndex)
        assertEquals(1, next.playRequestId)
        assertEquals(mapOf(1L to "Movies"), next.folderNames)
        assertFalse(next.hasNext)

        viewModel.playNext()
        assertEquals(1, viewModel.uiState.value.playRequestId)

        viewModel.setRepeatMode(RepeatMode.ALL)
        viewModel.playNext()
        val wrapped = viewModel.uiState.value
        assertEquals(1L, wrapped.item?.id)
        assertEquals(0, wrapped.currentIndex)
        assertEquals(2, wrapped.playRequestId)
        assertEquals(15_000L, wrapped.startPositionMs)

        viewModel.playPrevious()
        val wrappedBack = viewModel.uiState.value
        assertEquals(3L, wrappedBack.item?.id)
        assertEquals(2, wrappedBack.currentIndex)
        assertEquals(3, wrappedBack.playRequestId)
    }

    @Test
    fun handoff_queue_skips_missing_items_and_falls_back_when_consumed_or_not_containing_request() = withPlayer(
        mediaId = 1L,
        resumeRewindMs = 5_000L,
    ) { fixture ->
        PlaybackQueueHandoff.set(listOf(3L, 999L, 1L, 2L), initialMediaId = 1L)
        PlayerViewModel(fixture.repository, mediaId = 1L, resumeRewindMs = 5_000L).useAndCancel { first ->
            val loaded = first.awaitLoaded()
            assertEquals(listOf(3L, 1L, 2L), loaded.siblings.map { item -> item.id })
            assertEquals(1, loaded.currentIndex)
            assertEquals(1L, loaded.item?.id)
            assertEquals(15_000L, loaded.startPositionMs)

            first.playNext()
            assertEquals(2L, first.uiState.value.item?.id)

            PlayerViewModel(fixture.repository, mediaId = 1L, resumeRewindMs = 5_000L).useAndCancel { second ->
                val fallback = second.awaitLoaded()
                assertEquals(listOf(1L, 2L, 3L), fallback.siblings.map { item -> item.id })
                assertEquals(0, fallback.currentIndex)
            }

            PlaybackQueueHandoff.set(listOf(99L, 100L))
            PlayerViewModel(fixture.repository, mediaId = 1L, resumeRewindMs = 5_000L).useAndCancel { third ->
                val thirdState = third.awaitLoaded()
                assertEquals(listOf(1L, 2L, 3L), thirdState.siblings.map { item -> item.id })
                assertEquals(0, thirdState.currentIndex)
            }
        }
    }

    @Test
    fun external_media_handoff_builds_negative_ids_and_reports_missing_request() {
        withPlayer(mediaId = EXTERNAL_MEDIA_ID) { fixture ->
            ExternalMediaHandoff.set(
                ExternalMediaRequest(
                    items = listOf(
                        ExternalMediaItem("https://example.com/a.mp4", "A", MediaType.VIDEO),
                        ExternalMediaItem("https://example.com/b.mp3", "B", MediaType.AUDIO),
                    ),
                    startIndex = 1,
                ),
            )
            PlaybackQueueHandoff.set(listOf(1L))
            PlayerViewModel(fixture.repository, mediaId = EXTERNAL_MEDIA_ID).useAndCancel { viewModel ->
                val state = viewModel.awaitLoaded()
                assertEquals(listOf(-1L, -2L), state.siblings.map { item -> item.id })
                assertEquals(1, state.currentIndex)
                assertEquals("B", state.item?.title)
                assertEquals(-1L, state.item?.folderId)
                assertEquals("https://example.com/b.mp3", state.item?.uri)
                assertTrue(state.folderNames.isEmpty())
                assertEquals(0L, state.startPositionMs)
                assertNull(state.loadError)
                assertNull(PlaybackQueueHandoff.consume())

                viewModel.recordPositionForItem(externalMediaItemId(0), 5_000L, 60_000L)
                assertEquals(5_000L, viewModel.sessionResumePositionMs(externalMediaItemId(0)))
                assertEquals(20_000L, fixture.mediaDao.currentItems().first { item -> item.id == 1L }.positionMs)

                viewModel.playNext()
                assertEquals(1, viewModel.uiState.value.currentIndex)
                viewModel.setRepeatMode(RepeatMode.ALL)
                viewModel.playNext()
                assertEquals(0, viewModel.uiState.value.currentIndex)
                assertEquals("A", viewModel.uiState.value.item?.title)

                val beforeReplay = viewModel.uiState.value.playRequestId
                viewModel.replayCurrent()
                assertEquals(beforeReplay + 1, viewModel.uiState.value.playRequestId)
                assertEquals(0L, viewModel.uiState.value.startPositionMs)
            }
        }

        withPlayer(mediaId = EXTERNAL_MEDIA_ID) { fixture ->
            ExternalMediaHandoff.clear()
            PlayerViewModel(fixture.repository, mediaId = EXTERNAL_MEDIA_ID).useAndCancel { viewModel ->
                val state = viewModel.awaitLoaded()
                assertEquals(PlayerLoadError.EXTERNAL_MEDIA_MISSING, state.loadError)
                assertNull(state.item)
                assertTrue(state.siblings.isEmpty())
            }
        }
    }

    @Test
    fun missing_local_external_file_reports_local_missing_and_network_reports_link_missing() = runTest(mainDispatcherRule.testDispatcher) {
        PlayerExternalMediaProvenance.remember("content://media/external/video/9")
        val mediaDao = FakeMediaItemDao(initial = baseItems())
        val folderDao = FakeImportedFolderDao(
            initial = listOf(
                ImportedFolderEntity(id = 1L, name = "Movies", sourcePath = "Movies", importedAt = 1L),
            ),
            mediaDao = mediaDao,
        )
        val externalScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))
        val repository = MediaRepository(
            folderDao = folderDao,
            mediaItemDao = mediaDao,
            externalScope = externalScope,
            tagDao = FakeTagDao(),
            associationDispatcher = UnconfinedTestDispatcher(testScheduler),
        )
        try {
            PlayerViewModel(repository, mediaId = EXTERNAL_MEDIA_ID).useAndCancel { localMissing ->
                assertEquals(
                    PlayerLoadError.EXTERNAL_LOCAL_MEDIA_MISSING,
                    localMissing.awaitLoaded().loadError,
                )

                PlayerExternalMediaProvenance.remember("https://example.com/lost.mp4")
                PlayerViewModel(repository, mediaId = EXTERNAL_MEDIA_ID).useAndCancel { networkMissing ->
                    assertEquals(
                        PlayerLoadError.EXTERNAL_MEDIA_MISSING,
                        networkMissing.awaitLoaded().loadError,
                    )
                }
            }
        } finally {
            externalScope.cancelAndJoinScope()
            PlayerExternalMediaProvenance.clearForTest()
        }
    }

    @Test
    fun missing_media_reports_load_error_and_ignores_replay_and_retry() = withPlayer(mediaId = 404L) { fixture ->
        val viewModel = fixture.viewModel
        val state = viewModel.awaitLoaded()
        assertEquals(PlayerLoadError.MEDIA_NOT_FOUND, state.loadError)
        assertNull(state.item)
        assertTrue(state.siblings.isEmpty())
        viewModel.replayCurrent()
        viewModel.retryCurrent()
        assertEquals(0, viewModel.uiState.value.playRequestId)
        assertEquals(0L, viewModel.uiState.value.startPositionMs)
    }

    @Test
    fun records_positions_and_computes_replay_and_retry_start_positions() = withPlayer(
        mediaId = 1L,
        resumeRewindMs = 5_000L,
    ) { fixture ->
        val viewModel = fixture.viewModel
        val loaded = viewModel.awaitLoaded()
        assertEquals(15_000L, loaded.startPositionMs)
        assertNull(viewModel.sessionResumePositionMs(1L))

        viewModel.recordPositionForItem(1L, 30_000L, 60_000L)
        assertEquals(30_000L, viewModel.sessionResumePositionMs(1L))
        assertEquals(30_000L, fixture.mediaDao.currentItems().first { item -> item.id == 1L }.positionMs)

        viewModel.recordPositionForItem(0L, 10_000L, 60_000L)
        assertNull(viewModel.sessionResumePositionMs(0L))
        viewModel.recordPositionForItem(1L, 30_000L, 0L)
        assertEquals(30_000L, viewModel.sessionResumePositionMs(1L))

        viewModel.recordPosition(25_000L, 60_000L)
        assertEquals(25_000L, viewModel.sessionResumePositionMs(1L))

        val beforeReplay = viewModel.uiState.value.playRequestId
        viewModel.replayCurrent()
        assertEquals(beforeReplay + 1, viewModel.uiState.value.playRequestId)
        assertEquals(0L, viewModel.uiState.value.startPositionMs)
        assertEquals(0L, viewModel.sessionResumePositionMs(1L))

        viewModel.recordPositionForItem(1L, 25_000L, 60_000L)
        viewModel.replayCurrent(persistProgress = false)
        assertEquals(0L, viewModel.uiState.value.startPositionMs)
        assertEquals(25_000L, viewModel.sessionResumePositionMs(1L))

        val beforeRetry = viewModel.uiState.value.playRequestId
        viewModel.retryCurrent()
        val retried = viewModel.uiState.value
        assertEquals(beforeRetry + 1, retried.playRequestId)
        assertEquals(20_000L, retried.startPositionMs)
        assertNull(retried.errorMessage)
        assertNull(retried.loadError)

        viewModel.recordPositionForItem(1L, 59_000L, 60_000L)
        assertEquals(0L, viewModel.sessionResumePositionMs(1L))
        viewModel.retryCurrent()
        assertEquals(0L, viewModel.uiState.value.startPositionMs)
    }

    @Test
    fun background_sleep_timer_end_flag_round_trips_and_clears_on_new_request() = withPlayer(mediaId = 1L) { fixture ->
        val viewModel = fixture.viewModel
        viewModel.awaitLoaded()
        assertFalse(viewModel.uiState.value.endedBySleepTimer)

        viewModel.markEndedBySleepTimer()
        assertTrue("后台 END_OF_CURRENT 停止必须写入 ViewModel 状态", viewModel.uiState.value.endedBySleepTimer)

        viewModel.replayCurrent()
        assertFalse("重播新请求后清除后台定时停止标志", viewModel.uiState.value.endedBySleepTimer)

        viewModel.markEndedBySleepTimer()
        viewModel.retryCurrent()
        assertFalse("重试新请求后清除后台定时停止标志", viewModel.uiState.value.endedBySleepTimer)

        viewModel.markEndedBySleepTimer()
        viewModel.playNext()
        assertFalse("切集后清除后台定时停止标志", viewModel.uiState.value.endedBySleepTimer)
    }

    @Test
    fun retry_without_session_position_reuses_initial_start_position() = withPlayer(
        mediaId = 1L,
        resumeRewindMs = 5_000L,
    ) { fixture ->
        val viewModel = fixture.viewModel
        val loaded = viewModel.awaitLoaded()
        assertEquals(15_000L, loaded.startPositionMs)
        viewModel.retryCurrent()
        assertEquals(15_000L, viewModel.uiState.value.startPositionMs)
        assertEquals(1, viewModel.uiState.value.playRequestId)
    }

    @Test
    fun shuffle_keeps_current_item_and_restores_original_order() = withPlayer(mediaId = 1L) { fixture ->
        val viewModel = fixture.viewModel
        viewModel.awaitLoaded()

        viewModel.setShuffle(true)
        val shuffled = viewModel.uiState.value
        assertTrue(shuffled.shuffleEnabled)
        assertEquals(1L, shuffled.item?.id)
        assertEquals(0, shuffled.currentIndex)
        assertEquals(3, shuffled.siblings.size)
        assertEquals(setOf(1L, 2L, 3L), shuffled.siblings.map { item -> item.id }.toSet())

        viewModel.setShuffle(false)
        val restored = viewModel.uiState.value
        assertFalse(restored.shuffleEnabled)
        assertEquals(listOf(1L, 2L, 3L), restored.siblings.map { item -> item.id })
        assertEquals(0, restored.currentIndex)
        assertEquals(1L, restored.item?.id)
    }

    @Test
    fun remove_queue_item_adjusts_index_rejects_invalid_and_undo_restores_position() = withPlayer(mediaId = 1L) { fixture ->
        val viewModel = fixture.viewModel
        viewModel.awaitLoaded()
        viewModel.playIndex(2)
        assertEquals(3L, viewModel.uiState.value.item?.id)
        assertEquals(2, viewModel.uiState.value.currentIndex)

        viewModel.removeQueueIndex(0)
        val afterRemove = viewModel.uiState.value
        assertEquals(listOf(2L, 3L), afterRemove.siblings.map { item -> item.id })
        assertEquals(1, afterRemove.currentIndex)
        assertEquals(3L, afterRemove.item?.id)
        val undo = afterRemove.undoQueueRemoval
        assertNotNull(undo)
        assertEquals(1L, undo?.item?.id)
        assertEquals(0, undo?.removedIndex)
        assertEquals(0, undo?.originalIndex)

        viewModel.undoQueueRemoval()
        val afterUndo = viewModel.uiState.value
        assertEquals(listOf(1L, 2L, 3L), afterUndo.siblings.map { item -> item.id })
        assertEquals(2, afterUndo.currentIndex)
        assertEquals(3L, afterUndo.item?.id)
        assertNull(afterUndo.undoQueueRemoval)

        viewModel.removeQueueIndex(2)
        viewModel.removeQueueIndex(9)
        assertEquals(listOf(1L, 2L, 3L), viewModel.uiState.value.siblings.map { item -> item.id })
        assertNull(viewModel.uiState.value.undoQueueRemoval)

        viewModel.playIndex(1)
        viewModel.removeQueueIndex(0)
        viewModel.removeQueueIndex(1)
        val single = viewModel.uiState.value
        assertEquals(listOf(2L), single.siblings.map { item -> item.id })
        assertEquals(0, single.currentIndex)
        assertEquals(3L, single.undoQueueRemoval?.item?.id)
        viewModel.removeQueueIndex(0)
        assertEquals(listOf(2L), viewModel.uiState.value.siblings.map { item -> item.id })
        assertEquals(3L, viewModel.uiState.value.undoQueueRemoval?.item?.id)
    }

    @Test
    fun shuffle_removal_undo_uses_removed_index_and_restores_original_order_when_shuffle_off() = withPlayer(
        mediaId = 1L,
    ) { fixture ->
        val viewModel = fixture.viewModel
        viewModel.awaitLoaded()
        viewModel.setShuffle(true)
        val removedCandidate = viewModel.uiState.value.siblings[2]

        viewModel.removeQueueIndex(2)
        val state = viewModel.uiState.value
        assertEquals(2, state.siblings.size)
        assertEquals(1L, state.item?.id)
        assertEquals(0, state.currentIndex)
        assertEquals(removedCandidate.id, state.undoQueueRemoval?.item?.id)
        assertEquals(2, state.undoQueueRemoval?.removedIndex)

        viewModel.undoQueueRemoval()
        val restored = viewModel.uiState.value
        assertEquals(3, restored.siblings.size)
        assertEquals(setOf(1L, 2L, 3L), restored.siblings.map { item -> item.id }.toSet())
        assertEquals(1L, restored.item?.id)
        assertNull(restored.undoQueueRemoval)

        viewModel.setShuffle(false)
        assertEquals(listOf(1L, 2L, 3L), viewModel.uiState.value.siblings.map { item -> item.id })
    }

    @Test
    fun media_session_queue_commands_advance_and_rewind_viewmodel_queue() = withPlayer(mediaId = 1L) { fixture ->
        val viewModel = fixture.viewModel
        viewModel.awaitLoaded()
        assertTrue(PlaybackQueueCommands.canGoNext())
        assertFalse(PlaybackQueueCommands.canGoPrevious())

        assertTrue(PlaybackQueueCommands.goNext())
        assertEquals(2L, viewModel.uiState.value.item?.id)
        assertEquals(1, viewModel.uiState.value.playRequestId)
        assertTrue(PlaybackQueueCommands.canGoPrevious())

        assertTrue(PlaybackQueueCommands.goPrevious())
        assertEquals(1L, viewModel.uiState.value.item?.id)
        assertEquals(2, viewModel.uiState.value.playRequestId)
    }

    @Test
    fun retry_load_recovers_after_media_is_reimported() = withPlayer(mediaId = 404L) { fixture ->
        val viewModel = fixture.viewModel
        val missing = viewModel.awaitLoaded()
        assertEquals(PlayerLoadError.MEDIA_NOT_FOUND, missing.loadError)
        assertNull(missing.item)

        fixture.mediaDao.setItems(
            listOf(
                makeMediaItem(
                    id = 404L,
                    folderId = 1L,
                    title = "Recovered",
                    fileName = "recovered.mp4",
                    mediaType = MediaType.VIDEO,
                    relativePath = "recovered.mp4",
                    parentPath = "",
                    durationMs = 60_000L,
                ),
            ),
        )
        viewModel.retryLoad()
        val recovered = viewModel.awaitLoaded()
        assertNull(recovered.loadError)
        assertEquals(404L, recovered.item?.id)
        assertEquals("Recovered", recovered.item?.title)
    }

    @Test
    fun load_external_url_switches_media_key_and_bumps_request_for_subtitle_lyrics_restore() {
        withPlayer(mediaId = EXTERNAL_MEDIA_ID) { fixture ->
            val oldUri = "https://example.com/old.mp4"
            val newUri = "https://example.com/new.mp4"
            ExternalMediaHandoff.set(
                ExternalMediaRequest(
                    items = listOf(ExternalMediaItem(oldUri, "Old", MediaType.VIDEO)),
                    startIndex = 0,
                ),
            )
            PlayerViewModel(fixture.repository, mediaId = EXTERNAL_MEDIA_ID).useAndCancel { viewModel ->
                val before = viewModel.awaitLoaded()
                val beforeKey = playerMediaAssociationKey(before.item!!.id, before.item!!.uri)

                viewModel.loadExternalUrl(newUri, "New", MediaType.AUDIO)
                val after = viewModel.uiState.value
                assertEquals(EXTERNAL_MEDIA_ID, after.item?.id)
                assertEquals(newUri, after.item?.uri)
                assertEquals("New", after.item?.title)
                assertEquals(MediaType.AUDIO, after.item?.mediaType)
                assertEquals(before.playRequestId + 1, after.playRequestId)
                assertEquals(listOf(newUri), after.siblings.map { it.uri })
                assertTrue(shouldRestoreMediaAssociation(beforeKey, after.item!!.id, after.item!!.uri))
                assertFalse(shouldRestoreMediaAssociation(beforeKey, before.item!!.id, before.item!!.uri))
            }
        }
    }

    @Test
    fun remove_current_media_from_library_removes_only_internal_item() = withPlayer(mediaId = 1L) { fixture ->
        val viewModel = fixture.viewModel
        viewModel.awaitLoaded()
        val result = CompletableDeferred<Boolean>()
        viewModel.removeCurrentMediaFromLibrary { result.complete(it) }
        assertTrue(withTimeout(5_000L) { result.await() })
        assertNull(fixture.mediaDao.currentItems().firstOrNull { it.id == 1L })
        assertTrue(fixture.mediaDao.currentItems().any { it.id == 2L })
    }

    @Test
    fun cleared_viewmodel_keeps_shared_session_on_system_reclaim_and_releases_on_finish() = withPlayer(
        mediaId = 1L,
    ) { fixture ->
        PlaybackSessionHolder.resetForTest()
        val viewModels = mutableListOf<PlayerViewModel>()
        val restoreDispatcher = UnconfinedTestDispatcher(testScheduler)
        try {
            val reclaimStore = ViewModelStore()
            val reclaimViewModel = newStoreViewModel(fixture.repository, reclaimStore, viewModels)
            reclaimViewModel.awaitLoaded()
            val sharedCoordinator = reclaimViewModel.sleepTimer
            reclaimViewModel.recordHostActivityDestroyState(isChangingConfigurations = false, isFinishing = false)
            reclaimStore.clear()
            val probeOwner = Any()
            val probedCoordinator = acquireTestSleepTimer(probeOwner, restoreDispatcher)
            assertSame(
                "系统回收后台 Activity 未 finish，共享睡眠定时协调器必须保留",
                sharedCoordinator,
                probedCoordinator,
            )
            PlaybackSessionHolder.releaseSleepTimer(probeOwner, keepSession = true)

            val finishStore = ViewModelStore()
            val finishViewModel = newStoreViewModel(fixture.repository, finishStore, viewModels)
            finishViewModel.awaitLoaded()
            val finishingCoordinator = finishViewModel.sleepTimer
            finishViewModel.recordHostActivityDestroyState(isChangingConfigurations = false, isFinishing = true)
            finishStore.clear()
            val afterFinishOwner = Any()
            val afterFinishCoordinator = acquireTestSleepTimer(afterFinishOwner, restoreDispatcher)
            assertNotSame(
                "Activity 真正 finish 时必须释放共享睡眠定时会话",
                finishingCoordinator,
                afterFinishCoordinator,
            )
            PlaybackSessionHolder.releaseSleepTimer(afterFinishOwner)

            val exitStore = ViewModelStore()
            val exitViewModel = newStoreViewModel(fixture.repository, exitStore, viewModels)
            exitViewModel.awaitLoaded()
            val exitCoordinator = exitViewModel.sleepTimer
            exitViewModel.markUserExit()
            exitStore.clear()
            val afterExitOwner = Any()
            val afterExitCoordinator = acquireTestSleepTimer(afterExitOwner, restoreDispatcher)
            assertNotSame(
                "错误页返回或系统返回显式登记用户退出后，onCleared 必须清理共享睡眠定时会话",
                exitCoordinator,
                afterExitCoordinator,
            )
            PlaybackSessionHolder.releaseSleepTimer(afterExitOwner)
        } finally {
            viewModels.asReversed().forEach { it.cancelViewModelScopeAndJoin() }
            PlaybackSessionHolder.resetForTest()
        }
    }

    @Test
    fun kept_background_session_retains_queue_commands_until_session_end_or_foreground_restore() = withPlayer(mediaId = 1L) { fixture ->
        PlaybackQueueCommands.clearForTest()
        PlaybackSessionHolder.resetForTest()
        val viewModels = mutableListOf<PlayerViewModel>()
        try {
            val reclaimStore = ViewModelStore()
            val reclaimed = newStoreViewModel(fixture.repository, reclaimStore, viewModels)
            reclaimed.awaitLoaded()
            assertTrue(PlaybackQueueCommands.canGoNext())
            reclaimed.recordHostActivityDestroyState(
                isChangingConfigurations = false,
                isFinishing = false,
            )
            reclaimStore.clear()
            assertTrue(
                "系统回收后台 Activity 后保留队列命令处理器，MediaSession 上一首/下一首仍可切集",
                PlaybackQueueCommands.canGoNext(),
            )
            assertTrue(PlaybackQueueCommands.goNext())
            assertEquals(2L, reclaimed.uiState.value.item?.id)

            PlaybackSessionLifecycle.notifySessionStopped()
            assertFalse(
                "播放会话真正结束广播后必须注销保留的队列命令处理器",
                PlaybackQueueCommands.canGoNext(),
            )

            val secondStore = ViewModelStore()
            val second = newStoreViewModel(fixture.repository, secondStore, viewModels)
            second.awaitLoaded()
            assertTrue(PlaybackQueueCommands.canGoNext())
            second.recordHostActivityDestroyState(
                isChangingConfigurations = false,
                isFinishing = false,
            )
            secondStore.clear()
            assertTrue(PlaybackQueueCommands.canGoNext())

            val foregroundStore = ViewModelStore()
            val foreground = newStoreViewModel(fixture.repository, foregroundStore, viewModels)
            foreground.awaitLoaded()
            assertTrue(
                "恢复前台的新 ViewModel 注册处理器并注销保留旧处理器，队列命令仍可用",
                PlaybackQueueCommands.canGoNext(),
            )
            foreground.recordHostActivityDestroyState(
                isChangingConfigurations = false,
                isFinishing = true,
            )
            foregroundStore.clear()
            assertFalse(
                "前台 ViewModel 真正 finish 清理会话后不得残留重复注册的队列处理器",
                PlaybackQueueCommands.canGoNext(),
            )
        } finally {
            viewModels.asReversed().forEach { it.cancelViewModelScopeAndJoin() }
            PlaybackQueueCommands.clearForTest()
            PlaybackSessionHolder.resetForTest()
        }
    }

    @Test
    fun remove_current_media_from_library_dedupes_inflight_same_media_and_releases_after_completion() = runTest(mainDispatcherRule.testDispatcher) {
        val mediaDao = FakeMediaItemDao(initial = baseItems())
        val blockingDao = object : MediaItemDao by mediaDao {
            val deleteStarted = CompletableDeferred<Unit>()
            val releaseDelete = CompletableDeferred<Unit>()
            var deleteCalls = 0
            override suspend fun deleteByIds(ids: List<Long>): Int {
                deleteCalls++
                deleteStarted.complete(Unit)
                releaseDelete.await()
                return mediaDao.deleteByIds(ids)
            }
        }
        val folderDao = FakeImportedFolderDao(
            initial = listOf(
                ImportedFolderEntity(id = 1L, name = "Movies", sourcePath = "Movies", importedAt = 1L),
            ),
            mediaDao = mediaDao,
        )
        val externalScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))
        val repository = MediaRepository(
            folderDao = folderDao,
            mediaItemDao = blockingDao,
            externalScope = externalScope,
            tagDao = FakeTagDao(),
            associationDispatcher = UnconfinedTestDispatcher(testScheduler),
        )
        val viewModel = PlayerViewModel(repository = repository, mediaId = 1L)
        try {
            viewModel.awaitLoaded()
            val firstResult = CompletableDeferred<Boolean>()
            val duplicateResult = CompletableDeferred<Boolean>()
            viewModel.removeCurrentMediaFromLibrary { firstResult.complete(it) }
            withTimeout(5_000L) { blockingDao.deleteStarted.await() }
            assertEquals(
                "在途移除状态由 ViewModel 持有供旋转恢复",
                1L,
                viewModel.mediaRemovalState.value.removingMediaId,
            )
            viewModel.removeCurrentMediaFromLibrary { duplicateResult.complete(it) }
            assertFalse(
                "同一媒体在途移除期间重复调用等待同一结果而非立即回调",
                duplicateResult.isCompleted,
            )
            assertEquals("同一媒体在途移除只允许一次 delete", 1, blockingDao.deleteCalls)

            blockingDao.releaseDelete.complete(Unit)
            assertTrue(withTimeout(5_000L) { firstResult.await() })
            assertTrue(
                "重复调用在在途请求完成后收到同一结果且只回调一次",
                withTimeout(5_000L) { duplicateResult.await() },
            )
            assertNull(mediaDao.currentItems().firstOrNull { it.id == 1L })
            assertEquals(1, blockingDao.deleteCalls)
            assertEquals(null, viewModel.mediaRemovalState.value.removingMediaId)
            assertEquals(1L, viewModel.mediaRemovalState.value.removedMediaId)
            viewModel.consumeMediaRemovalResult()
            assertNull(viewModel.mediaRemovalState.value.removedMediaId)
        } finally {
            blockingDao.releaseDelete.complete(Unit)
            viewModel.cancelViewModelScopeAndJoin()
            externalScope.cancelAndJoinScope()
        }
    }

    @Test
    fun remove_current_media_from_library_failure_restores_retry_after_inflight_cleared() = withPlayer(
        mediaId = 1L,
    ) { fixture ->
        val viewModel = fixture.viewModel
        viewModel.awaitLoaded()
        fixture.mediaDao.deleteFailure = IllegalStateException("delete failed")
        val failed = CompletableDeferred<Boolean>()
        viewModel.removeCurrentMediaFromLibrary { failed.complete(it) }
        assertFalse(withTimeout(5_000L) { failed.await() })
        assertTrue(fixture.mediaDao.currentItems().any { it.id == 1L })
        val failedState = viewModel.mediaRemovalState.value
        assertNull("失败后必须清除进行中状态以恢复操作", failedState.removingMediaId)
        assertEquals("失败媒体保留供旋转后继续显示错误", 1L, failedState.failedMediaId)
        assertNull(failedState.removedMediaId)

        viewModel.clearMediaRemovalFailure()
        assertNull(viewModel.mediaRemovalState.value.failedMediaId)

        fixture.mediaDao.deleteFailure = null
        val retried = CompletableDeferred<Boolean>()
        viewModel.removeCurrentMediaFromLibrary { retried.complete(it) }
        assertTrue(withTimeout(5_000L) { retried.await() })
        assertNull(fixture.mediaDao.currentItems().firstOrNull { it.id == 1L })
        assertEquals(1L, viewModel.mediaRemovalState.value.removedMediaId)
    }

    @Test
    fun remove_current_media_rejects_external_media() {
        withPlayer(mediaId = EXTERNAL_MEDIA_ID) { fixture ->
            ExternalMediaHandoff.set(
                ExternalMediaRequest(
                    items = listOf(ExternalMediaItem("https://example.com/a.mp4", "A", MediaType.VIDEO)),
                    startIndex = 0,
                ),
            )
            val viewModel = PlayerViewModel(fixture.repository, mediaId = EXTERNAL_MEDIA_ID)
            val state = viewModel.awaitLoaded()
            assertEquals(EXTERNAL_MEDIA_ID, state.item?.id)
            val result = CompletableDeferred<Boolean>()
            viewModel.removeCurrentMediaFromLibrary { result.complete(it) }
            assertFalse(withTimeout(5_000L) { result.await() })
            assertTrue(fixture.mediaDao.currentItems().any { it.id == 1L })
        }
    }

    @Test
    fun configuration_change_keeps_shared_session_and_queue_handler() = withPlayer(mediaId = 1L) { fixture ->
        PlaybackQueueCommands.clearForTest()
        PlaybackSessionHolder.resetForTest()
        val viewModels = mutableListOf<PlayerViewModel>()
        try {
            val store = ViewModelStore()
            val viewModel = newStoreViewModel(fixture.repository, store, viewModels)
            viewModel.awaitLoaded()
            val coordinator = viewModel.sleepTimer
            viewModel.recordHostActivityDestroyState(
                isChangingConfigurations = true,
                isFinishing = true,
            )
            store.clear()

            val probeOwner = Any()
            val probed = PlaybackSessionHolder.acquireSleepTimer(
                owner = probeOwner,
                storage = NoOpSleepTimerStorage,
                restoreDispatcher = UnconfinedTestDispatcher(testScheduler),
            )
            assertSame(
                "配置重建（即使 isFinishing=true）必须保留共享睡眠定时会话",
                coordinator,
                probed,
            )
            assertTrue(
                "配置重建保留队列命令处理器",
                PlaybackQueueCommands.canGoNext(),
            )
            PlaybackSessionHolder.releaseSleepTimer(probeOwner)
        } finally {
            viewModels.asReversed().forEach { it.cancelViewModelScopeAndJoin() }
            PlaybackQueueCommands.clearForTest()
            PlaybackSessionHolder.resetForTest()
        }
    }
}
