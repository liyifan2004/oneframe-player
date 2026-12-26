/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Application、Context、Configuration、Locale、androidx.test.core.app.ApplicationProvider、Compose runtime（Composable、CompositionLocalProvider、LocalContext/LocalConfiguration/LocalResources、mutableFloatStateOf）、Compose foundation（Box、width、fillMaxWidth）、Compose UI Test（createComposeRule、onNodeWithContentDescription、onNodeWithText、onNode、getUnclippedBoundsInRoot、assertIsDisplayed、performTouchInput、swipeLeft、longClick、SemanticsMatcher）、Compose ui SemanticsProperties、OneFrameTheme、AppAppearance/AppThemeMode/AppAccentId、ui.player.PlayerBottomControlsLive 与测试规则 DebugVariantComposeUiRule、formatPlaybackSpeed、playerUtilityButtonDescription、R.string.player_* 资源与 JUnit RuleChain
[OUTPUT]: 导出 PlayerUtilityButtonRowWidthTest（320dp/1.0×、320dp/1.5×、400dp/1.5× 下五个高频入口首屏可见且按队列/倍速/定时/锁定/音量顺序排列、每按钮热区 ≥48dp、400dp 下工具图标中心距 52dp 与右边缘 16dp 内缩、倍速胶囊 1.0×/1.2×/4.0× 三态 48dp 等宽、滚动区内滑动后固定入口不位移、长按播放队列显示说明气泡，7 个用例）
[POS]: test/ui/player 的底栏工具行窄屏与长按说明 Robolectric + Compose 渲染测试。经真实 PlayerBottomControlsLive 渲染固定首屏区与滚动区，按 getUnclippedBoundsInRoot 测量每个按钮宽高与排列顺序；新增 52dp 图标中心距、右边缘 16dp 内缩与倍速三态等宽断言。经 RuleChain 以 DebugVariantComposeUiRule 在 release 变体跳过。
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.VolumeGainPolicy
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.formatPlaybackSpeed
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

private const val MIN_TOUCH_TARGET_DP: Float = 48f

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp")
class PlayerUtilityButtonRowWidthTest {
    private val composeRule = createComposeRule()

    private val baseContext: Context
        get() = ApplicationProvider.getApplicationContext()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private fun localizedContext(locale: Locale): Context {
        val configuration = Configuration(baseContext.resources.configuration).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
        return baseContext.createConfigurationContext(configuration)
    }

    private fun pinnedDescriptions(context: Context): List<String> {
        val speedLabel = formatPlaybackSpeed(1f)
        return listOf(
            context.getString(R.string.player_playback_queue),
            playerUtilityButtonDescription(
                context.getString(R.string.player_playback_speed),
                speedLabel,
            ),
            context.getString(R.string.player_sleep_timer_title),
            playerUtilityButtonDescription(
                context.getString(R.string.player_playback_volume),
                VolumeGainPolicy.percentLabel(1f),
            ),
            context.getString(R.string.player_lock_controls),
        )
    }

    private fun renderControls(
        locale: Locale,
        fontScale: Float,
        containerWidthDp: Float,
    ): List<String> {
        val localized = localizedContext(locale)
        val descriptions = pinnedDescriptions(localized)
        composeRule.setContent {
            val context = LocalContext.current
            val localeContext = remember(context, locale) { localizedContext(locale) }
            val controls: @Composable () -> Unit = {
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

    private fun assertPinnedEntryPointsVisible(
        descriptions: List<String>,
        containerWidthDp: Float,
        label: String,
    ) {
        val bounds = descriptions.map { description ->
            composeRule.onNodeWithContentDescription(description)
                .assertExists()
                .assertIsDisplayed()
                .getUnclippedBoundsInRoot()
        }
        bounds.forEachIndexed { index, bound ->
            val width = bound.right - bound.left
            val height = bound.bottom - bound.top
            assertTrue(
                "$label 第 ${index + 1} 个高频按钮热区不得小于 48dp：width=$width $height",
                width >= MIN_TOUCH_TARGET_DP.dp && height >= MIN_TOUCH_TARGET_DP.dp,
            )
            assertTrue(
                "$label 第 ${index + 1} 个高频按钮必须位于容器可视宽度内：left=${bound.left} right=${bound.right}",
                bound.left >= 0.dp && bound.right <= containerWidthDp.dp + 0.5.dp,
            )
        }
        // 依次验证渲染顺序为：队列、倍速、定时、音量、锁定（同一行从左到右，换行后下一行在下方）。
        bounds.zipWithNext().forEachIndexed { index, (first, second) ->
            val sameRowAfter = kotlin.math.abs(first.top.value - second.top.value) < 0.1f &&
                second.left.value > first.left.value + 0.1f
            val nextRow = second.top.value > first.top.value + 0.1f
            assertTrue(
                "$label 第 ${index + 1} 与第 ${index + 2} 个高频入口顺序不符：" +
                    "first=$first second=$second",
                sameRowAfter || nextRow,
            )
        }
    }

    @Test
    fun narrow_320dp_default_font_keeps_all_pinned_entries_visible() {
        val descriptions = renderControls(Locale.SIMPLIFIED_CHINESE, fontScale = 1f, containerWidthDp = 320f)
        assertTrue(
            "默认中文资源应解析为中文按钮描述",
            descriptions.first() == "播放队列" && descriptions[1].startsWith("播放速度"),
        )
        assertPinnedEntryPointsVisible(descriptions, 320f, "320dp/1.0×")
    }

    @Test
    fun narrow_320dp_large_font_keeps_all_pinned_entries_visible() {
        val descriptions = renderControls(Locale.SIMPLIFIED_CHINESE, fontScale = 1.5f, containerWidthDp = 320f)
        assertPinnedEntryPointsVisible(descriptions, 320f, "320dp/1.5×")
    }

    @Test
    fun wide_400dp_large_font_pinned_entries_do_not_scroll_out() {
        val descriptions = renderControls(Locale.ENGLISH, fontScale = 1.5f, containerWidthDp = 400f)
        assertTrue("英文 locale 资源应解析为英文按钮描述", descriptions.first() == "Playback queue")
        assertPinnedEntryPointsVisible(descriptions, 400f, "400dp/1.5×")
        val queueBoundBefore = composeRule.onNodeWithContentDescription(descriptions.first())
            .getUnclippedBoundsInRoot()
        val scrollMatcher = SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange)
        val scrollNodes = composeRule.onAllNodes(scrollMatcher).fetchSemanticsNodes()
        if (scrollNodes.isNotEmpty()) {
            composeRule.onAllNodes(scrollMatcher)[0].performTouchInput { swipeLeft() }
            composeRule.waitForIdle()
        }
        val queueBoundAfter = composeRule.onNodeWithContentDescription(descriptions.first())
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        assertTrue(
            "滚动低频区不得把固定首屏的播放队列滚出：" +
                "before=$queueBoundBefore after=$queueBoundAfter",
            kotlin.math.abs(queueBoundBefore.left.value - queueBoundAfter.left.value) < 0.1f &&
                kotlin.math.abs(queueBoundBefore.top.value - queueBoundAfter.top.value) < 0.1f,
        )
    }

    @Test
    fun utility_tool_row_uses_fifty_two_dp_icon_pitch_and_right_inset() {
        val descriptions = renderControls(Locale.SIMPLIFIED_CHINESE, fontScale = 1f, containerWidthDp = 400f)
        val bounds = descriptions.map { description ->
            composeRule.onNodeWithContentDescription(description)
                .assertExists()
                .assertIsDisplayed()
                .getUnclippedBoundsInRoot()
        }
        val centers = bounds.map { (it.left.value + it.right.value) / 2f }
        centers.zipWithNext().forEachIndexed { index, (first, second) ->
            assertEquals(
                "第 ${index + 1} 与第 ${index + 2} 个工具图标中心距应为 48+4=52dp",
                52f,
                second - first,
                1f,
            )
        }
        bounds.forEach { bound ->
            assertEquals("工具槽位宽度保持 48dp 触控目标", 48f, (bound.right - bound.left).value, 1f)
        }
        assertEquals(
            "最右锁定按钮 right = 400dp − 16dp 安全内缩",
            384f,
            bounds.last().right.value,
            2f,
        )
    }

    @Test
    fun speed_capsule_width_is_identical_for_1_0_1_2_and_4_0() {
        val speed = mutableFloatStateOf(1f)
        val speedContentDescription = baseContext.getString(R.string.player_playback_speed)
        composeRule.setContent {
            OneFrameTheme(
                appearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER),
                fontScale = 1f,
            ) {
                Box(modifier = Modifier.width(400.dp)) {
                    PlayerBottomControlsLive(
                        positionMs = { 60_000L },
                        bufferedPositionMs = { 60_000L },
                        durationMs = { 120_000L },
                        timerLabel = { null },
                        speed = { speed.floatValue },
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
        val widths = listOf(1f, 1.2f, 4f).map { target ->
            composeRule.runOnUiThread { speed.floatValue = target }
            composeRule.waitForIdle()
            val description = playerUtilityButtonDescription(speedContentDescription, formatPlaybackSpeed(target))
            val bound = composeRule.onNodeWithContentDescription(description)
                .assertExists()
                .assertIsDisplayed()
                .getUnclippedBoundsInRoot()
            (bound.right - bound.left).value
        }
        widths.forEach { width ->
            assertEquals("倍速胶囊宽度应保持 48dp 槽位：$widths", AppComponentTokens.TouchTarget.value, width, 1f)
        }
        assertTrue("1.0× / 1.2× / 4.0× 三态宽度必须相同（±1dp）：$widths", widths.max() - widths.min() <= 1f)
    }

    @Test
    fun long_press_queue_button_shows_hint_description() {
        val descriptions = renderControls(Locale.SIMPLIFIED_CHINESE, fontScale = 1f, containerWidthDp = 400f)
        val hint = localizedContext(Locale.SIMPLIFIED_CHINESE).getString(R.string.player_queue_hint)
        assertTrue("队列长按说明资源必须非空", hint.isNotBlank())
        composeRule.onNodeWithText(hint).assertDoesNotExist()
        composeRule.onNodeWithContentDescription(descriptions.first()).performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(hint).assertExists()
    }

    @Test
    fun queue_drop_target_picks_nearest_visible_item_center() {
        val centers = listOf(0 to 100f, 1 to 200f, 2 to 300f)
        assertTrue(resolveQueueDropTargetIndex(0, 90f, centers) == 0)
        assertTrue(resolveQueueDropTargetIndex(0, 160f, centers) == 1)
        assertTrue(resolveQueueDropTargetIndex(0, 280f, centers) == 2)
        assertTrue(resolveQueueDropTargetIndex(2, 20f, emptyList()) == 2)
    }
}
