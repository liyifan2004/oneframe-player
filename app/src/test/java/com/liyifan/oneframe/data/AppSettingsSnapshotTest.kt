/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、ApplicationProvider）、Room.inMemoryDatabaseBuilder、kotlinx.coroutines（runBlocking、withTimeoutOrNull、flow.first）、主源码 data（AppLanguageStore、AppPreferences、AppSettingsRepository、MediaLibraryDatabase、PreferenceEditor、PreferenceFile、RawSettingsSnapshot、RawSettingsSnapshotStore、SettingsSnapshotCodec）与 data.undo（UndoRepository、UndoResult、UndoSnapshotKind）与 domain（AppAccentId、AppAppearance、AppAppearancePolicy、AppThemeMode、AppLanguage、AppSettings、SettingsCodec）
[OUTPUT]: 导出 AppSettingsSnapshotTest（恢复默认设置可撤销并还原未知键与语言、重启新建仓库实例后仍可撤销、重置失败不产生记录、快照解析与写回失败保持原值并向 StateFlow 恢复成功、Context 快照存储第二文件写失败回滚成功、回滚失败记录日志、拒绝不支持类型与非字符串集合、恢复器抛异常返回 false、捕获读失败中止重置不留记录、恢复读原值失败不改偏好、撤销日志写入失败回滚偏好、回滚失败记录日志，12 个用例）
[POS]: test/data 的设置快照与可撤销重置测试。用真实 SharedPreferences/Room 与可注入假后端验证 app_settings 全部键类型无损往返、语言小文件恢复、失败回滚与跨实例恢复。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.data.undo.UndoOffer
import com.liyifan.oneframe.data.undo.UndoRepository
import com.liyifan.oneframe.data.undo.UndoResult
import com.liyifan.oneframe.data.undo.UndoSnapshotKind
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppAppearancePolicy
import com.liyifan.oneframe.domain.AppLanguage
import com.liyifan.oneframe.domain.AppSettings
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.SettingsCodec
import com.liyifan.oneframe.util.AppLog
import com.liyifan.oneframe.util.AppLogWriter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class AppSettingsSnapshotTest {
    private lateinit var context: Context
    private lateinit var database: MediaLibraryDatabase
    private lateinit var undoRepository: UndoRepository
    private lateinit var settingsRepository: AppSettingsRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        AppLanguageStore.resetForTest()
        clearPreferences()
        database = Room.inMemoryDatabaseBuilder(context, MediaLibraryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        undoRepository = UndoRepository(database)
        settingsRepository = AppSettingsRepository(context)
        undoRepository.registerSnapshotRestorer(UndoSnapshotKind.APP_SETTINGS) { payload ->
            check(settingsRepository.restoreRawSnapshot(payload)) { "restore settings snapshot failed" }
        }
    }

    @After
    fun tearDown() {
        database.close()
        AppLanguageStore.resetForTest()
    }

    @Test
    fun reset_to_defaults_undoable_restores_unknown_keys_types_and_language() = runBlocking {
        settingsRepository.setAppearance(AppAppearance(AppThemeMode.DARK, AppAccentId.BERRY))
        settingsRepository.setHapticsEnabled(false)
        settingsRepository.setAppLanguage(AppLanguage.ENGLISH)
        val rawSettings = context.getSharedPreferences(SettingsCodec.PREFERENCES_NAME, Context.MODE_PRIVATE)
        rawSettings.edit()
            .putString("unknown_text", "raw")
            .putBoolean("unknown_bool", true)
            .putInt("unknown_int", 7)
            .putLong("unknown_long", 9L)
            .putFloat("unknown_float", 1.5f)
            .putStringSet("unknown_set", setOf("a", "b"))
            .commit()
        val before = settingsRepository.snapshot()
        val smallLanguage = context.getSharedPreferences(AppLanguageStore.PREFERENCES_NAME, Context.MODE_PRIVATE)

        assertTrue(settingsRepository.resetToDefaultsUndoable(undoRepository, "已恢复默认设置"))

        assertEquals(AppSettings(), settingsRepository.snapshot())
        assertTrue(rawSettings.all.isEmpty())
        assertEquals("system", smallLanguage.getString("app_language", null))
        val offer = requireNotNull(undoRepository.pendingRecovery())
        assertEquals("已恢复默认设置", offer.summary)
        assertEquals(AppSettingsRepository.ACTION_RESET_SETTINGS, database.undoLogDao().getById(offer.id)?.action)

        assertEquals(UndoResult.Restored, undoRepository.undo(offer.id))

        assertEquals(before, settingsRepository.snapshot())
        assertEquals(AppLanguage.ENGLISH, AppLanguageStore.current(context))
        assertEquals("en", smallLanguage.getString("app_language", null))
        assertEquals("dark", rawSettings.getString(AppAppearancePolicy.KEY_THEME_MODE, null))
        assertEquals("berry", rawSettings.getString(AppAppearancePolicy.KEY_ACCENT, null))
        assertEquals("raw", rawSettings.getString("unknown_text", null))
        assertEquals(true, rawSettings.getBoolean("unknown_bool", false))
        assertEquals(7, rawSettings.getInt("unknown_int", 0))
        assertEquals(9L, rawSettings.getLong("unknown_long", 0L))
        assertEquals(1.5f, rawSettings.getFloat("unknown_float", 0f), 0f)
        assertEquals(setOf("a", "b"), rawSettings.getStringSet("unknown_set", null))
        assertTrue(rawSettings.all["unknown_int"] is Int)
        assertTrue(rawSettings.all["unknown_long"] is Long)
    }

    @Test
    fun reset_to_defaults_undoable_is_recoverable_after_restart() = runBlocking {
        settingsRepository.setAppearance(AppAppearance(AppThemeMode.DARK, AppAccentId.BERRY))
        settingsRepository.setAppLanguage(AppLanguage.ENGLISH)
        assertTrue(settingsRepository.resetToDefaultsUndoable(undoRepository, "已恢复默认设置"))
        val offer = requireNotNull(undoRepository.pendingRecovery())

        val restartedSettings = AppSettingsRepository(context)
        val restartedUndo = UndoRepository(database)
        restartedUndo.registerSnapshotRestorer(UndoSnapshotKind.APP_SETTINGS) { payload ->
            check(restartedSettings.restoreRawSnapshot(payload)) { "restore settings snapshot failed" }
        }

        assertEquals(listOf(offer), restartedUndo.pendingRecoveries())
        assertEquals(UndoResult.Restored, restartedUndo.undo(offer.id))
        assertEquals(AppAppearance(AppThemeMode.DARK, AppAccentId.BERRY), restartedSettings.snapshot().appearance)
        assertEquals(AppLanguage.ENGLISH, restartedSettings.snapshot().appLanguage)
        val rawSettings = context.getSharedPreferences(SettingsCodec.PREFERENCES_NAME, Context.MODE_PRIVATE)
        assertEquals("dark", rawSettings.getString(AppAppearancePolicy.KEY_THEME_MODE, null))
        assertEquals("berry", rawSettings.getString(AppAppearancePolicy.KEY_ACCENT, null))
        assertEquals("en", rawSettings.getString(SettingsCodec.KEY_APP_LANGUAGE, null))
    }

    @Test
    fun reset_to_defaults_undoable_creates_no_record_when_clear_fails() = runBlocking {
        val file = FakePreferenceFile()
        val store = FakeRawSnapshotStore(
            RawSettingsSnapshot(
                settings = linkedMapOf(AppAppearancePolicy.KEY_THEME_MODE to "dark", AppAppearancePolicy.KEY_ACCENT to "berry"),
                language = linkedMapOf("app_language" to "en"),
            ),
        )
        val repository = AppSettingsRepository(
            preferences = AppPreferences(fileProvider = { file }, tag = "AppSettingsSnapshotTest"),
            languageSync = {},
            rawSnapshotStore = store,
        )
        repository.setAppearance(AppAppearance(AppThemeMode.DARK, AppAccentId.BERRY))
        file.commitResult = false

        assertFalse(repository.resetToDefaultsUndoable(undoRepository, "已恢复默认设置"))

        assertNull(undoRepository.pendingRecovery())
        val leakedOffer: UndoOffer? = withTimeoutOrNull(100) { undoRepository.offers.first() }
        assertNull(leakedOffer)
        assertEquals(AppAppearance(AppThemeMode.DARK, AppAccentId.BERRY), repository.snapshot().appearance)
    }

    @Test
    fun restore_raw_snapshot_failure_keeps_original_state_and_success_refreshes_state() = runBlocking {
        val file = FakePreferenceFile()
        val synced = mutableListOf<AppLanguage>()
        val store = FakeRawSnapshotStore(
            RawSettingsSnapshot(
                settings = linkedMapOf(
                    AppAppearancePolicy.KEY_THEME_MODE to "dark",
                    AppAppearancePolicy.KEY_ACCENT to "amber",
                    SettingsCodec.KEY_APP_LANGUAGE to "zh",
                ),
                language = linkedMapOf("app_language" to "zh"),
            ),
        )
        val repository = AppSettingsRepository(
            preferences = AppPreferences(fileProvider = { file }, tag = "AppSettingsSnapshotTest"),
            languageSync = { language -> synced += language },
            rawSnapshotStore = store,
        )
        repository.setAppearance(AppAppearance(AppThemeMode.DARK, AppAccentId.BERRY))

        assertFalse(repository.restoreRawSnapshot("not json"))
        assertEquals(0, store.restoreCount)
        assertEquals(AppAppearance(AppThemeMode.DARK, AppAccentId.BERRY), repository.snapshot().appearance)

        store.restoreResult = false
        val payload = repository.captureRawSnapshot()
        assertFalse(repository.restoreRawSnapshot(payload))
        assertEquals(AppAppearance(AppThemeMode.DARK, AppAccentId.BERRY), repository.snapshot().appearance)
        assertEquals(listOf(AppLanguage.SYSTEM), synced)

        store.restoreResult = true
        store.onRestore = { snapshot ->
            file.values.clear()
            file.values.putAll(snapshot.settings)
        }
        assertTrue(repository.restoreRawSnapshot(payload))
        assertEquals(AppAppearance(AppThemeMode.DARK, AppAccentId.AMBER), repository.snapshot().appearance)
        assertEquals(AppLanguage.CHINESE, repository.snapshot().appLanguage)
        assertEquals(listOf(AppLanguage.SYSTEM, AppLanguage.CHINESE), synced)

        val withoutStore = AppSettingsRepository(
            preferences = AppPreferences(fileProvider = { file }, tag = "AppSettingsSnapshotTest"),
            languageSync = {},
        )
        assertTrue(runCatching { withoutStore.captureRawSnapshot() }.exceptionOrNull() is IllegalArgumentException)
        assertFalse(withoutStore.restoreRawSnapshot(SettingsSnapshotCodec.encode(store.snapshot)))
    }

    @Test
    fun context_snapshot_store_rolls_back_both_files_when_language_write_fails() {
        val settingsFile = FakePreferenceFile().apply {
            values[AppAppearancePolicy.KEY_THEME_MODE] = "light"
            values["keep"] = "orig"
        }
        val languageFile = FakePreferenceFile().apply { values["app_language"] = "en" }
        val store = ContextRawSettingsSnapshotStore(
            AppPreferences(fileProvider = { settingsFile }, tag = "store-settings"),
            AppPreferences(fileProvider = { languageFile }, tag = "store-language"),
        )
        val originalSettings = settingsFile.values.toMap()
        val originalLanguage = languageFile.values.toMap()
        languageFile.failCommitCount = 1

        val restored = store.restore(
            RawSettingsSnapshot(
                settings = linkedMapOf(AppAppearancePolicy.KEY_THEME_MODE to "dark", AppAppearancePolicy.KEY_ACCENT to "berry", "new" to setOf("a")),
                language = linkedMapOf("app_language" to "zh"),
            ),
        )

        assertFalse(restored)
        assertEquals(originalSettings, settingsFile.values.toMap())
        assertEquals(originalLanguage, languageFile.values.toMap())
    }

    @Test
    fun context_snapshot_store_logs_when_rollback_also_fails() {
        val logged = mutableListOf<String>()
        AppLog.installWriterForTest(AppLogWriter { _, _, message, _ -> logged += message })
        try {
            val settingsFile = FakePreferenceFile().apply {
                values[AppAppearancePolicy.KEY_THEME_MODE] = "light"
            }
            val languageFile = FakePreferenceFile().apply { values["app_language"] = "en" }
            val store = ContextRawSettingsSnapshotStore(
                AppPreferences(fileProvider = { settingsFile }, tag = "store-settings"),
                AppPreferences(fileProvider = { languageFile }, tag = "store-language"),
            )
            languageFile.failCommitCount = 2

            val restored = store.restore(
                RawSettingsSnapshot(
                    settings = linkedMapOf(AppAppearancePolicy.KEY_THEME_MODE to "dark", AppAppearancePolicy.KEY_ACCENT to "berry"),
                    language = linkedMapOf("app_language" to "zh"),
                ),
            )

            assertFalse(restored)
            assertTrue(logged.any { it == "回滚设置快照失败" })
            assertEquals("light", settingsFile.values[AppAppearancePolicy.KEY_THEME_MODE])
        } finally {
            AppLog.installWriterForTest(null)
        }
    }

    @Test
    fun context_snapshot_store_rejects_unsupported_values_and_non_string_sets() {
        val settingsFile = FakePreferenceFile().apply { values["keep"] = "orig" }
        val languageFile = FakePreferenceFile().apply { values["app_language"] = "en" }
        val store = ContextRawSettingsSnapshotStore(
            AppPreferences(fileProvider = { settingsFile }, tag = "store-settings"),
            AppPreferences(fileProvider = { languageFile }, tag = "store-language"),
        )
        val originalSettings = settingsFile.values.toMap()
        val originalLanguage = languageFile.values.toMap()

        assertFalse(
            store.restore(RawSettingsSnapshot(settings = mapOf("bad" to Any()), language = emptyMap())),
        )
        assertFalse(
            store.restore(RawSettingsSnapshot(settings = mapOf("badSet" to setOf(1)), language = emptyMap())),
        )

        assertEquals(originalSettings, settingsFile.values.toMap())
        assertEquals(originalLanguage, languageFile.values.toMap())
    }

    @Test
    fun restore_raw_snapshot_returns_false_when_store_restore_throws() = runBlocking {
        val file = FakePreferenceFile()
        val store = FakeRawSnapshotStore(
            RawSettingsSnapshot(
                settings = linkedMapOf(AppAppearancePolicy.KEY_THEME_MODE to "dark", AppAppearancePolicy.KEY_ACCENT to "amber"),
                language = emptyMap(),
            ),
        )
        store.throwOnRestore = true
        val repository = AppSettingsRepository(
            preferences = AppPreferences(fileProvider = { file }, tag = "AppSettingsSnapshotTest"),
            languageSync = {},
            rawSnapshotStore = store,
        )
        repository.setAppearance(AppAppearance(AppThemeMode.DARK, AppAccentId.BERRY))
        val payload = repository.captureRawSnapshot()

        assertFalse(repository.restoreRawSnapshot(payload))
        assertEquals(AppAppearance(AppThemeMode.DARK, AppAccentId.BERRY), repository.snapshot().appearance)
    }

    @Test
    fun capture_raw_snapshot_read_failure_aborts_reset_without_record_or_changes() = runBlocking {
        val settingsFile = FakePreferenceFile()
        val languageFile = FakePreferenceFile()
        val settingsPreferences = AppPreferences(fileProvider = { settingsFile }, tag = "store-settings")
        val store = ContextRawSettingsSnapshotStore(
            settingsPreferences,
            AppPreferences(fileProvider = { languageFile }, tag = "store-language"),
        )
        val repository = AppSettingsRepository(
            preferences = settingsPreferences,
            languageSync = {},
            rawSnapshotStore = store,
        )
        repository.setAppearance(AppAppearance(AppThemeMode.DARK, AppAccentId.BERRY))

        settingsFile.readError = IllegalStateException("read boom")
        assertFalse(repository.resetToDefaultsUndoable(undoRepository, "已恢复默认设置"))
        assertNull(undoRepository.pendingRecovery())
        val firstLeak: UndoOffer? = withTimeoutOrNull(100) { undoRepository.offers.first() }
        assertNull(firstLeak)
        assertEquals(AppAppearance(AppThemeMode.DARK, AppAccentId.BERRY), repository.snapshot().appearance)
        assertEquals("dark", settingsFile.values[AppAppearancePolicy.KEY_THEME_MODE])

        settingsFile.readError = null
        languageFile.readError = IllegalStateException("language read boom")
        assertFalse(repository.resetToDefaultsUndoable(undoRepository, "已恢复默认设置"))
        assertNull(undoRepository.pendingRecovery())
        assertEquals(AppAppearance(AppThemeMode.DARK, AppAccentId.BERRY), repository.snapshot().appearance)
        assertEquals("dark", settingsFile.values[AppAppearancePolicy.KEY_THEME_MODE])
    }

    @Test
    fun restore_raw_snapshot_read_failure_keeps_original_preferences_untouched() {
        val settingsFile = FakePreferenceFile().apply {
            values[AppAppearancePolicy.KEY_THEME_MODE] = "dark"
            values[AppAppearancePolicy.KEY_ACCENT] = "berry"
        }
        val languageFile = FakePreferenceFile().apply { values["app_language"] = "en" }
        val store = ContextRawSettingsSnapshotStore(
            AppPreferences(fileProvider = { settingsFile }, tag = "store-settings"),
            AppPreferences(fileProvider = { languageFile }, tag = "store-language"),
        )
        val target = RawSettingsSnapshot(
            settings = linkedMapOf(AppAppearancePolicy.KEY_THEME_MODE to "light"),
            language = linkedMapOf("app_language" to "zh"),
        )

        settingsFile.readError = IllegalStateException("settings read boom")
        assertFalse(store.restore(target))
        assertEquals("dark", settingsFile.values[AppAppearancePolicy.KEY_THEME_MODE])
        assertEquals("en", languageFile.values["app_language"])

        settingsFile.readError = null
        languageFile.readError = IllegalStateException("language read boom")
        assertFalse(store.restore(target))
        assertEquals("dark", settingsFile.values[AppAppearancePolicy.KEY_THEME_MODE])
        assertEquals("en", languageFile.values["app_language"])
    }

    @Test
    fun reset_to_defaults_undoable_restores_preferences_when_undo_log_write_fails() = runBlocking {
        settingsRepository.setAppearance(AppAppearance(AppThemeMode.DARK, AppAccentId.BERRY))
        settingsRepository.setAppLanguage(AppLanguage.ENGLISH)
        val rawSettings = context.getSharedPreferences(SettingsCodec.PREFERENCES_NAME, Context.MODE_PRIVATE)
        rawSettings.edit().putString("unknown_key", "keep").commit()
        database.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER undo_log_insert_fail BEFORE INSERT ON undo_log " +
                "BEGIN SELECT RAISE(ABORT, 'undo insert failed'); END",
        )

        assertFalse(settingsRepository.resetToDefaultsUndoable(undoRepository, "已恢复默认设置"))

        assertNull(undoRepository.pendingRecovery())
        assertEquals(AppAppearance(AppThemeMode.DARK, AppAccentId.BERRY), settingsRepository.snapshot().appearance)
        assertEquals(AppLanguage.ENGLISH, settingsRepository.snapshot().appLanguage)
        assertEquals("dark", rawSettings.getString(AppAppearancePolicy.KEY_THEME_MODE, null))
        assertEquals("berry", rawSettings.getString(AppAppearancePolicy.KEY_ACCENT, null))
        assertEquals("keep", rawSettings.getString("unknown_key", null))
        assertEquals("en", rawSettings.getString(SettingsCodec.KEY_APP_LANGUAGE, null))
        assertEquals(AppLanguage.ENGLISH, AppLanguageStore.current(context))
    }

    @Test
    fun reset_to_defaults_undoable_logs_when_rollback_after_log_failure_fails() = runBlocking {
        val logged = mutableListOf<String>()
        AppLog.installWriterForTest(AppLogWriter { _, _, message, _ -> logged += message })
        try {
            val file = FakePreferenceFile()
            val store = FakeRawSnapshotStore(
                RawSettingsSnapshot(
                    settings = linkedMapOf(AppAppearancePolicy.KEY_THEME_MODE to "dark", AppAppearancePolicy.KEY_ACCENT to "berry"),
                    language = linkedMapOf("app_language" to "en"),
                ),
            )
            store.restoreResult = false
            val repository = AppSettingsRepository(
                preferences = AppPreferences(fileProvider = { file }, tag = "AppSettingsSnapshotTest"),
                languageSync = {},
                rawSnapshotStore = store,
            )
            repository.setAppearance(AppAppearance(AppThemeMode.DARK, AppAccentId.BERRY))
            database.openHelper.writableDatabase.execSQL(
                "CREATE TRIGGER undo_log_insert_fail BEFORE INSERT ON undo_log " +
                    "BEGIN SELECT RAISE(ABORT, 'undo insert failed'); END",
            )

            assertFalse(repository.resetToDefaultsUndoable(undoRepository, "已恢复默认设置"))

            assertTrue(logged.any { it == "回滚默认设置快照失败" })
            assertNull(undoRepository.pendingRecovery())
        } finally {
            AppLog.installWriterForTest(null)
        }
    }

    private fun clearPreferences() {
        context.getSharedPreferences(SettingsCodec.PREFERENCES_NAME, Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences(AppLanguageStore.PREFERENCES_NAME, Context.MODE_PRIVATE).edit().clear().commit()
    }

    private class FakeEditor(private val file: FakePreferenceFile) : PreferenceEditor {
        private val mutations = mutableListOf<(MutableMap<String, Any?>) -> Unit>()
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
            commitMutations()
        }

        override fun commit(): Boolean {
            if (!file.commitResult) return false
            if (file.failCommitCount > 0) {
                file.failCommitCount--
                return false
            }
            commitMutations()
            return true
        }

        private fun commitMutations() {
            if (clearRequested) file.values.clear()
            for (mutation in mutations) mutation(file.values)
        }
    }

    private class FakePreferenceFile : PreferenceFile {
        val values = mutableMapOf<String, Any?>()
        var readError: Exception? = null
        var commitResult: Boolean = true
        var failCommitCount: Int = 0

        override fun getString(key: String, defaultValue: String?): String? = values[key] as? String ?: defaultValue

        override fun getBoolean(key: String, defaultValue: Boolean): Boolean = values[key] as? Boolean ?: defaultValue

        override fun getLong(key: String, defaultValue: Long): Long = values[key] as? Long ?: defaultValue

        override fun getInt(key: String, defaultValue: Int): Int = values[key] as? Int ?: defaultValue

        override fun getFloat(key: String, defaultValue: Float): Float = values[key] as? Float ?: defaultValue

        override fun contains(key: String): Boolean = values.containsKey(key)

        override fun all(): Map<String, Any?> = readError?.let { throw it } ?: values.toMap()

        override fun edit(): PreferenceEditor = FakeEditor(this)
    }

    private class FakeRawSnapshotStore(
        var snapshot: RawSettingsSnapshot,
    ) : RawSettingsSnapshotStore {
        var restoreResult: Boolean = true
        var restoreCount: Int = 0
        var throwOnRestore: Boolean = false
        var onRestore: (RawSettingsSnapshot) -> Unit = {}

        override fun capture(): RawSettingsSnapshot = snapshot

        override fun restore(snapshot: RawSettingsSnapshot): Boolean {
            restoreCount++
            if (throwOnRestore) error("store restore boom")
            if (!restoreResult) return false
            this.snapshot = snapshot
            onRestore(snapshot)
            return true
        }
    }
}
