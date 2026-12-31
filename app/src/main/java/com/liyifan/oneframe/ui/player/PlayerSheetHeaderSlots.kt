/*
[INPUT]: 依赖 Compose runtime.Composable（仅函数类型标注，不引入运行时状态）
[OUTPUT]: 导出 internal 数据类 PlayerSheetHeaderSlots（trailing 为标题块与关闭按钮之间的整行尾插槽，row 为标题行/说明行内部行尾插槽组，showDivider 控制头部下方是否绘制 1dp 分隔线，默认 true）与 PlayerSheetRowTrailing（title 挂标题行行尾、subtitle 挂说明行行尾）
[POS]: ui/player 共享面板头部 PlayerSheetHeader 与 PlayerSheetCompactHeader 的插槽参数模型。把多个可选行尾插槽收敛为单参数，避免头部函数参数膨胀；QueueSheet 用 row 承载队列总时长与未知时长标注，音量与倍速面板用 trailing 承载增益徽标与恢复倍速按钮。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.runtime.Composable

/** 面板头部可选行尾插槽集合：trailing 位于标题块右侧，row 挂在标题行与说明行行尾。 */
internal data class PlayerSheetHeaderSlots(
    val trailing: (@Composable () -> Unit)? = null,
    val row: PlayerSheetRowTrailing? = null,
    val showDivider: Boolean = true,
)

/** 面板头部行尾附加信息插槽组：title 挂在标题行行尾，subtitle 挂在说明行行尾。 */
internal data class PlayerSheetRowTrailing(
    val title: (@Composable () -> Unit)? = null,
    val subtitle: (@Composable () -> Unit)? = null,
)
