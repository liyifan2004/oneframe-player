/*
[INPUT]: 依赖 Compose Material3（Scaffold、Text）、foundation（verticalScroll、BoxWithConstraints、LazyColumn、itemsIndexed、item、布局）、LocalLayoutDirection 与 PaddingValues 起止内边距扩展、ui.focus.focusRestorer、lifecycle-runtime-compose（LocalLifecycleOwner、repeatOnLifecycle、LifecycleResumeEffect、collectAsStateWithLifecycle）、androidx.lifecycle.Lifecycle、kotlinx.coroutines.delay、runtime（rememberUpdatedState/rememberSaveable/withFrameNanos）、ui.platform（LocalDensity/LocalFocusManager）、ui.res.stringResource/pluralStringResource 与 R.string/R.plurals 的 history_* 资源、ui.semantics.paneTitle、图标 AppIcons.History 与 ErrorOutline；依赖同包 HistoryViewModel、HistoryUiState、HistoryEntry、HistoryRow（HistoryMediaItemRow.kt）、HistoryDateHeader、formatHistoryDateLabel、HistoryFilterChips、historyFilterLabel、rememberHistoryPlaylistExportAction、HistoryTopBarActions；依赖 ui.components（AppButton、AppCardContainer、AppTopBar、DelayedLoadingIndicator、EmptyState、MediaRowStackPolicy、rememberTelevisionOrKeyboardInput）、ui.formatPlaybackTime、ui.theme（AppSpacing、AppTextStyles、Spacing、appDesignPalette、tabular）、domain（HistoryFilter、HistoryGroupKey、HistoryGroupingPolicy、HistoryDateLabel、HistoryStats、ScreenLayoutPolicy）
[OUTPUT]: 导出 HistoryRoute（含 showBack 是否显示顶栏返回键、onOpenHidden 前往隐藏媒体页与 onOpenPlaybackHistory 打开播放记录详情回调）与 HistoryScreen（内部含 HistorySummaryCard 与 HistoryList，列表挂 focusRestorer；统计摘要与筛选芯片作为 LazyColumn 头部随列表滚动；历史行在 HistoryMediaItemRow.kt，筛选控件在 HistoryFilterControls.kt，导出入口在 HistoryExportAction.kt，M3U 导出在 HistoryPlaylistExporter.kt）
[POS]: ui/history 的播放历史页。顶栏返回由 showBack 控制，作为一级页签根页面时隐藏；错误态/空历史空态容器可垂直滚动并把 Scaffold safeDrawing 内边距（顶部、起止横向与底部/IME）放进滚动内容内边距，加载态居中保留 Scaffold 内边距（不叠加 imePadding），标题说明由 EmptyState 统一播报；统计摘要卡片与筛选芯片移入 LazyColumn 头部避免 200% 横屏头部挤占列表高度。HistoryRoute 只衔接状态、带筛选与标签标识的播放队列交接与 rememberHistoryPlaylistExportAction（导出结果经全局提示 Channel 展示），清空历史先经 AppConfirmSheet 破坏性确认弹层确认再执行，并由全局撤销提示兜底，不持有 Snackbar 宿主或自建消息 Channel；全部可见文案取自字符串资源 res/values/strings_history.xml、strings_w2_history.xml（values-en 提供英文翻译）；Scaffold 设置页面 paneTitle 并显式 contentWindowInsets = WindowInsets.safeDrawing 避让显示开孔，内容按 ScreenLayoutPolicy 宽屏限宽居中；AppTopBar（返回 + 标题「播放历史」+ 有记录时的 HistoryTopBarActions 清空/导出文字按钮）、统计摘要卡片（AppCardContainer elevated，三块指标：记录总数、已播完数、累计播放时长，heading 等宽数字配 caption 标签，启用筛选时补充 caption 说明「统计基于全部历史」）、顶部、起止横向与底部/IME 安全区经 HistoryList startInset/endInset/topInset/bottomInset 进入 contentPadding 使列表可滚到系统栏后、筛选无结果 LazyColumn 同样以 contentPadding 消费顶部/起止横向/底部安全区、HistoryFilterChips 筛选分段与标签下拉、按本地日期分组与 HistoryDateHeader（大字号 ≥1.3× 将条数下移独占一行且日期允许两行省略，时间基准经 repeatOnLifecycle(STARTED) 生命周期感知整分钟刷新以跨午夜更新今天/昨天，恢复前台立即校准且 entries 变化不重置）、挂 focusRestorer 的 LazyColumn 历史行、点击播放、筛选无结果空态、加载态与空态（Ready.hiddenCount 表示隐藏且已播放的条目数，仅大于 0 且无可见记录时展示隐藏说明与「前往隐藏的媒体」主按钮经 onOpenHidden 跳转，否则保留原空态与返回媒体库主按钮）；HistoryList 经共享 MediaRowStackPolicy 计算行紧凑标志传入 HistoryRow；TV/键盘输入下按状态 key 变化（error↔content、filtered-empty↔list）聚焦空态主按钮或首条历史行，输入模式经 rememberUpdatedState 读取且不在 LaunchedEffect/LifecycleResumeEffect 键中（触屏首按硬件键盘不重跑首焦或抢焦点），经 onFocusChanged 实际焦点状态判定成功后才记录 lastRequestedKey 并在失败时 moveFocus(Next) 回退（返回页面保留焦点记忆且页面无焦点时回落请求初始焦点，触屏手机不主动请求；空态与筛选空态由 EmptyState 统一播报 polite liveRegion 且容器可滚动，空态按钮消失重新就绪时重置 lastRequestedKey 补焦目标）；文件尾经 HistoryScreenPreview 无状态回调接缝组合真实 HistoryScreen，附加载/错误/空/正常 4 个页面级 @Preview。 页面级预览经 OneFrameTheme(appearance = AppAppearance()) 组合主题。

[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.HistoryDateLabel
import com.liyifan.oneframe.domain.HistoryFilter
import com.liyifan.oneframe.domain.HistoryGroupKey
import com.liyifan.oneframe.domain.HistoryGroupingPolicy
import com.liyifan.oneframe.domain.HistoryStats
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.ScreenLayoutPolicy
import com.liyifan.oneframe.ui.components.AppButton
import com.liyifan.oneframe.ui.components.AppCardContainer
import com.liyifan.oneframe.ui.components.AppConfirmSheet
import com.liyifan.oneframe.ui.components.AppConfirmSheetOptions
import com.liyifan.oneframe.ui.components.AppConfirmSheetTexts
import com.liyifan.oneframe.ui.components.AppTopBar
import com.liyifan.oneframe.ui.components.DelayedLoadingIndicator
import com.liyifan.oneframe.ui.components.EmptyState
import com.liyifan.oneframe.ui.components.MediaRowStackPolicy
import com.liyifan.oneframe.ui.components.rememberTelevisionOrKeyboardInput
import com.liyifan.oneframe.ui.components.requestFocusVerified
import com.liyifan.oneframe.ui.formatPlaybackTime
import com.liyifan.oneframe.ui.player.PlaybackQueueHandoff
import com.liyifan.oneframe.ui.player.QueueOrderIdentity
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.tabular
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun HistoryRoute(
    viewModel: HistoryViewModel,
    onBack: () -> Unit,
    showBack: Boolean = true,
    onPlayItem: (Long) -> Unit,
    onBrowseLibrary: () -> Unit,
    onOpenHidden: () -> Unit = {},
    onOpenPlaybackHistory: (Long) -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val playlistExport = rememberHistoryPlaylistExportAction(
        visibleEntries = (uiState as? HistoryUiState.Ready)?.entries.orEmpty(),
    )
    var showClearConfirm by rememberSaveable { mutableStateOf(false) }

    HistoryScreen(
        uiState = uiState,
        onBack = onBack,
        showBack = showBack,
        onRetryLoad = viewModel::retryLoad,
        onPlayItem = { mediaId ->
            val ready = uiState as? HistoryUiState.Ready
            val visibleIds = ready
                ?.entries
                ?.map { entry -> entry.item.id }
                .orEmpty()
            if (visibleIds.isNotEmpty() && mediaId in visibleIds) {
                PlaybackQueueHandoff.set(
                    mediaIds = visibleIds,
                    initialMediaId = mediaId,
                    queueKey = ready?.queueOrderKey(),
                )
            } else {
                PlaybackQueueHandoff.clear()
            }
            onPlayItem(mediaId)
        },
        onBrowseLibrary = onBrowseLibrary,
        onOpenHidden = onOpenHidden,
        onFilterSelect = viewModel::setFilter,
        onTagFilterChange = viewModel::setTagFilter,
        onClearFilters = viewModel::clearFilters,
        onToggleFavorite = viewModel::toggleFavorite,
        onMarkWatched = viewModel::markWatched,
        onResetProgress = viewModel::resetProgress,
        onRemoveEntry = viewModel::removeEntry,
        onHideEntry = viewModel::hideEntry,
        onClearHistory = { showClearConfirm = true },
        onExportPlaylist = playlistExport.onExportRequested,
        isExportingPlaylist = playlistExport.isExporting,
        onOpenPlaybackHistory = onOpenPlaybackHistory,
    )
    if (showClearConfirm) {
        val ready = uiState as? HistoryUiState.Ready
        val totalCount = ready?.allEntryCount ?: 0
        val visibleCount = ready?.entries?.size ?: 0
        val message = if (visibleCount != totalCount) {
            pluralStringResource(
                R.plurals.history_clear_dialog_message_filtered,
                totalCount,
                visibleCount,
                totalCount,
            )
        } else {
            pluralStringResource(
                R.plurals.history_clear_dialog_message_all,
                totalCount,
                totalCount,
            )
        }
        AppConfirmSheet(
            texts = AppConfirmSheetTexts(
                title = stringResource(R.string.history_clear_dialog_title),
                message = message,
                confirmText = stringResource(R.string.history_clear_action),
                dismissText = stringResource(R.string.history_cancel),
            ),
            onConfirm = {
                showClearConfirm = false
                viewModel.clearHistory()
            },
            onDismiss = { showClearConfirm = false },
            options = AppConfirmSheetOptions(destructive = true),
        )
    }
}

@Composable
private fun HistoryScreen(
    uiState: HistoryUiState,
    onBack: () -> Unit,
    showBack: Boolean = true,
    onRetryLoad: () -> Unit,
    onPlayItem: (Long) -> Unit,
    onBrowseLibrary: () -> Unit,
    onOpenHidden: () -> Unit,
    onFilterSelect: (HistoryFilter) -> Unit,
    onTagFilterChange: (Long?) -> Unit,
    onClearFilters: () -> Unit,
    onToggleFavorite: (MediaItemEntity) -> Unit,
    onMarkWatched: (HistoryEntry) -> Unit,
    onResetProgress: (HistoryEntry) -> Unit,
    onRemoveEntry: (HistoryEntry) -> Unit,
    onHideEntry: (HistoryEntry) -> Unit,
    onClearHistory: () -> Unit,
    onExportPlaylist: () -> Unit,
    isExportingPlaylist: Boolean,
    onOpenPlaybackHistory: (Long) -> Unit = {},
) {
    val palette = appDesignPalette
    val ready = uiState as? HistoryUiState.Ready
    val hasEntries = ready != null && ready.allEntryCount > 0
    val initialFocusKey: String? = when {
        uiState is HistoryUiState.Error -> "error"
        ready == null -> null
        ready.allEntryCount == 0 -> "empty"
        ready.entries.isEmpty() -> "filtered-empty"
        else -> "list"
    }
    var rootHasFocus by remember { mutableStateOf(false) }
    val initialFocusRequester = rememberFirstEntryFocusRequester(
        isReady = initialFocusKey != null,
        key = initialFocusKey,
        hasFocus = { rootHasFocus },
    )
    val currentRootHasFocus by rememberUpdatedState(rootHasFocus)
    val currentInitialFocusRequester by rememberUpdatedState(initialFocusRequester)
    val resumeFocusScope = rememberCoroutineScope()
    val televisionOrKeyboardInput = rememberTelevisionOrKeyboardInput()
    val currentTelevisionOrKeyboardInput by rememberUpdatedState(televisionOrKeyboardInput)
    val currentInitialFocusKey by rememberUpdatedState(initialFocusKey)
    val focusManager = LocalFocusManager.current
    LifecycleResumeEffect(Unit) {
        if (currentTelevisionOrKeyboardInput && currentInitialFocusKey != null && !currentRootHasFocus) {
            resumeFocusScope.launch {
                withFrameNanos { }
                if (!currentRootHasFocus) {
                    currentInitialFocusRequester.requestFocusVerified(
                        focusManager = focusManager,
                        hasFocus = { rootHasFocus },
                        tag = "HistoryScreen",
                    )
                }
            }
        }
        onPauseOrDispose { }
    }
    val screenTitle = stringResource(R.string.history_title)
    Scaffold(
        modifier = Modifier
            .semantics { paneTitle = screenTitle }
            .onFocusChanged { rootHasFocus = it.hasFocus },
        containerColor = palette.bg,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            AppTopBar(
                title = screenTitle,
                onBack = if (showBack) onBack else null,
                actions = {
                    HistoryTopBarActions(
                        hasEntries = hasEntries,
                        visibleEntryCount = ready?.entries?.size ?: 0,
                        isExportingPlaylist = isExportingPlaylist,
                        onClearRequest = onClearHistory,
                        onExportPlaylist = onExportPlaylist,
                    )
                },
            )
        },
    ) { padding ->
        val layoutDirection = LocalLayoutDirection.current
        val safeStart = padding.calculateStartPadding(layoutDirection)
        val safeEnd = padding.calculateEndPadding(layoutDirection)
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            val maxContentWidth = ScreenLayoutPolicy.contentMaxWidthDp(maxWidth.value)
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .then(
                        if (maxContentWidth != null) {
                            Modifier.widthIn(max = maxContentWidth.dp)
                        } else {
                            Modifier.fillMaxSize()
                        },
                    ),
            ) {
                when (val state = uiState) {
                    HistoryUiState.Loading -> Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding),
                        contentAlignment = Alignment.Center,
                    ) {
                        DelayedLoadingIndicator()
                    }

                    HistoryUiState.Error -> Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .consumeWindowInsets(padding)
                            .verticalScroll(rememberScrollState())
                            .padding(
                                start = safeStart + AppSpacing.screenHorizontal,
                                end = safeEnd + AppSpacing.screenHorizontal,
                                top = padding.calculateTopPadding(),
                                bottom = padding.calculateBottomPadding() + AppSpacing.screenBottom,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        EmptyState(
                            icon = AppIcons.ErrorOutline,
                            title = stringResource(R.string.history_load_failed_title),
                            description = stringResource(R.string.history_load_failed_description),
                            action = {
                                AppButton(
                                    text = stringResource(R.string.history_retry),
                                    onClick = onRetryLoad,
                                    modifier = Modifier.focusRequester(initialFocusRequester),
                                )
                            },
                        )
                    }

                    is HistoryUiState.Ready -> if (state.allEntryCount == 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .consumeWindowInsets(padding)
                                .verticalScroll(rememberScrollState())
                                .padding(
                                    start = safeStart,
                                    end = safeEnd,
                                    top = padding.calculateTopPadding(),
                                    bottom = padding.calculateBottomPadding() + AppSpacing.screenBottom,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (state.hiddenCount > 0) {
                                EmptyState(
                                    icon = AppIcons.VisibilityOff,
                                    title = stringResource(R.string.history_hidden_empty_title),
                                    description = pluralStringResource(
                                        R.plurals.history_hidden_empty_description,
                                        state.hiddenCount,
                                        state.hiddenCount,
                                    ),
                                    action = {
                                        AppButton(
                                            text = stringResource(R.string.history_hidden_empty_open_hidden),
                                            onClick = onOpenHidden,
                                            modifier = Modifier.focusRequester(initialFocusRequester),
                                        )
                                    },
                                )
                            } else {
                                EmptyState(
                                    icon = AppIcons.History,
                                    title = stringResource(R.string.history_empty_title),
                                    description = stringResource(R.string.history_empty_description),
                                    action = {
                                        AppButton(
                                            text = stringResource(R.string.history_back_to_library),
                                            onClick = onBrowseLibrary,
                                            modifier = Modifier.focusRequester(initialFocusRequester),
                                        )
                                    },
                                )
                            }
                        }
                    } else {
                        val isFiltered = state.filter != HistoryFilter.ALL ||
                            state.selectedTagId != null
                        val headerContent: @Composable () -> Unit = {
                            Column {
                                HistorySummaryCard(
                                    stats = state.stats,
                                    isFiltered = isFiltered,
                                    modifier = Modifier.padding(top = AppSpacing.screenTop),
                                )
                                HistoryFilterChips(
                                    selected = state.filter,
                                    tags = state.tags,
                                    selectedTagId = state.selectedTagId,
                                    onSelect = onFilterSelect,
                                    onTagFilterChange = onTagFilterChange,
                                    modifier = Modifier.padding(
                                        top = Spacing.s8,
                                        bottom = Spacing.s4,
                                    ),
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .consumeWindowInsets(padding),
                        ) {
                            if (state.entries.isEmpty()) {
                                val filterLabel = historyFilterLabel(state.filter)
                                val selectedTagName = state.tags
                                    .firstOrNull { tag -> tag.id == state.selectedTagId }
                                    ?.name
                                val emptyDescription = when {
                                    selectedTagName != null && state.filter != HistoryFilter.ALL ->
                                        stringResource(
                                            R.string.history_filtered_empty_by_filter_and_tag,
                                            filterLabel,
                                            selectedTagName,
                                        )

                                    selectedTagName != null ->
                                        stringResource(
                                            R.string.history_filtered_empty_by_tag,
                                            selectedTagName,
                                        )

                                    else -> stringResource(
                                        R.string.history_filtered_empty_description,
                                        filterLabel,
                                    )
                                }
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(
                                        start = safeStart + AppSpacing.screenHorizontal,
                                        end = safeEnd + AppSpacing.screenHorizontal,
                                        top = padding.calculateTopPadding(),
                                        bottom = padding.calculateBottomPadding() + AppSpacing.screenBottom,
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(Spacing.s4),
                                ) {
                                    item(key = "history-header", contentType = "history-header") {
                                        headerContent()
                                    }
                                    item(key = "history-filtered-empty", contentType = "history-state") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = Spacing.s24),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            EmptyState(
                                                icon = AppIcons.History,
                                                title = stringResource(R.string.history_filtered_empty_title),
                                                description = emptyDescription,
                                                action = {
                                                    AppButton(
                                                        text = stringResource(R.string.history_view_all),
                                                        onClick = onClearFilters,
                                                        modifier = Modifier.focusRequester(initialFocusRequester),
                                                    )
                                                },
                                            )
                                        }
                                    }
                                }
                            } else {
                                HistoryList(
                                    entries = state.entries,
                                    onPlayItem = onPlayItem,
                                    onToggleFavorite = onToggleFavorite,
                                    onMarkWatched = onMarkWatched,
                                    onResetProgress = onResetProgress,
                                    onRemoveEntry = onRemoveEntry,
                                    onHideEntry = onHideEntry,
                                    onOpenPlaybackHistory = onOpenPlaybackHistory,
                                    firstEntryFocusModifier = Modifier.focusRequester(initialFocusRequester),
                                    startInset = safeStart,
                                    endInset = safeEnd,
                                    topInset = padding.calculateTopPadding(),
                                    bottomInset = padding.calculateBottomPadding(),
                                    header = headerContent,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistorySummaryCard(
    stats: HistoryStats,
    isFiltered: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = appDesignPalette
    AppCardContainer(
        modifier = modifier,
        elevated = true,
        padding = Spacing.none,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = AppSpacing.cardPadding,
                    vertical = AppSpacing.cardPaddingCompact,
                ),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HistorySummaryMetric(
                    value = stats.totalCount.toString(),
                    label = stringResource(R.string.history_stat_total_label),
                    modifier = Modifier.weight(1f),
                )
                HistorySummaryMetric(
                    value = stats.finishedCount.toString(),
                    label = stringResource(R.string.history_stat_finished_label),
                    modifier = Modifier.weight(1f),
                )
                HistorySummaryMetric(
                    value = formatPlaybackTime(stats.watchedDurationMs),
                    label = stringResource(R.string.history_stat_watched_label),
                    modifier = Modifier.weight(1f),
                )
            }
            if (isFiltered) {
                Spacer(Modifier.height(Spacing.s8))
                Text(
                    text = stringResource(R.string.history_summary_all_scope),
                    style = AppTextStyles.caption,
                    color = palette.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun HistorySummaryMetric(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    val palette = appDesignPalette
    Column(modifier = modifier) {
        Text(
            text = value,
            style = AppTextStyles.heading.tabular(),
            color = palette.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(Spacing.s4))
        Text(
            text = label,
            style = AppTextStyles.caption,
            color = palette.textSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun HistoryList(
    entries: List<HistoryEntry>,
    onPlayItem: (Long) -> Unit,
    onToggleFavorite: (MediaItemEntity) -> Unit,
    onMarkWatched: (HistoryEntry) -> Unit,
    onResetProgress: (HistoryEntry) -> Unit,
    onRemoveEntry: (HistoryEntry) -> Unit,
    onHideEntry: (HistoryEntry) -> Unit,
    onOpenPlaybackHistory: (Long) -> Unit = {},
    firstEntryFocusModifier: Modifier = Modifier,
    startInset: Dp = Spacing.none,
    endInset: Dp = Spacing.none,
    topInset: Dp = Spacing.none,
    bottomInset: Dp = Spacing.none,
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit = {},
) {
    val entriesById = remember(entries) { entries.associateBy { it.item.id } }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val resumedNow = System.currentTimeMillis()
            if (shouldRefreshHistoryMinute(nowMs, resumedNow)) {
                nowMs = resumedNow
            }
            while (true) {
                delay(historyMinuteWaitMs(System.currentTimeMillis()))
                val current = System.currentTimeMillis()
                if (shouldRefreshHistoryMinute(nowMs, current)) {
                    nowMs = current
                }
            }
        }
    }
    val groups = remember(entries, nowMs) {
        HistoryGroupingPolicy.groupHistoryPages(
            entries = entries.map { entry ->
                HistoryGroupKey(
                    id = entry.item.id,
                    playedAtMs = entry.item.lastPlayedAt ?: 0L,
                )
            },
            nowMs = nowMs,
        )
    }
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val availableWidthDp = (
            maxWidth.value - AppSpacing.screenHorizontal.value * 2f
            ).coerceAtLeast(0f)
        val stackActions = MediaRowStackPolicy.shouldStackActions(
            availableWidthDp = availableWidthDp,
            fontScale = LocalDensity.current.fontScale,
        )
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .focusRestorer(),
            contentPadding = PaddingValues(
                start = AppSpacing.screenHorizontal + startInset,
                end = AppSpacing.screenHorizontal + endInset,
                top = AppSpacing.inlineGap + topInset,
                bottom = AppSpacing.screenBottom + bottomInset,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.s4),
        ) {
            item(key = "history-header", contentType = "history-header") {
                header()
            }
            groups.forEachIndexed { groupIndex, group ->
                item(
                    key = "history-date-${group.dateKey}",
                    contentType = "history-date-header",
                ) {
                    HistoryDateHeader(
                        label = historyDateLabelText(
                            HistoryGroupingPolicy.dateLabel(group.dateKey, nowMs),
                        ),
                        count = group.count,
                        modifier = if (groupIndex == 0) {
                            Modifier
                        } else {
                            Modifier.padding(top = Spacing.s8)
                        },
                    )
                }
                val groupEntries = group.entries.mapNotNull { key -> entriesById[key.id] }
                itemsIndexed(
                    items = groupEntries,
                    key = { _, entry -> entry.item.id },
                    contentType = { _, _ -> "history-row" },
                ) { entryIndex, entry ->
                    HistoryRow(
                        entry = entry,
                        onClick = { onPlayItem(entry.item.id) },
                        onToggleFavorite = { onToggleFavorite(entry.item) },
                        onMarkWatched = { onMarkWatched(entry) },
                        onResetProgress = { onResetProgress(entry) },
                        onHide = { onHideEntry(entry) },
                        onRemove = { onRemoveEntry(entry) },
                        onOpenPlaybackHistory = { onOpenPlaybackHistory(entry.item.id) },
                        modifier = Modifier,
                        firstEntryFocusModifier = if (groupIndex == 0 && entryIndex == 0) {
                            firstEntryFocusModifier
                        } else {
                            Modifier
                        },
                        stackActions = stackActions,
                    )
                }
            }
        }
    }
}

/** 仅在页面首次就绪时请求一次初始焦点；返回页面时保留焦点记忆。 */
@Composable
private fun rememberFirstEntryFocusRequester(
    isReady: Boolean,
    key: Any? = Unit,
    hasFocus: () -> Boolean,
): FocusRequester {
    val enabled = rememberTelevisionOrKeyboardInput()
    val currentEnabled by rememberUpdatedState(enabled)
    val focusManager = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    var lastRequestedKey by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(isReady, key) {
        if (!isReady) {
            lastRequestedKey = null
            return@LaunchedEffect
        }
        val targetKey = key?.toString() ?: return@LaunchedEffect
        if (!currentEnabled || targetKey == lastRequestedKey) return@LaunchedEffect
        val focused = requester.requestFocusVerified(
            focusManager = focusManager,
            hasFocus = hasFocus,
            tag = "HistoryScreen",
        )
        if (focused) lastRequestedKey = targetKey
    }
    return requester
}

@Composable
private fun historyDateLabelText(label: HistoryDateLabel): String = formatHistoryDateLabel(
    label = label,
    todayText = stringResource(R.string.history_date_today),
    yesterdayText = stringResource(R.string.history_date_yesterday),
    unknownText = stringResource(R.string.history_date_unknown),
    monthDayFormat = stringResource(R.string.history_date_month_day_format),
    fullDateFormat = stringResource(R.string.history_date_full_date_format),
)

@Composable
private fun HistoryScreenPreview(
    uiState: HistoryUiState,
    fontScale: Float = 1f,
) {
    OneFrameTheme(appearance = AppAppearance(), fontScale = fontScale) {
        HistoryScreen(
            uiState = uiState,
            onBack = {},
            onRetryLoad = {},
            onPlayItem = {},
            onBrowseLibrary = {},
            onOpenHidden = {},
            onFilterSelect = {},
            onTagFilterChange = {},
            onClearFilters = {},
            onToggleFavorite = {},
            onMarkWatched = {},
            onResetProgress = {},
            onRemoveEntry = {},
            onHideEntry = {},
            onClearHistory = {},
            onExportPlaylist = {},
            isExportingPlaylist = false,
        )
    }
}

private fun previewHistoryEntry(
    id: Long,
    title: String,
    mediaType: MediaType,
    isFavorite: Boolean = false,
): HistoryEntry = HistoryEntry(
    item = MediaItemEntity(
        id = id,
        folderId = 1L,
        uri = "content://media/external/file/$id",
        title = title,
        fileName = if (mediaType == MediaType.VIDEO) "$title.mp4" else "$title.mp3",
        mediaType = mediaType,
        durationMs = 2_700_000L,
        sizeBytes = 64_000_000L,
        relativePath = "第 1 季",
        parentPath = "第 1 季",
        addedAt = 1_700_000_000_000L,
        positionMs = 754_000L,
        lastPlayedAt = 1_700_000_000_000L,
        isFavorite = isFavorite,
    ),
    folderName = "电影收藏",
)

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun HistoryScreenLoadingPreview() {
    HistoryScreenPreview(HistoryUiState.Loading)
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun HistoryScreenErrorPreview() {
    HistoryScreenPreview(HistoryUiState.Error)
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun HistoryScreenEmptyPreview() {
    HistoryScreenPreview(
        HistoryUiState.Ready(
            entries = emptyList(),
            allEntryCount = 0,
        ),
    )
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun HistoryScreenReadyPreview() {
    HistoryScreenPreview(
        HistoryUiState.Ready(
            entries = listOf(
                previewHistoryEntry(1L, "深潜第一集", MediaType.VIDEO, isFavorite = true),
                previewHistoryEntry(2L, "海岸线原声", MediaType.AUDIO),
            ),
            allEntryCount = 2,
            stats = HistoryStats(
                totalCount = 2,
                finishedCount = 1,
                inProgressCount = 1,
                favoriteCount = 1,
                watchedDurationMs = 3_600_000L,
            ),
        ),
    )
}

/** 历史页当前可见队列的持久化标识：筛选类型与标签。 */
private fun HistoryUiState.Ready.queueOrderKey(): String = QueueOrderIdentity.history(
    filter = filter.name,
    selectedTagId = selectedTagId,
)
