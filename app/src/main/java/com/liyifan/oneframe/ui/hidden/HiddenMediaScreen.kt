/*
[INPUT]: 依赖 Compose Material3（Scaffold、MaterialTheme、Text、Icon）、foundation LazyColumn/布局/键盘动作与选项、ui.focus（FocusRequester、focusRequester、focusRestorer、onFocusChanged）、lifecycle-runtime-compose（collectAsStateWithLifecycle、viewModel）、ui.platform（LocalContext、LocalDensity、LocalFocusManager、LocalSoftwareKeyboardController、LocalLayoutDirection）、ui.semantics（LiveRegionMode、liveRegion）、ui.res.stringResource/pluralStringResource、R.plurals.hidden_search_result_count_format、R.string.hidden_* 与 home_cancel 资源；依赖同包 HiddenMediaViewModel/HiddenMediaUiState/HiddenMediaMessage（含 toUiMessage）；依赖 ui.notice（AppNotice、AppNoticeAction、AppNoticeTone、LocalAppNoticeController）、ui.settings.LocalMediaRepository、ui.components（AlertDialogInitialFocus、AppAlertDialog、AppTopBar、AppTextButton、AppFocusIconButton、AppOutlinedTextField、DelayedLoadingIndicator、EmptyState、MediaListRow、MediaRowStackPolicy、resolveText、initialFocusGroup、AppPrimaryButton、shouldStartInitialScreenFocus、requestFocusBestEffort、moveFocusOrClear、releaseFocusOnBack）、ui.theme（含 tabular、appDesignPalette）、domain（ScreenLayoutPolicy）
[OUTPUT]: 导出 HiddenMediaRoute、internal HiddenMediaScreen（内部 HiddenMediaRow 经共享 MediaListRow 渲染，尾部为取消隐藏按钮）与 internal 纯函数 filterHiddenMediaItems（按标题/相对路径过滤隐藏媒体）、hiddenMediaNoticeTone（失败与部分失败消息取 DANGER）与 hiddenMediaNotice（消息映射为带唯一 id、语气与可选「撤销」动作的 AppNotice）
[POS]: ui/hidden 的唯一页面。错误态与空态全屏容器可垂直滚动并把 Scaffold safeDrawing 内边距（顶部、起止横向与底部/IME）放进滚动内容内边距，加载态居中保留 Scaffold 内边距，底部留白单次叠加（不叠加 imePadding）。HiddenMediaRoute 用 HiddenMediaViewModel 持有加载/取消隐藏/全部恢复与错误处理，经 toUiMessage 解析文案后以 collectLatest 将每条消息映射为带唯一序号 id 的 AppNotice 投递 LocalAppNoticeController（可撤销消息附「撤销」动作调用 undoUnhide，失败与部分失败消息使用 DANGER 语气），页面不自建 Snackbar 宿主；HiddenMediaViewModel 支持撤销重新隐藏；空态说明为纯来源说明（列出隐藏来源文件夹、搜索、播放历史、收藏，不指引不存在或不可用的恢复操作），HiddenMediaScreen 按加载/错误/空态/列表渲染，各空态/错误态唯一主救援操作统一使用 AppPrimaryButton（重试、返回上一页、清除搜索），非空列表顶部固定 HiddenMediaSearchField（复用 AppOutlinedTextField 样式、清除按钮 48dp、IME 搜索动作、TV/键盘 Back 释放焦点、清除/TV 键盘提交回焦经 requestFocusBestEffort + moveFocusOrClear 兜底），按标题或相对路径大小写不敏感过滤，查询非空白时在结果列表上方显示复数结果数文本（labelSmall tabular，polite liveRegion）与筛选空态（EmptyState 播报与清除搜索动作，可滚动适配 200% 字号/窄屏，清除后 TV/键盘回焦搜索框），搜索词经 rememberSaveable 保留且 LazyListState 提升保持筛选前后内容态；错误态提供重试，取消隐藏按钮在操作中禁用，紧凑标志由页面容器经 MediaRowStackPolicy 计算传入，行经共享 MediaListRow 渲染无描边缩略图、标题、相对路径副标题与尾部取消隐藏按钮（紧凑时按钮移至正文下方），宽屏列表按 ScreenLayoutPolicy.contentMaxWidthDp 限宽居中，全部恢复确认弹窗可见性经 rememberSaveable 保留、使用 AppAlertDialog 默认外观（radiusCard、surface、标题 textPrimary、正文 textSecondary，按钮用 appDesignPalette 语义色）、标题带 heading 语义、初始焦点在取消并归还顶栏入口焦点；页面以 paneTitle 标注、列表挂 focusRestorer 与 contentType，列表 contentPadding 叠加起止横向安全区与底部安全区并与搜索无结果空态容器共同使内容可滚到系统栏后；由 AppNavHost 的 hidden 路由挂载，从设置页「隐藏的媒体」入口进入；空态提供通用返回上一页操作（回调实际返回上一页，文案与导航一致）；错误态 EmptyState 使用默认中性图标样式；TV/键盘输入下首次进入空态聚焦返回操作、列表聚焦首个取消隐藏按钮或搜索无结果时的清除按钮，首焦 LaunchedEffect 仅以 isReady/key 为键并经 rememberUpdatedState 读取输入模式、以 onFocusChanged 实际焦点状态判定并仅成功才记录 lastRequestedKey 使失败后同 key 可补焦，LifecycleResume 以状态 key 注册并经 rememberUpdatedState 读取输入模式，返回页面保留焦点记忆且页面无焦点时回落请求初始焦点；数量文案使用复数资源。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.hidden

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.progressFraction
import com.liyifan.oneframe.domain.AppThemeId
import com.liyifan.oneframe.domain.ScreenLayoutPolicy
import com.liyifan.oneframe.ui.components.AlertDialogInitialFocus
import com.liyifan.oneframe.ui.components.AppAlertDialog
import com.liyifan.oneframe.ui.components.AppFocusIconButton
import com.liyifan.oneframe.ui.components.AppOutlinedTextField
import com.liyifan.oneframe.ui.components.AppPrimaryButton
import com.liyifan.oneframe.ui.components.AppTextButton
import com.liyifan.oneframe.ui.components.AppTopBar
import com.liyifan.oneframe.ui.components.DelayedLoadingIndicator
import com.liyifan.oneframe.ui.components.EmptyState
import com.liyifan.oneframe.ui.components.MediaListRow
import com.liyifan.oneframe.ui.components.MediaRowStackPolicy
import com.liyifan.oneframe.ui.components.initialFocusGroup
import com.liyifan.oneframe.ui.components.moveFocusOrClear
import com.liyifan.oneframe.ui.components.releaseFocusOnBack
import com.liyifan.oneframe.ui.components.rememberTelevisionOrKeyboardInput
import com.liyifan.oneframe.ui.components.requestFocusBestEffort
import com.liyifan.oneframe.ui.components.requestFocusVerified
import com.liyifan.oneframe.ui.components.resolveText
import com.liyifan.oneframe.ui.components.shouldStartInitialScreenFocus
import com.liyifan.oneframe.ui.notice.AppNotice
import com.liyifan.oneframe.ui.notice.AppNoticeAction
import com.liyifan.oneframe.ui.notice.AppNoticeTone
import com.liyifan.oneframe.ui.notice.LocalAppNoticeController
import com.liyifan.oneframe.ui.settings.LocalMediaRepository
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppSize
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appColors
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.tabular
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/** 按标题或相对路径过滤隐藏媒体；空白查询返回原列表，匹配忽略大小写与首尾空白。 */
internal fun filterHiddenMediaItems(
    items: List<MediaItemEntity>,
    query: String,
): List<MediaItemEntity> {
    val normalized = query.trim().lowercase(Locale.ROOT)
    if (normalized.isEmpty()) return items
    return items.filter { item ->
        item.title.lowercase(Locale.ROOT).contains(normalized) ||
            item.relativePath.lowercase(Locale.ROOT).contains(normalized)
    }
}

/** 进程内递增的隐藏媒体提示序号：跨页面重进仍保持唯一，避免同 id 被全局队列去重吞掉。 */
private val hiddenNoticeSequence = AtomicLong(0L)

/** 失败与部分失败消息使用危险语气，其余使用中性语气。 */
internal fun hiddenMediaNoticeTone(message: HiddenMediaMessage): AppNoticeTone {
    val resId = message.resId
    val isFailure = resId == R.string.hidden_unhide_failed || resId == R.string.hidden_unhide_all_failed
    val isPartialFailure = resId == R.string.hidden_undo_failed ||
        resId == R.plurals.hidden_unhide_all_partial_format
    return if (isFailure || isPartialFailure) AppNoticeTone.DANGER else AppNoticeTone.NEUTRAL
}

/** 把隐藏媒体一次性消息映射为全局提示：唯一 id、失败语气与可撤销消息的「撤销」动作。 */
internal fun hiddenMediaNotice(
    message: HiddenMediaMessage,
    id: String,
    text: String,
    undoLabel: String,
    onUndo: () -> Unit,
): AppNotice = AppNotice.plain(
    id = id,
    text = text,
    tone = hiddenMediaNoticeTone(message),
    action = if (message.undoable) AppNoticeAction(label = undoLabel, onAction = onUndo) else null,
)

@Composable
fun HiddenMediaRoute(onBack: () -> Unit) {
    val repository = LocalMediaRepository.current
    val viewModel: HiddenMediaViewModel = viewModel(
        factory = HiddenMediaViewModel.factory(repository),
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val noticeController = LocalAppNoticeController.current
    val context = LocalContext.current
    var showUnhideAllConfirm by rememberSaveable { mutableStateOf(false) }
    val unhideAllTriggerRequester = remember { FocusRequester() }

    val undoLabel = stringResource(R.string.hidden_undo)
    LaunchedEffect(viewModel, context, noticeController) {
        viewModel.messages.collectLatest { message ->
            val mappedMessage = message.toUiMessage()
            val text = mappedMessage.resolveText(context)
            noticeController.post(
                hiddenMediaNotice(
                    message = message,
                    id = "hidden-message-${hiddenNoticeSequence.incrementAndGet()}",
                    text = text,
                    undoLabel = undoLabel,
                    onUndo = { viewModel.undoUnhide() },
                ),
            )
        }
    }

    val errorMessage = when (uiState.error) {
        HiddenMediaError.LOAD_FAILED -> stringResource(R.string.hidden_load_failed)
        null -> null
    }
    HiddenMediaScreen(
        items = uiState.items,
        isLoading = uiState.isLoading,
        errorMessage = errorMessage,
        operationBusy = uiState.operationBusy,
        onBack = onBack,
        onRetry = viewModel::retryLoad,
        onUnhide = viewModel::unhide,
        onUnhideAll = {
            if (uiState.items.isNotEmpty() && !uiState.operationBusy) {
                showUnhideAllConfirm = true
            }
        },
        unhideAllFocusRequester = unhideAllTriggerRequester,
    )
    if (showUnhideAllConfirm) {
        val ids = uiState.items.map { it.id }
        AppAlertDialog(
            onDismissRequest = { showUnhideAllConfirm = false },
            initialFocus = AlertDialogInitialFocus.DISMISS,
            returnFocusRequester = unhideAllTriggerRequester,
            title = {
                Text(
                    text = stringResource(R.string.hidden_unhide_all_confirm_title),
                    modifier = Modifier.semantics { heading() },
                )
            },
            text = {
                Text(
                    text = pluralStringResource(
                        R.plurals.hidden_unhide_all_confirm_message,
                        ids.size,
                        ids.size,
                    ),
                )
            },
            confirmButton = {
                AppTextButton(
                    onClick = {
                        showUnhideAllConfirm = false
                        viewModel.unhideAll()
                    },
                    modifier = Modifier.heightIn(min = AppSize.TouchTarget),
                ) {
                    Text(
                        text = stringResource(R.string.hidden_unhide_all_confirm),
                        style = MaterialTheme.typography.labelLarge,
                        color = appDesignPalette.accent,
                    )
                }
            },
            dismissButton = {
                AppTextButton(
                    onClick = { showUnhideAllConfirm = false },
                    modifier = Modifier.heightIn(min = AppSize.TouchTarget),
                ) {
                    Text(
                        text = stringResource(R.string.home_cancel),
                        style = MaterialTheme.typography.labelLarge,
                        color = appDesignPalette.textSecondary,
                    )
                }
            },
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun HiddenMediaScreen(
    items: List<MediaItemEntity>,
    onBack: () -> Unit,
    onUnhide: (MediaItemEntity) -> Unit,
    onUnhideAll: () -> Unit = {},
    isLoading: Boolean = false,
    errorMessage: String? = null,
    onRetry: () -> Unit = {},
    operationBusy: Boolean = false,
    unhideAllFocusRequester: FocusRequester? = null,
) {
    val initialFocusKey = when {
        isLoading -> "loading"
        errorMessage != null -> "error"
        items.isEmpty() -> "empty"
        else -> "list"
    }
    var rootHasFocus by remember { mutableStateOf(false) }
    val initialFocusRequester = rememberFirstEntryFocusRequester(
        isReady = !isLoading,
        key = initialFocusKey,
        hasFocus = { rootHasFocus },
    )
    val currentRootHasFocus by rememberUpdatedState(rootHasFocus)
    val currentInitialFocusRequester by rememberUpdatedState(initialFocusRequester)
    val currentIsLoading by rememberUpdatedState(isLoading)
    val resumeFocusScope = rememberCoroutineScope()
    val televisionOrKeyboardInput = rememberTelevisionOrKeyboardInput()
    val currentTelevisionOrKeyboardInput by rememberUpdatedState(televisionOrKeyboardInput)
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val filteredItems = remember(items, searchQuery) {
        filterHiddenMediaItems(items, searchQuery)
    }
    val searchFocusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val searchFocusScope = rememberCoroutineScope()
    val requestSearchFocus: () -> Unit = {
        searchFocusScope.launch {
            if (!searchFocusRequester.requestFocusBestEffort()) {
                focusManager.moveFocusOrClear()
            }
        }
    }
    val clearSearchFromEmptyState: () -> Unit = {
        searchQuery = ""
        if (televisionOrKeyboardInput) {
            requestSearchFocus()
        } else {
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }
    LifecycleResumeEffect(initialFocusKey) {
        if (currentTelevisionOrKeyboardInput && !currentIsLoading && !currentRootHasFocus) {
            resumeFocusScope.launch {
                withFrameNanos { }
                if (!currentRootHasFocus) {
                    currentInitialFocusRequester.requestFocusVerified(
                        focusManager = focusManager,
                        hasFocus = { rootHasFocus },
                        tag = "HiddenMediaScreen",
                    )
                }
            }
        }
        onPauseOrDispose { }
    }
    val pageTitle = stringResource(R.string.hidden_title)
    Scaffold(
        modifier = Modifier
            .semantics { paneTitle = pageTitle }
            .onFocusChanged { rootHasFocus = it.hasFocus },
        containerColor = appColors.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            AppTopBar(
                title = pageTitle,
                onBack = onBack,

                actions = {
                    if (items.isNotEmpty()) {
                        AppTextButton(
                            onClick = onUnhideAll,
                            enabled = !operationBusy,
                            modifier = Modifier
                                .heightIn(min = AppSize.TouchTarget)
                                .then(
                                    if (unhideAllFocusRequester != null) {
                                        Modifier.focusRequester(unhideAllFocusRequester)
                                    } else {
                                        Modifier
                                    },
                                ),
                        ) {
                            Text(
                                text = stringResource(R.string.hidden_unhide_all),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (operationBusy) appColors.textTertiary else appColors.accent,
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        val layoutDirection = LocalLayoutDirection.current
        val safeStart = padding.calculateStartPadding(layoutDirection)
        val safeEnd = padding.calculateEndPadding(layoutDirection)
        when {
            isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center,
                ) {
                    DelayedLoadingIndicator()
                }
            }

            errorMessage != null -> {
                Box(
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
                        title = stringResource(R.string.hidden_load_failed_title),
                        description = errorMessage.orEmpty(),
                        action = {
                            AppPrimaryButton(
                                text = stringResource(R.string.hidden_retry),
                                onClick = onRetry,
                                modifier = Modifier.focusRequester(initialFocusRequester),
                            )
                        },
                    )
                }
            }

            items.isEmpty() -> {
                Box(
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
                        icon = AppIcons.VisibilityOff,
                        title = stringResource(R.string.hidden_empty_title),
                        description = stringResource(R.string.hidden_empty_description),
                        action = {
                            AppPrimaryButton(
                                text = stringResource(R.string.hidden_back),
                                onClick = onBack,
                                modifier = Modifier.focusRequester(initialFocusRequester),
                            )
                        },
                    )
                }
            }

            else -> {
                BoxWithConstraints(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    val maxContentWidth = ScreenLayoutPolicy.contentMaxWidthDp(maxWidth.value)
                    val contentWidthDp = if (maxContentWidth != null) {
                        minOf(maxWidth.value, maxContentWidth.toFloat())
                    } else {
                        maxWidth.value
                    }
                    val availableRowWidthDp = (
                        contentWidthDp -
                            safeStart.value -
                            safeEnd.value -
                            AppSpacing.screenHorizontal.value * 2f
                        ).coerceAtLeast(0f)
                    val stackActions = MediaRowStackPolicy.shouldStackActions(
                        availableWidthDp = availableRowWidthDp,
                        fontScale = LocalDensity.current.fontScale,
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .then(
                                if (maxContentWidth != null) {
                                    Modifier.widthIn(max = maxContentWidth.dp)
                                } else {
                                    Modifier.fillMaxSize()
                                },
                            )
                            .padding(top = padding.calculateTopPadding()),
                    ) {
                        HiddenMediaSearchField(
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            focusRequester = searchFocusRequester,
                            modifier = Modifier.padding(
                                start = safeStart + AppSpacing.screenHorizontal,
                                end = safeEnd + AppSpacing.screenHorizontal,
                                top = AppSpacing.screenTop,
                                bottom = Spacing.s8,
                            ),
                        )
                        if (filteredItems.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .verticalScroll(rememberScrollState())
                                    .padding(
                                        start = safeStart + AppSpacing.screenHorizontal,
                                        end = safeEnd + AppSpacing.screenHorizontal,
                                        bottom = AppSpacing.screenBottom + padding.calculateBottomPadding(),
                                    )
                                    .then(
                                        if (initialFocusKey == "list") {
                                            Modifier.initialFocusGroup(initialFocusRequester)
                                        } else {
                                            Modifier
                                        },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                EmptyState(
                                    icon = AppIcons.SearchOff,
                                    title = stringResource(R.string.hidden_search_empty_title),
                                    description = stringResource(
                                        R.string.hidden_search_empty_description_format,
                                        searchQuery.trim(),
                                    ),
                                    action = {
                                        AppPrimaryButton(
                                            text = stringResource(R.string.hidden_clear_search),
                                            onClick = clearSearchFromEmptyState,
                                        )
                                    },
                                )
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                            ) {
                                if (searchQuery.isNotBlank()) {
                                    Text(
                                        text = pluralStringResource(
                                            R.plurals.hidden_search_result_count_format,
                                            filteredItems.size,
                                            filteredItems.size,
                                        ),
                                        style = MaterialTheme.typography.labelSmall.tabular(),
                                        color = appColors.textTertiary,
                                        modifier = Modifier
                                            .padding(
                                                start = safeStart + AppSpacing.screenHorizontal,
                                                end = safeEnd + AppSpacing.screenHorizontal,
                                                bottom = Spacing.s4,
                                            )
                                            .semantics { liveRegion = LiveRegionMode.Polite },
                                    )
                                }
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .focusRestorer()
                                        .then(
                                            if (initialFocusKey == "list") {
                                                Modifier.initialFocusGroup(initialFocusRequester)
                                            } else {
                                                Modifier
                                            },
                                        ),
                                    contentPadding = PaddingValues(
                                        start = safeStart + AppSpacing.screenHorizontal,
                                        end = safeEnd + AppSpacing.screenHorizontal,
                                        top = Spacing.s8,
                                        bottom = AppSpacing.screenBottom + padding.calculateBottomPadding(),
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(Spacing.s4),
                                ) {
                                    items(
                                        items = filteredItems,
                                        key = { it.id },
                                        contentType = { "hidden-row" },
                                    ) { item ->
                                        HiddenMediaRow(
                                            item = item,
                                            enabled = !operationBusy,
                                            onUnhide = { onUnhide(item) },
                                            stackActions = stackActions,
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
}

/** 状态 key 变化时重新请求焦点；仅请求成功才记录 key，失败经 moveFocus(Next) 兜底，返回页面保留焦点记忆。 */
@Composable
private fun rememberFirstEntryFocusRequester(
    isReady: Boolean,
    key: String? = null,
    hasFocus: () -> Boolean,
): FocusRequester {
    val enabled = rememberTelevisionOrKeyboardInput()
    val currentEnabled by rememberUpdatedState(enabled)
    val focusManager = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    var lastRequestedKey by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(isReady, key) {
        val targetKey = key ?: return@LaunchedEffect
        if (!shouldStartInitialScreenFocus(isReady, currentEnabled, lastRequestedKey, targetKey)) {
            return@LaunchedEffect
        }
        val focused = requester.requestFocusVerified(
            focusManager = focusManager,
            hasFocus = hasFocus,
            tag = "HiddenMediaScreen",
        )
        if (focused) lastRequestedKey = targetKey
    }
    return requester
}

@Composable
private fun HiddenMediaSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val televisionOrKeyboardInput = rememberTelevisionOrKeyboardInput()
    val focusScope = rememberCoroutineScope()
    val requestInputFocus: () -> Unit = {
        focusScope.launch {
            if (!focusRequester.requestFocusBestEffort()) {
                focusManager.moveFocusOrClear()
            }
        }
    }
    AppOutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier
            .fillMaxWidth()
            .releaseFocusOnBack(
                enabled = televisionOrKeyboardInput,
                focusManager = focusManager,
                keyboardController = keyboardController,
            )
            .focusRequester(focusRequester),
        label = stringResource(R.string.hidden_search_label),
        placeholder = stringResource(R.string.hidden_search_placeholder),
        leadingIcon = AppIcons.Search,
        trailingIcon = {
            if (query.isNotEmpty()) {
                AppFocusIconButton(
                    onClick = {
                        onQueryChange("")
                        requestInputFocus()
                        if (!televisionOrKeyboardInput) keyboardController?.show()
                    },
                    tooltip = stringResource(R.string.hidden_search_clear),
                ) {
                    Icon(
                        imageVector = AppIcons.Close,
                        contentDescription = stringResource(R.string.hidden_search_clear),
                        tint = appColors.textSecondary,
                        modifier = Modifier.size(AppIconSize.s20),
                    )
                }
            }
        },
        singleLine = true,
        shape = MaterialTheme.shapes.small,
        textStyle = MaterialTheme.typography.bodyMedium,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(
            onSearch = {
                keyboardController?.hide()
                if (!televisionOrKeyboardInput) {
                    focusManager.clearFocus()
                } else {
                    requestInputFocus()
                }
            },
        ),
    )
}

@Composable
private fun HiddenMediaRow(
    item: MediaItemEntity,
    enabled: Boolean,
    onUnhide: () -> Unit,
    stackActions: Boolean,
) {
    val unhideDescription = stringResource(R.string.hidden_unhide_content_description, item.title)
    val durationMs = item.durationMs
    val progress = item.progressFraction()
    MediaListRow(
        title = item.title,
        uri = item.uri,
        mediaType = item.mediaType,
        durationMs = durationMs,
        progressFraction = progress,
        stackActions = stackActions,
        subtitle = {
            Text(
                text = item.relativePath,
                style = MaterialTheme.typography.bodySmall,
                color = appColors.textTertiary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailing = {
            HiddenMediaUnhideButton(
                enabled = enabled,
                description = unhideDescription,
                onUnhide = onUnhide,
            )
        },
    )
}

@Composable
private fun HiddenMediaUnhideButton(
    enabled: Boolean,
    description: String,
    onUnhide: () -> Unit,
) {
    AppTextButton(
        onClick = onUnhide,
        enabled = enabled,
        modifier = Modifier
            .heightIn(min = AppSize.TouchTarget)
            .semantics { contentDescription = description },
    ) {
        Text(
            text = stringResource(R.string.hidden_unhide),
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) appColors.accent else appColors.textTertiary,
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun HiddenMediaScreenEmptyPreview() {
    OneFrameTheme(themeId = AppThemeId.ZINC_LIGHT) {
        HiddenMediaScreen(
            items = emptyList(),
            onBack = {},
            onUnhide = {},
        )
    }
}
