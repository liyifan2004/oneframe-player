/*
[INPUT]: 依赖 android.app.LocaleManager、android.content.Context、android.content.res.Configuration/Resources、android.os.Build、java.util.Locale、domain.AppLanguage、domain.resolveResourceLocaleOverride 与 data.AppLanguageStore
[OUTPUT]: 导出 AppLocale（localizedContext、localizedConfiguration、currentContext、systemBaseLocale 与 currentLanguage）以及 Context.withAppLocale()
[POS]: util 层的统一应用语言上下文助手。以系统（API 33+ 含系统每应用语言）首选 Locale 为基准，按当前持久化/内存应用语言经 ResourceLocalePolicy.resolveResourceLocaleOverride 计算目标 Locale 并用 createConfigurationContext 包装任意 Context，供 Application/MainActivity/Services/Receiver/Widget/Tile/通知/ViewModel 等非 Compose stringResource 路径获取当前语言资源；localizedConfiguration 在系统新配置上重放应用语言，供 MainActivity.onConfigurationChanged 刷新包装上下文资源。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.util

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import com.liyifan.oneframe.data.AppLanguageStore
import com.liyifan.oneframe.domain.AppLanguage
import com.liyifan.oneframe.domain.resolveResourceLocaleOverride
import java.util.Locale

object AppLocale {
    /** 按当前应用语言返回包装后的 Context；不缓存包装结果以始终反映切换后的最新语言。 */
    fun localizedContext(context: Context): Context {
        val appLanguage = AppLanguageStore.current(context)
        val systemLocale = systemBaseLocale(context)
        val targetLocale = resolveResourceLocaleOverride(systemLocale, appLanguage) ?: systemLocale
        val configuration = Configuration(context.resources.configuration).apply {
            setLocale(targetLocale)
        }
        return context.createConfigurationContext(configuration)
    }

    /** 以给定系统配置为基底叠加当前应用语言 Locale，供配置变化时刷新已包装上下文的资源。 */
    fun localizedConfiguration(context: Context, baseConfiguration: Configuration): Configuration {
        val systemLocale = systemBaseLocale(context)
        val targetLocale = resolveResourceLocaleOverride(systemLocale, AppLanguageStore.current(context)) ?: systemLocale
        return Configuration(baseConfiguration).apply {
            setLocale(targetLocale)
        }
    }

    /** localizedContext 的语义别名，便于调用方表达「当前应用语言上下文」。 */
    fun currentContext(context: Context): Context = localizedContext(context)

    /** 当前应用语言对应的资源 Locale 计算基准：API 33+ 优先系统每应用语言，其余使用系统全局首选语言。 */
    fun systemBaseLocale(context: Context): Locale {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val perAppLocale = runCatching {
                context.getSystemService(LocaleManager::class.java)
                    ?.applicationLocales
                    ?.takeIf { locales -> !locales.isEmpty }
                    ?.get(0)
            }.getOrNull()
            if (perAppLocale != null) return perAppLocale
        }
        return Resources.getSystem().configuration.locales[0]
    }

    /** 当前应用语言偏好（供日志与门禁诊断使用）。 */
    fun currentLanguage(context: Context): AppLanguage = AppLanguageStore.current(context)
}

/** 返回按当前应用语言包装的 Context，用于 attachBaseContext 与后台资源读取。 */
fun Context.withAppLocale(): Context = AppLocale.localizedContext(this)
