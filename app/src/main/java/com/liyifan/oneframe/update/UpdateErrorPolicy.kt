/*
[INPUT]: 依赖 java.io.IOException、java.net（ConnectException、SocketTimeoutException、UnknownHostException）与同包 UpdateErrorKind
[OUTPUT]: 导出 UpdateCheckFailure、UpdateErrorPolicy（classifyCheckFailure 将检查异常归类为错误类型/中文模板文案/原始详情与是否可重试；未映射异常不再把原始异常 message 拼入主文案）与纯规则 isCheckErrorKind（检查失败类错误判定）、isInstallIncompatibleErrorKind、shouldSilentlyClearDownloadError（非手动下载安装不兼容错误静默清理）、isTransientUpdateErrorKind、shouldAutoClearUpdateError（瞬时/不兼容提示在离开界面后自动清除）、shouldRetryBackgroundDownload（后台下载最终失败按临时网络/超时/通用下载失败与可重试 HTTP 状态判定是否交由 WorkManager 重试，URL/重定向/403/404/包校验等永久失败不重试）
[POS]: update 包的更新检查与下载错误归类纯规则。UpdateManager 用它将网络/超时/连接与其他检查异常映射为结构化 UpdateUiState 错误，并按 retryable 决定后台检查返回 RETRY 或 FAILURE；不兼容错误在后台自动下载静默成功收口、手动检查才给出中性友好提示；不依赖 Android。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.update

import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

data class UpdateCheckFailure(
    val kind: UpdateErrorKind,
    val message: String,
    val detail: String?,
    val detailKind: UpdateErrorKind?,
    val retryable: Boolean,
)

/** 安装不兼容类错误：更新包无法在当前设备安装，后台自动下载遇到时静默清理下载状态。 */
private val INSTALL_INCOMPATIBLE_ERROR_KINDS = setOf(
    UpdateErrorKind.DOWNLOAD_APK_UNPARSEABLE,
    UpdateErrorKind.PACKAGE_NAME_MISMATCH,
    UpdateErrorKind.VERSION_CODE_NOT_NEWER,
    UpdateErrorKind.VERSION_NAME_MISMATCH,
    UpdateErrorKind.READ_PACKAGE_SIGNATURE_FAILED,
    UpdateErrorKind.READ_INSTALLED_SIGNATURE_FAILED,
    UpdateErrorKind.SIGNATURE_MISMATCH,
)

/** 检查更新失败类错误：必须显示「无法检查更新」错误态并提供重新检查入口，不得落回已是最新版本。 */
private val CHECK_ERROR_KINDS = setOf(
    UpdateErrorKind.NETWORK_UNAVAILABLE,
    UpdateErrorKind.CHECK_TIMEOUT,
    UpdateErrorKind.CONNECT_SERVER_FAILED,
    UpdateErrorKind.CHECK_FAILED,
)

/** 瞬时网络/下载错误：可短暂中性提示并允许重试，成功或离开界面后自动清除。 */
private val TRANSIENT_UPDATE_ERROR_KINDS = setOf(
    UpdateErrorKind.NETWORK_UNAVAILABLE,
    UpdateErrorKind.CHECK_TIMEOUT,
    UpdateErrorKind.CONNECT_SERVER_FAILED,
    UpdateErrorKind.DOWNLOAD_FAILED,
    UpdateErrorKind.DOWNLOAD_TIMEOUT,
    UpdateErrorKind.CHECK_FAILED,
    UpdateErrorKind.DOWNLOAD_URL_INSECURE,
    UpdateErrorKind.DOWNLOAD_REDIRECT_INSECURE,
    UpdateErrorKind.DOWNLOAD_REDIRECT_MISSING,
    UpdateErrorKind.DOWNLOAD_TOO_MANY_REDIRECTS,
    UpdateErrorKind.DOWNLOAD_REDIRECT_INVALID,
    UpdateErrorKind.DOWNLOAD_HTTP_STATUS,
    UpdateErrorKind.DOWNLOAD_APK_EMPTY,
)

internal fun isInstallIncompatibleErrorKind(kind: UpdateErrorKind?): Boolean = kind != null && kind in INSTALL_INCOMPATIBLE_ERROR_KINDS

internal fun isCheckErrorKind(kind: UpdateErrorKind?): Boolean = kind != null && kind in CHECK_ERROR_KINDS

/** 后台自动下载遇到安装不兼容错误时静默清理；仅手动检查/手动更新给出中性友好提示。 */
internal fun shouldSilentlyClearDownloadError(kind: UpdateErrorKind?, manual: Boolean): Boolean = !manual && isInstallIncompatibleErrorKind(kind)

/**
 * 后台下载最终失败是否值得交由 WorkManager 重试：临时网络/超时/通用下载失败与可重试 HTTP 状态可重试，
 * URL/重定向校验、403/404 等永久 HTTP 状态与 APK 校验失败均不重试。
 */
internal fun shouldRetryBackgroundDownload(error: Exception): Boolean = when (error) {
    is UpdateDownloadException -> when (error.kind) {
        UpdateErrorKind.DOWNLOAD_TIMEOUT,
        UpdateErrorKind.DOWNLOAD_FAILED,
        -> true
        UpdateErrorKind.DOWNLOAD_HTTP_STATUS ->
            error.detail?.toIntOrNull()?.let { code ->
                code == 408 || code == 429 || code in 500..599
            } == true
        else -> false
    }
    is IOException -> true
    else -> false
}

internal fun isTransientUpdateErrorKind(kind: UpdateErrorKind?): Boolean = kind != null && kind in TRANSIENT_UPDATE_ERROR_KINDS

/** 离开更新界面后自动清除的错误：瞬时网络/下载失败与不兼容提示；安装权限引导类错误保留。 */
internal fun shouldAutoClearUpdateError(kind: UpdateErrorKind?): Boolean = isTransientUpdateErrorKind(kind) || isInstallIncompatibleErrorKind(kind)

object UpdateErrorPolicy {
    fun classifyCheckFailure(error: Exception): UpdateCheckFailure = when (error) {
        is UnknownHostException -> UpdateCheckFailure(
            kind = UpdateErrorKind.NETWORK_UNAVAILABLE,
            message = "网络不可用，请检查网络后重试",
            detail = null,
            detailKind = null,
            retryable = true,
        )
        is SocketTimeoutException -> UpdateCheckFailure(
            kind = UpdateErrorKind.CHECK_TIMEOUT,
            message = "检查更新超时，请稍后重试",
            detail = null,
            detailKind = null,
            retryable = true,
        )
        is ConnectException -> UpdateCheckFailure(
            kind = UpdateErrorKind.CONNECT_SERVER_FAILED,
            message = "无法连接更新服务器",
            detail = null,
            detailKind = null,
            retryable = true,
        )
        is IOException -> UpdateCheckFailure(
            kind = UpdateErrorKind.CHECK_FAILED,
            message = "检查更新失败，请检查网络后重试",
            detail = error.message,
            detailKind = UpdateErrorKind.RETRY_LATER,
            retryable = false,
        )
        else -> UpdateCheckFailure(
            kind = UpdateErrorKind.CHECK_FAILED,
            message = "检查更新失败，请稍后重试",
            detail = error.message,
            detailKind = UpdateErrorKind.RETRY_LATER,
            retryable = false,
        )
    }
}
