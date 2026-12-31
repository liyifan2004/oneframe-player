/*
[INPUT]: 无外部依赖，仅 Kotlin 标准库函数类型
[OUTPUT]: 导出 internal 数据类 PlayerSpeedSheetState（当前倍速读取、预览、提交与关闭回调）
[POS]: ui/player 的倍速专属面板状态载体，由 PlayerSheetsBinding.kt 构造并经 PlayerSheets.kt 的 PlayerSpeedSheetHost 传入 PlayerSpeedSheetContent；只承载回调，不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

internal data class PlayerSpeedSheetState(
    val currentSpeed: () -> Float,
    val onSpeedPreview: (Float) -> Unit,
    val onSpeedCommit: (Float) -> Unit,
    val onSpeedDismiss: () -> Unit,
)
