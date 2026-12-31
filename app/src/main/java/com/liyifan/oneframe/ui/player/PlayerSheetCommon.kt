/*
[INPUT]: 依赖 Compose Material3 ButtonDefaults/Icon/MaterialTheme/Text、foundation.layout（Arrangement/Column/PaddingValues/Row/Spacer/height/fillMaxWidth/heightIn/padding/size/width）、runtime.Composable、ui（Alignment、Modifier、graphics.Color、graphics.Brush、graphics.vector.ImageVector、platform.LocalDensity、res.stringResource、text.style.TextOverflow、semantics（contentDescription、heading、semantics））、ui.components（AppFocusIconButton、AppTextButton）与 ui.theme（AppIconSize、AppIcons、AppComponentTokens、AppSpacing、AppTextStyles、Spacing、appColors、appDesignPalette）与 R.string.components_dismiss 资源
[OUTPUT]: 导出 internal 的共享面板固定头部 PlayerSheetHeader（标题 + 可选说明副标题 + 可选 slots 插槽组（PlayerSheetHeaderSlots：trailing 整行尾插槽与 row 标题行/说明行行尾插槽组）+ 48dp 触控 20dp textTertiary 关闭 ×，标题带 heading 语义与关闭可访问名称；挂行尾插槽时对应行以 weight(1f) 留给主文本并在行尾挂附加信息，头部下方默认附内缩 20dp 的 hairline 分隔线隔离滚动内容（slots.showDivider=false 时不绘制，睡眠定时与倍速面板采用））、横屏队列紧凑头部 PlayerSheetCompactHeader（标题行与说明行上下紧贴，常规字号约束在 48dp 与关闭按钮同高以保持 57dp 头部总高，大字号自然增高，支持 rowTrailing 行尾插槽组）与共享滚动区顶部渐隐容器 PlayerSheetScrollTopFade 与可复用文本操作按钮 SheetTextAction（可选 modifier 与 leadingIcon；48dp 最小触达高度，禁用态使用三级文字色，复用 AppTextButton 统一焦点环与内置 ripple，图标仅装饰不重复朗读）
[POS]: ui/player 弹层集合的共享基础组件。PlayerSheetHeader 固定在各播放器面板滚动区之外，由播放设置、音轨与字幕、音量、定时停止、倍速与播放队列面板统一复用，滚动只作用于内容区；PlayerSheetCompactHeader 供横屏队列弹层在保持与 v0.11.48 相同头部总高的前提下展示标题、数量与总时长；行尾插槽组使队列总时长与未知时长标注落在现有标题行与说明行内而不新增行；PlayerSheetScrollTopFade 为固定头部下方滚动区提供 12dp surface 顶部渐隐；SheetTextAction 被 PlayerSettingsSpeedSection、VolumeSheets、BrightnessTimerSheets、TrackSelectionSheet 与 QueueSheet 引用，继续统一各弹层底部文本按钮与队列撤销按钮的排版、可选前置图标、圆角点击态与禁用配色（复用 AppTextButton 默认 accent 字、label 字阶与按压反馈，不再覆盖文字色或字阶），不再维护自定义 indication=null、裸 TextButton 与局部圆角常量。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.components.AppFocusIconButton
import com.liyifan.oneframe.ui.components.AppTextButton
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppSize
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.withOverlayAlpha

@Composable
internal fun PlayerSheetHeader(
    title: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    slots: PlayerSheetHeaderSlots? = null,
) {
    val closeLabel = stringResource(R.string.components_dismiss)
    val palette = appDesignPalette
    val rowTrailing = slots?.row
    val trailing = slots?.trailing
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = AppSpacing.sheetHorizontal,
                    end = AppSpacing.sheetHorizontal,
                    top = Spacing.s4,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                PlayerSheetTitleBlock(
                    title = title,
                    color = palette.textPrimary,
                    trailing = rowTrailing?.title,
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(Modifier.height(AppSpacing.tightGap))
                    PlayerSheetSubtitleBlock(
                        subtitle = subtitle,
                        color = palette.textTertiary,
                        trailing = rowTrailing?.subtitle,
                    )
                }
            }
            if (trailing != null) {
                Spacer(Modifier.width(AppSpacing.controlGap))
                trailing()
            }
            PlayerSheetCloseButton(
                onClose = onClose,
                closeLabel = closeLabel,
                tint = palette.textTertiary,
            )
        }
        Spacer(Modifier.height(Spacing.s4))
        if (slots?.showDivider != false) {
            PlayerSheetDivider(color = palette.borderHairline)
        }
    }
}

/** 固定头部下方滚动区容器：顶部叠 AppSize.ScrollHintTopFadeHeight 表面渐隐，遮挡滚动残行。 */
@Composable
internal fun PlayerSheetScrollTopFade(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = appDesignPalette
    Box(modifier = modifier.fillMaxWidth()) {
        content()
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(AppSize.ScrollHintTopFadeHeight)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            palette.surface,
                            palette.surface.withOverlayAlpha(0f),
                        ),
                    ),
                ),
        )
    }
}

@Composable
internal fun SheetTextAction(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
) {
    AppTextButton(
        onClick = onClick,
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = Spacing.s8),
        modifier = modifier.heightIn(min = AppComponentTokens.TouchTarget),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(AppIconSize.s18),
            )
            Spacer(Modifier.width(Spacing.s4))
        }
        Text(text = text)
    }
}

/** 横屏队列紧凑头部：标题行与说明行上下紧贴，常规字号约束在 48dp 与关闭按钮同高，行尾可挂标题与说明附加信息，下方附内缩 hairline 分隔线。 */
@Composable
internal fun PlayerSheetCompactHeader(
    title: String,
    subtitle: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    rowTrailing: PlayerSheetRowTrailing? = null,
) {
    val closeLabel = stringResource(R.string.components_dismiss)
    val palette = appDesignPalette
    val constrainHeaderHeight = LocalDensity.current.fontScale <= 1f
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = AppSpacing.sheetHorizontal,
                    end = AppSpacing.sheetHorizontal,
                    top = Spacing.s4,
                    bottom = Spacing.s4,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (constrainHeaderHeight) {
                            Modifier.height(AppComponentTokens.TouchTarget)
                        } else {
                            Modifier
                        },
                    ),
                verticalArrangement = if (constrainHeaderHeight) Arrangement.Center else Arrangement.Top,
            ) {
                PlayerSheetTitleBlock(
                    title = title,
                    color = palette.textPrimary,
                    trailing = rowTrailing?.title,
                    singleLine = true,
                )
                PlayerSheetSubtitleBlock(
                    subtitle = subtitle,
                    color = palette.textTertiary,
                    trailing = rowTrailing?.subtitle,
                    singleLine = true,
                )
            }
            Spacer(Modifier.width(AppSpacing.controlGap))
            PlayerSheetCloseButton(
                onClose = onClose,
                closeLabel = closeLabel,
                tint = palette.textTertiary,
            )
        }
        PlayerSheetDivider(color = palette.borderHairline)
    }
}

@Composable
private fun PlayerSheetTitleBlock(
    title: String,
    color: Color,
    trailing: (@Composable () -> Unit)?,
    singleLine: Boolean = false,
) {
    if (trailing == null) {
        Text(
            text = title,
            style = AppTextStyles.title,
            color = color,
            maxLines = if (singleLine) 1 else Int.MAX_VALUE,
            overflow = if (singleLine) TextOverflow.Ellipsis else TextOverflow.Clip,
            modifier = Modifier.semantics { heading() },
        )
        return
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = AppTextStyles.title,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        Spacer(Modifier.width(AppSpacing.controlGap))
        trailing()
    }
}

@Composable
private fun PlayerSheetSubtitleBlock(
    subtitle: String,
    color: Color,
    trailing: (@Composable () -> Unit)?,
    singleLine: Boolean = false,
) {
    if (trailing == null) {
        Text(
            text = subtitle,
            style = AppTextStyles.caption,
            color = color,
            maxLines = if (singleLine) 1 else Int.MAX_VALUE,
            overflow = if (singleLine) TextOverflow.Ellipsis else TextOverflow.Clip,
        )
        return
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = subtitle,
            style = AppTextStyles.caption,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(AppSpacing.controlGap))
        trailing()
    }
}

@Composable
private fun PlayerSheetCloseButton(
    onClose: () -> Unit,
    closeLabel: String,
    tint: Color,
) {
    AppFocusIconButton(
        onClick = onClose,
        modifier = Modifier.semantics { contentDescription = closeLabel },
        focusCornerRadius = AppComponentTokens.IconButtonCornerRadius,
        tooltip = closeLabel,
    ) {
        Icon(
            imageVector = AppIcons.Close,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(AppIconSize.s20),
        )
    }
}

@Composable
private fun PlayerSheetDivider(color: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.sheetHorizontal)
            .height(AppComponentTokens.HairlineWidth)
            .background(color),
    )
}
