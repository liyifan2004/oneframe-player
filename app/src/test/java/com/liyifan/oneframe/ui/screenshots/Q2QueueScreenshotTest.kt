/*
[INPUT]: 依赖 Compose UI Test（createComposeRule、isRoot、onAllNodes、onNodeWithText、onRoot、performClick）、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Roborazzi（captureRoboImage、RoborazziOptions）、OneFrameTheme、data.MediaItemEntity、domain（AppAccentId、AppAppearance、AppThemeMode、MediaSortField、MediaType、RepeatMode、SortDirection）、ui.player（QueueSheetContent、SharedPreferencesQueueOrderStorage、QueueOrderIdentity、QueueSortPreference、applyQueueOrder、sortSiblingQueue）与 ui.theme（AppComponentTokens、AppIconSize、AppRadii、AppPlayerLayout、AppSheetShape、appColors、controlBorder、rememberAppWindowSize）与 R.string.player_queue_clear_action/confirm_action/cancel 资源
[OUTPUT]: 导出 Q2QueueScreenshotTest（G-11 队列顶部紧凑化竖屏浅/深 2 张与横屏浅/深 2 张、G-12 手动顺序经真实 SharedPreferencesQueueOrderStorage 往返读取后恢复浅/深 2 张、G-13 清空队列确认弹层浅/深 2 张与确认后仅保留当前条目浅/深 2 张、G-14 继续播放入口按持久化自然排序（数字）浅/深 2 张，共 12 张 q2_* PNG 到 app/src/test/screenshots）
[POS]: test/ui/screenshots 的 Q2 播放队列批次（G-11–G-14）Roborazzi 验收证据测试。仅用于主控看图验收与回归对照，使用真实队列弹层内容组件、真实队列顺序存储与真实排序函数；仅在 Roborazzi record/verify/compare 任务下执行，普通单测经 RuleChain 前置假设跳过。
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
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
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
import com.liyifan.oneframe.domain.MediaSortField
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.RepeatMode
import com.liyifan.oneframe.domain.SortDirection
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.components.rememberAppWindowSize
import com.liyifan.oneframe.ui.player.QueueOrderIdentity
import com.liyifan.oneframe.ui.player.QueueSheetContent
import com.liyifan.oneframe.ui.player.QueueSortPreference
import com.liyifan.oneframe.ui.player.SharedPreferencesQueueOrderStorage
import com.liyifan.oneframe.ui.player.applyQueueOrder
import com.liyifan.oneframe.ui.player.sortSiblingQueue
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
class Q2QueueScreenshotTest {
    private val composeRule = createComposeRule()

    private val roborazziTaskGate = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val enabled = ROBORAZZI_TASK_PROPERTIES.any { property ->
                    System.getProperty(property) == "true"
                }
                assumeTrue("Q2 播放队列截图仅在 Roborazzi record/verify/compare 任务下执行", enabled)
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
    fun capture_g11_compact_top_portrait() {
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                QueueStage(
                    items = sampleItems(),
                    currentMediaId = 1L,
                    canResetQueueOrder = false,
                )
            }
        }
        composeRule.waitForIdle()
        captureBoth("q2_g11_portrait_{theme}_w400dp.png") { appearance = it }
    }

    @Test
    @Config(qualifiers = "zh-rCN-w800dp-h400dp-land-xhdpi")
    fun capture_g11_compact_top_landscape() {
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                QueueStage(
                    items = sampleItems(),
                    currentMediaId = 1L,
                    canResetQueueOrder = false,
                )
            }
        }
        composeRule.waitForIdle()
        captureBoth("q2_g11_landscape_{theme}_w800dp.png") { appearance = it }
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
    fun capture_g12_manual_order_restored_from_storage() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val queueKey = QueueOrderIdentity.siblingFolderQueueKey(
            sampleItems().first(),
            QueueSortPreference(MediaSortField.NATURAL_DIGITS, SortDirection.ASC),
        )
        val writer = SharedPreferencesQueueOrderStorage(context)
        writer.save(queueKey, listOf(3L, 1L, 2L, 4L))
        val reader = SharedPreferencesQueueOrderStorage(context)
        val restored = applyQueueOrder(reader.load(queueKey), sampleItems()) { it.id }
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                QueueStage(
                    items = restored,
                    currentMediaId = 1L,
                    canResetQueueOrder = true,
                )
            }
        }
        composeRule.waitForIdle()
        captureBoth("q2_g12_manual_order_restored_{theme}_w400dp.png") { appearance = it }
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
    fun capture_g13_clear_queue_confirm_and_result() {
        var appearance by mutableStateOf(lightAppearance)
        var items by mutableStateOf(sampleItems())
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                QueueStage(
                    items = items,
                    currentMediaId = 1L,
                    canResetQueueOrder = false,
                    onClearQueue = {
                        items = items.filter { it.id == 1L }
                    },
                )
            }
        }
        composeRule.waitForIdle()
        val context = ApplicationProvider.getApplicationContext<Application>()
        composeRule.onNodeWithText(context.getString(R.string.player_queue_clear_action)).performClick()
        composeRule.waitForIdle()
        captureDialogBoth("q2_g13_clear_confirm_{theme}_w400dp.png") { appearance = it }
        composeRule.onNodeWithText(context.getString(R.string.player_queue_clear_confirm_action)).performClick()
        composeRule.waitForIdle()
        captureBoth("q2_g13_cleared_{theme}_w400dp.png") { appearance = it }
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
    fun capture_g14_continue_playing_uses_persisted_natural_sort() {
        val sorted = sortSiblingQueue(
            items = listOf(
                sampleItem(1L, "第一集"),
                sampleItem(2L, "第三集"),
                sampleItem(3L, "第二集"),
                sampleItem(4L, "第十集"),
            ),
            preference = QueueSortPreference(MediaSortField.NATURAL_DIGITS, SortDirection.ASC),
        )
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                QueueStage(
                    items = sorted,
                    currentMediaId = 1L,
                    canResetQueueOrder = false,
                )
            }
        }
        composeRule.waitForIdle()
        captureBoth("q2_g14_natural_sort_{theme}_w400dp.png") { appearance = it }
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

    private fun captureDialogBoth(filePattern: String, setAppearance: (AppAppearance) -> Unit) {
        listOf(lightAppearance to "light", darkAppearance to "dark").forEach { (appearance, theme) ->
            composeRule.runOnUiThread { setAppearance(appearance) }
            composeRule.waitForIdle()
            val roots = composeRule.onAllNodes(isRoot())
            val count = roots.fetchSemanticsNodes().size
            if (count > 1) {
                roots[count - 1].captureRoboImage(
                    filePath = filePattern.replace("{theme}", theme),
                    roborazziOptions = roborazziOptions,
                )
            } else {
                composeRule.onRoot().captureRoboImage(
                    filePath = filePattern.replace("{theme}", theme),
                    roborazziOptions = roborazziOptions,
                )
            }
        }
    }

    @Composable
    private fun QueueStage(
        items: List<MediaItemEntity>,
        currentMediaId: Long,
        canResetQueueOrder: Boolean,
        onClearQueue: () -> Unit = {},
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
                        canResetQueueOrder = canResetQueueOrder,
                        onResetQueueOrder = {},
                        onClearQueue = onClearQueue,
                    )
                }
            }
        }
    }

    private fun sampleItems(): List<MediaItemEntity> = listOf(
        sampleItem(1L, "第一集"),
        sampleItem(2L, "第二集"),
        sampleItem(3L, "第三集"),
        sampleItem(4L, "第四集"),
    )

    private fun sampleItem(id: Long, title: String): MediaItemEntity = MediaItemEntity(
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
