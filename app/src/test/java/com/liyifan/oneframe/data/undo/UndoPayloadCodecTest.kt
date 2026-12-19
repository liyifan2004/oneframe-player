/*
[INPUT]: 依赖 JUnit 4 与主源码 data.undo（UndoPayloadCodec、UndoPayload、UndoRowOperation、UndoTable、UndoOperation、UndoValue、UndoPayloadFormatException）
[OUTPUT]: 导出 UndoPayloadCodecTest（各列类型 Long、Double、String、null、ByteArray 与空值往返、特殊 Double 原始位往返、全部表与操作类型往返、非法载荷拒绝，4 个用例）
[POS]: test/data/undo 的撤销载荷编解码纯 JVM 单测。锁定列值类型无损、特殊浮点与 base64 字节数组可逆，以及畸形 JSON 统一抛 UndoPayloadFormatException。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data.undo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class UndoPayloadCodecTest {
    @Test
    fun roundtrip_preserves_all_column_types() {
        val payload = UndoPayload(
            operations = listOf(
                UndoRowOperation(
                    table = UndoTable.MEDIA_ITEMS,
                    operation = UndoOperation.DELETE,
                    primaryKeyColumn = "id",
                    values = linkedMapOf(
                        "id" to UndoValue.LongValue(Long.MAX_VALUE),
                        "negative" to UndoValue.LongValue(Long.MIN_VALUE),
                        "ratio" to UndoValue.RealValue(3.141592653589793),
                        "title" to UndoValue.TextValue("中文 \"引号\" \\ 换行\n制表\t控制\u0001"),
                        "lastPlayedAt" to UndoValue.Null,
                        "cover" to UndoValue.BlobValue(byteArrayOf(0, 1, 127, -128, -1)),
                        "emptyBlob" to UndoValue.BlobValue(ByteArray(0)),
                        "emptyText" to UndoValue.TextValue(""),
                    ),
                ),
                UndoRowOperation(
                    table = UndoTable.MEDIA_RESUME_STATES,
                    operation = UndoOperation.UPDATE,
                    primaryKeyColumn = "pathKey",
                    values = linkedMapOf(
                        "pathKey" to UndoValue.TextValue("Movies/Test/视频.mp4"),
                        "positionMs" to UndoValue.LongValue(1_200L),
                        "lastPlayedAt" to UndoValue.Null,
                    ),
                ),
                UndoRowOperation(
                    table = UndoTable.MEDIA_TAGS,
                    operation = UndoOperation.INSERT,
                    primaryKeyColumn = "mediaId",
                    values = linkedMapOf("mediaId" to UndoValue.LongValue(7L)),
                ),
            ),
        )

        val encoded = UndoPayloadCodec.encode(payload)
        val decoded = UndoPayloadCodec.decode(encoded)

        assertEquals(payload, decoded)
        assertTrue(encoded.contains("\"type\":\"long\""))
        assertTrue(encoded.contains("\"type\":\"blob\""))
        assertTrue(encoded.contains("\"type\":\"null\""))
    }

    @Test
    fun roundtrip_covers_every_table_and_operation() {
        val operations = UndoTable.entries.mapIndexed { index, table ->
            val operation = UndoOperation.entries[index % UndoOperation.entries.size]
            val key = table.defaultPrimaryKeyColumn
            UndoRowOperation(
                table = table,
                operation = operation,
                primaryKeyColumn = key,
                values = linkedMapOf(key to UndoValue.LongValue(index.toLong())),
            )
        }
        val payload = UndoPayload(operations)

        assertEquals(payload, UndoPayloadCodec.decode(UndoPayloadCodec.encode(payload)))
        assertEquals(5, UndoTable.entries.size)
    }

    @Test
    fun roundtrip_preserves_special_double_values_losslessly() {
        val specials = linkedMapOf(
            "nan" to Double.NaN,
            "positiveInfinity" to Double.POSITIVE_INFINITY,
            "negativeInfinity" to Double.NEGATIVE_INFINITY,
            "negativeZero" to -0.0,
            "minValue" to Double.MIN_VALUE,
            "maxValue" to Double.MAX_VALUE,
        )
        val payload = UndoPayload(
            operations = listOf(
                UndoRowOperation(
                    table = UndoTable.MEDIA_ITEMS,
                    operation = UndoOperation.UPDATE,
                    primaryKeyColumn = "id",
                    values = specials.mapValues { (_, value) -> UndoValue.RealValue(value) } + ("id" to UndoValue.LongValue(1L)),
                ),
            ),
        )

        val decoded = UndoPayloadCodec.decode(UndoPayloadCodec.encode(payload))
        val decodedValues = decoded.operations.single().values
        specials.forEach { (key, expected) ->
            val actual = (decodedValues.getValue(key) as UndoValue.RealValue).value
            assertEquals("$key 的原始位应无损", expected.toRawBits(), actual.toRawBits())
        }
    }

    @Test
    fun rejects_malformed_payloads_with_format_exception() {
        val malformed = listOf(
            "not json",
            """{"operations":{}}""",
            """{"operations":[{"table":"unknown","operation":"DELETE","primaryKeyColumn":"id","values":{}}]}""",
            """{"operations":[{"table":"tags","operation":"NOPE","primaryKeyColumn":"id","values":{}}]}""",
            """{"operations":[{"table":"tags","operation":"DELETE","primaryKeyColumn":"bad col","values":{}}]}""",
            """{"operations":[{"table":"tags","operation":"DELETE","primaryKeyColumn":"id","values":{"bad col":{"type":"null"}}}]}""",
            """{"operations":[{"table":"tags","operation":"DELETE","primaryKeyColumn":"id","values":{"id":{"type":"long","value":"abc"}}}]}""",
            """{"operations":[{"table":"tags","operation":"DELETE","primaryKeyColumn":"id","values":{"id":{"type":"long"}}}]}""",
            """{"operations":[{"table":"tags","operation":"DELETE","primaryKeyColumn":"id","values":{"id":{"type":"blob","value":"!!!"}}}]}""",
            """{"operations":[{"table":"tags","operation":"DELETE","primaryKeyColumn":"id","values":{"id":"text"}}]}""",
            """{"operations":[{"table":"tags","operation":"DELETE","primaryKeyColumn":"id","values":{"id":{"type":"unknown","value":"1"}}}]}""",
        )

        malformed.forEach { raw ->
            assertThrows(UndoPayloadFormatException::class.java) {
                UndoPayloadCodec.decode(raw)
            }
        }
    }
}
