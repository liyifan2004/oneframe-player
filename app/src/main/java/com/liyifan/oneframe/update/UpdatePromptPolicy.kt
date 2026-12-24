/*
[INPUT]: 不依赖任何模块，仅使用 Kotlin 标准库
[OUTPUT]: 导出纯规则函数 shouldShowPrompt（按就绪版本、稍后版本、忽略版本、播放页暂缓与设置软件更新页内抑制判定弹窗可见性）、shouldKeepPromptDismissed 与 DISMISS_REMIND_INTERVAL_MS（稍后提醒间隔与到期判定）、shouldNotifyAvailable（按最新版本与忽略版本判定是否提示新版本）、resolveSkippedVersionForCheck（手动检查清除忽略、后台检查尊重忽略）、isSkippedUpdate（就绪或可用目标版本是否已被忽略，离线模式不算）、readyUpdateNeedsInstallPermission（就绪版本是否需先开启安装权限）、canCancelAutoDownload（下载中且非离线时可取消自动下载）、UpdateCancelDownloadLabel 与 resolveCancelDownloadLabel（按是否用户手动触发区分「取消下载」与「取消自动下载」文案）、shouldApplyOfflineMode（仅状态/持久化与目标不一致时才同步离线模式）、shouldWaitForWifiOnRetry（重试下载是否须等待不计费网络）、UpdateRetryNetworkAction 与 resolveUpdateRetryNetworkAction（按无网络/不计费网络/计费网络区分立即重试、移动数据确认与网络不可用）、UpdateGlobalBannerKind 与 resolveGlobalUpdateBanner（按更新状态决定全局顶部提示条内容类型）、shouldAnnounceUpdateStatusInCard（仅全局横幅不可见时设置卡状态播报 liveRegion）、shouldShowUpdateNotificationPermissionGuide（Android 13+ 未授予 POST_NOTIFICATIONS 时展示通知权限引导）、DownloadCancellationReset 与 resolveCancelledDownloadReset（下载任务取消时按离线/需不计费网络场景重置下载态并决定回到等待 Wi-Fi 或空闲）、shouldSkipDownloadForCancelledVersion（取消自动下载后自动检查对同一目标版本跳过下载，手动检查或用户主动重新下载解除）
[POS]: update 包的更新提示策略纯函数集合。UpdatePromptHost 调用 shouldShowPrompt 决定是否弹窗；UpdateManager 用 shouldKeepPromptDismissed 在 24 小时后重新提醒同版本更新、用 resolveCancelledDownloadReset 在 WorkManager 取消下载后复位状态并驱动通知刷新；UpdateSettingsCard 与横幅用 shouldShowUpdateNotificationPermissionGuide 判定权限引导；策略与持久化分离，便于纯 JVM 测试锁定版本忽略、稍后、提醒与取消复位规则。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.update

/** 「稍后」后再次提醒的最小间隔：24 小时后宿主回前台时重新弹出已下载更新提示。 */
const val DISMISS_REMIND_INTERVAL_MS: Long = 24L * 60L * 60L * 1000L

/**
 * 判定被「稍后」的版本是否仍处于静默期：
 * 无时间戳（旧版持久化数据）或间隔非正时视为永久静默；时间戳在未来（时钟回拨）时视为到期重新提醒。
 */
fun shouldKeepPromptDismissed(
    dismissedAtMs: Long?,
    nowMs: Long,
    intervalMs: Long = DISMISS_REMIND_INTERVAL_MS,
): Boolean {
    if (dismissedAtMs == null || dismissedAtMs <= 0L) return true
    if (intervalMs <= 0L) return true
    if (nowMs < dismissedAtMs) return false
    return nowMs - dismissedAtMs < intervalMs
}

/**
 * 判定更新提示弹窗是否可见。
 * 就绪版本为空、处于播放页暂缓、已在「设置 → 软件更新」页内更新、该版本被稍后或忽略时均不弹窗。
 */
fun shouldShowPrompt(
    readyVersion: String?,
    dismissedVersion: String?,
    skippedVersion: String?,
    suspended: Boolean,
    suppressOnUpdatesPage: Boolean = false,
): Boolean {
    if (readyVersion == null) return false
    if (suspended) return false
    if (suppressOnUpdatesPage) return false
    if (dismissedVersion == readyVersion) return false
    if (skippedVersion == readyVersion) return false
    return true
}

/**
 * 解析本次检查生效的忽略版本：
 * 手动检查时忽略不再生效（返回 null，由 UpdateManager 清除持久化忽略并继续下载/展示）；
 * 后台与前台自动检查仅当忽略版本等于最新版本时生效。
 */
fun resolveSkippedVersionForCheck(
    storedSkippedVersion: String?,
    latestVersion: String,
    manual: Boolean,
): String? = if (manual) null else storedSkippedVersion?.takeIf { it == latestVersion }

/**
 * 判定发现最新版本时是否需要提示：无新版本或该版本已被忽略时不提示。
 */
fun shouldNotifyAvailable(
    latestVersion: String?,
    skippedVersion: String?,
): Boolean {
    if (latestVersion == null) return false
    return skippedVersion != latestVersion
}

/** 当前目标版本（就绪优先，否则可用版本）是否已被用户忽略；离线模式不视为忽略。 */
fun isSkippedUpdate(state: UpdateUiState): Boolean {
    if (state.offlineMode) return false
    val target = state.readyVersionName ?: state.availableVersionName ?: return false
    return state.skippedVersion == target
}

/** 就绪版本是否必须先在系统设置开启安装权限。 */
fun readyUpdateNeedsInstallPermission(state: UpdateUiState): Boolean = state.readyVersionName != null && state.needsInstallPermission

/** 当前是否可取消进行中的自动下载（离线模式下载已停止，不提供取消入口）。 */
fun canCancelAutoDownload(state: UpdateUiState): Boolean = state.downloading && !state.offlineMode

/** 下载/等待 Wi-Fi 的取消按钮文案来源：用户手动触发显示「取消下载」，自动下载显示「取消自动下载」。 */
enum class UpdateCancelDownloadLabel {
    MANUAL,
    AUTO,
}

/** 按下载触发来源解析取消按钮文案：仅用户主动点击触发时为 MANUAL。 */
fun resolveCancelDownloadLabel(state: UpdateUiState): UpdateCancelDownloadLabel = if (state.downloadUserInitiated) {
    UpdateCancelDownloadLabel.MANUAL
} else {
    UpdateCancelDownloadLabel.AUTO
}

/** 离线模式仅在内存状态或持久化设置与目标不一致时才需要同步，避免进入设置页重复调用重置前台检查节流。 */
fun shouldApplyOfflineMode(current: Boolean, stored: Boolean, requested: Boolean): Boolean = current != requested || stored != requested

/** 重试下载在要求不计费网络且当前为计费网络时进入等待 Wi-Fi，而非直接使用移动网络。 */
fun shouldWaitForWifiOnRetry(requireUnmetered: Boolean, onUnmeteredNetwork: Boolean): Boolean = requireUnmetered && !onUnmeteredNetwork

/** 重试下载前的网络判定：无连接直接报网络错误，不计费网络直接重试，计费网络先经移动数据确认。 */
enum class UpdateRetryNetworkAction {
    START_NOW,
    CONFIRM_MOBILE_DATA,
    NETWORK_UNAVAILABLE,
}

/** 解析重试下载交互：先区分无网络（离线/无连接），避免断网时误弹移动数据确认。 */
fun resolveUpdateRetryNetworkAction(
    hasNetworkConnection: Boolean,
    onUnmeteredNetwork: Boolean,
): UpdateRetryNetworkAction = when {
    !hasNetworkConnection -> UpdateRetryNetworkAction.NETWORK_UNAVAILABLE
    onUnmeteredNetwork -> UpdateRetryNetworkAction.START_NOW
    else -> UpdateRetryNetworkAction.CONFIRM_MOBILE_DATA
}

/** 全局更新提示条类型。 */
enum class UpdateGlobalBannerKind {
    FOUND,
    DOWNLOADING,
    WAITING_WIFI,
    ERROR,
    READY_SUSPENDED,
}

/**
 * 解析应用根层全局提示条应展示的类型：
 * 离线或版本被忽略时隐藏；就绪版本存在安装错误时优先展示错误条，否则仅在播放页暂缓模态弹窗时显示安装条；其余展示发现、下载、等待 Wi-Fi 或错误。
 */
fun resolveGlobalUpdateBanner(state: UpdateUiState): UpdateGlobalBannerKind? {
    if (state.offlineMode) return null
    val readyVersion = state.readyVersionName
    if (readyVersion != null) {
        if (state.hasError) return UpdateGlobalBannerKind.ERROR
        if (state.promptSuspended && !state.promptDismissed && state.skippedVersion != readyVersion) {
            return UpdateGlobalBannerKind.READY_SUSPENDED
        }
        return null
    }
    val available = state.availableVersionName ?: return null
    if (state.skippedVersion == available) return null
    return when {
        state.hasError && !state.downloading -> UpdateGlobalBannerKind.ERROR
        state.downloading -> UpdateGlobalBannerKind.DOWNLOADING
        state.waitingForWifi -> UpdateGlobalBannerKind.WAITING_WIFI
        !state.checking -> UpdateGlobalBannerKind.FOUND
        else -> null
    }
}

/** 设置页更新状态行是否启用 polite liveRegion：全局更新横幅已播报同一状态时卡片保持静默。 */
fun shouldAnnounceUpdateStatusInCard(state: UpdateUiState): Boolean = resolveGlobalUpdateBanner(state) == null

/** Android 13+ 未授予通知权限时，更新设置卡与下载横幅展示通知权限引导入口。 */
fun shouldShowUpdateNotificationPermissionGuide(sdkInt: Int, hasPermission: Boolean): Boolean = sdkInt >= UPDATE_NOTIFICATION_PERMISSION_MIN_SDK && !hasPermission

/** 下载任务取消后的状态复位结果：结束进行中状态与旧进度，并按场景决定是否回到等待 Wi-Fi。 */
data class DownloadCancellationReset(
    val downloading: Boolean,
    val downloadProgress: Float?,
    val waitingForWifi: Boolean,
)

/**
 * 用户取消自动下载后，自动检查对同一目标版本跳过入队与下载（仍保留可发现更新）；
 * 手动检查、用户点击重新下载或下载按钮时由调用方解除取消记录。
 */
fun shouldSkipDownloadForCancelledVersion(
    latestVersion: String?,
    cancelledVersion: String?,
    manual: Boolean,
): Boolean = !manual && latestVersion != null && latestVersion == cancelledVersion

/**
 * 解析下载取消后的状态复位：离线时回到空闲；下载进行中被取消且任务要求不计费网络而当前为计费网络时
 * 回到等待 Wi-Fi；其余（用户取消、移动网络下载取消、已复位状态）回到空闲且不再保留旧进度。
 */
fun resolveCancelledDownloadReset(
    wasDownloading: Boolean,
    isOffline: Boolean,
    requireUnmetered: Boolean,
    onUnmeteredNetwork: Boolean,
): DownloadCancellationReset = when {
    isOffline -> DownloadCancellationReset(
        downloading = false,
        downloadProgress = null,
        waitingForWifi = false,
    )
    wasDownloading && requireUnmetered && !onUnmeteredNetwork -> DownloadCancellationReset(
        downloading = false,
        downloadProgress = null,
        waitingForWifi = true,
    )
    else -> DownloadCancellationReset(
        downloading = false,
        downloadProgress = null,
        waitingForWifi = false,
    )
}
