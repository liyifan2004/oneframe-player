/*
[INPUT]: 依赖 Kotlin 标准库；依赖 ui.notice（AppNotice、AppNoticeTone）构造全局提示
[OUTPUT]: 导出 SettingsOperationEvent（带递增 id、已本地化消息与失败标记的一次性提示事件）、settingsOperationNotice(prefix, event) 与 shouldClearSettingsEventsOnDispose 纯规则
[POS]: ui/settings 的操作结果事件模型。SettingsBackupViewModel、SettingsMissingMediaViewModel、SettingsCacheViewModel 与 SettingsResetViewModel 在后台任务完成后发出，页面经全局唯一提示总线 AppNoticeBus 投递并携带失败 DANGER 语气，旋转期间未消费事件保留在 ViewModel 状态中，离开组合非配置变更时清空。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import com.liyifan.oneframe.ui.notice.AppNotice
import com.liyifan.oneframe.ui.notice.AppNoticeTone

internal data class SettingsOperationEvent(
    val id: Long,
    val message: String,
    val isFailure: Boolean = false,
)

/** 将一次性操作结果事件映射为全局提示：失败使用 DANGER 语气，前缀保证不同功能的事件 id 不互撞。 */
internal fun settingsOperationNotice(prefix: String, event: SettingsOperationEvent): AppNotice = AppNotice.plain(
    id = "$prefix-${event.id}",
    text = event.message,
    tone = if (event.isFailure) AppNoticeTone.DANGER else AppNoticeTone.NEUTRAL,
)

/** 页面离开组合时仅在非配置变更（真正离页）清空一次性事件；旋转保留未消费事件以便新界面继续展示。 */
internal fun shouldClearSettingsEventsOnDispose(activityChangingConfigurations: Boolean?): Boolean = activityChangingConfigurations != true
