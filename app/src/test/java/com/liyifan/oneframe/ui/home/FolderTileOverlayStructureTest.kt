/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/home/HomeComponents.kt
[OUTPUT]: 导出 FolderTileOverlayStructureTest（首页文件夹卡 AppIconButton 更多按钮为整卡同级叠加节点、关闭归还焦点、根文件夹隐藏重命名、标题单行省略、宽屏 Hero 限宽并以 BoxWithConstraints 显式定高与首焦/补焦不随输入模式翻转重跑 6 个用例）
[POS]: test/ui/home 的首页文件夹卡与 Hero 无障碍与布局门禁。防止更多操作按钮再次嵌套进整卡 AppClickableSurface 导致读屏无法独立聚焦，锁定 AppIconButton 必填 hint 即无障碍名称、根文件夹不可重命名、≥840dp Hero 限宽并经 BoxWithConstraints 取大定高且去除 heightIn+aspectRatio 组合与输入模式翻转不重跑首焦/补焦。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.home

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FolderTileOverlayStructureTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }
    private val folderTileSource: String by lazy {
        val source = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/home/HomeComponents.kt" }
            .readText(Charsets.UTF_8)
        val start = source.indexOf("internal fun FolderTile(")
        val end = source.indexOf("@Composable\ninternal fun FolderGroupHeader(", start)
        assertTrue("找不到 FolderTile 函数块", start >= 0 && end > start)
        source.substring(start, end)
    }

    @Test
    fun folder_tile_more_button_is_sibling_of_clickable_surface() {
        val surfaceBlocks = KotlinSourceScanner.callBlocks(folderTileSource, "AppClickableSurface")
        assertTrue("FolderTile 必须包含整卡 AppClickableSurface", surfaceBlocks.isNotEmpty())
        assertTrue(
            "更多操作按钮不得嵌套在 AppClickableSurface 内",
            surfaceBlocks.none { block -> block.text.contains("AppIconButton") },
        )
        assertTrue(
            "整卡点击区必须保留标题与描述",
            surfaceBlocks.any { block ->
                block.text.contains("text = displayName") && block.text.contains("text = footerText")
            },
        )
        val moreButtons = KotlinSourceScanner.callBlocks(folderTileSource, "AppIconButton")
        assertTrue(
            "FolderTile 必须存在独立更多操作 AppIconButton",
            moreButtons.any { block ->
                block.text.contains("AppIcons.MoreVert") && block.text.contains("hint = folderActionsLabel")
            },
        )
        assertTrue(
            "FolderTile 不得再使用旧 AppFocusIconButton",
            !folderTileSource.contains("AppFocusIconButton"),
        )
    }

    @Test
    fun folder_tile_menu_returns_focus_to_trigger() {
        val menus = KotlinSourceScanner.callBlocks(folderTileSource, "AppDropdownMenu")
        assertTrue(
            "FolderTile 更多菜单必须在关闭后归还触发按钮焦点",
            menus.any { block -> block.text.contains("returnFocusRequester = menuTriggerRequester") },
        )
    }

    @Test
    fun folder_tile_hides_rename_action_for_root_folder() {
        assertTrue(
            "FolderTile 必须经 FolderAliasPolicy.isRootFolder 判定根文件夹",
            folderTileSource.contains("val canRename = !FolderAliasPolicy.isRootFolder(summary.folder.sourcePath)"),
        )
        assertTrue(
            "FolderTile 重命名菜单项必须受 canRename 保护，避免根文件夹重命名成功但界面仍固定显示根名",
            folderTileSource.contains("if (canRename) {") &&
                folderTileSource.contains("onRenameRequest()"),
        )
    }

    @Test
    fun folder_tile_reserves_two_line_title_height_for_equal_row_heights() {
        assertTrue(
            "FolderTile 标题必须单行省略，不预留两行高度",
            folderTileSource.contains("maxLines = 1") &&
                !folderTileSource.contains("modifier = Modifier.heightIn(min = titleMinHeight)"),
        )
    }

    @Test
    fun wide_home_hero_limits_width_and_applies_sixteen_by_nine_ratio() {
        assertFalse(shouldUseWideHeroLayout(839.9f))
        assertFalse(shouldUseWideHeroLayout(600f))
        assertTrue(shouldUseWideHeroLayout(840f))
        assertTrue(shouldUseWideHeroLayout(1280f))
        assertEquals(16f / 9f, WIDE_HERO_ASPECT_RATIO, 0.0001f)
        val homeComponents = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/home/HomeHeroCard.kt" }
            .readText(Charsets.UTF_8)
        assertTrue(
            "ContinueHeroCard 宽屏必须限制到 bannerMaxWidth 并以可用宽度与最小高度取大显式定高",
            homeComponents.contains("BoxWithConstraints(modifier = heroContainerModifier)") &&
                homeComponents.contains("widthIn(max = AppLayout.bannerMaxWidth)") &&
                homeComponents.contains("maxWidth / WIDE_HERO_ASPECT_RATIO") &&
                homeComponents.contains("wideHeroMinHeight(fontScale)") &&
                homeComponents.contains(".height(heroHeight)"),
        )
        assertTrue(
            "宽屏 Hero 不得再用 heightIn 与 aspectRatio 组合，避免仅宽度受限时忽略最小高度",
            !homeComponents.contains("aspectRatio(WIDE_HERO_ASPECT_RATIO)") &&
                !homeComponents.contains("heightIn(min = wideHeroMinHeight(fontScale))"),
        )
        val homeScreen = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/home/HomeScreen.kt" }
            .readText(Charsets.UTF_8)
        assertTrue(
            "HomeScreen 必须把宽屏判定传给 Hero 并居中包裹",
            homeScreen.contains("val wideHero = shouldUseWideHeroLayout(widthDp)") &&
                homeScreen.contains("wideLayout = wideHero") &&
                homeScreen.contains("contentAlignment = Alignment.TopCenter"),
        )
    }

    @Test
    fun home_focus_effects_ignore_input_mode_flip() {
        val homeScreen = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/home/HomeScreen.kt" }
            .readText(Charsets.UTF_8)
        val code = KotlinSourceScanner.maskNonCode(homeScreen)
        assertTrue(
            "首焦 LaunchedEffect 仅以 isReady/key 为键并经 rememberUpdatedState 读取输入模式",
            code.contains("val currentEnabled by rememberUpdatedState(enabled)") &&
                code.contains("LaunchedEffect(isReady, key)"),
        )
        assertFalse("首焦 LaunchedEffect 不得以 enabled 为键", code.contains("LaunchedEffect(enabled, isReady, key)"))
        assertTrue(
            "LifecycleResume 以状态 key 注册并经 rememberUpdatedState 读取输入模式",
            code.contains("LifecycleResumeEffect(initialFocusKey)") &&
                code.contains("val currentTelevisionOrKeyboardInput by rememberUpdatedState(televisionOrKeyboardInput)"),
        )
        assertFalse(
            "LifecycleResumeEffect 不得以输入模式为 key",
            code.contains("LifecycleResumeEffect(televisionOrKeyboardInput"),
        )
    }
}
