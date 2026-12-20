/*
[INPUT]: 依赖 Compose Material3（SwitchDefaults/SwitchColors、CheckboxDefaults/CheckboxColors、RadioButtonDefaults/RadioButtonColors、SliderDefaults/SliderColors）、runtime Composable 与 ui.graphics.Color；依赖同包 appColors、AppColors、MediaOverlayTokens
[OUTPUT]: 导出 @Composable appSwitchColors() 统一开关配色、appCheckboxColors()、appRadioButtonColors()、appSliderColors() 表单控件配色、MediaPrimaryButtonColors 数据类与 AppColors.mediaPrimaryButtonColors(onMediaOverlay) token 解析函数
[POS]: ui/theme 的控件配色唯一入口。Switch 关闭轨道用 inactiveTrack（现映射 controlTrack：borderHairline 与 textTertiary 4:6 混色，对表面约 2–3:1，目标是看得见而非 3:1 门禁）、关闭边框用 textTertiary、开启轨道与边框用 accent、滑块分别用 textTertiary 与 onAccent；Checkbox 选中/未选/勾选标记用 accent/textSecondary/onAccent；RadioButton 选中/未选用 accent/textSecondary；Slider 滑块与激活轨道用 accent、未激活轨道用 inactiveTrack（同映射 controlTrack，与 accent 以亮度/彩度区分，双色进度组件另用 inactiveTrackSeparator 分隔）。mediaPrimaryButtonColors 区分媒体覆盖层（overlayText 88% 白底 + PlayIconInk 图标）与主题表面（accent 底 + onAccent 图标）。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import androidx.compose.material3.CheckboxColors
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.RadioButtonColors
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

@Composable
fun appSwitchColors(): SwitchColors = SwitchDefaults.colors(
    checkedThumbColor = appColors.onAccent,
    checkedTrackColor = appColors.accent,
    checkedBorderColor = appColors.accent,
    uncheckedThumbColor = appColors.textTertiary,
    uncheckedTrackColor = appColors.inactiveTrack,
    uncheckedBorderColor = appColors.textTertiary,
)

@Composable
fun appCheckboxColors(): CheckboxColors = CheckboxDefaults.colors(
    checkedColor = appColors.accent,
    uncheckedColor = appColors.textSecondary,
    checkmarkColor = appColors.onAccent,
)

@Composable
fun appRadioButtonColors(): RadioButtonColors = RadioButtonDefaults.colors(
    selectedColor = appColors.accent,
    unselectedColor = appColors.textSecondary,
)

@Composable
fun appSliderColors(): SliderColors = SliderDefaults.colors(
    thumbColor = appColors.accent,
    activeTrackColor = appColors.accent,
    inactiveTrackColor = appColors.inactiveTrack,
)

/** 播放器主播放/暂停键的三色 token：底色、前景 icon 色与 1dp 描边色。 */
data class MediaPrimaryButtonColors(
    val background: Color,
    val foreground: Color,
    val border: Color,
)

/**
 * 播放器 72dp 主播放键的语义配色。
 * - onMediaOverlay = true（视频透明覆盖层）：固定 overlayText 88% 白底 + PlayIconInk 图标，不随主题反转为暗色。
 * - onMediaOverlay = false（浅色/深色音频页等主题表面）：主题 accent 底 + onAccent 图标，
 *   accent 对 background/surfaceElevated 的既有非文本对比 ≥3:1，避免白色圆与浅底融为一体。
 */
fun AppColors.mediaPrimaryButtonColors(onMediaOverlay: Boolean): MediaPrimaryButtonColors = if (onMediaOverlay) {
    MediaPrimaryButtonColors(
        background = MediaOverlayTokens.overlayText,
        foreground = MediaOverlayTokens.PlayIconInk,
        border = Color.Transparent,
    )
} else {
    MediaPrimaryButtonColors(
        background = accent,
        foreground = onAccent,
        border = accent,
    )
}
