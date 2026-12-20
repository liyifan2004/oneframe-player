/*
[INPUT]: 依赖 Compose runtime（Composable、LaunchedEffect、rememberUpdatedState）、lifecycle.compose.LifecycleResumeEffect、kotlinx.coroutines.launch、androidx.compose.runtime.withFrameNanos；依赖 ui.components（requestFocusBestEffort、moveFocusOrClear）；依赖同包 ImportPolicy（shouldResetImportScroll、shouldRestoreImportSearchButtonFocus）、ui.theme 无关；依赖同包 ImportContentInput/ImportContentDerived/ImportContentLocalState
[OUTPUT]: 文件内私有 ImportContentEffects（路径变化滚回首项、TV/键盘恢复态首焦、已选为空关闭弹层）与 ImportContentFocusEffects（搜索收起归还搜索按钮焦点、弹层关闭归还管理按钮焦点）
[POS]: ui/importflow 的导入内容副作用层。ImportContent 组合后挂载这些效果；生命周期恢复态只在当前无根焦点且存在初始焦点 key 时请求焦点；焦点归还仅在 TV/键盘输入且焦点请求失败时兜底 moveFocusOrClear。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.importflow

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.liyifan.oneframe.ui.components.moveFocusOrClear
import com.liyifan.oneframe.ui.components.requestFocusBestEffort
import kotlinx.coroutines.launch

@Composable
internal fun ImportContentEffects(
    input: ImportContentInput,
    derived: ImportContentDerived,
    local: ImportContentLocalState,
) {
    val uiState = input.uiState
    val initialFocusKey = derived.initialFocusKey
    val televisionOrKeyboardInput = derived.televisionOrKeyboardInput
    val currentRootHasFocus by rememberUpdatedState(local.rootHasFocus)
    val currentInitialFocusRequester by rememberUpdatedState(derived.initialFocusRequester)
    val currentTelevisionOrKeyboardInput by rememberUpdatedState(televisionOrKeyboardInput)
    val previousScrollPath = local.previousScrollPath
    LaunchedEffect(uiState.currentPath) {
        if (!shouldResetImportScroll(previousScrollPath, uiState.currentPath)) return@LaunchedEffect
        local.previousScrollPath = uiState.currentPath
        local.contentListState.scrollToItem(0)
    }
    LifecycleResumeEffect(initialFocusKey) {
        if (currentTelevisionOrKeyboardInput && initialFocusKey != null && !currentRootHasFocus) {
            local.resumeFocusScope.launch {
                withFrameNanos { }
                if (!currentRootHasFocus) {
                    if (!currentInitialFocusRequester.requestFocusBestEffort()) {
                        local.focusManager.moveFocusOrClear()
                    }
                }
            }
        }
        onPauseOrDispose { }
    }
    LaunchedEffect(derived.selectedFolderEntries.isEmpty()) {
        if (derived.selectedFolderEntries.isEmpty()) local.showSelectedFoldersSheet = false
    }
    ImportContentFocusEffects(input, derived, local)
}

@Composable
private fun ImportContentFocusEffects(
    input: ImportContentInput,
    derived: ImportContentDerived,
    local: ImportContentLocalState,
) {
    val searchExpanded = input.searchExpanded
    val televisionOrKeyboardInput = derived.televisionOrKeyboardInput
    LaunchedEffect(searchExpanded) {
        if (
            shouldRestoreImportSearchButtonFocus(
                televisionOrKeyboardInput = televisionOrKeyboardInput,
                wasSearchExpanded = local.wasSearchExpanded,
                searchExpanded = searchExpanded,
                hasMedia = derived.hasMedia,
            )
        ) {
            if (!local.searchButtonFocusRequester.requestFocusBestEffort()) {
                local.focusManager.moveFocusOrClear()
            }
        }
        local.wasSearchExpanded = searchExpanded
    }
    val showSheet = local.showSelectedFoldersSheet
    LaunchedEffect(showSheet) {
        if (televisionOrKeyboardInput && local.wasSheetOpen && !showSheet) {
            if (!local.selectionsButtonFocusRequester.requestFocusBestEffort()) {
                local.focusManager.moveFocusOrClear()
            }
        }
        local.wasSheetOpen = showSheet
    }
}
