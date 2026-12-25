module: ui/playbackhistory/
level: L2
parent: ../CLAUDE.md
members:
  PlaybackHistoryViewModel.kt: 播放记录详情状态持有者（PlaybackHistoryUiState 加载/未找到/失败/就绪与会话列表、累计覆盖率与媒体级已看完；PlaybackHistoryTextResources 与 AndroidPlaybackHistoryTextResources 资源解析；按媒体读取会话、清空播放记录后刷新并投递全局提示；factory 从 OneFrameApplication 取应用上下文）
  PlaybackHistorySessionCard.kt: 会话卡片视觉层（PlaybackSessionHeader 本地起止时间与来源标签、PlaybackSessionRanges 区间摘录与 Canvas 分段高亮进度条、CompletedBadge（无底衬对勾与已看到结尾/未看到结尾文本）/SessionCompletedBadge 播完徽标、SessionSourceTag 手动/自动续播/队列连播标签）
  PlaybackHistoryScreen.kt: 播放记录详情界面（PlaybackHistoryRoute 收集状态；PlaybackHistoryScreen 顶栏、媒体名与累计覆盖率卡片、已看到结尾/未看到结尾徽标、SectionHeader 会话列表、会话卡片起止时间/来源标签/区间分段高亮进度条/播完状态、空态「仅记录自本次更新起的播放」、加载/未找到/失败重试态、清空播放记录的破坏性 AppConfirmSheet 二次确认）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
