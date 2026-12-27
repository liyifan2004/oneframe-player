/*
[INPUT]: 依赖 Compose UI Test（createComposeRule、onAllNodes、isRoot、onNodeWithContentDescription、onNodeWithText、performClick、performScrollTo、onRoot）、Robolectric（AndroidJUnit4、Config、GraphicsMode）、Roborazzi（captureRoboImage、RoborazziOptions）、Compose foundation（background、layout）、Material3（MaterialTheme、clip）、runtime（CompositionLocalProvider、mutableStateOf）、OneFrameTheme、AppAppearance/AppThemeMode/AppAccentId、domain（AppSettings、MediaType、PlaybackSessionRecord、PlaybackSessionSource、WatchedRange）、testing（DebugVariantComposeUiRule、makeMediaItem）、ui.playbackhistory（PlaybackHistoryScreen、PlaybackHistoryUiState）、ui.folder（FolderListContent、FolderUiState）、ui.player（PlayerSettingsCallbacks、PlayerSettingsSheetContent、PlayerSettingsState）与 ui.screenshots.NoThumbnailStore
[OUTPUT]: 导出 PlaybackHistoryScreenshotTest（详情页有记录/空态 × 浅色深色 4 张、清空播放记录二次确认弹层浅深 2 张、媒体项更多菜单入口浅深 2 张、播放页媒体信息入口浅深 2 张，共 10 张 golden PNG 到 app/src/test/screenshots）
[POS]: test/ui/screenshots 的 D1 阶段二播放记录详情 golden 截图回归测试。仅在 Roborazzi record/verify/compare 任务下执行，普通 testDebugUnitTest 经 RuleChain 前置假设跳过；采用固定 Asia/Shanghai 时区与固定时间戳保证跨环境确定性。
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppSettings
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.PlaybackHistoryPolicy
import com.liyifan.oneframe.domain.PlaybackSessionRecord
import com.liyifan.oneframe.domain.PlaybackSessionSource
import com.liyifan.oneframe.domain.WatchedRange
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.testing.makeMediaItem
import com.liyifan.oneframe.ui.components.LocalThumbnailStore
import com.liyifan.oneframe.ui.folder.FolderListContent
import com.liyifan.oneframe.ui.folder.FolderUiState
import com.liyifan.oneframe.ui.playbackhistory.PlaybackHistoryScreen
import com.liyifan.oneframe.ui.playbackhistory.PlaybackHistoryUiState
import com.liyifan.oneframe.ui.player.PlayerSettingsCallbacks
import com.liyifan.oneframe.ui.player.PlayerSettingsSheetContent
import com.liyifan.oneframe.ui.player.PlayerSettingsState
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSheetShape
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.appColors
import com.liyifan.oneframe.ui.theme.controlBorder
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.TimeZone

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class PlaybackHistoryScreenshotTest {
    private val composeRule = createComposeRule()

    private val roborazziTaskGate = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val enabled = ROBORAZZI_TASK_PROPERTIES.any { property ->
                    System.getProperty(property) == "true"
                }
                assumeTrue(
                    "播放记录详情 golden 截图仅在 Roborazzi record/verify/compare 任务下执行",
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

    private var originalTimeZone: TimeZone? = null

    @Before
    fun pinTimeZone() {
        originalTimeZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"))
    }

    @After
    fun restoreTimeZone() {
        originalTimeZone?.let(TimeZone::setDefault)
    }

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long = ZonedDateTime.of(
        year,
        month,
        day,
        hour,
        minute,
        0,
        0,
        ZoneId.of("Asia/Shanghai"),
    ).toInstant().toEpochMilli()

    private fun sampleRecordsState(): PlaybackHistoryUiState {
        val durationMs = 2_700_000L
        val sessions = listOf(
            PlaybackSessionRecord(
                id = 2L,
                mediaId = 1L,
                startedAt = at(2026, 12, 25, 20, 10),
                endedAt = at(2026, 12, 25, 20, 42),
                lastPositionMs = 1_680_000L,
                completed = false,
                source = PlaybackSessionSource.AUTO_RESUME,
                ranges = listOf(
                    WatchedRange(360_000L, 630_000L),
                    WatchedRange(1_500_000L, 1_680_000L),
                ),
            ),
            PlaybackSessionRecord(
                id = 1L,
                mediaId = 1L,
                startedAt = at(2026, 12, 24, 14, 32),
                endedAt = at(2026, 12, 24, 15, 5),
                lastPositionMs = 2_700_000L,
                completed = true,
                source = PlaybackSessionSource.MANUAL,
                ranges = listOf(
                    WatchedRange(0L, 840_000L),
                    WatchedRange(1_440_000L, 1_740_000L),
                    WatchedRange(2_610_000L, 2_700_000L),
                ),
            ),
        )
        return PlaybackHistoryUiState(
            isLoading = false,
            mediaTitle = "深潜第一集",
            durationMs = durationMs,
            sessions = sessions,
            coveragePercent = PlaybackHistoryPolicy.coveragePercent(sessions, durationMs),
            isCompleted = PlaybackHistoryPolicy.isCompleted(
                persistedCompleted = false,
                sessions = sessions,
                durationMs = durationMs,
            ),
        )
    }

    private fun sampleEmptyState(): PlaybackHistoryUiState = PlaybackHistoryUiState(
        isLoading = false,
        mediaTitle = "深潜第一集",
        durationMs = 2_700_000L,
        sessions = emptyList(),
        coveragePercent = 0,
        isCompleted = false,
    )

    private fun captureDetailPair(
        state: PlaybackHistoryUiState,
        lightFile: String,
        darkFile: String,
    ) {
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                PlaybackHistoryScreen(
                    uiState = state,
                    onBack = {},
                    onRetry = {},
                    onClearPlaybackRecords = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(filePath = lightFile, roborazziOptions = roborazziOptions)
        composeRule.runOnUiThread { appearance = darkAppearance }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(filePath = darkFile, roborazziOptions = roborazziOptions)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
    fun capture_detail_with_records_light_and_dark() {
        captureDetailPair(
            state = sampleRecordsState(),
            lightFile = "playback_history_detail_light_w400dp.png",
            darkFile = "playback_history_detail_dark_w400dp.png",
        )
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
    fun capture_detail_clear_confirm_light_and_dark() {
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                PlaybackHistoryScreen(
                    uiState = sampleRecordsState(),
                    onBack = {},
                    onRetry = {},
                    onClearPlaybackRecords = {},
                )
            }
        }
        composeRule.waitForIdle()
        val context = ApplicationProvider.getApplicationContext<Application>()
        composeRule.onNodeWithText(context.getString(R.string.playback_history_clear_action)).performClick()
        composeRule.waitForIdle()
        val roots = composeRule.onAllNodes(isRoot())
        val rootCount = roots.fetchSemanticsNodes().size
        listOf(
            lightAppearance to "playback_history_clear_confirm_light_w400dp.png",
            darkAppearance to "playback_history_clear_confirm_dark_w400dp.png",
        ).forEach { (nextAppearance, fileName) ->
            composeRule.runOnUiThread { appearance = nextAppearance }
            composeRule.waitForIdle()
            if (rootCount > 1) {
                roots[rootCount - 1].captureRoboImage(filePath = fileName, roborazziOptions = roborazziOptions)
            } else {
                composeRule.onRoot().captureRoboImage(filePath = fileName, roborazziOptions = roborazziOptions)
            }
        }
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
    fun capture_detail_empty_light_and_dark() {
        captureDetailPair(
            state = sampleEmptyState(),
            lightFile = "playback_history_empty_light_w400dp.png",
            darkFile = "playback_history_empty_dark_w400dp.png",
        )
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
    fun capture_folder_more_menu_entry_light_and_dark() {
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                FolderMenuStage()
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("「深潜第一集」的更多操作").performClick()
        composeRule.waitForIdle()
        val roots = composeRule.onAllNodes(isRoot())
        val rootCount = roots.fetchSemanticsNodes().size
        listOf(
            lightAppearance to "playback_history_entry_folder_menu_light_w400dp.png",
            darkAppearance to "playback_history_entry_folder_menu_dark_w400dp.png",
        ).forEach { (nextAppearance, fileName) ->
            composeRule.runOnUiThread { appearance = nextAppearance }
            composeRule.waitForIdle()
            if (rootCount > 1) {
                roots[rootCount - 1].captureRoboImage(filePath = fileName, roborazziOptions = roborazziOptions)
            } else {
                composeRule.onRoot().captureRoboImage(filePath = fileName, roborazziOptions = roborazziOptions)
            }
        }
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
    fun capture_player_media_info_entry_light_and_dark() {
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                PlayerInfoEntryStage()
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("深潜第一集").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("播放记录").performScrollTo()
        composeRule.waitForIdle()
        listOf(
            lightAppearance to "playback_history_entry_player_info_light_w400dp.png",
            darkAppearance to "playback_history_entry_player_info_dark_w400dp.png",
        ).forEach { (nextAppearance, fileName) ->
            composeRule.runOnUiThread { appearance = nextAppearance }
            composeRule.waitForIdle()
            composeRule.onRoot().captureRoboImage(filePath = fileName, roborazziOptions = roborazziOptions)
        }
    }

    @Composable
    private fun FolderMenuStage() {
        val thumbnailStore = NoThumbnailStore(ApplicationProvider.getApplicationContext<Application>())
        val item = makeMediaItem(
            id = 1L,
            folderId = 1L,
            title = "深潜第一集",
            fileName = "deep_dive_ep1.mp4",
            mediaType = MediaType.VIDEO,
            relativePath = "第 1 季/深潜第一集.mp4",
            parentPath = "第 1 季",
            durationMs = 2_700_000L,
            positionMs = 754_000L,
            lastPlayedAt = at(2026, 12, 24, 14, 32),
        )
        val state = FolderUiState(
            isLoading = false,
            folder = ImportedFolderEntity(id = 1L, name = "第 1 季", sourcePath = "Movies/Season1", importedAt = 1L),
            items = listOf(item),
            allItems = listOf(item),
            totalMediaCount = 1,
            mediaInDirectoryCount = 1,
            gridMode = false,
        )
        CompositionLocalProvider(LocalThumbnailStore provides thumbnailStore) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(appColors.background),
            ) {
                FolderListContent(
                    uiState = state,
                    onOpenDirectory = {},
                    onItemClick = {},
                    onToggleFavorite = {},
                    onToggleSelection = {},
                    onClearFilters = {},
                    onClearSearch = {},
                    initialScroll = null,
                    onSaveScroll = { _, _, _, _ -> },
                    onOpenPlaybackHistory = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    @Composable
    private fun PlayerInfoEntryStage() {
        val item = makeMediaItem(
            id = 1L,
            title = "深潜第一集",
            fileName = "deep_dive_ep1.mp4",
            mediaType = MediaType.VIDEO,
            durationMs = 2_700_000L,
        )
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(appColors.background),
        ) {
            val maxSheetHeight = maxHeight * 0.9f
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .heightIn(max = maxSheetHeight)
                    .clip(AppSheetShape)
                    .background(appColors.surface),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PlayerSheetHandleSample()
                Box(
                    modifier = Modifier
                        .fillMaxWidth(),
                ) {
                    PlayerSettingsSheetContent(
                        state = PlayerSettingsState(
                            item = item,
                            isVideo = true,
                            currentSpeed = 1f,
                            brightnessValue = 0.5f,
                            resizeIndex = 0,
                            settings = AppSettings(),
                            positionMs = { 754_000L },
                            durationMs = { 2_700_000L },
                        ),
                        callbacks = PlayerSettingsCallbacks(
                            onTracksClick = {},
                            onTagsClick = {},
                            onOpenDirectory = {},
                            onOpenGlobalSettings = {},
                            onToggleScreenRecording = {},
                            onCaptureFrame = {},
                            onStepFrame = {},
                            onSharePlaybackPosition = {},
                            onShareMediaFile = {},
                            onOpenMediaExternally = {},
                            onPlaybackHistoryClick = {},
                        ),
                    )
                }
            }
        }
    }

    @Composable
    private fun PlayerSheetHandleSample() {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AppComponentTokens.TouchTarget),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(width = AppIconSize.s32, height = AppComponentTokens.ProgressHeight)
                    .clip(AppRadii.pill)
                    .background(appColors.controlBorder),
            )
        }
    }

    private companion object {
        val ROBORAZZI_TASK_PROPERTIES: List<String> = listOf(
            "roborazzi.test.record",
            "roborazzi.test.verify",
            "roborazzi.test.compare",
        )
    }
}
