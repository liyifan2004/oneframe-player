/*
[INPUT]: 依赖 Compose foundation（background、layout.Arrangement/Box/Column/Row/fillMaxSize/fillMaxWidth/padding）、Material3.Text、runtime.Composable、ui（Alignment、Modifier）、ui.tooling.preview.Preview、ui.theme（AppAccentId、AppDesignSelection、AppTextStyles、AppThemeMode、Spacing、appDesignPalette、OneFrameTheme）与同包 17 个新共享组件
[OUTPUT]: 导出 8 个分组 @Preview（Buttons/Forms/Overlays/Controls 四组 × 浅色与深色，group=new-components-light / new-components-dark），每个新组件均同时出现在浅色与深色预览中，覆盖 AppButton、AppIconButton、AppHintBubble、AppTextField、AppSearchField、AppBottomSheet、AppConfirmSheet、AppStatusBanner、AppDownloadProgress、AppHudPill、SelectionActionBar、AppCard、AppSwitch、AppCheckbox、AppRadio、AppSlider、AppLinearProgress
[POS]: ui/components 的新共享组件预览画廊。仅用于 Android Studio 与预览出图，经 OneFrameTheme 注入新设计色板并引用新组件公开 API；不引入截图测试依赖、不承载业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.liyifan.oneframe.ui.theme.AppAccentId
import com.liyifan.oneframe.ui.theme.AppDesignSelection
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.AppThemeMode
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

private const val PREVIEW_PROGRESS = 0.62f
private const val PREVIEW_PROGRESS_BUFFERED = 0.8f
private const val PREVIEW_SLIDER_VALUE = 0.4f
private const val PREVIEW_SLIDER_STEPS = 3

@Composable
private fun PreviewFrame(
    dark: Boolean,
    content: @Composable () -> Unit,
) {
    val mode = if (dark) AppThemeMode.DARK else AppThemeMode.LIGHT
    OneFrameTheme(selection = AppDesignSelection(mode = mode, accent = AppAccentId.AMBER)) {
        val palette = appDesignPalette
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.bg)
                .padding(Spacing.s16),
            contentAlignment = Alignment.TopStart,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Spacing.s12),
            ) {
                content()
            }
        }
    }
}

@Preview(name = "Buttons Light", group = "new-components-light", widthDp = 360, heightDp = 440, showBackground = true)
@Composable
fun ButtonsLightPreview() {
    PreviewFrame(dark = false) {
        val palette = appDesignPalette
        AppButton(text = "主要操作", onClick = {})
        AppButton(text = "次要操作", onClick = {}, variant = AppButtonVariant.Secondary)
        AppButton(text = "删除数据", onClick = {}, variant = AppButtonVariant.Destructive)
        AppButton(text = "文字操作", onClick = {}, variant = AppButtonVariant.Ghost)
        AppButton(
            text = "正在导入",
            onClick = {},
            options = AppButtonOptions(loading = true, leadingIcon = AppIcons.Add),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s8)) {
            AppIconButton(icon = AppIcons.Search, hint = "搜索", onClick = {})
            AppIconButton(icon = AppIcons.Close, hint = "关闭", onClick = {})
            AppIconButton(
                icon = AppIcons.PlayArrow,
                hint = "播放",
                onClick = {},
                options = AppIconButtonOptions(circular = true),
            )
            AppIconButton(
                icon = AppIcons.Star,
                hint = "已收藏",
                onClick = {},
                options = AppIconButtonOptions(selected = true, tint = palette.accent),
            )
            AppIconButton(
                icon = AppIcons.MoreVert,
                hint = "更多",
                onClick = {},
                options = AppIconButtonOptions(enabled = false),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s8)) {
            AppHudPill(text = "1.5×", hint = "点击取消锁定倍速", icon = AppIcons.Speed, onClick = {})
            AppHudPill(text = "静音", hint = "点击恢复音量", onClick = {})
        }
        SelectionActionBar(countText = "已选 3 项", onCancel = {}) {
            SelectionActionBarButton(icon = AppIcons.Star, hint = "收藏", onClick = {})
            SelectionActionBarButton(icon = AppIcons.DeleteOutline, hint = "移除", destructive = true, onClick = {})
        }
    }
}

@Preview(name = "Buttons Dark", group = "new-components-dark", widthDp = 360, heightDp = 440, showBackground = true)
@Composable
fun ButtonsDarkPreview() {
    PreviewFrame(dark = true) {
        val palette = appDesignPalette
        AppButton(text = "主要操作", onClick = {})
        AppButton(text = "次要操作", onClick = {}, variant = AppButtonVariant.Secondary)
        AppButton(text = "删除数据", onClick = {}, variant = AppButtonVariant.Destructive)
        AppButton(text = "文字操作", onClick = {}, variant = AppButtonVariant.Ghost)
        AppButton(
            text = "正在导入",
            onClick = {},
            options = AppButtonOptions(loading = true, leadingIcon = AppIcons.Add),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s8)) {
            AppIconButton(icon = AppIcons.Search, hint = "搜索", onClick = {})
            AppIconButton(icon = AppIcons.Close, hint = "关闭", onClick = {})
            AppIconButton(
                icon = AppIcons.PlayArrow,
                hint = "播放",
                onClick = {},
                options = AppIconButtonOptions(circular = true),
            )
            AppIconButton(
                icon = AppIcons.Star,
                hint = "已收藏",
                onClick = {},
                options = AppIconButtonOptions(selected = true, tint = palette.accent),
            )
            AppIconButton(
                icon = AppIcons.MoreVert,
                hint = "更多",
                onClick = {},
                options = AppIconButtonOptions(enabled = false),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s8)) {
            AppHudPill(text = "1.5×", hint = "点击取消锁定倍速", icon = AppIcons.Speed, onClick = {})
            AppHudPill(text = "静音", hint = "点击恢复音量", onClick = {})
        }
        SelectionActionBar(countText = "已选 3 项", onCancel = {}) {
            SelectionActionBarButton(icon = AppIcons.Star, hint = "收藏", onClick = {})
            SelectionActionBarButton(icon = AppIcons.DeleteOutline, hint = "移除", destructive = true, onClick = {})
        }
    }
}

@Preview(name = "Forms Light", group = "new-components-light", widthDp = 360, heightDp = 420, showBackground = true)
@Composable
fun FormsLightPreview() {
    PreviewFrame(dark = false) {
        AppTextField(
            value = "",
            onValueChange = {},
            options = AppTextFieldOptions(label = "文件夹名称", placeholder = "输入名称", leadingIcon = AppIcons.Edit),
        )
        AppTextField(
            value = "未命名",
            onValueChange = {},
            options = AppTextFieldOptions(label = "文件夹名称", errorMessage = "名称不能为空"),
        )
        AppTextField(
            value = "禁用状态",
            onValueChange = {},
            options = AppTextFieldOptions(label = "标题", enabled = false),
        )
        AppSearchField(
            value = "电影",
            onValueChange = {},
            clearHint = "清除搜索",
            options = AppSearchFieldOptions(placeholder = "搜索媒体"),
        )
        AppStatusBanner(
            title = "正在下载更新",
            options = AppStatusBannerOptions(message = "下载完成后提示安装。"),
        )
        AppStatusBanner(
            title = "扫描失败",
            options = AppStatusBannerOptions(
                message = "请检查文件夹权限后重试。",
                tone = AppStatusBannerTone.Error,
                onDismiss = {},
            ),
        )
        AppDownloadProgress(
            progress = PREVIEW_PROGRESS,
            options = AppDownloadProgressOptions(title = "正在下载更新", statusText = "版本 0.9.73", onCancel = {}),
        )
        AppLinearProgress(fraction = PREVIEW_PROGRESS, bufferedFraction = PREVIEW_PROGRESS_BUFFERED)
    }
}

@Preview(name = "Forms Dark", group = "new-components-dark", widthDp = 360, heightDp = 420, showBackground = true)
@Composable
fun FormsDarkPreview() {
    PreviewFrame(dark = true) {
        AppTextField(
            value = "",
            onValueChange = {},
            options = AppTextFieldOptions(label = "文件夹名称", placeholder = "输入名称", leadingIcon = AppIcons.Edit),
        )
        AppTextField(
            value = "未命名",
            onValueChange = {},
            options = AppTextFieldOptions(label = "文件夹名称", errorMessage = "名称不能为空"),
        )
        AppTextField(
            value = "禁用状态",
            onValueChange = {},
            options = AppTextFieldOptions(label = "标题", enabled = false),
        )
        AppSearchField(
            value = "电影",
            onValueChange = {},
            clearHint = "清除搜索",
            options = AppSearchFieldOptions(placeholder = "搜索媒体"),
        )
        AppStatusBanner(
            title = "正在下载更新",
            options = AppStatusBannerOptions(message = "下载完成后提示安装。"),
        )
        AppStatusBanner(
            title = "扫描失败",
            options = AppStatusBannerOptions(
                message = "请检查文件夹权限后重试。",
                tone = AppStatusBannerTone.Error,
                onDismiss = {},
            ),
        )
        AppDownloadProgress(
            progress = PREVIEW_PROGRESS,
            options = AppDownloadProgressOptions(title = "正在下载更新", statusText = "版本 0.9.73", onCancel = {}),
        )
        AppLinearProgress(fraction = PREVIEW_PROGRESS, bufferedFraction = PREVIEW_PROGRESS_BUFFERED)
    }
}

@Preview(name = "Overlays Light", group = "new-components-light", widthDp = 360, heightDp = 400, showBackground = true)
@Composable
fun OverlaysLightPreview() {
    PreviewFrame(dark = false) {
        val palette = appDesignPalette
        AppHintBubble(text = "关闭")
        AppIconButton(
            icon = AppIcons.Speed,
            hint = "点击取消锁定倍速",
            onClick = {},
            options = AppIconButtonOptions(circular = true),
        )
        AppCard {
            AppConfirmSheetContent(
                texts = AppConfirmSheetTexts(
                    title = "移除文件夹",
                    message = "仅从媒体库移除，原文件不会被删除。",
                    confirmText = "移除",
                    dismissText = "取消",
                ),
                options = AppConfirmSheetOptions(destructive = true),
                onConfirm = {},
                onDismiss = {},
            )
        }
        AppBottomSheetSurface(onDismissRequest = {}, animateEntrance = false) {
            Text(text = "选择排序方式", style = AppTextStyles.heading, color = palette.textPrimary)
            Text(
                text = "名称",
                style = AppTextStyles.body,
                color = palette.textPrimary,
                modifier = Modifier.padding(top = Spacing.s12),
            )
            Text(
                text = "添加时间",
                style = AppTextStyles.body,
                color = palette.textSecondary,
                modifier = Modifier.padding(top = Spacing.s8),
            )
        }
    }
}

@Preview(name = "Overlays Dark", group = "new-components-dark", widthDp = 360, heightDp = 400, showBackground = true)
@Composable
fun OverlaysDarkPreview() {
    PreviewFrame(dark = true) {
        val palette = appDesignPalette
        AppHintBubble(text = "关闭")
        AppIconButton(
            icon = AppIcons.Speed,
            hint = "点击取消锁定倍速",
            onClick = {},
            options = AppIconButtonOptions(circular = true),
        )
        AppCard {
            AppConfirmSheetContent(
                texts = AppConfirmSheetTexts(
                    title = "移除文件夹",
                    message = "仅从媒体库移除，原文件不会被删除。",
                    confirmText = "移除",
                    dismissText = "取消",
                ),
                options = AppConfirmSheetOptions(destructive = true),
                onConfirm = {},
                onDismiss = {},
            )
        }
        AppBottomSheetSurface(onDismissRequest = {}, animateEntrance = false) {
            Text(text = "选择排序方式", style = AppTextStyles.heading, color = palette.textPrimary)
            Text(
                text = "名称",
                style = AppTextStyles.body,
                color = palette.textPrimary,
                modifier = Modifier.padding(top = Spacing.s12),
            )
            Text(
                text = "添加时间",
                style = AppTextStyles.body,
                color = palette.textSecondary,
                modifier = Modifier.padding(top = Spacing.s8),
            )
        }
    }
}

@Preview(name = "Controls Light", group = "new-components-light", widthDp = 360, heightDp = 480, showBackground = true)
@Composable
fun ControlsLightPreview() {
    PreviewFrame(dark = false) {
        val palette = appDesignPalette
        AppCard {
            Text(text = "静态卡片", style = AppTextStyles.item, color = palette.textPrimary)
            Text(text = "无描边、无投影", style = AppTextStyles.caption, color = palette.textSecondary)
        }
        AppCard(onClick = {}) {
            Text(text = "可点击卡片", style = AppTextStyles.item, color = palette.textPrimary)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s12)) {
            AppSwitch(checked = true, onCheckedChange = {}, contentDescription = "后台播放")
            AppSwitch(checked = false, onCheckedChange = {}, contentDescription = "自动播放")
            AppSwitch(checked = true, onCheckedChange = {}, enabled = false, contentDescription = "禁用")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s12)) {
            AppCheckbox(checked = true, onCheckedChange = {}, options = AppCheckboxOptions(contentDescription = "全选"))
            AppCheckbox(checked = false, onCheckedChange = {}, options = AppCheckboxOptions(contentDescription = "单项"))
            AppCheckbox(
                checked = true,
                onCheckedChange = {},
                options = AppCheckboxOptions(indeterminate = true, contentDescription = "部分选中"),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s12)) {
            AppRadio(selected = true, onClick = {}, contentDescription = "名称")
            AppRadio(selected = false, onClick = {}, contentDescription = "添加时间")
            AppRadio(selected = false, onClick = {}, enabled = false, contentDescription = "禁用")
        }
        AppSlider(value = PREVIEW_SLIDER_VALUE, onValueChange = {}, options = AppSliderOptions(contentDescription = "音量"))
        AppSlider(
            value = PREVIEW_SLIDER_VALUE,
            onValueChange = {},
            options = AppSliderOptions(steps = PREVIEW_SLIDER_STEPS, enabled = false, contentDescription = "禁用滑杆"),
        )
    }
}

@Preview(name = "Controls Dark", group = "new-components-dark", widthDp = 360, heightDp = 480, showBackground = true)
@Composable
fun ControlsDarkPreview() {
    PreviewFrame(dark = true) {
        val palette = appDesignPalette
        AppCard {
            Text(text = "静态卡片", style = AppTextStyles.item, color = palette.textPrimary)
            Text(text = "无描边、无投影", style = AppTextStyles.caption, color = palette.textSecondary)
        }
        AppCard(onClick = {}) {
            Text(text = "可点击卡片", style = AppTextStyles.item, color = palette.textPrimary)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s12)) {
            AppSwitch(checked = true, onCheckedChange = {}, contentDescription = "后台播放")
            AppSwitch(checked = false, onCheckedChange = {}, contentDescription = "自动播放")
            AppSwitch(checked = true, onCheckedChange = {}, enabled = false, contentDescription = "禁用")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s12)) {
            AppCheckbox(checked = true, onCheckedChange = {}, options = AppCheckboxOptions(contentDescription = "全选"))
            AppCheckbox(checked = false, onCheckedChange = {}, options = AppCheckboxOptions(contentDescription = "单项"))
            AppCheckbox(
                checked = true,
                onCheckedChange = {},
                options = AppCheckboxOptions(indeterminate = true, contentDescription = "部分选中"),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s12)) {
            AppRadio(selected = true, onClick = {}, contentDescription = "名称")
            AppRadio(selected = false, onClick = {}, contentDescription = "添加时间")
            AppRadio(selected = false, onClick = {}, enabled = false, contentDescription = "禁用")
        }
        AppSlider(value = PREVIEW_SLIDER_VALUE, onValueChange = {}, options = AppSliderOptions(contentDescription = "音量"))
        AppSlider(
            value = PREVIEW_SLIDER_VALUE,
            onValueChange = {},
            options = AppSliderOptions(steps = PREVIEW_SLIDER_STEPS, enabled = false, contentDescription = "禁用滑杆"),
        )
    }
}
