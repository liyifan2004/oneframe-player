/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、ApplicationProvider）、android.content.Context、R 字符串与复数资源与主源码 ui.history.AndroidHistoryTextResources
[OUTPUT]: 导出 HistoryTextResourcesTest（无参字符串、带参格式化字符串、带参与无参复数资源解析 1 个用例）
[POS]: test/ui/history 的历史文案资源解析测试。以 Robolectric 应用 Context 验证生产实现 AndroidHistoryTextResources 按当前应用语言读取 Android 字符串与复数资源的空参与非空参分支，返回文案保留实参且不残留占位符。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.history

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class HistoryTextResourcesTest {
    @Test
    fun resolves_strings_and_plurals_with_and_without_args() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val texts = AndroidHistoryTextResources(context)

        val unknown = texts.string(R.string.history_message_duration_unknown)
        assertTrue("无参字符串文案不应为空", unknown.isNotBlank())
        assertFalse("无参字符串不应残留占位符", unknown.contains("%"))

        val favorited = texts.string(R.string.history_message_favorited_format, "Alpha")
        assertTrue("带参字符串应包含实参标题", favorited.contains("Alpha"))
        assertFalse("带参字符串应替换占位符", favorited.contains("%"))

        val formattedPlural = texts.quantity(R.plurals.history_export_playlist_success_format, 3, 3)
        assertTrue("带参复数应包含数量实参", formattedPlural.contains("3"))
        assertFalse("带参复数应替换占位符", formattedPlural.contains("%"))

        val rawPlural = texts.quantity(R.plurals.history_export_playlist_success_format, 1)
        assertTrue("无参复数仍应返回资源文本", rawPlural.isNotBlank())
    }
}
