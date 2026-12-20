/*
[INPUT]: 依赖 Compose animation（EnterTransition、ExitTransition、fadeIn、fadeOut、slideInVertically、slideOutVertically）、runtime（Composable、remember）、LocalDensity、uni.IntOffset 与 ui.theme.Motion（Enter/Exit 预设与 shortSpring/microSpring）
[OUTPUT]: 导出 internal data class FolderVisibilityTransition 与 rememberFolderVisibilityTransition 组合函数
[POS]: ui/folder 的目录页显隐过渡层。FolderScreen 计算一次显隐动画并在顶栏筛选面板、多选底栏共享，保持进 Enter / 出 Exit 淡入淡出与位移。不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import com.liyifan.oneframe.ui.theme.Motion

@Composable
internal fun rememberFolderVisibilityTransition(): FolderVisibilityTransition {
    val density = LocalDensity.current
    val enterOffsetPx = with(density) { Motion.Enter.offsetY.roundToPx() }
    val exitOffsetPx = with(density) { Motion.Exit.offsetY.roundToPx() }
    val enter = fadeIn(animationSpec = Motion.Enter.spec) +
        slideInVertically(
            animationSpec = Motion.shortSpring<IntOffset>(),
            initialOffsetY = { enterOffsetPx },
        )
    val exit = fadeOut(animationSpec = Motion.Exit.spec) +
        slideOutVertically(
            animationSpec = Motion.microSpring<IntOffset>(),
            targetOffsetY = { exitOffsetPx },
        )
    return remember(enter, exit) { FolderVisibilityTransition(enter = enter, exit = exit) }
}
