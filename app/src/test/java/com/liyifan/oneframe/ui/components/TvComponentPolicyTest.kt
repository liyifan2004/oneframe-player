/*
[INPUT]: 依赖 JUnit 4 与主源码 ui.components.tv 的 shouldUseTvComponents、resolveTvComponentVisualPolicy，以及 ui.theme.AppFocusDefaults、Spacing
[OUTPUT]: 导出 TvComponentPolicyTest（TV 组件准入纯规则与 TV 焦点视觉策略同源测试，2 个用例）
[POS]: test/ui/components 的 TV 组件纯 JVM 单测。锁定仅电视设备启用 tv-material 组件、手机与平板保持手机组件，并锁定 TV 组件取消焦点缩放、仅保留 3dp 焦点描边宽度并复用现有 AppFocusDefaults token。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import com.liyifan.oneframe.ui.components.tv.resolveTvComponentVisualPolicy
import com.liyifan.oneframe.ui.components.tv.shouldUseTvComponents
import com.liyifan.oneframe.ui.theme.AppFocusDefaults
import com.liyifan.oneframe.ui.theme.Spacing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvComponentPolicyTest {
    @Test
    fun tv_components_enabled_only_for_television_devices() {
        assertFalse("手机与平板保持手机组件", shouldUseTvComponents(isTelevisionDevice = false))
        assertTrue("电视设备启用 TV 组件", shouldUseTvComponents(isTelevisionDevice = true))
    }

    @Test
    fun tv_component_visual_policy_reuses_existing_tv_focus_tokens() {
        val policy = resolveTvComponentVisualPolicy()
        assertEquals("TV 卡片取消焦点缩放，保持 1.0×", 1f, policy.focusedScale, 0.0001f)
        assertEquals("TV 卡片焦点描边宽度复用现有 3dp token", AppFocusDefaults.TvStrokeWidth, policy.focusedBorderWidth)
        assertTrue("焦点描边宽度大于 0", policy.focusedBorderWidth > Spacing.none)
    }
}
