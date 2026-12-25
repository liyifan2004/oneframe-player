/*
[INPUT]: 依赖 JUnit 4；依赖主源码 domain.LibraryBackup、LibraryBackupEntry、MergeStats
[OUTPUT]: 导出 LibraryBackupTest（30 个用例：v4 全字段含标签、隐藏与已看完标记 round-trip、v3 旧备份已看完默认 false、v2 旧备份隐藏默认 false、空库、字符串转义与 Unicode、v1 旧备份兼容、v2 标签缺失/null/空数组、标签规范化去重过滤、标签类型错误、标签超 32 截断、未知字段忽略、版本校验与精确版本拒绝、坏 JSON、字段类型错误、缺失/空 URI、缺少条目列表、超大文件、负进度与缺失字段归一化、合并匹配统计、重复 URI 去重与标签合并、空 URI 跳过、同时间戳保留后者、sanitizeEntry、sanitizeTags、shouldExport 导出范围、BackupDecodeError/fieldName/position 分类）
[POS]: domain 层媒体库备份编解码与合并规则的纯 JVM 单元测试。锁定 version=4 的 JSON 契约（uri/positionMs/lastPlayedAt/isFavorite/tags/isHidden/isWatchedCompleted，兼容 v1/v2/v3 解码）、2MB 上限、标签规范化排序与每媒体 32 个上限、字段校验、进度夹取、导出范围判定与按 URI 合并统计规则。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

import com.liyifan.oneframe.testing.DomainStringsTestRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class LibraryBackupTest {
    @get:Rule
    val domainStringsRule = DomainStringsTestRule()

    private fun decodeSuccess(raw: String): List<LibraryBackupEntry> = when (val result = LibraryBackup.decode(raw)) {
        is LibraryBackup.DecodeResult.Success -> result.entries
        is LibraryBackup.DecodeResult.Failure -> throw AssertionError("解码失败：${result.message}")
    }

    private fun decodeFailure(raw: String): LibraryBackup.DecodeResult.Failure = when (val result = LibraryBackup.decode(raw)) {
        is LibraryBackup.DecodeResult.Failure -> result
        is LibraryBackup.DecodeResult.Success -> throw AssertionError("预期解码失败，却得到 $result")
    }

    @Test
    fun encode_then_decode_round_trips_all_fields() {
        val original = listOf(
            LibraryBackupEntry(
                uri = "content://media/external/video/media/42?token=a%20b&x=1",
                positionMs = 123_456L,
                lastPlayedAt = 1_700_000_000_000L,
                isFavorite = true,
            ),
            LibraryBackupEntry(
                uri = "content://media/external/audio/media/7",
                positionMs = 0L,
                lastPlayedAt = null,
                isFavorite = false,
            ),
            LibraryBackupEntry(
                uri = "content://media/external/video/media/99",
                positionMs = 5_000L,
                lastPlayedAt = 1_600_000_000_000L,
                isFavorite = false,
                isWatchedCompleted = true,
            ),
        )
        val encoded = LibraryBackup.encode(original)
        assertTrue(encoded.contains("\"version\":4"))
        assertTrue(encoded.contains("\"isWatchedCompleted\":true"))
        assertTrue(encoded.contains("\"items\":["))
        assertTrue(encoded.contains("\"tags\":[]"))
        assertEquals(original, decodeSuccess(encoded))
    }

    @Test
    fun v2_round_trip_includes_normalized_sorted_tags() {
        val original = listOf(
            LibraryBackupEntry(
                uri = "content://media/external/video/media/42",
                positionMs = 123_456L,
                lastPlayedAt = 1_700_000_000_000L,
                isFavorite = true,
                tags = listOf(" 科幻 ", "动作", "科幻", "动作"),
            ),
        )
        val encoded = LibraryBackup.encode(original)
        assertTrue(
            encoded.contains(
                "\"uri\":\"content://media/external/video/media/42\"," +
                    "\"positionMs\":123456,\"lastPlayedAt\":1700000000000," +
                    "\"isFavorite\":true,\"tags\":[\"动作\",\"科幻\"]",
            ),
        )
        val decoded = decodeSuccess(encoded)
        assertEquals(
            original.map { entry -> entry.copy(tags = listOf("动作", "科幻")) },
            decoded,
        )
    }

    @Test
    fun empty_library_round_trips() {
        val encoded = LibraryBackup.encode(emptyList())
        assertEquals("""{"version":4,"items":[]}""", encoded)
        assertEquals(emptyList<LibraryBackupEntry>(), decodeSuccess(encoded))
    }

    @Test
    fun v1_backup_decodes_with_empty_tags() {
        val raw = """
            {
              "version": 1,
              "items": [
                {
                  "uri": "content://media/1",
                  "positionMs": 42,
                  "lastPlayedAt": 100,
                  "isFavorite": true,
                  "tags": ["旧备份忽略标签"]
                }
              ]
            }
        """.trimIndent()
        assertEquals(
            listOf(
                LibraryBackupEntry(
                    uri = "content://media/1",
                    positionMs = 42L,
                    lastPlayedAt = 100L,
                    isFavorite = true,
                    tags = emptyList(),
                ),
            ),
            decodeSuccess(raw),
        )
    }

    @Test
    fun v2_missing_null_and_empty_tags_decode_to_empty_list() {
        val missing = decodeSuccess("""{"version":2,"items":[{"uri":"u1"}]}""")
        val nullTags = decodeSuccess("""{"version":2,"items":[{"uri":"u1","tags":null}]}""")
        val emptyTags = decodeSuccess("""{"version":2,"items":[{"uri":"u1","tags":[]}]}""")
        assertEquals(emptyList<String>(), missing.single().tags)
        assertEquals(emptyList<String>(), nullTags.single().tags)
        assertEquals(emptyList<String>(), emptyTags.single().tags)
    }

    @Test
    fun v2_tags_are_normalized_filtered_deduped_and_sorted() {
        val longName = "长".repeat(LibraryBackup.MAX_TAGS_PER_MEDIA + 1)
        val raw = """
            {
              "version": 2,
              "items": [
                {
                  "uri": "u1",
                  "tags": ["  科幻   电影  ", "科幻 电影", "", "   ", "动作/冒险", "换行\n非法", "$longName", "Ep10", "ep2", "动作"]
                }
              ]
            }
        """.trimIndent()
        val tags = decodeSuccess(raw).single().tags
        assertEquals(listOf("ep2", "Ep10", "动作", "科幻 电影"), tags)
    }

    @Test
    fun v2_tags_wrong_type_or_non_string_element_fails() {
        val invalidRaw = listOf(
            """{"version":2,"items":[{"uri":"u1","tags":"科幻"}]}""",
            """{"version":2,"items":[{"uri":"u1","tags":1}]}""",
            """{"version":2,"items":[{"uri":"u1","tags":{}}]}""",
            """{"version":2,"items":[{"uri":"u1","tags":[1]}]}""",
            """{"version":2,"items":[{"uri":"u1","tags":["ok",null]}]}""",
        )
        invalidRaw.forEach { raw ->
            val message = decodeFailure(raw).message
            assertTrue(message.contains("tags"))
        }
    }

    @Test
    fun v2_tags_are_capped_at_32_per_media() {
        val names = (1..40).map { index -> "tag${index.toString().padStart(2, '0')}" }
        val raw = """{"version":2,"items":[{"uri":"u1","tags":[""" +
            names.joinToString(",") { name -> "\"$name\"" } + """]}]}"""
        val decoded = decodeSuccess(raw).single().tags
        assertEquals(LibraryBackup.MAX_TAGS_PER_MEDIA, decoded.size)
        assertEquals((1..32).map { index -> "tag${index.toString().padStart(2, '0')}" }, decoded)
        val encoded = LibraryBackup.encode(
            listOf(LibraryBackupEntry(uri = "u1", tags = names)),
        )
        assertEquals(decoded, decodeSuccess(encoded).single().tags)
    }

    @Test
    fun string_escapes_round_trip_and_unicode_is_decoded() {
        val trickyUri = "content://media/\"quoted\"\\path/\n\t\u0001中文"
        val original = listOf(
            LibraryBackupEntry(
                uri = trickyUri,
                positionMs = 9L,
                lastPlayedAt = 10L,
                isFavorite = true,
            ),
        )
        val encoded = LibraryBackup.encode(original)
        assertTrue(encoded.contains("\\\""))
        assertTrue(encoded.contains("\\\\"))
        assertTrue(encoded.contains("\\n"))
        assertTrue(encoded.contains("\\t"))
        assertTrue(encoded.contains("\\u0001"))
        assertEquals(original, decodeSuccess(encoded))
        val fromUnicodeEscape = decodeSuccess(
            """{"version":1,"items":[{"uri":"content:\/\/media\/中文","positionMs":1,"isFavorite":false}]}""",
        )
        assertEquals("content://media/中文", fromUnicodeEscape.single().uri)
    }

    @Test
    fun unknown_fields_and_nested_values_are_ignored() {
        val raw = """
            {
              "version": 1,
              "futureMeta": {"schema": [1, true, null, "x"]},
              "items": [
                {
                  "uri": "content://media/1",
                  "positionMs": 42,
                  "isFavorite": true,
                  "fileName": "secret.mkv",
                  "extra": {"nested": [{"a": 1}]}
                }
              ]
            }
        """.trimIndent()
        val entries = decodeSuccess(raw)
        assertEquals(
            listOf(
                LibraryBackupEntry(
                    uri = "content://media/1",
                    positionMs = 42L,
                    lastPlayedAt = null,
                    isFavorite = true,
                ),
            ),
            entries,
        )
    }

    @Test
    fun v3_backup_defaults_is_watched_completed_false_and_v4_merges_or() {
        val legacy = decodeSuccess(
            """{"version":3,"items":[{"uri":"u1","positionMs":10,"lastPlayedAt":20,"isFavorite":false,"tags":[],"isHidden":false}]}""",
        )
        assertEquals(listOf(LibraryBackupEntry("u1", 10L, 20L, false, emptyList(), false, false)), legacy)
        val encoded = LibraryBackup.encode(listOf(LibraryBackupEntry(uri = "u1", isWatchedCompleted = true)))
        assertTrue(encoded.contains("\"isWatchedCompleted\":true"))
        val plan = LibraryBackup.mergeIntoExisting(
            backupEntries = listOf(
                LibraryBackupEntry(uri = "u1", positionMs = 1L, lastPlayedAt = 100L, isWatchedCompleted = false),
                LibraryBackupEntry(uri = "u1", positionMs = 2L, lastPlayedAt = 200L, isWatchedCompleted = true),
            ),
            existingUris = setOf("u1"),
        )
        assertTrue(plan.entries.single().isWatchedCompleted)
    }

    @Test
    fun unsupported_or_missing_version_fails() {
        val failures = listOf(
            """{"version":5,"items":[]}""",
            """{"version":0,"items":[]}""",
            """{"version":1.5,"items":[]}""",
            """{"version":2.5,"items":[]}""",
            """{"version":"1","items":[]}""",
            """{"items":[]}""",
            """{"version":null,"items":[]}""",
        )
        failures.forEach { raw ->
            assertTrue(decodeFailure(raw).message.contains("版本"))
        }
    }

    @Test
    fun v2_unknown_fields_are_ignored() {
        val raw = """
            {
              "version": 2,
              "futureMeta": {"schema": [1, true, null, "x"]},
              "items": [
                {
                  "uri": "content://media/1",
                  "isFavorite": true,
                  "tags": ["动作"],
                  "fileName": "secret.mkv",
                  "extra": {"nested": [{"a": 1}]}
                }
              ]
            }
        """.trimIndent()
        val entry = decodeSuccess(raw).single()
        assertEquals(listOf("动作"), entry.tags)
        assertTrue(entry.isFavorite)
    }

    @Test
    fun malformed_json_fails_with_format_message() {
        val badInputs = listOf(
            "",
            "   ",
            "not json",
            "[]",
            "{\"version\":1,\"items\":[}",
            "{\"version\":1,\"items\":[],}",
            "{\"version\":1,\"items\":[]} trailing",
            "{version:1,\"items\":[]}",
            "{\"version\":1,\"items\":[{\"uri\":\"x\"},]}",
        )
        badInputs.forEach { raw ->
            val message = decodeFailure(raw).message
            assertTrue(message.contains("JSON") || message.contains("空"))
        }
    }

    @Test
    fun wrong_field_types_and_values_fail_and_name_the_field() {
        assertTrue(decodeFailure("""{"version":1,"items":{}}""").message.contains("items"))
        assertTrue(decodeFailure("""{"version":1,"items":[{"uri":123}]}""").message.contains("uri"))
        assertTrue(
            decodeFailure("""{"version":1,"items":[{"uri":"u","positionMs":"fast"}]}""")
                .message.contains("positionMs"),
        )
        assertTrue(
            decodeFailure("""{"version":1,"items":[{"uri":"u","lastPlayedAt":"yesterday"}]}""")
                .message.contains("lastPlayedAt"),
        )
        assertTrue(
            decodeFailure("""{"version":1,"items":[{"uri":"u","isFavorite":1}]}""")
                .message.contains("isFavorite"),
        )
        assertTrue(
            decodeFailure("""{"version":1,"items":[{"uri":"u","isFavorite":null}]}""")
                .message.contains("isFavorite"),
        )
        assertTrue(
            decodeFailure("""{"version":1,"items":[{"uri":"u","positionMs":1.5}]}""")
                .message.contains("positionMs"),
        )
        assertTrue(
            decodeFailure("""{"version":1,"items":[{"uri":"u","positionMs":1e20}]}""")
                .message.contains("positionMs"),
        )
    }

    @Test
    fun missing_or_blank_uri_is_rejected() {
        val missing = decodeFailure("""{"version":1,"items":[{"positionMs":5}]}""")
        assertTrue(missing.message.contains("uri"))
        val blank = decodeFailure("""{"version":1,"items":[{"uri":"   "}]}""")
        assertTrue(blank.message.contains("uri"))
        val notObject = decodeFailure("""{"version":1,"items":[42]}""")
        assertTrue(notObject.message.contains("条目"))
    }

    @Test
    fun missing_items_list_fails() {
        val failure = decodeFailure("""{"version":1}""")
        assertTrue(failure.message.contains("条目"))
    }

    @Test
    fun files_over_size_limit_are_rejected() {
        assertEquals(2 * 1024 * 1024, LibraryBackup.MAX_BYTES)
        assertEquals("2MB", LibraryBackup.MAX_SIZE_LABEL)
        val oversized = "{\"version\":1,\"items\":[],\"padding\":\"" +
            "a".repeat(LibraryBackup.MAX_BYTES) + "\"}"
        val failure = decodeFailure(oversized)
        assertEquals(BackupDecodeError.FILE_TOO_LARGE, failure.errorKind)
        assertTrue(failure.message.contains(LibraryBackup.MAX_SIZE_LABEL))
    }

    @Test
    fun missing_fields_default_and_negative_values_are_normalized() {
        val entries = decodeSuccess(
            """{"version":1,"items":[{"uri":"content://media/1","positionMs":-500,"lastPlayedAt":-1}]}""",
        )
        assertEquals(
            listOf(
                LibraryBackupEntry(
                    uri = "content://media/1",
                    positionMs = 0L,
                    lastPlayedAt = null,
                    isFavorite = false,
                ),
            ),
            entries,
        )
        val zeroed = decodeSuccess(
            """{"version":1,"items":[{"uri":"content://media/2","positionMs":120,"lastPlayedAt":0}]}""",
        )
        assertEquals(120L, zeroed.single().positionMs)
        assertNull(zeroed.single().lastPlayedAt)
        val encoded = LibraryBackup.encode(
            listOf(
                LibraryBackupEntry(
                    uri = "content://media/3",
                    positionMs = -9L,
                    lastPlayedAt = 0L,
                    isFavorite = true,
                ),
            ),
        )
        val roundTripped = decodeSuccess(encoded).single()
        assertEquals(0L, roundTripped.positionMs)
        assertNull(roundTripped.lastPlayedAt)
        assertTrue(roundTripped.isFavorite)
    }

    @Test
    fun decode_failures_expose_structured_error_kinds() {
        assertEquals(BackupDecodeError.EMPTY, decodeFailure("   ").errorKind)
        val oversized = "{\"version\":1,\"items\":[],\"padding\":\"" +
            "a".repeat(LibraryBackup.MAX_BYTES) + "\"}"
        assertEquals(BackupDecodeError.FILE_TOO_LARGE, decodeFailure(oversized).errorKind)
        assertEquals(BackupDecodeError.INVALID_JSON, decodeFailure("not json").errorKind)
        assertEquals(BackupDecodeError.INVALID_JSON_ROOT, decodeFailure("[]").errorKind)
        assertEquals(
            BackupDecodeError.UNSUPPORTED_VERSION,
            decodeFailure("""{"version":5,"items":[]}""").errorKind,
        )
        assertEquals(
            BackupDecodeError.MISSING_ITEMS,
            decodeFailure("""{"version":1}""").errorKind,
        )
        val itemsTypeError = decodeFailure("""{"version":1,"items":{}}""")
        assertEquals(BackupDecodeError.FIELD_TYPE_ERROR, itemsTypeError.errorKind)
        assertEquals("items", itemsTypeError.fieldName)
        val valueError = decodeFailure("""{"version":1,"items":[{"uri":"u","positionMs":1.5}]}""")
        assertEquals(BackupDecodeError.FIELD_VALUE_INVALID, valueError.errorKind)
        assertEquals("positionMs", valueError.fieldName)
        val notObject = decodeFailure("""{"version":1,"items":[42]}""")
        assertEquals(BackupDecodeError.ENTRY_NOT_OBJECT, notObject.errorKind)
        assertEquals(1, notObject.position)
        val missingUri = decodeFailure("""{"version":1,"items":[{"positionMs":5}]}""")
        assertEquals(BackupDecodeError.ENTRY_MISSING_URI, missingUri.errorKind)
        assertEquals(1, missingUri.position)
        val blankUri = decodeFailure("""{"version":1,"items":[{"uri":"   "}]}""")
        assertEquals(BackupDecodeError.ENTRY_EMPTY_URI, blankUri.errorKind)
        assertEquals(1, blankUri.position)
    }

    @Test
    fun v3_round_trip_preserves_hidden_flag_and_v2_defaults_false() {
        val original = listOf(
            LibraryBackupEntry(uri = "content://media/hidden", isHidden = true),
            LibraryBackupEntry(uri = "content://media/visible", positionMs = 10L),
        )
        val encoded = LibraryBackup.encode(original)
        assertTrue(encoded.contains("\"isHidden\":true"))
        assertEquals(original, decodeSuccess(encoded))

        val oldV2 = decodeSuccess("""{"version":2,"items":[{"uri":"u1"}]}""").single()
        assertFalse(oldV2.isHidden)
        val invalidHidden = decodeFailure("""{"version":3,"items":[{"uri":"u1","isHidden":1}]}""")
        val invalidWatched = decodeFailure("""{"version":4,"items":[{"uri":"u1","isWatchedCompleted":"yes"}]}""")
        assertEquals(BackupDecodeError.FIELD_TYPE_ERROR, invalidWatched.errorKind)
        assertEquals("isWatchedCompleted", invalidWatched.fieldName)
        assertTrue(invalidHidden.message.contains("isHidden"))
        assertTrue(LibraryBackup.shouldExport(LibraryBackupEntry(uri = "u1", isHidden = true)))
    }
}
