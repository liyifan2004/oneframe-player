/*
[INPUT]: 依赖同包的 SpeedApplyScope、PlaybackSpeedPolicy、PlaybackTrackPolicy、RotationTransition、SubtitleSize、SubtitlePosition、SubtitleBackground、SubtitleTextColor、SubtitleStylePolicy、AudioEqualizerPolicy、EqualizerPreset；依赖同包 UserFacingText/DomainStringKey（及 DomainPluralKey）读取本地化用户文案资源
[OUTPUT]: 导出 AppThemeId（九套主题、isDark 明暗标记与明暗配对解析 darkCounterpart/lightCounterpart/resolveThemeId，title/description 经 UserFacingText 读取资源）、FontScaleOption（小 0.9 / 标准 1.0 / 大 1.15 / 超大 1.3 四档存储键与本地化 label）、FontScalePolicy（scaleOptions、resolve、parse、storageKey、label、clampedThemeScale）、PlayerOrientationOption（AUTO/LANDSCAPE/PORTRAIT 存储键与本地化 label）、PlayerOrientationPolicy（options、parse、storageKey、label）、AppLanguage（SYSTEM/CHINESE/ENGLISH 存储键与 AppLanguagePolicy options、parse、storageKey）、AppSettings（含 followSystemTheme、longPressSpeed、gestureHorizontalSeekEnabled、gestureDoubleTapSeekEnabled、gestureLongPressSpeedEnabled、gestureStepSeekEnabled、rotationTransition、speedPreservePitch、speedGestureGuideCount、hapticsEnabled、appVolumeLevel、preferredAudioLanguage、preferredSubtitleLanguage、resumeRewindSeconds、offlineMode、incognitoPlayback、autoPipEnabled、autoPlayNext、subtitleSize、subtitlePosition、subtitleBackground、subtitleTextColor、fontScale、equalizerEnabled、equalizerPreset、equalizerBandValues、playerOrientation、persistentPlayerChrome、abRepeatEnabled、appLanguage）与 SettingsCodec（设置模型、默认值、续播回退选项 RESUME_REWIND_OPTIONS、语言偏好规范化、字幕大小/位置/背景/文字颜色解析回退、字体大小解析回退、播放器屏幕方向解析回退、应用语言解析回退、均衡器开关/预设键/5 段增益编解码与回退、播放手势三个开关键常量与解析回退、逐秒位移键 KEY_GESTURE_STEP_SEEK_ENABLED 与解析回退、全屏旋转过渡键 KEY_ROTATION_TRANSITION 编解码与解析回退、倍速保持音高键 KEY_SPEED_PRESERVE_PITCH 与解析回退、临时倍速引导计数键 KEY_SPEED_GESTURE_GUIDE_COUNT 与解析回退、触觉反馈键 KEY_HAPTICS_ENABLED 常量与解析回退、播完自动下一集键 KEY_AUTO_PLAY_NEXT 常量与解析回退、应用语言键 KEY_APP_LANGUAGE 编解码与解析回退、app_settings 存储键常量与解析回退）
[POS]: domain 层的设置模型与编解码规则。data.AppSettingsRepository 用 SharedPreferences 持久化，UI 通过 StateFlow 读取并调用它解析/清洗数值；默认主题为锌白石墨，旧主题存储键解析时回落到默认主题；跟随系统深浅时按浅深配对主题解析生效主题；首选音轨/字幕语言只接受 zh/en/ja 规范码，其余回退空串（跟随默认）；offlineMode、incognitoPlayback 与 autoPipEnabled 默认关闭，subtitleSize 默认 STANDARD、subtitlePosition 默认 STANDARD（底部距离 0.08 与 Media3 默认一致）、subtitleBackground 默认 SEMI（半透明黑）、subtitleTextColor 默认 WHITE，fontScale 只接受四档合法倍率其余回退 1.0f，OneFrameTheme 用 clampedThemeScale 将倍率夹取到 0.8–1.4 叠加到系统字体缩放，UpdateManager 直接读取 SettingsCodec 的 app_settings 离线键，MainActivity 用 autoPipEnabled 判断离开视频时是否自动进入画中画。播放手势三个独立开关（横向滑动调进度、双击快进/快退、长按临时倍速）默认开启，键为 gesture_horizontal_seek_enabled/gesture_double_tap_seek_enabled/gesture_long_press_speed_enabled，缺失或非法值回退 true；播放页手势层按三个开关分别禁用对应手势。单击后长按逐秒位移开关默认开启，键为 gesture_step_seek_enabled，缺失或非法值回退 true。全屏旋转过渡默认 SMOOTH（约 400–600ms 连续过渡），INSTANT 为即时，键为 rotation_transition，以 instant/smooth 存储键持久化，忽略大小写解析，非法值回退 SMOOTH。倍速保持音高默认开启，键为 speed_preserve_pitch，缺失或非法值回退 true。临时倍速引导计数默认 0，键为 speed_gesture_guide_count，null 与负数回退 0。触觉反馈开关默认开启，键为 haptics_enabled，缺失或非法值回退 true；关闭后播放页自定义触觉不触发。播完自动下一集默认开启，键为 auto_play_next，缺失或非法值回退 true；播放结束处理按该开关与循环模式决定自动前进、重播当前项或停在结束页。均衡器默认关闭、预设 FLAT、5 段增益全 0；预设键以小写枚举名存储（flat/rock/pop/classical/bass_boost/custom），经 AudioEqualizerPolicy.parsePreset 忽略大小写解析，非法值回退 FLAT；5 段增益以逗号分隔 5 个整数编码，解码经 normalizeBandValues 夹取到 -15..+15，非法数字或错长度回退全 0。播放器屏幕方向默认 AUTO，以 auto/landscape/portrait 存储键持久化，忽略大小写解析，非法值回退 AUTO；domain 层只持有纯值键，不引用 Android ActivityInfo 常量。应用语言默认跟随系统（SYSTEM），以 system/zh/en 存储键持久化，忽略大小写解析，非法值回退 SYSTEM；只影响界面资源语言，不影响音轨/字幕首选语言。常驻标题与进度条默认开启，键为 persistent_player_chrome，缺失或非法值回退 true，显式关闭保持 false。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

enum class AppThemeId(val storageKey: String) {
    ZINC_LIGHT("zinc_light"),
    ZINC_DARK("zinc_dark"),
    PAPER_CINNABAR("paper_cinnabar"),
    INK_GILT("ink_gilt"),
    PINE_PERSIMMON("pine_persimmon"),
    MOON_BAMBOO("moon_bamboo"),
    ROSE_PLUM("rose_plum"),
    NIGHT_BERRY("night_berry"),
    AMOLED_BLACK("amoled_black"),
    ;

    /** 该主题是否为深色。外观页按当前明暗只展示同一侧的主题。 */
    val isDark: Boolean
        get() = when (this) {
            ZINC_DARK, INK_GILT, PINE_PERSIMMON, NIGHT_BERRY, AMOLED_BLACK -> true
            ZINC_LIGHT, PAPER_CINNABAR, MOON_BAMBOO, ROSE_PLUM -> false
        }

    val title: String get() = UserFacingText.string(themeTitleKey(this))
    val description: String get() = UserFacingText.string(themeDescriptionKey(this))

    fun darkCounterpart(): AppThemeId = when (this) {
        ZINC_LIGHT, ZINC_DARK -> ZINC_DARK
        PAPER_CINNABAR, INK_GILT -> INK_GILT
        MOON_BAMBOO, PINE_PERSIMMON -> PINE_PERSIMMON
        ROSE_PLUM, NIGHT_BERRY -> NIGHT_BERRY
        AMOLED_BLACK -> AMOLED_BLACK
    }

    fun lightCounterpart(): AppThemeId = when (this) {
        ZINC_LIGHT, ZINC_DARK -> ZINC_LIGHT
        PAPER_CINNABAR, INK_GILT -> PAPER_CINNABAR
        MOON_BAMBOO, PINE_PERSIMMON -> MOON_BAMBOO
        ROSE_PLUM, NIGHT_BERRY -> ROSE_PLUM
        AMOLED_BLACK -> ZINC_LIGHT
    }

    fun resolveThemeId(systemDark: Boolean): AppThemeId = if (systemDark) darkCounterpart() else lightCounterpart()

    companion object {
        fun resolveThemeId(themeId: AppThemeId, systemDark: Boolean): AppThemeId = themeId.resolveThemeId(systemDark)
    }
}

private fun themeTitleKey(themeId: AppThemeId): DomainStringKey = when (themeId) {
    AppThemeId.ZINC_LIGHT -> DomainStringKey.THEME_ZINC_LIGHT_TITLE
    AppThemeId.ZINC_DARK -> DomainStringKey.THEME_ZINC_DARK_TITLE
    AppThemeId.PAPER_CINNABAR -> DomainStringKey.THEME_PAPER_CINNABAR_TITLE
    AppThemeId.INK_GILT -> DomainStringKey.THEME_INK_GILT_TITLE
    AppThemeId.PINE_PERSIMMON -> DomainStringKey.THEME_PINE_PERSIMMON_TITLE
    AppThemeId.MOON_BAMBOO -> DomainStringKey.THEME_MOON_BAMBOO_TITLE
    AppThemeId.ROSE_PLUM -> DomainStringKey.THEME_ROSE_PLUM_TITLE
    AppThemeId.NIGHT_BERRY -> DomainStringKey.THEME_NIGHT_BERRY_TITLE
    AppThemeId.AMOLED_BLACK -> DomainStringKey.THEME_AMOLED_BLACK_TITLE
}

private fun themeDescriptionKey(themeId: AppThemeId): DomainStringKey = when (themeId) {
    AppThemeId.ZINC_LIGHT -> DomainStringKey.THEME_ZINC_LIGHT_DESCRIPTION
    AppThemeId.ZINC_DARK -> DomainStringKey.THEME_ZINC_DARK_DESCRIPTION
    AppThemeId.PAPER_CINNABAR -> DomainStringKey.THEME_PAPER_CINNABAR_DESCRIPTION
    AppThemeId.INK_GILT -> DomainStringKey.THEME_INK_GILT_DESCRIPTION
    AppThemeId.PINE_PERSIMMON -> DomainStringKey.THEME_PINE_PERSIMMON_DESCRIPTION
    AppThemeId.MOON_BAMBOO -> DomainStringKey.THEME_MOON_BAMBOO_DESCRIPTION
    AppThemeId.ROSE_PLUM -> DomainStringKey.THEME_ROSE_PLUM_DESCRIPTION
    AppThemeId.NIGHT_BERRY -> DomainStringKey.THEME_NIGHT_BERRY_DESCRIPTION
    AppThemeId.AMOLED_BLACK -> DomainStringKey.THEME_AMOLED_BLACK_DESCRIPTION
}

enum class FontScaleOption(
    val storageKey: String,
    val scale: Float,
) {
    SMALL("small", 0.9f),
    STANDARD("standard", 1.0f),
    LARGE("large", 1.15f),
    XLARGE("xlarge", 1.3f),
    ;

    val label: String get() = UserFacingText.string(fontScaleKey(this))
}

private fun fontScaleKey(option: FontScaleOption): DomainStringKey = when (option) {
    FontScaleOption.SMALL -> DomainStringKey.FONT_SIZE_SMALL
    FontScaleOption.STANDARD -> DomainStringKey.FONT_SIZE_STANDARD
    FontScaleOption.LARGE -> DomainStringKey.FONT_SIZE_LARGE
    FontScaleOption.XLARGE -> DomainStringKey.FONT_SIZE_XLARGE
}

object FontScalePolicy {
    val DEFAULT_OPTION: FontScaleOption = FontScaleOption.STANDARD
    const val DEFAULT_SCALE: Float = 1.0f
    const val MIN_THEME_SCALE: Float = 0.8f
    const val MAX_THEME_SCALE: Float = 1.4f
    val scaleOptions: List<FontScaleOption> = FontScaleOption.entries

    /** 将存储的倍率解析为四档之一；未知、非有限数值回退 STANDARD。 */
    fun resolve(stored: Float): FontScaleOption {
        if (!stored.isFinite()) return DEFAULT_OPTION
        return scaleOptions.firstOrNull { it.scale == stored } ?: DEFAULT_OPTION
    }

    /** 将存储键解析为四档之一；null 与未知键回退 STANDARD。 */
    fun parse(raw: String?): FontScaleOption = scaleOptions.firstOrNull { it.storageKey == raw } ?: DEFAULT_OPTION

    fun storageKey(scale: Float): String = resolve(scale).storageKey

    fun storageKey(option: FontScaleOption): String = option.storageKey

    fun label(scale: Float): String = resolve(scale).label

    fun label(option: FontScaleOption): String = option.label

    /** 主题叠加到系统字体缩放的倍率安全范围夹取，非有限值回退 1.0。 */
    fun clampedThemeScale(scale: Float): Float = if (scale.isFinite()) scale.coerceIn(MIN_THEME_SCALE, MAX_THEME_SCALE) else DEFAULT_SCALE
}

/** 播放页屏幕方向偏好：以纯存储键表达，由 UI 层映射为 ActivityInfo.SCREEN_ORIENTATION_*。 */
enum class PlayerOrientationOption(val storageKey: String) {
    AUTO("auto"),
    LANDSCAPE("landscape"),
    PORTRAIT("portrait"),
    ;

    val label: String get() = UserFacingText.string(orientationKey(this))
}

private fun orientationKey(option: PlayerOrientationOption): DomainStringKey = when (option) {
    PlayerOrientationOption.AUTO -> DomainStringKey.ORIENTATION_AUTO
    PlayerOrientationOption.LANDSCAPE -> DomainStringKey.ORIENTATION_LANDSCAPE
    PlayerOrientationOption.PORTRAIT -> DomainStringKey.ORIENTATION_PORTRAIT
}

object PlayerOrientationPolicy {
    val DEFAULT_OPTION: PlayerOrientationOption = PlayerOrientationOption.AUTO
    val options: List<PlayerOrientationOption> = PlayerOrientationOption.entries

    /** 将存储键解析为方向选项；忽略大小写，null 与未知键回退 AUTO。 */
    fun parse(raw: String?): PlayerOrientationOption = options.firstOrNull { it.storageKey.equals(raw, ignoreCase = true) } ?: DEFAULT_OPTION

    fun storageKey(option: PlayerOrientationOption): String = option.storageKey

    fun label(option: PlayerOrientationOption): String = option.label
}

/** 应用界面语言偏好：SYSTEM 跟随系统每应用语言，CHINESE/ENGLISH 强制覆盖资源语言。 */
enum class AppLanguage(val storageKey: String) {
    SYSTEM("system"),
    CHINESE("zh"),
    ENGLISH("en"),
}

object AppLanguagePolicy {
    val DEFAULT_OPTION: AppLanguage = AppLanguage.SYSTEM
    val options: List<AppLanguage> = AppLanguage.entries

    /** 将存储键解析为应用语言；忽略大小写，null 与未知键回退 SYSTEM。 */
    fun parse(raw: String?): AppLanguage = options.firstOrNull { it.storageKey.equals(raw, ignoreCase = true) } ?: DEFAULT_OPTION

    fun storageKey(language: AppLanguage): String = language.storageKey
}

data class AppSettings(
    val themeId: AppThemeId = AppThemeId.ZINC_LIGHT,
    val followSystemTheme: Boolean = false,
    val speedScope: SpeedApplyScope = SpeedApplyScope.REMEMBER_GLOBALLY,
    val rememberedSpeed: Float = 1f,
    val doubleTapSeekStepMs: Long = 10_000L,
    val gestureHorizontalSeekEnabled: Boolean = true,
    val gestureDoubleTapSeekEnabled: Boolean = true,
    val gestureLongPressSpeedEnabled: Boolean = true,
    val gestureStepSeekEnabled: Boolean = SettingsCodec.DEFAULT_GESTURE_STEP_SEEK_ENABLED,
    val rotationTransition: RotationTransition = SettingsCodec.DEFAULT_ROTATION_TRANSITION,
    val speedPreservePitch: Boolean = SettingsCodec.DEFAULT_SPEED_PRESERVE_PITCH,
    val speedGestureGuideCount: Int = SettingsCodec.DEFAULT_SPEED_GESTURE_GUIDE_COUNT,
    val hapticsEnabled: Boolean = true,
    val keepScreenOnVideo: Boolean = true,
    val backgroundPlayback: Boolean = true,
    val longPressSpeed: Float = 2f,
    val appVolumeLevel: Float = VolumeGainPolicy.DEFAULT_LEVEL,
    val preferredAudioLanguage: String = SettingsCodec.DEFAULT_PREFERRED_LANGUAGE,
    val preferredSubtitleLanguage: String = SettingsCodec.DEFAULT_PREFERRED_LANGUAGE,
    val resumeRewindSeconds: Int = SettingsCodec.DEFAULT_RESUME_REWIND_SECONDS,
    val offlineMode: Boolean = false,
    val incognitoPlayback: Boolean = false,
    val autoPipEnabled: Boolean = false,
    val autoPlayNext: Boolean = true,
    val persistentPlayerChrome: Boolean = SettingsCodec.DEFAULT_PERSISTENT_PLAYER_CHROME,
    val abRepeatEnabled: Boolean = false,
    val appIconStyle: AppIconStyle = AppIconStylePolicy.DEFAULT_STYLE,
    val subtitleSize: SubtitleSize = SubtitleStylePolicy.DEFAULT_SIZE,
    val subtitlePosition: SubtitlePosition = SubtitleStylePolicy.DEFAULT_POSITION,
    val subtitleBackground: SubtitleBackground = SubtitleStylePolicy.DEFAULT_BACKGROUND,
    val subtitleTextColor: SubtitleTextColor = SubtitleStylePolicy.DEFAULT_TEXT_COLOR,
    val fontScale: Float = FontScalePolicy.DEFAULT_SCALE,
    val equalizerEnabled: Boolean = AudioEqualizerPolicy.DEFAULT_ENABLED,
    val equalizerPreset: EqualizerPreset = AudioEqualizerPolicy.DEFAULT_PRESET,
    val equalizerBandValues: List<Int> = AudioEqualizerPolicy.resetCustom(),
    val playerOrientation: PlayerOrientationOption = PlayerOrientationPolicy.DEFAULT_OPTION,
    val appLanguage: AppLanguage = AppLanguagePolicy.DEFAULT_OPTION,
)

object SettingsCodec {
    val DOUBLE_TAP_STEPS_MS: List<Long> = listOf(5_000L, 10_000L, 15_000L, 30_000L)
    const val DEFAULT_DOUBLE_TAP_STEP_MS: Long = 10_000L
    val LONG_PRESS_SPEED_OPTIONS: List<Float> = listOf(1.5f, PlaybackSpeedPolicy.LONG_PRESS_SPEED, 3f)
    const val DEFAULT_FOLLOW_SYSTEM_THEME: Boolean = false
    const val DEFAULT_PREFERRED_LANGUAGE: String = ""
    val PREFERRED_LANGUAGE_CODES: List<String> = listOf(
        "",
        "zh",
        "en",
        "ja",
        "ko",
        "fr",
        "de",
        "es",
        "ru",
        "pt",
        "it",
    )
    val RESUME_REWIND_OPTIONS: List<Int> = listOf(0, 3, 5, 10)
    const val DEFAULT_RESUME_REWIND_SECONDS: Int = 0
    const val DEFAULT_OFFLINE_MODE: Boolean = false
    const val DEFAULT_INCOGNITO_PLAYBACK: Boolean = false
    const val DEFAULT_AUTO_PIP_ENABLED: Boolean = false
    const val DEFAULT_AUTO_PLAY_NEXT: Boolean = true
    const val DEFAULT_PERSISTENT_PLAYER_CHROME: Boolean = true
    const val DEFAULT_AB_REPEAT_ENABLED: Boolean = false
    const val DEFAULT_GESTURE_HORIZONTAL_SEEK_ENABLED: Boolean = true
    const val DEFAULT_GESTURE_DOUBLE_TAP_SEEK_ENABLED: Boolean = true
    const val DEFAULT_GESTURE_LONG_PRESS_SPEED_ENABLED: Boolean = true
    const val DEFAULT_GESTURE_STEP_SEEK_ENABLED: Boolean = true
    const val DEFAULT_SPEED_PRESERVE_PITCH: Boolean = true
    const val DEFAULT_SPEED_GESTURE_GUIDE_COUNT: Int = 0
    const val DEFAULT_HAPTICS_ENABLED: Boolean = true
    const val PREFERENCES_NAME: String = "app_settings"
    const val KEY_THEME: String = "theme_id"
    const val KEY_FOLLOW_SYSTEM_THEME: String = "follow_system_theme"
    const val KEY_GESTURE_HORIZONTAL_SEEK_ENABLED: String = "gesture_horizontal_seek_enabled"
    const val KEY_GESTURE_DOUBLE_TAP_SEEK_ENABLED: String = "gesture_double_tap_seek_enabled"
    const val KEY_GESTURE_LONG_PRESS_SPEED_ENABLED: String = "gesture_long_press_speed_enabled"
    const val KEY_GESTURE_STEP_SEEK_ENABLED: String = "gesture_step_seek_enabled"
    const val KEY_ROTATION_TRANSITION: String = "rotation_transition"
    const val KEY_SPEED_PRESERVE_PITCH: String = "speed_preserve_pitch"
    const val KEY_SPEED_GESTURE_GUIDE_COUNT: String = "speed_gesture_guide_count"
    const val KEY_HAPTICS_ENABLED: String = "haptics_enabled"
    const val KEY_OFFLINE_MODE: String = "offline_mode"
    const val KEY_INCOGNITO_PLAYBACK: String = "incognito_playback"
    const val KEY_AUTO_PIP_ENABLED: String = "auto_pip_enabled"
    const val KEY_AUTO_PLAY_NEXT: String = "auto_play_next"
    const val KEY_PERSISTENT_PLAYER_CHROME: String = "persistent_player_chrome"
    const val KEY_AB_REPEAT_ENABLED: String = "ab_repeat_enabled"
    const val KEY_APP_ICON_STYLE: String = "app_icon_style"
    const val KEY_SUBTITLE_SIZE: String = "subtitle_size"
    const val KEY_SUBTITLE_POSITION: String = "subtitle_position"
    const val KEY_SUBTITLE_BACKGROUND: String = "subtitle_background"
    const val KEY_SUBTITLE_TEXT_COLOR: String = "subtitle_text_color"
    const val KEY_FONT_SCALE: String = "font_scale"
    const val KEY_EQUALIZER_ENABLED: String = "equalizer_enabled"
    const val KEY_EQUALIZER_PRESET: String = "equalizer_preset"
    const val KEY_EQUALIZER_BANDS: String = "equalizer_bands"
    const val KEY_PLAYER_ORIENTATION: String = "player_orientation"
    const val KEY_APP_LANGUAGE: String = "app_language"
    val DEFAULT_ROTATION_TRANSITION: RotationTransition = RotationTransition.SMOOTH
    val DEFAULT_FONT_SCALE: Float = FontScalePolicy.DEFAULT_SCALE
    val DEFAULT_PLAYER_ORIENTATION: PlayerOrientationOption = PlayerOrientationPolicy.DEFAULT_OPTION
    val DEFAULT_APP_LANGUAGE: AppLanguage = AppLanguagePolicy.DEFAULT_OPTION
    val DEFAULT_SUBTITLE_SIZE: SubtitleSize = SubtitleStylePolicy.DEFAULT_SIZE
    val DEFAULT_SUBTITLE_POSITION: SubtitlePosition = SubtitleStylePolicy.DEFAULT_POSITION
    val DEFAULT_SUBTITLE_BACKGROUND: SubtitleBackground = SubtitleStylePolicy.DEFAULT_BACKGROUND
    val DEFAULT_SUBTITLE_TEXT_COLOR: SubtitleTextColor = SubtitleStylePolicy.DEFAULT_TEXT_COLOR
    const val DEFAULT_EQUALIZER_ENABLED: Boolean = AudioEqualizerPolicy.DEFAULT_ENABLED
    val DEFAULT_EQUALIZER_PRESET: EqualizerPreset = AudioEqualizerPolicy.DEFAULT_PRESET

    fun parseThemeId(raw: String?): AppThemeId = AppThemeId.entries.firstOrNull { it.storageKey == raw } ?: AppThemeId.ZINC_LIGHT

    fun parseSpeedScope(raw: String?): SpeedApplyScope = when (raw) {
        "current_media" -> SpeedApplyScope.CURRENT_MEDIA
        "remember_globally" -> SpeedApplyScope.REMEMBER_GLOBALLY
        else -> SpeedApplyScope.REMEMBER_GLOBALLY
    }

    fun parseDoubleTapStep(raw: Long?): Long = if (raw != null && raw in DOUBLE_TAP_STEPS_MS) raw else DEFAULT_DOUBLE_TAP_STEP_MS

    fun parseResumeRewindSeconds(raw: Int?): Int = if (raw != null && raw in RESUME_REWIND_OPTIONS) raw else DEFAULT_RESUME_REWIND_SECONDS

    fun parseBoolean(raw: Boolean?, default: Boolean): Boolean = raw ?: default

    fun parseFollowSystemTheme(raw: Boolean?): Boolean = parseBoolean(raw, default = DEFAULT_FOLLOW_SYSTEM_THEME)

    fun parseOfflineMode(raw: Boolean?): Boolean = parseBoolean(raw, default = DEFAULT_OFFLINE_MODE)

    fun parseIncognitoPlayback(raw: Boolean?): Boolean = parseBoolean(raw, default = DEFAULT_INCOGNITO_PLAYBACK)

    fun parseAutoPipEnabled(raw: Boolean?): Boolean = parseBoolean(raw, default = DEFAULT_AUTO_PIP_ENABLED)

    fun parseAutoPlayNext(raw: Boolean?): Boolean = parseBoolean(raw, default = DEFAULT_AUTO_PLAY_NEXT)

    fun parsePersistentPlayerChrome(raw: Boolean?): Boolean = parseBoolean(raw, default = DEFAULT_PERSISTENT_PLAYER_CHROME)

    fun parseAbRepeatEnabled(raw: Boolean?): Boolean = parseBoolean(raw, default = DEFAULT_AB_REPEAT_ENABLED)

    fun parseAppIconStyle(raw: String?): AppIconStyle = AppIconStylePolicy.parse(raw)

    fun parseGestureHorizontalSeekEnabled(raw: Boolean?): Boolean = parseBoolean(raw, default = DEFAULT_GESTURE_HORIZONTAL_SEEK_ENABLED)

    fun parseGestureDoubleTapSeekEnabled(raw: Boolean?): Boolean = parseBoolean(raw, default = DEFAULT_GESTURE_DOUBLE_TAP_SEEK_ENABLED)

    fun parseGestureLongPressSpeedEnabled(raw: Boolean?): Boolean = parseBoolean(raw, default = DEFAULT_GESTURE_LONG_PRESS_SPEED_ENABLED)

    fun parseGestureStepSeekEnabled(raw: Boolean?): Boolean = parseBoolean(raw, default = DEFAULT_GESTURE_STEP_SEEK_ENABLED)

    /** 解析全屏旋转过渡存储键（instant/smooth），忽略大小写，未知键回退 SMOOTH。 */
    fun parseRotationTransitionKey(raw: String?): RotationTransition = RotationTransition.entries.firstOrNull { it.storageKey.equals(raw, ignoreCase = true) }
        ?: DEFAULT_ROTATION_TRANSITION

    /** 将全屏旋转过渡编码为存储键（instant/smooth）。 */
    fun encodeRotationTransitionKey(transition: RotationTransition): String = transition.storageKey

    fun parseSpeedPreservePitch(raw: Boolean?): Boolean = parseBoolean(raw, default = DEFAULT_SPEED_PRESERVE_PITCH)

    /** 解析临时倍速引导计数：null 与负数回退 0。 */
    fun parseSpeedGestureGuideCount(raw: Int?): Int = if (raw == null || raw < 0) DEFAULT_SPEED_GESTURE_GUIDE_COUNT else raw

    fun parseHapticsEnabled(raw: Boolean?): Boolean = parseBoolean(raw, default = DEFAULT_HAPTICS_ENABLED)

    fun parseSubtitleSize(raw: String?): SubtitleSize = SubtitleStylePolicy.parseSize(raw)

    fun parseSubtitlePosition(raw: String?): SubtitlePosition = SubtitleStylePolicy.parsePosition(raw)

    fun parseSubtitleBackground(raw: String?): SubtitleBackground = SubtitleStylePolicy.parseBackground(raw)

    fun parseSubtitleTextColor(raw: String?): SubtitleTextColor = SubtitleStylePolicy.parseTextColor(raw)

    fun parseLongPressSpeed(raw: Float?): Float {
        if (raw == null || raw.isNaN()) return PlaybackSpeedPolicy.LONG_PRESS_SPEED
        return LONG_PRESS_SPEED_OPTIONS.firstOrNull { kotlin.math.abs(it - raw) < 0.001f }
            ?: PlaybackSpeedPolicy.LONG_PRESS_SPEED
    }

    fun sanitizeSpeed(raw: Float): Float = PlaybackSpeedPolicy.clamp(raw)

    fun parseAppVolumeLevel(raw: Float?): Float {
        if (raw == null || raw.isNaN()) return VolumeGainPolicy.DEFAULT_LEVEL
        return VolumeGainPolicy.clampLevel(raw)
    }

    /** 解析应用内字体倍率：仅接受四档合法倍率，null、非有限数值与未知值回退 1.0f。 */
    fun parseFontScale(raw: Float?): Float {
        if (raw == null || !raw.isFinite()) return FontScalePolicy.DEFAULT_SCALE
        return FontScalePolicy.resolve(raw).scale
    }

    /** 解析字体大小存储键为倍率，未知键回退 1.0f。 */
    fun parseFontScaleKey(raw: String?): Float = FontScalePolicy.parse(raw).scale

    fun parseEqualizerEnabled(raw: Boolean?): Boolean = parseBoolean(raw, default = DEFAULT_EQUALIZER_ENABLED)

    /** 解析播放器屏幕方向存储键（auto/landscape/portrait），忽略大小写，未知键回退 AUTO。 */
    fun parsePlayerOrientationKey(raw: String?): PlayerOrientationOption = PlayerOrientationPolicy.parse(raw)

    /** 将播放器屏幕方向编码为存储键（auto/landscape/portrait）。 */
    fun encodePlayerOrientationKey(option: PlayerOrientationOption): String = option.storageKey

    /** 解析应用语言存储键（system/zh/en），忽略大小写，未知键回退 SYSTEM。 */
    fun parseAppLanguageKey(raw: String?): AppLanguage = AppLanguagePolicy.parse(raw)

    /** 将应用语言编码为存储键（system/zh/en）。 */
    fun encodeAppLanguageKey(language: AppLanguage): String = AppLanguagePolicy.storageKey(language)

    /** 解析均衡器预设存储键（小写枚举名），忽略大小写，未知键回退 FLAT。 */
    fun parseEqualizerPresetKey(raw: String?): EqualizerPreset = AudioEqualizerPolicy.parsePreset(raw)

    /** 将均衡器预设编码为存储键：小写枚举名（flat/rock/pop/classical/bass_boost/custom）。 */
    fun encodeEqualizerPresetKey(preset: EqualizerPreset): String = preset.name.lowercase()

    /** 将 5 段增益归一化后编码为逗号分隔字符串，如 "0,4,-1,2,3"。 */
    fun encodeEqualizerBandValues(values: List<Int>): String = AudioEqualizerPolicy.normalizeBandValues(values).joinToString(",")

    /** 解析逗号分隔的 5 段增益；null、空白、错长度或非法数字回退 5 段全 0，越界值逐段夹取。 */
    fun parseEqualizerBandValues(raw: String?): List<Int> {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return AudioEqualizerPolicy.resetCustom()
        val parts = trimmed.split(',').map { it.trim() }
        if (parts.size != AudioEqualizerPolicy.BAND_COUNT) {
            return AudioEqualizerPolicy.resetCustom()
        }
        val values = ArrayList<Int>(AudioEqualizerPolicy.BAND_COUNT)
        for (part in parts) {
            val parsed = part.toIntOrNull() ?: return AudioEqualizerPolicy.resetCustom()
            values += parsed
        }
        return AudioEqualizerPolicy.normalizeBandValues(values)
    }

    /** 解析首选语言：接受别名/区域变体并归一为常用语言码（zh/en/ja/ko/fr/de/es/ru/pt/it），空值与未知值统一回退空串（跟随默认）。 */
    fun parseLanguagePreference(raw: String?): String {
        val normalized = PlaybackTrackPolicy.normalizeLanguageTag(raw) ?: return DEFAULT_PREFERRED_LANGUAGE
        return if (normalized in PREFERRED_LANGUAGE_CODES) normalized else DEFAULT_PREFERRED_LANGUAGE
    }
}
