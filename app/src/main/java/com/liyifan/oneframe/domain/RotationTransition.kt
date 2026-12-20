/*
[INPUT]: 不依赖其它模块，仅 Kotlin 标准库
[OUTPUT]: 导出 RotationTransition（INSTANT 即时 / SMOOTH 连续过渡与 storageKey）
[POS]: domain 层的全屏旋转过渡模式枚举。INSTANT 即时切换，SMOOTH 约 400–600ms 连续过渡；经 SettingsCodec 编解码持久化，由 AppSettings 持有并供播放页旋转接线使用。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

enum class RotationTransition(val storageKey: String) {
    INSTANT("instant"),
    SMOOTH("smooth"),
}
