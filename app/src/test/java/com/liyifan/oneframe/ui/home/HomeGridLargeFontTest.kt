/*
[INPUT]: 依赖 JUnit 4、java.io.File、test/testing.KotlinSourceScanner；读取 ui/home/HomeComponents.kt 与 ui/home/HomeScreen.kt；依赖 domain.ScreenLayoutPolicy 与同包 folderTileFooterMaxLines
[OUTPUT]: 导出 HomeGridLargeFontTest（gridColumns 随字体倍率放大最小瓦片宽度并在 ≥1.3× 允许单列、360dp 2.0× 可读性依据、folderTileFooterMaxLines 阈值纯规则、wideHeroMinHeight 与 heroProgressStacksVertically 纯规则、Hero 内容列 fillMaxHeight 纵向撑满、宽屏 BoxWithConstraints 显式定高与大字号进度上下两行源码门禁、FolderTile 页脚两行与等高预留及 HomeScreen 字体倍率接线源码门禁，6 个用例）
[POS]: test/ui/home 的首页大字号网格与页脚计数门禁。锁定 360dp 2.0× 下文件夹网格降为单列且页脚计数允许两行完整可读，常规字号保持单行省略、同行卡片等高、16:9 封面与无描边；同时锁定 Hero 内容列 fillMaxHeight 纵向撑满、宽屏在 BoxWithConstraints 按可用宽与字体最小高度取大显式定高且 2.0× 下不被 aspectRatio 裁切按钮、进度信息上下两行不截断。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.home

import com.liyifan.oneframe.domain.ScreenLayoutPolicy
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.theme.AppHomeLayout
import com.liyifan.oneframe.ui.theme.AppLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HomeGridLargeFontTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun codeOf(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .let { KotlinSourceScanner.maskNonCode(it.readText(Charsets.UTF_8)) }

    private fun functionBlock(code: String, startMarker: String, endMarker: String): String {
        val start = code.indexOf(startMarker)
        val end = code.indexOf(endMarker, start + startMarker.length)
        assertTrue("找不到 $startMarker 区块", start >= 0 && end > start)
        return code.substring(start, end)
    }

    @Test
    fun grid_columns_scale_with_font_scale_and_allow_single_column() {
        // 常规字号保持既有行为：窄屏两列、宽屏按最小 180dp 展开。
        assertEquals(2, ScreenLayoutPolicy.gridColumns(360f, 180f))
        assertEquals(2, ScreenLayoutPolicy.gridColumns(411f, 180f))
        assertEquals(4, ScreenLayoutPolicy.gridColumns(891f, 180f))
        assertEquals(6, ScreenLayoutPolicy.gridColumns(1280f, 180f))
        // 360dp 2.0× 字号降为单列，页脚计数不再被两列挤压截断。
        assertEquals(1, ScreenLayoutPolicy.gridColumns(360f, 180f, fontScale = 2.0f))
        assertEquals(1, ScreenLayoutPolicy.gridColumns(360f, 180f, fontScale = 1.3f))
        assertEquals(1, ScreenLayoutPolicy.gridColumns(411f, 180f, fontScale = 2.0f))
        // 未达 1.3× 阈值时窄屏仍保底两列；小于 1× 的倍率不改变列数。
        assertEquals(2, ScreenLayoutPolicy.gridColumns(411f, 180f, fontScale = 1.29f))
        assertEquals(2, ScreenLayoutPolicy.gridColumns(411f, 180f, fontScale = 0.9f))
        // 宽屏大字号降列后每列仍满足放大后的最小瓦片宽度（360dp）。
        val columns = ScreenLayoutPolicy.gridColumns(1280f, 180f, fontScale = 2.0f)
        assertEquals(3, columns)
        val usable = (
            1280f - ScreenLayoutPolicy.GRID_HORIZONTAL_PADDING_DP -
                (columns - 1) * ScreenLayoutPolicy.GRID_SPACING_DP
            ) / columns
        assertTrue("大字号每列宽度不得低于放大后的最小瓦片宽度", usable >= 360f)
        // 非法最小宽度与极小宽度按字体倍率选择保底列数。
        assertEquals(1, ScreenLayoutPolicy.gridColumns(400f, 0f, fontScale = 2.0f))
        assertEquals(1, ScreenLayoutPolicy.gridColumns(20f, 180f, fontScale = 2.0f))
        assertEquals(2, ScreenLayoutPolicy.gridColumns(400f, 0f))
    }

    @Test
    fun folder_tile_footer_allows_two_lines_at_large_font_scale() {
        assertEquals(1.3f, ScreenLayoutPolicy.GRID_LARGE_FONT_SCALE, 0.0001f)
        assertEquals(1, folderTileFooterMaxLines(0.9f))
        assertEquals(1, folderTileFooterMaxLines(1.0f))
        assertEquals(1, folderTileFooterMaxLines(1.29f))
        assertEquals(2, folderTileFooterMaxLines(1.3f))
        assertEquals(2, folderTileFooterMaxLines(2.0f))
    }

    @Test
    fun home_screen_grid_columns_account_for_font_scale() {
        val screen = codeOf("ui/home/HomeScreen.kt")
        val gridStart = screen.indexOf("val homeColumns = ScreenLayoutPolicy.gridColumns(")
        assertTrue("找不到首页网格列数计算", gridStart >= 0)
        val gridCall = screen.substring(gridStart, screen.indexOf("val unnamedFolderFallback", gridStart))
        assertTrue(
            "首页网格列数必须把 LocalDensity.current.fontScale 传给 ScreenLayoutPolicy.gridColumns",
            gridCall.contains("fontScale = LocalDensity.current.fontScale") &&
                gridCall.contains("if (televisionDevice) 280f else 180f"),
        )
        assertTrue(
            "LazyVerticalGrid 必须使用计算后的固定列数",
            screen.contains("columns = GridCells.Fixed(homeColumns)"),
        )
    }

    @Test
    fun folder_tile_footer_wraps_two_lines_and_reserves_equal_row_height() {
        val components = codeOf("ui/home/HomeComponents.kt")
        val tile = functionBlock(
            components,
            "internal fun FolderTile(",
            "@Composable\ninternal fun FolderGroupHeader(",
        )
        assertTrue(
            "FolderTile 必须按字体倍率计算页脚最大行数",
            tile.contains("val footerMaxLines = folderTileFooterMaxLines(density.fontScale)"),
        )
        assertTrue(
            "页脚最小高度必须按 bodySmall 行高与最大行数预留使同行卡片等高",
            tile.contains("val footerLineHeight = with(density)") &&
                tile.contains("AppTextStyles.caption.lineHeight.toDp()") &&
                tile.contains("val footerMinHeight = maxOf(AppSpinnerDefaults.SmallSize, footerLineHeight * footerMaxLines)"),
        )
        assertTrue(
            "页脚计数与扫描文案必须使用 footerMaxLines 并保留省略号兜底",
            tile.contains("text = footerText") &&
                tile.contains("maxLines = footerMaxLines") &&
                tile.contains("overflow = TextOverflow.Ellipsis") &&
                tile.contains("modifier = Modifier.heightIn(min = footerMinHeight)") &&
                !tile.contains("modifier = Modifier.heightIn(min = AppSpinnerDefaults.SmallSize)"),
        )
        assertTrue(
            "仍保持 16:9 封面（单文件夹宽屏 2.8:1）、AppRadii.card 圆角与 borderHairline 发丝描边",
            tile.contains("aspectRatio(if (wide) 2.8f else 16f / 9f)") &&
                tile.contains("RoundedCornerShape(AppRadii.card)") &&
                tile.contains("border = BorderStroke(AppComponentTokens.CardBorderWidth, palette.borderHairline)"),
        )
        val footerStart = tile.indexOf("text = footerText")
        assertTrue("找不到页脚计数文本", footerStart >= 0)
        val footerBlock = tile.substring(footerStart, minOf(tile.length, footerStart + 240))
        assertFalse("页脚计数不得固定为单行", footerBlock.contains("maxLines = 1"))
    }

    @Test
    fun hero_progress_stacks_and_wide_height_scales_with_font_scale() {
        assertFalse(heroProgressStacksVertically(1.0f))
        assertFalse(heroProgressStacksVertically(1.29f))
        assertTrue(heroProgressStacksVertically(1.3f))
        assertTrue(heroProgressStacksVertically(2.0f))

        val bannerHeight = AppLayout.bannerMaxWidth.value / WIDE_HERO_ASPECT_RATIO
        assertEquals(AppHomeLayout.heroMinHeightPortrait.value, wideHeroMinHeight(1.0f).value, 0.001f)
        assertEquals(AppHomeLayout.heroMinHeightPortrait.value, wideHeroMinHeight(0.8f).value, 0.001f)
        assertEquals(AppHomeLayout.heroMinHeightPortrait.value * 1.3f, wideHeroMinHeight(1.3f).value, 0.001f)
        assertTrue(
            "常规字号宽屏 Hero 仍由 16:9 比例决定高度",
            wideHeroMinHeight(1.0f).value < bannerHeight,
        )
        assertTrue(
            "2.0× 字号宽屏 Hero 最小高度必须超过 16:9 固定高度，避免按钮与文案被裁切",
            wideHeroMinHeight(2.0f).value > bannerHeight,
        )
    }

    @Test
    fun hero_column_fills_wide_card_and_progress_uses_two_lines_at_large_font_scale() {
        val components = codeOf("ui/home/HomeHeroCard.kt")
        val hero = functionBlock(
            components,
            "internal fun ContinueHeroCard(",
            "@Composable\nprivate fun HeroPrimaryButton(",
        )
        assertTrue(
            "Hero 内容列必须 fillMaxHeight 纵向撑满并保留原内边距与 SpaceBetween 分布",
            Regex(
                "Column\\(\\s*modifier = Modifier\\s*\\.fillMaxHeight\\(\\)\\s*" +
                    "\\.padding\\(horizontal = Spacing\\.s16, vertical = Spacing\\.s12\\)",
            ).containsMatchIn(hero) &&
                hero.contains("verticalArrangement = Arrangement.SpaceBetween"),
        )
        assertTrue(
            "宽屏 Hero 必须在 BoxWithConstraints 取可用宽并按 16:9 与字体最小高度取大显式定高",
            hero.contains("val fontScale = LocalDensity.current.fontScale") &&
                hero.contains("BoxWithConstraints(modifier = heroContainerModifier)") &&
                hero.contains("maxWidth / WIDE_HERO_ASPECT_RATIO") &&
                hero.contains("wideHeroMinHeight(fontScale)") &&
                hero.contains(".height(heroHeight)") &&
                hero.contains("widthIn(max = AppLayout.bannerMaxWidth)"),
        )
        assertTrue(
            "宽屏 Hero 不得保留 heightIn 与 aspectRatio 组合导致 2.0× 字号仍被固定为 16:9 高度",
            !hero.contains("aspectRatio(WIDE_HERO_ASPECT_RATIO)") &&
                !hero.contains("heightIn(min = wideHeroMinHeight(fontScale))"),
        )
        assertTrue(
            "Hero 进度行必须按字体倍率切换上下两行",
            hero.contains("val stackProgressText = heroProgressStacksVertically(fontScale)"),
        )
        val stackedStart = hero.indexOf("if (stackProgressText) {")
        val stackedEnd = hero.indexOf("} else {", stackedStart)
        assertTrue("找不到大字号上下两行进度分支", stackedStart >= 0 && stackedEnd > stackedStart)
        val stacked = hero.substring(stackedStart, stackedEnd)
        assertTrue(
            "大字号进度两行均保持等宽数字并允许两行省略兜底",
            stacked.contains("text = watchedProgress") &&
                stacked.contains("text = remainingLabel") &&
                Regex("AppTextStyles\\.caption\\.tabular\\(\\)").findAll(stacked).count() == 2 &&
                Regex("maxLines = 2").findAll(stacked).count() >= 2,
        )
        assertTrue(
            "大字号进度两行不再共用单行 weight 布局",
            !stacked.contains("Modifier.weight(1f)"),
        )
    }
}
