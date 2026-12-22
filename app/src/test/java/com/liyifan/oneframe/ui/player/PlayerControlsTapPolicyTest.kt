/*
[INPUT]: 依赖 JUnit 4；依赖主源码 ui.player（shouldToggleControlsOnTap、LOCK_ICON_IDLE_ALPHA、PlayerScreenState）
[OUTPUT]: 导出 PlayerControlsTapPolicyTest（未呼出全屏单击呼出、呼出后点工具行空白不收起、呼出后点进度条及其以下不收起、呼出后点进度条以上空白收起、进度条位置未测得时不收起、锁定态角落闭锁图标低调不透明度与锁定默认收起状态，6 个用例）
[POS]: test/ui/player 的单击显隐选区与锁定默认态纯规则测试，无需 Android 运行时。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import com.liyifan.oneframe.domain.EqualizerPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerControlsTapPolicyTest {
    @Test
    fun hiddenControlsTapAnywhereRevealsControls() {
        assertTrue(
            shouldToggleControlsOnTap(
                controlsVisible = false,
                tapYPx = 900f,
                seekBarTopYPx = 600f,
            ),
        )
        assertTrue(
            shouldToggleControlsOnTap(
                controlsVisible = false,
                tapYPx = 10f,
                seekBarTopYPx = 600f,
            ),
        )
    }

    @Test
    fun visibleControlsTapAboveSeekBarAreaDismisses() {
        assertTrue(
            shouldToggleControlsOnTap(
                controlsVisible = true,
                tapYPx = 599f,
                seekBarTopYPx = 600f,
            ),
        )
    }

    @Test
    fun visibleControlsTapOnSeekBarDoesNotDismiss() {
        assertFalse(
            shouldToggleControlsOnTap(
                controlsVisible = true,
                tapYPx = 600f,
                seekBarTopYPx = 600f,
            ),
        )
        assertFalse(
            shouldToggleControlsOnTap(
                controlsVisible = true,
                tapYPx = 620f,
                seekBarTopYPx = 600f,
            ),
        )
    }

    @Test
    fun visibleControlsTapOnToolRowBlankDoesNotDismiss() {
        assertFalse(
            shouldToggleControlsOnTap(
                controlsVisible = true,
                tapYPx = 900f,
                seekBarTopYPx = 600f,
            ),
        )
    }

    @Test
    fun visibleControlsWithoutMeasuredSeekBarPositionDoesNotDismiss() {
        assertFalse(
            shouldToggleControlsOnTap(
                controlsVisible = true,
                tapYPx = 100f,
                seekBarTopYPx = 0f,
            ),
        )
        assertFalse(
            shouldToggleControlsOnTap(
                controlsVisible = true,
                tapYPx = Float.NaN,
                seekBarTopYPx = 600f,
            ),
        )
    }

    @Test
    fun lockedStateDefaultsToCollapsedLowKeyIconAndTogglesOverlay() {
        assertEquals(0.4f, LOCK_ICON_IDLE_ALPHA, 0.0001f)
        val state = PlayerScreenState(
            initialDurationMs = 60_000L,
            initialVolumeLevel = 0.5f,
            equalizerSupportedInitially = false,
            equalizerEnabledInitially = false,
            equalizerPresetInitially = EqualizerPreset.FLAT,
        )
        state.lockControls()
        assertTrue(state.isControlsLocked)
        assertFalse("锁定后默认只显示低调闭锁图标，不展开解锁小控件", state.lockOverlayVisible)
        state.showLockOverlay()
        assertTrue(state.lockOverlayVisible)
        state.hideLockOverlay()
        assertFalse(state.lockOverlayVisible)
        state.unlockControls()
        assertFalse(state.isControlsLocked)
        assertFalse(state.lockOverlayVisible)
    }
}
