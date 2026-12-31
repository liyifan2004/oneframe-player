/*
[INPUT]: 依赖 Compose foundation（ExperimentalFoundationApi、LocalIndication、border、background、combinedClickable、hoverable、clip、布局 FlowRow/Box/Row/Spacer/padding/size/width/widthIn）、Material3（Icon、MaterialTheme、Text、minimumInteractiveComponentSize）、语义（Role、contentDescription、semantics）、runtime（Composable、remember）、ui.res.stringResource、R.string 的 media_* 与 components_* 资源；依赖 domain（MediaWatchStatus、MediaWatchStatusPolicy、TagSummary）、ui.formatDuration、ui.theme（tabular、AppComponentTokens、AppIconSize、AppIcons、AppRadii、AppTextStyles、Spacing、appDesignPalette）与同包 HapticTier、LocalAppHaptics、HintBubblePopup、ProvideHintLongPressTimeout、rememberHintVisibilityState
[OUTPUT]: 导出 WatchStatusBadge（micro 等宽单行徽标：已完看 Check + accentSoft/onAccentSoft，播放中仅文本 + surfaceSunken/textPrimary，不借 PlayArrow）、PlaybackProgressBadge（目录外当前播放进度徽标「播放到 时间」，不展示已播完标签）、MediaTagChips（surfaceSunken/textSecondary 中性标签芯片、Sell 标签图标与最多 2 个标签 +N、FlowRow 窄列自动换行、点击 tap 触觉）、watchStatusLabel 可组合函数与 internal resolveWatchStatusBadgeStatus 纯规则（均接受可选 lastPlayedAt 与 isWatchedCompleted 委托 MediaWatchStatusPolicy）
[POS]: ui/components 的媒体状态标注原子。WatchStatusBadge 仅服务「已导入文件夹」视图（显示播放中 N%/已播完）；搜索、收藏等目录外位置改用 PlaybackProgressBadge 经 MediaWatchStatusPolicy.currentPlaybackPositionMs 展示当前播放进度（播放到 mm:ss），无有效进度时不渲染；未看由 resolveWatchStatusBadgeStatus 返回 null 隐藏徽标以降低视觉噪音；非交互状态徽标仅用 surfaceSunken 底色 + textPrimary 文字不描边；可点击标签与添加入口保留 borderControl 1dp 描边标识可操作性；徽标文字统一 micro 字阶单行 Ellipsis；标签行经 FlowRow 在窄列换行不裁切；可点击标签的 onClickLabel 说明「编辑标签：{标签名}」，已有标签时添加入口使用 AppIcons.Add 图标且可访问名称为「添加标签」，外层热区 ≥48dp 且相邻可点控件间距 8dp；无文字添加入口经 TagChipHitTarget 的 hint 走 rememberHintVisibilityState + ProvideHintLongPressTimeout + hoverable + combinedClickable(onLongClick) + HintBubblePopup 长按 400ms 或悬停 500ms 显示说明气泡。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.MediaWatchStatus
import com.liyifan.oneframe.domain.MediaWatchStatusPolicy
import com.liyifan.oneframe.domain.TagSummary
import com.liyifan.oneframe.ui.formatDuration
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.tabular

@Composable
fun watchStatusLabel(
    positionMs: Long,
    durationMs: Long,
    lastPlayedAt: Long? = null,
    isWatchedCompleted: Boolean = false,
): String = when (MediaWatchStatusPolicy.status(positionMs, durationMs, lastPlayedAt, isWatchedCompleted)) {
    MediaWatchStatus.WATCHED -> stringResource(R.string.media_status_watched)
    MediaWatchStatus.UNWATCHED -> stringResource(R.string.media_status_unwatched)
    MediaWatchStatus.IN_PROGRESS -> {
        val percent = MediaWatchStatusPolicy.progressPercent(positionMs, durationMs) ?: 0
        stringResource(R.string.media_status_in_progress_format, percent)
    }
}

/**
 * 徽标展示状态：未看是媒体库默认态返回 null（不渲染徽标），其余返回对应状态供徽标渲染；
 * 抽出为纯函数便于 JVM 单测锁定隐藏逻辑。
 */
internal fun resolveWatchStatusBadgeStatus(
    positionMs: Long,
    durationMs: Long,
    lastPlayedAt: Long? = null,
    isWatchedCompleted: Boolean = false,
): MediaWatchStatus? = MediaWatchStatusPolicy
    .status(positionMs, durationMs, lastPlayedAt, isWatchedCompleted)
    .takeUnless { it == MediaWatchStatus.UNWATCHED }

@Composable
fun WatchStatusBadge(
    positionMs: Long,
    durationMs: Long,
    modifier: Modifier = Modifier,
    lastPlayedAt: Long? = null,
    isWatchedCompleted: Boolean = false,
) {
    val palette = appDesignPalette
    val status = resolveWatchStatusBadgeStatus(
        positionMs = positionMs,
        durationMs = durationMs,
        lastPlayedAt = lastPlayedAt,
        isWatchedCompleted = isWatchedCompleted,
    ) ?: return
    val label = watchStatusLabel(positionMs, durationMs, lastPlayedAt, isWatchedCompleted)
    val container = when (status) {
        MediaWatchStatus.WATCHED -> palette.surfaceSunken
        MediaWatchStatus.IN_PROGRESS -> palette.surfaceSunken
        MediaWatchStatus.UNWATCHED -> return
    }
    val content = when (status) {
        MediaWatchStatus.WATCHED -> palette.textPrimary
        MediaWatchStatus.IN_PROGRESS -> palette.textPrimary
        MediaWatchStatus.UNWATCHED -> return
    }
    val shape = RoundedCornerShape(AppRadii.small)
    Box(
        modifier = modifier
            .clip(shape)
            .background(container),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.s4, vertical = AppComponentTokens.BadgePaddingVertical),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (status == MediaWatchStatus.WATCHED) {
                Icon(
                    imageVector = AppIcons.Check,
                    contentDescription = null,
                    tint = content,
                    modifier = Modifier.size(AppIconSize.inline),
                )
                Spacer(Modifier.width(AppComponentTokens.BadgeContentGap))
            }
            Text(
                text = label,
                style = AppTextStyles.micro.tabular(),
                color = content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 目录外当前播放进度徽标：显示「播放到 时间」，始终按当前进度渲染，不读取已播完标签。
 * 无有效进度（未播放或时长未知且无正进度）时不渲染。
 */
@Composable
fun PlaybackProgressBadge(
    positionMs: Long,
    durationMs: Long,
    modifier: Modifier = Modifier,
    lastPlayedAt: Long? = null,
) {
    val progressPositionMs = MediaWatchStatusPolicy.currentPlaybackPositionMs(
        positionMs = positionMs,
        durationMs = durationMs,
        lastPlayedAt = lastPlayedAt,
    )
    if (progressPositionMs <= 0L) return
    val palette = appDesignPalette
    val label = stringResource(
        R.string.media_progress_played_to_format,
        formatDuration(progressPositionMs),
    )
    val shape = RoundedCornerShape(AppRadii.small)
    Box(
        modifier = modifier
            .clip(shape)
            .background(palette.surfaceSunken),
    ) {
        Text(
            text = label,
            style = AppTextStyles.micro.tabular(),
            color = palette.textPrimary,
            modifier = Modifier.padding(
                horizontal = Spacing.s4,
                vertical = AppComponentTokens.BadgePaddingVertical,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MediaTagChips(
    tags: List<TagSummary>,
    onEditTags: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val palette = appDesignPalette
    val visibleTags = tags.take(MAX_VISIBLE_TAGS)
    val moreCount = (tags.size - visibleTags.size).coerceAtLeast(0)
    val addTagLabel = stringResource(R.string.components_tags_add)
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(
            if (onEditTags != null) Spacing.s8 else Spacing.s4,
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.s4),
    ) {
        visibleTags.forEach { tag ->
            val editTagsLabel = stringResource(R.string.components_edit_tags_named, tag.name)
            TagChipHitTarget(onClick = onEditTags, onClickLabel = editTagsLabel) {
                val shape = RoundedCornerShape(AppRadii.small)
                Row(
                    modifier = Modifier
                        .clip(shape)
                        .background(palette.surfaceSunken)
                        .widthIn(max = AppComponentTokens.BadgeMaxWidth)
                        .padding(horizontal = Spacing.s4, vertical = AppComponentTokens.BadgePaddingVertical),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = AppIcons.Sell,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(AppIconSize.inline),
                    )
                    Spacer(Modifier.width(AppComponentTokens.BadgeContentGap))
                    Text(
                        text = tag.name,
                        style = AppTextStyles.micro,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (moreCount > 0) {
            Text(
                text = stringResource(R.string.media_tags_more_format, moreCount),
                style = AppTextStyles.micro,
                color = palette.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onEditTags != null && tags.isEmpty()) {
            TagChipHitTarget(onClick = onEditTags, descriptionText = addTagLabel) {
                val shape = RoundedCornerShape(AppRadii.small)
                Row(
                    modifier = Modifier
                        .clip(shape)
                        .background(palette.surface)
                        .border(AppComponentTokens.HairlineWidth, palette.borderControl, shape)
                        .padding(horizontal = Spacing.s4, vertical = AppComponentTokens.BadgePaddingVertical),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = AppIcons.Sell,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(AppIconSize.inline),
                    )
                    Spacer(Modifier.width(AppComponentTokens.BadgeContentGap))
                    Text(
                        text = stringResource(R.string.media_tags_add),
                        style = AppTextStyles.micro,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        } else if (onEditTags != null) {
            TagChipHitTarget(onClick = onEditTags, descriptionText = addTagLabel, hint = addTagLabel) {
                val shape = AppRadii.pill
                Box(
                    modifier = Modifier
                        .clip(shape)
                        .background(palette.surface)
                        .border(AppComponentTokens.HairlineWidth, palette.borderControl, shape)
                        .padding(
                            horizontal = Spacing.s4,
                            vertical = AppComponentTokens.BadgePaddingVertical,
                        ),
                ) {
                    Icon(
                        imageVector = AppIcons.Add,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(AppIconSize.inline),
                    )
                }
            }
        }
    }
}

/**
 * 小胶囊标签的可点击热区槽：视觉内容保持原尺寸居中，外层保证至少 48dp 触控热区，点击触发 tap 触觉。
 * 不可点击时直接渲染视觉内容，不改变非交互标签的布局密度。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TagChipHitTarget(
    onClick: (() -> Unit)?,
    onClickLabel: String? = null,
    descriptionText: String? = null,
    hint: String? = null,
    content: @Composable () -> Unit,
) {
    if (onClick == null) {
        content()
        return
    }
    val haptics = LocalAppHaptics.current
    val interactionSource = remember { MutableInteractionSource() }
    val indication = LocalIndication.current
    val hintState = rememberHintVisibilityState(interactionSource, !hint.isNullOrBlank())
    val onLongClick: (() -> Unit)? = if (hint.isNullOrBlank()) {
        null
    } else {
        { hintState.showFromLongPress(haptics) }
    }
    ProvideHintLongPressTimeout {
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .then(
                    if (descriptionText != null) {
                        Modifier.semantics { this.contentDescription = descriptionText }
                    } else {
                        Modifier
                    },
                )
                .hoverable(interactionSource)
                .hideHintOnPointerMove(hintState)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = indication,
                    role = Role.Button,
                    onClickLabel = onClickLabel,
                    onLongClick = onLongClick,
                    onClick = {
                        haptics.perform(HapticTier.TAP)
                        onClick()
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            content()
            if (hintState.visible && !hint.isNullOrBlank()) {
                HintBubblePopup(text = hint)
            }
        }
    }
}

private const val MAX_VISIBLE_TAGS = 2
