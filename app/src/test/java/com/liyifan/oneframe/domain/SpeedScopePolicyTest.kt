/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing/KotlinSourceScanner；依赖主源码 domain.AppSettings、SpeedScopePolicy、SpeedApplyScope、PlaybackSpeedPolicy 与 ManualSpeedUpdate
[OUTPUT]: 导出 SpeedScopePolicyTest（倍速仅当前媒体 / 全局记忆两种策略、手动调速即时持久化裁决、默认倍速 1.0 无异常值、临时与锁定倍速不写持久设置源码门禁，5 个用例）
[POS]: domain 层倍速作用域规则的单元测试。锁定新媒体初始倍速、手动调速持久化裁决、默认值与手势临时倍速边界。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SpeedScopePolicyTest {
    private val mainJavaDir: File by lazy {
        KotlinSourceScanner.resolveMainJavaDir(File(System.getProperty("user.dir") ?: ".").absoluteFile)
    }

    private fun source(relativePath: String): String {
        val file = File(mainJavaDir, "com/liyifan/oneframe/$relativePath")
        assertTrue("找不到源码：$relativePath", file.isFile)
        return KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
    }

    @Test
    fun current_media_scope_resets_next_media_to_normal_speed() {
        assertEquals(1f, SpeedScopePolicy.speedForNewMedia(SpeedApplyScope.CURRENT_MEDIA, 2f), 0.0001f)
        assertFalse(SpeedScopePolicy.shouldPersistSelectedSpeed(SpeedApplyScope.CURRENT_MEDIA))
    }

    @Test
    fun remember_globally_scope_reuses_remembered_speed_clamped() {
        assertEquals(1.5f, SpeedScopePolicy.speedForNewMedia(SpeedApplyScope.REMEMBER_GLOBALLY, 1.5f), 0.0001f)
        assertEquals(4f, SpeedScopePolicy.speedForNewMedia(SpeedApplyScope.REMEMBER_GLOBALLY, 9f), 0.0001f)
        assertTrue(SpeedScopePolicy.shouldPersistSelectedSpeed(SpeedApplyScope.REMEMBER_GLOBALLY))
    }

    @Test
    fun manual_speed_update_persists_immediately_only_in_global_scope() {
        val global = SpeedScopePolicy.resolveManualSpeedUpdate(SpeedApplyScope.REMEMBER_GLOBALLY, 1.75f)
        assertEquals(1.75f, global.appliedSpeed, 0.0001f)
        assertEquals(1.75f, global.rememberedSpeed ?: 0f, 0.0001f)

        val current = SpeedScopePolicy.resolveManualSpeedUpdate(SpeedApplyScope.CURRENT_MEDIA, 1.75f)
        assertEquals(1.75f, current.appliedSpeed, 0.0001f)
        assertNull("仅当前媒体不得写入持久 rememberedSpeed", current.rememberedSpeed)

        val clamped = SpeedScopePolicy.resolveManualSpeedUpdate(SpeedApplyScope.REMEMBER_GLOBALLY, 99f)
        assertEquals(4f, clamped.appliedSpeed, 0.0001f)
        assertEquals(4f, clamped.rememberedSpeed ?: 0f, 0.0001f)
    }

    @Test
    fun defaults_are_normal_speed_and_never_anomalous_values() {
        val defaults = AppSettings()
        assertEquals(SpeedApplyScope.REMEMBER_GLOBALLY, defaults.speedScope)
        assertEquals(1f, defaults.rememberedSpeed, 0.0001f)
        assertEquals(1f, SpeedScopePolicy.speedForNewMedia(defaults.speedScope, defaults.rememberedSpeed), 0.0001f)
        assertEquals(1f, SpeedScopePolicy.speedForNewMedia(SpeedApplyScope.REMEMBER_GLOBALLY, Float.NaN), 0.0001f)
        assertEquals(1f, SpeedScopePolicy.resolveManualSpeedUpdate(SpeedApplyScope.REMEMBER_GLOBALLY, Float.NaN).appliedSpeed, 0.0001f)
    }

    @Test
    fun temporary_and_locked_speed_paths_never_persist_settings() {
        val gestureHost = source("ui/player/PlayerGestureHost.kt")
        assertFalse("临时/锁定倍速不得写 rememberedSpeed", gestureHost.contains("setRememberedSpeed"))
        assertFalse("临时/锁定倍速不得进入手动改速持久化入口", gestureHost.contains("actions.applySpeed"))
        assertFalse("临时倍速引导计数之外不得写倍速持久设置", gestureHost.contains("settingsRepository.setRememberedSpeed"))
        val gestures = source("ui/components/PlayerGestures.kt")
        assertFalse("手势层不得写 rememberedSpeed", gestures.contains("setRememberedSpeed"))
        val actions = source("ui/player/PlayerScreenActions.kt")
        val applySpeedBlock = actions
            .substringAfter("val applySpeed:")
            .substringBefore("val onSpeedPreservePitchChange:")
        assertTrue("手动调速必须经 SpeedScopePolicy 裁决持久化", applySpeedBlock.contains("SpeedScopePolicy.resolveManualSpeedUpdate("))
        assertTrue("仅裁决出的 rememberedSpeed 非空时才写持久设置", applySpeedBlock.contains("update.rememberedSpeed?.let(settingsRepository::setRememberedSpeed)"))
        val preview = actions.substringAfter("val onSpeedPreview:")
            .substringBefore("val onSpeedCommit:")
        assertTrue("预览也经同一裁决以便全局记住立即持久化", preview.contains("applySpeed(option)"))
    }
}
