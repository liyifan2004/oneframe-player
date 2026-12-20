/*
[INPUT]: 依赖同包 UndoPayload
[OUTPUT]: 导出 fun interface UndoPrecondition（suspend verify(payload: UndoPayload): String?）
[POS]: data/undo 的撤销前校验扩展点。业务仓库按 action 向 UndoRepository 注册校验；verify 收到解码后的撤销载荷，返回 null 表示允许恢复，返回非 null 稳定原因码表示拒绝撤销并使整个撤销事务回滚。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data.undo

/** 撤销前校验：返回 null 表示通过，返回非 null 稳定原因码表示拒绝撤销。 */
fun interface UndoPrecondition {
    suspend fun verify(payload: UndoPayload): String?
}
