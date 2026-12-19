/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；依赖主源码 ui.settings.shouldRescanMissingMediaAfterSettingsReturn；读取 ui/settings/SettingsMissingMediaSection.kt
[OUTPUT]: 导出 SettingsMissingMediaRescanTest（权限变化自动重检纯规则矩阵与 MissingMediaTransientState/LifecycleResume 清错误/重检接线源码门禁，2 个用例）
[POS]: test/ui/settings 的失效媒体清理授权返回回归测试。锁定从系统设置授权返回后权限由未授权变为已授权时自动清除旧错误并重新检查。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SettingsMissingMediaRescanTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun source(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .readText(Charsets.UTF_8)

    @Test
    fun rescan_rule_only_triggers_when_permission_changes_from_denied_to_granted() {
        assertTrue(shouldRescanMissingMediaAfterSettingsReturn(permissionBefore = false, permissionNow = true))
        assertFalse(shouldRescanMissingMediaAfterSettingsReturn(permissionBefore = true, permissionNow = false))
        assertFalse(shouldRescanMissingMediaAfterSettingsReturn(permissionBefore = true, permissionNow = true))
        assertFalse(shouldRescanMissingMediaAfterSettingsReturn(permissionBefore = false, permissionNow = false))
    }

    @Test
    fun missing_media_controls_track_settings_request_and_clear_stale_error_on_resume() {
        val section = source("ui/settings/SettingsMissingMediaSection.kt")
        assertTrue(
            "打开系统设置前记录授权前权限与请求标记",
            section.contains("transientState.permissionBeforeSettings = MediaAccessPermissionPolicy.hasRequiredMediaReadAccess(") &&
                section.contains("transientState.settingsRequested = true"),
        )
        assertTrue(
            "LifecycleResume 检测权限变化并清除旧错误态后自动重检",
            section.contains("LifecycleResumeEffect(mediaRepository, context)") &&
                section.contains("if (permissionNow != transientState.permissionBeforeSettings)") &&
                section.contains("transientState.statusMessage = null") &&
                section.contains("transientState.permissionRequired = false") &&
                section.contains(
                    "shouldRescanMissingMediaAfterSettingsReturn(transientState.permissionBeforeSettings, permissionNow)",
                ) &&
                section.contains("onScan()"),
        )
        assertTrue(
            "权限检测委托统一媒体权限策略",
            section.contains("MediaAccessPermissionPolicy.hasRequiredMediaReadAccess(") &&
                section.contains("Build.VERSION.SDK_INT"),
        )
    }
}
