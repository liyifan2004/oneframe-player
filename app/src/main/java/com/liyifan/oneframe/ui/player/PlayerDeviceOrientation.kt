/*
[INPUT]: 依赖 android.content.Context、android.provider.Settings（ACCELEROMETER_ROTATION/USER_ROTATION）、android.view.OrientationEventListener、android.view.Surface 的 ROTATION_* 常量、Compose runtime（Composable、DisposableEffect、getValue、mutableStateOf、remember、setValue 与 LocalContext）与同包 PlayerExitRotationPolicy（PlayerDeviceOrientation、PlayerRotationSettings、deviceOrientationFromAngle）
[OUTPUT]: 导出 internal readPlayerRotationSettings 与 rememberPlayerDeviceOrientation
[POS]: ui/player 的物理朝向与旋转设置读取层。rememberPlayerDeviceOrientation 在播放页组合期间启用 OrientationEventListener 跟踪设备物理朝向；readPlayerRotationSettings 在退出决策时同步读取系统自动旋转与用户旋转锁定。供 PlayerScreen 退出回转判定使用，不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.content.Context
import android.provider.Settings
import android.view.OrientationEventListener
import android.view.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

internal fun readPlayerRotationSettings(context: Context): PlayerRotationSettings {
    val resolver = context.applicationContext.contentResolver
    val autoRotateEnabled = Settings.System.getInt(
        resolver,
        Settings.System.ACCELEROMETER_ROTATION,
        1,
    ) != 0
    val userRotation = Settings.System.getInt(
        resolver,
        Settings.System.USER_ROTATION,
        Surface.ROTATION_0,
    )
    return PlayerRotationSettings(
        autoRotateEnabled = autoRotateEnabled,
        userRotationLandscape = userRotation == Surface.ROTATION_90 || userRotation == Surface.ROTATION_270,
    )
}

@Composable
internal fun rememberPlayerDeviceOrientation(): PlayerDeviceOrientation {
    val context = LocalContext.current
    var orientation by remember { mutableStateOf(PlayerDeviceOrientation.UNKNOWN) }
    DisposableEffect(context) {
        val listener = object : OrientationEventListener(context.applicationContext) {
            override fun onOrientationChanged(angle: Int) {
                orientation = deviceOrientationFromAngle(angle)
            }
        }
        val canDetect = listener.canDetectOrientation()
        if (canDetect) listener.enable()
        onDispose {
            if (canDetect) listener.disable()
        }
    }
    return orientation
}
