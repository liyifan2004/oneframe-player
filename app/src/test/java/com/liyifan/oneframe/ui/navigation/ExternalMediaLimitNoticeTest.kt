/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；依赖主源码 ui/navigation（PendingExternalMedia、ExternalMediaLimitNotice、resolveExternalMediaLimitNotice）；读取 ui/navigation/ExternalMediaResolver.kt、MainActivity.kt 与字符串资源
[OUTPUT]: 导出 ExternalMediaLimitNoticeTest（外部媒体忽略数与截断数汇总纯规则、负数防御、通用 MIME 判定纯规则、超限截断中英复数资源存在且解析器经 AppNoticeBus 投递 AppNotice.plural 全局提示源码门禁，5 个用例）
[POS]: test/ui/navigation 的外部分享/打开超限提示测试。锁定格式忽略数与 200 条上限截断数以 danger 语气的 AppNotice.plural 经全局提示通道投递且不再使用 Toast，避免用户只看到旧 ignored 提示而不知文件被静默截断。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.navigation

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ExternalMediaLimitNoticeTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun sourceOf(relativePath: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == relativePath }
        .readText(Charsets.UTF_8)

    private fun resDir(): File = listOf(
        File(workingDir, "src/main/res"),
        File(workingDir, "app/src/main/res"),
    ).first { File(it, "values").isDirectory && File(it, "values-en").isDirectory }

    @Test
    fun limit_notice_merges_ignored_and_dropped_counts() {
        assertEquals(
            ExternalMediaLimitNotice(ignoredCount = 0, droppedCount = 0),
            resolveExternalMediaLimitNotice(
                pending = PendingExternalMedia(listOf("content://a"), null, 1L),
                supportedCount = 1,
                failedCount = 0,
            ),
        )
        assertEquals(
            ExternalMediaLimitNotice(ignoredCount = 3, droppedCount = 5),
            resolveExternalMediaLimitNotice(
                pending = PendingExternalMedia(listOf("content://a", "content://b"), null, 1L, droppedCount = 5),
                supportedCount = 1,
                failedCount = 2,
            ),
        )
        assertEquals(
            ExternalMediaLimitNotice(ignoredCount = 0, droppedCount = 0),
            resolveExternalMediaLimitNotice(
                pending = PendingExternalMedia(
                    uris = listOf("content://a"),
                    mimeType = null,
                    requestId = 1L,
                    droppedCount = -4,
                ),
                supportedCount = 4,
                failedCount = -1,
            ),
        )
    }

    @Test
    fun generic_mime_types_are_detected_case_insensitively() {
        assertTrue(isGenericMimeType(""))
        assertTrue(isGenericMimeType("application/octet-stream"))
        assertTrue(isGenericMimeType("APPLICATION/OCTET-STREAM; charset=binary"))
        assertTrue(isGenericMimeType("*/*"))
        assertFalse(isGenericMimeType("video/mp4"))
        assertFalse(isGenericMimeType("audio/mpeg; codecs=mp3"))
    }

    @Test
    fun resolver_posts_notice_plural_for_ignored_and_dropped() {
        val rawResolver = sourceOf("ui/navigation/ExternalMediaResolver.kt")
        val resolver = KotlinSourceScanner.maskNonCode(rawResolver)
        assertTrue(
            "截断数与忽略数必须经新 plurals 资源进入 AppNotice.plural 全局提示",
            resolver.contains("R.plurals.external_media_dropped_over_limit_format") &&
                resolver.contains("R.plurals.external_media_ignored_format") &&
                Regex("""AppNotice\.plural\(""").findAll(resolver).count() == 2,
        )
        assertTrue(
            "忽略与截断提示必须经 AppNoticeBus.post 投递并标记 danger 语气",
            Regex("""AppNoticeBus\.post\(""").findAll(resolver).count() >= 2 &&
                resolver.contains("AppNoticeTone.DANGER"),
        )
        assertFalse(
            "导航层不得继续使用 Toast",
            resolver.contains("Toast.makeText(") || resolver.contains("android.widget.Toast"),
        )
        assertTrue(
            "忽略与截断提示 id 必须带上各自数量，避免连续分享被队列同 id 去重吞掉",
            rawResolver.contains("id = \"\$EXTERNAL_MEDIA_IGNORED_NOTICE_ID_PREFIX\${limitNotice.ignoredCount}\"") &&
                rawResolver.contains("id = \"\$EXTERNAL_MEDIA_DROPPED_NOTICE_ID_PREFIX\${limitNotice.droppedCount}\""),
        )
        assertTrue(
            "MainActivity 必须把 selectIncomingUris 的 droppedCount 传入 PendingExternalMedia",
            File(mainJavaDir, "com/liyifan/oneframe/MainActivity.kt")
                .readText(Charsets.UTF_8)
                .contains("droppedCount = selection.droppedCount"),
        )
    }

    @Test
    fun dropped_over_limit_plural_exists_in_both_languages() {
        val res = resDir()
        val zh = File(res, "values/strings.xml").readText(Charsets.UTF_8)
        val en = File(res, "values-en/strings.xml").readText(Charsets.UTF_8)
        listOf(zh, en).forEach { text ->
            assertTrue(
                "缺少 external_media_dropped_over_limit_format 资源",
                text.contains("name=\"external_media_dropped_over_limit_format\""),
            )
        }
        assertTrue(zh.contains("已忽略 %1\$d 个超出上限的文件"))
        assertTrue(en.contains("Ignored %1\$d files beyond the limit"))
    }

    @Test
    fun main_activity_does_not_silently_drop_truncated_count() {
        val mainActivity = File(mainJavaDir, "com/liyifan/oneframe/MainActivity.kt").readText(Charsets.UTF_8)
        assertFalse(
            "不得只记录截断日志而不告知用户",
            mainActivity.contains("外部媒体数量超过上限，已截断 dropped=") &&
                !mainActivity.contains("droppedCount = selection.droppedCount"),
        )
    }
}
