/*
[INPUT]: 依赖 androidx.compose.ui.graphics.Color 与 domain.AppAccentId、domain.AppThemeMode
[OUTPUT]: 导出语义颜色 token 数据类 AppDesignPalette（18 个语义颜色 token + accentId + resolvedMode）
[POS]: ui/theme 的色板值类型契约。由同包 DesignTokens.kt 的 appDesignPalette 工厂生成并被主题、组件取色与预览复用；本身不含取色逻辑。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import androidx.compose.ui.graphics.Color
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppThemeMode

/** 语义颜色 token（18 个固定名字 + 已解析外观元数据），全部由 4 档模式 × 3 强调色工厂生成。 */
data class AppDesignPalette(
    val bg: Color,
    val surface: Color,
    val surfaceSunken: Color,
    val borderHairline: Color,
    val borderControl: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val scrim: Color,
    val danger: Color,
    val onDanger: Color,
    val dangerSoft: Color,
    val warning: Color,
    val focusRing: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val onAccentSoft: Color,
    val accentId: AppAccentId,
    val resolvedMode: AppThemeMode,
)
