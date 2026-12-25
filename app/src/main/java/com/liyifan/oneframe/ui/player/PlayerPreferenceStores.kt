/*
[INPUT]: 依赖 android.content.Context、data.AppPreferences/AppPreferencesEditor（统一惰性偏好后端、安全编辑与异常记录）、kotlinx.coroutines（Dispatchers、withContext）、util.AppLog 与同包 PlayerBrightnessStorage/PlayerBrightnessPersistence、PlayerTrackPreferenceStorage/TrackSelectionPreference/TrackSelectionPreferenceCodec、ExternalSubtitleTransformStore/SubtitleTransformPreference/SubtitleTransformCodec
[OUTPUT]: 导出 DeferredSharedPreferences（基于 AppPreferences 的薄适配，转发 getString/getBoolean/getLong/getInt/contains/edit 并保留 warmUp）、PlayerPreferenceStoreWarmUp（warmUp 经 Dispatchers.IO 预热三套播放器偏好文件与队列顺序偏好文件）、SharedPreferencesPlayerBrightnessStorage（player_brightness_prefs，可注入 AppPreferences）、SharedPreferencesPlayerTrackPreferenceStorage（player_track_prefs，可注入 AppPreferences）与 SharedPreferencesExternalSubtitleTransformStore（player_subtitle_transform_prefs，可注入 AppPreferences）
[POS]: ui/player 的持久化存储适配层。三套播放器偏好、睡眠定时、录屏偏好与待引导标记经 AppPreferences（DeferredSharedPreferences 薄适配或直接构造）在首次实际读写时才获取偏好文件，构造期不触碰磁盘；读写异常经 AppPreferences 统一记录 AppLog 并安全回退；轨道选择按媒体 URI 存单条记录并以 @Synchronized 合并更新；外挂字幕变换按媒体 URI 存编码与时间偏移。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.content.Context
import com.liyifan.oneframe.data.AppPreferences
import com.liyifan.oneframe.data.AppPreferencesEditor
import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val PLAYER_PREFERENCES_TAG = "PlayerPreferenceStores"
private const val WARM_UP_KEY = "warm_up_probe"

/** 基于 AppPreferences 的惰性偏好读写适配：构造不触发磁盘读取，首次读写时才获取偏好文件。 */
internal class DeferredSharedPreferences(
    context: Context,
    private val fileName: String,
) {
    private val preferences = AppPreferences(context, fileName, PLAYER_PREFERENCES_TAG)

    fun warmUp() {
        preferences.readString(WARM_UP_KEY, null)
    }

    fun getString(key: String, defaultValue: String?): String? = preferences.readString(key, defaultValue)

    fun getBoolean(key: String, defaultValue: Boolean): Boolean = preferences.getBoolean(key, defaultValue)

    fun getLong(key: String, defaultValue: Long): Long = preferences.getLong(key, defaultValue)

    fun getInt(key: String, defaultValue: Int): Int = preferences.getInt(key, defaultValue)

    fun contains(key: String): Boolean = preferences.contains(key)

    fun edit(): AppPreferencesEditor = preferences.edit("写入播放器偏好失败 name=$fileName")
}

/** 在 IO 线程预热播放器三套偏好文件与队列顺序偏好文件，使首次 XML 加载不落在主线程读写路径上；异常记录 AppLog 不抛出。 */
internal object PlayerPreferenceStoreWarmUp {
    private val fileNames: List<String> = listOf(
        SharedPreferencesPlayerBrightnessStorage.PREFERENCES_NAME,
        SharedPreferencesPlayerTrackPreferenceStorage.PREFERENCES_NAME,
        SharedPreferencesExternalSubtitleTransformStore.PREFERENCES_NAME,
        SharedPreferencesQueueOrderStorage.PREFERENCES_NAME,
    )

    suspend fun warmUp(context: Context) {
        val appContext = context.applicationContext ?: context
        withContext(Dispatchers.IO) {
            fileNames.forEach { fileName ->
                runCatching {
                    DeferredSharedPreferences(appContext, fileName).warmUp()
                }.onFailure { error ->
                    AppLog.w(PLAYER_PREFERENCES_TAG, "预热播放器偏好失败 name=$fileName", error)
                }
            }
        }
    }
}

internal class SharedPreferencesPlayerBrightnessStorage internal constructor(
    private val preferences: AppPreferences,
) : PlayerBrightnessStorage {
    constructor(context: Context) : this(
        AppPreferences(context, PREFERENCES_NAME, PLAYER_PREFERENCES_TAG),
    )

    override fun load(): Float? = runCatching {
        PlayerBrightnessPersistence.decode(
            preferences.getString(KEY_BRIGHTNESS, "读取播放亮度失败"),
        )
    }.onFailure { error ->
        AppLog.w(PLAYER_PREFERENCES_TAG, "读取播放亮度失败", error)
    }.getOrNull()

    override fun save(value: Float) {
        val encoded = PlayerBrightnessPersistence.encode(value) ?: return
        runCatching {
            preferences.putString(KEY_BRIGHTNESS, encoded, "保存播放亮度失败")
        }.onFailure { error ->
            AppLog.w(PLAYER_PREFERENCES_TAG, "保存播放亮度失败", error)
        }
    }

    override fun clear() {
        runCatching {
            preferences.remove(KEY_BRIGHTNESS, "清除播放亮度失败")
        }.onFailure { error ->
            AppLog.w(PLAYER_PREFERENCES_TAG, "清除播放亮度失败", error)
        }
    }

    companion object {
        const val PREFERENCES_NAME: String = "player_brightness_prefs"
        private const val KEY_BRIGHTNESS: String = "brightness"
    }
}

internal class SharedPreferencesPlayerTrackPreferenceStorage internal constructor(
    private val preferences: AppPreferences,
) : PlayerTrackPreferenceStorage {
    constructor(context: Context) : this(
        AppPreferences(context, PREFERENCES_NAME, PLAYER_PREFERENCES_TAG),
    )

    override fun load(mediaUri: String): TrackSelectionPreference? = runCatching {
        TrackSelectionPreferenceCodec.decode(
            preferences.getString(keyOf(mediaUri), "读取轨道偏好失败 length=${mediaUri.length}"),
        )
    }.onFailure { error ->
        AppLog.w(PLAYER_PREFERENCES_TAG, "读取轨道偏好失败 length=${mediaUri.length}", error)
    }.getOrNull()

    override fun save(mediaUri: String, preference: TrackSelectionPreference) {
        runCatching {
            preferences.putString(
                keyOf(mediaUri),
                TrackSelectionPreferenceCodec.encode(preference),
                "保存轨道偏好失败 length=${mediaUri.length}",
            )
        }.onFailure { error ->
            AppLog.w(PLAYER_PREFERENCES_TAG, "保存轨道偏好失败 length=${mediaUri.length}", error)
        }
    }

    override fun clear(mediaUri: String) {
        runCatching {
            preferences.remove(keyOf(mediaUri), "清除轨道偏好失败 length=${mediaUri.length}")
        }.onFailure { error ->
            AppLog.w(PLAYER_PREFERENCES_TAG, "清除轨道偏好失败 length=${mediaUri.length}", error)
        }
    }

    @Synchronized
    override fun update(
        mediaUri: String,
        transform: (TrackSelectionPreference) -> TrackSelectionPreference,
    ) {
        val updated = transform(load(mediaUri) ?: TrackSelectionPreference())
        save(mediaUri, updated)
    }

    private fun keyOf(mediaUri: String): String = KEY_PREFIX + mediaUri

    companion object {
        const val PREFERENCES_NAME: String = "player_track_prefs"
        private const val KEY_PREFIX: String = "tracks:"
    }
}

internal class SharedPreferencesExternalSubtitleTransformStore internal constructor(
    private val preferences: AppPreferences,
) : ExternalSubtitleTransformStore {
    constructor(context: Context) : this(
        AppPreferences(context, PREFERENCES_NAME, PLAYER_PREFERENCES_TAG),
    )

    override fun load(mediaUri: String): SubtitleTransformPreference? = runCatching {
        SubtitleTransformCodec.decode(
            preferences.getString(keyOf(mediaUri), "读取字幕变换偏好失败 length=${mediaUri.length}"),
        )
    }.onFailure { error ->
        AppLog.w(PLAYER_PREFERENCES_TAG, "读取字幕变换偏好失败 length=${mediaUri.length}", error)
    }.getOrNull()

    override fun save(mediaUri: String, preference: SubtitleTransformPreference) {
        runCatching {
            preferences.putString(
                keyOf(mediaUri),
                SubtitleTransformCodec.encode(preference),
                "保存字幕变换偏好失败 length=${mediaUri.length}",
            )
        }.onFailure { error ->
            AppLog.w(PLAYER_PREFERENCES_TAG, "保存字幕变换偏好失败 length=${mediaUri.length}", error)
        }
    }

    override fun clear(mediaUri: String) {
        runCatching {
            preferences.remove(keyOf(mediaUri), "清除字幕变换偏好失败 length=${mediaUri.length}")
        }.onFailure { error ->
            AppLog.w(PLAYER_PREFERENCES_TAG, "清除字幕变换偏好失败 length=${mediaUri.length}", error)
        }
    }

    private fun keyOf(mediaUri: String): String = KEY_PREFIX + mediaUri

    companion object {
        const val PREFERENCES_NAME: String = "player_subtitle_transform_prefs"
        private const val KEY_PREFIX: String = "transform:"
    }
}
