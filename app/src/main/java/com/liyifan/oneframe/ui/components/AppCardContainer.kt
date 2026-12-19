/*
[INPUT]: 依赖 Compose Material3 Surface、MaterialTheme、layout ColumnScope/Column/fillMaxWidth/padding、runtime Composable、ui.Modifier、ui.unit.Dp；依赖 ui.theme（AppCard、AppComponentTokens、appDesignPalette）
[OUTPUT]: 导出 AppCardContainer 静态卡片容器（默认 surface 底色，elevated 变体 surfaceSunken；统一 radiusCard 18dp 圆角、无描边、无投影与 AppCard 内边距）
[POS]: ui/components 的卡片容器统一组件。设置信息卡、关于信息卡、更新摘要卡与播放器设置分区共用 AppCardContainer，以 surface/surfaceSunken 底色与留白分组，遵循静态容器不描边、不投影；可点击卡片场景由调用方复用 AppClickableSurface 并传 1dp borderHairline，按下时自动切换 surfaceSunken 底与 0.98 缩放。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.ui.theme.AppCard
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.appDesignPalette

@Composable
fun AppCardContainer(
    modifier: Modifier = Modifier,
    elevated: Boolean = false,
    padding: Dp = AppCard.padding,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = appDesignPalette
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = AppShapeCard,
        color = if (elevated) palette.surfaceSunken else palette.surface,
        contentColor = palette.textPrimary,
        tonalElevation = AppComponentTokens.NoElevation,
        shadowElevation = AppComponentTokens.NoElevation,
    ) {
        Column(
            modifier = Modifier.padding(padding),
            content = content,
        )
    }
}
