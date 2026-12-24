/*
[INPUT]: 依赖 JUnit 4；依赖主源码 domain.AppSettings、AppSettingsBackup、AppLanguage、AppAppearance、AppAppearancePolicy、AppThemeMode、AppAccentId、SpeedApplyScope、RotationTransition、SubtitleSize、SubtitlePosition、SubtitleBackground、SubtitleTextColor、PlayerOrientationOption、EqualizerPreset、FontScalePolicy、VolumeGainPolicy、SettingsCodec、AudioEqualizerPolicy
[OUTPUT]: 导出 AppSettingsDefaultsTest（AppSettings() 全部字段默认值断言、默认对象备份编码可解码 round-trip、默认值常量一致性与 resetToDefaults 目标状态校验）
[POS]: domain 层设置默认值的纯 JVM 单元测试，锁定恢复默认设置后的目标状态：外观默认 LIGHT + AMBER、字体 1.0、播放手势三个开关开启、逐秒位移开关开启、旋转过渡 SMOOTH、倍速保持音高开启、临时倍速引导计数 0、触觉反馈开启、播完自动下一集开启、快退 5 秒快进 10 秒、常驻标题与常驻进度条开启、屏幕方向 AUTO、应用语言 SYSTEM、应用图标 BLACK_FRAME、字幕位置 STANDARD、均衡器关闭等。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSettingsDefaultsTest {
    @Test
    fun app_settings_defaults_match_expected_reset_target_state() {
        val defaults = AppSettings()
        assertEquals(AppAppearance(AppThemeMode.LIGHT, AppAccentId.AMBER), defaults.appearance)
        assertEquals(AppAppearance(AppThemeMode.LIGHT, AppAccentId.AMBER), AppAppearancePolicy.DEFAULT_APPEARANCE)
        assertEquals(SpeedApplyScope.REMEMBER_GLOBALLY, defaults.speedScope)
        assertEquals(1f, defaults.rememberedSpeed, 0f)
        assertEquals(10_000L, defaults.seekForwardStepMs)
        assertEquals(5_000L, defaults.seekBackwardStepMs)
        assertTrue(defaults.gestureHorizontalSeekEnabled)
        assertTrue(defaults.gestureDoubleTapSeekEnabled)
        assertTrue(defaults.gestureLongPressSpeedEnabled)
        assertTrue(defaults.gestureStepSeekEnabled)
        assertEquals(RotationTransition.SMOOTH, defaults.rotationTransition)
        assertTrue(defaults.speedPreservePitch)
        assertEquals(0, defaults.speedGestureGuideCount)
        assertTrue(defaults.hapticsEnabled)
        assertTrue(defaults.keepScreenOnVideo)
        assertTrue(defaults.backgroundPlayback)
        assertEquals(2f, defaults.longPressSpeed, 0f)
        assertEquals(1f, defaults.appVolumeLevel, 0f)
        assertEquals("", defaults.preferredAudioLanguage)
        assertEquals("", defaults.preferredSubtitleLanguage)
        assertEquals(0, defaults.resumeRewindSeconds)
        assertFalse(defaults.offlineMode)
        assertFalse(defaults.incognitoPlayback)
        assertFalse(defaults.autoPipEnabled)
        assertTrue(defaults.autoPlayNext)
        assertTrue(defaults.persistentPlayerTitle)
        assertTrue(defaults.persistentPlayerProgress)
        assertFalse(defaults.abRepeatEnabled)
        assertEquals(AppIconStyle.BLACK_FRAME, defaults.appIconStyle)
        assertEquals(SubtitleSize.STANDARD, defaults.subtitleSize)
        assertEquals(SubtitlePosition.STANDARD, defaults.subtitlePosition)
        assertEquals(SubtitleBackground.SEMI, defaults.subtitleBackground)
        assertEquals(SubtitleTextColor.WHITE, defaults.subtitleTextColor)
        assertEquals(1f, defaults.fontScale, 0f)
        assertFalse(defaults.equalizerEnabled)
        assertEquals(EqualizerPreset.FLAT, defaults.equalizerPreset)
        assertEquals(listOf(0, 0, 0, 0, 0), defaults.equalizerBandValues)
        assertEquals(PlayerOrientationOption.AUTO, defaults.playerOrientation)
        assertEquals(AppLanguage.SYSTEM, defaults.appLanguage)
    }

    @Test
    fun default_settings_round_trip_through_backup_codec() {
        val defaults = AppSettings()
        val encoded = AppSettingsBackup.encode(defaults)
        val decoded = when (val result = AppSettingsBackup.decode(encoded)) {
            is AppSettingsBackup.DecodeResult.Success -> result.settings
            is AppSettingsBackup.DecodeResult.Failure -> throw AssertionError("解码失败：${result.message}")
        }
        assertEquals(defaults, decoded)
        assertTrue(encoded.contains("\"themeMode\":\"light\""))
        assertTrue(encoded.contains("\"accent\":\"amber\""))
        assertTrue(encoded.contains("\"fontScale\":1.0"))
        assertTrue(encoded.contains("\"playerOrientation\":\"auto\""))
        assertTrue(encoded.contains("\"equalizerEnabled\":false"))
        assertTrue(encoded.contains("\"autoPlayNext\":true"))
        assertTrue(encoded.contains("\"abRepeatEnabled\":false"))
        assertTrue(encoded.contains("\"appIconStyle\":\"black_frame\""))
        assertTrue(encoded.contains("\"hapticsEnabled\":true"))
        assertTrue(encoded.contains("\"gestureStepSeekEnabled\":true"))
        assertTrue(encoded.contains("\"rotationTransition\":\"smooth\""))
        assertTrue(encoded.contains("\"speedPreservePitch\":true"))
        assertTrue(encoded.contains("\"speedGestureGuideCount\":0"))
        assertTrue(encoded.contains("\"subtitleTextColor\":\"white\""))
        assertTrue(encoded.contains("\"subtitlePosition\":\"standard\""))
        assertTrue(encoded.contains("\"appLanguage\":\"system\""))
    }

    @Test
    fun cleared_preferences_parse_back_to_default_settings() {
        assertEquals(AppThemeMode.LIGHT, AppAppearancePolicy.parseMode(null))
        assertEquals(AppAccentId.AMBER, AppAppearancePolicy.parseAccent(null))
        assertEquals(
            AppAppearance(AppThemeMode.LIGHT, AppAccentId.AMBER),
            AppAppearancePolicy.migrateLegacy(null, followSystemTheme = false),
        )
        assertEquals(FontScalePolicy.DEFAULT_SCALE, SettingsCodec.parseFontScale(null), 0f)
        assertEquals(PlayerOrientationOption.AUTO, SettingsCodec.parsePlayerOrientationKey(null))
        assertEquals(EqualizerPreset.FLAT, SettingsCodec.parseEqualizerPresetKey(null))
        assertEquals(SubtitleTextColor.WHITE, SettingsCodec.parseSubtitleTextColor(null))
        assertEquals(SubtitlePosition.STANDARD, SettingsCodec.parseSubtitlePosition(null))
        assertEquals(
            AudioEqualizerPolicy.resetCustom(),
            SettingsCodec.parseEqualizerBandValues(null),
        )
        assertTrue(SettingsCodec.parseGestureHorizontalSeekEnabled(null))
        assertTrue(SettingsCodec.parseGestureDoubleTapSeekEnabled(null))
        assertTrue(SettingsCodec.parseGestureLongPressSpeedEnabled(null))
        assertTrue(SettingsCodec.parseGestureStepSeekEnabled(null))
        assertEquals(RotationTransition.SMOOTH, SettingsCodec.parseRotationTransitionKey(null))
        assertTrue(SettingsCodec.parseSpeedPreservePitch(null))
        assertEquals(0, SettingsCodec.parseSpeedGestureGuideCount(null))
        assertTrue(SettingsCodec.parseAutoPlayNext(null))
        assertTrue(SettingsCodec.parsePersistentPlayerTitle(null))
        assertFalse(SettingsCodec.parseAbRepeatEnabled(null))
        assertEquals(AppIconStyle.BLACK_FRAME, SettingsCodec.parseAppIconStyle(null))
        assertTrue(SettingsCodec.parseHapticsEnabled(null))
        assertEquals(VolumeGainPolicy.DEFAULT_LEVEL, SettingsCodec.parseAppVolumeLevel(null), 0f)
        assertEquals(AppLanguage.SYSTEM, SettingsCodec.parseAppLanguageKey(null))
    }
}
