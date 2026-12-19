/*
[INPUT]: 依赖 Compose runtime（SnapshotStateMap）、foundation 布局（fillMaxWidth）、ui.focus（FocusRequester、onFocusChanged）、ui.components.initialFocusGroup 与同包 SettingsPage；依赖 domain（AppSettings、AppIconStyle、AppLanguage、AppThemeId、PlayerOrientationOption、SpeedApplyScope、SubtitleBackground、SubtitlePosition、SubtitleSize、SubtitleTextColor）、update.UpdateManager 与同包（PendingBackupImport、SettingsBackupOperation、ThumbnailCacheUiState、LibraryStatsUiState、MissingMediaControls、SettingsResetControls）
[OUTPUT]: 导出 SettingsScreenState、SettingsActions、SettingsPageFocus 与 Modifier.settingsPageFocusTarget 扩展
[POS]: ui/settings 的设置页状态与动作契约层。SettingsRoute 构造 SettingsScreenState 与 SettingsActions 传入 SettingsScreen；SettingsScreenState 不含页面级 SnackbarHostState，操作结果由全局 AppNoticeBus 投递；SettingsScreen 构造 SettingsPageFocus 并把三者传给概览页与各二级页渲染函数；settingsPageFocusTarget 统一二级页焦点目标经 onFocusChanged 记录实际焦点状态并接入 initialFocusGroup，不持有页面状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import com.liyifan.oneframe.domain.AppIconStyle
import com.liyifan.oneframe.domain.AppLanguage
import com.liyifan.oneframe.domain.AppSettings
import com.liyifan.oneframe.domain.AppThemeId
import com.liyifan.oneframe.domain.PlayerOrientationOption
import com.liyifan.oneframe.domain.SpeedApplyScope
import com.liyifan.oneframe.domain.SubtitleBackground
import com.liyifan.oneframe.domain.SubtitlePosition
import com.liyifan.oneframe.domain.SubtitleSize
import com.liyifan.oneframe.domain.SubtitleTextColor
import com.liyifan.oneframe.ui.components.initialFocusGroup
import com.liyifan.oneframe.update.UpdateManager

internal data class SettingsScreenState(
    val settings: AppSettings,
    val systemDark: Boolean,
    val updateManager: UpdateManager?,
    val tagCount: Int?,
    val hiddenCount: Int?,
    val libraryBackupEnabled: Boolean,
    val pendingBackupImport: PendingBackupImport?,
    val backupImportInProgress: Boolean,
    val settingsBackupBusy: Boolean,
    val libraryBackupBusy: Boolean,
    val settingsBackupOperation: SettingsBackupOperation?,
    val libraryBackupOperation: SettingsBackupOperation?,
    val thumbnailCacheState: ThumbnailCacheUiState,
    val libraryStatsState: LibraryStatsUiState?,
    val missingMediaControls: MissingMediaControls?,
    val resetControls: SettingsResetControls,
    val notificationsEnabled: Boolean,
    val appIconApplying: Boolean,
)

internal data class SettingsActions(
    val onBack: () -> Unit,
    val onThemeSelect: (AppThemeId) -> Unit,
    val onFollowSystemThemeChange: (Boolean) -> Unit,
    val onFontScaleSelect: (Float) -> Unit,
    val onAppIconStyleSelect: (AppIconStyle) -> Unit,
    val onDoubleTapStepSelect: (Long) -> Unit,
    val onGestureHorizontalSeekChange: (Boolean) -> Unit,
    val onGestureDoubleTapSeekChange: (Boolean) -> Unit,
    val onGestureLongPressSpeedChange: (Boolean) -> Unit,
    val onHapticsEnabledChange: (Boolean) -> Unit,
    val onResumeRewindSecondsSelect: (Int) -> Unit,
    val onLongPressSpeedChange: (Float) -> Unit,
    val onSpeedScopeSelect: (SpeedApplyScope) -> Unit,
    val onPlayerOrientationSelect: (PlayerOrientationOption) -> Unit,
    val onPreferredAudioLanguageSelect: (String) -> Unit,
    val onPreferredSubtitleLanguageSelect: (String) -> Unit,
    val onAppLanguageSelect: (AppLanguage) -> Unit,
    val onKeepScreenOnChange: (Boolean) -> Unit,
    val onBackgroundPlaybackChange: (Boolean) -> Unit,
    val onIncognitoPlaybackChange: (Boolean) -> Unit,
    val onAutoPipEnabledChange: (Boolean) -> Unit,
    val onAutoPlayNextChange: (Boolean) -> Unit,
    val onPersistentPlayerChromeChange: (Boolean) -> Unit,
    val onAbRepeatEnabledChange: (Boolean) -> Unit,
    val onSubtitleSizeSelect: (SubtitleSize) -> Unit,
    val onSubtitlePositionSelect: (SubtitlePosition) -> Unit,
    val onSubtitleBackgroundSelect: (SubtitleBackground) -> Unit,
    val onSubtitleTextColorSelect: (SubtitleTextColor) -> Unit,
    val onOfflineModeChange: (Boolean) -> Unit,
    val onTagsClick: () -> Unit,
    val onHiddenClick: () -> Unit,
    val onAboutClick: () -> Unit,
    val onExportSettings: () -> Unit,
    val onImportSettings: () -> Unit,
    val onExportLibrary: () -> Unit,
    val onImportLibrary: () -> Unit,
    val onConfirmPendingBackupImport: () -> Unit,
    val onDismissPendingBackupImport: () -> Unit,
    val onClearThumbnailCache: () -> Unit,
    val onRetryThumbnailCache: () -> Unit,
    val onOpenNotificationSettings: () -> Unit,
)

internal class SettingsPageFocus(
    val subPageFocusRequester: FocusRequester,
    val subPageFocusStates: SnapshotStateMap<SettingsPage, Boolean>,
    val resetTriggerRequester: FocusRequester,
    val missingScanTriggerRequester: FocusRequester,
    val settingsImportTriggerRequester: FocusRequester,
    val libraryImportTriggerRequester: FocusRequester,
)

internal fun Modifier.settingsPageFocusTarget(
    page: SettingsPage,
    focus: SettingsPageFocus,
): Modifier = fillMaxWidth()
    .onFocusChanged { focus.subPageFocusStates[page] = it.hasFocus }
    .initialFocusGroup(focus.subPageFocusRequester)
