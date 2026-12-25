/*
[INPUT]: 仅依赖 Kotlin 标准库
[OUTPUT]: 导出 UndoSnapshotKind（APP_SETTINGS、MEDIA_ASSOCIATIONS、IMPORTED_FOLDER_ASSOCIATIONS、PLAYBACK_SESSIONS）、fun interface UndoSnapshotRestorer（suspend restore(payload: String)）与 fun interface PartialUndoSnapshotRestorer（suspend restorePartial(payload: String): String?）
[POS]: data/undo 的非 Room 快照契约。UndoSnapshotKind 是封闭集合，定义可被撤销日志保存与恢复的外部状态类别；UndoSnapshotRestorer 由持有对应状态的仓库实现并向 UndoRepository 注册，restore 收到 JSON 文本，失败时抛出异常以回滚整个撤销事务；PartialUndoSnapshotRestorer 用于允许部分成功的快照（如文件夹外挂关联，文件夹行已恢复），返回非空原因码表示部分恢复并保留撤销记录供只重试该快照。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data.undo

/** 非 Room 快照类型：封闭集合，恢复方由 UndoRepository 注册的 UndoSnapshotRestorer 提供。 */
enum class UndoSnapshotKind {
    APP_SETTINGS,
    MEDIA_ASSOCIATIONS,
    IMPORTED_FOLDER_ASSOCIATIONS,
    PLAYBACK_SESSIONS,
}

/** 快照恢复器：payload 为调用方编码的 JSON 文本，抛出异常表示恢复失败。 */
fun interface UndoSnapshotRestorer {
    suspend fun restore(payload: String)
}

/** 部分成功快照恢复器：返回 null 表示完整恢复；返回非 null 稳定原因码表示部分恢复并保留恢复记录待只重试该快照。 */
fun interface PartialUndoSnapshotRestorer {
    suspend fun restorePartial(payload: String): String?
}
