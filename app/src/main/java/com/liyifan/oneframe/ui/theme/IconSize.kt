/*
[INPUT]: 依赖 androidx.compose.ui.unit.dp 与 Dp
[OUTPUT]: 导出 AppIconSize（s12/s14/s16/s18/s20/s22/s24/s28/s32/s36/s40/s44/s48 十三档全保留，新语义档 inline 16 / control 20 / nav 24 / empty 32，legacy 语义别名 compact/standard/large/extraLarge）
[POS]: ui/theme 的图标尺寸唯一真相源。界面图标统一引用 AppIconSize，DesignSystemGateTest 禁止界面继续散落数字 dp 图标尺寸；新组件使用 inline/control/nav/empty 四语义档，旧档位保留供 W1–W4 迁移。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object AppIconSize {
    val s12: Dp = 12.dp
    val s14: Dp = 14.dp
    val s16: Dp = 16.dp
    val s18: Dp = 18.dp
    val s20: Dp = 20.dp
    val s22: Dp = 22.dp
    val s24: Dp = 24.dp
    val s28: Dp = 28.dp
    val s32: Dp = 32.dp
    val s36: Dp = 36.dp
    val s40: Dp = 40.dp
    val s44: Dp = 44.dp
    val s48: Dp = 48.dp

    /** 行内图标（16dp）：文字行内、按钮内前置/尾随图标、面包屑分隔。 */
    val inline: Dp = s16

    /** 控件图标（20dp）：列表行次要操作、芯片内图标、菜单项、输入框前后置、状态条。 */
    val control: Dp = s20

    /** 导航图标（24dp）：顶栏操作、图标按钮、底部导航、一级页签。 */
    val nav: Dp = s24

    /** 空态图标（32dp）：空态与错误态插图。 */
    val empty: Dp = s32

    /** legacy 紧凑图标（20dp），W1–W4 迁移后删除。 */
    val compact: Dp = s20

    /** legacy 标准图标（24dp），W1–W4 迁移后删除。 */
    val standard: Dp = s24

    /** legacy 大图标（28dp），W1–W4 迁移后删除。 */
    val large: Dp = s28

    /** legacy 特大图标（36dp），W1–W4 迁移后删除。 */
    val extraLarge: Dp = s36
}
