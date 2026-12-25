module: androidTest/data/
level: L2
parent: ../CLAUDE.md
members:
  FolderOrganizationInstrumentedTest.kt: 文件夹经可逆合并方法（未注入撤销仓库回落直写）合并到父级、按子文件夹展开、删除后重新导入恢复进度/收藏/标签仪器测试
  MigrationInstrumentedTest.kt: Room 迁移测试（手工构造 v1 数据库验证经 1→12 全链迁移保留数据、isFavorite/isHidden/isWatchedCompleted 默认 false、回填移除恢复账本、四个 media_items 索引且无 FTS 表与触发器；手工构造 v5 数据库验证 5→12 迁移保留行、创建三项索引与复合索引 index_media_items_isHidden_addedAt_id 并验证子串搜索与插入/改标题/删除；手工构造 v6 数据库验证 6→7→8→9→10→11→12 删除 media_items_fts 虚拟表与四条同步触发器；手工构造 v8 数据库验证 8→12 新建复合索引、保留行与搜索 id/实体顺序一致；手工构造 v9 数据库验证 9→12 新建 undo_log 表与 index_undo_log_expiresAt 索引、列结构并保留行与写入撤销日志；手工构造 v10 数据库验证 10→12 新建 playback_sessions 与 playback_session_ranges 表及 index_playback_sessions_mediaId 索引、列结构与不回填旧进度伪造历史；手工构造 v11 数据库验证 11→12 增加 isWatchedCompleted 列、片尾/自然归零回填规则、恢复账本默认值与既有会话保留且不伪造新会话；所有链路均断言 isWatchedCompleted 列存在）
  HiddenMediaInstrumentedTest.kt: 隐藏媒体数据链路测试（内存 Room 验证隐藏条目从目录/收藏/历史/搜索/全库流排除、observeHiddenItems 单独返回、批量取消隐藏恢复可见）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
