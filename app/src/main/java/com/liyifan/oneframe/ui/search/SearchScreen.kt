/*
[INPUT]: 依赖 Compose foundation（clickable、interaction.MutableInteractionSource、layout/WindowInsets/safeDrawing/consumeWindowInsets、LazyColumn、键盘选项与动作）、Material3（Icon/Scaffold/Text）、ui.focus、ui.input.key（消费硬件 Enter）、ui.res.stringResource/pluralStringResource 与 R.string/R.plurals 资源、lifecycle-runtime-compose、runtime（LaunchedEffect/rememberSaveable/rememberUpdatedState）、ui.components（AppTopBar、AppSortMenu、AppSearchField、AppSearchFieldOptions、AppIconButton、AppIconButtonOptions、AppPrimaryButton、AppSecondaryButton、AppTextButton、DelayedLoadingIndicator、EmptyState、SectionHeader、HapticTier、appHaptic、rememberTelevisionOrKeyboardInput、initialFocusGroup）、ui.notice（AppNotice、AppNoticeAction、LocalAppNoticeController）、ui.player.PlaybackQueueHandoff、ui.theme（appDesignPalette、AppTextStyles、AppRadii、AppSpacing、AppIconSize、AppIcons、appFocusIndication 等）与同包 SearchViewModel、SearchUiState、SearchPhase、SearchMessage（asText 资源解析）、SearchError、SearchResultItem、SearchResultList、FilterChips、mediaSearchFilterLabel、visibleSearchPlaybackIds
[OUTPUT]: 导出 SearchRoute（含 onBack、onPlayItem、onImportClick、onOpenHidden；返回前 clearSessionOnLeave）与 internal SearchMessage.asText；文件内私有 SearchScreen（顶栏 Column 在搜索输入框后挂载 AppTopBarBannerReservationSpacer 为全局更新横幅预留占位）、SearchInput、RecentSearches、EmptySearchResults、StateMessage、rememberFirstEntryFocusRequester 与页面级 @Preview
[POS]: ui/search 的搜索页。SearchRoute 在返回时清理会话、打开结果前记录当前查询并写入带查询与筛选排序标识的 PlaybackQueueHandoff；SearchScreen 把一次性消息按资源解析为文案后经 LocalAppNoticeController 投递全局 AppNotice，历史删除与清空携带撤销动作 AppNoticeAction（调用 undoRemoveHistory/undoClearHistory），不再自建 Snackbar 宿主或取消旧 Snackbar；隐藏结果的成功反馈与撤销由持久化撤销仓库与全局提示宿主承接。搜索输入使用 AppSearchField（clearHint 必填、清除回焦、IME 搜索与硬件 Enter 处理），保留首次进入触屏自动聚焦、lastRequestedKey、onFocusChanged 实际焦点验证、LifecycleResume 补焦与 clearQueryAndFocusInput 统一入口；最近搜索行保留共享焦点环与 TAP 触觉，删除按钮使用 AppIconButton + DeleteOutline，清空历史直接执行不弹确认；结果上方 FilterChips，结果计数使用 micro 等宽 liveRegion，空查询/空库/隐藏引导/加载/无结果/筛选无结果/错误 EmptyState（错误重试使用 Replay 图标）状态完整，Scaffold safeDrawing 内边距与宽屏限宽居中。 页面级预览经 OneFrameTheme(appearance = AppAppearance()) 组合主题。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.search
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.MediaSearchFilter
import com.liyifan.oneframe.domain.MediaSearchPolicy
import com.liyifan.oneframe.domain.MediaSortField
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.ScreenLayoutPolicy
import com.liyifan.oneframe.domain.SortDirection
import com.liyifan.oneframe.domain.TagSummary
import com.liyifan.oneframe.ui.components.AppIconButton
import com.liyifan.oneframe.ui.components.AppIconButtonOptions
import com.liyifan.oneframe.ui.components.AppNavigationBackHandler
import com.liyifan.oneframe.ui.components.AppPrimaryButton
import com.liyifan.oneframe.ui.components.AppSearchField
import com.liyifan.oneframe.ui.components.AppSearchFieldOptions
import com.liyifan.oneframe.ui.components.AppSecondaryButton
import com.liyifan.oneframe.ui.components.AppSortMenu
import com.liyifan.oneframe.ui.components.AppTextButton
import com.liyifan.oneframe.ui.components.AppTopBar
import com.liyifan.oneframe.ui.components.AppTopBarBannerReservationSpacer
import com.liyifan.oneframe.ui.components.DelayedLoadingIndicator
import com.liyifan.oneframe.ui.components.EmptyState
import com.liyifan.oneframe.ui.components.HapticTier
import com.liyifan.oneframe.ui.components.SectionHeader
import com.liyifan.oneframe.ui.components.appHaptic
import com.liyifan.oneframe.ui.components.initialFocusGroup
import com.liyifan.oneframe.ui.components.rememberTelevisionOrKeyboardInput
import com.liyifan.oneframe.ui.notice.AppNotice
import com.liyifan.oneframe.ui.notice.AppNoticeAction
import com.liyifan.oneframe.ui.notice.LocalAppNoticeController
import com.liyifan.oneframe.ui.player.PlaybackQueueHandoff
import com.liyifan.oneframe.ui.player.QueueOrderIdentity
import com.liyifan.oneframe.ui.player.QueueOrderSearchScope
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndicationForShape
import com.liyifan.oneframe.ui.theme.tabular
import kotlinx.coroutines.launch
import java.util.Locale

/** 搜索消息按当前语言资源解析文案；撤销动作由 SearchRoute 按消息类型装配。 */
@Composable
internal fun SearchMessage.asText(): String = when (this) {
    SearchMessage.FavoriteUpdateFailed ->
        stringResource(R.string.search_favorite_update_failed)
    is SearchMessage.FavoriteUpdated -> stringResource(
        if (isFavorite) R.string.search_favorite_added_format else R.string.search_favorite_removed_format,
        title,
    )
    SearchMessage.HideFailed ->
        stringResource(R.string.search_message_hide_failed)
    is SearchMessage.HistoryRemoved ->
        stringResource(R.string.search_message_history_removed_format, query)
    is SearchMessage.HistoryCleared ->
        pluralStringResource(R.plurals.search_message_history_cleared, count, count)
}

@Composable
fun SearchRoute(
    viewModel: SearchViewModel,
    onBack: () -> Unit,
    onPlayItem: (Long) -> Unit,
    onImportClick: () -> Unit,
    onOpenHidden: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    SearchScreen(
        uiState = uiState,
        onBack = {
            viewModel.clearSessionOnLeave()
            onBack()
        },
        onImportClick = onImportClick,
        onOpenHidden = onOpenHidden,
        onQueryChange = viewModel::onQueryChange,
        onSearchAction = viewModel::submitQuery,
        onClearQuery = viewModel::clearQuery,
        onFilterSelect = viewModel::onFilterSelect,
        onToggleFavoritesOnly = viewModel::toggleFavoritesOnly,
        onTagFilterChange = viewModel::setTagFilter,
        onSortFieldChange = viewModel::setSortField,
        onSortDirectionChange = viewModel::setSortDirection,
        onClearFilters = viewModel::clearFilters,
        onRetry = viewModel::retry,
        onPlayItem = { mediaId ->
            viewModel.recordCurrentQueryToHistory()
            val visibleIds = visibleSearchPlaybackIds(uiState.phase, mediaId)
            if (visibleIds != null) {
                PlaybackQueueHandoff.set(
                    mediaIds = visibleIds,
                    initialMediaId = mediaId,
                    queueKey = QueueOrderIdentity.search(
                        QueueOrderSearchScope(
                            query = uiState.query,
                            filter = uiState.filter.name,
                            favoritesOnly = uiState.favoritesOnly,
                            selectedTagId = uiState.selectedTagId,
                            sortField = uiState.sortField.name,
                            sortDirection = uiState.sortDirection.name,
                        ),
                    ),
                )
            } else {
                PlaybackQueueHandoff.clear()
            }
            onPlayItem(mediaId)
        },
        onHistorySelect = viewModel::onHistorySelect,
        onRemoveHistoryItem = viewModel::removeHistoryItem,
        onClearHistory = viewModel::clearHistory,
        onToggleFavorite = viewModel::toggleFavorite,
        onHideItem = viewModel::hideResult,
        onUndoRemoveHistory = { query -> viewModel.undoRemoveHistory(query) },
        onUndoClearHistory = viewModel::undoClearHistory,
        onMessageShown = viewModel::consumeMessage,
    )
}

@Composable
private fun SearchScreen(
    uiState: SearchUiState,
    onBack: () -> Unit,
    onImportClick: () -> Unit,
    onOpenHidden: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSearchAction: () -> Unit,
    onClearQuery: () -> Unit,
    onFilterSelect: (MediaSearchFilter) -> Unit,
    onToggleFavoritesOnly: () -> Unit,
    onTagFilterChange: (Long?) -> Unit,
    onSortFieldChange: (MediaSortField) -> Unit,
    onSortDirectionChange: (SortDirection) -> Unit,
    onClearFilters: () -> Unit,
    onRetry: () -> Unit,
    onPlayItem: (Long) -> Unit,
    onHistorySelect: (String) -> Unit,
    onRemoveHistoryItem: (String) -> Unit,
    onClearHistory: () -> Unit,
    onToggleFavorite: (MediaItemEntity) -> Unit,
    onHideItem: (MediaItemEntity) -> Unit,
    onUndoRemoveHistory: (String) -> Unit,
    onUndoClearHistory: () -> Unit,
    onMessageShown: () -> Unit,
) {
    val palette = appDesignPalette
    val televisionOrKeyboardInput = rememberTelevisionOrKeyboardInput()
    var rootHasFocus by remember { mutableStateOf(false) }
    var inputHasFocus by remember { mutableStateOf(false) }
    var listHasFocus by remember { mutableStateOf(false) }
    val listFocusRequester = remember { FocusRequester() }
    var pendingListFocus by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusScope = rememberCoroutineScope()
    val resumeScope = rememberCoroutineScope()
    val focusRequester = rememberFirstEntryFocusRequester(
        isReady = true,
        key = "search-input",
        hasFocus = { inputHasFocus },
    )
    val currentPageHasFocus by rememberUpdatedState(rootHasFocus)
    val currentFocusRequester by rememberUpdatedState(focusRequester)
    val currentTelevisionOrKeyboardInput by rememberUpdatedState(televisionOrKeyboardInput)
    val requestInputFocus: (Boolean) -> Unit = { showKeyboard ->
        focusScope.launch {
            val focused = focusRequester.requestFocusVerified(focusManager) { inputHasFocus }
            if (focused && showKeyboard) keyboardController?.show()
        }
    }
    val clearQueryAndFocusInput: () -> Unit = {
        onClearQuery()
        requestInputFocus(!televisionOrKeyboardInput)
    }
    val retryWithListFocus: () -> Unit = {
        pendingListFocus = true
        onRetry()
    }
    val clearFiltersWithListFocus: () -> Unit = {
        pendingListFocus = true
        onClearFilters()
    }
    LaunchedEffect(uiState.phase, televisionOrKeyboardInput, pendingListFocus) {
        if (!pendingListFocus || !televisionOrKeyboardInput) return@LaunchedEffect
        val phase = uiState.phase
        if (phase !is SearchPhase.Results || phase.items.isEmpty()) return@LaunchedEffect
        pendingListFocus = false
        listFocusRequester.requestFocusVerified(focusManager) { listHasFocus }
    }
    LifecycleResumeEffect(Unit) {
        if (currentTelevisionOrKeyboardInput && !currentPageHasFocus) {
            resumeScope.launch {
                withFrameNanos { }
                if (!currentPageHasFocus) {
                    currentFocusRequester.requestFocusVerified(focusManager) { inputHasFocus }
                }
            }
        }
        onPauseOrDispose { }
    }
    AppNavigationBackHandler(enabled = true) {
        onBack()
    }
    val noticeController = LocalAppNoticeController.current
    val noticeSequence = remember { LongArray(1) }
    var autoFocusHandled by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (autoFocusHandled) return@LaunchedEffect
        autoFocusHandled = true
        if (uiState.query.isNotEmpty() || uiState.phase !is SearchPhase.Idle) {
            return@LaunchedEffect
        }
        if (!currentTelevisionOrKeyboardInput) {
            requestInputFocus(true)
        }
    }
    val currentMessage = uiState.message
    val messageText = currentMessage?.asText()
    val undoLabel = stringResource(R.string.search_undo)
    LaunchedEffect(uiState.message) {
        val message = uiState.message ?: return@LaunchedEffect
        val text = messageText ?: return@LaunchedEffect
        onMessageShown()
        val next = noticeSequence[0] + 1L
        noticeSequence[0] = next
        val action = when (message) {
            is SearchMessage.HistoryRemoved -> AppNoticeAction(label = undoLabel) {
                onUndoRemoveHistory(message.query)
            }
            is SearchMessage.HistoryCleared -> AppNoticeAction(label = undoLabel) {
                onUndoClearHistory()
            }
            else -> null
        }
        noticeController.post(
            AppNotice.plain(
                id = "search-$next",
                text = text,
                action = action,
            ),
        )
    }
    val normalizedQuery = MediaSearchPolicy.normalizeQuery(uiState.query)
    val screenTitle = stringResource(R.string.search_title)

    Scaffold(
        modifier = Modifier
            .semantics { paneTitle = screenTitle }
            .onFocusChanged { rootHasFocus = it.hasFocus },
        containerColor = palette.bg,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Column(
                modifier = Modifier.windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
                ),
            ) {
                AppTopBar(
                    title = screenTitle,
                    onBack = onBack,
                    reserveBannerSpace = false,
                    actions = {
                        if (normalizedQuery.isNotEmpty()) {
                            AppSortMenu(
                                sortField = uiState.sortField,
                                sortDirection = uiState.sortDirection,
                                onSortFieldChange = onSortFieldChange,
                                onSortDirectionChange = onSortDirectionChange,
                            )
                        }
                    },
                )
                SearchInput(
                    query = uiState.query,
                    focusRequester = focusRequester,
                    onQueryChange = onQueryChange,
                    onSearchAction = onSearchAction,
                    onClearQuery = clearQueryAndFocusInput,
                    televisionOrKeyboardInput = televisionOrKeyboardInput,
                    onInputFocusChanged = { inputHasFocus = it },
                    onRequestFocus = { requestInputFocus(false) },
                )
                AppTopBarBannerReservationSpacer()
            }
        },
    ) { padding ->
        val layoutDirection = LocalLayoutDirection.current
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(padding),
            contentAlignment = Alignment.TopCenter,
        ) {
            val maxContentWidth = ScreenLayoutPolicy.contentMaxWidthDp(maxWidth.value)
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(
                        start = padding.calculateStartPadding(layoutDirection),
                        end = padding.calculateEndPadding(layoutDirection),
                        top = padding.calculateTopPadding(),
                    )
                    .then(
                        if (maxContentWidth != null) {
                            Modifier.widthIn(max = maxContentWidth.dp)
                        } else {
                            Modifier.fillMaxWidth()
                        },
                    ),
            ) {
                if (normalizedQuery.isNotEmpty()) {
                    FilterChips(
                        selected = uiState.filter,
                        favoritesOnly = uiState.favoritesOnly,
                        tags = uiState.tags,
                        selectedTagId = uiState.selectedTagId,
                        onSelect = onFilterSelect,
                        onToggleFavoritesOnly = onToggleFavoritesOnly,
                        onTagFilterChange = onTagFilterChange,
                        modifier = Modifier.padding(
                            start = AppSpacing.screenHorizontal,
                            end = AppSpacing.screenHorizontal,
                            top = Spacing.s8,
                            bottom = Spacing.s4,
                        ),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    when (val phase = uiState.phase) {
                        SearchPhase.Idle -> if (normalizedQuery.isEmpty() && uiState.history.isNotEmpty()) {
                            RecentSearches(
                                history = uiState.history,
                                onSelect = { query ->
                                    onHistorySelect(query)
                                    if (televisionOrKeyboardInput) {
                                        requestInputFocus(false)
                                    } else {
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                    }
                                },
                                onRemove = onRemoveHistoryItem,
                                onClear = onClearHistory,
                                bottomInset = padding.calculateBottomPadding(),
                            )
                        } else if (uiState.libraryEmpty && uiState.hiddenCount > 0) {
                            StateMessage(
                                icon = AppIcons.VisibilityOff,
                                title = stringResource(R.string.search_hidden_empty_title),
                                description = pluralStringResource(
                                    R.plurals.search_hidden_empty_description,
                                    uiState.hiddenCount,
                                    uiState.hiddenCount,
                                ),
                                action = {
                                    AppPrimaryButton(
                                        text = stringResource(R.string.search_hidden_empty_open_hidden),
                                        onClick = onOpenHidden,
                                    )
                                },
                                bottomInset = padding.calculateBottomPadding(),
                            )
                        } else if (uiState.libraryEmpty) {
                            StateMessage(
                                icon = AppIcons.Search,
                                title = stringResource(R.string.search_empty_library_title),
                                description = stringResource(R.string.search_empty_library_description),
                                action = {
                                    AppPrimaryButton(
                                        text = stringResource(R.string.search_empty_library_action),
                                        onClick = onImportClick,
                                    )
                                },
                                bottomInset = padding.calculateBottomPadding(),
                            )
                        } else {
                            StateMessage(
                                icon = AppIcons.Search,
                                title = stringResource(R.string.search_idle_title),
                                description = stringResource(R.string.search_idle_description),
                                bottomInset = padding.calculateBottomPadding(),
                            )
                        }

                        SearchPhase.Loading -> Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            DelayedLoadingIndicator()
                        }

                        is SearchPhase.Error -> StateMessage(
                            icon = AppIcons.ErrorOutline,
                            title = stringResource(R.string.search_error_title),
                            description = searchErrorMessage(phase.error),
                            action = {
                                AppPrimaryButton(
                                    text = stringResource(R.string.search_retry),
                                    onClick = retryWithListFocus,
                                    leadingIcon = AppIcons.Replay,
                                )
                            },
                            bottomInset = padding.calculateBottomPadding(),
                        )

                        is SearchPhase.Results -> if (phase.items.isEmpty()) {
                            EmptySearchResults(
                                query = normalizedQuery,
                                filter = uiState.filter,
                                favoritesOnly = uiState.favoritesOnly,
                                tags = uiState.tags,
                                selectedTagId = uiState.selectedTagId,
                                unfilteredCount = phase.unfilteredCount,
                                libraryEmpty = uiState.libraryEmpty,
                                hiddenCount = uiState.hiddenCount,
                                onBack = onBack,
                                onImportClick = onImportClick,
                                onOpenHidden = onOpenHidden,
                                onClearFilters = clearFiltersWithListFocus,
                                onClearQuery = clearQueryAndFocusInput,
                                bottomInset = padding.calculateBottomPadding(),
                            )
                        } else {
                            Column(modifier = Modifier.fillMaxSize()) {
                                Text(
                                    text = pluralStringResource(
                                        R.plurals.search_result_count_format,
                                        phase.items.size,
                                        phase.items.size,
                                    ),
                                    style = AppTextStyles.micro.tabular(),
                                    color = palette.textTertiary,
                                    modifier = Modifier
                                        .padding(
                                            start = AppSpacing.screenHorizontal,
                                            end = AppSpacing.screenHorizontal,
                                            top = Spacing.s4,
                                            bottom = Spacing.s4,
                                        )
                                        .semantics { liveRegion = LiveRegionMode.Polite },
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                ) {
                                    SearchResultList(
                                        items = phase.items,
                                        query = normalizedQuery,
                                        onPlayItem = onPlayItem,
                                        onToggleFavorite = onToggleFavorite,
                                        onHideItem = onHideItem,
                                        bottomInset = padding.calculateBottomPadding(),
                                        modifier = Modifier
                                            .onFocusChanged { listHasFocus = it.hasFocus }
                                            .initialFocusGroup(listFocusRequester),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun RecentSearches(
    history: List<String>,
    onSelect: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClear: () -> Unit,
    bottomInset: Dp = Spacing.none,
) {
    val palette = appDesignPalette
    val rowShape = RoundedCornerShape(AppRadii.small)
    val rowFocusIndication = rememberAppFocusIndicationForShape(
        shape = rowShape,
        drawPressOverlay = true,
    )
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .focusRestorer(),
        contentPadding = PaddingValues(
            start = AppSpacing.screenHorizontal,
            end = AppSpacing.screenHorizontal,
            top = Spacing.s8,
            bottom = AppSpacing.screenBottom + bottomInset,
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.s4),
    ) {
        item {
            SectionHeader(
                title = stringResource(R.string.search_recent_title),
                modifier = Modifier.padding(
                    start = Spacing.s8,
                    bottom = Spacing.s4,
                ),
            )
        }
        items(
            items = history,
            key = { it.lowercase(Locale.ROOT) },
            contentType = { "recent-search" },
        ) { query ->
            val rowInteractionSource = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = AppComponentTokens.TouchTarget)
                        .clip(rowShape)
                        .appHaptic(HapticTier.TAP)
                        .clickable(
                            interactionSource = rowInteractionSource,
                            indication = rowFocusIndication,
                            onClickLabel = stringResource(R.string.search_history_click_label),
                            role = Role.Button,
                        ) { onSelect(query) }
                        .padding(
                            start = Spacing.s8,
                            end = Spacing.s8,
                            top = Spacing.s8,
                            bottom = Spacing.s8,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = AppIcons.Search,
                        contentDescription = null,
                        tint = palette.textTertiary,
                        modifier = Modifier.size(AppIconSize.inline),
                    )
                    Spacer(Modifier.width(AppSpacing.controlGap))
                    Text(
                        text = query,
                        style = AppTextStyles.body,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.width(AppSpacing.controlGap))
                AppIconButton(
                    icon = AppIcons.DeleteOutline,
                    hint = stringResource(R.string.search_history_delete_format, query),
                    onClick = { onRemove(query) },
                    options = AppIconButtonOptions(
                        tint = palette.textTertiary,
                    ),
                )
            }
        }
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.s4),
                contentAlignment = Alignment.Center,
            ) {
                AppTextButton(
                    onClick = onClear,
                ) {
                    Text(text = stringResource(R.string.search_clear_history))
                }
            }
        }
    }
}

@Composable
private fun SearchInput(
    query: String,
    focusRequester: FocusRequester,
    onQueryChange: (String) -> Unit,
    onSearchAction: () -> Unit,
    onClearQuery: () -> Unit,
    modifier: Modifier = Modifier,
    televisionOrKeyboardInput: Boolean = false,
    onInputFocusChanged: (Boolean) -> Unit = {},
    onRequestFocus: () -> Unit = {},
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val inputAccessibilityLabel = stringResource(R.string.search_input_accessibility)
    AppSearchField(
        value = query,
        onValueChange = { newValue ->
            if (newValue.isEmpty() && query.isNotEmpty()) {
                onClearQuery()
            } else {
                onQueryChange(newValue)
            }
        },
        clearHint = stringResource(R.string.search_clear_query),
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = AppSpacing.screenHorizontal,
                end = AppSpacing.screenHorizontal,
                top = Spacing.s8,
                bottom = Spacing.s8,
            )
            .onPreviewKeyEvent { event ->
                if (event.key == Key.Enter) {
                    if (event.type == KeyEventType.KeyDown) {
                        onSearchAction()
                        if (!televisionOrKeyboardInput) keyboardController?.hide()
                    }
                    true
                } else {
                    false
                }
            }
            .onFocusChanged { onInputFocusChanged(it.hasFocus) }
            .semantics { contentDescription = inputAccessibilityLabel }
            .focusRequester(focusRequester),
        options = AppSearchFieldOptions(
            placeholder = stringResource(R.string.search_input_placeholder),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = {
                    onSearchAction()
                    keyboardController?.hide()
                    if (!televisionOrKeyboardInput) {
                        focusManager.clearFocus()
                    } else {
                        onRequestFocus()
                    }
                },
            ),
        ),
    )
}

@Composable
private fun EmptySearchResults(
    query: String,
    filter: MediaSearchFilter,
    favoritesOnly: Boolean,
    tags: List<TagSummary>,
    selectedTagId: Long?,
    unfilteredCount: Int,
    libraryEmpty: Boolean,
    hiddenCount: Int,
    onBack: () -> Unit,
    onImportClick: () -> Unit,
    onOpenHidden: () -> Unit,
    onClearFilters: () -> Unit,
    onClearQuery: () -> Unit,
    bottomInset: Dp = Spacing.none,
) {
    val clearAndFocus: () -> Unit = onClearQuery
    val filterLabel = mediaSearchFilterLabel(filter)
    val favoritesLabel = stringResource(R.string.search_filter_favorites)
    val wrappedFilterLabel = stringResource(R.string.search_active_filter_wrapped, filterLabel)
    val wrappedFavoritesLabel = stringResource(R.string.search_active_filter_wrapped, favoritesLabel)
    val tagName = selectedTagId?.let { id -> tags.firstOrNull { it.id == id }?.name }
    val tagFilterLabel = if (tagName != null) {
        stringResource(R.string.search_active_filter_tag_format, tagName)
    } else {
        null
    }
    val activeFilterLabels = buildList {
        if (filter != MediaSearchFilter.ALL && filter != MediaSearchFilter.FAVORITES) {
            add(wrappedFilterLabel)
        }
        if (favoritesOnly || filter == MediaSearchFilter.FAVORITES) {
            add(wrappedFavoritesLabel)
        }
        if (tagFilterLabel != null) add(tagFilterLabel)
    }
    if (libraryEmpty && hiddenCount > 0) {
        StateMessage(
            icon = AppIcons.VisibilityOff,
            title = stringResource(R.string.search_hidden_empty_title),
            description = pluralStringResource(
                R.plurals.search_hidden_empty_description,
                hiddenCount,
                hiddenCount,
            ),
            action = {
                AppPrimaryButton(
                    text = stringResource(R.string.search_hidden_empty_open_hidden),
                    onClick = onOpenHidden,
                )
            },
            bottomInset = bottomInset,
        )
    } else if (libraryEmpty) {
        StateMessage(
            icon = AppIcons.SearchOff,
            title = stringResource(R.string.search_empty_library_title),
            description = stringResource(R.string.search_empty_library_description),
            action = {
                AppPrimaryButton(
                    text = stringResource(R.string.search_empty_library_action),
                    onClick = onImportClick,
                )
            },
            bottomInset = bottomInset,
        )
    } else if (unfilteredCount > 0 && activeFilterLabels.isNotEmpty()) {
        StateMessage(
            icon = AppIcons.SearchOff,
            title = stringResource(R.string.search_no_results_filtered_title),
            description = pluralStringResource(
                R.plurals.search_no_results_filtered_description,
                unfilteredCount,
                query,
                unfilteredCount,
                activeFilterLabels.joinToString(stringResource(R.string.search_filter_list_separator)),
            ),
            action = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AppPrimaryButton(
                        text = stringResource(R.string.search_clear_filters),
                        onClick = onClearFilters,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(AppSpacing.controlGap))
                    AppSecondaryButton(
                        text = stringResource(R.string.search_clear_query),
                        onClick = clearAndFocus,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            bottomInset = bottomInset,
        )
    } else {
        StateMessage(
            icon = AppIcons.SearchOff,
            title = stringResource(R.string.search_no_results_title),
            description = stringResource(R.string.search_no_results_description, query),
            action = {
                AppPrimaryButton(
                    text = stringResource(R.string.search_clear_query),
                    onClick = clearAndFocus,
                    leadingIcon = AppIcons.Close,
                )
            },
            bottomInset = bottomInset,
        )
    }
}

/** 请求焦点后以 onFocusChanged 实际状态判定成功；失败重试一次，再失败 moveFocus(Next) 兜底。 */
private suspend fun FocusRequester.requestFocusVerified(
    focusManager: FocusManager,
    hasFocus: () -> Boolean,
): Boolean {
    withFrameNanos { }
    runCatching { requestFocus() }
    withFrameNanos { }
    if (hasFocus()) return true
    withFrameNanos { }
    runCatching { requestFocus() }
    withFrameNanos { }
    if (hasFocus()) return true
    return runCatching { focusManager.moveFocus(FocusDirection.Next) }.getOrDefault(false)
}

/** 仅首次进入或 key 变化时请求初始焦点；以 lastRequestedKey 记忆避免返回时重复抢占。 */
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
        val targetKey = key?.toString() ?: return@LaunchedEffect
        if (!currentEnabled || !isReady || targetKey == lastRequestedKey) return@LaunchedEffect
        val focused = requester.requestFocusVerified(focusManager, hasFocus)
        if (focused) lastRequestedKey = targetKey
    }
    return requester
}

@Composable
private fun searchErrorMessage(error: SearchError): String = when (error) {
    is SearchError.Failed -> stringResource(R.string.search_error_failed)
}

@Composable
private fun StateMessage(
    icon: ImageVector,
    title: String,
    description: String,
    action: (@Composable () -> Unit)? = null,
    bottomInset: Dp = Spacing.none,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = Spacing.s8, end = Spacing.s8, bottom = bottomInset),
        contentAlignment = Alignment.Center,
    ) {
        EmptyState(
            icon = icon,
            title = title,
            description = description,
            action = action,
        )
    }
}

@Composable
private fun SearchScreenPreview(
    uiState: SearchUiState,
    fontScale: Float = 1f,
) {
    OneFrameTheme(appearance = AppAppearance(), fontScale = fontScale) {
        SearchScreen(
            uiState = uiState,
            onBack = {},
            onImportClick = {},
            onOpenHidden = {},
            onQueryChange = {},
            onSearchAction = {},
            onClearQuery = {},
            onFilterSelect = {},
            onToggleFavoritesOnly = {},
            onTagFilterChange = {},
            onSortFieldChange = {},
            onSortDirectionChange = {},
            onClearFilters = {},
            onRetry = {},
            onPlayItem = {},
            onHistorySelect = {},
            onRemoveHistoryItem = {},
            onClearHistory = {},
            onToggleFavorite = {},
            onHideItem = {},
            onUndoRemoveHistory = {},
            onUndoClearHistory = {},
            onMessageShown = {},
        )
    }
}

private fun previewSearchItem(
    id: Long,
    title: String,
    mediaType: MediaType,
    isFavorite: Boolean = false,
): MediaItemEntity = MediaItemEntity(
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
    lastPlayedAt = 1_700_000_500_000L,
    isFavorite = isFavorite,
)

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun SearchScreenRecentPreview() {
    SearchScreenPreview(
        SearchUiState(
            query = "",
            phase = SearchPhase.Idle,
            history = listOf("纪录片", "演唱会"),
            tags = listOf(TagSummary(id = 1L, name = "纪录片", mediaCount = 12)),
        ),
    )
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun SearchScreenLoadingPreview() {
    SearchScreenPreview(
        SearchUiState(
            query = "设计",
            phase = SearchPhase.Loading,
            tags = listOf(TagSummary(id = 1L, name = "纪录片", mediaCount = 12)),
        ),
    )
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun SearchScreenResultsPreview() {
    SearchScreenPreview(
        SearchUiState(
            query = "设计",
            phase = SearchPhase.Results(
                items = listOf(
                    SearchResultItem(
                        item = previewSearchItem(1L, "设计模式第一集", MediaType.VIDEO, isFavorite = true),
                        locationLabel = "电影收藏 / 第 1 季",
                        tags = listOf(TagSummary(id = 1L, name = "纪录片", mediaCount = 12)),
                    ),
                    SearchResultItem(
                        item = previewSearchItem(2L, "设计原声带", MediaType.AUDIO),
                        locationLabel = "音乐现场",
                    ),
                ),
                unfilteredCount = 2,
            ),
            tags = listOf(TagSummary(id = 1L, name = "纪录片", mediaCount = 12)),
        ),
    )
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720, fontScale = 1.4f)
@Composable
private fun SearchScreenErrorPreview() {
    SearchScreenPreview(
        uiState = SearchUiState(
            query = "设计",
            phase = SearchPhase.Error(SearchError.Failed(null)),
        ),
        fontScale = 1.4f,
    )
}
