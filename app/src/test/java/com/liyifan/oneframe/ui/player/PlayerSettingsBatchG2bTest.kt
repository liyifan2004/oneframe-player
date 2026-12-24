/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Application、androidx.test.core.app.ApplicationProvider、Compose runtime（getValue/mutableStateOf/remember/setValue）、Compose UI Test（createComposeRule、onNodeWithContentDescription、onNodeWithText、onAllNodesWithText、performClick、performScrollTo、assertExists、assertIsDisplayed）、OneFrameTheme、AppAppearance、domain（AppSettings、MediaType）、testing（DebugVariantComposeUiRule、KotlinSourceScanner、makeMediaItem）、同包 PlayerSettingsSheetContent/PlayerSettingsState/PlayerSettingsCallbacks/PlayerCenterControls 与 R.string.player_*、testing.DebugVariantComposeUiRule
[OUTPUT]: 导出 PlayerSettingsBatchG2bTest（F-07 音轨字幕入口在播放设置且底栏无字幕图标、F-09 快退/快进步长设置与中心控制按钮显示及行为一致、F-11 常驻标题与进度条开关在播放设置且软件设置不重复，4 个用例）
[POS]: test/ui/player 的 G2b 批量反馈回归测试。以真实 Compose 渲染验证播放设置面板与中心控制组交互，并以源码门禁锁定双击与按钮共源步长与常驻开关接线。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppSettings
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.testing.makeMediaItem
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
import java.io.File

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "zh-rCN-w411dp-h891dp-xhdpi")
class PlayerSettingsBatchG2bTest {
    private val composeRule = createComposeRule()

    private val context
        get() = ApplicationProvider.getApplicationContext<Application>()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun rawSource(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .readText(Charsets.UTF_8)

    private fun codeOf(path: String): String = KotlinSourceScanner.maskNonCode(rawSource(path))

    private fun sampleState(settings: AppSettings) = PlayerSettingsState(
        item = makeMediaItem(id = 1L, title = "测试视频", mediaType = MediaType.VIDEO),
        isVideo = true,
        currentSpeed = 1f,
        brightnessValue = 0.5f,
        resizeIndex = 0,
        settings = settings,
        positionMs = { 0L },
        durationMs = { 60_000L },
    )

    @Test
    fun tracks_entry_lives_in_player_settings_panel() {
        var tracksClicks = 0
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                Box(modifier = Modifier.fillMaxSize()) {
                    PlayerSettingsSheetContent(
                        state = sampleState(AppSettings()),
                        callbacks = PlayerSettingsCallbacks(onTracksClick = { tracksClicks++ }),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(context.getString(R.string.player_tracks_and_subtitles))
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.player_settings_tracks_entry_title))
            .performScrollTo()
            .performClick()
        assertEquals(1, tracksClicks)

        val controls = codeOf("ui/player/PlayerControls.kt")
        assertFalse("底栏不得保留字幕/音轨图标", rawSource("ui/player/PlayerControls.kt").contains("AppIcons.Subtitles"))
        assertFalse("底栏不得保留音轨点击回调", controls.contains("onTracksClick"))
        val actions = rawSource("ui/player/PlayerScreenActions.kt")
        assertTrue(
            "音轨字幕入口从播放设置打开时先关旧弹层再开音轨字幕弹层",
            actions.contains("ui.activeSheet == PlayerSheet.SETTINGS") &&
                actions.contains("ui.switchSheetAfterCurrentCloses(PlayerSheet.TRACKS)"),
        )
    }

    @Test
    fun player_settings_panel_exposes_both_seek_steps_and_persistent_switches() {
        var backwardSelected: Long? = null
        var forwardSelected: Long? = null
        var titleToggle: Boolean? = null
        var progressToggle: Boolean? = null
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                Box(modifier = Modifier.fillMaxSize()) {
                    var settings by remember {
                        mutableStateOf(AppSettings(seekBackwardStepMs = 5_000L, seekForwardStepMs = 10_000L))
                    }
                    PlayerSettingsSheetContent(
                        state = sampleState(settings),
                        callbacks = PlayerSettingsCallbacks(
                            onSeekBackwardStepSelect = { step ->
                                backwardSelected = step
                                settings = settings.copy(seekBackwardStepMs = step)
                            },
                            onSeekForwardStepSelect = { step ->
                                forwardSelected = step
                                settings = settings.copy(seekForwardStepMs = step)
                            },
                            onPersistentTitleChange = { checked ->
                                titleToggle = checked
                                settings = settings.copy(persistentPlayerTitle = checked)
                            },
                            onPersistentProgressChange = { checked ->
                                progressToggle = checked
                                settings = settings.copy(persistentPlayerProgress = checked)
                            },
                        ),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        // 快退步长行先于快进步长行：3 秒位于快退行、15 秒位于快进行。
        composeRule.onAllNodesWithText(context.getString(R.string.settings_seconds_format, 3))[0]
            .performScrollTo()
            .performClick()
        assertEquals(3_000L, backwardSelected)
        composeRule.onAllNodesWithText(context.getString(R.string.settings_seconds_format, 15))[1]
            .performScrollTo()
            .performClick()
        assertEquals(15_000L, forwardSelected)

        composeRule.onNodeWithContentDescription(
            context.getString(R.string.player_settings_persistent_title_title),
        ).performScrollTo().performClick()
        assertEquals(false, titleToggle)
        composeRule.onNodeWithContentDescription(
            context.getString(R.string.player_settings_persistent_progress_title),
        ).performScrollTo().performClick()
        assertEquals(false, progressToggle)
    }

    @Test
    fun center_controls_show_and_apply_configured_steps() {
        val rewindCalls = mutableListOf<Long>()
        val forwardCalls = mutableListOf<Long>()
        var rewindStep by mutableStateOf(5_000L)
        var forwardStep by mutableStateOf(10_000L)
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                PlayerCenterControls(
                    isPlaying = true,
                    hasPrevious = true,
                    hasNext = true,
                    rewindStepMs = rewindStep,
                    forwardStepMs = forwardStep,
                    onPrevious = {},
                    onRewind = { rewindCalls += rewindStep },
                    onTogglePlayPause = {},
                    onForward = { forwardCalls += forwardStep },
                    onNext = {},
                    controlBackground = androidx.compose.ui.graphics.Color.Transparent,
                    transparentBackground = true,
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(context.getString(R.string.player_seek_step_seconds, 5)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.player_seek_step_seconds, 10)).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(context.getString(R.string.player_rewind_seconds, 5))
            .assertExists()
            .performClick()
        composeRule.onNodeWithContentDescription(context.getString(R.string.player_forward_seconds, 10))
            .assertExists()
            .performClick()
        assertEquals(listOf(5_000L), rewindCalls)
        assertEquals(listOf(10_000L), forwardCalls)

        composeRule.runOnUiThread {
            rewindStep = 3_000L
            forwardStep = 15_000L
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(context.getString(R.string.player_seek_step_seconds, 3)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.player_seek_step_seconds, 15)).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(context.getString(R.string.player_rewind_seconds, 3))
            .assertExists()
            .performClick()
        composeRule.onNodeWithContentDescription(context.getString(R.string.player_forward_seconds, 15))
            .assertExists()
            .performClick()
        assertEquals(listOf(5_000L, 3_000L), rewindCalls)
        assertEquals(listOf(10_000L, 15_000L), forwardCalls)
    }

    @Test
    fun double_tap_and_buttons_share_same_configured_steps() {
        val screen = rawSource("ui/player/PlayerScreen.kt")
        assertTrue(
            "播放页从设置读取快退与快进两个步长并传给布局",
            screen.contains("val rewindStepMs = settings.seekBackwardStepMs") &&
                screen.contains("val forwardStepMs = settings.seekForwardStepMs") &&
                screen.contains("rewindStepMs = rewindStepMs") &&
                screen.contains("forwardStepMs = forwardStepMs"),
        )
        val layout = rawSource("ui/player/PlayerScreenLayout.kt")
        val layoutReusesSteps = listOf(
            "PlayerGestureHost(",
            "PlayerCenterControls(",
            "onRewind = { actions.seekTo(player.currentPosition - rewindStepMs, -rewindStepMs) }",
            "onForward = { actions.seekTo(player.currentPosition + forwardStepMs, forwardStepMs) }",
            "playerCenterControlsContent(",
            "rewindStepMs = rewindStepMs",
            "forwardStepMs = forwardStepMs",
        ).all(layout::contains)
        assertTrue(
            "布局把同一组快退/快进步长同时传给手势宿主与中心控制组",
            layoutReusesSteps,
        )
        val gestureHost = rawSource("ui/player/PlayerGestureHost.kt")
        assertTrue(
            "双击手势直接使用设置里的快退与快进步长",
            gestureHost.contains("doubleTapForwardStepMs = forwardStepMs") &&
                gestureHost.contains("doubleTapBackwardStepMs = rewindStepMs") &&
                !gestureHost.contains("PlayerGestureTuning.DEFAULT_DOUBLE_TAP_BACKWARD_STEP_MS"),
        )
        val controlLayers = rawSource("ui/player/PlayerScreenControlLayers.kt")
        assertTrue(
            "中心控制组按钮跳转和显示使用同一快退/快进步长参数",
            controlLayers.contains("PlayerCenterControls(") &&
                controlLayers.contains("player.currentPosition - rewindStepMs, -rewindStepMs") &&
                controlLayers.contains("player.currentPosition + forwardStepMs, forwardStepMs"),
        )
        val binding = rawSource("ui/player/PlayerSheetsBinding.kt")
        assertTrue(
            "播放设置面板绑定快退与快进步长回调",
            binding.contains("onSeekBackwardStepSelect = settingsRepository::setSeekBackwardStepMs") &&
                binding.contains("onSeekForwardStepSelect = settingsRepository::setSeekForwardStepMs"),
        )
    }

    @Test
    fun persistent_switches_drive_chrome_and_are_not_duplicated_in_software_settings() {
        val screen = rawSource("ui/player/PlayerScreen.kt")
        val layout = rawSource("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "常驻标题与常驻进度条分别由设置中的开关控制布局",
            screen.contains("persistentTitle = settings.persistentPlayerTitle") &&
                screen.contains("persistentProgress = settings.persistentPlayerProgress") &&
                layout.contains("LocalPlayerPersistentTitle provides (isVideo && persistentTitle)") &&
                layout.contains("val persistentBottomChrome = isVideo && persistentProgress && chromeAvailable"),
        )
        val playbackSettingsPage = rawSource("ui/settings/SettingsPlaybackPage.kt")
        assertFalse(
            "软件设置播放页不再保留常驻显示开关",
            playbackSettingsPage.contains("persistentPlayer") ||
                playbackSettingsPage.contains("persistent_chrome") ||
                playbackSettingsPage.contains("onPersistentPlayer"),
        )
        val binding = rawSource("ui/player/PlayerSheetsBinding.kt")
        assertTrue(
            "播放设置面板绑定音轨入口与两个常驻开关回调",
            binding.contains("onTracksClick = actions.openTracksSheet") &&
                binding.contains("onPersistentTitleChange = settingsRepository::setPersistentPlayerTitle") &&
                binding.contains("onPersistentProgressChange = settingsRepository::setPersistentPlayerProgress"),
        )
    }
}
