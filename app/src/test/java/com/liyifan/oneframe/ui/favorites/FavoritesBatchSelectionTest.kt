/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing/KotlinSourceScanner；读取 ui/favorites 的 FavoritesComponents.kt、FavoritesScreen.kt、FavoritesViewModel.kt 与 values/values-en 的 strings_favorites 与 strings_w2_history 资源
[OUTPUT]: 导出 FavoritesBatchSelectionTest（收藏多选集合切换、所选播放顺序按可见顺序过滤、批量取消收藏撤销摘要资源与 ViewModel perform 事务、收藏多选 UI 与中英资源源码门禁、退出多选焦点归还与操作栏遮挡高度上报、破坏性 danger 按钮与 SELECT 全选复选框门禁，6 个用例）
[POS]: test/ui/favorites 的收藏批量操作纯规则与源码门禁。锁定长按/菜单进入多选、退出多选焦点归还、多选态经 MediaListRow 内置选中底色与长按 SELECT 触觉、AppCheckbox 全选三态、danger AppButton 取消收藏所选与 AppIconButton 播放所选、FlowRow 不横向滚动、48dp 触达、读屏选择/取消选择语义及顶栏遮挡高度上报。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.favorites

import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FavoritesBatchSelectionTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun source(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .readText(Charsets.UTF_8)

    private fun resource(relativePath: String): String {
        val candidates = listOf(
            File(workingDir, "src/main/res/$relativePath"),
            File(workingDir, "app/src/main/res/$relativePath"),
        )
        return candidates.first { it.isFile }.readText(Charsets.UTF_8)
    }

    private fun group(label: String, vararg ids: Long): FavoriteGroup = FavoriteGroup(
        key = label,
        locationLabel = label,
        entries = ids.map { id ->
            FavoriteEntry(
                item = MediaItemEntity(
                    id = id,
                    folderId = 1L,
                    uri = "content://media/$id",
                    title = "媒体 $id",
                    fileName = "media-$id.mp4",
                    mediaType = MediaType.VIDEO,
                    durationMs = 1_000L,
                    sizeBytes = 1_000L,
                    relativePath = "media-$id.mp4",
                    parentPath = "",
                    addedAt = id,
                    isFavorite = true,
                ),
                locationLabel = label,
            )
        },
    )

    @Test
    fun toggle_selection_adds_and_removes_ids_preserving_order() {
        assertEquals(listOf(3L), toggleFavoriteSelection(emptyList(), 3L))
        assertEquals(listOf(3L, 5L), toggleFavoriteSelection(listOf(3L), 5L))
        assertEquals(listOf(5L), toggleFavoriteSelection(listOf(3L, 5L), 3L))
        assertEquals(emptyList<Long>(), toggleFavoriteSelection(listOf(5L), 5L))
    }

    @Test
    fun selected_play_order_follows_visible_order_and_ignores_hidden_selection() {
        val groups = listOf(
            group("位置 A", 30L, 10L),
            group("位置 B", 20L, 40L),
        )
        assertEquals(listOf(10L, 20L), buildSelectedFavoritePlayOrder(groups, listOf(20L, 99L, 10L)))
        assertEquals(listOf(30L, 10L, 20L, 40L), buildSelectedFavoritePlayOrder(groups, setOf(30L, 10L, 20L, 40L)))
        assertTrue(buildSelectedFavoritePlayOrder(groups, emptyList()).isEmpty())
        assertTrue(buildSelectedFavoritePlayOrder(emptyList(), listOf(1L)).isEmpty())
    }

    @Test
    fun batch_remove_uses_plural_undo_summary_and_undo_repository_transaction() {
        val viewModel = source("ui/favorites/FavoritesViewModel.kt")
        assertTrue(
            "批量取消收藏与撤销摘要经 undoRepository.perform 与复数资源",
            viewModel.contains("R.plurals.favorites_undo_summary_removed_batch") &&
                viewModel.contains("captureUpdated(UndoTable.MEDIA_ITEMS, ids)") &&
                viewModel.contains("repository.setFavoriteBatch(ids, favorite = false)"),
        )
        listOf(
            "values" to "values/strings_w2_history.xml",
            "values-en" to "values-en/strings_w2_history.xml",
        ).forEach { (locale, path) ->
            val xml = resource(path)
            listOf(
                "favorites_undo_summary_removed_batch",
                "favorites_undo_summary_cleared_all",
                "favorites_undo_summary_removed_format",
                "favorites_undo_summary_hidden_format",
            ).forEach { key ->
                assertTrue("$locale 缺少 $key", xml.contains("\"$key\""))
            }
        }
        val zh = resource("values/strings_w2_history.xml")
        assertTrue("中文批量撤销摘要说明取消收藏", zh.contains("已取消收藏 %1${'$'}d 项"))
    }

    @Test
    fun favorites_multiselect_ui_and_strings_gate() {
        val screen = source("ui/favorites/FavoritesScreen.kt")
        val components = source("ui/favorites/FavoritesComponents.kt")
        val code = KotlinSourceScanner.maskNonCode(components)
        val screenCode = KotlinSourceScanner.maskNonCode(screen)
        assertTrue(
            "收藏页必须支持多选状态与退出多选返回处理",
            screen.contains("var selectionMode by rememberSaveable { mutableStateOf(false) }") &&
                screen.contains("AppNavigationBackHandler(enabled = selectionMode) {") &&
                screen.contains("FavoritesSelectionActionBar(") &&
                screen.contains("favorites_exit_selection"),
        )
        assertTrue(
            "收藏页必须把批量取消收藏与播放所选接入 ViewModel 与队列交接",
            screen.contains("onRemoveFavorites") &&
                screen.contains("onPlaySelected") &&
                screen.contains("buildSelectedFavoritePlayOrder(") &&
                screen.contains("onRemoveFavorites = viewModel::removeFavorites"),
        )
        assertTrue(
            "多选操作栏提供全选复选框、danger 取消收藏所选与播放所选按钮且不横向滚动",
            code.contains("FavoritesSelectionActionBar(") &&
                code.contains("AppCheckbox(") &&
                code.contains("AppCheckboxOptions(") &&
                code.contains("favorites_remove_selected_action") &&
                code.contains("favorites_play_selected_action") &&
                code.contains("favorites_select_all") &&
                code.contains("favorites_deselect_all") &&
                code.contains("FlowRow(") &&
                !code.contains("horizontalScroll"),
        )
        assertTrue(
            "多选操作栏保持 48dp 触达与读屏播报语义",
            code.contains("contentDescription = selectionCountDescription") &&
                code.contains("liveRegion = LiveRegionMode.Polite") &&
                code.contains("stateDescription = removeStateDescription") &&
                code.contains("stateDescription = playStateDescription"),
        )
        assertTrue(
            "收藏行经 MediaListRow 内置交互并支持长按进入多选与选中态",
            code.contains("MediaListRow(") &&
                code.contains("onLongClick = {") &&
                code.contains("haptics.perform(HapticTier.SELECT)") &&
                code.contains("favorites_action_enter_selection") &&
                code.contains("selected = if (isSelectionMode) isSelected else null") &&
                code.contains("SelectionMarker(") &&
                code.contains("AppIconButton(") &&
                code.contains("hint = actionsLabel") &&
                code.contains("destructive = true"),
        )
        assertTrue(
            "收藏页选中态使用行内选择标记与目录页一致",
            screenCode.contains("onToggleSelection =") && screenCode.contains("onEnterSelection ="),
        )
        listOf(
            "values" to "values/strings_favorites.xml",
            "values-en" to "values-en/strings_favorites.xml",
        ).forEach { (locale, path) ->
            val xml = resource(path)
            listOf(
                "favorites_action_select",
                "favorites_action_deselect",
                "favorites_action_enter_selection",
                "favorites_exit_selection",
                "favorites_select_all",
                "favorites_deselect_all",
                "favorites_remove_selected_action",
                "favorites_play_selected_action",
                "favorites_selected_count_title",
            ).forEach { key ->
                assertTrue("$locale 缺少 $key", xml.contains("\"$key\""))
            }
        }
        val zhFavorites = resource("values/strings_favorites.xml")
        val enFavorites = resource("values-en/strings_favorites.xml")
        assertTrue("中文取消选择文案必须存在", zhFavorites.contains("<string name=\"favorites_action_deselect\">取消选择</string>"))
        assertTrue("英文取消选择文案必须存在", enFavorites.contains("<string name=\"favorites_action_deselect\">Deselect</string>"))
        assertFalse("收藏多选不得硬编码中文按钮标签", components.contains("\"取消收藏所选\""))
    }

    @Test
    fun favorites_selection_exit_restores_focus_and_reports_bar_obstruction() {
        val screen = source("ui/favorites/FavoritesScreen.kt")
        val screenCode = KotlinSourceScanner.maskNonCode(screen)
        assertTrue(
            "退出多选时 TV/键盘输入必须等待一帧后以 requestFocusVerified 归还列表首项焦点",
            screenCode.contains("selectionExitFocusRequested") &&
                screenCode.contains("if (selectionMode) {") &&
                screenCode.contains("initialFocusRequester.requestFocusVerified(") &&
                screenCode.contains("hasFocus = { rootHasFocus }") &&
                screenCode.contains("focusManager.moveFocusOrClear()"),
        )
        assertTrue(
            "收藏多选操作栏测量高度并写入 AppTopBarObstruction，离开多选或页面重置为 0",
            screenCode.contains("onGloballyPositioned { coordinates ->") &&
                screenCode.contains("AppTopBarObstruction.extraHeightDp = topBarExtraHeightDp") &&
                screenCode.contains("onDispose { AppTopBarObstruction.extraHeightDp = 0f }") &&
                screenCode.contains("if (selectionMode) selectionActionBarHeightDp else 0f"),
        )
    }

    @Test
    fun favorites_selection_actions_use_destructive_danger_and_select_haptic_checkbox() {
        val components = source("ui/favorites/FavoritesComponents.kt")
        val code = KotlinSourceScanner.maskNonCode(components)
        assertFalse("收藏多选操作栏不得再使用红色危险 AppSecondaryButton", components.contains("AppSecondaryButton"))
        assertFalse("收藏行不得再自写 combinedClickable 覆盖共享路径", code.contains("combinedClickable("))
        assertFalse("收藏组件不得再使用旧 appColors 访问器", code.contains("appColors."))
        assertTrue(
            "取消收藏所选使用 AppButton Destructive 并保留读屏状态描述",
            Regex("""AppButton\(\s*text = stringResource\(R\.string\.favorites_remove_selected_action\)""")
                .containsMatchIn(code) &&
                code.contains("variant = AppButtonVariant.Destructive") &&
                code.contains("leadingIcon = AppIcons.StarBorder") &&
                code.contains("stateDescription = removeStateDescription"),
        )
        assertTrue(
            "全选/取消全选使用 AppCheckbox 三态并具备 SELECT 档触觉（组件内置）与 indeterminate 状态",
            code.contains("AppCheckbox(") &&
                code.contains("indeterminate = selectedCount > 0 && !allSelected") &&
                code.contains("R.string.favorites_deselect_all") &&
                code.contains("R.string.favorites_select_all"),
        )
        assertTrue(
            "多选态点击与长按标签按 isSelected 在「选择」与「取消选择」间切换",
            code.contains("favorites_action_deselect") &&
                Regex("""if \(isSelected\) R\.string\.favorites_action_deselect else R\.string\.favorites_action_select""")
                    .containsMatchIn(code) &&
                code.contains("R.string.favorites_play_action"),
        )
        assertTrue(
            "播放所选使用 AppIconButton 并带 hint 与读屏状态描述",
            code.contains("AppIconButton(") &&
                code.contains("hint = playSelectedLabel") &&
                code.contains("favorites_play_selected_action") &&
                code.contains("stateDescription = playStateDescription"),
        )
        val zh = resource("values/strings_favorites.xml")
        val en = resource("values-en/strings_favorites.xml")
        assertTrue("中文取消收藏按钮需缩短为单行", zh.contains("<string name=\"favorites_remove_selected_action\">取消收藏</string>"))
        assertTrue("英文取消收藏按钮需缩短为单行", en.contains("<string name=\"favorites_remove_selected_action\">Unfavorite</string>"))
    }
}
