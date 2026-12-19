/*
[INPUT]: 依赖 androidx.compose.foundation.gestures.awaitEachGesture/awaitFirstDown/waitForUpOrCancellation、androidx.compose.ui.Modifier、androidx.compose.ui.composed、androidx.compose.ui.input.pointer.pointerInput 与同包 LocalAppHaptics、HapticTier
[OUTPUT]: 导出 Modifier.appHaptic(tier: HapticTier) 触觉轻量注入修饰符
[POS]: ui/components 的触觉注入修饰符。按下时读取 LocalAppHaptics 并按给定语义档位触发一次触觉且不消费指针事件，供后续组件在不替代 clickable 的前提下附加触觉；本阶段仅提供封装，不向既有组件注入。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput

/** 按下时触发指定档位的触觉反馈；不消费事件，与 clickable 等手势并存。 */
fun Modifier.appHaptic(tier: HapticTier): Modifier = composed {
    val haptics = LocalAppHaptics.current
    pointerInput(haptics, tier) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            haptics.perform(tier)
            waitForUpOrCancellation()
        }
    }
}
