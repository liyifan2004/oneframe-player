/*
[INPUT]: 依赖 JUnit 4、java.io.File；读取 app/src/main/res 下 values 与 values-en 的 strings_player.xml
[OUTPUT]: 导出 PlayerTimeLabelResourceTest（中英未知时长分隔符、手势进度时间格式、分隔符模板与非重试错误恢复/移除进行中文案资源键存在且一致、错误恢复打开所在文件夹术语统一、手势引导/锁定圆环/锁定倍速胶囊与跟随系统亮度文案键齐备 5 个用例）
[POS]: test/ui/player 的播放器文案资源断言；锁定时间文案统一分隔符、不可重试错误恢复动作文案在中英资源同步存在且术语统一。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlayerTimeLabelResourceTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile

    private fun resolveResDir(): File {
        val candidates = buildList {
            add(File(workingDir, "src/main/res"))
            add(File(workingDir, "app/src/main/res"))
            var cursor: File? = workingDir
            while (cursor != null) {
                add(File(cursor, "src/main/res"))
                add(File(cursor, "app/src/main/res"))
                cursor = cursor.parentFile
            }
        }.distinct()
        return candidates.firstOrNull { candidate ->
            File(candidate, "values/strings_player.xml").isFile &&
                File(candidate, "values-en/strings_player.xml").isFile
        } ?: throw AssertionError("找不到中英 strings_player.xml，当前目录：${workingDir.absolutePath}")
    }

    private fun strings(localeDir: String): String = File(resolveResDir(), "$localeDir/strings_player.xml").readText(Charsets.UTF_8)

    @Test
    fun unknown_duration_separator_and_label_exist_in_both_locales() {
        val zh = strings("values")
        val en = strings("values-en")
        assertTrue(zh.contains("""<string name="player_time_unknown_separator">·</string>"""))
        assertTrue(en.contains("""<string name="player_time_unknown_separator">·</string>"""))
        assertTrue(zh.contains("""<string name="player_time_unknown">时长未知</string>"""))
        assertTrue(en.contains("""<string name="player_time_unknown">Duration unknown</string>"""))
        assertTrue(zh.contains("""<string name="player_hud_seek_time_format">%1${'$'}s / %2${'$'}s</string>"""))
        assertTrue(en.contains("""<string name="player_hud_seek_time_format">%1${'$'}s / %2${'$'}s</string>"""))
    }

    @Test
    fun player_separator_templates_exist_in_both_locales() {
        val zh = strings("values")
        val en = strings("values-en")
        assertTrue(zh.contains("""<string name="player_queue_mode_summary_format">%1${'$'}s · %2${'$'}s</string>"""))
        assertTrue(en.contains("""<string name="player_queue_mode_summary_format">%1${'$'}s · %2${'$'}s</string>"""))
        assertTrue(zh.contains("""<string name="player_media_info_progress_format">%1${'$'}s / %2${'$'}s</string>"""))
        assertTrue(en.contains("""<string name="player_media_info_progress_format">%1${'$'}s / %2${'$'}s</string>"""))
        assertTrue(zh.contains("""<string name="player_media_info_separator">" · "</string>"""))
        assertTrue(en.contains("""<string name="player_media_info_separator">" · "</string>"""))
    }

    @Test
    fun non_retryable_error_recovery_strings_exist_in_both_locales() {
        val keys = listOf(
            "player_error_open_directory",
            "player_error_remove_from_library",
            "player_error_remove_dialog_title",
            "player_error_remove_dialog_message",
            "player_error_remove_confirm",
            "player_error_remove_confirm_state",
            "player_error_remove_cancel",
            "player_error_remove_failed",
            "player_error_remove_in_progress",
            "player_error_remove_in_progress_state",
            "player_error_announcement_format",
        )
        val zh = strings("values")
        val en = strings("values-en")
        keys.forEach { key ->
            assertTrue("中文资源缺少 $key", zh.contains("""<string name="$key">"""))
            assertTrue("英文资源缺少 $key", en.contains("""<string name="$key">"""))
        }
    }

    @Test
    fun error_open_directory_uses_folder_terminology_in_both_locales() {
        val zh = strings("values")
        val en = strings("values-en")
        assertTrue(
            "中文错误恢复操作统一使用「打开所在文件夹」",
            zh.contains("""<string name="player_error_open_directory">打开所在文件夹</string>""") &&
                !zh.contains("打开所在目录"),
        )
        assertTrue(
            "英文错误恢复操作保持 Open containing folder",
            en.contains("""<string name="player_error_open_directory">Open containing folder</string>"""),
        )
    }

    @Test
    fun gesture_guide_lock_and_follow_system_brightness_strings_exist_in_both_locales() {
        val keys = listOf(
            "player_speed_guide_text",
            "player_speed_lock_ring_label",
            "player_speed_lock_ring_locked_state",
            "player_speed_lock_ring_continue_hint",
            "player_locked_speed_pill_hint",
            "player_settings_brightness_follow_system_title",
            "player_settings_brightness_follow_system_hint",
            "player_follow_system_brightness",
        )
        val zh = strings("values")
        val en = strings("values-en")
        keys.forEach { key ->
            assertTrue("中文资源缺少 $key", zh.contains("""<string name="$key">"""))
            assertTrue("英文资源缺少 $key", en.contains("""<string name="$key">"""))
        }
    }
}
