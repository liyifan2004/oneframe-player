/*
[INPUT]: 依赖 JUnit 4、kotlinx.coroutines（launch、cancelAndJoin、withContext、withTimeout、flow.first）与 kotlinx-coroutines-test（runTest、TestScope、TestDispatcher、advanceTimeBy、advanceUntilIdle、runCurrent）、同包 SearchViewModel/SearchPhase/SearchError/SearchMessage/SearchHistoryStore/SearchSession/SearchSessionStore/SearchUndoScope/SearchUndoTransaction/SearchUndoSummaryFormatter/SearchUndoDependencies、data（MediaRepository、MediaTagCrossRef、TagEntity、undo.UndoTable）、domain（MediaSearchFilter、MediaSortField、MediaType）与 testing 的 MainDispatcherRule/cancelAndJoinScope/cancelViewModelScopeAndJoin/Fake 存储
[OUTPUT]: 导出 SearchViewModelTest（离开搜索清理查询/筛选/会话并忽略晚到旧会话、200ms 防抖进入 Loading 且不旁路记历史、显式提交/打开记录历史与短查询过滤、筛选排序标签（选择标签前先等标签摘要加载）、搜索失败、乐观收藏回滚与成功反馈、隐藏结果经撤销事务捕获前像并移除、库观察检测隐藏条目恢复后重新查询、查询变化、搜索历史位置重插撤销与清空整表会话内撤销及失效规则、会话恢复与清空、可见结果播放队列顺序、持久化读盘经 ioDispatcher 且 Store 经 AppPreferences 惰性加载源码门禁）
[POS]: ui/search ViewModel 的 JVM 单元测试。主调度器为 MainDispatcherRule 默认 StandardTestDispatcher，测试体经 runSearchTest 在 runTest(mainDispatcherRule.testDispatcher) 中运行并注入共享 testScheduler 的 UnconfinedTestDispatcher 驱动异步会话加载与假撤销事务；UI collector 挂在 backgroundScope；每个用例收尾先取消 backgroundScope 并等待，再对注册的全部 SearchViewModel 调用 cancelViewModelScopeAndJoin 等待取消完成。锁定离开搜索清理会话、防抖期间 Loading 状态、显式历史写入、内存重排、写库回滚与反馈、隐藏撤销事务捕获与全局撤销后的结果恢复、搜索历史会话内撤销关键路径；真实 Room 撤销恢复另由 SearchUndoIntegrationTest 覆盖。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.search

import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.data.MediaTagCrossRef
import com.liyifan.oneframe.data.TagEntity
import com.liyifan.oneframe.data.undo.UndoTable
import com.liyifan.oneframe.domain.MediaSearchFilter
import com.liyifan.oneframe.domain.MediaSearchPolicy
import com.liyifan.oneframe.domain.MediaSortField
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.SortDirection
import com.liyifan.oneframe.testing.FakeImportedFolderDao
import com.liyifan.oneframe.testing.FakeMediaItemDao
import com.liyifan.oneframe.testing.FakeTagDao
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.testing.MainDispatcherRule
import com.liyifan.oneframe.testing.cancelAndJoinScope
import com.liyifan.oneframe.testing.cancelViewModelScopeAndJoin
import com.liyifan.oneframe.testing.makeMediaItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

private class FakeSearchUndoScope : SearchUndoScope {
    val updated = mutableListOf<Pair<UndoTable, List<Long>>>()

    override suspend fun captureUpdated(table: UndoTable, primaryKeys: List<Long>, primaryKeyColumn: String) {
        updated += table to primaryKeys
    }
}

private class FakeSearchUndoTransaction : SearchUndoTransaction {
    val actions = mutableListOf<String>()
    val summaries = mutableListOf<String>()
    val scopes = mutableListOf<FakeSearchUndoScope>()

    override suspend fun <T> perform(summary: String, action: String, block: suspend SearchUndoScope.() -> T): T {
        val scope = FakeSearchUndoScope()
        val result = scope.block()
        actions += action
        summaries += summary
        scopes += scope
        return result
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val createdViewModels = mutableListOf<SearchViewModel>()

    /** 标签摘要由真实 Room 查询在后台线程推送，虚拟时间推不出结果；用真实时间等到目标标签出现。 */
    private suspend fun SearchViewModel.awaitTagLoaded(tagId: Long) = withContext(Dispatchers.Default) {
        withTimeout(5_000L) { uiState.first { state -> state.tags.any { tag -> tag.id == tagId } } }
    }

    private fun runSearchTest(block: suspend TestScope.() -> Unit) = runTest(mainDispatcherRule.testDispatcher) {
        try {
            block()
        } finally {
            backgroundScope.cancelAndJoinScope()
            createdViewModels.forEach { viewModel -> viewModel.cancelViewModelScopeAndJoin() }
            createdViewModels.clear()
        }
    }

    private class FakeHistoryStore(initial: List<String> = emptyList()) : SearchHistoryStore {
        var stored: List<String> = initial
        var saveCalls: Int = 0

        override fun load(): List<String> = stored

        override fun save(history: List<String>) {
            stored = history
            saveCalls++
        }
    }

    private class FakeSessionStore(initial: SearchSession? = null) : SearchSessionStore {
        var session: SearchSession? = initial
        var saveCalls: Int = 0

        override fun load(): SearchSession? = session

        override fun save(session: SearchSession?) {
            this.session = session
            saveCalls++
        }
    }

    private data class Fixture(
        val viewModel: SearchViewModel,
        val repository: MediaRepository,
        val mediaDao: FakeMediaItemDao,
        val historyStore: FakeHistoryStore,
        val sessionStore: FakeSessionStore,
        val undoTransaction: FakeSearchUndoTransaction,
        val summaryCalls: MutableList<Triple<Int, List<Any>, Int?>>,
    )

    private fun createFixture(
        scope: kotlinx.coroutines.CoroutineScope,
        history: List<String> = emptyList(),
        session: SearchSession? = null,
        ioDispatcherOverride: CoroutineDispatcher? = null,
    ): Fixture {
        val mediaDao = FakeMediaItemDao(
            initial = listOf(
                makeMediaItem(
                    id = 1L,
                    folderId = 1L,
                    title = "Alpha Clip",
                    fileName = "alpha_clip.mp4",
                    mediaType = MediaType.VIDEO,
                    parentPath = "",
                    isFavorite = true,
                ),
                makeMediaItem(
                    id = 2L,
                    folderId = 1L,
                    title = "Beta Song",
                    fileName = "beta_song.mp3",
                    mediaType = MediaType.AUDIO,
                    parentPath = "",
                    durationMs = 60_000L,
                    positionMs = 10_000L,
                ),
                makeMediaItem(
                    id = 3L,
                    folderId = 1L,
                    title = "Alpha Part 2",
                    fileName = "alpha_part_2.mp4",
                    mediaType = MediaType.VIDEO,
                    parentPath = "",
                    positionMs = 60_000L,
                ),
            ),
        )
        val folderDao = FakeImportedFolderDao(
            initial = listOf(
                com.liyifan.oneframe.data.ImportedFolderEntity(
                    id = 1L,
                    name = "Movies",
                    sourcePath = "Movies",
                    importedAt = 1L,
                ),
            ),
            mediaDao = mediaDao,
        )
        val tagDao = FakeTagDao(
            initialTags = listOf(TagEntity(id = 5L, name = "Action", createdAt = 1L)),
            initialRefs = listOf(
                MediaTagCrossRef(mediaId = 1L, tagId = 5L),
                MediaTagCrossRef(mediaId = 3L, tagId = 5L),
            ),
        )
        val repository = MediaRepository(
            folderDao = folderDao,
            mediaItemDao = mediaDao,
            externalScope = scope,
            tagDao = tagDao,
        )
        val historyStore = FakeHistoryStore(history)
        val sessionStore = FakeSessionStore(session)
        val undoTransaction = FakeSearchUndoTransaction()
        val summaryCalls = mutableListOf<Triple<Int, List<Any>, Int?>>()
        val summaryFormatter = SearchUndoSummaryFormatter { resId, args, quantity ->
            summaryCalls += Triple(resId, args, quantity)
            "summary:$resId:${args.joinToString(",")}"
        }
        val viewModel = SearchViewModel(
            repository = repository,
            historyStore = historyStore,
            sessionStore = sessionStore,
            computationDispatcher = UnconfinedTestDispatcher(mainDispatcherRule.testDispatcher.scheduler),
            ioDispatcher = ioDispatcherOverride
                ?: UnconfinedTestDispatcher(mainDispatcherRule.testDispatcher.scheduler),
            undo = SearchUndoDependencies(
                transaction = undoTransaction,
                summaryFormatter = summaryFormatter,
            ),
        )
        createdViewModels += viewModel
        return Fixture(
            viewModel = viewModel,
            repository = repository,
            mediaDao = mediaDao,
            historyStore = historyStore,
            sessionStore = sessionStore,
            undoTransaction = undoTransaction,
            summaryCalls = summaryCalls,
        )
    }

    private fun SearchPhase.Results.ids(): List<Long> = items.map { it.item.id }

    @Test
    fun persisted_state_read_is_dispatched_off_main_thread() {
        val workingDir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        val mainJavaDir = KotlinSourceScanner.resolveMainJavaDir(workingDir)
        val source = KotlinSourceScanner.kotlinSources(mainJavaDir).first {
            KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/search/SearchViewModel.kt"
        }.readText(Charsets.UTF_8)
        val code = KotlinSourceScanner.maskNonCode(source)
        assertTrue(
            "构造期读盘必须经 ioDispatcher 的 withContext 异步执行",
            code.contains("private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO") &&
                code.contains("withContext(ioDispatcher)") &&
                code.contains("historyStore.load() to sessionStore.load()"),
        )
        assertTrue(
            "History/Session Store 必须经 AppPreferences 惰性封装读写并保留测试注入构造",
            Regex("""AppPreferences\(context, [A-Za-z.]*PREFERENCES_NAME, TAG\)""").findAll(code).count() >= 2 &&
                Regex("""internal constructor\(\s*private val preferences: AppPreferences""").findAll(code).count() >= 2 &&
                !code.contains("getSharedPreferences("),
        )
        assertTrue(
            "SearchViewModel.factory 只构造 Store 而不直接访问 SharedPreferences",
            code.contains("historyStore = SharedPreferencesSearchHistoryStore(context)") &&
                code.contains("sessionStore = SharedPreferencesSearchSessionStore(context)"),
        )
    }

    @Test
    fun debounce_shows_loading_for_200ms_and_does_not_record_history_while_typing() = runSearchTest {
        val fixture = createFixture(backgroundScope)
        val viewModel = fixture.viewModel
        advanceUntilIdle()

        viewModel.onQueryChange("alpha")
        advanceTimeBy(199)
        runCurrent()
        assertEquals(SearchPhase.Loading, viewModel.uiState.value.phase)

        advanceTimeBy(1)
        runCurrent()
        val results = viewModel.uiState.value.phase as SearchPhase.Results
        assertEquals(2, results.unfilteredCount)
        assertEquals(listOf(1L, 3L), results.ids())
        assertTrue(fixture.historyStore.stored.isEmpty())
        assertTrue(viewModel.uiState.value.history.isEmpty())

        viewModel.recordCurrentQueryToHistory()
        assertEquals(listOf("alpha"), fixture.historyStore.stored)
        assertEquals(listOf("alpha"), viewModel.uiState.value.history)
    }

    @Test
    fun submit_records_history_and_ignores_queries_shorter_than_two_code_points() = runSearchTest {
        val fixture = createFixture(backgroundScope)
        val viewModel = fixture.viewModel
        advanceUntilIdle()

        viewModel.onQueryChange("a")
        viewModel.submitQuery()
        runCurrent()
        assertTrue(fixture.historyStore.stored.isEmpty())

        viewModel.onQueryChange("alpha")
        viewModel.submitQuery()
        runCurrent()
        assertEquals(listOf("alpha"), fixture.historyStore.stored)
        viewModel.recordCurrentQueryToHistory()
        assertEquals(listOf("alpha"), fixture.historyStore.stored)
    }

    @Test
    fun restores_saved_session_filters_and_clears_session_on_clear_query() = runSearchTest {
        val fixture = createFixture(
            backgroundScope,
            session = SearchSession(
                query = "a",
                filter = MediaSearchFilter.VIDEO,
                favoritesOnly = true,
                sortField = MediaSortField.SIZE,
                sortDirection = SortDirection.DESC,
            ),
        )
        val viewModel = fixture.viewModel
        advanceUntilIdle()

        assertEquals("a", viewModel.uiState.value.query)
        assertEquals(MediaSearchFilter.VIDEO, viewModel.uiState.value.filter)
        assertTrue(viewModel.uiState.value.favoritesOnly)
        assertEquals(MediaSortField.SIZE, viewModel.uiState.value.sortField)
        assertEquals(SortDirection.DESC, viewModel.uiState.value.sortDirection)
        val results = viewModel.uiState.value.phase as SearchPhase.Results
        assertEquals(listOf(1L), results.ids())
        assertTrue(fixture.historyStore.stored.isEmpty())

        viewModel.clearQuery()
        assertEquals(null, fixture.sessionStore.session)
        assertEquals(SearchPhase.Idle, viewModel.uiState.value.phase)
    }

    @Test
    fun submit_query_skips_debounce_and_blank_query_returns_to_idle() = runSearchTest {
        val fixture = createFixture(backgroundScope)
        val viewModel = fixture.viewModel
        advanceUntilIdle()

        viewModel.onQueryChange("alpha")
        viewModel.submitQuery()
        runCurrent()
        assertTrue(viewModel.uiState.value.phase is SearchPhase.Results)

        viewModel.clearQuery()
        assertEquals("", viewModel.uiState.value.query)
        assertEquals(SearchPhase.Idle, viewModel.uiState.value.phase)
    }

    @Test
    fun filters_sorting_and_tag_filter_rebuild_results_in_memory() = runSearchTest {
        val fixture = createFixture(backgroundScope)
        val viewModel = fixture.viewModel
        advanceUntilIdle()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        viewModel.onQueryChange("a")
        viewModel.submitQuery()
        advanceUntilIdle()

        viewModel.onFilterSelect(MediaSearchFilter.VIDEO)
        advanceUntilIdle()
        assertEquals(listOf(1L, 3L), (viewModel.uiState.value.phase as SearchPhase.Results).ids())

        viewModel.setFavoritesOnly(true)
        advanceUntilIdle()
        assertEquals(listOf(1L), (viewModel.uiState.value.phase as SearchPhase.Results).ids())

        viewModel.clearFilters()
        advanceUntilIdle()
        assertEquals(3, (viewModel.uiState.value.phase as SearchPhase.Results).items.size)

        viewModel.awaitTagLoaded(5L)
        viewModel.setTagFilter(5L)
        advanceUntilIdle()
        assertEquals(listOf(1L, 3L), (viewModel.uiState.value.phase as SearchPhase.Results).ids())

        viewModel.setTagFilter(null)
        viewModel.setSortField(MediaSortField.SIZE)
        viewModel.toggleSortDirection()
        advanceUntilIdle()
        // 默认名称升序，切换降序后结果按大小降序：id 3 (3000) 在首位。
        assertEquals(listOf(3L, 2L, 1L), (viewModel.uiState.value.phase as SearchPhase.Results).ids())
        assertEquals(SortDirection.DESC, viewModel.uiState.value.sortDirection)
    }

    @Test
    fun search_failure_sets_error_phase_with_raw_detail() = runSearchTest {
        val fixture = createFixture(backgroundScope)
        fixture.mediaDao.searchFailure = IllegalStateException("database closed")
        val viewModel = fixture.viewModel
        advanceUntilIdle()

        viewModel.onQueryChange("alpha")
        advanceTimeBy(200)
        runCurrent()

        assertEquals(
            SearchPhase.Error(SearchError.Failed("database closed")),
            viewModel.uiState.value.phase,
        )
    }

    @Test
    fun toggle_favorite_rolls_back_and_reports_failure() = runSearchTest {
        val fixture = createFixture(backgroundScope)
        val viewModel = fixture.viewModel
        advanceUntilIdle()
        viewModel.onHistorySelect("a")
        runCurrent()
        val item = (viewModel.uiState.value.phase as SearchPhase.Results).items.first { it.item.id == 2L }.item

        fixture.mediaDao.favoriteFailure = IllegalStateException("write failed")
        viewModel.toggleFavorite(item)
        advanceUntilIdle()

        val afterFailure = (viewModel.uiState.value.phase as SearchPhase.Results).items.first { it.item.id == 2L }.item
        assertEquals(false, afterFailure.isFavorite)
        assertEquals(SearchMessage.FavoriteUpdateFailed, viewModel.uiState.value.message)
        viewModel.consumeMessage()
        assertNull(viewModel.uiState.value.message)
    }

    @Test
    fun toggle_favorite_success_reports_feedback_message() = runSearchTest {
        val fixture = createFixture(backgroundScope)
        val viewModel = fixture.viewModel
        advanceUntilIdle()
        viewModel.onHistorySelect("a")
        runCurrent()
        val item = (viewModel.uiState.value.phase as SearchPhase.Results).items.first { it.item.id == 2L }.item

        viewModel.toggleFavorite(item)
        advanceUntilIdle()

        val afterSuccess = (viewModel.uiState.value.phase as SearchPhase.Results).items.first { it.item.id == 2L }.item
        assertEquals(true, afterSuccess.isFavorite)
        assertEquals(SearchMessage.FavoriteUpdated("Beta Song", true), viewModel.uiState.value.message)
    }

    @Test
    fun hide_result_captures_updated_row_and_removes_item_on_success_or_keeps_on_failure() = runSearchTest {
        val fixture = createFixture(backgroundScope)
        val viewModel = fixture.viewModel
        advanceUntilIdle()
        viewModel.onHistorySelect("a")
        runCurrent()
        val resultItem = (viewModel.uiState.value.phase as SearchPhase.Results).items.first { it.item.id == 1L }.item

        fixture.mediaDao.hiddenFailure = IllegalStateException("write failed")
        viewModel.hideResult(resultItem)
        advanceUntilIdle()
        assertEquals(SearchMessage.HideFailed, viewModel.uiState.value.message)
        assertEquals(3, (viewModel.uiState.value.phase as SearchPhase.Results).items.size)
        assertTrue(fixture.undoTransaction.actions.isEmpty())

        viewModel.consumeMessage()
        fixture.mediaDao.hiddenFailure = null
        viewModel.hideResult(resultItem)
        advanceUntilIdle()
        assertNull("隐藏成功提示由持久化撤销仓库发出", viewModel.uiState.value.message)
        assertEquals(listOf(3L, 2L), (viewModel.uiState.value.phase as SearchPhase.Results).ids())
        assertEquals(listOf("hide_media"), fixture.undoTransaction.actions)
        assertEquals(
            listOf(UndoTable.MEDIA_ITEMS to listOf(1L)),
            fixture.undoTransaction.scopes.single().updated,
        )
        assertTrue(
            fixture.summaryCalls.any { call -> call.first == R.string.search_message_hidden_format && call.second == listOf("Alpha Clip") },
        )
        assertTrue(fixture.mediaDao.currentItems().first { it.id == 1L }.isHidden)
    }

    @Test
    fun restored_hidden_item_from_global_undo_triggers_search_refresh() = runSearchTest {
        val fixture = createFixture(backgroundScope)
        val viewModel = fixture.viewModel
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        advanceUntilIdle()
        viewModel.onHistorySelect("alpha")
        runCurrent()
        val target = (viewModel.uiState.value.phase as SearchPhase.Results).items.first { it.item.id == 1L }.item
        viewModel.hideResult(target)
        advanceUntilIdle()
        assertEquals(listOf(3L), (viewModel.uiState.value.phase as SearchPhase.Results).ids())

        fixture.mediaDao.setHidden(id = 1L, hidden = false)
        advanceUntilIdle()

        assertEquals(listOf(1L, 3L), (viewModel.uiState.value.phase as SearchPhase.Results).ids())
        assertTrue(fixture.mediaDao.currentItems().none { it.isHidden })
    }

    @Test
    fun library_updates_after_playback_refresh_progress_and_keep_current_filter_and_sort() = runSearchTest {
        val fixture = createFixture(backgroundScope)
        val viewModel = fixture.viewModel
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        advanceUntilIdle()
        viewModel.onHistorySelect("a")
        runCurrent()
        viewModel.onFilterSelect(MediaSearchFilter.VIDEO)
        viewModel.setSortDirection(SortDirection.DESC)
        advanceUntilIdle()
        assertEquals(listOf(3L, 1L), (viewModel.uiState.value.phase as SearchPhase.Results).ids())

        fixture.mediaDao.updateProgress(id = 1L, positionMs = 30_000L, playedAt = 900L)
        advanceUntilIdle()

        val results = viewModel.uiState.value.phase as SearchPhase.Results
        assertEquals(listOf(3L, 1L), results.ids())
        assertEquals(30_000L, results.items.first { it.item.id == 1L }.item.positionMs)
        assertEquals(900L, results.items.first { it.item.id == 1L }.item.lastPlayedAt)
        assertEquals(MediaSearchFilter.VIDEO, viewModel.uiState.value.filter)
        assertEquals(SortDirection.DESC, viewModel.uiState.value.sortDirection)
    }

    @Test
    fun search_history_supports_select_remove_and_clear() = runSearchTest {
        val fixture = createFixture(backgroundScope, history = listOf("old", "older"))
        val viewModel = fixture.viewModel
        advanceUntilIdle()
        assertEquals(listOf("old", "older"), viewModel.uiState.value.history)

        viewModel.onHistorySelect("alpha")
        runCurrent()
        assertEquals("alpha", viewModel.uiState.value.query)
        assertEquals(listOf("alpha", "old", "older"), viewModel.uiState.value.history)

        viewModel.removeHistoryItem("OLD")
        assertEquals(listOf("alpha", "older"), fixture.historyStore.stored)
        assertTrue(fixture.historyStore.saveCalls >= 2)

        viewModel.clearHistory()
        assertEquals(emptyList<String>(), viewModel.uiState.value.history)
        assertEquals(emptyList<String>(), fixture.historyStore.stored)
        assertEquals(SearchMessage.HistoryCleared(2), viewModel.uiState.value.message)
        viewModel.consumeMessage()
        assertNull(viewModel.uiState.value.message)
    }

    @Test
    fun clear_history_undo_restores_snapshot_and_is_invalidated_by_new_record() = runSearchTest {
        val fixture = createFixture(backgroundScope, history = listOf("one", "two", "three"))
        val viewModel = fixture.viewModel
        advanceUntilIdle()

        viewModel.clearHistory()
        assertEquals(emptyList<String>(), fixture.historyStore.stored)
        viewModel.undoClearHistory()
        assertEquals(listOf("one", "two", "three"), fixture.historyStore.stored)
        assertEquals(listOf("one", "two", "three"), viewModel.uiState.value.history)
        viewModel.undoClearHistory()
        assertEquals(listOf("one", "two", "three"), fixture.historyStore.stored)

        viewModel.clearHistory()
        viewModel.onQueryChange("alpha")
        viewModel.submitQuery()
        runCurrent()
        assertEquals(listOf("alpha"), fixture.historyStore.stored)
        viewModel.undoClearHistory()
        assertEquals(listOf("alpha"), fixture.historyStore.stored)
    }

    @Test
    fun search_history_undo_reinserts_only_removed_query_at_original_position() = runSearchTest {
        val fixture = createFixture(backgroundScope, history = listOf("one", "two", "three"))
        val viewModel = fixture.viewModel
        advanceUntilIdle()
        assertEquals(listOf("one", "two", "three"), viewModel.uiState.value.history)

        viewModel.removeHistoryItem("two")
        assertEquals(listOf("one", "three"), fixture.historyStore.stored)
        viewModel.undoRemoveHistory("two")
        assertEquals(listOf("one", "two", "three"), fixture.historyStore.stored)
        assertEquals(listOf("one", "two", "three"), viewModel.uiState.value.history)
    }

    @Test
    fun search_history_undo_is_invalidated_by_new_record_clear_or_next_delete() = runSearchTest {
        val fixture = createFixture(backgroundScope, history = listOf("old", "older"))
        val viewModel = fixture.viewModel
        advanceUntilIdle()

        viewModel.removeHistoryItem("old")
        assertEquals(listOf("older"), fixture.historyStore.stored)
        viewModel.onQueryChange("alpha")
        viewModel.submitQuery()
        runCurrent()
        assertEquals(listOf("alpha", "older"), fixture.historyStore.stored)
        viewModel.undoRemoveHistory("old")
        assertEquals(listOf("alpha", "older"), fixture.historyStore.stored)

        viewModel.removeHistoryItem("older")
        assertEquals(listOf("alpha"), fixture.historyStore.stored)
        viewModel.removeHistoryItem("alpha")
        assertEquals(emptyList<String>(), fixture.historyStore.stored)
        viewModel.undoRemoveHistory("older")
        assertEquals(emptyList<String>(), fixture.historyStore.stored)

        viewModel.onQueryChange("beta")
        viewModel.submitQuery()
        runCurrent()
        assertEquals(listOf("beta"), fixture.historyStore.stored)
        viewModel.removeHistoryItem("beta")
        assertEquals(emptyList<String>(), fixture.historyStore.stored)
        viewModel.clearHistory()
        viewModel.undoRemoveHistory("beta")
        assertEquals(emptyList<String>(), fixture.historyStore.stored)
    }

    @Test
    fun library_sync_is_subscription_aware_and_stops_without_ui_collector() = runSearchTest {
        val fixture = createFixture(backgroundScope)
        val viewModel = fixture.viewModel
        advanceUntilIdle()
        viewModel.onHistorySelect("a")
        runCurrent()
        advanceUntilIdle()

        fixture.mediaDao.updateProgress(id = 1L, positionMs = 30_000L, playedAt = 900L)
        advanceUntilIdle()
        val whileUnsubscribed = (viewModel.uiState.value.phase as SearchPhase.Results)
            .items.first { it.item.id == 1L }.item
        assertEquals(0L, whileUnsubscribed.positionMs)

        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        advanceUntilIdle()
        val afterSubscribe = (viewModel.uiState.value.phase as SearchPhase.Results)
            .items.first { it.item.id == 1L }.item
        assertEquals(30_000L, afterSubscribe.positionMs)
        collector.cancelAndJoin()
    }

    @Test
    fun leaving_search_clears_query_filters_and_session_so_next_entry_starts_idle() = runSearchTest {
        val fixture = createFixture(
            backgroundScope,
            session = SearchSession(
                query = "alpha",
                filter = MediaSearchFilter.VIDEO,
                favoritesOnly = true,
                selectedTagId = 5L,
                sortField = MediaSortField.SIZE,
                sortDirection = SortDirection.DESC,
            ),
        )
        val viewModel = fixture.viewModel
        advanceUntilIdle()
        assertEquals("alpha", viewModel.uiState.value.query)
        assertTrue(viewModel.uiState.value.favoritesOnly)

        viewModel.clearSessionOnLeave()

        val cleared = viewModel.uiState.value
        assertEquals("", cleared.query)
        assertEquals(MediaSearchFilter.ALL, cleared.filter)
        assertEquals(false, cleared.favoritesOnly)
        assertNull(cleared.selectedTagId)
        assertEquals(MediaSearchPolicy.DEFAULT_SORT_FIELD, cleared.sortField)
        assertEquals(MediaSearchPolicy.DEFAULT_SORT_DIRECTION, cleared.sortDirection)
        assertEquals(SearchPhase.Idle, cleared.phase)
        assertNull(fixture.sessionStore.session)
        assertEquals(listOf("alpha"), fixture.historyStore.stored)

        val nextEntry = SearchViewModel(
            repository = fixture.repository,
            historyStore = fixture.historyStore,
            sessionStore = fixture.sessionStore,
            computationDispatcher = UnconfinedTestDispatcher(mainDispatcherRule.testDispatcher.scheduler),
            ioDispatcher = UnconfinedTestDispatcher(mainDispatcherRule.testDispatcher.scheduler),
        )
        createdViewModels += nextEntry
        advanceUntilIdle()
        assertEquals("", nextEntry.uiState.value.query)
        assertEquals(SearchPhase.Idle, nextEntry.uiState.value.phase)
        assertEquals(MediaSearchFilter.ALL, nextEntry.uiState.value.filter)
        assertEquals(false, nextEntry.uiState.value.favoritesOnly)
    }

    @Test
    fun clear_on_leave_ignores_late_persisted_session_restore() = runSearchTest {
        val fixture = createFixture(
            backgroundScope,
            session = SearchSession(query = "alpha", filter = MediaSearchFilter.VIDEO),
            ioDispatcherOverride = StandardTestDispatcher(testScheduler),
        )
        val viewModel = fixture.viewModel
        viewModel.clearSessionOnLeave()
        advanceUntilIdle()

        assertEquals("", viewModel.uiState.value.query)
        assertEquals(MediaSearchFilter.ALL, viewModel.uiState.value.filter)
        assertEquals(SearchPhase.Idle, viewModel.uiState.value.phase)
        assertNull(fixture.sessionStore.session)
    }

    @Test
    fun hidden_count_tracks_hidden_results_for_hidden_empty_state() = runSearchTest {
        val fixture = createFixture(backgroundScope)
        val viewModel = fixture.viewModel
        advanceUntilIdle()
        assertEquals(0, viewModel.uiState.value.hiddenCount)
        viewModel.onHistorySelect("alpha")
        runCurrent()
        val first = viewModel.uiState.value.phase
            .let { it as SearchPhase.Results }
            .items.first { item -> item.item.id == 1L }
            .item
        viewModel.hideResult(first)
        advanceUntilIdle()
        assertEquals(
            "隐藏搜索结果后 hiddenCount 同步更新供空库隐藏说明",
            1,
            viewModel.uiState.value.hiddenCount,
        )
        fixture.mediaDao.setHidden(id = 1L, hidden = false)
        advanceUntilIdle()
        assertEquals(0, viewModel.uiState.value.hiddenCount)
    }

    @Test
    fun visible_search_playback_ids_follow_visible_result_order() {
        val results = SearchPhase.Results(
            items = listOf(
                SearchResultItem(
                    item = makeMediaItem(id = 3L, folderId = 1L, title = "Gamma", fileName = "gamma.mp4"),
                    locationLabel = "",
                ),
                SearchResultItem(
                    item = makeMediaItem(id = 1L, folderId = 1L, title = "Alpha", fileName = "alpha.mp4"),
                    locationLabel = "",
                ),
            ),
            unfilteredCount = 4,
        )

        assertEquals(listOf(3L, 1L), visibleSearchPlaybackIds(results, mediaId = 1L))
        assertNull(visibleSearchPlaybackIds(results, mediaId = 2L))
        assertNull(visibleSearchPlaybackIds(SearchPhase.Loading, mediaId = 1L))
        assertNull(visibleSearchPlaybackIds(SearchPhase.Idle, mediaId = 1L))
    }
}
