/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Application、androidx.test.core.app.ApplicationProvider、Compose foundation（background、Column、fillMaxWidth）、runtime（CompositionLocalProvider、getValue、mutableFloatStateOf、mutableStateOf、remember、setValue）、Compose UI Test（createComposeRule、onNodeWithTag/onNodeWithText/onNodeWithContentDescription/onAllNodes/onAllNodesWithText、assert*、performClick/performTouchInput（click/down/moveTo/up/center））、Compose semantics（SemanticsMatcher、SemanticsProperties、StateDescription/Role/Text）、OneFrameTheme、AppAppearance、domain（VolumeGainPolicy、AudioEqualizerPolicy、EqualizerPreset）、ui.components（AppHapticsController、HapticTier、LocalAppHaptics）、ui.theme（AppComponentTokens、appDesignPalette）、testing（DebugVariantComposeUiRule、KotlinSourceScanner）、同包 VolumeSheetContent、VOLUME_SHEET_CONTENT_TEST_TAG 与 R.string.player_* / components_dismiss 资源
[OUTPUT]: 导出 Q20VolumePanelTest（Q20 音量面板刻度尺交互与边界门禁：拖动实时更新且面板高度/刻度标签/其余控件 left/top/width/height 变化 ≤0.5px、跨 5%/50% 档位 TAP/SELECT 触觉与松手 SELECT、主刻度标签点击跳值提交且不重排、去掉音量预设芯片与 M3 Slider/Switch 源码门禁、100% boundaryValue 与中心刻度 2dp×28dp 源码/token 门禁、增益说明左对齐避开 100%–300% 刻度端、软件增益徽标与百分比同排居中、font 1.5 下零碰撞断言、头部与刻度尺相对边界实测打印断言，5 个用例）
[POS]: test/ui/player 的 Q20 音量刻度尺与面板布局验收测试。以真实触摸事件与语义 boundsInRoot 实测 400dp 面板内元素边界与交互过程零重排，经 CompositionLocalProvider 替换 LocalAppHaptics 记录触觉档位；均衡器开关行与频段滑杆见同目录 Q20EqualizerPanelTest。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.center
import androidx.compose.ui.test.down
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.moveTo
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.VolumeGainPolicy
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.components.AppHapticsController
import com.liyifan.oneframe.ui.components.HapticTier
import com.liyifan.oneframe.ui.components.LocalAppHaptics
import com.liyifan.oneframe.ui.theme.AppComponentTokens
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
import java.io.File
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
class Q20VolumePanelTest {
    private val composeRule = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    private val recordedHaptics = mutableListOf<HapticTier>()
    private val recordingController = AppHapticsController { tier -> recordedHaptics.add(tier) }

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private val volumeTitle get() = context.getString(R.string.player_playback_volume)
    private val volumeDescription get() = context.getString(R.string.player_volume_description)
    private val rulerDescription get() = context.getString(R.string.player_volume_slider_description)
    private val equalizerSwitchDescription get() = context.getString(R.string.player_equalizer_switch_description)
    private val closeDescription get() = context.getString(R.string.components_dismiss)
    private val doneText get() = context.getString(R.string.player_action_done)
    private val softwareGainText get() = context.getString(R.string.player_volume_software_gain)
    private val standardRangeText get() = context.getString(R.string.player_volume_standard_range)

    private fun tickNumber(level: Float): String = VolumeGainPolicy.percentLabel(level).removeSuffix("%")

    private fun gainTextFor(level: Float): String = if (level > 1f) {
        context.getString(R.string.player_volume_gain_format, String.format(java.util.Locale.US, "%.2f", level))
    } else {
        standardRangeText
    }

    private fun pxToDp(px: Float, density: Density): Float = px / density.density

    private fun settleManualFrame() {
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
    }

    @Composable
    private fun Stage(
        fontScale: Float = 1f,
        content: @Composable () -> Unit,
    ) {
        OneFrameTheme(appearance = AppAppearance(), fontScale = fontScale) {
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

    private fun setVolumeSheet(
        initialLevel: Float,
        previews: MutableList<Float>,
        commits: MutableList<Float>,
    ) {
        composeRule.setContent {
            Stage {
                var level by remember { mutableFloatStateOf(initialLevel) }
                VolumeSheetContent(
                    level = level,
                    onLevelChange = {
                        level = it
                        previews += it
                    },
                    onCommit = { commits += it },
                    onDismiss = {},
                    equalizerSupported = true,
                    equalizerEnabled = false,
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun nodeBoundsOfContentDescription(description: String): Rect = composeRule.onNodeWithContentDescription(description).fetchSemanticsNode().boundsInRoot

    private fun nodeBoundsOfText(text: String): Rect = composeRule.onNodeWithText(text).fetchSemanticsNode().boundsInRoot

    private fun panelBounds(): Rect = composeRule.onNodeWithTag(VOLUME_SHEET_CONTENT_TEST_TAG).fetchSemanticsNode().boundsInRoot

    private fun xForVolumeLevel(level: Float, widthPx: Float, density: Density): Float {
        val insetPx = with(density) { AppComponentTokens.RulerHorizontalInset.toPx() }
        val fraction = (level - VolumeGainPolicy.MIN_LEVEL) / VolumeGainPolicy.MAX_LEVEL
        return insetPx + fraction * (widthPx - insetPx * 2f)
    }

    private fun volumeSnapshot(level: Float): Map<String, Rect> {
        val snapshot = mutableMapOf(
            "panel" to panelBounds(),
            "title" to nodeBoundsOfText(volumeTitle),
            "subtitle" to nodeBoundsOfText(volumeDescription),
            "percent" to nodeBoundsOfText(VolumeGainPolicy.percentLabel(level)),
            "gain" to nodeBoundsOfText(gainTextFor(level)),
            "close" to nodeBoundsOfContentDescription(closeDescription),
            "equalizerRow" to nodeBoundsOfContentDescription(equalizerSwitchDescription),
            "ruler" to nodeBoundsOfContentDescription(rulerDescription),
            "done" to nodeBoundsOfText(doneText),
        )
        VolumeGainPolicy.RULER_MAJOR_LEVELS.forEach { tickLevel ->
            snapshot["tick${tickNumber(tickLevel)}"] =
                nodeBoundsOfContentDescription(VolumeGainPolicy.percentLabel(tickLevel))
        }
        return snapshot
    }

    private fun assertNoBoundsShift(
        baseline: Map<String, Rect>,
        current: Map<String, Rect>,
        label: String,
        tolerancePx: Float = 0.5f,
    ) {
        baseline.keys.forEach { key ->
            val before = requireNotNull(baseline[key]) { "$label 基线缺少 $key" }
            val after = requireNotNull(current[key]) { "$label 当前缺少 $key" }
            listOf(
                "left" to (after.left - before.left),
                "top" to (after.top - before.top),
                "width" to (after.width - before.width),
                "height" to (after.height - before.height),
            ).forEach { (metric, delta) ->
                assertTrue(
                    "$label $key.$metric 变化 ${delta}px 超过 ${tolerancePx}px（$before → $after）",
                    abs(delta) <= tolerancePx,
                )
            }
        }
    }

    private fun dragVolumeStep(
        level: Float,
        widthPx: Float,
        density: Density,
        previews: List<Float>,
        baseline: Map<String, Rect>,
    ) {
        composeRule.onNodeWithContentDescription(rulerDescription).performTouchInput {
            moveTo(Offset(xForVolumeLevel(level, widthPx, density), center.y))
        }
        settleManualFrame()
        assertEquals(level, previews.last(), 0.0001f)
        composeRule.onNodeWithText(VolumeGainPolicy.percentLabel(level)).assertExists()
        composeRule.onNodeWithText(gainTextFor(level)).assertExists()
        assertNoBoundsShift(
            baseline = baseline,
            current = volumeSnapshot(level),
            label = "${VolumeGainPolicy.percentLabel(level)} 拖动中",
        )
    }

    private fun assertBadgeStable(before: Rect, after: Rect) {
        assertTrue(
            "软件增益徽标边界不得移动：$before → $after",
            abs(after.left - before.left) <= 0.5f &&
                abs(after.top - before.top) <= 0.5f &&
                abs(after.width - before.width) <= 0.5f,
        )
    }

    @Test
    fun volume_ruler_drag_updates_live_without_reflow_and_records_tiered_haptics() {
        val previews = mutableListOf<Float>()
        val commits = mutableListOf<Float>()
        setVolumeSheet(initialLevel = 0f, previews = previews, commits = commits)
        val baseline = volumeSnapshot(level = 0f)
        val ruler = composeRule.onNodeWithContentDescription(rulerDescription)
        val widthPx = ruler.fetchSemanticsNode().size.width.toFloat()
        val density = composeRule.density
        var boostedBadgeBaseline: Rect? = null
        composeRule.mainClock.autoAdvance = false
        try {
            ruler.performTouchInput {
                down(Offset(xForVolumeLevel(0f, widthPx, density), center.y))
            }
            settleManualFrame()
            assertEquals(0, recordedHaptics.size)
            dragVolumeStep(0.05f, widthPx, density, previews, baseline)
            composeRule.onNodeWithContentDescription(rulerDescription)
                .assert(
                    SemanticsMatcher.expectValue(
                        SemanticsProperties.StateDescription,
                        context.getString(R.string.player_hud_volume, "5%"),
                    ),
                )
            dragVolumeStep(0.5f, widthPx, density, previews, baseline)
            dragVolumeStep(2f, widthPx, density, previews, baseline)
            composeRule.onNodeWithText(softwareGainText).assertExists()
            boostedBadgeBaseline = nodeBoundsOfText(softwareGainText)
            dragVolumeStep(3f, widthPx, density, previews, baseline)
            assertBadgeStable(requireNotNull(boostedBadgeBaseline), nodeBoundsOfText(softwareGainText))
            ruler.performTouchInput { up() }
            settleManualFrame()
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()
        assertEquals(listOf(0.05f, 0.5f, 2f, 3f), previews)
        assertEquals(3f, commits.last(), 0.0001f)
        assertEquals(
            listOf(
                HapticTier.TAP,
                HapticTier.SELECT,
                HapticTier.SELECT,
                HapticTier.SELECT,
                HapticTier.SELECT,
            ),
            recordedHaptics,
        )
    }

    @Test
    fun volume_major_tick_click_jumps_commits_without_reflow_and_hides_gain_badge_at_standard_range() {
        val previews = mutableListOf<Float>()
        val commits = mutableListOf<Float>()
        setVolumeSheet(initialLevel = 0f, previews = previews, commits = commits)
        val baseline = volumeSnapshot(level = 0f)
        composeRule.onNodeWithContentDescription("150%").assertHasClickAction().performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(1.5f), previews)
        assertEquals(1.5f, commits.last(), 0.0001f)
        composeRule.onNodeWithText(softwareGainText).assertExists()
        assertNoBoundsShift(baseline, volumeSnapshot(level = 1.5f), "点击 150% 标签")
        assertEquals(listOf(HapticTier.SELECT), recordedHaptics)

        composeRule.onNodeWithContentDescription("100%").performClick()
        composeRule.waitForIdle()
        assertEquals(1f, commits.last(), 0.0001f)
        composeRule.onNodeWithText(softwareGainText).assertDoesNotExist()
        composeRule.onNodeWithText(standardRangeText).assertExists()
        assertNoBoundsShift(baseline, volumeSnapshot(level = 1f), "点击 100% 标签")
        assertEquals(listOf(HapticTier.SELECT, HapticTier.SELECT), recordedHaptics)
    }

    @Test
    fun volume_panel_removes_volume_preset_chips_and_material3_controls() {
        composeRule.setContent {
            Stage {
                VolumeSheetContent(
                    level = 1f,
                    onLevelChange = {},
                    onCommit = {},
                    onDismiss = {},
                    equalizerSupported = true,
                    equalizerEnabled = false,
                )
            }
        }
        composeRule.waitForIdle()
        assertVolumePanelHasNoLegacyControls()
        assertVolumeSourceUsesDesignComponents()
    }

    private fun assertVolumePanelHasNoLegacyControls() {
        composeRule.onAllNodes(isSelectable()).assertCountEquals(0)
        composeRule.onAllNodesWithText("150%").assertCountEquals(0)
        composeRule.onAllNodesWithText("300%").assertCountEquals(0)
        composeRule.onAllNodesWithText(softwareGainText).assertCountEquals(0)
        composeRule.onNodeWithContentDescription(rulerDescription).assertExists()
        VolumeGainPolicy.RULER_MAJOR_LEVELS.forEach { level ->
            composeRule.onNodeWithContentDescription(VolumeGainPolicy.percentLabel(level))
                .assertExists()
                .assertHasClickAction()
        }
        assertEquals(
            listOf(0f, 0.5f, 1f, 1.5f, 2f, 2.5f, 3f),
            VolumeGainPolicy.RULER_MAJOR_LEVELS,
        )
        assertEquals(0.05f, VolumeGainPolicy.RULER_STEP, 0.0001f)
        assertEquals(0.25f, VolumeGainPolicy.RULER_MINOR_TICK_STEP, 0.0001f)
        assertEquals(28f, AppComponentTokens.RulerBoundaryTickHeight.value, 0.01f)
        assertEquals(2f, AppComponentTokens.SliderCenterTickWidth.value, 0.01f)
        assertEquals(28f, AppComponentTokens.SliderCenterTickHeight.value, 0.01f)
    }

    private fun volumePanelSource(): String = mainJavaFile("com/liyifan/oneframe/ui/player/VolumeSheets.kt")

    private fun assertSourceContainsAll(label: String, source: String, vararg tokens: String) {
        val missing = tokens.filterNot(source::contains)
        assertTrue("$label：缺少 $missing", missing.isEmpty())
    }

    private fun assertSourceContainsNone(label: String, source: String, vararg tokens: String) {
        val found = tokens.filter(source::contains)
        assertTrue("$label：不应出现 $found", found.isEmpty())
    }

    private fun mainJavaFile(relativePath: String): String {
        val mainJavaDir = KotlinSourceScanner.resolveMainJavaDir(
            File(System.getProperty("user.dir") ?: ".").absoluteFile,
        )
        return File(mainJavaDir, relativePath).readText(Charsets.UTF_8)
    }

    private fun assertVolumeSourceUsesDesignComponents() {
        val volume = volumePanelSource()
        assertSourceContainsAll(
            "音量面板必须使用 AppRuler 刻度尺与 5% 步长/25% 次刻度/50% 强震",
            volume,
            "AppRuler(",
            "VolumeGainPolicy.RULER_STEP",
            "VolumeGainPolicy.RULER_MINOR_TICK_STEP",
            "VolumeGainPolicy.RULER_MAJOR_LEVELS",
            "VolumeGainPolicy.RULER_STRONG_LEVELS",
            "circularLabels = true",
            "boundaryValue = VolumeGainPolicy.DEFAULT_LEVEL",
        )
        assertSourceContainsAll(
            "均衡器开关行必须走 AppSwitch + 整行 toggleable 且清空自身语义并禁用焦点停靠",
            volume,
            "AppSwitch(",
            ".toggleable(",
            "role = Role.Switch",
            "clearAndSetSemantics { }",
            "focusProperties { canFocus = false }",
            "val haptics = LocalAppHaptics.current",
            "haptics.perform(HapticTier.SELECT)",
        )
        assertSourceContainsAll(
            "均衡器 5 段滑杆必须统一为 AppSlider 并具备 0 dB 磁吸/强震/中心刻度/双击归零",
            volume,
            "AppSlider(",
            "centerTickValue = AudioEqualizerPolicy.BAND_CENTER_GAIN_DB",
            "magneticAnchors = listOf(AudioEqualizerPolicy.BAND_CENTER_GAIN_DB)",
            "magneticRange = AudioEqualizerPolicy.BAND_MAGNETIC_RANGE_DB",
            "strongHapticValues = listOf(AudioEqualizerPolicy.BAND_CENTER_GAIN_DB)",
            "onDoubleTap = onDoubleTap",
        )
        assertSourceContainsNone(
            "音量面板不得保留 Material3 Slider/Switch 与预设芯片堆放",
            volume,
            "material3.Slider",
            "material3.Switch",
            "appSliderColors",
            "appSwitchColors",
            "listOf(0f, 0.5f, 1f, 1.5f, 2f, 2.5f, 3f).forEach",
        )
        assertAppSliderSourceProvidesAnchors()
    }

    private fun assertAppSliderSourceProvidesAnchors() {
        val slider = mainJavaFile("com/liyifan/oneframe/ui/components/AppSlider.kt")
        val sliderMath = mainJavaFile("com/liyifan/oneframe/ui/components/AppSliderMath.kt")
        assertSourceContainsAll(
            "AppSlider 必须提供中心刻度线（轨道下 2dp×28dp）、磁吸、强震分级与双击回调",
            slider,
            "centerTickValue",
            "magneticAnchors",
            "strongHapticValues",
            "onDoubleTap",
            "SliderCenterTickWidth.toPx()",
            "SliderCenterTickHeight.toPx()",
        )
        assertSourceContainsAll(
            "AppSliderMath 必须提供磁吸与强震分级纯规则",
            sliderMath,
            "appSliderSnapValue",
            "appSliderHapticTier",
        )
        val ruler = mainJavaFile("com/liyifan/oneframe/ui/components/AppRuler.kt")
        assertSourceContainsAll(
            "AppRuler 必须提供 100% 阈值边界标记（2dp×28dp textSecondary）",
            ruler,
            "boundaryValue",
            "RulerBoundaryTickHeight.toPx()",
            "boundaryColor = if (enabled) palette.textSecondary",
        )
    }

    private data class VolumePanelMeasurements(
        val panel: Rect,
        val title: Rect,
        val subtitle: Rect,
        val percent: Rect,
        val badge: Rect,
        val close: Rect,
        val equalizerRow: Rect,
        val ruler: Rect,
        val gain: Rect,
        val tickLabels: Map<Float, Rect>,
    )

    private fun measureVolumePanel(): VolumePanelMeasurements {
        val measurements = VolumePanelMeasurements(
            panel = panelBounds(),
            title = nodeBoundsOfText(volumeTitle),
            subtitle = nodeBoundsOfText(volumeDescription),
            percent = nodeBoundsOfText("150%"),
            badge = nodeBoundsOfText(softwareGainText),
            close = nodeBoundsOfContentDescription(closeDescription),
            equalizerRow = nodeBoundsOfContentDescription(equalizerSwitchDescription),
            ruler = nodeBoundsOfContentDescription(rulerDescription),
            gain = nodeBoundsOfText(gainTextFor(1.5f)),
            tickLabels = VolumeGainPolicy.RULER_MAJOR_LEVELS.associateWith { level ->
                nodeBoundsOfContentDescription(VolumeGainPolicy.percentLabel(level))
            },
        )
        val density = composeRule.density
        listOf(
            "panel" to measurements.panel,
            "title" to measurements.title,
            "percent" to measurements.percent,
            "badge" to measurements.badge,
            "close" to measurements.close,
            "subtitle" to measurements.subtitle,
            "equalizerRow" to measurements.equalizerRow,
            "ruler" to measurements.ruler,
            "gain" to measurements.gain,
        ).forEach { (name, rect) -> printBound(name, rect, density) }
        VolumeGainPolicy.RULER_MAJOR_LEVELS.forEach { level ->
            printBound("tick${tickNumber(level)}", requireNotNull(measurements.tickLabels[level]), density)
        }
        return measurements
    }

    private fun printBound(name: String, rect: Rect, density: Density) {
        println(
            "Q20_BOUND|$name|${pxToDp(rect.left, density)}|${pxToDp(rect.top, density)}|" +
                "${pxToDp(rect.width, density)}|${pxToDp(rect.height, density)}",
        )
    }

    private fun assertHeaderBoundaries(m: VolumePanelMeasurements, density: Density) {
        assertEquals(20f, pxToDp(m.title.left, density), 0.5f)
        assertTrue(
            "标题与当前百分比间隙应 ≥8dp：${pxToDp(m.title.right, density)}→${pxToDp(m.percent.left, density)}",
            pxToDp(m.percent.left, density) - pxToDp(m.title.right, density) >= 7.5f,
        )
        assertTrue(
            "当前百分比不得压入软件增益徽标：${pxToDp(m.percent.right, density)}→${pxToDp(m.badge.left, density)}",
            pxToDp(m.badge.left, density) - pxToDp(m.percent.right, density) >= 7.5f,
        )
        assertTrue(
            "软件增益徽标不得压入关闭按钮热区：${pxToDp(m.badge.right, density)}→${pxToDp(m.close.left, density)}",
            pxToDp(m.close.left, density) - pxToDp(m.badge.right, density) >= 7.5f,
        )
        assertEquals(48f, pxToDp(m.close.width, density), 0.5f)
        assertEquals(48f, pxToDp(m.close.height, density), 0.5f)
        assertTrue(
            "软件增益徽标必须与当前百分比同处标题行居中对齐：%s vs %s".format(
                pxToDp(m.percent.center.y, density),
                pxToDp(m.badge.center.y, density),
            ),
            abs(pxToDp(m.badge.center.y - m.percent.center.y, density)) <= 0.5f,
        )
        assertTrue(
            "副标题应在标题行（百分比与徽标）下方：${pxToDp(m.subtitle.top, density)}",
            m.subtitle.top >= maxOf(m.percent.bottom, m.badge.bottom) - 0.5f,
        )
        assertEquals(20f, pxToDp(m.subtitle.left, density), 0.5f)
        assertEquals(20f, pxToDp(m.equalizerRow.left, density), 0.5f)
        assertEquals(360f, pxToDp(m.equalizerRow.width, density), 0.5f)
        assertEquals(48f, pxToDp(m.equalizerRow.height, density), 0.5f)
        assertEquals(20f, pxToDp(m.ruler.left, density), 0.5f)
        assertEquals(360f, pxToDp(m.ruler.width, density), 0.5f)
        assertEquals(48f, pxToDp(m.ruler.height, density), 0.5f)
        assertEquals(0f, pxToDp(m.panel.left, density), 0.5f)
        assertEquals(400f, pxToDp(m.panel.width, density), 0.5f)
    }

    private fun assertRulerAndGainBoundaries(m: VolumePanelMeasurements, density: Density) {
        val centers = VolumeGainPolicy.RULER_MAJOR_LEVELS.map { level ->
            val label = requireNotNull(m.tickLabels[level])
            assertEquals(48f, pxToDp(label.width, density), 0.5f)
            assertEquals(48f, pxToDp(label.height, density), 0.5f)
            assertTrue(
                "标签热区不得超出刻度尺左右缘",
                label.left >= m.ruler.left - 0.5f && label.right <= m.ruler.right + 0.5f,
            )
            assertTrue("标签行紧邻刻度区上方", label.bottom <= m.ruler.top + 0.5f && m.ruler.top - label.bottom <= 1f)
            pxToDp(label.center.x, density)
        }
        assertEquals(44f, centers.first(), 0.5f)
        assertEquals(356f, centers.last(), 0.5f)
        centers.zipWithNext().forEach { (left, right) ->
            assertEquals(52f, right - left, 0.5f)
        }
        assertTrue(
            "增益说明不应压住刻度尺：${pxToDp(m.ruler.bottom, density)}→${pxToDp(m.gain.top, density)}",
            m.gain.top >= m.ruler.bottom - 0.5f,
        )
        assertEquals(20f, pxToDp(m.gain.left, density), 0.5f)
        assertEquals(8f, pxToDp(m.gain.top - m.ruler.bottom, density), 0.5f)
        val tick100 = requireNotNull(m.tickLabels[1f])
        assertTrue(
            "增益说明左对齐后不得落在 100%–300% 刻度端下方：right=${pxToDp(m.gain.right, density)}dp，" +
                "100% 标签左缘=${pxToDp(tick100.left, density)}dp",
            m.gain.right <= tick100.left - 0.5f,
        )
    }

    @Test
    fun volume_panel_font_scale_15_keeps_badge_inline_with_percent_without_collision() {
        composeRule.setContent {
            Stage(fontScale = 1.5f) {
                VolumeSheetContent(
                    level = 3f,
                    onLevelChange = {},
                    onCommit = {},
                    onDismiss = {},
                    equalizerSupported = true,
                    equalizerEnabled = false,
                )
            }
        }
        composeRule.waitForIdle()
        val density = composeRule.density
        val title = nodeBoundsOfText(volumeTitle)
        val percent = nodeBoundsOfText("300%")
        val badge = nodeBoundsOfText(softwareGainText)
        val subtitle = nodeBoundsOfText(volumeDescription)
        val close = nodeBoundsOfContentDescription(closeDescription)
        listOf(
            "font15Title" to title,
            "font15Percent" to percent,
            "font15Badge" to badge,
            "font15Subtitle" to subtitle,
            "font15Close" to close,
        ).forEach { (name, rect) -> printBound(name, rect, density) }
        assertTrue(
            "font 1.5 下徽标必须与百分比同行：${pxToDp(percent.center.y, density)} vs ${pxToDp(badge.center.y, density)}",
            abs(pxToDp(badge.center.y - percent.center.y, density)) <= 0.5f,
        )
        assertTrue(
            "font 1.5 下标题不得压入百分比",
            pxToDp(percent.left - title.right, density) >= 7.5f,
        )
        assertTrue(
            "font 1.5 下百分比不得压入徽标",
            pxToDp(badge.left - percent.right, density) >= 7.5f,
        )
        assertTrue(
            "font 1.5 下徽标不得压入关闭按钮热区",
            pxToDp(close.left - badge.right, density) >= 7.5f,
        )
        assertTrue(
            "font 1.5 下徽标应在副标题上方且不相撞",
            badge.bottom <= subtitle.top + 0.5f,
        )
    }

    @Test
    fun volume_panel_header_and_ruler_relative_boundaries_meet_spec() {
        composeRule.setContent {
            Stage {
                VolumeSheetContent(
                    level = 1.5f,
                    onLevelChange = {},
                    onCommit = {},
                    onDismiss = {},
                    equalizerSupported = true,
                    equalizerEnabled = false,
                )
            }
        }
        composeRule.waitForIdle()
        val measurements = measureVolumePanel()
        assertHeaderBoundaries(measurements, composeRule.density)
        assertRulerAndGainBoundaries(measurements, composeRule.density)
    }
}
