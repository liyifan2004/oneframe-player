/*
[INPUT]: 依赖 android.content.Context、androidx.annotation（PluralsRes、StringRes）与 util.withAppLocale
[OUTPUT]: 导出 UndoSummaryStrings 接口（string、plural）与 AndroidUndoSummaryStrings（按当前应用语言解析字符串与复数资源）
[POS]: data 层的撤销提示文案解析边界。MediaRepository 与 MediaFolderOrganizationDelegate 经它在写入撤销日志前解析 summary，写入数据库后文案固定为当时语言；Android 实现每次按应用当前语言读取资源。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import com.liyifan.oneframe.util.withAppLocale

/** 撤销提示文案解析边界，供数据层生成写入撤销日志的 summary 与纯 JVM 测试替换。 */
interface UndoSummaryStrings {
    fun string(@StringRes resId: Int): String

    fun plural(@PluralsRes resId: Int, quantity: Int, vararg args: Any): String
}

/** Android 资源实现；每次解析经 withAppLocale() 读取当前应用语言资源。 */
class AndroidUndoSummaryStrings(context: Context) : UndoSummaryStrings {
    private val appContext: Context = context.applicationContext ?: context

    override fun string(resId: Int): String = appContext.withAppLocale().getString(resId)

    override fun plural(resId: Int, quantity: Int, vararg args: Any): String = appContext.withAppLocale().resources.getQuantityString(
        resId,
        quantity,
        *args,
    )
}
