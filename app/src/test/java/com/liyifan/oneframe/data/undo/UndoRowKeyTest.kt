/*
[INPUT]: 依赖 JUnit 4 与主源码 data.undo（UndoRowKey、UndoValue、UndoValues.normalize、UndoValues.toValue）
[OUTPUT]: 导出 UndoRowKeyTest（单列 Long、单列文本与多列键构造、列与值数量及类型校验、绑定参数归一化与 UndoValue 无损转换，4 个用例）
[POS]: test/data/undo 的撤销行键纯 JVM 单测。锁定 UndoRowKey 的合法构造与拒绝路径，以及 SQL 绑定类型到 UndoValue 的归一映射。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data.undo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class UndoRowKeyTest {
    @Test
    fun constructs_single_column_and_composite_keys() {
        val longKey = UndoRowKey.ofLong("id", 7L)
        val textKey = UndoRowKey.ofText("pathKey", "Movies/Test/video.mp4")
        val composite = UndoRowKey.of("mediaId" to 1L, "tagId" to 2L)

        assertEquals(listOf("id"), longKey.columns)
        assertEquals(listOf<Any?>(7L), longKey.values)
        assertEquals(listOf("pathKey"), textKey.columns)
        assertEquals(listOf<Any?>("Movies/Test/video.mp4"), textKey.values)
        assertEquals(listOf("mediaId", "tagId"), composite.columns)
        assertEquals(listOf<Any?>(1L, 2L), composite.values)
    }

    @Test
    fun rejects_empty_mismatched_invalid_columns_and_unsupported_values() {
        assertThrows(IllegalArgumentException::class.java) { UndoRowKey(emptyList(), emptyList()) }
        assertThrows(IllegalArgumentException::class.java) { UndoRowKey(listOf("id"), emptyList()) }
        assertThrows(IllegalArgumentException::class.java) { UndoRowKey(listOf("bad col"), listOf(1L)) }
        assertThrows(IllegalArgumentException::class.java) { UndoRowKey(listOf("1id"), listOf(1L)) }
        assertThrows(IllegalArgumentException::class.java) { UndoRowKey(listOf("id"), listOf(Any())) }
        assertThrows(IllegalArgumentException::class.java) { UndoRowKey(listOf("id"), listOf(null)) }
    }

    @Test
    fun normalize_argument_maps_supported_sql_binding_types() {
        assertEquals(null, UndoValues.normalize(null))
        assertEquals(1L, UndoValues.normalize(1L))
        assertEquals(2L, UndoValues.normalize(2))
        assertEquals(3L, UndoValues.normalize(3.toShort()))
        assertEquals(4L, UndoValues.normalize(4.toByte()))
        assertEquals(1.5, UndoValues.normalize(1.5) as Double, 0.0)
        assertEquals(2.5, UndoValues.normalize(2.5f) as Double, 0.0)
        assertEquals("text", UndoValues.normalize("text"))
        assertEquals(1L, UndoValues.normalize(true))
        assertEquals(0L, UndoValues.normalize(false))
        val bytes = byteArrayOf(1, 2, 3)
        assertEquals(bytes, UndoValues.normalize(bytes) as ByteArray)
        assertThrows(IllegalArgumentException::class.java) { UndoValues.normalize(Any()) }
    }

    @Test
    fun undo_value_converts_all_types_and_rejects_unknown() {
        val bytes = byteArrayOf(4, 5)
        assertEquals(UndoValue.Null, UndoValues.toValue(null))
        assertEquals(UndoValue.LongValue(9L), UndoValues.toValue(9))
        assertEquals(UndoValue.RealValue(1.25), UndoValues.toValue(1.25f))
        assertEquals(UndoValue.TextValue("x"), UndoValues.toValue("x"))
        assertEquals(UndoValue.BlobValue(bytes), UndoValues.toValue(bytes))
        assertThrows(IllegalArgumentException::class.java) { UndoValues.toValue(Any()) }
    }
}
