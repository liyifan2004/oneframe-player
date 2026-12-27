/*
[INPUT]: 依赖 Compose UI Test（createComposeRule、onRoot）、Robolectric（AndroidJUnit4、Config、GraphicsMode）、Roborazzi（captureRoboImage、RoborazziOptions）、Compose foundation（Box、BoxWithConstraints、Column、background、clip、fillMaxSize/fillMaxWidth、height/heightIn、size）、Material3.MaterialTheme、runtime（mutableStateOf/getValue/setValue）、ui（Alignment、Modifier、unit.dp）、OneFrameTheme、AppAppearance/AppThemeMode/AppAccentId、data.MediaItemEntity、domain（MediaType、RepeatMode）、ui.player.QueueSheetContent 与 ui.theme（AppComponentTokens、AppIconSize、AppRadii、appColors、controlBorder）
[OUTPUT]: 导出 QueueSheetScreenshotTest（队列面板长队列/短队列/空队列 × 浅色/深色 × 竖屏 400dp/横屏 800dp 共 12 张、竖屏长队列滚动渐隐证据浅深 2 张、真实 PlayerQueueSheetHost ModalBottomSheet 宿主浅深 2 张、拖动三态拿起/拖动中/落下后 × 浅色/深色 × 竖屏 400dp 共 6 张 golden 截图，输出到 app/src/test/screenshots）
[POS]: test/ui/screenshots 的队列面板 Roborazzi 截图回归测试。仅在 Roborazzi record/verify/compare 任务下执行，普通 testDebugUnitTest 经 RuleChain 前置假设跳过；在 90% 最大高度、surface 底与拖柄的弹层舞台中渲染 QueueSheetContent；拖动三态通过真实长按、移动、松手触摸事件驱动状态化列表并分别截图。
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.RepeatMode
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.components.rememberAppWindowSize
import com.liyifan.oneframe.ui.player.PlayerQueueSheetHost
import com.liyifan.oneframe.ui.player.QUEUE_SHEET_LIST_TEST_TAG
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
class QueueSheetScreenshotTest {
    private val composeRule = createComposeRule()

    private val roborazziTaskGate = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val enabled = ROBORAZZI_TASK_PROPERTIES.any { property ->
                    System.getProperty(property) == "true"
                }
                assumeTrue(
                    "队列面板 golden 截图仅在 Roborazzi record/verify/compare 任务下执行",
                    enabled,
                )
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
    fun capture_queue_sheet_portrait_variants() {
        captureAllVariants(widthLabel = "w400dp")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w800dp-h400dp-land-xhdpi")
    fun capture_queue_sheet_landscape_variants() {
        captureAllVariants(widthLabel = "w800dp_land")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
    fun capture_queue_long_scrolled_fade_evidence() {
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                QueueSheetStage(variant = QueueVariant.LONG)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(QUEUE_SHEET_LIST_TEST_TAG).performScrollToIndex(7)
        composeRule.waitForIdle()
        val fadeOffsetPx = with(composeRule.density) { 80.dp.toPx() }
        composeRule.onNodeWithTag(QUEUE_SHEET_LIST_TEST_TAG).performSemanticsAction(SemanticsActions.ScrollBy) {
            it(0f, fadeOffsetPx)
        }
        composeRule.waitForIdle()
        listOf(
            lightAppearance to "queue_sheet_long_scrolled_light_w400dp.png",
            darkAppearance to "queue_sheet_long_scrolled_dark_w400dp.png",
        ).forEach { (nextAppearance, fileName) ->
            composeRule.runOnUiThread { appearance = nextAppearance }
            composeRule.waitForIdle()
            composeRule.onRoot().captureRoboImage(filePath = fileName, roborazziOptions = roborazziOptions)
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
    fun capture_real_queue_sheet_host_light_and_dark() {
        val items = (1..6).map { index -> sampleQueueItem(index.toLong(), "第 $index 集") }
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                PlayerQueueSheetHost(
                    visible = true,
                    sheetState = sheetState,
                    queueItems = { items },
                    currentMediaId = 2L,
                    repeatMode = { RepeatMode.OFF },
                    shuffleEnabled = { false },
                    canUndoRemove = { false },
                    undoRemoveTitle = { null },
                    onRepeatModeChange = {},
                    onShuffleToggle = {},
                    onQueueDismiss = {},
                    onSelectQueueIndex = {},
                    onRemoveQueueIndex = {},
                    onUndoRemove = {},
                )
            }
        }
        composeRule.waitForIdle()
        listOf(
            lightAppearance to "queue_sheet_real_host_light_w400dp.png",
            darkAppearance to "queue_sheet_real_host_dark_w400dp.png",
        ).forEach { (nextAppearance, fileName) ->
            composeRule.runOnUiThread { appearance = nextAppearance }
            composeRule.waitForIdle()
            val roots = composeRule.onAllNodes(isRoot())
            val rootCount = roots.fetchSemanticsNodes().size
            if (rootCount > 1) {
                roots[rootCount - 1].captureRoboImage(filePath = fileName, roborazziOptions = roborazziOptions)
            } else {
                composeRule.onRoot().captureRoboImage(filePath = fileName, roborazziOptions = roborazziOptions)
            }
        }
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
    fun capture_queue_drag_states_portrait() {
        captureDragStates()
    }

    private fun captureDragStates() {
        val initialItems = (1..6).map { index -> sampleQueueItem(index.toLong(), "第 $index 集") }
        var items by mutableStateOf(initialItems)
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                QueueDragStage(
                    items = items,
                    currentMediaId = 2L,
                    onMove = { fromIndex, toIndex ->
                        items = items.toMutableList().also { list ->
                            val moved = list.removeAt(fromIndex)
                            list.add(toIndex, moved)
                        }
                    },
                )
            }
        }
        composeRule.waitForIdle()
        listOf(lightAppearance to "light", darkAppearance to "dark").forEach { (nextAppearance, themeLabel) ->
            composeRule.runOnUiThread {
                appearance = nextAppearance
                items = initialItems
            }
            composeRule.waitForIdle()
            captureDragStatesForTheme(themeLabel)
        }
    }

    private fun captureDragStatesForTheme(themeLabel: String) {
        val dragLabel = ApplicationProvider.getApplicationContext<Application>()
            .getString(R.string.player_queue_drag_named_format, "第 3 集")
        val handleCenter = composeRule.onNodeWithContentDescription(dragLabel)
            .fetchSemanticsNode().boundsInRoot.center
        val root = composeRule.onRoot()
        val dragPx = with(composeRule.density) { 120.dp.toPx() }
        composeRule.mainClock.autoAdvance = false
        try {
            root.performTouchInput { down(handleCenter) }
            composeRule.mainClock.advanceTimeBy(700)
            composeRule.mainClock.advanceTimeBy(500)
            composeRule.settleAndCapture("queue_drag_picked_up_${themeLabel}_w400dp.png")
            composeRule.mainClock.autoAdvance = false
            root.performTouchInput { moveBy(Offset(0f, dragPx)) }
            composeRule.mainClock.advanceTimeBy(500)
            composeRule.settleAndCapture("queue_drag_dragging_${themeLabel}_w400dp.png")
            root.performTouchInput { up() }
            composeRule.waitForIdle()
            root.captureRoboImage(
                filePath = "queue_drag_dropped_${themeLabel}_w400dp.png",
                roborazziOptions = roborazziOptions,
            )
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
    }

    private fun ComposeContentTestRule.settleAndCapture(filePath: String) {
        mainClock.autoAdvance = true
        waitForIdle()
        onRoot().captureRoboImage(filePath = filePath, roborazziOptions = roborazziOptions)
    }

    @Composable
    private fun QueueDragStage(
        items: List<MediaItemEntity>,
        currentMediaId: Long,
        onMove: (Int, Int) -> Unit,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(appColors.background),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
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
                        onMoveIndex = onMove,
                    )
                }
            }
        }
    }

    private fun captureAllVariants(widthLabel: String) {
        var variant by mutableStateOf(QueueVariant.LONG)
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                QueueSheetStage(variant = variant)
            }
        }
        composeRule.waitForIdle()
        val shots = listOf(
            Triple(QueueVariant.LONG, lightAppearance, "light"),
            Triple(QueueVariant.LONG, darkAppearance, "dark"),
            Triple(QueueVariant.SHORT, lightAppearance, "light"),
            Triple(QueueVariant.SHORT, darkAppearance, "dark"),
            Triple(QueueVariant.EMPTY, lightAppearance, "light"),
            Triple(QueueVariant.EMPTY, darkAppearance, "dark"),
        )
        shots.forEach { (nextVariant, nextAppearance, themeLabel) ->
            composeRule.runOnUiThread {
                variant = nextVariant
                appearance = nextAppearance
            }
            composeRule.waitForIdle()
            composeRule.onRoot().captureRoboImage(
                filePath = "queue_sheet_${nextVariant.fileName}_${themeLabel}_$widthLabel.png",
                roborazziOptions = roborazziOptions,
            )
        }
    }

    private enum class QueueVariant(val fileName: String) {
        LONG("long"),
        SHORT("short"),
        EMPTY("empty"),
    }

    @Composable
    private fun QueueSheetStage(variant: QueueVariant) {
        val items = when (variant) {
            QueueVariant.LONG -> (1..24).map { index -> sampleQueueItem(index.toLong(), "第 $index 集") }
            QueueVariant.SHORT -> (1..3).map { index -> sampleQueueItem(index.toLong(), "第 $index 集") }
            QueueVariant.EMPTY -> emptyList()
        }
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
                        currentMediaId = if (items.size > 1) items[1].id else items.firstOrNull()?.id ?: -1L,
                        repeatMode = RepeatMode.OFF,
                        onRepeatModeChange = {},
                        onSelectIndex = {},
                    )
                }
            }
        }
    }

    private fun sampleQueueItem(id: Long, title: String): MediaItemEntity = MediaItemEntity(
        id = id,
        folderId = 1L,
        uri = "file:///test/$id.mp3",
        title = title,
        fileName = "$title.mp3",
        mediaType = MediaType.AUDIO,
        durationMs = (60_000L + id * 15_000L),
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
