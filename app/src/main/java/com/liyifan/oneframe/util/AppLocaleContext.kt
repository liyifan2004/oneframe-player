/*
[INPUT]: 依赖 android.app.LocaleManager、android.content.Context、android.content.res.Configuration/Resources、android.os.Build、java.util.Locale、domain.AppLanguage、domain.resolveResourceLocaleOverride 与 data.AppLanguageStore
[OUTPUT]: 导出 AppLocale（localizedContext、currentContext、systemBaseLocale 与 currentLanguage）以及 Context.withAppLocale()
[POS]: util 层的统一应用语言上下文助手。以系统（API 33+ 含系统每应用语言）首选 Locale 为基准，按当前持久化/内存应用语言经 ResourceLocalePolicy.resolveResourceLocaleOverride 计算目标 Locale，用仅含 Locale 增量的 Configuration 经 createConfigurationContext 包装任意 Context，供 Application/MainActivity/Services/Receiver/Widget/Tile/通知/ViewModel 等非 Compose stringResource 路径获取当前语言资源；增量覆盖不改写方向与尺寸字段，包装上下文资源随系统配置变化（旋转、分屏、字体倍率）由框架自动重放。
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
        val configuration = Configuration().apply {
            setLocale(targetLocale)
        }
        return context.createConfigurationContext(configuration)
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
