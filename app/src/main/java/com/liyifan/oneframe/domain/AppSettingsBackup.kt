/*
[INPUT]: 依赖同包的 AppSettings、AppAppearance、AppAccentId、AppAppearancePolicy、SpeedApplyScope、RotationTransition、SettingsCodec、PlaybackSpeedPolicy、VolumeGainPolicy、PlayerOrientationPolicy、AppLanguage、AppLanguagePolicy 与共享 BackupJson 解析/转义工具；仅使用 Kotlin 标准库（不依赖 Android org.json）；依赖同包 UserFacingText/DomainStringKey（及 DomainPluralKey）读取本地化用户文案资源
[OUTPUT]: 导出 AppSettingsBackup（VERSION=2、兼容解码 v1/v2、MAX_BYTES=64KB、encode 生成含 themeMode、accent、autoPlayNext、subtitleTextColor、subtitlePosition、hapticsEnabled、gestureStepSeekEnabled、rotationTransition、speedPreservePitch 与 speedGestureGuideCount 的紧凑 JSON、decode 返回 DecodeResult.Success/Failure，Failure 携带本地化 message、BackupDecodeError 结构化错误类型与可选 fieldName/position，并校验设置字段特征与拒绝媒体库预留 items 结构）、BackupDecodeError 枚举（EMPTY、FILE_TOO_LARGE、INVALID_JSON、INVALID_JSON_ROOT、UNSUPPORTED_VERSION、NOT_SETTINGS_BACKUP、FIELD_TYPE_ERROR、FIELD_VALUE_INVALID、MISSING_ITEMS、ENTRY_NOT_OBJECT、ENTRY_MISSING_URI、ENTRY_EMPTY_URI、ENTRY_STRUCTURE_INVALID、UNKNOWN）
[POS]: domain 层的设置备份纯编解码规则。设置页导出读取 AppSettingsRepository.snapshot 后调用 encode；导入读取文件文本后调用 decode，先拒绝含媒体库 items 数组的文件，再校验版本为 1 或 2 且至少含一个已识别的设置字段，校验字段类型后经 SettingsCodec 夹取/回退默认，未知字段忽略；v2 包含 themeMode 与 accent 新外观字段（导入兼容旧键 themeId/followSystemTheme 并走 AppAppearancePolicy.migrateLegacy）、preferredAudioLanguage、preferredSubtitleLanguage、resumeRewindSeconds、offlineMode、incognitoPlayback、autoPipEnabled、布尔 autoPlayNext、数值 seekForwardStepMs 与 seekBackwardStepMs（导入兼容旧键 doubleTapSeekStepMs 并回退为快进步长）、布尔 persistentPlayerTitle 与 persistentPlayerProgress（导入兼容旧键 persistentPlayerChrome）、subtitleSize、subtitlePosition（low/standard/high）、subtitleBackground、subtitleTextColor、数值 fontScale、布尔 gestureHorizontalSeekEnabled、布尔 gestureDoubleTapSeekEnabled、布尔 gestureLongPressSpeedEnabled、布尔 gestureStepSeekEnabled、字符串 rotationTransition（instant/smooth）、布尔 speedPreservePitch、整数 speedGestureGuideCount（非整数或越界回落 0、负数回落 0）、布尔 equalizerEnabled、字符串 equalizerPreset（小写枚举名）、字符串 equalizerBands（逗号分隔 5 整数）、字符串 playerOrientation（auto/landscape/portrait）、布尔 hapticsEnabled 与字符串 appLanguage（system/zh/en），旧备份缺失字段回落默认（外观默认 LIGHT + AMBER，应用图标黑框白芯、自动画中画关闭、播完自动下一集开启、常驻标题与常驻进度条开启、快退 5 秒快进 10 秒、播放手势三个开关开启、逐秒位移开关开启、旋转过渡 SMOOTH、倍速保持音高开启、临时倍速引导计数 0、触觉反馈开启、字幕大小 STANDARD、位置 STANDARD、背景 SEMI、文字颜色 WHITE、字体倍率 1.0f、均衡器关闭/FLAT/全 0、屏幕方向 AUTO、应用语言 SYSTEM），fontScale 非法数值、字幕位置非法字符串回退 STANDARD、均衡器非法值、屏幕方向非法值、旋转过渡非法值与应用语言非法值回退默认，字段类型不符触发类型失败。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

enum class BackupDecodeError {
    EMPTY,
    FILE_TOO_LARGE,
    INVALID_JSON,
    INVALID_JSON_ROOT,
    UNSUPPORTED_VERSION,
    NOT_SETTINGS_BACKUP,
    FIELD_TYPE_ERROR,
    FIELD_VALUE_INVALID,
    MISSING_ITEMS,
    ENTRY_NOT_OBJECT,
    ENTRY_MISSING_URI,
    ENTRY_EMPTY_URI,
    ENTRY_STRUCTURE_INVALID,
    UNKNOWN,
}

object AppSettingsBackup {
    const val VERSION: Int = 2
    private const val LEGACY_VERSION: Int = 1
    const val MAX_BYTES: Int = 64 * 1024

    /** 设置备份可识别字段：至少命中一个才视为设置备份，避免任意 v1/v2 JSON 覆盖为默认设置。 */
    private val SETTINGS_FIELDS: Set<String> = setOf(
        "themeMode",
        "accent",
        "themeId",
        "followSystemTheme",
        "speedScope",
        "rememberedSpeed",
        "seekForwardStepMs",
        "seekBackwardStepMs",
        "doubleTapSeekStepMs",
        "gestureHorizontalSeekEnabled",
        "gestureDoubleTapSeekEnabled",
        "gestureLongPressSpeedEnabled",
        "gestureStepSeekEnabled",
        "rotationTransition",
        "speedPreservePitch",
        "speedGestureGuideCount",
        "hapticsEnabled",
        "keepScreenOnVideo",
        "backgroundPlayback",
        "longPressSpeed",
        "appVolumeLevel",
        "preferredAudioLanguage",
        "preferredSubtitleLanguage",
        "resumeRewindSeconds",
        "offlineMode",
        "incognitoPlayback",
        "autoPipEnabled",
        "autoPlayNext",
        "persistentPlayerTitle",
        "persistentPlayerProgress",
        "persistentPlayerChrome",
        "abRepeatEnabled",
        "appIconStyle",
        "subtitleSize",
        "subtitlePosition",
        "subtitleBackground",
        "subtitleTextColor",
        "fontScale",
        "equalizerEnabled",
        "equalizerPreset",
        "equalizerBands",
        "playerOrientation",
        "appLanguage",
    )

    sealed interface DecodeResult {
        data class Success(val settings: AppSettings) : DecodeResult
        data class Failure(
            val message: String,
            val errorKind: BackupDecodeError = BackupDecodeError.UNKNOWN,
            val fieldName: String? = null,
            val position: Int? = null,
        ) : DecodeResult
    }

    fun encode(settings: AppSettings): String = buildString {
        append('{')
        append("\"version\":").append(VERSION)
        append(",\"themeMode\":").append(BackupJson.quote(settings.appearance.mode.storageKey))
        append(",\"accent\":").append(BackupJson.quote(settings.appearance.accent.storageKey))
        append(",\"speedScope\":").append(BackupJson.quote(speedScopeKey(settings.speedScope)))
        append(",\"rememberedSpeed\":").append(formatFloat(settings.rememberedSpeed, 1f))
        append(",\"seekForwardStepMs\":").append(settings.seekForwardStepMs)
        append(",\"seekBackwardStepMs\":").append(settings.seekBackwardStepMs)
        append(",\"gestureHorizontalSeekEnabled\":").append(settings.gestureHorizontalSeekEnabled)
        append(",\"gestureDoubleTapSeekEnabled\":").append(settings.gestureDoubleTapSeekEnabled)
        append(",\"gestureLongPressSpeedEnabled\":").append(settings.gestureLongPressSpeedEnabled)
        append(",\"gestureStepSeekEnabled\":").append(settings.gestureStepSeekEnabled)
        append(",\"rotationTransition\":").append(
            BackupJson.quote(SettingsCodec.encodeRotationTransitionKey(settings.rotationTransition)),
        )
        append(",\"speedPreservePitch\":").append(settings.speedPreservePitch)
        append(",\"speedGestureGuideCount\":").append(
            SettingsCodec.parseSpeedGestureGuideCount(settings.speedGestureGuideCount),
        )
        append(",\"keepScreenOnVideo\":").append(settings.keepScreenOnVideo)
        append(",\"backgroundPlayback\":").append(settings.backgroundPlayback)
        append(",\"longPressSpeed\":").append(formatFloat(settings.longPressSpeed, PlaybackSpeedPolicy.LONG_PRESS_SPEED))
        append(",\"appVolumeLevel\":").append(formatFloat(settings.appVolumeLevel, VolumeGainPolicy.DEFAULT_LEVEL))
        append(",\"preferredAudioLanguage\":").append(BackupJson.quote(settings.preferredAudioLanguage))
        append(",\"preferredSubtitleLanguage\":").append(BackupJson.quote(settings.preferredSubtitleLanguage))
        append(",\"resumeRewindSeconds\":").append(settings.resumeRewindSeconds)
        append(",\"offlineMode\":").append(settings.offlineMode)
        append(",\"incognitoPlayback\":").append(settings.incognitoPlayback)
        append(",\"autoPipEnabled\":").append(settings.autoPipEnabled)
        append(",\"autoPlayNext\":").append(settings.autoPlayNext)
        append(",\"persistentPlayerTitle\":").append(settings.persistentPlayerTitle)
        append(",\"persistentPlayerProgress\":").append(settings.persistentPlayerProgress)
        append(",\"abRepeatEnabled\":").append(settings.abRepeatEnabled)
        append(",\"appIconStyle\":").append(BackupJson.quote(AppIconStylePolicy.storageKey(settings.appIconStyle)))
        append(",\"subtitleSize\":").append(BackupJson.quote(settings.subtitleSize.storageKey))
        append(",\"subtitlePosition\":").append(BackupJson.quote(settings.subtitlePosition.storageKey))
        append(",\"subtitleBackground\":").append(BackupJson.quote(settings.subtitleBackground.storageKey))
        append(",\"subtitleTextColor\":").append(BackupJson.quote(settings.subtitleTextColor.storageKey))
        append(",\"fontScale\":").append(
            formatFloat(SettingsCodec.parseFontScale(settings.fontScale), FontScalePolicy.DEFAULT_SCALE),
        )
        append(",\"equalizerEnabled\":").append(settings.equalizerEnabled)
        append(",\"equalizerPreset\":").append(
            BackupJson.quote(SettingsCodec.encodeEqualizerPresetKey(settings.equalizerPreset)),
        )
        append(",\"equalizerBands\":").append(
            BackupJson.quote(SettingsCodec.encodeEqualizerBandValues(settings.equalizerBandValues)),
        )
        append(",\"playerOrientation\":").append(
            BackupJson.quote(SettingsCodec.encodePlayerOrientationKey(settings.playerOrientation)),
        )
        append(",\"hapticsEnabled\":").append(settings.hapticsEnabled)
        append(",\"appLanguage\":").append(
            BackupJson.quote(SettingsCodec.encodeAppLanguageKey(settings.appLanguage)),
        )
        append('}')
    }

    fun decode(raw: String): DecodeResult {
        if (raw.isBlank()) {
            return DecodeResult.Failure(
                UserFacingText.string(DomainStringKey.BACKUP_EMPTY),
                BackupDecodeError.EMPTY,
            )
        }
        if (raw.length > MAX_BYTES) {
            return DecodeResult.Failure(
                UserFacingText.string(
                    DomainStringKey.BACKUP_FILE_TOO_LARGE_FORMAT,
                    "${MAX_BYTES / 1024}KB",
                ),
                BackupDecodeError.FILE_TOO_LARGE,
            )
        }
        val root = try {
            BackupJson.parseObject(raw)
        } catch (error: BackupJsonFormatException) {
            return DecodeResult.Failure(
                UserFacingText.string(DomainStringKey.BACKUP_INVALID_JSON),
                BackupDecodeError.INVALID_JSON,
            )
        }
        return try {
            decodeFields(root)
        } catch (error: FieldTypeException) {
            DecodeResult.Failure(
                message = UserFacingText.string(
                    DomainStringKey.BACKUP_FIELD_TYPE_ERROR_FORMAT,
                    error.field,
                ),
                errorKind = BackupDecodeError.FIELD_TYPE_ERROR,
                fieldName = error.field,
            )
        }
    }

    private fun decodeFields(root: Map<String, BackupJsonValue>): DecodeResult {
        if (root["items"] is BackupJsonArray) {
            return DecodeResult.Failure(
                UserFacingText.string(DomainStringKey.BACKUP_IS_LIBRARY_BACKUP),
                BackupDecodeError.NOT_SETTINGS_BACKUP,
            )
        }
        val version = (root["version"] as? BackupJsonNumber)?.value
        val supportedVersion = version == LEGACY_VERSION.toDouble() || version == VERSION.toDouble()
        if (!supportedVersion) {
            return DecodeResult.Failure(
                UserFacingText.string(
                    DomainStringKey.BACKUP_UNSUPPORTED_SETTINGS_VERSION_FORMAT,
                    VERSION,
                ),
                BackupDecodeError.UNSUPPORTED_VERSION,
            )
        }
        if (root.keys.none { key -> key in SETTINGS_FIELDS }) {
            return DecodeResult.Failure(
                UserFacingText.string(DomainStringKey.BACKUP_NOT_SETTINGS),
                BackupDecodeError.NOT_SETTINGS_BACKUP,
            )
        }
        val defaults = AppSettings()
        val appearance = decodeAppearance(root)
        val speedScope = SettingsCodec.parseSpeedScope(root.optionalString("speedScope"))
        val rememberedSpeed = root.optionalNumber("rememberedSpeed")?.let { value ->
            SettingsCodec.sanitizeSpeed(value.toFloat())
        } ?: defaults.rememberedSpeed
        // 旧备份只有 doubleTapSeekStepMs（原语义为快进步长），仅在缺少新键时作为快进回退。
        val forwardRaw = root.optionalNumber("seekForwardStepMs") ?: root.optionalNumber("doubleTapSeekStepMs")
        val seekForwardStepMs = SettingsCodec.parseSeekForwardStep(
            forwardRaw?.takeIf { value -> value.isFinite() && value == kotlin.math.floor(value) }?.toLong(),
        )
        val seekBackwardStepMs = SettingsCodec.parseSeekBackwardStep(
            root.optionalNumber("seekBackwardStepMs")
                ?.takeIf { value -> value.isFinite() && value == kotlin.math.floor(value) }
                ?.toLong(),
        )
        val gestureHorizontalSeekEnabled = SettingsCodec.parseGestureHorizontalSeekEnabled(
            root.optionalBoolean("gestureHorizontalSeekEnabled"),
        )
        val gestureDoubleTapSeekEnabled = SettingsCodec.parseGestureDoubleTapSeekEnabled(
            root.optionalBoolean("gestureDoubleTapSeekEnabled"),
        )
        val gestureLongPressSpeedEnabled = SettingsCodec.parseGestureLongPressSpeedEnabled(
            root.optionalBoolean("gestureLongPressSpeedEnabled"),
        )
        val gestureStepSeekEnabled = SettingsCodec.parseGestureStepSeekEnabled(
            root.optionalBoolean("gestureStepSeekEnabled"),
        )
        val rotationTransition = SettingsCodec.parseRotationTransitionKey(
            root.optionalString("rotationTransition"),
        )
        val speedPreservePitch = SettingsCodec.parseSpeedPreservePitch(
            root.optionalBoolean("speedPreservePitch"),
        )
        val speedGestureGuideCount = SettingsCodec.parseSpeedGestureGuideCount(
            root.optionalWholeInt("speedGestureGuideCount"),
        )
        val hapticsEnabled = SettingsCodec.parseHapticsEnabled(
            root.optionalBoolean("hapticsEnabled"),
        )
        val keepScreenOnVideo = SettingsCodec.parseBoolean(
            root.optionalBoolean("keepScreenOnVideo"),
            default = defaults.keepScreenOnVideo,
        )
        val backgroundPlayback = SettingsCodec.parseBoolean(
            root.optionalBoolean("backgroundPlayback"),
            default = defaults.backgroundPlayback,
        )
        val longPressSpeed = SettingsCodec.parseLongPressSpeed(
            root.optionalNumber("longPressSpeed")?.toFloat(),
        )
        val appVolumeLevel = SettingsCodec.parseAppVolumeLevel(
            root.optionalNumber("appVolumeLevel")?.toFloat(),
        )
        val preferredAudioLanguage = SettingsCodec.parseLanguagePreference(
            root.optionalString("preferredAudioLanguage"),
        )
        val preferredSubtitleLanguage = SettingsCodec.parseLanguagePreference(
            root.optionalString("preferredSubtitleLanguage"),
        )
        val resumeRewindSeconds = root.optionalNumber("resumeRewindSeconds").let { value ->
            val wholeSeconds = if (
                value != null &&
                value.isFinite() &&
                value == kotlin.math.floor(value) &&
                value >= Int.MIN_VALUE.toDouble() &&
                value <= Int.MAX_VALUE.toDouble()
            ) {
                value.toInt()
            } else {
                null
            }
            SettingsCodec.parseResumeRewindSeconds(wholeSeconds)
        }
        val offlineMode = SettingsCodec.parseOfflineMode(root.optionalBoolean("offlineMode"))
        val incognitoPlayback = SettingsCodec.parseIncognitoPlayback(
            root.optionalBoolean("incognitoPlayback"),
        )
        val autoPipEnabled = SettingsCodec.parseAutoPipEnabled(
            root.optionalBoolean("autoPipEnabled"),
        )
        val autoPlayNext = SettingsCodec.parseAutoPlayNext(
            root.optionalBoolean("autoPlayNext"),
        )
        val legacyPersistentPlayerChrome = root.optionalBoolean("persistentPlayerChrome")
        val persistentPlayerTitle = SettingsCodec.parsePersistentPlayerTitle(
            root.optionalBoolean("persistentPlayerTitle") ?: legacyPersistentPlayerChrome,
        )
        val persistentPlayerProgress = SettingsCodec.parsePersistentPlayerProgress(
            root.optionalBoolean("persistentPlayerProgress") ?: legacyPersistentPlayerChrome,
        )
        val abRepeatEnabled = SettingsCodec.parseAbRepeatEnabled(
            root.optionalBoolean("abRepeatEnabled"),
        )
        val appIconStyle = SettingsCodec.parseAppIconStyle(
            root.optionalString("appIconStyle"),
        )
        val subtitleSize = SettingsCodec.parseSubtitleSize(
            root.optionalString("subtitleSize"),
        )
        val subtitlePosition = SettingsCodec.parseSubtitlePosition(
            root.optionalString("subtitlePosition"),
        )
        val subtitleBackground = SettingsCodec.parseSubtitleBackground(
            root.optionalString("subtitleBackground"),
        )
        val subtitleTextColor = SettingsCodec.parseSubtitleTextColor(
            root.optionalString("subtitleTextColor"),
        )
        val fontScale = SettingsCodec.parseFontScale(
            root.optionalNumber("fontScale")?.toFloat(),
        )
        val equalizerEnabled = SettingsCodec.parseEqualizerEnabled(
            root.optionalBoolean("equalizerEnabled"),
        )
        val equalizerPreset = SettingsCodec.parseEqualizerPresetKey(
            root.optionalString("equalizerPreset"),
        )
        val equalizerBandValues = SettingsCodec.parseEqualizerBandValues(
            root.optionalString("equalizerBands"),
        )
        val playerOrientation = SettingsCodec.parsePlayerOrientationKey(
            root.optionalString("playerOrientation"),
        )
        val appLanguage = SettingsCodec.parseAppLanguageKey(
            root.optionalString("appLanguage"),
        )
        return DecodeResult.Success(
            AppSettings(
                appearance = appearance,
                speedScope = speedScope,
                rememberedSpeed = rememberedSpeed,
                seekForwardStepMs = seekForwardStepMs,
                seekBackwardStepMs = seekBackwardStepMs,
                gestureHorizontalSeekEnabled = gestureHorizontalSeekEnabled,
                gestureDoubleTapSeekEnabled = gestureDoubleTapSeekEnabled,
                gestureLongPressSpeedEnabled = gestureLongPressSpeedEnabled,
                gestureStepSeekEnabled = gestureStepSeekEnabled,
                rotationTransition = rotationTransition,
                speedPreservePitch = speedPreservePitch,
                speedGestureGuideCount = speedGestureGuideCount,
                hapticsEnabled = hapticsEnabled,
                keepScreenOnVideo = keepScreenOnVideo,
                backgroundPlayback = backgroundPlayback,
                longPressSpeed = longPressSpeed,
                appVolumeLevel = appVolumeLevel,
                preferredAudioLanguage = preferredAudioLanguage,
                preferredSubtitleLanguage = preferredSubtitleLanguage,
                resumeRewindSeconds = resumeRewindSeconds,
                offlineMode = offlineMode,
                incognitoPlayback = incognitoPlayback,
                autoPipEnabled = autoPipEnabled,
                autoPlayNext = autoPlayNext,
                persistentPlayerTitle = persistentPlayerTitle,
                persistentPlayerProgress = persistentPlayerProgress,
                abRepeatEnabled = abRepeatEnabled,
                appIconStyle = appIconStyle,
                subtitleSize = subtitleSize,
                subtitlePosition = subtitlePosition,
                subtitleBackground = subtitleBackground,
                subtitleTextColor = subtitleTextColor,
                fontScale = fontScale,
                equalizerEnabled = equalizerEnabled,
                equalizerPreset = equalizerPreset,
                equalizerBandValues = equalizerBandValues,
                playerOrientation = playerOrientation,
                appLanguage = appLanguage,
            ),
        )
    }

    /**
     * 解析外观：存在新键 themeMode 或 accent 时按新键解析（缺失项回退默认）；
     * 两者均缺失时读取旧键 themeId 与 followSystemTheme 经 AppAppearancePolicy.migrateLegacy 迁移。
     */
    private fun decodeAppearance(root: Map<String, BackupJsonValue>): AppAppearance {
        val hasNewKeys = root.containsKey("themeMode") || root.containsKey("accent")
        if (!hasNewKeys) {
            val legacyFollowSystem = root.optionalBoolean("followSystemTheme") ?: false
            return AppAppearancePolicy.migrateLegacy(
                themeIdKey = root.optionalString("themeId"),
                followSystemTheme = legacyFollowSystem,
            )
        }
        return AppAppearance(
            mode = AppAppearancePolicy.parseMode(root.optionalString("themeMode")),
            accent = AppAppearancePolicy.parseAccent(root.optionalString("accent")),
        )
    }

    private fun speedScopeKey(speedScope: SpeedApplyScope): String = when (speedScope) {
        SpeedApplyScope.CURRENT_MEDIA -> "current_media"
        SpeedApplyScope.REMEMBER_GLOBALLY -> "remember_globally"
    }

    private fun formatFloat(value: Float, fallback: Float): String {
        if (!value.isFinite()) return fallback.toString()
        return value.toString()
    }

    private fun Map<String, BackupJsonValue>.optionalString(key: String): String? = when (val value = this[key]) {
        null -> null
        is BackupJsonString -> value.value
        else -> throw FieldTypeException(key)
    }

    private fun Map<String, BackupJsonValue>.optionalBoolean(key: String): Boolean? = when (val value = this[key]) {
        null -> null
        is BackupJsonBoolean -> value.value
        else -> throw FieldTypeException(key)
    }

    private fun Map<String, BackupJsonValue>.optionalNumber(key: String): Double? = when (val value = this[key]) {
        null -> null
        is BackupJsonNumber -> value.value
        else -> throw FieldTypeException(key)
    }

    /** 读取整数数值字段：缺失、非整数、非有限或超出 Int 范围返回 null。 */
    private fun Map<String, BackupJsonValue>.optionalWholeInt(key: String): Int? {
        val value = optionalNumber(key) ?: return null
        if (!value.isFinite() || value != kotlin.math.floor(value)) return null
        if (value < Int.MIN_VALUE.toDouble() || value > Int.MAX_VALUE.toDouble()) return null
        return value.toInt()
    }
}

private class FieldTypeException(val field: String) : Exception()
