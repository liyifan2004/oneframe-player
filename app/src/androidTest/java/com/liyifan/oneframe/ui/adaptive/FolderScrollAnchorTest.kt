/*
[INPUT]: 依赖 Compose UI Test（createAndroidComposeRule、ComponentActivity、onNodeWithText、onAllNodesWithText、assertIsDisplayed）、InstrumentationRegistry、ThumbnailStore、MediaItemEntity、FolderUiState、FolderListContent、OneFrameTheme、LocalThumbnailStore
[OUTPUT]: 导出 FolderScrollAnchorTest（列表在跨布局锚点存在时首帧直接落在锚点媒体、滚动键与锚点变化时状态重建到新锚点，2 个用例）
[POS]: androidTest 的目录跨布局滚动恢复接线测试。验证初始滚动为空而存在跨布局锚点时首帧直接组合锚点媒体所在行，不先回顶部再跳。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.adaptive

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.platform.app.InstrumentationRegistry
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.ThumbnailStore
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.ui.components.LocalThumbnailStore
import com.liyifan.oneframe.ui.folder.FolderListContent
import com.liyifan.oneframe.ui.folder.FolderUiState
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class FolderScrollAnchorTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun item(id: Long) = MediaItemEntity(
        id = id,
        folderId = 1L,
        uri = "content://sample/$id",
        title = "锚点媒体 $id",
        fileName = "media$id.mp4",
        mediaType = MediaType.VIDEO,
        durationMs = 60_000L,
        sizeBytes = 1_000_000L,
        relativePath = "media$id.mp4",
        parentPath = "",
        addedAt = id,
    )

    private fun uiState(items: List<MediaItemEntity>) = FolderUiState(
        isLoading = false,
        items = items,
        allItems = items,
        totalMediaCount = items.size,
        mediaInDirectoryCount = items.size,
    )

    private fun assertNotComposed(title: String) {
        assertTrue(
            "首帧不得组合远离锚点的条目：$title",
            composeRule.onAllNodesWithText(title).fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun list_first_frame_lands_on_anchor_media_without_returning_to_top() {
        val items = (1L..60L).map(::item)
        val state = uiState(items)
        val thumbnailStore = ThumbnailStore(context)
        composeRule.setContent {
            CompositionLocalProvider(LocalThumbnailStore provides thumbnailStore) {
                OneFrameTheme(appearance = AppAppearance()) {
                    FolderListContent(
                        uiState = state,
                        onOpenDirectory = {},
                        onItemClick = {},
                        onToggleFavorite = {},
                        onToggleSelection = {},
                        onClearFilters = {},
                        onClearSearch = {},
                        initialScroll = null,
                        anchorMediaId = 40L,
                        onSaveScroll = { _, _, _, _ -> },
                        scrollKey = "list::single",
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        composeRule.onNodeWithText("锚点媒体 40").assertIsDisplayed()
        assertNotComposed("锚点媒体 1")
    }

    @Test
    fun changing_scroll_key_recreates_state_at_new_anchor() {
        val items = (1L..60L).map(::item)
        val state = uiState(items)
        val thumbnailStore = ThumbnailStore(context)
        val scrollKey = mutableStateOf("list::single")
        val anchorMediaId = mutableStateOf(40L)
        composeRule.setContent {
            CompositionLocalProvider(LocalThumbnailStore provides thumbnailStore) {
                OneFrameTheme(appearance = AppAppearance()) {
                    FolderListContent(
                        uiState = state,
                        onOpenDirectory = {},
                        onItemClick = {},
                        onToggleFavorite = {},
                        onToggleSelection = {},
                        onClearFilters = {},
                        onClearSearch = {},
                        initialScroll = null,
                        anchorMediaId = anchorMediaId.value,
                        onSaveScroll = { _, _, _, _ -> },
                        scrollKey = scrollKey.value,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        composeRule.onNodeWithText("锚点媒体 40").assertIsDisplayed()
        composeRule.runOnIdle {
            scrollKey.value = "list::dual"
            anchorMediaId.value = 15L
        }
        composeRule.onNodeWithText("锚点媒体 15").assertIsDisplayed()
        assertNotComposed("锚点媒体 40")
    }
}
