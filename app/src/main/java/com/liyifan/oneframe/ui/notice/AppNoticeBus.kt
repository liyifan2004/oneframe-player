/*
[INPUT]: 依赖 kotlinx.coroutines（CoroutineScope、Dispatchers、SupervisorJob）；依赖同包 AppNotice、AppNoticeController、DefaultAppNoticeController
[OUTPUT]: 导出进程级单例 AppNoticeBus（controller 与 post/dismiss/performAction 静态入口）
[POS]: ui/notice 的进程级提示入口，供非 Composable 代码（后续迁移的 Toast 调用点与服务层）与组合内 LocalAppNoticeController 默认值共用同一 DefaultAppNoticeController。主线程调度器与总线在首次访问时惰性创建，避免纯 JVM 测试加载类时初始化 Android 主线程调度器。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.notice

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

object AppNoticeBus {
    private val scope: CoroutineScope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.Main) }

    val controller: AppNoticeController by lazy { DefaultAppNoticeController(scope) }

    fun post(notice: AppNotice) {
        controller.post(notice)
    }

    fun dismiss(id: String) {
        controller.dismiss(id)
    }

    fun performAction(id: String) {
        controller.performAction(id)
    }
}
