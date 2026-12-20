/*
[INPUT]: 依赖 Compose UI Test（createAndroidComposeRule、ComponentActivity、onNodeWithText、getUnclippedBoundsInRoot）、CompositionLocalProvider、InstrumentationRegistry、data.ThumbnailStore、data.MediaItemEntity、domain.MediaType、ui.components.LocalThumbnailStore、ui.theme.OneFrameTheme 与同包 AudioPlayerLayout
[OUTPUT]: 导出 PlayerAudioLayoutTest（竖屏顺序、横屏左右分布、隐藏控制层 3 个仪器测试）
[POS]: androidTest 的播放器横竖屏布局测试。经 ComponentActivity 宿主挂载 AudioPlayerLayout，用插槽文本验证封面/标题、控制组与底部栏在竖屏与横屏下的相对位置。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.ThumbnailStore
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.ui.components.LocalThumbnailStore
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PlayerAudioLayoutTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val thumbnailStore = ThumbnailStore(
        InstrumentationRegistry.getInstrumentation().targetContext,
    )

    private val testItem = MediaItemEntity(
        id = 1L,
        folderId = 2L,
        uri = "content://test/audio/1",
        title = "测试音频",
        fileName = "test.mp3",
        mediaType = MediaType.AUDIO,
        durationMs = 60_000L,
        sizeBytes = 2_048L,
        relativePath = "Season1/test.mp3",
        parentPath = "Season1",
        addedAt = 0L,
    )

    private fun launchLayout(
        width: Dp,
        height: Dp,
        isLandscape: Boolean,
        controlsShown: Boolean = true,
    ) {
        composeRule.setContent {
            CompositionLocalProvider(LocalThumbnailStore provides thumbnailStore) {
                OneFrameTheme(appearance = AppAppearance()) {
                    Box(modifier = Modifier.requiredSize(width, height)) {
                        AudioPlayerLayout(
                            item = testItem,
                            artworkSizeDp = if (isLandscape) 160 else 196,
                            isLandscape = isLandscape,
                            controlsShown = controlsShown,
                            centerControls = { _ -> Text("CENTER") },
                            bottomControls = { Text("BOTTOM") },
                        )
                    }
                }
            }
        }
    }

    @Test
    fun portrait_orders_title_controls_then_bottom_bar() {
        launchLayout(width = 411.dp, height = 891.dp, isLandscape = false)
        val titleNode = composeRule.onNodeWithText("test").assertExists().getUnclippedBoundsInRoot()
        val center = composeRule.onNodeWithText("CENTER").assertExists().getUnclippedBoundsInRoot()
        val bottom = composeRule.onNodeWithText("BOTTOM").assertExists().getUnclippedBoundsInRoot()

        assertTrue(
            "控制组应位于标题下方：title=${titleNode.bottom.value}, center=${center.top.value}",
            center.top.value >= titleNode.bottom.value,
        )
        assertTrue(
            "底部进度栏应位于控制组下方：center=${center.bottom.value}, bottom=${bottom.top.value}",
            bottom.top.value >= center.bottom.value,
        )
        val titleCenterX = (titleNode.left.value + titleNode.right.value) / 2f
        val centerGroupX = (center.left.value + center.right.value) / 2f
        assertTrue(
            "控制组应大致居中：titleCenter=$titleCenterX, controlsCenter=$centerGroupX",
            kotlin.math.abs(centerGroupX - titleCenterX) < 32f,
        )
    }

    @Test
    fun landscape_places_controls_to_the_right_of_title() {
        launchLayout(width = 891.dp, height = 411.dp, isLandscape = true)
        val titleNode = composeRule.onNodeWithText("test").assertExists().getUnclippedBoundsInRoot()
        val center = composeRule.onNodeWithText("CENTER").assertExists().getUnclippedBoundsInRoot()
        composeRule.onNodeWithText("BOTTOM").assertExists()

        assertTrue(
            "横屏控制组应位于左侧标题信息的右方：title.right=${titleNode.right.value}, center.left=${center.left.value}",
            center.left.value >= titleNode.right.value,
        )
    }

    @Test
    fun hidden_controls_remove_center_and_bottom_slots_in_portrait() {
        launchLayout(width = 411.dp, height = 891.dp, isLandscape = false, controlsShown = false)
        composeRule.onNodeWithText("test").assertExists()
        composeRule.onNodeWithText("CENTER").assertDoesNotExist()
        composeRule.onNodeWithText("BOTTOM").assertDoesNotExist()
    }
}
