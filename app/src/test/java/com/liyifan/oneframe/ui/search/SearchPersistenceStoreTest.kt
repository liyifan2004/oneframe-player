/*
[INPUT]: 依赖 JUnit 4、主源码 data（AppPreferences、PreferenceFile、PreferenceEditor）、domain（MediaSearchFilter、MediaSearchPolicy、MediaSortField、SortDirection）与 ui.search（SharedPreferencesSearchHistoryStore、SharedPreferencesSearchSessionStore、SearchSession）
[OUTPUT]: 导出 SearchPersistenceStoreTest（内存假偏好后端驱动真实 SharedPreferencesSearchHistoryStore 与 SharedPreferencesSearchSessionStore：历史编解码往返与清空、空白查询返回空会话、完整会话往返与字段移除、枚举非法值与负标签回退默认、缺省可选字段回退，5 个用例）
[POS]: test/ui/search 的搜索持久化纯 JVM 单测。经 AppPreferences 可注入后端验证搜索历史与会话的存储格式、默认回退与清除语义，不依赖 Android SharedPreferences。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.search

import com.liyifan.oneframe.data.AppPreferences
import com.liyifan.oneframe.data.PreferenceEditor
import com.liyifan.oneframe.data.PreferenceFile
import com.liyifan.oneframe.domain.MediaSearchFilter
import com.liyifan.oneframe.domain.MediaSearchPolicy
import com.liyifan.oneframe.domain.MediaSortField
import com.liyifan.oneframe.domain.SortDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchPersistenceStoreTest {
    private class InMemoryEditor(private val file: InMemoryPreferenceFile) : PreferenceEditor {
        private val mutations = mutableListOf<(MutableMap<String, Any>) -> Unit>()
        private var clearRequested = false

        override fun putString(key: String, value: String): PreferenceEditor {
            mutations += { values -> values[key] = value }
            return this
        }

        override fun putBoolean(key: String, value: Boolean): PreferenceEditor {
            mutations += { values -> values[key] = value }
            return this
        }

        override fun putLong(key: String, value: Long): PreferenceEditor {
            mutations += { values -> values[key] = value }
            return this
        }

        override fun putInt(key: String, value: Int): PreferenceEditor {
            mutations += { values -> values[key] = value }
            return this
        }

        override fun putFloat(key: String, value: Float): PreferenceEditor {
            mutations += { values -> values[key] = value }
            return this
        }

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
            file.applyCount++
            commitMutations()
        }

        override fun commit(): Boolean {
            file.commitCount++
            commitMutations()
            return true
        }

        private fun commitMutations() {
            if (clearRequested) file.values.clear()
            for (mutation in mutations) mutation(file.values)
        }
    }

    private class InMemoryPreferenceFile : PreferenceFile {
        val values = mutableMapOf<String, Any>()
        var applyCount = 0
        var commitCount = 0

        override fun getString(key: String, defaultValue: String?): String? = values[key] as? String ?: defaultValue

        override fun getBoolean(key: String, defaultValue: Boolean): Boolean = values[key] as? Boolean ?: defaultValue

        override fun getLong(key: String, defaultValue: Long): Long = values[key] as? Long ?: defaultValue

        override fun getInt(key: String, defaultValue: Int): Int = values[key] as? Int ?: defaultValue

        override fun getFloat(key: String, defaultValue: Float): Float = values[key] as? Float ?: defaultValue

        override fun contains(key: String): Boolean = values.containsKey(key)

        override fun all(): Map<String, Any?> = values.toMap()

        override fun edit(): PreferenceEditor = InMemoryEditor(this)
    }

    private fun preferences(file: InMemoryPreferenceFile): AppPreferences = AppPreferences(fileProvider = { file }, tag = "SearchPersistenceStoreTest")

    @Test
    fun search_history_store_round_trips_encoded_entries_and_clear() {
        val file = InMemoryPreferenceFile()
        val store = SharedPreferencesSearchHistoryStore(preferences(file))

        assertTrue(store.load().isEmpty())

        val history = listOf("alpha", "中文 搜索", "a|b", "line\nbreak")
        store.save(history)
        assertEquals(history, store.load())
        assertEquals(
            history,
            MediaSearchPolicy.decodeHistory(file.values[SharedPreferencesSearchHistoryStore.KEY_HISTORY] as String),
        )
        assertEquals(1, file.applyCount)

        store.save(emptyList())
        assertTrue(store.load().isEmpty())
        assertEquals(2, file.applyCount)
    }

    @Test
    fun session_store_returns_null_for_missing_or_blank_query() {
        val file = InMemoryPreferenceFile()
        val store = SharedPreferencesSearchSessionStore(preferences(file))

        assertNull(store.load())

        store.save(SearchSession(query = "   ", filter = MediaSearchFilter.VIDEO))
        assertNull(store.load())
    }

    @Test
    fun session_store_round_trips_filters_sort_and_tag_and_removes_cleared_fields() {
        val file = InMemoryPreferenceFile()
        val store = SharedPreferencesSearchSessionStore(preferences(file))
        val session = SearchSession(
            query = "alpha",
            filter = MediaSearchFilter.VIDEO,
            favoritesOnly = true,
            selectedTagId = 5L,
            sortField = MediaSortField.SIZE,
            sortDirection = SortDirection.DESC,
        )

        store.save(session)
        assertEquals(session, store.load())

        store.save(session.copy(selectedTagId = null))
        val withoutTag = requireNotNull(store.load())
        assertNull(withoutTag.selectedTagId)
        assertEquals(session.query, withoutTag.query)
        assertEquals(MediaSearchFilter.VIDEO, withoutTag.filter)

        store.save(null)
        assertNull(store.load())
        assertTrue("清空会话必须移除全部会话键", file.values.isEmpty())
    }

    @Test
    fun session_store_falls_back_on_unknown_enum_names_and_invalid_tag_id() {
        val file = InMemoryPreferenceFile()
        val prefs = preferences(file)
        prefs.edit("写入测试会话失败")
            .putString("session_query", "alpha")
            .putString("session_filter", "BOGUS")
            .putString("session_sort_field", "BOGUS")
            .putString("session_sort_direction", "BOGUS")
            .putBoolean("session_favorites_only", true)
            .putLong("session_tag_id", -1L)
            .apply()

        val loaded = requireNotNull(SharedPreferencesSearchSessionStore(prefs).load())
        assertEquals("alpha", loaded.query)
        assertEquals(MediaSearchFilter.ALL, loaded.filter)
        assertEquals(MediaSearchPolicy.DEFAULT_SORT_FIELD, loaded.sortField)
        assertEquals(MediaSearchPolicy.DEFAULT_SORT_DIRECTION, loaded.sortDirection)
        assertTrue(loaded.favoritesOnly)
        assertNull(loaded.selectedTagId)
    }

    @Test
    fun session_store_defaults_optional_fields_when_only_query_is_persisted() {
        val file = InMemoryPreferenceFile()
        val prefs = preferences(file)
        prefs.putString("session_query", "alpha", "写入测试会话失败")

        val loaded = requireNotNull(SharedPreferencesSearchSessionStore(prefs).load())
        assertEquals("alpha", loaded.query)
        assertEquals(MediaSearchFilter.ALL, loaded.filter)
        assertEquals(false, loaded.favoritesOnly)
        assertNull(loaded.selectedTagId)
        assertEquals(MediaSearchPolicy.DEFAULT_SORT_FIELD, loaded.sortField)
        assertEquals(MediaSearchPolicy.DEFAULT_SORT_DIRECTION, loaded.sortDirection)
    }
}
