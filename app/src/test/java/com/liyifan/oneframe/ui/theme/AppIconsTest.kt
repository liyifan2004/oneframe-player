/*
[INPUT]: 依赖 JUnit 4、Robolectric（RobolectricTestRunner、@Config）、android.app.Application、androidx.compose.ui.graphics.vector.ImageVector、androidx.compose.ui.unit.dp 与 ui.theme.AppIcons
[OUTPUT]: 导出 AppIconsTest（反射遍历 AppIcons 的每个图标属性，断言 24dp 视口、名称非空、至少一条路径，1 个用例）
[POS]: test/ui/theme 的图标集构造门禁。图标路径数据写错时只有渲染才会暴露，本测试在构造期就把每个图标建一遍，挡住坏路径与空图标
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import android.app.Application
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AppIconsTest {
    @Test
    fun every_icon_builds_a_24dp_vector_with_at_least_one_path() {
        val delegates = AppIcons::class.java.declaredFields.filter { Lazy::class.java.isAssignableFrom(it.type) }
        assertTrue("AppIcons 至少应有 70 个图标", delegates.size >= 70)
        delegates.forEach { field ->
            field.isAccessible = true
            val icon = (field.get(AppIcons) as Lazy<*>).value as ImageVector
            val label = field.name.removeSuffix("\$delegate")
            assertTrue("$label 名称不能为空", icon.name.isNotBlank())
            assertEquals("$label 默认宽度", 24.dp, icon.defaultWidth)
            assertEquals("$label 默认高度", 24.dp, icon.defaultHeight)
            assertEquals("$label 视口宽度", 24f, icon.viewportWidth, 0f)
            assertEquals("$label 视口高度", 24f, icon.viewportHeight, 0f)
            assertTrue("$label 至少要有一条路径", icon.root.size > 0)
        }
    }
}
