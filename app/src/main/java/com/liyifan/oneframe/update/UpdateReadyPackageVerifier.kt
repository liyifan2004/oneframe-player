/*
[INPUT]: 依赖 android.content.Context、java.io.File、domain.AppVersion、BuildConfig、util.AppLog 与同包 UpdateDownloadSessionStore/UpdateDownloadSession/UpdateDownloadSessionState/UpdateInstallPolicy/UpdateApkVerifier/UpdateVerification/UpdateModels（UpdateErrorKind/UpdateDownloadException）
[OUTPUT]: 导出 UpdateReadyPackageVerifier（verifyOrMigrate：校验就绪包版本仍新于当前、路径在 updates 目录内且存在；标记与文件长度/lastModified 一致时复验 APK；首次遇到无 VERIFIED 标记的旧就绪包时校验包名/versionCode/versionName/签名通过后补写 VERIFIED 标记；失败返回结构化 UpdateDownloadException）
[POS]: update 包的就绪包校验与旧版标记迁移器。UpdateManager 冷启动加载就绪状态与 UpdateInstallCoordinator 安装前复验共用：信任边界是签名证书 SHA-256 集合、包名与 versionCode/versionName，标记只校验写入后本地文件未被篡改；可选 apkValidator 供单测注入与 onSessionSaved 回调同步 UpdateManager 会话缓存。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.update

import android.content.Context
import com.liyifan.oneframe.BuildConfig
import com.liyifan.oneframe.domain.AppVersion
import com.liyifan.oneframe.util.AppLog
import java.io.File

internal class UpdateReadyPackageVerifier(
    context: Context,
    private val sessionStore: UpdateDownloadSessionStore,
    private val apkValidator: ((File, String) -> Unit)? = null,
    private val onSessionSaved: ((UpdateDownloadSession) -> Unit)? = null,
) {
    private val appContext = context.applicationContext
    private val defaultVerifier = UpdateApkVerifier(appContext)

    fun verifyOrMigrate(
        updatesDirectory: File,
        apkFile: File,
        expectedVersionName: String?,
    ): UpdateDownloadException? {
        if (expectedVersionName == null || !isValidTarget(updatesDirectory, apkFile, expectedVersionName)) {
            return markerFailure("已下载的更新包校验未通过，请重新下载")
        }
        val currentSession = sessionStore.load()
        val sameVersionMarker = currentSession?.takeIf { it.versionName == expectedVersionName }
        val markerMatches = sameVersionMarker != null &&
            UpdateInstallPolicy.isReadyMarkerValid(sameVersionMarker, apkFile)
        if (sameVersionMarker?.state == UpdateDownloadSessionState.VERIFIED && !markerMatches) {
            return markerFailure("已下载的更新包校验未通过，请重新下载")
        }
        val packageError = validatePackage(apkFile, expectedVersionName)
        if (packageError != null) return packageError
        if (!markerMatches && currentSession?.state != UpdateDownloadSessionState.IN_PROGRESS) {
            saveMigratedMarker(expectedVersionName, apkFile, sameVersionMarker)
        }
        return null
    }

    private fun isValidTarget(updatesDirectory: File, apkFile: File, expectedVersionName: String): Boolean {
        if (!AppVersion.isNewer(expectedVersionName, BuildConfig.VERSION_NAME)) return false
        if (!apkFile.exists()) return false
        return UpdateVerification.isPathInsideUpdatesDir(updatesDirectory, apkFile)
    }

    private fun saveMigratedMarker(
        expectedVersionName: String,
        apkFile: File,
        sameVersionMarker: UpdateDownloadSession?,
    ) {
        val migrated = UpdateDownloadSession(
            versionName = expectedVersionName,
            apkUrl = sameVersionMarker?.apkUrl.orEmpty(),
            expectedTotalBytes = apkFile.length(),
            resumeValidator = sameVersionMarker?.resumeValidator.orEmpty(),
            requireUnmetered = sameVersionMarker?.requireUnmetered ?: true,
            state = UpdateDownloadSessionState.VERIFIED,
            verifiedLength = apkFile.length(),
            verifiedLastModifiedMs = apkFile.lastModified(),
        )
        if (sessionStore.save(migrated)) {
            onSessionSaved?.invoke(migrated)
        } else {
            AppLog.w(TAG, "写入迁移已校验标记失败 version=$expectedVersionName")
        }
    }

    private fun validatePackage(apkFile: File, expectedVersionName: String): UpdateDownloadException? {
        val result = runCatching {
            (apkValidator ?: defaultVerifier::validate).invoke(apkFile, expectedVersionName)
        }
        val error = result.exceptionOrNull() ?: return null
        if (error is UpdateDownloadException) return error
        AppLog.w(TAG, "复验已下载更新包失败 file=${apkFile.name}", error)
        return UpdateDownloadException(
            kind = UpdateErrorKind.DOWNLOAD_APK_UNPARSEABLE,
            message = "已下载的更新包校验未通过，请重新下载",
            detail = error.message,
        )
    }

    private fun markerFailure(message: String): UpdateDownloadException = UpdateDownloadException(kind = UpdateErrorKind.DOWNLOAD_APK_EMPTY, message = message)

    private companion object {
        const val TAG = "UpdateReadyPackageVerifier"
    }
}
