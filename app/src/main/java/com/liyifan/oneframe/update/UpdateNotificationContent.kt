/*
[INPUT]: 依赖 android.app.PendingIntent、android.content（Context、Intent）、androidx.core.app.NotificationCompat、MainActivity、R.string.update_notification_* 中英资源与同包 UpdateNotificationSpec/UpdateNotificationKind/UpdateNotificationAction、ACTION_INSTALL_READY_UPDATE/UPDATE_ACTION_* 常量与 UpdateNotificationActionReceiver
[OUTPUT]: 导出通知内容构建辅助函数 notificationTitle、notificationText、notificationCategory、applyNotificationProgress、applyNotificationActions 与 PendingIntent 构造 contentIntent、installReadyIntent、actionIntent 及请求码常量
[POS]: update 包的通知内容组装层。UpdateNotification.buildUpdateNotification 调用这些辅助函数分别组装标题/正文/分类、进度条与取消/安装/重试动作（取消动作按 manualDownload 区分「取消下载」与「取消自动下载」），统一经 withAppLocale 上下文读取中英资源并构造不可变 PendingIntent。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.liyifan.oneframe.MainActivity
import com.liyifan.oneframe.R

private const val PROGRESS_MAX = 100

internal fun notificationTitle(localizedContext: Context, spec: UpdateNotificationSpec): String = when (spec.kind) {
    UpdateNotificationKind.DOWNLOADING ->
        localizedContext.getString(R.string.update_notification_downloading_title, spec.versionName)
    UpdateNotificationKind.WAITING_FOR_WIFI ->
        localizedContext.getString(R.string.update_notification_waiting_wifi_title, spec.versionName)
    UpdateNotificationKind.READY ->
        localizedContext.getString(R.string.update_notification_ready_title, spec.versionName)
    UpdateNotificationKind.FAILED ->
        localizedContext.getString(R.string.update_notification_failed_title, spec.versionName)
}

internal fun notificationText(localizedContext: Context, spec: UpdateNotificationSpec): String = when (spec.kind) {
    UpdateNotificationKind.DOWNLOADING -> spec.progressPercent?.let { percent ->
        localizedContext.getString(R.string.update_notification_downloading_progress, percent)
    } ?: localizedContext.getString(R.string.update_notification_downloading_indeterminate)
    UpdateNotificationKind.WAITING_FOR_WIFI ->
        localizedContext.getString(R.string.update_notification_waiting_wifi_text)
    UpdateNotificationKind.READY -> if (spec.needsInstallPermission) {
        localizedContext.getString(R.string.update_notification_ready_permission_text)
    } else {
        localizedContext.getString(R.string.update_notification_ready_text)
    }
    UpdateNotificationKind.FAILED ->
        localizedContext.getString(R.string.update_notification_failed_text)
}

internal fun notificationCategory(spec: UpdateNotificationSpec): String = if (spec.kind == UpdateNotificationKind.READY || spec.kind == UpdateNotificationKind.FAILED) {
    NotificationCompat.CATEGORY_STATUS
} else {
    NotificationCompat.CATEGORY_PROGRESS
}

internal fun applyNotificationProgress(
    builder: NotificationCompat.Builder,
    spec: UpdateNotificationSpec,
) {
    if (spec.kind != UpdateNotificationKind.DOWNLOADING) {
        builder.setProgress(0, 0, false)
    } else if (spec.indeterminate) {
        builder.setProgress(0, 0, true)
    } else {
        builder.setProgress(PROGRESS_MAX, spec.progressPercent ?: 0, false)
    }
}

internal fun applyNotificationActions(
    builder: NotificationCompat.Builder,
    localizedContext: Context,
    spec: UpdateNotificationSpec,
) {
    when (spec.action) {
        UpdateNotificationAction.CANCEL_DOWNLOAD -> builder.addAction(
            0,
            localizedContext.getString(
                if (spec.manualDownload) {
                    R.string.update_notification_cancel_download
                } else {
                    R.string.update_cancel_download
                },
            ),
            actionIntent(localizedContext, REQUEST_CANCEL, UPDATE_ACTION_CANCEL_DOWNLOAD, spec.versionName),
        )
        UpdateNotificationAction.INSTALL -> builder.addAction(
            0,
            localizedContext.getString(
                if (spec.needsInstallPermission) {
                    R.string.update_notification_open_install_permission
                } else {
                    R.string.update_notification_install
                },
            ),
            installReadyIntent(localizedContext),
        )
        UpdateNotificationAction.RETRY_DOWNLOAD -> {
            builder.addAction(
                0,
                localizedContext.getString(R.string.update_notification_retry_download),
                actionIntent(localizedContext, REQUEST_RETRY, UPDATE_ACTION_RETRY_DOWNLOAD),
            )
            builder.addAction(
                0,
                localizedContext.getString(R.string.update_notification_dismiss),
                actionIntent(localizedContext, REQUEST_DISMISS, UPDATE_ACTION_DISMISS),
            )
        }
    }
}

internal fun contentIntent(context: Context): PendingIntent = PendingIntent.getActivity(
    context.applicationContext,
    REQUEST_OPEN,
    Intent(context.applicationContext, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    },
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
)

/**
 * 安装动作直开 MainActivity 并携带一次性动作，由宿主前台调用 UpdateManager.startInstall，
 * 避开 Android 12+ 通知蹦床对广播接收器异步 startActivity 的限制。
 */
internal fun installReadyIntent(context: Context): PendingIntent = PendingIntent.getActivity(
    context.applicationContext,
    REQUEST_INSTALL,
    Intent(context.applicationContext, MainActivity::class.java).apply {
        action = ACTION_INSTALL_READY_UPDATE
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    },
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
)

internal fun actionIntent(
    context: Context,
    requestCode: Int,
    action: String,
    versionName: String? = null,
): PendingIntent = PendingIntent.getBroadcast(
    context.applicationContext,
    requestCode,
    Intent(context.applicationContext, UpdateNotificationActionReceiver::class.java).setAction(action).apply {
        if (versionName != null) putExtra(UPDATE_ACTION_EXTRA_VERSION, versionName)
    },
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
)

internal const val REQUEST_OPEN = 20
internal const val REQUEST_CANCEL = 21
internal const val REQUEST_INSTALL = 22
internal const val REQUEST_RETRY = 23
internal const val REQUEST_DISMISS = 24
