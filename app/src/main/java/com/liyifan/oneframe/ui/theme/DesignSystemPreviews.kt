/*
[INPUT]: 依赖 Compose 预览注解与布局（Preview、Column、Row、Box、background、indication、interaction（FocusInteraction、MutableInteractionSource）、shape.CircleShape、clip、padding、size、height、fillMaxWidth、fillMaxSize、Arrangement），Material3（BottomSheetDefaults、Icon、MaterialTheme、Surface、Text），runtime（CompositionLocalProvider、LaunchedEffect、remember），依赖同包 OneFrameTheme、appColors、LocalAppColors、LocalAppDesignPalette、withHighContrast、AppFocusIndication、AppLayout、AppPlayerLayout、AppSpacing、Spacing、MediaOverlayTokens、AppIconSize、AppIcons 与 domain（AppAccentId、AppAppearance、AppThemeMode）；依赖 ui.components（AppTopBar、AppPrimaryButton、AppSecondaryButton、AppTextButton、AppAlertDialog、AlertDialogInitialFocus、AppOutlinedTextField、AppCardContainer、ChoiceChip、SectionHeader、AppStatusMessage、AppMessageSeverity、EmptyState、DurationBadge、WatchStatusBadge、PlaybackProgressBar、PlayerSeekBar、SkeletonPlaceholder）
[OUTPUT]: 导出系统/浅色/深色/纯黑四档模式 × 琥珀/墨绿/莓红三强调色共 12 个主题预览、1.4 倍/2.0 倍大字号、组件状态（加载/危险按钮/卡片/芯片）、RTL、确认对话框、播放器进度条拖动气泡、底部弹层样张、播放器控制层焦点态（触屏与 TV/键盘焦点环）与高对比度文字预览（共 21 个 @Preview），供 Android Studio 与 android preview render 无设备出图
[POS]: ui/theme 的 Compose 视觉预览样本。全部经 OneFrameTheme(appearance) 组合 AppAppearance，覆盖 4 模式 × 3 强调色与组件状态、确认对话框、底部弹层样张、播放器焦点态和高对比度预览；只组合已有组件与令牌，不含业务状态，不改动真实页面。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.ui.components.AlertDialogInitialFocus
import com.liyifan.oneframe.ui.components.AppAlertDialog
import com.liyifan.oneframe.ui.components.AppCardContainer
import com.liyifan.oneframe.ui.components.AppMessageSeverity
import com.liyifan.oneframe.ui.components.AppOutlinedTextField
import com.liyifan.oneframe.ui.components.AppPrimaryButton
import com.liyifan.oneframe.ui.components.AppSecondaryButton
import com.liyifan.oneframe.ui.components.AppStatusMessage
import com.liyifan.oneframe.ui.components.AppTextButton
import com.liyifan.oneframe.ui.components.AppTopBar
import com.liyifan.oneframe.ui.components.ChoiceChip
import com.liyifan.oneframe.ui.components.DurationBadge
import com.liyifan.oneframe.ui.components.EmptyState
import com.liyifan.oneframe.ui.components.PlaybackProgressBar
import com.liyifan.oneframe.ui.components.PlayerSeekBar
import com.liyifan.oneframe.ui.components.SectionHeader
import com.liyifan.oneframe.ui.components.SkeletonPlaceholder
import com.liyifan.oneframe.ui.components.WatchStatusBadge
import com.liyifan.oneframe.ui.theme.AppSize

@Composable
private fun DesignSystemPreviewContent(
    appearance: AppAppearance,
    fontScale: Float = 1f,
) {
    OneFrameTheme(appearance = appearance, fontScale = fontScale) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(appColors.background),
        ) {
            AppTopBar(
                title = "一格",
                subtitle = "本地音视频播放器",
                onBack = {},
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppLayout.screenHorizontal),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.blockGap),
            ) {
                DesignSystemPreviewHeaderSection(appearance = appearance)
                DesignSystemPreviewInputSection()
                DesignSystemPreviewStatusSection()
                DesignSystemPreviewCardSection()
                DesignSystemPreviewSkeletonSection()
                DesignSystemPreviewEmptyStateSection()
                Spacer(Modifier.height(Spacing.s16))
            }
        }
    }
}

@Composable
private fun DesignSystemPreviewHeaderSection(appearance: AppAppearance) {
    SectionHeader(title = "外观", meta = "${appearance.mode.storageKey} / ${appearance.accent.storageKey}")
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s8)) {
        ChoiceChip(text = "全部", selected = true, onClick = {})
        ChoiceChip(text = "视频", selected = false, onClick = {})
        ChoiceChip(text = "音频", selected = false, onClick = {})
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppPrimaryButton(text = "导入文件夹", onClick = {})
        AppSecondaryButton(text = "取消", onClick = {})
    }
}

@Composable
private fun DesignSystemPreviewInputSection() {
    AppOutlinedTextField(
        value = "",
        onValueChange = {},
        modifier = Modifier.fillMaxWidth(),
        label = "标签名称",
        placeholder = "输入标签名称",
        leadingIcon = AppIcons.Sell,
        leadingIconContentDescription = null,
    )
    AppOutlinedTextField(
        value = "超长标签名称示例",
        onValueChange = {},
        modifier = Modifier.fillMaxWidth(),
        isError = true,
        label = "标签名称",
        supportingText = "标签名称不能超过 24 个字符",
    )
}

@Composable
private fun DesignSystemPreviewStatusSection() {
    AppStatusMessage(
        text = "无法读取该文件夹，请检查存储权限后重试。",
        severity = AppMessageSeverity.ERROR,
    )
    AppStatusMessage(
        text = "还有 3 个媒体文件未找到。",
        severity = AppMessageSeverity.WARNING,
    )
}

@Composable
private fun DesignSystemPreviewCardSection() {
    AppCardContainer {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.inlineGap)) {
            Text(
                text = "示例媒体 · 第 1 集",
                style = MaterialTheme.typography.titleMedium,
                color = appColors.textPrimary,
            )
            Text(
                text = "上次播放到 12:34 / 45:00",
                style = MaterialTheme.typography.bodySmall,
                color = appColors.textSecondary,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DurationBadge(durationMs = 2_700_000L)
                WatchStatusBadge(positionMs = 754_000L, durationMs = 2_700_000L)
            }
            PlaybackProgressBar(
                progress = 0.28f,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun DesignSystemPreviewSkeletonSection() {
    SkeletonPlaceholder(
        modifier = Modifier
            .fillMaxWidth()
            .height(AppComponentTokens.EmptyStateIconContainerSize),
    )
}

@Composable
private fun DesignSystemPreviewEmptyStateSection() {
    EmptyState(
        icon = AppIcons.FolderOpen,
        title = "还没有媒体",
        description = "导入一个本地文件夹，即可开始浏览与播放。",
        action = {
            AppPrimaryButton(text = "导入文件夹", onClick = {})
        },
    )
}

@Preview(name = "System Amber", group = "themes", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
fun DesignSystemPreviewSystemAmber() {
    DesignSystemPreviewContent(
        AppAppearance(mode = AppThemeMode.SYSTEM, accent = AppAccentId.AMBER),
    )
}

@Preview(name = "System Moss", group = "themes", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
fun DesignSystemPreviewSystemMoss() {
    DesignSystemPreviewContent(
        AppAppearance(mode = AppThemeMode.SYSTEM, accent = AppAccentId.MOSS),
    )
}

@Preview(name = "System Berry", group = "themes", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
fun DesignSystemPreviewSystemBerry() {
    DesignSystemPreviewContent(
        AppAppearance(mode = AppThemeMode.SYSTEM, accent = AppAccentId.BERRY),
    )
}

@Preview(name = "Light Amber", group = "themes", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
fun DesignSystemPreviewLightAmber() {
    DesignSystemPreviewContent(
        AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER),
    )
}

@Preview(name = "Light Moss", group = "themes", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
fun DesignSystemPreviewLightMoss() {
    DesignSystemPreviewContent(
        AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.MOSS),
    )
}

@Preview(name = "Light Berry", group = "themes", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
fun DesignSystemPreviewLightBerry() {
    DesignSystemPreviewContent(
        AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.BERRY),
    )
}

@Preview(name = "Dark Amber", group = "themes", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
fun DesignSystemPreviewDarkAmber() {
    DesignSystemPreviewContent(
        AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER),
    )
}

@Preview(name = "Dark Moss", group = "themes", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
fun DesignSystemPreviewDarkMoss() {
    DesignSystemPreviewContent(
        AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.MOSS),
    )
}

@Preview(name = "Dark Berry", group = "themes", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
fun DesignSystemPreviewDarkBerry() {
    DesignSystemPreviewContent(
        AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.BERRY),
    )
}

@Preview(name = "Black Amber", group = "themes", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
fun DesignSystemPreviewBlackAmber() {
    DesignSystemPreviewContent(
        AppAppearance(mode = AppThemeMode.BLACK, accent = AppAccentId.AMBER),
    )
}

@Preview(name = "Black Moss", group = "themes", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
fun DesignSystemPreviewBlackMoss() {
    DesignSystemPreviewContent(
        AppAppearance(mode = AppThemeMode.BLACK, accent = AppAccentId.MOSS),
    )
}

@Preview(name = "Black Berry", group = "themes", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
fun DesignSystemPreviewBlackBerry() {
    DesignSystemPreviewContent(
        AppAppearance(mode = AppThemeMode.BLACK, accent = AppAccentId.BERRY),
    )
}

@Preview(name = "Light Amber Large Text", group = "font-scale", widthDp = 360, heightDp = 900, showBackground = true, fontScale = 1.4f)
@Composable
fun DesignSystemPreviewLightAmberLargeText() {
    DesignSystemPreviewContent(
        AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER),
        fontScale = 1.4f,
    )
}

@Preview(name = "Dark Moss Two X Text", group = "font-scale", widthDp = 360, heightDp = 900, showBackground = true, fontScale = 2.0f)
@Composable
fun DesignSystemPreviewDarkMossTwoXText() {
    DesignSystemPreviewContent(
        AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.MOSS),
        fontScale = 2.0f,
    )
}

@Composable
private fun ComponentStatePreviewContent(appearance: AppAppearance) {
    OneFrameTheme(appearance = appearance, fontScale = 1f) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(appColors.background)
                .padding(AppLayout.screenHorizontal),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.blockGap),
        ) {
            SectionHeader(title = "组件状态")
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s8)) {
                ChoiceChip(selected = true, onClick = {}) {
                    Text(
                        text = "已选",
                        style = MaterialTheme.typography.labelMedium,
                        color = appColors.onAccent,
                    )
                }
                ChoiceChip(
                    selected = false,
                    onClick = {},
                    role = androidx.compose.ui.semantics.Role.Checkbox,
                ) {
                    Text(
                        text = "未选",
                        style = MaterialTheme.typography.labelMedium,
                        color = appColors.textSecondary,
                    )
                }
            }
            AppCardContainer(elevated = true) {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.inlineGap)) {
                    Text(
                        text = "elevated 卡片",
                        style = MaterialTheme.typography.titleMedium,
                        color = appColors.textPrimary,
                    )
                    Text(
                        text = "统一圆角、描边与内边距",
                        style = MaterialTheme.typography.bodySmall,
                        color = appColors.textSecondary,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s8)) {
                AppPrimaryButton(text = "处理中", onClick = {}, loading = true)
                AppSecondaryButton(text = "恢复默认", onClick = {}, destructive = true)
            }
            AppOutlinedTextField(
                value = "invalid",
                onValueChange = {},
                modifier = Modifier.fillMaxWidth(),
                isError = true,
                label = "媒体地址",
                errorMessage = "仅支持 HTTPS 链接",
            )
        }
    }
}

@Preview(name = "Component States", group = "components", widthDp = 360, heightDp = 640, showBackground = true)
@Composable
fun DesignSystemPreviewComponentStates() {
    ComponentStatePreviewContent(AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER))
}

@Preview(name = "Component States RTL", group = "components", widthDp = 360, heightDp = 640, showBackground = true, locale = "ar")
@Composable
fun DesignSystemPreviewComponentStatesRtl() {
    ComponentStatePreviewContent(AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.BERRY))
}

@Preview(name = "Confirm Dialog", group = "overlays", widthDp = 360, heightDp = 640, showBackground = true)
@Composable
fun DesignSystemPreviewConfirmDialog() {
    OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER), fontScale = 1f) {
        AppAlertDialog(
            onDismissRequest = {},
            title = {
                Text(
                    text = "移除导入的文件夹",
                    style = MaterialTheme.typography.titleMedium,
                    color = appColors.textPrimary,
                )
            },
            text = {
                Text(
                    text = "原文件不会被删除，重新导入同一路径可恢复播放记录。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = appColors.textSecondary,
                )
            },
            confirmButton = {
                AppTextButton(
                    onClick = {},
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = appDesignPalette.danger,
                        disabledContentColor = appDesignPalette.textTertiary,
                    ),
                ) {
                    Text(text = "移除")
                }
            },
            dismissButton = {
                AppTextButton(onClick = {}) {
                    Text(text = "取消")
                }
            },
            initialFocus = AlertDialogInitialFocus.DISMISS,
        )
    }
}

@Preview(name = "Player Seek Bar Scrub", group = "overlays", widthDp = 360, heightDp = 260, showBackground = true)
@Composable
fun DesignSystemPreviewPlayerSeekBar() {
    OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER), fontScale = 1f) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(appColors.background)
                .padding(AppLayout.screenHorizontal),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.blockGap),
        ) {
            SectionHeader(title = "播放器进度条")
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(AppSize.LoadingStateMinHeight),
                contentAlignment = Alignment.Center,
            ) {
                PlayerSeekBar(
                    positionMs = 30_000L,
                    bufferedPositionMs = 45_000L,
                    durationMs = 60_000L,
                    isScrubbing = true,
                    onScrubStart = {},
                    onScrub = {},
                    onScrubEnd = {},
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SheetPreviewContent(appearance: AppAppearance) {
    OneFrameTheme(appearance = appearance, fontScale = 1f) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(appColors.background),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MediaOverlayTokens.scrimSoft),
            )
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                shape = AppSheetShape,
                color = appColors.surface,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.sheetHorizontal, vertical = Spacing.s8),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sheetOptionGap),
                ) {
                    BottomSheetDefaults.DragHandle(color = appColors.controlBorder)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.blockGap),
                    ) {
                        SectionHeader(title = "播放速度")
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s8)) {
                            ChoiceChip(text = "0.75x", selected = false, onClick = {})
                            ChoiceChip(text = "1.0x", selected = true, onClick = {})
                            ChoiceChip(text = "1.25x", selected = false, onClick = {})
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.s8, Alignment.End),
                        ) {
                            AppTextButton(onClick = {}) {
                                Text(text = "恢复 1x")
                            }
                            AppPrimaryButton(text = "完成", onClick = {})
                        }
                    }
                }
            }
        }
    }
}

@Preview(name = "Modal Bottom Sheet", group = "overlays", widthDp = 360, heightDp = 640, showBackground = true)
@Composable
fun DesignSystemPreviewModalBottomSheet() {
    SheetPreviewContent(AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER))
}

@Composable
private fun FocusedPlayerControl(
    icon: ImageVector,
    contentDescription: String,
    size: Dp,
    focusCornerRadius: Dp,
    enhancedForTv: Boolean,
) {
    val colors = appColors
    val interactionSource = remember { MutableInteractionSource() }
    val indication = remember(colors.accent, colors.onAccent, focusCornerRadius, enhancedForTv) {
        AppFocusIndication(
            accentColor = colors.accent,
            onAccentColor = colors.onAccent,
            cornerRadius = focusCornerRadius,
            drawPressOverlay = false,
            enhancedForTv = enhancedForTv,
        )
    }
    LaunchedEffect(interactionSource) {
        interactionSource.emit(FocusInteraction.Focus())
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(MediaOverlayTokens.scrim)
            .indication(interactionSource = interactionSource, indication = indication),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = MediaOverlayTokens.OverlayTextPrimary,
            modifier = Modifier.size(AppIconSize.s24),
        )
    }
}

@Composable
private fun PlayerFocusPreviewContent(appearance: AppAppearance) {
    OneFrameTheme(appearance = appearance, fontScale = 1f) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MediaOverlayTokens.scrimDense)
                .padding(AppLayout.screenHorizontal),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sectionGap, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "播放器控制层焦点态",
                style = MaterialTheme.typography.titleMedium,
                color = MediaOverlayTokens.OverlayTextPrimary,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FocusedPlayerControl(
                    icon = AppIcons.FastRewind,
                    contentDescription = "快退",
                    size = AppPlayerLayout.stepButtonSize,
                    focusCornerRadius = AppPlayerLayout.stepButtonCornerRadius,
                    enhancedForTv = false,
                )
                FocusedPlayerControl(
                    icon = AppIcons.PlayArrow,
                    contentDescription = "播放",
                    size = AppPlayerLayout.primaryButtonSize,
                    focusCornerRadius = AppPlayerLayout.primaryButtonCornerRadius,
                    enhancedForTv = true,
                )
                FocusedPlayerControl(
                    icon = AppIcons.FastForward,
                    contentDescription = "快进",
                    size = AppPlayerLayout.stepButtonSize,
                    focusCornerRadius = AppPlayerLayout.stepButtonCornerRadius,
                    enhancedForTv = false,
                )
            }
            Text(
                text = "TV / 键盘焦点环 + 触屏焦点环",
                style = MaterialTheme.typography.bodySmall,
                color = MediaOverlayTokens.overlayText,
            )
        }
    }
}

@Preview(name = "Player Controls Focus", group = "overlays", widthDp = 360, heightDp = 260, showBackground = true)
@Composable
fun DesignSystemPreviewPlayerControlsFocus() {
    PlayerFocusPreviewContent(AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER))
}

@Composable
private fun HighContrastPreviewContent() {
    OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER), fontScale = 1f) {
        val highContrastPalette = appDesignPalette.withHighContrast(enabled = true)
        val highContrastColors = appColors.withHighContrast(enabled = true)
        CompositionLocalProvider(
            LocalAppDesignPalette provides highContrastPalette,
            LocalAppColors provides highContrastColors,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(appColors.background)
                    .padding(AppLayout.screenHorizontal),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.blockGap),
            ) {
                SectionHeader(title = "高对比度文字")
                Text(
                    text = "次级文字并入主文字，边框与描边提升到可感知对比度。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = appColors.textSecondary,
                )
                AppCardContainer {
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.inlineGap)) {
                        Text(
                            text = "高对比度卡片",
                            style = MaterialTheme.typography.titleMedium,
                            color = appColors.textPrimary,
                        )
                        Text(
                            text = "辅助说明文字在高对比模式下保持清晰可辨。",
                            style = MaterialTheme.typography.bodySmall,
                            color = appColors.textSecondary,
                        )
                    }
                }
                AppOutlinedTextField(
                    value = "invalid",
                    onValueChange = {},
                    modifier = Modifier.fillMaxWidth(),
                    isError = true,
                    label = "媒体地址",
                    errorMessage = "仅支持 HTTPS 链接",
                )
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s8)) {
                    AppPrimaryButton(text = "主要操作", onClick = {})
                    AppSecondaryButton(text = "次要操作", onClick = {})
                }
            }
        }
    }
}

@Preview(name = "High Contrast Text", group = "accessibility", widthDp = 360, heightDp = 640, showBackground = true)
@Composable
fun DesignSystemPreviewHighContrastText() {
    HighContrastPreviewContent()
}
