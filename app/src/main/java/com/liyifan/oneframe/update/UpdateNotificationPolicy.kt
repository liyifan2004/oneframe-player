/*
[INPUT]: 依赖 android.Manifest、android.app.NotificationManager、android.content.Context、android.content.pm.PackageManager、android.os.Build、androidx.core.content.ContextCompat、kotlin.math.roundToInt 与同包 UpdateNotificationKind/UpdateNotificationAction/UpdateNotificationSpec 与 UPDATE_NOTIFICATION_PERMISSION_MIN_SDK/UPDATE_NOTIFICATION_CHANNEL_ID 常量、UpdateUiState、UpdateErrorKind
[OUTPUT]: 导出纯规则 updateNotificationProgressPercent、downloadingNotificationSpec、shouldReportForegroundProgress（首次必报，之后 ≥1% 或 ≥1s）、isDownloadFailureNotificationErrorKind、shouldShowDownloadFailureNotification、shouldPostUpdateNotification 与 canPostUpdateNotification
[POS]: update 包的通知映射与前台进度节流纯规则。UpdateNotification 的 resolveUpdateNotification、UpdateNotificationController 与 UpdateDownloadWorker 共用这些规则；不依赖 Compose 或界面，可直接纯 JVM 测试。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.update

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt

private const val PERCENT_SCALE_FLOAT = 100f
private const val PERCENT_MAX = 100

/** 将 0..1 下载进度映射为 0..100 整数百分比；空值、NaN 与无穷返回 null（未知总长）。 */
internal fun updateNotificationProgressPercent(progress: Float?): Int? {
    if (progress == null || !progress.isFinite()) return null
    return (progress.coerceIn(0f, 1f) * PERCENT_SCALE_FLOAT).roundToInt().coerceIn(0, PERCENT_MAX)
}

/** 构造前台下载通知规格：沿用 DOWNLOADING 样式与取消动作，未知总长为 indeterminate。 */
internal fun downloadingNotificationSpec(
    versionName: String,
    progress: Float?,
): UpdateNotificationSpec {
    val percent = updateNotificationProgressPercent(progress)
    return UpdateNotificationSpec(
        kind = UpdateNotificationKind.DOWNLOADING,
        versionName = versionName,
        progressPercent = percent,
        indeterminate = percent == null,
        needsInstallPermission = false,
        ongoing = true,
        action = UpdateNotificationAction.CANCEL_DOWNLOAD,
    )
}

private const val FOREGROUND_PROGRESS_MIN_PERCENT = 1
private const val FOREGROUND_PROGRESS_MIN_INTERVAL_MS = 1_000L

/** 前台进度通知节流：首次必报，之后进度百分比变化至少 1 个百分点或距上次更新至少 1 秒才刷新。 */
internal fun shouldReportForegroundProgress(
    percent: Int?,
    lastPercent: Int?,
    elapsedSinceLastReportMs: Long,
    hasReported: Boolean,
): Boolean {
    if (!hasReported) return true
    val percentChanged = percent != null &&
        lastPercent != null &&
        kotlin.math.abs(percent - lastPercent) >= FOREGROUND_PROGRESS_MIN_PERCENT
    return percentChanged || elapsedSinceLastReportMs >= FOREGROUND_PROGRESS_MIN_INTERVAL_MS
}

private val DOWNLOAD_FAILURE_NOTIFICATION_ERROR_KINDS = setOf(
    UpdateErrorKind.DOWNLOAD_FAILED,
    UpdateErrorKind.DOWNLOAD_TIMEOUT,
    UpdateErrorKind.NETWORK_UNAVAILABLE,
    UpdateErrorKind.DOWNLOAD_URL_INSECURE,
    UpdateErrorKind.DOWNLOAD_REDIRECT_INSECURE,
    UpdateErrorKind.DOWNLOAD_REDIRECT_MISSING,
    UpdateErrorKind.DOWNLOAD_TOO_MANY_REDIRECTS,
    UpdateErrorKind.DOWNLOAD_REDIRECT_INVALID,
    UpdateErrorKind.DOWNLOAD_HTTP_STATUS,
    UpdateErrorKind.DOWNLOAD_APK_EMPTY,
)

/** 当前错误是否属于应在通知栏保留失败反馈的下载失败类型。 */
internal fun isDownloadFailureNotificationErrorKind(kind: UpdateErrorKind?): Boolean = kind != null && kind in DOWNLOAD_FAILURE_NOTIFICATION_ERROR_KINDS

/** 下载失败或超时且无就绪版本、未离线、未忽略时保留非 ongoing 失败通知供重试。 */
internal fun shouldShowDownloadFailureNotification(state: UpdateUiState): Boolean {
    if (state.offlineMode) return false
    if (state.downloading || state.waitingForWifi) return false
    val available = state.availableVersionName ?: return false
    if (state.readyVersionName != null) return false
    if (state.skippedVersion == available) return false
    return isDownloadFailureNotificationErrorKind(state.errorKind)
}

/** 通知展示准入纯规则：通知总开关开启、渠道未关闭且 Android 13+ 已授予通知权限。 */
internal fun shouldPostUpdateNotification(
    sdkInt: Int,
    hasPermission: Boolean,
    notificationsEnabled: Boolean,
    channelBlocked: Boolean,
): Boolean {
    if (!notificationsEnabled) return false
    if (channelBlocked) return false
    return sdkInt < UPDATE_NOTIFICATION_PERMISSION_MIN_SDK || hasPermission
}

internal fun canPostUpdateNotification(context: Context): Boolean {
    val notificationManager = context.getSystemService(NotificationManager::class.java) ?: return false
    val hasPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    val channel = notificationManager.getNotificationChannel(UPDATE_NOTIFICATION_CHANNEL_ID)
    return shouldPostUpdateNotification(
        sdkInt = Build.VERSION.SDK_INT,
        hasPermission = hasPermission,
        notificationsEnabled = notificationManager.areNotificationsEnabled(),
        channelBlocked = channel?.importance == NotificationManager.IMPORTANCE_NONE,
    )
}
