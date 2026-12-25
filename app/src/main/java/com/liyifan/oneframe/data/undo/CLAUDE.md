module: data/undo/
level: L2
parent: ../CLAUDE.md
members:
  UndoLogEntity.kt: undo_log 表实体，记录 createdAt、expiresAt（索引）、action、summary、payloadJson 与 restored（默认 0），由 MediaLibraryDatabase v10 注册
  UndoLogDao.kt: undo_log 访问边界（insert、getById、getLatestPending(now)、getPendingRecoveries(now, limit)、markRestored、deleteExpired，全部 suspend）
  UndoModels.kt: 撤销契约与载荷编解码（UndoOffer、UndoResult（含 PartialRestored(reason) 部分恢复结果）、UndoTable 五张业务表与主键列清单、UndoOperation、UndoValue 无损类型、UndoRowKey 单列/多列主键、UndoRowOperation、UndoSnapshot、UndoPayload、UndoPayloadFormatException、UndoPayloadCodec 复用 domain.BackupJson 与 Base64，兼容只有 primaryKeyColumn 的旧格式）
  UndoRepository.kt: 持久化撤销仓库与捕获作用域（UndoRepository 的 offers 无界 Channel 积压不丢不阻塞、registerSnapshotRestorer、registerPartialSnapshotRestorer（创建用于允许部分成功的快照恢复器）、registerUndoPrecondition 按 action 线程安全注册撤销前校验（同 action 覆盖）、perform 单事务捕获加修改加写日志且空捕获不写日志、undo 单事务先解码载荷并按 action 调用已注册 UndoPrecondition（未注册不校验，返回原因码抛 UndoPreconditionException，校验自身抛非取消异常记录 AppLog 并以 FAILURE_REASON_PRECONDITION_ERROR 拒绝），再两遍恢复（第一遍父→子按表先删与同表前像主键冲突的新增行再回写删除/更新前像，第二遍子→父删除其余新增行，避免删除新增父行级联丢失已回写子行的标签关联；第二遍删除 imported_folders 新增行前校验该文件夹下残留 media_items 计数为零，否则抛 UndoPreconditionException 使事务整体回滚、不标记 restored 并返回失败原因码 FAILURE_REASON_IMPORTED_FOLDER_NOT_EMPTY），再按枚举序恢复快照（普通恢复器失败抛异常整体回滚；部分恢复器返回非空原因码时不回滚行恢复、不标记 restored 并返回 PartialRestored(原因码)）、retryPartialSnapshots 只重跑记录中已注册部分恢复器的快照并在全部成功后标记 restored、pendingRecovery、pendingRecoveries、cleanupExpired 与 24 小时 TTL；快照恢复注册表独立为文件内私有类；UndoScope 的 captureDeleted 参数化查询、captureUpdated 单列 Long 主键快照与 captureUpdatedByKeys 多列/文本键快照（去重）、noteInserted 单列 Long 新增与 noteInsertedByKey 多列/文本键新增、captureSnapshot 非 Room 快照，键列集合必须覆盖表全部主键列且键值非空）
  UndoPrecondition.kt: 撤销前校验扩展点（fun interface UndoPrecondition 的 suspend verify(payload) 返回 null 允许恢复、返回非 null 稳定原因码拒绝撤销并整体回滚）
  UndoSnapshot.kt: 非 Room 快照契约（UndoSnapshotKind 封闭枚举 APP_SETTINGS、MEDIA_ASSOCIATIONS、IMPORTED_FOLDER_ASSOCIATIONS 与 PLAYBACK_SESSIONS，fun interface UndoSnapshotRestorer 的 suspend restore(payload) 失败抛异常回滚，fun interface PartialUndoSnapshotRestorer 的 suspend restorePartial(payload): String? 返回原因码表示部分恢复并保留记录供只重试快照）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
