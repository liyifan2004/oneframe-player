/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/about/AboutScreen.kt
[OUTPUT]: 导出 AboutContentTypeGateTest（关于页 LazyColumn 每个 item 声明稳定 contentType 与隐私说明收入 AppCardContainer 卡内标题源码门禁，2 个用例）
[POS]: test/ui/about 的关于页结构门禁。锁定品牌区、更新卡、隐私/许可分组标题与卡片等所有 Lazy item 的稳定 contentType，避免滚动复用错配。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.about

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AboutContentTypeGateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun sourceOf(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .readText(Charsets.UTF_8)

    @Test
    fun about_lazy_column_items_all_declare_stable_content_type() {
        val stripped = KotlinSourceScanner.stripComments(sourceOf("ui/about/AboutScreen.kt"))
        val itemCalls = Regex("""\bitem\s*\(""").findAll(stripped).count()
        val typedCalls = Regex("\\bitem\\s*\\([^)]*contentType\\s*=\\s*\"[^\"]+\"").findAll(stripped).count()
        assertTrue("关于页应包含 LazyColumn item 声明", itemCalls >= 5)
        assertEquals("关于页每个 Lazy item 都必须声明稳定 contentType", itemCalls, typedCalls)
        assertTrue(
            "关于页标题与卡片应使用稳定的 contentType 分组",
            stripped.contains("contentType = \"about-section-header\"") &&
                stripped.contains("contentType = \"about-privacy-card\"") &&
                stripped.contains("contentType = \"about-license-card\""),
        )
        assertTrue(
            "关于页应保留品牌、更新卡、隐私卡、许可标题与许可卡五个 Lazy item",
            stripped.contains("key = \"brand\"") &&
                stripped.contains("key = \"update-card\"") &&
                stripped.contains("key = \"privacy-card\"") &&
                stripped.contains("key = \"license-header\"") &&
                stripped.contains("key = \"license-card\""),
        )
    }

    @Test
    fun about_privacy_section_title_lives_inside_card() {
        val stripped = KotlinSourceScanner.stripComments(sourceOf("ui/about/AboutScreen.kt"))
        val privacyStart = stripped.indexOf("key = \"privacy-card\"")
        assertTrue("关于页应包含隐私卡片 item", privacyStart >= 0)
        val privacyBlockEnd = stripped.indexOf("key = \"license-header\"", privacyStart)
        assertTrue("找不到隐私卡片后的许可标题 item", privacyBlockEnd > privacyStart)
        val privacyBlock = stripped.substring(privacyStart, privacyBlockEnd)
        assertTrue(
            "隐私说明必须使用 AppCardContainer 卡片容器",
            privacyBlock.contains("AppCardContainer("),
        )
        assertTrue(
            "隐私说明标题必须位于卡片内",
            privacyBlock.contains("about_privacy_section_title") &&
                privacyBlock.indexOf("AppCardContainer(") < privacyBlock.indexOf("about_privacy_section_title"),
        )
        assertTrue(
            "隐私说明不得再作为页面级 SectionHeader",
            !privacyBlock.contains("SectionHeader("),
        )
    }
}
