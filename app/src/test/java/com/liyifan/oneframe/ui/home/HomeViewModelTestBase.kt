/*
[INPUT]: 依赖 MainDispatcherRule、HomeViewModel、kotlinx-coroutines-test（TestScope、runTest）与 testing 包的内存 Fake DAO
[OUTPUT]: 导出 abstract class HomeViewModelTestBase（主调度器规则、夹具协程收尾、内存外挂关联存储、Fixture 与 createFixture）
[POS]: ui/home ViewModel 单测的共享夹具基类，不含 @Test；HomeViewModelTest 与 HomeViewModelAssociationFailureTest 继承它
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.home

import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.LyricsAssociationAccess
import com.liyifan.oneframe.data.MediaItemDao
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.data.MediaStoreScanResult
import com.liyifan.oneframe.data.SubtitleAssociationAccess
import com.liyifan.oneframe.domain.MediaScanProgress
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.SubtitleAssociation
import com.liyifan.oneframe.testing.FakeImportedFolderDao
import com.liyifan.oneframe.testing.FakeMediaItemDao
import com.liyifan.oneframe.testing.FakeTagDao
import com.liyifan.oneframe.testing.MainDispatcherRule
import com.liyifan.oneframe.testing.cancelAndJoinScope
import com.liyifan.oneframe.testing.cancelViewModelScopeAndJoin
import com.liyifan.oneframe.testing.makeMediaItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule

/** 首页 ViewModel 单测的共享夹具：调度器规则、协程收尾与内存仓库构造。 */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class HomeViewModelTestBase {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val trackedViewModels = mutableListOf<HomeViewModel>()
    private val trackedScopes = mutableListOf<CoroutineScope>()

    protected val dispatcherScheduler get() = mainDispatcherRule.testDispatcher.scheduler

    protected fun runHomeTest(body: suspend TestScope.() -> Unit) = runTest(mainDispatcherRule.testDispatcher) {
        try {
            body()
        } finally {
            releaseFixtures()
        }
    }

    private suspend fun releaseFixtures() {
        trackedViewModels.forEach { viewModel -> viewModel.cancelViewModelScopeAndJoin() }
        trackedScopes.forEach { scope -> scope.cancelAndJoinScope() }
        trackedViewModels.clear()
        trackedScopes.clear()
    }

    protected class FakeSubtitleStore(
        initial: Map<String, SubtitleAssociation> = emptyMap(),
    ) : SubtitleAssociationAccess {
        val associations: MutableMap<String, SubtitleAssociation> = initial.toMutableMap()
        var rejectPut: Boolean = false

        override fun get(mediaUri: String): SubtitleAssociation? = associations[mediaUri]

        override fun put(mediaUri: String, association: SubtitleAssociation): Boolean {
            if (rejectPut) return false
            associations[mediaUri] = association
            return true
        }

        override fun remove(mediaUri: String) {
            associations.remove(mediaUri)
        }

        override fun removeAll(mediaUris: Collection<String>) {
            mediaUris.forEach { uri -> associations.remove(uri) }
        }
    }

    protected class FakeLyricsStore(
        initial: Map<String, String> = emptyMap(),
    ) : LyricsAssociationAccess {
        val associations: MutableMap<String, String> = initial.toMutableMap()

        override fun get(mediaUri: String): String? = associations[mediaUri]

        override fun put(mediaUri: String, lyricsUri: String): Boolean {
            associations[mediaUri] = lyricsUri
            return true
        }

        override fun remove(mediaUri: String) {
            associations.remove(mediaUri)
        }

        override fun removeAll(mediaUris: Collection<String>) {
            mediaUris.forEach { uri -> associations.remove(uri) }
        }
    }

    protected data class Fixture(
        val viewModel: HomeViewModel,
        val folderDao: FakeImportedFolderDao,
        val mediaDao: FakeMediaItemDao,
        val repository: MediaRepository,
        val tagDao: FakeTagDao,
        val subtitleStore: FakeSubtitleStore,
        val lyricsStore: FakeLyricsStore,
    )

    protected fun createFixture(
        hasMediaTypeAccess: (MediaType) -> Boolean = { true },
        scanMediaStore: (suspend ((MediaScanProgress) -> Unit) -> MediaStoreScanResult)? = null,
        tagDao: FakeTagDao = FakeTagDao(),
        subtitleStore: FakeSubtitleStore = FakeSubtitleStore(),
        lyricsStore: FakeLyricsStore = FakeLyricsStore(),
        mediaDaoWrapper: (FakeMediaItemDao) -> MediaItemDao = { it },
    ): Fixture {
        val mediaDao = FakeMediaItemDao(
            initial = listOf(
                makeMediaItem(
                    id = 1L,
                    folderId = 1L,
                    title = "Episode 1",
                    fileName = "ep1.mp4",
                    mediaType = MediaType.VIDEO,
                    relativePath = "ep1.mp4",
                    positionMs = 10_000L,
                    durationMs = 60_000L,
                    lastPlayedAt = 200L,
                    sizeBytes = 1_000L,
                ),
                makeMediaItem(
                    id = 2L,
                    folderId = 1L,
                    title = "Episode 2",
                    fileName = "ep2.mp4",
                    mediaType = MediaType.VIDEO,
                    relativePath = "ep2.mp4",
                    durationMs = 60_000L,
                    lastPlayedAt = 100L,
                    sizeBytes = 2_000L,
                ),
                makeMediaItem(
                    id = 3L,
                    folderId = 1L,
                    title = "Theme",
                    fileName = "theme.mp3",
                    mediaType = MediaType.AUDIO,
                    relativePath = "Music/theme.mp3",
                    parentPath = "Music",
                    sizeBytes = 500L,
                ),
                makeMediaItem(
                    id = 4L,
                    folderId = 1L,
                    title = "Favorite",
                    fileName = "fav.mp4",
                    mediaType = MediaType.VIDEO,
                    relativePath = "fav.mp4",
                    isFavorite = true,
                    sizeBytes = 1_500L,
                ),
            ),
        )
        val folderDao = FakeImportedFolderDao(
            initial = listOf(
                ImportedFolderEntity(id = 1L, name = "Show", sourcePath = "Show", importedAt = 1L),
            ),
            mediaDao = mediaDao,
        )
        val testDispatcher = UnconfinedTestDispatcher(dispatcherScheduler)
        val externalScope = CoroutineScope(SupervisorJob() + testDispatcher)
        val repository = MediaRepository(
            folderDao = folderDao,
            mediaItemDao = mediaDaoWrapper(mediaDao),
            externalScope = externalScope,
            subtitleAssociationStore = subtitleStore,
            lyricsAssociationStore = lyricsStore,
            tagDao = tagDao,
            associationDispatcher = testDispatcher,
        )
        val viewModel = HomeViewModel(
            repository = repository,
            hasMediaPermission = { true },
            hasMediaTypeAccess = hasMediaTypeAccess,
            scanMediaStore = scanMediaStore,
            computationDispatcher = testDispatcher,
            ioDispatcher = testDispatcher,
        )
        trackedScopes += externalScope
        trackedViewModels += viewModel
        return Fixture(
            viewModel = viewModel,
            folderDao = folderDao,
            mediaDao = mediaDao,
            repository = repository,
            tagDao = tagDao,
            subtitleStore = subtitleStore,
            lyricsStore = lyricsStore,
        )
    }
}
