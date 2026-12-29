/*
[INPUT]: 依赖 JUnit 4；依赖 android.content.pm.ActivityInfo 的 SCREEN_ORIENTATION_* 常量；依赖 ui.player（PlayerDeviceOrientation、PlayerRotationSettings、PlayerExitRotationInput、deviceOrientationFromAngle、restoreOrientationResolvesToLandscape、shouldRotateBackBeforeExit）
[OUTPUT]: 导出 PlayerExitRotationPolicyTest（角度映射、还原方向横竖屏判定与退出回转决策矩阵，6 个用例）
[POS]: test/ui/player 的横屏退出回转纯规则单测。锁定物理朝向角度区间、还原方向分辨率（锁定横竖屏与自动旋转/用户旋转回退）以及「横屏播放页退出前是否需要先回转竖屏」决策表。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.content.pm.ActivityInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerExitRotationPolicyTest {
    private val defaultExitInput = PlayerExitRotationInput(
        isWindowLandscape = true,
        deviceOrientation = PlayerDeviceOrientation.PORTRAIT,
        restoreOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
        rotationSettings = PlayerRotationSettings(
            autoRotateEnabled = true,
            userRotationLandscape = false,
        ),
        canApplyOrientationRestore = true,
    )

    @Test
    fun angle_mapping_treats_landscape_quadrants_and_unknown_invalid_values() {
        assertEquals(PlayerDeviceOrientation.PORTRAIT, deviceOrientationFromAngle(0))
        assertEquals(PlayerDeviceOrientation.PORTRAIT, deviceOrientationFromAngle(44))
        assertEquals(PlayerDeviceOrientation.LANDSCAPE, deviceOrientationFromAngle(45))
        assertEquals(PlayerDeviceOrientation.LANDSCAPE, deviceOrientationFromAngle(90))
        assertEquals(PlayerDeviceOrientation.LANDSCAPE, deviceOrientationFromAngle(134))
        assertEquals(PlayerDeviceOrientation.PORTRAIT, deviceOrientationFromAngle(135))
        assertEquals(PlayerDeviceOrientation.PORTRAIT, deviceOrientationFromAngle(180))
        assertEquals(PlayerDeviceOrientation.PORTRAIT, deviceOrientationFromAngle(224))
        assertEquals(PlayerDeviceOrientation.LANDSCAPE, deviceOrientationFromAngle(225))
        assertEquals(PlayerDeviceOrientation.LANDSCAPE, deviceOrientationFromAngle(270))
        assertEquals(PlayerDeviceOrientation.LANDSCAPE, deviceOrientationFromAngle(314))
        assertEquals(PlayerDeviceOrientation.PORTRAIT, deviceOrientationFromAngle(315))
        assertEquals(PlayerDeviceOrientation.PORTRAIT, deviceOrientationFromAngle(359))
        assertEquals(PlayerDeviceOrientation.UNKNOWN, deviceOrientationFromAngle(-1))
        assertEquals(PlayerDeviceOrientation.UNKNOWN, deviceOrientationFromAngle(360))
    }

    @Test
    fun locked_landscape_and_portrait_restore_orientations_override_sensor_settings() {
        assertTrue(
            restoreOrientationResolvesToLandscape(
                restoreOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
                autoRotateEnabled = true,
                deviceOrientation = PlayerDeviceOrientation.PORTRAIT,
                userRotationLandscape = false,
            ),
        )
        assertTrue(
            restoreOrientationResolvesToLandscape(
                restoreOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,
                autoRotateEnabled = false,
                deviceOrientation = PlayerDeviceOrientation.PORTRAIT,
                userRotationLandscape = false,
            ),
        )
        assertFalse(
            restoreOrientationResolvesToLandscape(
                restoreOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
                autoRotateEnabled = true,
                deviceOrientation = PlayerDeviceOrientation.LANDSCAPE,
                userRotationLandscape = true,
            ),
        )
        assertFalse(
            restoreOrientationResolvesToLandscape(
                restoreOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
                autoRotateEnabled = false,
                deviceOrientation = PlayerDeviceOrientation.LANDSCAPE,
                userRotationLandscape = true,
            ),
        )
    }

    @Test
    fun automatic_restore_follows_physical_orientation_when_auto_rotate_enabled() {
        assertTrue(
            restoreOrientationResolvesToLandscape(
                restoreOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
                autoRotateEnabled = true,
                deviceOrientation = PlayerDeviceOrientation.LANDSCAPE,
                userRotationLandscape = false,
            ),
        )
        assertFalse(
            restoreOrientationResolvesToLandscape(
                restoreOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
                autoRotateEnabled = true,
                deviceOrientation = PlayerDeviceOrientation.PORTRAIT,
                userRotationLandscape = true,
            ),
        )
        assertFalse(
            restoreOrientationResolvesToLandscape(
                restoreOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
                autoRotateEnabled = true,
                deviceOrientation = PlayerDeviceOrientation.UNKNOWN,
                userRotationLandscape = true,
            ),
        )
    }

    @Test
    fun automatic_restore_follows_user_rotation_lock_when_auto_rotate_disabled() {
        assertTrue(
            restoreOrientationResolvesToLandscape(
                restoreOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
                autoRotateEnabled = false,
                deviceOrientation = PlayerDeviceOrientation.PORTRAIT,
                userRotationLandscape = true,
            ),
        )
        assertFalse(
            restoreOrientationResolvesToLandscape(
                restoreOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
                autoRotateEnabled = false,
                deviceOrientation = PlayerDeviceOrientation.LANDSCAPE,
                userRotationLandscape = false,
            ),
        )
    }

    @Test
    fun rotate_back_is_required_only_for_landscape_window_resolving_to_portrait() {
        assertTrue(shouldRotateBackBeforeExit(defaultExitInput))
    }

    @Test
    fun rotate_back_is_skipped_when_window_portrait_or_restore_stays_landscape_or_no_control() {
        assertFalse(shouldRotateBackBeforeExit(defaultExitInput.copy(isWindowLandscape = false)))
        assertFalse(
            shouldRotateBackBeforeExit(
                defaultExitInput.copy(deviceOrientation = PlayerDeviceOrientation.LANDSCAPE),
            ),
        )
        assertFalse(
            shouldRotateBackBeforeExit(
                defaultExitInput.copy(restoreOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE),
            ),
        )
        assertFalse(
            shouldRotateBackBeforeExit(defaultExitInput.copy(canApplyOrientationRestore = false)),
        )
        assertFalse(shouldRotateBackBeforeExit(defaultExitInput.copy(restoreOrientation = null)))
        assertTrue(
            shouldRotateBackBeforeExit(
                defaultExitInput.copy(
                    deviceOrientation = PlayerDeviceOrientation.LANDSCAPE,
                    rotationSettings = PlayerRotationSettings(
                        autoRotateEnabled = false,
                        userRotationLandscape = false,
                    ),
                ),
            ),
        )
        assertTrue(PLAYER_EXIT_ROTATION_FALLBACK_MS >= 600L)
    }
}
