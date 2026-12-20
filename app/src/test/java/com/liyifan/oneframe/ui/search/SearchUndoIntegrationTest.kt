/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、ApplicationProvider）、Room.inMemoryDatabaseBuilder、kotlinx.coroutines（runBlocking、CoroutineScope、SupervisorJob、cancel、delay、flow.first、withTimeout、test.UnconfinedTestDispatcher）、主源码 data（MediaLibraryDatabase、ImportedFolderEntity、MediaItemEntity、MediaRepository、MediaType）、data.undo（UndoRepository、UndoResult）、ui.search（SearchViewModel、SearchPhase、SearchHistoryStore、SearchSessionStore、SearchUndoSummaryFormatter、SearchUndoDependencies、UndoRepositorySearchTransaction）与 testing.MainDispatcherRule
[OUTPUT]: 导出 SearchUndoIntegrationTest（真实 Room 内存库驱动搜索 ViewModel 与 UndoRepository：隐藏搜索结果捕获 media_items 前像并撤销恢复后重新查询出结果，1 个用例）
[POS]: test/ui/search 的撤销接线集成测试。参考 data/undo/UndoRepositoryTest 用真实 Room 事务验证 SearchUndoTransaction 捕获与恢复，以及库观察在撤销后重新查询结果。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.search

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.MediaLibraryDatabase
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.data.undo.UndoRepository
import com.liyifan.oneframe.data.undo.UndoResult
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.testing.MainDispatcherRule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class SearchUndoIntegrationTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(UnconfinedTestDispatcher())

    private lateinit var database: MediaLibraryDatabase
    private lateinit var undoRepository: UndoRepository
    private lateinit var repository: MediaRepository
    private lateinit var externalScope: CoroutineScope
    private lateinit var itemIds: List<Long>

    private object EmptyHistoryStore : SearchHistoryStore {
        override fun load(): List<String> = emptyList()

        override fun save(history: List<String>) = Unit
    }

    private object EmptySessionStore : SearchSessionStore {
        override fun load(): SearchSession? = null

        override fun save(session: SearchSession?) = Unit
    }

    @Before
    fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MediaLibraryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        undoRepository = UndoRepository(database)
        externalScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        repository = MediaRepository(
            folderDao = database.importedFolderDao(),
            mediaItemDao = database.mediaItemDao(),
            externalScope = externalScope,
            tagDao = database.tagDao(),
            resumeStateDao = database.mediaResumeStateDao(),
            associationDispatcher = Dispatchers.Unconfined,
        )
        val folderId = database.importedFolderDao().insert(
            ImportedFolderEntity(name = "Movies", sourcePath = "Movies", importedAt = 1L),
        )
        itemIds = database.mediaItemDao().insertAll(
            listOf(
                sampleItem(folderId, title = "Alpha Clip", positionMs = 1_000L, lastPlayedAt = 10L),
                sampleItem(folderId, title = "Alpha Part 2"),
                sampleItem(folderId, title = "Beta Song"),
            ),
        )
        Unit
    }

    @After
    fun tearDown() {
        externalScope.cancel()
        database.close()
    }

    private fun sampleItem(
        folderId: Long,
        title: String,
        positionMs: Long = 0L,
        lastPlayedAt: Long? = null,
    ): MediaItemEntity = MediaItemEntity(
        folderId = folderId,
        uri = "content://media/$title",
        title = title,
        fileName = "$title.mp4",
        mediaType = MediaType.VIDEO,
        durationMs = 60_000L,
        sizeBytes = 1_000L,
        relativePath = "$title.mp4",
        parentPath = "",
        addedAt = 100L,
        positionMs = positionMs,
        lastPlayedAt = lastPlayedAt,
    )

    @Test
    fun hide_result_captures_media_items_and_undo_restores_search_result() = runBlocking {
        val viewModel = SearchViewModel(
            repository = repository,
            historyStore = EmptyHistoryStore,
            sessionStore = EmptySessionStore,
            computationDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined,
            undo = SearchUndoDependencies(
                transaction = UndoRepositorySearchTransaction(undoRepository),
                summaryFormatter = SearchUndoSummaryFormatter { resId, args, _ ->
                    "summary:$resId:${args.joinToString(",")}"
                },
            ),
        )
        val subscriberScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val collector = subscriberScope.launch { viewModel.uiState.collect {} }
        try {
            delay(50L)
            viewModel.onQueryChange("alpha")
            viewModel.submitQuery()
            val initial = withTimeout(5_000L) {
                viewModel.uiState.first { state ->
                    (state.phase as? SearchPhase.Results)?.items?.size == 2
                }
            }
            val target = (initial.phase as SearchPhase.Results).items.first { it.item.id == itemIds[0] }.item
            viewModel.hideResult(target)
            withTimeout(5_000L) {
                viewModel.uiState.first { state ->
                    (state.phase as? SearchPhase.Results)?.items?.map { it.item.id } == listOf(itemIds[1])
                }
            }
            assertTrue(requireNotNull(database.mediaItemDao().getById(itemIds[0])).isHidden)

            val offer = requireNotNull(undoRepository.pendingRecovery())
            assertTrue(offer.summary.contains("summary:"))
            assertEquals(UndoResult.Restored, undoRepository.undo(offer.id))
            withTimeout(5_000L) {
                viewModel.uiState.first { state ->
                    (state.phase as? SearchPhase.Results)?.items?.map { it.item.id } ==
                        listOf(itemIds[0], itemIds[1])
                }
            }
            val restored = requireNotNull(database.mediaItemDao().getById(itemIds[0]))
            assertEquals(false, restored.isHidden)
            assertNotNull(restored)
        } finally {
            collector.cancel()
            subscriberScope.cancel()
        }
    }
}
