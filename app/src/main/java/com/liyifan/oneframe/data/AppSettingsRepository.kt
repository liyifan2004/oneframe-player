/*
[INPUT]: 依赖 android.content.Context、kotlinx.coroutines（CancellationException、flow）、util.AppLog、同包 AppLanguageStore 与 AppPreferences、data.undo（UndoRepository、UndoSnapshotKind）；依赖 domain（AppSettings、AppAppearance、AppAppearancePolicy、SettingsCodec、SpeedApplyScope、PlaybackSpeedPolicy、RotationTransition、SubtitleSize、SubtitlePosition、SubtitleBackground、SubtitleTextColor、FontScalePolicy、AudioEqualizerPolicy、EqualizerPreset、PlayerOrientationOption、PlayerOrientationPolicy、AppLanguage、AppLanguagePolicy、BackupJson 系列）
[OUTPUT]: 导出 AppSettingsRepository（设置读写与 StateFlow 观察，含主题外观（四档模式与三强调色）、倍速、长按倍速、快退步长、快进步长、横向滑动调进度/双击快进快退/长按临时倍速三个播放手势开关、单击后长按逐秒位移开关、全屏旋转过渡、倍速保持音高、临时倍速引导计数、触觉反馈开关、亮屏、后台播放、应用内音量、首选音轨/字幕语言、续播回退秒数、仅离线模式、无痕播放、自动画中画、播完自动下一集、增强动效开关、长动效开关、常驻进度条开关、字幕大小、字幕位置、字幕背景、字幕文字颜色、字体大小、均衡器启用/预设/5 段增益、播放器屏幕方向与应用语言；setAppearance、setGestureHorizontalSeekEnabled、setGestureDoubleTapSeekEnabled、setGestureLongPressSpeedEnabled、setGestureStepSeekEnabled、setRotationTransition、setSpeedPreservePitch、setSpeedGestureGuideCount、resetSpeedGestureGuide、setHapticsEnabled、setOfflineMode、setIncognitoPlayback、setAutoPipEnabled、setAutoPlayNext、setEnhancedMotionEnabled、setLongMotionEnabled、setSeekBackwardStepMs、setSeekForwardStepMs、setPersistentPlayerProgress、setSubtitleSize、setSubtitlePosition、setSubtitleBackground、setSubtitleTextColor、setFontScale、setEqualizerEnabled、setEqualizerPreset、setEqualizerBandValues、saveEqualizerState、setPlayerOrientation、setAbRepeatEnabled、setAppLanguage，snapshot 读取当前设置，applyBackup 经 SettingsCodec 清洗后整体写入 SharedPreferences 与 StateFlow，resetToDefaults 清空 app_settings 与轻量语言文件并回写默认 AppSettings 返回是否成功，captureRawSnapshot 编码 app_settings 与 app_language 全部键为带类型 JSON，restoreRawSnapshot 原子写回并刷新 StateFlow，resetToDefaultsUndoable 经 UndoRepository 快照可撤销重置，伴生对象 readPersistedAppLanguage(context) 委托 AppLanguageStore.current 轻量读取；internal 次构造可注入 AppPreferences、语言同步回调与原始快照存储供单测隔离 Context）与内部 RawSettingsSnapshot、RawSettingsSnapshotStore、SettingsSnapshotCodec
[POS]: data 层的应用设置持久化入口。经 AppPreferences 惰性封装的 app_settings 文件读写偏好（统一异常记录、apply/commit 语义与测试可替换后端），所有读取经 SettingsCodec 解析回退；外观以 theme_mode 与 accent 新键存储，读取时 theme_mode 缺失则用旧键 theme_id 与 follow_system_theme 经 AppAppearancePolicy.migrateLegacy 迁移并写回新键（保留旧键不动），写入只写新键；播放手势三个开关以 gesture_horizontal_seek_enabled/gesture_double_tap_seek_enabled/gesture_long_press_speed_enabled 键存布尔，缺失默认 true；单击后长按逐秒位移以 gesture_step_seek_enabled 键存布尔，缺失默认 true；全屏旋转过渡以 rotation_transition 键存 instant/smooth，缺失与非法回退 SMOOTH；倍速保持音高以 speed_preserve_pitch 键存布尔，缺失默认 true；临时倍速引导计数以 speed_gesture_guide_count 键存 Int，缺失与负数读取归一为 0，resetSpeedGestureGuide 归零该计数；触觉反馈以 haptics_enabled 键存布尔，缺失默认 true；播完自动下一集以 auto_play_next 键存布尔，读取 getBoolean 默认 true；增强动效以 enhanced_motion_enabled 键存布尔，长动效以 long_motion_enabled 键存布尔，缺失与非法均为 false；字体大小以 font_scale 键存 Float，仅接受四档合法倍率其余回退 1.0f；均衡器以 equalizer_enabled/equalizer_preset/equalizer_bands（逗号分隔 5 段增益）键持久化，增益写入前经 normalizeBandValues 夹取；播放器屏幕方向以 player_orientation 键存 auto/landscape/portrait；快退与快进步长以 seek_forward_step_ms/seek_backward_step_ms 键存 Long（读取兼容旧 double_tap_step_ms 作快进回退，缺失或非法回退 5 秒/10 秒）；常驻进度条以 persistent_player_progress 键存布尔（读取兼容旧 persistent_player_chrome，缺失默认 true，显式 false 保持关闭）；旧 persistent_player_title 键不再读写且不迁移；应用语言以 app_language 键存 system/zh/en（缺失与非法回退 SYSTEM），构造读取及每次语言变化（含 applyBackup）同步写入独立极小 app_language 单键文件（AppLanguageStore）供 attachBaseContext 与 AppLocale 读取进程内缓存；resetToDefaults 清空 app_settings 文件并通过 commit 确认后把 StateFlow 置为 AppSettings() 并把轻量语言文件恢复为 SYSTEM；captureRawSnapshot 通过 ContextRawSettingsSnapshotStore 经两份 AppPreferences（app_settings 与 app_language）readAll 读取全部键（含未知键与 Set<String>），任一读取失败抛异常使 perform 回滚不产生记录，编码由 SettingsSnapshotCodec 按类型完成；restoreRawSnapshot 解码后先读取原值，读取失败直接返回 false 不改偏好，否则经 AppPreferences.replaceAll 先后原子写回两文件、任一失败回滚原值并记录回滚失败再刷新 StateFlow 与语言同步；resetToDefaultsUndoable 在 undoRepository.perform 内先 captureSnapshot(APP_SETTINGS) 再 resetToDefaults，重置失败或快照捕获失败抛异常回滚且不产生记录，撤销日志写入或提交失败且偏好已重置时用事务内快照回滚偏好并记录回滚结果；不触碰媒体库数据库、缩略图缓存与其他 SharedPreferences；由 AppContainer 持有唯一实例并注入 CompositionLocal；设置备份导出读取 snapshot，导入调用 applyBackup；生产构造经 createPreferences(context) 以 appContext 创建 AppPreferences 并在语言变化/重置时调用 AppLanguageStore.update，测试构造以注入的 AppPreferences、languageSync 回调与原始快照存储复刻同一状态流与同步时机。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import android.content.Context
import com.liyifan.oneframe.data.undo.UndoRepository
import com.liyifan.oneframe.data.undo.UndoSnapshotKind
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppAppearancePolicy
import com.liyifan.oneframe.domain.AppIconStyle
import com.liyifan.oneframe.domain.AppIconStylePolicy
import com.liyifan.oneframe.domain.AppLanguage
import com.liyifan.oneframe.domain.AppLanguagePolicy
import com.liyifan.oneframe.domain.AppSettings
import com.liyifan.oneframe.domain.AudioEqualizerPolicy
import com.liyifan.oneframe.domain.BackupJson
import com.liyifan.oneframe.domain.BackupJsonArray
import com.liyifan.oneframe.domain.BackupJsonFormatException
import com.liyifan.oneframe.domain.BackupJsonObject
import com.liyifan.oneframe.domain.BackupJsonString
import com.liyifan.oneframe.domain.BackupJsonValue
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AppSettingsRepository private constructor(
    private val appContext: Context?,
    private val preferences: AppPreferences,
    private val languageSync: (AppLanguage) -> Unit,
    rawSnapshotStore: RawSettingsSnapshotStore?,
) {
    private val rawSnapshotStore: RawSettingsSnapshotStore? = rawSnapshotStore
        ?: appContext?.let { context ->
            ContextRawSettingsSnapshotStore(
                settingsPreferences = preferences,
                languagePreferences = AppPreferences(context, AppLanguageStore.PREFERENCES_NAME, TAG),
            )
        }

    constructor(context: Context) : this(
        appContext = context.applicationContext,
        preferences = createPreferences(context),
        languageSync = { language ->
            AppLanguageStore.update(context.applicationContext, language)
        },
        rawSnapshotStore = null,
    )

    /** 供 JVM 单测注入内存偏好后端、语言同步观察器与原始快照存储，不触碰 Android Context 与 SharedPreferences。 */
    internal constructor(
        preferences: AppPreferences,
        languageSync: (AppLanguage) -> Unit = {},
        rawSnapshotStore: RawSettingsSnapshotStore? = null,
    ) : this(
        appContext = null,
        preferences = preferences,
        languageSync = languageSync,
        rawSnapshotStore = rawSnapshotStore,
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
            appearance = normalizeAppearance(settings.appearance),
            speedScope = settings.speedScope,
            rememberedSpeed = SettingsCodec.sanitizeSpeed(settings.rememberedSpeed),
            seekForwardStepMs = SettingsCodec.parseSeekForwardStep(settings.seekForwardStepMs),
            seekBackwardStepMs = SettingsCodec.parseSeekBackwardStep(settings.seekBackwardStepMs),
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
            enhancedMotionEnabled = settings.enhancedMotionEnabled,
            longMotionEnabled = settings.longMotionEnabled,
            persistentPlayerProgress = settings.persistentPlayerProgress,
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

    /** 把 app_settings 与 app_language 全部键（含未知键，保留类型）编码为带类型 JSON 字符串。 */
    fun captureRawSnapshot(): String {
        val store = requireNotNull(rawSnapshotStore) { "当前构造未提供原始设置快照存储" }
        return SettingsSnapshotCodec.encode(store.capture())
    }

    /** 原子写回原始设置快照并刷新 StateFlow 与语言存储；失败返回 false 且不破坏原值。 */
    suspend fun restoreRawSnapshot(payload: String): Boolean {
        val snapshot = runCatching { SettingsSnapshotCodec.decode(payload) }.getOrElse { error ->
            AppLog.w(TAG, "解析设置快照失败", error)
            return false
        }
        val store = rawSnapshotStore ?: return false
        val restored = runCatching { store.restore(snapshot) }.getOrElse { error ->
            AppLog.w(TAG, "恢复设置快照失败", error)
            false
        }
        if (!restored) return false
        syncRestoredState()
        return true
    }

    /**
     * 恢复默认设置并写入可撤销快照；重置失败或快照捕获失败时不产生撤销记录并返回 false。
     * 若偏好已重置而撤销日志写入或事务提交失败，使用事务内捕获的快照回滚偏好并记录回滚结果。
     */
    suspend fun resetToDefaultsUndoable(undoRepository: UndoRepository, summary: String): Boolean {
        var capturedPayload: String? = null
        var resetApplied = false
        val failure = runCatching {
            undoRepository.perform(summary = summary, action = ACTION_RESET_SETTINGS) {
                val payload = captureRawSnapshot()
                capturedPayload = payload
                captureSnapshot(UndoSnapshotKind.APP_SETTINGS, payload)
                check(resetToDefaults()) { "重置默认设置失败" }
                resetApplied = true
            }
        }.exceptionOrNull()
        if (failure == null) return true
        val payload = capturedPayload
        if (resetApplied && payload != null) {
            rollbackResetSnapshot(payload)
        }
        if (failure is CancellationException) throw failure
        AppLog.w(TAG, "恢复默认设置失败", failure)
        return false
    }

    private suspend fun rollbackResetSnapshot(payload: String) {
        val outcome = runCatching { restoreRawSnapshot(payload) }
        if (outcome.getOrNull() != true) {
            AppLog.w(TAG, "回滚默认设置快照失败", outcome.exceptionOrNull())
        }
    }

    private fun syncRestoredState() {
        val restored = readSettings()
        if (appContext != null) {
            AppLanguageStore.update(appContext, restored.appLanguage)
        } else {
            languageSync(restored.appLanguage)
        }
        _settings.value = restored
    }

    fun setAppearance(appearance: AppAppearance) = update { it.copy(appearance = normalizeAppearance(appearance)) }

    fun setLongPressSpeed(speed: Float) = update { it.copy(longPressSpeed = SettingsCodec.parseLongPressSpeed(speed)) }

    fun setSpeedScope(speedScope: SpeedApplyScope) = update { it.copy(speedScope = speedScope) }

    /**
     * 只写入 remembered_speed 单键并同步 StateFlow，值未变化时直接返回：
     * 全局记住档在滑杆每次手动调整时都会调用，避免整份设置全键重写。
     */
    fun setRememberedSpeed(speed: Float) {
        val next = SettingsCodec.sanitizeSpeed(speed)
        val current = _settings.value
        if (next == current.rememberedSpeed) return
        preferences.edit("保存应用设置失败")
            .putFloat(KEY_REMEMBERED_SPEED, next)
            .apply()
        _settings.value = current.copy(rememberedSpeed = next)
    }

    fun setSeekForwardStepMs(stepMs: Long) = update { it.copy(seekForwardStepMs = SettingsCodec.parseSeekForwardStep(stepMs)) }

    fun setSeekBackwardStepMs(stepMs: Long) = update { it.copy(seekBackwardStepMs = SettingsCodec.parseSeekBackwardStep(stepMs)) }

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

    fun setEnhancedMotionEnabled(enabled: Boolean) = update { it.copy(enhancedMotionEnabled = enabled) }

    fun setLongMotionEnabled(enabled: Boolean) = update { it.copy(longMotionEnabled = enabled) }

    fun setPersistentPlayerProgress(enabled: Boolean) = update { it.copy(persistentPlayerProgress = enabled) }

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

    /**
     * 读取外观：theme_mode 存在时直接解析新键（accent 缺失回退默认 AMBER）；
     * theme_mode 缺失时用旧键 theme_id 与 follow_system_theme 经 AppAppearancePolicy.migrateLegacy 迁移，
     * 仅在存在旧键时写回新键并保留旧键以支持降级，空偏好不做写入。
     */
    private fun readAppearance(): AppAppearance {
        if (preferences.contains(AppAppearancePolicy.KEY_THEME_MODE)) {
            return AppAppearance(
                mode = AppAppearancePolicy.parseMode(
                    preferences.readString(AppAppearancePolicy.KEY_THEME_MODE, null),
                ),
                accent = AppAppearancePolicy.parseAccent(
                    preferences.readString(AppAppearancePolicy.KEY_ACCENT, null),
                ),
            )
        }
        val hasLegacyTheme = preferences.contains(AppAppearancePolicy.KEY_LEGACY_THEME_ID)
        val hasLegacyFollowSystem = preferences.contains(AppAppearancePolicy.KEY_LEGACY_FOLLOW_SYSTEM_THEME)
        val legacyFollowSystem = if (hasLegacyFollowSystem) {
            preferences.getBoolean(AppAppearancePolicy.KEY_LEGACY_FOLLOW_SYSTEM_THEME, false)
        } else {
            false
        }
        val migrated = AppAppearancePolicy.migrateLegacy(
            themeIdKey = if (hasLegacyTheme) {
                preferences.readString(AppAppearancePolicy.KEY_LEGACY_THEME_ID, null)
            } else {
                null
            },
            followSystemTheme = legacyFollowSystem,
        )
        if (hasLegacyTheme || hasLegacyFollowSystem) {
            preferences.edit("迁移主题外观设置失败")
                .putString(AppAppearancePolicy.KEY_THEME_MODE, migrated.mode.storageKey)
                .putString(AppAppearancePolicy.KEY_ACCENT, migrated.accent.storageKey)
                .apply()
        }
        return migrated
    }

    private fun normalizeAppearance(appearance: AppAppearance): AppAppearance = AppAppearance(
        mode = AppAppearancePolicy.parseMode(appearance.mode.storageKey),
        accent = AppAppearancePolicy.parseAccent(appearance.accent.storageKey),
    )

    private fun readSettings(): AppSettings {
        val rawSeekForwardStep = readRawSeekForwardStep()
        val rawSeekBackwardStep = readRawSeekBackwardStep()
        return AppSettings(
            appearance = readAppearance(),
            speedScope = SettingsCodec.parseSpeedScope(preferences.readString(KEY_SPEED_SCOPE, null)),
            rememberedSpeed = SettingsCodec.sanitizeSpeed(
                preferences.getFloat(KEY_REMEMBERED_SPEED, 1f),
            ),
            seekForwardStepMs = SettingsCodec.parseSeekForwardStep(rawSeekForwardStep),
            seekBackwardStepMs = SettingsCodec.parseSeekBackwardStep(rawSeekBackwardStep),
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
            enhancedMotionEnabled = SettingsCodec.parseEnhancedMotionEnabled(
                if (preferences.contains(SettingsCodec.KEY_ENHANCED_MOTION_ENABLED)) {
                    preferences.getBoolean(SettingsCodec.KEY_ENHANCED_MOTION_ENABLED, false)
                } else {
                    null
                },
            ),
            longMotionEnabled = SettingsCodec.parseLongMotionEnabled(
                if (preferences.contains(SettingsCodec.KEY_LONG_MOTION_ENABLED)) {
                    preferences.getBoolean(SettingsCodec.KEY_LONG_MOTION_ENABLED, false)
                } else {
                    null
                },
            ),
            persistentPlayerProgress = SettingsCodec.parsePersistentPlayerProgress(
                readRawPersistentFlag(
                    key = SettingsCodec.KEY_PERSISTENT_PLAYER_PROGRESS,
                    default = SettingsCodec.DEFAULT_PERSISTENT_PLAYER_PROGRESS,
                ),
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

    private fun readRawSeekForwardStep(): Long? = when {
        preferences.contains(SettingsCodec.KEY_SEEK_FORWARD_STEP_MS) ->
            preferences.getLong(SettingsCodec.KEY_SEEK_FORWARD_STEP_MS, SettingsCodec.DEFAULT_SEEK_FORWARD_STEP_MS)
        preferences.contains(KEY_DOUBLE_TAP_STEP) ->
            preferences.getLong(KEY_DOUBLE_TAP_STEP, SettingsCodec.DEFAULT_SEEK_FORWARD_STEP_MS)
        else -> null
    }

    private fun readRawSeekBackwardStep(): Long? = if (preferences.contains(SettingsCodec.KEY_SEEK_BACKWARD_STEP_MS)) {
        preferences.getLong(SettingsCodec.KEY_SEEK_BACKWARD_STEP_MS, SettingsCodec.DEFAULT_SEEK_BACKWARD_STEP_MS)
    } else {
        null
    }

    private fun readRawPersistentFlag(key: String, default: Boolean): Boolean? = when {
        preferences.contains(key) -> preferences.getBoolean(key, default)
        preferences.contains(SettingsCodec.LEGACY_KEY_PERSISTENT_PLAYER_CHROME) ->
            preferences.getBoolean(SettingsCodec.LEGACY_KEY_PERSISTENT_PLAYER_CHROME, default)
        else -> null
    }

    private fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        preferences.edit("保存应用设置失败")
            .putString(AppAppearancePolicy.KEY_THEME_MODE, next.appearance.mode.storageKey)
            .putString(AppAppearancePolicy.KEY_ACCENT, next.appearance.accent.storageKey)
            .putString(
                KEY_SPEED_SCOPE,
                when (next.speedScope) {
                    SpeedApplyScope.CURRENT_MEDIA -> "current_media"
                    SpeedApplyScope.REMEMBER_GLOBALLY -> "remember_globally"
                },
            )
            .putFloat(KEY_REMEMBERED_SPEED, next.rememberedSpeed)
            .putLong(SettingsCodec.KEY_SEEK_FORWARD_STEP_MS, next.seekForwardStepMs)
            .putLong(SettingsCodec.KEY_SEEK_BACKWARD_STEP_MS, next.seekBackwardStepMs)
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
            .putBoolean(SettingsCodec.KEY_ENHANCED_MOTION_ENABLED, next.enhancedMotionEnabled)
            .putBoolean(SettingsCodec.KEY_LONG_MOTION_ENABLED, next.longMotionEnabled)
            .putBoolean(SettingsCodec.KEY_PERSISTENT_PLAYER_PROGRESS, next.persistentPlayerProgress)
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
        const val ACTION_RESET_SETTINGS = "reset_settings"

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

/** 原始偏好快照：settings 为 app_settings 全部键，language 为 app_language 小文件全部键。 */
internal data class RawSettingsSnapshot(
    val settings: Map<String, Any?>,
    val language: Map<String, Any?>,
)

/** 原始偏好快照读写后端：生产实现读写 SharedPreferences，单测可注入假实现模拟失败。 */
internal interface RawSettingsSnapshotStore {
    fun capture(): RawSettingsSnapshot

    fun restore(snapshot: RawSettingsSnapshot): Boolean
}

internal class ContextRawSettingsSnapshotStore(
    private val settingsPreferences: AppPreferences,
    private val languagePreferences: AppPreferences,
) : RawSettingsSnapshotStore {
    override fun capture(): RawSettingsSnapshot = RawSettingsSnapshot(
        settings = settingsPreferences.readAll("read settings snapshot failed")
            ?: error("capture settings snapshot failed"),
        language = languagePreferences.readAll("read language snapshot failed")
            ?: error("capture language snapshot failed"),
    )

    override fun restore(snapshot: RawSettingsSnapshot): Boolean {
        val originalSettings = settingsPreferences.readAll("read settings snapshot failed") ?: return false
        val originalLanguage = languagePreferences.readAll("read language snapshot failed") ?: return false
        if (write(snapshot)) return true
        rollback(RawSettingsSnapshot(settings = originalSettings, language = originalLanguage))
        return false
    }

    private fun rollback(original: RawSettingsSnapshot) {
        if (!write(original)) {
            AppLog.w(AppSettingsRepository.TAG, "回滚设置快照失败")
        }
    }

    private fun write(snapshot: RawSettingsSnapshot): Boolean {
        if (!settingsPreferences.replaceAll(snapshot.settings, "write settings snapshot failed")) return false
        return languagePreferences.replaceAll(snapshot.language, "write language snapshot failed")
    }
}

private fun invalidSnapshot(message: String): Nothing = throw IllegalArgumentException(message)

private fun decodeSnapshotFloat(raw: String): Float = when (raw) {
    "NaN" -> Float.NaN
    "Infinity" -> Float.POSITIVE_INFINITY
    "-Infinity" -> Float.NEGATIVE_INFINITY
    else -> raw.toFloatOrNull() ?: invalidSnapshot("invalid float value")
}

private fun decodeSnapshotString(value: BackupJsonValue?): String = (value as? BackupJsonString)?.value
    ?: invalidSnapshot("settings snapshot scalar must be a string")

private fun decodeSnapshotStringSet(value: BackupJsonValue?): Set<String> {
    val array = value as? BackupJsonArray ?: invalidSnapshot("string set must be an array")
    val result = LinkedHashSet<String>()
    array.items.forEach { item ->
        val text = (item as? BackupJsonString)?.value ?: invalidSnapshot("string set element must be a string")
        result += text
    }
    return result
}

internal object SettingsSnapshotCodec {
    fun encode(snapshot: RawSettingsSnapshot): String = buildString {
        append('{').append(BackupJson.quote("settings")).append(':')
        SnapshotJsonCodec.appendMap(this, snapshot.settings)
        append(',').append(BackupJson.quote("language")).append(':')
        SnapshotJsonCodec.appendMap(this, snapshot.language)
        append('}')
    }

    fun decode(raw: String): RawSettingsSnapshot {
        val root = try {
            BackupJson.parseObject(raw)
        } catch (error: BackupJsonFormatException) {
            throw IllegalArgumentException("invalid settings snapshot json", error)
        }
        return RawSettingsSnapshot(
            settings = SnapshotJsonCodec.decodeMap(root["settings"], "settings"),
            language = SnapshotJsonCodec.decodeMap(root["language"], "language"),
        )
    }
}

private object SnapshotJsonCodec {
    private const val KEY_TYPE = "type"
    private const val KEY_VALUE = "value"
    private const val TYPE_STRING = "string"
    private const val TYPE_BOOLEAN = "boolean"
    private const val TYPE_INT = "int"
    private const val TYPE_LONG = "long"
    private const val TYPE_FLOAT = "float"
    private const val TYPE_STRING_SET = "stringSet"

    fun appendMap(target: StringBuilder, values: Map<String, Any?>) {
        target.append('{')
        var first = true
        values.forEach { (key, value) ->
            if (!first) target.append(',')
            first = false
            target.append(BackupJson.quote(key)).append(':').append(encodeValue(value))
        }
        target.append('}')
    }

    fun decodeMap(value: BackupJsonValue?, label: String): Map<String, Any?> {
        val obj = value as? BackupJsonObject ?: invalidSnapshot("settings snapshot $label must be an object")
        val result = LinkedHashMap<String, Any?>()
        obj.entries.forEach { (key, cell) -> result[key] = decodeValue(cell) }
        return result
    }

    private fun encodeValue(value: Any?): String = when (value) {
        is String -> typed(TYPE_STRING, BackupJson.quote(value))
        is Boolean -> typed(TYPE_BOOLEAN, BackupJson.quote(value.toString()))
        is Int -> typed(TYPE_INT, BackupJson.quote(value.toString()))
        is Long -> typed(TYPE_LONG, BackupJson.quote(value.toString()))
        is Float -> typed(TYPE_FLOAT, BackupJson.quote(encodeFloat(value)))
        is Set<*> -> encodeStringSet(value)
        else -> invalidSnapshot("unsupported settings snapshot value type")
    }

    private fun typed(type: String, valueJson: String?): String = buildString {
        append('{').append(BackupJson.quote(KEY_TYPE)).append(':').append(BackupJson.quote(type))
        if (valueJson != null) {
            append(',').append(BackupJson.quote(KEY_VALUE)).append(':').append(valueJson)
        }
        append('}')
    }

    private fun encodeStringSet(values: Set<*>): String = buildString {
        append('{').append(BackupJson.quote(KEY_TYPE)).append(':').append(BackupJson.quote(TYPE_STRING_SET))
        append(',').append(BackupJson.quote(KEY_VALUE)).append(":[")
        var first = true
        values.forEach { element ->
            if (!first) append(',')
            first = false
            val text = element as? String ?: invalidSnapshot("string set contains non-string value")
            append(BackupJson.quote(text))
        }
        append("]}")
    }

    private fun decodeValue(value: BackupJsonValue): Any? {
        val obj = value as? BackupJsonObject ?: invalidSnapshot("settings snapshot value must be an object")
        val type = (obj.entries[KEY_TYPE] as? BackupJsonString)?.value
            ?: invalidSnapshot("settings snapshot value missing type")
        return decodeTypedValue(type, obj.entries[KEY_VALUE])
    }

    private fun decodeTypedValue(type: String, raw: BackupJsonValue?): Any? = when (type) {
        TYPE_STRING -> decodeSnapshotString(raw)
        TYPE_BOOLEAN -> decodeBoolean(raw)
        TYPE_INT -> decodeSnapshotString(raw).toIntOrNull() ?: invalidSnapshot("invalid int value")
        TYPE_LONG -> decodeSnapshotString(raw).toLongOrNull() ?: invalidSnapshot("invalid long value")
        TYPE_FLOAT -> decodeSnapshotFloat(decodeSnapshotString(raw))
        TYPE_STRING_SET -> decodeSnapshotStringSet(raw)
        else -> invalidSnapshot("unknown settings snapshot value type")
    }

    private fun decodeBoolean(raw: BackupJsonValue?): Boolean = when (decodeSnapshotString(raw)) {
        "true" -> true
        "false" -> false
        else -> invalidSnapshot("invalid boolean value")
    }

    private fun encodeFloat(value: Float): String = when {
        value.isNaN() -> "NaN"
        value == Float.POSITIVE_INFINITY -> "Infinity"
        value == Float.NEGATIVE_INFINITY -> "-Infinity"
        else -> value.toString()
    }
}
