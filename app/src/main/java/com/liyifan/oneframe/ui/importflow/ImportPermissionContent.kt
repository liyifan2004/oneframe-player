/*
[INPUT]: 依赖 Compose foundation（layout、verticalScroll、rememberScrollState、padding、consumeWindowInsets、WindowInsets.safeDrawing、LocalLayoutDirection）、Material3.Scaffold、runtime.Composable、ui.res.stringResource 与 R.string 导入权限资源；依赖 ui.components（AppTopBar、EmptyState、AppPrimaryButton、AppSecondaryButton、AppStatusBanner、AppStatusBannerOptions、AppStatusBannerTone、rememberInitialScreenFocusRequester）、ui.theme（appDesignPalette、AppIcons、AppLayout、AppSpacing）、同包 importStatusLiveRegion
[OUTPUT]: 导出 internal PermissionContent（权限引导 Scaffold：safeDrawing 内边距、可滚动内容、paneTitle 与退出返回）；文件内私有 PermissionActions、PermissionEmptyState 与 PermissionStatusBanner
[POS]: ui/importflow 的权限引导页面层。ImportRoute 在未授权时渲染 PermissionContent；永久拒绝使用 EmptyState ErrorOutline 与 AppStatusBanner Error 档并主操作去系统设置，软拒绝使用 Warning 档；与 ImportContent 同级但独立文件。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.importflow

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.components.AppPrimaryButton
import com.liyifan.oneframe.ui.components.AppSecondaryButton
import com.liyifan.oneframe.ui.components.AppStatusBanner
import com.liyifan.oneframe.ui.components.AppStatusBannerOptions
import com.liyifan.oneframe.ui.components.AppStatusBannerTone
import com.liyifan.oneframe.ui.components.AppTopBar
import com.liyifan.oneframe.ui.components.EmptyState
import com.liyifan.oneframe.ui.components.rememberInitialScreenFocusRequester
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppLayout
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

private data class PermissionActions(
    val onBack: () -> Unit,
    val onRequestPermission: () -> Unit,
    val onOpenSettings: () -> Unit,
)

@Composable
internal fun PermissionContent(
    permanentlyDenied: Boolean,
    deniedOnce: Boolean,
    onBack: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val palette = appDesignPalette
    val initialFocusRequester = rememberInitialScreenFocusRequester(
        isReady = true,
        key = "permission",
    )
    val pageTitle = stringResource(R.string.import_title)
    Scaffold(
        modifier = Modifier
            .semantics { paneTitle = pageTitle },
        containerColor = palette.bg,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            AppTopBar(title = pageTitle, onBack = onBack)
        },
    ) { padding ->
        val layoutDirection = LocalLayoutDirection.current
        val safeStart = padding.calculateStartPadding(layoutDirection)
        val safeEnd = padding.calculateEndPadding(layoutDirection)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(padding)
                .verticalScroll(rememberScrollState())
                .padding(
                    start = safeStart,
                    end = safeEnd,
                    top = padding.calculateTopPadding(),
                    bottom = padding.calculateBottomPadding(),
                )
                .padding(bottom = AppLayout.screenBottom),
            contentAlignment = Alignment.Center,
        ) {
            PermissionEmptyState(
                permanentlyDenied = permanentlyDenied,
                deniedOnce = deniedOnce,
                initialFocusRequester = initialFocusRequester,
                actions = PermissionActions(
                    onBack = onBack,
                    onRequestPermission = onRequestPermission,
                    onOpenSettings = onOpenSettings,
                ),
            )
        }
    }
}

@Composable
private fun PermissionEmptyState(
    permanentlyDenied: Boolean,
    deniedOnce: Boolean,
    initialFocusRequester: FocusRequester,
    actions: PermissionActions,
) {
    EmptyState(
        icon = if (permanentlyDenied) AppIcons.ErrorOutline else AppIcons.Lock,
        title = stringResource(R.string.import_permission_title),
        description = stringResource(R.string.import_permission_description),
        modifier = Modifier.widthIn(max = AppLayout.singleColumnMaxWidth),
        action = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (permanentlyDenied) {
                    PermissionStatusBanner(
                        message = stringResource(R.string.import_permission_denied_message),
                        tone = AppStatusBannerTone.Error,
                    )
                    Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
                    AppPrimaryButton(
                        text = stringResource(R.string.import_open_system_settings),
                        onClick = actions.onOpenSettings,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(initialFocusRequester),
                    )
                } else {
                    if (deniedOnce) {
                        PermissionStatusBanner(
                            message = stringResource(R.string.import_permission_denied_soft_message),
                            tone = AppStatusBannerTone.Warning,
                        )
                        Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
                    }
                    AppPrimaryButton(
                        text = stringResource(R.string.import_allow_media_access),
                        onClick = actions.onRequestPermission,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(initialFocusRequester),
                    )
                }
                Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
                AppSecondaryButton(
                    text = stringResource(R.string.import_permission_skip),
                    onClick = actions.onBack,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    )
}

@Composable
private fun PermissionStatusBanner(
    message: String,
    tone: AppStatusBannerTone,
) {
    AppStatusBanner(
        title = stringResource(R.string.import_permission_needed_title),
        modifier = Modifier
            .fillMaxWidth()
            .importStatusLiveRegion(),
        options = AppStatusBannerOptions(
            message = message,
            tone = tone,
        ),
    )
}
