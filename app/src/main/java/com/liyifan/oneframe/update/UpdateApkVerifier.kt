/*
[INPUT]: 依赖 android.content.Context、android.content.pm（PackageInfo、PackageManager）、android.os.Build、BuildConfig、java.io.File 与同包 UpdateVerification、UpdateModels（UpdateErrorKind、UpdateDownloadException）
[OUTPUT]: 导出 UpdateApkVerifier（validate 校验文件非空、可解析、包名一致、versionCode 严格大于当前版本、versionName 非空且与目标版本一致、签名证书 SHA-256 集合与已安装应用一致，不合法抛 UpdateDownloadException）
[POS]: update 包的 APK 完整性校验器。UpdateDownloader 在下载完成后调用它，UpdateInstallCoordinator 在拉起安装器前再次调用它复验已下载 APK；校验失败抛结构化错误类型供 UI 映射本地化资源。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.liyifan.oneframe.BuildConfig
import java.io.File

internal class UpdateApkVerifier(context: Context) {
    private val appContext = context.applicationContext

    fun validate(file: File, expectedVersionName: String) {
        if (file.length() <= 0L) {
            fail(UpdateErrorKind.DOWNLOAD_APK_EMPTY, "下载的更新包为空")
        }
        val archiveInfo = loadArchiveInfo(file)
            ?: fail(UpdateErrorKind.DOWNLOAD_APK_UNPARSEABLE, "下载的更新包无法解析")
        if (archiveInfo.packageName != appContext.packageName) {
            fail(UpdateErrorKind.PACKAGE_NAME_MISMATCH, "更新包与应用包名不匹配")
        }
        val archiveVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archiveInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            archiveInfo.versionCode.toLong()
        }
        if (archiveVersionCode <= BuildConfig.VERSION_CODE.toLong()) {
            fail(UpdateErrorKind.VERSION_CODE_NOT_NEWER, "更新包 versionCode 不高于当前版本")
        }
        versionNameErrorKind(archiveInfo.versionName, expectedVersionName)?.let { kind ->
            fail(kind, "更新包版本名与发布标签不一致")
        }
        val archiveSignatures = signingDigests(archiveInfo)
        if (archiveSignatures.isEmpty()) {
            fail(UpdateErrorKind.READ_PACKAGE_SIGNATURE_FAILED, "无法读取更新包签名")
        }
        val installedSignatures = installedSigningDigests()
        if (installedSignatures.isEmpty()) {
            fail(UpdateErrorKind.READ_INSTALLED_SIGNATURE_FAILED, "无法读取当前应用签名")
        }
        if (archiveSignatures != installedSignatures) {
            fail(UpdateErrorKind.SIGNATURE_MISMATCH, "更新包签名与应用不一致")
        }
    }

    private fun fail(kind: UpdateErrorKind, message: String): Nothing = throw UpdateDownloadException(kind = kind, message = message)

    private fun loadArchiveInfo(file: File): PackageInfo? {
        val packageManager = appContext.packageManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getPackageArchiveInfo(
                file.absolutePath,
                PackageManager.PackageInfoFlags.of(signatureFlag().toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageArchiveInfo(file.absolutePath, signatureFlag())
        }
    }

    private fun installedSigningDigests(): Set<String> {
        val packageManager = appContext.packageManager
        val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getPackageInfo(
                appContext.packageName,
                PackageManager.PackageInfoFlags.of(signatureFlag().toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(appContext.packageName, signatureFlag())
        }
        return signingDigests(packageInfo)
    }

    @Suppress("DEPRECATION")
    private fun signatureFlag(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        PackageManager.GET_SIGNING_CERTIFICATES
    } else {
        PackageManager.GET_SIGNATURES
    }

    @Suppress("DEPRECATION")
    private fun signingDigests(packageInfo: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo.signingInfo?.apkContentsSigners
        } else {
            packageInfo.signatures
        } ?: return emptySet()
        return signatures.mapNotNull { signature ->
            signature?.toByteArray()?.let(UpdateVerification::sha256Hex)
        }.toSet()
    }

    companion object {
        /** APK 的 versionName 为空或与期望发布版本不一致都判定失败，不允许缺失版本名绕过校验。 */
        internal fun versionNameErrorKind(archiveVersionName: String?, expectedVersionName: String): UpdateErrorKind? = if (archiveVersionName == null || archiveVersionName != expectedVersionName) {
            UpdateErrorKind.VERSION_NAME_MISMATCH
        } else {
            null
        }
    }
}
