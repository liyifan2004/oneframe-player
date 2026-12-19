/*
[INPUT]: 依赖 Compose 动画 AnimatedVisibility/fadeIn/fadeOut、runtime 状态、semantics（clearAndSetSemantics、contentDescription、polite liveRegion）、ui.res.stringResource 与 R.string.components_loading、ui.unit.Dp、kotlinx.coroutines.delay；依赖同包 AppSpinner/AppSpinnerDefaults 与 ui.theme（MotionDuration、Motion、appDesignPalette）
[OUTPUT]: 导出 DelayedLoadingIndicator 可组合函数（延迟 MotionDuration.Comfortable（180ms）后经 Motion.short 淡入、经 Motion.micro 淡出显示 20dp/2dp 的 AppSpinner，保留「加载中」语义与单次 polite liveRegion）
[POS]: ui/components 的加载态统一组件。首页、目录、导入与播放器路由的加载分支调用它；本地数据在 180ms 内返回时不显示转圈，避免转圈闪现；指示器节点经 clearAndSetSemantics 清空 CircularProgressIndicator 自带进度语义后只保留「加载中」描述与 polite liveRegion，避免重复播报。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.MotionDuration
import com.liyifan.oneframe.ui.theme.appDesignPalette
import kotlinx.coroutines.delay

@Composable
fun DelayedLoadingIndicator(
    modifier: Modifier = Modifier,
    delayMillis: Long = MotionDuration.Comfortable.toLong(),
    size: Dp = AppSpinnerDefaults.LargeSize,
) {
    val palette = appDesignPalette
    var visible by remember { mutableStateOf(false) }
    val loadingDescription = stringResource(R.string.components_loading)
    LaunchedEffect(Unit) {
        delay(delayMillis)
        visible = true
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = Motion.short),
        exit = fadeOut(animationSpec = Motion.micro),
        modifier = modifier,
    ) {
        AppSpinner(
            size = size,
            strokeWidth = AppSpinnerDefaults.LargeStroke,
            color = palette.accent,
            modifier = Modifier.clearAndSetSemantics {
                contentDescription = loadingDescription
                liveRegion = LiveRegionMode.Polite
            },
        )
    }
}
