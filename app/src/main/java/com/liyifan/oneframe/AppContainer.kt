/*
[INPUT]: 依赖 android.content.Context、kotlinx.coroutines、同包的 data.MediaLibraryDatabase、data.MediaRepository、data.MediaAccessChecker、data.ContentResolverMediaAccessChecker、data.SubtitleAssociationStore、data.RemovedMediaAssociationStore、data.AndroidUndoSummaryStrings、data.RoomPlaybackSessionStore、data.undo（UndoRepository、UndoSnapshotKind）与数据层 DAO
[OUTPUT]: 导出 AppDependencies 接口（repository、thumbnailStore、settingsRepository、playbackEngine）与实现它的 AppContainer 手动依赖注入容器（额外暴露 lazy undoRepository、updateManager、warmUpRepository 后台预热入口与 internal isRepositoryWarmedUp 状态）；全部重型依赖按首次访问延迟初始化
[POS]: 应用根部的对象组装点。OneFrameApplication 创建唯一实例；MainActivity 通过它向下传递 MediaRepository，并把 ThumbnailStore 注入 CompositionLocal；MediaRepository 注入 ThumbnailStore 与 SubtitleAssociationStore 用于批量移除后的缓存与字幕关联清理，注入 TagDao 提供标签持久化，并注入 ContentResolverMediaAccessChecker 供设置页扫描失效媒体；同时把同一 undoRepository 实例、AndroidUndoSummaryStrings 与 RemovedMediaAssociationStore 注入 MediaRepository 供数据层可逆操作写撤销日志与软删除关联账本。持有应用级协程作用域，专用于退出界面后仍需完成的进度写入。未访问播放器/数据库的后台进程不构造 ExoPlayer、Room 与 UpdateManager，各 lazy 字段首次访问线程安全；MainActivity 在后台 IO 调用 warmUpRepository 完成 repository（含数据库与关联存储 SharedPreferences）首次构造并经 isRepositoryWarmedUp 确认后再进入组合；undoRepository 与 database 共享同一 Room 实例，并在构造时向 UndoRepository 注册 APP_SETTINGS 快照恢复器（延迟委托到 settingsRepository.restoreRawSnapshot）、MEDIA_ASSOCIATIONS 快照恢复器（延迟委托到 repository.restoreMediaAssociationsSnapshot）与 IMPORTED_FOLDER_ASSOCIATIONS 部分快照恢复器（延迟委托到 repository.restoreImportedFolderAssociationsSnapshot，关联写回部分失败保留撤销记录供只重试关联），供页面撤销操作与启动清理复用；PlaybackEngine 与 MediaRepository 共用基于同一 Room 的 RoomPlaybackSessionStore（带 MediaItemDao、PlaybackSessionArchiveDao 与保留策略裁剪），用于播放会话记录与媒体级已看完持久标记；undoRepository 额外注册 PLAYBACK_SESSIONS 快照恢复器委托 repository.restorePlaybackHistorySnapshot。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe

import android.content.Context
import com.liyifan.oneframe.data.AndroidUndoSummaryStrings
import com.liyifan.oneframe.data.AppSettingsRepository
import com.liyifan.oneframe.data.ContentResolverMediaAccessChecker
import com.liyifan.oneframe.data.LyricsAssociationStore
import com.liyifan.oneframe.data.MediaLibraryDatabase
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.data.RemovedMediaAssociationStore
import com.liyifan.oneframe.data.RoomPlaybackSessionStore
import com.liyifan.oneframe.data.SubtitleAssociationStore
import com.liyifan.oneframe.data.ThumbnailStore
import com.liyifan.oneframe.data.undo.UndoRepository
import com.liyifan.oneframe.data.undo.UndoSnapshotKind
import com.liyifan.oneframe.playback.PlaybackEngine
import com.liyifan.oneframe.update.UpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

interface AppDependencies {
    val repository: MediaRepository
    val thumbnailStore: ThumbnailStore
    val settingsRepository: AppSettingsRepository
    val playbackEngine: PlaybackEngine
}

class AppContainer(context: Context) : AppDependencies {
    private val appContext: Context = context.applicationContext

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val database: MediaLibraryDatabase by lazy {
        MediaLibraryDatabase.create(appContext)
    }

    private val playbackSessionStore: RoomPlaybackSessionStore by lazy {
        RoomPlaybackSessionStore(
            dao = database.playbackSessionDao(),
            mediaItemDao = database.mediaItemDao(),
            archiveDao = database.playbackSessionArchiveDao(),
        )
    }

    override val thumbnailStore: ThumbnailStore by lazy {
        ThumbnailStore(appContext)
    }

    private val subtitleAssociationStore: SubtitleAssociationStore by lazy {
        SubtitleAssociationStore(appContext)
    }

    private val lyricsAssociationStore: LyricsAssociationStore by lazy {
        LyricsAssociationStore(appContext)
    }

    @Volatile
    private var repositoryWarmedUp: Boolean = false

    override val repository: MediaRepository by lazy {
        MediaRepository(
            folderDao = database.importedFolderDao(),
            mediaItemDao = database.mediaItemDao(),
            externalScope = applicationScope,
            thumbnailStore = thumbnailStore,
            subtitleAssociationStore = subtitleAssociationStore,
            lyricsAssociationStore = lyricsAssociationStore,
            tagDao = database.tagDao(),
            mediaAccessChecker = ContentResolverMediaAccessChecker(appContext),
            resumeStateDao = database.mediaResumeStateDao(),
            undoRepository = undoRepository,
            undoSummaryStrings = AndroidUndoSummaryStrings(appContext),
            removedMediaAssociationStore = RemovedMediaAssociationStore(appContext),
            playbackSessionDao = database.playbackSessionDao(),
            playbackSessionStore = playbackSessionStore,
            playbackSessionArchiveDao = database.playbackSessionArchiveDao(),
        ).also { repositoryWarmedUp = true }
    }

    /** 在后台 IO 线程预热媒体库仓库，避免首次组合在 MainActivity 主线程构造 Room 与读取 SharedPreferences。 */
    fun warmUpRepository() {
        repository
    }

    /** 媒体库仓库是否已完成构造，供宿主确认首次组合前预热已结束。 */
    internal val isRepositoryWarmedUp: Boolean
        get() = repositoryWarmedUp

    override val settingsRepository: AppSettingsRepository by lazy {
        AppSettingsRepository(appContext)
    }

    val undoRepository: UndoRepository by lazy {
        UndoRepository(database).also { undo ->
            undo.registerSnapshotRestorer(UndoSnapshotKind.APP_SETTINGS) { payload ->
                check(settingsRepository.restoreRawSnapshot(payload)) { "恢复设置快照失败" }
            }
            undo.registerSnapshotRestorer(UndoSnapshotKind.MEDIA_ASSOCIATIONS) { payload ->
                repository.restoreMediaAssociationsSnapshot(payload)
            }
            undo.registerPartialSnapshotRestorer(UndoSnapshotKind.IMPORTED_FOLDER_ASSOCIATIONS) { payload ->
                repository.restoreImportedFolderAssociationsSnapshot(payload)
            }
            undo.registerSnapshotRestorer(UndoSnapshotKind.PLAYBACK_SESSIONS) { payload ->
                repository.restorePlaybackHistorySnapshot(payload)
            }
        }
    }

    override val playbackEngine: PlaybackEngine by lazy {
        PlaybackEngine(
            context = appContext,
            playbackSessionStore = playbackSessionStore,
        )
    }

    val updateManager: UpdateManager by lazy {
        UpdateManager.getInstance(appContext)
    }
}
