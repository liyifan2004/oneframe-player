/*
[INPUT]: 依赖 JUnit 4；依赖 android.view.HapticFeedbackConstants、Compose HapticFeedback/HapticFeedbackType 与主源码 ui.components（AppHaptics、HapticTier）
[OUTPUT]: 导出 AppHapticsTest（四档语义触觉到 HapticFeedbackConstants 的映射与 API 26–29 回退、legacy light/confirm/warning 委托新档位与 enabled=false 过滤、legacy perform 透传，5 个用例）
[POS]: ui/components 触觉语义封装的纯 JVM 单元测试。验证四档触觉常量映射、低版本回退与旧方法兼容行为。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import org.junit.Assert.assertEquals
import org.junit.Test

class AppHapticsTest {
    private class Recording : HapticFeedback {
        val types = mutableListOf<HapticFeedbackType>()
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            types += hapticFeedbackType
        }
    }

    @Test
    fun four_tiers_map_to_haptic_constants_on_api_30_plus() {
        assertEquals(
            HapticFeedbackConstants.CLOCK_TICK,
            AppHaptics.hapticConstantFor(HapticTier.TAP, Build.VERSION_CODES.R),
        )
        assertEquals(
            HapticFeedbackConstants.CONTEXT_CLICK,
            AppHaptics.hapticConstantFor(HapticTier.SELECT, Build.VERSION_CODES.R),
        )
        assertEquals(
            HapticFeedbackConstants.CONFIRM,
            AppHaptics.hapticConstantFor(HapticTier.PRIMARY, Build.VERSION_CODES.R),
        )
        assertEquals(
            HapticFeedbackConstants.REJECT,
            AppHaptics.hapticConstantFor(HapticTier.DESTRUCTIVE, Build.VERSION_CODES.R),
        )
    }

    @Test
    fun confirm_and_reject_fall_back_to_long_press_below_api_30() {
        listOf(Build.VERSION_CODES.O, Build.VERSION_CODES.P, Build.VERSION_CODES.Q).forEach { apiLevel ->
            assertEquals(
                "API $apiLevel primary 回退 LONG_PRESS",
                HapticFeedbackConstants.LONG_PRESS,
                AppHaptics.hapticConstantFor(HapticTier.PRIMARY, apiLevel),
            )
            assertEquals(
                "API $apiLevel destructive 回退 LONG_PRESS",
                HapticFeedbackConstants.LONG_PRESS,
                AppHaptics.hapticConstantFor(HapticTier.DESTRUCTIVE, apiLevel),
            )
            assertEquals(
                HapticFeedbackConstants.CLOCK_TICK,
                AppHaptics.hapticConstantFor(HapticTier.TAP, apiLevel),
            )
            assertEquals(
                HapticFeedbackConstants.CONTEXT_CLICK,
                AppHaptics.hapticConstantFor(HapticTier.SELECT, apiLevel),
            )
        }
    }

    @Test
    fun legacy_helpers_delegate_to_new_tiers() {
        val haptic = Recording()
        @Suppress("DEPRECATION")
        AppHaptics.light(haptic)
        @Suppress("DEPRECATION")
        AppHaptics.confirm(haptic)
        @Suppress("DEPRECATION")
        AppHaptics.warning(haptic)
        assertEquals(
            listOf(
                HapticFeedbackType.TextHandleMove,
                HapticFeedbackType.Confirm,
                HapticFeedbackType.Reject,
            ),
            haptic.types,
        )
    }

    @Test
    fun disabled_haptics_are_dropped() {
        val haptic = Recording()
        @Suppress("DEPRECATION")
        AppHaptics.light(haptic, enabled = false)
        @Suppress("DEPRECATION")
        AppHaptics.confirm(haptic, enabled = false)
        @Suppress("DEPRECATION")
        AppHaptics.warning(haptic, enabled = false)
        assertEquals(emptyList<HapticFeedbackType>(), haptic.types)
    }

    @Test
    fun legacy_perform_passes_through_type_when_enabled() {
        val haptic = Recording()
        @Suppress("DEPRECATION")
        AppHaptics.perform(haptic, enabled = true, type = HapticFeedbackType.LongPress)
        @Suppress("DEPRECATION")
        AppHaptics.perform(haptic, enabled = false, type = HapticFeedbackType.TextHandleMove)
        assertEquals(listOf(HapticFeedbackType.LongPress), haptic.types)
    }
}
