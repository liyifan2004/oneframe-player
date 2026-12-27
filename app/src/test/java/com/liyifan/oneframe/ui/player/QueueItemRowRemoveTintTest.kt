/*
[INPUT]: 依赖 JUnit 4、domain（AppAccentId、AppThemeMode）、ui.player.resolveQueueRemoveIconColor 与 ui.theme（appDesignPalette、disabledIcon）
[OUTPUT]: 导出 QueueItemRowRemoveTintTest（3 模式 × 3 强调色下队列移除图标禁用态与启用态颜色不同且分别取 disabledIcon 与 textSecondary）
[POS]: test/ui/player 的队列条目移除按钮视觉态单元测试。锁定当前播放行置灰禁用 × 与可点击 × 的颜色差异，防止禁用态沦为无视觉差异的空操作。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.disabledIcon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueItemRowRemoveTintTest {
    @Test
    fun disabled_remove_icon_color_differs_from_enabled_in_all_modes() {
        val modes = listOf(AppThemeMode.LIGHT, AppThemeMode.DARK, AppThemeMode.BLACK)
        modes.forEach { mode ->
            AppAccentId.entries.forEach { accent ->
                val palette = appDesignPalette(mode, accent)
                val enabled = resolveQueueRemoveIconColor(palette, enabled = true)
                val disabled = resolveQueueRemoveIconColor(palette, enabled = false)
                assertEquals("$mode/$accent 启用态 × 应取 textSecondary", palette.textSecondary, enabled)
                assertEquals("$mode/$accent 禁用态 × 应取 disabledIcon", palette.disabledIcon, disabled)
                assertNotEquals("$mode/$accent 禁用态 × 必须与启用态 × 颜色不同", enabled, disabled)
                assertTrue("$mode/$accent 禁用态 × 必须比启用态更淡", disabled.alpha < enabled.alpha)
            }
        }
    }
}
