/*
[INPUT]: 依赖 domain.BackupJson（解析、对象取值与字符串转义）与 java.util.Base64
[OUTPUT]: 导出 UndoOffer、UndoResult、UndoTable、UndoOperation、UndoValue、UndoRowKey、UndoRowOperation、UndoSnapshot、UndoPayload、UndoPayloadFormatException 与 UndoPayloadCodec（encode/decode）
[POS]: data/undo 的撤销契约模型与载荷编解码器。UndoTable 枚举声明五张业务表及其全部主键列；UndoRowKey 表示单列或多列主键（含文本主键）；UndoRowOperation 同时保存主键列清单与前像/新增行数据；UndoPayload 聚合行操作与非 Room 快照。载荷按类型标签无损编码 Long、Double、String、null 与 base64 ByteArray，并兼容只有 primaryKeyColumn 的旧格式，供 UndoRepository 持久化与恢复。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data.undo

import com.liyifan.oneframe.domain.BackupJson
import com.liyifan.oneframe.domain.BackupJsonArray
import com.liyifan.oneframe.domain.BackupJsonFormatException
import com.liyifan.oneframe.domain.BackupJsonObject
import com.liyifan.oneframe.domain.BackupJsonString
import com.liyifan.oneframe.domain.BackupJsonValue
import java.util.Base64

/** 可撤销提示：id 为 undo_log 行号，summary 为展示给用户的文案。 */
data class UndoOffer(
    val id: Long,
    val summary: String,
)

/** 撤销执行结果：已恢复、部分恢复（行与其余快照已提交，部分快照失败可只重试快照）、记录不存在、已恢复过、已过期或失败。 */
sealed interface UndoResult {
    data object Restored : UndoResult

    data class PartialRestored(val reason: String) : UndoResult

    data object NotFound : UndoResult

    data object AlreadyRestored : UndoResult

    data object Expired : UndoResult

    data class Failed(val reason: String) : UndoResult
}

/** 可被撤销日志捕获的业务表；undo_log 自身不参与捕获。 */
enum class UndoTable(
    val tableName: String,
    val defaultPrimaryKeyColumn: String,
    val primaryKeyColumns: List<String> = listOf(defaultPrimaryKeyColumn),
) {
    IMPORTED_FOLDERS("imported_folders", "id"),
    MEDIA_ITEMS("media_items", "id"),
    TAGS("tags", "id"),
    MEDIA_TAGS("media_tags", "mediaId", listOf("mediaId", "tagId")),
    MEDIA_RESUME_STATES("media_resume_states", "pathKey", listOf("pathKey")),
}

/** 单条行级操作：删除、更新前像或新增主键标记。 */
enum class UndoOperation {
    DELETE,
    UPDATE,
    INSERT,
}

/** 无损保留 SQLite 列值类型：NULL、INTEGER、REAL、TEXT 与 BLOB。 */
sealed interface UndoValue {
    data object Null : UndoValue

    data class LongValue(val value: Long) : UndoValue

    data class RealValue(val value: Double) : UndoValue

    data class TextValue(val value: String) : UndoValue

    data class BlobValue(val bytes: ByteArray) : UndoValue {
        override fun equals(other: Any?): Boolean = other is BlobValue && bytes.contentEquals(other.bytes)

        override fun hashCode(): Int = bytes.contentHashCode()
    }
}

/** 撤销行键：列名与绑定值一一对应，支持单列 Long、单列文本与复合主键。 */
data class UndoRowKey(
    val columns: List<String>,
    val values: List<Any?>,
) {
    init {
        require(columns.isNotEmpty()) { "撤销键列不能为空" }
        require(columns.size == values.size) { "撤销键列与值数量不一致" }
        columns.forEach(UndoIdentifier::requireValid)
        values.forEach(UndoValues::requireBindable)
    }

    companion object {
        /** 单列 Long 主键便捷构造。 */
        fun ofLong(column: String, value: Long): UndoRowKey = UndoRowKey(listOf(column), listOf(value))

        /** 单列文本主键便捷构造。 */
        fun ofText(column: String, value: String): UndoRowKey = UndoRowKey(listOf(column), listOf(value))

        /** 多列主键便捷构造，列与值按传入顺序一一对应。 */
        fun of(vararg entries: Pair<String, Any?>): UndoRowKey = UndoRowKey(
            columns = entries.map { it.first },
            values = entries.map { it.second },
        )
    }
}

/** 一条待恢复操作：表、操作类型、主键列清单与列名到值的行数据。 */
data class UndoRowOperation(
    val table: UndoTable,
    val operation: UndoOperation,
    val primaryKeyColumn: String,
    val values: Map<String, UndoValue>,
    val primaryKeyColumns: List<String> = listOf(primaryKeyColumn),
)

/** 非 Room 状态快照：kind 决定恢复目标，payload 为调用方编码的 JSON 文本。 */
data class UndoSnapshot(
    val kind: UndoSnapshotKind,
    val payload: String,
)

/** 一次 perform 捕获的全部行操作与非 Room 快照。 */
data class UndoPayload(
    val operations: List<UndoRowOperation> = emptyList(),
    val snapshots: List<UndoSnapshot> = emptyList(),
)

/** 撤销载荷 JSON 不合法或结构缺失时抛出。 */
class UndoPayloadFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** 列名与主键列名的合法 SQL 标识符校验，阻止载荷或调用方注入任意 SQL 片段。 */
internal object UndoIdentifier {
    private val pattern = Regex("^[A-Za-z_][A-Za-z0-9_]*$")

    fun isValid(name: String): Boolean = pattern.matches(name)

    fun requireValid(name: String): String {
        require(isValid(name)) { "非法列名：$name" }
        return name
    }
}

internal object UndoValues {
    fun requireBindable(argument: Any?) {
        require(argument != null) { "撤销键值不能为空" }
        require(isBindable(argument)) { "不支持的撤销列值类型：${argument::class.simpleName}" }
    }

    fun normalize(argument: Any?): Any? = when (argument) {
        null -> null
        is Long, is Double, is String, is ByteArray -> argument
        is Int -> argument.toLong()
        is Short -> argument.toLong()
        is Byte -> argument.toLong()
        is Float -> argument.toDouble()
        is Boolean -> if (argument) 1L else 0L
        else -> throw IllegalArgumentException("unsupported sql argument type")
    }

    fun toValue(argument: Any?): UndoValue = when (val normalized = normalize(argument)) {
        null -> UndoValue.Null
        is Long -> UndoValue.LongValue(normalized)
        is Double -> UndoValue.RealValue(normalized)
        is String -> UndoValue.TextValue(normalized)
        is ByteArray -> UndoValue.BlobValue(normalized)
        else -> throw IllegalArgumentException("unsupported undo value type")
    }

    private fun isBindable(argument: Any?): Boolean = when (argument) {
        is Long, is Int, is Short, is Byte, is Double, is Float, is String, is ByteArray, is Boolean -> true
        else -> false
    }
}

private const val KEY_OPERATIONS = "operations"
private const val KEY_SNAPSHOTS = "snapshots"
private const val KEY_KIND = "kind"
private const val KEY_PAYLOAD = "payload"
private const val KEY_TABLE = "table"
private const val KEY_OPERATION = "operation"
private const val KEY_PRIMARY_KEY_COLUMN = "primaryKeyColumn"
private const val KEY_PRIMARY_KEY_COLUMNS = "primaryKeyColumns"
private const val KEY_VALUES = "values"
private const val KEY_TYPE = "type"
private const val KEY_VALUE = "value"
private const val TYPE_NULL = "null"
private const val TYPE_LONG = "long"
private const val TYPE_DOUBLE = "double"
private const val TYPE_STRING = "string"
private const val TYPE_BLOB = "blob"

object UndoPayloadCodec {
    fun encode(payload: UndoPayload): String = buildString {
        append('{').append(BackupJson.quote(KEY_OPERATIONS)).append(":[")
        payload.operations.forEachIndexed { index, operation ->
            if (index > 0) append(',')
            appendEncodedOperation(operation)
        }
        append(']')
        if (payload.snapshots.isNotEmpty()) appendEncodedSnapshots(payload.snapshots)
        append('}')
    }

    fun decode(raw: String): UndoPayload {
        val root = try {
            BackupJson.parseObject(raw)
        } catch (error: BackupJsonFormatException) {
            throw UndoPayloadFormatException("撤销载荷不是合法 JSON 对象", error)
        }
        val operations = root[KEY_OPERATIONS] as? BackupJsonArray
            ?: throw UndoPayloadFormatException("撤销载荷缺少 operations 数组")
        return UndoPayload(
            operations = operations.items.map(::decodeOperation),
            snapshots = decodeSnapshots(root),
        )
    }

    private fun StringBuilder.appendEncodedOperation(operation: UndoRowOperation) {
        append('{')
        append(BackupJson.quote(KEY_TABLE)).append(':').append(BackupJson.quote(operation.table.tableName))
        append(',').append(BackupJson.quote(KEY_OPERATION)).append(':').append(BackupJson.quote(operation.operation.name))
        append(',').append(BackupJson.quote(KEY_PRIMARY_KEY_COLUMN)).append(':')
            .append(BackupJson.quote(operation.primaryKeyColumn))
        append(',').append(BackupJson.quote(KEY_PRIMARY_KEY_COLUMNS)).append(":[")
        operation.primaryKeyColumns.forEachIndexed { index, column ->
            if (index > 0) append(',')
            append(BackupJson.quote(column))
        }
        append(']')
        append(',').append(BackupJson.quote(KEY_VALUES)).append(":{")
        var first = true
        operation.values.forEach { (column, value) ->
            if (!first) append(',')
            first = false
            append(BackupJson.quote(column)).append(':').append(encodeValue(value))
        }
        append("}}")
    }

    private fun StringBuilder.appendEncodedSnapshots(snapshots: List<UndoSnapshot>) {
        append(',').append(BackupJson.quote(KEY_SNAPSHOTS)).append(":[")
        snapshots.forEachIndexed { index, snapshot ->
            if (index > 0) append(',')
            append('{')
            append(BackupJson.quote(KEY_KIND)).append(':').append(BackupJson.quote(snapshot.kind.name))
            append(',').append(BackupJson.quote(KEY_PAYLOAD)).append(':').append(BackupJson.quote(snapshot.payload))
            append('}')
        }
        append(']')
    }

    private fun encodeValue(value: UndoValue): String = when (value) {
        UndoValue.Null -> typed(TYPE_NULL, value = null)
        is UndoValue.LongValue -> typed(TYPE_LONG, value.value.toString())
        is UndoValue.RealValue -> typed(TYPE_DOUBLE, encodeDouble(value.value))
        is UndoValue.TextValue -> typed(TYPE_STRING, value.value)
        is UndoValue.BlobValue -> typed(TYPE_BLOB, Base64.getEncoder().encodeToString(value.bytes))
    }

    private fun typed(type: String, value: String?): String = buildString {
        append('{').append(BackupJson.quote(KEY_TYPE)).append(':').append(BackupJson.quote(type))
        if (value != null) {
            append(',').append(BackupJson.quote(KEY_VALUE)).append(':').append(BackupJson.quote(value))
        }
        append('}')
    }

    private fun decodeOperation(value: BackupJsonValue): UndoRowOperation {
        val obj = requireObject(value, "撤销操作必须是对象")
        val table = resolveTable(requireString(obj, KEY_TABLE))
        val operation = resolveOperation(requireString(obj, KEY_OPERATION))
        val primaryKeyColumn = requireIdentifier(requireString(obj, KEY_PRIMARY_KEY_COLUMN), "主键列名")
        val valuesObject = requireObjectField(obj, KEY_VALUES)
        val values = LinkedHashMap<String, UndoValue>()
        valuesObject.entries.forEach { (column, cell) ->
            values[requireIdentifier(column, "列名")] = decodeValue(cell)
        }
        val primaryKeyColumns = decodePrimaryKeyColumns(obj, table, operation, primaryKeyColumn, values)
        return UndoRowOperation(table, operation, primaryKeyColumn, values, primaryKeyColumns)
    }

    private fun decodePrimaryKeyColumns(
        obj: BackupJsonObject,
        table: UndoTable,
        operation: UndoOperation,
        fallback: String,
        values: Map<String, UndoValue>,
    ): List<String> {
        val raw = obj.entries[KEY_PRIMARY_KEY_COLUMNS]
        if (raw == null) {
            return when {
                operation == UndoOperation.DELETE -> table.primaryKeyColumns
                operation == UndoOperation.UPDATE && table.primaryKeyColumns.all { it in values } -> table.primaryKeyColumns
                else -> listOf(fallback)
            }
        }
        val array = raw as? BackupJsonArray
        if (array == null || array.items.isEmpty()) {
            throw UndoPayloadFormatException("primaryKeyColumns 必须为非空数组")
        }
        return array.items.map { item ->
            val column = (item as? BackupJsonString)?.value
                ?: throw UndoPayloadFormatException("primaryKeyColumns 元素必须为字符串")
            requireIdentifier(column, "主键列名")
        }
    }

    private fun decodeSnapshots(root: Map<String, BackupJsonValue>): List<UndoSnapshot> {
        val raw = root[KEY_SNAPSHOTS] ?: return emptyList()
        val array = raw as? BackupJsonArray
            ?: throw UndoPayloadFormatException("snapshots 必须为数组")
        return array.items.map { item ->
            val obj = requireObject(item, "快照必须是对象")
            val kindName = requireString(obj, KEY_KIND)
            val kind = UndoSnapshotKind.entries.firstOrNull { it.name == kindName }
                ?: throw UndoPayloadFormatException("未知快照类型：$kindName")
            UndoSnapshot(kind = kind, payload = requireString(obj, KEY_PAYLOAD))
        }
    }

    private fun decodeValue(value: BackupJsonValue): UndoValue {
        val obj = requireObject(value, "列值必须是带类型对象")
        val type = requireString(obj, KEY_TYPE)
        if (type == TYPE_NULL) return UndoValue.Null
        val raw = requireString(obj, KEY_VALUE)
        return when (type) {
            TYPE_LONG -> UndoValue.LongValue(decodeLong(raw))
            TYPE_DOUBLE -> UndoValue.RealValue(decodeDouble(raw))
            TYPE_STRING -> UndoValue.TextValue(raw)
            TYPE_BLOB -> UndoValue.BlobValue(decodeBase64(raw))
            else -> throw UndoPayloadFormatException("未知列值类型：$type")
        }
    }
}

private fun requireObject(value: BackupJsonValue, message: String): BackupJsonObject = value as? BackupJsonObject ?: throw UndoPayloadFormatException(message)

private fun requireObjectField(obj: BackupJsonObject, key: String): BackupJsonObject {
    val value = obj.entries[key] as? BackupJsonObject
    return value ?: throw UndoPayloadFormatException("撤销操作缺少 $key 对象")
}

private fun requireString(obj: BackupJsonObject, key: String): String = (obj.entries[key] as? BackupJsonString)?.value ?: throw UndoPayloadFormatException("字段 $key 必须为字符串")

private fun requireIdentifier(raw: String, label: String): String {
    if (!UndoIdentifier.isValid(raw)) throw UndoPayloadFormatException("非法$label：$raw")
    return raw
}

private fun resolveTable(tableName: String): UndoTable = UndoTable.entries.firstOrNull { it.tableName == tableName } ?: throw UndoPayloadFormatException("未知撤销表：$tableName")

private fun resolveOperation(operationName: String): UndoOperation = UndoOperation.entries.firstOrNull { it.name == operationName } ?: throw UndoPayloadFormatException("未知撤销操作：$operationName")

private fun decodeLong(raw: String): Long = raw.toLongOrNull() ?: throw UndoPayloadFormatException("long 值无效")

private fun decodeBase64(raw: String): ByteArray = try {
    Base64.getDecoder().decode(raw)
} catch (error: IllegalArgumentException) {
    throw UndoPayloadFormatException("base64 值无效：${error.message}", error)
}

private fun encodeDouble(value: Double): String = when {
    value.isNaN() -> "NaN"
    value == Double.POSITIVE_INFINITY -> "Infinity"
    value == Double.NEGATIVE_INFINITY -> "-Infinity"
    else -> value.toString()
}

private fun decodeDouble(raw: String): Double = when (raw) {
    "NaN" -> Double.NaN
    "Infinity" -> Double.POSITIVE_INFINITY
    "-Infinity" -> Double.NEGATIVE_INFINITY
    else -> raw.toDoubleOrNull() ?: throw UndoPayloadFormatException("double 值无效")
}
