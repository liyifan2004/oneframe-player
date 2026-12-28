/*
[INPUT]: 依赖 JUnit 4、java.io.File、test/testing.KotlinSourceScanner 与 test/testing.makeMediaItem；读取 ui/home/HomeComponents.kt、ui/home/HomeRails.kt、ui/home/HomeHeroCard.kt、ui/home/HomeDialogs.kt、ui/home/HomeScreen.kt、ui/home/HomeViewModel.kt 与 ui/components/FolderCoverMosaic.kt
[OUTPUT]: 导出 HomeVisualModernizationTest（首页使用 appDesignPalette/AppTextStyles/AppRadii 新契约与 AppIconButton/AppButton 组件、分组标题 heading 与卡片标题 item 与说明 caption 层级、AppMediaCard 轨道卡与 TAP 触觉、清空最近播放走文字按钮 + AppConfirmSheet 确认 + UndoRepository.perform、空态限宽与全宽等宽动作、Hero 按钮间距、FolderTile 与骨架行高同构、分组头紧凑合并且无旧 token，9 个用例）
[POS]: test/ui/home 的首页视觉现代化源码门禁。锁定首页卡片与轨道迁移到新设计 token、图标按钮迁移到 AppIconButton、层级与组件规范落地、清空最近播放接入持久化撤销提示。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.home

import com.liyifan.oneframe.domain.FolderCover
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.components.FolderCoverLayout
import com.liyifan.oneframe.ui.components.folderCoverLayoutFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HomeVisualModernizationTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun rawOf(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .readText(Charsets.UTF_8)

    private fun codeOf(path: String): String = KotlinSourceScanner.maskNonCode(rawOf(path))

    private fun functionBlock(code: String, startMarker: String, endMarker: String): String {
        val start = code.indexOf(startMarker)
        val end = code.indexOf(endMarker, start + startMarker.length)
        assertTrue("找不到 $startMarker 区块", start >= 0 && end > start)
        return code.substring(start, end)
    }

    @Test
    fun folder_tile_uses_design_tokens_hierarchy_and_new_icon_button() {
        val code = codeOf("ui/home/HomeComponents.kt")
        val tile = functionBlock(code, "internal fun FolderTile(", "@Composable\ninternal fun FolderGroupHeader(")
        assertTrue(
            "FolderTile 内容卡片无描边并用 surface 底色分层",
            !tile.contains("border = BorderStroke(") &&
                tile.contains("color = palette.surface"),
        )
        assertTrue(
            "FolderTile 使用 AppRadii.card 圆角",
            tile.contains("RoundedCornerShape(AppRadii.card)") &&
                tile.contains("focusCornerRadius = AppRadii.card"),
        )
        assertTrue(
            "FolderTile 标题使用 item 字阶",
            tile.contains("style = AppTextStyles.item") &&
                tile.contains("AppTextStyles.item.lineHeight.toDp()"),
        )
        assertTrue(
            "FolderTile 页脚与扫描说明使用 caption 字阶",
            tile.contains("AppTextStyles.caption.tabular()") &&
                tile.contains("AppTextStyles.caption.lineHeight.toDp()"),
        )
        assertTrue(
            "FolderTile 封面必须使用 16:9 比例",
            tile.contains("aspectRatio(if (wide) 2.8f else 16f / 9f)"),
        )
        assertTrue(
            "FolderTile 更多按钮迁移到 AppIconButton 并带必填 hint",
            tile.contains("AppIconButton(") &&
                tile.contains("hint = folderActionsLabel") &&
                tile.contains("AppIcons.MoreVert") &&
                !tile.contains("AppFocusIconButton"),
        )
        assertTrue(
            "FolderTile 有视频封面时保留 scrimSoft 圆形底衬托白色图标",
            tile.contains("MediaOverlayTokens.scrimSoft") &&
                tile.contains("val hasCover = summary.coverItems.any { it.mediaType == MediaType.VIDEO }"),
        )
    }

    @Test
    fun folder_tile_shows_rescan_progress_and_busy_reason() {
        val code = codeOf("ui/home/HomeComponents.kt")
        val tile = functionBlock(code, "internal fun FolderTile(", "@Composable\ninternal fun FolderGroupHeader(")
        assertTrue(
            "FolderTile 接收可选 scanProgress 并在页脚以复数资源显示已扫描数量",
            tile.contains("scanProgress: MediaScanProgress? = null") &&
                tile.contains("R.plurals.home_rescan_progress_format") &&
                tile.contains("text = scanningProgressLabel"),
        )
        assertTrue(
            "其他文件夹扫描中菜单项禁用并展示明确占用原因文案",
            tile.contains("!rescanEnabled -> rescanBusyLabel") &&
                tile.contains("enabled = isScanning || rescanEnabled"),
        )
        val home = codeOf("ui/home/HomeScreen.kt")
        assertTrue(
            "HomeRoute 将 rescanState.scanProgress 透传并仅传给正在扫描的文件夹卡",
            home.contains("scanProgress = rescanState.scanProgress") &&
                home.contains("scanProgress = if (scanningFolderId == summary.folder.id)"),
        )
    }

    @Test
    fun empty_home_caps_description_width_and_keeps_compact_actions() {
        val code = codeOf("ui/home/HomeComponents.kt")
        val empty = functionBlock(code, "internal fun EmptyHome(", "\n}\n")
        assertTrue(
            "EmptyHome 必须把空态内容限制到 AppLayout.dialogMaxWidth 宽度",
            empty.contains("widthIn(max = AppLayout.dialogMaxWidth)"),
        )
        assertTrue(
            "EmptyHome 主按钮使用 AppButton Primary、次按钮使用 AppButton Secondary",
            empty.contains("AppButtonVariant.Primary") && empty.contains("AppButtonVariant.Secondary"),
        )
        assertTrue(
            "多按钮空态动作容器与主次按钮全宽等宽，单按钮仍保持紧凑居中",
            empty.contains("val hasSecondaryAction = onNetworkMediaClick != null") &&
                empty.contains("modifier = Modifier.fillMaxWidth()") &&
                empty.contains("actionModifier.fillMaxWidth()") &&
                empty.contains("horizontalAlignment = Alignment.CenterHorizontally"),
        )
    }

    @Test
    fun hero_buttons_share_padding_and_open_folder_icon_has_hint() {
        val code = codeOf("ui/home/HomeHeroCard.kt")
        val hero = code.substring(code.indexOf("internal fun ContinueHeroCard("))
        assertTrue(
            "Hero 次级按钮为文字按钮：透明底、次级文字色与统一 20dp 水平内边距",
            hero.contains("color = AppTransparent") &&
                hero.contains("contentColor = MediaOverlayTokens.overlayText") &&
                hero.contains("horizontal = Spacing.s20, vertical = Spacing.s8"),
        )
        assertTrue(
            "Hero 主按钮与次级按钮图标文案间距统一为 8dp",
            Regex("""Spacer\(Modifier\.width\(Spacing\.s8\)\)""").findAll(hero).count() >= 2,
        )
        assertTrue(
            "Hero 打开所在目录按钮迁移到 AppIconButton 并带必填 hint",
            hero.contains("AppIconButton(") &&
                hero.contains("hint = openFolderLabel") &&
                !hero.contains("AppFocusIconButton"),
        )
    }

    @Test
    fun rails_use_shared_section_header_and_card_tokens() {
        val rails = codeOf("ui/home/HomeRails.kt")
        assertTrue(
            "最近播放标题必须复用 SectionHeader 并在大字号下保留独立操作行",
            rails.contains("SectionHeader(") &&
                rails.contains("trailing = {") &&
                rails.contains("R.string.home_recently_played"),
        )
        assertFalse("HomeRails 不得保留旧 RecentRailTitle 私有标题", rails.contains("RecentRailTitle"))
        assertTrue(
            "轨道卡片复用 AppMediaCard 与 AppRadii.card 圆角、AppTextStyles.item 标题与 caption 元信息",
            rails.contains("AppMediaCard(") &&
                rails.contains("RoundedCornerShape(AppRadii.card)") &&
                rails.contains("titleStyle = AppTextStyles.item.tabular()") &&
                rails.contains("AppTextStyles.caption.tabular()"),
        )
        assertTrue(
            "轨道卡点击保留共享焦点环、Role.Button 与 TAP 触觉且移除 tvFocusScale",
            rails.contains("rememberAppFocusIndication(cornerRadius = AppRadii.card, drawPressOverlay = true)") &&
                rails.contains("role = Role.Button") &&
                rails.contains("appHaptic(HapticTier.TAP)") &&
                !rails.contains("tvFocusScale"),
        )
    }

    @Test
    fun folder_cover_uses_generated_cover_without_video_single_for_few_and_mosaic_for_many() {
        val audioOnly = listOf(FolderCover("a", isVideo = false), FolderCover("b", isVideo = false))
        val oneVideo = listOf(FolderCover("a", isVideo = true))
        val twoVideos = listOf(FolderCover("a", isVideo = true), FolderCover("b", isVideo = true))
        val manyVideos = listOf(
            FolderCover("a", isVideo = true),
            FolderCover("b", isVideo = true),
            FolderCover("c", isVideo = true),
            FolderCover("d", isVideo = true),
        )
        assertEquals(FolderCoverLayout.GENERATED, folderCoverLayoutFor(audioOnly))
        assertEquals(FolderCoverLayout.GENERATED, folderCoverLayoutFor(emptyList()))
        assertEquals(FolderCoverLayout.SINGLE_VIDEO, folderCoverLayoutFor(oneVideo))
        assertEquals(FolderCoverLayout.SINGLE_VIDEO, folderCoverLayoutFor(twoVideos))
        assertEquals(FolderCoverLayout.MOSAIC, folderCoverLayoutFor(manyVideos))

        val code = codeOf("ui/components/FolderCoverMosaic.kt")
        assertTrue(
            "没有视频封面的文件夹使用按名称派生的生成封面，不再是灰底图标",
            code.contains("MediaPlaceholderCover(") &&
                code.contains("AppIcons.FolderOpen") &&
                code.contains("AppIcons.MusicNote"),
        )
        assertTrue(
            "多视频文件夹保留 2x2 拼图",
            code.contains("FolderCoverLayout.MOSAIC") && code.contains("chunked(MOSAIC_COLUMNS)"),
        )
    }

    @Test
    fun clear_recently_played_uses_text_button_with_confirm_sheet() {
        val rails = codeOf("ui/home/HomeRails.kt")
        assertTrue(
            "最近播放清空入口使用 AppButton Destructive 破坏性文字按钮（与可点按文字同一视觉语言）",
            rails.contains("R.string.home_clear") &&
                Regex("""text = stringResource\(R\.string\.home_clear\),[\s\S]{0,120}variant = AppButtonVariant\.Destructive""")
                    .containsMatchIn(rails),
        )
        val home = codeOf("ui/home/HomeScreen.kt")
        assertTrue(
            "首页清空最近播放必须先经 AppConfirmSheet 确认弹层确认",
            home.contains("pendingClearRecent = true") &&
                home.contains("AppConfirmSheet(") &&
                home.contains("R.string.home_clear_recent_dialog_title") &&
                home.contains("viewModel.clearRecentlyPlayed()"),
        )
        val viewModel = codeOf("ui/home/HomeViewModel.kt")
        assertTrue(
            "HomeViewModel 清空最近播放经 UndoRepository.perform 捕获行前像并清空",
            viewModel.contains("undo.perform(") &&
                viewModel.contains("captureUpdated(UndoTable.MEDIA_ITEMS, playedIds)") &&
                viewModel.contains("repository.clearRecentlyPlayed()") &&
                !viewModel.contains("undoClearRecentlyPlayed"),
        )
    }

    @Test
    fun home_skeleton_mirrors_folder_card_structure_and_row_heights() {
        val skeleton = codeOf("ui/components/SkeletonPlaceholder.kt")
        val components = codeOf("ui/home/HomeComponents.kt")
        val home = codeOf("ui/home/HomeScreen.kt")
        assertTrue(
            "文件夹卡占位必须使用与真实卡片一致的 surface 底色、radiusCard 圆角与 16:9 封面块",
            skeleton.contains("private const val FolderCoverAspectRatio = 16f / 9f") &&
                skeleton.contains("aspectRatio(FolderCoverAspectRatio)") &&
                skeleton.contains("shape: Shape = AppShapeCard") &&
                skeleton.contains(".clip(AppShapeCard)") &&
                skeleton.contains("background(palette.surface)") &&
                !skeleton.contains("1.9f") &&
                !skeleton.contains("FolderPlaceholderAspectRatio"),
        )
        assertTrue(
            "占位必须保留标题/路径/页脚三段结构并按新语义字阶预留行高",
            skeleton.contains("AppTextStyles.item.lineHeight.toDp()") &&
                skeleton.contains("val titleMinHeight = titleLineHeight + titleLineHeight") &&
                skeleton.contains("AppTextStyles.caption.lineHeight.toDp()") &&
                skeleton.contains("ScreenLayoutPolicy.GRID_LARGE_FONT_SCALE") &&
                skeleton.contains("val footerMinHeight = maxOf(AppSpinnerDefaults.SmallSize, bodySmallLineHeight * footerMaxLines)") &&
                skeleton.contains("SkeletonLine("),
        )
        assertTrue(
            "HomeComponents 的 FolderTile 与骨架占位共用同一组行高与页脚预留公式",
            components.contains("val titleLineHeight = with(density) {\n        AppTextStyles.item.lineHeight.toDp()\n    }") &&
                components.contains("val titleMinHeight = titleLineHeight + titleLineHeight") &&
                components.contains("val footerMinHeight = maxOf(AppSpinnerDefaults.SmallSize, footerLineHeight * footerMaxLines)"),
        )
        assertTrue(
            "HomeSkeletonPlaceholder 支持列数参数并由 HomeScreen 按网格列数计算传入",
            skeleton.contains("fun HomeSkeletonPlaceholder(\n    modifier: Modifier = Modifier,\n    columns: Int = DefaultFolderPlaceholderColumns,\n)") &&
                skeleton.contains("repeat(skeletonColumns)") &&
                Regex(
                    """HomeSkeletonPlaceholder\(\s*modifier = Modifier\.fillMaxSize\(\),\s*columns = ScreenLayoutPolicy\.gridColumns\(\s*contentWidthDp,\s*if \(televisionDevice\) 280f else 180f,\s*fontScale = LocalDensity\.current\.fontScale,\s*\),\s*\)""",
                ).containsMatchIn(home),
        )
    }

    @Test
    fun folder_group_header_uses_heading_hierarchy_and_no_legacy_tokens() {
        val code = codeOf("ui/home/HomeComponents.kt")
        val header = functionBlock(code, "internal fun FolderGroupHeader(", "internal fun EmptyHome(")
        assertTrue(
            "分组标题使用 AppTextStyles.heading 并与卡片 item 标题形成层级",
            header.contains("style = AppTextStyles.heading") &&
                header.contains(".semantics { heading() }"),
        )
        assertTrue(
            "合并动作位于分组标题行尾并使用 AppButton Ghost 紧凑短文案",
            header.contains("AppButton(") &&
                header.contains("AppButtonVariant.Ghost") &&
                header.contains("R.string.home_merge_short") &&
                header.contains("contentDescription = mergeDescription"),
        )
        assertFalse(
            "分组头不得再渲染占满整行的合并卡片 Surface",
            header.contains("Surface("),
        )
        val files = listOf(
            "ui/home/HomeComponents.kt",
            "ui/home/HomeHeroCard.kt",
            "ui/home/HomeRails.kt",
            "ui/home/HomeDialogs.kt",
            "ui/home/HomeScreen.kt",
            "ui/home/NetworkMediaDialog.kt",
            "ui/navigation/AppNavHost.kt",
            "ui/navigation/RootTabShell.kt",
        )
        for (path in files) {
            val source = codeOf(path)
            assertFalse("$path 不得保留 appColors 旧颜色入口", source.contains("appColors"))
            assertFalse("$path 不得保留 MaterialTheme.typography 旧字阶", source.contains("MaterialTheme.typography"))
            assertFalse("$path 不得保留行内 FontWeight 覆盖", source.contains("fontWeight"))
        }
    }
}
