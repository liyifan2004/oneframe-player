/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/settings 下 SettingsPlaybackPage.kt、SettingsGesturesPage.kt、SettingsLibraryPage.kt、SettingsThemeSection.kt、SettingsOverviewContent.kt、SettingsComponents.kt 与 ui/player 下 PlayerSettingsSpeedSection.kt、PlayerSettingsGestureSection.kt 及 strings_settings 中英资源
[OUTPUT]: 导出 SettingsRound20GateTest（软件设置不再重复倍速范围/双击步长/手势开关/长按倍速而由播放设置面板承载的源码门禁、字幕概览含标签摘要与中英资源门禁、单向系统设置跳转 suppressPause=false 且结果型选择器保持抑制暂停门禁，共 3 个用例）
[POS]: test/ui/settings 的第二十轮验收回归门禁。锁定设置页分段芯片等宽与自适应列数、字幕摘要信息量与本地化、系统设置单向跳转不抑制后台暂停。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SettingsRound20GateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun rawSource(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .readText(Charsets.UTF_8)

    private fun codeOf(path: String): String = KotlinSourceScanner.maskNonCode(rawSource(path))

    private fun resource(relativePath: String): String {
        val candidates = listOf(
            File(workingDir, "src/main/res/$relativePath"),
            File(workingDir, "app/src/main/res/$relativePath"),
        )
        return candidates.first { it.isFile }.readText(Charsets.UTF_8)
    }

    private fun stringValue(xml: String, name: String): String = Regex("""<string name="$name">([^<]*)</string>""").find(xml)?.groupValues?.get(1).orEmpty()

    @Test
    fun playback_settings_are_not_duplicated_in_software_settings() {
        val playbackPage = rawSource("ui/settings/SettingsPlaybackPage.kt")
        val gesturesPage = rawSource("ui/settings/SettingsGesturesPage.kt")
        val libraryPage = rawSource("ui/settings/SettingsLibraryPage.kt")
        val components = rawSource("ui/settings/SettingsComponents.kt")
        assertFalse(
            "软件设置播放页不再包含倍速生效范围卡片",
            playbackPage.contains("speed-scope-card") ||
                playbackPage.contains("settings_speed_scope_title") ||
                playbackPage.contains("onSpeedScopeSelect"),
        )
        assertFalse(
            "软件设置手势页不再包含双击步长与手势开关，仅保留触觉反馈",
            gesturesPage.contains("doubleTapStepColumns") ||
                gesturesPage.contains("settings_double_tap_title") ||
                gesturesPage.contains("onGestureHorizontalSeekChange") ||
                !gesturesPage.contains("PlayerGestureSettingsSection(") ||
                !gesturesPage.contains("onHapticsEnabledChange"),
        )
        assertFalse(
            "软件设置媒体库页不再包含长按倍速档位",
            libraryPage.contains("LongPressInfoRow") ||
                libraryPage.contains("settings_long_press_speed_title"),
        )
        assertFalse(
            "SettingsComponents 不再保留长按倍速行与双击步长列数规则",
            components.contains("LongPressInfoRow") || components.contains("doubleTapStepColumns"),
        )
        val themeSection = rawSource("ui/settings/SettingsThemeSection.kt")
        assertTrue(
            "外观三段选择继续以 Row + weight(1f) 等宽呈现且不依赖 expand 参数",
            !themeSection.contains("expand =") &&
                themeSection.contains(".weight(1f)") &&
                themeSection.contains("Row("),
        )
    }

    @Test
    fun player_settings_panel_carries_migrated_playback_controls() {
        val speedSection = rawSource("ui/player/PlayerSettingsSpeedSection.kt")
        assertTrue(
            "播放设置速度分区承载倍速滑杆、倍速生效范围分段与保持音高开关",
            speedSection.contains("PlayerSettingsSegmentedRow(") &&
                speedSection.contains("R.string.settings_speed_scope_title") &&
                speedSection.contains("SpeedApplyScope.CURRENT_MEDIA") &&
                speedSection.contains("SpeedApplyScope.REMEMBER_GLOBALLY"),
        )
        assertTrue(
            "速度分区保留保持音高开关",
            speedSection.contains("PlayerSettingsSwitchRow(") &&
                speedSection.contains("R.string.player_settings_speed_preserve_pitch"),
        )
        val gestureSection = rawSource("ui/player/PlayerSettingsGestureSection.kt")
        assertTrue(
            "播放设置手势分区承载手势开关、长按倍速档位、快退与快进步长两个分段行与旋转过渡分段",
            gestureSection.contains("R.string.player_settings_gesture_step_seek_title") &&
                gestureSection.contains("SettingsCodec.LONG_PRESS_SPEED_OPTIONS") &&
                gestureSection.contains("SettingsCodec.SEEK_STEPS_MS") &&
                gestureSection.contains("R.string.player_settings_rewind_step_title") &&
                gestureSection.contains("R.string.player_settings_forward_step_title") &&
                gestureSection.contains("settings.seekBackwardStepMs") &&
                gestureSection.contains("settings.seekForwardStepMs"),
        )
    }

    @Test
    fun player_settings_panel_carries_tracks_entry_and_persistent_progress_switch() {
        val settingsPanel = rawSource("ui/player/PlayerSettingsSheet.kt")
        val playbackPage = rawSource("ui/settings/SettingsPlaybackPage.kt")
        assertTrue(
            "播放设置面板提供音轨与字幕入口与常驻进度条开关，常驻标题开关已移除",
            settingsPanel.contains("PlayerTracksSection(") &&
                settingsPanel.contains("R.string.player_tracks_and_subtitles") &&
                settingsPanel.contains("PlayerPersistentProgressSection(") &&
                !settingsPanel.contains("callbacks.onPersistentTitleChange") &&
                settingsPanel.contains("callbacks.onPersistentProgressChange") &&
                !settingsPanel.contains("state.settings.persistentPlayerTitle") &&
                settingsPanel.contains("state.settings.persistentPlayerProgress") &&
                !settingsPanel.contains("player_settings_persistent_title_title"),
        )
        assertFalse(
            "软件设置播放页不再承载常驻显示开关（不允许两处各留一份）",
            playbackPage.contains("persistentPlayerTitle") ||
                playbackPage.contains("persistentPlayerProgress") ||
                playbackPage.contains("onPersistentPlayerChromeChange"),
        )
    }

    @Test
    fun subtitle_overview_summary_uses_labeled_localized_style_parts() {
        val zh = resource("values/strings_settings.xml")
        val en = resource("values-en/strings_settings.xml")
        assertEquals("大小%1\$s · 位置%2\$s", stringValue(zh, "settings_summary_subtitles_format"))
        assertEquals("Size %1\$s · Position %2\$s", stringValue(en, "settings_summary_subtitles_format"))
        assertEquals("无背景", stringValue(zh, "settings_subtitle_background_none_summary"))
        assertEquals("描边", stringValue(zh, "settings_subtitle_background_outline_summary"))
        assertEquals("半透明", stringValue(zh, "settings_subtitle_background_semi_summary"))
        assertEquals("实底", stringValue(zh, "settings_subtitle_background_solid_summary"))
        assertEquals("None", stringValue(en, "settings_subtitle_background_none_summary"))
        assertEquals("Outline", stringValue(en, "settings_subtitle_background_outline_summary"))
        assertEquals("Translucent", stringValue(en, "settings_subtitle_background_semi_summary"))
        assertEquals("Solid", stringValue(en, "settings_subtitle_background_solid_summary"))
        listOf(
            "settings_subtitle_background_none_summary",
            "settings_subtitle_background_outline_summary",
            "settings_subtitle_background_semi_summary",
            "settings_subtitle_background_solid_summary",
        ).forEach { name ->
            assertTrue("中文字符串缺少 $name", zh.contains("name=\"$name\""))
            assertTrue("英文字符串缺少 $name", en.contains("name=\"$name\""))
        }
        val overviewContent = rawSource("ui/settings/SettingsOverviewContent.kt")
        val summaryStart = overviewContent.indexOf("private fun overviewSummaries(")
        val summaryEnd = overviewContent.indexOf("@Composable", summaryStart + 1)
        assertTrue("找不到字幕摘要实现块", summaryStart >= 0 && summaryEnd > summaryStart)
        val summaryBlock = overviewContent.substring(summaryStart, summaryEnd)
        assertTrue(
            "字幕摘要按 SubtitleStylePolicy 解析字号与位置并拼装带标签的中英资源模板",
            summaryBlock.contains("SubtitleStylePolicy.parseSize(settings.subtitleSize.storageKey)") &&
                summaryBlock.contains("SubtitleStylePolicy.parsePosition(settings.subtitlePosition.storageKey)") &&
                summaryBlock.contains("R.string.settings_summary_subtitles_format") &&
                summaryBlock.contains("subtitleSizeLabelRes(subtitleSize)") &&
                summaryBlock.contains("subtitlePositionLabelRes(subtitlePosition)") &&
                !summaryBlock.contains("subtitleBackgroundSummaryRes(") &&
                !summaryBlock.contains("settings_category_summary_format") &&
                !summaryBlock.contains("，标准"),
        )
        val mappings = rawSource("ui/settings/SettingsLabelMappings.kt")
        assertTrue(
            "subtitleBackgroundSummaryRes 覆盖四档字幕背景并映射到摘要专用资源",
            mappings.contains("internal fun subtitleBackgroundSummaryRes(background: SubtitleBackground): Int = when (background)") &&
                mappings.contains("SubtitleBackground.NONE -> R.string.settings_subtitle_background_none_summary") &&
                mappings.contains("SubtitleBackground.OUTLINE -> R.string.settings_subtitle_background_outline_summary") &&
                mappings.contains("SubtitleBackground.SEMI -> R.string.settings_subtitle_background_semi_summary") &&
                mappings.contains("SubtitleBackground.SOLID -> R.string.settings_subtitle_background_solid_summary"),
        )
    }

    @Test
    fun one_way_system_settings_launches_do_not_suppress_background_pause() {
        val screen = rawSource("ui/settings/SettingsScreen.kt")
        val openStart = screen.indexOf("val openNotificationSettings: () -> Unit = {")
        val openEnd = screen.indexOf("SettingsScreen(", openStart)
        assertTrue("找不到通知设置打开处理块", openStart >= 0 && openEnd > openStart)
        val openBlock = screen.substring(openStart, openEnd)
        assertEquals(
            "通知设置主入口与应用详情设置回退均为单向启动，必须传 suppressPause = false",
            2,
            Regex("""launchAppInitiatedExternalActivity\(suppressPause = false\) \{""").findAll(openBlock).count(),
        )
        assertTrue(
            "通知设置跳转保留 markAppInitiatedExternalIntent 与双回退失败清理抑制标记",
            openBlock.contains("markAppInitiatedExternalIntent(") &&
                openBlock.contains("ACTION_APP_NOTIFICATION_SETTINGS") &&
                openBlock.contains("ACTION_APPLICATION_DETAILS_SETTINGS") &&
                openBlock.contains("PipModeState.clearAppInitiatedActivityLaunch()"),
        )
        assertFalse(
            "通知设置跳转不得再使用默认 suppressPause = true 重载",
            Regex("""launchAppInitiatedExternalActivity\s*\{""").containsMatchIn(openBlock),
        )

        val missing = rawSource("ui/settings/SettingsMissingMediaSection.kt")
        val missingOpenStart = missing.indexOf("val onOpenSettings")
        val missingOpenEnd = missing.indexOf("LifecycleResumeEffect", missingOpenStart)
        assertTrue("找不到失效媒体打开设置块", missingOpenStart >= 0 && missingOpenEnd > missingOpenStart)
        val missingOpenBlock = missing.substring(missingOpenStart, missingOpenEnd)
        assertTrue(
            "失效媒体打开应用详情设置为单向启动，必须经 suppressPause = false 守卫并保留失败复位",
            missingOpenBlock.contains("markAppInitiatedExternalIntent(") &&
                missingOpenBlock.contains("launchAppInitiatedExternalActivity(suppressPause = false) {") &&
                missingOpenBlock.contains("context.startActivity(intent)") &&
                missingOpenBlock.contains("if (!launched)") &&
                !Regex("""launchAppInitiatedExternalActivity\s*\{""").containsMatchIn(missingOpenBlock),
        )

        val backupCode = codeOf("ui/settings/SettingsBackupSection.kt")
        val backupRaw = rawSource("ui/settings/SettingsBackupSection.kt")
        assertTrue(
            "备份文件选择器等结果型启动保持默认守卫（抑制短窗口后台暂停）",
            !backupRaw.contains("suppressPause = false") &&
                Regex("""launchAppInitiatedExternalActivity\s*\{""").findAll(backupCode).count() >= 4,
        )
    }
}
