/*
[INPUT]: 依赖 Compose 布局/背景/焦点与无障碍语义（invisibleToUser、clearAndSetSemantics、focusProperties）/图标与文本（TextStyle）、rememberAppWindowSize/rememberTelevisionDevice/TelevisionOverscan、LocalDensity、MediaOverlayTokens、AppTextStyles、AppSpacing、AppComponentTokens、domain.MediaType、data.MediaItemEntity、同包 rememberPlayerChromeInsets、playerChromeMetrics、resolvePlayerChromeOrientation、resolveAnimatedPlayerTitleTypography 与 R.string.player_* 资源
[OUTPUT]: 导出 TopBarOverlay、MediaItemEntity.displayDirectory、PlayerTitleHeader 与 playerTitleText/playerPathText/externalMediaDirectory 纯规则；文件内私有可组合 TopBarActionParams、TopBarActionButtons、TopBarBackButton、TopBarTitleBlock 与 overlayScrimBrush
[POS]: ui/player 的 A 顶部层唯一实现（横竖屏同构）：A1 按钮行（左返回，右全屏/画中画/设置，4dp 簇间距）恒在安全区最上方；A2 标题块位于 A1 下方，随 titleExpansionFraction 以同一曲线位移到安全区顶边并缩小变淡，常驻态贴顶；全屏按钮仅按视频与应用状态显隐（不因窗口尺寸或方向能力隐藏或禁用），图标与说明文案随当前横屏状态在进入全屏 / 退出全屏间切换；顶部渐变遮罩覆盖 topBarScrimHeight（144dp）高度；收起常驻态 A1 按钮行显式退出无障碍树与焦点遍历并禁用工具提示；PlayerTitleHeader 主行与路径行均 maxLines=1、softWrap=false、overflow=Ellipsis 单行省略。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.content.pm.PackageManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.invisibleToUser
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.ui.components.AppFocusIconButton
import com.liyifan.oneframe.ui.components.rememberAppWindowSize
import com.liyifan.oneframe.ui.components.rememberTelevisionDevice
import com.liyifan.oneframe.ui.components.rememberTelevisionOverscanHorizontal
import com.liyifan.oneframe.ui.components.rememberTelevisionOverscanVertical
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.Motion
import kotlin.math.roundToInt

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
    val typography = LocalPlayerTitleTypography.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = title,
            style = typography.titleStyle,
            color = foreground,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() },
        )
        if (path.isNotEmpty()) {
            Spacer(Modifier.height(AppSpacing.tightGap))
            Text(
                text = path,
                style = typography.pathStyle,
                color = secondaryForeground,
                maxLines = 1,
                softWrap = false,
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
    val transition = LocalPlayerTopBarTransition.current
    val expansionFraction = (transition.titleExpansionFraction ?: 1f).coerceIn(0f, 1f)
    val palette = resolveTopBarPalette(withScrim)
    val animatedTypography = resolveAnimatedPlayerTitleTypography(expansionFraction)
    val titleColors = resolveTopBarTitleColors(
        typography = animatedTypography,
        fallbackTitle = palette.foreground,
        fallbackSecondary = palette.secondaryForeground,
    )
    val titleForeground = titleColors.title
    val titleSecondaryForeground = titleColors.secondary
    val actionTint = palette.actionTint
    val windowSize = rememberAppWindowSize()
    val context = LocalContext.current
    val televisionUi = rememberTelevisionDevice()
    val supportsPictureInPicture = remember(context) {
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }
    val tvOverscanHorizontal = rememberTelevisionOverscanHorizontal()
    val tvOverscanVertical = rememberTelevisionOverscanVertical()
    val orientation = resolvePlayerChromeOrientation(windowSize.isLandscape)
    val metrics = playerChromeMetrics(orientation)
    val insets = rememberPlayerChromeInsets(
        orientation = orientation,
        extraTop = tvOverscanVertical,
        extraHorizontal = tvOverscanHorizontal,
    )
    val downFocusModifier = topBarDownFocusModifier(downFocusRequester)
    val fullscreenRotation = animateFloatAsState(
        targetValue = if (isLandscape) 90f else 0f,
        animationSpec = Motion.microSpring(),
        label = "fullscreen-icon-rotation",
    )
    val collapseDistancePx = with(LocalDensity.current) {
        (AppComponentTokens.IconButtonSize + metrics.rowGap).toPx()
    }
    val actionParams = TopBarActionParams(
        item = item,
        showFullscreenButton = showFullscreenButton,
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
        actionsVisible = transition.actionsVisible,
        actionsAlpha = transition.actionsAlpha,
        actionSpacing = metrics.actionButtonSpacing,
    )
    Box(modifier = Modifier.fillMaxWidth()) {
        TopBarScrimLayer(
            withScrim = withScrim,
            scrimAlpha = transition.scrimAlpha,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(metrics.scrimHeight),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = insets.top, start = insets.horizontal, end = insets.horizontal),
        ) {
            // A1 按钮行：恒在安全区最上方，左返回、右全屏/画中画/设置，组内 4dp 簇间距。
            // 收起常驻态时 A1 与上移后的 A2 标题容器重合，必须显式退出无障碍树且不可交互，不能只靠 alpha 0 隐藏。
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(AppComponentTokens.IconButtonSize)
                    .testTag(PLAYER_CHROME_TOP_ACTIONS_TAG)
                    .then(
                        if (transition.actionsVisible) {
                            Modifier
                        } else {
                            Modifier
                                .semantics { invisibleToUser() }
                                .focusProperties { canFocus = false }
                        },
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TopBarBackButton(
                    televisionUi = televisionUi,
                    foreground = titleForeground,
                    downFocusModifier = downFocusModifier,
                    onBack = onBack,
                )
                Spacer(Modifier.weight(1f))
                TopBarActionButtons(actionParams)
            }
            // A2 标题块：呼出态位于 A1 下方；随呼出分数沿同一曲线位移到安全区顶边并缩小变淡。
            if (showTitle) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = metrics.rowGap)
                        .offset {
                            IntOffset(
                                x = 0,
                                y = -(collapseDistancePx * (1f - expansionFraction)).roundToInt(),
                            )
                        }
                        .testTag(PLAYER_CHROME_TOP_TITLE_TAG),
                ) {
                    CompositionLocalProvider(LocalPlayerTitleTypography provides animatedTypography) {
                        TopBarTitleBlock(
                            item = item,
                            folderName = folderName,
                            foreground = titleForeground,
                            secondaryForeground = titleSecondaryForeground,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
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
    val actionsVisible: Boolean,
    val actionsAlpha: Float,
    val actionSpacing: Dp,
)

@Composable
private fun TopBarActionButtons(params: TopBarActionParams) {
    val hiddenModifier = if (params.actionsVisible) {
        Modifier
    } else {
        Modifier
            .focusProperties { canFocus = false }
            .clearAndSetSemantics { invisibleToUser() }
    }
    val visibilityModifier = Modifier
        .graphicsLayer { alpha = params.actionsAlpha }
        .then(hiddenModifier)
    val actionsFocusModifier = if (params.actionsVisible) {
        Modifier
    } else {
        Modifier.focusProperties { canFocus = false }
    }
    Row(
        modifier = visibilityModifier,
        horizontalArrangement = Arrangement.spacedBy(params.actionSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (params.item.mediaType == MediaType.VIDEO) {
            // 全屏/退出全屏能力不得依赖「是否允许进入全屏」的窗口判定：按钮恒显示且可点击，仅随状态切换图标与说明。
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
                    modifier = Modifier.size(AppComponentTokens.IconButtonSize).then(params.downFocusModifier).then(actionsFocusModifier),
                    enabled = params.actionsVisible,
                    tooltip = fullscreenLabel.takeIf { params.actionsVisible },
                    tooltipDescription = fullscreenHint.takeIf { params.actionsVisible },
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
                    modifier = Modifier.size(AppComponentTokens.IconButtonSize).then(params.downFocusModifier).then(actionsFocusModifier),
                    enabled = params.actionsVisible,
                    tooltip = pipLabel.takeIf { params.actionsVisible },
                    tooltipDescription = pipHint.takeIf { params.actionsVisible },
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
                    .then(params.settingsTriggerModifier)
                    .then(actionsFocusModifier),
                enabled = params.actionsVisible,
                tooltip = settingsLabel.takeIf { params.actionsVisible },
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
    val transition = LocalPlayerTopBarTransition.current
    val backLabel = stringResource(R.string.player_back)
    AppFocusIconButton(
        onClick = onBack,
        modifier = Modifier
            .size(AppComponentTokens.IconButtonSize)
            .then(downFocusModifier)
            .graphicsLayer { alpha = transition.actionsAlpha }
            .then(
                if (transition.actionsVisible) {
                    Modifier
                } else {
                    Modifier
                        .focusProperties { canFocus = false }
                        .clearAndSetSemantics { invisibleToUser() }
                },
            ),
        enabled = transition.actionsVisible,
        tooltip = backLabel.takeIf { transition.actionsVisible },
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
        modifier = modifier,
    )
}
