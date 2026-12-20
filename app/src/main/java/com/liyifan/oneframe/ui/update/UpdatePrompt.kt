/*
[INPUT]: 依赖 android.Manifest、android.content.（Context/Intent）、android.content.pm.PackageManager、android.net.Uri、android.os.Build、android.provider.Settings、androidx.core.content.ContextCompat、Compose Material3（Surface、Text、MaterialTheme、TextFieldDefaults.MinHeight）、Compose runtime（DisposableEffect）、foundation（layout、FlowRow、focusable、interaction.MutableInteractionSource、verticalScroll、rememberScrollState、imePadding）、ui.res.stringResource、ui.semantics（LiveRegionMode、contentDescription、heading、liveRegion、stateDescription）、lifecycle-runtime-compose（LifecycleResumeEffect、collectAsStateWithLifecycle）、ui.components（AppLinearProgress、AppPrimaryButton、AppSecondaryButton、AppAlertDialog、AlertDialogInitialFocus、AppTextButton、AppFocusIconButton、initialFocusGroup、appFocusRing、appTopBarHeight、appTopSafeInsets、rememberTelevisionOrKeyboardInput）、ui.focus（FocusDirection、FocusRequester、focusRequester、onFocusChanged）、ui.platform（LocalContext、LocalDensity、LocalFocusManager）、ui.settings.LocalAppSettingsRepository、ui.navigation（AppTopBarObstruction、CurrentAppRoute、Routes）、ui.player（PipModeState、launchAppInitiatedExternalActivity、markAppInitiatedExternalIntent）、update.UpdateManager/UpdateUiState/shouldShowPrompt/isSkippedUpdate/readyUpdateNeedsInstallPermission/canCancelAutoDownload/UpdateRetryNetworkAction/resolveUpdateRetryNetworkAction/shouldShowUpdateNotificationPermissionGuide、ui.theme（含 tabular）、同包 localizedUpdateError 与 R.string.update_* 资源；焦点控件复用 ui.components 的 AppTextButton、AppFocusIconButton
[OUTPUT]: 导出 LocalUpdateManager、UpdateLifecycleEffect、UpdatePromptHost（就绪+错误优先展示错误文案）（按 shouldShowPrompt 决定可见性，提供立即更新/去开启安装权限、稍后、忽略此版本与忽略确认，忽略与稍后按钮经 FlowRow 按 8dp 控件间距自动换行适配大字号窄屏，权限未开启返回后提示仍未授权，正文限高 dialogMaxHeight 并可滚动且 imePadding 避让软键盘保持按钮可达，正文保留单一 liveRegion 语义，标题 heading 语义，忽略确认经 skipTriggerRequester 归还焦点）、UpdateStatusBannerHost（Android 13+ 未授予通知权限且正在下载或等待 Wi-Fi 时在横幅内展示「播放与更新通知共用权限、下载继续但通知不显示」说明与「开启通知」入口，经 markAppInitiatedExternalIntent + launchAppInitiatedExternalActivity(suppressPause = false) 打开系统通知设置并以应用详情设置回退，读取 CurrentAppRoute.route 按路由精确计算顶栏偏移（播放页 Routes.PLAYER 或 player/ 路由经 resolveGlobalBannerVisible 隐藏横幅避免遮挡视频画面与拦截点击）：Search 含顶栏与按当前字体倍率及 labelMedium/bodyMedium 行高动态计算的搜索输入框高度、Folder 含副标题顶栏、该页第二操作行高度与读取 AppTopBarObstruction.extraHeightDp 的搜索展开/多选操作栏动态遮挡高度（仅目录路由叠加且负值按 0 处理）、Tags 等带副标题页按 appTopBarHeight(hasSubtitle = true)、普通页按 hasSubtitle = false，再叠加 appTopSafeInsets 状态栏安全区（TV 顶部过扫描已含其中、偏移规则不再重复叠加），无定时自动收起、可手动关闭且 TV/键盘下关闭前先 moveFocus 归还应用内容焦点、状态变化重新显示，消息与操作区上下/FlowRow（纵向间距 8dp）排版适配窄屏与 2.0× 字体，就绪横幅缺安装权限时切换「去开启安装权限」按钮、安装权限说明与 stateDescription，等待 Wi-Fi 提供经确认的移动网络下载与「取消自动下载」，下载中也提供「取消自动下载」，横幅容器使用 surfaceElevated 底色与留白分层、无非交互外框，下载进度条带「更新下载进度」contentDescription 与已下载百分比 stateDescription）、UpdateSettingsCard（Android 13+ 未授予通知权限且非离线时展示播放与更新同权说明、下载继续但通知不显示的提示与「开启通知」按钮，经 markAppInitiatedExternalIntent + launchAppInitiatedExternalActivity(suppressPause = false) 跳系统通知设置并随生命周期恢复刷新权限状态，状态文案仅在全局横幅不可见时启用 liveRegion 避免双节点重复播报、需安装权限时显示安装权限说明并以「去开启安装权限」按钮与 stateDescription 进入授权、就绪版本被忽略时优先显示取消忽略入口、AppLinearProgress 默认高对比轨道/分隔带下载进度条（带更新下载进度 contentDescription 与百分比 stateDescription）与百分比等宽数字、检查更新按钮保持动作名并以 stateDescription 说明忙碌状态、等待 Wi-Fi 采用被动状态行加移动数据下载/取消自动下载按钮并弹移动数据确认、自动下载中提供取消自动下载按钮、仅离线模式展示离线影响说明与「去关闭离线模式」按钮（经 LocalAppSettingsRepository.setOfflineMode(false) 与 UpdateManager.setOfflineMode(false) 同步关闭）；已忽略版本取消忽略按钮；无可用操作时保留可聚焦状态行供 Updates 页与 About 页首屏初始焦点落在卡内，操作恢复可聚焦且卡内保持焦点时重新请求焦点到操作区）、updateBannerRouteChrome/updateBannerSearchInputHeight/updateBannerFolderActionRowHeight/updateBannerTopOffset 路由偏移纯规则与 resolveGlobalBannerVisible（播放页隐藏全局横幅）纯规则、isCancelledDownloadOffer 与 updateSettingsCardHasFocusableAction 纯规则、rememberUpdateUiState 组合观察助手；取消自动下载统一调用 UpdateManager.cancelWaitingDownload 清除等待/下载状态；isCancelledDownloadOffer 识别已取消待重新下载状态，横幅与设置卡统一显示已取消文案并提供「重新下载」调用 retryDownload；
[POS]: ui/update 的更新提示与设置展示组件。所有更新错误提示采用中性 textSecondary/surface 样式（横幅错误图标与设置卡错误状态文字为 textSecondary，不使用错误红），横幅与设置卡经 DisposableEffect 在离开组合时调用 UpdateManager.clearTransientError 自动清除瞬时网络/下载与不兼容提示，关闭横幅时同步清除；全局横幅固定在当前路由顶栏实际结构（含按字体倍率动态计算的搜索输入框、目录副标题顶栏、第二操作行与经 AppTopBarObstruction.extraHeightDp 读取的搜索展开/多选操作栏动态高度、带副标题页）之下避免遮挡返回/搜索/输入框/导入，搜索输入框行高先以 fontScale=1f 的 Density 取未缩放基准 dp 再交 updateBannerSearchInputHeight 统一乘一次字体倍率，TV 顶部过扫描仅由 appTopSafeInsets 提供一次；全局横幅在播放页（Routes.PLAYER 或 player/ 路由）隐藏避免叠加视频画面与拦截点击，DisposableEffect 仍随路由变化清理瞬时错误；更新状态同一时刻只由横幅或设置卡之一播报。状态横幅 liveRegion 仅挂在阶段消息 Text（下载百分比单独文本不播报）；两处进度条经 contentDescription/stateDescription 向 TalkBack 提供更新下载上下文与进度；错误重试先经 resolveUpdateRetryNetworkAction 区分无网络（直接调用 retryDownload 写入网络不可用错误、不弹移动数据确认）、不计费网络（立即重试）与计费网络（先经移动网络确认弹窗，经确认才 requireUnmetered=false 立即下载）；就绪与错误并存时弹窗正文与全局横幅、设置卡状态优先展示错误文案（多段正文经 update_prompt_with_*_format 与 update_banner_error_with_ready_permission_format 中英占位符资源本地化拼接，避免代码内手工换行符），横幅错误操作转为安装；MainActivity 注入 LocalUpdateManager、驱动前台检查并在应用内弹出一键更新提示（经 AppAlertDialog 包装，正文限高可滚动并 imePadding）；忽略此版本先弹 AppAlertDialog 确认（确认按钮用 accent 主色而非危险红，仅删除/移除等不可逆操作使用 error），就绪或可用版本被忽略后设置卡均显示取消忽略并重新检查入口，手动检查清除忽略；就绪版本缺少安装权限时设置卡显示说明与去开启安装权限按钮；等待 Wi-Fi 与自动下载中均可取消自动下载；等待 Wi-Fi 时默认继续等待，使用移动网络下载前弹确认说明可能产生流量费用；设置页与关于页通过 UpdateSettingsCard 显示当前版本、检查/下载进度与手动检查/安装入口，关于页显式保持 statusFocusableWhenDisabled = true 可聚焦状态行；状态错误文案经 localizedUpdateError 优先按结构化 errorKind 映射当前语言资源；全部文案取自 strings_update 资源（含多段正文占位符格式）。打开系统通知设置与应用详情回退两处单向外部跳转均以 launchAppInitiatedExternalActivity(suppressPause = false) 启动：仅经 markAppInitiatedExternalIntent 与守卫标记抑制自动画中画，不抑制后台暂停，避免从播放器进入更新提示后点跳转关闭后台播放仍继续播放；双回退均失败时清除抑制标记。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.update

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.components.AlertDialogInitialFocus
import com.liyifan.oneframe.ui.components.AppAlertDialog
import com.liyifan.oneframe.ui.components.AppCardContainer
import com.liyifan.oneframe.ui.components.AppFocusIconButton
import com.liyifan.oneframe.ui.components.AppLinearProgress
import com.liyifan.oneframe.ui.components.AppPrimaryButton
import com.liyifan.oneframe.ui.components.AppSecondaryButton
import com.liyifan.oneframe.ui.components.AppTextButton
import com.liyifan.oneframe.ui.components.appFocusRing
import com.liyifan.oneframe.ui.components.appTopBarHeight
import com.liyifan.oneframe.ui.components.appTopSafeInsets
import com.liyifan.oneframe.ui.components.initialFocusGroup
import com.liyifan.oneframe.ui.components.rememberTelevisionOrKeyboardInput
import com.liyifan.oneframe.ui.navigation.AppTopBarObstruction
import com.liyifan.oneframe.ui.navigation.CurrentAppRoute
import com.liyifan.oneframe.ui.navigation.Routes
import com.liyifan.oneframe.ui.player.PipModeState
import com.liyifan.oneframe.ui.player.launchAppInitiatedExternalActivity
import com.liyifan.oneframe.ui.player.markAppInitiatedExternalIntent
import com.liyifan.oneframe.ui.settings.LocalAppSettingsRepository
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppLayout
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.MotionDuration
import com.liyifan.oneframe.ui.theme.MotionEasing
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appColors
import com.liyifan.oneframe.ui.theme.tabular
import com.liyifan.oneframe.update.UpdateGlobalBannerKind
import com.liyifan.oneframe.update.UpdateManager
import com.liyifan.oneframe.update.UpdateRetryNetworkAction
import com.liyifan.oneframe.update.UpdateUiState
import com.liyifan.oneframe.update.canCancelAutoDownload
import com.liyifan.oneframe.update.isSkippedUpdate
import com.liyifan.oneframe.update.readyUpdateNeedsInstallPermission
import com.liyifan.oneframe.update.resolveGlobalUpdateBanner
import com.liyifan.oneframe.update.resolveUpdateRetryNetworkAction
import com.liyifan.oneframe.update.shouldAnnounceUpdateStatusInCard
import com.liyifan.oneframe.update.shouldShowPrompt
import com.liyifan.oneframe.update.shouldShowUpdateNotificationPermissionGuide
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlin.math.roundToInt

val LocalUpdateManager = staticCompositionLocalOf<UpdateManager?> { null }

@Composable
fun UpdateLifecycleEffect(updateManager: UpdateManager) {
    LifecycleResumeEffect(updateManager) {
        updateManager.onHostResumed()
        onPauseOrDispose { updateManager.onHostPaused() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UpdatePromptHost(updateManager: UpdateManager) {
    val state by updateManager.state.collectAsStateWithLifecycle()
    var skipConfirmVersion by rememberSaveable { mutableStateOf<String?>(null) }
    val skipTriggerRequester = remember { FocusRequester() }
    var permissionRequested by rememberSaveable { mutableStateOf(false) }
    var returnedFromPermission by rememberSaveable { mutableStateOf(false) }
    val readyVersion = state.readyVersionName
    LaunchedEffect(readyVersion) {
        permissionRequested = false
        returnedFromPermission = false
    }
    LifecycleResumeEffect(updateManager) {
        if (permissionRequested) returnedFromPermission = true
        onPauseOrDispose {}
    }
    if (readyVersion == null) return
    val dismissedVersion = if (state.promptDismissed) readyVersion else null
    if (!shouldShowPrompt(
            readyVersion = readyVersion,
            dismissedVersion = dismissedVersion,
            skippedVersion = state.skippedVersion,
            suspended = state.promptSuspended,
        )
    ) {
        return
    }
    AppAlertDialog(
        onDismissRequest = updateManager::dismissPrompt,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = appColors.surfaceElevated,
        titleContentColor = appColors.textPrimary,
        textContentColor = appColors.textSecondary,
        title = {
            Text(
                text = stringResource(R.string.update_new_version_ready, readyVersion),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
        },
        text = {
            val baseText = if (state.needsInstallPermission) {
                stringResource(R.string.update_prompt_needs_permission)
            } else {
                stringResource(R.string.update_prompt_ready)
            }
            val errorText = if (state.hasError) localizedUpdateError(state) else null
            val permissionStillMissing = state.needsInstallPermission &&
                permissionRequested &&
                returnedFromPermission
            val permissionStillMissingText = stringResource(R.string.update_prompt_permission_still_missing)
            val promptText = when {
                errorText != null && permissionStillMissing -> stringResource(
                    R.string.update_prompt_with_error_and_permission_missing_format,
                    baseText,
                    errorText,
                    permissionStillMissingText,
                )
                errorText != null -> stringResource(
                    R.string.update_prompt_with_error_format,
                    baseText,
                    errorText,
                )
                permissionStillMissing -> stringResource(
                    R.string.update_prompt_with_permission_missing_format,
                    baseText,
                    permissionStillMissingText,
                )
                else -> baseText
            }
            Column(
                modifier = Modifier
                    .heightIn(max = AppLayout.dialogMaxHeight)
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
            ) {
                Text(
                    text = promptText,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        },
        confirmButton = {
            val confirmStateDescription = if (state.needsInstallPermission) {
                stringResource(R.string.update_install_permission_state)
            } else {
                stringResource(R.string.update_install_version_state, readyVersion)
            }
            AppTextButton(
                onClick = {
                    if (state.needsInstallPermission) {
                        permissionRequested = true
                    }
                    updateManager.startInstall()
                },
                modifier = Modifier.semantics {
                    stateDescription = confirmStateDescription
                },
            ) {
                Text(
                    text = stringResource(
                        if (state.needsInstallPermission) {
                            R.string.update_open_install_permission
                        } else {
                            R.string.update_now
                        },
                    ),
                    color = appColors.accent,
                )
            }
        },
        dismissButton = {
            val skipStateDescription = stringResource(R.string.update_skip_version_state)
            val laterStateDescription = stringResource(R.string.update_later_state)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
            ) {
                AppTextButton(
                    onClick = { skipConfirmVersion = readyVersion },
                    modifier = Modifier
                        .focusRequester(skipTriggerRequester)
                        .semantics {
                            stateDescription = skipStateDescription
                        },
                ) {
                    Text(
                        text = stringResource(R.string.update_skip_version),
                        color = appColors.textSecondary,
                    )
                }
                AppTextButton(
                    onClick = updateManager::dismissPrompt,
                    modifier = Modifier.semantics { stateDescription = laterStateDescription },
                ) {
                    Text(
                        text = stringResource(R.string.update_later),
                        color = appColors.textSecondary,
                    )
                }
            }
        },
    )
    if (skipConfirmVersion == readyVersion) {
        AppAlertDialog(
            onDismissRequest = { skipConfirmVersion = null },
            initialFocus = AlertDialogInitialFocus.DISMISS,
            returnFocusRequester = skipTriggerRequester,
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = appColors.surfaceElevated,
            titleContentColor = appColors.textPrimary,
            textContentColor = appColors.textSecondary,
            title = {
                Text(
                    text = stringResource(R.string.update_skip_confirm_title),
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
                        text = stringResource(R.string.update_skip_confirm_message, readyVersion),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            },
            confirmButton = {
                AppTextButton(
                    onClick = {
                        skipConfirmVersion = null
                        updateManager.skipCurrentVersion()
                    },
                ) {
                    Text(
                        text = stringResource(R.string.update_skip_confirm_action),
                        color = appColors.accent,
                    )
                }
            },
            dismissButton = {
                AppTextButton(onClick = { skipConfirmVersion = null }) {
                    Text(
                        text = stringResource(R.string.update_cancel),
                        color = appColors.textSecondary,
                    )
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateStatusBannerHost(updateManager: UpdateManager?) {
    if (updateManager == null) return
    val state by updateManager.state.collectAsStateWithLifecycle()
    val kind = resolveGlobalUpdateBanner(state)
    val currentRoute = CurrentAppRoute.route
    DisposableEffect(currentRoute) {
        onDispose { updateManager.clearTransientError() }
    }
    val normalTopBarHeight = appTopBarHeight(hasSubtitle = false)
    val subtitledTopBarHeight = appTopBarHeight(hasSubtitle = true)
    val density = LocalDensity.current
    // toDp() 会按当前 fontScale 缩放 sp；先以 fontScale=1f 取未缩放基准行高，交由纯规则统一乘一次字体倍率。
    val baseTextDensity = Density(density.density, fontScale = 1f)
    val searchInputHeight = updateBannerSearchInputHeight(
        fieldMinHeight = TextFieldDefaults.MinHeight,
        fontScale = density.fontScale,
        labelLineHeight = with(baseTextDensity) {
            MaterialTheme.typography.labelMedium.lineHeight.toDp()
        },
        inputLineHeight = with(baseTextDensity) {
            MaterialTheme.typography.bodyMedium.lineHeight.toDp()
        },
        fieldVerticalPadding = Spacing.s8,
        containerVerticalPadding = Spacing.s8,
    )
    val folderActionRowHeight = updateBannerFolderActionRowHeight(
        iconButtonSize = AppComponentTokens.IconButtonSize,
        bottomGap = Spacing.s4,
    )
    val folderObstructionHeight = AppTopBarObstruction.extraHeightDp.dp
    val bannerTopOffset = updateBannerTopOffset(
        route = currentRoute,
        normalTopBarHeight = normalTopBarHeight,
        subtitledTopBarHeight = subtitledTopBarHeight,
        searchInputHeight = searchInputHeight,
        folderActionRowHeight = folderActionRowHeight,
        folderObstructionHeight = folderObstructionHeight,
    )
    val cancelAutoDownload: () -> Unit = updateManager::cancelWaitingDownload
    val context = LocalContext.current
    val notificationPermissionGranted = rememberUpdateNotificationPermissionGranted(context)
    val showNotificationPermissionHint = shouldShowUpdateNotificationPermissionGuide(
        sdkInt = Build.VERSION.SDK_INT,
        hasPermission = notificationPermissionGranted,
    ) &&
        (kind == UpdateGlobalBannerKind.DOWNLOADING || kind == UpdateGlobalBannerKind.WAITING_WIFI)
    val focusManager = LocalFocusManager.current
    val televisionOrKeyboardInput = rememberTelevisionOrKeyboardInput()
    val bannerActionFocusRequester = remember { FocusRequester() }
    val currentKey = kind?.let { bannerKey(it, state) }
    var dismissedKey by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(currentKey) {
        if (currentKey == null) dismissedKey = null
    }
    val bannerKind = kind
    val visible = resolveGlobalBannerVisible(currentRoute, bannerKind) &&
        currentKey != null &&
        dismissedKey != currentKey
    var confirmMobileDownload by rememberSaveable { mutableStateOf(false) }
    var confirmMobileRetry by rememberSaveable { mutableStateOf(false) }
    if (confirmMobileDownload) {
        MobileDownloadConfirmDialog(
            versionName = state.availableVersionName.orEmpty(),
            onConfirm = {
                confirmMobileDownload = false
                updateManager.downloadOnCurrentNetwork()
            },
            onDismiss = { confirmMobileDownload = false },
            returnFocusRequester = bannerActionFocusRequester,
        )
    }
    if (confirmMobileRetry) {
        MobileDownloadConfirmDialog(
            versionName = state.availableVersionName.orEmpty(),
            onConfirm = {
                confirmMobileRetry = false
                updateManager.retryDownload(requireUnmetered = false)
            },
            onDismiss = { confirmMobileRetry = false },
            returnFocusRequester = bannerActionFocusRequester,
        )
    }
    val requestRetry: () -> Unit = {
        when (
            resolveUpdateRetryNetworkAction(
                hasNetworkConnection = updateManager.hasNetworkConnection(),
                onUnmeteredNetwork = updateManager.isOnUnmeteredNetwork(),
            )
        ) {
            UpdateRetryNetworkAction.START_NOW -> updateManager.retryDownload()
            UpdateRetryNetworkAction.CONFIRM_MOBILE_DATA -> confirmMobileRetry = true
            UpdateRetryNetworkAction.NETWORK_UNAVAILABLE -> updateManager.retryDownload()
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(appTopSafeInsets())
            .padding(top = bannerTopOffset)
            .padding(horizontal = AppLayout.screenHorizontal, vertical = Spacing.s8),
        contentAlignment = Alignment.TopCenter,
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(
                tween(MotionDuration.Comfortable, easing = MotionEasing.EmphasizedDecelerate),
            ) { -it } + fadeIn(tween(MotionDuration.Comfortable, easing = MotionEasing.EmphasizedDecelerate)),
            exit = slideOutVertically(
                tween(MotionDuration.Fast, easing = MotionEasing.EmphasizedAccelerate),
            ) { -it } + fadeOut(tween(MotionDuration.Fast, easing = MotionEasing.EmphasizedAccelerate)),
        ) {
            if (bannerKind != null) {
                UpdateStatusBanner(
                    kind = bannerKind,
                    state = state,
                    onRetry = requestRetry,
                    onInstall = updateManager::startInstall,
                    onDownloadOnMobile = { confirmMobileDownload = true },
                    onCancelAutoDownload = cancelAutoDownload,
                    actionFocusRequester = bannerActionFocusRequester,
                    onDismiss = {
                        if (televisionOrKeyboardInput) {
                            val moved = focusManager.moveFocus(FocusDirection.Previous) ||
                                focusManager.moveFocus(FocusDirection.Next)
                            if (!moved) focusManager.clearFocus()
                        }
                        updateManager.clearTransientError()
                        dismissedKey = currentKey
                    },
                    showNotificationPermissionHint = showNotificationPermissionHint,
                    onOpenNotificationSettings = { openUpdateNotificationSettings(context) },
                )
            }
        }
    }
}

/**
 * 全局横幅可见性纯规则：有横幅状态且当前不在播放页时可见。
 * 播放页承载全屏视频画面，横幅不得叠加其上遮挡画面或拦截点击。
 */
internal fun resolveGlobalBannerVisible(
    route: String?,
    kind: UpdateGlobalBannerKind?,
): Boolean {
    if (kind == null) return false
    if (route == Routes.PLAYER || route?.startsWith("player/") == true) return false
    return true
}

/** 全局横幅需避让的当前路由顶栏结构：搜索含输入框、目录含副标题顶栏与第二操作行、标签含副标题顶栏。 */
internal enum class UpdateBannerRouteChrome {
    SEARCH,
    FOLDER,
    SUBTITLED,
    DEFAULT,
}

internal fun updateBannerRouteChrome(route: String?): UpdateBannerRouteChrome = when {
    route == Routes.SEARCH -> UpdateBannerRouteChrome.SEARCH
    route == Routes.FOLDER || route?.startsWith("folder/") == true -> UpdateBannerRouteChrome.FOLDER
    route == Routes.TAGS -> UpdateBannerRouteChrome.SUBTITLED
    else -> UpdateBannerRouteChrome.DEFAULT
}

/**
 * 搜索页输入框总高度：上下容器内边距加输入框高度。
 * 输入框高度取字段最小高度与「上下字段内边距 + (标签行高 + 输入行高) × 字体倍率」两者较大值，
 * 保证 2.0× 字号下标签与输入双行撑高后横幅仍低于输入框底部。
 */
internal fun updateBannerSearchInputHeight(
    fieldMinHeight: Dp,
    fontScale: Float,
    labelLineHeight: Dp,
    inputLineHeight: Dp,
    fieldVerticalPadding: Dp,
    containerVerticalPadding: Dp,
): Dp {
    val safeFontScale = if (fontScale.isFinite()) fontScale.coerceAtLeast(1f) else 1f
    val textHeight = (labelLineHeight + inputLineHeight) * safeFontScale
    val fieldHeight = maxOf(fieldMinHeight, textHeight + fieldVerticalPadding * 2)
    return fieldHeight + containerVerticalPadding * 2
}

/** 目录页第二操作行高度：图标按钮触达尺寸加底部 s4 内边距。 */
internal fun updateBannerFolderActionRowHeight(iconButtonSize: Dp, bottomGap: Dp): Dp = iconButtonSize + bottomGap

/**
 * 横幅相对状态栏安全区顶部的偏移：按当前路由顶栏实际结构叠加。
 * 目录路由额外叠加 FolderScreen 经 AppTopBarObstruction 写入的动态遮挡高度
 * （搜索输入框展开或多选操作栏可见时），负值按 0 处理且非目录路由忽略。
 * TV 顶部过扫描已由外层 appTopSafeInsets() 提供一次，此处不再叠加避免双倍下移。
 */
internal fun updateBannerTopOffset(
    route: String?,
    normalTopBarHeight: Dp,
    subtitledTopBarHeight: Dp,
    searchInputHeight: Dp,
    folderActionRowHeight: Dp,
    folderObstructionHeight: Dp = Spacing.none,
): Dp {
    val chrome = updateBannerRouteChrome(route)
    val chromeOffset = when (chrome) {
        UpdateBannerRouteChrome.SEARCH -> normalTopBarHeight + searchInputHeight
        UpdateBannerRouteChrome.FOLDER -> subtitledTopBarHeight + folderActionRowHeight
        UpdateBannerRouteChrome.SUBTITLED -> subtitledTopBarHeight
        UpdateBannerRouteChrome.DEFAULT -> normalTopBarHeight
    }
    val obstruction = if (chrome == UpdateBannerRouteChrome.FOLDER) {
        folderObstructionHeight.coerceAtLeast(Spacing.none)
    } else {
        Spacing.none
    }
    return chromeOffset + obstruction
}

/**
 * 判断当前是否处于「已取消自动下载」的待重新下载状态：
 * 已有可用新版本但未在检查/下载/等待 Wi-Fi、无错误且未忽略。
 */
internal fun isCancelledDownloadOffer(state: UpdateUiState): Boolean {
    val available = state.availableVersionName ?: return false
    return !state.offlineMode &&
        state.readyVersionName == null &&
        !state.checking &&
        !state.downloading &&
        !state.waitingForWifi &&
        !state.hasError &&
        state.skippedVersion != available
}

/**
 * 设置卡是否存在可聚焦操作按钮：与 UpdateSettingsCard 分支一一对应，
 * 离线模式提供「去关闭离线模式」入口，仅检查中且无其他操作时返回 false，供设置页 Updates 子页判定恢复重聚焦。
 */
internal fun updateSettingsCardHasFocusableAction(state: UpdateUiState): Boolean {
    if (state.offlineMode) return true
    if (isSkippedUpdate(state)) return true
    if (state.readyVersionName != null) return true
    if (state.hasError && state.availableVersionName != null) return true
    if (state.waitingForWifi) return true
    if (canCancelAutoDownload(state)) return true
    if (isCancelledDownloadOffer(state)) return true
    val busy = state.checking || state.downloading || state.waitingForWifi
    return !busy
}

/** 观察更新管理器状态；null 管理器返回 null，供设置页判定更新卡可聚焦性。 */
@Composable
internal fun rememberUpdateUiState(updateManager: UpdateManager?): UpdateUiState? {
    val stateFlow: Flow<UpdateUiState?> = remember(updateManager) {
        updateManager?.state ?: flowOf(null)
    }
    return stateFlow.collectAsStateWithLifecycle(initialValue = null).value
}

private fun hasUpdateNotificationPermission(context: Context): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
    PackageManager.PERMISSION_GRANTED

/** 观察 Android 13+ 通知权限授权状态并在宿主回到前台时刷新。 */
@Composable
internal fun rememberUpdateNotificationPermissionGranted(context: Context): Boolean {
    var granted by remember(context) { mutableStateOf(hasUpdateNotificationPermission(context)) }
    LifecycleResumeEffect(context) {
        granted = hasUpdateNotificationPermission(context)
        onPauseOrDispose {}
    }
    return granted
}

/** 打开系统通知设置并复用应用内主动启动守卫；失败时回退到应用详情设置。 */
private fun openUpdateNotificationSettings(context: Context) {
    val appContext = context.applicationContext
    val notificationIntent = markAppInitiatedExternalIntent(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, appContext.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
    val opened = launchAppInitiatedExternalActivity(suppressPause = false) {
        appContext.startActivity(notificationIntent)
    }
    if (opened) return
    val fallbackIntent = markAppInitiatedExternalIntent(
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${appContext.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
    val fallbackOpened = launchAppInitiatedExternalActivity(suppressPause = false) {
        appContext.startActivity(fallbackIntent)
    }
    if (!fallbackOpened) {
        PipModeState.clearAppInitiatedActivityLaunch()
    }
}

private fun bannerKey(kind: UpdateGlobalBannerKind, state: UpdateUiState): String {
    val version = state.readyVersionName ?: state.availableVersionName.orEmpty()
    return when (kind) {
        UpdateGlobalBannerKind.ERROR ->
            "$kind:$version:${state.errorKind}:${state.errorDetail}"
        else -> "$kind:$version"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UpdateStatusBanner(
    kind: UpdateGlobalBannerKind,
    state: UpdateUiState,
    onRetry: () -> Unit,
    onInstall: () -> Unit,
    onDownloadOnMobile: () -> Unit,
    onCancelAutoDownload: () -> Unit,
    actionFocusRequester: FocusRequester? = null,
    onDismiss: () -> Unit,
    showNotificationPermissionHint: Boolean = false,
    onOpenNotificationSettings: () -> Unit = {},
) {
    val version = state.readyVersionName ?: state.availableVersionName.orEmpty()
    val progress = state.downloadProgress?.coerceIn(0f, 1f)
    val progressPercentText = if (kind == UpdateGlobalBannerKind.DOWNLOADING && progress != null) {
        stringResource(
            R.string.update_downloaded_percent,
            (progress * 100f).roundToInt().coerceIn(0, 100),
        )
    } else {
        null
    }
    val cancelledOffer = kind == UpdateGlobalBannerKind.FOUND && isCancelledDownloadOffer(state)
    val readyWithError = kind == UpdateGlobalBannerKind.ERROR && state.readyVersionName != null
    val readyNeedsPermission = readyUpdateNeedsInstallPermission(state)
    val readyPermissionMessage = stringResource(R.string.update_banner_ready_permission, version)
    val installPermissionStateDescription = stringResource(R.string.update_install_permission_state)
    // 消息文本仅随阶段/错误变化，下载百分比单独展示，避免 liveRegion 每个百分比都打断朗读。
    val message = when (kind) {
        UpdateGlobalBannerKind.FOUND -> if (cancelledOffer) {
            stringResource(R.string.update_banner_download_cancelled, version)
        } else {
            stringResource(R.string.update_banner_found, version)
        }
        UpdateGlobalBannerKind.DOWNLOADING ->
            stringResource(R.string.update_banner_downloading, version)
        UpdateGlobalBannerKind.WAITING_WIFI ->
            stringResource(R.string.update_banner_waiting_wifi, version)
        UpdateGlobalBannerKind.ERROR -> {
            val errorText = localizedUpdateError(state)
                ?: stringResource(R.string.update_error_download_failed)
            if (readyNeedsPermission) {
                stringResource(
                    R.string.update_banner_error_with_ready_permission_format,
                    errorText,
                    readyPermissionMessage,
                )
            } else {
                errorText
            }
        }
        UpdateGlobalBannerKind.READY_SUSPENDED -> if (readyNeedsPermission) {
            readyPermissionMessage
        } else {
            stringResource(R.string.update_banner_ready, version)
        }
    }
    val icon: ImageVector = when (kind) {
        UpdateGlobalBannerKind.ERROR -> AppIcons.WarningAmber
        UpdateGlobalBannerKind.READY_SUSPENDED -> AppIcons.CheckCircle
        else -> AppIcons.FileDownload
    }
    val actionNeedsPermission = readyNeedsPermission &&
        (kind == UpdateGlobalBannerKind.READY_SUSPENDED || readyWithError)
    val actionLabel: String? = when (kind) {
        UpdateGlobalBannerKind.ERROR -> if (readyWithError) {
            if (readyNeedsPermission) {
                stringResource(R.string.update_open_install_permission)
            } else {
                stringResource(R.string.update_now)
            }
        } else {
            stringResource(R.string.update_retry_download)
        }
        UpdateGlobalBannerKind.READY_SUSPENDED -> if (readyNeedsPermission) {
            stringResource(R.string.update_open_install_permission)
        } else {
            stringResource(R.string.update_now)
        }
        UpdateGlobalBannerKind.WAITING_WIFI -> stringResource(R.string.update_download_on_mobile)
        UpdateGlobalBannerKind.FOUND -> if (cancelledOffer) {
            stringResource(R.string.update_redownload)
        } else {
            null
        }
        else -> null
    }
    val action: (() -> Unit)? = when (kind) {
        UpdateGlobalBannerKind.ERROR -> if (readyWithError) onInstall else onRetry
        UpdateGlobalBannerKind.READY_SUSPENDED -> onInstall
        UpdateGlobalBannerKind.WAITING_WIFI -> onDownloadOnMobile
        UpdateGlobalBannerKind.FOUND -> if (cancelledOffer) onRetry else null
        else -> null
    }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = appColors.surfaceElevated,
        modifier = Modifier
            .widthIn(max = AppLayout.bannerMaxWidth)
            .fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = Spacing.s12, vertical = Spacing.s8)) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (kind == UpdateGlobalBannerKind.ERROR) {
                        appColors.textSecondary
                    } else {
                        appColors.accent
                    },
                    modifier = Modifier.padding(end = AppSpacing.inlineGap).size(AppIconSize.s20),
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (kind == UpdateGlobalBannerKind.ERROR) {
                        appColors.textSecondary
                    } else {
                        appColors.textPrimary
                    },
                    modifier = Modifier
                        .weight(1f)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
                if (progressPercentText != null) {
                    Text(
                        text = progressPercentText,
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = appColors.textTertiary,
                        modifier = Modifier.padding(start = Spacing.s4),
                    )
                }
                AppFocusIconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(AppComponentTokens.IconButtonSize),
                    tooltip = stringResource(R.string.update_banner_dismiss),
                ) {
                    Icon(
                        imageVector = AppIcons.Close,
                        contentDescription = stringResource(R.string.update_banner_dismiss),
                        tint = appColors.textSecondary,
                        modifier = Modifier.size(AppIconSize.s20),
                    )
                }
            }
            if (showNotificationPermissionHint) {
                Text(
                    text = stringResource(R.string.update_notification_permission_message),
                    style = MaterialTheme.typography.bodySmall,
                    color = appColors.textSecondary,
                    modifier = Modifier.padding(top = Spacing.s4),
                )
                AppTextButton(
                    onClick = onOpenNotificationSettings,
                    modifier = Modifier.heightIn(min = AppComponentTokens.TouchTarget),
                ) {
                    Text(
                        text = stringResource(R.string.update_notification_permission_action),
                        color = appColors.accent,
                    )
                }
            }
            val hasAction = actionLabel != null && action != null
            val hasCancel = kind == UpdateGlobalBannerKind.WAITING_WIFI ||
                kind == UpdateGlobalBannerKind.DOWNLOADING
            if (hasAction || hasCancel) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(
                        Spacing.s8,
                        Alignment.End,
                    ),
                    verticalArrangement = Arrangement.spacedBy(Spacing.s8),
                ) {
                    if (hasAction && actionLabel != null && action != null) {
                        AppTextButton(
                            onClick = action,
                            modifier = Modifier
                                .heightIn(min = AppComponentTokens.TouchTarget)
                                .then(
                                    if (actionFocusRequester != null) {
                                        Modifier.focusRequester(actionFocusRequester)
                                    } else {
                                        Modifier
                                    },
                                )
                                .semantics {
                                    if (actionNeedsPermission) {
                                        stateDescription = installPermissionStateDescription
                                    }
                                },
                        ) {
                            Text(
                                text = actionLabel,
                                color = if (kind == UpdateGlobalBannerKind.WAITING_WIFI) {
                                    appColors.textSecondary
                                } else {
                                    appColors.accent
                                },
                            )
                        }
                    }
                    if (hasCancel) {
                        AppTextButton(
                            onClick = onCancelAutoDownload,
                            modifier = Modifier.heightIn(min = AppComponentTokens.TouchTarget),
                        ) {
                            Text(
                                text = stringResource(R.string.update_cancel_download),
                                color = appColors.textSecondary,
                            )
                        }
                    }
                }
            }
            if (kind == UpdateGlobalBannerKind.DOWNLOADING) {
                val progressDescription = stringResource(R.string.update_download_progress_description)
                val progressState = progressPercentText.orEmpty()
                AppLinearProgress(
                    progress = progress ?: 0f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = Spacing.s4)
                        .semantics {
                            contentDescription = progressDescription
                            stateDescription = progressState
                        },
                )
            }
        }
    }
}

@Composable
fun UpdateSettingsCard(
    updateManager: UpdateManager?,
    statusFocusableWhenDisabled: Boolean = true,
) {
    if (updateManager == null) return
    DisposableEffect(updateManager) {
        onDispose { updateManager.clearTransientError() }
    }
    val state by updateManager.state.collectAsStateWithLifecycle()
    val settingsRepository = LocalAppSettingsRepository.current
    val context = LocalContext.current
    val notificationPermissionGranted = rememberUpdateNotificationPermissionGranted(context)
    val showNotificationPermissionGuide = !state.offlineMode &&
        shouldShowUpdateNotificationPermissionGuide(
            sdkInt = Build.VERSION.SDK_INT,
            hasPermission = notificationPermissionGranted,
        )
    val actionFocusable = updateSettingsCardHasFocusableAction(state)
    val actionFocusRequester = remember { FocusRequester() }
    val statusFocusRequester = remember { FocusRequester() }
    var cardHasFocus by remember { mutableStateOf(false) }
    var previousActionFocusable by remember { mutableStateOf(actionFocusable) }
    LaunchedEffect(actionFocusable) {
        val focusTargetChanged = actionFocusable != previousActionFocusable
        if (focusTargetChanged && cardHasFocus) {
            withFrameNanos { }
            val target = if (actionFocusable) actionFocusRequester else statusFocusRequester
            runCatching { target.requestFocus() }
        }
        previousActionFocusable = actionFocusable
    }
    val statusFocusInteractionSource = remember { MutableInteractionSource() }
    val statusFocusEnabled = !actionFocusable && statusFocusableWhenDisabled
    val statusFocusRing = if (statusFocusEnabled) {
        Modifier.appFocusRing(interactionSource = statusFocusInteractionSource)
    } else {
        Modifier
    }
    val statusFocusableModifier = if (statusFocusEnabled) {
        Modifier
            .focusRequester(statusFocusRequester)
            .focusable(interactionSource = statusFocusInteractionSource)
    } else {
        Modifier
    }
    var confirmMobileDownload by rememberSaveable { mutableStateOf(false) }
    var confirmMobileRetry by rememberSaveable { mutableStateOf(false) }
    val cancelAutoDownload: () -> Unit = updateManager::cancelWaitingDownload
    val mobileDownloadTriggerRequester = remember { FocusRequester() }
    val retryTriggerRequester = remember { FocusRequester() }
    if (confirmMobileDownload) {
        MobileDownloadConfirmDialog(
            versionName = state.availableVersionName.orEmpty(),
            onConfirm = {
                confirmMobileDownload = false
                updateManager.downloadOnCurrentNetwork()
            },
            onDismiss = { confirmMobileDownload = false },
            returnFocusRequester = mobileDownloadTriggerRequester,
        )
    }
    if (confirmMobileRetry) {
        MobileDownloadConfirmDialog(
            versionName = state.availableVersionName.orEmpty(),
            onConfirm = {
                confirmMobileRetry = false
                updateManager.retryDownload(requireUnmetered = false)
            },
            onDismiss = { confirmMobileRetry = false },
            returnFocusRequester = retryTriggerRequester,
        )
    }
    val requestRetry: () -> Unit = {
        when (
            resolveUpdateRetryNetworkAction(
                hasNetworkConnection = updateManager.hasNetworkConnection(),
                onUnmeteredNetwork = updateManager.isOnUnmeteredNetwork(),
            )
        ) {
            UpdateRetryNetworkAction.START_NOW -> updateManager.retryDownload()
            UpdateRetryNetworkAction.CONFIRM_MOBILE_DATA -> confirmMobileRetry = true
            UpdateRetryNetworkAction.NETWORK_UNAVAILABLE -> updateManager.retryDownload()
        }
    }
    val announceStatus = shouldAnnounceUpdateStatusInCard(state)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focusState ->
                if (focusState.hasFocus) {
                    cardHasFocus = true
                } else if (actionFocusable == previousActionFocusable) {
                    cardHasFocus = false
                }
            },
    ) {
        AppCardContainer(padding = AppSpacing.cardPadding) {
            Text(
                text = stringResource(R.string.update_current_version, state.currentVersionName),
                style = MaterialTheme.typography.titleSmall,
                color = appColors.textPrimary,
            )
            Spacer(Modifier.height(AppSpacing.tightGap))
            Text(
                text = updateStatusText(state),
                style = MaterialTheme.typography.bodySmall,
                color = if (state.hasError) {
                    appColors.textSecondary
                } else {
                    appColors.textTertiary
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .then(statusFocusRing)
                    .then(statusFocusableModifier)
                    .then(
                        if (announceStatus) {
                            Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                        } else {
                            Modifier
                        },
                    ),
            )
            if (readyUpdateNeedsInstallPermission(state)) {
                Spacer(Modifier.height(AppSpacing.tightGap))
                Text(
                    text = stringResource(R.string.update_settings_install_permission_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = appColors.textSecondary,
                )
            }
            if (showNotificationPermissionGuide) {
                Spacer(Modifier.height(AppSpacing.tightGap))
                Text(
                    text = stringResource(R.string.update_notification_permission_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = appColors.textPrimary,
                )
                Spacer(Modifier.height(Spacing.s4))
                Text(
                    text = stringResource(R.string.update_notification_permission_message),
                    style = MaterialTheme.typography.bodySmall,
                    color = appColors.textSecondary,
                )
                Spacer(Modifier.height(AppSpacing.tightGap))
                AppSecondaryButton(
                    text = stringResource(R.string.update_notification_permission_action),
                    onClick = { openUpdateNotificationSettings(context) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            val downloadProgress = state.downloadProgress
            if (state.downloading && downloadProgress != null) {
                val clampedProgress = downloadProgress.coerceIn(0f, 1f)
                val percent = (clampedProgress * 100f).roundToInt().coerceIn(0, 100)
                val progressDescription = stringResource(R.string.update_download_progress_description)
                val progressPercentText = stringResource(R.string.update_downloaded_percent, percent)
                Spacer(Modifier.height(AppSpacing.tightGap))
                AppLinearProgress(
                    progress = clampedProgress,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics {
                            contentDescription = progressDescription
                            stateDescription = progressPercentText
                        },
                )
                Spacer(Modifier.height(AppSpacing.tightGap))
                Text(
                    text = progressPercentText,
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = appColors.textTertiary,
                )
            }
            val skippedCurrent = isSkippedUpdate(state)
            Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
            val readyVersion = state.readyVersionName
            val installPermissionDescription = stringResource(R.string.update_install_permission_state)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .initialFocusGroup(actionFocusRequester),
            ) {
                if (skippedCurrent) {
                    AppSecondaryButton(
                        text = stringResource(R.string.update_unskip_version),
                        onClick = updateManager::manualCheck,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else if (readyVersion != null) {
                    val needsPermission = readyUpdateNeedsInstallPermission(state)
                    AppPrimaryButton(
                        text = if (needsPermission) {
                            stringResource(R.string.update_open_install_permission)
                        } else {
                            stringResource(R.string.update_now_to_version, readyVersion)
                        },
                        onClick = updateManager::startInstall,
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (needsPermission) {
                                    Modifier.semantics {
                                        stateDescription = installPermissionDescription
                                    }
                                } else {
                                    Modifier
                                },
                            ),
                    )
                } else if (state.offlineMode) {
                    Text(
                        text = stringResource(R.string.update_offline_mode_effect),
                        style = MaterialTheme.typography.bodySmall,
                        color = appColors.textSecondary,
                    )
                    Spacer(Modifier.height(AppSpacing.tightGap))
                    AppSecondaryButton(
                        text = stringResource(R.string.update_disable_offline_mode),
                        onClick = {
                            settingsRepository.setOfflineMode(false)
                            updateManager.setOfflineMode(false)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else if (state.hasError && state.availableVersionName != null) {
                    AppPrimaryButton(
                        text = stringResource(R.string.update_retry_download),
                        onClick = requestRetry,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(retryTriggerRequester),
                    )
                } else if (state.waitingForWifi) {
                    Text(
                        text = stringResource(R.string.update_waiting_for_wifi_status),
                        style = MaterialTheme.typography.bodySmall,
                        color = appColors.textSecondary,
                    )
                    Spacer(Modifier.height(AppSpacing.controlGap))
                    AppSecondaryButton(
                        text = stringResource(R.string.update_download_on_mobile),
                        onClick = { confirmMobileDownload = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(mobileDownloadTriggerRequester),
                    )
                    Spacer(Modifier.height(AppSpacing.controlGap))
                    AppSecondaryButton(
                        text = stringResource(R.string.update_cancel_download),
                        onClick = cancelAutoDownload,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else if (canCancelAutoDownload(state)) {
                    AppSecondaryButton(
                        text = stringResource(R.string.update_cancel_download),
                        onClick = cancelAutoDownload,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else if (isCancelledDownloadOffer(state)) {
                    AppPrimaryButton(
                        text = stringResource(R.string.update_redownload),
                        onClick = requestRetry,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(retryTriggerRequester),
                    )
                } else {
                    val busy = state.checking || state.downloading || state.waitingForWifi
                    val buttonText = stringResource(R.string.update_check_for_updates)
                    val busyLabel = when {
                        state.checking -> stringResource(R.string.update_checking)
                        state.downloading -> stringResource(R.string.update_downloading)
                        state.waitingForWifi -> stringResource(R.string.update_waiting_for_wifi)
                        else -> buttonText
                    }
                    val busyStateDescription = stringResource(R.string.update_busy_state_description, busyLabel)
                    val buttonModifier = if (busy) {
                        Modifier
                            .fillMaxWidth()
                            .semantics { stateDescription = busyStateDescription }
                    } else {
                        Modifier.fillMaxWidth()
                    }
                    AppSecondaryButton(
                        text = buttonText,
                        onClick = updateManager::manualCheck,
                        enabled = !busy,
                        modifier = buttonModifier,
                    )
                }
            }
        }
    }
}

@Composable
private fun MobileDownloadConfirmDialog(
    versionName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    returnFocusRequester: FocusRequester? = null,
) {
    val message = if (versionName.isNotBlank()) {
        stringResource(R.string.update_mobile_confirm_message, versionName)
    } else {
        stringResource(R.string.update_mobile_confirm_message_generic)
    }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        initialFocus = AlertDialogInitialFocus.DISMISS,
        returnFocusRequester = returnFocusRequester,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = appColors.surfaceElevated,
        titleContentColor = appColors.textPrimary,
        textContentColor = appColors.textSecondary,
        title = {
            Text(
                text = stringResource(R.string.update_mobile_confirm_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
        },
        text = {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            AppTextButton(onClick = onConfirm) {
                Text(
                    text = stringResource(R.string.update_mobile_confirm_action),
                    color = appColors.accent,
                )
            }
        },
        dismissButton = {
            AppTextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.update_cancel),
                    color = appColors.textSecondary,
                )
            }
        },
    )
}

@Composable
private fun updateStatusText(state: UpdateUiState): String = when {
    state.offlineMode -> stringResource(R.string.update_status_offline)
    state.hasError -> localizedUpdateError(state).orEmpty()
    isSkippedUpdate(state) -> {
        val version = state.skippedVersion.orEmpty()
        if (state.readyVersionName != null) {
            stringResource(R.string.update_status_skipped_ready, version)
        } else {
            stringResource(R.string.update_status_skipped, version)
        }
    }
    state.readyVersionName != null ->
        stringResource(R.string.update_status_ready, state.readyVersionName)
    state.checking -> stringResource(R.string.update_checking)
    state.downloading ->
        stringResource(R.string.update_status_downloading, state.availableVersionName.orEmpty())
    state.waitingForWifi ->
        stringResource(
            R.string.update_status_waiting_for_wifi,
            state.availableVersionName.orEmpty(),
        )
    isCancelledDownloadOffer(state) ->
        stringResource(
            R.string.update_status_download_cancelled,
            state.availableVersionName.orEmpty(),
        )
    state.lastCheckedAtMs != null -> stringResource(R.string.update_status_up_to_date)
    else -> stringResource(R.string.update_status_auto_check_hint)
}
