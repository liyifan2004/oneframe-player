/*
[INPUT]: 依赖 androidx.room.withTransaction、androidx.sqlite.db（SimpleSQLiteQuery、SupportSQLiteDatabase、SupportSQLiteStatement）、android.database（Cursor、sqlite.SQLiteException）、kotlinx.coroutines（CancellationException、Flow、MutableSharedFlow、BufferOverflow）、util.AppLog 与同包的 MediaLibraryDatabase、UndoLogDao、UndoModels 类型
[OUTPUT]: 导出 UndoRepository（offers、perform、undo、pendingRecovery、cleanupExpired 与 UNDO_TTL_MILLIS）与 UndoScope（captureDeleted、captureUpdated、noteInserted）
[POS]: data/undo 的持久化撤销基础设施入口。perform 在单个 Room 事务内完成前像捕获、业务修改与撤销日志写入；undo 在单个事务内先删除新增主键行，再按 imported_folders、tags、media_items、media_tags、media_resume_states 顺序用 INSERT OR REPLACE 或 UPDATE 回写前像并标记 restored；captureDeleted 参数化 WHERE 子句，全部表名与列名经枚举与数据库 PRAGMA 白名单校验。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data.undo

import android.database.Cursor
import android.database.sqlite.SQLiteException
import androidx.room.withTransaction
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteStatement
import com.liyifan.oneframe.data.MediaLibraryDatabase
import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** 在一次 perform 事务内收集行级前像与新增主键的捕获作用域。 */
class UndoScope internal constructor(
    private val database: MediaLibraryDatabase,
) {
    private val operations = mutableListOf<UndoRowOperation>()

    /** 捕获满足 whereSql 条件的整行前像，args 全部绑定为参数，不拼接用户数据。 */
    suspend fun captureDeleted(table: UndoTable, whereSql: String, args: List<Any?> = emptyList()) {
        val sql = buildSelectSql(table, whereSql)
        database.openHelper.writableDatabase.query(SimpleSQLiteQuery(sql, normalizeArguments(args))).use { cursor ->
            while (cursor.moveToNext()) {
                operations += UndoRowOperation(
                    table = table,
                    operation = UndoOperation.DELETE,
                    primaryKeyColumn = table.defaultPrimaryKeyColumn,
                    values = readRow(cursor),
                )
            }
        }
    }

    /** 按主键列表捕获修改前整行前像，供撤销时 UPDATE 回写。 */
    suspend fun captureUpdated(
        table: UndoTable,
        primaryKeys: List<Long>,
        primaryKeyColumn: String = "id",
    ) {
        if (primaryKeys.isEmpty()) return
        UndoIdentifier.requireValid(primaryKeyColumn)
        val db = database.openHelper.writableDatabase
        requireColumnExists(db, table, primaryKeyColumn)
        primaryKeys.distinct().chunked(UPDATE_QUERY_CHUNK_SIZE).forEach { chunk ->
            captureUpdatedChunk(db, table, primaryKeyColumn, chunk)
        }
    }

    /** 记录本次操作新增且自增生成的主键，撤销时先按主键删除该行。 */
    fun noteInserted(table: UndoTable, primaryKey: Long, primaryKeyColumn: String = "id") {
        UndoIdentifier.requireValid(primaryKeyColumn)
        operations += UndoRowOperation(
            table = table,
            operation = UndoOperation.INSERT,
            primaryKeyColumn = primaryKeyColumn,
            values = linkedMapOf(primaryKeyColumn to UndoValue.LongValue(primaryKey)),
        )
    }

    internal fun operations(): List<UndoRowOperation> = operations.toList()

    private fun captureUpdatedChunk(
        db: SupportSQLiteDatabase,
        table: UndoTable,
        primaryKeyColumn: String,
        chunk: List<Long>,
    ) {
        val placeholders = chunk.joinToString(", ") { "?" }
        val sql = "SELECT * FROM `${table.tableName}` WHERE `$primaryKeyColumn` IN ($placeholders)"
        db.query(SimpleSQLiteQuery(sql, chunk.toTypedArray())).use { cursor ->
            while (cursor.moveToNext()) {
                operations += UndoRowOperation(
                    table = table,
                    operation = UndoOperation.UPDATE,
                    primaryKeyColumn = primaryKeyColumn,
                    values = readRow(cursor),
                )
            }
        }
    }

    private fun buildSelectSql(table: UndoTable, whereSql: String): String {
        val condition = whereSql.trim()
        val base = "SELECT * FROM `${table.tableName}`"
        return if (condition.isEmpty()) base else "$base WHERE $condition"
    }

    private fun normalizeArguments(args: List<Any?>): Array<Any?> = args.map { argument ->
        when (argument) {
            null -> null
            is Long, is Double, is String, is ByteArray -> argument
            is Int -> argument.toLong()
            is Short -> argument.toLong()
            is Byte -> argument.toLong()
            is Float -> argument.toDouble()
            is Boolean -> if (argument) 1L else 0L
            else -> require(false) { "不支持的 SQL 参数类型：${argument::class.simpleName}" }
        }
    }.toTypedArray()

    private fun readRow(cursor: Cursor): Map<String, UndoValue> {
        val row = LinkedHashMap<String, UndoValue>()
        val names = cursor.columnNames
        for (index in names.indices) {
            row[names[index]] = readColumnValue(cursor, index)
        }
        return row
    }

    private fun readColumnValue(cursor: Cursor, index: Int): UndoValue = when (cursor.getType(index)) {
        Cursor.FIELD_TYPE_NULL -> UndoValue.Null
        Cursor.FIELD_TYPE_INTEGER -> UndoValue.LongValue(cursor.getLong(index))
        Cursor.FIELD_TYPE_FLOAT -> UndoValue.RealValue(cursor.getDouble(index))
        Cursor.FIELD_TYPE_STRING -> UndoValue.TextValue(cursor.getString(index) ?: "")
        Cursor.FIELD_TYPE_BLOB -> UndoValue.BlobValue(cursor.getBlob(index) ?: ByteArray(0))
        else -> UndoValue.TextValue(cursor.getString(index) ?: "")
    }

    private fun requireColumnExists(db: SupportSQLiteDatabase, table: UndoTable, column: String) {
        require(column in loadTableColumns(db, table)) {
            "列不存在：${table.tableName}.$column"
        }
    }

    private companion object {
        const val UPDATE_QUERY_CHUNK_SIZE = 500
    }
}

/** 持久化撤销日志仓库；一旦在各页面接入，perform 与 undo 均保证单事务原子性。 */
class UndoRepository(
    private val database: MediaLibraryDatabase,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val undoLogDao: UndoLogDao = database.undoLogDao()

    private val pendingOffers = MutableSharedFlow<UndoOffer>(
        extraBufferCapacity = OFFER_BUFFER_CAPACITY,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /** 每次成功记录一条撤销日志后发出对应提示。 */
    val offers: Flow<UndoOffer> = pendingOffers.asSharedFlow()

    /**
     * 在单个数据库事务中执行捕获前像、业务修改与撤销日志写入；
     * block 抛错或写日志失败时整体回滚并向上抛出原异常。
     */
    suspend fun <T> perform(summary: String, action: String, block: suspend UndoScope.() -> T): T {
        val (result, offer) = database.withTransaction {
            val scope = UndoScope(database)
            val value = scope.block()
            val createdAt = now()
            val payload = UndoPayload(scope.operations())
            val id = undoLogDao.insert(
                UndoLogEntity(
                    createdAt = createdAt,
                    expiresAt = createdAt + UNDO_TTL_MILLIS,
                    action = action,
                    summary = summary,
                    payloadJson = UndoPayloadCodec.encode(payload),
                ),
            )
            value to UndoOffer(id = id, summary = summary)
        }
        pendingOffers.emit(offer)
        return result
    }

    /** 在单个事务中恢复指定撤销日志；重复撤销返回 AlreadyRestored，过期返回 Expired。 */
    suspend fun undo(id: Long): UndoResult {
        val result = try {
            restoreInTransaction(id)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: UndoPayloadFormatException) {
            failUndo(id, error)
        } catch (error: SQLiteException) {
            failUndo(id, error)
        } catch (error: IllegalArgumentException) {
            failUndo(id, error)
        }
        if (result == UndoResult.Restored) {
            database.invalidationTracker.refreshVersionsAsync()
        }
        return result
    }

    /** 最近一条未恢复且未过期的撤销记录，供进程重启后提示恢复。 */
    suspend fun pendingRecovery(): UndoOffer? = try {
        undoLogDao.getLatestPending(now())?.let { UndoOffer(id = it.id, summary = it.summary) }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: SQLiteException) {
        AppLog.failure(TAG, "读取待恢复撤销失败", error)
        null
    }

    /** 删除全部已过期撤销日志，供应用启动后台执行。 */
    suspend fun cleanupExpired() {
        try {
            val removed = undoLogDao.deleteExpired(now())
            if (removed > 0) AppLog.d(TAG, "清理过期撤销日志 $removed 条")
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: SQLiteException) {
            AppLog.failure(TAG, "清理过期撤销日志失败", error)
        }
    }

    private suspend fun restoreInTransaction(id: Long): UndoResult = database.withTransaction {
        val log = undoLogDao.getById(id) ?: return@withTransaction UndoResult.NotFound
        if (log.restored) return@withTransaction UndoResult.AlreadyRestored
        if (log.expiresAt <= now()) return@withTransaction UndoResult.Expired
        val payload = UndoPayloadCodec.decode(log.payloadJson)
        UndoRestoreSql(database.openHelper.writableDatabase).restore(payload)
        undoLogDao.markRestored(id)
        UndoResult.Restored
    }

    private fun failUndo(id: Long, error: Exception): UndoResult.Failed {
        AppLog.failure(TAG, "撤销操作失败 id=$id", error)
        return UndoResult.Failed(error.message ?: DEFAULT_FAILURE_REASON)
    }

    companion object {
        /** 撤销日志有效期：24 小时。 */
        const val UNDO_TTL_MILLIS: Long = 24L * 60L * 60L * 1000L

        private const val TAG = "UndoRepository"
        private const val OFFER_BUFFER_CAPACITY = 1
        private const val DEFAULT_FAILURE_REASON = "撤销失败"
    }
}

/** 撤销恢复的 SQL 执行器：校验列名后按外键顺序回写前像，避免 REPLACE 级联误删子表。 */
private class UndoRestoreSql(
    private val db: SupportSQLiteDatabase,
) {
    private val columnsByTable = HashMap<UndoTable, Set<String>>()

    fun restore(payload: UndoPayload) {
        val inserted = payload.operations.filter { it.operation == UndoOperation.INSERT }
        inserted.sortedBy { orderedIndex(DELETE_ORDER, it.table) }.forEach(::deleteInsertedRow)
        val snapshots = payload.operations.filter { it.operation != UndoOperation.INSERT }
        snapshots.sortedBy { orderedIndex(RESTORE_ORDER, it.table) }.forEach(::restoreSnapshot)
    }

    private fun restoreSnapshot(operation: UndoRowOperation) {
        validateOperation(operation)
        if (operation.operation == UndoOperation.DELETE) {
            insertRow(operation.table, operation.values)
        } else {
            updateOrInsertRow(operation)
        }
    }

    private fun deleteInsertedRow(operation: UndoRowOperation) {
        validateOperation(operation)
        val primaryKey = operation.values[operation.primaryKeyColumn] as? UndoValue.LongValue
            ?: throw UndoPayloadFormatException("新增行主键必须为整数：${operation.table.tableName}")
        val sql = "DELETE FROM `${operation.table.tableName}` WHERE `${operation.primaryKeyColumn}` = ?"
        db.compileStatement(sql).use { statement ->
            statement.bindLong(1, primaryKey.value)
            statement.executeUpdateDelete()
        }
    }

    private fun insertRow(table: UndoTable, values: Map<String, UndoValue>) {
        val columns = values.keys.toList()
        val columnList = columns.joinToString(", ") { column -> "`$column`" }
        val placeholders = columns.joinToString(", ") { "?" }
        val sql = "INSERT OR REPLACE INTO `${table.tableName}` ($columnList) VALUES ($placeholders)"
        db.compileStatement(sql).use { statement ->
            columns.forEachIndexed { index, column ->
                statement.bindUndoValue(index + 1, values.getValue(column))
            }
            statement.executeInsert()
        }
    }

    private fun updateOrInsertRow(operation: UndoRowOperation) {
        val primaryKey = operation.values.getValue(operation.primaryKeyColumn)
        val setColumns = operation.values.keys.filter { it != operation.primaryKeyColumn }
        if (setColumns.isEmpty()) {
            insertRow(operation.table, operation.values)
            return
        }
        val assignments = setColumns.joinToString(", ") { column -> "`$column` = ?" }
        val sql = "UPDATE `${operation.table.tableName}` SET $assignments " +
            "WHERE `${operation.primaryKeyColumn}` = ?"
        val updated = db.compileStatement(sql).use { statement ->
            setColumns.forEachIndexed { index, column ->
                statement.bindUndoValue(index + 1, operation.values.getValue(column))
            }
            statement.bindUndoValue(setColumns.size + 1, primaryKey)
            statement.executeUpdateDelete()
        }
        if (updated == 0) insertRow(operation.table, operation.values)
    }

    private fun validateOperation(operation: UndoRowOperation) {
        val columns = columnsOf(operation.table)
        requirePayload(
            operation.primaryKeyColumn in columns,
            "主键列不存在：${operation.table.tableName}.${operation.primaryKeyColumn}",
        )
        requirePayload(operation.values.isNotEmpty(), "行数据为空：${operation.table.tableName}")
        operation.values.keys.forEach { column ->
            requirePayload(column in columns, "列不存在：${operation.table.tableName}.$column")
        }
        if (operation.operation != UndoOperation.DELETE) {
            requirePayload(
                operation.primaryKeyColumn in operation.values,
                "行数据缺少主键列：${operation.table.tableName}.${operation.primaryKeyColumn}",
            )
        }
    }

    private fun requirePayload(condition: Boolean, message: String) {
        if (!condition) throw UndoPayloadFormatException(message)
    }

    private fun columnsOf(table: UndoTable): Set<String> = columnsByTable.getOrPut(table) {
        loadTableColumns(db, table)
    }

    private fun orderedIndex(order: List<UndoTable>, table: UndoTable): Int {
        val index = order.indexOf(table)
        check(index >= 0) { "撤销表顺序缺失：${table.tableName}" }
        return index
    }

    private companion object {
        /** 先删子表新增行，再删父表新增行，满足外键约束。 */
        val DELETE_ORDER: List<UndoTable> = listOf(
            UndoTable.MEDIA_TAGS,
            UndoTable.MEDIA_ITEMS,
            UndoTable.TAGS,
            UndoTable.IMPORTED_FOLDERS,
            UndoTable.MEDIA_RESUME_STATES,
        )

        /** 先回写父表前像，再回写子表前像，满足外键约束。 */
        val RESTORE_ORDER: List<UndoTable> = listOf(
            UndoTable.IMPORTED_FOLDERS,
            UndoTable.TAGS,
            UndoTable.MEDIA_ITEMS,
            UndoTable.MEDIA_TAGS,
            UndoTable.MEDIA_RESUME_STATES,
        )
    }
}

private fun loadTableColumns(db: SupportSQLiteDatabase, table: UndoTable): Set<String> {
    val columns = LinkedHashSet<String>()
    db.query("PRAGMA table_info(`${table.tableName}`)").use { cursor ->
        val nameIndex = cursor.getColumnIndexOrThrow("name")
        while (cursor.moveToNext()) {
            columns += cursor.getString(nameIndex)
        }
    }
    return columns
}

private fun SupportSQLiteStatement.bindUndoValue(index: Int, value: UndoValue) {
    when (value) {
        UndoValue.Null -> bindNull(index)
        is UndoValue.LongValue -> bindLong(index, value.value)
        is UndoValue.RealValue -> bindDouble(index, value.value)
        is UndoValue.TextValue -> bindString(index, value.value)
        is UndoValue.BlobValue -> bindBlob(index, value.bytes)
    }
}
