/*
[INPUT]: 依赖 JUnit 4、kotlinx-coroutines（cancelAndJoin、ExperimentalCoroutinesApi）、kotlinx-coroutines-test、同包 TagsViewModel/TagsError/TagsMessage、data.MediaRepository/TagEntity/MediaTagCrossRef 与 testing（MainDispatcherRule、Fake 存储、cancelViewModelScopeAndJoin）
[OUTPUT]: 导出 TagsViewModelTest（标签观察与搜索过滤、加载失败转 Error 与 retryLoad 重订阅、创建校验/成功/重名/异常、busy 防重复提交、重命名与删除消息、删除按 deleteId 定向撤销并恢复关联、合并成功与校验失败、连续合并按 mergeId 定向撤销，10 个用例）
[POS]: ui/tags ViewModel 的 JVM 单元测试，使用内存 Fake DAO 驱动真实 MediaRepository 与 viewModelScope 状态机，不依赖 Android 或网络；覆盖标签删除撤销快照与失败路径；UI collector 挂 backgroundScope，用例结束先 cancelAndJoin() 停止 collector 再 cancelViewModelScopeAndJoin() 等待 viewModelScope 取消完成。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.tags

import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.data.MediaTagCrossRef
import com.liyifan.oneframe.data.TagDao
import com.liyifan.oneframe.data.TagEntity
import com.liyifan.oneframe.domain.TagSummary
import com.liyifan.oneframe.testing.FakeImportedFolderDao
import com.liyifan.oneframe.testing.FakeMediaItemDao
import com.liyifan.oneframe.testing.FakeTagDao
import com.liyifan.oneframe.testing.MainDispatcherRule
import com.liyifan.oneframe.testing.cancelViewModelScopeAndJoin
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TagsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun createRepository(tagDao: TagDao, scope: kotlinx.coroutines.CoroutineScope): MediaRepository {
        val mediaDao = FakeMediaItemDao()
        return MediaRepository(
            folderDao = FakeImportedFolderDao(mediaDao = mediaDao),
            mediaItemDao = mediaDao,
            externalScope = scope,
            tagDao = tagDao,
        )
    }

    @Test
    fun observes_sorted_tags_and_filters_by_search_query() = runTest(mainDispatcherRule.testDispatcher) {
        val tagDao = FakeTagDao(
            initialTags = listOf(
                TagEntity(id = 1L, name = "beta", createdAt = 1L),
                TagEntity(id = 2L, name = "Alpha", createdAt = 2L),
            ),
            initialRefs = listOf(MediaTagCrossRef(mediaId = 10L, tagId = 2L)),
        )
        val viewModel = TagsViewModel(createRepository(tagDao, backgroundScope))
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        advanceUntilIdle()

        assertEquals(listOf("Alpha", "beta"), viewModel.uiState.value.tags.map { it.name })
        assertEquals(1, viewModel.uiState.value.tags.first().mediaCount)

        viewModel.setSearchQuery("AL")
        advanceUntilIdle()
        assertEquals(listOf("Alpha"), viewModel.uiState.value.visibleTags.map { it.name })
        assertTrue(viewModel.uiState.value.isSearchActive)

        viewModel.clearSearch()
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.visibleTags.size)
        assertFalse(viewModel.uiState.value.isSearchActive)
        collector.cancelAndJoin()
        viewModel.cancelViewModelScopeAndJoin()
    }

    @Test
    fun create_tag_validates_blocks_reentrancy_and_reports_duplicate() = runTest(mainDispatcherRule.testDispatcher) {
        val tagDao = FakeTagDao()
        val viewModel = TagsViewModel(createRepository(tagDao, backgroundScope))
        val results = mutableListOf<TagsError?>()

        viewModel.createTag("   ") { results += it }
        assertEquals(listOf(TagsError.NAME_EMPTY), results)
        assertFalse(viewModel.busy.value)

        viewModel.createTag("新标签") { results += it }
        assertTrue(viewModel.busy.value)
        viewModel.createTag("另一个") { results += it }
        advanceUntilIdle()

        assertEquals(2, results.size)
        assertNull(results[1])
        assertFalse(viewModel.busy.value)
        assertEquals(listOf("新标签"), tagDao.currentTags().map { it.name })

        viewModel.createTag("新标签") { results += it }
        advanceUntilIdle()
        assertEquals(TagsError.DUPLICATE_NAME, results.last())
        viewModel.cancelViewModelScopeAndJoin()
    }

    @Test
    fun create_tag_exception_maps_to_create_failed_and_releases_busy() = runTest(mainDispatcherRule.testDispatcher) {
        val tagDao = FakeTagDao().apply { insertFailure = IllegalStateException("db closed") }
        val viewModel = TagsViewModel(createRepository(tagDao, backgroundScope))
        var result: TagsError? = null

        viewModel.createTag("新标签") { result = it }
        advanceUntilIdle()

        assertEquals(TagsError.CREATE_FAILED, result)
        assertFalse(viewModel.busy.value)
        viewModel.cancelViewModelScopeAndJoin()
    }

    @Test
    fun rename_tag_reports_not_found_only_through_callback_and_releases_busy() = runTest(mainDispatcherRule.testDispatcher) {
        val tagDao = FakeTagDao(initialTags = listOf(TagEntity(id = 1L, name = "Alpha", createdAt = 1L)))
        val viewModel = TagsViewModel(createRepository(tagDao, backgroundScope))
        var result: TagsError? = null

        viewModel.renameTag(tagId = 999L, rawName = "Beta") { result = it }
        advanceUntilIdle()

        assertEquals(TagsError.NOT_FOUND, result)
        assertNull(viewModel.message.value)
        assertFalse(viewModel.busy.value)
        viewModel.cancelViewModelScopeAndJoin()
    }

    @Test
    fun delete_tag_emits_deleted_with_name_or_delete_failed_message() = runTest(mainDispatcherRule.testDispatcher) {
        val tagDao = FakeTagDao(initialTags = listOf(TagEntity(id = 1L, name = "Alpha", createdAt = 1L)))
        val viewModel = TagsViewModel(createRepository(tagDao, backgroundScope))
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        advanceUntilIdle()

        viewModel.deleteTag(1L)
        advanceUntilIdle()
        assertEquals(TagsMessage.Deleted(tagName = "Alpha", deleteId = 1L), viewModel.message.value)
        assertFalse(viewModel.busy.value)
        viewModel.consumeMessage()

        tagDao.deleteFailure = IllegalStateException("io")
        viewModel.deleteTag(1L)
        advanceUntilIdle()
        assertEquals(TagsMessage.DeleteFailed, viewModel.message.value)
        assertFalse(viewModel.busy.value)
        collector.cancelAndJoin()
        viewModel.cancelViewModelScopeAndJoin()
    }

    @Test
    fun delete_tag_undo_restores_tag_name_and_media_associations_by_delete_id() = runTest(mainDispatcherRule.testDispatcher) {
        val tagDao = FakeTagDao(
            initialTags = listOf(
                TagEntity(id = 1L, name = "Alpha", createdAt = 1L),
                TagEntity(id = 2L, name = "Beta", createdAt = 2L),
            ),
            initialRefs = listOf(
                MediaTagCrossRef(mediaId = 10L, tagId = 1L),
                MediaTagCrossRef(mediaId = 20L, tagId = 1L),
                MediaTagCrossRef(mediaId = 10L, tagId = 2L),
            ),
        )
        val viewModel = TagsViewModel(createRepository(tagDao, backgroundScope))
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        advanceUntilIdle()

        viewModel.deleteTag(1L)
        advanceUntilIdle()
        assertEquals(TagsMessage.Deleted(tagName = "Alpha", deleteId = 1L), viewModel.message.value)
        assertFalse(tagDao.currentTags().any { it.name == "Alpha" })
        viewModel.consumeMessage()

        viewModel.deleteTag(2L)
        advanceUntilIdle()
        assertEquals(TagsMessage.Deleted(tagName = "Beta", deleteId = 2L), viewModel.message.value)
        viewModel.consumeMessage()

        viewModel.undoDelete(deleteId = 1L)
        advanceUntilIdle()
        assertEquals(TagsMessage.DeleteUndone("Alpha"), viewModel.message.value)
        val restoredAlpha = tagDao.currentTags().first { it.name == "Alpha" }
        assertFalse(tagDao.currentTags().any { it.name == "Beta" })
        val pairs = tagDao.observeAllMediaTagPairs().first()
        assertEquals(setOf(10L, 20L), pairs.filter { it.tagId == restoredAlpha.id }.map { it.mediaId }.toSet())
        assertFalse(pairs.any { it.tagId == restoredAlpha.id && it.mediaId !in setOf(10L, 20L) })
        viewModel.consumeMessage()

        // 同一 deleteId 已消费，重复撤销静默忽略。
        viewModel.undoDelete(deleteId = 1L)
        advanceUntilIdle()
        assertNull(viewModel.message.value)

        viewModel.undoDelete(deleteId = 2L)
        advanceUntilIdle()
        assertEquals(TagsMessage.DeleteUndone("Beta"), viewModel.message.value)
        assertTrue(tagDao.currentTags().any { it.name == "Beta" })
        collector.cancelAndJoin()
        viewModel.cancelViewModelScopeAndJoin()
    }

    @Test
    fun delete_tag_undo_failure_emits_message_and_keeps_snapshot_for_retry() = runTest(mainDispatcherRule.testDispatcher) {
        val tagDao = FakeTagDao(
            initialTags = listOf(TagEntity(id = 1L, name = "Alpha", createdAt = 1L)),
            initialRefs = listOf(MediaTagCrossRef(mediaId = 10L, tagId = 1L)),
        )
        val viewModel = TagsViewModel(createRepository(tagDao, backgroundScope))
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        advanceUntilIdle()

        viewModel.deleteTag(1L)
        advanceUntilIdle()
        viewModel.consumeMessage()
        tagDao.insertFailure = IllegalStateException("disk full")
        viewModel.undoDelete(deleteId = 1L)
        advanceUntilIdle()
        assertEquals(TagsMessage.DeleteUndoFailed, viewModel.message.value)
        viewModel.consumeMessage()

        tagDao.insertFailure = null
        viewModel.undoDelete(deleteId = 1L)
        advanceUntilIdle()
        assertEquals(TagsMessage.DeleteUndone("Alpha"), viewModel.message.value)
        val restored = tagDao.currentTags().first { it.name == "Alpha" }
        val pairs = tagDao.observeAllMediaTagPairs().first()
        assertEquals(listOf(10L), pairs.filter { it.tagId == restored.id }.map { it.mediaId })
        collector.cancelAndJoin()
        viewModel.cancelViewModelScopeAndJoin()
    }

    @Test
    fun merge_tags_reports_validation_and_success_message() = runTest(mainDispatcherRule.testDispatcher) {
        val tagDao = FakeTagDao(
            initialTags = listOf(
                TagEntity(id = 1L, name = "Alpha", createdAt = 1L),
                TagEntity(id = 2L, name = "Beta", createdAt = 2L),
            ),
            initialRefs = listOf(MediaTagCrossRef(mediaId = 10L, tagId = 1L)),
        )
        val viewModel = TagsViewModel(createRepository(tagDao, backgroundScope))
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.tags.collect {}
        }
        advanceUntilIdle()

        var validationError: TagsError? = null
        viewModel.mergeTags(sourceId = 1L, targetId = 1L, targetName = "Alpha") { validationError = it }
        assertEquals(TagsError.MERGE_SAME_TAG, validationError)

        var missingError: TagsError? = null
        viewModel.mergeTags(sourceId = 99L, targetId = 2L, targetName = "Beta") { missingError = it }
        assertEquals(TagsError.MERGE_SOURCE_MISSING, missingError)

        var mergeError: TagsError? = TagsError.MERGE_FAILED
        viewModel.mergeTags(sourceId = 1L, targetId = 2L, targetName = "Beta") { mergeError = it }
        advanceUntilIdle()
        assertNull(mergeError)
        assertEquals(TagsMessage.Merged("Beta", 1L), viewModel.message.value)
        assertEquals(listOf("Beta"), tagDao.currentTags().map { it.name })
        assertFalse(viewModel.busy.value)
        collector.cancelAndJoin()
        viewModel.cancelViewModelScopeAndJoin()
    }

    private class FailingSummariesTagDao(
        private val delegate: FakeTagDao,
        var failSummaries: Boolean,
    ) : TagDao by delegate {
        override fun observeSummaries(): Flow<List<TagSummary>> = if (failSummaries) {
            flow { throw IllegalStateException("db closed") }
        } else {
            delegate.observeSummaries()
        }
    }

    @Test
    fun tags_observe_failure_maps_to_error_and_retry_resubscribes() = runTest(mainDispatcherRule.testDispatcher) {
        val delegate = FakeTagDao(initialTags = listOf(TagEntity(id = 1L, name = "Alpha", createdAt = 1L)))
        val failingDao = FailingSummariesTagDao(delegate = delegate, failSummaries = true)
        val viewModel = TagsViewModel(createRepository(failingDao, backgroundScope))
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        assertTrue(viewModel.uiState.value.isLoading)
        assertEquals(TagsLoadStatus.LOADING, viewModel.uiState.value.loadStatus)

        advanceUntilIdle()
        assertEquals(TagsLoadStatus.ERROR, viewModel.uiState.value.loadStatus)
        assertTrue(viewModel.uiState.value.hasError)

        failingDao.failSummaries = false
        viewModel.retryLoad()
        advanceUntilIdle()
        assertEquals(TagsLoadStatus.READY, viewModel.uiState.value.loadStatus)
        assertEquals(listOf("Alpha"), viewModel.uiState.value.tags.map { tag -> tag.name })
        collector.cancelAndJoin()
        viewModel.cancelViewModelScopeAndJoin()
    }

    @Test
    fun consecutive_merges_are_undone_by_targeted_merge_id() = runTest(mainDispatcherRule.testDispatcher) {
        val tagDao = FakeTagDao(
            initialTags = listOf(
                TagEntity(id = 1L, name = "Alpha", createdAt = 1L),
                TagEntity(id = 2L, name = "Beta", createdAt = 2L),
                TagEntity(id = 3L, name = "Gamma", createdAt = 3L),
            ),
            initialRefs = listOf(
                MediaTagCrossRef(mediaId = 10L, tagId = 1L),
                MediaTagCrossRef(mediaId = 20L, tagId = 2L),
            ),
        )
        val viewModel = TagsViewModel(createRepository(tagDao, backgroundScope))
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        advanceUntilIdle()

        var firstError: TagsError? = TagsError.MERGE_FAILED
        viewModel.mergeTags(sourceId = 1L, targetId = 2L, targetName = "Beta") { firstError = it }
        advanceUntilIdle()
        assertNull(firstError)
        assertEquals(TagsMessage.Merged("Beta", 1L), viewModel.message.value)
        viewModel.consumeMessage()

        var secondError: TagsError? = TagsError.MERGE_FAILED
        viewModel.mergeTags(sourceId = 2L, targetId = 3L, targetName = "Gamma") { secondError = it }
        advanceUntilIdle()
        assertNull(secondError)
        assertEquals(TagsMessage.Merged("Gamma", 2L), viewModel.message.value)
        viewModel.consumeMessage()

        viewModel.undoMerge(1L)
        advanceUntilIdle()
        assertEquals(TagsMessage.MergeUndone("Alpha"), viewModel.message.value)
        assertTrue(tagDao.currentTags().map { it.name }.contains("Alpha"))
        assertFalse(tagDao.currentTags().map { it.name }.contains("Beta"))
        assertTrue(tagDao.currentTags().map { it.name }.contains("Gamma"))
        viewModel.consumeMessage()

        // 同一 mergeId 已消费，重复撤销静默忽略。
        viewModel.undoMerge(1L)
        advanceUntilIdle()
        assertNull(viewModel.message.value)

        viewModel.undoMerge(2L)
        advanceUntilIdle()
        assertEquals(TagsMessage.MergeUndone("Beta"), viewModel.message.value)
        assertTrue(tagDao.currentTags().map { it.name }.contains("Beta"))
        collector.cancelAndJoin()
        viewModel.cancelViewModelScopeAndJoin()
    }
}
