/*
[INPUT]: 依赖 android.content.Context、android.content.SharedPreferences、domain.AppLanguage、AppLanguagePolicy、SettingsCodec、util.AppLog 与同包 AndroidUserFacingStrings
[OUTPUT]: 导出 AppLanguageStore（轻量 app_language 单键存储的 current、update、migrateLegacyIfNeeded 与 resetForTest；current 首次读取时经 AndroidUserFacingStrings.ensureInstalled 注入领域文案资源实现；internal rawPreferences(context, fileName) 暴露原始偏好文件供 AppSettingsRepository 全键设置快照读写）
[POS]: data 层应用语言的独立极小存储。readPersistedAppLanguage 与 AppLocale 经本对象读取进程内缓存的语言值，避免在 attachBaseContext 主线程解析整个 app_settings XML；current 同步确保 AndroidUserFacingStrings 已注入（仅保存 Context 引用，不读盘不解析资源），使随后任意 domain 规则文案按当前应用语言解析；首次无小文件时一次性回退读取 app_settings 的 app_language 并由 Application.onCreate 后台 IO 迁移写入，Repository 写入、备份恢复与恢复默认同步本文件；rawPreferences 仅为设置快照按文件名返回 app_settings 或 app_language 的原始 SharedPreferences 访问入口。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import android.content.Context
import android.content.SharedPreferences
import com.liyifan.oneframe.domain.AppLanguage
import com.liyifan.oneframe.domain.AppLanguagePolicy
import com.liyifan.oneframe.domain.SettingsCodec
import com.liyifan.oneframe.util.AppLog

object AppLanguageStore {
    const val PREFERENCES_NAME: String = "app_language"
    private const val KEY_APP_LANGUAGE: String = "app_language"
    private const val TAG: String = "AppLanguageStore"

    private var cachedLanguage: AppLanguage? = null

    /** 读取当前应用语言：优先进程内缓存，缺失时读取极小 app_language 文件，旧版本一次性回退 app_settings。 */
    @Synchronized
    fun current(context: Context): AppLanguage {
        AndroidUserFacingStrings.ensureInstalled(context)
        cachedLanguage?.let { return it }
        val loaded = readPersisted(context)
        cachedLanguage = loaded
        return loaded
    }

    /** 写入应用语言到轻量小文件并同步进程内缓存；读取写入异常记录 AppLog 后回退 false。 */
    @Synchronized
    fun update(context: Context, language: AppLanguage): Boolean {
        val normalized = normalize(language)
        val previous = cachedLanguage
        cachedLanguage = normalized
        return try {
            smallPreferences(context).edit()
                .putString(KEY_APP_LANGUAGE, AppLanguagePolicy.storageKey(normalized))
                .apply()
            true
        } catch (error: Exception) {
            cachedLanguage = previous
            AppLog.w(TAG, "写入应用语言轻量存储失败", error)
            false
        }
    }

    /**
     * 后台迁移旧数据：保证轻量小文件始终存在 app_language 键。
     * 小文件已有值时以进程内缓存为准（若缓存为空则读小文件）；缺失时读取旧 app_settings 一次并写回小文件，
     * 两个文件均无值时写入 SYSTEM，避免后续冷启动再次解析 app_settings。
     */
    @Synchronized
    fun migrateLegacyIfNeeded(context: Context) {
        try {
            val small = smallPreferences(context)
            val cached = cachedLanguage
            if (small.contains(KEY_APP_LANGUAGE)) {
                val persisted = SettingsCodec.parseAppLanguageKey(
                    small.getString(KEY_APP_LANGUAGE, null),
                )
                if (cached == null) {
                    cachedLanguage = persisted
                } else if (cached != persisted) {
                    small.edit()
                        .putString(KEY_APP_LANGUAGE, AppLanguagePolicy.storageKey(cached))
                        .apply()
                }
                return
            }
            val legacyLanguage = if (cached != null) {
                cached
            } else {
                readLegacyPersisted(context)
            }
            cachedLanguage = legacyLanguage
            small.edit()
                .putString(KEY_APP_LANGUAGE, AppLanguagePolicy.storageKey(legacyLanguage))
                .apply()
        } catch (error: Exception) {
            AppLog.w(TAG, "迁移应用语言轻量存储失败", error)
        }
    }

    /** 仅供测试清理进程内缓存；生产代码不得调用。 */
    @Synchronized
    internal fun resetForTest() {
        cachedLanguage = null
    }

    /** 按偏好文件名返回设置快照所需的原始文件：app_settings 或 app_language。 */
    internal fun rawPreferences(context: Context, fileName: String): SharedPreferences = when (fileName) {
        PREFERENCES_NAME -> smallPreferences(context)
        SettingsCodec.PREFERENCES_NAME -> legacyPreferences(context)
        else -> throw IllegalArgumentException("unknown preferences file")
    }

    private fun readPersisted(context: Context): AppLanguage = try {
        val small = smallPreferences(context)
        if (small.contains(KEY_APP_LANGUAGE)) {
            SettingsCodec.parseAppLanguageKey(small.getString(KEY_APP_LANGUAGE, null))
        } else {
            readLegacyPersisted(context)
        }
    } catch (error: Exception) {
        AppLog.w(TAG, "读取应用语言轻量存储失败", error)
        AppLanguagePolicy.DEFAULT_OPTION
    }

    private fun readLegacyPersisted(context: Context): AppLanguage = try {
        val preferences = legacyPreferences(context)
        if (preferences.contains(SettingsCodec.KEY_APP_LANGUAGE)) {
            SettingsCodec.parseAppLanguageKey(
                preferences.getString(SettingsCodec.KEY_APP_LANGUAGE, null),
            )
        } else {
            AppLanguagePolicy.DEFAULT_OPTION
        }
    } catch (error: Exception) {
        AppLog.w(TAG, "读取旧应用语言设置失败", error)
        AppLanguagePolicy.DEFAULT_OPTION
    }

    private fun normalize(language: AppLanguage): AppLanguage = AppLanguagePolicy.parse(AppLanguagePolicy.storageKey(language))

    private fun smallPreferences(context: Context): SharedPreferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    private fun legacyPreferences(context: Context): SharedPreferences = context.getSharedPreferences(SettingsCodec.PREFERENCES_NAME, Context.MODE_PRIVATE)
}
