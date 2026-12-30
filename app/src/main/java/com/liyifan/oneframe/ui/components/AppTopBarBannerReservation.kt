/*
[INPUT]: 依赖 Compose foundation 布局（Box、fillMaxWidth、height）、animation.core.animateDpAsState、runtime（Composable、getValue、mutableIntStateOf、mutableStateOf、remember、setValue）、ui（Modifier、layout.onGloballyPositioned、platform.LocalDensity、unit.Dp）、ui.theme（AppSpacing、Motion）与 kotlin.math.roundToInt
[OUTPUT]: 导出 AppTopBarBannerReservation（bannerBottomPx 快照状态、publishBottom、clear）与 AppTopBarBannerReservationSpacer 顶栏末端占位组合函数
[POS]: ui/components 的顶栏横幅占位协调器。全局更新横幅由独立浮层绘制在顶栏内容末端下方，宿主把横幅卡片布局底边（root 像素）发布到 AppTopBarBannerReservation；当前页面顶栏末端经 AppTopBarBannerReservationSpacer 读取并撑出与横幅卡片加间距等高的占位，使下方页面内容被顶栏推下而不与横幅卡片重叠。锚点只读自身 root 顶部坐标，不依赖顶栏高度公式。不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.Motion
import kotlin.math.roundToInt

/**
 * 全局更新横幅占位状态：横幅宿主发布当前卡片布局底边的 root 坐标（像素），
 * 无横幅或横幅退出组合后清空。顶栏占位只在该值非空时撑高页面。
 */
object AppTopBarBannerReservation {
    var bannerBottomPx: Int? by mutableStateOf(null)
        private set

    fun publishBottom(bottomPx: Int) {
        if (bannerBottomPx != bottomPx) {
            bannerBottomPx = bottomPx
        }
    }

    fun clear() {
        if (bannerBottomPx != null) {
            bannerBottomPx = null
        }
    }
}

/**
 * 顶栏末端占位：读取横幅卡片底边并与其锚点比较，撑出横幅底边到顶栏末端再加 8dp 间距的高度；
 * 高度经 Motion.medium 过渡，横幅消失后平滑收回到 0。
 */
@Composable
fun AppTopBarBannerReservationSpacer(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    if (!enabled) return
    val bannerBottomPx = AppTopBarBannerReservation.bannerBottomPx
    val density = LocalDensity.current
    var anchorTopPx by remember { mutableIntStateOf(0) }
    val bottomGapPx = with(density) { AppSpacing.inlineGap.roundToPx() }
    val requiredPx = if (bannerBottomPx != null && anchorTopPx > 0) {
        (bannerBottomPx - anchorTopPx + bottomGapPx).coerceAtLeast(0)
    } else {
        0
    }
    val targetHeight: Dp = with(density) { requiredPx.toDp() }
    val height by animateDpAsState(
        targetValue = targetHeight,
        animationSpec = Motion.mediumSpring<Dp>(),
        label = "app-top-bar-banner-reservation",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .onGloballyPositioned { coordinates ->
                val topPx = coordinates.positionInRoot().y.roundToInt()
                if (topPx != anchorTopPx) {
                    anchorTopPx = topPx
                }
            },
    )
}
