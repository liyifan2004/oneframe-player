/*
[INPUT]: 依赖 Compose（Composable、foundation background/clickable/focusGroup/Column/Row/Spacer/fillMaxWidth/height/heightIn/padding/width、layout.size）、Material3（Icon、MaterialTheme、Text）、ui.graphics.Color、ui.components.AppFocusIconButton、图标 AppIcons.Close、语义（Role、contentDescription、stateDescription、semantics）、TextOverflow、ui.res.stringResource、R.string.player_queue_* 资源、ui.formatDuration、ui.theme（AppDesignPalette、AppTextStyles、Spacing、AppTransparent、appColors、appDesignPalette、tabular）
[OUTPUT]: 导出 internal 纯规则 resolveQueueRemoveIconColor（启用 textSecondary / 禁用 55% 透明度 disabledIcon）、QueueItemHighlight 与 resolveQueueItemHighlight/resolveQueueItemBackground/resolveQueueItemTitleColor（当前播放行 accentSoft + accent 文字，拖动抬升行中性 surfaceSunken + textPrimary，同屏仅保留一个强调焦点）与 internal 可组合 QueueItemRow（title、durationMs、isCurrent、onClick、isUpNext 默认 false、canRemove 默认 false、removeEnabled 默认 true、onRemove 默认空操作、isDragging 默认 false、dragHandle 可选拖动手柄插槽）
[POS]: ui/player 队列弹层的单条队列行：外层 Row 仅承载 focusGroup、按档位选择的背景（当前播放 accentSoft，拖动抬升 surfaceSunken，普通透明）与最小高度（AppList），行首可选 dragHandle 插槽承载拖动排序手柄，内层可点击主体 Row 以 weight(1f) 占满剩余宽度并经 rememberAppFocusIndicationForShape(extraSmall) 对齐 6dp 形状焦点环（高度至少 48dp 触达），标题允许最多两行换行适配大字号并显示中性色格式化时长；canRemove 为 true 时行尾使用 AppFocusIconButton 48dp 移除按钮（removeEnabled=false 时显示 55% 透明度 disabledIcon 置灰禁用 ×，与启用态 textSecondary 可辨，当前项保留该槽位）作为点击主体的同级兄弟节点而非嵌套子节点，保证 TalkBack 可独立聚焦与操作移除（带媒体标题的移除可访问名称与 stateDescription、tooltip），点击移除不触发整行播放；当前播放行独占 accentSoft + accent 文字强调（标「正在播放」）；拖动排序中的条目改中性 surfaceSunken 抬升底与 textPrimary 标题，不投影并由面板绘制插入指示线标示落点，正在播放项被拖动时仍保持当前行强调档，确保一屏只有一个强调焦点；当前项之后的下一首标记「即将播放」；由 QueueSheetContent 的单一 LazyColumn 调用。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.components.AppFocusIconButton
import com.liyifan.oneframe.ui.formatDuration
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppDesignPalette
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppList
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.AppTransparent
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appColors
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.disabledIcon
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndicationForShape
import com.liyifan.oneframe.ui.theme.tabular

/** 队列移除图标颜色：可移除取 textSecondary，禁用置灰取 55% textTertiary（disabledIcon），保证两态可辨。 */
internal fun resolveQueueRemoveIconColor(
    palette: AppDesignPalette,
    enabled: Boolean,
): Color = if (enabled) {
    palette.textSecondary
} else {
    palette.disabledIcon
}

/** 队列条目强调档：当前播放沿用强调容器，拖动抬升改中性容器，普通行透明。 */
internal enum class QueueItemHighlight {
    NONE,
    CURRENT,
    DRAGGING,
}

/** 正在播放优先于拖动抬升，保证同屏至多一行使用强调容器。 */
internal fun resolveQueueItemHighlight(
    isCurrent: Boolean,
    isDragging: Boolean,
): QueueItemHighlight = when {
    isCurrent -> QueueItemHighlight.CURRENT
    isDragging -> QueueItemHighlight.DRAGGING
    else -> QueueItemHighlight.NONE
}

/** 当前播放行取 accentSoft 强调底；拖动抬升行取 surfaceSunken 中性抬升底；普通行透明。 */
internal fun resolveQueueItemBackground(
    palette: AppDesignPalette,
    highlight: QueueItemHighlight,
): Color = when (highlight) {
    QueueItemHighlight.CURRENT -> palette.accentSoft
    QueueItemHighlight.DRAGGING -> palette.surfaceSunken
    QueueItemHighlight.NONE -> AppTransparent
}

/** 当前播放行标题取 accent；拖动抬升行与普通行保持 textPrimary。 */
internal fun resolveQueueItemTitleColor(
    palette: AppDesignPalette,
    highlight: QueueItemHighlight,
): Color = when (highlight) {
    QueueItemHighlight.CURRENT -> palette.accent
    QueueItemHighlight.NONE, QueueItemHighlight.DRAGGING -> palette.textPrimary
}

@Composable
internal fun QueueItemRow(
    title: String,
    durationMs: Long,
    isCurrent: Boolean,
    onClick: () -> Unit,
    isUpNext: Boolean = false,
    canRemove: Boolean = false,
    removeEnabled: Boolean = true,
    onRemove: () -> Unit = {},
    isDragging: Boolean = false,
    dragHandle: (@Composable () -> Unit)? = null,
) {
    val removeLabel = stringResource(R.string.player_queue_remove_named_format, title)
    val removeStateLabel = stringResource(R.string.player_queue_remove_state)
    val rowShape = MaterialTheme.shapes.extraSmall
    val rowInteractionSource = remember { MutableInteractionSource() }
    val rowFocusIndication = rememberAppFocusIndicationForShape(rowShape)
    val palette = appDesignPalette
    val highlight = resolveQueueItemHighlight(isCurrent = isCurrent, isDragging = isDragging)
    val rowBackground by animateColorAsState(
        targetValue = resolveQueueItemBackground(palette, highlight),
        animationSpec = Motion.shortSpring(),
        label = "queueItemBackground",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .focusGroup()
            .clip(rowShape)
            .background(rowBackground)
            .heightIn(min = AppList.rowMinHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dragHandle != null) {
            dragHandle()
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = AppList.rowMinHeight)
                .clickable(
                    interactionSource = rowInteractionSource,
                    indication = rowFocusIndication,
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.player_queue_play_this),
                    onClick = onClick,
                )
                .padding(
                    start = Spacing.s8,
                    end = if (canRemove) Spacing.none else Spacing.s8,
                    top = Spacing.s8,
                    bottom = Spacing.s8,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = resolveQueueItemTitleColor(palette, highlight),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (isCurrent) {
                    Spacer(Modifier.height(Spacing.s4))
                    Text(
                        text = stringResource(R.string.player_queue_now_playing),
                        style = MaterialTheme.typography.labelSmall,
                        color = appColors.accent,
                    )
                } else if (isUpNext) {
                    Spacer(Modifier.height(Spacing.s4))
                    Text(
                        text = stringResource(R.string.player_queue_up_next),
                        style = AppTextStyles.micro,
                        color = appColors.textTertiary,
                    )
                }
            }
            Spacer(Modifier.width(Spacing.s8))
            Text(
                text = formatDuration(durationMs),
                style = MaterialTheme.typography.labelMedium.tabular(),
                color = appColors.textSecondary,
            )
        }
        if (canRemove) {
            Spacer(Modifier.width(Spacing.s4))
            AppFocusIconButton(
                onClick = onRemove,
                enabled = removeEnabled,
                modifier = Modifier
                    .padding(end = Spacing.s8)
                    .size(AppComponentTokens.IconButtonSize)
                    .semantics {
                        contentDescription = removeLabel
                        stateDescription = removeStateLabel
                    },
                focusCornerRadius = AppComponentTokens.IconButtonCornerRadius,
                tooltip = removeLabel,
                tooltipDescription = removeStateLabel,
            ) {
                Icon(
                    imageVector = AppIcons.Close,
                    contentDescription = null,
                    tint = resolveQueueRemoveIconColor(appDesignPalette, enabled = removeEnabled),
                    modifier = Modifier.size(AppIconSize.s20),
                )
            }
        }
    }
}
