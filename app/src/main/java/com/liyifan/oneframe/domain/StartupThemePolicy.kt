/*
[INPUT]: 依赖同包 AppAppearance、AppThemeMode（resolve(systemDark)）
[OUTPUT]: 导出 StartupThemePolicy.resolve(appearance, systemDark): AppAppearance（SYSTEM 按系统明暗解析为 LIGHT 或 DARK，其余模式原样保留，强调色不变）
[POS]: domain 层的启动主题纯规则。MainActivity 在冷启动预读与配置重建时用它把持久外观解析为启动期生效外观，供首帧色板、启动窗口样式与系统栏明暗使用。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

object StartupThemePolicy {
    /** 将持久外观按系统明暗解析为启动期生效外观：前提是模式已从 SYSTEM 解析为 LIGHT 或 DARK。 */
    fun resolve(
        appearance: AppAppearance,
        systemDark: Boolean,
    ): AppAppearance = appearance.copy(mode = appearance.mode.resolve(systemDark))
}
