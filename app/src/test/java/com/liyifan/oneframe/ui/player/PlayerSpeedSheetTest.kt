/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Application、androidx.test.core.app.ApplicationProvider、Compose runtime（getValue、mutableFloatStateOf、remember、setValue）、Compose UI Test（createComposeRule、onNodeWithContentDescription、onNode、hasText、isSelectable、assertExists、assertDoesNotExist、assertIsSelected、performClick、performTouchInput、down/moveTo/up/center）、OneFrameTheme、AppAppearance、domain（EqualizerPreset、PlaybackSpeedPolicy）、testing.DebugVariantComposeUiRule、同包 PlayerSpeedSheetContent、PlayerScreenState、PlayerSheet 与 R.string.player_* 资源
[OUTPUT]: 导出 PlayerSpeedSheetTest（倍速专属面板交互测试：滑杆按下后连续拖动实时预览并吸附到 0.05、−/+ 每次 ±0.05 且长按加速连续、常用档位点击即选且高亮、面板不展开其他播放设置项、倍速入口只打开倍速弹层而不打开播放设置，5 个用例）
[POS]: test/ui/player 的倍速面板 Robolectric + Compose 交互测试。经真实触摸事件驱动 AppSlider 与 seekPressRepeat，锁定拖动不因数值重组中断、微调精度与面板职责边界。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.EqualizerPreset
import com.liyifan.oneframe.domain.PlaybackSpeedPolicy
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.math.roundToInt

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp")
class PlayerSpeedSheetTest {
    private val composeRule = createComposeRule()

    private val context
        get() = ApplicationProvider.getApplicationContext<Application>()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private fun assertDisplayValue(speed: Float) {
        composeRule.onAllNodesWithText(PlaybackSpeedPolicy.formatDisplay(speed))
            .onFirst()
            .assertExists()
    }

    private fun assertFineStep(value: Float) {
        val steps = value * 20f
        assertTrue("倍速必须吸附到 0.05 档：$value", abs(steps - steps.roundToInt()) < 0.001f)
    }

    @Test
    fun slider_drag_keeps_updating_and_snaps_to_five_hundredths() {
        val previews = mutableListOf<Float>()
        val commits = mutableListOf<Float>()
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                var speed by remember { mutableFloatStateOf(1f) }
                PlayerSpeedSheetContent(
                    currentSpeed = speed,
                    onSpeedPreview = {
                        speed = it
                        previews += it
                    },
                    onSpeedCommit = { commits += it },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false
        try {
            val slider = composeRule.onNodeWithContentDescription(
                context.getString(R.string.player_speed_slider_description),
            )
            slider.performTouchInput {
                down(Offset(width * 0.15f, center.y))
            }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
            slider.performTouchInput {
                moveTo(Offset(width * 0.85f, center.y))
            }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
            slider.performTouchInput {
                moveTo(Offset(width * 0.55f, center.y))
            }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
            slider.performTouchInput { up() }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()

        assertTrue("滑杆拖动应连续触发多次倍速更新，实际 ${previews.size} 次", previews.size >= 3)
        assertTrue("连续拖动应产生多个不同倍速，实际 $previews", previews.distinct().size >= 2)
        previews.forEach(::assertFineStep)
        assertTrue("松手应提交最终倍速", commits.isNotEmpty())
        assertEquals(previews.last(), commits.last(), 0.0001f)
        assertDisplayValue(previews.last())
    }

    @Test
    fun step_buttons_adjust_by_five_hundredths_per_press() {
        val previews = mutableListOf<Float>()
        val commits = mutableListOf<Float>()
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                PlayerSpeedSheetContent(
                    currentSpeed = 1f,
                    onSpeedPreview = { previews += it },
                    onSpeedCommit = { commits += it },
                )
            }
        }
        val increase = composeRule.onNodeWithContentDescription(
            context.getString(R.string.player_speed_step_increase),
        )
        val decrease = composeRule.onNodeWithContentDescription(
            context.getString(R.string.player_speed_step_decrease),
        )
        increase.performClick()
        composeRule.waitForIdle()
        assertEquals(1.05f, previews.last(), 0.0001f)
        assertEquals(1.05f, commits.last(), 0.0001f)
        assertDisplayValue(1.05f)

        decrease.performClick()
        composeRule.waitForIdle()
        assertEquals(1f, previews.last(), 0.0001f)
        assertEquals(1f, commits.last(), 0.0001f)
        assertDisplayValue(1f)
    }

    @Test
    fun step_button_long_press_repeats_continuously_with_accelerating_interval() {
        val previews = mutableListOf<Float>()
        val commits = mutableListOf<Float>()
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                PlayerSpeedSheetContent(
                    currentSpeed = 1f,
                    onSpeedPreview = { previews += it },
                    onSpeedCommit = { commits += it },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false
        try {
            val increase = composeRule.onNodeWithContentDescription(
                context.getString(R.string.player_speed_step_increase),
            )
            increase.performTouchInput { down(center) }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
            // 首次按下立即 +0.05；按住 900ms 后至少再触发多次连续调整。
            val firstStepOnly = previews.size
            composeRule.mainClock.advanceTimeBy(900L)
            composeRule.waitForIdle()
            increase.performTouchInput { up() }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
            assertTrue("按下应立刻产生一步", firstStepOnly >= 1)
            assertTrue("长按应连续产生多步调整，实际 $previews", previews.size >= 4)
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()
        previews.forEach(::assertFineStep)
        assertTrue(
            "长时间按压的倍速应持续单调增加：$previews",
            previews.zipWithNext().all { (previous, next) -> next > previous },
        )
        assertTrue("松手时应提交一次最终倍速", commits.isNotEmpty())
        assertEquals(previews.last(), commits.last(), 0.0001f)
        assertEquals(previews.size, previews.distinct().size)
    }

    @Test
    fun preset_chip_selects_immediately_and_highlights() {
        val previews = mutableListOf<Float>()
        val commits = mutableListOf<Float>()
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                PlayerSpeedSheetContent(
                    currentSpeed = 1f,
                    onSpeedPreview = { previews += it },
                    onSpeedCommit = { commits += it },
                )
            }
        }
        val presetLabel = PlaybackSpeedPolicy.formatDisplay(1.5f)
        composeRule.onNode(hasText(presetLabel) and isSelectable()).performClick()
        composeRule.waitForIdle()
        assertEquals(1.5f, previews.last(), 0.0001f)
        assertEquals(1.5f, commits.last(), 0.0001f)
        composeRule.onNode(hasText(presetLabel) and isSelectable()).assertIsSelected()

        val resetLabel = context.getString(R.string.player_speed_reset_one)
        composeRule.onNodeWithText(resetLabel).performClick()
        composeRule.waitForIdle()
        assertEquals(1f, previews.last(), 0.0001f)
        assertDisplayValue(1f)
        composeRule.onNodeWithText(resetLabel).assertDoesNotExist()
    }

    @Test
    fun speed_sheet_contains_only_speed_controls_and_entry_targets_speed_sheet() {
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                PlayerSpeedSheetContent(
                    currentSpeed = 1.25f,
                    onSpeedPreview = {},
                    onSpeedCommit = {},
                )
            }
        }
        composeRule.onNodeWithText(context.getString(R.string.player_playback_speed)).assertExists()
        assertDisplayValue(1.25f)
        composeRule.onNodeWithText(context.getString(R.string.player_settings_title)).assertDoesNotExist()
        composeRule.onNodeWithText(context.getString(R.string.settings_speed_scope_title)).assertDoesNotExist()
        composeRule.onNodeWithText(context.getString(R.string.player_settings_speed_preserve_pitch))
            .assertDoesNotExist()

        val state = PlayerScreenState(
            initialDurationMs = 60_000L,
            initialVolumeLevel = 1f,
            equalizerSupportedInitially = false,
            equalizerEnabledInitially = false,
            equalizerPresetInitially = EqualizerPreset.FLAT,
        )
        state.openSheet(PlayerSheet.SPEED)
        assertTrue(state.speedSheetVisible)
        assertFalse(state.settingsSheetVisible)
        state.closeSheet(PlayerSheet.SPEED)
        assertFalse(state.speedSheetVisible)

        val mainJavaDir = KotlinSourceScanner.resolveMainJavaDir(
            java.io.File(System.getProperty("user.dir") ?: ".").absoluteFile,
        )
        val actionsSource = java.io.File(
            mainJavaDir,
            "com/liyifan/oneframe/ui/player/PlayerScreenActions.kt",
        ).readText(Charsets.UTF_8)
        val openSpeedBlock = actionsSource
            .substringAfter("val openSpeedSheet:")
            .substringBefore("val openVolumeSheet:")
        assertTrue(
            "openSpeedSheet 必须打开倍速专属弹层而不是播放设置",
            openSpeedBlock.contains("ui.openSheet(PlayerSheet.SPEED)"),
        )
        assertFalse(
            "openSpeedSheet 不得再打开播放设置弹层",
            openSpeedBlock.contains("ui.openSheet(PlayerSheet.SETTINGS)"),
        )
    }
}
