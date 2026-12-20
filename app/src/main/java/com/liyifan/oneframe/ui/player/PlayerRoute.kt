/*
[INPUT]: 依赖 androidx.activity.compose.BackHandler、androidx.annotation.StringRes、androidx.compose.ui.platform.LocalContext/LocalDensity/LocalResources/LocalView、Compose animation（AnimatedContent/fadeIn/fadeOut/slideInVertically/slideOutVertically/togetherWith）、foundation（layout、rememberScrollState、verticalScroll）、foundation.text（KeyboardOptions、KeyboardActions）、Material3 Text/MaterialTheme、runtime（Composable/CompositionLocalProvider/LaunchedEffect/SideEffect/getValue/mutableStateOf/remember/rememberSaveable/setValue/staticCompositionLocalOf/withFrameNanos）、ui.focus.FocusManager/FocusRequester/focusRequester、ui.platform.LocalFocusManager、ui.res.stringResource、ui.semantics（LiveRegionMode、liveRegion、semantics）、ui.text.input（KeyboardType、ImeAction）、ui.unit.IntOffset、domain（NetworkMediaPolicy、NetworkUrlError）、同包 PlayerViewModel、PlayerUiState、PlayerLoadError 与 PlayerScreen；依赖 ui.components（DelayedLoadingIndicator、AlertDialogInitialFocus、AppAlertDialog、AppOutlinedTextField、AppTextButton）、ui.theme（appColors、Spacing、AppComponentTokens、Motion）与 R.string（player_media_load_failed、player_error_*、player_network_*）
[OUTPUT]: 导出 PlayerRoute 可组合函数（统一经 exitPlayer 告知 ViewModel 用户退出并处理非播放态系统返回）、internal 加载页 PlayerLoadingContent（供 PlayerRoute 与页面级预览共用）、internal LocalReenterExternalUrlTriggerFocusRequester 组合局部（播放页错误遮罩修改链接触发焦点请求器）、internal playerLoadErrorMessageRes 映射 PlayerLoadError 到字符串资源、internal resolveReenterUrlSubmit 与 ReenterUrlSubmitDecision 判定 IME 完成提交结果（文件内 private 密封 PlayerRouteStage 承载 Loading/Error(message)/Player(state)，private ReenterExternalUrlDialog、playerNetworkUrlErrorMessageRes 与 DialogFocusManagerHolder）
[POS]: ui/player 的播放页路由入口。AppNavHost 调用它；按 PlayerUiState 派生密封路由阶段 PlayerRouteStage（Loading 复用 PlayerLoadingContent / Error(message) / Player(state)），AnimatedContent 只按 target 阶段渲染并使退出内容保留自身错误文案与状态快照，阶段切换经 Motion.Enter.spec 淡入 + Motion.shortSpring 竖向位移 8dp→0 与 Motion.Exit.spec 淡出 + Motion.microSpring 竖向位移 0→4dp；loadError 经字符串资源映射为当前语言文案，再回退 state.errorMessage 与 player_media_load_failed；错误页主操作经 playerLoadErrorPrimaryAction 决定：MEDIA_NOT_FOUND 与 EXTERNAL_LOCAL_MEDIA_MISSING 主操作返回媒体库（不提供必然再次失败的重新加载或 HTTPS 重输链接），EXTERNAL_MEDIA_MISSING 主操作重新输入链接，其余错误透传 viewModel.retryLoad；外部媒体缺失页与播放页网络错误遮罩共用同一「修改链接/重新输入链接」对话框（内容可滚动并叠加 imePadding 适配软键盘；支持可选 initialUrl，播放页网络错误传入当前 state.item.uri 预填并用 rememberSaveable 跨旋转保留输入；确认按钮文字按 canConfirm 启用 accent、禁用 textTertiary；错误页与错误遮罩各自持有稳定 FocusRequester 挂在触发按钮并记录本次触发来源，弹窗经 returnFocusRequester 透传 AppAlertDialog 在关闭时归还焦点，无触发来源时为 null 不干预焦点），输入框校验错误时以 semantics(mergeDescendants = true) 声明 polite liveRegion 实时播报内联错误；LocalFocusManager.current 下沉到 AppAlertDialog 的 text 内容 lambda 并经 SideEffect 写入 DialogFocusManagerHolder，父组合初始聚焦失败兜底经 holder 取得弹窗窗口焦点管理器，IME Done 与 clearFocus 只操作弹窗窗口焦点树；IME Done 经 resolveReenterUrlSubmit 判定：合法时 clearFocus 并确认提交，非法或空白时保留焦点、显示错误提示并经 announceForAccessibility 播报错误且不提交；确认后经 NetworkMediaPolicy 校验 HTTPS 直链并调用 viewModel.loadExternalUrl 恢复播放。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.NetworkMediaPolicy
import com.liyifan.oneframe.domain.NetworkUrlError
import com.liyifan.oneframe.ui.components.AlertDialogInitialFocus
import com.liyifan.oneframe.ui.components.AppAlertDialog
import com.liyifan.oneframe.ui.components.AppOutlinedTextField
import com.liyifan.oneframe.ui.components.AppTextButton
import com.liyifan.oneframe.ui.components.DelayedLoadingIndicator
import com.liyifan.oneframe.ui.components.moveFocusOrClear
import com.liyifan.oneframe.ui.components.requestFocusBestEffort
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appColors

/** 播放页网络错误遮罩「修改链接」触发按钮的焦点请求器，由 PlayerRoute 提供、PlayerScreenLayout 透传给 ErrorOverlay。 */
internal val LocalReenterExternalUrlTriggerFocusRequester = staticCompositionLocalOf<FocusRequester?> { null }

@Composable
internal fun PlayerLoadingContent() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(appColors.background),
        contentAlignment = Alignment.Center,
    ) {
        DelayedLoadingIndicator()
    }
}

@Composable
fun PlayerRoute(
    viewModel: PlayerViewModel,
    onBack: () -> Unit,
    onOpenDirectory: (folderId: Long, path: String) -> Unit,
    onOpenSettings: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val state = uiState
    val density = LocalDensity.current
    var showReenterUrlDialog by rememberSaveable { mutableStateOf(false) }
    val errorPageReenterFocusRequester = remember { FocusRequester() }
    val overlayReenterFocusRequester = remember { FocusRequester() }
    var reenterDialogReturnFocusRequester by remember { mutableStateOf<FocusRequester?>(null) }
    val networkFallbackTitle = stringResource(R.string.player_network_media_fallback)
    val fallbackErrorMessage = stringResource(R.string.player_media_load_failed)
    val loadError = state.loadError
    val loadErrorMessage = if (loadError == null) {
        null
    } else {
        stringResource(playerLoadErrorMessageRes(loadError))
    }
    val stage: PlayerRouteStage = when {
        state.isLoading -> PlayerRouteStage.Loading
        loadError != null || state.errorMessage != null || state.item == null -> PlayerRouteStage.Error(
            message = loadErrorMessage ?: state.errorMessage ?: fallbackErrorMessage,
        )
        else -> PlayerRouteStage.Player(state)
    }
    // 用户返回（错误页按钮/系统返回/播放页返回）显式告知 ViewModel 退出会话，
    // 即使 ViewModel 在错误/加载态销毁也能释放后台协调器并清理共享睡眠定时。
    val exitPlayer: () -> Unit = {
        viewModel.markUserExit()
        onBack()
    }
    BackHandler(enabled = stage !is PlayerRouteStage.Player) {
        exitPlayer()
    }
    CompositionLocalProvider(
        LocalReenterExternalUrlTriggerFocusRequester provides overlayReenterFocusRequester,
    ) {
        AnimatedContent(
            targetState = stage,
            transitionSpec = {
                // 页面转场复用 Motion.Enter/Exit 的位移幅度（8dp / 4dp），退出快于进入。
                val enterOffsetPx = with(density) { Motion.Enter.offsetY.roundToPx() }
                val exitOffsetPx = with(density) { Motion.Exit.offsetY.roundToPx() }
                (
                    fadeIn(animationSpec = Motion.Enter.spec) +
                        slideInVertically(animationSpec = Motion.shortSpring<IntOffset>()) { enterOffsetPx }
                    ).togetherWith(
                    fadeOut(animationSpec = Motion.Exit.spec) +
                        slideOutVertically(animationSpec = Motion.microSpring<IntOffset>()) { exitOffsetPx },
                )
            },
            contentKey = { target ->
                when (target) {
                    PlayerRouteStage.Loading -> "loading"
                    is PlayerRouteStage.Error -> "error:${target.message}"
                    is PlayerRouteStage.Player -> "player"
                }
            },
            label = "player-route-transition",
        ) { target ->
            when (target) {
                PlayerRouteStage.Loading -> PlayerLoadingContent()

                is PlayerRouteStage.Error -> {
                    val primaryAction = playerLoadErrorPrimaryAction(loadError)
                    PlayerErrorContent(
                        message = target.message,
                        onBack = exitPlayer,
                        onRetry = if (primaryAction == PlayerLoadErrorPrimaryAction.RETRY) {
                            { viewModel.retryLoad() }
                        } else {
                            null
                        },
                        onReenterExternalUrl = if (primaryAction == PlayerLoadErrorPrimaryAction.REENTER_URL) {
                            {
                                reenterDialogReturnFocusRequester = errorPageReenterFocusRequester
                                showReenterUrlDialog = true
                            }
                        } else {
                            null
                        },
                        reenterUrlFocusRequester = errorPageReenterFocusRequester,
                    )
                }

                is PlayerRouteStage.Player -> {
                    PlayerScreen(
                        state = target.state,
                        viewModel = viewModel,
                        onBack = exitPlayer,
                        onOpenDirectory = onOpenDirectory,
                        onOpenSettings = onOpenSettings,
                        onReenterExternalUrl = {
                            reenterDialogReturnFocusRequester = overlayReenterFocusRequester
                            showReenterUrlDialog = true
                        },
                    )
                }
            }
        }
        if (showReenterUrlDialog) {
            ReenterExternalUrlDialog(
                initialUrl = state.item?.uri.orEmpty(),
                returnFocusRequester = reenterDialogReturnFocusRequester,
                onDismiss = { showReenterUrlDialog = false },
                onConfirm = { normalizedUrl ->
                    showReenterUrlDialog = false
                    viewModel.loadExternalUrl(
                        uri = normalizedUrl,
                        title = NetworkMediaPolicy.titleFromUrl(normalizedUrl, networkFallbackTitle),
                        mediaType = NetworkMediaPolicy.mediaTypeFromUrl(normalizedUrl),
                    )
                },
            )
        }
    }
}

@Composable
private fun ReenterExternalUrlDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    initialUrl: String = "",
    returnFocusRequester: FocusRequester? = null,
) {
    var url by rememberSaveable { mutableStateOf(initialUrl) }
    var submitAttempted by rememberSaveable { mutableStateOf(false) }
    val trimmed = url.trim()
    val validation = if (trimmed.isEmpty() && !submitAttempted) {
        null
    } else {
        NetworkMediaPolicy.validateNetworkUrl(url)
    }
    val errorMessage = validation?.let { stringResource(playerNetworkUrlErrorMessageRes(it)) }
    val canConfirm = trimmed.isNotEmpty() && validation == null
    val context = LocalContext.current
    val resources = LocalResources.current
    val view = LocalView.current
    val focusRequester = remember { FocusRequester() }
    var inputHasFocus by remember { mutableStateOf(false) }
    // 弹窗窗口自身的焦点管理器经 text 内容 lambda 捕获后存入 holder，供父组合的初始聚焦失败兜底使用。
    val dialogFocusManagerHolder = remember { DialogFocusManagerHolder() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        val focused = focusRequester.requestFocusBestEffort()
        if (!focused && !inputHasFocus) {
            val dialogFocusManager = dialogFocusManagerHolder.focusManager ?: run {
                withFrameNanos { }
                dialogFocusManagerHolder.focusManager
            }
            dialogFocusManager?.moveFocusOrClear()
        }
    }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        initialFocus = AlertDialogInitialFocus.NONE,
        returnFocusRequester = returnFocusRequester,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = appColors.surfaceElevated,
        titleContentColor = appColors.textPrimary,
        textContentColor = appColors.textSecondary,
        title = {
            Text(
                text = stringResource(R.string.player_error_reenter_url_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            val focusManager = LocalFocusManager.current
            SideEffect { dialogFocusManagerHolder.focusManager = focusManager }
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
            ) {
                AppOutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        submitAttempted = false
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (validation != null) {
                                Modifier.semantics(mergeDescendants = true) {
                                    liveRegion = LiveRegionMode.Polite
                                }
                            } else {
                                Modifier
                            },
                        )
                        .focusRequester(focusRequester)
                        .onFocusChanged { inputHasFocus = it.hasFocus },
                    singleLine = true,
                    isError = validation != null,
                    label = stringResource(R.string.player_error_reenter_url_label),
                    placeholder = stringResource(R.string.player_error_reenter_url_placeholder),
                    errorMessage = errorMessage,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            when (val decision = resolveReenterUrlSubmit(url)) {
                                ReenterUrlSubmitDecision.Submit -> {
                                    focusManager.clearFocus()
                                    onConfirm(trimmed)
                                }
                                is ReenterUrlSubmitDecision.Invalid -> {
                                    submitAttempted = true
                                    val message = resources.getString(
                                        playerNetworkUrlErrorMessageRes(decision.error),
                                    )
                                    view.announceForAccessibility(message)
                                }
                            }
                        },
                    ),
                )
                Spacer(Modifier.height(Spacing.s8))
                Text(
                    text = stringResource(R.string.player_error_reenter_url_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = appColors.textTertiary,
                )
            }
        },
        confirmButton = {
            AppTextButton(
                onClick = {
                    if (canConfirm) onConfirm(trimmed)
                },
                enabled = canConfirm,
                modifier = Modifier.heightIn(min = AppComponentTokens.TouchTarget),
            ) {
                Text(
                    text = stringResource(R.string.player_error_reenter_url_confirm),
                    color = if (canConfirm) appColors.accent else appColors.textTertiary,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        dismissButton = {
            AppTextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = AppComponentTokens.TouchTarget),
            ) {
                Text(
                    text = stringResource(R.string.player_error_reenter_url_cancel),
                    color = appColors.textSecondary,
                )
            }
        },
    )
}

/** 重新输入链接弹窗 IME 完成判定：合法链接提交，空或非法保留焦点并给出具体错误。 */
internal sealed interface ReenterUrlSubmitDecision {
    data object Submit : ReenterUrlSubmitDecision
    data class Invalid(val error: NetworkUrlError) : ReenterUrlSubmitDecision
}

internal fun resolveReenterUrlSubmit(raw: String): ReenterUrlSubmitDecision {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ReenterUrlSubmitDecision.Invalid(NetworkUrlError.EMPTY)
    val error = NetworkMediaPolicy.validateNetworkUrl(raw)
    return if (error == null) {
        ReenterUrlSubmitDecision.Submit
    } else {
        ReenterUrlSubmitDecision.Invalid(error)
    }
}

@StringRes
private fun playerNetworkUrlErrorMessageRes(error: NetworkUrlError): Int = when (error) {
    NetworkUrlError.EMPTY -> R.string.player_network_url_error_empty
    NetworkUrlError.TOO_LONG -> R.string.player_network_url_error_too_long
    NetworkUrlError.INVALID_FORMAT -> R.string.player_network_url_error_invalid_format
    NetworkUrlError.INSECURE_SCHEME -> R.string.player_network_url_error_insecure_scheme
    NetworkUrlError.UNSUPPORTED_SCHEME -> R.string.player_network_url_error_unsupported_scheme
    NetworkUrlError.MISSING_HOST -> R.string.player_network_url_error_missing_host
}

/** 播放页路由阶段：错误文案与非空条目随阶段携带，转场退出内容保留各自快照。 */
private sealed interface PlayerRouteStage {
    data object Loading : PlayerRouteStage
    data class Error(val message: String) : PlayerRouteStage
    data class Player(val state: PlayerUiState) : PlayerRouteStage
}

@StringRes
internal fun playerLoadErrorMessageRes(error: PlayerLoadError): Int = when (error) {
    PlayerLoadError.MEDIA_NOT_FOUND -> R.string.player_error_media_not_found
    PlayerLoadError.EXTERNAL_MEDIA_MISSING -> R.string.player_error_external_missing
    PlayerLoadError.EXTERNAL_LOCAL_MEDIA_MISSING -> R.string.player_error_file_unavailable
}

/** 持有重新输入链接弹窗窗口自身的 LocalFocusManager，供父组合的初始聚焦失败兜底定位弹窗窗口焦点树。 */
private class DialogFocusManagerHolder {
    var focusManager: FocusManager? = null
}
