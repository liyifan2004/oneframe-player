/*
[INPUT]: 依赖 androidx.room RoomDatabase、TypeConverter；依赖同包的 ImportedFolderEntity、MediaItemEntity、TagEntity、MediaTagCrossRef、MediaResumeStateEntity、PlaybackSessionEntity、PlaybackSessionRangeEntity、undo.UndoLogEntity 与六个业务 DAO 与 domain.MediaType
[OUTPUT]: 导出 MediaLibraryDatabase（单例 Room 数据库，暴露 importedFolderDao、mediaItemDao、tagDao、mediaResumeStateDao、undoLogDao、playbackSessionDao 与 playbackSessionArchiveDao）与 MediaTypeConverter
[POS]: data 层的持久化入口，数据库名 local_media_library.db，当前 version 12，包含 imported_folders、media_items、tags、media_tags、media_resume_states、undo_log、playback_sessions 与 playback_session_ranges 八张表；MIGRATION_1_2 为 media_items 增加 isFavorite 列，MIGRATION_2_3 新建 tags 与 media_tags 表及其索引，MIGRATION_3_4 为 media_items 增加 isHidden 列，MIGRATION_4_5 新建 media_resume_states 移除快照账本并从现有条目回填，MIGRATION_5_6 为 media_items 新建 index_last_played_at、index_is_favorite 与 index_is_hidden 索引，MIGRATION_6_7 新建 media_items_fts 虚拟表与四条内容同步触发器并重建既有索引，MIGRATION_7_8 删除该四条触发器与 media_items_fts 虚拟表，MIGRATION_8_9 为 media_items 新建复合索引 index_media_items_isHidden_addedAt_id 服务可见搜索排序，MIGRATION_9_10 新建 undo_log 表与 index_undo_log_expiresAt 索引且不改既有表，MIGRATION_10_11 新建 playback_sessions 表与 index_playback_sessions_mediaId 索引及 playback_session_ranges 表且不回填旧进度不伪造历史，MIGRATION_11_12 为 media_items 与 media_resume_states 增加 isWatchedCompleted 列并按现有片尾进度/自然播完归零回填已看完条目且不伪造会话记录。由 AppContainer 持有唯一实例。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.liyifan.oneframe.data.undo.UndoLogDao
import com.liyifan.oneframe.data.undo.UndoLogEntity
import com.liyifan.oneframe.domain.MediaType

@Database(
    entities = [
        ImportedFolderEntity::class,
        MediaItemEntity::class,
        TagEntity::class,
        MediaTagCrossRef::class,
        MediaResumeStateEntity::class,
        UndoLogEntity::class,
        PlaybackSessionEntity::class,
        PlaybackSessionRangeEntity::class,
    ],
    version = 12,
    exportSchema = true,
)
@TypeConverters(MediaTypeConverter::class)
abstract class MediaLibraryDatabase : RoomDatabase() {
    abstract fun importedFolderDao(): ImportedFolderDao

    abstract fun mediaItemDao(): MediaItemDao

    abstract fun tagDao(): TagDao

    abstract fun mediaResumeStateDao(): MediaResumeStateDao

    abstract fun undoLogDao(): UndoLogDao

    abstract fun playbackSessionDao(): PlaybackSessionDao

    abstract fun playbackSessionArchiveDao(): PlaybackSessionArchiveDao

    companion object {
        private const val DATABASE_NAME = "local_media_library.db"
        private const val UNDO_LOG_SCHEMA_VERSION = 10
        private const val PLAYBACK_SESSION_SCHEMA_VERSION = 11
        private const val WATCHED_COMPLETED_SCHEMA_VERSION = 12

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE media_items ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0",
                )
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `tags` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)",
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_tags_name` ON `tags` (`name`)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `media_tags` (" +
                        "`mediaId` INTEGER NOT NULL, " +
                        "`tagId` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`mediaId`, `tagId`), " +
                        "FOREIGN KEY(`mediaId`) REFERENCES `media_items`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE , " +
                        "FOREIGN KEY(`tagId`) REFERENCES `tags`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_media_tags_tagId` " +
                        "ON `media_tags` (`tagId`)",
                )
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE media_items ADD COLUMN isHidden INTEGER NOT NULL DEFAULT 0",
                )
            }
        }

        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `media_resume_states` (" +
                        "`pathKey` TEXT NOT NULL, " +
                        "`positionMs` INTEGER NOT NULL, " +
                        "`lastPlayedAt` INTEGER, " +
                        "`isFavorite` INTEGER NOT NULL, " +
                        "`isHidden` INTEGER NOT NULL, " +
                        "`tagNames` TEXT NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`pathKey`))",
                )
                db.execSQL(
                    "INSERT OR REPLACE INTO `media_resume_states` " +
                        "(`pathKey`, `positionMs`, `lastPlayedAt`, `isFavorite`, `isHidden`, `tagNames`, `updatedAt`) " +
                        "SELECT CASE WHEN f.`sourcePath` = '' THEN m.`relativePath` " +
                        "ELSE f.`sourcePath` || '/' || m.`relativePath` END, " +
                        "m.`positionMs`, m.`lastPlayedAt`, m.`isFavorite`, m.`isHidden`, '', " +
                        "COALESCE(m.`lastPlayedAt`, m.`addedAt`) " +
                        "FROM `media_items` m INNER JOIN `imported_folders` f ON f.`id` = m.`folderId`",
                )
            }
        }

        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_last_played_at` " +
                        "ON `media_items` (`lastPlayedAt`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_is_favorite` " +
                        "ON `media_items` (`isFavorite`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_is_hidden` " +
                        "ON `media_items` (`isHidden`)",
                )
            }
        }

        val MIGRATION_6_7: Migration = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE VIRTUAL TABLE IF NOT EXISTS `media_items_fts` USING FTS4(" +
                        "`title` TEXT NOT NULL, `fileName` TEXT NOT NULL, " +
                        "tokenize=unicode61, content=`media_items`)",
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_media_items_fts_BEFORE_UPDATE " +
                        "BEFORE UPDATE ON `media_items` BEGIN DELETE FROM `media_items_fts` " +
                        "WHERE `docid`=OLD.`rowid`; END",
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_media_items_fts_BEFORE_DELETE " +
                        "BEFORE DELETE ON `media_items` BEGIN DELETE FROM `media_items_fts` " +
                        "WHERE `docid`=OLD.`rowid`; END",
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_media_items_fts_AFTER_UPDATE " +
                        "AFTER UPDATE ON `media_items` BEGIN INSERT INTO `media_items_fts`(" +
                        "`docid`, `title`, `fileName`) VALUES (NEW.`rowid`, NEW.`title`, NEW.`fileName`); END",
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_media_items_fts_AFTER_INSERT " +
                        "AFTER INSERT ON `media_items` BEGIN INSERT INTO `media_items_fts`(" +
                        "`docid`, `title`, `fileName`) VALUES (NEW.`rowid`, NEW.`title`, NEW.`fileName`); END",
                )
                db.execSQL(
                    "INSERT INTO `media_items_fts`(`media_items_fts`) VALUES('rebuild')",
                )
            }
        }

        val MIGRATION_7_8: Migration = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "DROP TRIGGER IF EXISTS `room_fts_content_sync_media_items_fts_BEFORE_UPDATE`",
                )
                db.execSQL(
                    "DROP TRIGGER IF EXISTS `room_fts_content_sync_media_items_fts_BEFORE_DELETE`",
                )
                db.execSQL(
                    "DROP TRIGGER IF EXISTS `room_fts_content_sync_media_items_fts_AFTER_UPDATE`",
                )
                db.execSQL(
                    "DROP TRIGGER IF EXISTS `room_fts_content_sync_media_items_fts_AFTER_INSERT`",
                )
                db.execSQL(
                    "DROP TABLE IF EXISTS `media_items_fts`",
                )
            }
        }

        val MIGRATION_8_9: Migration = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_media_items_isHidden_addedAt_id` " +
                        "ON `media_items` (`isHidden`, `addedAt`, `id`)",
                )
            }
        }

        val MIGRATION_9_10: Migration = object : Migration(9, UNDO_LOG_SCHEMA_VERSION) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `undo_log` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "`expiresAt` INTEGER NOT NULL, " +
                        "`action` TEXT NOT NULL, " +
                        "`summary` TEXT NOT NULL, " +
                        "`payloadJson` TEXT NOT NULL, " +
                        "`restored` INTEGER NOT NULL DEFAULT 0)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_undo_log_expiresAt` " +
                        "ON `undo_log` (`expiresAt`)",
                )
            }
        }

        val MIGRATION_10_11: Migration = object : Migration(UNDO_LOG_SCHEMA_VERSION, PLAYBACK_SESSION_SCHEMA_VERSION) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `playback_sessions` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`mediaId` INTEGER NOT NULL, " +
                        "`startedAt` INTEGER NOT NULL, " +
                        "`endedAt` INTEGER NOT NULL, " +
                        "`lastPositionMs` INTEGER NOT NULL, " +
                        "`completed` INTEGER NOT NULL, " +
                        "`source` TEXT NOT NULL)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_playback_sessions_mediaId` " +
                        "ON `playback_sessions` (`mediaId`)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `playback_session_ranges` (" +
                        "`sessionId` INTEGER NOT NULL, " +
                        "`startMs` INTEGER NOT NULL, " +
                        "`endMs` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`sessionId`, `startMs`), " +
                        "FOREIGN KEY(`sessionId`) REFERENCES `playback_sessions`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
            }
        }

        val MIGRATION_11_12: Migration = object : Migration(PLAYBACK_SESSION_SCHEMA_VERSION, WATCHED_COMPLETED_SCHEMA_VERSION) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE media_items ADD COLUMN isWatchedCompleted INTEGER NOT NULL DEFAULT 0",
                )
                db.execSQL(
                    "ALTER TABLE media_resume_states ADD COLUMN isWatchedCompleted INTEGER NOT NULL DEFAULT 0",
                )
                db.execSQL(
                    "UPDATE media_items SET isWatchedCompleted = 1 " +
                        "WHERE durationMs > 0 AND (" +
                        "(positionMs > 0 AND positionMs >= durationMs - 3000) OR " +
                        "(positionMs = 0 AND lastPlayedAt > 0))",
                )
            }
        }

        fun create(context: Context): MediaLibraryDatabase = Room.databaseBuilder(
            context.applicationContext,
            MediaLibraryDatabase::class.java,
            DATABASE_NAME,
        ).addMigrations(
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5,
            MIGRATION_5_6,
            MIGRATION_6_7,
            MIGRATION_7_8,
            MIGRATION_8_9,
            MIGRATION_9_10,
            MIGRATION_10_11,
            MIGRATION_11_12,
        ).build()
    }
}

class MediaTypeConverter {
    @TypeConverter
    fun fromMediaType(mediaType: MediaType): String = mediaType.name

    @TypeConverter
    fun toMediaType(value: String): MediaType = MediaType.valueOf(value)
}
