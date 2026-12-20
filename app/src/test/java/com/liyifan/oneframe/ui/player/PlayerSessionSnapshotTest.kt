/*
[INPUT]: 依赖 JUnit 4、androidx.lifecycle.SavedStateHandle、kotlinx.coroutines（CoroutineDispatcher/CoroutineScope/SupervisorJob/flow.first）、kotlinx.coroutines.test（UnconfinedTestDispatcher/runTest）、主源码 PlayerViewModel/PlayerSessionSnapshot/PlayerSessionSnapshotCodec/ExternalSessionItem/PlaybackQueueHandoff/ExternalMediaHandoff/ExternalMediaRequest/ExternalMediaItem/EXTERNAL_MEDIA_ID 与 testing 的 MainDispatcherRule/Fake 存储/ViewModelTestTeardown（cancelViewModelScopeAndJoin、cancelAndJoinScope）
[OUTPUT]: 导出 PlayerSessionSnapshotTest（快照编解码往返与坏数据拒绝、有界编码上限与当前项降级/跳过、超大队列写入 SavedStateHandle 自动降级并可安全恢复、内部与外部媒体进程恢复队列/索引/位置/重复状态/随机状态且 resumePaused 不自动开播、内部媒体恢复以库进度覆盖旧快照位置、会话横竖屏覆盖经 SavedStateHandle 跨重建保持与清除）
[POS]: test/ui/player 的会话快照与进程恢复单测；锁定 PL-10 进程回收后由 SavedStateHandle 恢复会话且初始保持暂停态，以及快照编码不超过 64KiB 上限、超限降级仅保存当前条目避免 TransactionTooLargeException。视图模型在测试收尾先取消并等待 viewModelScope 结束，再取消仓库外部作用域。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.lifecycle.SavedStateHandle
import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.RepeatMode
import com.liyifan.oneframe.testing.FakeImportedFolderDao
import com.liyifan.oneframe.testing.FakeMediaItemDao
import com.liyifan.oneframe.testing.FakeTagDao
import com.liyifan.oneframe.testing.MainDispatcherRule
import com.liyifan.oneframe.testing.cancelAndJoinScope
import com.liyifan.oneframe.testing.cancelViewModelScopeAndJoin
import com.liyifan.oneframe.testing.makeMediaItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerSessionSnapshotTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Before
    fun clearBefore() {
        PlaybackQueueHandoff.clear()
        ExternalMediaHandoff.clear()
    }

    @After
    fun clearAfter() {
        PlaybackQueueHandoff.clear()
        ExternalMediaHandoff.clear()
        // 释放共享睡眠定时会话，避免其 IO 恢复协程在 resetMain 之后回到主调度器污染后续测试。
        PlaybackSessionHolder.resetForTest()
    }

    private fun internalItems(): List<MediaItemEntity> = listOf(
        makeMediaItem(id = 1L, folderId = 1L, title = "Ep1", fileName = "ep1.mp4", mediaType = MediaType.VIDEO, relativePath = "ep1.mp4", parentPath = "", durationMs = 60_000L),
        makeMediaItem(id = 2L, folderId = 1L, title = "Ep2", fileName = "ep2.mp4", mediaType = MediaType.VIDEO, relativePath = "ep2.mp4", parentPath = "", durationMs = 60_000L),
        makeMediaItem(id = 3L, folderId = 1L, title = "Ep3", fileName = "ep3.mp4", mediaType = MediaType.VIDEO, relativePath = "ep3.mp4", parentPath = "", durationMs = 60_000L),
    )

    private class RepoFixture(
        val repository: MediaRepository,
        val externalScope: CoroutineScope,
    )

    private fun buildRepository(items: List<MediaItemEntity>, dispatcher: CoroutineDispatcher): RepoFixture {
        val mediaDao = FakeMediaItemDao(initial = items)
        val folderDao = FakeImportedFolderDao(
            initial = listOf(
                ImportedFolderEntity(id = 1L, name = "Movies", sourcePath = "Movies", importedAt = 1L),
            ),
            mediaDao = mediaDao,
        )
        val externalScope = CoroutineScope(SupervisorJob() + dispatcher)
        return RepoFixture(
            repository = MediaRepository(
                folderDao = folderDao,
                mediaItemDao = mediaDao,
                externalScope = externalScope,
                tagDao = FakeTagDao(),
                associationDispatcher = dispatcher,
            ),
            externalScope = externalScope,
        )
    }

    private suspend fun PlayerViewModel.awaitLoaded(): PlayerUiState = uiState.first { !it.isLoading }

    @Test
    fun codec_roundtrips_internal_and_external_snapshots_with_arbitrary_text() {
        val internal = PlayerSessionSnapshot(
            external = false,
            internalIds = listOf(1L, 2L, 3L),
            originalInternalIds = listOf(1L, 2L, 3L),
            currentIndex = 1,
            positionMs = 15_000L,
            repeatMode = RepeatMode.ALL,
            shuffleEnabled = true,
            wasPlaying = false,
        )
        assertEquals(internal, PlayerSessionSnapshotCodec.decode(PlayerSessionSnapshotCodec.encode(internal)))

        val external = PlayerSessionSnapshot(
            external = true,
            externalItems = listOf(
                ExternalSessionItem(-1L, "https://example.com/a.mp4?sig=1:2|3", "标题:一|二\n换行", MediaType.VIDEO),
                ExternalSessionItem(-2L, "https://example.com/b.mp3", "Song", MediaType.AUDIO),
            ),
            originalExternalItems = listOf(
                ExternalSessionItem(-1L, "https://example.com/a.mp4?sig=1:2|3", "标题:一|二\n换行", MediaType.VIDEO),
                ExternalSessionItem(-2L, "https://example.com/b.mp3", "Song", MediaType.AUDIO),
            ),
            currentIndex = 1,
            positionMs = 7_500L,
            repeatMode = RepeatMode.ONE,
            shuffleEnabled = false,
            wasPlaying = true,
        )
        assertEquals(external, PlayerSessionSnapshotCodec.decode(PlayerSessionSnapshotCodec.encode(external)))
    }

    @Test
    fun codec_rejects_malformed_or_out_of_range_payloads() {
        assertNull(PlayerSessionSnapshotCodec.decode(""))
        assertNull(PlayerSessionSnapshotCodec.decode("v2:1:0:0:OFF:0:0:0:0:0:0:0"))
        val invalidIndex = PlayerSessionSnapshot(
            external = false,
            internalIds = listOf(1L, 2L),
            originalInternalIds = listOf(1L, 2L),
            currentIndex = 2,
            positionMs = 0L,
            repeatMode = RepeatMode.OFF,
            shuffleEnabled = false,
            wasPlaying = true,
        )
        assertNull(PlayerSessionSnapshotCodec.decode(PlayerSessionSnapshotCodec.encode(invalidIndex)))
        assertNull(PlayerSessionSnapshotCodec.decode("v1:1:0:0:OFF:0:0:0:99"))
    }

    @Test
    fun internal_session_restores_queue_index_position_repeat_shuffle_and_stays_paused() = runTest(mainDispatcherRule.testDispatcher) {
        val fixture = buildRepository(internalItems(), UnconfinedTestDispatcher(testScheduler))
        val handle = SavedStateHandle()
        val first = PlayerViewModel(fixture.repository, mediaId = 1L, savedStateHandle = handle)
        try {
            first.awaitLoaded()
            first.playIndex(1)
            first.setRepeatMode(RepeatMode.ALL)
            first.setShuffle(true)
            val expectedIds = first.uiState.value.siblings.map { it.id }
            val currentId = first.uiState.value.item?.id
                ?: error("当前条目缺失")
            first.recordPositionForItem(currentId, 25_000L, 60_000L)

            val restored = PlayerViewModel(fixture.repository, mediaId = 1L, savedStateHandle = handle)
            try {
                val state = restored.awaitLoaded()
                assertEquals(expectedIds, state.siblings.map { it.id })
                assertEquals(currentId, state.item?.id)
                assertEquals(25_000L, state.startPositionMs)
                assertEquals(RepeatMode.ALL, state.repeatMode)
                assertTrue(state.shuffleEnabled)
                assertTrue(state.resumePaused)

                restored.consumeResumePaused()
                assertFalse(restored.uiState.value.resumePaused)
            } finally {
                restored.cancelViewModelScopeAndJoin()
            }
        } finally {
            first.cancelViewModelScopeAndJoin()
            fixture.externalScope.cancelAndJoinScope()
        }
    }

    @Test
    fun internal_session_restore_prefers_newer_library_progress_over_snapshot_position() = runTest(mainDispatcherRule.testDispatcher) {
        val items = internalItems().map { item ->
            if (item.id == 1L) item.copy(positionMs = 30_000L) else item
        }
        val fixture = buildRepository(items, UnconfinedTestDispatcher(testScheduler))
        val handle = SavedStateHandle()
        handle["player_session_snapshot_v1"] = PlayerSessionSnapshotCodec.encode(
            PlayerSessionSnapshot(
                external = false,
                internalIds = listOf(1L, 2L, 3L),
                originalInternalIds = listOf(1L, 2L, 3L),
                currentIndex = 0,
                positionMs = 5_000L,
                repeatMode = RepeatMode.OFF,
                shuffleEnabled = false,
                wasPlaying = true,
            ),
        )
        val restored = PlayerViewModel(
            repository = fixture.repository,
            mediaId = 1L,
            resumeRewindMs = 0L,
            savedStateHandle = handle,
        )
        try {
            val state = restored.awaitLoaded()
            assertEquals(listOf(1L, 2L, 3L), state.siblings.map { it.id })
            assertEquals(0, state.currentIndex)
            assertEquals(30_000L, state.startPositionMs)
            assertTrue(state.resumePaused)
        } finally {
            restored.cancelViewModelScopeAndJoin()
            fixture.externalScope.cancelAndJoinScope()
        }
    }

    @Test
    fun orientation_session_override_survives_saved_state_recreate_and_clears() = runTest(mainDispatcherRule.testDispatcher) {
        val fixture = buildRepository(internalItems(), UnconfinedTestDispatcher(testScheduler))
        val handle = SavedStateHandle()
        val first = PlayerViewModel(fixture.repository, mediaId = 1L, savedStateHandle = handle)
        var restored: PlayerViewModel? = null
        var cleared: PlayerViewModel? = null
        try {
            first.awaitLoaded()
            assertNull(first.orientationOverride.value)

            first.setOrientationOverride(123)
            assertEquals(123, first.orientationOverride.value)

            val restoredViewModel = PlayerViewModel(fixture.repository, mediaId = 1L, savedStateHandle = handle)
            restored = restoredViewModel
            assertEquals(123, restoredViewModel.orientationOverride.value)

            restoredViewModel.clearOrientationOverride()
            assertNull(restoredViewModel.orientationOverride.value)

            val clearedViewModel = PlayerViewModel(fixture.repository, mediaId = 2L, savedStateHandle = handle)
            cleared = clearedViewModel
            assertNull(clearedViewModel.orientationOverride.value)
        } finally {
            cleared?.cancelViewModelScopeAndJoin()
            restored?.cancelViewModelScopeAndJoin()
            first.cancelViewModelScopeAndJoin()
            fixture.externalScope.cancelAndJoinScope()
        }
    }

    @Test
    fun bounded_encode_keeps_full_snapshot_under_limit_and_degrades_huge_queue_to_current_item() {
        val small = PlayerSessionSnapshot(
            external = false,
            internalIds = listOf(1L, 2L, 3L),
            originalInternalIds = listOf(1L, 2L, 3L),
            currentIndex = 1,
            positionMs = 15_000L,
            repeatMode = RepeatMode.ALL,
            shuffleEnabled = true,
            wasPlaying = false,
        )
        val full = PlayerSessionSnapshotCodec.encodeBounded(small)
        assertTrue(full is PlayerSessionSnapshotEncoding.Full)
        assertEquals(small, PlayerSessionSnapshotCodec.decode((full as PlayerSessionSnapshotEncoding.Full).encoded))

        val hugeExternalItems = List(200) { index ->
            ExternalSessionItem(
                id = -1L - index,
                uri = "https://example.com/media/$index/" + "a".repeat(2_000),
                title = "标题 $index",
                mediaType = MediaType.VIDEO,
            )
        }
        val huge = PlayerSessionSnapshot(
            external = true,
            externalItems = hugeExternalItems,
            originalExternalItems = hugeExternalItems,
            currentIndex = 77,
            positionMs = 42_000L,
            repeatMode = RepeatMode.ONE,
            shuffleEnabled = true,
            wasPlaying = true,
        )
        assertTrue(PlayerSessionSnapshotCodec.encode(huge).toByteArray(Charsets.UTF_8).size > PlayerSessionSnapshotCodec.MAX_ENCODED_BYTES)
        val degraded = PlayerSessionSnapshotCodec.encodeBounded(huge)
        assertTrue(degraded is PlayerSessionSnapshotEncoding.Degraded)
        val encoded = (degraded as PlayerSessionSnapshotEncoding.Degraded).encoded
        assertTrue(encoded.toByteArray(Charsets.UTF_8).size <= PlayerSessionSnapshotCodec.MAX_ENCODED_BYTES)
        val decoded = PlayerSessionSnapshotCodec.decode(encoded)
        assertEquals(listOf(hugeExternalItems[77]), decoded?.externalItems)
        assertEquals(listOf(hugeExternalItems[77]), decoded?.originalExternalItems)
        assertEquals(0, decoded?.currentIndex)
        assertEquals(42_000L, decoded?.positionMs)
        assertEquals(RepeatMode.ONE, decoded?.repeatMode)
        assertEquals(true, decoded?.shuffleEnabled)
        assertEquals(true, decoded?.wasPlaying)
    }

    @Test
    fun bounded_encode_skips_when_single_degraded_item_still_exceeds_limit() {
        val oversizedItem = ExternalSessionItem(
            id = -1L,
            uri = "https://example.com/" + "x".repeat(PlayerSessionSnapshotCodec.MAX_ENCODED_BYTES + 1),
            title = "Big",
            mediaType = MediaType.VIDEO,
        )
        val snapshot = PlayerSessionSnapshot(
            external = true,
            externalItems = listOf(oversizedItem),
            originalExternalItems = listOf(oversizedItem),
            currentIndex = 0,
            positionMs = 0L,
            repeatMode = RepeatMode.OFF,
            shuffleEnabled = false,
            wasPlaying = true,
        )
        assertEquals(
            PlayerSessionSnapshotEncoding.Skipped,
            PlayerSessionSnapshotCodec.encodeBounded(snapshot),
        )
        val degraded = PlayerSessionSnapshot(
            external = false,
            internalIds = listOf(1L, 2L, 3L),
            originalInternalIds = listOf(1L, 2L, 3L),
            currentIndex = 2,
            positionMs = 5_000L,
            repeatMode = RepeatMode.OFF,
            shuffleEnabled = false,
            wasPlaying = true,
        ).degradedToCurrentItem()
        assertEquals(listOf(3L), degraded?.internalIds)
        assertEquals(listOf(3L), degraded?.originalInternalIds)
        assertEquals(0, degraded?.currentIndex)
    }

    @Test
    fun huge_external_queue_degrades_in_saved_state_and_restores_current_item_safely() = runTest(mainDispatcherRule.testDispatcher) {
        val fixture = buildRepository(internalItems(), UnconfinedTestDispatcher(testScheduler))
        val handle = SavedStateHandle()
        val items = List(80) { index ->
            ExternalMediaItem(
                uri = "https://example.com/$index/" + "b".repeat(2_000),
                title = "Media $index",
                mediaType = MediaType.VIDEO,
            )
        }
        val startIndex = 35
        ExternalMediaHandoff.set(ExternalMediaRequest(items = items, startIndex = startIndex))
        val first = PlayerViewModel(fixture.repository, EXTERNAL_MEDIA_ID, savedStateHandle = handle)
        var restored: PlayerViewModel? = null
        try {
            val loaded = first.awaitLoaded()
            val current = loaded.item!!
            assertEquals(items[startIndex].uri, current.uri)
            val encoded = handle.get<String>("player_session_snapshot_v1")
            assertTrue(encoded != null)
            assertTrue(
                "写入 SavedStateHandle 的快照不得超过上限",
                encoded!!.toByteArray(Charsets.UTF_8).size <= PlayerSessionSnapshotCodec.MAX_ENCODED_BYTES,
            )
            first.recordPositionForItem(current.id, 12_000L, 60_000L)

            ExternalMediaHandoff.clear()
            val restoredViewModel = PlayerViewModel(fixture.repository, EXTERNAL_MEDIA_ID, savedStateHandle = handle)
            restored = restoredViewModel
            val state = restoredViewModel.awaitLoaded()
            assertEquals(listOf(current.id), state.siblings.map { it.id })
            assertEquals(current.uri, state.item?.uri)
            assertEquals(0, state.currentIndex)
            assertEquals(12_000L, state.startPositionMs)
            assertTrue(state.resumePaused)
        } finally {
            restored?.cancelViewModelScopeAndJoin()
            first.cancelViewModelScopeAndJoin()
            fixture.externalScope.cancelAndJoinScope()
        }
    }

    @Test
    fun external_session_restores_items_and_position_without_handoff() = runTest(mainDispatcherRule.testDispatcher) {
        val fixture = buildRepository(internalItems(), UnconfinedTestDispatcher(testScheduler))
        val handle = SavedStateHandle()
        ExternalMediaHandoff.set(
            ExternalMediaRequest(
                items = listOf(
                    ExternalMediaItem("https://example.com/a.mp4", "A", MediaType.VIDEO),
                    ExternalMediaItem("https://example.com/b.mp3", "B", MediaType.AUDIO),
                ),
                startIndex = 0,
            ),
        )
        val first = PlayerViewModel(fixture.repository, EXTERNAL_MEDIA_ID, savedStateHandle = handle)
        var restored: PlayerViewModel? = null
        try {
            first.awaitLoaded()
            first.playIndex(1)
            first.setRepeatMode(RepeatMode.ONE)
            first.recordPositionForItem(externalMediaItemId(1), 12_000L, 60_000L)

            ExternalMediaHandoff.clear()
            val restoredViewModel = PlayerViewModel(fixture.repository, EXTERNAL_MEDIA_ID, savedStateHandle = handle)
            restored = restoredViewModel
            val state = restoredViewModel.awaitLoaded()
            assertEquals(listOf(-1L, -2L), state.siblings.map { it.id })
            assertEquals(1, state.currentIndex)
            assertEquals("B", state.item?.title)
            assertEquals("https://example.com/b.mp3", state.item?.uri)
            assertEquals(12_000L, state.startPositionMs)
            assertEquals(RepeatMode.ONE, state.repeatMode)
            assertTrue(state.resumePaused)
        } finally {
            restored?.cancelViewModelScopeAndJoin()
            first.cancelViewModelScopeAndJoin()
            fixture.externalScope.cancelAndJoinScope()
        }
    }
}
