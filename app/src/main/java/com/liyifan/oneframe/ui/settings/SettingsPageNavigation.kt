/*
[INPUT]: 依赖 Compose runtime（getValue、mutableStateOf、setValue）与同包 SettingsPage
[OUTPUT]: 导出 CurrentSettingsPage（当前设置二级页状态，离开设置路由时清空）与 SettingsPageRequest（一次性二级页跳转请求，request 写入、consume 读取并清空）
[POS]: ui/settings 的设置页导航状态薄层。SettingsScreen 经 SideEffect 写入当前二级页供全局更新提示判定是否位于「软件更新」页内；底部下载进度条经 SettingsPageRequest 请求跳转到软件更新页后切到设置页签。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** 当前展示中的设置二级页；SettingsScreen 组合期写入、离开组合时复位为 null。 */
internal object CurrentSettingsPage {
    var page: SettingsPage? by mutableStateOf(null)
}

/** 一次性设置二级页跳转请求：宿主读取后立即消费，避免重复跳转。 */
internal object SettingsPageRequest {
    var pending: SettingsPage? by mutableStateOf(null)
        private set

    fun request(page: SettingsPage) {
        pending = page
    }

    fun consume(): SettingsPage? = pending?.also { pending = null }
}
