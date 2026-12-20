/*
[INPUT]: 依赖 JUnit 4（Rule）、Robolectric（ApplicationProvider）、Room.inMemoryDatabaseBuilder、kotlinx.coroutines（CoroutineDispatcher、CoroutineScope、Dispatchers、SupervisorJob、cancel、delay、withTimeout、launch、Flow、UnconfinedTestDispatcher）、同包 HistoryViewModel/HistoryUiState/HistoryEntry/HistoryTextResources、data（MediaLibraryDatabase、MediaRepository、ImportedFolderDao、MediaItemDao、TagDao、ImportedFolderEntity、MediaItemEntity、MediaTagCrossRef、TagEntity）、data.undo（UndoRepository、UndoOffer）、ui.notice.AppNotice 与 testing（MainDispatcherRule、makeMediaItem）
[OUTPUT]: 导出 HistoryViewModelTestSupport 基类（共享 MainDispatcherRule）、Fixture/FixtureConfig/TestHistoryTexts、failure toggle 与可控 DAO 替身、withFixture/createFixture/seedHistoryDatabase、awaitReady/awaitOffer/awaitNotice/items/entryIds 挂起等待辅助与 testString/testQuantity 文案替身
[POS]: test/ui/history 的历史 ViewModel 测试共享夹具。集中内存 Room 建库、受控媒体 DAO 失败注入、历史 ViewModel 与撤销仓库装配、uiState/offers 收集与轮询等待，供 HistoryViewModelTest 与 HistoryViewModelFailureTest 复用，避免两个测试类复制夹具。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.history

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
abstract class HistoryViewModelTestSupport {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(UnconfinedTestDispatcher())
}

private object TestHistoryTexts : HistoryTextResources {
    override fun string(resId: Int, vararg args: Any): String = testString(resId, *args)

    override fun quantity(resId: Int, quantity: Int, vararg args: Any): String = testQuantity(resId, quantity, *args)
}

internal data class Fixture(
    val viewModel: HistoryViewModel,
    val database: MediaLibraryDatabase,
    val mediaDao: ControllableMediaItemDao,
    val tagDao: TagDao,
    val repository: MediaRepository,
    val undoRepository: UndoRepository,
    val notices: MutableList<AppNotice>,
    val offers: MutableList<UndoOffer>,
    val states: MutableList<HistoryUiState>,
)

private fun defaultItems(): List<MediaItemEntity> = playedItems() + unplayedItems()

private fun playedItems(): List<MediaItemEntity> = listOf(
    makeMediaItem(
        id = 1L,
        folderId = 1L,
        title = "Alpha",
        fileName = "alpha.mp4",
        mediaType = MediaType.VIDEO,
        durationMs = 60_000L,
        positionMs = 30_000L,
        lastPlayedAt = 300L,
        isFavorite = true,
    ),
    makeMediaItem(
        id = 2L,
        folderId = 1L,
        title = "Beta",
        fileName = "beta.mp3",
        mediaType = MediaType.AUDIO,
        durationMs = 60_000L,
        positionMs = 60_000L,
        lastPlayedAt = 200L,
    ),
    makeMediaItem(
        id = 6L,
        folderId = 1L,
        title = "Unknown",
        fileName = "unknown.mp3",
        mediaType = MediaType.AUDIO,
        durationMs = 0L,
        positionMs = 5_000L,
        lastPlayedAt = 150L,
    ),
)

private fun unplayedItems(): List<MediaItemEntity> = listOf(
    makeMediaItem(
        id = 3L,
        folderId = 1L,
        title = "Gamma",
        fileName = "gamma.mp4",
        mediaType = MediaType.VIDEO,
        durationMs = 60_000L,
        positionMs = 0L,
        lastPlayedAt = 100L,
    ),
    makeMediaItem(
        id = 4L,
        folderId = 1L,
        title = "Never",
        fileName = "never.mp4",
        mediaType = MediaType.VIDEO,
        durationMs = 60_000L,
        lastPlayedAt = null,
    ),
    makeMediaItem(
        id = 5L,
        folderId = 1L,
        title = "Hidden",
        fileName = "hidden.mp4",
        mediaType = MediaType.VIDEO,
        durationMs = 60_000L,
        positionMs = 10_000L,
        lastPlayedAt = 400L,
        isHidden = true,
    ),
)

internal class RecordingDispatcher(
    private val delegate: CoroutineDispatcher,
) : CoroutineDispatcher() {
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
    var updatePositionFailure: RuntimeException? = null
    var resetPlaybackFailure: RuntimeException? = null
    var hiddenFailure: RuntimeException? = null
    var clearLastPlayedFailure: RuntimeException? = null
    var clearRecentPlayedFailure: RuntimeException? = null
    var observeHiddenFailure: RuntimeException? = null

    override suspend fun setFavorite(id: Long, favorite: Boolean) {
        favoriteFailure?.let { throw it }
        delegate.setFavorite(id, favorite)
    }

    override suspend fun updatePosition(id: Long, positionMs: Long): Int {
        updatePositionFailure?.let { throw it }
        return delegate.updatePosition(id, positionMs)
    }

    override suspend fun resetPlaybackProgress(id: Long): Int {
        resetPlaybackFailure?.let { throw it }
        return delegate.resetPlaybackProgress(id)
    }

    override suspend fun setHidden(id: Long, hidden: Boolean): Int {
        hiddenFailure?.let { throw it }
        return delegate.setHidden(id, hidden)
    }

    override suspend fun clearLastPlayedAt(id: Long): Int {
        clearLastPlayedFailure?.let { throw it }
        return delegate.clearLastPlayedAt(id)
    }

    override suspend fun clearRecentPlayed() {
        clearRecentPlayedFailure?.let { throw it }
        delegate.clearRecentPlayed()
    }

    override fun observeHidden(): Flow<List<MediaItemEntity>> = observeHiddenFailure?.let { error ->
        flow { throw error }
    } ?: delegate.observeHidden()
}

internal data class FixtureConfig(
    val computationDispatcher: CoroutineDispatcher = Dispatchers.Unconfined,
    val folderFailure: FailureToggle? = null,
    val tagFailure: FailureToggle? = null,
    val hiddenFailure: Boolean = false,
    val savedStateHandle: SavedStateHandle? = null,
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
        seedHistoryDatabase(database)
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

private suspend fun seedHistoryDatabase(database: MediaLibraryDatabase) {
    database.importedFolderDao().insert(
        ImportedFolderEntity(id = 1L, name = "Movies", sourcePath = "Movies", importedAt = 1L),
    )
    database.mediaItemDao().insertAll(defaultItems())
    database.tagDao().insertTag(TagEntity(id = 5L, name = "Action", createdAt = 2L))
    database.tagDao().insertCrossRefs(
        listOf(MediaTagCrossRef(mediaId = 1L, tagId = 5L), MediaTagCrossRef(mediaId = 5L, tagId = 5L)),
    )
}

private suspend fun createFixture(
    database: MediaLibraryDatabase,
    config: FixtureConfig,
    externalScope: CoroutineScope,
    collectorScope: CoroutineScope,
    viewModelStore: ViewModelStore,
): Fixture {
    val folderDao: ImportedFolderDao = if (config.folderFailure != null) {
        FailingFolderDao(database.importedFolderDao(), config.folderFailure)
    } else {
        database.importedFolderDao()
    }
    val baseTagDao = database.tagDao()
    val tagDao: TagDao = if (config.tagFailure != null) {
        FailingTagDao(baseTagDao, config.tagFailure)
    } else {
        baseTagDao
    }
    val mediaDao = ControllableMediaItemDao(database.mediaItemDao()).apply {
        if (config.hiddenFailure) observeHiddenFailure = IllegalStateException("hidden observe failed")
    }
    val repository = MediaRepository(
        folderDao = folderDao,
        mediaItemDao = mediaDao,
        externalScope = externalScope,
        tagDao = tagDao,
    )
    val undoRepository = UndoRepository(database)
    val notices = CopyOnWriteArrayList<AppNotice>()
    val offers = CopyOnWriteArrayList<UndoOffer>()
    val states = CopyOnWriteArrayList<HistoryUiState>()
    val viewModel = HistoryViewModel(
        repository = repository,
        undoRepository = undoRepository,
        texts = TestHistoryTexts,
        noticeSink = { notice -> notices += notice },
        computationDispatcher = config.computationDispatcher,
        savedStateHandle = config.savedStateHandle,
    )
    viewModelStore.put("history", viewModel)
    collectorScope.launch { viewModel.uiState.collect { state -> states += state } }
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
        states = states,
    )
}

internal suspend fun HistoryViewModel.awaitReady(
    predicate: (HistoryUiState.Ready) -> Boolean = { true },
): HistoryUiState.Ready = withTimeout(5_000L) {
    var state = uiState.value
    while (true) {
        if (state is HistoryUiState.Ready && predicate(state)) break
        delay(5)
        state = uiState.value
    }
    state as HistoryUiState.Ready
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

internal fun HistoryUiState.Ready.entryIds(): List<Long> = entries.map { entry -> entry.item.id }

internal fun testString(resId: Int, vararg args: Any): String = buildString {
    append("string:").append(resId)
    args.forEach { arg -> append('|').append(arg) }
}

internal fun testQuantity(resId: Int, quantity: Int, vararg args: Any): String = buildString {
    append("plurals:").append(resId).append('#').append(quantity)
    args.forEach { arg -> append('|').append(arg) }
}
