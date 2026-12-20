/*
[INPUT]: 依赖 Compose foundation（selectable、selectableGroup、verticalScroll、rememberScrollState、BoxWithConstraints、布局 WindowInsets/safeDrawing/consumeWindowInsets、LazyColumn、KeyboardActions/KeyboardOptions）、Material3（Icon、MaterialTheme、RadioButton、Scaffold、SnackbarHost、SnackbarHostState、SnackbarDuration、SnackbarResult、Text）、ui.focus（FocusManager、FocusRequester、focusRestorer、focusRequester、onFocusChanged）、runtime（SideEffect、LaunchedEffect、rememberUpdatedState 等）、ui.components（AppAlertDialog、AlertDialogInitialFocus、AppOutlinedTextField、AppTextButton）、LocalLayoutDirection 与 PaddingValues 起止内边距扩展、imePadding、图标（Merge、Sell）、semantics（liveRegion、Role、paneTitle、semantics）、ui.theme.appRadioButtonColors、lifecycle-runtime-compose、ui.res.stringResource 与 R.string 的 tags_* 字符串资源；依赖同包 TagsViewModel、TagsUiState、TagsError、TagsMessage、tagsErrorMessage、tagsMessageText、TagRow、TagsSearchField、TagsSearchEmptyState；依赖 ui.components（AppTopBar、AppPrimaryButton、EmptyState、rememberInitialScreenFocusRequester、initialFocusGroup）、ui.theme、domain（ScreenLayoutPolicy、TagPolicy、TagSummary）；焦点控件复用 ui.components 的 AppTextButton
[OUTPUT]: 导出 TagsRoute 可组合函数（弹窗关闭焦点归还优先实际触发 requester，旋转后回退页面持久锚点）；文件内私有 TagsScreen、DialogFocusManagerHolder、EditTagDialog、MergeTagDialog 与 DeleteTagDialog
[POS]: ui/tags 的标签管理页入口与界面。TagsRoute 收集 TagsUiState、忙碌态与 TagsMessage 并先复制消费消息再在独立作用域展示 Snackbar（合并与删除成功均带「撤销」操作，按消息 mergeId/deleteId 定向调用 undoMerge/undoDelete）；TagsScreen 以 WindowInsets.safeDrawing 消费系统栏与 IME 内边距并按 ScreenLayoutPolicy 宽屏限宽居中，组装顶栏（副标题复数标签数）、加载/错误重试/空态/列表状态机、新建输入（AppOutlinedTextField、持久 label、IME 完成键提交、实时校验与字数计数、errorMessage 显式传入创建错误作为唯一错误槽并在错误态附加 mergeDescendants polite liveRegion、写库失败时聚焦输入框，创建成功焦点回到输入框）与同 Row 顶对齐、沿用组件默认 48dp 最小高度的新建按钮、标签搜索框与复数命中数（等宽数字）、Loading（DelayedLoadingIndicator）/Error（EmptyState 重试，默认中性图标样式）/空态（首次进入仍优先聚焦新建输入框而非禁用创建按钮）或无匹配空态（liveRegion）或标签列表；首焦经共享 requestFocusVerified 判定成功后才写入 lastRequestedKey，失败后同 key 可重试补焦；Scaffold 设置页面 paneTitle；重命名/合并/删除弹窗目标按标签 id 经 rememberSaveable 保存，旋转后临时触发 FocusRequester 丢失时统一回退到页面初始焦点持久锚点，重命名弹窗统一 AppOutlinedTextField（滚动 + imePadding）在 AppAlertDialog 的 text 内容 lambda 内读取弹窗窗口 LocalFocusManager 并经 DialogFocusManagerHolder + SideEffect 透传给异步失败回调回焦输入框，首焦点经 requestFocusVerified 以实际焦点状态判定、失败经 errorMessage 关联并在错误态附加 mergeDescendants polite liveRegion、输入经 rememberSaveable 保留；合并弹窗正文限高可垂直滚动并 imePadding 避让键盘，列出目标标签单选列表（AppOutlinedTextField 搜索过滤）并说明合并行为，合并成功 Snackbar 提供「撤销」并按消息 mergeId 定向调用 undoMerge(mergeId) 恢复来源标签与关联；删除确认弹窗使用复数资源展示受影响媒体数，确认后 Snackbar 提供「撤销」并按 deleteId 调用 undoDelete(deleteId) 恢复同名标签与媒体关联；删除弹窗默认聚焦取消；TV/键盘输入下首焦 LaunchedEffect 仅以 isReady/key 为键并经 rememberUpdatedState 读取输入模式，首次进入聚焦新建输入框并接入 onFocusChanged 实际焦点状态判定与 moveFocus 兜底，LifecycleResume 以状态 key 注册并经 rememberUpdatedState 读取输入模式，搜索清除/提交后焦点保留在搜索输入框；弹窗标题带 heading 且不重复 liveRegion；全部 Compose 文案经中英字符串资源渲染；文件尾经 TagsScreenPreview 无状态回调接缝组合真实 TagsScreen，附加载/错误/空/正常 4 个页面级 @Preview。 页面级预览经 OneFrameTheme(appearance = AppAppearance()) 组合主题。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.tags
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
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
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.ScreenLayoutPolicy
import com.liyifan.oneframe.domain.TagPolicy
import com.liyifan.oneframe.domain.TagSummary
import com.liyifan.oneframe.ui.components.AlertDialogInitialFocus
import com.liyifan.oneframe.ui.components.AppAlertDialog
import com.liyifan.oneframe.ui.components.AppMessageSeverity
import com.liyifan.oneframe.ui.components.AppOutlinedTextField
import com.liyifan.oneframe.ui.components.AppPrimaryButton
import com.liyifan.oneframe.ui.components.AppSnackbarHost
import com.liyifan.oneframe.ui.components.AppStatusMessage
import com.liyifan.oneframe.ui.components.AppTextButton
import com.liyifan.oneframe.ui.components.AppTopBar
import com.liyifan.oneframe.ui.components.DelayedLoadingIndicator
import com.liyifan.oneframe.ui.components.EmptyState
import com.liyifan.oneframe.ui.components.initialFocusGroup
import com.liyifan.oneframe.ui.components.rememberTelevisionOrKeyboardInput
import com.liyifan.oneframe.ui.components.requestFocusVerified
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppLayout
import com.liyifan.oneframe.ui.theme.AppSize
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appColors
import com.liyifan.oneframe.ui.theme.appRadioButtonColors
import com.liyifan.oneframe.ui.theme.tabular
import kotlinx.coroutines.launch

@Composable
fun TagsRoute(
    viewModel: TagsViewModel,
    onBack: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val messageText = when (val current = message) {
        null -> null
        else -> tagsMessageText(current)
    }
    val undoLabel = stringResource(R.string.tags_undo)
    val snackbarScope = rememberCoroutineScope()
    LaunchedEffect(message) {
        val current = message ?: return@LaunchedEffect
        val text = messageText ?: return@LaunchedEffect
        viewModel.consumeMessage()
        snackbarScope.launch {
            val isUndoable = current is TagsMessage.Merged || current is TagsMessage.Deleted
            val undoRequested = if (isUndoable) {
                val result = snackbarHostState.showSnackbar(
                    message = text,
                    actionLabel = undoLabel,
                    duration = SnackbarDuration.Long,
                )
                result == SnackbarResult.ActionPerformed
            } else {
                snackbarHostState.showSnackbar(text)
                false
            }
            if (undoRequested) {
                when (current) {
                    is TagsMessage.Merged -> viewModel.undoMerge(current.mergeId)
                    is TagsMessage.Deleted -> viewModel.undoDelete(current.deleteId)
                    else -> Unit
                }
            }
        }
    }

    TagsScreen(
        tags = uiState.tags,
        visibleTags = uiState.visibleTags,
        searchQuery = uiState.searchQuery,
        isSearchActive = uiState.isSearchActive,
        loadStatus = uiState.loadStatus,
        busy = busy,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onRetryLoad = viewModel::retryLoad,
        onSearchQueryChange = viewModel::setSearchQuery,
        onClearSearch = viewModel::clearSearch,
        onCreateTag = viewModel::createTag,
        onRenameTag = viewModel::renameTag,
        onDeleteTag = viewModel::deleteTag,
        onMergeTags = viewModel::mergeTags,
    )
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun TagsScreen(
    tags: List<TagSummary>,
    visibleTags: List<TagSummary>,
    searchQuery: String,
    isSearchActive: Boolean,
    loadStatus: TagsLoadStatus,
    busy: Boolean,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onRetryLoad: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onCreateTag: (String, (TagsError?) -> Unit) -> Unit,
    onRenameTag: (Long, String, (TagsError?) -> Unit) -> Unit,
    onDeleteTag: (Long) -> Unit,
    onMergeTags: (Long, Long, String, (TagsError?) -> Unit) -> Unit,
) {
    var newTagName by rememberSaveable { mutableStateOf("") }
    var createError by rememberSaveable { mutableStateOf<TagsError?>(null) }
    var editingTagId by rememberSaveable { mutableStateOf<Long?>(null) }
    var mergingTagId by rememberSaveable { mutableStateOf<Long?>(null) }
    var deletingTagId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editingTriggerRequester by remember { mutableStateOf<FocusRequester?>(null) }
    var deletingTriggerRequester by remember { mutableStateOf<FocusRequester?>(null) }
    var clearSearchFocusPending by remember { mutableStateOf(false) }
    val initialFocusKey = when {
        loadStatus == TagsLoadStatus.LOADING -> null
        loadStatus == TagsLoadStatus.ERROR -> "error"
        tags.isEmpty() -> "empty"
        else -> "list"
    }
    var rootHasFocus by remember { mutableStateOf(false) }
    val initialFocusRequester = rememberFirstEntryFocusRequester(
        isReady = loadStatus != TagsLoadStatus.LOADING,
        key = initialFocusKey,
        hasFocus = { rootHasFocus },
    )
    val televisionOrKeyboardInput = rememberTelevisionOrKeyboardInput()
    val currentRootHasFocus by rememberUpdatedState(rootHasFocus)
    val currentInitialFocusRequester by rememberUpdatedState(initialFocusRequester)
    val currentTelevisionOrKeyboardInput by rememberUpdatedState(televisionOrKeyboardInput)
    val focusManager = LocalFocusManager.current
    val resumeFocusScope = rememberCoroutineScope()
    val currentInitialFocusKey by rememberUpdatedState(initialFocusKey)
    LifecycleResumeEffect(initialFocusKey) {
        if (currentTelevisionOrKeyboardInput && loadStatus != TagsLoadStatus.LOADING && !currentRootHasFocus) {
            resumeFocusScope.launch {
                withFrameNanos { }
                if (!currentRootHasFocus && currentInitialFocusKey != null) {
                    currentInitialFocusRequester.requestFocusVerified(
                        focusManager = focusManager,
                        hasFocus = { rootHasFocus },
                        tag = "TagsScreen",
                    )
                }
            }
        }
        onPauseOrDispose { }
    }
    LaunchedEffect(
        visibleTags.isNotEmpty(),
        isSearchActive,
        televisionOrKeyboardInput,
        clearSearchFocusPending,
    ) {
        if (!clearSearchFocusPending || !televisionOrKeyboardInput) return@LaunchedEffect
        if (isSearchActive || visibleTags.isEmpty()) return@LaunchedEffect
        clearSearchFocusPending = false
        initialFocusRequester.requestFocusVerified(
            focusManager = focusManager,
            hasFocus = { rootHasFocus },
            tag = "TagsScreen",
        )
    }
    val liveValidationError = if (newTagName.isBlank()) {
        null
    } else {
        TagPolicy.validateName(newTagName)?.toTagsError()
    }
    val displayedError = createError ?: liveValidationError
    val createErrorText = when (val error = displayedError) {
        null -> null
        else -> tagsErrorMessage(error)
    }
    val newTagFocusRequester = remember { FocusRequester() }
    var newTagHasFocus by remember { mutableStateOf(false) }
    val submitNewTag: () -> Unit = {
        if (!busy && newTagName.isNotBlank() && liveValidationError == null) {
            onCreateTag(newTagName) { error ->
                if (error == null) {
                    newTagName = ""
                    createError = null
                } else {
                    createError = error
                }
                resumeFocusScope.launch {
                    newTagFocusRequester.requestFocusVerified(
                        focusManager = focusManager,
                        hasFocus = { newTagHasFocus },
                        tag = "TagsScreen",
                    )
                }
            }
        }
    }
    val screenTitle = stringResource(R.string.tags_title)

    Scaffold(
        modifier = Modifier
            .semantics { paneTitle = screenTitle }
            .onFocusChanged { rootHasFocus = it.hasFocus },
        containerColor = appColors.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            AppTopBar(
                title = screenTitle,
                subtitle = if (tags.isEmpty()) {
                    null
                } else {
                    pluralStringResource(
                        R.plurals.tags_count_subtitle_format,
                        tags.size,
                        tags.size,
                    )
                },
                onBack = onBack,
            )
        },
        snackbarHost = { AppSnackbarHost(hostState = snackbarHostState) },
    ) { padding ->
        val layoutDirection = LocalLayoutDirection.current
        val bottomInset = padding.calculateBottomPadding()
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
                    .padding(top = padding.calculateTopPadding())
                    .then(
                        if (maxContentWidth != null) {
                            Modifier.widthIn(max = maxContentWidth.dp)
                        } else {
                            Modifier.fillMaxWidth()
                        },
                    )
                    .padding(
                        start = padding.calculateStartPadding(layoutDirection) + AppSpacing.screenHorizontal,
                        end = padding.calculateEndPadding(layoutDirection) + AppSpacing.screenHorizontal,
                    ),
            ) {
                Spacer(Modifier.height(AppSpacing.screenTop))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
                    verticalAlignment = Alignment.Top,
                ) {
                    AppOutlinedTextField(
                        value = newTagName,
                        onValueChange = {
                            newTagName = it
                            createError = null
                        },
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(newTagFocusRequester)
                            .onFocusChanged { newTagHasFocus = it.hasFocus }
                            .then(
                                if (createErrorText != null) {
                                    Modifier.semantics(mergeDescendants = true) {
                                        liveRegion = LiveRegionMode.Polite
                                    }
                                } else {
                                    Modifier
                                },
                            )
                            .then(
                                if (initialFocusKey == "empty") {
                                    Modifier.focusRequester(initialFocusRequester)
                                } else {
                                    Modifier
                                },
                            ),
                        singleLine = true,
                        enabled = !busy,
                        label = stringResource(R.string.tags_new_label),
                        placeholder = stringResource(R.string.tags_new_placeholder),
                        supportingText = stringResource(
                            R.string.tags_name_counter_format,
                            newTagName.codePointCount(0, newTagName.length),
                            TagPolicy.MAX_NAME_CODE_POINTS,
                        ),
                        errorMessage = createErrorText,
                        isError = displayedError != null,
                        shape = MaterialTheme.shapes.small,
                        textStyle = MaterialTheme.typography.bodyMedium,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submitNewTag() }),
                    )
                    AppPrimaryButton(
                        text = stringResource(R.string.tags_create),
                        onClick = submitNewTag,
                        loading = busy,
                        enabled = !busy && newTagName.isNotBlank() && liveValidationError == null,
                    )
                }
                when {
                    loadStatus == TagsLoadStatus.LOADING -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center,
                        ) {
                            DelayedLoadingIndicator()
                        }
                    }

                    loadStatus == TagsLoadStatus.ERROR -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .verticalScroll(rememberScrollState())
                                .padding(bottom = bottomInset),
                            contentAlignment = Alignment.Center,
                        ) {
                            EmptyState(
                                icon = AppIcons.ErrorOutline,
                                title = stringResource(R.string.tags_load_failed_title),
                                description = stringResource(R.string.tags_load_failed_description),
                                action = {
                                    AppPrimaryButton(
                                        text = stringResource(R.string.tags_retry),
                                        onClick = onRetryLoad,
                                        modifier = Modifier.focusRequester(initialFocusRequester),
                                    )
                                },
                            )
                        }
                    }

                    tags.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .verticalScroll(rememberScrollState())
                                .padding(bottom = bottomInset),
                            contentAlignment = Alignment.Center,
                        ) {
                            EmptyState(
                                icon = AppIcons.Sell,
                                title = stringResource(R.string.tags_empty_title),
                                description = stringResource(R.string.tags_empty_description),
                            )
                        }
                    }

                    else -> {
                        Spacer(Modifier.height(Spacing.s12))
                        TagsSearchField(
                            query = searchQuery,
                            onQueryChange = onSearchQueryChange,
                            onClearQuery = onClearSearch,
                        )
                        if (isSearchActive && visibleTags.isNotEmpty()) {
                            Spacer(Modifier.height(Spacing.s8))
                            Text(
                                text = pluralStringResource(
                                    R.plurals.tags_search_result_count_format,
                                    visibleTags.size,
                                    visibleTags.size,
                                ),
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = appColors.textSecondary,
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            )
                        }
                        Spacer(Modifier.height(Spacing.s12))
                        if (visibleTags.isEmpty()) {
                            TagsSearchEmptyState(
                                query = searchQuery,
                                onClearSearch = {
                                    clearSearchFocusPending = true
                                    onClearSearch()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .then(
                                        if (initialFocusKey == "list") {
                                            Modifier.initialFocusGroup(initialFocusRequester)
                                        } else {
                                            Modifier
                                        },
                                    ),
                                bottomInset = bottomInset,
                            )
                        } else {
                            LazyColumn(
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
                                contentPadding = PaddingValues(bottom = AppSpacing.screenBottom + bottomInset),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.cardGap),
                            ) {
                                items(
                                    items = visibleTags,
                                    key = { tag -> tag.id },
                                    contentType = { "tag-row" },
                                ) { tag ->
                                    TagRow(
                                        tag = tag,
                                        enabled = !busy,
                                        onEdit = { requester ->
                                            editingTriggerRequester = requester
                                            editingTagId = tag.id
                                        },
                                        onDelete = { requester ->
                                            deletingTriggerRequester = requester
                                            deletingTagId = tag.id
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val tagToEdit = editingTagId?.let { id -> tags.firstOrNull { tag -> tag.id == id } }
    if (tagToEdit != null) {
        EditTagDialog(
            tag = tagToEdit,
            busy = busy,
            onDismiss = { editingTagId = null },
            onRename = onRenameTag,
            onMerge = {
                editingTagId = null
                mergingTagId = tagToEdit.id
            },
            returnFocusRequester = editingTriggerRequester ?: initialFocusRequester,
        )
    }
    val tagToMerge = mergingTagId?.let { id -> tags.firstOrNull { tag -> tag.id == id } }
    if (tagToMerge != null) {
        MergeTagDialog(
            tags = tags,
            sourceTag = tagToMerge,
            busy = busy,
            onDismiss = { mergingTagId = null },
            onMerge = onMergeTags,
            returnFocusRequester = editingTriggerRequester ?: initialFocusRequester,
        )
    }
    val tagToDelete = deletingTagId?.let { id -> tags.firstOrNull { tag -> tag.id == id } }
    if (tagToDelete != null) {
        DeleteTagDialog(
            tag = tagToDelete,
            busy = busy,
            onDismiss = { deletingTagId = null },
            onConfirm = {
                deletingTagId = null
                onDeleteTag(tagToDelete.id)
            },
            returnFocusRequester = deletingTriggerRequester ?: initialFocusRequester,
        )
    }
}

/** 持有编辑弹窗窗口自身的 LocalFocusManager，供弹窗内与异步失败回调定位焦点树。 */
private class DialogFocusManagerHolder {
    var focusManager: FocusManager? = null
}

/** 仅在页面首次就绪时请求一次初始焦点；返回页面时保留焦点记忆，不覆盖焦点恢复。 */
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
        val focused = requester.requestFocusVerified(
            focusManager = focusManager,
            hasFocus = hasFocus,
            tag = "TagsScreen",
        )
        if (focused) lastRequestedKey = targetKey
    }
    return requester
}

@Composable
private fun EditTagDialog(
    tag: TagSummary,
    busy: Boolean,
    onDismiss: () -> Unit,
    onRename: (Long, String, (TagsError?) -> Unit) -> Unit,
    onMerge: () -> Unit,
    returnFocusRequester: FocusRequester? = null,
) {
    var name by rememberSaveable(tag.id) { mutableStateOf(tag.name) }
    var editError by rememberSaveable(tag.id) { mutableStateOf<TagsError?>(null) }
    val focusRequester = remember(tag.id) { FocusRequester() }
    val dialogFocusManagerHolder = remember { DialogFocusManagerHolder() }
    val focusScope = rememberCoroutineScope()
    var inputHasFocus by remember(tag.id) { mutableStateOf(false) }
    val errorText = when (val currentError = editError) {
        null -> null
        else -> tagsErrorMessage(currentError)
    }
    AppAlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        initialFocus = AlertDialogInitialFocus.NONE,
        returnFocusRequester = returnFocusRequester,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = appColors.surfaceElevated,
        titleContentColor = appColors.textPrimary,
        textContentColor = appColors.textSecondary,
        title = {
            Text(
                text = stringResource(R.string.tags_edit_dialog_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
        },
        text = {
            val dialogFocusManager = LocalFocusManager.current
            SideEffect { dialogFocusManagerHolder.focusManager = dialogFocusManager }
            LaunchedEffect(tag.id) {
                focusRequester.requestFocusVerified(
                    focusManager = dialogFocusManager,
                    hasFocus = { inputHasFocus },
                    tag = "TagsScreen",
                )
            }
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
            ) {
                AppOutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        editError = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (errorText != null) {
                                Modifier.semantics(mergeDescendants = true) {
                                    liveRegion = LiveRegionMode.Polite
                                }
                            } else {
                                Modifier
                            },
                        )
                        .onFocusChanged { inputHasFocus = it.hasFocus }
                        .focusRequester(focusRequester),
                    singleLine = true,
                    enabled = !busy,
                    label = stringResource(R.string.tags_name_placeholder),
                    isError = editError != null,
                    errorMessage = errorText,
                    shape = MaterialTheme.shapes.small,
                    textStyle = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(Spacing.s8))
                AppTextButton(
                    onClick = onMerge,
                    enabled = !busy,
                    modifier = Modifier.heightIn(min = AppComponentTokens.TouchTarget),
                ) {
                    Icon(
                        imageVector = AppIcons.Merge,
                        contentDescription = null,
                        tint = if (busy) appColors.textTertiary else appColors.accent,
                    )
                    Spacer(Modifier.width(Spacing.s8))
                    Text(
                        text = stringResource(R.string.tags_merge_entry),
                        color = if (busy) appColors.textTertiary else appColors.accent,
                    )
                }
            }
        },
        confirmButton = {
            AppTextButton(
                onClick = {
                    onRename(tag.id, name) { resultError ->
                        if (resultError == null) {
                            onDismiss()
                        } else {
                            editError = resultError
                            focusScope.launch {
                                val dialogFocusManager = dialogFocusManagerHolder.focusManager
                                    ?: return@launch
                                focusRequester.requestFocusVerified(
                                    focusManager = dialogFocusManager,
                                    hasFocus = { inputHasFocus },
                                    tag = "TagsScreen",
                                )
                            }
                        }
                    }
                },
                enabled = !busy,
            ) {
                Text(
                    text = stringResource(R.string.tags_save),
                    color = if (busy) appColors.textTertiary else appColors.accent,
                )
            }
        },
        dismissButton = {
            AppTextButton(onClick = onDismiss, enabled = !busy) {
                Text(
                    stringResource(R.string.tags_cancel),
                    color = if (busy) appColors.textTertiary else appColors.textSecondary,
                )
            }
        },
    )
}

@Composable
private fun MergeTagDialog(
    tags: List<TagSummary>,
    sourceTag: TagSummary,
    busy: Boolean,
    onDismiss: () -> Unit,
    onMerge: (Long, Long, String, (TagsError?) -> Unit) -> Unit,
    returnFocusRequester: FocusRequester? = null,
) {
    val targets = remember(tags, sourceTag.id) { TagPolicy.mergeTargets(tags, sourceTag.id) }
    var selectedTargetId by rememberSaveable(sourceTag.id) { mutableStateOf<Long?>(null) }
    var error by rememberSaveable(sourceTag.id) { mutableStateOf<TagsError?>(null) }
    var searchQuery by rememberSaveable(sourceTag.id) { mutableStateOf("") }
    val normalizedSearch = TagPolicy.normalizeName(searchQuery)
    val visibleTargets = remember(targets, normalizedSearch) {
        if (normalizedSearch.isEmpty()) {
            targets
        } else {
            targets.filter { target -> target.name.contains(normalizedSearch, ignoreCase = true) }
        }
    }
    val selectedTarget = visibleTargets.firstOrNull { target -> target.id == selectedTargetId }

    AppAlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        initialFocus = AlertDialogInitialFocus.DISMISS,
        returnFocusRequester = returnFocusRequester,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = appColors.surfaceElevated,
        titleContentColor = appColors.textPrimary,
        textContentColor = appColors.textSecondary,
        title = {
            Text(
                text = stringResource(R.string.tags_merge_dialog_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = AppLayout.dialogMaxHeight)
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
            ) {
                Text(
                    text = stringResource(
                        R.string.tags_merge_description_format,
                        sourceTag.name,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                Spacer(Modifier.height(Spacing.s12))
                if (targets.isEmpty()) {
                    Text(
                        text = stringResource(R.string.tags_merge_target_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = appColors.textTertiary,
                    )
                } else {
                    AppOutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        enabled = !busy,
                        label = stringResource(R.string.tags_merge_search_label),
                        placeholder = stringResource(R.string.tags_merge_search_placeholder),
                        shape = MaterialTheme.shapes.small,
                        textStyle = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(Spacing.s8))
                    if (visibleTargets.isEmpty()) {
                        Text(
                            text = stringResource(R.string.tags_merge_search_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = appColors.textTertiary,
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectableGroup(),
                    ) {
                        visibleTargets.forEach { target ->
                            val selected = target.id == selectedTargetId
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = AppSize.TouchTarget)
                                    .selectable(
                                        selected = selected,
                                        enabled = !busy,
                                        role = Role.RadioButton,
                                        onClick = {
                                            selectedTargetId = target.id
                                            error = null
                                        },
                                    )
                                    .padding(vertical = Spacing.s4),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(
                                    selected = selected,
                                    onClick = null,
                                    enabled = !busy,
                                    colors = appRadioButtonColors(),
                                )
                                Spacer(Modifier.width(Spacing.s12))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = target.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (busy) appColors.textTertiary else appColors.textPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(AppSpacing.tightGap))
                                    Text(
                                        text = pluralStringResource(
                                            R.plurals.tags_media_count_format,
                                            target.mediaCount,
                                            target.mediaCount,
                                        ),
                                        style = MaterialTheme.typography.bodySmall.tabular(),
                                        color = appColors.textTertiary,
                                    )
                                }
                            }
                        }
                    }
                }
                val errorText = when (val currentError = error) {
                    null -> null
                    else -> tagsErrorMessage(currentError)
                }
                if (errorText != null) {
                    AppStatusMessage(
                        text = errorText,
                        severity = AppMessageSeverity.ERROR,
                        modifier = Modifier.padding(top = Spacing.s4),
                    )
                }
            }
        },
        confirmButton = {
            AppTextButton(
                onClick = {
                    val target = selectedTarget ?: return@AppTextButton
                    onMerge(sourceTag.id, target.id, target.name) { resultError ->
                        if (resultError == null) onDismiss() else error = resultError
                    }
                },
                enabled = !busy && selectedTarget != null,
            ) {
                Text(
                    text = if (busy) {
                        stringResource(R.string.tags_merging)
                    } else {
                        stringResource(R.string.tags_merge)
                    },
                    color = if (!busy && selectedTarget != null) {
                        appColors.accent
                    } else {
                        appColors.textTertiary
                    },
                )
            }
        },
        dismissButton = {
            AppTextButton(onClick = onDismiss, enabled = !busy) {
                Text(
                    stringResource(R.string.tags_cancel),
                    color = if (busy) appColors.textTertiary else appColors.textSecondary,
                )
            }
        },
    )
}

@Composable
private fun DeleteTagDialog(
    tag: TagSummary,
    busy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    returnFocusRequester: FocusRequester? = null,
) {
    AppAlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        initialFocus = AlertDialogInitialFocus.DISMISS,
        returnFocusRequester = returnFocusRequester,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = appColors.surfaceElevated,
        titleContentColor = appColors.textPrimary,
        textContentColor = appColors.textSecondary,
        title = {
            Text(
                text = stringResource(R.string.tags_delete_dialog_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
        },
        text = {
            Text(
                text = pluralStringResource(
                    R.plurals.tags_delete_dialog_message_format,
                    tag.mediaCount,
                    tag.name,
                    tag.mediaCount,
                ),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        },
        confirmButton = {
            AppTextButton(onClick = onConfirm, enabled = !busy) {
                Text(
                    text = stringResource(R.string.tags_delete),
                    color = if (busy) appColors.textTertiary else appColors.error,
                )
            }
        },
        dismissButton = {
            AppTextButton(onClick = onDismiss, enabled = !busy) {
                Text(
                    stringResource(R.string.tags_cancel),
                    color = if (busy) appColors.textTertiary else appColors.textSecondary,
                )
            }
        },
    )
}

@Composable
private fun TagsScreenPreview(
    uiState: TagsUiState,
    busy: Boolean = false,
    fontScale: Float = 1f,
) {
    OneFrameTheme(appearance = AppAppearance(), fontScale = fontScale) {
        TagsScreen(
            tags = uiState.tags,
            visibleTags = uiState.visibleTags,
            searchQuery = uiState.searchQuery,
            isSearchActive = uiState.isSearchActive,
            loadStatus = uiState.loadStatus,
            busy = busy,
            snackbarHostState = remember { SnackbarHostState() },
            onBack = {},
            onRetryLoad = {},
            onSearchQueryChange = {},
            onClearSearch = {},
            onCreateTag = { _, _ -> },
            onRenameTag = { _, _, _ -> },
            onDeleteTag = {},
            onMergeTags = { _, _, _, _ -> },
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun TagsScreenLoadingPreview() {
    TagsScreenPreview(TagsUiState(loadStatus = TagsLoadStatus.LOADING))
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun TagsScreenErrorPreview() {
    TagsScreenPreview(TagsUiState(loadStatus = TagsLoadStatus.ERROR))
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun TagsScreenEmptyPreview() {
    TagsScreenPreview(TagsUiState(loadStatus = TagsLoadStatus.READY))
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun TagsScreenReadyPreview() {
    TagsScreenPreview(
        TagsUiState(
            tags = listOf(
                TagSummary(id = 1L, name = "纪录片", mediaCount = 12),
                TagSummary(id = 2L, name = "原声带", mediaCount = 5),
                TagSummary(id = 3L, name = "待重看", mediaCount = 2),
            ),
            loadStatus = TagsLoadStatus.READY,
        ),
    )
}
