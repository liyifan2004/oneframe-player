/*
[INPUT]: 依赖 Compose UI Test（createComposeRule、onNodeWithTag、onRoot、performTouchInput、down、up）、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、ApplicationProvider、Roborazzi（captureRoboImage、RoborazziOptions）、Compose foundation（background、Box、fillMaxSize、padding、width）、runtime（CompositionLocalProvider、getValue、mutableStateOf、remember、setValue）、ui（Modifier、platform.LocalDensity、unit.Density、unit.dp）、OneFrameTheme、domain（AppAccentId、AppAppearance、AppThemeMode、MediaType）、data（ImportedFolderEntity、MediaItemEntity）、testing（DebugVariantComposeUiRule、makeMediaItem）、同包 NoThumbnailStore、ui.components.LocalThumbnailStore、ui.home（ContinueCardState、FolderSummary、HomeScreen、HomeUiState、HERO_CARD_TAG、RecentRail）与 ui.theme.appDesignPalette
[OUTPUT]: 导出 Q5HomeScreenshotTest（G-15 首页整卡浅/深 + 整卡按压浅/深 4 张、G-16 最近播放头部浅/深 2 张，共 6 张 q5_* PNG 到 app/src/test/screenshots）
[POS]: test/ui/screenshots 的 Q5 首页卡片与入口位置批次（G-15、G-16）Roborazzi 验收证据测试。G-15 渲染真实 HomeScreen 首页（含重做 Hero 与最近播放轨道），G-15 按压态在 Hero 整卡中心按下后截图，G-16 渲染真实 RecentRail 区块；仅在 Roborazzi record/verify/compare 任务下执行，普通单测经 RuleChain 前置假设跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.screenshots

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.testing.makeMediaItem
import com.liyifan.oneframe.ui.components.LocalThumbnailStore
import com.liyifan.oneframe.ui.home.ContinueCardState
import com.liyifan.oneframe.ui.home.FolderSummary
import com.liyifan.oneframe.ui.home.HERO_CARD_TAG
import com.liyifan.oneframe.ui.home.HomeScreen
import com.liyifan.oneframe.ui.home.HomeUiState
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
class Q5HomeScreenshotTest {
    private val composeRule = createComposeRule()

    private val roborazziTaskGate = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val enabled = ROBORAZZI_TASK_PROPERTIES.any { property ->
                    System.getProperty(property) == "true"
                }
                assumeTrue("Q5 首页截图仅在 Roborazzi record/verify/compare 任务下执行", enabled)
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
    fun capture_g15_home_light_and_dark() {
        val thumbnailStore = NoThumbnailStore(ApplicationProvider.getApplicationContext())
        var appearance by mutableStateOf(lightAppearance)
        val homeState = sampleHomeState()
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalThumbnailStore provides thumbnailStore) {
                CompositionLocalProvider(
                    LocalDensity provides Density(density = baseDensity.density, fontScale = 1f),
                ) {
                    OneFrameTheme(appearance = appearance, fontScale = 1f) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(appDesignPalette.bg),
                        ) {
                            HomeSample(homeState)
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        captureThemePair("q5_g15_home_{theme}_w400dp.png") { appearance = it }
    }

    @Test
    fun capture_g15_full_card_pressed_light_and_dark() {
        val thumbnailStore = NoThumbnailStore(ApplicationProvider.getApplicationContext())
        var appearance by mutableStateOf(lightAppearance)
        val homeState = sampleHomeState()
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalThumbnailStore provides thumbnailStore) {
                CompositionLocalProvider(
                    LocalDensity provides Density(density = baseDensity.density, fontScale = 1f),
                ) {
                    OneFrameTheme(appearance = appearance, fontScale = 1f) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(appDesignPalette.bg),
                        ) {
                            HomeSample(homeState)
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        listOf(
            lightAppearance to "light",
            darkAppearance to "dark",
        ).forEach { (nextAppearance, themeKey) ->
            composeRule.runOnUiThread { appearance = nextAppearance }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag(HERO_CARD_TAG).performTouchInput { down(center) }
            composeRule.waitForIdle()
            composeRule.mainClock.advanceTimeBy(200L)
            composeRule.waitForIdle()
            composeRule.onRoot().captureRoboImage(
                filePath = "q5_g15_pressed_${themeKey}_w400dp.png",
                roborazziOptions = roborazziOptions,
            )
            composeRule.onNodeWithTag(HERO_CARD_TAG).performTouchInput { up() }
            composeRule.waitForIdle()
        }
    }

    @Test
    fun capture_g16_recent_header_light_and_dark() {
        val thumbnailStore = NoThumbnailStore(ApplicationProvider.getApplicationContext())
        var appearance by mutableStateOf(lightAppearance)
        val items = sampleRecentItems()
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalThumbnailStore provides thumbnailStore) {
                CompositionLocalProvider(
                    LocalDensity provides Density(density = baseDensity.density, fontScale = 1f),
                ) {
                    OneFrameTheme(appearance = appearance, fontScale = 1f) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(appDesignPalette.bg)
                                .padding(top = 24.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(400.dp)
                                    .padding(horizontal = 16.dp),
                            ) {
                                RecentRail(
                                    items = items,
                                    onPlayItem = {},
                                    onHistoryClick = {},
                                    onClearRequest = {},
                                )
                            }
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        captureThemePair("q5_g16_recent_header_{theme}_w400dp.png") { appearance = it }
    }

    private fun captureThemePair(
        fileNameTemplate: String,
        applyAppearance: (AppAppearance) -> Unit,
    ) {
        listOf(
            lightAppearance to "light",
            darkAppearance to "dark",
        ).forEach { (nextAppearance, themeKey) ->
            composeRule.runOnUiThread { applyAppearance(nextAppearance) }
            composeRule.waitForIdle()
            composeRule.onRoot().captureRoboImage(
                filePath = fileNameTemplate.replace("{theme}", themeKey),
                roborazziOptions = roborazziOptions,
            )
        }
    }

    @androidx.compose.runtime.Composable
    private fun HomeSample(state: HomeUiState) {
        HomeScreen(
            uiState = state,
            scanningFolderId = null,
            onImportClick = {},
            onSearchClick = {},
            onOpenTab = {},
            onFolderClick = { _, _ -> },
            onPlayItem = {},
            onRescanFolderRequest = {},
            onCancelRescan = {},
            onExpandFolderRequest = {},
            onMergeGroupRequest = {},
            onRenameFolderRequest = {},
            onDeleteFolderRequest = {},
            onClearRecentRequest = {},
            onNetworkMediaClick = {},
            onRetryLoad = {},
        )
    }

    private fun sampleRecentItems(): List<MediaItemEntity> = listOf(
        makeMediaItem(
            id = 1L,
            folderId = 1L,
            title = "深潜第一集",
            fileName = "深潜第一集.mp4",
            mediaType = MediaType.VIDEO,
            relativePath = "第 1 季/深潜第一集.mp4",
            parentPath = "第 1 季",
            durationMs = 2_700_000L,
            sizeBytes = 64_000_000L,
            positionMs = 754_000L,
            lastPlayedAt = 1_700_000_500_000L,
        ),
        makeMediaItem(
            id = 2L,
            folderId = 1L,
            title = "深潜第二集",
            fileName = "深潜第二集.mp4",
            mediaType = MediaType.VIDEO,
            relativePath = "第 1 季/深潜第二集.mp4",
            parentPath = "第 1 季",
            durationMs = 2_700_000L,
            sizeBytes = 64_000_000L,
            positionMs = 0L,
            lastPlayedAt = null,
        ),
    )

    private fun sampleFolders(): List<FolderSummary> = listOf(
        FolderSummary(
            folder = ImportedFolderEntity(
                id = 1L,
                name = "电影收藏",
                sourcePath = "Movies",
                importedAt = 1_700_000_000_000L,
            ),
            videoCount = 24,
            audioCount = 0,
            subfolderCount = 3,
            totalSizeBytes = 12_000_000_000L,
            coverItems = emptyList(),
        ),
        FolderSummary(
            folder = ImportedFolderEntity(
                id = 2L,
                name = "音乐现场",
                sourcePath = "Music",
                importedAt = 1_700_000_100_000L,
            ),
            videoCount = 0,
            audioCount = 18,
            subfolderCount = 2,
            totalSizeBytes = 2_400_000_000L,
            coverItems = emptyList(),
        ),
        FolderSummary(
            folder = ImportedFolderEntity(
                id = 3L,
                name = "纪录片",
                sourcePath = "Documentaries",
                importedAt = 1_700_000_200_000L,
            ),
            videoCount = 9,
            audioCount = 0,
            subfolderCount = 1,
            totalSizeBytes = 8_600_000_000L,
            coverItems = emptyList(),
        ),
    )

    private fun sampleHomeState(): HomeUiState.Ready {
        val continueItem = sampleRecentItems().first()
        val nextItem = sampleRecentItems().last()
        val recentAudio = makeMediaItem(
            id = 3L,
            folderId = 2L,
            title = "雨夜爵士现场 · 第三乐章",
            fileName = "雨夜爵士现场.mp3",
            mediaType = MediaType.AUDIO,
            relativePath = "音乐现场/雨夜爵士现场.mp3",
            parentPath = "音乐现场",
            durationMs = 1_542_000L,
            sizeBytes = 8_000_000L,
            positionMs = 600_000L,
            lastPlayedAt = 1_700_000_400_000L,
        )
        val recentVideo = makeMediaItem(
            id = 4L,
            folderId = 1L,
            title = "海边日落 4K 延时摄影",
            fileName = "海边日落 4K 延时摄影.mp4",
            mediaType = MediaType.VIDEO,
            relativePath = "电影收藏/海边日落 4K 延时摄影.mp4",
            parentPath = "电影收藏",
            durationMs = 270_000L,
            sizeBytes = 96_000_000L,
            positionMs = 0L,
            lastPlayedAt = 1_700_000_300_000L,
        )
        val folders = sampleFolders()
        return HomeUiState.Ready(
            folders = folders,
            continueCard = ContinueCardState(
                primaryItem = continueItem,
                nextItem = nextItem,
                isResume = true,
                lastPlayedItem = continueItem,
            ),
            recentlyPlayed = listOf(continueItem, nextItem, recentAudio, recentVideo),
            favorites = listOf(recentAudio, recentVideo),
            totalMediaCount = 51,
        )
    }

    private companion object {
        val ROBORAZZI_TASK_PROPERTIES: List<String> = listOf(
            "roborazzi.test.record",
            "roborazzi.test.verify",
            "roborazzi.test.compare",
        )
    }
}
