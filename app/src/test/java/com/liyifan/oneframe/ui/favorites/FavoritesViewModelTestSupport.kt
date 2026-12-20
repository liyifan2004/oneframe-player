/*
[INPUT]: 依赖 JUnit 4（Rule）、Robolectric（ApplicationProvider）、Room.inMemoryDatabaseBuilder、kotlinx.coroutines（CoroutineDispatcher、CoroutineScope、CoroutineStart、Dispatchers、SupervisorJob、launch、Flow、Flow.first、Flow.update、MutableStateFlow、withContext、withTimeout）、kotlinx-coroutines-test（TestScope、UnconfinedTestDispatcher）、同包 FavoritesViewModel/FavoritesUiState/FavoritesTextResources、data（MediaLibraryDatabase、MediaRepository、ImportedFolderDao、MediaItemDao、TagDao、ImportedFolderEntity、MediaItemEntity、MediaTagCrossRef、TagEntity）、data.undo（UndoRepository、UndoOffer）、ui.notice.AppNotice 与 testing（MainDispatcherRule、cancelAndJoinScope、cancelViewModelScopeAndJoin、makeMediaItem）
[OUTPUT]: 导出 FavoritesViewModelTestSupport 基类（共享默认 StandardTestDispatcher 的 MainDispatcherRule）、Fixture/FixtureConfig/TestFavoritesTexts、failure toggle 与可控 DAO 替身、TestScope 上的 withFixture/createFixture/seedFavoritesDatabase/defaultFavorites、awaitReady/awaitError/awaitOffer/awaitNotice 真实时间等待辅助与 items/entryIds/testFavoritesString/testFavoritesQuantity 文案替身
[POS]: test/ui/favorites 的 FavoritesViewModel 测试共享夹具。集中内存 Room 建库、受控媒体 DAO 失败注入、收藏 ViewModel 与撤销仓库装配、backgroundScope 子作用域收集 uiState/offers，收尾按「停收集器 → 取消 viewModelScope → 取消其他作用域 → 关库」等待完成，等待统一走 StateFlow.first 配合真实时间超时。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.favorites

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.liyifan.oneframe.data.ImportedFolderDao
import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.MediaItemDao
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.MediaLibraryDatabase
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.data.MediaTagCrossRef
import com.liyifan.oneframe.data.TagDao
import com.liyifan.oneframe.data.TagEntity
import com.liyifan.oneframe.data.undo.UndoOffer
import com.liyifan.oneframe.data.undo.UndoRepository
import com.liyifan.oneframe.domain.MediaTagPair
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.TagSummary
import com.liyifan.oneframe.testing.MainDispatcherRule
import com.liyifan.oneframe.testing.cancelAndJoinScope
import com.liyifan.oneframe.testing.cancelViewModelScopeAndJoin
import com.liyifan.oneframe.testing.makeMediaItem
import com.liyifan.oneframe.ui.notice.AppNotice
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.coroutines.CoroutineContext

abstract class FavoritesViewModelTestSupport {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()
}

private object TestFavoritesTexts : FavoritesTextResources {
    override fun string(resId: Int, vararg args: Any): String = testFavoritesString(resId, *args)

    override fun quantity(resId: Int, quantity: Int, vararg args: Any): String = testFavoritesQuantity(resId, quantity, *args)
}

internal data class Fixture(
    val viewModel: FavoritesViewModel,
    val database: MediaLibraryDatabase,
    val mediaDao: ControllableMediaItemDao,
    val tagDao: TagDao,
    val repository: MediaRepository,
    val undoRepository: UndoRepository,
    val notices: MutableList<AppNotice>,
    val offers: MutableList<UndoOffer>,
    val noticeVersion: MutableStateFlow<Int>,
    val offerVersion: MutableStateFlow<Int>,
)

internal class RecordingDispatcher : CoroutineDispatcher() {
    var dispatchCount = 0

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        dispatchCount++
        block.run()
    }
}

internal class FailureToggle(var fail: Boolean = false)

internal class FailingFolderDao(
    private val delegate: ImportedFolderDao,
    private val toggle: FailureToggle,
) : ImportedFolderDao by delegate {
    override fun observeAll(): Flow<List<ImportedFolderEntity>> = if (toggle.fail) {
        flow { throw IllegalStateException("db closed") }
    } else {
        delegate.observeAll()
    }
}

internal class FailingTagDao(
    private val delegate: TagDao,
    private val toggle: FailureToggle,
) : TagDao by delegate {
    override fun observeSummaries(): Flow<List<TagSummary>> = if (toggle.fail) {
        flow { throw IllegalStateException("db closed") }
    } else {
        delegate.observeSummaries()
    }

    override fun observeAllMediaTagPairs(): Flow<List<MediaTagPair>> = if (toggle.fail) {
        flow { throw IllegalStateException("db closed") }
    } else {
        delegate.observeAllMediaTagPairs()
    }
}

internal class ControllableMediaItemDao(
    private val delegate: MediaItemDao,
) : MediaItemDao by delegate {
    var favoriteFailure: RuntimeException? = null
    var favoriteBatchFailure: RuntimeException? = null
    var hiddenFailure: RuntimeException? = null

    override suspend fun setFavorite(id: Long, favorite: Boolean) {
        favoriteFailure?.let { throw it }
        delegate.setFavorite(id, favorite)
    }

    override suspend fun setFavoriteBatch(ids: List<Long>, favorite: Boolean) {
        favoriteBatchFailure?.let { throw it }
        delegate.setFavoriteBatch(ids, favorite)
    }

    override suspend fun setHidden(id: Long, hidden: Boolean): Int {
        hiddenFailure?.let { throw it }
        return delegate.setHidden(id, hidden)
    }
}

internal data class FixtureConfig(
    val folderSourcePath: String = "Movies",
    val computationDispatcher: CoroutineDispatcher? = null,
    val folderFailure: FailureToggle? = null,
    val tagFailure: FailureToggle? = null,
    val savedStateHandle: SavedStateHandle? = null,
    val extraItems: List<MediaItemEntity> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
internal suspend fun TestScope.withFixture(
    config: FixtureConfig = FixtureConfig(),
    block: suspend (Fixture) -> Unit,
) {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val database = Room.inMemoryDatabaseBuilder(context, MediaLibraryDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    val testDispatcher = UnconfinedTestDispatcher(testScheduler)
    val externalScope = CoroutineScope(SupervisorJob(backgroundScope.coroutineContext[Job]) + testDispatcher)
    val collectorScope = CoroutineScope(SupervisorJob(backgroundScope.coroutineContext[Job]) + testDispatcher)
    val viewModelStore = ViewModelStore()
    var viewModel: FavoritesViewModel? = null
    try {
        seedFavoritesDatabase(database, config.folderSourcePath, config.extraItems)
        val resolvedConfig = config.copy(computationDispatcher = config.computationDispatcher ?: testDispatcher)
        val fixture = createFixture(
            database = database,
            config = resolvedConfig,
            externalScope = externalScope,
            collectorScope = collectorScope,
            viewModelStore = viewModelStore,
        )
        viewModel = fixture.viewModel
        block(fixture)
    } finally {
        collectorScope.cancelAndJoinScope()
        viewModel?.cancelViewModelScopeAndJoin()
        viewModelStore.clear()
        externalScope.cancelAndJoinScope()
        database.close()
    }
}

private suspend fun seedFavoritesDatabase(
    database: MediaLibraryDatabase,
    folderSourcePath: String,
    extraItems: List<MediaItemEntity>,
) {
    database.importedFolderDao().insert(
        ImportedFolderEntity(id = 1L, name = "Movies", sourcePath = folderSourcePath, importedAt = 1L),
    )
    database.mediaItemDao().insertAll(defaultFavorites(extraItems))
    val baseTagDao = database.tagDao()
    baseTagDao.insertTag(TagEntity(id = 5L, name = "Action", createdAt = 1L))
    baseTagDao.insertCrossRefs(
        listOf(MediaTagCrossRef(mediaId = 1L, tagId = 5L), MediaTagCrossRef(mediaId = 2L, tagId = 5L)),
    )
}

private fun defaultFavorites(extraItems: List<MediaItemEntity>): List<MediaItemEntity> = listOf(
    makeMediaItem(
        id = 1L,
        folderId = 1L,
        title = "Alpha",
        fileName = "alpha.mp4",
        mediaType = MediaType.VIDEO,
        sizeBytes = 1_000L,
        addedAt = 100L,
        isFavorite = true,
    ),
    makeMediaItem(
        id = 2L,
        folderId = 1L,
        title = "Beta",
        fileName = "beta.mp3",
        mediaType = MediaType.AUDIO,
        sizeBytes = 3_000L,
        addedAt = 200L,
        isFavorite = true,
    ),
    makeMediaItem(
        id = 3L,
        folderId = 1L,
        title = "Not Favorite",
        fileName = "gamma.mp4",
        mediaType = MediaType.VIDEO,
        addedAt = 300L,
    ),
) + extraItems

private suspend fun createFixture(
    database: MediaLibraryDatabase,
    config: FixtureConfig,
    externalScope: CoroutineScope,
    collectorScope: CoroutineScope,
    viewModelStore: ViewModelStore,
): Fixture {
    val baseTagDao = database.tagDao()
    val folderDao: ImportedFolderDao = if (config.folderFailure != null) {
        FailingFolderDao(database.importedFolderDao(), config.folderFailure)
    } else {
        database.importedFolderDao()
    }
    val tagDao: TagDao = if (config.tagFailure != null) {
        FailingTagDao(baseTagDao, config.tagFailure)
    } else {
        baseTagDao
    }
    val mediaDao = ControllableMediaItemDao(database.mediaItemDao())
    val repository = MediaRepository(
        folderDao = folderDao,
        mediaItemDao = mediaDao,
        externalScope = externalScope,
        tagDao = tagDao,
    )
    val undoRepository = UndoRepository(database)
    val notices = CopyOnWriteArrayList<AppNotice>()
    val offers = CopyOnWriteArrayList<UndoOffer>()
    val noticeVersion = MutableStateFlow(0)
    val offerVersion = MutableStateFlow(0)
    val viewModel = FavoritesViewModel(
        repository = repository,
        undoRepository = undoRepository,
        texts = TestFavoritesTexts,
        noticeSink = { notice ->
            notices += notice
            noticeVersion.update { version -> version + 1 }
        },
        computationDispatcher = checkNotNull(config.computationDispatcher),
        savedStateHandle = config.savedStateHandle,
    )
    viewModelStore.put("favorites", viewModel)
    collectorScope.collectUiState(viewModel)
    collectorScope.collectOffers(undoRepository, offers, offerVersion)
    return Fixture(
        viewModel = viewModel,
        database = database,
        mediaDao = mediaDao,
        tagDao = baseTagDao,
        repository = repository,
        undoRepository = undoRepository,
        notices = notices,
        offers = offers,
        noticeVersion = noticeVersion,
        offerVersion = offerVersion,
    )
}

private fun CoroutineScope.collectUiState(viewModel: FavoritesViewModel) {
    launch(start = CoroutineStart.UNDISPATCHED) { viewModel.uiState.collect {} }
}

private fun CoroutineScope.collectOffers(
    undoRepository: UndoRepository,
    offers: MutableList<UndoOffer>,
    offerVersion: MutableStateFlow<Int>,
) {
    launch(start = CoroutineStart.UNDISPATCHED) {
        undoRepository.offers.collect { offer ->
            offers += offer
            offerVersion.update { version -> version + 1 }
        }
    }
}

private suspend fun <T> awaitWithRealTimeout(block: suspend () -> T): T = withContext(Dispatchers.Default) {
    withTimeout(5_000L) { block() }
}

internal suspend fun FavoritesViewModel.awaitReady(
    predicate: (FavoritesUiState.Ready) -> Boolean = { true },
): FavoritesUiState.Ready = awaitWithRealTimeout {
    uiState.first { state -> state is FavoritesUiState.Ready && predicate(state) } as FavoritesUiState.Ready
}

internal suspend fun FavoritesViewModel.awaitError(): FavoritesUiState.Error = awaitWithRealTimeout {
    uiState.first { state -> state is FavoritesUiState.Error } as FavoritesUiState.Error
}

internal suspend fun Fixture.awaitOffer(count: Int = 1): UndoOffer = awaitWithRealTimeout {
    offerVersion.first { offers.size >= count }
    offers[count - 1]
}

internal suspend fun Fixture.awaitNotice(predicate: (AppNotice) -> Boolean): AppNotice = awaitWithRealTimeout {
    val existing = notices.lastOrNull(predicate)
    if (existing != null) {
        existing
    } else {
        noticeVersion.first { notices.lastOrNull(predicate) != null }
        checkNotNull(notices.lastOrNull(predicate)) { "等待提示超时" }
    }
}

internal suspend fun Fixture.items(): List<MediaItemEntity> = database.mediaItemDao().getAll()

internal fun FavoritesUiState.Ready.entryIds(): List<Long> = groups.flatMap { group -> group.entries.map { it.item.id } }

internal fun testFavoritesString(resId: Int, vararg args: Any): String = buildString {
    append("string:").append(resId)
    args.forEach { arg -> append('|').append(arg) }
}

internal fun testFavoritesQuantity(resId: Int, quantity: Int, vararg args: Any): String = buildString {
    append("plurals:").append(resId).append('#').append(quantity)
    args.forEach { arg -> append('|').append(arg) }
}
