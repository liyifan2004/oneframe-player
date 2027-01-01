/*
[INPUT]: 依赖 Compose UI Test（createComposeRule、语义断言、滚动与点击、onAllNodesWithContentDescription 集合断言）、OneFrameTheme、同包 PlayerSettingsSheetContent/PlayerSettingsState/PlayerSettingsCallbacks/VolumeSheetContent/SleepTimerSheetContent/QueueSheetContent、domain（AppSettings、SleepTimerOption、SpeedApplyScope、RepeatMode）、data.MediaItemEntity/MediaType、InstrumentationRegistry、R.string.player_* 与 settings_* 字符串资源与 JUnit4 断言
[OUTPUT]: 导出 PlayerSheetsTest（播放设置面板倍速范围与保持音高、面板内媒体工具与回调、音量弹层刻度尺标签跳值与软件增益提示/关闭、定时弹层选中与关闭定时、播放队列弹层条目/当前项/循环模式/选择/视频逐帧步进按钮/移除按钮可见性与独立点击回调/撤销移除按钮显示与点击回调、顶栏两行元数据大字为去扩展名文件名且小字为完整相对路径（不重复文件名/目录行）仪器测试；断言文案经 targetContext 从字符串资源读取）
[POS]: androidTest 的播放器弹层交互测试。直接挂载弹层内容组件，验证选项点击回调与状态驱动的界面反馈；断言文本与无障碍描述均从 R.string 动态读取以兼容中英文区域。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppSettings
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.RepeatMode
import com.liyifan.oneframe.domain.SleepTimerOption
import com.liyifan.oneframe.domain.SpeedApplyScope
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class PlayerSheetsTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun player_settings_panel_handles_speed_scope_and_preserve_pitch() {
        val video = queueItem(1L, "测试视频", 60_000L).copy(mediaType = MediaType.VIDEO)
        var selectedScope: SpeedApplyScope? = null
        var preservePitch: Boolean? = null
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                var scope by remember { mutableStateOf(SpeedApplyScope.CURRENT_MEDIA) }
                var pitch by remember { mutableStateOf(true) }
                PlayerSettingsSheetContent(
                    state = PlayerSettingsState(
                        item = video,
                        isVideo = true,
                        currentSpeed = 1f,
                        brightnessValue = 0.5f,
                        resizeIndex = 0,
                        settings = AppSettings(speedScope = scope, speedPreservePitch = pitch),
                        positionMs = { 0L },
                        durationMs = { 60_000L },
                    ),
                    callbacks = PlayerSettingsCallbacks(
                        onSpeedScopeChange = {
                            scope = it
                            selectedScope = it
                        },
                        onPreservePitchChange = {
                            pitch = it
                            preservePitch = it
                        },
                    ),
                )
            }
        }
        composeRule.onNodeWithText(context.getString(R.string.player_settings_title)).assertIsDisplayed()
        val globalScopeLabel = context.getString(R.string.settings_speed_scope_global)
        composeRule.onNode(hasText(globalScopeLabel) and isSelectable()).performScrollTo().performClick()
        assertEquals(SpeedApplyScope.REMEMBER_GLOBALLY, selectedScope)
        composeRule.onNode(hasText(globalScopeLabel) and isSelectable()).assertIsSelected()
        composeRule.onNodeWithContentDescription(context.getString(R.string.player_settings_speed_preserve_pitch))
            .performScrollTo()
            .performClick()
        assertEquals(false, preservePitch)
    }

    @Test
    fun volume_sheet_shows_software_gain_and_closes() {
        val commits = mutableListOf<Float>()
        var dismissed = 0
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                var level by remember { mutableFloatStateOf(1f) }
                VolumeSheetContent(
                    level = level,
                    onLevelChange = { level = it },
                    onCommit = {
                        level = it
                        commits += it
                    },
                    onDismiss = { dismissed++ },
                )
            }
        }
        composeRule.onNodeWithText(context.getString(R.string.player_playback_volume))
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription(context.getString(R.string.player_volume_slider_description))
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("150%").performClick()
        assertEquals(1.5f, commits.last(), 0.001f)
        val softwareGainLabel = context.getString(R.string.player_volume_software_gain)
        composeRule.onNodeWithText(softwareGainLabel).assertIsDisplayed()
        composeRule.onNodeWithText(
            context.getString(R.string.player_volume_gain_format, "1.50"),
        ).assertIsDisplayed()

        composeRule.onNodeWithContentDescription("100%").performClick()
        assertEquals(1f, commits.last(), 0.001f)
        composeRule.onNodeWithText(softwareGainLabel).assertDoesNotExist()

        composeRule.onNodeWithText(context.getString(R.string.player_action_done)).performClick()
        assertEquals(1, dismissed)
    }

    @Test
    fun timer_sheet_uses_ruler_with_clickable_labels_and_end_of_current_switch() {
        var selectedMinutes: Int? = null
        var endOfCurrent: Boolean? = null
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                var minutes by remember { mutableStateOf(0) }
                var endOfCurrentActive by remember { mutableStateOf(false) }
                SleepTimerSheetContent(
                    state = SleepTimerSheetState(
                        activeOption = when {
                            endOfCurrentActive -> SleepTimerOption.END_OF_CURRENT
                            minutes > 0 -> SleepTimerOption.CUSTOM
                            else -> null
                        },
                        activeCustomMinutes = minutes,
                        remainingText = if (minutes > 0) "%02d:00".format(minutes) else null,
                    ),
                    onSelectMinutes = {
                        minutes = it
                        if (it > 0) endOfCurrentActive = false
                        selectedMinutes = it
                    },
                    onEndOfCurrentChange = {
                        endOfCurrentActive = it
                        endOfCurrent = it
                    },
                )
            }
        }
        composeRule.onNodeWithText(context.getString(R.string.player_sleep_timer_title)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.player_timer_status_off)).assertIsDisplayed()

        composeRule.onNodeWithContentDescription(
            context.getString(R.string.player_timer_ruler_value_minutes, 30),
        ).performClick()
        assertEquals(30, selectedMinutes)
        composeRule.onNodeWithText("30:00").assertIsDisplayed()

        composeRule.onNodeWithContentDescription(context.getString(R.string.player_timer_ruler_value_off))
            .performClick()
        assertEquals(0, selectedMinutes)
        composeRule.onNodeWithText(context.getString(R.string.player_timer_status_off)).assertIsDisplayed()

        composeRule.onNodeWithContentDescription(
            context.getString(R.string.player_timer_end_of_current_row_title),
        ).performClick()
        assertEquals(true, endOfCurrent)
        composeRule.onNodeWithText(context.getString(R.string.player_timer_end_of_current_short))
            .assertIsDisplayed()
    }

    @Test
    fun queue_sheet_shows_progress_highlights_current_and_selects_item() {
        val items = listOf(
            queueItem(1L, "第一集", 60_000L),
            queueItem(2L, "第二集", 90_000L),
            queueItem(3L, "第三集", 120_000L),
        )
        var selectedIndex = -1
        var chosenMode: RepeatMode? = null
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                var mode by remember { mutableStateOf(RepeatMode.OFF) }
                QueueSheetContent(
                    items = items,
                    currentMediaId = 2L,
                    repeatMode = mode,
                    onRepeatModeChange = {
                        mode = it
                        chosenMode = it
                    },
                    onSelectIndex = { selectedIndex = it },
                )
            }
        }
        composeRule.onNodeWithText(context.getString(R.string.player_playback_queue))
            .assertIsDisplayed()
        composeRule.onNodeWithText(
            context.resources.getQuantityString(R.plurals.player_queue_subtitle_format, 3, 3),
        ).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.player_queue_now_playing))
            .assertIsDisplayed()
        composeRule.onNodeWithText("01:30").assertIsDisplayed()

        val repeatAllLabel = context.getString(R.string.player_repeat_all)
        val repeatOneLabel = context.getString(R.string.player_repeat_one)
        composeRule.onNode(hasText(repeatAllLabel) and isSelectable()).performClick()
        assertEquals(RepeatMode.ALL, chosenMode)
        composeRule.onNode(hasText(repeatAllLabel) and isSelectable()).assertIsSelected()
        composeRule.onNode(hasText(repeatOneLabel) and isSelectable()).assertIsNotSelected()

        composeRule.onNode(hasText("第二集") and hasClickAction()).performClick()
        assertEquals(1, selectedIndex)
    }

    @Test
    fun player_settings_video_shows_media_tools_and_invokes_callbacks() {
        val video = queueItem(1L, "测试视频", 60_000L).copy(
            uri = "file:///test/1.mp4",
            fileName = "测试视频.mp4",
            mediaType = MediaType.VIDEO,
            relativePath = "测试视频.mp4",
        )
        val directions = mutableListOf<Int>()
        var captured = 0
        var recorded = 0
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                PlayerSettingsSheetContent(
                    state = PlayerSettingsState(
                        item = video,
                        isVideo = true,
                        currentSpeed = 1f,
                        brightnessValue = 0.5f,
                        resizeIndex = 0,
                        positionMs = { 0L },
                        durationMs = { 60_000L },
                    ),
                    callbacks = PlayerSettingsCallbacks(
                        onStepFrame = { directions += it },
                        onCaptureFrame = { captured++ },
                        onToggleScreenRecording = { recorded++ },
                        onSharePlaybackPosition = {},
                    ),
                )
            }
        }
        composeRule.onNodeWithText(context.getString(R.string.player_settings_capture))
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertEquals(1, captured)
        composeRule.onNodeWithText(context.getString(R.string.player_settings_frame_previous))
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.onNodeWithText(context.getString(R.string.player_settings_frame_next))
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertEquals(listOf(-1, 1), directions)
        composeRule.onNodeWithText(context.getString(R.string.player_settings_record))
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertEquals(1, recorded)
        composeRule.onNodeWithContentDescription(context.getString(R.string.player_frame_previous))
            .assertDoesNotExist()
    }

    @Test
    fun player_settings_audio_hides_frame_step_actions() {
        val audio = queueItem(1L, "测试音频", 60_000L)
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                PlayerSettingsSheetContent(
                    state = PlayerSettingsState(
                        item = audio,
                        isVideo = false,
                        currentSpeed = 1f,
                        brightnessValue = 0.5f,
                        resizeIndex = 0,
                        positionMs = { 0L },
                        durationMs = { 60_000L },
                    ),
                    callbacks = PlayerSettingsCallbacks(onStepFrame = {}),
                )
            }
        }
        composeRule.onNodeWithText(context.getString(R.string.player_settings_frame_previous))
            .assertDoesNotExist()
        composeRule.onNodeWithText(context.getString(R.string.player_settings_frame_next))
            .assertDoesNotExist()
    }

    @Test
    fun queue_sheet_ignores_legacy_media_tools_and_ab_controls() {
        val video = queueItem(1L, "测试视频", 60_000L).copy(
            mediaType = MediaType.VIDEO,
            fileName = "测试视频.mp4",
        )
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                QueueSheetContent(
                    items = listOf(video),
                    currentMediaId = 1L,
                    repeatMode = RepeatMode.OFF,
                    onRepeatModeChange = {},
                    onSelectIndex = {},
                    onStepFrame = {},
                    onSetA = {},
                )
            }
        }
        composeRule.onNodeWithText(context.getString(R.string.player_ab_repeat_title))
            .assertDoesNotExist()
        composeRule.onNodeWithText(context.getString(R.string.player_media_info_title))
            .assertDoesNotExist()
        composeRule.onNodeWithText(context.getString(R.string.player_queue_section_mode))
            .assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.player_queue_section_list))
            .assertIsDisplayed()
    }

    @Test
    fun player_settings_ab_repeat_hidden_by_default_and_shown_when_enabled() {
        val video = queueItem(1L, "测试视频", 60_000L).copy(mediaType = MediaType.VIDEO)
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                PlayerSettingsSheetContent(
                    state = PlayerSettingsState(
                        item = video,
                        isVideo = true,
                        currentSpeed = 1f,
                        brightnessValue = 0.5f,
                        resizeIndex = 0,
                        settings = AppSettings(abRepeatEnabled = false),
                        positionMs = { 0L },
                        durationMs = { 60_000L },
                    ),
                )
            }
        }
        composeRule.onNodeWithText(context.getString(R.string.player_ab_repeat_title))
            .assertDoesNotExist()
    }

    @Test
    fun player_settings_ab_repeat_shown_when_enabled() {
        val video = queueItem(1L, "测试视频", 60_000L).copy(mediaType = MediaType.VIDEO)
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                PlayerSettingsSheetContent(
                    state = PlayerSettingsState(
                        item = video,
                        isVideo = true,
                        currentSpeed = 1f,
                        brightnessValue = 0.5f,
                        resizeIndex = 0,
                        settings = AppSettings(abRepeatEnabled = true),
                        positionMs = { 10_000L },
                        durationMs = { 60_000L },
                    ),
                )
            }
        }
        composeRule.onNodeWithText(context.getString(R.string.player_ab_repeat_title))
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun player_settings_global_settings_and_tags_actions_invoke_callbacks() {
        val video = queueItem(1L, "测试视频", 60_000L).copy(mediaType = MediaType.VIDEO)
        var globalClicks = 0
        var tagClicks = 0
        var resizeClicks = 0
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                PlayerSettingsSheetContent(
                    state = PlayerSettingsState(
                        item = video,
                        isVideo = true,
                        currentSpeed = 1f,
                        brightnessValue = 0.5f,
                        resizeIndex = 0,
                        positionMs = { 0L },
                        durationMs = { 60_000L },
                    ),
                    callbacks = PlayerSettingsCallbacks(
                        onSelectResize = { resizeClicks++ },
                        onTagsClick = { tagClicks++ },
                        onOpenGlobalSettings = { globalClicks++ },
                    ),
                )
            }
        }
        composeRule.onNodeWithText(context.getString(R.string.player_settings_resize))
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.player_resize_zoom))
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithText(context.getString(R.string.player_settings_tags))
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.onNodeWithText(context.getString(R.string.player_settings_global))
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertEquals(1, resizeClicks)
        assertEquals(1, tagClicks)
        assertEquals(1, globalClicks)
    }

    @Test
    fun queue_sheet_current_remove_button_is_disabled_and_non_current_invokes_index_without_selecting_row() {
        val items = listOf(
            queueItem(1L, "第一集", 60_000L),
            queueItem(2L, "第二集", 90_000L),
            queueItem(3L, "第三集", 120_000L),
        )
        val removed = mutableListOf<Int>()
        var selectedIndex = -1
        val removeFirst = context.getString(R.string.player_queue_remove_named_format, "第一集")
        val removeCurrent = context.getString(R.string.player_queue_remove_named_format, "第二集")
        val removeThird = context.getString(R.string.player_queue_remove_named_format, "第三集")
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                QueueSheetContent(
                    items = items,
                    currentMediaId = 2L,
                    repeatMode = RepeatMode.OFF,
                    onRepeatModeChange = {},
                    onSelectIndex = { selectedIndex = it },
                    onRemoveIndex = { removed += it },
                )
            }
        }
        composeRule.onNodeWithContentDescription(removeFirst).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(removeCurrent)
            .assertIsDisplayed()
            .assertIsNotEnabled()
        composeRule.onNodeWithContentDescription(removeThird).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(removeFirst).performClick()
        composeRule.onNodeWithContentDescription(removeCurrent).performClick()
        assertEquals(listOf(0), removed)
        assertEquals(-1, selectedIndex)
    }

    @Test
    fun queue_sheet_shows_undo_remove_action_when_available() {
        val items = listOf(
            queueItem(1L, "第一集", 60_000L),
            queueItem(2L, "第二集", 90_000L),
        )
        var undoCount = 0
        val undoLabel = context.getString(R.string.player_queue_undo_remove_format, "第一集")
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                QueueSheetContent(
                    items = items,
                    currentMediaId = 2L,
                    repeatMode = RepeatMode.OFF,
                    onRepeatModeChange = {},
                    onSelectIndex = {},
                    canUndoRemove = true,
                    undoRemoveTitle = "第一集",
                    onUndoRemove = { undoCount++ },
                )
            }
        }
        composeRule.onNode(hasText(undoLabel) and hasClickAction())
            .assertIsDisplayed()
            .performClick()
        assertEquals(1, undoCount)
    }

    @Test
    fun queue_sheet_hides_undo_remove_action_by_default() {
        val items = listOf(
            queueItem(1L, "第一集", 60_000L),
            queueItem(2L, "第二集", 90_000L),
        )
        val undoLabel = context.getString(R.string.player_queue_undo_remove)
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                QueueSheetContent(
                    items = items,
                    currentMediaId = 2L,
                    repeatMode = RepeatMode.OFF,
                    onRepeatModeChange = {},
                    onSelectIndex = {},
                )
            }
        }
        composeRule.onNodeWithContentDescription(undoLabel).assertDoesNotExist()
    }

    @Test
    fun queue_sheet_single_item_hides_remove_button() {
        val item = queueItem(1L, "唯一一项", 60_000L)
        val removeLabel = context.getString(R.string.player_queue_remove_named_format, "唯一一项")
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                QueueSheetContent(
                    items = listOf(item),
                    currentMediaId = 1L,
                    repeatMode = RepeatMode.OFF,
                    onRepeatModeChange = {},
                    onSelectIndex = {},
                )
            }
        }
        composeRule.onAllNodesWithContentDescription(removeLabel).assertCountEquals(0)
    }

    @Test
    fun top_bar_shows_title_and_full_relative_path() {
        val video = MediaItemEntity(
            id = 9L,
            folderId = 1L,
            uri = "file:///test/anime/s01/01.mp4",
            title = "第 1 集",
            fileName = "01.mp4",
            mediaType = MediaType.VIDEO,
            durationMs = 60_000L,
            sizeBytes = 1024L,
            relativePath = "动画/第一季/01.mp4",
            parentPath = "动画/第一季",
            addedAt = 0L,
        )
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                TopBarOverlay(
                    item = video,
                    folderName = "电影收藏",
                    withScrim = false,
                    showTitle = true,
                    onBack = {},
                    showSettingsButton = true,
                )
            }
        }
        composeRule.onNodeWithText("01").assertIsDisplayed()
        composeRule.onNodeWithText("电影收藏/动画/第一季/01.mp4").assertIsDisplayed()
        composeRule.onNodeWithText("动画/第一季/01.mp4").assertDoesNotExist()
        composeRule.onNodeWithText("第 1 集").assertDoesNotExist()
        composeRule.onNodeWithText("01.mp4").assertDoesNotExist()
        composeRule.onNodeWithText("动画/第一季").assertDoesNotExist()
    }

    @Test
    fun top_bar_landscape_offers_exit_fullscreen_action() {
        val video = MediaItemEntity(
            id = 10L,
            folderId = 1L,
            uri = "file:///test/1.mp4",
            title = "测试视频",
            fileName = "1.mp4",
            mediaType = MediaType.VIDEO,
            durationMs = 60_000L,
            sizeBytes = 1024L,
            relativePath = "1.mp4",
            parentPath = "",
            addedAt = 0L,
        )
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                TopBarOverlay(
                    item = video,
                    folderName = "示例文件夹",
                    withScrim = false,
                    showTitle = true,
                    onBack = {},
                    showFullscreenButton = true,
                    showSettingsButton = true,
                    isLandscape = true,
                )
            }
        }
        composeRule.onNodeWithContentDescription(context.getString(R.string.player_exit_fullscreen))
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription(context.getString(R.string.player_player_settings))
            .assertIsDisplayed()
        composeRule.onNodeWithText("1").assertIsDisplayed()
        composeRule.onNodeWithText("示例文件夹/1.mp4").assertIsDisplayed()
    }

    private fun queueItem(id: Long, title: String, durationMs: Long): MediaItemEntity = MediaItemEntity(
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
}
