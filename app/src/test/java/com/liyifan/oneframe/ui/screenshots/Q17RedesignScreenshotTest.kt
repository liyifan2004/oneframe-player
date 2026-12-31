/*
[INPUT]: 依赖 Compose UI Test（createComposeRule、onRoot）、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、ApplicationProvider、Roborazzi（captureRoboImage、RoborazziOptions）、Compose foundation（background、rememberScrollState、verticalScroll、layout）、runtime（CompositionLocalProvider、getValue、mutableStateOf、setValue）、ui（Modifier、platform.LocalDensity、unit.Density、unit.dp）、OneFrameTheme、domain（AppAccentId、AppAppearance、AppThemeMode、MediaType）、data（MediaItemEntity、ThumbnailStore）、testing（DebugVariantComposeUiRule、makeMediaItem）、android.graphics.Bitmap/Color、同包 NoThumbnailStore、ui.components.LocalThumbnailStore、ui.home（ContinueCardState、ContinueHeroCard、RecentRail）、ui.folder.MediaGridTile 与 ui.theme.appDesignPalette
[OUTPUT]: 导出 Q17RedesignScreenshotTest（G-42/G-44 第二轮开头/中段/结尾继续播放卡片、G-43 最近播放当前进度与目录已播完标签、G-45 白底缩略图遮罩覆盖浅深共 12 张 q17_* PNG 到 app/src/test/screenshots）
[POS]: test/ui/screenshots 的 Q17 继续播放逻辑修复与卡片遮罩批次（G-42–G-45）Roborazzi 验收证据测试。仅在 Roborazzi record/verify/compare 任务下执行，普通单测经 RuleChain 前置假设跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.screenshots

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.ThumbnailStore
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.testing.makeMediaItem
import com.liyifan.oneframe.ui.components.LocalThumbnailStore
import com.liyifan.oneframe.ui.folder.MediaGridTile
import com.liyifan.oneframe.ui.home.ContinueCardState
import com.liyifan.oneframe.ui.home.ContinueHeroCard
import com.liyifan.oneframe.ui.home.RecentRail
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.appDesignPalette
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
@Config(sdk = [34], application = Application::class, qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
class Q17RedesignScreenshotTest {
    private val composeRule = createComposeRule()

    private val roborazziTaskGate = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val enabled = ROBORAZZI_TASK_PROPERTIES.any { property ->
                    System.getProperty(property) == "true"
                }
                assumeTrue("Q17 截图仅在 Roborazzi record/verify/compare 任务下执行", enabled)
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
    fun capture_g42_g44_continue_card_three_states_light_and_dark() {
        val thumbnailStore = NoThumbnailStore(ApplicationProvider.getApplicationContext())
        var appearance by mutableStateOf(lightAppearance)
        var card by mutableStateOf(continueState(positionMs = 15_000L, isResume = true))
        composeRule.setContent {
            Q17ThemeStage(appearance = appearance, thumbnailStore = thumbnailStore) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                ) {
                    ContinueHeroCard(card = card, onPlayItem = {}, onOpenDirectory = {})
                }
            }
        }
        composeRule.waitForIdle()
        listOf(lightAppearance to "light", darkAppearance to "dark").forEach { (target, suffix) ->
            composeRule.runOnUiThread {
                appearance = target
                card = continueState(positionMs = 15_000L, isResume = true)
            }
            composeRule.waitForIdle()
            capture("q17_g42_continue_start_${suffix}_w400dp.png")
            composeRule.runOnUiThread {
                card = continueState(positionMs = 165_000L, isResume = true)
            }
            composeRule.waitForIdle()
            capture("q17_g42_continue_mid_${suffix}_w400dp.png")
            composeRule.runOnUiThread {
                card = continueState(positionMs = 330_000L, isResume = false)
            }
            composeRule.waitForIdle()
            capture("q17_g44_continue_end_${suffix}_w400dp.png")
        }
    }

    @Test
    fun capture_g43_recent_progress_light_and_dark() {
        val thumbnailStore = NoThumbnailStore(ApplicationProvider.getApplicationContext())
        var appearance by mutableStateOf(lightAppearance)
        val recentItems = listOf(
            currentItem(positionMs = 15_000L),
            finishedItem(),
        )
        composeRule.setContent {
            Q17ThemeStage(appearance = appearance, thumbnailStore = thumbnailStore) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                ) {
                    RecentRail(
                        items = recentItems,
                        onPlayItem = {},
                        onHistoryClick = {},
                        onClearRequest = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        listOf(lightAppearance to "light", darkAppearance to "dark").forEach { (target, suffix) ->
            composeRule.runOnUiThread { appearance = target }
            composeRule.waitForIdle()
            capture("q17_g43_recent_progress_${suffix}_w400dp.png")
        }
    }

    @Test
    fun capture_g43_folder_watched_label_light_and_dark() {
        val thumbnailStore = NoThumbnailStore(ApplicationProvider.getApplicationContext())
        var appearance by mutableStateOf(lightAppearance)
        val folderItems = listOf(
            currentItem(positionMs = 0L),
            finishedItem(),
        )
        composeRule.setContent {
            Q17ThemeStage(appearance = appearance, thumbnailStore = thumbnailStore) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    folderItems.forEach { item ->
                        Box(modifier = Modifier.width(176.dp)) {
                            MediaGridTile(
                                item = item,
                                isSelectionMode = false,
                                isSelected = false,
                                onClick = {},
                                onLongClick = {},
                                onToggleFavorite = {},
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        listOf(lightAppearance to "light", darkAppearance to "dark").forEach { (target, suffix) ->
            composeRule.runOnUiThread { appearance = target }
            composeRule.waitForIdle()
            capture("q17_g43_folder_watched_${suffix}_w400dp.png")
        }
    }

    @Test
    fun capture_g45_hero_scrim_coverage_light_and_dark() {
        val thumbnailStore = SolidWhiteThumbnailStore(ApplicationProvider.getApplicationContext())
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            Q17ThemeStage(appearance = appearance, thumbnailStore = thumbnailStore) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                ) {
                    ContinueHeroCard(
                        card = continueState(positionMs = 15_000L, isResume = true),
                        onPlayItem = {},
                        onOpenDirectory = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        listOf(lightAppearance to "light", darkAppearance to "dark").forEach { (target, suffix) ->
            composeRule.runOnUiThread { appearance = target }
            composeRule.waitForIdle()
            capture("q17_g45_scrim_${suffix}_w400dp.png")
        }
    }

    private fun capture(fileName: String) {
        composeRule.onRoot().captureRoboImage(filePath = fileName, roborazziOptions = roborazziOptions)
    }

    @Composable
    private fun Q17ThemeStage(
        appearance: AppAppearance,
        thumbnailStore: ThumbnailStore,
        content: @Composable () -> Unit,
    ) {
        val baseDensity = LocalDensity.current
        CompositionLocalProvider(LocalThumbnailStore provides thumbnailStore) {
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1f),
            ) {
                OneFrameTheme(appearance = appearance, fontScale = 1f) {
                    Box(modifier = Modifier.fillMaxSize().background(appDesignPalette.bg)) {
                        content()
                    }
                }
            }
        }
    }

    private fun continueState(positionMs: Long, isResume: Boolean): ContinueCardState {
        val item = currentItem(positionMs = positionMs)
        return ContinueCardState(
            primaryItem = item,
            nextItem = finishedItem(),
            isResume = isResume,
            lastPlayedItem = item,
        )
    }

    private fun currentItem(positionMs: Long): MediaItemEntity = makeMediaItem(
        id = 1L,
        folderId = 1L,
        title = "1.4-思考的真相-因果",
        fileName = "1.4-思考的真相-因果.mp4",
        mediaType = MediaType.VIDEO,
        relativePath = "思考的真相/1.4-思考的真相-因果.mp4",
        parentPath = "思考的真相",
        durationMs = 330_000L,
        sizeBytes = 128_000_000L,
        positionMs = positionMs,
        lastPlayedAt = 1_700_000_500_000L,
        isWatchedCompleted = true,
    )

    private fun finishedItem(): MediaItemEntity = makeMediaItem(
        id = 2L,
        folderId = 1L,
        title = "1.5-思考的真相-决策",
        fileName = "1.5-思考的真相-决策.mp4",
        mediaType = MediaType.VIDEO,
        relativePath = "思考的真相/1.5-思考的真相-决策.mp4",
        parentPath = "思考的真相",
        durationMs = 330_000L,
        sizeBytes = 132_000_000L,
        positionMs = 0L,
        lastPlayedAt = 1_700_000_400_000L,
        isWatchedCompleted = true,
    )

    private class SolidWhiteThumbnailStore(context: android.content.Context) : ThumbnailStore(context) {
        private val bitmap: Bitmap by lazy {
            Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
                eraseColor(Color.WHITE)
            }
        }

        override fun peek(uri: String): Bitmap = bitmap

        override suspend fun load(uri: String, mediaType: MediaType): Bitmap = bitmap
    }

    private companion object {
        val ROBORAZZI_TASK_PROPERTIES: List<String> = listOf(
            "roborazzi.test.record",
            "roborazzi.test.verify",
            "roborazzi.test.compare",
        )
    }
}
