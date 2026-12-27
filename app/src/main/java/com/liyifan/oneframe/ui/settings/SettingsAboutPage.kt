/*
[INPUT]: 依赖 Compose foundation 布局（Box、PaddingValues）、foundation.lazy.LazyListScope、Material3.HorizontalDivider、ui.Modifier、ui.focus.focusRequester、ui.res.stringResource 与 R.string 的 settings_backup_* 资源；依赖 ui.theme（Spacing、appDesignPalette）与同包 SettingsScreenState、SettingsActions、SettingsPageFocus、settingsPageFocusTarget、SettingsPage、SettingsCard、AboutEntryRow、BackupSection、SettingsBackupOperation、SettingsHelpSection
[OUTPUT]: 导出 LazyListScope.settingsAboutItems 关于与数据（并入原帮助与功能说明）页 Lazy 列表渲染函数
[POS]: ui/settings 的关于与数据页渲染层。声明关于入口、设置备份与媒体库备份单卡，以及并入的帮助与功能说明条目 Lazy item；卡片内以 appDesignPalette.borderHairline 发丝分割线分层并从文字起点内缩 16dp；透传备份进行中操作类型与导入确认中的禁用状态；导入按钮接 focus 的导入触发 FocusRequester，回调经 SettingsActions 写回，帮助说明复用 SettingsHelpSection。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

internal fun LazyListScope.settingsAboutItems(
    state: SettingsScreenState,
    actions: SettingsActions,
    focus: SettingsPageFocus,
) {
    item(key = "about-card", contentType = "settings-card") {
        Box(
            modifier = Modifier.settingsPageFocusTarget(SettingsPage.ABOUT, focus),
        ) {
            SettingsCard(contentPadding = PaddingValues(Spacing.none)) {
                AboutEntryRow(onClick = actions.onAboutClick)
                HorizontalDivider(color = appDesignPalette.borderHairline, modifier = Modifier.padding(start = Spacing.s16))
                BackupSection(
                    title = stringResource(R.string.settings_backup_settings_title),
                    subtitle = stringResource(R.string.settings_backup_settings_subtitle),
                    exportLabel = stringResource(R.string.settings_backup_export_settings),
                    importLabel = stringResource(R.string.settings_backup_import_settings),
                    enabled = !state.settingsBackupBusy && !state.backupImportInProgress,
                    stackButtons = false,
                    onExport = actions.onExportSettings,
                    onImport = actions.onImportSettings,
                    importModifier = Modifier.focusRequester(focus.settingsImportTriggerRequester),
                    exportBusy = state.settingsBackupOperation == SettingsBackupOperation.EXPORT,
                    importBusy = state.settingsBackupOperation == SettingsBackupOperation.IMPORT,
                )
                HorizontalDivider(color = appDesignPalette.borderHairline, modifier = Modifier.padding(start = Spacing.s16))
                BackupSection(
                    title = stringResource(R.string.settings_backup_library_title),
                    subtitle = stringResource(R.string.settings_backup_library_subtitle),
                    exportLabel = stringResource(R.string.settings_backup_export_library),
                    importLabel = stringResource(R.string.settings_backup_import_library),
                    enabled = state.libraryBackupEnabled &&
                        !state.libraryBackupBusy &&
                        !state.backupImportInProgress,
                    stackButtons = true,
                    onExport = actions.onExportLibrary,
                    onImport = actions.onImportLibrary,
                    importModifier = Modifier.focusRequester(focus.libraryImportTriggerRequester),
                    exportBusy = state.libraryBackupOperation == SettingsBackupOperation.EXPORT,
                    importBusy = state.libraryBackupOperation == SettingsBackupOperation.IMPORT,
                )
            }
        }
    }
    item(key = "help-card", contentType = "settings-help-card") {
        SettingsHelpSection()
    }
}
