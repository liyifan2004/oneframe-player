/*
[INPUT]: Kotlin 标准库（不依赖 Android org.json）；复用同包 TagPolicy 的名称校验/规范化、NaturalOrder 自然排序与共享 BackupJson 解析/转义工具；依赖同包 UserFacingText/DomainStringKey（及 DomainPluralKey）读取本地化用户文案资源
[OUTPUT]: 导出 LibraryBackupEntry（含 tags、isHidden、isWatchedCompleted）、MergeStats（含 tagsAdded/tagFailures，默认 0）与 object LibraryBackup（VERSION=4、MAX_BYTES=2MB、MAX_SIZE_LABEL="2MB"、MAX_TAGS_PER_MEDIA=32、encode/decode、sanitizeEntry、sanitizeTags、shouldExport、mergeIntoExisting；DecodeResult.Failure 携带经 UserFacingText 解析的本地化 message、BackupDecodeError 结构化错误类型与可选 fieldName/position）
[POS]: domain 层的媒体库备份纯规则。v4 JSON 记录 uri、positionMs、lastPlayedAt、isFavorite、tags、isHidden 与 isWatchedCompleted（始终输出 tags 数组、isHidden 与 isWatchedCompleted），不包含文件名与路径；decode 兼容 v1/v2/v3（旧版本缺省 tags/isHidden/isWatchedCompleted 按规则），内置解析器忽略未知字段、校验版本与字段类型/整数范围、夹取负进度；mergeIntoExisting 按 URI 匹配现有条目、重复 URI 合并标签、已看完标记按任一为真合并并保留最近播放时间、跳过未知/空 URI；shouldExport 判定进度、收藏、标签、隐藏或已看完任一存在的导出范围。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

data class LibraryBackupEntry(
    val uri: String,
    val positionMs: Long = 0L,
    val lastPlayedAt: Long? = null,
    val isFavorite: Boolean = false,
    val tags: List<String> = emptyList(),
    val isHidden: Boolean = false,
    val isWatchedCompleted: Boolean = false,
)

data class MergeStats(
    val updated: Int,
    val skipped: Int,
    val tagsAdded: Int = 0,
    val tagFailures: Int = 0,
)

object LibraryBackup {
    const val VERSION: Int = 4
    private const val MIN_SUPPORTED_DECODE_VERSION: Int = 1
    const val MAX_BYTES: Int = 2 * 1024 * 1024
    const val MAX_SIZE_LABEL: String = "2MB"
    const val MAX_TAGS_PER_MEDIA: Int = 32

    sealed interface DecodeResult {
        data class Success(val entries: List<LibraryBackupEntry>) : DecodeResult
        data class Failure(
            val message: String,
            val errorKind: BackupDecodeError = BackupDecodeError.UNKNOWN,
            val fieldName: String? = null,
            val position: Int? = null,
        ) : DecodeResult
    }

    data class MergePlan(
        val entries: List<LibraryBackupEntry>,
        val stats: MergeStats,
    )

    fun encode(items: List<LibraryBackupEntry>): String = buildString {
        append('{')
        append("\"version\":").append(VERSION)
        append(",\"items\":[")
        items.forEachIndexed { index, raw ->
            if (index > 0) append(',')
            val entry = sanitizeEntry(raw)
            append('{')
            append("\"uri\":").append(BackupJson.quote(entry.uri))
            append(",\"positionMs\":").append(entry.positionMs)
            append(",\"lastPlayedAt\":").append(entry.lastPlayedAt?.toString() ?: "null")
            append(",\"isFavorite\":").append(entry.isFavorite)
            append(",\"tags\":[")
            entry.tags.forEachIndexed { tagIndex, tag ->
                if (tagIndex > 0) append(',')
                append(BackupJson.quote(tag))
            }
            append(']')
            append(",\"isHidden\":").append(entry.isHidden)
            append(",\"isWatchedCompleted\":").append(entry.isWatchedCompleted)
            append('}')
        }
        append("]}")
    }

    fun decode(raw: String): DecodeResult {
        if (raw.isBlank()) {
            return DecodeResult.Failure(
                UserFacingText.string(DomainStringKey.BACKUP_EMPTY),
                BackupDecodeError.EMPTY,
            )
        }
        if (raw.length > MAX_BYTES || raw.toByteArray(Charsets.UTF_8).size > MAX_BYTES) {
            return DecodeResult.Failure(
                UserFacingText.string(
                    DomainStringKey.BACKUP_FILE_TOO_LARGE_FORMAT,
                    MAX_SIZE_LABEL,
                ),
                BackupDecodeError.FILE_TOO_LARGE,
            )
        }
        val root = try {
            BackupJson.parse(raw)
        } catch (error: BackupJsonFormatException) {
            return DecodeResult.Failure(
                UserFacingText.string(DomainStringKey.BACKUP_INVALID_JSON),
                BackupDecodeError.INVALID_JSON,
            )
        }
        if (root !is BackupJsonObject) {
            return DecodeResult.Failure(
                UserFacingText.string(DomainStringKey.BACKUP_INVALID_JSON_ROOT),
                BackupDecodeError.INVALID_JSON_ROOT,
            )
        }
        val versionValue = (root.entries["version"] as? BackupJsonNumber)?.value
        val versionNumber = versionValue?.takeIf(::isSupportedVersion)?.toInt()
        if (versionNumber == null) {
            return DecodeResult.Failure(
                UserFacingText.string(
                    DomainStringKey.BACKUP_UNSUPPORTED_LIBRARY_VERSION_FORMAT,
                    VERSION,
                ),
                BackupDecodeError.UNSUPPORTED_VERSION,
            )
        }
        val itemsValue = root.entries["items"]
            ?: return DecodeResult.Failure(
                UserFacingText.string(DomainStringKey.BACKUP_MISSING_ITEMS),
                BackupDecodeError.MISSING_ITEMS,
            )
        val items = itemsValue as? BackupJsonArray
            ?: return DecodeResult.Failure(
                message = UserFacingText.string(
                    DomainStringKey.BACKUP_FIELD_TYPE_ERROR_FORMAT,
                    "items",
                ),
                errorKind = BackupDecodeError.FIELD_TYPE_ERROR,
                fieldName = "items",
            )
        return try {
            DecodeResult.Success(decodeEntries(items.items, versionNumber))
        } catch (error: LibraryFieldTypeException) {
            DecodeResult.Failure(
                message = UserFacingText.string(
                    DomainStringKey.BACKUP_FIELD_TYPE_ERROR_FORMAT,
                    error.field,
                ),
                errorKind = BackupDecodeError.FIELD_TYPE_ERROR,
                fieldName = error.field,
            )
        } catch (error: LibraryFieldValueException) {
            DecodeResult.Failure(
                message = UserFacingText.string(
                    DomainStringKey.BACKUP_FIELD_VALUE_INVALID_FORMAT,
                    error.field,
                ),
                errorKind = BackupDecodeError.FIELD_VALUE_INVALID,
                fieldName = error.field,
            )
        } catch (error: LibraryEntryStructureException) {
            DecodeResult.Failure(
                message = error.message ?: UserFacingText.string(DomainStringKey.BACKUP_ENTRY_INVALID),
                errorKind = error.kind,
                position = error.position,
            )
        }
    }

    private fun isSupportedVersion(version: Double): Boolean {
        val integer = version.toInt()
        return version == integer.toDouble() && integer in MIN_SUPPORTED_DECODE_VERSION..VERSION
    }

    fun sanitizeEntry(entry: LibraryBackupEntry): LibraryBackupEntry = entry.copy(
        positionMs = entry.positionMs.coerceAtLeast(0L),
        lastPlayedAt = entry.lastPlayedAt?.takeIf { it > 0L },
        tags = sanitizeTags(entry.tags),
    )

    /** 规范化标签名：忽略空/非法/超长名称，去重后按自然序排序并截断到每媒体上限。 */
    fun sanitizeTags(rawTags: List<String>): List<String> {
        val normalized = LinkedHashSet<String>()
        for (raw in rawTags) {
            if (TagPolicy.validateName(raw) != null) continue
            normalized += TagPolicy.normalizeName(raw)
        }
        return normalized.sortedWith(NaturalOrder).take(MAX_TAGS_PER_MEDIA)
    }

    /** 导出范围：有播放进度、已收藏或至少有一个合法标签的条目。 */
    fun shouldExport(entry: LibraryBackupEntry): Boolean {
        val sanitized = sanitizeEntry(entry)
        return sanitized.positionMs > 0L ||
            sanitized.isFavorite ||
            sanitized.tags.isNotEmpty() ||
            sanitized.isHidden ||
            sanitized.isWatchedCompleted
    }

    fun mergeIntoExisting(
        backupEntries: List<LibraryBackupEntry>,
        existingUris: Set<String>,
    ): MergePlan {
        val unique = LinkedHashMap<String, LibraryBackupEntry>()
        val tagsByUri = HashMap<String, MutableSet<String>>()
        val completedByUri = HashMap<String, Boolean>()
        var invalid = 0
        for (raw in backupEntries) {
            val entry = sanitizeEntry(raw)
            if (entry.uri.isBlank()) {
                invalid++
                continue
            }
            tagsByUri.getOrPut(entry.uri) { LinkedHashSet() } += entry.tags
            completedByUri[entry.uri] = (completedByUri[entry.uri] == true) || entry.isWatchedCompleted
            val previous = unique[entry.uri]
            if (previous == null || isAtLeastAsRecent(entry, previous)) {
                unique[entry.uri] = entry
            }
        }
        val matched = ArrayList<LibraryBackupEntry>()
        var skipped = invalid
        for (entry in unique.values) {
            if (entry.uri in existingUris) {
                matched += entry.copy(
                    tags = sanitizeTags(tagsByUri[entry.uri].orEmpty().toList()),
                    isWatchedCompleted = completedByUri[entry.uri] == true,
                )
            } else {
                skipped++
            }
        }
        skipped += backupEntries.size - invalid - unique.size
        return MergePlan(
            entries = matched,
            stats = MergeStats(updated = matched.size, skipped = skipped),
        )
    }

    private fun isAtLeastAsRecent(candidate: LibraryBackupEntry, previous: LibraryBackupEntry): Boolean = (candidate.lastPlayedAt ?: Long.MIN_VALUE) >= (previous.lastPlayedAt ?: Long.MIN_VALUE)

    private fun decodeEntries(items: List<BackupJsonValue>, version: Int): List<LibraryBackupEntry> {
        val entries = ArrayList<LibraryBackupEntry>(items.size)
        items.forEachIndexed { index, item ->
            val position = index + 1
            val obj = item as? BackupJsonObject
                ?: throw LibraryEntryStructureException(
                    kind = BackupDecodeError.ENTRY_NOT_OBJECT,
                    position = position,
                    message = UserFacingText.string(
                        DomainStringKey.BACKUP_ENTRY_NOT_OBJECT_FORMAT,
                        position,
                    ),
                )
            val uri = when (val rawUri = obj.entries["uri"]) {
                null -> throw LibraryEntryStructureException(
                    kind = BackupDecodeError.ENTRY_MISSING_URI,
                    position = position,
                    message = UserFacingText.string(
                        DomainStringKey.BACKUP_ENTRY_MISSING_URI_FORMAT,
                        position,
                    ),
                )
                is BackupJsonString -> rawUri.value
                else -> throw LibraryFieldTypeException("uri")
            }
            if (uri.isBlank()) {
                throw LibraryEntryStructureException(
                    kind = BackupDecodeError.ENTRY_EMPTY_URI,
                    position = position,
                    message = UserFacingText.string(
                        DomainStringKey.BACKUP_ENTRY_EMPTY_URI_FORMAT,
                        position,
                    ),
                )
            }
            val positionMs = obj.entries["positionMs"].optionalWholeLong("positionMs") ?: 0L
            val lastPlayedAt = when (val rawPlayedAt = obj.entries["lastPlayedAt"]) {
                null, BackupJsonNull -> null
                is BackupJsonNumber -> rawPlayedAt.wholeLong("lastPlayedAt")
                else -> throw LibraryFieldTypeException("lastPlayedAt")
            }
            val isFavorite = when (val rawFavorite = obj.entries["isFavorite"]) {
                null -> false
                is BackupJsonBoolean -> rawFavorite.value
                else -> throw LibraryFieldTypeException("isFavorite")
            }
            val tags = if (version >= 2) decodeTags(obj.entries["tags"]) else emptyList()
            val isHidden = when (val rawHidden = obj.entries["isHidden"]) {
                null -> false
                is BackupJsonBoolean -> rawHidden.value
                else -> throw LibraryFieldTypeException("isHidden")
            }
            val isWatchedCompleted = when (val rawCompleted = obj.entries["isWatchedCompleted"]) {
                null -> false
                is BackupJsonBoolean -> rawCompleted.value
                else -> throw LibraryFieldTypeException("isWatchedCompleted")
            }
            entries += sanitizeEntry(
                LibraryBackupEntry(
                    uri = uri,
                    positionMs = positionMs,
                    lastPlayedAt = lastPlayedAt,
                    isFavorite = isFavorite,
                    tags = tags,
                    isHidden = isHidden,
                    isWatchedCompleted = isWatchedCompleted,
                ),
            )
        }
        return entries
    }

    private fun decodeTags(value: BackupJsonValue?): List<String> = when (value) {
        null, BackupJsonNull -> emptyList()
        is BackupJsonArray -> {
            val rawTags = value.items.map { item ->
                (item as? BackupJsonString)?.value ?: throw LibraryFieldTypeException("tags")
            }
            sanitizeTags(rawTags)
        }
        else -> throw LibraryFieldTypeException("tags")
    }
}

private const val MAX_SAFE_INTEGER = 9_007_199_254_740_991.0

private class LibraryFieldTypeException(val field: String) : Exception()

private class LibraryFieldValueException(val field: String) : Exception()

private class LibraryEntryStructureException(
    val kind: BackupDecodeError,
    val position: Int? = null,
    message: String,
) : Exception(message)

private fun BackupJsonValue?.optionalWholeLong(field: String): Long? = when (this) {
    null -> null
    is BackupJsonNumber -> wholeLong(field)
    else -> throw LibraryFieldTypeException(field)
}

private fun BackupJsonNumber.wholeLong(field: String): Long {
    val number = value
    if (!number.isFinite() ||
        number != kotlin.math.floor(number) ||
        number < -MAX_SAFE_INTEGER ||
        number > MAX_SAFE_INTEGER
    ) {
        throw LibraryFieldValueException(field)
    }
    return number.toLong()
}
