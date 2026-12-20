/*
[INPUT]: 依赖 foundation（background、border、selectable、interaction.MutableInteractionSource、Box/BoxWithConstraints/Column/IntrinsicSize/Row 布局、selectableGroup、CircleShape）、同包 SettingLabel 与 selectableCardBorder、ui.components.ChoiceChip、Material3（Icon、MaterialTheme、Surface、Text）、runtime（Composable、remember）、platform.LocalDensity、semantics（Role、clearAndSetSemantics、contentDescription、semantics）、ui.text.style（TextAlign、TextOverflow）、ui.res.stringResource 与 R.string 的 settings_theme_*、appearance_mode_* 与 settings_option_content_description_format 资源；依赖 domain（AppThemeId、FontScaleOption）、ui.theme（AppColors、AppComponentTokens、AppIconSize、AppIcons、AppSize、AppSpacing、AppTextStyles、AppThemePreviewTokens、AppThreshold、Spacing、appDesignPalette、rememberAppFocusIndicationForShape、toPalette）、同包 themeTitleRes
[OUTPUT]: 导出 AppearanceMode 枚举、appearanceModeFor(themeId, followSystemTheme)、appearanceModeTargetThemeId(mode, currentTheme) 纯规则、themePickerColumns(availableWidthDp, fontScale) 列数纯规则、AppearanceModeSection 三段选择控件、ThemeGrid 可组合函数与外观主题列表 appearanceThemeGridThemes(dark)（按当前明暗只列同侧四套浅色或五套深色主题）；文件内私有 ThemeCard 与 ThemeMiniPreview
[POS]: ui/settings 的外观主题控件。AppearanceModeSection 为明暗模式三段等宽 ChoiceChip（weight(1f)、selectableGroup、48dp 最小高度）呈现跟随系统/浅色/深色，选中态由 followSystemTheme 与主题明暗映射，选浅色/深色写入当前主题的浅色或深色配对主题（lightCounterpart/darkCounterpart），选跟随系统打开 followSystemTheme；ThemeGrid 位于下方 SettingsCard 内，以 SettingLabel 层级展示「主题」标题与按当前明暗取用的说明，经 BoxWithConstraints 读取可用宽度并按 themePickerColumns 排布当前明暗一侧的主题预览卡（常规 3 列、窄宽或字体倍率 ≥1.3× 降 2 列，行内等高），每张 ThemeCard 以该主题色板绘制背景/表面/文字/强调色的小型界面缩略预览并以 AppTextStyles.item 15/500 textPrimary 显示主题名（最多两行省略），当前主题带 accent 选中描边与右上角 appDesignPalette.accent/onAccent 勾选徽标（Role.RadioButton + selectableGroup 语义），ThemeCard 使用 shapes.medium、borderControl 描边与 rememberAppFocusIndicationForShape 推导焦点环；ThemeMiniPreview 为纯色板缩略版式，不持有页面状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppThemeId
import com.liyifan.oneframe.domain.FontScaleOption
import com.liyifan.oneframe.ui.components.ChoiceChip
import com.liyifan.oneframe.ui.theme.AppColors
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppSize
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.AppThemePreviewTokens
import com.liyifan.oneframe.ui.theme.AppThreshold
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndicationForShape
import com.liyifan.oneframe.ui.theme.toPalette

private const val THEME_PICKER_WIDE_COLUMNS: Int = 3
private const val THEME_PICKER_NARROW_COLUMNS: Int = 2
private const val THEME_PREVIEW_PRIMARY_LINE_WIDTH_FRACTION: Float = 0.68f

private val AppearanceThemeGridThemes: List<AppThemeId> = listOf(
    AppThemeId.ZINC_LIGHT,
    AppThemeId.PAPER_CINNABAR,
    AppThemeId.MOON_BAMBOO,
    AppThemeId.ROSE_PLUM,
    AppThemeId.ZINC_DARK,
    AppThemeId.INK_GILT,
    AppThemeId.PINE_PERSIMMON,
    AppThemeId.NIGHT_BERRY,
    AppThemeId.AMOLED_BLACK,
)

/** 外观设置页展示的主题列表：只列与当前明暗一致的主题，浅色四套、深色五套，顺序固定。 */
internal fun appearanceThemeGridThemes(dark: Boolean): List<AppThemeId> = AppearanceThemeGridThemes.filter { it.isDark == dark }

/** 主题选择器列数：常规 3 列；可用宽度低于窄屏阈值或字体倍率 ≥1.3× 时降为 2 列。 */
internal fun themePickerColumns(
    availableWidthDp: Float,
    fontScale: Float = 1f,
): Int = if (availableWidthDp < AppThreshold.FolderDualPaneListMinWidth.value ||
    fontScale >= FontScaleOption.XLARGE.scale
) {
    THEME_PICKER_NARROW_COLUMNS
} else {
    THEME_PICKER_WIDE_COLUMNS
}

/** 外观页明暗模式三段：跟随系统、固定浅色、固定深色。 */
internal enum class AppearanceMode {
    SYSTEM,
    LIGHT,
    DARK,
}

/** 由存储主题与跟随系统开关推导当前选中的外观模式；任意浅/深主题按其明暗落入浅色或深色。 */
internal fun appearanceModeFor(
    themeId: AppThemeId,
    followSystemTheme: Boolean,
): AppearanceMode = when {
    followSystemTheme -> AppearanceMode.SYSTEM
    themeId.toPalette().isLight -> AppearanceMode.LIGHT
    else -> AppearanceMode.DARK
}

/** 固定浅色/深色模式写入的主题：取当前主题的浅色或深色配对，保持所选主题族不变；跟随系统模式不改主题。 */
internal fun appearanceModeTargetThemeId(mode: AppearanceMode, currentTheme: AppThemeId): AppThemeId? = when (mode) {
    AppearanceMode.SYSTEM -> null
    AppearanceMode.LIGHT -> currentTheme.lightCounterpart()
    AppearanceMode.DARK -> currentTheme.darkCounterpart()
}

@Composable
internal fun AppearanceModeSection(
    selectedMode: AppearanceMode,
    onModeSelect: (AppearanceMode) -> Unit,
) {
    val sectionTitle = stringResource(R.string.appearance_mode_title)
    SettingLabel(
        title = sectionTitle,
        subtitle = stringResource(R.string.appearance_mode_subtitle),
    )
    Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup()
            .semantics { contentDescription = sectionTitle },
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
    ) {
        listOf(
            AppearanceMode.SYSTEM to R.string.appearance_mode_system,
            AppearanceMode.LIGHT to R.string.appearance_mode_light,
            AppearanceMode.DARK to R.string.appearance_mode_dark,
        ).forEach { (mode, labelRes) ->
            val optionLabel = stringResource(labelRes)
            val optionDescription = stringResource(
                R.string.settings_option_content_description_format,
                sectionTitle,
                optionLabel,
            )
            ChoiceChip(
                text = optionLabel,
                selected = selectedMode == mode,
                onClick = { onModeSelect(mode) },
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = optionDescription },
            )
        }
    }
}

@Composable
internal fun ThemeGrid(
    effectiveTheme: AppThemeId,
    onThemeSelect: (AppThemeId) -> Unit,
) {
    val themes = appearanceThemeGridThemes(effectiveTheme.isDark)
    val fontScale = LocalDensity.current.fontScale
    val sectionTitle = stringResource(R.string.settings_theme_section_title)
    Column(modifier = Modifier.fillMaxWidth()) {
        SettingLabel(
            title = sectionTitle,
            subtitle = stringResource(
                if (effectiveTheme.isDark) {
                    R.string.settings_theme_section_subtitle_dark
                } else {
                    R.string.settings_theme_section_subtitle_light
                },
            ),
        )
        Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val columns = themePickerColumns(maxWidth.value, fontScale)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup()
                    .semantics { contentDescription = sectionTitle },
                verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
            ) {
                themes.chunked(columns).forEach { rowThemes ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
                    ) {
                        rowThemes.forEach { theme ->
                            ThemeCard(
                                theme = theme,
                                title = stringResource(themeTitleRes(theme)),
                                selected = theme == effectiveTheme,
                                onClick = { onThemeSelect(theme) },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                            )
                        }
                        repeat(columns - rowThemes.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeCard(
    theme: AppThemeId,
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = theme.toPalette()
    val shape = MaterialTheme.shapes.medium
    val interactionSource = remember { MutableInteractionSource() }
    val focusIndication = rememberAppFocusIndicationForShape(shape)
    Surface(
        shape = shape,
        color = appDesignPalette.surface,
        modifier = modifier
            .clip(shape)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = focusIndication,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .then(Modifier.selectableCardBorder(selected = selected, shape = shape)),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(Spacing.s8),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ThemeMiniPreview(palette = palette)
                Spacer(Modifier.height(AppSpacing.tightGap))
                Text(
                    text = title,
                    style = AppTextStyles.item,
                    color = appDesignPalette.textPrimary,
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
                        .padding(Spacing.s8),
                ) {
                    ThemeSelectedBadge()
                }
            }
        }
    }
}

/** 当前主题卡右上角的选中勾选徽标。 */
@Composable
private fun ThemeSelectedBadge() {
    Box(
        modifier = Modifier
            .size(AppSize.SelectionBadgeSize)
            .clip(CircleShape)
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

@Composable
private fun ThemeMiniPreview(palette: AppColors) {
    val previewShape = MaterialTheme.shapes.extraSmall
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(AppThemePreviewTokens.previewHeight)
            .clip(previewShape)
            .background(palette.background)
            .border(AppComponentTokens.CardBorderWidth, palette.borderSubtle, previewShape)
            .padding(Spacing.s8),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(previewShape)
                .background(palette.surface)
                .border(AppComponentTokens.CardBorderWidth, palette.borderSubtle, previewShape)
                .padding(Spacing.s4),
            verticalArrangement = Arrangement.spacedBy(Spacing.s4, Alignment.CenterVertically),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(THEME_PREVIEW_PRIMARY_LINE_WIDTH_FRACTION)
                    .height(AppThemePreviewTokens.primaryLineHeight)
                    .clip(CircleShape)
                    .background(palette.textPrimary),
            )
            Box(
                modifier = Modifier
                    .width(AppThemePreviewTokens.accentBarWidth)
                    .height(AppThemePreviewTokens.barHeight)
                    .clip(CircleShape)
                    .background(palette.accent),
            )
        }
    }
}
