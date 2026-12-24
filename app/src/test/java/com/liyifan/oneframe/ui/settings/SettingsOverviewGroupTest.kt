/*
[INPUT]: 依赖 JUnit 4、java.io.File；依赖主源码 ui.settings.settingsOverviewGroups、SettingsOverviewGroup 与 SettingsPage；读取 SettingsComponents.kt 与中英 strings_settings.xml
[OUTPUT]: 导出 SettingsOverviewGroupTest（三个任务频率分组与入口归属、更新管理器不可用时省略软件更新、中英分组标题资源存在、概览入口图标中性着色，4 个用例）
[POS]: test/ui/settings 的设置概览分组纯 JVM 测试。锁定播放与媒体库五入口、关于与更新两入口的固定顺序与无重复覆盖，断言软件更新不在媒体库所在分组且满额概览无单元素分组，并锁定概览入口图标不使用强调色。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SettingsOverviewGroupTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile

    private fun resource(relativePath: String): String {
        val candidates = listOf(
            File(workingDir, "src/main/res/$relativePath"),
            File(workingDir, "app/src/main/res/$relativePath"),
        )
        return candidates.first { it.isFile }.readText(Charsets.UTF_8)
    }

    @Test
    fun overview_groups_follow_task_frequency_order_and_membership() {
        val groups = settingsOverviewGroups(includeUpdates = true)
        assertEquals(
            listOf(
                SettingsOverviewGroup.WATCHING,
                SettingsOverviewGroup.ABOUT_UPDATES,
            ),
            groups.map { it.group },
        )
        assertEquals(
            listOf(
                SettingsPage.APPEARANCE,
                SettingsPage.PLAYBACK,
                SettingsPage.GESTURES,
                SettingsPage.SUBTITLES,
                SettingsPage.LIBRARY,
            ),
            groups[0].pages,
        )
        assertEquals(
            listOf(SettingsPage.UPDATES, SettingsPage.ABOUT),
            groups[1].pages,
        )
        assertTrue(
            "满额概览不得出现单元素分组",
            groups.all { it.pages.size >= 2 },
        )
        assertTrue(
            "软件更新必须与关于与数据同组，不得留在媒体库所在分组",
            SettingsPage.UPDATES in groups.first { it.group == SettingsOverviewGroup.ABOUT_UPDATES }.pages &&
                SettingsPage.UPDATES !in groups.first { it.group == SettingsOverviewGroup.WATCHING }.pages,
        )
        assertEquals("设置二级页归并为七个", 7, SettingsPage.entries.size - 1)
        val allPages = groups.flatMap { it.pages }
        assertEquals("概览分组不得出现重复入口", allPages.size, allPages.toSet().size)
        assertEquals(
            "概览分组必须覆盖除概览自身外的全部设置页",
            SettingsPage.entries.toSet() - SettingsPage.OVERVIEW,
            allPages.toSet(),
        )
    }

    @Test
    fun overview_groups_omit_updates_when_update_manager_is_unavailable() {
        val groups = settingsOverviewGroups(includeUpdates = false)
        assertEquals(
            listOf(SettingsPage.ABOUT),
            groups[1].pages,
        )
        assertEquals(
            SettingsPage.entries.toSet() - setOf(SettingsPage.OVERVIEW, SettingsPage.UPDATES),
            groups.flatMap { it.pages }.toSet(),
        )
    }

    @Test
    fun overview_group_titles_exist_in_both_locales() {
        val zh = resource("values/strings_settings.xml")
        val en = resource("values-en/strings_settings.xml")
        listOf(
            "settings_overview_group_watching",
            "settings_overview_group_about_updates",
        ).forEach { name ->
            assertTrue("中文字符串缺少 $name", zh.contains("<string name=\"$name\">"))
            assertTrue("英文字符串缺少 $name", en.contains("<string name=\"$name\">"))
        }
        assertTrue(zh.contains("<string name=\"settings_overview_group_watching\">播放与媒体库</string>"))
        assertTrue(zh.contains("<string name=\"settings_overview_group_about_updates\">关于与更新</string>"))
        assertTrue(en.contains("<string name=\"settings_overview_group_about_updates\">About &amp; updates</string>"))
    }

    @Test
    fun overview_leading_icons_use_neutral_colors_not_accent() {
        val code = listOf(
            File(workingDir, "src/main/java/com/liyifan/oneframe/ui/settings/SettingsComponents.kt"),
            File(workingDir, "app/src/main/java/com/liyifan/oneframe/ui/settings/SettingsComponents.kt"),
        ).first { it.isFile }.readText(Charsets.UTF_8)
        val start = code.indexOf("private fun EntryRowLeadingIcon(")
        assertTrue("未找到 EntryRowLeadingIcon", start >= 0)
        val end = code.indexOf("@Composable", start + 1).takeIf { it > start } ?: code.length
        val body = code.substring(start, end)
        assertTrue("入口图标底必须用中性 surfaceSunken", body.contains("appDesignPalette.surfaceSunken"))
        assertTrue("入口图标色必须用中性 textSecondary", body.contains("appDesignPalette.textSecondary"))
        assertTrue("入口图标不得使用 accentSoft 底", !body.contains("accentSoft"))
        assertTrue("入口图标不得使用 accent 图标色", !body.contains("appDesignPalette.accent"))
    }
}
