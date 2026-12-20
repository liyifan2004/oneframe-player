/*
[INPUT]: 依赖 Compose foundation（background、border、selectable、interaction.MutableInteractionSource、布局 Box/Column/IntrinsicSize/Row、selectableGroup）、Material3（Icon、MaterialTheme、Surface、Text）、runtime（Composable、remember）、platform.testTag、semantics（Role、clearAndSetSemantics、contentDescription、semantics）、ui.text.style（TextAlign、TextOverflow）、ui.res.stringResource 与 R.string 的 appearance_mode_*、appearance_accent_*、appearance_preview_* 与 settings_option_content_description_format 资源；依赖 domain（AppAccentId、AppAppearance、AppThemeMode）、ui.theme（AppComponentTokens、AppDesignPalette、AppIconSize、AppIcons、AppSize、AppRadii、AppSettingsLayout、AppSpacing、AppTextStyles、AppThemePreviewTokens、Spacing、appDesignPalette、rememberAppFocusIndicationForShape）、同包 SettingLabel、selectableCardBorder、appearanceModeLabelRes 与 appearanceAccentLabelRes
[OUTPUT]: 导出 AppearancePreviewCard（当前模式 × 强调色真实色板渲染的迷你界面样张）、AppearanceModeSection（四档模式单选组）、AccentColorSection（三张强调色色卡单选组）、appearanceModeTestTag 与 appearanceAccentTestTag 纯规则；文件内私有模式选项、强调色色卡、迷你预览与开关/按钮/进度/芯片样张
[POS]: ui/settings 的外观选择器控件。AppearancePreviewCard 在顶部以 appDesignPalette(mode, accent, systemDark) 取色绘制标题行、次要文字、主按钮、开关、进度条与选中芯片，不嵌套 OneFrameTheme；AppearanceModeSection 以 selectableGroup + selectable(Role.RadioButton) 纵向呈现跟随系统/浅色/深色/纯黑并带 testTag 与「主题模式：选项」读屏描述；AccentColorSection 以三张等宽色卡呈现琥珀/墨绿/莓红，每张以该强调色在当前模式下绘制主按钮、进度条与芯片，选中态复用共享 accent 描边与勾选徽标；两个区块只输出选择回调，独立不联动，不持有页面状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppDesignPalette
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSettingsLayout
import com.liyifan.oneframe.ui.theme.AppSize
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.AppThemePreviewTokens
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndicationForShape

private const val PREVIEW_PROGRESS_FRACTION: Float = 0.62f

/** 模式选项测试标签：供 UI 测试按固定标签定位四档模式。 */
internal fun appearanceModeTestTag(mode: AppThemeMode): String = when (mode) {
    AppThemeMode.SYSTEM -> "appearance_mode_system"
    AppThemeMode.LIGHT -> "appearance_mode_light"
    AppThemeMode.DARK -> "appearance_mode_dark"
    AppThemeMode.BLACK -> "appearance_mode_black"
}

/** 强调色色卡测试标签：供 UI 测试按固定标签定位三张色卡。 */
internal fun appearanceAccentTestTag(accent: AppAccentId): String = when (accent) {
    AppAccentId.AMBER -> "appearance_accent_amber"
    AppAccentId.MOSS -> "appearance_accent_moss"
    AppAccentId.BERRY -> "appearance_accent_berry"
}

/** 顶部预览卡：用当前模式与强调色的真实色板渲染迷你界面样张，不嵌套 OneFrameTheme。 */
@Composable
internal fun AppearancePreviewCard(
    appearance: AppAppearance,
    systemDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = appDesignPalette(
        mode = appearance.mode,
        accent = appearance.accent,
        systemDark = systemDark,
    )
    val shape = MaterialTheme.shapes.medium
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = AppThemePreviewTokens.previewHeight)
            .clip(shape)
            .background(palette.bg)
            .border(AppComponentTokens.CardBorderWidth, palette.borderHairline, shape)
            .padding(Spacing.s12),
        verticalArrangement = Arrangement.spacedBy(Spacing.s8),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.appearance_preview_title),
                    style = AppTextStyles.label,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(AppSpacing.tightGap))
                Text(
                    text = stringResource(R.string.appearance_preview_subtitle),
                    style = AppTextStyles.caption,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(AppSpacing.inlineGap))
            PreviewSwitch(palette = palette)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.inlineGap),
        ) {
            PreviewActionButton(palette = palette)
            PreviewProgressBar(
                palette = palette,
                modifier = Modifier.weight(1f),
            )
            PreviewSelectedChip(palette = palette)
        }
    }
}

/** 模式区块：四档单选，选中即回调，不改强调色。 */
@Composable
internal fun AppearanceModeSection(
    selectedMode: AppThemeMode,
    onModeSelect: (AppThemeMode) -> Unit,
) {
    val sectionTitle = stringResource(R.string.appearance_mode_title)
    SettingLabel(
        title = sectionTitle,
        subtitle = stringResource(R.string.appearance_mode_subtitle),
    )
    Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup()
            .semantics { contentDescription = sectionTitle },
        verticalArrangement = Arrangement.spacedBy(Spacing.s4),
    ) {
        AppThemeMode.entries.forEach { mode ->
            val optionLabel = stringResource(appearanceModeLabelRes(mode))
            val optionDescription = stringResource(
                R.string.settings_option_content_description_format,
                sectionTitle,
                optionLabel,
            )
            AppearanceModeOption(
                mode = mode,
                label = optionLabel,
                description = optionDescription,
                selected = mode == selectedMode,
                onClick = { onModeSelect(mode) },
            )
        }
    }
}

@Composable
private fun AppearanceModeOption(
    mode: AppThemeMode,
    label: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = appDesignPalette
    val shape = MaterialTheme.shapes.small
    val interactionSource = remember { MutableInteractionSource() }
    val focusIndication = rememberAppFocusIndicationForShape(shape)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AppSettingsLayout.entryRowMinHeight)
            .clip(shape)
            .background(if (selected) palette.accentSoft else palette.surface, shape)
            .testTag(appearanceModeTestTag(mode))
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = focusIndication,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .semantics { contentDescription = description }
            .padding(horizontal = Spacing.s12, vertical = Spacing.s8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ModeRadioIndicator(selected = selected)
        Spacer(Modifier.width(AppSpacing.inlineGap))
        Text(
            text = label,
            style = AppTextStyles.item,
            color = palette.textPrimary,
            modifier = Modifier.weight(1f),
        )
    }
}

/** 单选项圆形指示器：仅视觉，不承担点击与语义，避免与整行 selectable 重复。 */
@Composable
private fun ModeRadioIndicator(selected: Boolean) {
    val palette = appDesignPalette
    Box(
        modifier = Modifier
            .size(AppIconSize.control)
            .clip(AppRadii.pill)
            .then(
                if (selected) {
                    Modifier.background(palette.accent, AppRadii.pill)
                } else {
                    Modifier.border(AppComponentTokens.HairlineWidth, palette.borderControl, AppRadii.pill)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .size(AppComponentTokens.StatusDotSize)
                    .clip(AppRadii.pill)
                    .background(palette.onAccent, AppRadii.pill),
            )
        }
    }
}

/** 强调色区块：三张等宽色卡，每张按当前模式画该强调色的迷你样张，选中即回调，不改模式。 */
@Composable
internal fun AccentColorSection(
    selectedAccent: AppAccentId,
    mode: AppThemeMode,
    systemDark: Boolean,
    onAccentSelect: (AppAccentId) -> Unit,
) {
    val sectionTitle = stringResource(R.string.appearance_accent_title)
    SettingLabel(
        title = sectionTitle,
        subtitle = stringResource(R.string.appearance_accent_subtitle),
    )
    Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Max)
            .selectableGroup()
            .semantics { contentDescription = sectionTitle },
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
    ) {
        AppAccentId.entries.forEach { accent ->
            val label = stringResource(appearanceAccentLabelRes(accent))
            val description = stringResource(
                R.string.settings_option_content_description_format,
                sectionTitle,
                label,
            )
            AccentCard(
                accent = accent,
                label = label,
                description = description,
                mode = mode,
                systemDark = systemDark,
                selected = accent == selectedAccent,
                onClick = { onAccentSelect(accent) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
        }
    }
}

/** AccentCard 使用 shapes.medium、selectableCardBorder（选中 accent、未选 borderControl）描边。 */
@Composable
private fun AccentCard(
    accent: AppAccentId,
    label: String,
    description: String,
    mode: AppThemeMode,
    systemDark: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = appDesignPalette(
        mode = mode,
        accent = accent,
        systemDark = systemDark,
    )
    val currentPalette = appDesignPalette
    val shape = MaterialTheme.shapes.medium
    val interactionSource = remember { MutableInteractionSource() }
    val focusIndication = rememberAppFocusIndicationForShape(shape)
    Surface(
        shape = shape,
        color = currentPalette.surface,
        modifier = modifier
            .clip(shape)
            .testTag(appearanceAccentTestTag(accent))
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = focusIndication,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .semantics { contentDescription = description }
            .then(Modifier.selectableCardBorder(selected = selected, shape = shape)),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(Spacing.s8),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AccentMiniPreview(palette = palette)
                Spacer(Modifier.height(AppSpacing.tightGap))
                Text(
                    text = label,
                    style = AppTextStyles.item,
                    color = currentPalette.textPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(Spacing.s4),
                ) {
                    AppearanceSelectedBadge()
                }
            }
        }
    }
}

/** 强调色色卡内的迷你样张：主按钮、进度条与芯片均使用该强调色在当前模式下的色板。 */
@Composable
private fun AccentMiniPreview(palette: AppDesignPalette) {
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
                .background(palette.accentSoft)
                .border(AppComponentTokens.HairlineWidth, palette.accent, chipShape)
                .padding(horizontal = Spacing.s4),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.appearance_preview_chip),
                style = AppTextStyles.micro,
                color = palette.onAccentSoft,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PreviewSwitch(palette: AppDesignPalette) {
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
private fun PreviewActionButton(palette: AppDesignPalette) {
    Box(
        modifier = Modifier
            .heightIn(min = AppThemePreviewTokens.swatchHeight)
            .clip(MaterialTheme.shapes.small)
            .background(palette.accent)
            .padding(horizontal = Spacing.s12),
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
}

@Composable
private fun PreviewProgressBar(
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
private fun PreviewSelectedChip(palette: AppDesignPalette) {
    val chipShape = RoundedCornerShape(AppRadii.small)
    Row(
        modifier = Modifier
            .heightIn(min = AppThemePreviewTokens.swatchHeight)
            .clip(chipShape)
            .background(palette.accentSoft)
            .border(AppComponentTokens.HairlineWidth, palette.accent, chipShape)
            .padding(horizontal = Spacing.s8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppComponentTokens.BadgeContentGap),
    ) {
        Icon(
            imageVector = AppIcons.Check,
            contentDescription = null,
            tint = palette.onAccentSoft,
            modifier = Modifier.size(AppIconSize.s12),
        )
        Text(
            text = stringResource(R.string.appearance_preview_chip),
            style = AppTextStyles.micro,
            color = palette.onAccentSoft,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 当前强调色卡右上角的选中勾选徽标。 */
@Composable
private fun AppearanceSelectedBadge() {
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
