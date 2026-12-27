/*
[INPUT]: 依赖 Compose Material3 ButtonDefaults/Icon/MaterialTheme/Text、foundation.layout（Column/PaddingValues/Row/Spacer/height/fillMaxWidth/heightIn/padding/size/width）、runtime.Composable、ui（Alignment、Modifier、graphics.vector.ImageVector、res.stringResource、semantics（contentDescription、heading、semantics））、ui.components（AppFocusIconButton、AppTextButton）与 ui.theme（AppIconSize、AppIcons、AppComponentTokens、AppSpacing、AppTextStyles、Spacing、appColors、appDesignPalette）与 R.string.components_dismiss 资源
[OUTPUT]: 导出 internal 的共享面板固定头部 PlayerSheetHeader（标题 + 可选说明副标题 + 可选行尾插槽 + 48dp 触控 20dp textTertiary 关闭 ×，标题带 heading 语义与关闭可访问名称；头部下方附内缩 20dp 的 hairline 分隔线隔离滚动内容）与共享滚动区顶部渐隐容器 PlayerSheetScrollTopFade 与可复用文本操作按钮 SheetTextAction（可选 modifier 与 leadingIcon；48dp 最小触达高度，禁用态使用三级文字色，复用 AppTextButton 统一焦点环与内置 ripple，图标仅装饰不重复朗读）
[POS]: ui/player 弹层集合的共享基础组件。PlayerSheetHeader 固定在各播放器面板滚动区之外，由播放设置、音轨与字幕、音量、定时停止、倍速与播放队列面板统一复用，滚动只作用于内容区；PlayerSheetScrollTopFade 为固定头部下方滚动区提供 12dp surface 顶部渐隐；SheetTextAction 被 PlayerSettingsSpeedSection、VolumeSheets、BrightnessTimerSheets、TrackSelectionSheet 与 QueueSheet 引用，继续统一各弹层底部文本按钮与队列撤销按钮的排版、可选前置图标、圆角点击态与禁用配色，不再维护自定义 indication=null、裸 TextButton 与局部圆角常量。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.background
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
import com.liyifan.oneframe.ui.theme.appColors
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.withOverlayAlpha

@Composable
internal fun PlayerSheetHeader(
    title: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val closeLabel = stringResource(R.string.components_dismiss)
    val palette = appDesignPalette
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
                Text(
                    text = title,
                    style = AppTextStyles.title,
                    color = palette.textPrimary,
                    modifier = Modifier.semantics { heading() },
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(Modifier.height(AppSpacing.tightGap))
                    Text(
                        text = subtitle,
                        style = AppTextStyles.caption,
                        color = palette.textTertiary,
                    )
                }
            }
            if (trailing != null) {
                Spacer(Modifier.width(AppSpacing.controlGap))
                trailing()
            }
            AppFocusIconButton(
                onClick = onClose,
                modifier = Modifier.semantics { contentDescription = closeLabel },
                focusCornerRadius = AppComponentTokens.IconButtonCornerRadius,
                tooltip = closeLabel,
            ) {
                Icon(
                    imageVector = AppIcons.Close,
                    contentDescription = null,
                    tint = palette.textTertiary,
                    modifier = Modifier.size(AppIconSize.s20),
                )
            }
        }
        Spacer(Modifier.height(Spacing.s4))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.sheetHorizontal)
                .height(AppComponentTokens.HairlineWidth)
                .background(palette.borderHairline),
        )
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
        colors = ButtonDefaults.textButtonColors(
            contentColor = appColors.accent,
            disabledContentColor = appColors.textTertiary,
        ),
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
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}
