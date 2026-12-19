module: data/undo/
level: L2
parent: ../CLAUDE.md
members:
  UndoLogEntity.kt: undo_log 表实体，记录 createdAt、expiresAt（索引）、action、summary、payloadJson 与 restored（默认 0），由 MediaLibraryDatabase v10 注册
  UndoLogDao.kt: undo_log 访问边界（insert、getById、getLatestPending(now)、markRestored、deleteExpired，全部 suspend）
  UndoModels.kt: 撤销契约与载荷编解码（UndoOffer、UndoResult、UndoTable 五张业务表、UndoOperation、UndoValue 无损类型、UndoRowOperation、UndoPayload、UndoPayloadFormatException、UndoPayloadCodec 复用 domain.BackupJson 与 Base64）
  UndoRepository.kt: 持久化撤销仓库与捕获作用域（UndoRepository 的 offers、perform 单事务捕获加修改加写日志、undo 单事务按外键序恢复、pendingRecovery、cleanupExpired 与 24 小时 TTL；UndoScope 的 captureDeleted 参数化查询、captureUpdated 按主键快照、noteInserted 记录新增主键）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
