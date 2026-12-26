/*
[INPUT]: 依赖 Compose foundation（background、border、selectable、interaction.MutableInteractionSource、布局 Arrangement/Box/Column/IntrinsicSize/Row/Spacer/fillMaxHeight/fillMaxWidth/height/heightIn/padding/size/width、selectableGroup）、Material3（MaterialTheme、Surface、Text）、runtime（Composable、remember）、platform.testTag、semantics（Role、contentDescription、semantics）、ui.text.style（TextAlign、TextOverflow）、ui.res.stringResource 与 R.string 的 appearance_mode_*、appearance_accent_*、appearance_preview_* 与 settings_option_content_description_format 资源；依赖 domain（AppAccentId、AppAppearance、AppThemeMode）、ui.theme（AppComponentTokens、AppIconSize、AppRadii、AppSettingsLayout、AppSpacing、AppTextStyles、AppThemePreviewTokens、Spacing、appDesignPalette、desaturatedPreview、rememberAppFocusIndicationForShape）、同包 SettingLabel、selectableCardBorder、appearanceModeLabelRes、appearanceAccentLabelRes 与同包 AppearancePreviewParts.kt 的 AccentMiniPreview、PreviewSwitch、PreviewActionButton、PreviewProgressBar、PreviewSelectedChip、AppearanceSelectedBadge
[OUTPUT]: 导出 AppearancePreviewCard（当前模式 × 强调色真实色板渲染的迷你界面样张）、AppearanceModeSection（四档模式单选组）、AccentColorSection（三张强调色色卡单选组）、appearanceModeTestTag 与 appearanceAccentTestTag 纯规则；文件内私有 AccentCardContent、模式选项、强调色色卡
[POS]: ui/settings 的外观选择器控件。AppearancePreviewCard 在顶部以 appDesignPalette(mode, accent, systemDark) 取色绘制标题行、次要文字、主按钮、开关、进度条与选中芯片，不嵌套 OneFrameTheme；迷你样张与开关/按钮/进度/芯片绘制部件位于 AppearancePreviewParts.kt；AppearanceModeSection 以 selectableGroup + selectable(Role.RadioButton) 纵向呈现跟随系统/浅色/深色/纯黑并带 testTag 与「主题模式：选项」读屏描述；AccentColorSection 以三张等宽色卡呈现琥珀/墨绿/莓红，选中色卡以该强调色全饱和绘制主按钮与进度条，未选中色卡经 desaturatedPreview 去饱和预览，选中态复用共享 accent 描边与勾选徽标；两个区块只输出选择回调，独立不联动，不持有页面状态。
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSettingsLayout
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.AppThemePreviewTokens
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.desaturatedPreview
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndicationForShape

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
                content = AccentCardContent(
                    accent = accent,
                    label = label,
                    description = description,
                    mode = mode,
                    systemDark = systemDark,
                ),
                selected = accent == selectedAccent,
                onClick = { onAccentSelect(accent) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
        }
    }
}

private data class AccentCardContent(
    val accent: AppAccentId,
    val label: String,
    val description: String,
    val mode: AppThemeMode,
    val systemDark: Boolean,
)

/** AccentCard 使用 shapes.medium、selectableCardBorder（选中 accent、未选 borderControl）描边。 */
@Composable
private fun AccentCard(
    content: AccentCardContent,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = appDesignPalette(
        mode = content.mode,
        accent = content.accent,
        systemDark = content.systemDark,
    )
    val currentPalette = appDesignPalette
    val previewPalette = if (selected) palette else palette.desaturatedPreview()
    val shape = MaterialTheme.shapes.medium
    val interactionSource = remember { MutableInteractionSource() }
    val focusIndication = rememberAppFocusIndicationForShape(shape)
    Surface(
        shape = shape,
        color = currentPalette.surface,
        modifier = modifier
            .clip(shape)
            .testTag(appearanceAccentTestTag(content.accent))
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = focusIndication,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .semantics { contentDescription = content.description }
            .then(Modifier.selectableCardBorder(selected = selected, shape = shape)),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(Spacing.s8),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AccentMiniPreview(palette = previewPalette)
                Spacer(Modifier.height(AppSpacing.tightGap))
                Text(
                    text = content.label,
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
