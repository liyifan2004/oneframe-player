/*
[INPUT]: 依赖 android.content.Context/SharedPreferences、util.AppLog 与 kotlinx.coroutines（CancellationException、Dispatchers、withContext）
[OUTPUT]: 导出 AppPreferences（惰性同步获取偏好文件、按类型读取默认值、安全编辑器 edit 支持 apply/commit 与 putStringSet、getString/readString/putString/putBoolean/putLong/putInt/putFloat/putStringSet/contains/remove/removeAll/clear、readAll 读取全部键失败返回 null、replaceAll 清空后逐键类型校验写回，统一捕获异常记录 AppLog 并返回安全回退；readOnIo/editOnIo 在 Dispatchers.IO 上执行读写并保留 apply/commit 语义），以及内部 PreferenceFile/PreferenceEditor 抽象与可注入 provider 构造供测试替换
[POS]: data 层的 SharedPreferences 统一封装与共享小工具。构造期不触盘，SharedPreferences 经 lazy(LazyThreadSafetyMode.SYNCHRONIZED) 在首次实际读写时获取；apply 异步落盘、commit 同步返回结果的语义原样暴露，线程选择仍由调用方按既有约定决定（同步写通常由 IO 线程调用），readOnIo/editOnIo 提供显式下沉 Dispatchers.IO 的读写入口；LyricsAssociationStore、SubtitleAssociationStore、AppSettingsRepository 与桌面挂件令牌读写经它处理偏好命名空间，store 只保留键编码与业务规则校验。测试可通过注入 PreferenceFile 假实现替换文件后端。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import android.content.Context
import android.content.SharedPreferences
import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 偏好文件后端抽象：生产实现包装 SharedPreferences，单测可注入内存假实现。 */
internal interface PreferenceFile {
    fun getString(key: String, defaultValue: String?): String?
    fun getBoolean(key: String, defaultValue: Boolean): Boolean
    fun getLong(key: String, defaultValue: Long): Long
    fun getInt(key: String, defaultValue: Int): Int
    fun getFloat(key: String, defaultValue: Float): Float
    fun contains(key: String): Boolean
    fun all(): Map<String, Any?>
    fun edit(): PreferenceEditor
}

/** 偏好编辑器后端抽象，保留 apply/commit 两种提交语义。 */
internal interface PreferenceEditor {
    fun putString(key: String, value: String): PreferenceEditor
    fun putBoolean(key: String, value: Boolean): PreferenceEditor
    fun putLong(key: String, value: Long): PreferenceEditor
    fun putInt(key: String, value: Int): PreferenceEditor
    fun putFloat(key: String, value: Float): PreferenceEditor
    fun putStringSet(key: String, value: Set<String>): PreferenceEditor
    fun remove(key: String): PreferenceEditor
    fun clear(): PreferenceEditor
    fun apply()
    fun commit(): Boolean
}

private class SharedPreferencesFile(
    private val preferences: SharedPreferences,
) : PreferenceFile {
    override fun getString(key: String, defaultValue: String?): String? = preferences.getString(key, defaultValue)

    override fun getBoolean(key: String, defaultValue: Boolean): Boolean = preferences.getBoolean(key, defaultValue)

    override fun getLong(key: String, defaultValue: Long): Long = preferences.getLong(key, defaultValue)

    override fun getInt(key: String, defaultValue: Int): Int = preferences.getInt(key, defaultValue)

    override fun getFloat(key: String, defaultValue: Float): Float = preferences.getFloat(key, defaultValue)

    override fun contains(key: String): Boolean = preferences.contains(key)

    override fun all(): Map<String, Any?> = preferences.all.entries.associate { it.key to it.value }

    override fun edit(): PreferenceEditor = SharedPreferencesEditor(preferences.edit())
}

private class SharedPreferencesEditor(
    private val editor: SharedPreferences.Editor,
) : PreferenceEditor {
    override fun putString(key: String, value: String): PreferenceEditor {
        editor.putString(key, value)
        return this
    }

    override fun putBoolean(key: String, value: Boolean): PreferenceEditor {
        editor.putBoolean(key, value)
        return this
    }

    override fun putLong(key: String, value: Long): PreferenceEditor {
        editor.putLong(key, value)
        return this
    }

    override fun putInt(key: String, value: Int): PreferenceEditor {
        editor.putInt(key, value)
        return this
    }

    override fun putFloat(key: String, value: Float): PreferenceEditor {
        editor.putFloat(key, value)
        return this
    }

    override fun putStringSet(key: String, value: Set<String>): PreferenceEditor {
        editor.putStringSet(key, value)
        return this
    }

    override fun remove(key: String): PreferenceEditor {
        editor.remove(key)
        return this
    }

    override fun clear(): PreferenceEditor {
        editor.clear()
        return this
    }

    override fun apply() {
        editor.apply()
    }

    override fun commit(): Boolean = editor.commit()
}

/** 安全编辑器：链式构建与提交均捕获异常记录 AppLog，提交失败返回 false。 */
internal class AppPreferencesEditor(
    private val fileProvider: () -> PreferenceFile,
    private val tag: String,
    private val failureMessage: String,
) {
    private var editor: PreferenceEditor? = null

    private fun obtain(): PreferenceEditor? {
        editor?.let { return it }
        return try {
            fileProvider().edit().also { editor = it }
        } catch (error: Exception) {
            AppLog.w(tag, failureMessage, error)
            null
        }
    }

    fun putString(key: String, value: String): AppPreferencesEditor = applyOperation { it.putString(key, value) }

    fun putBoolean(key: String, value: Boolean): AppPreferencesEditor = applyOperation { it.putBoolean(key, value) }

    fun putLong(key: String, value: Long): AppPreferencesEditor = applyOperation { it.putLong(key, value) }

    fun putInt(key: String, value: Int): AppPreferencesEditor = applyOperation { it.putInt(key, value) }

    fun putFloat(key: String, value: Float): AppPreferencesEditor = applyOperation { it.putFloat(key, value) }

    fun putStringSet(key: String, value: Set<String>): AppPreferencesEditor = applyOperation { it.putStringSet(key, value) }

    fun remove(key: String): AppPreferencesEditor = applyOperation { it.remove(key) }

    fun clear(): AppPreferencesEditor = applyOperation { it.clear() }

    fun apply(): Boolean = try {
        val active = obtain() ?: return false
        active.apply()
        true
    } catch (error: Exception) {
        AppLog.w(tag, failureMessage, error)
        false
    }

    fun commit(): Boolean = try {
        val active = obtain() ?: return false
        active.commit()
    } catch (error: Exception) {
        AppLog.w(tag, failureMessage, error)
        false
    }

    private fun applyOperation(operation: (PreferenceEditor) -> Unit): AppPreferencesEditor {
        try {
            operation(obtain() ?: return this)
        } catch (error: Exception) {
            AppLog.w(tag, failureMessage, error)
        }
        return this
    }
}

internal class AppPreferences internal constructor(
    private val fileProvider: () -> PreferenceFile,
    private val tag: String,
) {
    private val file: PreferenceFile by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        fileProvider()
    }

    constructor(context: Context, fileName: String, tag: String) : this(
        fileProvider = {
            val appContext = context.applicationContext ?: context
            SharedPreferencesFile(appContext.getSharedPreferences(fileName, Context.MODE_PRIVATE))
        },
        tag = tag,
    )

    /** 读取字符串键；异常时记录 failureMessage 并返回 null。 */
    fun getString(key: String, failureMessage: String): String? = try {
        file.getString(key, null)
    } catch (error: Exception) {
        AppLog.w(tag, failureMessage, error)
        null
    }

    /** 读取字符串键并在缺失/异常时返回 defaultValue；异常记录 AppLog。 */
    fun readString(key: String, defaultValue: String?): String? = try {
        file.getString(key, defaultValue)
    } catch (error: Exception) {
        AppLog.w(tag, "读取偏好失败 key=$key", error)
        defaultValue
    }

    fun getBoolean(key: String, defaultValue: Boolean): Boolean = try {
        file.getBoolean(key, defaultValue)
    } catch (error: Exception) {
        AppLog.w(tag, "读取偏好失败 key=$key", error)
        defaultValue
    }

    fun getLong(key: String, defaultValue: Long): Long = try {
        file.getLong(key, defaultValue)
    } catch (error: Exception) {
        AppLog.w(tag, "读取偏好失败 key=$key", error)
        defaultValue
    }

    fun getInt(key: String, defaultValue: Int): Int = try {
        file.getInt(key, defaultValue)
    } catch (error: Exception) {
        AppLog.w(tag, "读取偏好失败 key=$key", error)
        defaultValue
    }

    fun getFloat(key: String, defaultValue: Float): Float = try {
        file.getFloat(key, defaultValue)
    } catch (error: Exception) {
        AppLog.w(tag, "读取偏好失败 key=$key", error)
        defaultValue
    }

    fun contains(key: String): Boolean = try {
        file.contains(key)
    } catch (error: Exception) {
        AppLog.w(tag, "读取偏好失败 key=$key", error)
        false
    }

    /** 创建安全编辑器；apply 为异步落盘，commit 返回同步写盘结果。 */
    fun edit(failureMessage: String): AppPreferencesEditor = AppPreferencesEditor(fileProvider = { file }, tag = tag, failureMessage = failureMessage)

    /** 写入字符串键；异常时记录 failureMessage 并返回 false。 */
    fun putString(key: String, value: String, failureMessage: String): Boolean = edit(failureMessage).putString(key, value).apply()

    fun putBoolean(key: String, value: Boolean, failureMessage: String): Boolean = edit(failureMessage).putBoolean(key, value).apply()

    fun putLong(key: String, value: Long, failureMessage: String): Boolean = edit(failureMessage).putLong(key, value).apply()

    fun putInt(key: String, value: Int, failureMessage: String): Boolean = edit(failureMessage).putInt(key, value).apply()

    fun putFloat(key: String, value: Float, failureMessage: String): Boolean = edit(failureMessage).putFloat(key, value).apply()

    /** 删除单个键；异常时记录 failureMessage 并返回 false。 */
    fun remove(key: String, failureMessage: String): Boolean = edit(failureMessage).remove(key).apply()

    /** 清空全部键；synchronous 为 true 时使用 commit 并返回落盘结果。 */
    fun clear(failureMessage: String, synchronous: Boolean = false): Boolean {
        val editor = edit(failureMessage).clear()
        return if (synchronous) editor.commit() else editor.apply()
    }

    /** 读取全部键值；异常时记录 failureMessage 并返回 null，调用方不得将失败当作空偏好。 */
    fun readAll(failureMessage: String): Map<String, Any?>? = runCatching { file.all() }.getOrElse { error ->
        AppLog.w(tag, failureMessage, error)
        null
    }

    /** 清空偏好后按类型写回全部键；逐键校验失败不落盘，异常或提交失败记录 failureMessage 并返回 false。 */
    fun replaceAll(
        values: Map<String, Any?>,
        failureMessage: String,
        synchronous: Boolean = true,
    ): Boolean {
        val outcome = runCatching {
            val editor = file.edit().clear()
            values.forEach { (key, value) -> putPreferenceValue(editor, key, value) }
            if (synchronous) {
                editor.commit()
            } else {
                editor.apply()
                true
            }
        }.getOrElse { error ->
            AppLog.w(tag, failureMessage, error)
            null
        }
        if (outcome == null) return false
        if (!outcome) {
            AppLog.w(tag, failureMessage)
            return false
        }
        return true
    }

    /** 批量删除键；空集合直接返回 true，异常时记录 failureMessage 并返回 false。 */
    fun removeAll(keys: Collection<String>, failureMessage: String): Boolean {
        if (keys.isEmpty()) return true
        val editor = edit(failureMessage)
        for (key in keys) {
            editor.remove(key)
        }
        return editor.apply()
    }

    private fun putPreferenceValue(editor: PreferenceEditor, key: String, value: Any?) {
        when (value) {
            is String -> editor.putString(key, value)
            is Boolean -> editor.putBoolean(key, value)
            is Int -> editor.putInt(key, value)
            is Long -> editor.putLong(key, value)
            is Float -> editor.putFloat(key, value)
            is Set<*> -> editor.putStringSet(key, requireStringSet(value))
            else -> throw IllegalArgumentException("unsupported preference value type")
        }
    }

    private fun requireStringSet(value: Set<*>): Set<String> = value.map { element ->
        element as? String ?: throw IllegalArgumentException("string set contains non-string value")
    }.toSet()

    /** 在 Dispatchers.IO 上读取偏好，取消重抛，其余异常记录 failureMessage 并回退 fallback。 */
    suspend fun <T> readOnIo(
        failureMessage: String,
        fallback: T,
        block: (PreferenceFile) -> T,
    ): T = withContext(Dispatchers.IO) {
        try {
            block(file)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AppLog.w(tag, failureMessage, error)
            fallback
        }
    }

    /** 在 Dispatchers.IO 上执行安全编辑；synchronous 为 true 走 commit 返回结果，否则 apply 后返回 true。 */
    suspend fun editOnIo(
        failureMessage: String,
        synchronous: Boolean = false,
        block: (AppPreferencesEditor) -> Unit,
    ): Boolean = withContext(Dispatchers.IO) {
        val editor = edit(failureMessage)
        block(editor)
        if (synchronous) editor.commit() else editor.apply()
    }
}
