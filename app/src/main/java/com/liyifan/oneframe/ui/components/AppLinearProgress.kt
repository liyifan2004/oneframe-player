/*
[INPUT]: 依赖 Compose foundation（Canvas、background、layout.fillMaxWidth/height）、animation.core.animateFloatAsState、runtime（Composable、getValue）、ui（Modifier、draw.clip、geometry.CornerRadius/Offset/Size、semantics.ProgressBarRangeInfo/contentDescription/progressBarRangeInfo/semantics、unit.Dp、unit.IntSize? 无）、ui.theme（AppComponentTokens、AppRadii、AppTextStyles? 无、Motion、appDesignPalette）
[OUTPUT]: 导出新设计 AppLinearProgress(fraction, modifier, bufferedFraction, contentDescription, height) 线性进度条（高 4dp radiusPill、轨道 surfaceSunken、缓冲 borderControl、已播 accent、Motion.micro 平滑、progressBarRangeInfo 语义）与 internal 纯规则 resolveLinearProgressFractions
[POS]: ui/components 的新设计线性进度条唯一实现。与 MediaBadges.kt 旧 AppLinearProgress(progress, ...) 以 fraction 参数名区分重载，保证旧调用编译不变且新组件完全使用 appDesignPalette 语义 token；供下载进度、设置与 W1–W4 进度展示复用，不提供轨道/填充覆写入口以满足下载进度不得改色约束。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.appDesignPalette

internal fun resolveLinearProgressFractions(
    progress: Float,
    buffered: Float,
): Pair<Float, Float> {
    val clampedProgress = progress.coerceIn(0f, 1f)
    val clampedBuffered = buffered.coerceIn(clampedProgress, 1f)
    return clampedProgress to clampedBuffered
}

@Composable
fun AppLinearProgress(
    fraction: Float,
    modifier: Modifier = Modifier,
    bufferedFraction: Float = 0f,
    contentDescription: String? = null,
    height: Dp = AppComponentTokens.ProgressHeight,
) {
    val palette = appDesignPalette
    val (clampedFraction, clampedBuffered) = resolveLinearProgressFractions(fraction, bufferedFraction)
    val animatedFraction by animateFloatAsState(
        targetValue = clampedFraction,
        animationSpec = Motion.micro,
        label = "appLinearProgressFraction",
    )
    val animatedBuffered by animateFloatAsState(
        targetValue = clampedBuffered,
        animationSpec = Motion.micro,
        label = "appLinearProgressBuffered",
    )
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(AppRadii.pill)
            .background(palette.surfaceSunken, AppRadii.pill)
            .semantics {
                if (contentDescription != null) {
                    this.contentDescription = contentDescription
                }
                progressBarRangeInfo = ProgressBarRangeInfo(clampedFraction, 0f..1f)
            },
    ) {
        val corner = CornerRadius(size.height / 2f, size.height / 2f)
        if (animatedBuffered > 0f) {
            drawRoundRect(
                color = palette.borderControl,
                topLeft = Offset.Zero,
                size = Size(size.width * animatedBuffered, size.height),
                cornerRadius = corner,
            )
        }
        if (animatedFraction > 0f) {
            drawRoundRect(
                color = palette.accent,
                topLeft = Offset.Zero,
                size = Size(size.width * animatedFraction, size.height),
                cornerRadius = corner,
            )
        }
    }
}
