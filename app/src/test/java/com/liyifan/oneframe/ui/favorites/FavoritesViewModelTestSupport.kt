/*
[INPUT]: 依赖 JUnit 4（Rule）、Robolectric（ApplicationProvider）、Room.inMemoryDatabaseBuilder、kotlinx.coroutines（CoroutineDispatcher、CoroutineScope、Dispatchers、SupervisorJob、cancel、delay、withTimeout、launch、Flow、UnconfinedTestDispatcher）、同包 FavoritesViewModel/FavoritesUiState/FavoritesTextResources、data（MediaLibraryDatabase、MediaRepository、ImportedFolderDao、MediaItemDao、TagDao、ImportedFolderEntity、MediaItemEntity、MediaTagCrossRef、TagEntity）、data.undo（UndoRepository、UndoOffer）、ui.notice.AppNotice 与 testing（MainDispatcherRule、makeMediaItem）
[OUTPUT]: 导出 FavoritesViewModelTestSupport 基类（共享 MainDispatcherRule）、Fixture/FixtureConfig/TestFavoritesTexts、failure toggle 与可控 DAO 替身、withFixture/createFixture/seedFavoritesDatabase/defaultFavorites、awaitReady/awaitOffer/awaitNotice/items/entryIds 挂起等待辅助与 testFavoritesString/testFavoritesQuantity 文案替身
[POS]: test/ui/favorites 的 FavoritesViewModel 测试共享夹具。集中内存 Room 建库、受控媒体 DAO 失败注入、收藏 ViewModel 与撤销仓库装配、uiState/offers 收集与轮询等待，供 FavoritesViewModelTest 与 FavoritesViewModelFailureTest 复用，避免两个测试类复制夹具。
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
import com.liyifan.oneframe.testing.makeMediaItem
import com.liyifan.oneframe.ui.notice.AppNotice
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.coroutines.CoroutineContext

@OptIn(ExperimentalCoroutinesApi::class)
abstract class FavoritesViewModelTestSupport {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(UnconfinedTestDispatcher())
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
    val computationDispatcher: CoroutineDispatcher = Dispatchers.Unconfined,
    val folderFailure: FailureToggle? = null,
    val tagFailure: FailureToggle? = null,
    val savedStateHandle: SavedStateHandle? = null,
    val extraItems: List<MediaItemEntity> = emptyList(),
)

internal suspend fun withFixture(
    config: FixtureConfig = FixtureConfig(),
    block: suspend (Fixture) -> Unit,
) {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val database = Room.inMemoryDatabaseBuilder(context, MediaLibraryDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    val externalScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    val collectorScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    val viewModelStore = ViewModelStore()
    try {
        seedFavoritesDatabase(database, config.folderSourcePath, config.extraItems)
        block(
            createFixture(
                database = database,
                config = config,
                externalScope = externalScope,
                collectorScope = collectorScope,
                viewModelStore = viewModelStore,
            ),
        )
    } finally {
        viewModelStore.clear()
        collectorScope.cancel()
        externalScope.cancel()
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
    val viewModel = FavoritesViewModel(
        repository = repository,
        undoRepository = undoRepository,
        texts = TestFavoritesTexts,
        noticeSink = { notice -> notices += notice },
        computationDispatcher = config.computationDispatcher,
        savedStateHandle = config.savedStateHandle,
    )
    viewModelStore.put("favorites", viewModel)
    collectorScope.launch { viewModel.uiState.collect {} }
    collectorScope.launch { undoRepository.offers.collect { offer -> offers += offer } }
    return Fixture(
        viewModel = viewModel,
        database = database,
        mediaDao = mediaDao,
        tagDao = baseTagDao,
        repository = repository,
        undoRepository = undoRepository,
        notices = notices,
        offers = offers,
    )
}

internal suspend fun FavoritesViewModel.awaitReady(
    predicate: (FavoritesUiState.Ready) -> Boolean = { true },
): FavoritesUiState.Ready = withTimeout(5_000L) {
    var state = uiState.value
    while (true) {
        if (state is FavoritesUiState.Ready && predicate(state)) break
        delay(5)
        state = uiState.value
    }
    state as FavoritesUiState.Ready
}

internal suspend fun Fixture.awaitOffer(count: Int = 1): UndoOffer = withTimeout(5_000L) {
    while (offers.size < count) delay(5)
    offers[count - 1]
}

internal suspend fun Fixture.awaitNotice(predicate: (AppNotice) -> Boolean): AppNotice = withTimeout(5_000L) {
    var match = notices.lastOrNull(predicate)
    while (match == null) {
        delay(5)
        match = notices.lastOrNull(predicate)
    }
    match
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
