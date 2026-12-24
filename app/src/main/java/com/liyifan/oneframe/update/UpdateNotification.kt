/*
[INPUT]: 依赖 android.app（Notification、NotificationChannel、NotificationManager）、android.content（BroadcastReceiver、Context、Intent）、android.content.pm.ServiceInfo、android.os.Build、androidx.core.app.NotificationCompat、androidx.work.ForegroundInfo、util.AppLog、util.withAppLocale、kotlinx.coroutines（CoroutineScope、Dispatchers、SupervisorJob、launch）、R.drawable.ic_notification_oneframe、R.string.update_notification_* 中英资源、同包 UpdateManager/UpdateScheduler/UpdateNotificationPolicy/UpdateNotificationContent
[OUTPUT]: 导出通知常量 UPDATE_NOTIFICATION_ID（状态通知）/UPDATE_FOREGROUND_NOTIFICATION_ID（前台下载通知）/UPDATE_NOTIFICATION_CHANNEL_ID/ACTION_INSTALL_READY_UPDATE/UPDATE_ACTION_EXTRA_VERSION、通知类型 UpdateNotificationKind（含 FAILED）/UpdateNotificationAction（含 RETRY_DOWNLOAD）/UpdateNotificationSpec 与函数 resolveUpdateNotification、updateNotificationIdFor/otherUpdateNotificationId（DOWNLOADING 路由到独立前台 ID 4101，其余状态用 4100）、ensureUpdateNotificationChannel、buildUpdateNotification、createDownloadForegroundInfo（使用前台 ID，API 29+ dataSync 类型）、cancelUpdateNotification（清理两个 ID），以及内部类 UpdateNotificationController（sync、dismiss、refreshLocalization）、UpdateNotificationActionReceiver（取消下载、重试下载与关闭广播动作）
[POS]: update 包的更新下载通知层。UpdateManager 在 IO 作用域收集状态流并调用 UpdateNotificationController.sync，把下载中、等待 Wi-Fi、下载失败/超时、就绪经 resolveUpdateNotification 映射为 ongoing 进度通知、非 ongoing 失败重试通知或就绪安装通知并在取消/离线/无通知态清理残留；Android 13+ 未授权、通知总开关关闭或渠道被关闭时安全跳过；ensureUpdateNotificationChannel 与 buildUpdateNotification 经 withAppLocale 读取本地化渠道名称/描述与通知文案并复用 UpdateNotificationContent.kt 的标题/正文/进度/动作与不可变 PendingIntent 构造，状态切换时取消另一通知 ID 避免残留与 WorkManager 结束取消前台通知误清就绪/失败通知（安装动作直开 MainActivity 携带 ACTION_INSTALL_READY_UPDATE 避开 Android 12+ 通知蹦床，取消/重试/关闭动作广播到导出关闭的 UpdateNotificationActionReceiver）；createDownloadForegroundInfo 供 WorkManager 前台下载复用同一 DOWNLOADING 通知与 updates 渠道；接收器 goAsync 并在 IO 协程执行 UpdateManager.cancelWaitingDownloadFromNotification（等待初始化并 join 落盘）/retryDownload/dismissDownloadFailureNotification，finally finish；channel 创建与通知发送异常记录 AppLog 不崩溃；纯规则与节流位于 UpdateNotificationPolicy.kt。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.update

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.ForegroundInfo
import com.liyifan.oneframe.R
import com.liyifan.oneframe.util.AppLog
import com.liyifan.oneframe.util.withAppLocale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

const val UPDATE_NOTIFICATION_ID: Int = 4100
const val UPDATE_FOREGROUND_NOTIFICATION_ID: Int = 4101
const val UPDATE_NOTIFICATION_CHANNEL_ID: String = "updates"
const val ACTION_INSTALL_READY_UPDATE: String =
    "com.liyifan.oneframe.action.INSTALL_READY_UPDATE"
internal const val UPDATE_NOTIFICATION_PERMISSION_MIN_SDK: Int = 33
internal const val UPDATE_ACTION_CANCEL_DOWNLOAD: String =
    "com.liyifan.oneframe.update.action.CANCEL_DOWNLOAD"
internal const val UPDATE_ACTION_RETRY_DOWNLOAD: String =
    "com.liyifan.oneframe.update.action.RETRY_DOWNLOAD"
internal const val UPDATE_ACTION_DISMISS: String =
    "com.liyifan.oneframe.update.action.DISMISS"
internal const val UPDATE_ACTION_EXTRA_VERSION: String =
    "com.liyifan.oneframe.update.extra.VERSION_NAME"

enum class UpdateNotificationKind {
    DOWNLOADING,
    WAITING_FOR_WIFI,
    READY,
    FAILED,
}

enum class UpdateNotificationAction {
    CANCEL_DOWNLOAD,
    INSTALL,
    RETRY_DOWNLOAD,
}

/** 通知展示映射结果：由 UpdateUiState 纯映射得到，供控制器与纯 JVM 测试共用。 */
data class UpdateNotificationSpec(
    val kind: UpdateNotificationKind,
    val versionName: String,
    val progressPercent: Int?,
    val indeterminate: Boolean,
    val needsInstallPermission: Boolean,
    val ongoing: Boolean,
    val action: UpdateNotificationAction,
    /** 当前下载是否由用户手动触发：通知取消动作文案据此区分「取消下载」与「取消自动下载」。 */
    val manualDownload: Boolean = false,
)

/**
 * 更新状态到通知展示的纯映射：
 * 就绪版本优先展示安装通知（被忽略时就绪版本不打扰）；离线、已取消或检查中不展示通知；
 * 可下载版本在下载中展示进度通知（总长未知为 indeterminate），等待 Wi-Fi 时展示可取消的等待通知，
 * 下载失败或超时时保留非 ongoing 失败通知并提供重试与关闭动作。
 */
internal fun resolveUpdateNotification(state: UpdateUiState): UpdateNotificationSpec? {
    val readyVersion = state.readyVersionName
    if (readyVersion != null) {
        if (state.skippedVersion == readyVersion) return null
        return UpdateNotificationSpec(
            kind = UpdateNotificationKind.READY,
            versionName = readyVersion,
            progressPercent = null,
            indeterminate = false,
            needsInstallPermission = state.needsInstallPermission,
            ongoing = false,
            action = UpdateNotificationAction.INSTALL,
        )
    }
    if (state.offlineMode) return null
    val availableVersion = state.availableVersionName ?: return null
    if (state.downloading) {
        val percent = updateNotificationProgressPercent(state.downloadProgress)
        return UpdateNotificationSpec(
            kind = UpdateNotificationKind.DOWNLOADING,
            versionName = availableVersion,
            progressPercent = percent,
            indeterminate = percent == null,
            needsInstallPermission = false,
            ongoing = true,
            action = UpdateNotificationAction.CANCEL_DOWNLOAD,
            manualDownload = state.downloadUserInitiated,
        )
    }
    if (state.waitingForWifi) {
        return UpdateNotificationSpec(
            kind = UpdateNotificationKind.WAITING_FOR_WIFI,
            versionName = availableVersion,
            progressPercent = null,
            indeterminate = false,
            needsInstallPermission = false,
            ongoing = true,
            action = UpdateNotificationAction.CANCEL_DOWNLOAD,
            manualDownload = state.downloadUserInitiated,
        )
    }
    if (shouldShowDownloadFailureNotification(state)) {
        return UpdateNotificationSpec(
            kind = UpdateNotificationKind.FAILED,
            versionName = availableVersion,
            progressPercent = null,
            indeterminate = false,
            needsInstallPermission = false,
            ongoing = false,
            action = UpdateNotificationAction.RETRY_DOWNLOAD,
        )
    }
    return null
}

/** 通知 ID 路由：DOWNLOADING 使用独立前台 ID，WAITING_FOR_WIFI/READY/FAILED 使用状态 ID，避免 Worker 结束取消前台通知时误清状态通知。 */
internal fun updateNotificationIdFor(spec: UpdateNotificationSpec?): Int = if (spec?.kind == UpdateNotificationKind.DOWNLOADING) {
    UPDATE_FOREGROUND_NOTIFICATION_ID
} else {
    UPDATE_NOTIFICATION_ID
}

/** 与目标通知 ID 配对的另一 ID，用于状态切换时清理旧通知。 */
internal fun otherUpdateNotificationId(spec: UpdateNotificationSpec?): Int = if (updateNotificationIdFor(spec) == UPDATE_FOREGROUND_NOTIFICATION_ID) {
    UPDATE_NOTIFICATION_ID
} else {
    UPDATE_FOREGROUND_NOTIFICATION_ID
}

/** 更新通知控制器：按 spec 变化幂等发送/取消通知，首次同步清理进程被杀遗留的旧通知。 */
internal class UpdateNotificationController(context: Context) {
    private val appContext = context.applicationContext
    private var lastSpec: UpdateNotificationSpec? = null
    private var hasSynced: Boolean = false

    @Synchronized
    fun sync(spec: UpdateNotificationSpec?) {
        if (hasSynced && spec == lastSpec) return
        val notificationManager = appContext.getSystemService(NotificationManager::class.java)
        if (notificationManager == null) {
            hasSynced = true
            lastSpec = spec
            return
        }
        if (spec == null) {
            hasSynced = true
            lastSpec = null
            cancelInternal(notificationManager)
            return
        }
        val canPost = runCatching { canPostUpdateNotification(appContext) }.getOrDefault(false)
        if (!canPost) {
            hasSynced = true
            lastSpec = null
            cancelInternal(notificationManager)
            return
        }
        hasSynced = true
        lastSpec = spec
        runCatching {
            ensureUpdateNotificationChannel(appContext)
            cancelId(notificationManager, otherUpdateNotificationId(spec))
            notificationManager.notify(
                updateNotificationIdFor(spec),
                buildUpdateNotification(appContext, spec),
            )
        }.onFailure { AppLog.w(TAG, "更新通知发送失败 kind=${spec.kind}", it) }
    }

    /** 清理当前通知但保留最近 spec，避免同一失败状态在用户关闭后立即重新弹出。 */
    @Synchronized
    fun dismiss() {
        val notificationManager = appContext.getSystemService(NotificationManager::class.java) ?: return
        cancelInternal(notificationManager)
    }

    /**
     * 应用语言切换后刷新更新通知渠道与活跃通知：重置同步去重标记并按当前语言重建渠道名称/描述，
     * 由 UpdateManager 随后调用 sync 重发当前 spec（无通知时保持清理态）。
     */
    @Synchronized
    fun refreshLocalization() {
        hasSynced = false
        val notificationManager = appContext.getSystemService(NotificationManager::class.java) ?: return
        runCatching { ensureUpdateNotificationChannel(appContext) }
            .onFailure { AppLog.w(TAG, "刷新更新通知渠道失败", it) }
    }

    private fun cancelInternal(notificationManager: NotificationManager) {
        cancelId(notificationManager, UPDATE_NOTIFICATION_ID)
        cancelId(notificationManager, UPDATE_FOREGROUND_NOTIFICATION_ID)
    }

    private fun cancelId(notificationManager: NotificationManager, notificationId: Int) {
        runCatching { notificationManager.cancel(notificationId) }
            .onFailure { AppLog.w(TAG, "取消更新通知失败 id=$notificationId", it) }
    }

    private companion object {
        const val TAG = "UpdateNotification"
    }
}

/** 确保 updates 通知渠道存在且名称/描述按当前应用语言更新（同名渠道也按新语言刷新）。 */
internal fun ensureUpdateNotificationChannel(context: Context) {
    val appContext = context.applicationContext
    val notificationManager = appContext.getSystemService(NotificationManager::class.java) ?: return
    val localizedContext = appContext.withAppLocale()
    val channelName = localizedContext.getString(R.string.update_notification_channel_name)
    val channelDescription = localizedContext.getString(
        R.string.update_notification_channel_description,
    )
    val existing = notificationManager.getNotificationChannel(UPDATE_NOTIFICATION_CHANNEL_ID)
    if (existing != null &&
        existing.name == channelName &&
        existing.description == channelDescription
    ) {
        return
    }
    val channel = NotificationChannel(
        UPDATE_NOTIFICATION_CHANNEL_ID,
        channelName,
        NotificationManager.IMPORTANCE_LOW,
    ).apply {
        description = channelDescription
        setShowBadge(false)
        setSound(null, null)
        enableVibration(false)
    }
    notificationManager.createNotificationChannel(channel)
}

/** 按规格构建更新通知：状态流同步与 WorkManager 前台下载共用同一构建逻辑与中英资源。 */
internal fun buildUpdateNotification(context: Context, spec: UpdateNotificationSpec): Notification {
    val localizedContext = context.applicationContext.withAppLocale()
    val builder = NotificationCompat.Builder(localizedContext, UPDATE_NOTIFICATION_CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_notification_oneframe)
        .setContentTitle(notificationTitle(localizedContext, spec))
        .setContentText(notificationText(localizedContext, spec))
        .setContentIntent(contentIntent(context))
        .setOngoing(spec.ongoing)
        .setAutoCancel(!spec.ongoing)
        .setOnlyAlertOnce(true)
        .setShowWhen(false)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setCategory(notificationCategory(spec))
        .setPriority(
            if (spec.ongoing) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_DEFAULT,
        )
    applyNotificationProgress(builder, spec)
    applyNotificationActions(builder, localizedContext, spec)
    return builder.build()
}

/** 构建前台下载 ForegroundInfo：复用 updates 渠道与 DOWNLOADING 通知，API 29+ 声明 dataSync 前台服务类型。 */
internal fun createDownloadForegroundInfo(
    context: Context,
    spec: UpdateNotificationSpec,
    sdkInt: Int = Build.VERSION.SDK_INT,
): ForegroundInfo {
    ensureUpdateNotificationChannel(context)
    val notification = buildUpdateNotification(context, spec)
    return if (sdkInt >= Build.VERSION_CODES.Q) {
        ForegroundInfo(
            UPDATE_FOREGROUND_NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
    } else {
        ForegroundInfo(UPDATE_FOREGROUND_NOTIFICATION_ID, notification)
    }
}

private val updateNotificationActionScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
private val UPDATE_NOTIFICATION_ACTIONS = setOf(
    UPDATE_ACTION_CANCEL_DOWNLOAD,
    UPDATE_ACTION_RETRY_DOWNLOAD,
    UPDATE_ACTION_DISMISS,
)

/** 更新通知动作接收器：清单导出关闭，仅接收本应用通知 PendingIntent 的取消下载、重试下载与关闭广播。 */
class UpdateNotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action !in UPDATE_NOTIFICATION_ACTIONS) return
        val cancelledVersion = intent?.getStringExtra(UPDATE_ACTION_EXTRA_VERSION)
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        updateNotificationActionScope.launch {
            try {
                when (action) {
                    UPDATE_ACTION_CANCEL_DOWNLOAD -> {
                        UpdateManager.getInstance(appContext)
                            .cancelWaitingDownloadFromNotification(cancelledVersion)
                        UpdateScheduler.cancelDownload(appContext)
                        cancelUpdateNotification(appContext)
                    }
                    UPDATE_ACTION_RETRY_DOWNLOAD -> UpdateManager.getInstance(appContext).retryDownload()
                    UPDATE_ACTION_DISMISS -> UpdateManager.getInstance(appContext).dismissDownloadFailureNotification()
                }
            } catch (error: Exception) {
                AppLog.w("UpdateNotification", "处理更新通知动作失败 action=$action", error)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

/** 取消当前进程任何实例发出的更新通知（供通知取消动作在冷启动场景直接清理）。 */
internal fun cancelUpdateNotification(context: Context) {
    val notificationManager = context.applicationContext
        .getSystemService(NotificationManager::class.java) ?: return
    listOf(UPDATE_NOTIFICATION_ID, UPDATE_FOREGROUND_NOTIFICATION_ID).forEach { notificationId ->
        runCatching { notificationManager.cancel(notificationId) }
            .onFailure { AppLog.w("UpdateNotification", "取消更新通知失败 id=$notificationId", it) }
    }
}
