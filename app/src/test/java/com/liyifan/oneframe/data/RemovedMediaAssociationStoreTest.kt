/*
[INPUT]: 依赖 JUnit 4、主源码 data（AppPreferences、PreferenceFile、PreferenceEditor、RemovedMediaAssociationStore）与 util.AppLog
[OUTPUT]: 导出 RemovedMediaAssociationStoreTest（记录/读取/覆盖/删除、空集合短路、损坏行跳过、读写异常安全回退与清空账本，6 个用例）
[POS]: test/data 的可逆移除媒体关联账本纯 JVM 单测。通过注入内存 PreferenceFile 后端验证单键编码、线程安全读改写与异常降级。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemovedMediaAssociationStoreTest {
    private class FakeEditor(private val file: FakePreferenceFile) : PreferenceEditor {
        private val mutations = mutableListOf<(MutableMap<String, Any>) -> Unit>()
        private var clearRequested = false

        override fun putString(key: String, value: String): PreferenceEditor {
            mutations += { values -> values[key] = value }
            return this
        }

        override fun putBoolean(key: String, value: Boolean): PreferenceEditor = this

        override fun putLong(key: String, value: Long): PreferenceEditor {
            mutations += { values -> values[key] = value }
            return this
        }

        override fun putInt(key: String, value: Int): PreferenceEditor = this

        override fun putFloat(key: String, value: Float): PreferenceEditor = this

        override fun putStringSet(key: String, value: Set<String>): PreferenceEditor {
            mutations += { values -> values[key] = value }
            return this
        }

        override fun remove(key: String): PreferenceEditor {
            mutations += { values -> values.remove(key) }
            return this
        }

        override fun clear(): PreferenceEditor {
            clearRequested = true
            return this
        }

        override fun apply() {
            file.applyError?.let { throw it }
            commitMutations()
        }

        override fun commit(): Boolean {
            file.commitError?.let { throw it }
            commitMutations()
            return true
        }

        private fun commitMutations() {
            if (clearRequested) file.values.clear()
            for (mutation in mutations) mutation(file.values)
        }
    }

    private class FakePreferenceFile : PreferenceFile {
        val values = mutableMapOf<String, Any>()
        var readError: Exception? = null
        var editError: Exception? = null
        var applyError: Exception? = null
        var commitError: Exception? = null

        override fun getString(key: String, defaultValue: String?): String? {
            readError?.let { throw it }
            return values[key] as? String ?: defaultValue
        }

        override fun getBoolean(key: String, defaultValue: Boolean): Boolean = defaultValue

        override fun getLong(key: String, defaultValue: Long): Long = defaultValue

        override fun getInt(key: String, defaultValue: Int): Int = defaultValue

        override fun getFloat(key: String, defaultValue: Float): Float = defaultValue

        override fun contains(key: String): Boolean = values.containsKey(key)

        override fun all(): Map<String, Any?> = values.toMap()

        override fun edit(): PreferenceEditor {
            editError?.let { throw it }
            return FakeEditor(this)
        }
    }

    private fun storeOn(file: FakePreferenceFile): RemovedMediaAssociationStore = RemovedMediaAssociationStore(
        AppPreferences(fileProvider = { file }, tag = "RemovedMediaAssociationStoreTest"),
    )

    @Test
    fun record_read_overwrite_and_remove_round_trip() {
        val store = storeOn(FakePreferenceFile())

        assertTrue(store.recordRemoved(listOf("content://media/1", "content://media/2"), 100L))
        assertEquals(
            mapOf("content://media/1" to 100L, "content://media/2" to 100L),
            store.readRemovedAt(),
        )

        assertTrue(store.recordRemoved(listOf("content://media/1"), 200L))
        assertEquals(200L, store.readRemovedAt()["content://media/1"])
        assertEquals(100L, store.readRemovedAt()["content://media/2"])

        assertTrue(store.removeRecorded(listOf("content://media/1")))
        assertEquals(mapOf("content://media/2" to 100L), store.readRemovedAt())

        assertTrue(store.removeRecorded(listOf("content://media/2")))
        assertTrue(store.readRemovedAt().isEmpty())
    }

    @Test
    fun empty_collections_short_circuit_without_writing() {
        val file = FakePreferenceFile()
        val store = storeOn(file)

        assertTrue(store.recordRemoved(emptyList(), 100L))
        assertTrue(store.recordRemoved(listOf(""), 100L))
        assertTrue(store.removeRecorded(emptyList()))
        assertTrue(store.removeRecorded(listOf("content://missing")))
        assertTrue(file.values.isEmpty())
        assertTrue(store.readRemovedAt().isEmpty())
    }

    @Test
    fun corrupt_lines_are_skipped_and_valid_entries_kept() {
        val file = FakePreferenceFile()
        val store = storeOn(file)
        assertTrue(store.recordRemoved(listOf("content://media/special:a/b?x=1"), 500L))
        val validLine = (file.values.values.single() as String)
        file.values["entries"] = "broken-line\n:missing-uri\n$validLine\n***:123\nabc:not-a-number"

        assertEquals(mapOf("content://media/special:a/b?x=1" to 500L), store.readRemovedAt())
    }

    @Test
    fun read_failure_returns_empty_map() {
        val file = FakePreferenceFile().apply { readError = IllegalStateException("read boom") }
        val store = storeOn(file)

        assertTrue(store.readRemovedAt().isEmpty())
    }

    @Test
    fun write_failure_returns_false() {
        val recordFile = FakePreferenceFile().apply { applyError = IllegalStateException("apply boom") }
        assertFalse(storeOn(recordFile).recordRemoved(listOf("content://media/1"), 100L))

        val removeFile = FakePreferenceFile()
        val store = storeOn(removeFile)
        assertTrue(store.recordRemoved(listOf("content://media/1"), 100L))
        removeFile.applyError = IllegalStateException("apply boom")
        assertFalse(store.removeRecorded(listOf("content://media/1")))
    }

    @Test
    fun clearing_last_entry_removes_preference_key() {
        val file = FakePreferenceFile()
        val store = storeOn(file)
        assertTrue(store.recordRemoved(listOf("content://media/1"), 100L))
        assertTrue(file.values.containsKey("entries"))

        assertTrue(store.removeRecorded(listOf("content://media/1")))
        assertFalse(file.values.containsKey("entries"))
    }
}
