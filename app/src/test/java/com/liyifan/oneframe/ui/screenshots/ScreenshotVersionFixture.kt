/*
[INPUT]: 依赖 update.UpdateManager 与 update.UpdateUiState、kotlinx.coroutines.flow.MutableStateFlow
[OUTPUT]: 导出内部常量 SCREENSHOT_CURRENT_VERSION_NAME 与内部函数 pinUpdateManagerVersion
[POS]: test/ui/screenshots 的版本号夹具。截图测试构造真实 UpdateManager 后经反射把当前版本固定为占位常量，避免发版递增 appVersionName 时 golden 漂移；远端版本场景数据不在此处修改。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.screenshots

import com.liyifan.oneframe.update.UpdateManager
import com.liyifan.oneframe.update.UpdateUiState
import kotlinx.coroutines.flow.MutableStateFlow

internal const val SCREENSHOT_CURRENT_VERSION_NAME: String = "0.0.0"

/** 固定更新卡显示的当前版本号，使关于页与软件更新页 golden 不随发版漂移。 */
@Suppress("UNCHECKED_CAST")
internal fun pinUpdateManagerVersion(
    manager: UpdateManager,
    versionName: String = SCREENSHOT_CURRENT_VERSION_NAME,
) {
    val stateField = UpdateManager::class.java.getDeclaredField("_state")
    stateField.isAccessible = true
    val stateFlow = stateField.get(manager) as MutableStateFlow<UpdateUiState>
    stateFlow.value = stateFlow.value.copy(currentVersionName = versionName)
}
