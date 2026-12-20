/*
[INPUT]: 依赖 Compose runtime（LaunchedEffect、remember、rememberUpdatedState、mutableStateOf、rememberSaveable、withFrameNanos）、lifecycle-runtime-compose.LifecycleResumeEffect、ui.focus、ui.components（rememberTelevisionOrKeyboardInput、requestFocusVerified、requestFocusBestEffort、moveFocusOrClear、initialFocusGroup）、data.ImportedFolderEntity 与同包 rememberFirstEntryFocusRequester、shouldRestoreFolderSearchButtonFocus
[OUTPUT]: 导出 internal FolderScreenFocus、FolderScreenFocusInput 数据类与 rememberFolderScreenFocus 组合函数；文件内私有 FolderResumeFocusEffect、FolderSearchFocusEffect、FolderSelectionFocusEffect
[POS]: ui/folder 的目录页焦点副作用层。FolderScreen 通过 rememberFolderScreenFocus 获得首项焦点 requester、内容焦点修饰符与根焦点状态，并按其内部三个小副作用完成页面恢复补焦、搜索收起回焦与多选切换回焦。不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.ui.components.initialFocusGroup
import com.liyifan.oneframe.ui.components.moveFocusOrClear
import com.liyifan.oneframe.ui.components.rememberTelevisionOrKeyboardInput
import com.liyifan.oneframe.ui.components.requestFocusBestEffort
import com.liyifan.oneframe.ui.components.requestFocusVerified
import kotlinx.coroutines.launch

@Composable
internal fun rememberFolderScreenFocus(input: FolderScreenFocusInput): FolderScreenFocus {
    val rootFocus = remember { FolderRootFocusState() }
    val initialFocusRequester = rememberFirstEntryFocusRequester(
        isReady = input.initialFocusKey != null,
        key = input.initialFocusKey,
        hasFocus = { rootFocus.rootHasFocus },
    )
    val contentFocusModifier = if (input.initialFocusKey?.startsWith("content") == true) {
        Modifier.initialFocusGroup(initialFocusRequester)
    } else {
        Modifier
    }
    FolderResumeFocusEffect(input.initialFocusKey, { rootFocus.rootHasFocus }, initialFocusRequester)
    FolderSearchFocusEffect(input.searchExpanded, input.folder, input.searchButtonFocusRequester)
    FolderSelectionFocusEffect(
        selectionMode = input.selectionMode,
        searchFocused = input.searchFocused,
        requesters = FolderSelectionFocusRequesters(
            selectionRename = input.selectionRenameFocusRequester,
            searchButton = input.searchButtonFocusRequester,
            initial = initialFocusRequester,
        ),
        rootHasFocus = { rootFocus.rootHasFocus },
    )
    return FolderScreenFocus(initialFocusRequester, contentFocusModifier, rootFocus)
}

@Composable
private fun FolderResumeFocusEffect(
    initialFocusKey: String?,
    rootHasFocus: () -> Boolean,
    initialFocusRequester: FocusRequester,
) {
    val televisionOrKeyboardInput = rememberTelevisionOrKeyboardInput()
    val currentTelevisionOrKeyboardInput by rememberUpdatedState(televisionOrKeyboardInput)
    val currentRootHasFocus by rememberUpdatedState(rootHasFocus)
    val currentInitialFocusRequester by rememberUpdatedState(initialFocusRequester)
    val currentInitialFocusKey by rememberUpdatedState(initialFocusKey)
    val focusManager = LocalFocusManager.current
    val resumeFocusScope = rememberCoroutineScope()
    LifecycleResumeEffect(initialFocusKey) {
        if (currentTelevisionOrKeyboardInput && currentInitialFocusKey != null && !currentRootHasFocus()) {
            resumeFocusScope.launch {
                withFrameNanos { }
                if (!currentRootHasFocus()) {
                    currentInitialFocusRequester.requestFocusVerified(
                        focusManager = focusManager,
                        hasFocus = rootHasFocus,
                        tag = "FolderScreen",
                    )
                }
            }
        }
        onPauseOrDispose { }
    }
}

@Composable
private fun FolderSearchFocusEffect(
    searchExpanded: Boolean,
    folder: ImportedFolderEntity?,
    searchButtonFocusRequester: FocusRequester,
) {
    val televisionOrKeyboardInput = rememberTelevisionOrKeyboardInput()
    val focusManager = LocalFocusManager.current
    var wasSearchExpanded by remember { mutableStateOf(false) }
    LaunchedEffect(searchExpanded) {
        val shouldRestore = shouldRestoreFolderSearchButtonFocus(
            televisionOrKeyboardInput = televisionOrKeyboardInput,
            wasSearchExpanded = wasSearchExpanded,
            searchExpanded = searchExpanded,
            hasFolder = folder != null,
        )
        if (shouldRestore && !searchButtonFocusRequester.requestFocusBestEffort()) {
            focusManager.moveFocusOrClear()
        }
        wasSearchExpanded = searchExpanded
    }
}

@Composable
private fun FolderSelectionFocusEffect(
    selectionMode: Boolean,
    searchFocused: Boolean,
    requesters: FolderSelectionFocusRequesters,
    rootHasFocus: () -> Boolean,
) {
    val televisionOrKeyboardInput = rememberTelevisionOrKeyboardInput()
    val focusManager = LocalFocusManager.current
    var previousSelectionMode by rememberSaveable { mutableStateOf(selectionMode) }
    LaunchedEffect(selectionMode) {
        if (previousSelectionMode == selectionMode) return@LaunchedEffect
        previousSelectionMode = selectionMode
        if (!televisionOrKeyboardInput) return@LaunchedEffect
        withFrameNanos { }
        val requester = when {
            selectionMode -> requesters.selectionRename
            searchFocused -> requesters.searchButton
            else -> requesters.initial
        }
        requester.requestFocusVerified(
            focusManager = focusManager,
            hasFocus = rootHasFocus,
            tag = "FolderScreen",
        )
    }
}
