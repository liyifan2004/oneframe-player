/*
[INPUT]: 依赖 JUnit 4、domain（AppSettings、EqualizerPreset）与主源码同包 PlayerScreenState、PlayerSheet、savePlayerScreenState、restorePlayerScreenState
[OUTPUT]: 导出 PlayerScreenStateSaverTest（定时播完停止标志、activeSheet 与旋转过渡进行中标志随 savePlayerScreenState 保存并经 restorePlayerScreenState 恢复、pendingSheet 先关旧再开、旧版缺字段回退 false 与常规 UI 状态往返）
[POS]: test/ui/player 的播放页状态 saver 纯规则单元测试，锁定定时播完停止后旋转恢复仍禁止播放下一个的结束页状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import com.liyifan.oneframe.domain.AppSettings
import com.liyifan.oneframe.domain.EqualizerPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerScreenStateSaverTest {
    private fun createState(): PlayerScreenState = PlayerScreenState(
        initialDurationMs = 60_000L,
        initialVolumeLevel = 1f,
        equalizerSupportedInitially = false,
        equalizerEnabledInitially = false,
        equalizerPresetInitially = EqualizerPreset.FLAT,
    )

    @Test
    fun endedBySleepTimerRoundTripsThroughSaver() {
        val state = createState()
        state.applyEndedBySleepTimer(true)
        state.applyBrightnessValue(0.42f)
        state.openSheet(PlayerSheet.SETTINGS)
        val saved = savePlayerScreenState(state)
        assertEquals(true, saved.getOrNull(12))
        assertEquals(PlayerSheet.SETTINGS.name, saved.getOrNull(13))

        val restored = createState()
        restorePlayerScreenState(restored, saved, AppSettings())
        assertTrue(restored.endedBySleepTimer)
        assertEquals(0.42f, restored.brightnessValue, 0.0001f)
        assertEquals(PlayerSheet.SETTINGS, restored.activeSheet)
    }

    @Test
    fun missingSleepTimerFieldRestoresFalseAndKeepsPlaybackFlags() {
        val state = createState()
        state.applyEndedBySleepTimer(false)
        state.restoreTransientUiState(
            resizeIndex = 2,
            controlsLocked = true,
            controlsVisible = false,
            volumeLevel = 1.2f,
            brightnessValue = 0.65f,
            equalizerSupported = true,
            equalizerEnabled = true,
            equalizerPreset = EqualizerPreset.CUSTOM,
            equalizerValues = listOf(-2, 0, 3, 1, -1),
        )
        val savedWithoutSleepField = savePlayerScreenState(state).take(12)

        val restored = createState()
        restorePlayerScreenState(restored, savedWithoutSleepField, AppSettings())
        assertFalse(restored.endedBySleepTimer)
        assertEquals(null, restored.activeSheet)
        assertEquals(2, restored.resizeIndex)
        assertTrue(restored.isControlsLocked)
        assertFalse(restored.controlsVisible)
        assertEquals(1.2f, restored.volumeLevel, 0.0001f)
        assertTrue(restored.equalizerEnabled)
        assertEquals(EqualizerPreset.CUSTOM, restored.equalizerPreset)
        assertEquals(listOf(-2, 0, 3, 1, -1), restored.equalizerValues)
    }

    @Test
    fun rotationTransitionInProgressRoundTripsAndDefaultsFalse() {
        val state = createState()
        state.beginRotationTransition()
        assertTrue(state.rotationTransitionInProgress)
        val saved = savePlayerScreenState(state)
        assertEquals(true, saved.getOrNull(14))

        val restored = createState()
        restorePlayerScreenState(restored, saved, AppSettings())
        assertTrue(restored.rotationTransitionInProgress)

        restored.finishRotationTransition()
        assertFalse(restored.rotationTransitionInProgress)

        val legacy = createState()
        restorePlayerScreenState(legacy, saved.take(14), AppSettings())
        assertFalse("旧版缺少旋转过渡字段时回退 false", legacy.rotationTransitionInProgress)
    }

    @Test
    fun activeSheetRoundTripsAndPendingSwitchClosesOldSheetFirst() {
        val state = createState()
        state.openSheet(PlayerSheet.SETTINGS)
        state.switchSheetAfterCurrentCloses(PlayerSheet.QUEUE)
        assertEquals(null, state.activeSheet)
        assertEquals(PlayerSheet.QUEUE, state.pendingSheet)

        val restored = createState()
        restorePlayerScreenState(restored, savePlayerScreenState(state), AppSettings())
        assertEquals(null, restored.activeSheet)

        val openState = createState()
        openState.openSheet(PlayerSheet.BRIGHTNESS)
        val saved = savePlayerScreenState(openState)
        val reopened = createState()
        restorePlayerScreenState(reopened, saved, AppSettings())
        assertEquals(PlayerSheet.BRIGHTNESS, reopened.activeSheet)
        assertEquals(null, reopened.pendingSheet)
    }
}
