/*
[INPUT]: 依赖 JUnit 4 与主源码 ui.settings（settingsOperationNotice、SettingsOperationEvent）及 ui.notice（AppNotice、AppNoticeText、AppNoticeTone）
[OUTPUT]: 导出 SettingsOperationNoticeTest（成功事件映射中性语气、失败事件映射 DANGER 语气、前缀区分事件 id 与默认非失败 3 个用例）
[POS]: test/ui/settings 的操作结果事件到全局提示映射纯 JVM 单测。锁定失败类提示使用 DANGER 语气且不同功能事件 id 不互撞。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import com.liyifan.oneframe.ui.notice.AppNoticeText
import com.liyifan.oneframe.ui.notice.AppNoticeTone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Test

class SettingsOperationNoticeTest {
    @Test
    fun success_event_maps_to_neutral_plain_notice() {
        val notice = settingsOperationNotice(
            prefix = "settings-reset",
            event = SettingsOperationEvent(id = 7, message = "已恢复默认设置"),
        )
        assertEquals("settings-reset-7", notice.id)
        assertEquals(AppNoticeTone.NEUTRAL, notice.tone)
        assertEquals(AppNoticeText.Plain("已恢复默认设置"), notice.text)
    }

    @Test
    fun failure_event_maps_to_danger_notice() {
        val notice = settingsOperationNotice(
            prefix = "settings-cache",
            event = SettingsOperationEvent(id = 2, message = "清除缓存失败，请重试", isFailure = true),
        )
        assertEquals("settings-cache-2", notice.id)
        assertEquals(AppNoticeTone.DANGER, notice.tone)
    }

    @Test
    fun event_defaults_to_success_and_prefixes_keep_ids_distinct() {
        val event = SettingsOperationEvent(id = 3, message = "完成")
        assertFalse(event.isFailure)
        val resetNotice = settingsOperationNotice("settings-reset", event)
        val backupNotice = settingsOperationNotice("settings-backup", event)
        assertNotEquals(resetNotice.id, backupNotice.id)
    }
}
