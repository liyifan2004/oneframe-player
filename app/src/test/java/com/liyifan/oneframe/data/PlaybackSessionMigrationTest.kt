/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、ApplicationProvider）、android.database.sqlite.SQLiteDatabase、androidx.room.Room、kotlinx.coroutines.runBlocking、test/testing.makeMediaItem、主源码 data（MediaLibraryDatabase、MIGRATION_10_11、ImportedFolderEntity）
[OUTPUT]: 导出 PlaybackSessionMigrationTest（v10→v12 迁移保留媒体进度、新建播放会话两表与索引、增加已看完标记列且不伪造任何历史会话或观看区间）
[POS]: test/data 的播放会话 Room 迁移测试。构造含既有媒体数据的 v10 文件库后经 MIGRATION_10_11 与 MIGRATION_11_12 打开 Room v12，锁定迁移只建表与增加列不回填旧进度数据，且建表 SQL 与实体导出 schema 一致。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.testing.makeMediaItem
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class PlaybackSessionMigrationTest {
    private val databaseName = "playback-session-migration-test.db"
    private lateinit var context: Context
    private var database: MediaLibraryDatabase? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(databaseName)
    }

    @After
    fun tearDown() {
        database?.close()
        context.deleteDatabase(databaseName)
    }

    private fun prepareVersionTenFile() = runBlocking {
        val initial = Room.databaseBuilder(context, MediaLibraryDatabase::class.java, databaseName)
            .allowMainThreadQueries()
            .build()
        try {
            val folderId = initial.importedFolderDao().insert(
                ImportedFolderEntity(name = "测试文件夹", sourcePath = "Movies/Test", importedAt = 100L),
            )
            initial.mediaItemDao().insertAll(
                listOf(
                    makeMediaItem(
                        id = 1L,
                        folderId = folderId,
                        title = "老视频",
                        positionMs = 1_200L,
                        lastPlayedAt = 200L,
                    ),
                    makeMediaItem(
                        id = 2L,
                        folderId = folderId,
                        title = "已到片尾",
                        fileName = "ended.mp4",
                        relativePath = "ended.mp4",
                        durationMs = 60_000L,
                        positionMs = 58_000L,
                        lastPlayedAt = 300L,
                        uri = "content://media/2",
                    ),
                    makeMediaItem(
                        id = 3L,
                        folderId = folderId,
                        title = "自然播完归零",
                        fileName = "natural.mp4",
                        relativePath = "natural.mp4",
                        durationMs = 60_000L,
                        positionMs = 0L,
                        lastPlayedAt = 400L,
                        uri = "content://media/3",
                    ),
                ),
            )
        } finally {
            initial.close()
        }
        val file = context.getDatabasePath(databaseName)
        val sqlite = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE)
        try {
            sqlite.execSQL("DROP TABLE IF EXISTS `playback_session_ranges`")
            sqlite.execSQL("DROP TABLE IF EXISTS `playback_sessions`")
            rebuildLegacyTables(sqlite)
            sqlite.version = 10
        } finally {
            sqlite.close()
        }
    }

    private fun rebuildLegacyTables(sqlite: SQLiteDatabase) {
        sqlite.execSQL("PRAGMA foreign_keys=OFF")
        sqlite.execSQL(
            "CREATE TABLE `media_items_v10` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`folderId` INTEGER NOT NULL, `uri` TEXT NOT NULL, `title` TEXT NOT NULL, " +
                "`fileName` TEXT NOT NULL, `mediaType` TEXT NOT NULL, `durationMs` INTEGER NOT NULL, " +
                "`sizeBytes` INTEGER NOT NULL, `relativePath` TEXT NOT NULL, `parentPath` TEXT NOT NULL, " +
                "`addedAt` INTEGER NOT NULL, `positionMs` INTEGER NOT NULL, `lastPlayedAt` INTEGER, " +
                "`isFavorite` INTEGER NOT NULL DEFAULT 0, `isHidden` INTEGER NOT NULL DEFAULT 0, " +
                "FOREIGN KEY(`folderId`) REFERENCES `imported_folders`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        sqlite.execSQL(
            "INSERT INTO `media_items_v10` (`id`, `folderId`, `uri`, `title`, `fileName`, `mediaType`, " +
                "`durationMs`, `sizeBytes`, `relativePath`, `parentPath`, `addedAt`, `positionMs`, " +
                "`lastPlayedAt`, `isFavorite`, `isHidden`) SELECT `id`, `folderId`, `uri`, `title`, " +
                "`fileName`, `mediaType`, `durationMs`, `sizeBytes`, `relativePath`, `parentPath`, " +
                "`addedAt`, `positionMs`, `lastPlayedAt`, `isFavorite`, `isHidden` FROM `media_items`",
        )
        sqlite.execSQL("DROP TABLE `media_items`")
        sqlite.execSQL("ALTER TABLE `media_items_v10` RENAME TO `media_items`")
        sqlite.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_media_items_uri` ON `media_items` (`uri`)")
        sqlite.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_media_items_folderId_parentPath` " +
                "ON `media_items` (`folderId`, `parentPath`)",
        )
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_last_played_at` ON `media_items` (`lastPlayedAt`)")
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_is_favorite` ON `media_items` (`isFavorite`)")
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_is_hidden` ON `media_items` (`isHidden`)")
        sqlite.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_media_items_isHidden_addedAt_id` " +
                "ON `media_items` (`isHidden`, `addedAt`, `id`)",
        )
        sqlite.execSQL(
            "CREATE TABLE `media_resume_states_v10` (" +
                "`pathKey` TEXT NOT NULL, `positionMs` INTEGER NOT NULL, `lastPlayedAt` INTEGER, " +
                "`isFavorite` INTEGER NOT NULL, `isHidden` INTEGER NOT NULL, `tagNames` TEXT NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`pathKey`))",
        )
        sqlite.execSQL(
            "INSERT INTO `media_resume_states_v10` (`pathKey`, `positionMs`, `lastPlayedAt`, " +
                "`isFavorite`, `isHidden`, `tagNames`, `updatedAt`) SELECT `pathKey`, `positionMs`, " +
                "`lastPlayedAt`, `isFavorite`, `isHidden`, `tagNames`, `updatedAt` FROM `media_resume_states`",
        )
        sqlite.execSQL("DROP TABLE `media_resume_states`")
        sqlite.execSQL("ALTER TABLE `media_resume_states_v10` RENAME TO `media_resume_states`")
    }

    private fun tableExists(name: String): Boolean {
        val opened = database ?: error("database not opened")
        opened.openHelper.readableDatabase.query(
            "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name = ?",
            arrayOf(name),
        ).use { cursor ->
            cursor.moveToFirst()
            return cursor.getInt(0) > 0
        }
    }

    @Test
    fun migrating_from_v10_to_v11_creates_empty_session_tables_without_fabricating_history() = runBlocking {
        prepareVersionTenFile()
        val opened = Room.databaseBuilder(context, MediaLibraryDatabase::class.java, databaseName)
            .addMigrations(
                MediaLibraryDatabase.MIGRATION_10_11,
                MediaLibraryDatabase.MIGRATION_11_12,
            )
            .allowMainThreadQueries()
            .build()
        database = opened

        val item = opened.mediaItemDao().getById(1L)
        assertNotNull("迁移后既有媒体条目必须保留", item)
        assertEquals("老视频", item?.title)
        assertEquals(1_200L, item?.positionMs)
        assertEquals(200L, item?.lastPlayedAt)
        assertTrue("未看完条目迁移后已看完标记保持 false", item?.isWatchedCompleted == false)
        assertTrue(
            "片尾进度条目迁移后回填已看完标记",
            opened.mediaItemDao().getById(2L)?.isWatchedCompleted == true,
        )
        assertTrue(
            "自然播完归零条目迁移后回填已看完标记",
            opened.mediaItemDao().getById(3L)?.isWatchedCompleted == true,
        )

        assertTrue("v10→v11 迁移必须新建 playback_sessions 表", tableExists("playback_sessions"))
        assertTrue("v10→v11 迁移必须新建 playback_session_ranges 表", tableExists("playback_session_ranges"))
        assertTrue("迁移不得从旧进度伪造任何播放会话", opened.playbackSessionDao().getSessionsForMedia(1L).isEmpty())
        val rangeCount = opened.openHelper.readableDatabase.query("SELECT COUNT(*) FROM playback_session_ranges").use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }
        assertEquals("迁移不得从旧进度伪造任何观看区间", 0, rangeCount)

        val rangesTableColumns = mutableListOf<String>()
        opened.openHelper.readableDatabase.query("PRAGMA table_info(`playback_session_ranges`)").use { cursor ->
            val nameColumn = cursor.getColumnIndexOrThrow("name")
            while (cursor.moveToNext()) {
                rangesTableColumns += cursor.getString(nameColumn)
            }
        }
        assertEquals(listOf("sessionId", "startMs", "endMs"), rangesTableColumns)
    }
}
