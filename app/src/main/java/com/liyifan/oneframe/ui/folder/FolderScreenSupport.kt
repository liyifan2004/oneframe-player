/*
[INPUT]: 依赖 Compose runtime（LaunchedEffect、remember、rememberUpdatedState、saveable.rememberSaveable、LocalFocusManager）、ui.components（rememberTelevisionOrKeyboardInput、requestFocusVerified、shouldStartInitialScreenFocus）、domain.Breadcrumb、R.string 的 folder_* 资源
[OUTPUT]: 导出 internal shouldCollapseFolderSearch、shouldRestoreFolderSearchButtonFocus、rememberFirstEntryFocusRequester 与 buildBreadcrumbs
[POS]: ui/folder 的目录页纯规则与焦点辅助。FolderRoute 用 shouldCollapseFolderSearch 决定路径变化是否收起搜索；FolderScreen 子组件用首项焦点 requester 与搜索按钮回焦规则；FolderControlsStructureTest 与 FolderSearchStatePolicyTest 直接验证规则与接线。不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import com.liyifan.oneframe.domain.Breadcrumb
import com.liyifan.oneframe.ui.components.rememberTelevisionOrKeyboardInput
import com.liyifan.oneframe.ui.components.requestFocusVerified
import com.liyifan.oneframe.ui.components.shouldStartInitialScreenFocus

/** 仅当目录路径实际变化时收起搜索栏；配置重建与从播放页返回保持搜索展开与输入。 */
internal fun shouldCollapseFolderSearch(previousPath: String, currentPath: String): Boolean = previousPath != currentPath

/** 搜索由展开切回收起且处于 TV/键盘输入、目录存在时把焦点归还搜索按钮；拆分条件以避免复杂布尔链。 */
internal fun shouldRestoreFolderSearchButtonFocus(
    televisionOrKeyboardInput: Boolean,
    wasSearchExpanded: Boolean,
    searchExpanded: Boolean,
    hasFolder: Boolean,
): Boolean {
    if (!televisionOrKeyboardInput) return false
    if (!wasSearchExpanded) return false
    if (searchExpanded) return false
    return hasFolder
}

/** 目录页初始焦点 key：加载/失败/不存在/空目录/搜索/内容首项按优先级判定。 */
internal fun resolveFolderScreenInitialFocusKey(
    uiState: FolderUiState,
    notFoundShown: Boolean,
    emptyDirectoryShown: Boolean,
    searchFocused: Boolean,
): String? = when {
    uiState.isLoading -> null
    uiState.loadFailed -> "load-failed"
    notFoundShown -> "not-found"
    emptyDirectoryShown && !searchFocused -> {
        if (uiState.currentPath.isEmpty()) "empty-root" else "empty-nested"
    }
    searchFocused -> null
    else -> "content:${uiState.currentPath}"
}

/** 系统返回是否由目录页消费：存在待确认导入/标题编辑/标签弹层/多选/搜索/子目录层级时接管。 */
internal fun canFolderHandleBack(
    uiState: FolderUiState,
    playlistImportPending: Boolean,
    titleEditVisible: Boolean,
    tagVisible: Boolean,
    searchExpanded: Boolean,
): Boolean {
    if (playlistImportPending || titleEditVisible) return true
    if (tagVisible || uiState.selectionMode) return true
    if (uiState.folder == null) return false
    if (searchExpanded || uiState.isSearchActive) return true
    return uiState.currentPath.isNotEmpty()
}

/** 业务 key（如 currentPath）变化时重新请求首项焦点；同一 key 返回页面时保留焦点记忆。 */
@Composable
internal fun rememberFirstEntryFocusRequester(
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
            tag = "FolderScreen",
        )
        if (focused) lastRequestedKey = targetKey
    }
    return requester
}

internal fun buildBreadcrumbs(rootLabel: String, currentPath: String): List<Breadcrumb> {
    val result = mutableListOf(Breadcrumb(path = "", label = rootLabel))
    var prefix = ""
    for (segment in currentPath.split('/').filter { it.isNotEmpty() }) {
        prefix = if (prefix.isEmpty()) segment else "$prefix/$segment"
        result += Breadcrumb(path = prefix, label = segment)
    }
    return result
}
