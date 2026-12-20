/*
[INPUT]: 依赖 Compose Material3/布局/语义、ui.theme（MediaOverlayTokens、AppIconSize、AppPlayerLayout、AppComponentTokens、Spacing、appColors、tabular、seekIconScaleX、MotionDuration）
[OUTPUT]: 导出 PlayerHud、PlayerHudPill 与 internal formatBrightnessPercent
[POS]: ui/player 的 HUD 与浮层提示组件。PlayerHudPill 使用 scrimStrong 底与 OverlayTextPrimary 文本，进度胶囊使用 HudProgressTrack/HudProgressFill，按 mirrorInRtl 与 RTL 布局镜像快进/快退图标并声明 mergeDescendants polite liveRegion；formatBrightnessPercent 将 0..1 亮度换算为整数百分比文本。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppPlayerLayout
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appColors
import com.liyifan.oneframe.ui.theme.tabular
import kotlin.math.roundToInt

data class PlayerHud(
    val icon: ImageVector,
    val text: String,
    val levelFraction: Float? = null,
    val mirrorInRtl: Boolean = false,
)

internal fun formatBrightnessPercent(value: Float): String = "${(value.coerceIn(0f, 1f) * 100f).roundToInt()}%"

@Composable
fun PlayerHudPill(
    hud: PlayerHud,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MediaOverlayTokens.scrimStrong,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.s16, vertical = Spacing.s12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            Icon(
                imageVector = hud.icon,
                contentDescription = null,
                tint = if (appColors.isLight) MediaOverlayTokens.OverlayTextPrimary else appColors.accent,
                modifier = Modifier
                    .size(AppIconSize.s20)
                    .graphicsLayer {
                        scaleX = if (hud.mirrorInRtl) seekIconScaleX(isRtl) else 1f
                    },
            )
            Spacer(Modifier.width(Spacing.s12))
            hud.levelFraction?.let { fraction ->
                Box(
                    modifier = Modifier
                        .width(AppPlayerLayout.hudProgressWidth)
                        .height(AppComponentTokens.ProgressHeight)
                        .clip(CircleShape)
                        .background(MediaOverlayTokens.HudProgressTrack),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction.coerceIn(0f, 1f))
                            .height(AppComponentTokens.ProgressHeight)
                            .clip(CircleShape)
                            .background(MediaOverlayTokens.HudProgressFill),
                    )
                }
                Spacer(Modifier.width(Spacing.s12))
            }
            Text(
                text = hud.text,
                style = MaterialTheme.typography.labelLarge.tabular(),
                color = MediaOverlayTokens.OverlayTextPrimary,
            )
        }
    }
}
