/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/folder/FolderMediaItems.kt 与 FolderMediaGridTile.kt
[OUTPUT]: 导出 FolderMetaAndActionGateTest（目录媒体列表行复用共享 MediaListRow 与 FolderMediaMetaBlock 短信息块合并、网格卡复用 AppMediaCard、网格卡非多选态在封面右上角始终显示可见更多按钮（触屏仅更多、TV/键盘另加左置收藏星标）、相邻操作按钮间距 >= AppSpacing.controlGap、行尾图标色与共享 MediaListRow shapes.small 圆角统一源码门禁，4 个用例）
[POS]: test/ui/folder 的目录条目设计原则回归门禁。锁定类型/状态/排序依据合入同一 FlowRow 短信息块，以及网格卡封面右上角在触屏也提供可见更多入口（经 AppIconButton 带 hint），TV/键盘输入保留左置收藏星标与更多按钮顺序且位置不随收藏状态变化。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FolderMetaAndActionGateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun codeOf(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .let { KotlinSourceScanner.maskNonCode(it.readText(Charsets.UTF_8)) }

    @Test
    fun short_meta_fields_share_one_flow_row_block_in_list_row_and_grid_tile() {
        val items = codeOf("ui/folder/FolderMediaItems.kt")
        assertTrue(
            "目录媒体列表行必须复用共享 ui.components.MediaListRow",
            items.contains("SharedMediaListRow(") &&
                !items.contains("private fun RowScope.MediaListRowBody("),
        )
        val flowStart = items.indexOf("FlowRow(")
        assertTrue("列表行必须用 FlowRow 组织短信息块", flowStart >= 0)
        val flowBlock = items.substring(flowStart, matchingBraceEnd(items, items.indexOf('{', flowStart)))
        assertTrue(
            "类型与排序依据必须合并为单个单行元信息文本，与观看状态及标签芯片同处一个短信息块",
            items.contains("FolderMediaMetaBlock(") &&
                flowBlock.contains("MediaMetaText(item = item, sortMetaText = sortMetaText)") &&
                flowBlock.contains("WatchStatusBadge(") &&
                flowBlock.contains("MediaTagChips("),
        )
        assertFalse(
            "排序依据不得作为 FlowRow 独立子项拆行，禁止残留 MetaSeparator 或单独排序 Text",
            flowBlock.contains("MetaSeparator") ||
                items.contains("private fun MetaSeparator") ||
                flowBlock.contains("text = sortMetaText"),
        )
        val sharedRow = codeOf("ui/components/MediaListRow.kt")
        assertTrue(
            "共享 MediaListRow 必须渲染高亮标题并经 metadata 槽承接短信息块",
            sharedRow.contains("HighlightedText(") &&
                sharedRow.contains("if (metadata != null)"),
        )
        val metaStart = items.indexOf("internal fun MediaMetaText(")
        assertTrue("应找到 MediaMetaText", metaStart >= 0)
        val metaCode = items.substring(metaStart)
        assertTrue(
            "类型与排序依据必须经 folder_list_meta_combined_format 合并为单个 Text 且不可拆分",
            metaCode.contains("R.string.folder_list_meta_combined_format") &&
                metaCode.contains("sortMetaText != baseMetaText") &&
                metaCode.contains("maxLines = 1") &&
                Regex("""AppTextStyles\.caption\.tabular\(\)""").containsMatchIn(metaCode),
        )
        assertFalse(
            "MediaMetaText 不得拆成多个 Text 或允许换行",
            Regex("""\bText\(""").findAll(metaCode).count() != 1 ||
                metaCode.contains("maxLines = 2"),
        )

        val grid = codeOf("ui/folder/FolderMediaGridTile.kt")
        assertTrue(
            "目录媒体网格卡必须复用共享 AppMediaCard 渲染缩略图/时长/进度/标题/元信息",
            grid.contains("AppMediaCard("),
        )
        val gridFlowStart = grid.indexOf("FlowRow(")
        assertTrue("网格卡必须用 FlowRow 组织短信息块", gridFlowStart >= 0)
        val gridFlowBlock = grid.substring(
            gridFlowStart,
            matchingBraceEnd(grid, grid.indexOf('{', gridFlowStart)),
        )
        assertTrue(
            "网格卡类型元信息与标签芯片合入同一 FlowRow 短信息块",
            gridFlowBlock.contains("MediaMetaText(item = item)") &&
                gridFlowBlock.contains("MediaTagChips("),
        )
        val resZh = File(workingDir, "src/main/res/values/strings_folder.xml").let {
            if (it.isFile) it else File(workingDir, "app/src/main/res/values/strings_folder.xml")
        }.readText(Charsets.UTF_8)
        val resEn = File(workingDir, "src/main/res/values-en/strings_folder.xml").let {
            if (it.isFile) it else File(workingDir, "app/src/main/res/values-en/strings_folder.xml")
        }.readText(Charsets.UTF_8)
        assertTrue(
            "中英均提供「类型 · 排序依据」合并格式资源",
            resZh.contains("<string name=\"folder_list_meta_combined_format\">%1${'$'}s · %2${'$'}s</string>") &&
                resEn.contains("<string name=\"folder_list_meta_combined_format\">%1${'$'}s · %2${'$'}s</string>"),
        )
    }

    @Test
    fun grid_tile_more_entry_is_visible_on_touch_and_favorite_stays_for_keyboard_or_tv() {
        val grid = codeOf("ui/folder/FolderMediaGridTile.kt")
        assertTrue(
            "网格卡非多选态底栏始终可见（经 AnimatedVisibility 进出），触屏也有可见更多入口",
            grid.contains("AnimatedVisibility(") &&
                grid.contains("visible = !isSelectionMode") &&
                grid.contains("rememberTelevisionOrKeyboardInput()") &&
                grid.contains("MediaMoreActionsButton(") &&
                grid.contains("horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap)"),
        )
        assertTrue(
            "触屏网格卡仅显示更多按钮，TV 与键盘输入才额外显示收藏星标",
            Regex("""if \(keyboardOrTvInput\) \{\s*FavoriteToggleButton\(""").containsMatchIn(grid) &&
                grid.substringAfter("if (keyboardOrTvInput) {")
                    .substringBefore("MediaMoreActionsButton(")
                    .contains("FavoriteToggleButton("),
        )
        val items = codeOf("ui/folder/FolderMediaItems.kt")
        assertFalse("列表行不再常驻收藏星标按钮", items.contains("FavoriteToggleButton("))
        assertTrue(
            "列表行尾只保留更多操作按钮",
            items.contains("MediaMoreActionsButton(") && items.contains("FolderRowActions("),
        )
        assertTrue(
            "收藏切换仍可经长按菜单到达",
            grid.contains("FolderMediaActionsMenu(") && items.contains("FolderMediaActionsMenu("),
        )
        assertTrue(
            "网格卡更多按钮位于封面右上角且卡片不再预留标题下方 48dp 底栏",
            grid.contains(".align(Alignment.TopEnd)") &&
                !grid.contains(".align(Alignment.BottomEnd)") &&
                !grid.contains("Spacer(Modifier.height(AppComponentTokens.TouchTarget))"),
        )
        assertTrue(
            "网格卡更多按钮不论视频或音频统一衬 60% 黑 scrim 圆底并取 overlayTextPrimary 图标色",
            grid.contains("MediaOverlayTokens.scrim)") &&
                grid.contains("MediaOverlayTokens.OverlayTextPrimary") &&
                !grid.contains("MediaOverlayTokens.scrimSoft") &&
                !grid.contains("val hasCover"),
        )
    }

    @Test
    fun adjacent_action_buttons_keep_control_gap_spacing() {
        val items = codeOf("ui/folder/FolderMediaItems.kt")
        assertTrue(
            "列表行收藏与更多按钮间距必须为 AppSpacing.controlGap (8dp)",
            Regex("""horizontalArrangement = Arrangement\.spacedBy\(\s*AppSpacing\.controlGap,\s*Alignment\.End,?\s*\)""")
                .containsMatchIn(items),
        )
        assertFalse(
            "列表行操作按钮不得再用 4dp 间距",
            Regex("""horizontalArrangement = Arrangement\.spacedBy\(\s*Spacing\.s4,\s*Alignment\.End,?\s*\)""")
                .containsMatchIn(items),
        )
        val grid = codeOf("ui/folder/FolderMediaGridTile.kt")
        assertTrue(
            "网格卡收藏与更多按钮间距必须为 AppSpacing.controlGap (8dp)",
            grid.contains("horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap)"),
        )
        assertTrue(
            "网格卡仍保留 48dp 触达组件调用",
            grid.contains("FavoriteToggleButton(") && grid.contains("MediaMoreActionsButton("),
        )
    }

    @Test
    fun row_trailing_icon_tints_and_media_row_shape_match_shared_rows() {
        val menu = codeOf("ui/folder/FolderMediaItemMenu.kt")
        val moreStart = menu.indexOf("internal fun MediaMoreActionsButton(")
        val favoriteStart = menu.indexOf("internal fun FavoriteToggleButton(", moreStart)
        assertTrue("应找到 MediaMoreActionsButton", moreStart >= 0 && favoriteStart > moreStart)
        val moreBlock = menu.substring(moreStart, favoriteStart)
        val favoriteBlock = menu.substring(favoriteStart)
        assertTrue(
            "目录行尾更多按钮默认使用 textTertiary，并允许网格卡按封面场景传入 AppIconButtonOptions（含圆形按压态）",
            moreBlock.contains("options: AppIconButtonOptions = AppIconButtonOptions()") &&
                moreBlock.contains("options.copy(tint = appDesignPalette.textTertiary)") &&
                !moreBlock.contains("tint = appDesignPalette.textSecondary"),
        )
        val gridTile = codeOf("ui/folder/FolderMediaGridTile.kt")
        assertTrue(
            "网格卡更多按钮圆形衬底必须传 circular = true 使按压层为圆形",
            gridTile.contains("MediaMoreActionsButton(") &&
                gridTile.contains("circular = true"),
        )
        assertTrue(
            "收藏星标未选态保持 textTertiary、已收藏使用 accent",
            favoriteBlock.contains("tint = if (isFavorite) appDesignPalette.accent else appDesignPalette.textTertiary"),
        )
        val items = codeOf("ui/folder/FolderMediaItems.kt")
        val mediaRowStart = items.indexOf("internal fun MediaListRow(")
        val mediaRowEnd = items.indexOf("@Composable\nprivate fun FolderRowActions(", mediaRowStart)
        assertTrue("应找到 MediaListRow", mediaRowStart >= 0 && mediaRowEnd > mediaRowStart)
        val mediaRow = items.substring(mediaRowStart, mediaRowEnd)
        val sharedRow = codeOf("ui/components/MediaListRow.kt")
        assertTrue(
            "目录媒体列表行复用共享 MediaListRow 并沿用 AppRadii.control 圆角",
            mediaRow.contains("SharedMediaListRow(") &&
                !mediaRow.contains("MaterialTheme.shapes.medium") &&
                sharedRow.contains("val shape = RoundedCornerShape(AppRadii.control)") &&
                sharedRow.contains(".clip(shape)") &&
                sharedRow.contains("shape = thumbnailShape,"),
        )
        val grid = codeOf("ui/folder/FolderMediaGridTile.kt")
        assertTrue(
            "网格卡继续保持 shapes.medium 16dp 圆角",
            grid.contains("val shape = MaterialTheme.shapes.medium"),
        )
    }

    private fun matchingBraceEnd(code: String, openIndex: Int): Int {
        var depth = 0
        for (index in openIndex until code.length) {
            when (code[index]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return index + 1
                }
            }
        }
        return code.length
    }
}
