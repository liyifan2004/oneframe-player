/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、ApplicationProvider）、Room.inMemoryDatabaseBuilder、kotlinx.coroutines（CoroutineScope、Dispatchers.Default、ExperimentalCoroutinesApi、SupervisorJob、delay、withContext、withTimeout）、kotlinx-coroutines-test（TestScope、UnconfinedTestDispatcher、advanceUntilIdle、runCurrent、runTest）、主源码 data（MediaLibraryDatabase、ImportedFolderEntity、MediaItemEntity、MediaRepository）、data.undo（UndoRepository、UndoResult）、domain.MediaType、ui.home.HomeViewModel 与 testing（MainDispatcherRule、cancelAndJoinScope、cancelViewModelScopeAndJoin）
[OUTPUT]: 导出 HomeClearRecentUndoTest（清空最近播放经 UndoRepository.perform 捕获全部已播放行前像并清空 lastPlayedAt，撤销提示摘要按当前语言资源生成，通过撤销仓库撤销后完整恢复普通与隐藏条目的时间戳、进度与收藏标记，2 个用例）
[POS]: test/ui/home 的清空最近播放撤销接入 Robolectric 内存 Room 单测。MainDispatcherRule 默认 StandardTestDispatcher 作 Main，测试体在 runTest 中执行，视图模型计算与 IO 调度器及仓库外部作用域注入共享 scheduler 的 UnconfinedTestDispatcher；awaitCondition 在 Dispatchers.Default 真实时间轮询数据库终态，用例结束先 cancelViewModelScopeAndJoin() 再 cancelAndJoinScope() 取消仓库外部作用域，@After 关闭数据库。用真实 Room 事务与 DAO 验证 HomeViewModel 清空最近播放与全局撤销仓库的接线，不经过旧内存撤销快照；等待条件支持挂起 DAO 查询。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.home

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.MediaLibraryDatabase
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.data.undo.UndoRepository
import com.liyifan.oneframe.data.undo.UndoResult
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.testing.MainDispatcherRule
import com.liyifan.oneframe.testing.cancelAndJoinScope
import com.liyifan.oneframe.testing.cancelViewModelScopeAndJoin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class HomeClearRecentUndoTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var database: MediaLibraryDatabase
    private lateinit var undoRepository: UndoRepository
    private lateinit var mediaRepository: MediaRepository
    private lateinit var repositoryScope: CoroutineScope

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MediaLibraryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        undoRepository = UndoRepository(database)
        val testDispatcher = UnconfinedTestDispatcher(mainDispatcherRule.testDispatcher.scheduler)
        repositoryScope = CoroutineScope(SupervisorJob() + testDispatcher)
        mediaRepository = MediaRepository(
            folderDao = database.importedFolderDao(),
            mediaItemDao = database.mediaItemDao(),
            externalScope = repositoryScope,
            associationDispatcher = testDispatcher,
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    private data class PlayedFixture(
        val played: MediaItemEntity,
        val hiddenPlayed: MediaItemEntity,
        val unplayed: MediaItemEntity,
        val application: Application,
        val viewModel: HomeViewModel,
    )

    private suspend fun TestScope.createFixtureAndClear(): PlayedFixture {
        val folderId = database.importedFolderDao().insert(
            ImportedFolderEntity(name = "Show", sourcePath = "Show", importedAt = 1L),
        )
        val played = insertItem(
            ItemSeed(
                folderId = folderId,
                uri = "content://media/1",
                title = "Played",
                positionMs = 1_200L,
                lastPlayedAt = 200L,
            ),
        )
        val hiddenPlayed = insertItem(
            ItemSeed(
                folderId = folderId,
                uri = "content://media/2",
                title = "Hidden Played",
                positionMs = 3_000L,
                lastPlayedAt = 300L,
                isFavorite = true,
                isHidden = true,
            ),
        )
        val unplayed = insertItem(
            ItemSeed(
                folderId = folderId,
                uri = "content://media/3",
                title = "Unplayed",
                lastPlayedAt = null,
            ),
        )
        val application = ApplicationProvider.getApplicationContext<Application>()
        val testDispatcher = UnconfinedTestDispatcher(testScheduler)
        val viewModel = HomeViewModel(
            repository = mediaRepository,
            application = application,
            undoRepository = undoRepository,
            computationDispatcher = testDispatcher,
            ioDispatcher = testDispatcher,
        )
        viewModel.clearRecentlyPlayed()
        runCurrent()
        awaitCondition {
            database.mediaItemDao().getAll().none { item -> (item.lastPlayedAt ?: 0L) > 0L }
        }
        advanceUntilIdle()
        return PlayedFixture(played, hiddenPlayed, unplayed, application, viewModel)
    }

    @Test
    fun clear_recently_played_clears_last_played_and_records_resource_summary() = runTest(mainDispatcherRule.testDispatcher) {
        val fixture = createFixtureAndClear()
        try {
            val cleared = database.mediaItemDao().getAll().associateBy { it.id }
            assertNull(cleared.getValue(fixture.played.id).lastPlayedAt)
            assertNull(cleared.getValue(fixture.hiddenPlayed.id).lastPlayedAt)
            assertEquals("清空最近播放保留观看进度", 1_200L, cleared.getValue(fixture.played.id).positionMs)
            assertTrue(cleared.getValue(fixture.hiddenPlayed.id).isHidden)
            assertTrue(cleared.getValue(fixture.hiddenPlayed.id).isFavorite)
            assertNull("清空成功不写页面级消息，撤销提示由全局提示宿主接上", fixture.viewModel.rescanState.value.message)

            val offer = requireNotNull(undoRepository.pendingRecovery())
            assertEquals(
                fixture.application.resources.getQuantityString(R.plurals.home_clear_recent_success_format, 2, 2),
                offer.summary,
            )
        } finally {
            fixture.viewModel.cancelViewModelScopeAndJoin()
            repositoryScope.cancelAndJoinScope()
        }
    }

    @Test
    fun undo_restored_offer_restores_played_rows_including_hidden() = runTest(mainDispatcherRule.testDispatcher) {
        val fixture = createFixtureAndClear()
        try {
            val offer = requireNotNull(undoRepository.pendingRecovery())

            assertEquals(UndoResult.Restored, undoRepository.undo(offer.id))

            val restored = database.mediaItemDao().getAll().associateBy { it.id }
            assertEquals(200L, restored.getValue(fixture.played.id).lastPlayedAt)
            assertEquals(1_200L, restored.getValue(fixture.played.id).positionMs)
            assertEquals(300L, restored.getValue(fixture.hiddenPlayed.id).lastPlayedAt)
            assertEquals(3_000L, restored.getValue(fixture.hiddenPlayed.id).positionMs)
            assertTrue(restored.getValue(fixture.hiddenPlayed.id).isHidden)
            assertTrue(restored.getValue(fixture.hiddenPlayed.id).isFavorite)
            assertNull(restored.getValue(fixture.unplayed.id).lastPlayedAt)
        } finally {
            fixture.viewModel.cancelViewModelScopeAndJoin()
            repositoryScope.cancelAndJoinScope()
        }
    }

    private suspend fun awaitCondition(condition: suspend () -> Boolean) {
        withContext(Dispatchers.Default) {
            withTimeout(AWAIT_TIMEOUT_MS) {
                while (!condition()) {
                    delay(AWAIT_POLL_MS)
                }
            }
        }
    }

    private data class ItemSeed(
        val folderId: Long,
        val uri: String,
        val title: String,
        val positionMs: Long = 0L,
        val lastPlayedAt: Long? = null,
        val isFavorite: Boolean = false,
        val isHidden: Boolean = false,
    )

    private suspend fun insertItem(seed: ItemSeed): MediaItemEntity {
        val entity = MediaItemEntity(
            folderId = seed.folderId,
            uri = seed.uri,
            title = seed.title,
            fileName = "${seed.title}.mp4",
            mediaType = MediaType.VIDEO,
            durationMs = 60_000L,
            sizeBytes = 1_024L,
            relativePath = "${seed.title}.mp4",
            parentPath = "",
            addedAt = 100L,
            positionMs = seed.positionMs,
            lastPlayedAt = seed.lastPlayedAt,
            isFavorite = seed.isFavorite,
            isHidden = seed.isHidden,
        )
        val id = database.mediaItemDao().insertAll(listOf(entity)).single()
        return entity.copy(id = id)
    }

    private companion object {
        const val AWAIT_TIMEOUT_MS = 5_000L
        const val AWAIT_POLL_MS = 10L
    }
}
