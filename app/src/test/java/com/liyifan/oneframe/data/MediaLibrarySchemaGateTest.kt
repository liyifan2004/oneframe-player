/*
[INPUT]: 依赖 JUnit 4 与 java.io.File；读取 app/schemas 导出的 7.json、8.json、9.json、10.json、11.json、MediaItemEntity.kt、MediaItemDao.kt 与 MediaLibraryDatabase.kt
[OUTPUT]: 导出 MediaLibrarySchemaGateTest（校验 schema 12 版本与 identityHash 闭环、media_items 与 media_resume_states isWatchedCompleted 列且既有表保留；校验 schema 11 版本与 identityHash 闭环、playback_sessions 与 playback_session_ranges 建表列与 index_playback_sessions_mediaId 索引且既有表保留；校验 schema 10 版本与 identityHash 闭环、undo_log 表结构列与 expiresAt 索引且既有表保留；校验 schema 9 导出版本与 identityHash 闭环、四个 media_items 索引（含复合搜索排序索引 index_media_items_isHidden_addedAt_id）与无 FTS；校验 schema 8 历史基线含三个索引无 FTS；校验 schema 7 历史基线仍保留 FTS4 配置；校验数据库 version 12、MIGRATION_11_12 增加 isWatchedCompleted 列并按现有进度回填且不伪造会话、MIGRATION_10_11 仅新建会话两表与索引且不回填旧进度、MIGRATION_9_10 仅新建 undo_log 与索引、MIGRATION_8_9 新建复合索引、MIGRATION_7_8 删除触发器与虚拟表、MIGRATION_6_7 历史保留以及 FTS 实体与查询已移除）
[POS]: test/data 的纯 JVM 迁移与索引门禁。守护播放会话表、undo_log 建表与索引、media_items 索引与 FTS 撤回在实体、迁移与导出 schema 三处一致，防止 Room 版本、索引或历史基线漂移。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MediaLibrarySchemaGateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile

    private fun resolveAppDir(): File {
        val candidates = buildList {
            add(File(workingDir, "schemas"))
            add(File(workingDir, "app/schemas"))
            var cursor: File? = workingDir
            while (cursor != null) {
                add(File(cursor, "schemas"))
                add(File(cursor, "app/schemas"))
                cursor = cursor.parentFile
            }
        }.distinct()
        val schemaDir = candidates.firstOrNull { it.isDirectory } ?: throw AssertionError(
            "找不到 Room schema 目录。当前工作目录：${workingDir.absolutePath}",
        )
        return schemaDir.parentFile ?: throw AssertionError("无法解析 app 目录：${schemaDir.absolutePath}")
    }

    private val appDir: File get() = resolveAppDir()

    private val schemaDir: File
        get() = File(appDir, "schemas/com.liyifan.oneframe.data.MediaLibraryDatabase")

    private val schemaSeven: String
        get() = File(schemaDir, "7.json").readText()

    private val schemaEight: String
        get() = File(schemaDir, "8.json").readText()

    private val schemaNine: String
        get() = File(schemaDir, "9.json").readText()

    private val schemaTen: String
        get() = File(schemaDir, "10.json").readText()

    private val schemaEleven: String
        get() = File(schemaDir, "11.json").readText()

    private val schemaTwelve: String
        get() = File(schemaDir, "12.json").readText()

    private val entitySource: String
        get() = File(appDir, "src/main/java/com/liyifan/oneframe/data/MediaItemEntity.kt").readText()

    private val daoSource: String
        get() = File(appDir, "src/main/java/com/liyifan/oneframe/data/MediaItemDao.kt").readText()

    private val databaseSource: String
        get() = File(appDir, "src/main/java/com/liyifan/oneframe/data/MediaLibraryDatabase.kt").readText()

    private data class IndexExpectation(val name: String, val column: String)

    private val expectedIndices = listOf(
        IndexExpectation("index_last_played_at", "lastPlayedAt"),
        IndexExpectation("index_is_favorite", "isFavorite"),
        IndexExpectation("index_is_hidden", "isHidden"),
    )

    private val searchOrderIndex = IndexExpectation(
        "index_media_items_isHidden_addedAt_id",
        "isHidden`, `addedAt`, `id",
    )

    private val expectedFtsTriggers = listOf(
        "room_fts_content_sync_media_items_fts_BEFORE_UPDATE",
        "room_fts_content_sync_media_items_fts_BEFORE_DELETE",
        "room_fts_content_sync_media_items_fts_AFTER_UPDATE",
        "room_fts_content_sync_media_items_fts_AFTER_INSERT",
    )

    private fun assertIdentityHashClosed(schema: String, label: String) {
        val identityHash = Regex("\"identityHash\": \"([0-9a-f]{32})\"")
            .find(schema)?.groupValues?.get(1)
        assertNotNull("$label 缺少 identityHash", identityHash)
        assertTrue(
            "$label 的 room_master_table 未写入 identityHash",
            schema.contains(
                "INSERT OR REPLACE INTO room_master_table (id,identity_hash) " +
                    "VALUES(42, '$identityHash')",
            ),
        )
    }

    @Test
    fun schema_v12_adds_watched_completed_columns_and_keeps_existing_tables() {
        val schema = schemaTwelve
        assertTrue("schema 12 版本不是 12", schema.contains("\"version\": 12"))
        assertIdentityHashClosed(schema, "schema 12")
        val watchedColumnOccurrences = Regex("\"columnName\": \"isWatchedCompleted\"").findAll(schema).count()
        assertTrue(
            "schema 12 应在 media_items 与 media_resume_states 各包含 isWatchedCompleted 列",
            watchedColumnOccurrences >= 2,
        )
        listOf(
            "imported_folders",
            "media_items",
            "tags",
            "media_tags",
            "media_resume_states",
            "undo_log",
            "playback_sessions",
            "playback_session_ranges",
        ).forEach { tableName ->
            assertTrue("schema 12 缺少既有表 $tableName", schema.contains("\"tableName\": \"$tableName\""))
        }
    }

    @Test
    fun schema_v11_exports_playback_session_tables_index_and_keeps_existing_tables() {
        val schema = schemaEleven
        assertTrue("schema 11 版本不是 11", schema.contains("\"version\": 11"))
        assertIdentityHashClosed(schema, "schema 11")
        assertTrue("schema 11 缺少 playback_sessions 表", schema.contains("\"tableName\": \"playback_sessions\""))
        assertTrue("schema 11 缺少 playback_session_ranges 表", schema.contains("\"tableName\": \"playback_session_ranges\""))
        assertTrue(
            "schema 11 的 playback_sessions 建表 SQL 不符合预期",
            schema.contains(
                "CREATE TABLE IF NOT EXISTS `\${TABLE_NAME}` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`mediaId` INTEGER NOT NULL, `startedAt` INTEGER NOT NULL, `endedAt` INTEGER NOT NULL, " +
                    "`lastPositionMs` INTEGER NOT NULL, `completed` INTEGER NOT NULL, `source` TEXT NOT NULL)",
            ),
        )
        assertTrue(
            "schema 11 的 playback_session_ranges 建表 SQL 不符合预期",
            schema.contains(
                "CREATE TABLE IF NOT EXISTS `\${TABLE_NAME}` (`sessionId` INTEGER NOT NULL, " +
                    "`startMs` INTEGER NOT NULL, `endMs` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`sessionId`, `startMs`), " +
                    "FOREIGN KEY(`sessionId`) REFERENCES `playback_sessions`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE )",
            ),
        )
        assertTrue(
            "schema 11 缺少 index_playback_sessions_mediaId 索引",
            schema.contains("\"name\": \"index_playback_sessions_mediaId\""),
        )
        assertTrue(
            "schema 11 缺 index_playback_sessions_mediaId 建索引 SQL",
            schema.contains(
                "CREATE INDEX IF NOT EXISTS `index_playback_sessions_mediaId` " +
                    "ON `\${TABLE_NAME}` (`mediaId`)",
            ),
        )
        listOf(
            "imported_folders",
            "media_items",
            "tags",
            "media_tags",
            "media_resume_states",
            "undo_log",
        ).forEach { tableName ->
            assertTrue("schema 11 缺少既有表 $tableName", schema.contains("\"tableName\": \"$tableName\""))
        }
    }

    @Test
    fun schema_v10_exports_undo_log_table_index_and_keeps_existing_tables() {
        val schema = schemaTen
        assertTrue("schema 10 版本不是 10", schema.contains("\"version\": 10"))
        assertIdentityHashClosed(schema, "schema 10")
        assertTrue("schema 10 缺少 undo_log 表", schema.contains("\"tableName\": \"undo_log\""))
        assertTrue(
            "schema 10 的 undo_log 建表 SQL 不符合预期",
            schema.contains(
                "CREATE TABLE IF NOT EXISTS `\${TABLE_NAME}` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, `expiresAt` INTEGER NOT NULL, `action` TEXT NOT NULL, " +
                    "`summary` TEXT NOT NULL, `payloadJson` TEXT NOT NULL, `restored` INTEGER NOT NULL DEFAULT 0)",
            ),
        )
        assertTrue(
            "schema 10 缺少 undo_log 的 expiresAt 索引",
            schema.contains("\"name\": \"index_undo_log_expiresAt\""),
        )
        assertTrue(
            "schema 10 缺 expiresAt 索引建索引 SQL",
            schema.contains(
                "CREATE INDEX IF NOT EXISTS `index_undo_log_expiresAt` " +
                    "ON `\${TABLE_NAME}` (`expiresAt`)",
            ),
        )
        listOf(
            "\"columnNames\": [\n              \"expiresAt\"\n            ]",
            "\"restored\"",
        ).forEach { expected ->
            assertTrue("schema 10 undo_log 缺少 $expected", schema.contains(expected))
        }
        listOf(
            "imported_folders",
            "media_items",
            "tags",
            "media_tags",
            "media_resume_states",
        ).forEach { tableName ->
            assertTrue("schema 10 缺少既有表 $tableName", schema.contains("\"tableName\": \"$tableName\""))
        }
    }

    @Test
    fun schema_v9_exports_version_identity_hash_search_order_index_and_no_fts() {
        assertTrue("缺少历史 schema 6.json", File(schemaDir, "6.json").exists())
        assertTrue("缺少历史 schema 7.json", File(schemaDir, "7.json").exists())
        assertTrue("缺少历史 schema 8.json", File(schemaDir, "8.json").exists())
        val schema = schemaNine
        assertTrue("schema 9 版本不是 9", schema.contains("\"version\": 9"))
        assertIdentityHashClosed(schema, "schema 9")
        (expectedIndices + searchOrderIndex).forEach { expected ->
            assertTrue(
                "schema 9 缺少索引 ${expected.name}",
                schema.contains("\"name\": \"${expected.name}\""),
            )
            val createSql = "CREATE INDEX IF NOT EXISTS `${expected.name}` " +
                "ON `\${TABLE_NAME}` (`${expected.column}`)"
            assertTrue("schema 9 缺少 ${expected.name} 的建索引 SQL", schema.contains(createSql))
        }
        assertTrue(
            "schema 9 的复合索引列顺序应为 isHidden、addedAt、id",
            schema.contains(
                "\"columnNames\": [\n              \"isHidden\",\n              \"addedAt\",\n              \"id\"\n            ]",
            ),
        )
        assertFalse(
            "schema 9 不应包含 media_items_fts 虚拟表",
            schema.contains("media_items_fts"),
        )
        assertFalse(
            "schema 9 不应包含 FTS4 配置",
            schema.contains("\"ftsVersion\"") || schema.contains("\"contentTable\""),
        )
        expectedFtsTriggers.forEach { triggerName ->
            assertFalse("schema 9 不应包含同步触发器 $triggerName", schema.contains(triggerName))
        }
    }

    @Test
    fun schema_v8_remains_as_historical_baseline_without_fts() {
        val schema = schemaEight
        assertTrue("schema 8 版本不是 8", schema.contains("\"version\": 8"))
        assertIdentityHashClosed(schema, "schema 8")
        expectedIndices.forEach { expected ->
            assertTrue(
                "schema 8 缺少索引 ${expected.name}",
                schema.contains("\"name\": \"${expected.name}\""),
            )
            val createSql = "CREATE INDEX IF NOT EXISTS `${expected.name}` " +
                "ON `\${TABLE_NAME}` (`${expected.column}`)"
            assertTrue("schema 8 缺少 ${expected.name} 的建索引 SQL", schema.contains(createSql))
        }
        assertFalse(
            "schema 8 不应包含 media_items_fts 虚拟表",
            schema.contains("media_items_fts"),
        )
        assertFalse(
            "schema 8 不应包含 FTS4 配置",
            schema.contains("\"ftsVersion\"") || schema.contains("\"contentTable\""),
        )
        expectedFtsTriggers.forEach { triggerName ->
            assertFalse("schema 8 不应包含同步触发器 $triggerName", schema.contains(triggerName))
        }
    }

    @Test
    fun schema_v7_remains_as_historical_baseline_with_fts() {
        val schema = schemaSeven
        assertTrue("schema 7 版本不是 7", schema.contains("\"version\": 7"))
        assertIdentityHashClosed(schema, "schema 7")
        assertTrue(
            "schema 7 历史基线缺少 media_items_fts 虚拟表",
            schema.contains("\"tableName\": \"media_items_fts\""),
        )
        assertTrue(
            "schema 7 历史基线缺少 FTS4 建表 SQL",
            schema.contains(
                "CREATE VIRTUAL TABLE IF NOT EXISTS `\${TABLE_NAME}` USING FTS4(" +
                    "`title` TEXT NOT NULL, `fileName` TEXT NOT NULL, " +
                    "tokenize=unicode61, content=`media_items`)",
            ),
        )
        assertTrue(schema.contains("\"ftsVersion\": \"FTS4\""))
        expectedFtsTriggers.forEach { triggerName ->
            assertTrue("schema 7 历史基线缺少同步触发器 $triggerName", schema.contains(triggerName))
        }
    }

    @Test
    fun database_declares_version_11_and_media_item_schema_without_fts() {
        val entity = entitySource
        expectedIndices.forEach { expected ->
            assertTrue(
                "MediaItemEntity 缺少索引 ${expected.name}",
                entity.contains(
                    "Index(value = [\"${expected.column}\"], name = \"${expected.name}\")",
                ),
            )
        }
        assertTrue(
            "MediaItemEntity 缺少默认命名复合索引 (isHidden, addedAt, id)",
            entity.contains("Index(value = [\"isHidden\", \"addedAt\", \"id\"])"),
        )
        assertFalse(
            "MediaItemFtsEntity.kt 应已删除",
            File(appDir, "src/main/java/com/liyifan/oneframe/data/MediaItemFtsEntity.kt").exists(),
        )
        val dao = daoSource
        assertTrue("MediaItemDao 缺少单次多模式查询 searchByPatterns", dao.contains("searchByPatterns("))
        assertTrue("MediaItemDao 缺少只投影 id 的搜索查询 searchIdsByPatterns", dao.contains("searchIdsByPatterns("))
        assertFalse("MediaItemDao 不应残留 searchIdsByFts", dao.contains("searchIdsByFts"))
        assertFalse("MediaItemDao 不应再查询 media_items_fts", dao.contains("media_items_fts"))
        val database = databaseSource
        assertTrue("数据库版本未升到 12", database.contains("version = 12"))
        assertFalse(
            "MediaLibraryDatabase 不应再注册 MediaItemFtsEntity",
            database.contains("MediaItemFtsEntity"),
        )
    }

    @Test
    fun database_registers_existing_migrations_and_sql() {
        val database = databaseSource
        assertTrue("缺少 MIGRATION_7_8", database.contains("MIGRATION_7_8"))
        assertTrue("缺少 MIGRATION_8_9", database.contains("MIGRATION_8_9"))
        assertTrue(
            "addMigrations 未注册 MIGRATION_7_8",
            Regex("addMigrations\\([\\s\\S]*MIGRATION_7_8[\\s\\S]*\\)").containsMatchIn(database),
        )
        assertTrue(
            "addMigrations 未注册 MIGRATION_8_9",
            Regex("addMigrations\\([\\s\\S]*MIGRATION_8_9[\\s\\S]*\\)").containsMatchIn(database),
        )
        assertTrue(
            "MIGRATION_8_9 缺少复合搜索排序索引建索引语句",
            database.contains("CREATE INDEX IF NOT EXISTS `index_media_items_isHidden_addedAt_id`"),
        )
        assertTrue(
            "MIGRATION_8_9 复合索引未指向 (isHidden, addedAt, id)",
            database.contains("ON `media_items` (`isHidden`, `addedAt`, `id`)"),
        )
        expectedIndices.forEach { expected ->
            assertTrue(
                "MIGRATION_5_6 缺少 ${expected.name} 建索引语句",
                database.contains("CREATE INDEX IF NOT EXISTS `${expected.name}`"),
            )
            assertTrue(
                "MIGRATION_5_6 的 ${expected.name} 未指向 ${expected.column}",
                database.contains("ON `media_items` (`${expected.column}`)"),
            )
        }
        assertTrue(
            "MIGRATION_6_7 历史建 FTS 表语句应保留",
            database.contains("`media_items_fts` USING FTS4("),
        )
        assertTrue(
            "MIGRATION_7_8 缺少删除 media_items_fts 虚拟表语句",
            database.contains("DROP TABLE IF EXISTS `media_items_fts`"),
        )
        expectedFtsTriggers.forEach { triggerName ->
            assertTrue(
                "MIGRATION_7_8 缺少删除触发器 $triggerName 的语句",
                database.contains("DROP TRIGGER IF EXISTS `$triggerName`"),
            )
        }
    }

    @Test
    fun migration_9_10_creates_undo_log_without_touching_existing_tables() {
        val database = databaseSource
        assertTrue("缺少 MIGRATION_9_10", database.contains("MIGRATION_9_10"))
        assertTrue(
            "addMigrations 未注册 MIGRATION_9_10",
            Regex("addMigrations\\([\\s\\S]*MIGRATION_9_10[\\s\\S]*\\)").containsMatchIn(database),
        )
        assertTrue(
            "MIGRATION_9_10 缺少 undo_log 建表语句",
            database.contains("CREATE TABLE IF NOT EXISTS `undo_log`"),
        )
        assertTrue(
            "MIGRATION_9_10 缺少 restored 默认值 0",
            database.contains("`restored` INTEGER NOT NULL DEFAULT 0"),
        )
        assertTrue(
            "MIGRATION_9_10 缺少 expiresAt 索引",
            database.contains("CREATE INDEX IF NOT EXISTS `index_undo_log_expiresAt`"),
        )
        assertTrue(
            "MIGRATION_9_10 的 expiresAt 索引未指向 (expiresAt)",
            database.contains("ON `undo_log` (`expiresAt`)"),
        )
        val migrationBlock = database
            .substringAfter("val MIGRATION_9_10", "")
            .substringBefore("val MIGRATION_10_11", "")
        assertFalse("MIGRATION_9_10 不应修改既有表", migrationBlock.contains("ALTER TABLE"))
        assertFalse("MIGRATION_9_10 不应删除既有表", migrationBlock.contains("DROP "))
    }

    @Test
    fun migration_10_11_creates_playback_session_tables_without_backfilling_history() {
        val database = databaseSource
        assertTrue("缺少 MIGRATION_10_11", database.contains("MIGRATION_10_11"))
        assertTrue(
            "addMigrations 未注册 MIGRATION_10_11",
            Regex("addMigrations\\([\\s\\S]*MIGRATION_10_11[\\s\\S]*\\)").containsMatchIn(database),
        )
        assertTrue(
            "MIGRATION_10_11 缺少 playback_sessions 建表语句",
            database.contains("CREATE TABLE IF NOT EXISTS `playback_sessions`"),
        )
        assertTrue(
            "MIGRATION_10_11 缺少 playback_session_ranges 建表语句",
            database.contains("CREATE TABLE IF NOT EXISTS `playback_session_ranges`"),
        )
        assertTrue(
            "MIGRATION_10_11 缺少 index_playback_sessions_mediaId 索引",
            database.contains("CREATE INDEX IF NOT EXISTS `index_playback_sessions_mediaId`"),
        )
        assertTrue(
            "MIGRATION_10_11 索引未指向 (mediaId)",
            database.contains("ON `playback_sessions` (`mediaId`)"),
        )
        val migrationBlock = database
            .substringAfter("val MIGRATION_10_11", "")
            .substringBefore("val MIGRATION_11_12", "")
        assertFalse("MIGRATION_10_11 不应修改既有表", migrationBlock.contains("ALTER TABLE"))
        assertFalse("MIGRATION_10_11 不应回填旧进度伪造历史", migrationBlock.contains("INSERT"))
    }

    @Test
    fun migration_11_12_adds_watched_completed_columns_without_fabricating_sessions() {
        val database = databaseSource
        assertTrue("缺少 MIGRATION_11_12", database.contains("MIGRATION_11_12"))
        assertTrue(
            "addMigrations 未注册 MIGRATION_11_12",
            Regex("addMigrations\\([\\s\\S]*MIGRATION_11_12[\\s\\S]*\\)").containsMatchIn(database),
        )
        val migrationBlock = database
            .substringAfter("val MIGRATION_11_12", "")
            .substringBefore("fun create(", "")
        assertTrue(
            "MIGRATION_11_12 应为 media_items 增加 isWatchedCompleted 列",
            migrationBlock.contains("ALTER TABLE media_items ADD COLUMN isWatchedCompleted INTEGER NOT NULL DEFAULT 0"),
        )
        assertTrue(
            "MIGRATION_11_12 应为 media_resume_states 增加 isWatchedCompleted 列",
            migrationBlock.contains("ALTER TABLE media_resume_states ADD COLUMN isWatchedCompleted INTEGER NOT NULL DEFAULT 0"),
        )
        assertTrue("MIGRATION_11_12 应按既有片尾进度回填已看完", migrationBlock.contains("UPDATE media_items SET isWatchedCompleted = 1"))
        assertFalse("MIGRATION_11_12 不应伪造播放会话", migrationBlock.contains("playback_sessions"))
        assertFalse("MIGRATION_11_12 不应写入观看区间", migrationBlock.contains("playback_session_ranges"))
    }
}
