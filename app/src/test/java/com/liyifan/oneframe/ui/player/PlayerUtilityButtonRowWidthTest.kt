/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Application、Context、Configuration、Locale、androidx.test.core.app.ApplicationProvider、Compose runtime（Composable、CompositionLocalProvider、LocalContext/LocalConfiguration/LocalResources）、Compose foundation（Box、width、fillMaxWidth）、Compose UI Test（createComposeRule、onNodeWithContentDescription、onNode、getUnclippedBoundsInRoot、assertIsDisplayed、assertIsNotDisplayed、performTouchInput、swipeLeft、SemanticsMatcher）、Compose ui SemanticsProperties、OneFrameTheme、AppDesignSelection/AppThemeMode/AppAccentId、AppSpacing.controlGap、ui.player.PlayerBottomControlsLive 与测试规则 DebugVariantComposeUiRule、VolumeGainPolicy.percentLabel、formatPlaybackSpeed、playerUtilityButtonDescription、R.string.player_* 资源与 JUnit RuleChain
[OUTPUT]: 导出 PlayerUtilityButtonRowWidthTest（320dp 窄屏默认中文/1.3× 字号/英文 locale 三组下六个工具按钮热区 ≥48dp、五个必显入口初始可见、播放队列按钮初始不可见且左滑后可见、实测溢出量不超阈值 3 个用例）
[POS]: test/ui/player 的 320dp 窄屏底栏工具行 Robolectric + Compose 渲染测试。经真实 PlayerBottomControlsLive 渲染 PlayerUtilityButtonRow 与六个生产按钮，按 getUnclippedBoundsInRoot 测量各按钮宽度与横向滚动视口宽度计算溢出量。经 RuleChain 以 DebugVariantComposeUiRule 在 release 变体跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.VolumeGainPolicy
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.formatPlaybackSpeed
import com.liyifan.oneframe.ui.theme.AppAccentId
import com.liyifan.oneframe.ui.theme.AppDesignSelection
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppThemeMode
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

private const val CONTAINER_WIDTH_DP: Float = 320f
private const val EXPECTED_BUTTON_COUNT: Int = 6
private const val MIN_TOUCH_TARGET_DP: Float = 48f

// 实测值：默认中文 53dp、1.3× 字号 65dp、英文 locale 53dp；阈值取向上取整到下一个 8dp 网格。
private const val DEFAULT_THRESHOLD_DP: Float = 56f
private const val LARGE_FONT_THRESHOLD_DP: Float = 72f
private const val ENGLISH_THRESHOLD_DP: Float = 56f

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp")
class PlayerUtilityButtonRowWidthTest {
    private val composeRule = createComposeRule()

    private val baseContext: Context
        get() = ApplicationProvider.getApplicationContext()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private data class WidthMetrics(
        val buttonWidthsDp: List<Float>,
        val viewportWidthDp: Float,
        val overflowDp: Float,
    )

    private fun localizedContext(locale: Locale): Context {
        val configuration = Configuration(baseContext.resources.configuration).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
        return baseContext.createConfigurationContext(configuration)
    }

    private fun buttonDescriptions(context: Context): List<String> {
        val volumeLabel = VolumeGainPolicy.percentLabel(1f)
        val speedLabel = formatPlaybackSpeed(1f)
        return listOf(
            context.getString(R.string.player_tracks_and_subtitles),
            context.getString(R.string.player_sleep_timer_title),
            playerUtilityButtonDescription(
                context.getString(R.string.player_playback_volume),
                volumeLabel,
            ),
            playerUtilityButtonDescription(
                context.getString(R.string.player_playback_speed),
                speedLabel,
            ),
            context.getString(R.string.player_lock_controls),
            context.getString(R.string.player_playback_queue),
        )
    }

    private fun renderControls(
        locale: Locale,
        fontScale: Float,
    ): List<String> {
        val localized = localizedContext(locale)
        val descriptions = buttonDescriptions(localized)
        composeRule.setContent {
            val context = LocalContext.current
            val localeContext = remember(context, locale) { localizedContext(locale) }
            val controls: @Composable () -> Unit = {
                OneFrameTheme(
                    selection = AppDesignSelection(AppThemeMode.DARK, AppAccentId.AMBER),
                    fontScale = fontScale,
                ) {
                    Box(modifier = Modifier.width(CONTAINER_WIDTH_DP.dp)) {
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
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            CompositionLocalProvider(
                LocalContext provides localeContext,
                LocalResources provides localeContext.resources,
                LocalConfiguration provides localeContext.resources.configuration,
            ) {
                controls()
            }
        }
        composeRule.waitForIdle()
        return descriptions
    }

    private fun measure(descriptions: List<String>): WidthMetrics {
        val buttonBounds = descriptions.map { description ->
            composeRule.onNodeWithContentDescription(description)
                .assertExists()
                .getUnclippedBoundsInRoot()
        }
        assertTrue(
            "工具行必须渲染六个按钮，实际=${buttonBounds.size}",
            buttonBounds.size == EXPECTED_BUTTON_COUNT,
        )
        buttonBounds.forEachIndexed { index, bounds ->
            val widthDp = bounds.right - bounds.left
            assertTrue(
                "第 ${index + 1} 个按钮热区不得低于 48dp：width=$widthDp",
                widthDp >= MIN_TOUCH_TARGET_DP.dp,
            )
        }
        val scrollMatcher = SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange)
        val scrollNodes = composeRule.onAllNodes(scrollMatcher).fetchSemanticsNodes()
        assertTrue("工具行必须只有一个横向滚动视口，实际=${scrollNodes.size}", scrollNodes.size == 1)
        composeRule.onAllNodes(scrollMatcher)[0].getUnclippedBoundsInRoot().let { bounds ->
            val expectedViewportDp = CONTAINER_WIDTH_DP - AppSpacing.screenHorizontal.value * 2f
            val actual = (bounds.right - bounds.left).value
            assertTrue(
                "320dp 容器扣除左右 16dp 内边距后视口应为 $expectedViewportDp dp，实际=$actual",
                kotlin.math.abs(actual - expectedViewportDp) <= 0.5f,
            )
        }
        val viewportBounds = composeRule.onAllNodes(scrollMatcher)[0].getUnclippedBoundsInRoot()
        val viewportWidthDp = (viewportBounds.right - viewportBounds.left).value
        val widths = buttonBounds.map { (it.right - it.left).value }
        val gapsDp = AppSpacing.controlGap.value * (EXPECTED_BUTTON_COUNT - 1)
        return WidthMetrics(
            buttonWidthsDp = widths,
            viewportWidthDp = viewportWidthDp,
            overflowDp = widths.sum() + gapsDp - viewportWidthDp,
        )
    }

    private fun assertNarrowRow(
        descriptions: List<String>,
        metrics: WidthMetrics,
        thresholdDp: Float,
        label: String,
    ) {
        metrics.buttonWidthsDp.forEachIndexed { index, width ->
            assertTrue("$label 第 ${index + 1} 个按钮 width=$width", width >= MIN_TOUCH_TARGET_DP)
        }
        descriptions.dropLast(1).forEach { description ->
            composeRule.onNodeWithContentDescription(description).assertIsDisplayed()
        }
        val queueDescription = descriptions.last()
        composeRule.onNodeWithContentDescription(queueDescription).assertIsNotDisplayed()
        val scrollMatcher = SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange)
        composeRule.onNode(scrollMatcher).performTouchInput { swipeLeft() }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription(queueDescription).assertIsDisplayed()
        assertTrue(
            "$label 溢出量必须可量化且不超过阈值 $thresholdDp dp：" +
                "widths=${metrics.buttonWidthsDp}, viewport=${metrics.viewportWidthDp}, overflow=${metrics.overflowDp}",
            metrics.overflowDp <= thresholdDp,
        )
    }

    @Test
    fun default_chinese_locale_320dp_row_fits_hotspots_and_scrolls_to_queue() {
        val descriptions = renderControls(Locale.SIMPLIFIED_CHINESE, fontScale = 1f)
        assertTrue(
            "默认中文资源应解析为中文按钮描述",
            descriptions.first() == "音轨与字幕",
        )
        val metrics = measure(descriptions)
        assertNarrowRow(descriptions, metrics, DEFAULT_THRESHOLD_DP, "默认字号")
    }

    @Test
    fun font_scale_1_3_320dp_row_fits_hotspots_and_scrolls_to_queue() {
        val descriptions = renderControls(Locale.SIMPLIFIED_CHINESE, fontScale = 1.3f)
        val metrics = measure(descriptions)
        assertNarrowRow(descriptions, metrics, LARGE_FONT_THRESHOLD_DP, "1.3× 字号")
    }

    @Test
    fun english_locale_320dp_row_fits_hotspots_and_scrolls_to_queue() {
        val descriptions = renderControls(Locale.ENGLISH, fontScale = 1f)
        assertTrue(
            "英文 locale 资源应解析为英文按钮描述",
            descriptions.first() == "Audio & subtitles",
        )
        val metrics = measure(descriptions)
        assertNarrowRow(descriptions, metrics, ENGLISH_THRESHOLD_DP, "英文 locale")
    }
}
