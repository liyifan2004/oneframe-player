/*
[INPUT]: 依赖 JUnit 4、kotlinx-coroutines-test（TestScope、UnconfinedTestDispatcher、advanceUntilIdle、runTest）、kotlinx.coroutines（cancelAndJoin）、同包 TagsViewModel/TagsError/TagsMessage、data.TagDao/MediaRepository/TagEntity/MediaTagCrossRef、domain.TagMergeStats、tagDao 的 FakeTagDao 与 testing 的 MainDispatcherRule、cancelViewModelScopeAndJoin
[OUTPUT]: 导出 TagsViewModelTest（标签观察与搜索过滤、加载失败转 Error 与 retryLoad 重订阅、创建校验/成功/重名/异常、busy 防重复提交、重命名错误只走回调、删除成功不发页面消息与不存在/写库失败消息、合并校验错误内联回调与成功不发页面消息、合并 Failure 与写库异常只走回调不发页面消息、夹具结束取消收集器与 viewModelScope 并等待完成，11 个用例）
[POS]: ui/tags ViewModel 的 JVM 单元测试，使用内存 Fake DAO 驱动真实 MediaRepository 与 viewModelScope 状态机，不依赖 Android 或网络；覆盖删除/合并经可逆方法执行后的消息与失败路径，不持有内存撤销快照。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.tags

import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.data.MediaTagCrossRef
import com.liyifan.oneframe.data.TagDao
import com.liyifan.oneframe.data.TagEntity
import com.liyifan.oneframe.domain.TagMergeStats
import com.liyifan.oneframe.domain.TagSummary
import com.liyifan.oneframe.testing.FakeImportedFolderDao
import com.liyifan.oneframe.testing.FakeMediaItemDao
import com.liyifan.oneframe.testing.FakeTagDao
import com.liyifan.oneframe.testing.MainDispatcherRule
import com.liyifan.oneframe.testing.cancelViewModelScopeAndJoin
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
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

    private fun TestScope.createRepository(tagDao: TagDao): MediaRepository {
        val mediaDao = FakeMediaItemDao()
        return MediaRepository(
            folderDao = FakeImportedFolderDao(mediaDao = mediaDao),
            mediaItemDao = mediaDao,
            externalScope = backgroundScope,
            tagDao = tagDao,
        )
    }

    /** 构建 ViewModel 并收集 uiState；结束时停止收集器、取消 viewModelScope 并等待取消完成。 */
    private suspend fun TestScope.withTagsViewModel(
        tagDao: TagDao,
        block: suspend (TagsViewModel) -> Unit,
    ) {
        val viewModel = TagsViewModel(createRepository(tagDao))
        val collectorJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        try {
            advanceUntilIdle()
            block(viewModel)
        } finally {
            collectorJob.cancelAndJoin()
            viewModel.cancelViewModelScopeAndJoin()
            advanceUntilIdle()
        }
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

    /** 让 mergeTag 返回 null（Failure 结果）或抛异常的包装 DAO。 */
    private class MergeResultTagDao(
        private val delegate: FakeTagDao,
        private val mergeFailure: Exception? = null,
    ) : TagDao by delegate {
        override suspend fun mergeTag(sourceId: Long, targetId: Long): TagMergeStats? {
            mergeFailure?.let { throw it }
            return null
        }
    }

    private fun twoTagsDao(): FakeTagDao = FakeTagDao(
        initialTags = listOf(
            TagEntity(id = 1L, name = "Alpha", createdAt = 1L),
            TagEntity(id = 2L, name = "Beta", createdAt = 2L),
        ),
        initialRefs = listOf(MediaTagCrossRef(mediaId = 10L, tagId = 1L)),
    )

    @Test
    fun observes_sorted_tags_and_filters_by_search_query() = runTest(mainDispatcherRule.testDispatcher) {
        val tagDao = FakeTagDao(
            initialTags = listOf(
                TagEntity(id = 1L, name = "beta", createdAt = 1L),
                TagEntity(id = 2L, name = "Alpha", createdAt = 2L),
            ),
            initialRefs = listOf(MediaTagCrossRef(mediaId = 10L, tagId = 2L)),
        )
        withTagsViewModel(tagDao) { viewModel ->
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
        }
    }

    @Test
    fun create_tag_validates_blocks_reentrancy_and_reports_duplicate() = runTest(mainDispatcherRule.testDispatcher) {
        val tagDao = FakeTagDao()
        withTagsViewModel(tagDao) { viewModel ->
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
        }
    }

    @Test
    fun create_tag_exception_maps_to_create_failed_and_releases_busy() = runTest(mainDispatcherRule.testDispatcher) {
        val tagDao = FakeTagDao().apply { insertFailure = IllegalStateException("db closed") }
        withTagsViewModel(tagDao) { viewModel ->
            var result: TagsError? = null

            viewModel.createTag("新标签") { result = it }
            advanceUntilIdle()

            assertEquals(TagsError.CREATE_FAILED, result)
            assertFalse(viewModel.busy.value)
        }
    }

    @Test
    fun rename_tag_reports_not_found_only_through_callback_and_releases_busy() = runTest(mainDispatcherRule.testDispatcher) {
        val tagDao = FakeTagDao(initialTags = listOf(TagEntity(id = 1L, name = "Alpha", createdAt = 1L)))
        withTagsViewModel(tagDao) { viewModel ->
            var result: TagsError? = null

            viewModel.renameTag(tagId = 999L, rawName = "Beta") { result = it }
            advanceUntilIdle()

            assertEquals(TagsError.NOT_FOUND, result)
            assertNull(viewModel.message.value)
            assertFalse(viewModel.busy.value)
        }
    }

    @Test
    fun delete_tag_success_emits_no_page_message_and_removes_tag() = runTest(mainDispatcherRule.testDispatcher) {
        val tagDao = FakeTagDao(initialTags = listOf(TagEntity(id = 1L, name = "Alpha", createdAt = 1L)))
        withTagsViewModel(tagDao) { viewModel ->
            viewModel.deleteTag(1L)
            advanceUntilIdle()

            assertNull("删除成功不得再发页面消息（全局提示由撤销基座发出）", viewModel.message.value)
            assertFalse(viewModel.busy.value)
            assertTrue(tagDao.currentTags().isEmpty())
        }
    }

    @Test
    fun delete_tag_missing_or_write_failure_emits_failure_message() = runTest(mainDispatcherRule.testDispatcher) {
        val tagDao = FakeTagDao(initialTags = listOf(TagEntity(id = 1L, name = "Alpha", createdAt = 1L)))
        withTagsViewModel(tagDao) { viewModel ->
            viewModel.deleteTag(99L)
            advanceUntilIdle()
            assertEquals(TagsMessage.NotFound, viewModel.message.value)
            assertFalse(viewModel.busy.value)
            viewModel.consumeMessage()

            tagDao.deleteFailure = IllegalStateException("io")
            viewModel.deleteTag(1L)
            advanceUntilIdle()
            assertEquals(TagsMessage.DeleteFailed, viewModel.message.value)
            assertFalse(viewModel.busy.value)
        }
    }

    @Test
    fun merge_tags_validation_errors_return_inline_error_without_page_message() = runTest(mainDispatcherRule.testDispatcher) {
        withTagsViewModel(twoTagsDao()) { viewModel ->
            var sameTagError: TagsError? = null
            viewModel.mergeTags(sourceId = 1L, targetId = 1L) { sameTagError = it }
            assertEquals(TagsError.MERGE_SAME_TAG, sameTagError)

            var sourceMissingError: TagsError? = null
            viewModel.mergeTags(sourceId = 99L, targetId = 2L) { sourceMissingError = it }
            assertEquals(TagsError.MERGE_SOURCE_MISSING, sourceMissingError)

            var targetMissingError: TagsError? = null
            viewModel.mergeTags(sourceId = 1L, targetId = 99L) { targetMissingError = it }
            assertEquals(TagsError.MERGE_TARGET_MISSING, targetMissingError)

            assertNull(viewModel.message.value)
            assertFalse(viewModel.busy.value)
        }
    }

    @Test
    fun merge_tags_success_emits_no_page_message_and_merges_source() = runTest(mainDispatcherRule.testDispatcher) {
        val tagDao = twoTagsDao()
        withTagsViewModel(tagDao) { viewModel ->
            var mergeError: TagsError? = TagsError.MERGE_FAILED
            viewModel.mergeTags(sourceId = 1L, targetId = 2L) { mergeError = it }
            advanceUntilIdle()

            assertNull(mergeError)
            assertNull("合并成功不得再发页面消息（全局提示由撤销基座发出）", viewModel.message.value)
            assertEquals(listOf("Beta"), tagDao.currentTags().map { it.name })
            assertFalse(viewModel.busy.value)
        }
    }

    @Test
    fun merge_tags_failure_result_returns_inline_error_without_page_message() = runTest(mainDispatcherRule.testDispatcher) {
        val tagDao = MergeResultTagDao(twoTagsDao())
        withTagsViewModel(tagDao) { viewModel ->
            var mergeError: TagsError? = null
            viewModel.mergeTags(sourceId = 1L, targetId = 2L) { mergeError = it }
            advanceUntilIdle()

            assertEquals(TagsError.MERGE_FAILED, mergeError)
            assertNull("合并失败只走回调，不得发页面消息", viewModel.message.value)
            assertFalse(viewModel.busy.value)
        }
    }

    @Test
    fun merge_tags_exception_returns_inline_error_without_page_message() = runTest(mainDispatcherRule.testDispatcher) {
        val tagDao = MergeResultTagDao(twoTagsDao(), mergeFailure = IllegalStateException("db closed"))
        withTagsViewModel(tagDao) { viewModel ->
            var mergeError: TagsError? = null
            viewModel.mergeTags(sourceId = 1L, targetId = 2L) { mergeError = it }
            advanceUntilIdle()

            assertEquals(TagsError.MERGE_FAILED, mergeError)
            assertNull("合并失败只走回调，不得发页面消息", viewModel.message.value)
            assertFalse(viewModel.busy.value)
        }
    }

    @Test
    fun tags_observe_failure_maps_to_error_and_retry_resubscribes() = runTest(mainDispatcherRule.testDispatcher) {
        val delegate = FakeTagDao(initialTags = listOf(TagEntity(id = 1L, name = "Alpha", createdAt = 1L)))
        val failingDao = FailingSummariesTagDao(delegate = delegate, failSummaries = true)
        withTagsViewModel(failingDao) { viewModel ->
            assertEquals(TagsLoadStatus.ERROR, viewModel.uiState.value.loadStatus)
            assertTrue(viewModel.uiState.value.hasError)

            failingDao.failSummaries = false
            viewModel.retryLoad()
            advanceUntilIdle()
            assertEquals(TagsLoadStatus.READY, viewModel.uiState.value.loadStatus)
            assertEquals(listOf("Alpha"), viewModel.uiState.value.tags.map { tag -> tag.name })
        }
    }
}
