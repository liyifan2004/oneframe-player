/*
[INPUT]: 依赖 Compose UI Test（createComposeRule、onRoot）、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Roborazzi（captureRoboImage、RoborazziOptions）、OneFrameTheme、data.MediaItemEntity、domain（AppAccentId、AppAppearance、AppThemeMode、MediaType、RepeatMode）、ui.player.QueueSheetContent 与 ui.theme（AppComponentTokens、AppIconSize、AppPlayerLayout、AppRadii、AppSheetShape、appColors、controlBorder、rememberAppWindowSize）
[OUTPUT]: 导出 Q14RedesignScreenshotTest（G-37 播放队列总时长验收证据：空队列无总时长、单项「总时长 42 分 15 秒」、多项「总时长 3 小时 42 分」、含未知时长「总时长 50 分 0 秒 + 另有 2 项时长未知」× 浅色/深色 w400dp 共 8 张，另含 400dp 横屏侧栏多项与含未知时长 × 浅色/深色 4 张，共 12 张 q14_g37_* PNG 到 app/src/test/screenshots）
[POS]: test/ui/screenshots 的 Q14 播放队列总时长批次（G-37）Roborazzi 验收证据测试。仅用于看图验收与回归对照，使用真实队列弹层内容组件与真实顶部标题行/说明行布局；仅在 Roborazzi record/verify/compare 任务下执行，普通单测经 RuleChain 前置假设跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.screenshots

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.RepeatMode
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.components.rememberAppWindowSize
import com.liyifan.oneframe.ui.player.QueueSheetContent
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppPlayerLayout
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSheetShape
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.appColors
import com.liyifan.oneframe.ui.theme.controlBorder
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class Q14RedesignScreenshotTest {
    private val composeRule = createComposeRule()

    private val roborazziTaskGate = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val enabled = ROBORAZZI_TASK_PROPERTIES.any { property ->
                    System.getProperty(property) == "true"
                }
                assumeTrue("Q14 队列总时长截图仅在 Roborazzi record/verify/compare 任务下执行", enabled)
                base.evaluate()
            }
        }
    }

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule)
        .around(roborazziTaskGate)
        .around(composeRule)

    private val roborazziOptions = RoborazziOptions(
        compareOptions = RoborazziOptions.CompareOptions(
            imageComparator = SimpleImageComparator(maxDistance = 0.02F),
            changeThreshold = 0.0001F,
        ),
    )

    private val lightAppearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)
    private val darkAppearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER)

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
    fun capture_g37_empty_queue() {
        capturePortrait("q14_g37_empty_{theme}_w400dp.png", items = emptyList())
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
    fun capture_g37_single_item() {
        capturePortrait(
            "q14_g37_single_{theme}_w400dp.png",
            items = listOf(sampleItem(1L, "第一集", 2_535_000L)),
        )
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
    fun capture_g37_multiple_items() {
        capturePortrait(
            "q14_g37_multiple_{theme}_w400dp.png",
            items = listOf(
                sampleItem(1L, "第一集", 5_400_000L),
                sampleItem(2L, "第二集", 4_320_000L),
                sampleItem(3L, "第三集", 3_600_000L),
            ),
        )
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
    fun capture_g37_unknown_duration_items() {
        capturePortrait(
            "q14_g37_unknown_{theme}_w400dp.png",
            items = listOf(
                sampleItem(1L, "第一集", 1_800_000L),
                sampleItem(2L, "第二集", 0L),
                sampleItem(3L, "第三集", 1_200_000L),
                sampleItem(4L, "第四集", 0L),
            ),
        )
    }

    @Test
    @Config(qualifiers = "zh-rCN-w800dp-h400dp-land-xhdpi")
    fun capture_g37_landscape_multiple() {
        capturePortrait(
            "q14_g37_landscape_multiple_{theme}_w800dp.png",
            items = listOf(
                sampleItem(1L, "第一集", 5_400_000L),
                sampleItem(2L, "第二集", 4_320_000L),
                sampleItem(3L, "第三集", 3_600_000L),
            ),
        )
    }

    @Test
    @Config(qualifiers = "zh-rCN-w800dp-h400dp-land-xhdpi")
    fun capture_g37_landscape_unknown() {
        capturePortrait(
            "q14_g37_landscape_unknown_{theme}_w800dp.png",
            items = listOf(
                sampleItem(1L, "第一集", 1_800_000L),
                sampleItem(2L, "第二集", 0L),
                sampleItem(3L, "第三集", 1_200_000L),
                sampleItem(4L, "第四集", 0L),
            ),
        )
    }

    private fun capturePortrait(filePattern: String, items: List<MediaItemEntity>) {
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                QueueStage(items = items, currentMediaId = 1L)
            }
        }
        composeRule.waitForIdle()
        captureBoth(filePattern) { appearance = it }
    }

    private fun captureBoth(filePattern: String, setAppearance: (AppAppearance) -> Unit) {
        listOf(lightAppearance to "light", darkAppearance to "dark").forEach { (appearance, theme) ->
            composeRule.runOnUiThread { setAppearance(appearance) }
            composeRule.waitForIdle()
            composeRule.onRoot().captureRoboImage(
                filePath = filePattern.replace("{theme}", theme),
                roborazziOptions = roborazziOptions,
            )
        }
    }

    @Composable
    private fun QueueStage(
        items: List<MediaItemEntity>,
        currentMediaId: Long,
    ) {
        val landscape = rememberAppWindowSize().isLandscape
        val widthModifier = if (landscape) {
            Modifier
                .widthIn(max = AppPlayerLayout.queueSheetLandscapeMaxWidth)
                .fillMaxWidth()
        } else {
            Modifier.fillMaxWidth()
        }
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(appColors.background),
        ) {
            Box(
                modifier = widthModifier
                    .align(if (landscape) Alignment.BottomEnd else Alignment.BottomCenter)
                    .heightIn(max = maxHeight * 0.9f)
                    .clip(AppSheetShape)
                    .background(appColors.surface),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(AppComponentTokens.TouchTarget),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(
                                    width = AppIconSize.s32,
                                    height = AppComponentTokens.ProgressHeight,
                                )
                                .clip(AppRadii.pill)
                                .background(appColors.controlBorder),
                        )
                    }
                    QueueSheetContent(
                        items = items,
                        currentMediaId = currentMediaId,
                        repeatMode = RepeatMode.OFF,
                        onRepeatModeChange = {},
                        onSelectIndex = {},
                    )
                }
            }
        }
    }

    private fun sampleItem(id: Long, title: String, durationMs: Long): MediaItemEntity = MediaItemEntity(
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

    private companion object {
        val ROBORAZZI_TASK_PROPERTIES: List<String> = listOf(
            "roborazzi.test.record",
            "roborazzi.test.verify",
            "roborazzi.test.compare",
        )
    }
}
