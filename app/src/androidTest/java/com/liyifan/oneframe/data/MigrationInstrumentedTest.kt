/*
[INPUT]: 依赖 android.database.sqlite.SQLiteDatabase、androidx.room.Room、androidx.test.core.app.ApplicationProvider；依赖 data（MediaLibraryDatabase、MIGRATION_1_2/2_3/3_4/4_5/5_6/6_7/7_8/8_9/9_10/10_11/11_12、MediaItemDao、MediaResumeStateDao）、data.undo.UndoLogEntity 与 domain.MediaType
[OUTPUT]: 导出 MigrationInstrumentedTest（v1 数据库经 1→12 全链迁移保留数据、默认标记、回填移除恢复账本且 8 之后无 FTS 表与触发器；v5 数据库经 5→12 迁移创建三项索引与复合搜索索引、保留行并验证子串搜索可用；v6 数据库经 6→7→8→9→10→11→12 链迁移删除 media_items_fts 虚拟表与四条同步触发器；v8 数据库经 8→12 迁移新建 index_media_items_isHidden_addedAt_id 并保留行与搜索能力；v9 数据库经 9→12 迁移新建 undo_log 表与 index_undo_log_expiresAt 索引并保留行；v10 数据库经 10→12 迁移新建 playback_sessions 与 playback_session_ranges 表及索引且不回填旧进度伪造历史；v11 数据库经 11→12 迁移新增 isWatchedCompleted 列、回填已看完规则并保留既有会话且不伪造新会话）
[POS]: androidTest 数据层的 Room 迁移链路测试。手工构造 v1、v5、v6、v8、v9、v10 与 v11 表结构与媒体数据，打开 Room v12 触发迁移并验证索引名称、索引列、undo_log 与播放会话表结构、isWatchedCompleted 列与回填规则、数据保留、子串搜索、不伪造历史与 FTS 表及触发器已清除。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.liyifan.oneframe.data.undo.UndoLogEntity
import com.liyifan.oneframe.domain.MediaSearchPolicy
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MigrationInstrumentedTest {
    private val databaseName = "oneframe-migration-test.db"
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

    private fun createVersionOneDatabase() {
        val file = context.getDatabasePath(databaseName)
        file.parentFile?.mkdirs()
        val sqlite = SQLiteDatabase.openOrCreateDatabase(file, null)
        sqlite.execSQL(
            "CREATE TABLE IF NOT EXISTS `imported_folders` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `sourcePath` TEXT NOT NULL, `importedAt` INTEGER NOT NULL)",
        )
        sqlite.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_imported_folders_sourcePath` " +
                "ON `imported_folders` (`sourcePath`)",
        )
        sqlite.execSQL(
            "CREATE TABLE IF NOT EXISTS `media_items` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`folderId` INTEGER NOT NULL, `uri` TEXT NOT NULL, `title` TEXT NOT NULL, " +
                "`fileName` TEXT NOT NULL, `mediaType` TEXT NOT NULL, " +
                "`durationMs` INTEGER NOT NULL, `sizeBytes` INTEGER NOT NULL, " +
                "`relativePath` TEXT NOT NULL, `parentPath` TEXT NOT NULL, " +
                "`addedAt` INTEGER NOT NULL, `positionMs` INTEGER NOT NULL, `lastPlayedAt` INTEGER, " +
                "FOREIGN KEY(`folderId`) REFERENCES `imported_folders`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        sqlite.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_media_items_uri` ON `media_items` (`uri`)",
        )
        sqlite.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_media_items_folderId_parentPath` " +
                "ON `media_items` (`folderId`, `parentPath`)",
        )
        sqlite.execSQL(
            "INSERT INTO imported_folders (id, name, sourcePath, importedAt) " +
                "VALUES (1, '测试文件夹', 'Movies/Test', 100)",
        )
        sqlite.execSQL(
            "INSERT INTO media_items (id, folderId, uri, title, fileName, mediaType, durationMs, " +
                "sizeBytes, relativePath, parentPath, addedAt, positionMs, lastPlayedAt) " +
                "VALUES (1, 1, 'content://test/1', '老视频', '老视频.mp4', 'VIDEO', 60000, 1024, " +
                "'老视频.mp4', '', 100, 1200, 200)",
        )
        sqlite.version = 1
        sqlite.close()
    }

    private fun createVersionFiveDatabase() {
        val file = context.getDatabasePath(databaseName)
        file.parentFile?.mkdirs()
        val sqlite = SQLiteDatabase.openOrCreateDatabase(file, null)
        sqlite.execSQL(
            "CREATE TABLE IF NOT EXISTS `imported_folders` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `sourcePath` TEXT NOT NULL, `importedAt` INTEGER NOT NULL)",
        )
        sqlite.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_imported_folders_sourcePath` " +
                "ON `imported_folders` (`sourcePath`)",
        )
        sqlite.execSQL(
            "CREATE TABLE IF NOT EXISTS `media_items` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`folderId` INTEGER NOT NULL, `uri` TEXT NOT NULL, `title` TEXT NOT NULL, " +
                "`fileName` TEXT NOT NULL, `mediaType` TEXT NOT NULL, " +
                "`durationMs` INTEGER NOT NULL, `sizeBytes` INTEGER NOT NULL, " +
                "`relativePath` TEXT NOT NULL, `parentPath` TEXT NOT NULL, " +
                "`addedAt` INTEGER NOT NULL, `positionMs` INTEGER NOT NULL, `lastPlayedAt` INTEGER, " +
                "`isFavorite` INTEGER NOT NULL DEFAULT 0, `isHidden` INTEGER NOT NULL DEFAULT 0, " +
                "FOREIGN KEY(`folderId`) REFERENCES `imported_folders`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        sqlite.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_media_items_uri` ON `media_items` (`uri`)",
        )
        sqlite.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_media_items_folderId_parentPath` " +
                "ON `media_items` (`folderId`, `parentPath`)",
        )
        sqlite.execSQL(
            "CREATE TABLE IF NOT EXISTS `tags` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)",
        )
        sqlite.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_tags_name` ON `tags` (`name`)",
        )
        sqlite.execSQL(
            "CREATE TABLE IF NOT EXISTS `media_tags` (" +
                "`mediaId` INTEGER NOT NULL, `tagId` INTEGER NOT NULL, " +
                "PRIMARY KEY(`mediaId`, `tagId`), " +
                "FOREIGN KEY(`mediaId`) REFERENCES `media_items`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE , " +
                "FOREIGN KEY(`tagId`) REFERENCES `tags`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        sqlite.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_media_tags_tagId` " +
                "ON `media_tags` (`tagId`)",
        )
        sqlite.execSQL(
            "CREATE TABLE IF NOT EXISTS `media_resume_states` (" +
                "`pathKey` TEXT NOT NULL, `positionMs` INTEGER NOT NULL, " +
                "`lastPlayedAt` INTEGER, `isFavorite` INTEGER NOT NULL, " +
                "`isHidden` INTEGER NOT NULL, `tagNames` TEXT NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`pathKey`))",
        )
        sqlite.execSQL(
            "INSERT INTO imported_folders (id, name, sourcePath, importedAt) " +
                "VALUES (1, '测试文件夹', 'Movies/Test', 100)",
        )
        sqlite.execSQL(
            "INSERT INTO media_items (id, folderId, uri, title, fileName, mediaType, durationMs, " +
                "sizeBytes, relativePath, parentPath, addedAt, positionMs, lastPlayedAt, " +
                "isFavorite, isHidden) " +
                "VALUES (1, 1, 'content://test/1', '老视频', '老视频.mp4', 'VIDEO', 60000, 1024, " +
                "'老视频.mp4', '', 100, 1200, 200, 1, 0)",
        )
        sqlite.execSQL(
            "INSERT INTO media_resume_states (pathKey, positionMs, lastPlayedAt, isFavorite, " +
                "isHidden, tagNames, updatedAt) " +
                "VALUES ('Movies/Test/老视频.mp4', 1200, 200, 1, 0, '', 200)",
        )
        sqlite.version = 5
        sqlite.close()
    }

    private fun createVersionSixDatabase() {
        createVersionFiveDatabase()
        val file = context.getDatabasePath(databaseName)
        val sqlite = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE)
        sqlite.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_last_played_at` ON `media_items` (`lastPlayedAt`)",
        )
        sqlite.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_is_favorite` ON `media_items` (`isFavorite`)",
        )
        sqlite.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_is_hidden` ON `media_items` (`isHidden`)",
        )
        sqlite.version = 6
        sqlite.close()
    }

    private fun createVersionEightDatabase() {
        createVersionSixDatabase()
        val file = context.getDatabasePath(databaseName)
        val sqlite = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE)
        sqlite.version = 8
        sqlite.close()
    }

    private fun createVersionNineDatabase() {
        createVersionEightDatabase()
        val file = context.getDatabasePath(databaseName)
        val sqlite = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE)
        sqlite.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_media_items_isHidden_addedAt_id` " +
                "ON `media_items` (`isHidden`, `addedAt`, `id`)",
        )
        sqlite.version = 9
        sqlite.close()
    }

    private fun createVersionTenDatabase() {
        createVersionNineDatabase()
        val file = context.getDatabasePath(databaseName)
        val sqlite = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE)
        sqlite.execSQL(
            "CREATE TABLE IF NOT EXISTS `undo_log` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, " +
                "`expiresAt` INTEGER NOT NULL, " +
                "`action` TEXT NOT NULL, " +
                "`summary` TEXT NOT NULL, " +
                "`payloadJson` TEXT NOT NULL, " +
                "`restored` INTEGER NOT NULL DEFAULT 0)",
        )
        sqlite.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_undo_log_expiresAt` ON `undo_log` (`expiresAt`)",
        )
        sqlite.version = 10
        sqlite.close()
    }

    private fun createVersionElevenDatabase() {
        createVersionTenDatabase()
        val file = context.getDatabasePath(databaseName)
        val sqlite = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE)
        sqlite.execSQL(
            "CREATE TABLE IF NOT EXISTS `playback_sessions` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`mediaId` INTEGER NOT NULL, `startedAt` INTEGER NOT NULL, `endedAt` INTEGER NOT NULL, " +
                "`lastPositionMs` INTEGER NOT NULL, `completed` INTEGER NOT NULL, `source` TEXT NOT NULL)",
        )
        sqlite.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_playback_sessions_mediaId` " +
                "ON `playback_sessions` (`mediaId`)",
        )
        sqlite.execSQL(
            "CREATE TABLE IF NOT EXISTS `playback_session_ranges` (" +
                "`sessionId` INTEGER NOT NULL, `startMs` INTEGER NOT NULL, `endMs` INTEGER NOT NULL, " +
                "PRIMARY KEY(`sessionId`, `startMs`), " +
                "FOREIGN KEY(`sessionId`) REFERENCES `playback_sessions`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        sqlite.execSQL(
            "INSERT INTO media_items (id, folderId, uri, title, fileName, mediaType, durationMs, " +
                "sizeBytes, relativePath, parentPath, addedAt, positionMs, lastPlayedAt, isFavorite, isHidden) " +
                "VALUES " +
                "(2, 1, 'content://test/2', '已到片尾', 'ended.mp4', 'VIDEO', 60000, 1024, 'ended.mp4', '', 100, 58000, 300, 0, 0), " +
                "(3, 1, 'content://test/3', '自然归零', 'natural.mp4', 'VIDEO', 60000, 1024, 'natural.mp4', '', 100, 0, 400, 0, 0), " +
                "(4, 1, 'content://test/4', '未观看', 'unwatched.mp4', 'VIDEO', 60000, 1024, 'unwatched.mp4', '', 100, 0, NULL, 0, 0)",
        )
        sqlite.execSQL(
            "INSERT INTO playback_sessions (id, mediaId, startedAt, endedAt, lastPositionMs, completed, source) " +
                "VALUES (1, 1, 100, 200, 1200, 0, 'MANUAL')",
        )
        sqlite.execSQL(
            "INSERT INTO playback_session_ranges (sessionId, startMs, endMs) VALUES (1, 0, 1200)",
        )
        sqlite.version = 11
        sqlite.close()
    }

    private fun indexNames(database: MediaLibraryDatabase, tableName: String): Set<String> {
        val names = mutableSetOf<String>()
        database.openHelper.readableDatabase.query(
            "SELECT name FROM sqlite_master WHERE type = 'index' AND tbl_name = ?",
            arrayOf(tableName),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                names += cursor.getString(0)
            }
        }
        return names
    }

    private fun indexColumns(database: MediaLibraryDatabase, indexName: String): List<String> {
        val columns = mutableListOf<String>()
        database.openHelper.readableDatabase.query("PRAGMA index_info(`$indexName`)").use { cursor ->
            val nameColumn = cursor.getColumnIndexOrThrow("name")
            while (cursor.moveToNext()) {
                columns += cursor.getString(nameColumn)
            }
        }
        return columns
    }

    private fun triggerNames(database: MediaLibraryDatabase): Set<String> {
        val names = mutableSetOf<String>()
        database.openHelper.readableDatabase.query(
            "SELECT name FROM sqlite_master WHERE type = 'trigger' AND tbl_name = ?",
            arrayOf("media_items"),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                names += cursor.getString(0)
            }
        }
        return names
    }

    private fun tableExists(database: MediaLibraryDatabase, tableName: String): Boolean {
        database.openHelper.readableDatabase.query(
            "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name = ?",
            arrayOf(tableName),
        ).use { cursor ->
            cursor.moveToFirst()
            return cursor.getInt(0) > 0
        }
    }

    private fun ftsTableExists(database: MediaLibraryDatabase): Boolean = tableExists(database, "media_items_fts")

    private fun tableColumns(database: MediaLibraryDatabase, tableName: String): List<String> {
        val columns = mutableListOf<String>()
        database.openHelper.readableDatabase.query("PRAGMA table_info(`$tableName`)").use { cursor ->
            val nameColumn = cursor.getColumnIndexOrThrow("name")
            while (cursor.moveToNext()) {
                columns += cursor.getString(nameColumn)
            }
        }
        return columns
    }

    private fun assertWatchedCompletedColumns(database: MediaLibraryDatabase) {
        assertTrue(
            "media_items 应包含 isWatchedCompleted 列",
            tableColumns(database, "media_items").contains("isWatchedCompleted"),
        )
        assertTrue(
            "media_resume_states 应包含 isWatchedCompleted 列",
            tableColumns(database, "media_resume_states").contains("isWatchedCompleted"),
        )
    }

    private val expectedTriggerNames = setOf(
        "room_fts_content_sync_media_items_fts_BEFORE_UPDATE",
        "room_fts_content_sync_media_items_fts_BEFORE_DELETE",
        "room_fts_content_sync_media_items_fts_AFTER_UPDATE",
        "room_fts_content_sync_media_items_fts_AFTER_INSERT",
    )

    private fun newMediaItem(id: Long = 0L, title: String, fileName: String) = MediaItemEntity(
        id = id,
        folderId = 1L,
        uri = "content://test/$fileName",
        title = title,
        fileName = fileName,
        mediaType = com.liyifan.oneframe.domain.MediaType.VIDEO,
        durationMs = 60_000L,
        sizeBytes = 1024L,
        relativePath = fileName,
        parentPath = "",
        addedAt = 300L,
    )

    private suspend fun MediaItemDao.searchSinglePattern(query: String): List<MediaItemEntity> = searchByPatterns(
        pattern1 = MediaSearchPolicy.buildLikePattern(query) ?: "%",
        pattern2 = "%",
        pattern3 = "%",
        pattern4 = "%",
        pattern5 = "%",
        pattern6 = "%",
        pattern7 = "%",
        pattern8 = "%",
    )

    private suspend fun MediaItemDao.searchSinglePatternIds(query: String): List<Long> = searchIdsByPatterns(
        pattern1 = MediaSearchPolicy.buildLikePattern(query) ?: "%",
        pattern2 = "%",
        pattern3 = "%",
        pattern4 = "%",
        pattern5 = "%",
        pattern6 = "%",
        pattern7 = "%",
        pattern8 = "%",
    )

    @Test
    fun migrating_from_v1_to_v12_preserves_rows_defaults_resume_state_and_has_no_fts() = runBlocking {
        createVersionOneDatabase()
        val opened = Room.databaseBuilder(context, MediaLibraryDatabase::class.java, databaseName)
            .addMigrations(
                MediaLibraryDatabase.MIGRATION_1_2,
                MediaLibraryDatabase.MIGRATION_2_3,
                MediaLibraryDatabase.MIGRATION_3_4,
                MediaLibraryDatabase.MIGRATION_4_5,
                MediaLibraryDatabase.MIGRATION_5_6,
                MediaLibraryDatabase.MIGRATION_6_7,
                MediaLibraryDatabase.MIGRATION_7_8,
                MediaLibraryDatabase.MIGRATION_8_9,
                MediaLibraryDatabase.MIGRATION_9_10,
                MediaLibraryDatabase.MIGRATION_10_11,
                MediaLibraryDatabase.MIGRATION_11_12,
            )
            .allowMainThreadQueries()
            .build()
        database = opened
        assertWatchedCompletedColumns(opened)
        val item = opened.mediaItemDao().getById(1L)
        assertEquals("老视频", item?.title)
        assertEquals(1200L, item?.positionMs)
        assertEquals(200L, item?.lastPlayedAt)
        assertFalse(item?.isFavorite ?: true)
        assertFalse(item?.isHidden ?: true)
        assertEquals(1, opened.importedFolderDao().getById(1L)?.let { 1 } ?: 0)
        val resume = opened.mediaResumeStateDao().getByPathKey("Movies/Test/老视频.mp4")
        assertEquals(1200L, resume?.positionMs)
        assertEquals(200L, resume?.lastPlayedAt)
        assertFalse(resume?.isFavorite ?: true)
        assertFalse(resume?.isHidden ?: true)
        val indices = indexNames(opened, "media_items")
        assertTrue(indices.contains("index_last_played_at"))
        assertTrue(indices.contains("index_is_favorite"))
        assertTrue(indices.contains("index_is_hidden"))
        assertTrue(indices.contains("index_media_items_isHidden_addedAt_id"))
        assertEquals(
            listOf("isHidden", "addedAt", "id"),
            indexColumns(opened, "index_media_items_isHidden_addedAt_id"),
        )
        assertFalse("v12 迁移后不应残留 media_items_fts", ftsTableExists(opened))
        assertTrue(
            "v12 迁移后不应残留 FTS 同步触发器",
            triggerNames(opened).none { it in expectedTriggerNames },
        )
        assertEquals(
            listOf(1L),
            opened.mediaItemDao().searchSinglePattern("老视").map { it.id },
        )
    }

    @Test
    fun migrating_from_v5_to_v12_creates_indices_preserves_rows_and_searches_substrings() = runBlocking {
        createVersionFiveDatabase()
        val opened = Room.databaseBuilder(context, MediaLibraryDatabase::class.java, databaseName)
            .addMigrations(
                MediaLibraryDatabase.MIGRATION_5_6,
                MediaLibraryDatabase.MIGRATION_6_7,
                MediaLibraryDatabase.MIGRATION_7_8,
                MediaLibraryDatabase.MIGRATION_8_9,
                MediaLibraryDatabase.MIGRATION_9_10,
                MediaLibraryDatabase.MIGRATION_10_11,
                MediaLibraryDatabase.MIGRATION_11_12,
            )
            .allowMainThreadQueries()
            .build()
        database = opened
        assertWatchedCompletedColumns(opened)
        val item = opened.mediaItemDao().getById(1L)
        assertEquals("老视频", item?.title)
        assertEquals(1200L, item?.positionMs)
        assertEquals(200L, item?.lastPlayedAt)
        assertTrue(item?.isFavorite ?: false)
        assertFalse(item?.isHidden ?: true)
        val indices = indexNames(opened, "media_items")
        assertTrue(indices.contains("index_last_played_at"))
        assertTrue(indices.contains("index_is_favorite"))
        assertTrue(indices.contains("index_is_hidden"))
        assertTrue(indices.contains("index_media_items_isHidden_addedAt_id"))
        assertEquals(listOf("lastPlayedAt"), indexColumns(opened, "index_last_played_at"))
        assertEquals(listOf("isFavorite"), indexColumns(opened, "index_is_favorite"))
        assertEquals(listOf("isHidden"), indexColumns(opened, "index_is_hidden"))
        assertEquals(
            listOf("isHidden", "addedAt", "id"),
            indexColumns(opened, "index_media_items_isHidden_addedAt_id"),
        )
        assertFalse("v12 迁移后不应残留 media_items_fts", ftsTableExists(opened))
        assertTrue(
            "v12 迁移后不应残留 FTS 同步触发器",
            triggerNames(opened).none { it in expectedTriggerNames },
        )
        val dao = opened.mediaItemDao()
        assertEquals(listOf(1L), dao.searchSinglePattern("老视").map { it.id })

        val insertedId = dao.insertAll(listOf(newMediaItem(title = "Gamma Clip", fileName = "movie.mp4"))).single()
        assertEquals(listOf(insertedId), dao.searchSinglePattern("amma").map { it.id })

        assertEquals(1, dao.updateTitle(insertedId, "Delta Clip"))
        assertEquals(emptyList<Long>(), dao.searchSinglePattern("gamma").map { it.id })
        assertEquals(listOf(insertedId), dao.searchSinglePattern("elta").map { it.id })

        assertEquals(1, dao.deleteByIds(listOf(insertedId)))
        assertEquals(emptyList<Long>(), dao.searchSinglePattern("delta").map { it.id })
    }

    @Test
    fun migrating_from_v6_via_v7_v8_v9_v10_v11_to_v12_drops_fts_table_and_triggers() = runBlocking {
        createVersionSixDatabase()
        val opened = Room.databaseBuilder(context, MediaLibraryDatabase::class.java, databaseName)
            .addMigrations(
                MediaLibraryDatabase.MIGRATION_6_7,
                MediaLibraryDatabase.MIGRATION_7_8,
                MediaLibraryDatabase.MIGRATION_8_9,
                MediaLibraryDatabase.MIGRATION_9_10,
                MediaLibraryDatabase.MIGRATION_10_11,
                MediaLibraryDatabase.MIGRATION_11_12,
            )
            .allowMainThreadQueries()
            .build()
        database = opened
        assertWatchedCompletedColumns(opened)
        val item = opened.mediaItemDao().getById(1L)
        assertEquals("老视频", item?.title)
        assertEquals(1200L, item?.positionMs)
        assertTrue(item?.isFavorite ?: false)
        val indices = indexNames(opened, "media_items")
        assertTrue(indices.contains("index_last_played_at"))
        assertTrue(indices.contains("index_is_favorite"))
        assertTrue(indices.contains("index_is_hidden"))
        assertTrue(indices.contains("index_media_items_isHidden_addedAt_id"))
        assertFalse("6→7→8→9→10→11→12 迁移后不应残留 media_items_fts", ftsTableExists(opened))
        assertTrue(
            "6→7→8→9→10→11→12 迁移后不应残留 FTS 同步触发器",
            triggerNames(opened).none { it in expectedTriggerNames },
        )
        assertEquals(
            listOf(1L),
            opened.mediaItemDao().searchSinglePattern("老视").map { it.id },
        )
    }

    @Test
    fun migrating_from_v8_to_v12_creates_search_order_index_preserves_rows_and_orders_ids() = runBlocking {
        createVersionEightDatabase()
        val opened = Room.databaseBuilder(context, MediaLibraryDatabase::class.java, databaseName)
            .addMigrations(
                MediaLibraryDatabase.MIGRATION_8_9,
                MediaLibraryDatabase.MIGRATION_9_10,
                MediaLibraryDatabase.MIGRATION_10_11,
                MediaLibraryDatabase.MIGRATION_11_12,
            )
            .allowMainThreadQueries()
            .build()
        database = opened
        assertWatchedCompletedColumns(opened)
        val item = opened.mediaItemDao().getById(1L)
        assertEquals("老视频", item?.title)
        assertEquals(1200L, item?.positionMs)
        assertEquals(200L, item?.lastPlayedAt)
        assertTrue(item?.isFavorite ?: false)
        assertFalse(item?.isHidden ?: true)
        val indices = indexNames(opened, "media_items")
        assertTrue(indices.contains("index_media_items_isHidden_addedAt_id"))
        assertEquals(
            listOf("isHidden", "addedAt", "id"),
            indexColumns(opened, "index_media_items_isHidden_addedAt_id"),
        )
        assertTrue(indices.contains("index_is_hidden"))
        assertFalse("v12 迁移后不应残留 media_items_fts", ftsTableExists(opened))
        assertTrue(
            "v12 迁移后不应残留 FTS 同步触发器",
            triggerNames(opened).none { it in expectedTriggerNames },
        )

        val dao = opened.mediaItemDao()
        assertEquals(listOf(1L), dao.searchSinglePattern("老视").map { it.id })
        val olderId = dao.insertAll(
            listOf(newMediaItem(title = "Alpha Older", fileName = "alpha_old.mp4").copy(addedAt = 100L)),
        ).single()
        val newerId = dao.insertAll(
            listOf(newMediaItem(title = "Alpha Newer", fileName = "alpha_new.mp4").copy(addedAt = 600L)),
        ).single()
        assertEquals(
            listOf(newerId, olderId, 1L),
            dao.searchSinglePatternIds("."),
        )
        assertEquals(
            listOf(newerId, olderId, 1L),
            dao.searchSinglePattern(".").map { it.id },
        )
    }

    @Test
    fun migrating_from_v9_to_v12_creates_undo_log_table_and_index_preserves_rows() = runBlocking {
        createVersionNineDatabase()
        val opened = Room.databaseBuilder(context, MediaLibraryDatabase::class.java, databaseName)
            .addMigrations(
                MediaLibraryDatabase.MIGRATION_9_10,
                MediaLibraryDatabase.MIGRATION_10_11,
                MediaLibraryDatabase.MIGRATION_11_12,
            )
            .allowMainThreadQueries()
            .build()
        database = opened
        assertWatchedCompletedColumns(opened)
        val item = opened.mediaItemDao().getById(1L)
        assertEquals("老视频", item?.title)
        assertEquals(1200L, item?.positionMs)
        assertEquals(200L, item?.lastPlayedAt)
        assertTrue("v9→v12 迁移后应创建 undo_log 表", tableExists(opened, "undo_log"))
        assertTrue(
            "v9→v12 迁移后应创建 index_undo_log_expiresAt 索引",
            indexNames(opened, "undo_log").contains("index_undo_log_expiresAt"),
        )
        assertEquals(
            listOf("expiresAt"),
            indexColumns(opened, "index_undo_log_expiresAt"),
        )
        assertEquals(
            listOf("id", "createdAt", "expiresAt", "action", "summary", "payloadJson", "restored"),
            tableColumns(opened, "undo_log"),
        )
        val logId = opened.undoLogDao().insert(
            UndoLogEntity(
                createdAt = 1_000L,
                expiresAt = 2_000L,
                action = "remove_media",
                summary = "已移除 1 项",
                payloadJson = """{"operations":[]}""",
            ),
        )
        val saved = opened.undoLogDao().getById(logId)
        assertEquals("已移除 1 项", saved?.summary)
        assertEquals(false, saved?.restored)
    }

    @Test
    fun migrating_from_v10_to_v12_creates_playback_session_tables_without_fabricating_history() = runBlocking {
        createVersionTenDatabase()
        val opened = Room.databaseBuilder(context, MediaLibraryDatabase::class.java, databaseName)
            .addMigrations(
                MediaLibraryDatabase.MIGRATION_10_11,
                MediaLibraryDatabase.MIGRATION_11_12,
            )
            .allowMainThreadQueries()
            .build()
        database = opened
        assertWatchedCompletedColumns(opened)
        val item = opened.mediaItemDao().getById(1L)
        assertEquals("老视频", item?.title)
        assertEquals(1200L, item?.positionMs)
        assertEquals(200L, item?.lastPlayedAt)
        assertTrue("v10→v12 迁移后应创建 playback_sessions 表", tableExists(opened, "playback_sessions"))
        assertTrue("v10→v12 迁移后应创建 playback_session_ranges 表", tableExists(opened, "playback_session_ranges"))
        assertTrue(
            "v10→v12 迁移后应创建 index_playback_sessions_mediaId 索引",
            indexNames(opened, "playback_sessions").contains("index_playback_sessions_mediaId"),
        )
        assertEquals(
            listOf("mediaId"),
            indexColumns(opened, "index_playback_sessions_mediaId"),
        )
        assertEquals(
            listOf("id", "mediaId", "startedAt", "endedAt", "lastPositionMs", "completed", "source"),
            tableColumns(opened, "playback_sessions"),
        )
        assertEquals(
            listOf("sessionId", "startMs", "endMs"),
            tableColumns(opened, "playback_session_ranges"),
        )
        assertTrue(
            "迁移不得从旧进度伪造播放会话",
            opened.playbackSessionDao().getSessionsForMedia(1L).isEmpty(),
        )
    }

    @Test
    fun migrating_from_v11_to_v12_adds_watched_completed_columns_backfills_and_keeps_sessions() = runBlocking {
        createVersionElevenDatabase()
        val opened = Room.databaseBuilder(context, MediaLibraryDatabase::class.java, databaseName)
            .addMigrations(MediaLibraryDatabase.MIGRATION_11_12)
            .allowMainThreadQueries()
            .build()
        database = opened

        assertTrue(
            "v11→v12 后 media_items 应包含 isWatchedCompleted 列",
            tableColumns(opened, "media_items").contains("isWatchedCompleted"),
        )
        assertTrue(
            "v11→v12 后 media_resume_states 应包含 isWatchedCompleted 列",
            tableColumns(opened, "media_resume_states").contains("isWatchedCompleted"),
        )
        assertEquals("未到片尾且无播放时间条目迁移后保持未看完", false, opened.mediaItemDao().getById(1L)?.isWatchedCompleted)
        assertEquals("片尾 3 秒内条目迁移后回填已看完", true, opened.mediaItemDao().getById(2L)?.isWatchedCompleted)
        assertEquals("自然播完归零条目迁移后回填已看完", true, opened.mediaItemDao().getById(3L)?.isWatchedCompleted)
        assertEquals("零进度且无播放时间条目不回填", false, opened.mediaItemDao().getById(4L)?.isWatchedCompleted)
        assertEquals(
            "恢复账本旧记录默认未看完",
            false,
            opened.mediaResumeStateDao().getByPathKey("Movies/Test/老视频.mp4")?.isWatchedCompleted,
        )
        assertEquals("v11 既有会话迁移后保留", 1, opened.playbackSessionDao().getSessionsForMedia(1L).size)
        assertTrue("迁移不得为未播放条目伪造会话", opened.playbackSessionDao().getSessionsForMedia(2L).isEmpty())
        assertTrue("迁移不得为自然归零条目伪造会话", opened.playbackSessionDao().getSessionsForMedia(3L).isEmpty())
        val rangeCount = opened.openHelper.readableDatabase.query("SELECT COUNT(*) FROM playback_session_ranges").use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }
        assertEquals("迁移不得伪造新的观看区间", 1, rangeCount)
    }
}
