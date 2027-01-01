/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Application、androidx.test.core.app.ApplicationProvider、Compose foundation（background、Column、fillMaxWidth、height）、runtime（CompositionLocalProvider、getValue、mutableStateOf、remember、setValue）、Compose UI Test（createComposeRule、SemanticsNodeInteraction、onNodeWithContentDescription/onNodeWithText/onNodeWithTag/onAllNodes、hasScrollAction、assert*、performTouchInput（click/down/moveTo/up/doubleClick/center）、performSemanticsAction）、Compose semantics（SemanticsActions、SemanticsMatcher、SemanticsProperties、Role/Text/getOrNull）、OneFrameTheme、AppAppearance、domain（AudioEqualizerPolicy、EqualizerPreset）、ui.components（AppHapticsController、HapticTier、LocalAppHaptics、AppSliderOptions、appSliderHapticTier、appSliderSnapValue、appSliderValueForPosition、snapAppSliderFraction）、ui.theme（AppIconSize、appDesignPalette）、testing.DebugVariantComposeUiRule、同包 VolumeSheetContent、VOLUME_SHEET_SCROLL_HINT_TEST_TAG 与 R.string.player_* 资源
[OUTPUT]: 导出 Q20EqualizerPanelTest（Q20 均衡器面板交互与相对边界门禁：开关行整行与开关本体点击一致且唯一 Role.Switch 节点与 SELECT 触觉、不支持时单开关禁用、频段 AppSlider 0 dB 磁吸 ±1 dB 与轻震/0 dB 强震与拖动预览松手提交及滑杆/增益标签零重排、双击归零提交、AppSlider 纯规则吸附/磁吸/触觉分级与整数网格窗口、均衡器开启溢出时底部滚动提示出现并滚到底消失、5 段滑杆相对边界实测，8 个用例）
[POS]: test/ui/player 的 Q20 均衡器开关行与 5 段频段滑杆验收测试。经真实触摸事件与语义 boundsInRoot 验证 AppSwitch 整行 toggleable、AppSlider 磁吸/触觉/双击与边界稳定。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.center
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.down
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.moveTo
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AudioEqualizerPolicy
import com.liyifan.oneframe.domain.EqualizerPreset
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.components.AppHapticsController
import com.liyifan.oneframe.ui.components.AppSliderOptions
import com.liyifan.oneframe.ui.components.HapticTier
import com.liyifan.oneframe.ui.components.LocalAppHaptics
import com.liyifan.oneframe.ui.components.appSliderHapticTier
import com.liyifan.oneframe.ui.components.appSliderSnapValue
import com.liyifan.oneframe.ui.components.appSliderValueForPosition
import com.liyifan.oneframe.ui.components.snapAppSliderFraction
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.appDesignPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
class Q20EqualizerPanelTest {
    private val composeRule = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    private val recordedHaptics = mutableListOf<HapticTier>()
    private val recordingController = AppHapticsController { tier -> recordedHaptics.add(tier) }

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private val rulerDescription get() = context.getString(R.string.player_volume_slider_description)
    private val equalizerSwitchDescription get() = context.getString(R.string.player_equalizer_switch_description)

    private fun bandDescription(index: Int): String = context.getString(R.string.player_equalizer_band_description, AudioEqualizerPolicy.customLabel(index))

    private fun pxToDp(px: Float, density: Density): Float = px / density.density

    private fun settleSingleFrame() {
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
    }

    @Composable
    private fun Stage(content: @Composable () -> Unit) {
        OneFrameTheme(appearance = AppAppearance(), fontScale = 1f) {
            CompositionLocalProvider(LocalAppHaptics provides recordingController) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(appDesignPalette.surface),
                ) {
                    content()
                }
            }
        }
    }

    private fun setSwitchSheet(
        initialEnabled: Boolean = false,
        supported: Boolean = true,
        toggles: MutableList<Boolean>,
    ) {
        composeRule.setContent {
            Stage {
                var enabled by remember { mutableStateOf(initialEnabled) }
                VolumeSheetContent(
                    level = 1f,
                    onLevelChange = {},
                    onCommit = {},
                    onDismiss = {},
                    equalizerSupported = supported,
                    equalizerEnabled = enabled,
                    onEqualizerEnabledChange = {
                        enabled = it
                        toggles += it
                    },
                    bandValues = listOf(0, 0, 0, 0, 0),
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun setBandSheet(
        initialBands: List<Int>,
        previews: MutableList<Pair<Int, Int>>,
        commits: MutableList<Pair<Int, Int>>,
    ) {
        composeRule.setContent {
            Stage {
                var bands by remember { mutableStateOf(initialBands) }
                VolumeSheetContent(
                    level = 1f,
                    onLevelChange = {},
                    onCommit = {},
                    onDismiss = {},
                    equalizerSupported = true,
                    equalizerEnabled = true,
                    selectedPreset = EqualizerPreset.CUSTOM,
                    bandValues = bands,
                    onBandChange = { index, level ->
                        bands = bands.toMutableList().also { it[index] = level }
                        previews += index to level
                    },
                    onBandChangeFinished = { index, level ->
                        commits += index to level
                    },
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun nodeBoundsOfContentDescription(description: String): Rect = composeRule.onNodeWithContentDescription(description).fetchSemanticsNode().boundsInRoot

    private fun bandSliderWidthPx(index: Int): Float = composeRule.onNodeWithContentDescription(bandDescription(index)).fetchSemanticsNode().size.width.toFloat()

    private fun xForBandDb(db: Float, widthPx: Float, density: Density): Float {
        val thumbRadiusPx = with(density) { (AppIconSize.inline / 2f).toPx() }
        val span = AudioEqualizerPolicy.MAX_GAIN_DB.toFloat() - AudioEqualizerPolicy.MIN_GAIN_DB.toFloat()
        val fraction = (db - AudioEqualizerPolicy.MIN_GAIN_DB.toFloat()) / span
        return thumbRadiusPx + fraction * (widthPx - thumbRadiusPx * 2f)
    }

    private fun gainLabelBounds(): List<Rect> = composeRule.onAllNodes(
        SemanticsMatcher("dB gain label") { node ->
            val texts = node.config.getOrNull(SemanticsProperties.Text)
            texts != null && texts.any { text -> text.text.endsWith(" dB") }
        },
    ).fetchSemanticsNodes().map { it.boundsInRoot }

    private fun moveBandPointer(
        slider: SemanticsNodeInteraction,
        db: Float,
        widthPx: Float,
        density: Density,
    ) {
        slider.performTouchInput { moveTo(Offset(xForBandDb(db, widthPx, density), center.y)) }
        settleSingleFrame()
    }

    private fun assertEqualAcrossBands(
        before: List<Rect>,
        after: List<Rect>,
        label: String,
    ) {
        assertEquals(label, before.size, after.size)
        after.zip(before).forEachIndexed { index, (current, baseline) ->
            assertTrue(
                "$label $index 边界不得变化：$baseline → $current",
                abs(current.left - baseline.left) <= 0.5f &&
                    abs(current.top - baseline.top) <= 0.5f &&
                    abs(current.width - baseline.width) <= 0.5f &&
                    abs(current.height - baseline.height) <= 0.5f,
            )
        }
    }

    @Test
    fun equalizer_switch_row_toggles_from_row_and_switch_area_with_single_semantic_node_and_select_haptics() {
        val toggles = mutableListOf<Boolean>()
        setSwitchSheet(toggles = toggles)
        val switchSemantics = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)
        composeRule.onAllNodes(switchSemantics).assertCountEquals(1)
        val row = composeRule.onNodeWithContentDescription(equalizerSwitchDescription)
        row.assertExists().assertIsDisplayed()
        val rowBoundsBefore = nodeBoundsOfContentDescription(equalizerSwitchDescription)
        val rulerBoundsBefore = nodeBoundsOfContentDescription(rulerDescription)

        row.performTouchInput { click(Offset(width * 0.2f, height / 2f)) }
        composeRule.waitForIdle()
        assertEquals(listOf(true), toggles)
        assertEquals(listOf(HapticTier.SELECT), recordedHaptics)
        AudioEqualizerPolicy.BAND_CENTER_FREQUENCIES_HZ.indices.forEach { index ->
            composeRule.onNodeWithContentDescription(bandDescription(index)).assertExists()
        }
        assertEquals(rowBoundsBefore, nodeBoundsOfContentDescription(equalizerSwitchDescription))
        assertEquals(rulerBoundsBefore, nodeBoundsOfContentDescription(rulerDescription))

        row.performTouchInput { click(Offset(width - 24f, height / 2f)) }
        composeRule.waitForIdle()
        assertEquals(listOf(true, false), toggles)
        assertEquals(listOf(HapticTier.SELECT, HapticTier.SELECT), recordedHaptics)
        composeRule.onAllNodes(switchSemantics).assertCountEquals(1)
        composeRule.onNodeWithContentDescription(bandDescription(0)).assertDoesNotExist()
        assertEquals(rowBoundsBefore, nodeBoundsOfContentDescription(equalizerSwitchDescription))
    }

    @Test
    fun unsupported_equalizer_shows_disabled_single_switch_row() {
        setSwitchSheet(supported = false, toggles = mutableListOf())
        composeRule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .assertCountEquals(1)
        composeRule.onNodeWithContentDescription(equalizerSwitchDescription).assertIsNotEnabled()
        composeRule.onNodeWithText(context.getString(R.string.player_equalizer_unsupported))
            .assertExists()
    }

    @Test
    fun band_sliders_use_app_slider_with_zero_db_magnet_strong_haptics_and_commit_on_release() {
        val previews = mutableListOf<Pair<Int, Int>>()
        val commits = mutableListOf<Pair<Int, Int>>()
        setBandSheet(listOf(-3, 0, 3, 1, -1), previews, commits)
        val slidersBefore = AudioEqualizerPolicy.BAND_CENTER_FREQUENCIES_HZ.indices.map { index ->
            nodeBoundsOfContentDescription(bandDescription(index))
        }
        val gainsBefore = gainLabelBounds()
        val panelBefore = composeRule.onNodeWithTag(VOLUME_SHEET_CONTENT_TEST_TAG)
            .fetchSemanticsNode().boundsInRoot
        val slider = composeRule.onNodeWithContentDescription(bandDescription(0))
        val widthPx = bandSliderWidthPx(0)
        val density = composeRule.density
        composeRule.mainClock.autoAdvance = false
        try {
            slider.performTouchInput { down(Offset(xForBandDb(-5f, widthPx, density), center.y)) }
            settleSingleFrame()
            moveBandPointer(slider, -4f, widthPx, density)
            moveBandPointer(slider, -0.9f, widthPx, density)
            moveBandPointer(slider, 0.9f, widthPx, density)
            moveBandPointer(slider, 1.6f, widthPx, density)
            slider.performTouchInput { up() }
            settleSingleFrame()
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()

        assertEquals(listOf(0 to -5, 0 to -4, 0 to 0, 0 to 2), previews)
        assertEquals(0 to 2, commits.last())
        assertEquals(
            listOf(HapticTier.TAP, HapticTier.TAP, HapticTier.SELECT, HapticTier.TAP),
            recordedHaptics,
        )
        val slidersAfter = AudioEqualizerPolicy.BAND_CENTER_FREQUENCIES_HZ.indices.map { index ->
            nodeBoundsOfContentDescription(bandDescription(index))
        }
        assertEqualAcrossBands(slidersBefore, slidersAfter, "频段滑杆")
        assertEqualAcrossBands(gainsBefore, gainLabelBounds(), "增益标签")
        assertEquals(
            panelBefore,
            composeRule.onNodeWithTag(VOLUME_SHEET_CONTENT_TEST_TAG).fetchSemanticsNode().boundsInRoot,
        )
    }

    @Test
    fun band_slider_double_tap_resets_band_to_zero_db_and_commits() {
        val previews = mutableListOf<Pair<Int, Int>>()
        val commits = mutableListOf<Pair<Int, Int>>()
        setBandSheet(listOf(-3, 0, 3, 1, -1), previews, commits)
        val widthPx = bandSliderWidthPx(0)
        val density = composeRule.density
        composeRule.onNodeWithContentDescription(bandDescription(0)).performTouchInput {
            doubleClick(Offset(xForBandDb(8f, widthPx, density), center.y))
        }
        composeRule.waitForIdle()
        assertEquals(0 to 0, previews.last())
        assertEquals(0 to 0, commits.last())
        assertTrue("双击归零前首击应到达 8 dB：$previews", previews.any { it == (0 to 8) })
        assertEquals(listOf(HapticTier.SELECT, HapticTier.SELECT), recordedHaptics)
    }

    @Test
    fun app_slider_pure_rules_snap_magnet_steps_and_tier_haptics() {
        val range = AudioEqualizerPolicy.MIN_GAIN_DB.toFloat()..AudioEqualizerPolicy.MAX_GAIN_DB.toFloat()
        val options = AppSliderOptions(
            valueRange = range,
            steps = AudioEqualizerPolicy.BAND_SLIDER_STEPS,
            magneticAnchors = listOf(AudioEqualizerPolicy.BAND_CENTER_GAIN_DB),
            magneticRange = AudioEqualizerPolicy.BAND_MAGNETIC_RANGE_DB,
        )
        assertEquals(29, AudioEqualizerPolicy.BAND_SLIDER_STEPS)
        assertEquals(0.5f, snapAppSliderFraction(0.5f, 0), 0f)
        assertEquals(0, appSliderSnapValue(-0.9f, range, 29, listOf(0f), 1f).toInt())
        assertEquals(0, appSliderSnapValue(0.9f, range, 29, listOf(0f), 1f).toInt())
        assertEquals(2, appSliderSnapValue(1.6f, range, 29, listOf(0f), 1f).toInt())
        assertEquals(-15f, appSliderValueForPosition(0f, 100f, 0f, options), 0.0001f)
        assertEquals(15f, appSliderValueForPosition(100f, 100f, 0f, options), 0.0001f)
        assertEquals(HapticTier.SELECT, appSliderHapticTier(-4f, 0f, listOf(0f)))
        assertEquals(HapticTier.TAP, appSliderHapticTier(0f, 1f, listOf(0f)))
        assertEquals(HapticTier.SELECT, appSliderHapticTier(2f, 0f, listOf(0f)))
        assertEquals(null, appSliderHapticTier(0f, 0f, listOf(0f)))
    }

    @Test
    fun app_slider_zero_db_magnet_pure_rule_keeps_integer_grid_and_window() {
        val range = AudioEqualizerPolicy.MIN_GAIN_DB.toFloat()..AudioEqualizerPolicy.MAX_GAIN_DB.toFloat()
        (-16..16).forEach { raw ->
            val snapped = appSliderSnapValue(raw.toFloat(), range, AudioEqualizerPolicy.BAND_SLIDER_STEPS)
            assertEquals(raw.coerceIn(-15, 15).toFloat(), snapped, 0.0001f)
        }
        (-15..15).forEach { db ->
            val snapped = appSliderSnapValue(
                rawValue = db.toFloat() + 0.9f,
                range = range,
                steps = AudioEqualizerPolicy.BAND_SLIDER_STEPS,
                magneticAnchors = listOf(AudioEqualizerPolicy.BAND_CENTER_GAIN_DB),
                magneticRange = AudioEqualizerPolicy.BAND_MAGNETIC_RANGE_DB,
            )
            if (db == -1 || db == 0) {
                assertEquals(0f, snapped, 0.0001f)
            } else if (abs(db) >= 2) {
                assertEquals((db + 1).coerceAtMost(15).toFloat(), snapped, 0.0001f)
            }
        }
    }

    private fun printEqualizerBound(name: String, rect: Rect, density: Density) {
        println(
            "Q20_BOUND|$name|${pxToDp(rect.left, density)}|${pxToDp(rect.top, density)}|" +
                "${pxToDp(rect.width, density)}|${pxToDp(rect.height, density)}",
        )
    }

    private fun assertBandRowBoundaries(
        density: Density,
        sliderBounds: List<Rect>,
        gainBounds: List<Rect>,
    ) {
        val frequencyLabels = AudioEqualizerPolicy.BAND_CENTER_FREQUENCIES_HZ.indices.map { index ->
            composeRule.onNodeWithText(AudioEqualizerPolicy.customLabel(index)).fetchSemanticsNode().boundsInRoot
        }
        sliderBounds.forEachIndexed { index, slider ->
            printEqualizerBound("band$index", slider, density)
            assertEquals(80f, pxToDp(slider.left, density), 0.5f)
            assertEquals(228f, pxToDp(slider.width, density), 0.5f)
            assertEquals(48f, pxToDp(slider.height, density), 0.5f)
            val frequency = frequencyLabels[index]
            assertEquals(60f, pxToDp(frequency.width, density), 0.5f)
            assertEquals(20f, pxToDp(frequency.left, density), 0.5f)
            assertTrue("频率标签底部不得低于滑杆底部", frequency.bottom <= slider.bottom + 0.5f)
            val gain = gainBounds[index]
            assertEquals(64f, pxToDp(gain.width, density), 0.5f)
            assertEquals(380f, pxToDp(gain.right, density), 0.5f)
            assertTrue(
                "滑杆与增益标签间隙应 ≥8dp：${pxToDp(slider.right, density)}→${pxToDp(gain.left, density)}",
                pxToDp(gain.left, density) - pxToDp(slider.right, density) >= 7.5f,
            )
            assertTrue("频率标签不得压入滑杆", frequency.right <= slider.left + 0.5f)
        }
        sliderBounds.zipWithNext().forEach { (upper, lower) ->
            assertEquals(52f, pxToDp(lower.top - upper.top, density), 0.5f)
        }
    }

    @Test
    fun equalizer_on_overflow_shows_scroll_hint_until_scrolled_to_bottom() {
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(), fontScale = 1f) {
                CompositionLocalProvider(LocalAppHaptics provides recordingController) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(520.dp)
                            .background(appDesignPalette.surface),
                    ) {
                        VolumeSheetContent(
                            level = 1f,
                            onLevelChange = {},
                            onCommit = {},
                            onDismiss = {},
                            equalizerSupported = true,
                            equalizerEnabled = true,
                            selectedPreset = EqualizerPreset.CUSTOM,
                            bandValues = listOf(-6, 0, 5, 0, 8),
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(VOLUME_SHEET_SCROLL_HINT_TEST_TAG).assertExists()
        composeRule.onNode(hasScrollAction()).performSemanticsAction(SemanticsActions.ScrollBy) { action ->
            action(0f, 100_000f)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(VOLUME_SHEET_SCROLL_HINT_TEST_TAG).assertDoesNotExist()
    }

    @Test
    fun equalizer_rows_relative_boundaries_and_overlap_checks() {
        setBandSheet(listOf(-6, 0, 5, 0, 8), mutableListOf(), mutableListOf())
        val density = composeRule.density
        val ruler = nodeBoundsOfContentDescription(rulerDescription)
        val sliderBounds = AudioEqualizerPolicy.BAND_CENTER_FREQUENCIES_HZ.indices.map { index ->
            nodeBoundsOfContentDescription(bandDescription(index))
        }
        val gainBounds = gainLabelBounds()
        assertEquals(5, gainBounds.size)
        assertBandRowBoundaries(density, sliderBounds, gainBounds)
        assertTrue("刻度尺应在均衡器滑杆上方", ruler.bottom <= sliderBounds.first().top + 0.5f)
    }
}
