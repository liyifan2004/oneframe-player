module: test/data/undo/
level: L2
parent: ../CLAUDE.md
members:
  UndoPayloadCodecTest.kt: 撤销载荷编解码纯 JVM 单测（Long/Double/String/null/ByteArray 与空值往返、全部表与操作类型覆盖、NaN/无穷/-0.0/极值原始位无损、非法载荷拒绝）
  UndoRepositoryTest.kt: Robolectric 内存 Room 撤销仓库单测（删除与更新前像恢复逐行一致、新增主键行删除、更新恢复不触发外键级联、perform 中途失败整体回滚、幂等与 NotFound、24 小时过期与清理、pendingRecovery 最近一条、offers 发射、损坏载荷返回 Failed）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
