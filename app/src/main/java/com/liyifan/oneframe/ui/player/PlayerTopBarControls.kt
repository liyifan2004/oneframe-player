/*
[INPUT]: 依赖 Compose 布局/背景/焦点/图标与文本、rememberAppWindowSize/rememberTelevisionDevice/TelevisionOverscan、MediaOverlayTokens、AppTextStyles、AppSpacing、domain.MediaType、data.MediaItemEntity、同包 canApplyPlayerOrientation 与 R.string.player_* 资源
[OUTPUT]: 导出 TopBarOverlay、MediaItemEntity.displayDirectory、PlayerTitleHeader 与 playerTitleText/playerPathText/externalMediaDirectory 纯规则；文件内私有可组合 TopBarActionParams、TopBarActionButtons、TopBarBackButton、TopBarTitleBlock 与 overlayScrimBrush
[POS]: ui/player 的顶栏控制层组件。TopBarOverlay 统一横竖屏标题布局与返回/全屏/画中画/设置操作行，全屏按钮经 canApplyPlayerOrientation 隐藏于分屏、多窗口或电视；返回与操作按钮统一 48dp 触达、24dp 图标且操作行间距取 AppSpacing.controlGap；PlayerTitleHeader 为顶栏与常驻标题共用标题组件：主行取文件名去扩展名用 AppTextStyles.display 单行省略并声明 heading，副行优先取 已导入文件夹名/相对路径（含根目录文件）用 AppTextStyles.caption 单行省略，文件夹名缺失或空白时退回仅相对路径且根目录文件与文件名相等时不重复显示副行，外部媒体（relativePath 为空）回退 URI 所在目录；playerPathText 接收可选 folderName；遮罩经 overlayScrimBrush 由 MediaOverlayTokens.scrimColors 构造。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.content.pm.PackageManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.ui.components.AppFocusIconButton
import com.liyifan.oneframe.ui.components.appTopSafeInsets
import com.liyifan.oneframe.ui.components.rememberAppWindowSize
import com.liyifan.oneframe.ui.components.rememberTelevisionDevice
import com.liyifan.oneframe.ui.components.rememberTelevisionOverscanHorizontal
import com.liyifan.oneframe.ui.components.rememberTelevisionOverscanVertical
import com.liyifan.oneframe.ui.findActivity
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppSize
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.MotionDuration
import com.liyifan.oneframe.ui.theme.MotionEasing
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appColors

/** 媒体相对路径的所在目录部分；根目录文件返回空字符串。 */
fun MediaItemEntity.displayDirectory(): String = relativePath.substringBeforeLast('/', missingDelimiterValue = "")

/** 播放页标题主行：文件名去掉扩展名，文件名空时回退原标题，去扩展名为空时回退原名。 */
internal fun playerTitleText(item: MediaItemEntity): String {
    val raw = item.fileName.ifBlank { item.title }
    return raw.substringBeforeLast('.').ifBlank { raw }
}

/**
 * 播放页标题副行：已导入文件夹名 + 相对路径（如 A/B/c.mp4，根目录文件 A/c.mp4）。
 * 文件夹名缺失或空白时退回仅相对路径，根目录文件与文件名相同则不重复显示；外部媒体回退 URI 所在目录。
 */
internal fun playerPathText(item: MediaItemEntity, folderName: String? = null): String {
    val relative = item.relativePath
    if (relative.isNotBlank()) {
        val folder = folderName?.takeIf { it.isNotBlank() }
        if (folder != null) return "$folder/$relative"
        return if (relative == item.fileName) "" else relative
    }
    return externalMediaDirectory(item.uri)
}

/** 从外部媒体 URI 推导所在目录：去掉查询与片段后截取最后一个斜杠之前；无有效目录返回空字符串。 */
internal fun externalMediaDirectory(uri: String): String {
    val trimmed = uri.trim()
    if (trimmed.isEmpty()) return ""
    val withoutQuery = trimmed.substringBefore('?').substringBefore('#')
    val lastSlash = withoutQuery.lastIndexOf('/')
    if (lastSlash <= 0) return ""
    val schemeSeparator = withoutQuery.indexOf("://")
    if (schemeSeparator >= 0 && lastSlash <= schemeSeparator + 2) return ""
    return withoutQuery.substring(0, lastSlash)
}

/** 顶栏与常驻标题共用的两行标题组件：大字文件名去扩展名，小字含已导入文件夹名的完整路径。 */
@Composable
internal fun PlayerTitleHeader(
    item: MediaItemEntity,
    foreground: Color,
    secondaryForeground: Color,
    modifier: Modifier = Modifier,
    folderName: String? = null,
) {
    val title = playerTitleText(item)
    val path = playerPathText(item, folderName)
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = title,
            style = AppTextStyles.display,
            color = foreground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() },
        )
        if (path.isNotEmpty()) {
            Spacer(Modifier.height(AppSpacing.tightGap))
            Text(
                text = path,
                style = AppTextStyles.caption,
                color = secondaryForeground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 将 MediaOverlayTokens 的 alpha 色标转换为黑色遮罩 Brush。 */
internal fun overlayScrimBrush(stops: List<Pair<Float, Float>>): Brush = Brush.verticalGradient(
    *MediaOverlayTokens.scrimColors(stops).toTypedArray(),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TopBarOverlay(
    item: MediaItemEntity,
    onBack: () -> Unit,
    folderName: String? = null,
    withScrim: Boolean = false,
    showTitle: Boolean = true,
    showPipButton: Boolean = false,
    onPipClick: () -> Unit = {},
    showFullscreenButton: Boolean = false,
    onFullscreenClick: () -> Unit = {},
    isLandscape: Boolean = false,
    showSettingsButton: Boolean = false,
    onSettingsClick: () -> Unit = {},
    settingsTriggerModifier: Modifier = Modifier,
    downFocusRequester: FocusRequester? = null,
) {
    val foreground = if (withScrim) MediaOverlayTokens.OverlayTextPrimary else appColors.textPrimary
    val secondaryForeground = if (withScrim) MediaOverlayTokens.overlayText else appColors.textSecondary
    val actionTint = if (withScrim) MediaOverlayTokens.overlayText else appColors.textSecondary
    val scrimModifier = if (withScrim) {
        Modifier.background(overlayScrimBrush(MediaOverlayTokens.TopBarScrimStops))
    } else {
        Modifier
    }
    val windowSize = rememberAppWindowSize()
    val context = LocalContext.current
    val televisionUi = rememberTelevisionDevice()
    val activity = remember(context) { context.findActivity() }
    val supportsPictureInPicture = remember(context) {
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }
    val tvOverscanHorizontal = rememberTelevisionOverscanHorizontal()
    val tvOverscanVertical = rememberTelevisionOverscanVertical()
    val isPortrait = windowSize.heightDp >= windowSize.widthDp
    val stackTitleBelow = showTitle && isPortrait
    val isInMultiWindow = activity?.isInMultiWindowMode == true
    val fullscreenAllowed = showFullscreenButton &&
        canApplyPlayerOrientation(
            widthDp = windowSize.widthDp,
            heightDp = windowSize.heightDp,
            isTv = televisionUi,
            isInMultiWindow = isInMultiWindow,
        )
    val downRequester = downFocusRequester
    val downFocusModifier = if (downRequester != null) {
        Modifier.focusProperties { down = downRequester }
    } else {
        Modifier
    }
    val fullscreenRotation = animateFloatAsState(
        targetValue = if (isLandscape) 90f else 0f,
        animationSpec = tween(MotionDuration.Comfortable, easing = MotionEasing.Emphasized),
        label = "fullscreen-icon-rotation",
    )

    val actionParams = TopBarActionParams(
        item = item,
        showFullscreenButton = fullscreenAllowed,
        televisionUi = televisionUi,
        isLandscape = isLandscape,
        fullscreenRotation = fullscreenRotation,
        actionTint = actionTint,
        onFullscreenClick = onFullscreenClick,
        showPipButton = showPipButton,
        supportsPictureInPicture = supportsPictureInPicture,
        onPipClick = onPipClick,
        showSettingsButton = showSettingsButton,
        onSettingsClick = onSettingsClick,
        settingsTriggerModifier = settingsTriggerModifier,
        downFocusModifier = downFocusModifier,
    )
    val containerModifier = Modifier
        .fillMaxWidth()
        .then(scrimModifier)
        .windowInsetsPadding(appTopSafeInsets())
        .padding(
            horizontal = AppSpacing.tightGap + tvOverscanHorizontal,
            vertical = AppSpacing.tightGap + tvOverscanVertical,
        )

    if (stackTitleBelow) {
        Column(modifier = containerModifier) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TopBarBackButton(
                    televisionUi = televisionUi,
                    foreground = foreground,
                    downFocusModifier = downFocusModifier,
                    onBack = onBack,
                )
                Spacer(Modifier.weight(1f))
                TopBarActionButtons(actionParams)
            }
            TopBarTitleBlock(
                item = item,
                folderName = folderName,
                foreground = foreground,
                secondaryForeground = secondaryForeground,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    } else {
        Row(
            modifier = containerModifier,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TopBarBackButton(
                televisionUi = televisionUi,
                foreground = foreground,
                downFocusModifier = downFocusModifier,
                onBack = onBack,
            )
            if (showTitle) {
                TopBarTitleBlock(
                    item = item,
                    folderName = folderName,
                    foreground = foreground,
                    secondaryForeground = secondaryForeground,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            TopBarActionButtons(actionParams)
        }
    }
}

private data class TopBarActionParams(
    val item: MediaItemEntity,
    val showFullscreenButton: Boolean,
    val televisionUi: Boolean,
    val isLandscape: Boolean,
    val fullscreenRotation: State<Float>,
    val actionTint: Color,
    val onFullscreenClick: () -> Unit,
    val showPipButton: Boolean,
    val supportsPictureInPicture: Boolean,
    val onPipClick: () -> Unit,
    val showSettingsButton: Boolean,
    val onSettingsClick: () -> Unit,
    val settingsTriggerModifier: Modifier,
    val downFocusModifier: Modifier,
)

@Composable
private fun TopBarActionButtons(params: TopBarActionParams) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (params.item.mediaType == MediaType.VIDEO) {
            if (params.showFullscreenButton && !params.televisionUi) {
                val fullscreenLabel = stringResource(
                    if (params.isLandscape) {
                        R.string.player_exit_fullscreen
                    } else {
                        R.string.player_force_landscape
                    },
                )
                val fullscreenHint = stringResource(R.string.player_force_landscape_hint)
                AppFocusIconButton(
                    onClick = params.onFullscreenClick,
                    modifier = Modifier.size(AppComponentTokens.IconButtonSize).then(params.downFocusModifier),
                    tooltip = fullscreenLabel,
                    tooltipDescription = fullscreenHint,
                ) {
                    Icon(
                        imageVector = if (params.isLandscape) {
                            AppIcons.ExitFullscreen
                        } else {
                            AppIcons.Fullscreen
                        },
                        contentDescription = fullscreenLabel,
                        tint = params.actionTint,
                        modifier = Modifier
                            .size(AppIconSize.s24)
                            .graphicsLayer { rotationZ = params.fullscreenRotation.value },
                    )
                }
            }
            if (params.showPipButton && !params.televisionUi && params.supportsPictureInPicture) {
                val pipLabel = stringResource(R.string.player_picture_in_picture)
                val pipHint = stringResource(R.string.player_pip_hint)
                AppFocusIconButton(
                    onClick = params.onPipClick,
                    modifier = Modifier.size(AppComponentTokens.IconButtonSize).then(params.downFocusModifier),
                    tooltip = pipLabel,
                    tooltipDescription = pipHint,
                ) {
                    Icon(
                        imageVector = AppIcons.PictureInPictureAlt,
                        contentDescription = pipLabel,
                        tint = params.actionTint,
                        modifier = Modifier.size(AppIconSize.s24),
                    )
                }
            }
        }
        if (params.showSettingsButton) {
            val settingsLabel = stringResource(R.string.player_player_settings)
            AppFocusIconButton(
                onClick = params.onSettingsClick,
                modifier = Modifier
                    .size(AppComponentTokens.IconButtonSize)
                    .then(params.downFocusModifier)
                    .then(params.settingsTriggerModifier),
                tooltip = settingsLabel,
            ) {
                Icon(
                    imageVector = AppIcons.Settings,
                    contentDescription = settingsLabel,
                    tint = params.actionTint,
                    modifier = Modifier.size(AppIconSize.s24),
                )
            }
        }
    }
}

@Composable
private fun TopBarBackButton(
    televisionUi: Boolean,
    foreground: Color,
    downFocusModifier: Modifier,
    onBack: () -> Unit,
) {
    if (televisionUi) return
    val backLabel = stringResource(R.string.player_back)
    AppFocusIconButton(
        onClick = onBack,
        modifier = Modifier.size(AppComponentTokens.IconButtonSize).then(downFocusModifier),
        tooltip = backLabel,
    ) {
        Icon(
            imageVector = AppIcons.ArrowBack,
            contentDescription = backLabel,
            tint = foreground,
            modifier = Modifier.size(AppIconSize.s24),
        )
    }
}

@Composable
private fun TopBarTitleBlock(
    item: MediaItemEntity,
    folderName: String?,
    foreground: Color,
    secondaryForeground: Color,
    modifier: Modifier,
) {
    PlayerTitleHeader(
        item = item,
        foreground = foreground,
        secondaryForeground = secondaryForeground,
        folderName = folderName,
        modifier = modifier
            .heightIn(min = AppSize.TouchTarget)
            .padding(horizontal = Spacing.s8, vertical = Spacing.s4),
    )
}
