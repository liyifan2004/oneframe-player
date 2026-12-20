/*
[INPUT]: 依赖 android.content.Context、kotlinx.coroutines.flow、util.AppLog、同包 AppLanguageStore 与 AppPreferences；依赖 domain.AppSettings、SettingsCodec、AppThemeId、SpeedApplyScope、PlaybackSpeedPolicy、RotationTransition、SubtitleSize、SubtitlePosition、SubtitleBackground、SubtitleTextColor、FontScalePolicy、AudioEqualizerPolicy、EqualizerPreset、PlayerOrientationOption、PlayerOrientationPolicy、AppLanguage、AppLanguagePolicy
[OUTPUT]: 导出 AppSettingsRepository（设置读写与 StateFlow 观察，含主题、跟随系统深浅、倍速、长按倍速、双击步长、横向滑动调进度/双击快进快退/长按临时倍速三个播放手势开关、单击后长按逐秒位移开关、全屏旋转过渡、倍速保持音高、临时倍速引导计数、触觉反馈开关、亮屏、后台播放、应用内音量、首选音轨/字幕语言、续播回退秒数、仅离线模式、无痕播放、自动画中画、播完自动下一集、字幕大小、字幕位置、字幕背景、字幕文字颜色、字体大小、均衡器启用/预设/5 段增益、播放器屏幕方向与应用语言；setGestureHorizontalSeekEnabled、setGestureDoubleTapSeekEnabled、setGestureLongPressSpeedEnabled、setGestureStepSeekEnabled、setRotationTransition、setSpeedPreservePitch、setSpeedGestureGuideCount、resetSpeedGestureGuide、setHapticsEnabled、setOfflineMode、setIncognitoPlayback、setAutoPipEnabled、setAutoPlayNext、setSubtitleSize、setSubtitlePosition、setSubtitleBackground、setSubtitleTextColor、setFontScale、setEqualizerEnabled、setEqualizerPreset、setEqualizerBandValues、saveEqualizerState、setPlayerOrientation、setAbRepeatEnabled、setAppLanguage，snapshot 读取当前设置，applyBackup 经 SettingsCodec 清洗后整体写入 SharedPreferences 与 StateFlow，resetToDefaults 清空 app_settings 与轻量语言文件并回写默认 AppSettings 返回是否成功（清空异常记录 AppLog 并返回 false）；伴生对象 readPersistedAppLanguage(context) 委托 AppLanguageStore.current 轻量读取持久化应用语言并异常回退 SYSTEM；internal 次构造可注入 AppPreferences 与语言同步回调供 JVM 单测隔离 Context）
[POS]: data 层的应用设置持久化入口。经 AppPreferences 惰性封装的 app_settings 文件读写偏好（统一异常记录、apply/commit 语义与测试可替换后端），所有读取经 SettingsCodec 解析回退；播放手势三个开关以 gesture_horizontal_seek_enabled/gesture_double_tap_seek_enabled/gesture_long_press_speed_enabled 键存布尔，缺失默认 true；单击后长按逐秒位移以 gesture_step_seek_enabled 键存布尔，缺失默认 true；全屏旋转过渡以 rotation_transition 键存 instant/smooth，缺失与非法回退 SMOOTH；倍速保持音高以 speed_preserve_pitch 键存布尔，缺失默认 true；临时倍速引导计数以 speed_gesture_guide_count 键存 Int，缺失与负数读取归一为 0，resetSpeedGestureGuide 归零该计数；触觉反馈以 haptics_enabled 键存布尔，缺失默认 true；播完自动下一集以 auto_play_next 键存布尔，读取 getBoolean 默认 true；字体大小以 font_scale 键存 Float，仅接受四档合法倍率其余回退 1.0f；均衡器以 equalizer_enabled/equalizer_preset/equalizer_bands（逗号分隔 5 段增益）键持久化，增益写入前经 normalizeBandValues 夹取；播放器屏幕方向以 player_orientation 键存 auto/landscape/portrait；应用语言以 app_language 键存 system/zh/en（缺失与非法回退 SYSTEM），构造读取及每次语言变化（含 applyBackup）同步写入独立极小 app_language 单键文件（AppLanguageStore）供 attachBaseContext 与 AppLocale 读取进程内缓存；resetToDefaults 清空 app_settings 文件并通过 commit 确认后把 StateFlow 置为 AppSettings() 并把轻量语言文件恢复为 SYSTEM，不触碰媒体库数据库、缩略图缓存与其他 SharedPreferences；由 AppContainer 持有唯一实例并注入 CompositionLocal；设置备份导出读取 snapshot，导入调用 applyBackup；生产构造经 createPreferences(context) 以 appContext 创建 AppPreferences 并在语言变化/重置时调用 AppLanguageStore.update，测试构造以注入的 AppPreferences 与 languageSync 回调复刻同一状态流与同步时机。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import android.content.Context
import com.liyifan.oneframe.domain.AppIconStyle
import com.liyifan.oneframe.domain.AppIconStylePolicy
import com.liyifan.oneframe.domain.AppLanguage
import com.liyifan.oneframe.domain.AppLanguagePolicy
import com.liyifan.oneframe.domain.AppSettings
import com.liyifan.oneframe.domain.AppThemeId
import com.liyifan.oneframe.domain.AudioEqualizerPolicy
import com.liyifan.oneframe.domain.EqualizerPreset
import com.liyifan.oneframe.domain.FontScalePolicy
import com.liyifan.oneframe.domain.PlaybackSpeedPolicy
import com.liyifan.oneframe.domain.PlayerOrientationOption
import com.liyifan.oneframe.domain.PlayerOrientationPolicy
import com.liyifan.oneframe.domain.RotationTransition
import com.liyifan.oneframe.domain.SettingsCodec
import com.liyifan.oneframe.domain.SpeedApplyScope
import com.liyifan.oneframe.domain.SubtitleBackground
import com.liyifan.oneframe.domain.SubtitlePosition
import com.liyifan.oneframe.domain.SubtitleSize
import com.liyifan.oneframe.domain.SubtitleTextColor
import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AppSettingsRepository private constructor(
    private val appContext: Context?,
    private val preferences: AppPreferences,
    private val languageSync: (AppLanguage) -> Unit,
) {
    constructor(context: Context) : this(
        appContext = context.applicationContext,
        preferences = createPreferences(context),
        languageSync = { language ->
            AppLanguageStore.update(context.applicationContext, language)
        },
    )

    /** 供 JVM 单测注入内存偏好后端与语言同步观察器，不触碰 Android Context 与 SharedPreferences。 */
    internal constructor(
        preferences: AppPreferences,
        languageSync: (AppLanguage) -> Unit = {},
    ) : this(
        appContext = null,
        preferences = preferences,
        languageSync = languageSync,
    )

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    init {
        if (appContext != null) {
            AppLanguageStore.update(appContext, _settings.value.appLanguage)
        } else {
            languageSync(_settings.value.appLanguage)
        }
    }

    /** 返回当前生效的设置快照，供设置备份导出使用。 */
    fun snapshot(): AppSettings = _settings.value

    /** 整体应用备份设置：逐字段经 SettingsCodec 清洗后持久化并更新 StateFlow。 */
    fun applyBackup(settings: AppSettings) = update { current ->
        current.copy(
            themeId = settings.themeId,
            followSystemTheme = settings.followSystemTheme,
            speedScope = settings.speedScope,
            rememberedSpeed = SettingsCodec.sanitizeSpeed(settings.rememberedSpeed),
            doubleTapSeekStepMs = SettingsCodec.parseDoubleTapStep(settings.doubleTapSeekStepMs),
            gestureHorizontalSeekEnabled = settings.gestureHorizontalSeekEnabled,
            gestureDoubleTapSeekEnabled = settings.gestureDoubleTapSeekEnabled,
            gestureLongPressSpeedEnabled = settings.gestureLongPressSpeedEnabled,
            gestureStepSeekEnabled = settings.gestureStepSeekEnabled,
            rotationTransition = SettingsCodec.parseRotationTransitionKey(
                SettingsCodec.encodeRotationTransitionKey(settings.rotationTransition),
            ),
            speedPreservePitch = settings.speedPreservePitch,
            speedGestureGuideCount = SettingsCodec.parseSpeedGestureGuideCount(
                settings.speedGestureGuideCount,
            ),
            hapticsEnabled = settings.hapticsEnabled,
            keepScreenOnVideo = settings.keepScreenOnVideo,
            backgroundPlayback = settings.backgroundPlayback,
            longPressSpeed = SettingsCodec.parseLongPressSpeed(settings.longPressSpeed),
            appVolumeLevel = SettingsCodec.parseAppVolumeLevel(settings.appVolumeLevel),
            preferredAudioLanguage = SettingsCodec.parseLanguagePreference(
                settings.preferredAudioLanguage,
            ),
            preferredSubtitleLanguage = SettingsCodec.parseLanguagePreference(
                settings.preferredSubtitleLanguage,
            ),
            resumeRewindSeconds = SettingsCodec.parseResumeRewindSeconds(
                settings.resumeRewindSeconds,
            ),
            offlineMode = settings.offlineMode,
            incognitoPlayback = settings.incognitoPlayback,
            autoPipEnabled = settings.autoPipEnabled,
            autoPlayNext = settings.autoPlayNext,
            persistentPlayerChrome = settings.persistentPlayerChrome,
            abRepeatEnabled = settings.abRepeatEnabled,
            appIconStyle = settings.appIconStyle,
            subtitleSize = settings.subtitleSize,
            subtitlePosition = settings.subtitlePosition,
            subtitleBackground = settings.subtitleBackground,
            subtitleTextColor = settings.subtitleTextColor,
            fontScale = SettingsCodec.parseFontScale(settings.fontScale),
            equalizerEnabled = settings.equalizerEnabled,
            equalizerPreset = settings.equalizerPreset,
            equalizerBandValues = AudioEqualizerPolicy.normalizeBandValues(
                settings.equalizerBandValues,
            ),
            playerOrientation = SettingsCodec.parsePlayerOrientationKey(
                SettingsCodec.encodePlayerOrientationKey(settings.playerOrientation),
            ),
            appLanguage = AppLanguagePolicy.parse(
                AppLanguagePolicy.storageKey(settings.appLanguage),
            ),
        )
    }

    /** 清空 app_settings 并恢复全部设置为默认值；写入失败返回 false 且不改动 StateFlow。 */
    fun resetToDefaults(): Boolean {
        val cleared = preferences.edit("清空应用设置失败").clear().commit()
        if (!cleared) return false
        val defaults = AppSettings()
        if (appContext != null) {
            AppLanguageStore.update(appContext, defaults.appLanguage)
        } else {
            languageSync(defaults.appLanguage)
        }
        _settings.value = defaults
        return true
    }

    fun setTheme(themeId: AppThemeId) = update { it.copy(themeId = themeId) }

    fun setFollowSystemTheme(enabled: Boolean) = update { it.copy(followSystemTheme = enabled) }

    fun setLongPressSpeed(speed: Float) = update { it.copy(longPressSpeed = SettingsCodec.parseLongPressSpeed(speed)) }

    fun setSpeedScope(speedScope: SpeedApplyScope) = update { it.copy(speedScope = speedScope) }

    fun setRememberedSpeed(speed: Float) = update { it.copy(rememberedSpeed = SettingsCodec.sanitizeSpeed(speed)) }

    fun setDoubleTapStepMs(stepMs: Long) = update { it.copy(doubleTapSeekStepMs = SettingsCodec.parseDoubleTapStep(stepMs)) }

    fun setGestureHorizontalSeekEnabled(enabled: Boolean) = update { it.copy(gestureHorizontalSeekEnabled = enabled) }

    fun setGestureDoubleTapSeekEnabled(enabled: Boolean) = update { it.copy(gestureDoubleTapSeekEnabled = enabled) }

    fun setGestureLongPressSpeedEnabled(enabled: Boolean) = update { it.copy(gestureLongPressSpeedEnabled = enabled) }

    fun setGestureStepSeekEnabled(enabled: Boolean) = update { it.copy(gestureStepSeekEnabled = enabled) }

    fun setRotationTransition(transition: RotationTransition) = update { it.copy(rotationTransition = transition) }

    fun setSpeedPreservePitch(enabled: Boolean) = update { it.copy(speedPreservePitch = enabled) }

    fun setSpeedGestureGuideCount(count: Int) = update {
        it.copy(speedGestureGuideCount = SettingsCodec.parseSpeedGestureGuideCount(count))
    }

    /** 将临时倍速引导计数归零，使后续临时倍速重新展示完整引导。 */
    fun resetSpeedGestureGuide() = update {
        it.copy(speedGestureGuideCount = SettingsCodec.DEFAULT_SPEED_GESTURE_GUIDE_COUNT)
    }

    fun setHapticsEnabled(enabled: Boolean) = update { it.copy(hapticsEnabled = enabled) }

    fun setKeepScreenOnVideo(enabled: Boolean) = update { it.copy(keepScreenOnVideo = enabled) }

    fun setBackgroundPlayback(enabled: Boolean) = update { it.copy(backgroundPlayback = enabled) }

    fun setAppVolumeLevel(level: Float) = update { it.copy(appVolumeLevel = SettingsCodec.parseAppVolumeLevel(level)) }

    fun setPreferredAudioLanguage(languageCode: String) = update {
        it.copy(
            preferredAudioLanguage = SettingsCodec.parseLanguagePreference(languageCode),
        )
    }

    fun setPreferredSubtitleLanguage(languageCode: String) = update {
        it.copy(
            preferredSubtitleLanguage = SettingsCodec.parseLanguagePreference(languageCode),
        )
    }

    fun setResumeRewindSeconds(seconds: Int) = update { it.copy(resumeRewindSeconds = SettingsCodec.parseResumeRewindSeconds(seconds)) }

    fun setOfflineMode(enabled: Boolean) = update { it.copy(offlineMode = enabled) }

    fun setIncognitoPlayback(enabled: Boolean) = update { it.copy(incognitoPlayback = enabled) }

    fun setAutoPipEnabled(enabled: Boolean) = update { it.copy(autoPipEnabled = enabled) }

    fun setAutoPlayNext(enabled: Boolean) = update { it.copy(autoPlayNext = enabled) }

    fun setPersistentPlayerChrome(enabled: Boolean) = update { it.copy(persistentPlayerChrome = enabled) }

    fun setAbRepeatEnabled(enabled: Boolean) = update { it.copy(abRepeatEnabled = enabled) }

    fun setAppIconStyle(style: AppIconStyle) = update { it.copy(appIconStyle = style) }

    fun setSubtitleSize(size: SubtitleSize) = update { it.copy(subtitleSize = size) }

    fun setSubtitlePosition(position: SubtitlePosition) = update { it.copy(subtitlePosition = position) }

    fun setSubtitleBackground(background: SubtitleBackground) = update { it.copy(subtitleBackground = background) }

    fun setSubtitleTextColor(textColor: SubtitleTextColor) = update { it.copy(subtitleTextColor = textColor) }

    fun setFontScale(scale: Float) = update { it.copy(fontScale = SettingsCodec.parseFontScale(scale)) }

    fun setEqualizerEnabled(enabled: Boolean) = update { it.copy(equalizerEnabled = enabled) }

    fun setEqualizerPreset(preset: EqualizerPreset) = update { it.copy(equalizerPreset = preset) }

    fun setEqualizerBandValues(values: List<Int>) = update { it.copy(equalizerBandValues = AudioEqualizerPolicy.normalizeBandValues(values)) }

    fun setPlayerOrientation(option: PlayerOrientationOption) = update {
        it.copy(
            playerOrientation = PlayerOrientationPolicy.parse(
                PlayerOrientationPolicy.storageKey(option),
            ),
        )
    }

    fun setAppLanguage(language: AppLanguage) = update {
        it.copy(
            appLanguage = AppLanguagePolicy.parse(AppLanguagePolicy.storageKey(language)),
        )
    }

    /** 一次性持久化均衡器启用状态、预设与 5 段增益，减少多次 SharedPreferences 写入。 */
    fun saveEqualizerState(
        enabled: Boolean,
        preset: EqualizerPreset,
        values: List<Int>,
    ) = update {
        it.copy(
            equalizerEnabled = enabled,
            equalizerPreset = preset,
            equalizerBandValues = AudioEqualizerPolicy.normalizeBandValues(values),
        )
    }

    private fun readSettings(): AppSettings {
        val rawDoubleTapStep = if (preferences.contains(KEY_DOUBLE_TAP_STEP)) {
            preferences.getLong(KEY_DOUBLE_TAP_STEP, SettingsCodec.DEFAULT_DOUBLE_TAP_STEP_MS)
        } else {
            null
        }
        return AppSettings(
            themeId = SettingsCodec.parseThemeId(preferences.readString(SettingsCodec.KEY_THEME, null)),
            followSystemTheme = SettingsCodec.parseFollowSystemTheme(
                if (preferences.contains(SettingsCodec.KEY_FOLLOW_SYSTEM_THEME)) {
                    preferences.getBoolean(SettingsCodec.KEY_FOLLOW_SYSTEM_THEME, false)
                } else {
                    null
                },
            ),
            speedScope = SettingsCodec.parseSpeedScope(preferences.readString(KEY_SPEED_SCOPE, null)),
            rememberedSpeed = SettingsCodec.sanitizeSpeed(
                preferences.getFloat(KEY_REMEMBERED_SPEED, 1f),
            ),
            doubleTapSeekStepMs = SettingsCodec.parseDoubleTapStep(rawDoubleTapStep),
            gestureHorizontalSeekEnabled = SettingsCodec.parseGestureHorizontalSeekEnabled(
                preferences.getBoolean(
                    SettingsCodec.KEY_GESTURE_HORIZONTAL_SEEK_ENABLED,
                    SettingsCodec.DEFAULT_GESTURE_HORIZONTAL_SEEK_ENABLED,
                ),
            ),
            gestureDoubleTapSeekEnabled = SettingsCodec.parseGestureDoubleTapSeekEnabled(
                preferences.getBoolean(
                    SettingsCodec.KEY_GESTURE_DOUBLE_TAP_SEEK_ENABLED,
                    SettingsCodec.DEFAULT_GESTURE_DOUBLE_TAP_SEEK_ENABLED,
                ),
            ),
            gestureLongPressSpeedEnabled = SettingsCodec.parseGestureLongPressSpeedEnabled(
                preferences.getBoolean(
                    SettingsCodec.KEY_GESTURE_LONG_PRESS_SPEED_ENABLED,
                    SettingsCodec.DEFAULT_GESTURE_LONG_PRESS_SPEED_ENABLED,
                ),
            ),
            gestureStepSeekEnabled = SettingsCodec.parseGestureStepSeekEnabled(
                preferences.getBoolean(
                    SettingsCodec.KEY_GESTURE_STEP_SEEK_ENABLED,
                    SettingsCodec.DEFAULT_GESTURE_STEP_SEEK_ENABLED,
                ),
            ),
            rotationTransition = SettingsCodec.parseRotationTransitionKey(
                preferences.readString(SettingsCodec.KEY_ROTATION_TRANSITION, null),
            ),
            speedPreservePitch = SettingsCodec.parseSpeedPreservePitch(
                preferences.getBoolean(
                    SettingsCodec.KEY_SPEED_PRESERVE_PITCH,
                    SettingsCodec.DEFAULT_SPEED_PRESERVE_PITCH,
                ),
            ),
            speedGestureGuideCount = SettingsCodec.parseSpeedGestureGuideCount(
                preferences.getInt(
                    SettingsCodec.KEY_SPEED_GESTURE_GUIDE_COUNT,
                    SettingsCodec.DEFAULT_SPEED_GESTURE_GUIDE_COUNT,
                ),
            ),
            hapticsEnabled = SettingsCodec.parseHapticsEnabled(
                preferences.getBoolean(
                    SettingsCodec.KEY_HAPTICS_ENABLED,
                    SettingsCodec.DEFAULT_HAPTICS_ENABLED,
                ),
            ),
            keepScreenOnVideo = SettingsCodec.parseBoolean(
                if (preferences.contains(KEY_KEEP_SCREEN_ON)) {
                    preferences.getBoolean(KEY_KEEP_SCREEN_ON, true)
                } else {
                    null
                },
                default = true,
            ),
            backgroundPlayback = SettingsCodec.parseBoolean(
                if (preferences.contains(KEY_BACKGROUND_PLAYBACK)) {
                    preferences.getBoolean(KEY_BACKGROUND_PLAYBACK, true)
                } else {
                    null
                },
                default = true,
            ),
            longPressSpeed = SettingsCodec.parseLongPressSpeed(
                preferences.getFloat(KEY_LONG_PRESS_SPEED, PlaybackSpeedPolicy.LONG_PRESS_SPEED),
            ),
            appVolumeLevel = SettingsCodec.parseAppVolumeLevel(
                if (preferences.contains(KEY_APP_VOLUME)) {
                    preferences.getFloat(KEY_APP_VOLUME, 1f)
                } else {
                    null
                },
            ),
            preferredAudioLanguage = SettingsCodec.parseLanguagePreference(
                preferences.readString(KEY_PREFERRED_AUDIO_LANGUAGE, null),
            ),
            preferredSubtitleLanguage = SettingsCodec.parseLanguagePreference(
                preferences.readString(KEY_PREFERRED_SUBTITLE_LANGUAGE, null),
            ),
            resumeRewindSeconds = if (preferences.contains(KEY_RESUME_REWIND_SECONDS)) {
                SettingsCodec.parseResumeRewindSeconds(
                    preferences.getInt(KEY_RESUME_REWIND_SECONDS, SettingsCodec.DEFAULT_RESUME_REWIND_SECONDS),
                )
            } else {
                SettingsCodec.DEFAULT_RESUME_REWIND_SECONDS
            },
            offlineMode = SettingsCodec.parseOfflineMode(
                if (preferences.contains(SettingsCodec.KEY_OFFLINE_MODE)) {
                    preferences.getBoolean(SettingsCodec.KEY_OFFLINE_MODE, false)
                } else {
                    null
                },
            ),
            incognitoPlayback = SettingsCodec.parseIncognitoPlayback(
                if (preferences.contains(SettingsCodec.KEY_INCOGNITO_PLAYBACK)) {
                    preferences.getBoolean(SettingsCodec.KEY_INCOGNITO_PLAYBACK, false)
                } else {
                    null
                },
            ),
            autoPipEnabled = SettingsCodec.parseAutoPipEnabled(
                if (preferences.contains(SettingsCodec.KEY_AUTO_PIP_ENABLED)) {
                    preferences.getBoolean(SettingsCodec.KEY_AUTO_PIP_ENABLED, false)
                } else {
                    null
                },
            ),
            autoPlayNext = SettingsCodec.parseAutoPlayNext(
                preferences.getBoolean(
                    SettingsCodec.KEY_AUTO_PLAY_NEXT,
                    SettingsCodec.DEFAULT_AUTO_PLAY_NEXT,
                ),
            ),
            persistentPlayerChrome = SettingsCodec.parsePersistentPlayerChrome(
                if (preferences.contains(SettingsCodec.KEY_PERSISTENT_PLAYER_CHROME)) {
                    preferences.getBoolean(SettingsCodec.KEY_PERSISTENT_PLAYER_CHROME, false)
                } else {
                    null
                },
            ),
            abRepeatEnabled = SettingsCodec.parseAbRepeatEnabled(
                if (preferences.contains(SettingsCodec.KEY_AB_REPEAT_ENABLED)) {
                    preferences.getBoolean(SettingsCodec.KEY_AB_REPEAT_ENABLED, false)
                } else {
                    null
                },
            ),
            appIconStyle = SettingsCodec.parseAppIconStyle(
                preferences.readString(SettingsCodec.KEY_APP_ICON_STYLE, null),
            ),
            subtitleSize = SettingsCodec.parseSubtitleSize(
                preferences.readString(SettingsCodec.KEY_SUBTITLE_SIZE, null),
            ),
            subtitlePosition = SettingsCodec.parseSubtitlePosition(
                preferences.readString(SettingsCodec.KEY_SUBTITLE_POSITION, null),
            ),
            subtitleBackground = SettingsCodec.parseSubtitleBackground(
                preferences.readString(SettingsCodec.KEY_SUBTITLE_BACKGROUND, null),
            ),
            subtitleTextColor = SettingsCodec.parseSubtitleTextColor(
                preferences.readString(SettingsCodec.KEY_SUBTITLE_TEXT_COLOR, null),
            ),
            fontScale = SettingsCodec.parseFontScale(
                if (preferences.contains(SettingsCodec.KEY_FONT_SCALE)) {
                    preferences.getFloat(SettingsCodec.KEY_FONT_SCALE, FontScalePolicy.DEFAULT_SCALE)
                } else {
                    null
                },
            ),
            equalizerEnabled = SettingsCodec.parseEqualizerEnabled(
                if (preferences.contains(SettingsCodec.KEY_EQUALIZER_ENABLED)) {
                    preferences.getBoolean(SettingsCodec.KEY_EQUALIZER_ENABLED, false)
                } else {
                    null
                },
            ),
            equalizerPreset = SettingsCodec.parseEqualizerPresetKey(
                preferences.readString(SettingsCodec.KEY_EQUALIZER_PRESET, null),
            ),
            equalizerBandValues = SettingsCodec.parseEqualizerBandValues(
                preferences.readString(SettingsCodec.KEY_EQUALIZER_BANDS, null),
            ),
            playerOrientation = SettingsCodec.parsePlayerOrientationKey(
                preferences.readString(SettingsCodec.KEY_PLAYER_ORIENTATION, null),
            ),
            appLanguage = SettingsCodec.parseAppLanguageKey(
                preferences.readString(SettingsCodec.KEY_APP_LANGUAGE, null),
            ),
        )
    }

    private fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        preferences.edit("保存应用设置失败")
            .putString(SettingsCodec.KEY_THEME, next.themeId.storageKey)
            .putBoolean(SettingsCodec.KEY_FOLLOW_SYSTEM_THEME, next.followSystemTheme)
            .putString(
                KEY_SPEED_SCOPE,
                when (next.speedScope) {
                    SpeedApplyScope.CURRENT_MEDIA -> "current_media"
                    SpeedApplyScope.REMEMBER_GLOBALLY -> "remember_globally"
                },
            )
            .putFloat(KEY_REMEMBERED_SPEED, next.rememberedSpeed)
            .putLong(KEY_DOUBLE_TAP_STEP, next.doubleTapSeekStepMs)
            .putBoolean(
                SettingsCodec.KEY_GESTURE_HORIZONTAL_SEEK_ENABLED,
                next.gestureHorizontalSeekEnabled,
            )
            .putBoolean(
                SettingsCodec.KEY_GESTURE_DOUBLE_TAP_SEEK_ENABLED,
                next.gestureDoubleTapSeekEnabled,
            )
            .putBoolean(
                SettingsCodec.KEY_GESTURE_LONG_PRESS_SPEED_ENABLED,
                next.gestureLongPressSpeedEnabled,
            )
            .putBoolean(
                SettingsCodec.KEY_GESTURE_STEP_SEEK_ENABLED,
                next.gestureStepSeekEnabled,
            )
            .putString(
                SettingsCodec.KEY_ROTATION_TRANSITION,
                SettingsCodec.encodeRotationTransitionKey(next.rotationTransition),
            )
            .putBoolean(SettingsCodec.KEY_SPEED_PRESERVE_PITCH, next.speedPreservePitch)
            .putInt(SettingsCodec.KEY_SPEED_GESTURE_GUIDE_COUNT, next.speedGestureGuideCount)
            .putBoolean(SettingsCodec.KEY_HAPTICS_ENABLED, next.hapticsEnabled)
            .putBoolean(KEY_KEEP_SCREEN_ON, next.keepScreenOnVideo)
            .putBoolean(KEY_BACKGROUND_PLAYBACK, next.backgroundPlayback)
            .putFloat(KEY_LONG_PRESS_SPEED, next.longPressSpeed)
            .putFloat(KEY_APP_VOLUME, next.appVolumeLevel)
            .putString(KEY_PREFERRED_AUDIO_LANGUAGE, next.preferredAudioLanguage)
            .putString(KEY_PREFERRED_SUBTITLE_LANGUAGE, next.preferredSubtitleLanguage)
            .putInt(KEY_RESUME_REWIND_SECONDS, next.resumeRewindSeconds)
            .putBoolean(SettingsCodec.KEY_OFFLINE_MODE, next.offlineMode)
            .putBoolean(SettingsCodec.KEY_INCOGNITO_PLAYBACK, next.incognitoPlayback)
            .putBoolean(SettingsCodec.KEY_AUTO_PIP_ENABLED, next.autoPipEnabled)
            .putBoolean(SettingsCodec.KEY_AUTO_PLAY_NEXT, next.autoPlayNext)
            .putBoolean(SettingsCodec.KEY_PERSISTENT_PLAYER_CHROME, next.persistentPlayerChrome)
            .putBoolean(SettingsCodec.KEY_AB_REPEAT_ENABLED, next.abRepeatEnabled)
            .putString(SettingsCodec.KEY_APP_ICON_STYLE, AppIconStylePolicy.storageKey(next.appIconStyle))
            .putString(SettingsCodec.KEY_SUBTITLE_SIZE, next.subtitleSize.storageKey)
            .putString(
                SettingsCodec.KEY_SUBTITLE_POSITION,
                next.subtitlePosition.storageKey,
            )
            .putString(
                SettingsCodec.KEY_SUBTITLE_BACKGROUND,
                next.subtitleBackground.storageKey,
            )
            .putString(
                SettingsCodec.KEY_SUBTITLE_TEXT_COLOR,
                next.subtitleTextColor.storageKey,
            )
            .putFloat(SettingsCodec.KEY_FONT_SCALE, next.fontScale)
            .putBoolean(SettingsCodec.KEY_EQUALIZER_ENABLED, next.equalizerEnabled)
            .putString(
                SettingsCodec.KEY_EQUALIZER_PRESET,
                SettingsCodec.encodeEqualizerPresetKey(next.equalizerPreset),
            )
            .putString(
                SettingsCodec.KEY_EQUALIZER_BANDS,
                SettingsCodec.encodeEqualizerBandValues(next.equalizerBandValues),
            )
            .putString(
                SettingsCodec.KEY_PLAYER_ORIENTATION,
                SettingsCodec.encodePlayerOrientationKey(next.playerOrientation),
            )
            .putString(
                SettingsCodec.KEY_APP_LANGUAGE,
                SettingsCodec.encodeAppLanguageKey(next.appLanguage),
            )
            .apply()
        if (next.appLanguage != _settings.value.appLanguage) {
            if (appContext != null) {
                AppLanguageStore.update(appContext, next.appLanguage)
            } else {
                languageSync(next.appLanguage)
            }
        }
        _settings.value = next
    }

    internal companion object {
        const val TAG = "AppSettingsRepository"

        private fun createPreferences(context: Context): AppPreferences {
            val appContext = context.applicationContext
            return AppPreferences(appContext, SettingsCodec.PREFERENCES_NAME, TAG)
        }
        const val KEY_SPEED_SCOPE = "speed_scope"
        const val KEY_REMEMBERED_SPEED = "remembered_speed"
        const val KEY_DOUBLE_TAP_STEP = "double_tap_step_ms"
        const val KEY_KEEP_SCREEN_ON = "keep_screen_on_video"
        const val KEY_BACKGROUND_PLAYBACK = "background_playback"
        const val KEY_LONG_PRESS_SPEED = "long_press_speed"
        const val KEY_APP_VOLUME = "app_volume_level"
        const val KEY_PREFERRED_AUDIO_LANGUAGE = "preferred_audio_language"
        const val KEY_PREFERRED_SUBTITLE_LANGUAGE = "preferred_subtitle_language"
        const val KEY_RESUME_REWIND_SECONDS = "resume_rewind_seconds"

        /**
         * attachBaseContext 阶段读取持久化应用语言：委托 AppLanguageStore 读取进程内缓存与极小
         * app_language 单键文件（缺失时一次性回退 app_settings），避免主线程解析整个 app_settings；
         * 读取异常记录 AppLog 并回退 SYSTEM。
         */
        fun readPersistedAppLanguage(context: Context): AppLanguage = try {
            AppLanguageStore.current(context)
        } catch (error: Exception) {
            AppLog.w(TAG, "读取应用语言设置失败", error)
            AppLanguagePolicy.DEFAULT_OPTION
        }
    }
}
