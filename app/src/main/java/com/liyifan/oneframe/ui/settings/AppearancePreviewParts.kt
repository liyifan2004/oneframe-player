/*
[INPUT]: 依赖 Compose foundation（background、border、布局 Arrangement/Box/Column/Row/fillMaxWidth/height/heightIn/padding/size、shape.RoundedCornerShape）、Material3（Icon、MaterialTheme、Text）、runtime.Composable、ui（Alignment、Modifier、draw.clip、res.stringResource、semantics.clearAndSetSemantics、text.style.TextOverflow）与 R.string 的 appearance_preview_action、appearance_preview_chip 资源；依赖 ui.theme（AppComponentTokens、AppDesignPalette、AppIconSize、AppIcons、AppRadii、AppSize、AppTextStyles、AppThemePreviewTokens、Spacing、appDesignPalette）
[OUTPUT]: 导出 internal 迷你样张绘制部件 AccentMiniPreview、PreviewSwitch、PreviewActionButton、PreviewProgressBar、PreviewSelectedChip 与 AppearanceSelectedBadge，全部按传入或当前主题色板绘制（PreviewActionButton 中性实底、PreviewSelectedChip 与 AccentMiniPreview 芯片中性描边、AccentMiniPreview 播放按钮与进度条用传入强调色）
[POS]: ui/settings 的外观选择器绘制部件层，与 SettingsThemeSection.kt 同属外观选择器。AppearancePreviewCard 与 AccentCard 组合这里的开关、按钮、进度条、芯片、迷你样张与选中徽标；只负责视觉绘制，不持有状态、不响应点击。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppDesignPalette
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSize
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.AppThemePreviewTokens
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

private const val PREVIEW_PROGRESS_FRACTION: Float = 0.62f

/** 强调色色卡内的迷你样张：主按钮与进度条使用传入色板的强调色，芯片为中性描边与中性文字。 */
@Composable
internal fun AccentMiniPreview(palette: AppDesignPalette) {
    val previewShape = MaterialTheme.shapes.small
    val chipShape = RoundedCornerShape(AppRadii.small)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(previewShape)
            .background(palette.bg)
            .border(AppComponentTokens.CardBorderWidth, palette.borderHairline, previewShape)
            .padding(Spacing.s8),
        verticalArrangement = Arrangement.spacedBy(Spacing.s8),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AppThemePreviewTokens.swatchHeight)
                .clip(MaterialTheme.shapes.small)
                .background(palette.accent)
                .padding(horizontal = Spacing.s4),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.appearance_preview_action),
                style = AppTextStyles.micro,
                color = palette.onAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        PreviewProgressBar(palette = palette, modifier = Modifier.fillMaxWidth())
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AppThemePreviewTokens.swatchHeight)
                .clip(chipShape)
                .background(palette.surface)
                .border(AppComponentTokens.HairlineWidth, palette.borderControl, chipShape)
                .padding(horizontal = Spacing.s4),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.appearance_preview_chip),
                style = AppTextStyles.micro,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun PreviewSwitch(palette: AppDesignPalette) {
    Box(
        modifier = Modifier
            .size(width = AppThemePreviewTokens.swatchWidth, height = AppThemePreviewTokens.swatchHeight)
            .clip(AppRadii.pill)
            .background(palette.accent, AppRadii.pill)
            .padding(AppComponentTokens.BadgePaddingVertical),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Box(
            modifier = Modifier
                .size(AppSize.SelectionBadgeSize)
                .clip(AppRadii.pill)
                .background(palette.surface, AppRadii.pill),
        )
    }
}

@Composable
internal fun PreviewActionButton(palette: AppDesignPalette) {
    Box(
        modifier = Modifier
            .heightIn(min = AppThemePreviewTokens.swatchHeight)
            .clip(MaterialTheme.shapes.small)
            .background(palette.surfaceSunken)
            .padding(horizontal = Spacing.s12),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.appearance_preview_action),
            style = AppTextStyles.micro,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun PreviewProgressBar(
    palette: AppDesignPalette,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(AppThemePreviewTokens.progressHeight)
            .clip(AppRadii.pill)
            .background(palette.surfaceSunken, AppRadii.pill),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(PREVIEW_PROGRESS_FRACTION)
                .height(AppThemePreviewTokens.progressHeight)
                .background(palette.accent),
        )
    }
}

@Composable
internal fun PreviewSelectedChip(palette: AppDesignPalette) {
    val chipShape = RoundedCornerShape(AppRadii.small)
    Row(
        modifier = Modifier
            .heightIn(min = AppThemePreviewTokens.swatchHeight)
            .clip(chipShape)
            .background(palette.surface)
            .border(AppComponentTokens.HairlineWidth, palette.borderControl, chipShape)
            .padding(horizontal = Spacing.s8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppComponentTokens.BadgeContentGap),
    ) {
        Icon(
            imageVector = AppIcons.Check,
            contentDescription = null,
            tint = palette.textSecondary,
            modifier = Modifier.size(AppIconSize.s12),
        )
        Text(
            text = stringResource(R.string.appearance_preview_chip),
            style = AppTextStyles.micro,
            color = palette.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 当前强调色卡右上角的选中勾选徽标。 */
@Composable
internal fun AppearanceSelectedBadge() {
    Box(
        modifier = Modifier
            .size(AppSize.SelectionBadgeSize)
            .clip(AppRadii.pill)
            .background(appDesignPalette.accent)
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = AppIcons.Check,
            contentDescription = null,
            tint = appDesignPalette.onAccent,
            modifier = Modifier.size(AppIconSize.s12),
        )
    }
}
