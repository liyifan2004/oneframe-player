/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Compose foundation（Box、fillMaxSize、width）、runtime（getValue/mutableFloatStateOf/mutableStateOf/setValue）、ui（Alignment、Modifier、unit.dp）、Compose UI Test（createComposeRule、onAllNodesWithText、onAllNodesWithContentDescription、onNodeWithContentDescription、onNodeWithText、getUnclippedBoundsInRoot、assertExists）、OneFrameTheme、AppAppearance/AppThemeMode/AppAccentId、domain（MediaType、VolumeGainPolicy）、testing（DebugVariantComposeUiRule、makeMediaItem）、ui.player（TopBarOverlay、PlayerTopBarTransitionState、LocalPlayerTopBarTransition、PlayerBottomControlsLive、PLAYER_LOCK_ICON_SIZE、PLAYER_UTILITY_ICON_SIZE、playerUtilityButtonDescription、PlayerChromeOrientation、playerChromeMetrics、resolvePlayerChromeInsets、PlayerChromeSystemInsets）与 ui.theme（Spacing）与 testing.KotlinSourceScanner
[OUTPUT]: 导出 PlayerRegressionsA1ToA4Test（竖屏 320/360/400dp × 1.0/1.5/2.0 字号底栏工具行恒为单行且音量仅图标、顶栏标题固定在 A1 下方不随呼出分数位移或缩小、锁定图标按光学尺寸渲染、进度条轨道横跨内容盒且无额外内缩，4 个用例，含收起态 A1 按钮退出无障碍树回归）
[POS]: test/ui/player 的 A1–A4 播放器回归门禁测试，经真实 Compose 渲染测距并校验纯规则，防止底栏换行、标题上下跳动、进度条出屏与锁定图标偏大复发。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.VolumeGainPolicy
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.testing.makeMediaItem
import com.liyifan.oneframe.ui.formatPlaybackSpeed
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

private val BOTTOM_ROW_PORTRAIT_WIDTHS: List<Float> = listOf(320f, 360f, 400f)
private val BOTTOM_ROW_FONT_SCALES: List<Float> = listOf(1f, 1.5f, 2f)

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
class PlayerRegressionsA1ToA4Test {
    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun bottomBarUtilityRowStaysSingleLineAcrossWidthsAndFontScales() {
        var containerWidthDp by mutableStateOf(400f)
        var fontScale by mutableFloatStateOf(1f)
        val volumeDescription = playerUtilityButtonDescription(
            context.getString(R.string.player_playback_volume),
            VolumeGainPolicy.percentLabel(3f),
        )
        val descriptions = listOf(
            context.getString(R.string.player_playback_queue),
            playerUtilityButtonDescription(context.getString(R.string.player_playback_speed), formatPlaybackSpeed(1f)),
            context.getString(R.string.player_sleep_timer_title),
            volumeDescription,
            context.getString(R.string.player_lock_controls),
        )
        composeRule.setContent {
            OneFrameTheme(
                appearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER),
                fontScale = fontScale,
            ) {
                Box(modifier = Modifier.width(containerWidthDp.dp)) {
                    PlayerBottomControlsLive(
                        positionMs = { 60_000L },
                        bufferedPositionMs = { 60_000L },
                        durationMs = { 120_000L },
                        timerLabel = { null },
                        speed = { 1f },
                        volumeLevel = { 3f },
                        isScrubbing = false,
                        onScrubStart = {},
                        onScrub = {},
                        onScrubEnd = {},
                        onSpeedClick = {},
                        onVolumeClick = {},
                        onTimerClick = {},
                        modifier = Modifier.fillMaxSize().width(containerWidthDp.dp),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        BOTTOM_ROW_PORTRAIT_WIDTHS.forEach { widthDp ->
            BOTTOM_ROW_FONT_SCALES.forEach { scale ->
                composeRule.runOnUiThread {
                    containerWidthDp = widthDp
                    fontScale = scale
                }
                composeRule.waitForIdle()
                assertBottomRowSingleLine(descriptions, widthDp, scale)
            }
        }
    }

    private fun assertBottomRowSingleLine(
        descriptions: List<String>,
        widthDp: Float,
        scale: Float,
    ) {
        val label = "${widthDp}dp/$scale×"
        val bounds = descriptions.map { description ->
            composeRule.onNodeWithContentDescription(description)
                .assertExists()
                .getUnclippedBoundsInRoot()
        }
        val firstTop = bounds.first().top.value
        bounds.forEachIndexed { index, bound ->
            assertEquals("$label 第 ${index + 1} 个工具按钮必须与其他按钮处于同一行", firstTop, bound.top.value, 0.5f)
            assertTrue(
                "$label 第 ${index + 1} 个工具按钮必须完整落在容器宽度内：$bound",
                bound.left.value >= -0.5f && bound.right.value <= widthDp + 0.5f,
            )
            assertTrue(
                "$label 第 ${index + 1} 个工具按钮热区不得小于 48dp：$bound",
                (bound.right - bound.left).value >= 48f && (bound.bottom - bound.top).value >= 48f,
            )
        }
        bounds.zipWithNext().forEach { (first, second) ->
            assertTrue(
                "$label 工具按钮必须按队列→倍速→定时→音量→锁定从左到右排列：$bounds",
                second.left.value > first.left.value,
            )
        }
        assertTrue(
            "$label 音量按钮只显示图标，数值 300% 不得出现在底栏文字中",
            composeRule.onAllNodesWithText("300%").fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun titleStaysFixedBelowActionRowAndFadesWithControlsWithoutMovingOrShrinking() {
        val item = makeMediaItem(
            id = 5L,
            folderId = 1L,
            title = "深潜第一集",
            fileName = "深潜第一集.mp4",
            mediaType = MediaType.VIDEO,
            relativePath = "第 1 季/深潜第一集.mp4",
            parentPath = "第 1 季",
            durationMs = 2_700_000L,
            positionMs = 754_000L,
            uri = "content://sample/5",
        )
        var controlsVisible by mutableStateOf(false)
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER)) {
                Box(modifier = Modifier.fillMaxSize()) {
                    CompositionLocalProvider(
                        LocalPlayerTopBarTransition provides PlayerTopBarTransitionState(
                            actionsVisible = controlsVisible,
                            actionsAlpha = if (controlsVisible) 1f else 0f,
                            scrimAlpha = if (controlsVisible) 1f else 0f,
                        ),
                    ) {
                        TopBarOverlay(
                            item = item,
                            folderName = "电影收藏",
                            onBack = {},
                            withScrim = true,
                            showTitle = true,
                            showPipButton = true,
                            showFullscreenButton = true,
                            showSettingsButton = true,
                            isLandscape = false,
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        val hiddenTitle = composeRule.onNodeWithText("深潜第一集").getUnclippedBoundsInRoot()
        val hiddenPath = composeRule.onNodeWithText("电影收藏/第 1 季/深潜第一集.mp4")
            .getUnclippedBoundsInRoot()
        assertTrue(
            "标题块必须位于 A1 按钮行下方（48dp 按钮 + 8dp 行距）：$hiddenTitle",
            hiddenTitle.top.value >= 55f,
        )
        assertTrue("路径行紧跟在标题下方", hiddenPath.top.value > hiddenTitle.top.value)
        assertTopBarActionAccessibility(expectedPresent = false)
        composeRule.runOnUiThread { controlsVisible = true }
        composeRule.waitForIdle()
        assertTopBarActionAccessibility(expectedPresent = true)
        assertTitleDidNotMoveOrShrink(hiddenTitle, hiddenPath)
    }

    private fun assertTitleDidNotMoveOrShrink(
        hiddenTitle: androidx.compose.ui.unit.DpRect,
        hiddenPath: androidx.compose.ui.unit.DpRect,
    ) {
        val shownTitle = composeRule.onNodeWithText("深潜第一集").getUnclippedBoundsInRoot()
        val shownPath = composeRule.onNodeWithText("电影收藏/第 1 季/深潜第一集.mp4")
            .getUnclippedBoundsInRoot()
        assertEquals("呼出/收起切换时标题位置不得移动", hiddenTitle.top.value, shownTitle.top.value, 0.5f)
        assertEquals("呼出/收起切换时标题左缘不得移动", hiddenTitle.left.value, shownTitle.left.value, 0.5f)
        assertEquals("呼出/收起切换时路径位置不得移动", hiddenPath.top.value, shownPath.top.value, 0.5f)
        assertEquals(
            "标题字号不得随呼出分数缩放",
            (hiddenTitle.bottom - hiddenTitle.top).value,
            (shownTitle.bottom - shownTitle.top).value,
            0.5f,
        )
    }

    private fun assertTopBarActionAccessibility(expectedPresent: Boolean) {
        val labels = listOf(
            context.getString(R.string.player_back),
            context.getString(R.string.player_force_landscape),
            context.getString(R.string.player_player_settings),
        )
        labels.forEach { label ->
            val nodes = composeRule.onAllNodesWithContentDescription(label).fetchSemanticsNodes()
            if (expectedPresent) {
                assertTrue("呼出态 A1 按钮（$label）必须恢复可访问", nodes.isNotEmpty())
            } else {
                assertTrue(
                    "收起态 A1 按钮（$label）不得留在无障碍树中",
                    nodes.isEmpty(),
                )
            }
        }
    }

    @Test
    fun lockEntryIconRendersAtOpticalSizeLikeOtherUtilityIcons() {
        val lockLabel = context.getString(R.string.player_lock_controls)
        val queueLabel = context.getString(R.string.player_playback_queue)
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER)) {
                Box(modifier = Modifier.width(400.dp)) {
                    PlayerBottomControlsLive(
                        positionMs = { 60_000L },
                        bufferedPositionMs = { 60_000L },
                        durationMs = { 120_000L },
                        timerLabel = { null },
                        speed = { 1f },
                        volumeLevel = { 1f },
                        isScrubbing = false,
                        onScrubStart = {},
                        onScrub = {},
                        onScrubEnd = {},
                        onSpeedClick = {},
                        onVolumeClick = {},
                        onTimerClick = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val lockIcon = composeRule.onNodeWithContentDescription(lockLabel, useUnmergedTree = true)
            .assertExists()
            .getUnclippedBoundsInRoot()
        val queueIcon = composeRule.onNodeWithContentDescription(queueLabel, useUnmergedTree = true)
            .assertExists()
            .getUnclippedBoundsInRoot()
        assertEquals(PLAYER_LOCK_ICON_SIZE.value, (lockIcon.right - lockIcon.left).value, 0.5f)
        assertEquals(PLAYER_UTILITY_ICON_SIZE.value, (queueIcon.right - queueIcon.left).value, 0.5f)
        assertTrue(
            "锁定图标必须按光学修正尺寸渲染，不得大于其他工具图标",
            (lockIcon.right - lockIcon.left).value < (queueIcon.right - queueIcon.left).value,
        )
    }

    @Test
    fun seekBarTrackSpansContentBoxInBothOrientations() {
        val portrait = playerChromeMetrics(PlayerChromeOrientation.Portrait)
        val landscapeInset = resolvePlayerChromeInsets(
            orientation = PlayerChromeOrientation.Landscape,
            system = PlayerChromeSystemInsets(
                statusBarTop = 24.dp,
                displayCutoutTop = 0.dp,
                displayCutoutLeft = 41.dp,
                displayCutoutRight = 0.dp,
                navigationBarBottom = 24.dp,
            ),
        )
        assertEquals("竖屏内容盒左右边距 16dp", 16.dp, portrait.horizontalPadding)
        assertEquals("横屏内容盒左右边距 = max(cutout, nav) + 16dp", 57.dp, landscapeInset.horizontal)
        assertEquals(
            "竖屏 400dp 屏幕轨道从 16dp 铺到 384dp（无额外内缩）",
            368f,
            400f - 2f * portrait.horizontalPadding.value,
            0.001f,
        )
        assertEquals(
            "横屏 800dp 屏幕轨道从 57dp 铺到 743dp（无额外内缩）",
            686f,
            800f - 2f * landscapeInset.horizontal.value,
            0.001f,
        )
        val seekBar = KotlinSourceScanner.maskNonCode(
            File(
                KotlinSourceScanner.resolveMainJavaDir(File(System.getProperty("user.dir") ?: ".").absoluteFile),
                "com/liyifan/oneframe/ui/components/PlayerSeekBar.kt",
            ).readText(Charsets.UTF_8),
        )
        assertTrue(
            "轨道绘制从 0 到 width，不再有端点内缩",
            seekBar.contains("topLeft = Offset(0f, trackTop)") &&
                seekBar.contains("size = Size(width, trackHeight)") &&
                !seekBar.contains("trackEndInset"),
        )
    }
}
