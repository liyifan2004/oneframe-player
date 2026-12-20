/*
[INPUT]: 依赖 android.os.Build、android.view.HapticFeedbackConstants、android.view.View、androidx.compose.runtime（Composable、remember、staticCompositionLocalOf）、androidx.compose.ui.hapticfeedback（HapticFeedback、HapticFeedbackType）与 androidx.compose.ui.platform.LocalView
[OUTPUT]: 导出 HapticTier（TAP/SELECT/PRIMARY/DESTRUCTIVE）、AppHapticsController 函数式接口、LocalHapticsEnabled、LocalAppHaptics、rememberAppHaptics(enabled = LocalHapticsEnabled.current) 与 AppHaptics（四档语义触觉映射 CLOCK_TICK / CONTEXT_CLICK / CONFIRM / REJECT，API 26–29 对 CONFIRM/REJECT 回退 LONG_PRESS，经 View.performHapticFeedback 不带 FLAG_IGNORE_VIEW_SETTING 遵循系统触觉设置；legacy perform/light/confirm/warning 保留并委托新档位）
[POS]: ui/components 的触觉反馈语义封装。新档位统一经 View.performHapticFeedback 直接发 CLOCK_TICK/CONTEXT_CLICK/CONFIRM/REJECT 常量并遵循系统触觉设置；LocalHapticsEnabled 由根部提供应用触觉开关，LocalAppHaptics 提供绑定当前 View 的执行器并由 OneFrameTheme 注入；legacy 方法保留给播放器现有调用在 W1–W4 迁移。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalView

/** 四档语义触觉：普通点击、选择切换、主操作、破坏操作。 */
enum class HapticTier {
    TAP,
    SELECT,
    PRIMARY,
    DESTRUCTIVE,
}

/** 触觉执行器：供 LocalAppHaptics 注入与 Modifier.appHaptic 调用。 */
fun interface AppHapticsController {
    fun perform(tier: HapticTier)
}

/** 应用触觉开关（应用设置与系统触觉共同门控），默认开启。 */
val LocalHapticsEnabled = staticCompositionLocalOf { true }

/** 当前组合的触觉执行器，默认空实现。 */
val LocalAppHaptics = staticCompositionLocalOf { AppHapticsController { } }

/** 绑定当前 View 与触觉开关的触觉执行器，由主题根部提供；默认读取 LocalHapticsEnabled。 */
@Composable
fun rememberAppHaptics(enabled: Boolean = LocalHapticsEnabled.current): AppHapticsController {
    val view = LocalView.current
    return remember(view, enabled) {
        AppHapticsController { tier ->
            if (enabled) AppHaptics.perform(view, tier)
        }
    }
}

object AppHaptics {
    /** 档位到系统 HapticFeedbackConstants 的映射；CONFIRM/REJECT 在 API 26–29 回退 LONG_PRESS。 */
    fun hapticConstantFor(tier: HapticTier, apiLevel: Int = Build.VERSION.SDK_INT): Int = when (tier) {
        HapticTier.TAP -> HapticFeedbackConstants.CLOCK_TICK
        HapticTier.SELECT -> HapticFeedbackConstants.CONTEXT_CLICK
        HapticTier.PRIMARY -> if (apiLevel >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        HapticTier.DESTRUCTIVE -> if (apiLevel >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.REJECT
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
    }

    /** 经 View 发出触觉：默认 flags 不忽略系统触觉设置。 */
    fun perform(view: View, tier: HapticTier) {
        view.performHapticFeedback(hapticConstantFor(tier))
    }

    /** legacy，W1–W4 迁移后删除：低层透传任意 HapticFeedbackType。 */
    @Deprecated("legacy，W1–W4 迁移后删除")
    fun perform(
        haptic: HapticFeedback,
        enabled: Boolean,
        type: HapticFeedbackType,
    ) {
        if (enabled) haptic.performHapticFeedback(type)
    }

    /** legacy，W1–W4 迁移后删除：委托 tap 档位。 */
    @Deprecated("legacy，W1–W4 迁移后删除")
    fun light(haptic: HapticFeedback, enabled: Boolean = true) = performLegacyTier(haptic, enabled, HapticTier.TAP)

    /** legacy，W1–W4 迁移后删除：委托 primary 档位。 */
    @Deprecated("legacy，W1–W4 迁移后删除")
    fun confirm(haptic: HapticFeedback, enabled: Boolean = true) = performLegacyTier(haptic, enabled, HapticTier.PRIMARY)

    /** legacy，W1–W4 迁移后删除：委托 destructive 档位。 */
    @Deprecated("legacy，W1–W4 迁移后删除")
    fun warning(haptic: HapticFeedback, enabled: Boolean = true) = performLegacyTier(haptic, enabled, HapticTier.DESTRUCTIVE)

    private fun performLegacyTier(
        haptic: HapticFeedback,
        enabled: Boolean,
        tier: HapticTier,
    ) {
        if (enabled) haptic.performHapticFeedback(legacyTypeFor(tier))
    }

    private fun legacyTypeFor(tier: HapticTier): HapticFeedbackType = when (tier) {
        HapticTier.TAP -> HapticFeedbackType.TextHandleMove
        HapticTier.SELECT -> HapticFeedbackType.ContextClick
        HapticTier.PRIMARY -> HapticFeedbackType.Confirm
        HapticTier.DESTRUCTIVE -> HapticFeedbackType.Reject
    }
}
