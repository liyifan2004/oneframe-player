/*
[INPUT]: 依赖 JUnit 4；依赖主源码 domain.SettingsCodec、AppLanguage、AppLanguagePolicy、AppAppearance、AppAppearancePolicy、AppThemeMode、AppAccentId、SpeedApplyScope、RotationTransition、AppSettings、PlayerOrientationOption、SubtitlePosition、SubtitleTextColor
[OUTPUT]: 导出 SettingsCodecTest（外观默认 LIGHT + AMBER 与新键解析、旧主题键回退默认、倍速作用域、双击步长、长按倍速选项、播放手势三个开关键默认 true 与解析、逐秒位移开关/全屏旋转过渡/倍速保持音高/临时倍速引导计数键默认值与解析回退、触觉反馈键默认 true 与解析、播完自动下一集键默认 true 与解析、增强动效与长动效键默认 false 与解析、常驻标题与进度条键默认 true 与显式 false 保留、字幕文字颜色键解析与未知值回退白色、字幕位置键解析与未知值回退标准、字体大小四档解析回退、播放器屏幕方向键解析回退、应用语言键编解码与回退、均衡器开关/预设键/5 段增益编解码与回退测试及数值设置解析测试）
[POS]: domain 层设置编解码规则的单元测试。锁定外观默认 LIGHT + AMBER、模式与强调色存储键解析、旧主题键迁移回退、手势三个开关默认开启且解析布尔、haptics_enabled 默认开启且解析布尔、auto_play_next 默认开启且解析布尔、长按倍速仅接受 1.5/2/3x、非法步长回退 10 秒、font_scale 仅接受 0.9/1.0/1.15/1.3 与非法值回退 1.0f、player_orientation 键解析 auto/landscape/portrait 忽略大小写且非法回退 AUTO、均衡器默认关闭/FLAT/全 0、预设键小写枚举名往返、增益逗号编码夹取与非法输入回退全 0 及速度夹取。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsCodecTest {
    @Test
    fun appearance_defaults_to_light_and_amber_and_parses_mode_and_accent_keys() {
        assertEquals(AppAppearance(AppThemeMode.LIGHT, AppAccentId.AMBER), AppSettings().appearance)
        assertEquals(AppAppearancePolicy.DEFAULT_APPEARANCE, AppSettings().appearance)
        assertEquals(AppThemeMode.SYSTEM, AppAppearancePolicy.parseMode("system"))
        assertEquals(AppThemeMode.LIGHT, AppAppearancePolicy.parseMode("light"))
        assertEquals(AppThemeMode.DARK, AppAppearancePolicy.parseMode("dark"))
        assertEquals(AppThemeMode.BLACK, AppAppearancePolicy.parseMode("black"))
        assertEquals(AppAccentId.AMBER, AppAppearancePolicy.parseAccent("amber"))
        assertEquals(AppAccentId.MOSS, AppAppearancePolicy.parseAccent("moss"))
        assertEquals(AppAccentId.BERRY, AppAppearancePolicy.parseAccent("berry"))
        assertEquals(4, AppThemeMode.entries.size)
        assertEquals(3, AppAccentId.entries.size)
    }

    @Test
    fun legacy_and_unknown_theme_keys_fall_back_to_light_and_amber() {
        listOf("aurora", "obsidian", "amber_dusk", "jade_mist", "unknown", null).forEach { key ->
            assertEquals(
                AppAppearance(AppThemeMode.LIGHT, AppAccentId.AMBER),
                AppAppearancePolicy.migrateLegacy(key, followSystemTheme = false),
            )
            assertEquals(
                AppAppearance(AppThemeMode.SYSTEM, AppAccentId.AMBER),
                AppAppearancePolicy.migrateLegacy(key, followSystemTheme = true),
            )
        }
        assertEquals(AppThemeMode.LIGHT, AppAppearancePolicy.parseMode("bogus"))
        assertEquals(AppAccentId.AMBER, AppAppearancePolicy.parseAccent("bogus"))
    }

    @Test
    fun appearance_storage_keys_round_trip_through_policy() {
        AppThemeMode.entries.forEach { mode ->
            assertEquals(mode, AppAppearancePolicy.parseMode(mode.storageKey))
        }
        AppAccentId.entries.forEach { accent ->
            assertEquals(accent, AppAppearancePolicy.parseAccent(accent.storageKey))
        }
        assertEquals("theme_mode", AppAppearancePolicy.KEY_THEME_MODE)
        assertEquals("accent", AppAppearancePolicy.KEY_ACCENT)
        assertEquals("theme_id", AppAppearancePolicy.KEY_LEGACY_THEME_ID)
        assertEquals("follow_system_theme", AppAppearancePolicy.KEY_LEGACY_FOLLOW_SYSTEM_THEME)
    }

    @Test
    fun speed_scope_parses_known_keys_and_falls_back_to_remember_globally() {
        assertEquals(SpeedApplyScope.CURRENT_MEDIA, SettingsCodec.parseSpeedScope("current_media"))
        assertEquals(SpeedApplyScope.REMEMBER_GLOBALLY, SettingsCodec.parseSpeedScope("remember_globally"))
        assertEquals(SpeedApplyScope.REMEMBER_GLOBALLY, SettingsCodec.parseSpeedScope("bogus"))
        assertEquals(SpeedApplyScope.REMEMBER_GLOBALLY, SettingsCodec.parseSpeedScope(null))
    }

    @Test
    fun seek_steps_accept_only_supported_values_with_asymmetric_defaults() {
        assertEquals(listOf(1_000L, 3_000L, 5_000L, 10_000L, 15_000L, 30_000L), SettingsCodec.SEEK_STEPS_MS)
        SettingsCodec.SEEK_STEPS_MS.forEach { step ->
            assertEquals(step, SettingsCodec.parseSeekForwardStep(step))
            assertEquals(step, SettingsCodec.parseSeekBackwardStep(step))
        }
        assertEquals(10_000L, SettingsCodec.parseSeekForwardStep(12_000L))
        assertEquals(10_000L, SettingsCodec.parseSeekForwardStep(null))
        assertEquals(5_000L, SettingsCodec.parseSeekBackwardStep(12_000L))
        assertEquals(5_000L, SettingsCodec.parseSeekBackwardStep(null))
    }

    @Test
    fun app_volume_level_parses_clamps_and_defaults_to_normal() {
        assertEquals(1f, SettingsCodec.parseAppVolumeLevel(null), 0.0001f)
        assertEquals(1.5f, SettingsCodec.parseAppVolumeLevel(1.5f), 0.0001f)
        assertEquals(2.5f, SettingsCodec.parseAppVolumeLevel(2.5f), 0.0001f)
        assertEquals(3f, SettingsCodec.parseAppVolumeLevel(9f), 0.0001f)
        assertEquals(0f, SettingsCodec.parseAppVolumeLevel(-1f), 0.0001f)
        assertEquals(1f, SettingsCodec.parseAppVolumeLevel(Float.NaN), 0.0001f)
        assertEquals(1f, AppSettings().appVolumeLevel, 0.0001f)
    }

    @Test
    fun appearance_mode_and_accent_change_independently() {
        val base = AppAppearance()
        assertEquals(
            "切换模式不改变强调色",
            AppAppearance(AppThemeMode.DARK, AppAccentId.AMBER),
            base.copy(mode = AppThemeMode.DARK),
        )
        assertEquals(
            "切换强调色不改变模式",
            AppAppearance(AppThemeMode.LIGHT, AppAccentId.MOSS),
            base.copy(accent = AppAccentId.MOSS),
        )
        assertEquals(
            "默认外观为浅色 + 琥珀",
            AppAppearance(AppThemeMode.LIGHT, AppAccentId.AMBER),
            base,
        )
    }

    @Test
    fun long_press_speed_accepts_only_supported_options_and_falls_back_to_2x() {
        assertEquals(1.5f, SettingsCodec.parseLongPressSpeed(1.5f), 0.0001f)
        assertEquals(2f, SettingsCodec.parseLongPressSpeed(2f), 0.0001f)
        assertEquals(3f, SettingsCodec.parseLongPressSpeed(3f), 0.0001f)
        assertEquals(2f, SettingsCodec.parseLongPressSpeed(2.5f), 0.0001f)
        assertEquals(2f, SettingsCodec.parseLongPressSpeed(1f), 0.0001f)
        assertEquals(2f, SettingsCodec.parseLongPressSpeed(Float.NaN), 0.0001f)
        assertEquals(2f, SettingsCodec.parseLongPressSpeed(null), 0.0001f)
        assertEquals(listOf(1.5f, 2f, 3f), SettingsCodec.LONG_PRESS_SPEED_OPTIONS)
    }

    @Test
    fun font_scale_accepts_only_supported_options_and_falls_back_to_normal() {
        assertEquals("font_scale", SettingsCodec.KEY_FONT_SCALE)
        assertEquals(0.9f, SettingsCodec.parseFontScale(0.9f), 0.0001f)
        assertEquals(1.0f, SettingsCodec.parseFontScale(1.0f), 0.0001f)
        assertEquals(1.15f, SettingsCodec.parseFontScale(1.15f), 0.0001f)
        assertEquals(1.3f, SettingsCodec.parseFontScale(1.3f), 0.0001f)
        listOf(0.5f, 0.8f, 1.2f, 1.4f, -1f, Float.NaN, Float.POSITIVE_INFINITY).forEach { value ->
            assertEquals(1.0f, SettingsCodec.parseFontScale(value), 0.0001f)
        }
        assertEquals(1.0f, SettingsCodec.parseFontScale(null), 0.0001f)
        assertEquals(0.9f, SettingsCodec.parseFontScaleKey("small"), 0.0001f)
        assertEquals(1.3f, SettingsCodec.parseFontScaleKey("xlarge"), 0.0001f)
        assertEquals(1.0f, SettingsCodec.parseFontScaleKey("bogus"), 0.0001f)
        assertEquals(1.0f, SettingsCodec.parseFontScaleKey(null), 0.0001f)
        assertEquals(1.0f, AppSettings().fontScale, 0.0001f)
    }

    @Test
    fun equalizer_keys_and_parsers_use_defaults_clamp_and_round_trip() {
        assertEquals("equalizer_enabled", SettingsCodec.KEY_EQUALIZER_ENABLED)
        assertEquals("equalizer_preset", SettingsCodec.KEY_EQUALIZER_PRESET)
        assertEquals("equalizer_bands", SettingsCodec.KEY_EQUALIZER_BANDS)

        assertFalse(SettingsCodec.parseEqualizerEnabled(null))
        assertTrue(SettingsCodec.parseEqualizerEnabled(true))
        assertFalse(SettingsCodec.parseEqualizerEnabled(false))
        assertFalse(AppSettings().equalizerEnabled)

        assertEquals(EqualizerPreset.FLAT, SettingsCodec.parseEqualizerPresetKey("flat"))
        assertEquals(EqualizerPreset.ROCK, SettingsCodec.parseEqualizerPresetKey("rock"))
        assertEquals(EqualizerPreset.POP, SettingsCodec.parseEqualizerPresetKey("pop"))
        assertEquals(EqualizerPreset.CLASSICAL, SettingsCodec.parseEqualizerPresetKey("classical"))
        assertEquals(EqualizerPreset.BASS_BOOST, SettingsCodec.parseEqualizerPresetKey("bass_boost"))
        assertEquals(EqualizerPreset.CUSTOM, SettingsCodec.parseEqualizerPresetKey("custom"))
        assertEquals(EqualizerPreset.ROCK, SettingsCodec.parseEqualizerPresetKey("ROCK"))
        assertEquals(EqualizerPreset.FLAT, SettingsCodec.parseEqualizerPresetKey("bogus"))
        assertEquals(EqualizerPreset.FLAT, SettingsCodec.parseEqualizerPresetKey(null))
        EqualizerPreset.entries.forEach { preset ->
            val key = SettingsCodec.encodeEqualizerPresetKey(preset)
            assertEquals(preset, SettingsCodec.parseEqualizerPresetKey(key))
        }
        assertEquals("bass_boost", SettingsCodec.encodeEqualizerPresetKey(EqualizerPreset.BASS_BOOST))
        assertEquals(EqualizerPreset.FLAT, AppSettings().equalizerPreset)

        assertEquals("0,4,-1,2,3", SettingsCodec.encodeEqualizerBandValues(listOf(0, 4, -1, 2, 3)))
        assertEquals("15,-15,0,0,0", SettingsCodec.encodeEqualizerBandValues(listOf(99, -99, 0, 0, 0)))
        assertEquals("0,0,0,0,0", SettingsCodec.encodeEqualizerBandValues(listOf(1, 2)))

        assertEquals(listOf(0, 4, -1, 2, 3), SettingsCodec.parseEqualizerBandValues("0,4,-1,2,3"))
        assertEquals(listOf(0, 4, -1, 2, 3), SettingsCodec.parseEqualizerBandValues(" 0, 4 , -1, 2,3 "))
        assertEquals(listOf(15, -15, 0, 1, -1), SettingsCodec.parseEqualizerBandValues("99,-99,0,1,-1"))

        val reset = AudioEqualizerPolicy.resetCustom()
        listOf(
            null,
            "",
            "   ",
            "1,2,3",
            "1,2,3,4,5,6",
            "a,b,c,d,e",
            "0,4,-1,2",
            "0,4,-1,2,x",
        ).forEach { raw ->
            assertEquals(reset, SettingsCodec.parseEqualizerBandValues(raw))
        }
        assertEquals(reset, AppSettings().equalizerBandValues)
    }

    @Test
    fun player_orientation_key_parses_options_and_falls_back_to_auto() {
        assertEquals("player_orientation", SettingsCodec.KEY_PLAYER_ORIENTATION)
        assertEquals(PlayerOrientationOption.AUTO, SettingsCodec.DEFAULT_PLAYER_ORIENTATION)
        assertEquals(PlayerOrientationOption.AUTO, SettingsCodec.parsePlayerOrientationKey("auto"))
        assertEquals(
            PlayerOrientationOption.LANDSCAPE,
            SettingsCodec.parsePlayerOrientationKey("landscape"),
        )
        assertEquals(
            PlayerOrientationOption.PORTRAIT,
            SettingsCodec.parsePlayerOrientationKey("portrait"),
        )
        assertEquals(
            PlayerOrientationOption.LANDSCAPE,
            SettingsCodec.parsePlayerOrientationKey("LANDSCAPE"),
        )
        assertEquals(
            PlayerOrientationOption.PORTRAIT,
            SettingsCodec.parsePlayerOrientationKey("Portrait"),
        )
        listOf(null, "", "bogus", "sideways").forEach { raw ->
            assertEquals(PlayerOrientationOption.AUTO, SettingsCodec.parsePlayerOrientationKey(raw))
        }
        PlayerOrientationOption.entries.forEach { option ->
            val key = SettingsCodec.encodePlayerOrientationKey(option)
            assertEquals(option, SettingsCodec.parsePlayerOrientationKey(key))
        }
        assertEquals(
            "landscape",
            SettingsCodec.encodePlayerOrientationKey(PlayerOrientationOption.LANDSCAPE),
        )
        assertEquals(PlayerOrientationOption.AUTO, AppSettings().playerOrientation)
    }

    @Test
    fun gesture_keys_default_to_true_and_parse_booleans() {
        assertEquals("gesture_horizontal_seek_enabled", SettingsCodec.KEY_GESTURE_HORIZONTAL_SEEK_ENABLED)
        assertEquals("gesture_double_tap_seek_enabled", SettingsCodec.KEY_GESTURE_DOUBLE_TAP_SEEK_ENABLED)
        assertEquals("gesture_long_press_speed_enabled", SettingsCodec.KEY_GESTURE_LONG_PRESS_SPEED_ENABLED)

        assertTrue(SettingsCodec.parseGestureHorizontalSeekEnabled(null))
        assertTrue(SettingsCodec.parseGestureHorizontalSeekEnabled(true))
        assertFalse(SettingsCodec.parseGestureHorizontalSeekEnabled(false))

        assertTrue(SettingsCodec.parseGestureDoubleTapSeekEnabled(null))
        assertTrue(SettingsCodec.parseGestureDoubleTapSeekEnabled(true))
        assertFalse(SettingsCodec.parseGestureDoubleTapSeekEnabled(false))

        assertTrue(SettingsCodec.parseGestureLongPressSpeedEnabled(null))
        assertTrue(SettingsCodec.parseGestureLongPressSpeedEnabled(true))
        assertFalse(SettingsCodec.parseGestureLongPressSpeedEnabled(false))

        val defaults = AppSettings()
        assertTrue(defaults.gestureHorizontalSeekEnabled)
        assertTrue(defaults.gestureDoubleTapSeekEnabled)
        assertTrue(defaults.gestureLongPressSpeedEnabled)
    }

    @Test
    fun haptics_enabled_key_defaults_true_and_parses_boolean() {
        assertEquals("haptics_enabled", SettingsCodec.KEY_HAPTICS_ENABLED)
        assertTrue(SettingsCodec.DEFAULT_HAPTICS_ENABLED)
        assertTrue(SettingsCodec.parseHapticsEnabled(null))
        assertTrue(SettingsCodec.parseHapticsEnabled(true))
        assertFalse(SettingsCodec.parseHapticsEnabled(false))
        assertTrue(AppSettings().hapticsEnabled)
    }

    @Test
    fun auto_play_next_key_defaults_true_and_parses_boolean() {
        assertEquals("auto_play_next", SettingsCodec.KEY_AUTO_PLAY_NEXT)
        assertTrue(SettingsCodec.DEFAULT_AUTO_PLAY_NEXT)
        assertTrue(SettingsCodec.parseAutoPlayNext(null))
        assertTrue(SettingsCodec.parseAutoPlayNext(true))
        assertFalse(SettingsCodec.parseAutoPlayNext(false))
        assertTrue(AppSettings().autoPlayNext)
    }

    @Test
    fun motion_option_keys_default_false_and_parse_boolean() {
        assertEquals("enhanced_motion_enabled", SettingsCodec.KEY_ENHANCED_MOTION_ENABLED)
        assertEquals("long_motion_enabled", SettingsCodec.KEY_LONG_MOTION_ENABLED)
        assertFalse(SettingsCodec.DEFAULT_ENHANCED_MOTION_ENABLED)
        assertFalse(SettingsCodec.DEFAULT_LONG_MOTION_ENABLED)
        assertFalse(SettingsCodec.parseEnhancedMotionEnabled(null))
        assertFalse(SettingsCodec.parseEnhancedMotionEnabled(false))
        assertTrue(SettingsCodec.parseEnhancedMotionEnabled(true))
        assertFalse(SettingsCodec.parseLongMotionEnabled(null))
        assertFalse(SettingsCodec.parseLongMotionEnabled(false))
        assertTrue(SettingsCodec.parseLongMotionEnabled(true))
        val defaults = AppSettings()
        assertFalse(defaults.enhancedMotionEnabled)
        assertFalse(defaults.longMotionEnabled)
    }

    @Test
    fun persistent_player_progress_key_defaults_true_and_preserves_explicit_false() {
        assertEquals("persistent_player_progress", SettingsCodec.KEY_PERSISTENT_PLAYER_PROGRESS)
        assertEquals("persistent_player_chrome", SettingsCodec.LEGACY_KEY_PERSISTENT_PLAYER_CHROME)
        assertTrue(SettingsCodec.DEFAULT_PERSISTENT_PLAYER_PROGRESS)
        assertTrue(SettingsCodec.parsePersistentPlayerProgress(null))
        assertTrue(SettingsCodec.parsePersistentPlayerProgress(true))
        assertFalse(SettingsCodec.parsePersistentPlayerProgress(false))
        assertTrue(AppSettings().persistentPlayerProgress)
    }

    @Test
    fun subtitle_text_color_key_parses_options_and_falls_back_to_white() {
        assertEquals("subtitle_text_color", SettingsCodec.KEY_SUBTITLE_TEXT_COLOR)
        assertEquals(SubtitleTextColor.WHITE, SettingsCodec.DEFAULT_SUBTITLE_TEXT_COLOR)
        assertEquals(SubtitleTextColor.WHITE, SettingsCodec.parseSubtitleTextColor("white"))
        assertEquals(SubtitleTextColor.YELLOW, SettingsCodec.parseSubtitleTextColor("yellow"))
        assertEquals(SubtitleTextColor.AMBER, SettingsCodec.parseSubtitleTextColor("cyan"))
        assertEquals(SubtitleTextColor.AMBER, SettingsCodec.parseSubtitleTextColor("amber"))
        assertEquals(SubtitleTextColor.GREEN, SettingsCodec.parseSubtitleTextColor("green"))
        listOf(null, "", "bogus", "YELLOW", "blue").forEach { raw ->
            assertEquals(SubtitleTextColor.WHITE, SettingsCodec.parseSubtitleTextColor(raw))
        }
        SubtitleTextColor.entries.forEach { color ->
            assertEquals(
                color,
                SettingsCodec.parseSubtitleTextColor(color.storageKey),
            )
        }
        assertEquals(SubtitleTextColor.WHITE, AppSettings().subtitleTextColor)
    }

    @Test
    fun subtitle_position_key_parses_options_and_falls_back_to_standard() {
        assertEquals("subtitle_position", SettingsCodec.KEY_SUBTITLE_POSITION)
        assertEquals(SubtitlePosition.STANDARD, SettingsCodec.DEFAULT_SUBTITLE_POSITION)
        assertEquals(SubtitlePosition.LOW, SettingsCodec.parseSubtitlePosition("low"))
        assertEquals(SubtitlePosition.STANDARD, SettingsCodec.parseSubtitlePosition("standard"))
        assertEquals(SubtitlePosition.HIGH, SettingsCodec.parseSubtitlePosition("high"))
        listOf(null, "", "bogus", "HIGH", "bottom").forEach { raw ->
            assertEquals(SubtitlePosition.STANDARD, SettingsCodec.parseSubtitlePosition(raw))
        }
        SubtitlePosition.entries.forEach { position ->
            assertEquals(
                position,
                SettingsCodec.parseSubtitlePosition(position.storageKey),
            )
        }
        assertEquals(SubtitlePosition.STANDARD, AppSettings().subtitlePosition)
    }

    @Test
    fun app_language_key_parses_system_chinese_english_and_falls_back_to_system() {
        assertEquals("app_language", SettingsCodec.KEY_APP_LANGUAGE)
        assertEquals(AppLanguage.SYSTEM, SettingsCodec.DEFAULT_APP_LANGUAGE)
        assertEquals(AppLanguage.SYSTEM, SettingsCodec.parseAppLanguageKey("system"))
        assertEquals(AppLanguage.CHINESE, SettingsCodec.parseAppLanguageKey("zh"))
        assertEquals(AppLanguage.ENGLISH, SettingsCodec.parseAppLanguageKey("en"))
        assertEquals(AppLanguage.CHINESE, SettingsCodec.parseAppLanguageKey("ZH"))
        assertEquals(AppLanguage.ENGLISH, SettingsCodec.parseAppLanguageKey("En"))
        listOf(null, "", "bogus", "ja", "zh-CN").forEach { raw ->
            assertEquals(AppLanguage.SYSTEM, SettingsCodec.parseAppLanguageKey(raw))
        }
        listOf(AppLanguage.SYSTEM, AppLanguage.CHINESE, AppLanguage.ENGLISH).forEach { language ->
            assertEquals(
                language,
                SettingsCodec.parseAppLanguageKey(SettingsCodec.encodeAppLanguageKey(language)),
            )
        }
        assertEquals(AppLanguagePolicy.DEFAULT_OPTION, AppLanguage.SYSTEM)
        assertEquals(listOf(AppLanguage.SYSTEM, AppLanguage.CHINESE, AppLanguage.ENGLISH), AppLanguagePolicy.options)
        assertEquals(AppLanguage.SYSTEM, AppSettings().appLanguage)
    }

    @Test
    fun gesture_step_rotation_pitch_and_guide_count_keys_defaults_and_parsers() {
        assertEquals("gesture_step_seek_enabled", SettingsCodec.KEY_GESTURE_STEP_SEEK_ENABLED)
        assertEquals("rotation_transition", SettingsCodec.KEY_ROTATION_TRANSITION)
        assertEquals("speed_preserve_pitch", SettingsCodec.KEY_SPEED_PRESERVE_PITCH)
        assertEquals("speed_gesture_guide_count", SettingsCodec.KEY_SPEED_GESTURE_GUIDE_COUNT)

        assertTrue(SettingsCodec.DEFAULT_GESTURE_STEP_SEEK_ENABLED)
        assertEquals(RotationTransition.SMOOTH, SettingsCodec.DEFAULT_ROTATION_TRANSITION)
        assertTrue(SettingsCodec.DEFAULT_SPEED_PRESERVE_PITCH)
        assertEquals(0, SettingsCodec.DEFAULT_SPEED_GESTURE_GUIDE_COUNT)

        assertTrue(SettingsCodec.parseGestureStepSeekEnabled(null))
        assertTrue(SettingsCodec.parseGestureStepSeekEnabled(true))
        assertFalse(SettingsCodec.parseGestureStepSeekEnabled(false))

        assertEquals(RotationTransition.INSTANT, SettingsCodec.parseRotationTransitionKey("instant"))
        assertEquals(RotationTransition.SMOOTH, SettingsCodec.parseRotationTransitionKey("smooth"))
        assertEquals(RotationTransition.INSTANT, SettingsCodec.parseRotationTransitionKey("INSTANT"))
        assertEquals(RotationTransition.SMOOTH, SettingsCodec.parseRotationTransitionKey("Smooth"))
        listOf(null, "", "bogus", "fade").forEach { raw ->
            assertEquals(RotationTransition.SMOOTH, SettingsCodec.parseRotationTransitionKey(raw))
        }
        RotationTransition.entries.forEach { transition ->
            assertEquals(
                transition,
                SettingsCodec.parseRotationTransitionKey(
                    SettingsCodec.encodeRotationTransitionKey(transition),
                ),
            )
        }
        assertEquals("instant", SettingsCodec.encodeRotationTransitionKey(RotationTransition.INSTANT))
        assertEquals("smooth", SettingsCodec.encodeRotationTransitionKey(RotationTransition.SMOOTH))

        assertTrue(SettingsCodec.parseSpeedPreservePitch(null))
        assertTrue(SettingsCodec.parseSpeedPreservePitch(true))
        assertFalse(SettingsCodec.parseSpeedPreservePitch(false))

        assertEquals(0, SettingsCodec.parseSpeedGestureGuideCount(null))
        assertEquals(0, SettingsCodec.parseSpeedGestureGuideCount(0))
        assertEquals(3, SettingsCodec.parseSpeedGestureGuideCount(3))
        assertEquals(0, SettingsCodec.parseSpeedGestureGuideCount(-2))
    }

    @Test
    fun booleans_and_speed_use_defaults_and_clamping() {
        assertTrue(SettingsCodec.parseBoolean(null, default = true))
        assertFalse(SettingsCodec.parseBoolean(false, default = true))
        assertEquals(1f, SettingsCodec.sanitizeSpeed(Float.NaN), 0.0001f)
        assertEquals(4f, SettingsCodec.sanitizeSpeed(8f), 0.0001f)
        assertEquals(0.25f, SettingsCodec.sanitizeSpeed(0.1f), 0.0001f)
        assertEquals(AppAppearance(AppThemeMode.LIGHT, AppAccentId.AMBER), AppSettings().appearance)
        assertEquals(10_000L, AppSettings().seekForwardStepMs)
        assertEquals(5_000L, AppSettings().seekBackwardStepMs)
        assertEquals(2f, AppSettings().longPressSpeed, 0.0001f)
    }
}
