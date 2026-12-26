/*
[INPUT]: 依赖 Compose foundation（Box/Column/Spacer/verticalScroll/rememberScrollState/padding/consumeWindowInsets/fillMaxSize/fillMaxWidth/widthIn/height/WindowInsets）、Material3.Text、runtime.Composable、ui.res（pluralStringResource、stringResource）、ui.unit.dp、ui.focus.focusRequester、ui.semantics（paneTitle 无关）；依赖 domain（MediaScanProgress、MediaScanStage、ImportError）、ui.components（DelayedLoadingIndicator、AppLinearProgress、AppSecondaryButton、AppPrimaryButton、AppTextButton、EmptyState）、ui.theme（appDesignPalette、AppIcons、AppLayout、AppSize、AppSpacing、AppTextStyles）；依赖同包 ImportProgress、importProgressFraction、ImportBodyContext、ImportProgressLabel 由派生层传入
[OUTPUT]: 导出 internal scanProgressText 与 importErrorMessageText；文件内私有 ImportLoadingState（扫描/无目录树导入加载态）、ImportingWithoutTreeProgress、ImportScanErrorState（扫描失败空态 ErrorOutline）、ImportScanCancelledState（扫描取消空态 Info）、ImportNoMediaState 与 ImportNoMediaAction（无媒体空态及受限访问双动作）
[POS]: ui/importflow 的导入页全屏状态层。ImportContentBody 按加载/错误/取消/空态分发到这些可组合函数；全屏状态经 safeDrawing padding 消费并垂直滚动，不叠加 imePadding。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.importflow

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.MediaScanProgress
import com.liyifan.oneframe.domain.MediaScanStage
import com.liyifan.oneframe.ui.components.AppLinearProgress
import com.liyifan.oneframe.ui.components.AppPrimaryButton
import com.liyifan.oneframe.ui.components.AppSecondaryButton
import com.liyifan.oneframe.ui.components.AppTextButton
import com.liyifan.oneframe.ui.components.DelayedLoadingIndicator
import com.liyifan.oneframe.ui.components.EmptyState
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppLayout
import com.liyifan.oneframe.ui.theme.AppSize
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.appDesignPalette

@Composable
internal fun scanProgressText(progress: MediaScanProgress): String {
    val resId = when (progress.stage) {
        MediaScanStage.VIDEO -> R.plurals.import_scanning_video_progress
        MediaScanStage.AUDIO -> R.plurals.import_scanning_audio_progress
    }
    return pluralStringResource(resId, progress.scannedCount, progress.scannedCount)
}

@Composable
internal fun importErrorMessageText(error: ImportError): String = when (error) {
    is ImportError.ScanFailed -> stringResource(R.string.import_error_scan_failed_format)
    is ImportError.ImportFailed -> stringResource(R.string.import_error_import_failed_format)
}

@Composable
internal fun ImportLoadingState(context: ImportBodyContext) {
    val input = context.input
    val derived = context.derived
    val actions = input.actions
    val padding = context.insets.padding
    val importingWithoutTree = derived.importingWithoutTree
    val importProgressLabel = derived.importProgressLabel
    val importProgress = derived.importProgress
    val scanProgress = derived.scanProgress
    val initialFocusRequester = derived.initialFocusRequester
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            DelayedLoadingIndicator()
            Spacer(Modifier.height(AppSpacing.blockGap))
            val loadingLabel = when {
                importingWithoutTree -> importProgressLabel ?: stringResource(R.string.import_importing)
                scanProgress != null -> scanProgressText(scanProgress)
                else -> stringResource(R.string.import_scanning)
            }
            Text(
                text = loadingLabel,
                style = AppTextStyles.body,
                color = appDesignPalette.textSecondary,
            )
            if (importingWithoutTree) {
                ImportingWithoutTreeProgress(
                    label = loadingLabel,
                    importProgress = importProgress,
                    onCancelImport = actions.onCancelImport,
                )
            }
            if (input.uiState.isLoading) {
                Spacer(Modifier.height(AppSpacing.blockGap))
                AppSecondaryButton(
                    text = stringResource(R.string.import_cancel_scan),
                    onClick = actions.onCancelScan,
                    modifier = Modifier.focusRequester(initialFocusRequester),
                )
            }
        }
    }
}

@Composable
private fun ImportingWithoutTreeProgress(
    label: String,
    importProgress: ImportProgress?,
    onCancelImport: () -> Unit,
) {
    Spacer(Modifier.height(AppSpacing.blockGap))
    AppLinearProgress(
        fraction = importProgressFraction(
            completedFolders = importProgress?.completedFolders ?: 0,
            totalFolders = importProgress?.totalFolders ?: 0,
        ),
        contentDescription = label,
        modifier = Modifier
            .widthIn(max = AppLayout.singleColumnMaxWidth)
            .padding(horizontal = AppSpacing.screenHorizontal),
    )
    Spacer(Modifier.height(AppSpacing.blockGap))
    AppSecondaryButton(
        text = stringResource(R.string.import_cancel_import),
        onClick = onCancelImport,
    )
}

@Composable
internal fun importFullScreenScrollModifier(insets: ImportBodyInsets): Modifier {
    val padding = insets.padding
    return Modifier
        .fillMaxSize()
        .consumeWindowInsets(padding)
        .verticalScroll(rememberScrollState())
        .padding(
            start = insets.safeStart,
            end = insets.safeEnd,
            top = padding.calculateTopPadding(),
            bottom = padding.calculateBottomPadding(),
        )
        .padding(bottom = AppLayout.screenBottom)
}

@Composable
internal fun ImportScanErrorState(context: ImportBodyContext) {
    val derived = context.derived
    val insets = context.insets
    val actions = context.input.actions
    Box(
        modifier = importFullScreenScrollModifier(insets),
        contentAlignment = Alignment.Center,
    ) {
        EmptyState(
            icon = AppIcons.ErrorOutline,
            title = stringResource(R.string.import_scan_failed_title),
            description = derived.errorMessageText.orEmpty(),
            action = {
                AppPrimaryButton(
                    text = stringResource(R.string.import_retry),
                    onClick = actions.onRefresh,
                    modifier = Modifier.focusRequester(derived.initialFocusRequester),
                )
            },
        )
    }
}

@Composable
internal fun ImportScanCancelledState(context: ImportBodyContext) {
    val derived = context.derived
    val insets = context.insets
    val actions = context.input.actions
    Box(
        modifier = importFullScreenScrollModifier(insets),
        contentAlignment = Alignment.Center,
    ) {
        EmptyState(
            icon = AppIcons.Info,
            title = stringResource(R.string.import_scan_cancelled_title),
            description = stringResource(R.string.import_scan_cancelled_description),
            action = {
                AppPrimaryButton(
                    text = stringResource(R.string.import_rescan),
                    onClick = actions.onRefresh,
                    modifier = Modifier.focusRequester(derived.initialFocusRequester),
                )
            },
        )
    }
}

@Composable
internal fun ImportNoMediaState(context: ImportBodyContext) {
    val derived = context.derived
    val insets = context.insets
    val limitedAccess = context.input.limitedAccess
    val actions = context.input.actions
    val initialFocusRequester = derived.initialFocusRequester
    Box(
        modifier = importFullScreenScrollModifier(insets),
        contentAlignment = Alignment.Center,
    ) {
        EmptyState(
            icon = if (limitedAccess) AppIcons.WarningAmber else AppIcons.FolderOpen,
            title = stringResource(R.string.import_no_media_title),
            description = stringResource(
                if (limitedAccess) {
                    R.string.import_no_media_limited_description
                } else {
                    R.string.import_no_media_description
                },
            ),
            action = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (limitedAccess) {
                        AppPrimaryButton(
                            text = stringResource(R.string.import_select_more_videos),
                            onClick = actions.onRequestMoreAccess,
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(initialFocusRequester),
                        )
                        Spacer(Modifier.height(AppSpacing.tightGap))
                        AppTextButton(
                            onClick = actions.onOpenSettings,
                            modifier = Modifier.heightIn(min = AppSize.TouchTarget),
                        ) {
                            Text(
                                text = stringResource(R.string.import_go_to_settings),
                                color = appDesignPalette.textSecondary,
                            )
                        }
                    } else {
                        AppPrimaryButton(
                            text = stringResource(R.string.import_rescan),
                            onClick = actions.onRefresh,
                            modifier = Modifier.focusRequester(initialFocusRequester),
                        )
                    }
                }
            },
        )
    }
}
