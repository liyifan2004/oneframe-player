/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Application、androidx.test.core.app.ApplicationProvider、Compose runtime（CompositionLocalProvider、getValue、mutableFloatStateOf、remember、setValue）、Compose UI Test（createComposeRule、onNodeWithContentDescription、onAllNodesWithText、onNodeWithText、hasText、isSelectable、assertExists、assertDoesNotExist、assertCountEquals、performClick、performTouchInput、down/moveTo/up/center）、OneFrameTheme、AppAppearance、domain（EqualizerPreset、PlaybackSpeedPolicy）、ui.components（AppHapticsController、HapticTier、LocalAppHaptics）、testing.DebugVariantComposeUiRule、同包 PlayerSpeedSheetContent、PlayerScreenState、PlayerSheet 与 R.string.player_* 资源
[OUTPUT]: 导出 PlayerSpeedSheetTest（倍速面板刻度尺交互测试：拖动实时预览并吸附 0.05 且覆盖 0.25×–4.0×、主刻度标签点击跳值并保留 1.0× 重置、0.5 倍数强震其余轻震与松手确认、面板无胶囊堆与加减按钮、面板不展开其他播放设置项且倍速入口只打开倍速弹层，5 个用例）
[POS]: test/ui/player 的倍速面板 Robolectric + Compose 交互测试。经真实触摸事件驱动 AppRuler，锁定拖动不因数值重组中断、0.25×–4.0× 现有范围与 0.05 精度、标签跳值与震动分级，以及 G-39 去掉胶囊堆与加减按钮后的职责边界。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.EqualizerPreset
import com.liyifan.oneframe.domain.PlaybackSpeedPolicy
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.components.AppHapticsController
import com.liyifan.oneframe.ui.components.HapticTier
import com.liyifan.oneframe.ui.components.LocalAppHaptics
import com.liyifan.oneframe.ui.theme.AppComponentTokens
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

    private val recordedHaptics = mutableListOf<HapticTier>()
    private val recordingController = AppHapticsController { tier -> recordedHaptics.add(tier) }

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

    private fun xForSpeed(value: Float, widthPx: Float, density: Density): Float {
        val insetPx = with(density) { AppComponentTokens.RulerHorizontalInset.toPx() }
        val fraction = (value - PlaybackSpeedPolicy.MIN_SPEED) /
            (PlaybackSpeedPolicy.MAX_SPEED - PlaybackSpeedPolicy.MIN_SPEED)
        return insetPx + fraction * (widthPx - insetPx * 2f)
    }

    private fun setSpeedSheetContent(
        initialSpeed: Float,
        onPreview: (Float) -> Unit,
        onCommit: (Float) -> Unit,
    ) {
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                CompositionLocalProvider(LocalAppHaptics provides recordingController) {
                    var speed by remember { mutableFloatStateOf(initialSpeed) }
                    PlayerSpeedSheetContent(
                        currentSpeed = speed,
                        onSpeedPreview = {
                            speed = it
                            onPreview(it)
                        },
                        onSpeedCommit = onCommit,
                    )
                }
            }
        }
    }

    @Test
    fun ruler_drag_previews_snaps_to_five_hundredths_and_commits_on_release() {
        val previews = mutableListOf<Float>()
        val commits = mutableListOf<Float>()
        setSpeedSheetContent(initialSpeed = 1f, onPreview = { previews += it }, onCommit = { commits += it })
        composeRule.waitForIdle()
        val ruler = composeRule.onNodeWithContentDescription(
            context.getString(R.string.player_speed_slider_description),
        )
        val widthPx = ruler.fetchSemanticsNode().size.width.toFloat()
        val density = composeRule.density
        composeRule.mainClock.autoAdvance = false
        try {
            ruler.performTouchInput {
                down(Offset(xForSpeed(0.4f, widthPx, density), center.y))
            }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
            ruler.performTouchInput {
                moveTo(Offset(xForSpeed(2.2f, widthPx, density), center.y))
            }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
            ruler.performTouchInput {
                moveTo(Offset(xForSpeed(1.25f, widthPx, density), center.y))
            }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
            ruler.performTouchInput { up() }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()

        assertTrue("刻度尺拖动应连续触发多次倍速更新，实际 ${previews.size} 次", previews.size >= 3)
        assertTrue("连续拖动应产生多个不同倍速，实际 $previews", previews.distinct().size >= 2)
        previews.forEach(::assertFineStep)
        assertTrue("松手应提交最终倍速", commits.isNotEmpty())
        assertEquals(previews.last(), commits.last(), 0.0001f)
        assertDisplayValue(previews.last())
    }

    @Test
    fun major_tick_label_click_jumps_and_commits_including_reset_to_normal() {
        val previews = mutableListOf<Float>()
        val commits = mutableListOf<Float>()
        setSpeedSheetContent(initialSpeed = 1f, onPreview = { previews += it }, onCommit = { commits += it })
        val oneAndHalf = PlaybackSpeedPolicy.formatDisplay(1.5f)
        composeRule.onNodeWithContentDescription(oneAndHalf).performClick()
        composeRule.waitForIdle()
        assertEquals(1.5f, previews.last(), 0.0001f)
        assertEquals(1.5f, commits.last(), 0.0001f)
        assertDisplayValue(1.5f)
        assertEquals(listOf(HapticTier.SELECT), recordedHaptics)

        val normal = PlaybackSpeedPolicy.formatDisplay(1f)
        composeRule.onNodeWithContentDescription(normal).performClick()
        composeRule.waitForIdle()
        assertEquals(1f, previews.last(), 0.0001f)
        assertEquals(1f, commits.last(), 0.0001f)
        assertDisplayValue(1f)
        assertEquals(listOf(HapticTier.SELECT, HapticTier.SELECT), recordedHaptics)
    }

    @Test
    fun haptics_are_strong_on_half_multiples_and_light_otherwise() {
        var speed by mutableFloatStateOf(1.25f)
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                CompositionLocalProvider(LocalAppHaptics provides recordingController) {
                    PlayerSpeedSheetContent(
                        currentSpeed = speed,
                        onSpeedPreview = { speed = it },
                        onSpeedCommit = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val ruler = composeRule.onNodeWithContentDescription(
            context.getString(R.string.player_speed_slider_description),
        )
        val widthPx = ruler.fetchSemanticsNode().size.width.toFloat()
        val density = composeRule.density
        composeRule.mainClock.autoAdvance = false
        try {
            ruler.performTouchInput { down(Offset(xForSpeed(1.25f, widthPx, density), center.y)) }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
            // 1.25 → 1.30：不是 0.5 的倍数，轻震。
            ruler.performTouchInput { moveTo(Offset(xForSpeed(1.30f, widthPx, density), center.y)) }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
            // 1.30 → 1.50：跨到 0.5 的倍数，强震。
            ruler.performTouchInput { moveTo(Offset(xForSpeed(1.50f, widthPx, density), center.y)) }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
            // 1.50 → 1.55：离开强档到普通档位，轻震。
            ruler.performTouchInput { moveTo(Offset(xForSpeed(1.55f, widthPx, density), center.y)) }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
            ruler.performTouchInput { up() }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()
        assertEquals(
            listOf(HapticTier.TAP, HapticTier.SELECT, HapticTier.TAP, HapticTier.SELECT),
            recordedHaptics,
        )
    }

    @Test
    fun speed_sheet_removes_preset_chips_and_step_buttons_but_keeps_full_range() {
        val previews = mutableListOf<Float>()
        val commits = mutableListOf<Float>()
        setSpeedSheetContent(initialSpeed = 1f, onPreview = { previews += it }, onCommit = { commits += it })
        val ruler = composeRule.onNodeWithContentDescription(
            context.getString(R.string.player_speed_slider_description),
        )
        val widthPx = ruler.fetchSemanticsNode().size.width.toFloat()
        val density = composeRule.density
        // 拖到最左/最右仍保留现有 0.25×–4.0× 范围，不砍功能。
        ruler.performTouchInput {
            down(Offset(xForSpeed(2f, widthPx, density), center.y))
            moveTo(Offset(0f, center.y))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(PlaybackSpeedPolicy.MIN_SPEED, previews.last(), 0.0001f)
        assertEquals(PlaybackSpeedPolicy.MIN_SPEED, commits.last(), 0.0001f)
        ruler.performTouchInput {
            down(Offset(xForSpeed(2f, widthPx, density), center.y))
            moveTo(Offset(widthPx, center.y))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(PlaybackSpeedPolicy.MAX_SPEED, previews.last(), 0.0001f)
        assertEquals(PlaybackSpeedPolicy.MAX_SPEED, commits.last(), 0.0001f)

        // 去掉 8 个预设胶囊与加减按钮：不再存在可选中芯片、旧预设 0.75×、旧步进符号与恢复按钮。
        composeRule.onAllNodes(isSelectable()).assertCountEquals(0)
        composeRule.onAllNodesWithText(PlaybackSpeedPolicy.formatDisplay(0.75f)).assertCountEquals(0)
        composeRule.onAllNodesWithText("+").assertCountEquals(0)
        composeRule.onAllNodesWithText("\u2212").assertCountEquals(0)
        composeRule.onAllNodesWithText("恢复 1.0×").assertCountEquals(0)
        // 主刻度标签 0.5 到 4.0 均存在且可点击。
        PlaybackSpeedPolicy.RULER_MAJOR_SPEEDS.forEach { speed ->
            composeRule.onNodeWithContentDescription(PlaybackSpeedPolicy.formatDisplay(speed)).assertExists()
        }
    }

    @Test
    fun speed_sheet_contains_only_ruler_speed_controls_and_entry_targets_speed_sheet() {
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
        assertSpeedSheetSourceWiring()
    }

    private fun assertSpeedSheetSourceWiring() {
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
        val speedSheetSource = java.io.File(
            mainJavaDir,
            "com/liyifan/oneframe/ui/player/PlayerSpeedSheet.kt",
        ).readText(Charsets.UTF_8)
        assertTrue(
            "倍速面板必须使用 AppRuler 并沿用 0.25×–4.0× 与 0.05 步长",
            speedSheetSource.contains("AppRuler(") &&
                speedSheetSource.contains("PlaybackSpeedPolicy.MIN_SPEED..PlaybackSpeedPolicy.MAX_SPEED") &&
                speedSheetSource.contains("PlaybackSpeedPolicy.FINE_STEP") &&
                speedSheetSource.contains("PlaybackSpeedPolicy.RULER_MAJOR_SPEEDS") &&
                speedSheetSource.contains("PlaybackSpeedPolicy.snapToFineStep("),
        )
        assertTrue(
            "倍速次刻度必须按 0.25× 抽稀且不改 0.05× 吸附步长",
            speedSheetSource.contains("minorTickStep = PlaybackSpeedPolicy.RULER_MINOR_TICK_STEP") &&
                speedSheetSource.contains("step = PlaybackSpeedPolicy.FINE_STEP") &&
                !speedSheetSource.contains("minorTickStep = PlaybackSpeedPolicy.FINE_STEP"),
        )
        assertTrue(
            "倍速面板不得保留胶囊堆、加减按钮与旧滑杆",
            !speedSheetSource.contains("ChoiceChip") &&
                !speedSheetSource.contains("AppSlider(") &&
                !speedSheetSource.contains("seekPressRepeat") &&
                !speedSheetSource.contains("player_speed_step_"),
        )
    }
}
