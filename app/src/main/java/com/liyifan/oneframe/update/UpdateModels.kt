/*
[INPUT]: 不依赖任何模块，仅使用 Kotlin 标准库与 java.io.IOException
[OUTPUT]: 导出 ReleaseInfo（GitHub Release 更新信息）、UpdateErrorKind（27 种用户可见更新错误类型）、BackgroundCheckOutcome（后台检查与后台下载结果 SUCCESS/RETRY/FAILURE）、UpdateDownloadException（携带错误类型与详情参数的 IOException）、UpdateUiState（含 downloadUserInitiated 手动下载标记、兼容字段 errorMessage、结构化 errorKind/errorDetail/errorDetailKind 与 hasError）及错误写入/清除扩展 withUpdateError/withoutUpdateError 与静默清理下载态扩展 withoutSilentDownloadFailure
[POS]: update 包的数据模型。GitHubReleaseSource 产出 ReleaseInfo；UpdateManager 暴露 UpdateUiState 给提示弹窗与设置页，downloadProgress 表示 0..1 下载进度（未知总长为 null），skippedVersion 记录被忽略版本，promptSuspended 标记播放页期间暂缓弹窗，offlineMode 标记仅离线模式已开启；errorKind 映射 update_error_* 资源，errorDetail 保存原始异常详情或结构化错误参数，errorDetailKind 标记带模板参数的内层错误类型。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.update

import java.io.IOException

data class ReleaseInfo(
    val versionName: String,
    val tagName: String,
    val apkUrl: String,
    val releaseNotes: String,
    val releaseUrl: String,
)

enum class UpdateErrorKind {
    NETWORK_UNAVAILABLE,
    CHECK_TIMEOUT,
    CONNECT_SERVER_FAILED,
    PACKAGE_MISSING,
    INVALID_PACKAGE_PATH,
    DOWNLOAD_FAILED,
    DOWNLOAD_TIMEOUT,
    CHECK_FAILED,
    OPEN_PERMISSION_SETTINGS_FAILED,
    PREPARE_INSTALL_FILE_FAILED,
    LAUNCH_INSTALLER_FAILED,
    RETRY_LATER,
    GRANT_PERMISSION_MANUALLY,
    DOWNLOAD_URL_INSECURE,
    DOWNLOAD_REDIRECT_INSECURE,
    DOWNLOAD_REDIRECT_MISSING,
    DOWNLOAD_TOO_MANY_REDIRECTS,
    DOWNLOAD_REDIRECT_INVALID,
    DOWNLOAD_HTTP_STATUS,
    DOWNLOAD_APK_EMPTY,
    DOWNLOAD_APK_UNPARSEABLE,
    PACKAGE_NAME_MISMATCH,
    VERSION_CODE_NOT_NEWER,
    VERSION_NAME_MISMATCH,
    READ_PACKAGE_SIGNATURE_FAILED,
    READ_INSTALLED_SIGNATURE_FAILED,
    SIGNATURE_MISMATCH,
}

/** 后台检查结果：成功、可重试的临时失败与不应重试的永久失败。 */
enum class BackgroundCheckOutcome {
    SUCCESS,
    RETRY,
    FAILURE,
}

/** 下载校验与重定向错误的结构化异常：message 保留原中文文案，kind/detail 供 UI 按类型映射资源。 */
class UpdateDownloadException(
    val kind: UpdateErrorKind,
    message: String,
    val detail: String? = null,
) : IOException(message)

data class UpdateUiState(
    val currentVersionName: String,
    val checking: Boolean = false,
    val availableVersionName: String? = null,
    val downloading: Boolean = false,
    /** 当前下载/等待是否由用户主动点击触发：true 显示「取消下载」，false 显示「取消自动下载」。 */
    val downloadUserInitiated: Boolean = false,
    val waitingForWifi: Boolean = false,
    val readyVersionName: String? = null,
    val readyApkPath: String? = null,
    val promptDismissed: Boolean = false,
    val promptSuspended: Boolean = false,
    val needsInstallPermission: Boolean = false,
    val errorMessage: String? = null,
    val lastCheckedAtMs: Long? = null,
    val downloadProgress: Float? = null,
    val skippedVersion: String? = null,
    val offlineMode: Boolean = false,
    val errorKind: UpdateErrorKind? = null,
    val errorDetail: String? = null,
    val errorDetailKind: UpdateErrorKind? = null,
) {
    val hasError: Boolean get() = errorMessage != null || errorKind != null
}

internal fun UpdateUiState.withUpdateError(
    kind: UpdateErrorKind,
    message: String,
    detail: String? = null,
    detailKind: UpdateErrorKind? = null,
): UpdateUiState = copy(
    errorMessage = message,
    errorKind = kind,
    errorDetail = detail,
    errorDetailKind = detailKind,
)

internal fun UpdateUiState.withoutUpdateError(): UpdateUiState = copy(
    errorMessage = null,
    errorKind = null,
    errorDetail = null,
    errorDetailKind = null,
)

/** 后台静默放弃不兼容更新：清除下载态与可用版本提示，不写入任何错误字段。 */
internal fun UpdateUiState.withoutSilentDownloadFailure(): UpdateUiState = copy(
    availableVersionName = null,
    checking = false,
    downloading = false,
    downloadProgress = null,
    waitingForWifi = false,
).withoutUpdateError()
