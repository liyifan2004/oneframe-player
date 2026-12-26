/*
[INPUT]: 依赖 JUnit 4、Robolectric（RobolectricTestRunner、@Config）、android.app.Application、androidx.compose.ui.graphics.vector.ImageVector、androidx.compose.ui.unit.dp 与 ui.theme.AppIcons
[OUTPUT]: 导出 AppIconsTest（反射遍历 AppIcons 的每个图标属性，断言 24dp 视口、名称非空、至少一条路径；顶栏与页签图标共享 1.5dp 描边源与 outline 填充策略，2 个用例）
[POS]: test/ui/theme 的图标集构造门禁。图标路径数据写错时只有渲染才会暴露，本测试在构造期就把每个图标建一遍，挡住坏路径与空图标
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import android.app.Application
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AppIconsTest {
    @Test
    fun top_bar_icons_and_root_tab_icons_share_one_stroke_source_and_fill_policy() {
        assertEquals("Lucide 描边宽度统一为 1.5dp", 1.5f, APP_ICON_STROKE_WIDTH, 0f)
        val expected = mapOf(
            "Search" to AppIcons.Search,
            "Add" to AppIcons.Add,
            "Link" to AppIcons.Link,
            "History" to AppIcons.History,
            "Library" to AppIcons.Library,
            "StarBorder" to AppIcons.StarBorder,
            "Settings" to AppIcons.Settings,
        )
        expected.forEach { (name, icon) ->
            val paths = icon.root.filterIsInstance<VectorPath>()
            assertTrue("$name 至少应有一条矢量路径", paths.isNotEmpty())
            paths.forEach { path ->
                assertNull("$name 必须使用统一描边填充策略，不得填充", path.fill)
                assertNotNull("$name 必须使用描边", path.stroke)
                assertEquals("$name 描边宽度必须为 APP_ICON_STROKE_WIDTH", 1.5f, path.strokeLineWidth, 0f)
                assertEquals("$name 线帽必须为 Round", StrokeCap.Round, path.strokeLineCap)
                assertEquals("$name 连接必须为 Round", StrokeJoin.Round, path.strokeLineJoin)
            }
        }
    }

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
