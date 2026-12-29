/*
[INPUT]: 依赖 android.content.pm.ActivityInfo 的 SCREEN_ORIENTATION_* 常量
[OUTPUT]: 导出 internal PlayerDeviceOrientation、PlayerRotationSettings、PlayerExitRotationInput、PlayerOrientationRestore、PLAYER_EXIT_ROTATION_FALLBACK_MS、deviceOrientationFromAngle、restoreOrientationResolvesToLandscape 与 shouldRotateBackBeforeExit
[POS]: ui/player 的横屏退出回转纯规则层。依据当前窗口朝向、设备物理朝向、还原后方向与系统自动旋转/用户旋转设置，判断从播放页返回媒体库前是否需要先恢复方向并等待竖屏；供 PlayerScreen 退出流程与 JVM 单测共用，无 Compose/Android 运行时依赖。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.content.pm.ActivityInfo

internal enum class PlayerDeviceOrientation {
    PORTRAIT,
    LANDSCAPE,
    UNKNOWN,
}

internal data class PlayerRotationSettings(
    val autoRotateEnabled: Boolean,
    val userRotationLandscape: Boolean,
)

/** 播放页方向还原目标：disposeTarget 在离开组合时写入，exitTarget 非空时表示横屏退出回转进行中。 */
internal data class PlayerOrientationRestore(
    val disposeTarget: Int? = null,
    val exitTarget: Int? = null,
)

internal data class PlayerExitRotationInput(
    val isWindowLandscape: Boolean,
    val deviceOrientation: PlayerDeviceOrientation,
    val restoreOrientation: Int?,
    val rotationSettings: PlayerRotationSettings,
    val canApplyOrientationRestore: Boolean,
)

/** 退出回转等待上限：超过该时长仍未见旋转过渡落定则直接退出，避免无传感器设备永久滞留。 */
internal const val PLAYER_EXIT_ROTATION_FALLBACK_MS: Long = 1_500L

private const val LANDSCAPE_START_DEGREES: Int = 45
private const val LANDSCAPE_END_DEGREES: Int = 135
private const val LANDSCAPE_REVERSE_START_DEGREES: Int = 225
private const val LANDSCAPE_REVERSE_END_DEGREES: Int = 315
private const val FULL_CIRCLE_DEGREES: Int = 360

/** OrientationEventListener 角度（0–359，-1 为未知）映射为物理朝向：45–135 与 225–315 视为横向。 */
internal fun deviceOrientationFromAngle(angleDegrees: Int): PlayerDeviceOrientation = when (angleDegrees) {
    in LANDSCAPE_START_DEGREES until LANDSCAPE_END_DEGREES,
    in LANDSCAPE_REVERSE_START_DEGREES until LANDSCAPE_REVERSE_END_DEGREES,
    -> PlayerDeviceOrientation.LANDSCAPE

    in 0 until FULL_CIRCLE_DEGREES -> PlayerDeviceOrientation.PORTRAIT
    else -> PlayerDeviceOrientation.UNKNOWN
}

/** 还原方向写入后窗口最终是否仍为横屏：锁定方向按常量判断，自由方向按自动旋转与设备/用户旋转判断。 */
internal fun restoreOrientationResolvesToLandscape(
    restoreOrientation: Int,
    autoRotateEnabled: Boolean,
    deviceOrientation: PlayerDeviceOrientation,
    userRotationLandscape: Boolean,
): Boolean = when (restoreOrientation) {
    ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,
    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
    ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE,
    ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE,
    -> true

    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
    ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
    ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT,
    -> false

    else -> if (autoRotateEnabled) {
        deviceOrientation == PlayerDeviceOrientation.LANDSCAPE
    } else {
        userRotationLandscape
    }
}

/** 横屏播放页退出前是否必须先恢复方向并等待竖屏：窗口横屏且还原方向最终为竖屏时需要回转。 */
internal fun shouldRotateBackBeforeExit(input: PlayerExitRotationInput): Boolean {
    val restoreOrientation = input.restoreOrientation
    if (!input.canApplyOrientationRestore || restoreOrientation == null || !input.isWindowLandscape) return false
    return !restoreOrientationResolvesToLandscape(
        restoreOrientation = restoreOrientation,
        autoRotateEnabled = input.rotationSettings.autoRotateEnabled,
        deviceOrientation = input.deviceOrientation,
        userRotationLandscape = input.rotationSettings.userRotationLandscape,
    )
}
