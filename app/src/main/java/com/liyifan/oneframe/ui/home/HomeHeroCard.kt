/*
[INPUT]: 依赖 Compose foundation（clickable、interaction.MutableInteractionSource、Brush/布局/FlowRow）、Material3（Icon、Text）、runtime（remember）、ui（Modifier、testTag、semantics.Role、platform.LocalDensity）、ui.res.stringResource 与 R.string.home_* 资源；依赖同包 ContinueCardState、WIDE_HERO_ASPECT_RATIO、wideHeroMinHeight、heroProgressStacksVertically；依赖 ui.components（MediaThumbnail、PlaybackProgressBar、AppIconButton、AppIconButtonOptions、AppClickableSurface、LocalAppHaptics、HapticTier、interactivePointerIcon）、ui.navigation（LocalMediaSharedTransitionActive、rememberMediaSharedContainerModifier、shouldHideSharedContainerOverlays）、ui.formatDuration、ui.formatPlaybackTime、ui.theme（AppRadii、Spacing、AppSpacing、AppComponentTokens、AppIconSize、AppIcons、AppHomeLayout、AppLayout、AppTextStyles、AppTransparent、MediaOverlayTokens、rememberAppFocusIndication、tabular）、data.progressFraction 与 domain.MediaWatchStatusPolicy
[OUTPUT]: 导出 internal 可组合 ContinueHeroCard 与测试标签常量 HERO_CARD_TAG、HERO_PRIMARY_ACTION_TAG、HERO_NEXT_ACTION_TAG；文件内私有可组合 HeroPrimaryButton
[POS]: ui/home 的继续观看 Hero 卡片。整卡为 Role.Button 可点击表面：根 Box 经 clip(AppRadii.card) 后挂 clickable + rememberAppFocusIndication(cornerRadius = AppRadii.card, drawPressOverlay = true)，并经 rememberMediaSharedContainerModifier(primary.id, AppRadii.card) 挂载播放页共享容器（heroModifier.clip(shape).testTag(HERO_CARD_TAG).then(sharedContainerModifier) 后接点击语义），共享转场进行中经 shouldHideSharedContainerOverlays 隐藏渐变遮罩与文案/按钮层只保留封面画面，按压覆盖层覆盖整卡并触发 TAP 触觉播放主媒体；内部主播放/下一项/打开目录按钮各自独立消费点击且不触发整卡。卡片始终展示最近播放条目本身：主按钮按当前进度区分「继续播放」与「重新播放」，条目下方恒显示当前播放进度（MediaWatchStatusPolicy.currentPlaybackPositionMs，忽略已播完标签；大字号 ≥1.3× 改为上下两行）与进度条，次级「下一个」仅在存在同目录下一项时出现；根 Box 与内容容器均 propagateMinConstraints=true，使高度约束仅设 min 时遮罩与内容列同铺满整卡而底部不露封面亮条。宽屏 ≥840dp 经 BoxWithConstraints 以可用宽与 AppLayout.bannerMaxWidth 限制并按 maxOf(w / 16:9, wideHeroMinHeight(fontScale)) 显式定高；卡片圆角与按钮圆角取 AppRadii.card / AppRadii.control；封面经 MediaThumbnail 隐藏占位图标（showPlaceholderIcon=false）直接露出生成封面；目录按钮为带必填 hint 的 AppIconButton（overlayText 图标色），主按钮使用主题 accent 实底 + onAccent 文字与 12dp 圆角、按压走共享 AppClickableSurface 覆盖层并接收 primaryActionModifier 供初始焦点直达，次级按钮取 AppTransparent 底无描边 + overlayText 文字并走同一共享按压覆盖层，按钮图标 16dp；封面 MediaThumbnail 传 clipToShape = false 由根卡片单层 clip(shape) 完成圆角裁切，消除双层圆角裁切抗锯齿透底亮边。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
*/

package com.liyifan.oneframe.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.progressFraction
import com.liyifan.oneframe.domain.MediaWatchStatusPolicy
import com.liyifan.oneframe.ui.components.AppClickableSurface
import com.liyifan.oneframe.ui.components.AppIconButton
import com.liyifan.oneframe.ui.components.AppIconButtonOptions
import com.liyifan.oneframe.ui.components.HapticTier
import com.liyifan.oneframe.ui.components.LocalAppHaptics
import com.liyifan.oneframe.ui.components.MediaThumbnail
import com.liyifan.oneframe.ui.components.PlaybackProgressBar
import com.liyifan.oneframe.ui.components.interactivePointerIcon
import com.liyifan.oneframe.ui.formatDuration
import com.liyifan.oneframe.ui.formatPlaybackTime
import com.liyifan.oneframe.ui.navigation.LocalMediaSharedTransitionActive
import com.liyifan.oneframe.ui.navigation.rememberMediaSharedContainerModifier
import com.liyifan.oneframe.ui.navigation.shouldHideSharedContainerOverlays
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppHomeLayout
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppLayout
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.AppTransparent
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndication
import com.liyifan.oneframe.ui.theme.tabular

internal const val HERO_CARD_TAG: String = "home_continue_hero_card"
internal const val HERO_PRIMARY_ACTION_TAG: String = "home_continue_hero_primary"
internal const val HERO_NEXT_ACTION_TAG: String = "home_continue_hero_next"

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ContinueHeroCard(
    card: ContinueCardState,
    onPlayItem: (Long) -> Unit,
    onOpenDirectory: () -> Unit = {},
    modifier: Modifier = Modifier,
    isLandscape: Boolean = false,
    wideLayout: Boolean = false,
    primaryActionModifier: Modifier = Modifier,
) {
    val primary = card.primaryItem
    val lastPlayed = card.lastPlayedItem
    val currentPositionMs = MediaWatchStatusPolicy.currentPlaybackPositionMs(
        positionMs = lastPlayed.positionMs,
        durationMs = lastPlayed.durationMs,
        lastPlayedAt = lastPlayed.lastPlayedAt,
    )
    val progress = lastPlayed.progressFraction()
    val remainingMs = (lastPlayed.durationMs - currentPositionMs).coerceAtLeast(0L)
    val shape = RoundedCornerShape(AppRadii.card)
    val secondaryButtonShape = RoundedCornerShape(AppRadii.control)
    val primaryLabel = stringResource(
        if (card.isResume) R.string.home_continue_play else R.string.home_replay,
    )
    val heroLabel = stringResource(
        if (card.isResume) R.string.home_continue_watching else R.string.home_replay,
    )
    val watchedProgress = stringResource(
        R.string.home_watched_progress_format,
        formatDuration(currentPositionMs),
        formatDuration(lastPlayed.durationMs),
    )
    val remainingLabel = stringResource(
        R.string.home_remaining_format,
        formatPlaybackTime(remainingMs),
    )
    val nextLabel = stringResource(R.string.home_action_next)
    val openFolderLabel = stringResource(
        R.string.home_open_containing_folder_format,
        primary.title,
    )
    val fontScale = LocalDensity.current.fontScale
    val stackProgressText = heroProgressStacksVertically(fontScale)
    val haptics = LocalAppHaptics.current
    val interactionSource = remember { MutableInteractionSource() }
    val focusIndication = rememberAppFocusIndication(
        cornerRadius = AppRadii.card,
        drawPressOverlay = true,
    )
    val sharedContainerModifier = rememberMediaSharedContainerModifier(
        mediaId = primary.id,
        clipShape = shape,
    )
    val hideSharedContent = shouldHideSharedContainerOverlays(
        mediaId = primary.id,
        transitionActive = LocalMediaSharedTransitionActive.current,
    )
    val sharedContentAlphaModifier = Modifier.graphicsLayer {
        alpha = if (hideSharedContent) 0f else 1f
    }

    val heroContainerModifier = if (wideLayout) {
        modifier
            .widthIn(max = AppLayout.bannerMaxWidth)
            .fillMaxWidth()
    } else {
        modifier.fillMaxWidth()
    }
    BoxWithConstraints(modifier = heroContainerModifier) {
        val heroModifier = if (wideLayout) {
            val heroHeight = maxOf(
                maxWidth / WIDE_HERO_ASPECT_RATIO,
                wideHeroMinHeight(fontScale),
            )
            Modifier
                .widthIn(max = AppLayout.bannerMaxWidth)
                .fillMaxWidth()
                .height(heroHeight)
        } else {
            Modifier
                .fillMaxWidth()
                .heightIn(
                    min = if (isLandscape) {
                        AppHomeLayout.heroMinHeightLandscape
                    } else {
                        AppHomeLayout.heroMinHeightPortrait
                    },
                )
        }
        Box(
            modifier = heroModifier
                .clip(shape)
                .testTag(HERO_CARD_TAG)
                .then(sharedContainerModifier)
                .interactivePointerIcon()
                .clickable(
                    interactionSource = interactionSource,
                    indication = focusIndication,
                    role = Role.Button,
                    onClickLabel = primaryLabel,
                    onClick = {
                        haptics.perform(HapticTier.TAP)
                        onPlayItem(primary.id)
                    },
                ),
            propagateMinConstraints = true,
        ) {
            MediaThumbnail(
                uri = primary.uri,
                mediaType = primary.mediaType,
                modifier = Modifier.matchParentSize(),
                shape = shape,
                iconSize = AppIconSize.empty,
                showBorder = false,
                showPlaceholderIcon = false,
                clipToShape = false,
            )
            Box(
                modifier = Modifier.fillMaxSize().then(sharedContentAlphaModifier),
                propagateMinConstraints = true,
            ) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                colorStops = MediaOverlayTokens.scrimColors(MediaOverlayTokens.HeroScrimStops)
                                    .toTypedArray(),
                            ),
                        ),
                )
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(horizontal = Spacing.s16, vertical = Spacing.s12),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = heroLabel,
                            style = AppTextStyles.label,
                            color = MediaOverlayTokens.overlayText,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(Spacing.s4))
                        AppIconButton(
                            icon = AppIcons.FolderOpen,
                            hint = openFolderLabel,
                            onClick = onOpenDirectory,
                            options = AppIconButtonOptions(tint = MediaOverlayTokens.overlayText),
                        )
                    }
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = primary.title,
                            style = AppTextStyles.display,
                            color = MediaOverlayTokens.OverlayTextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(AppSpacing.tightGap))
                        if (stackProgressText) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(Spacing.s4),
                            ) {
                                Text(
                                    text = watchedProgress,
                                    style = AppTextStyles.caption.tabular(),
                                    color = MediaOverlayTokens.overlayTextSoft,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = remainingLabel,
                                    style = AppTextStyles.caption.tabular(),
                                    color = MediaOverlayTokens.overlayTextSoft,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = watchedProgress,
                                    style = AppTextStyles.caption.tabular(),
                                    color = MediaOverlayTokens.overlayTextSoft,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.width(Spacing.s4))
                                Text(
                                    text = remainingLabel,
                                    style = AppTextStyles.caption.tabular(),
                                    color = MediaOverlayTokens.overlayTextSoft,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Spacer(Modifier.height(AppSpacing.inlineGap))
                        PlaybackProgressBar(progress = progress.coerceAtLeast(0.02f))
                        Spacer(Modifier.height(AppSpacing.inlineGap))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
                        ) {
                            HeroPrimaryButton(
                                text = primaryLabel,
                                onClick = { onPlayItem(primary.id) },
                                leadingIcon = AppIcons.PlayArrow,
                                modifier = primaryActionModifier,
                            )
                            card.nextItem?.let { next ->
                                AppClickableSurface(
                                    onClick = { onPlayItem(next.id) },
                                    shape = secondaryButtonShape,
                                    color = AppTransparent,
                                    contentColor = MediaOverlayTokens.overlayText,
                                    focusCornerRadius = AppRadii.control,
                                    modifier = Modifier
                                        .testTag(HERO_NEXT_ACTION_TAG)
                                        .heightIn(min = AppComponentTokens.ButtonHeight),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = Spacing.s20, vertical = Spacing.s8),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.SkipNext,
                                            contentDescription = null,
                                            modifier = Modifier.size(AppIconSize.inline),
                                        )
                                        Spacer(Modifier.width(Spacing.s8))
                                        Text(
                                            text = nextLabel,
                                            style = AppTextStyles.label,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroPrimaryButton(
    text: String,
    onClick: () -> Unit,
    leadingIcon: ImageVector,
    modifier: Modifier = Modifier,
) {
    val palette = appDesignPalette
    AppClickableSurface(
        onClick = onClick,
        shape = RoundedCornerShape(AppRadii.control),
        color = palette.accent,
        contentColor = palette.onAccent,
        focusCornerRadius = AppRadii.control,
        hapticTier = HapticTier.PRIMARY,
        modifier = modifier
            .testTag(HERO_PRIMARY_ACTION_TAG)
            .heightIn(min = AppComponentTokens.ButtonHeight),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.s20, vertical = Spacing.s8),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = palette.onAccent,
                modifier = Modifier.size(AppIconSize.inline),
            )
            Spacer(Modifier.width(Spacing.s8))
            Text(
                text = text,
                style = AppTextStyles.label,
                color = palette.onAccent,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
