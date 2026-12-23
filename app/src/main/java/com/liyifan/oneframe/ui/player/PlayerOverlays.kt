/*
[INPUT]: 依赖 android.content.pm.PackageManager、Compose animation（AnimatedVisibility、fadeIn、fadeOut、slideInVertically、slideOutVertically）、foundation.layout（Box、BoxScope、Column、fillMaxWidth、heightIn、padding、windowInsetsPadding、offset）、Material3（MaterialTheme、Text）、runtime（Composable、key、remember、mutableStateOf、getValue、setValue）、ui（Alignment、Modifier、focus.FocusRequester、graphics.Color、platform.LocalContext、platform.LocalDensity、unit.IntOffset）、ui.res.stringResource；依赖 data.MediaItemEntity、ui.components（AppClickableSurface、AppConfirmSheet、AppConfirmSheetTexts、rememberFocusReturnOnDismiss、rememberTelevisionDevice、rememberTelevisionOverscanHorizontal）、ui.theme（AppComponentTokens、Spacing、appColors、Motion、MediaOverlayTokens）、ui.semantics.stateDescription、R.string.player_incognito_*、同包 TopBarOverlay、PlayerHud、PlayerHudPill、PlayerScreenActions
[OUTPUT]: 导出 PlayerTopBarOverlay（modifier 为首个可选参数，支持 downFocusRequester、onSettingsClick、settingsTriggerModifier、gestureHint 顶栏下方插槽与 folderName 透传至 TopBarOverlay）、IncognitoBadgeHost（可点「无痕播放中」徽标与 AppConfirmSheet 关闭确认弹层）与 PlayerHudOverlay（直接读取 PlayerScreenState 的 hud/hudVisible/hudRevision，仅在子组合内重组）可组合函数（BoxScope 扩展）
[POS]: ui/player 的顶栏与 HUD 浮层。PlayerScreenLayout 在根 Box 内装配它们并经 modifier 传入 onFocusChanged 观察顶栏焦点与中心播放键 FocusRequester；焦点观察 modifier 挂在 PlayerTopBarOverlay 外层 Column，覆盖 TopBarOverlay 操作按钮、无痕徽标与 gestureHint 可聚焦插槽，徽标聚焦时 controlsHaveFocus=true 阻止自动隐藏；顶栏按 controlsVisible 与 hasPlaybackError/isEnded 对音视频统一淡入淡出（Motion.Enter.spec 淡入 + 8dp→0 位移、Motion.Exit.spec 淡出 + 0→4dp 位移），锁定/PiP/终态/错误隐藏；常驻模式读取 LocalPlayerPersistentTitle 保持顶栏常驻并经 LocalPlayerTopBarTransition 驱动同一标题元素在常驻与呼出排版间连续过渡，操作区淡入淡出、顶部极弱渐变随 scrimAlpha 显隐；无痕徽标由 IncognitoBadgeHost 渲染并纳入顶栏布局流（竖屏位于标题块之后、横屏位于操作行下方），视频徽标使用 MediaOverlayTokens.scrim 与 OverlayTextPrimary，控制层隐藏时常驻标题复用同一组合纳入其标题与路径之后，其余场景由 PlayerScreenLayout 置于顶部独立兜底位，点按弹出非破坏性 AppConfirmSheet 确认弹层（默认焦点在取消、下滑关闭等于继续无痕，关闭后经 rememberFocusReturnOnDismiss 归还徽标焦点）确认后经 actions.disableIncognito 关闭无痕，语义描述仅补充关闭动作避免重复朗读可见文字；gestureHint 插槽在顶栏标题下方按流排布手势首次提示，不覆盖中央控制区；HUD 在自身组合读取 ui 状态并以 hudRevision 为 key 重建 PlayerHudPill 触发 polite liveRegion，避免高频 HUD 状态驱动整页重组；HUD 显隐只用 Motion.Enter.spec 淡入与 Motion.Exit.spec 淡出，无缩放。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.content.pm.PackageManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.ui.components.AppClickableSurface
import com.liyifan.oneframe.ui.components.AppConfirmSheet
import com.liyifan.oneframe.ui.components.AppConfirmSheetTexts
import com.liyifan.oneframe.ui.components.moveFocusOrClear
import com.liyifan.oneframe.ui.components.rememberFocusReturnOnDismiss
import com.liyifan.oneframe.ui.components.rememberTelevisionDevice
import com.liyifan.oneframe.ui.components.rememberTelevisionOverscanHorizontal
import com.liyifan.oneframe.ui.components.rememberTelevisionOverscanVertical
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppSize
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appColors

@Composable
internal fun BoxScope.PlayerTopBarOverlay(
    item: MediaItemEntity,
    isVideo: Boolean,
    controlsVisible: Boolean,
    hasPlaybackError: Boolean,
    incognitoActive: Boolean,
    isInPip: Boolean,
    actions: PlayerScreenActions,
    modifier: Modifier = Modifier,
    downFocusRequester: FocusRequester? = null,
    isEnded: Boolean = false,
    onSettingsClick: () -> Unit = actions.openSettingsSheet,
    settingsTriggerModifier: Modifier = Modifier,
    isLocked: Boolean = false,
    isLandscape: Boolean = true,
    gestureHint: (@Composable () -> Unit)? = null,
    folderName: String? = null,
) {
    val persistentTitle = LocalPlayerPersistentTitle.current
    val context = LocalContext.current
    val televisionUi = rememberTelevisionDevice()
    val supportsPictureInPicture = remember(context) {
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }
    val tvOverscanHorizontal = rememberTelevisionOverscanHorizontal()
    val tvOverscanVertical = rememberTelevisionOverscanVertical()
    val density = LocalDensity.current
    val enterOffsetPx = remember(density) { with(density) { Motion.Enter.offsetY.roundToPx() } }
    val exitOffsetPx = remember(density) { with(density) { Motion.Exit.offsetY.roundToPx() } }
    val topBarVisible = listOf(isInPip, isLocked, hasPlaybackError, isEnded).none { it } &&
        (controlsVisible || persistentTitle)
    val visibleFraction = if (controlsVisible) 1f else 0f
    val titleExpansionFraction by animateFloatAsState(
        targetValue = visibleFraction,
        animationSpec = Motion.medium,
        label = "player-title-expansion",
    )
    val actionsAlpha by animateFloatAsState(
        targetValue = visibleFraction,
        animationSpec = Motion.short,
        label = "player-topbar-actions",
    )
    val scrimAlpha by animateFloatAsState(
        targetValue = if (isVideo) visibleFraction else 0f,
        animationSpec = Motion.short,
        label = "player-topbar-scrim",
    )
    val transitionState = PlayerTopBarTransitionState(
        actionsVisible = controlsVisible,
        actionsAlpha = actionsAlpha,
        titleExpansionFraction = titleExpansionFraction,
        scrimAlpha = scrimAlpha,
    )
    val badgeModifier = Modifier.padding(
        start = AppSpacing.cardPaddingCompact + tvOverscanHorizontal,
        top = Spacing.s8,
    )
    val hintModifier = Modifier
        .fillMaxWidth()
        .padding(
            start = AppSpacing.cardPaddingCompact + tvOverscanHorizontal,
            end = AppSpacing.cardPaddingCompact + tvOverscanHorizontal,
            bottom = AppSpacing.inlineGap + tvOverscanVertical,
        )
    AnimatedVisibility(
        visible = topBarVisible,
        modifier = Modifier.align(Alignment.TopCenter),
        enter = fadeIn(animationSpec = Motion.Enter.spec) +
            slideInVertically(animationSpec = Motion.shortSpring<IntOffset>()) { enterOffsetPx },
        exit = fadeOut(animationSpec = Motion.Exit.spec) +
            slideOutVertically(animationSpec = Motion.microSpring<IntOffset>()) { exitOffsetPx },
    ) {
        CompositionLocalProvider(LocalPlayerTopBarTransition provides transitionState) {
            Column(modifier = Modifier.fillMaxWidth().then(modifier)) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    TopBarOverlay(
                        item = item,
                        onBack = actions.onBack,
                        folderName = folderName,
                        withScrim = isVideo,
                        showTitle = isVideo,
                        showPipButton = isVideo && !televisionUi && supportsPictureInPicture,
                        onPipClick = actions.enterPip,
                        showFullscreenButton = isVideo && !televisionUi,
                        onFullscreenClick = { actions.toggleFullscreenOrientation(isLandscape) },
                        isLandscape = isLandscape,
                        showSettingsButton = true,
                        onSettingsClick = onSettingsClick,
                        settingsTriggerModifier = settingsTriggerModifier,
                        downFocusRequester = downFocusRequester,
                    )
                }
                if (persistentTitle || controlsVisible) {
                    IncognitoBadgeHost(
                        incognitoActive = incognitoActive,
                        isVideo = isVideo,
                        actions = actions,
                        modifier = badgeModifier,
                    )
                }
                if (controlsVisible) {
                    gestureHint?.let { hint ->
                        Box(modifier = hintModifier) {
                            hint()
                        }
                    }
                }
            }
        }
    }
}

/** 无痕播放徽标：可点弹出关闭确认；布局位置由调用方顶栏/常驻标题/独立兜底流决定。 */
@Composable
internal fun IncognitoBadgeHost(
    incognitoActive: Boolean,
    isVideo: Boolean,
    actions: PlayerScreenActions,
    modifier: Modifier = Modifier,
) {
    if (!incognitoActive) return
    var confirmDisableIncognito by remember { mutableStateOf(false) }
    var pendingDisable by remember { mutableStateOf(false) }
    val badgeFocusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val badgeText = stringResource(R.string.player_incognito_badge)
    val disableLabel = stringResource(R.string.player_incognito_disable_action)
    AppClickableSurface(
        onClick = { confirmDisableIncognito = true },
        modifier = modifier
            .heightIn(min = AppComponentTokens.TouchTarget)
            .focusRequester(badgeFocusRequester)
            .semantics { stateDescription = disableLabel },
        shape = MaterialTheme.shapes.extraSmall,
        color = if (isVideo) {
            MediaOverlayTokens.scrim
        } else {
            appColors.surfaceElevated
        },
        contentColor = if (isVideo) MediaOverlayTokens.OverlayTextPrimary else appColors.textSecondary,
    ) {
        Text(
            text = badgeText,
            style = MaterialTheme.typography.labelSmall,
            color = if (isVideo) MediaOverlayTokens.OverlayTextPrimary else appColors.textSecondary,
            modifier = Modifier.padding(
                horizontal = Spacing.s12,
                vertical = Spacing.s8,
            ),
        )
    }
    if (confirmDisableIncognito) {
        AppConfirmSheet(
            texts = AppConfirmSheetTexts(
                title = stringResource(R.string.player_incognito_disable_title),
                message = stringResource(R.string.player_incognito_disable_message),
                confirmText = stringResource(R.string.player_incognito_disable_confirm),
                dismissText = stringResource(R.string.player_incognito_disable_keep),
            ),
            onConfirm = {
                // 先关弹层让焦点归还生效，再在下一帧关闭无痕并把焦点移到下一个可聚焦控件。
                confirmDisableIncognito = false
                pendingDisable = true
            },
            onDismiss = { confirmDisableIncognito = false },
        )
    }
    rememberFocusReturnOnDismiss(
        visible = confirmDisableIncognito,
        restoreRequester = badgeFocusRequester,
    )
    LaunchedEffect(pendingDisable) {
        if (!pendingDisable) return@LaunchedEffect
        pendingDisable = false
        actions.disableIncognito()
        withFrameNanos { }
        focusManager.moveFocusOrClear()
    }
}

@Composable
internal fun BoxScope.PlayerHudOverlay(
    ui: PlayerScreenState,
    isInPip: Boolean,
    suppressed: Boolean = false,
) {
    // 底部弹层或标签弹层可见时由 SheetFeedbackOverlay/弹层窗口独占 HUD 播报，主窗口不渲染以免双 polite liveRegion。
    if (suppressed) return
    val hud = ui.hud
    val visible = !isInPip && ui.hudVisible && hud != null
    AnimatedVisibility(
        visible = visible,
        modifier = Modifier
            .matchParentSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
        enter = fadeIn(animationSpec = Motion.Enter.spec),
        exit = fadeOut(animationSpec = Motion.Exit.spec),
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            hud?.let { currentHud ->
                key(ui.hudRevision) {
                    PlayerHudPill(
                        hud = currentHud,
                        modifier = Modifier.offset(y = (-AppSize.PlayerHudVerticalOffset)),
                    )
                }
            }
        }
    }
}
