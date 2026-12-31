/*
[INPUT]: 依赖 JUnit 4、Robolectric（RobolectricTestRunner、Config、GraphicsMode）、Compose UI Test（createComposeRule、getUnclippedBoundsInRoot、onNodeWithContentDescription/onNodeWithTag/onNodeWithText、assertExists/assertDoesNotExist）、Compose foundation layout Box/fillMaxSize/width、Compose runtime（mutableStateOf、getValue、setValue）、unit.dp、OneFrameTheme、AppAppearance/AppThemeMode/AppAccentId、testing.DebugVariantComposeUiRule、data.MediaItemEntity、domain（MediaType、RepeatMode）与主源码 ui.player（QueueSheetContent、QUEUE_SHEET_HEADER_TEST_TAG）与 R.string 资源
[OUTPUT]: 导出 Q14QueueDurationTest（G-37 队列总时长：空队列不显示、单项总时长等于该项、多项求和、超过 1 小时取小时与分钟、未知时长按已知项求和并标注数量、全部未知时长仍显示零总和与标注、30 条长队列求和覆盖全部条目、队列增删后同一面板立即刷新、竖屏与 400dp 横屏侧栏标题行总时长与说明行未知标注不重叠且不压关闭按钮、顶部头部高度与 v0.11.48 一致，共 12 个用例）
[POS]: test/ui/player 的 Q14 播放队列总时长 Robolectric + Compose 行为与相对边界测试。经真实 QueueSheetContent 组合验证顶部现有标题行与说明行内总时长文案、空队列隐藏、队列增删即时刷新与元素相对边界不重叠。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.RepeatMode
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi", application = Application::class)
class Q14QueueDurationTest {
    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private fun queueItem(id: Long, title: String, durationMs: Long): MediaItemEntity = MediaItemEntity(
        id = id,
        folderId = 1L,
        uri = "file:///test/$id.mp3",
        title = title,
        fileName = "$title.mp3",
        mediaType = MediaType.AUDIO,
        durationMs = durationMs,
        sizeBytes = 1024L,
        relativePath = "$title.mp3",
        parentPath = "",
        addedAt = 0L,
    )

    private fun setQueueContent(
        items: List<MediaItemEntity>,
        currentMediaId: Long = 1L,
        constrainedWidth: Boolean = false,
    ) {
        composeRule.setContent {
            OneFrameTheme(
                appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    val contentModifier = if (constrainedWidth) {
                        Modifier.width(400.dp)
                    } else {
                        Modifier
                    }
                    Box(modifier = contentModifier) {
                        QueueSheetContent(
                            items = items,
                            currentMediaId = currentMediaId,
                            repeatMode = RepeatMode.OFF,
                            onRepeatModeChange = {},
                            onSelectIndex = {},
                            onClose = {},
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun subtitleFor(count: Int): String = ApplicationProvider.getApplicationContext<Application>()
        .resources
        .getQuantityString(R.plurals.player_queue_subtitle_format, count, count)

    @Test
    fun empty_queue_hides_total_duration() {
        setQueueContent(items = emptyList())
        composeRule.onNodeWithText("总时长", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("另有", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText(subtitleFor(0)).assertExists()
    }

    @Test
    fun single_item_total_equals_item_duration() {
        setQueueContent(items = listOf(queueItem(1L, "第一集", 2_535_000L)))
        composeRule.onNodeWithText("总时长 42 分 15 秒").assertExists()
    }

    @Test
    fun multiple_items_total_is_sum_of_all_items() {
        setQueueContent(
            items = listOf(
                queueItem(1L, "第一集", 60_000L),
                queueItem(2L, "第二集", 90_000L),
                queueItem(3L, "第三集", 120_000L),
            ),
        )
        composeRule.onNodeWithText("总时长 4 分 30 秒").assertExists()
    }

    @Test
    fun over_one_hour_total_uses_hours_and_minutes() {
        setQueueContent(
            items = listOf(
                queueItem(1L, "第一集", 5_400_000L),
                queueItem(2L, "第二集", 4_320_000L),
                queueItem(3L, "第三集", 3_600_000L),
            ),
        )
        composeRule.onNodeWithText("总时长 3 小时 42 分").assertExists()
    }

    @Test
    fun unknown_duration_items_sum_known_items_and_show_count() {
        setQueueContent(
            items = listOf(
                queueItem(1L, "第一集", 60_000L),
                queueItem(2L, "第二集", 0L),
                queueItem(3L, "第三集", 90_000L),
                queueItem(4L, "第四集", 0L),
            ),
        )
        composeRule.onNodeWithText("总时长 2 分 30 秒").assertExists()
        composeRule.onNodeWithText("另有 2 项时长未知").assertExists()
    }

    @Test
    fun all_unknown_duration_items_still_show_zero_total_and_count() {
        setQueueContent(
            items = listOf(
                queueItem(1L, "第一集", 0L),
                queueItem(2L, "第二集", 0L),
            ),
        )
        composeRule.onNodeWithText("总时长 0 分 0 秒").assertExists()
        composeRule.onNodeWithText("另有 2 项时长未知").assertExists()
    }

    @Test
    fun total_covers_all_queue_items_not_only_visible_rows() {
        val items = (1..30).map { index -> queueItem(index.toLong(), "第 $index 集", 60_000L) }
        setQueueContent(items = items)
        composeRule.onNodeWithText("总时长 30 分 0 秒").assertExists()
    }

    @Test
    fun total_refreshes_immediately_when_queue_items_change() {
        var items by mutableStateOf(
            listOf(
                queueItem(1L, "第一集", 60_000L),
                queueItem(2L, "第二集", 90_000L),
                queueItem(3L, "第三集", 120_000L),
            ),
        )
        composeRule.setContent {
            OneFrameTheme(
                appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER),
            ) {
                QueueSheetContent(
                    items = items,
                    currentMediaId = 1L,
                    repeatMode = RepeatMode.OFF,
                    onRepeatModeChange = {},
                    onSelectIndex = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("总时长 4 分 30 秒").assertExists()

        composeRule.runOnUiThread {
            items = items.dropLast(1)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("总时长 2 分 30 秒").assertExists()
        composeRule.onNodeWithText("总时长 4 分 30 秒").assertDoesNotExist()

        composeRule.runOnUiThread {
            items = items + queueItem(4L, "第四集", 0L)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("总时长 2 分 30 秒").assertExists()
        composeRule.onNodeWithText("另有 1 项时长未知").assertExists()
    }

    @Test
    fun portrait_total_and_unknown_labels_do_not_overlap_neighbors() {
        setQueueContent(
            items = listOf(
                queueItem(1L, "第一集", 60_000L),
                queueItem(2L, "第二集", 0L),
                queueItem(3L, "第三集", 90_000L),
            ),
        )
        val title = composeRule.onNodeWithText("播放队列").getUnclippedBoundsInRoot()
        val total = composeRule.onNodeWithText("总时长 2 分 30 秒").getUnclippedBoundsInRoot()
        val subtitle = composeRule.onNodeWithText(subtitleFor(3)).getUnclippedBoundsInRoot()
        val unknown = composeRule.onNodeWithText("另有 1 项时长未知").getUnclippedBoundsInRoot()
        val closeLabel = ApplicationProvider.getApplicationContext<Application>()
            .getString(R.string.components_dismiss)
        val close = composeRule.onNodeWithContentDescription(closeLabel).getUnclippedBoundsInRoot()

        assertTrue("竖屏标题右缘应在总时长左缘之前", title.right <= total.left)
        assertTrue("竖屏总时长右缘应在关闭按钮左缘之前", total.right <= close.left)
        assertTrue("竖屏说明右缘应在未知标注左缘之前", subtitle.right <= unknown.left)
        assertTrue("竖屏未知标注右缘应在关闭按钮左缘之前", unknown.right <= close.left)
        assertTrue("竖屏总时长应在标题行内", total.top < subtitle.top)
        assertTrue("竖屏未知标注应与说明行同高", unknown.top == subtitle.top)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w800dp-h400dp-land-xhdpi")
    fun landscape_sidebar_labels_do_not_overlap_neighbors() {
        setQueueContent(
            items = listOf(
                queueItem(1L, "第一集", 60_000L),
                queueItem(2L, "第二集", 0L),
                queueItem(3L, "第三集", 90_000L),
            ),
            constrainedWidth = true,
        )
        val title = composeRule.onNodeWithText("播放队列").getUnclippedBoundsInRoot()
        val total = composeRule.onNodeWithText("总时长 2 分 30 秒").getUnclippedBoundsInRoot()
        val subtitle = composeRule.onNodeWithText(subtitleFor(3)).getUnclippedBoundsInRoot()
        val unknown = composeRule.onNodeWithText("另有 1 项时长未知").getUnclippedBoundsInRoot()
        val closeLabel = ApplicationProvider.getApplicationContext<Application>()
            .getString(R.string.components_dismiss)
        val close = composeRule.onNodeWithContentDescription(closeLabel).getUnclippedBoundsInRoot()

        assertTrue("横屏标题右缘应在总时长左缘之前", title.right <= total.left)
        assertTrue("横屏总时长右缘应在关闭按钮左缘之前", total.right <= close.left)
        assertTrue("横屏说明右缘应在未知标注左缘之前", subtitle.right <= unknown.left)
        assertTrue("横屏未知标注右缘应在关闭按钮左缘之前", unknown.right <= close.left)
        assertTrue("横屏总时长应在标题行内", total.top < subtitle.top)
        assertTrue("横屏未知标注应与说明行同高", unknown.top == subtitle.top)
    }

    @Test
    fun header_height_with_duration_matches_v01148_baseline() {
        setQueueContent(
            items = listOf(
                queueItem(1L, "第一集", 60_000L),
                queueItem(2L, "第二集", 0L),
                queueItem(3L, "第三集", 90_000L),
            ),
        )
        val header = composeRule.onNodeWithTag(QUEUE_SHEET_HEADER_TEST_TAG).getUnclippedBoundsInRoot()
        assertEquals("竖屏队列头部高度与 v0.11.48 实测基线一致", 64.5.dp, header.bottom - header.top)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w800dp-h400dp-land-xhdpi")
    fun landscape_header_height_with_duration_matches_v01148_baseline() {
        setQueueContent(
            items = listOf(
                queueItem(1L, "第一集", 60_000L),
                queueItem(2L, "第二集", 0L),
                queueItem(3L, "第三集", 90_000L),
            ),
            constrainedWidth = true,
        )
        val header = composeRule.onNodeWithTag(QUEUE_SHEET_HEADER_TEST_TAG).getUnclippedBoundsInRoot()
        assertEquals("横屏队列头部高度与 v0.11.48 实测基线一致", 57.dp, header.bottom - header.top)
    }
}
