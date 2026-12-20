/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode、ApplicationProvider）、Compose UI Test（createComposeRule、onNodeWithText、onNodeWithContentDescription、performClick、performTouchInput.longClick）、Compose runtime（CompositionLocalProvider、mutableStateOf）、OneFrameTheme、AppAppearance、AppThemeMode、AppAccentId、R 字符串与复数资源、data.ThumbnailStore、domain（FavoritesFilter、FavoritesStats、MediaType、TagSummary）、testing（DebugVariantComposeUiRule、makeMediaItem）、ui.components（AppHapticsController、HapticTier、LocalAppHaptics、LocalThumbnailStore）与主源码 ui.favorites（FavoritesFilterRow、FavoritesGroupList、FavoritesSelectionActionBar、FavoriteEntry、FavoriteGroup）
[OUTPUT]: 导出 FavoritesComponentsUiTest（筛选行计数芯片点击回调、分组列表根/非根位置标题与行点击/长按/菜单取消收藏/隐藏/进入多选及多选态切换、多选操作栏全选/取消收藏所选/播放所选与全选态文案，4 个用例）
[POS]: test/ui/favorites 的收藏组件 Robolectric + Compose UI 行为测试。验证筛选芯片、分组列表行与多选操作栏的真实渲染、语义与回调接线，不依赖截图。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.favorites

import android.app.Application
import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.ThumbnailStore
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.FavoritesFilter
import com.liyifan.oneframe.domain.FavoritesStats
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.TagSummary
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.testing.makeMediaItem
import com.liyifan.oneframe.ui.components.AppHapticsController
import com.liyifan.oneframe.ui.components.HapticTier
import com.liyifan.oneframe.ui.components.LocalAppHaptics
import com.liyifan.oneframe.ui.components.LocalThumbnailStore
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class FavoritesComponentsUiTest {
    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val hapticTiers = mutableListOf<HapticTier>()

    private fun tagSummary(): TagSummary = TagSummary(id = 5L, name = "Action", mediaCount = 2)

    private fun favoriteGroups(): List<FavoriteGroup> {
        val rootEntry = FavoriteEntry(
            item = makeMediaItem(
                id = 10L,
                title = "Root Video",
                fileName = "root.mp4",
                mediaType = MediaType.VIDEO,
                durationMs = 60_000L,
                positionMs = 30_000L,
                lastPlayedAt = 100L,
                isFavorite = true,
            ),
            locationLabel = "",
            tags = listOf(tagSummary()),
            isLibraryRoot = true,
        )
        val nestedEntry = FavoriteEntry(
            item = makeMediaItem(
                id = 20L,
                title = "Nested Audio",
                fileName = "nested.mp3",
                mediaType = MediaType.AUDIO,
                durationMs = 120_000L,
                isFavorite = true,
            ),
            locationLabel = "Movies/Sub",
        )
        return listOf(
            FavoriteGroup(
                key = "1|",
                locationLabel = "",
                entries = listOf(rootEntry),
                isLibraryRoot = true,
            ),
            FavoriteGroup(
                key = "1|Sub",
                locationLabel = "Movies/Sub",
                entries = listOf(nestedEntry),
            ),
        )
    }

    @Test
    fun filter_row_renders_counts_and_reports_type_selection() {
        val selected = mutableStateOf(FavoritesFilter.ALL)
        val tagChanges = mutableListOf<Long?>()
        val allLabel = context.getString(R.string.favorites_filter_chip_label_with_count, context.getString(R.string.favorites_filter_all), 3)
        val videoLabel = context.getString(R.string.favorites_filter_chip_label_with_count, context.getString(R.string.favorites_filter_video), 2)
        val audioLabel = context.getString(R.string.favorites_filter_chip_label_with_count, context.getString(R.string.favorites_filter_audio), 1)
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)) {
                FavoritesFilterRow(
                    selected = selected.value,
                    stats = FavoritesStats(totalCount = 3, videoCount = 2, audioCount = 1),
                    onSelect = { filter -> selected.value = filter },
                    tags = listOf(tagSummary()),
                    selectedTagId = 5L,
                    onTagFilterChange = { tagId -> tagChanges += tagId },
                )
            }
        }

        composeRule.onNodeWithText(allLabel).assertExists()
        composeRule.onNodeWithText(videoLabel).performClick()
        composeRule.onNodeWithText(audioLabel).assertExists()
        composeRule.runOnIdle {
            assertEquals(FavoritesFilter.VIDEO, selected.value)
            assertTrue("筛选行不应主动触发标签变更", tagChanges.isEmpty())
        }
    }

    @Test
    fun group_list_renders_location_headers_and_row_callbacks() {
        val selectionMode = mutableStateOf(false)
        val selectedIds = mutableStateOf(emptySet<Long>())
        val playedIds = mutableListOf<Long>()
        val removedIds = mutableListOf<Long>()
        val hiddenIds = mutableListOf<Long>()
        val toggledIds = mutableListOf<Long>()
        val enteredIds = mutableListOf<Long>()
        val store = ThumbnailStore(context)
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)) {
                CompositionLocalProvider(
                    LocalAppHaptics provides AppHapticsController { tier -> hapticTiers += tier },
                    LocalThumbnailStore provides store,
                ) {
                    FavoritesGroupList(
                        groups = favoriteGroups(),
                        onPlayItem = { id -> playedIds += id },
                        onRemoveFavorite = { item -> removedIds += item.id },
                        onHideItem = { item -> hiddenIds += item.id },
                        selectionMode = selectionMode.value,
                        selectedIds = selectedIds.value,
                        onToggleSelection = { entry -> toggledIds += entry.item.id },
                        onEnterSelection = { entry -> enteredIds += entry.item.id },
                    )
                }
            }
        }

        assertTrue(
            "根目录分组标题与行副标题均使用媒体库资源文案",
            composeRule.onAllNodesWithText(context.getString(R.string.favorites_location_library))
                .fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(
            "非根分组显示目录位置标签",
            composeRule.onAllNodesWithText("Movies/Sub").fetchSemanticsNodes().isNotEmpty(),
        )
        composeRule.onNodeWithText("Root Video").performClick()
        composeRule.onNodeWithText("Nested Audio").assertExists()
        composeRule.runOnIdle { assertEquals(listOf(10L), playedIds) }

        composeRule.onNodeWithText("Root Video").performTouchInput { longClick() }
        composeRule.runOnIdle {
            assertEquals("非多选态长按进入多选", listOf(10L), enteredIds)
            assertTrue("长按应发出 SELECT 触觉", hapticTiers.contains(HapticTier.SELECT))
        }

        assertRowMenuActions(removedIds, hiddenIds, enteredIds)

        composeRule.runOnIdle {
            selectionMode.value = true
            selectedIds.value = setOf(10L)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Root Video").performClick()
        composeRule.onNodeWithText("Root Video").performTouchInput { longClick() }
        composeRule.runOnIdle {
            assertEquals("多选态点击与长按均切换选中", listOf(10L, 10L), toggledIds)
            assertEquals("多选态长按不再进入多选", listOf(10L, 10L), enteredIds)
        }
    }

    private fun assertRowMenuActions(
        removedIds: MutableList<Long>,
        hiddenIds: MutableList<Long>,
        enteredIds: MutableList<Long>,
    ) {
        val actionsLabel = context.getString(R.string.favorites_row_actions_format, "Root Video")
        composeRule.onNodeWithContentDescription(actionsLabel).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(context.getString(R.string.favorites_remove_favorite)).performClick()
        composeRule.waitForIdle()
        composeRule.runOnIdle { assertEquals(listOf(10L), removedIds) }

        composeRule.onNodeWithContentDescription(actionsLabel).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(context.getString(R.string.favorites_hide_media)).performClick()
        composeRule.waitForIdle()
        composeRule.runOnIdle { assertEquals(listOf(10L), hiddenIds) }

        composeRule.onNodeWithContentDescription(actionsLabel).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(context.getString(R.string.favorites_action_enter_selection)).performClick()
        composeRule.waitForIdle()
        composeRule.runOnIdle { assertEquals("长按与菜单项各进入多选一次", listOf(10L, 10L), enteredIds) }
    }

    @Test
    fun selection_action_bar_reports_select_all_remove_and_play() {
        var toggles = 0
        var removes = 0
        var plays = 0
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)) {
                CompositionLocalProvider(LocalAppHaptics provides AppHapticsController { tier -> hapticTiers += tier }) {
                    FavoritesSelectionActionBar(
                        selectedCount = 1,
                        allSelected = false,
                        onToggleSelectAll = { toggles++ },
                        onRemoveSelected = { removes++ },
                        onPlaySelected = { plays++ },
                    )
                }
            }
        }

        val countDescription = context.resources.getQuantityString(R.plurals.favorites_selected_count_title, 1, 1)
        val selectAllLabel = context.getString(R.string.favorites_select_all)
        composeRule.onNodeWithContentDescription(countDescription).assertExists()
        composeRule.onNodeWithText(selectAllLabel).assertExists()
        composeRule.onNodeWithContentDescription(selectAllLabel).performClick()
        composeRule.onNodeWithText(context.getString(R.string.favorites_remove_selected_action)).performClick()
        composeRule.onNodeWithContentDescription(context.getString(R.string.favorites_play_selected_action)).performClick()
        composeRule.runOnIdle {
            assertEquals(1, toggles)
            assertEquals(1, removes)
            assertEquals(1, plays)
        }
    }

    @Test
    fun selection_action_bar_shows_deselect_label_when_all_selected() {
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)) {
                CompositionLocalProvider(LocalAppHaptics provides AppHapticsController { tier -> hapticTiers += tier }) {
                    FavoritesSelectionActionBar(
                        selectedCount = 2,
                        allSelected = true,
                        onToggleSelectAll = {},
                        onRemoveSelected = {},
                        onPlaySelected = {},
                    )
                }
            }
        }

        val countDescription = context.resources.getQuantityString(R.plurals.favorites_selected_count_title, 2, 2)
        composeRule.onNodeWithContentDescription(countDescription).assertExists()
        composeRule.onNodeWithText(context.getString(R.string.favorites_deselect_all)).assertExists()
    }
}
