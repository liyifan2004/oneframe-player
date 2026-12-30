/*
[INPUT]: 依赖 Compose UI Test（createComposeRule、onNodeWithTag、onNodeWithContentDescription、onNodeWithText、onRoot、performTouchInput）、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、ApplicationProvider、Roborazzi（captureRoboImage、RoborazziOptions）、Compose foundation（background、layout）、runtime（CompositionLocalProvider、getValue、mutableStateOf、setValue）、OneFrameTheme、domain（AppAccentId、AppAppearance、AppThemeMode、MediaType）、data（ImportedFolderEntity、MediaItemEntity、ThumbnailStore）、testing（DebugVariantComposeUiRule、makeMediaItem）、同包 NoThumbnailStore、ui.components.LocalThumbnailStore、ui.home（ContinueCardState、FolderSummary、ContinueHeroCard、FolderTile、HERO_CARD_TAG、HERO_PRIMARY_ACTION_TAG、HERO_NEXT_ACTION_TAG）、ui.history（HistoryEntry、HistoryRow）、ui.settings（SettingsCard、SettingsEntryRow、SettingsEntryRowContent、SwitchRow）与 ui.theme（appDesignPalette、AppSettingsLayout）
[OUTPUT]: 导出 Q10RedesignScreenshotTest（G-35 继续播放按钮 / 下一个按钮 / 已导入文件夹三点 / 播放历史行 / 设置入口行与开关行浅深按压截图，G-29 真实缩略图 Hero 卡片浅深截图，共 22 张 q10_* PNG 到 app/src/test/screenshots）
[POS]: test/ui/screenshots 的 Q10 按压反馈统一与卡片圆角白线（G-35、G-29）Roborazzi 验收证据测试。使用真实共享控件与真实触摸按下状态；仅在 Roborazzi record/verify/compare 任务下执行，普通单测经 RuleChain 前置假设跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.screenshots

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.ThumbnailStore
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.testing.makeMediaItem
import com.liyifan.oneframe.ui.components.LocalThumbnailStore
import com.liyifan.oneframe.ui.history.HistoryEntry
import com.liyifan.oneframe.ui.history.HistoryRow
import com.liyifan.oneframe.ui.home.ContinueCardState
import com.liyifan.oneframe.ui.home.ContinueHeroCard
import com.liyifan.oneframe.ui.home.FolderSummary
import com.liyifan.oneframe.ui.home.FolderTile
import com.liyifan.oneframe.ui.home.HERO_NEXT_ACTION_TAG
import com.liyifan.oneframe.ui.home.HERO_PRIMARY_ACTION_TAG
import com.liyifan.oneframe.ui.settings.SettingsCard
import com.liyifan.oneframe.ui.settings.SettingsEntryRow
import com.liyifan.oneframe.ui.settings.SettingsEntryRowContent
import com.liyifan.oneframe.ui.settings.SwitchRow
import com.liyifan.oneframe.ui.settings.switchRowPadding
import com.liyifan.oneframe.ui.theme.AppSettingsLayout
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.Spacing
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
class Q10RedesignScreenshotTest {
    private val composeRule = createComposeRule()

    private val roborazziTaskGate = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val enabled = ROBORAZZI_TASK_PROPERTIES.any { property ->
                    System.getProperty(property) == "true"
                }
                assumeTrue("Q10 截图仅在 Roborazzi record/verify/compare 任务下执行", enabled)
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
    fun capture_g35_hero_actions_pressed_light_and_dark() {
        val thumbnailStore = NoThumbnailStore(ApplicationProvider.getApplicationContext())
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            Q10ThemeStage(appearance = appearance, thumbnailStore = thumbnailStore) {
                Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                    ContinueHeroCard(
                        card = sampleContinueCard(),
                        onPlayItem = {},
                        onOpenDirectory = {},
                        modifier = Modifier.height(208.dp),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        listOf(lightAppearance to "light", darkAppearance to "dark").forEach { (target, suffix) ->
            composeRule.runOnUiThread { appearance = target }
            composeRule.waitForIdle()
            capture("q10_g35_hero_normal_${suffix}_w400dp.png")
            composeRule.onNodeWithTag(HERO_PRIMARY_ACTION_TAG).performTouchInput { down(center) }
            advancePress()
            capture("q10_g35_hero_play_pressed_${suffix}_w400dp.png")
            composeRule.onNodeWithTag(HERO_PRIMARY_ACTION_TAG).performTouchInput { cancel() }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag(HERO_NEXT_ACTION_TAG).performTouchInput { down(center) }
            advancePress()
            capture("q10_g35_hero_next_pressed_${suffix}_w400dp.png")
            composeRule.onNodeWithTag(HERO_NEXT_ACTION_TAG).performTouchInput { cancel() }
            composeRule.waitForIdle()
        }
    }

    @Test
    fun capture_g35_folder_more_pressed_light_and_dark() {
        val thumbnailStore = NoThumbnailStore(ApplicationProvider.getApplicationContext())
        var appearance by mutableStateOf(lightAppearance)
        val folderSummary = sampleFolderSummary()
        val moreLabel = ApplicationProvider.getApplicationContext<Application>()
            .getString(R.string.home_folder_actions_format, "电影收藏")
        composeRule.setContent {
            Q10ThemeStage(appearance = appearance, thumbnailStore = thumbnailStore) {
                Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                    Box(modifier = Modifier.width(184.dp)) {
                        FolderTile(
                            summary = folderSummary,
                            wide = false,
                            isScanning = false,
                            rescanEnabled = true,
                            onClick = {},
                            onRescanRequest = {},
                            onRenameRequest = {},
                            onDeleteRequest = {},
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        listOf(lightAppearance to "light", darkAppearance to "dark").forEach { (target, suffix) ->
            composeRule.runOnUiThread { appearance = target }
            composeRule.waitForIdle()
            capture("q10_g35_folder_more_normal_${suffix}_w400dp.png")
            val more = composeRule.onNode(hasContentDescription(moreLabel))
            more.performTouchInput { down(center) }
            advancePress()
            capture("q10_g35_folder_more_pressed_${suffix}_w400dp.png")
            more.performTouchInput { cancel() }
            composeRule.waitForIdle()
        }
    }

    @Test
    fun capture_g35_history_row_pressed_light_and_dark() {
        val thumbnailStore = NoThumbnailStore(ApplicationProvider.getApplicationContext())
        var appearance by mutableStateOf(lightAppearance)
        val entries = sampleHistoryEntries()
        composeRule.setContent {
            Q10ThemeStage(appearance = appearance, thumbnailStore = thumbnailStore) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                ) {
                    entries.forEach { entry ->
                        HistoryRow(
                            entry = entry,
                            onClick = {},
                            onToggleFavorite = {},
                            onMarkWatched = {},
                            onResetProgress = {},
                            onHide = {},
                            onRemove = {},
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        listOf(lightAppearance to "light", darkAppearance to "dark").forEach { (target, suffix) ->
            composeRule.runOnUiThread { appearance = target }
            composeRule.waitForIdle()
            capture("q10_g35_history_normal_${suffix}_w400dp.png")
            val row = composeRule.onNodeWithText("深潜第一集")
            row.performTouchInput { down(center) }
            advancePress()
            capture("q10_g35_history_pressed_${suffix}_w400dp.png")
            row.performTouchInput { cancel() }
            composeRule.waitForIdle()
        }
    }

    @Test
    fun capture_g35_settings_rows_pressed_light_and_dark() {
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            Q10ThemeStage(appearance = appearance) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                ) {
                    SettingsCard(contentPadding = PaddingValues(Spacing.none)) {
                        SettingsEntryRow(
                            content = SettingsEntryRowContent(
                                title = "播放与媒体库",
                                subtitle = "常驻进度条、角标与续播",
                            ),
                            onClick = {},
                            horizontalPadding = AppSettingsLayout.menuRowPaddingHorizontal,
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    SettingsCard(contentPadding = PaddingValues(Spacing.none)) {
                        SwitchRow(
                            title = "自动下一集",
                            subtitle = "播完自动播放队列下一项",
                            checked = true,
                            onCheckedChange = {},
                            contentPadding = switchRowPadding(top = Spacing.s16, bottom = Spacing.s16),
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        listOf(lightAppearance to "light", darkAppearance to "dark").forEach { (target, suffix) ->
            composeRule.runOnUiThread { appearance = target }
            composeRule.waitForIdle()
            capture("q10_g35_settings_normal_${suffix}_w400dp.png")
            val entry = composeRule.onNodeWithText("播放与媒体库")
            entry.performTouchInput { down(center) }
            advancePress()
            capture("q10_g35_settings_entry_pressed_${suffix}_w400dp.png")
            entry.performTouchInput { cancel() }
            composeRule.waitForIdle()
            val switchRow = composeRule.onNodeWithText("自动下一集")
            switchRow.performTouchInput { down(center) }
            advancePress()
            capture("q10_g35_settings_switch_pressed_${suffix}_w400dp.png")
            switchRow.performTouchInput { cancel() }
            composeRule.waitForIdle()
        }
    }

    @Test
    fun capture_g29_hero_corners_with_real_thumbnail_light_and_dark() {
        val thumbnailStore = SolidDarkThumbnailStore(ApplicationProvider.getApplicationContext())
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            Q10ThemeStage(appearance = appearance, thumbnailStore = thumbnailStore) {
                Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                    ContinueHeroCard(
                        card = sampleContinueCard(),
                        onPlayItem = {},
                        onOpenDirectory = {},
                        modifier = Modifier.height(208.dp),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        listOf(lightAppearance to "light", darkAppearance to "dark").forEach { (target, suffix) ->
            composeRule.runOnUiThread { appearance = target }
            composeRule.waitForIdle()
            capture("q10_g29_hero_image_${suffix}_w400dp.png")
        }
    }

    private fun advancePress() {
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(200L)
        composeRule.waitForIdle()
    }

    private fun capture(fileName: String) {
        composeRule.onRoot().captureRoboImage(filePath = fileName, roborazziOptions = roborazziOptions)
    }

    @Composable
    private fun Q10ThemeStage(
        appearance: AppAppearance,
        thumbnailStore: ThumbnailStore = NoThumbnailStore(ApplicationProvider.getApplicationContext()),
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

    private fun sampleContinueCard(): ContinueCardState {
        val primary = makeMediaItem(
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
        )
        val next = makeMediaItem(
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
        )
        return ContinueCardState(
            primaryItem = primary,
            nextItem = next,
            isResume = true,
            lastPlayedItem = primary,
        )
    }

    private fun sampleFolderSummary(): FolderSummary {
        val cover = makeMediaItem(
            id = 10L,
            folderId = 1L,
            title = "深潜第一集",
            fileName = "深潜第一集.mp4",
            mediaType = MediaType.VIDEO,
            relativePath = "第 1 季/深潜第一集.mp4",
            parentPath = "第 1 季",
            durationMs = 2_700_000L,
            sizeBytes = 64_000_000L,
        )
        return FolderSummary(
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
            coverItems = listOf(cover),
        )
    }

    private fun sampleHistoryEntries(): List<HistoryEntry> {
        val first = makeMediaItem(
            id = 1L,
            folderId = 1L,
            title = "深潜第一集",
            fileName = "深潜第一集.mp4",
            mediaType = MediaType.VIDEO,
            relativePath = "第 1 季/深潜第一集.mp4",
            parentPath = "第 1 季",
            durationMs = 2_700_000L,
            positionMs = 754_000L,
            lastPlayedAt = 1_700_000_500_000L,
            isFavorite = true,
        )
        val second = makeMediaItem(
            id = 2L,
            folderId = 1L,
            title = "海岸线原声",
            fileName = "海岸线原声.mp3",
            mediaType = MediaType.AUDIO,
            relativePath = "原声带/海岸线原声.mp3",
            parentPath = "原声带",
            durationMs = 245_000L,
            positionMs = 120_000L,
            lastPlayedAt = 1_700_000_400_000L,
        )
        return listOf(
            HistoryEntry(item = first, folderName = "电影收藏"),
            HistoryEntry(item = second, folderName = "电影收藏"),
        )
    }

    private class SolidDarkThumbnailStore(context: android.content.Context) : ThumbnailStore(context) {
        private val bitmap: Bitmap by lazy {
            Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
                eraseColor(Color.rgb(38, 32, 28))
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
