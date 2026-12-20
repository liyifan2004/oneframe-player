/*
[INPUT]: 依赖同包 ImportUiState 与 domain.MediaScanStage 无关的纯状态字段；不依赖 Compose、Android 框架与协程
[OUTPUT]: 导出导入页纯规则：shouldResetImportScroll、ImportBackAction 与 importBackAction、PermissionSnapshot 与 encodePermissionSnapshot/decodePermissionSnapshot、PermissionRequestOutcome 与 permissionRequestOutcome、resolveImportInitialFocusKey、shouldRestoreImportSearchButtonFocus、importPermissionLevel
[POS]: ui/importflow 的纯规则层。ImportRoute、权限启动器与 ImportContent 状态派生调用这些函数；无 UI 与副作用，供 JVM 单测直接验证。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.importflow

/** 仅当当前路径相对记住的路径实际变化时把导入列表滚到首项；配置重建保留 LazyListState 位置。 */
internal fun shouldResetImportScroll(previousPath: String, currentPath: String): Boolean = previousPath != currentPath

/** 导入页系统返回动作：搜索态（展开或仍有搜索词）先关闭搜索，搜索未展开才返回上一级目录。 */
internal enum class ImportBackAction {
    CLOSE_SEARCH,
    NAVIGATE_UP,
    LEAVE,
}

internal fun importBackAction(
    searchExpanded: Boolean,
    searchQuery: String,
    currentPath: String,
): ImportBackAction = when {
    searchExpanded || searchQuery.isNotBlank() -> ImportBackAction.CLOSE_SEARCH
    currentPath.isNotEmpty() -> ImportBackAction.NAVIGATE_UP
    else -> ImportBackAction.LEAVE
}

/** 权限申请前后的授权快照：总授权、受限访问与各必需权限授权状态。 */
internal data class PermissionSnapshot(
    val granted: Boolean,
    val limited: Boolean,
    val permissionStates: List<Boolean>,
)

/** 把权限快照编码为可经 rememberSaveable 保存的短字符串：前两位为 granted/limited，后续按位记录各权限状态。 */
internal fun encodePermissionSnapshot(snapshot: PermissionSnapshot): String = buildString {
    append(if (snapshot.granted) '1' else '0')
    append(if (snapshot.limited) '1' else '0')
    if (snapshot.permissionStates.isNotEmpty()) {
        append('|')
        append(snapshot.permissionStates.joinToString(",") { state -> if (state) "1" else "0" })
    }
}

/** 解码权限快照字符串；空值或格式非法返回 null，供权限回调安全回退。 */
internal fun decodePermissionSnapshot(raw: String?): PermissionSnapshot? {
    val value = raw ?: return null
    val parts = value.split('|', limit = 2)
    val flags = parts[0]
    if (flags.length != 2 || flags.any { it != '0' && it != '1' }) return null
    val states = if (parts.size == 2 && parts[1].isNotEmpty()) {
        val tokens = parts[1].split(',')
        if (tokens.any { it != "0" && it != "1" }) return null
        tokens.map { token -> token == "1" }
    } else {
        emptyList()
    }
    return PermissionSnapshot(
        granted = flags[0] == '1',
        limited = flags[1] == '1',
        permissionStates = states,
    )
}

internal enum class PermissionRequestOutcome {
    RESCAN,
    NO_CHANGE,
    DENIED,
    PERMANENTLY_DENIED,
}

/**
 * 权限申请结果判定：拒绝时按永久拒绝标记区分；授权状态下只要当前或此前处于受限访问就一律重扫
 * （Android 14 部分授权再次选择更多视频时布尔快照可能完全不变），否则仅快照实际变化才重扫，
 * 真正无权限变化且非受限访问返回 NO_CHANGE 供页面提示可选择更多视频或去设置。
 */
internal fun permissionRequestOutcome(
    previous: PermissionSnapshot?,
    current: PermissionSnapshot,
    permanentlyDenied: Boolean,
): PermissionRequestOutcome {
    if (!current.granted) {
        return if (permanentlyDenied) {
            PermissionRequestOutcome.PERMANENTLY_DENIED
        } else {
            PermissionRequestOutcome.DENIED
        }
    }
    val previousGranted = previous?.granted ?: false
    val previousLimited = previous?.limited ?: false
    val previousStates = previous?.permissionStates ?: emptyList()
    val stateChanged = current.granted != previousGranted ||
        current.limited != previousLimited ||
        current.permissionStates != previousStates
    val changed = current.limited || previousLimited || stateChanged
    return if (changed) PermissionRequestOutcome.RESCAN else PermissionRequestOutcome.NO_CHANGE
}

/** 导入页初始焦点 key：加载取消、错误、取消、空态与内容首项优先级固定，搜索态不抢占焦点。 */
internal fun resolveImportInitialFocusKey(
    uiState: ImportUiState,
    hasMedia: Boolean,
    importingWithoutTree: Boolean,
    searchExpanded: Boolean,
): String? = when {
    uiState.isLoading -> "loading-cancel"
    importingWithoutTree -> null
    uiState.root == null && uiState.errorMessage != null -> "error"
    uiState.root == null && uiState.scanCancelled -> "cancelled"
    uiState.root == null || !hasMedia -> "empty"
    searchExpanded || uiState.isSearchResultsShown -> null
    else -> "content:${uiState.currentPath}"
}

/** 搜索收起时仅 TV/键盘输入、此前处于展开态、存在媒体且当前已收起才归还搜索按钮焦点。 */
internal fun shouldRestoreImportSearchButtonFocus(
    televisionOrKeyboardInput: Boolean,
    wasSearchExpanded: Boolean,
    searchExpanded: Boolean,
    hasMedia: Boolean,
): Boolean = televisionOrKeyboardInput && wasSearchExpanded && !searchExpanded && hasMedia

/** 权限级别：2 为完整授权、1 为受限访问、0 为未授权，仅用于触发候选重载。 */
internal fun importPermissionLevel(hasPermission: Boolean, limitedAccess: Boolean): Int = when {
    hasPermission && !limitedAccess -> 2
    hasPermission -> 1
    else -> 0
}
