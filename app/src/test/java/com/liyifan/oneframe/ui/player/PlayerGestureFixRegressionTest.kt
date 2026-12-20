/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；依赖主源码 domain.PlaybackSpeedPolicy 与 ui.player（isSeekAccumulationPhase、resolveSeekEndAnnouncementSeconds、resolveActualPlaybackSpeed、resolveSpeedLockRingVisible、resolveSpeedLockRingLocked）及 ui.player.gesture（PlayerGestureTestDriver、PlayerGestureEffect、PlayerGestureUiState）
[OUTPUT]: 导出 PlayerGestureFixRegressionTest（离开位移相位单次播报秒数、手势位移绕过旧 HUD 与位移 HUD 无 liveRegion 源码门禁、媒体条目变化重置引擎解除锁定、锁定期间保持音高沿用实际倍速、锁定完成相位圆环可见性、窗口尺寸变化重跑方向效果源码门禁，6 个用例）
[POS]: test/ui/player 的手势与播放页缺陷修复回归测试。以纯 JVM 规则断言与词法遮蔽源码门禁锁定本轮 1/2/3/4/5 号修复的接线，不依赖 Android 运行时。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import com.liyifan.oneframe.domain.PlaybackSpeedPolicy
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.player.gesture.PlayerGestureEffect
import com.liyifan.oneframe.ui.player.gesture.PlayerGestureTestDriver
import com.liyifan.oneframe.ui.player.gesture.PlayerGestureUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlayerGestureFixRegressionTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun source(relativePath: String): String {
        val file = File(mainJavaDir, "com/liyifan/oneframe/$relativePath")
        assertTrue("找不到源码：$relativePath", file.isFile)
        return KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
    }

    @Test
    fun seek_end_announcement_fires_once_when_leaving_seek_phases() {
        assertTrue(isSeekAccumulationPhase(PlayerGestureUiState.Phase.STEP_SEEK))
        assertTrue(isSeekAccumulationPhase(PlayerGestureUiState.Phase.ACCUMULATING))
        assertFalse(isSeekAccumulationPhase(PlayerGestureUiState.Phase.IDLE))
        assertNull(resolveSeekEndAnnouncementSeconds(PlayerGestureUiState.Phase.ACCUMULATING, PlayerGestureUiState.Phase.ACCUMULATING, -3_000L))
        assertNull(resolveSeekEndAnnouncementSeconds(PlayerGestureUiState.Phase.STEP_SEEK, PlayerGestureUiState.Phase.ACCUMULATING, 3_000L))
        assertNull(resolveSeekEndAnnouncementSeconds(PlayerGestureUiState.Phase.IDLE, PlayerGestureUiState.Phase.IDLE, -15_000L))
        assertNull(resolveSeekEndAnnouncementSeconds(PlayerGestureUiState.Phase.STEP_SEEK, PlayerGestureUiState.Phase.IDLE, 0L))
        assertEquals(-15, resolveSeekEndAnnouncementSeconds(PlayerGestureUiState.Phase.ACCUMULATING, PlayerGestureUiState.Phase.IDLE, -15_000L))
        assertEquals(7, resolveSeekEndAnnouncementSeconds(PlayerGestureUiState.Phase.STEP_SEEK, PlayerGestureUiState.Phase.IDLE, 7_000L))
        assertEquals(-1, resolveSeekEndAnnouncementSeconds(PlayerGestureUiState.Phase.STEP_SEEK, PlayerGestureUiState.Phase.IDLE, -200L))
    }

    @Test
    fun gesture_seek_uses_dedicated_entry_without_legacy_hud() {
        val host = source("ui/player/PlayerGestureHost.kt")
        assertTrue("手势位移必须走 seekByGesture", host.contains("actions.seekByGesture("))
        assertFalse("手势层不得调用带旧 HUD 的 seekTo", host.contains("actions.seekTo("))

        val actions = source("ui/player/PlayerScreenActions.kt")
        val legacySeek = actions.substringAfter("val seekTo: (Long, Long) -> Unit")
            .substringBefore("val seekByGesture:")
        assertTrue(
            "其他调用方的 seekTo 仍展示旧快退/快进 HUD",
            legacySeek.contains("showHud(") &&
                legacySeek.contains("AppIcons.FastRewind") &&
                legacySeek.contains("AppIcons.FastForward") &&
                legacySeek.contains("mirrorInRtl = true"),
        )
        val gestureSeek = actions.substringAfter("val seekByGesture: (Long, Long) -> Unit")
            .substringBefore("val stepFrame:")
        assertTrue("手势位移仍执行目标跳转", gestureSeek.contains("applySeekTarget("))
        assertFalse("手势位移不得触发旧 HUD", gestureSeek.contains("showHud"))
        assertFalse("手势位移不得构造 PlayerHud", gestureSeek.contains("PlayerHud("))

        val hud = source("ui/player/PlayerGestureHud.kt")
        val seekHud = hud.substringAfter("fun PlayerSeekAccumulationHud(")
            .substringBefore("fun PlayerTemporarySpeedHud(")
        assertTrue("位移累计 HUD 不声明 liveRegion", seekHud.contains("announce = false"))
        val speedHud = hud.substringAfter("fun PlayerTemporarySpeedHud(")
            .substringBefore("fun PlayerLockedSpeedPill(")
        assertTrue("临时倍速 HUD 保留 polite liveRegion", speedHud.contains("announce = true"))

        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "手势离开位移相位时经结束播报纯规则生成一次累计位移播报",
            layout.contains("resolveSeekEndAnnouncementSeconds(") &&
                layout.contains("R.string.player_rewind_seconds") &&
                layout.contains("R.string.player_forward_seconds") &&
                layout.contains("seekEndAnnouncementRevision++"),
        )
        val announcementNodes = Regex("""LiveAnnouncementNode\(""").findAll(layout).count()
        assertTrue("结束播报需独立 LiveAnnouncementNode，实际=$announcementNodes", announcementNodes >= 2)
    }

    @Test
    fun media_change_resets_gesture_engine_and_releases_locked_speed() {
        val driver = PlayerGestureTestDriver()
        driver.longPressEnter(150f, 100f, 0L)
        driver.move(198f, 100f, 300L)
        driver.move(198f, 120f, 400L)
        driver.advance(900L)
        driver.up(950L)
        assertEquals(PlayerGestureUiState.Phase.SPEED_LOCKED, driver.state.phase)
        assertEquals(2.5f, driver.state.lockedSpeed)

        val effects = driver.engine.reset()
        assertEquals(listOf(PlayerGestureEffect.LockedSpeedReleased), effects)
        assertEquals(PlayerGestureUiState.Phase.IDLE, driver.state.phase)
        assertNull(driver.state.lockedSpeed)
        assertFalse(driver.state.lockCompleted)
        assertEquals(0L, driver.state.seekAccumulatedMs)

        val host = source("ui/player/PlayerGestureHost.kt")
        assertTrue(
            "手势层宿主随按媒体键重建的 itemUi 变化重置会话",
            host.contains("LaunchedEffect(layerState, itemUi)") &&
                host.contains("layerState.resetSession()"),
        )
        val layer = source("ui/components/PlayerGestures.kt")
        assertTrue(
            "手势层暴露会话重置入口并重置引擎下发释放效果",
            layer.contains("fun resetSession()") &&
                layer.contains("state.bindResetSessionHandler") &&
                layer.contains("publish(engine.reset())"),
        )
    }

    @Test
    fun preserve_pitch_toggle_keeps_actual_locked_speed() {
        assertEquals(2.5f, resolveActualPlaybackSpeed(2.5f, 1f), 0f)
        assertEquals(1f, resolveActualPlaybackSpeed(1f, 2.5f), 0f)
        assertEquals(1f, resolveActualPlaybackSpeed(0f, 1f), 0f)
        assertEquals(1f, resolveActualPlaybackSpeed(Float.NaN, 1f), 0f)
        assertEquals(1f, resolveActualPlaybackSpeed(-2f, 1f), 0f)
        assertEquals(1f, resolveActualPlaybackSpeed(Float.POSITIVE_INFINITY, 1f), 0f)
        val on = PlaybackSpeedPolicy.playbackParameters(resolveActualPlaybackSpeed(2.5f, 1f), true)
        assertEquals(2.5f, on.speed, 0f)
        assertEquals(1f, on.pitch, 0f)
        val off = PlaybackSpeedPolicy.playbackParameters(resolveActualPlaybackSpeed(2.5f, 1f), false)
        assertEquals(2.5f, off.speed, 0f)
        assertEquals(2.5f, off.pitch, 0f)

        val actions = source("ui/player/PlayerScreenActions.kt")
        val preserveBlock = actions.substringAfter("val onSpeedPreservePitchChange: (Boolean) -> Unit")
            .substringBefore("fun currentPlaybackSpeed()")
        assertTrue(
            "切换保持音高沿用播放器实际倍速而非基础倍速",
            preserveBlock.contains("player.playbackParameters.speed") &&
                preserveBlock.contains("resolveActualPlaybackSpeed(") &&
                !preserveBlock.contains("speed = itemUi.speed"),
        )
        val binding = source("ui/player/PlayerSheetsBinding.kt")
        assertTrue(
            "播放设置当前倍速显示播放器实际倍速",
            binding.contains("currentSpeed = context.actions.currentPlaybackSpeed()"),
        )
    }

    @Test
    fun lock_ring_visibility_keeps_completion_in_locked_phase() {
        assertTrue(resolveSpeedLockRingVisible(PlayerGestureUiState.Phase.SPEED_ADJUST, false))
        assertFalse(resolveSpeedLockRingLocked(PlayerGestureUiState.Phase.SPEED_ADJUST, false))
        assertTrue(resolveSpeedLockRingVisible(PlayerGestureUiState.Phase.SPEED_LOCKED, true))
        assertTrue(resolveSpeedLockRingLocked(PlayerGestureUiState.Phase.SPEED_LOCKED, true))
        assertFalse(resolveSpeedLockRingVisible(PlayerGestureUiState.Phase.SPEED_LOCKED, false))
        assertFalse(resolveSpeedLockRingLocked(PlayerGestureUiState.Phase.SPEED_LOCKED, false))
        assertFalse(resolveSpeedLockRingVisible(PlayerGestureUiState.Phase.IDLE, false))
        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "播放页经 PlayerGestureLockRingHost 驱动锁定圆环",
            layout.contains("PlayerGestureLockRingHost(") &&
                layout.contains("gestureState = gestureUiState"),
        )
    }

    @Test
    fun orientation_effect_reruns_on_window_size_change() {
        val effects = source("ui/player/PlayerScreenSessionEffects.kt")
        assertTrue(
            "方向效果以窗口尺寸为 key 并在尺寸变化时重新判定",
            effects.contains("val windowSize = rememberAppWindowSize()") &&
                effects.contains("DisposableEffect(activity, orientation, isInPip, sessionOverride, windowSize)") &&
                effects.contains("windowSize: AppWindowSize") &&
                !effects.contains("targetActivity.appWindowSize()"),
        )
    }
}
