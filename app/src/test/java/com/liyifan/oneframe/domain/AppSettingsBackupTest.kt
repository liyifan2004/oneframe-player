/*
[INPUT]: 依赖 JUnit 4；依赖主源码 domain.AppSettingsBackup、AppSettings、AppLanguage、AppAppearance、AppThemeMode、AppAccentId、SpeedApplyScope、RotationTransition、SubtitleSize、SubtitlePosition、SubtitleBackground、SubtitleTextColor、PlayerOrientationOption
[OUTPUT]: 导出 AppSettingsBackupTest（导出/导入 v2 round-trip、语言偏好/续播回退/仅离线模式/无痕播放/自动画中画/播完自动下一集/播放手势三个开关/逐秒位移开关/全屏旋转过渡/倍速保持音高/临时倍速引导计数/触觉反馈/字幕大小与背景/字幕位置/字幕文字颜色/字体大小/均衡器开关预设增益/播放器屏幕方向字段、应用语言字段（可选/缺省 SYSTEM/非法回退/类型错误）、v1 旧备份兼容导入、未知字段忽略、非法版本与坏 JSON、字段类型错误、旧主题键回退、越界值夹取、缺失字段默认值、转义字符、超长文件与 BackupDecodeError/fieldName 分类测试、字段特征校验拒绝任意 v1/v2 JSON 与媒体库备份）
[POS]: domain 层设置备份编解码的纯 JVM 单元测试。不依赖 Android org.json，锁定备份 JSON 的 v1/v2 字段契约、版本兼容与经 SettingsCodec 的夹取/回退规则；播放手势三个字段与 hapticsEnabled 缺失回落 true、autoPlayNext 缺失回落 true 且类型错误报字段类型错误、persistentPlayerTitle 与 persistentPlayerProgress 缺失回落 true 且显式 false 保留（兼容旧 persistentPlayerChrome）；逐秒位移开关与倍速保持音高缺失回落 true，旋转过渡缺失或非法回退 SMOOTH，引导计数缺失/非整数/越界/负数回退 0，字段类型不符报字段类型错误；均衡器字段缺失回落关闭/FLAT/全 0，非法值回退默认；屏幕方向字段缺失或非法回退 AUTO，字段类型不符报类型错误。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

import com.liyifan.oneframe.testing.DomainStringsTestRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AppSettingsBackupTest {
    @get:Rule
    val domainStringsRule = DomainStringsTestRule()

    private fun decodeSuccess(raw: String): AppSettings = when (val result = AppSettingsBackup.decode(raw)) {
        is AppSettingsBackup.DecodeResult.Success -> result.settings
        is AppSettingsBackup.DecodeResult.Failure -> throw AssertionError("解码失败：${result.message}")
    }

    private fun decodeFailure(raw: String): AppSettingsBackup.DecodeResult.Failure = when (val result = AppSettingsBackup.decode(raw)) {
        is AppSettingsBackup.DecodeResult.Failure -> result
        is AppSettingsBackup.DecodeResult.Success -> throw AssertionError("预期解码失败，却得到 $result")
    }

    @Test
    fun encode_then_decode_round_trips_all_non_default_settings() {
        val original = AppSettings(
            appearance = AppAppearance(mode = AppThemeMode.SYSTEM, accent = AppAccentId.BERRY),
            speedScope = SpeedApplyScope.CURRENT_MEDIA,
            rememberedSpeed = 1.75f,
            seekForwardStepMs = 30_000L,
            seekBackwardStepMs = 1_000L,
            gestureHorizontalSeekEnabled = false,
            gestureDoubleTapSeekEnabled = false,
            gestureLongPressSpeedEnabled = false,
            hapticsEnabled = false,
            keepScreenOnVideo = false,
            backgroundPlayback = false,
            longPressSpeed = 3f,
            appVolumeLevel = 1.5f,
            preferredAudioLanguage = "ja",
            preferredSubtitleLanguage = "en",
            resumeRewindSeconds = 5,
            offlineMode = true,
            incognitoPlayback = true,
            autoPipEnabled = true,
            autoPlayNext = false,
            persistentPlayerTitle = false,
            persistentPlayerProgress = false,
            abRepeatEnabled = true,
            appIconStyle = AppIconStyle.INVERTED,
            subtitleSize = SubtitleSize.XLARGE,
            subtitlePosition = SubtitlePosition.HIGH,
            subtitleBackground = SubtitleBackground.SOLID,
            subtitleTextColor = SubtitleTextColor.GREEN,
            fontScale = FontScaleOption.XLARGE.scale,
            equalizerEnabled = true,
            equalizerPreset = EqualizerPreset.CUSTOM,
            equalizerBandValues = listOf(0, 4, -1, 2, 3),
            playerOrientation = PlayerOrientationOption.LANDSCAPE,
            appLanguage = AppLanguage.CHINESE,
        )
        val encoded = AppSettingsBackup.encode(original)
        assertTrue(encoded.contains("\"version\":2"))
        assertTrue(encoded.contains("\"themeMode\":\"system\""))
        assertTrue(encoded.contains("\"accent\":\"berry\""))
        assertTrue(encoded.contains("\"preferredAudioLanguage\":\"ja\""))
        assertTrue(encoded.contains("\"preferredSubtitleLanguage\":\"en\""))
        assertTrue(encoded.contains("\"resumeRewindSeconds\":5"))
        assertTrue(encoded.contains("\"offlineMode\":true"))
        assertTrue(encoded.contains("\"incognitoPlayback\":true"))
        assertTrue(encoded.contains("\"autoPipEnabled\":true"))
        assertTrue(encoded.contains("\"autoPlayNext\":false"))
        assertTrue(encoded.contains("\"seekForwardStepMs\":30000"))
        assertTrue(encoded.contains("\"seekBackwardStepMs\":1000"))
        assertTrue(encoded.contains("\"persistentPlayerTitle\":false"))
        assertTrue(encoded.contains("\"persistentPlayerProgress\":false"))
        assertTrue(encoded.contains("\"abRepeatEnabled\":true"))
        assertTrue(encoded.contains("\"appIconStyle\":\"inverted\""))
        assertTrue(encoded.contains("\"subtitleSize\":\"xlarge\""))
        assertTrue(encoded.contains("\"subtitlePosition\":\"high\""))
        assertTrue(encoded.contains("\"subtitleBackground\":\"solid\""))
        assertTrue(encoded.contains("\"subtitleTextColor\":\"green\""))
        assertTrue(encoded.contains("\"fontScale\":1.3"))
        assertTrue(encoded.contains("\"equalizerEnabled\":true"))
        assertTrue(encoded.contains("\"equalizerPreset\":\"custom\""))
        assertTrue(encoded.contains("\"equalizerBands\":\"0,4,-1,2,3\""))
        assertTrue(encoded.contains("\"playerOrientation\":\"landscape\""))
        assertTrue(encoded.contains("\"gestureHorizontalSeekEnabled\":false"))
        assertTrue(encoded.contains("\"gestureDoubleTapSeekEnabled\":false"))
        assertTrue(encoded.contains("\"gestureLongPressSpeedEnabled\":false"))
        assertTrue(encoded.contains("\"hapticsEnabled\":false"))
        assertTrue(encoded.contains("\"appLanguage\":\"zh\""))
        assertEquals(original, decodeSuccess(encoded))
    }

    @Test
    fun gesture_step_rotation_pitch_and_guide_count_round_trip_and_defaults() {
        val original = AppSettings(
            gestureStepSeekEnabled = false,
            rotationTransition = RotationTransition.INSTANT,
            speedPreservePitch = false,
            speedGestureGuideCount = 3,
        )
        val encoded = AppSettingsBackup.encode(original)
        assertTrue(encoded.contains("\"gestureStepSeekEnabled\":false"))
        assertTrue(encoded.contains("\"rotationTransition\":\"instant\""))
        assertTrue(encoded.contains("\"speedPreservePitch\":false"))
        assertTrue(encoded.contains("\"speedGestureGuideCount\":3"))
        assertEquals(original, decodeSuccess(encoded))

        val defaults = decodeSuccess("""{"version":2,"themeId":"zinc_light"}""")
        assertTrue(defaults.gestureStepSeekEnabled)
        assertEquals(RotationTransition.SMOOTH, defaults.rotationTransition)
        assertTrue(defaults.speedPreservePitch)
        assertEquals(0, defaults.speedGestureGuideCount)
        assertEquals(defaults, decodeSuccess("""{"version":1,"themeId":"zinc_light"}"""))

        val parsed = decodeSuccess(
            """
                {
                  "version": 2,
                  "gestureStepSeekEnabled": false,
                  "rotationTransition": "INSTANT",
                  "speedPreservePitch": false,
                  "speedGestureGuideCount": 4
                }
            """.trimIndent(),
        )
        assertFalse(parsed.gestureStepSeekEnabled)
        assertEquals(RotationTransition.INSTANT, parsed.rotationTransition)
        assertFalse(parsed.speedPreservePitch)
        assertEquals(4, parsed.speedGestureGuideCount)

        val onlyNewKey = decodeSuccess("""{"version":2,"rotationTransition":"smooth"}""")
        assertEquals(RotationTransition.SMOOTH, onlyNewKey.rotationTransition)
    }

    @Test
    fun gesture_step_rotation_pitch_and_guide_count_fall_back_and_reject_wrong_types() {
        val fallback = decodeSuccess(
            """{"version":2,"rotationTransition":"fade","speedGestureGuideCount":-3}""",
        )
        assertEquals(RotationTransition.SMOOTH, fallback.rotationTransition)
        assertEquals(0, fallback.speedGestureGuideCount)

        assertEquals(
            0,
            decodeSuccess("""{"version":2,"speedGestureGuideCount":2.5}""").speedGestureGuideCount,
        )
        assertEquals(
            0,
            decodeSuccess("""{"version":2,"speedGestureGuideCount":9999999999}""").speedGestureGuideCount,
        )

        listOf(
            "\"gestureStepSeekEnabled\":\"no\"",
            "\"rotationTransition\":1",
            "\"speedPreservePitch\":1",
            "\"speedGestureGuideCount\":\"3\"",
        ).forEach { field ->
            val name = field.substringAfter('"').substringBefore('"')
            val failure = decodeFailure("""{"version":2,$field}""")
            assertEquals(BackupDecodeError.FIELD_TYPE_ERROR, failure.errorKind)
            assertEquals(name, failure.fieldName)
        }
    }

    @Test
    fun gesture_flags_parse_booleans_default_true_and_reject_wrong_types() {
        val disabled = decodeSuccess(
            """
                {
                  "version": 2,
                  "gestureHorizontalSeekEnabled": false,
                  "gestureDoubleTapSeekEnabled": false,
                  "gestureLongPressSpeedEnabled": false
                }
            """.trimIndent(),
        )
        assertFalse(disabled.gestureHorizontalSeekEnabled)
        assertFalse(disabled.gestureDoubleTapSeekEnabled)
        assertFalse(disabled.gestureLongPressSpeedEnabled)

        val missingInV2 = decodeSuccess("""{"version":2,"offlineMode":true}""")
        assertTrue(missingInV2.gestureHorizontalSeekEnabled)
        assertTrue(missingInV2.gestureDoubleTapSeekEnabled)
        assertTrue(missingInV2.gestureLongPressSpeedEnabled)

        val partial = decodeSuccess("""{"version":2,"gestureDoubleTapSeekEnabled":false}""")
        assertTrue(partial.gestureHorizontalSeekEnabled)
        assertFalse(partial.gestureDoubleTapSeekEnabled)
        assertTrue(partial.gestureLongPressSpeedEnabled)
        assertFalse(missingInV2.abRepeatEnabled)
        assertEquals(AppIconStyle.BLACK_FRAME, missingInV2.appIconStyle)

        listOf(
            "\"gestureHorizontalSeekEnabled\":\"no\"",
            "\"gestureDoubleTapSeekEnabled\":1",
            "\"gestureLongPressSpeedEnabled\":[]",
        ).forEach { field ->
            val name = field.substringAfter('"').substringBefore('"')
            assertTrue(
                decodeFailure("""{"version":2,$field}""").message.contains(name),
            )
        }
    }

    @Test
    fun player_orientation_round_trips_parses_fallback_and_rejects_wrong_types() {
        PlayerOrientationOption.entries.forEach { option ->
            val original = AppSettings(playerOrientation = option)
            val encoded = AppSettingsBackup.encode(original)
            assertTrue(encoded.contains("\"playerOrientation\":\"${option.storageKey}\""))
            assertEquals(original, decodeSuccess(encoded))
        }

        assertEquals(
            PlayerOrientationOption.PORTRAIT,
            decodeSuccess("""{"version":2,"playerOrientation":"portrait"}""").playerOrientation,
        )
        assertEquals(
            PlayerOrientationOption.LANDSCAPE,
            decodeSuccess("""{"version":2,"playerOrientation":"LANDSCAPE"}""").playerOrientation,
        )
        assertEquals(
            PlayerOrientationOption.AUTO,
            decodeSuccess("""{"version":2,"playerOrientation":"sideways"}""").playerOrientation,
        )
        assertEquals(
            PlayerOrientationOption.AUTO,
            decodeSuccess("""{"version":2,"themeId":"zinc_light"}""").playerOrientation,
        )
        assertEquals(
            PlayerOrientationOption.AUTO,
            decodeSuccess("""{"version":1,"themeId":"zinc_light"}""").playerOrientation,
        )
        assertEquals(
            PlayerOrientationOption.AUTO,
            decodeSuccess("""{"version":2,"offlineMode":true}""").playerOrientation,
        )

        assertTrue(
            decodeFailure("""{"version":2,"playerOrientation":1}""")
                .message.contains("playerOrientation"),
        )
        assertTrue(
            decodeFailure("""{"version":2,"playerOrientation":true}""")
                .message.contains("playerOrientation"),
        )
        assertTrue(
            decodeFailure("""{"version":2,"playerOrientation":["auto"]}""")
                .message.contains("playerOrientation"),
        )
    }

    @Test
    fun font_scale_accepts_only_supported_values_defaults_and_rejects_wrong_types() {
        listOf(0.9f, 1.0f, 1.15f, 1.3f).forEach { scale ->
            val settings = decodeSuccess("""{"version":2,"fontScale":$scale}""")
            assertEquals(scale, settings.fontScale, 0.0001f)
        }
        listOf(0.5, 0.8, 1.2, 1.4, 2, -1).forEach { value ->
            val settings = decodeSuccess("""{"version":2,"fontScale":$value}""")
            assertEquals(1.0f, settings.fontScale, 0.0001f)
        }
        assertEquals(1.0f, decodeSuccess("""{"version":1,"themeId":"zinc_light"}""").fontScale, 0.0001f)
        assertEquals(1.0f, decodeSuccess("""{"version":2,"themeId":"zinc_light"}""").fontScale, 0.0001f)
        assertEquals(1.0f, decodeSuccess("""{"version":2,"offlineMode":true}""").fontScale, 0.0001f)

        assertTrue(
            decodeFailure("""{"version":2,"fontScale":"large"}""")
                .message.contains("fontScale"),
        )
        assertTrue(
            decodeFailure("""{"version":2,"fontScale":true}""")
                .message.contains("fontScale"),
        )
    }

    @Test
    fun font_scale_round_trips_all_four_options() {
        FontScalePolicy.scaleOptions.forEach { option ->
            val original = AppSettings(fontScale = option.scale)
            val encoded = AppSettingsBackup.encode(original)
            assertTrue(encoded.contains("\"fontScale\":${option.scale}"))
            assertEquals(original, decodeSuccess(encoded))
        }
    }

    @Test
    fun version_one_backup_still_imports_with_new_field_defaults() {
        val legacy = """
            {
              "version": 1,
              "themeId": "night_berry",
              "followSystemTheme": true,
              "speedScope": "current_media",
              "rememberedSpeed": 1.25,
              "doubleTapSeekStepMs": 15000,
              "keepScreenOnVideo": false,
              "backgroundPlayback": false,
              "longPressSpeed": 1.5,
              "appVolumeLevel": 0.5
            }
        """.trimIndent()
        val settings = decodeSuccess(legacy)
        assertEquals(
            AppAppearance(mode = AppThemeMode.SYSTEM, accent = AppAccentId.BERRY),
            settings.appearance,
        )
        assertEquals(SpeedApplyScope.CURRENT_MEDIA, settings.speedScope)
        assertEquals(1.25f, settings.rememberedSpeed, 0.0001f)
        assertEquals(15_000L, settings.seekForwardStepMs)
        assertEquals(5_000L, settings.seekBackwardStepMs)
        assertTrue(settings.gestureHorizontalSeekEnabled)
        assertTrue(settings.gestureDoubleTapSeekEnabled)
        assertTrue(settings.gestureLongPressSpeedEnabled)
        assertTrue(settings.hapticsEnabled)
        assertFalse(settings.keepScreenOnVideo)
        assertFalse(settings.backgroundPlayback)
        assertEquals(1.5f, settings.longPressSpeed, 0.0001f)
        assertEquals(0.5f, settings.appVolumeLevel, 0.0001f)
        assertEquals("", settings.preferredAudioLanguage)
        assertEquals("", settings.preferredSubtitleLanguage)
        assertEquals(0, settings.resumeRewindSeconds)
        assertFalse(settings.offlineMode)
        assertFalse(settings.incognitoPlayback)
        assertFalse(settings.autoPipEnabled)
        assertTrue(settings.autoPlayNext)
        assertTrue(settings.persistentPlayerTitle)
        assertTrue(settings.persistentPlayerProgress)
        assertEquals(SubtitleSize.STANDARD, settings.subtitleSize)
        assertEquals(SubtitleBackground.SEMI, settings.subtitleBackground)
        assertEquals(SubtitleTextColor.WHITE, settings.subtitleTextColor)
        assertEquals(1.0f, settings.fontScale, 0.0001f)
        assertFalse(settings.equalizerEnabled)
        assertEquals(EqualizerPreset.FLAT, settings.equalizerPreset)
        assertEquals(AudioEqualizerPolicy.resetCustom(), settings.equalizerBandValues)
        assertEquals(PlayerOrientationOption.AUTO, settings.playerOrientation)
    }

    @Test
    fun equalizer_fields_round_trip_parse_fall_back_and_reject_wrong_types() {
        val enabled = decodeSuccess(
            """{"version":2,"equalizerEnabled":true,"equalizerPreset":"rock","equalizerBands":"4,2,-1,2,3"}""",
        )
        assertTrue(enabled.equalizerEnabled)
        assertEquals(EqualizerPreset.ROCK, enabled.equalizerPreset)
        assertEquals(listOf(4, 2, -1, 2, 3), enabled.equalizerBandValues)

        val custom = AppSettings(
            equalizerEnabled = true,
            equalizerPreset = EqualizerPreset.CUSTOM,
            equalizerBandValues = listOf(0, 4, -1, 2, 3),
        )
        val encoded = AppSettingsBackup.encode(custom)
        assertTrue(encoded.contains("\"equalizerPreset\":\"custom\""))
        assertTrue(encoded.contains("\"equalizerBands\":\"0,4,-1,2,3\""))
        val decoded = decodeSuccess(encoded)
        assertTrue(decoded.equalizerEnabled)
        assertEquals(EqualizerPreset.CUSTOM, decoded.equalizerPreset)
        assertEquals(listOf(0, 4, -1, 2, 3), decoded.equalizerBandValues)

        val defaults = decodeSuccess("""{"version":2,"themeId":"zinc_light"}""")
        assertFalse(defaults.equalizerEnabled)
        assertEquals(EqualizerPreset.FLAT, defaults.equalizerPreset)
        assertEquals(AudioEqualizerPolicy.resetCustom(), defaults.equalizerBandValues)

        val invalid = decodeSuccess(
            """{"version":2,"equalizerPreset":"bogus","equalizerBands":"1,2,3"}""",
        )
        assertEquals(EqualizerPreset.FLAT, invalid.equalizerPreset)
        assertEquals(AudioEqualizerPolicy.resetCustom(), invalid.equalizerBandValues)

        val clamped = decodeSuccess(
            """{"version":2,"equalizerBands":"99,-99,0,2,-2"}""",
        )
        assertEquals(listOf(15, -15, 0, 2, -2), clamped.equalizerBandValues)

        assertTrue(
            decodeFailure("""{"version":2,"equalizerEnabled":"yes"}""")
                .message.contains("equalizerEnabled"),
        )
        assertTrue(
            decodeFailure("""{"version":2,"equalizerPreset":1}""")
                .message.contains("equalizerPreset"),
        )
        assertTrue(
            decodeFailure("""{"version":2,"equalizerBands":[0,0,0,0,0]}""")
                .message.contains("equalizerBands"),
        )
        assertTrue(
            decodeFailure("""{"version":2,"equalizerBands":123}""")
                .message.contains("equalizerBands"),
        )
    }

    @Test
    fun subtitle_style_fields_parse_keys_fall_back_to_defaults_and_reject_wrong_types() {
        val custom = decodeSuccess(
            """{"version":2,"subtitleSize":"small","subtitleBackground":"outline","subtitleTextColor":"yellow"}""",
        )
        assertEquals(SubtitleSize.SMALL, custom.subtitleSize)
        assertEquals(SubtitleBackground.OUTLINE, custom.subtitleBackground)
        assertEquals(SubtitleTextColor.YELLOW, custom.subtitleTextColor)

        val fallback = decodeSuccess(
            """{"version":2,"subtitleSize":"huge","subtitleBackground":"blur","subtitleTextColor":"pink"}""",
        )
        assertEquals(SubtitleSize.STANDARD, fallback.subtitleSize)
        assertEquals(SubtitleBackground.SEMI, fallback.subtitleBackground)
        assertEquals(SubtitleTextColor.WHITE, fallback.subtitleTextColor)

        SubtitleTextColor.entries.forEach { color ->
            val original = AppSettings(subtitleTextColor = color)
            val encoded = AppSettingsBackup.encode(original)
            assertTrue(encoded.contains("\"subtitleTextColor\":\"${color.storageKey}\""))
            assertEquals(original, decodeSuccess(encoded))
        }
        assertEquals(
            SubtitleTextColor.WHITE,
            decodeSuccess("""{"version":2,"subtitleSize":"small"}""").subtitleTextColor,
        )
        assertEquals(
            SubtitleTextColor.WHITE,
            decodeSuccess("""{"version":1,"themeId":"zinc_light"}""").subtitleTextColor,
        )

        assertTrue(
            decodeFailure("""{"version":2,"subtitleSize":1}""")
                .message.contains("subtitleSize"),
        )
        assertTrue(
            decodeFailure("""{"version":2,"subtitleBackground":true}""")
                .message.contains("subtitleBackground"),
        )
        assertTrue(
            decodeFailure("""{"version":2,"subtitleTextColor":1}""")
                .message.contains("subtitleTextColor"),
        )
        assertTrue(
            decodeFailure("""{"version":2,"subtitleTextColor":["white"]}""")
                .message.contains("subtitleTextColor"),
        )
    }

    @Test
    fun subtitle_position_round_trips_parses_fallback_and_rejects_wrong_types() {
        SubtitlePosition.entries.forEach { position ->
            val original = AppSettings(subtitlePosition = position)
            val encoded = AppSettingsBackup.encode(original)
            assertTrue(encoded.contains("\"subtitlePosition\":\"${position.storageKey}\""))
            assertEquals(original, decodeSuccess(encoded))
        }
        assertEquals(
            SubtitlePosition.HIGH,
            decodeSuccess("""{"version":2,"subtitlePosition":"high"}""").subtitlePosition,
        )
        assertEquals(
            SubtitlePosition.STANDARD,
            decodeSuccess("""{"version":2,"subtitlePosition":"bottom"}""").subtitlePosition,
        )
        assertEquals(
            SubtitlePosition.STANDARD,
            decodeSuccess("""{"version":2,"subtitleSize":"small"}""").subtitlePosition,
        )
        assertEquals(
            SubtitlePosition.STANDARD,
            decodeSuccess("""{"version":1,"themeId":"zinc_light"}""").subtitlePosition,
        )
        assertTrue(
            decodeFailure("""{"version":2,"subtitlePosition":1}""")
                .message.contains("subtitlePosition"),
        )
        assertTrue(
            decodeFailure("""{"version":2,"subtitlePosition":["high"]}""")
                .message.contains("subtitlePosition"),
        )
    }

    @Test
    fun offline_and_incognito_flags_parse_booleans_and_reject_wrong_types() {
        val enabled = decodeSuccess(
            """{"version":2,"offlineMode":true,"incognitoPlayback":true}""",
        )
        assertTrue(enabled.offlineMode)
        assertTrue(enabled.incognitoPlayback)

        val defaults = decodeSuccess("""{"version":2,"themeId":"zinc_light"}""")
        assertFalse(defaults.offlineMode)
        assertFalse(defaults.incognitoPlayback)

        assertTrue(
            decodeFailure("""{"version":2,"offlineMode":"yes"}""")
                .message.contains("offlineMode"),
        )
        assertTrue(
            decodeFailure("""{"version":2,"incognitoPlayback":1}""")
                .message.contains("incognitoPlayback"),
        )
    }

    @Test
    fun auto_pip_flag_parses_boolean_defaults_false_and_rejects_wrong_types() {
        val enabled = decodeSuccess("""{"version":2,"autoPipEnabled":true}""")
        assertTrue(enabled.autoPipEnabled)

        val defaults = decodeSuccess("""{"version":2,"themeId":"zinc_light"}""")
        assertFalse(defaults.autoPipEnabled)

        val oldV2WithoutField = decodeSuccess("""{"version":2,"offlineMode":true}""")
        assertFalse(oldV2WithoutField.autoPipEnabled)

        assertTrue(
            decodeFailure("""{"version":2,"autoPipEnabled":"yes"}""")
                .message.contains("autoPipEnabled"),
        )
        assertTrue(
            decodeFailure("""{"version":2,"autoPipEnabled":1}""")
                .message.contains("autoPipEnabled"),
        )
    }

    @Test
    fun haptics_enabled_parses_boolean_defaults_true_and_rejects_wrong_types() {
        assertFalse(decodeSuccess("""{"version":2,"hapticsEnabled":false}""").hapticsEnabled)
        assertTrue(decodeSuccess("""{"version":2,"hapticsEnabled":true}""").hapticsEnabled)

        assertTrue(decodeSuccess("""{"version":2,"themeId":"zinc_light"}""").hapticsEnabled)
        assertTrue(decodeSuccess("""{"version":1,"themeId":"zinc_light"}""").hapticsEnabled)
        assertTrue(decodeSuccess("""{"version":2,"offlineMode":true}""").hapticsEnabled)

        listOf("\"hapticsEnabled\":\"no\"", "\"hapticsEnabled\":1", "\"hapticsEnabled\":[]").forEach { field ->
            assertTrue(
                decodeFailure("""{"version":2,$field}""").message.contains("hapticsEnabled"),
            )
        }
    }

    @Test
    fun auto_play_next_parses_boolean_defaults_true_and_rejects_wrong_types() {
        assertFalse(decodeSuccess("""{"version":2,"autoPlayNext":false}""").autoPlayNext)
        assertTrue(decodeSuccess("""{"version":2,"autoPlayNext":true}""").autoPlayNext)

        assertTrue(decodeSuccess("""{"version":2,"themeId":"zinc_light"}""").autoPlayNext)
        assertTrue(decodeSuccess("""{"version":1,"themeId":"zinc_light"}""").autoPlayNext)
        assertTrue(decodeSuccess("""{"version":2,"offlineMode":true}""").autoPlayNext)

        listOf("\"autoPlayNext\":\"no\"", "\"autoPlayNext\":1", "\"autoPlayNext\":[]").forEach { field ->
            assertTrue(
                decodeFailure("""{"version":2,$field}""").message.contains("autoPlayNext"),
            )
        }
    }

    @Test
    fun resume_rewind_accepts_only_supported_options_and_defaults_to_zero() {
        listOf(0, 3, 5, 10).forEach { seconds ->
            val settings = decodeSuccess("""{"version":2,"resumeRewindSeconds":$seconds}""")
            assertEquals(seconds, settings.resumeRewindSeconds)
        }
        listOf(1, 4, 7, -3, 3.5, 99).forEach { value ->
            val settings = decodeSuccess("""{"version":2,"resumeRewindSeconds":$value}""")
            assertEquals(0, settings.resumeRewindSeconds)
        }
        assertTrue(
            decodeFailure("""{"version":2,"resumeRewindSeconds":"5"}""")
                .message.contains("resumeRewindSeconds"),
        )
    }

    @Test
    fun language_preferences_normalize_and_fall_back_to_empty() {
        val settings = decodeSuccess(
            """{"version":2,"preferredAudioLanguage":"zh-Hans","preferredSubtitleLanguage":"ja"}""",
        )
        assertEquals("zh", settings.preferredAudioLanguage)
        assertEquals("ja", settings.preferredSubtitleLanguage)

        val expanded = decodeSuccess(
            """{"version":2,"preferredAudioLanguage":"fr","preferredSubtitleLanguage":"ko"}""",
        )
        assertEquals("fr", expanded.preferredAudioLanguage)
        assertEquals("ko", expanded.preferredSubtitleLanguage)
        val aliases = decodeSuccess(
            """{"version":2,"preferredAudioLanguage":"ger","preferredSubtitleLanguage":"por"}""",
        )
        assertEquals("de", aliases.preferredAudioLanguage)
        assertEquals("pt", aliases.preferredSubtitleLanguage)

        val fallback = decodeSuccess(
            """{"version":2,"preferredAudioLanguage":"ar","preferredSubtitleLanguage":"xx"}""",
        )
        assertEquals("", fallback.preferredAudioLanguage)
        assertEquals("", fallback.preferredSubtitleLanguage)

        assertTrue(
            decodeFailure("""{"version":2,"preferredAudioLanguage":7}""")
                .message.contains("preferredAudioLanguage"),
        )
        assertTrue(
            decodeFailure("""{"version":2,"preferredSubtitleLanguage":true}""")
                .message.contains("preferredSubtitleLanguage"),
        )
    }

    @Test
    fun round_trip_covers_all_twelve_appearances_and_default_settings() {
        AppThemeMode.entries.forEach { mode ->
            AppAccentId.entries.forEach { accent ->
                val settings = AppSettings(appearance = AppAppearance(mode = mode, accent = accent))
                assertEquals(settings, decodeSuccess(AppSettingsBackup.encode(settings)))
            }
        }
        assertEquals(AppSettings(), decodeSuccess(AppSettingsBackup.encode(AppSettings())))
    }

    @Test
    fun appearance_new_keys_parse_fall_back_and_override_legacy_keys() {
        AppThemeMode.entries.forEach { mode ->
            AppAccentId.entries.forEach { accent ->
                val settings = decodeSuccess(
                    """{"version":2,"themeMode":"${mode.storageKey}","accent":"${accent.storageKey}"}""",
                )
                assertEquals(AppAppearance(mode = mode, accent = accent), settings.appearance)
            }
        }
        assertEquals(
            "非法新键回落默认 LIGHT + AMBER",
            AppAppearance(AppThemeMode.LIGHT, AppAccentId.AMBER),
            decodeSuccess("""{"version":2,"themeMode":"bogus","accent":"purple"}""").appearance,
        )
        assertEquals(
            "缺失 accent 时只解析 themeMode",
            AppAppearance(AppThemeMode.BLACK, AppAccentId.AMBER),
            decodeSuccess("""{"version":2,"themeMode":"black"}""").appearance,
        )
        assertEquals(
            "缺失 themeMode 时只解析 accent",
            AppAppearance(AppThemeMode.LIGHT, AppAccentId.MOSS),
            decodeSuccess("""{"version":2,"accent":"moss"}""").appearance,
        )
        assertEquals(
            "新键存在时优先于旧键",
            AppAppearance(AppThemeMode.DARK, AppAccentId.MOSS),
            decodeSuccess(
                """{"version":2,"themeId":"night_berry","followSystemTheme":true,"themeMode":"dark","accent":"moss"}""",
            ).appearance,
        )
        listOf("themeMode", "accent").forEach { field ->
            val failure = decodeFailure("""{"version":2,"$field":1}""")
            assertEquals(BackupDecodeError.FIELD_TYPE_ERROR, failure.errorKind)
            assertEquals(field, failure.fieldName)
        }
    }

    @Test
    fun unknown_fields_and_nested_values_are_ignored() {
        val raw = """
            {
              "version": 1,
              "themeId": "moon_bamboo",
              "futureField": {"nested": [1, 2, true, null, "x"]},
              "unknownFlag": false,
              "followSystemTheme": true
            }
        """.trimIndent()
        val settings = decodeSuccess(raw)
        assertEquals(
            AppAppearance(mode = AppThemeMode.SYSTEM, accent = AppAccentId.MOSS),
            settings.appearance,
        )
        assertEquals(AppSettings().speedScope, settings.speedScope)
    }

    @Test
    fun unsupported_or_missing_version_fails() {
        val failures = listOf(
            """{"version":3,"themeId":"zinc_light"}""",
            """{"version":0}""",
            """{"version":"1"}""",
            """{"version":"2"}""",
            """{"themeId":"zinc_light"}""",
            """{"version":null}""",
        )
        failures.forEach { raw ->
            assertTrue(decodeFailure(raw).message.contains("版本"))
        }
    }

    @Test
    fun arbitrary_versioned_json_or_library_backup_is_rejected_as_not_settings_backup() {
        listOf(
            """{"version":1,"foo":"bar"}""",
            """{"version":2,"unknown":true}""",
            """{"version":1,"items":[]}""",
            """{"version":3,"items":[{"uri":"content://media/1"}]}""",
            LibraryBackup.encode(
                listOf(LibraryBackupEntry(uri = "content://media/video/1", positionMs = 1_000L)),
            ),
        ).forEach { raw ->
            val failure = decodeFailure(raw)
            assertEquals(BackupDecodeError.NOT_SETTINGS_BACKUP, failure.errorKind)
            assertTrue(failure.message.contains("备份"))
        }
    }

    @Test
    fun malformed_json_fails_with_format_message() {
        val badInputs = listOf(
            "",
            "   ",
            "not json",
            "[]",
            "{\"version\":1",
            "{\"version\":1,}",
            "{\"version\":1} trailing",
            "{version:1}",
            "{'version':1}",
            "{\"version\":1,\"unknown\":}",
            "{\"version\":01}",
        )
        badInputs.forEach { raw ->
            assertTrue(decodeFailure(raw).message.contains("JSON") || decodeFailure(raw).message.contains("空"))
        }
    }

    @Test
    fun wrong_field_types_fail_and_name_the_field() {
        assertTrue(decodeFailure("""{"version":1,"followSystemTheme":"yes"}""").message.contains("followSystemTheme"))
        assertTrue(decodeFailure("""{"version":1,"themeId":123}""").message.contains("themeId"))
        assertTrue(decodeFailure("""{"version":1,"rememberedSpeed":"fast"}""").message.contains("rememberedSpeed"))
        assertTrue(decodeFailure("""{"version":1,"keepScreenOnVideo":1}""").message.contains("keepScreenOnVideo"))
        assertTrue(decodeFailure("""{"version":1,"speedScope":true}""").message.contains("speedScope"))
    }

    @Test
    fun legacy_and_unknown_theme_keys_fall_back_to_light_and_amber() {
        listOf("aurora", "obsidian", "amber_dusk", "jade_mist", "unknown", "").forEach { key ->
            val settings = decodeSuccess("""{"version":1,"themeId":"$key"}""")
            assertEquals(AppAppearance(AppThemeMode.LIGHT, AppAccentId.AMBER), settings.appearance)
        }
    }

    @Test
    fun missing_fields_use_documented_defaults() {
        assertEquals(AppSettings(), decodeSuccess("""{"version":1,"themeId":"zinc_light"}"""))
        assertEquals(AppSettings(), decodeSuccess("""{"version":2,"themeId":"zinc_light"}"""))
        assertTrue(decodeSuccess("""{"version":2,"themeId":"zinc_light"}""").persistentPlayerTitle)
        assertTrue(decodeSuccess("""{"version":2,"themeId":"zinc_light"}""").persistentPlayerProgress)
    }

    @Test
    fun persistent_player_title_and_progress_default_true_preserve_false_and_reject_wrong_types() {
        val defaults = decodeSuccess("""{"version":2,"themeId":"zinc_light"}""")
        assertTrue(defaults.persistentPlayerTitle)
        assertTrue(defaults.persistentPlayerProgress)
        val encoded = decodeSuccess(
            """{"version":2,"persistentPlayerTitle":false,"persistentPlayerProgress":true}""",
        )
        assertFalse(encoded.persistentPlayerTitle)
        assertTrue(encoded.persistentPlayerProgress)
        // 旧备份只有 persistentPlayerChrome：作为两个新开关的缺失回退。
        val legacyFalse = decodeSuccess("""{"version":2,"persistentPlayerChrome":false}""")
        assertFalse(legacyFalse.persistentPlayerTitle)
        assertFalse(legacyFalse.persistentPlayerProgress)
        assertTrue(
            decodeFailure("""{"version":2,"persistentPlayerTitle":"no"}""").message
                .contains("persistentPlayerTitle"),
        )
        assertTrue(
            decodeFailure("""{"version":2,"persistentPlayerProgress":"no"}""").message
                .contains("persistentPlayerProgress"),
        )
    }

    @Test
    fun seek_steps_parse_new_keys_and_fall_back_to_legacy_forward_key() {
        val decoded = decodeSuccess(
            """{"version":2,"seekForwardStepMs":15000,"seekBackwardStepMs":3000}""",
        )
        assertEquals(15_000L, decoded.seekForwardStepMs)
        assertEquals(3_000L, decoded.seekBackwardStepMs)
        val legacy = decodeSuccess("""{"version":2,"doubleTapSeekStepMs":15000}""")
        assertEquals(15_000L, legacy.seekForwardStepMs)
        assertEquals(5_000L, legacy.seekBackwardStepMs)
        assertEquals(10_000L, decodeSuccess("""{"version":2,"seekForwardStepMs":9000}""").seekForwardStepMs)
        assertEquals(5_000L, decodeSuccess("""{"version":2,"seekBackwardStepMs":9000}""").seekBackwardStepMs)
        assertTrue(
            decodeFailure("""{"version":2,"seekForwardStepMs":"fast"}""").message
                .contains("seekForwardStepMs"),
        )
        assertTrue(
            decodeFailure("""{"version":2,"seekBackwardStepMs":"slow"}""").message
                .contains("seekBackwardStepMs"),
        )
    }

    @Test
    fun out_of_range_and_unsupported_values_are_clamped_or_defaulted() {
        val raw = """
            {
              "version": 1,
              "speedScope": "bogus",
              "rememberedSpeed": 99,
              "doubleTapSeekStepMs": 12000,
              "longPressSpeed": 2.5,
              "appVolumeLevel": 9
            }
        """.trimIndent()
        val clampedHigh = decodeSuccess(raw)
        assertEquals(SpeedApplyScope.REMEMBER_GLOBALLY, clampedHigh.speedScope)
        assertEquals(4f, clampedHigh.rememberedSpeed, 0.0001f)
        assertEquals(10_000L, clampedHigh.seekForwardStepMs)
        assertEquals(5_000L, clampedHigh.seekBackwardStepMs)
        assertEquals(2f, clampedHigh.longPressSpeed, 0.0001f)
        assertEquals(3f, clampedHigh.appVolumeLevel, 0.0001f)

        val low = decodeSuccess(
            """{"version":1,"rememberedSpeed":-3,"doubleTapSeekStepMs":0.5,"longPressSpeed":1.0,"appVolumeLevel":-1}""",
        )
        assertEquals(0.25f, low.rememberedSpeed, 0.0001f)
        assertEquals(10_000L, low.seekForwardStepMs)
        assertEquals(5_000L, low.seekBackwardStepMs)
        assertEquals(2f, low.longPressSpeed, 0.0001f)
        assertEquals(0f, low.appVolumeLevel, 0.0001f)

        assertFalse(decodeSuccess("""{"version":1,"keepScreenOnVideo":false}""").keepScreenOnVideo)
        assertFalse(decodeSuccess("""{"version":1,"backgroundPlayback":false}""").backgroundPlayback)
    }

    @Test
    fun string_escapes_are_parsed_before_theme_lookup() {
        val settings = decodeSuccess("""{"version":1,"themeId":"zinc_light"}""")
        assertEquals(AppAppearance(AppThemeMode.LIGHT, AppAccentId.AMBER), settings.appearance)
        val legacy = decodeSuccess("""{"version":1,"themeId":"paper/cinnabar"}""")
        assertEquals(AppAppearance(AppThemeMode.LIGHT, AppAccentId.AMBER), legacy.appearance)
    }

    @Test
    fun app_language_is_optional_defaults_to_system_and_rejects_wrong_types() {
        assertEquals(
            AppLanguage.SYSTEM,
            decodeSuccess("""{"version":2,"themeId":"zinc_light"}""").appLanguage,
        )
        assertEquals(
            AppLanguage.SYSTEM,
            decodeSuccess("""{"version":1,"themeId":"zinc_light"}""").appLanguage,
        )
        assertEquals(
            AppLanguage.ENGLISH,
            decodeSuccess("""{"version":2,"appLanguage":"en"}""").appLanguage,
        )
        assertEquals(
            AppLanguage.CHINESE,
            decodeSuccess("""{"version":2,"appLanguage":"zh"}""").appLanguage,
        )
        assertEquals(
            AppLanguage.SYSTEM,
            decodeSuccess("""{"version":2,"appLanguage":"system"}""").appLanguage,
        )
        assertEquals(
            AppLanguage.SYSTEM,
            decodeSuccess("""{"version":2,"appLanguage":"bogus"}""").appLanguage,
        )
        val typeError = decodeFailure("""{"version":2,"appLanguage":1}""")
        assertEquals(BackupDecodeError.FIELD_TYPE_ERROR, typeError.errorKind)
        assertEquals("appLanguage", typeError.fieldName)
    }

    @Test
    fun files_over_size_limit_are_rejected() {
        val oversized = "{\"version\":1,\"padding\":\"" + "a".repeat(AppSettingsBackup.MAX_BYTES) + "\"}"
        assertTrue(decodeFailure(oversized).message.contains("64KB"))
    }

    @Test
    fun decode_failures_expose_structured_error_kinds() {
        assertEquals(
            BackupDecodeError.EMPTY,
            decodeFailure("   ").errorKind,
        )
        val oversized = "{\"version\":1,\"padding\":\"" + "a".repeat(AppSettingsBackup.MAX_BYTES) + "\"}"
        assertEquals(
            BackupDecodeError.FILE_TOO_LARGE,
            decodeFailure(oversized).errorKind,
        )
        assertEquals(
            BackupDecodeError.INVALID_JSON,
            decodeFailure("not json").errorKind,
        )
        assertEquals(
            BackupDecodeError.UNSUPPORTED_VERSION,
            decodeFailure("""{"version":3}""").errorKind,
        )
        val typeError = decodeFailure("""{"version":2,"fontScale":"large"}""")
        assertEquals(BackupDecodeError.FIELD_TYPE_ERROR, typeError.errorKind)
        assertEquals("fontScale", typeError.fieldName)
    }
}
