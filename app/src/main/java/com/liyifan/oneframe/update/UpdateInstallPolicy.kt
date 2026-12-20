/*
[INPUT]: 依赖 java.io.File 与同包 UpdateVerification、UpdateDownloadSession、UpdateDownloadSessionState
[OUTPUT]: 导出 ApkValidation（MissingPackage / InvalidPath / Ready）、UpdateInstallPolicy.validateApk 与 isReadyMarkerValid（已校验标记的版本/长度/修改时间与文件一致）
[POS]: update 包的待安装 APK 校验纯规则。UpdateManager 与 UpdateInstallCoordinator 在用户触发安装与授权返回续装前经它判定更新包存在、位于 filesDir/updates 内且与持久化的「已校验」标记一致；不依赖 Android 运行时，可直接单元测试。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.update

import java.io.File

sealed interface ApkValidation {
    data object MissingPackage : ApkValidation
    data object InvalidPath : ApkValidation
    data class Ready(val apkFile: File) : ApkValidation
}

object UpdateInstallPolicy {
    /** 校验待安装 APK：缺失或不存在的路径视为更新包丢失，存在但越出更新目录视为路径不合法。 */
    fun validateApk(updatesDirectory: File, apkPath: String?): ApkValidation {
        if (apkPath == null) return ApkValidation.MissingPackage
        val apkFile = File(apkPath)
        if (!apkFile.exists()) return ApkValidation.MissingPackage
        if (!UpdateVerification.isPathInsideUpdatesDir(updatesDirectory, apkFile)) {
            return ApkValidation.InvalidPath
        }
        return ApkValidation.Ready(apkFile)
    }

    /** 已校验标记必须为 VERIFIED 状态，且版本非空、校验长度大于 0 并与文件长度和修改时间一致。 */
    fun isReadyMarkerValid(marker: UpdateDownloadSession?, apkFile: File): Boolean {
        if (marker == null || marker.state != UpdateDownloadSessionState.VERIFIED) return false
        if (marker.versionName.isBlank() || marker.verifiedLength <= 0L) return false
        return apkFile.length() == marker.verifiedLength &&
            apkFile.lastModified() == marker.verifiedLastModifiedMs
    }
}
