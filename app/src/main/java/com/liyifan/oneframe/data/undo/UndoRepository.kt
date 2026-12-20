/*
[INPUT]: 依赖 androidx.room.withTransaction、androidx.sqlite.db（SimpleSQLiteQuery、SupportSQLiteDatabase、SupportSQLiteStatement）、android.database（Cursor、sqlite.SQLiteException）、kotlinx.coroutines（CancellationException、Flow、channels.Channel、flow.receiveAsFlow）、java.util.concurrent.ConcurrentHashMap、util.AppLog 与同包的 MediaLibraryDatabase、UndoLogDao、UndoModels、UndoSnapshot、UndoPrecondition 类型
[OUTPUT]: 导出 UndoRepository（offers、registerSnapshotRestorer、registerPartialSnapshotRestorer、registerUndoPrecondition、perform、undo、retryPartialSnapshots、pendingRecovery、pendingRecoveries、cleanupExpired、UNDO_TTL_MILLIS 与失败原因码 FAILURE_REASON_IMPORTED_FOLDER_NOT_EMPTY、FAILURE_REASON_PRECONDITION_ERROR、FAILURE_REASON_FOLDER_ASSOCIATIONS_INCOMPLETE）与 UndoScope（captureDeleted、captureUpdated、captureUpdatedByKeys、noteInserted、noteInsertedByKey、captureSnapshot）
[POS]: data/undo 的持久化撤销基础设施入口。perform 在单个 Room 事务内完成前像与非 Room 快照捕获、业务修改与撤销日志写入，空捕获不写日志也不发提示；undo 在单个事务内先解码载荷并按日志 action 调用已注册的 UndoPrecondition（未注册的 action 不校验），校验通过后执行两遍恢复：第一遍按 imported_folders→tags→media_items→media_tags→media_resume_states 顺序先删除与同表前像主键冲突的新增主键行，再用 INSERT OR REPLACE 或 UPDATE 回写被删行与更新前像；第二遍按子表到父表顺序删除其余新增主键行，避免删除新增父行时级联误删已回写子行及其标签关联，删除 imported_folders 新增父行前校验该文件夹下残留 media_items 数量为零；校验返回原因码、校验自身抛出非取消异常（原因码 FAILURE_REASON_PRECONDITION_ERROR 并记录 AppLog）或上述残留校验失败时抛 UndoPreconditionException 使事务整体回滚且不标记 restored 并返回 Failed(原因码)，随后按枚举顺序调用已注册快照恢复器：普通恢复器抛异常使整体回滚，部分恢复器返回非空原因码时不回滚行恢复、不标记 restored 并返回 PartialRestored(原因码)，全部成功才标记 restored；retryPartialSnapshots 仅重跑记录中已注册部分恢复器的快照，全部成功后标记 restored，失败保留记录供再次重试；offers 经无界 Channel 单消费者投递，不丢不阻塞；captureUpdated/captureUpdatedByKeys/noteInserted/noteInsertedByKey 校验键列集合覆盖表主键列且键值非空，captureDeleted 参数化 WHERE 子句，全部表名与列名经枚举与数据库 PRAGMA 白名单校验。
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
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import java.util.concurrent.ConcurrentHashMap

/** 在一次 perform 事务内收集行级前像、新增主键与非 Room 快照的捕获作用域。 */
class UndoScope internal constructor(
    private val database: MediaLibraryDatabase,
    private val registeredSnapshotKinds: Set<UndoSnapshotKind> = emptySet(),
) {
    private val operations = mutableListOf<UndoRowOperation>()
    private val snapshots = mutableListOf<UndoSnapshot>()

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
                    primaryKeyColumns = table.primaryKeyColumns,
                )
            }
        }
    }

    /** 按单列 Long 主键列表捕获修改前整行前像，供撤销时 UPDATE 回写。 */
    suspend fun captureUpdated(
        table: UndoTable,
        primaryKeys: List<Long>,
        primaryKeyColumn: String = "id",
    ) {
        if (primaryKeys.isEmpty()) return
        requireUndoSingleKeyColumn(table, primaryKeyColumn)
        captureUpdatedByKeys(table, primaryKeys.distinct().map { UndoRowKey.ofLong(primaryKeyColumn, it) })
    }

    /** 按单列或多列主键键列表捕获修改前整行前像，键列必须覆盖表全部主键列且键值非空。 */
    suspend fun captureUpdatedByKeys(table: UndoTable, keys: List<UndoRowKey>) {
        val distinctKeys = keys.distinct()
        if (distinctKeys.isEmpty()) return
        distinctKeys.forEach { key -> requireUndoKey(table, key) }
        val db = database.openHelper.writableDatabase
        val tableColumns = loadTableColumns(db, table)
        distinctKeys.forEach { key ->
            key.columns.forEach { column ->
                require(column in tableColumns) { "列不存在：${table.tableName}.$column" }
            }
        }
        val keyColumns = table.primaryKeyColumns
        val chunkSize = maxOf(1, UPDATE_QUERY_CHUNK_SIZE / keyColumns.size)
        distinctKeys.chunked(chunkSize).forEach { chunk -> captureUpdatedChunk(db, table, keyColumns, chunk) }
    }

    /** 记录本次操作新增且自增生成的单列 Long 主键，撤销时先按主键删除该行。 */
    fun noteInserted(table: UndoTable, primaryKey: Long, primaryKeyColumn: String = "id") {
        requireUndoSingleKeyColumn(table, primaryKeyColumn)
        noteInsertedByKey(table, UndoRowKey.ofLong(primaryKeyColumn, primaryKey))
    }

    /** 记录本次操作新增的单列或多列主键（含文本主键与复合主键），主键值必须非空，撤销时按全部主键列删除该行。 */
    fun noteInsertedByKey(table: UndoTable, key: UndoRowKey) {
        requireUndoKey(table, key)
        val values = LinkedHashMap<String, UndoValue>()
        table.primaryKeyColumns.forEach { column ->
            val index = key.columns.indexOf(column)
            require(index >= 0) { "撤销键缺少主键列：${table.tableName}.$column" }
            values[column] = UndoValues.toValue(key.values[index])
        }
        operations += UndoRowOperation(
            table = table,
            operation = UndoOperation.INSERT,
            primaryKeyColumn = table.defaultPrimaryKeyColumn,
            values = values,
            primaryKeyColumns = table.primaryKeyColumns,
        )
    }

    /** 捕获非 Room 状态快照；调用方在业务修改之前调用，kind 未注册时抛异常使 perform 整体回滚。 */
    fun captureSnapshot(kind: UndoSnapshotKind, payload: String) {
        require(kind in registeredSnapshotKinds) { "未注册快照恢复器：${kind.name}" }
        snapshots += UndoSnapshot(kind = kind, payload = payload)
    }

    internal fun operations(): List<UndoRowOperation> = operations.toList()

    internal fun snapshots(): List<UndoSnapshot> = snapshots.toList()

    private fun captureUpdatedChunk(
        db: SupportSQLiteDatabase,
        table: UndoTable,
        keyColumns: List<String>,
        chunk: List<UndoRowKey>,
    ) {
        val condition = chunk.joinToString(" OR ") { key ->
            keyColumns.joinToString(" AND ", prefix = "(", postfix = ")") { column -> "`$column` = ?" }
        }
        val args = ArrayList<Any?>()
        chunk.forEach { key ->
            keyColumns.forEach { column -> args += undoKeyValue(key, column) }
        }
        val sql = "SELECT * FROM `${table.tableName}` WHERE $condition"
        db.query(SimpleSQLiteQuery(sql, args.toTypedArray())).use { cursor ->
            while (cursor.moveToNext()) {
                captureUpdatedRows(
                    table = table,
                    keyColumns = keyColumns,
                    cursor = cursor,
                    target = operations,
                )
            }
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

    private val snapshotRegistry = UndoSnapshotRestorerRegistry()

    private val undoPreconditions = ConcurrentHashMap<String, UndoPrecondition>()

    private val pendingOffers = Channel<UndoOffer>(Channel.UNLIMITED)

    /**
     * 每次成功记录一条撤销日志后发出对应提示；无宿主时积压，宿主下次收集时按顺序全部收到。
     * 单消费者：每个 offer 只投递给一个收集者，当前唯一消费者是 AppNoticeHost。
     */
    val offers: Flow<UndoOffer> = pendingOffers.receiveAsFlow()

    /** 注册非 Room 快照恢复器；captureSnapshot 仅接受已注册的 kind。 */
    fun registerSnapshotRestorer(kind: UndoSnapshotKind, restorer: UndoSnapshotRestorer) {
        snapshotRegistry.registerSnapshotRestorer(kind, restorer)
    }

    /** 注册允许部分成功的快照恢复器；返回非空原因码表示部分恢复，整体行恢复照常提交且记录保留供重试。 */
    fun registerPartialSnapshotRestorer(kind: UndoSnapshotKind, restorer: PartialUndoSnapshotRestorer) {
        snapshotRegistry.registerPartialSnapshotRestorer(kind, restorer)
    }

    /**
     * 按操作类型注册撤销前校验：undo 在解码载荷之后、恢复任何行之前调用；
     * 线程安全，同一 action 再次注册覆盖旧校验，未注册校验的 action 行为不变。
     */
    fun registerUndoPrecondition(action: String, precondition: UndoPrecondition) {
        undoPreconditions[action] = precondition
    }

    /**
     * 在单个数据库事务中执行捕获前像与快照、业务修改与撤销日志写入；
     * block 抛错或写日志失败时整体回滚并向上抛出原异常；未捕获任何行操作与快照时不写日志、不发提示。
     */
    suspend fun <T> perform(summary: String, action: String, block: suspend UndoScope.() -> T): T {
        val outcome: Pair<T, UndoOffer?> = database.withTransaction {
            val scope = UndoScope(database, snapshotRegistry.kinds)
            val value = scope.block()
            val operations = scope.operations()
            val snapshots = scope.snapshots()
            if (operations.isEmpty() && snapshots.isEmpty()) {
                value to null
            } else {
                val createdAt = now()
                val payload = UndoPayload(operations = operations, snapshots = snapshots)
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
        }
        outcome.second?.let { offer -> pendingOffers.trySend(offer) }
        return outcome.first
    }

    /** 在单个事务中恢复指定撤销日志；重复撤销返回 AlreadyRestored，过期返回 Expired。 */
    suspend fun undo(id: Long): UndoResult {
        val result = try {
            restoreInTransaction(id)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: UndoPayloadFormatException) {
            UndoFailureMapper.fail(id, error)
        } catch (error: SQLiteException) {
            UndoFailureMapper.fail(id, error)
        } catch (error: IllegalArgumentException) {
            UndoFailureMapper.fail(id, error)
        }
        if (result == UndoResult.Restored || result is UndoResult.PartialRestored) {
            database.invalidationTracker.refreshVersionsAsync()
        }
        return result
    }

    /** 只重试撤销记录中允许部分成功的快照（如文件夹外挂关联写回）；全部成功才标记 restored。 */
    suspend fun retryPartialSnapshots(id: Long): UndoResult {
        val result = try {
            database.withTransaction {
                val log = undoLogDao.getById(id) ?: return@withTransaction UndoResult.NotFound
                if (log.restored) return@withTransaction UndoResult.AlreadyRestored
                if (log.expiresAt <= now()) return@withTransaction UndoResult.Expired
                val payload = UndoPayloadCodec.decode(log.payloadJson)
                val partialSnapshots = payload.snapshots.filter { snapshot ->
                    snapshotRegistry.hasPartialRestorer(snapshot.kind)
                }
                if (partialSnapshots.isEmpty()) {
                    throw UndoPayloadFormatException("撤销记录没有可重试的部分快照")
                }
                val partialReason = snapshotRegistry.restorePartialSnapshots(partialSnapshots)
                if (partialReason != null) {
                    return@withTransaction UndoResult.PartialRestored(partialReason)
                }
                undoLogDao.markRestored(id)
                UndoResult.Restored
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: UndoPayloadFormatException) {
            UndoFailureMapper.fail(id, error)
        } catch (error: SQLiteException) {
            UndoFailureMapper.fail(id, error)
        } catch (error: IllegalArgumentException) {
            UndoFailureMapper.fail(id, error)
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

    /** 按时间倒序返回最多 limit 条未恢复且未过期的撤销记录，供进程重启后恢复多条提示。 */
    suspend fun pendingRecoveries(limit: Int = 3): List<UndoOffer> {
        if (limit <= 0) return emptyList()
        return try {
            undoLogDao.getPendingRecoveries(now(), limit).map { UndoOffer(id = it.id, summary = it.summary) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: SQLiteException) {
            AppLog.failure(TAG, "读取待恢复撤销失败", error)
            emptyList()
        }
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
        val precondition = undoPreconditions[log.action]
        if (precondition != null) {
            val reason = runCatching { precondition.verify(payload) }.getOrElse { error ->
                if (error is CancellationException) throw error
                AppLog.failure(TAG, "撤销前校验异常 action=${log.action}", error)
                FAILURE_REASON_PRECONDITION_ERROR
            }
            if (reason != null) {
                throw UndoPreconditionException(
                    reason = reason,
                    message = "undo precondition rejected action=${log.action} reason=$reason",
                )
            }
        }
        UndoRestoreSql(database.openHelper.writableDatabase).restoreRows(payload)
        val partialReason = snapshotRegistry.restoreSnapshots(payload.snapshots)
        if (partialReason != null) {
            return@withTransaction UndoResult.PartialRestored(partialReason)
        }
        undoLogDao.markRestored(id)
        UndoResult.Restored
    }

    companion object {
        /** 撤销日志有效期：24 小时。 */
        const val UNDO_TTL_MILLIS: Long = 24L * 60L * 60L * 1000L

        /** 失败原因码：合并新建的父文件夹在合并后已有新增媒体，拒绝撤销并整体回滚。 */
        const val FAILURE_REASON_IMPORTED_FOLDER_NOT_EMPTY = "imported_folder_not_empty"

        /** 失败原因码：撤销前校验自身抛出非取消异常，按通用拒绝处理并整体回滚。 */
        const val FAILURE_REASON_PRECONDITION_ERROR = "precondition_error"

        /** 部分恢复原因码：文件夹行已恢复，但外挂字幕/歌词关联未能全部写回，可只重试关联快照。 */
        const val FAILURE_REASON_FOLDER_ASSOCIATIONS_INCOMPLETE = "folder_associations_incomplete"

        private const val TAG = "UndoRepository"
    }
}

/** 快照恢复器注册表：普通恢复器失败抛异常回滚整体事务，部分恢复器返回原因码保留恢复记录供只重试快照。 */
private class UndoSnapshotRestorerRegistry {
    private val snapshotRestorers = ConcurrentHashMap<UndoSnapshotKind, UndoSnapshotRestorer>()
    private val partialSnapshotRestorers = ConcurrentHashMap<UndoSnapshotKind, PartialUndoSnapshotRestorer>()

    val kinds: Set<UndoSnapshotKind>
        get() = snapshotRestorers.keys + partialSnapshotRestorers.keys

    fun registerSnapshotRestorer(kind: UndoSnapshotKind, restorer: UndoSnapshotRestorer) {
        snapshotRestorers[kind] = restorer
    }

    fun registerPartialSnapshotRestorer(kind: UndoSnapshotKind, restorer: PartialUndoSnapshotRestorer) {
        partialSnapshotRestorers[kind] = restorer
    }

    fun hasPartialRestorer(kind: UndoSnapshotKind): Boolean = partialSnapshotRestorers.containsKey(kind)

    /** 按枚举顺序恢复全部快照；返回首个部分失败原因码（null 表示全部成功）。普通恢复器失败抛异常。 */
    suspend fun restoreSnapshots(snapshots: List<UndoSnapshot>): String? {
        var partialReason: String? = null
        snapshots.sortedBy { it.kind.ordinal }.forEach { snapshot ->
            val partialRestorer = partialSnapshotRestorers[snapshot.kind]
            if (partialRestorer != null) {
                val reason = runPartialRestorer(snapshot, partialRestorer)
                if (reason != null && partialReason == null) {
                    partialReason = reason
                }
            } else {
                val restorer = requireNotNull(snapshotRestorers[snapshot.kind]) {
                    "未注册快照恢复器：${snapshot.kind.name}"
                }
                runCatching { restorer.restore(snapshot.payload) }
                    .onFailure { error ->
                        if (error is CancellationException) throw error
                        throw UndoPayloadFormatException("恢复快照失败：${snapshot.kind.name}", error)
                    }
            }
        }
        return partialReason
    }

    suspend fun restorePartialSnapshots(snapshots: List<UndoSnapshot>): String? {
        var partialReason: String? = null
        snapshots.sortedBy { it.kind.ordinal }.forEach { snapshot ->
            val restorer = partialSnapshotRestorers[snapshot.kind] ?: return@forEach
            val reason = runPartialRestorer(snapshot, restorer)
            if (reason != null && partialReason == null) {
                partialReason = reason
            }
        }
        return partialReason
    }

    private suspend fun runPartialRestorer(
        snapshot: UndoSnapshot,
        restorer: PartialUndoSnapshotRestorer,
    ): String? = runCatching { restorer.restorePartial(snapshot.payload) }
        .getOrElse { error ->
            if (error is CancellationException) throw error
            throw UndoPayloadFormatException("恢复快照失败：${snapshot.kind.name}", error)
        }
}

private object UndoFailureMapper {
    fun fail(id: Long, error: Exception): UndoResult.Failed {
        AppLog.failure("UndoRepository", "撤销操作失败 id=$id", error)
        val reason = (error as? UndoPreconditionException)?.reason ?: error.message ?: "撤销失败"
        return UndoResult.Failed(reason)
    }
}

/** 撤销前置校验失败：业务数据在撤销前已变化，携带稳定原因码供界面映射提示。 */
private class UndoPreconditionException(
    val reason: String,
    message: String,
) : IllegalArgumentException(message)

/** 撤销恢复的 SQL 执行器：校验列名后按外键顺序回写前像，避免 REPLACE 级联误删子表。 */
private class UndoRestoreSql(
    private val db: SupportSQLiteDatabase,
) {
    private val columnsByTable = HashMap<UndoTable, Set<String>>()

    fun restoreRows(payload: UndoPayload) {
        payload.operations.forEach(::validateOperation)
        val insertsByTable = payload.operations
            .filter { it.operation == UndoOperation.INSERT }
            .groupBy { it.table }
        val snapshotKeysByTable = payload.operations
            .filter { it.operation != UndoOperation.INSERT }
            .groupBy { it.table }
            .mapValues { (_, operations) -> operations.map(::primaryKeyValues).toSet() }
        val deferredInserts = ArrayList<UndoRowOperation>()
        RESTORE_ORDER.forEach { table ->
            val inserts = insertsByTable[table].orEmpty()
            val snapshotKeys = snapshotKeysByTable[table].orEmpty()
            inserts.filter { primaryKeyValues(it) in snapshotKeys }.forEach(::deleteInsertedRow)
            payload.operations
                .filter { it.table == table && it.operation != UndoOperation.INSERT }
                .forEach(::restoreSnapshot)
            deferredInserts += inserts.filter { primaryKeyValues(it) !in snapshotKeys }
        }
        deferredInserts.sortedBy { orderedIndex(DELETE_ORDER, it.table) }.forEach { operation ->
            if (operation.table == UndoTable.IMPORTED_FOLDERS) {
                // 第二遍删除新增父文件夹前确认其下无残留媒体条目，避免外键级联删除合并后新增内容。
                val folderId = operation.values.getValue(operation.table.defaultPrimaryKeyColumn)
                val sql = "SELECT COUNT(*) FROM `${UndoTable.MEDIA_ITEMS.tableName}` WHERE `folderId` = ?"
                val remaining = db.compileStatement(sql).use { statement ->
                    statement.bindUndoValue(1, folderId)
                    statement.simpleQueryForLong()
                }
                if (remaining > 0L) {
                    throw UndoPreconditionException(
                        reason = UndoRepository.FAILURE_REASON_IMPORTED_FOLDER_NOT_EMPTY,
                        message = "imported_folders $folderId still has $remaining media_items",
                    )
                }
            }
            deleteInsertedRow(operation)
        }
    }

    private fun primaryKeyValues(operation: UndoRowOperation): List<UndoValue> = operation.table.primaryKeyColumns.map { column ->
        operation.values.getValue(column)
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
        val keyColumns = operation.primaryKeyColumns
        val where = keyColumns.joinToString(" AND ") { column -> "`$column` = ?" }
        val sql = "DELETE FROM `${operation.table.tableName}` WHERE $where"
        db.compileStatement(sql).use { statement ->
            keyColumns.forEachIndexed { index, column ->
                statement.bindUndoValue(index + 1, operation.values.getValue(column))
            }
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
        val keyColumns = operation.primaryKeyColumns
        val setColumns = operation.values.keys.filter { it !in keyColumns }
        if (setColumns.isEmpty()) {
            insertRow(operation.table, operation.values)
            return
        }
        val assignments = setColumns.joinToString(", ") { column -> "`$column` = ?" }
        val where = keyColumns.joinToString(" AND ") { column -> "`$column` = ?" }
        val sql = "UPDATE `${operation.table.tableName}` SET $assignments WHERE $where"
        val updated = db.compileStatement(sql).use { statement ->
            var index = 1
            setColumns.forEach { column ->
                statement.bindUndoValue(index++, operation.values.getValue(column))
            }
            keyColumns.forEach { column ->
                statement.bindUndoValue(index++, operation.values.getValue(column))
            }
            statement.executeUpdateDelete()
        }
        if (updated == 0) insertRow(operation.table, operation.values)
    }

    private fun validateOperation(operation: UndoRowOperation) {
        val columns = columnsOf(operation.table)
        val keyColumns = operation.primaryKeyColumns
        requirePayload(
            keyColumns.isNotEmpty() &&
                keyColumns.size == keyColumns.toSet().size &&
                keyColumns.toSet() == operation.table.primaryKeyColumns.toSet(),
            "主键列与表不一致：${operation.table.tableName}",
        )
        keyColumns.forEach { column ->
            requirePayload(column in columns, "主键列不存在：${operation.table.tableName}.$column")
        }
        requirePayload(operation.values.isNotEmpty(), "行数据为空：${operation.table.tableName}")
        operation.values.keys.forEach { column ->
            requirePayload(column in columns, "列不存在：${operation.table.tableName}.$column")
        }
        keyColumns.forEach { column ->
            val value = operation.values[column]
            requirePayload(value != null && value != UndoValue.Null, "行数据缺少主键列：${operation.table.tableName}.$column")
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

private fun requireUndoKey(table: UndoTable, key: UndoRowKey) {
    val columns = key.columns
    require(
        columns.isNotEmpty() &&
            columns.size == columns.toSet().size &&
            columns.toSet() == table.primaryKeyColumns.toSet(),
    ) {
        "撤销键列 $columns 必须覆盖 ${table.tableName} 的全部主键列 ${table.primaryKeyColumns}"
    }
    require(key.values.all { it != null }) { "撤销键值不能为空" }
}

private fun requireUndoSingleKeyColumn(table: UndoTable, primaryKeyColumn: String) {
    UndoIdentifier.requireValid(primaryKeyColumn)
    require(table.primaryKeyColumns.size == 1 && table.primaryKeyColumns.single() == primaryKeyColumn) {
        "撤销主键列 $primaryKeyColumn 与 ${table.tableName} 的主键列 ${table.primaryKeyColumns} 不一致"
    }
}

private fun captureUpdatedRows(
    table: UndoTable,
    keyColumns: List<String>,
    cursor: Cursor,
    target: MutableList<UndoRowOperation>,
) {
    target += UndoRowOperation(
        table = table,
        operation = UndoOperation.UPDATE,
        primaryKeyColumn = table.defaultPrimaryKeyColumn,
        values = readRow(cursor),
        primaryKeyColumns = keyColumns,
    )
}

private fun undoKeyValue(key: UndoRowKey, column: String): Any? {
    val index = key.columns.indexOf(column)
    require(index >= 0) { "撤销键缺少主键列：$column" }
    return UndoValues.normalize(key.values[index])
}

private fun buildSelectSql(table: UndoTable, whereSql: String): String {
    val condition = whereSql.trim()
    val base = "SELECT * FROM `${table.tableName}`"
    return if (condition.isEmpty()) base else "$base WHERE $condition"
}

private fun normalizeArguments(args: List<Any?>): Array<Any?> = args.map(UndoValues::normalize).toTypedArray()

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
