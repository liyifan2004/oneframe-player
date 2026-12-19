/*
[INPUT]: 依赖 ui.theme.AppFocusDefaults 的 TvStrokeWidth；不依赖 Android 或 Compose 运行时
[OUTPUT]: 导出 TvComponentVisualPolicy、resolveTvComponentVisualPolicy() 与 shouldUseTvComponents(isTelevisionDevice)
[POS]: ui/components/tv 的 TV 组件准入与焦点视觉纯规则唯一来源。shouldUseTvComponents 是入口处选择 tv-material 组件或手机组件的唯一判定：仅 rememberTelevisionDevice() 为 true 的电视设备返回 true，手机、平板与外接键盘手机保持手机组件；resolveTvComponentVisualPolicy 让 TV 卡片取消焦点缩放（focusedScale = 1.0）并保留 3dp 焦点描边宽度，供 JVM 单测覆盖。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components.tv

import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.ui.theme.AppFocusDefaults

/** TV 组件焦点视觉策略：不缩放，仅保留 3dp focusRing 描边宽度。 */
internal data class TvComponentVisualPolicy(
    val focusedScale: Float,
    val focusedBorderWidth: Dp,
)

internal fun resolveTvComponentVisualPolicy(): TvComponentVisualPolicy = TvComponentVisualPolicy(
    focusedScale = 1f,
    focusedBorderWidth = AppFocusDefaults.TvStrokeWidth,
)

/** 纯规则：仅真电视设备启用 tv-material 组件；手机、平板与外接键盘手机保持手机组件。 */
internal fun shouldUseTvComponents(isTelevisionDevice: Boolean): Boolean = isTelevisionDevice
