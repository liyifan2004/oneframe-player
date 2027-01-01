/*
[INPUT]: 依赖 JUnit 4、主源码 data.AppSettingsRepository/AppPreferences/PreferenceFile/PreferenceEditor/AppSettingsRepository 键常量、domain（AppSettings、SettingsCodec、各枚举与 Policy）与 util.AppLog/AppLogWriter
[OUTPUT]: 导出 AppSettingsRepositoryTest（空后端默认值、非法存储值读取回退、全部 setter 写库与 StateFlow 更新（含逐秒位移开关、全屏旋转过渡、倍速保持音高、临时倍速引导计数与 resetSpeedGestureGuide 归零、增强动效与长动效开关重建仓库后保持）、applyBackup 清洗与语言同步、resetToDefaults 清空与失败保留、读写异常记录 AppLog 并安全降级，8 个用例）
[POS]: test/data 的设置仓库纯 JVM 单测。经 AppPreferences 可注入内存假后端与语言同步观察器驱动真实 AppSettingsRepository，锁定设置解析回退、逐秒位移/旋转过渡/倍速保持音高/引导计数持久化、备份清洗、恢复默认、语言小文件同步调用时机与异常降级。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppAppearancePolicy
import com.liyifan.oneframe.domain.AppIconStyle
import com.liyifan.oneframe.domain.AppLanguage
import com.liyifan.oneframe.domain.AppSettings
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.EqualizerPreset
import com.liyifan.oneframe.domain.PlayerOrientationOption
import com.liyifan.oneframe.domain.RotationTransition
import com.liyifan.oneframe.domain.SettingsCodec
import com.liyifan.oneframe.domain.SpeedApplyScope
import com.liyifan.oneframe.domain.SubtitleBackground
import com.liyifan.oneframe.domain.SubtitlePosition
import com.liyifan.oneframe.domain.SubtitleSize
import com.liyifan.oneframe.domain.SubtitleTextColor
import com.liyifan.oneframe.util.AppLog
import com.liyifan.oneframe.util.AppLogWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSettingsRepositoryTest {
    private class FakeEditor(private val file: FakePreferenceFile) : PreferenceEditor {
        private val mutations = mutableListOf<(MutableMap<String, Any>) -> Unit>()
        private var clearRequested = false

        override fun putString(key: String, value: String): PreferenceEditor {
            mutations += { values -> values[key] = value }
            return this
        }

        override fun putBoolean(key: String, value: Boolean): PreferenceEditor {
            mutations += { values -> values[key] = value }
            return this
        }

        override fun putLong(key: String, value: Long): PreferenceEditor {
            mutations += { values -> values[key] = value }
            return this
        }

        override fun putInt(key: String, value: Int): PreferenceEditor {
            mutations += { values -> values[key] = value }
            return this
        }

        override fun putFloat(key: String, value: Float): PreferenceEditor {
            mutations += { values -> values[key] = value }
            return this
        }

        override fun putStringSet(key: String, value: Set<String>): PreferenceEditor {
            mutations += { values -> values[key] = value }
            return this
        }

        override fun remove(key: String): PreferenceEditor {
            mutations += { values -> values.remove(key) }
            return this
        }

        override fun clear(): PreferenceEditor {
            clearRequested = true
            return this
        }

        override fun apply() {
            file.applyCount++
            file.applyError?.let { throw it }
            commitMutations()
        }

        override fun commit(): Boolean {
            file.commitCount++
            file.commitError?.let { throw it }
            if (!file.commitResult) return false
            commitMutations()
            return true
        }

        private fun commitMutations() {
            if (clearRequested) file.values.clear()
            for (mutation in mutations) mutation(file.values)
        }
    }

    private class FakePreferenceFile : PreferenceFile {
        val values = mutableMapOf<String, Any>()
        var readError: Exception? = null
        var editError: Exception? = null
        var applyError: Exception? = null
        var commitError: Exception? = null
        var commitResult: Boolean = true
        var applyCount = 0
        var commitCount = 0

        private fun <T> throwingAware(block: () -> T): T {
            readError?.let { throw it }
            return block()
        }

        override fun getString(key: String, defaultValue: String?): String? = throwingAware { values[key] as? String ?: defaultValue }

        override fun getBoolean(key: String, defaultValue: Boolean): Boolean = throwingAware { values[key] as? Boolean ?: defaultValue }

        override fun getLong(key: String, defaultValue: Long): Long = throwingAware { values[key] as? Long ?: defaultValue }

        override fun getInt(key: String, defaultValue: Int): Int = throwingAware { values[key] as? Int ?: defaultValue }

        override fun getFloat(key: String, defaultValue: Float): Float = throwingAware { values[key] as? Float ?: defaultValue }

        override fun contains(key: String): Boolean = throwingAware { values.containsKey(key) }

        override fun all(): Map<String, Any?> = throwingAware { values.toMap() }

        override fun edit(): PreferenceEditor {
            editError?.let { throw it }
            return FakeEditor(this)
        }
    }

    private fun repository(
        file: FakePreferenceFile,
        synced: MutableList<AppLanguage> = mutableListOf(),
    ): AppSettingsRepository = AppSettingsRepository(
        preferences = AppPreferences(fileProvider = { file }, tag = "AppSettingsRepositoryTest"),
        languageSync = { language -> synced += language },
    )

    @Test
    fun empty_backend_yields_defaults_and_syncs_default_language() {
        val file = FakePreferenceFile()
        val synced = mutableListOf<AppLanguage>()
        val repository = repository(file, synced)

        assertEquals(AppSettings(), repository.snapshot())
        assertTrue(repository.snapshot().persistentPlayerProgress)
        assertEquals(listOf(AppLanguage.SYSTEM), synced)
    }

    @Test
    fun speed_scope_persistence_global_survives_reopen_and_current_media_does_not() {
        val file = FakePreferenceFile()
        val repository = repository(file)
        assertEquals(1f, repository.snapshot().rememberedSpeed, 0.0001f)
        repository.setSpeedScope(SpeedApplyScope.REMEMBER_GLOBALLY)
        val globalUpdate = com.liyifan.oneframe.domain.SpeedScopePolicy.resolveManualSpeedUpdate(
            scope = SpeedApplyScope.REMEMBER_GLOBALLY,
            requestedSpeed = 1.75f,
        )
        globalUpdate.rememberedSpeed?.let(repository::setRememberedSpeed)
        assertEquals(1.75f, repository.snapshot().rememberedSpeed, 0.0001f)
        assertEquals(1.75f, file.values[AppSettingsRepository.KEY_REMEMBERED_SPEED] as Float, 0.0001f)

        // 重开 App：用同一偏好文件重建仓库仍读回全局倍速，并用于下一个视频。
        val reopened = repository(file)
        assertEquals(1.75f, reopened.snapshot().rememberedSpeed, 0.0001f)
        assertEquals(
            1.75f,
            com.liyifan.oneframe.domain.SpeedScopePolicy.speedForNewMedia(
                reopened.snapshot().speedScope,
                reopened.snapshot().rememberedSpeed,
            ),
            0.0001f,
        )

        // 仅当前媒体：调整只作用于当前项，不覆盖持久值；切到下一个视频回到 1x。
        reopened.setSpeedScope(SpeedApplyScope.CURRENT_MEDIA)
        val currentUpdate = com.liyifan.oneframe.domain.SpeedScopePolicy.resolveManualSpeedUpdate(
            scope = SpeedApplyScope.CURRENT_MEDIA,
            requestedSpeed = 0.5f,
        )
        currentUpdate.rememberedSpeed?.let(reopened::setRememberedSpeed)
        assertEquals(1.75f, reopened.snapshot().rememberedSpeed, 0.0001f)
        assertEquals(
            1f,
            com.liyifan.oneframe.domain.SpeedScopePolicy.speedForNewMedia(
                reopened.snapshot().speedScope,
                reopened.snapshot().rememberedSpeed,
            ),
            0.0001f,
        )
    }

    @Test
    fun invalid_persisted_values_fall_back_and_valid_values_are_restored() {
        val file = FakePreferenceFile()
        file.values[AppAppearancePolicy.KEY_THEME_MODE] = "legacy_unknown"
        file.values[AppAppearancePolicy.KEY_ACCENT] = "legacy_unknown"
        file.values[AppSettingsRepository.KEY_SPEED_SCOPE] = "bogus"
        file.values[AppSettingsRepository.KEY_REMEMBERED_SPEED] = 99f
        file.values[SettingsCodec.KEY_SEEK_FORWARD_STEP_MS] = 12_000L
        file.values[SettingsCodec.KEY_SEEK_BACKWARD_STEP_MS] = 15_000L
        file.values[SettingsCodec.KEY_GESTURE_HORIZONTAL_SEEK_ENABLED] = false
        file.values[SettingsCodec.KEY_GESTURE_STEP_SEEK_ENABLED] = false
        file.values[SettingsCodec.KEY_ROTATION_TRANSITION] = "instant"
        file.values[SettingsCodec.KEY_SPEED_PRESERVE_PITCH] = false
        file.values[SettingsCodec.KEY_SPEED_GESTURE_GUIDE_COUNT] = 2
        file.values[SettingsCodec.KEY_HAPTICS_ENABLED] = false
        file.values[AppSettingsRepository.KEY_KEEP_SCREEN_ON] = false
        file.values[AppSettingsRepository.KEY_BACKGROUND_PLAYBACK] = false
        file.values[AppSettingsRepository.KEY_LONG_PRESS_SPEED] = 2.5f
        file.values[AppSettingsRepository.KEY_APP_VOLUME] = 9f
        file.values[AppSettingsRepository.KEY_PREFERRED_AUDIO_LANGUAGE] = "xx"
        file.values[AppSettingsRepository.KEY_PREFERRED_SUBTITLE_LANGUAGE] = "zh-Hans"
        file.values[AppSettingsRepository.KEY_RESUME_REWIND_SECONDS] = 7
        file.values[SettingsCodec.KEY_OFFLINE_MODE] = true
        file.values[SettingsCodec.KEY_INCOGNITO_PLAYBACK] = true
        file.values[SettingsCodec.KEY_AUTO_PIP_ENABLED] = true
        file.values[SettingsCodec.KEY_AUTO_PLAY_NEXT] = false
        file.values[SettingsCodec.KEY_PERSISTENT_PLAYER_PROGRESS] = true
        file.values[SettingsCodec.KEY_AB_REPEAT_ENABLED] = true
        file.values[SettingsCodec.KEY_APP_ICON_STYLE] = "inverted"
        file.values[SettingsCodec.KEY_SUBTITLE_SIZE] = "xlarge"
        file.values[SettingsCodec.KEY_SUBTITLE_POSITION] = "high"
        file.values[SettingsCodec.KEY_SUBTITLE_BACKGROUND] = "solid"
        file.values[SettingsCodec.KEY_SUBTITLE_TEXT_COLOR] = "green"
        file.values[SettingsCodec.KEY_FONT_SCALE] = 0.5f
        file.values[SettingsCodec.KEY_EQUALIZER_ENABLED] = true
        file.values[SettingsCodec.KEY_EQUALIZER_PRESET] = "rock"
        file.values[SettingsCodec.KEY_EQUALIZER_BANDS] = "99,-99,0,1,-1"
        file.values[SettingsCodec.KEY_PLAYER_ORIENTATION] = "landscape"
        file.values[SettingsCodec.KEY_APP_LANGUAGE] = "zh"
        val synced = mutableListOf<AppLanguage>()

        val settings = repository(file, synced).snapshot()

        assertEquals(AppAppearance(AppThemeMode.LIGHT, AppAccentId.AMBER), settings.appearance)
        assertEquals(SpeedApplyScope.REMEMBER_GLOBALLY, settings.speedScope)
        assertEquals(4f, settings.rememberedSpeed, 0.0001f)
        assertEquals(10_000L, settings.seekForwardStepMs)
        assertEquals(15_000L, settings.seekBackwardStepMs)
        assertFalse(settings.gestureHorizontalSeekEnabled)
        assertFalse(settings.gestureStepSeekEnabled)
        assertEquals(RotationTransition.INSTANT, settings.rotationTransition)
        assertFalse(settings.speedPreservePitch)
        assertEquals(2, settings.speedGestureGuideCount)
        assertTrue(settings.gestureDoubleTapSeekEnabled)
        assertTrue(settings.gestureLongPressSpeedEnabled)
        assertFalse(settings.hapticsEnabled)
        assertFalse(settings.keepScreenOnVideo)
        assertFalse(settings.backgroundPlayback)
        assertEquals(2f, settings.longPressSpeed, 0.0001f)
        assertEquals(3f, settings.appVolumeLevel, 0.0001f)
        assertEquals("", settings.preferredAudioLanguage)
        assertEquals("zh", settings.preferredSubtitleLanguage)
        assertEquals(0, settings.resumeRewindSeconds)
        assertTrue(settings.offlineMode)
        assertTrue(settings.incognitoPlayback)
        assertTrue(settings.autoPipEnabled)
        assertFalse(settings.autoPlayNext)
        assertTrue(settings.persistentPlayerProgress)
        assertTrue(settings.abRepeatEnabled)
        assertEquals(AppIconStyle.INVERTED, settings.appIconStyle)
        assertEquals(SubtitleSize.XLARGE, settings.subtitleSize)
        assertEquals(SubtitlePosition.HIGH, settings.subtitlePosition)
        assertEquals(SubtitleBackground.SOLID, settings.subtitleBackground)
        assertEquals(SubtitleTextColor.GREEN, settings.subtitleTextColor)
        assertEquals(1.0f, settings.fontScale, 0.0001f)
        assertTrue(settings.equalizerEnabled)
        assertEquals(EqualizerPreset.ROCK, settings.equalizerPreset)
        assertEquals(listOf(15, -15, 0, 1, -1), settings.equalizerBandValues)
        assertEquals(PlayerOrientationOption.LANDSCAPE, settings.playerOrientation)
        assertEquals(AppLanguage.CHINESE, settings.appLanguage)
        assertEquals(listOf(AppLanguage.CHINESE), synced)
    }

    @Test
    fun unknown_enum_keys_fall_back_to_defaults() {
        val file = FakePreferenceFile()
        file.values[SettingsCodec.KEY_APP_ICON_STYLE] = "bogus"
        file.values[SettingsCodec.KEY_SUBTITLE_SIZE] = "huge"
        file.values[SettingsCodec.KEY_SUBTITLE_POSITION] = "top"
        file.values[SettingsCodec.KEY_SUBTITLE_BACKGROUND] = "glass"
        file.values[SettingsCodec.KEY_SUBTITLE_TEXT_COLOR] = "pink"
        file.values[SettingsCodec.KEY_EQUALIZER_PRESET] = "unknown"
        file.values[SettingsCodec.KEY_EQUALIZER_BANDS] = "1,2"
        file.values[SettingsCodec.KEY_PLAYER_ORIENTATION] = "sideways"
        file.values[SettingsCodec.KEY_APP_LANGUAGE] = "klingon"
        file.values[SettingsCodec.KEY_ROTATION_TRANSITION] = "fade"
        file.values[SettingsCodec.KEY_SPEED_GESTURE_GUIDE_COUNT] = -1
        file.values[SettingsCodec.KEY_PERSISTENT_PLAYER_PROGRESS] = false

        val settings = repository(file).snapshot()

        assertEquals(RotationTransition.SMOOTH, settings.rotationTransition)
        assertFalse(settings.persistentPlayerProgress)
        assertEquals(0, settings.speedGestureGuideCount)
        assertEquals(AppIconStyle.BLACK_FRAME, settings.appIconStyle)
        assertEquals(SubtitleSize.STANDARD, settings.subtitleSize)
        assertEquals(SubtitlePosition.STANDARD, settings.subtitlePosition)
        assertEquals(SubtitleBackground.SEMI, settings.subtitleBackground)
        assertEquals(SubtitleTextColor.WHITE, settings.subtitleTextColor)
        assertEquals(EqualizerPreset.FLAT, settings.equalizerPreset)
        assertEquals(listOf(0, 0, 0, 0, 0), settings.equalizerBandValues)
        assertEquals(PlayerOrientationOption.AUTO, settings.playerOrientation)
        assertEquals(AppLanguage.SYSTEM, settings.appLanguage)
    }

    @Test
    fun setters_update_state_flow_persist_values_and_sync_language_only_on_change() {
        val file = FakePreferenceFile()
        val synced = mutableListOf<AppLanguage>()
        val repository = repository(file, synced)

        repository.setAppearance(AppAppearance(AppThemeMode.SYSTEM, AppAccentId.BERRY))
        repository.setSpeedScope(SpeedApplyScope.CURRENT_MEDIA)
        repository.setRememberedSpeed(1.75f)
        repository.setSeekForwardStepMs(30_000L)
        repository.setSeekBackwardStepMs(1_000L)
        repository.setGestureHorizontalSeekEnabled(false)
        repository.setGestureDoubleTapSeekEnabled(false)
        repository.setGestureLongPressSpeedEnabled(false)
        repository.setGestureStepSeekEnabled(false)
        repository.setRotationTransition(RotationTransition.INSTANT)
        repository.setSpeedPreservePitch(false)
        repository.setSpeedGestureGuideCount(3)
        repository.setHapticsEnabled(false)
        repository.setKeepScreenOnVideo(false)
        repository.setBackgroundPlayback(false)
        repository.setLongPressSpeed(3f)
        repository.setAppVolumeLevel(1.5f)
        repository.setPreferredAudioLanguage("ja")
        repository.setPreferredSubtitleLanguage("en")
        repository.setResumeRewindSeconds(5)
        repository.setOfflineMode(true)
        repository.setIncognitoPlayback(true)
        repository.setAutoPipEnabled(true)
        repository.setAutoPlayNext(false)
        repository.setPersistentPlayerProgress(false)
        repository.setAbRepeatEnabled(true)
        repository.setAppIconStyle(AppIconStyle.DEFAULT)
        repository.setSubtitleSize(SubtitleSize.LARGE)
        repository.setSubtitlePosition(SubtitlePosition.LOW)
        repository.setSubtitleBackground(SubtitleBackground.OUTLINE)
        repository.setSubtitleTextColor(SubtitleTextColor.YELLOW)
        repository.setFontScale(1.15f)
        repository.saveEqualizerState(
            enabled = true,
            preset = EqualizerPreset.CUSTOM,
            values = listOf(0, 4, -1, 2, 3),
        )
        repository.setPlayerOrientation(PlayerOrientationOption.PORTRAIT)
        repository.setAppLanguage(AppLanguage.ENGLISH)

        val settings = repository.snapshot()
        assertEquals(AppAppearance(AppThemeMode.SYSTEM, AppAccentId.BERRY), settings.appearance)
        assertEquals(SpeedApplyScope.CURRENT_MEDIA, settings.speedScope)
        assertEquals(1.75f, settings.rememberedSpeed, 0.0001f)
        assertEquals(30_000L, settings.seekForwardStepMs)
        assertEquals(1_000L, settings.seekBackwardStepMs)
        assertFalse(settings.gestureHorizontalSeekEnabled)
        assertFalse(settings.gestureDoubleTapSeekEnabled)
        assertFalse(settings.gestureLongPressSpeedEnabled)
        assertFalse(settings.gestureStepSeekEnabled)
        assertEquals(RotationTransition.INSTANT, settings.rotationTransition)
        assertFalse(settings.speedPreservePitch)
        assertEquals(3, settings.speedGestureGuideCount)
        assertFalse(settings.hapticsEnabled)
        assertFalse(settings.keepScreenOnVideo)
        assertFalse(settings.backgroundPlayback)
        assertEquals(3f, settings.longPressSpeed, 0.0001f)
        assertEquals(1.5f, settings.appVolumeLevel, 0.0001f)
        assertEquals("ja", settings.preferredAudioLanguage)
        assertEquals("en", settings.preferredSubtitleLanguage)
        assertEquals(5, settings.resumeRewindSeconds)
        assertTrue(settings.offlineMode)
        assertTrue(settings.incognitoPlayback)
        assertTrue(settings.autoPipEnabled)
        assertFalse(settings.autoPlayNext)
        assertFalse(settings.persistentPlayerProgress)
        assertTrue(settings.abRepeatEnabled)
        assertEquals(AppIconStyle.DEFAULT, settings.appIconStyle)
        assertEquals(SubtitleSize.LARGE, settings.subtitleSize)
        assertEquals(SubtitlePosition.LOW, settings.subtitlePosition)
        assertEquals(SubtitleBackground.OUTLINE, settings.subtitleBackground)
        assertEquals(SubtitleTextColor.YELLOW, settings.subtitleTextColor)
        assertEquals(1.15f, settings.fontScale, 0.0001f)
        assertTrue(settings.equalizerEnabled)
        assertEquals(EqualizerPreset.CUSTOM, settings.equalizerPreset)
        assertEquals(listOf(0, 4, -1, 2, 3), settings.equalizerBandValues)
        assertEquals(PlayerOrientationOption.PORTRAIT, settings.playerOrientation)
        assertEquals(AppLanguage.ENGLISH, settings.appLanguage)
        assertEquals(listOf(AppLanguage.SYSTEM, AppLanguage.ENGLISH), synced)
        assertEquals("system", file.values[AppAppearancePolicy.KEY_THEME_MODE])
        assertEquals("berry", file.values[AppAppearancePolicy.KEY_ACCENT])
        assertEquals("current_media", file.values[AppSettingsRepository.KEY_SPEED_SCOPE])
        assertEquals("en", file.values[SettingsCodec.KEY_APP_LANGUAGE])
        assertEquals("0,4,-1,2,3", file.values[SettingsCodec.KEY_EQUALIZER_BANDS])
        assertEquals(1.15f, file.values[SettingsCodec.KEY_FONT_SCALE])
        assertEquals("portrait", file.values[SettingsCodec.KEY_PLAYER_ORIENTATION])
        assertEquals(false, file.values[SettingsCodec.KEY_GESTURE_STEP_SEEK_ENABLED])
        assertEquals("instant", file.values[SettingsCodec.KEY_ROTATION_TRANSITION])
        assertEquals(false, file.values[SettingsCodec.KEY_SPEED_PRESERVE_PITCH])
        assertEquals(3, file.values[SettingsCodec.KEY_SPEED_GESTURE_GUIDE_COUNT])

        repository.setSpeedGestureGuideCount(-1)
        assertEquals(0, repository.snapshot().speedGestureGuideCount)
        repository.setSpeedGestureGuideCount(5)
        repository.resetSpeedGestureGuide()
        assertEquals(0, repository.snapshot().speedGestureGuideCount)
        assertEquals(0, file.values[SettingsCodec.KEY_SPEED_GESTURE_GUIDE_COUNT])

        repository.setAppLanguage(AppLanguage.ENGLISH)
        assertEquals(listOf(AppLanguage.SYSTEM, AppLanguage.ENGLISH), synced)
    }

    @Test
    fun motion_option_switches_persist_and_survive_repository_recreation() {
        val file = FakePreferenceFile()
        val repository = repository(file)
        assertFalse(repository.snapshot().enhancedMotionEnabled)
        assertFalse(repository.snapshot().longMotionEnabled)

        repository.setEnhancedMotionEnabled(true)
        assertTrue(repository.snapshot().enhancedMotionEnabled)
        assertFalse(repository.snapshot().longMotionEnabled)
        assertEquals(true, file.values[SettingsCodec.KEY_ENHANCED_MOTION_ENABLED])
        assertEquals(false, file.values[SettingsCodec.KEY_LONG_MOTION_ENABLED])

        repository.setLongMotionEnabled(true)
        assertEquals(true, file.values[SettingsCodec.KEY_LONG_MOTION_ENABLED])

        val reopened = repository(file)
        assertTrue("重建仓库（模拟杀进程重进）后增强动效保持开启", reopened.snapshot().enhancedMotionEnabled)
        assertTrue("重建仓库（模拟杀进程重进）后长动效保持开启", reopened.snapshot().longMotionEnabled)

        reopened.setEnhancedMotionEnabled(false)
        reopened.setLongMotionEnabled(false)
        val closedAgain = repository(file)
        assertFalse(closedAgain.snapshot().enhancedMotionEnabled)
        assertFalse(closedAgain.snapshot().longMotionEnabled)
    }

    @Test
    fun legacy_theme_keys_migrate_to_new_appearance_keys_on_read() {
        val file = FakePreferenceFile()
        file.values[AppAppearancePolicy.KEY_LEGACY_THEME_ID] = "night_berry"
        file.values[AppAppearancePolicy.KEY_LEGACY_FOLLOW_SYSTEM_THEME] = true

        val repository = repository(file)

        assertEquals(
            AppAppearance(AppThemeMode.SYSTEM, AppAccentId.BERRY),
            repository.snapshot().appearance,
        )
        assertEquals("system", file.values[AppAppearancePolicy.KEY_THEME_MODE])
        assertEquals("berry", file.values[AppAppearancePolicy.KEY_ACCENT])
        assertEquals("night_berry", file.values[AppAppearancePolicy.KEY_LEGACY_THEME_ID])
        assertEquals(true, file.values[AppAppearancePolicy.KEY_LEGACY_FOLLOW_SYSTEM_THEME])
        assertEquals("旧键迁移后读取新键不再覆盖", repository.snapshot().appearance, repository(file).snapshot().appearance)
    }

    @Test
    fun applyBackup_sanitizes_persists_and_syncs_changed_language_only() {
        val file = FakePreferenceFile()
        val synced = mutableListOf<AppLanguage>()
        val repository = repository(file, synced)

        repository.applyBackup(
            AppSettings(
                appearance = AppAppearance(AppThemeMode.SYSTEM, AppAccentId.AMBER),
                speedScope = SpeedApplyScope.CURRENT_MEDIA,
                rememberedSpeed = 99f,
                seekForwardStepMs = 12_000L,
                seekBackwardStepMs = 1_000L,
                gestureHorizontalSeekEnabled = false,
                gestureStepSeekEnabled = false,
                rotationTransition = RotationTransition.INSTANT,
                speedPreservePitch = false,
                speedGestureGuideCount = 4,
                hapticsEnabled = false,
                keepScreenOnVideo = false,
                backgroundPlayback = false,
                longPressSpeed = 1f,
                appVolumeLevel = 9f,
                preferredAudioLanguage = "xx",
                preferredSubtitleLanguage = "eng",
                resumeRewindSeconds = 7,
                offlineMode = true,
                incognitoPlayback = true,
                autoPipEnabled = true,
                autoPlayNext = false,
                persistentPlayerProgress = false,
                abRepeatEnabled = true,
                appIconStyle = AppIconStyle.INVERTED,
                subtitleSize = SubtitleSize.XLARGE,
                subtitlePosition = SubtitlePosition.HIGH,
                subtitleBackground = SubtitleBackground.SOLID,
                subtitleTextColor = SubtitleTextColor.GREEN,
                fontScale = 0.5f,
                equalizerEnabled = true,
                equalizerPreset = EqualizerPreset.BASS_BOOST,
                equalizerBandValues = listOf(1, 2),
                playerOrientation = PlayerOrientationOption.PORTRAIT,
                appLanguage = AppLanguage.CHINESE,
            ),
        )

        val applied = repository.snapshot()
        assertEquals(AppAppearance(AppThemeMode.SYSTEM, AppAccentId.AMBER), applied.appearance)
        assertEquals(SpeedApplyScope.CURRENT_MEDIA, applied.speedScope)
        assertEquals(4f, applied.rememberedSpeed, 0.0001f)
        assertEquals(10_000L, applied.seekForwardStepMs)
        assertEquals(1_000L, applied.seekBackwardStepMs)
        assertFalse(applied.gestureHorizontalSeekEnabled)
        assertFalse(applied.gestureStepSeekEnabled)
        assertEquals(RotationTransition.INSTANT, applied.rotationTransition)
        assertFalse(applied.speedPreservePitch)
        assertEquals(4, applied.speedGestureGuideCount)
        assertFalse(applied.hapticsEnabled)
        assertFalse(applied.keepScreenOnVideo)
        assertFalse(applied.backgroundPlayback)
        assertEquals(2f, applied.longPressSpeed, 0.0001f)
        assertEquals(3f, applied.appVolumeLevel, 0.0001f)
        assertEquals("", applied.preferredAudioLanguage)
        assertEquals("en", applied.preferredSubtitleLanguage)
        assertEquals(0, applied.resumeRewindSeconds)
        assertTrue(applied.offlineMode)
        assertTrue(applied.incognitoPlayback)
        assertTrue(applied.autoPipEnabled)
        assertFalse(applied.autoPlayNext)
        assertFalse(applied.persistentPlayerProgress)
        assertTrue(applied.abRepeatEnabled)
        assertEquals(AppIconStyle.INVERTED, applied.appIconStyle)
        assertEquals(SubtitleSize.XLARGE, applied.subtitleSize)
        assertEquals(SubtitlePosition.HIGH, applied.subtitlePosition)
        assertEquals(SubtitleBackground.SOLID, applied.subtitleBackground)
        assertEquals(SubtitleTextColor.GREEN, applied.subtitleTextColor)
        assertEquals(1.0f, applied.fontScale, 0.0001f)
        assertTrue(applied.equalizerEnabled)
        assertEquals(EqualizerPreset.BASS_BOOST, applied.equalizerPreset)
        assertEquals(listOf(0, 0, 0, 0, 0), applied.equalizerBandValues)
        assertEquals(PlayerOrientationOption.PORTRAIT, applied.playerOrientation)
        assertEquals(AppLanguage.CHINESE, applied.appLanguage)
        assertEquals(listOf(AppLanguage.SYSTEM, AppLanguage.CHINESE), synced)
        assertEquals("en", file.values[AppSettingsRepository.KEY_PREFERRED_SUBTITLE_LANGUAGE])
        assertEquals("zh", file.values[SettingsCodec.KEY_APP_LANGUAGE])
        assertEquals("system", file.values[AppAppearancePolicy.KEY_THEME_MODE])
        assertEquals("amber", file.values[AppAppearancePolicy.KEY_ACCENT])
        assertEquals(false, file.values[SettingsCodec.KEY_GESTURE_STEP_SEEK_ENABLED])
        assertEquals("instant", file.values[SettingsCodec.KEY_ROTATION_TRANSITION])
        assertEquals(false, file.values[SettingsCodec.KEY_SPEED_PRESERVE_PITCH])
        assertEquals(4, file.values[SettingsCodec.KEY_SPEED_GESTURE_GUIDE_COUNT])

        repository.applyBackup(
            AppSettings(
                appearance = AppAppearance(AppThemeMode.DARK, AppAccentId.MOSS),
                appLanguage = AppLanguage.CHINESE,
            ),
        )
        assertEquals(AppAppearance(AppThemeMode.DARK, AppAccentId.MOSS), repository.snapshot().appearance)
        assertEquals(listOf(AppLanguage.SYSTEM, AppLanguage.CHINESE), synced)
    }

    @Test
    fun resetToDefaults_clears_preferences_restores_defaults_and_syncs_system() {
        val file = FakePreferenceFile()
        val synced = mutableListOf<AppLanguage>()
        val repository = repository(file, synced)
        repository.setAppearance(AppAppearance(AppThemeMode.DARK, AppAccentId.BERRY))
        repository.setAppLanguage(AppLanguage.ENGLISH)
        assertTrue(file.values.isNotEmpty())

        assertTrue(repository.resetToDefaults())

        assertEquals(AppSettings(), repository.snapshot())
        assertTrue(file.values.isEmpty())
        assertEquals(1, file.commitCount)
        assertEquals(listOf(AppLanguage.SYSTEM, AppLanguage.ENGLISH, AppLanguage.SYSTEM), synced)

        repository.setAppearance(AppAppearance(AppThemeMode.LIGHT, AppAccentId.BERRY))
        file.commitResult = false
        assertFalse(repository.resetToDefaults())
        assertEquals(AppAppearance(AppThemeMode.LIGHT, AppAccentId.BERRY), repository.snapshot().appearance)
        assertEquals(listOf(AppLanguage.SYSTEM, AppLanguage.ENGLISH, AppLanguage.SYSTEM), synced)
    }

    @Test
    fun read_and_write_failures_fall_back_and_log_without_crashing() {
        val logged = mutableListOf<String>()
        AppLog.installWriterForTest(AppLogWriter { _, _, message, _ -> logged += message })
        try {
            val file = FakePreferenceFile()
            val synced = mutableListOf<AppLanguage>()
            file.readError = IllegalStateException("read boom")
            val repository = repository(file, synced)
            assertEquals(AppSettings(), repository.snapshot())
            assertEquals(listOf(AppLanguage.SYSTEM), synced)
            assertTrue(logged.any { it.contains("读取偏好失败 key=theme_mode") })

            logged.clear()
            file.readError = null
            file.applyError = IllegalStateException("apply boom")
            repository.setAppearance(AppAppearance(AppThemeMode.DARK, AppAccentId.AMBER))
            assertEquals(
                AppAppearance(AppThemeMode.DARK, AppAccentId.AMBER),
                repository.snapshot().appearance,
            )
            assertTrue(logged.any { it.contains("保存应用设置失败") })

            logged.clear()
            file.applyError = null
            file.commitError = IllegalStateException("commit boom")
            assertFalse(repository.resetToDefaults())
            assertEquals(
                AppAppearance(AppThemeMode.DARK, AppAccentId.AMBER),
                repository.snapshot().appearance,
            )
            assertTrue(logged.any { it.contains("清空应用设置失败") })
        } finally {
            AppLog.installWriterForTest(null)
        }
    }
}
