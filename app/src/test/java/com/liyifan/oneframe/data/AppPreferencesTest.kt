/*
[INPUT]: 依赖 JUnit 4、主源码 data.AppPreferences/PreferenceFile/PreferenceEditor、data.LyricsAssociationStore/SubtitleAssociationStore/AuthorizedSubtitleTreeStore、domain.SubtitleAssociation 与 util.AppLog
[OUTPUT]: 导出 AppPreferencesTest（惰性获取只触发一次、apply 异步与 commit 同步语义、类型读写与默认回退、remove/removeAll/clear、readAll/replaceAll/putStringSet 与失败安全降级、IO 读写 helper、异常记录 AppLog 与安全降级、歌词/字幕关联存储与授权目录树存储经注入假偏好后端可替换，9 个用例）
[POS]: test/data 的 SharedPreferences 统一封装纯 JVM 单测。通过内存假后端验证延迟获取、提交语义、异常日志与领域 store 的可替换测试能力。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import com.liyifan.oneframe.domain.SubtitleAssociation
import com.liyifan.oneframe.util.AppLog
import com.liyifan.oneframe.util.AppLogWriter
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppPreferencesTest {
    private class FakeEditor(private val file: FakePreferenceFile) : PreferenceEditor {
        private val mutations = mutableListOf<(MutableMap<String, Any>) -> Unit>()
        private var clearRequested = false
        var commitResult: Boolean = true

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
            file.applyError?.let { throw it }
            commitMutations()
        }

        override fun commit(): Boolean {
            file.commitCount++
            file.commitError?.let { throw it }
            if (!commitResult || file.failCommit) return false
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
        var applyCount = 0
        var commitCount = 0
        var readError: Exception? = null
        var editError: Exception? = null
        var applyError: Exception? = null
        var commitError: Exception? = null
        var failCommit: Boolean = false
        var lastEditor: FakeEditor? = null

        private fun <T> throwingAware(block: () -> T): T {
            readError?.let { throw it }
            return block()
        }

        override fun getString(key: String, defaultValue: String?): String? = throwingAware { values[key] as? String ?: defaultValue }

        override fun getBoolean(key: String, defaultValue: Boolean): Boolean = throwingAware { values[key] as? Boolean ?: defaultValue }

        override fun getLong(key: String, defaultValue: Long): Long = throwingAware { values[key] as? Long ?: defaultValue }

        override fun getInt(key: String, defaultValue: Int): Int = throwingAware { values[key] as? Int ?: defaultValue }

        override fun getFloat(key: String, defaultValue: Float): Float = throwingAware { values[key] as? Float ?: defaultValue }

        override fun contains(key: String): Boolean = throwingAware { values.containsKey(key) }

        override fun all(): Map<String, Any?> = throwingAware { values.toMap() }

        override fun edit(): PreferenceEditor {
            editError?.let { throw it }
            return FakeEditor(this).also { lastEditor = it }
        }
    }

    private fun preferences(file: FakePreferenceFile): AppPreferences = AppPreferences(fileProvider = { file }, tag = "AppPreferencesTest")

    @Test
    fun backend_is_obtained_lazily_once_on_first_access() {
        var calls = 0
        val file = FakePreferenceFile()
        val prefs = AppPreferences(fileProvider = {
            calls++
            file
        }, tag = "LazyTest")
        assertEquals(0, calls)
        val fallback: String? = "fallback"
        assertEquals("fallback", prefs.readString("missing", fallback))
        assertEquals(1, calls)
        assertTrue(prefs.getBoolean("missing", true))
        assertTrue(prefs.contains("missing").not())
        assertEquals(1, calls)
    }

    @Test
    fun apply_is_default_and_commit_is_available_for_synchronous_writes() {
        val file = FakePreferenceFile()
        val prefs = preferences(file)

        assertTrue(prefs.putString("string", "value", "写入字符串失败"))
        assertTrue(prefs.putBoolean("boolean", true, "写入布尔失败"))
        assertTrue(prefs.putLong("long", 7L, "写入长整型失败"))
        assertTrue(prefs.putInt("int", 9, "写入整型失败"))
        assertTrue(prefs.putFloat("float", 1.5f, "写入浮点失败"))
        assertEquals("value", file.values["string"])
        assertEquals(5, file.applyCount)
        assertEquals(0, file.commitCount)

        assertTrue(
            prefs.edit("同步写入失败")
                .putString("committed", "yes")
                .putInt("committed_int", 3)
                .commit(),
        )
        assertEquals(1, file.commitCount)
        assertEquals("yes", file.values["committed"])
        assertEquals(3, file.values["committed_int"])
    }

    @Test
    fun remove_remove_all_and_clear_preserve_expected_semantics() {
        val file = FakePreferenceFile()
        val prefs = preferences(file)
        file.values["a"] = "1"
        file.values["b"] = "2"
        file.values["c"] = "3"

        assertTrue(prefs.remove("a", "删除失败"))
        assertFalse(file.values.containsKey("a"))

        assertTrue(prefs.removeAll(listOf("b", "missing"), "批量删除失败"))
        assertFalse(file.values.containsKey("b"))
        assertEquals("3", file.values["c"])

        val untouched = FakePreferenceFile()
        var providerCalls = 0
        val lazyPrefs = AppPreferences(fileProvider = {
            providerCalls++
            untouched
        }, tag = "EmptyTest")
        assertTrue(lazyPrefs.removeAll(emptyList(), "空删除失败"))
        assertEquals(0, providerCalls)

        assertTrue(prefs.clear("清空失败", synchronous = true))
        assertTrue(file.values.isEmpty())
        assertEquals(1, file.commitCount)
    }

    @Test
    fun type_reads_return_defaults_and_throw_safe_on_errors_with_app_log() {
        val logged = mutableListOf<String>()
        AppLog.installWriterForTest(
            AppLogWriter { _, tag, message, _ -> logged += "$tag:$message" },
        )
        try {
            val file = FakePreferenceFile()
            val prefs = preferences(file)
            file.values["string"] = "value"
            file.values["boolean"] = true
            file.values["long"] = 42L
            file.values["int"] = 5
            file.values["float"] = 2.5f
            val defaultString: String? = "default"
            assertEquals("value", prefs.readString("string", defaultString))
            assertTrue(prefs.getBoolean("boolean", false))
            assertEquals(42L, prefs.getLong("long", 0L))
            assertEquals(5, prefs.getInt("int", 0))
            assertEquals(2.5f, prefs.getFloat("float", 0f), 0f)
            assertTrue(prefs.contains("string"))

            file.readError = IllegalStateException("read boom")
            assertEquals("default", prefs.readString("string", defaultString))
            assertNull(prefs.getString("string", "读取失败"))
            assertTrue(prefs.getBoolean("boolean", true))
            assertEquals(7L, prefs.getLong("long", 7L))
            assertEquals(8, prefs.getInt("int", 8))
            assertEquals(1.25f, prefs.getFloat("float", 1.25f), 0f)
            assertFalse(prefs.contains("string"))
            assertTrue(logged.any { it.contains("AppPreferencesTest:读取偏好失败 key=string") })

            logged.clear()
            file.readError = null
            file.editError = IllegalStateException("edit boom")
            assertFalse(prefs.putString("k", "v", "写入失败"))
            assertFalse(prefs.edit("清空失败").clear().commit())
            assertTrue(logged.any { it.contains("AppPreferencesTest:写入失败") })
            assertTrue(logged.any { it.contains("AppPreferencesTest:清空失败") })

            logged.clear()
            file.editError = null
            file.applyError = IllegalStateException("apply boom")
            assertFalse(prefs.putString("k", "v", "异步提交失败"))
            assertTrue(logged.any { it.contains("AppPreferencesTest:异步提交失败") })
            file.applyError = null
            file.commitError = IllegalStateException("commit boom")
            assertFalse(prefs.edit("同步提交失败").putString("k", "v").commit())
            assertTrue(logged.any { it.contains("AppPreferencesTest:同步提交失败") })
        } finally {
            AppLog.installWriterForTest(null)
        }
    }

    @Test
    fun io_helpers_run_on_io_dispatcher_and_keep_apply_commit_semantics() = runBlocking {
        val file = FakePreferenceFile()
        val prefs = preferences(file)
        var readThread = ""
        val loaded = prefs.readOnIo("读取失败", fallback = "fallback") { backend ->
            readThread = Thread.currentThread().name
            backend.getString("missing", "fallback")
        }
        assertEquals("fallback", loaded)
        assertTrue(readThread.isNotEmpty())

        assertTrue(
            prefs.editOnIo("异步保存失败") { editor ->
                editor.putString("io_key", "value")
            },
        )
        assertEquals("value", file.values["io_key"])
        assertEquals(0, file.commitCount)

        assertTrue(
            prefs.editOnIo("同步保存失败", synchronous = true) { editor ->
                editor.putString("io_commit_key", "committed")
            },
        )
        assertEquals("committed", file.values["io_commit_key"])
        assertEquals(1, file.commitCount)
    }

    @Test
    fun lyrics_and_subtitle_stores_accept_injected_preferences_for_tests() {
        val lyricsFile = FakePreferenceFile()
        val lyrics = LyricsAssociationStore(preferences(lyricsFile))
        assertNull(lyrics.get("content://media/1"))
        assertTrue(lyrics.put("content://media/1", "content://lyrics/1"))
        assertEquals("content://lyrics/1", lyrics.get("content://media/1"))
        assertFalse(lyrics.isAutoMatchDismissed("content://media/1"))
        lyrics.removeByUser("content://media/1")
        assertNull(lyrics.get("content://media/1"))
        assertTrue(lyrics.isAutoMatchDismissed("content://media/1"))
        assertTrue(lyrics.put("content://media/1", "content://lyrics/2"))
        assertFalse(lyrics.isAutoMatchDismissed("content://media/1"))
        lyrics.removeAll(listOf("content://media/1"))
        assertNull(lyrics.get("content://media/1"))
        assertTrue(lyricsFile.values.isEmpty())

        val subtitleFile = FakePreferenceFile()
        val subtitles = SubtitleAssociationStore(preferences(subtitleFile))
        val association = SubtitleAssociation(
            uri = "content://subtitles/1.srt",
            mimeType = "application/x-subrip",
            language = "zh",
            label = "中文",
        )
        assertNull(subtitles.get("content://media/2"))
        assertTrue(subtitles.put("content://media/2", association))
        assertEquals(association, subtitles.get("content://media/2"))
        subtitles.removeByUser("content://media/2")
        assertNull(subtitles.get("content://media/2"))
        assertTrue(subtitles.isAutoMatchDismissed("content://media/2"))
        subtitles.removeAll(listOf("content://media/2"))
        assertTrue(subtitleFile.values.isEmpty())
    }

    @Test
    fun authorized_subtitle_tree_store_lists_adds_dedupes_and_rejects_invalid_uris() {
        val file = FakePreferenceFile()
        val store = AuthorizedSubtitleTreeStore(preferences(file))
        assertTrue(store.listTrees().isEmpty())
        assertTrue(store.addTree("content://com.android.externalstorage.documents/tree/primary%3AMovies"))
        assertTrue(store.addTree(" content://com.android.externalstorage.documents/tree/primary%3AMusic "))
        assertTrue(store.addTree("content://com.android.externalstorage.documents/tree/primary%3AMovies"))
        assertEquals(
            listOf(
                "content://com.android.externalstorage.documents/tree/primary%3AMovies",
                "content://com.android.externalstorage.documents/tree/primary%3AMusic",
            ),
            store.listTrees(),
        )
        assertFalse(store.addTree("   "))
        assertFalse(store.addTree("tree/primary%3AMovies\ninjected"))
        assertFalse(store.addTree("tree/primary\u0000Movies"))
        assertEquals(2, store.listTrees().size)
    }

    @Test
    fun authorized_subtitle_tree_store_removes_trees_and_publishes_observable_list() {
        val file = FakePreferenceFile()
        val store = AuthorizedSubtitleTreeStore(preferences(file))
        val movies = "content://com.android.externalstorage.documents/tree/primary%3AMovies"
        val music = "content://com.android.externalstorage.documents/tree/primary%3AMusic"
        assertTrue(store.trees.value.isEmpty())
        assertTrue(store.addTree(movies))
        assertTrue(store.addTree(music))
        assertEquals(listOf(movies, music), store.trees.value)
        assertTrue(store.removeTree(music))
        assertEquals(listOf(movies), store.trees.value)
        assertTrue(store.removeTree("content://missing"))
        assertTrue(store.removeTree(movies))
        assertTrue(store.trees.value.isEmpty())
        assertTrue(store.listTrees().isEmpty())
    }

    @Test
    fun read_all_and_replace_all_roundtrip_all_types_with_commit_and_apply_modes() {
        val file = FakePreferenceFile()
        val prefs = preferences(file)
        file.values["stale"] = "old"
        file.values["set"] = setOf("x")
        val before = requireNotNull(prefs.readAll("读取全部失败"))
        assertEquals("old", before["stale"])
        assertEquals(setOf("x"), before["set"])

        val replacement = linkedMapOf<String, Any?>(
            "string" to "value",
            "boolean" to true,
            "int" to 7,
            "long" to 9L,
            "float" to 1.5f,
            "set" to setOf("a", "b"),
        )
        assertTrue(prefs.replaceAll(replacement, "写回失败"))
        assertEquals(1, file.commitCount)
        assertEquals(replacement, file.values.toMap())

        assertTrue(prefs.replaceAll(mapOf("async" to "yes"), "异步写回失败", synchronous = false))
        assertEquals(1, file.applyCount)
        assertEquals(1, file.commitCount)
        assertEquals("yes", file.values["async"])
        assertTrue(prefs.edit("写入集合失败").putStringSet("extraSet", setOf("c")).commit())
        assertEquals(setOf("c"), file.values["extraSet"])
    }

    @Test
    fun read_all_and_replace_all_failures_are_logged_safe_and_do_not_clear_values() {
        val logged = mutableListOf<String>()
        AppLog.installWriterForTest(AppLogWriter { _, _, message, _ -> logged += message })
        try {
            val file = FakePreferenceFile()
            val prefs = preferences(file)
            file.values["keep"] = "value"
            file.readError = IllegalStateException("read boom")
            assertNull(prefs.readAll("读取全部失败"))
            assertTrue(logged.any { it.contains("读取全部失败") })

            file.readError = null
            logged.clear()
            assertFalse(prefs.replaceAll(mapOf("bad" to Any()), "不支持类型失败"))
            assertFalse(prefs.replaceAll(mapOf("badSet" to setOf(1)), "非字符串集合失败"))
            assertTrue(logged.any { it.contains("不支持类型失败") })
            assertTrue(logged.any { it.contains("非字符串集合失败") })
            assertEquals("value", file.values["keep"])
            assertEquals(0, file.commitCount)

            logged.clear()
            file.failCommit = true
            assertFalse(prefs.replaceAll(mapOf("keep" to "next"), "同步提交失败"))
            assertTrue(logged.any { it.contains("同步提交失败") })
            assertEquals("value", file.values["keep"])
        } finally {
            AppLog.installWriterForTest(null)
        }
    }
}
