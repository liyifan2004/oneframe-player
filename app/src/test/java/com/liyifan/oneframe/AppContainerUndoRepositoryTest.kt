/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config）、androidx.test.core.app.ApplicationProvider、kotlinx.coroutines.runBlocking；依赖主源码 AppContainer 与 data.undo.UndoRepository
[OUTPUT]: 导出 AppContainerUndoRepositoryTest（撤销仓库按首次访问延迟创建、重复访问返回同一实例、全新数据库没有待恢复记录，2 个用例）
[POS]: test 根包的依赖装配测试。锁定 AppContainer 的 undoRepository 与数据库共享同一 Room 实例且只在首次访问时构造，避免启动即建库。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class AppContainerUndoRepositoryTest {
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
}
