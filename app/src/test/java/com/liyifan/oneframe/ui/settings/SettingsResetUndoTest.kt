/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、ApplicationProvider）、Room.inMemoryDatabaseBuilder、kotlinx.coroutines（ExperimentalCoroutinesApi、flow.first）、kotlinx-coroutines-test（UnconfinedTestDispatcher、runTest）与 testing（MainDispatcherRule、cancelViewModelScopeAndJoin）；依赖主源码 data（AppLanguageStore、AppSettingsRepository、MediaLibraryDatabase、undo.UndoRepository、undo.UndoResult、undo.UndoSnapshotKind）、domain（AppAccentId、AppAppearance、AppThemeMode、AppLanguage、AppSettings）、ui.settings.SettingsResetViewModel、util.withAppLocale 与 R.string 资源

[OUTPUT]: 导出 SettingsResetUndoTest（恢复默认设置成功直接执行并产生带摘要的撤销 offer、撤销还原全部设置与界面语言且无额外结果事件、缺少撤销仓库时失败事件带 isFailure 标记，2 个用例）
[POS]: test/ui/settings 的恢复默认设置 ViewModel + 真实仓库/widget 集成测试（Robolectric 内存 Room + 真实 SharedPreferences）。MainDispatcherRule 默认 StandardTestDispatcher 作 Main，测试体在 runTest 中执行，视图模型 io 调度器注入共享 scheduler 的 UnconfinedTestDispatcher，经 viewModel.state.first { !it.resetting } 等待重置完成；用例结束先 cancelViewModelScopeAndJoin() 再交由 @After 关闭数据库与清理偏好。验证页面 ViewModel 接上数据层可撤销重置后成功由撤销提示承接、撤销真正恢复设置与语言，失败发出 DANGER 失败事件。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.AppLanguageStore
import com.liyifan.oneframe.data.AppSettingsRepository
import com.liyifan.oneframe.data.MediaLibraryDatabase
import com.liyifan.oneframe.data.undo.UndoRepository
import com.liyifan.oneframe.data.undo.UndoResult
import com.liyifan.oneframe.data.undo.UndoSnapshotKind
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppLanguage
import com.liyifan.oneframe.domain.AppSettings
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.MainDispatcherRule
import com.liyifan.oneframe.testing.cancelViewModelScopeAndJoin
import com.liyifan.oneframe.util.withAppLocale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class SettingsResetUndoTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var context: Context
    private lateinit var database: MediaLibraryDatabase
    private lateinit var undoRepository: UndoRepository
    private lateinit var settingsRepository: AppSettingsRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        AppLanguageStore.resetForTest()
        context.getSharedPreferences("app_settings", Context.MODE_PRIVATE).edit().clear().commit()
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
        context.getSharedPreferences("app_settings", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private suspend fun awaitNotResetting(viewModel: SettingsResetViewModel) {
        viewModel.state.first { !it.resetting }
    }

    @Test
    fun reset_executes_directly_posts_undo_offer_and_undo_restores_settings_and_language() = runTest(mainDispatcherRule.testDispatcher) {
        settingsRepository.setAppearance(AppAppearance(AppThemeMode.DARK, AppAccentId.BERRY))

        settingsRepository.setHapticsEnabled(false)
        settingsRepository.setAppLanguage(AppLanguage.ENGLISH)
        val before = settingsRepository.snapshot()
        val expectedSummary = context.applicationContext.withAppLocale().getString(R.string.settings_reset_success)
        val viewModel = SettingsResetViewModel(
            context = context,
            repository = settingsRepository,
            undoRepositoryProvider = { undoRepository },
            dispatcher = UnconfinedTestDispatcher(testScheduler),
        )
        try {
            viewModel.reset()
            awaitNotResetting(viewModel)

            assertFalse(viewModel.state.value.resetting)
            assertTrue("成功不额外发结果事件，由撤销提示承接", viewModel.state.value.events.isEmpty())
            assertEquals(AppSettings(), settingsRepository.snapshot())
            val offer = requireNotNull(undoRepository.pendingRecovery())
            assertEquals(expectedSummary, offer.summary)

            assertEquals(UndoResult.Restored, undoRepository.undo(offer.id))
            assertEquals(before, settingsRepository.snapshot())
            assertEquals(AppLanguage.ENGLISH, AppLanguageStore.current(context))
        } finally {
            viewModel.cancelViewModelScopeAndJoin()
        }
    }

    @Test
    fun reset_without_undo_repository_emits_failure_event_with_is_failure() = runTest(mainDispatcherRule.testDispatcher) {
        settingsRepository.setAppearance(AppAppearance(AppThemeMode.DARK, AppAccentId.BERRY))

        val before = settingsRepository.snapshot()
        val expectedFailure = context.applicationContext.withAppLocale().getString(R.string.settings_reset_failure)
        val viewModel = SettingsResetViewModel(
            context = context,
            repository = settingsRepository,
            undoRepositoryProvider = { null },
            dispatcher = UnconfinedTestDispatcher(testScheduler),
        )
        try {
            viewModel.reset()
            awaitNotResetting(viewModel)

            val state = viewModel.state.value
            assertFalse(state.resetting)
            assertEquals(listOf(expectedFailure), state.events.map { it.message })
            assertEquals(listOf(true), state.events.map { it.isFailure })
            assertEquals("失败时不修改设置", before, settingsRepository.snapshot())
            assertTrue(undoRepository.pendingRecoveries(limit = 10).isEmpty())
        } finally {
            viewModel.cancelViewModelScopeAndJoin()
        }
    }
}
