/*
[INPUT]: 依赖 Compose Material3 CircularProgressIndicator、runtime Composable、ui.Modifier、ui.graphics.Color、ui.unit.Dp；依赖 ui.theme 的 AppComponentTokens、AppIconSize 与 appDesignPalette
[OUTPUT]: 导出 AppSpinner（统一 20dp 直径、2dp 线宽的加载指示器，Small/Medium/Large 三档别名均指向 20dp/2dp token）与 AppSpinnerDefaults 常量
[POS]: ui/components 的加载指示器统一组件。按钮内加载、行内/卡片加载与页面级延迟加载统一引用 AppSpinnerDefaults（尺寸取 AppIconSize.control 20dp，线宽取 AppComponentTokens.ProgressThinHeight 2dp），默认 accent 色；自身不声明 liveRegion，需要单次播报的调用方经 clearAndSetSemantics 组合描述。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.appDesignPalette

object AppSpinnerDefaults {
    val SmallSize: Dp = AppIconSize.control
    val SmallStroke: Dp = AppComponentTokens.ProgressThinHeight
    val MediumSize: Dp = AppIconSize.control
    val MediumStroke: Dp = AppComponentTokens.ProgressThinHeight
    val LargeSize: Dp = AppIconSize.control
    val LargeStroke: Dp = AppComponentTokens.ProgressThinHeight
}

@Composable
fun AppSpinner(
    modifier: Modifier = Modifier,
    size: Dp = AppSpinnerDefaults.MediumSize,
    strokeWidth: Dp = AppSpinnerDefaults.MediumStroke,
    color: Color = appDesignPalette.accent,
) {
    CircularProgressIndicator(
        color = color,
        strokeWidth = strokeWidth,
        modifier = modifier.size(size),
    )
}
