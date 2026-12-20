/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 gradle/libs.versions.toml、app/build.gradle.kts、ui/components/tv 全部源码、ui/home/HomeComponents.kt、ui/folder/FolderMediaItems.kt、ui/folder/FolderMediaGridTile.kt 与 ui/navigation/AppNavHost.kt
[OUTPUT]: 导出 TvComponentsGateTest（tv-material 仅 implementation 依赖、TV 组件包 L3 文件头与无通配符导入、组件映射、语义与焦点策略、三处入口 TV 分支存在且手机路径保留与全局过扫描边距保留的源码门禁，5 个用例）
[POS]: test/ui/components 的 TV 组件第一阶段源码门禁。锁定 androidx.tv:tv-material:1.1.0 仅经 implementation 引入、ui/components/tv 子包文件齐备且显式导入 tv-material 的 Card/ListItem、TV 卡片与列表行保留 Role.Button、打开文件夹标签、48dp 最小触控与既有 TV 焦点缩放/3dp 焦点描边，并锁定首页文件夹卡、目录子文件夹网格卡、目录媒体网格卡与列表行的入口按 shouldUseTvComponents(rememberTelevisionDevice()) 分流且手机组件路径与过扫描容器不被移除。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TvComponentsGateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun sources(): List<File> = KotlinSourceScanner.kotlinSources(mainJavaDir)

    private fun codeOf(path: String): String = sources()
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .let { KotlinSourceScanner.maskNonCode(it.readText(Charsets.UTF_8)) }

    private fun rawCodeOf(path: String): String = sources()
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .readText(Charsets.UTF_8)

    private fun tvCodeOf(name: String): String = codeOf("ui/components/tv/$name")

    private fun firstExisting(vararg candidates: File): File = candidates.firstOrNull { it.isFile }
        ?: throw AssertionError("找不到文件：${candidates.joinToString { it.path }}")

    private val versionCatalog: String by lazy {
        firstExisting(
            File(workingDir, "gradle/libs.versions.toml"),
            File(workingDir, "../gradle/libs.versions.toml"),
            File(workingDir.parentFile, "gradle/libs.versions.toml"),
        ).readText(Charsets.UTF_8)
    }

    private val appBuildScript: String by lazy {
        firstExisting(
            File(workingDir, "build.gradle.kts"),
            File(workingDir, "app/build.gradle.kts"),
            File(workingDir.parentFile, "app/build.gradle.kts"),
        ).readText(Charsets.UTF_8)
    }

    @Test
    fun tv_material_is_added_as_implementation_only() {
        assertTrue(
            "版本目录必须声明 tvMaterial = \"1.1.0\"",
            versionCatalog.contains("tvMaterial = \"1.1.0\""),
        )
        assertTrue(
            "版本目录必须声明 androidx.tv:tv-material 库别名",
            versionCatalog.contains(
                "androidx-tv-material = { group = \"androidx.tv\", name = \"tv-material\", version.ref = \"tvMaterial\" }",
            ),
        )
        assertTrue(
            "app 必须以 implementation 引入 tv-material",
            appBuildScript.contains("implementation(libs.androidx.tv.material)"),
        )
        assertFalse(
            "tv-material 仅 implementation，不得以 api 暴露",
            Regex("""\bapi\s*\(\s*libs\.androidx\.tv\.material\s*\)""").containsMatchIn(appBuildScript),
        )
    }

    @Test
    fun tv_component_package_has_l3_headers_and_explicit_imports() {
        val expected = listOf(
            "CLAUDE.md",
            "TvCard.kt",
            "TvComponentPolicy.kt",
            "TvFolderCard.kt",
            "TvMediaCard.kt",
            "TvMediaListRow.kt",
            "TvTheme.kt",
        )
        val tvFiles = sources().filter {
            KotlinSourceScanner.relativePath(it, mainJavaDir).startsWith("ui/components/tv/")
        }
        val relativePaths = tvFiles.map { KotlinSourceScanner.relativePath(it, mainJavaDir).removePrefix("ui/components/tv/") }
        expected.filter { it.endsWith(".kt") }.forEach { name ->
            assertTrue("缺少 TV 组件源文件 $name", name in relativePaths)
        }
        assertTrue(
            "ui/components/tv 必须包含 CLAUDE.md L2 文档",
            File(mainJavaDir, "com/liyifan/oneframe/ui/components/tv/CLAUDE.md").isFile,
        )
        tvFiles.forEach { file ->
            val relative = KotlinSourceScanner.relativePath(file, mainJavaDir)
            val raw = file.readText(Charsets.UTF_8)
            listOf("[INPUT]:", "[OUTPUT]:", "[POS]:", "[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md").forEach { marker ->
                assertTrue("$relative 缺少 L3 文件头标记 $marker", raw.contains(marker))
            }
            val imports = raw.lineSequence().map { it.trim() }.filter { it.startsWith("import ") }.toList()
            assertTrue(
                "$relative 不得使用通配符导入：${imports.filter { it.contains(".*") }}",
                imports.none { it.contains(".*") },
            )
        }
    }

    @Test
    fun tv_components_map_to_tv_material_card_list_item_and_button() {
        val card = tvCodeOf("TvCard.kt")
        assertTrue(
            "TvCard 必须显式导入并调用 tv-material Card 与 CardDefaults",
            rawCodeOf("ui/components/tv/TvCard.kt").contains("import androidx.tv.material3.Card") &&
                rawCodeOf("ui/components/tv/TvCard.kt").contains("import androidx.tv.material3.CardDefaults") &&
                card.contains("Card(") &&
                card.contains("CardDefaults.shape(") &&
                card.contains("CardDefaults.colors(") &&
                card.contains("CardDefaults.scale(") &&
                card.contains("CardDefaults.border("),
        )
        val folder = tvCodeOf("TvFolderCard.kt")
        assertTrue(
            "首页文件夹卡与子文件夹网格卡必须映射到 TvCard（tv-material Card）",
            folder.contains("internal fun TvFolderCard(") &&
                folder.contains("internal fun TvSubfolderGridCard(") &&
                Regex("""TvFolderCard\([\s\S]*?TvCard\(""").containsMatchIn(folder) &&
                Regex("""TvSubfolderGridCard\([\s\S]*?TvCard\(""").containsMatchIn(folder),
        )
        val mediaCard = tvCodeOf("TvMediaCard.kt")
        assertTrue(
            "媒体网格卡必须经 TvCard 承载并复用共享 AppMediaCard 内容",
            mediaCard.contains("internal fun TvMediaCard(") &&
                mediaCard.contains("TvCard(") &&
                mediaCard.contains("AppMediaCard("),
        )
        val listRow = tvCodeOf("TvMediaListRow.kt")
        assertTrue(
            "TV 媒体列表行必须显式导入并调用 tv-material ListItem 与 ListItemDefaults",
            rawCodeOf("ui/components/tv/TvMediaListRow.kt").contains("import androidx.tv.material3.ListItem") &&
                rawCodeOf("ui/components/tv/TvMediaListRow.kt").contains("import androidx.tv.material3.ListItemDefaults") &&
                listRow.contains("ListItem(") &&
                listRow.contains("ListItemDefaults.shape(") &&
                listRow.contains("ListItemDefaults.colors(") &&
                listRow.contains("ListItemDefaults.scale(") &&
                listRow.contains("ListItemDefaults.border("),
        )
        val theme = tvCodeOf("TvTheme.kt")
        assertTrue(
            "TV 组件必须在局部 TvMaterialThemeScope 中提供 tv-material 主题且颜色来自 appDesignPalette 语义 token",
            rawCodeOf("ui/components/tv/TvTheme.kt").contains("import androidx.tv.material3.MaterialTheme as TvMaterialTheme") &&
                theme.contains("TvMaterialTheme(") &&
                theme.contains("appDesignPalette") &&
                theme.contains("palette.focusRing") &&
                theme.contains("TvShapes(") &&
                theme.contains("TvTypography("),
        )
    }

    @Test
    fun tv_components_keep_semantics_touch_target_and_tv_focus_policy() {
        val card = tvCodeOf("TvCard.kt")
        assertTrue(
            "TvCard 必须声明 Role.Button、onClick 标签、48dp 最小触控与禁用焦点排除",
            card.contains("role = Role.Button") &&
                card.contains("onClick(label = onClickLabel)") &&
                card.contains("AppComponentTokens.TouchTarget") &&
                card.contains("focusProperties { canFocus = enabled }"),
        )
        assertTrue(
            "TvCard 焦点缩放与 3dp focusRing 焦点描边必须复用 resolveTvComponentVisualPolicy 与新 token",
            card.contains("resolveTvComponentVisualPolicy()") &&
                card.contains("CardDefaults.scale(focusedScale = policy.focusedScale)") &&
                card.contains("BorderStroke(policy.focusedBorderWidth, palette.focusRing)"),
        )
        val listRow = tvCodeOf("TvMediaListRow.kt")
        assertTrue(
            "TV 媒体列表行必须声明 Role.Button、点击/长按标签、48dp 最小行高与焦点策略",
            listRow.contains("role = Role.Button") &&
                listRow.contains("onClick(label = onClickLabel)") &&
                listRow.contains("onLongClick(label = onLongClickLabel)") &&
                listRow.contains("AppComponentTokens.TouchTarget") &&
                listRow.contains("ListItemDefaults.scale(focusedScale = policy.focusedScale)") &&
                listRow.contains("BorderStroke(policy.focusedBorderWidth, palette.focusRing)"),
        )
        assertTrue(
            "TV 媒体列表行行尾操作必须位于 ListItem 外侧以保持收藏/更多按钮独立可聚焦",
            listRow.contains("trailing?.invoke()") &&
                !listRow.contains("trailingContent ="),
        )
    }

    @Test
    fun entry_screens_dispatch_to_tv_components_and_keep_phone_paths() {
        val home = codeOf("ui/home/HomeComponents.kt")
        assertTrue(
            "首页文件夹卡必须经纯规则与 rememberTelevisionDevice 分流到 TvFolderCard",
            home.contains("shouldUseTvComponents(rememberTelevisionDevice())") &&
                home.contains("TvFolderCard(") &&
                home.contains("R.string.folder_action_open_folder"),
        )
        assertTrue(
            "首页文件夹卡手机路径必须保留 AppClickableSurface、AppRadii.card 圆角与 surface 底色",
            home.contains("AppClickableSurface(") &&
                home.contains("RoundedCornerShape(AppRadii.card)") &&
                home.contains("color = palette.surface"),
        )
        assertEquals(
            "首页仅文件夹卡入口按 rememberTelevisionDevice 选择 TV 组件",
            Regex("""rememberTelevisionDevice\(\)""").findAll(home).count(),
            Regex("""shouldUseTvComponents\(rememberTelevisionDevice\(\)\)""").findAll(home).count(),
        )

        val folderItems = codeOf("ui/folder/FolderMediaItems.kt")
        assertTrue(
            "子文件夹网格卡必须分流到 TvSubfolderGridCard 且保留手机 AppClickableSurface",
            folderItems.contains("TvSubfolderGridCard(") &&
                folderItems.contains("AppClickableSurface("),
        )
        assertTrue(
            "目录媒体列表行必须分流到 TvMediaListRow 且保留手机 SharedMediaListRow",
            folderItems.contains("TvMediaListRow(") &&
                folderItems.contains("SharedMediaListRow(") &&
                folderItems.contains("onClickLabel = clickLabel") &&
                folderItems.contains("onLongClickLabel = longClickLabel"),
        )
        assertEquals(
            "子文件夹网格卡与目录媒体列表行两个入口均使用纯规则分流",
            2,
            Regex("""shouldUseTvComponents\(rememberTelevisionDevice\(\)\)""").findAll(folderItems).count(),
        )
        assertEquals(
            "FolderMediaItems 仅在两个入口调用 rememberTelevisionDevice",
            2,
            Regex("""rememberTelevisionDevice\(\)""").findAll(folderItems).count(),
        )

        val folderGrid = codeOf("ui/folder/FolderMediaGridTile.kt")
        assertTrue(
            "目录媒体网格卡必须分流到 TvMediaCard 且保留手机 AppMediaCard 路径",
            folderGrid.contains("shouldUseTvComponents(rememberTelevisionDevice())") &&
                folderGrid.contains("TvMediaCard(") &&
                folderGrid.contains("AppMediaCard("),
        )
        assertTrue(
            "目录媒体网格卡手机路径必须保留共享焦点环、Role.Button 与标签",
            folderGrid.contains("rememberAppFocusIndicationForShape(") &&
                folderGrid.contains("combinedClickable(") &&
                folderGrid.contains("role = Role.Button") &&
                folderGrid.contains("onClickLabel = clickLabel") &&
                folderGrid.contains("onLongClickLabel = longClickLabel"),
        )
        assertTrue(
            "目录媒体网格卡必须继续使用共享 FolderMediaActionsMenu 与收藏/更多操作",
            folderGrid.contains("FolderMediaActionsMenu(") &&
                folderGrid.contains("FavoriteToggleButton(") &&
                folderGrid.contains("MediaMoreActionsButton("),
        )

        val navHost = codeOf("ui/navigation/AppNavHost.kt")
        assertTrue(
            "TV 全局过扫描边距容器必须保留，TV 组件继承现有过扫描边距",
            navHost.contains("rememberTelevisionOverscanHorizontal()") &&
                navHost.contains("rememberTelevisionOverscanVertical()") &&
                navHost.contains("Modifier.padding(horizontal = tvOverscanHorizontal, vertical = tvOverscanVertical)"),
        )
    }
}
