/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config）、androidx.test.core.app.ApplicationProvider、kotlinx.coroutines.runBlocking；依赖主源码 AppContainer、data.AppLanguageStore、data.undo（UndoRepository、UndoResult）与 domain（AppAccentId、AppAppearance、AppThemeMode、AppSettings）
[OUTPUT]: 导出 AppContainerUndoRepositoryTest（撤销仓库按首次访问延迟创建、重复访问返回同一实例、全新数据库没有待恢复记录、APP_SETTINGS 快照恢复器注册后可撤销恢复默认设置、媒体库仓库带着撤销与软删除依赖构造完成且空库可逆移除不写撤销记录，4 个用例）
[POS]: test 根包的依赖装配测试。锁定 AppContainer 的 undoRepository 与数据库共享同一 Room 实例、只在首次访问时构造，并验证设置快照恢复器已注册到容器撤销仓库；媒体库仓库构造时注入同一撤销仓库、撤销文案与软删除关联账本。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.data.AppLanguageStore
import com.liyifan.oneframe.data.undo.UndoResult
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppSettings
import com.liyifan.oneframe.domain.AppThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class AppContainerUndoRepositoryTest {
    @Before
    fun setUp() {
        AppLanguageStore.resetForTest()
    }

    @After
    fun tearDown() {
        AppLanguageStore.resetForTest()
    }

    @Test
    fun undo_repository_is_created_once_on_first_access() {
        val container = AppContainer(ApplicationProvider.getApplicationContext<Context>())

        val first = container.undoRepository
        val second = container.undoRepository

        assertSame("重复访问必须返回同一实例", first, second)
    }

    @Test
    fun undo_repository_shares_the_container_database() = runBlocking {
        val container = AppContainer(ApplicationProvider.getApplicationContext<Context>())

        val repository = container.undoRepository
        repository.cleanupExpired()

        assertNull("全新数据库不应有待恢复的撤销记录", repository.pendingRecovery())
    }

    @Test
    fun undo_repository_registers_settings_snapshot_restorer() = runBlocking {
        val container = AppContainer(ApplicationProvider.getApplicationContext<Context>())
        val settings = container.settingsRepository
        settings.setAppearance(AppAppearance(AppThemeMode.DARK, AppAccentId.BERRY))

        assertTrue(settings.resetToDefaultsUndoable(container.undoRepository, "已恢复默认设置"))
        assertEquals(AppSettings().appearance, settings.snapshot().appearance)
        val offer = requireNotNull(container.undoRepository.pendingRecovery())
        assertEquals("已恢复默认设置", offer.summary)

        assertEquals(UndoResult.Restored, container.undoRepository.undo(offer.id))
        assertEquals(AppAppearance(AppThemeMode.DARK, AppAccentId.BERRY), settings.snapshot().appearance)
    }

    @Test
    fun media_repository_is_wired_with_undo_and_soft_delete_dependencies() = runBlocking {
        val container = AppContainer(ApplicationProvider.getApplicationContext<Context>())

        val repository = container.repository
        repository.cleanupExpiredRemovedAssociations()
        val removal = repository.removeMediaByIdsReversible(listOf(1L))

        assertTrue("访问仓库后应标记为已预热", container.isRepositoryWarmedUp)
        assertEquals("空库移除应短路，不删除任何条目", 0, removal.removedCount)
        assertNull("空库可逆移除不应写撤销记录", container.undoRepository.pendingRecovery())
    }
}
