/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/components 共享媒体行/卡片与目录、首页源码
[OUTPUT]: 导出 AppMediaCardConvergenceGateTest（DSAD-08 源码门禁：AppMediaCard 统一缩略图/时长角标/进度条/标题/元信息，目录网格卡与首页轨道卡复用且网格卡锁定 palette.accent 选中边框与 SelectionMarker；目录媒体行复用共享 MediaListRow 且不再保留私有正文/缩略图实现；共享媒体行保留 48dp、形状焦点环与长按/选中/前导/尾部插槽（leadingSlot/trailingSlot/metadataSlot）语义，2 个用例）
[POS]: test/ui/components 的媒体行与媒体卡收敛门禁。锁定目录媒体行与首页轨道卡统一经由共享组件渲染，防止六页重复实现回流，同时保持既有 48dp 触达与无障碍语义。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AppMediaCardConvergenceGateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun codeOf(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .let { KotlinSourceScanner.maskNonCode(it.readText(Charsets.UTF_8)) }

    @Test
    fun app_media_card_unifies_grid_and_rail_cards() {
        val card = codeOf("ui/components/AppMediaCard.kt")
        assertTrue(
            "AppMediaCard 必须统一渲染缩略图、时长角标、续播进度条、高亮标题与副标题/元信息槽",
            card.contains("fun AppMediaCard(") &&
                card.contains("MediaThumbnail(") &&
                card.contains("DurationBadge(") &&
                card.contains("PlaybackProgressBar(") &&
                card.contains("HighlightedText(") &&
                card.contains("thumbnailOverlay") &&
                card.contains("subtitle: (@Composable () -> Unit)? = null") &&
                card.contains("meta: (@Composable () -> Unit)? = null") &&
                card.contains("Spacer(Modifier.height(Spacing.s8))") &&
                card.contains("Spacer(Modifier.height(Spacing.s4))"),
        )
        assertFalse(
            "AppMediaCard 不持有点击、焦点环或菜单业务状态",
            card.contains("combinedClickable(") ||
                card.contains("clickable(") ||
                card.contains("FolderMediaActionsMenu("),
        )
        val grid = codeOf("ui/folder/FolderMediaGridTile.kt")
        assertTrue(
            "目录媒体网格卡必须复用 AppMediaCard 并保留选中表达（palette.accent 边框与 SelectionMarker）及收藏/更多操作行",
            grid.contains("AppMediaCard(") &&
                grid.contains("visible = isSelected") &&
                grid.contains(".border(AppComponentTokens.SelectionBorderWidth, appDesignPalette.accent, shape)") &&
                grid.contains("FavoriteToggleButton(") &&
                grid.contains("MediaMoreActionsButton("),
        )
        assertFalse(
            "目录媒体网格卡不得回退旧 appColors 访问器或静态常态描边",
            grid.contains("appColors."),
        )
        assertFalse(
            "目录媒体网格卡不得再直接重复缩略图/时长/进度条组合",
            grid.contains("MediaThumbnail(") ||
                grid.contains("DurationBadge(") ||
                grid.contains("PlaybackProgressBar("),
        )
        val rails = codeOf("ui/home/HomeRails.kt")
        assertTrue(
            "首页最近播放与收藏轨道卡必须复用 AppMediaCard",
            rails.contains("AppMediaCard(") &&
                rails.contains("internal fun FavoriteCard(") &&
                rails.contains("internal fun RecentCard("),
        )
        assertFalse(
            "首页轨道卡不得再直接重复缩略图/时长/进度条组合",
            rails.contains("MediaThumbnail(") ||
                rails.contains("DurationBadge(") ||
                rails.contains("PlaybackProgressBar("),
        )
    }

    @Test
    fun folder_media_row_reuses_shared_media_list_row_with_slots() {
        val shared = codeOf("ui/components/MediaListRow.kt")
        assertTrue(
            "共享 MediaListRow 必须提供前导槽、长按、选中态与尾部操作插槽",
            shared.contains("leading: (@Composable () -> Unit)? = null") &&
                shared.contains("onLongClick: (() -> Unit)? = null") &&
                shared.contains("onLongClickLabel: String? = null") &&
                shared.contains("selected: Boolean? = null") &&
                shared.contains("combinedClickable(") &&
                shared.contains("this.selected = selected") &&
                shared.contains("val shape = RoundedCornerShape(AppRadii.control)") &&
                shared.contains("heightIn(min = AppList.mediaRowMinHeight)") &&
                shared.contains("val focusIndication = rememberAppFocusIndicationForShape(shape, drawPressOverlay = false)") &&
                shared.contains("mainRow(Modifier.weight(1f))") &&
                shared.contains("trailing?.invoke()"),
        )
        val items = codeOf("ui/folder/FolderMediaItems.kt")
        val mediaRowStart = items.indexOf("internal fun MediaListRow(")
        assertTrue("应找到目录 MediaListRow 包装", mediaRowStart >= 0)
        val mediaRowEnd = items.indexOf("@Composable\nprivate fun FolderRowActions(", mediaRowStart)
        assertTrue("应找到 FolderRowActions", mediaRowEnd > mediaRowStart)
        val mediaRow = items.substring(mediaRowStart, mediaRowEnd)
        assertTrue(
            "目录媒体列表行必须复用共享 MediaListRow 并以插槽表达长按菜单、选中态、前导标记与尾操作",
            mediaRow.contains("SharedMediaListRow(") &&
                mediaRow.contains("onLongClick =") &&
                mediaRow.contains("onLongClickLabel = longClickLabel") &&
                mediaRow.contains("selected = if (isSelectionMode) isSelected else null") &&
                mediaRow.contains("leading = if (isSelectionMode)") &&
                mediaRow.contains("metadata = {") &&
                mediaRow.contains("trailing = if (isSelectionMode)") &&
                mediaRow.contains("FolderMediaActionsMenu("),
        )
        assertFalse(
            "目录媒体列表行不得再保留私有正文、缩略图、时长角标、进度条或圆角公式",
            mediaRow.contains("MediaListRowBody") ||
                mediaRow.contains("MediaThumbnail(") ||
                mediaRow.contains("DurationBadge(") ||
                mediaRow.contains("PlaybackProgressBar(") ||
                mediaRow.contains("HighlightedText("),
        )
        assertTrue(
            "目录媒体列表行保留元信息 FlowRow 与固定收藏/更多操作",
            items.contains("private fun FolderMediaMetaBlock(") &&
                items.contains("MediaMetaText(item = item, sortMetaText = sortMetaText)") &&
                items.contains("WatchStatusBadge(") &&
                items.contains("MediaTagChips(") &&
                items.contains("FolderRowActions("),
        )
    }
}
