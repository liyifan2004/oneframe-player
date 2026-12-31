/*
[INPUT]: 依赖 Compose foundation（BorderStroke、background、border、clickable、focusable、interaction.MutableInteractionSource、selection.toggleable、布局、FlowRow、IntrinsicSize、fillMaxHeight、selectable/selectableGroup）与 ui.draw.drawWithContent、ui.geometry（CornerRadius、Offset、Size）、ui.graphics（Color、Outline、Shape、drawscope.DrawScope、drawscope.Stroke）、ui.graphics.vector.ImageVector、Material3（HorizontalDivider、Icon、MaterialTheme、Surface、Text）、图标 AppIcons（Check、ChevronRight、Download、Info、Library、PlayArrow、Subtitles）与 Dp、LocalDensity、LocalLayoutDirection 与 LayoutDirection 判断 RTL、ui.focus（FocusDirection、FocusRequester、focusProperties、focusRequester、onFocusChanged）、LocalFocusManager、runtime（LaunchedEffect、remember、rememberUpdatedState、withFrameNanos）、语义（LiveRegionMode、Role、clearAndSetSemantics、contentDescription、heading、liveRegion、semantics、stateDescription）、ui.res.stringResource 与 R.string 的 settings_* 与 components_loading 字符串资源；依赖 domain（AppAccentId、AppIconStyle、AppThemeMode、FontScaleOption、FontScalePolicy、PlayerOrientationOption、SettingsCodec、SubtitleBackground、SubtitlePosition、SubtitleSize、SubtitleTextColor）、ui.components（AppButton、AppButtonOptions、AppButtonVariant、AppCardContainer、AppClickableSurface、AppSpinner、AppSpinnerDefaults、AppSwitch、ChoiceChip、HapticTier、LocalAppHaptics、appFocusRingForShape、rememberTelevisionOrKeyboardInput）与 ui.theme（AppRadii、AppSpacing、AppIconSize、AppComponentTokens、AppTextStyles、AppTransparent、Motion、Spacing、appDesignPalette、tabular、rememberAppFocusIndicationForShape）；焦点控件复用 ui.components 的 AppFocusIconButton
[OUTPUT]: 导出 SettingsEntryRowContent（标题、说明、右侧计数与可选前置图标聚合数据类）、SettingsEntryRow（概览行与二级页入口行共用唯一实现，接收 SettingsEntryRowContent 与 modifier、horizontalPadding，可选 leadingIcon 中性圆形图标）、settingsPageLeadingIcon（设置入口到语义图标映射，无明确语义返回 null）、SettingsCard、SettingLabel（item 标题 + heading 语义 + caption 常显说明）、SettingsGroupHeading（卡片内一级分组标题：heading 17/600 textPrimary + heading 语义）、SwitchRow（行级 toggleable 整行开关 + AppSwitch 仅视觉与指针点击）、LanguagePreferenceSection、FontScaleSection、AppIconStyleSection、AboutEntryRow、TagsEntryRow、HiddenMediaEntryRow、BackupSection 可复用控件与 internal 纯规则 settingsSummaryMaxLines（字体倍率 ≥1.3× 两行、常规单行）、appIconStyleGridColumns（字体倍率 ≥1.3× 降为单列）
[POS]: ui/settings 的设置页控件层。字阶统一走 AppTextStyles：分组标题 heading 17/600、条目标题与子项标题 item 15/500、说明文字 caption 13/400 textSecondary、统计与计数等宽数字用 tabular()。SettingsEntryRow 经透明 AppClickableSurface（AppShapeCard 16dp 卡片圆角、共享按压覆盖层与焦点环、无外框、scaleOnPress = false 不缩放内容）提供概览行与二级页入口行唯一实现，统一 AppSettingsLayout.menuRowMinHeight 56dp 最小高度、item 标题最多两行省略、caption textSecondary 摘要按 settingsSummaryMaxLines 单行/两行省略、caption 等宽计数 textSecondary 与 RTL 镜像 Chevron（AppIconSize.s20、textSecondary），概览行经 SettingsEntryRowContent.leadingIcon 传入 32dp 圆形 surfaceSunken 底 + AppIconSize.control textSecondary 图标作纯视觉前导，前置图标与右侧计数拆为私有 EntryRowLeadingIcon、EntryRowTrailingCount 辅助组合函数；SettingsCard 经 AppCardContainer 无描边无投影静态容器承载（支持 modifier 定位），默认内边距 horizontal Spacing.s16 与 vertical Spacing.s12；BackupSection 自带横向 Spacing.s16 内边距，进行中状态行用 body textSecondary，结果经全局 AppNoticeBus 投递；selectableCardBorder 用 appDesignPalette.accent/borderControl 并以 Motion.microSpring 弹簧过渡、在下沉绘制阶段读取动画 State；设置卡网格按 appIconStyleGridColumns 决定排布（常规三列等高、字体倍率 ≥1.3× 单列横向卡），卡片标签用 item，选中态在右上角叠加 appDesignPalette.accent/onAccent Check 徽标，禁用外观使用 appDesignPalette.borderHairline 描边与 textTertiary 标签色并保留可聚焦焦点节点；切换应用图标状态行用 body textSecondary 与 polite liveRegion；SettingLabel 标题使用 item 并带 heading 语义，SettingsGroupHeading 使用 heading 17/600 textPrimary 区分界面语言与媒体轨道语言分组，AppLanguageSection 只渲染一条 caption textSecondary 说明与选项芯片；SwitchRow 以行级 toggleable(value, role = Role.Switch, indication = rememberAppFocusIndication(cornerRadius = AppRadii.card, drawPressOverlay = true), onValueChange) 包裹 padding 形成整行热区、唯一开关语义节点与 16dp 共享按压覆盖层（行铺满零内边距设置卡，按压层与卡片边界齐平，不缩放内容）并触发 SELECT 触觉；AppSwitch 仍接收指针点击，但经 clearAndSetSemantics 清空语义且 focusProperties { canFocus = false } 不参与焦点停靠，标题 item、说明 caption textSecondary，不使用 Material3 Switch；本文件不持有设置页状态，所有状态经参数与回调传入。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppIconStyle
import com.liyifan.oneframe.domain.AppLanguage
import com.liyifan.oneframe.domain.AppLanguagePolicy
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.FontScaleOption
import com.liyifan.oneframe.domain.FontScalePolicy
import com.liyifan.oneframe.domain.SettingsCodec
import com.liyifan.oneframe.ui.components.AppButton
import com.liyifan.oneframe.ui.components.AppButtonOptions
import com.liyifan.oneframe.ui.components.AppButtonVariant
import com.liyifan.oneframe.ui.components.AppCardContainer
import com.liyifan.oneframe.ui.components.AppClickableSurface
import com.liyifan.oneframe.ui.components.AppShapeCard
import com.liyifan.oneframe.ui.components.AppSpinner
import com.liyifan.oneframe.ui.components.AppSpinnerDefaults
import com.liyifan.oneframe.ui.components.AppSwitch
import com.liyifan.oneframe.ui.components.ChoiceChip
import com.liyifan.oneframe.ui.components.HapticTier
import com.liyifan.oneframe.ui.components.LocalAppHaptics
import com.liyifan.oneframe.ui.components.appFocusRingForShape
import com.liyifan.oneframe.ui.components.rememberTelevisionOrKeyboardInput
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSettingsLayout
import com.liyifan.oneframe.ui.theme.AppSize
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.AppTransparent
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndication
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndicationForShape
import com.liyifan.oneframe.ui.theme.tabular

/**
 * 设置摘要行数：概览摘要统一为单行短文案，常规字号单行；
 * 字体倍率 ≥ FontScaleOption.XLARGE.scale（1.3×）允许两行避免大字号截断。
 */
internal fun settingsSummaryMaxLines(fontScale: Float): Int = if (fontScale >= FontScaleOption.XLARGE.scale) {
    2
} else {
    1
}

/** 应用图标样式网格列数：字体倍率 ≥ FontScaleOption.XLARGE.scale（1.3×）降为单列，避免大字号标签截断。 */
internal fun appIconStyleGridColumns(fontScale: Float): Int = if (fontScale >= FontScaleOption.XLARGE.scale) 1 else AppIconStyle.entries.size

/** 设置入口图标按语义选取；外观与手势在 AppIcons 中没有含义唯一的图标，返回 null 不硬凑。 */
internal fun settingsPageLeadingIcon(page: SettingsPage): ImageVector? = when (page) {
    SettingsPage.APPEARANCE -> AppIcons.Palette
    SettingsPage.GESTURES -> AppIcons.Hand
    SettingsPage.PLAYBACK -> AppIcons.PlayArrow
    SettingsPage.SUBTITLES -> AppIcons.Subtitles
    SettingsPage.LIBRARY -> AppIcons.Library
    SettingsPage.UPDATES -> AppIcons.Download
    SettingsPage.ABOUT -> AppIcons.Info
    SettingsPage.OVERVIEW -> null
}

/** 设置入口行前置图标容器直径（32dp）：与空态图标档同尺寸，纯装饰不承载点击。 */
private val EntryRowLeadingIconContainerSize: Dp = AppIconSize.empty

/** 入口行内容：标题、说明、右侧计数与可选前置图标聚合为单一数据类。 */
internal data class SettingsEntryRowContent(
    val title: String,
    val subtitle: String,
    val trailingCount: String? = null,
    val leadingIcon: ImageVector? = null,
)

/** 设置页概览行与二级页入口行共用唯一实现：可选前置中性圆形图标、标题/说明、右侧计数、RTL 镜像箭头与 56dp 最小高度。 */
@Composable
internal fun SettingsEntryRow(
    content: SettingsEntryRowContent,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    verticalPadding: Dp = Spacing.s12,
    horizontalPadding: Dp = AppSettingsLayout.entryRowPaddingHorizontal,
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val summaryMaxLines = settingsSummaryMaxLines(LocalDensity.current.fontScale)
    AppClickableSurface(
        onClick = onClick,
        shape = AppShapeCard,
        color = AppTransparent,
        contentColor = appDesignPalette.textPrimary,
        scaleOnPress = false,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = AppSettingsLayout.menuRowMinHeight),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding, vertical = verticalPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (content.leadingIcon != null) {
                EntryRowLeadingIcon(content.leadingIcon)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = content.title,
                    style = AppTextStyles.item,
                    color = appDesignPalette.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(AppSpacing.tightGap))
                Text(
                    text = content.subtitle,
                    style = AppTextStyles.caption,
                    color = appDesignPalette.textSecondary,
                    maxLines = summaryMaxLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (content.trailingCount != null) {
                EntryRowTrailingCount(content.trailingCount)
            }
            Spacer(Modifier.width(Spacing.s4))
            Icon(
                imageVector = AppIcons.ChevronRight,
                contentDescription = null,
                tint = appDesignPalette.textSecondary,
                modifier = Modifier
                    .size(AppIconSize.s20)
                    .scale(scaleX = if (isRtl) -1f else 1f, scaleY = 1f),
            )
        }
    }
}

@Composable
private fun EntryRowLeadingIcon(leadingIcon: ImageVector) {
    Box(
        modifier = Modifier
            .size(EntryRowLeadingIconContainerSize)
            .clip(AppRadii.pill)
            .background(appDesignPalette.surfaceSunken),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = leadingIcon,
            contentDescription = null,
            tint = appDesignPalette.textSecondary,
            modifier = Modifier.size(AppIconSize.control),
        )
    }
    Spacer(Modifier.width(AppSpacing.inlineGap))
}

@Composable
private fun EntryRowTrailingCount(trailingCount: String) {
    Spacer(Modifier.width(AppSpacing.sectionHeaderGap))
    Text(
        text = trailingCount,
        style = AppTextStyles.caption.tabular(),
        color = appDesignPalette.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
internal fun TagsEntryRow(
    tagCount: Int?,
    onClick: () -> Unit,
) {
    SettingsEntryRow(
        content = SettingsEntryRowContent(
            title = stringResource(R.string.settings_tags_entry_title),
            subtitle = stringResource(R.string.settings_tags_entry_subtitle),
            trailingCount = tagCount?.let {
                pluralStringResource(R.plurals.settings_tags_count_format, it, it)
            },
        ),
        onClick = onClick,
    )
}

@Composable
internal fun HiddenMediaEntryRow(
    hiddenCount: Int?,
    onClick: () -> Unit,
) {
    SettingsEntryRow(
        content = SettingsEntryRowContent(
            title = stringResource(R.string.settings_hidden_entry_title),
            subtitle = stringResource(R.string.settings_hidden_entry_subtitle),
            trailingCount = hiddenCount?.let {
                pluralStringResource(R.plurals.settings_hidden_count_format, it, it)
            },
        ),
        onClick = onClick,
    )
}

@Composable
internal fun AboutEntryRow(onClick: () -> Unit) {
    SettingsEntryRow(
        content = SettingsEntryRowContent(
            title = stringResource(R.string.settings_about_entry_title),
            subtitle = stringResource(R.string.settings_about_entry_subtitle),
        ),
        onClick = onClick,
        verticalPadding = AppSettingsLayout.entryRowPaddingVertical,
    )
}

@Composable
internal fun BackupSection(
    title: String,
    subtitle: String,
    exportLabel: String,
    importLabel: String,
    enabled: Boolean,
    stackButtons: Boolean,
    onExport: () -> Unit,
    onImport: () -> Unit,
    importModifier: Modifier = Modifier,
    exportBusy: Boolean = false,
    importBusy: Boolean = false,
) {
    val exportText = if (exportBusy) {
        stringResource(R.string.settings_backup_export_in_progress_action)
    } else {
        exportLabel
    }
    val importText = if (importBusy) {
        stringResource(R.string.settings_backup_import_in_progress_action)
    } else {
        importLabel
    }
    val exportDescription = stringResource(R.string.settings_backup_export_in_progress_description)
    val importDescription = stringResource(R.string.settings_backup_import_in_progress_description)
    val exportStateModifier = if (exportBusy) {
        Modifier.semantics { stateDescription = exportDescription }
    } else {
        Modifier
    }
    val importStateModifier = if (importBusy) {
        Modifier.semantics { stateDescription = importDescription }
    } else {
        Modifier
    }
    Column(
        modifier = Modifier.padding(
            start = Spacing.s16,
            end = Spacing.s16,
            top = Spacing.s12,
            bottom = Spacing.s8,
        ),
    ) {
        SettingLabel(title = title, subtitle = subtitle)
        Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
        if (stackButtons) {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap)) {
                AppButton(
                    text = exportText,
                    onClick = onExport,
                    variant = AppButtonVariant.Secondary,
                    options = AppButtonOptions(enabled = enabled),
                    modifier = Modifier.fillMaxWidth().then(exportStateModifier),
                )
                AppButton(
                    text = importText,
                    onClick = onImport,
                    variant = AppButtonVariant.Secondary,
                    options = AppButtonOptions(enabled = enabled),
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(importStateModifier)
                        .then(importModifier),
                )
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap)) {
                AppButton(
                    text = exportText,
                    onClick = onExport,
                    variant = AppButtonVariant.Secondary,
                    options = AppButtonOptions(enabled = enabled),
                    modifier = Modifier.weight(1f).then(exportStateModifier),
                )
                AppButton(
                    text = importText,
                    onClick = onImport,
                    variant = AppButtonVariant.Secondary,
                    options = AppButtonOptions(enabled = enabled),
                    modifier = Modifier
                        .weight(1f)
                        .then(importStateModifier)
                        .then(importModifier),
                )
            }
        }
        if (exportBusy || importBusy) {
            Spacer(Modifier.height(AppSpacing.controlGap))
            Row(
                modifier = Modifier.semantics(mergeDescendants = true) {
                    liveRegion = LiveRegionMode.Polite
                },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.inlineGap),
            ) {
                AppSpinner(
                    size = AppSpinnerDefaults.SmallSize,
                    strokeWidth = AppSpinnerDefaults.SmallStroke,
                    modifier = Modifier.clearAndSetSemantics { },
                )
                Text(
                    text = if (exportBusy) exportDescription else importDescription,
                    style = AppTextStyles.body,
                    color = appDesignPalette.textSecondary,
                )
            }
        }
    }
}

@Composable
internal fun SettingsCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(
        horizontal = Spacing.s16,
        vertical = Spacing.s12,
    ),
    content: @Composable () -> Unit,
) {
    AppCardContainer(modifier = modifier, padding = Spacing.none) {
        Column(modifier = Modifier.padding(contentPadding)) {
            content()
        }
    }
}

@Composable
internal fun SettingLabel(title: String, subtitle: String) {
    Column {
        Text(
            text = title,
            style = AppTextStyles.item,
            color = appDesignPalette.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(AppSpacing.tightGap))
        Text(
            text = subtitle,
            style = AppTextStyles.caption,
            color = appDesignPalette.textSecondary,
        )
    }
}

/** 卡片内一级分组标题：用 heading 17/600 与条目标题 item 15/500 拉开层级并带 heading 语义。 */
@Composable
internal fun SettingsGroupHeading(title: String) {
    Text(
        text = title,
        style = AppTextStyles.heading,
        color = appDesignPalette.textPrimary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.semantics { heading() },
    )
}

/** 可选卡片（应用图标样式）共用的选中态描边动画：accent/2dp 与 borderControl/1dp 之间按 Motion.micro 弹簧过渡，动画 State 仅在绘制阶段读取。 */
@Composable
internal fun Modifier.selectableCardBorder(
    selected: Boolean,
    shape: Shape,
): Modifier {
    val borderColor = animateColorAsState(
        targetValue = if (selected) appDesignPalette.accent else appDesignPalette.borderControl,
        animationSpec = Motion.microSpring(),
        label = "selectable-card-border-color",
    )
    val borderWidth = animateDpAsState(
        targetValue = if (selected) {
            AppComponentTokens.SelectionBorderWidth
        } else {
            AppComponentTokens.CardBorderWidth
        },
        animationSpec = Motion.microSpring(),
        label = "selectable-card-border-width",
    )
    return drawWithContent {
        drawContent()
        val outline = shape.createOutline(size, layoutDirection, this)
        drawSelectableCardBorder(
            outline = outline,
            color = borderColor.value,
            strokeWidthPx = borderWidth.value.toPx(),
        )
    }
}

private fun DrawScope.drawSelectableCardBorder(
    outline: Outline,
    color: Color,
    strokeWidthPx: Float,
) {
    if (strokeWidthPx <= 0f) return
    val stroke = Stroke(width = strokeWidthPx)
    val inset = strokeWidthPx / 2f
    when (outline) {
        is Outline.Rectangle -> drawRect(
            color = color,
            topLeft = Offset(outline.rect.left + inset, outline.rect.top + inset),
            size = Size(
                (outline.rect.width - strokeWidthPx).coerceAtLeast(0f),
                (outline.rect.height - strokeWidthPx).coerceAtLeast(0f),
            ),
            style = stroke,
        )

        is Outline.Rounded -> drawRoundRect(
            color = color,
            topLeft = Offset(outline.roundRect.left + inset, outline.roundRect.top + inset),
            size = Size(
                (outline.roundRect.width - strokeWidthPx).coerceAtLeast(0f),
                (outline.roundRect.height - strokeWidthPx).coerceAtLeast(0f),
            ),
            cornerRadius = CornerRadius(
                (outline.roundRect.topLeftCornerRadius.x - inset).coerceAtLeast(0f),
                (outline.roundRect.topLeftCornerRadius.y - inset).coerceAtLeast(0f),
            ),
            style = stroke,
        )

        is Outline.Generic -> drawPath(outline.path, color = color, style = stroke)
    }
}

@Composable
internal fun AppIconStyleSection(
    selectedStyle: AppIconStyle,
    onSelect: (AppIconStyle) -> Unit,
    applying: Boolean = false,
) {
    val sectionTitle = stringResource(R.string.settings_app_icon_title)
    val loadingDescription = stringResource(R.string.components_loading)
    val applyingMessage = stringResource(R.string.settings_app_icon_applying)
    val appliedMessage = stringResource(R.string.settings_app_icon_applied)
    val televisionOrKeyboardInput = rememberTelevisionOrKeyboardInput()
    val currentTelevisionOrKeyboardInput by rememberUpdatedState(televisionOrKeyboardInput)
    val focusManager = LocalFocusManager.current
    val cardFocusRequesters = remember {
        AppIconStyle.entries.associateWith { FocusRequester() }
    }
    val selectedFocusRequester = cardFocusRequesters.getValue(selectedStyle)
    var focusedStyle by remember { mutableStateOf<AppIconStyle?>(null) }
    var lastFocusedStyle by remember { mutableStateOf<AppIconStyle?>(null) }
    var pendingStyle by remember { mutableStateOf<AppIconStyle?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    val currentFocusedStyle by rememberUpdatedState(focusedStyle)
    val currentSelectedStyle by rememberUpdatedState(selectedStyle)
    val currentSelectedFocusRequester by rememberUpdatedState(selectedFocusRequester)
    LaunchedEffect(applying) {
        if (applying) {
            pendingStyle = currentSelectedStyle
            statusMessage = applyingMessage
            val target = lastFocusedStyle
            if (currentTelevisionOrKeyboardInput && target != null) {
                withFrameNanos { }
                runCatching { cardFocusRequesters.getValue(target).requestFocus() }
            }
            return@LaunchedEffect
        }
        val previousPending = pendingStyle ?: return@LaunchedEffect
        pendingStyle = null
        val succeeded = currentSelectedStyle == previousPending
        statusMessage = if (succeeded) appliedMessage else null
        if (!currentTelevisionOrKeyboardInput) return@LaunchedEffect
        val focused = currentFocusedStyle
        if (focused != null && focused != previousPending) return@LaunchedEffect
        withFrameNanos { }
        var restored = currentFocusedStyle == currentSelectedStyle
        if (!restored) {
            runCatching { currentSelectedFocusRequester.requestFocus() }
            withFrameNanos { }
            restored = currentFocusedStyle == currentSelectedStyle
        }
        if (!restored) {
            withFrameNanos { }
            runCatching { currentSelectedFocusRequester.requestFocus() }
            withFrameNanos { }
            restored = currentFocusedStyle == currentSelectedStyle
        }
        if (!restored) {
            runCatching { focusManager.moveFocus(FocusDirection.Next) }
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            SettingLabel(
                title = sectionTitle,
                subtitle = stringResource(R.string.settings_app_icon_subtitle),
            )
        }
        if (applying) {
            AppSpinner(
                size = AppSpinnerDefaults.SmallSize,
                strokeWidth = AppSpinnerDefaults.SmallStroke,
                modifier = Modifier
                    .padding(start = Spacing.s8)
                    .clearAndSetSemantics { contentDescription = loadingDescription },
            )
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        if (statusMessage != null) {
            Text(
                text = statusMessage.orEmpty(),
                style = AppTextStyles.body,
                color = appDesignPalette.textSecondary,
                modifier = Modifier.padding(top = Spacing.s4),
            )
        }
    }
    Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
    val singleColumn = appIconStyleGridColumns(LocalDensity.current.fontScale) == 1
    val onCardFocusChanged: (AppIconStyle, Boolean) -> Unit = { style, hasFocus ->
        if (hasFocus) {
            focusedStyle = style
            lastFocusedStyle = style
        } else if (focusedStyle == style) {
            focusedStyle = null
        }
    }
    val groupModifier = Modifier
        .fillMaxWidth()
        .selectableGroup()
        .semantics { contentDescription = sectionTitle }
    if (singleColumn) {
        Column(
            modifier = groupModifier,
            verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
        ) {
            AppIconStyle.entries.forEach { style ->
                AppIconStyleCard(
                    style = style,
                    selected = style == selectedStyle,
                    onClick = { onSelect(style) },
                    enabled = !applying,
                    focusRequester = cardFocusRequesters.getValue(style),
                    onFocusChanged = { hasFocus -> onCardFocusChanged(style, hasFocus) },
                    singleColumn = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    } else {
        Row(
            modifier = groupModifier.height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
        ) {
            AppIconStyle.entries.forEach { style ->
                AppIconStyleCard(
                    style = style,
                    selected = style == selectedStyle,
                    onClick = { onSelect(style) },
                    enabled = !applying,
                    focusRequester = cardFocusRequesters.getValue(style),
                    onFocusChanged = { hasFocus -> onCardFocusChanged(style, hasFocus) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun AppIconStyleCard(
    style: AppIconStyle,
    selected: Boolean,
    onClick: () -> Unit,
    focusRequester: FocusRequester,
    onFocusChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    singleColumn: Boolean = false,
) {
    val labelRes = when (style) {
        AppIconStyle.DEFAULT -> R.string.settings_app_icon_default
        AppIconStyle.INVERTED -> R.string.settings_app_icon_inverted
        AppIconStyle.BLACK_FRAME -> R.string.settings_app_icon_black_frame
    }
    val shape = MaterialTheme.shapes.medium
    val focusIndication = rememberAppFocusIndicationForShape(shape)
    val disabledFocusInteraction = remember { MutableInteractionSource() }
    val animatedBorderModifier = if (enabled) {
        Modifier.selectableCardBorder(selected = selected, shape = shape)
    } else {
        Modifier
    }
    val labelColor = if (enabled) appDesignPalette.textPrimary else appDesignPalette.textTertiary
    CompositionLocalProvider(LocalIndication provides focusIndication) {
        Surface(
            shape = shape,
            color = appDesignPalette.surface,
            border = if (enabled) null else BorderStroke(AppComponentTokens.CardBorderWidth, appDesignPalette.borderHairline),
            modifier = modifier
                .clip(shape)
                .onFocusChanged { onFocusChanged(it.hasFocus) }
                .focusRequester(focusRequester)
                .then(
                    if (enabled) {
                        Modifier
                    } else {
                        Modifier
                            .appFocusRingForShape(
                                interactionSource = disabledFocusInteraction,
                                shape = shape,
                            )
                            .focusable(interactionSource = disabledFocusInteraction)
                    },
                )
                .selectable(
                    selected = selected,
                    enabled = enabled,
                    role = Role.RadioButton,
                    onClick = onClick,
                )
                .then(animatedBorderModifier),
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                if (singleColumn) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(Spacing.s8),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIconStylePreview(
                            style = style,
                            modifier = Modifier.size(AppSize.IconPreviewSize),
                        )
                        Spacer(Modifier.width(AppSpacing.inlineGap))
                        Text(
                            text = stringResource(labelRes),
                            style = AppTextStyles.item,
                            color = labelColor,
                            minLines = 2,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(Spacing.s8),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        AppIconStylePreview(
                            style = style,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f),
                        )
                        Spacer(Modifier.height(AppSpacing.tightGap))
                        Text(
                            text = stringResource(labelRes),
                            style = AppTextStyles.item,
                            color = labelColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                if (selected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(Spacing.s4)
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
            }
        }
    }
}

@Composable
private fun AppIconStylePreview(
    style: AppIconStyle,
    modifier: Modifier = Modifier,
) {
    val previewBackground = when (style) {
        AppIconStyle.DEFAULT -> appDesignPalette(AppThemeMode.LIGHT, AppAccentId.AMBER).bg
        AppIconStyle.INVERTED -> appDesignPalette(AppThemeMode.DARK, AppAccentId.AMBER).bg
        AppIconStyle.BLACK_FRAME -> appDesignPalette(AppThemeMode.BLACK, AppAccentId.AMBER).bg
    }
    val foregroundRes = when (style) {
        AppIconStyle.DEFAULT -> R.drawable.ic_launcher_foreground
        AppIconStyle.INVERTED -> R.drawable.ic_launcher_foreground_inverted
        AppIconStyle.BLACK_FRAME -> R.drawable.ic_launcher_foreground_black_frame
    }
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(previewBackground)
            .border(AppComponentTokens.CardBorderWidth, appDesignPalette.borderHairline, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(foregroundRes),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .scale(1.5f),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FontScaleSection(
    selectedScale: Float,
    onFontScaleSelect: (Float) -> Unit,
) {
    val selectedOption = FontScalePolicy.resolve(selectedScale)
    val sectionTitle = stringResource(R.string.settings_font_size_title)
    SettingLabel(
        title = sectionTitle,
        subtitle = stringResource(R.string.settings_font_size_subtitle),
    )
    Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup()
            .semantics { contentDescription = sectionTitle },
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
    ) {
        FontScalePolicy.scaleOptions.forEach { option ->
            ChoiceChip(
                text = stringResource(fontScaleLabelRes(option)),
                selected = selectedOption == option,
                onClick = { onFontScaleSelect(option.scale) },
                shape = MaterialTheme.shapes.small,
            )
        }
    }
}

/** 应用语言选项组：分组标题由调用方一级标题提供，title 仅作读屏组名，这里只保留一条说明并紧接选项芯片。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppLanguageSection(
    title: String,
    subtitle: String,
    selectedLanguage: AppLanguage,
    onSelect: (AppLanguage) -> Unit,
) {
    Text(
        text = subtitle,
        style = AppTextStyles.caption,
        color = appDesignPalette.textSecondary,
    )
    Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup()
            .semantics { contentDescription = title },
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
    ) {
        AppLanguagePolicy.options.forEach { option ->
            val optionLabel = stringResource(appLanguageLabelRes(option))
            val optionDescription = stringResource(
                R.string.settings_option_content_description_format,
                title,
                optionLabel,
            )
            ChoiceChip(
                text = optionLabel,
                selected = selectedLanguage == option,
                onClick = { onSelect(option) },
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.semantics {
                    contentDescription = optionDescription
                },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LanguagePreferenceSection(
    title: String,
    subtitle: String,
    selectedCode: String,
    onSelect: (String) -> Unit,
) {
    SettingLabel(title = title, subtitle = subtitle)
    Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup()
            .semantics { contentDescription = title },
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
    ) {
        SettingsCodec.PREFERRED_LANGUAGE_CODES.forEach { code ->
            val optionLabel = stringResource(preferredLanguageLabelRes(code))
            val optionDescription = stringResource(
                R.string.settings_option_content_description_format,
                title,
                optionLabel,
            )
            ChoiceChip(
                text = optionLabel,
                selected = selectedCode == code,
                onClick = { onSelect(code) },
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.semantics {
                    contentDescription = optionDescription
                },
            )
        }
    }
}

/** 设置开关行内边距：行铺满整张设置卡，按压覆盖层与卡片边界齐平；首末行用 top/bottom 保留卡片外缘留白。 */
internal fun switchRowPadding(
    top: Dp = Spacing.s4,
    bottom: Dp = Spacing.s4,
): PaddingValues = PaddingValues(
    start = AppSettingsLayout.entryRowPaddingHorizontal,
    end = AppSettingsLayout.entryRowPaddingHorizontal,
    top = top,
    bottom = bottom,
)

@Composable
internal fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    contentPadding: PaddingValues = PaddingValues(
        horizontal = AppSettingsLayout.entryRowPaddingHorizontal,
        vertical = Spacing.s8,
    ),
) {
    val haptics = LocalAppHaptics.current
    val handleCheckedChange: (Boolean) -> Unit = { nextChecked ->
        haptics.perform(HapticTier.SELECT)
        onCheckedChange(nextChecked)
    }
    val interactionSource = remember { MutableInteractionSource() }
    val focusIndication = rememberAppFocusIndication(
        cornerRadius = AppRadii.card,
        drawPressOverlay = true,
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AppSettingsLayout.entryRowMinHeight)
            .toggleable(
                value = checked,
                interactionSource = interactionSource,
                indication = focusIndication,
                role = Role.Switch,
                onValueChange = handleCheckedChange,
            )
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = title,
                style = AppTextStyles.item,
                color = appDesignPalette.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(AppSpacing.tightGap))
            Text(
                text = subtitle,
                style = AppTextStyles.caption,
                color = appDesignPalette.textSecondary,
            )
        }
        Spacer(Modifier.width(Spacing.s4))
        // AppSwitch 仍接收指针点击，但清空语义并禁止焦点停靠；整行 toggleable 是唯一开关语义与焦点节点。
        AppSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier
                .clearAndSetSemantics { }
                .focusProperties { canFocus = false },
        )
    }
}
