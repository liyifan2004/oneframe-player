module: test/data/undo/
level: L2
parent: ../CLAUDE.md
members:
  UndoPayloadCodecTest.kt: 撤销载荷编解码纯 JVM 单测（Long/Double/String/null/ByteArray 与空值往返、全部表与操作类型覆盖、多列主键与快照往返、旧格式载荷解码、NaN/无穷/-0.0/极值原始位无损、非法载荷拒绝）
  UndoRepositoryTest.kt: Robolectric 内存 Room 撤销仓库单测（删除与更新前像恢复逐行一致、新增主键行删除、更新恢复不触发外键级联、文本主键与复合主键恢复、键列校验拒绝、空捕获不写日志不发提示、非 Room 快照恢复与失败回滚、perform 中途失败整体回滚、幂等与 NotFound、24 小时过期与清理、pendingRecovery 与 pendingRecoveries、offers 积压不丢、旧载荷兼容、进程重启恢复、损坏载荷返回 Failed）
  UndoPreconditionTest.kt: Robolectric 内存 Room 撤销前校验单测（合并新建父文件夹在合并后新增媒体时撤销失败且新条目与标签关联保留、被捕获行未还原且 undo_log 未标记 restored 可重试、移除新增媒体后重试撤销成功、父文件夹为空时正常删除父文件夹并撤销成功，3 个用例）
  UndoPreconditionRegistryTest.kt: Robolectric 内存 Room 撤销前校验注册点单测（注册校验通过时收到解码载荷并正常恢复、返回原因码拒绝时整体回滚并返回 Failed 且同名 action 覆盖后重试恢复、校验抛异常按 FAILURE_REASON_PRECONDITION_ERROR 拒绝并记录 AppLog、校验取消异常传播、未注册 action 不受影响、已恢复记录重复 undo 幂等且不重复校验，6 个用例）
  UndoRestoreOrderingTest.kt: Robolectric 内存 Room 撤销恢复顺序单测（合并到未导入新父级后撤销标签关联一条不少、新建父文件夹与新增子行再加被删旧行的混合撤销）
  UndoRowKeyTest.kt: 撤销行键纯 JVM 单测（单列 Long、单列文本与多列键构造、列与值校验拒绝、SQL 绑定参数归一化与 UndoValue 转换）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
